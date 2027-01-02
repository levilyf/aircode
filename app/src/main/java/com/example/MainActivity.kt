package com.example

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.background
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.ui.AirCodeViewModel
import com.example.ui.navigation.AirCodeRoute
import com.example.marketplace.MarketplaceTab
import com.example.ui.screens.AgentWorkspaceScreen
import com.example.ui.screens.CodeEditorScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MarketplaceScreen
import com.example.ui.screens.NewTaskScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.ArchivedConversationsScreen
import com.example.ui.screens.ProjectExplorerScreen
import com.example.ui.screens.ProjectsScreen
import com.example.ui.screens.ReviewChangesScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SubagentsScreen
import com.example.ui.screens.TerminalScreen
import com.example.ui.theme.AirCodeTheme
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.LightBackground
import com.example.ui.theme.LocalAirCodeColors
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private var pendingOAuthCallbackUri by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val initialTaskId = intent?.getStringExtra("open_task_id")
        val initialData = intent?.data?.toString()
        if (com.example.marketplace.McpOAuthClient.isOAuthCallbackUri(initialData)) {
            pendingOAuthCallbackUri = initialData
        }

        setContent {
            AirCodeAppRoot(
                initialNotificationTaskId = initialTaskId,
                oauthCallbackUri = pendingOAuthCallbackUri,
                onOAuthCallbackConsumed = { pendingOAuthCallbackUri = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val data = intent.data?.toString()
        if (com.example.marketplace.McpOAuthClient.isOAuthCallbackUri(data)) {
            pendingOAuthCallbackUri = data
        }
    }
}

internal fun launchOAuthCustomTab(context: Context, rawUrl: String, onError: (String) -> Unit) {
    val uri = runCatching { Uri.parse(rawUrl.trim()) }.getOrNull()
    val scheme = uri?.scheme?.lowercase()
    val host = uri?.host?.lowercase().orEmpty()
    val isLoopback = host == "localhost" || host == "127.0.0.1" || host == "::1" || host == "[::1]"
    val hasEmbeddedCreds = !uri?.userInfo.isNullOrEmpty()
    if (uri == null || hasEmbeddedCreds || (scheme != "https" && !(scheme == "http" && isLoopback))) {
        onError("Blocked unsafe OAuth authorization URL. Only https:// URLs are allowed.")
        return
    }
    val customTabsResult = runCatching {
        val intent = CustomTabsIntent.Builder()
            .setShowTitle(true)
            .build()
        intent.launchUrl(context, uri)
    }
    if (customTabsResult.isFailure) {
        runCatching {
            val fallback = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(fallback)
        }.onFailure {
            onError("Could not open Custom Tab or browser for OAuth sign-in.")
        }
    }
}

@Composable
fun AirCodeAppRoot(
    initialNotificationTaskId: String?,
    oauthCallbackUri: String? = null,
    onOAuthCallbackConsumed: () -> Unit = {},
    vm: AirCodeViewModel = viewModel()
) {
    // Keep only app-wide state at the root. Screen-specific flows are collected
    // inside their destination so agent/editor/terminal updates do not invalidate
    // the entire navigation host.
    val settings by vm.settings.collectAsStateWithLifecycle()
    val uiNotice by vm.uiNotice.collectAsStateWithLifecycle()
    val undoArchiveTaskId by vm.undoArchiveTaskId.collectAsStateWithLifecycle()
    val mcpServers by vm.mcpServers.collectAsStateWithLifecycle()
    val skills by vm.skills.collectAsStateWithLifecycle()
    val activeMcpCount = remember(mcpServers) { mcpServers.count { it.installed && it.enabled } }
    val activeSkillCount = remember(skills) { skills.count { it.installed && it.enabled } }
    val marketplaceSummary = remember(activeMcpCount, activeSkillCount) {
        if (activeMcpCount == 0 && activeSkillCount == 0) {
            "Browse MCP servers & skills"
        } else {
            "$activeMcpCount MCP · $activeSkillCount skills active"
        }
    }

    val navController = rememberNavController()
    var snackbarMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(uiNotice) {
        val msg = uiNotice
        if (!msg.isNullOrBlank()) {
            snackbarMessage = msg
            delay(4_500)
            snackbarMessage = null
            vm.clearUiNotice()
        }
    }

    LaunchedEffect(initialNotificationTaskId) {
        if (!initialNotificationTaskId.isNullOrBlank()) {
            navController.navigate(AirCodeRoute.AgentWorkspace(initialNotificationTaskId))
        }
    }

    LaunchedEffect(oauthCallbackUri) {
        val uri = oauthCallbackUri
        if (!uri.isNullOrBlank()) {
            onOAuthCallbackConsumed()
            vm.handleMcpOAuthCallback(uri)
        }
    }

    AirCodeTheme(themeMode = settings.themeMode) {
        val colors = LocalAirCodeColors.current
        val slideDistancePx = (16.dp.value * LocalDensity.current.density).toInt()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(if (colors.isDark) DarkBackground else LightBackground)
        ) {
            NavHost(
                navController = navController,
                startDestination = AirCodeRoute.Home,
                modifier = Modifier.fillMaxSize(),
                enterTransition = {
                    fadeIn(tween(200)) + slideInHorizontally(tween(200)) { slideDistancePx }
                },
                exitTransition = {
                    fadeOut(tween(200)) + slideOutHorizontally(tween(200)) { -slideDistancePx }
                },
                popEnterTransition = {
                    fadeIn(tween(200)) + slideInHorizontally(tween(200)) { -slideDistancePx }
                },
                popExitTransition = {
                    fadeOut(tween(200)) + slideOutHorizontally(tween(200)) { slideDistancePx }
                }
            ) {
                composable<AirCodeRoute.Home> {
                    val projects by vm.projects.collectAsStateWithLifecycle()
                    val filteredTasks by vm.filteredTasks.collectAsStateWithLifecycle()
                    val taskFilter by vm.taskFilter.collectAsStateWithLifecycle()
                    val searchQuery by vm.homeSearchQuery.collectAsStateWithLifecycle()
                    val workspaceFilterId by vm.workspaceFilterProjectId.collectAsStateWithLifecycle()
                    val credentials by vm.credentials.collectAsStateWithLifecycle()
                    val projectLoad by vm.projectsLoadState.collectAsStateWithLifecycle()
                    val taskLoad by vm.tasksLoadState.collectAsStateWithLifecycle()
                    val homeLoadError = projectLoad.error ?: taskLoad.error
                    HomeScreen(
                        tasks = filteredTasks,
                        projects = projects,
                        selectedWorkspaceId = workspaceFilterId,
                        activeFilter = taskFilter,
                        searchQuery = searchQuery,
                        hasAnyCredential = credentials.values.any { it.apiKey.isNotBlank() || it.baseUrl.isNotBlank() },
                        modelLabel = settings.selectedModelId,
                        composerMode = settings.composerMode,
                        onUpdateComposerMode = vm::updateComposerMode,
                        onApprovePlan = vm::approvePlan,
                        onListProjectFiles = vm::listProjectFiles,
                        onImportFile = { project, uri -> vm.importFileToProject(project, uri) },
                        onSelectWorkspaceFilter = vm::setWorkspaceFilter,
                        onSelectFilter = vm::setTaskFilter,
                        onSearchQueryChange = vm::setHomeSearchQuery,
                        onOpenTask = { taskId ->
                            vm.markTaskRead(taskId)
                            navController.navigate(AirCodeRoute.AgentWorkspace(taskId))
                        },
                        onTogglePin = { task -> vm.toggleTaskPinned(task.id, task.isPinned) },
                        onArchiveTask = { task -> vm.archiveTask(task.id) },
                        onDeleteTask = { task -> vm.deleteTask(task.id) },
                        onRenameTask = { task, title -> vm.renameTask(task.id, title) },
                        onOpenNewTask = { prompt ->
                            navController.navigate(
                                AirCodeRoute.NewTask(
                                    initialPrompt = prompt,
                                    projectId = workspaceFilterId
                                )
                            )
                        },
                        onOpenProjects = {
                            navController.navigate(AirCodeRoute.Projects) {
                                launchSingleTop = true
                            }
                        },
                        onOpenProfile = {
                            navController.navigate(AirCodeRoute.Profile) {
                                launchSingleTop = true
                            }
                        },
                        onOpenSettings = {
                            navController.navigate(AirCodeRoute.Settings) {
                                launchSingleTop = true
                            }
                        },
                        isLoading = projectLoad.isLoading || taskLoad.isLoading,
                        loadError = homeLoadError,
                        onRetryLoad = vm::retryHomeData
                    )
                }

                composable<AirCodeRoute.Profile> {
                    ProfileScreen(
                        onBack = { navController.popBackStack() },
                        onOpenSettings = {
                            navController.navigate(AirCodeRoute.Settings) {
                                launchSingleTop = true
                            }
                        },
                        onOpenArchived = {
                            navController.navigate(AirCodeRoute.ArchivedConversations) {
                                launchSingleTop = true
                            }
                        },
                        onOpenMarketplace = {
                            navController.navigate(AirCodeRoute.Marketplace(MarketplaceTab.DISCOVER.routeValue)) {
                                launchSingleTop = true
                            }
                        },
                        marketplaceSummary = marketplaceSummary
                    )
                }

                composable<AirCodeRoute.ArchivedConversations> {
                    val archivedTasks by vm.archivedTasks.collectAsStateWithLifecycle()
                    val projects by vm.projects.collectAsStateWithLifecycle()
                    ArchivedConversationsScreen(
                        tasks = archivedTasks,
                        projects = projects,
                        onBack = { navController.popBackStack() },
                        onUnarchive = { task -> vm.unarchiveTask(task.id) },
                        onOpenTask = { task ->
                            vm.unarchiveTask(task.id)
                            navController.navigate(AirCodeRoute.AgentWorkspace(task.id))
                        }
                    )
                }

                composable<AirCodeRoute.Subagents> { entry ->
                    val route = entry.toRoute<AirCodeRoute.Subagents>()
                    val task by vm.observeTask(route.taskId).collectAsStateWithLifecycle(initialValue = null)
                    SubagentsScreen(
                        taskTitle = task?.title ?: "Conversation",
                        onBack = { navController.popBackStack() }
                    )
                }

                composable<AirCodeRoute.Projects> { entry ->
                    val projects by vm.projects.collectAsStateWithLifecycle()
                    val allTasks by vm.allTasks.collectAsStateWithLifecycle()
                    val workspaceDiffs by vm.workspaceDiffs.collectAsStateWithLifecycle()
                    val cloneInProgress by vm.cloneInProgress.collectAsStateWithLifecycle()
                    val cloneError by vm.cloneError.collectAsStateWithLifecycle()
                    val initialProjectAction by entry.savedStateHandle
                        .getStateFlow<String?>("projects_initial_action", null)
                        .collectAsStateWithLifecycle()
                    ProjectsScreen(
                        projects = projects,
                        tasks = allTasks,
                        activeProjectId = settings.activeProjectId,
                        diffsByProject = workspaceDiffs,
                        cloneInProgress = cloneInProgress,
                        cloneError = cloneError,
                        initialAction = initialProjectAction,
                        onInitialActionHandled = { entry.savedStateHandle["projects_initial_action"] = null },
                        onCreateProject = { name, template ->
                            vm.createProject(name, template) { proj ->
                                navController.navigate(AirCodeRoute.ProjectExplorer(proj.id))
                            }
                        },
                        onCloneRepository = { url, name ->
                            vm.cloneRepository(url, name) { proj ->
                                navController.navigate(AirCodeRoute.ProjectExplorer(proj.id))
                            }
                        },
                        onImportFile = { project, uri -> vm.importFileToProject(project, uri) },
                        onOpenProjectChats = { projectId ->
                            vm.setWorkspaceFilter(projectId)
                            navController.navigate(AirCodeRoute.Home) {
                                popUpTo(AirCodeRoute.Home) { inclusive = false }
                                launchSingleTop = true
                            }
                        },
                        onDeleteProject = vm::deleteProject,
                        onOpenExplorer = { id -> navController.navigate(AirCodeRoute.ProjectExplorer(id)) },
                        onOpenTerminal = { id -> navController.navigate(AirCodeRoute.Terminal(id)) },
                        onOpenReviewChanges = { id -> navController.navigate(AirCodeRoute.ReviewChanges(id)) },
                        onStartTaskInProject = { id ->
                            navController.navigate(AirCodeRoute.NewTask(projectId = id))
                        }
                    )
                }

                composable<AirCodeRoute.Settings> {
                    val credentials by vm.credentials.collectAsStateWithLifecycle()
                    val credentialsError by vm.credentialsDecryptionError.collectAsStateWithLifecycle()
                    val runtimeStatus by vm.runtimeStatus.collectAsStateWithLifecycle()
                    val runtimeStatusMsg by vm.runtimeStatusMessage.collectAsStateWithLifecycle()
                    val runtimeNodeVer by vm.runtimeNodeVersion.collectAsStateWithLifecycle()
                    val availableModels by vm.availableModels.collectAsStateWithLifecycle()
                    val piDiagnostics by vm.piDiagnostics.collectAsStateWithLifecycle()
                    val diagnosticsLoading by vm.diagnosticsLoading.collectAsStateWithLifecycle()
                    val compactionSettings by vm.compactionSettings.collectAsStateWithLifecycle()
                    SettingsScreen(
                        settings = settings,
                        credentials = credentials,
                        runtimeStatus = runtimeStatus,
                        runtimeStatusMessage = runtimeStatusMsg,
                        runtimeNodeVersion = runtimeNodeVer,
                        availableModels = availableModels,
                        onUpdateTheme = vm::updateThemeMode,
                        onUpdateFontSize = vm::updateFontSize,
                        onUpdateTabSize = vm::updateTabSize,
                        onUpdateWordWrap = vm::updateWordWrap,
                        onUpdateLineNumbers = vm::updateLineNumbers,
                        onUpdateNotifications = vm::updateNotificationsEnabled,
                        onUpdateApprovalPolicy = vm::updateApprovalPolicy,
                        onUpdateSelectedModel = vm::updateSelectedModel,
                        onSaveCredential = vm::saveProviderCredential,
                        onRemoveCredential = vm::removeProviderCredential,
                        onTestConnection = vm::testProviderConnection,
                        onInitializeAgentRuntime = vm::initializeAgentRuntime,
                        onOpenMarketplace = {
                            navController.navigate(AirCodeRoute.Marketplace(MarketplaceTab.DISCOVER.routeValue)) {
                                launchSingleTop = true
                            }
                        },
                        marketplaceSummary = marketplaceSummary,
                        credentialsError = credentialsError,
                        onRetryCredentials = vm::retryLoadCredentials,
                        onResetCredentials = vm::clearAllCredentials,
                        piDiagnostics = piDiagnostics,
                        diagnosticsLoading = diagnosticsLoading,
                        compactionSettings = compactionSettings,
                        onStopAgentRuntime = vm::stopAgentRuntime,
                        onRefreshDiagnostics = vm::loadRuntimeDiagnostics,
                        onRefreshCompactionSettings = vm::loadCompactionSettings,
                        onUpdateCompactionSettings = vm::updateCompactionSettings,
                        onSetExtensionEnabled = vm::setExtensionEnabled
                    )
                }

                composable<AirCodeRoute.Marketplace> { entry ->
                    val route = entry.toRoute<AirCodeRoute.Marketplace>()
                    val busyIds by vm.marketplaceBusyIds.collectAsStateWithLifecycle()
                    val oauthState by vm.mcpOAuthState.collectAsStateWithLifecycle()
                    val oauthStatesByTarget by vm.mcpOAuthStatesByTarget.collectAsStateWithLifecycle()
                    val secretsError by vm.marketplaceSecretsError.collectAsStateWithLifecycle()
                    val pendingSkillUpdate by vm.pendingSkillUpdate.collectAsStateWithLifecycle()
                    val context = androidx.compose.ui.platform.LocalContext.current
                    MarketplaceScreen(
                        initialTab = route.initialTab,
                        mcpServers = mcpServers,
                        skills = skills,
                        busyIds = busyIds,
                        oauthState = oauthState,
                        oauthStatesByTarget = oauthStatesByTarget,
                        onConnectOfficialProvider = { provider ->
                            vm.connectOfficialProvider(provider) { url ->
                                launchOAuthCustomTab(context, url) { errMsg ->
                                    vm.showUiNotice(errMsg)
                                }
                            }
                        },
                        onClearOAuthState = { vm.clearMcpOAuthState() },
                        onSubmitOAuthRedirect = vm::submitManualMcpOAuthRedirect,
                        onLogoutMcpOAuth = vm::logoutMcpOAuth,
                        onPreflightMcpOAuth = vm::preflightMcpOAuth,
                        onStartOAuthForListing = { listing, clientId, clientSecret, trusted, preferDeviceFlow, useLoopback, scope ->
                            vm.startMcpOAuthForListing(
                                listing = listing,
                                customClientId = clientId,
                                trustedByUser = trusted,
                                customClientSecret = clientSecret,
                                preferDeviceFlow = preferDeviceFlow,
                                useLoopbackRedirect = false,
                                customScope = scope
                            ) { url ->
                                launchOAuthCustomTab(context, url) { errMsg ->
                                    vm.showUiNotice(errMsg)
                                }
                            }
                        },
                        onStartOAuthForServer = { server, clientId, clientSecret, preferDeviceFlow, useLoopback, scope ->
                            vm.startMcpOAuthForServer(
                                server = server,
                                customClientId = clientId,
                                customClientSecret = clientSecret,
                                preferDeviceFlow = preferDeviceFlow,
                                useLoopbackRedirect = false,
                                customScope = scope
                            ) { url ->
                                launchOAuthCustomTab(context, url) { errMsg ->
                                    vm.showUiNotice(errMsg)
                                }
                            }
                        },
                        onBack = { navController.popBackStack() },
                        onInstallMcp = vm::installMcpServer,
                        onInstallDiscoveredMcp = vm::installDiscoveredMcpServer,
                        onToggleMcp = vm::toggleMcpServer,
                        onTestMcp = vm::testMcpServer,
                        onUpdateMcpConfig = vm::updateMcpServerConfig,
                        onAddCustomMcp = { name, summary, transport, url, command, argsText, authName, authVal, extraHeaders, extraEnv, onComplete ->
                            vm.addCustomMcpServer(
                                name = name,
                                summary = summary,
                                transport = transport,
                                url = url,
                                command = command,
                                argsText = argsText,
                                authHeaderName = authName,
                                authHeaderValue = authVal,
                                extraHeaders = extraHeaders,
                                extraEnv = extraEnv,
                                onComplete = onComplete
                            )
                        },
                        onUninstallMcp = vm::uninstallMcpServer,
                        onInstallSkill = vm::installSkill,
                        onInstallExternalSkill = vm::installExternalSkill,
                        onUpdateSkill = vm::requestSkillUpdatePreview,
                        secretsError = secretsError,
                        onRetrySecrets = vm::retryMarketplaceSecrets,
                        onResetSecrets = vm::resetMarketplaceSecrets,
                        pendingSkillUpdate = pendingSkillUpdate,
                        onApproveSkillUpdate = { vm.resolvePendingSkillUpdate(approved = true) },
                        onDeclineSkillUpdate = { vm.resolvePendingSkillUpdate(approved = false) },
                        onToggleSkill = vm::toggleSkill,
                        onUninstallSkill = vm::uninstallSkill,
                        onSaveCustomSkill = { existingId, name, summary, body, onComplete ->
                            vm.saveCustomSkill(
                                existingId = existingId,
                                name = name,
                                summary = summary,
                                instructionsBody = body,
                                onComplete = onComplete
                            )
                        },
                        onImportSkillFromUrl = vm::importSkillFromUrl
                    )
                }

                composable<AirCodeRoute.NewTask> { entry ->
                    val projects by vm.projects.collectAsStateWithLifecycle()
                    val credentials by vm.credentials.collectAsStateWithLifecycle()
                    val availableModels by vm.availableModels.collectAsStateWithLifecycle()
                    val projectLoad by vm.projectsLoadState.collectAsStateWithLifecycle()
                    val credentialLoad by vm.credentialsLoadState.collectAsStateWithLifecycle()
                    val entryLoadError = projectLoad.error ?: credentialLoad.error
                    val route = entry.toRoute<AirCodeRoute.NewTask>()
                    NewTaskScreen(
                        initialPrompt = route.initialPrompt,
                        initialProjectId = route.projectId,
                        projects = projects,
                        selectedProviderId = settings.selectedProviderId,
                        selectedModelId = settings.selectedModelId,
                        availableModels = availableModels,
                        credentials = credentials,
                        composerMode = settings.composerMode,
                        onUpdateComposerMode = vm::updateComposerMode,
                        onApprovePlan = vm::approvePlan,
                        onListProjectFiles = vm::listProjectFiles,
                        onOpenModelSettings = { navController.navigate(AirCodeRoute.Settings) { launchSingleTop = true } },
                        onSelectModel = vm::updateSelectedModel,
                        onImportAttachment = { proj, uri -> vm.importFileToProject(proj, uri) },
                        onDecodeImage = { uri, prov, mod -> vm.decodeImageAttachment(uri, prov, mod) },
                        onImageError = vm::showUiNotice,
                        onCreateWorkspaceShortcut = { action ->
                            navController.navigate(AirCodeRoute.Projects) {
                                popUpTo(AirCodeRoute.Home)
                            }
                            navController.currentBackStackEntry?.savedStateHandle?.set("projects_initial_action", action)
                        },
                        onStartTask = { projectId, prompt, providerId, modelId, images ->
                            vm.startNewTask(projectId, prompt, providerId, modelId, images) { taskId ->
                                navController.navigate(AirCodeRoute.AgentWorkspace(taskId)) {
                                    popUpTo(AirCodeRoute.Home)
                                }
                            }
                        },
                        onClose = { navController.popBackStack() },
                        dataLoading = projectLoad.isLoading || credentialLoad.isLoading,
                        dataError = entryLoadError,
                        onRetryData = vm::retryAgentEntryData
                    )
                }

                composable<AirCodeRoute.AgentWorkspace> { entry ->
                    val pendingApproval by vm.pendingApproval.collectAsStateWithLifecycle()
                    val activeExtensionPrompt by vm.activeExtensionPrompt.collectAsStateWithLifecycle()
                    val extensionUiState by vm.extensionUiState.collectAsStateWithLifecycle()
                    val thinkingState by vm.thinkingState.collectAsStateWithLifecycle()
                    val runtimeCommands by vm.runtimeCommands.collectAsStateWithLifecycle()
                    val runtimeShortcuts by vm.runtimeShortcuts.collectAsStateWithLifecycle()
                    val taskUsageTotals by vm.taskUsageTotals.collectAsStateWithLifecycle()
                    val lastTurnUsageMap by vm.lastTurnUsage.collectAsStateWithLifecycle()
                    val sessionTreeNodes by vm.sessionTreeNodes.collectAsStateWithLifecycle()
                    val availableModels by vm.availableModels.collectAsStateWithLifecycle()
                    val credentials by vm.credentials.collectAsStateWithLifecycle()
                    val workspaceDiffs by vm.workspaceDiffs.collectAsStateWithLifecycle()
                    val route = entry.toRoute<AirCodeRoute.AgentWorkspace>()
                    val task by vm.observeTask(route.taskId).collectAsStateWithLifecycle(initialValue = null)
                    val timeline by vm.observeTimeline(route.taskId).collectAsStateWithLifecycle(initialValue = emptyList())
                    val projectId = task?.projectId
                    val project by (if (projectId != null) vm.observeProject(projectId) else kotlinx.coroutines.flow.flowOf(null)).collectAsStateWithLifecycle(initialValue = null)
                    LaunchedEffect(project?.id) {
                        project?.let { vm.refreshDiffs(it) }
                    }
                    AgentWorkspaceScreen(
                        task = task,
                        project = project,
                        timeline = timeline,
                        pendingApproval = pendingApproval?.takeIf { it.taskId == route.taskId },
                        activeExtensionPrompt = activeExtensionPrompt,
                        extensionUiState = extensionUiState,
                        thinkingState = thinkingState,
                        runtimeCommands = runtimeCommands,
                        runtimeShortcuts = runtimeShortcuts,
                        editorBridgeUpdates = vm.editorBridgeUpdates,
                        taskUsage = taskUsageTotals[route.taskId],
                        lastTurnUsage = lastTurnUsageMap[route.taskId],
                        sessionTreeNodes = sessionTreeNodes,
                        composerMode = settings.composerMode,
                        diffReport = project?.let { workspaceDiffs[it.id] },
                        onBack = { navController.popBackStack() },
                        onSendFollowUp = { msg, imgs -> vm.sendFollowUp(route.taskId, msg, imgs) },
                        onQueueFollowUp = { msg, imgs -> vm.queueFollowUp(route.taskId, msg, imgs) },
                        onUpdateComposerMode = vm::updateComposerMode,
                        onApprovePlan = vm::approvePlan,
                        onAttachmentError = vm::showUiNotice,
                        onStopRun = { vm.stopTask(route.taskId) },
                        onApprove = vm::respondToApproval,
                        onRespondExtensionPrompt = vm::respondToExtensionPrompt,
                        onSelectThinkingLevel = { lvl -> vm.setThinkingLevel(route.taskId, lvl) },
                        onCycleThinkingLevel = { vm.cycleThinkingLevel(route.taskId) },
                        onCycleModel = { vm.cycleModel(route.taskId) },
                        onCompactSession = { vm.compactSession(route.taskId) },
                        onCompactWithInstructions = { instructions -> vm.compactSession(route.taskId, instructions) },
                        onSyncEditorState = vm::syncEditorState,
                        onTriggerShortcut = vm::triggerShortcut,
                        onLoadSessionTree = { vm.loadSessionTree(route.taskId) },
                        onNavigateSessionTree = { targetId -> vm.navigateSessionTree(route.taskId, targetId) },
                        onForkSession = { leafId ->
                            vm.forkSession(route.taskId, leafId) { forkedId ->
                                navController.navigate(AirCodeRoute.AgentWorkspace(forkedId))
                            }
                        },
                        onExportSession = { onExported -> vm.exportSession(route.taskId, onExported) },
                        onImportSession = { proj, uri ->
                            vm.importSessionFromUri(proj, uri) { importedId ->
                                navController.navigate(AirCodeRoute.AgentWorkspace(importedId))
                            }
                        },
                        onReloadResources = vm::reloadAgentResources,
                        onDecodeImage = { uri, prov, mod -> vm.decodeImageAttachment(uri, prov, mod) },
                        onOpenReviewChanges = { pid -> navController.navigate(AirCodeRoute.ReviewChanges(pid, route.taskId)) },
                        onOpenExplorer = { pid -> navController.navigate(AirCodeRoute.ProjectExplorer(pid)) },
                        onOpenEditor = { pid -> navController.navigate(AirCodeRoute.CodeEditor(pid)) },
                        onOpenTerminal = { pid -> navController.navigate(AirCodeRoute.Terminal(pid)) },
                        onTogglePin = { task?.let { vm.toggleTaskPinned(it.id, it.isPinned) } },
                        onRenameTask = { title -> vm.renameTask(route.taskId, title) },
                        onArchiveTask = {
                            vm.archiveTask(route.taskId)
                            navController.popBackStack()
                        },
                        onDeleteTask = {
                            vm.deleteTask(route.taskId)
                            navController.popBackStack()
                        },
                        onOpenSubagents = { navController.navigate(AirCodeRoute.Subagents(route.taskId)) },
                        onOpenMarketplace = {
                            navController.navigate(AirCodeRoute.Marketplace(MarketplaceTab.DISCOVER.routeValue)) {
                                launchSingleTop = true
                            }
                        },
                        onListProjectFiles = vm::listProjectFiles,
                        selectedProviderId = settings.selectedProviderId,
                        selectedModelId = settings.selectedModelId,
                        availableModels = availableModels,
                        credentials = credentials,
                        onSelectModel = vm::updateSelectedModel,
                        onOpenModelSettings = { navController.navigate(AirCodeRoute.Settings) { launchSingleTop = true } },
                        onStartNewConversation = { navController.navigate(AirCodeRoute.NewTask(projectId = project?.id)) }
                    )
                }

                composable<AirCodeRoute.ProjectExplorer> { entry ->
                    val workspaceDiffs by vm.workspaceDiffs.collectAsStateWithLifecycle()
                    val route = entry.toRoute<AirCodeRoute.ProjectExplorer>()
                    val project by vm.observeProject(route.projectId).collectAsStateWithLifecycle(initialValue = null)
                    LaunchedEffect(project?.id) {
                        project?.let { vm.refreshDiffs(it) }
                    }
                    ProjectExplorerScreen(
                        project = project,
                        diffReport = workspaceDiffs[route.projectId],
                        onListDirectory = { root, dir, depth, statusMap ->
                            vm.listDirectory(root, dir, depth, statusMap)
                        },
                        onSearchFiles = vm::searchFiles,
                        onCreateEntry = vm::createFileOrFolder,
                        onRenameEntry = vm::renameWorkspaceEntry,
                        onDeleteEntry = vm::deleteWorkspaceEntry,
                        onImportFile = vm::importFileToProject,
                        onOpenFile = { filePath ->
                            vm.openFileInEditor(filePath)
                            navController.navigate(AirCodeRoute.CodeEditor(route.projectId, filePath))
                        },
                        onOpenTerminal = { navController.navigate(AirCodeRoute.Terminal(route.projectId)) },
                        onOpenReviewChanges = { navController.navigate(AirCodeRoute.ReviewChanges(route.projectId)) },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable<AirCodeRoute.CodeEditor> { entry ->
                    val editorTabs by vm.editorTabs.collectAsStateWithLifecycle()
                    val activeEditorTabIndex by vm.activeEditorTabIndex.collectAsStateWithLifecycle()
                    val allTasks by vm.allTasks.collectAsStateWithLifecycle()
                    val route = entry.toRoute<AirCodeRoute.CodeEditor>()
                    val project by vm.observeProject(route.projectId).collectAsStateWithLifecycle(initialValue = null)
                    LaunchedEffect(route.initialFilePath) {
                        route.initialFilePath?.let { vm.openFileInEditor(it) }
                    }
                    CodeEditorScreen(
                        tabs = editorTabs,
                        activeTabIndex = activeEditorTabIndex,
                        settings = settings,
                        onSelectTab = vm::selectEditorTab,
                        onCloseTab = vm::closeEditorTab,
                        onUpdateContent = vm::updateActiveEditorContent,
                        onSaveActiveTab = { vm.saveActiveEditorTab(project) },
                        onOpenExplorer = { navController.navigate(AirCodeRoute.ProjectExplorer(route.projectId)) },
                        onOpenTerminal = { navController.navigate(AirCodeRoute.Terminal(route.projectId)) },
                        onOpenAgent = {
                            val latestTask = allTasks.firstOrNull { it.projectId == route.projectId }
                            if (latestTask != null) {
                                navController.navigate(AirCodeRoute.AgentWorkspace(latestTask.id))
                            } else {
                                navController.navigate(AirCodeRoute.NewTask(projectId = route.projectId))
                            }
                        },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable<AirCodeRoute.Terminal> { entry ->
                    val terminalState by vm.terminalState.collectAsStateWithLifecycle()
                    val route = entry.toRoute<AirCodeRoute.Terminal>()
                    val project by vm.observeProject(route.projectId).collectAsStateWithLifecycle(initialValue = null)
                    LaunchedEffect(project?.id) {
                        project?.let { vm.prepareTerminal(it) }
                    }
                    TerminalScreen(
                        project = project,
                        terminalState = terminalState,
                        onExecuteCommand = { cmd ->
                            project?.let { vm.runTerminalCommand(it, cmd) }
                        },
                        onStopProcess = vm::stopTerminalProcess,
                        onClear = vm::clearTerminal,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable<AirCodeRoute.ReviewChanges> { entry ->
                    val workspaceDiffs by vm.workspaceDiffs.collectAsStateWithLifecycle()
                    val route = entry.toRoute<AirCodeRoute.ReviewChanges>()
                    val project by vm.observeProject(route.projectId).collectAsStateWithLifecycle(initialValue = null)
                    LaunchedEffect(project?.id) {
                        project?.let { vm.refreshDiffs(it) }
                    }
                    ReviewChangesScreen(
                        project = project,
                        taskId = route.taskId,
                        diffReport = workspaceDiffs[route.projectId],
                        onRefresh = { project?.let { vm.refreshDiffs(it) } },
                        onViewFile = { filePath ->
                            vm.openFileInEditor(filePath)
                            navController.navigate(AirCodeRoute.CodeEditor(route.projectId, filePath))
                        },
                        onCommit = { message -> project?.let { vm.commitWorkspace(it, message) } },
                        onBack = { navController.popBackStack() }
                    )
                }
            }
            snackbarMessage?.let { message ->
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.raisedSurface)
                        .border(1.dp, colors.hairlineBorder, RoundedCornerShape(16.dp))
                        .semantics { liveRegion = LiveRegionMode.Polite }
                        .padding(start = 16.dp, end = if (undoArchiveTaskId != null) 8.dp else 16.dp, top = 4.dp, bottom = 4.dp)
                ) {
                    androidx.compose.foundation.layout.Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BasicText(
                            text = message,
                            modifier = Modifier.weight(1f).padding(vertical = 8.dp),
                            style = TextStyle(
                                color = colors.textPrimary,
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                fontWeight = FontWeight.Medium
                            )
                        )
                        if (undoArchiveTaskId != null) {
                            Box(
                                modifier = Modifier
                                    .padding(start = 8.dp)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(role = Role.Button) {
                                        vm.undoArchiveTask()
                                        snackbarMessage = null
                                    }
                                    .padding(horizontal = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                BasicText(
                                    text = "Undo",
                                    style = TextStyle(
                                        color = colors.accentBlue,
                                        fontSize = 14.sp,
                                        lineHeight = 20.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
