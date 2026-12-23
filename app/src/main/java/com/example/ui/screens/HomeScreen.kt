package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AgentTaskEntity
import com.example.data.local.ProjectEntity
import com.example.data.local.TaskStatus
import com.example.ui.TaskFilter
import com.example.ui.components.AirCodeMark
import com.example.ui.components.LiquidGlassSurface
import com.example.ui.components.TaskStatusDot
import com.example.ui.components.formatRelativeTime
import com.example.ui.theme.LocalAirCodeColors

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
    var showWorkspaceMenu by remember { mutableStateOf(false) }
    var showFilterRow by remember { mutableStateOf(false) }
    var showSearchBar by remember { mutableStateOf(false) }

    val selectedProjectName = selectedWorkspaceId?.let { projectMap[it]?.name } ?: "All workspaces"
    val activeFilterCount = (if (activeFilter != TaskFilter.ALL) 1 else 0) +
        (if (selectedWorkspaceId != null) 1 else 0)

    val pinnedTasks = remember(tasks) { tasks.filter { it.isPinned } }
    val unreadTasks = remember(tasks) { tasks.filter { !it.isPinned && it.hasUnreadUpdates && it.status != TaskStatus.RUNNING && it.status != TaskStatus.WAITING_APPROVAL } }
    val runningTasks = remember(tasks) { tasks.filter { !it.isPinned && it.status == TaskStatus.RUNNING } }
    val waitingTasks = remember(tasks) { tasks.filter { !it.isPinned && it.status == TaskStatus.WAITING_APPROVAL } }
    val idleTasks = remember(tasks) {
        tasks.filter {
            !it.isPinned &&
                it.status != TaskStatus.RUNNING &&
                it.status != TaskStatus.WAITING_APPROVAL &&
                !it.hasUnreadUpdates
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        val expandedLayout = maxWidth >= 600.dp
        val horizontalGutter = if (expandedLayout) 28.dp else 18.dp
        Column(
            modifier = Modifier
                .fillMaxSize()
                .fillMaxWidth(if (expandedLayout) 0.92f else 1f)
                .align(Alignment.TopCenter)
        ) {
            // Top bar matching Antigravity reference
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AirCodeMark(size = 28.dp)
                Spacer(modifier = Modifier.width(12.dp))

                Box {
                    Surface(
                        onClick = { showWorkspaceMenu = true },
                        shape = RoundedCornerShape(20.dp),
                        color = ext.subtleSurface,
                        border = BorderStroke(0.75.dp, ext.hairlineBorder),
                        modifier = Modifier.testTag("home_workspace_selector")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = selectedProjectName,
                                style = MaterialTheme.typography.labelMedium,
                                color = ext.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "Select workspace",
                                tint = ext.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = showWorkspaceMenu,
                        onDismissRequest = { showWorkspaceMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("All workspaces") },
                            onClick = {
                                onSelectWorkspaceFilter(null)
                                showWorkspaceMenu = false
                            }
                        )
                        projects.forEach { proj ->
                            DropdownMenuItem(
                                text = { Text(proj.name) },
                                onClick = {
                                    onSelectWorkspaceFilter(proj.id)
                                    showWorkspaceMenu = false
                                }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                // Filter icon button with active badge
                Box {
                    IconButton(
                        onClick = { showFilterRow = !showFilterRow },
                        modifier = Modifier.testTag("home_filter_button")
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (showFilterRow || activeFilterCount > 0) ext.accentBlueTint else ext.subtleSurface,
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.FilterList,
                                    contentDescription = "Filter tasks",
                                    tint = if (showFilterRow || activeFilterCount > 0) ext.accentBlue else ext.textPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                    if (activeFilterCount > 0) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 6.dp, end = 6.dp)
                                .size(17.dp)
                                .clip(CircleShape)
                                .background(ext.statusDanger),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = activeFilterCount.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Settings / Profile access
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("home_settings_button")
                ) {
                    Surface(
                        shape = CircleShape,
                        color = ext.subtleSurface,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.Person,
                                contentDescription = "Settings and credentials",
                                tint = ext.textPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(visible = showFilterRow) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TaskFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = activeFilter == filter,
                            onClick = { onSelectFilter(filter) },
                            label = { Text(filter.label) }
                        )
                    }
                }
            }

            AnimatedVisibility(visible = showSearchBar) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = { Text("Search agent tasks...") },
                    singleLine = true,
                    trailingIcon = {
                        IconButton(onClick = {
                            onSearchQueryChange("")
                            showSearchBar = false
                        }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 6.dp)
                )
            }

            // Main list content
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = horizontalGutter, end = horizontalGutter, top = 4.dp, bottom = if (expandedLayout) 104.dp else 168.dp)
            ) {
                item(key = "home_overview") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 18.dp, bottom = 10.dp)
                    ) {
                        Text(
                            text = "Your agents",
                            style = MaterialTheme.typography.headlineSmall,
                            color = ext.textPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (tasks.isEmpty()) {
                                "Your workspace is ready when you are."
                            } else {
                                "${tasks.size} ${if (tasks.size == 1) "task" else "tasks"} across your workspaces"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = ext.textSecondary
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AgentOverviewMetric(
                                label = "Running",
                                value = tasks.count { it.status == TaskStatus.RUNNING }.toString(),
                                modifier = Modifier.weight(1f)
                            )
                            AgentOverviewMetric(
                                label = "Needs approval",
                                value = tasks.count { it.status == TaskStatus.WAITING_APPROVAL }.toString(),
                                modifier = Modifier.weight(1f)
                            )
                            AgentOverviewMetric(
                                label = "Total tasks",
                                value = tasks.size.toString(),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                if (!hasAnyCredential) {
                    item(key = "setup_banner") {
                        Surface(
                            onClick = onOpenSettings,
                            shape = RoundedCornerShape(16.dp),
                            color = ext.accentBlueTint.copy(alpha = 0.55f),
                            border = BorderStroke(0.75.dp, ext.accentBlue.copy(alpha = 0.25f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 16.dp)
                                .testTag("setup_api_key_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Key,
                                    contentDescription = null,
                                    tint = ext.accentBlue,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Add a model provider key",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = ext.textPrimary
                                    )
                                    Text(
                                        text = "Configure Anthropic, OpenAI, Gemini, or OpenRouter to run your on-device agent.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ext.textSecondary
                                    )
                                }
                            }
                        }
                    }
                }

                if (tasks.isEmpty()) {
                    item(key = "empty_home") {
                        HomeEmptyState(
                            hasProjects = projects.isNotEmpty(),
                            onCreateProject = onOpenProjects,
                            onStartTask = { onOpenNewTask("") }
                        )
                    }
                } else {
                    if (pinnedTasks.isNotEmpty()) {
                        item(key = "hdr_pinned") { SectionLabel("Pinned") }
                        items(pinnedTasks, key = { "pin_${it.id}" }) { task ->
                            TaskListRow(
                                task = task,
                                projectName = projectMap[task.projectId]?.name ?: "Workspace",
                                onClick = { onOpenTask(task.id) },
                                onTogglePin = { onTogglePin(task) }
                            )
                        }
                    }

                    if (unreadTasks.isNotEmpty()) {
                        item(key = "hdr_unread") { SectionLabel("Unread") }
                        items(unreadTasks, key = { "unread_${it.id}" }) { task ->
                            TaskListRow(
                                task = task,
                                projectName = projectMap[task.projectId]?.name ?: "Workspace",
                                onClick = { onOpenTask(task.id) },
                                onTogglePin = { onTogglePin(task) }
                            )
                        }
                    }

                    if (runningTasks.isNotEmpty()) {
                        item(key = "hdr_running") { SectionLabel("Running") }
                        items(runningTasks, key = { "run_${it.id}" }) { task ->
                            TaskListRow(
                                task = task,
                                projectName = projectMap[task.projectId]?.name ?: "Workspace",
                                onClick = { onOpenTask(task.id) },
                                onTogglePin = { onTogglePin(task) }
                            )
                        }
                    }

                    if (waitingTasks.isNotEmpty()) {
                        item(key = "hdr_waiting") { SectionLabel("Waiting for approval") }
                        items(waitingTasks, key = { "wait_${it.id}" }) { task ->
                            TaskListRow(
                                task = task,
                                projectName = projectMap[task.projectId]?.name ?: "Workspace",
                                onClick = { onOpenTask(task.id) },
                                onTogglePin = { onTogglePin(task) }
                            )
                        }
                    }

                    if (idleTasks.isNotEmpty()) {
                        item(key = "hdr_idle") { SectionLabel("Idle & Recent activity") }
                        items(idleTasks, key = { "idle_${it.id}" }) { task ->
                            TaskListRow(
                                task = task,
                                projectName = projectMap[task.projectId]?.name ?: "Workspace",
                                onClick = { onOpenTask(task.id) },
                                onTogglePin = { onTogglePin(task) }
                            )
                        }
                    }
                }
            }
        }

        // Bottom floating prompt composer + Search button positioned above floating 4-tab bar
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(start = horizontalGutter, end = horizontalGutter, bottom = if (expandedLayout) 20.dp else 84.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LiquidGlassSurface(
                shape = RoundedCornerShape(28.dp),
                elevation = 8.dp,
                modifier = Modifier
                    .weight(1f)
                    .clickable { onOpenNewTask("") }
                    .testTag("home_floating_composer")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "New task",
                        tint = ext.textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Ask anything, or start a run",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ext.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            LiquidGlassSurface(
                shape = RoundedCornerShape(28.dp),
                elevation = 8.dp,
                modifier = Modifier.testTag("home_search_button")
            ) {
                IconButton(
                    onClick = { showSearchBar = !showSearchBar },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = "Search tasks",
                        tint = if (showSearchBar) ext.accentBlue else ext.textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AgentOverviewMetric(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val ext = LocalAirCodeColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(ext.subtleSurface)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            color = ext.textPrimary,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = ext.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    val ext = LocalAirCodeColors.current
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = ext.textSecondary,
        modifier = Modifier.padding(top = 16.dp, bottom = 6.dp)
    )
}

@Composable
private fun TaskListRow(
    task: AgentTaskEntity,
    projectName: String,
    onClick: () -> Unit,
    onTogglePin: () -> Unit
) {
    val ext = LocalAirCodeColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("task_row_${task.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = ext.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.PhoneAndroid,
                        contentDescription = null,
                        tint = ext.textSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    val subtitle = buildString {
                        append("On-Device · ")
                        append(projectName)
                        if (task.status == TaskStatus.RUNNING || task.status == TaskStatus.WAITING_APPROVAL) {
                            if (task.currentActivitySummary.isNotBlank()) {
                                append(" · ")
                                append(task.currentActivitySummary)
                            }
                        }
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (task.hasUnreadUpdates) {
                    TaskStatusDot(status = task.status, hasUnread = true)
                    Spacer(modifier = Modifier.width(6.dp))
                }
                val statusLabel = when (task.status) {
                    TaskStatus.RUNNING -> "Running"
                    TaskStatus.WAITING_APPROVAL -> "Needs approval"
                    TaskStatus.FAILED -> "Failed"
                    TaskStatus.COMPLETED -> "Completed"
                    TaskStatus.STOPPED -> "Stopped"
                    TaskStatus.IDLE -> ""
                }
                if (statusLabel.isNotBlank()) {
                    val statusColor = when (task.status) {
                        TaskStatus.RUNNING -> ext.accentBlue
                        TaskStatus.WAITING_APPROVAL -> ext.statusWarning
                        TaskStatus.FAILED -> ext.statusDanger
                        TaskStatus.COMPLETED -> ext.statusSuccess
                        TaskStatus.STOPPED -> ext.textSecondary
                        TaskStatus.IDLE -> ext.textSecondary
                    }
                    val statusBackground = when (task.status) {
                        TaskStatus.RUNNING -> ext.accentBlueTint
                        TaskStatus.WAITING_APPROVAL -> ext.statusWarning.copy(alpha = 0.12f)
                        TaskStatus.FAILED -> ext.statusDanger.copy(alpha = 0.12f)
                        TaskStatus.COMPLETED -> ext.statusSuccess.copy(alpha = 0.12f)
                        TaskStatus.STOPPED -> ext.subtleSurface
                        TaskStatus.IDLE -> ext.subtleSurface
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = statusBackground
                    ) {
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = statusColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                        )
                    }
                } else {
                    Text(
                        text = formatRelativeTime(task.updatedAt),
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.textSecondary
                    )
                }

                IconButton(
                    onClick = onTogglePin,
                    modifier = Modifier.testTag("pin_task_${task.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PushPin,
                        contentDescription = if (task.isPinned) "Unpin task" else "Pin task",
                        tint = if (task.isPinned) ext.accentBlue else ext.textSecondary.copy(alpha = 0.45f),
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }
        HorizontalDivider(thickness = 0.6.dp, color = ext.hairlineBorder)
    }
}

@Composable
private fun HomeEmptyState(
    hasProjects: Boolean,
    onCreateProject: () -> Unit,
    onStartTask: () -> Unit
) {
    val ext = LocalAirCodeColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 56.dp, bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = CircleShape,
            color = ext.subtleSurface,
            modifier = Modifier.size(56.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (hasProjects) Icons.Outlined.CloudOff else Icons.Outlined.Folder,
                    contentDescription = null,
                    tint = ext.textSecondary,
                    modifier = Modifier.size(26.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = if (hasProjects) "No agent runs yet" else "Create your first workspace",
            style = MaterialTheme.typography.titleLarge,
            color = ext.textPrimary
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (hasProjects) {
                "Describe a task to start an agent run in this project."
            } else {
                "Create a local project or clone a Git repository to start building with Air Code."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = ext.textSecondary
        )
        Spacer(modifier = Modifier.height(16.dp))
        TextButton(onClick = if (hasProjects) onStartTask else onCreateProject) {
            Text(if (hasProjects) "Start a new task" else "Open Projects")
        }
    }
}
