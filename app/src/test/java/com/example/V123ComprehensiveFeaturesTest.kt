package com.example

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Telephony
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.core.content.ContextCompat
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.audio.MessageTonePlayer
import com.example.audio.ReceivedToneOption
import com.example.audio.SentToneOption
import com.example.data.contacts.ContactsRepository
import com.example.data.local.GroupConversationEntity
import com.example.data.local.LocalMessageStatusEntity
import com.example.data.local.MessageReactionEntity
import com.example.data.local.PdDatabase
import com.example.data.local.PreferencesRepository
import com.example.data.local.UserPreferences
import com.example.data.sms.SmsRepository
import com.example.domain.ChatMessage
import com.example.domain.ContactInfo
import com.example.domain.ConversationCategory
import com.example.domain.ConversationSummary
import com.example.domain.GroupDeliveryMode
import com.example.domain.MessageReactionItem
import com.example.domain.MessageStatus
import com.example.domain.ReactionProtocol
import com.example.telephony.NotificationHelper
import com.example.telephony.PdDeepLinkParser
import com.example.telephony.PdLaunchTarget
import com.example.telephony.ShareContentParser
import com.example.ui.components.PdDateFormatter
import com.example.ui.screens.ConversationScreen
import com.example.ui.screens.NotificationSettingsScreen
import com.example.ui.screens.ShareRecipientScreen
import com.example.ui.screens.ShareRecipientSelection
import com.example.ui.theme.PdMessagesTheme
import java.io.File
import java.util.Calendar
import java.util.Locale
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w411dp-h891dp-xxhdpi")
class V123ComprehensiveFeaturesTest {

  @get:Rule val composeRule = createComposeRule()

