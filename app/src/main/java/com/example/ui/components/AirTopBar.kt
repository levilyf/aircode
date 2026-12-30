package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalAirCodeColors

/** Shared 56dp navigation bar. Icon controls retain a 48dp hit target. */
@Composable
fun AirTopBar(
    title: String,
    subtitle: String? = null,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onMenu: (() -> Unit)? = null,
    menuContent: (@Composable () -> Unit)? = null
) {
    val colors = LocalAirCodeColors.current
    var menuExpanded by remember { mutableStateOf(false) }
    Row(
        modifier = modifier.fillMaxWidth().height(56.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onBack),
            contentAlignment = Alignment.Center
        ) {
            Box(Modifier.size(36.dp).clip(CircleShape).background(colors.fill), contentAlignment = Alignment.Center) {
                Image(rememberVectorPainter(Icons.Outlined.ArrowBack), contentDescription = "Back", modifier = Modifier.size(20.dp), colorFilter = ColorFilter.tint(colors.text))
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
            BasicText(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = TextStyle(color = colors.text, fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold))
            if (!subtitle.isNullOrBlank()) {
                BasicText(subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis, style = TextStyle(color = colors.textSecondary, fontSize = 13.sp, lineHeight = 18.sp))
            }
        }
        if (onMenu != null || menuContent != null) {
            Box {
                Box(
                    Modifier.size(48.dp).clip(CircleShape).clickable {
                        if (menuContent != null) menuExpanded = true else onMenu?.invoke()
                    },
                    contentAlignment = Alignment.Center
                ) {
                    Box(Modifier.size(36.dp).clip(CircleShape).background(colors.fill), contentAlignment = Alignment.Center) {
                        Image(rememberVectorPainter(Icons.Outlined.MoreVert), contentDescription = "More options", modifier = Modifier.size(20.dp), colorFilter = ColorFilter.tint(colors.text))
                    }
                }
                if (menuContent != null) {
                    AirAnchoredPopup(menuExpanded, { menuExpanded = false }, title = "", alignEnd = true) {
                        menuContent()
                    }
                }
            }
        }
    }
}

/** 32dp visual chip with a 48dp accessible interaction area. */
@Composable
fun AirChip(
    label: String,
    modifier: Modifier = Modifier,
    leadingIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    showChevron: Boolean = false,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null
) {
    val colors = LocalAirCodeColors.current
    Box(modifier = modifier.height(48.dp), contentAlignment = Alignment.CenterStart) {
        Row(
            Modifier
                .clip(CircleShape)
                .background(colors.fill)
                .then(if (enabled && onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .height(32.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (leadingIcon != null) {
                Image(rememberVectorPainter(leadingIcon), contentDescription = null, modifier = Modifier.size(16.dp), colorFilter = ColorFilter.tint(colors.textSecondary))
            }
            BasicText(label, maxLines = 1, overflow = TextOverflow.Ellipsis, style = TextStyle(color = colors.text, fontSize = 13.sp, lineHeight = 18.sp))
            if (showChevron) {
                Image(rememberVectorPainter(Icons.Outlined.KeyboardArrowDown), contentDescription = null, modifier = Modifier.size(16.dp), colorFilter = ColorFilter.tint(colors.textSecondary))
            }
        }
    }
}
