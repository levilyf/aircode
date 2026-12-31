package com.example.ui.components

import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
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
import kotlin.math.roundToInt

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
fun Modifier.airPressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.96f,
    enabled: Boolean = true
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val reducedMotion = rememberReducedMotion()
    val scale by animateFloatAsState(
        targetValue = if (enabled && pressed) pressedScale else 1f,
        animationSpec = if (reducedMotion) snap() else spring(dampingRatio = 0.72f, stiffness = 900f),
        label = "air-press-scale"
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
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
    private val statusBarTopPx: Int,
    private val preferAbove: Boolean,
    private val onPlacementResolved: (placedAbove: Boolean) -> Unit
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ): IntOffset {
        val rawX = if (alignEnd) anchorBounds.right - popupContentSize.width else anchorBounds.left
        val x = rawX.coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0))
        val usableBottom = (windowSize.height - imeBottomPx).coerceAtLeast(popupContentSize.height + statusBarTopPx)
        val maxY = (usableBottom - popupContentSize.height).coerceAtLeast(statusBarTopPx)
        val above = anchorBounds.top - popupContentSize.height - gapPx
        val below = anchorBounds.bottom + gapPx
        val y = when {
            preferAbove && above >= statusBarTopPx -> above
            preferAbove -> below
            below + popupContentSize.height <= usableBottom -> below
            above >= statusBarTopPx -> above
            (usableBottom - anchorBounds.bottom) >= anchorBounds.top -> below
            else -> above
        }.coerceIn(statusBarTopPx, maxY)
        onPlacementResolved(y < anchorBounds.top)
        return IntOffset(x, y)
    }
}

private class AirPopupHostState {
    val entries = mutableStateMapOf<Any, AirPopupEntry>()
}

private data class AirPopupEntry(
    val key: Any,
    val visibleState: MutableTransitionState<Boolean>,
    val anchorBoundsInRoot: IntRect?,
    val title: String,
    val modifier: Modifier,
    val alignEnd: Boolean,
    val maxHeight: androidx.compose.ui.unit.Dp,
    val width: androidx.compose.ui.unit.Dp,
    val preferAbove: Boolean,
    val showHeader: Boolean,
    val onDismiss: () -> Unit,
    val content: @Composable () -> Unit
)

private val LocalAirPopupHost = staticCompositionLocalOf<AirPopupHostState?> { null }

@Composable
fun AirPopupHost(content: @Composable () -> Unit) {
    val hostState = remember { AirPopupHostState() }
    var hostOffsetInRoot by remember { mutableStateOf(IntOffset.Zero) }

    CompositionLocalProvider(LocalAirPopupHost provides hostState) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { coords ->
                    val pos = coords.positionInRoot()
                    val offset = IntOffset(pos.x.roundToInt(), pos.y.roundToInt())
                    if (hostOffsetInRoot != offset) hostOffsetInRoot = offset
                }
        ) {
            content()
            val activeEntries = hostState.entries.values.toList()
            activeEntries.forEach { entry ->
                key(entry.key) {
                    AirPopupOverlayEntry(
                        entry = entry,
                        hostOffsetInRoot = hostOffsetInRoot
                    )
                }
            }
        }
    }
}

