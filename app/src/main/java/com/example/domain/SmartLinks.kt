package com.example.domain

import java.util.Calendar
import java.util.Locale

enum class SmartLinkType {
  WEB_URL,
  EMAIL,
  PHONE_NUMBER,
  CALENDAR_DATE,
  PHYSICAL_ADDRESS,
}

data class SmartLinkMatch(
  val start: Int,
  val end: Int,
  val rawText: String,
  val type: SmartLinkType,
  val resolvedTarget: String,
  val suggestedEventMillis: Long? = null,
)

object SmartLinks {

  private val urlRegex =
    Regex("""(?i)\b(?:https?://|www\.)[^\s<>()\[\]{}"']+""")

  private val emailRegex =
    Regex("""\b[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}\b""")

  private val physicalAddressRegex =
    Regex(
      """\b\d{1,5}\s+[A-Za-z0-9.\-]+(?:\s+[A-Za-z0-9.\-]+){0,4}\s+(?:Street|St|Avenue|Ave|Road|Rd|Boulevard|Blvd|Drive|Dr|Lane|Ln|Court|Ct|Way|Place|Pl|Circle|Cir|Square|Sq)\b\.?(?:,\s*[A-Za-z0-9.\- ]{2,40})?""",
      RegexOption.IGNORE_CASE,
    )

  private val otpPrefixRegex =
    Regex(
      """(?i)\b(?:otp|one[- ]time\s+(?:password|passcode|pin|code)|verification\s+code|security\s+code|login\s+code|passcode|pin)\b[^\d\n]{0,16}?(\d{4,8})\b"""
    )

  private val otpSuffixRegex =
    Regex(
      """(?i)\b(\d{4,8})\b[^\d\n]{0,16}?\b(?:is\s+your\s+(?:otp|verification\s+code|code|pin|passcode)|verification\s+code|otp)\b"""
    )

  private val isoDateRegex =
    Regex("""\b(20\d{2}|19\d{2})-(0?[1-9]|1[0-2])-(0?[1-9]|[12]\d|3[01])(?:\s+(?:at\s+)?(\d{1,2})(?::(\d{2}))?\s*(am|pm)?)?\b""", RegexOption.IGNORE_CASE)

  private val slashDateRegex =
    Regex("""\b(0?[1-9]|[12]\d|3[01])/(0?[1-9]|[12]\d|3[01])/(20\d{2})(?:\s+(?:at\s+)?(\d{1,2})(?::(\d{2}))?\s*(am|pm)?)?\b""", RegexOption.IGNORE_CASE)

  private val namedMonthDateRegex =
    Regex(
      """\b(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|jun(?:e)?|jul(?:y)?|aug(?:ust)?|sep(?:t(?:ember)?)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)\s+(0?[1-9]|[12]\d|3[01])(?:st|nd|rd|th)?(?:,?\s+(20\d{2}))?(?:\s+(?:at\s+)?(\d{1,2})(?::(\d{2}))?\s*(am|pm)?)?\b""",
      RegexOption.IGNORE_CASE,
    )

  private val relativeDayRegex =
    Regex(
      """\b(today|tomorrow)\s+at\s+(\d{1,2})(?::(\d{2}))?\s*(am|pm)?\b""",
      RegexOption.IGNORE_CASE,
    )

  private val phoneRegex =
    Regex("""(?<![\w$€£¥.,])(?:\+?\d[\d\s\-().]{6,18}\d)(?!\.\d)""")

  private val trailingUrlPunctuation = charArrayOf('.', ',', ';', ':', '!', '?', ')', ']', '"', '\'')

  fun extractOtpCodes(text: String): List<String> {
    if (text.isBlank()) return emptyList()
    val found = LinkedHashSet<String>()
    for (m in otpPrefixRegex.findAll(text)) {
      val code = m.groupValues[1]
      if (code.isNotBlank()) found.add(code)
    }
    for (m in otpSuffixRegex.findAll(text)) {
      val code = m.groupValues[1]
      if (code.isNotBlank()) found.add(code)
    }
    return found.toList()
  }

