package com.example.telephony

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Telephony
import android.telephony.SmsManager
import androidx.room.withTransaction
import com.example.data.local.PdDatabase
import com.example.data.local.PreferencesRepository
import com.example.domain.MessageStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class SmsStatusReceiver : BroadcastReceiver() {

  override fun onReceive(context: Context, intent: Intent) {
    val action = intent.action ?: return
    val trackingKey = intent.getStringExtra(SmsEngine.EXTRA_TRACKING_KEY) ?: return
    val dataHost = intent.data?.host
    if (!dataHost.isNullOrBlank() && dataHost != trackingKey) {
      // Mismatched callback URI; reject to guarantee unrelated callbacks never mutate another message.
      return
    }

    val providerUriStr = intent.getStringExtra(SmsEngine.EXTRA_PROVIDER_URI)
    val recipient = intent.getStringExtra(SmsEngine.EXTRA_RECIPIENT).orEmpty()
    val partIndex = intent.getIntExtra(SmsEngine.EXTRA_PART_INDEX, 0).coerceAtLeast(0)
    val totalParts = intent.getIntExtra(SmsEngine.EXTRA_TOTAL_PARTS, 1).coerceAtLeast(1)
    val radioErrorCode = intent.getIntExtra("errorCode", -1)
    val result = resultCode

    val pendingResult = goAsync()
    val appContext = context.applicationContext

    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
      try {
        withTimeoutOrNull(8_500L) {
          processStatusCallback(
            appContext = appContext,
            action = action,
            trackingKey = trackingKey,
            providerUriStr = providerUriStr,
            recipient = recipient,
            partIndex = partIndex,
            totalParts = totalParts,
            resultCode = result,
            radioErrorCode = radioErrorCode,
            intent = intent,
          )
        }
      } finally {
        pendingResult.finish()
      }
    }
  }

  internal suspend fun processStatusCallback(
    appContext: Context,
    action: String,
    trackingKey: String,
    providerUriStr: String?,
    recipient: String,
    partIndex: Int,
    totalParts: Int,
    resultCode: Int,
    radioErrorCode: Int,
    intent: Intent,
  ) {
    val db = PdDatabase.getInstance(appContext)
    val statusDao = db.localMessageStatusDao()
    val providerUri = providerUriStr?.let { runCatching { Uri.parse(it) }.getOrNull() }
    val isDefault = DefaultSmsHelper.isDefaultSmsApp(appContext)

    when (action) {
      SmsEngine.ACTION_SMS_SENT -> {
        var shouldMarkProviderSent = false
        var shouldMarkProviderFailed = false
        var propagatedStatus: MessageStatus? = null
        var propagatedDetail: String? = null

        db.withTransaction {
          val existing = statusDao.getByTrackingKey(trackingKey) ?: return@withTransaction
          val expectedTotal = maxOf(existing.totalParts, totalParts).coerceAtLeast(1)
          val partBit = partBitFor(partIndex, expectedTotal)
          val existingStatus = MessageStatus.fromStorage(existing.status)

          if (resultCode == Activity.RESULT_OK) {
            // Never overwrite FAILED or already DELIVERED
            if (existingStatus == MessageStatus.FAILED ||
              existingStatus == MessageStatus.DELIVERED
            ) {
              return@withTransaction
            }

            val updatedSentMask = existing.sentPartsMask or partBit
            val allPartsSent = hasAllParts(updatedSentMask, expectedTotal)
            val nextStatus =
              if (allPartsSent) MessageStatus.SENT else MessageStatus.SENDING
            val nextDetail =
              if (allPartsSent) {
                if (existing.isEmulatorSimulated) {
                  "Sent via Android Emulator virtual modem (not transmitted over a real carrier network)."
                } else {
                  null
                }
              } else {
                val sentCount = java.lang.Long.bitCount(updatedSentMask)
                "Sending part $sentCount of $expectedTotal…"
              }

            statusDao.updatePartProgress(
              trackingKey = trackingKey,
              status = nextStatus.name,
              errorDetail = nextDetail,
              deliveryTimestamp = existing.deliveryTimestamp,
              sentPartsMask = updatedSentMask,
              deliveredPartsMask = existing.deliveredPartsMask,
            )
            shouldMarkProviderSent = allPartsSent
            propagatedStatus = nextStatus
            propagatedDetail = nextDetail
          } else {
            val errorDetail = mapSmsError(resultCode, radioErrorCode)
            statusDao.updatePartProgress(
              trackingKey = trackingKey,
              status = MessageStatus.FAILED.name,
              errorDetail = errorDetail,
              deliveryTimestamp = null,
              sentPartsMask = existing.sentPartsMask,
              deliveredPartsMask = existing.deliveredPartsMask,
            )
            shouldMarkProviderFailed = true
            propagatedStatus = MessageStatus.FAILED
            propagatedDetail = errorDetail
          }
        }

        propagatedStatus?.let { st ->
          GroupAndBulkStatusSync.propagateTrackingStatus(
            db = db,
            trackingKey = trackingKey,
            status = st,
            errorDetail = propagatedDetail,
          )
        }

        if (isDefault && providerUri != null) {
          if (shouldMarkProviderFailed) {
            updateProvider(providerUri, appContext) {
              put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_FAILED)
              put(Telephony.Sms.STATUS, Telephony.Sms.STATUS_FAILED)
              put(Telephony.Sms.ERROR_CODE, if (radioErrorCode >= 0) radioErrorCode else resultCode)
            }
          } else if (shouldMarkProviderSent) {
            updateProvider(providerUri, appContext) {
              put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_SENT)
            }
          }
        }
      }

      SmsEngine.ACTION_SMS_DELIVERED -> {
        val report = DeliveryReportParser.parseIntent(resultCode, intent)
        var notifyFullDelivery = false
        var isEmulatorSimulated = false
        var providerStatusUpdate: Int? = null
        var propagatedStatus: MessageStatus? = null
        var propagatedDetail: String? = null
        var propagatedDeliveredAt: Long? = null

        db.withTransaction {
          val existing = statusDao.getByTrackingKey(trackingKey) ?: return@withTransaction
          isEmulatorSimulated = existing.isEmulatorSimulated
          val existingStatus = MessageStatus.fromStorage(existing.status)
          if (existingStatus == MessageStatus.FAILED) {
            return@withTransaction
          }

          val expectedTotal = maxOf(existing.totalParts, totalParts).coerceAtLeast(1)
          val partBit = partBitFor(partIndex, expectedTotal)

          when (report) {
            is ParsedDeliveryReport.ConfirmedDelivered -> {
              val updatedDeliveredMask = existing.deliveredPartsMask or partBit
              val allPartsDelivered = hasAllParts(updatedDeliveredMask, expectedTotal)
              if (allPartsDelivered) {
                val deliveredAt = existing.deliveryTimestamp ?: System.currentTimeMillis()
                val detail =
                  if (existing.isEmulatorSimulated) {
                    "Virtual delivery report simulated by Android Emulator (${report.statusDescription})"
                  } else {
                    report.statusDescription
                  }
                statusDao.updatePartProgress(
                  trackingKey = trackingKey,
                  status = MessageStatus.DELIVERED.name,
                  errorDetail = detail,
                  deliveryTimestamp = deliveredAt,
                  sentPartsMask = existing.sentPartsMask,
                  deliveredPartsMask = updatedDeliveredMask,
                )
                providerStatusUpdate = Telephony.Sms.STATUS_COMPLETE
                notifyFullDelivery = existingStatus != MessageStatus.DELIVERED
                propagatedStatus = MessageStatus.DELIVERED
                propagatedDetail = detail
                propagatedDeliveredAt = deliveredAt
              } else {
                val deliveredCount = java.lang.Long.bitCount(updatedDeliveredMask)
                val nextStatus =
                  if (existingStatus == MessageStatus.DELIVERED) MessageStatus.DELIVERED
                  else MessageStatus.SENT
                val partialDetail =
                  "Carrier confirmed delivery for $deliveredCount of $expectedTotal parts; awaiting remaining parts."
                statusDao.updatePartProgress(
                  trackingKey = trackingKey,
                  status = nextStatus.name,
                  errorDetail = partialDetail,
                  deliveryTimestamp = null,
                  sentPartsMask = existing.sentPartsMask,
                  deliveredPartsMask = updatedDeliveredMask,
                )
                propagatedStatus = nextStatus
                propagatedDetail = partialDetail
              }
            }

            is ParsedDeliveryReport.CarrierPending -> {
              // Carrier SMSC is still retrying; keep DELIVERED if already complete, otherwise show PENDING.
              if (existingStatus == MessageStatus.DELIVERED) {
                return@withTransaction
              }
              statusDao.updatePartProgress(
                trackingKey = trackingKey,
                status = MessageStatus.PENDING.name,
                errorDetail = report.detail,
                deliveryTimestamp = null,
                sentPartsMask = existing.sentPartsMask,
                deliveredPartsMask = existing.deliveredPartsMask,
              )
              providerStatusUpdate = Telephony.Sms.STATUS_PENDING
              propagatedStatus = MessageStatus.PENDING
              propagatedDetail = report.detail
            }

            is ParsedDeliveryReport.CarrierFailedOrUnavailable -> {
              if (existingStatus == MessageStatus.DELIVERED) {
                return@withTransaction
              }
              val nextLocalStatus =
                if (report.isPermanentFailure) MessageStatus.FAILED else MessageStatus.UNCONFIRMED
              statusDao.updatePartProgress(
                trackingKey = trackingKey,
                status = nextLocalStatus.name,
                errorDetail = report.detail,
                deliveryTimestamp = null,
                sentPartsMask = existing.sentPartsMask,
                deliveredPartsMask = existing.deliveredPartsMask,
              )
              providerStatusUpdate =
                if (report.isPermanentFailure) Telephony.Sms.STATUS_FAILED else Telephony.Sms.STATUS_NONE
              propagatedStatus = nextLocalStatus
              propagatedDetail = report.detail
            }

            is ParsedDeliveryReport.InvalidOrMissingPdu -> {
              if (existingStatus == MessageStatus.DELIVERED) {
                return@withTransaction
              }
              statusDao.updatePartProgress(
                trackingKey = trackingKey,
                status = MessageStatus.UNCONFIRMED.name,
                errorDetail = report.detail,
                deliveryTimestamp = null,
                sentPartsMask = existing.sentPartsMask,
                deliveredPartsMask = existing.deliveredPartsMask,
              )
              providerStatusUpdate = Telephony.Sms.STATUS_NONE
              propagatedStatus = MessageStatus.UNCONFIRMED
              propagatedDetail = report.detail
            }
          }
        }

        propagatedStatus?.let { st ->
          GroupAndBulkStatusSync.propagateTrackingStatus(
            db = db,
            trackingKey = trackingKey,
            status = st,
            errorDetail = propagatedDetail,
            deliveryTimestamp = propagatedDeliveredAt,
          )
        }

        val statusToWrite = providerStatusUpdate
        if (isDefault && providerUri != null && statusToWrite != null) {
          updateProvider(providerUri, appContext) {
            put(Telephony.Sms.STATUS, statusToWrite)
          }
        }

        if (notifyFullDelivery) {
          val prefs = PreferencesRepository(appContext).preferencesFlow.first()
          if (prefs.deliveryReportsEnabled && prefs.deliverySoundAlert) {
            NotificationHelper.postDeliveryReportNotification(
              context = appContext,
              recipientLabel = recipient.ifBlank { "recipient" },
              isEmulatorSimulated = isEmulatorSimulated,
            )
          }
        }
      }
    }
  }

  private fun updateProvider(
    uri: Uri,
    context: Context,
    block: ContentValues.() -> Unit,
  ) {
    try {
      val values = ContentValues().apply(block)
      context.contentResolver.update(uri, values, null, null)
    } catch (_: Throwable) {}
  }

  private fun partBitFor(partIndex: Int, totalParts: Int): Long {
    val clampedIndex = partIndex.coerceIn(0, minOf(totalParts - 1, 61))
    return 1L shl clampedIndex
  }

  private fun hasAllParts(mask: Long, totalParts: Int): Boolean {
    val effectiveParts = totalParts.coerceIn(1, 62)
    val expectedMask =
      if (effectiveParts == 62) (1L shl 62) - 1L else (1L shl effectiveParts) - 1L
    return (mask and expectedMask) == expectedMask
  }

  private fun mapSmsError(resultCode: Int, radioErrorCode: Int): String {
    val base =
      when (resultCode) {
        SmsManager.RESULT_ERROR_GENERIC_FAILURE -> "Carrier rejected message (generic failure)."
        SmsManager.RESULT_ERROR_RADIO_OFF -> "Cellular radio is off or Airplane Mode is active."
        SmsManager.RESULT_ERROR_NULL_PDU -> "Invalid SMS PDU data."
        SmsManager.RESULT_ERROR_NO_SERVICE -> "No mobile network service available."
        SmsManager.RESULT_ERROR_LIMIT_EXCEEDED -> "SMS rate limit exceeded by system."
        SmsManager.RESULT_ERROR_SHORT_CODE_NOT_ALLOWED -> "Short code SMS not allowed on this SIM."
        SmsManager.RESULT_ERROR_SHORT_CODE_NEVER_ALLOWED -> "Short code SMS blocked by user/carrier."
        else -> "SMS send failed (error code $resultCode)."
      }
    return if (radioErrorCode >= 0) "$base [radio errorCode=$radioErrorCode]" else base
  }
}
