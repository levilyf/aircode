package com.example.domain

import com.example.data.security.ApprovalPolicy
import com.example.data.security.ProviderCredential
import com.example.pi.PiApprovalRequest
import com.example.pi.PiModelInfo
import com.example.pi.PiRuntimeStatus
import com.example.pi.PiStreamEvent
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Air Code-owned boundary for agent execution.
 *
 * Implementations may adapt embedded engines, but app/domain code depends only
 * on this contract rather than a concrete runtime implementation.
 */
interface AgentRuntime {
    val status: StateFlow<PiRuntimeStatus>
    val statusMessage: StateFlow<String>
    val nodeVersion: StateFlow<String?>
    val availableModels: StateFlow<List<PiModelInfo>>
    val events: SharedFlow<PiStreamEvent>
    val pendingApproval: StateFlow<PiApprovalRequest?>

    suspend fun ensureStarted(): Result<Unit>
    suspend fun syncCredentials(credentials: Map<String, ProviderCredential>)
    suspend fun syncSingleCredential(credential: ProviderCredential)
    suspend fun setApprovalPolicy(policy: ApprovalPolicy)
    suspend fun refreshModels()
    suspend fun openSession(
        taskId: String,
        cwd: String,
        sessionFile: String?,
        newSession: Boolean,
        provider: String?,
        modelId: String?
    ): Result<Pair<String?, String?>>
    suspend fun sendPrompt(taskId: String, message: String, streamingBehavior: String? = null): Result<Unit>
    suspend fun setModel(provider: String, modelId: String): Result<Unit>
    suspend fun abortRun(): Result<Unit>
    suspend fun respondToApproval(requestId: String, approved: Boolean)
}
