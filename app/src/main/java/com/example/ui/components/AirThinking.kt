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
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalAirCodeColors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

// Morphing activity mark, same maths as docs/design.html.
private const val POINTS = 120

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

private val WORDS = listOf("Drifting", "Gathering", "Swirling", "Settling")

@Composable
fun AirThinking(modifier: Modifier = Modifier) {
    val ext = LocalAirCodeColors.current
    val context = LocalContext.current
    val still = remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    var millis by remember { mutableLongStateOf(1200L) }
    LaunchedEffect(still) {
        if (!still) {
            while (true) withFrameMillis { millis = it }
        }
    }
    val t = (millis % 1_000_000L) / 1000f
    val word = WORDS[(t / 3.2f).toInt() % WORDS.size] + "\u2026"

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Canvas(Modifier.size(22.dp)) {
            val k = (t / 0.9f).toInt()
            val u = (t / 0.9f) % 1f
            val e = if (u < 0.5f) 4f * u * u * u else 1f - (2f - 2f * u).pow(3) / 2f
            val from = SHAPES[k % SHAPES.size]
            val to = SHAPES[(k + 1) % SHAPES.size]
            val c = cos(t * 1.8f)
            val s = sin(t * 1.8f)
            val scale = size.minDimension / 48f
            val path = Path()
            for (j in 0 until POINTS) {
                val x = from[j].x + (to[j].x - from[j].x) * e
                val y = from[j].y + (to[j].y - from[j].y) * e
                val px = center.x + (x * c - y * s) * scale
                val py = center.y + (x * s + y * c) * scale
                if (j == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            path.close()
            drawPath(path, ext.accentBlue)
        }
        BasicText(
            text = buildAnnotatedString {
                word.forEachIndexed { n, ch ->
                    val wave = cos((n - (t * 9f) % (word.length + 6)) * 0.7f)
                    val alpha = if (still) 1f else 0.45f + 0.55f * max(0f, wave)
                    withStyle(SpanStyle(color = ext.textSecondary.copy(alpha = alpha))) { append(ch) }
                }
            },
            style = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, color = ext.textSecondary)
        )
    }
}
