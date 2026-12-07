package com.example.domain

/**
 * Dual-transport reaction codec for PD MESSAGES.
 *
 * 1. Compatible PD MESSAGES transport (`PD_REACT_V1`):
 *    Compact structured packet `[[PD:RX:v1|<SET|REMOVE>|<emoji>|<targetTs>|<snippet>]]`
 *    Used ONLY when recipient capability has been verified from an incoming PD protocol event.
 *    Never displayed as an ordinary chat message—updates target message metadata directly.
 *
 * 2. Universal SMS fallback (`SMS_FALLBACK`) for external / unverified SMS recipients:
 *    Polite natural readable text:
 *      `<Sender> reacted ❤️ to: "Hello, how are you?"` (or `Reacted ❤️ to: "Hello, how are you?"`)
 *    Sent silently over SMS transport for the recipient's SMS app without inserting a visible
 *    "You reacted..." bubble in the sender's own conversation.
 */
object ReactionProtocol {

  const val PROTOCOL_VERSION = 1
  const val MAX_PAYLOAD_LENGTH = 512
  const val MAX_PREVIEW_SNIPPET_LEN = 72
  const val MAX_EMOJI_LENGTH = 16
  const val MAX_REACTOR_NAME_LEN = 64

  val DEFAULT_REACTION_EMOJIS = listOf("❤️", "👍", "😂", "😮", "😢")

  val EXTENDED_EMOJI_CATEGORIES: List<Pair<String, List<String>>> =
    listOf(
      "Popular" to listOf("❤️", "👍", "😂", "😮", "😢", "🙏", "🔥", "🎉", "👏", "🥰", "🤔", "👌"),
      "Smileys" to listOf("😀", "😁", "🤣", "😊", "😇", "😍", "😘", "😎", "🤩", "🥳", "😭", "😡"),
      "Gestures & Symbols" to listOf("💯", "✅", "🤝", "💪", "🙌", "👎", "💔", "⭐", "✨", "⚡", "🕊️", "🎊"),
    )

  enum class ReactionOp {
    SET,
    REMOVE,
  }

  data class PdReactionPacket(
    val version: Int,
    val op: ReactionOp,
    val emoji: String,
    val targetTimestamp: Long,
    val targetSnippet: String,
  )

  data class ParsedReactionMessage(
    val reactorName: String,
    val emoji: String,
    val targetSnippet: String,
  )

  private val PD_PACKET_REGEX =
    Regex("""^\[\[PD:RX:v(\d{1,3})\|(SET|REMOVE)\|([^|\r\n]{1,16})\|(-?\d{1,20})\|([^\r\n]{1,220})]]$""")

  // Matches both quoted ("Hello") and unquoted (Hello, how are you?) fallback SMS reactions
  private val REACTION_REGEX =
    Regex("""^(?:(.{1,64}?)\s+)?[Rr]eacted\s+(\S{1,16})\s+to:\s*(?:\r?\n)?\s*(?:"(.{1,220})"|([^\r\n"]{1,220}))[\s\.]*$""")

  fun isValidReactionEmoji(raw: String?): Boolean {
    val clean = raw?.trim().orEmpty()
    if (clean.isEmpty() || clean.length > MAX_EMOJI_LENGTH) return false
    if (clean.any { it == '\n' || it == '\r' || it == '\t' || it == '|' || it.isISOControl() }) return false
    if (clean.all { it.code < 0x80 && (it.isLetterOrDigit() || it.isWhitespace() || it in "!@#\$%^&*()-_=+[]{};:'\",.<>/?\\|`~") }) {
      return false
    }
    var hasPictographOrSymbol = false
    var i = 0
    while (i < clean.length) {
      val cp = Character.codePointAt(clean, i)
      i += Character.charCount(cp)
      val type = Character.getType(cp)
      if (cp in 0x1F000..0x1FAFF ||
        cp in 0x2600..0x27BF ||
        cp in 0x2300..0x23FF ||
        cp in 0x2B00..0x2BFF ||
        type == Character.OTHER_SYMBOL.toInt()
      ) {
        hasPictographOrSymbol = true
        break
      }
    }
    return hasPictographOrSymbol
  }

