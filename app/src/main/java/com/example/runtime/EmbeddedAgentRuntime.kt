package com.example.runtime

import android.content.Context
import android.util.Base64
import android.util.Log
import com.example.data.security.ApprovalPolicy
import com.example.data.security.ProviderCredential
import com.example.domain.AgentRuntime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetSocketAddress
import java.net.Socket
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.zip.ZipInputStream

/**
 * Abstraction for launching the embedded Node.js runtime host process.
 * Production uses [NodeNativeBridge]; JVM unit tests can supply a mock IPC host.
 */
fun interface AgentHostLauncher {
    fun launch(
        ipcInfoFile: File,
        agentDir: File,
        defaultWorkspaceDir: File,
        token: String,
        onExit: (Int) -> Unit
    )
}

/**
 * Manages Air Code's embedded Node.js agent process and its private JSONL bridge.
 * Agent output and progress are forwarded from the embedded execution engine.
 */
class EmbeddedAgentRuntime(
    private val context: Context,
    private val defaultCommandTimeoutMs: Long = DEFAULT_COMMAND_TIMEOUT_MS,
    private val longCommandTimeoutMs: Long = DEFAULT_LONG_COMMAND_TIMEOUT_MS,
    private val batchWindowMs: Long = DEFAULT_BATCH_WINDOW_MS,
    private val customHostLauncher: AgentHostLauncher? = null
) : AgentRuntime {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true }
    private val startMutex = Mutex()
    private val writeMutex = Mutex()

    private val _status = MutableStateFlow(AgentRuntimeStatus.NOT_STARTED)
    override val status: StateFlow<AgentRuntimeStatus> = _status.asStateFlow()

    private val _statusMessage = MutableStateFlow("Runtime not started")
    override val statusMessage: StateFlow<String> = _statusMessage.asStateFlow()

    private val _nodeVersion = MutableStateFlow<String?>(null)
    override val nodeVersion: StateFlow<String?> = _nodeVersion.asStateFlow()

    private val _availableModels = MutableStateFlow<List<AgentModelInfo>>(emptyList())
    override val availableModels: StateFlow<List<AgentModelInfo>> = _availableModels.asStateFlow()

    private val _events = MutableSharedFlow<AgentStreamEvent>(extraBufferCapacity = 256)
    override val events: SharedFlow<AgentStreamEvent> = _events.asSharedFlow()

    private val _pendingApproval = MutableStateFlow<AgentApprovalRequest?>(null)
    override val pendingApproval: StateFlow<AgentApprovalRequest?> = _pendingApproval.asStateFlow()

    @Volatile
    private var activeTaskId: String = ""

    @Volatile private var socket: Socket? = null
    @Volatile private var writer: BufferedWriter? = null
    private val hostGeneration = AtomicLong(0L)
    private val pendingResponses = ConcurrentHashMap<String, CompletableDeferred<JsonObject>>()

    private val deltaLock = Any()
    private var bufferedDeltaTaskId: String? = null
    private var bufferedDeltaIsThinking: Boolean = false
    private val bufferedDeltaText = StringBuilder()
    private var bufferedDeltaLastEvent: JsonObject? = null
    private var deltaFlushJob: Job? = null

    private val runtimeDir = File(context.filesDir, "aircode-runtime")
    private val agentDir = File(context.filesDir, "pi-agent")
    private val defaultWorkspaceDir = File(context.filesDir, "workspaces")
    private val ipcInfoFile = File(context.filesDir, "pi-ipc.json")

    override suspend fun ensureStarted(): Result<Unit> = startMutex.withLock {
        if (_status.value == AgentRuntimeStatus.READY && socket?.isConnected == true && socket?.isClosed == false) {
            return Result.success(Unit)
        }

        // Reuse an existing embedded Node host when only the IPC socket dropped.
        // Starting another libnode thread while the old host is alive would leave
        // duplicate runtimes competing for the same app data.
        if (ipcInfoFile.isFile) {
            try {
                val existing = json.parseToJsonElement(ipcInfoFile.readText()).jsonObject
                val port = existing["port"]?.jsonPrimitive?.intOrNull
                    ?: error("Stored IPC port is invalid")
                val token = existing["token"]?.jsonPrimitive?.contentOrNull
                    ?: error("Stored IPC token is invalid")
                _status.value = AgentRuntimeStatus.CONNECTING_IPC
                _statusMessage.value = "Reconnecting to embedded agent runtime..."
                connectSocket(port, token)
                val ping = sendCommand(buildJsonObject { put("type", "ping") })
                requireSuccess(ping, "Existing embedded agent host did not respond")
                val version = _nodeVersion.value ?: error("Embedded Node.js did not report its version")
                if (!supportsNodeVersion(version)) {
                    error("Air Code requires Node.js 22.19.0 or newer; detected ${version}.")
                }
                _status.value = AgentRuntimeStatus.READY
                _statusMessage.value = "Agent runtime reconnected (${version})"
                refreshModels()
                return Result.success(Unit)
            } catch (reconnectError: Throwable) {
                Log.w(TAG, "Could not reconnect to existing embedded host; starting a new host", reconnectError)
                runCatching { socket?.close() }
                socket = null
                writer = null
                val reconnectFailure = IOException("Could not reconnect to the existing embedded agent host")
                pendingResponses.values.forEach { it.completeExceptionally(reconnectFailure) }
                pendingResponses.clear()
                ipcInfoFile.delete()
            }
        }

        return try {
            val launcher = customHostLauncher
            if (launcher == null) {
                _status.value = AgentRuntimeStatus.EXTRACTING_ASSETS
                _statusMessage.value = "Preparing embedded Air Code runtime..."
                extractRuntimeBundleIfNeeded()

                _status.value = AgentRuntimeStatus.STARTING_NODE
                _statusMessage.value = "Loading embedded Node.js engine..."
                val loadResult = NodeNativeBridge.ensureLoaded()
                if (loadResult.isFailure) {
                    val err = loadResult.exceptionOrNull()?.message ?: "Failed to load libnode.so"
                    _status.value = AgentRuntimeStatus.ERROR
                    _statusMessage.value = err
                    return Result.failure(IllegalStateException(err))
                }
            } else {
                _status.value = AgentRuntimeStatus.STARTING_NODE
                _statusMessage.value = "Starting agent host..."
            }

            if (ipcInfoFile.exists()) ipcInfoFile.delete()
            agentDir.mkdirs()
            defaultWorkspaceDir.mkdirs()

            val tokenBytes = ByteArray(24)
            SecureRandom().nextBytes(tokenBytes)
            val token = tokenBytes.joinToString("") { "%02x".format(it) }

            val generation = hostGeneration.incrementAndGet()
            val exitHandled = AtomicBoolean(false)
            val onHostExit: (Int) -> Unit = { code ->
                if (generation == hostGeneration.get() && exitHandled.compareAndSet(false, true)) {
                    handleUnexpectedHostExit(code)
                }
            }

            if (launcher != null) {
                launcher.launch(ipcInfoFile, agentDir, defaultWorkspaceDir, token, onHostExit)
            } else {
                NodeNativeBridge.nativeSetEnv("HOME", context.filesDir.absolutePath)
                NodeNativeBridge.nativeSetEnv("TMPDIR", context.cacheDir.absolutePath)
                NodeNativeBridge.nativeSetEnv("PI_OFFLINE", "1")
                NodeNativeBridge.nativeSetEnv("NODE_NO_WARNINGS", "1")

                val hostScript = File(runtimeDir, "aircode-host.mjs").absolutePath
                val nodeThread = Thread(
                    {
                        val code = NodeNativeBridge.nativeStartNodeWithArguments(
                            arrayOf(
                                "node",
                                hostScript,
                                ipcInfoFile.absolutePath,
                                agentDir.absolutePath,
                                defaultWorkspaceDir.absolutePath,
                                token
                            )
                        )
                        Log.w(TAG, "Embedded Node.js exited with code=$code")
                        onHostExit(code)
                    },
                    "aircode-node-runtime"
                )
                nodeThread.isDaemon = true
                nodeThread.start()
            }

            _status.value = AgentRuntimeStatus.CONNECTING_IPC
            _statusMessage.value = "Connecting to agent runtime..."
            val info = waitForIpcInfo(timeoutMs = 20_000L)
            val port = info["port"]?.jsonPrimitive?.intOrNull
                ?: error("Invalid IPC port from embedded agent host")

            connectSocket(port, token, generation)
            val detectedNodeVersion = _nodeVersion.value
                ?: error("Embedded Node.js did not report its version")
            if (!supportsNodeVersion(detectedNodeVersion)) {
                error("Air Code requires Node.js 22.19.0 or newer; detected ${detectedNodeVersion}.")
            }
            refreshModels()
            _status.value = AgentRuntimeStatus.READY
            _statusMessage.value = "Agent runtime ready (${detectedNodeVersion})"
            Result.success(Unit)
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to start Air Code runtime", t)
            _status.value = AgentRuntimeStatus.ERROR
            _statusMessage.value = t.message ?: "Failed to initialize Air Code runtime"
            Result.failure(t)
        }
    }

    private fun handleUnexpectedHostExit(code: Int) {
        val currentStatus = _status.value
        if (currentStatus == AgentRuntimeStatus.STOPPING || currentStatus == AgentRuntimeStatus.STOPPED) {
            return
        }
        val reason = "Embedded Node.js runtime exited (code $code)"
        Log.w(TAG, reason)
        flushBufferedDeltas()
        runCatching { socket?.close() }
        socket = null
        writer = null
        ipcInfoFile.delete()
        _status.value = AgentRuntimeStatus.ERROR
        _statusMessage.value = reason
        val failure = IOException(reason)
        pendingResponses.values.forEach { it.completeExceptionally(failure) }
        pendingResponses.clear()
        _pendingApproval.value = null
        _events.tryEmit(
            AgentStreamEvent.RuntimeError(
                activeTaskId,
                reason,
                buildJsonObject { put("exitCode", code) }
            )
        )
    }

    private fun supportsNodeVersion(version: String): Boolean {
        val match = Regex("""v?(\d+)\.(\d+)\.(\d+)""").find(version) ?: return false
        val major = match.groupValues[1].toIntOrNull() ?: return false
        val minor = match.groupValues[2].toIntOrNull() ?: return false
        return major > 22 || (major == 22 && minor >= 19)
    }

    private suspend fun extractRuntimeBundleIfNeeded() = withContext(Dispatchers.IO) {
        val bundledVersion = context.assets.open("aircode-runtime.version").bufferedReader().use { it.readText().trim() }
        val installedVersionFile = File(runtimeDir, ".aircode-version")
        val installedHashFile = File(runtimeDir, ".aircode-bundle-sha256")
        val installedVersion = if (installedVersionFile.exists()) installedVersionFile.readText().trim() else ""
        val bundledHash = sha256Asset("aircode-runtime.zip")
        val installedHash = if (installedHashFile.exists()) installedHashFile.readText().trim() else ""
        val hostFile = File(runtimeDir, "aircode-host.mjs")
        val mcpBridgeFile = File(runtimeDir, "aircode-mcp-bridge.mjs")
        if (
            installedVersion == bundledVersion &&
            installedHash == bundledHash &&
            hostFile.exists() &&
            mcpBridgeFile.exists() &&
            runCatching { hostFile.readText().contains("sync_mcp_oauth_states") }.getOrDefault(false)
        ) {
            return@withContext
        }

        if (runtimeDir.exists()) {
            runtimeDir.deleteRecursively()
        }
        runtimeDir.mkdirs()

        val canonicalRoot = runtimeDir.canonicalPath
        val canonicalRootPrefix = canonicalRoot + File.separator
        context.assets.open("aircode-runtime.zip").use { assetStream ->
            ZipInputStream(assetStream.buffered()).use { zis ->
                val buffer = ByteArray(16 * 1024)
                var entry = zis.nextEntry
                while (entry != null) {
                    val outFile = File(runtimeDir, entry.name).canonicalFile
                    if (!outFile.path.startsWith(canonicalRootPrefix)) {
                        throw SecurityException("Unsafe zip entry: ${entry.name}")
                    }
                    if (entry.isDirectory) {
                        outFile.mkdirs()
                    } else {
                        outFile.parentFile?.mkdirs()
                        outFile.outputStream().use { fos ->
                            var len = zis.read(buffer)
                            while (len > 0) {
                                fos.write(buffer, 0, len)
                                len = zis.read(buffer)
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        }
        installedVersionFile.writeText(bundledVersion)
        installedHashFile.writeText(bundledHash)
    }

    private fun sha256Asset(assetName: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        context.assets.open(assetName).use { input ->
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
    }

    private suspend fun waitForIpcInfo(timeoutMs: Long): JsonObject {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (ipcInfoFile.exists() && ipcInfoFile.length() > 10) {
                val raw = ipcInfoFile.readText(Charsets.UTF_8)
                val parsed = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull()
                if (parsed != null && parsed.containsKey("port")) {
                    return parsed
                }
            }
            delay(80)
        }
        error("Timed out waiting for embedded agent host to open IPC socket")
    }

    private suspend fun connectSocket(port: Int, token: String, generation: Long = hostGeneration.get()) = withContext(Dispatchers.IO) {
        val sock = Socket()
        sock.connect(InetSocketAddress("127.0.0.1", port), 5_000)
        socket = sock
        writer = BufferedWriter(OutputStreamWriter(sock.getOutputStream(), Charsets.UTF_8))

        val reader = BufferedReader(InputStreamReader(sock.getInputStream(), Charsets.UTF_8))
        scope.launch {
            var disconnectReason = "Agent runtime IPC connection closed"
            try {
                var line = reader.readLine()
                while (line != null) {
                    handleIncomingJsonLine(line)
                    line = reader.readLine()
                }
            } catch (t: Throwable) {
                disconnectReason = t.message ?: disconnectReason
                Log.w(TAG, "Agent runtime IPC reader closed: ${t.message}")
            } finally {
                flushBufferedDeltas()
                if (socket === sock && generation == hostGeneration.get()) {
                    socket = null
                    writer = null
                    val currentStatus = _status.value
                    val expectedStop = currentStatus == AgentRuntimeStatus.STOPPING ||
                        currentStatus == AgentRuntimeStatus.STOPPED
                    val failure = IOException(disconnectReason)
                    pendingResponses.values.forEach { it.completeExceptionally(failure) }
                    pendingResponses.clear()
                    _pendingApproval.value = null
                    if (!expectedStop) {
                        ipcInfoFile.delete()
                        _status.value = AgentRuntimeStatus.ERROR
                        _statusMessage.value = disconnectReason
                        _events.tryEmit(
                            AgentStreamEvent.RuntimeError(
                                activeTaskId,
                                "The agent stopped unexpectedly (IPC connection closed: $disconnectReason). Send your message again.",
                                buildJsonObject {}
                            )
                        )
                    }
                }
            }
        }

        val authResponse = sendRawCommand(
            buildJsonObject {
                put("type", "auth")
                put("token", token)
            },
            overrideId = "auth",
            timeoutMs = defaultCommandTimeoutMs
        )
        _nodeVersion.value = authResponse["data"]?.jsonObject?.get("nodeVersion")?.jsonPrimitive?.contentOrNull
    }

    override suspend fun syncCredentials(credentials: Map<String, ProviderCredential>) {
        if (_status.value != AgentRuntimeStatus.READY) return
        credentials.values.forEach { cred ->
            runCatching {
                val response = sendCommand(buildSetProviderAuthCommand(cred))
                requireSuccess(response, "Failed to sync credentials for ${cred.providerId}")
            }.onFailure { Log.e(TAG, "Credential sync failed for ${cred.providerId}", it) }
        }
        refreshModels()
    }

    override suspend fun syncSingleCredential(credential: ProviderCredential) {
        if (_status.value != AgentRuntimeStatus.READY) return
        runCatching {
            val response = sendCommand(buildSetProviderAuthCommand(credential))
            requireSuccess(response, "Failed to sync credentials for ${credential.providerId}")
            refreshModels()
        }.onFailure { Log.e(TAG, "Credential sync failed for ${credential.providerId}", it) }
    }

    private fun buildSetProviderAuthCommand(cred: ProviderCredential): JsonObject = buildJsonObject {
        put("type", "set_provider_auth")
        put("provider", cred.providerId)
        put("apiKey", cred.apiKey)
        if (cred.baseUrl.isNotBlank()) put("baseUrl", cred.baseUrl)
        if (cred.customModelId.isNotBlank()) put("customModelId", cred.customModelId)
        put("customSupportsReasoning", cred.customSupportsReasoning)
        put("customSupportsImages", cred.customSupportsImages)
        put("customContextWindow", cred.customContextWindow)
        put("customMaxTokens", cred.customMaxTokens)
        if (cred.customHeaders.isNotEmpty()) {
            put("customHeaders", buildJsonObject {
                cred.customHeaders.forEach { (k, v) ->
                    if (k.isNotBlank()) put(k.trim(), v)
                }
            })
        }
        if (cred.customCompatJson.isNotBlank()) {
            runCatching { json.parseToJsonElement(cred.customCompatJson).jsonObject }
                .getOrNull()
                ?.let { put("customCompat", it) }
        }
    }

    override suspend fun syncMcpSecrets(secretsByServerId: Map<String, McpServerSecrets>) {
        if (_status.value != AgentRuntimeStatus.READY) return
        runCatching {
            val serversObj = buildJsonObject {
                secretsByServerId.forEach { (serverId, bundle) ->
                    put(serverId, buildJsonObject {
                        put("headers", buildJsonObject {
                            bundle.headers.forEach { (k, v) -> put(k, v) }
                        })
                        put("env", buildJsonObject {
                            bundle.env.forEach { (k, v) -> put(k, v) }
                        })
                        if (!bundle.oauthClientSecret.isNullOrBlank()) {
                            put("oauthClientSecret", bundle.oauthClientSecret)
                        }
                    })
                }
            }
            val response = sendCommand(
                buildJsonObject {
                    put("type", "sync_mcp_secrets")
                    put("servers", serversObj)
                }
            )
            requireSuccess(response, "Failed to sync MCP secrets")
        }.onFailure { Log.e(TAG, "MCP secret sync failed", it) }
    }

    override suspend fun syncMcpOAuthStates(states: JsonObject): Result<JsonObject> = runCatching {
        if (_status.value != AgentRuntimeStatus.READY) return@runCatching buildJsonObject {}
        val response = sendCommand(
            buildJsonObject {
                put("type", "sync_mcp_oauth_states")
                put("states", states)
            }
        )
        requireSuccess(response, "Failed to sync MCP OAuth states")
        response["data"]?.jsonObject ?: buildJsonObject {}
    }

    override suspend fun getMcpStatus(): Result<JsonObject> = runCatching {
        ensureStarted().getOrThrow()
        val response = sendCommand(buildJsonObject { put("type", "get_mcp_status") })
        requireSuccess(response, "Failed to read MCP status")
        response["data"]?.jsonObject ?: buildJsonObject {}
    }

    override suspend fun mcpDiscoverServer(server: JsonObject, secrets: JsonObject?): Result<JsonObject> = runCatching {
        ensureStarted().getOrThrow()
        val response = sendCommand(
            buildJsonObject {
                put("type", "mcp_discover_server")
                put("server", server)
                if (secrets != null) put("secrets", secrets)
            }
        )
        requireSuccess(response, "MCP server discovery failed")
        response["data"]?.jsonObject ?: error("Pi returned no MCP discovery result")
    }

    override suspend fun mcpReconnectServer(
        serverId: String?,
        server: JsonObject?,
        secrets: JsonObject?
    ): Result<JsonObject> = runCatching {
        ensureStarted().getOrThrow()
        val response = sendCommand(
            buildJsonObject {
                put("type", "mcp_reconnect_server")
                if (!serverId.isNullOrBlank()) put("serverId", serverId)
                if (server != null) put("server", server)
                if (secrets != null) put("secrets", secrets)
            }
        )
        requireSuccess(response, "MCP server reconnect failed")
        response["data"]?.jsonObject ?: error("Pi returned no MCP reconnect result")
    }

    override suspend fun mcpOAuthPreflight(
        serverId: String?,
        serverName: String?,
        serverUrl: String,
        clientId: String?,
        scope: String?,
        authServerMetadataUrl: String?,
        cimdBaseUrl: String?,
        tokenBrokerUrl: String?
    ): Result<JsonObject> = runCatching {
        ensureStarted().getOrThrow()
        val response = sendCommand(
            buildJsonObject {
                put("type", "mcp_oauth_preflight")
                if (!serverId.isNullOrBlank()) put("serverId", serverId)
                if (!serverName.isNullOrBlank()) put("serverName", serverName)
                put("serverUrl", serverUrl)
                if (!clientId.isNullOrBlank()) put("clientId", clientId)
                if (!scope.isNullOrBlank()) put("scope", scope)
                if (!authServerMetadataUrl.isNullOrBlank()) put("authServerMetadataUrl", authServerMetadataUrl)
                if (!cimdBaseUrl.isNullOrBlank()) put("cimdBaseUrl", cimdBaseUrl)
                if (!tokenBrokerUrl.isNullOrBlank()) put("tokenBrokerUrl", tokenBrokerUrl)
            }
        )
        requireSuccess(response, "MCP OAuth preflight failed")
        response["data"]?.jsonObject ?: error("Pi returned no OAuth preflight result")
    }

    override suspend fun mcpOAuthStart(
        serverId: String?,
        serverName: String?,
        serverUrl: String,
        clientId: String?,
        clientSecret: String?,
        scope: String?,
        authServerMetadataUrl: String?,
        clientRegistration: String?,
        cimdBaseUrl: String?,
        tokenBrokerUrl: String?
    ): Result<JsonObject> = runCatching {
        ensureStarted().getOrThrow()
        val response = sendCommand(
            buildJsonObject {
                put("type", "mcp_oauth_start")
                if (!serverId.isNullOrBlank()) put("serverId", serverId)
                if (!serverName.isNullOrBlank()) put("serverName", serverName)
                put("serverUrl", serverUrl)
                if (!clientId.isNullOrBlank()) put("clientId", clientId)
                if (!clientSecret.isNullOrBlank()) put("clientSecret", clientSecret)
                if (!scope.isNullOrBlank()) put("scope", scope)
                if (!authServerMetadataUrl.isNullOrBlank()) put("authServerMetadataUrl", authServerMetadataUrl)
                if (!clientRegistration.isNullOrBlank()) put("clientRegistration", clientRegistration)
                if (!cimdBaseUrl.isNullOrBlank()) put("cimdBaseUrl", cimdBaseUrl)
                if (!tokenBrokerUrl.isNullOrBlank()) put("tokenBrokerUrl", tokenBrokerUrl)
            }
        )
        requireSuccess(response, "Could not start MCP OAuth sign-in")
        response["data"]?.jsonObject ?: error("Pi returned no OAuth start result")
    }

    override suspend fun mcpOAuthComplete(payload: JsonObject): Result<JsonObject> = runCatching {
        ensureStarted().getOrThrow()
        val response = sendCommand(JsonObject(payload + ("type" to JsonPrimitive("mcp_oauth_complete"))))
        requireSuccess(response, "Could not complete MCP OAuth sign-in")
        response["data"]?.jsonObject ?: error("Pi returned no OAuth completion result")
    }

    override suspend fun mcpOAuthLogout(
        serverId: String?,
        serverName: String?,
        serverUrl: String?,
        clientId: String?,
        clientSecret: String?
    ): Result<JsonObject> = runCatching {
        ensureStarted().getOrThrow()
        val response = sendCommand(
            buildJsonObject {
                put("type", "mcp_oauth_logout")
                if (!serverId.isNullOrBlank()) put("serverId", serverId)
                if (!serverName.isNullOrBlank()) put("serverName", serverName)
                if (!serverUrl.isNullOrBlank()) put("serverUrl", serverUrl)
                if (!clientId.isNullOrBlank()) put("clientId", clientId)
                if (!clientSecret.isNullOrBlank()) put("clientSecret", clientSecret)
            }
        )
        requireSuccess(response, "Could not disconnect MCP OAuth session")
        response["data"]?.jsonObject ?: buildJsonObject {}
    }

    override suspend fun reloadAgentResources(): Result<Unit> = runCatching {
        if (_status.value != AgentRuntimeStatus.READY) return@runCatching
        val resp = sendCommand(buildJsonObject { put("type", "reload_resources") })
        if (resp["success"]?.jsonPrimitive?.booleanOrNull != true) {
            error(resp["error"]?.jsonPrimitive?.contentOrNull ?: "Failed to reload agent resources")
        }
    }

    override suspend fun setApprovalPolicy(policy: ApprovalPolicy) {
        if (_status.value != AgentRuntimeStatus.READY) return
        runCatching {
            val response = sendCommand(
                buildJsonObject {
                    put("type", "set_approval_policy")
                    put("policy", policy.wireValue)
                }
            )
            requireSuccess(response, "Failed to update approval policy")
        }.onFailure { Log.e(TAG, "Approval policy update failed", it) }
    }

    override suspend fun setPlanMode(enabled: Boolean) {
        if (_status.value != AgentRuntimeStatus.READY) return
        runCatching {
            val response = sendCommand(
                buildJsonObject {
                    put("type", "set_approval_policy")
                    put("policy", if (enabled) "plan" else "ask_all")
                }
            )
            requireSuccess(response, "Failed to update Plan mode")
        }.onFailure { Log.e(TAG, "Plan mode update failed", it) }
    }

    override suspend fun refreshModels() {
        runCatching {
            val resp = sendCommand(buildJsonObject { put("type", "get_available_models") })
            val modelsArr = resp["data"]?.jsonObject?.get("models")?.jsonArray ?: return
            val parsed = modelsArr.mapNotNull { elem ->
                val obj = elem.jsonObject
                val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                val provider = obj["provider"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                AgentModelInfo(
                    id = id,
                    name = obj["name"]?.jsonPrimitive?.contentOrNull ?: id,
                    provider = provider,
                    reasoning = obj["reasoning"]?.jsonPrimitive?.booleanOrNull ?: false,
                    contextWindow = obj["contextWindow"]?.jsonPrimitive?.intOrNull ?: 0,
                    hasAuth = obj["hasAuth"]?.jsonPrimitive?.booleanOrNull ?: false,
                    input = obj["input"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: listOf("text"),
                    maxTokens = obj["maxTokens"]?.jsonPrimitive?.intOrNull ?: 0,
                    cost = obj["cost"]?.jsonObject
                )
            }
            _availableModels.value = parsed
        }
    }

    override suspend fun openSession(
        taskId: String,
        cwd: String,
        sessionFile: String?,
        newSession: Boolean,
        provider: String?,
        modelId: String?
    ): Result<Pair<String?, String?>> = runCatching {
        ensureStarted().getOrThrow()
        activeTaskId = taskId
        val resp = sendCommand(
            buildJsonObject {
                put("type", "open_session")
                put("taskId", taskId)
                put("cwd", cwd)
                if (!sessionFile.isNullOrBlank()) put("sessionFile", sessionFile)
                put("newSession", newSession)
                if (!provider.isNullOrBlank()) put("provider", provider)
                if (!modelId.isNullOrBlank()) put("modelId", modelId)
            }
        )
        if (resp["success"]?.jsonPrimitive?.booleanOrNull != true) {
            error(resp["error"]?.jsonPrimitive?.contentOrNull ?: "Failed to open agent session")
        }
        val data = resp["data"]?.jsonObject
        val sid = data?.get("sessionId")?.jsonPrimitive?.contentOrNull
        val sfile = data?.get("sessionFile")?.jsonPrimitive?.contentOrNull
        _events.tryEmit(AgentStreamEvent.SessionOpened(taskId, sid, sfile))
        sid to sfile
    }

    override suspend fun sendPrompt(
        taskId: String,
        message: String,
        streamingBehavior: String?,
        images: List<AgentImageInput>
    ): Result<Unit> = runCatching {
        ensureStarted().getOrThrow()
        activeTaskId = taskId
        val resp = sendCommand(
            buildJsonObject {
                put("type", "prompt")
                put("taskId", taskId)
                put("message", message)
                if (streamingBehavior != null) put("streamingBehavior", streamingBehavior)
                if (images.isNotEmpty()) put("images", encodeImages(images))
            }
        )
        requireSuccess(resp, "Failed to submit prompt to agent")
    }

    override suspend fun steer(
        taskId: String,
        message: String,
        images: List<AgentImageInput>
    ): Result<Unit> = runCatching {
        ensureStarted().getOrThrow()
        activeTaskId = taskId
        val resp = sendCommand(
            buildJsonObject {
                put("type", "steer")
                put("taskId", taskId)
                put("message", message)
                if (images.isNotEmpty()) put("images", encodeImages(images))
            }
        )
        requireSuccess(resp, "Failed to steer the active agent turn")
    }

    override suspend fun followUp(
        taskId: String,
        message: String,
        images: List<AgentImageInput>
    ): Result<Unit> = runCatching {
        ensureStarted().getOrThrow()
        activeTaskId = taskId
        val resp = sendCommand(
            buildJsonObject {
                put("type", "follow_up")
                put("taskId", taskId)
                put("message", message)
                if (images.isNotEmpty()) put("images", encodeImages(images))
            }
        )
        requireSuccess(resp, "Failed to queue agent follow-up")
    }

    override suspend fun compact(customInstructions: String?): Result<JsonObject> {
        return try {
            ensureStarted().getOrThrow()
            val resp = sendCommand(
                buildJsonObject {
                    put("type", "compact")
                    if (!customInstructions.isNullOrBlank()) put("customInstructions", customInstructions)
                },
                timeoutMs = longCommandTimeoutMs
            )
            requireSuccess(resp, "Failed to compact session")
            Result.success(resp["data"]?.jsonObject ?: error("Pi returned no compaction result"))
        } catch (e: TimeoutCancellationException) {
            sendBestEffortAbortCommand("abort_compaction")
            Result.failure(e)
        } catch (e: CancellationException) {
            sendBestEffortAbortCommand("abort_compaction")
            throw e
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    override suspend fun clearQueuedMessages(): Result<JsonObject> = runCatching {
        ensureStarted().getOrThrow()
        val response = sendCommand(buildJsonObject { put("type", "clear_queue") })
        requireSuccess(response, "Failed to clear queued messages")
        response["data"]?.jsonObject ?: error("Pi returned no cleared queue")
    }

    override suspend fun getSessionState(): Result<JsonObject> = runCatching {
        ensureStarted().getOrThrow()
        val resp = sendCommand(buildJsonObject { put("type", "get_state") })
        requireSuccess(resp, "Failed to read session state")
        resp["data"]?.jsonObject ?: error("Pi returned no session state")
    }

    override suspend fun getSessionMessages(): Result<JsonArray> = runCatching {
        ensureStarted().getOrThrow()
        val resp = sendCommand(buildJsonObject { put("type", "get_messages") })
        requireSuccess(resp, "Failed to read session messages")
        resp["data"]?.jsonObject?.get("messages")?.jsonArray
            ?: error("Pi returned no session messages")
    }

    override suspend fun getSessionTree(): Result<JsonObject> = runCatching {
        ensureStarted().getOrThrow()
        val response = sendCommand(buildJsonObject { put("type", "get_session_tree") })
        requireSuccess(response, "Failed to read session tree")
        response["data"]?.jsonObject ?: error("Pi returned no session tree")
    }

    override suspend fun navigateSessionTree(
        targetId: String,
        summarize: Boolean,
        customInstructions: String?,
        replaceInstructions: Boolean,
        label: String?
    ): Result<JsonObject> {
        return try {
            require(targetId.isNotBlank()) { "Session tree entry id cannot be blank" }
            ensureStarted().getOrThrow()
            val response = sendCommand(
                buildJsonObject {
                    put("type", "navigate_tree")
                    put("targetId", targetId)
                    put("summarize", summarize)
                    if (!customInstructions.isNullOrBlank()) put("customInstructions", customInstructions)
                    put("replaceInstructions", replaceInstructions)
                    if (!label.isNullOrBlank()) put("label", label)
                },
                timeoutMs = longCommandTimeoutMs
            )
            requireSuccess(response, "Failed to navigate session tree")
            Result.success(response["data"]?.jsonObject ?: error("Pi returned no session navigation result"))
        } catch (e: TimeoutCancellationException) {
            if (summarize) sendBestEffortAbortCommand("abort_branch_summary")
            Result.failure(e)
        } catch (e: CancellationException) {
            if (summarize) sendBestEffortAbortCommand("abort_branch_summary")
            throw e
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    override suspend fun forkSession(taskId: String, leafId: String): Result<Pair<String?, String?>> = runCatching {
        require(taskId.isNotBlank()) { "Task id cannot be blank" }
        require(leafId.isNotBlank()) { "Session tree entry id cannot be blank" }
        ensureStarted().getOrThrow()
        val response = sendCommand(buildJsonObject {
            put("type", "fork_session")
            put("taskId", taskId)
            put("leafId", leafId)
        })
        requireSuccess(response, "Failed to fork session")
        val data = response["data"]?.jsonObject ?: error("Pi returned no forked session")
        val sessionId = data["sessionId"]?.jsonPrimitive?.contentOrNull
        val sessionFile = data["sessionFile"]?.jsonPrimitive?.contentOrNull
        activeTaskId = taskId
        _events.tryEmit(AgentStreamEvent.SessionOpened(taskId, sessionId, sessionFile))
        sessionId to sessionFile
    }

    override suspend fun exportSession(): Result<String> = runCatching {
        ensureStarted().getOrThrow()
        val response = sendCommand(buildJsonObject { put("type", "export_session") })
        requireSuccess(response, "Failed to export session")
        response["data"]?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull
            ?: error("Pi returned no exported session content")
    }

    override suspend fun importSession(taskId: String, content: String): Result<Pair<String?, String?>> = runCatching {
        require(taskId.isNotBlank()) { "Task id cannot be blank" }
        require(content.isNotBlank()) { "Session content cannot be blank" }
        ensureStarted().getOrThrow()
        val response = sendCommand(buildJsonObject {
            put("type", "import_session")
            put("taskId", taskId)
            put("content", content)
        })
        requireSuccess(response, "Failed to import session")
        val data = response["data"]?.jsonObject ?: error("Pi returned no imported session")
        val sessionId = data["sessionId"]?.jsonPrimitive?.contentOrNull
        val sessionFile = data["sessionFile"]?.jsonPrimitive?.contentOrNull
        activeTaskId = taskId
        _events.tryEmit(AgentStreamEvent.SessionOpened(taskId, sessionId, sessionFile))
        sessionId to sessionFile
    }

    override suspend fun setSessionName(name: String): Result<Unit> = runCatching {
        ensureStarted().getOrThrow()
        val response = sendCommand(buildJsonObject {
            put("type", "set_session_name")
            put("name", name)
        })
        requireSuccess(response, "Failed to rename session")
    }

    override suspend fun setQueueModes(steeringMode: String, followUpMode: String): Result<JsonObject> = runCatching {
        require(steeringMode in setOf("one-at-a-time", "all")) { "Invalid steering queue mode" }
        require(followUpMode in setOf("one-at-a-time", "all")) { "Invalid follow-up queue mode" }
        ensureStarted().getOrThrow()
        val response = sendCommand(buildJsonObject {
            put("type", "set_queue_modes")
            put("steeringMode", steeringMode)
            put("followUpMode", followUpMode)
        })
        requireSuccess(response, "Failed to update Pi queue modes")
        response["data"]?.jsonObject ?: error("Pi returned no queue mode state")
    }

    override suspend fun setAutoCompactionEnabled(enabled: Boolean): Result<Unit> = runCatching {
        ensureStarted().getOrThrow()
        val response = sendCommand(buildJsonObject {
            put("type", "set_auto_compaction")
            put("enabled", enabled)
        })
        requireSuccess(response, "Failed to update automatic compaction")
    }

    override suspend fun setAutoRetryEnabled(enabled: Boolean): Result<Unit> = runCatching {
        ensureStarted().getOrThrow()
        val response = sendCommand(buildJsonObject {
            put("type", "set_auto_retry")
            put("enabled", enabled)
        })
        requireSuccess(response, "Failed to update automatic retry")
    }

    override suspend fun abortCompaction(): Result<Unit> = runCatching {
        ensureStarted().getOrThrow()
        val response = sendCommand(buildJsonObject { put("type", "abort_compaction") })
        requireSuccess(response, "Failed to abort compaction")
    }

    override suspend fun abortBranchSummary(): Result<Unit> = runCatching {
        ensureStarted().getOrThrow()
        val response = sendCommand(buildJsonObject { put("type", "abort_branch_summary") })
        requireSuccess(response, "Failed to abort branch summary")
    }

    override suspend fun setActiveTools(toolNames: List<String>): Result<JsonArray> = runCatching {
        require(toolNames.none { it.isBlank() }) { "Tool names cannot be blank" }
        ensureStarted().getOrThrow()
        val response = sendCommand(buildJsonObject {
            put("type", "set_active_tools")
            put("toolNames", buildJsonArray { toolNames.forEach { add(JsonPrimitive(it)) } })
        })
        requireSuccess(response, "Failed to update active tools")
        response["data"]?.jsonObject?.get("active")?.jsonArray
            ?: error("Pi returned no active tool list")
    }

    override suspend fun getExtensionCommands(): Result<JsonObject> = runCatching {
        ensureStarted().getOrThrow()
        val response = sendCommand(buildJsonObject { put("type", "get_extension_commands") })
        requireSuccess(response, "Failed to read extension commands")
        response["data"]?.jsonObject ?: error("Pi returned no extension command inventory")
    }

    override suspend fun getSessionTools(): Result<JsonObject> = runCatching {
        ensureStarted().getOrThrow()
        val response = sendCommand(buildJsonObject { put("type", "get_tools") })
        requireSuccess(response, "Failed to read session tools")
        response["data"]?.jsonObject ?: error("Pi returned no session tool information")
    }

    override suspend fun setModel(provider: String, modelId: String): Result<Unit> = runCatching {
        ensureStarted().getOrThrow()
        val resp = sendCommand(
            buildJsonObject {
                put("type", "set_model")
                put("provider", provider)
                put("modelId", modelId)
            }
        )
        if (resp["success"]?.jsonPrimitive?.booleanOrNull != true) {
            error(resp["error"]?.jsonPrimitive?.contentOrNull ?: "Failed to switch model")
        }
    }

    override suspend fun cycleModel(direction: String): Result<JsonObject> = runCatching {
        require(direction == "forward" || direction == "backward") { "Direction must be forward or backward" }
        ensureStarted().getOrThrow()
        val response = sendCommand(buildJsonObject {
            put("type", "cycle_model")
            put("direction", direction)
        })
        requireSuccess(response, "Failed to cycle model")
        response["data"]?.jsonObject ?: error("Pi returned no model-cycle result")
    }

    override suspend fun setThinkingLevel(level: String): Result<JsonObject> = runCatching {
        require(level.isNotBlank()) { "Thinking level cannot be blank" }
        ensureStarted().getOrThrow()
        val response = sendCommand(buildJsonObject {
            put("type", "set_thinking_level")
            put("level", level)
        })
        requireSuccess(response, "Failed to set thinking level")
        response["data"]?.jsonObject ?: error("Pi returned no thinking-level result")
    }

    override suspend fun cycleThinkingLevel(): Result<JsonObject> = runCatching {
        ensureStarted().getOrThrow()
        val response = sendCommand(buildJsonObject { put("type", "cycle_thinking_level") })
        requireSuccess(response, "Failed to cycle thinking level")
        response["data"]?.jsonObject ?: error("Pi returned no thinking-level result")
    }

    override suspend fun getThinkingLevels(): Result<JsonObject> = runCatching {
        ensureStarted().getOrThrow()
        val response = sendCommand(buildJsonObject { put("type", "get_thinking_levels") })
        requireSuccess(response, "Failed to read thinking levels")
        response["data"]?.jsonObject ?: error("Pi returned no thinking-level information")
    }

    override suspend fun abortRun(): Result<Unit> = runCatching {
        if (_status.value != AgentRuntimeStatus.READY) return@runCatching
        _pendingApproval.value?.let { pending ->
            respondToApproval(pending.id, approved = false)
        }
        val response = sendCommand(buildJsonObject { put("type", "abort") })
        requireSuccess(response, "Failed to stop the active agent run")
    }

    override suspend fun stopRuntime(): Result<Unit> = startMutex.withLock {
        val currentStatus = _status.value
        if (currentStatus == AgentRuntimeStatus.NOT_STARTED || currentStatus == AgentRuntimeStatus.STOPPED) {
            return@withLock Result.success(Unit)
        }
        _status.value = AgentRuntimeStatus.STOPPING
        _statusMessage.value = "Stopping agent runtime..."
        flushBufferedDeltas()
        val activeSocket = socket
        if (activeSocket != null && activeSocket.isConnected && !activeSocket.isClosed) {
            runCatching {
                sendCommand(buildJsonObject { put("type", "shutdown") }, timeoutMs = 2_000L)
            }
        }
        runCatching { activeSocket?.close() }
        socket = null
        writer = null
        ipcInfoFile.delete()
        val stoppedErr = IOException("Agent runtime stopped")
        pendingResponses.values.forEach { it.completeExceptionally(stoppedErr) }
        pendingResponses.clear()
        _pendingApproval.value = null
        _status.value = AgentRuntimeStatus.STOPPED
        _statusMessage.value = "Agent runtime stopped"
        Result.success(Unit)
    }

    override suspend fun getDiagnostics(): Result<JsonObject> = runCatching {
        ensureStarted().getOrThrow()
        val response = sendCommand(buildJsonObject { put("type", "get_diagnostics") })
        requireSuccess(response, "Failed to read runtime diagnostics")
        response["data"]?.jsonObject ?: error("Pi returned no diagnostics data")
    }

    override suspend fun getPiSettings(): Result<JsonObject> = runCatching {
        ensureStarted().getOrThrow()
        val response = sendCommand(buildJsonObject { put("type", "get_settings") })
        requireSuccess(response, "Failed to read Pi settings")
        response["data"]?.jsonObject ?: error("Pi returned no settings data")
    }

    override suspend fun updatePiSettings(patch: JsonObject): Result<JsonObject> = runCatching {
        ensureStarted().getOrThrow()
        val response = sendCommand(JsonObject(patch + ("type" to JsonPrimitive("update_settings"))))
        requireSuccess(response, "Failed to update Pi settings")
        response["data"]?.jsonObject ?: error("Pi returned no updated settings data")
    }

    override suspend fun setExtensionEnabled(path: String, enabled: Boolean): Result<JsonObject> = runCatching {
        require(path.isNotBlank()) { "Extension path cannot be blank" }
        ensureStarted().getOrThrow()
        val response = sendCommand(
            buildJsonObject {
                put("type", "set_extension_enabled")
                put("path", path)
                put("enabled", enabled)
            },
            timeoutMs = longCommandTimeoutMs
        )
        requireSuccess(response, "Failed to update extension state")
        response["data"]?.jsonObject ?: buildJsonObject {}
    }

    override suspend fun syncEditorState(text: String, selectionStart: Int, selectionEnd: Int): Result<Unit> = runCatching {
        if (_status.value != AgentRuntimeStatus.READY) return@runCatching
        val response = sendCommand(
            buildJsonObject {
                put("type", "update_editor_state")
                put("text", text)
                put("selectionStart", selectionStart)
                put("selectionEnd", selectionEnd)
            }
        )
        requireSuccess(response, "Failed to sync editor state")
    }

    override suspend fun triggerShortcut(key: String): Result<JsonObject> = runCatching {
        require(key.isNotBlank()) { "Shortcut key cannot be blank" }
        ensureStarted().getOrThrow()
        val response = sendCommand(
            buildJsonObject {
                put("type", "trigger_shortcut")
                put("key", key)
            }
        )
        requireSuccess(response, "Failed to trigger shortcut '$key'")
        response["data"]?.jsonObject ?: buildJsonObject {}
    }

    override suspend fun respondToExtensionUi(requestId: String, response: JsonObject): Result<Unit> = runCatching {
        require(requestId.isNotBlank()) { "Extension UI request id cannot be blank" }
        check(_status.value == AgentRuntimeStatus.READY && socket?.isConnected == true && socket?.isClosed == false) {
            "The extension UI request is no longer connected to its Pi session"
        }
        writeJsonLine(buildJsonObject {
            put("type", "extension_ui_response")
            put("id", requestId)
            response.forEach { (key, value) -> put(key, value) }
        })
    }

    override suspend fun respondToApproval(requestId: String, approved: Boolean) {
        if (_pendingApproval.value?.id == requestId) {
            _pendingApproval.value = null
        }
        respondToExtensionUi(
            requestId,
            buildJsonObject { put("confirmed", approved) }
        ).onFailure { Log.e(TAG, "Failed to respond to approval request", it) }
    }



    private fun encodeImages(images: List<AgentImageInput>): JsonArray {
        var totalBytes = 0L
        return buildJsonArray {
            images.forEach { image ->
                require(image.data.isNotBlank()) { "Image data cannot be blank" }
                require(image.mimeType in setOf("image/jpeg", "image/png", "image/gif", "image/webp")) {
                    "Unsupported image MIME type: ${image.mimeType}"
                }
                val decodedSize = Base64.decode(image.data, Base64.DEFAULT).size
                require(decodedSize <= MAX_IMAGE_BYTES) { "Image exceeds the 10 MB attachment limit" }
                totalBytes += decodedSize
                require(totalBytes <= MAX_TOTAL_IMAGE_BYTES) { "Combined images exceed the 20 MB prompt limit" }
                add(buildJsonObject {
                    put("type", "image")
                    put("data", image.data)
                    put("mimeType", image.mimeType)
                })
            }
        }
    }

    private fun requireSuccess(response: JsonObject, fallbackMessage: String) {
        if (response["success"]?.jsonPrimitive?.booleanOrNull != true) {
            error(response["error"]?.jsonPrimitive?.contentOrNull ?: fallbackMessage)
        }
    }

    private fun sendBestEffortAbortCommand(commandType: String) {
        scope.launch {
            if (_status.value != AgentRuntimeStatus.READY) return@launch
            runCatching {
                writeJsonLine(buildJsonObject {
                    put("type", commandType)
                    put("id", UUID.randomUUID().toString())
                })
            }
        }
    }

    private fun resolveCommandTimeoutMs(payload: JsonObject): Long {
        val type = payload["type"]?.jsonPrimitive?.contentOrNull
        return if (type in LONG_COMMANDS) longCommandTimeoutMs else defaultCommandTimeoutMs
    }

    private suspend fun sendCommand(payload: JsonObject, timeoutMs: Long? = null): JsonObject {
        val id = UUID.randomUUID().toString()
        val withId = JsonObject(payload + ("id" to JsonPrimitive(id)))
        return sendRawCommand(withId, overrideId = id, timeoutMs = timeoutMs ?: resolveCommandTimeoutMs(payload))
    }

    private suspend fun sendRawCommand(
        payload: JsonObject,
        overrideId: String,
        timeoutMs: Long = defaultCommandTimeoutMs
    ): JsonObject {
        val deferred = CompletableDeferred<JsonObject>()
        pendingResponses[overrideId] = deferred
        return try {
            writeJsonLine(payload)
            withTimeout(timeoutMs) { deferred.await() }
        } finally {
            pendingResponses.remove(overrideId)
        }
    }

    private suspend fun writeJsonLine(payload: JsonObject) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val w = writer ?: error("Agent runtime IPC socket is not connected")
            w.write(payload.toString())
            w.newLine()
            w.flush()
        }
    }

    private fun enqueueDelta(taskId: String, isThinking: Boolean, delta: String, rawEvent: JsonObject) {
        var shouldFlushPrev = false
        var prevTaskId: String? = null
        var prevIsThinking = false
        var prevText = ""
        var prevEvent: JsonObject? = null
        synchronized(deltaLock) {
            if (bufferedDeltaText.isNotEmpty() && (bufferedDeltaTaskId != taskId || bufferedDeltaIsThinking != isThinking)) {
                shouldFlushPrev = true
                prevTaskId = bufferedDeltaTaskId
                prevIsThinking = bufferedDeltaIsThinking
                prevText = bufferedDeltaText.toString()
                prevEvent = bufferedDeltaLastEvent
                bufferedDeltaText.setLength(0)
            }
            bufferedDeltaTaskId = taskId
            bufferedDeltaIsThinking = isThinking
            bufferedDeltaText.append(delta)
            bufferedDeltaLastEvent = rawEvent
            if (deltaFlushJob == null || deltaFlushJob?.isActive != true) {
                deltaFlushJob = scope.launch {
                    delay(batchWindowMs.coerceAtLeast(1L))
                    flushBufferedDeltas()
                }
            }
        }
        if (shouldFlushPrev && prevTaskId != null && prevText.isNotEmpty()) {
            emitDeltaEvent(prevTaskId, prevIsThinking, prevText, prevEvent)
        }
    }

    private fun flushBufferedDeltas() {
        val taskId: String
        val isThinking: Boolean
        val text: String
        val rawEvent: JsonObject?
        synchronized(deltaLock) {
            deltaFlushJob?.cancel()
            deltaFlushJob = null
            if (bufferedDeltaText.isEmpty() || bufferedDeltaTaskId == null) return
            taskId = bufferedDeltaTaskId!!
            isThinking = bufferedDeltaIsThinking
            text = bufferedDeltaText.toString()
            rawEvent = bufferedDeltaLastEvent
            bufferedDeltaText.setLength(0)
            bufferedDeltaTaskId = null
            bufferedDeltaLastEvent = null
        }
        emitDeltaEvent(taskId, isThinking, text, rawEvent)
    }

    private fun emitDeltaEvent(taskId: String, isThinking: Boolean, delta: String, rawEvent: JsonObject?) {
        if (delta.isEmpty()) return
        val event = if (isThinking) {
            AgentStreamEvent.ThinkingDelta(taskId, delta, rawEvent)
        } else {
            AgentStreamEvent.TextDelta(taskId, delta, rawEvent)
        }
        _events.tryEmit(event)
    }

    private fun parseUsageObject(usageObj: JsonObject?): AgentMessageUsage? {
        if (usageObj == null) return null
        val input = usageObj["input"]?.jsonPrimitive?.intOrNull
        val output = usageObj["output"]?.jsonPrimitive?.intOrNull
        val cacheRead = usageObj["cacheRead"]?.jsonPrimitive?.intOrNull
        val cacheWrite = usageObj["cacheWrite"]?.jsonPrimitive?.intOrNull
        val total = usageObj["totalTokens"]?.jsonPrimitive?.intOrNull
        val cost = usageObj["cost"]?.jsonObject?.get("total")?.jsonPrimitive?.doubleOrNull
        if (input == null && output == null && cacheRead == null && cacheWrite == null && total == null && cost == null) {
            return null
        }
        return AgentMessageUsage(input, output, cacheRead, cacheWrite, total, cost)
    }

    private fun handleIncomingJsonLine(line: String) {
        val obj = runCatching { json.parseToJsonElement(line).jsonObject }.getOrNull()
        if (obj == null) {
            flushBufferedDeltas()
            val snippet = line.take(120)
            Log.w(TAG, "Malformed JSONL from embedded host: $snippet")
            _events.tryEmit(
                AgentStreamEvent.RuntimeError(
                    activeTaskId,
                    "Malformed JSONL received from agent runtime: $snippet",
                    buildJsonObject {}
                )
            )
            return
        }
        val type = obj["type"]?.jsonPrimitive?.contentOrNull ?: return

        if (type == "response") {
            val cmd = obj["command"]?.jsonPrimitive?.contentOrNull
            val id = obj["id"]?.jsonPrimitive?.contentOrNull
            val key = if (cmd == "auth") "auth" else id
            if (key != null) {
                pendingResponses.remove(key)?.complete(obj)
            }
            return
        }

        val taskId = obj["taskId"]?.jsonPrimitive?.contentOrNull ?: activeTaskId

        // Batch rapid text/thinking deltas losslessly without flooding the SharedFlow buffer.
        if (type == "message_update") {
            val ame = obj["assistantMessageEvent"]?.jsonObject ?: return
            val ameType = ame["type"]?.jsonPrimitive?.contentOrNull
            val delta = ame["delta"]?.jsonPrimitive?.contentOrNull ?: ""
            when (ameType) {
                "text_delta" -> if (delta.isNotEmpty()) enqueueDelta(taskId, isThinking = false, delta = delta, rawEvent = ame)
                "thinking_delta" -> if (delta.isNotEmpty()) enqueueDelta(taskId, isThinking = true, delta = delta, rawEvent = ame)
                else -> {
                    flushBufferedDeltas()
                    _events.tryEmit(AgentStreamEvent.PiEvent(taskId, type, obj))
                }
            }
            return
        }

        // Flush any buffered text/thinking deltas before emitting non-delta barrier events.
        flushBufferedDeltas()
        _events.tryEmit(AgentStreamEvent.PiEvent(taskId, type, obj))

        when (type) {
            "agent_start" -> _events.tryEmit(AgentStreamEvent.AgentStart(taskId, obj))
            "agent_end" -> _events.tryEmit(AgentStreamEvent.AgentEnd(taskId, obj))
            "prompt_completed" -> {
                val stillStreaming = obj["isStreaming"]?.jsonPrimitive?.booleanOrNull ?: false
                _events.tryEmit(AgentStreamEvent.PromptCompleted(taskId, stillStreaming, obj))
            }
            "turn_start" -> _events.tryEmit(AgentStreamEvent.TurnStart(taskId, obj))
            "turn_end" -> _events.tryEmit(AgentStreamEvent.TurnEnd(taskId, obj))
            "message_end" -> {
                val msg = obj["message"]?.jsonObject ?: return
                val role = msg["role"]?.jsonPrimitive?.contentOrNull ?: "assistant"
                val text = extractTextContent(msg["content"])
                val err = msg["errorMessage"]?.jsonPrimitive?.contentOrNull
                val usage = parseUsageObject(msg["usage"]?.jsonObject)
                _events.tryEmit(AgentStreamEvent.MessageEnd(taskId, role, text, err, msg, usage))
            }
            "tool_execution_start" -> {
                val callId = obj["toolCallId"]?.jsonPrimitive?.contentOrNull ?: return
                val toolName = obj["toolName"]?.jsonPrimitive?.contentOrNull ?: "tool"
                val argsSummary = summarizeToolArgs(toolName, obj["args"])
                _events.tryEmit(AgentStreamEvent.ToolExecutionStart(taskId, callId, toolName, argsSummary, obj["args"]?.jsonObject))
            }
            "tool_execution_update" -> {
                val callId = obj["toolCallId"]?.jsonPrimitive?.contentOrNull ?: return
                val toolName = obj["toolName"]?.jsonPrimitive?.contentOrNull ?: "tool"
                val partial = extractTextContent(obj["partialResult"]?.jsonObject?.get("content"))
                _events.tryEmit(AgentStreamEvent.ToolExecutionUpdate(taskId, callId, toolName, partial, obj["partialResult"]?.jsonObject))
            }
            "tool_execution_end" -> {
                val callId = obj["toolCallId"]?.jsonPrimitive?.contentOrNull ?: return
                val toolName = obj["toolName"]?.jsonPrimitive?.contentOrNull ?: "tool"
                val isError = obj["isError"]?.jsonPrimitive?.booleanOrNull ?: false
                val output = extractTextContent(obj["result"]?.jsonObject?.get("content"))
                _events.tryEmit(AgentStreamEvent.ToolExecutionEnd(taskId, callId, toolName, output, isError, obj["result"]?.jsonObject))
            }
            "extension_ui_request" -> {
                val method = obj["method"]?.jsonPrimitive?.contentOrNull
                val reqId = obj["id"]?.jsonPrimitive?.contentOrNull ?: return
                when (method) {
                    "confirm" -> {
                        val req = AgentApprovalRequest(
                            id = reqId,
                            taskId = taskId,
                            title = obj["title"]?.jsonPrimitive?.contentOrNull ?: "Approval required",
                            message = obj["message"]?.jsonPrimitive?.contentOrNull ?: ""
                        )
                        _pendingApproval.value = req
                        _events.tryEmit(AgentStreamEvent.ApprovalNeeded(req))
                        _events.tryEmit(AgentStreamEvent.ExtensionUiRequest(taskId, reqId, method, obj))
                    }
                    "notify" -> {
                        val msg = obj["message"]?.jsonPrimitive?.contentOrNull ?: return
                        val notifyType = obj["notifyType"]?.jsonPrimitive?.contentOrNull
                        _events.tryEmit(AgentStreamEvent.ExtensionNotify(msg, notifyType))
                        _events.tryEmit(AgentStreamEvent.ExtensionUiRequest(taskId, reqId, method, obj))
                    }
                    "select", "input", "setStatus", "setWidget", "setTitle", "setHeader",
                    "setFooter", "setWorkingMessage", "setWorkingVisible", "setWorkingIndicator",
                    "setHiddenThinkingLabel", "setToolsExpanded", "custom", "editor",
                    "pasteToEditor", "setEditorText", "getEditorText", "setEditorComponent",
                    "getEditorComponent", "addAutocompleteProvider", "onTerminalInput", "setTheme" -> {
                        _events.tryEmit(AgentStreamEvent.ExtensionUiRequest(taskId, reqId, method, obj))
                    }
                }
            }
            "mcp_oauth_state_changed" -> {
                val states = obj["states"]?.jsonObject ?: buildJsonObject {}
                _events.tryEmit(AgentStreamEvent.McpOAuthStateChanged(states))
            }
            "mcp_servers_status" -> {
                val servers = obj["servers"]?.jsonArray ?: JsonArray(emptyList())
                _events.tryEmit(AgentStreamEvent.McpServersStatus(servers))
            }
            "extension_error", "aircode_error" -> {
                val err = obj["error"]?.jsonPrimitive?.contentOrNull ?: "Air Code runtime error"
                _events.tryEmit(AgentStreamEvent.RuntimeError(taskId, err, obj))
            }
        }
    }

    private fun extractTextContent(element: JsonElement?): String {
        if (element == null) return ""
        if (element is JsonPrimitive) return element.contentOrNull ?: ""
        if (element is JsonArray) {
            return element.mapNotNull { item ->
                val obj = item as? JsonObject ?: return@mapNotNull null
                if (obj["type"]?.jsonPrimitive?.contentOrNull == "text") {
                    obj["text"]?.jsonPrimitive?.contentOrNull
                } else null
            }.joinToString("\n")
        }
        return ""
    }

    private fun summarizeToolArgs(toolName: String, args: JsonElement?): String {
        val obj = args as? JsonObject ?: return ""
        return when (toolName) {
            "bash" -> obj["command"]?.jsonPrimitive?.contentOrNull ?: ""
            "read", "write", "edit" -> obj["path"]?.jsonPrimitive?.contentOrNull ?: ""
            "find" -> obj["pattern"]?.jsonPrimitive?.contentOrNull ?: ""
            "grep" -> obj["pattern"]?.jsonPrimitive?.contentOrNull ?: ""
            else -> obj.entries.joinToString(", ") { "${it.key}=${it.value.toString().take(48)}" }
        }
    }

    companion object {
        private const val DEFAULT_COMMAND_TIMEOUT_MS = 30_000L
        private const val DEFAULT_LONG_COMMAND_TIMEOUT_MS = 120_000L
        private const val DEFAULT_BATCH_WINDOW_MS = 16L
        private val LONG_COMMANDS = setOf(
            "compact",
            "export_session",
            "import_session",
            "navigate_tree",
            "fork_session",
            "open_session",
            "reload_resources",
            "set_extension_enabled",
            "mcp_discover_server",
            "mcp_reconnect_server",
            "mcp_oauth_preflight",
            "mcp_oauth_start",
            "mcp_oauth_complete",
            "mcp_oauth_logout",
            "sync_mcp_oauth_states"
        )
        private const val MAX_IMAGE_BYTES = 10 * 1024 * 1024
        private const val MAX_TOTAL_IMAGE_BYTES = 20 * 1024 * 1024
        private const val TAG = "EmbeddedAgentRuntime"
    }
}
