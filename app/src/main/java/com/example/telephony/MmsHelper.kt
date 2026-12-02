package com.example.telephony

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Parcelable
import android.telephony.CarrierConfigManager
import android.telephony.SmsManager
import androidx.core.content.ContextCompat

data class CarrierMmsCapability(
  val isMmsEnabled: Boolean,
  val isGroupMmsEnabled: Boolean,
  val recipientLimit: Int, // -1 if carrier does not advertise a numeric limit
  val maxMessageSizeBytes: Int,
) {
  fun canSendGroupMmsTo(memberCount: Int): Boolean {
    if (!isMmsEnabled || !isGroupMmsEnabled) return false
    if (recipientLimit > 0 && memberCount > recipientLimit) return false
    return true
  }

  fun limitationReason(memberCount: Int): String? {
    if (!isMmsEnabled) {
      return "MMS is disabled by the current carrier/SIM configuration."
    }
    if (!isGroupMmsEnabled) {
      return "Group MMS is not enabled by the active carrier/SIM configuration. Use Group SMS (Individual) instead."
    }
    if (recipientLimit > 0 && memberCount > recipientLimit) {
      return "Carrier Group MMS supports up to $recipientLimit recipients on this SIM, but this group has $memberCount members. Switch this group to Group SMS (Individual) to message all $memberCount members without dropping anyone."
    }
    return null
  }
}

object MmsHelper {

  fun inspectCarrierCapability(context: Context, subscriptionId: Int): CarrierMmsCapability {
    var mmsEnabled = true
    var groupMmsEnabled = true
    var recipientLimit = -1
    var maxMessageSize = 300 * 1024

    try {
      val smsMgr = getSmsManagerForSub(context, subscriptionId)
      val values: Bundle? = smsMgr?.carrierConfigValues
      if (values != null) {
        if (values.containsKey(SmsManager.MMS_CONFIG_MMS_ENABLED)) {
          mmsEnabled = values.getBoolean(SmsManager.MMS_CONFIG_MMS_ENABLED, true)
        }
        if (values.containsKey(SmsManager.MMS_CONFIG_GROUP_MMS_ENABLED)) {
          groupMmsEnabled = values.getBoolean(SmsManager.MMS_CONFIG_GROUP_MMS_ENABLED, true)
        }
        if (values.containsKey(SmsManager.MMS_CONFIG_RECIPIENT_LIMIT)) {
          val lim = values.getInt(SmsManager.MMS_CONFIG_RECIPIENT_LIMIT, -1)
          if (lim > 0 && lim < Int.MAX_VALUE) recipientLimit = lim
        }
        if (values.containsKey(SmsManager.MMS_CONFIG_MAX_MESSAGE_SIZE)) {
          val size = values.getInt(SmsManager.MMS_CONFIG_MAX_MESSAGE_SIZE, maxMessageSize)
          if (size > 0) maxMessageSize = size
        }
      }
    } catch (_: Throwable) {}

    // Fallback/supplement via CarrierConfigManager when READ_PHONE_STATE is granted
    if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) ==
      PackageManager.PERMISSION_GRANTED
    ) {
      try {
        val ccm = context.getSystemService(CarrierConfigManager::class.java)
        val bundle =
          if (subscriptionId > 0) ccm?.getConfigForSubId(subscriptionId)
          else null
        if (bundle != null) {
          if (bundle.containsKey(CarrierConfigManager.KEY_MMS_MMS_ENABLED_BOOL)) {
            mmsEnabled = bundle.getBoolean(CarrierConfigManager.KEY_MMS_MMS_ENABLED_BOOL, mmsEnabled)
          }
          if (bundle.containsKey(CarrierConfigManager.KEY_MMS_GROUP_MMS_ENABLED_BOOL)) {
            groupMmsEnabled =
              bundle.getBoolean(CarrierConfigManager.KEY_MMS_GROUP_MMS_ENABLED_BOOL, groupMmsEnabled)
          }
          if (bundle.containsKey(CarrierConfigManager.KEY_MMS_RECIPIENT_LIMIT_INT)) {
            val lim = bundle.getInt(CarrierConfigManager.KEY_MMS_RECIPIENT_LIMIT_INT, -1)
            if (lim > 0 && lim < Int.MAX_VALUE) recipientLimit = lim
          }
          if (bundle.containsKey(CarrierConfigManager.KEY_MMS_MAX_MESSAGE_SIZE_INT)) {
            val size = bundle.getInt(CarrierConfigManager.KEY_MMS_MAX_MESSAGE_SIZE_INT, maxMessageSize)
            if (size > 0) maxMessageSize = size
          }
        }
      } catch (_: Throwable) {}
    }

    return CarrierMmsCapability(
      isMmsEnabled = mmsEnabled,
      isGroupMmsEnabled = groupMmsEnabled,
      recipientLimit = recipientLimit,
      maxMessageSizeBytes = maxMessageSize,
    )
  }

  /**
   * Builds an explicit system MMS composer handoff Intent preserving the full recipient list,
   * optional body text, and optional attachment URI. Never silently drops recipients.
   */
  fun buildGroupMmsHandoffIntent(
    recipients: List<String>,
    body: String,
    attachmentUri: Uri? = null,
    attachmentMimeType: String? = null,
  ): Intent {
    val cleanRecipients = recipients.map { it.trim() }.filter { it.isNotBlank() }
    val joinedAddresses = cleanRecipients.joinToString(";")
    return if (attachmentUri != null) {
      Intent(Intent.ACTION_SEND).apply {
        type = attachmentMimeType?.takeIf { it.isNotBlank() } ?: "*/*"
        putExtra("address", joinedAddresses)
        if (body.isNotBlank()) {
          putExtra(Intent.EXTRA_TEXT, body)
          putExtra("sms_body", body)
        }
        putExtra(Intent.EXTRA_STREAM, attachmentUri as Parcelable)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
    } else {
      Intent(Intent.ACTION_SENDTO, Uri.parse("mmsto:${Uri.encode(joinedAddresses)}")).apply {
        putExtra("address", joinedAddresses)
        if (body.isNotBlank()) {
          putExtra("sms_body", body)
          putExtra(Intent.EXTRA_TEXT, body)
        }
      }
    }
  }

  private fun getSmsManagerForSub(context: Context, subId: Int): SmsManager? {
    return try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val base = context.getSystemService(SmsManager::class.java)
        if (subId > 0) base?.createForSubscriptionId(subId) else base
      } else {
        @Suppress("DEPRECATION")
        if (subId > 0) SmsManager.getSmsManagerForSubscriptionId(subId) else SmsManager.getDefault()
      }
    } catch (_: Throwable) {
      null
    }
  }
}
