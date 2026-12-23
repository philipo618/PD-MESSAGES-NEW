package com.example.telephony

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.audio.ReceivedToneOption
import com.example.data.local.ThreadPreferenceEntity
import com.example.data.local.UserPreferences
import com.example.domain.Categorizer

data class EffectiveIncomingSound(
  val toneId: String,
  val customUri: String,
  val displayLabel: String,
  val isConversationOverride: Boolean,
)

data class EffectiveNotificationSound(
  val soundEnabled: Boolean,
  val toneId: String,
  val customUri: String,
  val displayLabel: String,
  val isConversationOverride: Boolean,
)

object NotificationHelper {

  const val CHANNEL_INCOMING_SMS = "pd_incoming_sms_v2"
  const val CHANNEL_INCOMING_SMS_NO_VIBRATE = "pd_incoming_sms_novib_v2"
  const val CHANNEL_INCOMING_SMS_SILENT = "pd_incoming_sms_silent_v2"
  const val CHANNEL_INCOMING_SMS_MUTED = "pd_incoming_sms_muted_v2"
  const val CHANNEL_DELIVERY = "pd_delivery_reports"
  const val CHANNEL_APP_UPDATES = "pd_app_updates"
  const val CHANNEL_OFFICIAL_ANNOUNCEMENTS = "pd_official_announcements_v1"
  const val CHANNEL_OFFICIAL_ANNOUNCEMENTS_SILENT = "pd_official_announcements_silent_v1"

  const val EXTRA_ADDRESS = "extra_address"
  const val EXTRA_THREAD_ID = "extra_thread_id"
  const val EXTRA_SENDER_TITLE = "extra_sender_title"
  const val EXTRA_MESSAGE_PREVIEW = "extra_message_preview"
  const val EXTRA_OPEN_ROUTE = "extra_open_route"
  const val ROUTE_APPLICATION_UPDATE = "application_update"
  const val ROUTE_OFFICIAL_ANNOUNCEMENTS = "official_announcements"
  const val ROUTE_CONVERSATION = "conversation"

  const val KEY_QUICK_REPLY = "key_quick_reply"
  const val ACTION_MARK_READ = "com.example.ACTION_MARK_READ"
  const val ACTION_QUICK_REPLY = "com.example.ACTION_QUICK_REPLY"

  const val GROUP_KEY_INCOMING_SMS = "com.example.pdmessages.INCOMING_SMS_GROUP"

  private const val APP_UPDATE_NOTIFICATION_ID = 9001
  private const val SUMMARY_NOTIFICATION_ID_INCOMING_SMS = 9002
  private const val OFFICIAL_ANNOUNCEMENT_NOTIFICATION_ID = 9003

  internal fun notificationIdForAddress(address: String): Int {
    val key = Categorizer.matchKey(address).ifBlank { address.trim() }.ifBlank { "unknown" }
    return 10_000 + ((key.hashCode() and 0x3FFF_FFFF) % 1_000_000)
  }

  fun resolveEffectiveIncomingSound(
    preferences: UserPreferences,
    threadPref: ThreadPreferenceEntity?,
  ): EffectiveIncomingSound {
    val threadSoundUri = threadPref?.customNotificationSoundUri?.trim().orEmpty()
    if (threadSoundUri.isNotBlank()) {
      if (threadSoundUri.startsWith("builtin:")) {
        val option = ReceivedToneOption.fromId(threadSoundUri.removePrefix("builtin:"))
        val label =
          threadPref?.customNotificationSoundLabel?.takeIf { it.isNotBlank() } ?: option.label
        return EffectiveIncomingSound(
          toneId = option.id,
          customUri = "",
          displayLabel = label,
          isConversationOverride = true,
        )
      }
      val label =
        threadPref?.customNotificationSoundLabel?.takeIf { it.isNotBlank() } ?: "Custom Audio"
      return EffectiveIncomingSound(
        toneId = ReceivedToneOption.CUSTOM_STORAGE_ID,
        customUri = threadSoundUri,
        displayLabel = label,
        isConversationOverride = true,
      )
    }

    if (ReceivedToneOption.isCustomStorage(preferences.receivedToneId) &&
      preferences.receivedToneCustomUri.isNotBlank()
    ) {
      return EffectiveIncomingSound(
        toneId = ReceivedToneOption.CUSTOM_STORAGE_ID,
        customUri = preferences.receivedToneCustomUri,
        displayLabel = preferences.receivedToneCustomLabel.ifBlank { "Custom Audio" },
        isConversationOverride = false,
      )
    }

    val globalOption = ReceivedToneOption.fromId(preferences.receivedToneId)
    return EffectiveIncomingSound(
      toneId = globalOption.id,
      customUri = "",
      displayLabel = globalOption.label,
      isConversationOverride = false,
    )
  }

