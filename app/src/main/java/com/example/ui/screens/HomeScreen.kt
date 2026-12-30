package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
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
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
import com.example.data.local.AgentTaskEntity
import com.example.data.local.ProjectEntity
import com.example.data.local.TaskStatus
import com.example.data.security.ComposerMode
import com.example.ui.TaskFilter
import com.example.ui.components.AirComposer
import com.example.ui.components.AirComposerAction
import com.example.ui.components.AirComposerSuggestion
import com.example.ui.components.AirCodeMark
import com.example.ui.components.AirButton
import com.example.ui.components.AirButtonStyle
import com.example.ui.components.AirIconButton
import com.example.ui.components.AirSelectorPill
import com.example.ui.components.formatRelativeTime
import com.example.ui.theme.AirCodeCorners
import com.example.ui.theme.AirCodeSpace
import com.example.ui.theme.AirCodeType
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
    modelLabel: String,
    composerMode: ComposerMode,
    onUpdateComposerMode: (ComposerMode) -> Unit,
    onApprovePlan: () -> Unit = {},
    onListProjectFiles: suspend (String) -> List<String>,
    onImportFile: (ProjectEntity, Uri) -> Unit,
    onSelectWorkspaceFilter: (String?) -> Unit,
    onSelectFilter: (TaskFilter) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onOpenTask: (String) -> Unit,
    onTogglePin: (AgentTaskEntity) -> Unit,
    onArchiveTask: (AgentTaskEntity) -> Unit,
    onDeleteTask: (AgentTaskEntity) -> Unit,
    onRenameTask: (AgentTaskEntity, String) -> Unit,
    onOpenNewTask: (String) -> Unit,
    onOpenProjects: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalAirCodeColors.current
    val projectMap = remember(projects) { projects.associateBy { it.id } }
    var workspaceSheet by remember { mutableStateOf(false) }
    var sortSheet by remember { mutableStateOf(false) }
    var taskToRename by remember { mutableStateOf<AgentTaskEntity?>(null) }
    var taskToDelete by remember { mutableStateOf<AgentTaskEntity?>(null) }
    var renameTitle by remember { mutableStateOf("") }
    var composerText by rememberSaveable { mutableStateOf("") }
    var homeAttachment by rememberSaveable { mutableStateOf<String?>(null) }
    var projectFilePaths by remember(selectedWorkspaceId) { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(selectedWorkspaceId) {
        projectFilePaths = selectedWorkspaceId?.let { id -> projectMap[id]?.rootPath?.let { root -> runCatching { onListProjectFiles(root) }.getOrDefault(emptyList()) } }.orEmpty()
    }
    val mentionStart = composerText.lastIndexOf('@').takeIf { it >= 0 && (it == 0 || composerText[it - 1].isWhitespace()) }
    val mentionQuery = mentionStart?.let { composerText.substring(it + 1).takeWhile { ch -> !ch.isWhitespace() } }
    val composerSuggestions = when {
        composerText.startsWith("/") && !composerText.contains(" ") -> listOf("/model", "/clear").filter { it.startsWith(composerText, true) }.map { AirComposerSuggestion(it, if (it == "/model") "Choose a model" else "Clear this prompt") }
        mentionStart != null && composerText.substring(mentionStart + 1).none { it.isWhitespace() } -> projectFilePaths.filter { it.contains(mentionQuery.orEmpty(), true) }.take(8).map { AirComposerSuggestion(it, "Project file") }
        else -> emptyList()
    }
    val query = searchQuery
    var sort by rememberSaveable { mutableStateOf(HomeSort.UPDATED) }
    val selectedProject = selectedWorkspaceId?.let { projectMap[it] }
    val homeAttachmentPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val project = selectedProject
        if (uri != null && project != null) {
            onImportFile(project, uri)
            homeAttachment = uri.lastPathSegment?.substringAfterLast('/') ?: "Attached file"
        }
    }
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
    val needsApproval = remember(shown) { shown.filter { it.status == TaskStatus.WAITING_APPROVAL } }
    val running = remember(shown) { shown.filter { it.status == TaskStatus.RUNNING } }
    val finished = remember(shown) {
        shown.filter { it.status != TaskStatus.WAITING_APPROVAL && it.status != TaskStatus.RUNNING }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ext.canvas)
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
                Spacer(Modifier.width(AirCodeSpace.x2))
                Box(Modifier.weight(1f)) {
                    AirSelectorPill(
                        label = workspaceName,
                        onClick = { workspaceSheet = true },
                        modifier = Modifier.testTag("home_workspace_selector"),
                        trailing = { Image(painter = rememberVectorPainter(Icons.Outlined.KeyboardArrowDown), contentDescription = null, modifier = Modifier.size(18.dp), colorFilter = ColorFilter.tint(ext.textSecondary)) }
                    )
                }
                AirIconButton("Sort and search", { sortSheet = true }, modifier = Modifier.testTag("home_filter_button")) {
                    Image(painter = rememberVectorPainter(Icons.Outlined.FilterList), contentDescription = "Sort and search", colorFilter = ColorFilter.tint(ext.textPrimary))
                }
                AirIconButton("Profile", onOpenProfile) {
                    Image(painter = rememberVectorPainter(Icons.Outlined.Person), contentDescription = "Profile", colorFilter = ColorFilter.tint(ext.textPrimary))
                }
            }

            if (!hasAnyCredential) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = AirCodeSpace.x3)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(AirCodeCorners.card))
                        .background(ext.subtleSurface)
                        .border(1.dp, ext.hairlineBorder, RoundedCornerShape(AirCodeCorners.card))
                        .clickable(role = Role.Button, onClick = onOpenSettings)
                        .padding(horizontal = AirCodeSpace.x3, vertical = AirCodeSpace.x3)
                        .testTag("setup_api_key_banner"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AirText("Connect a model provider", modifier = Modifier.weight(1f), color = ext.textPrimary, fontWeight = FontWeight.Medium)
                    AirText("Set up", color = ext.accentBlue, fontWeight = FontWeight.SemiBold)
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(vertical = AirCodeSpace.x4),
                verticalArrangement = Arrangement.spacedBy(AirCodeSpace.x1)
            ) {
                if (shown.isEmpty()) {
                    item(key = "empty") {
                        Column(
                            modifier = Modifier.fillParentMaxSize().padding(horizontal = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(RoundedCornerShape(AirCodeCorners.sheet))
                                    .background(ext.subtleSurface)
                                    .border(1.dp, ext.hairlineBorder, RoundedCornerShape(AirCodeCorners.sheet)),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    painter = rememberVectorPainter(Icons.Outlined.Folder),
                                    contentDescription = null,
                                    modifier = Modifier.size(28.dp),
                                    colorFilter = ColorFilter.tint(ext.textSecondary)
                                )
                            }
                            Spacer(Modifier.height(AirCodeSpace.x6))
                            AirText(
                                when {
                                    query.isNotBlank() -> "No titles match"
                                    selectedWorkspaceId != null -> "This workspace is empty"
                                    else -> "No conversations yet"
                                },
                                color = ext.textPrimary,
                                style = AirCodeType.heading,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(AirCodeSpace.x2))
                            AirText(
                                if (query.isNotBlank()) "Try a different search term." else "Start a conversation to give your workspace some momentum.",
                                style = AirCodeType.body.copy(color = ext.textSecondary, textAlign = TextAlign.Center)
                            )
                            if (query.isBlank()) {
                                Spacer(Modifier.height(20.dp))
                                AirButton("New conversation", { onOpenNewTask("") }, modifier = Modifier.testTag("home_empty_create_button"))
                            }
                        }
                    }
                }
                if (needsApproval.isNotEmpty()) {
                    item(key = "section_needs_approval") {
                        AirText(
                            "Needs approval",
                            modifier = Modifier.fillMaxWidth().padding(start = 10.dp, top = AirCodeSpace.x6, bottom = AirCodeSpace.x1),
                            color = ext.textSecondary,
                            style = AirCodeType.small
                        )
                    }
                    items(needsApproval, key = { it.id }) { task ->
                    ConversationRow(
                        task = task,
                        projectName = projectMap[task.projectId]?.name ?: "No project",
                        onClick = { onOpenTask(task.id) },
                        onTogglePin = { onTogglePin(task) },
                        onRename = { taskToRename = task; renameTitle = task.title },
                        onArchive = { onArchiveTask(task) },
                        onDelete = { taskToDelete = task }
                    )
                    }
                }
                if (running.isNotEmpty()) {
                    item(key = "section_running") {
                        AirText(
                            "Running",
                            modifier = Modifier.fillMaxWidth().padding(start = 10.dp, top = AirCodeSpace.x6, bottom = AirCodeSpace.x1),
                            color = ext.textSecondary,
                            style = AirCodeType.small
                        )
                    }
                    items(running, key = { it.id }) { task ->
                    ConversationRow(
                        task = task,
                        projectName = projectMap[task.projectId]?.name ?: "No project",
                        onClick = { onOpenTask(task.id) },
                        onTogglePin = { onTogglePin(task) },
                        onRename = { taskToRename = task; renameTitle = task.title },
                        onArchive = { onArchiveTask(task) },
                        onDelete = { taskToDelete = task }
                    )
                    }
                }
                if (finished.isNotEmpty()) {
                    item(key = "section_finished") {
                        AirText(
                            "Finished",
                            modifier = Modifier.fillMaxWidth().padding(start = 10.dp, top = AirCodeSpace.x6, bottom = AirCodeSpace.x1),
                            color = ext.textSecondary,
                            style = AirCodeType.small
                        )
                    }
                    items(finished, key = { it.id }) { task ->
                    ConversationRow(
                        task = task,
                        projectName = projectMap[task.projectId]?.name ?: "No project",
                        onClick = { onOpenTask(task.id) },
                        onTogglePin = { onTogglePin(task) },
                        onRename = { taskToRename = task; renameTitle = task.title },
                        onArchive = { onArchiveTask(task) },
                        onDelete = { taskToDelete = task }
                    )
                    }
                }
            }

            AirComposer(
                value = composerText,
                onValueChange = { composerText = it },
                modelLabel = modelLabel,
                mode = composerMode,
                onModeChange = onUpdateComposerMode,
                onApprovePlan = onApprovePlan,
                onModelClick = onOpenSettings,
                onAction = { action ->
                    when (action) {
                        AirComposerAction.ATTACH_FILE -> if (selectedProject != null) homeAttachmentPicker.launch(arrayOf("*/*")) else onOpenNewTask(composerText)
                        AirComposerAction.MENTION_FILE -> composerText += "@"
                        AirComposerAction.SLASH_COMMAND -> composerText = "/"
                    }
                },
                onSend = {
                    if (composerText.isNotBlank() || homeAttachment != null) {
                        val prompt = buildString {
                            append(composerText)
                            homeAttachment?.let { append("\n@").append(it) }
                        }
                        onOpenNewTask(prompt)
                        composerText = ""
                        homeAttachment = null
                    }
                },
                onStop = {},
                placeholder = "Start a new conversation...",
                attachmentLabels = listOfNotNull(homeAttachment),
                onRemoveAttachment = { homeAttachment = null },
                suggestions = composerSuggestions,
                onSuggestionClick = { suggestion ->
                    when (suggestion.value) {
                        "/model" -> { composerText = ""; onOpenSettings() }
                        "/clear" -> composerText = ""
                        else -> {
                            val start = mentionStart ?: return@AirComposer
                            val end = start + 1 + (mentionQuery?.length ?: 0)
                            composerText = composerText.substring(0, start) + "@${suggestion.value} " + composerText.substring(end)
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().testTag("home_quick_prompt")
            )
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
        HomeSheet("Sort and search", onDismiss = { sortSheet = false; onSearchQueryChange("") }) {
            AirSearchField(query, onSearchQueryChange, "Search titles")
            if (query.isNotBlank()) {
                shown.forEach { task ->
                    SheetItem(task.title, false) {
                        sortSheet = false
                        onSearchQueryChange("")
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

    taskToRename?.let { task ->
        HomeActionDialog(
            title = "Rename conversation",
            onDismiss = { taskToRename = null },
            content = {
                BasicTextField(
                    value = renameTitle,
                    onValueChange = { renameTitle = it },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    textStyle = TextStyle(color = ext.textPrimary, fontSize = AirCodeType.body.fontSize),
                    cursorBrush = SolidColor(ext.accentBlue),
                    modifier = Modifier.fillMaxWidth().padding(12.dp)
                )
            },
            confirmLabel = "Save",
            onConfirm = {
                onRenameTask(task, renameTitle)
                taskToRename = null
            },
            confirmEnabled = renameTitle.trim().isNotEmpty()
        )
    }

    taskToDelete?.let { task ->
        HomeActionDialog(
            title = "Delete conversation?",
            message = "This permanently deletes the conversation and its history. Project files are not deleted.",
            onDismiss = { taskToDelete = null },
            confirmLabel = "Delete",
            destructive = true,
            onConfirm = {
                onDeleteTask(task)
                taskToDelete = null
            }
        )
    }
}



@Composable
private fun AirText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = LocalAirCodeColors.current.textPrimary,
    fontSize: androidx.compose.ui.unit.TextUnit = AirCodeType.body.fontSize,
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
            textAlign = textAlign ?: TextAlign.Start
        ),
        maxLines = maxLines,
        overflow = overflow
    )
}

@Composable
private fun AirSearchField(value: String, onValueChange: (String) -> Unit, placeholder: String) {
    val colors = LocalAirCodeColors.current
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(AirCodeCorners.card))
            .background(colors.insetSurface).border(1.dp, colors.hairlineBorder, RoundedCornerShape(AirCodeCorners.card))
            .padding(horizontal = AirCodeSpace.x3, vertical = AirCodeSpace.x3),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            cursorBrush = SolidColor(colors.accentBlue),
            textStyle = androidx.compose.ui.text.TextStyle(color = colors.textPrimary, fontSize = AirCodeType.body.fontSize),
            modifier = Modifier.weight(1f),
            decorationBox = { inner ->
                if (value.isEmpty()) AirText(placeholder, color = colors.textSecondary, fontSize = AirCodeType.body.fontSize)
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
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.28f)).clickable(onClick = onDismiss), contentAlignment = Alignment.BottomCenter) {
            Column(
                modifier = Modifier.fillMaxWidth().widthIn(max = 600.dp).clip(RoundedCornerShape(topStart = AirCodeCorners.sheet, topEnd = AirCodeCorners.sheet))
                    .background(LocalAirCodeColors.current.raisedSurface).clickable(onClick = {}).navigationBarsPadding()
                    .verticalScroll(rememberScrollState()).padding(horizontal = AirCodeSpace.x4).padding(top = AirCodeSpace.x3, bottom = AirCodeSpace.x6)
            ) {
                Box(Modifier.align(Alignment.CenterHorizontally).size(width = 36.dp, height = 4.dp).clip(CircleShape).background(LocalAirCodeColors.current.hairlineBorder))
                Spacer(Modifier.height(AirCodeSpace.x4))
                AirText(title, color = LocalAirCodeColors.current.textPrimary, style = AirCodeType.heading)
                Spacer(Modifier.height(AirCodeSpace.x3))
                content()
            }
        }
    }
}

