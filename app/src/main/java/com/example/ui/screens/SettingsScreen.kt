package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.security.AppSettings
import com.example.data.security.ApprovalPolicy
import com.example.data.security.ProviderCredential
import com.example.data.security.ThemeMode
import com.example.runtime.AgentModelInfo
import com.example.runtime.AgentRuntimeStatus
import com.example.runtime.ModelProvidersCatalog
import com.example.ui.theme.CodeFontFamily
import com.example.ui.theme.LocalAirCodeColors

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
            .background(MaterialTheme.colorScheme.surface)
            .statusBarsPadding()
            .navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().widthIn(max = 600.dp).padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { if (category != null) category = null else backDispatcher?.onBackPressed() }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = ext.textPrimary)
            }
            Text(
                category?.title ?: "Settings",
                style = MaterialTheme.typography.titleLarge,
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
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = ext.textSecondary)
                    }
                }

                Category.GENERAL -> {
                    SettingRow("Agent alerts") {
                        Switch(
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
                        IconButton(
                            onClick = { onUpdateFontSize(settings.editorFontSizeSp - 1) },
                            enabled = settings.editorFontSizeSp > 10,
                            modifier = Modifier.testTag("settings_font_decrease")
                        ) { Text("\u2212", style = MaterialTheme.typography.titleMedium) }
                        IconButton(
                            onClick = { onUpdateFontSize(settings.editorFontSizeSp + 1) },
                            enabled = settings.editorFontSizeSp < 22,
                            modifier = Modifier.testTag("settings_font_increase")
                        ) { Text("+", style = MaterialTheme.typography.titleMedium) }
                    }
                    SettingRow("Tab size") {
                        listOf(2, 4, 8).forEach { size ->
                            FilterChip(
                                selected = settings.editorTabSize == size,
                                onClick = { onUpdateTabSize(size) },
                                label = { Text("$size") },
                                modifier = Modifier.padding(start = 8.dp)
                            )
                        }
                    }
                    SettingRow("Word wrap") {
                        Switch(checked = settings.editorWordWrap, onCheckedChange = onUpdateWordWrap)
                    }
                    SettingRow("Line numbers") {
                        Switch(checked = settings.editorLineNumbers, onCheckedChange = onUpdateLineNumbers)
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
                            TextButton(
                                onClick = {
                                    val model = credential?.customModelId?.takeIf { it.isNotBlank() }
                                        ?: provider.defaultModels.first()
                                    onUpdateSelectedModel(provider.id, model)
                                }
                            ) { Text(if (active) "Active" else "Use") }
                        }
                    }

                    Text(
                        "Default model",
                        style = MaterialTheme.typography.titleMedium,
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
                        TextButton(
                            onClick = { confirmClear = true },
                            modifier = Modifier.testTag("settings_clear_credentials_button")
                        ) { Text("Clear all stored API keys", color = ext.statusDanger) }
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
                        OutlinedButton(
                            onClick = onInitializeAgentRuntime,
                            enabled = runtimeStatus != AgentRuntimeStatus.EXTRACTING_ASSETS &&
                                runtimeStatus != AgentRuntimeStatus.STARTING_NODE &&
                                runtimeStatus != AgentRuntimeStatus.CONNECTING_IPC,
                            modifier = Modifier.testTag("settings_boot_runtime_button")
                        ) {
                            Text(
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
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = ext.textSecondary)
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
            title = { Text("${provider.displayName} credentials") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "Encrypted with AndroidKeyStore. Never stored in plain text.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.textSecondary
                    )
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        label = { Text("API key") },
                        placeholder = { Text(provider.keyHint) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("credential_api_key_input")
                    )
                    if (provider.supportsCustomBaseUrl) {
                        OutlinedTextField(
                            value = baseUrl,
                            onValueChange = { baseUrl = it },
                            label = { Text("Base URL") },
                            placeholder = { Text("http://127.0.0.1:11434/v1") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = customModel,
                            onValueChange = { customModel = it },
                            label = { Text("Model ID") },
                            placeholder = { Text("qwen2.5-coder:14b") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                Button(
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
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingProviderId = null }) { Text("Cancel") }
            }
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear stored API keys?") },
            text = { Text("This removes every saved provider key from this device.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onClearCredentials()
                        confirmClear = false
                    },
                    modifier = Modifier.testTag("confirm_clear_credentials_button")
                ) { Text("Clear keys", color = ext.statusDanger) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("Cancel") }
            }
        )
    }

    if (showLicenses) {
        val licenseText = remember {
            runCatching {
                context.resources.openRawResource(R.raw.third_party_agent_license)
                    .bufferedReader().use { it.readText() }
            }.getOrDefault("MIT License \u2014 Copyright (c) 2026 Earendil Inc. (badlogic/pi-mono)")
        }
        AlertDialog(
            onDismissRequest = { showLicenses = false },
            title = { Text("Open-source licences") },
            text = {
                Text(
                    licenseText,
                    fontFamily = CodeFontFamily,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.verticalScroll(rememberScrollState())
                )
            },
            confirmButton = {
                TextButton(onClick = { showLicenses = false }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun Selected() {
    Icon(Icons.Outlined.CheckCircle, "Selected", tint = LocalAirCodeColors.current.accentBlue)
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
            Icon(icon, null, tint = ext.textSecondary)
            Spacer(Modifier.width(16.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = ext.textPrimary)
            if (!summary.isNullOrBlank()) {
                Text(summary, style = MaterialTheme.typography.bodySmall, color = ext.textSecondary)
            }
        }
        trailing()
    }
}
