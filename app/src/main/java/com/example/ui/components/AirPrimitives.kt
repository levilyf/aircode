package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AirCodeCorners
import com.example.ui.theme.AirCodeSpace
import com.example.ui.theme.AirCodeType
import com.example.ui.theme.LocalAirCodeColors

/**
 * Air Code's custom interaction primitives.
 *
 * Built from Compose Foundation rather than Material components so visual
 * behaviour, dimensions and states remain owned by Air Design.
 */


@Composable
fun AirText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    color: Color = Color.Unspecified,
    fontFamily: androidx.compose.ui.text.font.FontFamily? = null,
    fontSize: androidx.compose.ui.unit.TextUnit = androidx.compose.ui.unit.TextUnit.Unspecified,
    fontWeight: FontWeight? = null,
    lineHeight: androidx.compose.ui.unit.TextUnit = androidx.compose.ui.unit.TextUnit.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    overflow: androidx.compose.ui.text.style.TextOverflow = androidx.compose.ui.text.style.TextOverflow.Clip,
    textAlign: androidx.compose.ui.text.style.TextAlign? = null
) {
    val themeColor = LocalAirCodeColors.current.textPrimary
    val resolved = style.copy(
        color = when {
            color != Color.Unspecified -> color
            style.color != Color.Unspecified -> style.color
            else -> themeColor
        },
        fontFamily = fontFamily ?: style.fontFamily,
        fontSize = if (fontSize == androidx.compose.ui.unit.TextUnit.Unspecified) style.fontSize else fontSize,
        fontWeight = fontWeight ?: style.fontWeight,
        lineHeight = if (lineHeight == androidx.compose.ui.unit.TextUnit.Unspecified) style.lineHeight else lineHeight,
        textAlign = textAlign ?: style.textAlign
    )
    BasicText(text = text, modifier = modifier, style = resolved, maxLines = maxLines, overflow = overflow)
}

private class AirPopupPositionProvider(
    private val gapPx: Int,
    private val alignEnd: Boolean,
    private val imeBottomPx: Int
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ): IntOffset {
        val rawX = if (alignEnd) anchorBounds.right - popupContentSize.width else anchorBounds.left
        val x = rawX.coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0))
        val usableBottom = (windowSize.height - imeBottomPx).coerceAtLeast(popupContentSize.height)
        val maxY = (usableBottom - popupContentSize.height).coerceAtLeast(0)
        val above = anchorBounds.top - popupContentSize.height - gapPx
        val below = anchorBounds.bottom + gapPx
        val y = when {
            above >= 0 -> above
            below + popupContentSize.height <= usableBottom -> below
            else -> 0
        }.coerceIn(0, maxY)
        return IntOffset(x, y)
    }
}

@Composable
fun AirAnchoredPopup(
    expanded: Boolean,
    onDismiss: () -> Unit,
    title: String,
    modifier: Modifier = Modifier,
    alignEnd: Boolean = false,
    maxHeight: androidx.compose.ui.unit.Dp = 460.dp,
    content: @Composable () -> Unit
) {
    if (!expanded) return
    val colors = LocalAirCodeColors.current
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val screenWidth = configuration.screenWidthDp.dp
    val imeBottomPx = WindowInsets.ime.getBottom(density)
    val imeBottom = with(density) { imeBottomPx.toDp() }
    val usableHeight = (configuration.screenHeightDp.dp - imeBottom - 48.dp).coerceAtLeast(180.dp)
    val popupMaxHeight = minOf(maxHeight, usableHeight)
    var entered by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(Unit) { entered = true }
    val scale by animateFloatAsState(if (entered) 1f else 0.96f, animationSpec = tween(150), label = "air-popup-scale")
    val alpha by animateFloatAsState(if (entered) 1f else 0f, animationSpec = tween(150), label = "air-popup-alpha")
    Popup(
        popupPositionProvider = androidx.compose.runtime.remember(density, alignEnd, imeBottomPx) {
            AirPopupPositionProvider(with(density) { 8.dp.roundToPx() }, alignEnd, imeBottomPx)
        },
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true, dismissOnBackPress = true, dismissOnClickOutside = true)
    ) {
        Box(
            modifier = modifier
                .widthIn(min = 224.dp, max = (screenWidth - 24.dp).coerceAtLeast(224.dp))
                .heightIn(max = popupMaxHeight)
                .graphicsLayer { this.alpha = alpha; scaleX = scale; scaleY = scale }
                .shadow(16.dp, RoundedCornerShape(20.dp))
                .clip(RoundedCornerShape(20.dp))
                .background(colors.raisedSurface)
                .border(1.dp, colors.hairlineBorder, RoundedCornerShape(20.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Column {
                Box(
                    Modifier.align(Alignment.CenterHorizontally).size(width = 34.dp, height = 4.dp)
                        .clip(CircleShape).background(colors.hairlineBorder)
                )
                BasicText(title, modifier = Modifier.padding(top = 12.dp, bottom = 8.dp), style = TextStyle(color = colors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold))
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) { content() }
            }
        }
    }
}

