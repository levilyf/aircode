package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.outlined.FrontHand
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Bolt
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
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.security.ComposerMode
import com.example.ui.theme.AirCodeType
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

    LaunchedEffect(autoFocus) {
        if (autoFocus) {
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

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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

        if (running) {
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                    .background(colors.subtleSurface).padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(colors.accentBlue))
                Spacer(Modifier.width(8.dp))
                BasicText(statusText, style = TextStyle(color = colors.textSecondary, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium))
            }
        }

        if (suggestions.isNotEmpty()) {
            Column(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                    .background(colors.insetSurface).border(1.dp, colors.hairlineBorder, RoundedCornerShape(14.dp))
                    .padding(vertical = 4.dp)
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

        BoxWithConstraints(Modifier.fillMaxWidth()) {
          val selectorWidth = maxWidth * 0.48f
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Box(Modifier.width(selectorWidth)) {
                SelectorChip(
                    icon = Icons.Outlined.Folder,
                    label = projectLabel,
                    onClick = if (onProjectClick != null) ({ showProjects = true }) else null,
                    readOnly = onProjectClick == null
                )
                AirAnchoredPopup(showProjects, { showProjects = false }, "Select project", maxHeight = 380.dp, preferAbove = true) {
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
            Box(Modifier.width(selectorWidth)) {
                SelectorChip(
                    icon = null,
                    label = modelLabel.ifBlank { "No model" },
                    onClick = {
                        if (modelOptions.isNotEmpty()) {
                            modelQuery = ""
                            showModels = true
                        } else onModelClick()
                    },
                    readOnly = false
                )
                AirAnchoredPopup(showModels, { showModels = false }, "Select model", maxHeight = 480.dp, width = 300.dp, preferAbove = true) {
                    androidx.compose.foundation.text.BasicTextField(
                        value = modelQuery,
                        onValueChange = { modelQuery = it },
                        singleLine = true,
                        textStyle = AirCodeType.secondary.copy(color = colors.textPrimary),
                        cursorBrush = SolidColor(colors.accentBlue),
                        modifier = Modifier.fillMaxWidth().focusRequester(modelSearchFocusRequester).clip(RoundedCornerShape(12.dp))
                            .background(colors.subtleSurface).padding(horizontal = 12.dp, vertical = 13.dp),
                        decorationBox = { inner ->
                            Box {
                                if (modelQuery.isBlank()) BasicText("Search providers or models", style = AirCodeType.secondary.copy(color = colors.textSecondary))
                                inner()
                            }
                        }
                    )
                    val filtered = modelOptions.filter {
                        modelQuery.isBlank() || it.providerName.contains(modelQuery, true) ||
                            it.modelId.contains(modelQuery, true) || it.fullName.contains(modelQuery, true)
                    }.groupBy { it.providerId }
                    filtered.forEach { (_, options) ->
                        BasicText(options.first().providerName, modifier = Modifier.padding(start = 10.dp, top = 12.dp, bottom = 4.dp), style = TextStyle(color = colors.textSecondary, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold))
                        options.forEach { option ->
                            AirPopupItem(option.fullName, selected = option.providerId == selectedProviderId && option.modelId == selectedModelId) {
                                onSelectModel(option.providerId, option.modelId)
                                showModels = false
                            }
                        }
                    }
                    if (filtered.isEmpty()) BasicText("No matching providers or models.", modifier = Modifier.padding(12.dp), style = TextStyle(color = colors.textSecondary, fontSize = 12.sp, lineHeight = 16.sp))
                    AirPopupItem("Configure providers and models") { showModels = false; onOpenModelSettings() }
                }
            }
          }
        }

        Column(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
                .background(colors.raisedSurface).border(1.dp, colors.hairlineBorder, RoundedCornerShape(22.dp))
                .padding(horizontal = 2.dp, vertical = 0.dp)
                .testTag("air_composer_container"),
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            if (attachmentLabels.isNotEmpty()) {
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
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp, max = 118.dp).testTag("air_composer_message_row"),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Box {
                    ComposerIconButton("Add", onClick = { showActions = true }, modifier = Modifier.testTag("air_composer_add")) {
                        Box(Modifier.size(36.dp).clip(CircleShape).background(colors.fill), contentAlignment = Alignment.Center) {
                            Image(painter = rememberVectorPainter(Icons.Rounded.Add), contentDescription = null, modifier = Modifier.size(20.dp), colorFilter = ColorFilter.tint(colors.text))
                        }
                    }
                    AirAnchoredPopup(showActions, { showActions = false }, "Add to message", maxHeight = 300.dp, preferAbove = true) {
                        AirComposerAction.entries.forEach { action ->
                            AirPopupItem(action.label) { showActions = false; onAction(action) }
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
                    modifier = Modifier.weight(1f).heightIn(min = 44.dp, max = 110.dp)
                        .focusRequester(focusRequester).testTag("air_composer_field")
                        .verticalScroll(rememberScrollState()),
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (value.isEmpty()) BasicText(placeholder, style = TextStyle(color = colors.textSecondary, fontSize = 14.sp, lineHeight = 21.sp), maxLines = 5, overflow = TextOverflow.Ellipsis)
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
                    val modeTint = if (mode == ComposerMode.AUTO) colors.statusWarning else colors.textSecondary
                    Box(
                        Modifier.size(48.dp).clip(CircleShape)
                            .semantics { contentDescription = mode.label }
                            .clickable(role = Role.Button) {
                                confirmAuto = false
                                showModes = true
                            }.testTag("air_composer_mode"),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(Modifier.size(36.dp).clip(CircleShape).background(colors.fill), contentAlignment = Alignment.Center) {
                            Image(painter = rememberVectorPainter(modeIcon), contentDescription = null, modifier = Modifier.size(22.dp), colorFilter = ColorFilter.tint(modeTint))
                        }
                    }
                    AirAnchoredPopup(showModes, { showModes = false; confirmAuto = false }, if (confirmAuto) "Confirm Auto mode" else "Agent mode", maxHeight = 360.dp, preferAbove = true) {
                        if (confirmAuto) {
                            BasicText("Auto mode can run tools without asking for approval.", modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp), style = AirCodeType.secondary.copy(color = colors.textSecondary))
                            AirPopupItem("Cancel") { confirmAuto = false }
                            AirPopupItem("Enable Auto") { confirmAuto = false; showModes = false; onModeChange(ComposerMode.AUTO) }
                        } else {
                            AirPopupItem("Ask", selected = mode == ComposerMode.ASK, description = "Review each action before it runs.", icon = Icons.Outlined.FrontHand) { showModes = false; onModeChange(ComposerMode.ASK) }
                            AirPopupItem("Auto-edit", selected = mode == ComposerMode.AUTO_EDIT, description = "Apply file edits; ask before commands.", icon = Icons.Outlined.Edit) { showModes = false; onModeChange(ComposerMode.AUTO_EDIT) }
                            AirPopupItem("Plan", selected = mode == ComposerMode.PLAN, description = "Inspect and prepare a plan without changes.", icon = Icons.Outlined.Checklist) { showModes = false; onModeChange(ComposerMode.PLAN) }
                            AirPopupItem("Auto", selected = mode == ComposerMode.AUTO, description = "Run tools without asking for approval.", icon = Icons.Outlined.Bolt, iconTint = colors.statusWarning) { confirmAuto = true }
                            if (mode == ComposerMode.PLAN && !running) AirPopupItem("Approve plan and restore previous mode") { showModes = false; onApprovePlan() }
                        }
                    }
                }

                ComposerIconButton(
                    if (running && !canSend) "Stop" else "Send",
                    onClick = {
                        if (running && !canSend) onStop()
                        else if (canSend) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSend()
                        }
                    },
                    modifier = Modifier.testTag("air_composer_send")
                ) {
                    val stopForeground = if (colors.isDark) colors.onAccent else Color.White
                    Box(Modifier.size(36.dp).clip(CircleShape).background(if (running && !canSend) colors.statusDanger else if (canSend) colors.accentBlue else colors.fill), contentAlignment = Alignment.Center) {
                        Image(painter = rememberVectorPainter(if (running && !canSend) Icons.Rounded.Stop else Icons.Rounded.ArrowUpward), contentDescription = null, modifier = Modifier.size(19.dp), colorFilter = ColorFilter.tint(if (running && !canSend) stopForeground else if (canSend) colors.onAccent else colors.textSecondary))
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
    Box(
        Modifier.fillMaxWidth().height(48.dp)
            .clip(CircleShape)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(32.dp).clip(CircleShape)
                .background(colors.fill)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (icon != null) {
                Image(painter = rememberVectorPainter(icon), contentDescription = null, modifier = Modifier.size(16.dp), colorFilter = ColorFilter.tint(colors.textSecondary))
            }
            BasicText(label, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = AirCodeType.secondary.copy(color = colors.text, fontWeight = FontWeight.Medium))
            if (!readOnly) Image(painter = rememberVectorPainter(Icons.Outlined.KeyboardArrowDown), contentDescription = null, modifier = Modifier.size(16.dp), colorFilter = ColorFilter.tint(colors.textSecondary))
        }
    }
}

@Composable
private fun ComposerIconButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier = modifier.size(48.dp).clip(CircleShape)
            .semantics { contentDescription = label }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { content() }
}


