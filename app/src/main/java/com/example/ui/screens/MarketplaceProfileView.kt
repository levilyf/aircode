package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.marketplace.McpToolInfo
import com.example.ui.components.AirAnchoredPopup
import com.example.ui.components.AirDivider
import com.example.ui.components.AirIconButton
import com.example.ui.components.AirLoadingIndicator
import com.example.ui.components.AirPopupHost
import com.example.ui.components.AirText
import com.example.ui.components.airPressScale
import com.example.ui.components.rememberReducedMotion
import com.example.ui.theme.AirCodeType
import com.example.ui.theme.CodeFontFamily
import com.example.ui.theme.LocalAirCodeColors
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

private val ProfileMotionEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
private val SchemaJson = Json { ignoreUnknownKeys = true }

internal data class ProfileLink(val label: String, val url: String, val icon: ImageVector)

internal fun buildProfileLinks(docsUrl: String, repoUrl: String): List<ProfileLink> {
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

internal fun copyTextToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
}

/**
 * Full-screen slide-in profile container aligned with Air Code's quiet native aesthetic.
 * Hosts its own [AirPopupHost] so anchored overflow menus render above the dialog window.
 */
@Composable
internal fun MarketplaceProfileDialog(
    visible: Boolean,
    title: String,
    showTopTitle: Boolean,
    onDismiss: () -> Unit,
    isBusy: Boolean = false,
    overflowExpanded: Boolean = false,
    onOverflowToggle: ((Boolean) -> Unit)? = null,
    overflowContent: (@Composable () -> Unit)? = null,
    overlayContent: @Composable () -> Unit = {},
    bottomBar: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LocalAirCodeColors.current
    val reducedMotion = rememberReducedMotion()

    if (!visible) return

    Dialog(
        onDismissRequest = {
            if (overflowExpanded && onOverflowToggle != null) {
                onOverflowToggle(false)
            } else {
                onDismiss()
            }
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        AirPopupHost {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.canvas)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .imePadding()
                ) {
                    // Minimal top bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AirIconButton(contentDescription = "Back", onClick = onDismiss) {
                            Image(
                                painter = rememberVectorPainter(Icons.AutoMirrored.Outlined.ArrowBack),
                                contentDescription = null,
                                modifier = Modifier.size(22.dp),
                                colorFilter = ColorFilter.tint(colors.textPrimary)
                            )
                        }
                        val titleAlpha = if (showTopTitle) 1f else 0f
                        AirText(
                            text = title,
                            style = AirCodeType.rowTitle.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 6.dp)
                                .alpha(titleAlpha)
                        )
                        if (isBusy) {
                            Box(
                                modifier = Modifier.size(48.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                AirLoadingIndicator(color = colors.accentBlue, size = 18.dp, strokeWidth = 2.dp)
                            }
                        }
                        if (onOverflowToggle != null && overflowContent != null) {
                            Box {
                                AirIconButton(
                                    contentDescription = "More actions",
                                    onClick = { onOverflowToggle(!overflowExpanded) }
                                ) {
                                    Image(
                                        painter = rememberVectorPainter(Icons.Outlined.MoreHoriz),
                                        contentDescription = null,
                                        modifier = Modifier.size(22.dp),
                                        colorFilter = ColorFilter.tint(colors.textPrimary)
                                    )
                                }
                                AirAnchoredPopup(
                                    expanded = overflowExpanded,
                                    onDismiss = { onOverflowToggle(false) },
                                    title = "Actions",
                                    alignEnd = true,
                                    width = 216.dp
                                ) {
                                    overflowContent()
                                }
                            }
                        }
                    }

                    if (showTopTitle) {
                        AirDivider()
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .widthIn(max = 680.dp)
                            .align(Alignment.CenterHorizontally),
                        content = content
                    )

                    if (bottomBar != null) {
                        AirDivider()
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(colors.canvas)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = 680.dp)
                                    .align(Alignment.Center)
                                    .padding(horizontal = 20.dp, vertical = 12.dp)
                            ) {
                                bottomBar()
                            }
                        }
                    }
                }

                // In-dialog focused confirmation/setup sheet overlay
                overlayContent()
            }
        }
    }
}

