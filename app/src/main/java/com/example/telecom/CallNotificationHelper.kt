package com.example.telecom

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import com.example.R
import com.example.telephony.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

object CallNotificationHelper {

  const val CHANNEL_CALLS = "pd_sim_calls_v1"
  const val NOTIFICATION_ID_CALL = 9102
  const val ACTION_ANSWER_CALL = "com.example.telecom.ACTION_ANSWER_CALL"
  const val ACTION_DECLINE_CALL = "com.example.telecom.ACTION_DECLINE_CALL"

  fun canUseFullScreenIntentCompat(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return true
    val manager = context.getSystemService(NotificationManager::class.java) ?: return false
    return runCatching { manager.canUseFullScreenIntent() }.getOrDefault(false)
  }

  fun ensureCallChannel(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val manager = context.getSystemService(NotificationManager::class.java) ?: return
      val existing = manager.getNotificationChannel(CHANNEL_CALLS)
      if (existing != null) return
      val channel =
        NotificationChannel(
            CHANNEL_CALLS,
            "Phone Calls",
            NotificationManager.IMPORTANCE_HIGH,
          )
          .apply {
            description = "Incoming and ongoing SIM phone call controls"
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setSound(null, null)
            enableVibration(false)
          }
      manager.createNotificationChannel(channel)
    }
  }

  fun postCallNotification(
    context: Context,
    snapshot: CallSessionSnapshot,
  ) {
    ensureCallChannel(context)
    if (!NotificationHelper.hasNotificationPermission(context)) return

    val fullScreenIntent =
      Intent(context, CallActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
      }
    val contentPendingIntent =
      PendingIntent.getActivity(
        context,
        NOTIFICATION_ID_CALL,
        fullScreenIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val declineIntent =
      PendingIntent.getBroadcast(
        context,
        NOTIFICATION_ID_CALL + 1,
        Intent(context, CallNotificationActionReceiver::class.java).apply { action = ACTION_DECLINE_CALL },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
    val answerIntent =
      PendingIntent.getBroadcast(
        context,
        NOTIFICATION_ID_CALL + 2,
        Intent(context, CallNotificationActionReceiver::class.java).apply { action = ACTION_ANSWER_CALL },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val callerPerson =
      Person.Builder()
        .setName(snapshot.contactDisplayName)
        .setImportant(true)
        .build()

    val isRinging = snapshot.state == ManagedCallState.RINGING
    val subtitle = "${snapshot.carrierName} • ${snapshot.state.footerLabel}"

    val builder =
      NotificationCompat.Builder(context, CHANNEL_CALLS)
        .setSmallIcon(R.drawable.ic_notification_pd)
        .setContentTitle(snapshot.contactDisplayName)
        .setContentText(subtitle)
        .setPriority(NotificationCompat.PRIORITY_MAX)
        .setCategory(NotificationCompat.CATEGORY_CALL)
        .setOngoing(true)
        .setAutoCancel(false)
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        .setContentIntent(contentPendingIntent)

    if (isRinging) {
      builder.setFullScreenIntent(contentPendingIntent, true)
      builder.setStyle(
        NotificationCompat.CallStyle.forIncomingCall(callerPerson, declineIntent, answerIntent)
      )
    } else {
      builder.setStyle(
        NotificationCompat.CallStyle.forOngoingCall(callerPerson, declineIntent)
      )
    }

    if (snapshot.state == ManagedCallState.ACTIVE && snapshot.connectTimeMillis > 0L) {
      builder.setUsesChronometer(true)
      builder.setWhen(snapshot.connectTimeMillis)
    }

    try {
      NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_CALL, builder.build())
    } catch (_: SecurityException) {}
  }

  fun cancelCallNotification(context: Context) {
    NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID_CALL)
  }
}

class CallNotificationActionReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    when (intent.action) {
      CallNotificationHelper.ACTION_ANSWER_CALL -> {
        CallController.answerPrimaryCall()
        val launchIntent =
          Intent(context, CallActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
          }
        // Launch custom CallActivity only when user explicitly enabled PD Call Interface
        val app = context.applicationContext as? com.example.PdMessagesApp
        if (app != null) {
          val pending = goAsync()
          CoroutineScope(Dispatchers.IO).launch {
            try {
              val enabled =
                runCatching { app.preferencesRepository.preferencesFlow.first().pdCallInterfaceEnabled }
                  .getOrDefault(false)
              if (enabled) {
                runCatching { context.startActivity(launchIntent) }
              }
            } finally {
              pending.finish()
            }
          }
        }
      }
      CallNotificationHelper.ACTION_DECLINE_CALL -> {
        CallController.rejectOrEndPrimaryCall()
      }
    }
  }
}
