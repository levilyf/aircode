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
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val blue = Brush.linearGradient(
            colors = listOf(Color(0xFF59A8FF), Color(0xFF1767D2)),
            start = Offset(w * 0.5f, 0f),
            end = Offset(w * 0.5f, h)
        )

        // A solid, open-arch mark. The inner contour is cut out rather than
        // drawn as a thin stroke, so the silhouette remains clear at small sizes.
        val arch = Path().apply {
            moveTo(w * 0.14f, h * 0.88f)
            lineTo(w * 0.34f, h * 0.25f)
            cubicTo(w * 0.39f, h * 0.08f, w * 0.61f, h * 0.08f, w * 0.66f, h * 0.25f)
            lineTo(w * 0.86f, h * 0.88f)
            lineTo(w * 0.68f, h * 0.88f)
            lineTo(w * 0.61f, h * 0.62f)
            cubicTo(w * 0.59f, h * 0.53f, w * 0.41f, h * 0.53f, w * 0.39f, h * 0.62f)
            lineTo(w * 0.32f, h * 0.88f)
            close()
        }
        drawPath(arch, blue)

        val crossbar = Path().apply {
            moveTo(w * 0.31f, h * 0.64f)
            quadraticTo(w * 0.50f, h * 0.55f, w * 0.69f, h * 0.64f)
            lineTo(w * 0.73f, h * 0.76f)
            quadraticTo(w * 0.50f, h * 0.67f, w * 0.27f, h * 0.76f)
            close()
        }
        drawPath(crossbar, blue)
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
