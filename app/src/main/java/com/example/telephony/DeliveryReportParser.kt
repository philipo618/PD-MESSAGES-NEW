package com.example.telephony

import android.app.Activity
import android.content.Intent
import android.provider.Telephony
import android.telephony.SmsMessage

sealed class ParsedDeliveryReport {
  data class ConfirmedDelivered(
    val tpStatus: Int,
    val format: String,
    val statusDescription: String,
  ) : ParsedDeliveryReport()

  data class CarrierPending(
    val tpStatus: Int,
    val detail: String,
  ) : ParsedDeliveryReport()

  data class CarrierFailedOrUnavailable(
    val tpStatus: Int,
    val detail: String,
    val isPermanentFailure: Boolean = false,
  ) : ParsedDeliveryReport()

  data class InvalidOrMissingPdu(
    val detail: String,
  ) : ParsedDeliveryReport()
}

/**
 * Validates Android SMS delivery-report PendingIntent callbacks by extracting and inspecting
 * the actual 3GPP / 3GPP2 status-report PDU instead of blindly trusting RESULT_OK.
 */
object DeliveryReportParser {

  fun parseIntent(resultCode: Int, intent: Intent): ParsedDeliveryReport {
    val pdu = intent.getByteArrayExtra("pdu")
    val format = intent.getStringExtra("format")
    return parse(resultCode = resultCode, pdu = pdu, format = format)
  }

  fun parse(resultCode: Int, pdu: ByteArray?, format: String?): ParsedDeliveryReport {
    if (resultCode != Activity.RESULT_OK) {
      return ParsedDeliveryReport.CarrierFailedOrUnavailable(
        tpStatus = -1,
        detail = "Carrier delivery callback failed (resultCode=$resultCode).",
      )
    }

    if (pdu == null || pdu.isEmpty()) {
      return ParsedDeliveryReport.InvalidOrMissingPdu(
        "Delivery callback received without a carrier status-report PDU; real network delivery cannot be verified."
      )
    }

    val formatsToTry =
      when {
        !format.isNullOrBlank() -> listOf(format)
        else -> listOf("3gpp", "3gpp2")
      }

    var parsedMsg: SmsMessage? = null
    var resolvedFormat = format.orEmpty()
    for (candidateFormat in formatsToTry) {
      val msg =
        try {
          SmsMessage.createFromPdu(pdu, candidateFormat)
        } catch (_: Throwable) {
          null
        }
      if (msg != null) {
        parsedMsg = msg
        resolvedFormat = candidateFormat
        break
      }
    }

    if (parsedMsg == null) {
      return ParsedDeliveryReport.InvalidOrMissingPdu(
        "Carrier status-report PDU could not be decoded (format=${format ?: "unknown"})."
      )
    }

    if (!parsedMsg.isStatusReportMessage) {
      return ParsedDeliveryReport.InvalidOrMissingPdu(
        "Received PDU is not a carrier SMS-STATUS-REPORT; delivery cannot be confirmed."
      )
    }

    val tpStatus = parsedMsg.status
    val tpHex = "0x${(tpStatus and 0xFF).toString(16).uppercase().padStart(2, '0')}"

    return classifyStatusCode(tpStatus = tpStatus, tpHex = tpHex, format = resolvedFormat)
  }

  internal fun classifyStatusCode(
    tpStatus: Int,
    tpHex: String = "0x${(tpStatus and 0xFF).toString(16).uppercase().padStart(2, '0')}",
    format: String = "3gpp",
  ): ParsedDeliveryReport {
    val is3gpp2 = format.equals("3gpp2", ignoreCase = true)
    if (is3gpp2) {
      val errorClass = (tpStatus ushr 16) and 0xFF
      val statusCode = tpStatus and 0xFF
      return when {
        errorClass == 0 && statusCode == 0 -> {
          ParsedDeliveryReport.ConfirmedDelivered(
            tpStatus = tpStatus,
            format = format,
            statusDescription = "Carrier 3GPP2 status-report confirmed delivery (status=0x00).",
          )
        }
        errorClass == 2 -> {
          ParsedDeliveryReport.CarrierPending(
            tpStatus = tpStatus,
            detail = "Carrier 3GPP2 SMSC delivery still pending/retrying (errorClass=2, status=$tpHex).",
          )
        }
        errorClass == 3 || tpStatus >= Telephony.Sms.STATUS_FAILED -> {
          ParsedDeliveryReport.CarrierFailedOrUnavailable(
            tpStatus = tpStatus,
            detail = "Carrier 3GPP2 reported undeliverable message (errorClass=$errorClass, status=$tpHex).",
            isPermanentFailure = true,
          )
        }
        else -> {
          ParsedDeliveryReport.CarrierFailedOrUnavailable(
            tpStatus = tpStatus,
            detail = "Carrier 3GPP2 could not confirm delivery (errorClass=$errorClass, status=$tpHex).",
            isPermanentFailure = false,
          )
        }
      }
    }

    return when {
      tpStatus == Telephony.Sms.STATUS_COMPLETE -> {
        ParsedDeliveryReport.ConfirmedDelivered(
          tpStatus = tpStatus,
          format = format,
          statusDescription = "Carrier status-report PDU confirmed delivery (TP-ST=$tpHex).",
        )
      }
      tpStatus in 32..63 -> {
        // 3GPP TS 23.040 0x20..0x3F: Temporary error, SMSC is still attempting transfer.
        ParsedDeliveryReport.CarrierPending(
          tpStatus = tpStatus,
          detail = "Carrier SMSC delivery still pending/retrying (TP-ST=$tpHex).",
        )
      }
      tpStatus >= Telephony.Sms.STATUS_FAILED -> {
        // 3GPP TS 23.040 0x40..0x7F: Permanent error or cancelled.
        ParsedDeliveryReport.CarrierFailedOrUnavailable(
          tpStatus = tpStatus,
          detail = "Carrier reported undeliverable message (TP-ST=$tpHex).",
          isPermanentFailure = true,
        )
      }
      else -> {
        // e.g. 0x01 (forwarded, SC unable to confirm) or 0x02 (replaced by SC)
        ParsedDeliveryReport.CarrierFailedOrUnavailable(
          tpStatus = tpStatus,
          detail = "Carrier SMSC could not confirm delivery to handset (TP-ST=$tpHex).",
          isPermanentFailure = false,
        )
      }
    }
  }
}
