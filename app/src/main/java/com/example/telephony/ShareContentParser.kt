package com.example.telephony

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets

/**
 * Extracts and sanitizes Android Share Menu (`ACTION_SEND`, `ACTION_SEND_MULTIPLE`) payloads:
 * - Plain text / URLs / subjects
 * - Contact `.vcf` vCards (`text/vcard`, `text/x-vcard`), including folded lines & quoted-printable
 * - Multiple shared items (`EXTRA_STREAM` / `EXTRA_TEXT` lists)
 */
object ShareContentParser {

  private const val MAX_VCARD_BYTES = 256 * 1024
  private const val MAX_DRAFT_CHARS = 3_200

  data class SharedContactCard(
    val fullName: String,
    val phoneNumbers: List<String>,
    val emails: List<String> = emptyList(),
  ) {
    fun formatForSms(): String =
      buildString {
        if (fullName.isNotBlank()) append(fullName)
        if (phoneNumbers.isNotEmpty()) {
          if (isNotEmpty()) append("\n")
          append(phoneNumbers.joinToString("\n"))
        }
        if (emails.isNotEmpty()) {
          if (isNotEmpty()) append("\n")
          append(emails.joinToString(", "))
        }
      }
  }

  data class ParsedSharePayload(
    val formattedDraft: String,
    val sharedContacts: List<SharedContactCard>,
    val previewTitle: String,
    val previewSubtitle: String,
    val errorNotice: String? = null,
  ) {
    val hasContent: Boolean
      get() = formattedDraft.isNotBlank() || sharedContacts.isNotEmpty()
  }

  fun parseIntent(intent: Intent?, context: Context? = null): ParsedSharePayload {
    if (intent == null) {
      return ParsedSharePayload("", emptyList(), "Share to PD MESSAGES", "", "No shared content found.")
    }

    val mime = intent.type?.lowercase().orEmpty()
    val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)?.trim().orEmpty()

    val collectedTexts = mutableListOf<String>()
    val singleText = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()?.trim().orEmpty()
    if (singleText.isNotBlank()) collectedTexts.add(singleText)

