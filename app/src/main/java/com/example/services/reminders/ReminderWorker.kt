package com.example.services.reminders

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * WorkManager worker for deferrable background reminder tasks.
 * Never used as a substitute for real-time audio streaming.
 */
class ReminderWorker(
  appContext: Context,
  workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

  override suspend fun doWork(): Result {
    _lastRunSuccess.value = true
    _isWorkScheduled.value = false
    return Result.success()
  }

  companion object {
    const val WORK_NAME = "mousomi_reminder_worker"

    private val backgroundExecutor = Executors.newSingleThreadExecutor()

    private val _lastRunSuccess = MutableStateFlow(false)
    val lastRunSuccess: StateFlow<Boolean> = _lastRunSuccess.asStateFlow()

    private val _isWorkScheduled = MutableStateFlow(false)
    val isWorkScheduled: StateFlow<Boolean> = _isWorkScheduled.asStateFlow()

    fun scheduleSampleCheck(context: Context) {
      val request =
        OneTimeWorkRequestBuilder<ReminderWorker>()
          .setInitialDelay(15, TimeUnit.MINUTES)
          .addTag(WORK_NAME)
          .build()
      _isWorkScheduled.value = true
      runCatching {
        WorkManager.getInstance(context)
          .enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, request)
      }
    }

    fun cancelScheduled(context: Context) {
      _isWorkScheduled.value = false
      runCatching {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
      }
    }

    fun hasPendingWork(context: Context): Boolean = _isWorkScheduled.value

    fun syncPendingWorkAsync(context: Context, onSynced: (() -> Unit)? = null) {
      runCatching {
        val future = WorkManager.getInstance(context).getWorkInfosForUniqueWork(WORK_NAME)
        future.addListener(
          {
            val active =
              runCatching {
                future.get().any {
                  it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.RUNNING
                }
              }.getOrDefault(false)
            _isWorkScheduled.value = active
            onSynced?.invoke()
          },
          backgroundExecutor,
        )
      }
    }
  }
}
