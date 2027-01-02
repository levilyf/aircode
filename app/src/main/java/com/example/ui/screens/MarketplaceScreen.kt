package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.snap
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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.WarningAmber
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
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.marketplace.MarketplaceDiscoveryClient
import com.example.marketplace.MarketplaceTab
import com.example.marketplace.McpConnectionStatus
import com.example.marketplace.McpOAuthUiState
import com.example.marketplace.McpServerConfig
import com.example.marketplace.McpTransport
import com.example.marketplace.OfficialMcpProvider
import com.example.marketplace.OfficialMcpRegistry
import com.example.marketplace.RemoteMcpListing
import com.example.marketplace.RemoteSkillListing
import com.example.marketplace.RemoteSkillPreview
import com.example.marketplace.SkillItemConfig
import com.example.marketplace.SkillUpdatePreview
import com.example.ui.components.AirAnchoredPopup
import com.example.ui.components.AirButton
import com.example.ui.components.AirButtonStyle
import com.example.ui.components.AirLoadingIndicator
import com.example.ui.components.AirPopupItem
import com.example.ui.components.AirText
import com.example.ui.components.OfficialProviderCard
import com.example.ui.components.airPressScale
import com.example.ui.components.rememberReducedMotion
import com.example.ui.theme.AirCodeCorners
import com.example.ui.theme.AirCodeSpace
import com.example.ui.theme.AirCodeType
import com.example.ui.theme.LocalAirCodeColors
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class McpFeedFilter(val label: String) {
    OFFICIAL("Official"),
    ALL("All"),
    NO_AUTH("No auth"),
    AUTH_REQUIRED("Auth required"),
    STREAMABLE_HTTP("HTTP"),
    SSE("SSE")
}

private enum class SkillFeedFilter(val label: String) {
    ALL("All"),
    SKILLS_SH("skills.sh"),
    ANTHROPIC("anthropics/skills")
}

private val QuickTopics = listOf("github", "cloudflare", "notion", "stripe", "react", "testing")

