package com.example.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class TaskStatus {
    RUNNING,
    WAITING_APPROVAL,
    IDLE,
    COMPLETED,
    FAILED,
    STOPPED
}

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val rootPath: String,
    val gitRemoteUrl: String? = null,
    val defaultBranch: String = "main",
    val isGitRepo: Boolean = false,
    @androidx.room.ColumnInfo(defaultValue = "0") val isTemporary: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val lastOpenedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "agent_tasks",
    foreignKeys = [
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("projectId"), Index("updatedAt")]
)
data class AgentTaskEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    @ColumnInfo(name = "piSessionId") val agentSessionId: String? = null,
    @ColumnInfo(name = "piSessionFilePath") val agentSessionFilePath: String? = null,
    val title: String,
    val status: TaskStatus = TaskStatus.IDLE,
    val isPinned: Boolean = false,
    val hasUnreadUpdates: Boolean = false,
    val providerId: String,
    val modelId: String,
    val currentActivitySummary: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val archivedAt: Long? = null
)

enum class TimelineRole {
    USER,
    ASSISTANT,
    TOOL,
    SYSTEM,
    ERROR
}

@Entity(
    tableName = "chat_timeline",
    foreignKeys = [
        ForeignKey(
            entity = AgentTaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["taskId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("taskId"), Index("seq")]
)
data class ChatTimelineEntity(
    @PrimaryKey val id: String,
    val taskId: String,
    val seq: Long,
    val role: TimelineRole,
    val content: String = "",
    val thinking: String = "",
    val toolCallId: String? = null,
    val toolName: String? = null,
    val toolArgsJson: String? = null,
    val toolOutput: String? = null,
    val isError: Boolean = false,
    val isCompleted: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)
