package com.example.official

import org.json.JSONArray
import org.json.JSONObject

enum class OfficialReactionType(val apiKey: String, val emoji: String, val label: String) {
  LOVE("love", "❤️", "Love"),
  LIKE("like", "👍", "Like"),
  FUNNY("funny", "😂", "Funny"),
  WOW("wow", "😮", "Wow"),
  SAD("sad", "😢", "Sad"),
  DISLIKE("dislike", "👎", "Dislike");

  companion object {
    fun fromApiKey(raw: String?): OfficialReactionType? {
      val clean = raw?.trim()?.lowercase().orEmpty()
      return entries.firstOrNull { it.apiKey == clean }
    }
  }
}

data class OfficialReactionSummary(
  val counts: Map<String, Int> = emptyMap(),
  val total: Int = 0,
  val myReaction: String? = null,
) {
  fun countFor(type: OfficialReactionType): Int = counts[type.apiKey] ?: 0
}

data class OfficialFeedbackItem(
  val id: String,
  val announcementId: String? = null,
  val authorLabel: String,
  val reaction: String? = null,
  val comment: String,
  val createdAt: Long,
  val reactions: OfficialReactionSummary = OfficialReactionSummary(),
)

data class OfficialFeedbackSummary(
  val totalSubmissions: Int = 0,
  val totalComments: Int = 0,
  val totalReactions: Int = 0,
  val sentiment: String = "",
)

data class OfficialFeedbackState(
  val isLoading: Boolean = false,
  val isSubmitting: Boolean = false,
  val items: List<OfficialFeedbackItem> = emptyList(),
  val summary: OfficialFeedbackSummary = OfficialFeedbackSummary(),
  val error: String? = null,
)

data class AdminFeedbackItem(
  val id: String,
  val announcementId: String? = null,
  val authorLabel: String,
  val reaction: String? = null,
  val comment: String,
  val isReviewed: Boolean = false,
  val reviewedAt: Long? = null,
  val createdAt: Long,
  val updatedAt: Long,
  val reactions: OfficialReactionSummary = OfficialReactionSummary(),
)

data class AdminFeedbackStats(
  val totalSubmissions: Int = 0,
  val totalComments: Int = 0,
  val totalReactions: Int = 0,
  val pendingReview: Int = 0,
  val reviewedCount: Int = 0,
  val sentiment: String = "",
)

data class AdminFeedbackState(
  val isLoading: Boolean = false,
  val busyItemId: String? = null,
  val items: List<AdminFeedbackItem> = emptyList(),
  val stats: AdminFeedbackStats = AdminFeedbackStats(),
  val error: String? = null,
)

/**
 * Pure JSON parser helpers for the PD MESSAGES OFFICIAL Feedback & Reactions Cloudflare Worker API.
 * Designed to fail gracefully on missing/additive fields and sanitize untrusted text.
 */
object OfficialFeedbackParser {

  const val MAX_FEEDBACK_COMMENT_LENGTH = 1000
  const val MAX_FEEDBACK_AUTHOR_LENGTH = 60

  fun parseReactionSummary(obj: JSONObject?): OfficialReactionSummary {
    if (obj == null) return OfficialReactionSummary()
    val countsObj = obj.optJSONObject("counts")
    val counts = LinkedHashMap<String, Int>()
    if (countsObj != null) {
      OfficialReactionType.entries.forEach { rx ->
        val c = countsObj.optInt(rx.apiKey, 0).coerceAtLeast(0)
        if (c > 0) counts[rx.apiKey] = c
      }
    }
    val total = obj.optInt("total", counts.values.sum()).coerceAtLeast(0)
    val myRaw = if (obj.isNull("myReaction")) null else obj.optString("myReaction")
    val myValid = OfficialReactionType.fromApiKey(myRaw)?.apiKey
    return OfficialReactionSummary(
      counts = counts,
      total = total,
      myReaction = myValid,
    )
  }

  fun parseAnnouncementReactionsMap(rawJson: String): Map<String, OfficialReactionSummary> {
    val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return emptyMap()
    val array = root.optJSONArray("announcements") ?: return emptyMap()
    val out = LinkedHashMap<String, OfficialReactionSummary>(array.length())
    for (i in 0 until array.length()) {
      val item = array.optJSONObject(i) ?: continue
      val id = OfficialSanitizer.sanitizeText(item.optString("id"), 128)
      if (id.isBlank()) continue
      val reactionsObj = item.optJSONObject("reactions")
      if (reactionsObj != null) {
        out[id] = parseReactionSummary(reactionsObj)
      }
    }
    return out
  }