  /**
   * Resolves the effective IN-CHAT incoming sound (played strictly while actively viewing
   * the conversation inside PD MESSAGES). Completely separated from outside-app notification sound:
   * 1. Per-conversation custom in-chat override (`customInChatSoundUri`).
   * 2. Global in-chat custom storage audio (`inChatReceivedToneCustomUri`).
   * 3. Global in-chat built-in soft tone (`inChatReceivedToneId`, default SOFT_INCOMING_CHIME).
   */
  fun resolveEffectiveInChatSound(
    preferences: UserPreferences,
    threadPref: ThreadPreferenceEntity?,
  ): EffectiveIncomingSound {
    val threadSoundUri = threadPref?.customInChatSoundUri?.trim().orEmpty()
    if (threadSoundUri.isNotBlank()) {
      if (threadSoundUri.startsWith("builtin:")) {
        val option = ReceivedToneOption.fromId(threadSoundUri.removePrefix("builtin:"))
        val label =
          threadPref?.customInChatSoundLabel?.takeIf { it.isNotBlank() } ?: option.label
        return EffectiveIncomingSound(
          toneId = option.id,
          customUri = "",
          displayLabel = label,
          isConversationOverride = true,
        )
      }
      val label =
        threadPref?.customInChatSoundLabel?.takeIf { it.isNotBlank() } ?: "Custom Audio"
      return EffectiveIncomingSound(
        toneId = ReceivedToneOption.CUSTOM_STORAGE_ID,
        customUri = threadSoundUri,
        displayLabel = label,
        isConversationOverride = true,
      )
    }

    if (ReceivedToneOption.isCustomStorage(preferences.inChatReceivedToneId) &&
      preferences.inChatReceivedToneCustomUri.isNotBlank()
    ) {
      return EffectiveIncomingSound(
        toneId = ReceivedToneOption.CUSTOM_STORAGE_ID,
        customUri = preferences.inChatReceivedToneCustomUri,
        displayLabel = preferences.inChatReceivedToneCustomLabel.ifBlank { "Custom Audio" },
        isConversationOverride = false,
      )
    }

    val globalOption = ReceivedToneOption.fromId(preferences.inChatReceivedToneId)
    return EffectiveIncomingSound(
      toneId = globalOption.id,
      customUri = "",
      displayLabel = globalOption.label,
      isConversationOverride = false,
    )
  }

  /**
   * Resolves the effective OS notification sound strictly following priority:
   * 1. Global notification sound disabled -> SILENT (preserves per-conversation override untouched).
   * 2. Per-conversation custom sound override.
   * 3. Global default custom sound.
   * 4. Global built-in / default sound.
   */
  fun resolveNotificationSoundForDelivery(
    preferences: UserPreferences,
    threadPref: ThreadPreferenceEntity?,
  ): EffectiveNotificationSound {
    val resolved = resolveEffectiveIncomingSound(preferences, threadPref)
    if (!preferences.notificationSoundEnabled) {
      return EffectiveNotificationSound(
        soundEnabled = false,
        toneId = resolved.toneId,
        customUri = resolved.customUri,
        displayLabel = resolved.displayLabel,
        isConversationOverride = resolved.isConversationOverride,
      )
    }
    return EffectiveNotificationSound(
      soundEnabled = true,
      toneId = resolved.toneId,
      customUri = resolved.customUri,
      displayLabel = resolved.displayLabel,
      isConversationOverride = resolved.isConversationOverride,
    )
  }

  internal fun resolveIncomingChannelId(
    useSystemChannelSound: Boolean,
    vibrate: Boolean,
  ): String =
    when {
      useSystemChannelSound && vibrate -> CHANNEL_INCOMING_SMS
      useSystemChannelSound && !vibrate -> CHANNEL_INCOMING_SMS_NO_VIBRATE
      !useSystemChannelSound && vibrate -> CHANNEL_INCOMING_SMS_SILENT
      else -> CHANNEL_INCOMING_SMS_MUTED
    }

