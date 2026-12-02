package com.example.domain

import android.telephony.SmsMessage

/**
 * Handles PD MESSAGES swipe-to-reply formatting, interoperability with standard SMS apps,
 * backward-compatible parsing of legacy headers, and SMS segment calculation.
 *
 * Outgoing wire format:
 *   ↩ Replying to: <quoted original message>
 *
 *   <actual reply>
 *
 * Never embeds internal database IDs or `[[PD:R:...]]` tags in outgoing SMS messages.
 * Legacy `[[PD:R:<id>:<snippet>]]\n<body>` messages remain readable when decoding history.
 */
object ReplyProtocol {

  private const val MAX_WIRE_QUOTE_LEN = 72
  private const val MAX_LOCAL_SNIPPET_LEN = 96

  // New universal plain-text format: "↩ Replying to: <quote>\n\n<body>" (also accepts single \n or ↪ or no arrow)
  private val UNIVERSAL_REPLY_REGEX =
    Regex("^(?:[↩↪]\\s*)?Replying to:\\s*([^\\r\\n]+)\\r?\\n(?:\\r?\\n)?([\\s\\S]+)$")

  // Legacy PD header parser (for reading older local/received messages safely)
  private val LEGACY_PD_HEADER_REGEX =
    Regex("^\\[\\[PD:R:(-?\\d+):([^\\r\\n]{1,120})]]\\r?\\n([\\s\\S]+)$")

  // Fallback for truncated or malformed legacy headers so raw metadata is never shown if avoidable
  private val MALFORMED_LEGACY_PREFIX_REGEX =
    Regex("^\\[\\[PD:R:[^\\]\\r\\n]*]]\\s*([\\s\\S]+)$")

  data class EncodedReply(
    val wireBody: String,
    val displayBody: String,
    val isPdProtocol: Boolean,
  )

  data class DecodedMessage(
    val displayBody: String,
    val replyToMessageId: Long?,
    val replyToSnippet: String?,
    val isPdProtocolReply: Boolean,
  )

  /**
   * Collapses line breaks/tabs into single spaces and truncates cleanly on Unicode code-point
   * boundaries without mutating ordinary punctuation such as colons or quotes.
   */
  fun sanitizeSnippet(raw: String, maxLength: Int = MAX_LOCAL_SNIPPET_LEN): String {
    val singleLine =
      raw
        .replace(Regex("[\\r\\n\\t]+"), " ")
        .replace(Regex("\\s{2,}"), " ")
        .trim()
    return truncateCodePointSafe(singleLine, maxLength)
  }

  private fun truncateCodePointSafe(text: String, maxChars: Int): String {
    if (text.length <= maxChars || maxChars <= 1) return text
    var endIndex = (maxChars - 1).coerceAtMost(text.length)
    // Never split a UTF-16 surrogate pair (e.g., emojis)
    if (endIndex > 0 && Character.isHighSurrogate(text[endIndex - 1])) {
      endIndex -= 1
    }
    return text.substring(0, endIndex).trimEnd() + "…"
  }

  /**
   * Encodes an outgoing SMS reply cleanly for universal SMS app interoperability.
   * Note: [usePdMetadata] is retained in signature for API compatibility but NEVER emits
   * `[[PD:R:...]]` or internal IDs over SMS.
   */
  @Suppress("UNUSED_PARAMETER")
  fun encodeOutgoingReply(
    userText: String,
    replyTarget: ReplyTarget?,
    usePdMetadata: Boolean = false,
    includePlainTextFallback: Boolean = true,
  ): EncodedReply {
    val cleanUserText = userText.trim()
    if (replyTarget == null) {
      return EncodedReply(
        wireBody = cleanUserText,
        displayBody = cleanUserText,
        isPdProtocol = false,
      )
    }

    if (!includePlainTextFallback) {
      return EncodedReply(
        wireBody = cleanUserText,
        displayBody = cleanUserText,
        isPdProtocol = false,
      )
    }

    val quotedOriginal = sanitizeSnippet(replyTarget.originalBody, MAX_WIRE_QUOTE_LEN).ifBlank { "Message" }
    val wire = "↩ Replying to: $quotedOriginal\n\n$cleanUserText"
    return EncodedReply(
      wireBody = wire,
      displayBody = cleanUserText,
      isPdProtocol = false,
    )
  }

