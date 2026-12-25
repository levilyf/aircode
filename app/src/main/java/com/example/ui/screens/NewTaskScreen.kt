package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ProjectEntity
import com.example.data.security.ApprovalPolicy
import com.example.data.security.ProviderCredential
import com.example.runtime.AgentModelInfo
import com.example.runtime.ModelProvidersCatalog
import com.example.ui.components.AirCodeMark
import com.example.ui.theme.LocalAirCodeColors
import java.util.Calendar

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
    onCreateWorkspaceShortcut: () -> Unit,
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
            .background(MaterialTheme.colorScheme.surface)
            .background(
                Brush.verticalGradient(
                    0.55f to MaterialTheme.colorScheme.surface,
                    1f to ext.accentBlueTint
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth().widthIn(max = 600.dp)) {
            IconButton(onClick = onClose, modifier = Modifier.testTag("new_task_close_button")) {
                Icon(Icons.Rounded.Close, "Close", tint = ext.textPrimary)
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
                Text(greeting(), style = MaterialTheme.typography.headlineMedium, color = ext.textPrimary)
                Spacer(Modifier.height(4.dp))
                Text(subtitle, color = ext.textSecondary, textAlign = TextAlign.Center)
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

        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 1.dp,
            modifier = Modifier.fillMaxWidth().widthIn(max = 600.dp)
        ) {
            Column(Modifier.padding(12.dp)) {
                attachedLabel?.let {
                    Text(
                        "Imported to project: $it",
                        style = MaterialTheme.typography.labelSmall,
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
                        Text(hint, style = MaterialTheme.typography.bodyLarge, color = ext.textSecondary)
                    }
                    BasicTextField(
                        value = prompt,
                        onValueChange = { prompt = it },
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = ext.textPrimary),
                        cursorBrush = SolidColor(ext.accentBlue),
                        modifier = Modifier.fillMaxWidth().testTag("new_task_prompt_input")
                    )
                }

                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { documentPicker.launch(arrayOf("*/*")) },
                        enabled = selectedProject != null,
                        modifier = Modifier.testTag("new_task_attach_button")
                    ) {
                        Icon(Icons.Rounded.Add, "Add a file", tint = ext.textSecondary)
                    }
                    Surface(
                        onClick = { onUpdateApprovalPolicy(if (approvalPolicy == ApprovalPolicy.AUTO_ALL || approvalPolicy == ApprovalPolicy.ASK_ALL) ApprovalPolicy.ASK_BASH else ApprovalPolicy.AUTO_ALL) },
                        shape = RoundedCornerShape(14.dp),
                        color = ext.subtleSurface,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("new_task_permission_selector")
                    ) {
                        Text(
                            when (approvalPolicy) {
                                ApprovalPolicy.AUTO_ALL -> "Unrestricted"
                                ApprovalPolicy.ASK_BASH -> "Ask before risky"
                                ApprovalPolicy.ASK_ALL -> "Ask before every tool"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = ext.textPrimary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 11.dp)
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    Surface(
                        onClick = {
                            if (canSubmit) onStartTask(projectId, prompt, selectedProviderId, selectedModelId)
                        },
                        enabled = canSubmit,
                        shape = CircleShape,
                        color = if (canSubmit) ext.accentBlue else ext.subtleSurface,
                        modifier = Modifier.size(48.dp).testTag("new_task_submit_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Rounded.ArrowUpward,
                                "Send",
                                tint = if (canSubmit) MaterialTheme.colorScheme.onPrimary else ext.textSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
                if (!modelConfigured) {
                    Spacer(Modifier.height(8.dp))
                    Text("Configure a provider and API key before starting.", style = MaterialTheme.typography.bodySmall, color = ext.textSecondary, modifier = Modifier.padding(horizontal = 8.dp))
                    Text("Configure model", style = MaterialTheme.typography.labelLarge, color = ext.accentBlue, modifier = Modifier.clickable(onClick = onOpenModelSettings).heightIn(min = 48.dp).padding(horizontal = 8.dp))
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
                onCreateWorkspaceShortcut()
            }
            EntrySheetItem("Clone from GitHub", false) {
                showProjects = false
                onCreateWorkspaceShortcut()
            }
        }
    }

    if (showModels) {
        EntrySheet("Select model", onDismiss = { showModels = false }) {
            Text(
                "Current provider: $providerName",
                style = MaterialTheme.typography.bodySmall,
                color = ext.textSecondary
            )
            EntrySheetItem("Configure providers and models", false) {
                showModels = false
                onOpenModelSettings()
            }
            ModelProvidersCatalog.providers.forEach { provider ->
                val options = (
                    availableModels.filter { it.provider == provider.id }.map { it.id } +
                        provider.defaultModels
                    ).distinct()
                options.forEach { model ->
                    val name = availableModels
                        .firstOrNull { it.provider == provider.id && it.id == model }
                        ?.name?.takeIf { it.isNotBlank() } ?: model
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
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = ext.subtleSurface,
        modifier = modifier.heightIn(min = 48.dp).testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, null, Modifier.size(18.dp), ext.textSecondary)
            Spacer(Modifier.width(8.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                color = ext.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            Spacer(Modifier.width(4.dp))
            Icon(Icons.Rounded.KeyboardArrowDown, null, Modifier.size(18.dp), ext.textSecondary)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EntrySheet(
    title: String,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun EntrySheetItem(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (selected) Text("✓")
    }
}
