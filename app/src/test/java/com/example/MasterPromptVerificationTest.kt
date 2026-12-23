package com.example

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.OfficialAnnouncementEntity
import com.example.data.local.PdDatabase
import com.example.data.local.PreferencesRepository
import com.example.data.local.UserPreferences
import com.example.domain.ContactInfo
import com.example.official.OfficialSanitizer
import com.example.telecom.CallSessionSnapshot
import com.example.telecom.CallUiState
import com.example.telecom.ManagedCallState
import com.example.ui.screens.CallScreen
import com.example.ui.screens.PhoneDialpadPanel
import com.example.ui.screens.isSwipeAnswerTriggered
import com.example.ui.theme.PdMessagesTheme
import com.example.ui.theme.PdThemeCatalog
import com.example.ui.theme.ThemeAppearanceMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi")
class MasterPromptVerificationTest {

  @get:Rule val composeRule = createComposeRule()

  private val context: Context
    get() = ApplicationProvider.getApplicationContext()

  @Test
  fun freshPreferencesDefaultCallInterfaceAndCustomFontOff(): Unit = runBlocking {
    val repo = PreferencesRepository(context)
    val prefs = repo.preferencesFlow.first()
    assertFalse("Custom Call Interface must default OFF", prefs.pdCallInterfaceEnabled)
    assertFalse("Phone Custom Font must default OFF", prefs.phoneCustomFontEnabled)
    assertEquals(ThemeAppearanceMode.CUSTOM, prefs.themeAppearanceMode)
  }

  @Test
  fun themeAppearanceModeResolvesSystemLightDarkAndAll15CustomThemes() {
    val sysLight = PdThemeCatalog.resolveEffectiveTheme(ThemeAppearanceMode.SYSTEM, "galaxy", systemIsDark = false)
    val sysDark = PdThemeCatalog.resolveEffectiveTheme(ThemeAppearanceMode.SYSTEM, "blue", systemIsDark = true)
    assertFalse(sysLight.isDark)
    assertTrue(sysDark.isDark)

    val forcedLight = PdThemeCatalog.resolveEffectiveTheme(ThemeAppearanceMode.LIGHT, "black", systemIsDark = true)
    val forcedDark = PdThemeCatalog.resolveEffectiveTheme(ThemeAppearanceMode.DARK, "blue", systemIsDark = false)
    assertFalse(forcedLight.isDark)
    assertTrue(forcedDark.isDark)

    assertEquals(16, PdThemeCatalog.allThemes.size)
    PdThemeCatalog.allThemes.forEach { spec ->
      val resolved = PdThemeCatalog.resolveEffectiveTheme(ThemeAppearanceMode.CUSTOM, spec.id, systemIsDark = false)
      assertEquals(spec.id, resolved.id)
    }
  }

