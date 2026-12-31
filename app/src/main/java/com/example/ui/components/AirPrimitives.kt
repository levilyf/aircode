package com.example.ui.components

import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.ui.platform.LocalContext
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
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.selected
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
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    fun readScale(): Boolean = runCatching {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) <= 0f
    }.getOrDefault(false)

    var reduced by remember(context) { mutableStateOf(readScale()) }
    DisposableEffect(context) {
        val resolver = context.contentResolver
        val uri = Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE)
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                reduced = readScale()
            }
        }
        runCatching { resolver.registerContentObserver(uri, false, observer) }
        onDispose { runCatching { resolver.unregisterContentObserver(observer) } }
    }
    return reduced
}

@Composable
fun AirLoadingIndicator(
    modifier: Modifier = Modifier,
    color: Color,
    size: androidx.compose.ui.unit.Dp = 24.dp,
    strokeWidth: androidx.compose.ui.unit.Dp = 2.dp,
    contentDescription: String? = "Loading"
) {
    val reducedMotion = rememberReducedMotion()
    val rotation = if (reducedMotion) {
        0f
    } else {
        val transition = rememberInfiniteTransition(label = "air-loading")
        val animated by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing)),
            label = "air-loading-rotation"
        )
        animated
    }
    val semanticsModifier = if (contentDescription != null) {
        modifier.semantics { this.contentDescription = contentDescription }
    } else {
        modifier
    }
    Canvas(semanticsModifier.size(size).graphicsLayer { rotationZ = rotation }) {
        drawArc(
            color = color,
            startAngle = 35f,
            sweepAngle = 285f,
            useCenter = false,
            style = Stroke(width = strokeWidth.toPx(), cap = StrokeCap.Round)
        )
    }
}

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
    private val imeBottomPx: Int,
    private val preferAbove: Boolean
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
            preferAbove && above >= 0 -> above
            preferAbove -> below
            below + popupContentSize.height <= usableBottom -> below
            above >= 0 -> above
            (usableBottom - anchorBounds.bottom) >= anchorBounds.top -> below
            else -> above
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
    width: androidx.compose.ui.unit.Dp = 220.dp,
    preferAbove: Boolean = false,
    content: @Composable () -> Unit
) {
    if (!expanded) return
    val colors = LocalAirCodeColors.current
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val screenWidth = configuration.screenWidthDp.dp
    val imeBottomPx = WindowInsets.ime.getBottom(density)
    val imeBottom = with(density) { imeBottomPx.toDp() }
    val usableHeight = (configuration.screenHeightDp.dp - imeBottom - 32.dp).coerceAtLeast(120.dp)
    val popupMaxHeight = minOf(maxHeight, usableHeight * 0.6f)
    val reducedMotion = rememberReducedMotion()
    var entered by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(reducedMotion) }
    androidx.compose.runtime.LaunchedEffect(reducedMotion) { entered = true }
    val scale = if (reducedMotion) 1f else {
        val animated by animateFloatAsState(if (entered) 1f else 0.96f, animationSpec = tween(150), label = "air-popup-scale")
        animated
    }
    val alpha = if (reducedMotion) 1f else {
        val animated by animateFloatAsState(if (entered) 1f else 0f, animationSpec = tween(150), label = "air-popup-alpha")
        animated
    }
    Popup(
        popupPositionProvider = androidx.compose.runtime.remember(density, alignEnd, imeBottomPx, preferAbove) {
            AirPopupPositionProvider(with(density) { 8.dp.roundToPx() }, alignEnd, imeBottomPx, preferAbove)
        },
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true, dismissOnBackPress = true, dismissOnClickOutside = true)
    ) {
        Box(
            modifier = modifier
                .semantics { if (title.isNotBlank()) paneTitle = title }
                .widthIn(min = width, max = minOf(width, screenWidth - 24.dp))
                .heightIn(max = popupMaxHeight)
                .graphicsLayer { this.alpha = alpha; scaleX = scale; scaleY = scale }
                .shadow(8.dp, RoundedCornerShape(AirCodeCorners.popup), ambientColor = Color.Black.copy(alpha = 0.10f), spotColor = Color.Black.copy(alpha = 0.08f))
                .clip(RoundedCornerShape(AirCodeCorners.popup))
                .background(colors.surface)
                .border(1.dp, colors.border, RoundedCornerShape(AirCodeCorners.popup))
                .padding(horizontal = 8.dp, vertical = 8.dp)
        ) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) { content() }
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
    iconTint: Color? = null,
    onClick: () -> Unit
) {
    val colors = LocalAirCodeColors.current
    val haptic = LocalHapticFeedback.current
    Box(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .semantics { this.selected = selected }
            .clickable(role = Role.Button) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.CenterStart
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        if (icon != null) {
            Image(
                painter = rememberVectorPainter(icon),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                colorFilter = ColorFilter.tint(iconTint ?: if (destructive) colors.statusDanger else colors.textSecondary)
            )
            androidx.compose.foundation.layout.Spacer(Modifier.size(12.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            BasicText(label, style = AirCodeType.rowTitle.copy(color = if (destructive) colors.statusDanger else colors.textPrimary))
            if (description != null) BasicText(description, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = AirCodeType.secondary.copy(color = colors.textSecondary))
        }
        if (selected) {
            Image(painter = rememberVectorPainter(Icons.Outlined.Check), contentDescription = "Selected", modifier = Modifier.size(18.dp), colorFilter = ColorFilter.tint(colors.accentBlue))
        }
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
        AirButtonStyle.PRIMARY -> colors.onAccent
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