/**
 * Centered App-Store-style hero block: crisp icon, title, tappable publisher, single flat
 * dot-separated metadata row, subtle status cue, and one primary CTA button.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProfileHeroSection(
    title: String,
    iconUrl: String,
    isSkill: Boolean,
    publisher: String,
    onPublisherClick: (() -> Unit)? = null,
    metadataItems: List<String> = emptyList(),
    statusLabel: String? = null,
    statusColor: Color? = null,
    primaryAction: (@Composable () -> Unit)? = null
) {
    val colors = LocalAirCodeColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .padding(top = 6.dp, bottom = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        MarketplaceAvatar(
            title = title,
            iconUrl = iconUrl,
            isSkill = isSkill,
            size = 76.dp,
            cornerRadius = 20.dp
        )
        Spacer(Modifier.height(14.dp))
        AirText(
            text = title,
            style = AirCodeType.title.copy(fontSize = 22.sp, lineHeight = 27.sp, fontWeight = FontWeight.SemiBold),
            color = colors.textPrimary,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (publisher.isNotBlank()) {
            Spacer(Modifier.height(3.dp))
            val pubModifier = if (onPublisherClick != null) {
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button, onClick = onPublisherClick)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            } else {
                Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
            }
            Row(
                modifier = pubModifier,
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                AirText(
                    text = publisher,
                    style = AirCodeType.secondary.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium),
                    color = if (onPublisherClick != null) colors.accentBlue else colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        val cleanMeta = metadataItems.map { it.trim() }.filter { it.isNotEmpty() }
        if (cleanMeta.isNotEmpty() || !statusLabel.isNullOrBlank()) {
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (!statusLabel.isNullOrBlank()) {
                    BasicText(
                        text = statusLabel,
                        style = TextStyle(
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = statusColor ?: colors.textPrimary
                        ),
                        maxLines = 1
                    )
                }
                cleanMeta.forEach { item ->
                    BasicText(
                        text = item,
                        style = TextStyle(
                            fontSize = 12.5.sp,
                            color = colors.textSecondary,
                            textAlign = TextAlign.Center
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        if (primaryAction != null) {
            Spacer(Modifier.height(16.dp))
            primaryAction()
        }
    }
}

/**
 * Clean underline segmented tab bar on a single hairline divider.
 */
@Composable
internal fun ProfileUnderlineTabs(
    tabs: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit
) {
    val colors = LocalAirCodeColors.current
    val reducedMotion = rememberReducedMotion()
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
        ) {
            tabs.forEachIndexed { idx, label ->
                val selected = idx == selectedIndex
                val textColor by animateColorAsState(
                    targetValue = if (selected) colors.textPrimary else colors.textSecondary,
                    animationSpec = if (reducedMotion) snap() else tween(160),
                    label = "profile-tab-text"
                )
                val barColor by animateColorAsState(
                    targetValue = if (selected) colors.accentBlue else Color.Transparent,
                    animationSpec = if (reducedMotion) snap() else tween(180),
                    label = "profile-tab-bar"
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = LocalIndication.current,
                            role = Role.Tab,
                            onClick = { onSelect(idx) }
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom
                ) {
                    BasicText(
                        text = label,
                        style = TextStyle(
                            fontSize = 14.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = textColor,
                            textAlign = TextAlign.Center
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(vertical = 12.dp, horizontal = 4.dp)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.65f)
                            .height(2.dp)
                            .clip(CircleShape)
                            .background(barColor)
                    )
                }
            }
        }
        AirDivider()
    }
}

@Composable
internal fun ProfileSectionHeading(label: String, modifier: Modifier = Modifier) {
    val colors = LocalAirCodeColors.current
    BasicText(
        text = label.uppercase(),
        style = TextStyle(
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.6.sp,
            color = colors.textSecondary
        ),
        modifier = modifier
    )
}

/**
 * Hairline-separated flat link rows directly on the open canvas (no nested gray cards).
 */
