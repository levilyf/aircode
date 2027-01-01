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
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.marketplace.McpOAuthUiState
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
import com.example.ui.components.AirPopupItem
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
    oauthState: McpOAuthUiState = McpOAuthUiState.Idle,
    onStartOAuth: (server: McpServerConfig, customClientId: String) -> Unit = { _, _ -> },
    onClearOAuthState: () -> Unit = {},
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
    if (server == null) return
    val colors = LocalAirCodeColors.current
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current

    var selectedTab by remember(server.id) { mutableIntStateOf(0) }
    var overflowOpen by remember(server.id) { mutableStateOf(false) }
    var showAdvancedHeader by remember(server.id) { mutableStateOf(false) }
    var customClientId by remember(server.id) { mutableStateOf("") }
    var showCustomClientId by remember(server.id) { mutableStateOf(false) }

    val serverOAuthState = remember(oauthState, server.id) {
        when (oauthState) {
            is McpOAuthUiState.Discovering -> if (oauthState.targetKey == server.id) oauthState else McpOAuthUiState.Idle
            is McpOAuthUiState.AwaitingBrowser -> if (oauthState.targetKey == server.id) oauthState else McpOAuthUiState.Idle
            is McpOAuthUiState.Exchanging -> if (oauthState.targetKey == server.id) oauthState else McpOAuthUiState.Idle
            is McpOAuthUiState.Error -> if (oauthState.targetKey == server.id) oauthState else McpOAuthUiState.Idle
            McpOAuthUiState.Idle -> McpOAuthUiState.Idle
        }
    }
    val oauthBusy = serverOAuthState is McpOAuthUiState.Discovering || serverOAuthState is McpOAuthUiState.Exchanging
    LaunchedEffect(serverOAuthState) {
        if (serverOAuthState is McpOAuthUiState.Error && serverOAuthState.needsClientId) {
            showCustomClientId = true
        }
    }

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

    val scrollState = rememberScrollState()
    val showTopTitle by remember { derivedStateOf { scrollState.value > 220 } }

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
    val links = remember(server.docsUrl, server.repoUrl) {
        buildProfileLinks(docsUrl = server.docsUrl, repoUrl = server.repoUrl)
    }
    val primaryPublisherUrl = remember(server.repoUrl, server.docsUrl) {
        listOf(server.repoUrl, server.docsUrl).firstOrNull { isSafeExternalLink(it) }
    }
    val metadataItems = remember(server.transport, server.requiresAuth, server.version, server.lastLatencyMs) {
        buildList {
            add(server.transport.label)
            if (server.requiresAuth) add("Auth required")
            if (server.version.isNotBlank()) add("v${server.version}")
            server.lastLatencyMs?.let { add("${it}ms") }
        }
    }

    val tabs = remember(server.discoveredTools.size) {
        listOf(
            "Overview",
            if (server.discoveredTools.isNotEmpty()) "Tools (${server.discoveredTools.size})" else "Tools",
            "Setup"
        )
    }

    MarketplaceProfileDialog(
        visible = true,
        title = server.name,
        showTopTitle = showTopTitle,
        isBusy = isBusy,
        onDismiss = onDismiss,
        overflowExpanded = overflowOpen,
        onOverflowToggle = { overflowOpen = it },
        overflowContent = {
            if (server.installed && transport != McpTransport.STDIO) {
                AirPopupItem(
                    label = "Refresh tools",
                    icon = Icons.Outlined.Refresh,
                    onClick = {
                        overflowOpen = false
                        onTestOnly(server.id)
                    }
                )
            }
            if (server.url.isNotBlank()) {
                AirPopupItem(
                    label = "Copy endpoint",
                    icon = Icons.Outlined.ContentCopy,
                    onClick = {
                        copyTextToClipboard(context, "Endpoint URL", server.url)
                        overflowOpen = false
                    }
                )
            }
            AirPopupItem(
                label = "Edit setup",
                icon = Icons.Outlined.Tune,
                onClick = {
                    overflowOpen = false
                    selectedTab = 2
                }
            )
            if (server.installed) {
                AirDivider(modifier = Modifier.padding(vertical = 4.dp))
                AirPopupItem(
                    label = "Remove server",
                    icon = Icons.Outlined.DeleteOutline,
                    destructive = true,
                    onClick = {
                        overflowOpen = false
                        onUninstall(server.id)
                        onDismiss()
                    }
                )
            }
        },
        bottomBar = if (selectedTab == 2) {
            {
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
                    modifier = Modifier.fillMaxWidth().testTag("mcp_sheet_save_button")
                )
            }
        } else null
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
        ) {
            ProfileHeroSection(
                title = server.name,
                iconUrl = server.iconUrl,
                isSkill = false,
                publisher = server.publisher.ifBlank { server.sourceProvider },
                onPublisherClick = primaryPublisherUrl?.let { target -> { runCatching { uriHandler.openUri(target) } } },
                metadataItems = metadataItems,
                statusLabel = statusLabel,
                statusColor = statusColor,
                primaryAction = {
                    val heroLabel = when {
                        isBusy || server.lastStatus == McpConnectionStatus.CONNECTING -> "Connecting…"
                        server.lastStatus == McpConnectionStatus.ERROR -> "Retry Connection"
                        server.lastStatus == McpConnectionStatus.CONNECTED -> "Refresh Tools"
                        else -> "Connect"
                    }
                    HeroPrimaryPill(
                        label = heroLabel,
                        busy = isBusy,
                        quiet = server.lastStatus == McpConnectionStatus.CONNECTED,
                        onClick = {
                            if (transport == McpTransport.STDIO) {
                                selectedTab = 2
                            } else {
                                onTestOnly(server.id)
                            }
                        }
                    )
                }
            )

            ProfileUnderlineTabs(
                tabs = tabs,
                selectedIndex = selectedTab,
                onSelect = { selectedTab = it }
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(22.dp)
            ) {
                when (selectedTab) {
                    0 -> {
                        server.lastError?.takeIf { it.isNotBlank() }?.let { err ->
                            ProfileInlineNotice(
                                icon = Icons.Outlined.WarningAmber,
                                tint = colors.statusDanger,
                                text = err
                            )
                        }

                        if (server.summary.isNotBlank()) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                ProfileSectionHeading("About")
                                AirText(
                                    server.summary,
                                    style = AirCodeType.body.copy(fontSize = 15.sp, lineHeight = 22.sp),
                                    color = colors.textPrimary
                                )
                            }
                        }

                        val endpointDisplay = if (transport == McpTransport.STDIO) {
                            listOf(command, argsText).filter { it.isNotBlank() }.joinToString(" ")
                        } else {
                            url
                        }
                        if (endpointDisplay.isNotBlank()) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                ProfileSectionHeading(if (transport == McpTransport.STDIO) "Command" else "Endpoint")
                                ProfileCopyableRow(
                                    label = if (transport == McpTransport.STDIO) "Command" else "Endpoint URL",
                                    value = endpointDisplay,
                                    subtitle = server.sourceProvider.takeIf { it.isNotBlank() }
                                )
                            }
                        }

                        if (links.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                ProfileSectionHeading("Links")
                                ProfileFlatLinks(
                                    links = links,
                                    onOpen = { target -> runCatching { uriHandler.openUri(target) } }
                                )
                            }
                        }

                        if (server.discoveredTools.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clickable(role = Role.Button) { selectedTab = 1 }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AirText(
                                    "Explore ${server.discoveredTools.size} discovered tools",
                                    style = AirCodeType.rowTitle.copy(fontWeight = FontWeight.Medium),
                                    color = colors.accentBlue,
                                    modifier = Modifier.weight(1f)
                                )
                                Image(
                                    painter = rememberVectorPainter(Icons.Outlined.ExpandMore),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    colorFilter = ColorFilter.tint(colors.accentBlue)
                                )
                            }
                        }
                    }

                    1 -> {
                        if (server.discoveredTools.isEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                AirText(
                                    when {
                                        isBusy -> "Discovering tools…"
                                        server.lastStatus == McpConnectionStatus.CONNECTED -> "This server exposed 0 tools."
                                        server.lastStatus == McpConnectionStatus.ERROR -> "Connection failed before tools could load."
                                        else -> "Connect to discover this server's tools."
                                    },
                                    style = AirCodeType.body,
                                    color = colors.textSecondary,
                                    textAlign = TextAlign.Center
                                )
                                if (server.lastStatus != McpConnectionStatus.CONNECTED && transport != McpTransport.STDIO) {
                                    AirButton(
                                        label = "Connect",
                                        onClick = { onTestOnly(server.id) },
                                        enabled = !isBusy,
                                        style = AirButtonStyle.QUIET
                                    )
                                }
                            }
                        } else {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                server.discoveredTools.forEachIndexed { index, tool ->
                                    if (index > 0) AirDivider()
                                    ProfileToolRow(serverSlug = server.slug, tool = tool)
                                }
                            }
                        }
                    }

                    2 -> {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            ProfileSectionHeading("Transport")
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

                                if (url.startsWith("https://", ignoreCase = true)) {
                                    McpOAuthActionBlock(
                                        oauthState = serverOAuthState,
                                        customClientId = customClientId,
                                        onCustomClientIdChange = { customClientId = it },
                                        showClientId = showCustomClientId,
                                        onToggleClientId = { showCustomClientId = !showCustomClientId },
                                        onStartOAuth = { onStartOAuth(server, customClientId) },
                                        onDismissError = onClearOAuthState,
                                        enabled = !isBusy && !oauthBusy
                                    )
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Image(
                                            painter = rememberVectorPainter(Icons.Outlined.Lock),
                                            contentDescription = null,
                                            modifier = Modifier.size(13.dp),
                                            colorFilter = ColorFilter.tint(colors.textSecondary)
                                        )
                                        AirText(
                                            if (server.requiresAuth) "Or paste credential (Keystore-encrypted)"
                                            else "Or paste credential (optional, Keystore-encrypted)",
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
                                        "Encrypted in Android Keystore and never written to mcp-servers.json.",
                                        style = AirCodeType.secondary,
                                        color = colors.textSecondary
                                    )
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .clickable(role = Role.Button) { showAdvancedHeader = !showAdvancedHeader },
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    AirText(
                                        "Advanced header name ($headerName)",
                                        style = AirCodeType.secondary.copy(fontWeight = FontWeight.Medium),
                                        color = colors.textSecondary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Image(
                                        painter = rememberVectorPainter(
                                            if (showAdvancedHeader) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore
                                        ),
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        colorFilter = ColorFilter.tint(colors.textSecondary)
                                    )
                                }
                                AnimatedVisibility(visible = showAdvancedHeader) {
                                    MarketplaceField(
                                        label = "Auth / Custom Header Name",
                                        value = headerName,
                                        onValueChange = { headerName = it },
                                        placeholder = "Authorization",
                                        monospace = true
                                    )
                                }
                            }

                            if (server.installed) {
                                Spacer(Modifier.height(6.dp))
                                AirDivider()
                                Spacer(Modifier.height(4.dp))
                                AirButton(
                                    label = "Remove Server",
                                    onClick = {
                                        onUninstall(server.id)
                                        onDismiss()
                                    },
                                    style = AirButtonStyle.DANGER,
                                    modifier = Modifier.fillMaxWidth().testTag("mcp_sheet_uninstall")
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun RemoteMcpPreviewSheet(
    listing: RemoteMcpListing?,
    isBusy: Boolean,
    errorMessage: String?,
    oauthState: McpOAuthUiState = McpOAuthUiState.Idle,
    onStartOAuth: (listing: RemoteMcpListing, customClientId: String, trusted: Boolean) -> Unit = { _, _, _ -> },
    onClearOAuthState: () -> Unit = {},
    onDismiss: () -> Unit,
    onInstall: (listing: RemoteMcpListing, headerName: String, headerValue: String, trusted: Boolean) -> Unit
) {
    if (listing == null) return
    val colors = LocalAirCodeColors.current
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current

    var showInstallSheet by remember(listing.id) { mutableStateOf(false) }
    var useOAuth by remember(listing.id) { mutableStateOf(listing.requiresAuth && listing.endpoint.startsWith("https://", ignoreCase = true)) }
    var headerName by remember(listing.id) { mutableStateOf(listing.authHeaderName.ifBlank { "Authorization" }) }
    var headerValue by remember(listing.id) { mutableStateOf("") }
    var customClientId by remember(listing.id) { mutableStateOf("") }
    var showCustomClientId by remember(listing.id) { mutableStateOf(false) }
    var showSecret by remember(listing.id) { mutableStateOf(false) }
    var showAdvancedHeader by remember(listing.id) { mutableStateOf(false) }
    var trusted by remember(listing.id) { mutableStateOf(false) }
    var overflowOpen by remember(listing.id) { mutableStateOf(false) }

    val listingOAuthState = remember(oauthState, listing.id) {
        when (oauthState) {
            is McpOAuthUiState.Discovering -> if (oauthState.targetKey == listing.id) oauthState else McpOAuthUiState.Idle
            is McpOAuthUiState.AwaitingBrowser -> if (oauthState.targetKey == listing.id) oauthState else McpOAuthUiState.Idle
            is McpOAuthUiState.Exchanging -> if (oauthState.targetKey == listing.id) oauthState else McpOAuthUiState.Idle
            is McpOAuthUiState.Error -> if (oauthState.targetKey == listing.id) oauthState else McpOAuthUiState.Idle
            McpOAuthUiState.Idle -> McpOAuthUiState.Idle
        }
    }
    val oauthBusy = listingOAuthState is McpOAuthUiState.Discovering || listingOAuthState is McpOAuthUiState.Exchanging
    val anyBusy = isBusy || oauthBusy

    val scrollState = rememberScrollState()
    val showTopTitle by remember { derivedStateOf { scrollState.value > 220 } }

    LaunchedEffect(errorMessage, listingOAuthState) {
        if (!errorMessage.isNullOrBlank()) showInstallSheet = true
        if (listingOAuthState !is McpOAuthUiState.Idle) {
            showInstallSheet = true
            if (listingOAuthState is McpOAuthUiState.Error && listingOAuthState.needsClientId) {
                showCustomClientId = true
            }
        }
    }

    val links = remember(listing.docsUrl, listing.repoUrl) {
        buildProfileLinks(docsUrl = listing.docsUrl, repoUrl = listing.repoUrl)
    }
    val primaryPublisherUrl = remember(listing.repoUrl, listing.docsUrl) {
        listOf(listing.repoUrl, listing.docsUrl).firstOrNull { isSafeExternalLink(it) }
    }
    val metadataItems = remember(listing.transport, listing.requiresAuth, listing.version) {
        buildList {
            add(listing.transport.label)
            add(if (listing.requiresAuth) "Auth required" else "No auth")
            if (listing.version.isNotBlank()) add("v${listing.version}")
        }
    }
    val missingRequiredCred = listing.requiresAuth && headerValue.isBlank()

    MarketplaceProfileDialog(
        visible = true,
        title = listing.name,
        showTopTitle = showTopTitle,
        isBusy = anyBusy,
        onDismiss = {
            if (showInstallSheet && !anyBusy) showInstallSheet = false else onDismiss()
        },
        overflowExpanded = overflowOpen,
        onOverflowToggle = { overflowOpen = it },
        overflowContent = {
            AirPopupItem(
                label = "Copy endpoint",
                icon = Icons.Outlined.ContentCopy,
                onClick = {
                    copyTextToClipboard(context, "Endpoint URL", listing.endpoint)
                    overflowOpen = false
                }
            )
            AirPopupItem(
                label = "Copy registry ID",
                icon = Icons.Outlined.ContentCopy,
                onClick = {
                    copyTextToClipboard(context, "Registry ID", listing.id)
                    overflowOpen = false
                }
            )
        },
        overlayContent = {
            ProfileActionSheetOverlay(
                visible = showInstallSheet,
                title = "Add ${listing.name}",
                onDismiss = { if (!anyBusy) showInstallSheet = false },
                bottomBar = {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AirButton(
                            "Cancel",
                            onClick = { if (!anyBusy) showInstallSheet = false },
                            style = AirButtonStyle.QUIET,
                            modifier = Modifier.weight(1f)
                        )
                        if (useOAuth) {
                            val oauthLabel = when (listingOAuthState) {
                                is McpOAuthUiState.Discovering -> "Checking…"
                                is McpOAuthUiState.Exchanging -> "Connecting…"
                                is McpOAuthUiState.AwaitingBrowser -> "Reopen Browser"
                                else -> "Sign in with OAuth"
                            }
                            AirButton(
                                label = oauthLabel,
                                onClick = { onStartOAuth(listing, customClientId, trusted) },
                                enabled = !anyBusy && trusted,
                                modifier = Modifier.weight(1.4f).testTag("mcp_preview_oauth_button")
                            )
                        } else {
                            AirButton(
                                label = if (isBusy) "Connecting…" else if (missingRequiredCred) "Enter Token" else "Connect & Add",
                                onClick = { onInstall(listing, headerName, headerValue, trusted) },
                                enabled = !isBusy && trusted && !missingRequiredCred,
                                modifier = Modifier.weight(1.4f).testTag("mcp_preview_confirm_install")
                            )
                        }
                    }
                }
            ) {
                if (listing.endpoint.startsWith("https://", ignoreCase = true)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        QuietSheetChip(
                            label = "OAuth",
                            selected = useOAuth,
                            onClick = {
                                useOAuth = true
                                onClearOAuthState()
                            }
                        )
                        QuietSheetChip(
                            label = "Token",
                            selected = !useOAuth,
                            onClick = {
                                useOAuth = false
                                onClearOAuthState()
                            }
                        )
                    }
                }

                if (useOAuth) {
                    AirText(
                        "Authorize in your browser using OAuth 2.1 + PKCE. The access token is saved encrypted in Android Keystore.",
                        style = AirCodeType.secondary,
                        color = colors.textSecondary
                    )
                    when (val state = listingOAuthState) {
                        is McpOAuthUiState.Discovering -> ProfileInlineNotice(
                            icon = Icons.Outlined.Lock,
                            tint = colors.accentBlue,
                            text = "Checking server OAuth metadata…"
                        )
                        is McpOAuthUiState.AwaitingBrowser -> ProfileInlineNotice(
                            icon = Icons.Outlined.Lock,
                            tint = colors.accentBlue,
                            text = "Waiting for sign-in on ${state.authorizationHost}…"
                        )
                        is McpOAuthUiState.Exchanging -> ProfileInlineNotice(
                            icon = Icons.Outlined.Lock,
                            tint = colors.accentBlue,
                            text = "Completing OAuth sign-in and connecting…"
                        )
                        is McpOAuthUiState.Error -> ProfileInlineNotice(
                            icon = Icons.Outlined.WarningAmber,
                            tint = colors.statusDanger,
                            text = state.message
                        )
                        McpOAuthUiState.Idle -> Unit
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable(role = Role.Button) { showCustomClientId = !showCustomClientId },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AirText(
                            if (customClientId.isNotBlank()) "Client ID: $customClientId" else "Custom Client ID (optional)",
                            style = AirCodeType.secondary,
                            color = colors.textSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        Image(
                            painter = rememberVectorPainter(
                                if (showCustomClientId) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore
                            ),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            colorFilter = ColorFilter.tint(colors.textSecondary)
                        )
                    }
                    AnimatedVisibility(visible = showCustomClientId) {
                        MarketplaceField(
                            label = "OAuth Client ID",
                            value = customClientId,
                            onValueChange = { customClientId = it },
                            placeholder = "Only needed if server disables auto-registration",
                            monospace = true
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Image(
                                painter = rememberVectorPainter(Icons.Outlined.Lock),
                                contentDescription = null,
                                modifier = Modifier.size(13.dp),
                                colorFilter = ColorFilter.tint(colors.textSecondary)
                            )
                            AirText(
                                if (listing.requiresAuth) "${listing.authHeaderName.ifBlank { "Authorization" }} token (required, Keystore-encrypted)"
                                else "API token or credential (optional, Keystore-encrypted)",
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

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable(role = Role.Button) { showAdvancedHeader = !showAdvancedHeader },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AirText(
                            "Header name: $headerName",
                            style = AirCodeType.secondary,
                            color = colors.textSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        Image(
                            painter = rememberVectorPainter(
                                if (showAdvancedHeader) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore
                            ),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            colorFilter = ColorFilter.tint(colors.textSecondary)
                        )
                    }
                    AnimatedVisibility(visible = showAdvancedHeader) {
                        MarketplaceField(
                            label = "Header Name",
                            value = headerName,
                            onValueChange = { headerName = it },
                            placeholder = listing.authHeaderName.ifBlank { "Authorization" },
                            monospace = true
                        )
                    }
                }

                TrustConfirmationBanner(
                    title = "External MCP Server Warning",
                    body = "Runs outside Air Code and receives arguments when the agent calls its tools. Only connect to endpoints you trust.",
                    checked = trusted,
                    onCheckedChange = { trusted = it },
                    modifier = Modifier.testTag("mcp_preview_trust_toggle")
                )

                errorMessage?.let { err ->
                    ProfileInlineNotice(
                        icon = Icons.Outlined.WarningAmber,
                        tint = colors.statusDanger,
                        text = err
                    )
                }
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
        ) {
            ProfileHeroSection(
                title = listing.name,
                iconUrl = listing.iconUrl,
                isSkill = false,
                publisher = listing.publisher.ifBlank { listing.sourceProvider },
                onPublisherClick = primaryPublisherUrl?.let { target -> { runCatching { uriHandler.openUri(target) } } },
                metadataItems = metadataItems,
                primaryAction = {
                    HeroPrimaryPill(
                        label = if (anyBusy) "Connecting…" else "Add Server",
                        busy = anyBusy,
                        onClick = { showInstallSheet = true }
                    )
                }
            )

            AirDivider()

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 22.dp),
                verticalArrangement = Arrangement.spacedBy(22.dp)
            ) {
                if (listing.description.isNotBlank()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ProfileSectionHeading("About")
                        AirText(
                            listing.description,
                            style = AirCodeType.body.copy(fontSize = 15.sp, lineHeight = 22.sp),
                            color = colors.textPrimary
                        )
                    }
                }

                if (listing.requiresAuth) {
                    ProfileInlineNotice(
                        icon = Icons.Outlined.Lock,
                        tint = colors.statusWarning,
                        text = "Requires a ${listing.authHeaderName.ifBlank { "Authorization" }} credential. Stored encrypted in Android Keystore."
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ProfileSectionHeading("Endpoint")
                    ProfileCopyableRow(
                        label = "Endpoint URL",
                        value = listing.endpoint,
                        subtitle = "${listing.sourceProvider} (${listing.transport.label})"
                    )
                }

                if (listing.id.isNotBlank()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        ProfileSectionHeading("Registry ID")
                        ProfileCopyableRow(label = "Registry ID", value = listing.id)
                    }
                }

                if (links.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        ProfileSectionHeading("Links")
                        ProfileFlatLinks(
                            links = links,
                            onOpen = { target -> runCatching { uriHandler.openUri(target) } }
                        )
                    }
                }

                AirText(
                    "Available tools are discovered automatically after you connect this server.",
                    style = AirCodeType.secondary,
                    color = colors.textSecondary
                )
            }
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
    if (skill == null) return
    val colors = LocalAirCodeColors.current
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current

    var selectedTab by remember(skill.id) { mutableIntStateOf(0) }
    var overflowOpen by remember(skill.id) { mutableStateOf(false) }
    var editMode by remember(skill.id) { mutableStateOf(false) }
    var editName by remember(skill.id) { mutableStateOf(skill.name) }
    var editSummary by remember(skill.id) { mutableStateOf(skill.summary) }
    var editMarkdown by remember(skill.id) { mutableStateOf(skill.markdownContent) }

    BackHandler(enabled = editMode) { editMode = false }

    val scrollState = rememberScrollState()
    val showTopTitle by remember { derivedStateOf { editMode || scrollState.value > 220 } }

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
    val primaryPublisherUrl = remember(skill.sourceUrl) {
        skill.sourceUrl?.takeIf { isSafeExternalLink(it) }
    }
    val metadataItems = remember(skill.installs, skill.license, skill.version, skill.sourceProvider) {
        buildList {
            if (skill.installs > 0) add("${formatInstallCount(skill.installs)} installs")
            if (skill.license.isNotBlank()) add(skill.license)
            if (skill.version.isNotBlank()) add("v${skill.version}")
            if (skill.sourceProvider.isNotBlank()) add(skill.sourceProvider)
        }
    }
    val links = remember(skill.sourceUrl) {
        buildList {
            skill.sourceUrl?.takeIf { isSafeExternalLink(it) }?.let { src ->
                val isGh = src.contains("github.com", ignoreCase = true)
                add(
                    ProfileLink(
                        label = if (isGh) "Repository / Source" else "Source Page",
                        url = src,
                        icon = if (isGh) Icons.Outlined.Code else Icons.Outlined.Language
                    )
                )
            }
        }
    }

    MarketplaceProfileDialog(
        visible = true,
        title = if (editMode) "Customize Skill" else skill.name,
        showTopTitle = showTopTitle,
        isBusy = isUpdating,
        onDismiss = {
            if (editMode) editMode = false else onDismiss()
        },
        overflowExpanded = overflowOpen,
        onOverflowToggle = if (!editMode) { { overflowOpen = it } } else null,
        overflowContent = {
            if (skill.installed && (!skill.remoteSkillId.isNullOrBlank() || !skill.sourceUrl.isNullOrBlank())) {
                AirPopupItem(
                    label = "Update from source",
                    icon = Icons.Outlined.Refresh,
                    onClick = {
                        overflowOpen = false
                        onUpdateFromSource(skill.id)
                    }
                )
            }
            AirPopupItem(
                label = "Customize SKILL.md",
                icon = Icons.Outlined.Edit,
                onClick = {
                    overflowOpen = false
                    editMode = true
                }
            )
            AirPopupItem(
                label = "Copy slug",
                icon = Icons.Outlined.ContentCopy,
                onClick = {
                    copyTextToClipboard(context, "Skill slug", skill.slug)
                    overflowOpen = false
                }
            )
            if (skill.installed) {
                AirDivider(modifier = Modifier.padding(vertical = 4.dp))
                AirPopupItem(
                    label = "Remove skill",
                    icon = Icons.Outlined.DeleteOutline,
                    destructive = true,
                    onClick = {
                        overflowOpen = false
                        onUninstall(skill.id)
                        onDismiss()
                    }
                )
            }
        },
        bottomBar = if (editMode) {
            {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AirButton("Cancel", onClick = { editMode = false }, style = AirButtonStyle.QUIET, modifier = Modifier.weight(1f))
                    AirButton(
                        label = "Save SKILL.md",
                        onClick = {
                            onSaveEdit(skill.id, editName, editSummary, editMarkdown)
                            editMode = false
                        },
                        enabled = editName.isNotBlank() && editMarkdown.isNotBlank(),
                        modifier = Modifier.weight(1.4f)
                    )
                }
            }
        } else null
    ) {
        if (editMode) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                MarketplaceField(label = "Skill Name", value = editName, onValueChange = { editName = it }, placeholder = "compose-architect")
                MarketplaceField(label = "Summary", value = editSummary, onValueChange = { editSummary = it }, placeholder = "Short description")
                MarketplaceField(
                    label = "SKILL.md Content",
                    value = editMarkdown,
                    onValueChange = { editMarkdown = it },
                    placeholder = "Markdown instructions...",
                    monospace = true,
                    singleLine = false,
                    minHeightDp = 300
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
            ) {
                ProfileHeroSection(
                    title = skill.name,
                    iconUrl = skill.iconUrl,
                    isSkill = true,
                    publisher = skill.author.ifBlank { skill.sourceProvider.ifBlank { "Custom Skill" } },
                    onPublisherClick = primaryPublisherUrl?.let { target -> { runCatching { uriHandler.openUri(target) } } },
                    metadataItems = metadataItems,
                    statusLabel = statusLabel,
                    statusColor = statusColor,
                    primaryAction = {
                        val targetActive = !(skill.installed && skill.enabled)
                        HeroPrimaryPill(
                            label = when {
                                !skill.installed -> "Install Skill"
                                skill.enabled -> "Disable Skill"
                                else -> "Enable Skill"
                            },
                            quiet = skill.installed && skill.enabled,
                            onClick = {
                                onInstallOrToggle(skill.id, targetActive)
                                onDismiss()
                            },
                            modifier = Modifier.testTag("skill_sheet_primary_action")
                        )
                    }
                )

                ProfileUnderlineTabs(
                    tabs = listOf("Overview", "Instructions"),
                    selectedIndex = selectedTab,
                    onSelect = { selectedTab = it }
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 22.dp),
                    verticalArrangement = Arrangement.spacedBy(22.dp)
                ) {
                    if (selectedTab == 0) {
                        if (skill.summary.isNotBlank()) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                ProfileSectionHeading("About")
                                AirText(
                                    skill.summary,
                                    style = AirCodeType.body.copy(fontSize = 15.sp, lineHeight = 22.sp),
                                    color = colors.textPrimary
                                )
                            }
                        }

                        if (links.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                ProfileSectionHeading("Source")
                                ProfileFlatLinks(
                                    links = links,
                                    onOpen = { target -> runCatching { uriHandler.openUri(target) } }
                                )
                            }
                        }

                        if (skill.installed && (!skill.remoteSkillId.isNullOrBlank() || !skill.sourceUrl.isNullOrBlank())) {
                            AirButton(
                                label = if (isUpdating) "Updating…" else "Update from Source",
                                onClick = { onUpdateFromSource(skill.id) },
                                enabled = !isUpdating,
                                style = AirButtonStyle.QUIET,
                                modifier = Modifier.fillMaxWidth().testTag("skill_sheet_update")
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            ProfileSectionHeading("Runtime Path")
                            BasicText(
                                text = "pi-agent/skills/${skill.slug}/SKILL.md",
                                style = TextStyle(fontFamily = CodeFontFamily, fontSize = 12.sp, color = colors.textSecondary)
                            )
                        }

                        if (skill.installed) {
                            AirDivider()
                            AirButton(
                                label = "Remove Skill",
                                onClick = {
                                    onUninstall(skill.id)
                                    onDismiss()
                                },
                                style = AirButtonStyle.DANGER,
                                modifier = Modifier.fillMaxWidth().testTag("skill_sheet_uninstall")
                            )
                        }
                    } else {
                        OpenSkillMarkdownViewer(markdown = skill.markdownContent)
                    }
                }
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
    val activeListing = preview?.listing ?: listing
    if (activeListing == null && !isLoading) return

    val colors = LocalAirCodeColors.current
    val uriHandler = LocalUriHandler.current

    var selectedTab by remember(activeListing?.id) { mutableIntStateOf(0) }
    var showInstallSheet by remember(activeListing?.id) { mutableStateOf(false) }
    var trusted by remember(activeListing?.id) { mutableStateOf(false) }

    val scrollState = rememberScrollState()
    val showTopTitle by remember { derivedStateOf { scrollState.value > 220 } }

    val primaryPublisherUrl = remember(activeListing?.pageUrl, preview?.rawUrl) {
        listOfNotNull(activeListing?.pageUrl, preview?.rawUrl).firstOrNull { isSafeExternalLink(it) }
    }
    val metadataItems = remember(activeListing, preview) {
        buildList {
            if (activeListing != null && activeListing.installs > 0) {
                add("${formatInstallCount(activeListing.installs)} installs")
            }
            val lic = preview?.fetchedLicense?.takeIf { it.isNotBlank() } ?: activeListing?.license.orEmpty()
            if (lic.isNotBlank()) add(lic)
            val ver = preview?.document?.version?.takeIf { it.isNotBlank() } ?: activeListing?.version.orEmpty()
            if (ver.isNotBlank()) add("v$ver")
            activeListing?.sourceProvider?.takeIf { it.isNotBlank() }?.let { add(it) }
        }
    }
    val links = remember(preview, activeListing) {
        buildList {
            val primarySrc = preview?.listing?.pageUrl?.ifBlank { preview.rawUrl } ?: activeListing?.pageUrl.orEmpty()
            if (isSafeExternalLink(primarySrc)) {
                val isGh = primarySrc.contains("github.com", ignoreCase = true)
                add(
                    ProfileLink(
                        label = if (isGh) "GitHub Repository" else "Skill Page",
                        url = primarySrc,
                        icon = if (isGh) Icons.Outlined.Code else Icons.Outlined.Language
                    )
                )
            }
            val rawUrl = preview?.rawUrl.orEmpty()
            if (isSafeExternalLink(rawUrl) && rawUrl != primarySrc) {
                add(ProfileLink("Raw SKILL.md", rawUrl, Icons.Outlined.Link))
            }
        }
    }

    MarketplaceProfileDialog(
        visible = true,
        title = activeListing?.name ?: "Skill",
        showTopTitle = showTopTitle,
        isBusy = isLoading && preview == null,
        onDismiss = {
            if (showInstallSheet) showInstallSheet = false else onDismiss()
        },
        overlayContent = {
            ProfileActionSheetOverlay(
                visible = showInstallSheet && preview != null,
                title = "Install ${activeListing?.name ?: "Skill"}",
                onDismiss = { showInstallSheet = false },
                bottomBar = {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AirButton("Cancel", onClick = { showInstallSheet = false }, style = AirButtonStyle.QUIET, modifier = Modifier.weight(1f))
                        AirButton(
                            label = "Install (Disabled)",
                            onClick = { preview?.let { onInstall(it, trusted) } },
                            enabled = trusted && preview != null,
                            modifier = Modifier.weight(1.4f).testTag("skill_preview_confirm_install")
                        )
                    }
                }
            ) {
                TrustConfirmationBanner(
                    title = "External Skill Safety Notice",
                    body = "External skills supply agent workflow instructions when enabled. Newly installed external skills start disabled by default until you turn them on.",
                    checked = trusted,
                    onCheckedChange = { trusted = it },
                    modifier = Modifier.testTag("skill_preview_trust_toggle")
                )
                errorMessage?.let { err ->
                    ProfileInlineNotice(
                        icon = Icons.Outlined.WarningAmber,
                        tint = colors.statusDanger,
                        text = err
                    )
                }
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
        ) {
            if (activeListing != null) {
                ProfileHeroSection(
                    title = activeListing.name,
                    iconUrl = activeListing.iconUrl,
                    isSkill = true,
                    publisher = activeListing.source.ifBlank { activeListing.sourceProvider },
                    onPublisherClick = primaryPublisherUrl?.let { target -> { runCatching { uriHandler.openUri(target) } } },
                    metadataItems = metadataItems,
                    primaryAction = {
                        HeroPrimaryPill(
                            label = if (isLoading && preview == null) "Loading…" else "Install Skill",
                            busy = isLoading && preview == null,
                            enabled = preview != null,
                            onClick = { showInstallSheet = true }
                        )
                    }
                )
            }

            ProfileUnderlineTabs(
                tabs = listOf("Overview", "Instructions"),
                selectedIndex = selectedTab,
                onSelect = { selectedTab = it }
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 22.dp),
                verticalArrangement = Arrangement.spacedBy(22.dp)
            ) {
                if (isLoading && preview == null) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AirLoadingIndicator(color = colors.accentBlue, size = 20.dp, strokeWidth = 2.dp)
                        Spacer(Modifier.width(12.dp))
                        AirText("Downloading and validating SKILL.md…", style = AirCodeType.secondary, color = colors.textSecondary)
                    }
                    errorMessage?.let { err ->
                        ProfileInlineNotice(
                            icon = Icons.Outlined.WarningAmber,
                            tint = colors.statusDanger,
                            text = err
                        )
                    }
                } else if (preview != null) {
                    if (selectedTab == 0) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ProfileSectionHeading("About")
                            AirText(
                                preview.document.summary,
                                style = AirCodeType.body.copy(fontSize = 15.sp, lineHeight = 22.sp),
                                color = colors.textPrimary
                            )
                        }

                        if (preview.document.warnings.isNotEmpty()) {
                            ProfileInlineNotice(
                                icon = Icons.Outlined.WarningAmber,
                                tint = colors.statusDanger,
                                text = "Validation notes:\n" + preview.document.warnings.joinToString("\n")
                            )
                        }

                        if (links.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                ProfileSectionHeading("Source")
                                ProfileFlatLinks(
                                    links = links,
                                    onOpen = { target -> runCatching { uriHandler.openUri(target) } }
                                )
                            }
                        }

                        errorMessage?.let { err ->
                            ProfileInlineNotice(
                                icon = Icons.Outlined.WarningAmber,
                                tint = colors.statusDanger,
                                text = err
                            )
                        }
                    } else {
                        OpenSkillMarkdownViewer(markdown = preview.document.markdownContent)
                    }
                } else if (errorMessage != null) {
                    ProfileInlineNotice(
                        icon = Icons.Outlined.WarningAmber,
                        tint = colors.statusDanger,
                        text = "Could not load SKILL.md: $errorMessage"
                    )
                }
            }
        }
    }
}

