package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Layers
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
import com.example.ui.components.AirButton
import com.example.ui.components.AirButtonStyle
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
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.raisedSurface, RoundedCornerShape(24.dp))
                    .padding(horizontal = 22.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                androidx.compose.foundation.layout.Box(
                    modifier = Modifier
                        .size(56.dp)
                        .background(colors.accentBlueTint, RoundedCornerShape(18.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = rememberVectorPainter(Icons.Outlined.Layers),
                        contentDescription = null,
                        modifier = Modifier.size(26.dp),
                        colorFilter = ColorFilter.tint(colors.accentBlue)
                    )
                }
                BasicText(
                    "Subagent activity isn't available yet",
                    style = TextStyle(color = colors.textPrimary, fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
                    modifier = Modifier.padding(top = 18.dp)
                )
                BasicText(
                    "This runtime does not expose subagent lifecycle events or configured-agent definitions. Nothing is displayed here until Air Code can report real agent activity.",
                    style = TextStyle(color = colors.textSecondary, fontSize = 13.sp, lineHeight = 19.sp),
                    modifier = Modifier.padding(top = 8.dp)
                )
                AirButton("Back to conversation", onClick = onBack, style = AirButtonStyle.QUIET, modifier = Modifier.padding(top = 12.dp))
            }
        }
    }
}