@Composable
internal fun ProfileFlatLinks(links: List<ProfileLink>, onOpen: (String) -> Unit) {
    val colors = LocalAirCodeColors.current
    Column(modifier = Modifier.fillMaxWidth()) {
        links.forEachIndexed { idx, link ->
            if (idx > 0) AirDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clickable(role = Role.Button) { onOpen(link.url) }
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Image(
                    painter = rememberVectorPainter(link.icon),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    colorFilter = ColorFilter.tint(colors.textSecondary)
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    AirText(
                        link.label,
                        style = AirCodeType.rowTitle.copy(fontSize = 14.5.sp, fontWeight = FontWeight.Medium),
                        color = colors.textPrimary
                    )
                    AirText(
                        link.url.removePrefix("https://").removePrefix("http://"),
                        style = AirCodeType.secondary,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Image(
                    painter = rememberVectorPainter(Icons.AutoMirrored.Outlined.OpenInNew),
                    contentDescription = "Open ${link.label}",
                    modifier = Modifier.size(16.dp),
                    colorFilter = ColorFilter.tint(colors.textSecondary)
                )
            }
        }
    }
}

/**
 * Single copyable monospace row (for endpoints, registry IDs, slugs).
 */
@Composable
internal fun ProfileCopyableRow(
    label: String,
    value: String,
    subtitle: String? = null
) {
    val colors = LocalAirCodeColors.current
    val context = LocalContext.current
    var copied by remember(value) { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1600)
            copied = false
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(role = Role.Button) {
                copyTextToClipboard(context, label, value)
                copied = true
            }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            if (!subtitle.isNullOrBlank()) {
                AirText(subtitle, style = AirCodeType.secondary, color = colors.textSecondary)
            }
            BasicText(
                text = value,
                style = TextStyle(
                    fontFamily = CodeFontFamily,
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp,
                    color = colors.textPrimary
                )
            )
        }
        Image(
            painter = rememberVectorPainter(if (copied) Icons.Outlined.Check else Icons.Outlined.ContentCopy),
            contentDescription = if (copied) "Copied" else "Copy $label",
            modifier = Modifier.size(17.dp),
            colorFilter = ColorFilter.tint(if (copied) colors.statusSuccess else colors.textSecondary)
        )
    }
}

private data class ToolParamSpec(val name: String, val type: String, val required: Boolean, val description: String)

private fun parseToolParams(inputSchemaJson: String): List<ToolParamSpec> {
    if (inputSchemaJson.isBlank()) return emptyList()
    return runCatching {
        val obj = SchemaJson.parseToJsonElement(inputSchemaJson) as? JsonObject ?: return emptyList()
        val requiredSet = (obj["required"] as? JsonArray)
            ?.mapNotNull { it.jsonPrimitive.contentOrNull }
            ?.toSet()
            .orEmpty()
        val props = obj["properties"] as? JsonObject ?: return emptyList()
        props.entries.map { (name, elem) ->
            val p = elem as? JsonObject
            val type = p?.get("type")?.jsonPrimitive?.contentOrNull.orEmpty()
            val desc = p?.get("description")?.jsonPrimitive?.contentOrNull.orEmpty()
            ToolParamSpec(name = name, type = type, required = name in requiredSet, description = desc)
        }
    }.getOrDefault(emptyList())
}

@Composable
internal fun ProfileToolRow(
    serverSlug: String,
    tool: McpToolInfo
) {
    val colors = LocalAirCodeColors.current
    var expanded by remember(serverSlug, tool.name) { mutableStateOf(false) }
    val params = remember(tool.inputSchemaJson) { parseToolParams(tool.inputSchemaJson) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button) { expanded = !expanded }
            .padding(vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                BasicText(
                    text = tool.name,
                    style = TextStyle(
                        fontFamily = CodeFontFamily,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                )
                if (tool.description.isNotBlank()) {
                    AirText(
                        tool.description,
                        style = AirCodeType.secondary.copy(lineHeight = 18.sp),
                        color = colors.textSecondary,
                        maxLines = if (expanded) 12 else 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Image(
                painter = rememberVectorPainter(if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore),
                contentDescription = if (expanded) "Collapse tool details" else "Expand tool details",
                modifier = Modifier.size(18.dp),
                colorFilter = ColorFilter.tint(colors.textSecondary)
            )
        }

        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BasicText(
                    text = "Agent tool: mcp_${serverSlug}_${tool.name}",
                    style = TextStyle(fontFamily = CodeFontFamily, fontSize = 11.5.sp, color = colors.accentBlue)
                )
                if (params.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.subtleSurface)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ProfileSectionHeading("Parameters")
                        params.forEach { param ->
                            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    BasicText(
                                        text = param.name,
                                        style = TextStyle(
                                            fontFamily = CodeFontFamily,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.textPrimary
                                        )
                                    )
                                    if (param.type.isNotBlank()) {
                                        BasicText(
                                            text = param.type,
                                            style = TextStyle(fontFamily = CodeFontFamily, fontSize = 11.sp, color = colors.textSecondary)
                                        )
                                    }
                                    if (param.required) {
                                        BasicText(
                                            text = "required",
                                            style = TextStyle(fontSize = 10.5.sp, fontWeight = FontWeight.Medium, color = colors.statusWarning)
                                        )
                                    }
                                }
                                if (param.description.isNotBlank()) {
                                    AirText(param.description, style = AirCodeType.secondary, color = colors.textSecondary)
                                }
                            }
                        }
                    }
                } else {
                    AirText("No input parameters.", style = AirCodeType.secondary, color = colors.textSecondary)
                }
            }
        }
    }
}

