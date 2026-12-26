package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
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
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
import com.example.data.local.AgentTaskEntity
import com.example.data.local.ProjectEntity
import com.example.data.local.TaskStatus
import com.example.ui.TaskFilter
import com.example.ui.components.AirCodeMark
import com.example.ui.components.AirButton
import com.example.ui.components.AirButtonStyle
import com.example.ui.components.AirIconButton
import com.example.ui.components.AirSelectorPill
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
            .background(if (ext.isDark) Color(0xFF101318) else Color(0xFFF4F6FA))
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
                    AirSelectorPill(
                        label = workspaceName,
                        onClick = { workspaceSheet = true },
                        modifier = Modifier.testTag("home_workspace_selector"),
                        trailing = { Image(painter = rememberVectorPainter(Icons.Rounded.KeyboardArrowDown), contentDescription = null, modifier = Modifier.size(18.dp), colorFilter = ColorFilter.tint(ext.textSecondary)) }
                    )
                }
                AirIconButton("Sort and search", { sortSheet = true }, modifier = Modifier.testTag("home_filter_button")) {
                    Image(painter = rememberVectorPainter(Icons.Outlined.FilterList), contentDescription = "Sort and search", colorFilter = ColorFilter.tint(ext.textPrimary))
                }
                AirIconButton("Profile", onOpenSettings) {
                    Image(painter = rememberVectorPainter(Icons.Outlined.Person), contentDescription = "Profile", colorFilter = ColorFilter.tint(ext.textPrimary))
                }
            }

            if (!hasAnyCredential) {
                AirButton("Add a model provider key to start", onOpenSettings, style = AirButtonStyle.SECONDARY, modifier = Modifier.testTag("setup_api_key_banner"))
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
                            Image(painter = rememberVectorPainter(Icons.Outlined.Folder), contentDescription = null, colorFilter = ColorFilter.tint(ext.textSecondary))
                            Spacer(Modifier.height(12.dp))
                            AirText(
                                when {
                                    query.isNotBlank() -> "No titles match"
                                    selectedWorkspaceId != null -> "No conversations in this project yet"
                                    else -> "No conversations yet"
                                },
                                color = ext.textPrimary
                            )
                            if (query.isBlank()) {
                                AirText(
                                    "Conversations appear here after you start working.",
                                    style = TextStyle(color = ext.textSecondary, fontSize = 13.sp, lineHeight = 18.sp)
                                )
                                Spacer(Modifier.height(16.dp))
                                AirButton("Create a conversation", { onOpenNewTask("") })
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
            Box(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
                    .background(ext.raisedSurface).border(1.dp, ext.hairlineBorder, RoundedCornerShape(24.dp))
                    .clickable(onClick = { onOpenNewTask("") }).testTag("home_quick_prompt")
            ) {
                Row(
                    modifier = Modifier.padding(4.dp).heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        Image(painter = rememberVectorPainter(Icons.Rounded.Add), contentDescription = "New task", colorFilter = ColorFilter.tint(ext.textPrimary))
                    }
                    Spacer(Modifier.width(8.dp))
                    AirText("Start a new conversation", color = ext.textSecondary)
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
            AirSearchField(query, { query = it }, "Search titles")
            if (query.isNotBlank()) {
                shown.forEach { task ->
                    SheetItem(task.title, false) {
                        sortSheet = false
                        query = ""
                        onOpenTask(task.id)
                    }
                }
                if (shown.isEmpty()) AirText("No titles match", color = ext.textSecondary)
            }
            HomeSort.entries.forEach { option ->
                SheetItem(option.label, option == sort) { sort = option }
            }
        }
    }
}



@Composable
private fun AirText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = LocalAirCodeColors.current.textPrimary,
    fontSize: androidx.compose.ui.unit.TextUnit = 14.sp,
    fontWeight: FontWeight = FontWeight.Normal,
    lineHeight: androidx.compose.ui.unit.TextUnit = androidx.compose.ui.unit.TextUnit.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    textAlign: TextAlign? = null,
    style: TextStyle? = null
) {
    androidx.compose.foundation.text.BasicText(
        text = text,
        modifier = modifier,
        style = style ?: TextStyle(
            color = color,
            fontSize = fontSize,
            fontWeight = fontWeight,
            lineHeight = lineHeight,
            textAlign = textAlign
        ),
        maxLines = maxLines,
        overflow = overflow
    )
}

@Composable
private fun AirSearchField(value: String, onValueChange: (String) -> Unit, placeholder: String) {
    val colors = LocalAirCodeColors.current
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .background(colors.insetSurface).border(1.dp, colors.hairlineBorder, RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            cursorBrush = SolidColor(colors.accentBlue),
            textStyle = androidx.compose.ui.text.TextStyle(color = colors.textPrimary, fontSize = 15.sp),
            modifier = Modifier.weight(1f),
            decorationBox = { inner ->
                if (value.isEmpty()) AirText(placeholder, color = colors.textSecondary, fontSize = 15.sp)
                inner()
            }
        )
    }
}

@Composable
private fun HomeSheet(
    title: String,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.28f)), contentAlignment = Alignment.BottomCenter) {
            Column(
                modifier = Modifier.fillMaxWidth().widthIn(max = 600.dp).clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .background(LocalAirCodeColors.current.raisedSurface).navigationBarsPadding()
                    .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 12.dp, bottom = 24.dp)
            ) {
                Box(Modifier.align(Alignment.CenterHorizontally).size(width = 36.dp, height = 4.dp).clip(CircleShape).background(LocalAirCodeColors.current.hairlineBorder))
                Spacer(Modifier.height(18.dp))
                AirText(title, color = LocalAirCodeColors.current.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(12.dp))
                content()
            }
        }
    }
}

@Composable
private fun SheetItem(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).heightIn(min = 56.dp).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AirText(label, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (selected) AirText("✓")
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
            AirText(task.title, color = ext.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (task.status == TaskStatus.RUNNING) {
                    androidx.compose.foundation.Canvas(Modifier.size(14.dp)) {
                        drawArc(ext.accentBlue, -90f, 260f, false, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round))
                    }
                } else {
                    Image(
                        painter = rememberVectorPainter(if (task.isPinned) Icons.Rounded.PushPin else Icons.Outlined.Folder),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        colorFilter = ColorFilter.tint(ext.textSecondary)
                    )
                }
                Spacer(Modifier.width(6.dp))
                AirText(
                    "$projectName, $status",
                    style = TextStyle(color = ext.textSecondary, fontSize = 13.sp, lineHeight = 18.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Box {
            AirIconButton("More options", { menu = true }, modifier = Modifier.testTag("pin_task_${task.id}")) {
                Image(painter = rememberVectorPainter(Icons.Rounded.MoreVert), contentDescription = "More options", colorFilter = ColorFilter.tint(ext.textSecondary))
            }
            if (menu) {
                Popup(alignment = Alignment.TopEnd, onDismissRequest = { menu = false }, properties = PopupProperties(focusable = true)) {
                    Row(
                        modifier = Modifier.padding(8.dp).clip(RoundedCornerShape(14.dp)).background(ext.raisedSurface)
                            .border(1.dp, ext.hairlineBorder, RoundedCornerShape(14.dp)).clickable { menu = false; onTogglePin() }
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) { AirText(if (task.isPinned) "Unpin" else "Pin", color = ext.textPrimary) }
                }
            }
        }
    }
}
