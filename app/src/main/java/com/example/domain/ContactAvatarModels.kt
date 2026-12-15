package com.example.domain

import androidx.annotation.DrawableRes
import com.example.R
import java.io.File
import java.util.Locale

enum class ModernAvatarStyle(
  val id: String,
  val label: String,
  val subtitle: String,
) {
  CLASSIC("classic", "Classic", "Clean adaptive colored gradient"),
  CRYSTAL("crystal", "Crystal", "Glossy 3D glass gradient"),
  TECH("tech", "Tech", "Digital cyan circuit sphere"),
  FLOWER("flower", "Flower", "Abstract glossy floral petals"),
  NEON("neon", "Neon", "Dark center & glowing neon ring"),
  GALAXY("galaxy", "Galaxy", "Cosmic violet & golden wave");

  companion object {
    val DEFAULT: ModernAvatarStyle = CLASSIC

    fun fromId(id: String?): ModernAvatarStyle {
      val clean = id?.trim()?.lowercase(Locale.ROOT).orEmpty()
      return entries.firstOrNull { it.id == clean } ?: DEFAULT
    }

    fun fromBuiltInId(builtinId: String?): ModernAvatarStyle? =
      when (builtinId) {
        "modern_classic" -> CLASSIC
        "modern_galaxy" -> GALAXY
        "modern_tech" -> TECH
        "modern_flower" -> FLOWER
        "modern_neon" -> NEON
        "modern_crystal" -> CRYSTAL
        else -> null
      }
  }
}

data class BuiltInAvatarSpec(
  val id: String,
  val label: String,
  val style: String,
  @DrawableRes val drawableRes: Int,
)

object BuiltInAvatarCatalog {
  val ALL: List<BuiltInAvatarSpec> =
    listOf(
      BuiltInAvatarSpec("modern_classic", "Classic", "Modern", R.drawable.avatar_modern_classic),
      BuiltInAvatarSpec("modern_crystal", "Crystal", "Modern", R.drawable.avatar_modern_crystal),
      BuiltInAvatarSpec("modern_tech", "Tech", "Modern", R.drawable.avatar_modern_tech),
      BuiltInAvatarSpec("modern_flower", "Flower", "Modern", R.drawable.avatar_modern_flower),
      BuiltInAvatarSpec("modern_neon", "Neon", "Modern", R.drawable.avatar_modern_neon),
      BuiltInAvatarSpec("modern_galaxy", "Galaxy", "Modern", R.drawable.avatar_modern_galaxy),
      BuiltInAvatarSpec("builtin_01", "Cobalt Crest", "Professional", R.drawable.avatar_builtin_01),
      BuiltInAvatarSpec("builtin_02", "Emerald Studio", "Professional", R.drawable.avatar_builtin_02),
      BuiltInAvatarSpec("builtin_03", "Slate Compass", "Professional", R.drawable.avatar_builtin_03),
      BuiltInAvatarSpec("builtin_04", "Sunny Bot", "Friendly", R.drawable.avatar_builtin_04),
      BuiltInAvatarSpec("builtin_05", "Mint Owl", "Friendly", R.drawable.avatar_builtin_05),
      BuiltInAvatarSpec("builtin_06", "Coral Blossom", "Friendly", R.drawable.avatar_builtin_06),
      BuiltInAvatarSpec("builtin_07", "Aurora Wave", "Abstract", R.drawable.avatar_builtin_07),
      BuiltInAvatarSpec("builtin_08", "Prism Facet", "Abstract", R.drawable.avatar_builtin_08),
      BuiltInAvatarSpec("builtin_09", "Solar Orbit", "Abstract", R.drawable.avatar_builtin_09),
      BuiltInAvatarSpec("builtin_10", "Alpine Dawn", "Illustrated", R.drawable.avatar_builtin_10),
      BuiltInAvatarSpec("builtin_11", "Ocean Sail", "Illustrated", R.drawable.avatar_builtin_11),
      BuiltInAvatarSpec("builtin_12", "Starry Crescent", "Illustrated", R.drawable.avatar_builtin_12),
    )

  private val byId = ALL.associateBy { it.id }

  fun findById(id: String?): BuiltInAvatarSpec? = if (id.isNullOrBlank()) null else byId[id]
}

object AvatarTypeValues {
  const val GALLERY = "GALLERY"
  const val BUILTIN = "BUILTIN"
  const val AUTO_INITIAL = "AUTO_INITIAL"
}

data class CustomAvatarRecord(
  val identityKey: String,
  val normalizedPhoneKey: String,
  val contactLookupKey: String = "",
  val contactId: Long = -1L,
  val avatarType: String,
  val builtinAvatarId: String? = null,
  val customImagePath: String? = null,
)

sealed class ResolvedAvatar {
  data class CustomPhoto(val filePath: String) : ResolvedAvatar()

  data class BuiltIn(val spec: BuiltInAvatarSpec) : ResolvedAvatar()

  data class ContactPhotoUri(
    val uri: String,
    val fallbackInitial: String?,
    val colorIndex: Int,
  ) : ResolvedAvatar()

  data class InitialLetter(
    val initial: String,
    val colorIndex: Int,
  ) : ResolvedAvatar()

  data object DefaultPerson : ResolvedAvatar()
}

