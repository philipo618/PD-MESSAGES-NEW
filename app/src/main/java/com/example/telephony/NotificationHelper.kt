package com.example.telephony

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

object NotificationHelper {

  const val CHANNEL_INCOMING_SMS = "pd_incoming_sms_v2"
  const val CHANNEL_DELIVERY = "pd_delivery_reports"
  const val EXTRA_ADDRESS = "extra_address"
  const val EXTRA_THREAD_ID = "extra_thread_id"
  const val KEY_QUICK_REPLY = "key_quick_reply"
  const val ACTION_MARK_READ = "com.example.ACTION_MARK_READ"
  const val ACTION_QUICK_REPLY = "com.example.ACTION_QUICK_REPLY"

  fun ensureChannels(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val manager = context.getSystemService(NotificationManager::class.java) ?: return
      val smsChannel =
        NotificationChannel(
            CHANNEL_INCOMING_SMS,
            context.getString(R.string.notification_channel_sms_name),
            NotificationManager.IMPORTANCE_HIGH,
          )
          .apply {
            description = context.getString(R.string.notification_channel_sms_desc)
            enableVibration(true)
            vibrationPattern = longArrayOf(0L, 220L, 100L, 220L)
            enableLights(true)
            lightColor = android.graphics.Color.CYAN
            lockscreenVisibility = NotificationCompat.VISIBILITY_PRIVATE
            setSound(
              RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
              AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
            )
            setShowBadge(true)
          }

      val deliveryChannel =
        NotificationChannel(
            CHANNEL_DELIVERY,
            context.getString(R.string.notification_channel_delivery_name),
            NotificationManager.IMPORTANCE_DEFAULT,
          )
          .apply { description = context.getString(R.string.notification_channel_delivery_desc) }

      manager.createNotificationChannel(smsChannel)
      manager.createNotificationChannel(deliveryChannel)
    }
  }

  fun hasNotificationPermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
    } else {
      true
    }
  }

  fun postIncomingSmsNotification(
    context: Context,
    address: String,
    senderTitle: String,
    messagePreview: String,
    threadId: Long,
    showPreview: Boolean,
    vibrate: Boolean,
    subscriptionId: Int = -1,
  ) {
    ensureChannels(context)
    if (!hasNotificationPermission(context)) return

    val notificationId = address.hashCode() and 0x7FFFFFFF

    val openIntent =
      Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        data = Uri.parse("pdnotif://$notificationId/open")
        putExtra(EXTRA_ADDRESS, address)
        putExtra(EXTRA_THREAD_ID, threadId)
      }
    val openPendingIntent =
      PendingIntent.getActivity(
        context,
        notificationId,
        openIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val markReadIntent =
      Intent(context, NotificationActionReceiver::class.java).apply {
        action = ACTION_MARK_READ
        data = Uri.parse("pdnotif://$notificationId/mark_read")
        putExtra(EXTRA_ADDRESS, address)
        putExtra(EXTRA_THREAD_ID, threadId)
      }
    val markReadPendingIntent =
      PendingIntent.getBroadcast(
        context,
        notificationId + 1,
        markReadIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val remoteInput = RemoteInput.Builder(KEY_QUICK_REPLY).setLabel("Reply").build()
    val replyIntent =
      Intent(context, NotificationActionReceiver::class.java).apply {
        action = ACTION_QUICK_REPLY
        data = Uri.parse("pdnotif://$notificationId/quick_reply")
        putExtra(EXTRA_ADDRESS, address)
        putExtra(EXTRA_THREAD_ID, threadId)
        putExtra(SmsEngine.EXTRA_SUBSCRIPTION_ID, subscriptionId)
      }
    val replyFlags =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
      } else {
        PendingIntent.FLAG_UPDATE_CURRENT
      }
    val replyPendingIntent =
      PendingIntent.getBroadcast(context, notificationId + 2, replyIntent, replyFlags)

    val replyAction =
      NotificationCompat.Action.Builder(
          android.R.drawable.ic_menu_send,
          "Reply",
          replyPendingIntent,
        )
        .addRemoteInput(remoteInput)
        .build()

    val bodyText = if (showPreview) messagePreview else "New SMS message received"

    val builder =
      NotificationCompat.Builder(context, CHANNEL_INCOMING_SMS)
        .setSmallIcon(R.drawable.pd_messages_logo)
        .setColor(android.graphics.Color.CYAN)
        .setContentTitle(senderTitle)
        .setContentText(bodyText)
        .setStyle(NotificationCompat.BigTextStyle().bigText(bodyText))
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setCategory(NotificationCompat.CATEGORY_MESSAGE)
        .setAutoCancel(true)
        .setContentIntent(openPendingIntent)
        .addAction(0, "Mark as read", markReadPendingIntent)
        .addAction(replyAction)

    if (!vibrate) {
      builder.setVibrate(longArrayOf(0L))
    }

    try {
      NotificationManagerCompat.from(context).notify(notificationId, builder.build())
    } catch (_: SecurityException) {
      // User revoked notification permission
    }
  }

  fun postQuickReplySuccessNotification(
    context: Context,
    address: String,
    threadId: Long,
    replyText: String,
  ) {
    ensureChannels(context)
    if (!hasNotificationPermission(context)) return
    val notificationId = address.hashCode() and 0x7FFFFFFF
    val me = androidx.core.app.Person.Builder().setName("You").build()
    val openIntent =
      Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        putExtra(EXTRA_ADDRESS, address)
        putExtra(EXTRA_THREAD_ID, threadId)
      }
    val openPendingIntent =
      PendingIntent.getActivity(
        context,
        notificationId,
        openIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
    val style =
      NotificationCompat.MessagingStyle(me)
        .setConversationTitle(address)
        .addMessage(replyText, System.currentTimeMillis(), me)
    val builder =
      NotificationCompat.Builder(context, CHANNEL_INCOMING_SMS)
        .setSmallIcon(R.drawable.pd_messages_logo)
        .setColor(android.graphics.Color.CYAN)
        .setContentTitle(address)
        .setContentText("You: $replyText")
        .setStyle(style)
        .setCategory(NotificationCompat.CATEGORY_MESSAGE)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setAutoCancel(true)
        .setContentIntent(openPendingIntent)
    try {
      NotificationManagerCompat.from(context).notify(notificationId, builder.build())
    } catch (_: SecurityException) {}
  }

  fun postQuickReplyFailureNotification(
    context: Context,
    address: String,
    threadId: Long,
    reason: String,
    showPreview: Boolean,
    vibrate: Boolean,
  ) {
    ensureChannels(context)
    if (!hasNotificationPermission(context)) return
    val notificationId = address.hashCode() and 0x7FFFFFFF
    val openIntent =
      Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        putExtra(EXTRA_ADDRESS, address)
        putExtra(EXTRA_THREAD_ID, threadId)
      }
    val openPendingIntent =
      PendingIntent.getActivity(
        context,
        notificationId,
        openIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
    val detail = if (showPreview) reason else "Open PD MESSAGES to retry your reply."
    val builder =
      NotificationCompat.Builder(context, CHANNEL_INCOMING_SMS)
        .setSmallIcon(R.drawable.pd_messages_logo)
        .setColor(android.graphics.Color.RED)
        .setContentTitle("Reply not sent")
        .setContentText(detail)
        .setStyle(NotificationCompat.BigTextStyle().bigText(detail))
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setCategory(NotificationCompat.CATEGORY_ERROR)
        .setAutoCancel(true)
        .setContentIntent(openPendingIntent)
    if (!vibrate) builder.setVibrate(longArrayOf(0L))
    try {
      NotificationManagerCompat.from(context).notify(notificationId, builder.build())
    } catch (_: SecurityException) {}
  }

  fun postDeliveryReportNotification(
    context: Context,
    recipientLabel: String,
    isEmulatorSimulated: Boolean = false,
  ) {
    ensureChannels(context)
    if (!hasNotificationPermission(context)) return

    val notificationId = ("delivery_$recipientLabel").hashCode() and 0x7FFFFFFF
    val title = if (isEmulatorSimulated) "SMS Delivered (Emulator)" else "SMS Delivered"
    val body =
      if (isEmulatorSimulated) {
        "Emulator virtual modem simulated delivery for $recipientLabel (no real network sent)."
      } else {
        "Your message to $recipientLabel was confirmed delivered by carrier."
      }
    val builder =
      NotificationCompat.Builder(context, CHANNEL_DELIVERY)
        .setSmallIcon(R.drawable.pd_messages_logo)
        .setColor(android.graphics.Color.CYAN)
        .setContentTitle(title)
        .setContentText(body)
        .setPriority(NotificationCompat.PRIORITY_DEFAULT)
        .setAutoCancel(true)

    try {
      NotificationManagerCompat.from(context).notify(notificationId, builder.build())
    } catch (_: SecurityException) {}
  }

  fun cancelConversationNotification(context: Context, address: String) {
    val notificationId = address.hashCode() and 0x7FFFFFFF
    NotificationManagerCompat.from(context).cancel(notificationId)
  }
}
