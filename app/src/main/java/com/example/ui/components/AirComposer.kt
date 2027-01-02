package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AlternateEmail
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.FrontHand
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.security.ComposerMode
import com.example.ui.theme.AirCodeType
import com.example.ui.theme.LocalAirCodeColors

enum class AirComposerAction(val label: String) {
    ATTACH_FILE("Attach file"),
    ATTACH_IMAGE("Attach image"),
    MENTION_FILE("Mention file"),
    SLASH_COMMAND("Commands")
}

data class AirComposerSuggestion(val value: String, val description: String)
data class AirComposerQueueItem(val id: String, val text: String)
data class AirComposerModelOption(
    val providerId: String,
    val providerName: String,
    val modelId: String,
    val fullName: String
)
data class AirComposerProjectOption(val id: String?, val name: String)

@Composable
fun AirComposer(
    value: String,
    onValueChange: (String) -> Unit,
    modelLabel: String,
    mode: ComposerMode,
    onModeChange: (ComposerMode) -> Unit,
    onApprovePlan: () -> Unit = {},
    onModelClick: () -> Unit,
    onAction: (AirComposerAction) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "Ask anything…",
    running: Boolean = false,
    statusText: String = "Working",
    attachmentLabels: List<String> = emptyList(),
    onRemoveAttachment: (Int) -> Unit = {},
    suggestions: List<AirComposerSuggestion> = emptyList(),
    onSuggestionClick: (AirComposerSuggestion) -> Unit = {},
    queuedMessages: List<AirComposerQueueItem> = emptyList(),
    onEditQueued: (AirComposerQueueItem) -> Unit = {},
    onDeleteQueued: (AirComposerQueueItem) -> Unit = {},
    projectLabel: String = "No project",
    onProjectClick: (() -> Unit)? = null,
    projectOptions: List<AirComposerProjectOption> = emptyList(),
    projectNoneLabel: String = "No project",
    selectedProjectId: String? = null,
    onSelectProject: (String?) -> Unit = {},
    onCreateProject: () -> Unit = {},
    onCloneProject: () -> Unit = {},
    modelOptions: List<AirComposerModelOption> = emptyList(),
    selectedProviderId: String = "",
    selectedModelId: String = "",
    onSelectModel: (String, String) -> Unit = { _, _ -> },
    onOpenModelSettings: () -> Unit = onModelClick,
    autoFocus: Boolean = false,
    modelNeedsSetup: Boolean = false,
    supportsThinking: Boolean = false,
    thinkingLevel: String = "off",
    availableThinkingLevels: List<String> = emptyList(),
    onSelectThinkingLevel: (String) -> Unit = {},
    queueFollowUpMode: Boolean = false,
    onToggleQueueFollowUpMode: (Boolean) -> Unit = {}
) {
    var internalValue by remember { mutableStateOf(TextFieldValue(value)) }
    val syncedValue = if (internalValue.text == value) {
        internalValue
    } else {
        TextFieldValue(text = value, selection = TextRange(value.length))
    }
    AirComposer(
        value = syncedValue,
        onValueChange = { updated ->
            internalValue = updated
            if (updated.text != value) {
                onValueChange(updated.text)
            }
        },
        modelLabel = modelLabel,
        mode = mode,
        onModeChange = onModeChange,
        onApprovePlan = onApprovePlan,
        onModelClick = onModelClick,
        onAction = onAction,
        onSend = onSend,
        onStop = onStop,
        modifier = modifier,
        placeholder = placeholder,
        running = running,
        statusText = statusText,
        attachmentLabels = attachmentLabels,
        onRemoveAttachment = onRemoveAttachment,
        suggestions = suggestions,
        onSuggestionClick = onSuggestionClick,
        queuedMessages = queuedMessages,
        onEditQueued = onEditQueued,
        onDeleteQueued = onDeleteQueued,
        projectLabel = projectLabel,
        onProjectClick = onProjectClick,
        projectOptions = projectOptions,
        projectNoneLabel = projectNoneLabel,
        selectedProjectId = selectedProjectId,
        onSelectProject = onSelectProject,
        onCreateProject = onCreateProject,
        onCloneProject = onCloneProject,
        modelOptions = modelOptions,
        selectedProviderId = selectedProviderId,
        selectedModelId = selectedModelId,
        onSelectModel = onSelectModel,
        onOpenModelSettings = onOpenModelSettings,
        autoFocus = autoFocus,
        modelNeedsSetup = modelNeedsSetup,
        supportsThinking = supportsThinking,
        thinkingLevel = thinkingLevel,
        availableThinkingLevels = availableThinkingLevels,
        onSelectThinkingLevel = onSelectThinkingLevel,
        queueFollowUpMode = queueFollowUpMode,
        onToggleQueueFollowUpMode = onToggleQueueFollowUpMode
    )
}

