package com.example.ui.screens

import com.example.ui.components.AirText
import com.example.ui.components.AirLoadingIndicator
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Delete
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
import kotlin.math.roundToInt
import com.example.data.local.AgentTaskEntity
import com.example.data.local.ProjectEntity
import com.example.data.local.TaskStatus
import com.example.data.security.ComposerMode
import com.example.ui.TaskFilter
import com.example.ui.components.AirChip
import com.example.ui.components.AirComposerProjectOption
import com.example.ui.components.AirAnchoredPopup
import com.example.ui.components.AirPopupItem
import com.example.ui.components.AirCodeMark
import com.example.ui.components.AirButton
import com.example.ui.components.AirButtonStyle
import com.example.ui.components.AirIconButton
import com.example.ui.components.AirSelectorPill
import com.example.ui.components.airPressScale
import com.example.ui.components.formatRelativeTime
import com.example.ui.components.rememberReducedMotion
import com.example.ui.theme.AirCodeCorners
import com.example.ui.theme.AirCodeSpace
import com.example.ui.theme.AirCodeType
import com.example.ui.theme.LocalAirCodeColors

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
    isLoading: Boolean = false,
    loadError: String? = null,
    onRetryLoad: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val ext = LocalAirCodeColors.current
    val projectMap = remember(projects) { projects.associateBy { it.id } }
    var workspaceSheet by remember { mutableStateOf(false) }
    var filterSheet by remember { mutableStateOf(false) }
    var searchExpanded by rememberSaveable { mutableStateOf(searchQuery.isNotEmpty()) }
    var taskToRename by remember { mutableStateOf<AgentTaskEntity?>(null) }
    var taskToDelete by remember { mutableStateOf<AgentTaskEntity?>(null) }
    var renameTitle by remember { mutableStateOf("") }
    val query = searchQuery
    val workspaceName = selectedWorkspaceId?.let { projectMap[it]?.name } ?: "All workspaces"

    // One flat list, pinned first. Search matches titles only.
    val shown = remember(tasks) {
        tasks.sortedByDescending { it.updatedAt }
    }
    val pinned = remember(shown) { shown.filter { it.isPinned } }
    val unpinned = remember(shown) { shown.filterNot { it.isPinned } }
    val needsApproval = remember(unpinned) { unpinned.filter { it.status == TaskStatus.WAITING_APPROVAL } }
    val running = remember(unpinned) { unpinned.filter { it.status == TaskStatus.RUNNING } }
    val finished = remember(unpinned) {
        unpinned.filter { it.status != TaskStatus.WAITING_APPROVAL && it.status != TaskStatus.RUNNING }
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
            Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                AirCodeMark(size = 28.dp)
                Spacer(Modifier.width(AirCodeSpace.x2))
                Box(Modifier.weight(1f).widthIn(max = 180.dp)) {
                    AirChip(
                        label = workspaceName,
                        modifier = Modifier.fillMaxWidth().testTag("home_workspace_selector"),
                        showChevron = true,
                        onClick = { workspaceSheet = true }
                    )
                    AirAnchoredPopup(workspaceSheet, { workspaceSheet = false }, "Workspace", maxHeight = 420.dp) {
                        AirPopupItem("All workspaces", selectedWorkspaceId == null) { onSelectWorkspaceFilter(null); workspaceSheet = false }
                        projects.forEach { project ->
                            AirPopupItem(project.name, selectedWorkspaceId == project.id) { onSelectWorkspaceFilter(project.id); workspaceSheet = false }
                        }
                        AirPopupItem("Add or clone a project") { workspaceSheet = false; onOpenProjects() }
                    }
                }
                Box(
                    Modifier.size(48.dp).clip(CircleShape)
                        .clickable(role = Role.Button, onClick = { filterSheet = true }),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        Modifier.size(36.dp).clip(CircleShape).background(ext.fill),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(painter = rememberVectorPainter(Icons.Outlined.FilterList), contentDescription = "Filter conversations", modifier = Modifier.size(20.dp), colorFilter = ColorFilter.tint(ext.text))
                    }
                    AirAnchoredPopup(filterSheet, { filterSheet = false }, "Filter conversations", alignEnd = true, maxHeight = 360.dp) {
                        TaskFilter.entries.forEach { option ->
                            AirPopupItem(option.label, selected = option == activeFilter) {
                                onSelectFilter(option)
                                filterSheet = false
                            }
                        }
                    }
                }
                Box(
                    Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onOpenProfile),
                    contentAlignment = Alignment.Center
                ) {
                    Box(Modifier.size(36.dp).clip(CircleShape).background(ext.fill), contentAlignment = Alignment.Center) {
                        Image(painter = rememberVectorPainter(Icons.Outlined.Person), contentDescription = "Profile", modifier = Modifier.size(20.dp), colorFilter = ColorFilter.tint(ext.text))
                    }
                }
            }

            if (isLoading) {
                HomeDataStateContent(
                    message = "Loading conversations…",
                    loading = true,
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )
            } else if (loadError != null) {
                HomeDataStateContent(
                    message = loadError,
                    loading = false,
                    onRetry = onRetryLoad,
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )
            } else {
                val reducedMotion = rememberReducedMotion()
                val itemFadeInSpec = if (reducedMotion) snap<Float>() else tween<Float>(180)
                val itemPlaceSpec = if (reducedMotion) snap<androidx.compose.ui.unit.IntOffset>() else spring<androidx.compose.ui.unit.IntOffset>(dampingRatio = 0.86f, stiffness = 420f)
                val itemFadeOutSpec = if (reducedMotion) snap<Float>() else tween<Float>(130)
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(vertical = AirCodeSpace.x4),
                    verticalArrangement = Arrangement.spacedBy(AirCodeSpace.x1)
                ) {
                    if (shown.isEmpty()) {
                        item(key = "empty") {
                            Column(
                                modifier = Modifier
                                    .animateItem(
                                        fadeInSpec = itemFadeInSpec,
                                        placementSpec = itemPlaceSpec,
                                        fadeOutSpec = itemFadeOutSpec
                                    )
                                    .fillParentMaxSize()
                                    .padding(horizontal = 24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                AirCodeMark(size = 48.dp)
                                Spacer(Modifier.height(24.dp))
                                AirText(
                                    if (query.isNotBlank()) "No conversations found" else "No conversations yet",
                                    color = ext.textPrimary,
                                    style = AirCodeType.heading,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(Modifier.height(8.dp))
                                AirText(
                                    if (query.isNotBlank()) "Try a different search." else "Start a conversation to get things moving.",
                                    style = AirCodeType.secondary.copy(color = ext.textSecondary),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                    if (pinned.isNotEmpty()) {
                        item(key = "section_pinned") {
                            HomeSectionLabel(
                                "Pinned",
                                modifier = Modifier.animateItem(
                                    fadeInSpec = itemFadeInSpec,
                                    placementSpec = itemPlaceSpec,
                                    fadeOutSpec = itemFadeOutSpec
                                )
                            )
                        }
                        items(pinned, key = { it.id }) { task ->
                            ConversationRow(
                                task,
                                projectMap[task.projectId]?.name ?: "No project",
                                { onOpenTask(task.id) },
                                { onTogglePin(task) },
                                { taskToRename = task; renameTitle = task.title },
                                { onArchiveTask(task) },
                                { taskToDelete = task },
                                modifier = Modifier.animateItem(
                                    fadeInSpec = itemFadeInSpec,
                                    placementSpec = itemPlaceSpec,
                                    fadeOutSpec = itemFadeOutSpec
                                )
                            )
                        }
                    }
                    if (needsApproval.isNotEmpty()) {
                        item(key = "section_needs_approval") {
                            HomeSectionLabel(
                                "Needs you",
                                modifier = Modifier.animateItem(
                                    fadeInSpec = itemFadeInSpec,
                                    placementSpec = itemPlaceSpec,
                                    fadeOutSpec = itemFadeOutSpec
                                )
                            )
                        }
                        items(needsApproval, key = { it.id }) { task ->
                            ConversationRow(
                                task,
                                projectMap[task.projectId]?.name ?: "No project",
                                { onOpenTask(task.id) },
                                { onTogglePin(task) },
                                { taskToRename = task; renameTitle = task.title },
                                { onArchiveTask(task) },
                                { taskToDelete = task },
                                modifier = Modifier.animateItem(
                                    fadeInSpec = itemFadeInSpec,
                                    placementSpec = itemPlaceSpec,
                                    fadeOutSpec = itemFadeOutSpec
                                )
                            )
                        }
                    }
                    if (running.isNotEmpty()) {
                        item(key = "section_running") {
                            HomeSectionLabel(
                                "Running",
                                modifier = Modifier.animateItem(
                                    fadeInSpec = itemFadeInSpec,
                                    placementSpec = itemPlaceSpec,
                                    fadeOutSpec = itemFadeOutSpec
                                )
                            )
                        }
                        items(running, key = { it.id }) { task ->
                            ConversationRow(
                                task,
                                projectMap[task.projectId]?.name ?: "No project",
                                { onOpenTask(task.id) },
                                { onTogglePin(task) },
                                { taskToRename = task; renameTitle = task.title },
                                { onArchiveTask(task) },
                                { taskToDelete = task },
                                modifier = Modifier.animateItem(
                                    fadeInSpec = itemFadeInSpec,
                                    placementSpec = itemPlaceSpec,
                                    fadeOutSpec = itemFadeOutSpec
                                )
                            )
                        }
                    }
                    if (finished.isNotEmpty()) {
                        item(key = "section_finished") {
                            HomeSectionLabel(
                                "Finished",
                                modifier = Modifier.animateItem(
                                    fadeInSpec = itemFadeInSpec,
                                    placementSpec = itemPlaceSpec,
                                    fadeOutSpec = itemFadeOutSpec
                                )
                            )
                        }
                        items(finished, key = { it.id }) { task ->
                            ConversationRow(
                                task,
                                projectMap[task.projectId]?.name ?: "No project",
                                { onOpenTask(task.id) },
                                { onTogglePin(task) },
                                { taskToRename = task; renameTitle = task.title },
                                { onArchiveTask(task) },
                                { taskToDelete = task },
                                modifier = Modifier.animateItem(
                                    fadeInSpec = itemFadeInSpec,
                                    placementSpec = itemPlaceSpec,
                                    fadeOutSpec = itemFadeOutSpec
                                )
                            )
                        }
                    }
                }
            }

            HomeBottomActionBar(
                searchExpanded = searchExpanded,
                query = query,
                onExpandSearch = { searchExpanded = true },
                onCollapseSearch = {
                    onSearchQueryChange("")
                    searchExpanded = false
                },
                onQueryChange = onSearchQueryChange,
                onOpenNewTask = { onOpenNewTask("") }
            )
        }
    }

    taskToRename?.let { task ->
        HomeActionDialog(
            title = "Rename conversation",
            onDismiss = { taskToRename = null },
            content = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(AirCodeCorners.small))
                        .background(ext.insetSurface)
                        .border(1.dp, ext.hairlineBorder, RoundedCornerShape(AirCodeCorners.small))
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (renameTitle.isEmpty()) {
                        AirText("Conversation title", color = ext.textSecondary, style = AirCodeType.body)
                    }
                    BasicTextField(
                        value = renameTitle,
                        onValueChange = { renameTitle = it },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        textStyle = AirCodeType.body.copy(color = ext.textPrimary),
                        cursorBrush = SolidColor(ext.accentBlue),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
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
private fun HomeDataStateContent(
    message: String,
    loading: Boolean,
    modifier: Modifier = Modifier,
    onRetry: () -> Unit = {}
) {
    val colors = LocalAirCodeColors.current
    Column(
        modifier = modifier.padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (loading) {
            AirLoadingIndicator(
                color = colors.accentBlue,
                size = 24.dp,
                strokeWidth = 2.dp
            )
            Spacer(Modifier.height(16.dp))
        }
        AirText(
            message,
            color = colors.textSecondary,
            style = AirCodeType.body,
            textAlign = TextAlign.Center
        )
        if (!loading) {
            Spacer(Modifier.height(12.dp))
            AirButton(label = "Retry", onClick = onRetry, style = AirButtonStyle.QUIET)
        }
    }
}

@Composable
private fun HomeBottomActionBar(
    searchExpanded: Boolean,
    query: String,
    onExpandSearch: () -> Unit,
    onCollapseSearch: () -> Unit,
    onQueryChange: (String) -> Unit,
    onOpenNewTask: () -> Unit
) {
    val ext = LocalAirCodeColors.current
    val reducedMotion = rememberReducedMotion()
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    var focusOnExpand by remember { mutableStateOf(false) }
    var showInputContent by remember { mutableStateOf(searchExpanded) }
    if (searchExpanded && !showInputContent) {
        showInputContent = true
    }
    val progress = remember { Animatable(if (searchExpanded) 1f else 0f) }

    val addPainter = rememberVectorPainter(Icons.Outlined.Add)
    val searchPainter = rememberVectorPainter(Icons.Outlined.Search)
    val closePainter = rememberVectorPainter(Icons.Outlined.Close)
    val motionEasing = remember { CubicBezierEasing(0.2f, 0.9f, 0.3f, 1f) }

    BackHandler(enabled = searchExpanded) {
        focusOnExpand = false
        focusManager.clearFocus()
        keyboardController?.hide()
        onCollapseSearch()
    }

    LaunchedEffect(searchExpanded, reducedMotion) {
        if (searchExpanded) {
            showInputContent = true
            if (reducedMotion) {
                progress.snapTo(1f)
            } else {
                progress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 220, easing = motionEasing)
                )
            }
            if (focusOnExpand) {
                focusOnExpand = false
                focusRequester.requestFocus()
                keyboardController?.show()
            }
        } else {
            focusOnExpand = false
            focusManager.clearFocus()
            keyboardController?.hide()
            if (reducedMotion) {
                progress.snapTo(0f)
            } else {
                progress.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 190, easing = motionEasing)
                )
            }
            showInputContent = false
        }
    }

    val barHeight = 52.dp
    val restGap = 8.dp
    val fillColor = ext.fill
    val surfaceColor = ext.surface
    val borderColor = ext.border
    val askInteraction = remember { MutableInteractionSource() }
    val searchInteraction = remember { MutableInteractionSource() }

    Layout(
        modifier = Modifier
            .fillMaxWidth()
            .height(barHeight),
        content = {
            // Child 0: Ask anything pill
            Box(
                modifier = Modifier
                    .airPressScale(askInteraction, pressedScale = 0.97f, enabled = !searchExpanded)
                    .clip(CircleShape)
                    .background(surfaceColor)
                    .border(1.dp, borderColor, CircleShape)
                    .clickable(
                        interactionSource = askInteraction,
                        indication = LocalIndication.current,
                        enabled = !searchExpanded,
                        role = Role.Button,
                        onClick = onOpenNewTask
                    )
                    .testTag("home_quick_prompt"),
                contentAlignment = Alignment.CenterStart
            ) {
                Row(
                    modifier = Modifier
                        .wrapContentWidth(align = Alignment.Start, unbounded = true)
                        .padding(horizontal = 16.dp)
                        .graphicsLayer {
                            val p = progress.value
                            alpha = (1f - p * 2.2f).coerceIn(0f, 1f)
                            translationX = -14.dp.toPx() * p
                        },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        painter = addPainter,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        colorFilter = ColorFilter.tint(ext.textSecondary)
                    )
                    Spacer(Modifier.width(12.dp))
                    AirText("Ask anything", color = ext.textSecondary, maxLines = 1)
                }
            }

            // Child 1: Search pill / expanding bar
            Box(
                modifier = Modifier
                    .airPressScale(searchInteraction, pressedScale = 0.93f, enabled = !searchExpanded)
                    .clip(CircleShape)
                    .drawBehind {
                        val p = progress.value
                        val radius = size.height / 2f
                        drawRoundRect(
                            color = lerp(fillColor, surfaceColor, p),
                            cornerRadius = CornerRadius(radius, radius)
                        )
                        if (p > 0.005f) {
                            val strokePx = 1.dp.toPx()
                            drawRoundRect(
                                color = lerp(Color.Transparent, borderColor, p),
                                topLeft = Offset(strokePx / 2f, strokePx / 2f),
                                size = Size(size.width - strokePx, size.height - strokePx),
                                cornerRadius = CornerRadius(radius, radius),
                                style = Stroke(width = strokePx)
                            )
                        }
                    }
                    .then(
                        if (!searchExpanded) {
                            Modifier
                                .clickable(
                                    interactionSource = searchInteraction,
                                    indication = LocalIndication.current,
                                    role = Role.Button,
                                    onClick = {
                                        focusOnExpand = true
                                        onExpandSearch()
                                    }
                                )
                                .testTag("home_search_button")
                        } else {
                            Modifier
                        }
                    )
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 16.dp)
                        .size(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = searchPainter,
                        contentDescription = if (searchExpanded) null else "Search conversations",
                        modifier = Modifier.size(20.dp),
                        colorFilter = ColorFilter.tint(ext.text)
                    )
                }

                if (showInputContent) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .fillMaxWidth()
                            .padding(start = 46.dp, end = 50.dp)
                            .graphicsLayer {
                                alpha = ((progress.value - 0.2f) / 0.8f).coerceIn(0f, 1f)
                            },
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (query.isEmpty()) {
                            AirText(
                                "Search conversations",
                                color = ext.textSecondary,
                                style = AirCodeType.body,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = onQueryChange,
                            enabled = searchExpanded,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    focusManager.clearFocus()
                                    keyboardController?.hide()
                                }
                            ),
                            cursorBrush = SolidColor(ext.accentBlue),
                            textStyle = AirCodeType.body.copy(color = ext.textPrimary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester)
                                .testTag("home_search_input")
                        )
                    }

                    AirIconButton(
                        contentDescription = if (query.isNotEmpty()) "Clear search" else "Close search",
                        enabled = searchExpanded,
                        onClick = {
                            if (query.isNotEmpty()) {
                                onQueryChange("")
                            } else {
                                focusOnExpand = false
                                focusManager.clearFocus()
                                keyboardController?.hide()
                                onCollapseSearch()
                            }
                        },
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 2.dp)
                            .graphicsLayer {
                                alpha = ((progress.value - 0.3f) / 0.7f).coerceIn(0f, 1f)
                            }
                    ) {
                        Image(
                            painter = closePainter,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            colorFilter = ColorFilter.tint(ext.textSecondary)
                        )
                    }
                }
            }
        }
    ) { measurables, constraints ->
        val p = progress.value
        val barHeightPx = barHeight.roundToPx().coerceAtMost(constraints.maxHeight)
        val totalWidthPx = constraints.maxWidth
        val restGapPx = restGap.roundToPx()
        val currentGapPx = (restGapPx * (1f - p)).roundToInt()
        val collapsedWidthPx = barHeightPx.coerceAtMost(totalWidthPx)
        val searchWidthPx = (collapsedWidthPx + (totalWidthPx - collapsedWidthPx) * p).roundToInt()
            .coerceIn(collapsedWidthPx, totalWidthPx)
        val askWidthPx = (totalWidthPx - searchWidthPx - currentGapPx).coerceAtLeast(0)

        val askPlaceable = if (askWidthPx > 2) {
            measurables[0].measure(Constraints.fixed(askWidthPx, barHeightPx))
        } else {
            null
        }
        val searchPlaceable = measurables[1].measure(Constraints.fixed(searchWidthPx, barHeightPx))

        layout(totalWidthPx, barHeightPx) {
            askPlaceable?.placeRelative(0, 0)
            searchPlaceable.placeRelative(totalWidthPx - searchWidthPx, 0)
        }
    }
}