  internal fun resolveSoundUriForChannel(
    context: Context,
    toneId: String,
    customToneUri: String,
  ): Uri? {
    if (customToneUri.isNotBlank()) {
      val parsed = runCatching { Uri.parse(customToneUri) }.getOrNull()
      if (parsed != null) return parsed
    }
    if (toneId.isNotBlank() && !ReceivedToneOption.isCustomStorage(toneId)) {
      val option = ReceivedToneOption.fromId(toneId)
      if (option != ReceivedToneOption.DEFAULT) {
        return Uri.parse("android.resource://${context.packageName}/${option.rawResId}")
      }
    }
    return null
  }

  internal fun resolveOrCreateSoundChannelId(
    context: Context,
    soundEnabled: Boolean,
    onlyAlertOnce: Boolean,
    vibrate: Boolean,
    toneId: String,
    customToneUri: String,
  ): String {
    val useSystemChannelSound = !onlyAlertOnce && soundEnabled
    if (!useSystemChannelSound) {
      return resolveIncomingChannelId(useSystemChannelSound = false, vibrate = vibrate)
    }
    val customUri = resolveSoundUriForChannel(context, toneId, customToneUri)
      ?: return resolveIncomingChannelId(useSystemChannelSound = true, vibrate = vibrate)

    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
      return resolveIncomingChannelId(useSystemChannelSound = true, vibrate = vibrate)
    }

