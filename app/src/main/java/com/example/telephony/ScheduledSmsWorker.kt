package com.example.telephony

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.PdMessagesApp
import com.example.data.local.PdDatabase
import com.example.data.local.PreferencesRepository
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first

class ScheduledSmsWorker(
  appContext: Context,
  params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

  companion object {
    const val KEY_SCHEDULE_ID = "schedule_id"

    fun enqueue(context: Context, scheduleId: Long, scheduledAtMillis: Long) {
      val delayMs = (scheduledAtMillis - System.currentTimeMillis()).coerceAtLeast(0L)
      val data = Data.Builder().putLong(KEY_SCHEDULE_ID, scheduleId).build()
      val request =
        OneTimeWorkRequestBuilder<ScheduledSmsWorker>()
          .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
          .setInputData(data)
          .addTag("scheduled_sms_$scheduleId")
          .build()

      WorkManager.getInstance(context)
        .enqueueUniqueWork("scheduled_sms_$scheduleId", ExistingWorkPolicy.REPLACE, request)

      // Also set an exact alarm fallback if permitted on the device for tighter timing
      try {
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        val canExact =
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager?.canScheduleExactAlarms() == true
          } else {
            true
          }
        if (alarmManager != null && canExact && delayMs > 0) {
          val alarmIntent =
            Intent(context, ScheduledSmsAlarmReceiver::class.java).apply {
              putExtra(KEY_SCHEDULE_ID, scheduleId)
            }
          val pi =
            PendingIntent.getBroadcast(
              context,
              scheduleId.toInt(),
              alarmIntent,
              PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
          alarmManager.setExactAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            scheduledAtMillis,
            pi,
          )
        }
      } catch (_: SecurityException) {
        // Exact alarm permission not granted; WorkManager handles delivery reliably.
      }
    }

    fun cancel(context: Context, scheduleId: Long) {
      WorkManager.getInstance(context).cancelUniqueWork("scheduled_sms_$scheduleId")
      try {
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        val alarmIntent = Intent(context, ScheduledSmsAlarmReceiver::class.java)
        val pi =
          PendingIntent.getBroadcast(
            context,
            scheduleId.toInt(),
            alarmIntent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
          )
        if (pi != null) alarmManager?.cancel(pi)
      } catch (_: Throwable) {}
    }
  }

  override suspend fun doWork(): Result {
    val scheduleId = inputData.getLong(KEY_SCHEDULE_ID, -1L)
    if (scheduleId <= 0) return Result.failure()

    val app = applicationContext as? PdMessagesApp
    val db = app?.database ?: PdDatabase.getInstance(applicationContext)
    val dao = db.scheduledSmsDao()
    val entry = dao.getById(scheduleId) ?: return Result.success()

    // Verify it has not already been cancelled or executed
    if (entry.status != "SCHEDULED") return Result.success()

    val prefs = (app?.preferencesRepository ?: PreferencesRepository(applicationContext)).preferencesFlow.first()
    val engine =
      app?.smsEngine
        ?: SmsEngine(
          context = applicationContext,
          simManager = SimManager(applicationContext),
          localStatusDao = db.localMessageStatusDao(),
          replyMetaDao = db.messageReplyMetaDao(),
        )

    val subId =
      if (entry.subscriptionId > 0) entry.subscriptionId else prefs.defaultSubscriptionId
    return when (
      val res =
        engine.sendSms(
          recipient = entry.recipientNumber,
          rawBody = entry.body,
          preferredSubId = subId,
          requestDeliveryReport = prefs.deliveryReportsEnabled,
        )
    ) {
      is SmsSendResult.Dispatched -> {
        dao.updateStatus(scheduleId, "SENT", null)
        Result.success()
      }
      is SmsSendResult.Rejected -> {
        dao.updateStatus(scheduleId, "FAILED", res.reason)
        Result.failure()
      }
    }
  }
}

class ScheduledSmsAlarmReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    val id = intent.getLongExtra(ScheduledSmsWorker.KEY_SCHEDULE_ID, -1L)
    if (id <= 0) return
    val data = Data.Builder().putLong(ScheduledSmsWorker.KEY_SCHEDULE_ID, id).build()
    val immediateWork =
      OneTimeWorkRequestBuilder<ScheduledSmsWorker>()
        .setInputData(data)
        .build()
    WorkManager.getInstance(context)
      .enqueueUniqueWork("scheduled_sms_$id", ExistingWorkPolicy.KEEP, immediateWork)
  }
}
