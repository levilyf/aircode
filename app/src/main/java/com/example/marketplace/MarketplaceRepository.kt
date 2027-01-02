package com.example.marketplace

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.example.domain.AgentRuntime
import com.example.runtime.AgentRuntimeStatus
import com.example.runtime.AgentStreamEvent
import com.example.runtime.McpServerSecrets
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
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
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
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
    val env: Map<String, String> = emptyMap(),
    val oauth: McpOAuthSecretState? = null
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
    private val oauthClient: McpOAuthClient = McpOAuthClient(),
    private val agentRuntime: AgentRuntime? = null,
    private val keyProvider: MarketplaceKeyProvider = AndroidKeyStoreKeyProvider(),
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    autoLoad: Boolean = true
) {
    constructor(
        context: Context,
        protocolClient: McpProtocolClient = McpProtocolClient(),
        discoveryClient: MarketplaceDiscoveryClient = MarketplaceDiscoveryClient(protocolClient = protocolClient),
        oauthClient: McpOAuthClient = McpOAuthClient(),
        agentRuntime: AgentRuntime? = null,
        keyProvider: MarketplaceKeyProvider = AndroidKeyStoreKeyProvider()
    ) : this(
        filesDir = context.filesDir,
        protocolClient = protocolClient,
        discoveryClient = discoveryClient,
        oauthClient = oauthClient,
        agentRuntime = agentRuntime,
        keyProvider = keyProvider,
        autoLoad = true
    )

    private sealed interface SecretsReadOutcome {
        data class Success(val secrets: Map<String, McpSecretBundle>) : SecretsReadOutcome
        data class Failed(val message: String, val cause: Throwable? = null) : SecretsReadOutcome
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val refreshMutex = Mutex()
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    private val marketplaceDir = File(filesDir, "marketplace")
    private val stateFile = File(marketplaceDir, "marketplace_state.json")
    private val secretsFile = File(marketplaceDir, "marketplace_secrets.enc")
    private val piOAuthStatesFile = File(marketplaceDir, "marketplace_mcp_oauth_states.enc")
    private val pendingOAuthFile = File(marketplaceDir, "marketplace_pending_oauth.enc")
    private val initialLoadComplete = CompletableDeferred<Unit>()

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

    private val _secretsDecryptionError = MutableStateFlow<String?>(null)
    val secretsDecryptionError: StateFlow<String?> = _secretsDecryptionError.asStateFlow()

    private val _reauthNotices = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val reauthNotices: SharedFlow<String> = _reauthNotices.asSharedFlow()

    @Volatile
    private var secretsLockedDueToError = false

    @Volatile
    private var latestRuntimeSecrets: Map<String, McpServerSecrets> = emptyMap()

    @Volatile
    private var latestPiOAuthStates: JsonObject = buildJsonObject {}

    init {
        if (autoLoad) {
            scope.launch {
                loadAndSync()
            }
        }
        agentRuntime?.let { runtime ->
            scope.launch {
                runtime.events.collect { event ->
                    when (event) {
                        is AgentStreamEvent.McpOAuthStateChanged -> {
                            persistPiOAuthStates(event.states)
                        }
                        is AgentStreamEvent.McpServersStatus -> {
                            applyRuntimeServerStatuses(event.servers)
                        }
                        else -> Unit
                    }
                }
            }
        }
    }

    fun getPiOAuthStatesSnapshot(): JsonObject = latestPiOAuthStates

    fun getRuntimeSecretsSnapshot(): Map<String, McpServerSecrets> = latestRuntimeSecrets

    suspend fun getFreshRuntimeSecretsSnapshot(): Map<String, McpServerSecrets> {
        refreshExpiringOAuthTokens()
        return latestRuntimeSecrets
    }

    suspend fun awaitLoaded() {
        initialLoadComplete.await()
    }

    suspend fun loadAndSync() = mutex.withLock {
        try {
            withContext(Dispatchers.IO) {
                marketplaceDir.mkdirs()
                val persisted = readPersistedState()
                val secrets = when (val outcome = readSecretsOutcomeLocked()) {
                    is SecretsReadOutcome.Success -> {
                        secretsLockedDueToError = false
                        _secretsDecryptionError.value = null
                        outcome.secrets
                    }
                    is SecretsReadOutcome.Failed -> {
                        secretsLockedDueToError = true
                        _secretsDecryptionError.value = outcome.message
                        emptyMap()
                    }
                }

                val mergedServers = mergeMcpCatalog(persisted.mcpServers, secrets)
                val mergedSkills = mergeSkillsCatalog(persisted.skills)
                latestPiOAuthStates = readPiOAuthStatesLocked()

                _mcpServers.value = mergedServers
                _skills.value = mergedSkills
                latestRuntimeSecrets = buildRuntimeSecretsMap(mergedServers)
                syncAgentDirectoriesLocked(mergedServers, mergedSkills)
            }
        } finally {
            initialLoadComplete.complete(Unit)
        }
    }

    suspend fun savePendingPiOAuthSession(session: PendingPiOAuthSession) {
        mutex.withLock {
            withContext(Dispatchers.IO) {
                marketplaceDir.mkdirs()
                if (!secretsLockedDueToError) {
                    val now = clockMs()
                    val existing = readPendingPiOAuthSessionsLocked(maxAgeMs = PENDING_OAUTH_TTL_MS, nowMs = now)
                        .toMutableMap()
                    existing[session.expectedState] = session
                    writePendingPiOAuthSessionsLocked(existing)
                }
            }
        }
    }

    suspend fun loadAllPendingPiOAuthSessions(
        maxAgeMs: Long = PENDING_OAUTH_TTL_MS
    ): Map<String, PendingPiOAuthSession> = mutex.withLock {
        withContext(Dispatchers.IO) {
            val now = clockMs()
            val sessions = readPendingPiOAuthSessionsLocked(maxAgeMs = maxAgeMs, nowMs = now)
            if (pendingOAuthFile.exists() && sessions.isEmpty()) {
                pendingOAuthFile.delete()
            }
            sessions
        }
    }

    suspend fun loadPendingPiOAuthSession(maxAgeMs: Long = PENDING_OAUTH_TTL_MS): PendingPiOAuthSession? =
        loadAllPendingPiOAuthSessions(maxAgeMs).values.maxByOrNull { it.createdAtEpochMs }

    suspend fun loadPendingPiOAuthSessionByState(
        state: String,
        maxAgeMs: Long = PENDING_OAUTH_TTL_MS
    ): PendingPiOAuthSession? {
        val cleanState = state.trim()
        if (cleanState.isEmpty()) return null
        return loadAllPendingPiOAuthSessions(maxAgeMs)[cleanState]
    }

    suspend fun consumePendingPiOAuthSessionByState(
        state: String,
        maxAgeMs: Long = PENDING_OAUTH_TTL_MS
    ): PendingPiOAuthSession? = mutex.withLock {
        withContext(Dispatchers.IO) {
            val cleanState = state.trim()
            if (cleanState.isEmpty()) return@withContext null
            val existing = readPendingPiOAuthSessionsLocked(maxAgeMs = maxAgeMs, nowMs = clockMs())
                .toMutableMap()
            val match = existing.remove(cleanState)
            writePendingPiOAuthSessionsLocked(existing)
            match
        }
    }

    suspend fun clearPendingPiOAuthSession(state: String? = null) {
        mutex.withLock {
            withContext(Dispatchers.IO) {
                if (state.isNullOrBlank()) {
                    if (pendingOAuthFile.exists()) pendingOAuthFile.delete()
                    return@withContext
                }
                val existing = readPendingPiOAuthSessionsLocked(maxAgeMs = PENDING_OAUTH_TTL_MS, nowMs = clockMs())
                    .toMutableMap()
                existing.remove(state.trim())
                writePendingPiOAuthSessionsLocked(existing)
            }
        }
    }

    private fun readPendingPiOAuthSessionsLocked(
        maxAgeMs: Long,
        nowMs: Long
    ): Map<String, PendingPiOAuthSession> {
        if (!pendingOAuthFile.exists()) return emptyMap()
        val plaintext = runCatching {
            val payload = pendingOAuthFile.readText(Charsets.UTF_8)
            val parts = payload.split(":", limit = 2)
            if (parts.size != 2) return@runCatching null
            val iv = decodeBase64(parts[0])
            val cipherBytes = decodeBase64(parts[1])
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, keyProvider.getOrCreateSecretKey(), GCMParameterSpec(128, iv))
            cipher.doFinal(cipherBytes).toString(Charsets.UTF_8)
        }.getOrNull() ?: return emptyMap()

        val decodedMap: Map<String, PendingPiOAuthSession> =
            runCatching { json.decodeFromString<Map<String, PendingPiOAuthSession>>(plaintext) }
                .getOrElse {
                    // Backward-compatible read for pre-existing single-object payloads.
                    runCatching {
                        val single = json.decodeFromString<PendingPiOAuthSession>(plaintext)
                        mapOf(single.expectedState to single)
                    }.getOrDefault(emptyMap())
                }

        return decodedMap.filterValues { session ->
            session.expectedState.isNotBlank() && nowMs - session.createdAtEpochMs <= maxAgeMs
        }
    }

    private fun writePendingPiOAuthSessionsLocked(sessions: Map<String, PendingPiOAuthSession>) {
        if (sessions.isEmpty()) {
            if (pendingOAuthFile.exists()) pendingOAuthFile.delete()
            return
        }
        val plaintext = json.encodeToString(sessions).toByteArray(Charsets.UTF_8)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, keyProvider.getOrCreateSecretKey())
        val ivB64 = encodeBase64(cipher.iv)
        val ctB64 = encodeBase64(cipher.doFinal(plaintext))
        pendingOAuthFile.writeText("$ivB64:$ctB64", Charsets.UTF_8)
    }

    suspend fun persistPiOAuthStates(states: JsonObject) {
        mutex.withLock {
            withContext(Dispatchers.IO) {
                marketplaceDir.mkdirs()
                latestPiOAuthStates = states
                if (!secretsLockedDueToError) {
                    writePiOAuthStatesLocked(states)
                }
            }
        }
    }

    suspend fun applyRuntimeServerStatuses(serversArray: JsonArray) {
        val statusById = mutableMapOf<String, JsonObject>()
        serversArray.forEach { item ->
            val obj = item as? JsonObject ?: return@forEach
            val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@forEach
            statusById[id] = obj
        }
        if (statusById.isEmpty()) return

        mutex.withLock {
            var changed = false
            val updated = _mcpServers.value.map { server ->
                val st = statusById[server.id] ?: return@map server
                val stateStr = st["state"]?.jsonPrimitive?.contentOrNull
                val mappedStatus = when (stateStr) {
                    "connected" -> McpConnectionStatus.CONNECTED
                    "connecting" -> McpConnectionStatus.CONNECTING
                    "failed" -> McpConnectionStatus.ERROR
                    else -> McpConnectionStatus.DISCONNECTED
                }
                val needsAuth = stateStr == "needs-auth"
                val hasTokens = st["hasStoredTokens"]?.jsonPrimitive?.booleanOrNull ?: server.hasOAuthTokens
                val hasRes = st["hasResources"]?.jsonPrimitive?.booleanOrNull ?: server.hasResources
                val legacyWarn = st["legacySseWarning"]?.jsonPrimitive?.contentOrNull
                val errText = st["error"]?.jsonPrimitive?.contentOrNull
                val toolsArr = st["tools"] as? JsonArray
                val liveTools = toolsArr?.mapNotNull { elem ->
                    val tObj = elem as? JsonObject ?: return@mapNotNull null
                    val tName = tObj["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                    McpToolInfo(
                        name = tName,
                        description = tObj["description"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        inputSchemaJson = tObj["inputSchema"]?.toString()
                            ?: "{\"type\":\"object\",\"properties\":{}}"
                    )
                }
                val nextTools = when {
                    mappedStatus == McpConnectionStatus.CONNECTED && liveTools != null -> liveTools
                    stateStr == "disabled" || needsAuth -> emptyList()
                    else -> server.discoveredTools
                }
                val next = server.copy(
                    lastStatus = mappedStatus,
                    lastError = errText,
                    needsReauth = needsAuth,
                    hasOAuthTokens = hasTokens,
                    hasResources = hasRes,
                    legacySseWarning = legacyWarn,
                    discoveredTools = nextTools,
                    lastSyncedAt = if (mappedStatus == McpConnectionStatus.CONNECTED) clockMs() else server.lastSyncedAt
                )
                if (next != server) changed = true
                next
            }
            if (changed) {
                _mcpServers.value = updated
            }
        }
    }

    suspend fun syncRuntimeMcpState() {
        val runtime = agentRuntime ?: return
        if (runtime.status.value == AgentRuntimeStatus.READY) {
            runtime.syncMcpOAuthStates(latestPiOAuthStates)
            runtime.syncMcpSecrets(latestRuntimeSecrets)
        }
    }

    suspend fun retryDecryptSecrets(): Result<Unit> {
        loadAndSync()
        val err = _secretsDecryptionError.value
        return if (err != null) Result.failure(IllegalStateException(err)) else Result.success(Unit)
    }

    suspend fun resetCorruptedSecretsFile() {
        mutex.withLock {
            withContext(Dispatchers.IO) {
                if (secretsFile.exists()) {
                    secretsFile.delete()
                }
                if (piOAuthStatesFile.exists()) {
                    piOAuthStatesFile.delete()
                }
                if (pendingOAuthFile.exists()) {
                    pendingOAuthFile.delete()
                }
                latestPiOAuthStates = buildJsonObject {}
                secretsLockedDueToError = false
                _secretsDecryptionError.value = null
            }
        }
        loadAndSync()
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
        trustedByUser: Boolean = true,
        oauthSecret: McpOAuthSecretState? = null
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

        if ((headers.isNotEmpty() || oauthSecret != null) && secretsLockedDueToError) {
            return Result.failure(
                IllegalStateException(
                    _secretsDecryptionError.value
                        ?: "Encrypted secrets file could not be decrypted and will not be overwritten."
                )
            )
        }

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
            enabled = false, // Off until the user switches it on
            isBuiltInCatalog = false,
            needsReauth = false,
            oauthSecret = oauthSecret
        )

        mutex.withLock {
            commitStateLocked(_mcpServers.value + created, _skills.value)
        }
        return testAndDiscoverMcpServer(created.id)
    }

    suspend fun saveOAuthAuthorization(
        session: PendingMcpOAuthSession,
        token: McpOAuthTokenResult
    ): Result<McpServerConfig> = persistOAuthAuthorization(
        listing = session.listing,
        existingServerId = session.existingServerId,
        metadata = session.metadata,
        clientId = session.clientId,
        clientSecret = session.clientSecret,
        token = token
    )

    suspend fun saveDeviceOAuthAuthorization(
        start: McpDeviceAuthStart,
        token: McpOAuthTokenResult
    ): Result<McpServerConfig> = persistOAuthAuthorization(
        listing = start.listing,
        existingServerId = start.existingServerId,
        metadata = start.metadata,
        clientId = start.clientId,
        clientSecret = start.clientSecret,
        token = token
    )

    private suspend fun persistOAuthAuthorization(
        listing: RemoteMcpListing?,
        existingServerId: String?,
        metadata: McpOAuthMetadata,
        clientId: String,
        clientSecret: String?,
        token: McpOAuthTokenResult
    ): Result<McpServerConfig> {
        if (secretsLockedDueToError) {
            return Result.failure(
                IllegalStateException(
                    _secretsDecryptionError.value
                        ?: "Encrypted secrets file could not be decrypted and will not be overwritten."
                )
            )
        }
        val authValue = token.toAuthorizationHeaderValue()
        val expiresAtEpochMs = token.expiresInSeconds?.takeIf { it > 0 }?.let { clockMs() + it * 1000L }
        val oauthState = McpOAuthSecretState(
            refreshToken = token.refreshToken,
            expiresAtEpochMs = expiresAtEpochMs,
            tokenEndpoint = metadata.tokenEndpoint,
            clientId = clientId,
            clientSecret = clientSecret,
            resourceUrl = metadata.resourceUrl,
            scope = token.scope ?: metadata.scopes.joinToString(" ").ifBlank { null },
            tokenEndpointAuthMethods = metadata.tokenEndpointAuthMethodsSupported
        )
        return when {
            listing != null -> installDiscoveredMcpServer(
                listing = listing,
                authHeaderName = "Authorization",
                authHeaderValue = authValue,
                trustedByUser = true,
                oauthSecret = oauthState
            )
            existingServerId != null -> {
                var target: McpServerConfig? = null
                mutex.withLock {
                    val existing = _mcpServers.value.firstOrNull { it.id == existingServerId }
                        ?: return Result.failure(IllegalStateException("MCP server was removed before OAuth completed."))
                    val updatedHeaders = existing.headers + ("Authorization" to authValue)
                    val mergedRefresh = oauthState.refreshToken ?: existing.oauthSecret?.refreshToken
                    val updated = _mcpServers.value.map { server ->
                        if (server.id == existing.id) {
                            server.copy(
                                headers = updatedHeaders,
                                installed = true,
                                enabled = true,
                                needsReauth = false,
                                lastError = null,
                                oauthSecret = oauthState.copy(refreshToken = mergedRefresh)
                            ).also { target = it }
                        } else server
                    }
                    commitStateLocked(updated, _skills.value)
                }
                val saved = target ?: return Result.failure(IllegalStateException("MCP server not found"))
                if (saved.transport != McpTransport.STDIO) {
                    testAndDiscoverMcpServer(saved.id)
                } else {
                    pushRuntimeUpdates()
                    Result.success(saved)
                }
            }
            else -> Result.failure(IllegalStateException("Missing MCP server target."))
        }
    }

    /**
     * Records a server authorized through Pi 1.12.0's official split-half OAuth flow.
     * Tokens remain exclusively inside Pi's in-memory `McpOAuthCredentialStore` (mirrored encrypted
     * to `marketplace_mcp_oauth_states.enc` via Android Keystore). Only non-secret metadata and an
     * optional confidential `clientSecret` are saved locally.
     */
    suspend fun savePiOAuthConnection(
        listing: RemoteMcpListing?,
        existingServerId: String?,
        clientId: String?,
        clientSecret: String?,
        scope: String?,
        authServerMetadataUrl: String? = null
    ): Result<McpServerConfig> {
        val cleanClientId = clientId?.trim()?.takeIf { it.isNotEmpty() }
        val cleanClientSecret = clientSecret?.trim()?.takeIf { it.isNotEmpty() }
        val cleanScope = scope?.trim()?.takeIf { it.isNotEmpty() }
        val cleanMetaUrl = authServerMetadataUrl?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanClientSecret != null && secretsLockedDueToError) {
            return Result.failure(
                IllegalStateException(
                    _secretsDecryptionError.value
                        ?: "Encrypted secrets file could not be decrypted and will not be overwritten."
                )
            )
        }
        val secretHolder = if (cleanClientSecret != null) {
            McpOAuthSecretState(clientId = cleanClientId.orEmpty(), clientSecret = cleanClientSecret)
        } else null

        var target: McpServerConfig? = null
        mutex.withLock {
            val updatedList = when {
                existingServerId != null -> {
                    _mcpServers.value.map { server ->
                        if (server.id == existingServerId) {
                            server.copy(
                                installed = true,
                                enabled = true,
                                needsReauth = false,
                                hasOAuthTokens = true,
                                lastError = null,
                                oauthClientId = cleanClientId ?: server.oauthClientId,
                                oauthScope = cleanScope ?: server.oauthScope,
                                oauthAuthServerMetadataUrl = cleanMetaUrl ?: server.oauthAuthServerMetadataUrl,
                                oauthSecret = secretHolder ?: server.oauthSecret
                            ).also { target = it }
                        } else server
                    }
                }
                listing != null -> {
                    val validatedUrl = runCatching {
                        MarketplaceSecurity.validateRemoteUrl(listing.endpoint, requireHttps = true)
                    }.getOrElse { return Result.failure(it) }
                    val existingByUrl = _mcpServers.value.firstOrNull {
                        it.installed && it.url.equals(validatedUrl, ignoreCase = true)
                    }
                    if (existingByUrl != null) {
                        _mcpServers.value.map { server ->
                            if (server.id == existingByUrl.id) {
                                server.copy(
                                    enabled = true,
                                    needsReauth = false,
                                    hasOAuthTokens = true,
                                    lastError = null,
                                    oauthClientId = cleanClientId ?: server.oauthClientId,
                                    oauthScope = cleanScope ?: server.oauthScope,
                                    oauthAuthServerMetadataUrl = cleanMetaUrl ?: server.oauthAuthServerMetadataUrl,
                                    oauthSecret = secretHolder ?: server.oauthSecret
                                ).also { target = it }
                            } else server
                        }
                    } else {
                        val slug = uniqueMcpSlug(protocolClient.sanitizeSkillSlug(listing.name.ifBlank { listing.id }))
                        val created = McpServerConfig(
                            id = "mcp-reg-${protocolClient.sanitizeSkillSlug(listing.id)}",
                            slug = slug,
                            name = listing.name,
                            summary = listing.description,
                            category = MarketplaceCategory.WEB_DATA,
                            transport = listing.transport,
                            url = validatedUrl,
                            requiresAuth = true,
                            authHeaderName = "Authorization",
                            authHint = listing.authHint,
                            docsUrl = listing.docsUrl.ifBlank { listing.sourceUrl },
                            repoUrl = listing.repoUrl,
                            iconUrl = listing.iconUrl,
                            publisher = listing.publisher,
                            version = listing.version,
                            sourceProvider = listing.sourceProvider,
                            trustedByUser = true,
                            installed = true,
                            enabled = true,
                            isBuiltInCatalog = false,
                            needsReauth = false,
                            hasOAuthTokens = true,
                            oauthClientId = cleanClientId,
                            oauthScope = cleanScope,
                            oauthAuthServerMetadataUrl = cleanMetaUrl,
                            oauthSecret = secretHolder
                        ).also { target = it }
                        _mcpServers.value + created
                    }
                }
                else -> return Result.failure(IllegalStateException("Missing MCP server target."))
            }
            commitStateLocked(updatedList, _skills.value)
        }
        val saved = target ?: return Result.failure(IllegalStateException("MCP server not found"))
        pushRuntimeUpdates()
        return testAndDiscoverMcpServer(saved.id)
    }

    suspend fun logoutMcpOAuth(serverId: String): Result<Unit> = runCatching {
        val current = _mcpServers.value.firstOrNull { it.id == serverId }
            ?: throw IllegalArgumentException("MCP server not found")
        val runtime = agentRuntime
        if (runtime != null && runtime.status.value == AgentRuntimeStatus.READY) {
            runtime.mcpOAuthLogout(
                serverId = current.id,
                serverName = current.slug,
                serverUrl = current.url.takeIf { it.isNotBlank() },
                clientId = current.oauthClientId ?: current.oauthSecret?.clientId?.takeIf { it.isNotBlank() },
                clientSecret = current.oauthSecret?.clientSecret
            )
        }
        mutex.withLock {
            val updated = _mcpServers.value.map { server ->
                if (server.id == serverId) {
                    val cleanedHeaders = if (server.oauthSecret != null || server.hasOAuthTokens) {
                        server.headers - "Authorization"
                    } else server.headers
                    server.copy(
                        headers = cleanedHeaders,
                        oauthSecret = null,
                        hasOAuthTokens = false,
                        needsReauth = true,
                        lastStatus = McpConnectionStatus.DISCONNECTED,
                        lastError = null,
                        discoveredTools = emptyList()
                    )
                } else server
            }
            commitStateLocked(updated, _skills.value)
        }
        pushRuntimeUpdates()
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
        if (enabled && isLegacyStandaloneOAuth(toggled)) {
            ensureFreshOAuthToken(toggled.id).onFailure { return Result.failure(it) }
        } else if (enabled && toggled.needsReauth && !toggled.hasOAuthTokens) {
            val msg = "OAuth session expired for ${toggled.name}. Please sign in again."
            _reauthNotices.tryEmit(msg)
            return Result.failure(IllegalStateException(msg))
        }
        val latest = _mcpServers.value.firstOrNull { it.id == serverId } ?: toggled
        if (enabled && latest.discoveredTools.isEmpty() && latest.transport != McpTransport.STDIO) {
            return testAndDiscoverMcpServer(latest.id)
        }
        pushRuntimeUpdates()
        return Result.success(latest)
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

        val cleanedHeaders = headers.filterKeys { it.isNotBlank() }.filterValues { it.isNotBlank() }
        if (cleanedHeaders.isNotEmpty() && secretsLockedDueToError) {
            return Result.failure(
                IllegalStateException(
                    _secretsDecryptionError.value
                        ?: "Encrypted secrets file could not be decrypted and will not be overwritten."
                )
            )
        }

        var updatedServer: McpServerConfig? = null
        mutex.withLock {
            val updated = _mcpServers.value.map { server ->
                if (server.id == serverId) {
                    val authChanged = server.headers["Authorization"] != cleanedHeaders["Authorization"]
                    server.copy(
                        url = cleanUrl,
                        transport = transport,
                        command = command.trim(),
                        args = args,
                        headers = cleanedHeaders,
                        installed = true,
                        enabled = enabled,
                        lastError = null,
                        needsReauth = if (authChanged) false else server.needsReauth,
                        oauthSecret = if (authChanged) null else server.oauthSecret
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
        authHeaderValue: String,
        extraHeaders: Map<String, String> = emptyMap(),
        extraEnv: Map<String, String> = emptyMap()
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
        val headers = buildMap {
            extraHeaders.forEach { (k, v) ->
                if (k.isNotBlank() && v.isNotBlank()) put(k.trim(), v.trim())
            }
            if (authHeaderName.isNotBlank() && authHeaderValue.isNotBlank()) {
                put(authHeaderName.trim(), authHeaderValue.trim())
            }
        }
        val env = extraEnv.filterKeys { it.isNotBlank() }.filterValues { it.isNotBlank() }
        if ((headers.isNotEmpty() || env.isNotEmpty()) && secretsLockedDueToError) {
            return Result.failure(
                IllegalStateException(
                    _secretsDecryptionError.value
                        ?: "Encrypted secrets file could not be decrypted and will not be overwritten."
                )
            )
        }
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
            env = env,
            requiresAuth = headers.isNotEmpty(),
            authHeaderName = authHeaderName.ifBlank { headers.keys.firstOrNull() ?: "Authorization" },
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
        val current = _mcpServers.value.firstOrNull { it.id == serverId }
        val runtime = agentRuntime
        if (current != null && (current.hasOAuthTokens || current.oauthClientId != null || current.oauthSecret != null) &&
            runtime != null && runtime.status.value == AgentRuntimeStatus.READY
        ) {
            runCatching {
                runtime.mcpOAuthLogout(
                    serverId = current.id,
                    serverName = current.slug,
                    serverUrl = current.url.takeIf { it.isNotBlank() },
                    clientId = current.oauthClientId ?: current.oauthSecret?.clientId?.takeIf { it.isNotBlank() },
                    clientSecret = current.oauthSecret?.clientSecret
                )
            }
        }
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
                        lastSyncedAt = null,
                        needsReauth = false,
                        hasOAuthTokens = false,
                        hasResources = false,
                        legacySseWarning = null,
                        oauthClientId = null,
                        oauthScope = null,
                        oauthAuthServerMetadataUrl = null,
                        oauthSecret = null
                    )
                } else {
                    null
                }
            }
            commitStateLocked(updated, _skills.value)
        }
        pushRuntimeUpdates()
    }

    private fun isLegacyStandaloneOAuth(server: McpServerConfig): Boolean {
        val oauth = server.oauthSecret ?: return false
        return oauth.tokenEndpoint.isNotBlank() && !server.hasOAuthTokens
    }

    suspend fun ensureFreshOAuthToken(
        serverId: String,
        refreshLeadTimeMs: Long = DEFAULT_OAUTH_REFRESH_LEAD_MS,
        forceRefresh: Boolean = false
    ): Result<McpServerConfig> = refreshMutex.withLock {
        val current = _mcpServers.value.firstOrNull { it.id == serverId }
            ?: return@withLock Result.failure(IllegalArgumentException("MCP server not found"))
        val oauth = current.oauthSecret ?: return@withLock Result.success(current)
        val expiresAt = oauth.expiresAtEpochMs
        val needsRefresh = forceRefresh || (expiresAt != null && clockMs() >= expiresAt - refreshLeadTimeMs)
        if (!needsRefresh) {
            return@withLock Result.success(current)
        }

        val refreshToken = oauth.refreshToken?.takeIf { it.isNotBlank() }
        if (refreshToken == null || oauth.tokenEndpoint.isBlank() || oauth.clientId.isBlank()) {
            val message = "OAuth session expired for ${current.name}. Please sign in again."
            updateServerStatus(serverId) {
                it.copy(
                    needsReauth = true,
                    lastStatus = McpConnectionStatus.ERROR,
                    lastError = message
                )
            }
            _reauthNotices.tryEmit(message)
            return@withLock Result.failure(IllegalStateException(message))
        }

        val refreshed = oauthClient.refreshAccessToken(
            tokenEndpoint = oauth.tokenEndpoint,
            refreshToken = refreshToken,
            clientId = oauth.clientId,
            clientSecret = oauth.clientSecret,
            resourceUrl = oauth.resourceUrl.ifBlank { current.url },
            scope = oauth.scope,
            tokenEndpointAuthMethodsSupported = oauth.tokenEndpointAuthMethods
        )
        return@withLock refreshed.fold(
            onSuccess = { tok ->
                if (secretsLockedDueToError) {
                    val lockErr = _secretsDecryptionError.value
                        ?: "Encrypted secrets file could not be decrypted and will not be overwritten."
                    return@fold Result.failure(IllegalStateException(lockErr))
                }
                val newExpiresAt = tok.expiresInSeconds?.takeIf { it > 0 }?.let { clockMs() + it * 1000L }
                val updatedOauth = oauth.copy(
                    refreshToken = tok.refreshToken ?: refreshToken,
                    expiresAtEpochMs = newExpiresAt,
                    scope = tok.scope ?: oauth.scope
                )
                val updatedHeaders = current.headers + ("Authorization" to tok.toAuthorizationHeaderValue())
                var saved: McpServerConfig = current
                mutex.withLock {
                    val updatedList = _mcpServers.value.map { server ->
                        if (server.id == serverId) {
                            server.copy(
                                headers = updatedHeaders,
                                oauthSecret = updatedOauth,
                                needsReauth = false,
                                lastError = null
                            ).also { saved = it }
                        } else server
                    }
                    commitStateLocked(updatedList, _skills.value)
                }
                pushRuntimeUpdates()
                Result.success(saved)
            },
            onFailure = { err ->
                val safeDetail = MarketplaceSecurity.sanitizeThrowableMessage(err, current.headers, current.env)
                val message = "OAuth session expired for ${current.name} ($safeDetail). Please sign in again."
                updateServerStatus(serverId) {
                    it.copy(
                        needsReauth = true,
                        lastStatus = McpConnectionStatus.ERROR,
                        lastError = message
                    )
                }
                pushRuntimeUpdates()
                _reauthNotices.tryEmit(message)
                Result.failure(IllegalStateException(message, err))
            }
        )
    }

    suspend fun refreshExpiringOAuthTokens(
        refreshLeadTimeMs: Long = DEFAULT_OAUTH_REFRESH_LEAD_MS
    ): List<String> {
        val candidates = _mcpServers.value.filter {
            it.installed && it.enabled && isLegacyStandaloneOAuth(it)
        }
        val failedServerIds = mutableListOf<String>()
        for (server in candidates) {
            ensureFreshOAuthToken(server.id, refreshLeadTimeMs = refreshLeadTimeMs)
                .onFailure { failedServerIds += server.id }
        }
        return failedServerIds
    }

    suspend fun testAndDiscoverMcpServer(serverId: String): Result<McpServerConfig> {
        var current = _mcpServers.value.firstOrNull { it.id == serverId }
            ?: return Result.failure(IllegalArgumentException("MCP server not found"))

        _busyIds.update { it + serverId }
        updateServerStatus(serverId) { it.copy(lastStatus = McpConnectionStatus.CONNECTING, lastError = null) }

        return try {
            if (isLegacyStandaloneOAuth(current)) {
                current = ensureFreshOAuthToken(serverId).getOrElse { refreshErr ->
                    return Result.failure(refreshErr)
                }
            }

            val runtime = agentRuntime
            val discoveredViaPi = if (runtime != null && runtime.status.value == AgentRuntimeStatus.READY) {
                val serverDescriptor = buildMcpDescriptorJson(current)
                val secretsObj = buildJsonObject {
                    put("headers", buildJsonObject {
                        current.headers.forEach { (k, v) -> put(k, v) }
                    })
                    put("env", buildJsonObject {
                        current.env.forEach { (k, v) -> put(k, v) }
                    })
                    current.oauthSecret?.clientSecret?.takeIf { it.isNotBlank() }?.let {
                        put("oauthClientSecret", it)
                    }
                }
                val startMs = clockMs()
                val rawPiResult = runtime.mcpDiscoverServer(serverDescriptor, secretsObj)
                if (rawPiResult.exceptionOrNull() is UnsupportedOperationException) {
                    null
                } else {
                    rawPiResult.map { data ->
                        val latency = (clockMs() - startMs).coerceAtLeast(1L)
                        val errStr = data["error"]?.jsonPrimitive?.contentOrNull
                        val legacyWarn = data["legacySseWarning"]?.jsonPrimitive?.contentOrNull
                        val stateStr = data["state"]?.jsonPrimitive?.contentOrNull
                        val hasRes = data["hasResources"]?.jsonPrimitive?.booleanOrNull ?: false
                        if (stateStr == "needs-auth") {
                            updateServerStatus(serverId) {
                                it.copy(
                                    lastStatus = McpConnectionStatus.DISCONNECTED,
                                    needsReauth = true,
                                    hasOAuthTokens = false,
                                    legacySseWarning = legacyWarn,
                                    lastError = errStr ?: "Sign in with OAuth to connect ${current.name}."
                                )
                            }
                            throw IllegalStateException(errStr ?: "Sign in with OAuth to connect ${current.name}.")
                        }
                        if (stateStr == "failed" || !errStr.isNullOrBlank()) {
                            updateServerStatus(serverId) {
                                it.copy(
                                    lastStatus = McpConnectionStatus.ERROR,
                                    legacySseWarning = legacyWarn,
                                    lastError = errStr ?: "Connection failed"
                                )
                            }
                            throw IllegalStateException(legacyWarn ?: errStr ?: "Connection failed")
                        }
                        val toolsArr = data["tools"] as? JsonArray ?: JsonArray(emptyList())
                        val tools = toolsArr.mapNotNull { elem ->
                            val obj = elem as? JsonObject ?: return@mapNotNull null
                            val tName = obj["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                            McpToolInfo(
                                name = tName,
                                description = obj["description"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                                inputSchemaJson = obj["inputSchema"]?.toString()
                                    ?: "{\"type\":\"object\",\"properties\":{}}"
                            )
                        }
                        Triple(tools, latency, hasRes to legacyWarn)
                    }
                }
            } else null

            if (discoveredViaPi != null) {
                discoveredViaPi.fold(
                    onSuccess = { (tools, latency, caps) ->
                        var saved: McpServerConfig = current
                        mutex.withLock {
                            val updated = _mcpServers.value.map { server ->
                                if (server.id == serverId) {
                                    server.copy(
                                        installed = true,
                                        discoveredTools = tools,
                                        lastStatus = McpConnectionStatus.CONNECTED,
                                        lastError = null,
                                        needsReauth = false,
                                        hasResources = caps.first,
                                        legacySseWarning = caps.second,
                                        lastLatencyMs = latency,
                                        lastSyncedAt = clockMs()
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
                        Result.failure(IllegalStateException(msg, error))
                    }
                )
            } else {
                var result = protocolClient.discoverTools(current)
                val errMsg = result.exceptionOrNull()?.message.orEmpty()
                if (result.isFailure && current.oauthSecret?.refreshToken != null &&
                    (errMsg.contains("401") || errMsg.contains("unauthorized", ignoreCase = true))
                ) {
                    val retried = ensureFreshOAuthToken(serverId, forceRefresh = true)
                    if (retried.isSuccess) {
                        current = retried.getOrThrow()
                        result = protocolClient.discoverTools(current)
                    } else {
                        return Result.failure(retried.exceptionOrNull()!!)
                    }
                }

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
                                        needsReauth = false,
                                        lastLatencyMs = discovery.latencyMs,
                                        lastSyncedAt = clockMs()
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
                        val isUnauthorized = current.oauthSecret != null &&
                            (msg.contains("401") || msg.contains("unauthorized", ignoreCase = true))
                        val finalMsg = if (isUnauthorized) {
                            "OAuth session expired for ${current.name}. Please sign in again."
                        } else msg
                        updateServerStatus(serverId) {
                            it.copy(
                                lastStatus = McpConnectionStatus.ERROR,
                                lastError = finalMsg,
                                needsReauth = if (isUnauthorized) true else it.needsReauth
                            )
                        }
                        if (isUnauthorized) {
                            _reauthNotices.tryEmit(finalMsg)
                        }
                        Result.failure(IllegalStateException(finalMsg, error))
                    }
                )
            }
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

    suspend fun previewExternalSkillUpdate(skillId: String): Result<SkillUpdatePreview> {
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

            result.map { (doc, license) ->
                val normalizedMarkdown = protocolClient.buildSkillMarkdown(
                    slug = current.slug,
                    description = doc.summary,
                    body = doc.bodyContent.ifBlank { doc.markdownContent }
                )
                val diffLines = computeLineDiff(current.markdownContent, normalizedMarkdown)
                val newVer = doc.version.ifBlank { current.version }
                val hasChanges = current.markdownContent != normalizedMarkdown ||
                    newVer != current.version ||
                    doc.summary != current.summary
                SkillUpdatePreview(
                    skillId = current.id,
                    skillName = current.name,
                    skillSlug = current.slug,
                    oldVersion = current.version,
                    newVersion = newVer,
                    oldSummary = current.summary,
                    newSummary = doc.summary,
                    oldMarkdown = current.markdownContent,
                    newMarkdown = normalizedMarkdown,
                    newLicense = license.ifBlank { current.license },
                    diffLines = diffLines,
                    hasChanges = hasChanges
                )
            }
        } finally {
            _busyIds.update { it - skillId }
        }
    }

    suspend fun applySkillUpdateDecision(
        preview: SkillUpdatePreview,
        approved: Boolean
    ): Result<SkillItemConfig> {
        var resultSkill: SkillItemConfig? = null
        mutex.withLock {
            val updatedList = _skills.value.map { skill ->
                if (skill.id == preview.skillId) {
                    if (approved) {
                        skill.copy(
                            summary = preview.newSummary,
                            markdownContent = preview.newMarkdown,
                            license = preview.newLicense.ifBlank { skill.license },
                            version = preview.newVersion.ifBlank { skill.version },
                            updatedAt = clockMs()
                        )
                    } else {
                        // Declined: do NOT replace content, and leave the skill disabled.
                        skill.copy(
                            enabled = false,
                            updatedAt = clockMs()
                        )
                    }.also { resultSkill = it }
                } else skill
            }
            commitStateLocked(_mcpServers.value, updatedList)
        }
        val finalSkill = resultSkill ?: return Result.failure(IllegalArgumentException("Skill not found"))
        pushRuntimeUpdates()
        return Result.success(finalSkill)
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
            runtime.syncMcpOAuthStates(latestPiOAuthStates)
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
                if (server.headers.isNotEmpty() || server.env.isNotEmpty() || server.oauthSecret != null) {
                    secretMap[server.id] = McpSecretBundle(
                        headers = server.headers,
                        env = server.env,
                        oauth = server.oauthSecret
                    )
                }
                server.redactedForPersistence()
            }
            if (!secretsLockedDueToError) {
                writeSecretsMap(secretMap)
            }
            stateFile.writeText(
                json.encodeToString(MarketplacePersistedState(sanitizedServers, skills)),
                Charsets.UTF_8
            )
            syncAgentDirectoriesLocked(servers, skills)
        }
    }

    private fun buildRuntimeSecretsMap(servers: List<McpServerConfig>): Map<String, McpServerSecrets> =
        servers.filter { it.installed && it.enabled && it.hasAnyConfiguredSecrets() }
            .associate {
                it.id to McpServerSecrets(
                    headers = it.headers,
                    env = it.env,
                    oauthClientSecret = it.oauthSecret?.clientSecret
                )
            }

    private fun buildMcpDescriptorJson(server: McpServerConfig): JsonObject = buildJsonObject {
        put("id", server.id)
        put("slug", server.slug)
        put("name", server.name)
        put("transport", server.transport.name)
        put("url", server.url)
        put("command", server.command)
        put("args", buildJsonArray { server.args.forEach { add(JsonPrimitive(it)) } })
        put("hasConfiguredAuth", server.hasAnyConfiguredSecrets() || server.hasOAuthTokens)
        put("authHeaderNames", buildJsonArray {
            server.headers.keys.forEach { add(JsonPrimitive(it)) }
        })
        val effectiveClientId = server.oauthClientId ?: server.oauthSecret?.clientId?.takeIf { it.isNotBlank() }
        val effectiveScope = server.oauthScope ?: server.oauthSecret?.scope?.takeIf { it.isNotBlank() }
        val effectiveMetaUrl = server.oauthAuthServerMetadataUrl?.takeIf { it.isNotBlank() }
        if (effectiveClientId != null || effectiveScope != null || effectiveMetaUrl != null) {
            put("oauth", buildJsonObject {
                effectiveClientId?.let { put("clientId", it) }
                effectiveScope?.let { put("scope", it) }
                effectiveMetaUrl?.let { put("authServerMetadataUrl", it) }
            })
        }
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
    }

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
                    add(buildMcpDescriptorJson(server))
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
                    oauthSecret = bundle?.oauth,
                    lastStatus = McpConnectionStatus.DISCONNECTED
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
                    oauthSecret = bundle?.oauth,
                    lastStatus = McpConnectionStatus.DISCONNECTED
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

    private fun readSecretsOutcomeLocked(): SecretsReadOutcome {
        if (!secretsFile.exists()) return SecretsReadOutcome.Success(emptyMap())
        return try {
            val payload = secretsFile.readText(Charsets.UTF_8)
            val parts = payload.split(":", limit = 2)
            if (parts.size != 2) {
                return SecretsReadOutcome.Failed(
                    "Could not decrypt saved MCP secrets (corrupted file format). The encrypted file was kept intact and will not be overwritten."
                )
            }
            val iv = decodeBase64(parts[0])
            val cipherBytes = decodeBase64(parts[1])
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, keyProvider.getOrCreateSecretKey(), GCMParameterSpec(128, iv))
            val plaintext = cipher.doFinal(cipherBytes).toString(Charsets.UTF_8)
            val decoded = json.decodeFromString<Map<String, McpSecretBundle>>(plaintext)
            SecretsReadOutcome.Success(decoded)
        } catch (t: Throwable) {
            SecretsReadOutcome.Failed(
                message = "Could not decrypt saved MCP secrets (${t.message ?: "keystore error or corrupted file"}). The encrypted file was kept intact and will not be overwritten.",
                cause = t
            )
        }
    }

    private fun writeSecretsMap(map: Map<String, McpSecretBundle>) {
        if (secretsLockedDueToError) return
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

    private fun readPiOAuthStatesLocked(): JsonObject {
        if (!piOAuthStatesFile.exists()) return buildJsonObject {}
        return runCatching {
            val payload = piOAuthStatesFile.readText(Charsets.UTF_8)
            val parts = payload.split(":", limit = 2)
            if (parts.size != 2) return buildJsonObject {}
            val iv = decodeBase64(parts[0])
            val cipherBytes = decodeBase64(parts[1])
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, keyProvider.getOrCreateSecretKey(), GCMParameterSpec(128, iv))
            val plaintext = cipher.doFinal(cipherBytes).toString(Charsets.UTF_8)
            json.parseToJsonElement(plaintext).jsonObject
        }.getOrDefault(buildJsonObject {})
    }

    private fun writePiOAuthStatesLocked(states: JsonObject) {
        if (secretsLockedDueToError) return
        if (states.isEmpty()) {
            if (piOAuthStatesFile.exists()) piOAuthStatesFile.delete()
            return
        }
        val plaintext = states.toString().toByteArray(Charsets.UTF_8)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, keyProvider.getOrCreateSecretKey())
        val ivB64 = encodeBase64(cipher.iv)
        val ctB64 = encodeBase64(cipher.doFinal(plaintext))
        piOAuthStatesFile.writeText("$ivB64:$ctB64", Charsets.UTF_8)
    }

    @OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)
    private fun encodeBase64(bytes: ByteArray): String =
        kotlin.io.encoding.Base64.encode(bytes)

    @OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)
    private fun decodeBase64(encoded: String): ByteArray =
        kotlin.io.encoding.Base64.decode(encoded.trim())

    companion object {
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val DEFAULT_OAUTH_REFRESH_LEAD_MS = 60_000L
        const val PENDING_OAUTH_TTL_MS = 15 * 60_000L
    }
}

