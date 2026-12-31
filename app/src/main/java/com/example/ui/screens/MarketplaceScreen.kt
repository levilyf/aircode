package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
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
import androidx.compose.foundation.layout.wrapContentWidth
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
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.example.marketplace.MarketplaceCategory
import com.example.marketplace.MarketplaceTab
import com.example.marketplace.McpConnectionStatus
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
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.example.marketplace.MarketplaceDiscoveryClient
import com.example.marketplace.RemoteMcpListing
import com.example.marketplace.RemoteSkillListing

private val MarketplaceEase = CubicBezierEasing(0.2f, 0.9f, 0.3f, 1f)

@Composable
fun MarketplaceScreen(
    initialTab: String = MarketplaceTab.MCP.routeValue,
    mcpServers: List<McpServerConfig>,
    skills: List<SkillItemConfig>,
    busyIds: Set<String>,
    onBack: () -> Unit,
    onInstallMcp: (String) -> Unit,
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
    val uriHandler = LocalUriHandler.current

    var selectedTab by rememberSaveable(initialTab) {
        mutableStateOf(
            if (initialTab == MarketplaceTab.SKILLS.routeValue) MarketplaceTab.SKILLS else MarketplaceTab.MCP
        )
    }
    var selectedCategory by rememberSaveable { mutableStateOf(MarketplaceCategory.ALL) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var searchExpanded by rememberSaveable { mutableStateOf(false) }
    var remoteMcpListings by remember { mutableStateOf<List<RemoteMcpListing>>(emptyList()) }
    var remoteSkillListings by remember { mutableStateOf<List<RemoteSkillListing>>(emptyList()) }
    var discoveryLoading by remember { mutableStateOf(false) }
    var discoveryError by remember { mutableStateOf<String?>(null) }
    var installingRemoteSkillId by remember { mutableStateOf<String?>(null) }
    val discoveryClient = remember { MarketplaceDiscoveryClient() }
    val screenScope = rememberCoroutineScope()

    LaunchedEffect(searchQuery, selectedTab) {
        val query = searchQuery.trim()
        remoteMcpListings = emptyList()
        remoteSkillListings = emptyList()
        discoveryError = null
        val minimumLength = if (selectedTab == MarketplaceTab.MCP) 3 else 2
        if (query.length < minimumLength) {
            discoveryLoading = false
        } else {
            delay(350)
            discoveryLoading = true
            val result = if (selectedTab == MarketplaceTab.MCP) {
                discoveryClient.searchMcp(query).map { it to emptyList<RemoteSkillListing>() }
            } else {
                val community = discoveryClient.searchSkills(query)
                val anthropicIndex = discoveryClient.searchSkills(query, owner = "anthropics")
                val anthropicGithub = discoveryClient.searchAnthropicSkills(query)
                if (community.isFailure && anthropicIndex.isFailure && anthropicGithub.isFailure) {
                    Result.failure(community.exceptionOrNull() ?: anthropicIndex.exceptionOrNull() ?: anthropicGithub.exceptionOrNull() ?: IllegalStateException("Skills search failed."))
                } else {
                    val merged = (
                        community.getOrDefault(emptyList()) +
                        anthropicIndex.getOrDefault(emptyList()) +
                        anthropicGithub.getOrDefault(emptyList())
                    ).distinctBy { it.id }
                    Result.success(emptyList<RemoteMcpListing>() to merged)
                }
            }
            result.fold(
                onSuccess = { (servers, foundSkills) ->
                    remoteMcpListings = servers
                    remoteSkillListings = foundSkills
                    discoveryError = null
                },
                onFailure = { error ->
                    discoveryError = error.message ?: "Marketplace discovery failed."
                }
            )
            discoveryLoading = false
        }
    }

    var filterPopup by remember { mutableStateOf(false) }
    var addPopup by remember { mutableStateOf(false) }
    var inspectingServerId by remember { mutableStateOf<String?>(null) }
    var inspectingSkillId by remember { mutableStateOf<String?>(null) }
    var customSheetInitialMode by remember { mutableStateOf<CustomCreateMode?>(null) }

    val filteredServers = remember(mcpServers, selectedCategory, searchQuery) {
        val q = searchQuery.trim()
        mcpServers.filter { server ->
            val catOk = when (selectedCategory) {
                MarketplaceCategory.ALL -> true
                MarketplaceCategory.INSTALLED -> server.installed
                else -> server.category == selectedCategory
            }
            val qOk = q.isEmpty() ||
                server.name.contains(q, ignoreCase = true) ||
                server.summary.contains(q, ignoreCase = true) ||
                server.discoveredTools.any { it.name.contains(q, ignoreCase = true) }
            catOk && qOk
        }
    }

    val filteredSkills = remember(skills, selectedCategory, searchQuery) {
        val q = searchQuery.trim()
        skills.filter { skill ->
            val catOk = when (selectedCategory) {
                MarketplaceCategory.ALL -> true
                MarketplaceCategory.INSTALLED -> skill.installed
                else -> skill.category == selectedCategory
            }
            val qOk = q.isEmpty() ||
                skill.name.contains(q, ignoreCase = true) ||
                skill.summary.contains(q, ignoreCase = true) ||
                skill.tags.any { it.contains(q, ignoreCase = true) }
            catOk && qOk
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

                // Filter circle (just like HomeScreen)
                Box {
                    val filterInteraction = remember { MutableInteractionSource() }
                    val isFiltered = selectedCategory != MarketplaceCategory.ALL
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
                                contentDescription = "Filter category",
                                modifier = Modifier.size(20.dp),
                                colorFilter = ColorFilter.tint(if (isFiltered) ext.accentBlue else ext.text)
                            )
                        }
                    }
                    AirAnchoredPopup(
                        expanded = filterPopup,
                        onDismiss = { filterPopup = false },
                        title = "Category",
                        alignEnd = true,
                        maxHeight = 360.dp
                    ) {
                        MarketplaceCategory.entries.forEach { cat ->
                            AirPopupItem(cat.label, selected = cat == selectedCategory) {
                                selectedCategory = cat
                                filterPopup = false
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
                if (selectedCategory != MarketplaceCategory.ALL) {
                    QuietTabPill(
                        label = selectedCategory.label,
                        selected = true,
                        onClick = { selectedCategory = MarketplaceCategory.ALL }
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
                        val catalogMcp = filteredServers.filterNot { it.installed }

                        if (filteredServers.isEmpty()) {
                            item(key = "mcp_empty") {
                                MarketplaceEmptyColumn(
                                    title = if (searchQuery.isNotBlank()) "No MCP servers found" else "No servers in this category",
                                    body = "Try another filter or add a custom MCP server.",
                                    showReset = searchQuery.isNotBlank() || selectedCategory != MarketplaceCategory.ALL,
                                    onReset = { searchQuery = ""; selectedCategory = MarketplaceCategory.ALL },
                                    modifier = Modifier.fillParentMaxSize()
                                )
                            }
                        } else {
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
                            if (catalogMcp.isNotEmpty()) {
                                item(key = "mcp_section_catalog") {
                                    MarketplaceSectionLabel("Available", Modifier.animateItem(itemFadeIn, itemPlace, itemFadeOut))
                                }
                                items(catalogMcp, key = { it.id }) { server ->
                                    McpServerRow(
                                        server = server,
                                        isBusy = server.id in busyIds,
                                        onOpenConfig = { inspectingServerId = server.id },
                                        onInstall = {
                                            if (server.requiresAuth && !server.hasRequiredAuth()) {
                                                inspectingServerId = server.id
                                            } else {
                                                onInstallMcp(server.id)
                                            }
                                        },
                                        onToggle = { },
                                        modifier = Modifier.animateItem(itemFadeIn, itemPlace, itemFadeOut)
                                    )
                                }
                            }
                        }

                        if (searchQuery.trim().length >= 3) {
                            item(key = "remote_mcp_header") {
                                MarketplaceSectionLabel("Discover from MCP Registry")
                            }
                            item(key = "remote_mcp_glama") {
                                RemoteMarketplaceRow(
                                    title = "Browse Glama directory",
                                    description = "Search Glama's curated server and connector catalog.",
                                    source = "Glama · opens external directory",
                                    actionLabel = "Browse",
                                    onAction = {
                                        uriHandler.openUri("https://glama.ai/mcp/servers?query=" + android.net.Uri.encode(searchQuery.trim()))
                                    }
                                )
                            }
                            if (discoveryLoading) {
                                item(key = "remote_mcp_loading") {
                                    AirText("Searching the official MCP Registry…", color = ext.textSecondary, style = AirCodeType.secondary)
                                }
                            }
                            discoveryError?.let { message ->
                                item(key = "remote_mcp_error") {
                                    AirText(message, color = ext.statusDanger, style = AirCodeType.secondary)
                                }
                            }
                            items(remoteMcpListings, key = { "remote-mcp-${it.id}" }) { listing ->
                                RemoteMarketplaceRow(
                                    title = listing.name,
                                    description = listing.description,
                                    source = "Official MCP Registry · preview",
                                    actionLabel = "Add",
                                    onAction = {
                                        onAddCustomMcp(
                                            listing.name,
                                            listing.description,
                                            listing.transport,
                                            listing.endpoint,
                                            "",
                                            "",
                                            "",
                                            ""
                                        ) { result ->
                                            if (result.isFailure) {
                                                discoveryError = result.exceptionOrNull()?.message ?: "Could not add MCP server."
                                            }
                                        }
                                    }
                                )
                            }
                            if (!discoveryLoading && discoveryError == null && remoteMcpListings.isEmpty()) {
                                item(key = "remote_mcp_empty") {
                                    AirText("No compatible remote HTTP servers found for this search.", color = ext.textSecondary, style = AirCodeType.secondary)
                                }
                            }
                        }
                    } else {
                        val installedSkills = filteredSkills.filter { it.installed }
                        val catalogSkills = filteredSkills.filterNot { it.installed }

                        if (filteredSkills.isEmpty()) {
                            item(key = "skills_empty") {
                                MarketplaceEmptyColumn(
                                    title = if (searchQuery.isNotBlank()) "No skills found" else "No skills in this category",
                                    body = "Reset filters, import a SKILL.md URL, or write your own.",
                                    showReset = searchQuery.isNotBlank() || selectedCategory != MarketplaceCategory.ALL,
                                    onReset = { searchQuery = ""; selectedCategory = MarketplaceCategory.ALL },
                                    modifier = Modifier.fillParentMaxSize()
                                )
                            }
                        } else {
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
                            if (catalogSkills.isNotEmpty()) {
                                item(key = "skills_section_catalog") {
                                    MarketplaceSectionLabel("Available", Modifier.animateItem(itemFadeIn, itemPlace, itemFadeOut))
                                }
                                items(catalogSkills, key = { it.id }) { skill ->
                                    SkillRow(
                                        skill = skill,
                                        onInspect = { inspectingSkillId = skill.id },
                                        onInstall = { onInstallSkill(skill.id) },
                                        onToggle = { },
                                        modifier = Modifier.animateItem(itemFadeIn, itemPlace, itemFadeOut)
                                    )
                                }
                            }
                        }

                        if (searchQuery.trim().length >= 2) {
                            item(key = "remote_skills_header") {
                                MarketplaceSectionLabel("Discover from skills.sh")
                            }
                            if (discoveryLoading) {
                                item(key = "remote_skills_loading") {
                                    AirText("Searching skills.sh…", color = ext.textSecondary, style = AirCodeType.secondary)
                                }
                            }
                            discoveryError?.let { message ->
                                item(key = "remote_skills_error") {
                                    AirText(message, color = ext.statusDanger, style = AirCodeType.secondary)
                                }
                            }
                            items(remoteSkillListings, key = { "remote-skill-${it.id}" }) { listing ->
                                RemoteMarketplaceRow(
                                    title = listing.name,
                                    description = listing.description.ifBlank { "Community skill from ${listing.source}. ${listing.installs} installs." },
                                    source = "${listing.source} · ${listing.installs} installs",
                                    actionLabel = if (installingRemoteSkillId == listing.id) "Installing…" else "Install",
                                    enabled = installingRemoteSkillId == null,
                                    onAction = {
                                        screenScope.launch {
                                            installingRemoteSkillId = listing.id
                                            discoveryClient.fetchSkillMarkdown(listing.id).fold(
                                                onSuccess = { markdown ->
                                                    onSaveCustomSkill(null, listing.name, listing.description, markdown) { result ->
                                                        if (result.isSuccess) {
                                                            result.getOrNull()?.id?.let { onToggleSkill(it, false) }
                                                            selectedTab = MarketplaceTab.SKILLS
                                                        } else {
                                                            discoveryError = result.exceptionOrNull()?.message ?: "Skill installation failed."
                                                        }
                                                        installingRemoteSkillId = null
                                                    }
                                                },
                                                onFailure = { error ->
                                                    discoveryError = error.message ?: "Could not download skill."
                                                    installingRemoteSkillId = null
                                                }
                                            )
                                        }
                                    }
                                )
                            }
                            if (!discoveryLoading && discoveryError == null && remoteSkillListings.isEmpty()) {
                                item(key = "remote_skills_empty") {
                                    AirText("No community skills found for this search.", color = ext.textSecondary, style = AirCodeType.secondary)
                                }
                            }
                        }
                    }
                }
            }

            // Bottom action bar matching HomeScreen's HomeBottomActionBar
            MarketplaceBottomBar(
                searchExpanded = searchExpanded,
                query = searchQuery,
                addLabel = if (selectedTab == MarketplaceTab.MCP) "Add MCP server" else "Import or write skill",
                onExpandSearch = { searchExpanded = true },
                onCollapseSearch = {
                    searchQuery = ""
                    searchExpanded = false
                },
                onQueryChange = { searchQuery = it },
                onAddCustom = {
                    customSheetInitialMode = if (selectedTab == MarketplaceTab.MCP) CustomCreateMode.MCP else CustomCreateMode.IMPORT_SKILL
                }
            )
        }
    }

    val activeServer = mcpServers.firstOrNull { it.id == inspectingServerId }
    McpServerDetailSheet(
        server = activeServer,
        isBusy = activeServer?.id in busyIds,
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
        onDismiss = { inspectingSkillId = null },
        onInstallOrToggle = { id, enable ->
            val target = skills.firstOrNull { it.id == id }
            if (target?.installed == true) onToggleSkill(id, enable) else onInstallSkill(id)
        },
        onSaveEdit = { id, name, summary, body ->
            onSaveCustomSkill(id, name, summary, body) { }
        },
        onUninstall = onUninstallSkill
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
private fun RemoteMarketplaceRow(
    title: String,
    description: String,
    source: String,
    actionLabel: String,
    enabled: Boolean = true,
    onAction: () -> Unit
) {
    val ext = LocalAirCodeColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(ext.surface)
            .border(1.dp, ext.hairlineBorder, RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            AirText(title, color = ext.textPrimary, style = AirCodeType.body.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (description.isNotBlank()) {
                AirText(description, color = ext.textSecondary, style = AirCodeType.secondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            AirText(source, color = ext.textSecondary, style = AirCodeType.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        AirButton(
            label = actionLabel,
            onClick = onAction,
            enabled = enabled,
            modifier = Modifier.widthIn(min = 76.dp)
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
            .heightIn(min = 64.dp)
            .clip(RoundedCornerShape(AirCodeCorners.small))
            .clickable(role = Role.Button, onClick = onOpenConfig)
            .padding(horizontal = 4.dp, vertical = 10.dp)
            .testTag("mcp_card_${server.slug}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            painter = rememberVectorPainter(Icons.Outlined.Hub),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            colorFilter = ColorFilter.tint(if (server.enabled) ext.accentBlue else ext.textSecondary)
        )
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            AirText(
                server.name,
                color = ext.textPrimary,
                style = AirCodeType.rowTitle,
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
                isBusy -> "Connecting…"
                server.lastStatus == McpConnectionStatus.CONNECTED ->
                    "${server.transport.label} · ${server.discoveredTools.size} tools"
                server.lastStatus == McpConnectionStatus.ERROR ->
                    server.lastError ?: "Connection failed"
                server.requiresAuth && !server.hasRequiredAuth() ->
                    "${server.category.label} · Key required"
                else -> "${server.category.label} · ${server.transport.label}"
            }
            val metaColor = when {
                server.lastStatus == McpConnectionStatus.ERROR -> ext.statusDanger
                server.lastStatus == McpConnectionStatus.CONNECTED && server.enabled -> ext.statusSuccess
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
            .heightIn(min = 64.dp)
            .clip(RoundedCornerShape(AirCodeCorners.small))
            .clickable(role = Role.Button, onClick = onInspect)
            .padding(horizontal = 4.dp, vertical = 10.dp)
            .testTag("skill_card_${skill.slug}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            painter = rememberVectorPainter(Icons.Outlined.Extension),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            colorFilter = ColorFilter.tint(if (skill.enabled) ext.accentBlue else ext.textSecondary)
        )
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            AirText(
                skill.name,
                color = ext.textPrimary,
                style = AirCodeType.rowTitle,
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
            AirText(
                "${skill.category.label} · ${skill.slug}/SKILL.md",
                color = ext.textSecondary,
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
    searchExpanded: Boolean,
    query: String,
    addLabel: String,
    onExpandSearch: () -> Unit,
    onCollapseSearch: () -> Unit,
    onQueryChange: (String) -> Unit,
    onAddCustom: () -> Unit
) {
    val ext = LocalAirCodeColors.current
    val reducedMotion = rememberReducedMotion()
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    var focusOnExpand by remember { mutableStateOf(false) }
    var showInputContent by remember { mutableStateOf(searchExpanded) }
    if (searchExpanded && !showInputContent) showInputContent = true
    val progress = remember { Animatable(if (searchExpanded) 1f else 0f) }

    val addPainter = rememberVectorPainter(Icons.Outlined.Add)
    val searchPainter = rememberVectorPainter(Icons.Outlined.Search)
    val closePainter = rememberVectorPainter(Icons.Outlined.Close)
    val motionEasing = remember { CubicBezierEasing(0.2f, 0.9f, 0.3f, 1f) }

    BackHandler(enabled = searchExpanded) {
        focusOnExpand = false
        focusManager.clearFocus()
        keyboardController?.hide()
        onCollapseSearch()
    }

    LaunchedEffect(searchExpanded, reducedMotion) {
        if (searchExpanded) {
            showInputContent = true
            if (reducedMotion) progress.snapTo(1f)
            else progress.animateTo(1f, tween(220, easing = motionEasing))
            if (focusOnExpand) {
                focusOnExpand = false
                focusRequester.requestFocus()
                keyboardController?.show()
            }
        } else {
            focusOnExpand = false
            focusManager.clearFocus()
            keyboardController?.hide()
            if (reducedMotion) progress.snapTo(0f)
            else progress.animateTo(0f, tween(190, easing = motionEasing))
            showInputContent = false
        }
    }

    val barHeight = 52.dp
    val restGap = 8.dp
    val fillColor = ext.fill
    val surfaceColor = ext.surface
    val borderColor = ext.border
    val addInteraction = remember { MutableInteractionSource() }
    val searchInteraction = remember { MutableInteractionSource() }

    Layout(
        modifier = Modifier.fillMaxWidth().height(barHeight),
        content = {
            Box(
                modifier = Modifier
                    .airPressScale(addInteraction, pressedScale = 0.97f, enabled = !searchExpanded)
                    .clip(CircleShape)
                    .background(surfaceColor)
                    .border(1.dp, borderColor, CircleShape)
                    .clickable(
                        interactionSource = addInteraction,
                        indication = LocalIndication.current,
                        enabled = !searchExpanded,
                        role = Role.Button,
                        onClick = onAddCustom
                    ),
                contentAlignment = Alignment.CenterStart
            ) {
                Row(
                    modifier = Modifier
                        .wrapContentWidth(align = Alignment.Start, unbounded = true)
                        .padding(horizontal = 16.dp)
                        .graphicsLayer {
                            val p = progress.value
                            alpha = (1f - p * 2.2f).coerceIn(0f, 1f)
                            translationX = -14.dp.toPx() * p
                        },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(painter = addPainter, contentDescription = null, modifier = Modifier.size(20.dp), colorFilter = ColorFilter.tint(ext.textSecondary))
                    Spacer(Modifier.width(12.dp))
                    AirText(addLabel, color = ext.textSecondary, maxLines = 1)
                }
            }

            Box(
                modifier = Modifier
                    .airPressScale(searchInteraction, pressedScale = 0.93f, enabled = !searchExpanded)
                    .clip(CircleShape)
                    .drawBehind {
                        val p = progress.value
                        val radius = size.height / 2f
                        drawRoundRect(color = lerp(fillColor, surfaceColor, p), cornerRadius = CornerRadius(radius, radius))
                        if (p > 0.005f) {
                            val strokePx = 1.dp.toPx()
                            drawRoundRect(
                                color = lerp(Color.Transparent, borderColor, p),
                                topLeft = Offset(strokePx / 2f, strokePx / 2f),
                                size = Size(size.width - strokePx, size.height - strokePx),
                                cornerRadius = CornerRadius(radius, radius),
                                style = Stroke(width = strokePx)
                            )
                        }
                    }
                    .then(
                        if (!searchExpanded) {
                            Modifier.clickable(
                                interactionSource = searchInteraction,
                                indication = LocalIndication.current,
                                role = Role.Button
                            ) {
                                focusOnExpand = true
                                onExpandSearch()
                            }
                        } else Modifier
                    )
            ) {
                Box(
                    modifier = Modifier.align(Alignment.CenterStart).padding(start = 16.dp).size(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = searchPainter,
                        contentDescription = if (searchExpanded) null else "Search marketplace",
                        modifier = Modifier.size(20.dp),
                        colorFilter = ColorFilter.tint(ext.text)
                    )
                }

                if (showInputContent) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .fillMaxWidth()
                            .padding(start = 46.dp, end = 50.dp)
                            .graphicsLayer { alpha = ((progress.value - 0.2f) / 0.8f).coerceIn(0f, 1f) },
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (query.isEmpty()) {
                            AirText("Search servers, tools, or skills", color = ext.textSecondary, style = AirCodeType.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = onQueryChange,
                            enabled = searchExpanded,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = {
                                focusManager.clearFocus()
                                keyboardController?.hide()
                            }),
                            cursorBrush = SolidColor(ext.accentBlue),
                            textStyle = AirCodeType.body.copy(color = ext.textPrimary),
                            modifier = Modifier.fillMaxWidth().focusRequester(focusRequester).testTag("marketplace_search_input")
                        )
                    }

                    AirIconButton(
                        contentDescription = if (query.isNotEmpty()) "Clear search" else "Close search",
                        enabled = searchExpanded,
                        onClick = {
                            if (query.isNotEmpty()) onQueryChange("") else onCollapseSearch()
                        },
                        modifier = Modifier.align(Alignment.CenterEnd).padding(end = 2.dp)
                            .graphicsLayer { alpha = ((progress.value - 0.3f) / 0.7f).coerceIn(0f, 1f) }
                    ) {
                        Image(painter = closePainter, contentDescription = null, modifier = Modifier.size(18.dp), colorFilter = ColorFilter.tint(ext.textSecondary))
                    }
                }
            }
        }
    ) { measurables, constraints ->
        val p = progress.value
        val barHeightPx = barHeight.roundToPx().coerceAtMost(constraints.maxHeight)
        val totalWidthPx = constraints.maxWidth
        val restGapPx = restGap.roundToPx()
        val currentGapPx = (restGapPx * (1f - p)).roundToInt()
        val collapsedWidthPx = barHeightPx.coerceAtMost(totalWidthPx)
        val searchWidthPx = (collapsedWidthPx + (totalWidthPx - collapsedWidthPx) * p).roundToInt().coerceIn(collapsedWidthPx, totalWidthPx)
        val addWidthPx = (totalWidthPx - searchWidthPx - currentGapPx).coerceAtLeast(0)

        val addPlaceable = if (addWidthPx > 2) measurables[0].measure(Constraints.fixed(addWidthPx, barHeightPx)) else null
        val searchPlaceable = measurables[1].measure(Constraints.fixed(searchWidthPx, barHeightPx))

        layout(totalWidthPx, barHeightPx) {
            addPlaceable?.placeRelative(0, 0)
            searchPlaceable.placeRelative(totalWidthPx - searchWidthPx, 0)
        }
    }
}
