package com.example.telecom

import java.util.Locale

sealed interface CallAvatarModel {
  data class Photo(val uri: String) : CallAvatarModel
  data class Initials(val text: String) : CallAvatarModel
  data object DefaultPerson : CallAvatarModel
}

/**
 * Resolves the avatar visual to show on incoming and active call screens with strict priority:
 * 1. Valid contact photo URI (with UI onError fallback to [resolveFallbackAvatar]).
 * 2. Initials derived strictly from a genuine contact name (e.g., "Philipo Dickson" -> "PD",
 *    "Faith" -> "F", "John Peter" -> "JP"). Never derives initials from phone numbers, leading
 *    zeros/+, country codes, "Unknown Caller", or "Private Number".
 * 3. [CallAvatarModel.DefaultPerson].
 */
object CallAvatarResolver {

  private val PLACEHOLDER_NAMES =
    setOf(
      "unknown",
      "unknown caller",
      "unknown number",
      "private",
      "private number",
      "no caller id",
      "caller id withheld",
      "withheld",
      "restricted",
      "blocked",
      "anonymous",
      "hidden",
      "unavailable",
      "payphone",
      "voicemail",
    )

  private val PHONE_ONLY_REGEX = Regex("^[+0-9\\s()\\-.*#,;]+$")

  fun resolve(
    displayName: String?,
    phoneNumber: String?,
    photoUri: String?,
    isSavedContact: Boolean = false,
  ): CallAvatarModel {
    val cleanPhoto = photoUri?.trim().orEmpty()
    if (cleanPhoto.isNotBlank() && isPlausiblePhotoUri(cleanPhoto)) {
      return CallAvatarModel.Photo(cleanPhoto)
    }
    return resolveFallbackAvatar(displayName, phoneNumber, isSavedContact)
  }

  fun resolveFallbackAvatar(
    displayName: String?,
    phoneNumber: String?,
    isSavedContact: Boolean = false,
  ): CallAvatarModel {
    val initials = extractSafeInitials(displayName, phoneNumber, isSavedContact)
    return if (initials != null) {
      CallAvatarModel.Initials(initials)
    } else {
      CallAvatarModel.DefaultPerson
    }
  }

  fun extractSafeInitials(
    displayName: String?,
    phoneNumber: String?,
    isSavedContact: Boolean = false,
  ): String? {
    val rawName = displayName?.trim().orEmpty()
    if (rawName.isBlank()) return null

    val lowerName = rawName.lowercase(Locale.ROOT)
    if (lowerName in PLACEHOLDER_NAMES) return null

    // Reject raw phone numbers and formatted phone-only strings
    if (PHONE_ONLY_REGEX.matches(rawName)) return null
    if (rawName.startsWith("+") || rawName.startsWith("00")) return null

    // Reject when the display name merely mirrors the phone number digits
    val nameDigits = rawName.filter { it.isDigit() }
    val phoneDigits = phoneNumber.orEmpty().filter { it.isDigit() }
    if (phoneDigits.length >= 3 && nameDigits == phoneDigits && rawName.none { it.isLetter() }) {
      return null
    }
    val normalizedName = rawName.filter { it.isLetterOrDigit() }
    val normalizedPhone = phoneNumber.orEmpty().filter { it.isLetterOrDigit() }
    if (!isSavedContact && normalizedPhone.isNotBlank() && normalizedName.equals(normalizedPhone, ignoreCase = true)) {
      return null
    }

    // Collect word tokens that start with a letter (skipping pure numbers/symbols)
    val letterWords =
      rawName
        .split(Regex("[\\s/\\-_,.]+"))
        .mapNotNull { token -> token.firstOrNull { ch -> ch.isLetter() } }

    if (letterWords.isEmpty()) return null

    // If not marked as a saved contact, require at least 2 letters total to avoid junk single symbols
    val letterCount = rawName.count { it.isLetter() }
    if (letterCount == 0) return null
    if (!isSavedContact && rawName.any { it.isDigit() } && letterCount < 2) return null

    return letterWords
      .take(2)
      .joinToString(separator = "") { it.uppercaseChar().toString() }
      .takeIf { it.isNotBlank() }
  }

  private fun isPlausiblePhotoUri(uri: String): Boolean {
    val lower = uri.lowercase(Locale.ROOT)
    return lower.startsWith("content://") ||
      lower.startsWith("file://") ||
      lower.startsWith("https://") ||
      lower.startsWith("http://") ||
      lower.startsWith("android.resource://") ||
      uri.startsWith("/")
  }
}
