package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.ProjectEntity
import com.example.data.security.ApprovalPolicy
import com.example.data.security.ProviderCredential
import com.example.runtime.AgentModelInfo
import com.example.runtime.ModelProvidersCatalog
import com.example.ui.components.AirButton
import com.example.ui.components.AirButtonStyle
import com.example.ui.components.AirCodeMark
import com.example.ui.components.AirIconButton
import com.example.ui.theme.LocalAirCodeColors
import java.util.Calendar


private object NewTaskTypography {
    val headlineMedium = TextStyle(fontSize = 25.sp, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold)
    val titleMedium = TextStyle(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold)
    val bodyLarge = TextStyle(fontSize = 14.sp, lineHeight = 22.sp)
    val bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp)
    val labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium)
    val labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium)
    val labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium)
}

@Composable
private fun AirText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    color: Color = Color.Unspecified,
    textAlign: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = style.copy(color = if (color == Color.Unspecified) style.color else color, textAlign = textAlign ?: style.textAlign),
        maxLines = maxLines,
        overflow = overflow
    )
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
private fun EntrySurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(16.dp),
    color: Color = Color.Transparent,
    border: BorderStroke? = null,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(color)
            .then(if (border != null) Modifier.border(border, shape) else Modifier)
            .then(if (onClick != null) Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick) else Modifier)
    ) {
        content()
    }
}

private val SUBTITLES = listOf(
    "What should we work on?",
    "What are we building today?",
    "What needs fixing today?",
    "Got something in mind?"
)

private val HINTS = listOf(
    "Describe a task or ask a question",
    "What should I build?",
    "Describe the bug you\u2019re chasing"
)

private fun greeting(): String = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
    in 5..11 -> "Good morning"
    in 12..16 -> "Good afternoon"
    in 17..20 -> "Good evening"
    else -> "Working late"
}

