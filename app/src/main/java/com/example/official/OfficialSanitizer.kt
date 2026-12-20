package com.example.official

import java.net.URI

/**
 * Sanitizes untrusted announcement text and validates external/backend URLs for
 * the PD Official Communication Center. Never permits raw HTML, script tags, or
 * dangerous URL schemes such as javascript:, data:, or file:.
 */
object OfficialSanitizer {

  private val SCRIPT_OR_STYLE_REGEX =
    Regex("(?is)<(script|style|iframe|object|embed)[^>]*>.*?</\\1>")
  private val HTML_TAG_REGEX = Regex("<[^>]*>")
  private val CONTROL_CHARS_REGEX = Regex("[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F\\u007F]")

  fun sanitizeText(raw: String?, maxLength: Int = 4000): String {
    if (raw.isNullOrBlank()) return ""
    var cleaned = raw.replace("\r\n", "\n").replace('\r', '\n')
    cleaned = SCRIPT_OR_STYLE_REGEX.replace(cleaned, "")
    cleaned = HTML_TAG_REGEX.replace(cleaned, "")
    cleaned = CONTROL_CHARS_REGEX.replace(cleaned, "")
    cleaned = cleaned.trim()
    return if (cleaned.length > maxLength) cleaned.take(maxLength).trimEnd() else cleaned
  }

  /**
   * Validates user-facing action/attachment URLs. Strictly HTTPS only.
   * Rejects javascript:, data:, file:, intent:, http:, and malformed URIs.
   */
  fun sanitizeHttpsUrl(raw: String?): String {
    val trimmed = raw?.trim().orEmpty()
    if (trimmed.isEmpty() || trimmed.length > 1024) return ""
    val lower = trimmed.lowercase()
    if (!lower.startsWith("https://")) return ""
    val uri = runCatching { URI(trimmed) }.getOrNull() ?: return ""
    val host = uri.host?.trim().orEmpty()
    if (uri.scheme?.lowercase() != "https" || host.isBlank()) return ""
    if (uri.userInfo != null) return ""
    return trimmed
  }

  /**
   * Validates the Official Communication Server base URL.
   * Production requires HTTPS. Loopback hosts (localhost, 127.0.0.1, 10.0.2.2)
   * are permitted over HTTP strictly for local developer testing.
   */
  fun sanitizeBackendBaseUrl(raw: String?): String {
    val trimmed = raw?.trim()?.trimEnd('/').orEmpty()
    if (trimmed.isEmpty() || trimmed.length > 512) return ""
    val uri = runCatching { URI(trimmed) }.getOrNull() ?: return ""
    val scheme = uri.scheme?.lowercase().orEmpty()
    val host = uri.host?.lowercase()?.trim().orEmpty()
    if (host.isBlank() || uri.userInfo != null) return ""
    if (scheme == "https") return trimmed
    val isLoopback = host == "localhost" || host == "127.0.0.1" || host == "10.0.2.2"
    if (scheme == "http" && isLoopback) return trimmed
    return ""
  }

  /**
   * Resolves an official channel avatar URL returned by the server.
   * Accepts either a strict https:// URL or a server-hosted /api/v1/channel/avatar path.
   */
  fun resolveAvatarUrl(raw: String?, backendBaseUrl: String): String {
    val trimmed = raw?.trim().orEmpty()
    if (trimmed.isEmpty() || trimmed.length > 1024) return ""
    if (trimmed.startsWith("/api/v1/channel/avatar") &&
      !trimmed.contains("..") &&
      !trimmed.contains("\\")
    ) {
      val cleanBase = sanitizeBackendBaseUrl(backendBaseUrl)
      return if (cleanBase.isNotBlank()) "$cleanBase$trimmed" else ""
    }
    return sanitizeHttpsUrl(trimmed)
  }

  val validCategories =
    listOf(
      "ANNOUNCEMENT",
      "FEATURE",
      "SECURITY",
      "MAINTENANCE",
      "RELEASE_NOTE",
      "SUPPORT",
    )

  val validPriorities = listOf("LOW", "NORMAL", "HIGH", "URGENT")

  val validAudiences = listOf("ALL", "ANDROID_APP", "BETA")

  val validStatuses = listOf("DRAFT", "SCHEDULED", "PUBLISHED", "FAILED", "ARCHIVED")

  fun normalizeCategory(raw: String?): String {
    val upper = raw?.trim()?.uppercase().orEmpty()
    return if (upper in validCategories) upper else "ANNOUNCEMENT"
  }

  fun normalizePriority(raw: String?): String {
    val upper = raw?.trim()?.uppercase().orEmpty()
    return if (upper in validPriorities) upper else "NORMAL"
  }

  fun normalizeAudience(raw: String?): String {
    val upper = raw?.trim()?.uppercase().orEmpty()
    return if (upper in validAudiences) upper else "ALL"
  }

  fun categoryLabel(category: String): String =
    when (normalizeCategory(category)) {
      "FEATURE" -> "Feature"
      "SECURITY" -> "Security"
      "MAINTENANCE" -> "Maintenance"
      "RELEASE_NOTE" -> "Release Info"
      "SUPPORT" -> "Support"
      else -> "Announcement"
    }

  fun priorityLabel(priority: String): String =
    when (normalizePriority(priority)) {
      "URGENT" -> "Urgent"
      "HIGH" -> "High"
      "LOW" -> "Low"
      else -> "Normal"
    }
}