// -----------------------------------------------------------------------------
// Sheet Helpers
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
private fun McpOAuthActionBlock(
    oauthState: McpOAuthUiState,
    customClientId: String,
    onCustomClientIdChange: (String) -> Unit,
    showClientId: Boolean,
    onToggleClientId: () -> Unit,
    onStartOAuth: () -> Unit,
    onDismissError: () -> Unit,
    enabled: Boolean
) {
    val colors = LocalAirCodeColors.current
    val buttonLabel = when (oauthState) {
        is McpOAuthUiState.Discovering -> "Checking OAuth…"
        is McpOAuthUiState.Exchanging -> "Connecting…"
        is McpOAuthUiState.AwaitingBrowser -> "Reopen Browser"
        else -> "Sign in with OAuth"
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Image(
                painter = rememberVectorPainter(Icons.Outlined.Shield),
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                colorFilter = ColorFilter.tint(colors.accentBlue)
            )
            AirText(
                "OAuth 2.1 + PKCE",
                style = AirCodeType.secondary.copy(fontWeight = FontWeight.Medium),
                color = colors.textPrimary
            )
        }
        AirButton(
            label = buttonLabel,
            onClick = onStartOAuth,
            enabled = enabled,
            style = AirButtonStyle.PRIMARY,
            modifier = Modifier.fillMaxWidth().testTag("mcp_sheet_oauth_button")
        )
        when (oauthState) {
            is McpOAuthUiState.Discovering -> ProfileInlineNotice(
                icon = Icons.Outlined.Lock,
                tint = colors.accentBlue,
                text = "Checking server OAuth metadata…"
            )
            is McpOAuthUiState.AwaitingBrowser -> ProfileInlineNotice(
                icon = Icons.Outlined.Lock,
                tint = colors.accentBlue,
                text = "Waiting for sign-in on ${oauthState.authorizationHost}…"
            )
            is McpOAuthUiState.Exchanging -> ProfileInlineNotice(
                icon = Icons.Outlined.Lock,
                tint = colors.accentBlue,
                text = "Completing OAuth sign-in and connecting…"
            )
            is McpOAuthUiState.Error -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ProfileInlineNotice(
                    icon = Icons.Outlined.WarningAmber,
                    tint = colors.statusDanger,
                    text = oauthState.message
                )
                AirButton(
                    label = "Dismiss",
                    onClick = onDismissError,
                    style = AirButtonStyle.QUIET
                )
            }
            McpOAuthUiState.Idle -> Unit
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(role = Role.Button, onClick = onToggleClientId),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AirText(
                if (customClientId.isNotBlank()) "Client ID: $customClientId" else "Custom Client ID (optional)",
                style = AirCodeType.secondary,
                color = colors.textSecondary,
                modifier = Modifier.weight(1f)
            )
            Image(
                painter = rememberVectorPainter(
                    if (showClientId) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore
                ),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                colorFilter = ColorFilter.tint(colors.textSecondary)
            )
        }
        AnimatedVisibility(visible = showClientId) {
            MarketplaceField(
                label = "OAuth Client ID",
                value = customClientId,
                onValueChange = onCustomClientIdChange,
                placeholder = "Only needed if server disables auto-registration",
                monospace = true
            )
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
                            AirText("Auth Header Value (optional, Keystore-encrypted)", style = AirCodeType.secondary.copy(fontWeight = FontWeight.Medium), color = colors.textSecondary)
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