@Composable
fun NewTaskScreen(
    initialPrompt: String,
    initialProjectId: String?,
    projects: List<ProjectEntity>,
    selectedProviderId: String,
    selectedModelId: String,
    availableModels: List<AgentModelInfo>,
    credentials: Map<String, ProviderCredential>,
    approvalPolicy: ApprovalPolicy,
    onUpdateApprovalPolicy: (ApprovalPolicy) -> Unit,
    onOpenModelSettings: () -> Unit,
    onSelectModel: (String, String) -> Unit,
    onImportAttachment: (ProjectEntity, Uri) -> Unit,
    onCreateWorkspaceShortcut: (String) -> Unit,
    onStartTask: (projectId: String?, prompt: String, providerId: String, modelId: String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalAirCodeColors.current
    var prompt by rememberSaveable(initialPrompt) { mutableStateOf(initialPrompt) }
    var projectId by rememberSaveable(initialProjectId) { mutableStateOf(initialProjectId) }
    val selectedProject = projects.firstOrNull { it.id == projectId }
    var showProjects by remember { mutableStateOf(false) }
    var showModels by remember { mutableStateOf(false) }
    var attachedLabel by rememberSaveable { mutableStateOf<String?>(null) }
    val subtitle = rememberSaveable { SUBTITLES.random() }
    val hint = rememberSaveable { HINTS.random() }

    val documentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val project = selectedProject
        if (uri != null && project != null) {
            onImportAttachment(project, uri)
            attachedLabel = uri.lastPathSegment?.substringAfterLast('/') ?: "Attached file"
        }
    }

    val providerName = remember(selectedProviderId) {
        ModelProvidersCatalog.findProvider(selectedProviderId).displayName
    }
    val modelName = availableModels
        .firstOrNull { it.provider == selectedProviderId && it.id == selectedModelId }
        ?.name?.takeIf { it.isNotBlank() } ?: selectedModelId
    val credential = credentials[selectedProviderId]
    val hasCredential = credential != null && (credential.apiKey.isNotBlank() || (selectedProviderId == "openai-compatible" && credential.baseUrl.isNotBlank()))
    val modelConfigured = selectedModelId.isNotBlank() && hasCredential
    val canSubmit = prompt.isNotBlank() && modelConfigured

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ext.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth().widthIn(max = 600.dp)) {
            AirIconButton(contentDescription = "Close", onClick = onClose, modifier = Modifier.testTag("new_task_close_button")) {
                AirIcon(Icons.Rounded.Close, "Close", tint = ext.textPrimary)
            }
        }

        // Greeting sits in the middle and scrolls if the keyboard leaves little room.
        Box(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AirCodeMark(size = 36.dp)
                Spacer(Modifier.height(16.dp))
                AirText(greeting(), style = NewTaskTypography.headlineMedium, color = ext.textPrimary)
                Spacer(Modifier.height(4.dp))
                AirText(subtitle, color = ext.textSecondary, textAlign = TextAlign.Center)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().widthIn(max = 600.dp).padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SelectorButton(
                icon = Icons.Outlined.Folder,
                label = selectedProject?.name ?: "No project",
                tag = "new_task_project_selector",
                modifier = Modifier.weight(1f, fill = false),
                onClick = { showProjects = true }
            )
            SelectorButton(
                icon = Icons.Outlined.Memory,
                label = if (modelName.isBlank()) "No model" else modelName,
                tag = "new_task_model_selector",
                modifier = Modifier.weight(1f, fill = false),
                onClick = { showModels = true }
            )
        }

        EntrySurface(
            shape = RoundedCornerShape(28.dp),
            color = if (ext.isDark) Color(0xFF242C37) else Color.White,
            border = BorderStroke(1.dp, ext.hairlineBorder),
            modifier = Modifier.fillMaxWidth().widthIn(max = 600.dp)
        ) {
            Column(Modifier.padding(12.dp)) {
                attachedLabel?.let {
                    AirText(
                        "Imported to project: $it",
                        style = NewTaskTypography.labelSmall,
                        color = ext.accentBlue,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp, max = 180.dp)
                        .padding(8.dp)
                ) {
                    if (prompt.isEmpty()) {
                        AirText(hint, style = NewTaskTypography.bodyLarge, color = ext.textSecondary)
                    }
                    BasicTextField(
                        value = prompt,
                        onValueChange = { prompt = it },
                        textStyle = NewTaskTypography.bodyLarge.copy(color = ext.textPrimary),
                        cursorBrush = SolidColor(ext.accentBlue),
                        modifier = Modifier.fillMaxWidth().testTag("new_task_prompt_input")
                    )
                }

                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    AirIconButton(
                        contentDescription = "Add a file",
                        onClick = { documentPicker.launch(arrayOf("*/*")) },
                        enabled = selectedProject != null,
                        modifier = Modifier.testTag("new_task_attach_button")
                    ) {
                        AirIcon(Icons.Rounded.Add, "Add a file", tint = ext.textSecondary)
                    }
                    EntrySurface(
                        onClick = { onUpdateApprovalPolicy(if (approvalPolicy == ApprovalPolicy.AUTO_ALL || approvalPolicy == ApprovalPolicy.ASK_ALL) ApprovalPolicy.ASK_BASH else ApprovalPolicy.AUTO_ALL) },
                        shape = RoundedCornerShape(14.dp),
                        color = ext.subtleSurface,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("new_task_permission_selector")
                    ) {
                        AirText(
                            when (approvalPolicy) {
                                ApprovalPolicy.AUTO_ALL -> "Unrestricted"
                                ApprovalPolicy.ASK_BASH -> "Ask before risky"
                                ApprovalPolicy.ASK_ALL -> "Ask before every tool"
                            },
                            style = NewTaskTypography.labelMedium,
                            color = ext.textPrimary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 11.dp)
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    EntrySurface(
                        onClick = {
                            if (canSubmit) onStartTask(projectId, prompt, selectedProviderId, selectedModelId)
                        },
                        enabled = canSubmit,
                        shape = CircleShape,
                        color = if (canSubmit) ext.accentBlue else ext.subtleSurface,
                        modifier = Modifier.size(48.dp).testTag("new_task_submit_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            AirIcon(
                                Icons.Rounded.ArrowUpward,
                                "Send",
                                tint = if (canSubmit) if (ext.isDark) Color(0xFF08182B) else Color.White else ext.textSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
                if (!modelConfigured) {
                    Spacer(Modifier.height(8.dp))
                    AirText("Configure a provider and API key before starting.", style = NewTaskTypography.bodySmall, color = ext.textSecondary, modifier = Modifier.padding(horizontal = 8.dp))
                    AirText("Configure model", style = NewTaskTypography.labelLarge, color = ext.accentBlue, modifier = Modifier.clickable(onClick = onOpenModelSettings).heightIn(min = 48.dp).padding(horizontal = 8.dp))
                }
            }
        }
    }

    if (showProjects) {
        EntrySheet("Select project", onDismiss = { showProjects = false }) {
            EntrySheetItem("No project", projectId == null) {
                projectId = null
                attachedLabel = null
                showProjects = false
            }
            projects.forEach { project ->
                EntrySheetItem(project.name, project.id == selectedProject?.id) {
                    projectId = project.id
                    attachedLabel = null
                    showProjects = false
                }
            }
            EntrySheetItem("Create project", false) {
                showProjects = false
                onCreateWorkspaceShortcut("create")
            }
            EntrySheetItem("Clone from GitHub", false) {
                showProjects = false
                onCreateWorkspaceShortcut("clone")
            }
        }
    }

    if (showModels) {
        var modelSearch by rememberSaveable { mutableStateOf("") }
        EntrySheet("Select model", onDismiss = { showModels = false }) {
            AirText(
                "Current provider: $providerName",
                style = NewTaskTypography.bodySmall,
                color = ext.textSecondary
            )
            EntrySheetItem("Configure providers and models", false) {
                showModels = false
                onOpenModelSettings()
            }
            Spacer(Modifier.height(8.dp))
            EntrySurface(
                shape = RoundedCornerShape(14.dp),
                color = ext.subtleSurface,
                border = BorderStroke(1.dp, ext.hairlineBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                BasicTextField(
                    value = modelSearch,
                    onValueChange = { modelSearch = it },
                    singleLine = true,
                    textStyle = NewTaskTypography.bodyLarge.copy(color = ext.textPrimary),
                    cursorBrush = SolidColor(ext.accentBlue),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp),
                    decorationBox = { innerTextField ->
                        Box {
                            if (modelSearch.isBlank()) {
                                AirText("Search providers or models", color = ext.textSecondary)
                            }
                            innerTextField()
                        }
                    }
                )
            }
            Spacer(Modifier.height(8.dp))
            val query = modelSearch.trim()
            val matchingProviders = ModelProvidersCatalog.providers.filter { provider ->
                val savedCredential = credentials[provider.id]
                val hasSavedCredential = savedCredential != null && (
                    savedCredential.apiKey.isNotBlank() ||
                        (provider.id == "openai-compatible" && savedCredential.baseUrl.isNotBlank())
                    )
                if (!hasSavedCredential) {
                    false
                } else {
                    val options = (
                        availableModels.filter { it.provider == provider.id }.map { it.id } +
                            provider.defaultModels
                        ).distinct()
                    query.isBlank() ||
                        provider.displayName.contains(query, ignoreCase = true) ||
                        options.any { model ->
                            val name = availableModels
                                .firstOrNull { it.provider == provider.id && it.id == model }
                                ?.name?.takeIf { it.isNotBlank() } ?: model
                            model.contains(query, ignoreCase = true) ||
                                name.contains(query, ignoreCase = true)
                        }
                }
            }
            matchingProviders.forEach { provider ->
                val options = (
                    availableModels.filter { it.provider == provider.id }.map { it.id } +
                        provider.defaultModels
                    ).distinct()
                options.forEach { model ->
                    val name = availableModels
                        .firstOrNull { it.provider == provider.id && it.id == model }
                        ?.name?.takeIf { it.isNotBlank() } ?: model
                    if (query.isBlank() ||
                        provider.displayName.contains(query, ignoreCase = true) ||
                        model.contains(query, ignoreCase = true) ||
                        name.contains(query, ignoreCase = true)
                    ) {
                        EntrySheetItem(
                            "${provider.displayName} · $name",
                            provider.id == selectedProviderId && model == selectedModelId
                        ) {
                            onSelectModel(provider.id, model)
                            showModels = false
                        }
                    }
                }
            }
            if (matchingProviders.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AirIcon(Icons.Outlined.Memory, contentDescription = null, tint = ext.textSecondary, modifier = Modifier.size(28.dp))
                    AirText(
                        if (query.isBlank()) "No providers with saved credentials." else "No matching providers or models.",
                        style = NewTaskTypography.bodySmall,
                        color = ext.textSecondary
                    )
                    AirButton("Configure providers and models", onClick = onOpenModelSettings, style = AirButtonStyle.QUIET)
                }
            }
        }
    }
}

