package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import com.example.ui.theme.LocalAirCodeColors

/**
 * Air Code's custom interaction primitives.
 *
 * Built from Compose Foundation rather than Material components so visual
 * behaviour, dimensions and states remain owned by Air Design.
 */

enum class AirButtonStyle {
    PRIMARY,
    SECONDARY,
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
        AirButtonStyle.SECONDARY -> colors.subtleSurface
        AirButtonStyle.QUIET -> Color.Transparent
        AirButtonStyle.DANGER -> colors.statusDanger.copy(alpha = 0.12f)
    }
    val foreground = when (style) {
        AirButtonStyle.PRIMARY -> if (colors.isDark) Color(0xFF08182B) else Color.White
        AirButtonStyle.SECONDARY -> colors.textPrimary
        AirButtonStyle.QUIET -> colors.accentBlue
        AirButtonStyle.DANGER -> colors.statusDanger
    }
    val shape = RoundedCornerShape(16.dp)

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 64.dp, minHeight = 48.dp)
            .clip(shape)
            .background(background.copy(alpha = background.alpha * if (enabled) 1f else 0.42f))
            .then(
                if (style == AirButtonStyle.SECONDARY || style == AirButtonStyle.DANGER) {
                    Modifier.border(1.dp, colors.hairlineBorder, shape)
                } else Modifier
            )
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = foreground.copy(alpha = if (enabled) 1f else 0.55f),
                fontSize = 14.sp,
                lineHeight = 18.sp,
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
            .border(
                BorderStroke(
                    1.dp,
                    if (selected) colors.accentBlue.copy(alpha = 0.22f) else colors.hairlineBorder
                ),
                shape
            )
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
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
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (inset) colors.insetSurface else colors.raisedSurface)
            .border(1.dp, colors.hairlineBorder.copy(alpha = 0.72f), shape)
            .padding(16.dp)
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