  fun sanitizePreviewSnippet(rawBody: String, maxLen: Int = MAX_PREVIEW_SNIPPET_LEN): String {
    val singleLine =
      rawBody
        .replace('\n', ' ')
        .replace('\r', ' ')
        .replace('"', '\'')
        .replace('|', ' ')
        .replace("]]", "] ")
        .replace(Regex("\\s+"), " ")
        .trim()
    if (singleLine.isBlank()) return "message"
    return if (singleLine.length <= maxLen) {
      singleLine
    } else {
      singleLine.take(maxLen - 1).trimEnd() + "…"
    }
  }

  /**
   * Returns true if [rawBody] begins with the internal PD reaction protocol prefix, regardless of
   * whether the version/fields pass validation (so malformed or future packets never show raw tags).
   */
  fun isRawPdReactionPayload(rawBody: String?): Boolean {
    val trimmed = rawBody?.trim() ?: return false
    return trimmed.startsWith("[[PD:RX:")
  }

  /**
   * Formats a compact PD MESSAGES reaction packet for verified compatible PD installations.
   */
  fun formatPdReactionPacket(
    op: ReactionOp,
    emoji: String,
    targetTimestamp: Long,
    targetBody: String,
  ): String {
    require(isValidReactionEmoji(emoji)) { "Invalid reaction emoji" }
    val safeTs = targetTimestamp.coerceAtLeast(0L)
    val snippet = sanitizePreviewSnippet(targetBody)
    return "[[PD:RX:v$PROTOCOL_VERSION|${op.name}|${emoji.trim()}|$safeTs|$snippet]]"
  }

  /**
   * Parses and validates an incoming PD reaction packet. Returns null if malformed, oversized,
   * lacking a valid emoji, or specifying an unsupported protocol version.
   */
  fun parsePdReactionPacket(rawBody: String?): PdReactionPacket? {
    val body = rawBody?.trim() ?: return null
    if (body.isEmpty() || body.length > MAX_PAYLOAD_LENGTH) return null
    val match = PD_PACKET_REGEX.matchEntire(body) ?: return null

    val version = match.groupValues[1].toIntOrNull() ?: return null
    if (version != PROTOCOL_VERSION) return null

    val op =
      when (match.groupValues[2]) {
        "SET" -> ReactionOp.SET
        "REMOVE" -> ReactionOp.REMOVE
        else -> return null
      }
    val emoji = match.groupValues[3].trim()
    if (!isValidReactionEmoji(emoji)) return null

    val targetTs = match.groupValues[4].toLongOrNull()?.takeIf { it >= 0L } ?: return null
    val snippet = match.groupValues[5].trim()
    if (snippet.isBlank()) return null

    return PdReactionPacket(
      version = version,
      op = op,
      emoji = emoji,
      targetTimestamp = targetTs,
      targetSnippet = snippet,
    )
  }

  /**
   * Produces a clean, polite, readable SMS reaction message for external SMS applications.
   */
  fun formatOutgoingReactionSms(
    emoji: String,
    targetBody: String,
    senderName: String? = null,
  ): String {
    require(isValidReactionEmoji(emoji)) { "Invalid reaction emoji" }
    val snippet = sanitizePreviewSnippet(targetBody)
    val cleanSender =
      senderName
        ?.replace(Regex("[\\r\\n\\p{Cntrl}]"), " ")
        ?.trim()
        ?.takeIf { it.isNotBlank() && !it.equals("You", ignoreCase = true) }
        ?.take(MAX_REACTOR_NAME_LEN)
    return if (cleanSender != null) {
      "$cleanSender reacted ${emoji.trim()} to: \"$snippet\""
    } else {
      "Reacted ${emoji.trim()} to: \"$snippet\""
    }
  }

