package com.example

import android.Manifest
import android.content.ContentProvider
import android.content.ContentUris
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Looper
import android.provider.Settings
import android.provider.Telephony
import android.telephony.SmsManager
import android.telephony.SmsMessage
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.GroupConversationEntity
import com.example.data.local.GroupMemberEntity
import com.example.data.local.GroupMessageEntity
import com.example.data.local.MessageReactionEntity
import com.example.data.local.PdDatabase
import com.example.data.local.ThreadPreferenceEntity
import com.example.data.local.UserPreferences
import com.example.domain.ChatMessage
import com.example.domain.GroupDeliveryMode
import com.example.domain.MessageReactionItem
import com.example.domain.MessageStatus
import com.example.domain.ReactionProtocol
import com.example.domain.ResolvedWallpaper
import com.example.telephony.SmsDeliverReceiver
import com.example.ui.screens.ConversationScreen
import com.example.ui.screens.GroupConversationScreen
import com.example.ui.theme.PdMessagesTheme
import com.example.ui.theme.PdThemeCatalog
import com.example.ui.viewmodel.MainViewModel
import java.io.ByteArrayOutputStream
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver
import org.robolectric.shadows.ShadowSmsManager
import org.robolectric.shadows.ShadowSubscriptionManager

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w411dp-h891dp-xxhdpi")
class InlineReactionArchitectureTest {

  @get:Rule val composeRule = createComposeRule()

  private lateinit var app: PdMessagesApp
  private lateinit var fakeSmsProvider: FakeSmsContentProvider

  @Before
  fun setUp() {
    app = ApplicationProvider.getApplicationContext()
    fakeSmsProvider = FakeSmsContentProvider()
    ShadowContentResolver.registerProviderInternal("sms", fakeSmsProvider)

    Shadows.shadowOf(app.packageManager).setSystemFeature(PackageManager.FEATURE_TELEPHONY, true)
    Shadows.shadowOf(app)
      .grantPermissions(
        Manifest.permission.READ_SMS,
        Manifest.permission.SEND_SMS,
        Manifest.permission.RECEIVE_SMS,
        Manifest.permission.READ_PHONE_STATE,
        Manifest.permission.READ_PHONE_NUMBERS,
      )
    Settings.Global.putInt(app.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0)

    val telManager = app.getSystemService(TelephonyManager::class.java)
    Shadows.shadowOf(telManager).setSimState(TelephonyManager.SIM_STATE_READY)
    Shadows.shadowOf(telManager).setSimState(0, TelephonyManager.SIM_STATE_READY)

    val subManager = app.getSystemService(SubscriptionManager::class.java)
    val sub1 =
      ShadowSubscriptionManager.SubscriptionInfoBuilder.newBuilder()
        .setId(7)
        .setSimSlotIndex(0)
        .setDisplayName("PD Test SIM")
        .setCarrierName("TestCarrier")
        .setCountryIso("tz")
        .buildSubscriptionInfo()
    Shadows.shadowOf(subManager).setActiveSubscriptionInfos(sub1)
    ShadowSubscriptionManager.setDefaultSmsSubscriptionId(7)

    runBlocking {
      app.database.messageReactionDao().let { dao ->
        app.database.openHelper.writableDatabase.execSQL("DELETE FROM message_reactions")
        app.database.openHelper.writableDatabase.execSQL("DELETE FROM thread_preferences")
        app.database.openHelper.writableDatabase.execSQL("DELETE FROM local_message_status")
        app.database.openHelper.writableDatabase.execSQL("DELETE FROM group_conversations")
        app.database.openHelper.writableDatabase.execSQL("DELETE FROM group_members")
        app.database.openHelper.writableDatabase.execSQL("DELETE FROM group_messages")
      }
    }
  }

  @After
  fun tearDown() {
    ShadowSubscriptionManager.reset()
  }

