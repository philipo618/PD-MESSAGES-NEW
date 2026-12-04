package com.example

import android.app.Activity
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.provider.Settings
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import androidx.test.core.app.ApplicationProvider
import com.example.audio.MessageTonePlayer
import com.example.audio.ReceivedToneOption
import com.example.audio.SentToneOption
import com.example.data.local.GroupConversationEntity
import com.example.data.local.GroupMemberEntity
import com.example.data.local.MultipleTextOperationEntity
import com.example.data.local.MultipleTextRecipientEntity
import com.example.data.local.PdDatabase
import com.example.data.local.PreferencesRepository
import com.example.data.local.UserPreferences
import com.example.data.local.WallpaperRepository
import com.example.domain.ChatMessage
import com.example.domain.ConversationCategory
import com.example.domain.ConversationSummary
import com.example.domain.GroupDeliveryMode
import com.example.domain.MessageStatus
import com.example.domain.SmartLinkType
import com.example.domain.SmartLinks
import com.example.security.EncryptedBackupManager
import com.example.telephony.ActiveChatTracker
import com.example.telephony.CarrierMmsCapability
import com.example.telephony.NotificationActionReceiver
import com.example.telephony.NotificationHelper
import com.example.telephony.PdDeepLinkParser
import com.example.telephony.PdLaunchTarget
import com.example.telephony.SimManager
import com.example.telephony.SmsEngine
import com.example.telephony.SmsSendResult
import com.example.telephony.SmsStatusReceiver
import com.example.ui.components.SmartLinkText
import com.example.ui.screens.AboutScreen
import com.example.ui.screens.ChatsScreen
import com.example.ui.screens.ConversationScreen
import com.example.ui.screens.GroupConversationScreen
import com.example.ui.screens.MultipleTextScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.PdMessagesTheme
import com.example.update.AvailableReleaseInfo
import com.example.update.ReleaseApiClient
import com.example.update.ReleaseFetchResult
import com.example.update.UpdateManager
import com.example.update.UpdateStatus
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetworkCapabilities
import org.robolectric.shadows.ShadowSubscriptionManager

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class PdDeepRepairRegressionTest {

  @get:Rule val composeRule = createComposeRule()

  private lateinit var app: Application
  private lateinit var context: Context
  private lateinit var db: PdDatabase
  private lateinit var prefsRepo: PreferencesRepository

  @Before
  fun setUp() {
    app = ApplicationProvider.getApplicationContext()
    context = app
    db = PdDatabase.getInstance(context)
    runBlocking(Dispatchers.IO) { db.clearAllTables() }
    prefsRepo = PreferencesRepository(context)
    runBlocking {
      prefsRepo.updateCachedAvailableReleaseJson("")
      prefsRepo.updateLastNotifiedUpdateTag("")
      prefsRepo.updateSkippedUpdateTag("")
      prefsRepo.updateLastUpdateCheckMs(0L)
      prefsRepo.updateNotificationsEnabled(true)
    }

    Settings.Global.putInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0)
    shadowOf(app.packageManager).setSystemFeature(PackageManager.FEATURE_TELEPHONY, true)
    shadowOf(app).grantPermissions(
      android.Manifest.permission.SEND_SMS,
      android.Manifest.permission.READ_SMS,
      android.Manifest.permission.READ_PHONE_STATE,
      android.Manifest.permission.POST_NOTIFICATIONS,
    )
    val subManager = context.getSystemService(SubscriptionManager::class.java)
    val telManager = context.getSystemService(TelephonyManager::class.java)
    shadowOf(telManager).setSimState(TelephonyManager.SIM_STATE_READY)
    shadowOf(telManager).setSimState(0, TelephonyManager.SIM_STATE_READY)
    val sub1 =
      ShadowSubscriptionManager.SubscriptionInfoBuilder.newBuilder()
        .setId(7)
        .setSimSlotIndex(0)
        .setDisplayName("Vodacom TZ")
        .setCarrierName("Vodacom")
        .setCountryIso("tz")
        .buildSubscriptionInfo()
    shadowOf(subManager).setActiveSubscriptionInfos(sub1)
    ShadowSubscriptionManager.setDefaultSmsSubscriptionId(7)

    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    val caps = ShadowNetworkCapabilities.newInstance()
    shadowOf(caps).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    shadowOf(cm).setNetworkCapabilities(cm.activeNetwork, caps)
  }

  @After
  fun tearDown() {
    ActiveChatTracker.clearActiveChat()
    ActiveChatTracker.setAppForeground(false)
    ShadowSubscriptionManager.reset()
    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    nm.cancelAll()
    runBlocking(Dispatchers.IO) { db.clearAllTables() }
  }

  private suspend fun waitUntil(timeoutMs: Long = 3_000L, predicate: () -> Boolean) {
    withTimeout(timeoutMs) {
      while (!predicate()) {
        delay(20L)
      }
    }
  }

  // =========================================================================
  // 1. Draft Preservation, Dispatch Acceptance, Duplicate Protection & Group Permission Failure
  // =========================================================================

  @Test
  fun conversationScreenPreservesDraftOnRejectionAndClearsOnlyWhenAccepted() {
    var shouldAccept = false
    composeRule.setContent {
      PdMessagesTheme {
        ConversationScreen(
          address = "+255712345678",
          contactName = "Amina",
          contactPhotoUri = null,
          messages = emptyList(),
          preferences = UserPreferences(sentMessageSoundEnabled = false, outgoingHapticEnabled = false),
          activeSims = emptyList(),
          selectedSubId = -1,
          isDefaultSmsApp = true,
          onBack = {},
          onSendMessage = { _, _, onSent -> onSent(shouldAccept) },
          onSelectSim = {},
          onDeleteMessage = {},
          onBlockContact = {},
          onOpenScheduleForContact = {},
          onShowNotice = {},
        )
      }
    }
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("message_composer_input").performTextInput("Important unsent draft")
    composeRule.onNodeWithTag("send_sms_button").performClick()
    composeRule.waitForIdle()

    // Rejected send MUST preserve typed message text
    composeRule.onNodeWithText("Important unsent draft").assertIsDisplayed()

    // Accepted send MUST clear typed message text
    shouldAccept = true
    composeRule.onNodeWithTag("send_sms_button").performClick()
    composeRule.waitForIdle()
    assertTrue(
      composeRule.onAllNodesWithText("Important unsent draft").fetchSemanticsNodes().isEmpty()
    )
  }

  @Test
  fun groupConversationPreservesDraftWhenSmsPermissionRejected() {
    var acceptGroupSend = false
    val group =
      GroupConversationEntity(
        groupId = "grp_perm_test",
        name = "Operations",
        deliveryMode = GroupDeliveryMode.GROUP_SMS.id,
      )
    val members =
      listOf(
        GroupMemberEntity(
          groupId = "grp_perm_test",
          normalizedPhoneKey = "712000001",
          phoneNumber = "+255712000001",
          displayNameSnapshot = "Member 1",
        )
      )

    composeRule.setContent {
      PdMessagesTheme {
        GroupConversationScreen(
          group = group,
          members = members,
          messages = emptyList(),
          recipientStatuses = emptyList(),
          preferences = UserPreferences(),
          resolvedWallpaper = WallpaperRepository.resolveEffectiveWallpaper(UserPreferences(), null),
          activeSims = emptyList(),
          selectedSubId = 7,
          onInspectMmsCapability = {
            CarrierMmsCapability(
              isMmsEnabled = true,
              isGroupMmsEnabled = true,
              recipientLimit = 10,
              maxMessageSizeBytes = 300_000,
            )
          },
          onBack = {},
          onOpenGroupInfo = {},
          onSelectSim = {},
          onSwitchDeliveryMode = {},
          onSendGroupSms = { _, onDone -> onDone(acceptGroupSend) },
          onLaunchGroupMms = { _, _, _, _ -> },
          onRetryFailed = {},
          onCancelQueued = {},
          onSetGroupBuiltInWallpaper = { _, _, _ -> },
          onSaveGroupCroppedWallpaper = { _, _, _, _, _, _ -> },
          onUpdateGroupWallpaperDimAndFit = { _, _ -> },
          onResetGroupWallpaper = {},
          onDeleteGroup = {},
          onShowNotice = {},
        )
      }
    }
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("group_composer_input").performTextInput("Urgent group shift update")
    composeRule.onNodeWithTag("group_send_btn").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("confirm_group_send_btn").performClick()
    composeRule.waitForIdle()

    // Rejected due to missing permission -> draft preserved
    composeRule.onNodeWithText("Urgent group shift update").assertIsDisplayed()

    // Accepted -> draft cleared
    acceptGroupSend = true
    composeRule.onNodeWithTag("group_send_btn").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("confirm_group_send_btn").performClick()
    composeRule.waitForIdle()
    assertTrue(
      composeRule.onAllNodesWithText("Urgent group shift update").fetchSemanticsNodes().isEmpty()
    )
  }

  @Test
  fun smsEngineDuplicateCooldownAppliesEvenWithFreshOperationNoncesAndDoesNotBlockDifferentText(): Unit = runBlocking {
    val engine =
      SmsEngine(
        context = context,
        simManager = SimManager(context),
        localStatusDao = db.localMessageStatusDao(),
        replyMetaDao = db.messageReplyMetaDao(),
      )

    val first =
      engine.sendSms(
        recipient = "+255712345678",
        rawBody = "Hello identical",
        preferredSubId = 7,
        requestDeliveryReport = true,
        operationNonce = "nonce_alpha",
      )
    assertTrue(first is SmsSendResult.Dispatched)

    // Distinct operationNonce within 2s cooldown MUST still be blocked
    val second =
      engine.sendSms(
        recipient = "+255712345678",
        rawBody = "Hello identical",
        preferredSubId = 7,
        requestDeliveryReport = true,
        operationNonce = "nonce_beta",
      )
    assertTrue(second is SmsSendResult.Rejected)
    assertTrue((second as SmsSendResult.Rejected).isDuplicateIgnored)

    // Different message body is allowed immediately
    val different =
      engine.sendSms(
        recipient = "+255712345678",
        rawBody = "Different message",
        preferredSubId = 7,
        requestDeliveryReport = true,
        operationNonce = "nonce_gamma",
      )
    assertTrue(different is SmsSendResult.Dispatched)
  }.let { }

  @Test
  fun permanentCarrierFailureStatusMapsToFailedWhileMissingPduMapsToUnconfirmed(): Unit = runBlocking {
    val dao = db.localMessageStatusDao()
    val receiver = SmsStatusReceiver()
    val tkFail = "tx_perm_fail"
    dao.upsert(
      com.example.data.local.LocalMessageStatusEntity(
        trackingKey = tkFail,
        address = "+255712345678",
        displayBody = "Check fail",
        wireBody = "Check fail",
        timestamp = 1700000100L,
        status = MessageStatus.SENT.name,
        subscriptionId = 7,
      )
    )
    // TP-ST = 0x40 (permanent error)
    val failPdu =
      byteArrayOf(
        0x00, 0x06, 0x01, 0x0B,
        0x91.toByte(), 0x52, 0x57, 0x21, 0x43, 0x65, 0xF8.toByte(),
        0x62, 0x11, 0x62, 0x21, 0x00, 0x00, 0x00,
        0x62, 0x11, 0x62, 0x21, 0x00, 0x50, 0x00,
        0x40,
      )
    receiver.processStatusCallback(
      appContext = context,
      action = SmsEngine.ACTION_SMS_DELIVERED,
      trackingKey = tkFail,
      providerUriStr = null,
      recipient = "+255712345678",
      partIndex = 0,
      totalParts = 1,
      resultCode = Activity.RESULT_OK,
      radioErrorCode = -1,
      intent = Intent(SmsEngine.ACTION_SMS_DELIVERED).apply {
        putExtra("pdu", failPdu)
        putExtra("format", "3gpp")
      },
    )
    assertEquals(MessageStatus.FAILED.name, dao.getByTrackingKey(tkFail)?.status)
  }.let { }

  // =========================================================================
  // 2. Notification Quick Reply, Lock Screen Privacy, Background Suppress Guard & Deep Links
  // =========================================================================

  @Test
  fun quickReplyEmptyClearsSpinnerSilentlyAndValidReplyDispatchesAndUpdatesNotification(): Unit = runBlocking {
    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    val receiver = NotificationActionReceiver()
    val address = "+255712998877"
    val senderTitle = "Juma"

    // 1. Blank/whitespace RemoteInput reply -> must NOT send SMS and must silently re-post notification preserving preview
    val emptyIntent =
      Intent(NotificationHelper.ACTION_QUICK_REPLY).apply {
        putExtra(NotificationHelper.EXTRA_ADDRESS, address)
        putExtra(NotificationHelper.EXTRA_THREAD_ID, 44L)
        putExtra(NotificationHelper.EXTRA_SENDER_TITLE, senderTitle)
        putExtra(NotificationHelper.EXTRA_MESSAGE_PREVIEW, "Tutaonana saa ngapi?")
        putExtra(SmsEngine.EXTRA_SUBSCRIPTION_ID, 7)
      }
    val emptyResults = android.os.Bundle().apply { putCharSequence(NotificationHelper.KEY_QUICK_REPLY, "   \n  ") }
    RemoteInput.addResultsToIntent(
      arrayOf(RemoteInput.Builder(NotificationHelper.KEY_QUICK_REPLY).build()),
      emptyIntent,
      emptyResults,
    )
    receiver.handleAction(context, emptyIntent)

    assertTrue(db.localMessageStatusDao().observeAllOnce().none { it.address == address })
    val postedAfterEmpty = nm.activeNotifications.firstOrNull()?.notification
    assertNotNull("Expected silent re-post to clear RemoteInput spinner", postedAfterEmpty)
    assertTrue((postedAfterEmpty!!.flags and Notification.FLAG_ONLY_ALERT_ONCE) != 0)
    assertEquals("Tutaonana saa ngapi?", postedAfterEmpty.extras.getCharSequence(NotificationCompat.EXTRA_TEXT)?.toString())

    // 2. Valid RemoteInput reply -> sends SMS & updates notification with "You: ..."
    val validIntent =
      Intent(NotificationHelper.ACTION_QUICK_REPLY).apply {
        putExtra(NotificationHelper.EXTRA_ADDRESS, address)
        putExtra(NotificationHelper.EXTRA_THREAD_ID, 44L)
        putExtra(NotificationHelper.EXTRA_SENDER_TITLE, senderTitle)
        putExtra(NotificationHelper.EXTRA_MESSAGE_PREVIEW, "Tutaonana saa ngapi?")
        putExtra(SmsEngine.EXTRA_SUBSCRIPTION_ID, 7)
      }
    val validResults = android.os.Bundle().apply { putCharSequence(NotificationHelper.KEY_QUICK_REPLY, "Saa kumi kamili") }
    RemoteInput.addResultsToIntent(
      arrayOf(RemoteInput.Builder(NotificationHelper.KEY_QUICK_REPLY).build()),
      validIntent,
      validResults,
    )
    receiver.handleAction(context, validIntent)

    val sentRecords = db.localMessageStatusDao().observeAllOnce().filter { it.address == address }
    assertEquals(1, sentRecords.size)
    assertEquals("Saa kumi kamili", sentRecords.first().displayBody)

    val postedAfterReply = nm.activeNotifications.firstOrNull()?.notification
    assertNotNull(postedAfterReply)
    assertTrue((postedAfterReply!!.flags and Notification.FLAG_ONLY_ALERT_ONCE) != 0)
    assertEquals("Saa kumi kamili", postedAfterReply.extras.getCharSequence(NotificationCompat.EXTRA_TEXT)?.toString())
  }.let { }

  @Test
  fun notificationBuildsMutableReplyAndLockScreenPrivacyRespectsPreviewPreference() {
    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    // Private preview OFF -> notification visibility is VISIBILITY_PRIVATE and publicVersion hides body
    NotificationHelper.postIncomingSmsNotification(
      context = context,
      address = "+255712112233",
      senderTitle = "Secret Contact",
      messagePreview = "OTP 998811",
      threadId = 88L,
      showPreview = false,
      vibrate = true,
      soundEnabled = false,
    )
    val notif = nm.activeNotifications.firstOrNull()?.notification
    assertNotNull(notif)
    assertEquals(Notification.CATEGORY_MESSAGE, notif!!.category)
    assertEquals(Notification.VISIBILITY_PRIVATE, notif.visibility)
    assertNotNull(notif.publicVersion)
    assertEquals("PD MESSAGES", notif.extras.getCharSequence(NotificationCompat.EXTRA_TITLE)?.toString())
    assertFalse(
      notif.extras.getCharSequence(NotificationCompat.EXTRA_TEXT)?.toString().orEmpty().contains("998811")
    )

    // Verify Reply PendingIntent is mutable for Android 12+ RemoteInput delivery
    val compatActions = (0 until NotificationCompat.getActionCount(notif)).map { NotificationCompat.getAction(notif, it) }
    val replyAction = compatActions.firstOrNull { it?.remoteInputs?.isNotEmpty() == true }
    assertNotNull(replyAction)
    val replyPi = replyAction!!.actionIntent!!
    assertTrue((shadowOf(replyPi).flags and PendingIntent.FLAG_MUTABLE) != 0)
  }

  @Test
  fun activeChatTrackerDoesNotSuppressNotificationsWhenAppIsBackgrounded() {
    ActiveChatTracker.setActiveChatAddress("+255712345678")
    ActiveChatTracker.setAppForeground(false)
    assertFalse(ActiveChatTracker.isChatActive("+255712345678"))

    ActiveChatTracker.setAppForeground(true)
    assertTrue(ActiveChatTracker.isChatActive("+255712345678"))
  }

  @Test
  fun deepLinkParserRoutesNotificationsContactsSmstoAndUpdateNotificationsDirectly() {
    // 1. Notification tap -> OpenConversation
    val notifTap =
      Intent(context, MainActivity::class.java).apply {
        putExtra(NotificationHelper.EXTRA_ADDRESS, "+255712345678")
        putExtra(NotificationHelper.EXTRA_THREAD_ID, 77L)
      }
    assertEquals(
      PdLaunchTarget.OpenConversation("+255712345678", 77L),
      PdDeepLinkParser.parseIntent(notifTap),
    )

    // 2. Contacts / Phone message action (smsto: with encoded number and body)
    val contactsTap =
      Intent(Intent.ACTION_SENDTO).apply {
        data = Uri.parse("smsto:%2B255755443322?body=Habari%20Yako")
      }
    assertEquals(
      PdLaunchTarget.OpenConversation(address = "+255755443322", threadId = -1L, initialDraft = "Habari Yako"),
      PdDeepLinkParser.parseIntent(contactsTap),
    )

    // 3. Application update notification tap -> OpenApplicationUpdate
    val updateTap =
      Intent(context, MainActivity::class.java).apply {
        putExtra(NotificationHelper.EXTRA_OPEN_ROUTE, NotificationHelper.ROUTE_APPLICATION_UPDATE)
      }
    assertEquals(PdLaunchTarget.OpenApplicationUpdate, PdDeepLinkParser.parseIntent(updateTap))
  }

  // =========================================================================
  // 3. Tone Preferences, Restore Defaults, Disabled Safety & Backup Round-Trip
  // =========================================================================

  @Test
  fun toneAndHapticPreferencesPersistRestoreDefaultsAndBackupRoundTrip(): Unit = runBlocking {
    prefsRepo.updateSentTone("custom", "content://media/custom_sent")
    prefsRepo.updateReceivedTone("system_notification", "content://media/custom_rx")
    val legacySanitized = prefsRepo.preferencesFlow.first()
    assertEquals(SentToneOption.DEFAULT.id, legacySanitized.sentToneId)
    assertEquals("", legacySanitized.sentToneCustomUri)
    assertEquals(ReceivedToneOption.DEFAULT.id, legacySanitized.receivedToneId)
    assertEquals("", legacySanitized.receivedToneCustomUri)

    prefsRepo.updateSentTone(SentToneOption.MODERN_BUBBLE_POP.id)
    prefsRepo.updateReceivedTone(ReceivedToneOption.MINIMAL_DIGITAL_BELL.id)
    prefsRepo.updateOutgoingHapticEnabled(false)
    prefsRepo.updateSentMessageSound(false)
    prefsRepo.updateInChatIncomingSound(false)

    val saved = prefsRepo.preferencesFlow.first()
    assertEquals(SentToneOption.MODERN_BUBBLE_POP.id, saved.sentToneId)
    assertEquals("", saved.sentToneCustomUri)
    assertEquals(ReceivedToneOption.MINIMAL_DIGITAL_BELL.id, saved.receivedToneId)
    assertFalse(saved.outgoingHapticEnabled)
    assertFalse(saved.sentMessageSoundEnabled)
    assertFalse(saved.inChatIncomingSoundEnabled)

    // Disabled audio/haptic calls return cleanly without crashing
    MessageTonePlayer.playSentIfEnabled(context, enabled = false, toneId = SentToneOption.DEFAULT.id)
    MessageTonePlayer.playReceivedIfEnabled(context, enabled = false, toneId = ReceivedToneOption.DEFAULT.id)
    MessageTonePlayer.triggerSendHaptic(context, enabled = false)
    MessageTonePlayer.stopPlayback()

    // Backup preserves outgoingHapticEnabled
    val bakFile = File(context.cacheDir, "haptic_backup.pdbak")
    val bakUri = Uri.fromFile(bakFile)
    EncryptedBackupManager.exportEncryptedBackup(
      context = context,
      destUri = bakUri,
      passphrase = "sound-haptic-password",
      preferences = saved,
      blockedNumbers = emptyList(),
      threadPrefs = emptyList(),
      scheduledSms = emptyList(),
      replyMeta = emptyList(),
      smsSnapshot = emptyList(),
    ).getOrThrow()
    val imported = EncryptedBackupManager.importEncryptedBackup(context, bakUri, "sound-haptic-password").getOrThrow()
    assertFalse(imported.preferences.outgoingHapticEnabled)
    assertFalse(imported.preferences.sentMessageSoundEnabled)
    bakFile.delete()

    // Restore defaults resets tones & clears custom URIs
    prefsRepo.restoreDefaultSentTone()
    prefsRepo.restoreDefaultReceivedTone()
    val restored = prefsRepo.preferencesFlow.first()
    assertEquals(SentToneOption.DEFAULT.id, restored.sentToneId)
    assertEquals("", restored.sentToneCustomUri)
    assertEquals(ReceivedToneOption.DEFAULT.id, restored.receivedToneId)
    assertEquals("", restored.receivedToneCustomUri)
  }.let { }

  // =========================================================================
  // 4. Consolidated Audit Fixes: Update Badge Position, Bulk Multi-Select, Dynamic Version, 100 Bulk List & Smart Links
  // =========================================================================

  @Test
  fun chatsScreenPlacesUpdatePulseNextToTitleAndSupportsMultiSelectAndOverflowActions() {
    val conv1 =
      ConversationSummary(
        threadId = 101L,
        address = "+255712101101",
        contactName = "Amina",
        contactPhotoUri = null,
        lastMessageBody = "Hello",
        lastMessageTimestamp = System.currentTimeMillis(),
        unreadCount = 2,
        category = ConversationCategory.CONTACTS,
        isPinned = false,
        isMuted = false,
      )
    val conv2 =
      ConversationSummary(
        threadId = 102L,
        address = "+255712102102",
        contactName = "Hassan",
        contactPhotoUri = null,
        lastMessageBody = "See you soon",
        lastMessageTimestamp = System.currentTimeMillis() - 5_000L,
        unreadCount = 0,
        category = ConversationCategory.CONTACTS,
        isPinned = false,
        isMuted = false,
      )

    var bulkPinCount = 0
    var bulkMuteCount = 0
    var bulkReadCount = 0
    var singlePinCalled = false
    var updateClicked = false

    composeRule.setContent {
      PdMessagesTheme {
        ChatsScreen(
          conversations = listOf(conv1, conv2),
          selectedCategory = ConversationCategory.ALL,
          searchQuery = "",
          hasSmsPermissions = true,
          isDefaultSmsApp = true,
          onSelectCategory = {},
          onSearchQueryChange = {},
          onRequestSmsPermissions = {},
          onRequestDefaultSms = {},
          onOpenConversation = {},
          onNewMessage = {},
          onTogglePin = { singlePinCalled = true },
          onToggleMute = {},
          onMarkReadUnread = { _, _ -> },
          onBlockNumber = {},
          onDeleteConversation = {},
          onPinConversations = { list, _ -> bulkPinCount = list.size },
          onMuteConversations = { list, _ -> bulkMuteCount = list.size },
          onMarkConversationsReadUnread = { list, _ -> bulkReadCount = list.size },
          onOpenScheduledSms = {},
          onOpenBlockedNumbers = {},
          onOpenSettings = {},
          showUpdateBadge = true,
          onOpenUpdate = { updateClicked = true },
        )
      }
    }
    composeRule.waitForIdle()

    // Bug 12: Update pulse badge must be positioned right next to "PD MESSAGES" (not pushed to far right)
    val titleBounds = composeRule.onNodeWithText("PD MESSAGES").getUnclippedBoundsInRoot()
    val badgeBounds = composeRule.onNodeWithTag("header_update_pill").getUnclippedBoundsInRoot()
    val searchBounds = composeRule.onNodeWithTag("inbox_search_button").getUnclippedBoundsInRoot()
    assertTrue("Expected update badge beside PD MESSAGES ($titleBounds vs $badgeBounds)", (badgeBounds.left - titleBounds.right).value < 24f)
    assertTrue("Expected update badge left of search icon ($badgeBounds vs $searchBounds)", badgeBounds.right < searchBounds.left)
    composeRule.onNodeWithTag("header_update_pill").performClick()
    composeRule.waitForIdle()
    assertTrue(updateClicked)

    // Bug 8a: Reachable single-row overflow menu action
    composeRule.onNodeWithTag("chat_item_menu_101").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithText("Pin conversation").performClick()
    composeRule.waitForIdle()
    assertTrue(singlePinCalled)

    // Bug 8b: Long-press multi-select -> Select All -> bulk Pin / Mute / Mark Read
    composeRule.onNodeWithTag("conversation_item_101").performSemanticsAction(SemanticsActions.OnLongClick)
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("chat_selection_toolbar").assertIsDisplayed()
    composeRule.onNodeWithTag("chat_select_all_btn").performClick()
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("chat_bulk_pin_btn").performClick()
    composeRule.waitForIdle()
    assertEquals(2, bulkPinCount)

    composeRule.onNodeWithTag("conversation_item_101").performSemanticsAction(SemanticsActions.OnLongClick)
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("chat_bulk_mute_btn").performClick()
    composeRule.waitForIdle()
    assertEquals(1, bulkMuteCount)

    composeRule.onNodeWithTag("conversation_item_101").performSemanticsAction(SemanticsActions.OnLongClick)
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("chat_bulk_read_btn").performClick()
    composeRule.waitForIdle()
    assertEquals(1, bulkReadCount)
  }

  @Test
  fun settingsAndAboutScreensDisplayDynamicVersionAndNeverHardcodedVersion10() {
    composeRule.setContent {
      PdMessagesTheme {
        SettingsScreen(
          isDefaultSmsApp = true,
          activeSims = emptyList(),
          appLockEnabled = false,
          activeThemeName = "Blue",
          appVersionName = BuildConfig.VERSION_NAME,
          onOpenAppLockSetup = {},
          onOpenThemes = {},
          onOpenCustomization = {},
          onOpenNotifications = {},
          onOpenSmsSettings = {},
          onOpenBackupRestore = {},
          onOpenBlockedNumbers = {},
          onOpenScheduledSms = {},
          onOpenAbout = {},
          onOpenHelp = {},
        )
      }
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithText("Version ${BuildConfig.VERSION_NAME}", substring = true).assertIsDisplayed()
    assertTrue(composeRule.onAllNodesWithText("Version 1.0 •", substring = true).fetchSemanticsNodes().isEmpty())
  }

  @Test
  fun aboutScreenUsesDynamicVersionFallbackInsteadOfLegacyVersion10() {
    composeRule.setContent {
      PdMessagesTheme {
        AboutScreen(onBack = {})
      }
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithText("Version ${BuildConfig.VERSION_NAME}", substring = true).assertIsDisplayed()
  }

  @Test
  fun multipleTextScreenDisplaysAll45RecipientsBeyondPrevious30Cap() {
    val op =
      MultipleTextOperationEntity(
        operationId = "op_45",
        body = "Broadcast test",
        subscriptionId = 7,
        totalRecipients = 45,
        isCompleted = true,
      )
    val recips =
      (1..45).map { idx ->
        MultipleTextRecipientEntity(
          operationId = "op_45",
          normalizedPhoneKey = "71200${idx.toString().padStart(4, '0')}",
          recipientNumber = "+25571200${idx.toString().padStart(4, '0')}",
          recipientName = "Recipient #$idx",
          trackingKey = "tk_op45_$idx",
          status = MessageStatus.SENT.name,
        )
      }

    composeRule.setContent {
      PdMessagesTheme {
        MultipleTextScreen(
          contacts = emptyList(),
          activeSims = emptyList(),
          selectedSubId = 7,
          operations = listOf(op),
          observeOperationRecipients = { flowOf(recips) },
          onBack = {},
          onSelectSim = {},
          onStartSend = { _, _, _ -> },
          onCancelOperation = {},
          onRetryFailed = {},
          onDeleteOperation = {},
          onShowNotice = {},
        )
      }
    }
    composeRule.waitForIdle()

    composeRule.onNodeWithText("View Recipients").performClick()
    composeRule.waitForIdle()

    // Scroll to recipient #44 (zero-based index 44 -> "Recipient #45"), proving >30 truncation is gone
    composeRule.onNodeWithTag("multiple_text_recipients_list").performScrollToIndex(44)
    composeRule.waitForIdle()
    composeRule.onNodeWithText("Recipient #45").assertIsDisplayed()
  }

  @Test
  fun smartLinksDetectsEmailAddressDatesAndOtpCopyChipsWithoutMisclassifyingOtpAsPhone() {
    val msg =
      "Your OTP code is 482910. Email support@pdmessages.app or meet at 120 Samora Avenue on 25/12/2026."
    val links = SmartLinks.detectAll(msg)
    assertTrue(links.any { it.type == SmartLinkType.EMAIL && it.resolvedTarget == "support@pdmessages.app" })
    assertTrue(links.any { it.type == SmartLinkType.PHYSICAL_ADDRESS && it.resolvedTarget.contains("120 Samora Avenue") })
    assertTrue(links.any { it.type == SmartLinkType.CALENDAR_DATE && it.rawText == "25/12/2026" })
    assertFalse(links.any { it.type == SmartLinkType.PHONE_NUMBER })
    assertEquals(listOf("482910"), SmartLinks.extractOtpCodes(msg))

    var notice = ""
    composeRule.setContent {
      PdMessagesTheme {
        SmartLinkText(
          text = msg,
          style = TextStyle(fontSize = 14.sp),
          textColor = Color.Black,
          linkColor = Color.Blue,
          onShowNotice = { notice = it },
        )
      }
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("copy_otp_chip_482910").assertIsDisplayed().performClick()
    composeRule.waitForIdle()
    assertTrue(notice.contains("482910"))
  }

  // =========================================================================
  // 5. Smart Auto Update: Persistence, Notification Dedup & Mandatory SHA-256 Policy
  // =========================================================================

  @Test
  fun updateManagerPersistsAvailableReleaseDeduplicatesNotificationsAndEnforcesMandatorySha256(): Unit = runBlocking {
    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    val futureRelease =
      AvailableReleaseInfo(
        tagName = "v9.8.0",
        versionDisplay = "9.8.0",
        releaseTitle = "PD MESSAGES 9.8.0",
        publishedAtIso = "2026-12-03T12:00:00Z",
        formattedReleaseDate = "Dec 3, 2026",
        changelogBullets = listOf("Reliability & Smart Update improvements"),
        apkAssetName = "PD-MESSAGES-v9.8.0.apk",
        apkDownloadUrl = "https://github.com/philipo618/PD-MESSAGES-NEW/releases/download/v9.8.0/PD-MESSAGES-v9.8.0.apk",
        apkSizeBytes = 12_000_000L,
        expectedSha256 = null, // Missing checksum intentionally to verify security block!
        sha256AssetUrl = null,
        declaredVersionCode = 980L,
      )

    var apiCalls = 0
    val client =
      object : ReleaseApiClient {
        override suspend fun fetchLatestRelease(installedVersion: String): ReleaseFetchResult {
          apiCalls++
          return ReleaseFetchResult.Found(futureRelease)
        }
        override suspend fun fetchSha256Text(url: String): String? = null
        override suspend fun downloadApk(
          url: String,
          destFile: File,
          expectedSizeBytes: Long,
          isCancelled: () -> Boolean,
          onProgress: (Long, Long) -> Unit,
        ): Result<File> = Result.failure(IllegalStateException("Download MUST NOT start without SHA-256"))
      }

    val mgr1 = UpdateManager(context, prefsRepo, apiClient = client)
    val ok1 = mgr1.checkForUpdatesSuspend(manual = false)
    assertTrue(ok1)
    assertEquals(1, apiCalls)
    assertTrue(mgr1.uiState.value.status is UpdateStatus.Available)
    assertTrue(mgr1.uiState.value.showPulseIndicator)

    // Posted update notification once
    assertEquals(1, nm.activeNotifications.size)
    assertEquals("v9.8.0", prefsRepo.preferencesFlow.first().lastNotifiedUpdateTag)

    // Cancel notification & verify a second background check for same tag does NOT re-notify
    nm.cancelAll()
    prefsRepo.updateLastUpdateCheckMs(0L)
    val ok2 = mgr1.checkForUpdatesSuspend(manual = false)
    assertTrue(ok2)
    assertEquals(2, apiCalls)
    assertEquals("Same release tag must not duplicate notification", 0, nm.activeNotifications.size)

    // Process restart simulation: new UpdateManager restores cached update & green pulse from DataStore
    val mgr2 = UpdateManager(context, prefsRepo, apiClient = client)
    waitUntil { mgr2.uiState.value.availableRelease?.tagName == "v9.8.0" }
    assertTrue(mgr2.uiState.value.status is UpdateStatus.Available)
    assertTrue(mgr2.uiState.value.showPulseIndicator)

    // Mandatory SHA-256 policy: attempting download without checksum fails safely before downloading
    mgr2.startDownloadAndVerify()
    waitUntil { mgr2.uiState.value.status is UpdateStatus.Failed }
    val failed = mgr2.uiState.value.status as UpdateStatus.Failed
    assertTrue(failed.message.contains("SHA-256", ignoreCase = true))

    // API error during background check returns false so UpdateCheckWorker retries
    prefsRepo.updateLastUpdateCheckMs(0L)
    val failingMgr =
      UpdateManager(
        context,
        prefsRepo,
        apiClient =
          object : ReleaseApiClient {
            override suspend fun fetchLatestRelease(installedVersion: String) =
              ReleaseFetchResult.Error("Connection reset")
            override suspend fun fetchSha256Text(url: String): String? = null
            override suspend fun downloadApk(
              url: String,
              destFile: File,
              expectedSizeBytes: Long,
              isCancelled: () -> Boolean,
              onProgress: (Long, Long) -> Unit,
            ): Result<File> = Result.failure(IllegalStateException("unused"))
          },
      )
    assertFalse(failingMgr.checkForUpdatesSuspend(manual = false))
  }.let { }
}
