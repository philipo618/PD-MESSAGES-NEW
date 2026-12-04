package com.example.telephony

import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import android.provider.Telephony
import com.example.PdMessagesApp
import com.example.data.local.FilteredMessageEntity
import com.example.data.local.MessageReplyMetaEntity
import com.example.data.local.PdDatabase
import com.example.data.local.PreferencesRepository
import com.example.domain.Categorizer
import com.example.domain.ReplyProtocol
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class SmsDeliverReceiver : BroadcastReceiver() {

  companion object {
    // Deduplicate SMS_DELIVER vs SMS_RECEIVED within a short window
    private val recentFingerprints = ConcurrentHashMap<String, Long>()
  }

  override fun onReceive(context: Context, intent: Intent) {
    val action = intent.action ?: return
    val isDeliver = action == Telephony.Sms.Intents.SMS_DELIVER_ACTION
    val isReceived = action == Telephony.Sms.Intents.SMS_RECEIVED_ACTION
    if (!isDeliver && !isReceived) return

    val isDefaultSms = DefaultSmsHelper.isDefaultSmsApp(context)
    // If we ARE the default SMS app, Android delivers both SMS_DELIVER and SMS_RECEIVED;
    // process only SMS_DELIVER to prevent duplicate handling.
    if (isDefaultSms && isReceived) return
    // If we are NOT the default SMS app, only process SMS_RECEIVED.
    if (!isDefaultSms && isDeliver) return

    val smsParts = Telephony.Sms.Intents.getMessagesFromIntent(intent)
    if (smsParts.isNullOrEmpty()) return

    val pendingResult = goAsync()
    val appContext = context.applicationContext

    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
      try {
        withTimeoutOrNull(8_500L) {
          val groupedBySender = LinkedHashMap<String, MutableList<android.telephony.SmsMessage>>()
          for (part in smsParts) {
            val sender = part.displayOriginatingAddress ?: part.originatingAddress ?: "Unknown"
            groupedBySender.getOrPut(sender) { mutableListOf() }.add(part)
          }

          val appInstance = appContext as? PdMessagesApp
          val db = appInstance?.database ?: PdDatabase.getInstance(appContext)
          val prefs =
            (appInstance?.preferencesRepository ?: PreferencesRepository(appContext))
              .preferencesFlow
              .first()

        for ((sender, parts) in groupedBySender) {
          val fullBody = parts.joinToString(separator = "") { it.displayMessageBody ?: it.messageBody ?: "" }
          val timestamp = parts.firstOrNull()?.timestampMillis?.takeIf { it > 0 } ?: System.currentTimeMillis()
          val subId =
            intent.getIntExtra(
              android.telephony.SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX,
              intent.getIntExtra("subscription", -1),
            )

          val fingerprint = "${Categorizer.matchKey(sender)}|${timestamp / 2000}|${fullBody.hashCode()}"
          val now = System.currentTimeMillis()
          recentFingerprints.entries.removeIf { now - it.value > 15_000L }
          if (recentFingerprints.putIfAbsent(fingerprint, now) != null) {
            continue
          }

          val normalizedKey = Categorizer.matchKey(sender)
          val isBlocked = db.blockedNumberDao().isBlocked(normalizedKey)
          if (isBlocked) {
            db.filteredMessageDao().insert(
              FilteredMessageEntity(
                senderAddress = sender,
                normalizedKey = normalizedKey,
                body = fullBody,
                timestamp = timestamp,
                reason = "Sender is in local Blocked Numbers list",
              )
            )
            continue
          }

          var insertedId = -1L
          var threadId = -1L
          if (isDefaultSms) {
            try {
              val values =
                ContentValues().apply {
                  put(Telephony.Sms.ADDRESS, sender)
                  put(Telephony.Sms.BODY, fullBody)
                  put(Telephony.Sms.DATE, timestamp)
                  put(Telephony.Sms.DATE_SENT, timestamp)
                  put(Telephony.Sms.READ, 0)
                  put(Telephony.Sms.SEEN, 0)
                  put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_INBOX)
                  if (subId > 0) put(Telephony.Sms.SUBSCRIPTION_ID, subId)
                }
              val uri = appContext.contentResolver.insert(Telephony.Sms.Inbox.CONTENT_URI, values)
              insertedId = uri?.lastPathSegment?.toLongOrNull() ?: -1L
              if (insertedId > 0) {
                appContext.contentResolver
                  .query(
                    Telephony.Sms.CONTENT_URI,
                    arrayOf(Telephony.Sms.THREAD_ID),
                    "${Telephony.Sms._ID} = ?",
                    arrayOf(insertedId.toString()),
                    null,
                  )
                  ?.use { c -> if (c.moveToFirst()) threadId = c.getLong(0) }
              }
            } catch (_: Throwable) {}
          }

          if (threadId <= 0) {
            threadId =
              try {
                Telephony.Threads.getOrCreateThreadId(appContext, sender)
              } catch (_: Throwable) {
                sender.hashCode().toLong()
              }
          }

          val decoded = ReplyProtocol.decodeIncomingBody(fullBody)
          if (decoded.replyToSnippet != null) {
            val metaKey =
              if (insertedId > 0) "sms_$insertedId" else "rx_${normalizedKey}_$timestamp"
            db.messageReplyMetaDao().upsert(
              MessageReplyMetaEntity(
                messageKey = metaKey,
                threadId = threadId,
                replyToMessageId = decoded.replyToMessageId ?: -1L,
                replyToSender = sender,
                replyToSnippet = decoded.replyToSnippet,
                isPdProtocolReply = decoded.isPdProtocolReply,
              )
            )
          }

          val threadPref = db.threadPreferenceDao().getByKey(normalizedKey)
          val isMuted = threadPref?.isMuted == true

          ActiveChatTracker.emitIncomingSms(
            senderAddress = sender,
            timestamp = timestamp,
            isMuted = isMuted,
          )
          (appContext as? PdMessagesApp)?.let { app ->
            runCatching { app.smsRepository.refreshFromProvider() }
          }

          val isActiveChat = ActiveChatTracker.isChatActive(sender)
          if (prefs.notificationsEnabled && !isMuted && !isActiveChat) {
            val contactName = lookupContactName(appContext, sender) ?: sender
            NotificationHelper.postIncomingSmsNotification(
              context = appContext,
              address = sender,
              senderTitle = contactName,
              messagePreview = decoded.displayBody,
              threadId = threadId,
              showPreview = prefs.notificationShowPreview,
              vibrate = prefs.notificationVibrate,
              soundEnabled = prefs.inChatIncomingSoundEnabled,
              toneId = prefs.receivedToneId,
              customToneUri = prefs.receivedToneCustomUri,
              subscriptionId = subId,
            )
          }
        }
        }
      } finally {
        pendingResult.finish()
      }
    }
  }

  private fun lookupContactName(context: Context, phone: String): String? {
    return try {
      val uri =
        Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(phone))
      context.contentResolver
        .query(uri, arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)
        ?.use { cursor ->
          if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    } catch (_: Throwable) {
      null
    }
  }
}
