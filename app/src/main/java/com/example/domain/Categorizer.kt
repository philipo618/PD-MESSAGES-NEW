package com.example.domain

/**
 * Provides seamless automatic message categorization into Contacts, Groups, and Alerts & OTP
 * without sending private SMS data off-device.
 */
object Categorizer {

  private val TRANSACTIONAL_KEYWORDS =
    listOf(
      "otp",
      "verification code",
      "verify",
      "passcode",
      "pin is",
      "one-time",
      "debited",
      "credited",
      "balance",
      "transaction",
      "mpesa",
      "m-pesa",
      "tigo pesa",
      "airtel money",
      "bank",
      "invoice",
      "receipt",
      "delivered",
      "tracking",
      "order #",
    )

  fun normalizePhone(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return ""
    val hasPlus = trimmed.startsWith("+")
    val digits = trimmed.filter { it.isDigit() }
    if (digits.isEmpty()) return trimmed.lowercase()
    return if (hasPlus) "+$digits" else digits
  }

  fun matchKey(raw: String): String {
    val digits = raw.filter { it.isDigit() }
    return if (digits.length >= 9) digits.takeLast(9) else raw.trim().lowercase()
  }

  fun isValidRecipient(raw: String): Boolean {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return false
    val digits = trimmed.filter { it.isDigit() }
    // Accepts shortcodes (>=3 digits) and international formats (+... up to 15 digits)
    val allowedChars = trimmed.all { it.isDigit() || it in setOf('+', '-', ' ', '(', ')') }
    return allowedChars && digits.length in 3..15
  }

  const val MAX_BULK_RECIPIENTS = 100

  data class RecipientCandidate(
    val phoneNumber: String,
    val displayName: String = "",
    val contactId: Long = -1L,
    val contactLookupKey: String = "",
  ) {
    val normalizedKey: String
      get() = matchKey(phoneNumber)
  }

  data class RecipientValidationResult(
    val accepted: List<RecipientCandidate>,
    val invalidNumbers: List<String>,
    val duplicatesSkipped: Int,
    val excludedSelfCount: Int,
    val exceedsLimit: Boolean,
    val errorMessage: String?,
  )

  fun validateAndDeduplicateRecipients(
    candidates: List<RecipientCandidate>,
    ownPhoneNumbers: Set<String> = emptySet(),
    maxRecipients: Int = MAX_BULK_RECIPIENTS,
  ): RecipientValidationResult {
    val ownKeys = ownPhoneNumbers.mapNotNull { matchKey(it).takeIf { k -> k.isNotBlank() } }.toHashSet()
    val seenKeys = LinkedHashSet<String>()
    val accepted = mutableListOf<RecipientCandidate>()
    val invalid = mutableListOf<String>()
    var duplicates = 0
    var excludedSelf = 0

    for (item in candidates) {
      val trimmed = item.phoneNumber.trim()
      if (!isValidRecipient(trimmed)) {
        if (trimmed.isNotBlank()) invalid.add(trimmed)
        continue
      }
      val key = matchKey(trimmed)
      if (key.isBlank()) {
        invalid.add(trimmed)
        continue
      }
      if (ownKeys.contains(key)) {
        excludedSelf++
        continue
      }
      if (!seenKeys.add(key)) {
        duplicates++
        continue
      }
      val normalizedNumber = normalizePhone(trimmed)
      accepted.add(
        item.copy(
          phoneNumber = normalizedNumber,
          displayName = item.displayName.trim().ifBlank { normalizedNumber },
        )
      )
    }

    val exceeds = accepted.size > maxRecipients
    val err =
      when {
        exceeds ->
          "Recipient limit is $maxRecipients. You selected ${accepted.size} unique recipients; please remove ${accepted.size - maxRecipients}."
        invalid.isNotEmpty() && accepted.isEmpty() ->
          "No valid phone numbers found. Check number formatting and try again."
        else -> null
      }

    return RecipientValidationResult(
      accepted = accepted,
      invalidNumbers = invalid,
      duplicatesSkipped = duplicates,
      excludedSelfCount = excludedSelf,
      exceedsLimit = exceeds,
      errorMessage = err,
    )
  }

  fun classifyConversation(
    address: String,
    hasContact: Boolean,
    isGroup: Boolean,
    lastBody: String,
  ): ConversationCategory {
    if (isGroup || address.contains(",") || address.contains(";")) {
      return ConversationCategory.GROUPS
    }
    val lowerBody = lastBody.lowercase()
    val looksLikeShortcodeOrAlpha =
      address.any { it.isLetter() } || address.filter { it.isDigit() }.length <= 6
    if (
      !hasContact &&
        (looksLikeShortcodeOrAlpha || TRANSACTIONAL_KEYWORDS.any { lowerBody.contains(it) })
    ) {
      return ConversationCategory.TRANSACTIONS
    }
    return ConversationCategory.CONTACTS
  }
}
