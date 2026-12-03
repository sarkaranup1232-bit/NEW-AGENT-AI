package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface Slot1Dao {

  // Task Plans & Steps (crash-safe multi-step persistence)
  @Query("SELECT * FROM task_plans ORDER BY updatedAt DESC")
  fun observeTaskPlans(): Flow<List<TaskPlanEntity>>

  @Query("SELECT * FROM task_plans WHERE id = :planId LIMIT 1")
  suspend fun getTaskPlan(planId: Long): TaskPlanEntity?

  @Query("SELECT * FROM task_plans WHERE status IN ('RUNNING', 'PENDING') ORDER BY updatedAt DESC")
  suspend fun getInProgressTaskPlans(): List<TaskPlanEntity>

  @Insert
  suspend fun insertTaskPlan(plan: TaskPlanEntity): Long

  @Query(
    """
    UPDATE task_plans
    SET status = :status, progressPercent = :progressPercent, summary = :summary, updatedAt = :updatedAt
    WHERE id = :planId
    """,
  )
  suspend fun updateTaskPlanStatus(
    planId: Long,
    status: String,
    progressPercent: Int,
    summary: String,
    updatedAt: Long,
  )

  @Query("DELETE FROM task_plans WHERE id = :planId")
  suspend fun deleteTaskPlan(planId: Long)

  @Query("SELECT * FROM task_steps WHERE planId = :planId ORDER BY stepIndex ASC")
  fun observeStepsForPlan(planId: Long): Flow<List<TaskStepEntity>>

  @Query("SELECT * FROM task_steps WHERE planId = :planId ORDER BY stepIndex ASC")
  suspend fun getStepsForPlanOnce(planId: Long): List<TaskStepEntity>

  @Insert
  suspend fun insertTaskStep(step: TaskStepEntity): Long

  @Query("UPDATE task_steps SET status = :status, outputSummary = :outputSummary WHERE id = :stepId")
  suspend fun updateTaskStep(stepId: Long, status: String, outputSummary: String)

  // Controlled Memory
  @Query("SELECT * FROM memory_entries ORDER BY createdAt DESC")
  fun observeMemories(): Flow<List<MemoryEntryEntity>>

  @Query("SELECT * FROM memory_entries WHERE isEnabled = 1 ORDER BY createdAt DESC LIMIT :limit")
  suspend fun getActiveMemoriesOnce(limit: Int = 20): List<MemoryEntryEntity>

  @Insert
  suspend fun insertMemory(entry: MemoryEntryEntity): Long

  @Query("UPDATE memory_entries SET isEnabled = :enabled WHERE id = :id")
  suspend fun setMemoryEnabled(id: Long, enabled: Boolean)

  @Query("DELETE FROM memory_entries WHERE id = :id")
  suspend fun deleteMemory(id: Long)

  @Query("DELETE FROM memory_entries")
  suspend fun clearAllMemories()

  // Transparent Activity Logs
  @Query("SELECT * FROM activity_logs ORDER BY createdAt DESC LIMIT 120")
  fun observeActivityLogs(): Flow<List<ActivityLogEntity>>

  @Insert
  suspend fun insertActivityLog(log: ActivityLogEntity): Long

  @Query("DELETE FROM activity_logs")
  suspend fun clearActivityLogs()

  // Daily Quota Usage
  @Query("SELECT * FROM quota_usage_daily WHERE dateKey = :dateKey LIMIT 1")
  suspend fun getDailyUsage(dateKey: String): QuotaUsageDailyEntity?

  @Query("SELECT * FROM quota_usage_daily ORDER BY dateKey DESC LIMIT 7")
  fun observeRecentDailyUsage(): Flow<List<QuotaUsageDailyEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertDailyUsage(entity: QuotaUsageDailyEntity)
}
