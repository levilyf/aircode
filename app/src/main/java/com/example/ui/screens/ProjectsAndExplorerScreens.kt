package com.example.ui.screens

import com.example.ui.components.AirText
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.CompareArrows
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.NoteAdd
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.ProjectEntity
import com.example.data.local.AgentTaskEntity
import com.example.ui.components.formatRelativeTime
import com.example.ui.components.AirButton
import com.example.ui.components.AirButtonStyle
import com.example.ui.components.AirIconButton
import com.example.ui.components.AirDivider
import com.example.ui.components.AirSurface
import com.example.ui.components.rememberReducedMotion
import com.example.ui.theme.CodeFontFamily
import com.example.ui.theme.LocalAirCodeColors
import com.example.workspace.FileTreeNode
import com.example.workspace.ProjectTemplate
import com.example.workspace.SearchMatch
import com.example.workspace.WorkspaceDiffReport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch


private object ProjectsTypography {
    val headlineMedium = TextStyle(fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold)
    val titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold)
    val titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold)
    val bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp)
    val bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp)
    val labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium)
    val labelSmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium)
}

@Composable
private fun AirIcon(
    imageVector: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = Color.Unspecified
) {
    Image(
        painter = rememberVectorPainter(imageVector),
        contentDescription = contentDescription,
        modifier = modifier,
        colorFilter = if (tint == Color.Unspecified) null else ColorFilter.tint(tint)
    )
}

@Composable
private fun ProjectSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(12.dp),
    color: Color = Color.Transparent,
    border: BorderStroke? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(color)
            .then(if (border != null) Modifier.border(border, shape) else Modifier)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
    ) {
        content()
    }
}

@Composable
private fun ProjectField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    label: String? = null
) {
    val ext = LocalAirCodeColors.current
    Column(modifier = modifier) {
        if (label != null) {
            AirText(label, style = ProjectsTypography.labelSmall, color = ext.textSecondary)
            Spacer(Modifier.height(6.dp))
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(ext.insetSurface)
                .border(1.dp, ext.hairlineBorder, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 12.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            if (value.isEmpty()) AirText(placeholder, color = ext.textSecondary)
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(fontSize = 14.sp, color = ext.textPrimary),
                cursorBrush = SolidColor(ext.accentBlue),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun ProjectChoiceChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val ext = LocalAirCodeColors.current
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) ext.accentBlueTint else ext.subtleSurface)
            .border(1.dp, if (selected) ext.accentBlue.copy(alpha = 0.3f) else ext.hairlineBorder, RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        AirText(label, style = ProjectsTypography.labelMedium, color = if (selected) ext.accentBlue else ext.textPrimary)
    }
}

@Composable
private fun ProjectDialog(
    title: String,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val ext = LocalAirCodeColors.current
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(ext.raisedSurface)
                .border(1.dp, ext.hairlineBorder, RoundedCornerShape(24.dp))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AirText(title, style = ProjectsTypography.titleMedium, color = ext.textPrimary)
            content()
        }
    }
}

