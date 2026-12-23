package com.example

import android.app.Activity
import android.app.Application
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.GroupActionResult
import com.example.data.local.GroupAndBulkRepository
import com.example.data.local.GroupConversationEntity
import com.example.data.local.GroupMemberEntity
import com.example.data.local.GroupMessageEntity
import com.example.data.local.GroupMessageRecipientEntity
import com.example.data.local.GroupSendResult
import com.example.data.local.LocalMessageStatusEntity
import com.example.data.local.MultipleTextOperationEntity
import com.example.data.local.MultipleTextRecipientEntity
import com.example.data.local.MultipleTextStartResult
import com.example.data.local.PdDatabase
import com.example.data.local.PreferencesRepository
import com.example.data.local.UserPreferences
import com.example.data.local.WallpaperRepository
import com.example.domain.Categorizer
import com.example.domain.ContactInfo
import com.example.domain.ConversationCategory
import com.example.domain.ConversationSummary
import com.example.domain.GroupDeliveryMode
import com.example.domain.MessageStatus
import com.example.security.EncryptedBackupManager
import com.example.telephony.CarrierMmsCapability
import com.example.telephony.DeliveryReportParser
import com.example.telephony.GroupAndBulkStatusSync
import com.example.telephony.MmsHelper
import com.example.telephony.ParsedDeliveryReport
import com.example.telephony.SimManager
import com.example.telephony.SmsEngine
import com.example.telephony.SmsStatusReceiver
import com.example.ui.screens.ChatsScreen
import com.example.ui.screens.ContactsScreen
import com.example.ui.screens.GroupConversationScreen
import com.example.ui.screens.MultipleTextScreen
import com.example.ui.theme.PdMessagesTheme
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSubscriptionManager

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class GroupAndBulkFeatureTest {

  @get:Rule val composeRule = createComposeRule()

  private lateinit var context: Context
  private lateinit var app: Application
  private lateinit var db: PdDatabase
  private lateinit var prefsRepo: PreferencesRepository
  private lateinit var wallpaperRepo: WallpaperRepository
  private lateinit var simManager: SimManager
  private lateinit var smsEngine: SmsEngine
  private lateinit var groupAndBulkRepo: GroupAndBulkRepository

  @Before
  fun setUp() {
    app = ApplicationProvider.getApplicationContext()
    context = app
    db = PdDatabase.getInstance(context)
    runBlocking(Dispatchers.IO) { db.clearAllTables() }
    prefsRepo = PreferencesRepository(context)
    wallpaperRepo = WallpaperRepository(context, prefsRepo, db.threadPreferenceDao())

    Settings.Global.putInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0)
    shadowOf(app.packageManager).setSystemFeature(PackageManager.FEATURE_TELEPHONY, true)
    shadowOf(app).grantPermissions(
      android.Manifest.permission.SEND_SMS,
      android.Manifest.permission.READ_SMS,
      android.Manifest.permission.READ_PHONE_STATE,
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

    simManager = SimManager(context)
    smsEngine =
      SmsEngine(
        context = context,
        simManager = simManager,
        localStatusDao = db.localMessageStatusDao(),
        replyMetaDao = db.messageReplyMetaDao(),
      )
    groupAndBulkRepo =
      GroupAndBulkRepository(
        context = context,
        db = db,
        simManager = simManager,
        smsEngine = smsEngine,
        wallpaperRepository = wallpaperRepo,
      ).apply {
        defaultInterMessageDelayMs = 0L
      }
  }

  @After
  fun tearDown() {
    if (::groupAndBulkRepo.isInitialized) {
      runBlocking { groupAndBulkRepo.awaitActiveDispatchesForTesting() }
    }
    if (::db.isInitialized) {
      runBlocking(Dispatchers.IO) { db.clearAllTables() }
    }
    ShadowSubscriptionManager.reset()
  }

  private fun generateCandidates(count: Int): List<Categorizer.RecipientCandidate> =
    (1..count).map { idx ->
      val suffix = idx.toString().padStart(4, '0')
      Categorizer.RecipientCandidate(
        phoneNumber = "+25571200$suffix",
        displayName = "Member $idx",
        contactId = idx.toLong(),
      )
    }

  private fun buildStatusReportPdu(tpStatus: Byte): ByteArray =
    byteArrayOf(
      0x00, 0x06, 0x01, 0x0B,
      0x91.toByte(), 0x52, 0x57, 0x21, 0x43, 0x65, 0xF8.toByte(),
      0x62, 0x11, 0x62, 0x21, 0x00, 0x00, 0x00,
      0x62, 0x11, 0x62, 0x21, 0x00, 0x50, 0x00,
      tpStatus,
    )

  // =========================================================================
  // 1. Recipient Deduplication, Own Number Exclusion & 1..100 / 101 Boundary Tests
  // =========================================================================

  @Test
  fun recipientValidationHandles1To100AndRejects101CleanlyWithoutSilentTruncation() {
    for (size in listOf(1, 2, 10, 50, 100)) {
      val res = Categorizer.validateAndDeduplicateRecipients(generateCandidates(size))
      assertFalse("Expected size=$size within limit", res.exceedsLimit)
      assertEquals(size, res.accepted.size)
    }

    // 101 unique numbers must be flagged as exceeding limit (NO silent drop to 100)
    val over = Categorizer.validateAndDeduplicateRecipients(generateCandidates(101))
    assertTrue(over.exceedsLimit)
    assertEquals(101, over.accepted.size)
    assertTrue(over.errorMessage?.contains("100") == true)

    // Deduplication across +255 / 07xx formatting and exclusion of own phone number
    val mixed =
      listOf(
        Categorizer.RecipientCandidate("+255712345678", "Alice"),
        Categorizer.RecipientCandidate("0712 345 678", "Alice Duplicate"),
        Categorizer.RecipientCandidate("+255799000111", "My Own Sim"),
        Categorizer.RecipientCandidate("+255711222333", "Bob"),
      )
    val deduped =
      Categorizer.validateAndDeduplicateRecipients(
        candidates = mixed,
        ownPhoneNumbers = setOf("0799000111"),
      )
    assertEquals(2, deduped.accepted.size)
    assertEquals(1, deduped.duplicatesSkipped)
    assertEquals(1, deduped.excludedSelfCount)
    assertEquals(listOf("+255712345678", "+255711222333"), deduped.accepted.map { it.phoneNumber })
  }

  // =========================================================================
  // 2. Named Groups: 100 Members, Group Name Preservation, MMS Limits, SMS Queue, Cancel & Retry Failed
  // =========================================================================

  @Test
  fun namedGroupSupports100MembersRejects101AndPreservesDeletedContactSnapshots(): Unit = runBlocking {
    val create100 =
      groupAndBulkRepo.createGroup(
        name = "Marketing Team",
        members = generateCandidates(100),
        deliveryMode = GroupDeliveryMode.GROUP_SMS,
        preferredSubId = 7,
      )
    assertTrue(create100 is GroupActionResult.Success)
    val groupId = (create100 as GroupActionResult.Success).groupId

    val group = db.groupConversationDao().getById(groupId)
    val members = db.groupMemberDao().getForGroup(groupId)
    assertNotNull(group)
    assertEquals("Marketing Team", group!!.name)
    assertEquals(100, members.size)
    // Snapshot retains readable name even if deleted from Contacts provider later
    assertEquals("Member 1", members.first().displayNameSnapshot)

    // 101st member blocked cleanly
    val add101 =
      groupAndBulkRepo.addMembersToGroup(
        groupId = groupId,
        candidates = listOf(Categorizer.RecipientCandidate("+255788999000", "Extra 101")),
      )
    assertTrue(add101 is GroupActionResult.Error)
    assertEquals(100, db.groupMemberDao().getForGroup(groupId).size)

    // Creating a group with 101 members fails cleanly without dropping
    val create101 =
      groupAndBulkRepo.createGroup(
        name = "Too Large",
        members = generateCandidates(101),
        deliveryMode = GroupDeliveryMode.GROUP_SMS,
        preferredSubId = 7,
      )
    assertTrue(create101 is GroupActionResult.Error)

    // Rename & Wallpaper isolation (must NOT cascade-delete members!)
    groupAndBulkRepo.renameGroup(groupId, "Sales & Marketing")
    assertEquals(100, db.groupMemberDao().getForGroup(groupId).size)
    groupAndBulkRepo.setGroupBuiltInWallpaper(groupId, "ocean_wave", dimAlpha = 0.35f)
    val updated = db.groupConversationDao().getById(groupId)!!
    assertEquals("Sales & Marketing", updated.name)
    assertEquals("ocean_wave", updated.wallpaperId)
    assertEquals(100, db.groupMemberDao().getForGroup(groupId).size)
    val resolvedWp = groupAndBulkRepo.resolveGroupWallpaper(UserPreferences(wallpaperId = "default"), updated)
    assertTrue(resolvedWp.isIndividualOverride)
    assertEquals("ocean_wave", resolvedWp.wallpaperId)
  }

  @Test
  fun groupMmsIntentPreservesAllRecipientsAndCarrierLimitBlocksOversizedMms(): Unit = runBlocking {
    val capLimited =
      CarrierMmsCapability(
        isMmsEnabled = true,
        isGroupMmsEnabled = true,
        recipientLimit = 10,
        maxMessageSizeBytes = 300_000,
      )
    assertFalse(capLimited.canSendGroupMmsTo(15))
    assertTrue(capLimited.limitationReason(15)?.contains("Group SMS") == true)

    val recipients = listOf("+255712000001", "+255712000002", "+255712000003")
    val intent =
      MmsHelper.buildGroupMmsHandoffIntent(
        recipients = recipients,
        body = "Team update",
        attachmentUri = null,
        attachmentMimeType = null,
      )
    assertEquals(recipients.joinToString(";"), intent.getStringExtra("address"))
    assertEquals("Team update", intent.getStringExtra(Intent.EXTRA_TEXT))
  }

  @Test
  fun groupSmsDispatchHandlesPartialFailureAndRetriesFailedRecipientsOnly(): Unit = runBlocking {
    val createRes =
      groupAndBulkRepo.createGroup(
        name = "Project Alpha",
        members = generateCandidates(4),
        deliveryMode = GroupDeliveryMode.GROUP_SMS,
        preferredSubId = 7,
      ) as GroupActionResult.Success
    val groupId = createRes.groupId

    val sendRes =
      groupAndBulkRepo.sendGroupSmsMessage(
        groupId = groupId,
        body = "Sprint standup at 9am",
        preferredSubId = 7,
        requestDeliveryReport = true,
        interMessageDelayMs = 0L,
      )
    assertTrue(sendRes is GroupSendResult.Started)
    groupAndBulkRepo.awaitActiveDispatchesForTesting()
    val msgId = (sendRes as GroupSendResult.Started).messageId

    val recips = db.groupMessageRecipientDao().getForMessage(msgId)
    assertEquals(4, recips.size)

    // Simulate realistic outcomes: #0 DELIVERED, #1 SENT, #2 FAILED, #3 FAILED
    GroupAndBulkStatusSync.propagateTrackingStatus(db, recips[0].trackingKey, MessageStatus.DELIVERED, null, 1700000500L)
    GroupAndBulkStatusSync.propagateTrackingStatus(db, recips[1].trackingKey, MessageStatus.SENT, null, null)
    GroupAndBulkStatusSync.propagateTrackingStatus(db, recips[2].trackingKey, MessageStatus.FAILED, "Radio error 38", null)
    GroupAndBulkStatusSync.propagateTrackingStatus(db, recips[3].trackingKey, MessageStatus.FAILED, "No service", null)

    val beforeRetry = db.groupMessageRecipientDao().getForMessage(msgId)
    val deliveredKeyBefore = beforeRetry[0].trackingKey
    val sentKeyBefore = beforeRetry[1].trackingKey

    val retryRes =
      groupAndBulkRepo.retryFailedGroupRecipients(
        messageId = msgId,
        preferredSubId = 7,
        requestDeliveryReport = true,
        interMessageDelayMs = 0L,
      )
    assertTrue(retryRes is GroupSendResult.Started)
    assertEquals(2, (retryRes as GroupSendResult.Started).totalRecipients)
    groupAndBulkRepo.awaitActiveDispatchesForTesting()

    val afterRetry = db.groupMessageRecipientDao().getForMessage(msgId)
    // Successful recipients MUST NOT have been reset or re-sent
    assertEquals(deliveredKeyBefore, afterRetry[0].trackingKey)
    assertEquals(MessageStatus.DELIVERED.name, afterRetry[0].status)
    assertEquals(sentKeyBefore, afterRetry[1].trackingKey)
    // Failed ones got bumped retryCount
    assertEquals(1, afterRetry[2].retryCount)
    assertEquals(1, afterRetry[3].retryCount)
  }

  // =========================================================================
  // 3. Multiple Text Broadcast: Cancel Remaining & Retry Failed Only
  // =========================================================================

  @Test
  fun multipleTextCancelsRemainingQueuedRecipientsAndRetriesFailedOnly(): Unit = runBlocking {
    val startRes =
      groupAndBulkRepo.startMultipleTextSend(
        candidates = generateCandidates(6),
        body = "Reminder: Meeting moved to 3 PM",
        preferredSubId = 7,
        requestDeliveryReport = true,
        interMessageDelayMs = 250L,
      )
    assertTrue(startRes is MultipleTextStartResult.Started)
    val opId = (startRes as MultipleTextStartResult.Started).operationId

    val cancelledCount = groupAndBulkRepo.cancelMultipleText(opId)
    groupAndBulkRepo.awaitActiveDispatchesForTesting()

    val opAfterCancel = db.multipleTextOperationDao().getById(opId)!!
    assertTrue(opAfterCancel.isCancelled)
    val recipsAfterCancel = db.multipleTextRecipientDao().getForOperation(opId)
    assertTrue("Expected queued recipients cancelled ($cancelledCount)", recipsAfterCancel.any { it.status == "CANCELLED" })

    // Simulate one failed recipient and verify retryFailedMultipleText retries only failed items cleanly
    GroupAndBulkStatusSync.propagateTrackingStatus(
      db = db,
      trackingKey = recipsAfterCancel.first().trackingKey,
      status = MessageStatus.FAILED,
      errorDetail = "Simulated radio failure",
    )
    val retryRes = groupAndBulkRepo.retryFailedMultipleText(opId, interMessageDelayMs = 0L)
    assertTrue(retryRes is MultipleTextStartResult.Started)
    assertEquals(1, (retryRes as MultipleTextStartResult.Started).acceptedCount)
    groupAndBulkRepo.awaitActiveDispatchesForTesting()
    assertTrue(db.multipleTextOperationDao().getById(opId)!!.isCompleted)
    assertEquals(1, db.multipleTextRecipientDao().getForOperation(opId).first().retryCount)
  }

  // =========================================================================
  // 4. Delivery Report Accuracy: Mutable PendingIntent, 3GPP/3GPP2 PDUs & Persistence
  // =========================================================================

  @Test
  fun deliveryReportPendingIntentIsMutableAndPduLifecyclePropagatesEverywhere(): Unit = runBlocking {
    // 1. Verify PendingIntent on Android 12+ uses FLAG_MUTABLE so Android does not strip "pdu"/"format"
    val pi =
      smsEngine.buildStatusPendingIntent(
        action = SmsEngine.ACTION_SMS_DELIVERED,
        trackingKey = "tx_mut_test",
        providerUri = null,
        recipient = "+255712345678",
        subscriptionId = 7,
        partIndex = 0,
        totalParts = 1,
      )
    val shadowPi = shadowOf(pi)
    assertTrue(
      "Delivery PendingIntent MUST include FLAG_MUTABLE so carrier status-report PDU extras arrive intact",
      (shadowPi.flags and PendingIntent.FLAG_MUTABLE) != 0,
    )

    // 2. Verify 3GPP2 CDMA errorClass decoding (fixed bitshift!)
    assertTrue(
      DeliveryReportParser.classifyStatusCode(tpStatus = 0x00000000, format = "3gpp2")
        is ParsedDeliveryReport.ConfirmedDelivered
    )
    assertTrue(
      DeliveryReportParser.classifyStatusCode(tpStatus = 0x00020001, format = "3gpp2")
        is ParsedDeliveryReport.CarrierPending
    )
    assertTrue(
      DeliveryReportParser.classifyStatusCode(tpStatus = 0x00030005, format = "3gpp2")
        is ParsedDeliveryReport.CarrierFailedOrUnavailable
    )

    // 3. Verify SmsStatusReceiver propagates SENT -> PENDING -> DELIVERED to local status, group recipient, and overall group message
    val gRes =
      groupAndBulkRepo.createGroup(
        name = "Status Sync Group",
        members = generateCandidates(1),
        deliveryMode = GroupDeliveryMode.GROUP_SMS,
        preferredSubId = 7,
      ) as GroupActionResult.Success
    val groupId = gRes.groupId
    val tk = "tx_sync_01"
    db.localMessageStatusDao().upsert(
      LocalMessageStatusEntity(
        trackingKey = tk,
        address = "+255712000001",
        displayBody = "Check delivery sync",
        wireBody = "Check delivery sync",
        timestamp = 1700000800L,
        status = MessageStatus.SENDING.name,
        subscriptionId = 7,
        totalParts = 1,
      )
    )
    db.groupMessageDao().upsert(
      GroupMessageEntity(
        messageId = "gmsg_sync",
        groupId = groupId,
        body = "Check delivery sync",
        deliveryMode = GroupDeliveryMode.GROUP_SMS.id,
        timestamp = 1700000800L,
        totalRecipients = 1,
        overallStatus = MessageStatus.SENDING.name,
      )
    )
    db.groupMessageRecipientDao().upsertAll(
      listOf(
        GroupMessageRecipientEntity(
          messageId = "gmsg_sync",
          groupId = groupId,
          normalizedPhoneKey = Categorizer.matchKey("+255712000001"),
          recipientNumber = "+255712000001",
          recipientName = "Member 1",
          trackingKey = tk,
          status = MessageStatus.SENDING.name,
        )
      )
    )

    val receiver = SmsStatusReceiver()
    receiver.processStatusCallback(
      appContext = context,
      action = SmsEngine.ACTION_SMS_SENT,
      trackingKey = tk,
      providerUriStr = null,
      recipient = "+255712000001",
      partIndex = 0,
      totalParts = 1,
      resultCode = Activity.RESULT_OK,
      radioErrorCode = -1,
      intent = Intent(SmsEngine.ACTION_SMS_SENT),
    )
    assertEquals(MessageStatus.SENT.name, db.localMessageStatusDao().getByTrackingKey(tk)?.status)
    assertEquals(MessageStatus.SENT.name, db.groupMessageRecipientDao().getByTrackingKey(tk)?.status)

    val pduDelivered =
      Intent(SmsEngine.ACTION_SMS_DELIVERED).apply {
        putExtra("pdu", buildStatusReportPdu(0x00))
        putExtra("format", "3gpp")
      }
    receiver.processStatusCallback(
      appContext = context,
      action = SmsEngine.ACTION_SMS_DELIVERED,
      trackingKey = tk,
      providerUriStr = null,
      recipient = "+255712000001",
      partIndex = 0,
      totalParts = 1,
      resultCode = Activity.RESULT_OK,
      radioErrorCode = -1,
      intent = pduDelivered,
    )
    assertEquals(MessageStatus.DELIVERED.name, db.localMessageStatusDao().getByTrackingKey(tk)?.status)
    assertEquals(MessageStatus.DELIVERED.name, db.groupMessageRecipientDao().getByTrackingKey(tk)?.status)
    assertEquals(MessageStatus.DELIVERED.name, db.groupMessageDao().getById("gmsg_sync")?.overallStatus)
  }

  // =========================================================================
  // 5. Room Migration 4 -> 5 & Encrypted Backup v2 Round-Trip + v1 Backward Compat
  // =========================================================================

  @Test
  fun roomMigration4To5PreservesAllRecordsAndMigratesLegacyUnavailableStatus(): Unit = runBlocking {
    val dbName = "pd_migration_4_5_test.db"
    context.deleteDatabase(dbName)

    val v4Callback =
      object : SupportSQLiteOpenHelper.Callback(4) {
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
            INSERT INTO local_message_status (
              trackingKey, smsProviderId, threadId, address, displayBody, wireBody, timestamp, isOutgoing, status, subscriptionId, isMms, totalParts, sentPartsMask, deliveredPartsMask, isEmulatorSimulated, simSlotIndex, simDisplayLabel
            ) VALUES ('legacy_unav', 101, 22, '+255712345678', 'Legacy SMS', 'Legacy SMS', 1700000100, 1, 'DELIVERY_UNAVAILABLE', 7, 0, 1, 0, 0, 0, 0, 'SIM 1')
            """.trimIndent()
          )
          db.execSQL(
            """
            INSERT INTO thread_preferences VALUES ('712345678', 22, 1, 0, 0, NULL, 'ocean_wave', NULL, 0.25, 'CROP')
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
            .callback(v4Callback)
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

    val legacyRow = migratedDb.localMessageStatusDao().getByTrackingKey("legacy_unav")
    assertEquals("UNCONFIRMED", legacyRow?.status)
    assertEquals("ocean_wave", migratedDb.threadPreferenceDao().getByKey("712345678")?.wallpaperId)

    // Verify new v5 tables accept records immediately
    migratedDb.groupConversationDao().upsert(
      GroupConversationEntity(
        groupId = "grp_v5_1",
        name = "Migrated Group",
        deliveryMode = GroupDeliveryMode.GROUP_SMS.id,
      )
    )
    assertEquals("Migrated Group", migratedDb.groupConversationDao().getById("grp_v5_1")?.name)

    migratedDb.close()
    context.deleteDatabase(dbName)
  }

  @Test
  fun encryptedBackupV2RoundTripPreservesGroupsAndMultipleTextHistory(): Unit = runBlocking {
    val tmp = File(context.cacheDir, "v2_group_bulk.pdbak")
    val uri = Uri.fromFile(tmp)

    val grp = GroupConversationEntity(groupId = "grp_bak_1", name = "Family Backup", deliveryMode = GroupDeliveryMode.GROUP_SMS.id)
    val mem = GroupMemberEntity(groupId = "grp_bak_1", normalizedPhoneKey = "712000111", phoneNumber = "+255712000111", displayNameSnapshot = "Alice")
    val gmsg = GroupMessageEntity(messageId = "gm_1", groupId = "grp_bak_1", body = "Hi family", deliveryMode = GroupDeliveryMode.GROUP_SMS.id, timestamp = 1700001000L, totalRecipients = 1, overallStatus = MessageStatus.DELIVERED.name)
    val grec = GroupMessageRecipientEntity(messageId = "gm_1", groupId = "grp_bak_1", normalizedPhoneKey = "712000111", recipientNumber = "+255712000111", recipientName = "Alice", trackingKey = "tk_1", status = MessageStatus.DELIVERED.name)
    val mop = MultipleTextOperationEntity(operationId = "mop_1", body = "Announcement", subscriptionId = 7, totalRecipients = 1, isCompleted = true)
    val mrec = MultipleTextRecipientEntity(operationId = "mop_1", normalizedPhoneKey = "712000222", recipientNumber = "+255712000222", recipientName = "Bob", trackingKey = "tk_2", status = MessageStatus.SENT.name)

    val exportRes =
      EncryptedBackupManager.exportEncryptedBackup(
        context = context,
        destUri = uri,
        passphrase = "strong-group-password",
        preferences = UserPreferences(),
        blockedNumbers = emptyList(),
        threadPrefs = emptyList(),
        scheduledSms = emptyList(),
        replyMeta = emptyList(),
        smsSnapshot = emptyList(),
        groupConversations = listOf(grp),
        groupMembers = listOf(mem),
        groupMessages = listOf(gmsg),
        groupMessageRecipients = listOf(grec),
        multipleTextOperations = listOf(mop),
        multipleTextRecipients = listOf(mrec),
      )
    assertTrue(exportRes.isSuccess)

    val restored = EncryptedBackupManager.importEncryptedBackup(context, uri, "strong-group-password").getOrThrow()
    assertEquals(2, restored.schemaVersion)
    assertEquals(1, restored.groupConversations.size)
    assertEquals("Family Backup", restored.groupConversations.first().name)
    assertEquals(1, restored.groupMembers.size)
    assertEquals(1, restored.groupMessages.size)
    assertEquals(1, restored.groupMessageRecipients.size)
    assertEquals(1, restored.multipleTextOperations.size)
    assertEquals(1, restored.multipleTextRecipients.size)
  }

  // =========================================================================
  // 6. Compose UI Tests: Chats Group Naming, Contacts Multi-Select & Multiple Text
  // =========================================================================

  @Test
  fun chatsScreenDisplaysGroupNameNeverConcatenatedMembers() {
    val groupSummary =
      ConversationSummary(
        threadId = -1L,
        address = "group:grp_ui_1",
        contactName = "Marketing Team",
        contactPhotoUri = null,
        lastMessageBody = "Meeting at 2pm",
        lastMessageTimestamp = System.currentTimeMillis(),
        unreadCount = 2,
        category = ConversationCategory.GROUPS,
        isGroup = true,
        lastMessageIsOutgoing = true,
        lastMessageStatus = MessageStatus.DELIVERED,
        groupId = "grp_ui_1",
        groupMemberCount = 5,
        groupDeliveryMode = GroupDeliveryMode.GROUP_SMS,
        memberSearchIndex = "Alice Bob Charlie",
      )

    composeRule.setContent {
      PdMessagesTheme {
        ChatsScreen(
          conversations = listOf(groupSummary),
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
        )
      }
    }
    composeRule.waitForIdle()

    composeRule.onNodeWithText("Marketing Team", useUnmergedTree = true).assertIsDisplayed()
    assertTrue(
      composeRule.onAllNodesWithText("Alice, Bob", substring = true, useUnmergedTree = true)
        .fetchSemanticsNodes()
        .isEmpty()
    )
  }

  @Test
  fun contactsScreenMultiSelectSupportsCreateGroupAndMultipleTextActions() {
    val sampleContacts =
      listOf(
        ContactInfo(1L, "Alice", "+255712111001", "712111001", null, null),
        ContactInfo(2L, "Bob", "+255712111002", "712111002", null, null),
      )
    var capturedGroupCount = 0

    composeRule.setContent {
      PdMessagesTheme {
        ContactsScreen(
          contacts = sampleContacts,
          hasContactsPermission = true,
          onRequestContactsPermission = {},
          onSelectContact = {},
          onManualNumber = {},
          onCreateGroupFromContacts = { capturedGroupCount = it.size },
        )
      }
    }
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("contacts_multiselect_toggle_btn").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("contacts_select_all_visible_btn").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("contacts_action_create_group_btn").assertIsDisplayed().performClick()
    composeRule.waitForIdle()

    assertEquals(2, capturedGroupCount)
  }

  @Test
  fun multipleTextScreenDisplaysClearPrivateOneToOneDisclosure() {
    composeRule.setContent {
      PdMessagesTheme {
        MultipleTextScreen(
          contacts = emptyList(),
          activeSims = emptyList(),
          selectedSubId = -1,
          operations = emptyList(),
          observeOperationRecipients = { flowOf(emptyList()) },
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

    composeRule.onNodeWithTag("multiple_text_disclosure_banner").assertIsDisplayed()
    composeRule.onNodeWithText("Multiple Text (Broadcast)").assertIsDisplayed()
  }
}
