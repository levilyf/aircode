package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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

private enum class HomeSort(val label: String) {
    RECENT("Recently updated"),
    NAME("Name"),
    OLDEST("Least recently updated")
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
    var workspaceMenu by remember { mutableStateOf(false) }
    var sortMenu by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var sort by remember { mutableStateOf(HomeSort.RECENT) }
    val workspaceName = selectedWorkspaceId?.let { projectMap[it]?.name } ?: "All workspaces"

    // One flat list, pinned conversations first.
    val sorted = remember(tasks, sort) {
        val bySort = when (sort) {
            HomeSort.RECENT -> tasks.sortedByDescending { it.updatedAt }
            HomeSort.NAME -> tasks.sortedBy { it.title.lowercase() }
            HomeSort.OLDEST -> tasks.sortedBy { it.updatedAt }
        }
        bySort.sortedByDescending { it.isPinned }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .statusBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .padding(bottom = 80.dp)
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AirCodeMark(size = 36.dp)
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f)) {
                    Surface(
                        onClick = { workspaceMenu = true },
                        shape = CircleShape,
                        color = ext.subtleSurface,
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
                    DropdownMenu(expanded = workspaceMenu, onDismissRequest = { workspaceMenu = false }) {
                        DropdownMenuItem(
                            text = { Text("All workspaces") },
                            onClick = { onSelectWorkspaceFilter(null); workspaceMenu = false }
                        )
                        projects.forEach { project ->
                            DropdownMenuItem(
                                text = { Text(project.name) },
                                onClick = { onSelectWorkspaceFilter(project.id); workspaceMenu = false }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Open Projects") },
                            onClick = { workspaceMenu = false; onOpenProjects() }
                        )
                    }
                }
                Box {
                    IconButton(onClick = { sortMenu = true }, modifier = Modifier.testTag("home_filter_button")) {
                        Icon(
                            Icons.Outlined.FilterList,
                            "Sort and search",
                            tint = if (activeFilter != TaskFilter.ALL) ext.accentBlue else ext.textPrimary
                        )
                    }
                    DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                        DropdownMenuItem(
                            text = { Text("Search titles") },
                            onClick = { showSearch = true; sortMenu = false }
                        )
                        HomeSort.entries.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(if (option == sort) "✓ ${option.label}" else option.label) },
                                onClick = { sort = option; sortMenu = false }
                            )
                        }
                        TaskFilter.entries.forEach { filter ->
                            DropdownMenuItem(
                                text = { Text(if (filter == activeFilter) "✓ Show: ${filter.label}" else "Show: ${filter.label}") },
                                onClick = { onSelectFilter(filter); sortMenu = false }
                            )
                        }
                    }
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Outlined.Person, "Profile", tint = ext.textPrimary)
                }
            }

            if (showSearch || searchQuery.isNotEmpty()) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = { Text("Search titles") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    trailingIcon = {
                        TextButton(onClick = { onSearchQueryChange(""); showSearch = false }) { Text("Close") }
                    },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                )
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
                if (sorted.isEmpty()) {
                    item(key = "empty") {
                        Column(
                            modifier = Modifier.fillParentMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Outlined.Folder, null, tint = ext.textSecondary)
                            Spacer(Modifier.height(12.dp))
                            Text(
                                if (searchQuery.isNotEmpty()) "No titles match" else "No conversations yet",
                                color = ext.textPrimary
                            )
                        }
                    }
                }
                items(sorted, key = { it.id }) { task ->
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
                shape = RoundedCornerShape(28.dp),
                color = ext.subtleSurface,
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
            .clickable(onClick = onClick)
            .heightIn(min = 56.dp)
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
