package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.CompareArrows
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.AgentTaskEntity
import com.example.data.local.ChatTimelineEntity
import com.example.data.local.ProjectEntity
import com.example.data.local.TaskStatus
import com.example.data.local.TimelineRole
import com.example.runtime.AgentApprovalRequest
import com.example.ui.components.TaskStatusDot
import com.example.ui.theme.CodeFontFamily
import com.example.ui.theme.LocalAirCodeColors
import com.example.workspace.WorkspaceDiffReport

@Composable
fun AgentWorkspaceScreen(
    task: AgentTaskEntity?,
    project: ProjectEntity?,
    timeline: List<ChatTimelineEntity>,
    pendingApproval: AgentApprovalRequest?,
    diffReport: WorkspaceDiffReport?,
    onBack: () -> Unit,
    onSendFollowUp: (String) -> Unit,
    onStopRun: () -> Unit,
    onApprove: (String, Boolean) -> Unit,
    onOpenReviewChanges: (String) -> Unit,
    onOpenExplorer: (String) -> Unit,
    onOpenEditor: (String) -> Unit,
    onOpenTerminal: (String) -> Unit,
    onTogglePin: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalAirCodeColors.current
    var composerText by remember { mutableStateOf("") }
    var showMenu by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val isRunning = task?.status == TaskStatus.RUNNING || task?.status == TaskStatus.WAITING_APPROVAL
    val taskApproval = pendingApproval?.takeIf { it.taskId == task?.id }

    LaunchedEffect(timeline.size) {
        if (timeline.isNotEmpty()) {
            listState.animateScrollToItem(timeline.lastIndex)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        // Top Header (matches Antigravity conversation header)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 960.dp)
                .align(Alignment.CenterHorizontally)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("workspace_back_button")
            ) {
                Surface(
                    shape = CircleShape,
                    color = ext.subtleSurface,
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = ext.textPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = task?.title ?: "Agent Workspace",
                    style = MaterialTheme.typography.titleMedium,
                    color = ext.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (task != null) {
                        TaskStatusDot(status = task.status, hasUnread = false)
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(
                        text = buildString {
                            append(project?.name ?: "Workspace")
                            if (task?.currentActivitySummary?.isNotBlank() == true) {
                                append(" · ")
                                append(task.currentActivitySummary)
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (project != null && diffReport != null && diffReport.files.isNotEmpty()) {
                Surface(
                    onClick = { onOpenReviewChanges(project.id) },
                    shape = RoundedCornerShape(14.dp),
                    color = ext.subtleSurface,
                    border = BorderStroke(0.75.dp, ext.hairlineBorder),
                    modifier = Modifier
                        .padding(end = 4.dp)
                        .testTag("workspace_diff_badge")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "+${diffReport.totalAdditions}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.diffAddedText,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "-${diffReport.totalDeletions}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.diffDeletedText,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Box {
                IconButton(
                    onClick = { showMenu = true },
                    modifier = Modifier.testTag("workspace_more_button")
                ) {
                    Surface(
                        shape = CircleShape,
                        color = ext.subtleSurface,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "Workspace actions",
                                tint = ext.textPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false }
                ) {
                    if (project != null) {
                        DropdownMenuItem(
                            text = { Text("Review Changes") },
                            leadingIcon = { Icon(Icons.Outlined.CompareArrows, contentDescription = null) },
                            onClick = {
                                showMenu = false
                                onOpenReviewChanges(project.id)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Project Explorer") },
                            leadingIcon = { Icon(Icons.Outlined.Folder, contentDescription = null) },
                            onClick = {
                                showMenu = false
                                onOpenExplorer(project.id)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Code Editor") },
                            leadingIcon = { Icon(Icons.Outlined.Code, contentDescription = null) },
                            onClick = {
                                showMenu = false
                                onOpenEditor(project.id)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Terminal") },
                            leadingIcon = { Icon(Icons.Outlined.Terminal, contentDescription = null) },
                            onClick = {
                                showMenu = false
                                onOpenTerminal(project.id)
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(if (task?.isPinned == true) "Unpin task" else "Pin task") },
                        onClick = {
                            showMenu = false
                            onTogglePin()
                        }
                    )
                }
            }
        }

        // Conversation and live agent execution timeline
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .widthIn(max = 960.dp)
                .align(Alignment.CenterHorizontally),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(timeline, key = { it.id }) { item ->
                when (item.role) {
                    TimelineRole.USER -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = ext.subtleSurface,
                                modifier = Modifier.widthIn(max = 310.dp)
                            ) {
                                Text(
                                    text = item.content,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = ext.textPrimary,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                                )
                            }
                        }
                    }

                    TimelineRole.TOOL -> {
                        ToolExecutionRow(entry = item)
                    }

                    TimelineRole.ASSISTANT -> {
                        AssistantMessageBlock(entry = item)
                    }

                    TimelineRole.ERROR -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = ext.diffDeletedBg,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ErrorOutline,
                                    contentDescription = "Error",
                                    tint = ext.diffDeletedText,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = item.content,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = ext.diffDeletedText
                                )
                            }
                        }
                    }

                    TimelineRole.SYSTEM -> {
                        Text(
                            text = item.content,
                            style = MaterialTheme.typography.bodySmall,
                            color = ext.textSecondary
                        )
                    }
                }
            }

            if (isRunning && taskApproval == null) {
                item(key = "live_progress_row") {
                    Row(
                        modifier = Modifier.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = ext.accentBlue
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = task?.currentActivitySummary?.ifBlank { "Air Code is working..." } ?: "Air Code is working...",
                            style = MaterialTheme.typography.bodySmall,
                            color = ext.textSecondary
                        )
                    }
                }
            }
        }

        // Inline Grant Access / Approval card (Antigravity reference)
        AnimatedVisibility(visible = taskApproval != null) {
            taskApproval?.let { req ->
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, ext.hairlineBorder),
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 920.dp)
                        .align(Alignment.CenterHorizontally)
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .testTag("approval_request_card")
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.Shield,
                                contentDescription = null,
                                tint = ext.accentBlue,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Grant access",
                                style = MaterialTheme.typography.labelMedium,
                                color = ext.textSecondary
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = req.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = ext.textPrimary
                        )
                        if (req.message.isNotBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = ext.subtleSurface,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = req.message,
                                    fontFamily = CodeFontFamily,
                                    fontSize = 12.sp,
                                    lineHeight = 18.sp,
                                    color = ext.textPrimary,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            OutlinedButton(
                                onClick = { onApprove(req.id, false) },
                                shape = RoundedCornerShape(20.dp),
                                modifier = Modifier.testTag("approval_deny_button")
                            ) {
                                Text("Deny")
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Button(
                                onClick = { onApprove(req.id, true) },
                                shape = RoundedCornerShape(20.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = ext.accentBlue),
                                modifier = Modifier.testTag("approval_allow_button")
                            ) {
                                Text("Allow")
                            }
                        }
                    }
                }
            }
        }

        // Compact message composer
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(0.75.dp, ext.hairlineBorder),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 920.dp)
                .align(Alignment.CenterHorizontally)
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { if (project != null) onOpenReviewChanges(project.id) },
                    modifier = Modifier.testTag("workspace_composer_changes_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Inspect workspace changes",
                        tint = ext.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (composerText.isEmpty()) {
                        Text(
                            text = if (isRunning) "Message this agent..." else "Continue this task...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ext.textSecondary
                        )
                    }
                    BasicTextField(
                        value = composerText,
                        onValueChange = { composerText = it },
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = ext.textPrimary),
                        cursorBrush = SolidColor(ext.accentBlue),
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("workspace_composer_input")
                    )
                }

                if (isRunning && composerText.isBlank()) {
                    Surface(
                        onClick = onStopRun,
                        shape = CircleShape,
                        color = ext.statusDanger,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("workspace_stop_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Stop,
                                contentDescription = "Stop agent",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                } else {
                    val canSend = composerText.isNotBlank()
                    Surface(
                        onClick = {
                            if (canSend) {
                                onSendFollowUp(composerText)
                                composerText = ""
                            }
                        },
                        enabled = canSend,
                        shape = CircleShape,
                        color = if (canSend) ext.accentBlue else ext.subtleSurface,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("workspace_send_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.ArrowUpward,
                                contentDescription = "Send",
                                tint = if (canSend) Color.White else ext.textSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolExecutionRow(entry: ChatTimelineEntity) {
    val ext = LocalAirCodeColors.current
    var expanded by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(vertical = 6.dp)
                .testTag("tool_row_${entry.id}"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!entry.isCompleted) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = ext.accentBlue
                )
            } else {
                Icon(
                    imageVector = if (entry.isError) Icons.Rounded.ErrorOutline else Icons.Outlined.Layers,
                    contentDescription = null,
                    tint = if (entry.isError) ext.statusDanger else ext.textSecondary,
                    modifier = Modifier.size(15.dp)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = buildString {
                    append(if (entry.isCompleted) "Used " else "Running ")
                    append(entry.toolName ?: "tool")
                    if (!entry.toolArgsJson.isNullOrBlank()) {
                        append(" · ")
                        append(entry.toolArgsJson.take(44))
                    }
                },
                style = MaterialTheme.typography.bodySmall,
                color = ext.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                imageVector = if (expanded) Icons.Rounded.KeyboardArrowDown else Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = "Expand tool output",
                tint = ext.textSecondary,
                modifier = Modifier.size(16.dp)
            )
        }

        AnimatedVisibility(visible = expanded) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = ext.subtleSurface,
                border = BorderStroke(0.75.dp, ext.hairlineBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    if (!entry.toolArgsJson.isNullOrBlank()) {
                        Text(
                            text = "${entry.toolName}: ${entry.toolArgsJson}",
                            fontFamily = CodeFontFamily,
                            fontSize = 11.sp,
                            color = ext.textPrimary
                        )
                    }
                    if (!entry.toolOutput.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = entry.toolOutput.take(1600),
                            fontFamily = CodeFontFamily,
                            fontSize = 11.sp,
                            lineHeight = 16.sp,
                            color = if (entry.isError) ext.diffDeletedText else ext.textSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AssistantMessageBlock(entry: ChatTimelineEntity) {
    val ext = LocalAirCodeColors.current
    var showThinking by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth()) {
        if (entry.thinking.isNotBlank()) {
            Row(
                modifier = Modifier
                    .clickable { showThinking = !showThinking }
                    .padding(bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (showThinking) "Hide reasoning" else "View reasoning",
                    style = MaterialTheme.typography.labelMedium,
                    color = ext.accentBlue
                )
            }
            AnimatedVisibility(visible = showThinking) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ext.subtleSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                ) {
                    Text(
                        text = entry.thinking,
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.textSecondary,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        if (entry.content.isNotBlank()) {
            if (entry.isCompleted) {
                val segments = remember(entry.content) { splitAssistantMessage(entry.content) }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    segments.forEachIndexed { index, segment ->
                        if (segment.code == null) {
                            val formatted = remember(segment.text, ext.subtleSurface) {
                                formatInlineCodeText(segment.text, ext.subtleSurface)
                            }
                            if (segment.text.isNotEmpty()) {
                                Text(
                                    text = formatted,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = ext.textPrimary,
                                    lineHeight = 23.sp
                                )
                            }
                        } else {
                            AssistantCodeBlock(
                                language = segment.language,
                                code = segment.code,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            } else {
                Text(
                    text = entry.content,
                    style = MaterialTheme.typography.bodyLarge,
                    color = ext.textPrimary,
                    lineHeight = 23.sp
                )
            }
        }
    }
}

private data class AssistantMessageSegment(
    val text: String = "",
    val language: String = "",
    val code: String? = null
)

private fun splitAssistantMessage(content: String): List<AssistantMessageSegment> {
    val segments = mutableListOf<AssistantMessageSegment>()
    val fence = Regex("(?s)```([^\\n`]*)\\n(.*?)```")
    var cursor = 0
    fence.findAll(content).forEach { match ->
        if (match.range.first > cursor) {
            segments += AssistantMessageSegment(text = content.substring(cursor, match.range.first))
        }
        segments += AssistantMessageSegment(
            language = match.groupValues[1].trim().ifBlank { "Code" },
            code = match.groupValues[2].trimEnd()
        )
        cursor = match.range.last + 1
    }
    if (cursor < content.length) {
        segments += AssistantMessageSegment(text = content.substring(cursor))
    }
    return segments.ifEmpty { listOf(AssistantMessageSegment(text = content)) }
}

@Composable
private fun AssistantCodeBlock(
    language: String,
    code: String,
    modifier: Modifier = Modifier
) {
    val ext = LocalAirCodeColors.current
    val clipboard = LocalClipboardManager.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = ext.subtleSurface,
        border = BorderStroke(0.75.dp, ext.hairlineBorder)
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = language,
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.textSecondary,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = { clipboard.setText(AnnotatedString(code)) },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ContentCopy,
                        contentDescription = "Copy code",
                        tint = ext.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Text(
                text = code,
                fontFamily = CodeFontFamily,
                fontSize = 12.sp,
                lineHeight = 18.sp,
                color = ext.textPrimary,
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(
                    start = 12.dp, end = 12.dp, bottom = 12.dp
                )
            )
        }
    }
}

private fun formatInlineCodeText(text: String, codeBg: Color) = buildAnnotatedString {
    val regex = Regex("`([^`]+)`")
    var lastIndex = 0
    for (match in regex.findAll(text)) {
        if (match.range.first > lastIndex) {
            append(text.substring(lastIndex, match.range.first))
        }
        val code = match.groupValues[1]
        val start = length
        append(" $code ")
        addStyle(
            SpanStyle(
                fontFamily = CodeFontFamily,
                fontSize = 13.sp,
                background = codeBg
            ),
            start,
            length
        )
        lastIndex = match.range.last + 1
    }
    if (lastIndex < text.length) {
        append(text.substring(lastIndex))
    }
}
