package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.toggleable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Info
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.window.Dialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.security.AppSettings
import com.example.data.security.ApprovalPolicy
import com.example.data.security.ProviderCredential
import com.example.data.security.ThemeMode
import com.example.runtime.AgentModelInfo
import com.example.runtime.AgentRuntimeStatus
import com.example.runtime.ModelProvidersCatalog
import com.example.ui.components.AirButton
import com.example.ui.components.AirButtonStyle
import com.example.ui.components.AirIconButton
import com.example.ui.theme.CodeFontFamily
import com.example.ui.theme.LocalAirCodeColors


private object AirTypography {
    val titleLarge = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold)
    val titleMedium = TextStyle(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold)
    val bodyLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp)
    val bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp)
    val labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium)
    val labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium)
}

@Composable
private fun AirText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    color: Color = Color.Unspecified,
    fontFamily: androidx.compose.ui.text.font.FontFamily? = null,
    maxLines: Int = Int.MAX_VALUE
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = style.copy(
            color = if (color == Color.Unspecified) style.color else color,
            fontFamily = fontFamily ?: style.fontFamily
        ),
        maxLines = maxLines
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
private fun AirSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val ext = LocalAirCodeColors.current
    Box(
        modifier = Modifier
            .size(width = 52.dp, height = 48.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(width = 48.dp, height = 28.dp)
                .background(if (checked) ext.accentBlue else ext.subtleSurface, CircleShape)
                .border(1.dp, if (checked) ext.accentBlue else ext.hairlineBorder, CircleShape),
            contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
        ) {
            Box(
                Modifier
                    .padding(3.dp)
                    .size(22.dp)
                    .background(Color.White, CircleShape)
            )
        }
    }
}

@Composable
private fun AirChoiceChip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val ext = LocalAirCodeColors.current
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .background(if (selected) ext.accentBlueTint else ext.subtleSurface, RoundedCornerShape(14.dp))
            .border(1.dp, if (selected) ext.accentBlue.copy(alpha = 0.3f) else ext.hairlineBorder, RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        AirText(label, style = AirTypography.labelMedium, color = if (selected) ext.accentBlue else ext.textPrimary)
    }
}