/**
 * Full-bleed calm markdown reader directly on the canvas (no outer gray container box).
 */
@Composable
internal fun OpenSkillMarkdownViewer(markdown: String) {
    val colors = LocalAirCodeColors.current
    var showRaw by remember(markdown) { mutableStateOf(false) }
    val bodyWithoutFrontmatter = remember(markdown) { stripYamlFrontmatter(markdown) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ProfileSectionHeading("SKILL.md", modifier = Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button) { showRaw = !showRaw }
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                AirText(
                    if (showRaw) "Formatted" else "Raw",
                    style = AirCodeType.secondary.copy(fontWeight = FontWeight.Medium),
                    color = colors.accentBlue
                )
            }
        }

        if (showRaw) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.subtleSurface)
                    .padding(14.dp)
            ) {
                BasicText(
                    text = markdown,
                    style = TextStyle(
                        fontFamily = CodeFontFamily,
                        fontSize = 12.sp,
                        lineHeight = 19.sp,
                        color = colors.textPrimary
                    )
                )
            }
        } else {
            val lines = remember(bodyWithoutFrontmatter) { bodyWithoutFrontmatter.lines() }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                var inCodeFence = false
                val fenceBuffer = StringBuilder()

                lines.forEach { rawLine ->
                    if (rawLine.trimStart().startsWith("```")) {
                        if (inCodeFence) {
                            val snippet = fenceBuffer.toString().trimEnd()
                            fenceBuffer.clear()
                            inCodeFence = false
                            if (snippet.isNotEmpty()) {
                                ProfileCodeFence(snippet)
                            }
                        } else {
                            inCodeFence = true
                        }
                    } else if (inCodeFence) {
                        fenceBuffer.append(rawLine).append('\n')
                    } else {
                        val trimmed = rawLine.trimEnd()
                        when {
                            trimmed.isBlank() -> Spacer(Modifier.height(4.dp))
                            trimmed.startsWith("### ") -> AirText(
                                trimmed.removePrefix("### "),
                                style = AirCodeType.rowTitle.copy(fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold),
                                color = colors.textPrimary,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                            trimmed.startsWith("## ") -> AirText(
                                trimmed.removePrefix("## "),
                                style = AirCodeType.rowTitle.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
                                color = colors.textPrimary,
                                modifier = Modifier.padding(top = 10.dp)
                            )
                            trimmed.startsWith("# ") -> AirText(
                                trimmed.removePrefix("# "),
                                style = AirCodeType.title.copy(fontSize = 18.sp, fontWeight = FontWeight.SemiBold),
                                color = colors.textPrimary,
                                modifier = Modifier.padding(top = 8.dp)
                            )
                            trimmed.startsWith("- ") || trimmed.startsWith("* ") -> Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AirText("•", style = AirCodeType.body, color = colors.textSecondary)
                                AirText(
                                    trimmed.drop(2),
                                    style = AirCodeType.body.copy(lineHeight = 22.sp),
                                    color = colors.textPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            else -> AirText(
                                trimmed,
                                style = AirCodeType.body.copy(lineHeight = 22.sp),
                                color = colors.textSecondary
                            )
                        }
                    }
                }

                if (inCodeFence && fenceBuffer.isNotEmpty()) {
                    ProfileCodeFence(fenceBuffer.toString().trimEnd())
                }
            }
        }
    }
}

