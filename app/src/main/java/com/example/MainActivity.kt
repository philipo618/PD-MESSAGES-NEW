package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.audio.MessageTonePlayer
import com.example.data.local.GroupSendResult
import com.example.data.local.WallpaperRepository
import com.example.domain.AvatarTarget
import com.example.domain.ContactAvatarResolver
import com.example.domain.PhoneSectionTab
import com.example.telecom.CallDialerHelper
import com.example.telecom.CallDispatchResult
import com.example.telephony.ActiveChatTracker
import com.example.telephony.DefaultSmsHelper
import com.example.telephony.MmsHelper
import com.example.telephony.NotificationHelper
import com.example.telephony.PdDeepLinkParser
import com.example.telephony.PdLaunchTarget
import com.example.ui.components.ContactAvatarCustomizerSheet
import com.example.ui.components.EdgeLightingOverlay
import com.example.ui.navigation.PdRoute
import com.example.ui.screens.AboutScreen
import com.example.ui.screens.AppLockScreen
import com.example.ui.screens.AppLockSetupScreen
import com.example.ui.screens.BackupRestoreScreen
import com.example.ui.screens.BlockedNumbersScreen
import com.example.ui.screens.CallSettingsScreen
import com.example.ui.screens.ChatsScreen
import com.example.ui.screens.ContactsScreen
import com.example.ui.screens.ConversationScreen
import com.example.ui.screens.CreateGroupScreen
import com.example.ui.screens.CustomizationScreen
import com.example.ui.screens.GroupConversationScreen
import com.example.ui.screens.GroupInfoScreen
import com.example.ui.screens.HelpSupportScreen
import com.example.ui.screens.MainContainerScreen
import com.example.ui.screens.MultipleTextScreen
import com.example.ui.screens.NewMessageScreen
import com.example.ui.screens.NotificationSettingsScreen
import com.example.ui.screens.PhoneScreen
import com.example.ui.screens.ScheduledSmsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.ShareRecipientScreen
import com.example.ui.screens.SmsSettingsScreen
import com.example.ui.screens.AdminCenterScreen
import com.example.ui.screens.OfficialAnnouncementsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.theme.PhoneTypographySpec
import com.example.ui.theme.parseOptionalHexColor
import com.example.ui.screens.ThemesScreen
import com.example.ui.screens.UpdateScreen
import com.example.ui.theme.PdMessagesTheme
import com.example.ui.theme.PdThemeCatalog
import com.example.ui.viewmodel.MainViewModel

class MainActivity : FragmentActivity() {

  private var pendingLaunchTarget by mutableStateOf<PdLaunchTarget?>(null)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    extractDeepLink(intent)

    setContent {
      val vm: MainViewModel = viewModel()
      PdMessagesRoot(
        vm = vm,
        pendingLaunchTarget = pendingLaunchTarget,
        onConsumeLaunchTarget = { pendingLaunchTarget = null },
      )
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    extractDeepLink(intent)
  }

  private fun extractDeepLink(intent: Intent?) {
    val parsed = PdDeepLinkParser.parseIntent(intent, applicationContext) ?: return
    pendingLaunchTarget = parsed
  }
}

