package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
  entities = [
    ConversationEntity::class,
    MessageEntity::class,
    TaskPlanEntity::class,
    TaskStepEntity::class,
    MemoryEntryEntity::class,
    ActivityLogEntity::class,
    QuotaUsageDailyEntity::class,
  ],
  version = 2,
  exportSchema = false,
)
abstract class MousomiDatabase : RoomDatabase() {
  abstract fun assistantDao(): AssistantDao
  abstract fun slot1Dao(): Slot1Dao

  companion object {
    @Volatile
    private var instance: MousomiDatabase? = null

    val MIGRATION_1_2: Migration =
      object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `task_plans` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `goal` TEXT NOT NULL,
              `detectedLanguage` TEXT NOT NULL,
              `status` TEXT NOT NULL,
              `progressPercent` INTEGER NOT NULL,
              `summary` TEXT NOT NULL,
              `createdAt` INTEGER NOT NULL,
              `updatedAt` INTEGER NOT NULL
            )
            """.trimIndent(),
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `task_steps` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `planId` INTEGER NOT NULL,
              `stepIndex` INTEGER NOT NULL,
              `title` TEXT NOT NULL,
              `agentRole` TEXT NOT NULL,
              `toolId` TEXT NOT NULL,
              `status` TEXT NOT NULL,
              `outputSummary` TEXT NOT NULL,
              `dependsOnIndex` INTEGER NOT NULL,
              FOREIGN KEY(`planId`) REFERENCES `task_plans`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent(),
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_task_steps_planId` ON `task_steps` (`planId`)",
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `memory_entries` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `category` TEXT NOT NULL,
              `content` TEXT NOT NULL,
              `language` TEXT NOT NULL,
              `isEnabled` INTEGER NOT NULL,
              `createdAt` INTEGER NOT NULL
            )
            """.trimIndent(),
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `activity_logs` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `actor` TEXT NOT NULL,
              `action` TEXT NOT NULL,
              `detail` TEXT NOT NULL,
              `status` TEXT NOT NULL,
              `createdAt` INTEGER NOT NULL
            )
            """.trimIndent(),
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `quota_usage_daily` (
              `dateKey` TEXT NOT NULL PRIMARY KEY,
              `requestCount` INTEGER NOT NULL,
              `tokensUsed` INTEGER NOT NULL,
              `cacheHits` INTEGER NOT NULL,
              `errorCount` INTEGER NOT NULL,
              `updatedAt` INTEGER NOT NULL
            )
            """.trimIndent(),
          )
        }
      }

    fun getInstance(context: Context): MousomiDatabase {
      return instance ?: synchronized(this) {
        instance ?: Room.databaseBuilder(
          context.applicationContext,
          MousomiDatabase::class.java,
          "mousomi_assistant.db",
        )
          .addMigrations(MIGRATION_1_2)
          .build()
          .also { instance = it }
      }
    }
  }
}