@Composable
private fun AirPopupOverlayEntry(
    entry: AirPopupEntry,
    hostOffsetInRoot: IntOffset
) {
    val colors = LocalAirCodeColors.current
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val screenWidth = configuration.screenWidthDp.dp
    val imeBottomPx = WindowInsets.ime.getBottom(density)
    val statusBarTopPx = WindowInsets.statusBars.getTop(density)
    val imeBottom = with(density) { imeBottomPx.toDp() }
    val usableHeight = (configuration.screenHeightDp.dp - imeBottom - 32.dp).coerceAtLeast(120.dp)
    val popupMaxHeight = minOf(entry.maxHeight, usableHeight * 0.6f)
    val reducedMotion = rememberReducedMotion()
    var placedAbove by remember(entry.key, entry.preferAbove) { mutableStateOf(entry.preferAbove) }

    val transition = rememberTransition(entry.visibleState, label = "air-popup")
    val scale by transition.animateFloat(
        transitionSpec = {
            if (reducedMotion) snap()
            else if (targetState) spring(dampingRatio = 0.82f, stiffness = 620f)
            else tween(110)
        },
        label = "air-popup-scale"
    ) { isShown -> if (isShown) 1f else 0.90f }

    val alpha by transition.animateFloat(
        transitionSpec = {
            if (reducedMotion) snap()
            else if (targetState) tween(140)
            else tween(110)
        },
        label = "air-popup-alpha"
    ) { isShown -> if (isShown) 1f else 0f }

    val slideOffsetPx by transition.animateFloat(
        transitionSpec = {
            if (reducedMotion) snap()
            else if (targetState) tween(160)
            else tween(110)
        },
        label = "air-popup-slide"
    ) { isShown ->
        if (isShown) 0f else with(density) { (if (placedAbove) 10.dp else (-10).dp).toPx() }
    }

    val anchorInHost = entry.anchorBoundsInRoot?.let { b ->
        IntRect(
            left = b.left - hostOffsetInRoot.x,
            top = b.top - hostOffsetInRoot.y,
            right = b.right - hostOffsetInRoot.x,
            bottom = b.bottom - hostOffsetInRoot.y
        )
    }

    if (entry.visibleState.targetState) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(entry.key) {
                    detectTapGestures { entry.onDismiss() }
                }
        )
    }

    if (anchorInHost != null) {
        val pivotX = if (entry.alignEnd) 0.92f else 0.08f
        val pivotY = if (placedAbove) 1f else 0f
        val gapPx = with(density) { 8.dp.roundToPx() }
        val cardInteractionSource = remember { MutableInteractionSource() }

        Layout(
            content = {
                Box(
                    modifier = entry.modifier
                        .semantics { if (entry.title.isNotBlank()) paneTitle = entry.title }
                        .widthIn(min = entry.width, max = minOf(entry.width, screenWidth - 24.dp))
                        .heightIn(max = popupMaxHeight)
                        .graphicsLayer {
                            this.alpha = alpha
                            scaleX = scale
                            scaleY = scale
                            translationY = slideOffsetPx
                            transformOrigin = TransformOrigin(pivotX, pivotY)
                        }
                        .shadow(10.dp, RoundedCornerShape(AirCodeCorners.popup), ambientColor = Color.Black.copy(alpha = 0.12f), spotColor = Color.Black.copy(alpha = 0.10f))
                        .clip(RoundedCornerShape(AirCodeCorners.popup))
                        .background(colors.surface)
                        .border(1.dp, colors.border, RoundedCornerShape(AirCodeCorners.popup))
                        .clickable(interactionSource = cardInteractionSource, indication = null) { }
                        .onGloballyPositioned { coords ->
                            val resolved = coords.positionInRoot().y - hostOffsetInRoot.y < anchorInHost.top
                            if (placedAbove != resolved) placedAbove = resolved
                        }
                        .padding(horizontal = 8.dp, vertical = 8.dp)
                ) {
                    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                        if (entry.showHeader && entry.title.isNotBlank()) {
                            BasicText(
                                text = entry.title.uppercase(),
                                modifier = Modifier.padding(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 6.dp),
                                style = TextStyle(
                                    color = colors.textSecondary,
                                    fontSize = 11.sp,
                                    lineHeight = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.5.sp
                                )
                            )
                        }
                        entry.content()
                    }
                }
            }
        ) { measurables, constraints ->
            val placeable = measurables.first().measure(constraints.copy(minWidth = 0, minHeight = 0))
            val windowSize = IntSize(constraints.maxWidth, constraints.maxHeight)
            val rawX = if (entry.alignEnd) anchorInHost.right - placeable.width else anchorInHost.left
            val x = rawX.coerceIn(0, (windowSize.width - placeable.width).coerceAtLeast(0))
            val usableBottom = (windowSize.height - imeBottomPx).coerceAtLeast(placeable.height + statusBarTopPx)
            val maxY = (usableBottom - placeable.height).coerceAtLeast(statusBarTopPx)
            val above = anchorInHost.top - placeable.height - gapPx
            val below = anchorInHost.bottom + gapPx
            val y = when {
                entry.preferAbove && above >= statusBarTopPx -> above
                entry.preferAbove -> below
                below + placeable.height <= usableBottom -> below
                above >= statusBarTopPx -> above
                (usableBottom - anchorInHost.bottom) >= anchorInHost.top -> below
                else -> above
            }.coerceIn(statusBarTopPx, maxY)
            layout(constraints.maxWidth, constraints.maxHeight) {
                placeable.place(x, y)
            }
        }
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
    showHeader: Boolean = false,
    content: @Composable () -> Unit
) {
    val host = LocalAirPopupHost.current
    val popupKey = remember { Any() }
    val visibleState = remember { MutableTransitionState(false) }
    visibleState.targetState = expanded
    val isShown = visibleState.currentState || visibleState.targetState

    if (host != null) {
        var anchorBoundsInRoot by remember { mutableStateOf<IntRect?>(null) }
        Spacer(
            modifier = Modifier
                .size(0.dp)
                .onGloballyPositioned { coords ->
                    val target = coords.parentLayoutCoordinates ?: coords
                    if (target.isAttached) {
                        val b = target.boundsInRoot()
                        val rect = IntRect(
                            b.left.roundToInt(),
                            b.top.roundToInt(),
                            b.right.roundToInt(),
                            b.bottom.roundToInt()
                        )
                        if (anchorBoundsInRoot != rect) anchorBoundsInRoot = rect
                    }
                }
        )
        BackHandler(enabled = expanded) { onDismiss() }
        SideEffect {
            if (isShown) {
                host.entries[popupKey] = AirPopupEntry(
                    key = popupKey,
                    visibleState = visibleState,
                    anchorBoundsInRoot = anchorBoundsInRoot,
                    title = title,
                    modifier = modifier,
                    alignEnd = alignEnd,
                    maxHeight = maxHeight,
                    width = width,
                    preferAbove = preferAbove,
                    showHeader = showHeader,
                    onDismiss = onDismiss,
                    content = content
                )
            } else {
                host.entries.remove(popupKey)
            }
        }
        DisposableEffect(popupKey) {
            onDispose { host.entries.remove(popupKey) }
        }
        return
    }

    if (!isShown) return

    val colors = LocalAirCodeColors.current
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val screenWidth = configuration.screenWidthDp.dp
    val imeBottomPx = WindowInsets.ime.getBottom(density)
    val statusBarTopPx = WindowInsets.statusBars.getTop(density)
    val imeBottom = with(density) { imeBottomPx.toDp() }
    val usableHeight = (configuration.screenHeightDp.dp - imeBottom - 32.dp).coerceAtLeast(120.dp)
    val popupMaxHeight = minOf(maxHeight, usableHeight * 0.6f)
    val reducedMotion = rememberReducedMotion()
    var placedAbove by remember(preferAbove) { mutableStateOf(preferAbove) }

    val transition = rememberTransition(visibleState, label = "air-popup")
    val scale by transition.animateFloat(
        transitionSpec = {
            if (reducedMotion) snap()
            else if (targetState) spring(dampingRatio = 0.82f, stiffness = 620f)
            else tween(110)
        },
        label = "air-popup-scale"
    ) { shown -> if (shown) 1f else 0.90f }

    val alpha by transition.animateFloat(
        transitionSpec = {
            if (reducedMotion) snap()
            else if (targetState) tween(140)
            else tween(110)
        },
        label = "air-popup-alpha"
    ) { shown -> if (shown) 1f else 0f }

    val slideOffsetPx by transition.animateFloat(
        transitionSpec = {
            if (reducedMotion) snap()
            else if (targetState) tween(160)
            else tween(110)
        },
        label = "air-popup-slide"
    ) { shown ->
        if (shown) 0f else with(density) { (if (placedAbove) 10.dp else (-10).dp).toPx() }
    }

    val pivotX = if (alignEnd) 0.92f else 0.08f
    val pivotY = if (placedAbove) 1f else 0f

    Popup(
        popupPositionProvider = remember(density, alignEnd, imeBottomPx, statusBarTopPx, preferAbove) {
            AirPopupPositionProvider(with(density) { 8.dp.roundToPx() }, alignEnd, imeBottomPx, statusBarTopPx, preferAbove) { resolvedAbove ->
                if (placedAbove != resolvedAbove) placedAbove = resolvedAbove
            }
        },
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = false, dismissOnBackPress = true, dismissOnClickOutside = true)
    ) {
        Box(
            modifier = modifier
                .semantics { if (title.isNotBlank()) paneTitle = title }
                .widthIn(min = width, max = minOf(width, screenWidth - 24.dp))
                .heightIn(max = popupMaxHeight)
                .graphicsLayer {
                    this.alpha = alpha
                    scaleX = scale
                    scaleY = scale
                    translationY = slideOffsetPx
                    transformOrigin = TransformOrigin(pivotX, pivotY)
                }
                .shadow(10.dp, RoundedCornerShape(AirCodeCorners.popup), ambientColor = Color.Black.copy(alpha = 0.12f), spotColor = Color.Black.copy(alpha = 0.10f))
                .clip(RoundedCornerShape(AirCodeCorners.popup))
                .background(colors.surface)
                .border(1.dp, colors.border, RoundedCornerShape(AirCodeCorners.popup))
                .padding(horizontal = 8.dp, vertical = 8.dp)
        ) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                if (showHeader && title.isNotBlank()) {
                    BasicText(
                        text = title.uppercase(),
                        modifier = Modifier.padding(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 6.dp),
                        style = TextStyle(
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.5.sp
                        )
                    )
                }
                content()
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
    iconTint: Color? = null,
    onClick: () -> Unit
) {
    val colors = LocalAirCodeColors.current
    val haptic = LocalHapticFeedback.current
    val reducedMotion = rememberReducedMotion()
    val itemShape = RoundedCornerShape(10.dp)
    val resolvedIconTint = iconTint ?: when {
        destructive -> colors.statusDanger
        selected -> colors.accentBlue
        else -> colors.textSecondary
    }
    Box(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .clip(itemShape)
            .background(if (selected) colors.accentBlueTint else Color.Transparent)
            .then(
                if (selected) Modifier.border(1.dp, colors.accentBlue.copy(alpha = 0.18f), itemShape)
                else Modifier
            )
            .semantics { this.selected = selected }
            .clickable(role = Role.Button) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.CenterStart
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 36.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        if (icon != null) {
            Image(
                painter = rememberVectorPainter(icon),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                colorFilter = ColorFilter.tint(resolvedIconTint)
            )
            androidx.compose.foundation.layout.Spacer(Modifier.size(12.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            BasicText(
                label,
                style = AirCodeType.rowTitle.copy(
                    color = if (destructive) colors.statusDanger else colors.textPrimary,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                )
            )
            if (description != null) BasicText(description, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = AirCodeType.secondary.copy(color = colors.textSecondary))
        }
        AnimatedVisibility(
            visible = selected,
            enter = if (reducedMotion) fadeIn(snap()) else fadeIn(tween(150)) + scaleIn(initialScale = 0.70f, animationSpec = spring(dampingRatio = 0.72f, stiffness = 750f)),
            exit = if (reducedMotion) fadeOut(snap()) else fadeOut(tween(110)) + scaleOut(targetScale = 0.70f, animationSpec = tween(110))
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.foundation.layout.Spacer(Modifier.size(8.dp))
                Image(painter = rememberVectorPainter(Icons.Outlined.Check), contentDescription = "Selected", modifier = Modifier.size(18.dp), colorFilter = ColorFilter.tint(colors.accentBlue))
            }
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
    val interactionSource = remember { MutableInteractionSource() }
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
            .airPressScale(interactionSource, pressedScale = 0.97f, enabled = enabled)
            .defaultMinSize(minWidth = 64.dp, minHeight = 48.dp)
            .clip(shape)
            .background(background.copy(alpha = background.alpha * if (enabled) 1f else 0.42f))
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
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
    val interactionSource = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = modifier
            .airPressScale(interactionSource, pressedScale = 0.92f, enabled = enabled)
            .size(48.dp)
            .semantics { this.contentDescription = contentDescription }
            .clip(shape)
            .background(
                when {
                    selected -> colors.accentBlueTint
                    else -> Color.Transparent
                }
            )
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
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
    val interactionSource = remember { MutableInteractionSource() }
    val shape = CircleShape
    Row(
        modifier = modifier
            .airPressScale(interactionSource, pressedScale = 0.96f)
            .defaultMinSize(minHeight = 48.dp)
            .widthIn(min = 48.dp)
            .clip(shape)
            .background(if (selected) colors.accentBlueTint else colors.subtleSurface)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick
            )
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
