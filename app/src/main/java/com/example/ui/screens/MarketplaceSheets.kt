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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WarningAmber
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.marketplace.McpConnectionStatus
import com.example.marketplace.McpServerConfig
import com.example.marketplace.McpTransport
import com.example.marketplace.RemoteMcpListing
import com.example.marketplace.RemoteSkillListing
import com.example.marketplace.RemoteSkillPreview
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
                            .fillMaxHeight(0.90f)
                            .clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp))
                            .background(colors.raisedSurface)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {}
                            )
                            .navigationBarsPadding()
                            .imePadding()
                            .padding(horizontal = 20.dp)
                            .padding(top = 10.dp, bottom = 16.dp),
                        content = {
                            // Subtle drag handle indicator
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterHorizontally)
                                    .padding(bottom = 10.dp)
                                    .size(width = 36.dp, height = 4.dp)
                                    .clip(CircleShape)
                                    .background(colors.hairlineBorder)
                            )
                            content()
                        }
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
    val uriHandler = LocalUriHandler.current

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

        val statusLabel = when {
            isBusy || server.lastStatus == McpConnectionStatus.CONNECTING -> "Connecting"
            server.lastStatus == McpConnectionStatus.CONNECTED -> "Connected"
            server.lastStatus == McpConnectionStatus.ERROR -> "Failed"
            else -> "Not connected"
        }
        val statusColor = when {
            isBusy || server.lastStatus == McpConnectionStatus.CONNECTING -> colors.accentBlue
            server.lastStatus == McpConnectionStatus.CONNECTED -> colors.statusSuccess
            server.lastStatus == McpConnectionStatus.ERROR -> colors.statusDanger
            else -> colors.textSecondary
        }

        // Top utility bar (actions + close)
        ProfileSheetTopBar(
            leadingLabel = "MCP Server Profile",
            onClose = onDismiss
        ) {
            if (server.installed && transport != McpTransport.STDIO) {
                AirIconButton(
                    contentDescription = "Refresh tools",
                    onClick = { onTestOnly(server.id) },
                    enabled = !isBusy
                ) {
                    if (isBusy) {
                        AirLoadingIndicator(color = colors.accentBlue, size = 18.dp, strokeWidth = 2.dp)
                    } else {
                        Image(
                            painter = rememberVectorPainter(Icons.Outlined.Refresh),
                            contentDescription = null,
                            modifier = Modifier.size(19.dp),
                            colorFilter = ColorFilter.tint(colors.accentBlue)
                        )
                    }
                }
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
                        modifier = Modifier.size(19.dp),
                        colorFilter = ColorFilter.tint(colors.statusDanger)
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            ProfileHeroHeader(
                title = server.name,
                iconUrl = server.iconUrl,
                isSkill = false,
                publisher = server.publisher.ifBlank { server.sourceProvider },
                providerLabel = server.sourceProvider,
                statusLabel = statusLabel,
                statusColor = statusColor,
                versionLabel = server.version.takeIf { it.isNotBlank() }?.let { "v$it" }
            )

            // Real metadata strip
            val stats = buildList {
                add("Transport" to server.transport.label)
                add("Tools" to server.discoveredTools.size.toString())
                add("Auth" to if (server.requiresAuth) "Required" else if (server.hasRequiredAuth()) "Configured" else "None")
                server.lastLatencyMs?.let { add("Latency" to "${it}ms") }
            }
            ProfileStatsStrip(stats = stats)

            // About
            if (server.summary.isNotBlank()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ProfileSectionLabel("About")
                    AirText(server.summary, style = AirCodeType.body, color = colors.textPrimary)
                }
            }

            // Links
            val links = buildProfileLinks(docsUrl = server.docsUrl, repoUrl = server.repoUrl)
            if (links.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ProfileSectionLabel("Links")
                    ProfileLinksCard(links = links, onOpen = { url -> runCatching { uriHandler.openUri(url) } })
                }
            }

            // Connection & Credentials
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ProfileSectionLabel("Connection")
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
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Image(
                                painter = rememberVectorPainter(Icons.Outlined.Lock),
                                contentDescription = null,
                                modifier = Modifier.size(13.dp),
                                colorFilter = ColorFilter.tint(colors.textSecondary)
                            )
                            AirText(
                                if (server.requiresAuth) "Credential (Keystore-encrypted)"
                                else "Credential (optional · Keystore-encrypted)",
                                style = AirCodeType.secondary.copy(fontWeight = FontWeight.Medium),
                                color = colors.textSecondary
                            )
                        }
                        SecretHeaderInput(
                            value = headerValue,
                            onValueChange = { headerValue = it },
                            placeholder = server.authHint,
                            showSecret = showSecret,
                            onToggleShow = { showSecret = !showSecret },
                            onPaste = {
                                val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                val clip = clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                                if (clip.isNotBlank()) headerValue = clip
                            }
                        )
                        AirText(
                            "Stored encrypted in Android Keystore and never written to mcp-servers.json.",
                            style = AirCodeType.secondary,
                            color = colors.textSecondary
                        )
                    }
                }
            }

            // Discovered tools explorer
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ProfileSectionLabel("Discovered Tools (${server.discoveredTools.size})")
                AirSurface(inset = true, modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (isBusy) {
                                AirLoadingIndicator(color = colors.accentBlue, size = 14.dp, strokeWidth = 1.8.dp)
                            } else {
                                Box(Modifier.size(8.dp).clip(CircleShape).background(statusColor))
                            }
                            AirText(
                                text = when {
                                    isBusy -> "Connecting & discovering tools…"
                                    server.lastStatus == McpConnectionStatus.CONNECTED && server.discoveredTools.isEmpty() ->
                                        "Connected · server exposed 0 tools"
                                    server.lastStatus == McpConnectionStatus.CONNECTED ->
                                        "Connected · ${server.discoveredTools.size} registered with agent"
                                    server.lastStatus == McpConnectionStatus.ERROR -> "Connection failed"
                                    else -> "Connect to inspect available tools"
                                },
                                style = AirCodeType.secondary.copy(fontWeight = FontWeight.Medium),
                                color = colors.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        server.lastError?.takeIf { it.isNotBlank() }?.let { err ->
                            AirText(err, style = AirCodeType.secondary, color = colors.statusDanger)
                        }

                        if (server.discoveredTools.isNotEmpty()) {
                            AirDivider()
                            server.discoveredTools.forEachIndexed { index, tool ->
                                if (index > 0) AirDivider()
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
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AirButton("Close", onClick = onDismiss, style = AirButtonStyle.QUIET, modifier = Modifier.weight(1f))
            AirButton(
                label = if (isBusy) "Connecting…" else if (transport == McpTransport.STDIO) "Save & Enable" else "Connect & Save",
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
internal fun RemoteMcpPreviewSheet(
    listing: RemoteMcpListing?,
    isBusy: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onInstall: (listing: RemoteMcpListing, headerName: String, headerValue: String, trusted: Boolean) -> Unit
) {
    val colors = LocalAirCodeColors.current
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current

    MarketplaceBottomSheet(visible = listing != null, onDismiss = onDismiss) {
        if (listing == null) return@MarketplaceBottomSheet
        var headerName by remember(listing.id) { mutableStateOf(listing.authHeaderName.ifBlank { "Authorization" }) }
        var headerValue by remember(listing.id) { mutableStateOf("") }
        var showSecret by remember(listing.id) { mutableStateOf(false) }
        var trusted by remember(listing.id) { mutableStateOf(false) }

        ProfileSheetTopBar(leadingLabel = "MCP Server Profile", onClose = onDismiss)

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            ProfileHeroHeader(
                title = listing.name,
                iconUrl = listing.iconUrl,
                isSkill = false,
                publisher = listing.publisher.ifBlank { listing.sourceProvider },
                providerLabel = listing.sourceProvider,
                statusLabel = if (listing.requiresAuth) "Auth required" else "No auth required",
                statusColor = if (listing.requiresAuth) colors.statusWarning else colors.statusSuccess,
                versionLabel = listing.version.takeIf { it.isNotBlank() }?.let { "v$it" }
            )

            // Real metadata strip
            val stats = buildList {
                add("Transport" to listing.transport.label)
                if (listing.version.isNotBlank()) add("Version" to listing.version)
                add("Auth" to if (listing.requiresAuth) "Required" else "Optional")
            }
            ProfileStatsStrip(stats = stats)

            // About
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ProfileSectionLabel("About")
                AirText(listing.description, style = AirCodeType.body, color = colors.textPrimary)
            }

            // Endpoint box
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ProfileSectionLabel("Endpoint")
                AirSurface(inset = true, modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        AirText(
                            listing.transport.label,
                            style = AirCodeType.secondary.copy(fontWeight = FontWeight.Medium),
                            color = colors.textSecondary
                        )
                        BasicText(
                            text = listing.endpoint,
                            style = TextStyle(
                                fontFamily = CodeFontFamily,
                                fontSize = 12.5.sp,
                                lineHeight = 18.sp,
                                color = colors.textPrimary
                            )
                        )
                        if (listing.id.isNotBlank()) {
                            Spacer(Modifier.height(2.dp))
                            BasicText(
                                text = "Registry ID: ${listing.id}",
                                style = TextStyle(
                                    fontFamily = CodeFontFamily,
                                    fontSize = 11.5.sp,
                                    color = colors.textSecondary
                                )
                            )
                        }
                    }
                }
            }

            // Links
            val links = buildProfileLinks(docsUrl = listing.docsUrl, repoUrl = listing.repoUrl)
            if (links.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ProfileSectionLabel("Links")
                    ProfileLinksCard(links = links, onOpen = { url -> runCatching { uriHandler.openUri(url) } })
                }
            }

            // Credentials setup
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ProfileSectionLabel(if (listing.requiresAuth) "Credentials Required" else "Optional Credentials")
                MarketplaceField(
                    label = if (listing.requiresAuth) "Required Auth Header" else "Header Name (optional)",
                    value = headerName,
                    onValueChange = { headerName = it },
                    placeholder = listing.authHeaderName.ifBlank { "Authorization" },
                    monospace = true
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Image(
                            painter = rememberVectorPainter(Icons.Outlined.Lock),
                            contentDescription = null,
                            modifier = Modifier.size(13.dp),
                            colorFilter = ColorFilter.tint(colors.textSecondary)
                        )
                        AirText(
                            if (listing.requiresAuth) "Credential Value (required · Keystore-encrypted)"
                            else "Credential Value (optional · Keystore-encrypted)",
                            style = AirCodeType.secondary.copy(fontWeight = FontWeight.Medium),
                            color = colors.textSecondary
                        )
                    }
                    SecretHeaderInput(
                        value = headerValue,
                        onValueChange = { headerValue = it },
                        placeholder = listing.authHint,
                        showSecret = showSecret,
                        onToggleShow = { showSecret = !showSecret },
                        onPaste = {
                            val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                            val clip = clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                            if (clip.isNotBlank()) headerValue = clip
                        }
                    )
                }
            }

            TrustConfirmationBanner(
                title = "External MCP Server Warning",
                body = "This external server runs outside Air Code and receives arguments when the agent calls its tools. Only connect to endpoints you trust.",
                checked = trusted,
                onCheckedChange = { trusted = it },
                modifier = Modifier.testTag("mcp_preview_trust_toggle")
            )

            errorMessage?.let { err ->
                AirSurface(inset = true, modifier = Modifier.fillMaxWidth()) {
                    AirText(err, style = AirCodeType.secondary, color = colors.statusDanger)
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        val missingRequiredCred = listing.requiresAuth && headerValue.isBlank()
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AirButton("Cancel", onClick = onDismiss, style = AirButtonStyle.QUIET, modifier = Modifier.weight(1f))
            AirButton(
                label = if (isBusy) "Connecting…" else if (missingRequiredCred) "Enter Credentials" else "Connect & Add",
                onClick = { onInstall(listing, headerName, headerValue, trusted) },
                enabled = !isBusy && trusted && !missingRequiredCred,
                modifier = Modifier.weight(1.4f).testTag("mcp_preview_confirm_install")
            )
        }
    }
}

