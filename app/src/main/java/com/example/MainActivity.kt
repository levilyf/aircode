package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.ui.AirCodeViewModel
import com.example.ui.components.FloatingTabBar
import com.example.ui.components.TopTab
import com.example.ui.navigation.AirCodeRoute
import com.example.ui.screens.AgentWorkspaceScreen
import com.example.ui.screens.AgentsScreen
import com.example.ui.screens.CodeEditorScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.NewTaskScreen
import com.example.ui.screens.ProjectExplorerScreen
import com.example.ui.screens.ProjectsScreen
import com.example.ui.screens.ReviewChangesScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TerminalScreen
import com.example.ui.theme.AirCodeTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val initialTaskId = intent?.getStringExtra("open_task_id")

        setContent {
            AirCodeAppRoot(initialNotificationTaskId = initialTaskId)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }
}

@Composable
fun AirCodeAppRoot(
    initialNotificationTaskId: String?,
    vm: AirCodeViewModel = viewModel()
) {
    // Keep only app-wide state at the root. Screen-specific flows are collected
    // inside their destination so agent/editor/terminal updates do not invalidate
    // the entire navigation host.
    val settings by vm.settings.collectAsStateWithLifecycle()
    val uiNotice by vm.uiNotice.collectAsStateWithLifecycle()

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRouteName = backStackEntry?.destination?.route.orEmpty()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiNotice) {
        val msg = uiNotice
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            vm.clearUiNotice()
        }
    }

    LaunchedEffect(initialNotificationTaskId) {
        if (!initialNotificationTaskId.isNullOrBlank()) {
            navController.navigate(AirCodeRoute.AgentWorkspace(initialNotificationTaskId))
        }
    }

    val topTab: TopTab? = when {
        currentRouteName.contains("Home") -> TopTab.HOME
        currentRouteName.contains("Projects") && !currentRouteName.contains("ProjectExplorer") -> TopTab.PROJECTS
        currentRouteName.contains("Agents") -> TopTab.AGENTS
        currentRouteName.contains("Settings") -> TopTab.SETTINGS
        else -> null
    }

    AirCodeTheme(themeMode = settings.themeMode) {
        Scaffold(
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .navigationBarsPadding()
                        .padding(bottom = if (topTab != null) 64.dp else 12.dp)
                )
            }
        ) { _ ->
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val expandedNavigation = maxWidth >= 600.dp
                if (expandedNavigation) {
                    NavigationRail(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .fillMaxHeight(),
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        TopTab.entries.forEach { tab ->
                            NavigationRailItem(
                                selected = topTab == tab,
                                onClick = {
                                    val destination = when (tab) {
                                        TopTab.HOME -> AirCodeRoute.Home
                                        TopTab.PROJECTS -> AirCodeRoute.Projects
                                        TopTab.AGENTS -> AirCodeRoute.Agents
                                        TopTab.SETTINGS -> AirCodeRoute.Settings
                                    }
                                    navController.navigate(destination) {
                                        popUpTo(AirCodeRoute.Home) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (topTab == tab) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { androidx.compose.material3.Text(tab.label) },
                                alwaysShowLabel = true
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = if (expandedNavigation) 80.dp else 0.dp)
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = AirCodeRoute.Home,
                        modifier = Modifier.fillMaxSize()
                    ) {
                    composable<AirCodeRoute.Home> {
                        val projects by vm.projects.collectAsStateWithLifecycle()
                        val filteredTasks by vm.filteredTasks.collectAsStateWithLifecycle()
                        val taskFilter by vm.taskFilter.collectAsStateWithLifecycle()
                        val searchQuery by vm.homeSearchQuery.collectAsStateWithLifecycle()
                        val workspaceFilterId by vm.workspaceFilterProjectId.collectAsStateWithLifecycle()
                        val credentials by vm.credentials.collectAsStateWithLifecycle()
                        HomeScreen(
                            tasks = filteredTasks,
                            projects = projects,
                            selectedWorkspaceId = workspaceFilterId,
                            activeFilter = taskFilter,
                            searchQuery = searchQuery,
                            hasAnyCredential = credentials.values.any { it.apiKey.isNotBlank() || it.baseUrl.isNotBlank() },
                            onSelectWorkspaceFilter = vm::setWorkspaceFilter,
                            onSelectFilter = vm::setTaskFilter,
                            onSearchQueryChange = vm::setHomeSearchQuery,
                            onOpenTask = { taskId ->
                                vm.markTaskRead(taskId)
                                navController.navigate(AirCodeRoute.AgentWorkspace(taskId))
                            },
                            onTogglePin = { task -> vm.toggleTaskPinned(task.id, task.isPinned) },
                            onOpenNewTask = { prompt ->
                                navController.navigate(
                                    AirCodeRoute.NewTask(
                                        initialPrompt = prompt,
                                        projectId = workspaceFilterId ?: settings.activeProjectId
                                    )
                                )
                            },
                            onOpenProjects = {
                                navController.navigate(AirCodeRoute.Projects) {
                                    launchSingleTop = true
                                }
                            },
                            onOpenSettings = {
                                navController.navigate(AirCodeRoute.Settings) {
                                    launchSingleTop = true
                                }
                            }
                        )
                    }

                    composable<AirCodeRoute.Projects> {
                        val projects by vm.projects.collectAsStateWithLifecycle()
                        val workspaceDiffs by vm.workspaceDiffs.collectAsStateWithLifecycle()
                        ProjectsScreen(
                            projects = projects,
                            activeProjectId = settings.activeProjectId,
                            diffsByProject = workspaceDiffs,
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
                            onDeleteProject = vm::deleteProject,
                            onOpenExplorer = { id -> navController.navigate(AirCodeRoute.ProjectExplorer(id)) },
                            onOpenTerminal = { id -> navController.navigate(AirCodeRoute.Terminal(id)) },
                            onOpenReviewChanges = { id -> navController.navigate(AirCodeRoute.ReviewChanges(id)) },
                            onStartTaskInProject = { id ->
                                navController.navigate(AirCodeRoute.NewTask(projectId = id))
                            }
                        )
                    }

                    composable<AirCodeRoute.Agents> {
                        val allTasks by vm.allTasks.collectAsStateWithLifecycle()
                        val projects by vm.projects.collectAsStateWithLifecycle()
                        val pendingApproval by vm.pendingApproval.collectAsStateWithLifecycle()
                        AgentsScreen(
                            tasks = allTasks,
                            projects = projects,
                            pendingApproval = pendingApproval,
                            onOpenTask = { id ->
                                vm.markTaskRead(id)
                                navController.navigate(AirCodeRoute.AgentWorkspace(id))
                            },
                            onStopTask = vm::stopTask,
                            onApprove = vm::respondToApproval
                        )
                    }

                    composable<AirCodeRoute.Settings> {
                        val credentials by vm.credentials.collectAsStateWithLifecycle()
                        val runtimeStatus by vm.runtimeStatus.collectAsStateWithLifecycle()
                        val runtimeStatusMsg by vm.runtimeStatusMessage.collectAsStateWithLifecycle()
                        val runtimeNodeVer by vm.runtimeNodeVersion.collectAsStateWithLifecycle()
                        val availableModels by vm.availableModels.collectAsStateWithLifecycle()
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
                            onClearCredentials = vm::clearAllCredentials,
                            onInitializeAgentRuntime = vm::initializeAgentRuntime
                        )
                    }

                    composable<AirCodeRoute.NewTask> { entry ->
                        val projects by vm.projects.collectAsStateWithLifecycle()
                        val route = entry.toRoute<AirCodeRoute.NewTask>()
                        NewTaskScreen(
                            initialPrompt = route.initialPrompt,
                            initialProjectId = route.projectId,
                            projects = projects,
                            selectedProviderId = settings.selectedProviderId,
                            selectedModelId = settings.selectedModelId,
                            onSelectModel = vm::updateSelectedModel,
                            onImportAttachment = { proj, uri -> vm.importFileToProject(proj, uri) },
                            onCreateWorkspaceShortcut = {
                                navController.navigate(AirCodeRoute.Projects) {
                                    popUpTo(AirCodeRoute.Home)
                                }
                            },
                            onStartTask = { projectId, prompt, providerId, modelId ->
                                vm.startNewTask(projectId, prompt, providerId, modelId) { taskId ->
                                    navController.navigate(AirCodeRoute.AgentWorkspace(taskId)) {
                                        popUpTo(AirCodeRoute.Home)
                                    }
                                }
                            },
                            onClose = { navController.popBackStack() }
                        )
                    }

                    composable<AirCodeRoute.AgentWorkspace> { entry ->
                        val projects by vm.projects.collectAsStateWithLifecycle()
                        val pendingApproval by vm.pendingApproval.collectAsStateWithLifecycle()
                        val workspaceDiffs by vm.workspaceDiffs.collectAsStateWithLifecycle()
                        val route = entry.toRoute<AirCodeRoute.AgentWorkspace>()
                        val task by vm.observeTask(route.taskId).collectAsStateWithLifecycle(initialValue = null)
                        val timeline by vm.observeTimeline(route.taskId).collectAsStateWithLifecycle(initialValue = emptyList())
                        val project = remember(projects, task?.projectId) {
                            projects.firstOrNull { it.id == task?.projectId }
                        }
                        LaunchedEffect(project?.id) {
                            project?.let { vm.refreshDiffs(it) }
                        }
                        AgentWorkspaceScreen(
                            task = task,
                            project = project,
                            timeline = timeline,
                            pendingApproval = pendingApproval,
                            diffReport = project?.let { workspaceDiffs[it.id] },
                            onBack = { navController.popBackStack() },
                            onSendFollowUp = { msg -> vm.sendFollowUp(route.taskId, msg) },
                            onStopRun = { vm.stopTask(route.taskId) },
                            onApprove = vm::respondToApproval,
                            onOpenReviewChanges = { pid -> navController.navigate(AirCodeRoute.ReviewChanges(pid)) },
                            onOpenExplorer = { pid -> navController.navigate(AirCodeRoute.ProjectExplorer(pid)) },
                            onOpenEditor = { pid -> navController.navigate(AirCodeRoute.CodeEditor(pid)) },
                            onOpenTerminal = { pid -> navController.navigate(AirCodeRoute.Terminal(pid)) },
                            onTogglePin = { task?.let { vm.toggleTaskPinned(it.id, it.isPinned) } }
                        )
                    }

                    composable<AirCodeRoute.ProjectExplorer> { entry ->
                        val projects by vm.projects.collectAsStateWithLifecycle()
                        val workspaceDiffs by vm.workspaceDiffs.collectAsStateWithLifecycle()
                        val route = entry.toRoute<AirCodeRoute.ProjectExplorer>()
                        val project = remember(projects, route.projectId) {
                            projects.firstOrNull { it.id == route.projectId }
                        }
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
                        val projects by vm.projects.collectAsStateWithLifecycle()
                        val editorTabs by vm.editorTabs.collectAsStateWithLifecycle()
                        val activeEditorTabIndex by vm.activeEditorTabIndex.collectAsStateWithLifecycle()
                        val allTasks by vm.allTasks.collectAsStateWithLifecycle()
                        val route = entry.toRoute<AirCodeRoute.CodeEditor>()
                        val project = remember(projects, route.projectId) {
                            projects.firstOrNull { it.id == route.projectId }
                        }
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
                        val projects by vm.projects.collectAsStateWithLifecycle()
                        val terminalState by vm.terminalState.collectAsStateWithLifecycle()
                        val route = entry.toRoute<AirCodeRoute.Terminal>()
                        val project = remember(projects, route.projectId) {
                            projects.firstOrNull { it.id == route.projectId }
                        }
                        LaunchedEffect(project?.id) {
                            project?.let { vm.prepareTerminal(it) }
                        }
                        TerminalScreen(
                            project = project,
                            terminalState = terminalState,
                            onExecuteCommand = { cmd ->
                                if (project != null) vm.runTerminalCommand(project, cmd)
                            },
                            onStopProcess = vm::stopTerminalProcess,
                            onClear = vm::clearTerminal,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable<AirCodeRoute.ReviewChanges> { entry ->
                        val projects by vm.projects.collectAsStateWithLifecycle()
                        val workspaceDiffs by vm.workspaceDiffs.collectAsStateWithLifecycle()
                        val route = entry.toRoute<AirCodeRoute.ReviewChanges>()
                        val project = remember(projects, route.projectId) {
                            projects.firstOrNull { it.id == route.projectId }
                        }
                        LaunchedEffect(project?.id) {
                            project?.let { vm.refreshDiffs(it) }
                        }
                        ReviewChangesScreen(
                            project = project,
                            diffReport = workspaceDiffs[route.projectId],
                            onRefresh = { project?.let { vm.refreshDiffs(it) } },
                            onCommitAll = { msg -> project?.let { vm.commitWorkspace(it, msg) } },
                            onViewFile = { filePath ->
                                vm.openFileInEditor(filePath)
                                navController.navigate(AirCodeRoute.CodeEditor(route.projectId, filePath))
                            },
                            onBack = { navController.popBackStack() }
                        )
                    }
                }

                // Compact phones use the floating tab bar; expanded Android layouts use a navigation rail.
                if (topTab != null && !expandedNavigation) {
                    val allTasks by vm.allTasks.collectAsStateWithLifecycle()
                    val activeAgentCount = allTasks.count {
                        it.status == com.example.data.local.TaskStatus.RUNNING ||
                            it.status == com.example.data.local.TaskStatus.WAITING_APPROVAL
                    }
                    FloatingTabBar(
                        selectedTab = topTab,
                        waitingOrRunningCount = activeAgentCount,
                        onSelectTab = { target ->
                            val destination = when (target) {
                                TopTab.HOME -> AirCodeRoute.Home
                                TopTab.PROJECTS -> AirCodeRoute.Projects
                                TopTab.AGENTS -> AirCodeRoute.Agents
                                TopTab.SETTINGS -> AirCodeRoute.Settings
                            }
                            navController.navigate(destination) {
                                popUpTo(AirCodeRoute.Home) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }
                }
            }
        }
    }
}
