package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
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
import androidx.compose.ui.unit.sp
import com.example.marketplace.McpConnectionStatus
import com.example.marketplace.McpServerConfig
import com.example.marketplace.SkillItemConfig
import com.example.ui.components.AirButton
import com.example.ui.components.AirButtonStyle
import com.example.ui.components.AirCodeMark
import com.example.ui.components.AirIconButton
import com.example.ui.components.AirLoadingIndicator
import com.example.ui.components.AirText
import com.example.ui.components.airPressScale
import com.example.ui.components.rememberReducedMotion
import com.example.ui.theme.AirCodeCorners
import com.example.ui.theme.AirCodeType
import com.example.ui.theme.LocalAirCodeColors

internal val MarketplaceBentoEase = CubicBezierEasing(0.2f, 0.9f, 0.3f, 1f)

internal data class BentoBadgeSpec(
    val label: String,
    val tint: Color? = null,
    val textColor: Color? = null,
    val icon: ImageVector? = null
)

@Composable
internal fun MarketplaceTopSearchBar(
    query: String,
    placeholder: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier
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
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(CircleShape)
            .background(ext.fill)
            .border(1.dp, ext.hairlineBorder, CircleShape)
            .padding(start = 15.dp, end = if (query.isNotEmpty()) 2.dp else 15.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            painter = searchPainter,
            contentDescription = "Search marketplace",
            modifier = Modifier.size(18.dp),
            colorFilter = ColorFilter.tint(ext.textSecondary)
        )
        Spacer(Modifier.width(10.dp))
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

@Composable
internal fun MarketplaceTabPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeCount: Int = 0,
    alertDot: Boolean = false
) {
    val ext = LocalAirCodeColors.current
    val interaction = remember { MutableInteractionSource() }
    val pillBg = if (selected) ext.accentBlueTint else ext.fill
    val pillText = if (selected) ext.accentBlue else ext.text

    Box(
        modifier = modifier
            .airPressScale(interaction, pressedScale = 0.96f)
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.Tab,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(pillBg)
                .border(
                    width = 1.dp,
                    color = if (selected) ext.accentBlue.copy(alpha = 0.28f) else ext.hairlineBorder,
                    shape = CircleShape
                )
                .height(34.dp)
                .padding(horizontal = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (alertDot) {
                Box(
                    Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(ext.statusDanger)
                )
            }
            AirText(
                label,
                style = AirCodeType.secondary.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium),
                color = pillText,
                maxLines = 1
            )
            if (badgeCount > 0) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (selected) ext.accentBlue.copy(alpha = 0.16f) else ext.surface)
                        .padding(horizontal = 6.dp, vertical = 1.dp),
                    contentAlignment = Alignment.Center
                ) {
                    AirText(
                        badgeCount.toString(),
                        style = AirCodeType.secondary.copy(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold),
                        color = if (selected) ext.accentBlue else ext.textSecondary
                    )
                }
            }
        }
    }
}

