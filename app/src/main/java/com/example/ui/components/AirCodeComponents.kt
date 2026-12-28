package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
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
    val colors = LocalAirCodeColors.current
    val markColor = if (colors.isDark) Color.White else Color(0xFF111419)
    Canvas(modifier = modifier.size(size)) {
        val sx = this.size.width / 1536f
        val sy = this.size.height / 1536f
        val first = Path().apply {
            moveTo(972f * sx, 493f * sy)
            lineTo(674f * sx, 492f * sy)
            lineTo(637f * sx, 498f * sy)
            lineTo(602f * sx, 515f * sy)
            lineTo(572f * sx, 543f * sy)
            lineTo(362f * sx, 790f * sy)
            lineTo(352f * sx, 809f * sy)
            lineTo(348f * sx, 830f * sy)
            lineTo(350f * sx, 850f * sy)
            lineTo(356f * sx, 865f * sy)
            lineTo(379f * sx, 893f * sy)
            lineTo(477f * sx, 972f * sy)
            lineTo(661f * sx, 748f * sy)
            lineTo(723f * sx, 742f * sy)
            lineTo(749f * sx, 733f * sy)
            lineTo(787f * sx, 710f * sy)
            lineTo(825f * sx, 671f * sy)
            close()
        }
        val second = Path().apply {
            moveTo(1185f * sx, 705f * sy)
            lineTo(1176f * sx, 694f * sy)
            lineTo(1156f * sx, 684f * sy)
            lineTo(1115f * sx, 679f * sy)
            lineTo(948f * sx, 680f * sy)
            lineTo(925f * sx, 684f * sy)
            lineTo(890f * sx, 698f * sy)
            lineTo(847f * sx, 733f * sy)
            lineTo(590f * sx, 1039f * sy)
            lineTo(875f * sx, 1040f * sy)
            lineTo(909f * sx, 1035f * sy)
            lineTo(944f * sx, 1020f * sy)
            lineTo(987f * sx, 981f * sy)
            lineTo(1171f * sx, 763f * sy)
            lineTo(1187f * sx, 730f * sy)
            close()
        }
        drawPath(first, markColor)
        drawPath(second, markColor)
    }
}

@Composable
fun TaskStatusDot(
    status: TaskStatus,
    hasUnread: Boolean,
    modifier: Modifier = Modifier
) {
    val ext = LocalAirCodeColors.current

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
                        .background(ext.accentBlue)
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