  @Test
  fun dialpadKeypadCardGeometryNeverShiftsAcrossMatchStates() {
    val contacts =
      listOf(
        ContactInfo(
          id = 1L,
          name = "Alice One",
          phoneNumber = "0712000001",
          normalizedNumber = "712000001",
          photoUri = null,
          label = "Mobile",
        ),
        ContactInfo(
          id = 2L,
          name = "Alice Two",
          phoneNumber = "0712000002",
          normalizedNumber = "712000002",
          photoUri = null,
          label = "Mobile",
        ),
        ContactInfo(
          id = 3L,
          name = "Alice Three",
          phoneNumber = "0712000003",
          normalizedNumber = "712000003",
          photoUri = null,
          label = "Mobile",
        ),
      )
    val dialState = mutableStateOf("")
    composeRule.setContent {
      PdMessagesTheme(pdTheme = PdThemeCatalog.DarkBlue) {
        PhoneDialpadPanel(
          dialNumber = dialState.value,
          onDialNumberChange = { dialState.value = it },
          contacts = contacts,
          activeSims = emptyList(),
          selectedSubId = -1,
          isEmergencyNumber = false,
          onCallNumber = { _, _ -> },
          onSendSms = {},
          onSaveNewNumber = {},
          onOpenSimChooser = {},
          onShowNotice = {},
        )
      }
    }

    composeRule.waitForIdle()
    val yEmpty = composeRule.onNodeWithTag("phone_dialpad_keypad_card").getUnclippedBoundsInRoot().top

    // 3 matching contacts
    composeRule.runOnUiThread { dialState.value = "0712" }
    composeRule.waitForIdle()
    val yMultiMatch = composeRule.onNodeWithTag("phone_dialpad_keypad_card").getUnclippedBoundsInRoot().top

    // 1 matching contact
    composeRule.runOnUiThread { dialState.value = "0712000001" }
    composeRule.waitForIdle()
    val ySingleMatch = composeRule.onNodeWithTag("phone_dialpad_keypad_card").getUnclippedBoundsInRoot().top

    // 0 matching contacts
    composeRule.runOnUiThread { dialState.value = "999999" }
    composeRule.waitForIdle()
    val yNoMatch = composeRule.onNodeWithTag("phone_dialpad_keypad_card").getUnclippedBoundsInRoot().top

    assertEquals("Keypad top shifted with multiple matches", yEmpty.value, yMultiMatch.value, 0.5f)
    assertEquals("Keypad top shifted with single match", yEmpty.value, ySingleMatch.value, 0.5f)
    assertEquals("Keypad top shifted with no matches", yEmpty.value, yNoMatch.value, 0.5f)
  }

  @Test
  fun swipeAnswerHelperWorks360DegreesAndRejectsSubThreshold() {
    val threshold = 48f
    assertFalse(isSwipeAnswerTriggered(0f, 0f, threshold))
    assertFalse(isSwipeAnswerTriggered(30f, 30f, threshold)) // ~42.4 < 48
    assertTrue(isSwipeAnswerTriggered(50f, 0f, threshold)) // right
    assertTrue(isSwipeAnswerTriggered(-50f, 0f, threshold)) // left
    assertTrue(isSwipeAnswerTriggered(0f, -50f, threshold)) // up
    assertTrue(isSwipeAnswerTriggered(0f, 50f, threshold)) // down
    assertTrue(isSwipeAnswerTriggered(36f, -36f, threshold)) // diagonal ~50.9 >= 48
  }

