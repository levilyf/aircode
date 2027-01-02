package com.example.ui.screens

import com.example.ui.components.AirText
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material.icons.outlined.ArrowForward
import androidx.compose.material.icons.outlined.CompareArrows
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Extension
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
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.security.ApprovalPolicy
import com.example.data.security.ComposerMode
import com.example.data.security.ProviderCredential
import com.example.runtime.AgentModelInfo
import com.example.runtime.ModelProvidersCatalog
import com.example.data.local.AgentTaskEntity
import com.example.data.local.ChatTimelineEntity
import com.example.data.local.ProjectEntity
import com.example.data.local.TaskStatus
import com.example.data.local.TimelineRole
import com.example.runtime.AgentApprovalRequest
import com.example.runtime.AgentImageInput
import com.example.runtime.AgentMessageUsage
import com.example.runtime.EditorBridgeUpdate
import com.example.runtime.ExtensionUiPrompt
import com.example.runtime.ExtensionWorkspaceUiState
import com.example.runtime.PiExtensionShortcut
import com.example.runtime.PiSlashCommand
import com.example.runtime.SessionTreeNode
import com.example.runtime.ThinkingState
import com.example.ui.components.AirComposer
import com.example.ui.components.AirAnchoredPopup
import com.example.ui.components.AirPopupItem
import com.example.ui.components.AirComposerModelOption
import com.example.ui.components.AirComposerAction
import com.example.ui.components.AirComposerSuggestion
import com.example.ui.components.AirComposerQueueItem
import com.example.ui.components.AirThinking
import com.example.ui.components.AirButton
import com.example.ui.components.AirIconButton
import com.example.ui.components.AirButtonStyle
import com.example.ui.components.airPressScale
import com.example.ui.components.rememberReducedMotion
import com.example.ui.theme.CodeFontFamily
import com.example.ui.theme.LocalAirCodeColors
import com.example.workspace.WorkspaceDiffReport
import com.mikepenz.markdown.compose.components.markdownComponents
import com.mikepenz.markdown.compose.elements.MarkdownHighlightedCodeBlock
import com.mikepenz.markdown.compose.elements.MarkdownHighlightedCodeFence
import com.mikepenz.markdown.compose.Markdown
import com.mikepenz.markdown.model.DefaultMarkdownColors
import com.mikepenz.markdown.model.DefaultMarkdownTypography
import com.mikepenz.markdown.model.rememberMarkdownState
import com.mikepenz.markdown.model.rememberStreamingMarkdownState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.InputStreamReader
import java.util.Locale


private object AgentWorkspaceTypography {
    val titleMedium = TextStyle(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold)
    val bodySmall = TextStyle(fontSize = 13.sp, lineHeight = 18.sp)
    val labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium)
    val labelSmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium)
    val bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 22.sp)
    val bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp)
    val labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium)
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
            .then(if (border != null) Modifier.border(border, shape) else Modifier)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
    ) {
        content()
    }
}

@Composable
private fun AirSpinner(modifier: Modifier = Modifier, color: Color) {
    val motionReduced = rememberReducedMotion()
    val rotation = if (motionReduced) 0f else {
        val transition = rememberInfiniteTransition(label = "tool-progress")
        val animated by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing)),
            label = "tool-progress-rotation"
        )
        animated
    }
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

private fun splitSlashCommandClient(input: String): Pair<String, String>? {
    val trimmed = input.trim()
    if (!trimmed.startsWith("/")) return null
    val firstSpace = trimmed.indexOfFirst { it.isWhitespace() }
    return if (firstSpace < 0) {
        trimmed.lowercase(Locale.ROOT) to ""
    } else {
        trimmed.substring(0, firstSpace).lowercase(Locale.ROOT) to trimmed.substring(firstSpace + 1).trim()
    }
}

private fun unquoteSlashArg(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.length >= 2 && ((trimmed.startsWith("\"") && trimmed.endsWith("\"")) || (trimmed.startsWith("'") && trimmed.endsWith("'")))) {
        return trimmed.substring(1, trimmed.length - 1)
    }
    return trimmed
}

private fun formatUsageBadge(usage: AgentMessageUsage?): String? {
    if (usage == null) return null
    val parts = buildList {
        usage.totalTokens?.let { add("%,d tok".format(Locale.US, it)) }
        usage.totalCostUsd?.let { add(String.format(Locale.US, "$%.4f", it)) }
    }
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
}

