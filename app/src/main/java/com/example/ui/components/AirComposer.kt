package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.security.ComposerMode
import com.example.ui.theme.LocalAirCodeColors

enum class AirComposerAction(val label: String) {
    ATTACH_FILE("Attach file"),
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
    placeholder: String = "Ask anything or describe a task...",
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
    entryOnly: Boolean = false,
    onEntryClick: () -> Unit = {},
    autoFocus: Boolean = false
) {
    val colors = LocalAirCodeColors.current
    val haptic = LocalHapticFeedback.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var showActions by remember { mutableStateOf(false) }
    var showModes by remember { mutableStateOf(false) }
    var showProjects by remember { mutableStateOf(false) }
    var showModels by remember { mutableStateOf(false) }
    var confirmAuto by remember { mutableStateOf(false) }
    var modelQuery by rememberSaveable { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val modelSearchFocusRequester = remember { FocusRequester() }
    val canSend = value.isNotBlank() || attachmentLabels.isNotEmpty()
    var composerFocused by remember { mutableStateOf(false) }
    var composerExpanded by rememberSaveable { mutableStateOf(false) }
    val isCompactComposer = !entryOnly && !composerExpanded && !composerFocused && value.isBlank() &&
        attachmentLabels.isEmpty() && queuedMessages.isEmpty() && !running

    LaunchedEffect(autoFocus, entryOnly) {
        if (autoFocus && !entryOnly) {
            androidx.compose.runtime.withFrameNanos { }
            focusRequester.requestFocus()
        }
    }
    LaunchedEffect(composerExpanded) {
        if (composerExpanded) {
            androidx.compose.runtime.withFrameNanos { }
            focusRequester.requestFocus()
            keyboardController?.show()
        }
    }
    LaunchedEffect(showModels) {
        if (showModels) {
            androidx.compose.runtime.withFrameNanos { }
            modelSearchFocusRequester.requestFocus()
        }
    }

    if (isCompactComposer) {
        Row(
            modifier = modifier.fillMaxWidth().heightIn(min = 52.dp)
                .clip(RoundedCornerShape(26.dp))
                .background(colors.raisedSurface)
                .border(1.dp, colors.hairlineBorder, RoundedCornerShape(26.dp))
                .padding(start = 6.dp, end = 8.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box {
                ComposerIconButton("Add", onClick = { showActions = true }) {
                    Box(Modifier.size(36.dp).clip(CircleShape).background(colors.subtleSurface), contentAlignment = Alignment.Center) {
                        Image(painter = rememberVectorPainter(Icons.Rounded.Add), contentDescription = "Add", modifier = Modifier.size(20.dp), colorFilter = ColorFilter.tint(colors.textPrimary))
                    }
                }
                AirAnchoredPopup(showActions, { showActions = false }, "Add to message", maxHeight = 300.dp) {
                    AirComposerAction.entries.forEach { action ->
                        AirPopupItem(action.label) { showActions = false; onAction(action) }
                    }
                }
            }
            Box(
                modifier = Modifier.weight(1f).heightIn(min = 40.dp)
                    .clickable { composerExpanded = true },
                contentAlignment = Alignment.CenterStart
            ) {
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    maxLines = 1,
                    textStyle = TextStyle(color = colors.textPrimary, fontSize = 14.sp, lineHeight = 20.sp),
                    cursorBrush = SolidColor(colors.accentBlue),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp)
                        .focusRequester(focusRequester)
                        .onFocusChanged { composerFocused = it.isFocused },
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (value.isEmpty()) BasicText(placeholder, style = TextStyle(color = colors.textSecondary, fontSize = 14.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            inner()
                        }
                    }
                )
            }
            Box(
                modifier = Modifier.size(36.dp).clip(CircleShape)
                    .background(if (canSend) colors.accentBlue else colors.subtleSurface)
                    .clickable(enabled = canSend) { onSend() },
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = rememberVectorPainter(Icons.Rounded.ArrowUpward),
                    contentDescription = "Send",
                    modifier = Modifier.size(19.dp),
                    colorFilter = ColorFilter.tint(if (canSend) colors.onAccent else colors.textSecondary)
                )
            }
        }
    } else {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        queuedMessages.forEach { item ->
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .background(colors.subtleSurface).border(1.dp, colors.hairlineBorder, RoundedCornerShape(12.dp))
                    .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    BasicText("Queued", style = TextStyle(color = colors.accentBlue, fontSize = 10.sp, fontWeight = FontWeight.SemiBold))
                    BasicText(item.text, style = TextStyle(color = colors.textPrimary, fontSize = 12.sp, lineHeight = 16.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                BasicText("Edit", modifier = Modifier.clickable { onEditQueued(item) }.padding(8.dp), style = TextStyle(color = colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium))
                Image(painter = rememberVectorPainter(Icons.Outlined.Close), contentDescription = "Remove queued message", modifier = Modifier.size(36.dp).clip(CircleShape).clickable { onDeleteQueued(item) }.padding(9.dp), colorFilter = ColorFilter.tint(colors.textSecondary))
            }
        }

        if (running) {
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                    .background(colors.subtleSurface).padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(colors.accentBlue))
                Spacer(Modifier.width(8.dp))
                BasicText(statusText, style = TextStyle(color = colors.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium))
            }
        }

        if (suggestions.isNotEmpty() && !entryOnly) {
            Column(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                    .background(colors.insetSurface).border(1.dp, colors.hairlineBorder, RoundedCornerShape(14.dp))
                    .padding(vertical = 4.dp)
            ) {
                suggestions.take(8).forEach { suggestion ->
                    Column(
                        modifier = Modifier.fillMaxWidth().clickable { onSuggestionClick(suggestion) }
                            .heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        BasicText(suggestion.value, style = TextStyle(color = colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium))
                        BasicText(suggestion.description, style = TextStyle(color = colors.textSecondary, fontSize = 11.sp))
                    }
                }
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
                .background(colors.raisedSurface).border(1.dp, colors.hairlineBorder, RoundedCornerShape(22.dp))
                .clickable(enabled = entryOnly, onClick = onEntryClick)
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.weight(1f)) {
                    SelectorChip(
                        icon = Icons.Outlined.Folder,
                        label = projectLabel,
                        onClick = if (onProjectClick != null) ({ showProjects = true }) else null,
                        readOnly = onProjectClick == null
                    )
                    AirAnchoredPopup(showProjects, { showProjects = false }, "Select project", maxHeight = 380.dp) {
                        AirPopupItem(projectNoneLabel, selected = selectedProjectId == null) {
                            onSelectProject(null); showProjects = false
                        }
                        projectOptions.filter { it.id != null }.forEach { option ->
                            AirPopupItem(option.name, selected = option.id == selectedProjectId) {
                                onSelectProject(option.id); showProjects = false
                            }
                        }
                        AirPopupItem("Create project") { showProjects = false; onCreateProject() }
                        AirPopupItem("Clone from GitHub") { showProjects = false; onCloneProject() }
                    }
                }
                Box(Modifier.weight(1f)) {
                    SelectorChip(
                        icon = null,
                        label = modelLabel.ifBlank { "No model" },
                        onClick = {
                            if (entryOnly) onEntryClick()
                            else if (modelOptions.isNotEmpty()) {
                                modelQuery = ""
                                showModels = true
                            } else onModelClick()
                        },
                        readOnly = false
                    )
                    AirAnchoredPopup(showModels, { showModels = false }, "Select model", maxHeight = 480.dp, width = 300.dp) {
                        androidx.compose.foundation.text.BasicTextField(
                            value = modelQuery,
                            onValueChange = { modelQuery = it },
                            singleLine = true,
                            textStyle = TextStyle(color = colors.textPrimary, fontSize = 13.sp),
                            cursorBrush = SolidColor(colors.accentBlue),
                            modifier = Modifier.fillMaxWidth().focusRequester(modelSearchFocusRequester).clip(RoundedCornerShape(12.dp))
                                .background(colors.subtleSurface).padding(horizontal = 12.dp, vertical = 13.dp),
                            decorationBox = { inner ->
                                Box {
                                    if (modelQuery.isBlank()) BasicText("Search providers or models", style = TextStyle(color = colors.textSecondary, fontSize = 13.sp))
                                    inner()
                                }
                            }
                        )
                        val filtered = modelOptions.filter {
                            modelQuery.isBlank() || it.providerName.contains(modelQuery, true) ||
                                it.modelId.contains(modelQuery, true) || it.fullName.contains(modelQuery, true)
                        }.groupBy { it.providerId }
                        filtered.forEach { (providerId, options) ->
                            val providerName = options.first().providerName
                            BasicText(providerName, modifier = Modifier.padding(start = 10.dp, top = 12.dp, bottom = 4.dp), style = TextStyle(color = colors.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold))
                            options.forEach { option ->
                                AirPopupItem(
                                    label = option.fullName,
                                    selected = option.providerId == selectedProviderId && option.modelId == selectedModelId
                                ) {
                                    onSelectModel(option.providerId, option.modelId)
                                    showModels = false
                                }
                            }
                        }
                        if (filtered.isEmpty()) {
                            BasicText("No matching providers or models.", modifier = Modifier.padding(12.dp), style = TextStyle(color = colors.textSecondary, fontSize = 12.sp))
                        }
                        AirPopupItem("Configure providers and models") { showModels = false; onOpenModelSettings() }
                    }
                }
            }

            if (entryOnly) {
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BasicText(placeholder, modifier = Modifier.weight(1f), style = TextStyle(color = colors.textSecondary, fontSize = 14.sp))
                    Image(painter = rememberVectorPainter(Icons.Rounded.ArrowUpward), contentDescription = "Start conversation", modifier = Modifier.size(20.dp), colorFilter = ColorFilter.tint(colors.textSecondary))
                }
            } else {
                if (attachmentLabels.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        attachmentLabels.forEachIndexed { index, label ->
                            Row(
                                modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(colors.accentBlueTint)
                                    .padding(start = 9.dp, end = 3.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                BasicText(label, modifier = Modifier.widthIn(max = 150.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = TextStyle(color = colors.textPrimary, fontSize = 11.sp))
                                Image(painter = rememberVectorPainter(Icons.Outlined.Close), contentDescription = "Remove attachment", modifier = Modifier.size(32.dp).clip(CircleShape).clickable { onRemoveAttachment(index) }.padding(8.dp), colorFilter = ColorFilter.tint(colors.textSecondary))
                            }
                        }
                    }
                }

                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    textStyle = TextStyle(color = colors.textPrimary, fontSize = 15.sp, lineHeight = 22.sp),
                    cursorBrush = SolidColor(colors.accentBlue),
                    keyboardOptions = KeyboardOptions.Default,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp, max = 126.dp)
                        .focusRequester(focusRequester).onFocusChanged { composerFocused = it.isFocused }.verticalScroll(rememberScrollState()),
                    decorationBox = { inner ->
                        Box {
                            if (value.isEmpty()) BasicText(placeholder, style = TextStyle(color = colors.textSecondary, fontSize = 14.sp, lineHeight = 21.sp))
                            inner()
                        }
                    }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box {
                        ComposerIconButton("Add", onClick = { showActions = true }) {
                            Box(Modifier.size(36.dp).clip(CircleShape).background(colors.fill), contentAlignment = Alignment.Center) {
                                Image(painter = rememberVectorPainter(Icons.Rounded.Add), contentDescription = "Add", modifier = Modifier.size(20.dp), colorFilter = ColorFilter.tint(colors.text))
                            }
                        }
                        AirAnchoredPopup(showActions, { showActions = false }, "Add to message", maxHeight = 300.dp) {
                            AirComposerAction.entries.forEach { action ->
                                AirPopupItem(action.label) { showActions = false; onAction(action) }
                            }
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    Box {
                        Box(Modifier.size(48.dp).clip(CircleShape).clickable { confirmAuto = false; showModes = true }, contentAlignment = Alignment.Center) {
                            Box(Modifier.heightIn(min = 36.dp).clip(CircleShape).background(colors.fill).padding(horizontal = 12.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
                                BasicText(mode.label, style = TextStyle(color = colors.text, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium))
                            }
                        }
                        AirAnchoredPopup(showModes, { showModes = false; confirmAuto = false }, if (confirmAuto) "Confirm Auto mode" else "Agent mode", maxHeight = 360.dp) {
                            if (confirmAuto) {
                                BasicText("Auto mode can run tools without asking for approval.", modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp), style = TextStyle(color = colors.textSecondary, fontSize = 12.sp, lineHeight = 17.sp))
                                AirPopupItem("Cancel") { confirmAuto = false }
                                AirPopupItem("Enable Auto") { confirmAuto = false; showModes = false; onModeChange(ComposerMode.AUTO) }
                            } else {
                                AirPopupItem("Ask", selected = mode == ComposerMode.ASK, description = "Review each action before it runs.") { showModes = false; onModeChange(ComposerMode.ASK) }
                                AirPopupItem("Auto-edit", selected = mode == ComposerMode.AUTO_EDIT, description = "Apply file edits; ask before commands.") { showModes = false; onModeChange(ComposerMode.AUTO_EDIT) }
                                AirPopupItem("Plan", selected = mode == ComposerMode.PLAN, description = "Inspect and prepare a plan without changes.") { showModes = false; onModeChange(ComposerMode.PLAN) }
                                AirPopupItem("Auto", selected = mode == ComposerMode.AUTO, description = "Run tools without asking for approval.") { confirmAuto = true }
                                if (mode == ComposerMode.PLAN && !running) {
                                    AirPopupItem("Approve plan and restore previous mode") { showModes = false; onApprovePlan() }
                                }
                            }
                        }
                    }
                    Box(
                        modifier = Modifier.size(48.dp).clip(CircleShape)
                            .clickable(enabled = if (running && value.isBlank() && attachmentLabels.isEmpty()) true else canSend) {
                                if (running && value.isBlank() && attachmentLabels.isEmpty()) onStop() else {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSend()
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(Modifier.size(36.dp).clip(CircleShape).background(if (running && value.isBlank() && attachmentLabels.isEmpty()) colors.statusDanger else if (canSend) colors.accentBlue else colors.fill), contentAlignment = Alignment.Center) {
                        Image(
                            painter = rememberVectorPainter(if (running && value.isBlank() && attachmentLabels.isEmpty()) Icons.Rounded.Stop else Icons.Rounded.ArrowUpward),
                            contentDescription = if (running && value.isBlank() && attachmentLabels.isEmpty()) "Stop" else "Send",
                            modifier = Modifier.size(19.dp),
                            colorFilter = ColorFilter.tint(if (running && value.isBlank() && attachmentLabels.isEmpty()) Color.White else if (canSend) colors.onAccent else colors.textSecondary)
                        )
                        }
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
    readOnly: Boolean
) {
    val colors = LocalAirCodeColors.current
    Box(Modifier.fillMaxWidth().height(48.dp), contentAlignment = Alignment.Center) {
        Row(
            modifier = Modifier.fillMaxWidth().height(32.dp).clip(CircleShape)
                .background(colors.fill)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (icon != null) {
                Image(painter = rememberVectorPainter(icon), contentDescription = null, modifier = Modifier.size(16.dp), colorFilter = ColorFilter.tint(colors.textSecondary))
            }
            BasicText(label, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = TextStyle(color = colors.text, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium))
            if (!readOnly) Image(painter = rememberVectorPainter(Icons.Outlined.KeyboardArrowDown), contentDescription = null, modifier = Modifier.size(16.dp), colorFilter = ColorFilter.tint(colors.textSecondary))
        }
    }
}

@Composable
private fun ComposerIconButton(label: String, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { content() }
}


/**
 * Compact chat composer. It expands on focus and reveals the project/model
 * selectors and the full message controls without nesting a second surface.
 */
@Composable
fun AirSlimComposer(
    value: String,
    onValueChange: (String) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    projectLabel: String,
    modelLabel: String,
    onProjectClick: () -> Unit,
    onModelClick: () -> Unit,
    modeLabel: String,
    onModeClick: () -> Unit,
    onAddClick: () -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "Ask anything",
    running: Boolean = false
) {
    val colors = LocalAirCodeColors.current
    val haptic = LocalHapticFeedback.current
    var focused by remember { mutableStateOf(false) }
    val canSend = value.isNotBlank()
    val expanded = focused

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (expanded) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.weight(1f)) {
                    AirChip(projectLabel, modifier = Modifier.fillMaxWidth(), leadingIcon = Icons.Outlined.Folder, showChevron = true, onClick = onProjectClick)
                }
                Box(Modifier.weight(1f)) {
                    AirChip(modelLabel, modifier = Modifier.fillMaxWidth(), showChevron = true, onClick = onModelClick)
                }
            }
        }
        Column(
            modifier = Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(if (expanded) 22.dp else 26.dp))
                .background(colors.surface)
                .border(1.dp, colors.border, RoundedCornerShape(if (expanded) 22.dp else 26.dp))
                .padding(horizontal = 12.dp, vertical = if (expanded) 12.dp else 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (expanded) {
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = false,
                    maxLines = 6,
                    textStyle = TextStyle(color = colors.text, fontSize = 15.sp, lineHeight = 22.sp),
                    cursorBrush = SolidColor(colors.accent),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp, max = 126.dp)
                        .onFocusChanged { focused = it.isFocused }
                        .verticalScroll(rememberScrollState()),
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (value.isEmpty()) BasicText(placeholder, style = TextStyle(color = colors.textSecondary, fontSize = 15.sp, lineHeight = 22.sp))
                            inner()
                        }
                    }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ComposerIconButton("Add", onClick = onAddClick) {
                        Box(Modifier.size(36.dp).clip(CircleShape).background(colors.fill), contentAlignment = Alignment.Center) {
                            Image(painter = rememberVectorPainter(Icons.Rounded.Add), contentDescription = "Add", modifier = Modifier.size(20.dp), colorFilter = ColorFilter.tint(colors.text))
                        }
                    }
                    Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
                        Box(Modifier.clip(CircleShape).background(colors.fill).clickable(onClick = onModeClick).padding(horizontal = 12.dp, vertical = 8.dp)) {
                            BasicText(modeLabel, style = TextStyle(color = colors.text, fontSize = 13.sp, lineHeight = 18.sp))
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    ComposerIconButton(if (running && !canSend) "Stop" else "Send", onClick = {
                        if (running && !canSend) onStop() else {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSend()
                        }
                    }) {
                        Box(Modifier.size(36.dp).clip(CircleShape).background(if (running && !canSend) colors.danger else if (canSend) colors.accent else colors.fill), contentAlignment = Alignment.Center) {
                            Image(painter = rememberVectorPainter(if (running && !canSend) Icons.Rounded.Stop else Icons.Rounded.ArrowUpward), contentDescription = if (running && !canSend) "Stop" else "Send", modifier = Modifier.size(19.dp), colorFilter = ColorFilter.tint(if (canSend) colors.onAccent else if (running) Color.White else colors.textSecondary))
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BasicTextField(
                        value = value,
                        onValueChange = onValueChange,
                        singleLine = true,
                        maxLines = 1,
                        textStyle = TextStyle(color = colors.text, fontSize = 15.sp, lineHeight = 22.sp),
                        cursorBrush = SolidColor(colors.accent),
                        modifier = Modifier.weight(1f).onFocusChanged { focused = it.isFocused },
                        decorationBox = { inner ->
                            Box(contentAlignment = Alignment.CenterStart) {
                                if (value.isEmpty()) BasicText(placeholder, style = TextStyle(color = colors.textSecondary, fontSize = 15.sp, lineHeight = 22.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                inner()
                            }
                        }
                    )
                    Box(Modifier.size(36.dp).clip(CircleShape).background(if (canSend) colors.accent else colors.fill).clickable(enabled = canSend) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSend()
                    }, contentAlignment = Alignment.Center) {
                        Image(painter = rememberVectorPainter(Icons.Rounded.ArrowUpward), contentDescription = "Send", modifier = Modifier.size(18.dp), colorFilter = ColorFilter.tint(if (canSend) colors.onAccent else colors.textSecondary))
                    }
                }
            }
        }
    }
}