    val multiTexts =
      intent.getCharSequenceArrayListExtra(Intent.EXTRA_TEXT)
        ?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotBlank() } }
        .orEmpty()
    multiTexts.forEach { if (!collectedTexts.contains(it)) collectedTexts.add(it) }

    val uris = extractUris(intent)
    val parsedContacts = mutableListOf<SharedContactCard>()
    var readError: String? = null

    for (uri in uris) {
      val resolvedMime =
        runCatching { context?.contentResolver?.getType(uri)?.lowercase() }.getOrNull().orEmpty()
      val looksLikeVcard =
        mime.contains("vcard") ||
          resolvedMime.contains("vcard") ||
          uri.toString().lowercase().endsWith(".vcf")

      if (looksLikeVcard && context != null) {
        val vcfText = readTextFromUriSafely(context, uri)
        if (vcfText == null) {
          readError = "Unable to read shared contact file."
        } else {
          val cards = parseVCardText(vcfText)
          if (cards.isNotEmpty()) {
            parsedContacts.addAll(cards)
          } else {
            val cleaned = vcfText.take(MAX_DRAFT_CHARS).trim()
            if (cleaned.isNotBlank() && isLikelyReadableText(cleaned)) {
              collectedTexts.add(cleaned)
            } else {
              readError = "Shared contact file contained unsupported or unreadable data."
            }
          }
        }
      } else if (context != null && (mime.startsWith("text/") || resolvedMime.startsWith("text/"))) {
        val raw = readTextFromUriSafely(context, uri)
        if (raw != null && isLikelyReadableText(raw)) {
          val trimmed = raw.trim()
          if (trimmed.startsWith("BEGIN:VCARD", ignoreCase = true)) {
            val cards = parseVCardText(trimmed)
            if (cards.isNotEmpty()) parsedContacts.addAll(cards)
          } else if (trimmed.isNotBlank()) {
            collectedTexts.add(trimmed)
          }
        } else if (raw == null) {
          readError = "Unable to open shared file."
        }
      } else if (uri != null && collectedTexts.isEmpty() && parsedContacts.isEmpty()) {
        readError = "Unsupported shared format (${resolvedMime.ifBlank { mime.ifBlank { "unknown" } }})."
      }
    }

    val draftParts = mutableListOf<String>()
    if (subject.isNotBlank() && collectedTexts.none { it.contains(subject) }) {
      draftParts.add(subject)
    }
    collectedTexts.forEach { if (it.isNotBlank()) draftParts.add(it) }
    parsedContacts.forEach { card ->
      val formatted = card.formatForSms()
      if (formatted.isNotBlank() && draftParts.none { it.contains(formatted) }) {
        draftParts.add(formatted)
      }
    }

    val finalDraft =
      draftParts
        .joinToString("\n\n")
        .trim()
        .take(MAX_DRAFT_CHARS)

    val (previewTitle, previewSubtitle) =
      when {
        parsedContacts.size == 1 -> {
          val c = parsedContacts.first()
          (c.fullName.ifBlank { "Shared Contact" }) to
            c.phoneNumbers.firstOrNull().orEmpty().ifBlank { c.emails.firstOrNull().orEmpty() }
        }
        parsedContacts.size > 1 -> {
          "${parsedContacts.size} Shared Contacts" to
            parsedContacts.take(3).joinToString(", ") { it.fullName.ifBlank { it.phoneNumbers.firstOrNull().orEmpty() } }
        }
        else -> {
          (subject.ifBlank { "Shared Content" }) to finalDraft.replace('\n', ' ').take(100)
        }
      }

    return ParsedSharePayload(
      formattedDraft = finalDraft,
      sharedContacts = parsedContacts,
      previewTitle = previewTitle,
      previewSubtitle = previewSubtitle,
      errorNotice = if (finalDraft.isBlank()) (readError ?: "Nothing to share.") else readError,
    )
  }

  fun parseVCardText(rawVcf: String): List<SharedContactCard> {
    if (rawVcf.isBlank()) return emptyList()
    // RFC 2425 / 6350 line unfolding: CRLF/LF followed by single space or tab
    val unfolded =
      rawVcf
        .replace("\r\n ", "")
        .replace("\r\n\t", "")
        .replace("\n ", "")
        .replace("\n\t", "")
        .replace("\r\n", "\n")

    val cards = mutableListOf<SharedContactCard>()
    var inCard = false
    var fullName = ""
    var structuredName = ""
    val phones = LinkedHashSet<String>()
    val emails = LinkedHashSet<String>()

    fun flushCard() {
      val resolvedName = fullName.ifBlank { structuredName }.trim()
      if (resolvedName.isNotBlank() || phones.isNotEmpty() || emails.isNotEmpty()) {
        cards.add(
          SharedContactCard(
            fullName = resolvedName,
            phoneNumbers = phones.toList(),
            emails = emails.toList(),
          )
        )
      }
      fullName = ""
      structuredName = ""
      phones.clear()
      emails.clear()
    }

    for (rawLine in unfolded.lines()) {
      val line = rawLine.trim()
      if (line.equals("BEGIN:VCARD", ignoreCase = true)) {
        if (inCard) flushCard()
        inCard = true
        continue
      }
      if (line.equals("END:VCARD", ignoreCase = true)) {
        flushCard()
        inCard = false
        continue
      }
      if (!inCard) continue

      val colonIdx = line.indexOf(':')
      if (colonIdx <= 0) continue
      val propHeader = line.substring(0, colonIdx).uppercase()
      val rawValue = line.substring(colonIdx + 1).trim()
      if (rawValue.isBlank()) continue

      val decodedValue =
        if (propHeader.contains("QUOTED-PRINTABLE")) decodeQuotedPrintable(rawValue) else rawValue
      val propName = propHeader.substringBefore(';').substringAfterLast('.')

      when (propName) {
        "FN" -> fullName = unescapeVCardValue(decodedValue)
        "N" -> {
          val parts = decodedValue.split(';').map { unescapeVCardValue(it).trim() }
          // N format: Family;Given;Middle;Prefix;Suffix
          val given = parts.getOrNull(1).orEmpty()
          val family = parts.getOrNull(0).orEmpty()
          structuredName = listOf(given, family).filter { it.isNotBlank() }.joinToString(" ")
        }
        "TEL" -> {
          val cleanTel = decodedValue.removePrefix("tel:").trim()
          if (cleanTel.isNotBlank()) phones.add(cleanTel)
        }
        "EMAIL" -> {
          val cleanEmail = decodedValue.removePrefix("mailto:").trim()
          if (cleanEmail.isNotBlank()) emails.add(cleanEmail)
        }
      }
    }
    if (inCard) flushCard()
    return cards
  }

  private fun extractUris(intent: Intent): List<Uri> {
    val list = LinkedHashSet<Uri>()
    @Suppress("DEPRECATION")
    val singleStream: Uri? =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
      } else {
        intent.getParcelableExtra(Intent.EXTRA_STREAM)
      }
    if (singleStream != null) list.add(singleStream)

    @Suppress("DEPRECATION")
    val multiStreams: ArrayList<Uri>? =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
      } else {
        intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
      }
    multiStreams?.forEach { list.add(it) }

    val clip = intent.clipData
    if (clip != null) {
      for (i in 0 until clip.itemCount) {
        clip.getItemAt(i)?.uri?.let { list.add(it) }
      }
    }
    return list.toList()
  }

  private fun readTextFromUriSafely(context: Context, uri: Uri): String? {
    return runCatching {
      context.contentResolver.openInputStream(uri)?.use { input ->
        val buffer = ByteArray(4096)
        val out = ByteArrayOutputStream()
        var total = 0
        while (total < MAX_VCARD_BYTES) {
          val read = input.read(buffer)
          if (read <= 0) break
          val allow = minOf(read, MAX_VCARD_BYTES - total)
          out.write(buffer, 0, allow)
          total += allow
        }
        out.toByteArray().toString(StandardCharsets.UTF_8)
      }
    }.getOrNull()
  }

  private fun decodeQuotedPrintable(input: String): String {
    val out = ByteArrayOutputStream()
    var i = 0
    while (i < input.length) {
      val ch = input[i]
      if (ch == '=' && i + 2 < input.length) {
        val hex = input.substring(i + 1, i + 3)
        val byteVal = hex.toIntOrNull(16)
        if (byteVal != null) {
          out.write(byteVal)
          i += 3
          continue
        }
      }
      out.write(ch.code and 0xFF)
      i++
    }
    return String(out.toByteArray(), StandardCharsets.UTF_8)
  }

  private fun unescapeVCardValue(value: String): String =
    value
      .replace("\\n", "\n")
      .replace("\\N", "\n")
      .replace("\\,", ",")
      .replace("\\;", ";")
      .replace("\\\\", "\\")

  private fun isLikelyReadableText(text: String): Boolean {
    if (text.isEmpty()) return false
    val controlCount = text.count { it.isISOControl() && it != '\n' && it != '\r' && it != '\t' }
    return controlCount == 0
  }
}