private fun matchesShortcutCombo(event: KeyEvent, combo: String): Boolean {
    if (event.type != KeyEventType.KeyDown) return false
    val parts = combo.lowercase(Locale.ROOT).split("+").map { it.trim() }.filter { it.isNotEmpty() }
    if (parts.isEmpty()) return false
    val needCtrl = parts.contains("ctrl") || parts.contains("control")
    val needAlt = parts.contains("alt")
    val needShift = parts.contains("shift")
    if (!needCtrl && !needAlt) return false
    if (event.isCtrlPressed != needCtrl || event.isAltPressed != needAlt || event.isShiftPressed != needShift) {
        return false
    }
    val keyToken = parts.lastOrNull { it !in setOf("ctrl", "control", "alt", "shift") } ?: return false
    return when {
        keyToken.length == 1 -> {
            val ch = event.utf16CodePoint
            ch > 0 && ch.toChar().lowercaseChar() == keyToken[0]
        }
        keyToken == "enter" || keyToken == "return" -> event.key == Key.Enter
        keyToken == "tab" -> event.key == Key.Tab
        keyToken == "space" -> event.key == Key.Spacebar
        keyToken == "escape" || keyToken == "esc" -> event.key == Key.Escape
        else -> false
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
    activeExtensionPrompt: ExtensionUiPrompt? = null,
    extensionUiState: ExtensionWorkspaceUiState = ExtensionWorkspaceUiState(),
    thinkingState: ThinkingState = ThinkingState(),
    runtimeCommands: List<PiSlashCommand> = emptyList(),
    runtimeShortcuts: List<PiExtensionShortcut> = emptyList(),
    editorBridgeUpdates: Flow<EditorBridgeUpdate> = emptyFlow(),
    taskUsage: AgentMessageUsage? = null,
    lastTurnUsage: AgentMessageUsage? = null,
    sessionTreeNodes: List<SessionTreeNode> = emptyList(),
    composerMode: ComposerMode,
    diffReport: WorkspaceDiffReport?,
    onBack: () -> Unit,
    onSendFollowUp: (String, List<AgentImageInput>) -> Unit,
    onQueueFollowUp: (String, List<AgentImageInput>) -> Unit = { msg, imgs -> onSendFollowUp(msg, imgs) },
    onUpdateComposerMode: (ComposerMode) -> Unit,
    onApprovePlan: () -> Unit = {},
    onAttachmentError: (String) -> Unit,
    onStopRun: () -> Unit,
    onApprove: (String, Boolean) -> Unit,
    onRespondExtensionPrompt: (requestId: String, value: String?, cancelled: Boolean) -> Unit = { _, _, _ -> },
    onSelectThinkingLevel: (String) -> Unit = {},
    onCycleThinkingLevel: () -> Unit = {},
    onCycleModel: () -> Unit = {},
    onCompactSession: () -> Unit = {},
    onCompactWithInstructions: (String?) -> Unit = { _ -> onCompactSession() },
    onSyncEditorState: (String, Int, Int) -> Unit = { _, _, _ -> },
    onTriggerShortcut: (String) -> Unit = {},
    onLoadSessionTree: () -> Unit = {},
    onNavigateSessionTree: (String) -> Unit = {},
    onForkSession: (String) -> Unit = {},
    onExportSession: ((String) -> Unit) -> Unit = {},
    onImportSession: (ProjectEntity, Uri) -> Unit = { _, _ -> },
    onReloadResources: () -> Unit = {},
    onDecodeImage: suspend (Uri, String, String) -> Result<Pair<String, AgentImageInput>> = { _, _, _ ->
        Result.failure(UnsupportedOperationException("Image decoding unavailable"))
    },
    onOpenReviewChanges: (String) -> Unit,
    onOpenExplorer: (String) -> Unit,
    onOpenEditor: (String) -> Unit,
    onOpenTerminal: (String) -> Unit,
    onTogglePin: () -> Unit,
    onRenameTask: (String) -> Unit,
    onArchiveTask: () -> Unit,
    onDeleteTask: () -> Unit,
    onOpenSubagents: () -> Unit,
    onOpenMarketplace: () -> Unit = {},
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
    val reducedMotion = rememberReducedMotion()
    var copyToastCount by remember { mutableIntStateOf(0) }
    var showCopiedToast by remember { mutableStateOf(false) }
    LaunchedEffect(copyToastCount) {
        if (copyToastCount > 0) {
            showCopiedToast = true
            delay(1500)
            showCopiedToast = false
        }
    }
    var composerValue by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(""))
    }
    val composerText = composerValue.text
    LaunchedEffect(composerValue.text, composerValue.selection) {
        onSyncEditorState(
            composerValue.text,
            composerValue.selection.start,
            composerValue.selection.end
        )
    }
    LaunchedEffect(editorBridgeUpdates, task?.id) {
        editorBridgeUpdates.collect { update ->
            if (update.taskId.isBlank() || update.taskId == task?.id) {
                val targetCursor = (update.selectionEnd ?: update.text.length).coerceIn(0, update.text.length)
                composerValue = TextFieldValue(
                    text = update.text,
                    selection = TextRange(targetCursor)
                )
            }
        }
    }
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
        val updated = composerText.substring(0, start) + "@$path " + composerText.substring(end)
        val caret = (start + path.length + 2).coerceAtMost(updated.length)
        composerValue = TextFieldValue(updated, TextRange(caret))
    }
    var showMenu by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showTreeDialog by remember { mutableStateOf(false) }
    var showSessionInfoDialog by remember { mutableStateOf(false) }
    var exportedJsonl by remember { mutableStateOf<String?>(null) }
    var queueFollowUpMode by rememberSaveable(task?.id) { mutableStateOf(false) }
    var attachedContext by rememberSaveable(task?.id) { mutableStateOf<String?>(null) }
    var attachedContextName by rememberSaveable(task?.id) { mutableStateOf<String?>(null) }
    val attachedImages = remember(task?.id) { mutableStateListOf<Pair<String, AgentImageInput>>() }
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
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                onDecodeImage(uri, selectedProviderId, selectedModelId)
                    .onSuccess { attachedImages.add(it) }
                    .onFailure { onAttachmentError(it.message ?: "Could not attach image") }
            }
        }
    }
    val sessionImportPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val activeProj = project
        if (uri != null && activeProj != null) {
            onImportSession(activeProj, uri)
        }
    }
    var renameTitle by rememberSaveable(task?.id) { mutableStateOf(task?.title.orEmpty()) }
    var follow by remember { mutableStateOf(true) }
    val listState = rememberLazyListState()

    val modelOptions = remember(availableModels, credentials) {
        ModelProvidersCatalog.providers.flatMap { provider ->
            val saved = credentials[provider.id]
            val configured = saved != null && (saved.apiKey.isNotBlank() || (provider.id == "openai-compatible" && saved.baseUrl.isNotBlank()))
            if (!configured) emptyList() else {
                (availableModels.filter { it.provider == provider.id }.map { it.id } + provider.defaultModels).distinct().map { id ->
                    val fullName = availableModels.firstOrNull { it.provider == provider.id && it.id == id }?.name?.takeIf { it.isNotBlank() } ?: id
                    AirComposerModelOption(provider.id, provider.displayName, id, fullName)
                }
            }
        }
    }
    val isRunning = task?.status == TaskStatus.RUNNING || task?.status == TaskStatus.WAITING_APPROVAL
    var runStartedAtMillis by remember(task?.id) {
        mutableLongStateOf(task?.updatedAt ?: System.currentTimeMillis())
    }
    var wasRunning by remember(task?.id) { mutableStateOf(isRunning) }
    LaunchedEffect(isRunning) {
        if (isRunning && !wasRunning) runStartedAtMillis = System.currentTimeMillis()
        wasRunning = isRunning
    }

    fun executeSlashAction(rawCommand: String): Boolean {
        val parsed = splitSlashCommandClient(rawCommand) ?: return false
        val (name, rawArgs) = parsed
        return when (name) {
            "/model" -> { onOpenModelSettings(); true }
            "/cycle-model" -> { onCycleModel(); true }
            "/clear", "/new" -> {
                attachedContext = null
                attachedContextName = null
                attachedImages.clear()
                onStartNewConversation()
                true
            }
            "/compact" -> {
                onCompactWithInstructions(rawArgs.takeIf { it.isNotBlank() }?.let(::unquoteSlashArg))
                true
            }
            "/name" -> {
                val cleanTitle = unquoteSlashArg(rawArgs)
                if (cleanTitle.isNotBlank()) {
                    onRenameTask(cleanTitle)
                } else {
                    renameTitle = task?.title.orEmpty()
                    showRenameDialog = true
                }
                true
            }
            "/session" -> { showSessionInfoDialog = true; true }
            "/copy" -> {
                val latestAssistant = timeline.lastOrNull { it.role == TimelineRole.ASSISTANT && it.content.isNotBlank() }?.content
                if (latestAssistant != null) {
                    clipboard.setText(AnnotatedString(latestAssistant))
                    copyToastCount++
                }
                true
            }
            "/reload" -> { onReloadResources(); true }
            "/tree", "/fork" -> { onLoadSessionTree(); showTreeDialog = true; true }
            "/thinking" -> { onCycleThinkingLevel(); true }
            "/export" -> { onExportSession { exportedJsonl = it }; true }
            "/quit", "/exit" -> { onBack(); true }
            else -> false
        }
    }

    fun submitComposer() {
        val command = composerText.trim()
        if (command.startsWith("/") && executeSlashAction(command)) {
            composerValue = TextFieldValue("")
            return
        }
        if (composerText.isBlank() && attachedContext == null && attachedImages.isEmpty()) return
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
        val images = attachedImages.map { it.second }
        if (isRunning && queueFollowUpMode) {
            onQueueFollowUp(message, images)
        } else {
            onSendFollowUp(message, images)
        }
        composerValue = TextFieldValue("")
        attachedContext = null
        attachedContextName = null
        attachedImages.clear()
        follow = true
    }

    val taskApproval = pendingApproval?.takeIf { it.taskId == task?.id }
    val scopedExtensionPrompt = activeExtensionPrompt?.takeIf { it.taskId.isBlank() || it.taskId == task?.id }
    val scopedExtUi = if (extensionUiState.taskId == null || extensionUiState.taskId == task?.id) {
        extensionUiState
    } else {
        ExtensionWorkspaceUiState()
    }
    LaunchedEffect(composerMode, taskApproval?.id) {
        if (composerMode == ComposerMode.PLAN && taskApproval != null) onApprove(taskApproval.id, false)
    }
    val blocks = remember(timeline) { groupTimeline(timeline) }
    val lastUserPrompt = timeline.lastOrNull { it.role == TimelineRole.USER }?.content
    val canRetry = task?.status == TaskStatus.FAILED && !lastUserPrompt.isNullOrBlank()
    val retryLastPrompt: () -> Unit = {
        lastUserPrompt?.takeIf { it.isNotBlank() }?.let { onSendFollowUp(it, emptyList()) }
    }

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
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when {
                    keyEvent.key == Key.Tab && keyEvent.isShiftPressed -> {
                        onCycleThinkingLevel()
                        true
                    }
                    keyEvent.key == Key.M && keyEvent.isAltPressed -> {
                        onCycleModel()
                        true
                    }
                    keyEvent.key == Key.Escape && isRunning -> {
                        onStopRun()
                        true
                    }
                    else -> {
                        val matched = runtimeShortcuts.firstOrNull { matchesShortcutCombo(keyEvent, it.key) }
                        if (matched != null) {
                            onTriggerShortcut(matched.key)
                            true
                        } else {
                            false
                        }
                    }
                }
            }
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
                Box(Modifier.size(36.dp).clip(CircleShape).background(ext.fill), contentAlignment = Alignment.Center) {
                    AirIcon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = ext.textPrimary)
                }
            }
            Column(modifier = Modifier.weight(1f).padding(horizontal = 4.dp)) {
                AirText(
                    text = scopedExtUi.customTitle?.takeIf { it.isNotBlank() } ?: task?.title ?: "Conversation",
                    style = AgentWorkspaceTypography.titleMedium,
                    color = ext.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val usageBadge = formatUsageBadge(taskUsage)
                val subtitle = buildString {
                    append(project?.name ?: "No project")
                    if (usageBadge != null) {
                        append(" \u00b7 ")
                        append(usageBadge)
                    }
                }
                AirText(
                    text = subtitle,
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
                    Box(Modifier.size(36.dp).clip(CircleShape).background(ext.fill), contentAlignment = Alignment.Center) {
                        AirIcon(Icons.Rounded.MoreVert, null, tint = ext.textPrimary)
                    }
                }
                AirAnchoredPopup(showMenu, { showMenu = false }, "Conversation", alignEnd = true, maxHeight = 540.dp, width = 236.dp) {
                    AirText("Project tools", style = AgentWorkspaceTypography.labelSmall, color = ext.textSecondary, modifier = Modifier.padding(start = 10.dp, top = 4.dp, bottom = 4.dp))
                    if (project != null) {
                        AirPopupItem("Files", icon = Icons.Outlined.Folder) { showMenu = false; onOpenExplorer(project.id) }
                        AirPopupItem("Editor", icon = Icons.Outlined.Code) { showMenu = false; onOpenEditor(project.id) }
                        AirPopupItem("Review changes", icon = Icons.Outlined.CompareArrows) { showMenu = false; onOpenReviewChanges(project.id) }
                        AirPopupItem("Terminal", icon = Icons.Outlined.Terminal) { showMenu = false; onOpenTerminal(project.id) }
                    }
                    AirPopupItem("Subagents", icon = Icons.Outlined.Layers) { showMenu = false; onOpenSubagents() }
                    AirPopupItem("MCP & Skills", icon = Icons.Outlined.Extension) { showMenu = false; onOpenMarketplace() }
                    AirText("Session & Pi", style = AgentWorkspaceTypography.labelSmall, color = ext.textSecondary, modifier = Modifier.padding(start = 10.dp, top = 10.dp, bottom = 4.dp))
                    AirPopupItem("Cycle model", icon = Icons.Outlined.CompareArrows) { showMenu = false; onCycleModel() }
                    AirPopupItem("Session usage & info", icon = Icons.Outlined.Layers) { showMenu = false; showSessionInfoDialog = true }
                    AirPopupItem("Compact context", icon = Icons.Outlined.Layers) { showMenu = false; onCompactSession() }
                    AirPopupItem("Branches & fork", icon = Icons.Outlined.CompareArrows) { showMenu = false; onLoadSessionTree(); showTreeDialog = true }
                    AirPopupItem("Export JSONL", icon = Icons.Outlined.ContentCopy) { showMenu = false; onExportSession { exportedJsonl = it } }
                    if (project != null) {
                        AirPopupItem("Import JSONL", icon = Icons.Outlined.Folder) { showMenu = false; sessionImportPicker.launch(arrayOf("application/json", "text/*", "*/*")) }
                    }
                    AirPopupItem("Reload Pi resources", icon = Icons.Outlined.Extension) { showMenu = false; onReloadResources() }
                    AirText("Conversation", style = AgentWorkspaceTypography.labelSmall, color = ext.textSecondary, modifier = Modifier.padding(start = 10.dp, top = 10.dp, bottom = 4.dp))
                    AirPopupItem(if (task?.isPinned == true) "Unpin" else "Pin", icon = Icons.Outlined.PushPin) { showMenu = false; onTogglePin() }
                    AirPopupItem("Rename", icon = Icons.Outlined.Edit) { showMenu = false; renameTitle = task?.title.orEmpty(); showRenameDialog = true }
                    AirPopupItem("Archive", icon = Icons.Outlined.Archive) { showMenu = false; onArchiveTask() }
                    AirPopupItem("Delete", icon = Icons.Outlined.Delete, destructive = true) { showMenu = false; showDeleteDialog = true }
                }
            }
        }

        if (!scopedExtUi.headerText.isNullOrBlank() || scopedExtUi.statuses.isNotEmpty() || scopedExtUi.widgets.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 960.dp)
                    .align(Alignment.CenterHorizontally)
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                scopedExtUi.headerText?.takeIf { it.isNotBlank() }?.let { header ->
                    AirText(
                        text = header,
                        style = AgentWorkspaceTypography.bodySmall,
                        color = ext.textSecondary,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
                if (scopedExtUi.statuses.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        scopedExtUi.statuses.forEach { (key, value) ->
                            AirWorkspaceSurface(
                                shape = RoundedCornerShape(10.dp),
                                color = ext.subtleSurface,
                                border = BorderStroke(1.dp, ext.hairlineBorder)
                            ) {
                                AirText(
                                    text = "$key: $value",
                                    style = AgentWorkspaceTypography.labelSmall,
                                    color = ext.textSecondary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
                scopedExtUi.widgets.forEach { (key, lines) ->
                    if (lines.isNotEmpty()) {
                        AirWorkspaceSurface(
                            shape = RoundedCornerShape(12.dp),
                            color = ext.insetSurface,
                            border = BorderStroke(1.dp, ext.hairlineBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                AirText(key, style = AgentWorkspaceTypography.labelSmall, color = ext.textSecondary)
                                lines.forEach { line ->
                                    AirText(line, style = AgentWorkspaceTypography.bodySmall, color = ext.textPrimary)
                                }
                            }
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
            val streamFadeIn = if (reducedMotion) snap<Float>() else tween<Float>(180)
            val streamPlace = if (reducedMotion) snap<androidx.compose.ui.unit.IntOffset>() else spring<androidx.compose.ui.unit.IntOffset>(dampingRatio = 0.86f, stiffness = 420f)
            val streamFadeOut = if (reducedMotion) snap<Float>() else tween<Float>(120)
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 64.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                items(blocks, key = { it.first().id }) { block ->
                    val item = block.first()
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem(
                                fadeInSpec = streamFadeIn,
                                placementSpec = streamPlace,
                                fadeOutSpec = streamFadeOut
                            )
                    ) {
                        when (item.role) {
                            TimelineRole.USER -> {
                                var showMessageMenu by remember(item.id) { mutableStateOf(false) }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    Box {
                                        AirWorkspaceSurface(
                                            shape = RoundedCornerShape(18.dp),
                                            color = ext.fill,
                                            modifier = Modifier.fillMaxWidth(0.85f).widthIn(max = 520.dp)
                                                .combinedClickable(
                                                    onClick = {},
                                                    onLongClick = { showMessageMenu = true }
                                                )
                                        ) {
                                            AirText(
                                                text = item.content,
                                                style = AgentWorkspaceTypography.bodyLarge,
                                                color = ext.textPrimary,
                                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                                            )
                                        }
                                        AirAnchoredPopup(showMessageMenu, { showMessageMenu = false }, "Message actions", alignEnd = true) {
                                            AirPopupItem("Copy", icon = Icons.Outlined.ContentCopy) {
                                                clipboard.setText(AnnotatedString(item.content))
                                                copyToastCount++
                                                showMessageMenu = false
                                            }
                                            if (canRetry && item.content == lastUserPrompt) {
                                                AirPopupItem("Retry", icon = Icons.Outlined.ArrowForward) {
                                                    showMessageMenu = false
                                                    retryLastPrompt()
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            TimelineRole.TOOL -> ToolGroup(block, defaultExpanded = scopedExtUi.toolsExpanded)

                            TimelineRole.ASSISTANT -> AssistantMessageBlock(
                                entry = item,
                                canRetry = canRetry && timeline.lastOrNull { it.role == TimelineRole.ASSISTANT }?.id == item.id,
                                onRetry = retryLastPrompt,
                                onCopied = { copyToastCount++ }
                            )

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
                                    Column(Modifier.weight(1f)) {
                                        AirText(
                                            item.content,
                                            style = AgentWorkspaceTypography.bodyMedium,
                                            color = ext.diffDeletedText
                                        )
                                        if (canRetry) {
                                            AirButton(
                                                label = "Retry",
                                                onClick = retryLastPrompt,
                                                style = AirButtonStyle.QUIET,
                                                modifier = Modifier.align(Alignment.End).padding(top = 8.dp)
                                            )
                                        }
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
                }

                if (isRunning && taskApproval == null && scopedExtUi.workingVisible) {
                    item(key = "live_progress_row") {
                        val liveLabel = scopedExtUi.workingMessage?.takeIf { it.isNotBlank() }
                            ?: waitingStatusLabel(task?.currentActivitySummary.orEmpty())
                        AirThinking(
                            status = liveLabel,
                            startedAtMillis = runStartedAtMillis,
                            modifier = Modifier
                                .animateItem(
                                    fadeInSpec = streamFadeIn,
                                    placementSpec = streamPlace,
                                    fadeOutSpec = streamFadeOut
                                )
                                .testTag("chat_waiting_status")
                        )
                    }
                }
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = !follow && listState.canScrollForward,
                enter = if (reducedMotion) EnterTransition.None else fadeIn(tween(150)) + scaleIn(initialScale = 0.84f, animationSpec = spring(dampingRatio = 0.78f, stiffness = 560f)) + slideInVertically(tween(160)) { it / 2 },
                exit = if (reducedMotion) ExitTransition.None else fadeOut(tween(120)) + scaleOut(targetScale = 0.84f, animationSpec = tween(120)) + slideOutVertically(tween(120)) { it / 2 },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 2.dp)
            ) {
                val scrollInteraction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .airPressScale(scrollInteraction, pressedScale = 0.92f)
                        .size(48.dp)
                        .clip(CircleShape)
                        .semantics { contentDescription = "Scroll to latest message" }
                        .clickable(
                            interactionSource = scrollInteraction,
                            indication = LocalIndication.current,
                            role = Role.Button
                        ) {
                            follow = true
                            scope.launch { scrollToEnd() }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    AirWorkspaceSurface(
                        shape = CircleShape,
                        color = ext.raisedSurface,
                        border = BorderStroke(1.dp, ext.hairlineBorder),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                            AirIcon(Icons.Rounded.KeyboardArrowDown, null, Modifier.size(18.dp), ext.textPrimary)
                        }
                    }
                }
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = showCopiedToast,
                enter = if (reducedMotion) EnterTransition.None else fadeIn(tween(150)) + scaleIn(initialScale = 0.90f, animationSpec = spring(dampingRatio = 0.78f, stiffness = 580f)) + slideInVertically(tween(150)) { it / 3 },
                exit = if (reducedMotion) ExitTransition.None else fadeOut(tween(130)) + slideOutVertically(tween(130)) { it / 3 },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp)
            ) {
                AirWorkspaceSurface(
                    shape = CircleShape,
                    color = ext.raisedSurface,
                    border = BorderStroke(1.dp, ext.statusSuccess.copy(alpha = 0.30f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AirIcon(Icons.Outlined.Check, null, Modifier.size(15.dp), ext.statusSuccess)
                        AirText("Copied", style = AgentWorkspaceTypography.labelMedium, color = ext.textPrimary)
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

        val activeApproval = taskApproval?.takeIf { composerMode != ComposerMode.PLAN }
        var latestApproval by remember { mutableStateOf<AgentApprovalRequest?>(null) }
        if (activeApproval != null) latestApproval = activeApproval
        AnimatedVisibility(
            visible = activeApproval != null,
            enter = if (reducedMotion) EnterTransition.None else fadeIn(tween(180)) + expandVertically(tween(200)) + slideInVertically(tween(200)) { it / 4 },
            exit = if (reducedMotion) ExitTransition.None else fadeOut(tween(130)) + shrinkVertically(tween(160)),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 920.dp)
                .align(Alignment.CenterHorizontally)
        ) {
            latestApproval?.let { req ->
                AirWorkspaceSurface(
                    shape = RoundedCornerShape(20.dp),
                    color = ext.raisedSurface,
                    border = BorderStroke(1.dp, ext.hairlineBorder),
                    modifier = Modifier
                        .fillMaxWidth()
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
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AirButton(
                                label = "Deny",
                                onClick = { onApprove(req.id, false) },
                                style = AirButtonStyle.DANGER,
                                modifier = Modifier.testTag("approval_deny_button")
                            )
                            AirButton(
                                label = "Allow",
                                onClick = { onApprove(req.id, true) },
                                modifier = Modifier.testTag("approval_allow_button")
                            )
                        }
                    }
                }
            }
        }

        scopedExtensionPrompt?.let { extPrompt ->
            var inputText by remember(extPrompt.requestId) { mutableStateOf(extPrompt.prefill) }
            Dialog(onDismissRequest = { onRespondExtensionPrompt(extPrompt.requestId, null, true) }) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ext.raisedSurface, RoundedCornerShape(24.dp))
                        .border(1.dp, ext.hairlineBorder, RoundedCornerShape(24.dp))
                        .padding(20.dp)
                        .testTag("extension_ui_prompt_dialog"),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AirText("Extension prompt", style = AgentWorkspaceTypography.labelSmall, color = ext.accentBlue)
                    AirText(extPrompt.title, style = AgentWorkspaceTypography.titleMedium, color = ext.textPrimary)
                    when (extPrompt.method) {
                        "select" -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 320.dp)
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                extPrompt.options.forEach { option ->
                                    AirWorkspaceSurface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = ext.subtleSurface,
                                        border = BorderStroke(1.dp, ext.hairlineBorder),
                                        onClick = { onRespondExtensionPrompt(extPrompt.requestId, option, false) },
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                    ) {
                                        AirText(
                                            text = option,
                                            style = AgentWorkspaceTypography.bodyMedium,
                                            color = ext.textPrimary,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                                        )
                                    }
                                }
                            }
                            AirButton(
                                "Cancel",
                                onClick = { onRespondExtensionPrompt(extPrompt.requestId, null, true) },
                                style = AirButtonStyle.QUIET,
                                modifier = Modifier.align(Alignment.End).testTag("extension_ui_cancel_button")
                            )
                        }
                        "editor" -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 140.dp, max = 320.dp)
                                    .background(ext.insetSurface, RoundedCornerShape(12.dp))
                                    .border(1.dp, ext.hairlineBorder, RoundedCornerShape(12.dp))
                                    .padding(14.dp),
                                contentAlignment = Alignment.TopStart
                            ) {
                                if (inputText.isEmpty()) {
                                    AirText("Enter multiline text...", style = AgentWorkspaceTypography.bodyMedium, color = ext.textSecondary)
                                }
                                BasicTextField(
                                    value = inputText,
                                    onValueChange = { inputText = it },
                                    singleLine = false,
                                    minLines = 6,
                                    maxLines = 14,
                                    textStyle = TextStyle(color = ext.textPrimary, fontSize = 14.sp, lineHeight = 20.sp, fontFamily = CodeFontFamily),
                                    cursorBrush = SolidColor(ext.accentBlue),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .verticalScroll(rememberScrollState())
                                        .testTag("extension_ui_editor_input")
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.align(Alignment.End)) {
                                AirButton(
                                    "Cancel",
                                    onClick = { onRespondExtensionPrompt(extPrompt.requestId, null, true) },
                                    style = AirButtonStyle.QUIET,
                                    modifier = Modifier.testTag("extension_ui_cancel_button")
                                )
                                AirButton(
                                    "Apply",
                                    onClick = { onRespondExtensionPrompt(extPrompt.requestId, inputText, false) },
                                    modifier = Modifier.testTag("extension_ui_submit_button")
                                )
                            }
                        }
                        else -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .background(ext.insetSurface, RoundedCornerShape(12.dp))
                                    .border(1.dp, ext.hairlineBorder, RoundedCornerShape(12.dp))
                                    .padding(14.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                if (inputText.isEmpty() && extPrompt.placeholder.isNotBlank()) {
                                    AirText(extPrompt.placeholder, style = AgentWorkspaceTypography.bodyMedium, color = ext.textSecondary)
                                }
                                BasicTextField(
                                    value = inputText,
                                    onValueChange = { inputText = it },
                                    textStyle = TextStyle(color = ext.textPrimary, fontSize = 15.sp),
                                    cursorBrush = SolidColor(ext.accentBlue),
                                    modifier = Modifier.fillMaxWidth().testTag("extension_ui_text_input")
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.align(Alignment.End)) {
                                AirButton(
                                    "Cancel",
                                    onClick = { onRespondExtensionPrompt(extPrompt.requestId, null, true) },
                                    style = AirButtonStyle.QUIET,
                                    modifier = Modifier.testTag("extension_ui_cancel_button")
                                )
                                AirButton(
                                    "Submit",
                                    onClick = { onRespondExtensionPrompt(extPrompt.requestId, inputText, false) },
                                    modifier = Modifier.testTag("extension_ui_submit_button")
                                )
                            }
                        }
                    }
                }
            }
        }

        if (showTreeDialog) {
            Dialog(onDismissRequest = { showTreeDialog = false }) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ext.raisedSurface, RoundedCornerShape(24.dp))
                        .border(1.dp, ext.hairlineBorder, RoundedCornerShape(24.dp))
                        .padding(20.dp)
                        .testTag("session_tree_dialog"),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AirText("Session branches", style = AgentWorkspaceTypography.titleMedium, color = ext.textPrimary)
                    if (sessionTreeNodes.isEmpty()) {
                        AirText("No branches recorded in this session yet.", style = AgentWorkspaceTypography.bodyMedium, color = ext.textSecondary)
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 360.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            sessionTreeNodes.forEach { node ->
                                val indent = (node.depth.coerceAtMost(5) * 12).dp
                                AirWorkspaceSurface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (node.isLeaf) ext.accentBlueTint else ext.subtleSurface,
                                    border = BorderStroke(1.dp, if (node.isLeaf) ext.accentBlue.copy(alpha = 0.35f) else ext.hairlineBorder),
                                    modifier = Modifier.fillMaxWidth().padding(start = indent)
                                ) {
                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            AirText(
                                                text = buildString {
                                                    append(node.type)
                                                    if (!node.label.isNullOrBlank()) append(" · ${node.label}")
                                                    if (node.isLeaf) append(" (Current)")
                                                },
                                                style = AgentWorkspaceTypography.labelSmall,
                                                color = if (node.isLeaf) ext.accentBlue else ext.textSecondary
                                            )
                                        }
                                        AirText(
                                            text = node.preview,
                                            style = AgentWorkspaceTypography.bodySmall,
                                            color = ext.textPrimary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            AirButton(
                                                label = "Switch branch",
                                                onClick = { showTreeDialog = false; onNavigateSessionTree(node.id) },
                                                style = AirButtonStyle.QUIET
                                            )
                                            AirButton(
                                                label = "Fork here",
                                                onClick = { showTreeDialog = false; onForkSession(node.id) },
                                                style = AirButtonStyle.QUIET
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    AirButton("Close", onClick = { showTreeDialog = false }, style = AirButtonStyle.QUIET, modifier = Modifier.align(Alignment.End))
                }
            }
        }

        exportedJsonl?.let { jsonlText ->
            Dialog(onDismissRequest = { exportedJsonl = null }) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ext.raisedSurface, RoundedCornerShape(24.dp))
                        .border(1.dp, ext.hairlineBorder, RoundedCornerShape(24.dp))
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AirText("Exported Pi session (JSONL)", style = AgentWorkspaceTypography.titleMedium, color = ext.textPrimary)
                    AirWorkspaceSurface(
                        shape = RoundedCornerShape(12.dp),
                        color = ext.insetSurface,
                        border = BorderStroke(1.dp, ext.hairlineBorder),
                        modifier = Modifier.fillMaxWidth().heightIn(max = 240.dp)
                    ) {
                        AirText(
                            text = jsonlText.take(4000),
                            fontFamily = CodeFontFamily,
                            fontSize = 11.sp,
                            lineHeight = 16.sp,
                            color = ext.textPrimary,
                            modifier = Modifier.verticalScroll(rememberScrollState()).padding(12.dp)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.align(Alignment.End)) {
                        AirButton("Close", onClick = { exportedJsonl = null }, style = AirButtonStyle.QUIET)
                        AirButton("Copy JSONL", onClick = {
                            clipboard.setText(AnnotatedString(jsonlText))
                            copyToastCount++
                            exportedJsonl = null
                        })
                    }
                }
            }
        }

        if (showSessionInfoDialog) {
            Dialog(onDismissRequest = { showSessionInfoDialog = false }) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ext.raisedSurface, RoundedCornerShape(24.dp))
                        .border(1.dp, ext.hairlineBorder, RoundedCornerShape(24.dp))
                        .padding(20.dp)
                        .testTag("session_info_dialog"),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AirText("Session info", style = AgentWorkspaceTypography.titleMedium, color = ext.textPrimary)
                    AirText("Model: $selectedProviderId / $selectedModelId", style = AgentWorkspaceTypography.bodySmall, color = ext.textPrimary)
                    AirText("Thinking level: ${thinkingState.currentLevel}", style = AgentWorkspaceTypography.bodySmall, color = ext.textSecondary)
                    AirText("Messages in timeline: ${timeline.size}", style = AgentWorkspaceTypography.bodySmall, color = ext.textSecondary)
                    task?.agentSessionId?.takeIf { it.isNotBlank() }?.let { sid ->
                        AirText("Session ID: $sid", style = AgentWorkspaceTypography.labelSmall, color = ext.textSecondary)
                    }
                    AirText(
                        text = buildString {
                            append("Session usage: ")
                            if (taskUsage == null) {
                                append("Not reported by provider")
                            } else {
                                val parts = buildList {
                                    taskUsage.inputTokens?.let { add("in $it") }
                                    taskUsage.outputTokens?.let { add("out $it") }
                                    taskUsage.cacheReadTokens?.let { add("cache-read $it") }
                                    taskUsage.cacheWriteTokens?.let { add("cache-write $it") }
                                    taskUsage.totalTokens?.let { add("total $it") }
                                    taskUsage.totalCostUsd?.let { add(String.format(Locale.US, "$%.4f", it)) }
                                }
                                append(if (parts.isEmpty()) "Not reported by provider" else parts.joinToString(" · "))
                            }
                        },
                        style = AgentWorkspaceTypography.bodySmall,
                        color = ext.textPrimary
                    )
                    lastTurnUsage?.let { turn ->
                        formatUsageBadge(turn)?.let { turnText ->
                            AirText("Last turn: $turnText", style = AgentWorkspaceTypography.labelSmall, color = ext.textSecondary)
                        }
                    }
                    AirButton("Close", onClick = { showSessionInfoDialog = false }, style = AirButtonStyle.QUIET, modifier = Modifier.align(Alignment.End))
                }
            }
        }

        scopedExtUi.footerText?.takeIf { it.isNotBlank() }?.let { footer ->
            AirText(
                text = footer,
                style = AgentWorkspaceTypography.labelSmall,
                color = ext.textSecondary,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 920.dp)
                    .align(Alignment.CenterHorizontally)
                    .padding(horizontal = 20.dp, vertical = 2.dp)
            )
        }

        val builtinCommands = remember {
            listOf(
                AirComposerSuggestion("/model", "Choose the model for this chat"),
                AirComposerSuggestion("/cycle-model", "Switch to next configured model"),
                AirComposerSuggestion("/name", "Rename this session"),
                AirComposerSuggestion("/session", "Show session details and token usage"),
                AirComposerSuggestion("/copy", "Copy latest assistant response"),
                AirComposerSuggestion("/clear", "Start a new conversation"),
                AirComposerSuggestion("/new", "Start a new conversation"),
                AirComposerSuggestion("/compact", "Compact session context"),
                AirComposerSuggestion("/thinking", "Cycle thinking effort level"),
                AirComposerSuggestion("/tree", "Browse and switch session branches"),
                AirComposerSuggestion("/fork", "Fork session into a new chat"),
                AirComposerSuggestion("/export", "Export Pi session JSONL"),
                AirComposerSuggestion("/reload", "Reload Pi skills & extensions"),
                AirComposerSuggestion("/quit", "Return to conversations list")
            )
        }
        val dynamicCommands = remember(runtimeCommands, builtinCommands) {
            (builtinCommands + runtimeCommands.map { cmd ->
                val desc = if (cmd.support == "na-terminal") "${cmd.description} (terminal-only)" else cmd.description
                AirComposerSuggestion(cmd.name, desc)
            }).distinctBy { it.value }
        }
        val slashSuggestions = if (composerText.startsWith("/") && !composerText.contains(' ')) {
            dynamicCommands.filter { it.value.startsWith(composerText, ignoreCase = true) }
        } else emptyList()
        val composerSuggestions = if (slashSuggestions.isNotEmpty()) {
            slashSuggestions
        } else if (mentionIsActive && project != null) {
            fileSuggestions.map { AirComposerSuggestion(it, "Project file") }
        } else emptyList()
        val modelName = availableModels.firstOrNull { it.provider == selectedProviderId && it.id == selectedModelId }
            ?.name?.takeIf { it.isNotBlank() } ?: selectedModelId
        AirComposer(
            value = composerValue,
            onValueChange = { composerValue = it },
            modelLabel = modelName.substringAfterLast("/"),
            mode = composerMode,
            onModeChange = onUpdateComposerMode,
            onApprovePlan = onApprovePlan,
            onModelClick = onOpenModelSettings,
            onAction = { action ->
                when (action) {
                    AirComposerAction.ATTACH_FILE -> attachmentPicker.launch(arrayOf("text/*", "application/json", "application/xml", "application/javascript", "application/x-yaml"))
                    AirComposerAction.ATTACH_IMAGE -> imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    AirComposerAction.MENTION_FILE -> {
                        val updated = composerValue.text + "@"
                        composerValue = TextFieldValue(updated, TextRange(updated.length))
                    }
                    AirComposerAction.SLASH_COMMAND -> {
                        composerValue = TextFieldValue("/", TextRange(1))
                    }
                }
            },
            onSend = { submitComposer() },
            onStop = { onStopRun() },
            running = isRunning,
            statusText = scopedExtUi.workingMessage?.takeIf { it.isNotBlank() }
                ?: task?.currentActivitySummary?.takeIf { it.isNotBlank() }
                ?: "Working",
            attachmentLabels = listOfNotNull(attachedContextName) + attachedImages.map { "Image: ${it.first}" },
            onRemoveAttachment = { index ->
                if (attachedContextName != null && index == 0) {
                    attachedContext = null
                    attachedContextName = null
                } else {
                    val imageIdx = if (attachedContextName != null) index - 1 else index
                    if (imageIdx in attachedImages.indices) attachedImages.removeAt(imageIdx)
                }
            },
            suggestions = composerSuggestions,
            onSuggestionClick = { suggestion ->
                if (suggestion.value.startsWith("/")) {
                    composerValue = TextFieldValue("")
                    if (!executeSlashAction(suggestion.value)) {
                        val updated = "${suggestion.value} "
                        composerValue = TextFieldValue(updated, TextRange(updated.length))
                    }
                } else {
                    insertProjectFile(suggestion.value)
                }
            },
            projectLabel = project?.name ?: "No project",
            modelOptions = modelOptions,
            selectedProviderId = selectedProviderId,
            selectedModelId = selectedModelId,
            onSelectModel = onSelectModel,
            onOpenModelSettings = onOpenModelSettings,
            supportsThinking = thinkingState.supportsThinking,
            thinkingLevel = thinkingState.currentLevel,
            availableThinkingLevels = thinkingState.availableLevels,
            onSelectThinkingLevel = onSelectThinkingLevel,
            queueFollowUpMode = queueFollowUpMode,
            onToggleQueueFollowUpMode = { queueFollowUpMode = it },
            modifier = Modifier.fillMaxWidth().widthIn(max = 920.dp).align(Alignment.CenterHorizontally)
                .padding(horizontal = 16.dp, vertical = 8.dp).testTag("workspace_composer_input")
        )

    }
}

