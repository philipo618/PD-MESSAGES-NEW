package com.example.emoji

import android.content.Context
import org.json.JSONObject

data class AnimatedEmojiEntry(
  val emoji: String,
  val codepoints: String,
  val name: String,
  val category: String,
  val assetFile: String,
  val bytes: Int,
) {
  val assetPath: String get() = "noto_emoji/$assetFile"
}

/**
 * Pure offline catalog & Unicode sequence matcher for bundled Google Noto Emoji Animation
 * Lottie JSON assets (`app/src/main/assets/noto_emoji/`).
 *
 * - Zero internet requests or remote fetches.
 * - Matches exact multi-code-point ZWJ sequences (e.g. ❤️‍🔥, ❤️‍🩹) and skin tones (e.g. 👍🏽, 🙏🏽).
 * - Normalizes variation selector-16 (`U+FE0F`) cleanly so both `❤️` and `❤` match.
 * - Returns null for unbundled sequences so callers gracefully fall back to native Unicode emoji.
 */
object AnimatedEmojiCatalog {

  const val MANIFEST_ASSET_PATH = "noto_emoji/manifest.json"
  val CATEGORIES = listOf("Recent", "All", "Smileys", "Hearts", "Gestures", "Holiday")

  val REGULAR_EMOJIS: List<String> = listOf(
    "😀", "😃", "😄", "😁", "😆", "😅", "🤣", "😂",
    "🙂", "🙃", "😉", "😊", "😇", "🥰", "😍", "🤩",
    "😘", "😗", "😚", "😋", "😛", "😜", "🤪", "😝",
    "🤗", "🤭", "🤔", "🤨", "😐", "😑", "😶", "😏",
    "😒", "🙄", "😬", "😴", "😔", "😕", "🙁", "😮",
    "😲", "😳", "🥺", "😢", "😭", "😱", "😡", "😠",
    "❤️", "🧡", "💛", "💚", "💙", "💜", "🖤", "🤍",
    "💔", "❤️‍🔥", "❤️‍🩹", "💖", "💕", "💗", "💓", "💞",
    "👍", "👍🏽", "👎", "👏", "🙌", "🙏", "🙏🏽", "🤝",
    "👌", "✌️", "🤞", "🤟", "👋", "💪", "✨", "🔥",
    "💯", "🎉", "🎊", "🎁", "🎄", "🎅", "🤶", "⛄",
    "☃️", "❄️", "🌟", "⭐", "🔔", "🕯️", "🎆", "🎇",
    "🥂", "🎂", "🎈", "🎶", "💐", "🌹", "💋", "☕",
  )

  private val lock = Any()
  @Volatile private var loaded: Boolean = false
  @Volatile private var cachedEntries: List<AnimatedEmojiEntry> = emptyList()
  @Volatile private var cachedLookup: Map<String, AnimatedEmojiEntry> = emptyMap()
  @Volatile private var cachedManifestLicense: String = ""

