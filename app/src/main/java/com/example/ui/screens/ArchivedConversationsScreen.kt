package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.AgentTaskEntity
import com.example.data.local.ProjectEntity
import com.example.ui.components.AirButton
import com.example.ui.components.AirButtonStyle
import com.example.ui.components.AirIconButton
import com.example.ui.components.formatRelativeTime
import com.example.ui.theme.LocalAirCodeColors

@Composable
fun ArchivedConversationsScreen(
    tasks: List<AgentTaskEntity>,
    projects: List<ProjectEntity>,
    onBack: () -> Unit,
    onUnarchive: (AgentTaskEntity) -> Unit,
    onOpenTask: (AgentTaskEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAirCodeColors.current
    val projectNames = remember(projects) { projects.associate { it.id to it.name } }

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
            BasicText("Archived conversations", style = TextStyle(color = colors.textPrimary, fontSize = 19.sp, fontWeight = FontWeight.SemiBold))
        }

        if (tasks.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Image(painter = rememberVectorPainter(Icons.Outlined.Archive), contentDescription = null, colorFilter = ColorFilter.tint(colors.textSecondary))
                    BasicText("No archived conversations", style = TextStyle(color = colors.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Medium))
                    BasicText("Conversations you archive from Home will appear here.", style = TextStyle(color = colors.textSecondary, fontSize = 13.sp))
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().widthIn(max = 600.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(tasks, key = { it.id }) { task ->
                    Row(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                            .background(colors.raisedSurface)
                            .border(1.dp, colors.hairlineBorder, RoundedCornerShape(16.dp))
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).clickable(role = androidx.compose.ui.semantics.Role.Button) { onOpenTask(task) },
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            BasicText(task.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = TextStyle(color = colors.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium))
                            BasicText(
                                "${projectNames[task.projectId] ?: "No project"} · ${formatRelativeTime(task.updatedAt)}",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = TextStyle(color = colors.textSecondary, fontSize = 12.sp)
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        AirButton("Restore", { onUnarchive(task) }, style = AirButtonStyle.SECONDARY)
                    }
                }
            }
        }
    }
}
