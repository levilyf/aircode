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
import com.example.data.security.ThemeMode
import com.example.domain.AgentRuntime
import com.example.runtime.AgentImageInput
import com.example.runtime.AgentMessageUsage
import com.example.runtime.AgentStreamEvent
import com.example.runtime.EditorBridgeUpdate
import com.example.runtime.ExtensionUiPrompt
import com.example.runtime.ExtensionWorkspaceUiState
import com.example.runtime.PiCompactionSettings
import com.example.runtime.PiExtensionShortcut
import com.example.runtime.PiLoadedExtensionInfo
import com.example.runtime.PiRuntimeDiagnostics
import com.example.runtime.PiSlashCommand
import com.example.runtime.SessionTreeNode
import com.example.runtime.ThinkingState
import com.example.service.AgentForegroundService
import com.example.service.AgentNotificationHelper
import com.example.workspace.GitDiffEngine
import com.example.workspace.WorkspaceDiffReport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.File
import java.util.UUID

/**
 * Coordinates Air Code runtime events with Room persistence, Git diff inspection,
 * ForegroundService lifecycle, Extension UI dialogs/widgets, and approval notifications.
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
    private val mcpSecretsProvider: suspend () -> Map<String, com.example.runtime.McpServerSecrets> = { emptyMap() },
    private val mcpOAuthStatesProvider: suspend () -> JsonObject = { buildJsonObject {} }
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val eventMutex = Mutex()
    private val runtimeLaunchMutex = Mutex()
    @Volatile
    private var activeRuntimeTaskId: String? = null
    @Volatile
    private var openedSessionTaskId: String? = null
    @Volatile
    private var suppressRuntimeErrorsForTaskId: String? = null

    private var activeAssistantEntryId: String? = null
    private val activeAssistantText = StringBuilder()
    private val activeThinkingText = StringBuilder()
    private var lastAssistantPersistAtMs = 0L

    private companion object {
        const val ASSISTANT_STREAM_PERSIST_INTERVAL_MS = 100L
    }

    private val _workspaceDiffs = MutableStateFlow<Map<String, WorkspaceDiffReport>>(emptyMap())
    val workspaceDiffs: StateFlow<Map<String, WorkspaceDiffReport>> = _workspaceDiffs.asStateFlow()

    private val _activeExtensionPrompt = MutableStateFlow<ExtensionUiPrompt?>(null)
    val activeExtensionPrompt: StateFlow<ExtensionUiPrompt?> = _activeExtensionPrompt.asStateFlow()

    private val _extensionUiState = MutableStateFlow(ExtensionWorkspaceUiState())
    val extensionUiState: StateFlow<ExtensionWorkspaceUiState> = _extensionUiState.asStateFlow()

    private val _extensionNotifications = MutableSharedFlow<String>(extraBufferCapacity = 32)
    val extensionNotifications: SharedFlow<String> = _extensionNotifications.asSharedFlow()

    private val _thinkingState = MutableStateFlow(ThinkingState())
    val thinkingState: StateFlow<ThinkingState> = _thinkingState.asStateFlow()

    private val _runtimeCommands = MutableStateFlow<List<PiSlashCommand>>(emptyList())
    val runtimeCommands: StateFlow<List<PiSlashCommand>> = _runtimeCommands.asStateFlow()

    private val _runtimeShortcuts = MutableStateFlow<List<PiExtensionShortcut>>(emptyList())
    val runtimeShortcuts: StateFlow<List<PiExtensionShortcut>> = _runtimeShortcuts.asStateFlow()

    private val _editorBridgeUpdates = MutableSharedFlow<EditorBridgeUpdate>(extraBufferCapacity = 32)
    val editorBridgeUpdates: SharedFlow<EditorBridgeUpdate> = _editorBridgeUpdates.asSharedFlow()

    private val _taskUsageTotals = MutableStateFlow<Map<String, AgentMessageUsage>>(emptyMap())
    val taskUsageTotals: StateFlow<Map<String, AgentMessageUsage>> = _taskUsageTotals.asStateFlow()

    private val _lastTurnUsage = MutableStateFlow<Map<String, AgentMessageUsage>>(emptyMap())
    val lastTurnUsage: StateFlow<Map<String, AgentMessageUsage>> = _lastTurnUsage.asStateFlow()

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
            is AgentStreamEvent.PromptCompleted -> event.taskId
            is AgentStreamEvent.TurnStart -> event.taskId
            is AgentStreamEvent.TurnEnd -> event.taskId
            is AgentStreamEvent.TextDelta -> event.taskId
            is AgentStreamEvent.ThinkingDelta -> event.taskId
            is AgentStreamEvent.MessageEnd -> event.taskId
            is AgentStreamEvent.ToolExecutionStart -> event.taskId
            is AgentStreamEvent.ToolExecutionUpdate -> event.taskId
            is AgentStreamEvent.ToolExecutionEnd -> event.taskId
            is AgentStreamEvent.ApprovalNeeded -> event.request.taskId
            is AgentStreamEvent.ExtensionError -> event.taskId
            is AgentStreamEvent.RuntimeError -> event.taskId
            is AgentStreamEvent.ExtensionNotify -> null
            is AgentStreamEvent.ExtensionUiRequest -> event.taskId
            is AgentStreamEvent.McpOAuthStateChanged,
            is AgentStreamEvent.McpServersStatus -> null
        }
        if (eventTaskId != null) {
            if (eventTaskId.isBlank()) {
                if (event !is AgentStreamEvent.RuntimeError && event !is AgentStreamEvent.ExtensionError) return
            } else {
                val matchesActive = eventTaskId == activeRuntimeTaskId
                val matchesOpenedIdle = activeRuntimeTaskId == null && eventTaskId == openedSessionTaskId
                if (!matchesActive && !matchesOpenedIdle) return
            }
        }

        when (event) {
            is AgentStreamEvent.SessionOpened -> {
                if (suppressRuntimeErrorsForTaskId == event.taskId) {
                    suppressRuntimeErrorsForTaskId = null
                }
                if (event.taskId.isNotBlank()) {
                    taskDao.updateAgentSession(event.taskId, event.sessionId, event.sessionFile)
                }
                _activeExtensionPrompt.value = null
                _extensionUiState.value = ExtensionWorkspaceUiState(taskId = event.taskId.takeIf { it.isNotBlank() })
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
                    event.usage?.let { turnUsage ->
                        _lastTurnUsage.update { it + (event.taskId to turnUsage) }
                        _taskUsageTotals.update { map ->
                            val prev = map[event.taskId]
                            map + (event.taskId to accumulateUsage(prev, turnUsage))
                        }
                    }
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
                if (activeRuntimeTaskId == event.taskId) activeRuntimeTaskId = null
                _activeExtensionPrompt.value = null
                _extensionUiState.update {
                    it.copy(workingMessage = null, workingVisible = true, workingIndicator = null)
                }
                AgentForegroundService.stop(context)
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
            }
            is AgentStreamEvent.PromptCompleted -> {
                if (!event.isStreaming && activeRuntimeTaskId == event.taskId) {
                    val task = taskDao.getById(event.taskId)
                    if (task != null && (task.status == TaskStatus.RUNNING || task.status == TaskStatus.WAITING_APPROVAL)) {
                        taskDao.updateStatus(event.taskId, TaskStatus.COMPLETED, "Completed", unread = false)
                    }
                    _activeExtensionPrompt.value = null
                    _extensionUiState.update {
                        it.copy(workingMessage = null, workingVisible = true, workingIndicator = null)
                    }
                    AgentForegroundService.stop(context)
                    activeRuntimeTaskId = null
                }
            }
            is AgentStreamEvent.ExtensionError -> {
                val sourceLabel = event.extensionPath
                    ?.substringAfterLast('/')
                    ?.takeIf { it.isNotBlank() }
                val warningMsg = buildString {
                    append("Warning: Extension error")
                    if (sourceLabel != null) append(" (").append(sourceLabel).append(')')
                    append(": ").append(event.error)
                }
                _extensionNotifications.tryEmit(warningMsg)
                val tid = event.taskId?.takeIf { it.isNotBlank() } ?: activeRuntimeTaskId
                if (!tid.isNullOrBlank()) {
                    appendEntry(tid, TimelineRole.SYSTEM, warningMsg, isError = false)
                }
            }
            is AgentStreamEvent.RuntimeError -> {
                val tid = event.taskId?.takeIf { it.isNotBlank() } ?: activeRuntimeTaskId
                if (!tid.isNullOrBlank() && suppressRuntimeErrorsForTaskId == tid) {
                    return
                }
                if (!tid.isNullOrBlank()) {
                    appendEntry(tid, TimelineRole.ERROR, event.error, isError = true)
                    taskDao.updateStatus(tid, TaskStatus.FAILED, event.error.take(80), unread = true)
                }
                _activeExtensionPrompt.value = null
                _extensionUiState.value = ExtensionWorkspaceUiState()
                AgentForegroundService.stop(context)
                if (activeRuntimeTaskId == tid) activeRuntimeTaskId = null
            }
            is AgentStreamEvent.ExtensionNotify -> {
                val prefix = when (event.notifyType?.lowercase()) {
                    "error" -> "Error: "
                    "warning" -> "Warning: "
                    else -> ""
                }
                _extensionNotifications.tryEmit(prefix + event.message)
            }
            is AgentStreamEvent.ExtensionUiRequest -> handleExtensionUiRequest(event)
            is AgentStreamEvent.PiEvent -> handlePiLifecycleEvent(event)
            is AgentStreamEvent.TurnStart,
            is AgentStreamEvent.TurnEnd,
            is AgentStreamEvent.McpOAuthStateChanged,
            is AgentStreamEvent.McpServersStatus -> Unit
        }
    }

    private suspend fun handlePiLifecycleEvent(event: AgentStreamEvent.PiEvent) {
        when (event.type) {
            "compaction_start" -> {
                if (event.taskId.isNotBlank()) {
                    taskDao.updateStatus(event.taskId, TaskStatus.RUNNING, "Compacting context...", unread = false)
                }
            }
            "compaction_end" -> {
                if (event.taskId.isNotBlank()) {
                    val errorMsg = event.rawEvent["errorMessage"]?.jsonPrimitive?.contentOrNull
                    if (!errorMsg.isNullOrBlank()) {
                        appendEntry(event.taskId, TimelineRole.ERROR, "Auto-compaction failed: $errorMsg", isError = true)
                    } else {
                        appendEntry(event.taskId, TimelineRole.SYSTEM, "Context automatically compacted")
                    }
                }
            }
            "auto_retry_start" -> {
                if (event.taskId.isNotBlank()) {
                    taskDao.updateStatus(event.taskId, TaskStatus.RUNNING, "Retrying model request...", unread = false)
                }
            }
            "thinking_level_changed", "model_select" -> {
                scope.launch { refreshSessionMetadata() }
            }
        }
    }

    private fun handleExtensionUiRequest(event: AgentStreamEvent.ExtensionUiRequest) {
        val payload = event.payload
        when (event.method) {
            "select" -> {
                val title = payload["title"]?.jsonPrimitive?.contentOrNull ?: "Select option"
                val options = payload["options"]?.jsonArray
                    ?.mapNotNull { it.jsonPrimitive.contentOrNull }
                    .orEmpty()
                _activeExtensionPrompt.value = ExtensionUiPrompt(
                    requestId = event.requestId,
                    taskId = event.taskId,
                    method = "select",
                    title = title,
                    options = options
                )
            }
            "input" -> {
                val title = payload["title"]?.jsonPrimitive?.contentOrNull ?: "Enter value"
                val placeholder = payload["placeholder"]?.jsonPrimitive?.contentOrNull ?: ""
                _activeExtensionPrompt.value = ExtensionUiPrompt(
                    requestId = event.requestId,
                    taskId = event.taskId,
                    method = "input",
                    title = title,
                    placeholder = placeholder
                )
            }
            "editor" -> {
                val title = payload["title"]?.jsonPrimitive?.contentOrNull ?: "Edit text"
                val prefill = payload["prefill"]?.jsonPrimitive?.contentOrNull ?: ""
                _activeExtensionPrompt.value = ExtensionUiPrompt(
                    requestId = event.requestId,
                    taskId = event.taskId,
                    method = "editor",
                    title = title,
                    prefill = prefill
                )
            }
            "setEditorText" -> {
                val text = payload["text"]?.jsonPrimitive?.contentOrNull ?: ""
                _editorBridgeUpdates.tryEmit(
                    EditorBridgeUpdate(
                        taskId = event.taskId,
                        method = "setEditorText",
                        text = text,
                        selectionStart = text.length,
                        selectionEnd = text.length
                    )
                )
            }
            "pasteToEditor" -> {
                val resultText = payload["resultText"]?.jsonPrimitive?.contentOrNull
                    ?: payload["nextText"]?.jsonPrimitive?.contentOrNull
                    ?: payload["text"]?.jsonPrimitive?.contentOrNull
                    ?: ""
                val selStart = payload["selectionStart"]?.jsonPrimitive?.intOrNull
                val selEnd = payload["selectionEnd"]?.jsonPrimitive?.intOrNull
                _editorBridgeUpdates.tryEmit(
                    EditorBridgeUpdate(
                        taskId = event.taskId,
                        method = "pasteToEditor",
                        text = resultText,
                        selectionStart = selStart,
                        selectionEnd = selEnd
                    )
                )
            }
            "setTheme" -> {
                val themeName = payload["theme"]?.jsonPrimitive?.contentOrNull?.lowercase()
                val mappedMode = when (themeName) {
                    "air-light", "light" -> ThemeMode.LIGHT
                    "air-dark", "dark" -> ThemeMode.DARK
                    "air-system", "system" -> ThemeMode.SYSTEM
                    else -> null
                }
                if (mappedMode != null) {
                    scope.launch { settingsRepository.updateThemeMode(mappedMode) }
                }
            }
            "setStatus" -> {
                val key = payload["statusKey"]?.jsonPrimitive?.contentOrNull ?: return
                val text = payload["statusText"]?.jsonPrimitive?.contentOrNull
                _extensionUiState.update { current ->
                    val next = if (text.isNullOrBlank()) current.statuses - key else current.statuses + (key to text)
                    current.copy(taskId = event.taskId, statuses = next)
                }
            }
            "setWidget" -> {
                val key = payload["widgetKey"]?.jsonPrimitive?.contentOrNull ?: return
                val linesElement = payload["widgetLines"]
                val lines = (linesElement as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull }
                _extensionUiState.update { current ->
                    val next = if (lines == null) current.widgets - key else current.widgets + (key to lines)
                    current.copy(taskId = event.taskId, widgets = next)
                }
            }
            "setWorkingMessage" -> {
                val msg = payload["message"]?.jsonPrimitive?.contentOrNull
                _extensionUiState.update { it.copy(taskId = event.taskId, workingMessage = msg) }
            }
            "setWorkingVisible" -> {
                val visible = payload["visible"]?.jsonPrimitive?.booleanOrNull ?: true
                _extensionUiState.update { it.copy(taskId = event.taskId, workingVisible = visible) }
            }
            "setWorkingIndicator" -> {
                val indicator = payload["indicator"]?.jsonPrimitive?.contentOrNull
                _extensionUiState.update { it.copy(taskId = event.taskId, workingIndicator = indicator) }
            }
            "setHiddenThinkingLabel" -> {
                val label = payload["label"]?.jsonPrimitive?.contentOrNull
                _extensionUiState.update { it.copy(taskId = event.taskId, hiddenThinkingLabel = label) }
            }
            "setTitle" -> {
                val title = payload["title"]?.jsonPrimitive?.contentOrNull
                _extensionUiState.update { it.copy(taskId = event.taskId, customTitle = title) }
            }
            "setHeader" -> {
                val header = payload["content"]?.jsonPrimitive?.contentOrNull
                _extensionUiState.update { it.copy(taskId = event.taskId, headerText = header) }
            }
            "setFooter" -> {
                val footer = payload["content"]?.jsonPrimitive?.contentOrNull
                _extensionUiState.update { it.copy(taskId = event.taskId, footerText = footer) }
            }
            "setToolsExpanded" -> {
                val expanded = payload["expanded"]?.jsonPrimitive?.booleanOrNull ?: false
                _extensionUiState.update { it.copy(taskId = event.taskId, toolsExpanded = expanded) }
            }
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
        modelId: String,
        images: List<AgentImageInput> = emptyList()
    ): Result<String> {
        val trimmed = promptText.trim()
        require(trimmed.isNotEmpty() || images.isNotEmpty()) { "Prompt cannot be empty" }
        val effectivePrompt = trimmed.ifEmpty { "Please inspect the attached image(s)." }
        val timelineContent = buildString {
            if (trimmed.isNotEmpty()) append(trimmed)
            if (images.isNotEmpty()) {
                if (isNotEmpty()) append("\n\n")
                append("[Attached ${images.size} image${if (images.size == 1) "" else "s"}]")
            }
        }

        return runtimeLaunchMutex.withLock {
            if (activeRuntimeTaskId != null || taskDao.getActiveTasksOnce().isNotEmpty()) {
                return@withLock Result.failure(
                    IllegalStateException("Another agent task is already active. Stop it before starting a new one.")
                )
            }

            val taskId = UUID.randomUUID().toString()
            val title = trimmed.lineSequence().firstOrNull()?.takeIf { it.isNotBlank() }?.take(56)
                ?: "Image task"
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
            appendEntry(taskId, TimelineRole.USER, timelineContent)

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
                refreshSessionMetadata()
                val sendResult = agentRuntime.sendPrompt(taskId, effectivePrompt, images = images)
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

    suspend fun sendMessageInTask(
        taskId: String,
        message: String,
        images: List<AgentImageInput> = emptyList()
    ): Result<Unit> {
        val trimmed = message.trim()
        if (trimmed.isEmpty() && images.isEmpty()) return Result.success(Unit)
        val effectivePrompt = trimmed.ifEmpty { "Please inspect the attached image(s)." }
        val timelineContent = buildString {
            if (trimmed.isNotEmpty()) append(trimmed)
            if (images.isNotEmpty()) {
                if (isNotEmpty()) append("\n\n")
                append("[Attached ${images.size} image${if (images.size == 1) "" else "s"}]")
            }
        }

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

                appendEntry(taskId, TimelineRole.USER, timelineContent)
                val wasRunning =
                    agentRuntime.status.value == com.example.runtime.AgentRuntimeStatus.READY &&
                        (task.status == TaskStatus.RUNNING || task.status == TaskStatus.WAITING_APPROVAL) &&
                        activeRuntimeTaskId == taskId
                activeRuntimeTaskId = taskId
                if (!wasRunning) {
                    suppressRuntimeErrorsForTaskId = taskId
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
                                if (suppressRuntimeErrorsForTaskId == taskId) suppressRuntimeErrorsForTaskId = null
                                if (activeRuntimeTaskId == taskId) activeRuntimeTaskId = null
                            }
                            return@launch
                        }
                        refreshSessionMetadata()
                    }
                    val result = if (wasRunning) {
                        agentRuntime.steer(taskId = taskId, message = effectivePrompt, images = images)
                    } else {
                        agentRuntime.sendPrompt(taskId = taskId, message = effectivePrompt, images = images)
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
    suspend fun queueFollowUpInTask(
        taskId: String,
        message: String,
        images: List<AgentImageInput> = emptyList()
    ): Result<Unit> {
        val trimmed = message.trim()
        if (trimmed.isEmpty() && images.isEmpty()) return Result.success(Unit)
        val effectivePrompt = trimmed.ifEmpty { "Please inspect the attached image(s)." }
        val timelineContent = buildString {
            if (trimmed.isNotEmpty()) append(trimmed)
            if (images.isNotEmpty()) {
                if (isNotEmpty()) append("\n\n")
                append("[Attached ${images.size} image${if (images.size == 1) "" else "s"}]")
            }
        }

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
                appendEntry(taskId, TimelineRole.USER, timelineContent)
                Result.success(Unit)
            }
            if (preflight.isFailure) {
                return@withLock Result.failure(preflight.exceptionOrNull()!!)
            }

            val result = agentRuntime.followUp(taskId = taskId, message = effectivePrompt, images = images)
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
            _activeExtensionPrompt.value = null
            _extensionUiState.update {
                it.copy(workingMessage = null, workingVisible = true, workingIndicator = null)
            }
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

        val sessionFilePath = eventMutex.withLock {
            val task = taskDao.getById(taskId)
            if (activeRuntimeTaskId == taskId) {
                activeRuntimeTaskId = null
                _activeExtensionPrompt.value = null
                _extensionUiState.value = ExtensionWorkspaceUiState()
            }
            taskDao.deleteById(taskId)
            task?.agentSessionFilePath
        }
        deleteOwnedSessionFile(sessionFilePath)
        Result.success(Unit)
    }

    private fun deleteOwnedSessionFile(sessionFilePath: String?) {
        if (sessionFilePath.isNullOrBlank()) return
        runCatching {
            val sessionsRoot = File(context.filesDir, "pi-agent/sessions").canonicalFile
            val target = File(sessionFilePath).canonicalFile
            if (target.isFile && target.path.startsWith(sessionsRoot.path + File.separator)) {
                target.delete()
            }
        }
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
        val oauthStates = mcpOAuthStatesProvider()
        if (oauthStates.isNotEmpty()) {
            agentRuntime.syncMcpOAuthStates(oauthStates)
        }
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
        ).map {
            openedSessionTaskId = task.id
        }
    }

    suspend fun respondToExtensionPrompt(
        requestId: String,
        value: String? = null,
        cancelled: Boolean = false
    ): Result<Unit> {
        val active = _activeExtensionPrompt.value
        if (active == null || active.requestId != requestId) {
            return Result.success(Unit)
        }
        _activeExtensionPrompt.value = null
        val payload = buildJsonObject {
            put("cancelled", cancelled)
            if (!cancelled && value != null) {
                put("value", value)
            }
        }
        return agentRuntime.respondToExtensionUi(requestId, payload)
    }

    suspend fun renameTask(taskId: String, title: String) {
        val cleaned = title.trim()
        if (cleaned.isEmpty()) return
        taskDao.renameTask(taskId, cleaned)
        if (activeRuntimeTaskId == taskId || agentRuntime.status.value == com.example.runtime.AgentRuntimeStatus.READY) {
            runCatching { agentRuntime.setSessionName(cleaned) }
        }
    }

    suspend fun refreshSessionMetadata() {
        agentRuntime.getThinkingLevels().onSuccess { data ->
            _thinkingState.value = parseThinkingState(data)
        }
        agentRuntime.getExtensionCommands().onSuccess { data ->
            _runtimeCommands.value = parseRuntimeCommands(data)
            _runtimeShortcuts.value = parseRuntimeShortcuts(data)
        }
    }

    suspend fun openIdleTaskSession(taskId: String): Result<AgentTaskEntity> = runtimeLaunchMutex.withLock {
        val task = taskDao.getById(taskId)
            ?: return@withLock Result.failure(IllegalStateException("Conversation no longer exists"))
        val activeOtherTask = taskDao.getActiveTasksOnce().firstOrNull { it.id != taskId }
        if ((activeRuntimeTaskId != null && activeRuntimeTaskId != taskId) || activeOtherTask != null) {
            return@withLock Result.failure(IllegalStateException("Another agent task is currently running"))
        }
        val project = projectDao.getById(task.projectId)
            ?: return@withLock Result.failure(IllegalStateException("Workspace no longer exists"))
        val boot = prepareRuntimeAndSession(task, project, newSession = task.agentSessionFilePath == null)
        if (boot.isFailure) return@withLock Result.failure(boot.exceptionOrNull()!!)
        refreshSessionMetadata()
        refreshUsageFromSessionMessages(taskId)
        Result.success(taskDao.getById(taskId) ?: task)
    }

    private suspend fun refreshUsageFromSessionMessages(taskId: String) {
        agentRuntime.getSessionMessages().onSuccess { messages ->
            var aggregated: AgentMessageUsage? = null
            var latest: AgentMessageUsage? = null
            messages.forEach { msgEl ->
                val obj = msgEl as? JsonObject ?: return@forEach
                val parsed = parseUsageObject(obj["usage"]?.jsonObject) ?: return@forEach
                aggregated = accumulateUsage(aggregated, parsed)
                latest = parsed
            }
            aggregated?.let { total -> _taskUsageTotals.update { it + (taskId to total) } }
            latest?.let { turn -> _lastTurnUsage.update { it + (taskId to turn) } }
        }
    }

    suspend fun setThinkingLevel(taskId: String?, level: String): Result<ThinkingState> {
        if (taskId != null && activeRuntimeTaskId == null) {
            openIdleTaskSession(taskId).onFailure { return Result.failure(it) }
        }
        return agentRuntime.setThinkingLevel(level).map { data ->
            parseThinkingState(data).also { _thinkingState.value = it }
        }
    }

    suspend fun cycleThinkingLevel(taskId: String?): Result<ThinkingState> {
        if (taskId != null && activeRuntimeTaskId == null) {
            openIdleTaskSession(taskId).onFailure { return Result.failure(it) }
        }
        return agentRuntime.cycleThinkingLevel().map { data ->
            parseThinkingState(data).also { _thinkingState.value = it }
        }
    }

    suspend fun cycleModel(taskId: String?, direction: String = "forward"): Result<Pair<String, String>?> {
        if (taskId != null && activeRuntimeTaskId == null) {
            openIdleTaskSession(taskId).onFailure { return Result.failure(it) }
        }
        return agentRuntime.cycleModel(direction).map { data ->
            val changed = data["changed"]?.jsonPrimitive?.booleanOrNull == true
            val modelObj = data["model"]?.jsonObject
            val providerId = modelObj?.get("provider")?.jsonPrimitive?.contentOrNull
            val modelId = modelObj?.get("id")?.jsonPrimitive?.contentOrNull
            if (changed && !providerId.isNullOrBlank() && !modelId.isNullOrBlank()) {
                settingsRepository.updateSelectedModel(providerId, modelId)
                taskId?.let { tid ->
                    taskDao.getById(tid)?.let { t ->
                        taskDao.upsert(t.copy(providerId = providerId, modelId = modelId, updatedAt = System.currentTimeMillis()))
                    }
                }
                refreshSessionMetadata()
                providerId to modelId
            } else {
                null
            }
        }
    }

    suspend fun stopRuntime(): Result<Unit> = agentRuntime.stopRuntime()

    suspend fun loadDiagnostics(): Result<PiRuntimeDiagnostics> =
        agentRuntime.getDiagnostics().map { data -> parseDiagnostics(data) }

    suspend fun loadCompactionSettings(): Result<PiCompactionSettings> =
        agentRuntime.getPiSettings().map { data ->
            val comp = data["compaction"]?.jsonObject
            PiCompactionSettings(
                enabled = comp?.get("enabled")?.jsonPrimitive?.booleanOrNull ?: true,
                reserveTokens = comp?.get("reserveTokens")?.jsonPrimitive?.intOrNull ?: 16384,
                keepRecentTokens = comp?.get("keepRecentTokens")?.jsonPrimitive?.intOrNull ?: 20000
            )
        }

    suspend fun updateCompactionSettings(settings: PiCompactionSettings): Result<PiCompactionSettings> =
        agentRuntime.updatePiSettings(
            buildJsonObject {
                put("compaction", buildJsonObject {
                    put("enabled", settings.enabled)
                    put("reserveTokens", settings.reserveTokens.coerceIn(1024, 200000))
                    put("keepRecentTokens", settings.keepRecentTokens.coerceIn(512, 200000))
                })
            }
        ).map { data ->
            val comp = data["compaction"]?.jsonObject
            PiCompactionSettings(
                enabled = comp?.get("enabled")?.jsonPrimitive?.booleanOrNull ?: settings.enabled,
                reserveTokens = comp?.get("reserveTokens")?.jsonPrimitive?.intOrNull ?: settings.reserveTokens,
                keepRecentTokens = comp?.get("keepRecentTokens")?.jsonPrimitive?.intOrNull ?: settings.keepRecentTokens
            )
        }

    suspend fun setExtensionEnabled(path: String, enabled: Boolean): Result<Unit> =
        agentRuntime.setExtensionEnabled(path, enabled).map { refreshSessionMetadata() }

    suspend fun syncEditorState(text: String, selectionStart: Int, selectionEnd: Int) {
        agentRuntime.syncEditorState(text, selectionStart, selectionEnd)
    }

    suspend fun triggerShortcut(key: String): Result<Unit> =
        agentRuntime.triggerShortcut(key).map { }

    suspend fun compactSession(taskId: String, customInstructions: String? = null): Result<String> {
        if (activeRuntimeTaskId == null) {
            openIdleTaskSession(taskId).onFailure { return Result.failure(it) }
        }
        return agentRuntime.compact(customInstructions).map { data ->
            val tokensBefore = data["tokensBefore"]?.jsonPrimitive?.contentOrNull
            val summaryText = if (tokensBefore != null) {
                "Session compacted (was $tokensBefore tokens)"
            } else {
                "Session context compacted"
            }
            appendEntry(taskId, TimelineRole.SYSTEM, summaryText)
            summaryText
        }
    }

    suspend fun loadSessionTree(taskId: String): Result<List<SessionTreeNode>> {
        if (activeRuntimeTaskId == null) {
            openIdleTaskSession(taskId).onFailure { return Result.failure(it) }
        }
        return agentRuntime.getSessionTree().map { data ->
            val leafId = data["leafId"]?.jsonPrimitive?.contentOrNull
            val roots = data["tree"]?.jsonArray ?: JsonArray(emptyList())
            val out = mutableListOf<SessionTreeNode>()
            fun visit(nodeEl: JsonElement, depth: Int) {
                val node = nodeEl as? JsonObject ?: return
                val entry = node["entry"]?.jsonObject ?: return
                val id = entry["id"]?.jsonPrimitive?.contentOrNull ?: return
                val type = entry["type"]?.jsonPrimitive?.contentOrNull ?: "entry"
                val label = node["label"]?.jsonPrimitive?.contentOrNull
                val timestamp = entry["timestamp"]?.jsonPrimitive?.contentOrNull
                val preview = summarizeTreeEntry(type, entry)
                out.add(SessionTreeNode(id, type, label, preview, timestamp, depth, id == leafId))
                node["children"]?.jsonArray?.forEach { child -> visit(child, depth + 1) }
            }
            roots.forEach { visit(it, 0) }
            out
        }
    }

    suspend fun navigateSessionTree(taskId: String, targetId: String, summarize: Boolean = false): Result<String> {
        if (activeRuntimeTaskId == null) {
            openIdleTaskSession(taskId).onFailure { return Result.failure(it) }
        }
        return agentRuntime.navigateSessionTree(targetId = targetId, summarize = summarize).map { result ->
            val cancelled = result["cancelled"]?.jsonPrimitive?.booleanOrNull == true
            if (cancelled) {
                "Tree navigation cancelled"
            } else {
                appendEntry(taskId, TimelineRole.SYSTEM, "Switched active conversation branch")
                "Switched conversation branch"
            }
        }
    }

    suspend fun forkSession(taskId: String, leafId: String): Result<String> = runtimeLaunchMutex.withLock {
        if (activeRuntimeTaskId != null) {
            return@withLock Result.failure(IllegalStateException("Wait for the active turn to finish or stop it before forking"))
        }
        val parentTask = taskDao.getById(taskId)
            ?: return@withLock Result.failure(IllegalStateException("Conversation no longer exists"))
        val project = projectDao.getById(parentTask.projectId)
            ?: return@withLock Result.failure(IllegalStateException("Workspace no longer exists"))

        val boot = prepareRuntimeAndSession(parentTask, project, newSession = parentTask.agentSessionFilePath == null)
        if (boot.isFailure) return@withLock Result.failure(boot.exceptionOrNull()!!)

        val newTaskId = UUID.randomUUID().toString()
        val forked = agentRuntime.forkSession(newTaskId, leafId)
        if (forked.isFailure) return@withLock Result.failure(forked.exceptionOrNull()!!)
        val (newSessionId, newSessionFile) = forked.getOrThrow()

        val forkedTask = AgentTaskEntity(
            id = newTaskId,
            projectId = parentTask.projectId,
            agentSessionId = newSessionId,
            agentSessionFilePath = newSessionFile,
            title = "${parentTask.title.take(44)} (Fork)",
            status = TaskStatus.IDLE,
            hasUnreadUpdates = false,
            providerId = parentTask.providerId,
            modelId = parentTask.modelId,
            currentActivitySummary = "Forked session"
        )
        taskDao.upsert(forkedTask)
        appendEntry(newTaskId, TimelineRole.SYSTEM, "Forked from \"${parentTask.title}\"")
        refreshSessionMetadata()
        Result.success(newTaskId)
    }

    suspend fun exportSession(taskId: String): Result<String> {
        if (activeRuntimeTaskId == null) {
            openIdleTaskSession(taskId).onFailure { return Result.failure(it) }
        }
        return agentRuntime.exportSession()
    }

    suspend fun importSession(project: ProjectEntity, jsonlContent: String): Result<String> = runtimeLaunchMutex.withLock {
        if (activeRuntimeTaskId != null || taskDao.getActiveTasksOnce().isNotEmpty()) {
            return@withLock Result.failure(IllegalStateException("Stop the active task before importing a session"))
        }
        val start = agentRuntime.ensureStarted()
        if (start.isFailure) return@withLock Result.failure(start.exceptionOrNull()!!)
        val creds = keystoreVault.getAllCredentials()
        agentRuntime.syncCredentials(creds)
        agentRuntime.syncMcpOAuthStates(mcpOAuthStatesProvider())
        agentRuntime.syncMcpSecrets(mcpSecretsProvider())

        val newTaskId = UUID.randomUUID().toString()
        val settings = settingsRepository.settingsFlow.first()
        val openPlaceholder = agentRuntime.openSession(
            taskId = newTaskId,
            cwd = project.rootPath,
            sessionFile = null,
            newSession = true,
            provider = settings.selectedProviderId,
            modelId = settings.selectedModelId
        )
        if (openPlaceholder.isFailure) return@withLock Result.failure(openPlaceholder.exceptionOrNull()!!)

        val imported = agentRuntime.importSession(newTaskId, jsonlContent)
        if (imported.isFailure) return@withLock Result.failure(imported.exceptionOrNull()!!)
        val (sessionId, sessionFile) = imported.getOrThrow()

        val task = AgentTaskEntity(
            id = newTaskId,
            projectId = project.id,
            agentSessionId = sessionId,
            agentSessionFilePath = sessionFile,
            title = "Imported conversation",
            status = TaskStatus.IDLE,
            providerId = settings.selectedProviderId,
            modelId = settings.selectedModelId,
            currentActivitySummary = "Imported Pi session"
        )
        taskDao.upsert(task)
        appendEntry(newTaskId, TimelineRole.SYSTEM, "Imported Pi session history")
        agentRuntime.getSessionMessages().onSuccess { messages ->
            messages.forEach { msgEl ->
                val msg = msgEl as? JsonObject ?: return@forEach
                val role = msg["role"]?.jsonPrimitive?.contentOrNull ?: return@forEach
                val text = extractMessageText(msg["content"])
                if (text.isBlank()) return@forEach
                when (role) {
                    "user" -> appendEntry(newTaskId, TimelineRole.USER, text)
                    "assistant" -> appendEntry(newTaskId, TimelineRole.ASSISTANT, text)
                }
            }
        }
        refreshSessionMetadata()
        Result.success(newTaskId)
    }

    suspend fun reloadAgentResources(): Result<Unit> =
        agentRuntime.reloadAgentResources().onSuccess { refreshSessionMetadata() }

    private fun parseThinkingState(data: JsonObject): ThinkingState {
        val current = data["thinkingLevel"]?.jsonPrimitive?.contentOrNull ?: "off"
        val levels = data["availableThinkingLevels"]?.jsonArray
            ?.mapNotNull { it.jsonPrimitive.contentOrNull }
            .orEmpty()
        val supports = data["supportsThinking"]?.jsonPrimitive?.booleanOrNull ?: false
        return ThinkingState(current, levels, supports)
    }

    private fun parseRuntimeCommands(data: JsonObject): List<PiSlashCommand> {
        val result = mutableListOf<PiSlashCommand>()
        data["commands"]?.jsonArray?.forEach { el ->
            val obj = el as? JsonObject ?: return@forEach
            val name = obj["invocationName"]?.jsonPrimitive?.contentOrNull
                ?: obj["name"]?.jsonPrimitive?.contentOrNull
                ?: return@forEach
            val desc = obj["description"]?.jsonPrimitive?.contentOrNull ?: "Extension command"
            result += PiSlashCommand("/$name", desc, "extension", "supported")
        }
        data["promptTemplates"]?.jsonArray?.forEach { el ->
            val obj = el as? JsonObject ?: return@forEach
            val name = obj["name"]?.jsonPrimitive?.contentOrNull ?: return@forEach
            val desc = obj["description"]?.jsonPrimitive?.contentOrNull ?: "Prompt template"
            result += PiSlashCommand("/$name", desc, "prompt", "supported")
        }
        data["skills"]?.jsonArray?.forEach { el ->
            val obj = el as? JsonObject ?: return@forEach
            val name = obj["name"]?.jsonPrimitive?.contentOrNull ?: return@forEach
            val desc = obj["description"]?.jsonPrimitive?.contentOrNull ?: "Skill"
            result += PiSlashCommand("/$name", desc, "skill", "supported")
        }
        data["builtinCommands"]?.jsonArray?.forEach { el ->
            val obj = el as? JsonObject ?: return@forEach
            val name = obj["name"]?.jsonPrimitive?.contentOrNull ?: return@forEach
            val desc = obj["description"]?.jsonPrimitive?.contentOrNull ?: "Built-in command"
            val support = obj["support"]?.jsonPrimitive?.contentOrNull ?: "supported"
            result += PiSlashCommand("/$name", desc, "builtin", support)
        }
        return result.distinctBy { it.name }
    }

    private fun parseRuntimeShortcuts(data: JsonObject): List<PiExtensionShortcut> {
        return data["shortcuts"]?.jsonArray?.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val key = obj["key"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val desc = obj["description"]?.jsonPrimitive?.contentOrNull ?: "Shortcut"
            val extPath = obj["extensionPath"]?.jsonPrimitive?.contentOrNull
            PiExtensionShortcut(key, desc, extPath)
        }.orEmpty()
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

    private fun accumulateUsage(prev: AgentMessageUsage?, next: AgentMessageUsage): AgentMessageUsage {
        if (prev == null) return next
        fun sumNullable(a: Int?, b: Int?): Int? = when {
            a != null && b != null -> a + b
            a != null -> a
            else -> b
        }
        fun sumNullableDouble(a: Double?, b: Double?): Double? = when {
            a != null && b != null -> a + b
            a != null -> a
            else -> b
        }
        return AgentMessageUsage(
            inputTokens = sumNullable(prev.inputTokens, next.inputTokens),
            outputTokens = sumNullable(prev.outputTokens, next.outputTokens),
            cacheReadTokens = sumNullable(prev.cacheReadTokens, next.cacheReadTokens),
            cacheWriteTokens = sumNullable(prev.cacheWriteTokens, next.cacheWriteTokens),
            totalTokens = sumNullable(prev.totalTokens, next.totalTokens),
            totalCostUsd = sumNullableDouble(prev.totalCostUsd, next.totalCostUsd)
        )
    }

    private fun parseDiagnostics(data: JsonObject): PiRuntimeDiagnostics {
        val loaded = data["loadedExtensions"]?.jsonArray?.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            PiLoadedExtensionInfo(
                path = o["path"]?.jsonPrimitive?.contentOrNull ?: "",
                resolvedPath = o["resolvedPath"]?.jsonPrimitive?.contentOrNull ?: "",
                toolCount = o["toolCount"]?.jsonPrimitive?.intOrNull ?: 0,
                commandCount = o["commandCount"]?.jsonPrimitive?.intOrNull ?: 0,
                shortcutCount = o["shortcutCount"]?.jsonPrimitive?.intOrNull ?: 0,
                internal = o["internal"]?.jsonPrimitive?.booleanOrNull ?: false
            )
        }.orEmpty()
        fun mapMessages(arrayName: String, field: String = "error"): List<String> =
            data[arrayName]?.jsonArray?.mapNotNull { el ->
                val o = el as? JsonObject ?: return@mapNotNull null
                val primary = o[field]?.jsonPrimitive?.contentOrNull
                    ?: o["message"]?.jsonPrimitive?.contentOrNull
                    ?: return@mapNotNull null
                val pathStr = o["path"]?.jsonPrimitive?.contentOrNull?.substringAfterLast('/')
                if (pathStr.isNullOrBlank()) primary else "$pathStr: $primary"
            }.orEmpty()

        return PiRuntimeDiagnostics(
            protocolVersion = data["protocolVersion"]?.jsonPrimitive?.intOrNull ?: 1,
            piVersion = data["piVersion"]?.jsonPrimitive?.contentOrNull ?: "1.12.0",
            nodeVersion = data["nodeVersion"]?.jsonPrimitive?.contentOrNull ?: "",
            pid = data["pid"]?.jsonPrimitive?.intOrNull ?: 0,
            isStreaming = data["isStreaming"]?.jsonPrimitive?.booleanOrNull ?: false,
            loadedExtensions = loaded,
            disabledExtensions = data["disabledExtensions"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty(),
            extensionErrors = mapMessages("extensionErrors", "error"),
            extensionCompatibilityWarnings = mapMessages("extensionCompatibility", "message"),
            skillDiagnostics = mapMessages("skillDiagnostics", "message"),
            mcpDiagnostics = mapMessages("mcpConfigDiagnostics", "message"),
            settingsErrors = mapMessages("settingsErrors", "message")
        )
    }

    private fun summarizeTreeEntry(type: String, entry: JsonObject): String = when (type) {
        "message" -> {
            val msg = entry["message"]?.jsonObject
            val role = msg?.get("role")?.jsonPrimitive?.contentOrNull ?: "message"
            val text = extractMessageText(msg?.get("content")).replace('\n', ' ').trim()
            if (text.isBlank()) "$role turn" else "$role: ${text.take(72)}"
        }
        "compaction" -> entry["summary"]?.jsonPrimitive?.contentOrNull?.take(72) ?: "Context compaction"
        "branch_summary" -> entry["summary"]?.jsonPrimitive?.contentOrNull?.take(72) ?: "Branch summary"
        "model_change" -> {
            val p = entry["provider"]?.jsonPrimitive?.contentOrNull ?: ""
            val m = entry["modelId"]?.jsonPrimitive?.contentOrNull ?: ""
            "Model: $p/$m"
        }
        "thinking_level_change" -> "Thinking: ${entry["thinkingLevel"]?.jsonPrimitive?.contentOrNull ?: ""}"
        else -> type
    }

    private fun extractMessageText(element: JsonElement?): String {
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
}