@Composable
private fun ProfileCodeFence(snippet: String) {
    val colors = LocalAirCodeColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(colors.subtleSurface)
            .border(0.75.dp, colors.hairlineBorder, RoundedCornerShape(10.dp))
            .horizontalScroll(rememberScrollState())
            .padding(12.dp)
    ) {
        BasicText(
            text = snippet,
            style = TextStyle(
                fontFamily = CodeFontFamily,
                fontSize = 12.sp,
                lineHeight = 18.sp,
                color = colors.textPrimary
            )
        )
    }
}

/**
 * Compact inline notice used sparingly (e.g. validation warnings or auth requirement).
 */
@Composable
internal fun ProfileInlineNotice(
    icon: ImageVector,
    tint: Color,
    text: String
) {
    val colors = LocalAirCodeColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(tint.copy(alpha = if (colors.isDark) 0.14f else 0.08f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Image(
            painter = rememberVectorPainter(icon),
            contentDescription = null,
            modifier = Modifier.padding(top = 1.dp).size(16.dp),
            colorFilter = ColorFilter.tint(tint)
        )
        AirText(
            text,
            style = AirCodeType.secondary.copy(lineHeight = 18.sp),
            color = colors.textPrimary,
            modifier = Modifier.weight(1f)
        )
    }
}

/**
 * Focused compact bottom sheet overlay inside [MarketplaceProfileDialog] for trust confirmation
 * and required credentials right when the user taps Add / Install.
 */
@Composable
internal fun ProfileActionSheetOverlay(
    visible: Boolean,
    title: String,
    onDismiss: () -> Unit,
    bottomBar: @Composable () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LocalAirCodeColors.current
    val reducedMotion = rememberReducedMotion()
    BackHandler(enabled = visible, onBack = onDismiss)

    AnimatedVisibility(
        visible = visible,
        enter = if (reducedMotion) fadeIn(snap()) else fadeIn(tween(160)),
        exit = if (reducedMotion) fadeOut(snap()) else fadeOut(tween(130)),
        modifier = Modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.36f))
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
        else fadeIn(tween(160)) + slideInVertically(tween(240, easing = ProfileMotionEasing)) { it / 2 },
        exit = if (reducedMotion) fadeOut(snap())
        else fadeOut(tween(130)) + slideOutVertically(tween(180)) { it / 2 },
        modifier = Modifier.fillMaxSize()
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                    .background(colors.raisedSurface)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 20.dp)
                    .padding(top = 10.dp, bottom = 18.dp)
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(bottom = 14.dp)
                        .size(width = 36.dp, height = 4.dp)
                        .clip(CircleShape)
                        .background(colors.hairlineBorder)
                )
                AirText(
                    title,
                    style = AirCodeType.title.copy(fontSize = 18.sp, fontWeight = FontWeight.SemiBold),
                    color = colors.textPrimary
                )
                Spacer(Modifier.height(14.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    content = content
                )
                Spacer(Modifier.height(16.dp))
                bottomBar()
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
internal fun HeroPrimaryPill(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    busy: Boolean = false,
    quiet: Boolean = false
) {
    val colors = LocalAirCodeColors.current
    val interaction = remember { MutableInteractionSource() }
    val bg = when {
        quiet -> colors.subtleSurface
        else -> colors.accentBlue
    }
    val fg = when {
        quiet -> colors.textPrimary
        else -> colors.onAccent
    }
    Row(
        modifier = modifier
            .airPressScale(interaction, pressedScale = 0.96f, enabled = enabled && !busy)
            .heightIn(min = 48.dp)
            .widthIn(min = 168.dp)
            .clip(CircleShape)
            .background(bg.copy(alpha = bg.alpha * if (enabled) 1f else 0.45f))
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                enabled = enabled && !busy,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (busy) {
            AirLoadingIndicator(color = fg, size = 16.dp, strokeWidth = 2.dp)
            Spacer(Modifier.width(8.dp))
        }
        BasicText(
            text = label,
            style = TextStyle(
                color = fg.copy(alpha = if (enabled) 1f else 0.6f),
                fontSize = 14.5.sp,
                fontWeight = FontWeight.SemiBold
            ),
            maxLines = 1
        )
    }
}