@Composable
internal fun BentoMicroBadge(
    spec: BentoBadgeSpec,
    modifier: Modifier = Modifier
) {
    val ext = LocalAirCodeColors.current
    val bg = spec.tint ?: ext.fill
    val fg = spec.textColor ?: ext.textSecondary
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (spec.icon != null) {
            Image(
                painter = rememberVectorPainter(spec.icon),
                contentDescription = null,
                modifier = Modifier.size(11.dp),
                colorFilter = ColorFilter.tint(fg)
            )
        }
        AirText(
            text = spec.label,
            style = AirCodeType.secondary.copy(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium),
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun BentoFilterChipRow(
    chips: List<Pair<String, Boolean>>,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalAirCodeColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        chips.forEachIndexed { index, (label, selected) ->
            val interaction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .airPressScale(interaction, pressedScale = 0.96f)
                    .heightIn(min = 48.dp)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = interaction,
                        indication = LocalIndication.current,
                        role = Role.Button,
                        onClick = { onSelect(index) }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (selected) ext.accentBlueTint else ext.surface)
                        .border(
                            1.dp,
                            if (selected) ext.accentBlue.copy(alpha = 0.35f) else ext.hairlineBorder,
                            CircleShape
                        )
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    AirText(
                        text = label,
                        style = AirCodeType.secondary.copy(
                            fontSize = 12.sp,
                            lineHeight = 15.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                        ),
                        color = if (selected) ext.accentBlue else ext.textSecondary,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BentoHeroSpotlightCard(
    eyebrow: String,
    title: String,
    publisher: String,
    description: String,
    iconUrl: String,
    isSkill: Boolean,
    badges: List<BentoBadgeSpec>,
    actionLabel: String,
    installed: Boolean,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalAirCodeColors.current
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(22.dp)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .airPressScale(interaction, pressedScale = 0.985f)
            .clip(shape)
            .background(ext.surface)
            .border(1.dp, ext.hairlineBorder, shape)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onOpen
            )
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MarketplaceAvatar(
                title = title,
                iconUrl = iconUrl,
                isSkill = isSkill,
                size = 50.dp,
                cornerRadius = 14.dp
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                AirText(
                    eyebrow.uppercase(),
                    style = AirCodeType.secondary.copy(fontSize = 10.sp, lineHeight = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp),
                    color = ext.accentBlue,
                    maxLines = 1
                )
                AirText(
                    title,
                    style = AirCodeType.title.copy(fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
                    color = ext.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (publisher.isNotBlank()) {
                    AirText(
                        publisher,
                        style = AirCodeType.secondary,
                        color = ext.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            BentoPillAction(
                label = actionLabel,
                accent = !installed,
                onClick = onOpen
            )
        }

        if (description.isNotBlank()) {
            AirText(
                description,
                style = AirCodeType.body,
                color = ext.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (badges.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                badges.take(4).forEach { badge ->
                    BentoMicroBadge(badge)
                }
            }
        }
    }
}

@Composable
internal fun BentoCompactTile(
    eyebrow: String,
    title: String,
    subtitle: String,
    footerMeta: String,
    iconUrl: String,
    isSkill: Boolean,
    badge: BentoBadgeSpec?,
    actionLabel: String,
    installed: Boolean,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalAirCodeColors.current
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(20.dp)

    Column(
        modifier = modifier
            .airPressScale(interaction, pressedScale = 0.98f)
            .clip(shape)
            .background(ext.surface)
            .border(1.dp, ext.hairlineBorder, shape)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onOpen
            )
            .padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                MarketplaceAvatar(
                    title = title,
                    iconUrl = iconUrl,
                    isSkill = isSkill,
                    size = 40.dp,
                    cornerRadius = 11.dp
                )
                if (badge != null) {
                    BentoMicroBadge(badge)
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                AirText(
                    eyebrow,
                    style = AirCodeType.secondary.copy(fontSize = 10.sp, lineHeight = 13.sp, fontWeight = FontWeight.SemiBold),
                    color = ext.accentBlue,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                AirText(
                    title,
                    style = AirCodeType.rowTitle.copy(fontWeight = FontWeight.SemiBold),
                    color = ext.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                AirText(
                    subtitle,
                    style = AirCodeType.secondary,
                    color = ext.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            AirText(
                footerMeta,
                style = AirCodeType.secondary.copy(fontSize = 11.sp, lineHeight = 14.sp),
                color = ext.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 6.dp)
            )
            BentoMicroPill(
                label = actionLabel,
                accent = !installed
            )
        }
    }
}

@Composable
internal fun BentoInstalledSummaryTile(
    activeMcpCount: Int,
    activeSkillCount: Int,
    totalTools: Int,
    issueCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalAirCodeColors.current
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(20.dp)
    val hasIssues = issueCount > 0
    val borderColor = if (hasIssues) ext.statusDanger.copy(alpha = 0.35f) else ext.hairlineBorder

    Column(
        modifier = modifier
            .airPressScale(interaction, pressedScale = 0.98f)
            .clip(shape)
            .background(if (hasIssues) ext.statusDanger.copy(alpha = 0.06f) else ext.fill)
            .border(1.dp, borderColor, shape)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick
            )
            .padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (hasIssues) ext.statusDanger.copy(alpha = 0.14f) else ext.accentBlueTint),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = rememberVectorPainter(
                        if (hasIssues) Icons.Outlined.WarningAmber else Icons.Outlined.Hub
                    ),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    colorFilter = ColorFilter.tint(if (hasIssues) ext.statusDanger else ext.accentBlue)
                )
            }
            BentoMicroBadge(
                BentoBadgeSpec(
                    label = if (hasIssues) "$issueCount alert" else "Healthy",
                    tint = if (hasIssues) ext.statusDanger.copy(alpha = 0.14f) else ext.statusSuccess.copy(alpha = 0.14f),
                    textColor = if (hasIssues) ext.statusDanger else ext.statusSuccess
                )
            )
        }

        Spacer(Modifier.height(10.dp))

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            AirText(
                "Installed Hub",
                style = AirCodeType.rowTitle.copy(fontWeight = FontWeight.SemiBold),
                color = ext.textPrimary,
                maxLines = 1
            )
            val summary = buildString {
                append("$activeMcpCount MCP · $activeSkillCount skills")
                if (totalTools > 0) append(" · $totalTools tools")
            }
            AirText(
                summary,
                style = AirCodeType.secondary,
                color = ext.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun BentoCreateUtilityTile(
    onAddMcp: () -> Unit,
    onImportSkill: () -> Unit,
    onWriteSkill: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalAirCodeColors.current
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(20.dp)

    Column(
        modifier = modifier
            .airPressScale(interaction, pressedScale = 0.98f)
            .clip(shape)
            .background(ext.fill)
            .border(1.dp, ext.hairlineBorder, shape)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onAddMcp
            )
            .padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(ext.surface)
                    .border(1.dp, ext.hairlineBorder, RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = rememberVectorPainter(Icons.Outlined.Add),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    colorFilter = ColorFilter.tint(ext.textPrimary)
                )
            }
            BentoMicroBadge(
                BentoBadgeSpec(label = "Custom", tint = ext.surface, textColor = ext.textSecondary)
            )
        }

        Spacer(Modifier.height(10.dp))

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            AirText(
                "Build & Import",
                style = AirCodeType.rowTitle.copy(fontWeight = FontWeight.SemiBold),
                color = ext.textPrimary,
                maxLines = 1
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BentoInlineActionChip(icon = Icons.Outlined.Link, label = "URL", onClick = onImportSkill)
                BentoInlineActionChip(icon = Icons.Outlined.Extension, label = "Skill", onClick = onWriteSkill)
            }
        }
    }
}

@Composable
private fun BentoInlineActionChip(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    val ext = LocalAirCodeColors.current
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .airPressScale(interaction, pressedScale = 0.95f)
            .heightIn(min = 48.dp)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(ext.surface)
                .border(1.dp, ext.hairlineBorder, CircleShape)
                .padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Image(
                painter = rememberVectorPainter(icon),
                contentDescription = null,
                modifier = Modifier.size(12.dp),
                colorFilter = ColorFilter.tint(ext.accentBlue)
            )
            AirText(
                label,
                style = AirCodeType.secondary.copy(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium),
                color = ext.textPrimary
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BentoListingCard(
    title: String,
    publisher: String,
    description: String,
    iconUrl: String,
    isSkill: Boolean,
    badges: List<BentoBadgeSpec>,
    actionLabel: String,
    installed: Boolean,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalAirCodeColors.current
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(18.dp)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .airPressScale(interaction, pressedScale = 0.985f)
            .clip(shape)
            .background(ext.surface)
            .border(1.dp, ext.hairlineBorder, shape)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onOpen
            )
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MarketplaceAvatar(
                title = title,
                iconUrl = iconUrl,
                isSkill = isSkill,
                size = 42.dp,
                cornerRadius = 12.dp
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                AirText(
                    title,
                    style = AirCodeType.rowTitle.copy(fontWeight = FontWeight.SemiBold),
                    color = ext.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (publisher.isNotBlank()) {
                    AirText(
                        publisher,
                        style = AirCodeType.secondary,
                        color = ext.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            BentoPillAction(
                label = actionLabel,
                accent = !installed,
                onClick = onOpen
            )
        }

        if (description.isNotBlank()) {
            AirText(
                description,
                style = AirCodeType.secondary,
                color = ext.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (badges.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                badges.take(3).forEach { badge ->
                    BentoMicroBadge(badge)
                }
            }
        }
    }
}

@Composable
internal fun InstalledMcpBentoCard(
    server: McpServerConfig,
    isBusy: Boolean,
    onOpenConfig: () -> Unit,
    onInstall: () -> Unit,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalAirCodeColors.current
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(18.dp)
    val isAlert = server.needsReauth || server.lastStatus == McpConnectionStatus.ERROR
    val borderColor = if (isAlert) ext.statusDanger.copy(alpha = 0.38f) else ext.hairlineBorder

    Column(
        modifier = modifier
            .fillMaxWidth()
            .airPressScale(interaction, pressedScale = 0.99f)
            .clip(shape)
            .background(ext.surface)
            .border(1.dp, borderColor, shape)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onOpenConfig
            )
            .padding(14.dp)
            .testTag("mcp_card_${server.slug}"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MarketplaceAvatar(
                title = server.name,
                iconUrl = server.iconUrl,
                isSkill = false,
                size = 44.dp,
                cornerRadius = 12.dp
            )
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
            }
            when {
                isBusy -> AirLoadingIndicator(color = ext.accentBlue, size = 18.dp, strokeWidth = 2.dp)
                !server.installed -> BentoPillAction(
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
                    MarketplaceAirSwitch(checked = server.enabled, onCheckedChange = onToggle)
                }
            }
        }

        val statusBadge = when {
            isBusy || server.lastStatus == McpConnectionStatus.CONNECTING -> BentoBadgeSpec(
                label = "Connecting…",
                tint = ext.accentBlueTint,
                textColor = ext.accentBlue
            )
            server.needsReauth -> BentoBadgeSpec(
                label = "Sign in again",
                tint = ext.statusDanger.copy(alpha = 0.14f),
                textColor = ext.statusDanger,
                icon = Icons.Outlined.Lock
            )
            server.lastStatus == McpConnectionStatus.ERROR -> BentoBadgeSpec(
                label = server.lastError?.take(42) ?: "Connection failed",
                tint = ext.statusDanger.copy(alpha = 0.14f),
                textColor = ext.statusDanger,
                icon = Icons.Outlined.WarningAmber
            )
            server.lastStatus == McpConnectionStatus.CONNECTED && server.enabled -> BentoBadgeSpec(
                label = "Connected",
                tint = ext.statusSuccess.copy(alpha = 0.14f),
                textColor = ext.statusSuccess,
                icon = Icons.Outlined.Check
            )
            else -> BentoBadgeSpec(
                label = if (server.enabled) "Ready" else "Disabled"
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BentoMicroBadge(statusBadge)
            BentoMicroBadge(BentoBadgeSpec(label = server.transport.label))
            if (server.discoveredTools.isNotEmpty()) {
                BentoMicroBadge(BentoBadgeSpec(label = "${server.discoveredTools.size} tools"))
            }
            server.lastLatencyMs?.let { latency ->
                if (latency > 0) {
                    BentoMicroBadge(BentoBadgeSpec(label = "${latency}ms"))
                }
            }
        }
    }
}

@Composable
internal fun InstalledSkillBentoCard(
    skill: SkillItemConfig,
    onInspect: () -> Unit,
    onInstall: () -> Unit,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalAirCodeColors.current
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(18.dp)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .airPressScale(interaction, pressedScale = 0.99f)
            .clip(shape)
            .background(ext.surface)
            .border(1.dp, ext.hairlineBorder, shape)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onInspect
            )
            .padding(14.dp)
            .testTag("skill_card_${skill.slug}"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MarketplaceAvatar(
                title = skill.name,
                iconUrl = skill.iconUrl,
                isSkill = true,
                size = 44.dp,
                cornerRadius = 12.dp
            )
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
            }
            if (!skill.installed) {
                BentoPillAction(
                    label = "Add",
                    accent = true,
                    onClick = onInstall,
                    modifier = Modifier.testTag("skill_install_${skill.slug}")
                )
            } else {
                MarketplaceAirSwitch(checked = skill.enabled, onCheckedChange = onToggle)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BentoMicroBadge(
                if (skill.installed && skill.enabled) {
                    BentoBadgeSpec(
                        label = "Enabled",
                        tint = ext.statusSuccess.copy(alpha = 0.14f),
                        textColor = ext.statusSuccess,
                        icon = Icons.Outlined.Check
                    )
                } else {
                    BentoBadgeSpec(label = if (skill.installed) "Disabled" else "Not installed")
                }
            )
            val attribution = skill.sourceProvider.ifBlank { skill.author }
            if (attribution.isNotBlank()) {
                BentoMicroBadge(BentoBadgeSpec(label = attribution))
            }
            if (skill.version.isNotBlank()) {
                BentoMicroBadge(BentoBadgeSpec(label = "v${skill.version}"))
            }
        }
    }
}

@Composable
internal fun BentoTwoColumnPair(
    left: @Composable (Modifier) -> Unit,
    right: (@Composable (Modifier) -> Unit)?,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Max),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        left(Modifier.weight(1f).fillMaxHeight())
        if (right != null) {
            right(Modifier.weight(1f).fillMaxHeight())
        } else {
            Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
internal fun BentoPillAction(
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
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        BentoMicroPill(label = label, accent = accent)
    }
}

@Composable
internal fun BentoMicroPill(
    label: String,
    accent: Boolean
) {
    val ext = LocalAirCodeColors.current
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (accent) ext.accentBlueTint else ext.fill)
            .height(30.dp)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        AirText(
            label,
            style = AirCodeType.secondary.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
            color = if (accent) ext.accentBlue else ext.textPrimary,
            maxLines = 1
        )
    }
}

@Composable
internal fun MarketplaceAirSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val ext = LocalAirCodeColors.current
    val reducedMotion = rememberReducedMotion()
    val trackColor by animateColorAsState(
        targetValue = if (checked) ext.accentBlue else ext.subtleSurface,
        animationSpec = if (reducedMotion) snap() else tween(180, easing = MarketplaceBentoEase),
        label = "bento-switch-track"
    )
    val borderColor by animateColorAsState(
        targetValue = if (checked) ext.accentBlue else ext.hairlineBorder,
        animationSpec = if (reducedMotion) snap() else tween(180, easing = MarketplaceBentoEase),
        label = "bento-switch-border"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 20.dp else 0.dp,
        animationSpec = if (reducedMotion) snap() else tween(180, easing = MarketplaceBentoEase),
        label = "bento-switch-thumb"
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
internal fun MarketplaceSectionHeader(
    title: String,
    trailingAction: String? = null,
    onTrailingClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val ext = LocalAirCodeColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        AirText(
            title,
            color = ext.textSecondary,
            style = AirCodeType.sectionLabel
        )
        if (!trailingAction.isNullOrBlank() && onTrailingClick != null) {
            val interaction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = interaction,
                        indication = LocalIndication.current,
                        role = Role.Button,
                        onClick = onTrailingClick
                    )
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                AirText(
                    trailingAction,
                    style = AirCodeType.secondary.copy(fontWeight = FontWeight.Medium),
                    color = ext.accentBlue
                )
            }
        }
    }
}