    val manager = context.getSystemService(NotificationManager::class.java)
      ?: return resolveIncomingChannelId(useSystemChannelSound = true, vibrate = vibrate)
    val hash = (customUri.toString().hashCode() and 0x7FFF_FFFF).toString(16)
    val channelId = "pd_incoming_sms_snd_${hash}_v${if (vibrate) 1 else 0}"
    if (manager.getNotificationChannel(channelId) == null) {
      val audioAttrs =
        AudioAttributes.Builder()
          .setUsage(AudioAttributes.USAGE_NOTIFICATION)
          .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
          .build()
      val label =
        if (toneId.isNotBlank() && !ReceivedToneOption.isCustomStorage(toneId)) {
          ReceivedToneOption.fromId(toneId).label
        } else {
          "Custom Audio"
        }
      val channel =
        NotificationChannel(
            channelId,
            "${context.getString(R.string.notification_channel_sms_name)} ($label)",
            NotificationManager.IMPORTANCE_HIGH,
          )
          .apply {
            description = context.getString(R.string.notification_channel_sms_desc)
            enableVibration(vibrate)
            if (vibrate) vibrationPattern = longArrayOf(0L, 220L, 100L, 220L)
            enableLights(true)
            lightColor = android.graphics.Color.CYAN
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            setSound(customUri, audioAttrs)
            setShowBadge(true)
          }
      manager.createNotificationChannel(channel)
    }
    return channelId
  }

  fun ensureChannels(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val manager = context.getSystemService(NotificationManager::class.java) ?: return
      val defaultSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
      val audioAttrs =
        AudioAttributes.Builder()
          .setUsage(AudioAttributes.USAGE_NOTIFICATION)
          .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
          .build()

      fun buildSmsChannel(
        id: String,
        name: String,
        desc: String,
        withSound: Boolean,
        withVibrate: Boolean,
      ): NotificationChannel =
        NotificationChannel(id, name, NotificationManager.IMPORTANCE_HIGH).apply {
          description = desc
          enableVibration(withVibrate)
          if (withVibrate) {
            vibrationPattern = longArrayOf(0L, 220L, 100L, 220L)
          }
          enableLights(true)
          lightColor = android.graphics.Color.CYAN
          lockscreenVisibility = Notification.VISIBILITY_PRIVATE
          if (withSound) {
            setSound(defaultSound, audioAttrs)
          } else {
            setSound(null, null)
          }
          setShowBadge(true)
        }

      val smsDefault =
        buildSmsChannel(
          id = CHANNEL_INCOMING_SMS,
          name = context.getString(R.string.notification_channel_sms_name),
          desc = context.getString(R.string.notification_channel_sms_desc),
          withSound = true,
          withVibrate = true,
        )
      val smsNoVib =
        buildSmsChannel(
          id = CHANNEL_INCOMING_SMS_NO_VIBRATE,
          name = "${context.getString(R.string.notification_channel_sms_name)} (No Vibrate)",
          desc = context.getString(R.string.notification_channel_sms_desc),
          withSound = true,
          withVibrate = false,
        )
      val smsSilent =
        buildSmsChannel(
          id = CHANNEL_INCOMING_SMS_SILENT,
          name = "${context.getString(R.string.notification_channel_sms_name)} (Custom/Silent Audio)",
          desc = context.getString(R.string.notification_channel_sms_desc),
          withSound = false,
          withVibrate = true,
        )
      val smsMuted =
        buildSmsChannel(
          id = CHANNEL_INCOMING_SMS_MUTED,
          name = "${context.getString(R.string.notification_channel_sms_name)} (Visual Only)",
          desc = context.getString(R.string.notification_channel_sms_desc),
          withSound = false,
          withVibrate = false,
        )

      val deliveryChannel =
        NotificationChannel(
            CHANNEL_DELIVERY,
            context.getString(R.string.notification_channel_delivery_name),
            NotificationManager.IMPORTANCE_DEFAULT,
          )
          .apply { description = context.getString(R.string.notification_channel_delivery_desc) }

      val updateChannel =
        NotificationChannel(
            CHANNEL_APP_UPDATES,
            context.getString(R.string.notification_channel_updates_name),
            NotificationManager.IMPORTANCE_DEFAULT,
          )
          .apply {
            description = context.getString(R.string.notification_channel_updates_desc)
            setShowBadge(true)
          }

      val officialChannel =
        NotificationChannel(
            CHANNEL_OFFICIAL_ANNOUNCEMENTS,
            context.getString(R.string.notification_channel_official_name),
            NotificationManager.IMPORTANCE_DEFAULT,
          )
          .apply {
            description = context.getString(R.string.notification_channel_official_desc)
            setShowBadge(true)
          }

      val officialSilentChannel =
        NotificationChannel(
            CHANNEL_OFFICIAL_ANNOUNCEMENTS_SILENT,
            "${context.getString(R.string.notification_channel_official_name)} (Silent)",
            NotificationManager.IMPORTANCE_DEFAULT,
          )
          .apply {
            description = context.getString(R.string.notification_channel_official_desc)
            setSound(null, null)
            enableVibration(false)
            setShowBadge(true)
          }

      manager.createNotificationChannels(
        listOf(
          smsDefault,
          smsNoVib,
          smsSilent,
          smsMuted,
          deliveryChannel,
          updateChannel,
          officialChannel,
          officialSilentChannel,
        )
      )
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

  internal fun buildOpenConversationPendingIntent(
    context: Context,
    notificationId: Int,
    address: String,
    threadId: Long,
  ): PendingIntent {
    val openIntent =
      Intent(context, MainActivity::class.java).apply {
        action = Intent.ACTION_VIEW
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        data = Uri.parse("pdnotif://sms/${Uri.encode(address)}/$notificationId/open")
        putExtra(EXTRA_OPEN_ROUTE, ROUTE_CONVERSATION)
        putExtra(EXTRA_ADDRESS, address)
        putExtra(EXTRA_THREAD_ID, threadId)
      }
    return PendingIntent.getActivity(
      context,
      notificationId * 10,
      openIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }

  internal fun buildQuickReplyAction(
    context: Context,
    notificationId: Int,
    address: String,
    senderTitle: String,
    messagePreview: String,
    threadId: Long,
    subscriptionId: Int,
  ): NotificationCompat.Action {
    val remoteInput = RemoteInput.Builder(KEY_QUICK_REPLY).setLabel("Reply").build()
    val replyIntent =
      Intent(context, NotificationActionReceiver::class.java).apply {
        action = ACTION_QUICK_REPLY
        data = Uri.parse("pdnotif://sms/${Uri.encode(address)}/$notificationId/quick_reply")
        putExtra(EXTRA_ADDRESS, address)
        putExtra(EXTRA_THREAD_ID, threadId)
        putExtra(EXTRA_SENDER_TITLE, senderTitle)
        putExtra(EXTRA_MESSAGE_PREVIEW, messagePreview)
        putExtra(SmsEngine.EXTRA_SUBSCRIPTION_ID, subscriptionId)
      }
    val replyFlags =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
      } else {
        PendingIntent.FLAG_UPDATE_CURRENT
      }
    val replyPendingIntent =
      PendingIntent.getBroadcast(context, notificationId * 10 + 2, replyIntent, replyFlags)

    return NotificationCompat.Action.Builder(
        android.R.drawable.ic_menu_send,
        "Reply",
        replyPendingIntent,
      )
      .addRemoteInput(remoteInput)
      .setAllowGeneratedReplies(true)
      .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
      .setShowsUserInterface(false)
      .build()
  }

  fun postIncomingSmsNotification(
    context: Context,
    address: String,
    senderTitle: String,
    messagePreview: String,
    threadId: Long,
    showPreview: Boolean,
    vibrate: Boolean,
    soundEnabled: Boolean = true,
    toneId: String = "",
    customToneUri: String = "",
    subscriptionId: Int = -1,
    onlyAlertOnce: Boolean = false,
  ) {
    ensureChannels(context)
    if (!hasNotificationPermission(context)) return

    val notificationId = notificationIdForAddress(address)
    val openPendingIntent =
      buildOpenConversationPendingIntent(context, notificationId, address, threadId)

    val markReadIntent =
      Intent(context, NotificationActionReceiver::class.java).apply {
        action = ACTION_MARK_READ
        data = Uri.parse("pdnotif://sms/${Uri.encode(address)}/$notificationId/mark_read")
        putExtra(EXTRA_ADDRESS, address)
        putExtra(EXTRA_THREAD_ID, threadId)
      }
    val markReadPendingIntent =
      PendingIntent.getBroadcast(
        context,
        notificationId * 10 + 1,
        markReadIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val replyAction =
      buildQuickReplyAction(
        context = context,
        notificationId = notificationId,
        address = address,
        senderTitle = senderTitle,
        messagePreview = messagePreview,
        threadId = threadId,
        subscriptionId = subscriptionId,
      )

    val channelId =
      resolveOrCreateSoundChannelId(
        context = context,
        soundEnabled = soundEnabled,
        onlyAlertOnce = onlyAlertOnce,
        vibrate = vibrate,
        toneId = toneId,
        customToneUri = customToneUri,
      )

    val displayTitle = if (showPreview) senderTitle else "PD MESSAGES"
    val bodyText = if (showPreview) messagePreview else "New SMS message received"

    val mePerson = Person.Builder().setName("You").build()
    val senderPerson =
      Person.Builder()
        .setName(senderTitle)
        .setKey(Categorizer.matchKey(address).ifBlank { address })
        .build()

    val style: NotificationCompat.Style =
      if (showPreview) {
        NotificationCompat.MessagingStyle(mePerson)
          .addMessage(messagePreview, System.currentTimeMillis(), senderPerson)
      } else {
        NotificationCompat.BigTextStyle().bigText(bodyText)
      }

    val publicSummary =
      NotificationCompat.Builder(context, channelId)
        .setSmallIcon(R.drawable.ic_notification_pd)
        .setColor(android.graphics.Color.CYAN)
        .setContentTitle("PD MESSAGES")
        .setContentText("New SMS message received")
        .setCategory(NotificationCompat.CATEGORY_MESSAGE)
        .build()

    val builder =
      NotificationCompat.Builder(context, channelId)
        .setSmallIcon(R.drawable.ic_notification_pd)
        .setColor(android.graphics.Color.CYAN)
        .setContentTitle(displayTitle)
        .setContentText(bodyText)
        .setStyle(style)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setCategory(NotificationCompat.CATEGORY_MESSAGE)
        .setVisibility(
          if (showPreview) NotificationCompat.VISIBILITY_PUBLIC
          else NotificationCompat.VISIBILITY_PRIVATE
        )
        .setPublicVersion(publicSummary)
        .setGroup(GROUP_KEY_INCOMING_SMS)
        .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
        .setAutoCancel(true)
        .setOnlyAlertOnce(onlyAlertOnce)
        .setShowWhen(true)
        .setContentIntent(openPendingIntent)
        .addAction(
          NotificationCompat.Action.Builder(0, "Mark as read", markReadPendingIntent)
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_MARK_AS_READ)
            .setShowsUserInterface(false)
            .build()
        )
        .addAction(replyAction)

    if (!vibrate || onlyAlertOnce) {
      builder.setVibrate(longArrayOf(0L))
    }
    if (onlyAlertOnce || !soundEnabled) {
      builder.setSound(null)
      if (!vibrate) {
        builder.setSilent(true)
      }
    } else if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
      val legacyUri = resolveSoundUriForChannel(context, toneId, customToneUri)
      if (legacyUri != null) {
        builder.setSound(legacyUri)
      }
    }

    try {
      NotificationManagerCompat.from(context).notify(notificationId, builder.build())
      syncIncomingSummaryNotification(context, showPreview = showPreview)
    } catch (_: SecurityException) {
      // User revoked notification permission
    }
  }

  fun postQuickReplySuccessNotification(
    context: Context,
    address: String,
    senderTitle: String = address,
    previousIncomingPreview: String = "",
    threadId: Long,
    replyText: String,
    subscriptionId: Int = -1,
  ) {
    ensureChannels(context)
    if (!hasNotificationPermission(context)) return
    val notificationId = notificationIdForAddress(address)
    val openPendingIntent =
      buildOpenConversationPendingIntent(context, notificationId, address, threadId)
    val replyAction =
      buildQuickReplyAction(
        context = context,
        notificationId = notificationId,
        address = address,
        senderTitle = senderTitle,
        messagePreview = previousIncomingPreview,
        threadId = threadId,
        subscriptionId = subscriptionId,
      )

    val me = Person.Builder().setName("You").build()
    val senderPerson =
      Person.Builder()
        .setName(senderTitle)
        .setKey(Categorizer.matchKey(address).ifBlank { address })
        .build()

    val style = NotificationCompat.MessagingStyle(me).setConversationTitle(senderTitle)
    val now = System.currentTimeMillis()
    if (previousIncomingPreview.isNotBlank()) {
      style.addMessage(previousIncomingPreview, now - 1000L, senderPerson)
    }
    style.addMessage(replyText, now, me)

    val builder =
      NotificationCompat.Builder(context, CHANNEL_INCOMING_SMS_MUTED)
        .setSmallIcon(R.drawable.ic_notification_pd)
        .setColor(android.graphics.Color.CYAN)
        .setContentTitle(senderTitle)
        .setContentText("You: $replyText")
        .setStyle(style)
        .setCategory(NotificationCompat.CATEGORY_MESSAGE)
        .setPriority(NotificationCompat.PRIORITY_DEFAULT)
        .setGroup(GROUP_KEY_INCOMING_SMS)
        .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
        .setOnlyAlertOnce(true)
        .setSilent(true)
        .setAutoCancel(true)
        .setContentIntent(openPendingIntent)
        .addAction(replyAction)
    try {
      NotificationManagerCompat.from(context).notify(notificationId, builder.build())
      syncIncomingSummaryNotification(context, showPreview = true)
    } catch (_: SecurityException) {}
  }

  fun postQuickReplyFailureNotification(
    context: Context,
    address: String,
    senderTitle: String = address,
    previousIncomingPreview: String = "",
    threadId: Long,
    reason: String,
    showPreview: Boolean,
    vibrate: Boolean,
    subscriptionId: Int = -1,
  ) {
    ensureChannels(context)
    if (!hasNotificationPermission(context)) return
    val notificationId = notificationIdForAddress(address)
    val openPendingIntent =
      buildOpenConversationPendingIntent(context, notificationId, address, threadId)
    val replyAction =
      buildQuickReplyAction(
        context = context,
        notificationId = notificationId,
        address = address,
        senderTitle = senderTitle,
        messagePreview = previousIncomingPreview,
        threadId = threadId,
        subscriptionId = subscriptionId,
      )

    val detail = if (showPreview) reason else "Open PD MESSAGES to retry your reply."
    val channelId = resolveIncomingChannelId(useSystemChannelSound = false, vibrate = vibrate)
    val builder =
      NotificationCompat.Builder(context, channelId)
        .setSmallIcon(R.drawable.ic_notification_pd)
        .setColor(android.graphics.Color.RED)
        .setContentTitle("Reply to $senderTitle not sent")
        .setContentText(detail)
        .setStyle(NotificationCompat.BigTextStyle().bigText(detail))
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setCategory(NotificationCompat.CATEGORY_ERROR)
        .setGroup(GROUP_KEY_INCOMING_SMS)
        .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
        .setOnlyAlertOnce(true)
        .setAutoCancel(true)
        .setContentIntent(openPendingIntent)
        .addAction(replyAction)
    if (!vibrate) builder.setVibrate(longArrayOf(0L))
    try {
      NotificationManagerCompat.from(context).notify(notificationId, builder.build())
      syncIncomingSummaryNotification(context, showPreview = showPreview)
    } catch (_: SecurityException) {}
  }

  fun postDeliveryReportNotification(
    context: Context,
    recipientLabel: String,
    isEmulatorSimulated: Boolean = false,
  ) {
    ensureChannels(context)
    if (!hasNotificationPermission(context)) return

    val notificationId = 2_000_000 + ((recipientLabel.hashCode() and 0x3FFF_FFFF) % 500_000)
    val title = if (isEmulatorSimulated) "SMS Delivered (Emulator)" else "SMS Delivered"
    val body =
      if (isEmulatorSimulated) {
        "Emulator virtual modem simulated delivery for $recipientLabel (no real network sent)."
      } else {
        "Your message to $recipientLabel was confirmed delivered by carrier."
      }
    val builder =
      NotificationCompat.Builder(context, CHANNEL_DELIVERY)
        .setSmallIcon(R.drawable.ic_notification_pd)
        .setColor(android.graphics.Color.CYAN)
        .setContentTitle(title)
        .setContentText(body)
        .setPriority(NotificationCompat.PRIORITY_DEFAULT)
        .setAutoCancel(true)

    try {
      NotificationManagerCompat.from(context).notify(notificationId, builder.build())
    } catch (_: SecurityException) {}
  }

  fun postAppUpdateAvailableNotification(
    context: Context,
    versionDisplay: String,
    tagName: String,
    releaseTitle: String,
  ) {
    ensureChannels(context)
    if (!hasNotificationPermission(context)) return

    val openUpdateIntent =
      Intent(context, MainActivity::class.java).apply {
        action = Intent.ACTION_VIEW
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        data = Uri.parse("pdnotif://app_update/${Uri.encode(tagName)}")
        putExtra(EXTRA_OPEN_ROUTE, ROUTE_APPLICATION_UPDATE)
      }
    val openPendingIntent =
      PendingIntent.getActivity(
        context,
        APP_UPDATE_NOTIFICATION_ID,
        openUpdateIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val title = "PD MESSAGES Update Available"
    val body =
      releaseTitle.takeIf { it.isNotBlank() && it.contains(versionDisplay) }
        ?.let { "$it is ready to download and verify." }
        ?: "Version $versionDisplay is ready to download and verify."

    val builder =
      NotificationCompat.Builder(context, CHANNEL_APP_UPDATES)
        .setSmallIcon(R.drawable.ic_notification_pd)
        .setColor(android.graphics.Color.parseColor("#16A34A"))
        .setContentTitle(title)
        .setContentText(body)
        .setStyle(NotificationCompat.BigTextStyle().bigText(body))
        .setPriority(NotificationCompat.PRIORITY_DEFAULT)
        .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
        .setAutoCancel(true)
        .setContentIntent(openPendingIntent)
        .addAction(0, "View Update", openPendingIntent)

    try {
      NotificationManagerCompat.from(context).notify(APP_UPDATE_NOTIFICATION_ID, builder.build())
    } catch (_: SecurityException) {}
  }

  fun cancelAppUpdateNotification(context: Context) {
    NotificationManagerCompat.from(context).cancel(APP_UPDATE_NOTIFICATION_ID)
  }

  fun postOfficialAnnouncementNotification(
    context: Context,
    title: String,
    body: String,
    announcementId: String,
    soundEnabled: Boolean = true,
    vibrate: Boolean = true,
  ) {
    ensureChannels(context)
    if (!hasNotificationPermission(context)) return

    val openIntent =
      Intent(context, MainActivity::class.java).apply {
        action = Intent.ACTION_VIEW
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        data = Uri.parse("pdnotif://official/${Uri.encode(announcementId)}")
        putExtra(EXTRA_OPEN_ROUTE, ROUTE_OFFICIAL_ANNOUNCEMENTS)
      }
    val openPendingIntent =
      PendingIntent.getActivity(
        context,
        OFFICIAL_ANNOUNCEMENT_NOTIFICATION_ID,
        openIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val channelId = if (soundEnabled) CHANNEL_OFFICIAL_ANNOUNCEMENTS else CHANNEL_OFFICIAL_ANNOUNCEMENTS_SILENT
    val builder =
      NotificationCompat.Builder(context, channelId)
        .setSmallIcon(R.drawable.ic_notification_pd)
        .setColor(android.graphics.Color.parseColor("#2563EB"))
        .setContentTitle("PD MESSAGES OFFICIAL: $title")
        .setContentText(body)
        .setStyle(NotificationCompat.BigTextStyle().bigText(body))
        .setPriority(NotificationCompat.PRIORITY_DEFAULT)
        .setCategory(NotificationCompat.CATEGORY_STATUS)
        .setAutoCancel(true)
        .setContentIntent(openPendingIntent)

    if (!soundEnabled) {
      builder.setSound(null)
      if (!vibrate) {
        builder.setSilent(true)
      }
    }

    try {
      NotificationManagerCompat.from(context).notify(OFFICIAL_ANNOUNCEMENT_NOTIFICATION_ID, builder.build())
    } catch (_: SecurityException) {}
  }

  fun cancelOfficialAnnouncementNotification(context: Context) {
    NotificationManagerCompat.from(context).cancel(OFFICIAL_ANNOUNCEMENT_NOTIFICATION_ID)
  }

  fun cancelConversationNotification(context: Context, address: String) {
    NotificationManagerCompat.from(context).cancel(notificationIdForAddress(address))
    syncIncomingSummaryNotification(context)
  }

  private fun syncIncomingSummaryNotification(context: Context, showPreview: Boolean = true) {
    val systemManager = context.getSystemService(NotificationManager::class.java) ?: return
    val childNotifications =
      systemManager.activeNotifications.filter { sbn ->
        sbn.id != SUMMARY_NOTIFICATION_ID_INCOMING_SMS &&
          sbn.notification.group == GROUP_KEY_INCOMING_SMS
      }

    if (childNotifications.size < 2) {
      NotificationManagerCompat.from(context).cancel(SUMMARY_NOTIFICATION_ID_INCOMING_SMS)
      return
    }

    val openInboxIntent =
      Intent(context, MainActivity::class.java).apply {
        action = Intent.ACTION_MAIN
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
      }
    val openInboxPendingIntent =
      PendingIntent.getActivity(
        context,
        SUMMARY_NOTIFICATION_ID_INCOMING_SMS,
        openInboxIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val allowPreviewInSummary =
      showPreview &&
        childNotifications.none { it.notification.visibility == Notification.VISIBILITY_PRIVATE }

    val inboxStyle =
      NotificationCompat.InboxStyle()
        .setBigContentTitle("${childNotifications.size} active conversations")
        .setSummaryText("PD MESSAGES")

    childNotifications.sortedByDescending { it.postTime }.take(5).forEach { sbn ->
      val extras = sbn.notification.extras
      val title = extras?.getCharSequence(NotificationCompat.EXTRA_TITLE)?.toString().orEmpty()
      val text = extras?.getCharSequence(NotificationCompat.EXTRA_TEXT)?.toString().orEmpty()
      val line =
        if (allowPreviewInSummary && title.isNotBlank() && text.isNotBlank() && title != "PD MESSAGES") {
          "$title: $text"
        } else {
          "New SMS message received"
        }
      inboxStyle.addLine(line)
    }

    val summaryBuilder =
      NotificationCompat.Builder(context, CHANNEL_INCOMING_SMS_MUTED)
        .setSmallIcon(R.drawable.ic_notification_pd)
        .setColor(android.graphics.Color.CYAN)
        .setContentTitle("PD MESSAGES")
        .setContentText("${childNotifications.size} conversations with unread activity")
        .setStyle(inboxStyle)
        .setNumber(childNotifications.size)
        .setCategory(NotificationCompat.CATEGORY_MESSAGE)
        .setGroup(GROUP_KEY_INCOMING_SMS)
        .setGroupSummary(true)
        .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
        .setSilent(true)
        .setOnlyAlertOnce(true)
        .setAutoCancel(true)
        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        .setContentIntent(openInboxPendingIntent)

    try {
      NotificationManagerCompat.from(context).notify(SUMMARY_NOTIFICATION_ID_INCOMING_SMS, summaryBuilder.build())
    } catch (_: SecurityException) {}
  }
}
