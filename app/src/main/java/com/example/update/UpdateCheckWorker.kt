package com.example.update

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.PdMessagesApp
import java.util.concurrent.TimeUnit

class UpdateCheckWorker(
  appContext: Context,
  params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

  companion object {
    private const val UNIQUE_WORK_NAME = "pd_messages_periodic_update_check"

    fun schedulePeriodic(context: Context) {
      runCatching {
        val constraints =
          Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val req =
          PeriodicWorkRequestBuilder<UpdateCheckWorker>(24, TimeUnit.HOURS)
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context.applicationContext)
          .enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            req,
          )
      }
    }
  }

  override suspend fun doWork(): Result {
    val app = applicationContext as? PdMessagesApp ?: return Result.success()
    val completed = app.updateManager.checkForUpdatesSuspend(manual = false)
    return if (completed) Result.success() else Result.retry()
  }
}
