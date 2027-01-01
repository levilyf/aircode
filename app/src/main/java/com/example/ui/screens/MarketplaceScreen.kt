package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.marketplace.MarketplaceTab
import com.example.marketplace.McpConnectionStatus
import com.example.marketplace.McpOAuthUiState
import com.example.marketplace.McpServerConfig
import com.example.marketplace.McpTransport
import com.example.marketplace.SkillItemConfig
import com.example.ui.components.AirAnchoredPopup
import com.example.ui.components.AirButton
import com.example.ui.components.AirButtonStyle
import com.example.ui.components.AirCodeMark
import com.example.ui.components.AirIconButton
import com.example.ui.components.AirLoadingIndicator
import com.example.ui.components.AirPopupItem
import com.example.ui.components.AirText
import com.example.ui.components.airPressScale
import com.example.ui.components.rememberReducedMotion
import com.example.ui.theme.AirCodeCorners
import com.example.ui.theme.AirCodeSpace
import com.example.ui.theme.AirCodeType
import com.example.ui.theme.LocalAirCodeColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.example.marketplace.MarketplaceDiscoveryClient
import com.example.marketplace.RemoteMcpListing
import com.example.marketplace.RemoteSkillListing
import com.example.marketplace.RemoteSkillPreview

private val MarketplaceEase = CubicBezierEasing(0.2f, 0.9f, 0.3f, 1f)

private enum class McpFeedFilter(val label: String) {
    OFFICIAL("Official"),
    ALL("All (incl. community)"),
    INSTALLED("Installed"),
    NO_AUTH("No auth"),
    AUTH_REQUIRED("Auth required"),
    STREAMABLE_HTTP("Streamable HTTP"),
    SSE("SSE")
}

private enum class SkillFeedFilter(val label: String) {
    ALL("All"),
    INSTALLED("Installed"),
    SKILLS_SH("skills.sh"),
    ANTHROPIC("anthropics/skills")
}

