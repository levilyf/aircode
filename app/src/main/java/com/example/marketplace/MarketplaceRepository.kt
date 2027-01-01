package com.example.marketplace

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.example.domain.AgentRuntime
import com.example.runtime.AgentRuntimeStatus
import com.example.runtime.McpServerSecrets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.File
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

@Serializable
data class McpSecretBundle(
    val headers: Map<String, String> = emptyMap(),
    val env: Map<String, String> = emptyMap()
)

fun interface MarketplaceKeyProvider {
    fun getOrCreateSecretKey(): SecretKey
}

private class AndroidKeyStoreKeyProvider : MarketplaceKeyProvider {
    override fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "aircode_marketplace_vault_key"
    }
}

/**
 * Manages persisted MCP servers, Agent Skills, Keystore-encrypted auth credentials,
 * secret-free synchronization with `pi-agent/`, and live runtime secret IPC delivery.
 */
class MarketplaceRepository(
    private val filesDir: File,
    private val protocolClient: McpProtocolClient = McpProtocolClient(),
    private val discoveryClient: MarketplaceDiscoveryClient = MarketplaceDiscoveryClient(protocolClient = protocolClient),
    private val agentRuntime: AgentRuntime? = null,
    private val keyProvider: MarketplaceKeyProvider = AndroidKeyStoreKeyProvider(),
    autoLoad: Boolean = true
) {
    constructor(
        context: Context,
        protocolClient: McpProtocolClient = McpProtocolClient(),
        discoveryClient: MarketplaceDiscoveryClient = MarketplaceDiscoveryClient(protocolClient = protocolClient),
        agentRuntime: AgentRuntime? = null,
        keyProvider: MarketplaceKeyProvider = AndroidKeyStoreKeyProvider()
    ) : this(
        filesDir = context.filesDir,
        protocolClient = protocolClient,
        discoveryClient = discoveryClient,
        agentRuntime = agentRuntime,
        keyProvider = keyProvider,
        autoLoad = true
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    private val marketplaceDir = File(filesDir, "marketplace")
    private val stateFile = File(marketplaceDir, "marketplace_state.json")
    private val secretsFile = File(marketplaceDir, "marketplace_secrets.enc")

    private val agentDir = File(filesDir, "pi-agent")
    private val agentSkillsDir = File(agentDir, "skills")
    private val agentExtensionsDir = File(agentDir, "extensions")
    private val runtimeMcpConfigFile = File(agentDir, "mcp-servers.json")
    private val legacyMcpBridgeFile = File(agentExtensionsDir, "aircode-mcp-bridge.js")

    private val _mcpServers = MutableStateFlow<List<McpServerConfig>>(MarketplaceCatalog.defaultMcpServers)
    val mcpServers: StateFlow<List<McpServerConfig>> = _mcpServers.asStateFlow()

    private val _skills = MutableStateFlow<List<SkillItemConfig>>(MarketplaceCatalog.defaultSkills)
    val skills: StateFlow<List<SkillItemConfig>> = _skills.asStateFlow()

    private val _busyIds = MutableStateFlow<Set<String>>(emptySet())
    val busyIds: StateFlow<Set<String>> = _busyIds.asStateFlow()

    @Volatile
    private var latestRuntimeSecrets: Map<String, McpServerSecrets> = emptyMap()

    init {
        if (autoLoad) {
            scope.launch {
                loadAndSync()
            }
        }
    }

    fun getRuntimeSecretsSnapshot(): Map<String, McpServerSecrets> = latestRuntimeSecrets

    suspend fun loadAndSync() = mutex.withLock {
        withContext(Dispatchers.IO) {
            marketplaceDir.mkdirs()
            val persisted = readPersistedState()
            val secrets = readSecretsMap()

            val mergedServers = mergeMcpCatalog(persisted.mcpServers, secrets)
            val mergedSkills = mergeSkillsCatalog(persisted.skills)

            _mcpServers.value = mergedServers
            _skills.value = mergedSkills
            latestRuntimeSecrets = buildRuntimeSecretsMap(mergedServers)
            syncAgentDirectoriesLocked(mergedServers, mergedSkills)
        }
    }

    suspend fun installMcpServer(serverId: String): Result<McpServerConfig> {
        var target: McpServerConfig? = null
        mutex.withLock {
            val updated = _mcpServers.value.map { server ->
                if (server.id == serverId) {
                    val enableNow = !server.requiresAuth || server.hasRequiredAuth()
                    server.copy(installed = true, enabled = enableNow, lastError = null).also { target = it }
                } else server
            }
            commitStateLocked(updated, _skills.value)
        }
        val installed = target ?: return Result.failure(IllegalArgumentException("MCP server not found"))
        if (installed.enabled && installed.transport != McpTransport.STDIO) {
            return testAndDiscoverMcpServer(installed.id)
        }
        pushRuntimeUpdates()
        return Result.success(installed)
    }

    suspend fun installDiscoveredMcpServer(
        listing: RemoteMcpListing,
        authHeaderName: String,
        authHeaderValue: String,
        trustedByUser: Boolean = true
    ): Result<McpServerConfig> {
        if (!trustedByUser) {
            return Result.failure(IllegalStateException("Confirm trust warning before installing an external MCP server."))
        }
        val validatedUrl = runCatching {
            MarketplaceSecurity.validateRemoteUrl(listing.endpoint, requireHttps = true)
        }.getOrElse { return Result.failure(it) }

        val headers = if (authHeaderName.isNotBlank() && authHeaderValue.isNotBlank()) {
            mapOf(authHeaderName.trim() to authHeaderValue.trim())
        } else emptyMap()

        if (listing.requiresAuth && headers.isEmpty()) {
            return Result.failure(
                IllegalArgumentException("Credentials (${listing.authHeaderName}) are required for ${listing.name}.")
            )
        }

        val duplicate = _mcpServers.value.firstOrNull {
            it.installed && (it.url.equals(validatedUrl, ignoreCase = true) || it.id == "mcp-reg-${protocolClient.sanitizeSkillSlug(listing.id)}")
        }
        if (duplicate != null) {
            return Result.failure(IllegalStateException("${duplicate.name} is already installed for this endpoint."))
        }

        val slug = uniqueMcpSlug(protocolClient.sanitizeSkillSlug(listing.name.ifBlank { listing.id }))
        val created = McpServerConfig(
            id = "mcp-reg-${protocolClient.sanitizeSkillSlug(listing.id)}",
            slug = slug,
            name = listing.name,
            summary = listing.description,
            category = MarketplaceCategory.WEB_DATA,
            transport = listing.transport,
            url = validatedUrl,
            headers = headers,
            requiresAuth = listing.requiresAuth,
            authHeaderName = authHeaderName.ifBlank { listing.authHeaderName.ifBlank { "Authorization" } },
            authHint = listing.authHint,
            docsUrl = listing.docsUrl.ifBlank { listing.sourceUrl },
            repoUrl = listing.repoUrl,
            iconUrl = listing.iconUrl,
            publisher = listing.publisher,
            version = listing.version,
            sourceProvider = listing.sourceProvider,
            trustedByUser = true,
            installed = true,
            enabled = !listing.requiresAuth || headers.isNotEmpty(),
            isBuiltInCatalog = false
        )

        mutex.withLock {
            commitStateLocked(_mcpServers.value + created, _skills.value)
        }
        return testAndDiscoverMcpServer(created.id)
    }

    suspend fun toggleMcpServer(serverId: String, enabled: Boolean): Result<McpServerConfig> {
        var target: McpServerConfig? = null
        mutex.withLock {
            val current = _mcpServers.value.firstOrNull { it.id == serverId }
                ?: return Result.failure(IllegalArgumentException("MCP server not found"))
            if (enabled && current.requiresAuth && !current.hasRequiredAuth()) {
                return Result.failure(IllegalStateException("Add credentials for ${current.name} before enabling"))
            }
            val updated = _mcpServers.value.map { server ->
                if (server.id == serverId) {
                    server.copy(installed = true, enabled = enabled).also { target = it }
                } else server
            }
            commitStateLocked(updated, _skills.value)
        }
        val toggled = target ?: return Result.failure(IllegalArgumentException("MCP server not found"))
        if (enabled && toggled.discoveredTools.isEmpty() && toggled.transport != McpTransport.STDIO) {
            return testAndDiscoverMcpServer(toggled.id)
        }
        pushRuntimeUpdates()
        return Result.success(toggled)
    }

    suspend fun updateMcpServerConfig(
        serverId: String,
        url: String,
        transport: McpTransport,
        command: String,
        args: List<String>,
        headers: Map<String, String>,
        enabled: Boolean
    ): Result<McpServerConfig> {
        val cleanUrl = if (transport != McpTransport.STDIO) {
            runCatching { MarketplaceSecurity.validateRemoteUrl(url, requireHttps = false) }
                .getOrElse { return Result.failure(it) }
        } else url.trim()

        var updatedServer: McpServerConfig? = null
        mutex.withLock {
            val updated = _mcpServers.value.map { server ->
                if (server.id == serverId) {
                    server.copy(
                        url = cleanUrl,
                        transport = transport,
                        command = command.trim(),
                        args = args,
                        headers = headers.filterKeys { it.isNotBlank() }.filterValues { it.isNotBlank() },
                        installed = true,
                        enabled = enabled,
                        lastError = null
                    ).also { updatedServer = it }
                } else server
            }
            commitStateLocked(updated, _skills.value)
        }
        val server = updatedServer ?: return Result.failure(IllegalArgumentException("MCP server not found"))
        return if (server.enabled && server.transport != McpTransport.STDIO) {
            testAndDiscoverMcpServer(server.id)
        } else {
            pushRuntimeUpdates()
            Result.success(server)
        }
    }

    suspend fun addCustomMcpServer(
        name: String,
        summary: String,
        transport: McpTransport,
        url: String,
        command: String,
        argsText: String,
        authHeaderName: String,
        authHeaderValue: String
    ): Result<McpServerConfig> {
        val cleanName = name.trim()
        if (cleanName.isBlank()) return Result.failure(IllegalArgumentException("Server name is required"))
        val cleanUrl = if (transport != McpTransport.STDIO) {
            if (url.trim().isBlank()) return Result.failure(IllegalArgumentException("Server URL is required"))
            runCatching { MarketplaceSecurity.validateRemoteUrl(url, requireHttps = false) }
                .getOrElse { return Result.failure(it) }
        } else ""
        if (transport == McpTransport.STDIO && command.trim().isBlank()) {
            return Result.failure(IllegalArgumentException("Command is required for Local Stdio MCP"))
        }

        val duplicate = _mcpServers.value.firstOrNull { server ->
            server.installed && transport != McpTransport.STDIO && server.url.equals(cleanUrl, ignoreCase = true)
        }
        if (duplicate != null) {
            return Result.failure(IllegalStateException("An MCP server for $cleanUrl is already installed (${duplicate.name})."))
        }

        val slug = uniqueMcpSlug(protocolClient.sanitizeSkillSlug(cleanName))
        val headers = if (authHeaderName.isNotBlank() && authHeaderValue.isNotBlank()) {
            mapOf(authHeaderName.trim() to authHeaderValue.trim())
        } else emptyMap()
        val parsedArgs = argsText.split(Regex("\\s+")).map { it.trim() }.filter { it.isNotBlank() }

        val custom = McpServerConfig(
            id = "mcp-custom-${UUID.randomUUID().toString().take(8)}",
            slug = slug,
            name = cleanName,
            summary = summary.trim().ifBlank {
                if (transport == McpTransport.STDIO) "Custom local stdio MCP server" else "Custom remote MCP endpoint"
            },
            category = MarketplaceCategory.WEB_DATA,
            transport = transport,
            url = cleanUrl,
            command = command.trim(),
            args = parsedArgs,
            headers = headers,
            requiresAuth = headers.isNotEmpty(),
            authHeaderName = authHeaderName.ifBlank { "Authorization" },
            sourceProvider = "Custom",
            trustedByUser = true,
            installed = true,
            enabled = true,
            isBuiltInCatalog = false
        )

        mutex.withLock {
            commitStateLocked(_mcpServers.value + custom, _skills.value)
        }

        return if (custom.transport != McpTransport.STDIO) {
            testAndDiscoverMcpServer(custom.id)
        } else {
            pushRuntimeUpdates()
            Result.success(custom)
        }
    }

    suspend fun uninstallMcpServer(serverId: String) {
        mutex.withLock {
            val updated = _mcpServers.value.mapNotNull { server ->
                if (server.id != serverId) {
                    server
                } else if (server.isBuiltInCatalog) {
                    server.copy(
                        installed = false,
                        enabled = false,
                        headers = emptyMap(),
                        env = emptyMap(),
                        discoveredTools = emptyList(),
                        lastStatus = McpConnectionStatus.DISCONNECTED,
                        lastError = null,
                        lastLatencyMs = null,
                        lastSyncedAt = null
                    )
                } else {
                    null
                }
            }
            commitStateLocked(updated, _skills.value)
        }
        pushRuntimeUpdates()
    }

    suspend fun testAndDiscoverMcpServer(serverId: String): Result<McpServerConfig> {
        val current = _mcpServers.value.firstOrNull { it.id == serverId }
            ?: return Result.failure(IllegalArgumentException("MCP server not found"))

        _busyIds.update { it + serverId }
        updateServerStatus(serverId) { it.copy(lastStatus = McpConnectionStatus.CONNECTING, lastError = null) }

        return try {
            val result = protocolClient.discoverTools(current)
            result.fold(
                onSuccess = { discovery ->
                    var saved: McpServerConfig = current
                    mutex.withLock {
                        val updated = _mcpServers.value.map { server ->
                            if (server.id == serverId) {
                                server.copy(
                                    installed = true,
                                    discoveredTools = discovery.tools,
                                    lastStatus = McpConnectionStatus.CONNECTED,
                                    lastError = null,
                                    lastLatencyMs = discovery.latencyMs,
                                    lastSyncedAt = System.currentTimeMillis()
                                ).also { saved = it }
                            } else server
                        }
                        commitStateLocked(updated, _skills.value)
                    }
                    pushRuntimeUpdates()
                    Result.success(saved)
                },
                onFailure = { error ->
                    val msg = MarketplaceSecurity.sanitizeThrowableMessage(error, current.headers, current.env)
                    updateServerStatus(serverId) {
                        it.copy(
                            lastStatus = McpConnectionStatus.ERROR,
                            lastError = msg
                        )
                    }
                    Result.failure(IllegalStateException(msg, error))
                }
            )
        } finally {
            _busyIds.update { it - serverId }
        }
    }

    suspend fun installSkill(skillId: String) {
        mutex.withLock {
            val updated = _skills.value.map { skill ->
                if (skill.id == skillId) {
                    val isExternal = !skill.isBuiltInCatalog
                    skill.copy(
                        installed = true,
                        enabled = if (isExternal) false else true,
                        updatedAt = System.currentTimeMillis()
                    )
                } else skill
            }
            commitStateLocked(_mcpServers.value, updated)
        }
        pushRuntimeUpdates()
    }

    /**
     * Installs an external previewed skill from skills.sh or anthropics/skills.
     * External skills are ALWAYS disabled by default (`enabled = false`) until explicitly enabled.
     */
    suspend fun installExternalSkill(
        preview: RemoteSkillPreview,
        trustedByUser: Boolean
    ): Result<SkillItemConfig> {
        if (!trustedByUser) {
            return Result.failure(IllegalStateException("Review the skill content and confirm trust before installing."))
        }
        val doc = preview.document
        val existing = _skills.value.firstOrNull {
            it.installed && (it.remoteSkillId == preview.listing.id || it.sourceUrl == preview.rawUrl)
        }
        if (existing != null) {
            return Result.failure(IllegalStateException("Skill \"${existing.name}\" is already installed."))
        }

        val slug = uniqueSkillSlug(doc.slug)
        val normalizedMarkdown = protocolClient.buildSkillMarkdown(
            slug = slug,
            description = doc.summary,
            body = doc.bodyContent.ifBlank { doc.markdownContent }
        )

        val created = SkillItemConfig(
            id = "skill-ext-${UUID.randomUUID().toString().take(8)}",
            slug = slug,
            name = preview.listing.name.ifBlank { doc.name },
            summary = doc.summary,
            category = MarketplaceCategory.WORKFLOW,
            author = preview.listing.source.ifBlank { "Community" },
            tags = buildList {
                add(preview.listing.sourceProvider)
                if (preview.fetchedLicense.isNotBlank()) add(preview.fetchedLicense)
            },
            sourceUrl = preview.listing.pageUrl.ifBlank { preview.rawUrl },
            sourceProvider = preview.listing.sourceProvider,
            iconUrl = preview.listing.iconUrl,
            installs = preview.listing.installs,
            license = preview.fetchedLicense,
            version = doc.version.ifBlank { preview.listing.version },
            remoteSkillId = preview.listing.id,
            trustedByUser = true,
            markdownContent = normalizedMarkdown,
            installed = true,
            enabled = false, // Mandatory Phase 2 rule: disabled by default on install
            isBuiltInCatalog = false,
            updatedAt = System.currentTimeMillis()
        )
        mutex.withLock {
            commitStateLocked(_mcpServers.value, _skills.value + created)
        }
        pushRuntimeUpdates()
        return Result.success(created)
    }

    suspend fun toggleSkill(skillId: String, enabled: Boolean) {
        mutex.withLock {
            val updated = _skills.value.map { skill ->
                if (skill.id == skillId) skill.copy(installed = true, enabled = enabled, updatedAt = System.currentTimeMillis())
                else skill
            }
            commitStateLocked(_mcpServers.value, updated)
        }
        pushRuntimeUpdates()
    }

    suspend fun updateExternalSkillFromSource(skillId: String): Result<SkillItemConfig> {
        val current = _skills.value.firstOrNull { it.id == skillId }
            ?: return Result.failure(IllegalArgumentException("Skill not found"))
        val remoteId = current.remoteSkillId
        val srcUrl = current.sourceUrl
        if (remoteId.isNullOrBlank() && srcUrl.isNullOrBlank()) {
            return Result.failure(IllegalArgumentException("This skill has no remote source URL to update from."))
        }

        _busyIds.update { it + skillId }
        return try {
            val result = if (!remoteId.isNullOrBlank()) {
                discoveryClient.fetchSkillPreview(
                    RemoteSkillListing(
                        id = remoteId,
                        name = current.name,
                        description = current.summary,
                        source = current.author,
                        sourceProvider = current.sourceProvider,
                        pageUrl = srcUrl ?: ""
                    )
                ).map { it.document to it.fetchedLicense }
            } else {
                protocolClient.importSkillFromUrl(srcUrl!!).map { it to it.license }
            }

            result.fold(
                onSuccess = { (doc, license) ->
                    val normalizedMarkdown = protocolClient.buildSkillMarkdown(
                        slug = current.slug,
                        description = doc.summary,
                        body = doc.bodyContent.ifBlank { doc.markdownContent }
                    )
                    var updatedItem = current
                    mutex.withLock {
                        val updatedList = _skills.value.map { skill ->
                            if (skill.id == skillId) {
                                skill.copy(
                                    summary = doc.summary,
                                    markdownContent = normalizedMarkdown,
                                    license = license.ifBlank { skill.license },
                                    version = doc.version.ifBlank { skill.version },
                                    updatedAt = System.currentTimeMillis()
                                ).also { updatedItem = it }
                            } else skill
                        }
                        commitStateLocked(_mcpServers.value, updatedList)
                    }
                    pushRuntimeUpdates()
                    Result.success(updatedItem)
                },
                onFailure = { err -> Result.failure(err) }
            )
        } finally {
            _busyIds.update { it - skillId }
        }
    }

    suspend fun uninstallSkill(skillId: String) {
        mutex.withLock {
            val updated = _skills.value.mapNotNull { skill ->
                if (skill.id != skillId) skill
                else if (skill.isBuiltInCatalog) skill.copy(installed = false, enabled = false)
                else null
            }
            commitStateLocked(_mcpServers.value, updated)
        }
        pushRuntimeUpdates()
    }

    suspend fun saveCustomSkill(
        existingId: String?,
        name: String,
        summary: String,
        instructionsBody: String,
        category: MarketplaceCategory = MarketplaceCategory.WORKFLOW
    ): Result<SkillItemConfig> {
        val cleanName = name.trim()
        if (cleanName.isBlank()) return Result.failure(IllegalArgumentException("Skill name is required"))
        if (instructionsBody.trim().isBlank()) {
            return Result.failure(IllegalArgumentException("Skill instructions cannot be empty"))
        }

        val existing = existingId?.let { id -> _skills.value.firstOrNull { it.id == id } }
        val baseSlug = existing?.slug ?: uniqueSkillSlug(protocolClient.sanitizeSkillSlug(cleanName))
        val cleanSummary = summary.trim().ifBlank {
            instructionsBody.lineSequence().firstOrNull { it.isNotBlank() && !it.startsWith("#") }?.take(140)
                ?: "Custom agent skill"
        }
        val parsedResult = runCatching {
            if (instructionsBody.trimStart().startsWith("---")) {
                val parsed = protocolClient.parseSkillMarkdown(instructionsBody, strictExternalValidation = false)
                protocolClient.buildSkillMarkdown(slug = baseSlug, description = parsed.summary, body = parsed.bodyContent.ifBlank { parsed.markdownContent })
            } else {
                protocolClient.buildSkillMarkdown(slug = baseSlug, description = cleanSummary, body = instructionsBody)
            }
        }
        val fullMarkdown = parsedResult.getOrElse { return Result.failure(it) }

        val saved = mutex.withLock {
            val updated = if (existing != null) {
                val edited = existing.copy(
                    name = cleanName,
                    slug = if (existing.isBuiltInCatalog) existing.slug else baseSlug,
                    summary = cleanSummary,
                    markdownContent = fullMarkdown,
                    installed = true,
                    updatedAt = System.currentTimeMillis()
                )
                _skills.value.map { if (it.id == existing.id) edited else it }
            } else {
                val created = SkillItemConfig(
                    id = "skill-custom-${UUID.randomUUID().toString().take(8)}",
                    slug = baseSlug,
                    name = cleanName,
                    summary = cleanSummary,
                    category = category,
                    author = "Custom",
                    sourceProvider = "User authored",
                    tags = listOf("Custom", "SKILL.md"),
                    trustedByUser = true,
                    markdownContent = fullMarkdown,
                    installed = true,
                    enabled = true, // User explicitly authored this custom skill
                    isBuiltInCatalog = false,
                    updatedAt = System.currentTimeMillis()
                )
                _skills.value + created
            }
            commitStateLocked(_mcpServers.value, updated)
            updated.first { it.id == (existingId ?: updated.last().id) }
        }
        pushRuntimeUpdates()
        return Result.success(saved)
    }

    /**
     * Downloads and validates an external SKILL.md URL.
     * Imported external skills stay disabled by default (`enabled = false`) until explicitly reviewed & enabled.
     */
    suspend fun importSkillFromUrl(url: String, trustedByUser: Boolean = true): Result<SkillItemConfig> {
        if (!trustedByUser) {
            return Result.failure(IllegalStateException("Confirm trust warning before importing external skill instructions."))
        }
        val opKey = "import-skill"
        _busyIds.update { it + opKey }
        return try {
            protocolClient.importSkillFromUrl(url).map { doc ->
                val cleanUrl = url.trim()
                val existing = _skills.value.firstOrNull { it.installed && it.sourceUrl == cleanUrl }
                if (existing != null) {
                    throw IllegalStateException("Skill \"${existing.name}\" from this URL is already installed.")
                }
                val slug = uniqueSkillSlug(doc.slug)
                val normalizedMarkdown = protocolClient.buildSkillMarkdown(
                    slug = slug,
                    description = doc.summary,
                    body = doc.bodyContent.ifBlank { doc.markdownContent }
                )
                val created = SkillItemConfig(
                    id = "skill-url-${UUID.randomUUID().toString().take(8)}",
                    slug = slug,
                    name = doc.name,
                    summary = doc.summary,
                    category = MarketplaceCategory.WORKFLOW,
                    author = "Remote URL",
                    sourceProvider = "URL Import",
                    license = doc.license,
                    version = doc.version,
                    tags = listOf("External", "SKILL.md"),
                    sourceUrl = cleanUrl,
                    trustedByUser = true,
                    markdownContent = normalizedMarkdown,
                    installed = true,
                    enabled = false, // Disabled by default until explicitly enabled
                    isBuiltInCatalog = false,
                    updatedAt = System.currentTimeMillis()
                )
                mutex.withLock {
                    commitStateLocked(_mcpServers.value, _skills.value + created)
                }
                pushRuntimeUpdates()
                created
            }
        } finally {
            _busyIds.update { it - opKey }
        }
    }

    /**
     * Produces a secret-free diagnostic JSON snapshot suitable for bug reports or export.
     */
    fun exportSafeStateJson(): String {
        val redacted = _mcpServers.value.map { it.redactedForPersistence() }
        return json.encodeToString(MarketplacePersistedState(redacted, _skills.value))
    }

    private fun uniqueMcpSlug(preferred: String): String {
        val existing = _mcpServers.value.map { it.slug }.toSet()
        if (preferred !in existing) return preferred
        var idx = 2
        while ("${preferred.take(40)}-$idx" in existing) idx++
        return "${preferred.take(40)}-$idx"
    }

    private fun uniqueSkillSlug(preferred: String): String {
        val existing = _skills.value.map { it.slug }.toSet()
        if (preferred !in existing) return preferred
        var idx = 2
        while ("${preferred.take(40)}-$idx" in existing) idx++
        return "${preferred.take(40)}-$idx"
    }

    private suspend fun pushRuntimeUpdates() {
        val runtime = agentRuntime ?: return
        if (runtime.status.value == AgentRuntimeStatus.READY) {
            runtime.syncMcpSecrets(latestRuntimeSecrets)
            runtime.reloadAgentResources()
        }
    }

    private suspend fun updateServerStatus(serverId: String, transform: (McpServerConfig) -> McpServerConfig) {
        mutex.withLock {
            val updated = _mcpServers.value.map { if (it.id == serverId) transform(it) else it }
            commitStateLocked(updated, _skills.value)
        }
    }

    private suspend fun commitStateLocked(servers: List<McpServerConfig>, skills: List<SkillItemConfig>) {
        _mcpServers.value = servers
        _skills.value = skills
        latestRuntimeSecrets = buildRuntimeSecretsMap(servers)
        withContext(Dispatchers.IO) {
            marketplaceDir.mkdirs()
            val secretMap = mutableMapOf<String, McpSecretBundle>()
            val sanitizedServers = servers.map { server ->
                if (server.headers.isNotEmpty() || server.env.isNotEmpty()) {
                    secretMap[server.id] = McpSecretBundle(headers = server.headers, env = server.env)
                }
                server.redactedForPersistence()
            }
            writeSecretsMap(secretMap)
            stateFile.writeText(
                json.encodeToString(MarketplacePersistedState(sanitizedServers, skills)),
                Charsets.UTF_8
            )
            syncAgentDirectoriesLocked(servers, skills)
        }
    }

    private fun buildRuntimeSecretsMap(servers: List<McpServerConfig>): Map<String, McpServerSecrets> =
        servers.filter { it.installed && it.enabled && it.hasAnyConfiguredSecrets() }
            .associate { it.id to McpServerSecrets(headers = it.headers, env = it.env) }

    /**
     * Syncs enabled Skills (`pi-agent/skills/<slug>/SKILL.md`) and secret-free enabled MCP server
     * descriptors (`pi-agent/mcp-servers.json`) where the embedded Pi runtime reads them.
     * NEVER writes credentials/headers/env secrets to disk.
     */
    private fun syncAgentDirectoriesLocked(servers: List<McpServerConfig>, skills: List<SkillItemConfig>) {
        agentDir.mkdirs()
        agentSkillsDir.mkdirs()
        agentExtensionsDir.mkdirs()

        // Remove any legacy extension bridge that previously read plaintext secrets from disk.
        if (legacyMcpBridgeFile.exists()) {
            legacyMcpBridgeFile.delete()
        }

        // 1. Sync enabled Skills -> pi-agent/skills/<slug>/SKILL.md
        val activeSkills = skills.filter { it.installed && it.enabled }
        val activeSlugs = activeSkills.map { it.slug }.toSet()

        agentSkillsDir.listFiles()?.forEach { existingDir ->
            if (existingDir.isDirectory && existingDir.name !in activeSlugs) {
                existingDir.deleteRecursively()
            }
        }
        activeSkills.forEach { skill ->
            val skillFolder = File(agentSkillsDir, skill.slug).apply { mkdirs() }
            File(skillFolder, "SKILL.md").writeText(skill.markdownContent, Charsets.UTF_8)
        }

        // 2. Sync secret-free MCP manifest -> pi-agent/mcp-servers.json
        val activeServers = servers.filter { it.installed && it.enabled }
        if (activeServers.isEmpty()) {
            if (runtimeMcpConfigFile.exists()) runtimeMcpConfigFile.delete()
            return
        }

        val serversJson = buildJsonObject {
            put("servers", buildJsonArray {
                activeServers.forEach { server ->
                    add(buildJsonObject {
                        put("id", server.id)
                        put("slug", server.slug)
                        put("name", server.name)
                        put("transport", server.transport.name)
                        put("url", server.url)
                        put("command", server.command)
                        put("args", buildJsonArray { server.args.forEach { add(JsonPrimitive(it)) } })
                        put("hasConfiguredAuth", server.hasAnyConfiguredSecrets())
                        put("authHeaderNames", buildJsonArray {
                            server.headers.keys.forEach { add(JsonPrimitive(it)) }
                        })
                        put("tools", buildJsonArray {
                            server.discoveredTools.forEach { tool ->
                                val parsedSchema: JsonElement = runCatching {
                                    json.parseToJsonElement(tool.inputSchemaJson)
                                }.getOrElse {
                                    buildJsonObject {
                                        put("type", "object")
                                        put("properties", buildJsonObject {})
                                    }
                                }
                                add(buildJsonObject {
                                    put("name", tool.name)
                                    put("description", tool.description)
                                    put("inputSchema", parsedSchema)
                                })
                            }
                        })
                    })
                }
            })
        }
        runtimeMcpConfigFile.writeText(serversJson.toString(), Charsets.UTF_8)
    }

    private fun mergeMcpCatalog(
        saved: List<McpServerConfig>,
        secrets: Map<String, McpSecretBundle>
    ): List<McpServerConfig> {
        val savedById = saved.associateBy { it.id }
        val builtInMerged = MarketplaceCatalog.defaultMcpServers.map { template ->
            val existing = savedById[template.id]
            val bundle = secrets[template.id]
            if (existing != null) {
                existing.copy(
                    name = template.name,
                    summary = template.summary,
                    category = template.category,
                    requiresAuth = template.requiresAuth,
                    authHeaderName = template.authHeaderName,
                    authHint = template.authHint,
                    docsUrl = template.docsUrl,
                    sourceProvider = "Air Code",
                    trustedByUser = true,
                    headers = bundle?.headers.orEmpty(),
                    env = bundle?.env.orEmpty(),
                    lastStatus = if (existing.lastStatus == McpConnectionStatus.CONNECTING) {
                        McpConnectionStatus.DISCONNECTED
                    } else existing.lastStatus
                )
            } else {
                template
            }
        }
        val builtInIds = MarketplaceCatalog.defaultMcpServers.map { it.id }.toSet()
        val customServers = saved
            .filter { it.id !in builtInIds && (it.installed || !it.isBuiltInCatalog) }
            .map { server ->
                val bundle = secrets[server.id]
                server.copy(
                    headers = bundle?.headers.orEmpty(),
                    env = bundle?.env.orEmpty(),
                    lastStatus = if (server.lastStatus == McpConnectionStatus.CONNECTING) {
                        McpConnectionStatus.DISCONNECTED
                    } else server.lastStatus
                )
            }
        return builtInMerged + customServers
    }

    private fun mergeSkillsCatalog(saved: List<SkillItemConfig>): List<SkillItemConfig> {
        val savedById = saved.associateBy { it.id }
        val builtInMerged = MarketplaceCatalog.defaultSkills.map { template ->
            val existing = savedById[template.id]
            if (existing != null) {
                existing.copy(
                    name = template.name,
                    summary = template.summary,
                    category = template.category,
                    author = template.author,
                    tags = template.tags,
                    sourceProvider = template.sourceProvider,
                    trustedByUser = true,
                    markdownContent = existing.markdownContent.ifBlank { template.markdownContent }
                )
            } else {
                template
            }
        }
        val builtInIds = MarketplaceCatalog.defaultSkills.map { it.id }.toSet()
        val customSkills = saved.filter { it.id !in builtInIds && (it.installed || !it.isBuiltInCatalog) }
        return builtInMerged + customSkills
    }

    private fun readPersistedState(): MarketplacePersistedState {
        if (!stateFile.exists()) return MarketplacePersistedState()
        return runCatching {
            json.decodeFromString<MarketplacePersistedState>(stateFile.readText(Charsets.UTF_8))
        }.getOrDefault(MarketplacePersistedState())
    }

    private fun readSecretsMap(): Map<String, McpSecretBundle> {
        if (!secretsFile.exists()) return emptyMap()
        return runCatching {
            val payload = secretsFile.readText(Charsets.UTF_8)
            val parts = payload.split(":", limit = 2)
            if (parts.size != 2) return emptyMap()
            val iv = decodeBase64(parts[0])
            val cipherBytes = decodeBase64(parts[1])
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, keyProvider.getOrCreateSecretKey(), GCMParameterSpec(128, iv))
            val plaintext = cipher.doFinal(cipherBytes).toString(Charsets.UTF_8)
            json.decodeFromString<Map<String, McpSecretBundle>>(plaintext)
        }.getOrDefault(emptyMap())
    }

    private fun writeSecretsMap(map: Map<String, McpSecretBundle>) {
        if (map.isEmpty()) {
            if (secretsFile.exists()) secretsFile.delete()
            return
        }
        val plaintext = json.encodeToString(map).toByteArray(Charsets.UTF_8)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, keyProvider.getOrCreateSecretKey())
        val ivB64 = encodeBase64(cipher.iv)
        val ctB64 = encodeBase64(cipher.doFinal(plaintext))
        secretsFile.writeText("$ivB64:$ctB64", Charsets.UTF_8)
    }

    @OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)
    private fun encodeBase64(bytes: ByteArray): String =
        kotlin.io.encoding.Base64.encode(bytes)

    @OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)
    private fun decodeBase64(encoded: String): ByteArray =
        kotlin.io.encoding.Base64.decode(encoded.trim())

    companion object {
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
