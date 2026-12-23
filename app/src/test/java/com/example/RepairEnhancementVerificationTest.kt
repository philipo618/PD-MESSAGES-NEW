package com.example

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.telephony.SmsManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.printToString
import androidx.compose.ui.text.font.FontWeight
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.BlockedNumberEntity
import com.example.data.local.LocalMessageStatusEntity
import com.example.data.local.PdDatabase
import com.example.data.local.PreferencesRepository
import com.example.data.local.ThreadPreferenceEntity
import com.example.data.local.UserPreferences
import com.example.data.local.WallpaperRepository
import com.example.domain.Categorizer
import com.example.domain.ChatMessage
import com.example.domain.MessageStatus
import com.example.domain.ReplyProtocol
import com.example.domain.ReplyTarget
import com.example.security.BackupSmsRecord
import com.example.security.EncryptedBackupManager
import com.example.telephony.SmsEngine
import com.example.telephony.SmsStatusReceiver
import com.example.ui.components.ChatWallpaperContainer
import com.example.ui.components.TypographyPickerDialog
import com.example.ui.components.WallpaperCropPreviewDialog
import com.example.ui.screens.ConversationScreen
import com.example.ui.theme.FontStyleOption
import com.example.ui.theme.FontWeightOption
import com.example.ui.theme.PdMessagesTheme
import com.example.ui.theme.buildPdTypography
import java.io.File
import java.io.FileOutputStream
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
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class RepairEnhancementVerificationTest {

  @get:Rule val composeRule = createComposeRule()

  private lateinit var context: Context
  private lateinit var db: PdDatabase
  private lateinit var prefsRepo: PreferencesRepository
  private lateinit var wallpaperRepo: WallpaperRepository

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    db = Room.inMemoryDatabaseBuilder(context, PdDatabase::class.java).allowMainThreadQueries().build()
    prefsRepo = PreferencesRepository(context)
    wallpaperRepo = WallpaperRepository(context, prefsRepo, db.threadPreferenceDao())
    File(context.filesDir, "wallpapers").deleteRecursively()
  }

  @After
  fun tearDown() {
    db.close()
    File(context.filesDir, "wallpapers").deleteRecursively()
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
      tpStatus,
    )

  private fun createSampleImageFile(name: String, width: Int = 600, height: Int = 900): File {
    val file = File(context.cacheDir, name)
    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    bmp.eraseColor(AndroidColor.rgb(37, 99, 235))
    FileOutputStream(file).use { out ->
      bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
    }
    bmp.recycle()
    return file
  }

  // =========================================================================
  // 8.1 Universal SMS Reply Interoperability + STYLE 5 UI + Backward Compat
  // =========================================================================

  @Test
  fun outgoingRepliesAreUniversalPlainTextWithoutProprietaryTagsAndDecodeCleanly() {
    val targetWithColon =
      ReplyTarget(
        messageId = 101L,
        senderLabel = "Amina",
        originalBody = "Tukutane saa 10:30 pale Posta:\nUsichelewe tafadhali 😊🚀",
      )
    val encoded =
      ReplyProtocol.encodeOutgoingReply(
        userText = "Sawa nakuja sasa hivi!",
        replyTarget = targetWithColon,
        usePdMetadata = true, // must still NOT emit [[PD:R:...]]
        includePlainTextFallback = true,
      )

    assertFalse(encoded.isPdProtocol)
    assertFalse(encoded.wireBody.contains("[[PD:R:"))
    assertFalse(encoded.wireBody.contains("101"))
    assertFalse(encoded.wireBody.contains("*"))
    assertTrue(encoded.wireBody.startsWith("↩ Replying to: Tukutane saa 10:30 pale Posta:"))
    assertTrue(encoded.wireBody.endsWith("\n\nSawa nakuja sasa hivi!"))

    val decoded = ReplyProtocol.decodeIncomingBody(encoded.wireBody)
    assertEquals("Sawa nakuja sasa hivi!", decoded.displayBody)
    assertEquals("Tukutane saa 10:30 pale Posta: Usichelewe tafadhali 😊🚀", decoded.replyToSnippet)
    assertFalse(decoded.isPdProtocolReply)

    // Truncation near emoji surrogate pairs must never emit broken half-surrogate chars
    val emojiLong = "Habari njema " + "🎉".repeat(50)
    val truncated = ReplyProtocol.sanitizeSnippet(emojiLong, 72)
    assertTrue(truncated.endsWith("…"))
    assertFalse(Character.isHighSurrogate(truncated[truncated.length - 2]))

    // Backward compatibility for legacy [[PD:R:...]] history and malformed headers
    val legacy = ReplyProtocol.decodeIncomingBody("[[PD:R:88:Old message]]\nGot it")
    assertEquals("Got it", legacy.displayBody)
    assertEquals("Old message", legacy.replyToSnippet)
    assertEquals(88L, legacy.replyToMessageId)
    assertTrue(legacy.isPdProtocolReply)

    val malformed = ReplyProtocol.decodeIncomingBody("[[PD:R:corrupt]] Clean body")
    assertEquals("Clean body", malformed.displayBody)
    assertNull(malformed.replyToSnippet)
  }

  @Test
  fun conversationScreenRendersStyle5ReplyQuoteAndClearUnconfirmedStatus() {
    val messages =
      listOf(
        ChatMessage(
          id = 1L,
          trackingKey = "rx_1",
          threadId = 10L,
          address = "+255712345678",
          body = "Hutak au",
          timestamp = 1700000000L,
          isOutgoing = false,
          isRead = true,
          status = MessageStatus.RECEIVED,
        ),
        ChatMessage(
          id = 2L,
          trackingKey = "tx_2",
          threadId = 10L,
          address = "+255712345678",
          body = "wewe",
          timestamp = 1700000120L,
          isOutgoing = true,
          isRead = true,
          status = MessageStatus.UNCONFIRMED,
          replyToMessageId = 1L,
          replyToSender = "Hutak au",
          replyToSnippet = "Hutak au",
        ),
      )

    composeRule.setContent {
      PdMessagesTheme {
        ConversationScreen(
          address = "+255712345678",
          contactName = "Hutak au",
          contactPhotoUri = null,
          messages = messages,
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
    composeRule.waitForIdle()

    // STYLE 5 quote card rendered with "In reply to", italic quote, and separated reply body
    composeRule.onNodeWithTag("message_bubble_2").assertIsDisplayed()
    composeRule.onNodeWithTag("style5_reply_quote_2", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithText("In reply to", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithText("wewe", useUnmergedTree = true).assertIsDisplayed()

    // Honest "Sent" label shown when carrier report is not confirmed (never "Unconfirmed" or "Report N/A")
    composeRule.onNodeWithText("Sent", useUnmergedTree = true).assertIsDisplayed()
    assertTrue(
      composeRule.onAllNodesWithText("Unconfirmed", substring = true, ignoreCase = true, useUnmergedTree = true)
        .fetchSemanticsNodes()
        .isEmpty()
    )
    assertTrue(
      composeRule.onAllNodesWithText("Report N/A", substring = true, useUnmergedTree = true)
        .fetchSemanticsNodes()
        .isEmpty()
    )
  }

  // =========================================================================
  // 8.2 Delivery Report Accuracy & Clarity
  // =========================================================================

  @Test
  fun deliveryStatusLifecycleHandlesPendingUnavailableAndPreventsDowngrades(): Unit = runBlocking {
    val dao = PdDatabase.getInstance(context).localMessageStatusDao()
    val receiver = SmsStatusReceiver()

    // 1. CarrierPending -> PENDING (never DELIVERED), then valid TP-ST 0x00 -> DELIVERED, then late error does NOT downgrade
    val k1 = "tx_lifecycle_pending"
    dao.upsert(
      LocalMessageStatusEntity(
        trackingKey = k1,
        address = "+255712345678",
        displayBody = "Check status",
        wireBody = "Check status",
        timestamp = 1700001000L,
        status = MessageStatus.SENT.name,
        subscriptionId = 1,
        totalParts = 1,
      )
    )

    val pendingIntent =
      Intent(SmsEngine.ACTION_SMS_DELIVERED).apply {
        putExtra("pdu", buildStatusReportPdu(0x20))
        putExtra("format", "3gpp")
      }
    receiver.processStatusCallback(
      appContext = context,
      action = SmsEngine.ACTION_SMS_DELIVERED,
      trackingKey = k1,
      providerUriStr = null,
      recipient = "+255712345678",
      partIndex = 0,
      totalParts = 1,
      resultCode = Activity.RESULT_OK,
      radioErrorCode = -1,
      intent = pendingIntent,
    )
    assertEquals(MessageStatus.PENDING.name, dao.getByTrackingKey(k1)?.status)

    val deliveredIntent =
      Intent(SmsEngine.ACTION_SMS_DELIVERED).apply {
        putExtra("pdu", buildStatusReportPdu(0x00))
        putExtra("format", "3gpp")
      }
    receiver.processStatusCallback(
      appContext = context,
      action = SmsEngine.ACTION_SMS_DELIVERED,
      trackingKey = k1,
      providerUriStr = null,
      recipient = "+255712345678",
      partIndex = 0,
      totalParts = 1,
      resultCode = Activity.RESULT_OK,
      radioErrorCode = -1,
      intent = deliveredIntent,
    )
    assertEquals(MessageStatus.DELIVERED.name, dao.getByTrackingKey(k1)?.status)

    // Late/duplicate missing-PDU callback MUST NOT downgrade DELIVERED
    receiver.processStatusCallback(
      appContext = context,
      action = SmsEngine.ACTION_SMS_DELIVERED,
      trackingKey = k1,
      providerUriStr = null,
      recipient = "+255712345678",
      partIndex = 0,
      totalParts = 1,
      resultCode = Activity.RESULT_OK,
      radioErrorCode = -1,
      intent = Intent(SmsEngine.ACTION_SMS_DELIVERED),
    )
    assertEquals(MessageStatus.DELIVERED.name, dao.getByTrackingKey(k1)?.status)

    // 2. Missing PDU on unconfirmed message -> UNCONFIRMED
    val k2 = "tx_missing_pdu"
    dao.upsert(
      LocalMessageStatusEntity(
        trackingKey = k2,
        address = "+255712345678",
        displayBody = "No PDU",
        wireBody = "No PDU",
        timestamp = 1700001100L,
        status = MessageStatus.SENT.name,
        subscriptionId = 1,
        totalParts = 1,
      )
    )
    receiver.processStatusCallback(
      appContext = context,
      action = SmsEngine.ACTION_SMS_DELIVERED,
      trackingKey = k2,
      providerUriStr = null,
      recipient = "+255712345678",
      partIndex = 0,
      totalParts = 1,
      resultCode = Activity.RESULT_OK,
      radioErrorCode = -1,
      intent = Intent(SmsEngine.ACTION_SMS_DELIVERED),
    )
    assertEquals(MessageStatus.UNCONFIRMED.name, dao.getByTrackingKey(k2)?.status)

    // 3. Failed send cannot be overwritten by late SENT callback
    val k3 = "tx_failed_lock"
    dao.upsert(
      LocalMessageStatusEntity(
        trackingKey = k3,
        address = "+255712345678",
        displayBody = "Fail lock",
        wireBody = "Fail lock",
        timestamp = 1700001200L,
        status = MessageStatus.FAILED.name,
        subscriptionId = 1,
        totalParts = 1,
      )
    )
    receiver.processStatusCallback(
      appContext = context,
      action = SmsEngine.ACTION_SMS_SENT,
      trackingKey = k3,
      providerUriStr = null,
      recipient = "+255712345678",
      partIndex = 0,
      totalParts = 1,
      resultCode = Activity.RESULT_OK,
      radioErrorCode = -1,
      intent = Intent(SmsEngine.ACTION_SMS_SENT),
    )
    assertEquals(MessageStatus.FAILED.name, dao.getByTrackingKey(k3)?.status)
  }.let { }

  // =========================================================================
  // 8.3 Wallpaper Customization (Global, Individual, Mixed, Reset, Crop/Fit)
  // =========================================================================

  @Test
  fun wallpapersSupportGlobalIndividualMixedResetsAndCropFitStorage(): Unit = runBlocking {
    val srcA = createSampleImageFile("wp_src_a.png", 800, 600)
    val srcB = createSampleImageFile("wp_src_b.png", 600, 900)

    val convA = "+255711111111"
    val convB = "+255722222222"

    // 1. Set global built-in wallpaper
    wallpaperRepo.setGlobalBuiltInWallpaper("ocean_wave", fitMode = WallpaperRepository.FIT_CROP)
    val prefsGlobal = prefsRepo.preferencesFlow.first()
    val effA0 = WallpaperRepository.resolveEffectiveWallpaper(prefsGlobal, wallpaperRepo.observeThreadPreference(convA).first())
    assertEquals("ocean_wave", effA0.wallpaperId)
    assertFalse(effA0.isIndividualOverride)

    // 2. Set individual custom cropped wallpaper (FIT mode) for Conv A and built-in for Conv B
    val pathA =
      wallpaperRepo.saveConversationCroppedWallpaper(
        address = convA,
        threadId = 1L,
        sourceUri = Uri.fromFile(srcA),
        scale = 1.2f,
        offsetXFraction = 0.1f,
        offsetYFraction = -0.1f,
        dimAlpha = 0.35f,
        fitMode = WallpaperRepository.FIT_CONTAIN,
      )
    assertNotNull(pathA)
    val fileA = File(pathA!!)
    assertTrue(fileA.exists())
    val bmpA = BitmapFactory.decodeFile(pathA)
    assertNotNull(bmpA)
    assertEquals(1080, bmpA.width)
    assertEquals(1920, bmpA.height)
    bmpA.recycle()

    wallpaperRepo.setConversationBuiltInWallpaper(
      address = convB,
      threadId = 2L,
      wallpaperId = "violet_silk",
      dimAlpha = 0.2f,
      fitMode = WallpaperRepository.FIT_CROP,
    )

    val effA1 = WallpaperRepository.resolveEffectiveWallpaper(prefsRepo.preferencesFlow.first(), wallpaperRepo.observeThreadPreference(convA).first())
    val effB1 = WallpaperRepository.resolveEffectiveWallpaper(prefsRepo.preferencesFlow.first(), wallpaperRepo.observeThreadPreference(convB).first())
    assertTrue(effA1.isIndividualOverride)
    assertEquals("custom", effA1.wallpaperId)
    assertEquals(WallpaperRepository.FIT_CONTAIN, effA1.fitMode)
    assertEquals(0.35f, effA1.dimAlpha, 0.01f)
    assertTrue(effB1.isIndividualOverride)
    assertEquals("violet_silk", effB1.wallpaperId)

    // 3. Reset Conv B -> falls back to Global Default while Conv A remains untouched
    wallpaperRepo.resetConversationWallpaperToGlobal(convB)
    val effA2 = WallpaperRepository.resolveEffectiveWallpaper(prefsRepo.preferencesFlow.first(), wallpaperRepo.observeThreadPreference(convA).first())
    val effB2 = WallpaperRepository.resolveEffectiveWallpaper(prefsRepo.preferencesFlow.first(), wallpaperRepo.observeThreadPreference(convB).first())
    assertTrue(effA2.isIndividualOverride)
    assertTrue(fileA.exists())
    assertFalse(effB2.isIndividualOverride)
    assertEquals("ocean_wave", effB2.wallpaperId)

    // 4. Custom cropped wallpaper on Global Default + Reset All Conversations
    val globalPath =
      wallpaperRepo.saveGlobalCroppedWallpaper(
        sourceUri = Uri.fromFile(srcB),
        scale = 1.4f,
        offsetXFraction = 0f,
        offsetYFraction = 0f,
        dimAlpha = 0.25f,
        fitMode = WallpaperRepository.FIT_CROP,
      )
    assertNotNull(globalPath)
    assertTrue(File(globalPath!!).exists())

    wallpaperRepo.resetAllConversationWallpapersToGlobal()
    assertFalse("Per-conversation file should be cleaned up on Reset All", fileA.exists())
    assertTrue("Global file should stay intact on Reset All", File(globalPath).exists())

    val effAAfterResetAll = WallpaperRepository.resolveEffectiveWallpaper(prefsRepo.preferencesFlow.first(), wallpaperRepo.observeThreadPreference(convA).first())
    assertFalse(effAAfterResetAll.isIndividualOverride)
    assertEquals("custom", effAAfterResetAll.wallpaperId)
    assertEquals(globalPath, effAAfterResetAll.customWallpaperPath)

    srcA.delete()
    srcB.delete()
  }.let { }

  @Test
  fun wallpaperCropPreviewAndMissingFileFallbackWorkSafelyInCompose() {
    val srcFile = createSampleImageFile("crop_preview.png")
    var appliedFitMode = ""
    var appliedDim = -1f

    composeRule.setContent {
      PdMessagesTheme {
        ChatWallpaperContainer(
          wallpaperId = "custom",
          customWallpaperPath = "/nonexistent/corrupted/wallpaper.jpg",
          dimAlpha = 0.3f,
        ) {
          WallpaperCropPreviewDialog(
            sourceUri = Uri.fromFile(srcFile),
            initialDimAlpha = 0.2f,
            initialFitMode = "CROP",
            onDismiss = {},
            onApply = { _, _, _, dim, fit ->
              appliedDim = dim
              appliedFitMode = fit
            },
          )
        }
      }
    }
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("wallpaper_fit_fit_chip").performScrollTo().performClick()
    composeRule.onNodeWithTag("apply_cropped_wallpaper_btn").performClick()
    composeRule.waitForIdle()

    assertEquals("FIT", appliedFitMode)
    assertTrue(appliedDim >= 0f)
    srcFile.delete()
  }

  // =========================================================================
  // 8.4 Typography (11 Fonts, 4 Weights, Live Preview, System Reset)
  // =========================================================================

  @Test
  fun allElevenFontsAndFourWeightsResolveAndLivePreviewDialogWorks() {
    assertEquals(11, FontStyleOption.entries.size)
    assertEquals(4, FontWeightOption.entries.size)
    assertEquals(FontStyleOption.SYSTEM_DEFAULT, FontStyleOption.fromId("classic"))
    assertEquals(FontStyleOption.NUNITO, FontStyleOption.fromId("rounded"))
    assertEquals(FontStyleOption.LORA, FontStyleOption.fromId("modern"))

    for (style in FontStyleOption.entries) {
      for (weight in FontWeightOption.entries) {
        val typo = buildPdTypography(style.fontFamily, weight, 16f)
        assertEquals(weight.bodyWeight, typo.bodyLarge.fontWeight)
      }
    }
    assertEquals(FontWeight.Bold, FontWeightOption.BOLD.fontWeight)

    var selectedStyle: FontStyleOption? = null
    var selectedWeight: FontWeightOption? = null
    var didReset = false

    composeRule.setContent {
      PdMessagesTheme {
        TypographyPickerDialog(
          initialStyle = FontStyleOption.SYSTEM_DEFAULT,
          initialWeight = FontWeightOption.REGULAR,
          initialSizeSp = 15f,
          onDismiss = {},
          onResetDefault = { didReset = true },
          onApply = { st, wt, _ ->
            selectedStyle = st
            selectedWeight = wt
          },
        )
      }
    }
    composeRule.waitForIdle()

    // Live preview renders STYLE 5 sample reply card + font & weight selection
    composeRule.onNodeWithTag("typography_live_preview_card").assertIsDisplayed()
    composeRule.onNodeWithTag("font_weight_chip_${FontWeightOption.BOLD.id}").performScrollTo().performClick()
    composeRule.onNodeWithTag("font_picker_item_${FontStyleOption.INTER.id}").performScrollTo().performClick()
    composeRule.onNodeWithTag("apply_typography_btn").performClick()
    composeRule.waitForIdle()

    assertEquals(FontStyleOption.INTER, selectedStyle)
    assertEquals(FontWeightOption.BOLD, selectedWeight)

    // Verify Reset Default action
    composeRule.onNodeWithTag("typography_reset_default_btn").performClick()
    composeRule.waitForIdle()
    assertTrue(didReset)
  }

  // =========================================================================
  // 8.5 Room Migration 3 -> 4 & Backup Compatibility
  // =========================================================================

  @Test
  fun roomMigration3To4PreservesDataAndAddsPerThreadWallpaperColumns(): Unit = runBlocking {
    val dbName = "test_migration_3_4.db"
    context.deleteDatabase(dbName)

    val v3Callback =
      object : SupportSQLiteOpenHelper.Callback(3) {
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
              isMms INTEGER NOT NULL,
              totalParts INTEGER NOT NULL DEFAULT 1,
              sentPartsMask INTEGER NOT NULL DEFAULT 0,
              deliveredPartsMask INTEGER NOT NULL DEFAULT 0,
              isEmulatorSimulated INTEGER NOT NULL DEFAULT 0,
              simSlotIndex INTEGER NOT NULL DEFAULT -1,
              simDisplayLabel TEXT NOT NULL DEFAULT ''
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
              contactLookupKey TEXT NOT NULL DEFAULT '',
              contactId INTEGER NOT NULL DEFAULT -1,
              avatarType TEXT NOT NULL,
              builtinAvatarId TEXT,
              customImagePath TEXT,
              updatedAt INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
          )
          db.execSQL(
            """
            INSERT INTO thread_preferences VALUES ('${Categorizer.matchKey("+255712345678")}', 55, 1, 1, 0, NULL)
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
            .callback(v3Callback)
            .build()
        )
    helper.writableDatabase.close()
    helper.close()

    val migratedDb =
      Room.databaseBuilder(context, PdDatabase::class.java, dbName)
        .addMigrations(PdDatabase.MIGRATION_1_2, PdDatabase.MIGRATION_2_3, PdDatabase.MIGRATION_3_4, PdDatabase.MIGRATION_4_5, PdDatabase.MIGRATION_5_6, PdDatabase.MIGRATION_6_7, PdDatabase.MIGRATION_7_8, PdDatabase.MIGRATION_8_9, PdDatabase.MIGRATION_9_10)
        .allowMainThreadQueries()
        .build()

    val existingPref = migratedDb.threadPreferenceDao().getByKey(Categorizer.matchKey("+255712345678"))
    assertNotNull(existingPref)
    assertTrue(existingPref!!.isPinned)
    assertTrue(existingPref.isMuted)
    assertNull(existingPref.wallpaperId)
    assertNull(existingPref.wallpaperFitMode)

    migratedDb.threadPreferenceDao().upsert(
      existingPref.copy(
        wallpaperId = "sunset_dusk",
        wallpaperDimAlpha = 0.25f,
        wallpaperFitMode = "FIT",
      )
    )
    val updated = migratedDb.threadPreferenceDao().getByKey(Categorizer.matchKey("+255712345678"))
    assertEquals("sunset_dusk", updated?.wallpaperId)
    assertEquals("FIT", updated?.wallpaperFitMode)

    migratedDb.close()
    context.deleteDatabase(dbName)
  }.let { }

  @Test
  fun encryptedBackupRoundTripPreservesTypographyAndPerThreadWallpapers(): Unit = runBlocking {
    val tmpFile = File(context.cacheDir, "repair_backup.pdbak")
    val uri = Uri.fromFile(tmpFile)

    val prefs =
      UserPreferences(
        themeId = "purple",
        fontSizeSp = 17f,
        fontStyle = FontStyleOption.OUTFIT,
        fontWeight = FontWeightOption.SEMI_BOLD,
        wallpaperId = "violet_silk",
        wallpaperDimAlpha = 0.28f,
        wallpaperFitMode = "FIT",
      )
    val threadPref =
      ThreadPreferenceEntity(
        addressKey = "712345678",
        threadId = 12L,
        isPinned = true,
        isMuted = false,
        isArchived = false,
        wallpaperId = "emerald_leaf",
        wallpaperDimAlpha = 0.4f,
        wallpaperFitMode = "CROP",
      )

    val exportRes =
      EncryptedBackupManager.exportEncryptedBackup(
        context = context,
        destUri = uri,
        passphrase = "pd-repair-passphrase",
        preferences = prefs,
        blockedNumbers = listOf(BlockedNumberEntity("700000111", "+255700000111", "Spam")),
        threadPrefs = listOf(threadPref),
        scheduledSms = emptyList(),
        replyMeta = emptyList(),
        smsSnapshot = listOf(BackupSmsRecord("+255712345678", "Test", 1700000000L, 1, true)),
      )
    assertTrue(exportRes.isSuccess)

    val imported = EncryptedBackupManager.importEncryptedBackup(context, uri, "pd-repair-passphrase").getOrThrow()
    assertEquals(FontStyleOption.OUTFIT.id, imported.preferences.fontStyleId)
    assertEquals(FontWeightOption.SEMI_BOLD.id, imported.preferences.fontWeightId)
    assertEquals("FIT", imported.preferences.wallpaperFitMode)
    assertFalse(imported.preferences.usePdReplyMetadata)
    assertEquals(1, imported.threadPreferences.size)
    assertEquals("emerald_leaf", imported.threadPreferences[0].wallpaperId)
    assertEquals("CROP", imported.threadPreferences[0].wallpaperFitMode)

    tmpFile.delete()
  }.let { }
}