@Composable
fun AirComposer(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    modelLabel: String,
    mode: ComposerMode,
    onModeChange: (ComposerMode) -> Unit,
    onApprovePlan: () -> Unit = {},
    onModelClick: () -> Unit,
    onAction: (AirComposerAction) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "Ask anything…",
    running: Boolean = false,
    statusText: String = "Working",
    attachmentLabels: List<String> = emptyList(),
    onRemoveAttachment: (Int) -> Unit = {},
    suggestions: List<AirComposerSuggestion> = emptyList(),
    onSuggestionClick: (AirComposerSuggestion) -> Unit = {},
    queuedMessages: List<AirComposerQueueItem> = emptyList(),
    onEditQueued: (AirComposerQueueItem) -> Unit = {},
    onDeleteQueued: (AirComposerQueueItem) -> Unit = {},
    projectLabel: String = "No project",
    onProjectClick: (() -> Unit)? = null,
    projectOptions: List<AirComposerProjectOption> = emptyList(),
    projectNoneLabel: String = "No project",
    selectedProjectId: String? = null,
    onSelectProject: (String?) -> Unit = {},
    onCreateProject: () -> Unit = {},
    onCloneProject: () -> Unit = {},
    modelOptions: List<AirComposerModelOption> = emptyList(),
    selectedProviderId: String = "",
    selectedModelId: String = "",
    onSelectModel: (String, String) -> Unit = { _, _ -> },
    onOpenModelSettings: () -> Unit = onModelClick,
    autoFocus: Boolean = false,
    modelNeedsSetup: Boolean = false,
    supportsThinking: Boolean = false,
    thinkingLevel: String = "off",
    availableThinkingLevels: List<String> = emptyList(),
    onSelectThinkingLevel: (String) -> Unit = {},
    queueFollowUpMode: Boolean = false,
    onToggleQueueFollowUpMode: (Boolean) -> Unit = {}
) {
    val colors = LocalAirCodeColors.current
    val haptic = LocalHapticFeedback.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val reducedMotion = rememberReducedMotion()
    var showActions by remember { mutableStateOf(false) }
    var showModes by remember { mutableStateOf(false) }
    var showProjects by remember { mutableStateOf(false) }
    var showModels by remember { mutableStateOf(false) }
    var showThinkingMenu by remember { mutableStateOf(false) }
    var confirmAuto by remember { mutableStateOf(false) }
    var isFocused by remember { mutableStateOf(false) }
    var modelQuery by rememberSaveable { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val canSend = value.text.isNotBlank() || attachmentLabels.isNotEmpty()
    val sizeSpec = if (reducedMotion) {
        snap<IntSize>()
    } else {
        tween<IntSize>(durationMillis = 190, easing = CubicBezierEasing(0.2f, 0.9f, 0.3f, 1f))
    }
    val borderSpec = if (reducedMotion) snap<Color>() else tween<Color>(180)
    val cardBorderColor by animateColorAsState(
        targetValue = when {
            isFocused && canSend -> colors.accentBlue.copy(alpha = 0.34f)
            isFocused -> colors.border
            else -> colors.hairlineBorder
        },
        animationSpec = borderSpec,
        label = "composer-card-border"
    )

    LaunchedEffect(autoFocus) {
        if (autoFocus) {
            androidx.compose.runtime.withFrameNanos { }
            focusRequester.requestFocus()
            keyboardController?.show()
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = sizeSpec),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        queuedMessages.forEach { item ->
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .background(colors.subtleSurface).border(1.dp, colors.hairlineBorder, RoundedCornerShape(12.dp))
                    .padding(start = 12.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f).padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    BasicText("Queued", style = AirCodeType.secondary.copy(color = colors.accentBlue, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold))
                    BasicText(item.text, style = AirCodeType.secondary.copy(color = colors.textPrimary), maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Box(
                    modifier = Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp))
                        .clickable(role = Role.Button) { onEditQueued(item) }
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    BasicText("Edit", style = AirCodeType.secondary.copy(color = colors.textPrimary, fontWeight = FontWeight.Medium))
                }
                Box(
                    modifier = Modifier.size(48.dp).clip(CircleShape)
                        .semantics { contentDescription = "Remove queued message" }
                        .clickable(role = Role.Button) { onDeleteQueued(item) },
                    contentAlignment = Alignment.Center
                ) {
                    Image(painter = rememberVectorPainter(Icons.Outlined.Close), contentDescription = null, modifier = Modifier.size(18.dp), colorFilter = ColorFilter.tint(colors.textSecondary))
                }
            }
        }

        AnimatedVisibility(
            visible = running,
            enter = if (reducedMotion) fadeIn(snap()) else fadeIn(tween(150)) + expandVertically(sizeSpec),
            exit = if (reducedMotion) fadeOut(snap()) else fadeOut(tween(120)) + shrinkVertically(sizeSpec)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                    .background(colors.subtleSurface).padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(colors.accentBlue))
                Spacer(Modifier.width(8.dp))
                BasicText(
                    statusText,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(color = colors.textSecondary, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium)
                )
                Spacer(Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button) { onToggleQueueFollowUpMode(!queueFollowUpMode) }
                        .padding(horizontal = 8.dp)
                        .testTag("air_composer_queue_mode_toggle"),
                    contentAlignment = Alignment.Center
                ) {
                    BasicText(
                        text = if (queueFollowUpMode) "Next: Queue" else "Next: Steer",
                        style = TextStyle(
                            color = colors.accentBlue,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = suggestions.isNotEmpty(),
            enter = if (reducedMotion) fadeIn(snap()) else fadeIn(tween(150)) + expandVertically(sizeSpec),
            exit = if (reducedMotion) fadeOut(snap()) else fadeOut(tween(120)) + shrinkVertically(sizeSpec)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                    .background(colors.insetSurface).border(1.dp, colors.hairlineBorder, RoundedCornerShape(14.dp))
                    .padding(vertical = 4.dp)
                    .animateContentSize(animationSpec = sizeSpec)
            ) {
                suggestions.take(8).forEach { suggestion ->
                    Column(
                        modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { onSuggestionClick(suggestion) }
                            .heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        BasicText(suggestion.value, style = AirCodeType.secondary.copy(color = colors.textPrimary, fontWeight = FontWeight.Medium))
                        BasicText(suggestion.description, style = TextStyle(color = colors.textSecondary, fontSize = 12.sp, lineHeight = 16.sp))
                    }
                }
            }
        }

        Layout(
            modifier = Modifier.fillMaxWidth(),
            content = {
                Box {
                    SelectorChip(
                        icon = Icons.Outlined.Folder,
                        label = projectLabel,
                        expanded = showProjects,
                        onClick = if (onProjectClick != null) ({ showProjects = true }) else null,
                        readOnly = onProjectClick == null
                    )
                    AirAnchoredPopup(
                        expanded = showProjects,
                        onDismiss = { showProjects = false },
                        title = "Workspace",
                        maxHeight = 380.dp,
                        width = 256.dp,
                        preferAbove = true,
                        showHeader = true
                    ) {
                        AirPopupItem(projectNoneLabel, selected = selectedProjectId == null, icon = Icons.Outlined.Folder) {
                            onSelectProject(null); showProjects = false
                        }
                        projectOptions.filter { it.id != null }.forEach { option ->
                            AirPopupItem(option.name, selected = option.id == selectedProjectId, icon = Icons.Outlined.Folder) {
                                onSelectProject(option.id); showProjects = false
                            }
                        }
                        AirDivider(Modifier.padding(vertical = 4.dp))
                        AirPopupItem("Create project", icon = Icons.Outlined.CreateNewFolder, iconTint = colors.accentBlue) {
                            showProjects = false; onCreateProject()
                        }
                        AirPopupItem("Clone from GitHub", icon = Icons.Outlined.CloudDownload, iconTint = colors.accentBlue) {
                            showProjects = false; onCloneProject()
                        }
                    }
                }
                Box {
                    SelectorChip(
                        icon = if (modelNeedsSetup) Icons.Outlined.Memory else null,
                        label = modelLabel.ifBlank { "No model" },
                        highlighted = modelNeedsSetup,
                        expanded = showModels,
                        onClick = {
                            if (modelOptions.isNotEmpty()) {
                                modelQuery = ""
                                showModels = true
                            } else onModelClick()
                        },
                        readOnly = false,
                        modifier = Modifier.testTag("air_composer_model_chip")
                    )
                    AirAnchoredPopup(
                        expanded = showModels,
                        onDismiss = { showModels = false },
                        title = "Select model",
                        alignEnd = false,
                        maxHeight = 480.dp,
                        width = 308.dp,
                        preferAbove = true,
                        showHeader = true
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.subtleSurface)
                                .border(1.dp, colors.hairlineBorder, RoundedCornerShape(12.dp))
                                .padding(start = 12.dp, end = if (modelQuery.isNotEmpty()) 0.dp else 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Image(
                                painter = rememberVectorPainter(Icons.Outlined.Search),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                colorFilter = ColorFilter.tint(colors.textSecondary)
                            )
                            Spacer(Modifier.width(8.dp))
                            BasicTextField(
                                value = modelQuery,
                                onValueChange = { modelQuery = it },
                                singleLine = true,
                                textStyle = AirCodeType.secondary.copy(color = colors.textPrimary),
                                cursorBrush = SolidColor(colors.accentBlue),
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(vertical = 12.dp),
                                decorationBox = { inner ->
                                    Box {
                                        if (modelQuery.isBlank()) {
                                            BasicText("Search providers or models", style = AirCodeType.secondary.copy(color = colors.textSecondary))
                                        }
                                        inner()
                                    }
                                }
                            )
                            if (modelQuery.isNotEmpty()) {
                                AirIconButton(contentDescription = "Clear model search", onClick = { modelQuery = "" }) {
                                    Image(
                                        painter = rememberVectorPainter(Icons.Outlined.Close),
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        colorFilter = ColorFilter.tint(colors.textSecondary)
                                    )
                                }
                            }
                        }
                        val filtered = modelOptions.filter {
                            modelQuery.isBlank() || it.providerName.contains(modelQuery, true) ||
                                it.modelId.contains(modelQuery, true) || it.fullName.contains(modelQuery, true)
                        }.groupBy { it.providerId }
                        filtered.forEach { (_, options) ->
                            BasicText(
                                options.first().providerName,
                                modifier = Modifier.padding(start = 10.dp, top = 12.dp, bottom = 4.dp),
                                style = TextStyle(color = colors.textSecondary, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold)
                            )
                            options.forEach { option ->
                                AirPopupItem(option.fullName, selected = option.providerId == selectedProviderId && option.modelId == selectedModelId) {
                                    onSelectModel(option.providerId, option.modelId)
                                    showModels = false
                                }
                            }
                        }
                        if (filtered.isEmpty()) {
                            BasicText(
                                "No matching providers or models.",
                                modifier = Modifier.padding(12.dp),
                                style = TextStyle(color = colors.textSecondary, fontSize = 12.sp, lineHeight = 16.sp)
                            )
                        }
                        AirDivider(Modifier.padding(vertical = 4.dp))
                        AirPopupItem("Configure providers and models", icon = Icons.Outlined.Tune, iconTint = colors.accentBlue) {
                            showModels = false; onOpenModelSettings()
                        }
                    }
                }
            }
        ) { measurables, constraints ->
            val gapPx = 8.dp.roundToPx()
            val chipHeightPx = 48.dp.roundToPx()
            val avail = (constraints.maxWidth - gapPx).coerceAtLeast(0)
            val nat0 = measurables[0].maxIntrinsicWidth(chipHeightPx)
            val nat1 = measurables[1].maxIntrinsicWidth(chipHeightPx)
            val (maxW0, maxW1) = if (nat0 + nat1 <= avail) {
                avail to avail
            } else {
                val half = avail / 2
                when {
                    nat0 <= half -> nat0 to (avail - nat0).coerceAtLeast(0)
                    nat1 <= half -> (avail - nat1).coerceAtLeast(0) to nat1
                    else -> half to (avail - half).coerceAtLeast(0)
                }
            }
            val p0 = measurables[0].measure(Constraints(minWidth = 0, maxWidth = maxW0, minHeight = chipHeightPx, maxHeight = chipHeightPx))
            val p1 = measurables[1].measure(Constraints(minWidth = 0, maxWidth = maxW1, minHeight = chipHeightPx, maxHeight = chipHeightPx))
            layout(constraints.maxWidth, chipHeightPx) {
                p0.placeRelative(0, 0)
                p1.placeRelative(p0.width + gapPx, 0)
            }
        }

        if (supportsThinking && availableThinkingLevels.isNotEmpty()) {
            Box {
                SelectorChip(
                    icon = Icons.Outlined.Psychology,
                    label = "Think: $thinkingLevel",
                    expanded = showThinkingMenu,
                    onClick = { showThinkingMenu = true },
                    readOnly = false,
                    modifier = Modifier.testTag("air_composer_thinking_chip")
                )
                AirAnchoredPopup(
                    expanded = showThinkingMenu,
                    onDismiss = { showThinkingMenu = false },
                    title = "Thinking effort",
                    maxHeight = 320.dp,
                    width = 220.dp,
                    preferAbove = true,
                    showHeader = true
                ) {
                    availableThinkingLevels.forEach { level ->
                        AirPopupItem(
                            label = level.replaceFirstChar { it.uppercase() },
                            selected = level == thinkingLevel
                        ) {
                            showThinkingMenu = false
                            onSelectThinkingLevel(level)
                        }
                    }
                }
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
                .background(colors.raisedSurface).border(1.dp, cardBorderColor, RoundedCornerShape(22.dp))
                .animateContentSize(animationSpec = sizeSpec)
                .padding(horizontal = 2.dp, vertical = 0.dp)
                .testTag("air_composer_container"),
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            AnimatedVisibility(
                visible = attachmentLabels.isNotEmpty(),
                enter = if (reducedMotion) fadeIn(snap()) else fadeIn(tween(150)) + expandVertically(sizeSpec),
                exit = if (reducedMotion) fadeOut(snap()) else fadeOut(tween(120)) + shrinkVertically(sizeSpec)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    attachmentLabels.forEachIndexed { index, label ->
                        Row(
                            modifier = Modifier.heightIn(min = 48.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(colors.accentBlueTint)
                                    .padding(start = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                BasicText(label, modifier = Modifier.widthIn(max = 150.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = TextStyle(color = colors.textPrimary, fontSize = 12.sp, lineHeight = 16.sp))
                                Box(
                                    modifier = Modifier.size(48.dp).clip(CircleShape)
                                        .semantics { contentDescription = "Remove attachment $label" }
                                        .clickable(role = Role.Button) { onRemoveAttachment(index) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Image(painter = rememberVectorPainter(Icons.Outlined.Close), contentDescription = null, modifier = Modifier.size(16.dp), colorFilter = ColorFilter.tint(colors.textSecondary))
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp)
                    .heightIn(min = 48.dp, max = 118.dp)
                    .animateContentSize(animationSpec = sizeSpec)
                    .testTag("air_composer_message_row"),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Box {
                    val addRotation by animateFloatAsState(
                        targetValue = if (showActions) 45f else 0f,
                        animationSpec = if (reducedMotion) snap() else tween(180),
                        label = "composer-add-rotation"
                    )
                    val addBg by animateColorAsState(
                        targetValue = if (showActions) colors.accentBlueTint else colors.fill,
                        animationSpec = if (reducedMotion) snap() else tween(180),
                        label = "composer-add-bg"
                    )
                    val addTint by animateColorAsState(
                        targetValue = if (showActions) colors.accentBlue else colors.text,
                        animationSpec = if (reducedMotion) snap() else tween(180),
                        label = "composer-add-tint"
                    )
                    ComposerIconButton("Add", onClick = { showActions = true }, modifier = Modifier.testTag("air_composer_add")) {
                        Box(Modifier.size(36.dp).clip(CircleShape).background(addBg), contentAlignment = Alignment.Center) {
                            Image(
                                painter = rememberVectorPainter(Icons.Rounded.Add),
                                contentDescription = null,
                                modifier = Modifier.size(20.dp).graphicsLayer { rotationZ = addRotation },
                                colorFilter = ColorFilter.tint(addTint)
                            )
                        }
                    }
                    AirAnchoredPopup(
                        expanded = showActions,
                        onDismiss = { showActions = false },
                        title = "Add to message",
                        maxHeight = 320.dp,
                        width = 256.dp,
                        preferAbove = true,
                        showHeader = true
                    ) {
                        AirComposerAction.entries.forEach { action ->
                            val (actionIcon, actionHint) = when (action) {
                                AirComposerAction.ATTACH_FILE -> Icons.Outlined.AttachFile to "Attach a text/code file"
                                AirComposerAction.ATTACH_IMAGE -> Icons.Outlined.Image to "Attach an image for vision models"
                                AirComposerAction.MENTION_FILE -> Icons.Outlined.AlternateEmail to "Reference a project file with @"
                                AirComposerAction.SLASH_COMMAND -> Icons.Outlined.Terminal to "Run /command or /skill"
                            }
                            AirPopupItem(
                                label = action.label,
                                description = actionHint,
                                icon = actionIcon
                            ) {
                                showActions = false
                                onAction(action)
                            }
                        }
                    }
                }

                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    textStyle = AirCodeType.body.copy(color = colors.textPrimary),
                    cursorBrush = SolidColor(colors.accentBlue),
                    keyboardOptions = KeyboardOptions.Default,
                    singleLine = false,
                    maxLines = 5,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp, max = 114.dp)
                        .onFocusChanged { isFocused = it.isFocused }
                        .focusRequester(focusRequester).testTag("air_composer_field")
                        .verticalScroll(rememberScrollState()),
                    decorationBox = { inner ->
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (value.text.isEmpty()) {
                                BasicText(
                                    placeholder,
                                    style = AirCodeType.body.copy(color = colors.textSecondary),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            inner()
                        }
                    }
                )

                Box {
                    val modeIcon = when (mode) {
                        ComposerMode.ASK -> Icons.Outlined.FrontHand
                        ComposerMode.AUTO_EDIT -> Icons.Outlined.Edit
                        ComposerMode.PLAN -> Icons.Outlined.Checklist
                        ComposerMode.AUTO -> Icons.Outlined.Bolt
                    }
                    val modeBg by animateColorAsState(
                        targetValue = when {
                            showModes -> colors.accentBlueTint
                            mode == ComposerMode.AUTO -> colors.statusWarning.copy(alpha = 0.14f)
                            else -> colors.fill
                        },
                        animationSpec = if (reducedMotion) snap() else tween(180),
                        label = "composer-mode-bg"
                    )
                    val modeTint by animateColorAsState(
                        targetValue = when {
                            showModes -> colors.accentBlue
                            mode == ComposerMode.AUTO -> colors.statusWarning
                            else -> colors.textSecondary
                        },
                        animationSpec = if (reducedMotion) snap() else tween(180),
                        label = "composer-mode-tint"
                    )
                    val modeInteraction = remember { MutableInteractionSource() }
                    Box(
                        Modifier
                            .airPressScale(modeInteraction, pressedScale = 0.92f)
                            .size(48.dp)
                            .clip(CircleShape)
                            .semantics { contentDescription = mode.label }
                            .clickable(
                                interactionSource = modeInteraction,
                                indication = LocalIndication.current,
                                role = Role.Button
                            ) {
                                confirmAuto = false
                                showModes = true
                            }.testTag("air_composer_mode"),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(Modifier.size(36.dp).clip(CircleShape).background(modeBg), contentAlignment = Alignment.Center) {
                            Image(painter = rememberVectorPainter(modeIcon), contentDescription = null, modifier = Modifier.size(22.dp), colorFilter = ColorFilter.tint(modeTint))
                        }
                    }
                    AirAnchoredPopup(
                        expanded = showModes,
                        onDismiss = { showModes = false; confirmAuto = false },
                        title = if (confirmAuto) "Confirm Auto mode" else "Agent mode",
                        alignEnd = true,
                        maxHeight = 400.dp,
                        width = 280.dp,
                        preferAbove = true,
                        showHeader = true
                    ) {
                        if (confirmAuto) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(colors.statusWarning.copy(alpha = 0.10f))
                                    .border(1.dp, colors.statusWarning.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Image(
                                    painter = rememberVectorPainter(Icons.Outlined.Bolt),
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                    colorFilter = ColorFilter.tint(colors.statusWarning)
                                )
                                BasicText(
                                    "Auto mode runs tools and shell commands without asking for approval.",
                                    style = AirCodeType.secondary.copy(color = colors.textPrimary)
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AirButton(
                                    label = "Cancel",
                                    onClick = { confirmAuto = false },
                                    style = AirButtonStyle.QUIET,
                                    modifier = Modifier.weight(1f)
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(colors.statusWarning)
                                        .clickable(role = Role.Button) {
                                            confirmAuto = false
                                            showModes = false
                                            onModeChange(ComposerMode.AUTO)
                                        }
                                        .padding(horizontal = 12.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    BasicText(
                                        "Enable Auto",
                                        style = TextStyle(
                                            color = colors.onAccent,
                                            fontSize = AirCodeType.body.fontSize,
                                            lineHeight = AirCodeType.body.lineHeight,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    )
                                }
                            }
                        } else {
                            AirPopupItem("Ask", selected = mode == ComposerMode.ASK, description = "Review each action before it runs.", icon = Icons.Outlined.FrontHand) { showModes = false; onModeChange(ComposerMode.ASK) }
                            AirPopupItem("Auto-edit", selected = mode == ComposerMode.AUTO_EDIT, description = "Apply file edits; ask before commands.", icon = Icons.Outlined.Edit) { showModes = false; onModeChange(ComposerMode.AUTO_EDIT) }
                            AirPopupItem("Plan", selected = mode == ComposerMode.PLAN, description = "Inspect and prepare a plan without changes.", icon = Icons.Outlined.Checklist) { showModes = false; onModeChange(ComposerMode.PLAN) }
                            AirPopupItem("Auto", selected = mode == ComposerMode.AUTO, description = "Run tools without asking for approval.", icon = Icons.Outlined.Bolt, iconTint = colors.statusWarning) { confirmAuto = true }
                            if (mode == ComposerMode.PLAN && !running) {
                                AirDivider(Modifier.padding(vertical = 4.dp))
                                AirPopupItem("Approve plan and restore previous mode", icon = Icons.Outlined.Check, iconTint = colors.accentBlue) { showModes = false; onApprovePlan() }
                            }
                        }
                    }
                }

                val isStopMode = running && !canSend
                val sendBg by animateColorAsState(
                    targetValue = when {
                        isStopMode -> colors.statusDanger
                        canSend -> colors.accentBlue
                        else -> colors.fill
                    },
                    animationSpec = if (reducedMotion) snap() else tween(180),
                    label = "composer-send-bg"
                )
                val sendFg by animateColorAsState(
                    targetValue = when {
                        isStopMode -> if (colors.isDark) colors.onAccent else Color.White
                        canSend -> colors.onAccent
                        else -> colors.textSecondary
                    },
                    animationSpec = if (reducedMotion) snap() else tween(180),
                    label = "composer-send-fg"
                )
                val sendScale by animateFloatAsState(
                    targetValue = if (canSend || isStopMode) 1f else 0.90f,
                    animationSpec = if (reducedMotion) snap() else spring(dampingRatio = 0.62f, stiffness = 560f),
                    label = "composer-send-scale"
                )
                ComposerIconButton(
                    if (isStopMode) "Stop" else "Send",
                    onClick = {
                        if (isStopMode) onStop()
                        else if (canSend) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSend()
                        }
                    },
                    modifier = Modifier.testTag("air_composer_send")
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .graphicsLayer {
                                scaleX = sendScale
                                scaleY = sendScale
                            }
                            .clip(CircleShape)
                            .background(sendBg),
                        contentAlignment = Alignment.Center
                    ) {
                        AnimatedContent(
                            targetState = isStopMode,
                            transitionSpec = {
                                if (reducedMotion) {
                                    fadeIn(snap()) togetherWith fadeOut(snap())
                                } else {
                                    (fadeIn(tween(140)) + scaleIn(initialScale = 0.72f, animationSpec = tween(160))) togetherWith
                                        (fadeOut(tween(100)) + scaleOut(targetScale = 0.72f, animationSpec = tween(120)))
                                }
                            },
                            label = "composer-send-icon"
                        ) { stop ->
                            Image(
                                painter = rememberVectorPainter(if (stop) Icons.Rounded.Stop else Icons.Rounded.ArrowUpward),
                                contentDescription = null,
                                modifier = Modifier.size(19.dp),
                                colorFilter = ColorFilter.tint(sendFg)
                            )
                        }
                    }
                }
            }
        }
    }

}

@Composable
private fun SelectorChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector?,
    label: String,
    onClick: (() -> Unit)?,
    readOnly: Boolean,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    expanded: Boolean = false
) {
    val colors = LocalAirCodeColors.current
    val reducedMotion = rememberReducedMotion()
    val colorSpec = if (reducedMotion) snap<Color>() else tween<Color>(200)
    val floatSpec = if (reducedMotion) snap<Float>() else tween<Float>(180)
    val bgColor by animateColorAsState(
        targetValue = if (highlighted) colors.accentBlueTint else colors.fill,
        animationSpec = colorSpec,
        label = "selector-bg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (highlighted) colors.accentBlue.copy(alpha = 0.35f) else Color.Transparent,
        animationSpec = colorSpec,
        label = "selector-border"
    )
    val textColor by animateColorAsState(
        targetValue = if (highlighted) colors.accentBlue else colors.text,
        animationSpec = colorSpec,
        label = "selector-text"
    )
    val iconTint by animateColorAsState(
        targetValue = if (highlighted) colors.accentBlue else colors.textSecondary,
        animationSpec = colorSpec,
        label = "selector-icon"
    )
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = floatSpec,
        label = "selector-chevron"
    )
    val modeInteraction = remember { MutableInteractionSource() }
    Box(
        modifier
            .then(if (onClick != null) Modifier.airPressScale(modeInteraction, pressedScale = 0.96f) else Modifier)
            .height(48.dp)
            .clip(CircleShape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = modeInteraction,
                        indication = LocalIndication.current,
                        role = Role.Button,
                        onClick = onClick
                    )
                } else {
                    Modifier
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .height(34.dp)
                .clip(CircleShape)
                .background(bgColor)
                .border(1.dp, borderColor, CircleShape)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (icon != null) {
                Image(painter = rememberVectorPainter(icon), contentDescription = null, modifier = Modifier.size(16.dp), colorFilter = ColorFilter.tint(iconTint))
            }
            BasicText(
                label,
                modifier = Modifier.weight(1f, fill = false),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = AirCodeType.secondary.copy(
                    color = textColor,
                    fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Medium
                )
            )
            if (!readOnly) {
                Image(
                    painter = rememberVectorPainter(Icons.Outlined.KeyboardArrowDown),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp).graphicsLayer { rotationZ = chevronRotation },
                    colorFilter = ColorFilter.tint(iconTint)
                )
            }
        }
    }
}

@Composable
private fun ComposerIconButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .airPressScale(interactionSource, pressedScale = 0.92f)
            .size(48.dp)
            .clip(CircleShape)
            .semantics { contentDescription = label }
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) { content() }
}


