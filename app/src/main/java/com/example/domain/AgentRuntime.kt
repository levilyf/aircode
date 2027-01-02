package com.example.domain

import com.example.data.security.ApprovalPolicy
import com.example.data.security.ProviderCredential
import com.example.runtime.AgentApprovalRequest
import com.example.runtime.AgentModelInfo
import com.example.runtime.AgentRuntimeStatus
import com.example.runtime.AgentStreamEvent
import com.example.runtime.AgentImageInput
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import com.example.runtime.McpServerSecrets
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Air Code-owned boundary for agent execution.
 *
 * Implementations may adapt embedded engines, but app/domain code depends only
 * on this contract rather than a concrete runtime implementation.
 */
interface AgentRuntime {
    val status: StateFlow<AgentRuntimeStatus>
    val statusMessage: StateFlow<String>
    val nodeVersion: StateFlow<String?>
    val availableModels: StateFlow<List<AgentModelInfo>>
    val events: SharedFlow<AgentStreamEvent>
    val pendingApproval: StateFlow<AgentApprovalRequest?>

    suspend fun ensureStarted(): Result<Unit>
    suspend fun syncCredentials(credentials: Map<String, ProviderCredential>)
    suspend fun syncSingleCredential(credential: ProviderCredential)
    suspend fun syncMcpSecrets(secretsByServerId: Map<String, McpServerSecrets>) {}
    suspend fun syncMcpOAuthStates(states: JsonObject): Result<JsonObject> =
        Result.failure(UnsupportedOperationException("MCP OAuth state sync is not supported by this runtime"))
    suspend fun getMcpStatus(): Result<JsonObject> =
        Result.failure(UnsupportedOperationException("MCP status is not supported by this runtime"))
    suspend fun mcpDiscoverServer(server: JsonObject, secrets: JsonObject? = null): Result<JsonObject> =
        Result.failure(UnsupportedOperationException("MCP discovery is not supported by this runtime"))
    suspend fun mcpReconnectServer(
        serverId: String? = null,
        server: JsonObject? = null,
        secrets: JsonObject? = null
    ): Result<JsonObject> =
        Result.failure(UnsupportedOperationException("MCP reconnect is not supported by this runtime"))
    suspend fun mcpOAuthPreflight(
        serverId: String?,
        serverName: String?,
        serverUrl: String,
        clientId: String? = null,
        scope: String? = null,
        authServerMetadataUrl: String? = null,
        cimdBaseUrl: String? = null,
        tokenBrokerUrl: String? = null
    ): Result<JsonObject> =
        Result.failure(UnsupportedOperationException("MCP OAuth preflight is not supported by this runtime"))
    suspend fun mcpOAuthStart(
        serverId: String?,
        serverName: String?,
        serverUrl: String,
        clientId: String? = null,
        clientSecret: String? = null,
        scope: String? = null,
        authServerMetadataUrl: String? = null,
        clientRegistration: String? = null,
        cimdBaseUrl: String? = null,
        tokenBrokerUrl: String? = null
    ): Result<JsonObject> =
        Result.failure(UnsupportedOperationException("MCP OAuth sign-in is not supported by this runtime"))
    suspend fun mcpOAuthComplete(payload: JsonObject): Result<JsonObject> =
        Result.failure(UnsupportedOperationException("MCP OAuth completion is not supported by this runtime"))
    suspend fun mcpOAuthLogout(
        serverId: String?,
        serverName: String?,
        serverUrl: String?,
        clientId: String? = null,
        clientSecret: String? = null
    ): Result<JsonObject> =
        Result.failure(UnsupportedOperationException("MCP OAuth logout is not supported by this runtime"))
    suspend fun reloadAgentResources(): Result<Unit> = Result.success(Unit)
    suspend fun setApprovalPolicy(policy: ApprovalPolicy)
    suspend fun setPlanMode(enabled: Boolean)
    suspend fun refreshModels()
    suspend fun openSession(
        taskId: String,
        cwd: String,
        sessionFile: String?,
        newSession: Boolean,
        provider: String?,
        modelId: String?
    ): Result<Pair<String?, String?>>
    suspend fun sendPrompt(
        taskId: String,
        message: String,
        streamingBehavior: String? = null,
        images: List<AgentImageInput> = emptyList()
    ): Result<Unit>
    suspend fun steer(
        taskId: String,
        message: String,
        images: List<AgentImageInput> = emptyList()
    ): Result<Unit> = Result.failure(UnsupportedOperationException("Steering is not supported by this runtime"))
    suspend fun followUp(
        taskId: String,
        message: String,
        images: List<AgentImageInput> = emptyList()
    ): Result<Unit> = Result.failure(UnsupportedOperationException("Follow-up queue is not supported by this runtime"))
    suspend fun compact(customInstructions: String? = null): Result<JsonObject> =
        Result.failure(UnsupportedOperationException("Manual compaction is not supported by this runtime"))
    suspend fun getSessionState(): Result<JsonObject> =
        Result.failure(UnsupportedOperationException("Session state is not available from this runtime"))
    suspend fun clearQueuedMessages(): Result<JsonObject> =
        Result.failure(UnsupportedOperationException("Queue clearing is not supported by this runtime"))
    suspend fun setSessionName(name: String): Result<Unit> =
        Result.failure(UnsupportedOperationException("Session naming is not supported by this runtime"))
    suspend fun setAutoCompactionEnabled(enabled: Boolean): Result<Unit> =
        Result.failure(UnsupportedOperationException("Automatic compaction settings are not supported by this runtime"))
    suspend fun setQueueModes(steeringMode: String, followUpMode: String): Result<JsonObject> =
        Result.failure(UnsupportedOperationException("Pi queue modes are not supported by this runtime"))
    suspend fun setAutoRetryEnabled(enabled: Boolean): Result<Unit> =
        Result.failure(UnsupportedOperationException("Automatic retry settings are not supported by this runtime"))
    suspend fun abortCompaction(): Result<Unit> =
        Result.failure(UnsupportedOperationException("Compaction cancellation is not supported by this runtime"))
    suspend fun abortBranchSummary(): Result<Unit> =
        Result.failure(UnsupportedOperationException("Branch-summary cancellation is not supported by this runtime"))
    suspend fun getSessionTools(): Result<JsonObject> =
        Result.failure(UnsupportedOperationException("Session tool information is not available from this runtime"))
    suspend fun setActiveTools(toolNames: List<String>): Result<JsonArray> =
        Result.failure(UnsupportedOperationException("Active tool selection is not supported by this runtime"))
    suspend fun getExtensionCommands(): Result<JsonObject> =
        Result.failure(UnsupportedOperationException("Extension command discovery is not supported by this runtime"))
    suspend fun getSessionMessages(): Result<JsonArray> =
        Result.failure(UnsupportedOperationException("Session messages are not available from this runtime"))
    suspend fun getSessionTree(): Result<JsonObject> =
        Result.failure(UnsupportedOperationException("Session tree is not available from this runtime"))
    suspend fun navigateSessionTree(
        targetId: String,
        summarize: Boolean = false,
        customInstructions: String? = null,
        replaceInstructions: Boolean = false,
        label: String? = null
    ): Result<JsonObject> =
        Result.failure(UnsupportedOperationException("Session tree navigation is not supported by this runtime"))
    suspend fun forkSession(taskId: String, leafId: String): Result<Pair<String?, String?>> =
        Result.failure(UnsupportedOperationException("Session forking is not supported by this runtime"))
    suspend fun exportSession(): Result<String> =
        Result.failure(UnsupportedOperationException("Session export is not supported by this runtime"))
    suspend fun importSession(taskId: String, content: String): Result<Pair<String?, String?>> =
        Result.failure(UnsupportedOperationException("Session import is not supported by this runtime"))
    suspend fun setModel(provider: String, modelId: String): Result<Unit>
    suspend fun cycleModel(direction: String = "forward"): Result<JsonObject> =
        Result.failure(UnsupportedOperationException("Model cycling is not supported by this runtime"))
    suspend fun setThinkingLevel(level: String): Result<JsonObject> =
        Result.failure(UnsupportedOperationException("Thinking-level control is not supported by this runtime"))
    suspend fun cycleThinkingLevel(): Result<JsonObject> =
        Result.failure(UnsupportedOperationException("Thinking-level cycling is not supported by this runtime"))
    suspend fun getThinkingLevels(): Result<JsonObject> =
        Result.failure(UnsupportedOperationException("Thinking-level information is not available from this runtime"))
    suspend fun abortRun(): Result<Unit>
    suspend fun stopRuntime(): Result<Unit> = Result.success(Unit)
    suspend fun getDiagnostics(): Result<JsonObject> =
        Result.failure(UnsupportedOperationException("Diagnostics are not available from this runtime"))
    suspend fun getPiSettings(): Result<JsonObject> =
        Result.failure(UnsupportedOperationException("Pi settings are not available from this runtime"))
    suspend fun updatePiSettings(patch: JsonObject): Result<JsonObject> =
        Result.failure(UnsupportedOperationException("Pi settings updates are not supported by this runtime"))
    suspend fun setExtensionEnabled(path: String, enabled: Boolean): Result<JsonObject> =
        Result.failure(UnsupportedOperationException("Extension toggling is not supported by this runtime"))
    suspend fun syncEditorState(text: String, selectionStart: Int, selectionEnd: Int): Result<Unit> =
        Result.success(Unit)
    suspend fun triggerShortcut(key: String): Result<JsonObject> =
        Result.failure(UnsupportedOperationException("Extension shortcuts are not supported by this runtime"))
    suspend fun respondToExtensionUi(requestId: String, response: JsonObject): Result<Unit> =
        Result.failure(UnsupportedOperationException("Extension UI responses are not supported by this runtime"))
    suspend fun respondToApproval(requestId: String, approved: Boolean)
}