  fun parseFeedbackListPayload(rawJson: String): Pair<List<OfficialFeedbackItem>, OfficialFeedbackSummary> {
    val root = JSONObject(rawJson)
    val itemsArr = root.optJSONArray("items") ?: JSONArray()
    val items = buildList {
      for (i in 0 until itemsArr.length()) {
        val obj = itemsArr.optJSONObject(i) ?: continue
        val id = OfficialSanitizer.sanitizeText(obj.optString("id"), 128)
        if (id.isBlank()) continue
        val comment = OfficialSanitizer.sanitizeText(obj.optString("comment"), MAX_FEEDBACK_COMMENT_LENGTH)
        val reaction =
          if (obj.isNull("reaction")) null else OfficialReactionType.fromApiKey(obj.optString("reaction"))?.apiKey
        if (comment.isBlank() && reaction == null) continue
        add(
          OfficialFeedbackItem(
            id = id,
            announcementId = if (obj.isNull("announcementId")) null else OfficialSanitizer.sanitizeText(obj.optString("announcementId"), 128).takeIf { it.isNotBlank() },
            authorLabel =
              OfficialSanitizer.sanitizeText(obj.optString("authorLabel"), MAX_FEEDBACK_AUTHOR_LENGTH)
                .ifBlank { "PD User" },
            reaction = reaction,
            comment = comment,
            createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
            reactions = parseReactionSummary(obj.optJSONObject("reactions")),
          )
        )
      }
    }
    val summaryObj = root.optJSONObject("summary")
    val summary =
      OfficialFeedbackSummary(
        totalSubmissions = summaryObj?.optInt("totalSubmissions", items.size) ?: items.size,
        totalComments = summaryObj?.optInt("totalComments", items.count { it.comment.isNotBlank() }) ?: items.count { it.comment.isNotBlank() },
        totalReactions = summaryObj?.optInt("totalReactions", 0) ?: 0,
        sentiment = OfficialSanitizer.sanitizeText(summaryObj?.optString("sentiment").orEmpty(), 40),
      )
    return items to summary
  }

  fun parseAdminFeedbackPayload(rawJson: String): Pair<List<AdminFeedbackItem>, AdminFeedbackStats> {
    val root = JSONObject(rawJson)
    val itemsArr = root.optJSONArray("items") ?: JSONArray()
    val items = buildList {
      for (i in 0 until itemsArr.length()) {
        val obj = itemsArr.optJSONObject(i) ?: continue
        val id = OfficialSanitizer.sanitizeText(obj.optString("id"), 128)
        if (id.isBlank()) continue
        val comment = OfficialSanitizer.sanitizeText(obj.optString("comment"), MAX_FEEDBACK_COMMENT_LENGTH)
        val reaction =
          if (obj.isNull("reaction")) null else OfficialReactionType.fromApiKey(obj.optString("reaction"))?.apiKey
        if (comment.isBlank() && reaction == null) continue
        val createdAt = obj.optLong("createdAt", System.currentTimeMillis())
        add(
          AdminFeedbackItem(
            id = id,
            announcementId = if (obj.isNull("announcementId")) null else OfficialSanitizer.sanitizeText(obj.optString("announcementId"), 128).takeIf { it.isNotBlank() },
            authorLabel =
              OfficialSanitizer.sanitizeText(obj.optString("authorLabel"), MAX_FEEDBACK_AUTHOR_LENGTH)
                .ifBlank { "PD User" },
            reaction = reaction,
            comment = comment,
            isReviewed = obj.optBoolean("isReviewed", false),
            reviewedAt = if (obj.isNull("reviewedAt")) null else obj.optLong("reviewedAt").takeIf { it > 0L },
            createdAt = createdAt,
            updatedAt = obj.optLong("updatedAt", createdAt),
            reactions = parseReactionSummary(obj.optJSONObject("reactions")),
          )
        )
      }
    }
    val statsObj = root.optJSONObject("stats")
    val stats =
      AdminFeedbackStats(
        totalSubmissions = statsObj?.optInt("totalSubmissions", items.size) ?: items.size,
        totalComments = statsObj?.optInt("totalComments", items.count { it.comment.isNotBlank() }) ?: items.count { it.comment.isNotBlank() },
        totalReactions = statsObj?.optInt("totalReactions", 0) ?: 0,
        pendingReview = statsObj?.optInt("pendingReview", items.count { !it.isReviewed }) ?: items.count { !it.isReviewed },
        reviewedCount = statsObj?.optInt("reviewedCount", items.count { it.isReviewed }) ?: items.count { it.isReviewed },
        sentiment = OfficialSanitizer.sanitizeText(statsObj?.optString("sentiment").orEmpty(), 40),
      )
    return items to stats
  }
}
