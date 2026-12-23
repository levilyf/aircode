package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.example.runtime.ModelProvidersCatalog
import com.example.runtime.AgentRuntimeStatus
import com.example.ui.theme.CodeFontFamily
import com.example.ui.theme.LocalAirCodeColors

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

    var showCredentialProviderId by remember { mutableStateOf<String?>(null) }
    var showModelPicker by remember { mutableStateOf(false) }
    var showApprovalDialog by remember { mutableStateOf(false) }
    var showLicenseDialog by remember { mutableStateOf(false) }
    var showClearCredentialsDialog by remember { mutableStateOf(false) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onUpdateNotifications(granted)
    }

    val runtimeStatusColor = when (runtimeStatus) {
        AgentRuntimeStatus.READY -> ext.statusSuccess
        AgentRuntimeStatus.ERROR -> ext.statusDanger
        AgentRuntimeStatus.EXTRACTING_ASSETS,
        AgentRuntimeStatus.STARTING_NODE,
        AgentRuntimeStatus.CONNECTING_IPC -> ext.accentBlue
        AgentRuntimeStatus.NOT_STARTED -> ext.textSecondary
    }

    val selectedProvider = remember(settings.selectedProviderId) {
        ModelProvidersCatalog.findProvider(settings.selectedProviderId)
    }

    val providerModels = remember(settings.selectedProviderId, availableModels, credentials) {
        val dynamic = availableModels.filter { it.provider == settings.selectedProviderId }.map { it.id }
        val custom = credentials[settings.selectedProviderId]?.customModelId?.takeIf { it.isNotBlank() }
        (listOfNotNull(custom) + dynamic + selectedProvider.defaultModels).distinct()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        Text(
            text = "Settings",
            style = MaterialTheme.typography.headlineMedium,
            color = ext.textPrimary,
            modifier = Modifier
                .widthIn(max = 960.dp)
                .align(Alignment.CenterHorizontally)
                .padding(horizontal = 20.dp, vertical = 14.dp)
        )

        LazyColumn(
            modifier = Modifier.weight(1f).widthIn(max = 960.dp).align(Alignment.CenterHorizontally),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Appearance
            item(key = "sec_appearance") {
                SettingsGroupCard(title = "Appearance", icon = Icons.Outlined.Palette) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.themeMode == mode,
                                onClick = { onUpdateTheme(mode) },
                                label = { Text(mode.label) },
                                modifier = Modifier.testTag("theme_${mode.name.lowercase()}")
                            )
                        }
                    }
                }
            }

            // Editor
            item(key = "sec_editor") {
                SettingsGroupCard(title = "Editor", icon = Icons.Outlined.Tune) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Font Size", style = MaterialTheme.typography.bodyMedium, color = ext.textPrimary, modifier = Modifier.weight(1f))
                        IconButton(
                            onClick = { onUpdateFontSize(settings.editorFontSizeSp - 1) },
                            enabled = settings.editorFontSizeSp > 10,
                            modifier = Modifier.testTag("settings_font_decrease")
                        ) {
                            Text("−", style = MaterialTheme.typography.titleMedium)
                        }
                        Text("${settings.editorFontSizeSp}sp", fontFamily = CodeFontFamily, color = ext.textPrimary)
                        IconButton(
                            onClick = { onUpdateFontSize(settings.editorFontSizeSp + 1) },
                            enabled = settings.editorFontSizeSp < 22,
                            modifier = Modifier.testTag("settings_font_increase")
                        ) {
                            Text("+", style = MaterialTheme.typography.titleMedium)
                        }
                    }
                    HorizontalDivider(thickness = 0.6.dp, color = ext.hairlineBorder)
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Tab Size", style = MaterialTheme.typography.bodyMedium, color = ext.textPrimary, modifier = Modifier.weight(1f))
                        listOf(2, 4, 8).forEach { tab ->
                            FilterChip(
                                selected = settings.editorTabSize == tab,
                                onClick = { onUpdateTabSize(tab) },
                                label = { Text("$tab") },
                                modifier = Modifier.padding(start = 6.dp)
                            )
                        }
                    }
                    HorizontalDivider(thickness = 0.6.dp, color = ext.hairlineBorder)
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Word Wrap", style = MaterialTheme.typography.bodyMedium, color = ext.textPrimary, modifier = Modifier.weight(1f))
                        Switch(checked = settings.editorWordWrap, onCheckedChange = onUpdateWordWrap)
                    }
                    HorizontalDivider(thickness = 0.6.dp, color = ext.hairlineBorder)
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Line Numbers", style = MaterialTheme.typography.bodyMedium, color = ext.textPrimary, modifier = Modifier.weight(1f))
                        Switch(checked = settings.editorLineNumbers, onCheckedChange = onUpdateLineNumbers)
                    }
                }
            }

            // AI & Runtime
            item(key = "sec_ai") {
                SettingsGroupCard(title = "AI & Runtime", icon = Icons.Outlined.Memory) {
                    // Runtime Status Row
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Air Code Runtime",
                                style = MaterialTheme.typography.titleMedium,
                                color = ext.textPrimary
                            )
                            Text(
                                text = runtimeStatusMessage + (runtimeNodeVersion?.let { " · $it" } ?: ""),
                                style = MaterialTheme.typography.bodySmall,
                                color = runtimeStatusColor
                            )
                        }
                        OutlinedButton(
                            onClick = onInitializeAgentRuntime,
                            enabled = runtimeStatus != AgentRuntimeStatus.EXTRACTING_ASSETS &&
                                runtimeStatus != AgentRuntimeStatus.STARTING_NODE &&
                                runtimeStatus != AgentRuntimeStatus.CONNECTING_IPC,
                            shape = RoundedCornerShape(14.dp),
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

                    HorizontalDivider(thickness = 0.6.dp, color = ext.hairlineBorder)

                    // Active Model Selection
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showModelPicker = true }
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Active Model", style = MaterialTheme.typography.bodyMedium, color = ext.textPrimary)
                                Text(
                                    text = "${selectedProvider.displayName} · ${settings.selectedModelId}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ext.accentBlue
                                )
                            }
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = ext.textSecondary)
                        }
                        DropdownMenu(expanded = showModelPicker, onDismissRequest = { showModelPicker = false }) {
                            providerModels.forEach { modelId ->
                                DropdownMenuItem(
                                    text = { Text(modelId) },
                                    onClick = {
                                        onUpdateSelectedModel(settings.selectedProviderId, modelId)
                                        showModelPicker = false
                                    }
                                )
                            }
                        }
                    }

                    HorizontalDivider(thickness = 0.6.dp, color = ext.hairlineBorder)

                    Text(
                        text = "Model Providers (Android Keystore Vault)",
                        style = MaterialTheme.typography.labelMedium,
                        color = ext.textSecondary,
                        modifier = Modifier.padding(top = 12.dp, bottom = 6.dp)
                    )

                    ModelProvidersCatalog.providers.forEach { provider ->
                        val cred = credentials[provider.id]
                        val isConfigured = cred != null && (cred.apiKey.isNotBlank() || cred.baseUrl.isNotBlank())
                        val isSelected = settings.selectedProviderId == provider.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showCredentialProviderId = provider.id }
                                .padding(vertical = 10.dp)
                                .testTag("provider_row_${provider.id}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isConfigured) Icons.Outlined.CheckCircle else Icons.Outlined.Key,
                                contentDescription = null,
                                tint = if (isConfigured) ext.statusSuccess else ext.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = provider.displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = ext.textPrimary
                                )
                                Text(
                                    text = buildString {
                                        append(if (isConfigured) "Key stored in Keystore" else "Not configured")
                                        if (isSelected) append(" · Active")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ext.textSecondary
                                )
                            }
                            TextButton(
                                onClick = {
                                    val defaultModel = credentials[provider.id]?.customModelId?.takeIf { it.isNotBlank() }
                                        ?: provider.defaultModels.first()
                                    onUpdateSelectedModel(provider.id, defaultModel)
                                }
                            ) {
                                Text(if (isSelected) "Active" else "Use")
                            }
                        }
                        HorizontalDivider(thickness = 0.5.dp, color = ext.hairlineBorder)
                    }

                    if (credentials.isNotEmpty()) {
                        TextButton(
                            onClick = { showClearCredentialsDialog = true },
                            modifier = Modifier.padding(top = 6.dp).testTag("settings_clear_credentials_button")
                        ) {
                            Text("Clear all stored API keys", color = ext.statusDanger)
                        }
                    }
                }
            }

            // General & Security
            item(key = "sec_general") {
                SettingsGroupCard(title = "General & Security", icon = Icons.Outlined.Shield) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showApprovalDialog = true }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Approval Policy", style = MaterialTheme.typography.bodyMedium, color = ext.textPrimary)
                            Text(settings.approvalPolicy.label, style = MaterialTheme.typography.bodySmall, color = ext.textSecondary)
                        }
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = ext.textSecondary)
                    }

                    HorizontalDivider(thickness = 0.6.dp, color = ext.hairlineBorder)

                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.Notifications, contentDescription = null, tint = ext.textSecondary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Agent Alerts", style = MaterialTheme.typography.bodyMedium, color = ext.textPrimary, modifier = Modifier.weight(1f))
                        Switch(
                            checked = settings.notificationsEnabled,
                            onCheckedChange = { enable ->
                                if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    onUpdateNotifications(enable)
                                }
                            }
                        )
                    }

                    HorizontalDivider(thickness = 0.6.dp, color = ext.hairlineBorder)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showLicenseDialog = true }
                            .padding(vertical = 12.dp)
                            .testTag("settings_about_button"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.Info, contentDescription = null, tint = ext.textSecondary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("About Air Code & Open Source Licenses", style = MaterialTheme.typography.bodyMedium, color = ext.textPrimary)
                            Text("v1.0 · On-device agent runtime", style = MaterialTheme.typography.bodySmall, color = ext.textSecondary)
                        }
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = ext.textSecondary)
                    }
                }
            }
        }
    }

    // Credential Editor Dialog
    val editingProviderId = showCredentialProviderId
    if (editingProviderId != null) {
        val desc = ModelProvidersCatalog.findProvider(editingProviderId)
        val existing = credentials[editingProviderId]
        var apiKey by remember(editingProviderId) { mutableStateOf(existing?.apiKey ?: "") }
        var baseUrl by remember(editingProviderId) { mutableStateOf(existing?.baseUrl ?: "") }
        var customModel by remember(editingProviderId) { mutableStateOf(existing?.customModelId ?: "") }

        AlertDialog(
            onDismissRequest = { showCredentialProviderId = null },
            title = { Text("${desc.displayName} Credentials") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Encrypted with AndroidKeyStore AES-256-GCM. Never stored in plaintext.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.textSecondary
                    )
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        label = { Text("API Key") },
                        placeholder = { Text(desc.keyHint) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("credential_api_key_input")
                    )
                    if (desc.supportsCustomBaseUrl) {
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
                                providerId = editingProviderId,
                                apiKey = apiKey.trim(),
                                baseUrl = baseUrl.trim(),
                                customModelId = customModel.trim()
                            )
                        )
                        onUpdateSelectedModel(
                            editingProviderId,
                            customModel.trim().ifBlank { desc.defaultModels.first() }
                        )
                        showCredentialProviderId = null
                    },
                    modifier = Modifier.testTag("credential_save_button")
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showCredentialProviderId = null }) { Text("Cancel") }
            }
        )
    }

    if (showApprovalDialog) {
        AlertDialog(
            onDismissRequest = { showApprovalDialog = false },
            title = { Text("Tool Approval Policy") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ApprovalPolicy.entries.forEach { policy ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onUpdateApprovalPolicy(policy)
                                    showApprovalDialog = false
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(policy.label, style = MaterialTheme.typography.titleMedium, color = ext.textPrimary)
                                Text(policy.description, style = MaterialTheme.typography.bodySmall, color = ext.textSecondary)
                            }
                            if (settings.approvalPolicy == policy) {
                                Icon(Icons.Outlined.CheckCircle, contentDescription = "Selected", tint = ext.accentBlue)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showApprovalDialog = false }) { Text("Close") }
            }
        )
    }

    if (showClearCredentialsDialog) {
        AlertDialog(
            onDismissRequest = { showClearCredentialsDialog = false },
            title = { Text("Clear stored API keys?") },
            text = {
                Text("This removes every saved provider credential from this device. You will need to enter the keys again before using those providers.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onClearCredentials()
                        showClearCredentialsDialog = false
                    },
                    modifier = Modifier.testTag("confirm_clear_credentials_button")
                ) {
                    Text("Clear keys", color = ext.statusDanger)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearCredentialsDialog = false }) { Text("Cancel") }
            }
        )
    }
    if (showLicenseDialog) {
        val licenseText = remember {
            runCatching {
                context.resources.openRawResource(R.raw.third_party_agent_license).bufferedReader().use { it.readText() }
            }.getOrDefault("MIT License — Copyright (c) 2026 Earendil Inc. (badlogic/pi-mono)")
        }
        AlertDialog(
            onDismissRequest = { showLicenseDialog = false },
            title = { Text("Open-source licenses") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        text = "Air Code includes third-party open-source components. Their applicable license notices are provided below.\n",
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.textSecondary
                    )
                    Text(
                        text = licenseText,
                        fontFamily = CodeFontFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.textPrimary
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showLicenseDialog = false }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun SettingsGroupCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable () -> Unit
) {
    val ext = LocalAirCodeColors.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(bottom = 8.dp)
        ) {
            Icon(icon, contentDescription = null, tint = ext.textSecondary, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(title, style = MaterialTheme.typography.labelMedium, color = ext.textSecondary)
        }
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(0.75.dp, ext.hairlineBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                content()
            }
        }
    }
}