@Composable
private fun SelectorButton(
    icon: ImageVector,
    label: String,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalAirCodeColors.current
    EntrySurface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = ext.subtleSurface,
        modifier = modifier.heightIn(min = 48.dp).testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AirIcon(icon, null, Modifier.size(18.dp), ext.textSecondary)
            Spacer(Modifier.width(8.dp))
            AirText(
                label,
                style = NewTaskTypography.labelLarge,
                color = ext.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            Spacer(Modifier.width(4.dp))
            AirIcon(Icons.Rounded.KeyboardArrowDown, null, Modifier.size(18.dp), ext.textSecondary)
        }
    }
}

@Composable
private fun EntrySheet(
    title: String,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.34f))
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.BottomCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .background(
                        LocalAirCodeColors.current.raisedSurface,
                        RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
                    )
                    .clickable(onClick = {})
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(top = 20.dp, bottom = 32.dp)
            ) {
                AirText(title, style = NewTaskTypography.titleMedium, color = LocalAirCodeColors.current.textPrimary)
                Spacer(Modifier.height(12.dp))
                content()
            }
        }
    }
}

@Composable
private fun EntrySheetItem(label: String, selected: Boolean, onClick: () -> Unit) {
    val ext = LocalAirCodeColors.current
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AirText(label, modifier = Modifier.weight(1f), color = ext.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (selected) AirIcon(Icons.Outlined.Check, contentDescription = "Selected", tint = ext.accentBlue, modifier = Modifier.size(18.dp))
    }
}
