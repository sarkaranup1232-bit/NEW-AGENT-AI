package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "task_plans")
data class TaskPlanEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val goal: String,
  val detectedLanguage: String,
  val status: String,
  val progressPercent: Int = 0,
  val summary: String = "",
  val createdAt: Long = System.currentTimeMillis(),
  val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "task_steps",
  foreignKeys = [
    ForeignKey(
      entity = TaskPlanEntity::class,
      parentColumns = ["id"],
      childColumns = ["planId"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
  indices = [Index("planId")],
)
data class TaskStepEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val planId: Long,
  val stepIndex: Int,
  val title: String,
  val agentRole: String,
  val toolId: String = "",
  val status: String,
  val outputSummary: String = "",
  val dependsOnIndex: Int = -1,
)

@Entity(tableName = "memory_entries")
data class MemoryEntryEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val category: String,
  val content: String,
  val language: String = "en",
  val isEnabled: Boolean = true,
  val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "activity_logs")
data class ActivityLogEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val actor: String,
  val action: String,
  val detail: String,
  val status: String,
  val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "quota_usage_daily")
data class QuotaUsageDailyEntity(
  @PrimaryKey val dateKey: String,
  val requestCount: Int = 0,
  val tokensUsed: Long = 0L,
  val cacheHits: Int = 0,
  val errorCount: Int = 0,
  val updatedAt: Long = System.currentTimeMillis(),
)
