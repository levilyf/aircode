package com.example.ui.screens

import com.example.ui.components.AirText
import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Info
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.security.AppSettings
import com.example.data.security.ApprovalPolicy
import com.example.data.security.ProviderCredential
import com.example.data.security.ThemeMode
import com.example.runtime.AgentModelInfo
import com.example.runtime.AgentRuntimeStatus
import com.example.runtime.ModelProvidersCatalog
import com.example.runtime.PiCompactionSettings
import com.example.runtime.PiRuntimeDiagnostics
import com.example.ui.components.AirButton
import com.example.ui.components.AirButtonStyle
import com.example.ui.components.AirIconButton
import com.example.ui.components.AirSurface
import com.example.ui.components.rememberReducedMotion
import com.example.ui.theme.CodeFontFamily
import com.example.ui.theme.LocalAirCodeColors


private object SettingsTypography {
    val titleLarge = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold)
    val titleMedium = TextStyle(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold)
    val bodyLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp)
    val bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp)
    val labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium)
    val labelSmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium)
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

private val SettingsMotionEasing = CubicBezierEasing(0.2f, 0.9f, 0.3f, 1f)

@Composable
private fun AirSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val ext = LocalAirCodeColors.current
    val reducedMotion = rememberReducedMotion()
    val trackColor by animateColorAsState(
        targetValue = if (checked) ext.accentBlue else ext.subtleSurface,
        animationSpec = if (reducedMotion) snap() else tween(180, easing = SettingsMotionEasing),
        label = "air-switch-track"
    )
    val borderColor by animateColorAsState(
        targetValue = if (checked) ext.accentBlue else ext.hairlineBorder,
        animationSpec = if (reducedMotion) snap() else tween(180, easing = SettingsMotionEasing),
        label = "air-switch-border"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 20.dp else 0.dp,
        animationSpec = if (reducedMotion) snap() else tween(180, easing = SettingsMotionEasing),
        label = "air-switch-thumb"
    )
    Box(
        modifier = Modifier
            .size(width = 52.dp, height = 48.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(width = 48.dp, height = 28.dp)
                .background(trackColor, CircleShape)
                .border(1.dp, borderColor, CircleShape)
                .padding(3.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                Modifier
                    .offset(x = thumbOffset)
                    .size(22.dp)
                    .background(Color.White, CircleShape)
            )
        }
    }
}

@Composable
private fun AirChoiceChip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val ext = LocalAirCodeColors.current
    val reducedMotion = rememberReducedMotion()
    val bgColor by animateColorAsState(
        targetValue = if (selected) ext.accentBlueTint else ext.subtleSurface,
        animationSpec = if (reducedMotion) snap() else tween(170, easing = SettingsMotionEasing),
        label = "air-choice-bg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) ext.accentBlue.copy(alpha = 0.3f) else ext.hairlineBorder,
        animationSpec = if (reducedMotion) snap() else tween(170, easing = SettingsMotionEasing),
        label = "air-choice-border"
    )
    val labelColor by animateColorAsState(
        targetValue = if (selected) ext.accentBlue else ext.textPrimary,
        animationSpec = if (reducedMotion) snap() else tween(170, easing = SettingsMotionEasing),
        label = "air-choice-text"
    )
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bgColor, RoundedCornerShape(14.dp))
            .border(1.dp, borderColor, RoundedCornerShape(14.dp))
            .semantics { this.selected = selected }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        AirText(label, style = SettingsTypography.labelMedium, color = labelColor)
    }
}