  fun ensureLoaded(context: Context): List<AnimatedEmojiEntry> {
    if (loaded) return cachedEntries
    synchronized(lock) {
      if (loaded) return cachedEntries
      val jsonText =
        runCatching {
          context.assets.open(MANIFEST_ASSET_PATH).bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrNull()
      if (!jsonText.isNullOrBlank()) {
        loadFromManifestJson(jsonText)
      }
      loaded = true
      return cachedEntries
    }
  }

  /**
   * Parses and indexes manifest JSON directly (also used in JVM unit tests without network).
   */
  fun loadFromManifestJson(jsonText: String): List<AnimatedEmojiEntry> {
    synchronized(lock) {
      val root = JSONObject(jsonText)
      cachedManifestLicense = root.optString("license", "")
      val array = root.optJSONArray("assets")
      val list = mutableListOf<AnimatedEmojiEntry>()
      val map = HashMap<String, AnimatedEmojiEntry>()
      if (array != null) {
        for (i in 0 until array.length()) {
          val obj = array.getJSONObject(i)
          val entry =
            AnimatedEmojiEntry(
              emoji = obj.getString("emoji"),
              codepoints = obj.getString("codepoints").trim().lowercase(),
              name = obj.optString("name", ""),
              category = obj.optString("category", "Smileys"),
              assetFile = obj.getString("assetFile"),
              bytes = obj.optInt("bytes", 0),
            )
          list.add(entry)
          map[normalizeKey(entry.codepoints)] = entry
          map[toNormalizedCodepointsKey(entry.emoji)] = entry
        }
      }
      cachedEntries = list
      cachedLookup = map
      loaded = true
      return cachedEntries
    }
  }

  fun allEntries(context: Context): List<AnimatedEmojiEntry> = ensureLoaded(context)

  fun allEntriesIfLoaded(): List<AnimatedEmojiEntry> = cachedEntries

  fun manifestLicense(): String = cachedManifestLicense

  fun findAssetForEmoji(emoji: String, context: Context? = null): AnimatedEmojiEntry? {
    if (context != null) ensureLoaded(context)
    val clean = emoji.trim()
    if (clean.isEmpty()) return null
    val key = toNormalizedCodepointsKey(clean)
    if (key.isEmpty()) return null
    cachedLookup[key]?.let { return it }
    // Fallback check stripping variation selectors already done; do NOT match arbitrary text
    return null
  }

  fun searchAnimated(
    entries: List<AnimatedEmojiEntry>,
    query: String,
    category: String,
    recentEmojis: List<String>,
  ): List<AnimatedEmojiEntry> {
    val q = query.trim().lowercase()
    val filteredByCat =
      when (category) {
        "All" -> entries
        "Recent" -> {
          val byEmoji = entries.associateBy { toNormalizedCodepointsKey(it.emoji) }
          val recentMatched = recentEmojis.mapNotNull { byEmoji[toNormalizedCodepointsKey(it)] }
          if (recentMatched.isNotEmpty()) recentMatched else entries.take(12)
        }
        else -> entries.filter { it.category.equals(category, ignoreCase = true) }
      }
    if (q.isEmpty()) return filteredByCat
    return entries.filter { entry ->
      entry.name.lowercase().contains(q) ||
        entry.category.lowercase().contains(q) ||
        entry.emoji.contains(q)
    }
  }

  fun searchRegular(query: String): List<String> {
    val q = query.trim().lowercase()
    if (q.isEmpty()) return REGULAR_EMOJIS
    val matchedNames =
      cachedEntries
        .filter { it.name.lowercase().contains(q) || it.category.lowercase().contains(q) }
        .map { toNormalizedCodepointsKey(it.emoji) }
        .toSet()
    return REGULAR_EMOJIS.filter { emoji ->
      emoji.contains(q) || matchedNames.contains(toNormalizedCodepointsKey(emoji))
    }
  }

  /**
   * Converts a Unicode emoji sequence to a normalized lowercase underscore-separated hex key,
   * preserving ZWJ (`200d`) and skin-tone modifiers (`1f3fb..1f3ff`) while ignoring `fe0f`/`fe0e`
   * variation selectors. Returns "" for plain ASCII/punctuation/digits.
   */
  fun toNormalizedCodepointsKey(text: String): String {
    if (text.isEmpty()) return ""
    val parts = mutableListOf<String>()
    var i = 0
    while (i < text.length) {
      val cp = text.codePointAt(i)
      i += Character.charCount(cp)
      if (cp == 0xFE0F || cp == 0xFE0E) continue
      if (cp <= 0x7F) return "" // Reject ASCII letters, digits, punctuation, spaces
      parts.add(cp.toString(16).lowercase())
    }
    return parts.joinToString("_")
  }

  fun parseRecentCsv(csv: String?): List<String> {
    if (csv.isNullOrBlank()) return emptyList()
    return csv.split(",").map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(24)
  }

  private fun normalizeKey(raw: String): String =
    raw.split("_", "-").filter { it.isNotBlank() && it != "fe0f" && it != "fe0e" }.joinToString("_")
}