@Composable
private fun SheetItem(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(AirCodeCorners.small)).clickable(onClick = onClick).heightIn(min = 56.dp).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AirText(label, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (selected) {
            Image(
                painter = rememberVectorPainter(Icons.Outlined.Check),
                contentDescription = "Selected",
                modifier = Modifier.size(18.dp),
                colorFilter = ColorFilter.tint(LocalAirCodeColors.current.accentBlue)
            )
        }
    }
}

@Composable
private fun ConversationRow(
    task: AgentTaskEntity,
    projectName: String,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    onRename: () -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit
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
            .clickable(role = Role.Button, onClick = onClick)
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
                        painter = rememberVectorPainter(if (task.isPinned) Icons.Outlined.PushPin else Icons.Outlined.Folder),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        colorFilter = ColorFilter.tint(ext.textSecondary)
                    )
                }
                Spacer(Modifier.width(6.dp))
                AirText(
                    "$projectName, $status",
                    style = TextStyle(color = ext.textSecondary, fontSize = AirCodeType.body.fontSize, lineHeight = AirCodeType.body.lineHeight),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Box {
            AirIconButton("More options", { menu = true }, modifier = Modifier.testTag("pin_task_${task.id}")) {
                Image(painter = rememberVectorPainter(Icons.Outlined.MoreVert), contentDescription = "More options", colorFilter = ColorFilter.tint(ext.textSecondary))
            }
            if (menu) {
                Popup(alignment = Alignment.TopEnd, onDismissRequest = { menu = false }, properties = PopupProperties(focusable = true)) {
                    Column(
                        modifier = Modifier.padding(4.dp).width(208.dp)
                            .clip(RoundedCornerShape(AirCodeCorners.card)).background(ext.raisedSurface)
                            .border(1.dp, ext.hairlineBorder, RoundedCornerShape(14.dp))
                            .padding(vertical = 6.dp)
                    ) {
                        ConversationMenuItem("Rename") { menu = false; onRename() }
                        ConversationMenuItem(if (task.isPinned) "Unpin" else "Pin") { menu = false; onTogglePin() }
                        ConversationMenuItem("Archive") { menu = false; onArchive() }
                        ConversationMenuItem("Delete", destructive = true) { menu = false; onDelete() }
                    }
                }
            }
        }
    }
}