@Composable
fun MarketplaceScreen(
    initialTab: String = MarketplaceTab.MCP.routeValue,
    mcpServers: List<McpServerConfig>,
    skills: List<SkillItemConfig>,
    busyIds: Set<String>,
    oauthState: McpOAuthUiState = McpOAuthUiState.Idle,
    onClearOAuthState: () -> Unit = {},
    onStartOAuthForListing: (listing: RemoteMcpListing, customClientId: String, trustedByUser: Boolean) -> Unit = { _, _, _ -> },
    onStartOAuthForServer: (server: McpServerConfig, customClientId: String) -> Unit = { _, _ -> },
    onBack: () -> Unit,
    onInstallMcp: (String) -> Unit,
    onInstallDiscoveredMcp: (
        listing: RemoteMcpListing,
        authHeaderName: String,
        authHeaderValue: String,
        trustedByUser: Boolean,
        onComplete: (Result<McpServerConfig>) -> Unit
    ) -> Unit = { _, _, _, _, _ -> },
    onToggleMcp: (String, Boolean) -> Unit,
    onTestMcp: (String) -> Unit,
    onUpdateMcpConfig: (
        serverId: String,
        url: String,
        transport: McpTransport,
        command: String,
        args: List<String>,
        headers: Map<String, String>,
        enabled: Boolean,
        onComplete: (Result<McpServerConfig>) -> Unit
    ) -> Unit,
    onAddCustomMcp: (
        name: String,
        summary: String,
        transport: McpTransport,
        url: String,
        command: String,
        argsText: String,
        authHeaderName: String,
        authHeaderValue: String,
        onComplete: (Result<McpServerConfig>) -> Unit
    ) -> Unit,
    onUninstallMcp: (String) -> Unit,
    onInstallSkill: (String) -> Unit,
    onInstallExternalSkill: (
        preview: RemoteSkillPreview,
        trustedByUser: Boolean,
        onComplete: (Result<SkillItemConfig>) -> Unit
    ) -> Unit = { _, _, _ -> },
    onUpdateSkill: (String, (Result<SkillItemConfig>) -> Unit) -> Unit = { _, _ -> },
    onToggleSkill: (String, Boolean) -> Unit,
    onUninstallSkill: (String) -> Unit,
    onSaveCustomSkill: (
        existingId: String?,
        name: String,
        summary: String,
        instructionsBody: String,
        onComplete: (Result<SkillItemConfig>) -> Unit
    ) -> Unit,
    onImportSkillFromUrl: (String, (Result<SkillItemConfig>) -> Unit) -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalAirCodeColors.current
    val reducedMotion = rememberReducedMotion()

    var selectedTab by rememberSaveable(initialTab) {
        mutableStateOf(
            if (initialTab == MarketplaceTab.SKILLS.routeValue) MarketplaceTab.SKILLS else MarketplaceTab.MCP
        )
    }
    var mcpFeedFilter by rememberSaveable { mutableStateOf(McpFeedFilter.OFFICIAL) }
    var skillFeedFilter by rememberSaveable { mutableStateOf(SkillFeedFilter.ALL) }
    var searchQuery by rememberSaveable { mutableStateOf("") }

    var remoteMcpListings by remember { mutableStateOf<List<RemoteMcpListing>>(emptyList()) }
    var mcpFeedCursor by remember { mutableStateOf<String?>(null) }
    var mcpLoadingMore by remember { mutableStateOf(false) }
    var remoteSkillListings by remember { mutableStateOf<List<RemoteSkillListing>>(emptyList()) }
    var unavailableProviders by remember { mutableStateOf<List<String>>(emptyList()) }
    var discoveryLoading by remember { mutableStateOf(false) }
    var discoveryError by remember { mutableStateOf<String?>(null) }
    var feedRefreshKey by remember { mutableIntStateOf(0) }

    // Light session cache so switching between Official/All and MCP/Skills feels instant
    var cachedOfficialMcpFeed by remember { mutableStateOf<Pair<List<RemoteMcpListing>, String?>?>(null) }
    var cachedAllMcpFeed by remember { mutableStateOf<Pair<List<RemoteMcpListing>, String?>?>(null) }
    var cachedSkillsFeed by remember { mutableStateOf<Pair<List<RemoteSkillListing>, List<String>>?>(null) }

    var previewingMcpListing by remember { mutableStateOf<RemoteMcpListing?>(null) }
    var installingDiscoveredMcp by remember { mutableStateOf(false) }
    var previewMcpError by remember { mutableStateOf<String?>(null) }
    var pendingOAuthListingId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(oauthState, mcpServers) {
        val current = oauthState
        val listing = previewingMcpListing
        if (listing != null && current is McpOAuthUiState.Exchanging && current.targetKey == listing.id) {
            pendingOAuthListingId = listing.id
        } else if (listing != null && pendingOAuthListingId == listing.id && current is McpOAuthUiState.Idle) {
            val installedMatch = mcpServers.any {
                it.installed && (
                    it.url.equals(listing.endpoint, ignoreCase = true) ||
                        it.id == "mcp-reg-${listing.id.replace(Regex("[^a-zA-Z0-9_-]"), "-").lowercase()}"
                    )
            }
            if (installedMatch) {
                previewingMcpListing = null
                previewMcpError = null
                selectedTab = MarketplaceTab.MCP
            }
            pendingOAuthListingId = null
        } else if (current is McpOAuthUiState.Error) {
            pendingOAuthListingId = null
        }
    }

    var previewingSkillListing by remember { mutableStateOf<RemoteSkillListing?>(null) }
    var previewingSkill by remember { mutableStateOf<RemoteSkillPreview?>(null) }
    var previewSkillLoading by remember { mutableStateOf(false) }
    var previewSkillError by remember { mutableStateOf<String?>(null) }

    val discoveryClient = remember { MarketplaceDiscoveryClient() }
    val screenScope = rememberCoroutineScope()

    var activeMcpQuery by remember { mutableStateOf("") }
    var activeSkillsQuery by remember { mutableStateOf("") }

    val mcpOfficialOnly = mcpFeedFilter == McpFeedFilter.OFFICIAL
    LaunchedEffect(searchQuery, selectedTab, mcpOfficialOnly, feedRefreshKey) {
        val query = searchQuery.trim()
        discoveryError = null
        mcpLoadingMore = false

        if (selectedTab == MarketplaceTab.MCP) {
            if (query.length < 3) {
                activeMcpQuery = ""
                val cached = if (mcpOfficialOnly) cachedOfficialMcpFeed else cachedAllMcpFeed
                if (cached != null && feedRefreshKey == 0) {
                    remoteMcpListings = cached.first
                    mcpFeedCursor = cached.second
                    discoveryLoading = false
                    return@LaunchedEffect
                }
                discoveryLoading = true
                discoveryClient.browseMcpFeed(officialOnly = mcpOfficialOnly).fold(
                    onSuccess = { outcome ->
                        remoteMcpListings = outcome.listings
                        mcpFeedCursor = outcome.nextCursor
                        if (mcpOfficialOnly) {
                            cachedOfficialMcpFeed = outcome.listings to outcome.nextCursor
                        } else {
                            cachedAllMcpFeed = outcome.listings to outcome.nextCursor
                        }
                        discoveryError = null
                    },
                    onFailure = { error ->
                        remoteMcpListings = emptyList()
                        mcpFeedCursor = null
                        discoveryError = error.message ?: "Could not load the Official MCP Registry feed."
                    }
                )
                discoveryLoading = false
            } else {
                mcpFeedCursor = null
                delay(250)
                discoveryLoading = true
                discoveryClient.searchMcpFeed(query = query, officialOnly = mcpOfficialOnly).fold(
                    onSuccess = { outcome ->
                        remoteMcpListings = outcome.listings
                        mcpFeedCursor = outcome.nextCursor
                        activeMcpQuery = query
                        discoveryError = null
                    },
                    onFailure = { error ->
                        remoteMcpListings = emptyList()
                        mcpFeedCursor = null
                        activeMcpQuery = query
                        discoveryError = error.message ?: "MCP Registry search failed."
                    }
                )
                discoveryLoading = false
            }
        } else {
            if (query.length < 2) {
                activeSkillsQuery = ""
                val cached = cachedSkillsFeed
                if (cached != null && feedRefreshKey == 0) {
                    remoteSkillListings = cached.first
                    unavailableProviders = cached.second
                    discoveryLoading = false
                    return@LaunchedEffect
                }
                discoveryLoading = true
                discoveryClient.browseSkillsFeed().fold(
                    onSuccess = { outcome ->
                        remoteSkillListings = outcome.listings
                        unavailableProviders = outcome.unavailableProviders
                        cachedSkillsFeed = outcome.listings to outcome.unavailableProviders
                        discoveryError = null
                    },
                    onFailure = { error ->
                        remoteSkillListings = emptyList()
                        unavailableProviders = emptyList()
                        discoveryError = error.message ?: "Could not load the skills discovery feed."
                    }
                )
                discoveryLoading = false
            } else {
                delay(250)
                discoveryLoading = true
                discoveryClient.searchSkillsCombined(query).fold(
                    onSuccess = { outcome ->
                        remoteSkillListings = outcome.listings
                        unavailableProviders = outcome.unavailableProviders
                        activeSkillsQuery = query
                        discoveryError = null
                    },
                    onFailure = { error ->
                        remoteSkillListings = emptyList()
                        unavailableProviders = emptyList()
                        activeSkillsQuery = query
                        discoveryError = error.message ?: "Skills search failed."
                    }
                )
                discoveryLoading = false
            }
        }
    }

    var filterPopup by remember { mutableStateOf(false) }
    var addPopup by remember { mutableStateOf(false) }
    var inspectingServerId by remember { mutableStateOf<String?>(null) }
    var inspectingSkillId by remember { mutableStateOf<String?>(null) }
    var customSheetInitialMode by remember { mutableStateOf<CustomCreateMode?>(null) }

    val filteredServers = remember(mcpServers, mcpFeedFilter, searchQuery) {
        val tokens = searchQuery.trim().lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
        mcpServers.filter { server ->
            val filterOk = when (mcpFeedFilter) {
                McpFeedFilter.OFFICIAL, McpFeedFilter.ALL, McpFeedFilter.INSTALLED -> true
                McpFeedFilter.NO_AUTH -> !server.requiresAuth
                McpFeedFilter.AUTH_REQUIRED -> server.requiresAuth
                McpFeedFilter.STREAMABLE_HTTP -> server.transport == McpTransport.STREAMABLE_HTTP
                McpFeedFilter.SSE -> server.transport == McpTransport.SSE
            }
            val qOk = tokens.isEmpty() || run {
                val haystack = buildString {
                    append(server.name).append(' ')
                    append(server.slug).append(' ')
                    append(server.summary).append(' ')
                    append(server.publisher).append(' ')
                    append(server.sourceProvider).append(' ')
                    server.discoveredTools.forEach { append(it.name).append(' ') }
                }.lowercase()
                tokens.all { haystack.contains(it) }
            }
            filterOk && qOk
        }
    }

    val filteredRemoteMcp = remember(remoteMcpListings, mcpFeedFilter) {
        when (mcpFeedFilter) {
            McpFeedFilter.OFFICIAL -> remoteMcpListings.filter { it.isFirstPartyOfficial }
            McpFeedFilter.ALL -> remoteMcpListings
            McpFeedFilter.INSTALLED -> emptyList()
            McpFeedFilter.NO_AUTH -> remoteMcpListings.filterNot { it.requiresAuth }
            McpFeedFilter.AUTH_REQUIRED -> remoteMcpListings.filter { it.requiresAuth }
            McpFeedFilter.STREAMABLE_HTTP -> remoteMcpListings.filter { it.transport == McpTransport.STREAMABLE_HTTP }
            McpFeedFilter.SSE -> remoteMcpListings.filter { it.transport == McpTransport.SSE }
        }
    }

    val filteredSkills = remember(skills, skillFeedFilter, searchQuery) {
        val tokens = searchQuery.trim().lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
        skills.filter { skill ->
            val filterOk = when (skillFeedFilter) {
                SkillFeedFilter.ALL, SkillFeedFilter.INSTALLED -> true
                SkillFeedFilter.SKILLS_SH -> skill.sourceProvider.contains("skills.sh", ignoreCase = true)
                SkillFeedFilter.ANTHROPIC -> skill.sourceProvider.contains("anthropic", ignoreCase = true)
            }
            val qOk = tokens.isEmpty() || run {
                val haystack = buildString {
                    append(skill.name).append(' ')
                    append(skill.slug).append(' ')
                    append(skill.summary).append(' ')
                    append(skill.author).append(' ')
                    append(skill.sourceProvider).append(' ')
                    skill.tags.forEach { append(it).append(' ') }
                }.lowercase()
                tokens.all { haystack.contains(it) }
            }
            filterOk && qOk
        }
    }

    val filteredRemoteSkills = remember(remoteSkillListings, skillFeedFilter) {
        when (skillFeedFilter) {
            SkillFeedFilter.ALL -> remoteSkillListings
            SkillFeedFilter.INSTALLED -> emptyList()
            SkillFeedFilter.SKILLS_SH -> remoteSkillListings.filter { it.sourceProvider.contains("skills.sh", ignoreCase = true) }
            SkillFeedFilter.ANTHROPIC -> remoteSkillListings.filter { it.sourceProvider.contains("anthropic", ignoreCase = true) }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ext.canvas)
            .statusBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            // Top Bar matching AirTopBar & HomeScreen proportions
            Row(
                modifier = Modifier.fillMaxWidth().height(56.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val backInteraction = remember { MutableInteractionSource() }
                Box(
                    Modifier
                        .airPressScale(backInteraction, pressedScale = 0.92f)
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = backInteraction,
                            indication = LocalIndication.current,
                            role = Role.Button,
                            onClick = onBack
                        )
                        .testTag("marketplace_back_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Box(Modifier.size(36.dp).clip(CircleShape).background(ext.fill), contentAlignment = Alignment.Center) {
                        Image(
                            painter = rememberVectorPainter(Icons.AutoMirrored.Outlined.ArrowBack),
                            contentDescription = "Back",
                            modifier = Modifier.size(20.dp),
                            colorFilter = ColorFilter.tint(ext.text)
                        )
                    }
                }
                Spacer(Modifier.width(AirCodeSpace.x2))
                AirText(
                    "MCP & Skills",
                    style = AirCodeType.title,
                    color = ext.text,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                // Filter circle (tab-specific real metadata filters)
                Box {
                    val filterInteraction = remember { MutableInteractionSource() }
                    val isFiltered = if (selectedTab == MarketplaceTab.MCP) {
                        mcpFeedFilter != McpFeedFilter.OFFICIAL
                    } else {
                        skillFeedFilter != SkillFeedFilter.ALL
                    }
                    Box(
                        Modifier
                            .airPressScale(filterInteraction, pressedScale = 0.92f)
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = filterInteraction,
                                indication = LocalIndication.current,
                                role = Role.Button
                            ) { filterPopup = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(if (isFiltered) ext.accentBlueTint else ext.fill),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painter = rememberVectorPainter(Icons.Outlined.FilterList),
                                contentDescription = "Filter results",
                                modifier = Modifier.size(20.dp),
                                colorFilter = ColorFilter.tint(if (isFiltered) ext.accentBlue else ext.text)
                            )
                        }
                    }
                    AirAnchoredPopup(
                        expanded = filterPopup,
                        onDismiss = { filterPopup = false },
                        title = "Filter",
                        alignEnd = true,
                        maxHeight = 360.dp
                    ) {
                        if (selectedTab == MarketplaceTab.MCP) {
                            McpFeedFilter.entries.forEach { option ->
                                AirPopupItem(option.label, selected = option == mcpFeedFilter) {
                                    mcpFeedFilter = option
                                    filterPopup = false
                                }
                            }
                        } else {
                            SkillFeedFilter.entries.forEach { option ->
                                AirPopupItem(option.label, selected = option == skillFeedFilter) {
                                    skillFeedFilter = option
                                    filterPopup = false
                                }
                            }
                        }
                    }
                }

                // Add custom circle
                Box {
                    val addInteraction = remember { MutableInteractionSource() }
                    Box(
                        Modifier
                            .airPressScale(addInteraction, pressedScale = 0.92f)
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = addInteraction,
                                indication = LocalIndication.current,
                                role = Role.Button
                            ) { addPopup = true }
                            .testTag("marketplace_add_custom_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(Modifier.size(36.dp).clip(CircleShape).background(ext.fill), contentAlignment = Alignment.Center) {
                            Image(
                                painter = rememberVectorPainter(Icons.Outlined.Add),
                                contentDescription = "Add custom",
                                modifier = Modifier.size(20.dp),
                                colorFilter = ColorFilter.tint(ext.text)
                            )
                        }
                    }
                    AirAnchoredPopup(
                        expanded = addPopup,
                        onDismiss = { addPopup = false },
                        title = "Add custom",
                        alignEnd = true,
                        width = 236.dp,
                        maxHeight = 280.dp
                    ) {
                        AirPopupItem("Custom MCP server", description = "HTTP, SSE, or local Stdio", icon = Icons.Outlined.Hub) {
                            addPopup = false
                            customSheetInitialMode = CustomCreateMode.MCP
                        }
                        AirPopupItem("Import skill from URL", description = "Fetch raw SKILL.md", icon = Icons.Outlined.Link) {
                            addPopup = false
                            customSheetInitialMode = CustomCreateMode.IMPORT_SKILL
                        }
                        AirPopupItem("Write a skill", description = "Create new SKILL.md", icon = Icons.Outlined.Extension) {
                            addPopup = false
                            customSheetInitialMode = CustomCreateMode.NEW_SKILL
                        }
                    }
                }
            }

            // Quiet AirChip-style pill switcher (no noisy boxes or borders)
            val activeMcpCount = remember(mcpServers) { mcpServers.count { it.installed && it.enabled } }
            val activeSkillCount = remember(skills) { skills.count { it.installed && it.enabled } }
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuietTabPill(
                    label = "MCP",
                    selected = selectedTab == MarketplaceTab.MCP,
                    onClick = { selectedTab = MarketplaceTab.MCP },
                    modifier = Modifier.testTag("marketplace_tab_mcp")
                )
                QuietTabPill(
                    label = "Skills",
                    selected = selectedTab == MarketplaceTab.SKILLS,
                    onClick = { selectedTab = MarketplaceTab.SKILLS },
                    modifier = Modifier.testTag("marketplace_tab_skills")
                )
                val activeFilterLabel = if (selectedTab == MarketplaceTab.MCP) {
                    mcpFeedFilter.takeIf { it != McpFeedFilter.OFFICIAL }?.label
                } else {
                    skillFeedFilter.takeIf { it != SkillFeedFilter.ALL }?.label
                }
                if (activeFilterLabel != null) {
                    QuietTabPill(
                        label = activeFilterLabel,
                        selected = true,
                        onClick = {
                            if (selectedTab == MarketplaceTab.MCP) mcpFeedFilter = McpFeedFilter.OFFICIAL
                            else skillFeedFilter = SkillFeedFilter.ALL
                        }
                    )
                }
                Spacer(Modifier.weight(1f))
                val activeCount = if (selectedTab == MarketplaceTab.MCP) activeMcpCount else activeSkillCount
                if (activeCount > 0) {
                    AirText(
                        "$activeCount active",
                        style = AirCodeType.secondary,
                        color = ext.textSecondary
                    )
                }
            }

            // Main flat editorial list
            val itemFadeIn = if (reducedMotion) snap<Float>() else tween<Float>(180)
            val itemPlace = if (reducedMotion) snap<androidx.compose.ui.unit.IntOffset>() else spring<androidx.compose.ui.unit.IntOffset>(dampingRatio = 0.86f, stiffness = 420f)
            val itemFadeOut = if (reducedMotion) snap<Float>() else tween<Float>(120)

            AnimatedContent(
                targetState = selectedTab,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                transitionSpec = {
                    if (reducedMotion) {
                        androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None
                    } else {
                        val toSkills = targetState == MarketplaceTab.SKILLS
                        val enter = fadeIn(tween(180, easing = MarketplaceEase)) +
                            slideInHorizontally(tween(190, easing = MarketplaceEase)) { if (toSkills) it / 8 else -it / 8 }
                        val exit = fadeOut(tween(120)) +
                            slideOutHorizontally(tween(150, easing = MarketplaceEase)) { if (toSkills) -it / 8 else it / 8 }
                        (enter togetherWith exit).using(SizeTransform(clip = false))
                    }
                },
                label = "marketplace-tab-content"
            ) { activeTab ->
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = AirCodeSpace.x2),
                    verticalArrangement = Arrangement.spacedBy(AirCodeSpace.x1)
                ) {
                    if (activeTab == MarketplaceTab.MCP) {
                        val installedMcp = filteredServers.filter { it.installed }
                        val isSearchingMcp = searchQuery.trim().length >= 3

                        if (installedMcp.isNotEmpty()) {
                            item(key = "mcp_section_installed") {
                                MarketplaceSectionLabel("Installed", Modifier.animateItem(itemFadeIn, itemPlace, itemFadeOut))
                            }
                            items(installedMcp, key = { it.id }) { server ->
                                McpServerRow(
                                    server = server,
                                    isBusy = server.id in busyIds,
                                    onOpenConfig = { inspectingServerId = server.id },
                                    onInstall = { onInstallMcp(server.id) },
                                    onToggle = { next ->
                                        if (next && server.requiresAuth && !server.hasRequiredAuth()) {
                                            inspectingServerId = server.id
                                        } else {
                                            onToggleMcp(server.id, next)
                                        }
                                    },
                                    modifier = Modifier.animateItem(itemFadeIn, itemPlace, itemFadeOut)
                                )
                            }
                        }

                        if (mcpFeedFilter == McpFeedFilter.INSTALLED) {
                            if (installedMcp.isEmpty()) {
                                item(key = "mcp_installed_empty") {
                                    MarketplaceEmptyColumn(
                                        title = "No MCP servers installed",
                                        body = "Browse official MCP servers to preview and connect one.",
                                        showReset = true,
                                        onReset = { mcpFeedFilter = McpFeedFilter.OFFICIAL },
                                        modifier = Modifier.fillParentMaxHeight(0.7f)
                                    )
                                }
                            }
                        } else {
                            if (searchQuery.trim().length in 1..2) {
                                item(key = "mcp_short_query_hint") {
                                    AirText(
                                        "Type 3+ characters to search the Official MCP Registry.",
                                        color = ext.textSecondary,
                                        style = AirCodeType.secondary
                                    )
                                }
                            }
                            item(key = "remote_mcp_header") {
                                val scopeTag = if (mcpOfficialOnly) "Official MCPs" else "Official MCP Registry"
                                val label = when {
                                    discoveryLoading && isSearchingMcp -> "Searching $scopeTag…"
                                    isSearchingMcp && activeMcpQuery == searchQuery.trim() && discoveryError == null ->
                                        "${filteredRemoteMcp.size} ${if (filteredRemoteMcp.size == 1) "result" else "results"} in $scopeTag"
                                    isSearchingMcp -> "Search results in $scopeTag"
                                    else -> if (mcpOfficialOnly) "Official MCPs" else "Discover ($scopeTag)"
                                }
                                MarketplaceSectionLabel(label)
                            }
                            if (discoveryLoading && (filteredRemoteMcp.isEmpty() || (isSearchingMcp && activeMcpQuery != searchQuery.trim()))) {
                                item(key = "remote_mcp_loading") {
                                    MarketplaceFeedLoadingRow(
                                        if (isSearchingMcp) "Searching for \"${searchQuery.trim()}\"…"
                                        else if (mcpOfficialOnly) "Loading official MCP servers…"
                                        else "Loading MCP servers from the Official Registry…"
                                    )
                                }
                            }
                            discoveryError?.let { message ->
                                item(key = "remote_mcp_error") {
                                    MarketplaceFeedErrorRow(
                                        message = message,
                                        onRetry = { feedRefreshKey++ }
                                    )
                                }
                            }
                            items(filteredRemoteMcp, key = { "remote-mcp-${it.id}" }) { listing ->
                                val existingServer = remember(mcpServers, listing) {
                                    mcpServers.firstOrNull {
                                        it.installed && (
                                            it.url.equals(listing.endpoint, ignoreCase = true) ||
                                                it.id == "mcp-reg-${listing.id.replace(Regex("[^a-zA-Z0-9_-]"), "-").lowercase()}"
                                            )
                                    }
                                }
                                val subtitle = listing.publisher.ifBlank { listing.sourceProvider }
                                val metaParts = buildList {
                                    add(listing.transport.label)
                                    if (listing.requiresAuth) add("Auth required")
                                    if (listing.version.isNotBlank()) add("v${listing.version}")
                                }.joinToString(", ")
                                RemoteMarketplaceRow(
                                    title = listing.name,
                                    publisher = subtitle,
                                    description = listing.description,
                                    metaLine = metaParts,
                                    iconUrl = listing.iconUrl,
                                    isSkill = false,
                                    actionLabel = if (existingServer != null) "Installed" else "View",
                                    accent = existingServer == null,
                                    onAction = {
                                        if (existingServer != null) {
                                            inspectingServerId = existingServer.id
                                        } else {
                                            previewMcpError = null
                                            previewingMcpListing = listing
                                        }
                                    }
                                )
                            }
                            if (!discoveryLoading && discoveryError == null && filteredRemoteMcp.isEmpty()) {
                                item(key = "remote_mcp_empty") {
                                    MarketplaceEmptyInline(
                                        message = when {
                                            mcpFeedFilter == McpFeedFilter.OFFICIAL && isSearchingMcp ->
                                                "No official MCP server found for \"${searchQuery.trim()}\"."
                                            mcpFeedFilter != McpFeedFilter.OFFICIAL && mcpFeedFilter != McpFeedFilter.ALL ->
                                                "No servers match the \"${mcpFeedFilter.label}\" filter."
                                            isSearchingMcp ->
                                                "No compatible remote HTTP/SSE servers found for \"${searchQuery.trim()}\"."
                                            else -> "No remote MCP servers returned right now."
                                        },
                                        actionLabel = when {
                                            mcpFeedFilter == McpFeedFilter.OFFICIAL && isSearchingMcp -> "Include community"
                                            mcpFeedFilter != McpFeedFilter.OFFICIAL && mcpFeedFilter != McpFeedFilter.ALL -> "Show official"
                                            else -> "Refresh"
                                        },
                                        onAction = {
                                            when {
                                                mcpFeedFilter == McpFeedFilter.OFFICIAL && isSearchingMcp ->
                                                    mcpFeedFilter = McpFeedFilter.ALL
                                                mcpFeedFilter != McpFeedFilter.OFFICIAL && mcpFeedFilter != McpFeedFilter.ALL ->
                                                    mcpFeedFilter = McpFeedFilter.OFFICIAL
                                                else -> feedRefreshKey++
                                            }
                                        }
                                    )
                                }
                            }
                            if (mcpFeedCursor != null && !discoveryLoading && mcpFeedFilter == McpFeedFilter.ALL) {
                                item(key = "remote_mcp_load_more") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 12.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (mcpLoadingMore) {
                                            AirLoadingIndicator(color = ext.accentBlue, size = 20.dp, strokeWidth = 2.dp)
                                        } else {
                                            AirButton(
                                                label = "Load more servers",
                                                style = AirButtonStyle.QUIET,
                                                onClick = {
                                                    val next = mcpFeedCursor ?: return@AirButton
                                                    mcpLoadingMore = true
                                                    val qSnapshot = activeMcpQuery
                                                    screenScope.launch {
                                                        val result = if (qSnapshot.length >= 3) {
                                                            discoveryClient.searchMcpFeed(query = qSnapshot, cursor = next, officialOnly = false)
                                                        } else {
                                                            discoveryClient.browseMcpFeed(cursor = next, officialOnly = false)
                                                        }
                                                        result.fold(
                                                            onSuccess = { outcome ->
                                                                val mergedRaw = (remoteMcpListings + outcome.listings).distinctBy { it.id }
                                                                val finalMerged = if (qSnapshot.length >= 3) {
                                                                    discoveryClient.rankMcpListings(mergedRaw, qSnapshot)
                                                                } else {
                                                                    mergedRaw
                                                                }
                                                                remoteMcpListings = finalMerged
                                                                mcpFeedCursor = outcome.nextCursor
                                                                if (qSnapshot.isEmpty()) {
                                                                    cachedAllMcpFeed = finalMerged to outcome.nextCursor
                                                                }
                                                            },
                                                            onFailure = { error ->
                                                                discoveryError = error.message ?: "Failed to load more MCP servers."
                                                            }
                                                        )
                                                        mcpLoadingMore = false
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        val installedSkills = filteredSkills.filter { it.installed }
                        val isSearchingSkills = searchQuery.trim().length >= 2

                        if (installedSkills.isNotEmpty()) {
                            item(key = "skills_section_installed") {
                                MarketplaceSectionLabel("Installed", Modifier.animateItem(itemFadeIn, itemPlace, itemFadeOut))
                            }
                            items(installedSkills, key = { it.id }) { skill ->
                                SkillRow(
                                    skill = skill,
                                    onInspect = { inspectingSkillId = skill.id },
                                    onInstall = { onInstallSkill(skill.id) },
                                    onToggle = { next -> onToggleSkill(skill.id, next) },
                                    modifier = Modifier.animateItem(itemFadeIn, itemPlace, itemFadeOut)
                                )
                            }
                        }

                        if (skillFeedFilter == SkillFeedFilter.INSTALLED) {
                            if (installedSkills.isEmpty()) {
                                item(key = "skills_installed_empty") {
                                    MarketplaceEmptyColumn(
                                        title = "No skills installed",
                                        body = "Explore skills.sh and anthropics/skills below, import a SKILL.md URL, or write your own.",
                                        showReset = true,
                                        onReset = { skillFeedFilter = SkillFeedFilter.ALL },
                                        modifier = Modifier.fillParentMaxHeight(0.7f)
                                    )
                                }
                            }
                        } else {
                            item(key = "remote_skills_header") {
                                val label = when {
                                    discoveryLoading && isSearchingSkills -> "Searching skills.sh & GitHub…"
                                    isSearchingSkills && activeSkillsQuery == searchQuery.trim() && discoveryError == null ->
                                        "${filteredRemoteSkills.size} ${if (filteredRemoteSkills.size == 1) "result" else "results"} in skills.sh & GitHub"
                                    isSearchingSkills -> "Search results in skills.sh & GitHub"
                                    else -> "Discover (skills.sh & anthropics/skills)"
                                }
                                MarketplaceSectionLabel(label)
                            }
                            if (unavailableProviders.isNotEmpty()) {
                                item(key = "remote_skills_partial_warning") {
                                    AirText(
                                        "Temporarily unavailable: ${unavailableProviders.joinToString(", ")}",
                                        color = ext.textSecondary,
                                        style = AirCodeType.secondary
                                    )
                                }
                            }
                            if (discoveryLoading && (filteredRemoteSkills.isEmpty() || (isSearchingSkills && activeSkillsQuery != searchQuery.trim()))) {
                                item(key = "remote_skills_loading") {
                                    MarketplaceFeedLoadingRow(
                                        if (isSearchingSkills) "Searching skills.sh and anthropics/skills for \"${searchQuery.trim()}\"…"
                                        else "Loading skills from skills.sh and anthropics/skills…"
                                    )
                                }
                            }
                            discoveryError?.let { message ->
                                item(key = "remote_skills_error") {
                                    MarketplaceFeedErrorRow(
                                        message = message,
                                        onRetry = { feedRefreshKey++ }
                                    )
                                }
                            }
                            items(filteredRemoteSkills, key = { "remote-skill-${it.id}" }) { listing ->
                                val existingSkill = remember(skills, listing) {
                                    skills.firstOrNull {
                                        it.installed && (
                                            it.remoteSkillId == listing.id ||
                                                (!it.sourceUrl.isNullOrBlank() && it.sourceUrl == listing.pageUrl)
                                            )
                                    }
                                }
                                val metaParts = buildList {
                                    add(listing.sourceProvider)
                                    if (listing.installs > 0) add("${formatInstallCount(listing.installs)} installs")
                                    if (listing.license.isNotBlank()) add(listing.license)
                                }.joinToString(", ")
                                RemoteMarketplaceRow(
                                    title = listing.name,
                                    publisher = listing.source,
                                    description = listing.description.ifBlank { "External skill from ${listing.source}." },
                                    metaLine = metaParts,
                                    iconUrl = listing.iconUrl,
                                    isSkill = true,
                                    actionLabel = if (existingSkill != null) "Installed" else "View",
                                    accent = existingSkill == null,
                                    onAction = {
                                        if (existingSkill != null) {
                                            inspectingSkillId = existingSkill.id
                                        } else {
                                            previewingSkillListing = listing
                                            previewingSkill = null
                                            previewSkillLoading = true
                                            previewSkillError = null
                                            screenScope.launch {
                                                discoveryClient.fetchSkillPreview(listing).fold(
                                                    onSuccess = { preview ->
                                                        if (previewingSkillListing?.id == listing.id) {
                                                            previewingSkill = preview
                                                            previewSkillError = null
                                                        }
                                                    },
                                                    onFailure = { error ->
                                                        if (previewingSkillListing?.id == listing.id) {
                                                            previewSkillError = error.message ?: "Could not load skill preview."
                                                        }
                                                    }
                                                )
                                                if (previewingSkillListing?.id == listing.id) {
                                                    previewSkillLoading = false
                                                }
                                            }
                                        }
                                    }
                                )
                            }
                            if (!discoveryLoading && discoveryError == null && filteredRemoteSkills.isEmpty()) {
                                item(key = "remote_skills_empty") {
                                    MarketplaceEmptyInline(
                                        message = if (skillFeedFilter != SkillFeedFilter.ALL) {
                                            "No skills match the \"${skillFeedFilter.label}\" filter."
                                        } else if (isSearchingSkills) {
                                            "No external skills found for \"${searchQuery.trim()}\"."
                                        } else {
                                            "No external skills returned right now."
                                        },
                                        actionLabel = if (skillFeedFilter != SkillFeedFilter.ALL) "Reset filter" else "Refresh",
                                        onAction = {
                                            if (skillFeedFilter != SkillFeedFilter.ALL) skillFeedFilter = SkillFeedFilter.ALL
                                            else feedRefreshKey++
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Bottom search bar
            MarketplaceBottomBar(
                query = searchQuery,
                placeholder = if (selectedTab == MarketplaceTab.MCP) {
                    "Search MCP servers…"
                } else {
                    "Search skills…"
                },
                onQueryChange = { searchQuery = it }
            )
        }
    }

    val activeServer = mcpServers.firstOrNull { it.id == inspectingServerId }
    McpServerDetailSheet(
        server = activeServer,
        isBusy = activeServer?.id in busyIds,
        oauthState = oauthState,
        onStartOAuth = onStartOAuthForServer,
        onClearOAuthState = onClearOAuthState,
        onDismiss = { inspectingServerId = null },
        onSaveAndTest = { url, transport, command, args, headers, enabled ->
            val target = activeServer ?: return@McpServerDetailSheet
            onUpdateMcpConfig(target.id, url, transport, command, args, headers, enabled) { result ->
                if (result.isSuccess) inspectingServerId = null
            }
        },
        onTestOnly = onTestMcp,
        onUninstall = onUninstallMcp
    )

    val activeSkill = skills.firstOrNull { it.id == inspectingSkillId }
    SkillDetailSheet(
        skill = activeSkill,
        isUpdating = activeSkill?.id in busyIds,
        onDismiss = { inspectingSkillId = null },
        onInstallOrToggle = { id, enable ->
            val target = skills.firstOrNull { it.id == id }
            if (target?.installed == true) onToggleSkill(id, enable) else onInstallSkill(id)
        },
        onUpdateFromSource = { id ->
            onUpdateSkill(id) { result ->
                if (result.isFailure) {
                    discoveryError = result.exceptionOrNull()?.message ?: "Could not update skill."
                }
            }
        },
        onSaveEdit = { id, name, summary, body ->
            onSaveCustomSkill(id, name, summary, body) { }
        },
        onUninstall = onUninstallSkill
    )

    RemoteMcpPreviewSheet(
        listing = previewingMcpListing,
        isBusy = installingDiscoveredMcp,
        errorMessage = previewMcpError,
        oauthState = oauthState,
        onStartOAuth = onStartOAuthForListing,
        onClearOAuthState = onClearOAuthState,
        onDismiss = {
            if (!installingDiscoveredMcp) {
                previewingMcpListing = null
                previewMcpError = null
                onClearOAuthState()
            }
        },
        onInstall = { listing, headerName, headerValue, trusted ->
            installingDiscoveredMcp = true
            previewMcpError = null
            onInstallDiscoveredMcp(listing, headerName, headerValue, trusted) { result ->
                installingDiscoveredMcp = false
                if (result.isSuccess) {
                    previewingMcpListing = null
                    previewMcpError = null
                    selectedTab = MarketplaceTab.MCP
                } else {
                    previewMcpError = result.exceptionOrNull()?.message ?: "Could not connect and add server."
                }
            }
        }
    )

    RemoteSkillPreviewSheet(
        listing = previewingSkillListing,
        preview = previewingSkill,
        isLoading = previewSkillLoading,
        errorMessage = previewSkillError,
        onDismiss = {
            previewingSkillListing = null
            previewingSkill = null
            previewSkillLoading = false
            previewSkillError = null
        },
        onInstall = { preview, trusted ->
            onInstallExternalSkill(preview, trusted) { result ->
                if (result.isSuccess) {
                    previewingSkillListing = null
                    previewingSkill = null
                    previewSkillLoading = false
                    previewSkillError = null
                    selectedTab = MarketplaceTab.SKILLS
                } else {
                    previewSkillError = result.exceptionOrNull()?.message ?: "Could not install external skill."
                }
            }
        }
    )

    AddCustomMarketplaceSheet(
        visible = customSheetInitialMode != null,
        initialMode = customSheetInitialMode ?: CustomCreateMode.MCP,
        isImporting = "import-skill" in busyIds,
        onDismiss = { customSheetInitialMode = null },
        onAddCustomMcp = { name, summary, transport, url, command, argsText, authName, authVal ->
            onAddCustomMcp(name, summary, transport, url, command, argsText, authName, authVal) {
                customSheetInitialMode = null
            }
        },
        onImportSkillUrl = { url ->
            onImportSkillFromUrl(url) { res ->
                if (res.isSuccess) {
                    selectedTab = MarketplaceTab.SKILLS
                    customSheetInitialMode = null
                }
            }
        },
        onCreateSkill = { name, summary, body ->
            onSaveCustomSkill(null, name, summary, body) { res ->
                if (res.isSuccess) {
                    selectedTab = MarketplaceTab.SKILLS
                    customSheetInitialMode = null
                }
            }
        }
    )
}

@Composable
private fun MarketplaceFeedLoadingRow(label: String) {
    val ext = LocalAirCodeColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp, horizontal = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        AirLoadingIndicator(color = ext.accentBlue, size = 18.dp, strokeWidth = 2.dp)
        Spacer(Modifier.width(10.dp))
        AirText(label, color = ext.textSecondary, style = AirCodeType.secondary)
    }
}

@Composable
private fun MarketplaceFeedErrorRow(message: String, onRetry: () -> Unit) {
    val ext = LocalAirCodeColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AirCodeCorners.small))
            .background(ext.fill)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        AirText(
            message,
            color = ext.statusDanger,
            style = AirCodeType.secondary,
            modifier = Modifier.weight(1f)
        )
        AirIconButton(contentDescription = "Retry", onClick = onRetry) {
            Image(
                painter = rememberVectorPainter(Icons.Outlined.Refresh),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                colorFilter = ColorFilter.tint(ext.accentBlue)
            )
        }
    }
}

@Composable
private fun MarketplaceEmptyInline(message: String, actionLabel: String, onAction: () -> Unit) {
    val ext = LocalAirCodeColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 28.dp, horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        AirText(message, color = ext.textSecondary, style = AirCodeType.secondary, textAlign = TextAlign.Center)
        AirButton(label = actionLabel, style = AirButtonStyle.QUIET, onClick = onAction)
    }
}

@Composable
private fun RemoteMarketplaceRow(
    title: String,
    publisher: String,
    description: String,
    metaLine: String,
    iconUrl: String,
    isSkill: Boolean,
    actionLabel: String,
    accent: Boolean = true,
    enabled: Boolean = true,
    onAction: () -> Unit
) {
    val ext = LocalAirCodeColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 76.dp)
            .clip(RoundedCornerShape(AirCodeCorners.small))
            .clickable(enabled = enabled, role = Role.Button, onClick = onAction)
            .padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MarketplaceAvatar(
            title = title,
            iconUrl = iconUrl,
            isSkill = isSkill,
            size = 46.dp,
            cornerRadius = 13.dp
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            AirText(title, color = ext.textPrimary, style = AirCodeType.rowTitle.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (publisher.isNotBlank()) {
                AirText(publisher, color = ext.textSecondary, style = AirCodeType.secondary.copy(fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (description.isNotBlank()) {
                AirText(description, color = ext.textSecondary, style = AirCodeType.secondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (metaLine.isNotBlank()) {
                AirText(metaLine, color = ext.textSecondary, style = AirCodeType.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.width(10.dp))
        QuietRowActionButton(
            label = actionLabel,
            accent = accent && enabled,
            onClick = { if (enabled) onAction() }
        )
    }
}


@Composable
private fun QuietTabPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalAirCodeColors.current
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .airPressScale(interaction, pressedScale = 0.96f)
            .height(48.dp)
            .clip(CircleShape)
            .clickable(interactionSource = interaction, indication = LocalIndication.current, role = Role.Tab, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(if (selected) ext.accentBlueTint else ext.fill)
                .height(32.dp)
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            AirText(
                label,
                style = AirCodeType.secondary.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal),
                color = if (selected) ext.accentBlue else ext.text
            )
        }
    }
}

@Composable
private fun MarketplaceSectionLabel(label: String, modifier: Modifier = Modifier) {
    val ext = LocalAirCodeColors.current
    AirText(
        label,
        modifier = modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp),
        color = ext.textSecondary,
        style = AirCodeType.sectionLabel
    )
}

@Composable
private fun McpServerRow(
    server: McpServerConfig,
    isBusy: Boolean,
    onOpenConfig: () -> Unit,
    onInstall: () -> Unit,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalAirCodeColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .clip(RoundedCornerShape(AirCodeCorners.small))
            .clickable(role = Role.Button, onClick = onOpenConfig)
            .padding(horizontal = 4.dp, vertical = 10.dp)
            .testTag("mcp_card_${server.slug}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MarketplaceAvatar(
            title = server.name,
            iconUrl = server.iconUrl,
            isSkill = false,
            size = 44.dp,
            cornerRadius = 12.dp
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            AirText(
                server.name,
                color = ext.textPrimary,
                style = AirCodeType.rowTitle.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            AirText(
                server.summary,
                color = ext.textSecondary,
                style = AirCodeType.secondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val metaText = when {
                isBusy || server.lastStatus == McpConnectionStatus.CONNECTING ->
                    "${McpConnectionStatus.CONNECTING.label}…"
                server.lastStatus == McpConnectionStatus.CONNECTED ->
                    "${McpConnectionStatus.CONNECTED.label}, ${server.transport.label}, ${server.discoveredTools.size} tools"
                server.lastStatus == McpConnectionStatus.ERROR ->
                    "${McpConnectionStatus.ERROR.label}${server.lastError?.let { ": $it" } ?: ""}"
                server.requiresAuth && !server.hasRequiredAuth() ->
                    "${server.sourceProvider}, Auth required"
                server.installed ->
                    "${McpConnectionStatus.DISCONNECTED.label}, ${server.transport.label}"
                else -> "${server.sourceProvider}, ${server.transport.label}"
            }
            val metaColor = when {
                server.lastStatus == McpConnectionStatus.ERROR -> ext.statusDanger
                server.lastStatus == McpConnectionStatus.CONNECTED && server.enabled -> ext.statusSuccess
                isBusy || server.lastStatus == McpConnectionStatus.CONNECTING -> ext.accentBlue
                else -> ext.textSecondary
            }
            AirText(metaText, color = metaColor, style = AirCodeType.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(10.dp))
        when {
            isBusy -> AirLoadingIndicator(color = ext.accent, size = 18.dp, strokeWidth = 2.dp)
            !server.installed -> QuietRowActionButton(
                label = if (server.requiresAuth) "Set up" else "Add",
                accent = !server.requiresAuth,
                onClick = onInstall,
                modifier = Modifier.testTag("mcp_install_${server.slug}")
            )
            else -> Row(verticalAlignment = Alignment.CenterVertically) {
                AirIconButton(contentDescription = "Configure ${server.name}", onClick = onOpenConfig) {
                    Image(
                        painter = rememberVectorPainter(Icons.Outlined.Tune),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        colorFilter = ColorFilter.tint(ext.textSecondary)
                    )
                }
                QuietAirSwitch(checked = server.enabled, onCheckedChange = onToggle)
            }
        }
    }
}

@Composable
private fun SkillRow(
    skill: SkillItemConfig,
    onInspect: () -> Unit,
    onInstall: () -> Unit,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalAirCodeColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .clip(RoundedCornerShape(AirCodeCorners.small))
            .clickable(role = Role.Button, onClick = onInspect)
            .padding(horizontal = 4.dp, vertical = 10.dp)
            .testTag("skill_card_${skill.slug}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MarketplaceAvatar(
            title = skill.name,
            iconUrl = skill.iconUrl,
            isSkill = true,
            size = 44.dp,
            cornerRadius = 12.dp
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            AirText(
                skill.name,
                color = ext.textPrimary,
                style = AirCodeType.rowTitle.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            AirText(
                skill.summary,
                color = ext.textSecondary,
                style = AirCodeType.secondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val stateLabel = when {
                !skill.installed -> "Not installed"
                skill.enabled -> "Enabled"
                else -> "Disabled"
            }
            val attribution = skill.sourceProvider.ifBlank { skill.author }
            AirText(
                if (attribution.isNotBlank()) "$stateLabel, $attribution" else stateLabel,
                color = if (skill.installed && skill.enabled) ext.statusSuccess else ext.textSecondary,
                style = AirCodeType.secondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(10.dp))
        if (!skill.installed) {
            QuietRowActionButton(
                label = "Add",
                accent = true,
                onClick = onInstall,
                modifier = Modifier.testTag("skill_install_${skill.slug}")
            )
        } else {
            QuietAirSwitch(checked = skill.enabled, onCheckedChange = onToggle)
        }
    }
}

@Composable
private fun QuietRowActionButton(
    label: String,
    accent: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalAirCodeColors.current
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .airPressScale(interaction, pressedScale = 0.95f)
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .clickable(interactionSource = interaction, indication = LocalIndication.current, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(if (accent) ext.accentBlueTint else ext.fill)
                .height(32.dp)
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            AirText(
                label,
                style = AirCodeType.secondary.copy(fontWeight = FontWeight.Medium),
                color = if (accent) ext.accentBlue else ext.textPrimary
            )
        }
    }
}

@Composable
private fun QuietAirSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val ext = LocalAirCodeColors.current
    val reducedMotion = rememberReducedMotion()
    val trackColor by animateColorAsState(
        targetValue = if (checked) ext.accentBlue else ext.subtleSurface,
        animationSpec = if (reducedMotion) snap() else tween(180, easing = MarketplaceEase),
        label = "quiet-switch-track"
    )
    val borderColor by animateColorAsState(
        targetValue = if (checked) ext.accentBlue else ext.hairlineBorder,
        animationSpec = if (reducedMotion) snap() else tween(180, easing = MarketplaceEase),
        label = "quiet-switch-border"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 20.dp else 0.dp,
        animationSpec = if (reducedMotion) snap() else tween(180, easing = MarketplaceEase),
        label = "quiet-switch-thumb"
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
private fun MarketplaceEmptyColumn(
    title: String,
    body: String,
    showReset: Boolean,
    onReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalAirCodeColors.current
    Column(
        modifier = modifier.padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        AirCodeMark(size = 44.dp)
        Spacer(Modifier.height(20.dp))
        AirText(title, color = ext.textPrimary, style = AirCodeType.heading, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        AirText(body, style = AirCodeType.secondary.copy(color = ext.textSecondary), textAlign = TextAlign.Center)
        if (showReset) {
            Spacer(Modifier.height(16.dp))
            AirButton("Reset filters", onClick = onReset, style = AirButtonStyle.QUIET)
        }
    }
}

@Composable
private fun MarketplaceBottomBar(
    query: String,
    placeholder: String,
    onQueryChange: (String) -> Unit
) {
    val ext = LocalAirCodeColors.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val searchPainter = rememberVectorPainter(Icons.Outlined.Search)
    val closePainter = rememberVectorPainter(Icons.Outlined.Close)

    BackHandler(enabled = query.isNotEmpty()) {
        onQueryChange("")
        focusManager.clearFocus()
        keyboardController?.hide()
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .height(52.dp)
            .clip(CircleShape)
            .background(ext.surface)
            .border(1.dp, ext.border, CircleShape)
            .padding(start = 16.dp, end = if (query.isNotEmpty()) 4.dp else 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            painter = searchPainter,
            contentDescription = "Search marketplace",
            modifier = Modifier.size(20.dp),
            colorFilter = ColorFilter.tint(ext.textSecondary)
        )
        Spacer(Modifier.width(12.dp))
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart
        ) {
            if (query.isEmpty()) {
                AirText(
                    placeholder,
                    color = ext.textSecondary,
                    style = AirCodeType.body,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                }),
                cursorBrush = SolidColor(ext.accentBlue),
                textStyle = AirCodeType.body.copy(color = ext.textPrimary),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("marketplace_search_input")
            )
        }
        if (query.isNotEmpty()) {
            AirIconButton(
                contentDescription = "Clear search",
                onClick = { onQueryChange("") }
            ) {
                Image(
                    painter = closePainter,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    colorFilter = ColorFilter.tint(ext.textSecondary)
                )
            }
        }
    }
}
