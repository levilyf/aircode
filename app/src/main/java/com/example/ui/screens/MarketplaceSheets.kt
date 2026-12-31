package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.marketplace.McpConnectionStatus
import com.example.marketplace.McpServerConfig
import com.example.marketplace.McpTransport
import com.example.marketplace.SkillItemConfig
import com.example.ui.components.AirButton
import com.example.ui.components.AirButtonStyle
import com.example.ui.components.AirDivider
import com.example.ui.components.AirIconButton
import com.example.ui.components.AirLoadingIndicator
import com.example.ui.components.AirSurface
import com.example.ui.components.AirText
import com.example.ui.components.airPressScale
import com.example.ui.components.rememberReducedMotion
import com.example.ui.theme.AirCodeType
import com.example.ui.theme.CodeFontFamily
import com.example.ui.theme.LocalAirCodeColors

private val SheetEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

@Composable
internal fun MarketplaceBottomSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LocalAirCodeColors.current
    val reducedMotion = rememberReducedMotion()
    BackHandler(enabled = visible, onBack = onDismiss)

    if (visible) {
        Dialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false
            )
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                AnimatedVisibility(
                    visible = visible,
                    enter = if (reducedMotion) fadeIn(snap()) else fadeIn(tween(180)),
                    exit = if (reducedMotion) fadeOut(snap()) else fadeOut(tween(140)),
                    modifier = Modifier.fillMaxSize()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.28f))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onDismiss
                            )
                    )
                }

                AnimatedVisibility(
                    visible = visible,
                    enter = if (reducedMotion) fadeIn(snap())
                    else fadeIn(tween(180)) + slideInVertically(tween(240, easing = SheetEasing)) { it / 3 },
                    exit = if (reducedMotion) fadeOut(snap())
                    else fadeOut(tween(140)) + slideOutVertically(tween(180)) { it / 3 },
                    modifier = Modifier.align(Alignment.BottomCenter)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 600.dp)
                            .fillMaxHeight(0.86f)
                            .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                            .background(colors.raisedSurface)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {}
                            )
                            .navigationBarsPadding()
                            .imePadding()
                            .padding(horizontal = 20.dp, vertical = 18.dp),
                        content = content
                    )
                }
            }
        }
    }
}