  private lateinit var context: Application

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    File(context.filesDir, "datastore").deleteRecursively()
  }

  @After
  fun tearDown() {
    MessageTonePlayer.stopPlayback()
    File(context.filesDir, "datastore").deleteRecursively()
  }

  // =========================================================================
  // 1. Official Branding Assets, Adaptive Icon, Monochrome Status Icon & Room Migration 5 -> 6
  // =========================================================================

  @Test
  fun brandingAssetsAndNotificationMonochromeDrawableArePresentAndValid() {
    assertEquals("1.3.3", BuildConfig.VERSION_NAME)
    assertEquals(11, BuildConfig.VERSION_CODE)
    assertEquals("PD MESSAGES", context.getString(R.string.app_name))
    assertNotNull(ContextCompat.getDrawable(context, R.drawable.pd_messages_logo))
    assertNotNull(ContextCompat.getDrawable(context, R.drawable.pd_launcher_emblem))
    assertNotNull(ContextCompat.getDrawable(context, R.drawable.ic_launcher_foreground))
    assertNotNull(ContextCompat.getDrawable(context, R.drawable.ic_launcher_background))
    assertNotNull(ContextCompat.getDrawable(context, R.drawable.ic_notification_pd))
    assertNotNull(ContextCompat.getDrawable(context, R.mipmap.ic_launcher))
    assertNotNull(ContextCompat.getDrawable(context, R.mipmap.ic_launcher_round))
  }

  @Test
  fun roomMigration5To6PreservesAllExistingV5TablesAndAddsMessageReactions(): Unit = runBlocking {
    val dbName = "pd_migration_5_6_test.db"
    context.deleteDatabase(dbName)

    val v5Callback =
      object : SupportSQLiteOpenHelper.Callback(5) {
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
              wallpaperFitMode TEXT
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
          db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS index_group_members_groupId_normalizedPhoneKey ON group_members (groupId, normalizedPhoneKey)"
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_group_members_normalizedPhoneKey ON group_members (normalizedPhoneKey)"
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_group_messages_groupId_timestamp ON group_messages (groupId, timestamp)"
          )
          db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS index_group_message_recipients_messageId_normalizedPhoneKey ON group_message_recipients (messageId, normalizedPhoneKey)"
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_group_message_recipients_trackingKey ON group_message_recipients (trackingKey)"
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_group_message_recipients_groupId ON group_message_recipients (groupId)"
          )
          db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS index_multiple_text_recipients_operationId_normalizedPhoneKey ON multiple_text_recipients (operationId, normalizedPhoneKey)"
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_multiple_text_recipients_trackingKey ON multiple_text_recipients (trackingKey)"
          )
          db.execSQL(
            """
            INSERT INTO group_conversations VALUES ('grp_v5_keep', 'Family V5', NULL, 'GROUP_SMS', -1, 1, 0, NULL, NULL, NULL, NULL, -1, 'Hi all', 1700001000, 0, 1700000000, 1700001000)
            """.trimIndent()
          )
          db.execSQL(
            """
            INSERT INTO local_message_status VALUES ('tx_v5_keep', 77, 12, '+255712345678', 'Hello v5', 'Hello v5', 1700000500, 1, 'DELIVERED', 1, NULL, 1700000550, NULL, NULL, 0, 1, 1, 1, 0, 0, 'SIM 1')
            """.trimIndent()
          )
        }

        override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
      }

    val helper =
      FrameworkSQLiteOpenHelperFactory()
        .create(
          SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(v5Callback)
            .build()
        )
    helper.writableDatabase.close()
    helper.close()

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

    assertEquals("Family V5", migratedDb.groupConversationDao().getById("grp_v5_keep")?.name)
    assertEquals("Hello v5", migratedDb.localMessageStatusDao().getByTrackingKey("tx_v5_keep")?.displayBody)

    migratedDb.messageReactionDao().insertIgnore(
      MessageReactionEntity(
        eventId = "evt_mig_1",
        messageTrackingKey = "tx_v5_keep",
        messageProviderId = 77L,
        threadId = 12L,
        addressKey = "712345678",
        reactorKey = "me",
        reactorName = "You",
        emoji = "❤️",
        isFromMe = true,
        targetPreview = "Hello v5",
        timestamp = 1700000900L,
      )
    )
    assertEquals("❤️", migratedDb.messageReactionDao().getByEventId("evt_mig_1")?.emoji)

    migratedDb.close()
    context.deleteDatabase(dbName)
  }.let { }

  @Test
  fun roomMigration6To7PreservesDataAndAddsReactionCompatAndDeliveryColumns(): Unit = runBlocking {
    val dbName = "pd_migration_6_7_test.db"
    context.deleteDatabase(dbName)

    val v6Callback =
      object : SupportSQLiteOpenHelper.Callback(6) {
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
              wallpaperFitMode TEXT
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
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS message_reactions (
              id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              eventId TEXT NOT NULL,
              messageTrackingKey TEXT NOT NULL,
              messageProviderId INTEGER NOT NULL,
              threadId INTEGER NOT NULL,
              addressKey TEXT NOT NULL,
              reactorKey TEXT NOT NULL,
              reactorName TEXT NOT NULL,
              emoji TEXT NOT NULL,
              isFromMe INTEGER NOT NULL,
              targetPreview TEXT NOT NULL,
              timestamp INTEGER NOT NULL,
              sourceProtocol TEXT NOT NULL
            )
            """.trimIndent()
          )
          db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS index_group_members_groupId_normalizedPhoneKey ON group_members (groupId, normalizedPhoneKey)"
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_group_members_normalizedPhoneKey ON group_members (normalizedPhoneKey)"
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_group_messages_groupId_timestamp ON group_messages (groupId, timestamp)"
          )
          db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS index_group_message_recipients_messageId_normalizedPhoneKey ON group_message_recipients (messageId, normalizedPhoneKey)"
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_group_message_recipients_trackingKey ON group_message_recipients (trackingKey)"
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_group_message_recipients_groupId ON group_message_recipients (groupId)"
          )
          db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS index_multiple_text_recipients_operationId_normalizedPhoneKey ON multiple_text_recipients (operationId, normalizedPhoneKey)"
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_multiple_text_recipients_trackingKey ON multiple_text_recipients (trackingKey)"
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_message_reactions_addressKey_messageTrackingKey ON message_reactions (addressKey, messageTrackingKey)"
          )
          db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS index_message_reactions_eventId ON message_reactions (eventId)"
          )
          db.execSQL(
            """
            INSERT INTO thread_preferences VALUES ('712345678', 12, 1, 0, 0, NULL, 'aurora', NULL, 0.3, 'CROP')
            """.trimIndent()
          )
          db.execSQL(
            """
            INSERT INTO message_reactions (eventId, messageTrackingKey, messageProviderId, threadId, addressKey, reactorKey, reactorName, emoji, isFromMe, targetPreview, timestamp, sourceProtocol)
            VALUES ('evt_v6_keep', 'tx_v6_keep', 88, 12, '712345678', 'me', 'You', '👍', 1, 'Hi v6', 1700001500, 'LOCAL')
            """.trimIndent()
          )
        }

        override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
      }

    val helper =
      FrameworkSQLiteOpenHelperFactory()
        .create(
          SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(v6Callback)
            .build()
        )
    helper.writableDatabase.close()
    helper.close()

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

    val pref = migratedDb.threadPreferenceDao().getByKey("712345678")
    assertNotNull(pref)
    assertFalse(pref!!.isPdReactionCompatible)
    assertTrue(pref.isPinned)
    assertEquals("aurora", pref.wallpaperId)

    val keptReaction = migratedDb.messageReactionDao().getByEventId("evt_v6_keep")
    assertNotNull(keptReaction)
    assertEquals("LOCAL", keptReaction!!.deliveryState)
    assertEquals("👍", keptReaction.emoji)

    migratedDb.threadPreferenceDao().setPdReactionCompatible("712345678", 12L, true)
    assertTrue(migratedDb.threadPreferenceDao().getByKey("712345678")!!.isPdReactionCompatible)

    migratedDb.close()
    context.deleteDatabase(dbName)
  }.let { }

  // =========================================================================
  // 2. Android System Share Menu (Manifest, vCard/Text Parsing & Explicit Confirmation UI)
  // =========================================================================

  @Test
  fun manifestDeclaresShareMenuIntentFiltersAndParserHandlesTextAndVCardsSafely() {
    val pm = context.packageManager
    val textIntent = Intent(Intent.ACTION_SEND).apply { type = "text/plain" }
    val vcardIntent = Intent(Intent.ACTION_SEND).apply { type = "text/x-vcard" }
    val multiIntent = Intent(Intent.ACTION_SEND_MULTIPLE).apply { type = "text/plain" }

    val textTargets = pm.queryIntentActivities(textIntent, PackageManager.MATCH_DEFAULT_ONLY)
    val vcardTargets = pm.queryIntentActivities(vcardIntent, PackageManager.MATCH_DEFAULT_ONLY)
    val multiTargets = pm.queryIntentActivities(multiIntent, PackageManager.MATCH_DEFAULT_ONLY)

    assertTrue(textTargets.any { it.activityInfo.name.endsWith("MainActivity") })
    assertTrue(vcardTargets.any { it.activityInfo.name.endsWith("MainActivity") })
    assertTrue(multiTargets.any { it.activityInfo.name.endsWith("MainActivity") })

    // Plain text + subject share parsing via deep link router
    val plainShare =
      Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "Meeting Link")
        putExtra(Intent.EXTRA_TEXT, "https://example.org/join")
      }
    val launchTarget = PdDeepLinkParser.parseIntent(plainShare, context)
    assertTrue(launchTarget is PdLaunchTarget.OpenShareTarget)
    val payload = (launchTarget as PdLaunchTarget.OpenShareTarget).payload
    assertTrue(payload.formattedDraft.contains("Meeting Link"))
    assertTrue(payload.formattedDraft.contains("https://example.org/join"))

    // Folded + Quoted-Printable vCard parsing
    val foldedVcf =
      "BEGIN:VCARD\r\nVERSION:3.0\r\nFN;ENCODING=QUOTED-PRINTABLE:Alice=20Mwaka\r\n lim\r\nTEL;CELL:+255 712\r\n 345 678\r\nEMAIL:alice@example.org\r\nEND:VCARD\r\n"
    val parsedCards = ShareContentParser.parseVCardText(foldedVcf)
    assertEquals(1, parsedCards.size)
    assertTrue(parsedCards.first().fullName.contains("Alice"))
    assertEquals("+255 712345 678", parsedCards.first().phoneNumbers.first())
    assertTrue(parsedCards.first().formatForSms().contains("+255 712345 678"))

    // Multi-text share payload
    val multiShare =
      Intent(Intent.ACTION_SEND_MULTIPLE).apply {
        type = "text/plain"
        putCharSequenceArrayListExtra(
          Intent.EXTRA_TEXT,
          arrayListOf("First note", "Second note"),
        )
      }
    val multiParsed = ShareContentParser.parseIntent(multiShare, context)
    assertTrue(multiParsed.formattedDraft.contains("First note"))
    assertTrue(multiParsed.formattedDraft.contains("Second note"))

    // Malformed / unreadable URI shows clean error notice instead of crashing
    val brokenVcf =
      Intent(Intent.ACTION_SEND).apply {
        type = "text/x-vcard"
        putExtra(Intent.EXTRA_STREAM, Uri.parse("content://nonexistent.authority/contact.vcf"))
      }
    val brokenPayload = ShareContentParser.parseIntent(brokenVcf, context)
    assertFalse(brokenPayload.errorNotice.isNullOrBlank())
  }

  @Test
  fun shareRecipientScreenRequiresSelectionAndAllowsDraftEditBeforeConfirmingSend() {
    var confirmedTarget: ShareRecipientSelection? = null
    var confirmedDraft = ""
    composeRule.setContent {
      PdMessagesTheme {
        ShareRecipientScreen(
          initialDraft = "Alice Mwakalinga\n+255712345678",
          previewTitle = "Alice Mwakalinga",
          previewSubtitle = "+255712345678",
          notice = "",
          conversations = emptyList(),
          contacts =
            listOf(
              ContactInfo(
                id = 10L,
                name = "John Mwangi",
                phoneNumber = "+255711222333",
                normalizedNumber = "711222333",
                photoUri = null,
                label = "Mobile",
              )
            ),
          activeSims = emptyList(),
          selectedSubId = -1,
          onBack = {},
          onSelectSim = {},
          onOpenChatWithDraft = { _, _ -> },
          onConfirmAndSend = { target, draft ->
            confirmedTarget = target
            confirmedDraft = draft
          },
        )
      }
    }

    composeRule.onNodeWithTag("share_send_now_btn").assertIsNotEnabled()
    composeRule.onNodeWithTag("share_contact_10").performClick()
    composeRule.onNodeWithTag("share_send_now_btn").assertIsEnabled().performClick()

    assertEquals("+255711222333", confirmedTarget?.address)
    assertTrue(confirmedDraft.contains("+255712345678"))

    // Manual phone number entry also works
    composeRule.onNodeWithTag("share_recipient_search_input").performTextInput("+255799888777")
    composeRule.onNodeWithTag("share_manual_number_option").performClick()
    composeRule.onNodeWithTag("share_send_now_btn").performClick()
    assertEquals("+255799888777", confirmedTarget?.address)
  }

  // =========================================================================
  // 3. Group SMS Single-Conversation Isolation (No Individual Inbox Duplicate Entries)
  // =========================================================================

  @Test
  fun groupSmsDispatchRowsRemainSingleGroupEntryAndNeverPolluteOneToOneInbox(): Unit = runBlocking {
    val db =
      Room.inMemoryDatabaseBuilder(context, PdDatabase::class.java)
        .allowMainThreadQueries()
        .build()
    val contactsRepo = ContactsRepository(context)
    val smsRepo =
      SmsRepository(
        context = context,
        contactsRepo = contactsRepo,
        threadPrefDao = db.threadPreferenceDao(),
        replyMetaDao = db.messageReplyMetaDao(),
        localStatusDao = db.localMessageStatusDao(),
        blockedNumberDao = db.blockedNumberDao(),
        groupConversationDao = db.groupConversationDao(),
        groupMemberDao = db.groupMemberDao(),
        database = db,
      )

    db.groupConversationDao().upsert(
      GroupConversationEntity(
        groupId = "grp_family",
        name = "Family Group",
        deliveryMode = GroupDeliveryMode.GROUP_SMS.id,
        lastMessagePreview = "Good morning family",
        lastMessageTimestamp = 1_700_002_000L,
      )
    )
    // Group fan-out dispatch rows use "grp_" / "grpr_" tracking keys
    db.localMessageStatusDao().upsert(
      LocalMessageStatusEntity(
        trackingKey = "grp_gm1_1",
        address = "+255712000101",
        displayBody = "Good morning family",
        wireBody = "Good morning family",
        timestamp = 1_700_002_000L,
        isOutgoing = true,
        status = MessageStatus.SENT.name,
      )
    )
    db.localMessageStatusDao().upsert(
      LocalMessageStatusEntity(
        trackingKey = "grpr_gm1_2",
        address = "+255712000102",
        displayBody = "Good morning family",
        wireBody = "Good morning family",
        timestamp = 1_700_002_010L,
        isOutgoing = true,
        status = MessageStatus.SENT.name,
      )
    )
    // Normal 1-on-1 message to another recipient must still appear
    db.localMessageStatusDao().upsert(
      LocalMessageStatusEntity(
        trackingKey = "tx_direct_1",
        address = "+255712000199",
        displayBody = "Hey Alice",
        wireBody = "Hey Alice",
        timestamp = 1_700_002_500L,
        isOutgoing = true,
        status = MessageStatus.SENT.name,
      )
    )

    val convos = smsRepo.conversationsFlow.first()
    val groupEntries = convos.filter { it.groupId == "grp_family" }
    assertEquals(1, groupEntries.size)
    assertEquals("Family Group", groupEntries.first().displayName)
    assertEquals(ConversationCategory.GROUPS, groupEntries.first().category)

    // Neither recipient should have a duplicate 1-on-1 conversation entry created by the group fan-out
    assertNull(convos.firstOrNull { it.groupId == null && it.address == "+255712000101" })
    assertNull(convos.firstOrNull { it.groupId == null && it.address == "+255712000102" })
    assertNotNull(convos.firstOrNull { it.groupId == null && it.address == "+255712000199" })

    // And individual chat thread for +255712000101 must NOT contain grp_ fan-out rows
    val directThreadMsgs = smsRepo.observeMessagesForAddress("+255712000101").first()
    assertTrue(directThreadMsgs.isEmpty())

    db.close()
  }.let { }

  // =========================================================================
  // 4. Custom Incoming SMS Sound "From Storage" (Outgoing Untouched)
  // =========================================================================

  @Test
  fun incomingCustomStorageSoundPersistsDisplaysAndFallsBackCleanlyWithoutAffectingSentSounds(): Unit = runBlocking {
    // Verify built-in enumerations stay strictly 6 outgoing & 6 built-in incoming
    assertEquals(6, SentToneOption.entries.size)
    assertEquals(6, ReceivedToneOption.entries.size)
    assertTrue(ReceivedToneOption.isCustomStorage(ReceivedToneOption.CUSTOM_STORAGE_ID))
    assertEquals(ReceivedToneOption.DEFAULT, ReceivedToneOption.fromId(ReceivedToneOption.CUSTOM_STORAGE_ID))

    val prefsRepo = PreferencesRepository(context)
    prefsRepo.updateCustomIncomingSound("content://media/external/audio/99", "My_Custom_Alert.mp3")
    val updated = prefsRepo.preferencesFlow.first()
    assertEquals(ReceivedToneOption.CUSTOM_STORAGE_ID, updated.receivedToneId)
    assertEquals("content://media/external/audio/99", updated.receivedToneCustomUri)
    assertEquals("My_Custom_Alert.mp3", updated.receivedToneCustomLabel)

    composeRule.setContent {
      PdMessagesTheme {
        NotificationSettingsScreen(
          preferences = updated,
          hasNotificationPermission = true,
          onBack = {},
          onRequestNotificationPermission = {},
          onToggleNotifications = {},
          onTogglePreview = {},
          onToggleVibrate = {},
          onToggleSentSound = {},
          onToggleInChatIncomingSound = {},
        )
      }
    }

    composeRule.onNodeWithTag("received_tone_chip_${ReceivedToneOption.CUSTOM_STORAGE_ID}")
      .performScrollTo()
      .assertIsDisplayed()
    composeRule.onNodeWithTag("choose_incoming_storage_sound_btn")
      .performScrollTo()
      .assertIsDisplayed()
    composeRule.onNodeWithText("From storage (My_Custom_Alert.mp3)")
      .performScrollTo()
      .assertIsDisplayed()
    composeRule.onNodeWithText("Selected audio: My_Custom_Alert.mp3")
      .performScrollTo()
      .assertIsDisplayed()

    // Ensure no storage audio picker exists for Outgoing/Sent tones
    composeRule.onNodeWithTag("sent_tone_chip_custom").assertDoesNotExist()
    composeRule.onNodeWithTag("sent_tone_chip_custom_storage").assertDoesNotExist()
    composeRule.onNodeWithText("Choose Audio File From Storage").assertDoesNotExist()
  }.let { }

  // =========================================================================
  // 5. System 12-Hour / 24-Hour Time Format Compliance
  // =========================================================================

  @Test
  fun pdDateFormatterRespects12HourAnd24HourFormatsDynamically() {
    val prevLocale = Locale.getDefault()
    try {
      Locale.setDefault(Locale.US)
      val cal =
        Calendar.getInstance().apply {
          set(Calendar.HOUR_OF_DAY, 20)
          set(Calendar.MINUTE, 45)
          set(Calendar.SECOND, 0)
        }
      val ts = cal.timeInMillis

      val formatted24 = PdDateFormatter.formatBubbleTime(ts, is24Hour = true)
      val formatted12 = PdDateFormatter.formatBubbleTime(ts, is24Hour = false)
      assertTrue("Expected 20:45 in 24h mode, got $formatted24", formatted24.contains("20:45"))
      assertTrue(
        "Expected 8:45 + AM/PM in 12h mode, got $formatted12",
        formatted12.contains("8:45") && (formatted12.contains("PM", ignoreCase = true) || formatted12.contains("AM", ignoreCase = true)),
      )

      val convo24 = PdDateFormatter.formatConversationTime(ts, is24Hour = true)
      val convo12 = PdDateFormatter.formatConversationTime(ts, is24Hour = false)
      assertTrue(convo24.contains("20:45"))
      assertTrue(convo12.contains("8:45"))

      val full24 = PdDateFormatter.formatFull(ts, is24Hour = true)
      val full12 = PdDateFormatter.formatFull(ts, is24Hour = false)
      assertTrue(full24.contains("20:45"))
      assertTrue(full12.contains("8:45"))
    } finally {
      Locale.setDefault(prevLocale)
    }
  }

  // =========================================================================
  // 6. Save Unknown Contact Button & Automatic Removal Once Saved
  // =========================================================================

  @Test
  fun conversationScreenShowsSaveContactForUnknownSenderAndHidesWhenSaved() {
    var savedState = false
    composeRule.setContent {
      PdMessagesTheme {
        val isSaved = rememberMutableFlag(savedState)
        ConversationScreen(
          address = "+255765432109",
          contactName = if (isSaved) "Alice Mwakalinga" else null,
          contactPhotoUri = null,
          isSavedContact = isSaved,
          messages = emptyList(),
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

    composeRule.onNodeWithTag("save_unknown_contact_btn").assertIsDisplayed()
    composeRule.onNodeWithText("Unknown contact", substring = true).assertIsDisplayed()
  }

  @Test
  fun conversationScreenHidesSaveContactWhenContactIsSaved() {
    composeRule.setContent {
      PdMessagesTheme {
        ConversationScreen(
          address = "+255765432109",
          contactName = "Alice Mwakalinga",
          contactPhotoUri = null,
          isSavedContact = true,
          messages = emptyList(),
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

    composeRule.onNodeWithTag("save_unknown_contact_btn").assertDoesNotExist()
    composeRule.onNodeWithText("Alice Mwakalinga").assertIsDisplayed()
  }

  // =========================================================================
  // 7. Monochrome Status Bar Notification Small Icon Across All Builders
  // =========================================================================

  @Test
  fun notificationHelperUsesMonochromePdIconAcrossAllNotificationTypes() {
    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    val shadowNm = Shadows.shadowOf(nm)

    NotificationHelper.postIncomingSmsNotification(
      context = context,
      address = "+255712000555",
      senderTitle = "John Mwangi",
      messagePreview = "New message from John",
      threadId = 99L,
      showPreview = true,
      vibrate = true,
    )
    NotificationHelper.postDeliveryReportNotification(
      context = context,
      recipientLabel = "John Mwangi",
    )
    NotificationHelper.postAppUpdateAvailableNotification(
      context = context,
      versionDisplay = "v1.3.0",
      tagName = "v1.3.0",
      releaseTitle = "PD MESSAGES v1.3.0",
    )

    val posted = shadowNm.allNotifications
    assertTrue("Expected at least 3 notifications posted", posted.size >= 3)
    posted.forEach { notif ->
      assertEquals(R.drawable.ic_notification_pd, notif.smallIcon.resId)
    }

    // Ensure Quick Reply & Mark as Read actions are still attached to incoming SMS notification
    val incomingNotif = posted.first { it.category == Notification.CATEGORY_MESSAGE }
    val actionTitles = incomingNotif.actions?.map { it.title?.toString() }.orEmpty()
    assertTrue(actionTitles.contains("Mark as read"))
    assertTrue(actionTitles.contains("Reply"))
  }

  @Test
  fun incomingNotificationsGroupMultipleSendersAndCleanUpSummaryOnDismiss() {
    Shadows.shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    nm.cancelAll()

    NotificationHelper.postIncomingSmsNotification(
      context = context,
      address = "+255712000111",
      senderTitle = "Amina",
      messagePreview = "First incoming SMS",
      threadId = 10L,
      showPreview = true,
      vibrate = false,
      soundEnabled = false,
    )

    // Single conversation must carry the group key without an orphan summary notification
    assertEquals(1, nm.activeNotifications.size)
    val firstChild = nm.activeNotifications.first().notification
    assertEquals(NotificationHelper.GROUP_KEY_INCOMING_SMS, firstChild.group)
    assertEquals(0, firstChild.flags and Notification.FLAG_GROUP_SUMMARY)

    NotificationHelper.postIncomingSmsNotification(
      context = context,
      address = "+255712000222",
      senderTitle = "Hassan",
      messagePreview = "Second incoming SMS",
      threadId = 20L,
      showPreview = true,
      vibrate = false,
      soundEnabled = false,
    )

    // Two active conversations produce 2 child notifications + 1 group summary notification
    val afterSecond = nm.activeNotifications.toList()
    assertEquals(3, afterSecond.size)
    val summaries = afterSecond.filter { (it.notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0 }
    assertEquals(1, summaries.size)
    assertEquals(NotificationHelper.GROUP_KEY_INCOMING_SMS, summaries.first().notification.group)
    assertEquals(R.drawable.ic_notification_pd, summaries.first().notification.smallIcon.resId)
    assertEquals(Notification.GROUP_ALERT_CHILDREN, summaries.first().notification.groupAlertBehavior)

    // Cancelling one conversation drops active count to 1 -> summary must be auto-cancelled
    NotificationHelper.cancelConversationNotification(context, "+255712000111")
    val afterCancel = nm.activeNotifications.toList()
    assertEquals(1, afterCancel.size)
    assertEquals(0, afterCancel.first().notification.flags and Notification.FLAG_GROUP_SUMMARY)
    nm.cancelAll()
  }

  // =========================================================================
  // 8 & 9. Message Reactions Double-Border UI, Functional Emoji Picker, Quote Bubbles & SMS Protocol
  // =========================================================================

  @Test
  fun reactionProtocolEncodesCleanSmsWithoutInternalTagsAndPreventsSpoofing() {
    val wire =
      ReactionProtocol.formatOutgoingReactionSms(
        emoji = "❤️",
        targetBody = "Hey, are you free today?",
        senderName = "John",
      )
    assertEquals("John reacted ❤️ to: \"Hey, are you free today?\"", wire)
    assertFalse(wire.contains("[PD:"))

    val parsed = ReactionProtocol.parseReactionSms(wire, fallbackReactorName = "+255700111222")
    assertNotNull(parsed)
    assertEquals("John", parsed!!.reactorName)
    assertEquals("❤️", parsed.emoji)
    assertEquals("Hey, are you free today?", parsed.targetSnippet)

    // Without sender prefix
    val anonymousWire = ReactionProtocol.formatOutgoingReactionSms("👍", "Sounds great!")
    val parsedAnon = ReactionProtocol.parseReactionSms(anonymousWire, fallbackReactorName = "Francis")
    assertNotNull(parsedAnon)
    assertEquals("Francis", parsedAnon!!.reactorName)
    assertEquals("👍", parsedAnon.emoji)

    // Validation rejects plain ASCII spoofs, normal messages, and oversized strings
    assertNull(ReactionProtocol.parseReactionSms("John reacted OK to: \"Hello\"", "John"))
    assertNull(ReactionProtocol.parseReactionSms("Just checking in!", "John"))
    assertNull(ReactionProtocol.parseReactionSms("A".repeat(600), "John"))

    // Target matching finds exact prior message and ignores future/reaction messages
    val candidates =
      listOf(
        ChatMessage(10L, "sms_10", 1L, "+255700111222", "Hey, are you free today?", 1_000L, true, true, MessageStatus.SENT),
        ChatMessage(11L, "sms_11", 1L, "+255700111222", wire, 2_000L, false, true, MessageStatus.RECEIVED),
      )
    val target = ReactionProtocol.findBestMatchingTargetMessage(parsed.targetSnippet, candidates, 2_000L)
    assertEquals(10L, target?.id)
  }

  @Test
  fun reactionDaoEnforcesUniqueEventIdReplayProtection(): Unit = runBlocking {
    val db =
      Room.inMemoryDatabaseBuilder(context, PdDatabase::class.java)
        .allowMainThreadQueries()
        .build()
    val dao = db.messageReactionDao()

    val entity =
      MessageReactionEntity(
        eventId = "rx_sms_50_❤️",
        messageTrackingKey = "sms_50",
        messageProviderId = 50L,
        threadId = 2L,
        addressKey = "712345678",
        reactorKey = "712345678",
        reactorName = "John",
        emoji = "❤️",
        isFromMe = false,
        targetPreview = "Hello",
        timestamp = 1_700_000_000L,
        sourceProtocol = "SMS_FALLBACK",
      )
    val firstInsert = dao.insertIgnore(entity)
    val replayInsert = dao.insertIgnore(entity)
    assertTrue(firstInsert > 0)
    assertEquals(-1L, replayInsert)
    assertEquals(1, dao.observeForAddressKey("712345678").first().size)
    db.close()
  }.let { }

  @Test
  fun conversationScreenDoubleBorderReactionBarEmojiPickerInlineBadgeAndSwipeReplyWorkEndToEnd() {
    var reactedWith: Pair<Long, String>? = null
    val msg1 =
      ChatMessage(
        id = 101L,
        trackingKey = "sms_101",
        threadId = 5L,
        address = "+255712345678",
        body = "Great!",
        timestamp = System.currentTimeMillis() - 10_000L,
        isOutgoing = true,
        isRead = true,
        status = MessageStatus.SENT,
        reactions = listOf(MessageReactionItem(emoji = "👍", count = 1, reactedByMe = true, reactorNames = listOf("You"))),
      )
    val msg2 =
      ChatMessage(
        id = 102L,
        trackingKey = "sms_102",
        threadId = 5L,
        address = "+255712345678",
        body = "Thanks a lot! 🙏",
        timestamp = System.currentTimeMillis(),
        isOutgoing = false,
        isRead = true,
        status = MessageStatus.RECEIVED,
        reactions = listOf(MessageReactionItem(emoji = "❤️", count = 1, reactedByMe = false, reactorNames = listOf("John Mwangi"))),
      )

    composeRule.setContent {
      PdMessagesTheme {
        ConversationScreen(
          address = "+255712345678",
          contactName = "John Mwangi",
          contactPhotoUri = null,
          isSavedContact = true,
          messages = listOf(msg1, msg2),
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
          onReactToMessage = { m, emoji -> reactedWith = m.id to emoji },
          onShowNotice = {},
        )
      }
    }

    composeRule.waitForIdle()

    // Separate reaction quote bubble must NEVER render; original text & inline badges stay intact
    composeRule.onNodeWithTag("reaction_quote_bubble_102", useUnmergedTree = true).assertDoesNotExist()
    composeRule.onNodeWithText("Thanks a lot! 🙏", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("reaction_badge_102", useUnmergedTree = true).assertIsDisplayed()

    // Tapping inline badge on msg1 opens Reaction Details dialog and tapping remove calls callback
    composeRule.onNodeWithTag("reaction_badge_101", useUnmergedTree = true).assertIsDisplayed().performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("reaction_details_dialog").assertIsDisplayed()
    composeRule.onNodeWithTag("reaction_details_remove_btn", useUnmergedTree = true).performClick()
    composeRule.waitForIdle()
    assertEquals(101L to "👍", reactedWith)

    // Long press on msg1 shows double-border floating reaction bar + "+" button
    composeRule.onNodeWithTag("message_bubble_101").performTouchInput { longClick() }
    composeRule.waitForIdle()
    val reactionBarBounds =
      composeRule.onNodeWithTag("reaction_bar_double_border").assertExists().fetchSemanticsNode().boundsInRoot
    assertTrue("Expected non-zero reaction bar bounds, got $reactionBarBounds", reactionBarBounds.width > 0f && reactionBarBounds.height > 0f)
    composeRule.onNodeWithTag("reaction_more_emojis_btn").assertExists().performClick()
    composeRule.waitForIdle()

    // Extended Emoji Picker dialog opens and tapping an emoji triggers reaction callback
    val pickerBounds =
      composeRule.onNodeWithTag("reaction_emoji_picker_dialog").assertExists().fetchSemanticsNode().boundsInRoot
    assertTrue("Expected non-zero emoji picker bounds, got $pickerBounds", pickerBounds.width > 0f && pickerBounds.height > 0f)
    composeRule.onNodeWithTag("picker_emoji_🔥").performClick()
    composeRule.waitForIdle()
    assertEquals(101L to "🔥", reactedWith)

    // Swipe right on message bubble still triggers Reply preview card seamlessly
    composeRule.onNodeWithTag("message_bubble_102").performTouchInput {
      swipeRight(startX = 10f, endX = 280f)
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("reply_preview_card").assertIsDisplayed()
  }

  private fun rememberMutableFlag(value: Boolean): Boolean = value
}