@Composable
internal fun SkillDetailSheet(
    skill: SkillItemConfig?,
    isUpdating: Boolean,
    onDismiss: () -> Unit,
    onInstallOrToggle: (String, Boolean) -> Unit,
    onUpdateFromSource: (String) -> Unit,
    onSaveEdit: (id: String, name: String, summary: String, body: String) -> Unit,
    onUninstall: (String) -> Unit
) {
    val colors = LocalAirCodeColors.current
    val uriHandler = LocalUriHandler.current

    MarketplaceBottomSheet(visible = skill != null, onDismiss = onDismiss) {
        if (skill == null) return@MarketplaceBottomSheet
        var editMode by remember(skill.id) { mutableStateOf(false) }
        var editName by remember(skill.id) { mutableStateOf(skill.name) }
        var editSummary by remember(skill.id) { mutableStateOf(skill.summary) }
        var editMarkdown by remember(skill.id) { mutableStateOf(skill.markdownContent) }

        val statusLabel = when {
            !skill.installed -> "Not installed"
            skill.enabled -> "Enabled"
            else -> "Disabled"
        }
        val statusColor = when {
            !skill.installed -> colors.textSecondary
            skill.enabled -> colors.statusSuccess
            else -> colors.textSecondary
        }

        ProfileSheetTopBar(leadingLabel = "Skill Profile", onClose = onDismiss) {
            if (skill.installed && (!skill.remoteSkillId.isNullOrBlank() || !skill.sourceUrl.isNullOrBlank())) {
                AirIconButton(
                    contentDescription = "Update skill from source",
                    onClick = { onUpdateFromSource(skill.id) },
                    enabled = !isUpdating,
                    modifier = Modifier.testTag("skill_sheet_update")
                ) {
                    if (isUpdating) {
                        AirLoadingIndicator(color = colors.accentBlue, size = 18.dp, strokeWidth = 2.dp)
                    } else {
                        Image(
                            painter = rememberVectorPainter(Icons.Outlined.Refresh),
                            contentDescription = null,
                            modifier = Modifier.size(19.dp),
                            colorFilter = ColorFilter.tint(colors.accentBlue)
                        )
                    }
                }
            }
            if (skill.installed) {
                AirIconButton(
                    contentDescription = "Remove skill",
                    onClick = {
                        onUninstall(skill.id)
                        onDismiss()
                    },
                    modifier = Modifier.testTag("skill_sheet_uninstall")
                ) {
                    Image(
                        painter = rememberVectorPainter(Icons.Outlined.DeleteOutline),
                        contentDescription = null,
                        modifier = Modifier.size(19.dp),
                        colorFilter = ColorFilter.tint(colors.statusDanger)
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            ProfileHeroHeader(
                title = skill.name,
                iconUrl = skill.iconUrl,
                isSkill = true,
                publisher = skill.author.ifBlank { skill.sourceProvider.ifBlank { "Custom Skill" } },
                providerLabel = skill.sourceProvider.ifBlank { "Local" },
                statusLabel = statusLabel,
                statusColor = statusColor,
                versionLabel = skill.version.takeIf { it.isNotBlank() }?.let { "v$it" }
            )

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
                    minHeightDp = 240
                )
            } else {
                val stats = buildList {
                    if (skill.installs > 0) add("Installs" to formatInstallCount(skill.installs))
                    if (skill.license.isNotBlank()) add("License" to skill.license)
                    if (skill.version.isNotBlank()) add("Version" to skill.version)
                    add("Slug" to skill.slug)
                }
                ProfileStatsStrip(stats = stats)

                if (skill.summary.isNotBlank()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ProfileSectionLabel("About")
                        AirText(skill.summary, style = AirCodeType.body, color = colors.textPrimary)
                    }
                }

                // Local runtime path + source link
                val links = buildList {
                    skill.sourceUrl?.takeIf { isSafeExternalLink(it) }?.let { src ->
                        val label = if (src.contains("github.com", ignoreCase = true)) "Repository / Source" else "Source Page"
                        val icon = if (src.contains("github.com", ignoreCase = true)) Icons.Outlined.Code else Icons.Outlined.Language
                        add(ProfileLink(label = label, url = src, icon = icon))
                    }
                }
                if (links.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ProfileSectionLabel("Source")
                        ProfileLinksCard(links = links, onOpen = { url -> runCatching { uriHandler.openUri(url) } })
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ProfileSectionLabel("Agent Path")
                    AirSurface(inset = true, modifier = Modifier.fillMaxWidth()) {
                        BasicText(
                            text = "pi-agent/skills/${skill.slug}/SKILL.md",
                            style = TextStyle(fontFamily = CodeFontFamily, fontSize = 12.sp, color = colors.textSecondary)
                        )
                    }
                }

                SkillMarkdownProfileViewer(markdown = skill.markdownContent)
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
                        skill.enabled -> "Disable Skill"
                        else -> "Enable Skill"
                    },
                    onClick = {
                        onInstallOrToggle(skill.id, targetActive)
                        onDismiss()
                    },
                    style = if (skill.installed && skill.enabled) AirButtonStyle.QUIET else AirButtonStyle.PRIMARY,
                    modifier = Modifier.weight(1.3f).testTag("skill_sheet_primary_action")
                )
            }
        }
    }
}