@Composable
fun ProjectsScreen(
    projects: List<ProjectEntity>,
    activeProjectId: String?,
    diffsByProject: Map<String, WorkspaceDiffReport>,
    tasks: List<AgentTaskEntity>,
    onCreateProject: (String, ProjectTemplate) -> Unit,
    onCloneRepository: (String, String?) -> Unit,
    onImportFile: (ProjectEntity, Uri) -> Unit,
    onOpenProjectChats: (String) -> Unit,
    cloneInProgress: Boolean = false,
    cloneError: String? = null,
    onDeleteProject: (ProjectEntity) -> Unit,
    onOpenExplorer: (String) -> Unit,
    onOpenTerminal: (String) -> Unit,
    onOpenReviewChanges: (String) -> Unit,
    onStartTaskInProject: (String) -> Unit,
    initialAction: String? = null,
    onInitialActionHandled: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val ext = LocalAirCodeColors.current
    var showCreateDialog by remember { mutableStateOf(false) }
    var showCloneDialog by remember { mutableStateOf(false) }
    var showNewSheet by remember { mutableStateOf(false) }
    var projectPendingDeletion by remember { mutableStateOf<ProjectEntity?>(null) }
    val activeProject = projects.firstOrNull { it.id == activeProjectId }
    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && activeProject != null) onImportFile(activeProject, uri)
    }

    LaunchedEffect(initialAction) {
        when (initialAction) {
            "create" -> showCreateDialog = true
            "clone" -> showCloneDialog = true
        }
        if (initialAction != null) onInitialActionHandled()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ext.canvas)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 1080.dp)
                .align(Alignment.CenterHorizontally)
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                AirText(
                    text = "Projects",
                    style = ProjectsTypography.headlineMedium,
                    color = ext.textPrimary
                )
                AirText(
                    text = "Local workspaces on this device",
                    style = ProjectsTypography.bodySmall,
                    color = ext.textSecondary
                )
            }
            AirButton("New", onClick = { showNewSheet = true }, modifier = Modifier.testTag("projects_new_button"))
        }

        LazyColumn(
            modifier = Modifier.weight(1f).widthIn(max = 1080.dp).align(Alignment.CenterHorizontally),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 104.dp)
        ) {
            if (projects.isEmpty()) {
                item(key = "projects_empty") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 64.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        ProjectSurface(
                            shape = CircleShape,
                            color = ext.subtleSurface,
                            modifier = Modifier.size(56.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                AirIcon(
                                    imageVector = Icons.Outlined.Folder,
                                    contentDescription = null,
                                    tint = ext.textSecondary,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        AirText(
                            text = "No workspaces yet",
                            style = ProjectsTypography.titleLarge,
                            color = ext.textPrimary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        AirText(
                            text = "Create a local workspace or clone a Git repository.",
                            style = ProjectsTypography.bodyMedium,
                            color = ext.textSecondary
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        AirButton("New project", onClick = { showNewSheet = true })
                    }
                }
            } else {
                items(projects, key = { it.id }) { project ->
                    val chatCount = tasks.count { it.projectId == project.id }
                    val isActive = project.id == activeProjectId
                    AirSurface(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
                            .clickable(role = Role.Button) { onOpenProjectChats(project.id) }
                            .testTag("project_row_${project.id}")
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ProjectSurface(shape = RoundedCornerShape(12.dp), color = if (isActive) ext.accentBlueTint else ext.subtleSurface, modifier = Modifier.size(40.dp)) {
                                    Box(contentAlignment = Alignment.Center) {
                                        AirIcon(Icons.Outlined.FolderOpen, null, tint = if (isActive) ext.accentBlue else ext.textPrimary, modifier = Modifier.size(20.dp))
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    AirText(project.name, style = ProjectsTypography.titleMedium, color = ext.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    AirText("Last used ${formatRelativeTime(project.lastOpenedAt)}", style = ProjectsTypography.bodySmall, color = ext.textSecondary)
                                    AirText("$chatCount ${if (chatCount == 1) "chat" else "chats"}", style = ProjectsTypography.bodySmall, color = ext.textSecondary)
                                }
                                AirIconButton(contentDescription = "Delete project", onClick = { projectPendingDeletion = project }, modifier = Modifier.testTag("delete_project_${project.id}")) {
                                    AirIcon(Icons.Outlined.DeleteOutline, null, tint = ext.textSecondary, modifier = Modifier.size(19.dp))
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CompactActionPill("Files", Icons.Outlined.Folder) { onOpenExplorer(project.id) }
                                CompactActionPill("Terminal", Icons.Outlined.Terminal) { onOpenTerminal(project.id) }
                            }
                        }
                    }
                }
            }
        }
    }

    val pendingDeletion = projectPendingDeletion
    if (pendingDeletion != null) {
        ProjectDialog(title = "Delete workspace?", onDismiss = { projectPendingDeletion = null }) {
            AirText(
                "Delete ${pendingDeletion.name} from this device? This removes the local workspace and its files. This action cannot be undone.",
                color = ext.textSecondary
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.align(Alignment.End)) {
                AirButton("Cancel", onClick = { projectPendingDeletion = null }, style = AirButtonStyle.QUIET)
                AirButton(
                    "Delete",
                    onClick = {
                        onDeleteProject(pendingDeletion)
                        projectPendingDeletion = null
                    },
                    style = AirButtonStyle.DANGER,
                    modifier = Modifier.testTag("confirm_delete_project_button")
                )
            }
        }
    }
    if (showNewSheet) {
        Dialog(onDismissRequest = { showNewSheet = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.28f)), contentAlignment = Alignment.BottomCenter) {
                Column(
                    modifier = Modifier.fillMaxWidth().widthIn(max = 600.dp)
                        .background(ext.raisedSurface, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                        .navigationBarsPadding().padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AirText("New project", style = ProjectsTypography.titleLarge, color = ext.textPrimary)
                    AirText("Choose how to add a workspace.", style = ProjectsTypography.bodySmall, color = ext.textSecondary)
                    SettingNewProjectChoice("Create", "Start from a local template", Icons.Outlined.CreateNewFolder) {
                        showNewSheet = false
                        showCreateDialog = true
                    }
                    SettingNewProjectChoice("Clone", "Clone a repository from a Git URL", Icons.Outlined.Code, enabled = !cloneInProgress) {
                        showNewSheet = false
                        showCloneDialog = true
                    }
                    SettingNewProjectChoice("Import", "Add a file to the active workspace", Icons.Outlined.UploadFile, enabled = activeProject != null) {
                        showNewSheet = false
                        importPicker.launch(arrayOf("*/*"))
                    }
                    AirButton("Cancel", onClick = { showNewSheet = false }, style = AirButtonStyle.QUIET, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
    if (showCreateDialog) {
        var name by remember { mutableStateOf("") }
        var template by remember { mutableStateOf(ProjectTemplate.KOTLIN_APP) }
        ProjectDialog(title = "New Workspace", onDismiss = { showCreateDialog = false }) {
            ProjectField(
                value = name,
                onValueChange = { name = it },
                label = "Project name",
                placeholder = "my-app"
            )
            AirText("Template", style = ProjectsTypography.labelMedium, color = ext.textSecondary)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ProjectTemplate.entries.forEach { option ->
                    ProjectChoiceChip(
                        label = option.label,
                        selected = template == option,
                        onClick = { template = option }
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.align(Alignment.End)) {
                AirButton("Cancel", onClick = { showCreateDialog = false }, style = AirButtonStyle.QUIET)
                AirButton(
                    "Create",
                    onClick = {
                        if (name.isNotBlank()) {
                            onCreateProject(name, template)
                            showCreateDialog = false
                        }
                    },
                    enabled = name.isNotBlank()
                )
            }
        }
    }
    if (showCloneDialog) {
        var url by remember { mutableStateOf("") }
        var name by remember { mutableStateOf("") }
        ProjectDialog(title = "Clone Git Repository", onDismiss = { if (!cloneInProgress) showCloneDialog = false }) {
            if (cloneInProgress) {
                AirText("Cloning repository…", style = ProjectsTypography.bodyMedium, color = ext.textPrimary)
                AirText("This may take a while. Keep Air Code open until it finishes.", style = ProjectsTypography.bodySmall, color = ext.textSecondary)
                val reducedMotion = rememberReducedMotion()
                val cloneProgress = if (reducedMotion) 0.5f else {
                    val animated by rememberInfiniteTransition(label = "clone_progress").animateFloat(
                        initialValue = 0f,
                        targetValue = 1f,
                        animationSpec = infiniteRepeatable(tween(1200, easing = LinearEasing)),
                        label = "clone_progress"
                    )
                    animated
                }
                androidx.compose.foundation.Canvas(
                    modifier = Modifier.fillMaxWidth().height(4.dp)
                ) {
                    drawRoundRect(color = ext.hairlineBorder, cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2))
                    val segmentWidth = size.width * 0.35f
                    val travel = (size.width - segmentWidth).coerceAtLeast(0f)
                    drawRoundRect(
                        color = ext.accentBlue,
                        topLeft = androidx.compose.ui.geometry.Offset(travel * cloneProgress, 0f),
                        size = androidx.compose.ui.geometry.Size(segmentWidth, size.height),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2)
                    )
                }
            } else {
                ProjectField(
                    value = url,
                    onValueChange = { url = it },
                    label = "HTTPS Git URL",
                    placeholder = "https://github.com/user/repo.git"
                )
                ProjectField(
                    value = name,
                    onValueChange = { name = it },
                    label = "Folder name (optional)",
                    placeholder = "my-repository"
                )
                if (cloneError != null) {
                    AirText("Clone failed: $cloneError", style = ProjectsTypography.bodySmall, color = ext.diffDeletedText)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.align(Alignment.End)) {
                if (!cloneInProgress) {
                    AirButton("Cancel", onClick = { showCloneDialog = false }, style = AirButtonStyle.QUIET)
                }
                AirButton(
                    if (cloneInProgress) "Cloning…" else "Clone",
                    onClick = {
                        if (!cloneInProgress && url.isNotBlank()) {
                            onCloneRepository(url, name.ifBlank { null })
                        }
                    },
                    enabled = !cloneInProgress && url.isNotBlank()
                )
            }
        }
    }
}

@Composable
private fun SettingNewProjectChoice(
    title: String,
    description: String,
    icon: ImageVector,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val ext = LocalAirCodeColors.current
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .background(ext.subtleSurface)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        AirIcon(icon, null, tint = if (enabled) ext.textPrimary else ext.textSecondary, modifier = Modifier.size(22.dp))
        Column(Modifier.weight(1f)) {
            AirText(title, style = ProjectsTypography.titleMedium, color = if (enabled) ext.textPrimary else ext.textSecondary)
            AirText(description, style = ProjectsTypography.bodySmall, color = ext.textSecondary)
        }
        AirIcon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = ext.textSecondary)
    }
}

@Composable
private fun CompactActionPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    val ext = LocalAirCodeColors.current
    ProjectSurface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = ext.subtleSurface,
        border = BorderStroke(0.75.dp, ext.hairlineBorder)
    ) {
        Row(
            modifier = Modifier.heightIn(min = 48.dp).padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AirIcon(icon, contentDescription = null, tint = ext.textPrimary, modifier = Modifier.size(14.dp))
            Spacer(modifier = Modifier.width(5.dp))
            AirText(label, style = ProjectsTypography.labelMedium, color = ext.textPrimary)
        }
    }
}

@Composable
fun ProjectExplorerScreen(
    project: ProjectEntity?,
    diffReport: WorkspaceDiffReport?,
    onListDirectory: suspend (projectRoot: String, dirPath: String, depth: Int, gitStatusMap: Map<String, String>) -> List<FileTreeNode>,
    onSearchFiles: suspend (projectRoot: String, query: String) -> List<SearchMatch>,
    onCreateEntry: (ProjectEntity, String, String, Boolean, () -> Unit) -> Unit,
    onRenameEntry: (ProjectEntity, String, String, () -> Unit) -> Unit,
    onDeleteEntry: (ProjectEntity, String, () -> Unit) -> Unit,
    onImportFile: (ProjectEntity, Uri, () -> Unit) -> Unit,
    onOpenFile: (String) -> Unit,
    onOpenTerminal: () -> Unit,
    onOpenReviewChanges: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalAirCodeColors.current
    val scope = rememberCoroutineScope()
    var selectedTab by rememberSaveable { mutableStateOf(0) }
    var expandedDirPaths by rememberSaveable { mutableStateOf(listOf<String>()) }
    var treeNodes by remember { mutableStateOf<List<FileTreeNode>>(emptyList()) }
    var reloadNonce by remember { mutableStateOf(0) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<SearchMatch>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }
    var showCreateFileDialog by remember { mutableStateOf<Boolean?>(null) } // true=folder, false=file
    var entryPendingRename by remember { mutableStateOf<FileTreeNode?>(null) }
    var entryPendingDeletion by remember { mutableStateOf<FileTreeNode?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && project != null) {
            onImportFile(project, uri) { reloadNonce++ }
        }
    }

    LaunchedEffect(project?.rootPath, diffReport?.statusMap, expandedDirPaths, reloadNonce) {
        if (project == null) return@LaunchedEffect
        suspend fun buildVisibleTree(dirPath: String, depth: Int): List<FileTreeNode> {
            val children = onListDirectory(project.rootPath, dirPath, depth, diffReport?.statusMap.orEmpty())
            val acc = mutableListOf<FileTreeNode>()
            for (node in children) {
                acc.add(node)
                if (node.isDirectory && expandedDirPaths.contains(node.absolutePath)) {
                    acc.addAll(buildVisibleTree(node.absolutePath, depth + 1))
                }
            }
            return acc
        }
        treeNodes = buildVisibleTree(project.rootPath, 0)
    }

    LaunchedEffect(searchQuery, project?.rootPath) {
        val activeProject = project
        val query = searchQuery.trim()
        if (activeProject == null || query.isBlank()) {
            searchResults = emptyList()
            isSearching = false
        } else {
            isSearching = true
            searchResults = emptyList()
            delay(250)
            try {
                searchResults = onSearchFiles(activeProject.rootPath, query)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                searchResults = emptyList()
            } finally {
                isSearching = false
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ext.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 1080.dp)
                .align(Alignment.CenterHorizontally)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AirIconButton(contentDescription = "Back", onClick = onBack, modifier = Modifier.testTag("explorer_back_button")) {
                AirIcon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, tint = ext.textPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
                AirText(
                    text = project?.name ?: "Project Explorer",
                    style = ProjectsTypography.titleLarge,
                    color = ext.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                AirText(
                    text = "${diffReport?.branch ?: project?.defaultBranch ?: "local"} · ${diffReport?.files?.size ?: 0} modified",
                    style = ProjectsTypography.bodySmall,
                    color = ext.textSecondary
                )
            }
            AirIconButton(
                contentDescription = "New file",
                onClick = { if (project != null) showCreateFileDialog = false },
                modifier = Modifier.testTag("explorer_new_file_button")
            ) {
                AirIcon(Icons.Outlined.NoteAdd, contentDescription = null, tint = ext.textPrimary)
            }
            AirIconButton(
                contentDescription = "New folder",
                onClick = { if (project != null) showCreateFileDialog = true },
                modifier = Modifier.testTag("explorer_new_folder_button")
            ) {
                AirIcon(Icons.Outlined.CreateNewFolder, contentDescription = null, tint = ext.textPrimary)
            }
            AirIconButton(
                contentDescription = "Import file",
                onClick = { picker.launch(arrayOf("*/*")) },
                modifier = Modifier.testTag("explorer_import_button")
            ) {
                AirIcon(Icons.Outlined.UploadFile, contentDescription = null, tint = ext.textPrimary)
            }
        }

        Row(
            modifier = Modifier
                .widthIn(max = 1080.dp)
                .fillMaxWidth()
                .align(Alignment.CenterHorizontally)
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(ext.subtleSurface)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf("Files", "Search").forEachIndexed { index, label ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(if (selectedTab == index) ext.raisedSurface else Color.Transparent)
                        .semantics { selected = selectedTab == index }
                        .clickable(role = Role.Tab) { selectedTab = index }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    AirText(label, style = ProjectsTypography.labelMedium, color = if (selectedTab == index) ext.textPrimary else ext.textSecondary)
                }
            }
        }

        if (selectedTab == 0) {
            LazyColumn(
                modifier = Modifier.weight(1f).widthIn(max = 1080.dp).align(Alignment.CenterHorizontally),
                contentPadding = PaddingValues(vertical = 8.dp)
            ) {
                if (treeNodes.isEmpty()) {
                    item(key = "explorer_empty_tree") {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 40.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AirIcon(Icons.Outlined.FolderOpen, contentDescription = null, tint = ext.textSecondary, modifier = Modifier.size(32.dp))
                            AirText("No files yet", style = ProjectsTypography.titleMedium, color = ext.textPrimary)
                            AirText("Create a file to start working in this workspace.", style = ProjectsTypography.bodyMedium, color = ext.textSecondary)
                            AirButton("Create file", onClick = { showCreateFileDialog = false }, style = AirButtonStyle.QUIET)
                        }
                    }
                }
                items(treeNodes, key = { it.absolutePath }) { node ->
                    val isExpanded = expandedDirPaths.contains(node.absolutePath)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .semantics {
                                if (node.isDirectory) {
                                    stateDescription = if (isExpanded) "Expanded" else "Collapsed"
                                }
                            }
                            .clickable(role = Role.Button) {
                                if (node.isDirectory) {
                                    expandedDirPaths = if (isExpanded) {
                                        expandedDirPaths - node.absolutePath
                                    } else {
                                        expandedDirPaths + node.absolutePath
                                    }
                                } else {
                                    onOpenFile(node.absolutePath)
                                }
                            }
                            .padding(
                                start = (16 + node.depth * 16).dp,
                                end = 4.dp,
                                top = 4.dp,
                                bottom = 4.dp
                            )
                            .testTag("explorer_node_${node.relativePath}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (node.isDirectory) {
                            AirIcon(
                                imageVector = if (isExpanded) Icons.Rounded.KeyboardArrowDown else Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = ext.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            AirIcon(
                                imageVector = Icons.Outlined.Folder,
                                contentDescription = null,
                                tint = ext.accentBlue,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Spacer(modifier = Modifier.width(22.dp))
                            AirIcon(
                                imageVector = if (node.name.endsWith(".kt") || node.name.endsWith(".ts") || node.name.endsWith(".js")) {
                                    Icons.Outlined.Code
                                } else {
                                    Icons.Outlined.Description
                                },
                                contentDescription = null,
                                tint = ext.textSecondary,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        AirText(
                            text = node.name,
                            style = ProjectsTypography.bodyMedium,
                            color = ext.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (node.gitBadge != null) {
                            AirText(
                                text = when (node.gitBadge) {
                                    "A", "U" -> "Added"
                                    "M" -> "Edited"
                                    "D" -> "Deleted"
                                    else -> node.gitBadge
                                },
                                fontFamily = CodeFontFamily,
                                style = ProjectsTypography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = when (node.gitBadge) {
                                    "A", "U" -> ext.diffAddedText
                                    "D" -> ext.diffDeletedText
                                    else -> ext.accentBlue
                                }
                            )
                        }
                        AirIconButton(
                            contentDescription = "Rename ${node.name}",
                            onClick = { entryPendingRename = node },
                            modifier = Modifier.testTag("explorer_rename_${node.relativePath}")
                        ) {
                            AirIcon(Icons.Outlined.Edit, contentDescription = null, tint = ext.textSecondary, modifier = Modifier.size(17.dp))
                        }
                        AirIconButton(
                            contentDescription = "Delete ${node.name}",
                            onClick = { entryPendingDeletion = node },
                            modifier = Modifier.testTag("explorer_delete_${node.relativePath}")
                        ) {
                            AirIcon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = ext.textSecondary, modifier = Modifier.size(17.dp))
                        }
                    }
                }
            }
        } else {
            Column(modifier = Modifier.weight(1f).widthIn(max = 1080.dp).align(Alignment.CenterHorizontally).padding(16.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(ext.insetSurface)
                        .border(1.dp, ext.hairlineBorder, RoundedCornerShape(14.dp))
                        .padding(start = 12.dp, end = if (searchQuery.isNotEmpty()) 0.dp else 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AirIcon(Icons.Outlined.Search, null, Modifier.size(18.dp), ext.textSecondary)
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (searchQuery.isEmpty()) AirText("Search filenames or code...", color = ext.textSecondary)
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            textStyle = TextStyle(fontSize = 14.sp, color = ext.textPrimary),
                            cursorBrush = SolidColor(ext.accentBlue),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        AirIconButton(contentDescription = "Clear search", onClick = { searchQuery = "" }) {
                            AirIcon(Icons.Rounded.Close, contentDescription = null, tint = ext.textSecondary, modifier = Modifier.size(18.dp))
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                LazyColumn(modifier = Modifier.weight(1f)) {
                    if (isSearching) {
                        item(key = "searching") {
                            AirText(
                                text = "Searching workspace...",
                                style = ProjectsTypography.bodySmall,
                                color = ext.textSecondary,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)
                            )
                        }
                    } else if (searchQuery.isNotBlank() && searchResults.isEmpty()) {
                        item(key = "search_empty") {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AirIcon(Icons.Outlined.Search, contentDescription = null, tint = ext.textSecondary, modifier = Modifier.size(28.dp))
                                AirText("No matching files or code", style = ProjectsTypography.titleMedium, color = ext.textPrimary)
                                AirText("Try another search term or clear the current search.", style = ProjectsTypography.bodySmall, color = ext.textSecondary)
                                AirButton("Clear search", onClick = { searchQuery = "" }, style = AirButtonStyle.QUIET)
                            }
                        }
                    } else if (searchQuery.isBlank()) {
                        item(key = "search_hint") {
                            AirText(
                                text = "Search filenames and file contents in this workspace.",
                                style = ProjectsTypography.bodySmall,
                                color = ext.textSecondary,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)
                            )
                        }
                    }
                    items(searchResults) { match ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable(role = Role.Button) { onOpenFile(match.absolutePath) }
                                .padding(vertical = 10.dp),
                            verticalArrangement = Arrangement.Center
                        ) {
                            AirText(
                                text = "${match.relativePath}:${match.lineNumber}",
                                style = ProjectsTypography.labelMedium,
                                color = ext.accentBlue
                            )
                            AirText(
                                text = match.previewLine,
                                fontFamily = CodeFontFamily,
                                style = ProjectsTypography.bodySmall,
                                color = ext.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        AirDivider()
                    }
                }
            }
        }

        // Bottom workspace quick strip
        AirDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 1080.dp)
                .align(Alignment.CenterHorizontally)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AirButton("Terminal", onClick = onOpenTerminal, style = AirButtonStyle.QUIET, modifier = Modifier.weight(1f))
            AirButton("Changes (${diffReport?.files?.size ?: 0})", onClick = onOpenReviewChanges, style = AirButtonStyle.QUIET, modifier = Modifier.weight(1f))
        }
    }

    val createIsDir = showCreateFileDialog
    if (createIsDir != null && project != null) {
        var entryName by remember { mutableStateOf("") }
        ProjectDialog(
            title = if (createIsDir) "New Folder" else "New File",
            onDismiss = { showCreateFileDialog = null }
        ) {
            ProjectField(
                value = entryName,
                onValueChange = { entryName = it },
                placeholder = if (createIsDir) "src/utils" else "src/Helper.kt"
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.align(Alignment.End)) {
                AirButton("Cancel", onClick = { showCreateFileDialog = null }, style = AirButtonStyle.QUIET)
                AirButton(
                    "Create",
                    onClick = {
                        if (entryName.isNotBlank()) {
                            onCreateEntry(project, project.rootPath, entryName, createIsDir) {
                                scope.launch { reloadNonce++ }
                            }
                            showCreateFileDialog = null
                        }
                    },
                    enabled = entryName.isNotBlank()
                )
            }
        }
    }

    val renameEntry = entryPendingRename
    if (renameEntry != null && project != null) {
        var newName by remember(renameEntry.absolutePath) { mutableStateOf(renameEntry.name) }
        ProjectDialog(
            title = "Rename ${if (renameEntry.isDirectory) "Folder" else "File"}",
            onDismiss = { entryPendingRename = null }
        ) {
            ProjectField(value = newName, onValueChange = { newName = it }, placeholder = "New name")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.align(Alignment.End)) {
                AirButton("Cancel", onClick = { entryPendingRename = null }, style = AirButtonStyle.QUIET)
                AirButton(
                    "Rename",
                    onClick = {
                        if (newName.isNotBlank() && newName.trim() != renameEntry.name) {
                            onRenameEntry(project, renameEntry.absolutePath, newName) { reloadNonce++ }
                            entryPendingRename = null
                        }
                    },
                    enabled = newName.isNotBlank() && newName.trim() != renameEntry.name
                )
            }
        }
    }

    val deleteEntry = entryPendingDeletion
    if (deleteEntry != null && project != null) {
        ProjectDialog(
            title = "Delete ${if (deleteEntry.isDirectory) "folder" else "file"}?",
            onDismiss = { entryPendingDeletion = null }
        ) {
            AirText(
                text = if (deleteEntry.isDirectory) {
                    "Delete “${deleteEntry.name}” and everything inside it? This cannot be undone."
                } else {
                    "Delete “${deleteEntry.name}”? This cannot be undone."
                },
                style = ProjectsTypography.bodyMedium,
                color = ext.textSecondary
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.align(Alignment.End)) {
                AirButton("Cancel", onClick = { entryPendingDeletion = null }, style = AirButtonStyle.QUIET)
                AirButton(
                    "Delete",
                    onClick = {
                        onDeleteEntry(project, deleteEntry.absolutePath) {
                            expandedDirPaths = expandedDirPaths.filterNot {
                                it == deleteEntry.absolutePath || it.startsWith(deleteEntry.absolutePath + java.io.File.separator)
                            }
                            reloadNonce++
                        }
                        entryPendingDeletion = null
                    },
                    style = AirButtonStyle.DANGER
                )
            }
        }
    }
}
