package com.example.marketplace

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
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
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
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
private data class McpSecretBundle(
    val headers: Map<String, String> = emptyMap(),
    val env: Map<String, String> = emptyMap()
)

/**
 * Manages persisted MCP servers, Agent Skills, Keystore-encrypted auth headers,
 * and synchronization with the embedded Pi agent's runtime directory (`pi-agent/`).
 */
class MarketplaceRepository(
    private val context: Context,
    private val protocolClient: McpProtocolClient = McpProtocolClient()
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    private val marketplaceDir = File(context.filesDir, "marketplace")
    private val stateFile = File(marketplaceDir, "marketplace_state.json")
    private val secretsFile = File(marketplaceDir, "marketplace_secrets.enc")

    private val agentDir = File(context.filesDir, "pi-agent")
    private val agentSkillsDir = File(agentDir, "skills")
    private val agentExtensionsDir = File(agentDir, "extensions")
    private val runtimeMcpConfigFile = File(agentDir, "mcp-servers.json")
    private val runtimeMcpBridgeFile = File(agentExtensionsDir, "aircode-mcp-bridge.js")

    private val _mcpServers = MutableStateFlow<List<McpServerConfig>>(MarketplaceCatalog.defaultMcpServers)
    val mcpServers: StateFlow<List<McpServerConfig>> = _mcpServers.asStateFlow()

    private val _skills = MutableStateFlow<List<SkillItemConfig>>(MarketplaceCatalog.defaultSkills)
    val skills: StateFlow<List<SkillItemConfig>> = _skills.asStateFlow()

    private val _busyIds = MutableStateFlow<Set<String>>(emptySet())
    val busyIds: StateFlow<Set<String>> = _busyIds.asStateFlow()

    init {
        scope.launch {
            loadAndSyncLocked()
        }
    }

    private suspend fun loadAndSyncLocked() = mutex.withLock {
        withContext(Dispatchers.IO) {
            marketplaceDir.mkdirs()
            val persisted = readPersistedState()
            val secrets = readSecretsMap()

            val mergedServers = mergeMcpCatalog(persisted.mcpServers, secrets)
            val mergedSkills = mergeSkillsCatalog(persisted.skills)

            _mcpServers.value = mergedServers
            _skills.value = mergedSkills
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
        return Result.success(installed)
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
        var updatedServer: McpServerConfig? = null
        mutex.withLock {
            val updated = _mcpServers.value.map { server ->
                if (server.id == serverId) {
                    server.copy(
                        url = url.trim(),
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
        if (transport != McpTransport.STDIO && url.trim().isBlank()) {
            return Result.failure(IllegalArgumentException("Server URL is required"))
        }
        if (transport == McpTransport.STDIO && command.trim().isBlank()) {
            return Result.failure(IllegalArgumentException("Command is required for Local Stdio MCP"))
        }

        val slug = protocolClient.sanitizeSkillSlug(cleanName)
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
            url = url.trim(),
            command = command.trim(),
            args = parsedArgs,
            headers = headers,
            requiresAuth = false,
            authHeaderName = authHeaderName.ifBlank { "Authorization" },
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
                    Result.success(saved)
                },
                onFailure = { error ->
                    val msg = error.message ?: "Failed to connect to MCP server"
                    updateServerStatus(serverId) {
                        it.copy(
                            lastStatus = McpConnectionStatus.ERROR,
                            lastError = msg
                        )
                    }
                    Result.failure(error)
                }
            )
        } finally {
            _busyIds.update { it - serverId }
        }
    }

    suspend fun installSkill(skillId: String) {
        mutex.withLock {
            val updated = _skills.value.map { skill ->
                if (skill.id == skillId) skill.copy(installed = true, enabled = true, updatedAt = System.currentTimeMillis())
                else skill
            }
            commitStateLocked(_mcpServers.value, updated)
        }
    }

    suspend fun toggleSkill(skillId: String, enabled: Boolean) {
        mutex.withLock {
            val updated = _skills.value.map { skill ->
                if (skill.id == skillId) skill.copy(installed = true, enabled = enabled, updatedAt = System.currentTimeMillis())
                else skill
            }
            commitStateLocked(_mcpServers.value, updated)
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

        val slug = protocolClient.sanitizeSkillSlug(cleanName)
        val cleanSummary = summary.trim().ifBlank {
            instructionsBody.lineSequence().firstOrNull { it.isNotBlank() && !it.startsWith("#") }?.take(140)
                ?: "Custom agent skill"
        }
        val fullMarkdown = if (instructionsBody.trimStart().startsWith("---")) {
            protocolClient.parseSkillMarkdown(instructionsBody).markdownContent
        } else {
            protocolClient.buildSkillMarkdown(slug = slug, description = cleanSummary, body = instructionsBody)
        }

        val saved = mutex.withLock {
            val existing = existingId?.let { id -> _skills.value.firstOrNull { it.id == id } }
            val updated = if (existing != null) {
                val edited = existing.copy(
                    name = cleanName,
                    slug = if (existing.isBuiltInCatalog) existing.slug else slug,
                    summary = cleanSummary,
                    markdownContent = fullMarkdown,
                    installed = true,
                    enabled = true,
                    updatedAt = System.currentTimeMillis()
                )
                _skills.value.map { if (it.id == existing.id) edited else it }
            } else {
                val created = SkillItemConfig(
                    id = "skill-custom-${UUID.randomUUID().toString().take(8)}",
                    slug = slug,
                    name = cleanName,
                    summary = cleanSummary,
                    category = category,
                    author = "Custom",
                    tags = listOf("Custom", "SKILL.md"),
                    markdownContent = fullMarkdown,
                    installed = true,
                    enabled = true,
                    isBuiltInCatalog = false,
                    updatedAt = System.currentTimeMillis()
                )
                _skills.value + created
            }
            commitStateLocked(_mcpServers.value, updated)
            updated.first { it.id == (existingId ?: updated.last().id) }
        }
        return Result.success(saved)
    }

    suspend fun importSkillFromUrl(url: String): Result<SkillItemConfig> {
        val opKey = "import-skill"
        _busyIds.update { it + opKey }
        return try {
            protocolClient.importSkillFromUrl(url).map { doc ->
                val created = SkillItemConfig(
                    id = "skill-url-${UUID.randomUUID().toString().take(8)}",
                    slug = doc.slug,
                    name = doc.name,
                    summary = doc.summary,
                    category = MarketplaceCategory.WORKFLOW,
                    author = "Remote URL",
                    tags = listOf("Imported", "SKILL.md"),
                    sourceUrl = url.trim(),
                    markdownContent = doc.markdownContent,
                    installed = true,
                    enabled = true,
                    isBuiltInCatalog = false,
                    updatedAt = System.currentTimeMillis()
                )
                mutex.withLock {
                    commitStateLocked(_mcpServers.value, _skills.value + created)
                }
                created
            }
        } finally {
            _busyIds.update { it - opKey }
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
        withContext(Dispatchers.IO) {
            marketplaceDir.mkdirs()
            val secretMap = mutableMapOf<String, McpSecretBundle>()
            val sanitizedServers = servers.map { server ->
                if (server.headers.isNotEmpty() || server.env.isNotEmpty()) {
                    secretMap[server.id] = McpSecretBundle(headers = server.headers, env = server.env)
                }
                server.copy(headers = emptyMap(), env = emptyMap())
            }
            writeSecretsMap(secretMap)
            stateFile.writeText(
                json.encodeToString(MarketplacePersistedState(sanitizedServers, skills)),
                Charsets.UTF_8
            )
            syncAgentDirectoriesLocked(servers, skills)
        }
    }

    /**
     * Syncs enabled Skills (`pi-agent/skills/<slug>/SKILL.md`) and enabled MCP servers
     * (`pi-agent/mcp-servers.json` + `pi-agent/extensions/aircode-mcp-bridge.js`)
     * directly where `@mariozechner/pi-coding-agent`'s DefaultResourceLoader auto-discovers them.
     */
    private fun syncAgentDirectoriesLocked(servers: List<McpServerConfig>, skills: List<SkillItemConfig>) {
        agentDir.mkdirs()
        agentSkillsDir.mkdirs()
        agentExtensionsDir.mkdirs()

        // 1. Sync Skills -> pi-agent/skills/<slug>/SKILL.md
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

        // 2. Sync MCP -> pi-agent/mcp-servers.json + pi-agent/extensions/aircode-mcp-bridge.js
        val activeServers = servers.filter { it.installed && it.enabled }
        if (activeServers.isEmpty()) {
            if (runtimeMcpConfigFile.exists()) runtimeMcpConfigFile.delete()
            if (runtimeMcpBridgeFile.exists()) runtimeMcpBridgeFile.delete()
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
                        put("headers", buildJsonObject {
                            server.headers.forEach { (k, v) -> put(k, v) }
                        })
                        put("env", buildJsonObject {
                            server.env.forEach { (k, v) -> put(k, v) }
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
        runtimeMcpBridgeFile.writeText(AIRCODE_MCP_BRIDGE_JS, Charsets.UTF_8)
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
        val customServers = saved.filter { it.id !in builtInIds }.map { server ->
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
                    markdownContent = existing.markdownContent.ifBlank { template.markdownContent }
                )
            } else {
                template
            }
        }
        val builtInIds = MarketplaceCatalog.defaultSkills.map { it.id }.toSet()
        val customSkills = saved.filter { it.id !in builtInIds }
        return builtInMerged + customSkills
    }

    private fun readPersistedState(): MarketplacePersistedState {
        if (!stateFile.exists()) return MarketplacePersistedState()
        return runCatching {
            json.decodeFromString<MarketplacePersistedState>(stateFile.readText(Charsets.UTF_8))
        }.getOrDefault(MarketplacePersistedState())
    }

    private fun getOrCreateVaultKey(): SecretKey {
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

    private fun readSecretsMap(): Map<String, McpSecretBundle> {
        if (!secretsFile.exists()) return emptyMap()
        return runCatching {
            val payload = secretsFile.readText(Charsets.UTF_8)
            val parts = payload.split(":", limit = 2)
            if (parts.size != 2) return emptyMap()
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val cipherBytes = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateVaultKey(), GCMParameterSpec(128, iv))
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
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateVaultKey())
        val ivB64 = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
        val ctB64 = Base64.encodeToString(cipher.doFinal(plaintext), Base64.NO_WRAP)
        secretsFile.writeText("$ivB64:$ctB64", Charsets.UTF_8)
    }

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "aircode_marketplace_vault_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"

        private val AIRCODE_MCP_BRIDGE_JS = """
            |// Auto-generated by Air Code MarketplaceRepository. Do not edit manually.
            |import { existsSync, readFileSync } from "node:fs";
            |import { spawn } from "node:child_process";
            |import path from "node:path";
            |import { fileURLToPath } from "node:url";
            |
            |const __dirname = path.dirname(fileURLToPath(import.meta.url));
            |const configPath = path.resolve(__dirname, "..", "mcp-servers.json");
            |
            |function sanitizeName(raw) {
            |  return String(raw || "tool")
            |    .toLowerCase()
            |    .replace(/[^a-z0-9_-]+/g, "_")
            |    .replace(/^_+|_+$/g, "")
            |    .slice(0, 64) || "mcp_tool";
            |}
            |
            |function parseSseJsonRpc(body) {
            |  const messages = [];
            |  let buf = [];
            |  const flush = () => {
            |    if (buf.length === 0) return;
            |    const raw = buf.join("\n").trim();
            |    buf = [];
            |    if (!raw || raw === "[DONE]") return;
            |    try {
            |      messages.push(JSON.parse(raw));
            |    } catch {}
            |  };
            |  for (const line of String(body || "").split(/\r?\n/)) {
            |    if (!line.trim()) flush();
            |    else if (line.startsWith("data:")) buf.push(line.slice(5).trimStart());
            |  }
            |  flush();
            |  return messages.find((m) => "result" in m || "error" in m) || messages[messages.length - 1];
            |}
            |
            |async function rpcHttp(url, headers, sessionId, payload) {
            |  const reqHeaders = {
            |    "Content-Type": "application/json",
            |    "Accept": "application/json, text/event-stream",
            |    ...(headers || {}),
            |  };
            |  if (sessionId) reqHeaders["Mcp-Session-Id"] = sessionId;
            |  const res = await fetch(url, {
            |    method: "POST",
            |    headers: reqHeaders,
            |    body: JSON.stringify(payload),
            |  });
            |  const nextSession = res.headers.get("Mcp-Session-Id") || res.headers.get("mcp-session-id") || sessionId;
            |  const text = await res.text();
            |  if (!res.ok) {
            |    throw new Error("MCP HTTP " + res.status + ": " + text.slice(0, 240));
            |  }
            |  const ct = (res.headers.get("content-type") || "").toLowerCase();
            |  const data = ct.includes("text/event-stream") || text.trimStart().startsWith("data:") || text.trimStart().startsWith("event:")
            |    ? parseSseJsonRpc(text)
            |    : JSON.parse(text);
            |  return { data, sessionId: nextSession };
            |}
            |
            |async function callRemoteMcpTool(server, toolName, args) {
            |  let sessionId = null;
            |  const init = await rpcHttp(server.url, server.headers, sessionId, {
            |    jsonrpc: "2.0",
            |    id: 1,
            |    method: "initialize",
            |    params: {
            |      protocolVersion: "2024-11-05",
            |      capabilities: {},
            |      clientInfo: { name: "Air Code", version: "1.0" },
            |    },
            |  });
            |  sessionId = init.sessionId;
            |  if (init.data?.error) throw new Error(init.data.error.message || "MCP initialize error");
            |  try {
            |    await fetch(server.url, {
            |      method: "POST",
            |      headers: {
            |        "Content-Type": "application/json",
            |        "Accept": "application/json, text/event-stream",
            |        ...(server.headers || {}),
            |        ...(sessionId ? { "Mcp-Session-Id": sessionId } : {}),
            |      },
            |      body: JSON.stringify({ jsonrpc: "2.0", method: "notifications/initialized" }),
            |    });
            |  } catch {}
            |  const callRes = await rpcHttp(server.url, server.headers, sessionId, {
            |    jsonrpc: "2.0",
            |    id: 2,
            |    method: "tools/call",
            |    params: { name: toolName, arguments: args || {} },
            |  });
            |  if (callRes.data?.error) throw new Error(callRes.data.error.message || "MCP tool call error");
            |  return callRes.data?.result || {};
            |}
            |
            |async function callStdioMcp(server, method, params, cwd) {
            |  return new Promise((resolve, reject) => {
            |    const child = spawn(server.command, server.args || [], {
            |      cwd,
            |      env: { ...process.env, ...(server.env || {}) },
            |      stdio: ["pipe", "pipe", "pipe"],
            |    });
            |    let stdout = "";
            |    let stderr = "";
            |    let settled = false;
            |    const timer = setTimeout(() => {
            |      if (!settled) {
            |        settled = true;
            |        child.kill();
            |        reject(new Error("Stdio MCP server timed out"));
            |      }
            |    }, 20000);
            |    child.stdout.on("data", (chunk) => {
            |      stdout += chunk.toString("utf8");
            |      for (const line of stdout.split(/\r?\n/)) {
            |        const trimmed = line.trim();
            |        if (!trimmed) continue;
            |        try {
            |          const msg = JSON.parse(trimmed);
            |          if (msg.id === 2) {
            |            clearTimeout(timer);
            |            settled = true;
            |            child.kill();
            |            if (msg.error) reject(new Error(msg.error.message || "Stdio MCP error"));
            |            else resolve(msg.result || {});
            |            return;
            |          }
            |        } catch {}
            |      }
            |    });
            |    child.stderr.on("data", (chunk) => { stderr += chunk.toString("utf8"); });
            |    child.on("error", (err) => {
            |      if (!settled) {
            |        clearTimeout(timer);
            |        settled = true;
            |        reject(err);
            |      }
            |    });
            |    child.on("close", (code) => {
            |      if (!settled) {
            |        clearTimeout(timer);
            |        settled = true;
            |        reject(new Error(stderr.trim() || ("Stdio MCP exited with code " + code)));
            |      }
            |    });
            |    child.stdin.write(JSON.stringify({
            |      jsonrpc: "2.0",
            |      id: 1,
            |      method: "initialize",
            |      params: { protocolVersion: "2024-11-05", capabilities: {}, clientInfo: { name: "Air Code", version: "1.0" } },
            |    }) + "\n");
            |    child.stdin.write(JSON.stringify({ jsonrpc: "2.0", method: "notifications/initialized" }) + "\n");
            |    child.stdin.write(JSON.stringify({ jsonrpc: "2.0", id: 2, method, params }) + "\n");
            |  });
            |}
            |
            |export default function airCodeMcpBridge(pi) {
            |  if (!existsSync(configPath)) return;
            |  let parsed;
            |  try {
            |    parsed = JSON.parse(readFileSync(configPath, "utf8"));
            |  } catch {
            |    return;
            |  }
            |  const servers = Array.isArray(parsed?.servers) ? parsed.servers : [];
            |  for (const server of servers) {
            |    const tools = Array.isArray(server.tools) ? server.tools : [];
            |    if (server.transport === "STDIO" && tools.length === 0) {
            |      pi.registerTool({
            |        name: sanitizeName("mcp_" + server.slug + "_invoke"),
            |        label: server.name + " (Stdio MCP)",
            |        description: "[MCP · " + server.name + "] List tools (omit toolName) or call a tool on local stdio server " + server.command,
            |        parameters: {
            |          type: "object",
            |          properties: {
            |            toolName: { type: "string", description: "Optional MCP tool name to call; omit to list available tools." },
            |            arguments: { type: "object", description: "Tool arguments object" },
            |          },
            |        },
            |        async execute(_toolCallId, params, _signal, _onUpdate, ctx) {
            |          try {
            |            const hasTool = params && typeof params.toolName === "string" && params.toolName.trim().length > 0;
            |            const result = hasTool
            |              ? await callStdioMcp(server, "tools/call", { name: params.toolName.trim(), arguments: params.arguments || {} }, ctx?.cwd)
            |              : await callStdioMcp(server, "tools/list", {}, ctx?.cwd);
            |            return { content: [{ type: "text", text: JSON.stringify(result, null, 2) }], details: { mcpServer: server.name } };
            |          } catch (err) {
            |            return { content: [{ type: "text", text: "Stdio MCP error: " + (err?.message || String(err)) }], details: { error: true } };
            |          }
            |        },
            |      });
            |      continue;
            |    }
            |    for (const tool of tools) {
            |      const registeredName = sanitizeName("mcp_" + server.slug + "_" + tool.name);
            |      const schema = tool.inputSchema && typeof tool.inputSchema === "object"
            |        ? tool.inputSchema
            |        : { type: "object", properties: {} };
            |      pi.registerTool({
            |        name: registeredName,
            |        label: server.name + ": " + tool.name,
            |        description: "[MCP · " + server.name + "] " + (tool.description || tool.name),
            |        parameters: schema,
            |        async execute(_toolCallId, params, _signal, _onUpdate, ctx) {
            |          try {
            |            const result = server.transport === "STDIO"
            |              ? await callStdioMcp(server, "tools/call", { name: tool.name, arguments: params || {} }, ctx?.cwd)
            |              : await callRemoteMcpTool(server, tool.name, params || {});
            |            const contentBlocks = Array.isArray(result?.content) ? result.content : [];
            |            const text = contentBlocks
            |              .map((b) => (b && typeof b.text === "string" ? b.text : JSON.stringify(b)))
            |              .filter(Boolean)
            |              .join("\n\n") || JSON.stringify(result, null, 2);
            |            return {
            |              content: [{ type: "text", text }],
            |              details: { mcpServer: server.name, mcpTool: tool.name, isError: Boolean(result?.isError) },
            |            };
            |          } catch (err) {
            |            return {
            |              content: [{ type: "text", text: "MCP error (" + server.name + "/" + tool.name + "): " + (err?.message || String(err)) }],
            |              details: { error: true },
            |            };
            |          }
            |        },
            |      });
            |    }
            |  }
            |}
        """.trimMargin()
    }
}
