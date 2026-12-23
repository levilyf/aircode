package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AgentTaskEntity
import com.example.data.local.ProjectEntity
import com.example.data.local.TaskStatus
import com.example.runtime.AgentApprovalRequest
import com.example.ui.components.TaskStatusDot
import com.example.ui.components.formatRelativeTime
import com.example.ui.theme.LocalAirCodeColors

@Composable
fun AgentsScreen(
    tasks: List<AgentTaskEntity>,
    projects: List<ProjectEntity>,
    pendingApproval: AgentApprovalRequest?,
    onOpenTask: (String) -> Unit,
    onStopTask: (String) -> Unit,
    onApprove: (String, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalAirCodeColors.current
    val projectMap = remember(projects) { projects.associateBy { it.id } }

    val activeTasks = remember(tasks) { tasks.filter { it.status == TaskStatus.RUNNING } }
    val waitingTasks = remember(tasks) { tasks.filter { it.status == TaskStatus.WAITING_APPROVAL } }
    val idleTasks = remember(tasks) { tasks.filter { it.status == TaskStatus.IDLE } }
    val finishedTasks = remember(tasks) {
        tasks.filter {
            it.status == TaskStatus.COMPLETED ||
                it.status == TaskStatus.FAILED ||
                it.status == TaskStatus.STOPPED
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 960.dp)
                .align(Alignment.CenterHorizontally)
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            Text(
                text = "Agents",
                style = MaterialTheme.typography.headlineMedium,
                color = ext.textPrimary
            )
            Text(
                text = "Monitor runs, review approvals, and return to active work.",
                style = MaterialTheme.typography.bodySmall,
                color = ext.textSecondary
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AgentCountSummary(
                    label = "Running",
                    count = activeTasks.size,
                    tint = ext.accentBlue,
                    modifier = Modifier.weight(1f)
                )
                AgentCountSummary(
                    label = "Approval",
                    count = waitingTasks.size,
                    tint = ext.statusWarning,
                    modifier = Modifier.weight(1f)
                )
                AgentCountSummary(
                    label = "Ended",
                    count = finishedTasks.size,
                    tint = ext.textSecondary,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f).widthIn(max = 960.dp).align(Alignment.CenterHorizontally),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (tasks.isEmpty()) {
                item(key = "agents_empty") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 64.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Surface(shape = CircleShape, color = ext.subtleSurface, modifier = Modifier.size(56.dp)) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = ext.textSecondary)
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text("No agent activity", style = MaterialTheme.typography.titleLarge, color = ext.textPrimary)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            "Started tasks appear here with real-time foreground status and approval alerts.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ext.textSecondary
                        )
                    }
                }
            } else {
                if (waitingTasks.isNotEmpty()) {
                    item(key = "hdr_waiting_agents") {
                        Text(
                            text = "Needs your approval",
                            style = MaterialTheme.typography.labelMedium,
                            color = ext.statusWarning,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                    items(waitingTasks, key = { "w_${it.id}" }) { task ->
                        val approval = pendingApproval?.takeIf { it.taskId == task.id }
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(0.75.dp, ext.statusWarning.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenTask(task.id) }
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(task.title, style = MaterialTheme.typography.titleMedium, color = ext.textPrimary)
                                Text(
                                    text = approval?.message?.takeIf { it.isNotBlank() } ?: task.currentActivitySummary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ext.textSecondary,
                                    maxLines = 2
                                )
                                if (approval != null) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(onClick = { onApprove(approval.id, false) }) { Text("Deny") }
                                        Button(
                                            onClick = { onApprove(approval.id, true) },
                                            colors = ButtonDefaults.buttonColors(containerColor = ext.accentBlue)
                                        ) { Text("Allow") }
                                    }
                                }
                            }
                        }
                    }
                }

                if (activeTasks.isNotEmpty()) {
                    item(key = "hdr_active_agents") {
                        Text(
                            text = "Active",
                            style = MaterialTheme.typography.labelMedium,
                            color = ext.textSecondary,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                    items(activeTasks, key = { "a_${it.id}" }) { task ->
                        ActivityTaskRow(
                            task = task,
                            projectName = projectMap[task.projectId]?.name ?: "Workspace",
                            onOpen = { onOpenTask(task.id) },
                            onStop = { onStopTask(task.id) }
                        )
                    }
                }

                if (idleTasks.isNotEmpty()) {
                    item(key = "hdr_idle_agents") {
                        Text(
                            text = "Idle",
                            style = MaterialTheme.typography.labelMedium,
                            color = ext.textSecondary,
                            modifier = Modifier.padding(top = 12.dp)
                        )
                    }
                    items(idleTasks, key = { "i_${it.id}" }) { task ->
                        ActivityTaskRow(
                            task = task,
                            projectName = projectMap[task.projectId]?.name ?: "Workspace",
                            onOpen = { onOpenTask(task.id) },
                            onStop = null
                        )
                    }
                }

                if (finishedTasks.isNotEmpty()) {
                    item(key = "hdr_completed_agents") {
                        Text(
                            text = "Finished",
                            style = MaterialTheme.typography.labelMedium,
                            color = ext.textSecondary,
                            modifier = Modifier.padding(top = 12.dp)
                        )
                    }
                    items(finishedTasks, key = { "f_${it.id}" }) { task ->
                        ActivityTaskRow(
                            task = task,
                            projectName = projectMap[task.projectId]?.name ?: "Workspace",
                            onOpen = { onOpenTask(task.id) },
                            onStop = null
                        )
                    }
                }

                item(key = "android_bg_note") {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = ext.subtleSurface,
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
                    ) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
                            Icon(Icons.Outlined.Info, contentDescription = null, tint = ext.textSecondary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Local agents stay active while the foreground notification is running. If Android reclaims the app process, active tasks are marked Stopped accurately on next launch.",
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.textSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AgentCountSummary(
    label: String,
    count: Int,
    tint: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    val ext = LocalAirCodeColors.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = ext.subtleSurface,
        border = BorderStroke(0.75.dp, ext.hairlineBorder)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleLarge,
                color = tint
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = ext.textSecondary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ActivityTaskRow(
    task: AgentTaskEntity,
    projectName: String,
    onOpen: () -> Unit,
    onStop: (() -> Unit)?
) {
    val ext = LocalAirCodeColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .testTag("agent_activity_${task.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TaskStatusDot(status = task.status, hasUnread = task.hasUnreadUpdates)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = ext.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "$projectName · ${task.status.name.lowercase().replace('_', ' ')} · ${formatRelativeTime(task.updatedAt)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = ext.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (onStop != null) {
                IconButton(onClick = onStop) {
                    Icon(Icons.Rounded.Stop, contentDescription = "Stop task", tint = ext.statusDanger)
                }
            }
        }
        HorizontalDivider(thickness = 0.6.dp, color = ext.hairlineBorder)
    }
}