@Composable
internal fun RemoteSkillPreviewSheet(
    listing: RemoteSkillListing? = null,
    preview: RemoteSkillPreview?,
    isLoading: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onInstall: (RemoteSkillPreview, Boolean) -> Unit
) {
    val colors = LocalAirCodeColors.current
    val uriHandler = LocalUriHandler.current
    val activeListing = preview?.listing ?: listing

    MarketplaceBottomSheet(visible = activeListing != null || isLoading, onDismiss = onDismiss) {
        var trusted by remember(activeListing?.id) { mutableStateOf(false) }

        ProfileSheetTopBar(leadingLabel = "Skill Profile", onClose = onDismiss)

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (activeListing != null) {
                ProfileHeroHeader(
                    title = activeListing.name,
                    iconUrl = activeListing.iconUrl,
                    isSkill = true,
                    publisher = activeListing.source.ifBlank { activeListing.sourceProvider },
                    providerLabel = activeListing.sourceProvider,
                    statusLabel = "Not installed",
                    statusColor = colors.textSecondary,
                    versionLabel = (preview?.document?.version?.takeIf { it.isNotBlank() } ?: activeListing.version.takeIf { it.isNotBlank() })?.let { "v$it" }
                )

                val stats = buildList {
                    if (activeListing.installs > 0) add("Installs" to formatInstallCount(activeListing.installs))
                    val lic = preview?.fetchedLicense?.takeIf { it.isNotBlank() } ?: activeListing.license
                    if (lic.isNotBlank()) add("License" to lic)
                    val ver = preview?.document?.version?.takeIf { it.isNotBlank() } ?: activeListing.version
                    if (ver.isNotBlank()) add("Version" to ver)
                    add("Source" to if (activeListing.sourceProvider.contains("GitHub", ignoreCase = true)) "GitHub" else activeListing.sourceProvider)
                }
                ProfileStatsStrip(stats = stats)
            }

            if (isLoading && preview == null) {
                AirSurface(inset = true, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AirLoadingIndicator(color = colors.accentBlue, size = 20.dp, strokeWidth = 2.dp)
                        Spacer(Modifier.width(12.dp))
                        AirText("Downloading and validating SKILL.md…", style = AirCodeType.secondary, color = colors.textSecondary)
                    }
                }
                errorMessage?.let { err ->
                    AirSurface(inset = true, modifier = Modifier.fillMaxWidth()) {
                        AirText(err, style = AirCodeType.secondary, color = colors.statusDanger)
                    }
                }
            } else if (preview != null) {
                // About
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ProfileSectionLabel("About")
                    AirText(preview.document.summary, style = AirCodeType.body, color = colors.textPrimary)
                }

                // Links
                val links = buildList {
                    val primarySrc = preview.listing.pageUrl.ifBlank { preview.rawUrl }
                    if (isSafeExternalLink(primarySrc)) {
                        val isGh = primarySrc.contains("github.com", ignoreCase = true)
                        add(ProfileLink(if (isGh) "GitHub Repository" else "Skill Page", primarySrc, if (isGh) Icons.Outlined.Code else Icons.Outlined.Language))
                    }
                    if (isSafeExternalLink(preview.rawUrl) && preview.rawUrl != primarySrc) {
                        add(ProfileLink("Raw SKILL.md", preview.rawUrl, Icons.Outlined.Link))
                    }
                }
                if (links.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ProfileSectionLabel("Source")
                        ProfileLinksCard(links = links, onOpen = { url -> runCatching { uriHandler.openUri(url) } })
                    }
                }

                if (preview.document.warnings.isNotEmpty()) {
                    AirSurface(inset = true, modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Image(
                                    painter = rememberVectorPainter(Icons.Outlined.WarningAmber),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    colorFilter = ColorFilter.tint(colors.statusDanger)
                                )
                                AirText("Validation Notes", style = AirCodeType.secondary.copy(fontWeight = FontWeight.SemiBold), color = colors.statusDanger)
                            }
                            preview.document.warnings.forEach { warn ->
                                AirText("• $warn", style = AirCodeType.secondary, color = colors.textSecondary)
                            }
                        }
                    }
                }

                SkillMarkdownProfileViewer(markdown = preview.document.markdownContent)

                TrustConfirmationBanner(
                    title = "External Skill Safety Notice",
                    body = "External skills supply agent workflow instructions when enabled. Newly installed external skills start disabled by default until you turn them on.",
                    checked = trusted,
                    onCheckedChange = { trusted = it },
                    modifier = Modifier.testTag("skill_preview_trust_toggle")
                )

                errorMessage?.let { err ->
                    AirSurface(inset = true, modifier = Modifier.fillMaxWidth()) {
                        AirText(err, style = AirCodeType.secondary, color = colors.statusDanger)
                    }
                }
            } else if (errorMessage != null) {
                AirSurface(inset = true, modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        AirText("Could not load SKILL.md", style = AirCodeType.secondary.copy(fontWeight = FontWeight.SemiBold), color = colors.statusDanger)
                        AirText(errorMessage, style = AirCodeType.secondary, color = colors.textSecondary)
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AirButton(
                label = if (preview == null) "Close" else "Cancel",
                onClick = onDismiss,
                style = AirButtonStyle.QUIET,
                modifier = Modifier.weight(1f)
            )
            if (preview != null) {
                AirButton(
                    label = "Install (Disabled)",
                    onClick = { onInstall(preview, trusted) },
                    enabled = trusted,
                    modifier = Modifier.weight(1.4f).testTag("skill_preview_confirm_install")
                )
            }
        }
    }
}