@Composable
fun MarketplaceScreen(
    initialTab: String = MarketplaceTab.DISCOVER.routeValue,
    mcpServers: List<McpServerConfig>,
    skills: List<SkillItemConfig>,
    busyIds: Set<String>,
    oauthState: McpOAuthUiState = McpOAuthUiState.Idle,
    oauthStatesByTarget: Map<String, McpOAuthUiState> = emptyMap(),
    onConnectOfficialProvider: (OfficialMcpProvider) -> Unit = {},
    onClearOAuthState: () -> Unit = {},
    onSubmitOAuthRedirect: (String) -> Unit = {},
    onLogoutMcpOAuth: (String) -> Unit = {},
    onPreflightMcpOAuth: suspend (
        serverId: String?,
        serverName: String?,
        serverUrl: String,
        clientId: String?,
        scope: String?,
        authServerMetadataUrl: String?
    ) -> Result<com.example.marketplace.McpOAuthMetadata> = { _, _, _, _, _, _ ->
        Result.failure(IllegalStateException("OAuth preflight unavailable"))
    },
    onStartOAuthForListing: (
        listing: RemoteMcpListing,
        customClientId: String,
        customClientSecret: String,
        trustedByUser: Boolean,
        preferDeviceFlow: Boolean,
        useLoopbackRedirect: Boolean,
        customScope: String
    ) -> Unit = { _, _, _, _, _, _, _ -> },
    onStartOAuthForServer: (
        server: McpServerConfig,
        customClientId: String,
        customClientSecret: String,
        preferDeviceFlow: Boolean,
        useLoopbackRedirect: Boolean,
        customScope: String
    ) -> Unit = { _, _, _, _, _, _ -> },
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
        extraHeaders: Map<String, String>,
        extraEnv: Map<String, String>,
        onComplete: (Result<McpServerConfig>) -> Unit
    ) -> Unit,
    onUninstallMcp: (String) -> Unit,
    onInstallSkill: (String) -> Unit,
    onInstallExternalSkill: (
        preview: RemoteSkillPreview,
        trustedByUser: Boolean,
        onComplete: (Result<SkillItemConfig>) -> Unit
    ) -> Unit = { _, _, _ -> },
    onUpdateSkill: (String, (Result<SkillUpdatePreview>) -> Unit) -> Unit = { _, _ -> },
    secretsError: String? = null,
    onRetrySecrets: () -> Unit = {},
    onResetSecrets: () -> Unit = {},
    pendingSkillUpdate: SkillUpdatePreview? = null,
    onApproveSkillUpdate: () -> Unit = {},
    onDeclineSkillUpdate: () -> Unit = {},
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
            MarketplaceTab.entries.firstOrNull { it.routeValue == initialTab } ?: MarketplaceTab.DISCOVER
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

        when (selectedTab) {
            MarketplaceTab.INSTALLED -> {
                discoveryLoading = false
            }

            MarketplaceTab.DISCOVER -> {
                if (query.isEmpty()) {
                    activeMcpQuery = ""
                    activeSkillsQuery = ""
                    val cachedMcp = cachedOfficialMcpFeed
                    val cachedSkills = cachedSkillsFeed
                    if (cachedMcp != null && cachedSkills != null && feedRefreshKey == 0) {
                        remoteMcpListings = cachedMcp.first
                        mcpFeedCursor = cachedMcp.second
                        remoteSkillListings = cachedSkills.first
                        unavailableProviders = cachedSkills.second
                        discoveryLoading = false
                        return@LaunchedEffect
                    }
                    discoveryLoading = true
                    coroutineScope {
                        val mcpJob = async {
                            if (cachedMcp != null && feedRefreshKey == 0) Result.success(
                                com.example.marketplace.RemoteMcpFeedOutcome(cachedMcp.first, cachedMcp.second)
                            ) else discoveryClient.browseMcpFeed(officialOnly = true)
                        }
                        val skillsJob = async {
                            if (cachedSkills != null && feedRefreshKey == 0) Result.success(
                                com.example.marketplace.RemoteSkillsSearchOutcome(cachedSkills.first, cachedSkills.second)
                            ) else discoveryClient.browseSkillsFeed()
                        }
                        val mcpRes = mcpJob.await()
                        val skillsRes = skillsJob.await()

                        mcpRes.onSuccess { outcome ->
                            remoteMcpListings = outcome.listings
                            mcpFeedCursor = outcome.nextCursor
                            cachedOfficialMcpFeed = outcome.listings to outcome.nextCursor
                        }
                        skillsRes.onSuccess { outcome ->
                            remoteSkillListings = outcome.listings
                            unavailableProviders = outcome.unavailableProviders
                            cachedSkillsFeed = outcome.listings to outcome.unavailableProviders
                        }
                        if (mcpRes.isFailure && skillsRes.isFailure) {
                            discoveryError = mcpRes.exceptionOrNull()?.message
                                ?: skillsRes.exceptionOrNull()?.message
                                ?: "Could not load discovery feeds."
                        }
                    }
                    discoveryLoading = false
                } else {
                    delay(250)
                    discoveryLoading = true
                    coroutineScope {
                        val mcpJob = if (query.length >= 3) {
                            async { discoveryClient.searchMcpFeed(query = query, officialOnly = false) }
                        } else null
                        val skillsJob = if (query.length >= 2) {
                            async { discoveryClient.searchSkillsCombined(query) }
                        } else null

                        val mcpRes = mcpJob?.await()
                        val skillsRes = skillsJob?.await()

                        if (mcpRes != null) {
                            mcpRes.onSuccess { outcome ->
                                remoteMcpListings = outcome.listings
                                mcpFeedCursor = outcome.nextCursor
                                activeMcpQuery = query
                            }.onFailure {
                                remoteMcpListings = emptyList()
                                activeMcpQuery = query
                            }
                        } else {
                            activeMcpQuery = ""
                        }

                        if (skillsRes != null) {
                            skillsRes.onSuccess { outcome ->
                                remoteSkillListings = outcome.listings
                                unavailableProviders = outcome.unavailableProviders
                                activeSkillsQuery = query
                            }.onFailure {
                                remoteSkillListings = emptyList()
                                unavailableProviders = emptyList()
                                activeSkillsQuery = query
                            }
                        } else {
                            activeSkillsQuery = ""
                        }

                        if ((mcpRes?.isFailure == true) && (skillsRes == null || skillsRes.isFailure)) {
                            discoveryError = mcpRes.exceptionOrNull()?.message ?: "Search failed."
                        }
                    }
                    discoveryLoading = false
                }
            }

            MarketplaceTab.MCP -> {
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
            }

            MarketplaceTab.SKILLS -> {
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
    }

    var addPopup by remember { mutableStateOf(false) }
    var inspectingServerId by remember { mutableStateOf<String?>(null) }
    var inspectingSkillId by remember { mutableStateOf<String?>(null) }
    var customSheetInitialMode by remember { mutableStateOf<CustomCreateMode?>(null) }

    val installedMcpServers = remember(mcpServers, searchQuery) {
        val tokens = searchQuery.trim().lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
        mcpServers.filter { it.installed }.filter { server ->
            tokens.isEmpty() || run {
                val hay = "${server.name} ${server.slug} ${server.summary} ${server.publisher} ${server.sourceProvider}".lowercase()
                tokens.all { hay.contains(it) }
            }
        }.sortedWith(
            compareByDescending<McpServerConfig> { it.needsReauth || it.lastStatus == McpConnectionStatus.ERROR }
                .thenByDescending { it.enabled }
                .thenBy { it.name.lowercase() }
        )
    }

    val installedSkills = remember(skills, searchQuery) {
        val tokens = searchQuery.trim().lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
        skills.filter { it.installed }.filter { skill ->
            tokens.isEmpty() || run {
                val hay = "${skill.name} ${skill.slug} ${skill.summary} ${skill.author} ${skill.sourceProvider}".lowercase()
                tokens.all { hay.contains(it) }
            }
        }.sortedWith(
            compareByDescending<SkillItemConfig> { it.enabled }
                .thenBy { it.name.lowercase() }
        )
    }

    val filteredRemoteMcp = remember(remoteMcpListings, mcpFeedFilter) {
        when (mcpFeedFilter) {
            McpFeedFilter.OFFICIAL -> remoteMcpListings.filter { it.isFirstPartyOfficial }
            McpFeedFilter.ALL -> remoteMcpListings
            McpFeedFilter.NO_AUTH -> remoteMcpListings.filterNot { it.requiresAuth }
            McpFeedFilter.AUTH_REQUIRED -> remoteMcpListings.filter { it.requiresAuth }
            McpFeedFilter.STREAMABLE_HTTP -> remoteMcpListings.filter { it.transport == McpTransport.STREAMABLE_HTTP }
            McpFeedFilter.SSE -> remoteMcpListings.filter { it.transport == McpTransport.SSE }
        }
    }

    val filteredRemoteSkills = remember(remoteSkillListings, skillFeedFilter) {
        when (skillFeedFilter) {
            SkillFeedFilter.ALL -> remoteSkillListings
            SkillFeedFilter.SKILLS_SH -> remoteSkillListings.filter { it.sourceProvider.contains("skills.sh", ignoreCase = true) }
            SkillFeedFilter.ANTHROPIC -> remoteSkillListings.filter { it.sourceProvider.contains("anthropic", ignoreCase = true) }
        }
    }

    val activeMcpCount = remember(mcpServers) { mcpServers.count { it.installed && it.enabled } }
    val activeSkillCount = remember(skills) { skills.count { it.installed && it.enabled } }
    val totalInstalledCount = remember(mcpServers, skills) {
        mcpServers.count { it.installed } + skills.count { it.installed }
    }
    val totalToolsCount = remember(mcpServers) {
        mcpServers.filter { it.installed && it.enabled }.sumOf { it.discoveredTools.size }
    }
    val issueCount = remember(mcpServers) {
        mcpServers.count { it.installed && (it.needsReauth || it.lastStatus == McpConnectionStatus.ERROR) }
    }

    fun openRemoteMcp(listing: RemoteMcpListing) {
        val existing = mcpServers.firstOrNull {
            it.installed && (
                it.url.equals(listing.endpoint, ignoreCase = true) ||
                    it.id == "mcp-reg-${listing.id.replace(Regex("[^a-zA-Z0-9_-]"), "-").lowercase()}"
                )
        }
        if (existing != null) {
            inspectingServerId = existing.id
        } else {
            previewMcpError = null
            previewingMcpListing = listing
        }
    }

    fun openRemoteSkill(listing: RemoteSkillListing) {
        val existing = skills.firstOrNull {
            it.installed && (
                it.remoteSkillId == listing.id ||
                    (!it.sourceUrl.isNullOrBlank() && it.sourceUrl == listing.pageUrl)
                )
        }
        if (existing != null) {
            inspectingSkillId = existing.id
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

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ext.canvas)
            .statusBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 960.dp)
                .fillMaxSize()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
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
                    Box(
                        Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(ext.fill),
                        contentAlignment = Alignment.Center
                    ) {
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
                    "Marketplace",
                    style = AirCodeType.title.copy(fontSize = 19.sp),
                    color = ext.text,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                val totalActive = activeMcpCount + activeSkillCount
                if (totalActive > 0) {
                    BentoPillAction(
                        label = "$totalActive active",
                        accent = false,
                        onClick = { selectedTab = MarketplaceTab.INSTALLED }
                    )
                    Spacer(Modifier.width(4.dp))
                }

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
                        Box(
                            Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(ext.fill),
                            contentAlignment = Alignment.Center
                        ) {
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
                        title = "Add integration",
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

            Spacer(Modifier.height(6.dp))

            // Top Search Bar
            MarketplaceTopSearchBar(
                query = searchQuery,
                placeholder = when (selectedTab) {
                    MarketplaceTab.DISCOVER -> "Search MCP servers & skills…"
                    MarketplaceTab.MCP -> "Search Official MCP Registry…"
                    MarketplaceTab.SKILLS -> "Search skills.sh & GitHub skills…"
                    MarketplaceTab.INSTALLED -> "Filter installed servers & skills…"
                },
                onQueryChange = { searchQuery = it }
            )

            Spacer(Modifier.height(6.dp))

            // Top-level Bento navigation pills
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MarketplaceTabPill(
                    label = MarketplaceTab.DISCOVER.label,
                    selected = selectedTab == MarketplaceTab.DISCOVER,
                    onClick = { selectedTab = MarketplaceTab.DISCOVER },
                    modifier = Modifier.testTag("marketplace_tab_discover")
                )
                MarketplaceTabPill(
                    label = MarketplaceTab.MCP.label,
                    selected = selectedTab == MarketplaceTab.MCP,
                    onClick = { selectedTab = MarketplaceTab.MCP },
                    modifier = Modifier.testTag("marketplace_tab_mcp")
                )
                MarketplaceTabPill(
                    label = MarketplaceTab.SKILLS.label,
                    selected = selectedTab == MarketplaceTab.SKILLS,
                    onClick = { selectedTab = MarketplaceTab.SKILLS },
                    modifier = Modifier.testTag("marketplace_tab_skills")
                )
                MarketplaceTabPill(
                    label = MarketplaceTab.INSTALLED.label,
                    selected = selectedTab == MarketplaceTab.INSTALLED,
                    badgeCount = totalInstalledCount,
                    alertDot = issueCount > 0,
                    onClick = { selectedTab = MarketplaceTab.INSTALLED },
                    modifier = Modifier.testTag("marketplace_tab_installed")
                )
            }

            secretsError?.let { errMsg ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp)
                        .clip(RoundedCornerShape(AirCodeCorners.small))
                        .background(ext.statusDanger.copy(alpha = 0.10f))
                        .border(1.dp, ext.statusDanger.copy(alpha = 0.30f), RoundedCornerShape(AirCodeCorners.small))
                        .padding(12.dp)
                        .testTag("marketplace_secrets_error_banner"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AirText(text = errMsg, style = AirCodeType.secondary, color = ext.statusDanger)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AirButton(
                            label = "Retry Decrypt",
                            onClick = onRetrySecrets,
                            style = AirButtonStyle.QUIET,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("marketplace_secrets_retry_button")
                        )
                        AirButton(
                            label = "Clear File",
                            onClick = onResetSecrets,
                            style = AirButtonStyle.DANGER,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("marketplace_secrets_reset_button")
                        )
                    }
                }
            }

            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                val gridColumns = if (maxWidth >= 600.dp) 2 else 1
                val supportsTwoUpPair = maxWidth >= 340.dp

                AnimatedContent(
                    targetState = selectedTab,
                    modifier = Modifier.fillMaxSize(),
                    transitionSpec = {
                        if (reducedMotion) {
                            androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None
                        } else {
                            val forward = targetState.ordinal >= initialState.ordinal
                            val enter = fadeIn(tween(180, easing = MarketplaceBentoEase)) +
                                slideInHorizontally(tween(190, easing = MarketplaceBentoEase)) { if (forward) it / 10 else -it / 10 }
                            val exit = fadeOut(tween(120)) +
                                slideOutHorizontally(tween(140, easing = MarketplaceBentoEase)) { if (forward) -it / 10 else it / 10 }
                            (enter togetherWith exit).using(SizeTransform(clip = false))
                        }
                    },
                    label = "marketplace-bento-tab-content"
                ) { activeTab ->
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = 6.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        when (activeTab) {
                            MarketplaceTab.DISCOVER -> {
                                val cleanQuery = searchQuery.trim()
                                if (cleanQuery.isEmpty()) {
                                    // Topic shortcuts strip
                                    item(key = "discover_topics") {
                                        BentoFilterChipRow(
                                            chips = QuickTopics.map { it to false },
                                            onSelect = { idx -> searchQuery = QuickTopics[idx] }
                                        )
                                    }

                                    // 1. Hero Spotlight (2x1 full-width)
                                    val officialSpotlight = remoteMcpListings.firstOrNull { it.isFirstPartyOfficial }
                                        ?: remoteMcpListings.firstOrNull()
                                    val secondaryMcp = remoteMcpListings.filter { it.isFirstPartyOfficial }.getOrNull(1)
                                        ?: remoteMcpListings.getOrNull(1)
                                    val topSkill = remoteSkillListings.firstOrNull()

                                    if (officialSpotlight != null) {
                                        val isInstalled = isMcpListingInstalled(mcpServers, officialSpotlight)
                                        item(key = "discover_hero_spotlight") {
                                            BentoHeroSpotlightCard(
                                                eyebrow = if (officialSpotlight.isFirstPartyOfficial) "Official Spotlight" else "Featured Server",
                                                title = officialSpotlight.name,
                                                publisher = officialSpotlight.publisher.ifBlank { officialSpotlight.sourceProvider },
                                                description = officialSpotlight.description,
                                                iconUrl = officialSpotlight.iconUrl,
                                                isSkill = false,
                                                badges = buildMcpBadges(officialSpotlight, ext),
                                                actionLabel = if (isInstalled) "Installed" else "View",
                                                installed = isInstalled,
                                                onOpen = { openRemoteMcp(officialSpotlight) }
                                            )
                                        }
                                    } else if (discoveryLoading) {
                                        item(key = "discover_loading") {
                                            MarketplaceBentoLoadingRow("Loading official MCP servers & skills…")
                                        }
                                    }

                                    // 2. Paired Featured Bento Row (1x1 + 1x1)
                                    if (supportsTwoUpPair && (secondaryMcp != null || topSkill != null)) {
                                        item(key = "discover_featured_pair") {
                                            BentoTwoColumnPair(
                                                left = { tileMod ->
                                                    if (secondaryMcp != null) {
                                                        val mcpInstalled = isMcpListingInstalled(mcpServers, secondaryMcp)
                                                        BentoCompactTile(
                                                            eyebrow = "Official MCP",
                                                            title = secondaryMcp.name,
                                                            subtitle = secondaryMcp.description,
                                                            footerMeta = secondaryMcp.transport.label,
                                                            iconUrl = secondaryMcp.iconUrl,
                                                            isSkill = false,
                                                            badge = if (secondaryMcp.requiresAuth) {
                                                                BentoBadgeSpec("Auth", icon = Icons.Outlined.Lock)
                                                            } else {
                                                                BentoBadgeSpec("Open", tint = ext.statusSuccess.copy(alpha = 0.14f), textColor = ext.statusSuccess)
                                                            },
                                                            actionLabel = if (mcpInstalled) "Open" else "View",
                                                            installed = mcpInstalled,
                                                            onOpen = { openRemoteMcp(secondaryMcp) },
                                                            modifier = tileMod
                                                        )
                                                    } else if (topSkill != null) {
                                                        val skillInstalled = isSkillListingInstalled(skills, topSkill)
                                                        BentoCompactTile(
                                                            eyebrow = "Top Skill",
                                                            title = topSkill.name,
                                                            subtitle = topSkill.description.ifBlank { "Agent skill from ${topSkill.source}" },
                                                            footerMeta = topSkill.sourceProvider,
                                                            iconUrl = topSkill.iconUrl,
                                                            isSkill = true,
                                                            badge = if (topSkill.installs > 0) BentoBadgeSpec("${formatInstallCount(topSkill.installs)}") else null,
                                                            actionLabel = if (skillInstalled) "Open" else "View",
                                                            installed = skillInstalled,
                                                            onOpen = { openRemoteSkill(topSkill) },
                                                            modifier = tileMod
                                                        )
                                                    }
                                                },
                                                right = if (secondaryMcp != null && topSkill != null) {
                                                    { tileMod ->
                                                        val skillInstalled = isSkillListingInstalled(skills, topSkill)
                                                        BentoCompactTile(
                                                            eyebrow = "Popular Skill",
                                                            title = topSkill.name,
                                                            subtitle = topSkill.description.ifBlank { "External skill from ${topSkill.source}" },
                                                            footerMeta = topSkill.sourceProvider,
                                                            iconUrl = topSkill.iconUrl,
                                                            isSkill = true,
                                                            badge = if (topSkill.installs > 0) {
                                                                BentoBadgeSpec("${formatInstallCount(topSkill.installs)}")
                                                            } else {
                                                                BentoBadgeSpec("GitHub")
                                                            },
                                                            actionLabel = if (skillInstalled) "Open" else "View",
                                                            installed = skillInstalled,
                                                            onOpen = { openRemoteSkill(topSkill) },
                                                            modifier = tileMod
                                                        )
                                                    }
                                                } else null
                                            )
                                        }
                                    }

                                    // 3. Utility Bento Row (Installed Hub + Custom Builder)
                                    if (supportsTwoUpPair) {
                                        item(key = "discover_utility_pair") {
                                            BentoTwoColumnPair(
                                                left = { tileMod ->
                                                    BentoInstalledSummaryTile(
                                                        activeMcpCount = activeMcpCount,
                                                        activeSkillCount = activeSkillCount,
                                                        totalTools = totalToolsCount,
                                                        issueCount = issueCount,
                                                        onClick = { selectedTab = MarketplaceTab.INSTALLED },
                                                        modifier = tileMod
                                                    )
                                                },
                                                right = { tileMod ->
                                                    BentoCreateUtilityTile(
                                                        onAddMcp = { customSheetInitialMode = CustomCreateMode.MCP },
                                                        onImportSkill = { customSheetInitialMode = CustomCreateMode.IMPORT_SKILL },
                                                        onWriteSkill = { customSheetInitialMode = CustomCreateMode.NEW_SKILL },
                                                        modifier = tileMod
                                                    )
                                                }
                                            )
                                        }
                                    }

                                    discoveryError?.let { message ->
                                        item(key = "discover_error") {
                                            MarketplaceBentoErrorRow(message = message, onRetry = { feedRefreshKey++ })
                                        }
                                    }

                                    // 4. Official MCP Servers Section
                                    val discoverMcps = remoteMcpListings
                                        .filter { it.id != officialSpotlight?.id && it.id != secondaryMcp?.id }
                                        .take(6)
                                    if (discoverMcps.isNotEmpty()) {
                                        item(key = "discover_mcp_header") {
                                            MarketplaceSectionHeader(
                                                title = "Official MCP Servers",
                                                trailingAction = "Browse all",
                                                onTrailingClick = { selectedTab = MarketplaceTab.MCP }
                                            )
                                        }
                                        renderMcpGridSection(
                                            keyPrefix = "disc_mcp",
                                            listings = discoverMcps,
                                            columns = gridColumns,
                                            mcpServers = mcpServers,
                                            ext = ext,
                                            onOpen = ::openRemoteMcp
                                        )
                                    }

                                    // 5. Popular Skills Section
                                    val discoverSkills = remoteSkillListings
                                        .filter { it.id != topSkill?.id }
                                        .take(6)
                                    if (discoverSkills.isNotEmpty()) {
                                        item(key = "discover_skills_header") {
                                            MarketplaceSectionHeader(
                                                title = "Trending Skills",
                                                trailingAction = "Browse all",
                                                onTrailingClick = { selectedTab = MarketplaceTab.SKILLS }
                                            )
                                        }
                                        renderSkillGridSection(
                                            keyPrefix = "disc_skill",
                                            listings = discoverSkills,
                                            columns = gridColumns,
                                            skills = skills,
                                            onOpen = ::openRemoteSkill
                                        )
                                    }
                                } else {
                                    // Unified cross-marketplace Search Mode (predictable uniform grid)
                                    if (cleanQuery.length in 1..2) {
                                        item(key = "discover_short_query_hint") {
                                            AirText(
                                                "Type 3+ characters to include Official MCP Registry search results.",
                                                color = ext.textSecondary,
                                                style = AirCodeType.secondary
                                            )
                                        }
                                    }
                                    if (discoveryLoading) {
                                        item(key = "discover_search_loading") {
                                            MarketplaceBentoLoadingRow("Searching for \"$cleanQuery\"…")
                                        }
                                    }
                                    if (installedMcpServers.isNotEmpty() || installedSkills.isNotEmpty()) {
                                        item(key = "discover_search_installed_header") {
                                            MarketplaceSectionHeader("Installed Matches")
                                        }
                                        renderInstalledMcpGridSection(
                                            keyPrefix = "disc_search_inst_mcp",
                                            servers = installedMcpServers,
                                            columns = gridColumns,
                                            busyIds = busyIds,
                                            onOpenConfig = { inspectingServerId = it },
                                            onInstall = onInstallMcp,
                                            onToggle = { server, next ->
                                                if (next && server.requiresAuth && !server.hasRequiredAuth()) {
                                                    inspectingServerId = server.id
                                                } else {
                                                    onToggleMcp(server.id, next)
                                                }
                                            }
                                        )
                                        renderInstalledSkillGridSection(
                                            keyPrefix = "disc_search_inst_skill",
                                            skills = installedSkills,
                                            columns = gridColumns,
                                            onInspect = { inspectingSkillId = it },
                                            onInstall = onInstallSkill,
                                            onToggle = onToggleSkill
                                        )
                                    }
                                    if (cleanQuery.length >= 3 && remoteMcpListings.isNotEmpty()) {
                                        item(key = "discover_search_mcp_header") {
                                            MarketplaceSectionHeader("MCP Servers (${remoteMcpListings.size})")
                                        }
                                        renderMcpGridSection(
                                            keyPrefix = "disc_search_mcp",
                                            listings = remoteMcpListings,
                                            columns = gridColumns,
                                            mcpServers = mcpServers,
                                            ext = ext,
                                            onOpen = ::openRemoteMcp
                                        )
                                    }
                                    if (cleanQuery.length >= 2 && remoteSkillListings.isNotEmpty()) {
                                        item(key = "discover_search_skills_header") {
                                            MarketplaceSectionHeader("Skills (${remoteSkillListings.size})")
                                        }
                                        renderSkillGridSection(
                                            keyPrefix = "disc_search_skill",
                                            listings = remoteSkillListings,
                                            columns = gridColumns,
                                            skills = skills,
                                            onOpen = ::openRemoteSkill
                                        )
                                    }
                                    if (!discoveryLoading &&
                                        installedMcpServers.isEmpty() &&
                                        installedSkills.isEmpty() &&
                                        remoteMcpListings.isEmpty() &&
                                        remoteSkillListings.isEmpty()
                                    ) {
                                        item(key = "discover_search_empty") {
                                            MarketplaceBentoEmptyInline(
                                                message = "No matching MCP servers or skills found for \"$cleanQuery\".",
                                                actionLabel = "Clear search",
                                                onAction = { searchQuery = "" }
                                            )
                                        }
                                    }
                                }
                            }

                            MarketplaceTab.MCP -> {
                                item(key = "mcp_filter_chips") {
                                    BentoFilterChipRow(
                                        chips = McpFeedFilter.entries.map { it.label to (it == mcpFeedFilter) },
                                        onSelect = { idx -> mcpFeedFilter = McpFeedFilter.entries[idx] }
                                    )
                                }
                                val isSearchingMcp = searchQuery.trim().length >= 3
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
                                    val scopeTag = if (mcpOfficialOnly) "Verified Official MCPs" else "Official MCP Registry"
                                    val label = when {
                                        mcpOfficialOnly -> "Verified Official Integrations"
                                        discoveryLoading && isSearchingMcp -> "Searching $scopeTag…"
                                        isSearchingMcp && activeMcpQuery == searchQuery.trim() && discoveryError == null ->
                                            "${filteredRemoteMcp.size} ${if (filteredRemoteMcp.size == 1) "result" else "results"} in $scopeTag"
                                        isSearchingMcp -> "Search results in $scopeTag"
                                        else -> "MCP Registry"
                                    }
                                    MarketplaceSectionHeader(label)
                                }
                                if (mcpOfficialOnly) {
                                    val q = searchQuery.trim().lowercase()
                                    val verifiedProviders = OfficialMcpRegistry.providers.filter { provider ->
                                        q.isEmpty() ||
                                            provider.displayName.lowercase().contains(q) ||
                                            provider.description.lowercase().contains(q) ||
                                            provider.category.lowercase().contains(q) ||
                                            provider.officialEndpoint.lowercase().contains(q)
                                    }
                                    if (verifiedProviders.isEmpty()) {
                                        item(key = "official_mcp_empty") {
                                            MarketplaceBentoEmptyInline(
                                                message = "No verified official integration matches \"${searchQuery.trim()}\".",
                                                actionLabel = "Search community",
                                                onAction = { mcpFeedFilter = McpFeedFilter.ALL }
                                            )
                                        }
                                    } else {
                                        items(
                                            count = verifiedProviders.size,
                                            key = { idx -> "official_provider_${verifiedProviders[idx].providerId}" }
                                        ) { idx ->
                                            val provider = verifiedProviders[idx]
                                            val installedServer = mcpServers.firstOrNull { server ->
                                                server.installed && server.url.equals(provider.officialEndpoint, ignoreCase = true)
                                            }
                                            val targetKey = installedServer?.id ?: "official:${provider.providerId}"
                                            val cardOAuthState = oauthStatesByTarget[targetKey]
                                                ?: oauthState.takeIf { state ->
                                                    when (state) {
                                                        is McpOAuthUiState.Discovering -> state.targetKey == targetKey
                                                        is McpOAuthUiState.AwaitingBrowser -> state.targetKey == targetKey
                                                        is McpOAuthUiState.AwaitingDeviceCode -> state.targetKey == targetKey
                                                        is McpOAuthUiState.Exchanging -> state.targetKey == targetKey
                                                        is McpOAuthUiState.Error -> state.targetKey == targetKey
                                                        McpOAuthUiState.Idle -> false
                                                    }
                                                }
                                                ?: McpOAuthUiState.Idle
                                            OfficialProviderCard(
                                                provider = provider,
                                                installedServer = installedServer,
                                                oauthState = cardOAuthState,
                                                onConnect = { onConnectOfficialProvider(provider) },
                                                onDisconnect = {
                                                    installedServer?.let { onLogoutMcpOAuth(it.id) }
                                                }
                                            )
                                        }
                                    }
                                } else {
                                    if (discoveryLoading && (filteredRemoteMcp.isEmpty() || (isSearchingMcp && activeMcpQuery != searchQuery.trim()))) {
                                        item(key = "remote_mcp_loading") {
                                            MarketplaceBentoLoadingRow(
                                                if (isSearchingMcp) "Searching for \"${searchQuery.trim()}\"…"
                                                else "Loading MCP servers from the Official Registry…"
                                            )
                                        }
                                    }
                                    discoveryError?.let { message ->
                                        item(key = "remote_mcp_error") {
                                            MarketplaceBentoErrorRow(message = message, onRetry = { feedRefreshKey++ })
                                        }
                                    }
                                    renderMcpGridSection(
                                        keyPrefix = "mcp_tab",
                                        listings = filteredRemoteMcp,
                                        columns = gridColumns,
                                        mcpServers = mcpServers,
                                        ext = ext,
                                        onOpen = ::openRemoteMcp
                                    )
                                    if (!discoveryLoading && discoveryError == null && filteredRemoteMcp.isEmpty()) {
                                        item(key = "remote_mcp_empty") {
                                            MarketplaceBentoEmptyInline(
                                                message = when {
                                                    mcpFeedFilter != McpFeedFilter.ALL ->
                                                        "No servers match the \"${mcpFeedFilter.label}\" filter."
                                                    isSearchingMcp ->
                                                        "No compatible remote HTTP/SSE servers found for \"${searchQuery.trim()}\"."
                                                    else -> "No remote MCP servers returned right now."
                                                },
                                                actionLabel = when {
                                                    mcpFeedFilter != McpFeedFilter.ALL -> "Show official"
                                                    else -> "Refresh"
                                                },
                                                onAction = {
                                                    when {
                                                        mcpFeedFilter != McpFeedFilter.ALL ->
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
                                                .padding(vertical = 8.dp),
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
                            }

                            MarketplaceTab.SKILLS -> {
                                item(key = "skills_filter_chips") {
                                    BentoFilterChipRow(
                                        chips = SkillFeedFilter.entries.map { it.label to (it == skillFeedFilter) },
                                        onSelect = { idx -> skillFeedFilter = SkillFeedFilter.entries[idx] }
                                    )
                                }
                                val isSearchingSkills = searchQuery.trim().length >= 2
                                item(key = "remote_skills_header") {
                                    val label = when {
                                        discoveryLoading && isSearchingSkills -> "Searching skills.sh & GitHub…"
                                        isSearchingSkills && activeSkillsQuery == searchQuery.trim() && discoveryError == null ->
                                            "${filteredRemoteSkills.size} ${if (filteredRemoteSkills.size == 1) "result" else "results"} in skills.sh & GitHub"
                                        isSearchingSkills -> "Search results in skills.sh & GitHub"
                                        else -> "Skills Catalog (skills.sh & anthropics/skills)"
                                    }
                                    MarketplaceSectionHeader(label)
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
                                        MarketplaceBentoLoadingRow(
                                            if (isSearchingSkills) "Searching skills.sh and anthropics/skills for \"${searchQuery.trim()}\"…"
                                            else "Loading skills from skills.sh and anthropics/skills…"
                                        )
                                    }
                                }
                                discoveryError?.let { message ->
                                    item(key = "remote_skills_error") {
                                        MarketplaceBentoErrorRow(message = message, onRetry = { feedRefreshKey++ })
                                    }
                                }
                                renderSkillGridSection(
                                    keyPrefix = "skills_tab",
                                    listings = filteredRemoteSkills,
                                    columns = gridColumns,
                                    skills = skills,
                                    onOpen = ::openRemoteSkill
                                )
                                if (!discoveryLoading && discoveryError == null && filteredRemoteSkills.isEmpty()) {
                                    item(key = "remote_skills_empty") {
                                        MarketplaceBentoEmptyInline(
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

                            MarketplaceTab.INSTALLED -> {
                                if (installedMcpServers.isEmpty() && installedSkills.isEmpty()) {
                                    item(key = "installed_empty") {
                                        MarketplaceBentoEmptyState(
                                            title = if (searchQuery.isBlank()) "Nothing installed yet" else "No installed matches",
                                            body = if (searchQuery.isBlank()) {
                                                "Explore official MCP servers and skills in Discover, import a SKILL.md URL, or add a custom server."
                                            } else {
                                                "No installed MCP server or skill matches \"${searchQuery.trim()}\"."
                                            },
                                            actionLabel = if (searchQuery.isBlank()) "Explore Discover" else "Clear filter",
                                            onAction = {
                                                if (searchQuery.isBlank()) selectedTab = MarketplaceTab.DISCOVER
                                                else searchQuery = ""
                                            },
                                            modifier = Modifier.fillParentMaxHeight(0.68f)
                                        )
                                    }
                                } else {
                                    if (supportsTwoUpPair && searchQuery.isBlank()) {
                                        item(key = "installed_overview_pair") {
                                            BentoTwoColumnPair(
                                                left = { tileMod ->
                                                    BentoInstalledSummaryTile(
                                                        activeMcpCount = activeMcpCount,
                                                        activeSkillCount = activeSkillCount,
                                                        totalTools = totalToolsCount,
                                                        issueCount = issueCount,
                                                        onClick = {},
                                                        modifier = tileMod
                                                    )
                                                },
                                                right = { tileMod ->
                                                    BentoCreateUtilityTile(
                                                        onAddMcp = { customSheetInitialMode = CustomCreateMode.MCP },
                                                        onImportSkill = { customSheetInitialMode = CustomCreateMode.IMPORT_SKILL },
                                                        onWriteSkill = { customSheetInitialMode = CustomCreateMode.NEW_SKILL },
                                                        modifier = tileMod
                                                    )
                                                }
                                            )
                                        }
                                    }

                                    if (installedMcpServers.isNotEmpty()) {
                                        item(key = "installed_mcp_header") {
                                            MarketplaceSectionHeader("MCP Servers (${installedMcpServers.size})")
                                        }
                                        renderInstalledMcpGridSection(
                                            keyPrefix = "installed_mcp",
                                            servers = installedMcpServers,
                                            columns = gridColumns,
                                            busyIds = busyIds,
                                            onOpenConfig = { inspectingServerId = it },
                                            onInstall = onInstallMcp,
                                            onToggle = { server, next ->
                                                if (next && server.requiresAuth && !server.hasRequiredAuth()) {
                                                    inspectingServerId = server.id
                                                } else {
                                                    onToggleMcp(server.id, next)
                                                }
                                            }
                                        )
                                    }

                                    if (installedSkills.isNotEmpty()) {
                                        item(key = "installed_skills_header") {
                                            MarketplaceSectionHeader("Agent Skills (${installedSkills.size})")
                                        }
                                        renderInstalledSkillGridSection(
                                            keyPrefix = "installed_skills",
                                            skills = installedSkills,
                                            columns = gridColumns,
                                            onInspect = { inspectingSkillId = it },
                                            onInstall = onInstallSkill,
                                            onToggle = onToggleSkill
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val activeServer = mcpServers.firstOrNull { it.id == inspectingServerId }
    McpServerDetailSheet(
        server = activeServer,
        isBusy = activeServer?.id in busyIds,
        oauthState = oauthState,
        onStartOAuth = onStartOAuthForServer,
        onSubmitOAuthRedirect = onSubmitOAuthRedirect,
        onClearOAuthState = onClearOAuthState,
        onLogoutOAuth = onLogoutMcpOAuth,
        onPreflightOAuth = onPreflightMcpOAuth,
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
        onSubmitOAuthRedirect = onSubmitOAuthRedirect,
        onClearOAuthState = onClearOAuthState,
        onPreflightOAuth = onPreflightMcpOAuth,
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
        onAddCustomMcp = { name, summary, transport, url, command, argsText, authName, authVal, extraHeaders, extraEnv ->
            onAddCustomMcp(name, summary, transport, url, command, argsText, authName, authVal, extraHeaders, extraEnv) {
                customSheetInitialMode = null
            }
        },
        onImportSkillUrl = { url ->
            onImportSkillFromUrl(url) { res ->
                if (res.isSuccess) {
                    selectedTab = MarketplaceTab.INSTALLED
                    customSheetInitialMode = null
                }
            }
        },
        onCreateSkill = { name, summary, body ->
            onSaveCustomSkill(null, name, summary, body) { res ->
                if (res.isSuccess) {
                    selectedTab = MarketplaceTab.INSTALLED
                    customSheetInitialMode = null
                }
            }
        }
    )

    SkillUpdateReviewDialog(
        preview = pendingSkillUpdate,
        onApprove = onApproveSkillUpdate,
        onDecline = onDeclineSkillUpdate
    )
}

private fun isMcpListingInstalled(
    mcpServers: List<McpServerConfig>,
    listing: RemoteMcpListing
): Boolean = mcpServers.any {
    it.installed && (
        it.url.equals(listing.endpoint, ignoreCase = true) ||
            it.id == "mcp-reg-${listing.id.replace(Regex("[^a-zA-Z0-9_-]"), "-").lowercase()}"
        )
}

private fun isSkillListingInstalled(
    skills: List<SkillItemConfig>,
    listing: RemoteSkillListing
): Boolean = skills.any {
    it.installed && (
        it.remoteSkillId == listing.id ||
            (!it.sourceUrl.isNullOrBlank() && it.sourceUrl == listing.pageUrl)
        )
}

private fun buildMcpBadges(
    listing: RemoteMcpListing,
    ext: com.example.ui.theme.AirCodeExtendedColors
): List<BentoBadgeSpec> = buildList {
    if (listing.isFirstPartyOfficial) {
        add(
            BentoBadgeSpec(
                label = "Official",
                tint = ext.accentBlueTint,
                textColor = ext.accentBlue,
                icon = Icons.Outlined.Shield
            )
        )
    }
    add(BentoBadgeSpec(label = listing.transport.label))
    if (listing.requiresAuth) {
        add(BentoBadgeSpec(label = "Auth", icon = Icons.Outlined.Lock))
    } else {
        add(
            BentoBadgeSpec(
                label = "Open",
                tint = ext.statusSuccess.copy(alpha = 0.14f),
                textColor = ext.statusSuccess
            )
        )
    }
}

private fun buildSkillBadges(listing: RemoteSkillListing): List<BentoBadgeSpec> = buildList {
    add(BentoBadgeSpec(label = listing.sourceProvider))
    if (listing.installs > 0) {
        add(BentoBadgeSpec(label = "${formatInstallCount(listing.installs)} installs"))
    }
    if (listing.license.isNotBlank()) {
        add(BentoBadgeSpec(label = listing.license))
    }
}

private fun LazyListScope.renderMcpGridSection(
    keyPrefix: String,
    listings: List<RemoteMcpListing>,
    columns: Int,
    mcpServers: List<McpServerConfig>,
    ext: com.example.ui.theme.AirCodeExtendedColors,
    onOpen: (RemoteMcpListing) -> Unit
) {
    if (columns <= 1) {
        items(listings.size, key = { idx -> "${keyPrefix}_${listings[idx].id}" }) { idx ->
            val listing = listings[idx]
            val installed = isMcpListingInstalled(mcpServers, listing)
            BentoListingCard(
                title = listing.name,
                publisher = listing.publisher.ifBlank { listing.sourceProvider },
                description = listing.description,
                iconUrl = listing.iconUrl,
                isSkill = false,
                badges = buildMcpBadges(listing, ext),
                actionLabel = if (installed) "Installed" else "View",
                installed = installed,
                onOpen = { onOpen(listing) }
            )
        }
    } else {
        val rows = listings.chunked(columns)
        items(rows.size, key = { rowIdx -> "${keyPrefix}_row_$rowIdx" }) { rowIdx ->
            val rowItems = rows[rowIdx]
            BentoTwoColumnPair(
                left = { tileMod ->
                    val listing = rowItems[0]
                    val installed = isMcpListingInstalled(mcpServers, listing)
                    BentoListingCard(
                        title = listing.name,
                        publisher = listing.publisher.ifBlank { listing.sourceProvider },
                        description = listing.description,
                        iconUrl = listing.iconUrl,
                        isSkill = false,
                        badges = buildMcpBadges(listing, ext),
                        actionLabel = if (installed) "Installed" else "View",
                        installed = installed,
                        onOpen = { onOpen(listing) },
                        modifier = tileMod
                    )
                },
                right = if (rowItems.size > 1) {
                    { tileMod ->
                        val listing = rowItems[1]
                        val installed = isMcpListingInstalled(mcpServers, listing)
                        BentoListingCard(
                            title = listing.name,
                            publisher = listing.publisher.ifBlank { listing.sourceProvider },
                            description = listing.description,
                            iconUrl = listing.iconUrl,
                            isSkill = false,
                            badges = buildMcpBadges(listing, ext),
                            actionLabel = if (installed) "Installed" else "View",
                            installed = installed,
                            onOpen = { onOpen(listing) },
                            modifier = tileMod
                        )
                    }
                } else null
            )
        }
    }
}

private fun LazyListScope.renderSkillGridSection(
    keyPrefix: String,
    listings: List<RemoteSkillListing>,
    columns: Int,
    skills: List<SkillItemConfig>,
    onOpen: (RemoteSkillListing) -> Unit
) {
    if (columns <= 1) {
        items(listings.size, key = { idx -> "${keyPrefix}_${listings[idx].id}" }) { idx ->
            val listing = listings[idx]
            val installed = isSkillListingInstalled(skills, listing)
            BentoListingCard(
                title = listing.name,
                publisher = listing.source,
                description = listing.description.ifBlank { "External skill from ${listing.source}." },
                iconUrl = listing.iconUrl,
                isSkill = true,
                badges = buildSkillBadges(listing),
                actionLabel = if (installed) "Installed" else "View",
                installed = installed,
                onOpen = { onOpen(listing) }
            )
        }
    } else {
        val rows = listings.chunked(columns)
        items(rows.size, key = { rowIdx -> "${keyPrefix}_row_$rowIdx" }) { rowIdx ->
            val rowItems = rows[rowIdx]
            BentoTwoColumnPair(
                left = { tileMod ->
                    val listing = rowItems[0]
                    val installed = isSkillListingInstalled(skills, listing)
                    BentoListingCard(
                        title = listing.name,
                        publisher = listing.source,
                        description = listing.description.ifBlank { "External skill from ${listing.source}." },
                        iconUrl = listing.iconUrl,
                        isSkill = true,
                        badges = buildSkillBadges(listing),
                        actionLabel = if (installed) "Installed" else "View",
                        installed = installed,
                        onOpen = { onOpen(listing) },
                        modifier = tileMod
                    )
                },
                right = if (rowItems.size > 1) {
                    { tileMod ->
                        val listing = rowItems[1]
                        val installed = isSkillListingInstalled(skills, listing)
                        BentoListingCard(
                            title = listing.name,
                            publisher = listing.source,
                            description = listing.description.ifBlank { "External skill from ${listing.source}." },
                            iconUrl = listing.iconUrl,
                            isSkill = true,
                            badges = buildSkillBadges(listing),
                            actionLabel = if (installed) "Installed" else "View",
                            installed = installed,
                            onOpen = { onOpen(listing) },
                            modifier = tileMod
                        )
                    }
                } else null
            )
        }
    }
}

private fun LazyListScope.renderInstalledMcpGridSection(
    keyPrefix: String,
    servers: List<McpServerConfig>,
    columns: Int,
    busyIds: Set<String>,
    onOpenConfig: (String) -> Unit,
    onInstall: (String) -> Unit,
    onToggle: (McpServerConfig, Boolean) -> Unit
) {
    if (columns <= 1) {
        items(servers.size, key = { idx -> "${keyPrefix}_${servers[idx].id}" }) { idx ->
            val server = servers[idx]
            InstalledMcpBentoCard(
                server = server,
                isBusy = server.id in busyIds,
                onOpenConfig = { onOpenConfig(server.id) },
                onInstall = { onInstall(server.id) },
                onToggle = { next -> onToggle(server, next) }
            )
        }
    } else {
        val rows = servers.chunked(columns)
        items(rows.size, key = { rowIdx -> "${keyPrefix}_row_$rowIdx" }) { rowIdx ->
            val rowItems = rows[rowIdx]
            BentoTwoColumnPair(
                left = { tileMod ->
                    val server = rowItems[0]
                    InstalledMcpBentoCard(
                        server = server,
                        isBusy = server.id in busyIds,
                        onOpenConfig = { onOpenConfig(server.id) },
                        onInstall = { onInstall(server.id) },
                        onToggle = { next -> onToggle(server, next) },
                        modifier = tileMod
                    )
                },
                right = if (rowItems.size > 1) {
                    { tileMod ->
                        val server = rowItems[1]
                        InstalledMcpBentoCard(
                            server = server,
                            isBusy = server.id in busyIds,
                            onOpenConfig = { onOpenConfig(server.id) },
                            onInstall = { onInstall(server.id) },
                            onToggle = { next -> onToggle(server, next) },
                            modifier = tileMod
                        )
                    }
                } else null
            )
        }
    }
}

private fun LazyListScope.renderInstalledSkillGridSection(
    keyPrefix: String,
    skills: List<SkillItemConfig>,
    columns: Int,
    onInspect: (String) -> Unit,
    onInstall: (String) -> Unit,
    onToggle: (String, Boolean) -> Unit
) {
    if (columns <= 1) {
        items(skills.size, key = { idx -> "${keyPrefix}_${skills[idx].id}" }) { idx ->
            val skill = skills[idx]
            InstalledSkillBentoCard(
                skill = skill,
                onInspect = { onInspect(skill.id) },
                onInstall = { onInstall(skill.id) },
                onToggle = { next -> onToggle(skill.id, next) }
            )
        }
    } else {
        val rows = skills.chunked(columns)
        items(rows.size, key = { rowIdx -> "${keyPrefix}_row_$rowIdx" }) { rowIdx ->
            val rowItems = rows[rowIdx]
            BentoTwoColumnPair(
                left = { tileMod ->
                    val skill = rowItems[0]
                    InstalledSkillBentoCard(
                        skill = skill,
                        onInspect = { onInspect(skill.id) },
                        onInstall = { onInstall(skill.id) },
                        onToggle = { next -> onToggle(skill.id, next) },
                        modifier = tileMod
                    )
                },
                right = if (rowItems.size > 1) {
                    { tileMod ->
                        val skill = rowItems[1]
                        InstalledSkillBentoCard(
                            skill = skill,
                            onInspect = { onInspect(skill.id) },
                            onInstall = { onInstall(skill.id) },
                            onToggle = { next -> onToggle(skill.id, next) },
                            modifier = tileMod
                        )
                    }
                } else null
            )
        }
    }
}
