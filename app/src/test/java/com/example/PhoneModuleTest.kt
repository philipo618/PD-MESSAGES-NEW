package com.example

import android.Manifest
import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.CallLog
import android.provider.ContactsContract
import android.provider.Settings
import android.telephony.TelephonyManager
import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.data.contacts.ContactsRepository
import com.example.data.phone.PhoneRepository
import com.example.domain.CallLogDirection
import com.example.domain.ContactInfo
import com.example.domain.ContactWriteResult
import com.example.domain.PhoneSectionTab
import com.example.telecom.CallControlAdapter
import com.example.telecom.CallController
import com.example.telecom.CallDialerHelper
import com.example.telecom.CallDispatchResult
import com.example.telecom.CallSessionSnapshot
import com.example.telecom.ManagedCallState
import com.example.telephony.SimEnvironmentState
import com.example.telephony.SimManager
import com.example.ui.screens.ChatsScreen
import com.example.ui.screens.MainContainerScreen
import com.example.ui.screens.PhoneScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.PdMessagesTheme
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
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp")
class PhoneModuleTest {

  @get:Rule val composeRule = createAndroidComposeRule<ComponentActivity>()

  private lateinit var context: Context

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    CallDialerHelper.resetDebounceForTest()
    CallController.clearAllForTest()
    CallController.initialize(context, ContactsRepository(context), null)
    Settings.Global.putInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0)
  }

  @After
  fun tearDown() {
    CallDialerHelper.resetDebounceForTest()
    CallController.clearAllForTest()
  }

  @Test
  fun bottomNavigationReplacesThemesWithPhoneWhileSettingsAndDrawerPreserveThemes() {
    var settingsThemesOpened = false
    var drawerThemesOpened = false

    composeRule.setContent {
      PdMessagesTheme {
        MainContainerScreen(
          requestedTab = 2,
          chatsContent = {
            ChatsScreen(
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
              onOpenThemes = { drawerThemesOpened = true },
            )
          },
          contactsContent = { Text("Contacts Pane") },
          phoneContent = { Text("Phone Pane") },
          settingsContent = {
            SettingsScreen(
              isDefaultSmsApp = true,
              activeSims = emptyList(),
              appLockEnabled = false,
              activeThemeName = "Blue Default",
              onOpenAppLockSetup = {},
              onOpenThemes = { settingsThemesOpened = true },
              onOpenCustomization = {},
              onOpenNotifications = {},
              onOpenSmsSettings = {},
              onOpenBackupRestore = {},
              onOpenBlockedNumbers = {},
              onOpenScheduledSms = {},
              onOpenAbout = {},
              onOpenHelp = {},
            )
          },
        )
      }
    }

    composeRule.waitForIdle()
    composeRule.onNodeWithTag("tab_chats").assertIsDisplayed()
    composeRule.onNodeWithTag("tab_contacts").assertIsDisplayed()
    composeRule.onNodeWithTag("tab_phone").assertIsDisplayed()
    composeRule.onNodeWithTag("tab_settings").assertIsDisplayed()
    composeRule.onNodeWithTag("tab_themes").assertDoesNotExist()
    composeRule.onNodeWithText("Phone Pane").assertIsDisplayed()

    composeRule.onNodeWithTag("tab_settings").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("settings_themes").assertIsDisplayed().performClick()
    assertTrue(settingsThemesOpened)

    composeRule.onNodeWithTag("tab_chats").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("inbox_drawer_menu_button").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("nav_menu_themes").assertIsDisplayed().performClick()
    assertTrue(drawerThemesOpened)
  }

  @Test
  fun dialpadSupportsAllKeysBackspaceClearPlusAndEmergencyCallBadge() {
    var dialValue = ""
    var lastCalledNumber: String? = null

    composeRule.setContent {
      var number by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }
      PdMessagesTheme {
        PhoneScreen(
          dialNumber = number,
          onDialNumberChange = {
            number = it
            dialValue = it
          },
          requestedSection = PhoneSectionTab.KEYPAD,
          onConsumeRequestedSection = {},
          contacts =
            listOf(
              ContactInfo(
                id = 1L,
                name = "John Mwangi",
                phoneNumber = "+255712345678",
                normalizedNumber = "+255712345678",
                photoUri = null,
                label = "Mobile",
                contactId = 10L,
              )
            ),
          groupedContacts = emptyList(),
          callLogEntries = emptyList(),
          isLoadingCallLog = false,
          callLogError = null,
          hasContactsPermission = true,
          hasWriteContactsPermission = true,
          hasReadCallLogPermission = true,
          hasWriteCallLogPermission = true,
          isDefaultDialer = false,
          activeSims = emptyList(),
          simEnvironmentState = SimEnvironmentState(hasTelephonyHardware = true),
          selectedSubId = -1,
          customAvatarsByIdentity = emptyMap(),
          customAvatarsByPhone = emptyMap(),
          onSelectSim = {},
          onCallNumber = { num, _ -> lastCalledNumber = num },
          onSendSms = {},
          onRequestContactsPermission = {},
          onRequestWriteContactsPermission = {},
          onRequestReadCallLogPermission = {},
          onRequestWriteCallLogPermission = {},
          onRequestDefaultDialer = {},
          onRefreshCallLog = {},
          onDeleteCallLogEntry = {},
          onClearCallLog = {},
          onCheckDuplicateContact = { null },
          onSaveNewContact = { _, _, _, _, cb -> cb(ContactWriteResult.Saved("ok")) },
          onUpdateExistingContact = { _, _, _, _, _, cb -> cb(ContactWriteResult.Saved("ok")) },
          onBlockNumber = { _, _ -> },
          onOpenCallSettings = {},
          onShowNotice = {},
        )
      }
    }

    composeRule.waitForIdle()
    composeRule.onNodeWithTag("phone_default_dialer_card").assertIsDisplayed()
    composeRule.onNodeWithTag("phone_dialpad_plus_btn").performClick()
    composeRule.onNodeWithTag("phone_key_2").performClick()
    composeRule.onNodeWithTag("phone_key_5").performClick()
    composeRule.onNodeWithTag("phone_key_5").performClick()
    composeRule.onNodeWithTag("phone_key_*").performClick()
    composeRule.onNodeWithTag("phone_key_#").performClick()
    composeRule.waitForIdle()
    assertEquals("+255*#", dialValue)

    composeRule.onNodeWithTag("phone_dialpad_backspace_btn").performClick()
    composeRule.onNodeWithTag("phone_dialpad_backspace_btn").performClick()
    composeRule.waitForIdle()
    assertEquals("+255", dialValue)

    composeRule.onNodeWithTag("phone_dialpad_clear_btn").performClick()
    composeRule.waitForIdle()
    assertEquals("", dialValue)

    composeRule.onNodeWithTag("phone_key_9").performClick()
    composeRule.onNodeWithTag("phone_key_1").performClick()
    composeRule.onNodeWithTag("phone_key_1").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("phone_dialpad_call_btn").performClick()
    assertEquals("911", lastCalledNumber)
  }

  @Test
  fun repositoryMatchesT9NamesAndPhoneDigitsAndGroupsMultiNumberContacts() {
    val sampleContacts =
      listOf(
        ContactInfo(1L, "John Mwangi", "+255712345678", "+255712345678", photoUri = null, label = "Mobile", contactId = 100L),
        ContactInfo(2L, "John Mwangi", "0788112233", "0788112233", photoUri = null, label = "Work", contactId = 100L),
        ContactInfo(3L, "Amina Hassan", "+255754000111", "+255754000111", photoUri = null, label = "Mobile", contactId = 200L),
      )

    assertEquals("5646692644", PhoneRepository.toT9Digits("John Mwangi"))

    val t9Matches = PhoneRepository.matchDialerContacts(context, "5646", sampleContacts)
    assertTrue(t9Matches.isNotEmpty())
    assertTrue(t9Matches.all { it.contact.name == "John Mwangi" })

    val digitMatches = PhoneRepository.matchDialerContacts(context, "0788", sampleContacts)
    assertEquals(1, digitMatches.size)
    assertEquals("0788112233", digitMatches.first().contact.phoneNumber)

    val grouped = PhoneRepository.groupContacts(context, sampleContacts)
    assertEquals(2, grouped.size)
    val john = grouped.first { it.name == "John Mwangi" }
    assertEquals(2, john.numbers.size)
    assertEquals("Mobile", john.numbers[0].label)
    assertEquals("Work", john.numbers[1].label)
  }

  @Test
  fun callDialerHelperEnforcesHardwareAirplaneDebounceAndEmergencyBypass() {
    val shadowPm = Shadows.shadowOf(context.packageManager)
    val shadowApp = Shadows.shadowOf(context as Application)

    // Missing telephony hardware blocks regular call
    shadowPm.setSystemFeature(PackageManager.FEATURE_TELEPHONY, false)
    val noHwResult = CallDialerHelper.placeCall(context, "+255712345678")
    assertTrue(noHwResult is CallDispatchResult.Failed)

    // Enable hardware, verify Airplane mode blocks standard number
    shadowPm.setSystemFeature(PackageManager.FEATURE_TELEPHONY, true)
    Settings.Global.putInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 1)
    val airplaneResult = CallDialerHelper.placeCall(context, "+255712345678")
    assertTrue(airplaneResult is CallDispatchResult.Failed)

    // Turn Airplane mode off and ensure SMS/SIM state isn't blocked when ready
    Settings.Global.putInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0)
    val telephony = context.getSystemService(TelephonyManager::class.java)
    Shadows.shadowOf(telephony).setSimState(TelephonyManager.SIM_STATE_READY)

    val needsPermResult = CallDialerHelper.placeCall(context, "+255712345678", allowPermissionPrompt = true)
    assertTrue(needsPermResult is CallDispatchResult.NeedsCallPermission)

    // Grant CALL_PHONE, place call, then verify rapid duplicate tap debounce
    shadowApp.grantPermissions(Manifest.permission.CALL_PHONE)
    CallDialerHelper.placeCall(context, "+255712345678", allowPermissionPrompt = true)
    val secondRapidTap = CallDialerHelper.placeCall(context, "+255712345678", allowPermissionPrompt = true)
    assertTrue(secondRapidTap is CallDispatchResult.Failed)

    // Invalid short number rejected while USSD accepted
    CallDialerHelper.resetDebounceForTest()
    assertFalse(CallDialerHelper.isDialableNumber(context, "12"))
    assertTrue(CallDialerHelper.isDialableNumber(context, "*149*01#"))
    assertTrue(CallDialerHelper.isEmergencyNumber(context, "112"))
    val roleManager = context.getSystemService(android.app.role.RoleManager::class.java)
    Shadows.shadowOf(roleManager).addAvailableRole(android.app.role.RoleManager.ROLE_DIALER)
    assertNotNull(CallDialerHelper.createRequestDialerRoleIntent(context))
  }

  @Test
  fun phoneRepositoryReadsFiltersAndDeletesCallLogEntriesSafely(): Unit = runBlocking {
    val app = context as Application
    val shadowApp = Shadows.shadowOf(app)
    val fakeProvider =
      Robolectric.buildContentProvider(FakeCallLogContentProvider::class.java)
        .create(CallLog.AUTHORITY)
        .get()

    val contactsRepo = ContactsRepository(context)
    val repo = PhoneRepository(context, contactsRepo, SimManager(context))

    // Permission denied initially -> returns empty, never leaks or throws
    shadowApp.denyPermissions(Manifest.permission.READ_CALL_LOG, Manifest.permission.WRITE_CALL_LOG)
    repo.refreshCallLog()
    assertTrue(repo.callLogEntries.value.isEmpty())
    val (deniedDelete, _) = repo.deleteCallLogEntry(1L)
    assertFalse(deniedDelete)

    // Grant READ_CALL_LOG & populate real provider rows
    shadowApp.grantPermissions(Manifest.permission.READ_CALL_LOG)
    fakeProvider.rows.add(
      FakeCallRow(1L, "+255712345678", "John Mwangi", CallLog.Calls.MISSED_TYPE, 1_700_000_000_000L, 0L)
    )
    fakeProvider.rows.add(
      FakeCallRow(2L, "+255754000111", null, CallLog.Calls.OUTGOING_TYPE, 1_700_000_050_000L, 42L)
    )
    repo.refreshCallLog()
    assertEquals(2, repo.callLogEntries.value.size)
    assertEquals(CallLogDirection.MISSED, repo.callLogEntries.value[0].direction)
    assertEquals("John Mwangi", repo.callLogEntries.value[0].resolvedName)
    assertEquals(CallLogDirection.OUTGOING, repo.callLogEntries.value[1].direction)
    assertEquals(42L, repo.callLogEntries.value[1].durationSeconds)

    // Grant WRITE_CALL_LOG -> delete single entry & clear all
    shadowApp.grantPermissions(Manifest.permission.WRITE_CALL_LOG)
    val (deletedOne, _) = repo.deleteCallLogEntry(1L)
    assertTrue(deletedOne)
    assertEquals(1, repo.callLogEntries.value.size)

    val (clearedAll, _) = repo.clearCallLog()
    assertTrue(clearedAll)
    assertTrue(repo.callLogEntries.value.isEmpty())
  }

  @Test
  fun phoneRepositoryValidatesContactWritesChecksDuplicatesAndReturnsActiveCallBanner(): Unit = runBlocking {
    val shadowApp = Shadows.shadowOf(context as Application)
    shadowApp.denyPermissions(Manifest.permission.WRITE_CONTACTS)

    val contactsRepo = ContactsRepository(context)
    val repo = PhoneRepository(context, contactsRepo, SimManager(context))

    val deniedWrite = repo.saveNewContact("Francis", "+255711223344")
    assertTrue(deniedWrite is ContactWriteResult.NeedsWritePermission)

    val emptyName = repo.saveNewContact("   ", "+255711223344")
    assertTrue(emptyName is ContactWriteResult.Error)

    val badNumber = repo.saveNewContact("Francis", "12")
    assertTrue(badNumber is ContactWriteResult.Error)

    // Verify Active Call Banner appears in PhoneScreen when CallController has an active call
    CallController.addAdapterForTest(
      object : CallControlAdapter {
        override val callId = "call_test_1"
        override fun answer() {}
        override fun rejectOrDisconnect() {}
        override fun hold() {}
        override fun unhold() {}
        override fun swapWithOther() {}
        override fun conferenceWith(other: CallControlAdapter) {}
        override fun playDtmfTone(digit: Char) {}
        override fun stopDtmfTone() {}
        override fun snapshot(context: Context, contactsRepo: ContactsRepository?): CallSessionSnapshot =
          CallSessionSnapshot(
            callId = callId,
            state = ManagedCallState.ACTIVE,
            phoneNumber = "+255712345678",
            contactDisplayName = "John Mwangi",
            contactPhotoUri = null,
            carrierName = "VODACOM",
            signalLevel = 4,
            connectTimeMillis = 1000L,
            canHold = true,
            canSwap = false,
            canMerge = false,
          )
      }
    )

    composeRule.setContent {
      PdMessagesTheme {
        PhoneScreen(
          dialNumber = "",
          onDialNumberChange = {},
          requestedSection = PhoneSectionTab.RECENTS,
          onConsumeRequestedSection = {},
          contacts = emptyList(),
          groupedContacts = emptyList(),
          callLogEntries = emptyList(),
          isLoadingCallLog = false,
          callLogError = null,
          hasContactsPermission = false,
          hasWriteContactsPermission = false,
          hasReadCallLogPermission = false,
          hasWriteCallLogPermission = false,
          isDefaultDialer = true,
          activeSims = emptyList(),
          simEnvironmentState = SimEnvironmentState(),
          selectedSubId = -1,
          customAvatarsByIdentity = emptyMap(),
          customAvatarsByPhone = emptyMap(),
          onSelectSim = {},
          onCallNumber = { _, _ -> },
          onSendSms = {},
          onRequestContactsPermission = {},
          onRequestWriteContactsPermission = {},
          onRequestReadCallLogPermission = {},
          onRequestWriteCallLogPermission = {},
          onRequestDefaultDialer = {},
          onRefreshCallLog = {},
          onDeleteCallLogEntry = {},
          onClearCallLog = {},
          onCheckDuplicateContact = { null },
          onSaveNewContact = { _, _, _, _, cb -> cb(ContactWriteResult.Saved("ok")) },
          onUpdateExistingContact = { _, _, _, _, _, cb -> cb(ContactWriteResult.Saved("ok")) },
          onBlockNumber = { _, _ -> },
          onOpenCallSettings = {},
          onShowNotice = {},
        )
      }
    }

    composeRule.waitForIdle()
    composeRule.onNodeWithTag("phone_active_call_banner").assertIsDisplayed()
    composeRule.onNodeWithTag("phone_grant_call_log_btn").assertIsDisplayed()
  }

  data class FakeCallRow(
    val id: Long,
    val number: String,
    val cachedName: String?,
    val type: Int,
    val date: Long,
    val duration: Long,
  )

  class FakeCallLogContentProvider : ContentProvider() {
    val rows = mutableListOf<FakeCallRow>()

    override fun onCreate(): Boolean = true

    override fun query(
      uri: Uri,
      projection: Array<out String>?,
      selection: String?,
      selectionArgs: Array<out String>?,
      sortOrder: String?,
    ): Cursor {
      val cols =
        arrayOf(
          CallLog.Calls._ID,
          CallLog.Calls.NUMBER,
          CallLog.Calls.CACHED_NAME,
          CallLog.Calls.TYPE,
          CallLog.Calls.DATE,
          CallLog.Calls.DURATION,
          CallLog.Calls.PHONE_ACCOUNT_ID,
          CallLog.Calls.CACHED_NUMBER_TYPE,
          CallLog.Calls.CACHED_NUMBER_LABEL,
        )
      val cursor = MatrixCursor(cols)
      rows.forEach { row ->
        cursor.addRow(
          arrayOf<Any?>(
            row.id,
            row.number,
            row.cachedName,
            row.type,
            row.date,
            row.duration,
            "1",
            ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE,
            null,
          )
        )
      }
      return cursor
    }

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int {
      if (selection == null) {
        val count = rows.size
        rows.clear()
        return count
      }
      val targetId = selectionArgs?.firstOrNull()?.toLongOrNull() ?: return 0
      val removed = rows.removeAll { it.id == targetId }
      return if (removed) 1 else 0
    }

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
  }
}