  fun detectAll(text: String, nowMillis: Long = System.currentTimeMillis()): List<SmartLinkMatch> {
    if (text.isBlank()) return emptyList()
    val candidates = mutableListOf<SmartLinkMatch>()

    // 1. Web URLs (highest priority)
    for (m in urlRegex.findAll(text)) {
      var raw = m.value
      var end = m.range.last + 1
      while (raw.isNotEmpty() && raw.last() in trailingUrlPunctuation) {
        raw = raw.dropLast(1)
        end--
      }
      if (raw.length >= 4) {
        val target = if (raw.startsWith("http://", ignoreCase = true) || raw.startsWith("https://", ignoreCase = true)) {
          raw
        } else {
          "https://$raw"
        }
        candidates.add(
          SmartLinkMatch(
            start = m.range.first,
            end = end,
            rawText = raw,
            type = SmartLinkType.WEB_URL,
            resolvedTarget = target,
          )
        )
      }
    }

    // 2. Calendar Dates / Appointments
    for (m in isoDateRegex.findAll(text)) {
      val year = m.groupValues[1].toIntOrNull() ?: continue
      val month = (m.groupValues[2].toIntOrNull() ?: continue) - 1
      val day = m.groupValues[3].toIntOrNull() ?: continue
      val millis = buildCalendarMillis(year, month, day, m.groupValues[4], m.groupValues[5], m.groupValues[6])
      candidates.add(
        SmartLinkMatch(
          start = m.range.first,
          end = m.range.last + 1,
          rawText = m.value,
          type = SmartLinkType.CALENDAR_DATE,
          resolvedTarget = m.value,
          suggestedEventMillis = millis,
        )
      )
    }

    // 1b. Email Addresses
    for (m in emailRegex.findAll(text)) {
      candidates.add(
        SmartLinkMatch(
          start = m.range.first,
          end = m.range.last + 1,
          rawText = m.value,
          type = SmartLinkType.EMAIL,
          resolvedTarget = m.value,
        )
      )
    }

    for (m in slashDateRegex.findAll(text)) {
      val first = m.groupValues[1].toIntOrNull() ?: continue
      val second = m.groupValues[2].toIntOrNull() ?: continue
      val year = m.groupValues[3].toIntOrNull() ?: continue
      val (day, monthZeroBased) =
        when {
          second in 1..12 && first in 1..31 -> first to (second - 1) // dd/MM/yyyy
          first in 1..12 && second in 1..31 -> second to (first - 1) // MM/dd/yyyy
          else -> continue
        }
      val millis = buildCalendarMillis(year, monthZeroBased, day, m.groupValues[4], m.groupValues[5], m.groupValues[6])
      candidates.add(
        SmartLinkMatch(
          start = m.range.first,
          end = m.range.last + 1,
          rawText = m.value,
          type = SmartLinkType.CALENDAR_DATE,
          resolvedTarget = m.value,
          suggestedEventMillis = millis,
        )
      )
    }

    for (m in namedMonthDateRegex.findAll(text)) {
      val monthIdx = monthIndex(m.groupValues[1]) ?: continue
      val day = m.groupValues[2].toIntOrNull() ?: continue
      val currentCal = Calendar.getInstance().apply { timeInMillis = nowMillis }
      val year = m.groupValues[3].toIntOrNull() ?: currentCal.get(Calendar.YEAR)
      val millis = buildCalendarMillis(year, monthIdx, day, m.groupValues[4], m.groupValues[5], m.groupValues[6])
      candidates.add(
        SmartLinkMatch(
          start = m.range.first,
          end = m.range.last + 1,
          rawText = m.value,
          type = SmartLinkType.CALENDAR_DATE,
          resolvedTarget = m.value,
          suggestedEventMillis = millis,
        )
      )
    }

    for (m in relativeDayRegex.findAll(text)) {
      val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
      if (m.groupValues[1].equals("tomorrow", ignoreCase = true)) {
        cal.add(Calendar.DAY_OF_YEAR, 1)
      }
      val millis =
        buildCalendarMillis(
          year = cal.get(Calendar.YEAR),
          monthZeroBased = cal.get(Calendar.MONTH),
          day = cal.get(Calendar.DAY_OF_MONTH),
          hourStr = m.groupValues[2],
          minStr = m.groupValues[3],
          ampmStr = m.groupValues[4],
        )
      candidates.add(
        SmartLinkMatch(
          start = m.range.first,
          end = m.range.last + 1,
          rawText = m.value,
          type = SmartLinkType.CALENDAR_DATE,
          resolvedTarget = m.value,
          suggestedEventMillis = millis,
        )
      )
    }

    // 3. Phone Numbers (strict digit-count & anti-OTP/date guards)
    for (m in phoneRegex.findAll(text)) {
      val raw = m.value.trim()
      val digitsOnly = raw.filter { it.isDigit() }
      if (digitsOnly.length !in 7..15) continue
      // Avoid matching pure 8-digit dates like 20251201 or 19991231
      if (!raw.startsWith("+") && digitsOnly.length == 8 && (digitsOnly.startsWith("20") || digitsOnly.startsWith("19"))) {
        continue
      }
      // Avoid matching OTPs preceded by explicit OTP wording within immediate prefix
      val prefixWindow = text.substring((m.range.first - 14).coerceAtLeast(0), m.range.first).lowercase(Locale.ROOT)
      if (!raw.startsWith("+") && !raw.contains("-") && !raw.contains(" ") &&
        digitsOnly.length <= 8 &&
        (prefixWindow.contains("otp") || prefixWindow.contains("code") || prefixWindow.contains("pin"))
      ) {
        continue
      }
      val cleanDial =
        if (raw.startsWith("+")) "+$digitsOnly" else digitsOnly
      candidates.add(
        SmartLinkMatch(
          start = m.range.first,
          end = m.range.last + 1,
          rawText = raw,
          type = SmartLinkType.PHONE_NUMBER,
          resolvedTarget = cleanDial,
        )
      )
    }

    // 3b. Physical street addresses
    for (m in physicalAddressRegex.findAll(text)) {
      val raw = m.value.trimEnd('.', ',')
      val end = m.range.first + raw.length
      if (raw.length >= 8) {
        candidates.add(
          SmartLinkMatch(
            start = m.range.first,
            end = end,
            rawText = raw,
            type = SmartLinkType.PHYSICAL_ADDRESS,
            resolvedTarget = raw,
          )
        )
      }
    }

    // Resolve overlaps strictly preferring higher-priority types (EMAIL > URL > ADDRESS > DATE > PHONE)
    val priorityOrder = mapOf(
      SmartLinkType.EMAIL to 0,
      SmartLinkType.WEB_URL to 1,
      SmartLinkType.PHYSICAL_ADDRESS to 2,
      SmartLinkType.CALENDAR_DATE to 3,
      SmartLinkType.PHONE_NUMBER to 4,
    )
    val sorted =
      candidates.sortedWith(
        compareBy<SmartLinkMatch> { priorityOrder[it.type] ?: 99 }
          .thenBy { it.start }
          .thenByDescending { it.end - it.start }
      )

    val accepted = mutableListOf<SmartLinkMatch>()
    for (cand in sorted) {
      val overlaps = accepted.any { existing -> cand.start < existing.end && cand.end > existing.start }
      if (!overlaps) {
        accepted.add(cand)
      }
    }
    return accepted.sortedBy { it.start }
  }

