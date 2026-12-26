package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.AirIconButton
import com.example.ui.theme.LocalAirCodeColors

@Composable
fun SubagentsScreen(
    taskTitle: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAirCodeColors.current
    Column(
        modifier = modifier.fillMaxSize().background(colors.canvas).statusBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().widthIn(max = 600.dp).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AirIconButton("Back", onBack) {
                Image(painter = rememberVectorPainter(Icons.Rounded.ArrowBack), contentDescription = null, colorFilter = ColorFilter.tint(colors.textPrimary))
            }
            Spacer(Modifier.width(8.dp))
            Column {
                BasicText("Subagents", style = TextStyle(color = colors.textPrimary, fontSize = 19.sp, fontWeight = FontWeight.SemiBold))
                BasicText(taskTitle, style = TextStyle(color = colors.textSecondary, fontSize = 12.sp))
            }
        }

        Column(
            modifier = Modifier.fillMaxSize().widthIn(max = 600.dp).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Image(painter = rememberVectorPainter(Icons.Outlined.Groups), contentDescription = null, colorFilter = ColorFilter.tint(colors.textSecondary))
            BasicText("Subagent data isn't available", style = TextStyle(color = colors.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold), modifier = Modifier.padding(top = 14.dp))
            BasicText(
                "The current agent runtime does not expose subagent lifecycle data or configured-agent definitions. Air Code will show this area when those capabilities are supported instead of inventing activity.",
                style = TextStyle(color = colors.textSecondary, fontSize = 13.sp, lineHeight = 19.sp),
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}
