package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.CompareArrows
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.NoteAdd
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ProjectEntity
import com.example.ui.components.formatRelativeTime
import com.example.ui.theme.CodeFontFamily
import com.example.ui.theme.LocalAirCodeColors
import com.example.workspace.FileTreeNode
import com.example.workspace.ProjectTemplate
import com.example.workspace.SearchMatch
import com.example.workspace.WorkspaceDiffReport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun ProjectsScreen(
    projects: List<ProjectEntity>,
    activeProjectId: String?,
    diffsByProject: Map<String, WorkspaceDiffReport>,
    onCreateProject: (String, ProjectTemplate) -> Unit,
    onCloneRepository: (String, String?) -> Unit,
    onDeleteProject: (ProjectEntity) -> Unit,
    onOpenExplorer: (String) -> Unit,
    onOpenTerminal: (String) -> Unit,
    onOpenReviewChanges: (String) -> Unit,
    onStartTaskInProject: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalAirCodeColors.current
    var showCreateDialog by remember { mutableStateOf(false) }
    var showCloneDialog by remember { mutableStateOf(false) }
    var projectPendingDeletion by remember { mutableStateOf<ProjectEntity?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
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
                Text(
                    text = "Projects",
                    style = MaterialTheme.typography.headlineMedium,
                    color = ext.textPrimary
                )
                Text(
                    text = "Local workspaces on this device",
                    style = MaterialTheme.typography.bodySmall,
                    color = ext.textSecondary
                )
            }
            OutlinedButton(
                onClick = { showCloneDialog = true },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.testTag("projects_clone_button")
            ) {
                Icon(Icons.Outlined.AccountTree, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Clone")
            }
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = { showCreateDialog = true },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.testTag("projects_new_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("New")
            }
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
                        Surface(
                            shape = CircleShape,
                            color = ext.subtleSurface,
                            modifier = Modifier.size(56.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.Folder,
                                    contentDescription = null,
                                    tint = ext.textSecondary,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "No workspaces yet",
                            style = MaterialTheme.typography.titleLarge,
                            color = ext.textPrimary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Create a local workspace or clone a Git repository.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ext.textSecondary
                        )
                    }
                }
            } else {
                items(projects, key = { it.id }) { project ->
                    val diff = diffsByProject[project.id]
                    val isActive = project.id == activeProjectId
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenExplorer(project.id) }
                            .padding(vertical = 12.dp)
                            .testTag("project_row_${project.id}")
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isActive) ext.accentBlueTint else ext.subtleSurface,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Outlined.FolderOpen,
                                        contentDescription = null,
                                        tint = if (isActive) ext.accentBlue else ext.textPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = project.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = ext.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = buildString {
                                        append(project.defaultBranch)
                                        append(" · ")
                                        append(formatRelativeTime(project.lastOpenedAt))
                                        if (diff != null && diff.files.isNotEmpty()) {
                                            append(" · ${diff.files.size} changed")
                                        }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ext.textSecondary
                                )
                            }
                            IconButton(
                                onClick = { projectPendingDeletion = project },
                                modifier = Modifier.testTag("delete_project_${project.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = "Delete project",
                                    tint = ext.textSecondary,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CompactActionPill("Files", Icons.Outlined.Folder) { onOpenExplorer(project.id) }
                            CompactActionPill("Terminal", Icons.Outlined.Terminal) { onOpenTerminal(project.id) }
                            CompactActionPill("Diffs", Icons.Outlined.CompareArrows) { onOpenReviewChanges(project.id) }
                            CompactActionPill("Start agent", Icons.Rounded.Add) { onStartTaskInProject(project.id) }
                        }
                    }
                    HorizontalDivider(thickness = 0.6.dp, color = ext.hairlineBorder)
                }
            }
        }
    }

    val pendingDeletion = projectPendingDeletion
    if (pendingDeletion != null) {
        AlertDialog(
            onDismissRequest = { projectPendingDeletion = null },
            title = { Text("Delete workspace?") },
            text = {
                Text("Delete " + pendingDeletion.name + " from this device? This removes the local workspace and its files. This action cannot be undone.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteProject(pendingDeletion)
                        projectPendingDeletion = null
                    },
                    modifier = Modifier.testTag("confirm_delete_project_button")
                ) {
                    Text("Delete", color = ext.statusDanger)
                }
            },
            dismissButton = {
                TextButton(onClick = { projectPendingDeletion = null }) { Text("Cancel") }
            }
        )
    }
    if (showCreateDialog) {
        var name by remember { mutableStateOf("") }
        var template by remember { mutableStateOf(ProjectTemplate.KOTLIN_APP) }
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("New Workspace") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Project name") },
                        placeholder = { Text("my-app") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Template", style = MaterialTheme.typography.labelMedium, color = ext.textSecondary)
                    ProjectTemplate.entries.forEach { t ->
                        FilterChip(
                            selected = template == t,
                            onClick = { template = t },
                            label = { Text(t.label) }
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (name.isNotBlank()) {
                            onCreateProject(name, template)
                            showCreateDialog = false
                        }
                    },
                    enabled = name.isNotBlank()
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showCloneDialog) {
        var url by remember { mutableStateOf("") }
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCloneDialog = false },
            title = { Text("Clone Git Repository") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        label = { Text("HTTPS Git URL") },
                        placeholder = { Text("https://github.com/user/repo.git") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Folder name (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (url.isNotBlank()) {
                            onCloneRepository(url, name.ifBlank { null })
                            showCloneDialog = false
                        }
                    },
                    enabled = url.isNotBlank()
                ) { Text("Clone") }
            },
            dismissButton = {
                TextButton(onClick = { showCloneDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun CompactActionPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    val ext = LocalAirCodeColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = ext.subtleSurface,
        border = BorderStroke(0.75.dp, ext.hairlineBorder)
    ) {
        Row(
            modifier = Modifier.heightIn(min = 48.dp).padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = ext.textPrimary, modifier = Modifier.size(14.dp))
            Spacer(modifier = Modifier.width(5.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = ext.textPrimary)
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
    onImportFile: (ProjectEntity, Uri, () -> Unit) -> Unit,
    onOpenFile: (String) -> Unit,
    onOpenTerminal: () -> Unit,
    onOpenReviewChanges: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalAirCodeColors.current
    val scope = rememberCoroutineScope()
    var selectedTab by remember { mutableStateOf(0) }
    var expandedDirs by remember { mutableStateOf(setOf<String>()) }
    var treeNodes by remember { mutableStateOf<List<FileTreeNode>>(emptyList()) }
    var reloadNonce by remember { mutableStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<SearchMatch>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }
    var showCreateFileDialog by remember { mutableStateOf<Boolean?>(null) } // true=folder, false=file

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && project != null) {
            onImportFile(project, uri) { reloadNonce++ }
        }
    }

    LaunchedEffect(project?.rootPath, diffReport?.statusMap, expandedDirs, reloadNonce) {
        if (project == null) return@LaunchedEffect
        suspend fun buildVisibleTree(dirPath: String, depth: Int): List<FileTreeNode> {
            val children = onListDirectory(project.rootPath, dirPath, depth, diffReport?.statusMap.orEmpty())
            val acc = mutableListOf<FileTreeNode>()
            for (node in children) {
                acc.add(node)
                if (node.isDirectory && expandedDirs.contains(node.absolutePath)) {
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
            .background(MaterialTheme.colorScheme.background)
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
            IconButton(onClick = onBack, modifier = Modifier.testTag("explorer_back_button")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = ext.textPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = project?.name ?: "Project Explorer",
                    style = MaterialTheme.typography.titleLarge,
                    color = ext.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${diffReport?.branch ?: project?.defaultBranch ?: "local"} · ${diffReport?.files?.size ?: 0} modified",
                    style = MaterialTheme.typography.bodySmall,
                    color = ext.textSecondary
                )
            }
            IconButton(
                onClick = { if (project != null) showCreateFileDialog = false },
                modifier = Modifier.testTag("explorer_new_file_button")
            ) {
                Icon(Icons.Outlined.NoteAdd, contentDescription = "New file", tint = ext.textPrimary)
            }
            IconButton(
                onClick = { if (project != null) showCreateFileDialog = true },
                modifier = Modifier.testTag("explorer_new_folder_button")
            ) {
                Icon(Icons.Outlined.CreateNewFolder, contentDescription = "New folder", tint = ext.textPrimary)
            }
            IconButton(
                onClick = { picker.launch(arrayOf("*/*")) },
                modifier = Modifier.testTag("explorer_import_button")
            ) {
                Icon(Icons.Outlined.UploadFile, contentDescription = "Import file", tint = ext.textPrimary)
            }
        }

        TabRow(
            selectedTabIndex = selectedTab,
            modifier = Modifier.widthIn(max = 1080.dp).align(Alignment.CenterHorizontally)
        ) {
            Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Files") })
            Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Search") })
        }

        if (selectedTab == 0) {
            LazyColumn(
                modifier = Modifier.weight(1f).widthIn(max = 1080.dp).align(Alignment.CenterHorizontally),
                contentPadding = PaddingValues(vertical = 8.dp)
            ) {
                if (treeNodes.isEmpty()) {
                    item(key = "explorer_empty_tree") {
                        Text(
                            text = "No files to show in this workspace.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ext.textSecondary,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 28.dp)
                        )
                    }
                }
                items(treeNodes, key = { it.absolutePath }) { node ->
                    val isExpanded = expandedDirs.contains(node.absolutePath)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (node.isDirectory) {
                                    expandedDirs = if (isExpanded) {
                                        expandedDirs - node.absolutePath
                                    } else {
                                        expandedDirs + node.absolutePath
                                    }
                                } else {
                                    onOpenFile(node.absolutePath)
                                }
                            }
                            .padding(
                                start = (16 + node.depth * 16).dp,
                                end = 16.dp,
                                top = 8.dp,
                                bottom = 8.dp
                            )
                            .testTag("explorer_node_${node.relativePath}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (node.isDirectory) {
                            Icon(
                                imageVector = if (isExpanded) Icons.Rounded.KeyboardArrowDown else Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = ext.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Outlined.Folder,
                                contentDescription = null,
                                tint = ext.accentBlue,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Spacer(modifier = Modifier.width(22.dp))
                            Icon(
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
                        Text(
                            text = node.name,
                            style = MaterialTheme.typography.bodyMedium,
                            color = ext.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (node.gitBadge != null) {
                            Text(
                                text = node.gitBadge,
                                fontFamily = CodeFontFamily,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = when (node.gitBadge) {
                                    "A", "U" -> ext.diffAddedText
                                    "D" -> ext.diffDeletedText
                                    else -> ext.accentBlue
                                }
                            )
                        }
                    }
                }
            }
        } else {
            Column(modifier = Modifier.weight(1f).widthIn(max = 1080.dp).align(Alignment.CenterHorizontally).padding(16.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search filenames or code...") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
                LazyColumn(modifier = Modifier.weight(1f)) {
                    if (isSearching) {
                        item(key = "searching") {
                            Text(
                                text = "Searching workspace...",
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.textSecondary,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)
                            )
                        }
                    } else if (searchQuery.isNotBlank() && searchResults.isEmpty()) {
                        item(key = "search_empty") {
                            Text(
                                text = "No matching files or code found.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = ext.textSecondary,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)
                            )
                        }
                    } else if (searchQuery.isBlank()) {
                        item(key = "search_hint") {
                            Text(
                                text = "Search filenames and file contents in this workspace.",
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.textSecondary,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)
                            )
                        }
                    }
                    items(searchResults) { match ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenFile(match.absolutePath) }
                                .padding(vertical = 10.dp)
                        ) {
                            Text(
                                text = "${match.relativePath}:${match.lineNumber}",
                                style = MaterialTheme.typography.labelMedium,
                                color = ext.accentBlue
                            )
                            Text(
                                text = match.previewLine,
                                fontFamily = CodeFontFamily,
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        HorizontalDivider(thickness = 0.5.dp, color = ext.hairlineBorder)
                    }
                }
            }
        }

        // Bottom workspace quick strip
        HorizontalDivider(thickness = 0.75.dp, color = ext.hairlineBorder)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 1080.dp)
                .align(Alignment.CenterHorizontally)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onOpenTerminal,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Outlined.Terminal, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Terminal")
            }
            OutlinedButton(
                onClick = onOpenReviewChanges,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Outlined.CompareArrows, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Changes (${diffReport?.files?.size ?: 0})")
            }
        }
    }

    val createIsDir = showCreateFileDialog
    if (createIsDir != null && project != null) {
        var entryName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateFileDialog = null },
            title = { Text(if (createIsDir) "New Folder" else "New File") },
            text = {
                OutlinedTextField(
                    value = entryName,
                    onValueChange = { entryName = it },
                    placeholder = { Text(if (createIsDir) "src/utils" else "src/Helper.kt") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (entryName.isNotBlank()) {
                            onCreateEntry(project, project.rootPath, entryName, createIsDir) {
                                scope.launch { reloadNonce++ }
                            }
                            showCreateFileDialog = null
                        }
                    },
                    enabled = entryName.isNotBlank()
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateFileDialog = null }) { Text("Cancel") }
            }
        )
    }
}