  @Test
  fun incomingAndActiveCallScreensRenderRealControlsWithoutFakeRecordButton() {
    var answerCount = 0
    val ringingSnapshot =
      CallSessionSnapshot(
        callId = "ring_1",
        state = ManagedCallState.RINGING,
        phoneNumber = "+255700000111",
        contactDisplayName = "Incoming Caller",
        contactPhotoUri = null,
        carrierName = "AIRTEL",
        signalLevel = 3,
        connectTimeMillis = 0L,
        canHold = false,
        canSwap = false,
        canMerge = false,
      )
    val stateHolder = mutableStateOf(CallUiState(primaryCall = ringingSnapshot))

    composeRule.setContent {
      PdMessagesTheme(pdTheme = PdThemeCatalog.Black) {
        CallScreen(
          callState = stateHolder.value,
          preferences = UserPreferences(),
          contacts = emptyList(),
          onAnswerCall = { answerCount += 1 },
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
    composeRule.onNodeWithTag("incoming_pulsing_ring").assertIsDisplayed()
    composeRule.onNodeWithTag("call_decline_btn").assertIsDisplayed()
    composeRule.onNodeWithTag("call_answer_swipe_zone").assertIsDisplayed()
    // Accessible tap fallback triggers answer exactly once even if tapped twice quickly
    composeRule.onNodeWithTag("call_answer_btn").performClick()
    composeRule.onNodeWithTag("call_answer_btn").performClick()
    assertEquals(1, answerCount)

    // Switch to active call screen
    composeRule.runOnUiThread {
      stateHolder.value =
        CallUiState(
          primaryCall =
            ringingSnapshot.copy(
              state = ManagedCallState.ACTIVE,
              connectTimeMillis = System.currentTimeMillis() - 5_000L,
              canHold = true,
            )
        )
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("active_call_controls_card").assertIsDisplayed()
    composeRule.onNodeWithTag("call_btn_record").assertDoesNotExist()
    composeRule.onNodeWithTag("call_btn_speaker").assertIsDisplayed()
    composeRule.onNodeWithTag("call_btn_audio").assertIsDisplayed()
    composeRule.onNodeWithTag("call_btn_add").assertIsDisplayed()
    composeRule.onNodeWithTag("call_btn_keypad").assertIsDisplayed()
    composeRule.onNodeWithTag("call_btn_hold").assertIsDisplayed()
    composeRule.onNodeWithTag("call_btn_mute").assertIsDisplayed()
    composeRule.onNodeWithTag("call_btn_end").assertIsDisplayed()
  }

  @Test
  fun officialSanitizerStripsHtmlAndRejectsDangerousSchemes() {
    assertEquals("Hello World", OfficialSanitizer.sanitizeText("<b>Hello</b><script>alert(1)</script> World"))
    assertEquals("https://example.com/update", OfficialSanitizer.sanitizeHttpsUrl("https://example.com/update"))
    assertEquals("", OfficialSanitizer.sanitizeHttpsUrl("javascript:alert(1)"))
    assertEquals("", OfficialSanitizer.sanitizeHttpsUrl("data:text/html,<script>1</script>"))
    assertEquals("", OfficialSanitizer.sanitizeHttpsUrl("http://example.com/insecure"))
    assertEquals("https://official.pdmessages.org", OfficialSanitizer.sanitizeBackendBaseUrl("https://official.pdmessages.org/"))
    assertEquals("", OfficialSanitizer.sanitizeBackendBaseUrl("http://official.pdmessages.org"))
    assertEquals("http://10.0.2.2:8787", OfficialSanitizer.sanitizeBackendBaseUrl("http://10.0.2.2:8787/"))
  }

  @Test
  fun officialAnnouncementsTombstonePreventsReappearanceAfterLocalDelete(): Unit = runBlocking {
    val db =
      Room.inMemoryDatabaseBuilder(context, PdDatabase::class.java)
        .allowMainThreadQueries()
        .build()
    try {
      val dao = db.officialAnnouncementDao()
      val a1 =
        OfficialAnnouncementEntity(
          id = "ann_1",
          title = "Welcome",
          body = "First official notice",
          publishedAt = 1000L,
          updatedAt = 1000L,
        )
      val a2 =
        OfficialAnnouncementEntity(
          id = "ann_2",
          title = "Security",
          body = "Second official notice",
          publishedAt = 2000L,
          updatedAt = 2000L,
        )

      val firstInserted = dao.upsertSyncedBatch(listOf(a1, a2))
      assertEquals(2, firstInserted.size)
      assertEquals(2, dao.observeVisible().first().size)
      assertEquals(2, dao.observeUnreadCount().first())

      // Delete a1 locally -> creates tombstone
      dao.deleteLocallyWithTombstone("ann_1")
      assertEquals(listOf("ann_2"), dao.observeVisible().first().map { it.id })

      // Re-sync payload still containing a1 must NOT resurrect a1
      val resyncInserted = dao.upsertSyncedBatch(listOf(a1, a2))
      assertEquals(0, resyncInserted.size)
      assertEquals(listOf("ann_2"), dao.observeVisible().first().map { it.id })
    } finally {
      db.close()
    }
  }

  @Test
  fun migration8To9CreatesOfficialTablesWithoutDestroyingExistingV8Rows() {
    val helper =
      androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
        .name("test_mig_8_9.db")
        .callback(
          object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(8) {
            override fun onCreate(db: SupportSQLiteDatabase) {
              db.execSQL(
                "CREATE TABLE IF NOT EXISTS blocked_numbers (normalizedKey TEXT NOT NULL PRIMARY KEY, displayNumber TEXT NOT NULL, label TEXT NOT NULL, addedAt INTEGER NOT NULL)"
              )
              db.execSQL(
                "INSERT INTO blocked_numbers (normalizedKey, displayNumber, label, addedAt) VALUES ('255700123456', '+255700123456', 'Spam', 12345)"
              )
            }

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
          }
        )
        .build()

    val sqlite = FrameworkSQLiteOpenHelperFactory().create(helper).writableDatabase
    try {
      PdDatabase.MIGRATION_8_9.migrate(sqlite)
      sqlite.query("SELECT displayNumber FROM blocked_numbers WHERE normalizedKey = '255700123456'").use { c ->
        assertTrue(c.moveToFirst())
        assertEquals("+255700123456", c.getString(0))
      }
      sqlite.query("SELECT name FROM sqlite_master WHERE type='table' AND name='official_announcements'").use { c ->
        assertTrue("official_announcements table must exist", c.moveToFirst())
      }
      sqlite.query("SELECT name FROM sqlite_master WHERE type='table' AND name='official_announcement_tombstones'").use { c ->
        assertTrue("official_announcement_tombstones table must exist", c.moveToFirst())
      }
    } finally {
      sqlite.close()
      context.deleteDatabase("test_mig_8_9.db")
    }
  }

  @Test
  fun officialAvatarUrlResolverValidatesHttpsAndSafeRelativePathsOnly() {
    val base = "https://official.pdmessages.org"
    assertEquals(
      "https://official.pdmessages.org/api/v1/channel/avatar?v=123",
      OfficialSanitizer.resolveAvatarUrl("/api/v1/channel/avatar?v=123", base),
    )
    assertEquals(
      "https://cdn.example.com/logo.png",
      OfficialSanitizer.resolveAvatarUrl("https://cdn.example.com/logo.png", base),
    )
    assertEquals("", OfficialSanitizer.resolveAvatarUrl("/api/v1/channel/avatar/../../secret", base))
    assertEquals("", OfficialSanitizer.resolveAvatarUrl("javascript:alert(1)", base))
    assertEquals("", OfficialSanitizer.resolveAvatarUrl("http://cdn.example.com/logo.png", base))
    assertEquals("", OfficialSanitizer.resolveAvatarUrl("data:image/svg+xml;base64,abc", base))
  }

  @Test
  fun officialChatIsHiddenWhenEmptyAndDeletableFromInboxWhenPresent() {
    val hasMessages = mutableStateOf(false)
    var deletedCount = 0

    composeRule.setContent {
      PdMessagesTheme {
        com.example.ui.screens.ChatsScreen(
          conversations = emptyList(),
          selectedCategory = com.example.domain.ConversationCategory.ALL,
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
          officialHasMessages = hasMessages.value,
          officialUnreadCount = if (hasMessages.value) 1 else 0,
          officialLatestTitle = if (hasMessages.value) "Welcome Update" else "",
          officialLatestTimestamp = if (hasMessages.value) 1_700_000_000_000L else 0L,
          officialChannelDisplayName = "PD Team Official",
          onDeleteOfficialConversation = {
            deletedCount += 1
            hasMessages.value = false
          },
        )
      }
    }

    composeRule.waitForIdle()
    // Fresh install / empty: official chat must NOT be fixed or visible in Inbox
    composeRule.onNodeWithTag("inbox_official_channel_card").assertDoesNotExist()

    // Announcement arrives: official chat appears like a normal message thread
    composeRule.runOnUiThread { hasMessages.value = true }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("inbox_official_channel_card").assertIsDisplayed()
    composeRule.onNodeWithTag("inbox_official_delete_btn").performClick()
    composeRule.waitForIdle()
    // Confirm dialog deletes the local official conversation
    composeRule.onNodeWithTag("inbox_official_channel_card").assertIsDisplayed()
    composeRule.onNodeWithText("Delete").performClick()
    composeRule.waitForIdle()
    assertEquals(1, deletedCount)
    composeRule.onNodeWithTag("inbox_official_channel_card").assertDoesNotExist()
  }
}
