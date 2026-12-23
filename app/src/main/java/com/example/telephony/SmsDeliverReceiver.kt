package com.example.telephony

import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import android.provider.Telephony
import com.example.PdMessagesApp
import com.example.audio.MessageTonePlayer
import com.example.audio.ReceivedToneOption
import com.example.data.local.FilteredMessageEntity
import com.example.data.local.MessageReactionEntity
import com.example.data.local.MessageReplyMetaEntity
import com.example.data.local.PdDatabase
import com.example.data.local.PreferencesRepository
import com.example.domain.Categorizer
import com.example.domain.ReactionProtocol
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

          val resolvedThreadIdFallback =
            try {
              Telephony.Threads.getOrCreateThreadId(appContext, sender)
            } catch (_: Throwable) {
              sender.hashCode().toLong()
            }
          val contactName = lookupContactName(appContext, sender) ?: sender
          val decoded = ReplyProtocol.decodeIncomingBody(fullBody)

          // 1. Compatible PD MESSAGES reaction protocol packet (silent metadata transport)
          if (ReactionProtocol.isRawPdReactionPayload(fullBody)) {
            val packet = ReactionProtocol.parsePdReactionPacket(fullBody)
            if (packet != null) {
              runCatching {
                db.threadPreferenceDao().setPdReactionCompatible(normalizedKey, resolvedThreadIdFallback, true)
                val candidates = loadCandidateMessagesForReaction(appContext, db, normalizedKey)
                val matched =
                  ReactionProtocol.findBestMatchingTargetMessage(
                    snippet = packet.targetSnippet,
                    candidates = candidates,
                    reactionTimestamp = timestamp,
                    targetTimestampHint = packet.targetTimestamp,
                  )
                if (matched != null) {
                  when (packet.op) {
                    ReactionProtocol.ReactionOp.SET -> {
                      val eventId = "rx_pd_${normalizedKey}_${timestamp}_${packet.emoji}"
                      db.messageReactionDao().applyReactionEvent(
                        MessageReactionEntity(
                          eventId = eventId,
                          messageTrackingKey = matched.trackingKey,
                          messageProviderId = matched.id,
                          threadId = matched.threadId.takeIf { it > 0 } ?: resolvedThreadIdFallback,
                          addressKey = normalizedKey,
                          reactorKey = normalizedKey,
                          reactorName = contactName,
                          emoji = packet.emoji,
                          isFromMe = false,
                          targetPreview = packet.targetSnippet,
                          timestamp = timestamp,
                          sourceProtocol = "PD_REACT_V1",
                          deliveryState = "RECEIVED_PD",
                        )
                      )
                    }
                    ReactionProtocol.ReactionOp.REMOVE -> {
                      db.messageReactionDao().applyRemoveReaction(
                        messageTrackingKey = matched.trackingKey,
                        reactorKey = normalizedKey,
                        timestamp = timestamp,
                      )
                    }
                  }
                }
              }
            }
            (appContext as? PdMessagesApp)?.let { app ->
              runCatching { app.smsRepository.refreshFromProvider() }
            }
            continue
          }

          // 2. Incoming readable SMS fallback reaction from external SMS apps
          val parsedFallbackReaction = ReactionProtocol.parseReactionSms(decoded.displayBody, contactName)
          if (parsedFallbackReaction != null) {
            val matched =
              runCatching {
                val candidates = loadCandidateMessagesForReaction(appContext, db, normalizedKey)
                ReactionProtocol.findBestMatchingTargetMessage(
                  snippet = parsedFallbackReaction.targetSnippet,
                  candidates = candidates,
                  reactionTimestamp = timestamp,
                )
              }.getOrNull()
            if (matched != null) {
              runCatching {
                val eventId = "rx_sms_${normalizedKey}_${timestamp}_${parsedFallbackReaction.emoji}"
                db.messageReactionDao().applyReactionEvent(
                  MessageReactionEntity(
                    eventId = eventId,
                    messageTrackingKey = matched.trackingKey,
                    messageProviderId = matched.id,
                    threadId = matched.threadId.takeIf { it > 0 } ?: resolvedThreadIdFallback,
                    addressKey = normalizedKey,
                    reactorKey = normalizedKey,
                    reactorName = parsedFallbackReaction.reactorName,
                    emoji = parsedFallbackReaction.emoji,
                    isFromMe = false,
                    targetPreview = parsedFallbackReaction.targetSnippet,
                    timestamp = timestamp,
                    sourceProtocol = "SMS_FALLBACK",
                    deliveryState = "RECEIVED_FALLBACK",
                  )
                )
              }
              (appContext as? PdMessagesApp)?.let { app ->
                runCatching { app.smsRepository.refreshFromProvider() }
              }
              continue
            }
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
            threadId = resolvedThreadIdFallback
          }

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
          val inChatSound = NotificationHelper.resolveEffectiveInChatSound(prefs, threadPref)
          val deliverySound = NotificationHelper.resolveNotificationSoundForDelivery(prefs, threadPref)

          ActiveChatTracker.emitIncomingSms(
            senderAddress = sender,
            timestamp = timestamp,
            isMuted = isMuted,
            context = appContext,
            effectiveToneId = inChatSound.toneId,
            effectiveCustomUri = inChatSound.customUri,
          )
          (appContext as? PdMessagesApp)?.let { app ->
            runCatching { app.smsRepository.refreshFromProvider() }
          }

          val isActiveChat = ActiveChatTracker.isConversationVisibleToUser(appContext, sender)
          if (prefs.notificationsEnabled && !isMuted && !isActiveChat) {
            val isCustomUriSound = deliverySound.customUri.isNotBlank()
            NotificationHelper.postIncomingSmsNotification(
              context = appContext,
              address = sender,
              senderTitle = contactName,
              messagePreview = decoded.displayBody,
              threadId = threadId,
              showPreview = prefs.notificationShowPreview,
              vibrate = prefs.notificationVibrate,
              soundEnabled = deliverySound.soundEnabled,
              toneId = deliverySound.toneId,
              customToneUri = deliverySound.customUri,
              subscriptionId = subId,
            )
            // Keep pre-O custom fallback clean when channel sound isn't natively played
            if (deliverySound.soundEnabled && isCustomUriSound && android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.O) {
              MessageTonePlayer.playCustomIncomingNotificationTone(
                context = appContext,
                customUri = deliverySound.customUri,
                eventKey = "${normalizedKey}|$timestamp",
              )
            }
          }
        }
        }
      } finally {
        pendingResult.finish()
      }
    }
  }

  private suspend fun loadCandidateMessagesForReaction(
    context: Context,
    db: PdDatabase,
    normalizedKey: String,
  ): List<com.example.domain.ChatMessage> {
    val result = mutableListOf<com.example.domain.ChatMessage>()
    runCatching {
      val projection =
        arrayOf(
          Telephony.Sms._ID,
          Telephony.Sms.THREAD_ID,
          Telephony.Sms.ADDRESS,
          Telephony.Sms.BODY,
          Telephony.Sms.DATE,
          Telephony.Sms.TYPE,
        )
      context.contentResolver
        .query(
          Telephony.Sms.CONTENT_URI,
          projection,
          null,
          null,
          "${Telephony.Sms.DATE} DESC",
        )
        ?.use { c ->
          val idIdx = c.getColumnIndex(Telephony.Sms._ID)
          val threadIdx = c.getColumnIndex(Telephony.Sms.THREAD_ID)
          val addrIdx = c.getColumnIndex(Telephony.Sms.ADDRESS)
          val bodyIdx = c.getColumnIndex(Telephony.Sms.BODY)
          val dateIdx = c.getColumnIndex(Telephony.Sms.DATE)
          val typeIdx = c.getColumnIndex(Telephony.Sms.TYPE)
          while (c.moveToNext() && result.size < 200) {
            val addr = if (addrIdx >= 0) c.getString(addrIdx).orEmpty() else ""
            if (Categorizer.matchKey(addr) != normalizedKey) continue
            val rawId = if (idIdx >= 0) c.getLong(idIdx) else -1L
            val ts = if (dateIdx >= 0) c.getLong(dateIdx) else 0L
            val type = if (typeIdx >= 0) c.getInt(typeIdx) else Telephony.Sms.MESSAGE_TYPE_INBOX
            val body = ReplyProtocol.decodeIncomingBody(if (bodyIdx >= 0) c.getString(bodyIdx).orEmpty() else "").displayBody
            result.add(
              com.example.domain.ChatMessage(
                id = rawId,
                trackingKey = if (rawId > 0) "sms_$rawId" else "rx_${normalizedKey}_$ts",
                threadId = if (threadIdx >= 0) c.getLong(threadIdx) else -1L,
                address = addr,
                body = body,
                timestamp = ts,
                isOutgoing = type != Telephony.Sms.MESSAGE_TYPE_INBOX,
                isRead = true,
                status = if (type == Telephony.Sms.MESSAGE_TYPE_INBOX) com.example.domain.MessageStatus.RECEIVED else com.example.domain.MessageStatus.SENT,
              )
            )
          }
        }
    }
    db.localMessageStatusDao()
      .observeAllOnce()
      .filter { Categorizer.matchKey(it.address) == normalizedKey }
      .forEach { local ->
        val dup = result.any { local.smsProviderId > 0 && it.id == local.smsProviderId }
        if (!dup) {
          result.add(
            com.example.domain.ChatMessage(
              id = local.smsProviderId,
              trackingKey = local.trackingKey,
              threadId = local.threadId,
              address = local.address,
              body = local.displayBody,
              timestamp = local.timestamp,
              isOutgoing = local.isOutgoing,
              isRead = true,
              status = com.example.domain.MessageStatus.fromStorage(local.status),
            )
          )
        }
      }
    return result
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
