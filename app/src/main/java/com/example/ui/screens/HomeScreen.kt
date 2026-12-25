package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AgentTaskEntity
import com.example.data.local.ProjectEntity
import com.example.data.local.TaskStatus
import com.example.ui.TaskFilter
import com.example.ui.components.AirCodeMark
import com.example.ui.components.formatRelativeTime
import com.example.ui.theme.LocalAirCodeColors

// Sort options from the spec, section 26.6.
private enum class HomeSort(val label: String) {
    NAME("Name"),
    NEWEST("Newest first"),
    OLDEST("Oldest first"),
    UPDATED("Recently updated"),
    STALE("Least recently updated")
}

@Composable
fun HomeScreen(
    tasks: List<AgentTaskEntity>,
    projects: List<ProjectEntity>,
    selectedWorkspaceId: String?,
    activeFilter: TaskFilter,
    searchQuery: String,
    hasAnyCredential: Boolean,
    onSelectWorkspaceFilter: (String?) -> Unit,
    onSelectFilter: (TaskFilter) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onOpenTask: (String) -> Unit,
    onTogglePin: (AgentTaskEntity) -> Unit,
    onOpenNewTask: (String) -> Unit,
    onOpenProjects: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalAirCodeColors.current
    val projectMap = remember(projects) { projects.associateBy { it.id } }
    var workspaceSheet by remember { mutableStateOf(false) }
    var sortSheet by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var sort by rememberSaveable { mutableStateOf(HomeSort.UPDATED) }
    val workspaceName = selectedWorkspaceId?.let { projectMap[it]?.name } ?: "All workspaces"

    // One flat list, pinned first. Search matches titles only.
    val shown = remember(tasks, sort, query) {
        val matches = tasks.filter { it.title.contains(query.trim(), ignoreCase = true) }
        val bySort = when (sort) {
            HomeSort.NAME -> matches.sortedBy { it.title.lowercase() }
            HomeSort.NEWEST -> matches.sortedByDescending { it.createdAt }
            HomeSort.OLDEST -> matches.sortedBy { it.createdAt }
            HomeSort.UPDATED -> matches.sortedByDescending { it.updatedAt }
            HomeSort.STALE -> matches.sortedBy { it.updatedAt }
        }
        bySort.sortedByDescending { it.isPinned }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AirCodeMark(size = 36.dp)
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f)) {
                    Surface(
                        onClick = { workspaceSheet = true },
                        shape = CircleShape,
                        color = ext.insetSurface,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("home_workspace_selector")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                workspaceName,
                                color = ext.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Spacer(Modifier.width(8.dp))
                            Icon(Icons.Rounded.KeyboardArrowDown, null, Modifier.size(20.dp), ext.textSecondary)
                        }
                    }
                }
                IconButton(onClick = { sortSheet = true }, modifier = Modifier.testTag("home_filter_button")) {
                    Icon(Icons.Outlined.FilterList, "Sort and search", tint = ext.textPrimary)
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Outlined.Person, "Profile", tint = ext.textPrimary)
                }
            }

            if (!hasAnyCredential) {
                TextButton(onClick = onOpenSettings, modifier = Modifier.testTag("setup_api_key_banner")) {
                    Text("Add a model provider key to start")
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (shown.isEmpty()) {
                    item(key = "empty") {
                        Column(
                            modifier = Modifier.fillParentMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Outlined.Folder, null, tint = ext.textSecondary)
                            Spacer(Modifier.height(12.dp))
                            Text(
                                when {
                                    query.isNotBlank() -> "No titles match"
                                    selectedWorkspaceId != null -> "No conversations in this project yet"
                                    else -> "No conversations yet"
                                },
                                color = ext.textPrimary
                            )
                            if (query.isBlank()) {
                                Text(
                                    "Conversations appear here after you start working.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ext.textSecondary
                                )
                                Spacer(Modifier.height(16.dp))
                                Button(onClick = { onOpenNewTask("") }) { Text("Create a conversation") }
                            }
                        }
                    }
                }
                items(shown, key = { it.id }) { task ->
                    ConversationRow(
                        task = task,
                        projectName = projectMap[task.projectId]?.name ?: "No project",
                        onClick = { onOpenTask(task.id) },
                        onTogglePin = { onTogglePin(task) }
                    )
                }
            }

            // Prompt box: opens the new task screen.
            Surface(
                onClick = { onOpenNewTask("") },
                shape = RoundedCornerShape(24.dp),
                color = ext.raisedSurface,
                border = BorderStroke(1.dp, ext.hairlineBorder),
                modifier = Modifier.fillMaxWidth().testTag("home_quick_prompt")
            ) {
                Row(
                    modifier = Modifier.padding(4.dp).heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Add, "New task", tint = ext.textPrimary)
                    }
                    Spacer(Modifier.width(8.dp))
                    Text("Start a new conversation", color = ext.textSecondary)
                }
            }
        }
    }

    if (workspaceSheet) {
        HomeSheet("Workspace", onDismiss = { workspaceSheet = false }) {
            fun select(id: String?) {
                onSelectWorkspaceFilter(id)
                workspaceSheet = false
            }
            SheetItem("All workspaces", selectedWorkspaceId == null) { select(null) }
            projects.forEach { project ->
                SheetItem(project.name, selectedWorkspaceId == project.id) { select(project.id) }
            }
            SheetItem("Add or clone a project", false) {
                workspaceSheet = false
                onOpenProjects()
            }
        }
    }

    if (sortSheet) {
        // Search text is cleared when the sheet closes; the list keeps the sort.
        HomeSheet("Sort and search", onDismiss = { sortSheet = false; query = "" }) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search titles") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            if (query.isNotBlank()) {
                shown.forEach { task ->
                    SheetItem(task.title, false) {
                        sortSheet = false
                        query = ""
                        onOpenTask(task.id)
                    }
                }
                if (shown.isEmpty()) Text("No titles match", color = ext.textSecondary)
            }
            HomeSort.entries.forEach { option ->
                SheetItem(option.label, option == sort) { sort = option }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeSheet(
    title: String,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun SheetItem(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (selected) Text("✓")
    }
}

@Composable
private fun ConversationRow(
    task: AgentTaskEntity,
    projectName: String,
    onClick: () -> Unit,
    onTogglePin: () -> Unit
) {
    val ext = LocalAirCodeColors.current
    var menu by remember { mutableStateOf(false) }
    val status = when (task.status) {
        TaskStatus.RUNNING -> "running"
        TaskStatus.WAITING_APPROVAL -> "needs approval"
        TaskStatus.FAILED -> "failed"
        else -> formatRelativeTime(task.updatedAt)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .heightIn(min = 64.dp)
            .padding(horizontal = 10.dp)
            .testTag("task_row_${task.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
            Text(task.title, color = ext.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (task.status == TaskStatus.RUNNING) {
                    CircularProgressIndicator(Modifier.size(14.dp), color = ext.accentBlue, strokeWidth = 2.dp)
                } else {
                    Icon(
                        if (task.isPinned) Icons.Rounded.PushPin else Icons.Outlined.Folder,
                        null,
                        Modifier.size(16.dp),
                        ext.textSecondary
                    )
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    "$projectName, $status",
                    style = MaterialTheme.typography.bodySmall,
                    color = ext.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Box {
            IconButton(onClick = { menu = true }, modifier = Modifier.testTag("pin_task_${task.id}")) {
                Icon(Icons.Rounded.MoreVert, "More options", tint = ext.textSecondary)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text(if (task.isPinned) "Unpin" else "Pin") },
                    onClick = { menu = false; onTogglePin() }
                )
            }
        }
    }
}
