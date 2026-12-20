package com.example.telephony

import android.content.Intent
import android.net.Uri

sealed interface PdLaunchTarget {
  data class OpenConversation(
    val address: String,
    val threadId: Long = -1L,
    val initialDraft: String = "",
  ) : PdLaunchTarget

  data class OpenNewMessage(val initialDraft: String = "") : PdLaunchTarget

  data class OpenShareTarget(val payload: ShareContentParser.ParsedSharePayload) : PdLaunchTarget

  data class OpenDialNumber(val phoneNumber: String) : PdLaunchTarget

  data object OpenDialpad : PdLaunchTarget

  data object OpenApplicationUpdate : PdLaunchTarget

  data object OpenOfficialAnnouncements : PdLaunchTarget
}

object PdDeepLinkParser {

  private val SMS_SCHEMES = setOf("sms", "smsto", "mms", "mmsto")

  fun parseIntent(intent: Intent?, context: android.content.Context? = null): PdLaunchTarget? {
    if (intent == null) return null

    val openRoute = intent.getStringExtra(NotificationHelper.EXTRA_OPEN_ROUTE)
    if (openRoute == NotificationHelper.ROUTE_APPLICATION_UPDATE) {
      return PdLaunchTarget.OpenApplicationUpdate
    }
    if (openRoute == NotificationHelper.ROUTE_OFFICIAL_ANNOUNCEMENTS) {
      return PdLaunchTarget.OpenOfficialAnnouncements
    }

    val extraAddr = intent.getStringExtra(NotificationHelper.EXTRA_ADDRESS)?.trim()
    val extraThread = intent.getLongExtra(NotificationHelper.EXTRA_THREAD_ID, -1L)
    if (!extraAddr.isNullOrBlank()) {
      return PdLaunchTarget.OpenConversation(address = extraAddr, threadId = extraThread)
    }

    val draftFromExtra =
      intent.getStringExtra(Intent.EXTRA_TEXT)
        ?: intent.getStringExtra("sms_body")
        ?: ""

    val data: Uri? = intent.data
    val scheme = data?.scheme?.lowercase()
    if (scheme in SMS_SCHEMES) {
      val rawSpecific = data?.schemeSpecificPart.orEmpty()
      val recipientPart = rawSpecific.substringBefore("?").trim()
      val decodedRecipient = runCatching { Uri.decode(recipientPart) }.getOrDefault(recipientPart).trim()
      val primaryRecipient =
        decodedRecipient
          .split(',', ';')
          .map { it.trim() }
          .firstOrNull { it.isNotBlank() }
          .orEmpty()

      val queryBody = extractBodyFromQuery(rawSpecific) ?: draftFromExtra
      return if (primaryRecipient.isNotBlank()) {
        PdLaunchTarget.OpenConversation(
          address = primaryRecipient,
          threadId = -1L,
          initialDraft = queryBody,
        )
      } else {
        PdLaunchTarget.OpenNewMessage(initialDraft = queryBody)
      }
    }

    val fallbackPhone =
      intent.getStringExtra("address")?.trim()
        ?: intent.getStringExtra(Intent.EXTRA_PHONE_NUMBER)?.trim()
    if (!fallbackPhone.isNullOrBlank()) {
      return PdLaunchTarget.OpenConversation(
        address = fallbackPhone,
        threadId = extraThread,
        initialDraft = draftFromExtra,
      )
    }

    if (scheme == "tel" || intent.action == Intent.ACTION_DIAL) {
      val rawNumber = data?.schemeSpecificPart?.trim().orEmpty()
      val decoded = runCatching { Uri.decode(rawNumber) }.getOrDefault(rawNumber).trim()
      return if (decoded.isNotBlank()) {
        PdLaunchTarget.OpenDialNumber(decoded)
      } else {
        PdLaunchTarget.OpenDialpad
      }
    }

    if (intent.action == Intent.ACTION_SEND || intent.action == Intent.ACTION_SEND_MULTIPLE) {
      val payload = ShareContentParser.parseIntent(intent, context)
      return PdLaunchTarget.OpenShareTarget(payload)
    }

    return null
  }

  private fun extractBodyFromQuery(schemeSpecificPart: String): String? {
    val query = schemeSpecificPart.substringAfter("?", "")
    if (query.isBlank()) return null
    val pairs = query.split("&")
    for (pair in pairs) {
      val key = pair.substringBefore("=").lowercase()
      if (key == "body" || key == "sms_body") {
        val rawVal = pair.substringAfter("=", "")
        return runCatching { Uri.decode(rawVal) }.getOrDefault(rawVal)
      }
    }
    return null
  }
}