data class AvatarTarget(
  val address: String,
  val displayName: String,
  val isSavedContact: Boolean,
  val contactId: Long = -1L,
  val contactLookupKey: String = "",
  val devicePhotoUri: String? = null,
)

object ContactAvatarResolver {

  fun buildIdentityKey(
    contactId: Long,
    lookupKey: String,
    address: String,
  ): String {
    val cleanLookup = lookupKey.trim()
    return when {
      cleanLookup.isNotBlank() -> "lookup:$cleanLookup"
      contactId > 0L -> "cid:$contactId"
      else -> "phone:${Categorizer.matchKey(address)}"
    }
  }

  /**
   * Returns an uppercase first-letter initial ONLY for saved contacts with a real usable display
   * name. Unsaved numbers or contacts whose name is blank/numeric/phone-like return null so the
   * default person avatar is shown instead.
   */
  fun extractMeaningfulInitial(
    displayName: String?,
    rawAddress: String?,
    isSavedContact: Boolean,
  ): String? {
    if (!isSavedContact) return null
    val trimmed = displayName?.trim().orEmpty()
    if (trimmed.isBlank()) return null

    // Reject if the contact name is effectively just the phone number or punctuation/digits
    val addrNorm = rawAddress?.trim()?.let { Categorizer.normalizePhone(it) }.orEmpty()
    val nameNorm = Categorizer.normalizePhone(trimmed)
    if (trimmed.equals(rawAddress?.trim(), ignoreCase = true) ||
      (addrNorm.isNotBlank() && nameNorm == addrNorm && trimmed.none { it.isLetter() })
    ) {
      return null
    }

    val tokens = trimmed.split(Regex("\\s+")).filter { it.isNotBlank() }
    for (token in tokens) {
      val firstLetter = token.firstOrNull { it.isLetter() }
      if (firstLetter != null) {
        return firstLetter.toString().uppercase(Locale.getDefault())
      }
    }
    return null
  }

  /**
   * Deterministic FNV-1a 32-bit hash so a contact receives a stable, distinct color index across
   * app restarts, process kills, and contact display-name changes.
   */
  fun computeColorIndex(stableSeed: String, paletteSize: Int): Int {
    if (paletteSize <= 0) return 0
    val normalizedSeed = stableSeed.trim().ifBlank { "default" }
    var hash = 0x811c9dc5.toInt()
    for (ch in normalizedSeed) {
      hash = hash xor ch.code
      hash *= 0x01000193
    }
    val positive = hash and 0x7fffffff
    return positive % paletteSize
  }

  fun findMatchingRecord(
    records: Map<String, CustomAvatarRecord>,
    recordsByPhone: Map<String, CustomAvatarRecord>,
    identityKey: String,
    address: String,
  ): CustomAvatarRecord? {
    records[identityKey]?.let { return it }
    val phoneKey = Categorizer.matchKey(address)
    if (phoneKey.isNotBlank()) {
      recordsByPhone[phoneKey]?.let { return it }
    }
    return null
  }

  fun resolve(
    address: String,
    displayName: String?,
    isSavedContact: Boolean,
    contactId: Long = -1L,
    contactLookupKey: String = "",
    devicePhotoUri: String? = null,
    paletteSize: Int = 10,
    customRecord: CustomAvatarRecord? = null,
    fileExists: (String) -> Boolean = { path ->
      val f = File(path)
      f.exists() && f.isFile && f.length() > 0L
    },
  ): ResolvedAvatar {
    // Priority 1: User-selected custom gallery photo (stored in app-internal persistent storage)
    if (customRecord?.avatarType == AvatarTypeValues.GALLERY) {
      val path = customRecord.customImagePath
      if (!path.isNullOrBlank() && fileExists(path)) {
        return ResolvedAvatar.CustomPhoto(path)
      }
    }

    // Priority 2: User-selected built-in avatar
    if (customRecord?.avatarType == AvatarTypeValues.BUILTIN) {
      val spec = BuiltInAvatarCatalog.findById(customRecord.builtinAvatarId)
      if (spec != null) {
        return ResolvedAvatar.BuiltIn(spec)
      }
    }

    // Priority 3: Saved contact automatic initial-letter avatar (or existing device contact photo if
    // user has not explicitly reverted to AUTO_INITIAL)
    if (isSavedContact) {
      val initial = extractMeaningfulInitial(displayName, address, isSavedContact = true)
      val stableSeed =
        contactLookupKey.takeIf { it.isNotBlank() }
          ?: if (contactId > 0L) "cid:$contactId" else Categorizer.matchKey(address)
      val colorIndex = computeColorIndex(stableSeed, paletteSize)

      if (customRecord?.avatarType != AvatarTypeValues.AUTO_INITIAL && !devicePhotoUri.isNullOrBlank()) {
        return ResolvedAvatar.ContactPhotoUri(
          uri = devicePhotoUri,
          fallbackInitial = initial,
          colorIndex = colorIndex,
        )
      }

      if (initial != null) {
        return ResolvedAvatar.InitialLetter(
          initial = initial,
          colorIndex = colorIndex,
        )
      }
      return ResolvedAvatar.DefaultPerson
    }

    // Priority 4: Default person avatar for unsaved phone numbers
    return ResolvedAvatar.DefaultPerson
  }
}