  /**
   * Parses an incoming readable SMS fallback reaction into a validated [ParsedReactionMessage],
   * returning null if malformed, oversized, or lacking a valid emoji.
   */
  fun parseReactionSms(
    rawBody: String?,
    fallbackReactorName: String,
  ): ParsedReactionMessage? {
    val body = rawBody?.trim() ?: return null
    if (body.isEmpty() || body.length > MAX_PAYLOAD_LENGTH) return null
    if (isRawPdReactionPayload(body)) return null
    val match = REACTION_REGEX.matchEntire(body) ?: return null

    val rawReactor = match.groupValues[1].trim()
    val rawEmoji = match.groupValues[2].trim()
    val rawSnippet = (match.groupValues[3].ifBlank { match.groupValues[4] }).trim()

    if (!isValidReactionEmoji(rawEmoji)) return null
    if (rawSnippet.isBlank() || rawSnippet.length > 220) return null

    val resolvedReactor =
      rawReactor
        .replace(Regex("[\\r\\n\\p{Cntrl}]"), " ")
        .trim()
        .take(MAX_REACTOR_NAME_LEN)
        .takeIf { it.isNotBlank() && !it.equals("You", ignoreCase = true) }
        ?: fallbackReactorName.trim().ifBlank { "Contact" }.take(MAX_REACTOR_NAME_LEN)

    return ParsedReactionMessage(
      reactorName = resolvedReactor,
      emoji = rawEmoji,
      targetSnippet = rawSnippet,
    )
  }

  /**
   * Returns true if [rawBody] is any PD reaction protocol payload or a readable reaction SMS.
   */
  fun isAnyReactionPayload(rawBody: String?): Boolean {
    if (isRawPdReactionPayload(rawBody)) return true
    return parseReactionSms(rawBody, "Contact") != null
  }

  /**
   * Finds the best matching target [ChatMessage] for an incoming reaction event using optional
   * target timestamp precision first, then normalized body snippet matching.
   */
  fun findBestMatchingTargetMessage(
    snippet: String,
    candidates: List<ChatMessage>,
    reactionTimestamp: Long,
    targetTimestampHint: Long? = null,
  ): ChatMessage? {
    val normSnippet = normalizeForMatch(snippet.removeSuffix("…").removeSuffix("..."))
    if (normSnippet.isBlank()) return null

    val eligible =
      candidates.filter { msg ->
        msg.timestamp <= reactionTimestamp + 60_000L &&
          !isAnyReactionPayload(msg.body) &&
          msg.body.isNotBlank()
      }
    if (eligible.isEmpty()) return null

    if (targetTimestampHint != null && targetTimestampHint > 0L) {
      val tsMatches =
        eligible.filter { kotlin.math.abs(it.timestamp - targetTimestampHint) <= 10_000L }
      val exactByTsAndBody =
        tsMatches.firstOrNull { normalizeForMatch(it.body) == normSnippet }
          ?: tsMatches.firstOrNull {
            val nb = normalizeForMatch(it.body)
            nb.startsWith(normSnippet) || (normSnippet.length >= 6 && nb.contains(normSnippet))
          }
      if (exactByTsAndBody != null) return exactByTsAndBody
    }

    val exact =
      eligible
        .filter { normalizeForMatch(it.body) == normSnippet }
        .maxByOrNull { it.timestamp }
    if (exact != null) return exact

    return eligible
      .filter { candidate ->
        val normBody = normalizeForMatch(candidate.body)
        normBody.startsWith(normSnippet) || (normSnippet.length >= 6 && normBody.contains(normSnippet))
      }
      .maxByOrNull { it.timestamp }
  }

  fun parseRecentEmojisCsv(csv: String?): List<String> {
    val parsed =
      csv
        ?.split(',')
        ?.map { it.trim() }
        ?.filter { isValidReactionEmoji(it) }
        .orEmpty()
    val merged = LinkedHashSet<String>()
    parsed.forEach { merged.add(it) }
    DEFAULT_REACTION_EMOJIS.forEach { merged.add(it) }
    return merged.toList()
  }

  private fun normalizeForMatch(input: String): String =
    input
      .replace('\n', ' ')
      .replace('\r', ' ')
      .replace('"', '\'')
      .replace('|', ' ')
      .replace(Regex("\\s+"), " ")
      .trim()
      .lowercase()
}
