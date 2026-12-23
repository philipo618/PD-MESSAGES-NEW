package com.example

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.telecom.CallAudioState
import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.audio.ReceivedToneOption
import com.example.data.contacts.ContactsRepository
import com.example.data.local.PdDatabase
import com.example.data.local.PreferencesRepository
import com.example.data.local.ThreadPreferenceEntity
import com.example.data.local.UserPreferences
import com.example.domain.ChatMessage
import com.example.domain.ConversationCategory
import com.example.domain.ConversationSummary
import com.example.domain.MessageStatus
import com.example.domain.ModernAvatarStyle
import com.example.telecom.AudioRouteHost
import com.example.telecom.CallBackgroundOption
import com.example.telecom.CallCardStyle
import com.example.telecom.CallControlAdapter
import com.example.telecom.CallController
import com.example.telecom.CallProximityManager
import com.example.telecom.CallRecordingCapability
import com.example.telecom.CallSessionSnapshot
import com.example.telecom.CallUiState
import com.example.telecom.ManagedCallState
import com.example.telephony.NotificationHelper
import com.example.telephony.PdDeepLinkParser
import com.example.telephony.PdLaunchTarget
import com.example.ui.components.AnimatedEmojiBubble
import com.example.ui.components.EdgeLightingOverlay
import com.example.ui.components.EdgeLightingPattern
import com.example.ui.components.EdgeLightingStyle
import com.example.ui.components.EmojiMessageDetector
import com.example.ui.screens.CallScreen
import com.example.ui.screens.CallSettingsScreen
import com.example.ui.screens.ChatsScreen
import com.example.ui.screens.ConversationScreen
import com.example.ui.screens.CustomizationScreen
import com.example.ui.screens.MainContainerScreen
import com.example.ui.screens.UpdateScreen
import com.example.ui.theme.FontStyleOption
import com.example.ui.theme.PdMessagesTheme
import com.example.ui.theme.PdThemeCatalog
import com.example.update.UpdateUiState
import java.io.File
import kotlinx.coroutines.flow.first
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
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xhdpi")
class V130MajorUpdateTest {

  @get:Rule val composeRule = createAndroidComposeRule<ComponentActivity>()

