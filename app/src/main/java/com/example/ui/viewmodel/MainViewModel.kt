package com.example.ui.viewmodel

import android.app.Application
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.provider.Telephony
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.PdMessagesApp
import com.example.update.UpdateUiState
import com.example.data.local.BlockedNumberEntity
import com.example.data.local.FilteredMessageEntity
import com.example.data.local.GroupActionResult
import com.example.data.local.GroupConversationEntity
import com.example.data.local.GroupMemberEntity
import com.example.data.local.GroupMessageEntity
import com.example.data.local.GroupMessageRecipientEntity
import com.example.data.local.GroupSendResult
import com.example.data.local.MessageReactionEntity
import com.example.data.local.MultipleTextOperationEntity
import com.example.data.local.MultipleTextRecipientEntity
import com.example.data.local.MultipleTextStartResult
import com.example.data.local.ScheduledSmsEntity
import com.example.data.local.ThreadPreferenceEntity
import com.example.data.local.UserPreferences
import com.example.domain.AvatarTarget
import com.example.domain.BubbleStyleOption
import com.example.domain.CallLogEntry
import com.example.domain.Categorizer
import com.example.domain.CharacterCounterMode
import com.example.domain.ChatMessage
import com.example.domain.ContactAvatarResolver
import com.example.domain.ContactInfo
import com.example.domain.ContactWriteResult
import com.example.domain.ConversationCategory
import com.example.domain.ConversationSummary
import com.example.domain.CustomAvatarRecord
import com.example.domain.DeliveryDisplayStyle
import com.example.domain.GroupDeliveryMode
import com.example.domain.GroupedContact
import com.example.domain.MessageReactionItem
import com.example.domain.ModernAvatarStyle
import com.example.domain.ReactionProtocol
import com.example.domain.ReplyTarget
import com.example.domain.SimCardInfo
import com.example.ui.screens.ShareRecipientSelection
import com.example.security.AppLockManager
import com.example.security.BackupPayload
import com.example.security.EncryptedBackupManager
import com.example.security.EncryptedBackupManager.toUserPreferences
import com.example.telecom.CallBackgroundOption
import com.example.telecom.CallDialerHelper
import com.example.telephony.CarrierMmsCapability
import com.example.telephony.DefaultSmsHelper
import com.example.telephony.NotificationHelper
import com.example.telephony.ScheduledSmsWorker
import com.example.telephony.SimEnvironmentState
import com.example.telephony.SmsSendResult
import com.example.official.AdminAnnouncementDraft
import com.example.official.AdminSessionState
import com.example.official.OfficialApiResult
import com.example.official.OfficialSanitizer
import com.example.official.OfficialSyncStatus
import com.example.data.local.OfficialAnnouncementEntity
import com.example.ui.theme.FontStyleOption
import com.example.ui.theme.FontWeightOption
import com.example.ui.theme.ThemeAppearanceMode
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainViewModel(application: Application) : AndroidViewModel(application) {

  private val app = application as PdMessagesApp
  private val db = app.database
  private val prefsRepo = app.preferencesRepository
  private val contactsRepo = app.contactsRepository
  private val simManager = app.simManager
  private val phoneRepo = app.phoneRepository
  private val smsRepo = app.smsRepository
  private val smsEngine = app.smsEngine
  private val avatarRepo = app.contactAvatarRepository
  private val wallpaperRepo = app.wallpaperRepository
  private val groupAndBulkRepo = app.groupAndBulkRepository
  private val updateManager = app.updateManager
  private val officialRepo = app.officialCommunicationRepository

  val updateState: StateFlow<UpdateUiState> = updateManager.uiState

  val officialAnnouncements: StateFlow<List<OfficialAnnouncementEntity>> =
    officialRepo.observeVisibleAnnouncements().stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = emptyList(),
    )

  val officialUnreadCount: StateFlow<Int> =
    officialRepo.observeUnreadCount().stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = 0,
    )

  val officialSyncStatus: StateFlow<OfficialSyncStatus> = officialRepo.syncStatus
  val adminSession: StateFlow<AdminSessionState> = officialRepo.adminSession
  val officialAnnouncementReactions: StateFlow<Map<String, com.example.official.OfficialReactionSummary>> =
    officialRepo.announcementReactions
  val officialFeedbackState: StateFlow<com.example.official.OfficialFeedbackState> =
    officialRepo.feedbackState
  val adminFeedbackState: StateFlow<com.example.official.AdminFeedbackState> =
    officialRepo.adminFeedbackState

  val preferences: StateFlow<UserPreferences> =
    prefsRepo.preferencesFlow.stateIn(
      scope = viewModelScope,
      started = SharingStarted.Eagerly,
      initialValue = UserPreferences(),
    )

  val conversations: StateFlow<List<ConversationSummary>> =
    smsRepo.conversationsFlow.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = emptyList(),
    )

  val contacts: StateFlow<List<ContactInfo>> = contactsRepo.contacts

  val groupedContacts: StateFlow<List<GroupedContact>> =
    contactsRepo.contacts
      .map { phoneRepo.groupContacts(it) }
      .distinctUntilChanged()
      .flowOn(Dispatchers.Default)
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList(),
      )

  val callLogEntries: StateFlow<List<CallLogEntry>> = phoneRepo.callLogEntries
  val isLoadingCallLog: StateFlow<Boolean> = phoneRepo.isLoadingCallLog
  val callLogError: StateFlow<String?> = phoneRepo.callLogError

  val customAvatarList: StateFlow<List<CustomAvatarRecord>> =
    avatarRepo.customAvatarsFlow.stateIn(
      scope = viewModelScope,
      started = SharingStarted.Eagerly,
      initialValue = emptyList(),
    )

  val customAvatarsByIdentity: StateFlow<Map<String, CustomAvatarRecord>> =
    customAvatarList
      .map { list -> list.associateBy { it.identityKey } }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = emptyMap(),
      )

  val customAvatarsByPhone: StateFlow<Map<String, CustomAvatarRecord>> =
    customAvatarList
      .map { list ->
        list.filter { it.normalizedPhoneKey.isNotBlank() }
          .associateBy { it.normalizedPhoneKey }
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = emptyMap(),
      )

  val activeSims: StateFlow<List<SimCardInfo>> = simManager.activeSims

  val simEnvironmentState: StateFlow<SimEnvironmentState> = simManager.environmentState

  val blockedNumbers: StateFlow<List<BlockedNumberEntity>> =
    db.blockedNumberDao().observeAll().stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = emptyList(),
    )

  val filteredMessages: StateFlow<List<FilteredMessageEntity>> =
    db.filteredMessageDao().observeAll().stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = emptyList(),
    )

  val scheduledMessages: StateFlow<List<ScheduledSmsEntity>> =
    db.scheduledSmsDao().observeAll().stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = emptyList(),
    )

  val threadPreferences: StateFlow<List<ThreadPreferenceEntity>> =
    db.threadPreferenceDao().observeAll().stateIn(
      scope = viewModelScope,
      started = SharingStarted.Eagerly,
      initialValue = emptyList(),
    )

  val individualWallpaperCount: StateFlow<Int> =
    threadPreferences
      .map { prefs ->
        prefs.count { !it.wallpaperId.isNullOrBlank() || !it.customWallpaperPath.isNullOrBlank() }
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = 0,
      )

  private val _isDefaultSmsApp = MutableStateFlow(DefaultSmsHelper.isDefaultSmsApp(app))
  val isDefaultSmsApp: StateFlow<Boolean> = _isDefaultSmsApp.asStateFlow()

  private val _isDefaultDialer = MutableStateFlow(CallDialerHelper.isDefaultDialer(app))
  val isDefaultDialer: StateFlow<Boolean> = _isDefaultDialer.asStateFlow()

  private val _hasSmsPermissions =
    MutableStateFlow(smsEngine.hasReadSmsPermission() && smsEngine.hasSendSmsPermission())
  val hasSmsPermissions: StateFlow<Boolean> = _hasSmsPermissions.asStateFlow()

  private val _hasContactsPermission = MutableStateFlow(contactsRepo.hasContactsPermission())
  val hasContactsPermission: StateFlow<Boolean> = _hasContactsPermission.asStateFlow()

  private val _hasWriteContactsPermission = MutableStateFlow(phoneRepo.hasWriteContactsPermission())
  val hasWriteContactsPermission: StateFlow<Boolean> = _hasWriteContactsPermission.asStateFlow()

  private val _hasCallPhonePermission = MutableStateFlow(CallDialerHelper.hasCallPhonePermission(app))
  val hasCallPhonePermission: StateFlow<Boolean> = _hasCallPhonePermission.asStateFlow()

  private val _hasReadCallLogPermission = MutableStateFlow(phoneRepo.hasReadCallLogPermission())
  val hasReadCallLogPermission: StateFlow<Boolean> = _hasReadCallLogPermission.asStateFlow()

  private val _hasWriteCallLogPermission = MutableStateFlow(phoneRepo.hasWriteCallLogPermission())
  val hasWriteCallLogPermission: StateFlow<Boolean> = _hasWriteCallLogPermission.asStateFlow()

  private val _hasNotificationPermission =
    MutableStateFlow(NotificationHelper.hasNotificationPermission(app))
  val hasNotificationPermission: StateFlow<Boolean> = _hasNotificationPermission.asStateFlow()

  private val _isAppUnlocked = MutableStateFlow(false)
  val isAppUnlocked: StateFlow<Boolean> = _isAppUnlocked.asStateFlow()

  private val _selectedCategory = MutableStateFlow(ConversationCategory.ALL)
  val selectedCategory: StateFlow<ConversationCategory> = _selectedCategory.asStateFlow()

  private val _inboxSearchQuery = MutableStateFlow("")
  val inboxSearchQuery: StateFlow<String> = _inboxSearchQuery.asStateFlow()

  private val _uiNotice = MutableStateFlow<String?>(null)
  val uiNotice: StateFlow<String?> = _uiNotice.asStateFlow()

  private val _selectedSimOverride = MutableStateFlow<Int?>(null)
  val selectedSimOverride: StateFlow<Int?> = _selectedSimOverride.asStateFlow()

  val groups: StateFlow<List<GroupConversationEntity>> =
    groupAndBulkRepo.observeGroups().stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = emptyList(),
    )

  val multipleTextOperations: StateFlow<List<MultipleTextOperationEntity>> =
    groupAndBulkRepo.observeMultipleTextOperations().stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = emptyList(),
    )

  private val _preselectedGroupCandidates =
    MutableStateFlow<List<Categorizer.RecipientCandidate>>(emptyList())
  val preselectedGroupCandidates: StateFlow<List<Categorizer.RecipientCandidate>> =
    _preselectedGroupCandidates.asStateFlow()

  private val _preselectedMultipleTextCandidates =
    MutableStateFlow<List<Categorizer.RecipientCandidate>>(emptyList())
  val preselectedMultipleTextCandidates: StateFlow<List<Categorizer.RecipientCandidate>> =
    _preselectedMultipleTextCandidates.asStateFlow()

  init {
    refreshEnvironmentState()
  }

  fun refreshEnvironmentState() {
    _isDefaultSmsApp.value = DefaultSmsHelper.isDefaultSmsApp(app)
    _isDefaultDialer.value = CallDialerHelper.isDefaultDialer(app)
    _hasSmsPermissions.value = smsEngine.hasReadSmsPermission() && smsEngine.hasSendSmsPermission()
    _hasContactsPermission.value = contactsRepo.hasContactsPermission()
    _hasWriteContactsPermission.value = phoneRepo.hasWriteContactsPermission()
    _hasCallPhonePermission.value = CallDialerHelper.hasCallPhonePermission(app)
    _hasReadCallLogPermission.value = phoneRepo.hasReadCallLogPermission()
    _hasWriteCallLogPermission.value = phoneRepo.hasWriteCallLogPermission()
    _hasNotificationPermission.value = NotificationHelper.hasNotificationPermission(app)
    simManager.startListening()
    if (smsEngine.hasReadSmsPermission()) {
      smsRepo.startObserving()
    }
    if (contactsRepo.hasContactsPermission()) {
      contactsRepo.startObserving()
      viewModelScope.launch { contactsRepo.refreshContacts() }
    }
    if (phoneRepo.hasReadCallLogPermission()) {
      phoneRepo.startObserving()
      viewModelScope.launch { phoneRepo.refreshCallLog() }
    }
    updateManager.refreshInstalledVersion()
  }

  fun clearNotice() {
    _uiNotice.value = null
  }

  fun showNotice(message: String) {
    _uiNotice.value = message
  }

  fun setCategory(category: ConversationCategory) {
    _selectedCategory.value = category
  }

  fun setInboxSearchQuery(query: String) {
    _inboxSearchQuery.value = query
  }

  fun setSelectedSimOverride(subId: Int) {
    _selectedSimOverride.value = subId
  }

  fun unlockApp() {
    _isAppUnlocked.value = true
  }

  fun verifyPinAndUnlock(pin: String): Boolean {
    val prefs = preferences.value
    val ok = AppLockManager.verifyPin(pin, prefs.appLockPinHash, prefs.appLockPinSalt)
    if (ok) _isAppUnlocked.value = true
    return ok
  }

  fun observeMessages(address: String): Flow<List<ChatMessage>> =
    smsRepo.observeMessagesForAddress(address)

  fun observeThreadPreference(address: String): Flow<ThreadPreferenceEntity?> =
    wallpaperRepo.observeThreadPreference(address)

  fun findContactForAddress(address: String): ContactInfo? =
    contactsRepo.findContactForAddress(address)

  fun findContactName(address: String): String? =
    contactsRepo.findContactForAddress(address)?.name

  fun findContactPhoto(address: String): String? =
    contactsRepo.findContactForAddress(address)?.photoUri

  fun findCustomAvatarFor(
    address: String,
    contactId: Long = -1L,
    contactLookupKey: String = "",
  ): CustomAvatarRecord? {
    val identityKey = ContactAvatarResolver.buildIdentityKey(contactId, contactLookupKey, address)
    return ContactAvatarResolver.findMatchingRecord(
      records = customAvatarsByIdentity.value,
      recordsByPhone = customAvatarsByPhone.value,
      identityKey = identityKey,
      address = address,
    )
  }

  fun selectBuiltInAvatar(target: AvatarTarget, builtinAvatarId: String) {
    viewModelScope.launch {
      avatarRepo.saveBuiltInAvatar(target, builtinAvatarId)
      _uiNotice.value = "Updated avatar for ${target.displayName}."
    }
  }

  fun saveCroppedContactAvatar(
    target: AvatarTarget,
    sourceUri: Uri,
    scale: Float,
    offsetXFraction: Float,
    offsetYFraction: Float,
  ) {
    viewModelScope.launch {
      val ok =
        avatarRepo.saveCroppedGalleryAvatar(
          target = target,
          sourceUri = sourceUri,
          scale = scale,
          offsetXFraction = offsetXFraction,
          offsetYFraction = offsetYFraction,
        )
      _uiNotice.value =
        if (ok) "Saved custom photo avatar for ${target.displayName}."
        else "Could not load or crop the selected photo. Please try another image."
    }
  }

  fun restoreAutomaticInitialAvatar(target: AvatarTarget) {
    viewModelScope.launch {
      avatarRepo.restoreAutomaticInitial(target)
      _uiNotice.value = "Restored automatic avatar for ${target.displayName}."
    }
  }

  fun removeCustomAvatar(target: AvatarTarget) {
    viewModelScope.launch {
      avatarRepo.removeCustomAvatar(target)
      _uiNotice.value = "Removed custom avatar for ${target.displayName}."
    }
  }

  fun markConversationRead(address: String, threadId: Long, read: Boolean = true) {
    viewModelScope.launch {
      smsRepo.markConversationRead(address, threadId, read)
      if (read) NotificationHelper.cancelConversationNotification(app, address)
    }
  }

  fun sendMessage(
    recipient: String,
    body: String,
    replyTarget: ReplyTarget? = null,
    onSent: (accepted: Boolean) -> Unit = {},
  ) {
    val nonce = "msg_${System.currentTimeMillis()}_${recipient.hashCode()}_${body.hashCode()}"
    viewModelScope.launch {
      var dispatched = false
      try {
        val prefs = preferences.value
        val subId = _selectedSimOverride.value ?: prefs.defaultSubscriptionId
        when (
          val result =
            smsEngine.sendSms(
              recipient = recipient,
              rawBody = body,
              preferredSubId = subId,
              requestDeliveryReport = prefs.deliveryReportsEnabled,
              replyTarget = replyTarget,
              usePdReplyMetadata = false,
              includePlainTextFallback = true,
              operationNonce = nonce,
            )
        ) {
          is SmsSendResult.Dispatched -> {
            dispatched = true
            launch { smsRepo.refreshFromProvider() }
          }
          is SmsSendResult.Rejected -> {
            if (!result.isDuplicateIgnored) {
              _uiNotice.value = result.reason
            }
          }
        }
      } catch (error: Throwable) {
        _uiNotice.value = error.localizedMessage ?: "Failed to dispatch SMS."
      } finally {
        onSent(dispatched)
      }
    }
  }

  fun deleteConversation(address: String, threadId: Long) {
    viewModelScope.launch {
      val deletedFromProvider = smsRepo.deleteConversation(address, threadId)
      if (!deletedFromProvider && !DefaultSmsHelper.isDefaultSmsApp(app)) {
        _uiNotice.value =
          "Removed local data. Set PD MESSAGES as Default SMS App to delete system SMS threads."
      } else {
        _uiNotice.value = "Conversation deleted."
      }
    }
  }

  fun deleteConversations(targets: List<ConversationSummary>) {
    if (targets.isEmpty()) return
    viewModelScope.launch {
      val namedGroups = targets.filter { !it.groupId.isNullOrBlank() }
      val smsThreads = targets.filter { it.groupId.isNullOrBlank() }
      namedGroups.forEach { convo ->
        convo.groupId?.let { groupAndBulkRepo.deleteGroup(it) }
      }
      val deletedSmsProvider =
        if (smsThreads.isNotEmpty()) {
          smsRepo.deleteConversations(smsThreads.map { it.address to it.threadId })
        } else {
          true
        }
      _uiNotice.value =
        if (smsThreads.isNotEmpty() && !deletedSmsProvider && !DefaultSmsHelper.isDefaultSmsApp(app)) {
          "Removed local data. Set PD MESSAGES as Default SMS App to delete system SMS threads."
        } else {
          "Deleted ${targets.size} conversation(s)."
        }
    }
  }

  fun deleteMessage(message: ChatMessage) {
    viewModelScope.launch {
      val deletedFromProvider = smsRepo.deleteMessage(message)
      if (!deletedFromProvider && !DefaultSmsHelper.isDefaultSmsApp(app) && message.id > 0) {
        _uiNotice.value =
          "Set PD MESSAGES as Default SMS App to delete messages stored in Android's SMS database."
      }
    }
  }

  fun deleteMessages(messages: List<ChatMessage>) {
    if (messages.isEmpty()) return
    viewModelScope.launch {
      val deletedFromProvider = smsRepo.deleteMessages(messages)
      if (!deletedFromProvider && !DefaultSmsHelper.isDefaultSmsApp(app) && messages.any { it.id > 0 }) {
        _uiNotice.value =
          "Removed local records. Set PD MESSAGES as Default SMS App to delete messages stored in Android's SMS database."
      } else {
        _uiNotice.value = "Deleted ${messages.size} message(s)."
      }
    }
  }

  fun togglePin(address: String, threadId: Long) {
    viewModelScope.launch { smsRepo.togglePin(address, threadId) }
  }

  fun toggleMute(address: String, threadId: Long) {
    viewModelScope.launch { smsRepo.toggleMute(address, threadId) }
  }

  fun setPinForConversations(targets: List<ConversationSummary>, pinned: Boolean) {
    if (targets.isEmpty()) return
    viewModelScope.launch {
      targets.forEach { convo ->
        if (!convo.groupId.isNullOrBlank()) {
          groupAndBulkRepo.setGroupPin(convo.groupId, pinned)
        } else {
          smsRepo.setPin(convo.address, convo.threadId, pinned)
        }
      }
      _uiNotice.value =
        if (pinned) "Pinned ${targets.size} conversation(s)."
        else "Unpinned ${targets.size} conversation(s)."
    }
  }

  fun setMuteForConversations(targets: List<ConversationSummary>, muted: Boolean) {
    if (targets.isEmpty()) return
    viewModelScope.launch {
      targets.forEach { convo ->
        if (!convo.groupId.isNullOrBlank()) {
          groupAndBulkRepo.setGroupMute(convo.groupId, muted)
        } else {
          smsRepo.setMute(convo.address, convo.threadId, muted)
        }
      }
      _uiNotice.value =
        if (muted) "Muted ${targets.size} conversation(s)."
        else "Unmuted ${targets.size} conversation(s)."
    }
  }

  fun markConversationsReadUnread(targets: List<ConversationSummary>, read: Boolean) {
    if (targets.isEmpty()) return
    viewModelScope.launch {
      targets.forEach { convo ->
        if (!convo.groupId.isNullOrBlank()) {
          if (read) groupAndBulkRepo.markGroupRead(convo.groupId)
        } else {
          smsRepo.markConversationRead(convo.address, convo.threadId, read)
          if (read) NotificationHelper.cancelConversationNotification(app, convo.address)
        }
      }
    }
  }

  fun blockNumber(number: String, label: String = "") {
    viewModelScope.launch {
      smsRepo.blockNumber(number, label)
      _uiNotice.value = "Added $number to local Blocked Numbers filter."
    }
  }

  fun unblockNumber(normalizedKey: String) {
    viewModelScope.launch {
      smsRepo.unblockNumber(normalizedKey)
      _uiNotice.value = "Removed from Blocked Numbers."
    }
  }

  fun clearFilteredMessages() {
    viewModelScope.launch { db.filteredMessageDao().clearAll() }
  }

  fun deleteFilteredMessage(id: Long) {
    viewModelScope.launch { db.filteredMessageDao().deleteById(id) }
  }

  // Theme & Customization Updates
  fun selectTheme(themeId: String) {
    viewModelScope.launch { prefsRepo.updateTheme(themeId) }
  }

  fun selectThemeAppearanceMode(mode: ThemeAppearanceMode) {
    viewModelScope.launch { prefsRepo.updateThemeAppearanceMode(mode) }
  }

  fun updateThemeAnimationsEnabled(enabled: Boolean) {
    viewModelScope.launch { prefsRepo.updateThemeAnimationsEnabled(enabled) }
  }

  fun recordRecentPickerEmoji(emoji: String) {
    viewModelScope.launch { prefsRepo.recordRecentPickerEmoji(emoji) }
  }

  fun updatePhoneCustomFontEnabled(enabled: Boolean) {
    viewModelScope.launch { prefsRepo.updatePhoneCustomFontEnabled(enabled) }
  }

  fun updatePhoneFontStyle(style: FontStyleOption) {
    viewModelScope.launch { prefsRepo.updatePhoneFontStyle(style) }
  }

  fun updatePhoneFontSize(sizeSp: Float) {
    viewModelScope.launch { prefsRepo.updatePhoneFontSize(sizeSp) }
  }

  fun updatePhoneFontWeight(weight: FontWeightOption) {
    viewModelScope.launch { prefsRepo.updatePhoneFontWeight(weight) }
  }

  fun updatePhoneColors(
    textHex: String? = null,
    keypadDigitHex: String? = null,
    secondaryHex: String? = null,
    dialInputHex: String? = null,
  ) {
    viewModelScope.launch {
      prefsRepo.updatePhoneColors(textHex, keypadDigitHex, secondaryHex, dialInputHex)
    }
  }

  fun resetPhoneTypography() {
    viewModelScope.launch {
      prefsRepo.resetPhoneTypography()
      _uiNotice.value = "Phone typography reset to System Default."
    }
  }

  // PD Official Communication Center & Owner Admin Center
  fun saveOfficialBackendUrl(rawUrl: String) {
    val trimmed = rawUrl.trim()
    if (trimmed.isNotEmpty() && OfficialSanitizer.sanitizeBackendBaseUrl(trimmed).isBlank()) {
      _uiNotice.value = "Backend URL must use https:// (or localhost for local testing)."
      return
    }
    viewModelScope.launch {
      val clean = if (trimmed.isEmpty()) "" else OfficialSanitizer.sanitizeBackendBaseUrl(trimmed)
      prefsRepo.updateOfficialBackendUrl(clean)
      _uiNotice.value = if (clean.isEmpty()) "Official server URL cleared." else "Saved Official Communication server URL."
    }
  }

  fun updateOfficialSyncEnabled(enabled: Boolean) {
    viewModelScope.launch { prefsRepo.updateOfficialSyncEnabled(enabled) }
  }

  fun syncOfficialAnnouncements(manual: Boolean = false) {
    viewModelScope.launch {
      when (val res = officialRepo.syncAnnouncements()) {
        is OfficialApiResult.Success -> {
          if (manual) {
            _uiNotice.value =
              if (res.value.isNotEmpty()) "Synced ${res.value.size} new official announcement(s)."
              else if (officialSyncStatus.value.isConfigured) "Official announcements are up to date."
              else "Configure the Official Communication server URL in Settings → Admin Center."
          }
        }
        is OfficialApiResult.Error -> {
          if (manual) _uiNotice.value = res.message
        }
      }
    }
  }

  fun markOfficialAnnouncementRead(id: String) {
    viewModelScope.launch { officialRepo.markRead(id) }
  }

  fun markAllOfficialAnnouncementsRead() {
    viewModelScope.launch { officialRepo.markAllRead() }
  }

  fun deleteOfficialAnnouncementLocally(id: String) {
    viewModelScope.launch {
      officialRepo.deleteLocally(id)
      _uiNotice.value = "Removed from this device."
    }
  }

  fun clearAllOfficialAnnouncementsLocally() {
    viewModelScope.launch {
      officialRepo.clearAllLocally()
      _uiNotice.value = "Cleared local official announcements."
    }
  }

  fun reactToOfficialAnnouncement(
    announcementId: String,
    reaction: com.example.official.OfficialReactionType,
  ) {
    viewModelScope.launch {
      when (val res = officialRepo.toggleAnnouncementReaction(announcementId, reaction)) {
        is OfficialApiResult.Success -> {}
        is OfficialApiResult.Error -> _uiNotice.value = res.message
      }
    }
  }

  fun refreshOfficialFeedback() {
    viewModelScope.launch {
      officialRepo.fetchPublicFeedback()
    }
  }

  fun submitOfficialFeedback(
    authorLabel: String,
    reaction: com.example.official.OfficialReactionType?,
    comment: String,
    onSuccess: () -> Unit,
  ) {
    viewModelScope.launch {
      when (val res = officialRepo.submitPublicFeedback(authorLabel, reaction, comment)) {
        is OfficialApiResult.Success -> {
          onSuccess()
          _uiNotice.value = "Feedback submitted. Asante!"
        }
        is OfficialApiResult.Error -> _uiNotice.value = res.message
      }
    }
  }

  fun adminLogin(password: String) {
    viewModelScope.launch { officialRepo.adminLogin(password) }
  }

  fun adminLogout() {
    viewModelScope.launch {
      officialRepo.adminLogout()
      _uiNotice.value = "Signed out of Admin Center."
    }
  }

  fun refreshAdminDashboard() {
    viewModelScope.launch { officialRepo.refreshAdminDashboard() }
  }

  fun refreshAdminFeedback(
    statusFilter: String = "all",
    reactionFilter: String = "all",
    searchQuery: String = "",
  ) {
    viewModelScope.launch {
      officialRepo.fetchAdminFeedback(statusFilter, reactionFilter, searchQuery)
    }
  }

  fun toggleAdminFeedbackReviewed(id: String, reviewed: Boolean) {
    viewModelScope.launch {
      when (val res = officialRepo.setAdminFeedbackReviewed(id, reviewed)) {
        is OfficialApiResult.Success ->
          _uiNotice.value = if (reviewed) "Marked as reviewed." else "Marked as pending."
        is OfficialApiResult.Error -> _uiNotice.value = res.message
      }
    }
  }

  fun deleteAdminFeedback(id: String) {
    viewModelScope.launch {
      when (val res = officialRepo.deleteAdminFeedback(id)) {
        is OfficialApiResult.Success -> _uiNotice.value = "Feedback deleted."
        is OfficialApiResult.Error -> _uiNotice.value = res.message
      }
    }
  }

  fun saveAdminAnnouncement(
    draft: AdminAnnouncementDraft,
    publishNow: Boolean,
    onSaved: () -> Unit,
  ) {
    viewModelScope.launch {
      when (val res = officialRepo.saveAdminAnnouncement(draft, publishNow)) {
        is OfficialApiResult.Success -> {
          _uiNotice.value =
            when {
              publishNow -> "Published official announcement."
              res.value.status == "SCHEDULED" -> "Scheduled official announcement."
              else -> "Saved draft."
            }
          onSaved()
        }
        is OfficialApiResult.Error -> _uiNotice.value = res.message
      }
    }
  }

  fun performAdminStatusAction(id: String, action: String) {
    viewModelScope.launch {
      when (val res = officialRepo.performAdminStatusAction(id, action)) {
        is OfficialApiResult.Success -> _uiNotice.value = "Updated announcement status."
        is OfficialApiResult.Error -> _uiNotice.value = res.message
      }
    }
  }

  fun changeAdminPassword(
    currentPassword: String,
    newPassword: String,
    onDone: () -> Unit,
  ) {
    viewModelScope.launch {
      when (val res = officialRepo.changeAdminPassword(currentPassword, newPassword)) {
        is OfficialApiResult.Success -> {
          _uiNotice.value = "Admin password updated."
          onDone()
        }
        is OfficialApiResult.Error -> _uiNotice.value = res.message
      }
    }
  }

  fun saveAdminChannelProfile(displayName: String, avatarUrl: String) {
    viewModelScope.launch {
      when (val res = officialRepo.updateAdminProfile(displayName, avatarUrl)) {
        is OfficialApiResult.Success -> _uiNotice.value = "Updated official channel profile."
        is OfficialApiResult.Error -> _uiNotice.value = res.message
      }
    }
  }

  fun uploadAdminChannelAvatar(context: Context, uri: Uri) {
    viewModelScope.launch(Dispatchers.IO) {
      val payload =
        runCatching {
          val stream = context.contentResolver.openInputStream(uri) ?: return@runCatching null
          val bitmap = stream.use { android.graphics.BitmapFactory.decodeStream(it) }
            ?: return@runCatching null
          val maxDim = 512
          val scale = minOf(1f, maxDim.toFloat() / maxOf(bitmap.width, bitmap.height).coerceAtLeast(1))
          val scaled =
            if (scale < 1f) {
              android.graphics.Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).toInt().coerceAtLeast(1),
                (bitmap.height * scale).toInt().coerceAtLeast(1),
                true,
              )
            } else {
              bitmap
            }
          val out = java.io.ByteArrayOutputStream()
          scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, 82, out)
          val bytes = out.toByteArray()
          if (scaled !== bitmap) scaled.recycle()
          bitmap.recycle()
          bytes
        }.getOrNull()

      if (payload == null || payload.isEmpty() || payload.size > 512 * 1024) {
        _uiNotice.value = "Could not process selected image (must be under 512 KB)."
        return@launch
      }
      when (val res = officialRepo.uploadAdminAvatar(payload, "image/jpeg")) {
        is OfficialApiResult.Success -> _uiNotice.value = "Official profile picture updated."
        is OfficialApiResult.Error -> _uiNotice.value = res.message
      }
    }
  }

  fun resetAdminChannelAvatar() {
    viewModelScope.launch {
      when (val res = officialRepo.deleteAdminAvatar()) {
        is OfficialApiResult.Success -> _uiNotice.value = "Reset official profile picture."
        is OfficialApiResult.Error -> _uiNotice.value = res.message
      }
    }
  }

  fun updateDefaultAvatarStyle(style: ModernAvatarStyle) {
    viewModelScope.launch {
      prefsRepo.updateDefaultAvatarStyle(style)
      _uiNotice.value = "Default avatar style set to ${style.label}."
    }
  }

  fun updateFontSize(sizeSp: Float) {
    viewModelScope.launch { prefsRepo.updateFontSize(sizeSp) }
  }

  fun updateFontStyle(style: FontStyleOption) {
    viewModelScope.launch { prefsRepo.updateFontStyle(style) }
  }

  fun updateFontWeight(weight: FontWeightOption) {
    viewModelScope.launch { prefsRepo.updateFontWeight(weight) }
  }

  fun updateTypography(
    style: FontStyleOption,
    weight: FontWeightOption,
    sizeSp: Float,
  ) {
    viewModelScope.launch {
      prefsRepo.updateTypography(style = style, weight = weight, sizeSp = sizeSp)
      _uiNotice.value = "Applied ${style.displayName} (${weight.displayName})."
    }
  }

  fun resetTypographyToSystemDefault() {
    viewModelScope.launch {
      prefsRepo.updateTypography(
        style = FontStyleOption.SYSTEM_DEFAULT,
        weight = FontWeightOption.REGULAR,
        sizeSp = 15f,
      )
      _uiNotice.value = "Reset typography to System Default."
    }
  }

  fun updateBubbleStyle(style: BubbleStyleOption) {
    viewModelScope.launch { prefsRepo.updateBubbleStyle(style) }
  }

  fun updateBubbleRadius(radiusDp: Float) {
    viewModelScope.launch { prefsRepo.updateBubbleCornerRadius(radiusDp) }
  }

  fun updateBubbleSpacing(spacingDp: Float) {
    viewModelScope.launch { prefsRepo.updateBubbleSpacing(spacingDp) }
  }

  fun selectBuiltInWallpaper(
    wallpaperId: String,
    fitMode: String = preferences.value.wallpaperFitMode,
  ) {
    viewModelScope.launch {
      wallpaperRepo.setGlobalBuiltInWallpaper(wallpaperId = wallpaperId, fitMode = fitMode)
    }
  }

  fun updateWallpaperDim(alpha: Float) {
    viewModelScope.launch { prefsRepo.updateWallpaperDim(alpha) }
  }

  fun updateWallpaperFitMode(fitMode: String) {
    viewModelScope.launch { wallpaperRepo.updateGlobalWallpaperFitMode(fitMode) }
  }

  fun saveCroppedWallpaper(
    sourceUri: Uri,
    scale: Float,
    offsetXFraction: Float,
    offsetYFraction: Float,
    dimAlpha: Float? = null,
    fitMode: String = "CROP",
  ) {
    viewModelScope.launch {
      val path =
        wallpaperRepo.saveGlobalCroppedWallpaper(
          sourceUri = sourceUri,
          scale = scale,
          offsetXFraction = offsetXFraction,
          offsetYFraction = offsetYFraction,
          dimAlpha = dimAlpha,
          fitMode = fitMode,
        )
      _uiNotice.value =
        if (path != null) "Global default wallpaper applied."
        else "Could not process selected wallpaper image."
    }
  }

  fun setConversationBuiltInWallpaper(
    address: String,
    threadId: Long,
    wallpaperId: String,
    dimAlpha: Float = 0.25f,
    fitMode: String = "CROP",
  ) {
    viewModelScope.launch {
      wallpaperRepo.setConversationBuiltInWallpaper(
        address = address,
        threadId = threadId,
        wallpaperId = wallpaperId,
        dimAlpha = dimAlpha,
        fitMode = fitMode,
      )
      _uiNotice.value = "Updated wallpaper for this conversation."
    }
  }

  fun saveConversationCroppedWallpaper(
    address: String,
    threadId: Long,
    sourceUri: Uri,
    scale: Float,
    offsetXFraction: Float,
    offsetYFraction: Float,
    dimAlpha: Float = 0.25f,
    fitMode: String = "CROP",
  ) {
    viewModelScope.launch {
      val path =
        wallpaperRepo.saveConversationCroppedWallpaper(
          address = address,
          threadId = threadId,
          sourceUri = sourceUri,
          scale = scale,
          offsetXFraction = offsetXFraction,
          offsetYFraction = offsetYFraction,
          dimAlpha = dimAlpha,
          fitMode = fitMode,
        )
      _uiNotice.value =
        if (path != null) "Applied custom wallpaper for this conversation."
        else "Could not process selected wallpaper image."
    }
  }

  fun updateConversationWallpaperDimAndFit(
    address: String,
    dimAlpha: Float,
    fitMode: String,
  ) {
    viewModelScope.launch {
      wallpaperRepo.updateConversationWallpaperDimAndFit(address, dimAlpha, fitMode)
    }
  }

  fun resetConversationWallpaper(address: String) {
    viewModelScope.launch {
      wallpaperRepo.resetConversationWallpaperToGlobal(address)
      _uiNotice.value = "Conversation wallpaper reset to Global Default."
    }
  }

  fun resetAllConversationWallpapers() {
    viewModelScope.launch {
      wallpaperRepo.resetAllConversationWallpapersToGlobal()
      _uiNotice.value = "All conversations now use the Global Default wallpaper."
    }
  }

  // Group Conversations & Multiple Text (Broadcast SMS)
  fun setPreselectedGroupCandidates(candidates: List<Categorizer.RecipientCandidate>) {
    _preselectedGroupCandidates.value = candidates
  }

  fun clearPreselectedGroupCandidates() {
    _preselectedGroupCandidates.value = emptyList()
  }

  fun setPreselectedMultipleTextCandidates(candidates: List<Categorizer.RecipientCandidate>) {
    _preselectedMultipleTextCandidates.value = candidates
  }

  fun clearPreselectedMultipleTextCandidates() {
    _preselectedMultipleTextCandidates.value = emptyList()
  }

  fun observeGroup(groupId: String): Flow<GroupConversationEntity?> =
    groupAndBulkRepo.observeGroup(groupId)

  fun observeGroupMembers(groupId: String): Flow<List<GroupMemberEntity>> =
    groupAndBulkRepo.observeGroupMembers(groupId)

  fun observeGroupMessages(groupId: String): Flow<List<GroupMessageEntity>> =
    groupAndBulkRepo.observeGroupMessages(groupId)

  fun observeGroupMessageRecipients(groupId: String): Flow<List<GroupMessageRecipientEntity>> =
    groupAndBulkRepo.observeGroupMessageRecipients(groupId)

  fun observeMultipleTextOperation(operationId: String): Flow<MultipleTextOperationEntity?> =
    groupAndBulkRepo.observeMultipleTextOperation(operationId)

  fun observeMultipleTextRecipients(operationId: String): Flow<List<MultipleTextRecipientEntity>> =
    groupAndBulkRepo.observeMultipleTextRecipients(operationId)

  fun inspectCarrierMmsCapability(subId: Int): CarrierMmsCapability =
    groupAndBulkRepo.inspectCarrierMmsCapability(subId)

  fun resolveGroupWallpaper(group: GroupConversationEntity?): com.example.domain.ResolvedWallpaper =
    groupAndBulkRepo.resolveGroupWallpaper(preferences.value, group)

  fun createGroup(
    name: String,
    members: List<Categorizer.RecipientCandidate>,
    deliveryMode: GroupDeliveryMode,
    avatarSourceUri: Uri? = null,
    avatarScale: Float = 1f,
    avatarOffsetX: Float = 0f,
    avatarOffsetY: Float = 0f,
    onSuccess: (groupId: String) -> Unit,
  ) {
    viewModelScope.launch {
      val subId = _selectedSimOverride.value ?: preferences.value.defaultSubscriptionId
      when (
        val res =
          groupAndBulkRepo.createGroup(
            name = name,
            members = members,
            deliveryMode = deliveryMode,
            preferredSubId = subId,
            avatarSourceUri = avatarSourceUri,
            avatarScale = avatarScale,
            avatarOffsetX = avatarOffsetX,
            avatarOffsetY = avatarOffsetY,
          )
      ) {
        is GroupActionResult.Success -> {
          _uiNotice.value = res.message
          onSuccess(res.groupId)
        }
        is GroupActionResult.Error -> _uiNotice.value = res.message
      }
    }
  }

  fun renameGroup(groupId: String, newName: String) {
    viewModelScope.launch {
      when (val res = groupAndBulkRepo.renameGroup(groupId, newName)) {
        is GroupActionResult.Success -> _uiNotice.value = res.message
        is GroupActionResult.Error -> _uiNotice.value = res.message
      }
    }
  }

  fun updateGroupDeliveryMode(groupId: String, mode: GroupDeliveryMode) {
    viewModelScope.launch {
      val subId = _selectedSimOverride.value ?: preferences.value.defaultSubscriptionId
      when (val res = groupAndBulkRepo.updateGroupDeliveryMode(groupId, mode, subId)) {
        is GroupActionResult.Success -> _uiNotice.value = res.message
        is GroupActionResult.Error -> _uiNotice.value = res.message
      }
    }
  }

  fun addMembersToGroup(
    groupId: String,
    candidates: List<Categorizer.RecipientCandidate>,
    onDone: () -> Unit = {},
  ) {
    viewModelScope.launch {
      when (val res = groupAndBulkRepo.addMembersToGroup(groupId, candidates)) {
        is GroupActionResult.Success -> {
          _uiNotice.value = res.message
          onDone()
        }
        is GroupActionResult.Error -> _uiNotice.value = res.message
      }
    }
  }

  fun removeMemberFromGroup(groupId: String, normalizedPhoneKey: String) {
    viewModelScope.launch {
      when (val res = groupAndBulkRepo.removeMemberFromGroup(groupId, normalizedPhoneKey)) {
        is GroupActionResult.Success -> _uiNotice.value = res.message
        is GroupActionResult.Error -> _uiNotice.value = res.message
      }
    }
  }

  fun updateGroupAvatar(
    groupId: String,
    sourceUri: Uri,
    scale: Float = 1f,
    offsetXFraction: Float = 0f,
    offsetYFraction: Float = 0f,
  ) {
    viewModelScope.launch {
      val ok = groupAndBulkRepo.updateGroupAvatar(groupId, sourceUri, scale, offsetXFraction, offsetYFraction)
      _uiNotice.value =
        if (ok) "Updated group photo." else "Could not load selected group image."
    }
  }

  fun clearGroupAvatar(groupId: String) {
    viewModelScope.launch {
      groupAndBulkRepo.clearGroupAvatar(groupId)
      _uiNotice.value = "Reset group avatar to icon."
    }
  }

  fun setGroupBuiltInWallpaper(
    groupId: String,
    wallpaperId: String,
    dimAlpha: Float = 0.25f,
    fitMode: String = "CROP",
  ) {
    viewModelScope.launch {
      groupAndBulkRepo.setGroupBuiltInWallpaper(groupId, wallpaperId, dimAlpha, fitMode)
      _uiNotice.value = "Updated wallpaper for this group."
    }
  }

  fun saveGroupCroppedWallpaper(
    groupId: String,
    sourceUri: Uri,
    scale: Float,
    offsetXFraction: Float,
    offsetYFraction: Float,
    dimAlpha: Float = 0.25f,
    fitMode: String = "CROP",
  ) {
    viewModelScope.launch {
      val path =
        groupAndBulkRepo.saveGroupCroppedWallpaper(
          groupId = groupId,
          sourceUri = sourceUri,
          scale = scale,
          offsetXFraction = offsetXFraction,
          offsetYFraction = offsetYFraction,
          dimAlpha = dimAlpha,
          fitMode = fitMode,
        )
      _uiNotice.value =
        if (path != null) "Applied custom wallpaper for this group."
        else "Could not process selected wallpaper image."
    }
  }

  fun updateGroupWallpaperDimAndFit(groupId: String, dimAlpha: Float, fitMode: String) {
    viewModelScope.launch {
      groupAndBulkRepo.updateGroupWallpaperDimAndFit(groupId, dimAlpha, fitMode)
    }
  }

  fun resetGroupWallpaper(groupId: String) {
    viewModelScope.launch {
      groupAndBulkRepo.resetGroupWallpaper(groupId)
      _uiNotice.value = "Group wallpaper reset to Global Default."
    }
  }

  fun toggleGroupPin(groupId: String) {
    viewModelScope.launch { groupAndBulkRepo.toggleGroupPin(groupId) }
  }

  fun toggleGroupMute(groupId: String) {
    viewModelScope.launch { groupAndBulkRepo.toggleGroupMute(groupId) }
  }

  fun markGroupRead(groupId: String) {
    viewModelScope.launch { groupAndBulkRepo.markGroupRead(groupId) }
  }

  fun deleteGroup(groupId: String) {
    viewModelScope.launch {
      groupAndBulkRepo.deleteGroup(groupId)
      db.messageReactionDao().deleteAllForAddress("group:$groupId")
      _uiNotice.value = "Group deleted."
    }
  }

  fun sendGroupSms(
    groupId: String,
    body: String,
    onResult: (GroupSendResult) -> Unit,
  ) {
    viewModelScope.launch {
      val prefs = preferences.value
      val subId = _selectedSimOverride.value ?: prefs.defaultSubscriptionId
      val result =
        try {
          groupAndBulkRepo.sendGroupSmsMessage(
            groupId = groupId,
            body = body,
            preferredSubId = subId,
            requestDeliveryReport = prefs.deliveryReportsEnabled,
            onBatchProgressOrComplete = { smsRepo.refreshFromProvider() },
          )
        } catch (error: Throwable) {
          GroupSendResult.Error(error.localizedMessage ?: "Failed to send group SMS.")
        }
      when (result) {
        is GroupSendResult.Error -> _uiNotice.value = result.reason
        is GroupSendResult.CarrierMmsBlocked -> _uiNotice.value = result.reason
        is GroupSendResult.Started -> {}
      }
      onResult(result)
    }
  }

  fun recordGroupMmsHandoff(
    groupId: String,
    body: String,
    attachmentUri: Uri?,
    attachmentMimeType: String?,
    onResult: (GroupSendResult) -> Unit,
  ) {
    viewModelScope.launch {
      val subId = _selectedSimOverride.value ?: preferences.value.defaultSubscriptionId
      val result =
        groupAndBulkRepo.recordGroupMmsHandoff(
          groupId = groupId,
          body = body,
          attachmentUri = attachmentUri,
          attachmentMimeType = attachmentMimeType,
          preferredSubId = subId,
        )
      if (result is GroupSendResult.Error) {
        _uiNotice.value = result.reason
      }
      onResult(result)
    }
  }

  fun retryFailedGroupMessage(messageId: String) {
    viewModelScope.launch {
      val prefs = preferences.value
      val subId = _selectedSimOverride.value ?: prefs.defaultSubscriptionId
      when (
        val res =
          groupAndBulkRepo.retryFailedGroupRecipients(
            messageId = messageId,
            preferredSubId = subId,
            requestDeliveryReport = prefs.deliveryReportsEnabled,
            onCompleted = { smsRepo.refreshFromProvider() },
          )
      ) {
        is GroupSendResult.Started -> _uiNotice.value = "Retrying ${res.totalRecipients} failed recipient(s)…"
        is GroupSendResult.Error -> _uiNotice.value = res.reason
        is GroupSendResult.CarrierMmsBlocked -> _uiNotice.value = res.reason
      }
    }
  }

  fun cancelGroupMessage(messageId: String) {
    viewModelScope.launch {
      val count = groupAndBulkRepo.cancelGroupMessageQueue(messageId)
      _uiNotice.value =
        if (count > 0) "Cancelled $count queued group SMS recipient(s)."
        else "Group send queue stopped."
    }
  }

  fun startMultipleTextSend(
    candidates: List<Categorizer.RecipientCandidate>,
    body: String,
    onResult: (MultipleTextStartResult) -> Unit,
  ) {
    viewModelScope.launch {
      val prefs = preferences.value
      val subId = _selectedSimOverride.value ?: prefs.defaultSubscriptionId
      val result =
        groupAndBulkRepo.startMultipleTextSend(
          candidates = candidates,
          body = body,
          preferredSubId = subId,
          requestDeliveryReport = prefs.deliveryReportsEnabled,
          onComplete = { smsRepo.refreshFromProvider() },
        )
      if (result is MultipleTextStartResult.Rejected) {
        _uiNotice.value = result.reason
      }
      onResult(result)
    }
  }

  fun cancelMultipleText(operationId: String) {
    viewModelScope.launch {
      val count = groupAndBulkRepo.cancelMultipleText(operationId)
      _uiNotice.value =
        if (count > 0) "Cancelled $count queued recipient(s)."
        else "Broadcast queue cancelled."
    }
  }

  fun retryFailedMultipleText(operationId: String) {
    viewModelScope.launch {
      when (
        val res =
          groupAndBulkRepo.retryFailedMultipleText(
            operationId = operationId,
            onComplete = { smsRepo.refreshFromProvider() },
          )
      ) {
        is MultipleTextStartResult.Started ->
          _uiNotice.value = "Retrying ${res.acceptedCount} failed recipient(s)…"
        is MultipleTextStartResult.Rejected -> _uiNotice.value = res.reason
      }
    }
  }

  fun deleteMultipleTextOperation(operationId: String) {
    viewModelScope.launch { groupAndBulkRepo.deleteMultipleTextOperation(operationId) }
  }

  // SMS & Reply & Notification Settings
  fun updateSwipeToReply(enabled: Boolean) {
    viewModelScope.launch { prefsRepo.updateSwipeToReply(enabled) }
  }

  fun updateConfirmReplyBeforeSending(enabled: Boolean) {
    viewModelScope.launch { prefsRepo.updateConfirmReplyBeforeSending(enabled) }
  }

  fun updateUsePdReplyMetadata(enabled: Boolean) {
    viewModelScope.launch { prefsRepo.updateUsePdReplyMetadata(enabled) }
  }

  fun updateIncludePlainTextReplyQuote(enabled: Boolean) {
    viewModelScope.launch { prefsRepo.updateIncludePlainTextReplyQuote(enabled) }
  }

  fun updateDeliveryReportsEnabled(enabled: Boolean) {
    viewModelScope.launch { prefsRepo.updateDeliveryReportsEnabled(enabled) }
  }

  fun updateDeliveryDisplayStyle(style: DeliveryDisplayStyle) {
    viewModelScope.launch { prefsRepo.updateDeliveryDisplayStyle(style) }
  }

  fun updateDeliverySoundAlert(enabled: Boolean) {
    viewModelScope.launch { prefsRepo.updateDeliverySoundAlert(enabled) }
  }

  fun updateShowDeliveryTimestamp(enabled: Boolean) {
    viewModelScope.launch { prefsRepo.updateShowDeliveryTimestamp(enabled) }
  }

  fun updateNotificationsEnabled(enabled: Boolean) {
    viewModelScope.launch { prefsRepo.updateNotificationsEnabled(enabled) }
  }

  fun updateNotificationSoundEnabled(enabled: Boolean) {
    viewModelScope.launch { prefsRepo.updateNotificationSoundEnabled(enabled) }
  }

  fun updateNotificationPreview(enabled: Boolean) {
    viewModelScope.launch { prefsRepo.updateNotificationPreview(enabled) }
  }

  fun updateNotificationVibrate(enabled: Boolean) {
    viewModelScope.launch { prefsRepo.updateNotificationVibrate(enabled) }
  }
 
  fun updateSentMessageSound(enabled: Boolean) {
    viewModelScope.launch { prefsRepo.updateSentMessageSound(enabled) }
  }

  fun updateOutgoingHapticEnabled(enabled: Boolean) {
    viewModelScope.launch { prefsRepo.updateOutgoingHapticEnabled(enabled) }
  }

  fun updateInChatIncomingSound(enabled: Boolean) {
    viewModelScope.launch { prefsRepo.updateInChatIncomingSound(enabled) }
  }

  fun updateMessageToneStyle(style: String) {
    viewModelScope.launch { prefsRepo.updateMessageToneStyle(style) }
  }

  fun updateSentTone(toneId: String, customUri: String? = null) {
    viewModelScope.launch { prefsRepo.updateSentTone(toneId, customUri) }
  }

  fun restoreDefaultSentTone() {
    viewModelScope.launch {
      prefsRepo.restoreDefaultSentTone()
      _uiNotice.value = "Restored default sent message tone."
    }
  }

  fun updateReceivedTone(toneId: String, customUri: String? = null) {
    viewModelScope.launch { prefsRepo.updateReceivedTone(toneId, customUri) }
  }

  fun updateCustomIncomingSound(uri: String, label: String) {
    viewModelScope.launch {
      prefsRepo.updateCustomIncomingSound(uri, label)
      _uiNotice.value = "Incoming sound set to $label."
    }
  }

  fun restoreDefaultReceivedTone() {
    viewModelScope.launch {
      prefsRepo.restoreDefaultReceivedTone()
      _uiNotice.value = "Restored default received message tone."
    }
  }

  fun updateConversationNotificationSound(
    address: String,
    threadId: Long,
    soundUri: String?,
    soundLabel: String?,
  ) {
    viewModelScope.launch {
      val key = Categorizer.matchKey(address).ifBlank { address.trim() }
      db.threadPreferenceDao()
        .setCustomNotificationSound(
          addressKey = key,
          threadId = threadId,
          soundUri = soundUri,
          soundLabel = soundLabel,
        )
      _uiNotice.value =
        if (soundUri.isNullOrBlank()) {
          "Outside-app notification sound reset to Global Default."
        } else {
          "Outside-app sound set to ${soundLabel ?: "Custom sound"}."
        }
    }
  }

  fun updateInChatReceivedTone(toneId: String, customUri: String? = null) {
    viewModelScope.launch { prefsRepo.updateInChatReceivedTone(toneId, customUri) }
  }

  fun updateCustomInChatIncomingSound(uri: String, label: String) {
    viewModelScope.launch {
      prefsRepo.updateCustomInChatIncomingSound(uri, label)
      _uiNotice.value = "In-chat incoming sound set to $label."
    }
  }

  fun restoreDefaultInChatReceivedTone() {
    viewModelScope.launch {
      prefsRepo.restoreDefaultInChatReceivedTone()
      _uiNotice.value = "Restored default in-chat incoming sound."
    }
  }

  fun updateConversationInChatSound(
    address: String,
    threadId: Long,
    soundUri: String?,
    soundLabel: String?,
  ) {
    viewModelScope.launch {
      val key = Categorizer.matchKey(address).ifBlank { address.trim() }
      db.threadPreferenceDao()
        .setCustomInChatSound(
          addressKey = key,
          threadId = threadId,
          soundUri = soundUri,
          soundLabel = soundLabel,
        )
      _uiNotice.value =
        if (soundUri.isNullOrBlank()) {
          "In-chat sound reset to Global Default."
        } else {
          "In-chat sound set to ${soundLabel ?: "Custom sound"}."
        }
    }
  }

  fun updateSendReactionsAsSms(enabled: Boolean) {
    viewModelScope.launch { prefsRepo.updateSendReactionsAsSms(enabled) }
  }

  fun observeGroupReactions(groupId: String): Flow<Map<String, List<MessageReactionItem>>> =
    smsRepo.observeGroupReactions(groupId)

  fun toggleOrSetGroupMessageReaction(
    groupId: String,
    message: GroupMessageEntity,
    emoji: String,
  ) {
    val cleanEmoji = emoji.trim()
    if (!ReactionProtocol.isValidReactionEmoji(cleanEmoji)) return
    viewModelScope.launch {
      val addressKey = "group:$groupId"
      val msgTrackingKey = "group_msg:${message.messageId}"
      val reactionDao = db.messageReactionDao()
      val existing = reactionDao.getForMessageAndReactor(msgTrackingKey, "me")

      if (existing != null && existing.emoji == cleanEmoji) {
        reactionDao.deleteForMessageAndReactor(msgTrackingKey, "me")
        return@launch
      }

      val now = System.currentTimeMillis()
      val preview = ReactionProtocol.sanitizePreviewSnippet(message.body)
      reactionDao.applyReactionEvent(
        MessageReactionEntity(
          eventId = "local_${msgTrackingKey}_me_${cleanEmoji}_$now",
          messageTrackingKey = msgTrackingKey,
          messageProviderId = -1L,
          threadId = -1L,
          addressKey = addressKey,
          reactorKey = "me",
          reactorName = "You",
          emoji = cleanEmoji,
          isFromMe = true,
          targetPreview = preview,
          timestamp = now,
          sourceProtocol = "LOCAL",
          deliveryState = "LOCAL",
        )
      )
      prefsRepo.recordRecentReactionEmoji(cleanEmoji)
    }
  }

  fun toggleOrSetMessageReaction(
    address: String,
    message: ChatMessage,
    emoji: String,
    senderName: String? = null,
  ) {
    val cleanEmoji = emoji.trim()
    if (!ReactionProtocol.isValidReactionEmoji(cleanEmoji)) return
    viewModelScope.launch {
      val addressKey = Categorizer.matchKey(address)
      val msgTrackingKey =
        message.trackingKey.ifBlank {
          if (message.id > 0) "sms_${message.id}" else "msg_${message.timestamp}"
        }
      val reactionDao = db.messageReactionDao()
      val existing = reactionDao.getForMessageAndReactor(msgTrackingKey, "me")
      val prefs = preferences.value
      val isPdCompatible = db.threadPreferenceDao().getByKey(addressKey)?.isPdReactionCompatible == true
      val canDispatchSms =
        _hasSmsPermissions.value &&
          !simEnvironmentState.value.isAirplaneModeOn &&
          activeSims.value.isNotEmpty() &&
          Categorizer.isValidRecipient(address)
      val now = System.currentTimeMillis()
      val subId = _selectedSimOverride.value ?: prefs.defaultSubscriptionId

      if (existing != null && existing.emoji == cleanEmoji) {
        reactionDao.deleteForMessageAndReactor(msgTrackingKey, "me")
        if (canDispatchSms && isPdCompatible) {
          runCatching {
            val wirePacket =
              ReactionProtocol.formatPdReactionPacket(
                op = ReactionProtocol.ReactionOp.REMOVE,
                emoji = cleanEmoji,
                targetTimestamp = message.timestamp,
                targetBody = message.body,
              )
            smsEngine.sendSilentReactionTransportSms(
              recipient = address,
              wireBody = wirePacket,
              preferredSubId = subId,
              operationNonce = "react_rm_${msgTrackingKey}_${cleanEmoji}_${now / 3000L}",
            )
          }
        }
        return@launch
      }

      val sourceProtocol =
        when {
          canDispatchSms && isPdCompatible -> "PD_REACT_V1"
          canDispatchSms && prefs.sendReactionsAsSms -> "SMS_FALLBACK"
          else -> "LOCAL"
        }
      val deliveryState =
        when (sourceProtocol) {
          "PD_REACT_V1" -> "SENT_PD"
          "SMS_FALLBACK" -> "SENT_FALLBACK"
          else -> "LOCAL"
        }

      val preview = ReactionProtocol.sanitizePreviewSnippet(message.body)
      reactionDao.applyReactionEvent(
        MessageReactionEntity(
          eventId = "local_${msgTrackingKey}_me_${cleanEmoji}_$now",
          messageTrackingKey = msgTrackingKey,
          messageProviderId = message.id,
          threadId = message.threadId,
          addressKey = addressKey,
          reactorKey = "me",
          reactorName = "You",
          emoji = cleanEmoji,
          isFromMe = true,
          targetPreview = preview,
          timestamp = now,
          sourceProtocol = sourceProtocol,
          deliveryState = deliveryState,
        )
      )
      prefsRepo.recordRecentReactionEmoji(cleanEmoji)

      if (canDispatchSms && (isPdCompatible || prefs.sendReactionsAsSms)) {
        runCatching {
          val wireText =
            if (isPdCompatible) {
              ReactionProtocol.formatPdReactionPacket(
                op = ReactionProtocol.ReactionOp.SET,
                emoji = cleanEmoji,
                targetTimestamp = message.timestamp,
                targetBody = message.body,
              )
            } else {
              ReactionProtocol.formatOutgoingReactionSms(cleanEmoji, message.body, senderName)
            }
          smsEngine.sendSilentReactionTransportSms(
            recipient = address,
            wireBody = wireText,
            preferredSubId = subId,
            operationNonce = "react_${msgTrackingKey}_${cleanEmoji}_${now / 3000L}",
          )
        }
      }
    }
  }

  fun sendSharedSms(
    target: ShareRecipientSelection,
    body: String,
    onResult: (accepted: Boolean, routeAddress: String?, routeGroupId: String?) -> Unit,
  ) {
    val cleanBody = body.trim()
    if (cleanBody.isEmpty()) {
      _uiNotice.value = "Message text cannot be empty."
      onResult(false, null, null)
      return
    }
    if (!target.groupId.isNullOrBlank()) {
      sendGroupSms(target.groupId, cleanBody) { res ->
        if (res is GroupSendResult.Started) {
          _uiNotice.value = "Sent shared message to ${target.displayName}."
          onResult(true, null, target.groupId)
        } else {
          onResult(false, null, null)
        }
      }
    } else {
      sendMessage(target.address, cleanBody, replyTarget = null) { accepted ->
        if (accepted) {
          _uiNotice.value = "Sent shared message to ${target.displayName}."
          onResult(true, target.address, null)
        } else {
          onResult(false, null, null)
        }
      }
    }
  }

  fun updateEdgeLightingEnabled(enabled: Boolean) {
    viewModelScope.launch { prefsRepo.updateEdgeLightingEnabled(enabled) }
  }

  fun updateEdgeLightingStyle(style: String) {
    viewModelScope.launch { prefsRepo.updateEdgeLightingStyle(style) }
  }

  fun updateEdgeLightingPattern(patternId: String) {
    viewModelScope.launch { prefsRepo.updateEdgeLightingPattern(patternId) }
  }

  fun updateEdgeLightingDuration(durationSec: Int) {
    viewModelScope.launch { prefsRepo.updateEdgeLightingDuration(durationSec) }
  }

  fun updateEdgeLightingSpeed(speed: Float) {
    viewModelScope.launch { prefsRepo.updateEdgeLightingSpeed(speed) }
  }

  fun updateEdgeLightingIntensity(intensity: Float) {
    viewModelScope.launch { prefsRepo.updateEdgeLightingIntensity(intensity) }
  }

  fun updateCallEdgeLightingEnabled(enabled: Boolean) {
    viewModelScope.launch { prefsRepo.updateCallEdgeLightingEnabled(enabled) }
  }

  fun updatePdCallInterfaceEnabled(enabled: Boolean) {
    viewModelScope.launch { prefsRepo.updatePdCallInterfaceEnabled(enabled) }
  }

  fun updateCallCardStyle(styleId: String) {
    viewModelScope.launch { prefsRepo.updateCallCardStyle(styleId) }
  }

  fun updateCallBackground(backgroundId: String) {
    viewModelScope.launch {
      if (backgroundId != CallBackgroundOption.CUSTOM.id) {
        CallDialerHelper.clearCustomCallBackgroundFiles(app)
      }
      prefsRepo.updateCallBackground(backgroundId)
    }
  }

  fun saveCustomCallBackground(sourceUri: Uri) {
    viewModelScope.launch {
      val pathOrUri =
        withContext(Dispatchers.IO) {
          CallDialerHelper.saveCustomCallBackgroundSafUri(app, sourceUri)
        }
      if (pathOrUri != null) {
        prefsRepo.updateCallBackground(CallBackgroundOption.CUSTOM.id, pathOrUri)
        _uiNotice.value = "Updated Call Screen background photo."
      } else {
        _uiNotice.value = "Could not load selected image."
      }
    }
  }

  // App Updates (GitHub Releases)
  fun checkForUpdates(manual: Boolean = true) {
    updateManager.checkForUpdates(manual = manual)
  }

  fun clearAppUpdateNotification() {
    NotificationHelper.cancelAppUpdateNotification(app)
  }

  fun startUpdateDownload() {
    updateManager.startDownloadAndVerify()
  }

  fun cancelUpdateDownload() {
    updateManager.cancelDownload()
  }

  fun postponeUpdate() {
    updateManager.postponeUpdate()
    NotificationHelper.cancelAppUpdateNotification(app)
  }

  fun installReadyApk(activityContext: Context, apkFile: File) {
    updateManager.launchInstall(activityContext, apkFile)
      .onSuccess { launched ->
        if (!launched) {
          _uiNotice.value = "Allow 'Install unknown apps' for PD MESSAGES, then tap Install Now."
        }
      }
      .onFailure { err ->
        _uiNotice.value = err.localizedMessage ?: "Unable to launch package installer."
      }
  }

  fun updateDefaultSim(subId: Int) {
    viewModelScope.launch { prefsRepo.updateDefaultSubscriptionId(subId) }
  }

  fun updateAutoRetrieveMms(enabled: Boolean) {
    viewModelScope.launch { prefsRepo.updateAutoRetrieveMms(enabled) }
  }

  fun updateCharCounterMode(mode: CharacterCounterMode) {
    viewModelScope.launch { prefsRepo.updateCharacterCounterMode(mode) }
  }

  // App Lock
  fun enableAppLockWithPin(pin: String) {
    if (pin.length < 4) {
      _uiNotice.value = "PIN must be 4 digits."
      return
    }
    viewModelScope.launch {
      val hashed = AppLockManager.hashPin(pin)
      prefsRepo.setAppLockPin(hashed.hashBase64, hashed.saltBase64, enabled = true)
      _isAppUnlocked.value = true
      _uiNotice.value = "App Lock enabled with salted PBKDF2-SHA256 PIN protection."
    }
  }

  fun disableAppLock() {
    viewModelScope.launch {
      prefsRepo.updateAppLockEnabled(false)
      _uiNotice.value = "App Lock disabled."
    }
  }

  fun updateAppLockBiometrics(enabled: Boolean) {
    viewModelScope.launch { prefsRepo.updateAppLockBiometrics(enabled) }
  }

  // Scheduled SMS
  fun scheduleSms(
    recipientNumber: String,
    recipientName: String,
    body: String,
    scheduledAtMillis: Long,
    subscriptionId: Int,
  ) {
    if (!Categorizer.isValidRecipient(recipientNumber)) {
      _uiNotice.value = "Enter a valid recipient number."
      return
    }
    if (body.isBlank()) {
      _uiNotice.value = "Enter a message to schedule."
      return
    }
    if (scheduledAtMillis <= System.currentTimeMillis() + 10_000L) {
      _uiNotice.value = "Choose a future date and time (at least 1 minute ahead)."
      return
    }
    viewModelScope.launch {
      val id =
        db.scheduledSmsDao()
          .insert(
            ScheduledSmsEntity(
              recipientNumber = recipientNumber.trim(),
              recipientName = recipientName.ifBlank { recipientNumber.trim() },
              body = body.trim(),
              scheduledAtMillis = scheduledAtMillis,
              subscriptionId = subscriptionId,
              status = "SCHEDULED",
            )
          )
      ScheduledSmsWorker.enqueue(app, id, scheduledAtMillis)
      _uiNotice.value = "SMS scheduled."
    }
  }

  fun cancelScheduledSms(id: Long) {
    viewModelScope.launch {
      ScheduledSmsWorker.cancel(app, id)
      db.scheduledSmsDao().updateStatus(id, "CANCELLED", "Cancelled by user")
      _uiNotice.value = "Scheduled SMS cancelled."
    }
  }

  fun deleteScheduledSmsRecord(id: Long) {
    viewModelScope.launch {
      ScheduledSmsWorker.cancel(app, id)
      db.scheduledSmsDao().deleteById(id)
    }
  }


  // Encrypted Backup & Restore
  fun exportBackup(destUri: Uri, passphrase: String, includeSmsArchive: Boolean) {
    viewModelScope.launch {
      val prefs = preferences.value
      val blocked = db.blockedNumberDao().observeAll().first()
      val threadPrefs = db.threadPreferenceDao().observeAll().first()
      val scheduled = db.scheduledSmsDao().observeAll().first()
      val replyMeta = db.messageReplyMetaDao().observeAll().first()
      val smsSnapshot = if (includeSmsArchive) smsRepo.exportDeviceSmsSnapshot() else emptyList()
      val groupConvs = db.groupConversationDao().getAllOnce()
      val groupMembers = db.groupMemberDao().getAllOnce()
      val groupMsgs = db.groupMessageDao().getAllOnce()
      val groupMsgRecips = db.groupMessageRecipientDao().getAllOnce()
      val multiOps = db.multipleTextOperationDao().getAllOnce()
      val multiRecips = db.multipleTextRecipientDao().getAllOnce()

      val result =
        EncryptedBackupManager.exportEncryptedBackup(
          context = app,
          destUri = destUri,
          passphrase = passphrase,
          preferences = prefs,
          blockedNumbers = blocked,
          threadPrefs = threadPrefs,
          scheduledSms = scheduled,
          replyMeta = replyMeta,
          smsSnapshot = smsSnapshot,
          groupConversations = groupConvs,
          groupMembers = groupMembers,
          groupMessages = groupMsgs,
          groupMessageRecipients = groupMsgRecips,
          multipleTextOperations = multiOps,
          multipleTextRecipients = multiRecips,
        )
      result
        .onSuccess { bytes ->
          val kb = (bytes / 1024.0).coerceAtLeast(0.1)
          _uiNotice.value =
            String.format(
              java.util.Locale.US,
              "Encrypted backup saved (%.1f KB).",
              kb,
            )
        }
        .onFailure { e -> _uiNotice.value = e.message ?: "Backup export failed." }
    }
  }

  fun previewEncryptedBackup(
    srcUri: Uri,
    passphrase: String,
    onLoaded: (BackupPayload) -> Unit,
  ) {
    viewModelScope.launch {
      EncryptedBackupManager.importEncryptedBackup(app, srcUri, passphrase)
        .onSuccess { onLoaded(it) }
        .onFailure { e -> _uiNotice.value = e.message ?: "Could not decrypt backup." }
    }
  }

  fun applyRestoredBackup(payload: BackupPayload, restoreSmsIntoSystemDb: Boolean) {
    viewModelScope.launch {
      val current = preferences.value
      prefsRepo.applyRestoredSettings(payload.preferences.toUserPreferences(current))

      payload.blockedNumbers.forEach { b ->
        db.blockedNumberDao()
          .insert(
            BlockedNumberEntity(
              normalizedKey = b.normalizedKey,
              displayNumber = b.displayNumber,
              label = b.label,
              addedAt = b.addedAt,
            )
          )
      }
      payload.threadPreferences.forEach { t ->
        db.threadPreferenceDao()
          .upsert(
            ThreadPreferenceEntity(
              addressKey = t.addressKey,
              threadId = t.threadId,
              isPinned = t.isPinned,
              isMuted = t.isMuted,
              isArchived = t.isArchived,
              wallpaperId = t.wallpaperId,
              wallpaperDimAlpha = t.wallpaperDimAlpha,
              wallpaperFitMode = t.wallpaperFitMode,
            )
          )
      }
      payload.replyMetadata.forEach { r ->
        db.messageReplyMetaDao()
          .upsert(
            com.example.data.local.MessageReplyMetaEntity(
              messageKey = r.messageKey,
              threadId = r.threadId,
              replyToMessageId = r.replyToMessageId,
              replyToSender = r.replyToSender,
              replyToSnippet = r.replyToSnippet,
              isPdProtocolReply = r.isPdProtocolReply,
            )
          )
      }
      payload.groupConversations.forEach { g ->
        db.groupConversationDao()
          .upsert(
            GroupConversationEntity(
              groupId = g.groupId,
              name = g.name,
              avatarPath = null,
              deliveryMode = g.deliveryMode,
              preferredSubId = g.preferredSubId,
              isPinned = g.isPinned,
              isMuted = g.isMuted,
              wallpaperId = g.wallpaperId,
              customWallpaperPath = null,
              wallpaperDimAlpha = g.wallpaperDimAlpha,
              wallpaperFitMode = g.wallpaperFitMode,
              carrierThreadId = g.carrierThreadId,
              lastMessagePreview = g.lastMessagePreview,
              lastMessageTimestamp = g.lastMessageTimestamp,
              unreadCount = g.unreadCount,
              createdAt = g.createdAt,
              updatedAt = g.updatedAt,
            )
          )
      }
      if (payload.groupMembers.isNotEmpty()) {
        db.groupMemberDao().upsertAll(
          payload.groupMembers.map { m ->
            GroupMemberEntity(
              groupId = m.groupId,
              normalizedPhoneKey = m.normalizedPhoneKey,
              phoneNumber = m.phoneNumber,
              displayNameSnapshot = m.displayNameSnapshot,
              contactId = m.contactId,
              contactLookupKey = m.contactLookupKey,
              addedAt = m.addedAt,
            )
          }
        )
      }
      payload.groupMessages.forEach { gm ->
        db.groupMessageDao()
          .upsert(
            GroupMessageEntity(
              messageId = gm.messageId,
              groupId = gm.groupId,
              body = gm.body,
              deliveryMode = gm.deliveryMode,
              isOutgoing = gm.isOutgoing,
              senderAddress = gm.senderAddress,
              senderName = gm.senderName,
              timestamp = gm.timestamp,
              subscriptionId = gm.subscriptionId,
              simDisplayLabel = gm.simDisplayLabel,
              totalRecipients = gm.totalRecipients,
              overallStatus = gm.overallStatus,
              note = gm.note,
            )
          )
      }
      if (payload.groupMessageRecipients.isNotEmpty()) {
        db.groupMessageRecipientDao().upsertAll(
          payload.groupMessageRecipients.map { r ->
            GroupMessageRecipientEntity(
              messageId = r.messageId,
              groupId = r.groupId,
              normalizedPhoneKey = r.normalizedPhoneKey,
              recipientNumber = r.recipientNumber,
              recipientName = r.recipientName,
              trackingKey = r.trackingKey,
              status = r.status,
              errorDetail = r.errorDetail,
              deliveryTimestamp = r.deliveryTimestamp,
              retryCount = r.retryCount,
            )
          }
        )
      }
      payload.multipleTextOperations.forEach { op ->
        db.multipleTextOperationDao()
          .upsert(
            MultipleTextOperationEntity(
              operationId = op.operationId,
              body = op.body,
              subscriptionId = op.subscriptionId,
              simDisplayLabel = op.simDisplayLabel,
              requestDeliveryReport = op.requestDeliveryReport,
              createdAt = op.createdAt,
              totalRecipients = op.totalRecipients,
              isCancelled = op.isCancelled,
              isCompleted = op.isCompleted,
            )
          )
      }
      if (payload.multipleTextRecipients.isNotEmpty()) {
        db.multipleTextRecipientDao().upsertAll(
          payload.multipleTextRecipients.map { r ->
            MultipleTextRecipientEntity(
              operationId = r.operationId,
              normalizedPhoneKey = r.normalizedPhoneKey,
              recipientNumber = r.recipientNumber,
              recipientName = r.recipientName,
              trackingKey = r.trackingKey,
              status = r.status,
              errorDetail = r.errorDetail,
              deliveryTimestamp = r.deliveryTimestamp,
              retryCount = r.retryCount,
            )
          }
        )
      }
      var restoredSmsCount = 0
      if (restoreSmsIntoSystemDb && payload.smsSnapshot.isNotEmpty() && DefaultSmsHelper.isDefaultSmsApp(app)) {
        withContext(Dispatchers.IO) {
          payload.smsSnapshot.forEach { rec ->
            try {
              val values =
                ContentValues().apply {
                  put(Telephony.Sms.ADDRESS, rec.address)
                  put(Telephony.Sms.BODY, rec.body)
                  put(Telephony.Sms.DATE, rec.timestamp)
                  put(Telephony.Sms.TYPE, rec.type)
                  put(Telephony.Sms.READ, if (rec.read) 1 else 0)
                }
              app.contentResolver.insert(Telephony.Sms.CONTENT_URI, values)
              restoredSmsCount++
            } catch (_: Throwable) {}
          }
        }
        smsRepo.refreshFromProvider()
      }

      val groupNote =
        if (payload.groupConversations.isNotEmpty()) ", ${payload.groupConversations.size} groups"
        else ""
      _uiNotice.value =
        if (restoreSmsIntoSystemDb && !DefaultSmsHelper.isDefaultSmsApp(app)) {
          "App preferences, rules$groupNote restored. Set PD MESSAGES as Default SMS App to restore SMS messages into Android's SMS database."
        } else if (restoredSmsCount > 0) {
          "Restored preferences$groupNote and $restoredSmsCount SMS records."
        } else {
          "App preferences, theme, rules$groupNote restored."
        }
    }
  }

  fun refreshCallLog() {
    viewModelScope.launch { phoneRepo.refreshCallLog() }
  }

  fun deleteCallLogEntry(entryId: Long) {
    viewModelScope.launch {
      val (_, msg) = phoneRepo.deleteCallLogEntry(entryId)
      _uiNotice.value = msg
    }
  }

  fun clearCallLog() {
    viewModelScope.launch {
      val (_, msg) = phoneRepo.clearCallLog()
      _uiNotice.value = msg
    }
  }

  fun checkDuplicateContact(phoneNumber: String): ContactInfo? =
    phoneRepo.checkDuplicateContact(phoneNumber)

  fun saveNewContact(
    name: String,
    phoneNumber: String,
    phoneType: Int = android.provider.ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE,
    allowDuplicate: Boolean = false,
    onResult: (ContactWriteResult) -> Unit,
  ) {
    viewModelScope.launch {
      val res = phoneRepo.saveNewContact(name, phoneNumber, phoneType, allowDuplicate)
      if (res is ContactWriteResult.Saved) _uiNotice.value = res.message
      onResult(res)
    }
  }

  fun updateExistingContact(
    contactId: Long,
    newName: String,
    originalPhoneNumber: String,
    newPhoneNumber: String,
    phoneType: Int = android.provider.ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE,
    onResult: (ContactWriteResult) -> Unit,
  ) {
    viewModelScope.launch {
      val res =
        phoneRepo.updateExistingContact(
          contactId = contactId,
          newName = newName,
          originalPhoneNumber = originalPhoneNumber,
          newPhoneNumber = newPhoneNumber,
          phoneType = phoneType,
        )
      if (res is ContactWriteResult.Saved) _uiNotice.value = res.message
      onResult(res)
    }
  }

  override fun onCleared() {
    super.onCleared()
    simManager.stopListening()
    smsRepo.stopObserving()
    contactsRepo.stopObserving()
    phoneRepo.stopObserving()
  }
}
