package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ProjectEntity
import com.example.runtime.AgentModelInfo
import com.example.runtime.ModelProvidersCatalog
import com.example.ui.theme.LocalAirCodeColors

@Composable
fun NewTaskScreen(
    initialPrompt: String,
    initialProjectId: String?,
    projects: List<ProjectEntity>,
    selectedProviderId: String,
    selectedModelId: String,
    availableModels: List<AgentModelInfo>,
    onSelectModel: (String, String) -> Unit,
    onImportAttachment: (ProjectEntity, Uri) -> Unit,
    onCreateWorkspaceShortcut: () -> Unit,
    onStartTask: (projectId: String, prompt: String, providerId: String, modelId: String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalAirCodeColors.current
    var prompt by remember(initialPrompt) { mutableStateOf(initialPrompt) }
    var selectedProject by remember(projects, initialProjectId) {
        mutableStateOf(
            projects.firstOrNull { it.id == initialProjectId } ?: projects.firstOrNull()
        )
    }
    var showProjectMenu by remember { mutableStateOf(false) }
    var showModelMenu by remember { mutableStateOf(false) }
    var attachedLabel by remember { mutableStateOf<String?>(null) }

    val documentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val proj = selectedProject
        if (uri != null && proj != null) {
            onImportAttachment(proj, uri)
            attachedLabel = uri.lastPathSegment?.substringAfterLast('/') ?: "Attached file"
        }
    }

    val providerDesc = remember(selectedProviderId) { ModelProvidersCatalog.findProvider(selectedProviderId) }
    val selectedModelName = remember(selectedProviderId, selectedModelId, availableModels) {
        availableModels.firstOrNull { it.provider == selectedProviderId && it.id == selectedModelId }
            ?.name?.takeIf { it.isNotBlank() } ?: selectedModelId
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        // Top close button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 760.dp)
                .align(Alignment.CenterHorizontally)
        ) {
            IconButton(
                onClick = onClose,
                modifier = Modifier.testTag("new_task_close_button")
            ) {
                Surface(
                    shape = CircleShape,
                    color = ext.subtleSurface,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = ext.textPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 760.dp)
                .align(Alignment.CenterHorizontally)
                .padding(top = 18.dp, bottom = 14.dp)
        ) {
            Text(
                text = "What are we working on?",
                style = MaterialTheme.typography.headlineLarge,
                color = ext.textPrimary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Describe the change, question, or task. Your workspace stays on this device; model requests use the provider you choose.",
                style = MaterialTheme.typography.bodySmall,
                color = ext.textSecondary
            )
        }

        // Selector chips row (Environment / Model + Project)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 760.dp)
                .align(Alignment.CenterHorizontally)
                .padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Runtime / Model selector
            Box {
                Surface(
                    onClick = { showModelMenu = true },
                    shape = RoundedCornerShape(18.dp),
                    color = ext.subtleSurface,
                    border = BorderStroke(0.75.dp, ext.hairlineBorder),
                    modifier = Modifier.testTag("new_task_model_selector")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Memory,
                            contentDescription = null,
                            tint = ext.textSecondary,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "${providerDesc.displayName} · $selectedModelName",
                            style = MaterialTheme.typography.labelMedium,
                            color = ext.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Choose model",
                            tint = ext.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                DropdownMenu(
                    expanded = showModelMenu,
                    onDismissRequest = { showModelMenu = false }
                ) {
                    ModelProvidersCatalog.providers.forEach { provider ->
                        val modelOptions = (
                            availableModels.filter { it.provider == provider.id }.map { it.id } +
                                provider.defaultModels
                            ).distinct()
                        modelOptions.forEach { model ->
                            val modelName = availableModels.firstOrNull {
                                it.provider == provider.id && it.id == model
                            }?.name?.takeIf { it.isNotBlank() } ?: model
                            DropdownMenuItem(
                                text = { Text("${provider.displayName} · $modelName") },
                                onClick = {
                                    onSelectModel(provider.id, model)
                                    showModelMenu = false
                                }
                            )
                        }
                    }
                }
            }

            // Project selector
            Box(modifier = Modifier.weight(1f, fill = false)) {
                Surface(
                    onClick = {
                        if (projects.isEmpty()) onCreateWorkspaceShortcut() else showProjectMenu = true
                    },
                    shape = RoundedCornerShape(18.dp),
                    color = ext.subtleSurface,
                    border = BorderStroke(0.75.dp, ext.hairlineBorder),
                    modifier = Modifier.testTag("new_task_project_selector")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Folder,
                            contentDescription = null,
                            tint = ext.textSecondary,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = selectedProject?.name ?: "Create workspace",
                            style = MaterialTheme.typography.labelMedium,
                            color = ext.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Choose workspace",
                            tint = ext.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                DropdownMenu(
                    expanded = showProjectMenu,
                    onDismissRequest = { showProjectMenu = false }
                ) {
                    projects.forEach { proj ->
                        DropdownMenuItem(
                            text = { Text(proj.name) },
                            onClick = {
                                selectedProject = proj
                                showProjectMenu = false
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("+ Manage workspaces") },
                        onClick = {
                            showProjectMenu = false
                            onCreateWorkspaceShortcut()
                        }
                    )
                }
            }
        }

        // Prominent rounded prompt composer
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, ext.hairlineBorder),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 760.dp)
                .align(Alignment.CenterHorizontally)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                if (attachedLabel != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = ext.accentBlueTint,
                        modifier = Modifier.padding(bottom = 8.dp)
                    ) {
                        Text(
                            text = "Imported to workspace: $attachedLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.accentBlue,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(112.dp)
                ) {
                    if (prompt.isEmpty()) {
                        Text(
                            text = "Describe a task or ask a question...",
                            style = MaterialTheme.typography.bodyLarge,
                            color = ext.textSecondary
                        )
                    }
                    BasicTextField(
                        value = prompt,
                        onValueChange = { prompt = it },
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = ext.textPrimary),
                        cursorBrush = SolidColor(ext.accentBlue),
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("new_task_prompt_input")
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { documentPicker.launch(arrayOf("*/*")) },
                        enabled = selectedProject != null,
                        modifier = Modifier.testTag("new_task_attach_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AttachFile,
                            contentDescription = "Attach file to workspace",
                            tint = if (selectedProject != null) ext.textSecondary else ext.textSecondary.copy(alpha = 0.4f),
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    val canSubmit = prompt.isNotBlank() && selectedProject != null
                    Surface(
                        onClick = {
                            val proj = selectedProject
                            if (canSubmit && proj != null) {
                                onStartTask(proj.id, prompt, selectedProviderId, selectedModelId)
                            }
                        },
                        enabled = canSubmit,
                        shape = CircleShape,
                        color = if (canSubmit) ext.accentBlue else ext.subtleSurface,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("new_task_submit_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.ArrowUpward,
                                contentDescription = "Start agent",
                                tint = if (canSubmit) MaterialTheme.colorScheme.onPrimary else ext.textSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