@Composable
fun AirPopupItem(
    label: String,
    selected: Boolean = false,
    description: String? = null,
    icon: ImageVector? = null,
    destructive: Boolean = false,
    onClick: () -> Unit
) {
    val colors = LocalAirCodeColors.current
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(role = Role.Button) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Image(
                painter = rememberVectorPainter(icon),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                colorFilter = ColorFilter.tint(if (destructive) colors.statusDanger else colors.textSecondary)
            )
            androidx.compose.foundation.layout.Spacer(Modifier.size(10.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            BasicText(label, style = TextStyle(color = if (destructive) colors.statusDanger else colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium))
            if (description != null) BasicText(description, style = TextStyle(color = colors.textSecondary, fontSize = 11.sp, lineHeight = 15.sp))
        }
        if (selected) {
            Image(painter = rememberVectorPainter(Icons.Outlined.Check), contentDescription = "Selected", modifier = Modifier.size(18.dp), colorFilter = ColorFilter.tint(colors.accentBlue))
        }
    }
}

enum class AirButtonStyle {
    PRIMARY,
    QUIET,
    DANGER
}

@Composable
fun AirButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    style: AirButtonStyle = AirButtonStyle.PRIMARY
) {
    val colors = LocalAirCodeColors.current
    val background = when (style) {
        AirButtonStyle.PRIMARY -> colors.accentBlue
        AirButtonStyle.QUIET -> colors.subtleSurface
        AirButtonStyle.DANGER -> colors.statusDanger.copy(alpha = 0.12f)
    }
    val foreground = when (style) {
        AirButtonStyle.PRIMARY -> if (colors.isDark) Color(0xFF08182B) else Color.White
        AirButtonStyle.QUIET -> colors.textPrimary
        AirButtonStyle.DANGER -> colors.statusDanger
    }
    val shape = RoundedCornerShape(AirCodeCorners.card)

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 64.dp, minHeight = 48.dp)
            .clip(shape)
            .background(background.copy(alpha = background.alpha * if (enabled) 1f else 0.42f))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = AirCodeSpace.x4, vertical = AirCodeSpace.x3),
        contentAlignment = Alignment.Center
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = foreground.copy(alpha = if (enabled) 1f else 0.55f),
                fontSize = AirCodeType.body.fontSize,
                lineHeight = AirCodeType.body.lineHeight,
                fontWeight = FontWeight.SemiBold
            )
        )
    }
}

@Composable
fun AirIconButton(
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    selected: Boolean = false,
    content: @Composable () -> Unit
) {
    val colors = LocalAirCodeColors.current
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = modifier
            .size(48.dp)
            .semantics { this.contentDescription = contentDescription }
            .clip(shape)
            .background(
                when {
                    selected -> colors.accentBlueTint
                    else -> Color.Transparent
                }
            )
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .then(
                if (selected) Modifier.border(1.dp, colors.accentBlue.copy(alpha = 0.18f), shape)
                else Modifier
            ),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
fun AirSelectorPill(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    val colors = LocalAirCodeColors.current
    val shape = CircleShape
    Row(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .widthIn(min = 48.dp)
            .clip(shape)
            .background(if (selected) colors.accentBlueTint else colors.subtleSurface)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = AirCodeSpace.x3, vertical = AirCodeSpace.x2),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        leading?.invoke()
        BasicText(
            text = label,
            maxLines = 1,
            style = TextStyle(
                color = if (selected) colors.accentBlue else colors.textPrimary,
                fontSize = 13.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.Medium
            )
        )
        trailing?.invoke()
    }
}

@Composable
fun AirSurface(
    modifier: Modifier = Modifier,
    inset: Boolean = false,
    content: @Composable () -> Unit
) {
    val colors = LocalAirCodeColors.current
    val shape = RoundedCornerShape(AirCodeCorners.sheet)
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (inset) colors.insetSurface else colors.raisedSurface)
            .padding(AirCodeSpace.x4)
    ) {
        content()
    }
}

@Composable
fun AirDivider(modifier: Modifier = Modifier) {
    val colors = LocalAirCodeColors.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(colors.hairlineBorder)
    )
}
