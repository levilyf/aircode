package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ProjectDao {
    @Query("SELECT * FROM projects WHERE isTemporary = 0 ORDER BY lastOpenedAt DESC")
    fun observeProjects(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ProjectEntity?

    @Query("SELECT * FROM projects WHERE id = :id LIMIT 1")
    fun observeById(id: String): Flow<ProjectEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(project: ProjectEntity)

    @Query("UPDATE projects SET lastOpenedAt = :timestamp WHERE id = :id")
    suspend fun updateLastOpened(id: String, timestamp: Long = System.currentTimeMillis())

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface AgentTaskDao {
    @Query("SELECT * FROM agent_tasks ORDER BY updatedAt DESC")
    fun observeAllTasks(): Flow<List<AgentTaskEntity>>

    @Query("SELECT * FROM agent_tasks WHERE id = :taskId LIMIT 1")
    fun observeTask(taskId: String): Flow<AgentTaskEntity?>

    @Query("SELECT * FROM agent_tasks WHERE id = :taskId LIMIT 1")
    suspend fun getById(taskId: String): AgentTaskEntity?

    @Query("SELECT * FROM agent_tasks WHERE status = 'RUNNING' OR status = 'WAITING_APPROVAL'")
    suspend fun getActiveTasksOnce(): List<AgentTaskEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(task: AgentTaskEntity)

    @Query("UPDATE agent_tasks SET isPinned = :pinned WHERE id = :taskId")
    suspend fun setPinned(taskId: String, pinned: Boolean)

    @Query("UPDATE agent_tasks SET archivedAt = :archivedAt WHERE id = :taskId")
    suspend fun setArchived(taskId: String, archivedAt: Long?)

    @Query("UPDATE agent_tasks SET title = :title WHERE id = :taskId")
    suspend fun renameTask(taskId: String, title: String)

    @Query("UPDATE agent_tasks SET hasUnreadUpdates = :unread WHERE id = :taskId")
    suspend fun setUnread(taskId: String, unread: Boolean)

    @Query(
        "UPDATE agent_tasks SET status = :status, currentActivitySummary = :summary, hasUnreadUpdates = :unread, updatedAt = :updatedAt WHERE id = :taskId"
    )
    suspend fun updateStatus(
        taskId: String,
        status: TaskStatus,
        summary: String,
        unread: Boolean,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("UPDATE agent_tasks SET piSessionId = :sessionId, piSessionFilePath = :sessionFilePath, updatedAt = :updatedAt WHERE id = :taskId")
    suspend fun updateAgentSession(
        taskId: String,
        sessionId: String?,
        sessionFilePath: String?,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("DELETE FROM agent_tasks WHERE id = :taskId")
    suspend fun deleteById(taskId: String)
}

@Dao
interface ChatTimelineDao {
    @Query("SELECT * FROM chat_timeline WHERE taskId = :taskId ORDER BY seq ASC")
    fun observeTimeline(taskId: String): Flow<List<ChatTimelineEntity>>

    @Query("SELECT COALESCE(MAX(seq), 0) FROM chat_timeline WHERE taskId = :taskId")
    suspend fun getMaxSeq(taskId: String): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: ChatTimelineEntity)

    @Query("SELECT * FROM chat_timeline WHERE taskId = :taskId AND toolCallId = :toolCallId LIMIT 1")
    suspend fun findByToolCallId(taskId: String, toolCallId: String): ChatTimelineEntity?

    @Query("DELETE FROM chat_timeline WHERE taskId = :taskId")
    suspend fun clearTaskTimeline(taskId: String)
}