@Composable
private fun CredentialField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String,
    modifier: Modifier = Modifier,
    secret: Boolean = false,
    singleLine: Boolean = true,
    maxLines: Int = 1
) {
    val ext = LocalAirCodeColors.current
    Column(modifier = modifier) {
        AirText(label, style = SettingsTypography.labelSmall, color = ext.textSecondary)
        Spacer(Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .background(ext.insetSurface, RoundedCornerShape(12.dp))
                .border(1.dp, ext.hairlineBorder, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 12.dp),
            contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart
        ) {
            if (value.isEmpty()) AirText(placeholder, color = ext.textSecondary)
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = singleLine,
                maxLines = maxLines,
                textStyle = TextStyle(fontSize = 14.sp, color = ext.textPrimary),
                cursorBrush = SolidColor(ext.accentBlue),
                visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

private fun parseCustomHeadersInput(raw: String): Map<String, String> =
    raw.lineSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() && ':' in it }
        .mapNotNull { line ->
            val idx = line.indexOf(':')
            val key = line.substring(0, idx).trim()
            val value = line.substring(idx + 1).trim()
            if (key.isNotEmpty()) key to value else null
        }
        .toMap()

private fun formatCustomHeadersInput(headers: Map<String, String>): String =
    headers.entries.joinToString("\n") { "${it.key}: ${it.value}" }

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
            AirText(title, style = SettingsTypography.titleMedium, color = ext.textPrimary)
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
    onRemoveCredential: (String) -> Unit,
    onTestConnection: (ProviderCredential, (Result<List<String>>) -> Unit) -> Unit,
    onInitializeAgentRuntime: () -> Unit,
    onOpenMarketplace: () -> Unit = {},
    marketplaceSummary: String = "MCP servers and agent skills",
    credentialsError: String? = null,
    onRetryCredentials: () -> Unit = {},
    onResetCredentials: () -> Unit = {},
    piDiagnostics: PiRuntimeDiagnostics? = null,
    diagnosticsLoading: Boolean = false,
    compactionSettings: PiCompactionSettings? = null,
    onStopAgentRuntime: () -> Unit = {},
    onRefreshDiagnostics: () -> Unit = {},
    onRefreshCompactionSettings: () -> Unit = {},
    onUpdateCompactionSettings: (PiCompactionSettings) -> Unit = {},
    onSetExtensionEnabled: (String, Boolean) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val ext = LocalAirCodeColors.current
    val context = LocalContext.current
    val reducedMotion = rememberReducedMotion()
    val backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher

    var category by rememberSaveable { mutableStateOf<Category?>(null) }
    var editingProviderId by remember { mutableStateOf<String?>(null) }
    var showLicenses by remember { mutableStateOf(false) }
    var showProviderPicker by remember { mutableStateOf(false) }
    var providerQuery by rememberSaveable { mutableStateOf("") }

    BackHandler(enabled = category != null) { category = null }

    val notificationPermission = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted -> onUpdateNotifications(granted) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ext.canvas)
            .statusBarsPadding()
            .navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().widthIn(max = 600.dp).padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AirIconButton(contentDescription = "Back", onClick = { if (category != null) category = null else backDispatcher?.onBackPressed() }) {
                AirIcon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = ext.textPrimary)
            }
            AnimatedContent(
                targetState = category,
                modifier = Modifier.weight(1f),
                transitionSpec = {
                    if (reducedMotion) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else {
                        val forward = initialState == null && targetState != null
                        val enter = fadeIn(tween(190, easing = SettingsMotionEasing)) +
                            slideInHorizontally(tween(190, easing = SettingsMotionEasing)) { if (forward) it / 6 else -it / 6 }
                        val exit = fadeOut(tween(130)) +
                            slideOutHorizontally(tween(160, easing = SettingsMotionEasing)) { if (forward) -it / 6 else it / 6 }
                        (enter togetherWith exit).using(SizeTransform(clip = false))
                    }
                },
                label = "settings-header-title"
            ) { activeCategory ->
                AirText(
                    activeCategory?.title ?: "Settings",
                    style = SettingsTypography.titleLarge,
                    color = ext.textPrimary
                )
            }
        }

        AnimatedContent(
            targetState = category,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .widthIn(max = 600.dp),
            transitionSpec = {
                if (reducedMotion) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    val forward = initialState == null && targetState != null
                    val back = initialState != null && targetState == null
                    val enter = fadeIn(tween(220, easing = SettingsMotionEasing)) +
                        slideInHorizontally(tween(220, easing = SettingsMotionEasing)) { width ->
                            when {
                                forward -> (width * 0.22f).toInt()
                                back -> -(width * 0.14f).toInt()
                                else -> (width * 0.12f).toInt()
                            }
                        }
                    val exit = fadeOut(tween(160)) +
                        slideOutHorizontally(tween(200, easing = SettingsMotionEasing)) { width ->
                            when {
                                forward -> -(width * 0.14f).toInt()
                                back -> (width * 0.22f).toInt()
                                else -> -(width * 0.12f).toInt()
                            }
                        }
                    (enter togetherWith exit).using(SizeTransform(clip = true))
                }
            },
            label = "settings-category"
        ) { activeCategory ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                when (activeCategory) {
                    null -> {
                        credentialsError?.let { errMsg ->
                            AirSurface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 12.dp)
                                    .testTag("settings_root_credentials_error_banner")
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        AirIcon(Icons.Outlined.ErrorOutline, null, tint = ext.statusDanger, modifier = Modifier.size(18.dp))
                                        AirText("Encrypted API Keys Locked", style = SettingsTypography.bodyLarge, color = ext.statusDanger)
                                    }
                                    AirText(errMsg, style = SettingsTypography.bodySmall, color = ext.textPrimary)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        AirButton(
                                            label = "Retry Decrypt",
                                            onClick = onRetryCredentials,
                                            style = AirButtonStyle.QUIET,
                                            modifier = Modifier.weight(1f)
                                        )
                                        AirButton(
                                            label = "Reset Key Vault",
                                            onClick = onResetCredentials,
                                            style = AirButtonStyle.DANGER,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                        Category.entries.forEach { item ->
                        val currentValue = when (item) {
                            Category.GENERAL -> "Alerts ${if (settings.notificationsEnabled) "on" else "off"} · Font ${settings.editorFontSizeSp}sp · Tabs ${settings.editorTabSize}"
                            Category.APPEARANCE -> "Theme: ${settings.themeMode.label}"
                            Category.MODELS -> {
                                if (credentialsError != null) {
                                    "Decryption error — saved keys locked"
                                } else {
                                    val provider = ModelProvidersCatalog.findProvider(settings.selectedProviderId)
                                    val model = availableModels.firstOrNull { it.provider == settings.selectedProviderId && it.id == settings.selectedModelId }?.name ?: settings.selectedModelId
                                    "${provider.displayName} · $model"
                                }
                            }
                            Category.PERMISSIONS -> settings.approvalPolicy.label
                            Category.ADVANCED -> runtimeStatusMessage
                        }
                        SettingRow(item.title, currentValue, icon = item.icon, onClick = { category = item }) {
                            AirIcon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = ext.textSecondary)
                        }
                        if (item == Category.MODELS) {
                            SettingRow(
                                title = "MCP & Skills",
                                summary = marketplaceSummary,
                                icon = Icons.Outlined.Extension,
                                modifier = Modifier.testTag("settings_marketplace_row"),
                                onClick = onOpenMarketplace
                            ) {
                                AirIcon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = ext.textSecondary)
                            }
                        }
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
                            AirIconButton(
                                contentDescription = "Decrease editor font size",
                                onClick = { onUpdateFontSize(settings.editorFontSizeSp - 1) },
                                enabled = settings.editorFontSizeSp > 10,
                                modifier = Modifier.testTag("settings_font_decrease")
                            ) { AirText("\u2212", style = SettingsTypography.titleMedium, color = ext.textPrimary) }
                            AirIconButton(
                                contentDescription = "Increase editor font size",
                                onClick = { onUpdateFontSize(settings.editorFontSizeSp + 1) },
                                enabled = settings.editorFontSizeSp < 22,
                                modifier = Modifier.testTag("settings_font_increase")
                            ) { AirText("+", style = SettingsTypography.titleMedium, color = ext.textPrimary) }
                        }
                        val previewFontSp by animateFloatAsState(
                            targetValue = settings.editorFontSizeSp.toFloat(),
                            animationSpec = if (reducedMotion) snap() else tween(160, easing = SettingsMotionEasing),
                            label = "settings-font-preview"
                        )
                        AirSurface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateContentSize(
                                    animationSpec = if (reducedMotion) snap() else tween(180, easing = SettingsMotionEasing)
                                )
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                AirText("Code preview", style = SettingsTypography.labelSmall, color = ext.textSecondary)
                                BasicText(
                                    text = "fun main() {\n    println(\"Hello, Air Code\")\n}",
                                    style = TextStyle(
                                        fontFamily = CodeFontFamily,
                                        fontSize = previewFontSp.sp,
                                        lineHeight = (previewFontSp * 1.45f).sp,
                                        color = ext.textPrimary
                                    )
                                )
                            }
                        }
                    SettingRow("Tab size") {
                        listOf(2, 4, 8).forEach { size ->
                            AirChoiceChip(
                                selected = settings.editorTabSize == size,
                                onClick = { onUpdateTabSize(size) },
                                label = "$size",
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
                    ) { Selected(settings.themeMode == mode) }
                }

                Category.MODELS -> {
                    credentialsError?.let { errMsg ->
                        AirSurface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp)
                                .testTag("settings_credentials_error_banner")
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    AirIcon(Icons.Outlined.ErrorOutline, null, tint = ext.statusDanger, modifier = Modifier.size(18.dp))
                                    AirText("Encrypted API Keys Locked", style = SettingsTypography.bodyLarge, color = ext.statusDanger)
                                }
                                AirText(errMsg, style = SettingsTypography.bodySmall, color = ext.textPrimary)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    AirButton(
                                        label = "Retry Decrypt",
                                        onClick = onRetryCredentials,
                                        style = AirButtonStyle.QUIET,
                                        modifier = Modifier.weight(1f).testTag("settings_credentials_retry_button")
                                    )
                                    AirButton(
                                        label = "Reset Key Vault",
                                        onClick = onResetCredentials,
                                        style = AirButtonStyle.DANGER,
                                        modifier = Modifier.weight(1f).testTag("settings_credentials_reset_button")
                                    )
                                }
                            }
                        }
                    }
                    val activeProvider = ModelProvidersCatalog.findProvider(settings.selectedProviderId)
                    val activeModelName = availableModels.firstOrNull {
                        it.provider == settings.selectedProviderId && it.id == settings.selectedModelId
                    }?.name?.takeIf { it.isNotBlank() } ?: settings.selectedModelId
                    AirSurface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button) { editingProviderId = activeProvider.id }
                            .testTag("settings_change_active_model")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                AirText("ACTIVE MODEL", style = SettingsTypography.labelSmall, color = ext.textSecondary)
                                AirText(activeProvider.displayName, style = SettingsTypography.titleMedium, color = ext.textPrimary)
                                AirText(activeModelName, style = SettingsTypography.bodyLarge, color = ext.textSecondary)
                                AirText("Tap to change provider or model", style = SettingsTypography.bodySmall, color = ext.textSecondary)
                            }
                            AirIcon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Change model", tint = ext.textSecondary)
                        }
                    }
                    AirText("Connected", style = SettingsTypography.titleMedium, color = ext.textPrimary, modifier = Modifier.padding(top = 18.dp, bottom = 4.dp))
                    val connectedProviders = ModelProvidersCatalog.providers.filter { provider ->
                        val saved = credentials[provider.id]
                        saved != null && (saved.apiKey.isNotBlank() || (provider.supportsCustomBaseUrl && saved.baseUrl.isNotBlank()))
                    }
                    if (connectedProviders.isEmpty()) {
                        AirSurface(modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                AirIcon(Icons.Outlined.Key, null, tint = ext.textSecondary)
                                AirText("No providers connected", style = SettingsTypography.bodyLarge, color = ext.textPrimary)
                                AirText("Add a provider to choose an AI model.", style = SettingsTypography.bodySmall, color = ext.textSecondary)
                                AirButton("Add provider", onClick = { showProviderPicker = true })
                            }
                        }
                    } else {
                        connectedProviders.forEach { provider ->
                            val active = settings.selectedProviderId == provider.id
                            SettingRow(
                                provider.displayName,
                                if (active) "Active · ${settings.selectedModelId}" else "Connected",
                                icon = Icons.Outlined.CheckCircle,
                                modifier = Modifier.testTag("provider_row_${provider.id}"),
                                onClick = { editingProviderId = provider.id }
                            ) { AirIcon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = ext.textSecondary) }
                        }
                    }
                    AirButton("Add provider", onClick = { providerQuery = ""; showProviderPicker = true }, style = AirButtonStyle.QUIET, modifier = Modifier.fillMaxWidth().padding(top = 12.dp).testTag("settings_add_provider"))
                }

                Category.PERMISSIONS -> ApprovalPolicy.entries.forEach { policy ->
                    SettingRow(policy.label, policy.description, onClick = { onUpdateApprovalPolicy(policy) }) {
                        Selected(settings.approvalPolicy == policy)
                    }
                }

                Category.ADVANCED -> {
                    LaunchedEffect(runtimeStatus) {
                        if (runtimeStatus == AgentRuntimeStatus.READY) {
                            onRefreshDiagnostics()
                            onRefreshCompactionSettings()
                        }
                    }
                    SettingRow(
                        "Air Code Runtime",
                        runtimeStatusMessage + (runtimeNodeVersion?.let { " \u00b7 $it" } ?: "")
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (runtimeStatus == AgentRuntimeStatus.READY ||
                                runtimeStatus == AgentRuntimeStatus.STARTING_NODE ||
                                runtimeStatus == AgentRuntimeStatus.CONNECTING_IPC
                            ) {
                                AirButton(
                                    label = "Stop",
                                    onClick = onStopAgentRuntime,
                                    style = AirButtonStyle.QUIET,
                                    modifier = Modifier.testTag("settings_stop_runtime_button")
                                )
                            }
                            AirButton(
                                label = when (runtimeStatus) {
                                    AgentRuntimeStatus.READY -> "Sync"
                                    AgentRuntimeStatus.ERROR -> "Retry"
                                    else -> "Initialize"
                                },
                                onClick = onInitializeAgentRuntime,
                                enabled = runtimeStatus != AgentRuntimeStatus.EXTRACTING_ASSETS &&
                                    runtimeStatus != AgentRuntimeStatus.STARTING_NODE &&
                                    runtimeStatus != AgentRuntimeStatus.CONNECTING_IPC &&
                                    runtimeStatus != AgentRuntimeStatus.STOPPING,
                                modifier = Modifier.testTag("settings_boot_runtime_button")
                            )
                        }
                    }

                    val effectiveCompaction = compactionSettings ?: PiCompactionSettings()
                    var compactEnabled by remember(effectiveCompaction) { mutableStateOf(effectiveCompaction.enabled) }
                    var reserveTokensText by remember(effectiveCompaction) { mutableStateOf(effectiveCompaction.reserveTokens.toString()) }
                    var keepRecentText by remember(effectiveCompaction) { mutableStateOf(effectiveCompaction.keepRecentTokens.toString()) }
                    AirSurface(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            AirText("Context Compaction", style = SettingsTypography.titleMedium, color = ext.textPrimary)
                            SettingRow("Auto-compact", "Summarize older turns before hitting the model context limit") {
                                AirSwitch(checked = compactEnabled, onCheckedChange = { compactEnabled = it })
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                CredentialField(
                                    value = reserveTokensText,
                                    onValueChange = { reserveTokensText = it.filter(Char::isDigit) },
                                    label = "Reserve tokens",
                                    placeholder = "16384",
                                    modifier = Modifier.weight(1f)
                                )
                                CredentialField(
                                    value = keepRecentText,
                                    onValueChange = { keepRecentText = it.filter(Char::isDigit) },
                                    label = "Keep recent tokens",
                                    placeholder = "20000",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            AirButton(
                                label = "Apply compaction settings",
                                onClick = {
                                    onUpdateCompactionSettings(
                                        PiCompactionSettings(
                                            enabled = compactEnabled,
                                            reserveTokens = reserveTokensText.toIntOrNull()?.coerceIn(1024, 200000) ?: 16384,
                                            keepRecentTokens = keepRecentText.toIntOrNull()?.coerceIn(512, 200000) ?: 20000
                                        )
                                    )
                                },
                                enabled = runtimeStatus == AgentRuntimeStatus.READY,
                                style = AirButtonStyle.QUIET,
                                modifier = Modifier.fillMaxWidth().testTag("settings_save_compaction_button")
                            )
                        }
                    }

                    AirSurface(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(Modifier.weight(1f)) {
                                    AirText("Pi Diagnostics & Extensions", style = SettingsTypography.titleMedium, color = ext.textPrimary)
                                    val metaSummary = piDiagnostics?.let { diag ->
                                        "Pi ${diag.piVersion} \u00b7 IPC v${diag.protocolVersion} \u00b7 PID ${diag.pid}"
                                    } ?: "Initialize runtime to inspect loaded extensions and diagnostics"
                                    AirText(metaSummary, style = SettingsTypography.bodySmall, color = ext.textSecondary)
                                }
                                AirButton(
                                    label = if (diagnosticsLoading) "Checking..." else "Refresh",
                                    onClick = onRefreshDiagnostics,
                                    enabled = runtimeStatus == AgentRuntimeStatus.READY && !diagnosticsLoading,
                                    style = AirButtonStyle.QUIET,
                                    modifier = Modifier.testTag("settings_refresh_diagnostics_button")
                                )
                            }
                            piDiagnostics?.let { diag ->
                                val userExtensions = diag.loadedExtensions.filter { !it.internal }
                                if (userExtensions.isNotEmpty() || diag.disabledExtensions.isNotEmpty()) {
                                    AirText("Extensions", style = SettingsTypography.labelSmall, color = ext.textSecondary)
                                    userExtensions.forEach { extension ->
                                        SettingRow(
                                            title = extension.resolvedPath.substringAfterLast('/'),
                                            summary = "${extension.toolCount} tools \u00b7 ${extension.commandCount} commands \u00b7 ${extension.shortcutCount} shortcuts"
                                        ) {
                                            AirSwitch(
                                                checked = true,
                                                onCheckedChange = { enabled -> onSetExtensionEnabled(extension.resolvedPath, enabled) }
                                            )
                                        }
                                    }
                                    diag.disabledExtensions.forEach { disabledPath ->
                                        SettingRow(
                                            title = disabledPath.substringAfterLast('/'),
                                            summary = "Disabled"
                                        ) {
                                            AirSwitch(
                                                checked = false,
                                                onCheckedChange = { enabled -> onSetExtensionEnabled(disabledPath, enabled) }
                                            )
                                        }
                                    }
                                }
                                val allWarnings = diag.extensionCompatibilityWarnings +
                                    diag.extensionErrors +
                                    diag.skillDiagnostics +
                                    diag.mcpDiagnostics +
                                    diag.settingsErrors
                                if (allWarnings.isNotEmpty()) {
                                    AirText("Warnings & Diagnostics", style = SettingsTypography.labelSmall, color = ext.statusWarning)
                                    allWarnings.forEach { warning ->
                                        AirText(
                                            text = "\u2022 $warning",
                                            style = SettingsTypography.bodySmall,
                                            color = ext.textPrimary
                                        )
                                    }
                                } else {
                                    AirText("No extension, skill, MCP, or settings conflicts reported.", style = SettingsTypography.bodySmall, color = ext.textSecondary)
                                }
                            }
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
    }

    editingProviderId?.let { providerId ->
        val provider = ModelProvidersCatalog.findProvider(providerId)
        val existing = credentials[providerId]
        var apiKey by remember(providerId, existing?.apiKey) { mutableStateOf(existing?.apiKey ?: "") }
        var baseUrl by remember(providerId, existing?.baseUrl) { mutableStateOf(existing?.baseUrl ?: "") }
        var customModel by remember(providerId, existing?.customModelId) { mutableStateOf(existing?.customModelId ?: "") }
        var customSupportsReasoning by remember(providerId, existing?.customSupportsReasoning) { mutableStateOf(existing?.customSupportsReasoning ?: false) }
        var customSupportsImages by remember(providerId, existing?.customSupportsImages) { mutableStateOf(existing?.customSupportsImages ?: false) }
        var customContextWindowText by remember(providerId, existing?.customContextWindow) { mutableStateOf((existing?.customContextWindow ?: 128000).toString()) }
        var customMaxTokensText by remember(providerId, existing?.customMaxTokens) { mutableStateOf((existing?.customMaxTokens ?: 8192).toString()) }
        var customHeadersText by remember(providerId, existing?.customHeaders) {
            mutableStateOf(formatCustomHeadersInput(existing?.customHeaders.orEmpty()))
        }
        var customCompatText by remember(providerId, existing?.customCompatJson) {
            mutableStateOf(existing?.customCompatJson.orEmpty())
        }
        var showAdvancedProviderConfig by remember(providerId) {
            mutableStateOf(!existing?.customHeaders.isNullOrEmpty() || !existing?.customCompatJson.isNullOrBlank())
        }
        var modelQuery by remember(providerId) { mutableStateOf("") }
        var showKey by remember(providerId) { mutableStateOf(false) }
        var testing by remember(providerId) { mutableStateOf(false) }
        var testMessage by remember(providerId) { mutableStateOf<String?>(null) }
        var latestTestMessage by remember(providerId) { mutableStateOf<String?>(null) }
        if (testMessage != null) {
            latestTestMessage = testMessage
        }
        var discoveredModels by remember(providerId) { mutableStateOf<List<String>>(emptyList()) }
        val models = (discoveredModels + availableModels.filter { it.provider == providerId }.map { it.id } + provider.defaultModels)
            .distinct()
            .filter { modelId ->
                modelQuery.isBlank() ||
                    modelId.contains(modelQuery, ignoreCase = true) ||
                    availableModels.firstOrNull { it.provider == providerId && it.id == modelId }
                        ?.name?.contains(modelQuery, ignoreCase = true) == true
            }

        Dialog(onDismissRequest = { editingProviderId = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Column(modifier = Modifier.fillMaxSize().background(ext.canvas).statusBarsPadding().navigationBarsPadding().imePadding()) {
                Row(modifier = Modifier.fillMaxWidth().widthIn(max = 600.dp).align(Alignment.CenterHorizontally).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    AirIconButton(contentDescription = "Back to models", onClick = { editingProviderId = null }) {
                        AirIcon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = ext.textPrimary)
                    }
                    Column(Modifier.weight(1f)) {
                        AirText(provider.displayName, style = SettingsTypography.titleMedium, color = ext.textPrimary)
                        AirText("Provider settings", style = SettingsTypography.bodySmall, color = ext.textSecondary)
                    }
                }
                Column(
                    modifier = Modifier.weight(1f).fillMaxWidth().widthIn(max = 600.dp).align(Alignment.CenterHorizontally)
                        .verticalScroll(rememberScrollState())
                        .animateContentSize(
                            animationSpec = if (reducedMotion) snap() else tween(200, easing = SettingsMotionEasing)
                        )
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    AirText(
                        if (provider.supportsCustomBaseUrl) "API key (optional)" else "API key",
                        style = SettingsTypography.labelMedium,
                        color = ext.textSecondary
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(ext.insetSurface, RoundedCornerShape(12.dp))
                            .border(1.dp, ext.hairlineBorder, RoundedCornerShape(12.dp))
                            .padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BasicTextField(
                            value = apiKey,
                            onValueChange = { apiKey = it; testMessage = null },
                            singleLine = true,
                            textStyle = TextStyle(fontSize = 14.sp, color = ext.textPrimary),
                            cursorBrush = SolidColor(ext.accentBlue),
                            visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                            modifier = Modifier.weight(1f).padding(vertical = 8.dp).testTag("credential_api_key_input"),
                            decorationBox = { inner ->
                                Box {
                                    if (apiKey.isEmpty()) AirText(provider.keyHint, color = ext.textSecondary)
                                    inner()
                                }
                            }
                        )
                        AirButton("Paste", onClick = {
                            val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                            apiKey = clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                            testMessage = null
                        }, style = AirButtonStyle.QUIET)
                        AirButton(if (showKey) "Hide" else "Show", onClick = { showKey = !showKey }, style = AirButtonStyle.QUIET)
                    }
                    if (provider.supportsCustomBaseUrl) {
                        CredentialField(value = baseUrl, onValueChange = { baseUrl = it; testMessage = null }, label = "Base URL", placeholder = "http://127.0.0.1:11434/v1", modifier = Modifier.fillMaxWidth())
                        CredentialField(value = customModel, onValueChange = { customModel = it }, label = "Custom model ID", placeholder = "qwen2.5-coder:14b", modifier = Modifier.fillMaxWidth())
                        SettingRow("Supports reasoning", "Enable thinking-level controls for this custom model") {
                            AirSwitch(checked = customSupportsReasoning, onCheckedChange = { customSupportsReasoning = it })
                        }
                        SettingRow("Supports image input", "Allow vision attachments for this custom model") {
                            AirSwitch(checked = customSupportsImages, onCheckedChange = { customSupportsImages = it })
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            CredentialField(
                                value = customContextWindowText,
                                onValueChange = { customContextWindowText = it.filter(Char::isDigit) },
                                label = "Context tokens",
                                placeholder = "128000",
                                modifier = Modifier.weight(1f)
                            )
                            CredentialField(
                                value = customMaxTokensText,
                                onValueChange = { customMaxTokensText = it.filter(Char::isDigit) },
                                label = "Max output tokens",
                                placeholder = "8192",
                                modifier = Modifier.weight(1f)
                            )
                        }
                        AirText("A local or custom server can connect without an API key.", style = SettingsTypography.bodySmall, color = ext.textSecondary)
                    }
                    SettingRow(
                        title = "Advanced headers & compat",
                        summary = if (showAdvancedProviderConfig) "Tap to collapse" else "Optional HTTP headers and Pi compat JSON",
                        onClick = { showAdvancedProviderConfig = !showAdvancedProviderConfig }
                    ) {
                        AirIcon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = ext.textSecondary)
                    }
                    if (showAdvancedProviderConfig) {
                        CredentialField(
                            value = customHeadersText,
                            onValueChange = { customHeadersText = it; testMessage = null },
                            label = "Custom headers (one per line: Name: Value)",
                            placeholder = "X-Proxy-Token: value",
                            singleLine = false,
                            maxLines = 4,
                            modifier = Modifier.fillMaxWidth()
                        )
                        CredentialField(
                            value = customCompatText,
                            onValueChange = { customCompatText = it },
                            label = "Pi compat JSON (optional)",
                            placeholder = "{\"supportsStore\": false}",
                            singleLine = false,
                            maxLines = 4,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    AirButton(
                        label = if (testing) "Testing connection…" else "Test connection",
                        onClick = {
                            testing = true
                            testMessage = null
                            onTestConnection(
                                ProviderCredential(
                                    providerId = providerId,
                                    apiKey = apiKey.trim(),
                                    baseUrl = baseUrl.trim(),
                                    customModelId = customModel.trim(),
                                    customHeaders = parseCustomHeadersInput(customHeadersText),
                                    customCompatJson = customCompatText.trim()
                                )
                            ) { result ->
                                testing = false
                                result.fold(
                                    onSuccess = { ids ->
                                        discoveredModels = ids
                                        testMessage = if (ids.isEmpty()) "Connection successful. No models were returned." else "Connected. ${ids.size} models found."
                                    },
                                    onFailure = { error -> testMessage = error.message ?: "Connection failed" }
                                )
                            }
                        },
                        enabled = !testing && (apiKey.isNotBlank() || (provider.supportsCustomBaseUrl && baseUrl.isNotBlank())),
                        style = AirButtonStyle.QUIET,
                        modifier = Modifier.fillMaxWidth().testTag("credential_test_connection")
                    )
                    AnimatedVisibility(
                        visible = !testMessage.isNullOrBlank(),
                        enter = if (reducedMotion) EnterTransition.None else fadeIn(tween(190, easing = SettingsMotionEasing)) + expandVertically(tween(210, easing = SettingsMotionEasing)),
                        exit = if (reducedMotion) ExitTransition.None else fadeOut(tween(140)) + shrinkVertically(tween(170)),
                        label = "test-connection-result"
                    ) {
                        val msg = latestTestMessage.orEmpty()
                        val isSuccess = msg.startsWith("Connected") || msg.startsWith("Connection successful")
                        val statusColor = if (isSuccess) ext.statusSuccess else ext.statusDanger
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(statusColor.copy(alpha = 0.10f), RoundedCornerShape(12.dp))
                                .border(1.dp, statusColor.copy(alpha = 0.28f), RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AirIcon(
                                imageVector = if (isSuccess) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline,
                                contentDescription = null,
                                tint = statusColor,
                                modifier = Modifier.size(18.dp)
                            )
                            AirText(
                                text = msg,
                                style = SettingsTypography.bodySmall,
                                color = statusColor,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    AirText("Models", style = SettingsTypography.titleMedium, color = ext.textPrimary)
                    CredentialField(value = modelQuery, onValueChange = { modelQuery = it }, label = "Search models", placeholder = "Find a model", modifier = Modifier.fillMaxWidth())
                    if (models.isEmpty()) {
                        AirText("No matching models. Test the connection or enter a custom model ID.", style = SettingsTypography.bodySmall, color = ext.textSecondary)
                    } else {
                        models.forEach { modelId ->
                            val modelMeta = availableModels.firstOrNull { it.provider == providerId && it.id == modelId }
                            val modelName = modelMeta?.name?.takeIf { it.isNotBlank() } ?: modelId
                            val caps = buildList {
                                if (settings.selectedProviderId == providerId && settings.selectedModelId == modelId) add("Active model")
                                if (modelMeta != null) {
                                    if (modelMeta.contextWindow > 0) add("${modelMeta.contextWindow / 1000}k ctx")
                                    if (modelMeta.reasoning) add("Reasoning")
                                    if (modelMeta.input.contains("image")) add("Vision")
                                }
                            }.joinToString(" · ").ifBlank { null }
                            SettingRow(
                                modelName,
                                caps,
                                onClick = {
                                    onUpdateSelectedModel(providerId, modelId)
                                    customModel = modelId
                                    editingProviderId = null
                                }
                            ) { Selected(settings.selectedProviderId == providerId && settings.selectedModelId == modelId) }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        AirButton(
                            "Save",
                            onClick = {
                                onSaveCredential(
                                    ProviderCredential(
                                        providerId = providerId,
                                        apiKey = apiKey.trim(),
                                        baseUrl = baseUrl.trim(),
                                        customModelId = customModel.trim(),
                                        customSupportsReasoning = customSupportsReasoning,
                                        customSupportsImages = customSupportsImages,
                                        customContextWindow = customContextWindowText.toIntOrNull()?.coerceAtLeast(1024) ?: 128000,
                                        customMaxTokens = customMaxTokensText.toIntOrNull()?.coerceAtLeast(256) ?: 8192,
                                        customHeaders = parseCustomHeadersInput(customHeadersText),
                                        customCompatJson = customCompatText.trim()
                                    )
                                )
                                editingProviderId = null
                            },
                            enabled = apiKey.isNotBlank() || (provider.supportsCustomBaseUrl && baseUrl.isNotBlank()),
                            modifier = Modifier.weight(1f).testTag("credential_save_button")
                        )
                        if (!existing?.apiKey.isNullOrBlank()) {
                            AirButton(
                                "Remove this key",
                                onClick = {
                                    onRemoveCredential(providerId)
                                    editingProviderId = null
                                },
                                style = AirButtonStyle.DANGER,
                                modifier = Modifier.weight(1f).testTag("credential_remove_button")
                            )
                        }
                    }
                    AirText("Credentials are encrypted with Android Keystore and are never written to logs.", style = SettingsTypography.bodySmall, color = ext.textSecondary)
                }
            }
        }
    }
    if (showProviderPicker) {
        Dialog(onDismissRequest = { showProviderPicker = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.28f)), contentAlignment = Alignment.BottomCenter) {
                Column(
                    modifier = Modifier.fillMaxWidth().widthIn(max = 600.dp).fillMaxHeight(0.82f)
                        .background(ext.raisedSurface, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                        .padding(20.dp).imePadding(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AirText("Add provider", style = SettingsTypography.titleMedium, color = ext.textPrimary)
                    CredentialField(value = providerQuery, onValueChange = { providerQuery = it }, label = "Search providers", placeholder = "Search by name", modifier = Modifier.fillMaxWidth())
                    Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        ModelProvidersCatalog.providers
                            .filter { it.displayName.contains(providerQuery, ignoreCase = true) || it.id.contains(providerQuery, ignoreCase = true) }
                            .filter { provider ->
                                val saved = credentials[provider.id]
                                saved == null || (saved.apiKey.isBlank() && (!provider.supportsCustomBaseUrl || saved.baseUrl.isBlank()))
                            }
                            .forEach { provider ->
                                SettingRow(
                                    provider.displayName,
                                    if (provider.supportsCustomBaseUrl) "API key optional · Custom server" else "API key required",
                                    icon = Icons.Outlined.Key,
                                    onClick = { showProviderPicker = false; editingProviderId = provider.id }
                                ) { AirIcon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = ext.textSecondary) }
                            }
                    }
                    AirButton("Cancel", onClick = { showProviderPicker = false }, style = AirButtonStyle.QUIET, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
    if (showLicenses) {
        val licenseText = remember {
            runCatching {
                context.resources.openRawResource(R.raw.third_party_agent_license)
                    .bufferedReader().use { it.readText() }
            }.getOrDefault("MIT License — Copyright (c) 2026 Earendil Inc. (badlogic/pi-mono)")
        }
        Dialog(
            onDismissRequest = { showLicenses = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Column(
                modifier = Modifier.fillMaxSize().background(ext.canvas).statusBarsPadding().navigationBarsPadding()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().widthIn(max = 600.dp).align(Alignment.CenterHorizontally).padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AirIconButton(contentDescription = "Back to settings", onClick = { showLicenses = false }) {
                        AirIcon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = ext.textPrimary)
                    }
                    AirText("Open-source licences", style = SettingsTypography.titleLarge, color = ext.textPrimary)
                }
                AirText(
                    licenseText,
                    fontFamily = CodeFontFamily,
                    style = SettingsTypography.labelSmall,
                    modifier = Modifier.weight(1f).fillMaxWidth().widthIn(max = 600.dp).align(Alignment.CenterHorizontally)
                        .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
                    color = ext.textSecondary
                )
            }
        }
    }
}

@Composable
private fun Selected(visible: Boolean = true) {
    val reducedMotion = rememberReducedMotion()
    AnimatedVisibility(
        visible = visible,
        enter = if (reducedMotion) fadeIn(snap()) else fadeIn(tween(150)) + scaleIn(
            initialScale = 0.70f,
            animationSpec = spring(dampingRatio = 0.72f, stiffness = 750f)
        ),
        exit = if (reducedMotion) fadeOut(snap()) else fadeOut(tween(110)) + scaleOut(
            targetScale = 0.70f,
            animationSpec = tween(110)
        )
    ) {
        AirIcon(Icons.Outlined.CheckCircle, "Selected", tint = LocalAirCodeColors.current.accentBlue)
    }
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
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .heightIn(min = 56.dp)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            AirIcon(icon, null, tint = ext.textSecondary)
            Spacer(Modifier.width(16.dp))
        }
        Column(Modifier.weight(1f)) {
            AirText(title, style = SettingsTypography.bodyLarge, color = ext.textPrimary)
            if (!summary.isNullOrBlank()) {
                AirText(summary, style = SettingsTypography.bodySmall, color = ext.textSecondary)
            }
        }
        trailing()
    }
}