@Composable
internal fun MarketplaceBentoLoadingRow(label: String) {
    val ext = LocalAirCodeColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(ext.surface)
            .border(1.dp, ext.hairlineBorder, RoundedCornerShape(16.dp))
            .padding(vertical = 20.dp, horizontal = 14.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        AirLoadingIndicator(color = ext.accentBlue, size = 18.dp, strokeWidth = 2.dp)
        Spacer(Modifier.width(10.dp))
        AirText(label, color = ext.textSecondary, style = AirCodeType.secondary)
    }
}

@Composable
internal fun MarketplaceBentoErrorRow(message: String, onRetry: () -> Unit) {
    val ext = LocalAirCodeColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AirCodeCorners.small))
            .background(ext.fill)
            .border(1.dp, ext.hairlineBorder, RoundedCornerShape(AirCodeCorners.small))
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
internal fun MarketplaceBentoEmptyInline(message: String, actionLabel: String, onAction: () -> Unit) {
    val ext = LocalAirCodeColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(ext.surface)
            .border(1.dp, ext.hairlineBorder, RoundedCornerShape(18.dp))
            .padding(vertical = 24.dp, horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        AirText(message, color = ext.textSecondary, style = AirCodeType.secondary, textAlign = TextAlign.Center)
        AirButton(label = actionLabel, style = AirButtonStyle.QUIET, onClick = onAction)
    }
}

@Composable
internal fun MarketplaceBentoEmptyState(
    title: String,
    body: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val ext = LocalAirCodeColors.current
    Column(
        modifier = modifier.padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        AirCodeMark(size = 44.dp)
        Spacer(Modifier.height(18.dp))
        AirText(title, color = ext.textPrimary, style = AirCodeType.heading, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        AirText(body, style = AirCodeType.secondary.copy(color = ext.textSecondary), textAlign = TextAlign.Center)
        if (!actionLabel.isNullOrBlank() && onAction != null) {
            Spacer(Modifier.height(16.dp))
            AirButton(actionLabel, onClick = onAction, style = AirButtonStyle.QUIET)
        }
    }
}
