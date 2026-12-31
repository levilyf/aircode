package com.example.ui.components

import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalAirCodeColors
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

internal fun elapsedSecondsText(elapsedMillis: Long): String? =
    if (elapsedMillis < 5_000L) null else "${elapsedMillis / 1_000L}s"

// The small Air activity mark is intentionally cheaper than a full-size illustration.
private const val POINTS = 72

private fun shape(lobes: Int, depth: Float, twist: Float, radius: Float): List<Offset> =
    List(POINTS) { j ->
        val q = j.toFloat() / POINTS * 2f * PI.toFloat()
        val r = radius * (1f - depth + depth * abs(cos(lobes * q / 2f)).pow(1.6f))
        val g = q + twist * r / 20f
        Offset(r * cos(g), r * sin(g))
    }

private val SHAPES = listOf(
    shape(0, 0f, 0f, 8f),
    shape(3, 0.72f, 1.7f, 22f),
    shape(2, 0.8f, 2.4f, 22f),
    shape(3, 0.72f, -1.7f, 22f),
    shape(6, 0.45f, 0.9f, 19f)
)

@Composable
fun AirThinking(
    status: String,
    startedAtMillis: Long,
    modifier: Modifier = Modifier
) {
    val ext = LocalAirCodeColors.current
    val context = LocalContext.current
    val motionReduced = remember(context) {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) <= 0f
        }.getOrDefault(false)
    }
    var elapsedMillis by remember(startedAtMillis) { mutableLongStateOf(0L) }
    LaunchedEffect(startedAtMillis) {
        while (true) {
            elapsedMillis = (System.currentTimeMillis() - startedAtMillis).coerceAtLeast(0L)
            delay(1_000L)
        }
    }
    var frameMillis by remember { mutableLongStateOf(0L) }
    LaunchedEffect(motionReduced) {
        if (!motionReduced) {
            while (true) withFrameMillis { frameMillis = it }
        }
    }
    val t = if (motionReduced) 0f else (frameMillis % 1_000_000L) / 1000f

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Canvas(Modifier.size(18.dp)) {
            val k = (t / 0.9f).toInt()
            val u = (t / 0.9f) % 1f
            val eased = if (u < 0.5f) 4f * u * u * u else 1f - (2f - 2f * u).pow(3) / 2f
            val from = SHAPES[k % SHAPES.size]
            val to = SHAPES[(k + 1) % SHAPES.size]
            val rotation = if (motionReduced) 0f else t * 1.8f
            val c = cos(rotation)
            val s = sin(rotation)
            val scale = size.minDimension / 48f
            val path = Path()
            for (j in 0 until POINTS) {
                val x = from[j].x + (to[j].x - from[j].x) * eased
                val y = from[j].y + (to[j].y - from[j].y) * eased
                val px = center.x + (x * c - y * s) * scale
                val py = center.y + (x * s + y * c) * scale
                if (j == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            path.close()
            drawPath(path, ext.accentBlue)
        }
        val elapsed = elapsedSecondsText(elapsedMillis)?.let { " · $it" } ?: ""
        BasicText(
            text = status + elapsed,
            style = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, color = ext.textSecondary)
        )
    }
}