@Composable
private fun Modifier.verticalScrollable(): Modifier =
    this.then(Modifier.verticalScroll(rememberScrollState()))

@Composable
private fun ToolGroup(entries: List<ChatTimelineEntity>, defaultExpanded: Boolean = false) {
    val ext = LocalAirCodeColors.current
    val activeEntry = entries.lastOrNull { !it.isCompleted }
    val running = activeEntry != null
    val failed = entries.count { it.isError }
    // Follows the run (open while working, closed after) until the user taps.
    var choice by remember(entries.firstOrNull()?.id, defaultExpanded) { mutableStateOf<Boolean?>(null) }
    val expanded = choice ?: (running || defaultExpanded)
    val liveSummary = activeEntry?.let { toolActionSummary(it.toolName.orEmpty(), it.toolArgsJson) }

    Column(Modifier.fillMaxWidth()) {
        AirWorkspaceSurface(
            onClick = { choice = !expanded },
            shape = RoundedCornerShape(10.dp),
            color = Color.Transparent,
            modifier = Modifier.fillMaxWidth().semantics {
                stateDescription = if (expanded) "Expanded" else "Collapsed"
            }
        ) {
            Row(
                modifier = Modifier.heightIn(min = 48.dp).padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (running) AirSpinner(Modifier.size(14.dp), ext.accentBlue)
                else AirIcon(Icons.Outlined.Layers, null, Modifier.size(16.dp), if (failed > 0) ext.statusDanger else ext.textSecondary)
                Spacer(Modifier.width(8.dp))
                AirText(
                    text = when {
                        running -> liveSummary.orEmpty()
                        failed > 0 -> "${usedToolsLabel(entries.size)} · $failed failed"
                        else -> usedToolsLabel(entries.size)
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
            Column(Modifier.padding(start = 16.dp)) {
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
    val summary = entry.toolArgsJson.orEmpty().trim()
    // The file, command or pattern the call acted on, shown on the collapsed row.
    val target = remember(summary) {
        Regex(""""(?:path|file_path|filePath|command|pattern)"\s*:\s*"((?:\\.|[^"\\])*)"""")
            .find(summary)?.groupValues?.get(1)?.replace("\\\"", "\"")
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .semantics {
                    stateDescription = (if (!entry.isCompleted) "Running, " else if (entry.isError) "Failed, " else "Completed, ") +
                        if (expanded) "Expanded" else "Collapsed"
                }
                .clickable(role = Role.Button) { expanded = !expanded }
                .heightIn(min = 48.dp)
                .padding(horizontal = 8.dp)
                .testTag("tool_row_${entry.id}"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!entry.isCompleted) {
                AirSpinner(Modifier.size(8.dp), ext.accentBlue)
            } else {
                Box(
                    Modifier
                        .size(8.dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (entry.isError) ext.statusDanger else ext.statusSuccess)
                )
            }
            Spacer(Modifier.width(10.dp))
            AirText(
                text = if (target == null) toolLabel else "$toolLabel  $target",
                style = AgentWorkspaceTypography.bodySmall,
                fontFamily = CodeFontFamily,
                color = ext.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (entry.isError) {
                Spacer(Modifier.width(8.dp))
                AirText("Failed", style = AgentWorkspaceTypography.labelSmall, color = ext.statusDanger)
            }
            Spacer(Modifier.width(4.dp))
            AirIcon(
                imageVector = if (expanded) Icons.Rounded.KeyboardArrowDown else Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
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
                            var copiedOutput by remember(entry.id) { mutableStateOf(false) }
                            val copyReducedMotion = rememberReducedMotion()
                            LaunchedEffect(copiedOutput) {
                                if (copiedOutput) {
                                    delay(1500)
                                    copiedOutput = false
                                }
                            }
                            AirIconButton(
                                contentDescription = if (copiedOutput) "Copied tool output" else "Copy tool output",
                                onClick = {
                                    clipboard.setText(AnnotatedString(entry.toolOutput))
                                    copiedOutput = true
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                AnimatedContent(
                                    targetState = copiedOutput,
                                    transitionSpec = {
                                        if (copyReducedMotion) {
                                            fadeIn(snap()) togetherWith fadeOut(snap())
                                        } else {
                                            (fadeIn(tween(140)) + scaleIn(initialScale = 0.72f, animationSpec = spring(dampingRatio = 0.7f, stiffness = 750f))) togetherWith
                                                (fadeOut(tween(100)) + scaleOut(targetScale = 0.72f, animationSpec = tween(100)))
                                        }
                                    },
                                    label = "tool-copy-icon"
                                ) { copied ->
                                    AirIcon(
                                        imageVector = if (copied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = if (copied) ext.statusSuccess else ext.textSecondary
                                    )
                                }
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
private fun AssistantMessageBlock(
    entry: ChatTimelineEntity,
    canRetry: Boolean,
    onRetry: () -> Unit,
    onCopied: () -> Unit = {}
) {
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
            inlineCodeBackground = ext.accentBlueTint,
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
            codeBlock = {
                MarkdownHighlightedCodeBlock(
                    content = it.content,
                    node = it.node,
                    showHeader = true
                )
            },
            codeFence = {
                MarkdownHighlightedCodeFence(
                    content = it.content,
                    node = it.node,
                    showHeader = true
                )
            }
        )
    }
    var showThinking by remember { mutableStateOf(false) }
    var showMessageMenu by remember(entry.id) { mutableStateOf(false) }
    val streamingMarkdownState = rememberStreamingMarkdownState()
    var streamedContent by remember(entry.id) { mutableStateOf("") }
    var streamStateValid by remember(entry.id) { mutableStateOf(true) }
    val safeTarget = remember(entry.content) { safeStreamingMarkdownPrefix(entry.content) }
    val latestTarget by rememberUpdatedState(safeTarget)

    // Room batches deltas. Reveal that buffer on animation frames, accelerating
    // proportionally when it falls behind rather than flashing large text jumps.
    LaunchedEffect(entry.id, entry.isCompleted) {
        if (!entry.isCompleted) {
            while (true) {
                withFrameNanos { }
                val target = latestTarget
                if (!target.startsWith(streamedContent)) {
                    streamStateValid = false
                    streamedContent = target
                    break
                }
                val backlog = target.length - streamedContent.length
                if (backlog > 0) {
                    val nextLength = (streamedContent.length + streamingRevealStep(backlog)).coerceAtMost(target.length)
                    val next = target.substring(0, nextLength)
                    streamingMarkdownState.append(next.substring(streamedContent.length))
                    streamedContent = next
                }
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth().combinedClickable(
            onClick = {},
            onLongClick = { showMessageMenu = true }
        )
    ) {
        if (entry.thinking.isNotBlank()) {
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .semantics {
                        contentDescription = if (showThinking) "Hide thought process" else "Show thought process"
                        stateDescription = if (showThinking) "Expanded" else "Collapsed"
                    }
                    .clickable(role = Role.Button) { showThinking = !showThinking }
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                AirText(
                    text = if (showThinking) "Thought process  ˅" else "Thought process  ›",
                    style = AgentWorkspaceTypography.labelMedium,
                    color = ext.textSecondary
                )
            }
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

                }
            }
        AirAnchoredPopup(showMessageMenu, { showMessageMenu = false }, "Message actions", alignEnd = true) {
            AirPopupItem("Copy", icon = Icons.Outlined.ContentCopy) {
                clipboard.setText(AnnotatedString(entry.content))
                onCopied()
                showMessageMenu = false
            }
            if (canRetry) {
                AirPopupItem("Retry", icon = Icons.Outlined.ArrowForward) {
                    showMessageMenu = false
                    onRetry()
                }
            }
        }
    }
}