@Composable
private fun CredentialField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String,
    modifier: Modifier = Modifier,
    secret: Boolean = false
) {
    val ext = LocalAirCodeColors.current
    Column(modifier = modifier) {
        AirText(label, style = AirTypography.labelSmall, color = ext.textSecondary)
        Spacer(Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .background(ext.insetSurface, RoundedCornerShape(12.dp))
                .border(1.dp, ext.hairlineBorder, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 12.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            if (value.isEmpty()) AirText(placeholder, color = ext.textSecondary)
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(fontSize = 14.sp, color = ext.textPrimary),
                cursorBrush = SolidColor(ext.accentBlue),
                visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun SettingsDialog(
    title: String,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val ext = LocalAirCodeColors.current
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .background(ext.raisedSurface, RoundedCornerShape(24.dp))
                .border(1.dp, ext.hairlineBorder, RoundedCornerShape(24.dp))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AirText(title, style = AirTypography.titleMedium, color = ext.textPrimary)
            content()
        }
    }
}

// Only categories with working controls are listed. Tools and Agents are not built yet.
private enum class Category(val title: String, val summary: String, val icon: ImageVector) {
    GENERAL("General", "Alerts and editor", Icons.Outlined.Tune),
    APPEARANCE("Appearance", "Theme", Icons.Outlined.Palette),
    MODELS("Models", "Providers, keys and default model", Icons.Outlined.Memory),
    PERMISSIONS("Permissions", "What the agent may do", Icons.Outlined.Shield),
    ADVANCED("Advanced", "Runtime and licences", Icons.Outlined.Info)
}

@Composable
fun SettingsScreen(
    settings: AppSettings,
    credentials: Map<String, ProviderCredential>,
    runtimeStatus: AgentRuntimeStatus,
    runtimeStatusMessage: String,
    runtimeNodeVersion: String?,
    availableModels: List<AgentModelInfo>,
    onUpdateTheme: (ThemeMode) -> Unit,
    onUpdateFontSize: (Int) -> Unit,
    onUpdateTabSize: (Int) -> Unit,
    onUpdateWordWrap: (Boolean) -> Unit,
    onUpdateLineNumbers: (Boolean) -> Unit,
    onUpdateNotifications: (Boolean) -> Unit,
    onUpdateApprovalPolicy: (ApprovalPolicy) -> Unit,
    onUpdateSelectedModel: (String, String) -> Unit,
    onSaveCredential: (ProviderCredential) -> Unit,
    onClearCredentials: () -> Unit,
    onInitializeAgentRuntime: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalAirCodeColors.current
    val context = LocalContext.current
    val backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher

    var category by rememberSaveable { mutableStateOf<Category?>(null) }
    var editingProviderId by remember { mutableStateOf<String?>(null) }
    var showLicenses by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }

    BackHandler(enabled = category != null) { category = null }

    val notificationPermission = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted -> onUpdateNotifications(granted) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ext.raisedSurface)
            .statusBarsPadding()
            .navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().widthIn(max = 600.dp).padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AirIconAirButton(onClick = { if (category != null) category = null else backDispatcher?.onBackPressed() }) {
                AirIcon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = ext.textPrimary)
            }
            AirText(
                category?.title ?: "Settings",
                style = AirTypography.titleLarge,
                color = ext.textPrimary
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            when (category) {
                null -> Category.entries.forEach { item ->
                    SettingRow(item.title, item.summary, icon = item.icon, onClick = { category = item }) {
                        AirIcon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = ext.textSecondary)
                    }
                }

                Category.GENERAL -> {
                    SettingRow("Agent alerts") {
                        AirSwitch(
                            checked = settings.notificationsEnabled,
                            onCheckedChange = { enable ->
                                if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    onUpdateNotifications(enable)
                                }
                            }
                        )
                    }
                    SettingRow("Editor font size", "${settings.editorFontSizeSp}sp") {
                        AirIconAirButton(
                            onClick = { onUpdateFontSize(settings.editorFontSizeSp - 1) },
                            enabled = settings.editorFontSizeSp > 10,
                            modifier = Modifier.testTag("settings_font_decrease")
                        ) { AirText("\u2212", style = AirTypography.titleMedium) }
                        AirIconAirButton(
                            onClick = { onUpdateFontSize(settings.editorFontSizeSp + 1) },
                            enabled = settings.editorFontSizeSp < 22,
                            modifier = Modifier.testTag("settings_font_increase")
                        ) { AirText("+", style = AirTypography.titleMedium) }
                    }
                    SettingRow("Tab size") {
                        listOf(2, 4, 8).forEach { size ->
                            AirChoiceChip(
                                selected = settings.editorTabSize == size,
                                onClick = { onUpdateTabSize(size) },
                                label = { AirText("$size") },
                                modifier = Modifier.padding(start = 8.dp)
                            )
                        }
                    }
                    SettingRow("Word wrap") {
                        AirSwitch(checked = settings.editorWordWrap, onCheckedChange = onUpdateWordWrap)
                    }
                    SettingRow("Line numbers") {
                        AirSwitch(checked = settings.editorLineNumbers, onCheckedChange = onUpdateLineNumbers)
                    }
                }

                Category.APPEARANCE -> ThemeMode.entries.forEach { mode ->
                    SettingRow(
                        mode.label,
                        modifier = Modifier.testTag("theme_${mode.name.lowercase()}"),
                        onClick = { onUpdateTheme(mode) }
                    ) { if (settings.themeMode == mode) Selected() }
                }

                Category.MODELS -> {
                    ModelProvidersCatalog.providers.forEach { provider ->
                        val credential = credentials[provider.id]
                        val configured = credential != null &&
                            (credential.apiKey.isNotBlank() || credential.baseUrl.isNotBlank())
                        val active = settings.selectedProviderId == provider.id
                        SettingRow(
                            provider.displayName,
                            (if (configured) "Key saved" else "Not configured") + if (active) " \u00b7 Active" else "",
                            icon = if (configured) Icons.Outlined.CheckCircle else Icons.Outlined.Key,
                            modifier = Modifier.testTag("provider_row_${provider.id}"),
                            onClick = { editingProviderId = provider.id }
                        ) {
                            AirAirButton(
                                onClick = {
                                    val model = credential?.customModelId?.takeIf { it.isNotBlank() }
                                        ?: provider.defaultModels.first()
                                    onUpdateSelectedModel(provider.id, model)
                                }
                            ) { AirText(if (active) "Active" else "Use") }
                        }
                    }

                    AirText(
                        "Default model",
                        style = AirTypography.titleMedium,
                        color = ext.textPrimary,
                        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp)
                    )
                    val provider = ModelProvidersCatalog.findProvider(settings.selectedProviderId)
                    val models = (
                        listOfNotNull(credentials[settings.selectedProviderId]?.customModelId?.takeIf { it.isNotBlank() }) +
                            availableModels.filter { it.provider == settings.selectedProviderId }.map { it.id } +
                            provider.defaultModels
                        ).distinct()
                    models.forEach { modelId ->
                        val name = availableModels
                            .firstOrNull { it.provider == settings.selectedProviderId && it.id == modelId }
                            ?.name?.takeIf { it.isNotBlank() } ?: modelId
                        SettingRow(name, onClick = { onUpdateSelectedModel(settings.selectedProviderId, modelId) }) {
                            if (settings.selectedModelId == modelId) Selected()
                        }
                    }

                    if (credentials.isNotEmpty()) {
                        AirAirButton(
                            onClick = { confirmClear = true },
                            modifier = Modifier.testTag("settings_clear_credentials_button")
                        ) { AirText("Clear all stored API keys", color = ext.statusDanger) }
                    }
                }

                Category.PERMISSIONS -> ApprovalPolicy.entries.forEach { policy ->
                    SettingRow(policy.label, policy.description, onClick = { onUpdateApprovalPolicy(policy) }) {
                        if (settings.approvalPolicy == policy) Selected()
                    }
                }

                Category.ADVANCED -> {
                    SettingRow(
                        "Air Code Runtime",
                        runtimeStatusMessage + (runtimeNodeVersion?.let { " \u00b7 $it" } ?: "")
                    ) {
                        AirAirButton(
                            onClick = onInitializeAgentRuntime,
                            enabled = runtimeStatus != AgentRuntimeStatus.EXTRACTING_ASSETS &&
                                runtimeStatus != AgentRuntimeStatus.STARTING_NODE &&
                                runtimeStatus != AgentRuntimeStatus.CONNECTING_IPC,
                            modifier = Modifier.testTag("settings_boot_runtime_button")
                        ) {
                            AirText(
                                when (runtimeStatus) {
                                    AgentRuntimeStatus.READY -> "Sync"
                                    AgentRuntimeStatus.ERROR -> "Retry"
                                    else -> "Initialize"
                                }
                            )
                        }
                    }
                    SettingRow(
                        "Open-source licences",
                        modifier = Modifier.testTag("settings_about_button"),
                        onClick = { showLicenses = true }
                    ) {
                        AirIcon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = ext.textSecondary)
                    }
                }
            }
        }
    }

    editingProviderId?.let { providerId ->
        val provider = ModelProvidersCatalog.findProvider(providerId)
        val existing = credentials[providerId]
        var apiKey by remember(providerId) { mutableStateOf(existing?.apiKey ?: "") }
        var baseUrl by remember(providerId) { mutableStateOf(existing?.baseUrl ?: "") }
        var customModel by remember(providerId) { mutableStateOf(existing?.customModelId ?: "") }

        AlertDialog(
            onDismissRequest = { editingProviderId = null },
            title = { AirText("${provider.displayName} credentials") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    AirText(
                        "Encrypted with AndroidKeyStore. Never stored in plain text.",
                        style = AirTypography.bodySmall,
                        color = ext.textSecondary
                    )
                    CredentialField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        label = { AirText("API key") },
                        placeholder = { AirText(provider.keyHint) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("credential_api_key_input")
                    )
                    if (provider.supportsCustomBaseUrl) {
                        CredentialField(
                            value = baseUrl,
                            onValueChange = { baseUrl = it },
                            label = { AirText("Base URL") },
                            placeholder = { AirText("http://127.0.0.1:11434/v1") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        CredentialField(
                            value = customModel,
                            onValueChange = { customModel = it },
                            label = { AirText("Model ID") },
                            placeholder = { AirText("qwen2.5-coder:14b") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                AirButton(
                    onClick = {
                        onSaveCredential(
                            ProviderCredential(
                                providerId = providerId,
                                apiKey = apiKey.trim(),
                                baseUrl = baseUrl.trim(),
                                customModelId = customModel.trim()
                            )
                        )
                        onUpdateSelectedModel(
                            providerId,
                            customModel.trim().ifBlank { provider.defaultModels.first() }
                        )
                        editingProviderId = null
                    },
                    modifier = Modifier.testTag("credential_save_button")
                ) { AirText("Save") }
            },
            dismissButton = {
                AirAirButton(onClick = { editingProviderId = null }) { AirText("Cancel") }
            }
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { AirText("Clear stored API keys?") },
            text = { AirText("This removes every saved provider key from this device.") },
            confirmButton = {
                AirAirButton(
                    onClick = {
                        onClearCredentials()
                        confirmClear = false
                    },
                    modifier = Modifier.testTag("confirm_clear_credentials_button")
                ) { AirText("Clear keys", color = ext.statusDanger) }
            },
            dismissButton = {
                AirAirButton(onClick = { confirmClear = false }) { AirText("Cancel") }
            }
        )
    }

    if (showLicenses) {
        val licenseText = remember {
            runCatching {
                context.resources.openRawResource(R.raw.third_party_agent_license)
                    .bufferedReader().use { it.readAirText() }
            }.getOrDefault("MIT License \u2014 Copyright (c) 2026 Earendil Inc. (badlogic/pi-mono)")
        }
        AlertDialog(
            onDismissRequest = { showLicenses = false },
            title = { AirText("Open-source licences") },
            text = {
                AirText(
                    licenseText,
                    fontFamily = CodeFontFamily,
                    style = AirTypography.labelSmall,
                    modifier = Modifier.verticalScroll(rememberScrollState())
                )
            },
            confirmButton = {
                AirAirButton(onClick = { showLicenses = false }) { AirText("Close") }
            }
        )
    }
}

@Composable
private fun Selected() {
    AirIcon(Icons.Outlined.CheckCircle, "Selected", tint = LocalAirCodeColors.current.accentBlue)
}

@Composable
private fun SettingRow(
    title: String,
    summary: String? = null,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    onClick: (() -> Unit)? = null,
    trailing: @Composable () -> Unit = {}
) {
    val ext = LocalAirCodeColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = 56.dp)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            AirIcon(icon, null, tint = ext.textSecondary)
            Spacer(Modifier.width(16.dp))
        }
        Column(Modifier.weight(1f)) {
            AirText(title, style = AirTypography.bodyLarge, color = ext.textPrimary)
            if (!summary.isNullOrBlank()) {
                AirText(summary, style = AirTypography.bodySmall, color = ext.textSecondary)
            }
        }
        trailing()
    }
}
