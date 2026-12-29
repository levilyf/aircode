package com.example.ui.screens

import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.foundation.Image
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.CompareArrows
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.security.ApprovalPolicy
import com.example.data.security.ProviderCredential
import com.example.runtime.AgentModelInfo
import com.example.runtime.ModelProvidersCatalog
import com.example.data.local.AgentTaskEntity
import com.example.data.local.ChatTimelineEntity
import com.example.data.local.ProjectEntity
import com.example.data.local.TaskStatus
import com.example.data.local.TimelineRole
import com.example.runtime.AgentApprovalRequest
import com.example.ui.components.AirThinking
import com.example.ui.components.AirButton
import com.example.ui.components.AirIconButton
import com.example.ui.components.AirButtonStyle
import com.example.ui.theme.CodeFontFamily
import com.example.ui.theme.LocalAirCodeColors
import com.example.workspace.WorkspaceDiffReport
import com.mikepenz.markdown.compose.components.markdownComponents
import com.mikepenz.markdown.compose.elements.highlightedCodeBlock
import com.mikepenz.markdown.compose.elements.highlightedCodeFence
import com.mikepenz.markdown.compose.Markdown
import com.mikepenz.markdown.model.DefaultMarkdownColors
import com.mikepenz.markdown.model.DefaultMarkdownTypography
import com.mikepenz.markdown.model.rememberMarkdownState
import com.mikepenz.markdown.model.rememberStreamingMarkdownState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.InputStreamReader


private object AgentWorkspaceTypography {
    val titleMedium = TextStyle(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold)
    val bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp)
    val labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium)
    val labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium)
    val bodyLarge = TextStyle(fontSize = 14.sp, lineHeight = 22.sp)
    val bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp)
    val labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium)
}

@Composable
private fun AirText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    color: Color = Color.Unspecified,
    fontFamily: FontFamily? = null,
    fontSize: androidx.compose.ui.unit.TextUnit = androidx.compose.ui.unit.TextUnit.Unspecified,
    lineHeight: androidx.compose.ui.unit.TextUnit = androidx.compose.ui.unit.TextUnit.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip
) {
    val resolved = style.copy(
        color = if (color == Color.Unspecified) style.color else color,
        fontFamily = fontFamily ?: style.fontFamily,
        fontSize = if (fontSize == androidx.compose.ui.unit.TextUnit.Unspecified) style.fontSize else fontSize,
        lineHeight = if (lineHeight == androidx.compose.ui.unit.TextUnit.Unspecified) style.lineHeight else lineHeight
    )
    BasicText(text = text, modifier = modifier, style = resolved, maxLines = maxLines, overflow = overflow)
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
private fun AirWorkspaceSurface(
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
                        .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
    ) {
        content()
    }
}