  private fun monthIndex(raw: String): Int? =
    when (raw.lowercase(Locale.ROOT).take(3)) {
      "jan" -> Calendar.JANUARY
      "feb" -> Calendar.FEBRUARY
      "mar" -> Calendar.MARCH
      "apr" -> Calendar.APRIL
      "may" -> Calendar.MAY
      "jun" -> Calendar.JUNE
      "jul" -> Calendar.JULY
      "aug" -> Calendar.AUGUST
      "sep" -> Calendar.SEPTEMBER
      "oct" -> Calendar.OCTOBER
      "nov" -> Calendar.NOVEMBER
      "dec" -> Calendar.DECEMBER
      else -> null
    }

  private fun buildCalendarMillis(
    year: Int,
    monthZeroBased: Int,
    day: Int,
    hourStr: String,
    minStr: String,
    ampmStr: String,
  ): Long {
    val cal = Calendar.getInstance()
    cal.set(Calendar.YEAR, year)
    cal.set(Calendar.MONTH, monthZeroBased)
    cal.set(Calendar.DAY_OF_MONTH, day)
    val parsedHour = hourStr.toIntOrNull()
    val parsedMin = minStr.toIntOrNull() ?: 0
    if (parsedHour != null) {
      var h = parsedHour.coerceIn(0, 23)
      if (ampmStr.equals("pm", ignoreCase = true) && h in 1..11) h += 12
      if (ampmStr.equals("am", ignoreCase = true) && h == 12) h = 0
      cal.set(Calendar.HOUR_OF_DAY, h)
      cal.set(Calendar.MINUTE, parsedMin.coerceIn(0, 59))
    } else {
      cal.set(Calendar.HOUR_OF_DAY, 9)
      cal.set(Calendar.MINUTE, 0)
    }
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    return cal.timeInMillis
  }
}
