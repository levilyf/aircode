package com.example.ui.screens

import com.example.ui.components.AirText
import com.example.ui.components.AirLoadingIndicator
import java.util.Calendar
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.runtime.LaunchedEffect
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
import com.example.data.security.ComposerMode
import com.example.data.security.ProviderCredential
import com.example.runtime.AgentImageInput
import com.example.runtime.AgentModelInfo
import com.example.runtime.ModelProvidersCatalog
import com.example.ui.components.AirComposer
import com.example.ui.components.AirComposerModelOption
import com.example.ui.components.AirComposerProjectOption
import com.example.ui.components.AirComposerAction
import com.example.ui.components.AirComposerSuggestion
import com.example.ui.components.AirButton
import com.example.ui.components.AirButtonStyle
import com.example.ui.components.AirCodeMark
import com.example.ui.components.AirIconButton
import com.example.ui.theme.LocalAirCodeColors


private object NewTaskTypography {
    val headlineMedium = TextStyle(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Medium)
    val titleMedium = TextStyle(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold)
    val bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 22.sp)
    val bodySmall = TextStyle(fontSize = 13.sp, lineHeight = 18.sp)
    val labelMedium = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium)
    val labelLarge = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium)
    val labelSmall = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium)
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
    "Describe the bug you’re chasing"
)

private fun greeting(): String = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
    in 5..11 -> "Good morning"
    in 12..16 -> "Good afternoon"
    in 17..20 -> "Good evening"
    else -> "Working late"
}

