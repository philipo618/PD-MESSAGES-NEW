package com.example.official

import android.content.Context
import com.example.data.local.OfficialAnnouncementDao
import com.example.data.local.OfficialAnnouncementEntity
import com.example.data.local.PreferencesRepository
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

sealed class OfficialApiResult<out T> {
  data class Success<T>(val value: T) : OfficialApiResult<T>()
  data class Error(val message: String, val code: Int = 0) : OfficialApiResult<Nothing>()
}

data class OfficialSyncStatus(
  val isSyncing: Boolean = false,
  val lastSyncMs: Long = 0L,
  val lastError: String? = null,
  val isConfigured: Boolean = false,
)

data class AdminAnnouncementDraft(
  val id: String? = null,
  val title: String,
  val body: String,
  val category: String = "ANNOUNCEMENT",
  val priority: String = "NORMAL",
  val audience: String = "ALL",
  val attachmentUrl: String = "",
  val actionUrl: String = "",
  val actionLabel: String = "",
  val scheduledAt: Long? = null,
  val isPinned: Boolean = false,
)

data class AdminAnnouncementRecord(
  val id: String,
  val title: String,
  val body: String,
  val category: String,
  val priority: String,
  val audience: String,
  val attachmentUrl: String,
  val actionUrl: String,
  val actionLabel: String,
  val status: String,
  val isPinned: Boolean,
  val createdAt: Long,
  val updatedAt: Long,
  val publishedAt: Long?,
  val scheduledAt: Long?,
  val editedAt: Long?,
  val deliveredCount: Int,
  val readCount: Int,
  val editHistoryCount: Int,
  val errorMessage: String,
)

data class AdminStatsSummary(
  val total: Int = 0,
  val draft: Int = 0,
  val scheduled: Int = 0,
  val published: Int = 0,
  val failed: Int = 0,
  val archived: Int = 0,
  val totalDeliveries: Int = 0,
  val totalReads: Int = 0,
)

data class AdminChannelProfile(
  val displayName: String = "PD MESSAGES OFFICIAL",
  val avatarUrl: String = "",
  val updatedAt: Long = 0L,
)

data class AdminSessionState(
  val isAuthenticated: Boolean = false,
  val expiresAtMs: Long = 0L,
  val isBusy: Boolean = false,
  val error: String? = null,
  val records: List<AdminAnnouncementRecord> = emptyList(),
  val stats: AdminStatsSummary = AdminStatsSummary(),
  val channelProfile: AdminChannelProfile = AdminChannelProfile(),
)

/**
 * Shared client repository for the PD Official Communication Center.
 *
 * Security guarantees:
 * - No admin password is ever hardcoded, stored, or logged.
 * - Admin Bearer session tokens stay strictly in memory and are cleared on logout/expiry.
 * - All inbound announcement text and URLs are sanitized via [OfficialSanitizer].
 * - Announcements never write to Android's carrier SMS provider and never trigger APK installation.
 * - Local deletion creates a tombstone so deleted items never reappear on subsequent syncs
 *   and never delete server records.
 */