internal fun computeLineDiff(oldText: String, newText: String): List<SkillDiffLine> {
    val oldLines = if (oldText.isEmpty()) emptyList() else oldText.lines()
    val newLines = if (newText.isEmpty()) emptyList() else newText.lines()
    val m = oldLines.size
    val n = newLines.size
    if (m * n > 250_000) {
        return buildList {
            oldLines.forEach { add(SkillDiffLine(SkillDiffLineType.REMOVED, it)) }
            newLines.forEach { add(SkillDiffLine(SkillDiffLineType.ADDED, it)) }
        }
    }
    val dp = Array(m + 1) { IntArray(n + 1) }
    for (i in m - 1 downTo 0) {
        for (j in n - 1 downTo 0) {
            dp[i][j] = if (oldLines[i] == newLines[j]) {
                1 + dp[i + 1][j + 1]
            } else {
                maxOf(dp[i + 1][j], dp[i][j + 1])
            }
        }
    }
    val result = mutableListOf<SkillDiffLine>()
    var i = 0
    var j = 0
    while (i < m && j < n) {
        when {
            oldLines[i] == newLines[j] -> {
                result += SkillDiffLine(SkillDiffLineType.CONTEXT, oldLines[i])
                i++
                j++
            }
            dp[i + 1][j] >= dp[i][j + 1] -> {
                result += SkillDiffLine(SkillDiffLineType.REMOVED, oldLines[i])
                i++
            }
            else -> {
                result += SkillDiffLine(SkillDiffLineType.ADDED, newLines[j])
                j++
            }
        }
    }
    while (i < m) result += SkillDiffLine(SkillDiffLineType.REMOVED, oldLines[i++])
    while (j < n) result += SkillDiffLine(SkillDiffLineType.ADDED, newLines[j++])
    return result
}
