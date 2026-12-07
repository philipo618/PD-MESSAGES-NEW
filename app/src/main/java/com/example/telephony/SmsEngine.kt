package com.example.telephony

import android.Manifest
import android.app.PendingIntent
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Telephony
import android.telephony.SmsManager
import androidx.core.content.ContextCompat
import com.example.data.local.LocalMessageStatusDao
import com.example.data.local.LocalMessageStatusEntity
import com.example.data.local.MessageReplyMetaDao
import com.example.data.local.MessageReplyMetaEntity
import com.example.domain.Categorizer
import com.example.domain.MessageStatus
import com.example.domain.ReplyProtocol
import com.example.domain.ReplyTarget
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed class SmsSendResult {
  data class Dispatched(
    val trackingKey: String,
    val subscriptionId: Int,
    val isEmulatorSimulated: Boolean = false,
  ) : SmsSendResult()

  data class Rejected(
    val reason: String,
    val isDuplicateIgnored: Boolean = false,
  ) : SmsSendResult()
}

class SmsEngine(
  private val context: Context,
  private val simManager: SimManager,
  private val localStatusDao: LocalMessageStatusDao,
  private val replyMetaDao: MessageReplyMetaDao,
) {

  companion object {
    const val ACTION_SMS_SENT = "com.example.ACTION_SMS_SENT"
    const val ACTION_SMS_DELIVERED = "com.example.ACTION_SMS_DELIVERED"
    const val EXTRA_TRACKING_KEY = "extra_tracking_key"
    const val EXTRA_PROVIDER_URI = "extra_provider_uri"
    const val EXTRA_PART_INDEX = "extra_part_index"
    const val EXTRA_TOTAL_PARTS = "extra_total_parts"
    const val EXTRA_RECIPIENT = "extra_recipient"
    const val EXTRA_SUBSCRIPTION_ID = "extra_subscription_id"

    private val pendingRequestCounter = AtomicInteger(10_000)
    private const val DUPLICATE_COOLDOWN_MS = 2_000L
    private val inFlightSignatures = ConcurrentHashMap.newKeySet<String>()
    private val recentSendSignatures = ConcurrentHashMap<String, Long>()
    private val seenOperationNonces = ConcurrentHashMap<String, Long>()

    internal fun nextPendingIntentRequestCode(): Int {
      return pendingRequestCounter.updateAndGet { current ->
        if (current >= 1_900_000_000) 10_000 else current + 1
      }
    }

    internal fun buildUniqueStatusUri(
      trackingKey: String,
      action: String,
      partIndex: Int,
    ): Uri = Uri.parse("pdstatus://$trackingKey/${Uri.encode(action)}/$partIndex")
  }

  fun hasSendSmsPermission(): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) ==
      PackageManager.PERMISSION_GRANTED

  fun hasReadSmsPermission(): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) ==
      PackageManager.PERMISSION_GRANTED

  suspend fun sendSms(
    recipient: String,
    rawBody: String,
    preferredSubId: Int,
    requestDeliveryReport: Boolean,
    replyTarget: ReplyTarget? = null,
    @Suppress("UNUSED_PARAMETER") usePdReplyMetadata: Boolean = false,
    @Suppress("UNUSED_PARAMETER") includePlainTextFallback: Boolean = true,
    overrideTrackingKey: String? = null,
    operationNonce: String? = null,
  ): SmsSendResult =
    withContext(Dispatchers.IO) {
      val cleanRecipient = recipient.trim()
      if (!Categorizer.isValidRecipient(cleanRecipient)) {
        return@withContext SmsSendResult.Rejected(
          "Invalid recipient number. Please enter a valid phone number or shortcode."
        )
      }
      if (rawBody.isBlank()) {
        return@withContext SmsSendResult.Rejected("Message text cannot be empty.")
      }
      if (!hasSendSmsPermission()) {
        return@withContext SmsSendResult.Rejected(
          "SMS permission is required to send messages over your mobile network."
        )
      }

      if (!operationNonce.isNullOrBlank()) {
        val prev = seenOperationNonces.putIfAbsent(operationNonce, System.currentTimeMillis())
        if (prev != null) {
          return@withContext SmsSendResult.Rejected(
            reason = "Duplicate send request ignored.",
            isDuplicateIgnored = true,
          )
        }
        if (seenOperationNonces.size > 200) {
          val cutoff = System.currentTimeMillis() - 60_000L
          seenOperationNonces.entries.removeIf { it.value < cutoff }
        }
      }

      val encoded =
        ReplyProtocol.encodeOutgoingReply(
          userText = rawBody,
          replyTarget = replyTarget,
          usePdMetadata = false,
          includePlainTextFallback = true,
        )

      val signature =
        if (!overrideTrackingKey.isNullOrBlank()) {
          "tx:$overrideTrackingKey"
        } else {
          "${Categorizer.matchKey(cleanRecipient)}::${encoded.wireBody.hashCode()}"
        }

      if (!inFlightSignatures.add(signature)) {
        return@withContext SmsSendResult.Rejected(
          reason = "Message is already being sent.",
          isDuplicateIgnored = true,
        )
      }

      try {
        val nowCheck = System.currentTimeMillis()
        if (overrideTrackingKey.isNullOrBlank()) {
          val lastSent = recentSendSignatures[signature]
          if (lastSent != null && (nowCheck - lastSent) < DUPLICATE_COOLDOWN_MS) {
            return@withContext SmsSendResult.Rejected(
              reason = "Duplicate tap ignored while message is dispatching.",
              isDuplicateIgnored = true,
            )
          }
        }

        val simResolution = simManager.resolveSendingSubscription(preferredSubId)
        val resolved =
          when (simResolution) {
            is SimResolutionResult.Ready -> simResolution
            is SimResolutionResult.Unavailable ->
              return@withContext SmsSendResult.Rejected(simResolution.reason)
          }
        val effectiveSubId = resolved.subscriptionId

        val smsManager = getSmsManagerForSub(effectiveSubId)
        val parts =
          try {
            smsManager.divideMessage(encoded.wireBody)
          } catch (_: Throwable) {
            arrayListOf(encoded.wireBody)
          }
        val totalParts = parts.size.coerceAtLeast(1)

        val now = System.currentTimeMillis()
        val trackingKey =
          overrideTrackingKey?.takeIf { it.isNotBlank() }
            ?: "tx_${now}_${UUID.randomUUID().toString().replace("-", "").take(12)}"

      var providerUri: Uri? = null
      var providerMsgId = -1L
      var threadId = -1L

      if (DefaultSmsHelper.isDefaultSmsApp(context)) {
        try {
          val values =
            ContentValues().apply {
              put(Telephony.Sms.ADDRESS, cleanRecipient)
              put(Telephony.Sms.BODY, encoded.wireBody)
              put(Telephony.Sms.DATE, now)
              put(Telephony.Sms.READ, 1)
              put(Telephony.Sms.SEEN, 1)
              put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_QUEUED)
              put(
                Telephony.Sms.STATUS,
                if (requestDeliveryReport) Telephony.Sms.STATUS_PENDING else Telephony.Sms.STATUS_NONE,
              )
              if (effectiveSubId > 0) {
                put(Telephony.Sms.SUBSCRIPTION_ID, effectiveSubId)
              }
            }
          providerUri = context.contentResolver.insert(Telephony.Sms.Outbox.CONTENT_URI, values)
          providerMsgId = providerUri?.lastPathSegment?.toLongOrNull() ?: -1L
          if (providerMsgId > 0) {
            threadId = queryThreadIdForSms(providerMsgId)
          }
        } catch (_: Throwable) {
          providerUri = null
        }
      }

      if (threadId <= 0) {
        threadId =
          try {
            Telephony.Threads.getOrCreateThreadId(context, cleanRecipient)
          } catch (_: Throwable) {
            cleanRecipient.hashCode().toLong()
          }
      }

      localStatusDao.upsert(
        LocalMessageStatusEntity(
          trackingKey = trackingKey,
          smsProviderId = providerMsgId,
          threadId = threadId,
          address = cleanRecipient,
          displayBody = encoded.displayBody,
          wireBody = encoded.wireBody,
          timestamp = now,
          isOutgoing = true,
          status = MessageStatus.SENDING.name,
          subscriptionId = effectiveSubId,
          errorDetail =
            if (resolved.isEmulatorSimulated) {
              "Dispatched via Android Emulator virtual modem (not sent over a real carrier network)."
            } else {
              null
            },
          totalParts = totalParts,
          sentPartsMask = 0L,
          deliveredPartsMask = 0L,
          isEmulatorSimulated = resolved.isEmulatorSimulated,
          simSlotIndex = resolved.sim?.slotIndex ?: -1,
          simDisplayLabel = resolved.sim?.shortLabel.orEmpty(),
        )
      )

      if (replyTarget != null) {
        val metaKey = if (providerMsgId > 0) "sms_$providerMsgId" else trackingKey
        replyMetaDao.upsert(
          MessageReplyMetaEntity(
            messageKey = metaKey,
            threadId = threadId,
            replyToMessageId = replyTarget.messageId,
            replyToSender = replyTarget.senderLabel,
            replyToSnippet = ReplyProtocol.sanitizeSnippet(replyTarget.originalBody),
            isPdProtocolReply = encoded.isPdProtocol,
          )
        )
      }

      return@withContext try {
        if (totalParts <= 1) {
          val sentPi =
            buildStatusPendingIntent(
              action = ACTION_SMS_SENT,
              trackingKey = trackingKey,
              providerUri = providerUri?.toString(),
              recipient = cleanRecipient,
              subscriptionId = effectiveSubId,
              partIndex = 0,
              totalParts = 1,
            )
          val deliveryPi =
            if (requestDeliveryReport) {
              buildStatusPendingIntent(
                action = ACTION_SMS_DELIVERED,
                trackingKey = trackingKey,
                providerUri = providerUri?.toString(),
                recipient = cleanRecipient,
                subscriptionId = effectiveSubId,
                partIndex = 0,
                totalParts = 1,
              )
            } else {
              null
            }
          smsManager.sendTextMessage(cleanRecipient, null, encoded.wireBody, sentPi, deliveryPi)
        } else {
          val sentIntents = ArrayList<PendingIntent>(totalParts)
          val deliveryIntents =
            if (requestDeliveryReport) ArrayList<PendingIntent>(totalParts) else null
          for (i in 0 until totalParts) {
            sentIntents.add(
              buildStatusPendingIntent(
                action = ACTION_SMS_SENT,
                trackingKey = trackingKey,
                providerUri = providerUri?.toString(),
                recipient = cleanRecipient,
                subscriptionId = effectiveSubId,
                partIndex = i,
                totalParts = totalParts,
              )
            )
            if (deliveryIntents != null) {
              deliveryIntents.add(
                buildStatusPendingIntent(
                  action = ACTION_SMS_DELIVERED,
                  trackingKey = trackingKey,
                  providerUri = providerUri?.toString(),
                  recipient = cleanRecipient,
                  subscriptionId = effectiveSubId,
                  partIndex = i,
                  totalParts = totalParts,
                )
              )
            }
          }
          smsManager.sendMultipartTextMessage(
            cleanRecipient,
            null,
            parts,
            sentIntents,
            deliveryIntents,
          )
        }

        recentSendSignatures[signature] = System.currentTimeMillis()
        if (recentSendSignatures.size > 200) {
          val cutoff = System.currentTimeMillis() - 10_000L
          recentSendSignatures.entries.removeIf { it.value < cutoff }
        }

        SmsSendResult.Dispatched(
          trackingKey = trackingKey,
          subscriptionId = effectiveSubId,
          isEmulatorSimulated = resolved.isEmulatorSimulated,
        )
      } catch (e: Throwable) {
        val errorMsg = e.localizedMessage ?: "Failed to submit SMS to mobile network."
        localStatusDao.updateStatus(
          trackingKey = trackingKey,
          status = MessageStatus.FAILED.name,
          errorDetail = errorMsg,
        )
        markProviderFailed(providerUri)
        SmsSendResult.Rejected(errorMsg)
      }
      } finally {
        inFlightSignatures.remove(signature)
      }
    }

  /**
   * Sends either a compatible PD reaction packet or an external SMS readable reaction fallback over
   * cellular SMS WITHOUT inserting any visible outgoing message into `local_message_status` or
   * `Telephony.Sms` (so sender's conversation shows only the inline reaction overlay).
   */
  suspend fun sendSilentReactionTransportSms(
    recipient: String,
    wireBody: String,
    preferredSubId: Int,
    operationNonce: String? = null,
  ): SmsSendResult =
    withContext(Dispatchers.IO) {
      val cleanRecipient = recipient.trim()
      if (!Categorizer.isValidRecipient(cleanRecipient)) {
        return@withContext SmsSendResult.Rejected("Invalid recipient number.")
      }
      if (wireBody.isBlank()) {
        return@withContext SmsSendResult.Rejected("Reaction payload cannot be empty.")
      }
      if (!hasSendSmsPermission()) {
        return@withContext SmsSendResult.Rejected(
          "SMS permission is required to send reaction updates over your mobile network."
        )
      }
      if (!operationNonce.isNullOrBlank()) {
        val prev = seenOperationNonces.putIfAbsent(operationNonce, System.currentTimeMillis())
        if (prev != null) {
          return@withContext SmsSendResult.Rejected(
            reason = "Duplicate reaction dispatch ignored.",
            isDuplicateIgnored = true,
          )
        }
      }

      val simResolution = simManager.resolveSendingSubscription(preferredSubId)
      val resolved =
        when (simResolution) {
          is SimResolutionResult.Ready -> simResolution
          is SimResolutionResult.Unavailable ->
            return@withContext SmsSendResult.Rejected(simResolution.reason)
        }

      val effectiveSubId = resolved.subscriptionId
      val smsManager = getSmsManagerForSub(effectiveSubId)
      val trackingKey = "rxtx_${System.currentTimeMillis()}_${UUID.randomUUID().toString().replace("-", "").take(10)}"

      return@withContext try {
        val parts =
          try {
            smsManager.divideMessage(wireBody)
          } catch (_: Throwable) {
            arrayListOf(wireBody)
          }
        if (parts.size <= 1) {
          smsManager.sendTextMessage(cleanRecipient, null, wireBody, null, null)
        } else {
          smsManager.sendMultipartTextMessage(cleanRecipient, null, parts, null, null)
        }
        SmsSendResult.Dispatched(
          trackingKey = trackingKey,
          subscriptionId = effectiveSubId,
          isEmulatorSimulated = resolved.isEmulatorSimulated,
        )
      } catch (e: Throwable) {
        SmsSendResult.Rejected(e.localizedMessage ?: "Failed to send reaction SMS.")
      }
    }

  private fun getSmsManagerForSub(subId: Int): SmsManager {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      val base = context.getSystemService(SmsManager::class.java)
      if (subId > 0) base.createForSubscriptionId(subId) else base
    } else {
      @Suppress("DEPRECATION")
      if (subId > 0) SmsManager.getSmsManagerForSubscriptionId(subId) else SmsManager.getDefault()
    }
  }

  internal fun buildStatusPendingIntent(
    action: String,
    trackingKey: String,
    providerUri: String?,
    recipient: String,
    subscriptionId: Int,
    partIndex: Int,
    totalParts: Int,
  ): PendingIntent {
    val requestCode = nextPendingIntentRequestCode()
    val intent =
      Intent(context, SmsStatusReceiver::class.java).apply {
        `package` = context.packageName
        this.action = action
        // Unique URI prevents Intent.filterEquals() PendingIntent collisions across messages/parts
        this.data = buildUniqueStatusUri(trackingKey, action, partIndex)
        putExtra(EXTRA_TRACKING_KEY, trackingKey)
        putExtra(EXTRA_PROVIDER_URI, providerUri)
        putExtra(EXTRA_RECIPIENT, recipient)
        putExtra(EXTRA_SUBSCRIPTION_ID, subscriptionId)
        putExtra(EXTRA_PART_INDEX, partIndex)
        putExtra(EXTRA_TOTAL_PARTS, totalParts)
      }
    // Explicit PendingIntent MUST use FLAG_MUTABLE on Android 12+ so Android Telephony's
    // PendingIntent.send(..., fillInIntent) can deliver "pdu", "format", and "errorCode" extras.
    val flags =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_MUTABLE
      } else {
        PendingIntent.FLAG_ONE_SHOT
      }
    return PendingIntent.getBroadcast(
      context,
      requestCode,
      intent,
      flags,
    )
  }

  private fun queryThreadIdForSms(smsId: Long): Long {
    return try {
      context.contentResolver
        .query(
          Telephony.Sms.CONTENT_URI,
          arrayOf(Telephony.Sms.THREAD_ID),
          "${Telephony.Sms._ID} = ?",
          arrayOf(smsId.toString()),
          null,
        )
        ?.use { cursor ->
          if (cursor.moveToFirst()) cursor.getLong(0) else -1L
        } ?: -1L
    } catch (_: Throwable) {
      -1L
    }
  }

  private fun markProviderFailed(providerUri: Uri?) {
    if (providerUri == null || !DefaultSmsHelper.isDefaultSmsApp(context)) return
    try {
      val values =
        ContentValues().apply {
          put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_FAILED)
          put(Telephony.Sms.STATUS, Telephony.Sms.STATUS_FAILED)
        }
      context.contentResolver.update(providerUri, values, null, null)
    } catch (_: Throwable) {}
  }
}