@Composable
private fun AirSpinner(modifier: Modifier = Modifier, color: Color) {
    val transition = rememberInfiniteTransition(label = "tool-progress")
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing)),
        label = "tool-progress-rotation"
    )
    androidx.compose.foundation.Canvas(modifier.semantics { contentDescription = "Loading" }) {
        drawArc(
            color = color,
            startAngle = rotation + 35f,
            sweepAngle = 285f,
            useCenter = false,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}

/** Consecutive tool calls share one block; everything else is its own block. */
private fun groupTimeline(timeline: List<ChatTimelineEntity>): List<List<ChatTimelineEntity>> {
    val blocks = mutableListOf<MutableList<ChatTimelineEntity>>()
    timeline.forEach { entry ->
        val last = blocks.lastOrNull()
        if (entry.role == TimelineRole.TOOL && last?.first()?.role == TimelineRole.TOOL) {
            last.add(entry)
        } else {
            blocks.add(mutableListOf(entry))
        }
    }
    return blocks
}

@Composable
fun AgentWorkspaceScreen(
    task: AgentTaskEntity?,
    project: ProjectEntity?,
    timeline: List<ChatTimelineEntity>,
    pendingApproval: AgentApprovalRequest?,
    approvalPolicy: ApprovalPolicy,
    diffReport: WorkspaceDiffReport?,
    onBack: () -> Unit,
    onSendFollowUp: (String) -> Unit,
    onUpdateApprovalPolicy: (ApprovalPolicy) -> Unit,
    onAttachmentError: (String) -> Unit,
    onStopRun: () -> Unit,
    onApprove: (String, Boolean) -> Unit,
    onOpenReviewChanges: (String) -> Unit,
    onOpenExplorer: (String) -> Unit,
    onOpenEditor: (String) -> Unit,
    onOpenTerminal: (String) -> Unit,
    onTogglePin: () -> Unit,
    onRenameTask: (String) -> Unit,
    onArchiveTask: () -> Unit,
    onDeleteTask: () -> Unit,
    onOpenSubagents: () -> Unit,
    onListProjectFiles: suspend (String) -> List<String>,
    selectedProviderId: String,
    selectedModelId: String,
    availableModels: List<AgentModelInfo>,
    credentials: Map<String, ProviderCredential>,
    onSelectModel: (String, String) -> Unit,
    onOpenModelSettings: () -> Unit,
    onStartNewConversation: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalAirCodeColors.current
    val clipboard = LocalClipboardManager.current
    var composerText by rememberSaveable { mutableStateOf("") }
    var projectFilePaths by remember(project?.id) { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(project?.rootPath) {
        projectFilePaths = project?.rootPath?.let { root ->
            runCatching { onListProjectFiles(root) }.getOrDefault(emptyList())
        }.orEmpty()
    }
    val mentionStart = composerText.lastIndexOf('@').takeIf { it >= 0 && (it == 0 || composerText[it - 1].isWhitespace()) }
    val mentionQuery = mentionStart?.let { composerText.substring(it + 1).takeWhile { ch -> !ch.isWhitespace() } }
    val mentionIsActive = mentionStart != null && composerText.substring(mentionStart + 1).none { it.isWhitespace() }
    val fileSuggestions = if (project != null && mentionIsActive) {
        projectFilePaths.asSequence()
            .filter { it.contains(mentionQuery.orEmpty(), ignoreCase = true) }
            .take(8)
            .toList()
    } else emptyList()
    fun insertProjectFile(path: String) {
        val start = mentionStart ?: return
        val end = start + 1 + (mentionQuery?.length ?: 0)
        composerText = composerText.substring(0, start) + "@$path " + composerText.substring(end)
    }
    var showMenu by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showPermissionMenu by remember { mutableStateOf(false) }
    var showContextMenu by remember { mutableStateOf(false) }
    var showModelPicker by remember { mutableStateOf(false) }
    var modelSearch by rememberSaveable { mutableStateOf("") }
    var attachedContext by rememberSaveable(task?.id) { mutableStateOf<String?>(null) }
    var attachedContextName by rememberSaveable(task?.id) { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val attachmentPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                            ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
                            ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Attached file"
                        val content = context.contentResolver.openInputStream(uri)?.use { stream ->
                            InputStreamReader(stream).use { reader ->
                                val output = StringBuilder()
                                val buffer = CharArray(4096)
                                var count = reader.read(buffer)
                                while (count > 0 && output.length <= 64 * 1024) {
                                    output.append(buffer, 0, minOf(count, 64 * 1024 + 1 - output.length))
                                    if (output.length > 64 * 1024) error("Text attachments must be 64 KB or smaller")
                                    count = reader.read(buffer)
                                }
                                output.toString()
                            }
                        } ?: error("Could not read selected file")
                        name to content
                    }
                }
                result.onSuccess { (name, content) ->
                    attachedContextName = name
                    attachedContext = content
                }.onFailure { error ->
                    attachedContext = null
                    attachedContextName = null
                    // Surface a clear message through the existing app notice channel.
                    onAttachmentError(error.message ?: "Could not attach file")
                }
            }
        }
    }
    var renameTitle by rememberSaveable(task?.id) { mutableStateOf(task?.title.orEmpty()) }
    var follow by remember { mutableStateOf(true) }
    val listState = rememberLazyListState()

    val isRunning = task?.status == TaskStatus.RUNNING || task?.status == TaskStatus.WAITING_APPROVAL

    fun submitComposer() {
        val command = composerText.trim()
        if (command == "/model") {
            composerText = ""
            modelSearch = ""
            showModelPicker = true
            return
        }
        if (command == "/clear") {
            composerText = ""
            attachedContext = null
            attachedContextName = null
            onStartNewConversation()
            return
        }
        if (composerText.isBlank() && attachedContext == null) return
        val message = buildString {
            append(composerText.trim())
            val name = attachedContextName
            val content = attachedContext
            if (name != null && content != null) {
                append("\n\n[Attached text context: ")
                append(name)
                append("]\n```text\n")
                append(content)
                append("\n```")
            }
        }
        onSendFollowUp(message)
        composerText = ""
        attachedContext = null
        attachedContextName = null
        follow = true
    }

    if (showModelPicker) {
        Dialog(onDismissRequest = { showModelPicker = false }) {
            AirWorkspaceSurface(
                color = ext.raisedSurface,
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, ext.hairlineBorder),
                modifier = Modifier.fillMaxWidth().widthIn(max = 560.dp)
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    AirText("Select model", style = AgentWorkspaceTypography.titleMedium, color = ext.textPrimary)
                    AirText("Current provider: ${ModelProvidersCatalog.findProvider(selectedProviderId).displayName}", style = AgentWorkspaceTypography.bodySmall, color = ext.textSecondary)
                    AirWorkspaceSurface(color = ext.subtleSurface, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, ext.hairlineBorder)) {
                        BasicTextField(
                            value = modelSearch,
                            onValueChange = { modelSearch = it },
                            singleLine = true,
                            textStyle = AgentWorkspaceTypography.bodyLarge.copy(color = ext.textPrimary),
                            cursorBrush = SolidColor(ext.accentBlue),
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            decorationBox = { inner -> Box { if (modelSearch.isBlank()) AirText("Search providers or models", color = ext.textSecondary); inner() } }
                        )
                    }
                    AirText("Configure providers and models", style = AgentWorkspaceTypography.labelLarge, color = ext.accentBlue, modifier = Modifier.clickable { showModelPicker = false; onOpenModelSettings() }.padding(vertical = 6.dp))
                    val query = modelSearch.trim()
                    val matchingProviders = ModelProvidersCatalog.providers.filter { provider ->
                        val saved = credentials[provider.id]
                        val hasKey = saved != null && (saved.apiKey.isNotBlank() || (provider.id == "openai-compatible" && saved.baseUrl.isNotBlank()))
                        val options = (availableModels.filter { it.provider == provider.id }.map { it.id } + provider.defaultModels).distinct()
                        hasKey && (query.isBlank() || provider.displayName.contains(query, true) || options.any { id ->
                            id.contains(query, true) || (availableModels.firstOrNull { it.provider == provider.id && it.id == id }?.name ?: "").contains(query, true)
                        })
                    }
                    Column(Modifier.fillMaxWidth().heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                        matchingProviders.forEach { provider ->
                            val options = (availableModels.filter { it.provider == provider.id }.map { it.id } + provider.defaultModels).distinct()
                            options.forEach { id ->
                                val name = availableModels.firstOrNull { it.provider == provider.id && it.id == id }?.name?.takeIf { it.isNotBlank() } ?: id
                                if (query.isBlank() || provider.displayName.contains(query, true) || id.contains(query, true) || name.contains(query, true)) {
                                    AirWorkspaceSurface(
                                        onClick = { onSelectModel(provider.id, id); showModelPicker = false },
                                        color = if (provider.id == selectedProviderId && id == selectedModelId) ext.accentBlueTint else Color.Transparent,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(Modifier.padding(horizontal = 12.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                                            AirText("${provider.displayName} · $name", style = AgentWorkspaceTypography.bodyMedium, color = ext.textPrimary, modifier = Modifier.weight(1f))
                                            if (provider.id == selectedProviderId && id == selectedModelId) AirText("Selected", style = AgentWorkspaceTypography.labelSmall, color = ext.accentBlue)
                                        }
                                    }
                                }
                            }
                        }
                        if (matchingProviders.isEmpty()) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AirIcon(Icons.Outlined.Code, contentDescription = null, tint = ext.textSecondary, modifier = Modifier.size(26.dp))
                                AirText(if (query.isBlank()) "No providers with saved credentials." else "No matching providers or models.", style = AgentWorkspaceTypography.bodySmall, color = ext.textSecondary)
                                AirButton("Configure providers and models", onClick = onOpenModelSettings, style = AirButtonStyle.QUIET)
                            }
                        }
                    }
                    AirButton("Close", onClick = { showModelPicker = false }, style = AirButtonStyle.QUIET, modifier = Modifier.align(Alignment.End))
                }
            }
        }
    }

    val taskApproval = pendingApproval?.takeIf { it.taskId == task?.id }
    val blocks = remember(timeline) { groupTimeline(timeline) }

    suspend fun scrollToEnd() {
        val count = listState.layoutInfo.totalItemsCount
        if (count > 0) listState.scrollToItem(count - 1, 100_000)
    }

    // Follow new output only while the reader is at the bottom.
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }.collect { scrolling ->
            if (!scrolling) follow = !listState.canScrollForward
        }
    }
    LaunchedEffect(timeline.size, timeline.lastOrNull()?.content?.length) {
        if (follow) scrollToEnd()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ext.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 960.dp)
                .align(Alignment.CenterHorizontally)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AirIconButton(
                contentDescription = "Back",
                onClick = onBack,
                modifier = Modifier.testTag("workspace_back_button")
            ) {
                AirIcon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = ext.textPrimary)
            }
            Column(modifier = Modifier.weight(1f).padding(horizontal = 4.dp)) {
                AirText(
                    text = task?.title ?: "Conversation",
                    style = AgentWorkspaceTypography.titleMedium,
                    color = ext.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                AirText(
                    text = project?.name ?: "No project",
                    style = AgentWorkspaceTypography.bodySmall,
                    color = ext.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (project != null && diffReport != null && diffReport.files.isNotEmpty()) {
                AirWorkspaceSurface(
                    onClick = { onOpenReviewChanges(project.id) },
                    shape = RoundedCornerShape(12.dp),
                    color = ext.subtleSurface,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("workspace_diff_badge")
                ) {
                    Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                        AirText(
                            "+${diffReport.totalAdditions}",
                            style = AgentWorkspaceTypography.labelMedium,
                            color = ext.diffAddedText
                        )
                        Spacer(Modifier.width(6.dp))
                        AirText(
                            "\u2212${diffReport.totalDeletions}",
                            style = AgentWorkspaceTypography.labelMedium,
                            color = ext.diffDeletedText
                        )
                    }
                }
            }

            Box {
                AirIconButton(
                    contentDescription = "More options",
                    onClick = { showMenu = true },
                    modifier = Modifier.testTag("workspace_more_button")
                ) {
                    AirIcon(Icons.Rounded.MoreVert, null, tint = ext.textPrimary)
                }
                if (showMenu) {
                    Dialog(onDismissRequest = { showMenu = false }) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(ext.raisedSurface)
                                .padding(vertical = 8.dp)
                        ) {
                            @Composable
                            fun entry(label: String, icon: ImageVector, danger: Boolean = false, action: () -> Unit) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .clickable {
                                            showMenu = false
                                            action()
                                        }
                                        .padding(horizontal = 18.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AirIcon(icon, null, Modifier.size(18.dp), if (danger) ext.statusDanger else ext.textSecondary)
                                    Spacer(Modifier.width(12.dp))
                                    AirText(label, color = if (danger) ext.statusDanger else ext.textPrimary)
                                }
                            }
                            entry("Subagents", Icons.Outlined.Layers) { onOpenSubagents() }
                            if (project != null) {
                                entry("Files", Icons.Outlined.Folder) { onOpenExplorer(project.id) }
                                entry("Editor", Icons.Outlined.Code) { onOpenEditor(project.id) }
                                entry("Review changes", Icons.Outlined.CompareArrows) { onOpenReviewChanges(project.id) }
                                entry("Open Terminal", Icons.Outlined.Terminal) { onOpenTerminal(project.id) }
                            }
                            entry(if (task?.isPinned == true) "Unpin" else "Pin", Icons.Outlined.PushPin) { onTogglePin() }
                            entry("Rename conversation", Icons.Outlined.Edit) {
                                renameTitle = task?.title.orEmpty()
                                showRenameDialog = true
                            }
                            entry("Archive conversation", Icons.Outlined.Archive) { onArchiveTask() }
                            entry("Delete conversation", Icons.Rounded.ErrorOutline, danger = true) { showDeleteDialog = true }
                        }
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .widthIn(max = 960.dp)
                .align(Alignment.CenterHorizontally)
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                items(blocks, key = { it.first().id }) { block ->
                    val item = block.first()
                    when (item.role) {
                        TimelineRole.USER -> Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            AirWorkspaceSurface(
                                shape = RoundedCornerShape(20.dp),
                                color = ext.accentBlueTint,
                                modifier = Modifier.fillMaxWidth(0.88f).widthIn(max = 520.dp)
                            ) {
                                AirText(
                                    text = item.content,
                                    style = AgentWorkspaceTypography.bodyLarge,
                                    color = ext.textPrimary,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                                )
                            }
                        }

                        TimelineRole.TOOL -> ToolGroup(block)

                        TimelineRole.ASSISTANT -> AssistantMessageBlock(item)

                        TimelineRole.ERROR -> AirWorkspaceSurface(
                            shape = RoundedCornerShape(14.dp),
                            color = ext.diffDeletedBg,
                            border = BorderStroke(1.dp, ext.statusDanger.copy(alpha = 0.24f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                AirIcon(
                                    Icons.Rounded.ErrorOutline,
                                    "Error",
                                    Modifier.size(18.dp),
                                    ext.diffDeletedText
                                )
                                Spacer(Modifier.width(8.dp))
                                AirText(
                                    item.content,
                                    style = AgentWorkspaceTypography.bodyMedium,
                                    color = ext.diffDeletedText,
                                    modifier = Modifier.weight(1f)
                                )
                                AirIconButton(
                                    contentDescription = "Copy error details",
                                    onClick = { clipboard.setText(AnnotatedString(item.content)) },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    AirIcon(Icons.Outlined.ContentCopy, null, Modifier.size(16.dp), ext.diffDeletedText)
                                }
                            }
                        }

                        TimelineRole.SYSTEM -> AirText(
                            text = item.content,
                            style = AgentWorkspaceTypography.bodySmall,
                            color = ext.textSecondary,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                }

                if (isRunning && taskApproval == null) {
                    item(key = "live_progress_row") {
                        Column {
                            AirThinking()
                            val summary = task?.currentActivitySummary.orEmpty()
                            if (summary.isNotBlank()) {
                                AirText(
                                    summary,
                                    style = AgentWorkspaceTypography.bodySmall,
                                    color = ext.textSecondary,
                                    modifier = Modifier.padding(start = 32.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (!follow && listState.canScrollForward) {
                AirWorkspaceSurface(
                    onClick = {
                        follow = true
                        scope.launch { scrollToEnd() }
                    },
                    shape = CircleShape,
                    color = ext.raisedSurface,
                    border = BorderStroke(1.dp, ext.hairlineBorder),
                    modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AirIcon(Icons.Rounded.KeyboardArrowDown, null, Modifier.size(18.dp), ext.textPrimary)
                        Spacer(Modifier.width(6.dp))
                        AirText("Latest", style = AgentWorkspaceTypography.labelLarge, color = ext.textPrimary)
                    }
                }
            }
        }

        if (showRenameDialog) {
            Dialog(onDismissRequest = { showRenameDialog = false }) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ext.raisedSurface, RoundedCornerShape(24.dp))
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AirText("Rename conversation", style = AgentWorkspaceTypography.titleMedium, color = ext.textPrimary)
                    BasicTextField(
                        value = renameTitle,
                        onValueChange = { renameTitle = it },
                        singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(color = ext.textPrimary, fontSize = 16.sp),
                        cursorBrush = SolidColor(ext.accentBlue),
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(ext.insetSurface, RoundedCornerShape(12.dp))
                            .padding(14.dp)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.align(Alignment.End)) {
                        AirButton("Cancel", onClick = { showRenameDialog = false }, style = AirButtonStyle.QUIET)
                        AirButton(
                            "Save",
                            onClick = {
                                onRenameTask(renameTitle.trim())
                                showRenameDialog = false
                            },
                            enabled = renameTitle.isNotBlank()
                        )
                    }
                }
            }
        }

        if (showDeleteDialog) {
            Dialog(onDismissRequest = { showDeleteDialog = false }) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ext.raisedSurface, RoundedCornerShape(24.dp))
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AirText("Delete conversation?", style = AgentWorkspaceTypography.titleMedium, color = ext.textPrimary)
                    AirText(
                        "This permanently deletes the conversation and its history. Project files are not deleted.",
                        style = AgentWorkspaceTypography.bodyMedium,
                        color = ext.textSecondary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.align(Alignment.End)) {
                        AirButton("Cancel", onClick = { showDeleteDialog = false }, style = AirButtonStyle.QUIET)
                        AirButton(
                            "Delete",
                            onClick = {
                                onDeleteTask()
                                showDeleteDialog = false
                            },
                            style = AirButtonStyle.DANGER
                        )
                    }
                }
            }
        }

        taskApproval?.let { req ->
            AirWorkspaceSurface(
                shape = RoundedCornerShape(20.dp),
                color = ext.raisedSurface,
                border = BorderStroke(1.dp, ext.hairlineBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 920.dp)
                    .align(Alignment.CenterHorizontally)
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .testTag("approval_request_card")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AirIcon(Icons.Outlined.Shield, null, Modifier.size(18.dp), ext.accentBlue)
                        Spacer(Modifier.width(8.dp))
                        AirText(
                            "Permission needed",
                            style = AgentWorkspaceTypography.labelMedium,
                            color = ext.textSecondary
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    AirText(req.title, style = AgentWorkspaceTypography.titleMedium, color = ext.textPrimary)
                    if (req.message.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        AirWorkspaceSurface(
                            shape = RoundedCornerShape(12.dp),
                            color = ext.insetSurface,
                            border = BorderStroke(1.dp, ext.hairlineBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            // Long commands scroll inside the card so the buttons stay visible.
                            AirText(
                                text = req.message,
                                fontFamily = CodeFontFamily,
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                                color = ext.textPrimary,
                                modifier = Modifier
                                    .heightIn(max = 160.dp)
                                    .verticalScrollable()
                                    .padding(12.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AirButton(
                            label = "Deny",
                            onClick = { onApprove(req.id, false) },
                            style = AirButtonStyle.DANGER,
                            modifier = Modifier.weight(1f).testTag("approval_deny_button")
                        )
                        AirButton(
                            label = "Allow once",
                            onClick = { onApprove(req.id, true) },
                            modifier = Modifier.weight(1f).testTag("approval_allow_button")
                        )
                    }
                }
            }
        }

        AirWorkspaceSurface(
            shape = RoundedCornerShape(24.dp),
            color = ext.raisedSurface,
            border = BorderStroke(1.dp, ext.hairlineBorder),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 920.dp)
                .align(Alignment.CenterHorizontally)
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val slashSuggestions = if (composerText.startsWith("/") && !composerText.contains(' ')) {
                    listOf("/model", "/clear").filter { it.startsWith(composerText, ignoreCase = true) }
                } else emptyList()
                if (slashSuggestions.isNotEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxWidth()
                            .background(ext.insetSurface, RoundedCornerShape(14.dp))
                            .border(1.dp, ext.hairlineBorder, RoundedCornerShape(14.dp))
                            .padding(vertical = 4.dp)
                    ) {
                        slashSuggestions.forEach { command ->
                            AirWorkspaceSurface(
                                onClick = {
                                    composerText = command
                                    if (command == "/model") { modelSearch = ""; showModelPicker = true; composerText = "" }
                                    else { composerText = ""; attachedContext = null; attachedContextName = null; onStartNewConversation() }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Column(Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                                    AirText(command, style = AgentWorkspaceTypography.bodyMedium, color = ext.textPrimary)
                                    AirText(if (command == "/model") "Choose the model for this chat" else "Start a new conversation and keep this one", style = AgentWorkspaceTypography.bodySmall, color = ext.textSecondary)
                                }
                            }
                        }
                    }
                }
                if (fileSuggestions.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(ext.insetSurface, RoundedCornerShape(14.dp))
                            .border(1.dp, ext.hairlineBorder, RoundedCornerShape(14.dp))
                            .padding(vertical = 4.dp)
                    ) {
                        fileSuggestions.forEach { path ->
                            AirWorkspaceSurface(
                                onClick = { insertProjectFile(path) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AirIcon(Icons.Outlined.Code, null, tint = ext.textSecondary, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(8.dp))
                                    AirText(path, style = AgentWorkspaceTypography.bodyMedium, color = ext.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp, max = 144.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (composerText.isEmpty()) {
                        AirText(
                            text = if (isRunning) "Steer or ask" else "Reply to the agent...",
                            style = AgentWorkspaceTypography.bodyLarge,
                            color = ext.textSecondary
                        )
                    }
                    BasicTextField(
                        value = composerText,
                        onValueChange = { composerText = it },
                        textStyle = AgentWorkspaceTypography.bodyLarge.copy(
                            color = ext.textPrimary,
                            lineHeight = 24.sp
                        ),
                        cursorBrush = SolidColor(ext.accentBlue),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { submitComposer() }),
                        maxLines = 5,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp, max = 144.dp)
                            .verticalScroll(rememberScrollState())
                            .semantics { contentDescription = "Message to the agent" }
                            .testTag("workspace_composer_input")
                    )
                }

                val enabled = composerText.isNotBlank() || attachedContext != null
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AirIconButton(
                            contentDescription = "Add text or code context",
                            onClick = { showContextMenu = true },
                            modifier = Modifier.testTag("workspace_add_context_button")
                        ) {
                            AirIcon(Icons.Rounded.Add, null, tint = ext.textSecondary)
                        }
                        if (attachedContextName != null) {
                            AirWorkspaceSurface(
                                color = ext.accentBlueTint,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.widthIn(max = 150.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 5.dp, bottom = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AirText(attachedContextName!!, style = AgentWorkspaceTypography.labelSmall, color = ext.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    AirIconButton(
                                        contentDescription = "Remove attachment",
                                        onClick = { attachedContext = null; attachedContextName = null },
                                        modifier = Modifier.size(48.dp)
                                    ) { AirText("×", color = ext.textSecondary) }
                                }
                            }
                        }
                    }
                    val permissionLabel = when (approvalPolicy) {
                        ApprovalPolicy.ASK_BASH -> "Risky commands"
                        ApprovalPolicy.ASK_ALL -> "Every change"
                        ApprovalPolicy.AUTO_ALL -> "Auto-run tools"
                    }
                    AirWorkspaceSurface(
                        shape = CircleShape,
                        color = ext.subtleSurface,
                        border = BorderStroke(1.dp, ext.hairlineBorder),
                        onClick = { showPermissionMenu = true },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .semantics { contentDescription = "Execution permissions: $permissionLabel" }
                            .testTag("workspace_permission_selector")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AirIcon(Icons.Outlined.Shield, null, tint = ext.textSecondary, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            AirText(permissionLabel, style = AgentWorkspaceTypography.labelSmall, color = ext.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.width(4.dp))
                            AirIcon(Icons.Rounded.KeyboardArrowDown, null, tint = ext.textSecondary, modifier = Modifier.size(16.dp))
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (isRunning) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(ext.statusDanger)
                                    .clickable(onClick = onStopRun)
                                    .testTag("workspace_stop_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                AirIcon(
                                    imageVector = Icons.Rounded.Stop,
                                    contentDescription = "Stop run",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(if (enabled) ext.accentBlue else ext.subtleSurface)
                                .clickable(enabled = enabled, onClick = { submitComposer() })
                                .testTag("workspace_send_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            AirIcon(
                                imageVector = Icons.Rounded.ArrowUpward,
                                contentDescription = "Send",
                                tint = if (enabled) Color.White else ext.textSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                if (showContextMenu) {
                    Dialog(onDismissRequest = { showContextMenu = false }) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(ext.raisedSurface)
                                .border(1.dp, ext.hairlineBorder, RoundedCornerShape(20.dp))
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AirText("Add context", style = AgentWorkspaceTypography.titleMedium, color = ext.textPrimary)
                            AirText(
                                "Attach a small text or source-code file. Its contents will be included with your next message.",
                                style = AgentWorkspaceTypography.bodySmall,
                                color = ext.textSecondary
                            )
                            AirButton(
                                label = "Choose text / code file",
                                onClick = {
                                    showContextMenu = false
                                    attachmentPicker.launch(arrayOf("text/*", "application/json", "application/xml", "application/javascript", "application/x-yaml"))
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                if (showPermissionMenu) {
                    Dialog(onDismissRequest = { showPermissionMenu = false }) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(ext.raisedSurface)
                                .border(1.dp, ext.hairlineBorder, RoundedCornerShape(20.dp))
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AirText("Execution permissions", style = AgentWorkspaceTypography.titleMedium, color = ext.textPrimary)
                            AirText(
                                "This changes which agent tools require approval. Android sandbox and granted workspace access still apply.",
                                style = AgentWorkspaceTypography.bodySmall,
                                color = ext.textSecondary
                            )
                            @Composable
                            fun policyOption(policy: ApprovalPolicy, title: String, detail: String) {
                                AirWorkspaceSurface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (approvalPolicy == policy) ext.accentBlueTint else ext.subtleSurface,
                                    border = BorderStroke(1.dp, if (approvalPolicy == policy) ext.accentBlue.copy(alpha = 0.35f) else ext.hairlineBorder),
                                    onClick = {
                                        showPermissionMenu = false
                                        onUpdateApprovalPolicy(policy)
                                    },
                                    modifier = Modifier.fillMaxWidth().testTag("permission_option_${policy.name.lowercase()}")
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            AirText(title, style = AgentWorkspaceTypography.labelLarge, color = ext.textPrimary)
                                            AirText(detail, style = AgentWorkspaceTypography.bodySmall, color = ext.textSecondary)
                                        }
                                        if (approvalPolicy == policy) {
                                            AirIcon(Icons.Outlined.Check, contentDescription = "Selected", tint = ext.accentBlue, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                            policyOption(
                                ApprovalPolicy.ASK_BASH,
                                "Ask before risky commands",
                                "File reads and edits are allowed; shell commands need approval."
                            )
                            policyOption(
                                ApprovalPolicy.ASK_ALL,
                                "Ask before every change",
                                "Request approval for shell commands and file writes or edits."
                            )
                            policyOption(
                                ApprovalPolicy.AUTO_ALL,
                                "Allow agent tools",
                                "Run supported tools without approval prompts. Platform limits still apply."
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Modifier.verticalScrollable(): Modifier =
    this.then(Modifier.verticalScroll(rememberScrollState()))

@Composable
private fun ToolGroup(entries: List<ChatTimelineEntity>) {
    if (entries.size == 1) {
        ToolExecutionRow(entries.first())
        return
    }
    val ext = LocalAirCodeColors.current
    val running = entries.any { !it.isCompleted }
    val failed = entries.count { it.isError }
    var choice by remember { mutableStateOf<Boolean?>(null) }
    val expanded = choice ?: running

    Column(Modifier.fillMaxWidth()) {
        AirWorkspaceSurface(
            onClick = { choice = !expanded },
            shape = RoundedCornerShape(10.dp),
            color = Color.Transparent,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.heightIn(min = 48.dp).padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AirIcon(Icons.Outlined.Layers, null, Modifier.size(16.dp), ext.textSecondary)
                Spacer(Modifier.width(8.dp))
                AirText(
                    text = buildString {
                        append(if (running) "Working through " else "Ran ")
                        append("${entries.size} steps")
                        if (failed > 0) append(", $failed failed")
                    },
                    style = AgentWorkspaceTypography.bodySmall,
                    color = if (failed > 0) ext.statusDanger else ext.textSecondary,
                    modifier = Modifier.weight(1f)
                )
                AirIcon(
                    if (expanded) Icons.Rounded.KeyboardArrowDown else Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    null,
                    Modifier.size(16.dp),
                    ext.textSecondary
                )
            }
        }
        AnimatedVisibility(visible = expanded) {
            Column(Modifier.padding(start = 20.dp)) {
                entries.forEach { ToolExecutionRow(it) }
            }
        }
    }
}

@Composable
private fun ToolExecutionRow(entry: ChatTimelineEntity) {
    val ext = LocalAirCodeColors.current
    val clipboard = LocalClipboardManager.current
    var expanded by remember { mutableStateOf(false) }
    val rawToolName = entry.toolName.orEmpty()
    val toolLabel = when (rawToolName.lowercase()) {
        "read" -> "Read file"
        "write" -> "Write file"
        "edit" -> "Edit file"
        "bash" -> "Run command"
        "find" -> "Find files"
        "grep" -> "Search files"
        "ls" -> "List directory"
        else -> rawToolName.ifBlank { "Tool" }
            .replace('_', ' ')
            .replaceFirstChar { it.uppercase() }
    }
    val stateLabel = when {
        !entry.isCompleted -> "Running"
        entry.isError -> "Failed"
        else -> "Completed"
    }
    val summary = entry.toolArgsJson.orEmpty().trim()
    val toolIcon = when (rawToolName.lowercase()) {
        "read" -> Icons.Outlined.Code
        "write", "edit" -> Icons.Outlined.Edit
        "bash" -> Icons.Outlined.Terminal
        "find", "grep", "ls" -> Icons.Outlined.Folder
        else -> Icons.Outlined.Layers
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable { expanded = !expanded }
                .heightIn(min = 48.dp)
                .padding(horizontal = 8.dp)
                .testTag("tool_row_${entry.id}"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!entry.isCompleted) {
                AirSpinner(Modifier.size(14.dp), ext.accentBlue)
            } else {
                AirIcon(
                    imageVector = if (entry.isError) Icons.Rounded.ErrorOutline else toolIcon,
                    contentDescription = null,
                    tint = if (entry.isError) ext.statusDanger else ext.textSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
            Spacer(Modifier.width(8.dp))
            AirText(
                text = toolLabel,
                style = AgentWorkspaceTypography.bodySmall,
                color = ext.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            AirText(
                text = stateLabel,
                style = AgentWorkspaceTypography.labelSmall,
                color = when {
                    !entry.isCompleted -> ext.accentBlue
                    entry.isError -> ext.statusDanger
                    else -> ext.textSecondary
                }
            )
            Spacer(Modifier.width(4.dp))
            AirIcon(
                imageVector = if (expanded) Icons.Rounded.KeyboardArrowDown else Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = if (expanded) "Collapse tool details" else "Expand tool details",
                tint = ext.textSecondary,
                modifier = Modifier.size(16.dp)
            )
        }

        AnimatedVisibility(visible = expanded) {
            AirWorkspaceSurface(
                shape = RoundedCornerShape(12.dp),
                color = ext.insetSurface,
                border = BorderStroke(1.dp, ext.hairlineBorder),
                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    if (summary.isNotBlank()) {
                        AirText(
                            text = "Input",
                            style = AgentWorkspaceTypography.labelSmall,
                            color = ext.textSecondary
                        )
                        Spacer(Modifier.height(4.dp))
                        AirText(
                            text = summary,
                            fontFamily = CodeFontFamily,
                            fontSize = 11.sp,
                            lineHeight = 16.sp,
                            color = ext.textPrimary
                        )
                    }
                    if (!entry.toolOutput.isNullOrBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            AirText("Output", style = AgentWorkspaceTypography.labelSmall, color = ext.textSecondary)
                            AirIconButton(
                                contentDescription = "Copy tool output",
                                onClick = { clipboard.setText(AnnotatedString(entry.toolOutput)) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                AirIcon(Icons.Outlined.ContentCopy, null, Modifier.size(16.dp), ext.textSecondary)
                            }
                        }
                        AirText(
                            text = entry.toolOutput,
                            fontFamily = CodeFontFamily,
                            fontSize = 11.sp,
                            lineHeight = 16.sp,
                            color = if (entry.isError) ext.diffDeletedText else ext.textSecondary,
                            modifier = Modifier.fillMaxWidth().heightIn(max = 240.dp).verticalScroll(rememberScrollState())
                        )
                    }
                    if (entry.isError) {
                        Spacer(Modifier.height(6.dp))
                        AirText(
                            text = "This tool reported an error.",
                            style = AgentWorkspaceTypography.labelSmall,
                            color = ext.statusDanger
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
    val clipboard = LocalClipboardManager.current
    val platformUriHandler = LocalUriHandler.current
    val safeUriHandler = remember(platformUriHandler) {
        object : UriHandler {
            override fun openUri(uri: String) {
                val parsed = Uri.parse(uri)
                if (
                    (parsed.scheme.equals("https", ignoreCase = true) ||
                        parsed.scheme.equals("http", ignoreCase = true)) &&
                    !parsed.host.isNullOrBlank()
                ) {
                    platformUriHandler.openUri(uri)
                }
            }
        }
    }
    val markdownColors = remember(ext) {
        DefaultMarkdownColors(
            text = ext.textPrimary,
            codeBackground = ext.insetSurface,
            inlineCodeBackground = ext.subtleSurface,
            dividerColor = ext.hairlineBorder,
            tableBackground = ext.subtleSurface
        )
    }
    val bodyStyle = TextStyle(color = ext.textPrimary, fontSize = 14.sp, lineHeight = 22.sp)
    val markdownTypography = remember(ext) {
        DefaultMarkdownTypography(
            h1 = bodyStyle.copy(fontSize = 24.sp, fontWeight = FontWeight.Bold),
            h2 = bodyStyle.copy(fontSize = 21.sp, fontWeight = FontWeight.SemiBold),
            h3 = bodyStyle.copy(fontSize = 18.sp, fontWeight = FontWeight.SemiBold),
            h4 = bodyStyle.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
            h5 = bodyStyle.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium),
            h6 = bodyStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium),
            text = bodyStyle,
            code = bodyStyle.copy(fontFamily = CodeFontFamily, fontSize = 12.sp, lineHeight = 18.sp),
            inlineCode = bodyStyle.copy(fontFamily = CodeFontFamily, fontSize = 13.sp),
            quote = bodyStyle.copy(color = ext.textSecondary),
            paragraph = bodyStyle,
            ordered = bodyStyle,
            bullet = bodyStyle,
            list = bodyStyle,
            textLink = TextLinkStyles(style = SpanStyle(color = ext.accentBlue, textDecoration = TextDecoration.Underline)),
            table = bodyStyle
        )
    }
    val codeComponents = remember {
        markdownComponents(
            codeBlock = highlightedCodeBlock,
            codeFence = highlightedCodeFence
        )
    }
    var showThinking by remember { mutableStateOf(false) }
    val streamingMarkdownState = rememberStreamingMarkdownState()
    var streamedContent by remember(entry.id) { mutableStateOf("") }
    var streamStateValid by remember(entry.id) { mutableStateOf(true) }

    LaunchedEffect(entry.id, entry.content) {
        if (entry.content.startsWith(streamedContent)) {
            val delta = entry.content.substring(streamedContent.length)
            if (delta.isNotEmpty()) streamingMarkdownState.append(delta)
            streamedContent = entry.content
        } else {
            // Runtime corrections cannot be appended safely to the parser's immutable stream.
            streamStateValid = false
            streamedContent = entry.content
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        if (entry.thinking.isNotBlank()) {
            AirText(
                text = if (showThinking) "Hide reasoning" else "View reasoning",
                style = AgentWorkspaceTypography.labelMedium,
                color = ext.accentBlue,
                modifier = Modifier
                    .clickable(role = Role.Button) { showThinking = !showThinking }
                    .semantics { contentDescription = if (showThinking) "Hide reasoning" else "View reasoning" }
                    .padding(vertical = 8.dp)
            )
            AnimatedVisibility(visible = showThinking) {
                AirWorkspaceSurface(
                    shape = RoundedCornerShape(12.dp),
                    color = ext.insetSurface,
                    border = BorderStroke(1.dp, ext.hairlineBorder),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                ) {
                    AirText(
                        text = entry.thinking,
                        style = AgentWorkspaceTypography.bodySmall,
                        color = ext.textSecondary,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        CompositionLocalProvider(LocalUriHandler provides safeUriHandler) {
            if (entry.content.isNotBlank()) {
                if (entry.isCompleted || !streamStateValid) {
                    val markdownState = rememberMarkdownState(
                        content = entry.content,
                        retainState = true
                    )
                    Markdown(
                        markdownState = markdownState,
                        colors = markdownColors,
                        typography = markdownTypography,
                        components = codeComponents,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Markdown(
                        streamingMarkdownState = streamingMarkdownState,
                        colors = markdownColors,
                        typography = markdownTypography,
                        components = codeComponents,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (entry.isCompleted) {
                    AirIconButton(
                        contentDescription = "Copy response",
                        onClick = { clipboard.setText(AnnotatedString(entry.content)) }
                    ) {
                        AirIcon(Icons.Outlined.ContentCopy, null, Modifier.size(18.dp), ext.textSecondary)
                    }
                }
            }
        }
    }
}