@Composable
private fun ConversationMenuItem(
    label: String,
    destructive: Boolean = false,
    onClick: () -> Unit
) {
    val colors = LocalAirCodeColors.current
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AirText(label, color = if (destructive) colors.statusDanger else colors.textPrimary)
    }
}

@Composable
private fun HomeActionDialog(
    title: String,
    onDismiss: () -> Unit,
    confirmLabel: String,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    message: String? = null,
    destructive: Boolean = false,
    confirmEnabled: Boolean = true,
    content: (@Composable () -> Unit)? = null
) {
    val colors = LocalAirCodeColors.current
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(AirCodeCorners.sheet))
                .background(colors.raisedSurface).border(1.dp, colors.hairlineBorder, RoundedCornerShape(AirCodeCorners.sheet))
                .padding(AirCodeSpace.x4),
            verticalArrangement = Arrangement.spacedBy(AirCodeSpace.x3)
        ) {
            AirText(title, style = AirCodeType.heading)
            message?.let { AirText(it, color = colors.textSecondary) }
            content?.invoke()
            Row(horizontalArrangement = Arrangement.spacedBy(AirCodeSpace.x2), modifier = Modifier.align(Alignment.End)) {
                AirButton("Cancel", onDismiss, style = AirButtonStyle.QUIET)
                AirButton(
                    confirmLabel,
                    onConfirm,
                    enabled = confirmEnabled,
                    style = if (destructive) AirButtonStyle.DANGER else AirButtonStyle.PRIMARY
                )
            }
        }
    }
}