  fun decodeIncomingBody(rawBody: String): DecodedMessage {
    if (rawBody.isBlank()) {
      return DecodedMessage(
        displayBody = rawBody,
        replyToMessageId = null,
        replyToSnippet = null,
        isPdProtocolReply = false,
      )
    }

    // 1. Universal clean reply format (or legacy plain-text quote "...")
    val universalMatch = UNIVERSAL_REPLY_REGEX.matchEntire(rawBody)
    if (universalMatch != null) {
      val rawQuote = universalMatch.groupValues[1].trim()
      val unwrappedQuote =
        if (rawQuote.length >= 2 && rawQuote.startsWith("\"") && rawQuote.endsWith("\"")) {
          rawQuote.substring(1, rawQuote.length - 1).trim()
        } else {
          rawQuote
        }
      val actualBody = universalMatch.groupValues[2].trimStart('\r', '\n')
      if (unwrappedQuote.isNotBlank() && actualBody.isNotBlank()) {
        return DecodedMessage(
          displayBody = actualBody,
          replyToMessageId = null,
          replyToSnippet = unwrappedQuote,
          isPdProtocolReply = false,
        )
      }
    }

    // 2. Legacy PD MESSAGES header (read-only backward compatibility for old stored messages)
    val legacyMatch = LEGACY_PD_HEADER_REGEX.matchEntire(rawBody)
    if (legacyMatch != null) {
      val msgId = legacyMatch.groupValues[1].toLongOrNull()
      val snippet = legacyMatch.groupValues[2].trim()
      val actualBody = legacyMatch.groupValues[3].trimStart('\r', '\n')
      return DecodedMessage(
        displayBody = actualBody,
        replyToMessageId = msgId,
        replyToSnippet = snippet,
        isPdProtocolReply = true,
      )
    }

    // 3. Safe fallback for malformed legacy header strings
    val malformedMatch = MALFORMED_LEGACY_PREFIX_REGEX.matchEntire(rawBody)
    if (malformedMatch != null) {
      val fallbackBody = malformedMatch.groupValues[1].trim()
      if (fallbackBody.isNotBlank()) {
        return DecodedMessage(
          displayBody = fallbackBody,
          replyToMessageId = null,
          replyToSnippet = null,
          isPdProtocolReply = false,
        )
      }
    }

    return DecodedMessage(
      displayBody = rawBody,
      replyToMessageId = null,
      replyToSnippet = null,
      isPdProtocolReply = false,
    )
  }

  fun calculateSegments(text: String): SmsSegmentInfo {
    if (text.isEmpty()) {
      return SmsSegmentInfo(
        charCount = 0,
        segmentCount = 1,
        remainingInSegment = 160,
        isUnicode = false,
      )
    }
    return try {
      val stats = SmsMessage.calculateLength(text, false)
      val segments = stats[0].coerceAtLeast(1)
      val codeUnitsUsed = stats[1]
      val remaining = stats[2]
      val encoding = stats[3]
      val isUnicode = encoding != SmsMessage.ENCODING_7BIT
      SmsSegmentInfo(
        charCount = codeUnitsUsed,
        segmentCount = segments,
        remainingInSegment = remaining,
        isUnicode = isUnicode,
      )
    } catch (_: Throwable) {
      // Safe fallback for non-Android JVM environments
      val isUnicode = text.any { it.code > 127 }
      val singleLimit = if (isUnicode) 70 else 160
      val multiLimit = if (isUnicode) 67 else 153
      val len = text.length
      val segments = if (len <= singleLimit) 1 else ((len - 1) / multiLimit) + 1
      val cap = if (segments == 1) singleLimit else segments * multiLimit
      SmsSegmentInfo(
        charCount = len,
        segmentCount = segments,
        remainingInSegment = (cap - len).coerceAtLeast(0),
        isUnicode = isUnicode,
      )
    }
  }
}