@Composable
private fun HomeSectionLabel(label: String, modifier: Modifier = Modifier) {
    val colors = LocalAirCodeColors.current
    AirText(
        label,
        modifier = modifier.fillMaxWidth().padding(start = 0.dp, top = 16.dp, bottom = 4.dp),
        color = colors.textSecondary,
        style = AirCodeType.sectionLabel
    )
}

@Composable
private fun RunningIndicator() {
    val colors = LocalAirCodeColors.current
    AirLoadingIndicator(
        color = colors.accent,
        size = 14.dp,
        strokeWidth = 2.dp,
        contentDescription = "Running"
    )
}

@Composable
private fun ConversationRow(
    task: AgentTaskEntity,
    projectName: String,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    onRename: () -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalAirCodeColors.current
    var menu by remember { mutableStateOf(false) }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clip(RoundedCornerShape(AirCodeCorners.small))
            .combinedClickable(
                role = Role.Button,
                onClick = onClick,
                onLongClick = { menu = true }
            )
            .padding(start = 4.dp)
            .testTag("task_row_${task.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f).padding(vertical = 8.dp), verticalArrangement = Arrangement.Center) {
            AirText(task.title, color = ext.textPrimary, style = AirCodeType.rowTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = rememberVectorPainter(Icons.Outlined.Folder),
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    colorFilter = ColorFilter.tint(ext.textSecondary)
                )
                Spacer(Modifier.width(6.dp))
                AirText(
                    projectName,
                    style = AirCodeType.secondary.copy(color = ext.textSecondary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        when (task.status) {
            TaskStatus.RUNNING -> RunningIndicator()
            TaskStatus.WAITING_APPROVAL -> AirText(
                "Needs you",
                style = AirCodeType.secondary.copy(color = ext.statusWarning, fontWeight = FontWeight.Medium),
                maxLines = 1
            )
            else -> AirText(
                formatRelativeTime(task.updatedAt),
                style = AirCodeType.secondary.copy(color = ext.textSecondary),
                maxLines = 1
            )
        }
        Box {
            AirIconButton(
                contentDescription = "Conversation actions for ${task.title}",
                onClick = { menu = true }
            ) {
                Image(
                    painter = rememberVectorPainter(Icons.Outlined.MoreVert),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    colorFilter = ColorFilter.tint(ext.textSecondary)
                )
            }
            AirAnchoredPopup(menu, { menu = false }, "Conversation actions", alignEnd = true, maxHeight = 240.dp) {
                AirPopupItem("Rename") { menu = false; onRename() }
                AirPopupItem(if (task.isPinned) "Unpin" else "Pin") { menu = false; onTogglePin() }
                AirPopupItem("Archive") { menu = false; onArchive() }
                AirPopupItem("Delete", icon = Icons.Outlined.Delete, destructive = true) { menu = false; onDelete() }
            }
        }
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