@Composable
private fun AgentEntryHeader(
    visible: Boolean,
    subtitle: String,
    textColor: Color,
    secondaryColor: Color
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + slideInVertically { it / 5 },
        exit = fadeOut() + slideOutVertically { it / 5 }
    ) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AirCodeMark(size = 48.dp)
            Spacer(Modifier.height(16.dp))
            AirText(greeting(), style = NewTaskTypography.headlineMedium, color = textColor)
            Spacer(Modifier.height(4.dp))
            AirText(subtitle, style = NewTaskTypography.bodyLarge, color = secondaryColor, textAlign = TextAlign.Center)
        }
    }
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
    composerMode: ComposerMode,
    onUpdateComposerMode: (ComposerMode) -> Unit,
    onApprovePlan: () -> Unit = {},
    onListProjectFiles: suspend (String) -> List<String>,
    onOpenModelSettings: () -> Unit,
    onSelectModel: (String, String) -> Unit,
    onImportAttachment: (ProjectEntity, Uri) -> Unit,
    onDecodeImage: suspend (Uri, String, String) -> Result<Pair<String, AgentImageInput>> = { _, _, _ ->
        Result.failure(UnsupportedOperationException("Image decoding unavailable"))
    },
    onImageError: (String) -> Unit = {},
    onCreateWorkspaceShortcut: (String) -> Unit,
    onStartTask: (projectId: String?, prompt: String, providerId: String, modelId: String, images: List<AgentImageInput>) -> Unit,
    onClose: () -> Unit,
    dataLoading: Boolean = false,
    dataError: String? = null,
    onRetryData: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val ext = LocalAirCodeColors.current
    val scope = rememberCoroutineScope()
    var prompt by rememberSaveable(initialPrompt) { mutableStateOf(initialPrompt) }
    var projectId by rememberSaveable(initialProjectId) { mutableStateOf(initialProjectId) }
    val selectedProject = projects.firstOrNull { it.id == projectId }
    val subtitle = "What would you like to work on?"
    var attachedLabel by rememberSaveable { mutableStateOf<String?>(null) }
    val attachedImages = remember { mutableStateListOf<Pair<String, AgentImageInput>>() }
    var projectFilePaths by remember(projectId) { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(selectedProject?.rootPath) {
        projectFilePaths = selectedProject?.rootPath?.let { root -> runCatching { onListProjectFiles(root) }.getOrDefault(emptyList()) }.orEmpty()
    }

    val documentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val project = selectedProject
        if (uri != null && project != null) {
            onImportAttachment(project, uri)
            attachedLabel = uri.lastPathSegment?.substringAfterLast('/') ?: "Attached file"
        }
    }
    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                onDecodeImage(uri, selectedProviderId, selectedModelId)
                    .onSuccess { attachedImages.add(it) }
                    .onFailure { onImageError(it.message ?: "Could not attach image") }
            }
        }
    }

    val projectOptions = remember(projects) {
        listOf(AirComposerProjectOption(null, "No project")) + projects.map { AirComposerProjectOption(it.id, it.name) }
    }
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
    val modelName = availableModels
        .firstOrNull { it.provider == selectedProviderId && it.id == selectedModelId }
        ?.name?.takeIf { it.isNotBlank() } ?: selectedModelId
    val credential = credentials[selectedProviderId]
    val hasCredential = credential != null && (credential.apiKey.isNotBlank() || (selectedProviderId == "openai-compatible" && credential.baseUrl.isNotBlank()))
    val modelConfigured = selectedModelId.isNotBlank() && hasCredential
    val canSubmit = (prompt.isNotBlank() || attachedImages.isNotEmpty()) && modelConfigured
    val hint = if (modelConfigured) "Describe a task…" else "Draft a task…"
    val composerModelLabel = when {
        !modelConfigured && modelOptions.isEmpty() -> "Configure model"
        !modelConfigured -> "Select model"
        modelName.isBlank() -> "No model"
        else -> modelName.substringAfterLast("/")
    }
    val mentionStart = prompt.lastIndexOf('@').takeIf { it >= 0 && (it == 0 || prompt[it - 1].isWhitespace()) }
    val mentionQuery = mentionStart?.let { prompt.substring(it + 1).takeWhile { ch -> !ch.isWhitespace() } }
    val suggestions = when {
        prompt.startsWith("/") && !prompt.contains(" ") -> listOf("/model", "/clear").filter { it.startsWith(prompt, true) }.map { AirComposerSuggestion(it, if (it == "/model") "Choose a model" else "Clear this prompt") }
        mentionStart != null && prompt.substring(mentionStart + 1).none { it.isWhitespace() } -> projectFilePaths.filter { it.contains(mentionQuery.orEmpty(), true) }.take(8).map { AirComposerSuggestion(it, "Project file") }
        else -> emptyList()
    }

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
            Box(
                Modifier.size(48.dp).clip(CircleShape)
                    .clickable(role = Role.Button, onClick = onClose)
                    .testTag("new_task_close_button"),
                contentAlignment = Alignment.Center
            ) {
                Box(Modifier.size(36.dp).clip(CircleShape).background(ext.fill), contentAlignment = Alignment.Center) {
                    AirIcon(Icons.Rounded.Close, "Close", modifier = Modifier.size(20.dp), tint = ext.text)
                }
            }
        }

        if (dataLoading) {
            Column(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                AirLoadingIndicator(
                    color = ext.accentBlue,
                    size = 24.dp,
                    strokeWidth = 2.dp
                )
                Spacer(Modifier.height(16.dp))
                AirText("Loading workspace and provider settings…", style = NewTaskTypography.bodyLarge, color = ext.textSecondary, textAlign = TextAlign.Center)
            }
        } else if (dataError != null) {
            Column(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                AirText("Could not load setup data", style = NewTaskTypography.titleMedium, color = ext.textPrimary, textAlign = TextAlign.Center)
                Spacer(Modifier.height(8.dp))
                AirText(dataError, style = NewTaskTypography.bodyLarge, color = ext.textSecondary, textAlign = TextAlign.Center)
                Spacer(Modifier.height(16.dp))
                AirButton(label = "Retry", onClick = onRetryData, style = AirButtonStyle.QUIET)
            }
        } else {
            BoxWithConstraints(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                AgentEntryHeader(
                    visible = maxHeight >= 160.dp,
                    subtitle = subtitle,
                    textColor = ext.textPrimary,
                    secondaryColor = ext.textSecondary
                )
            }
    
            AirComposer(
                value = prompt,
                onValueChange = { prompt = it },
                modelLabel = composerModelLabel,
                mode = composerMode,
                onModeChange = onUpdateComposerMode,
                onApprovePlan = onApprovePlan,
                onModelClick = onOpenModelSettings,
                onAction = { action ->
                    when (action) {
                        AirComposerAction.ATTACH_FILE -> if (selectedProject != null) documentPicker.launch(arrayOf("*/*"))
                        AirComposerAction.ATTACH_IMAGE -> imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        AirComposerAction.MENTION_FILE -> prompt += "@"
                        AirComposerAction.SLASH_COMMAND -> prompt = "/"
                    }
                },
                onSend = {
                    if (canSubmit) onStartTask(projectId, prompt, selectedProviderId, selectedModelId, attachedImages.map { it.second })
                    else if ((prompt.isNotBlank() || attachedImages.isNotEmpty()) && !modelConfigured) onOpenModelSettings()
                },
                onStop = {},
                placeholder = hint,
                attachmentLabels = listOfNotNull(attachedLabel) + attachedImages.map { "Image: ${it.first}" },
                onRemoveAttachment = { index ->
                    if (attachedLabel != null && index == 0) {
                        attachedLabel = null
                    } else {
                        val imageIdx = if (attachedLabel != null) index - 1 else index
                        if (imageIdx in attachedImages.indices) attachedImages.removeAt(imageIdx)
                    }
                },
                suggestions = suggestions,
                onSuggestionClick = { suggestion ->
                    when (suggestion.value) {
                        "/model" -> { prompt = ""; onOpenModelSettings() }
                        "/clear" -> prompt = ""
                        else -> {
                            val startIndex = mentionStart ?: return@AirComposer
                            val endIndex = startIndex + 1 + (mentionQuery?.length ?: 0)
                            prompt = prompt.substring(0, startIndex) + "@${suggestion.value} " + prompt.substring(endIndex)
                        }
                    }
                },
                projectLabel = selectedProject?.name ?: "No project",
                onProjectClick = {},
                projectOptions = projectOptions,
                selectedProjectId = projectId,
                onSelectProject = { projectId = it; attachedLabel = null },
                onCreateProject = { onCreateWorkspaceShortcut("create") },
                onCloneProject = { onCreateWorkspaceShortcut("clone") },
                modelOptions = modelOptions,
                selectedProviderId = selectedProviderId,
                selectedModelId = selectedModelId,
                onSelectModel = onSelectModel,
                onOpenModelSettings = onOpenModelSettings,
                autoFocus = true,
                modelNeedsSetup = !modelConfigured,
                modifier = Modifier.fillMaxWidth().widthIn(max = 600.dp).testTag("new_task_prompt_input")
            )
        }
    }


}
