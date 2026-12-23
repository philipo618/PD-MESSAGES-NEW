package com.example.telecom

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import com.example.R
import com.example.telephony.NotificationHelper
import java.util.Collections
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

object CallNotificationHelper {

  const val CHANNEL_CALLS = "pd_sim_calls_v1"
  const val NOTIFICATION_ID_CALL = 9102
  const val ACTION_ANSWER_CALL = "com.example.telecom.ACTION_ANSWER_CALL"
  const val ACTION_DECLINE_CALL = "com.example.telecom.ACTION_DECLINE_CALL"
  const val EXTRA_CALL_ID = "com.example.telecom.EXTRA_CALL_ID"

  private const val TAG_PREFIX = "pd_call:"
  private val activeTags: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())
  private val alertedRingingCallIds: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())

  fun notificationTagFor(callId: String): String {
    val safeId = callId.trim().ifBlank { "primary" }
    return "$TAG_PREFIX$safeId"
  }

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
    // Never leave or post an ongoing/incoming notification for a terminal call
    if (snapshot.state.isTerminal) {
      cancelCallNotification(context, snapshot.callId)
      return
    }

    ensureCallChannel(context)
    if (!NotificationHelper.hasNotificationPermission(context)) return

    val tag = notificationTagFor(snapshot.callId)
    val nm = NotificationManagerCompat.from(context)

    // Clear any stale notification from a previous call or legacy untagged ID
    val staleTags =
      synchronized(activeTags) {
        activeTags.filter { it != tag }.toList()
      }
    staleTags.forEach { oldTag ->
      nm.cancel(oldTag, NOTIFICATION_ID_CALL)
      activeTags.remove(oldTag)
    }
    nm.cancel(NOTIFICATION_ID_CALL)

    val safeCallId = snapshot.callId.trim().ifBlank { "primary" }
    val fullScreenIntent =
      Intent(context, CallActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        data = Uri.parse("pdcall://${Uri.encode(safeCallId)}/ui")
        putExtra(EXTRA_CALL_ID, safeCallId)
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
        Intent(context, CallNotificationActionReceiver::class.java).apply {
          action = ACTION_DECLINE_CALL
          data = Uri.parse("pdcall://${Uri.encode(safeCallId)}/decline")
          putExtra(EXTRA_CALL_ID, safeCallId)
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
    val answerIntent =
      PendingIntent.getBroadcast(
        context,
        NOTIFICATION_ID_CALL + 2,
        Intent(context, CallNotificationActionReceiver::class.java).apply {
          action = ACTION_ANSWER_CALL
          data = Uri.parse("pdcall://${Uri.encode(safeCallId)}/answer")
          putExtra(EXTRA_CALL_ID, safeCallId)
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val displayName =
      snapshot.contactDisplayName
        .trim()
        .ifBlank { snapshot.phoneNumber.trim().ifBlank { "Incoming Call" } }

    val callerPerson =
      Person.Builder()
        .setName(displayName)
        .setImportant(true)
        .build()

    val isRinging = snapshot.state == ManagedCallState.RINGING
    val shouldOnlyAlertOnce =
      if (isRinging) {
        !alertedRingingCallIds.add(safeCallId)
      } else {
        alertedRingingCallIds.remove(safeCallId)
        true
      }
    val subtitle = "${snapshot.carrierName.ifBlank { "Phone" }} • ${snapshot.state.footerLabel}"

    val builder =
      NotificationCompat.Builder(context, CHANNEL_CALLS)
        .setSmallIcon(R.drawable.ic_notification_pd)
        .setContentTitle(displayName)
        .setContentText(subtitle)
        .setPriority(NotificationCompat.PRIORITY_MAX)
        .setCategory(NotificationCompat.CATEGORY_CALL)
        .setOngoing(true)
        .setAutoCancel(false)
        .setOnlyAlertOnce(shouldOnlyAlertOnce)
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
      nm.notify(tag, NOTIFICATION_ID_CALL, builder.build())
      activeTags.add(tag)
    } catch (_: SecurityException) {}
  }

  fun cancelCallNotification(context: Context, callId: String) {
    val safeCallId = callId.trim().ifBlank { "primary" }
    val nm = NotificationManagerCompat.from(context)
    val tag = notificationTagFor(safeCallId)
    nm.cancel(tag, NOTIFICATION_ID_CALL)
    nm.cancel(NOTIFICATION_ID_CALL)
    activeTags.remove(tag)
    alertedRingingCallIds.remove(safeCallId)
  }

  fun cancelCallNotification(context: Context) {
    cancelAllCallNotifications(context)
  }

  /**
   * Cancels all tracked call notifications, the legacy untagged ID, and any orphaned
   * active notifications posted on [CHANNEL_CALLS] (survives process restarts).
   */
  fun cancelAllCallNotifications(context: Context) {
    val nmCompat = NotificationManagerCompat.from(context)
    val snapshotTags =
      synchronized(activeTags) {
        val copy = activeTags.toList()
        activeTags.clear()
        copy
      }
    alertedRingingCallIds.clear()
    snapshotTags.forEach { tag ->
      nmCompat.cancel(tag, NOTIFICATION_ID_CALL)
    }
    nmCompat.cancel(NOTIFICATION_ID_CALL)

    val manager = context.getSystemService(NotificationManager::class.java) ?: return
    runCatching {
      manager.activeNotifications
        .filter { sbn ->
          sbn.id == NOTIFICATION_ID_CALL ||
            sbn.tag?.startsWith(TAG_PREFIX) == true ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && sbn.notification?.channelId == CHANNEL_CALLS)
        }
        .forEach { sbn ->
          manager.cancel(sbn.tag, sbn.id)
        }
    }
  }
}

class CallNotificationActionReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    val targetCallId = intent.getStringExtra(CallNotificationHelper.EXTRA_CALL_ID).orEmpty()
    when (intent.action) {
      CallNotificationHelper.ACTION_ANSWER_CALL -> {
        if (targetCallId.isNotBlank()) {
          CallController.answerCall(targetCallId)
        } else {
          CallController.answerPrimaryCall()
        }
        val launchIntent =
          Intent(context, CallActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (targetCallId.isNotBlank()) {
              putExtra(CallNotificationHelper.EXTRA_CALL_ID, targetCallId)
            }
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
        if (targetCallId.isNotBlank()) {
          CallController.rejectOrEndCall(targetCallId)
          CallNotificationHelper.cancelCallNotification(context, targetCallId)
        } else {
          CallController.rejectOrEndPrimaryCall()
          CallNotificationHelper.cancelAllCallNotifications(context)
        }
        if (!CallController.uiState.value.hasCalls) {
          CallNotificationHelper.cancelAllCallNotifications(context)
        }
      }
    }
  }
}
