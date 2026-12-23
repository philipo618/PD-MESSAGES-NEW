package com.example.official

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.PdMessagesApp
import com.example.telephony.NotificationHelper
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first

/**
 * Periodic WorkManager fallback sync for PD MESSAGES OFFICIAL announcements.
 * Never writes to Android's carrier SMS provider and never triggers APK installation.
 */
class OfficialAnnouncementSyncWorker(
  appContext: Context,
  workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

  override suspend fun doWork(): Result {
    val app = applicationContext as? PdMessagesApp ?: return Result.success()
    val prefs = app.preferencesRepository.preferencesFlow.first()
    if (!prefs.officialSyncEnabled || prefs.officialBackendUrl.isBlank()) {
      return Result.success()
    }
    return when (val res = app.officialCommunicationRepository.syncAnnouncements()) {
      is OfficialApiResult.Success -> {
        if (prefs.notificationsEnabled && res.value.isNotEmpty()) {
          val latest = res.value.maxByOrNull { it.publishedAt }
          if (latest != null) {
            NotificationHelper.postOfficialAnnouncementNotification(
              context = applicationContext,
              title = latest.title,
              body = latest.body,
              announcementId = latest.id,
              soundEnabled = prefs.notificationSoundEnabled,
              vibrate = prefs.notificationVibrate,
            )
          }
        }
        Result.success()
      }
      is OfficialApiResult.Error -> Result.retry()
    }
  }

  companion object {
    private const val UNIQUE_WORK_NAME = "pd_official_announcements_sync"

    fun schedulePeriodic(context: Context) {
      runCatching {
        val constraints =
          Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request =
          PeriodicWorkRequestBuilder<OfficialAnnouncementSyncWorker>(6L, TimeUnit.HOURS)
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
          UNIQUE_WORK_NAME,
          ExistingPeriodicWorkPolicy.KEEP,
          request,
        )
      }
    }
  }
}