class OfficialCommunicationRepository(
  private val context: Context,
  private val dao: OfficialAnnouncementDao,
  private val preferencesRepository: PreferencesRepository,
) {

  private val _syncStatus = MutableStateFlow(OfficialSyncStatus())
  val syncStatus: StateFlow<OfficialSyncStatus> = _syncStatus.asStateFlow()

  private val _adminSession = MutableStateFlow(AdminSessionState())
  val adminSession: StateFlow<AdminSessionState> = _adminSession.asStateFlow()

  private val _announcementReactions = MutableStateFlow<Map<String, OfficialReactionSummary>>(emptyMap())
  val announcementReactions: StateFlow<Map<String, OfficialReactionSummary>> = _announcementReactions.asStateFlow()

  private val _feedbackState = MutableStateFlow(OfficialFeedbackState())
  val feedbackState: StateFlow<OfficialFeedbackState> = _feedbackState.asStateFlow()

  private val _adminFeedbackState = MutableStateFlow(AdminFeedbackState())
  val adminFeedbackState: StateFlow<AdminFeedbackState> = _adminFeedbackState.asStateFlow()

  // Strictly in-memory session token; never written to DataStore or Room.
  @Volatile private var adminToken: String? = null

  private val clientDeviceId: String by lazy {
    val sp = context.getSharedPreferences("pd_official_client", Context.MODE_PRIVATE)
    val existing = sp.getString("device_id", null)
    if (!existing.isNullOrBlank()) {
      existing
    } else {
      val generated = UUID.randomUUID().toString()
      sp.edit().putString("device_id", generated).apply()
      generated
    }
  }

  fun observeVisibleAnnouncements(): Flow<List<OfficialAnnouncementEntity>> = dao.observeVisible()

  fun observeUnreadCount(): Flow<Int> = dao.observeUnreadCount()

  suspend fun markRead(id: String) {
    dao.markRead(id)
    val baseUrl = getConfiguredBaseUrl() ?: return
    withContext(Dispatchers.IO) {
      runCatching {
        performRequest(
          urlString = "$baseUrl/api/v1/announcements/${encodePathSegment(id)}/read",
          method = "POST",
          body = JSONObject().put("deviceId", clientDeviceId),
        )
      }
    }
  }

  suspend fun markAllRead() {
    dao.markAllRead()
  }

  suspend fun deleteLocally(id: String) {
    dao.deleteLocallyWithTombstone(id)
  }

  suspend fun clearAllLocally() {
    dao.clearAllLocallyWithTombstones()
  }

  /**
   * Synchronizes published official announcements from the configured HTTPS backend.
   * Returns newly inserted (non-tombstoned) announcements suitable for notifying the user.
   */
  suspend fun syncAnnouncements(): OfficialApiResult<List<OfficialAnnouncementEntity>> =
    withContext(Dispatchers.IO) {
      val prefs = preferencesRepository.preferencesFlow.first()
      val baseUrl = OfficialSanitizer.sanitizeBackendBaseUrl(prefs.officialBackendUrl)
      if (baseUrl.isBlank()) {
        _syncStatus.value =
          OfficialSyncStatus(
            isSyncing = false,
            lastSyncMs = prefs.officialLastSyncMs,
            lastError = null,
            isConfigured = false,
          )
        return@withContext OfficialApiResult.Success(emptyList())
      }

      _syncStatus.value =
        _syncStatus.value.copy(isSyncing = true, lastError = null, isConfigured = true)

      val sinceParam = if (prefs.officialLastSyncMs > 0L) prefs.officialLastSyncMs - 60_000L else 0L
      val encodedClientId = encodeQuery(clientDeviceId)
      val response =
        performRequest(
          urlString = "$baseUrl/api/v1/announcements?since=$sinceParam&deviceId=$encodedClientId&clientId=$encodedClientId",
          method = "GET",
        )

      when (response) {
        is OfficialApiResult.Error -> {
          _syncStatus.value =
            _syncStatus.value.copy(
              isSyncing = false,
              lastSyncMs = prefs.officialLastSyncMs,
              lastError = response.message,
              isConfigured = true,
            )
          response
        }
        is OfficialApiResult.Success -> {
          val parsedProfile = runCatching { parseChannelProfile(JSONObject(response.value), baseUrl) }.getOrNull()
          val parsed =
            runCatching { parseAnnouncementsPayload(response.value) }.getOrElse {
              val msg = "Invalid response from Official Communication server."
              _syncStatus.value =
                _syncStatus.value.copy(
                  isSyncing = false,
                  lastError = msg,
                  isConfigured = true,
                )
              return@withContext OfficialApiResult.Error(msg)
            }
          val insertedNew = dao.upsertSyncedBatch(parsed)
          val parsedReactions = OfficialFeedbackParser.parseAnnouncementReactionsMap(response.value)
          if (parsedReactions.isNotEmpty()) {
            _announcementReactions.value = _announcementReactions.value + parsedReactions
          }
          if (parsedProfile != null) {
            preferencesRepository.updateOfficialChannelProfile(
              displayName = parsedProfile.displayName,
              avatarUrl = parsedProfile.avatarUrl,
            )
            _adminSession.value = _adminSession.value.copy(channelProfile = parsedProfile)
          }
          val now = System.currentTimeMillis()
          preferencesRepository.updateOfficialLastSyncMs(now)
          _syncStatus.value =
            OfficialSyncStatus(
              isSyncing = false,
              lastSyncMs = now,
              lastError = null,
              isConfigured = true,
            )
          OfficialApiResult.Success(insertedNew)
        }
      }
    }

  // ---- Public Feedback & Reactions (no admin auth required) ----

  suspend fun toggleAnnouncementReaction(
    announcementId: String,
    reaction: OfficialReactionType,
  ): OfficialApiResult<OfficialReactionSummary> =
    withContext(Dispatchers.IO) {
      val baseUrl =
        getConfiguredBaseUrl()
          ?: return@withContext OfficialApiResult.Error("Official server URL is not configured.")
      val current = _announcementReactions.value[announcementId]
      val isRemoving = current?.myReaction == reaction.apiKey
      val resp =
        if (isRemoving) {
          performRequest(
            urlString =
              "$baseUrl/api/v1/reactions?targetType=announcement&targetId=${encodeQuery(announcementId)}&clientId=${encodeQuery(clientDeviceId)}",
            method = "DELETE",
          )
        } else {
          performRequest(
            urlString = "$baseUrl/api/v1/reactions",
            method = "POST",
            body =
              JSONObject()
                .put("targetType", "announcement")
                .put("targetId", announcementId)
                .put("clientId", clientDeviceId)
                .put("reaction", reaction.apiKey),
          )
        }
      when (resp) {
        is OfficialApiResult.Error -> resp
        is OfficialApiResult.Success -> {
          val summary =
            runCatching {
              OfficialFeedbackParser.parseReactionSummary(JSONObject(resp.value).optJSONObject("reactions"))
            }.getOrDefault(OfficialReactionSummary())
          _announcementReactions.value = _announcementReactions.value + (announcementId to summary)
          OfficialApiResult.Success(summary)
        }
      }
    }

  suspend fun fetchPublicFeedback(): OfficialApiResult<List<OfficialFeedbackItem>> =
    withContext(Dispatchers.IO) {
      val baseUrl =
        getConfiguredBaseUrl()
          ?: return@withContext OfficialApiResult.Error("Official server URL is not configured.")
      _feedbackState.value = _feedbackState.value.copy(isLoading = true, error = null)
      val resp =
        performRequest(
          urlString = "$baseUrl/api/v1/feedback?clientId=${encodeQuery(clientDeviceId)}",
          method = "GET",
        )
      when (resp) {
        is OfficialApiResult.Error -> {
          _feedbackState.value = _feedbackState.value.copy(isLoading = false, error = resp.message)
          resp
        }
        is OfficialApiResult.Success -> {
          val parsed =
            runCatching { OfficialFeedbackParser.parseFeedbackListPayload(resp.value) }
              .getOrElse {
                val msg = "Invalid feedback response from server."
                _feedbackState.value = _feedbackState.value.copy(isLoading = false, error = msg)
                return@withContext OfficialApiResult.Error(msg)
              }
          _feedbackState.value =
            _feedbackState.value.copy(
              isLoading = false,
              items = parsed.first,
              summary = parsed.second,
              error = null,
            )
          OfficialApiResult.Success(parsed.first)
        }
      }
    }

  suspend fun submitPublicFeedback(
    authorLabel: String,
    reaction: OfficialReactionType?,
    comment: String,
    announcementId: String? = null,
  ): OfficialApiResult<Unit> =
    withContext(Dispatchers.IO) {
      val baseUrl =
        getConfiguredBaseUrl()
          ?: return@withContext OfficialApiResult.Error("Official server URL is not configured.")
      val cleanComment = OfficialSanitizer.sanitizeText(comment, OfficialFeedbackParser.MAX_FEEDBACK_COMMENT_LENGTH)
      if (cleanComment.isBlank() && reaction == null) {
        return@withContext OfficialApiResult.Error("Choose a reaction or write a feedback comment.")
      }
      val cleanAuthor =
        OfficialSanitizer.sanitizeText(authorLabel, OfficialFeedbackParser.MAX_FEEDBACK_AUTHOR_LENGTH)
          .ifBlank { "PD User" }
      val payload =
        JSONObject()
          .put("clientId", clientDeviceId)
          .put("authorLabel", cleanAuthor)
          .put("comment", cleanComment)
          .apply {
            if (reaction != null) put("reaction", reaction.apiKey)
            if (!announcementId.isNullOrBlank()) put("announcementId", announcementId)
          }
      _feedbackState.value = _feedbackState.value.copy(isSubmitting = true, error = null)
      val resp =
        performRequest(
          urlString = "$baseUrl/api/v1/feedback",
          method = "POST",
          body = payload,
        )
      when (resp) {
        is OfficialApiResult.Error -> {
          _feedbackState.value = _feedbackState.value.copy(isSubmitting = false, error = resp.message)
          resp
        }
        is OfficialApiResult.Success -> {
          _feedbackState.value = _feedbackState.value.copy(isSubmitting = false, error = null)
          fetchPublicFeedback()
          OfficialApiResult.Success(Unit)
        }
      }
    }

  // ---- Password-only Admin Operations (token in memory only) ----

  suspend fun adminLogin(password: String): OfficialApiResult<Unit> =
    withContext(Dispatchers.IO) {
      val baseUrl =
        getConfiguredBaseUrl()
          ?: return@withContext failAdmin("Configure a valid HTTPS server URL first.")
      if (password.isBlank()) {
        return@withContext failAdmin("Enter the admin password.")
      }
      _adminSession.value = _adminSession.value.copy(isBusy = true, error = null)
      val resp =
        performRequest(
          urlString = "$baseUrl/api/v1/admin/login",
          method = "POST",
          body = JSONObject().put("password", password),
        )
      when (resp) {
        is OfficialApiResult.Error -> failAdmin(resp.message, resp.code)
        is OfficialApiResult.Success -> {
          val obj = runCatching { JSONObject(resp.value) }.getOrNull()
          val token = obj?.optString("token").orEmpty()
          val expiresAt = obj?.optLong("expiresAt", 0L) ?: 0L
          if (token.isBlank()) {
            return@withContext failAdmin("Server did not issue a valid session token.")
          }
          adminToken = token
          _adminSession.value =
            _adminSession.value.copy(
              isAuthenticated = true,
              expiresAtMs = expiresAt,
              isBusy = false,
              error = null,
            )
          refreshAdminDashboard()
          OfficialApiResult.Success(Unit)
        }
      }
    }

  suspend fun adminLogout() =
    withContext(Dispatchers.IO) {
      val token = adminToken
      val baseUrl = getConfiguredBaseUrl()
      adminToken = null
      _adminSession.value = AdminSessionState()
      _adminFeedbackState.value = AdminFeedbackState()
      if (!token.isNullOrBlank() && !baseUrl.isNullOrBlank()) {
        runCatching {
          performRequest(
            urlString = "$baseUrl/api/v1/admin/logout",
            method = "POST",
            bearerToken = token,
          )
        }
      }
    }

  suspend fun changeAdminPassword(
    currentPassword: String,
    newPassword: String,
  ): OfficialApiResult<Unit> =
    withContext(Dispatchers.IO) {
      val baseUrl =
        getConfiguredBaseUrl()
          ?: return@withContext OfficialApiResult.Error("Server URL is not configured.")
      val token =
        adminToken ?: return@withContext OfficialApiResult.Error("Admin session required.")
      if (newPassword.length < 8) {
        return@withContext OfficialApiResult.Error("New password must be at least 8 characters.")
      }
      _adminSession.value = _adminSession.value.copy(isBusy = true, error = null)
      val resp =
        performRequest(
          urlString = "$baseUrl/api/v1/admin/change-password",
          method = "POST",
          body =
            JSONObject()
              .put("currentPassword", currentPassword)
              .put("newPassword", newPassword),
          bearerToken = token,
        )
      when (resp) {
        is OfficialApiResult.Error -> handleAdminError(resp)
        is OfficialApiResult.Success -> {
          val rotated = runCatching { JSONObject(resp.value).optString("token") }.getOrNull()
          val expiresAt = runCatching { JSONObject(resp.value).optLong("expiresAt", 0L) }.getOrDefault(0L)
          if (!rotated.isNullOrBlank()) {
            adminToken = rotated
            _adminSession.value =
              _adminSession.value.copy(isBusy = false, expiresAtMs = expiresAt, error = null)
          } else {
            _adminSession.value = _adminSession.value.copy(isBusy = false, error = null)
          }
          OfficialApiResult.Success(Unit)
        }
      }
    }

  suspend fun refreshAdminDashboard(): OfficialApiResult<Unit> =
    withContext(Dispatchers.IO) {
      val baseUrl =
        getConfiguredBaseUrl()
          ?: return@withContext failAdmin("Server URL is not configured.")
      val token = adminToken ?: return@withContext failAdmin("Sign in required.", 401)
      _adminSession.value = _adminSession.value.copy(isBusy = true, error = null)
      val listResp =
        performRequest(
          urlString = "$baseUrl/api/v1/admin/announcements",
          method = "GET",
          bearerToken = token,
        )
      val statsResp =
        performRequest(
          urlString = "$baseUrl/api/v1/admin/stats",
          method = "GET",
          bearerToken = token,
        )
      val profileResp =
        performRequest(
          urlString = "$baseUrl/api/v1/admin/profile",
          method = "GET",
          bearerToken = token,
        )
      if (listResp is OfficialApiResult.Error) {
        return@withContext handleAdminError(listResp)
      }
      val records =
        runCatching { parseAdminRecords((listResp as OfficialApiResult.Success).value) }
          .getOrElse { return@withContext failAdmin("Could not parse admin announcements list.") }
      val stats =
        if (statsResp is OfficialApiResult.Success) {
          runCatching { parseStats(statsResp.value) }.getOrDefault(AdminStatsSummary())
        } else {
          AdminStatsSummary(total = records.size)
        }
      val profile =
        if (profileResp is OfficialApiResult.Success) {
          runCatching { parseChannelProfile(JSONObject(profileResp.value), baseUrl) }.getOrNull()
        } else {
          null
        }
      if (profile != null) {
        preferencesRepository.updateOfficialChannelProfile(
          displayName = profile.displayName,
          avatarUrl = profile.avatarUrl,
        )
      }
      _adminSession.value =
        _adminSession.value.copy(
          isAuthenticated = true,
          isBusy = false,
          error = null,
          records = records,
          stats = stats,
          channelProfile = profile ?: _adminSession.value.channelProfile,
        )
      fetchAdminFeedback()
      OfficialApiResult.Success(Unit)
    }

  suspend fun fetchAdminFeedback(
    statusFilter: String = "all",
    reactionFilter: String = "all",
    searchQuery: String = "",
    sortOrder: String = "newest",
  ): OfficialApiResult<List<AdminFeedbackItem>> =
    withContext(Dispatchers.IO) {
      val baseUrl =
        getConfiguredBaseUrl()
          ?: return@withContext OfficialApiResult.Error("Server URL is not configured.")
      val token = adminToken ?: return@withContext OfficialApiResult.Error("Sign in required.", 401)
      _adminFeedbackState.value = _adminFeedbackState.value.copy(isLoading = true, error = null)
      val qs =
        "status=${encodeQuery(statusFilter)}&reaction=${encodeQuery(reactionFilter)}&q=${encodeQuery(searchQuery.trim())}&sort=${encodeQuery(sortOrder)}"
      val resp =
        performRequest(
          urlString = "$baseUrl/api/v1/admin/feedback?$qs",
          method = "GET",
          bearerToken = token,
        )
      when (resp) {
        is OfficialApiResult.Error -> {
          if (resp.code == 401) {
            handleAdminError(resp)
          }
          _adminFeedbackState.value =
            _adminFeedbackState.value.copy(isLoading = false, error = resp.message)
          resp
        }
        is OfficialApiResult.Success -> {
          val parsed =
            runCatching { OfficialFeedbackParser.parseAdminFeedbackPayload(resp.value) }
              .getOrElse {
                val msg = "Could not parse admin feedback list."
                _adminFeedbackState.value = _adminFeedbackState.value.copy(isLoading = false, error = msg)
                return@withContext OfficialApiResult.Error(msg)
              }
          _adminFeedbackState.value =
            _adminFeedbackState.value.copy(
              isLoading = false,
              items = parsed.first,
              stats = parsed.second,
              error = null,
            )
          OfficialApiResult.Success(parsed.first)
        }
      }
    }

  suspend fun setAdminFeedbackReviewed(
    id: String,
    reviewed: Boolean,
  ): OfficialApiResult<Boolean> =
    withContext(Dispatchers.IO) {
      val baseUrl =
        getConfiguredBaseUrl()
          ?: return@withContext OfficialApiResult.Error("Server URL is not configured.")
      val token = adminToken ?: return@withContext OfficialApiResult.Error("Sign in required.", 401)
      _adminFeedbackState.value = _adminFeedbackState.value.copy(busyItemId = id, error = null)
      val resp =
        performRequest(
          urlString = "$baseUrl/api/v1/admin/feedback/${encodePathSegment(id)}/review",
          method = "POST",
          body = JSONObject().put("reviewed", reviewed),
          bearerToken = token,
        )
      when (resp) {
        is OfficialApiResult.Error -> {
          if (resp.code == 401) handleAdminError(resp)
          _adminFeedbackState.value = _adminFeedbackState.value.copy(busyItemId = null, error = resp.message)
          resp
        }
        is OfficialApiResult.Success -> {
          val updated =
            _adminFeedbackState.value.items.map { item ->
              if (item.id == id) item.copy(isReviewed = reviewed, reviewedAt = if (reviewed) System.currentTimeMillis() else null)
              else item
            }
          val pending = updated.count { !it.isReviewed }
          val revCount = updated.count { it.isReviewed }
          _adminFeedbackState.value =
            _adminFeedbackState.value.copy(
              busyItemId = null,
              items = updated,
              stats = _adminFeedbackState.value.stats.copy(pendingReview = pending, reviewedCount = revCount),
              error = null,
            )
          OfficialApiResult.Success(reviewed)
        }
      }
    }

  suspend fun deleteAdminFeedback(id: String): OfficialApiResult<Unit> =
    withContext(Dispatchers.IO) {
      val baseUrl =
        getConfiguredBaseUrl()
          ?: return@withContext OfficialApiResult.Error("Server URL is not configured.")
      val token = adminToken ?: return@withContext OfficialApiResult.Error("Sign in required.", 401)
      _adminFeedbackState.value = _adminFeedbackState.value.copy(busyItemId = id, error = null)
      val resp =
        performRequest(
          urlString = "$baseUrl/api/v1/admin/feedback/${encodePathSegment(id)}",
          method = "DELETE",
          bearerToken = token,
        )
      when (resp) {
        is OfficialApiResult.Error -> {
          if (resp.code == 401) handleAdminError(resp)
          _adminFeedbackState.value = _adminFeedbackState.value.copy(busyItemId = null, error = resp.message)
          resp
        }
        is OfficialApiResult.Success -> {
          val remaining = _adminFeedbackState.value.items.filterNot { it.id == id }
          _adminFeedbackState.value =
            _adminFeedbackState.value.copy(
              busyItemId = null,
              items = remaining,
              stats =
                _adminFeedbackState.value.stats.copy(
                  totalSubmissions = (_adminFeedbackState.value.stats.totalSubmissions - 1).coerceAtLeast(remaining.size),
                  pendingReview = remaining.count { !it.isReviewed },
                  reviewedCount = remaining.count { it.isReviewed },
                ),
              error = null,
            )
          OfficialApiResult.Success(Unit)
        }
      }
    }

  suspend fun saveAdminAnnouncement(
    draft: AdminAnnouncementDraft,
    publishImmediately: Boolean,
  ): OfficialApiResult<AdminAnnouncementRecord> =
    withContext(Dispatchers.IO) {
      val baseUrl =
        getConfiguredBaseUrl()
          ?: return@withContext OfficialApiResult.Error("Server URL is not configured.")
      val token =
        adminToken ?: return@withContext OfficialApiResult.Error("Sign in required.", 401)

      val cleanTitle = OfficialSanitizer.sanitizeText(draft.title, maxLength = 160)
      val cleanBody = OfficialSanitizer.sanitizeText(draft.body, maxLength = 4000)
      if (cleanTitle.isBlank() || cleanBody.isBlank()) {
        return@withContext OfficialApiResult.Error("Title and message body are required.")
      }
      val cleanAttachment =
        if (draft.attachmentUrl.isBlank()) ""
        else OfficialSanitizer.sanitizeHttpsUrl(draft.attachmentUrl)
      if (draft.attachmentUrl.isNotBlank() && cleanAttachment.isBlank()) {
        return@withContext OfficialApiResult.Error("Attachment URL must use https://")
      }
      val cleanActionUrl =
        if (draft.actionUrl.isBlank()) ""
        else OfficialSanitizer.sanitizeHttpsUrl(draft.actionUrl)
      if (draft.actionUrl.isNotBlank() && cleanActionUrl.isBlank()) {
        return@withContext OfficialApiResult.Error("Action link must use https://")
      }

      val payload =
        JSONObject()
          .put("title", cleanTitle)
          .put("body", cleanBody)
          .put("category", OfficialSanitizer.normalizeCategory(draft.category))
          .put("priority", OfficialSanitizer.normalizePriority(draft.priority))
          .put("audience", OfficialSanitizer.normalizeAudience(draft.audience))
          .put("attachmentUrl", cleanAttachment)
          .put("actionUrl", cleanActionUrl)
          .put("actionLabel", OfficialSanitizer.sanitizeText(draft.actionLabel, maxLength = 48))
          .put("isPinned", draft.isPinned)
          .put("publishNow", publishImmediately)
      if (draft.scheduledAt != null && draft.scheduledAt > 0L) {
        payload.put("scheduledAt", draft.scheduledAt)
      }

      _adminSession.value = _adminSession.value.copy(isBusy = true, error = null)
      val url =
        if (draft.id.isNullOrBlank()) "$baseUrl/api/v1/admin/announcements"
        else "$baseUrl/api/v1/admin/announcements/${encodePathSegment(draft.id)}"
      val method = if (draft.id.isNullOrBlank()) "POST" else "PUT"

      val resp = performRequest(urlString = url, method = method, body = payload, bearerToken = token)
      when (resp) {
        is OfficialApiResult.Error -> handleAdminError(resp)
        is OfficialApiResult.Success -> {
          val record =
            runCatching { parseSingleAdminRecord(JSONObject(resp.value).getJSONObject("announcement")) }
              .getOrElse {
                _adminSession.value = _adminSession.value.copy(isBusy = false)
                return@withContext OfficialApiResult.Error("Unexpected server response.")
              }
          refreshAdminDashboard()
          if (publishImmediately) {
            syncAnnouncements()
          }
          OfficialApiResult.Success(record)
        }
      }
    }

  suspend fun performAdminStatusAction(
    id: String,
    action: String, // "publish" or "archive"
  ): OfficialApiResult<Unit> =
    withContext(Dispatchers.IO) {
      val baseUrl =
        getConfiguredBaseUrl()
          ?: return@withContext OfficialApiResult.Error("Server URL is not configured.")
      val token =
        adminToken ?: return@withContext OfficialApiResult.Error("Sign in required.", 401)
      _adminSession.value = _adminSession.value.copy(isBusy = true, error = null)
      val resp =
        performRequest(
          urlString = "$baseUrl/api/v1/admin/announcements/${encodePathSegment(id)}/$action",
          method = "POST",
          bearerToken = token,
        )
      when (resp) {
        is OfficialApiResult.Error -> handleAdminError(resp)
        is OfficialApiResult.Success -> {
          refreshAdminDashboard()
          if (action == "publish") syncAnnouncements()
          OfficialApiResult.Success(Unit)
        }
      }
    }

  suspend fun updateAdminProfile(
    displayName: String,
    avatarUrl: String,
    clearAvatar: Boolean = false,
  ): OfficialApiResult<AdminChannelProfile> =
    withContext(Dispatchers.IO) {
      val baseUrl =
        getConfiguredBaseUrl()
          ?: return@withContext OfficialApiResult.Error("Server URL is not configured.")
      val token =
        adminToken ?: return@withContext OfficialApiResult.Error("Sign in required.", 401)
      val cleanName = OfficialSanitizer.sanitizeText(displayName, 48).ifBlank { "PD MESSAGES OFFICIAL" }
      val cleanUrl =
        when {
          clearAvatar -> ""
          avatarUrl.isBlank() -> ""
          else -> OfficialSanitizer.sanitizeHttpsUrl(avatarUrl)
        }
      if (!clearAvatar && avatarUrl.isNotBlank() && cleanUrl.isBlank()) {
        return@withContext OfficialApiResult.Error("Profile picture URL must use https://")
      }
      _adminSession.value = _adminSession.value.copy(isBusy = true, error = null)
      val payload =
        JSONObject()
          .put("displayName", cleanName)
          .put("avatarUrl", cleanUrl)
          .put("clearAvatar", clearAvatar)
      val resp =
        performRequest(
          urlString = "$baseUrl/api/v1/admin/profile",
          method = "PUT",
          body = payload,
          bearerToken = token,
        )
      when (resp) {
        is OfficialApiResult.Error -> handleAdminError(resp)
        is OfficialApiResult.Success -> {
          val profile = parseChannelProfile(JSONObject(resp.value), baseUrl)
          preferencesRepository.updateOfficialChannelProfile(profile.displayName, profile.avatarUrl)
          _adminSession.value = _adminSession.value.copy(isBusy = false, channelProfile = profile, error = null)
          OfficialApiResult.Success(profile)
        }
      }
    }

  suspend fun uploadAdminAvatar(
    imageBytes: ByteArray,
    mimeType: String = "image/jpeg",
  ): OfficialApiResult<AdminChannelProfile> =
    withContext(Dispatchers.IO) {
      val baseUrl =
        getConfiguredBaseUrl()
          ?: return@withContext OfficialApiResult.Error("Server URL is not configured.")
      val token =
        adminToken ?: return@withContext OfficialApiResult.Error("Sign in required.", 401)
      if (imageBytes.isEmpty() || imageBytes.size > 512 * 1024) {
        return@withContext OfficialApiResult.Error("Profile picture must be under 512 KB.")
      }
      val safeMime =
        when (mimeType.lowercase()) {
          "image/png" -> "image/png"
          "image/webp" -> "image/webp"
          else -> "image/jpeg"
        }
      val encoded = android.util.Base64.encodeToString(imageBytes, android.util.Base64.NO_WRAP)
      _adminSession.value = _adminSession.value.copy(isBusy = true, error = null)
      val resp =
        performRequest(
          urlString = "$baseUrl/api/v1/admin/profile/avatar",
          method = "POST",
          body = JSONObject().put("imageBase64", "data:$safeMime;base64,$encoded"),
          bearerToken = token,
        )
      when (resp) {
        is OfficialApiResult.Error -> handleAdminError(resp)
        is OfficialApiResult.Success -> {
          val profile = parseChannelProfile(JSONObject(resp.value), baseUrl)
          preferencesRepository.updateOfficialChannelProfile(profile.displayName, profile.avatarUrl)
          _adminSession.value = _adminSession.value.copy(isBusy = false, channelProfile = profile, error = null)
          OfficialApiResult.Success(profile)
        }
      }
    }

  suspend fun deleteAdminAvatar(): OfficialApiResult<AdminChannelProfile> =
    withContext(Dispatchers.IO) {
      val baseUrl =
        getConfiguredBaseUrl()
          ?: return@withContext OfficialApiResult.Error("Server URL is not configured.")
      val token =
        adminToken ?: return@withContext OfficialApiResult.Error("Sign in required.", 401)
      _adminSession.value = _adminSession.value.copy(isBusy = true, error = null)
      val resp =
        performRequest(
          urlString = "$baseUrl/api/v1/admin/profile/avatar",
          method = "DELETE",
          bearerToken = token,
        )
      when (resp) {
        is OfficialApiResult.Error -> handleAdminError(resp)
        is OfficialApiResult.Success -> {
          val profile = parseChannelProfile(JSONObject(resp.value), baseUrl)
          preferencesRepository.updateOfficialChannelProfile(profile.displayName, profile.avatarUrl)
          _adminSession.value = _adminSession.value.copy(isBusy = false, channelProfile = profile, error = null)
          OfficialApiResult.Success(profile)
        }
      }
    }

  private suspend fun getConfiguredBaseUrl(): String? {
    val prefs = preferencesRepository.preferencesFlow.first()
    val url = OfficialSanitizer.sanitizeBackendBaseUrl(prefs.officialBackendUrl)
    return url.takeIf { it.isNotBlank() }
  }

  private fun failAdmin(message: String, code: Int = 0): OfficialApiResult.Error {
    if (code == 401) {
      adminToken = null
    }
    _adminSession.value =
      _adminSession.value.copy(
        isAuthenticated = if (code == 401) false else _adminSession.value.isAuthenticated,
        isBusy = false,
        error = message,
      )
    return OfficialApiResult.Error(message, code)
  }

  private fun handleAdminError(error: OfficialApiResult.Error): OfficialApiResult.Error {
    return failAdmin(error.message, error.code)
  }

  private fun performRequest(
    urlString: String,
    method: String,
    body: JSONObject? = null,
    bearerToken: String? = null,
  ): OfficialApiResult<String> {
    var conn: HttpURLConnection? = null
    return try {
      val url = URL(urlString)
      conn = (url.openConnection() as HttpURLConnection).apply {
        requestMethod = method
        connectTimeout = 10_000
        readTimeout = 12_000
        instanceFollowRedirects = false
        setRequestProperty("Accept", "application/json")
        if (!bearerToken.isNullOrBlank()) {
          setRequestProperty("Authorization", "Bearer $bearerToken")
        }
        if (body != null) {
          doOutput = true
          setRequestProperty("Content-Type", "application/json; charset=utf-8")
          outputStream.use { out ->
            out.write(body.toString().toByteArray(Charsets.UTF_8))
          }
        }
      }

      val statusCode = conn.responseCode
      val stream = if (statusCode in 200..299) conn.inputStream else conn.errorStream
      val text =
        if (stream != null) {
          BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
        } else {
          ""
        }

      if (statusCode in 200..299) {
        OfficialApiResult.Success(text)
      } else {
        val serverMsg =
          runCatching { JSONObject(text).optString("error") }.getOrNull()?.takeIf { it.isNotBlank() }
        OfficialApiResult.Error(serverMsg ?: "Request failed (HTTP $statusCode).", statusCode)
      }
    } catch (e: Throwable) {
      OfficialApiResult.Error(
        e.localizedMessage?.takeIf { it.isNotBlank() }
          ?: "Unable to reach Official Communication server."
      )
    } finally {
      conn?.disconnect()
    }
  }

  private fun parseAnnouncementsPayload(rawJson: String): List<OfficialAnnouncementEntity> {
    val root = JSONObject(rawJson)
    val array = root.optJSONArray("announcements") ?: JSONArray()
    val out = ArrayList<OfficialAnnouncementEntity>(array.length())
    for (i in 0 until array.length()) {
      val item = array.optJSONObject(i) ?: continue
      val id = OfficialSanitizer.sanitizeText(item.optString("id"), 128)
      val title = OfficialSanitizer.sanitizeText(item.optString("title"), 160)
      val body = OfficialSanitizer.sanitizeText(item.optString("body"), 4000)
      if (id.isBlank() || title.isBlank() || body.isBlank()) continue
      val publishedAt = item.optLong("publishedAt", System.currentTimeMillis())
      val updatedAt = item.optLong("updatedAt", publishedAt)
      val editedAt = if (item.isNull("editedAt")) null else item.optLong("editedAt").takeIf { it > 0L }
      out.add(
        OfficialAnnouncementEntity(
          id = id,
          title = title,
          body = body,
          category = OfficialSanitizer.normalizeCategory(item.optString("category")),
          priority = OfficialSanitizer.normalizePriority(item.optString("priority")),
          audience = OfficialSanitizer.normalizeAudience(item.optString("audience")),
          attachmentUrl = OfficialSanitizer.sanitizeHttpsUrl(item.optString("attachmentUrl")),
          actionUrl = OfficialSanitizer.sanitizeHttpsUrl(item.optString("actionUrl")),
          actionLabel = OfficialSanitizer.sanitizeText(item.optString("actionLabel"), 48),
          publishedAt = publishedAt,
          updatedAt = updatedAt,
          editedAt = editedAt,
          status = "PUBLISHED",
          isPinned = item.optBoolean("isPinned", false),
          senderLabel = "PD MESSAGES OFFICIAL",
        )
      )
    }
    return out
  }

  private fun parseAdminRecords(rawJson: String): List<AdminAnnouncementRecord> {
    val array = JSONObject(rawJson).optJSONArray("announcements") ?: JSONArray()
    return buildList {
      for (i in 0 until array.length()) {
        val obj = array.optJSONObject(i) ?: continue
        add(parseSingleAdminRecord(obj))
      }
    }
  }

  private fun parseSingleAdminRecord(obj: JSONObject): AdminAnnouncementRecord {
    return AdminAnnouncementRecord(
      id = obj.optString("id"),
      title = OfficialSanitizer.sanitizeText(obj.optString("title"), 160),
      body = OfficialSanitizer.sanitizeText(obj.optString("body"), 4000),
      category = OfficialSanitizer.normalizeCategory(obj.optString("category")),
      priority = OfficialSanitizer.normalizePriority(obj.optString("priority")),
      audience = OfficialSanitizer.normalizeAudience(obj.optString("audience")),
      attachmentUrl = OfficialSanitizer.sanitizeHttpsUrl(obj.optString("attachmentUrl")),
      actionUrl = OfficialSanitizer.sanitizeHttpsUrl(obj.optString("actionUrl")),
      actionLabel = OfficialSanitizer.sanitizeText(obj.optString("actionLabel"), 48),
      status = obj.optString("status", "DRAFT"),
      isPinned = obj.optBoolean("isPinned", false),
      createdAt = obj.optLong("createdAt", 0L),
      updatedAt = obj.optLong("updatedAt", 0L),
      publishedAt = if (obj.isNull("publishedAt")) null else obj.optLong("publishedAt").takeIf { it > 0L },
      scheduledAt = if (obj.isNull("scheduledAt")) null else obj.optLong("scheduledAt").takeIf { it > 0L },
      editedAt = if (obj.isNull("editedAt")) null else obj.optLong("editedAt").takeIf { it > 0L },
      deliveredCount = obj.optInt("deliveredCount", 0),
      readCount = obj.optInt("readCount", 0),
      editHistoryCount = obj.optJSONArray("editHistory")?.length() ?: 0,
      errorMessage = OfficialSanitizer.sanitizeText(obj.optString("errorMessage"), 240),
    )
  }

  private fun parseChannelProfile(root: JSONObject, baseUrl: String): AdminChannelProfile {
    val obj = root.optJSONObject("channelProfile") ?: return AdminChannelProfile()
    val name =
      OfficialSanitizer.sanitizeText(obj.optString("displayName"), 48)
        .ifBlank { "PD MESSAGES OFFICIAL" }
    val avatar = OfficialSanitizer.resolveAvatarUrl(obj.optString("avatarUrl"), baseUrl)
    return AdminChannelProfile(
      displayName = name,
      avatarUrl = avatar,
      updatedAt = obj.optLong("updatedAt", 0L),
    )
  }

  private fun parseStats(rawJson: String): AdminStatsSummary {
    val obj = JSONObject(rawJson)
    return AdminStatsSummary(
      total = obj.optInt("total", 0),
      draft = obj.optInt("draft", 0),
      scheduled = obj.optInt("scheduled", 0),
      published = obj.optInt("published", 0),
      failed = obj.optInt("failed", 0),
      archived = obj.optInt("archived", 0),
      totalDeliveries = obj.optInt("totalDeliveries", 0),
      totalReads = obj.optInt("totalReads", 0),
    )
  }

  private fun encodePathSegment(raw: String): String =
    java.net.URLEncoder.encode(raw, Charsets.UTF_8.name()).replace("+", "%20")

  private fun encodeQuery(raw: String): String =
    java.net.URLEncoder.encode(raw, Charsets.UTF_8.name())
}
