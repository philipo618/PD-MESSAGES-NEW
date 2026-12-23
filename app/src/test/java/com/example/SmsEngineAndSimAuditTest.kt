package com.example

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.provider.Telephony
import android.telephony.SmsManager
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.LocalMessageStatusEntity
import com.example.data.local.PdDatabase
import com.example.domain.MessageStatus
import com.example.telephony.DeliveryReportParser
import com.example.telephony.ParsedDeliveryReport
import com.example.telephony.SimManager
import com.example.telephony.SimResolutionResult
import com.example.telephony.SmsEngine
import com.example.telephony.SmsStatusReceiver
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSubscriptionManager

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SmsEngineAndSimAuditTest {

  private lateinit var context: Context
  private lateinit var db: PdDatabase

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    db = PdDatabase.getInstance(context)
    Settings.Global.putInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0)
  }

  @After
  fun tearDown() {
    ShadowSubscriptionManager.reset()
  }

  private fun buildStatusReportPdu(tpStatus: Byte): ByteArray =
    byteArrayOf(
      0x00, // SCA length
      0x06, // TP-MTI = 2 (SMS-STATUS-REPORT) | TP-MMS
      0x01, // TP-MR
      0x0B,
      0x91.toByte(),
      0x52,
      0x57,
      0x21,
      0x43,
      0x65,
      0xF8.toByte(), // TP-RA
      0x62,
      0x11,
      0x62,
      0x21,
      0x00,
      0x00,
      0x00, // TP-SCTS
      0x62,
      0x11,
      0x62,
      0x21,
      0x00,
      0x50,
      0x00, // TP-DT
      tpStatus, // TP-ST
    )

  private fun buildSmsDeliverPdu(): ByteArray =
    byteArrayOf(
      0x00, // SCA length
      0x04, // TP-MTI = 0 (SMS-DELIVER)
      0x0B,
      0x91.toByte(),
      0x52,
      0x57,
      0x21,
      0x43,
      0x65,
      0xF8.toByte(), // TP-OA
      0x00, // TP-PID
      0x00, // TP-DCS
      0x62,
      0x11,
      0x62,
      0x21,
      0x00,
      0x00,
      0x00, // TP-SCTS
      0x02, // TP-UDL
      0xC8.toByte(),
      0x34, // "Hi"
    )

  @Test
  fun deliveryReportParserValidatesRealPduAndRejectsFakeOrPendingReports() {
    // 1. Confirmed complete TP-ST = 0x00
    val confirmed =
      DeliveryReportParser.parse(
        Activity.RESULT_OK,
        buildStatusReportPdu(0x00),
        "3gpp",
      )
    assertTrue("Expected ConfirmedDelivered, got $confirmed", confirmed is ParsedDeliveryReport.ConfirmedDelivered)

    // 2. Temporary error / SMSC still trying TP-ST = 0x20 (32) -> CarrierPending (NOT Delivered!)
    val pending =
      DeliveryReportParser.parse(
        Activity.RESULT_OK,
        buildStatusReportPdu(0x20),
        "3gpp",
      )
    assertTrue("Expected CarrierPending, got $pending", pending is ParsedDeliveryReport.CarrierPending)

    // 3. Permanent error TP-ST = 0x40 (64) -> CarrierFailedOrUnavailable (NOT Delivered!)
    val failed =
      DeliveryReportParser.parse(
        Activity.RESULT_OK,
        buildStatusReportPdu(0x40),
        "3gpp",
      )
    assertTrue("Expected CarrierFailedOrUnavailable, got $failed", failed is ParsedDeliveryReport.CarrierFailedOrUnavailable)

    // 4. Forwarded without confirmation TP-ST = 0x01 -> NOT ConfirmedDelivered
    val unconfirmed =
      DeliveryReportParser.parse(
        Activity.RESULT_OK,
        buildStatusReportPdu(0x01),
        "3gpp",
      )
    assertTrue(unconfirmed is ParsedDeliveryReport.CarrierFailedOrUnavailable)

    // 5. Missing PDU even with RESULT_OK -> InvalidOrMissingPdu (never blindly mark DELIVERED!)
    val missingPdu = DeliveryReportParser.parse(Activity.RESULT_OK, null, "3gpp")
    assertTrue(missingPdu is ParsedDeliveryReport.InvalidOrMissingPdu)

    // 6. Non-status-report PDU (SMS-DELIVER) -> InvalidOrMissingPdu
    val wrongPduType = DeliveryReportParser.parse(Activity.RESULT_OK, buildSmsDeliverPdu(), "3gpp")
    assertTrue(wrongPduType is ParsedDeliveryReport.InvalidOrMissingPdu)

    // 7. Non-OK resultCode -> CarrierFailedOrUnavailable
    val badResult =
      DeliveryReportParser.parse(
        SmsManager.RESULT_ERROR_GENERIC_FAILURE,
        buildStatusReportPdu(0x00),
        "3gpp",
      )
    assertTrue(badResult is ParsedDeliveryReport.CarrierFailedOrUnavailable)
  }

  @Test
  fun statusReceiverMultipartAndIsolationPreventFalseSentOrDelivered(): Unit = runBlocking {
    val dao = db.localMessageStatusDao()
    val receiver = SmsStatusReceiver()

    val key1 = "tx_audit_multi_1"
    dao.upsert(
      LocalMessageStatusEntity(
        trackingKey = key1,
        address = "+255712345678",
        displayBody = "Part 1 + Part 2",
        wireBody = "Part 1 + Part 2",
        timestamp = 1700000100L,
        status = MessageStatus.SENDING.name,
        subscriptionId = 7,
        totalParts = 2,
      )
    )

    // Part 0 sent -> must stay SENDING
    receiver.processStatusCallback(
      appContext = context,
      action = SmsEngine.ACTION_SMS_SENT,
      trackingKey = key1,
      providerUriStr = null,
      recipient = "+255712345678",
      partIndex = 0,
      totalParts = 2,
      resultCode = Activity.RESULT_OK,
      radioErrorCode = -1,
      intent = Intent(SmsEngine.ACTION_SMS_SENT),
    )
    assertEquals(MessageStatus.SENDING.name, dao.getByTrackingKey(key1)?.status)

    // Part 1 sent -> now transitions to SENT
    receiver.processStatusCallback(
      appContext = context,
      action = SmsEngine.ACTION_SMS_SENT,
      trackingKey = key1,
      providerUriStr = null,
      recipient = "+255712345678",
      partIndex = 1,
      totalParts = 2,
      resultCode = Activity.RESULT_OK,
      radioErrorCode = -1,
      intent = Intent(SmsEngine.ACTION_SMS_SENT),
    )
    assertEquals(MessageStatus.SENT.name, dao.getByTrackingKey(key1)?.status)

    // Part 0 delivered with valid PDU -> must still be SENT (waiting for Part 1)
    val delIntent0 =
      Intent(SmsEngine.ACTION_SMS_DELIVERED).apply {
        putExtra("pdu", buildStatusReportPdu(0x00))
        putExtra("format", "3gpp")
      }
    receiver.processStatusCallback(
      appContext = context,
      action = SmsEngine.ACTION_SMS_DELIVERED,
      trackingKey = key1,
      providerUriStr = null,
      recipient = "+255712345678",
      partIndex = 0,
      totalParts = 2,
      resultCode = Activity.RESULT_OK,
      radioErrorCode = -1,
      intent = delIntent0,
    )
    assertEquals(MessageStatus.SENT.name, dao.getByTrackingKey(key1)?.status)
    assertNull(dao.getByTrackingKey(key1)?.deliveryTimestamp)

    // Part 1 delivered with valid PDU -> now DELIVERED!
    val delIntent1 =
      Intent(SmsEngine.ACTION_SMS_DELIVERED).apply {
        putExtra("pdu", buildStatusReportPdu(0x00))
        putExtra("format", "3gpp")
      }
    receiver.processStatusCallback(
      appContext = context,
      action = SmsEngine.ACTION_SMS_DELIVERED,
      trackingKey = key1,
      providerUriStr = null,
      recipient = "+255712345678",
      partIndex = 1,
      totalParts = 2,
      resultCode = Activity.RESULT_OK,
      radioErrorCode = -1,
      intent = delIntent1,
    )
    assertEquals(MessageStatus.DELIVERED.name, dao.getByTrackingKey(key1)?.status)
    assertTrue((dao.getByTrackingKey(key1)?.deliveryTimestamp ?: 0L) > 0L)

    // Now test failure on Part 0 followed by OK on Part 1 -> MUST remain FAILED
    val key2 = "tx_audit_fail_part"
    dao.upsert(
      LocalMessageStatusEntity(
        trackingKey = key2,
        address = "+255712345678",
        displayBody = "Failing multipart",
        wireBody = "Failing multipart",
        timestamp = 1700000200L,
        status = MessageStatus.SENDING.name,
        subscriptionId = 7,
        totalParts = 2,
      )
    )
    receiver.processStatusCallback(
      appContext = context,
      action = SmsEngine.ACTION_SMS_SENT,
      trackingKey = key2,
      providerUriStr = null,
      recipient = "+255712345678",
      partIndex = 0,
      totalParts = 2,
      resultCode = SmsManager.RESULT_ERROR_NO_SERVICE,
      radioErrorCode = 38,
      intent = Intent(SmsEngine.ACTION_SMS_SENT),
    )
    assertEquals(MessageStatus.FAILED.name, dao.getByTrackingKey(key2)?.status)
    assertTrue(dao.getByTrackingKey(key2)?.errorDetail?.contains("errorCode=38") == true)

    // Late part 1 success must NOT overwrite FAILED
    receiver.processStatusCallback(
      appContext = context,
      action = SmsEngine.ACTION_SMS_SENT,
      trackingKey = key2,
      providerUriStr = null,
      recipient = "+255712345678",
      partIndex = 1,
      totalParts = 2,
      resultCode = Activity.RESULT_OK,
      radioErrorCode = -1,
      intent = Intent(SmsEngine.ACTION_SMS_SENT),
    )
    assertEquals(MessageStatus.FAILED.name, dao.getByTrackingKey(key2)?.status)

    // PendingIntent URI uniqueness across keys & parts
    val uriA = SmsEngine.buildUniqueStatusUri("tx_1", SmsEngine.ACTION_SMS_SENT, 0)
    val uriB = SmsEngine.buildUniqueStatusUri("tx_1", SmsEngine.ACTION_SMS_DELIVERED, 0)
    val uriC = SmsEngine.buildUniqueStatusUri("tx_2", SmsEngine.ACTION_SMS_SENT, 0)
    assertNotEquals(uriA, uriB)
    assertNotEquals(uriA, uriC)
  }.let { }

  @Test
  fun simManagerDetectsArbitraryCarriersDualSimAndMissingSimWithoutHardcoding() {
    val app = ApplicationProvider.getApplicationContext<android.app.Application>()
    shadowOf(app.packageManager).setSystemFeature(PackageManager.FEATURE_TELEPHONY, true)
    shadowOf(app).grantPermissions(android.Manifest.permission.READ_PHONE_STATE)

    val subManager = context.getSystemService(SubscriptionManager::class.java)
    val telManager = context.getSystemService(TelephonyManager::class.java)
    shadowOf(telManager).setSimState(TelephonyManager.SIM_STATE_READY)
    shadowOf(telManager).setSimState(0, TelephonyManager.SIM_STATE_READY)
    shadowOf(telManager).setSimState(1, TelephonyManager.SIM_STATE_READY)

    val simManager = SimManager(context)

    // 1. 0 active SIMs -> Unavailable
    shadowOf(subManager).setActiveSubscriptionInfos()
    val noSimRes = simManager.resolveSendingSubscription(-1)
    assertTrue("Expected Unavailable when 0 SIMs, got $noSimRes", noSimRes is SimResolutionResult.Unavailable)

    // 2. Dual-SIM with non-US arbitrary carriers (Vodacom subId=7 slot 0, Yas subId=12 slot 1)
    val subVodacom =
      ShadowSubscriptionManager.SubscriptionInfoBuilder.newBuilder()
        .setId(7)
        .setSimSlotIndex(0)
        .setDisplayName("Vodacom TZ")
        .setCarrierName("Vodacom")
        .setCountryIso("tz")
        .buildSubscriptionInfo()
    val subYas =
      ShadowSubscriptionManager.SubscriptionInfoBuilder.newBuilder()
        .setId(12)
        .setSimSlotIndex(1)
        .setDisplayName("Yas TZ")
        .setCarrierName("Yas")
        .setCountryIso("tz")
        .buildSubscriptionInfo()
    shadowOf(subManager).setActiveSubscriptionInfos(subVodacom, subYas)

    // OS Default = Ask every time (-1) and preferredSubId = -1 -> requires user pick instead of guessing slot 0!
    ShadowSubscriptionManager.setDefaultSmsSubscriptionId(SubscriptionManager.INVALID_SUBSCRIPTION_ID)
    val askRes = simManager.resolveSendingSubscription(-1)
    assertTrue("Dual SIM without OS default must require explicit choice, got $askRes (sims=${simManager.activeSims.value})", askRes is SimResolutionResult.Unavailable)

    // OS Default = subId 12 (Slot 2 / Yas) -> respects OS Default rather than assuming SIM 1 / subId 1!
    ShadowSubscriptionManager.setDefaultSmsSubscriptionId(12)
    val osDefaultRes = simManager.resolveSendingSubscription(-1)
    assertTrue("Expected Ready for OS default subId=12, got $osDefaultRes (sims=${simManager.activeSims.value}, env=${simManager.environmentState.value})", osDefaultRes is SimResolutionResult.Ready)
    assertEquals(12, (osDefaultRes as SimResolutionResult.Ready).subscriptionId)
    assertEquals(2, simManager.activeSims.value.size)
    assertEquals("Vodacom", simManager.activeSims.value[0].carrierName)
    assertEquals("Yas", simManager.activeSims.value[1].carrierName)
    assertFalse(osDefaultRes.sim?.shortLabel?.contains("T-Mobile", ignoreCase = true) == true)

    // 3. Removed SIM: user explicitly had subId=7 selected, now only subId=12 remains -> Unavailable
    shadowOf(subManager).setActiveSubscriptionInfos(subYas)
    val removedRes = simManager.resolveSendingSubscription(7)
    assertTrue("Removed preferred SIM should not silently send via another SIM", removedRes is SimResolutionResult.Unavailable)

    // 4. Airplane mode active -> Unavailable
    Settings.Global.putInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 1)
    val airplaneRes = simManager.resolveSendingSubscription(12)
    assertTrue(airplaneRes is SimResolutionResult.Unavailable)
  }

  @Test
  fun roomMigration1To2PreservesExistingRows(): Unit = runBlocking {
    val dbName = "test_migration_1_2.db"
    context.deleteDatabase(dbName)

    val callback =
      object : SupportSQLiteOpenHelper.Callback(1) {
        override fun onCreate(db: SupportSQLiteDatabase) {
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS thread_preferences (
              addressKey TEXT NOT NULL PRIMARY KEY,
              threadId INTEGER NOT NULL,
              isPinned INTEGER NOT NULL,
              isMuted INTEGER NOT NULL,
              isArchived INTEGER NOT NULL,
              customNotificationSoundUri TEXT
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
              isMms INTEGER NOT NULL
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
            INSERT INTO local_message_status
            VALUES ('tx_old_1', 10, 5, '+255712000111', 'Hello', 'Hello', 1700000000, 1, 'SENT', 7, NULL, NULL, NULL, NULL, 0)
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
            .callback(callback)
            .build()
        )
    helper.writableDatabase.close()
    helper.close()

    val migratedDb =
      Room.databaseBuilder(context, PdDatabase::class.java, dbName)
        .addMigrations(PdDatabase.MIGRATION_1_2, PdDatabase.MIGRATION_2_3, PdDatabase.MIGRATION_3_4, PdDatabase.MIGRATION_4_5, PdDatabase.MIGRATION_5_6, PdDatabase.MIGRATION_6_7, PdDatabase.MIGRATION_7_8, PdDatabase.MIGRATION_8_9, PdDatabase.MIGRATION_9_10)
        .allowMainThreadQueries()
        .build()

    // Ensure full v4 schema runs cleanly and preserves v1->v2->v3->v4 rows:
    val cursor = migratedDb.openHelper.writableDatabase.query("SELECT * FROM local_message_status WHERE trackingKey = 'tx_old_1'")
    assertTrue(cursor.moveToFirst())
    assertEquals("+255712000111", cursor.getString(cursor.getColumnIndexOrThrow("address")))
    assertEquals(1, cursor.getInt(cursor.getColumnIndexOrThrow("totalParts")))
    assertEquals(0L, cursor.getLong(cursor.getColumnIndexOrThrow("sentPartsMask")))
    cursor.close()
    migratedDb.close()
    context.deleteDatabase(dbName)
  }.let { }
}
