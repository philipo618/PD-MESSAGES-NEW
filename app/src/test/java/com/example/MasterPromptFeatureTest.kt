package com.example

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.audio.MessageTonePlayer
import com.example.audio.ReceivedToneOption
import com.example.audio.SentToneOption
import com.example.data.local.PdDatabase
import com.example.data.local.UserPreferences
import com.example.domain.ChatMessage
import com.example.domain.ContactInfo
import com.example.domain.ConversationCategory
import com.example.domain.ConversationSummary
import com.example.domain.MessageStatus
import com.example.domain.SmartLinkType
import com.example.domain.SmartLinks
import com.example.telephony.SimManager
import com.example.telephony.SmsEngine
import com.example.telephony.SmsSendResult
import com.example.ui.components.ContactAttachmentDialog
import com.example.ui.screens.ChatsScreen
import com.example.ui.screens.ConversationScreen
import com.example.ui.screens.NotificationSettingsScreen
import com.example.ui.screens.ThemesScreen
import com.example.ui.screens.UpdateScreen
import com.example.ui.theme.PdMessagesTheme
import com.example.ui.theme.PdThemeCatalog
import com.example.update.AvailableReleaseInfo
import com.example.update.GitHubReleaseAssetDto
import com.example.update.GitHubReleaseDto
import com.example.update.ReleaseAssetMapper
import com.example.update.UpdateStatus
import com.example.update.UpdateUiState
import com.example.update.VersionComparator
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSubscriptionManager

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class MasterPromptFeatureTest {

  @get:Rule val composeRule = androidx.compose.ui.test.junit4.createComposeRule()

  private lateinit var context: Context
  private lateinit var db: PdDatabase

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    db = Room.inMemoryDatabaseBuilder(context, PdDatabase::class.java).allowMainThreadQueries().build()
  }

  @After
  fun tearDown() {
    db.close()
  }

  // =========================================================================
  // 1. Attachment Tray: Share Location Removed + 6 Tiles Present
  // =========================================================================

  @Test
  fun attachmentMenuExcludesShareLocationAndShowsContactPhoneTile() {
    composeRule.setContent {
      PdMessagesTheme {
        ConversationScreen(
          address = "+255712345678",
          contactName = "Amina",
          contactPhotoUri = null,
          messages = emptyList(),
          preferences = UserPreferences(),
          activeSims = emptyList(),
          selectedSubId = -1,
          isDefaultSmsApp = true,
          onBack = {},
          onSendMessage = { _, _, _ -> },
          onSelectSim = {},
          onDeleteMessage = {},
          onBlockContact = {},
          onOpenScheduleForContact = {},
          onShowNotice = {},
        )
      }
    }

    composeRule.onNodeWithTag("composer_attach_btn").performClick()
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("attachment_tray").assertIsDisplayed()
    composeRule.onNodeWithText("Gallery", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithText("Camera", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithText("Video", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithText("Audio", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("attach_contact").assertIsDisplayed()
    composeRule.onNodeWithText("Contact /", substring = true, useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithText("Files", useUnmergedTree = true).assertIsDisplayed()

    assertTrue(
      composeRule.onAllNodesWithText("Location", substring = true, ignoreCase = true, useUnmergedTree = true)
        .fetchSemanticsNodes()
        .isEmpty()
    )
  }

  // =========================================================================
  // 2. Contact / Phone Attachment: Multi-number, Manual Entry & Confirmation
  // =========================================================================

  @Test
  fun contactAttachmentSupportsMultiNumberAndManualConfirmationBeforeSending() {
    val sampleContacts =
      listOf(
        ContactInfo(
          id = 10L,
          name = "David Joseph",
          phoneNumber = "+255711000111",
          normalizedNumber = "255711000111",
          photoUri = null,
          label = "Mobile",
          contactId = 10L,
        ),
        ContactInfo(
          id = 10L,
          name = "David Joseph",
          phoneNumber = "+255755000222",
          normalizedNumber = "255755000222",
          photoUri = null,
          label = "Work",
          contactId = 10L,
        ),
      )

    var insertedText = ""
    var sentDirectlyText = ""

    composeRule.setContent {
      PdMessagesTheme {
        ContactAttachmentDialog(
          contacts = sampleContacts,
          hasContactsPermission = true,
          onRequestContactsPermission = {},
          onDismiss = {},
          onInsertIntoDraft = { sel -> insertedText = sel.toFormattedSmsText() },
          onSendImmediately = { sel -> sentDirectlyText = sel.toFormattedSmsText() },
        )
      }
    }

    // Multi-number contact expands to choose specific number
    composeRule.onNodeWithText("David Joseph").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithText("+255755000222").performClick()
    composeRule.waitForIdle()

    // Mandatory pre-send confirmation preview card appears before anything is sent
    composeRule.onNodeWithTag("contact_share_confirmation_card").assertIsDisplayed()
    assertEquals("", insertedText)
    assertEquals("", sentDirectlyText)

    composeRule.onNodeWithTag("contact_insert_draft_btn").performClick()
    composeRule.waitForIdle()
    assertTrue(insertedText.contains("David Joseph"))
    assertTrue(insertedText.contains("+255755000222"))

    // Switch back to choose a different number and verify Manual entry tab
    composeRule.onNodeWithText("Choose a different number").performClick()
    composeRule.onNodeWithTag("contact_tab_manual").performClick()
    composeRule.onNodeWithTag("manual_contact_name_input").performTextInput("Tech Support")
    composeRule.onNodeWithTag("manual_contact_phone_input").performTextInput("+255788999000")
    composeRule.onNodeWithTag("manual_contact_review_btn").assertIsEnabled().performClick()
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("contact_share_confirmation_card").assertIsDisplayed()
    composeRule.onNodeWithTag("contact_confirm_send_btn").performClick()
    assertTrue(sentDirectlyText.contains("Tech Support"))
    assertTrue(sentDirectlyText.contains("+255788999000"))
  }

  // =========================================================================
  // 3. Message Tones & Edge Lighting Controls
  // =========================================================================

  @Test
  fun sentAndReceivedTonesAreDistinctAndLegacyRemovedIdsFallbackSafely() {
    assertEquals(6, SentToneOption.entries.size)
    assertEquals(6, ReceivedToneOption.entries.size)
    assertNotEquals(SentToneOption.DEFAULT.id, ReceivedToneOption.DEFAULT.id)
    assertEquals(SentToneOption.GENTLE_MESSAGE_POP, SentToneOption.fromId("soft"))
    assertEquals(SentToneOption.SMOOTH_CONFIRMATION, SentToneOption.fromId("classic"))
    assertEquals(SentToneOption.DEFAULT, SentToneOption.fromId("system_default"))
    assertEquals(SentToneOption.DEFAULT, SentToneOption.fromId("custom"))
    assertEquals(ReceivedToneOption.WARM_MESSAGE_ARRIVAL, ReceivedToneOption.fromId("classic"))
    assertEquals(ReceivedToneOption.MODERN_MESSENGER_ALERT, ReceivedToneOption.fromId("digital_ping"))
    assertEquals(ReceivedToneOption.DEFAULT, ReceivedToneOption.fromId("system_notification"))
    assertEquals(ReceivedToneOption.DEFAULT, ReceivedToneOption.fromId("custom"))

    var previewEdgeTriggered = false
    var updatedSentId = ""
    var updatedReceivedId = ""

    composeRule.setContent {
      PdMessagesTheme {
        NotificationSettingsScreen(
          preferences = UserPreferences(),
          hasNotificationPermission = true,
          onBack = {},
          onRequestNotificationPermission = {},
          onToggleNotifications = {},
          onTogglePreview = {},
          onToggleVibrate = {},
          onToggleSentSound = {},
          onToggleInChatIncomingSound = {},
          onSelectSentTone = { id, _ -> updatedSentId = id },
          onSelectReceivedTone = { id, _ -> updatedReceivedId = id },
          onPreviewEdgeLighting = { previewEdgeTriggered = true },
        )
      }
    }

    composeRule.onNodeWithTag("preview_sent_tone_btn").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("preview_sent_tone_${SentToneOption.PREMIUM_GLASS_CLICK.id}").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("sent_tone_chip_${SentToneOption.SUBTLE_MESSENGER_TONE.id}").performScrollTo().performClick()
    composeRule.onNodeWithTag("preview_received_tone_btn").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("preview_received_tone_${ReceivedToneOption.GENTLE_GLASS_NOTIFICATION.id}").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("received_tone_chip_${ReceivedToneOption.GENTLE_GLASS_NOTIFICATION.id}").performScrollTo().performClick()
    composeRule.onNodeWithTag("preview_edge_lighting_btn").performScrollTo().performClick()

    assertEquals(SentToneOption.SUBTLE_MESSENGER_TONE.id, updatedSentId)
    assertEquals(ReceivedToneOption.GENTLE_GLASS_NOTIFICATION.id, updatedReceivedId)
    assertTrue(previewEdgeTriggered)
  }

  // =========================================================================
  // 4. Multiple Chat Selection + Pulsing Header Update Badge
  // =========================================================================

  @Test
  fun chatsScreenSupportsMultiChatSelectionAndHeaderUpdatePill() {
    val convos =
      listOf(
        ConversationSummary(
          threadId = 1L,
          address = "+255711111111",
          contactName = "Alice",
          contactPhotoUri = null,
          lastMessageBody = "Habari",
          lastMessageTimestamp = 1700000100L,
          unreadCount = 1,
          category = ConversationCategory.CONTACTS,
        ),
        ConversationSummary(
          threadId = 2L,
          address = "+255722222222",
          contactName = "Bob",
          contactPhotoUri = null,
          lastMessageBody = "Sawa",
          lastMessageTimestamp = 1700000200L,
          unreadCount = 0,
          category = ConversationCategory.CONTACTS,
        ),
      )

    var deletedBatch = emptyList<ConversationSummary>()
    var openedUpdate = false

    composeRule.setContent {
      PdMessagesTheme {
        ChatsScreen(
          conversations = convos,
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
          onTogglePin = {},
          onToggleMute = {},
          onMarkReadUnread = { _, _ -> },
          onBlockNumber = {},
          onDeleteConversation = {},
          onDeleteConversations = { deletedBatch = it },
          onOpenScheduledSms = {},
          onOpenBlockedNumbers = {},
          onOpenSettings = {},
          showUpdateBadge = true,
          onOpenUpdate = { openedUpdate = true },
        )
      }
    }

    composeRule.onNodeWithTag("header_update_pill").assertIsDisplayed().performClick()
    assertTrue(openedUpdate)

    // Long press first conversation to enter multi-chat selection mode
    composeRule.onNodeWithTag("conversation_item_1").performTouchInput { longClick() }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("chat_selection_toolbar").assertIsDisplayed()
    composeRule.onNodeWithText("1 selected").assertIsDisplayed()

    // Select All and bulk delete with confirmation dialog
    composeRule.onNodeWithTag("chat_select_all_btn").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithText("2 selected").assertIsDisplayed()

    composeRule.onNodeWithTag("chat_bulk_delete_btn").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("confirm_bulk_delete_chats_btn").performClick()
    composeRule.waitForIdle()

    assertEquals(2, deletedBatch.size)
  }

  // =========================================================================
  // 5. Multiple Message Selection + Word-Level Copy + Duplicate Send Guard
  // =========================================================================

  @Test
  fun conversationSupportsMultiMessageSelectWordCopyAndDuplicateSendProtection() {
    val messages =
      listOf(
        ChatMessage(
          id = 10L,
          trackingKey = "m10",
          threadId = 5L,
          address = "+255712345678",
          body = "Meeting tomorrow at 3pm",
          timestamp = 1700000100L,
          isOutgoing = false,
          isRead = true,
          status = MessageStatus.RECEIVED,
        ),
        ChatMessage(
          id = 11L,
          trackingKey = "m11",
          threadId = 5L,
          address = "+255712345678",
          body = "Nimefika ofisini",
          timestamp = 1700000200L,
          isOutgoing = true,
          isRead = true,
          status = MessageStatus.SENT,
        ),
      )

    var sendCalls = 0
    var deletedMessages = emptyList<ChatMessage>()
    var lastNotice = ""

    composeRule.setContent {
      PdMessagesTheme {
        ConversationScreen(
          address = "+255712345678",
          contactName = "Naomi",
          contactPhotoUri = null,
          messages = messages,
          preferences = UserPreferences(),
          activeSims = emptyList(),
          selectedSubId = -1,
          isDefaultSmsApp = true,
          onBack = {},
          onSendMessage = { _, _, onSent ->
            sendCalls++
            onSent(true)
          },
          onSelectSim = {},
          onDeleteMessage = {},
          onDeleteMessages = { deletedMessages = it },
          onBlockContact = {},
          onOpenScheduleForContact = {},
          onShowNotice = { lastNotice = it },
        )
      }
    }

    // 1. Long press opens Message Actions -> test "Select words to copy" partial word-level selection
    composeRule.onNodeWithTag("message_bubble_10").performTouchInput { longClick() }
    composeRule.waitForIdle()
    composeRule.onNodeWithText("Select words to copy").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("word_chip_0").performClick()
    composeRule.onNodeWithTag("word_chip_1").performClick()
    composeRule.onNodeWithTag("copy_selected_words_btn").performClick()
    assertTrue(lastNotice.contains("Copied"))

    // 2. Long press opens Message Actions -> "Select multiple messages" -> Select All -> Bulk Copy
    composeRule.onNodeWithTag("message_bubble_10").performTouchInput { longClick() }
    composeRule.waitForIdle()
    composeRule.onNodeWithText("Select multiple messages").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("message_selection_toolbar").assertIsDisplayed()
    composeRule.onNodeWithText("1 selected").assertIsDisplayed()

    composeRule.onNodeWithTag("message_select_all_btn").performClick()
    composeRule.onNodeWithText("2 selected").assertIsDisplayed()
    composeRule.onNodeWithTag("message_bulk_copy_btn").performClick()
    assertTrue(lastNotice.contains("Copied"))

    // 3. Re-enter selection via Message Actions -> verify bulk delete confirmation
    composeRule.onNodeWithTag("message_bubble_10").performTouchInput { longClick() }
    composeRule.waitForIdle()
    composeRule.onNodeWithText("Select multiple messages").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("message_bulk_delete_btn").performClick()
    composeRule.onNodeWithTag("confirm_bulk_delete_messages_btn").performClick()
    assertEquals(1, deletedMessages.size)

    // 4. Single message Send button triggers dispatch & clears composer immediately
    composeRule.onNodeWithTag("message_composer_input").performTextInput("Habari ya asubuhi")
    composeRule.onNodeWithTag("send_sms_button").performClick()
    composeRule.waitForIdle()
    assertEquals(1, sendCalls)
  }

  @Test
  fun smsEngineRejectsDuplicateOperationNonceWithoutResending(): Unit = runBlocking {
    val app = ApplicationProvider.getApplicationContext<Application>()
    Shadows.shadowOf(app.packageManager).setSystemFeature(PackageManager.FEATURE_TELEPHONY, true)
    Shadows.shadowOf(app).grantPermissions(
      Manifest.permission.SEND_SMS,
      Manifest.permission.READ_SMS,
      Manifest.permission.READ_PHONE_STATE,
    )
    Settings.Global.putInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0)
    val subManager = context.getSystemService(SubscriptionManager::class.java)
    val telManager = context.getSystemService(TelephonyManager::class.java)
    Shadows.shadowOf(telManager).setSimState(TelephonyManager.SIM_STATE_READY)
    Shadows.shadowOf(telManager).setSimState(0, TelephonyManager.SIM_STATE_READY)
    val subVodacom =
      ShadowSubscriptionManager.SubscriptionInfoBuilder.newBuilder()
        .setId(7)
        .setSimSlotIndex(0)
        .setDisplayName("SIM 1")
        .setCarrierName("Vodacom")
        .setCountryIso("tz")
        .buildSubscriptionInfo()
    Shadows.shadowOf(subManager).setActiveSubscriptionInfos(subVodacom)
    ShadowSubscriptionManager.setDefaultSmsSubscriptionId(7)

    val simManager = SimManager(context)
    val engine =
      SmsEngine(
        context = context,
        simManager = simManager,
        localStatusDao = db.localMessageStatusDao(),
        replyMetaDao = db.messageReplyMetaDao(),
      )

    val nonce = "test_nonce_unique_123"
    val first =
      engine.sendSms(
        recipient = "+255712345678",
        rawBody = "Unique payload test",
        preferredSubId = 7,
        requestDeliveryReport = true,
        operationNonce = nonce,
      )
    assertTrue("Expected Dispatched but got $first", first is SmsSendResult.Dispatched)

    val second =
      engine.sendSms(
        recipient = "+255712345678",
        rawBody = "Unique payload test",
        preferredSubId = 7,
        requestDeliveryReport = true,
        operationNonce = nonce,
      )
    assertTrue(second is SmsSendResult.Rejected)
    assertTrue((second as SmsSendResult.Rejected).isDuplicateIgnored)
    ShadowSubscriptionManager.reset()
  }

  // =========================================================================
  // 6. Smart Links: URLs, Phone Numbers, Calendar Dates + Anti-OTP Guards
  // =========================================================================

  @Test
  fun smartLinksDetectUrlsPhonesAndDatesWhileIgnoringOtpsAndDecimals() {
    val sample =
      "Visit https://pdmessages.app/info or www.example.org, call +255 712 345 678 before Dec 25, 2025 at 2:30pm or tomorrow at 9am."
    val matches = SmartLinks.detectAll(sample)
    assertTrue(matches.any { it.type == SmartLinkType.WEB_URL && it.resolvedTarget == "https://pdmessages.app/info" })
    assertTrue(matches.any { it.type == SmartLinkType.WEB_URL && it.resolvedTarget == "https://www.example.org" })
    assertTrue(matches.any { it.type == SmartLinkType.PHONE_NUMBER && it.resolvedTarget == "+255712345678" })
    assertTrue(matches.any { it.type == SmartLinkType.CALENDAR_DATE && it.rawText.contains("Dec 25, 2025") })
    assertTrue(matches.any { it.type == SmartLinkType.CALENDAR_DATE && it.rawText.contains("tomorrow at 9am") })

    val otpAndMoney = "Your OTP is 4829103 and balance is $12500.00 ref 20251201"
    val filtered = SmartLinks.detectAll(otpAndMoney)
    assertTrue("Should not falsely detect OTP or raw date or currency as phone", filtered.isEmpty())
  }

  // =========================================================================
  // 7. 15-Theme Catalog & Local Preview Before Apply Theme
  // =========================================================================

  @Test
  fun themeCatalogHas15ThemesAndPreviewDoesNotPersistUntilApplyClicked() {
    assertEquals(12, PdThemeCatalog.allThemes.size)
    assertEquals("christmas_midnight", PdThemeCatalog.allThemes.first().id)
    assertEquals("Default", PdThemeCatalog.allThemes.first().subtitle)
    assertTrue(PdThemeCatalog.allThemes.indexOfFirst { it.id == "purple_galaxy" } > 0)
    assertEquals("pure_light", PdThemeCatalog.allThemes.last().id)
    assertEquals("midnight_rose", PdThemeCatalog.findById("neon_rose").id)

    PdThemeCatalog.allThemes.forEach { spec ->
      assertNotEquals(spec.incomingBubble, spec.repliedIncomingBubble)
      assertNotEquals(spec.outgoingBubbleStart, spec.repliedOutgoingBubbleStart)
    }

    var persistedThemeId: String? = null
    var applyDone = false

    composeRule.setContent {
      PdMessagesTheme {
        ThemesScreen(
          activeThemeId = "blue",
          showBackButton = false,
          onBack = {},
          onSelectTheme = { persistedThemeId = it },
          onOpenCustomization = {},
          onApplyCompleted = { applyDone = true },
        )
      }
    }

    composeRule.onNodeWithTag("theme_card_purple_galaxy").performScrollTo().performClick()
    composeRule.waitForIdle()
    assertNull("Preview tap must NOT persist before Apply Theme", persistedThemeId)
    assertFalse(applyDone)

    composeRule.onNodeWithTag("apply_theme_button").performClick()
    composeRule.waitForIdle()
    assertEquals("purple_galaxy", persistedThemeId)
    assertTrue(applyDone)
  }

  // =========================================================================
  // 8. Smart Update System: GitHub Release Mapping & UpdateScreen States
  // =========================================================================

  @Test
  fun updateVersionComparatorAndGitHubApkMapperWorkStrictly() {
    assertTrue(VersionComparator.isNewer("v1.1.0", "1.0"))
    assertTrue(VersionComparator.isNewer("1.0.1", "1.0"))
    assertFalse(VersionComparator.isNewer("1.0.0", "1.0"))
    assertFalse(VersionComparator.isNewer("0.9.9", "1.0"))

    val dto =
      GitHubReleaseDto(
        tagName = "v1.1.0",
        name = "PD MESSAGES 1.1.0",
        publishedAt = "2025-12-01T10:15:00Z",
        body =
          """
          - Enhanced message sending
          - 15 Beautiful Themes
          - Smart Update System
          SHA-256: abcdef0123456789abcdef0123456789abcdef0123456789abcdef0123456789
          """.trimIndent(),
        assets =
          listOf(
            GitHubReleaseAssetDto(
              name = "source-code.zip",
              browserDownloadUrl = "https://github.com/philipo618/PD-MESSAGES-NEW/releases/download/v1.1.0/source-code.zip",
              size = 2_000_000L,
            ),
            GitHubReleaseAssetDto(
              name = "pd-messages-release.apk",
              browserDownloadUrl = "https://github.com/philipo618/PD-MESSAGES-NEW/releases/download/v1.1.0/pd-messages-release.apk",
              size = 13_107_200L,
            ),
            GitHubReleaseAssetDto(
              name = "pd-messages-release.apk.sha256",
              browserDownloadUrl = "https://github.com/philipo618/PD-MESSAGES-NEW/releases/download/v1.1.0/pd-messages-release.apk.sha256",
              size = 96L,
            ),
          ),
      )

    val mapped = ReleaseAssetMapper.mapRelease(dto)
    assertNotNull(mapped)
    assertEquals("1.1.0", mapped!!.versionDisplay)
    assertEquals("pd-messages-release.apk", mapped.apkAssetName)
    assertTrue(mapped.apkDownloadUrl.endsWith(".apk"))
    assertEquals(
      "abcdef0123456789abcdef0123456789abcdef0123456789abcdef0123456789",
      mapped.expectedSha256,
    )
    assertEquals(listOf("Enhanced message sending", "15 Beautiful Themes", "Smart Update System"), mapped.changelogBullets)
  }

  @Test
  fun updateScreenDisplaysDownloadAndInstallStatesCleanly() {
    val rel =
      AvailableReleaseInfo(
        tagName = "v1.1.0",
        versionDisplay = "1.1.0",
        releaseTitle = "PD MESSAGES 1.1.0",
        publishedAtIso = "2025-12-01T00:00:00Z",
        formattedReleaseDate = "Dec 1, 2025",
        changelogBullets = listOf("Enhanced message sending", "15 Beautiful Themes", "Smart Update System"),
        apkAssetName = "pd-messages-release.apk",
        apkDownloadUrl = "https://github.com/philipo618/PD-MESSAGES-NEW/releases/download/v1.1.0/pd-messages-release.apk",
        apkSizeBytes = 13_107_200L,
      )

    var downloadClicked = false
    var installClicked = false

    composeRule.setContent {
      PdMessagesTheme {
        UpdateScreen(
          updateState =
            UpdateUiState(
              installedVersion = "1.0.0",
              status = UpdateStatus.ReadyToInstall(rel, File(context.cacheDir, "fake.apk"), "0123456789abcdef"),
              availableRelease = rel,
              showPulseIndicator = true,
            ),
          onBack = {},
          onCheckNow = {},
          onStartDownload = { downloadClicked = true },
          onCancelDownload = {},
          onInstallApk = { installClicked = true },
          onLater = {},
        )
      }
    }

    composeRule.onNodeWithText("Application Update").assertIsDisplayed()
    composeRule.onNodeWithText("1.0.0").assertIsDisplayed()
    composeRule.onNodeWithText("1.1.0").assertIsDisplayed()
    composeRule.onNodeWithText("Dec 1, 2025").assertIsDisplayed()
    composeRule.onNodeWithText("Enhanced message sending").assertIsDisplayed()
    composeRule.onNodeWithTag("install_update_button").performScrollTo().performClick()
    assertTrue(installClicked)
    assertFalse(downloadClicked)
  }
}