  private lateinit var context: Context

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    File(context.filesDir, "datastore").deleteRecursively()
    CallController.clearAllForTest()
  }

  @After
  fun tearDown() {
    CallController.clearAllForTest()
    File(context.filesDir, "datastore").deleteRecursively()
  }

  // =========================================================================
  // 1. Version Metadata & Non-Destructive Room Migration 7 -> 8
  // =========================================================================

  @Test
  fun versionMetadataIsBumpedToV130AndAppIdentityIsPreserved() {
    assertEquals("1.3.3", BuildConfig.VERSION_NAME)
    assertEquals(11, BuildConfig.VERSION_CODE)
    assertEquals("com.aistudio.pdmessages.pdxsmq", BuildConfig.APPLICATION_ID)
    assertEquals("PD MESSAGES", context.getString(R.string.app_name))
    assertEquals("Inbox", context.getString(R.string.nav_chats))
  }

  @Test
  fun roomMigration7To8PreservesV7ThreadPreferencesAndStoresSoundLabel(): Unit = runBlocking {
    val dbName = "pd_migration_7_8_test.db"
    context.deleteDatabase(dbName)

    val v7Callback =
      object : SupportSQLiteOpenHelper.Callback(7) {
        override fun onCreate(db: SupportSQLiteDatabase) {
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS thread_preferences (
              addressKey TEXT NOT NULL PRIMARY KEY,
              threadId INTEGER NOT NULL,
              isPinned INTEGER NOT NULL,
              isMuted INTEGER NOT NULL,
              isArchived INTEGER NOT NULL,
              customNotificationSoundUri TEXT,
              wallpaperId TEXT,
              customWallpaperPath TEXT,
              wallpaperDimAlpha REAL,
              wallpaperFitMode TEXT,
              isPdReactionCompatible INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS message_reply_meta (
              messageKey TEXT NOT NULL PRIMARY KEY,
              threadId INTEGER NOT NULL,
              replyToMessageId INTEGER NOT NULL,
              replyToSender TEXT NOT NULL,
              replyToSnippet TEXT NOT NULL,
              isPdProtocolReply INTEGER NOT NULL,
              createdAt INTEGER NOT NULL
            )
            """.trimIndent()
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS local_message_status (
              trackingKey TEXT NOT NULL PRIMARY KEY,
              smsProviderId INTEGER NOT NULL,
              threadId INTEGER NOT NULL,
              address TEXT NOT NULL,
              displayBody TEXT NOT NULL,
              wireBody TEXT NOT NULL,
              timestamp INTEGER NOT NULL,
              isOutgoing INTEGER NOT NULL,
              status TEXT NOT NULL,
              subscriptionId INTEGER NOT NULL,
              errorDetail TEXT,
              deliveryTimestamp INTEGER,
              attachmentUri TEXT,
              attachmentMimeType TEXT,
              isMms INTEGER NOT NULL,
              totalParts INTEGER NOT NULL,
              sentPartsMask INTEGER NOT NULL,
              deliveredPartsMask INTEGER NOT NULL,
              isEmulatorSimulated INTEGER NOT NULL,
              simSlotIndex INTEGER NOT NULL,
              simDisplayLabel TEXT NOT NULL
            )
            """.trimIndent()
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS blocked_numbers (
              normalizedKey TEXT NOT NULL PRIMARY KEY,
              displayNumber TEXT NOT NULL,
              label TEXT NOT NULL,
              addedAt INTEGER NOT NULL
            )
            """.trimIndent()
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS filtered_messages (
              id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              senderAddress TEXT NOT NULL,
              normalizedKey TEXT NOT NULL,
              body TEXT NOT NULL,
              timestamp INTEGER NOT NULL,
              reason TEXT NOT NULL
            )
            """.trimIndent()
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS scheduled_sms (
              id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              recipientNumber TEXT NOT NULL,
              recipientName TEXT NOT NULL,
              body TEXT NOT NULL,
              scheduledAtMillis INTEGER NOT NULL,
              subscriptionId INTEGER NOT NULL,
              status TEXT NOT NULL,
              errorMessage TEXT,
              createdAt INTEGER NOT NULL
            )
            """.trimIndent()
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS contact_avatars (
              identityKey TEXT NOT NULL PRIMARY KEY,
              normalizedPhoneKey TEXT NOT NULL,
              contactLookupKey TEXT NOT NULL,
              contactId INTEGER NOT NULL,
              avatarType TEXT NOT NULL,
              builtinAvatarId TEXT,
              customImagePath TEXT,
              updatedAt INTEGER NOT NULL
            )
            """.trimIndent()
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS group_conversations (
              groupId TEXT NOT NULL PRIMARY KEY,
              name TEXT NOT NULL,
              avatarPath TEXT,
              deliveryMode TEXT NOT NULL,
              preferredSubId INTEGER NOT NULL,
              isPinned INTEGER NOT NULL,
              isMuted INTEGER NOT NULL,
              wallpaperId TEXT,
              customWallpaperPath TEXT,
              wallpaperDimAlpha REAL,
              wallpaperFitMode TEXT,
              carrierThreadId INTEGER NOT NULL,
              lastMessagePreview TEXT NOT NULL,
              lastMessageTimestamp INTEGER NOT NULL,
              unreadCount INTEGER NOT NULL,
              createdAt INTEGER NOT NULL,
              updatedAt INTEGER NOT NULL
            )
            """.trimIndent()
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS group_members (
              id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              groupId TEXT NOT NULL,
              normalizedPhoneKey TEXT NOT NULL,
              phoneNumber TEXT NOT NULL,
              displayNameSnapshot TEXT NOT NULL,
              contactId INTEGER NOT NULL,
              contactLookupKey TEXT NOT NULL,
              addedAt INTEGER NOT NULL,
              FOREIGN KEY(groupId) REFERENCES group_conversations(groupId) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent()
          )
          db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_group_members_groupId_normalizedPhoneKey ON group_members (groupId, normalizedPhoneKey)")
          db.execSQL("CREATE INDEX IF NOT EXISTS index_group_members_normalizedPhoneKey ON group_members (normalizedPhoneKey)")
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS group_messages (
              messageId TEXT NOT NULL PRIMARY KEY,
              groupId TEXT NOT NULL,
              body TEXT NOT NULL,
              deliveryMode TEXT NOT NULL,
              isOutgoing INTEGER NOT NULL,
              senderAddress TEXT NOT NULL,
              senderName TEXT NOT NULL,
              timestamp INTEGER NOT NULL,
              subscriptionId INTEGER NOT NULL,
              simDisplayLabel TEXT NOT NULL,
              attachmentUri TEXT,
              attachmentMimeType TEXT,
              totalRecipients INTEGER NOT NULL,
              overallStatus TEXT NOT NULL,
              note TEXT,
              FOREIGN KEY(groupId) REFERENCES group_conversations(groupId) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent()
          )
          db.execSQL("CREATE INDEX IF NOT EXISTS index_group_messages_groupId_timestamp ON group_messages (groupId, timestamp)")
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS group_message_recipients (
              id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              messageId TEXT NOT NULL,
              groupId TEXT NOT NULL,
              normalizedPhoneKey TEXT NOT NULL,
              recipientNumber TEXT NOT NULL,
              recipientName TEXT NOT NULL,
              trackingKey TEXT NOT NULL,
              status TEXT NOT NULL,
              errorDetail TEXT,
              deliveryTimestamp INTEGER,
              retryCount INTEGER NOT NULL,
              FOREIGN KEY(messageId) REFERENCES group_messages(messageId) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent()
          )
          db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_group_message_recipients_messageId_normalizedPhoneKey ON group_message_recipients (messageId, normalizedPhoneKey)")
          db.execSQL("CREATE INDEX IF NOT EXISTS index_group_message_recipients_trackingKey ON group_message_recipients (trackingKey)")
          db.execSQL("CREATE INDEX IF NOT EXISTS index_group_message_recipients_groupId ON group_message_recipients (groupId)")
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS multiple_text_operations (
              operationId TEXT NOT NULL PRIMARY KEY,
              body TEXT NOT NULL,
              subscriptionId INTEGER NOT NULL,
              simDisplayLabel TEXT NOT NULL,
              requestDeliveryReport INTEGER NOT NULL,
              createdAt INTEGER NOT NULL,
              totalRecipients INTEGER NOT NULL,
              isCancelled INTEGER NOT NULL,
              isCompleted INTEGER NOT NULL
            )
            """.trimIndent()
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS multiple_text_recipients (
              id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              operationId TEXT NOT NULL,
              normalizedPhoneKey TEXT NOT NULL,
              recipientNumber TEXT NOT NULL,
              recipientName TEXT NOT NULL,
              trackingKey TEXT NOT NULL,
              status TEXT NOT NULL,
              errorDetail TEXT,
              deliveryTimestamp INTEGER,
              retryCount INTEGER NOT NULL,
              FOREIGN KEY(operationId) REFERENCES multiple_text_operations(operationId) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent()
          )
          db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_multiple_text_recipients_operationId_normalizedPhoneKey ON multiple_text_recipients (operationId, normalizedPhoneKey)")
          db.execSQL("CREATE INDEX IF NOT EXISTS index_multiple_text_recipients_trackingKey ON multiple_text_recipients (trackingKey)")
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS message_reactions (
              id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              eventId TEXT NOT NULL,
              messageTrackingKey TEXT NOT NULL,
              messageProviderId INTEGER NOT NULL DEFAULT -1,
              threadId INTEGER NOT NULL DEFAULT -1,
              addressKey TEXT NOT NULL,
              reactorKey TEXT NOT NULL,
              reactorName TEXT NOT NULL,
              emoji TEXT NOT NULL,
              isFromMe INTEGER NOT NULL,
              targetPreview TEXT NOT NULL DEFAULT '',
              timestamp INTEGER NOT NULL,
              sourceProtocol TEXT NOT NULL DEFAULT 'LOCAL',
              deliveryState TEXT NOT NULL DEFAULT 'LOCAL'
            )
            """.trimIndent()
          )
          db.execSQL("CREATE INDEX IF NOT EXISTS index_message_reactions_addressKey_messageTrackingKey ON message_reactions (addressKey, messageTrackingKey)")
          db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_message_reactions_eventId ON message_reactions (eventId)")

          db.execSQL(
            """
            INSERT INTO thread_preferences (addressKey, threadId, isPinned, isMuted, isArchived, customNotificationSoundUri, wallpaperId)
            VALUES ('712345678', 55, 1, 0, 0, 'content://media/external/audio/99', 'midnight')
            """.trimIndent()
          )
        }

        override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
      }

    val rawHelper =
      FrameworkSQLiteOpenHelperFactory().create(
        SupportSQLiteOpenHelper.Configuration.builder(context)
          .name(dbName)
          .callback(v7Callback)
          .build()
      )
    rawHelper.writableDatabase.close()
    rawHelper.close()

    val migratedDb =
      Room.databaseBuilder(context, PdDatabase::class.java, dbName)
        .addMigrations(
          PdDatabase.MIGRATION_1_2,
          PdDatabase.MIGRATION_2_3,
          PdDatabase.MIGRATION_3_4,
          PdDatabase.MIGRATION_4_5,
          PdDatabase.MIGRATION_5_6,
          PdDatabase.MIGRATION_6_7,
          PdDatabase.MIGRATION_7_8,
          PdDatabase.MIGRATION_8_9,
          PdDatabase.MIGRATION_9_10,
        )
        .allowMainThreadQueries()
        .build()

    val dao = migratedDb.threadPreferenceDao()
    val preserved = dao.getByKey("712345678")
    assertNotNull(preserved)
    assertTrue(preserved!!.isPinned)
    assertEquals("content://media/external/audio/99", preserved.customNotificationSoundUri)
    assertNull(preserved.customNotificationSoundLabel)

    dao.setCustomNotificationSound(
      addressKey = "712345678",
      threadId = 55L,
      soundUri = "builtin:minimal_digital_bell",
      soundLabel = "Minimal Digital Bell",
    )
    val updated = dao.getByKey("712345678")
    assertEquals("builtin:minimal_digital_bell", updated?.customNotificationSoundUri)
    assertEquals("Minimal Digital Bell", updated?.customNotificationSoundLabel)

    migratedDb.close()
    context.deleteDatabase(dbName)
  }

  // =========================================================================
  // 2. Telecom Calling State, Controls, Recording Honesty & Proximity Gating
  // =========================================================================

  private class FakeCallAdapter(
    override val callId: String,
    var state: ManagedCallState,
    var connectTimeMillis: Long = 0L,
    var canHold: Boolean = true,
    var canSwap: Boolean = true,
    var canMerge: Boolean = false,
  ) : CallControlAdapter {
    var answered = false
    var disconnected = false
    var held = false
    var swapped = false
    val dtmfPlayed = mutableListOf<Char>()

    override fun answer() {
      answered = true
      state = ManagedCallState.ACTIVE
      if (connectTimeMillis <= 0L) connectTimeMillis = System.currentTimeMillis()
      CallController.notifyAdapterUpdatedForTest()
    }

    override fun rejectOrDisconnect() {
      disconnected = true
      state = ManagedCallState.DISCONNECTED
      CallController.notifyAdapterUpdatedForTest()
    }

    override fun hold() {
      held = true
      state = ManagedCallState.HOLDING
      CallController.notifyAdapterUpdatedForTest()
    }

    override fun unhold() {
      held = false
      state = ManagedCallState.ACTIVE
      CallController.notifyAdapterUpdatedForTest()
    }

    override fun swapWithOther() {
      swapped = true
      CallController.notifyAdapterUpdatedForTest()
    }

    override fun conferenceWith(other: CallControlAdapter) = Unit

    override fun playDtmfTone(digit: Char) {
      dtmfPlayed.add(digit)
    }

    override fun stopDtmfTone() = Unit

    override fun snapshot(context: Context, contactsRepo: ContactsRepository?): CallSessionSnapshot =
      CallSessionSnapshot(
        callId = callId,
        state = state,
        phoneNumber = "+255714892341",
        contactDisplayName = "James Mwangi",
        contactPhotoUri = null,
        carrierName = "HALOTEL",
        signalLevel = 3,
        connectTimeMillis = if (state == ManagedCallState.ACTIVE) connectTimeMillis else 0L,
        canHold = canHold,
        canSwap = canSwap,
        canMerge = canMerge,
      )
  }

  @Test
  fun callControllerEnforcesActiveOnlyTimerMuteSpeakerHoldDtmfAndProximityGating() {
    CallController.initialize(context, ContactsRepository(context))
    var lastMuted = false
    var lastRoute = CallAudioState.ROUTE_EARPIECE
    CallController.attachAudioHost(
      object : AudioRouteHost {
        override fun setMutedState(muted: Boolean) {
          lastMuted = muted
        }

        override fun setAudioRouteState(route: Int) {
          lastRoute = route
        }
      }
    )

    val adapter = FakeCallAdapter(callId = "c1", state = ManagedCallState.DIALING)
    CallController.addAdapterForTest(adapter)

    // Before ACTIVE: timer must stay 0L, proximity enabled on earpiece
    var ui = CallController.uiState.value
    assertEquals(ManagedCallState.DIALING, ui.primaryCall?.state)
    assertEquals(0L, ui.primaryCall?.connectTimeMillis)
    assertTrue(ui.shouldUseProximitySensor)
    assertTrue(ui.recordingCapability is CallRecordingCapability.Unsupported)

    // Transition to ACTIVE
    adapter.state = ManagedCallState.ACTIVE
    adapter.connectTimeMillis = System.currentTimeMillis() - 42_000L
    CallController.notifyAdapterUpdatedForTest()
    ui = CallController.uiState.value
    assertEquals(ManagedCallState.ACTIVE, ui.primaryCall?.state)
    assertTrue((ui.primaryCall?.connectTimeMillis ?: 0L) > 0L)
    assertTrue(ui.shouldUseProximitySensor)

    // Speaker toggles proximity sensor OFF
    CallController.toggleSpeaker()
    ui = CallController.uiState.value
    assertTrue(ui.isSpeakerOn)
    assertEquals(CallAudioState.ROUTE_SPEAKER, lastRoute)
    assertFalse(ui.shouldUseProximitySensor)

    // Mute, Hold, DTMF
    CallController.toggleMute()
    assertTrue(lastMuted)
    assertTrue(CallController.uiState.value.isMuted)

    CallController.toggleHoldPrimaryCall()
    assertTrue(adapter.held)
    assertEquals(ManagedCallState.HOLDING, CallController.uiState.value.primaryCall?.state)

    CallController.playDtmf('5')
    assertEquals(listOf('5'), adapter.dtmfPlayed)

    // Bluetooth / Headset disables proximity; proximity manager releases cleanly
    CallController.selectAudioRoute(CallAudioState.ROUTE_BLUETOOTH)
    assertFalse(CallController.uiState.value.shouldUseProximitySensor)
    val proxManager = CallProximityManager(context)
    proxManager.updateForCallState(false)
    assertFalse(proxManager.isWakeLockHeld)

    // Disconnect call clears proximity requirement
    CallController.rejectOrEndPrimaryCall()
    assertTrue(adapter.disconnected)
    assertFalse(CallController.uiState.value.shouldUseProximitySensor)
  }

  @Test
  fun callScreenRendersTimerOnlyWhenActiveAndShowsHonestRecordingDisclosure() {
    val activeSnapshot =
      CallSessionSnapshot(
        callId = "c_ui",
        state = ManagedCallState.ACTIVE,
        phoneNumber = "+255714892341",
        contactDisplayName = "James Mwangi",
        contactPhotoUri = null,
        carrierName = "HALOTEL",
        signalLevel = 3,
        connectTimeMillis = System.currentTimeMillis() - 12_000L,
        canHold = true,
        canSwap = false,
        canMerge = false,
      )

    composeRule.setContent {
      PdMessagesTheme {
        CallScreen(
          callState = CallUiState(primaryCall = activeSnapshot),
          preferences = UserPreferences(),
          contacts = emptyList(),
          onAnswerCall = {},
          onRejectOrEndCall = {},
          onToggleHold = {},
          onToggleMute = {},
          onToggleSpeaker = {},
          onSelectAudioRoute = {},
          onSwapCalls = {},
          onMergeCalls = {},
          onPlayDtmf = {},
          onStopDtmf = {},
          onDialAdditionalNumber = {},
          onOpenSystemDialer = {},
          onClearStatusMessage = {},
          onDismissCallScreen = {},
        )
      }
    }

    composeRule.waitForIdle()
    composeRule.onNodeWithText("James Mwangi").assertIsDisplayed()
    composeRule.onNodeWithText("HALOTEL • +255714892341").assertIsDisplayed()
    // Fake call recording button was intentionally removed; verify real supported controls exist
    composeRule.onNodeWithTag("call_btn_record").assertDoesNotExist()
    composeRule.onNodeWithTag("call_btn_speaker").assertIsDisplayed()
    composeRule.onNodeWithTag("call_btn_hold").assertIsDisplayed()
    composeRule.onNodeWithTag("call_btn_mute").assertIsDisplayed()
    composeRule.onNodeWithTag("call_btn_end").assertIsDisplayed()
  }

  // =========================================================================
  // 3. Customizable Edge Lighting Preferences & Reduced Motion Safety
  // =========================================================================

  @Test
  fun edgeLightingPreferencesPersistAndRenderSafelyUnderReducedMotion(): Unit = runBlocking {
    val repo = PreferencesRepository(context)
    repo.updateEdgeLightingStyle(EdgeLightingStyle.RAINBOW.id)
    repo.updateEdgeLightingPattern(EdgeLightingPattern.DOUBLE_ORBIT.id)
    repo.updateEdgeLightingDuration(9)
    repo.updateEdgeLightingSpeed(1.5f)
    repo.updateEdgeLightingIntensity(0.7f)
    repo.updateCallEdgeLightingEnabled(true)

    val prefs = repo.preferencesFlow.first()
    assertEquals(EdgeLightingStyle.RAINBOW.id, prefs.edgeLightingStyle)
    assertEquals(EdgeLightingPattern.DOUBLE_ORBIT.id, prefs.edgeLightingPatternId)
    assertEquals(9, prefs.edgeLightingDurationSec)
    assertEquals(1.5f, prefs.edgeLightingSpeed, 0.01f)
    assertEquals(0.7f, prefs.edgeLightingIntensity, 0.01f)
    assertTrue(prefs.callEdgeLightingEnabled)

    Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
    composeRule.setContent {
      PdMessagesTheme {
        EdgeLightingOverlay(
          triggerKey = 1L,
          enabled = true,
          styleId = prefs.edgeLightingStyle,
          patternId = prefs.edgeLightingPatternId,
          durationSec = prefs.edgeLightingDurationSec,
          speed = prefs.edgeLightingSpeed,
          intensity = prefs.edgeLightingIntensity,
          continuous = true,
        )
      }
    }
    composeRule.waitForIdle()
  }

  // =========================================================================
  // 4. Reference A ChatsScreen Wordmark, Pulse & All 5 Category Tabs
  // =========================================================================

  @Test
  fun chatsScreenShowsReferenceAWordmarkPulseAndAllFiveCategories() {
    var selectedCat: ConversationCategory? = null
    var updateClicked = false
    composeRule.setContent {
      PdMessagesTheme {
        ChatsScreen(
          conversations =
            listOf(
              ConversationSummary(
                threadId = 1L,
                address = "+255712345678",
                contactName = "John Mwangi",
                contactPhotoUri = null,
                lastMessageBody = "hahaha nzuri sana",
                lastMessageTimestamp = System.currentTimeMillis(),
                unreadCount = 2,
                category = ConversationCategory.CONTACTS,
                isSavedContact = true,
              )
            ),
          selectedCategory = ConversationCategory.ALL,
          searchQuery = "",
          hasSmsPermissions = true,
          isDefaultSmsApp = true,
          onSelectCategory = { selectedCat = it },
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
          onOpenScheduledSms = {},
          onOpenBlockedNumbers = {},
          onOpenSettings = {},
          showUpdateBadge = true,
          onOpenUpdate = { updateClicked = true },
        )
      }
    }

    composeRule.waitForIdle()
    composeRule.onNodeWithText("PD MESSAGES").assertIsDisplayed()
    composeRule.onNodeWithTag("header_update_pill").assertIsDisplayed()
    composeRule.onNodeWithTag("category_tab_all").assertIsDisplayed()
    composeRule.onNodeWithTag("category_tab_unread").assertIsDisplayed()
    composeRule.onNodeWithTag("category_tab_contacts").assertIsDisplayed()
    composeRule.onNodeWithTag("category_tab_groups").assertIsDisplayed()
    composeRule.onNodeWithTag("category_tab_transactions").assertIsDisplayed()

    composeRule.onNodeWithTag("category_tab_transactions").performClick()
    assertEquals(ConversationCategory.TRANSACTIONS, selectedCat)

    composeRule.onNodeWithTag("header_update_pill").performClick()
    assertTrue(updateClicked)
  }

  // =========================================================================
  // 5. Animated Standalone Emoji Detection & Bubble Rendering
  // =========================================================================

  @Test
  fun emojiDetectorAccepts1To3StandaloneEmojisIncludingZwjAndRejectsMixedOr4Plus() {
    assertEquals(listOf("🔥"), EmojiMessageDetector.parseStandaloneEmojis("🔥"))
    assertEquals(listOf("❤️", "👍"), EmojiMessageDetector.parseStandaloneEmojis("❤️👍"))
    assertEquals(listOf("🎉", "🥳", "✨"), EmojiMessageDetector.parseStandaloneEmojis("🎉 🥳 ✨"))
    assertEquals(listOf("👨‍👩‍👧‍👦"), EmojiMessageDetector.parseStandaloneEmojis("👨‍👩‍👧‍👦"))
    assertEquals(listOf("👋🏽"), EmojiMessageDetector.parseStandaloneEmojis("👋🏽"))
    assertEquals(listOf("🇹🇿"), EmojiMessageDetector.parseStandaloneEmojis("🇹🇿"))
    assertEquals(listOf("1️⃣"), EmojiMessageDetector.parseStandaloneEmojis("1️⃣"))

    assertNull(EmojiMessageDetector.parseStandaloneEmojis(""))
    assertNull(EmojiMessageDetector.parseStandaloneEmojis("Hello 🔥"))
    assertNull(EmojiMessageDetector.parseStandaloneEmojis("😀😁😂🤣"))
    assertNull(EmojiMessageDetector.parseStandaloneEmojis("123"))
  }

  @Test
  fun animatedEmojiBubbleRendersStandaloneEmojisAndRespectsReducedMotion() {
    Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
    composeRule.setContent {
      PdMessagesTheme {
        AnimatedEmojiBubble(
          emojis = listOf("🔥", "❤️"),
          isOutgoing = true,
          testTagPrefix = "msg",
          messageTagId = "901",
          onClick = {},
          onLongClick = {},
          footerContent = {},
        )
      }
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("msg_901").assertIsDisplayed()
    composeRule.onNodeWithTag("animated_emoji_content_901", useUnmergedTree = true).assertIsDisplayed()
  }

  // =========================================================================
  // 6. Global & Per-Conversation Notification Sound Resolution + Channels
  // =========================================================================

  @Test
  fun notificationHelperResolvesThreadOverridesAndCreatesPerSoundChannelOnApi26Plus() {
    val globalPrefs =
      UserPreferences(
        receivedToneId = ReceivedToneOption.WARM_MESSAGE_ARRIVAL.id,
        receivedToneCustomUri = "",
        receivedToneCustomLabel = "",
      )

    // Without override -> global fallback
    val fallback = NotificationHelper.resolveEffectiveIncomingSound(globalPrefs, null)
    assertEquals(ReceivedToneOption.WARM_MESSAGE_ARRIVAL.id, fallback.toneId)
    assertFalse(fallback.isConversationOverride)

    // Built-in per-conversation override
    val threadBuiltin =
      ThreadPreferenceEntity(
        addressKey = "712345678",
        threadId = 10L,
        customNotificationSoundUri = "builtin:${ReceivedToneOption.MINIMAL_DIGITAL_BELL.id}",
        customNotificationSoundLabel = "Minimal Digital Bell",
      )
    val builtInRes = NotificationHelper.resolveEffectiveIncomingSound(globalPrefs, threadBuiltin)
    assertEquals(ReceivedToneOption.MINIMAL_DIGITAL_BELL.id, builtInRes.toneId)
    assertTrue(builtInRes.isConversationOverride)
    assertEquals("Minimal Digital Bell", builtInRes.displayLabel)

    // Custom storage URI override
    val threadStorage =
      ThreadPreferenceEntity(
        addressKey = "712345678",
        threadId = 10L,
        customNotificationSoundUri = "content://media/external/audio/44",
        customNotificationSoundLabel = "Morning Chime.mp3",
      )
    val storageRes = NotificationHelper.resolveEffectiveIncomingSound(globalPrefs, threadStorage)
    assertEquals(ReceivedToneOption.CUSTOM_STORAGE_ID, storageRes.toneId)
    assertEquals("content://media/external/audio/44", storageRes.customUri)
    assertEquals("Morning Chime.mp3", storageRes.displayLabel)
    assertTrue(storageRes.isConversationOverride)

    // Channel resolution preserves CHANNEL_INCOMING_SMS when default/blank, creates custom sound channel otherwise
    val defaultChannel =
      NotificationHelper.resolveOrCreateSoundChannelId(
        context = context,
        soundEnabled = true,
        onlyAlertOnce = false,
        vibrate = true,
        toneId = "",
        customToneUri = "",
      )
    assertEquals(NotificationHelper.CHANNEL_INCOMING_SMS, defaultChannel)

    val customChannel =
      NotificationHelper.resolveOrCreateSoundChannelId(
        context = context,
        soundEnabled = true,
        onlyAlertOnce = false,
        vibrate = true,
        toneId = ReceivedToneOption.MINIMAL_DIGITAL_BELL.id,
        customToneUri = "",
      )
    assertNotEquals(NotificationHelper.CHANNEL_INCOMING_SMS, customChannel)
    assertTrue(customChannel.startsWith("pd_incoming_sms_snd_"))
  }

  // =========================================================================
  // 7. Google Pixel Back-Button Compatibility & Conversation Sound Dialog
  // =========================================================================

  @Test
  fun conversationScreenBackHandlerDismissesOverlayFirstThenNavigatesBack() {
    var backCalls = 0
    val sampleMessages =
      (1L..25L).map { idx ->
        ChatMessage(
          id = idx,
          trackingKey = "trk_$idx",
          threadId = 1L,
          address = "+255712345678",
          body = if (idx == 25L) "🔥" else "Message #$idx",
          timestamp = 1_700_000_000_000L + idx * 1000L,
          isOutgoing = idx % 2L == 0L,
          isRead = true,
          status = MessageStatus.DELIVERED,
        )
      }

    composeRule.setContent {
      PdMessagesTheme {
        ConversationScreen(
          address = "+255712345678",
          contactName = "John Mwangi",
          contactPhotoUri = null,
          messages = sampleMessages,
          preferences = UserPreferences(),
          activeSims = emptyList(),
          selectedSubId = -1,
          isDefaultSmsApp = true,
          onBack = { backCalls++ },
          onSendMessage = { _, _, _ -> },
          onSelectSim = {},
          onDeleteMessage = {},
          onBlockContact = {},
          onOpenScheduleForContact = {},
          onShowNotice = {},
        )
      }
    }

    composeRule.waitForIdle()
    // Latest item (25 -> standalone emoji "🔥") is immediately visible at bottom without top-to-bottom scroll
    composeRule.onNodeWithTag("animated_emoji_content_25", useUnmergedTree = true).assertIsDisplayed()

    // Open overflow -> Notification Sound dialog
    composeRule.onNodeWithTag("conversation_more_btn").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithText("Notification & Chat Sounds").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("conv_sound_global_default").assertIsDisplayed()

    // Dismiss dialog via Done, then open attachment tray and press system Back: first Back closes tray, second calls onBack()
    composeRule.onNodeWithText("Done").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("composer_attach_btn").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("attachment_tray").assertIsDisplayed()

    composeRule.runOnUiThread {
      composeRule.activity.onBackPressedDispatcher.onBackPressed()
    }
    composeRule.waitForIdle()
    assertEquals(0, backCalls)

    composeRule.runOnUiThread {
      composeRule.activity.onBackPressedDispatcher.onBackPressed()
    }
    composeRule.waitForIdle()
    assertEquals(1, backCalls)
  }

  @Test
  fun secondaryScreensInvokeOnBackViaSystemBackDispatcher() {
    var updateBackCount = 0
    composeRule.setContent {
      PdMessagesTheme {
        UpdateScreen(
          updateState = UpdateUiState(installedVersion = "1.3.0"),
          onBack = { updateBackCount++ },
          onCheckNow = {},
          onStartDownload = {},
          onCancelDownload = {},
          onInstallApk = {},
          onLater = {},
        )
      }
    }
    composeRule.waitForIdle()
    composeRule.runOnUiThread {
      composeRule.activity.onBackPressedDispatcher.onBackPressed()
    }
    composeRule.waitForIdle()
    assertEquals(1, updateBackCount)
  }

  // =========================================================================
  // 8. Non-Compulsory Defaults, Restored Home UI & Dialpad/Calling Flows
  // =========================================================================

  @Test
  fun freshInstallPreferencesUseNonGalaxyDefaultsWhileKeepingGalaxySelectable(): Unit = runBlocking {
    val repo = PreferencesRepository(context)
    val fresh = repo.preferencesFlow.first()
    assertEquals(PdThemeCatalog.ChristmasMidnight.id, fresh.themeId)
    assertEquals(ModernAvatarStyle.CLASSIC, fresh.defaultAvatarStyle)
    assertEquals(CallBackgroundOption.DEEP_OCEAN.id, fresh.callBackgroundId)
    assertFalse(fresh.pdCallInterfaceEnabled)
    assertFalse(fresh.phoneCustomFontEnabled)

    // Galaxy and Earth remain optionally selectable
    repo.updateTheme("galaxy")
    repo.updateDefaultAvatarStyle(ModernAvatarStyle.GALAXY)
    repo.updateCallBackground(CallBackgroundOption.SPACE_EARTH.id)
    val updated = repo.preferencesFlow.first()
    assertEquals("royal_purple", updated.themeId)
    assertEquals(ModernAvatarStyle.GALAXY, updated.defaultAvatarStyle)
    assertEquals(CallBackgroundOption.SPACE_EARTH.id, updated.callBackgroundId)
  }

  @Test
  fun chatsScreenRestoresHamburgerDrawerMenuRemovesHeaderAvatarAndKeepsFontsStable() {
    var dialpadOpened = false
    composeRule.setContent {
      PdMessagesTheme(
        pdTheme = PdThemeCatalog.BlueDefault,
        fontStyle = FontStyleOption.PATRICK_HAND,
      ) {
        ChatsScreen(
          conversations = emptyList(),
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
          onOpenScheduledSms = {},
          onOpenBlockedNumbers = {},
          onOpenSettings = {},
          onOpenDialpad = { dialpadOpened = true },
        )
      }
    }

    composeRule.waitForIdle()
    composeRule.onNodeWithTag("inbox_drawer_menu_button").assertIsDisplayed()
    composeRule.onNodeWithContentDescription("PD Messages Home").assertDoesNotExist()

    // Open hamburger navigation sheet
    composeRule.onNodeWithTag("inbox_drawer_menu_button").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("inbox_navigation_menu").assertIsDisplayed()
    composeRule.onNodeWithText("Phone Dialpad").assertIsDisplayed().performClick()
    composeRule.waitForIdle()
    assertTrue(dialpadOpened)
  }

  @Test
  fun mainContainerScreenDisplaysAndSwitchesAllFourBottomNavTabs() {
    composeRule.setContent {
      PdMessagesTheme(
        pdTheme = PdThemeCatalog.BlueDefault,
        fontStyle = FontStyleOption.LORA,
      ) {
        MainContainerScreen(
          chatsContent = { Text("Inbox Body") },
          contactsContent = { Text("Contacts Body") },
          phoneContent = { Text("Phone Body") },
          settingsContent = { Text("Settings Body") },
        )
      }
    }

    composeRule.waitForIdle()
    composeRule.onNodeWithTag("tab_chats").assertIsDisplayed()
    composeRule.onNodeWithTag("tab_contacts").assertIsDisplayed()
    composeRule.onNodeWithTag("tab_phone").assertIsDisplayed()
    composeRule.onNodeWithTag("tab_settings").assertIsDisplayed()

    composeRule.onNodeWithTag("tab_contacts").performClick()
    composeRule.onNodeWithText("Contacts Body").assertIsDisplayed()

    composeRule.onNodeWithTag("tab_phone").performClick()
    composeRule.onNodeWithText("Phone Body").assertIsDisplayed()

    composeRule.onNodeWithTag("tab_settings").performClick()
    composeRule.onNodeWithText("Settings Body").assertIsDisplayed()

    composeRule.onNodeWithTag("tab_chats").performClick()
    composeRule.onNodeWithText("Inbox Body").assertIsDisplayed()
  }

  @Test
  fun deepLinkParserHandlesActionDialEmptyAndTelUri() {
    val blankDialIntent = Intent(Intent.ACTION_DIAL)
    assertEquals(PdLaunchTarget.OpenDialpad, PdDeepLinkParser.parseIntent(blankDialIntent, context))

    val emptyTelIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:"))
    assertEquals(PdLaunchTarget.OpenDialpad, PdDeepLinkParser.parseIntent(emptyTelIntent, context))

    val numberIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:%2B255712345678"))
    assertEquals(
      PdLaunchTarget.OpenDialNumber("+255712345678"),
      PdDeepLinkParser.parseIntent(numberIntent, context),
    )
  }

  @Test
  fun callSettingsScreenListsAllCardStylesAndBackgrounds() {
    var selectedCardStyle = ""
    var selectedBg = ""
    var toggleValue = false

    composeRule.setContent {
      PdMessagesTheme {
        CallSettingsScreen(
          preferences = UserPreferences(),
          isDefaultDialer = true,
          onBack = {},
          onRequestDefaultDialer = {},
          onToggleCallInterface = { toggleValue = it },
          onSelectCallCardStyle = { selectedCardStyle = it },
          onSelectCallBackground = { selectedBg = it },
          onSaveCustomCallBackground = {},
          onToggleCallEdgeLighting = {},
          onSelectEdgeLightingStyle = {},
          onSelectEdgeLightingPattern = {},
          onUpdateEdgeLightingDuration = {},
          onUpdateEdgeLightingSpeed = {},
          onUpdateEdgeLightingIntensity = {},
          onPreviewEdgeLighting = {},
        )
      }
    }

    composeRule.waitForIdle()
    composeRule.onNodeWithTag("toggle_pd_call_interface").performScrollTo().performClick()
    assertTrue(toggleValue)

    CallCardStyle.entries.forEach { style ->
      composeRule.onNodeWithTag("call_card_style_${style.id}").performScrollTo().performClick()
      assertEquals(style.id, selectedCardStyle)
    }

    CallBackgroundOption.entries
      .filterNot { it == CallBackgroundOption.CUSTOM }
      .forEach { bg ->
        composeRule.onNodeWithTag("call_bg_${bg.id}").performScrollTo().performClick()
        assertEquals(bg.id, selectedBg)
      }
  }

  @Test
  fun callScreenFallsBackToDeepOceanOnMissingCustomBackground() {
    // Verify CallScreen safely falls back to DEEP_OCEAN (never crashing or forcing Earth) on missing custom path
    composeRule.setContent {
      PdMessagesTheme(pdTheme = PdThemeCatalog.DarkBlue) {
        CallScreen(
          callState =
            CallUiState(
              primaryCall =
                CallSessionSnapshot(
                  callId = "fallback_bg_call",
                  state = ManagedCallState.ACTIVE,
                  phoneNumber = "+255714892341",
                  contactDisplayName = "James Mwangi",
                  contactPhotoUri = null,
                  carrierName = "HALOTEL",
                  signalLevel = 3,
                  connectTimeMillis = System.currentTimeMillis() - 3_000L,
                  canHold = true,
                  canSwap = false,
                  canMerge = false,
                )
            ),
          preferences =
            UserPreferences(
              callBackgroundId = CallBackgroundOption.CUSTOM.id,
              callCustomBackgroundPath = "/nonexistent/missing_call_photo.jpg",
            ),
          contacts = emptyList(),
          onAnswerCall = {},
          onRejectOrEndCall = {},
          onToggleHold = {},
          onToggleMute = {},
          onToggleSpeaker = {},
          onSelectAudioRoute = {},
          onSwapCalls = {},
          onMergeCalls = {},
          onPlayDtmf = {},
          onStopDtmf = {},
          onDialAdditionalNumber = {},
          onOpenSystemDialer = {},
          onClearStatusMessage = {},
          onDismissCallScreen = {},
        )
      }
    }

    composeRule.waitForIdle()
    composeRule.onNodeWithTag("call_bg_canvas_deep_ocean").assertIsDisplayed()
  }

  @Test
  fun callScreenAddCallSheetSupportsInlineDialpadWithoutLooping() {
    var dialedExtraNumber = ""
    composeRule.setContent {
      PdMessagesTheme {
        CallScreen(
          callState =
            CallUiState(
              primaryCall =
                CallSessionSnapshot(
                  callId = "add_call_test",
                  state = ManagedCallState.ACTIVE,
                  phoneNumber = "+255714892341",
                  contactDisplayName = "James Mwangi",
                  contactPhotoUri = null,
                  carrierName = "HALOTEL",
                  signalLevel = 3,
                  connectTimeMillis = System.currentTimeMillis() - 5_000L,
                  canHold = true,
                  canSwap = false,
                  canMerge = false,
                )
            ),
          preferences = UserPreferences(),
          contacts = emptyList(),
          onAnswerCall = {},
          onRejectOrEndCall = {},
          onToggleHold = {},
          onToggleMute = {},
          onToggleSpeaker = {},
          onSelectAudioRoute = {},
          onSwapCalls = {},
          onMergeCalls = {},
          onPlayDtmf = {},
          onStopDtmf = {},
          onDialAdditionalNumber = { dialedExtraNumber = it },
          onOpenSystemDialer = {},
          onClearStatusMessage = {},
          onDismissCallScreen = {},
        )
      }
    }

    composeRule.waitForIdle()
    composeRule.onNodeWithTag("call_btn_add").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("toggle_add_call_dialpad_btn").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("add_call_dialpad").assertIsDisplayed()
    composeRule.onNodeWithTag("add_call_dialpad_plus_btn").performScrollTo().performClick()
    composeRule.onNodeWithTag("add_call_dialpad_key_2").performScrollTo().performClick()
    composeRule.onNodeWithTag("add_call_dialpad_key_5").performScrollTo().performClick()
    composeRule.onNodeWithTag("add_call_dialpad_key_5").performScrollTo().performClick()
    composeRule.onNodeWithTag("add_call_dialpad_call_btn").performScrollTo().performClick()
    composeRule.waitForIdle()
    assertEquals("+255", dialedExtraNumber)
  }
}
