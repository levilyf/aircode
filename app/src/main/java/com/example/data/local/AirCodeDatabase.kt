package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters

class AirCodeConverters {
    @TypeConverter
    fun fromTaskStatus(value: TaskStatus): String = value.name

    @TypeConverter
    fun toTaskStatus(value: String): TaskStatus = runCatching { TaskStatus.valueOf(value) }.getOrDefault(TaskStatus.IDLE)

    @TypeConverter
    fun fromTimelineRole(value: TimelineRole): String = value.name

    @TypeConverter
    fun toTimelineRole(value: String): TimelineRole = runCatching { TimelineRole.valueOf(value) }.getOrDefault(TimelineRole.SYSTEM)
}

@Database(
    entities = [ProjectEntity::class, AgentTaskEntity::class, ChatTimelineEntity::class],
    version = 3,
    exportSchema = false
)
@TypeConverters(AirCodeConverters::class)
abstract class AirCodeDatabase : RoomDatabase() {
    abstract fun projectDao(): ProjectDao
    abstract fun agentTaskDao(): AgentTaskDao
    abstract fun chatTimelineDao(): ChatTimelineDao

    companion object {
        private val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(database: androidx.sqlite.db.SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE projects ADD COLUMN isTemporary INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_2_3 = object : androidx.room.migration.Migration(2, 3) {
            override fun migrate(database: androidx.sqlite.db.SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE agent_tasks ADD COLUMN archivedAt INTEGER")
            }
        }

        @Volatile
        private var instance: AirCodeDatabase? = null

        fun getInstance(context: Context): AirCodeDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AirCodeDatabase::class.java,
                    "aircode.db"
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3).build().also { instance = it }
            }
        }
    }
}