@Composable
internal fun McpServerDetailSheet(
    server: McpServerConfig?,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSaveAndTest: (
        url: String,
        transport: McpTransport,
        command: String,
        args: List<String>,
        headers: Map<String, String>,
        enabled: Boolean
    ) -> Unit,
    onTestOnly: (String) -> Unit,
    onUninstall: (String) -> Unit
) {
    val colors = LocalAirCodeColors.current
    val context = LocalContext.current

    MarketplaceBottomSheet(visible = server != null, onDismiss = onDismiss) {
        if (server == null) return@MarketplaceBottomSheet
        var transport by remember(server.id) { mutableStateOf(server.transport) }
        var url by remember(server.id) { mutableStateOf(server.url) }
        var command by remember(server.id) { mutableStateOf(server.command) }
        var argsText by remember(server.id) { mutableStateOf(server.args.joinToString(" ")) }
        var headerName by remember(server.id) {
            mutableStateOf(server.headers.keys.firstOrNull() ?: server.authHeaderName.ifBlank { "Authorization" })
        }
        var headerValue by remember(server.id) {
            mutableStateOf(server.headers.values.firstOrNull().orEmpty())
        }
        var showSecret by remember(server.id) { mutableStateOf(false) }
        var enabled by remember(server.id, server.enabled) { mutableStateOf(server.enabled || !server.installed) }

        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                AirText(server.name, style = AirCodeType.title, color = colors.textPrimary)
                AirText(
                    if (server.discoveredTools.isNotEmpty()) "${server.discoveredTools.size} MCP tools discovered"
                    else server.transport.label,
                    style = AirCodeType.secondary,
                    color = colors.textSecondary
                )
            }
            if (server.installed) {
                AirIconButton(
                    contentDescription = "Remove MCP server",
                    onClick = {
                        onUninstall(server.id)
                        onDismiss()
                    },
                    modifier = Modifier.testTag("mcp_sheet_uninstall")
                ) {
                    Image(
                        painter = rememberVectorPainter(Icons.Outlined.DeleteOutline),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        colorFilter = ColorFilter.tint(colors.statusDanger)
                    )
                }
            }
            AirIconButton(contentDescription = "Close", onClick = onDismiss) {
                Image(
                    painter = rememberVectorPainter(Icons.Outlined.Close),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    colorFilter = ColorFilter.tint(colors.textSecondary)
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            AirText(server.summary, style = AirCodeType.body, color = colors.textSecondary)

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AirText("Transport", style = AirCodeType.secondary.copy(fontWeight = FontWeight.Medium), color = colors.textSecondary)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    McpTransport.entries.forEach { option ->
                        QuietSheetChip(
                            label = option.label,
                            selected = transport == option,
                            onClick = { transport = option }
                        )
                    }
                }
            }

            if (transport == McpTransport.STDIO) {
                MarketplaceField(
                    label = "Executable / Command",
                    value = command,
                    onValueChange = { command = it },
                    placeholder = "node",
                    monospace = true
                )
                MarketplaceField(
                    label = "Arguments",
                    value = argsText,
                    onValueChange = { argsText = it },
                    placeholder = "/path/to/mcp-server.js --workspace .",
                    monospace = true
                )
            } else {
                MarketplaceField(
                    label = "Server Endpoint URL",
                    value = url,
                    onValueChange = { url = it },
                    placeholder = "https://mcp.example.com/mcp",
                    monospace = true
                )

                MarketplaceField(
                    label = "Auth / Custom Header Name",
                    value = headerName,
                    onValueChange = { headerName = it },
                    placeholder = "Authorization",
                    monospace = true
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    AirText(
                        if (server.requiresAuth) "Header Value (encrypted in Android Keystore)" else "Header Value (optional)",
                        style = AirCodeType.secondary.copy(fontWeight = FontWeight.Medium),
                        color = colors.textSecondary
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.insetSurface)
                            .border(1.dp, colors.hairlineBorder, RoundedCornerShape(12.dp))
                            .padding(start = 12.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BasicTextField(
                            value = headerValue,
                            onValueChange = { headerValue = it },
                            singleLine = true,
                            textStyle = TextStyle(fontFamily = CodeFontFamily, fontSize = 13.sp, color = colors.textPrimary),
                            cursorBrush = SolidColor(colors.accentBlue),
                            visualTransformation = if (showSecret) VisualTransformation.None else PasswordVisualTransformation(),
                            modifier = Modifier.weight(1f).padding(vertical = 10.dp),
                            decorationBox = { inner ->
                                Box {
                                    if (headerValue.isEmpty()) {
                                        AirText(server.authHint, style = AirCodeType.secondary, color = colors.textSecondary)
                                    }
                                    inner()
                                }
                            }
                        )
                        AirButton("Paste", onClick = {
                            val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                            val clip = clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                            if (clip.isNotBlank()) headerValue = clip
                        }, style = AirButtonStyle.QUIET)
                        AirIconButton(
                            contentDescription = if (showSecret) "Hide token" else "Show token",
                            onClick = { showSecret = !showSecret }
                        ) {
                            Image(
                                painter = rememberVectorPainter(if (showSecret) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                colorFilter = ColorFilter.tint(colors.textSecondary)
                            )
                        }
                    }
                }
            }

            // Status & Discovered Tools
            AirSurface(inset = true, modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val dotColor = when {
                            isBusy -> colors.accentBlue
                            server.lastStatus == McpConnectionStatus.CONNECTED -> colors.statusSuccess
                            server.lastStatus == McpConnectionStatus.ERROR -> colors.statusDanger
                            else -> colors.textSecondary
                        }
                        if (isBusy) {
                            AirLoadingIndicator(color = colors.accentBlue, size = 14.dp, strokeWidth = 1.8.dp)
                        } else {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(dotColor))
                        }
                        AirText(
                            text = when {
                                isBusy -> "Connecting & discovering MCP tools…"
                                server.lastStatus == McpConnectionStatus.CONNECTED ->
                                    "Connected · ${server.discoveredTools.size} tools (${server.lastLatencyMs ?: 0}ms)"
                                server.lastStatus == McpConnectionStatus.ERROR -> "Connection error"
                                else -> "Not tested yet"
                            },
                            style = AirCodeType.secondary.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        if (server.installed && transport != McpTransport.STDIO) {
                            AirIconButton(contentDescription = "Refresh tools", onClick = { onTestOnly(server.id) }, enabled = !isBusy) {
                                Image(
                                    painter = rememberVectorPainter(Icons.Outlined.Refresh),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    colorFilter = ColorFilter.tint(colors.accentBlue)
                                )
                            }
                        }
                    }

                    server.lastError?.takeIf { it.isNotBlank() }?.let { err ->
                        AirText(err, style = AirCodeType.secondary, color = colors.statusDanger)
                    }

                    if (server.discoveredTools.isNotEmpty()) {
                        AirDivider()
                        server.discoveredTools.forEach { tool ->
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                BasicText(
                                    text = "mcp_${server.slug}_${tool.name}",
                                    style = TextStyle(
                                        fontFamily = CodeFontFamily,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.accentBlue
                                    )
                                )
                                if (tool.description.isNotBlank()) {
                                    AirText(
                                        tool.description,
                                        style = AirCodeType.secondary,
                                        color = colors.textSecondary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AirButton("Cancel", onClick = onDismiss, style = AirButtonStyle.QUIET, modifier = Modifier.weight(1f))
            AirButton(
                label = if (isBusy) "Connecting…" else if (transport == McpTransport.STDIO) "Save & Enable" else "Save & Discover",
                onClick = {
                    val headers = if (headerName.isNotBlank() && headerValue.isNotBlank()) {
                        mapOf(headerName.trim() to headerValue.trim())
                    } else emptyMap()
                    val parsedArgs = argsText.split(Regex("\\s+")).map { it.trim() }.filter { it.isNotBlank() }
                    onSaveAndTest(url, transport, command, parsedArgs, headers, enabled)
                },
                enabled = !isBusy && (if (transport == McpTransport.STDIO) command.isNotBlank() else url.isNotBlank()),
                modifier = Modifier.weight(1.4f).testTag("mcp_sheet_save_button")
            )
        }
    }
}

@Composable
internal fun SkillDetailSheet(
    skill: SkillItemConfig?,
    onDismiss: () -> Unit,
    onInstallOrToggle: (String, Boolean) -> Unit,
    onSaveEdit: (id: String, name: String, summary: String, body: String) -> Unit,
    onUninstall: (String) -> Unit
) {
    val colors = LocalAirCodeColors.current

    MarketplaceBottomSheet(visible = skill != null, onDismiss = onDismiss) {
        if (skill == null) return@MarketplaceBottomSheet
        var editMode by remember(skill.id) { mutableStateOf(false) }
        var editName by remember(skill.id) { mutableStateOf(skill.name) }
        var editSummary by remember(skill.id) { mutableStateOf(skill.summary) }
        var editMarkdown by remember(skill.id) { mutableStateOf(skill.markdownContent) }

        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                AirText(skill.name, style = AirCodeType.title, color = colors.textPrimary)
                BasicText(
                    "pi-agent/skills/${skill.slug}/SKILL.md",
                    style = TextStyle(fontFamily = CodeFontFamily, fontSize = 11.sp, color = colors.textSecondary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (skill.installed) {
                AirIconButton(
                    contentDescription = "Remove skill",
                    onClick = {
                        onUninstall(skill.id)
                        onDismiss()
                    }
                ) {
                    Image(
                        painter = rememberVectorPainter(Icons.Outlined.DeleteOutline),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        colorFilter = ColorFilter.tint(colors.statusDanger)
                    )
                }
            }
            AirIconButton(contentDescription = "Close", onClick = onDismiss) {
                Image(
                    painter = rememberVectorPainter(Icons.Outlined.Close),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    colorFilter = ColorFilter.tint(colors.textSecondary)
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (editMode) {
                MarketplaceField(label = "Skill Name", value = editName, onValueChange = { editName = it }, placeholder = "compose-architect")
                MarketplaceField(label = "Summary", value = editSummary, onValueChange = { editSummary = it }, placeholder = "Short description")
                MarketplaceField(
                    label = "SKILL.md Content",
                    value = editMarkdown,
                    onValueChange = { editMarkdown = it },
                    placeholder = "Markdown instructions...",
                    monospace = true,
                    singleLine = false,
                    minHeightDp = 220
                )
            } else {
                AirText(skill.summary, style = AirCodeType.body, color = colors.textSecondary)
                if (skill.sourceUrl != null) {
                    AirText("Source: ${skill.sourceUrl}", style = AirCodeType.secondary, color = colors.accentBlue)
                }
                AirSurface(inset = true, modifier = Modifier.fillMaxWidth()) {
                    BasicText(
                        text = skill.markdownContent,
                        style = TextStyle(
                            fontFamily = CodeFontFamily,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            color = colors.textPrimary
                        )
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AirButton(
                label = if (editMode) "Cancel edit" else "Customize",
                onClick = { editMode = !editMode },
                style = AirButtonStyle.QUIET,
                modifier = Modifier.weight(1f)
            )
            if (editMode) {
                AirButton(
                    label = "Save SKILL.md",
                    onClick = {
                        onSaveEdit(skill.id, editName, editSummary, editMarkdown)
                        editMode = false
                    },
                    enabled = editName.isNotBlank() && editMarkdown.isNotBlank(),
                    modifier = Modifier.weight(1.3f)
                )
            } else {
                val targetActive = !(skill.installed && skill.enabled)
                AirButton(
                    label = when {
                        !skill.installed -> "Install Skill"
                        skill.enabled -> "Pause Skill"
                        else -> "Enable Skill"
                    },
                    onClick = {
                        onInstallOrToggle(skill.id, targetActive)
                        onDismiss()
                    },
                    style = if (skill.installed && skill.enabled) AirButtonStyle.QUIET else AirButtonStyle.PRIMARY,
                    modifier = Modifier.weight(1.3f)
                )
            }
        }
    }
}

internal enum class CustomCreateMode(val label: String) {
    MCP("Custom MCP"),
    IMPORT_SKILL("Import Skill URL"),
    NEW_SKILL("Write Skill")
}

@Composable
internal fun AddCustomMarketplaceSheet(
    visible: Boolean,
    initialMode: CustomCreateMode,
    isImporting: Boolean,
    onDismiss: () -> Unit,
    onAddCustomMcp: (
        name: String,
        summary: String,
        transport: McpTransport,
        url: String,
        command: String,
        argsText: String,
        authHeaderName: String,
        authHeaderValue: String
    ) -> Unit,
    onImportSkillUrl: (String) -> Unit,
    onCreateSkill: (name: String, summary: String, body: String) -> Unit
) {
    val colors = LocalAirCodeColors.current

    MarketplaceBottomSheet(visible = visible, onDismiss = onDismiss) {
        var mode by remember(visible, initialMode) { mutableStateOf(initialMode) }
        // Custom MCP state
        var mcpName by remember(visible) { mutableStateOf("") }
        var mcpSummary by remember(visible) { mutableStateOf("") }
        var mcpTransport by remember(visible) { mutableStateOf(McpTransport.STREAMABLE_HTTP) }
        var mcpUrl by remember(visible) { mutableStateOf("") }
        var mcpCommand by remember(visible) { mutableStateOf("") }
        var mcpArgs by remember(visible) { mutableStateOf("") }
        var mcpHeaderName by remember(visible) { mutableStateOf("Authorization") }
        var mcpHeaderVal by remember(visible) { mutableStateOf("") }

        // Skill Import / Create state
        var skillUrl by remember(visible) { mutableStateOf("") }
        var skillName by remember(visible) { mutableStateOf("") }
        var skillSummary by remember(visible) { mutableStateOf("") }
        var skillBody by remember(visible) { mutableStateOf("# Instructions\n\nDescribe the workflow, coding conventions, or checks the agent should follow.") }

        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            AirText("Add Integration", style = AirCodeType.title, color = colors.textPrimary, modifier = Modifier.weight(1f))
            AirIconButton(contentDescription = "Close", onClick = onDismiss) {
                Image(painter = rememberVectorPainter(Icons.Outlined.Close), contentDescription = null, modifier = Modifier.size(20.dp), colorFilter = ColorFilter.tint(colors.textSecondary))
            }
        }
        Spacer(Modifier.height(6.dp))

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CustomCreateMode.entries.forEach { option ->
                QuietSheetChip(
                    label = option.label,
                    selected = mode == option,
                    onClick = { mode = option }
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (mode) {
                CustomCreateMode.MCP -> {
                    MarketplaceField("Server Name", mcpName, { mcpName = it }, "e.g. Internal Docs MCP")
                    MarketplaceField("Description (optional)", mcpSummary, { mcpSummary = it }, "What tools does this server expose?")
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        McpTransport.entries.forEach { option ->
                            QuietSheetChip(
                                label = option.label,
                                selected = mcpTransport == option,
                                onClick = { mcpTransport = option }
                            )
                        }
                    }
                    if (mcpTransport == McpTransport.STDIO) {
                        MarketplaceField("Command", mcpCommand, { mcpCommand = it }, "node", monospace = true)
                        MarketplaceField("Arguments", mcpArgs, { mcpArgs = it }, "/path/to/server.js", monospace = true)
                    } else {
                        MarketplaceField("MCP Endpoint URL", mcpUrl, { mcpUrl = it }, "https://your-server.example.com/mcp", monospace = true)
                        MarketplaceField("Auth Header Name (optional)", mcpHeaderName, { mcpHeaderName = it }, "Authorization", monospace = true)
                        MarketplaceField("Auth Header Value (optional)", mcpHeaderVal, { mcpHeaderVal = it }, "Bearer sk-...", monospace = true)
                    }
                }

                CustomCreateMode.IMPORT_SKILL -> {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Image(painter = rememberVectorPainter(Icons.Outlined.Link), contentDescription = null, modifier = Modifier.size(18.dp), colorFilter = ColorFilter.tint(colors.accentBlue))
                        AirText("Paste a GitHub or raw SKILL.md URL to download directly into pi-agent/skills.", style = AirCodeType.secondary, color = colors.textSecondary)
                    }
                    MarketplaceField(
                        label = "SKILL.md URL",
                        value = skillUrl,
                        onValueChange = { skillUrl = it },
                        placeholder = "https://github.com/owner/repo/blob/main/skills/my-skill/SKILL.md",
                        monospace = true
                    )
                }

                CustomCreateMode.NEW_SKILL -> {
                    MarketplaceField("Skill Name", skillName, { skillName = it }, "e.g. graphql-schema-designer")
                    MarketplaceField("Short Description", skillSummary, { skillSummary = it }, "When should the agent activate this skill?")
                    MarketplaceField(
                        label = "Markdown Instructions",
                        value = skillBody,
                        onValueChange = { skillBody = it },
                        placeholder = "# Guidelines...",
                        monospace = true,
                        singleLine = false,
                        minHeightDp = 180
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AirButton("Cancel", onClick = onDismiss, style = AirButtonStyle.QUIET, modifier = Modifier.weight(1f))
            when (mode) {
                CustomCreateMode.MCP -> AirButton(
                    label = "Add & Connect",
                    onClick = {
                        onAddCustomMcp(mcpName, mcpSummary, mcpTransport, mcpUrl, mcpCommand, mcpArgs, mcpHeaderName, mcpHeaderVal)
                    },
                    enabled = mcpName.isNotBlank() && (if (mcpTransport == McpTransport.STDIO) mcpCommand.isNotBlank() else mcpUrl.isNotBlank()),
                    modifier = Modifier.weight(1.3f).testTag("custom_mcp_submit")
                )

                CustomCreateMode.IMPORT_SKILL -> AirButton(
                    label = if (isImporting) "Importing…" else "Import SKILL.md",
                    onClick = { onImportSkillUrl(skillUrl) },
                    enabled = !isImporting && (skillUrl.trim().startsWith("https://") || skillUrl.trim().startsWith("http://")),
                    modifier = Modifier.weight(1.3f).testTag("import_skill_submit")
                )

                CustomCreateMode.NEW_SKILL -> AirButton(
                    label = "Create Skill",
                    onClick = { onCreateSkill(skillName, skillSummary, skillBody) },
                    enabled = skillName.isNotBlank() && skillBody.isNotBlank(),
                    modifier = Modifier.weight(1.3f).testTag("create_skill_submit")
                )
            }
        }
    }
}

@Composable
private fun QuietSheetChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalAirCodeColors.current
    val reducedMotion = rememberReducedMotion()
    val interaction = remember { MutableInteractionSource() }
    val bg by animateColorAsState(
        targetValue = if (selected) colors.accentBlueTint else colors.fill,
        animationSpec = if (reducedMotion) snap() else tween(160),
        label = "sheet-chip-bg"
    )
    Box(
        modifier = Modifier
            .airPressScale(interaction, pressedScale = 0.96f)
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .clickable(interactionSource = interaction, indication = LocalIndication.current, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(bg)
                .height(34.dp)
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            AirText(
                label,
                style = AirCodeType.secondary.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium),
                color = if (selected) colors.accentBlue else colors.textPrimary
            )
        }
    }
}

@Composable
internal fun MarketplaceField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    monospace: Boolean = false,
    singleLine: Boolean = true,
    minHeightDp: Int = 48
) {
    val colors = LocalAirCodeColors.current
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        AirText(label, style = AirCodeType.secondary.copy(fontWeight = FontWeight.Medium), color = colors.textSecondary)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = minHeightDp.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.insetSurface)
                .border(1.dp, colors.hairlineBorder, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 12.dp),
            contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart
        ) {
            if (value.isEmpty()) {
                AirText(placeholder, style = AirCodeType.secondary, color = colors.textSecondary)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = singleLine,
                textStyle = TextStyle(
                    fontFamily = if (monospace) CodeFontFamily else null,
                    fontSize = if (monospace) 13.sp else 14.sp,
                    lineHeight = 20.sp,
                    color = colors.textPrimary
                ),
                cursorBrush = SolidColor(colors.accentBlue),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
