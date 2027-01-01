package com.example.domain

import android.content.Context
import com.example.data.local.AgentTaskDao
import com.example.data.local.AgentTaskEntity
import com.example.data.local.ChatTimelineDao
import com.example.data.local.ChatTimelineEntity
import com.example.data.local.ProjectDao
import com.example.data.local.ProjectEntity
import com.example.data.local.TaskStatus
import com.example.data.local.TimelineRole
import com.example.data.security.KeystoreVault
import com.example.data.security.ApprovalPolicy
import com.example.data.security.ComposerMode
import com.example.data.security.SettingsRepository
import com.example.domain.AgentRuntime
import com.example.runtime.AgentStreamEvent
import com.example.service.AgentForegroundService
import com.example.service.AgentNotificationHelper
import com.example.workspace.GitDiffEngine
import com.example.workspace.WorkspaceDiffReport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

/**
 * Coordinates Air Code runtime events with Room persistence, Git diff inspection,
 * ForegroundService lifecycle, and approval notifications.
 */
class AgentCoordinator(
    private val context: Context,
    private val projectDao: ProjectDao,
    private val taskDao: AgentTaskDao,
    private val timelineDao: ChatTimelineDao,
    private val settingsRepository: SettingsRepository,
    private val keystoreVault: KeystoreVault,
    val agentRuntime: AgentRuntime,
    private val diffEngine: GitDiffEngine,
    private val mcpSecretsProvider: () -> Map<String, com.example.runtime.McpServerSecrets> = { emptyMap() }
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val eventMutex = Mutex()
    private val runtimeLaunchMutex = Mutex()
    @Volatile
    private var activeRuntimeTaskId: String? = null

    private var activeAssistantEntryId: String? = null
    private val activeAssistantText = StringBuilder()
    private val activeThinkingText = StringBuilder()
    private var lastAssistantPersistAtMs = 0L

    private companion object {
        const val ASSISTANT_STREAM_PERSIST_INTERVAL_MS = 100L
    }

    private val _workspaceDiffs = MutableStateFlow<Map<String, WorkspaceDiffReport>>(emptyMap())
    val workspaceDiffs: StateFlow<Map<String, WorkspaceDiffReport>> = _workspaceDiffs.asStateFlow()

    init {
        reconcileInterruptedTasksOnBoot()
        observeAgentEvents()
    }

    private fun reconcileInterruptedTasksOnBoot() {
        scope.launch {
            val stale = taskDao.getActiveTasksOnce()
            stale.forEach { task ->
                taskDao.updateStatus(
                    taskId = task.id,
                    status = TaskStatus.STOPPED,
                    summary = "Stopped when Android terminated the previous session",
                    unread = true
                )
            }
        }
    }

    private fun observeAgentEvents() {
        scope.launch {
            agentRuntime.events.collect { event ->
                eventMutex.withLock {
                    handleEventLocked(event)
                }
            }
        }
    }

    private suspend fun handleEventLocked(event: AgentStreamEvent) {
        val eventTaskId = when (event) {
            is AgentStreamEvent.PiEvent -> event.taskId
            is AgentStreamEvent.SessionOpened -> event.taskId
            is AgentStreamEvent.AgentStart -> event.taskId
            is AgentStreamEvent.AgentEnd -> event.taskId
            is AgentStreamEvent.TurnStart -> event.taskId
            is AgentStreamEvent.TurnEnd -> event.taskId
            is AgentStreamEvent.TextDelta -> event.taskId
            is AgentStreamEvent.ThinkingDelta -> event.taskId
            is AgentStreamEvent.MessageEnd -> event.taskId
            is AgentStreamEvent.ToolExecutionStart -> event.taskId
            is AgentStreamEvent.ToolExecutionUpdate -> event.taskId
            is AgentStreamEvent.ToolExecutionEnd -> event.taskId
            is AgentStreamEvent.ApprovalNeeded -> event.request.taskId
            is AgentStreamEvent.RuntimeError -> event.taskId
            is AgentStreamEvent.ExtensionNotify -> null
            is AgentStreamEvent.ExtensionUiRequest -> event.taskId
        }
        if (eventTaskId != null) {
            if (eventTaskId.isBlank()) {
                if (event !is AgentStreamEvent.RuntimeError) return
            } else if (eventTaskId != activeRuntimeTaskId) {
                return
            }
        }

        when (event) {
            is AgentStreamEvent.SessionOpened -> {
                if (event.taskId.isNotBlank()) {
                    taskDao.updateAgentSession(event.taskId, event.sessionId, event.sessionFile)
                }
            }
            is AgentStreamEvent.AgentStart -> {
                activeAssistantEntryId = null
                activeAssistantText.clear()
                activeThinkingText.clear()
                lastAssistantPersistAtMs = 0L
                val task = taskDao.getById(event.taskId)
                taskDao.updateStatus(event.taskId, TaskStatus.RUNNING, "Agent thinking...", unread = false)
                AgentForegroundService.updateRunning(
                    context = context,
                    taskId = event.taskId,
                    title = task?.title ?: "Running agent task",
                    subtitle = "Analyzing workspace..."
                )
            }
            is AgentStreamEvent.TextDelta -> {
                val entryId = ensureAssistantEntry(event.taskId)
                if (activeAssistantText.isEmpty() && event.delta.isNotEmpty()) {
                    taskDao.updateStatus(event.taskId, TaskStatus.RUNNING, "Writing response...", unread = false)
                }
                activeAssistantText.append(event.delta)
                persistAssistantEntryIfDue(event.taskId)
            }
            is AgentStreamEvent.ThinkingDelta -> {
                val entryId = ensureAssistantEntry(event.taskId)
                activeThinkingText.append(event.delta)
                val existing = timelineDao.getMaxSeq(event.taskId)
                timelineDao.upsert(
                    ChatTimelineEntity(
                        id = entryId,
                        taskId = event.taskId,
                        seq = existing,
                        role = TimelineRole.ASSISTANT,
                        content = activeAssistantText.toString(),
                        thinking = activeThinkingText.toString(),
                        isCompleted = false
                    )
                )
            }
            is AgentStreamEvent.MessageEnd -> {
                if (event.role == "assistant") {
                    val entryId = activeAssistantEntryId
                    val finalContent = event.fullText.ifBlank { activeAssistantText.toString() }
                    if (entryId != null && (finalContent.isNotBlank() || activeThinkingText.isNotBlank())) {
                        timelineDao.upsert(
                            ChatTimelineEntity(
                                id = entryId,
                                taskId = event.taskId,
                                seq = timelineDao.getMaxSeq(event.taskId),
                                role = TimelineRole.ASSISTANT,
                                content = finalContent,
                                thinking = activeThinkingText.toString(),
                                isCompleted = true
                            )
                        )
                    }
                    // Keep the actual failure as its own visible, retryable timeline item.
                    event.errorMessage?.let { message ->
                        appendEntry(
                            taskId = event.taskId,
                            role = TimelineRole.ERROR,
                            content = message,
                            isError = true
                        )
                        taskDao.updateStatus(event.taskId, TaskStatus.FAILED, message.take(80), unread = true)
                    }
                    activeAssistantEntryId = null
                    activeAssistantText.clear()
                    activeThinkingText.clear()
                    lastAssistantPersistAtMs = 0L
                }
            }
            is AgentStreamEvent.ToolExecutionStart -> {
                persistAssistantEntryIfDue(event.taskId, force = true)
                activeAssistantEntryId = null
                activeAssistantText.clear()
                activeThinkingText.clear()
                lastAssistantPersistAtMs = 0L
                val nextSeq = timelineDao.getMaxSeq(event.taskId) + 1
                timelineDao.upsert(
                    ChatTimelineEntity(
                        id = "tool_${event.taskId}_${event.toolCallId}",
                        taskId = event.taskId,
                        seq = nextSeq,
                        role = TimelineRole.TOOL,
                        toolCallId = event.toolCallId,
                        toolName = event.toolName,
                        toolArgsJson = event.argsSummary,
                        isCompleted = false
                    )
                )
                taskDao.updateStatus(
                    event.taskId,
                    TaskStatus.RUNNING,
                    "Running ${event.toolName}: ${event.argsSummary.take(48)}",
                    unread = false
                )
            }
            is AgentStreamEvent.ToolExecutionUpdate -> {
                val existing = timelineDao.findByToolCallId(event.taskId, event.toolCallId)
                if (existing != null) {
                    timelineDao.upsert(existing.copy(toolOutput = event.partialOutput))
                }
            }
            is AgentStreamEvent.ToolExecutionEnd -> {
                val existing = timelineDao.findByToolCallId(event.taskId, event.toolCallId)
                if (existing != null) {
                    timelineDao.upsert(
                        existing.copy(
                            toolOutput = event.output,
                            isError = event.isError,
                            isCompleted = true
                        )
                    )
                }
                taskDao.getById(event.taskId)?.let { task ->
                    projectDao.getById(task.projectId)?.let { project ->
                        refreshProjectDiffs(project)
                    }
                }
            }
            is AgentStreamEvent.ApprovalNeeded -> {
                val settings = settingsRepository.settingsFlow.first()
                if (settings.composerMode == ComposerMode.PLAN) {
                    // Plan mode uses ASK_ALL at the runtime boundary. Reject every
                    // gated write/edit/bash request so the engine can only inspect
                    // the workspace and produce a plan.
                    agentRuntime.respondToApproval(event.request.id, approved = false)
                    appendEntry(
                        event.request.taskId,
                        TimelineRole.SYSTEM,
                        "Plan mode blocked a tool requiring permission: ${event.request.title}"
                    )
                    taskDao.updateStatus(
                        event.request.taskId,
                        TaskStatus.RUNNING,
                        "Plan mode: blocked a change or command",
                        unread = false
                    )
                } else {
                    val task = taskDao.getById(event.request.taskId)
                    taskDao.updateStatus(
                        event.request.taskId,
                        TaskStatus.WAITING_APPROVAL,
                        "Waiting approval: ${event.request.title}",
                        unread = true
                    )
                    if (settings.notificationsEnabled) {
                        AgentNotificationHelper.postTaskAlert(
                            context = context,
                            title = "Approval required",
                            body = "${task?.title ?: "Agent"}: ${event.request.message.take(80)}",
                            taskId = event.request.taskId
                        )
                    }
                }
            }
            is AgentStreamEvent.AgentEnd -> {
                val task = taskDao.getById(event.taskId)
                if (task != null && task.status != TaskStatus.STOPPED && task.status != TaskStatus.FAILED) {
                    taskDao.updateStatus(event.taskId, TaskStatus.COMPLETED, "Completed", unread = true)
                    val settings = settingsRepository.settingsFlow.first()
                    if (settings.notificationsEnabled) {
                        AgentNotificationHelper.postTaskAlert(
                            context = context,
                            title = "Task finished",
                            body = task.title,
                            taskId = event.taskId
                        )
                    }
                    projectDao.getById(task.projectId)?.let { refreshProjectDiffs(it) }
                }
                AgentForegroundService.stop(context)
                if (activeRuntimeTaskId == event.taskId) activeRuntimeTaskId = null
            }
            is AgentStreamEvent.RuntimeError -> {
                val tid = event.taskId?.takeIf { it.isNotBlank() } ?: activeRuntimeTaskId
                if (!tid.isNullOrBlank()) {
                    appendEntry(tid, TimelineRole.ERROR, event.error, isError = true)
                    taskDao.updateStatus(tid, TaskStatus.FAILED, event.error.take(80), unread = true)
                }
                AgentForegroundService.stop(context)
                if (activeRuntimeTaskId == tid) activeRuntimeTaskId = null
            }
            is AgentStreamEvent.TurnStart,
            is AgentStreamEvent.TurnEnd,
            is AgentStreamEvent.ExtensionNotify,
            is AgentStreamEvent.PiEvent -> Unit
            is AgentStreamEvent.ExtensionUiRequest -> Unit
        }
    }

    /**
     * Bound Room writes while streaming. Each delta still updates the in-memory
     * buffer, but the full accumulated message is persisted at most 10 times/sec.
     */
    private suspend fun persistAssistantEntryIfDue(taskId: String, force: Boolean = false) {
        val entryId = activeAssistantEntryId ?: return
        val now = System.currentTimeMillis()
        if (!force && now - lastAssistantPersistAtMs < ASSISTANT_STREAM_PERSIST_INTERVAL_MS) return

        timelineDao.upsert(
            ChatTimelineEntity(
                id = entryId,
                taskId = taskId,
                seq = timelineDao.getMaxSeq(taskId),
                role = TimelineRole.ASSISTANT,
                content = activeAssistantText.toString(),
                thinking = activeThinkingText.toString(),
                isCompleted = false
            )
        )
        lastAssistantPersistAtMs = now
    }

    private suspend fun ensureAssistantEntry(taskId: String): String {
        val current = activeAssistantEntryId
        if (current != null) return current
        val newId = "msg_${UUID.randomUUID()}"
        val nextSeq = timelineDao.getMaxSeq(taskId) + 1
        timelineDao.upsert(
            ChatTimelineEntity(
                id = newId,
                taskId = taskId,
                seq = nextSeq,
                role = TimelineRole.ASSISTANT,
                content = "",
                isCompleted = false
            )
        )
        activeAssistantEntryId = newId
        return newId
    }

    private suspend fun appendEntry(
        taskId: String,
        role: TimelineRole,
        content: String,
        isError: Boolean = false
    ) {
        val nextSeq = timelineDao.getMaxSeq(taskId) + 1
        timelineDao.upsert(
            ChatTimelineEntity(
                id = "entry_${UUID.randomUUID()}",
                taskId = taskId,
                seq = nextSeq,
                role = role,
                content = content,
                isError = isError,
                isCompleted = true
            )
        )
    }

    suspend fun startNewTask(
        project: ProjectEntity,
        promptText: String,
        providerId: String,
        modelId: String
    ): Result<String> {
        val trimmed = promptText.trim()
        require(trimmed.isNotEmpty()) { "Prompt cannot be empty" }

        return runtimeLaunchMutex.withLock {
            if (activeRuntimeTaskId != null || taskDao.getActiveTasksOnce().isNotEmpty()) {
                return@withLock Result.failure(
                    IllegalStateException("Another agent task is already active. Stop it before starting a new one.")
                )
            }

            val taskId = UUID.randomUUID().toString()
            val title = trimmed.lineSequence().firstOrNull()?.take(56) ?: "Agent task"
            val task = AgentTaskEntity(
                id = taskId,
                projectId = project.id,
                title = title,
                status = TaskStatus.RUNNING,
                hasUnreadUpdates = false,
                providerId = providerId,
                modelId = modelId,
                currentActivitySummary = "Starting Air Code runtime..."
            )
            taskDao.upsert(task)
            activeRuntimeTaskId = taskId
            projectDao.updateLastOpened(project.id)
            appendEntry(taskId, TimelineRole.USER, trimmed)

            scope.launch {
                val bootResult = prepareRuntimeAndSession(task, project, newSession = true)
                if (bootResult.isFailure) {
                    val msg = bootResult.exceptionOrNull()?.message ?: "Failed to start Air Code runtime"
                    appendEntry(taskId, TimelineRole.ERROR, msg, isError = true)
                    taskDao.updateStatus(taskId, TaskStatus.FAILED, msg.take(80), unread = true)
                    eventMutex.withLock {
                        if (activeRuntimeTaskId == taskId) activeRuntimeTaskId = null
                    }
                    return@launch
                }
                val sendResult = agentRuntime.sendPrompt(taskId, trimmed)
                if (sendResult.isFailure) {
                    val msg = sendResult.exceptionOrNull()?.message ?: "Failed to send prompt"
                    appendEntry(taskId, TimelineRole.ERROR, msg, isError = true)
                    taskDao.updateStatus(taskId, TaskStatus.FAILED, msg.take(80), unread = true)
                    eventMutex.withLock {
                        if (activeRuntimeTaskId == taskId) activeRuntimeTaskId = null
                    }
                }
            }

            Result.success(taskId)
        }
    }

    suspend fun sendMessageInTask(taskId: String, message: String): Result<Unit> {
        val trimmed = message.trim()
        if (trimmed.isEmpty()) return Result.success(Unit)

        return runtimeLaunchMutex.withLock {
            eventMutex.withLock eventLock@ {
                val task = taskDao.getById(taskId)
                    ?: return@eventLock Result.failure(IllegalStateException("Conversation no longer exists"))
                val activeOtherTask = taskDao.getActiveTasksOnce().firstOrNull { it.id != taskId }
                if ((activeRuntimeTaskId != null && activeRuntimeTaskId != taskId) || activeOtherTask != null) {
                    return@eventLock Result.failure(
                        IllegalStateException("Another agent task is already active. Stop it before resuming this conversation.")
                    )
                }
                val project = projectDao.getById(task.projectId)
                    ?: return@eventLock Result.failure(IllegalStateException("Workspace no longer exists"))

                appendEntry(taskId, TimelineRole.USER, trimmed)
                val wasRunning =
                    (task.status == TaskStatus.RUNNING || task.status == TaskStatus.WAITING_APPROVAL) &&
                        activeRuntimeTaskId == taskId
                activeRuntimeTaskId = taskId
                if (!wasRunning) {
                    taskDao.updateStatus(taskId, TaskStatus.RUNNING, "Resuming agent session...", unread = false)
                }

                scope.launch {
                    if (!wasRunning) {
                        val boot = prepareRuntimeAndSession(task, project, newSession = task.agentSessionFilePath == null)
                        if (boot.isFailure) {
                            val msg = boot.exceptionOrNull()?.message ?: "Failed to resume agent session"
                            appendEntry(taskId, TimelineRole.ERROR, msg, isError = true)
                            taskDao.updateStatus(taskId, TaskStatus.FAILED, msg.take(80), unread = true)
                            eventMutex.withLock {
                                if (activeRuntimeTaskId == taskId) activeRuntimeTaskId = null
                            }
                            return@launch
                        }
                    }
                    val result = if (wasRunning) {
                        agentRuntime.steer(taskId = taskId, message = trimmed)
                    } else {
                        agentRuntime.sendPrompt(taskId = taskId, message = trimmed)
                    }
                    if (result.isFailure) {
                        val msg = result.exceptionOrNull()?.message ?: "Failed to send message"
                        appendEntry(taskId, TimelineRole.ERROR, msg, isError = true)
                        taskDao.updateStatus(taskId, TaskStatus.FAILED, msg.take(80), unread = true)
                        eventMutex.withLock {
                            if (activeRuntimeTaskId == taskId) activeRuntimeTaskId = null
                        }
                    }
                }
                Result.success(Unit)
            }
        }
    }

    /**
     * Queue a message after the active Pi turn, without interrupting its current
     * tool work. This is deliberately separate from sendMessageInTask(), which
     * steers the current turn.
     */
    suspend fun queueFollowUpInTask(taskId: String, message: String): Result<Unit> {
        val trimmed = message.trim()
        if (trimmed.isEmpty()) return Result.success(Unit)

        return runtimeLaunchMutex.withLock {
            var originalStatus = TaskStatus.RUNNING
            val preflight = eventMutex.withLock {
                val task = taskDao.getById(taskId)
                    ?: return@withLock Result.failure(
                        IllegalStateException("Conversation no longer exists")
                    )
                if (activeRuntimeTaskId != taskId ||
                    (task.status != TaskStatus.RUNNING && task.status != TaskStatus.WAITING_APPROVAL)
                ) {
                    return@withLock Result.failure(
                        IllegalStateException("A follow-up can only be queued while this conversation is running")
                    )
                }
                originalStatus = task.status
                appendEntry(taskId, TimelineRole.USER, trimmed)
                Result.success(Unit)
            }
            if (preflight.isFailure) {
                return@withLock Result.failure(preflight.exceptionOrNull()!!)
            }

            val result = agentRuntime.followUp(taskId = taskId, message = trimmed)
            if (result.isFailure) {
                val error = result.exceptionOrNull()?.message ?: "Failed to queue follow-up"
                eventMutex.withLock {
                    appendEntry(taskId, TimelineRole.ERROR, error, isError = true)
                    taskDao.updateStatus(taskId, originalStatus, error.take(80), unread = false)
                }
            }
            result
        }
    }

    suspend fun stopTask(taskId: String): Result<Unit> = runtimeLaunchMutex.withLock {
        stopTaskLocked(taskId)
    }

    private suspend fun stopTaskLocked(taskId: String): Result<Unit> {
        val task = taskDao.getById(taskId) ?: return Result.success(Unit)
        if (task.status != TaskStatus.RUNNING && task.status != TaskStatus.WAITING_APPROVAL) {
            return Result.success(Unit)
        }
        if (activeRuntimeTaskId != null && activeRuntimeTaskId != taskId) {
            return Result.failure(IllegalStateException("A different agent task is currently active"))
        }

        val abortResult = if (activeRuntimeTaskId == taskId) agentRuntime.abortRun() else Result.success(Unit)
        if (abortResult.isFailure) {
            val message = abortResult.exceptionOrNull()?.message ?: "Could not confirm that the agent stopped"
            taskDao.updateStatus(taskId, task.status, "Stop failed: ${message.take(60)}", unread = true)
            return Result.failure(abortResult.exceptionOrNull() ?: IllegalStateException(message))
        }

        eventMutex.withLock {
            if (activeRuntimeTaskId == taskId) activeRuntimeTaskId = null
            val partialEntryId = activeAssistantEntryId
            if (partialEntryId != null) {
                timelineDao.upsert(
                    ChatTimelineEntity(
                        id = partialEntryId,
                        taskId = taskId,
                        seq = timelineDao.getMaxSeq(taskId),
                        role = TimelineRole.ASSISTANT,
                        content = activeAssistantText.toString(),
                        thinking = activeThinkingText.toString(),
                        isCompleted = true
                    )
                )
            }
            activeAssistantEntryId = null
            activeAssistantText.clear()
            activeThinkingText.clear()
            lastAssistantPersistAtMs = 0L
            appendEntry(taskId, TimelineRole.SYSTEM, "Stopped")
            taskDao.updateStatus(taskId, TaskStatus.STOPPED, "Stopped by user", unread = false)
        }
        AgentForegroundService.stop(context)
        return Result.success(Unit)
    }

    suspend fun deleteTask(taskId: String): Result<Unit> = runtimeLaunchMutex.withLock {
        val stopResult = stopTaskLocked(taskId)
        if (stopResult.isFailure) return@withLock stopResult

        eventMutex.withLock {
            if (activeRuntimeTaskId == taskId) activeRuntimeTaskId = null
            taskDao.deleteById(taskId)
        }
        Result.success(Unit)
    }

    suspend fun approveRequest(requestId: String, approved: Boolean) {
        val req = agentRuntime.pendingApproval.value
        if (req == null || req.id != requestId || req.taskId != activeRuntimeTaskId) return
        agentRuntime.respondToApproval(requestId, approved)
        appendEntry(
            taskId = req.taskId,
            role = TimelineRole.SYSTEM,
            content = buildString {
                append(if (approved) "Permission allowed once: " else "Permission denied: ")
                append(req.title)
                if (req.message.isNotBlank()) {
                    append("\n")
                    append(req.message)
                }
            }
        )
        taskDao.updateStatus(
            req.taskId,
            TaskStatus.RUNNING,
            if (approved) "Approved — continuing execution" else "Denied by user",
            unread = false
        )
    }

    suspend fun refreshProjectDiffs(project: ProjectEntity): WorkspaceDiffReport {
        val report = diffEngine.inspectWorkspaceChanges(project.rootPath)
        _workspaceDiffs.value = _workspaceDiffs.value + (project.id to report)
        return report
    }

    private suspend fun prepareRuntimeAndSession(
        task: AgentTaskEntity,
        project: ProjectEntity,
        newSession: Boolean
    ): Result<Unit> {
        val start = agentRuntime.ensureStarted()
        if (start.isFailure) return start

        val creds = keystoreVault.getAllCredentials()
        agentRuntime.syncCredentials(creds)
        agentRuntime.syncMcpSecrets(mcpSecretsProvider())
        val settings = settingsRepository.settingsFlow.first()
        val effectivePolicy = when (settings.composerMode) {
            ComposerMode.ASK, ComposerMode.PLAN -> ApprovalPolicy.ASK_ALL
            ComposerMode.AUTO_EDIT -> ApprovalPolicy.ASK_BASH
            ComposerMode.AUTO -> ApprovalPolicy.AUTO_ALL
        }
        if (settings.composerMode == ComposerMode.PLAN) {
            agentRuntime.setPlanMode(true)
        } else {
            agentRuntime.setApprovalPolicy(effectivePolicy)
        }

        val cred = creds[task.providerId]
        if (cred == null || (cred.apiKey.isBlank() && task.providerId != "openai-compatible")) {
            return Result.failure(
                IllegalStateException("Missing API key for ${task.providerId}. Configure credentials in Settings -> AI.")
            )
        }

        val sessionModelId = if (task.providerId == "openai-compatible" && cred.customModelId.isNotBlank()) {
            cred.customModelId
        } else {
            task.modelId
        }

        return agentRuntime.openSession(
            taskId = task.id,
            cwd = project.rootPath,
            sessionFile = task.agentSessionFilePath,
            newSession = newSession,
            provider = task.providerId,
            modelId = sessionModelId
        ).map { }
    }
}