@Composable
private fun PdMessagesRoot(
  vm: MainViewModel,
  pendingLaunchTarget: PdLaunchTarget?,
  onConsumeLaunchTarget: () -> Unit,
) {
  val preferences by vm.preferences.collectAsStateWithLifecycle()
  val conversations by vm.conversations.collectAsStateWithLifecycle()
  val contacts by vm.contacts.collectAsStateWithLifecycle()
  val groupedContacts by vm.groupedContacts.collectAsStateWithLifecycle()
  val callLogEntries by vm.callLogEntries.collectAsStateWithLifecycle()
  val isLoadingCallLog by vm.isLoadingCallLog.collectAsStateWithLifecycle()
  val callLogError by vm.callLogError.collectAsStateWithLifecycle()
  val customAvatarsByIdentity by vm.customAvatarsByIdentity.collectAsStateWithLifecycle()
  val customAvatarsByPhone by vm.customAvatarsByPhone.collectAsStateWithLifecycle()
  val activeSims by vm.activeSims.collectAsStateWithLifecycle()
  val simEnvironmentState by vm.simEnvironmentState.collectAsStateWithLifecycle()
  val blockedNumbers by vm.blockedNumbers.collectAsStateWithLifecycle()
  val filteredMessages by vm.filteredMessages.collectAsStateWithLifecycle()
  val scheduledMessages by vm.scheduledMessages.collectAsStateWithLifecycle()
  val isDefaultSmsApp by vm.isDefaultSmsApp.collectAsStateWithLifecycle()
  val isDefaultDialer by vm.isDefaultDialer.collectAsStateWithLifecycle()
  val hasSmsPermissions by vm.hasSmsPermissions.collectAsStateWithLifecycle()
  val hasContactsPermission by vm.hasContactsPermission.collectAsStateWithLifecycle()
  val hasWriteContactsPermission by vm.hasWriteContactsPermission.collectAsStateWithLifecycle()
  val hasReadCallLogPermission by vm.hasReadCallLogPermission.collectAsStateWithLifecycle()
  val hasWriteCallLogPermission by vm.hasWriteCallLogPermission.collectAsStateWithLifecycle()
  val hasNotificationPermission by vm.hasNotificationPermission.collectAsStateWithLifecycle()
  val isAppUnlocked by vm.isAppUnlocked.collectAsStateWithLifecycle()
  val selectedCategory by vm.selectedCategory.collectAsStateWithLifecycle()
  val inboxSearchQuery by vm.inboxSearchQuery.collectAsStateWithLifecycle()
  val uiNotice by vm.uiNotice.collectAsStateWithLifecycle()
  val selectedSimOverride by vm.selectedSimOverride.collectAsStateWithLifecycle()
  val individualWallpaperCount by vm.individualWallpaperCount.collectAsStateWithLifecycle()
  val existingGroups by vm.groups.collectAsStateWithLifecycle()
  val multipleTextOperations by vm.multipleTextOperations.collectAsStateWithLifecycle()
  val preselectedGroupCandidates by vm.preselectedGroupCandidates.collectAsStateWithLifecycle()
  val preselectedMultipleTextCandidates by vm.preselectedMultipleTextCandidates.collectAsStateWithLifecycle()
  val updateState by vm.updateState.collectAsStateWithLifecycle()
  val officialAnnouncements by vm.officialAnnouncements.collectAsStateWithLifecycle()
  val officialUnreadCount by vm.officialUnreadCount.collectAsStateWithLifecycle()
  val officialSyncStatus by vm.officialSyncStatus.collectAsStateWithLifecycle()
  val adminSession by vm.adminSession.collectAsStateWithLifecycle()
  val officialAnnouncementReactions by vm.officialAnnouncementReactions.collectAsStateWithLifecycle()
  val officialFeedbackState by vm.officialFeedbackState.collectAsStateWithLifecycle()
  val adminFeedbackState by vm.adminFeedbackState.collectAsStateWithLifecycle()

  val ownPhoneNumbers =
    remember(activeSims) {
      activeSims.mapNotNull { it.phoneNumber.takeIf { num -> num.isNotBlank() } }.toSet()
    }

  var activeAvatarTarget by remember { mutableStateOf<AvatarTarget?>(null) }
  var pendingDialPermissionNumber by remember { mutableStateOf<String?>(null) }
  var pendingDialPreferredSubId by remember { mutableIntStateOf(-1) }
  var phoneDialNumber by rememberSaveable { mutableStateOf("") }
  var requestedMainTab by rememberSaveable { mutableStateOf<Int?>(null) }
  var requestedPhoneSection by rememberSaveable { mutableStateOf<PhoneSectionTab?>(null) }
  var edgeLightingTriggerKey by remember { mutableLongStateOf(0L) }
  var isPreviewEdgeLighting by remember { mutableStateOf(false) }

  val systemIsDark = isSystemInDarkTheme()
  val activeTheme =
    remember(preferences.themeAppearanceMode, preferences.themeId, systemIsDark) {
      PdThemeCatalog.resolveEffectiveTheme(
        appearanceMode = preferences.themeAppearanceMode,
        themeId = preferences.themeId,
        systemIsDark = systemIsDark,
      )
    }
  val phoneTypography =
    remember(
      preferences.phoneCustomFontEnabled,
      preferences.phoneFontStyle,
      preferences.phoneFontSizeSp,
      preferences.phoneFontWeight,
      preferences.phoneTextColorHex,
      preferences.phoneKeypadDigitColorHex,
      preferences.phoneSecondaryTextColorHex,
      preferences.phoneDialInputColorHex,
    ) {
      PhoneTypographySpec(
        customEnabled = preferences.phoneCustomFontEnabled,
        fontFamily = preferences.phoneFontStyle.fontFamily,
        fontSizeSp = preferences.phoneFontSizeSp,
        fontWeight = preferences.phoneFontWeight.fontWeight,
        textColorOverride = parseOptionalHexColor(preferences.phoneTextColorHex),
        keypadDigitColorOverride = parseOptionalHexColor(preferences.phoneKeypadDigitColorHex),
        secondaryTextColorOverride = parseOptionalHexColor(preferences.phoneSecondaryTextColorHex),
        dialInputColorOverride = parseOptionalHexColor(preferences.phoneDialInputColorHex),
      )
    }
  val navController = rememberNavController()
  val snackbarHostState = remember { SnackbarHostState() }
  val lifecycleOwner = LocalLifecycleOwner.current
  val context = LocalContext.current
  val latestPrefs by rememberUpdatedState(preferences)

  fun safePopBackStack() {
    val canPop =
      navController.previousBackStackEntry != null &&
        navController.currentBackStackEntry?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.STARTED) == true
    if (canPop) {
      navController.popBackStack()
    }
  }

  // Refresh permissions, SIMs, SMS state & foreground tracker on resume/pause
  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_RESUME -> {
          ActiveChatTracker.setAppForeground(true)
          vm.refreshEnvironmentState()
        }
        Lifecycle.Event.ON_PAUSE -> {
          ActiveChatTracker.setAppForeground(false)
          MessageTonePlayer.stopPlayback()
        }
        Lifecycle.Event.ON_STOP -> {
          ActiveChatTracker.setAppForeground(false)
          MessageTonePlayer.stopPlayback()
        }
        else -> {}
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      ActiveChatTracker.setAppForeground(false)
      MessageTonePlayer.stopPlayback()
      lifecycleOwner.lifecycle.removeObserver(observer)
    }
  }

  LaunchedEffect(Unit) {
    ActiveChatTracker.incomingEvents.collect { event ->
      val p = latestPrefs
      if (!event.isMuted) {
        val visibleInActiveChat =
          event.isActiveChat &&
            ActiveChatTracker.isConversationVisibleToUser(context, event.senderAddress)
        if (visibleInActiveChat && p.inChatIncomingSoundEnabled) {
          val resolvedToneId = event.effectiveToneId.ifBlank { p.inChatReceivedToneId }
          val resolvedCustomUri =
            if (event.effectiveToneId.isNotBlank()) event.effectiveCustomUri
            else p.inChatReceivedToneCustomUri
          MessageTonePlayer.playReceivedIfEnabled(
            context = context,
            enabled = true,
            toneId = resolvedToneId,
            customUri = resolvedCustomUri,
            eventKey = "${event.normalizedKey}|${event.timestamp}",
            onErrorFallback = { msg -> vm.showNotice(msg) },
          )
        }
        if (p.edgeLightingEnabled && ActiveChatTracker.isAppInForeground()) {
          isPreviewEdgeLighting = false
          edgeLightingTriggerKey = System.currentTimeMillis()
        }
      }
    }
  }

  LaunchedEffect(uiNotice) {
    val msg = uiNotice ?: return@LaunchedEffect
    snackbarHostState.showSnackbar(msg)
    vm.clearNotice()
  }

  val navBackStackEntry by navController.currentBackStackEntryAsState()
  val currentRoutePattern = navBackStackEntry?.destination?.route.orEmpty()

  // Deep link handler once unlocked and past splash (handles cold start + warm intents)
  LaunchedEffect(
    pendingLaunchTarget,
    isAppUnlocked,
    preferences.appLockEnabled,
    preferences.appLockPinHash,
    currentRoutePattern,
  ) {
    val target = pendingLaunchTarget ?: return@LaunchedEffect
    val locked =
      preferences.appLockEnabled &&
        preferences.appLockPinHash.isNotBlank() &&
        !isAppUnlocked
    if (locked) return@LaunchedEffect
    if (
      currentRoutePattern.isBlank() ||
        currentRoutePattern.contains("Splash") ||
        currentRoutePattern.contains("AppLockGate")
    ) {
      return@LaunchedEffect
    }
    when (target) {
      is PdLaunchTarget.OpenConversation -> {
        NotificationHelper.cancelConversationNotification(context, target.address)
        navController.navigate(
          PdRoute.Conversation(
            address = target.address,
            threadId = target.threadId,
            initialDraft = target.initialDraft,
          )
        ) {
          popUpTo<PdRoute.MainTabs> { inclusive = false }
        }
      }
      is PdLaunchTarget.OpenNewMessage -> {
        navController.navigate(PdRoute.NewMessage(initialDraft = target.initialDraft)) {
          popUpTo<PdRoute.MainTabs> { inclusive = false }
        }
      }
      is PdLaunchTarget.OpenShareTarget -> {
        navController.navigate(
          PdRoute.ShareTarget(
            initialDraft = target.payload.formattedDraft,
            previewTitle = target.payload.previewTitle,
            previewSubtitle = target.payload.previewSubtitle,
            notice = target.payload.errorNotice.orEmpty(),
          )
        ) {
          popUpTo<PdRoute.MainTabs> { inclusive = false }
        }
      }
      is PdLaunchTarget.OpenDialNumber -> {
        phoneDialNumber = CallDialerHelper.sanitizeDialNumber(target.phoneNumber)
        requestedPhoneSection = PhoneSectionTab.KEYPAD
        requestedMainTab = 2
        if (!currentRoutePattern.contains("MainTabs")) {
          navController.popBackStack<PdRoute.MainTabs>(inclusive = false)
        }
      }
      PdLaunchTarget.OpenDialpad -> {
        requestedPhoneSection = PhoneSectionTab.KEYPAD
        requestedMainTab = 2
        if (!currentRoutePattern.contains("MainTabs")) {
          navController.popBackStack<PdRoute.MainTabs>(inclusive = false)
        }
      }
      PdLaunchTarget.OpenApplicationUpdate -> {
        vm.clearAppUpdateNotification()
        navController.navigate(PdRoute.ApplicationUpdate) {
          popUpTo<PdRoute.MainTabs> { inclusive = false }
        }
      }
      PdLaunchTarget.OpenOfficialAnnouncements -> {
        NotificationHelper.cancelOfficialAnnouncementNotification(context)
        navController.navigate(PdRoute.OfficialAnnouncements) {
          popUpTo<PdRoute.MainTabs> { inclusive = false }
        }
      }
    }
    onConsumeLaunchTarget()
  }

  val smsPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
      vm.refreshEnvironmentState()
    }

  val contactsPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      vm.refreshEnvironmentState()
      if (!granted) {
        vm.showNotice("Contacts permission denied. You can still enter phone numbers manually.")
      }
    }

  val writeContactsPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      vm.refreshEnvironmentState()
      if (!granted) {
        vm.showNotice("Contacts write permission denied. You can use the System Contacts editor instead.")
      }
    }

  val readCallLogPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      vm.refreshEnvironmentState()
      if (!granted) {
        vm.showNotice("Call Log permission denied. Recents will stay hidden until allowed.")
      }
    }

  val writeCallLogPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      vm.refreshEnvironmentState()
      if (!granted) {
        vm.showNotice("Call Log modification permission denied.")
      }
    }

  val notificationPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
      vm.refreshEnvironmentState()
    }

  val defaultSmsLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
      vm.refreshEnvironmentState()
    }

  val defaultDialerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
      vm.refreshEnvironmentState()
    }

  val dialCallPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      val num = pendingDialPermissionNumber
      val subId = pendingDialPreferredSubId
      pendingDialPermissionNumber = null
      pendingDialPreferredSubId = -1
      if (!num.isNullOrBlank()) {
        if (granted) {
          when (
            val res =
              CallDialerHelper.placeCall(
                context = context,
                rawNumber = num,
                preferredSubId = subId.takeIf { it > 0 } ?: selectedSimOverride ?: preferences.defaultSubscriptionId,
                allowPermissionPrompt = false,
              )
          ) {
            is CallDispatchResult.OpenedDialerFallback -> vm.showNotice(res.reason)
            is CallDispatchResult.Failed -> vm.showNotice(res.reason)
            else -> {}
          }
        } else {
          vm.showNotice("Call permission denied.")
        }
      }
      vm.refreshEnvironmentState()
    }

  fun dispatchPhoneCall(rawNumber: String, preferredSubId: Int = -1) {
    val effectiveSub = preferredSubId.takeIf { it > 0 } ?: selectedSimOverride ?: preferences.defaultSubscriptionId
    when (
      val res =
        CallDialerHelper.placeCall(
          context = context,
          rawNumber = rawNumber,
          preferredSubId = effectiveSub,
          allowPermissionPrompt = true,
        )
    ) {
      is CallDispatchResult.NeedsCallPermission -> {
        pendingDialPermissionNumber = rawNumber
        pendingDialPreferredSubId = effectiveSub
        dialCallPermissionLauncher.launch(Manifest.permission.CALL_PHONE)
      }
      is CallDispatchResult.OpenedDialerFallback -> vm.showNotice(res.reason)
      is CallDispatchResult.Failed -> vm.showNotice(res.reason)
      is CallDispatchResult.PlacedViaTelecom -> {}
    }
  }

  fun requestSmsPermissions() {
    val perms =
      buildList {
        add(Manifest.permission.READ_SMS)
        add(Manifest.permission.SEND_SMS)
        add(Manifest.permission.RECEIVE_SMS)
        add(Manifest.permission.READ_PHONE_STATE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
          add(Manifest.permission.READ_PHONE_NUMBERS)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          add(Manifest.permission.POST_NOTIFICATIONS)
        }
      }
    smsPermissionLauncher.launch(perms.toTypedArray())
  }

  fun requestDefaultSmsRole() {
    runCatching {
      defaultSmsLauncher.launch(DefaultSmsHelper.createDefaultSmsIntent(context))
    }.onFailure {
      vm.showNotice("Could not launch Default SMS App selector on this device.")
    }
  }

  fun requestDefaultDialerRole() {
    val intent = CallDialerHelper.createRequestDialerRoleIntent(context)
    if (intent == null) {
      vm.showNotice("Default Phone App role request is not available on this device.")
      return
    }
    runCatching {
      defaultDialerLauncher.launch(intent)
    }.onFailure {
      vm.showNotice("Could not launch Default Phone App selector.")
    }
  }

  PdMessagesTheme(
    pdTheme = activeTheme,
    fontStyle = preferences.fontStyle,
    fontWeightOption = preferences.fontWeight,
    fontSizeSp = preferences.fontSizeSp,
    defaultAvatarStyle = preferences.defaultAvatarStyle,
    phoneTypography = phoneTypography,
    themeAnimationsEnabled = preferences.themeAnimationsEnabled,
  ) {
    Scaffold(
      snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
      containerColor = activeTheme.background,
      contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { innerPadding ->
      Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
        NavHost(
          navController = navController,
          startDestination = PdRoute.Splash,
        ) {
          composable<PdRoute.Splash> {
            SplashScreen(
              onSplashFinished = {
                val dest: PdRoute =
                  if (preferences.appLockEnabled && !isAppUnlocked && preferences.appLockPinHash.isNotBlank()) {
                    PdRoute.AppLockGate
                  } else {
                    PdRoute.MainTabs(0)
                  }
                navController.navigate(dest) {
                  popUpTo(PdRoute.Splash) { inclusive = true }
                }
              }
            )
          }

          composable<PdRoute.AppLockGate> {
            AppLockScreen(
              useBiometrics = preferences.appLockUseBiometrics,
              onVerifyPin = { pin -> vm.verifyPinAndUnlock(pin) },
              onBiometricUnlocked = {
                vm.unlockApp()
                navController.navigate(PdRoute.MainTabs(0)) {
                  popUpTo(PdRoute.AppLockGate) { inclusive = true }
                }
              },
            )
          }

          composable<PdRoute.MainTabs> { entry ->
            val args = entry.toRoute<PdRoute.MainTabs>()
            MainContainerScreen(
              initialTab = args.initialTab,
              requestedTab = requestedMainTab,
              onConsumeRequestedTab = { requestedMainTab = null },
              chatsContent = { onSwitchTab ->
                ChatsScreen(
                  conversations = conversations,
                  selectedCategory = selectedCategory,
                  searchQuery = inboxSearchQuery,
                  hasSmsPermissions = hasSmsPermissions,
                  isDefaultSmsApp = isDefaultSmsApp,
                  customAvatarsByIdentity = customAvatarsByIdentity,
                  customAvatarsByPhone = customAvatarsByPhone,
                  onSelectCategory = vm::setCategory,
                  onSearchQueryChange = vm::setInboxSearchQuery,
                  onRequestSmsPermissions = ::requestSmsPermissions,
                  onRequestDefaultSms = ::requestDefaultSmsRole,
                  onOpenConversation = { convo ->
                    if (!convo.groupId.isNullOrBlank()) {
                      vm.markGroupRead(convo.groupId)
                      navController.navigate(PdRoute.GroupConversation(groupId = convo.groupId))
                    } else {
                      vm.markConversationRead(convo.address, convo.threadId, read = true)
                      navController.navigate(
                        PdRoute.Conversation(address = convo.address, threadId = convo.threadId)
                      )
                    }
                  },
                  onCustomizeAvatar = { target -> activeAvatarTarget = target },
                  onNewMessage = { navController.navigate(PdRoute.NewMessage()) },
                  onTogglePin = { convo ->
                    if (!convo.groupId.isNullOrBlank()) vm.toggleGroupPin(convo.groupId)
                    else vm.togglePin(convo.address, convo.threadId)
                  },
                  onToggleMute = { convo ->
                    if (!convo.groupId.isNullOrBlank()) vm.toggleGroupMute(convo.groupId)
                    else vm.toggleMute(convo.address, convo.threadId)
                  },
                  onMarkReadUnread = { convo, read ->
                    if (!convo.groupId.isNullOrBlank()) {
                      if (read) vm.markGroupRead(convo.groupId)
                    } else {
                      vm.markConversationRead(convo.address, convo.threadId, read = read)
                    }
                  },
                  onBlockNumber = { vm.blockNumber(it.address, it.displayName) },
                  onDeleteConversation = { convo ->
                    if (!convo.groupId.isNullOrBlank()) vm.deleteGroup(convo.groupId)
                    else vm.deleteConversation(convo.address, convo.threadId)
                  },
                  onDeleteConversations = vm::deleteConversations,
                  onPinConversations = vm::setPinForConversations,
                  onMuteConversations = vm::setMuteForConversations,
                  onMarkConversationsReadUnread = vm::markConversationsReadUnread,
                  onOpenScheduledSms = { navController.navigate(PdRoute.ScheduledSms) },
                  onOpenBlockedNumbers = { navController.navigate(PdRoute.BlockedNumbers) },
                  onOpenSettings = { onSwitchTab(3) },
                  onCreateGroup = {
                    vm.clearPreselectedGroupCandidates()
                    navController.navigate(PdRoute.CreateGroup)
                  },
                  onOpenMultipleText = {
                    vm.clearPreselectedMultipleTextCandidates()
                    navController.navigate(PdRoute.MultipleText)
                  },
                  onOpenGroupInfo = { groupId ->
                    navController.navigate(PdRoute.GroupInfo(groupId = groupId))
                  },
                  showUpdateBadge = updateState.showPulseIndicator,
                  onOpenUpdate = {
                    vm.clearAppUpdateNotification()
                    vm.checkForUpdates(manual = true)
                    navController.navigate(PdRoute.ApplicationUpdate)
                  },
                  onOpenContacts = { onSwitchTab(1) },
                  onOpenThemes = { navController.navigate(PdRoute.Themes) },
                  onOpenCallSettings = { navController.navigate(PdRoute.CallSettings) },
                  onOpenSmsSettings = { navController.navigate(PdRoute.SmsSettings) },
                  onOpenDialpad = {
                    requestedPhoneSection = PhoneSectionTab.KEYPAD
                    onSwitchTab(2)
                  },
                  officialUnreadCount = officialUnreadCount,
                  officialLatestTitle = officialAnnouncements.firstOrNull()?.title.orEmpty(),
                  officialHasMessages = officialAnnouncements.isNotEmpty(),
                  officialLatestTimestamp = officialAnnouncements.firstOrNull()?.publishedAt ?: 0L,
                  officialChannelDisplayName = preferences.officialChannelDisplayName,
                  officialChannelAvatarUrl = preferences.officialChannelAvatarUrl,
                  onOpenOfficialAnnouncements = {
                    NotificationHelper.cancelOfficialAnnouncementNotification(context)
                    navController.navigate(PdRoute.OfficialAnnouncements)
                  },
                  onDeleteOfficialConversation = vm::clearAllOfficialAnnouncementsLocally,
                )
              },
              contactsContent = {
                ContactsScreen(
                  contacts = contacts,
                  hasContactsPermission = hasContactsPermission,
                  customAvatarsByIdentity = customAvatarsByIdentity,
                  customAvatarsByPhone = customAvatarsByPhone,
                  existingGroups = existingGroups,
                  onRequestContactsPermission = {
                    contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                  },
                  onSelectContact = { contact ->
                    navController.navigate(
                      PdRoute.Conversation(address = contact.phoneNumber, threadId = -1L)
                    )
                  },
                  onCustomizeAvatar = { target -> activeAvatarTarget = target },
                  onManualNumber = { navController.navigate(PdRoute.NewMessage()) },
                  onCreateGroupFromContacts = { candidates ->
                    vm.setPreselectedGroupCandidates(candidates)
                    navController.navigate(PdRoute.CreateGroup)
                  },
                  onAddToExistingGroup = { groupId, candidates ->
                    vm.addMembersToGroup(groupId, candidates) {
                      navController.navigate(PdRoute.GroupConversation(groupId = groupId))
                    }
                  },
                  onMultipleTextFromContacts = { candidates ->
                    vm.setPreselectedMultipleTextCandidates(candidates)
                    navController.navigate(PdRoute.MultipleText)
                  },
                  onShowNotice = vm::showNotice,
                )
              },
              phoneContent = {
                PhoneScreen(
                  dialNumber = phoneDialNumber,
                  onDialNumberChange = { phoneDialNumber = it },
                  requestedSection = requestedPhoneSection,
                  onConsumeRequestedSection = { requestedPhoneSection = null },
                  contacts = contacts,
                  groupedContacts = groupedContacts,
                  callLogEntries = callLogEntries,
                  isLoadingCallLog = isLoadingCallLog,
                  callLogError = callLogError,
                  hasContactsPermission = hasContactsPermission,
                  hasWriteContactsPermission = hasWriteContactsPermission,
                  hasReadCallLogPermission = hasReadCallLogPermission,
                  hasWriteCallLogPermission = hasWriteCallLogPermission,
                  isDefaultDialer = isDefaultDialer,
                  activeSims = activeSims,
                  simEnvironmentState = simEnvironmentState,
                  selectedSubId = selectedSimOverride ?: preferences.defaultSubscriptionId,
                  customAvatarsByIdentity = customAvatarsByIdentity,
                  customAvatarsByPhone = customAvatarsByPhone,
                  onSelectSim = vm::setSelectedSimOverride,
                  onCallNumber = ::dispatchPhoneCall,
                  onSendSms = { number ->
                    navController.navigate(PdRoute.Conversation(address = number, threadId = -1L))
                  },
                  onRequestContactsPermission = {
                    contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                  },
                  onRequestWriteContactsPermission = {
                    writeContactsPermissionLauncher.launch(Manifest.permission.WRITE_CONTACTS)
                  },
                  onRequestReadCallLogPermission = {
                    readCallLogPermissionLauncher.launch(Manifest.permission.READ_CALL_LOG)
                  },
                  onRequestWriteCallLogPermission = {
                    writeCallLogPermissionLauncher.launch(Manifest.permission.WRITE_CALL_LOG)
                  },
                  onRequestDefaultDialer = ::requestDefaultDialerRole,
                  onRefreshCallLog = vm::refreshCallLog,
                  onDeleteCallLogEntry = vm::deleteCallLogEntry,
                  onClearCallLog = vm::clearCallLog,
                  onCheckDuplicateContact = vm::checkDuplicateContact,
                  onSaveNewContact = vm::saveNewContact,
                  onUpdateExistingContact = vm::updateExistingContact,
                  onBlockNumber = vm::blockNumber,
                  onOpenCallSettings = { navController.navigate(PdRoute.CallSettings) },
                  onShowNotice = vm::showNotice,
                )
              },
              settingsContent = {
                val installedVersionName =
                  remember(context) {
                    runCatching {
                      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        context.packageManager.getPackageInfo(
                          context.packageName,
                          PackageManager.PackageInfoFlags.of(0L),
                        )
                      } else {
                        @Suppress("DEPRECATION")
                        context.packageManager.getPackageInfo(context.packageName, 0)
                      }.versionName
                    }.getOrNull()?.takeIf { it.isNotBlank() } ?: BuildConfig.VERSION_NAME
                  }
                SettingsScreen(
                  isDefaultSmsApp = isDefaultSmsApp,
                  activeSims = activeSims,
                  appLockEnabled = preferences.appLockEnabled,
                  activeThemeName = activeTheme.name,
                  appVersionName = installedVersionName,
                  hasUpdateAvailable = updateState.availableRelease != null,
                  latestUpdateVersion = updateState.availableRelease?.versionDisplay,
                  onOpenAppLockSetup = { navController.navigate(PdRoute.AppLockSetup) },
                  onOpenThemes = { navController.navigate(PdRoute.Themes) },
                  onOpenCustomization = { navController.navigate(PdRoute.Customization) },
                  onOpenNotifications = { navController.navigate(PdRoute.NotificationSettings) },
                  onOpenCallSettings = { navController.navigate(PdRoute.CallSettings) },
                  onOpenSmsSettings = { navController.navigate(PdRoute.SmsSettings) },
                  onOpenBackupRestore = { navController.navigate(PdRoute.BackupRestore) },
                  onOpenBlockedNumbers = { navController.navigate(PdRoute.BlockedNumbers) },
                  onOpenScheduledSms = { navController.navigate(PdRoute.ScheduledSms) },
                  onOpenUpdates = {
                    vm.clearAppUpdateNotification()
                    vm.checkForUpdates(manual = true)
                    navController.navigate(PdRoute.ApplicationUpdate)
                  },
                  onOpenAbout = { navController.navigate(PdRoute.About) },
                  onOpenHelp = { navController.navigate(PdRoute.HelpSupport) },
                  onOpenOfficialFeedback = {
                    vm.refreshOfficialFeedback()
                    navController.navigate(PdRoute.OfficialAnnouncements)
                  },
                  onOpenAdminCenter = { navController.navigate(PdRoute.AdminCenter) },
                )
              },
            )
          }

          composable<PdRoute.NewMessage> { entry ->
            val args = entry.toRoute<PdRoute.NewMessage>()
            NewMessageScreen(
              contacts = contacts,
              activeSims = activeSims,
              defaultSubId = preferences.defaultSubscriptionId,
              hasContactsPermission = hasContactsPermission,
              initialDraft = args.initialDraft,
              customAvatarsByIdentity = customAvatarsByIdentity,
              customAvatarsByPhone = customAvatarsByPhone,
              onBack = { safePopBackStack() },
              onRequestContactsPermission = {
                contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
              },
              onStartConversation = { address, chosenSubId ->
                if (chosenSubId > 0) vm.setSelectedSimOverride(chosenSubId)
                navController.navigate(
                  PdRoute.Conversation(
                    address = address,
                    threadId = -1L,
                    initialDraft = args.initialDraft,
                  )
                ) {
                  popUpTo<PdRoute.NewMessage> { inclusive = true }
                }
              },
              onCreateGroup = {
                vm.clearPreselectedGroupCandidates()
                navController.navigate(PdRoute.CreateGroup)
              },
              onOpenMultipleText = {
                vm.clearPreselectedMultipleTextCandidates()
                navController.navigate(PdRoute.MultipleText)
              },
              onOpenScheduledSms = { navController.navigate(PdRoute.ScheduledSms) },
            )
          }

          composable<PdRoute.ShareTarget> { entry ->
            val args = entry.toRoute<PdRoute.ShareTarget>()
            ShareRecipientScreen(
              initialDraft = args.initialDraft,
              previewTitle = args.previewTitle,
              previewSubtitle = args.previewSubtitle,
              notice = args.notice,
              conversations = conversations,
              contacts = contacts,
              activeSims = activeSims,
              selectedSubId = selectedSimOverride ?: preferences.defaultSubscriptionId,
              customAvatarsByIdentity = customAvatarsByIdentity,
              customAvatarsByPhone = customAvatarsByPhone,
              onBack = { safePopBackStack() },
              onSelectSim = vm::setSelectedSimOverride,
              onOpenChatWithDraft = { target, draft ->
                if (!target.groupId.isNullOrBlank()) {
                  navController.navigate(PdRoute.GroupConversation(groupId = target.groupId)) {
                    popUpTo<PdRoute.ShareTarget> { inclusive = true }
                  }
                } else {
                  navController.navigate(
                    PdRoute.Conversation(
                      address = target.address,
                      threadId = target.threadId,
                      initialDraft = draft,
                    )
                  ) {
                    popUpTo<PdRoute.ShareTarget> { inclusive = true }
                  }
                }
              },
              onConfirmAndSend = { target, draft ->
                if (!hasSmsPermissions) {
                  requestSmsPermissions()
                  vm.showNotice("Please grant SMS permission before sending shared content.")
                } else {
                  vm.sendSharedSms(target, draft) { accepted, addr, grpId ->
                    if (accepted) {
                      if (!grpId.isNullOrBlank()) {
                        navController.navigate(PdRoute.GroupConversation(groupId = grpId)) {
                          popUpTo<PdRoute.ShareTarget> { inclusive = true }
                        }
                      } else if (!addr.isNullOrBlank()) {
                        navController.navigate(PdRoute.Conversation(address = addr, threadId = target.threadId)) {
                          popUpTo<PdRoute.ShareTarget> { inclusive = true }
                        }
                      } else {
                        navController.popBackStack()
                      }
                    }
                  }
                }
              },
            )
          }

          composable<PdRoute.CreateGroup> {
            CreateGroupScreen(
              contacts = contacts,
              activeSims = activeSims,
              defaultSubId = selectedSimOverride ?: preferences.defaultSubscriptionId,
              preselectedCandidates = preselectedGroupCandidates,
              ownPhoneNumbers = ownPhoneNumbers,
              onInspectMmsCapability = vm::inspectCarrierMmsCapability,
              onBack = {
                vm.clearPreselectedGroupCandidates()
                navController.popBackStack()
              },
              onCreateGroup = { name, members, mode, avatarUri ->
                vm.createGroup(
                  name = name,
                  members = members,
                  deliveryMode = mode,
                  avatarSourceUri = avatarUri,
                ) { groupId ->
                  vm.clearPreselectedGroupCandidates()
                  navController.navigate(PdRoute.GroupConversation(groupId = groupId)) {
                    popUpTo(PdRoute.CreateGroup) { inclusive = true }
                  }
                }
              },
              onShowNotice = vm::showNotice,
            )
          }

          composable<PdRoute.GroupConversation> { entry ->
            val args = entry.toRoute<PdRoute.GroupConversation>()
            val group by
              remember(args.groupId) { vm.observeGroup(args.groupId) }
                .collectAsStateWithLifecycle(initialValue = null)
            val members by
              remember(args.groupId) { vm.observeGroupMembers(args.groupId) }
                .collectAsStateWithLifecycle(initialValue = emptyList())
            val groupMessages by
              remember(args.groupId) { vm.observeGroupMessages(args.groupId) }
                .collectAsStateWithLifecycle(initialValue = emptyList())
            val recipientStatuses by
              remember(args.groupId) { vm.observeGroupMessageRecipients(args.groupId) }
                .collectAsStateWithLifecycle(initialValue = emptyList())
            val groupReactions by
              remember(args.groupId) { vm.observeGroupReactions(args.groupId) }
                .collectAsStateWithLifecycle(initialValue = emptyMap())
            val resolvedWallpaper =
              remember(preferences, group) { vm.resolveGroupWallpaper(group) }

            LaunchedEffect(args.groupId) { vm.markGroupRead(args.groupId) }

            GroupConversationScreen(
              group = group,
              members = members,
              messages = groupMessages,
              recipientStatuses = recipientStatuses,
              groupReactions = groupReactions,
              preferences = preferences,
              resolvedWallpaper = resolvedWallpaper,
              activeSims = activeSims,
              selectedSubId = selectedSimOverride ?: preferences.defaultSubscriptionId,
              onInspectMmsCapability = vm::inspectCarrierMmsCapability,
              onBack = { safePopBackStack() },
              onOpenGroupInfo = { navController.navigate(PdRoute.GroupInfo(groupId = args.groupId)) },
              onSelectSim = vm::setSelectedSimOverride,
              onSwitchDeliveryMode = { mode -> vm.updateGroupDeliveryMode(args.groupId, mode) },
              onSendGroupSms = { body, onDone ->
                if (!hasSmsPermissions) {
                  requestSmsPermissions()
                  vm.showNotice("Please grant SMS permission to send group SMS.")
                  onDone(false)
                } else {
                  vm.sendGroupSms(args.groupId, body) { result ->
                    onDone(result is GroupSendResult.Started)
                  }
                }
              },
              onLaunchGroupMms = { body, attachmentUri, mimeType, recipientNumbers ->
                vm.recordGroupMmsHandoff(args.groupId, body, attachmentUri, mimeType) { res ->
                  when (res) {
                    is GroupSendResult.Started -> {
                      val intent =
                        MmsHelper.buildGroupMmsHandoffIntent(
                          recipients = recipientNumbers,
                          body = body,
                          attachmentUri = attachmentUri,
                          attachmentMimeType = mimeType,
                        )
                      runCatching {
                        context.startActivity(Intent.createChooser(intent, "Send Group MMS"))
                      }.onFailure {
                        vm.showNotice("No MMS handler available on this device.")
                      }
                    }
                    is GroupSendResult.CarrierMmsBlocked -> vm.showNotice(res.reason)
                    is GroupSendResult.Error -> vm.showNotice(res.reason)
                  }
                }
              },
              onRetryFailed = { msgId ->
                if (!hasSmsPermissions) {
                  requestSmsPermissions()
                  vm.showNotice("Please grant SMS permission to retry.")
                } else {
                  vm.retryFailedGroupMessage(msgId)
                }
              },
              onCancelQueued = vm::cancelGroupMessage,
              onReactToGroupMessage = { msg, emoji ->
                vm.toggleOrSetGroupMessageReaction(args.groupId, msg, emoji)
              },
              onSetGroupBuiltInWallpaper = { wpId, dim, fit ->
                vm.setGroupBuiltInWallpaper(args.groupId, wpId, dim, fit)
              },
              onSaveGroupCroppedWallpaper = { uri, scale, ox, oy, dim, fit ->
                vm.saveGroupCroppedWallpaper(args.groupId, uri, scale, ox, oy, dim, fit)
              },
              onUpdateGroupWallpaperDimAndFit = { dim, fit ->
                vm.updateGroupWallpaperDimAndFit(args.groupId, dim, fit)
              },
              onResetGroupWallpaper = { vm.resetGroupWallpaper(args.groupId) },
              onDeleteGroup = { vm.deleteGroup(args.groupId) },
              onShowNotice = vm::showNotice,
            )
          }

          composable<PdRoute.GroupInfo> { entry ->
            val args = entry.toRoute<PdRoute.GroupInfo>()
            val group by
              remember(args.groupId) { vm.observeGroup(args.groupId) }
                .collectAsStateWithLifecycle(initialValue = null)
            val members by
              remember(args.groupId) { vm.observeGroupMembers(args.groupId) }
                .collectAsStateWithLifecycle(initialValue = emptyList())

            GroupInfoScreen(
              group = group,
              members = members,
              contacts = contacts,
              activeSims = activeSims,
              selectedSubId = selectedSimOverride ?: preferences.defaultSubscriptionId,
              onInspectMmsCapability = vm::inspectCarrierMmsCapability,
              onBack = { safePopBackStack() },
              onRenameGroup = { newName -> vm.renameGroup(args.groupId, newName) },
              onUpdateAvatar = { uri -> vm.updateGroupAvatar(args.groupId, uri) },
              onClearAvatar = { vm.clearGroupAvatar(args.groupId) },
              onSwitchDeliveryMode = { mode -> vm.updateGroupDeliveryMode(args.groupId, mode) },
              onAddMembers = { candidates -> vm.addMembersToGroup(args.groupId, candidates) },
              onRemoveMember = { key -> vm.removeMemberFromGroup(args.groupId, key) },
              onDeleteGroup = {
                vm.deleteGroup(args.groupId)
                navController.popBackStack(PdRoute.MainTabs(0), inclusive = false)
              },
            )
          }

          composable<PdRoute.MultipleText> {
            MultipleTextScreen(
              contacts = contacts,
              activeSims = activeSims,
              selectedSubId = selectedSimOverride ?: preferences.defaultSubscriptionId,
              preselectedCandidates = preselectedMultipleTextCandidates,
              ownPhoneNumbers = ownPhoneNumbers,
              operations = multipleTextOperations,
              observeOperationRecipients = vm::observeMultipleTextRecipients,
              onBack = {
                vm.clearPreselectedMultipleTextCandidates()
                navController.popBackStack()
              },
              onSelectSim = vm::setSelectedSimOverride,
              onStartSend = { candidates, body, onResult ->
                if (!hasSmsPermissions) {
                  requestSmsPermissions()
                  vm.showNotice("Please grant SMS permission to send Multiple Text.")
                  onResult(com.example.data.local.MultipleTextStartResult.Rejected("SMS permission required."))
                } else {
                  vm.startMultipleTextSend(candidates, body, onResult)
                }
              },
              onCancelOperation = vm::cancelMultipleText,
              onRetryFailed = { opId ->
                if (!hasSmsPermissions) {
                  requestSmsPermissions()
                  vm.showNotice("Please grant SMS permission to retry.")
                } else {
                  vm.retryFailedMultipleText(opId)
                }
              },
              onDeleteOperation = vm::deleteMultipleTextOperation,
              onShowNotice = vm::showNotice,
            )
          }

          composable<PdRoute.Conversation> { entry ->
            val args = entry.toRoute<PdRoute.Conversation>()
            val messages by
              remember(args.address) { vm.observeMessages(args.address) }
                .collectAsStateWithLifecycle(initialValue = emptyList())
            val matchedContact =
              remember(args.address, contacts) { vm.findContactForAddress(args.address) }
            val contactName = matchedContact?.name
            val contactPhoto = matchedContact?.photoUri
            val isSaved = matchedContact != null
            val contactId = matchedContact?.contactId ?: -1L
            val contactLookupKey = matchedContact?.lookupKey.orEmpty()
            val identityKey =
              remember(contactId, contactLookupKey, args.address) {
                ContactAvatarResolver.buildIdentityKey(contactId, contactLookupKey, args.address)
              }
            val customAvatarRecord =
              remember(customAvatarsByIdentity, customAvatarsByPhone, identityKey, args.address) {
                ContactAvatarResolver.findMatchingRecord(
                  records = customAvatarsByIdentity,
                  recordsByPhone = customAvatarsByPhone,
                  identityKey = identityKey,
                  address = args.address,
                )
              }

            val threadPref by
              remember(args.address) { vm.observeThreadPreference(args.address) }
                .collectAsStateWithLifecycle(initialValue = null)
            val resolvedWallpaper =
              remember(preferences, threadPref) {
                WallpaperRepository.resolveEffectiveWallpaper(preferences, threadPref)
              }

            LaunchedEffect(args.address) {
              vm.markConversationRead(args.address, args.threadId, read = true)
            }

            ConversationScreen(
              address = args.address,
              initialDraft = args.initialDraft,
              contactName = contactName,
              contactPhotoUri = contactPhoto,
              isSavedContact = isSaved,
              contactId = contactId,
              contactLookupKey = contactLookupKey,
              customAvatarRecord = customAvatarRecord,
              messages = messages,
              preferences = preferences,
              resolvedWallpaper = resolvedWallpaper,
              customNotificationSoundUri = threadPref?.customNotificationSoundUri,
              customNotificationSoundLabel = threadPref?.customNotificationSoundLabel,
              customInChatSoundUri = threadPref?.customInChatSoundUri,
              customInChatSoundLabel = threadPref?.customInChatSoundLabel,
              activeSims = activeSims,
              simEnvironmentState = simEnvironmentState,
              selectedSubId = selectedSimOverride ?: preferences.defaultSubscriptionId,
              isDefaultSmsApp = isDefaultSmsApp,
              hasSmsPermissions = hasSmsPermissions,
              contacts = contacts,
              hasContactsPermission = hasContactsPermission,
              onRequestContactsPermission = {
                contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
              },
              onBack = { safePopBackStack() },
              onSendMessage = { body, replyTarget, onSent ->
                if (!hasSmsPermissions) {
                  requestSmsPermissions()
                  vm.showNotice("Please grant SMS permission to send messages.")
                  onSent(false)
                } else {
                  vm.sendMessage(args.address, body, replyTarget, onSent)
                }
              },
              onSelectSim = vm::setSelectedSimOverride,
              onDeleteMessage = vm::deleteMessage,
              onDeleteMessages = vm::deleteMessages,
              onBlockContact = {
                vm.blockNumber(args.address, contactName ?: args.address)
                safePopBackStack()
              },
              onOpenScheduleForContact = { navController.navigate(PdRoute.ScheduledSms) },
              onCustomizeAvatar = { target -> activeAvatarTarget = target },
              onSetChatBuiltInWallpaper = { wpId, dim, fit ->
                vm.setConversationBuiltInWallpaper(args.address, args.threadId, wpId, dim, fit)
              },
              onSaveChatCroppedWallpaper = { uri, scale, ox, oy, dim, fit ->
                vm.saveConversationCroppedWallpaper(
                  address = args.address,
                  threadId = args.threadId,
                  sourceUri = uri,
                  scale = scale,
                  offsetXFraction = ox,
                  offsetYFraction = oy,
                  dimAlpha = dim,
                  fitMode = fit,
                )
              },
              onUpdateChatWallpaperDimAndFit = { dim, fit ->
                vm.updateConversationWallpaperDimAndFit(args.address, dim, fit)
              },
              onResetChatWallpaper = { vm.resetConversationWallpaper(args.address) },
              onUpdateNotificationSound = { soundUri, soundLabel ->
                vm.updateConversationNotificationSound(args.address, args.threadId, soundUri, soundLabel)
              },
              onUpdateInChatSound = { soundUri, soundLabel ->
                vm.updateConversationInChatSound(args.address, args.threadId, soundUri, soundLabel)
              },
              onRefreshContacts = { vm.refreshEnvironmentState() },
              onReactToMessage = { msg, emoji ->
                vm.toggleOrSetMessageReaction(args.address, msg, emoji)
              },
              onRecordRecentPickerEmoji = vm::recordRecentPickerEmoji,
              onShowNotice = vm::showNotice,
            )
          }

          composable<PdRoute.Themes> {
            ThemesScreen(
              activeThemeId = preferences.themeId,
              activeAppearanceMode = preferences.themeAppearanceMode,
              themeAnimationsEnabled = preferences.themeAnimationsEnabled,
              showBackButton = true,
              onBack = { safePopBackStack() },
              onSelectTheme = vm::selectTheme,
              onSelectAppearanceMode = vm::selectThemeAppearanceMode,
              onToggleThemeAnimations = vm::updateThemeAnimationsEnabled,
              onOpenCustomization = { navController.navigate(PdRoute.Customization) },
              onApplyCompleted = { safePopBackStack() },
            )
          }

          composable<PdRoute.Customization> {
            CustomizationScreen(
              preferences = preferences,
              individualWallpaperCount = individualWallpaperCount,
              onBack = { safePopBackStack() },
              onFontSizeChange = vm::updateFontSize,
              onFontStyleChange = vm::updateFontStyle,
              onFontWeightChange = vm::updateFontWeight,
              onApplyTypography = vm::updateTypography,
              onResetTypography = vm::resetTypographyToSystemDefault,
              onBubbleStyleChange = vm::updateBubbleStyle,
              onBubbleRadiusChange = vm::updateBubbleRadius,
              onBubbleSpacingChange = vm::updateBubbleSpacing,
              onSelectBuiltInWallpaper = vm::selectBuiltInWallpaper,
              onSaveCroppedWallpaper = { uri, scale, ox, oy, dim, fit ->
                vm.saveCroppedWallpaper(uri, scale, ox, oy, dim, fit)
              },
              onWallpaperDimChange = vm::updateWallpaperDim,
              onWallpaperFitModeChange = vm::updateWallpaperFitMode,
              onResetAllConversationWallpapers = vm::resetAllConversationWallpapers,
              onDeliveryReportsToggle = vm::updateDeliveryReportsEnabled,
              onOpenNotifications = { navController.navigate(PdRoute.NotificationSettings) },
              onDefaultAvatarStyleChange = vm::updateDefaultAvatarStyle,
              onSendReactionsAsSmsToggle = vm::updateSendReactionsAsSms,
            )
          }

          composable<PdRoute.SmsSettings> {
            SmsSettingsScreen(
              preferences = preferences,
              isDefaultSmsApp = isDefaultSmsApp,
              activeSims = activeSims,
              simEnvironmentState = simEnvironmentState,
              onBack = { safePopBackStack() },
              onRequestDefaultSms = ::requestDefaultSmsRole,
              onSelectDefaultSim = vm::updateDefaultSim,
              onToggleDeliveryReports = vm::updateDeliveryReportsEnabled,
              onSelectDeliveryDisplayStyle = vm::updateDeliveryDisplayStyle,
              onToggleDeliverySoundAlert = vm::updateDeliverySoundAlert,
              onToggleDeliveryTimestamp = vm::updateShowDeliveryTimestamp,
              onToggleSwipeToReply = vm::updateSwipeToReply,
              onToggleConfirmReply = vm::updateConfirmReplyBeforeSending,
              onTogglePdReplyMetadata = vm::updateUsePdReplyMetadata,
              onTogglePlainTextQuote = vm::updateIncludePlainTextReplyQuote,
              onToggleAutoRetrieveMms = vm::updateAutoRetrieveMms,
              onSelectCharCounterMode = vm::updateCharCounterMode,
              onOpenScheduledSms = { navController.navigate(PdRoute.ScheduledSms) },
            )
          }

          composable<PdRoute.NotificationSettings> {
            NotificationSettingsScreen(
              preferences = preferences,
              hasNotificationPermission = hasNotificationPermission,
              onBack = { safePopBackStack() },
              onRequestNotificationPermission = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                  notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
              },
              onToggleNotifications = vm::updateNotificationsEnabled,
              onToggleNotificationSound = vm::updateNotificationSoundEnabled,
              onTogglePreview = vm::updateNotificationPreview,
              onToggleVibrate = vm::updateNotificationVibrate,
              onToggleSentSound = vm::updateSentMessageSound,
              onToggleOutgoingHaptic = vm::updateOutgoingHapticEnabled,
              onToggleInChatIncomingSound = vm::updateInChatIncomingSound,
              onSelectSentTone = vm::updateSentTone,
              onSelectReceivedTone = vm::updateReceivedTone,
              onRestoreDefaultSentTone = vm::restoreDefaultSentTone,
              onRestoreDefaultReceivedTone = vm::restoreDefaultReceivedTone,
              onSelectInChatReceivedTone = vm::updateInChatReceivedTone,
              onSelectCustomInChatIncomingSound = vm::updateCustomInChatIncomingSound,
              onRestoreDefaultInChatReceivedTone = vm::restoreDefaultInChatReceivedTone,
              onToggleEdgeLighting = vm::updateEdgeLightingEnabled,
              onSelectEdgeLightingStyle = vm::updateEdgeLightingStyle,
              onSelectEdgeLightingPattern = vm::updateEdgeLightingPattern,
              onOpenCallSettings = { navController.navigate(PdRoute.CallSettings) },
              onPreviewEdgeLighting = {
                isPreviewEdgeLighting = true
                edgeLightingTriggerKey = System.currentTimeMillis()
              },
              onSelectCustomIncomingSound = vm::updateCustomIncomingSound,
              onToneNotice = vm::showNotice,
            )
          }

          composable<PdRoute.CallSettings> {
            CallSettingsScreen(
              preferences = preferences,
              isDefaultDialer = isDefaultDialer,
              onBack = { safePopBackStack() },
              onRequestDefaultDialer = ::requestDefaultDialerRole,
              onToggleCallInterface = vm::updatePdCallInterfaceEnabled,
              onSelectCallCardStyle = vm::updateCallCardStyle,
              onSelectCallBackground = vm::updateCallBackground,
              onSaveCustomCallBackground = vm::saveCustomCallBackground,
              onToggleCallEdgeLighting = vm::updateCallEdgeLightingEnabled,
              onSelectEdgeLightingStyle = vm::updateEdgeLightingStyle,
              onSelectEdgeLightingPattern = vm::updateEdgeLightingPattern,
              onUpdateEdgeLightingDuration = vm::updateEdgeLightingDuration,
              onUpdateEdgeLightingSpeed = vm::updateEdgeLightingSpeed,
              onUpdateEdgeLightingIntensity = vm::updateEdgeLightingIntensity,
              onPreviewEdgeLighting = {
                isPreviewEdgeLighting = true
                edgeLightingTriggerKey = System.currentTimeMillis()
              },
              onSelectAppearanceMode = vm::selectThemeAppearanceMode,
              onTogglePhoneCustomFont = vm::updatePhoneCustomFontEnabled,
              onSelectPhoneFontStyle = vm::updatePhoneFontStyle,
              onUpdatePhoneFontSize = vm::updatePhoneFontSize,
              onSelectPhoneFontWeight = vm::updatePhoneFontWeight,
              onUpdatePhoneColors = vm::updatePhoneColors,
              onResetPhoneTypography = vm::resetPhoneTypography,
            )
          }

          composable<PdRoute.BlockedNumbers> {
            BlockedNumbersScreen(
              blockedNumbers = blockedNumbers,
              filteredMessages = filteredMessages,
              onBack = { safePopBackStack() },
              onBlockNumber = vm::blockNumber,
              onUnblockNumber = vm::unblockNumber,
              onDeleteFilteredMessage = vm::deleteFilteredMessage,
              onClearFiltered = vm::clearFilteredMessages,
            )
          }

          composable<PdRoute.ScheduledSms> {
            ScheduledSmsScreen(
              scheduledList = scheduledMessages,
              contacts = contacts,
              activeSims = activeSims,
              onBack = { safePopBackStack() },
              onScheduleSms = vm::scheduleSms,
              onCancelScheduled = vm::cancelScheduledSms,
              onDeleteScheduled = vm::deleteScheduledSmsRecord,
            )
          }

          composable<PdRoute.BackupRestore> {
            BackupRestoreScreen(
              isDefaultSmsApp = isDefaultSmsApp,
              onBack = { safePopBackStack() },
              onExportBackup = vm::exportBackup,
              onPreviewBackup = vm::previewEncryptedBackup,
              onApplyRestore = vm::applyRestoredBackup,
            )
          }

          composable<PdRoute.AppLockSetup> {
            AppLockSetupScreen(
              preferences = preferences,
              onBack = { safePopBackStack() },
              onEnableWithPin = vm::enableAppLockWithPin,
              onDisableAppLock = vm::disableAppLock,
              onToggleBiometrics = vm::updateAppLockBiometrics,
              onVerifyCurrentPin = vm::verifyPinAndUnlock,
            )
          }

          composable<PdRoute.About> {
            AboutScreen(
              onBack = { safePopBackStack() },
              onCheckUpdates = {
                vm.checkForUpdates(manual = true)
                navController.navigate(PdRoute.ApplicationUpdate)
              },
            )
          }

          composable<PdRoute.HelpSupport> {
            HelpSupportScreen(onBack = { safePopBackStack() })
          }

          composable<PdRoute.ApplicationUpdate> {
            UpdateScreen(
              updateState = updateState,
              onBack = { safePopBackStack() },
              onCheckNow = { vm.checkForUpdates(manual = true) },
              onStartDownload = vm::startUpdateDownload,
              onCancelDownload = vm::cancelUpdateDownload,
              onInstallApk = { file -> vm.installReadyApk(context, file) },
              onLater = vm::postponeUpdate,
            )
          }

          composable<PdRoute.OfficialAnnouncements> {
            OfficialAnnouncementsScreen(
              announcements = officialAnnouncements,
              syncStatus = officialSyncStatus,
              onBack = { safePopBackStack() },
              onSyncNow = { vm.syncOfficialAnnouncements(manual = true) },
              onMarkRead = vm::markOfficialAnnouncementRead,
              onMarkAllRead = vm::markAllOfficialAnnouncementsRead,
              onDeleteLocally = vm::deleteOfficialAnnouncementLocally,
              onClearAllLocally = vm::clearAllOfficialAnnouncementsLocally,
              onShowNotice = vm::showNotice,
              channelDisplayName = preferences.officialChannelDisplayName,
              channelAvatarUrl = preferences.officialChannelAvatarUrl,
              announcementReactions = officialAnnouncementReactions,
              feedbackState = officialFeedbackState,
              onReactToAnnouncement = vm::reactToOfficialAnnouncement,
              onOpenFeedback = vm::refreshOfficialFeedback,
              onSubmitFeedback = vm::submitOfficialFeedback,
            )
          }

          composable<PdRoute.AdminCenter> {
            AdminCenterScreen(
              backendUrl = preferences.officialBackendUrl,
              syncEnabled = preferences.officialSyncEnabled,
              session = adminSession,
              onBack = { safePopBackStack() },
              onSaveBackendUrl = vm::saveOfficialBackendUrl,
              onToggleSyncEnabled = vm::updateOfficialSyncEnabled,
              onLogin = vm::adminLogin,
              onLogout = vm::adminLogout,
              onRefresh = vm::refreshAdminDashboard,
              onSaveAnnouncement = vm::saveAdminAnnouncement,
              onStatusAction = vm::performAdminStatusAction,
              onChangePassword = vm::changeAdminPassword,
              onSaveProfile = vm::saveAdminChannelProfile,
              onUploadAvatar = { uri -> vm.uploadAdminChannelAvatar(context, uri) },
              onResetAvatar = vm::resetAdminChannelAvatar,
              adminFeedbackState = adminFeedbackState,
              onRefreshAdminFeedback = vm::refreshAdminFeedback,
              onToggleFeedbackReviewed = vm::toggleAdminFeedbackReviewed,
              onDeleteAdminFeedback = vm::deleteAdminFeedback,
            )
          }
        }

        EdgeLightingOverlay(
          triggerKey = edgeLightingTriggerKey,
          enabled = preferences.edgeLightingEnabled || isPreviewEdgeLighting,
          styleId = preferences.edgeLightingStyle,
          patternId = preferences.edgeLightingPatternId,
          durationSec = preferences.edgeLightingDurationSec,
          speed = preferences.edgeLightingSpeed,
          intensity = preferences.edgeLightingIntensity,
        )
      }
    }

    activeAvatarTarget?.let { target ->
      val identityKey =
        remember(target.contactId, target.contactLookupKey, target.address) {
          ContactAvatarResolver.buildIdentityKey(
            target.contactId,
            target.contactLookupKey,
            target.address,
          )
        }
      val currentRecord =
        remember(customAvatarsByIdentity, customAvatarsByPhone, identityKey, target.address) {
          ContactAvatarResolver.findMatchingRecord(
            records = customAvatarsByIdentity,
            recordsByPhone = customAvatarsByPhone,
            identityKey = identityKey,
            address = target.address,
          )
        }

      ContactAvatarCustomizerSheet(
        target = target,
        currentRecord = currentRecord,
        onDismiss = { activeAvatarTarget = null },
        onSelectBuiltIn = { builtinId -> vm.selectBuiltInAvatar(target, builtinId) },
        onSaveCroppedGallery = { uri, scale, ox, oy ->
          vm.saveCroppedContactAvatar(target, uri, scale, ox, oy)
        },
        onRestoreAutomaticInitial = { vm.restoreAutomaticInitialAvatar(target) },
        onRemoveCustomAvatar = { vm.removeCustomAvatar(target) },
      )
    }
  }
}