// -----------------------------------------------------------------------------
// Reusable Profile Components
// -----------------------------------------------------------------------------

@Composable
private fun ProfileSheetTopBar(
    leadingLabel: String,
    onClose: () -> Unit,
    trailingActions: @Composable () -> Unit = {}
) {
    val colors = LocalAirCodeColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AirText(
            leadingLabel,
            style = AirCodeType.secondary.copy(fontWeight = FontWeight.Medium),
            color = colors.textSecondary,
            modifier = Modifier.weight(1f)
        )
        trailingActions()
        AirIconButton(contentDescription = "Close", onClick = onClose) {
            Image(
                painter = rememberVectorPainter(Icons.Outlined.Close),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                colorFilter = ColorFilter.tint(colors.textSecondary)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfileHeroHeader(
    title: String,
    iconUrl: String,
    isSkill: Boolean,
    publisher: String,
    providerLabel: String,
    statusLabel: String,
    statusColor: Color,
    versionLabel: String? = null
) {
    val colors = LocalAirCodeColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        MarketplaceAvatar(
            title = title,
            iconUrl = iconUrl,
            isSkill = isSkill,
            size = 68.dp,
            cornerRadius = 18.dp
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            AirText(
                title,
                style = AirCodeType.title.copy(fontSize = 20.sp, lineHeight = 25.sp),
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (publisher.isNotBlank()) {
                AirText(
                    publisher,
                    style = AirCodeType.secondary.copy(fontWeight = FontWeight.Medium),
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(2.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ProfileBadge(
                    label = statusLabel,
                    dotColor = statusColor,
                    textColor = colors.textPrimary,
                    bgColor = colors.fill
                )
                if (providerLabel.isNotBlank()) {
                    ProfileBadge(
                        label = providerLabel,
                        textColor = colors.textSecondary,
                        bgColor = colors.subtleSurface
                    )
                }
                if (!versionLabel.isNullOrBlank()) {
                    ProfileBadge(
                        label = versionLabel,
                        textColor = colors.textSecondary,
                        bgColor = colors.subtleSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun ProfileBadge(
    label: String,
    textColor: Color,
    bgColor: Color,
    dotColor: Color? = null
) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(bgColor)
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (dotColor != null) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(dotColor))
        }
        BasicText(
            text = label,
            style = TextStyle(fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = textColor),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ProfileStatsStrip(stats: List<Pair<String, String>>) {
    if (stats.isEmpty()) return
    val colors = LocalAirCodeColors.current
    AirSurface(inset = true, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            stats.forEachIndexed { idx, (label, value) ->
                if (idx > 0) {
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(28.dp)
                            .background(colors.hairlineBorder)
                    )
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    BasicText(
                        text = value,
                        style = TextStyle(
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary,
                            textAlign = TextAlign.Center
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    BasicText(
                        text = label.uppercase(),
                        style = TextStyle(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 0.5.sp,
                            color = colors.textSecondary,
                            textAlign = TextAlign.Center
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun ProfileSectionLabel(label: String) {
    val colors = LocalAirCodeColors.current
    AirText(
        label,
        style = AirCodeType.sectionLabel.copy(fontWeight = FontWeight.SemiBold),
        color = colors.textSecondary
    )
}

private data class ProfileLink(val label: String, val url: String, val icon: ImageVector)

private fun buildProfileLinks(docsUrl: String, repoUrl: String): List<ProfileLink> {
    val result = mutableListOf<ProfileLink>()
    val cleanDocs = docsUrl.trim()
    val cleanRepo = repoUrl.trim()
    if (isSafeExternalLink(cleanRepo)) {
        result += ProfileLink(
            label = if (cleanRepo.contains("github.com", ignoreCase = true)) "GitHub Repository" else "Source Repository",
            url = cleanRepo,
            icon = Icons.Outlined.Code
        )
    }
    if (isSafeExternalLink(cleanDocs) && !cleanDocs.equals(cleanRepo, ignoreCase = true)) {
        result += ProfileLink(
            label = "Website & Docs",
            url = cleanDocs,
            icon = Icons.Outlined.Language
        )
    }
    return result
}

@Composable
private fun ProfileLinksCard(links: List<ProfileLink>, onOpen: (String) -> Unit) {
    val colors = LocalAirCodeColors.current
    AirSurface(inset = true, modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            links.forEachIndexed { idx, link ->
                if (idx > 0) AirDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(role = Role.Button) { onOpen(link.url) }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Image(
                        painter = rememberVectorPainter(link.icon),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        colorFilter = ColorFilter.tint(colors.accentBlue)
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        AirText(link.label, style = AirCodeType.secondary.copy(fontWeight = FontWeight.Medium), color = colors.textPrimary)
                        AirText(
                            link.url.removePrefix("https://").removePrefix("http://"),
                            style = AirCodeType.secondary,
                            color = colors.accentBlue,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Image(
                        painter = rememberVectorPainter(Icons.Outlined.OpenInNew),
                        contentDescription = "Open ${link.label}",
                        modifier = Modifier.size(16.dp),
                        colorFilter = ColorFilter.tint(colors.textSecondary)
                    )
                }
            }
        }
    }
}

@Composable
private fun SkillMarkdownProfileViewer(markdown: String) {
    val colors = LocalAirCodeColors.current
    var showRaw by remember(markdown) { mutableStateOf(false) }
    val bodyWithoutFrontmatter = remember(markdown) { stripYamlFrontmatter(markdown) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.weight(1f)) {
                ProfileSectionLabel("SKILL.md Instructions")
            }
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button) { showRaw = !showRaw }
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                AirText(
                    if (showRaw) "Formatted" else "Raw",
                    style = AirCodeType.secondary.copy(fontWeight = FontWeight.Medium),
                    color = colors.accentBlue
                )
            }
        }

        AirSurface(inset = true, modifier = Modifier.fillMaxWidth()) {
            if (showRaw) {
                BasicText(
                    text = markdown,
                    style = TextStyle(
                        fontFamily = CodeFontFamily,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        color = colors.textPrimary
                    )
                )
            } else {
                val lines = remember(bodyWithoutFrontmatter) { bodyWithoutFrontmatter.lines() }
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    var inCodeFence = false
                    val fenceBuffer = StringBuilder()

                    fun renderSimpleLine(line: String): (@Composable () -> Unit)? {
                        val trimmed = line.trimEnd()
                        if (trimmed.isBlank()) return { Spacer(Modifier.height(4.dp)) }
                        return when {
                            trimmed.startsWith("### ") -> ({
                                AirText(
                                    trimmed.removePrefix("### "),
                                    style = AirCodeType.secondary.copy(fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp),
                                    color = colors.textPrimary
                                )
                            })
                            trimmed.startsWith("## ") -> ({
                                Spacer(Modifier.height(2.dp))
                                AirText(
                                    trimmed.removePrefix("## "),
                                    style = AirCodeType.rowTitle.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.textPrimary
                                )
                            })
                            trimmed.startsWith("# ") -> ({
                                Spacer(Modifier.height(2.dp))
                                AirText(
                                    trimmed.removePrefix("# "),
                                    style = AirCodeType.title.copy(fontSize = 16.sp),
                                    color = colors.textPrimary
                                )
                            })
                            trimmed.startsWith("- ") || trimmed.startsWith("* ") -> ({
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    AirText("•", style = AirCodeType.secondary, color = colors.textSecondary)
                                    AirText(
                                        trimmed.drop(2),
                                        style = AirCodeType.secondary.copy(lineHeight = 19.sp),
                                        color = colors.textPrimary,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            })
                            else -> ({
                                AirText(
                                    trimmed,
                                    style = AirCodeType.secondary.copy(lineHeight = 19.sp),
                                    color = colors.textSecondary
                                )
                            })
                        }
                    }

                    lines.forEach { rawLine ->
                        if (rawLine.trimStart().startsWith("```")) {
                            if (inCodeFence) {
                                val snippet = fenceBuffer.toString().trimEnd()
                                fenceBuffer.clear()
                                inCodeFence = false
                                if (snippet.isNotEmpty()) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(colors.canvas)
                                            .border(0.75.dp, colors.hairlineBorder, RoundedCornerShape(10.dp))
                                            .horizontalScroll(rememberScrollState())
                                            .padding(10.dp)
                                    ) {
                                        BasicText(
                                            text = snippet,
                                            style = TextStyle(
                                                fontFamily = CodeFontFamily,
                                                fontSize = 11.5.sp,
                                                lineHeight = 17.sp,
                                                color = colors.textPrimary
                                            )
                                        )
                                    }
                                }
                            } else {
                                inCodeFence = true
                            }
                        } else if (inCodeFence) {
                            fenceBuffer.append(rawLine).append('\n')
                        } else {
                            renderSimpleLine(rawLine)?.invoke()
                        }
                    }

                    if (inCodeFence && fenceBuffer.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.canvas)
                                .border(0.75.dp, colors.hairlineBorder, RoundedCornerShape(10.dp))
                                .horizontalScroll(rememberScrollState())
                                .padding(10.dp)
                        ) {
                            BasicText(
                                text = fenceBuffer.toString().trimEnd(),
                                style = TextStyle(
                                    fontFamily = CodeFontFamily,
                                    fontSize = 11.5.sp,
                                    lineHeight = 17.sp,
                                    color = colors.textPrimary
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun stripYamlFrontmatter(markdown: String): String {
    val trimmed = markdown.trimStart()
    if (!trimmed.startsWith("---")) return markdown
    val endIdx = trimmed.indexOf("\n---", startIndex = 3)
    if (endIdx < 0) return markdown
    val after = trimmed.substring(endIdx + 4).trimStart()
    return after.ifBlank { markdown }
}

@Composable
private fun TrustConfirmationBanner(
    title: String,
    body: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAirCodeColors.current
    AirSurface(inset = true, modifier = modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Image(
                    painter = rememberVectorPainter(Icons.Outlined.Shield),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    colorFilter = ColorFilter.tint(colors.accentBlue)
                )
                AirText(title, style = AirCodeType.secondary.copy(fontWeight = FontWeight.SemiBold), color = colors.textPrimary)
            }
            AirText(body, style = AirCodeType.secondary, color = colors.textSecondary)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .toggleable(value = checked, role = Role.Checkbox, onValueChange = onCheckedChange)
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (checked) colors.accentBlue else colors.surface)
                        .border(1.dp, if (checked) colors.accentBlue else colors.hairlineBorder, RoundedCornerShape(6.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (checked) {
                        Image(
                            painter = rememberVectorPainter(Icons.Outlined.Check),
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            colorFilter = ColorFilter.tint(Color.White)
                        )
                    }
                }
                AirText(
                    "I have reviewed the source and trust this integration",
                    style = AirCodeType.secondary.copy(fontWeight = FontWeight.Medium),
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun SecretHeaderInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    showSecret: Boolean,
    onToggleShow: () -> Unit,
    onPaste: () -> Unit
) {
    val colors = LocalAirCodeColors.current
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
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(fontFamily = CodeFontFamily, fontSize = 13.sp, color = colors.textPrimary),
            cursorBrush = SolidColor(colors.accentBlue),
            visualTransformation = if (showSecret) VisualTransformation.None else PasswordVisualTransformation(),
            modifier = Modifier.weight(1f).padding(vertical = 10.dp),
            decorationBox = { inner ->
                Box {
                    if (value.isEmpty()) {
                        AirText(placeholder, style = AirCodeType.secondary, color = colors.textSecondary)
                    }
                    inner()
                }
            }
        )
        AirButton("Paste", onClick = onPaste, style = AirButtonStyle.QUIET)
        AirIconButton(
            contentDescription = if (showSecret) "Hide token" else "Show token",
            onClick = onToggleShow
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
        var mcpName by remember(visible) { mutableStateOf("") }
        var mcpSummary by remember(visible) { mutableStateOf("") }
        var mcpTransport by remember(visible) { mutableStateOf(McpTransport.STREAMABLE_HTTP) }
        var mcpUrl by remember(visible) { mutableStateOf("") }
        var mcpCommand by remember(visible) { mutableStateOf("") }
        var mcpArgs by remember(visible) { mutableStateOf("") }
        var mcpHeaderName by remember(visible) { mutableStateOf("Authorization") }
        var mcpHeaderVal by remember(visible) { mutableStateOf("") }
        var showCustomSecret by remember(visible) { mutableStateOf(false) }

        var skillUrl by remember(visible) { mutableStateOf("") }
        var skillName by remember(visible) { mutableStateOf("") }
        var skillSummary by remember(visible) { mutableStateOf("") }
        var skillBody by remember(visible) { mutableStateOf("# Instructions\n\nDescribe the workflow, coding conventions, or checks the agent should follow.") }

        ProfileSheetTopBar(leadingLabel = "Add Integration", onClose = onDismiss)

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
                        val context = LocalContext.current
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            AirText("Auth Header Value (optional · Keystore-encrypted)", style = AirCodeType.secondary.copy(fontWeight = FontWeight.Medium), color = colors.textSecondary)
                            SecretHeaderInput(
                                value = mcpHeaderVal,
                                onValueChange = { mcpHeaderVal = it },
                                placeholder = "Bearer sk-...",
                                showSecret = showCustomSecret,
                                onToggleShow = { showCustomSecret = !showCustomSecret },
                                onPaste = {
                                    val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                    val clip = clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                                    if (clip.isNotBlank()) mcpHeaderVal = clip
                                }
                            )
                        }
                    }
                }

                CustomCreateMode.IMPORT_SKILL -> {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Image(painter = rememberVectorPainter(Icons.Outlined.Link), contentDescription = null, modifier = Modifier.size(18.dp), colorFilter = ColorFilter.tint(colors.accentBlue))
                        AirText("Paste an HTTPS GitHub or raw SKILL.md URL. Imported external skills stay disabled until you inspect and enable them.", style = AirCodeType.secondary, color = colors.textSecondary)
                    }
                    MarketplaceField(
                        label = "HTTPS SKILL.md URL",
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
                    label = if (isImporting) "Importing…" else "Import (Disabled)",
                    onClick = { onImportSkillUrl(skillUrl) },
                    enabled = !isImporting && skillUrl.trim().startsWith("https://"),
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