  // =========================================================================
  // Test A: Reacting to an outgoing message attaches inline badge, creates NO new bubble
  // =========================================================================
  @Test
  fun testA_outgoingSmsReactionAttachesInlineBadgeWithoutCreatingExtraBubble(): Unit = runBlocking {
    val address = "+255712111001"
    fakeSmsProvider.addSms(
      id = 101L,
      threadId = 10L,
      address = address,
      body = "Hello from outgoing",
      timestamp = 1_700_000_010_000L,
      type = Telephony.Sms.MESSAGE_TYPE_SENT,
    )
    app.smsRepository.refreshFromProvider()

    val vm = MainViewModel(app)
    vm.refreshEnvironmentState()
    val initialMsgs = app.smsRepository.observeMessagesForAddress(address).first()
    assertEquals(1, initialMsgs.size)

    vm.toggleOrSetMessageReaction(address, initialMsgs.first(), "👍")
    waitUntil {
      runBlocking { app.database.messageReactionDao().getForMessageAndReactor("sms_101", "me") != null }
    }
    app.smsRepository.refreshFromProvider()

    val updatedMsgs = app.smsRepository.observeMessagesForAddress(address).first()
    assertEquals("Must NOT create extra conversation bubble", 1, updatedMsgs.size)
    assertEquals("Hello from outgoing", updatedMsgs.first().body)
    assertEquals(listOf("👍"), updatedMsgs.first().reactions.map { it.emoji })
    assertEquals(0, app.database.openHelper.writableDatabase.query("SELECT * FROM local_message_status").use { it.count })

    composeRule.setContent {
      PdMessagesTheme {
        ConversationScreen(
          address = address,
          contactName = "Alice",
          contactPhotoUri = null,
          isSavedContact = true,
          messages = updatedMsgs,
          preferences = UserPreferences(),
          activeSims = emptyList(),
          selectedSubId = -1,
          isDefaultSmsApp = true,
          onBack = {},
          onSendMessage = { _, _, cb -> cb(true) },
          onSelectSim = {},
          onDeleteMessage = {},
          onBlockContact = {},
          onOpenScheduleForContact = {},
          onShowNotice = {},
        )
      }
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("message_bubble_101").assertIsDisplayed()
    composeRule.onNodeWithText("Hello from outgoing").assertIsDisplayed()
    composeRule.onNodeWithTag("reaction_badge_101", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithText("You reacted", substring = true).assertDoesNotExist()
  }.let { }

  // =========================================================================
  // Test B: Reacting to an incoming message updates only the incoming bubble
  // =========================================================================
  @Test
  fun testB_incomingSmsReactionAttachesInlineBadgeWithoutOutgoingBubble(): Unit = runBlocking {
    val address = "+255712111002"
    fakeSmsProvider.addSms(
      id = 201L,
      threadId = 20L,
      address = address,
      body = "Meet at 5pm near the station?",
      timestamp = 1_700_000_020_000L,
      type = Telephony.Sms.MESSAGE_TYPE_INBOX,
    )
    app.smsRepository.refreshFromProvider()

    val vm = MainViewModel(app)
    vm.refreshEnvironmentState()
    val before = app.smsRepository.observeMessagesForAddress(address).first()
    assertEquals(1, before.size)
    assertFalse(before.first().isOutgoing)

    vm.toggleOrSetMessageReaction(address, before.first(), "❤️")
    waitUntil {
      runBlocking { app.database.messageReactionDao().getForMessageAndReactor("sms_201", "me") != null }
    }

    val after = app.smsRepository.observeMessagesForAddress(address).first()
    assertEquals(1, after.size)
    assertFalse(after.first().isOutgoing)
    assertEquals("Meet at 5pm near the station?", after.first().body)
    assertEquals(listOf("❤️"), after.first().reactions.map { it.emoji })
    assertFalse(fakeSmsProvider.rows.any { it.body.contains("reacted", ignoreCase = true) })

    composeRule.setContent {
      PdMessagesTheme {
        ConversationScreen(
          address = address,
          contactName = "John",
          contactPhotoUri = null,
          isSavedContact = true,
          messages = after,
          preferences = UserPreferences(),
          activeSims = emptyList(),
          selectedSubId = -1,
          isDefaultSmsApp = true,
          onBack = {},
          onSendMessage = { _, _, cb -> cb(true) },
          onSelectSim = {},
          onDeleteMessage = {},
          onBlockContact = {},
          onOpenScheduleForContact = {},
          onShowNotice = {},
        )
      }
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithText("Meet at 5pm near the station?").assertIsDisplayed()
    composeRule.onNodeWithTag("reaction_badge_201", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithText("You reacted", substring = true).assertDoesNotExist()
  }.let { }

  // =========================================================================
  // Test C: Multiple reactions + tapping badge opens Reaction Details dialog
  // =========================================================================
  @Test
  fun testC_multipleReactionsAggregateCountAndOpenDetailsDialog(): Unit = runBlocking {
    val address = "+255712111003"
    fakeSmsProvider.addSms(
      id = 301L,
      threadId = 30L,
      address = address,
      body = "Team lunch tomorrow!",
      timestamp = 1_700_000_030_000L,
      type = Telephony.Sms.MESSAGE_TYPE_INBOX,
    )
    app.smsRepository.refreshFromProvider()

    val dao = app.database.messageReactionDao()
    val addressKey = com.example.domain.Categorizer.matchKey(address)
    dao.applyReactionEvent(
      MessageReactionEntity(
        eventId = "e1",
        messageTrackingKey = "sms_301",
        messageProviderId = 301L,
        threadId = 30L,
        addressKey = addressKey,
        reactorKey = "alice",
        reactorName = "Alice",
        emoji = "❤️",
        isFromMe = false,
        targetPreview = "Team lunch tomorrow!",
        timestamp = 100L,
      )
    )
    dao.applyReactionEvent(
      MessageReactionEntity(
        eventId = "e2",
        messageTrackingKey = "sms_301",
        messageProviderId = 301L,
        threadId = 30L,
        addressKey = addressKey,
        reactorKey = "bob",
        reactorName = "Bob",
        emoji = "❤️",
        isFromMe = false,
        targetPreview = "Team lunch tomorrow!",
        timestamp = 101L,
      )
    )
    dao.applyReactionEvent(
      MessageReactionEntity(
        eventId = "e3",
        messageTrackingKey = "sms_301",
        messageProviderId = 301L,
        threadId = 30L,
        addressKey = addressKey,
        reactorKey = "me",
        reactorName = "You",
        emoji = "👍",
        isFromMe = true,
        targetPreview = "Team lunch tomorrow!",
        timestamp = 102L,
      )
    )

    val msgs = app.smsRepository.observeMessagesForAddress(address).first()
    assertEquals(1, msgs.size)
    assertEquals(2, msgs.first().reactions.size)
    assertEquals(3, msgs.first().reactions.sumOf { it.count })

    composeRule.setContent {
      PdMessagesTheme {
        ConversationScreen(
          address = address,
          contactName = "Group Contact",
          contactPhotoUri = null,
          isSavedContact = true,
          messages = msgs,
          preferences = UserPreferences(),
          activeSims = emptyList(),
          selectedSubId = -1,
          isDefaultSmsApp = true,
          onBack = {},
          onSendMessage = { _, _, cb -> cb(true) },
          onSelectSim = {},
          onDeleteMessage = {},
          onBlockContact = {},
          onOpenScheduleForContact = {},
          onShowNotice = {},
        )
      }
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("reaction_badge_301", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithText("3", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("reaction_badge_301", useUnmergedTree = true).performClick()
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("reaction_details_dialog").assertIsDisplayed()
    composeRule.onNodeWithText("3 Reactions").assertIsDisplayed()
    composeRule.onNodeWithText("Alice").assertIsDisplayed()
    composeRule.onNodeWithText("Bob").assertIsDisplayed()
    composeRule.onNodeWithText("You").assertIsDisplayed()
  }.let { }

  // =========================================================================
  // Test D: Changing & Removing reaction updates DB cleanly with zero duplicates
  // =========================================================================
  @Test
  fun testD_changeAndRemoveReactionUpdatesSingleRowAndDeletesCleanly(): Unit = runBlocking {
    val address = "+255712111004"
    fakeSmsProvider.addSms(
      id = 401L,
      threadId = 40L,
      address = address,
      body = "Can you confirm?",
      timestamp = 1_700_000_040_000L,
      type = Telephony.Sms.MESSAGE_TYPE_INBOX,
    )
    app.smsRepository.refreshFromProvider()

    val vm = MainViewModel(app)
    vm.refreshEnvironmentState()
    val target = app.smsRepository.observeMessagesForAddress(address).first().first()

    // 1. Add 👍
    vm.toggleOrSetMessageReaction(address, target, "👍")
    waitUntil {
      runBlocking { app.database.messageReactionDao().getForMessageAndReactor("sms_401", "me")?.emoji == "👍" }
    }

    // 2. Change 👍 -> ❤️
    val afterAdd = app.smsRepository.observeMessagesForAddress(address).first().first()
    vm.toggleOrSetMessageReaction(address, afterAdd, "❤️")
    waitUntil {
      runBlocking { app.database.messageReactionDao().getForMessageAndReactor("sms_401", "me")?.emoji == "❤️" }
    }
    val allRowsAfterChange = app.database.messageReactionDao().observeForAddressKey(com.example.domain.Categorizer.matchKey(address)).first()
    assertEquals("Changing reaction must replace row in-place, not duplicate", 1, allRowsAfterChange.size)
    assertEquals("❤️", allRowsAfterChange.first().emoji)

    // 3. Remove active ❤️
    val afterChange = app.smsRepository.observeMessagesForAddress(address).first().first()
    vm.toggleOrSetMessageReaction(address, afterChange, "❤️")
    waitUntil {
      runBlocking { app.database.messageReactionDao().getForMessageAndReactor("sms_401", "me") == null }
    }
    val finalMsgs = app.smsRepository.observeMessagesForAddress(address).first()
    assertEquals(1, finalMsgs.size)
    assertTrue(finalMsgs.first().reactions.isEmpty())
  }.let { }

  // =========================================================================
  // Test E: Group conversation reaction attaches to GroupMessageEntity without 1-on-1 pollution
  // =========================================================================
  @Test
  fun testE_groupConversationReactionAttachesInlineAndCreatesNoOneToOneThreads(): Unit = runBlocking {
    val groupId = "grp_react_1"
    app.database.groupConversationDao().upsert(
      GroupConversationEntity(groupId = groupId, name = "Family Chat", deliveryMode = GroupDeliveryMode.GROUP_SMS.id)
    )
    app.database.groupMemberDao().insertAll(
      listOf(
        GroupMemberEntity(
          groupId = groupId,
          normalizedPhoneKey = "712000111",
          phoneNumber = "+255712000111",
          displayNameSnapshot = "Mom",
        ),
        GroupMemberEntity(
          groupId = groupId,
          normalizedPhoneKey = "712000222",
          phoneNumber = "+255712000222",
          displayNameSnapshot = "Dad",
        ),
      )
    )
    val groupMsg =
      GroupMessageEntity(
        messageId = "gmsg_1",
        groupId = groupId,
        body = "Dinner at 7pm!",
        timestamp = 1_700_000_050_000L,
        isOutgoing = true,
        senderName = "You",
        deliveryMode = GroupDeliveryMode.GROUP_SMS.id,
        overallStatus = MessageStatus.SENT.name,
      )
    app.database.groupMessageDao().upsert(groupMsg)

    val vm = MainViewModel(app)
    vm.toggleOrSetGroupMessageReaction(groupId, groupMsg, "🔥")
    waitUntil {
      runBlocking { vm.observeGroupReactions(groupId).first()["group_msg:gmsg_1"]?.isNotEmpty() == true }
    }

    val reactionsMap = vm.observeGroupReactions(groupId).first()
    assertEquals(listOf("🔥"), reactionsMap["group_msg:gmsg_1"]?.map { it.emoji })
    assertEquals(1, app.database.groupMessageDao().observeForGroup(groupId).first().size)
    val convos = app.smsRepository.conversationsFlow.first()
    assertTrue("No 1-on-1 conversations should be created", convos.none { it.groupId == null })

    val loadedGroup = app.database.groupConversationDao().getById(groupId)
    val loadedMembers = app.database.groupMemberDao().observeForGroup(groupId).first()
    var reactedInUi: String? = null
    composeRule.setContent {
      PdMessagesTheme {
        GroupConversationScreen(
          group = loadedGroup,
          members = loadedMembers,
          messages = listOf(groupMsg),
          recipientStatuses = emptyList(),
          groupReactions = reactionsMap,
          preferences = UserPreferences(),
          resolvedWallpaper = ResolvedWallpaper("default", "", 0f, "FILL", false),
          activeSims = emptyList(),
          selectedSubId = -1,
          onInspectMmsCapability = vm::inspectCarrierMmsCapability,
          onBack = {},
          onOpenGroupInfo = {},
          onSelectSim = {},
          onSwitchDeliveryMode = {},
          onSendGroupSms = { _, cb -> cb(true) },
          onLaunchGroupMms = { _, _, _, _ -> },
          onRetryFailed = {},
          onCancelQueued = {},
          onReactToGroupMessage = { _, emoji -> reactedInUi = emoji },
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
    composeRule.onNodeWithTag("group_msg_gmsg_1").assertIsDisplayed()
    composeRule.onNodeWithTag("reaction_badge_group_gmsg_1", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("group_msg_gmsg_1").performTouchInput { longClick() }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("reaction_bar_double_border").assertIsDisplayed()
    composeRule.onNodeWithTag("reaction_emoji_btn_0").performClick()
    composeRule.waitForIdle()
    assertEquals("❤️", reactedInUi)
  }.let { }

  // =========================================================================
  // Test F: External SMS compatibility vs Verified PD_REACT_V1 + Malformed/Future Packets
  // =========================================================================
  @Test
  fun testF_externalSmsFallbackVsVerifiedPdProtocolAndMalformedSuppression(): Unit = runBlocking {
    val address = "+255712111006"
    val addressKey = com.example.domain.Categorizer.matchKey(address)
    val baseTs = 1_700_000_060_000L
    fakeSmsProvider.addSms(
      id = 601L,
      threadId = 60L,
      address = address,
      body = "Hello, how are you?",
      timestamp = baseTs,
      type = Telephony.Sms.MESSAGE_TYPE_INBOX,
    )
    app.smsRepository.refreshFromProvider()
    app.preferencesRepository.updateSendReactionsAsSms(true)

    val vm = MainViewModel(app)
    vm.refreshEnvironmentState()
    @Suppress("DEPRECATION")
    val smsMgr = SmsManager.getSmsManagerForSubscriptionId(7)
    val shadowSmsMgr = Shadows.shadowOf(smsMgr)
    shadowSmsMgr.clearLastSentTextMessageParams()
    shadowSmsMgr.clearLastSentMultipartTextMessageParams()

    // 1. Recipient is unverified (default false): MUST send ONLY readable SMS fallback, NEVER PD packet
    val targetMsg = app.smsRepository.observeMessagesForAddress(address).first().first()
    vm.toggleOrSetMessageReaction(address, targetMsg, "❤️")
    waitUntil { shadowSmsMgr.lastSentTextMessageParams != null || shadowSmsMgr.lastSentMultipartTextMessageParams != null }
    val firstSentText =
      shadowSmsMgr.lastSentTextMessageParams?.text
        ?: shadowSmsMgr.lastSentMultipartTextMessageParams?.parts?.joinToString("")
        ?: ""
    assertFalse("Unverified recipient must NOT receive raw PD packet", ReactionProtocol.isRawPdReactionPayload(firstSentText))
    assertEquals("Reacted ❤️ to: \"Hello, how are you?\"", firstSentText)
    assertEquals("No local chat bubble for outgoing reaction", 1, app.smsRepository.observeMessagesForAddress(address).first().size)

    // 2. Incoming unquoted fallback SMS reaction from external SMS app updates target & hides raw SMS
    val fallbackPacket = "John reacted 👍 to: Hello, how are you?"
    val parsedFallback = ReactionProtocol.parseReactionSms(fallbackPacket, "John")
    assertNotNull(parsedFallback)
    assertEquals("👍", parsedFallback!!.emoji)
    assertEquals("Hello, how are you?", parsedFallback.targetSnippet)

    fakeSmsProvider.addSms(
      id = 602L,
      threadId = 60L,
      address = address,
      body = fallbackPacket,
      timestamp = baseTs + 5_000L,
      type = Telephony.Sms.MESSAGE_TYPE_INBOX,
      isRead = false,
    )
    app.smsRepository.refreshFromProvider()
    waitUntil {
      runBlocking { app.database.messageReactionDao().getForMessageAndReactor("sms_601", addressKey)?.emoji == "👍" }
    }
    val afterFallback = app.smsRepository.observeMessagesForAddress(address).first()
    assertEquals("Fallback reaction SMS must be hidden from visible bubbles", 1, afterFallback.size)
    assertEquals(0, app.smsRepository.conversationsFlow.first().first { it.address == address }.unreadCount)
    assertFalse("Fallback reaction must NOT falsely mark recipient as PD-compatible", app.database.threadPreferenceDao().getByKey(addressKey)?.isPdReactionCompatible == true)

    // 3. Verified incoming PD_REACT_V1 packet upgrades compatibility & applies SET / REMOVE silently
    val pdSetWire = ReactionProtocol.formatPdReactionPacket(ReactionProtocol.ReactionOp.SET, "😂", baseTs, "Hello, how are you?")
    assertTrue(ReactionProtocol.isRawPdReactionPayload(pdSetWire))
    fakeSmsProvider.addSms(
      id = 603L,
      threadId = 60L,
      address = address,
      body = pdSetWire,
      timestamp = baseTs + 10_000L,
      type = Telephony.Sms.MESSAGE_TYPE_INBOX,
    )
    // Future/malformed packet MUST also never render as raw bubble
    fakeSmsProvider.addSms(
      id = 604L,
      threadId = 60L,
      address = address,
      body = "[[PD:RX:v99|SET|🔥|$baseTs|Hello]]",
      timestamp = baseTs + 12_000L,
      type = Telephony.Sms.MESSAGE_TYPE_INBOX,
    )
    app.smsRepository.refreshFromProvider()
    waitUntil {
      runBlocking {
        app.database.threadPreferenceDao().getByKey(addressKey)?.isPdReactionCompatible == true &&
          app.database.messageReactionDao().getForMessageAndReactor("sms_601", addressKey)?.emoji == "😂"
      }
    }
    val afterPd = app.smsRepository.observeMessagesForAddress(address).first()
    assertEquals("Raw PD & v99 packets must NEVER appear in chat bubbles", 1, afterPd.size)

    // 4. Now that thread is PD-compatible, reacting locally sends ONLY PD_REACT_V1 (not readable SMS)
    shadowSmsMgr.clearLastSentTextMessageParams()
    shadowSmsMgr.clearLastSentMultipartTextMessageParams()
    vm.toggleOrSetMessageReaction(address, afterPd.first(), "😮")
    waitUntil { shadowSmsMgr.lastSentTextMessageParams != null || shadowSmsMgr.lastSentMultipartTextMessageParams != null }
    val secondSentText =
      shadowSmsMgr.lastSentTextMessageParams?.text
        ?: shadowSmsMgr.lastSentMultipartTextMessageParams?.parts?.joinToString("")
        ?: ""
    assertTrue("Verified PD thread must send PD_REACT_V1 packet", ReactionProtocol.isRawPdReactionPayload(secondSentText))
    val parsedSentPd = ReactionProtocol.parsePdReactionPacket(secondSentText)
    assertNotNull(parsedSentPd)
    assertEquals(ReactionProtocol.ReactionOp.SET, parsedSentPd!!.op)
    assertEquals("😮", parsedSentPd.emoji)

    // Removing on verified PD thread sends REMOVE packet
    shadowSmsMgr.clearLastSentTextMessageParams()
    shadowSmsMgr.clearLastSentMultipartTextMessageParams()
    val latestTarget = app.smsRepository.observeMessagesForAddress(address).first().first()
    vm.toggleOrSetMessageReaction(address, latestTarget, "😮")
    waitUntil { shadowSmsMgr.lastSentTextMessageParams != null || shadowSmsMgr.lastSentMultipartTextMessageParams != null }
    val thirdSentText =
      shadowSmsMgr.lastSentTextMessageParams?.text
        ?: shadowSmsMgr.lastSentMultipartTextMessageParams?.parts?.joinToString("")
        ?: ""
    val rmPacket = ReactionProtocol.parsePdReactionPacket(thirdSentText)
    assertNotNull(rmPacket)
    assertEquals(ReactionProtocol.ReactionOp.REMOVE, rmPacket!!.op)
    assertEquals("😮", rmPacket.emoji)
  }.let { }

  // =========================================================================
  // Test G: Room 6 -> 7 Non-Destructive Migration & Persistence Across Reopen
  // =========================================================================
  @Test
  fun testG_roomMigration6To7PreservesDataAndPersistsReactionsAcrossReopen(): Unit = runBlocking {
    val dbName = "pd_migration_6_7_test.db"
    app.deleteDatabase(dbName)

    val v6Callback =
      object : SupportSQLiteOpenHelper.Callback(6) {
        override fun onCreate(db: SupportSQLiteDatabase) {
          db.execSQL(
            """CREATE TABLE IF NOT EXISTS `thread_preferences` (
              `addressKey` TEXT NOT NULL PRIMARY KEY,
              `threadId` INTEGER NOT NULL,
              `isPinned` INTEGER NOT NULL,
              `isMuted` INTEGER NOT NULL,
              `isArchived` INTEGER NOT NULL,
              `customNotificationSoundUri` TEXT,
              `wallpaperId` TEXT,
              `customWallpaperPath` TEXT,
              `wallpaperDimAlpha` REAL,
              `wallpaperFitMode` TEXT
            )"""
          )
          db.execSQL("CREATE TABLE IF NOT EXISTS `message_reply_meta` (`messageKey` TEXT NOT NULL PRIMARY KEY, `threadId` INTEGER NOT NULL, `replyToMessageId` INTEGER NOT NULL, `replyToSender` TEXT NOT NULL, `replyToSnippet` TEXT NOT NULL, `isPdProtocolReply` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)")
          db.execSQL("CREATE TABLE IF NOT EXISTS `local_message_status` (`trackingKey` TEXT NOT NULL PRIMARY KEY, `smsProviderId` INTEGER NOT NULL, `threadId` INTEGER NOT NULL, `address` TEXT NOT NULL, `displayBody` TEXT NOT NULL, `wireBody` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `isOutgoing` INTEGER NOT NULL, `status` TEXT NOT NULL, `subscriptionId` INTEGER NOT NULL, `errorDetail` TEXT, `deliveryTimestamp` INTEGER, `attachmentUri` TEXT, `attachmentMimeType` TEXT, `isMms` INTEGER NOT NULL, `totalParts` INTEGER NOT NULL, `sentPartsMask` INTEGER NOT NULL, `deliveredPartsMask` INTEGER NOT NULL, `isEmulatorSimulated` INTEGER NOT NULL, `simSlotIndex` INTEGER NOT NULL, `simDisplayLabel` TEXT NOT NULL)")
          db.execSQL("CREATE TABLE IF NOT EXISTS `blocked_numbers` (`normalizedKey` TEXT NOT NULL PRIMARY KEY, `displayNumber` TEXT NOT NULL, `label` TEXT NOT NULL, `addedAt` INTEGER NOT NULL)")
          db.execSQL("CREATE TABLE IF NOT EXISTS `filtered_messages` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `senderAddress` TEXT NOT NULL, `normalizedKey` TEXT NOT NULL, `body` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `reason` TEXT NOT NULL)")
          db.execSQL("CREATE TABLE IF NOT EXISTS `scheduled_sms` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `recipientNumber` TEXT NOT NULL, `recipientName` TEXT NOT NULL, `body` TEXT NOT NULL, `scheduledAtMillis` INTEGER NOT NULL, `subscriptionId` INTEGER NOT NULL, `status` TEXT NOT NULL, `errorMessage` TEXT, `createdAt` INTEGER NOT NULL)")
          db.execSQL("CREATE TABLE IF NOT EXISTS `contact_avatars` (`identityKey` TEXT NOT NULL PRIMARY KEY, `normalizedPhoneKey` TEXT NOT NULL, `contactLookupKey` TEXT NOT NULL, `contactId` INTEGER NOT NULL, `avatarType` TEXT NOT NULL, `builtinAvatarId` TEXT, `customImagePath` TEXT, `updatedAt` INTEGER NOT NULL)")
          db.execSQL("CREATE TABLE IF NOT EXISTS `group_conversations` (`groupId` TEXT NOT NULL PRIMARY KEY, `name` TEXT NOT NULL, `avatarPath` TEXT, `deliveryMode` TEXT NOT NULL, `preferredSubId` INTEGER NOT NULL, `isPinned` INTEGER NOT NULL, `isMuted` INTEGER NOT NULL, `wallpaperId` TEXT, `customWallpaperPath` TEXT, `wallpaperDimAlpha` REAL, `wallpaperFitMode` TEXT, `carrierThreadId` INTEGER NOT NULL, `lastMessagePreview` TEXT NOT NULL, `lastMessageTimestamp` INTEGER NOT NULL, `unreadCount` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)")
          db.execSQL("CREATE TABLE IF NOT EXISTS `group_members` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `groupId` TEXT NOT NULL, `normalizedPhoneKey` TEXT NOT NULL, `phoneNumber` TEXT NOT NULL, `displayNameSnapshot` TEXT NOT NULL, `contactId` INTEGER NOT NULL, `contactLookupKey` TEXT NOT NULL, `addedAt` INTEGER NOT NULL, FOREIGN KEY(`groupId`) REFERENCES `group_conversations`(`groupId`) ON UPDATE NO ACTION ON DELETE CASCADE)")
          db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_group_members_groupId_normalizedPhoneKey` ON `group_members` (`groupId`, `normalizedPhoneKey`)")
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_group_members_normalizedPhoneKey` ON `group_members` (`normalizedPhoneKey`)")
          db.execSQL("CREATE TABLE IF NOT EXISTS `group_messages` (`messageId` TEXT NOT NULL PRIMARY KEY, `groupId` TEXT NOT NULL, `body` TEXT NOT NULL, `deliveryMode` TEXT NOT NULL, `isOutgoing` INTEGER NOT NULL, `senderAddress` TEXT NOT NULL, `senderName` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `subscriptionId` INTEGER NOT NULL, `simDisplayLabel` TEXT NOT NULL, `attachmentUri` TEXT, `attachmentMimeType` TEXT, `totalRecipients` INTEGER NOT NULL, `overallStatus` TEXT NOT NULL, `note` TEXT, FOREIGN KEY(`groupId`) REFERENCES `group_conversations`(`groupId`) ON UPDATE NO ACTION ON DELETE CASCADE)")
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_group_messages_groupId_timestamp` ON `group_messages` (`groupId`, `timestamp`)")
          db.execSQL("CREATE TABLE IF NOT EXISTS `group_message_recipients` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `messageId` TEXT NOT NULL, `groupId` TEXT NOT NULL, `normalizedPhoneKey` TEXT NOT NULL, `recipientNumber` TEXT NOT NULL, `recipientName` TEXT NOT NULL, `trackingKey` TEXT NOT NULL, `status` TEXT NOT NULL, `errorDetail` TEXT, `deliveryTimestamp` INTEGER, `retryCount` INTEGER NOT NULL, FOREIGN KEY(`messageId`) REFERENCES `group_messages`(`messageId`) ON UPDATE NO ACTION ON DELETE CASCADE)")
          db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_group_message_recipients_messageId_normalizedPhoneKey` ON `group_message_recipients` (`messageId`, `normalizedPhoneKey`)")
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_group_message_recipients_trackingKey` ON `group_message_recipients` (`trackingKey`)")
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_group_message_recipients_groupId` ON `group_message_recipients` (`groupId`)")
          db.execSQL("CREATE TABLE IF NOT EXISTS `multiple_text_operations` (`operationId` TEXT NOT NULL PRIMARY KEY, `body` TEXT NOT NULL, `subscriptionId` INTEGER NOT NULL, `simDisplayLabel` TEXT NOT NULL, `requestDeliveryReport` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `totalRecipients` INTEGER NOT NULL, `isCancelled` INTEGER NOT NULL, `isCompleted` INTEGER NOT NULL)")
          db.execSQL("CREATE TABLE IF NOT EXISTS `multiple_text_recipients` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `operationId` TEXT NOT NULL, `normalizedPhoneKey` TEXT NOT NULL, `recipientNumber` TEXT NOT NULL, `recipientName` TEXT NOT NULL, `trackingKey` TEXT NOT NULL, `status` TEXT NOT NULL, `errorDetail` TEXT, `deliveryTimestamp` INTEGER, `retryCount` INTEGER NOT NULL, FOREIGN KEY(`operationId`) REFERENCES `multiple_text_operations`(`operationId`) ON UPDATE NO ACTION ON DELETE CASCADE)")
          db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_multiple_text_recipients_operationId_normalizedPhoneKey` ON `multiple_text_recipients` (`operationId`, `normalizedPhoneKey`)")
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_multiple_text_recipients_trackingKey` ON `multiple_text_recipients` (`trackingKey`)")
          db.execSQL(
            """CREATE TABLE IF NOT EXISTS `message_reactions` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `eventId` TEXT NOT NULL,
              `messageTrackingKey` TEXT NOT NULL,
              `messageProviderId` INTEGER NOT NULL,
              `threadId` INTEGER NOT NULL,
              `addressKey` TEXT NOT NULL,
              `reactorKey` TEXT NOT NULL,
              `reactorName` TEXT NOT NULL,
              `emoji` TEXT NOT NULL,
              `isFromMe` INTEGER NOT NULL,
              `targetPreview` TEXT NOT NULL,
              `timestamp` INTEGER NOT NULL,
              `sourceProtocol` TEXT NOT NULL
            )"""
          )
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_message_reactions_addressKey_messageTrackingKey` ON `message_reactions` (`addressKey`, `messageTrackingKey`)")
          db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_message_reactions_eventId` ON `message_reactions` (`eventId`)")

          db.execSQL("INSERT INTO `thread_preferences` VALUES ('712345678', 9, 1, 0, 0, NULL, NULL, NULL, 0.0, NULL)")
          db.execSQL("INSERT INTO `message_reactions` (`eventId`, `messageTrackingKey`, `messageProviderId`, `threadId`, `addressKey`, `reactorKey`, `reactorName`, `emoji`, `isFromMe`, `targetPreview`, `timestamp`, `sourceProtocol`) VALUES ('evt_v6_1', 'sms_99', 99, 9, '712345678', 'me', 'You', '👍', 1, 'Legacy msg', 1700000100, 'LOCAL')")
        }

        override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
      }

    val helper =
      FrameworkSQLiteOpenHelperFactory().create(
        SupportSQLiteOpenHelper.Configuration.builder(app).name(dbName).callback(v6Callback).build()
      )
    helper.writableDatabase.close()
    helper.close()

    val db1 =
      Room.databaseBuilder(app, PdDatabase::class.java, dbName)
        .addMigrations(PdDatabase.MIGRATION_6_7, PdDatabase.MIGRATION_7_8, PdDatabase.MIGRATION_8_9, PdDatabase.MIGRATION_9_10)
        .allowMainThreadQueries()
        .build()

    val pref = db1.threadPreferenceDao().getByKey("712345678")
    assertNotNull(pref)
    assertFalse(pref!!.isPdReactionCompatible)
    val legacyReaction = db1.messageReactionDao().getByEventId("evt_v6_1")
    assertNotNull(legacyReaction)
    assertEquals("👍", legacyReaction!!.emoji)
    assertEquals("LOCAL", legacyReaction.deliveryState)

    // Apply reaction change & verify survival across DB close + reopen
    db1.messageReactionDao().applyReactionEvent(
      MessageReactionEntity(
        eventId = "evt_v7_2",
        messageTrackingKey = "sms_99",
        messageProviderId = 99L,
        threadId = 9L,
        addressKey = "712345678",
        reactorKey = "me",
        reactorName = "You",
        emoji = "❤️",
        isFromMe = true,
        targetPreview = "Legacy msg",
        timestamp = 1700000200L,
        sourceProtocol = "LOCAL",
        deliveryState = "LOCAL",
      )
    )
    db1.close()

    val db2 =
      Room.databaseBuilder(app, PdDatabase::class.java, dbName)
        .addMigrations(PdDatabase.MIGRATION_6_7, PdDatabase.MIGRATION_7_8, PdDatabase.MIGRATION_8_9, PdDatabase.MIGRATION_9_10)
        .allowMainThreadQueries()
        .build()
    val persisted = db2.messageReactionDao().getForMessageAndReactor("sms_99", "me")
    assertNotNull(persisted)
    assertEquals("❤️", persisted!!.emoji)
    db2.close()
    app.deleteDatabase(dbName)
  }.let { }

  // =========================================================================
  // Test H: Regression Check — Normal SMS, Reply Quote, Multi-Theme Adaptation, Cleanup
  // =========================================================================
  @Test
  fun testH_regressionNormalSmsReplyThemesAndDeleteCleanup(): Unit = runBlocking {
    val lightTheme = PdThemeCatalog.findById("blue")
    assertFalse(lightTheme.isDark)

    var deletedMsg: ChatMessage? = null
    val msg1 =
      ChatMessage(
        id = 801L,
        trackingKey = "sms_801",
        threadId = 80L,
        address = "+255712111008",
        body = "Normal SMS with reply quote",
        timestamp = 1_700_000_080_000L,
        isOutgoing = true,
        isRead = true,
        status = MessageStatus.DELIVERED,
        replyToSnippet = "Earlier question?",
        reactions = listOf(MessageReactionItem("👏", 1, true, listOf("You"))),
      )

    composeRule.setContent {
      PdMessagesTheme(pdTheme = lightTheme) {
        ConversationScreen(
          address = "+255712111008",
          contactName = "Light Theme User",
          contactPhotoUri = null,
          isSavedContact = true,
          messages = listOf(msg1),
          preferences = UserPreferences(themeId = lightTheme.id),
          activeSims = emptyList(),
          selectedSubId = -1,
          isDefaultSmsApp = true,
          onBack = {},
          onSendMessage = { _, _, cb -> cb(true) },
          onSelectSim = {},
          onDeleteMessage = { deletedMsg = it },
          onBlockContact = {},
          onOpenScheduleForContact = {},
          onShowNotice = {},
        )
      }
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("style5_reply_quote_801", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithText("Normal SMS with reply quote").assertIsDisplayed()
    composeRule.onNodeWithTag("reaction_badge_801", useUnmergedTree = true).assertIsDisplayed()

    // Long press -> Delete Message action works alongside reaction bar
    composeRule.onNodeWithTag("message_bubble_801").performTouchInput { longClick() }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("reaction_bar_double_border").assertIsDisplayed()
    composeRule.onNodeWithText("Delete Message").performClick()
    composeRule.waitForIdle()
    assertEquals(801L, deletedMsg?.id)

    // Swipe right still opens reply preview
    composeRule.onNodeWithTag("message_bubble_801").performTouchInput {
      swipeRight(startX = 10f, endX = 280f)
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("reply_preview_card").assertIsDisplayed()
  }.let { }

  private suspend fun waitUntil(timeoutMs: Long = 3_000L, condition: () -> Boolean) {
    val deadline = System.currentTimeMillis() + timeoutMs
    while (System.currentTimeMillis() < deadline) {
      Shadows.shadowOf(Looper.getMainLooper()).idle()
      if (condition()) return
      delay(25L)
      Shadows.shadowOf(Looper.getMainLooper()).idle()
    }
  }

  private class FakeSmsContentProvider : ContentProvider() {
    data class SmsRow(
      val id: Long,
      val threadId: Long,
      val address: String,
      val body: String,
      val timestamp: Long,
      val type: Int,
      val isRead: Boolean,
      val status: Int = -1,
      val subId: Int = 7,
    )

    val rows = CopyOnWriteArrayList<SmsRow>()
    private var nextId = 10_000L

    fun addSms(
      id: Long = nextId++,
      threadId: Long,
      address: String,
      body: String,
      timestamp: Long,
      type: Int,
      isRead: Boolean = true,
    ) {
      rows.add(SmsRow(id, threadId, address, body, timestamp, type, isRead))
    }

    override fun onCreate(): Boolean = true

    override fun query(
      uri: Uri,
      projection: Array<out String>?,
      selection: String?,
      selectionArgs: Array<out String>?,
      sortOrder: String?,
    ): Cursor {
      val cols =
        projection
          ?: arrayOf(
            Telephony.Sms._ID,
            Telephony.Sms.THREAD_ID,
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE,
            Telephony.Sms.TYPE,
            Telephony.Sms.READ,
            Telephony.Sms.STATUS,
            Telephony.Sms.SUBSCRIPTION_ID,
          )
      val cursor = MatrixCursor(cols)
      val filtered =
        rows
          .filter { row ->
            if (selection?.contains("${Telephony.Sms._ID} = ?") == true && selectionArgs?.isNotEmpty() == true) {
              row.id == selectionArgs[0].toLongOrNull()
            } else {
              true
            }
          }
          .sortedByDescending { it.timestamp }

      for (row in filtered) {
        val values =
          cols.map { col ->
            when (col) {
              Telephony.Sms._ID -> row.id
              Telephony.Sms.THREAD_ID -> row.threadId
              Telephony.Sms.ADDRESS -> row.address
              Telephony.Sms.BODY -> row.body
              Telephony.Sms.DATE -> row.timestamp
              Telephony.Sms.TYPE -> row.type
              Telephony.Sms.READ -> if (row.isRead) 1 else 0
              Telephony.Sms.STATUS -> row.status
              Telephony.Sms.SUBSCRIPTION_ID -> row.subId
              else -> null
            }
          }
        cursor.addRow(values)
      }
      return cursor
    }

    override fun getType(uri: Uri): String = "vnd.android.cursor.dir/sms"

    override fun insert(uri: Uri, values: ContentValues?): Uri? {
      val id = nextId++
      val type =
        when {
          uri.toString().contains("inbox") -> Telephony.Sms.MESSAGE_TYPE_INBOX
          uri.toString().contains("sent") -> Telephony.Sms.MESSAGE_TYPE_SENT
          else -> values?.getAsInteger(Telephony.Sms.TYPE) ?: Telephony.Sms.MESSAGE_TYPE_SENT
        }
      rows.add(
        SmsRow(
          id = id,
          threadId = values?.getAsLong(Telephony.Sms.THREAD_ID) ?: 1L,
          address = values?.getAsString(Telephony.Sms.ADDRESS).orEmpty(),
          body = values?.getAsString(Telephony.Sms.BODY).orEmpty(),
          timestamp = values?.getAsLong(Telephony.Sms.DATE) ?: System.currentTimeMillis(),
          type = type,
          isRead = (values?.getAsInteger(Telephony.Sms.READ) ?: 1) == 1,
          status = values?.getAsInteger(Telephony.Sms.STATUS) ?: -1,
          subId = values?.getAsInteger(Telephony.Sms.SUBSCRIPTION_ID) ?: 7,
        )
      )
      return ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI, id)
    }

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int {
      val id = selectionArgs?.firstOrNull()?.toLongOrNull() ?: return 0
      val removed = rows.removeIf { it.id == id }
      return if (removed) 1 else 0
    }

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
  }
}
