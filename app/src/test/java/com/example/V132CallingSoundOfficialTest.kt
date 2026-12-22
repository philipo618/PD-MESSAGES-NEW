package com.example

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import com.example.data.contacts.ContactsRepository
import com.example.data.local.DEFAULT_OFFICIAL_BACKEND_URL
import com.example.data.local.PreferencesRepository
import com.example.data.local.ThreadPreferenceEntity
import com.example.official.OfficialFeedbackParser
import com.example.official.OfficialReactionType
import com.example.official.OfficialSanitizer
import com.example.telecom.CallAvatarModel
import com.example.telecom.CallAvatarResolver
import com.example.telecom.CallControlAdapter
import com.example.telecom.CallController
import com.example.telecom.CallNotificationActionReceiver
import com.example.telecom.CallNotificationHelper
import com.example.telecom.CallSessionSnapshot
import com.example.telecom.ManagedCallState
import com.example.telecom.PdInCallService
import com.example.telephony.NotificationHelper
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class V132CallingSoundOfficialTest {

  private lateinit var context: Context
  private lateinit var notificationManager: NotificationManager

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    shadowOf(context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    notificationManager = context.getSystemService(NotificationManager::class.java)
    CallController.initialize(context, ContactsRepository(context), null)
    CallController.clearAllForTest()
    notificationManager.cancelAll()
  }

  @After
  fun tearDown() = runBlocking {
    CallNotificationHelper.cancelAllCallNotifications(context)
    CallController.clearAllForTest()
    PreferencesRepository(context).clearForTest()
  }

  @Test
  fun versionMetadataUpgradedToV132Code10WithPreservedIdentity() {
    assertEquals("1.3.2", BuildConfig.VERSION_NAME)
    assertEquals(10, BuildConfig.VERSION_CODE)
    assertEquals("com.aistudio.pdmessages.pdxsmq", BuildConfig.APPLICATION_ID)
    assertEquals("PD MESSAGES", context.getString(R.string.app_name))
  }

  @Test
  fun manifestDelegatesIncomingCallRingingToAndroidTelecom() {
    val serviceComponent = ComponentName(context, PdInCallService::class.java)
    val info =
      context.packageManager.getServiceInfo(
        serviceComponent,
        PackageManager.GET_META_DATA,
      )
    assertNotNull(info.metaData)
    assertTrue(
      "IN_CALL_SERVICE_UI must remain true",
      info.metaData.getBoolean("android.telecom.IN_CALL_SERVICE_UI", false),
    )
    assertFalse(
      "IN_CALL_SERVICE_RINGING must be false so Android Telecom plays the system ringtone instead of suppressing it",
      info.metaData.getBoolean("android.telecom.IN_CALL_SERVICE_RINGING", true),
    )
  }

  @Test
  fun callNotificationHelperTagsCallsCancelsPreviousAndTerminalStates() {
    val shadowNm = shadowOf(notificationManager)
    val call1 =
      CallSessionSnapshot(
        callId = "call_1",
        state = ManagedCallState.RINGING,
        phoneNumber = "+255712345678",
        contactDisplayName = "Philipo Dickson",
        contactPhotoUri = null,
        carrierName = "Vodacom",
        signalLevel = 4,
        connectTimeMillis = 0L,
        canHold = true,
        canSwap = false,
        canMerge = false,
        isSavedContact = true,
      )
    CallNotificationHelper.postCallNotification(context, call1)
    assertEquals(1, shadowNm.allNotifications.size)
    assertNotNull(
      shadowNm.getNotification(
        CallNotificationHelper.notificationTagFor("call_1"),
        CallNotificationHelper.NOTIFICATION_ID_CALL,
      )
    )

    // Consecutive call replaces previous call tag cleanly with no orphaned notification
    val call2 = call1.copy(callId = "call_2", state = ManagedCallState.ACTIVE, connectTimeMillis = 123456L)
    CallNotificationHelper.postCallNotification(context, call2)
    assertNull(
      shadowNm.getNotification(
        CallNotificationHelper.notificationTagFor("call_1"),
        CallNotificationHelper.NOTIFICATION_ID_CALL,
      )
    )
    assertNotNull(
      shadowNm.getNotification(
        CallNotificationHelper.notificationTagFor("call_2"),
        CallNotificationHelper.NOTIFICATION_ID_CALL,
      )
    )

    // Terminal DISCONNECTED state cancels immediately and never leaves an ongoing alert
    CallNotificationHelper.postCallNotification(context, call2.copy(state = ManagedCallState.DISCONNECTED))
    assertNull(
      shadowNm.getNotification(
        CallNotificationHelper.notificationTagFor("call_2"),
        CallNotificationHelper.NOTIFICATION_ID_CALL,
      )
    )
    assertTrue(shadowNm.allNotifications.isEmpty())

    // DISCONNECTING is also terminal and cancels notification
    CallNotificationHelper.postCallNotification(context, call1.copy(callId = "call_3", state = ManagedCallState.RINGING))
    assertEquals(1, shadowNm.allNotifications.size)
    CallNotificationHelper.postCallNotification(context, call1.copy(callId = "call_3", state = ManagedCallState.DISCONNECTING))
    assertTrue(shadowNm.allNotifications.isEmpty())
  }

  @Test
  fun callNotificationHelperHandlesBlankCallerNameWithoutCrashing() {
    val blankCall =
      CallSessionSnapshot(
        callId = "call_blank",
        state = ManagedCallState.RINGING,
        phoneNumber = "   ",
        contactDisplayName = "   ",
        contactPhotoUri = null,
        carrierName = "",
        signalLevel = -1,
        connectTimeMillis = 0L,
        canHold = false,
        canSwap = false,
        canMerge = false,
      )
    CallNotificationHelper.postCallNotification(context, blankCall)
    val posted =
      shadowOf(notificationManager).getNotification(
        CallNotificationHelper.notificationTagFor("call_blank"),
        CallNotificationHelper.NOTIFICATION_ID_CALL,
      )
    assertNotNull(posted)
    CallNotificationHelper.cancelAllCallNotifications(context)
    assertTrue(shadowOf(notificationManager).allNotifications.isEmpty())
  }

  @Test
  fun callNotificationDeclineActionTargetsExactCallAndCancelsNotification() {
    var rejectedCall1 = false
    var rejectedCall2 = false
    CallController.addAdapterForTest(
      fakeCallAdapter(
        callId = "call_a",
        state = ManagedCallState.ACTIVE,
        onReject = { rejectedCall1 = true },
      )
    )
    CallController.addAdapterForTest(
      fakeCallAdapter(
        callId = "call_b",
        state = ManagedCallState.RINGING,
        onReject = { rejectedCall2 = true },
      )
    )
    val snapshotB = CallController.uiState.value.primaryCall!!
    assertEquals("call_b", snapshotB.callId)
    CallNotificationHelper.postCallNotification(context, snapshotB)

    val receiver = CallNotificationActionReceiver()
    receiver.onReceive(
      context,
      Intent(context, CallNotificationActionReceiver::class.java).apply {
        action = CallNotificationHelper.ACTION_DECLINE_CALL
        putExtra(CallNotificationHelper.EXTRA_CALL_ID, "call_b")
      },
    )

    assertFalse(rejectedCall1)
    assertTrue(rejectedCall2)
    assertNull(
      shadowOf(notificationManager).getNotification(
        CallNotificationHelper.notificationTagFor("call_b"),
        CallNotificationHelper.NOTIFICATION_ID_CALL,
      )
    )
  }

  @Test
  fun callAvatarResolverPrioritizesPhotoThenValidInitialsThenDefaultPerson() {
    assertEquals(
      CallAvatarModel.Photo("content://com.android.contacts/contacts/1/photo"),
      CallAvatarResolver.resolve(
        displayName = "Philipo Dickson",
        phoneNumber = "+255712345678",
        photoUri = "content://com.android.contacts/contacts/1/photo",
        isSavedContact = true,
      ),
    )

    assertEquals(
      CallAvatarModel.Initials("PD"),
      CallAvatarResolver.resolve("Philipo Dickson", "+255712345678", null, isSavedContact = true),
    )
    assertEquals(
      CallAvatarModel.Initials("F"),
      CallAvatarResolver.resolve("Faith", "0712345678", "", isSavedContact = true),
    )
    assertEquals(
      CallAvatarModel.Initials("JP"),
      CallAvatarResolver.resolve("John Peter", "+255700000001", "   ", isSavedContact = true),
    )

    // Never derive initials from phone numbers, +, 0, placeholders, or symbols
    assertEquals(CallAvatarModel.DefaultPerson, CallAvatarResolver.resolve("+255712345678", "+255712345678", null))
    assertEquals(CallAvatarModel.DefaultPerson, CallAvatarResolver.resolve("0712345678", "0712345678", null))
    assertEquals(CallAvatarModel.DefaultPerson, CallAvatarResolver.resolve("Private Number", "Private Number", null))
    assertEquals(CallAvatarModel.DefaultPerson, CallAvatarResolver.resolve("Unknown Caller", "", null))
    assertEquals(CallAvatarModel.DefaultPerson, CallAvatarResolver.resolve("No Caller ID", "", null))
    assertEquals(CallAvatarModel.DefaultPerson, CallAvatarResolver.resolve("   ", "+255712345678", null))
    assertEquals(CallAvatarModel.DefaultPerson, CallAvatarResolver.resolve("(+255) 712-345", "+255712345678", null))

    // Broken photo URI falls back strictly to initials (if real contact) or default person (if phone number)
    assertEquals(
      CallAvatarModel.Initials("PD"),
      CallAvatarResolver.resolveFallbackAvatar("Philipo Dickson", "+255712345678", isSavedContact = true),
    )
    assertEquals(
      CallAvatarModel.DefaultPerson,
      CallAvatarResolver.resolveFallbackAvatar("+255712345678", "+255712345678", isSavedContact = false),
    )
  }

  @Test
  fun globalDefaultNotificationSoundDoesNotOverridePerConversationCustomSound(): Unit = runBlocking {
    val repo = PreferencesRepository(context)
    repo.updateReceivedTone("modern_messenger_alert")
    val prefs = repo.preferencesFlow.first()

    // Conversation without custom override inherits global default
    val withoutOverride =
      NotificationHelper.resolveEffectiveIncomingSound(
        preferences = prefs,
        threadPref = ThreadPreferenceEntity(addressKey = "255712000001", threadId = 1L),
      )
    assertEquals("modern_messenger_alert", withoutOverride.toneId)
    assertFalse(withoutOverride.isConversationOverride)

    // Conversation WITH custom override takes priority over global default
    val customThread =
      ThreadPreferenceEntity(
        addressKey = "255712000002",
        threadId = 2L,
        customNotificationSoundUri = "builtin:gentle_glass_notification",
      )
    val withOverride =
      NotificationHelper.resolveEffectiveIncomingSound(
        preferences = prefs,
        threadPref = customThread,
      )
    assertEquals("gentle_glass_notification", withOverride.toneId)
    assertTrue(withOverride.isConversationOverride)

    // Changing global default again preserves per-conversation override untouched
    repo.updateReceivedTone("warm_message_arrival")
    val updatedPrefs = repo.preferencesFlow.first()
    assertEquals(
      "warm_message_arrival",
      NotificationHelper.resolveEffectiveIncomingSound(updatedPrefs, null).toneId,
    )
    assertEquals(
      "gentle_glass_notification",
      NotificationHelper.resolveEffectiveIncomingSound(updatedPrefs, customThread).toneId,
    )
  }

  @Test
  fun defaultOfficialBackendUrlPointsToCloudflareWorkerAndValidatesHttps(): Unit = runBlocking {
    val repo = PreferencesRepository(context)
    val prefs = repo.preferencesFlow.first()
    assertEquals(DEFAULT_OFFICIAL_BACKEND_URL, prefs.officialBackendUrl)
    assertEquals(
      DEFAULT_OFFICIAL_BACKEND_URL,
      OfficialSanitizer.sanitizeBackendBaseUrl(prefs.officialBackendUrl),
    )
  }

  @Test
  fun officialFeedbackParserParsesReactionsAndFeedbackPayloadSafely() {
    val announcementsJson =
      """
      {
        "announcements": [
          {
            "id": "ann_1",
            "title": "Welcome",
            "body": "Hello PD",
            "reactions": {
              "counts": { "love": 4, "like": 2, "invalid": 99 },
              "total": 6,
              "myReaction": "love"
            }
          },
          {
            "id": "ann_legacy",
            "title": "Legacy",
            "body": "No reactions field"
          }
        ]
      }
      """.trimIndent()
    val rxMap = OfficialFeedbackParser.parseAnnouncementReactionsMap(announcementsJson)
    assertEquals(1, rxMap.size)
    val ann1 = rxMap["ann_1"]!!
    assertEquals(4, ann1.countFor(OfficialReactionType.LOVE))
    assertEquals(2, ann1.countFor(OfficialReactionType.LIKE))
    assertEquals(6, ann1.total)
    assertEquals("love", ann1.myReaction)
    assertNull(rxMap["ann_legacy"])

    val feedbackJson =
      """
      {
        "items": [
          {
            "id": "fb_1",
            "authorLabel": "Amina",
            "reaction": "wow",
            "comment": "Great update!",
            "createdAt": 1700000000000,
            "reactions": { "counts": { "like": 3 }, "total": 3, "myReaction": null }
          },
          {
            "id": "fb_empty",
            "authorLabel": "Ghost",
            "reaction": null,
            "comment": "   "
          }
        ],
        "summary": {
          "totalSubmissions": 1,
          "totalComments": 1,
          "totalReactions": 4,
          "sentiment": "Positive"
        }
      }
      """.trimIndent()
    val (items, summary) = OfficialFeedbackParser.parseFeedbackListPayload(feedbackJson)
    assertEquals(1, items.size)
    assertEquals("Amina", items.first().authorLabel)
    assertEquals("wow", items.first().reaction)
    assertEquals(3, items.first().reactions.countFor(OfficialReactionType.LIKE))
    assertEquals(1, summary.totalSubmissions)
    assertEquals("Positive", summary.sentiment)
  }

  @Test
  fun adminFeedbackParserParsesItemsReviewStateAndStats() {
    val json =
      """
      {
        "items": [
          {
            "id": "fb_10",
            "announcementId": "ann_1",
            "authorLabel": "Juma",
            "reaction": "love",
            "comment": "Huduma nzuri sana!",
            "isReviewed": false,
            "reviewedAt": null,
            "createdAt": 1700000001000,
            "updatedAt": 1700000001000,
            "reactions": { "counts": { "love": 2 }, "total": 2, "myReaction": null }
          },
          {
            "id": "fb_11",
            "authorLabel": "Neema",
            "reaction": "like",
            "comment": "",
            "isReviewed": true,
            "reviewedAt": 1700000002000,
            "createdAt": 1700000001500,
            "updatedAt": 1700000002000
          }
        ],
        "stats": {
          "totalSubmissions": 2,
          "totalComments": 1,
          "totalReactions": 3,
          "pendingReview": 1,
          "reviewedCount": 1,
          "sentiment": "Positive"
        }
      }
      """.trimIndent()
    val (items, stats) = OfficialFeedbackParser.parseAdminFeedbackPayload(json)
    assertEquals(2, items.size)
    assertFalse(items[0].isReviewed)
    assertEquals("Juma", items[0].authorLabel)
    assertEquals(2, items[0].reactions.countFor(OfficialReactionType.LOVE))
    assertTrue(items[1].isReviewed)
    assertEquals(1, stats.pendingReview)
    assertEquals(1, stats.reviewedCount)
    assertEquals(2, stats.totalSubmissions)
    assertEquals(3, stats.totalReactions)
    assertEquals("Positive", stats.sentiment)
  }

  private fun fakeCallAdapter(
    callId: String,
    state: ManagedCallState,
    onAnswer: () -> Unit = {},
    onReject: () -> Unit = {},
  ): CallControlAdapter =
    object : CallControlAdapter {
      override val callId: String = callId
      override fun answer() = onAnswer()
      override fun rejectOrDisconnect() = onReject()
      override fun hold() {}
      override fun unhold() {}
      override fun swapWithOther() {}
      override fun conferenceWith(other: CallControlAdapter) {}
      override fun playDtmfTone(digit: Char) {}
      override fun stopDtmfTone() {}
      override fun snapshot(
        context: Context,
        contactsRepo: com.example.data.contacts.ContactsRepository?,
      ): CallSessionSnapshot =
        CallSessionSnapshot(
          callId = callId,
          state = state,
          phoneNumber = "+255712345678",
          contactDisplayName = "Caller $callId",
          contactPhotoUri = null,
          carrierName = "Vodacom",
          signalLevel = 3,
          connectTimeMillis = if (state == ManagedCallState.ACTIVE) 1000L else 0L,
          canHold = true,
          canSwap = false,
          canMerge = false,
        )
    }
}
