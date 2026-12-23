package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.local.TaskStatus
import com.example.ui.theme.LocalAirCodeColors

/**
 * Custom Canvas Air Code mark (cobalt-to-sky arch A glyph) matching the adaptive app icon.
 */
@Composable
fun AirCodeMark(
    modifier: Modifier = Modifier,
    size: Dp = 28.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val strokeWidth = w * 0.16f

        val arch = Path().apply {
            moveTo(w * 0.20f, h * 0.84f)
            lineTo(w * 0.36f, h * 0.34f)
            cubicTo(w * 0.42f, h * 0.16f, w * 0.58f, h * 0.16f, w * 0.64f, h * 0.34f)
            lineTo(w * 0.80f, h * 0.84f)
        }
        val crossbar = Path().apply {
            moveTo(w * 0.31f, h * 0.62f)
            quadraticTo(w * 0.50f, h * 0.55f, w * 0.69f, h * 0.62f)
        }
        val brush = Brush.linearGradient(
            colors = listOf(Color(0xFF4FA3FF), Color(0xFF1A73E8)),
            start = Offset(w * 0.5f, 0f),
            end = Offset(w * 0.5f, h)
        )
        drawPath(
            path = arch,
            brush = brush,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawPath(
            path = crossbar,
            brush = brush,
            style = Stroke(width = strokeWidth * 0.82f, cap = StrokeCap.Round)
        )
    }
}

@Composable
fun LiquidGlassSurface(
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = RoundedCornerShape(26.dp),
    elevation: Dp = 8.dp,
    content: @Composable () -> Unit
) {
    val ext = LocalAirCodeColors.current
    Surface(
        modifier = modifier.shadow(
            elevation = elevation,
            shape = shape,
            ambientColor = Color.Black.copy(alpha = if (ext.isDark) 0.45f else 0.10f),
            spotColor = Color.Black.copy(alpha = if (ext.isDark) 0.45f else 0.10f)
        ),
        shape = shape,
        color = ext.glassSurface,
        border = BorderStroke(0.75.dp, ext.hairlineBorder.copy(alpha = 0.85f))
    ) {
        content()
    }
}

enum class TopTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    HOME("Home", Icons.Rounded.Home, Icons.Outlined.Home, "nav_home"),
    PROJECTS("Projects", Icons.Rounded.Folder, Icons.Outlined.Folder, "nav_projects"),
    AGENTS("Agents", Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome, "nav_agents"),
    SETTINGS("Settings", Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_settings")
}

@Composable
fun FloatingTabBar(
    selectedTab: TopTab,
    waitingOrRunningCount: Int,
    onSelectTab: (TopTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalAirCodeColors.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        LiquidGlassSurface(
            shape = RoundedCornerShape(28.dp),
            elevation = 10.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TopTab.entries.forEach { tab ->
                    val selected = tab == selectedTab
                    val tint = if (selected) ext.accentBlue else ext.textSecondary
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(if (selected) ext.accentBlueTint.copy(alpha = 0.72f) else Color.Transparent)
                            .clickable(role = Role.Tab) { onSelectTab(tab) }
                            .testTag(tab.testTag),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = tab.label,
                                    tint = tint,
                                    modifier = Modifier.size(21.dp)
                                )
                                if (tab == TopTab.AGENTS && waitingOrRunningCount > 0) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(ext.accentBlue)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = tint,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TaskStatusDot(
    status: TaskStatus,
    hasUnread: Boolean,
    modifier: Modifier = Modifier
) {
    val ext = LocalAirCodeColors.current
    val pulseAlpha = if (status == TaskStatus.RUNNING) {
        val transition = rememberInfiniteTransition(label = "status_pulse")
        val animatedAlpha by transition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(800), RepeatMode.Reverse),
            label = "pulse_alpha"
        )
        animatedAlpha
    } else {
        1f
    }

    Box(
        modifier = modifier.size(16.dp),
        contentAlignment = Alignment.Center
    ) {
        when (status) {
            TaskStatus.RUNNING -> {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(ext.accentBlue.copy(alpha = pulseAlpha))
                )
            }
            TaskStatus.WAITING_APPROVAL -> {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(ext.statusWarning)
                )
            }
            TaskStatus.FAILED -> {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(ext.statusDanger)
                )
            }
            else -> {
                if (hasUnread) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(ext.accentBlue)
                    )
                }
            }
        }

        if (hasUnread && (
                status == TaskStatus.RUNNING ||
                    status == TaskStatus.WAITING_APPROVAL ||
                    status == TaskStatus.FAILED
            )
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(ext.accentBlue)
            )
        }
    }
}

fun formatRelativeTime(timestampMs: Long): String {
    val diffMs = (System.currentTimeMillis() - timestampMs).coerceAtLeast(0L)
    val mins = diffMs / 60_000L
    return when {
        mins < 1L -> "now"
        mins < 60L -> "${mins}m"
        mins < 60L * 24L -> "${mins / 60L}h"
        else -> "${mins / (60L * 24L)}d"
    }
}
