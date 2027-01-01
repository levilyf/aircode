package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.AirCodeApplication
import com.example.data.local.AgentTaskEntity
import com.example.data.local.ChatTimelineEntity
import com.example.data.local.ProjectEntity
import com.example.data.local.TaskStatus
import com.example.data.security.AppSettings
import com.example.data.security.ApprovalPolicy
import com.example.data.security.ComposerMode
import com.example.data.security.ProviderCredential
import com.example.data.security.ThemeMode
import com.example.marketplace.MarketplaceCategory
import com.example.marketplace.McpOAuthClient
import com.example.marketplace.McpOAuthClientIdRequiredException
import com.example.marketplace.McpOAuthUiState
import com.example.marketplace.McpServerConfig
import com.example.marketplace.McpTransport
import com.example.marketplace.PendingMcpOAuthSession
import com.example.marketplace.RemoteMcpListing
import com.example.marketplace.RemoteSkillPreview
import com.example.marketplace.SkillItemConfig
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import android.provider.OpenableColumns
import android.util.Base64
import com.example.runtime.AgentApprovalRequest
import com.example.runtime.AgentImageInput
import com.example.runtime.AgentModelInfo
import com.example.runtime.AgentRuntimeStatus
import com.example.runtime.ExtensionUiPrompt
import com.example.runtime.ExtensionWorkspaceUiState
import com.example.runtime.PiSlashCommand
import com.example.runtime.SessionTreeNode
import com.example.runtime.ThinkingState
import com.example.workspace.FileTreeNode
import com.example.workspace.ProjectTemplate
import com.example.workspace.SearchMatch
import com.example.workspace.TerminalState
import com.example.workspace.WorkspaceDiffReport
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

enum class TaskFilter(val label: String) {
    ALL("All"),
    ACTIVE("Active"),
    WAITING("Waiting"),
    PINNED("Pinned"),
    UNREAD("Unread")
}

data class EditorTab(
    val path: String,
    val name: String,
    val content: String,
    val savedContent: String
) {
    val isDirty: Boolean get() = content != savedContent
}

class AirCodeViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as AirCodeApplication
    private val db = app.database
    private val projectDao = db.projectDao()
    private val taskDao = db.agentTaskDao()
    private val timelineDao = db.chatTimelineDao()
    private val settingsRepo = app.settingsRepository
    private val vault = app.keystoreVault
    private val workspaceManager = app.workspaceManager
    private val diffEngine = app.gitDiffEngine
    private val terminalManager = app.terminalSessionManager
    private val coordinator = app.agentCoordinator
    private val agentRuntime = app.agentRuntime
    private val marketplaceRepo = app.marketplaceRepository

    val mcpServers: StateFlow<List<McpServerConfig>> = marketplaceRepo.mcpServers
    val skills: StateFlow<List<SkillItemConfig>> = marketplaceRepo.skills
    val marketplaceBusyIds: StateFlow<Set<String>> = marketplaceRepo.busyIds

    private val mcpOAuthClient = McpOAuthClient()
    private var pendingOAuthSession: PendingMcpOAuthSession? = null
    private val _mcpOAuthState = MutableStateFlow<McpOAuthUiState>(McpOAuthUiState.Idle)
    val mcpOAuthState: StateFlow<McpOAuthUiState> = _mcpOAuthState.asStateFlow()

    val settings: StateFlow<AppSettings> = settingsRepo.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    data class ScreenDataState(
        val isLoading: Boolean = true,
        val error: String? = null
    )

    private val _projectRetry = MutableStateFlow(0)
    private val _taskRetry = MutableStateFlow(0)
    private val _projectsLoadState = MutableStateFlow(ScreenDataState())
    val projectsLoadState: StateFlow<ScreenDataState> = _projectsLoadState.asStateFlow()
    private val _tasksLoadState = MutableStateFlow(ScreenDataState())
    val tasksLoadState: StateFlow<ScreenDataState> = _tasksLoadState.asStateFlow()

    val projects: StateFlow<List<ProjectEntity>> = _projectRetry.flatMapLatest {
        _projectsLoadState.value = ScreenDataState(isLoading = true)
        projectDao.observeProjects()
            .onEach { _projectsLoadState.value = ScreenDataState(isLoading = false) }
            .catch { error ->
                _projectsLoadState.value = ScreenDataState(
                    isLoading = false,
                    error = error.message ?: "Could not load projects."
                )
                emit(emptyList())
            }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allTasks: StateFlow<List<AgentTaskEntity>> = _taskRetry.flatMapLatest {
        _tasksLoadState.value = ScreenDataState(isLoading = true)
        taskDao.observeAllTasks()
            .onEach { _tasksLoadState.value = ScreenDataState(isLoading = false) }
            .catch { error ->
                _tasksLoadState.value = ScreenDataState(
                    isLoading = false,
                    error = error.message ?: "Could not load conversations."
                )
                emit(emptyList())
            }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val archivedTasks: StateFlow<List<AgentTaskEntity>> = allTasks
        .map { tasks -> tasks.filter { it.archivedAt != null }.sortedByDescending { it.archivedAt } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val runtimeStatus: StateFlow<AgentRuntimeStatus> = agentRuntime.status
    val runtimeStatusMessage: StateFlow<String> = agentRuntime.statusMessage
    val runtimeNodeVersion: StateFlow<String?> = agentRuntime.nodeVersion
    val availableModels: StateFlow<List<AgentModelInfo>> = agentRuntime.availableModels
    val pendingApproval: StateFlow<AgentApprovalRequest?> = agentRuntime.pendingApproval
    val activeExtensionPrompt: StateFlow<ExtensionUiPrompt?> = coordinator.activeExtensionPrompt
    val extensionUiState: StateFlow<ExtensionWorkspaceUiState> = coordinator.extensionUiState
    val thinkingState: StateFlow<ThinkingState> = coordinator.thinkingState
    val runtimeCommands: StateFlow<List<PiSlashCommand>> = coordinator.runtimeCommands
    val workspaceDiffs: StateFlow<Map<String, WorkspaceDiffReport>> = coordinator.workspaceDiffs
    val terminalState: StateFlow<TerminalState> = terminalManager.state

    private val _sessionTreeNodes = MutableStateFlow<List<SessionTreeNode>>(emptyList())
    val sessionTreeNodes: StateFlow<List<SessionTreeNode>> = _sessionTreeNodes.asStateFlow()

    private val _credentials = MutableStateFlow<Map<String, ProviderCredential>>(emptyMap())
    val credentials: StateFlow<Map<String, ProviderCredential>> = _credentials.asStateFlow()

    private val _taskFilter = MutableStateFlow(TaskFilter.ALL)
    val taskFilter: StateFlow<TaskFilter> = _taskFilter.asStateFlow()

    private val _homeSearchQuery = MutableStateFlow("")
    val homeSearchQuery: StateFlow<String> = _homeSearchQuery.asStateFlow()

    private val _workspaceFilterProjectId = MutableStateFlow<String?>(null)
    val workspaceFilterProjectId: StateFlow<String?> = _workspaceFilterProjectId.asStateFlow()

    private val _editorTabs = MutableStateFlow<List<EditorTab>>(emptyList())
    val editorTabs: StateFlow<List<EditorTab>> = _editorTabs.asStateFlow()

    private val _activeEditorTabIndex = MutableStateFlow(0)
    val activeEditorTabIndex: StateFlow<Int> = _activeEditorTabIndex.asStateFlow()

    private val _uiNotice = MutableStateFlow<String?>(null)
    val uiNotice: StateFlow<String?> = _uiNotice.asStateFlow()

    private val _undoArchiveTaskId = MutableStateFlow<String?>(null)
    val undoArchiveTaskId: StateFlow<String?> = _undoArchiveTaskId.asStateFlow()

    val filteredTasks: StateFlow<List<AgentTaskEntity>> = combine(
        allTasks,
        _taskFilter,
        _homeSearchQuery,
        _workspaceFilterProjectId
    ) { tasks, filter, query, projFilter ->
        tasks.filter { task ->
            val matchesProj = projFilter == null || task.projectId == projFilter
            val matchesFilter = when (filter) {
                TaskFilter.ALL -> true
                TaskFilter.ACTIVE -> task.status == TaskStatus.RUNNING || task.status == TaskStatus.WAITING_APPROVAL
                TaskFilter.WAITING -> task.status == TaskStatus.WAITING_APPROVAL
                TaskFilter.PINNED -> task.isPinned
                TaskFilter.UNREAD -> task.hasUnreadUpdates
            }
            val q = query.trim()
            val matchesQuery = q.isEmpty() ||
                task.title.contains(q, ignoreCase = true) ||
                task.currentActivitySummary.contains(q, ignoreCase = true)
            task.archivedAt == null && matchesProj && matchesFilter && matchesQuery
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _credentialsLoadState = MutableStateFlow(ScreenDataState())
    val credentialsLoadState: StateFlow<ScreenDataState> = _credentialsLoadState.asStateFlow()

    init {
        loadCredentials()
        viewModelScope.launch {
            coordinator.extensionNotifications.collect { message ->
                _uiNotice.value = message
            }
        }
    }

    private fun loadCredentials() {
        viewModelScope.launch {
            _credentialsLoadState.value = ScreenDataState(isLoading = true)
            runCatching { vault.getAllCredentials() }
                .onSuccess {
                    _credentials.value = it
                    _credentialsLoadState.value = ScreenDataState(isLoading = false)
                }
                .onFailure {
                    _credentialsLoadState.value = ScreenDataState(
                        isLoading = false,
                        error = it.message ?: "Could not load saved providers."
                    )
                }
        }
    }

    fun retryHomeData() {
        _projectRetry.value += 1
        _taskRetry.value += 1
    }

    fun retryAgentEntryData() {
        _projectRetry.value += 1
        loadCredentials()
    }

    fun clearUiNotice() {
        _uiNotice.value = null
        _undoArchiveTaskId.value = null
    }

    fun showUiNotice(message: String) {
        _uiNotice.value = message
    }

    fun setTaskFilter(filter: TaskFilter) {
        _taskFilter.value = filter
    }

    fun setHomeSearchQuery(query: String) {
        _homeSearchQuery.value = query
    }

    fun setWorkspaceFilter(projectId: String?) {
        _workspaceFilterProjectId.value = projectId
        viewModelScope.launch { settingsRepo.updateActiveProjectId(projectId) }
    }

    fun observeTask(taskId: String): Flow<AgentTaskEntity?> = taskDao.observeTask(taskId)

    fun observeTimeline(taskId: String): Flow<List<ChatTimelineEntity>> = timelineDao.observeTimeline(taskId)

    fun observeProject(projectId: String): Flow<ProjectEntity?> = projectDao.observeById(projectId)

    fun markTaskRead(taskId: String) {
        viewModelScope.launch { taskDao.setUnread(taskId, false) }
    }

    fun toggleTaskPinned(taskId: String, currentlyPinned: Boolean) {
        viewModelScope.launch { taskDao.setPinned(taskId, !currentlyPinned) }
    }

    fun archiveTask(taskId: String) {
        _undoArchiveTaskId.value = taskId
        _uiNotice.value = "Conversation archived"
        viewModelScope.launch { taskDao.setArchived(taskId, System.currentTimeMillis()) }
    }

    fun undoArchiveTask() {
        val taskId = _undoArchiveTaskId.value ?: return
        _undoArchiveTaskId.value = null
        _uiNotice.value = null
        viewModelScope.launch { taskDao.setArchived(taskId, null) }
    }

    fun unarchiveTask(taskId: String) {
        viewModelScope.launch { taskDao.setArchived(taskId, null) }
    }

    fun renameTask(taskId: String, title: String) {
        val cleaned = title.trim()
        if (cleaned.isNotEmpty()) {
            viewModelScope.launch { coordinator.renameTask(taskId, cleaned) }
        }
    }

    fun deleteTask(taskId: String) {
        viewModelScope.launch {
            coordinator.deleteTask(taskId).onFailure {
                _uiNotice.value = it.message ?: "Could not delete conversation"
            }
        }
    }

    fun createProject(name: String, template: ProjectTemplate, onCreated: (ProjectEntity) -> Unit = {}) {
        viewModelScope.launch {
            val result = workspaceManager.createProject(name, template)
            result.onSuccess { project ->
                projectDao.upsert(project)
                settingsRepo.updateActiveProjectId(project.id)
                coordinator.refreshProjectDiffs(project)
                onCreated(project)
            }.onFailure { err ->
                _uiNotice.value = err.message ?: "Failed to create workspace"
            }
        }
    }

    private val _cloneInProgress = MutableStateFlow(false)
    val cloneInProgress: StateFlow<Boolean> = _cloneInProgress.asStateFlow()
    private val _cloneError = MutableStateFlow<String?>(null)
    val cloneError: StateFlow<String?> = _cloneError.asStateFlow()

    fun cloneRepository(url: String, customName: String?, onCloned: (ProjectEntity) -> Unit = {}) {
        if (_cloneInProgress.value) return
        _cloneInProgress.value = true
        _cloneError.value = null
        viewModelScope.launch {
            try {
                val result = workspaceManager.cloneGitRepository(url, customName)
                result.onSuccess { project ->
                    projectDao.upsert(project)
                    settingsRepo.updateActiveProjectId(project.id)
                    coordinator.refreshProjectDiffs(project)
                    _uiNotice.value = "Cloned ${project.name}"
                    onCloned(project)
                }.onFailure { err ->
                    _cloneError.value = err.message ?: "Could not clone repository"
                    _uiNotice.value = "Clone failed: ${_cloneError.value}"
                }
            } catch (err: Exception) {
                _cloneError.value = err.message ?: "Could not clone repository"
                _uiNotice.value = "Clone failed: ${_cloneError.value}"
            } finally {
                _cloneInProgress.value = false
            }
        }
    }

    fun importFileToProject(project: ProjectEntity, uri: Uri, onImported: () -> Unit = {}) {
        viewModelScope.launch {
            workspaceManager.importDocumentIntoWorkspace(project, uri)
                .onSuccess { file ->
                    coordinator.refreshProjectDiffs(project)
                    _uiNotice.value = "Imported ${file.name}"
                    onImported()
                }
                .onFailure { err ->
                    _uiNotice.value = "Import failed: ${err.message}"
                }
        }
    }

    fun deleteProject(project: ProjectEntity) {
        viewModelScope.launch {
            projectDao.deleteById(project.id)
            workspaceManager.deleteProjectDirectory(project.rootPath)
            if (settings.value.activeProjectId == project.id) {
                settingsRepo.updateActiveProjectId(null)
            }
        }
    }

    fun startNewTask(
        projectId: String?,
        prompt: String,
        providerId: String,
        modelId: String,
        images: List<AgentImageInput> = emptyList(),
        onTaskStarted: (String) -> Unit
    ) {
        viewModelScope.launch {
            val project = if (projectId == null) {
                workspaceManager.createTemporaryWorkspace().getOrElse {
                    _uiNotice.value = it.message ?: "Unable to create temporary workspace"
                    return@launch
                }.also { projectDao.upsert(it) }
            } else {
                projectDao.getById(projectId) ?: run {
                    _uiNotice.value = "Selected project no longer exists"
                    return@launch
                }
            }
            val result = coordinator.startNewTask(project, prompt, providerId, modelId, images)
            result.onSuccess { taskId -> onTaskStarted(taskId) }
                .onFailure { err ->
                    if (project.isTemporary) {
                        projectDao.deleteById(project.id)
                        workspaceManager.deleteProjectDirectory(project.rootPath)
                    }
                    _uiNotice.value = err.message ?: "Unable to start task"
                }
        }
    }

    fun sendFollowUp(taskId: String, message: String, images: List<AgentImageInput> = emptyList()) {
        viewModelScope.launch {
            coordinator.sendMessageInTask(taskId, message, images).onFailure {
                _uiNotice.value = it.message ?: "Could not send message"
            }
        }
    }

    fun queueFollowUp(taskId: String, message: String, images: List<AgentImageInput> = emptyList()) {
        viewModelScope.launch {
            coordinator.queueFollowUpInTask(taskId, message, images).onFailure {
                _uiNotice.value = it.message ?: "Could not queue follow-up"
            }
        }
    }

    fun stopTask(taskId: String) {
        viewModelScope.launch {
            coordinator.stopTask(taskId).onFailure {
                _uiNotice.value = it.message ?: "Could not stop the agent"
            }
        }
    }

    fun respondToApproval(requestId: String, approved: Boolean) {
        viewModelScope.launch {
            coordinator.approveRequest(requestId, approved)
        }
    }

    fun respondToExtensionPrompt(requestId: String, value: String? = null, cancelled: Boolean = false) {
        viewModelScope.launch {
            coordinator.respondToExtensionPrompt(requestId, value, cancelled).onFailure {
                _uiNotice.value = it.message ?: "Could not send extension UI response"
            }
        }
    }

    suspend fun decodeImageAttachment(
        uri: Uri,
        providerId: String,
        modelId: String
    ): Result<Pair<String, AgentImageInput>> = withContext(Dispatchers.IO) {
        runCatching {
            val model = availableModels.value.firstOrNull { it.provider == providerId && it.id == modelId }
            val customSupportsImages = providerId == "openai-compatible" &&
                (_credentials.value[providerId]?.customSupportsImages == true)
            val supportsImages = (model?.input?.contains("image") == true) || customSupportsImages
            if (model != null && !supportsImages) {
                error("${model.name.ifBlank { model.id }} does not support image input. Switch to a vision-capable model.")
            }

            val cr = getApplication<Application>().contentResolver
            val mimeType = cr.getType(uri)?.lowercase()?.substringBefore(';')?.trim()
                ?: error("Could not determine image format")
            val normalizedMime = if (mimeType == "image/jpg") "image/jpeg" else mimeType
            if (normalizedMime !in setOf("image/jpeg", "image/png", "image/gif", "image/webp")) {
                error("Unsupported image format ($mimeType). Use JPEG, PNG, GIF, or WebP.")
            }

            val name = cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
                ?: uri.lastPathSegment?.substringAfterLast('/')
                ?: "image"

            val maxBytes = 10 * 1024 * 1024
            val bytes = cr.openInputStream(uri)?.use { stream ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var total = 0
                while (true) {
                    val read = stream.read(buf)
                    if (read < 0) break
                    total += read
                    if (total > maxBytes) error("Images must be 10 MB or smaller")
                    out.write(buf, 0, read)
                }
                out.toByteArray()
            } ?: error("Could not read selected image")
            if (bytes.isEmpty()) error("Selected image is empty")

            val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
            name to AgentImageInput(data = b64, mimeType = normalizedMime)
        }
    }

    fun setThinkingLevel(taskId: String?, level: String) {
        viewModelScope.launch {
            coordinator.setThinkingLevel(taskId, level)
                .onSuccess { state -> _uiNotice.value = "Thinking level: ${state.currentLevel}" }
                .onFailure { _uiNotice.value = it.message ?: "Could not update thinking level" }
        }
    }

    fun cycleThinkingLevel(taskId: String?) {
        viewModelScope.launch {
            coordinator.cycleThinkingLevel(taskId)
                .onSuccess { state -> _uiNotice.value = "Thinking level: ${state.currentLevel}" }
                .onFailure { _uiNotice.value = it.message ?: "Could not cycle thinking level" }
        }
    }

    fun compactSession(taskId: String, customInstructions: String? = null) {
        viewModelScope.launch {
            coordinator.compactSession(taskId, customInstructions)
                .onSuccess { _uiNotice.value = it }
                .onFailure { _uiNotice.value = it.message ?: "Could not compact session" }
        }
    }

    fun loadSessionTree(taskId: String) {
        viewModelScope.launch {
            coordinator.loadSessionTree(taskId)
                .onSuccess { _sessionTreeNodes.value = it }
                .onFailure { _uiNotice.value = it.message ?: "Could not load session tree" }
        }
    }

    fun navigateSessionTree(taskId: String, targetId: String, summarize: Boolean = false) {
        viewModelScope.launch {
            coordinator.navigateSessionTree(taskId, targetId, summarize)
                .onSuccess { msg ->
                    _uiNotice.value = msg
                    coordinator.loadSessionTree(taskId).onSuccess { _sessionTreeNodes.value = it }
                }
                .onFailure { _uiNotice.value = it.message ?: "Could not switch branch" }
        }
    }

    fun forkSession(taskId: String, leafId: String, onForked: (String) -> Unit) {
        viewModelScope.launch {
            coordinator.forkSession(taskId, leafId)
                .onSuccess { newTaskId ->
                    _uiNotice.value = "Created forked conversation"
                    onForked(newTaskId)
                }
                .onFailure { _uiNotice.value = it.message ?: "Could not fork session" }
        }
    }

    fun exportSession(taskId: String, onExported: (String) -> Unit) {
        viewModelScope.launch {
            coordinator.exportSession(taskId)
                .onSuccess { onExported(it) }
                .onFailure { _uiNotice.value = it.message ?: "Could not export session" }
        }
    }

    fun importSessionFromUri(project: ProjectEntity, uri: Uri, onImported: (String) -> Unit) {
        viewModelScope.launch {
            val content = withContext(Dispatchers.IO) {
                runCatching {
                    getApplication<Application>().contentResolver.openInputStream(uri)
                        ?.bufferedReader()?.use { it.readText() }
                        ?: error("Could not read session file")
                }
            }.getOrElse {
                _uiNotice.value = it.message ?: "Could not read session file"
                return@launch
            }
            coordinator.importSession(project, content)
                .onSuccess { taskId ->
                    _uiNotice.value = "Imported Pi session"
                    onImported(taskId)
                }
                .onFailure { _uiNotice.value = it.message ?: "Could not import session" }
        }
    }

    fun reloadAgentResources() {
        viewModelScope.launch {
            coordinator.reloadAgentResources()
                .onSuccess { _uiNotice.value = "Reloaded Pi skills, extensions & commands" }
                .onFailure { _uiNotice.value = it.message ?: "Could not reload resources" }
        }
    }

    fun refreshRuntimeSessionMetadata(taskId: String) {
        viewModelScope.launch {
            coordinator.openIdleTaskSession(taskId)
        }
    }

    fun initializeAgentRuntime() {
        viewModelScope.launch {
            val res = agentRuntime.ensureStarted()
            if (res.isSuccess) {
                agentRuntime.syncCredentials(vault.getAllCredentials())
                agentRuntime.syncMcpSecrets(marketplaceRepo.getRuntimeSecretsSnapshot())
                agentRuntime.setApprovalPolicy(settings.value.approvalPolicy)
            } else {
                _uiNotice.value = res.exceptionOrNull()?.message ?: "Agent initialization error"
            }
        }
    }

    // Explorer, Editor, Terminal, Git Diffs
    suspend fun listDirectory(
        projectRoot: String,
        dirPath: String,
        depth: Int,
        gitStatusMap: Map<String, String>
    ): List<FileTreeNode> = workspaceManager.listChildren(projectRoot, dirPath, depth, gitStatusMap)

    suspend fun searchFiles(projectRoot: String, query: String): List<SearchMatch> =
        workspaceManager.searchWorkspaceFiles(projectRoot, query)

    suspend fun listProjectFiles(projectRoot: String): List<String> =
        workspaceManager.listWorkspaceFilePaths(projectRoot)

    fun createFileOrFolder(project: ProjectEntity, parentDir: String, name: String, isDir: Boolean, onDone: () -> Unit) {
        viewModelScope.launch {
            workspaceManager.createFileOrFolder(parentDir, name, isDir)
                .onSuccess { created ->
                    coordinator.refreshProjectDiffs(project)
                    if (!isDir) openFileInEditor(created.absolutePath)
                    onDone()
                }
                .onFailure { _uiNotice.value = it.message ?: "Failed to create" }
        }
    }

    fun renameWorkspaceEntry(project: ProjectEntity, entryPath: String, newName: String, onDone: () -> Unit) {
        viewModelScope.launch {
            workspaceManager.renameWorkspaceEntry(project.rootPath, entryPath, newName)
                .onSuccess {
                    coordinator.refreshProjectDiffs(project)
                    onDone()
                }
                .onFailure { _uiNotice.value = it.message ?: "Could not rename entry" }
        }
    }

    fun deleteWorkspaceEntry(project: ProjectEntity, entryPath: String, onDone: () -> Unit) {
        viewModelScope.launch {
            workspaceManager.deleteWorkspaceEntry(project.rootPath, entryPath)
                .onSuccess {
                    coordinator.refreshProjectDiffs(project)
                    onDone()
                }
                .onFailure { _uiNotice.value = it.message ?: "Could not delete entry" }
        }
    }

    fun openFileInEditor(filePath: String) {
        viewModelScope.launch {
            val existingIdx = _editorTabs.value.indexOfFirst { it.path == filePath }
            if (existingIdx >= 0) {
                _activeEditorTabIndex.value = existingIdx
                return@launch
            }
            workspaceManager.readFile(filePath).onSuccess { text ->
                val name = filePath.substringAfterLast('/')
                val newTab = EditorTab(path = filePath, name = name, content = text, savedContent = text)
                val updated = _editorTabs.value + newTab
                _editorTabs.value = updated
                _activeEditorTabIndex.value = updated.lastIndex
            }.onFailure {
                _uiNotice.value = it.message ?: "Could not open file"
            }
        }
    }

    fun selectEditorTab(index: Int) {
        if (index in _editorTabs.value.indices) {
            _activeEditorTabIndex.value = index
        }
    }

    fun closeEditorTab(index: Int) {
        val current = _editorTabs.value
        if (index !in current.indices) return
        val updated = current.toMutableList().apply { removeAt(index) }
        _editorTabs.value = updated
        _activeEditorTabIndex.value = (_activeEditorTabIndex.value.coerceAtMost((updated.size - 1).coerceAtLeast(0)))
    }

    fun updateActiveEditorContent(newContent: String) {
        val idx = _activeEditorTabIndex.value
        val current = _editorTabs.value
        if (idx !in current.indices) return
        val updated = current.toMutableList()
        updated[idx] = updated[idx].copy(content = newContent)
        _editorTabs.value = updated
    }

    fun saveActiveEditorTab(project: ProjectEntity?) {
        val idx = _activeEditorTabIndex.value
        val current = _editorTabs.value
        if (idx !in current.indices) return
        val tab = current[idx]
        viewModelScope.launch {
            workspaceManager.writeFile(tab.path, tab.content)
                .onSuccess {
                    val updated = _editorTabs.value.toMutableList()
                    if (idx in updated.indices) {
                        updated[idx] = updated[idx].copy(savedContent = tab.content)
                        _editorTabs.value = updated
                    }
                    project?.let { coordinator.refreshProjectDiffs(it) }
                    _uiNotice.value = "Saved ${tab.name}"
                }
                .onFailure { _uiNotice.value = it.message ?: "Save failed" }
        }
    }

    fun refreshDiffs(project: ProjectEntity) {
        viewModelScope.launch { coordinator.refreshProjectDiffs(project) }
    }

    fun commitWorkspace(project: ProjectEntity, message: String) {
        viewModelScope.launch {
            diffEngine.commitAll(project.rootPath, message)
                .onSuccess {
                    coordinator.refreshProjectDiffs(project)
                    _uiNotice.value = "Committed changes to ${project.defaultBranch}"
                }
                .onFailure { _uiNotice.value = "Commit failed: ${it.message}" }
        }
    }

    fun prepareTerminal(project: ProjectEntity) {
        terminalManager.setWorkingDirectory(project.rootPath)
    }

    fun runTerminalCommand(project: ProjectEntity, command: String) {
        terminalManager.executeCommand(command, project.rootPath)
        viewModelScope.launch { coordinator.refreshProjectDiffs(project) }
    }

    fun stopTerminalProcess() = terminalManager.stopProcess()
    fun clearTerminal() = terminalManager.clear()

    // Settings & Credentials
    fun updateThemeMode(mode: ThemeMode) = viewModelScope.launch { settingsRepo.updateThemeMode(mode) }
    fun updateFontSize(size: Int) = viewModelScope.launch { settingsRepo.updateEditorFontSize(size) }
    fun updateTabSize(size: Int) = viewModelScope.launch { settingsRepo.updateEditorTabSize(size) }
    fun updateWordWrap(enabled: Boolean) = viewModelScope.launch { settingsRepo.updateWordWrap(enabled) }
    fun updateLineNumbers(enabled: Boolean) = viewModelScope.launch { settingsRepo.updateLineNumbers(enabled) }
    fun updateNotificationsEnabled(enabled: Boolean) = viewModelScope.launch { settingsRepo.updateNotificationsEnabled(enabled) }
    fun updateComposerMode(mode: ComposerMode) {
        viewModelScope.launch {
            settingsRepo.updateComposerMode(mode)
            if (mode == ComposerMode.PLAN) {
                agentRuntime.setPlanMode(true)
            } else {
                val policy = when (mode) {
                    ComposerMode.ASK -> ApprovalPolicy.ASK_ALL
                    ComposerMode.AUTO_EDIT -> ApprovalPolicy.ASK_BASH
                    ComposerMode.AUTO -> ApprovalPolicy.AUTO_ALL
                    ComposerMode.PLAN -> ApprovalPolicy.ASK_ALL
                }
                agentRuntime.setApprovalPolicy(policy)
            }
        }
    }

    fun approvePlan() {
        viewModelScope.launch {
            val restoredMode = settingsRepo.approvePlan()
            val policy = when (restoredMode) {
                ComposerMode.ASK -> ApprovalPolicy.ASK_ALL
                ComposerMode.AUTO_EDIT -> ApprovalPolicy.ASK_BASH
                ComposerMode.AUTO -> ApprovalPolicy.AUTO_ALL
                ComposerMode.PLAN -> ApprovalPolicy.ASK_ALL
            }
            agentRuntime.setApprovalPolicy(policy)
        }
    }

    fun updateApprovalPolicy(policy: ApprovalPolicy) {
        viewModelScope.launch {
            settingsRepo.updateApprovalPolicy(policy)
            settingsRepo.updateComposerMode(
                when (policy) {
                    ApprovalPolicy.ASK_ALL -> ComposerMode.ASK
                    ApprovalPolicy.ASK_BASH -> ComposerMode.AUTO_EDIT
                    ApprovalPolicy.AUTO_ALL -> ComposerMode.AUTO
                }
            )
            agentRuntime.setApprovalPolicy(policy)
        }
    }

    fun updateSelectedModel(providerId: String, modelId: String) {
        viewModelScope.launch {
            settingsRepo.updateSelectedModel(providerId, modelId)
            agentRuntime.setModel(providerId, modelId)
        }
    }

    fun saveProviderCredential(credential: ProviderCredential) {
        viewModelScope.launch {
            vault.saveCredential(credential)
            _credentials.value = vault.getAllCredentials()
            agentRuntime.syncSingleCredential(credential)
            _uiNotice.value = "Saved ${credential.providerId} credentials to Keystore"
        }
    }

    fun clearAllCredentials() {
        viewModelScope.launch {
            vault.clearAll()
            _credentials.value = emptyMap()
            _uiNotice.value = "Cleared saved API keys"
        }
    }

    fun removeProviderCredential(providerId: String) {
        viewModelScope.launch {
            val existing = _credentials.value[providerId]
            val removed = existing?.copy(apiKey = "") ?: ProviderCredential(providerId = providerId)
            vault.saveCredential(removed)
            _credentials.value = vault.getAllCredentials()
            agentRuntime.syncSingleCredential(removed)
            _uiNotice.value = "Removed ${providerId} API key"
        }
    }

    fun testProviderConnection(
        credential: ProviderCredential,
        onResult: (Result<List<String>>) -> Unit
    ) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val providerId = credential.providerId
                    val custom = providerId == "openai-compatible"
                    val base = credential.baseUrl.trim().trimEnd('/').ifBlank {
                        when (providerId) {
                            "anthropic" -> "https://api.anthropic.com"
                            "openai" -> "https://api.openai.com"
                            "google" -> "https://generativelanguage.googleapis.com"
                            "openrouter" -> "https://openrouter.ai"
                            "groq" -> "https://api.groq.com/openai"
                            "mistral" -> "https://api.mistral.ai"
                            "xai" -> "https://api.x.ai"
                            "deepseek" -> "https://api.deepseek.com"
                            else -> error("A base URL is required for this provider")
                        }
                    }
                    if (custom && credential.baseUrl.isBlank()) error("Enter a base URL first")
                    if (credential.apiKey.isBlank() && !custom) error("Add an API key before testing this provider")
                    val endpoint = when (providerId) {
                        "anthropic", "openai", "groq", "mistral", "xai", "deepseek" -> "${base}/v1/models".replace("/v1/v1/", "/v1/")
                        "google" -> "${base}/v1beta/models"
                        "openrouter" -> "${base}/api/v1/models"
                        "openai-compatible" -> if (base.endsWith("/models")) base else "${base}/models"
                        else -> error("Unsupported provider")
                    }
                    val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = 12000
                        readTimeout = 12000
                        setRequestProperty("Accept", "application/json")
                        if (credential.apiKey.isNotBlank()) {
                            when (providerId) {
                                "anthropic" -> {
                                    setRequestProperty("x-api-key", credential.apiKey)
                                    setRequestProperty("anthropic-version", "2023-06-01")
                                }
                                "google" -> setRequestProperty("x-goog-api-key", credential.apiKey)
                                else -> setRequestProperty("Authorization", "Bearer ${credential.apiKey}")
                            }
                        }
                    }
                    try {
                        val code = connection.responseCode
                        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                        val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                        if (code !in 200..299) {
                            val message = runCatching {
                                val json = JSONObject(body)
                                json.optJSONObject("error")?.optString("message")
                                    ?.takeIf { it.isNotBlank() }
                                    ?: json.optString("message").takeIf { it.isNotBlank() }
                            }.getOrNull() ?: body.take(500).ifBlank { "HTTP $code" }
                            val safeMessage = if (credential.apiKey.isBlank()) {
                                message
                            } else {
                                message.replace(credential.apiKey, "[hidden]")
                            }
                            error("HTTP $code: $safeMessage")
                        }
                        val root = JSONObject(body)
                        val array = root.optJSONArray("data") ?: root.optJSONArray("models")
                        buildList {
                            if (array != null) for (index in 0 until array.length()) {
                                val item = array.optJSONObject(index) ?: continue
                                val id = item.optString("id").ifBlank { item.optString("name") }
                                    .removePrefix("models/")
                                if (id.isNotBlank()) add(id)
                            }
                        }.distinct()
                    } finally {
                        connection.disconnect()
                    }
                }
            }
            onResult(result)
        }
    }

    // MCP & Skills Marketplace
    fun installMcpServer(serverId: String) {
        viewModelScope.launch {
            marketplaceRepo.installMcpServer(serverId)
                .onSuccess { server ->
                    val toolText = if (server.discoveredTools.isNotEmpty()) {
                        " (${server.discoveredTools.size} tools ready)"
                    } else if (!server.enabled) {
                        " — add credentials to enable"
                    } else ""
                    _uiNotice.value = "${server.name} installed$toolText"
                }
                .onFailure { err ->
                    _uiNotice.value = err.message ?: "MCP install failed"
                }
        }
    }

    fun toggleMcpServer(serverId: String, enabled: Boolean) {
        viewModelScope.launch {
            marketplaceRepo.toggleMcpServer(serverId, enabled)
                .onSuccess { server ->
                    _uiNotice.value = if (server.enabled) {
                        val tools = server.discoveredTools.size
                        if (tools > 0) "${server.name} enabled · $tools tools synced" else "${server.name} enabled"
                    } else {
                        "${server.name} paused"
                    }
                }
                .onFailure { err ->
                    _uiNotice.value = err.message ?: "Could not update MCP server"
                }
        }
    }

    fun testMcpServer(serverId: String) {
        viewModelScope.launch {
            marketplaceRepo.testAndDiscoverMcpServer(serverId)
                .onSuccess { server ->
                    _uiNotice.value = "${server.name}: ${server.discoveredTools.size} tools discovered (${server.lastLatencyMs ?: 0}ms)"
                }
                .onFailure { err ->
                    _uiNotice.value = err.message ?: "MCP connection failed"
                }
        }
    }

    fun updateMcpServerConfig(
        serverId: String,
        url: String,
        transport: McpTransport,
        command: String,
        args: List<String>,
        headers: Map<String, String>,
        enabled: Boolean,
        onComplete: (Result<McpServerConfig>) -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = marketplaceRepo.updateMcpServerConfig(serverId, url, transport, command, args, headers, enabled)
            result.onSuccess { server ->
                _uiNotice.value = "${server.name} saved (${server.discoveredTools.size} tools)"
            }.onFailure { err ->
                _uiNotice.value = err.message ?: "Saved config, but connection check failed"
            }
            onComplete(result)
        }
    }

    fun addCustomMcpServer(
        name: String,
        summary: String,
        transport: McpTransport,
        url: String,
        command: String,
        argsText: String,
        authHeaderName: String,
        authHeaderValue: String,
        onComplete: (Result<McpServerConfig>) -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = marketplaceRepo.addCustomMcpServer(
                name = name,
                summary = summary,
                transport = transport,
                url = url,
                command = command,
                argsText = argsText,
                authHeaderName = authHeaderName,
                authHeaderValue = authHeaderValue
            )
            result.onSuccess { server ->
                _uiNotice.value = "${server.name} added (${server.discoveredTools.size} tools)"
            }.onFailure { err ->
                _uiNotice.value = err.message ?: "Custom MCP check failed"
            }
            onComplete(result)
        }
    }

    fun uninstallMcpServer(serverId: String) {
        viewModelScope.launch {
            marketplaceRepo.uninstallMcpServer(serverId)
            _uiNotice.value = "MCP server removed"
        }
    }

    fun installSkill(skillId: String) {
        viewModelScope.launch {
            marketplaceRepo.installSkill(skillId)
            _uiNotice.value = "Skill installed & active for agent sessions"
        }
    }

    fun toggleSkill(skillId: String, enabled: Boolean) {
        viewModelScope.launch {
            marketplaceRepo.toggleSkill(skillId, enabled)
            _uiNotice.value = if (enabled) "Skill enabled" else "Skill paused"
        }
    }

    fun uninstallSkill(skillId: String) {
        viewModelScope.launch {
            marketplaceRepo.uninstallSkill(skillId)
            _uiNotice.value = "Skill removed"
        }
    }

    fun saveCustomSkill(
        existingId: String?,
        name: String,
        summary: String,
        instructionsBody: String,
        category: MarketplaceCategory = MarketplaceCategory.WORKFLOW,
        onComplete: (Result<SkillItemConfig>) -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = marketplaceRepo.saveCustomSkill(existingId, name, summary, instructionsBody, category)
            result.onSuccess { skill ->
                _uiNotice.value = "${skill.name} saved to agent skills"
            }.onFailure { err ->
                _uiNotice.value = err.message ?: "Could not save skill"
            }
            onComplete(result)
        }
    }

    fun installDiscoveredMcpServer(
        listing: RemoteMcpListing,
        authHeaderName: String,
        authHeaderValue: String,
        trustedByUser: Boolean,
        onComplete: (Result<McpServerConfig>) -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = marketplaceRepo.installDiscoveredMcpServer(
                listing = listing,
                authHeaderName = authHeaderName,
                authHeaderValue = authHeaderValue,
                trustedByUser = trustedByUser
            )
            result.onSuccess { server ->
                _uiNotice.value = "${server.name} connected (${server.discoveredTools.size} tools)"
            }.onFailure { err ->
                _uiNotice.value = err.message ?: "Could not connect MCP server"
            }
            onComplete(result)
        }
    }

    fun clearMcpOAuthState() {
        _mcpOAuthState.value = McpOAuthUiState.Idle
    }

    fun startMcpOAuthForListing(
        listing: RemoteMcpListing,
        customClientId: String,
        trustedByUser: Boolean,
        onOpenBrowser: (String) -> Unit
    ) {
        if (!trustedByUser) {
            _mcpOAuthState.value = McpOAuthUiState.Error(
                targetKey = listing.id,
                message = "Confirm you trust this external server before authorizing."
            )
            return
        }
        startMcpOAuthInternal(
            targetKey = listing.id,
            endpointUrl = listing.endpoint,
            serverName = listing.name,
            listing = listing,
            existingServerId = null,
            customClientId = customClientId,
            onOpenBrowser = onOpenBrowser
        )
    }

    fun startMcpOAuthForServer(
        server: McpServerConfig,
        customClientId: String,
        onOpenBrowser: (String) -> Unit
    ) {
        startMcpOAuthInternal(
            targetKey = server.id,
            endpointUrl = server.url,
            serverName = server.name,
            listing = null,
            existingServerId = server.id,
            customClientId = customClientId,
            onOpenBrowser = onOpenBrowser
        )
    }

    private fun startMcpOAuthInternal(
        targetKey: String,
        endpointUrl: String,
        serverName: String,
        listing: RemoteMcpListing?,
        existingServerId: String?,
        customClientId: String,
        onOpenBrowser: (String) -> Unit
    ) {
        viewModelScope.launch {
            _mcpOAuthState.value = McpOAuthUiState.Discovering(targetKey)
            val result = mcpOAuthClient.prepareAuthorization(
                endpointUrl = endpointUrl,
                serverName = serverName,
                listing = listing,
                existingServerId = existingServerId,
                customClientId = customClientId.ifBlank { null }
            )
            result.onSuccess { start ->
                pendingOAuthSession = start.session
                val host = start.session.metadata.authorizationEndpoint.toHttpUrlOrNull()?.host ?: "browser"
                _mcpOAuthState.value = McpOAuthUiState.AwaitingBrowser(targetKey, host)
                onOpenBrowser(start.authorizationUrl)
            }.onFailure { err ->
                _mcpOAuthState.value = McpOAuthUiState.Error(
                    targetKey = targetKey,
                    message = err.message ?: "Could not start OAuth authorization.",
                    needsClientId = err is McpOAuthClientIdRequiredException
                )
            }
        }
    }

    fun handleMcpOAuthCallback(uriString: String) {
        if (!McpOAuthClient.isOAuthCallbackUri(uriString)) return
        val session = pendingOAuthSession ?: run {
            _uiNotice.value = "OAuth session expired. Please try signing in again."
            return
        }
        val targetKey = session.listing?.id ?: session.existingServerId ?: session.endpoint
        pendingOAuthSession = null

        viewModelScope.launch {
            _mcpOAuthState.value = McpOAuthUiState.Exchanging(targetKey)
            val tokenResult = mcpOAuthClient.exchangeAuthorizationCode(session, uriString)
            tokenResult.onSuccess { token ->
                val authValue = token.toAuthorizationHeaderValue()
                val connectResult = when {
                    session.listing != null -> marketplaceRepo.installDiscoveredMcpServer(
                        listing = session.listing,
                        authHeaderName = "Authorization",
                        authHeaderValue = authValue,
                        trustedByUser = true
                    )
                    session.existingServerId != null -> {
                        val existing = mcpServers.value.firstOrNull { it.id == session.existingServerId }
                        if (existing != null) {
                            val updatedHeaders = existing.headers + ("Authorization" to authValue)
                            marketplaceRepo.updateMcpServerConfig(
                                serverId = existing.id,
                                url = existing.url,
                                transport = existing.transport,
                                command = existing.command,
                                args = existing.args,
                                headers = updatedHeaders,
                                enabled = true
                            )
                        } else {
                            Result.failure(IllegalStateException("MCP server was removed before OAuth completed."))
                        }
                    }
                    else -> Result.failure(IllegalStateException("Missing MCP server target."))
                }
                connectResult.onSuccess { server ->
                    _mcpOAuthState.value = McpOAuthUiState.Idle
                    _uiNotice.value = "${server.name} authorized and connected (${server.discoveredTools.size} tools)"
                }.onFailure { err ->
                    val msg = err.message ?: "Authorized, but could not connect to MCP server."
                    _mcpOAuthState.value = McpOAuthUiState.Error(targetKey, msg)
                    _uiNotice.value = msg
                }
            }.onFailure { err ->
                val msg = err.message ?: "OAuth authorization failed."
                _mcpOAuthState.value = McpOAuthUiState.Error(targetKey, msg)
                _uiNotice.value = msg
            }
        }
    }

    fun installExternalSkill(
        preview: RemoteSkillPreview,
        trustedByUser: Boolean,
        onComplete: (Result<SkillItemConfig>) -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = marketplaceRepo.installExternalSkill(preview, trustedByUser)
            result.onSuccess { skill ->
                _uiNotice.value = "Installed \"${skill.name}\" (disabled by default — enable when ready)"
            }.onFailure { err ->
                _uiNotice.value = err.message ?: "Skill installation failed"
            }
            onComplete(result)
        }
    }

    fun updateExternalSkill(
        skillId: String,
        onComplete: (Result<SkillItemConfig>) -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = marketplaceRepo.updateExternalSkillFromSource(skillId)
            result.onSuccess { skill ->
                _uiNotice.value = "Updated \"${skill.name}\" from source"
            }.onFailure { err ->
                _uiNotice.value = err.message ?: "Could not update skill"
            }
            onComplete(result)
        }
    }

    fun importSkillFromUrl(
        url: String,
        onComplete: (Result<SkillItemConfig>) -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = marketplaceRepo.importSkillFromUrl(url, trustedByUser = true)
            result.onSuccess { skill ->
                _uiNotice.value = "Imported \"${skill.name}\" (disabled by default)"
            }.onFailure { err ->
                _uiNotice.value = err.message ?: "Could not import skill"
            }
            onComplete(result)
        }
    }
}
