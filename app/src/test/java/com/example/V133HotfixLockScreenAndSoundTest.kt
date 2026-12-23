package com.example

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.provider.Telephony
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.test.core.app.ApplicationProvider
import com.example.audio.MessageTonePlayer
import com.example.audio.ReceivedToneOption
import com.example.data.contacts.ContactsRepository
import com.example.data.local.PdDatabase
import com.example.data.local.PreferencesRepository
import com.example.data.local.ThreadPreferenceEntity
import com.example.data.local.UserPreferences
import com.example.telecom.CallActivity
import com.example.telecom.CallAvatarModel
import com.example.telecom.CallAvatarResolver
import com.example.telecom.CallController
import com.example.telecom.CallNotificationHelper
import com.example.telecom.CallSessionSnapshot
import com.example.telecom.ManagedCallState
import com.example.telephony.ActiveChatTracker
import com.example.telephony.MmsWapPushReceiver
import com.example.telephony.NotificationHelper
import com.example.telephony.SmsDeliverReceiver
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowMediaPlayer

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class V133HotfixLockScreenAndSoundTest {

  private lateinit var context: Context
  private lateinit var notificationManager: NotificationManager
  private lateinit var prefsRepo: PreferencesRepository

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    shadowOf(context as Application).grantPermissions(
      Manifest.permission.POST_NOTIFICATIONS,
      Manifest.permission.RECEIVE_SMS,
    )
    notificationManager = context.getSystemService(NotificationManager::class.java)
    prefsRepo = PreferencesRepository(context)
    CallController.initialize(context, ContactsRepository(context), null)
    CallController.clearAllForTest()
    notificationManager.cancelAll()
    CallNotificationHelper.cancelAllCallNotifications(context)
    ShadowMediaPlayer.setCreateListener(null)
  }

  @After
  fun tearDown() = runBlocking {
    ShadowMediaPlayer.setCreateListener(null)
    MessageTonePlayer.stopInChatIncomingPlayback()
    CallNotificationHelper.cancelAllCallNotifications(context)
    CallController.clearAllForTest()
    notificationManager.cancelAll()
    prefsRepo.clearForTest()
    withContext(Dispatchers.IO) {
      PdDatabase.getInstance(context).clearAllTables()
    }
  }

  private fun ringingSnapshot(
    callId: String = "call_lock_1",
    name: String = "Amina Mwangi",
    phone: String = "+255712111222",
    photoUri: String? = null,
    state: ManagedCallState = ManagedCallState.RINGING,
  ) =
    CallSessionSnapshot(
      callId = callId,
      state = state,
      phoneNumber = phone,
      contactDisplayName = name,
      contactPhotoUri = photoUri,
      carrierName = "Vodacom",
      signalLevel = 4,
      connectTimeMillis = if (state == ManagedCallState.ACTIVE) 1_700_000_000_000L else 0L,
      canHold = true,
      canSwap = false,
      canMerge = false,
      isSavedContact = name.isNotBlank(),
    )

  // --- VERSION & IDENTITY ---

  @Test
  fun versionMetadataIsV133Code11WithPreservedIdentity() {
    assertEquals("1.3.3", BuildConfig.VERSION_NAME)
    assertEquals(11, BuildConfig.VERSION_CODE)
    assertEquals("com.aistudio.pdmessages.pdxsmq", BuildConfig.APPLICATION_ID)
    assertEquals("PD MESSAGES", context.getString(R.string.app_name))
  }

  // --- PRIORITY 1: LOCK-SCREEN INCOMING CALL ---

  @Test
  fun callActivityManifestDeclaresModernLockScreenIsolationAndNoForbiddenOverlayPermission() {
    val pm = context.packageManager
    val pkgInfo = pm.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
    val requestedPermissions = pkgInfo.requestedPermissions?.toSet().orEmpty()

    assertTrue(
      "USE_FULL_SCREEN_INTENT must be declared for lock-screen incoming calls",
      requestedPermissions.contains(Manifest.permission.USE_FULL_SCREEN_INTENT),
    )
    assertFalse(
      "SYSTEM_ALERT_WINDOW must NEVER be requested",
      requestedPermissions.contains(Manifest.permission.SYSTEM_ALERT_WINDOW),
    )

    val info = pm.getActivityInfo(ComponentName(context, CallActivity::class.java), 0)
    assertFalse("CallActivity must not be exported", info.exported)
    assertEquals(
      "CallActivity must use singleInstance to prevent duplicate call windows",
      ActivityInfo.LAUNCH_SINGLE_INSTANCE,
      info.launchMode,
    )
    assertTrue(
      "CallActivity must be excluded from Recents",
      (info.flags and ActivityInfo.FLAG_EXCLUDE_FROM_RECENTS) != 0,
    )
    assertTrue(
      "CallActivity taskAffinity must be isolated (empty string) to return cleanly to lock screen",
      info.taskAffinity.isNullOrEmpty(),
    )

    // Verify modern manifest XML flags directly (ActivityInfo bitmasks omit showWhenLocked/turnScreenOn on some Robolectric shadows)
    val manifestFile = File("src/main/AndroidManifest.xml")
    if (manifestFile.exists()) {
      val xml = manifestFile.readText()
      assertTrue(xml.contains("android:showWhenLocked=\"true\""))
      assertTrue(xml.contains("android:turnScreenOn=\"true\""))
      assertTrue(xml.contains("android:launchMode=\"singleInstance\""))
      assertTrue(xml.contains("android:taskAffinity=\"\""))
    }
  }

  @Test
  fun callActivityNeverRequestsDismissKeyguardAndReconfiguresOnNewIntent() {
    val callActivityFile = File("src/main/java/com/example/telecom/CallActivity.kt")
    if (callActivityFile.exists()) {
      val src = callActivityFile.readText()
      assertFalse(
        "CallActivity must NEVER call requestDismissKeyguard()",
        src.contains("requestDismissKeyguard"),
      )
      assertFalse(
        "CallActivity must NEVER use FLAG_DISMISS_KEYGUARD",
        src.contains("FLAG_DISMISS_KEYGUARD"),
      )
      assertTrue("CallActivity must manage FLAG_KEEP_SCREEN_ON dynamically", src.contains("FLAG_KEEP_SCREEN_ON"))
      assertTrue("CallActivity must use finishAndRemoveTask()", src.contains("finishAndRemoveTask()"))
    }

    val controller =
      Robolectric.buildActivity(
        CallActivity::class.java,
        Intent(context, CallActivity::class.java).putExtra(CallNotificationHelper.EXTRA_CALL_ID, "c1"),
      ).create().start().resume()
    val activity = controller.get()
    assertNotNull(activity)

    // Consecutive incoming call via onNewIntent updates intent cleanly without crashing
    val nextIntent =
      Intent(context, CallActivity::class.java).putExtra(CallNotificationHelper.EXTRA_CALL_ID, "c2")
    controller.newIntent(nextIntent)
    assertEquals("c2", activity.intent.getStringExtra(CallNotificationHelper.EXTRA_CALL_ID))

    // After destroy, FLAG_KEEP_SCREEN_ON must be cleared
    controller.pause().stop().destroy()
    val keepOn =
      (activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) != 0
    assertFalse("FLAG_KEEP_SCREEN_ON must be cleared on destroy", keepOn)
  }

  @Test
  fun incomingCallNotificationPostsFullScreenIntentOnceAndSuppressesRealertFlickerOnUpdates() {
    val shadowNm = shadowOf(notificationManager)
    val call = ringingSnapshot(callId = "ring_1", name = "+255712111222", photoUri = null)

    // First RINGING alert triggers full-screen intent with onlyAlertOnce = false
    CallNotificationHelper.postCallNotification(context, call)
    val first =
      shadowNm.getNotification(
        CallNotificationHelper.notificationTagFor("ring_1"),
        CallNotificationHelper.NOTIFICATION_ID_CALL,
      )
    assertNotNull("Incoming call notification must be posted", first)
    assertEquals(Notification.CATEGORY_CALL, first!!.category)
    assertEquals(Notification.VISIBILITY_PUBLIC, first.visibility)
    assertNotNull("Incoming call notification must carry fullScreenIntent", first.fullScreenIntent)
    assertEquals(
      "First RINGING emission must alert",
      0,
      first.flags and Notification.FLAG_ONLY_ALERT_ONCE,
    )

    // Second RINGING emission (e.g., async contact name/avatar enrichment) must NOT re-alert/flicker
    CallNotificationHelper.postCallNotification(
      context,
      call.copy(contactDisplayName = "Amina Mwangi", contactPhotoUri = "content://contacts/photo/1"),
    )
    assertEquals("No duplicate call notifications allowed", 1, shadowNm.allNotifications.size)
    val second =
      shadowNm.getNotification(
        CallNotificationHelper.notificationTagFor("ring_1"),
        CallNotificationHelper.NOTIFICATION_ID_CALL,
      )
    assertNotNull(second)
    assertNotNull("fullScreenIntent must remain bound while ringing", second!!.fullScreenIntent)
    assertTrue(
      "Subsequent RINGING metadata updates must set FLAG_ONLY_ALERT_ONCE",
      (second.flags and Notification.FLAG_ONLY_ALERT_ONCE) != 0,
    )

    // Answering transitions to ongoing call and drops fullScreenIntent
    CallNotificationHelper.postCallNotification(context, call.copy(state = ManagedCallState.ACTIVE))
    val active =
      shadowNm.getNotification(
        CallNotificationHelper.notificationTagFor("ring_1"),
        CallNotificationHelper.NOTIFICATION_ID_CALL,
      )
    assertNotNull(active)
    assertNull("Ongoing ACTIVE call must clear fullScreenIntent", active!!.fullScreenIntent)
    assertTrue((active.flags and Notification.FLAG_ONLY_ALERT_ONCE) != 0)

    // Terminal state cancels cleanly
    CallNotificationHelper.postCallNotification(context, call.copy(state = ManagedCallState.DISCONNECTED))
    assertEquals(0, shadowNm.allNotifications.size)
  }

  @Test
  fun consecutiveIncomingCallsAlertFreshlyWithZeroStaleOrDuplicateNotifications() {
    val shadowNm = shadowOf(notificationManager)
    CallNotificationHelper.postCallNotification(context, ringingSnapshot(callId = "seq_1"))
    CallNotificationHelper.postCallNotification(context, ringingSnapshot(callId = "seq_2"))

    assertEquals(1, shadowNm.allNotifications.size)
    assertNull(
      shadowNm.getNotification(
        CallNotificationHelper.notificationTagFor("seq_1"),
        CallNotificationHelper.NOTIFICATION_ID_CALL,
      )
    )
    val second =
      shadowNm.getNotification(
        CallNotificationHelper.notificationTagFor("seq_2"),
        CallNotificationHelper.NOTIFICATION_ID_CALL,
      )
    assertNotNull(second)
    assertNotNull(second!!.fullScreenIntent)
    assertEquals(
      "New consecutive incoming call must alert freshly",
      0,
      second.flags and Notification.FLAG_ONLY_ALERT_ONCE,
    )
  }

  @Test
  fun callAvatarResolverHandlesPhotoInitialsAndDefaultFallback() {
    val photo =
      CallAvatarResolver.resolve(
        displayName = "Amina Mwangi",
        phoneNumber = "+255712111222",
        photoUri = "content://com.android.contacts/contacts/42/photo",
        isSavedContact = true,
      )
    assertTrue(photo is CallAvatarModel.Photo)

    val initials =
      CallAvatarResolver.resolve(
        displayName = "Amina Mwangi",
        phoneNumber = "+255712111222",
        photoUri = null,
        isSavedContact = true,
      )
    assertTrue(initials is CallAvatarModel.Initials)
    assertEquals("AM", (initials as CallAvatarModel.Initials).text)

    val unknown =
      CallAvatarResolver.resolve(
        displayName = "",
        phoneNumber = "+255712111222",
        photoUri = null,
        isSavedContact = false,
      )
    assertTrue(unknown is CallAvatarModel.DefaultPerson)
  }

  @Test
  fun customPdCallInterfaceStillDefaultsToOff() = runBlocking {
    val prefs = prefsRepo.preferencesFlow.first()
    assertFalse("pdCallInterfaceEnabled must stay default OFF", prefs.pdCallInterfaceEnabled)
  }

  // --- PRIORITY 2: NOTIFICATION SOUND MUTE / UNMUTE ---

  @Test
  fun notificationSoundPrecedenceEnforcesGlobalMuteAboveConversationOverrideWithoutErasingIt() {
    val threadOverride =
      ThreadPreferenceEntity(
        addressKey = "255712333444",
        threadId = 42L,
        customNotificationSoundUri = "content://media/external/audio/99",
        customNotificationSoundLabel = "Boss Chime",
      )

    // 1. Global disabled overrides per-conversation custom sound
    val mutedPrefs =
      UserPreferences(
        notificationSoundEnabled = false,
        receivedToneId = ReceivedToneOption.ELEGANT_SHORT_NOTIFICATION.id,
      )
    val mutedResolved = NotificationHelper.resolveNotificationSoundForDelivery(mutedPrefs, threadOverride)
    assertFalse("Global mute MUST silence even conversations with custom sound", mutedResolved.soundEnabled)
    assertTrue("Metadata retains override so re-enable restores it", mutedResolved.isConversationOverride)
    assertEquals("content://media/external/audio/99", mutedResolved.customUri)

    // 2. Global enabled + per-conversation override -> custom override wins
    val enabledWithOverride =
      NotificationHelper.resolveNotificationSoundForDelivery(
        mutedPrefs.copy(notificationSoundEnabled = true),
        threadOverride,
      )
    assertTrue(enabledWithOverride.soundEnabled)
    assertTrue(enabledWithOverride.isConversationOverride)
    assertEquals("content://media/external/audio/99", enabledWithOverride.customUri)
    assertEquals("Boss Chime", enabledWithOverride.displayLabel)

    // 3. Global enabled + no override + global custom sound -> global custom wins
    val globalCustom =
      NotificationHelper.resolveNotificationSoundForDelivery(
        UserPreferences(
          notificationSoundEnabled = true,
          receivedToneId = ReceivedToneOption.CUSTOM_STORAGE_ID,
          receivedToneCustomUri = "content://media/external/audio/5",
          receivedToneCustomLabel = "Global Song",
        ),
        null,
      )
    assertTrue(globalCustom.soundEnabled)
    assertFalse(globalCustom.isConversationOverride)
    assertEquals("content://media/external/audio/5", globalCustom.customUri)

    // 4. Global enabled + no override + global built-in sound -> built-in wins
    val globalBuiltin =
      NotificationHelper.resolveNotificationSoundForDelivery(
        UserPreferences(
          notificationSoundEnabled = true,
          receivedToneId = ReceivedToneOption.ELEGANT_SHORT_NOTIFICATION.id,
        ),
        null,
      )
    assertTrue(globalBuiltin.soundEnabled)
    assertFalse(globalBuiltin.isConversationOverride)
    assertEquals(ReceivedToneOption.ELEGANT_SHORT_NOTIFICATION.id, globalBuiltin.toneId)

    // 5. Global enabled + defaults -> built-in default
    val fallbackDefault =
      NotificationHelper.resolveNotificationSoundForDelivery(
        UserPreferences(notificationSoundEnabled = true),
        null,
      )
    assertTrue(fallbackDefault.soundEnabled)
    assertEquals(ReceivedToneOption.DEFAULT.id, fallbackDefault.toneId)
  }

  @Test
  fun globalMuteRoutesToSilentOrMutedChannelsPreservingIndependentVibrationAndVisibility() {
    val nm = notificationManager
    NotificationHelper.ensureChannels(context)

    // Muted sound + vibrate ON -> SILENT channel (no sound, vibration preserved!)
    NotificationHelper.postIncomingSmsNotification(
      context = context,
      address = "+255712000111",
      senderTitle = "Juma",
      messagePreview = "Ping with vibrate",
      threadId = 1L,
      showPreview = true,
      vibrate = true,
      soundEnabled = false,
      toneId = ReceivedToneOption.CUSTOM_STORAGE_ID,
      customToneUri = "content://media/external/audio/99",
    )
    val silentNotif = nm.activeNotifications.firstOrNull()?.notification
    assertNotNull("Notification must remain visible when only sound is disabled", silentNotif)
    assertEquals(NotificationHelper.CHANNEL_INCOMING_SMS_SILENT, silentNotif!!.channelId)
    val silentChannel = nm.getNotificationChannel(NotificationHelper.CHANNEL_INCOMING_SMS_SILENT)
    assertNull("Silent channel must have null sound", silentChannel.sound)
    assertTrue("Vibration must remain enabled independently", silentChannel.shouldVibrate())

    nm.cancelAll()

    // Muted sound + vibrate OFF -> MUTED channel (no sound, no vibration)
    NotificationHelper.postIncomingSmsNotification(
      context = context,
      address = "+255712000222",
      senderTitle = "Sara",
      messagePreview = "Visual only",
      threadId = 2L,
      showPreview = true,
      vibrate = false,
      soundEnabled = false,
      toneId = ReceivedToneOption.CUSTOM_STORAGE_ID,
      customToneUri = "content://media/external/audio/99",
    )
    val mutedNotif = nm.activeNotifications.firstOrNull()?.notification
    assertNotNull("Notification must remain visible when muted & no-vibrate", mutedNotif)
    assertEquals(NotificationHelper.CHANNEL_INCOMING_SMS_MUTED, mutedNotif!!.channelId)
    val mutedChannel = nm.getNotificationChannel(NotificationHelper.CHANNEL_INCOMING_SMS_MUTED)
    assertNull("Muted channel must have null sound", mutedChannel.sound)
    assertFalse("Muted channel must not vibrate", mutedChannel.shouldVibrate())
  }

  @Test
  fun mutingAndReenablingGlobalSoundPreservesPerConversationCustomOverrideInDataStoreAndRoom() = runBlocking {
    val db = PdDatabase.getInstance(context)
    val key = "255712777888"
    db.threadPreferenceDao().upsert(
      ThreadPreferenceEntity(
        addressKey = key,
        threadId = 77L,
        customNotificationSoundUri = "content://media/external/audio/77",
        customNotificationSoundLabel = "VIP Chime",
      )
    )

    // Disable global notification sound
    prefsRepo.updateNotificationSoundEnabled(false)
    val disabledPrefs = prefsRepo.preferencesFlow.first()
    assertFalse(disabledPrefs.notificationSoundEnabled)
    val threadAfterMute = db.threadPreferenceDao().getByKey(key)
    assertNotNull(threadAfterMute)
    assertEquals("content://media/external/audio/77", threadAfterMute!!.customNotificationSoundUri)

    val duringMute = NotificationHelper.resolveNotificationSoundForDelivery(disabledPrefs, threadAfterMute)
    assertFalse(duringMute.soundEnabled)

    // Re-enable global notification sound -> original override restored!
    prefsRepo.updateNotificationSoundEnabled(true)
    val reenabledPrefs = prefsRepo.preferencesFlow.first()
    assertTrue(reenabledPrefs.notificationSoundEnabled)
    val afterReenable =
      NotificationHelper.resolveNotificationSoundForDelivery(
        reenabledPrefs,
        db.threadPreferenceDao().getByKey(key),
      )
    assertTrue(afterReenable.soundEnabled)
    assertTrue(afterReenable.isConversationOverride)
    assertEquals("content://media/external/audio/77", afterReenable.customUri)
    assertEquals("VIP Chime", afterReenable.displayLabel)
  }

  @Test
  fun officialAnnouncementAndMmsNotificationsRespectGlobalNotificationSoundMute() = runBlocking {
    val mediaPlays = AtomicInteger(0)
    ShadowMediaPlayer.setCreateListener { _, _ -> mediaPlays.incrementAndGet() }

    // Official announcement with soundEnabled = false uses silent channel
    NotificationHelper.postOfficialAnnouncementNotification(
      context = context,
      title = "Holiday Notice",
      body = "Welcome to v1.3.3",
      announcementId = "ann_1",
      soundEnabled = false,
      vibrate = false,
    )
    val officialNotif =
      notificationManager.activeNotifications
        .firstOrNull { it.notification.channelId == NotificationHelper.CHANNEL_OFFICIAL_ANNOUNCEMENTS_SILENT }
        ?.notification
    assertNotNull("Official announcement must route to silent channel when muted", officialNotif)
    val officialSilentChannel =
      notificationManager.getNotificationChannel(NotificationHelper.CHANNEL_OFFICIAL_ANNOUNCEMENTS_SILENT)
    assertNull("Silent official channel must have null sound", officialSilentChannel.sound)

    notificationManager.cancelAll()

    // MMS WAP push receiver with notificationSoundEnabled = false posts silently without MediaPlayer
    prefsRepo.updateNotificationsEnabled(true)
    prefsRepo.updateNotificationSoundEnabled(false)
    prefsRepo.updateNotificationVibrate(true)

    val mmsIntent =
      Intent(Telephony.Sms.Intents.WAP_PUSH_DELIVER_ACTION).apply {
        type = "application/vnd.wap.mms-message"
      }
    MmsWapPushReceiver().onReceive(context, mmsIntent)
    Thread.sleep(250L)
    ShadowLooper.idleMainLooper()

    val mmsNotif = notificationManager.activeNotifications.firstOrNull()?.notification
    assertNotNull("MMS notification should still be visible when only sound is disabled", mmsNotif)
    assertEquals(NotificationHelper.CHANNEL_INCOMING_SMS_SILENT, mmsNotif!!.channelId)
    assertEquals("No duplicate MediaPlayer audio during notification posting", 0, mediaPlays.get())
  }

  @Test
  fun notificationSoundMuteAndInChatIncomingSoundRemainIndependentAndStopCleanly() = runBlocking {
    prefsRepo.updateNotificationSoundEnabled(false)
    prefsRepo.updateInChatIncomingSound(true)
    val prefs1 = prefsRepo.preferencesFlow.first()
    assertFalse(prefs1.notificationSoundEnabled)
    assertTrue("Muting OS notification sound must not clobber in-chat preference", prefs1.inChatIncomingSoundEnabled)

    prefsRepo.updateNotificationSoundEnabled(true)
    prefsRepo.updateInChatIncomingSound(false)
    val prefs2 = prefsRepo.preferencesFlow.first()
    assertTrue("Disabling in-chat sound must not silence OS notifications", prefs2.notificationSoundEnabled)
    assertFalse(prefs2.inChatIncomingSoundEnabled)

    // Verify ActiveChatTracker + stopInChatIncomingPlayback works cleanly
    ActiveChatTracker.setAppForeground(true)
    MessageTonePlayer.stopInChatIncomingPlayback()
    ActiveChatTracker.setAppForeground(false)

    // Ensure SmsDeliverReceiver never hardcodes soundEnabled = true
    val smsReceiverFile = File("src/main/java/com/example/telephony/SmsDeliverReceiver.kt")
    if (smsReceiverFile.exists()) {
      val src = smsReceiverFile.readText()
      assertFalse(
        "SmsDeliverReceiver must NEVER hardcode soundEnabled = true",
        src.contains("soundEnabled = true"),
      )
      assertTrue(
        "SmsDeliverReceiver must use resolveNotificationSoundForDelivery",
        src.contains("resolveNotificationSoundForDelivery"),
      )
    }

    // Smoke-check class reference
    assertNotNull(SmsDeliverReceiver::class.java)
    assertEquals(NotificationCompat.CATEGORY_CALL, Notification.CATEGORY_CALL)
  }

  @Test
  fun globalOutsideAppAndInsideChatSoundsAreCompletelyIndependent() = runBlocking {
    // Configure distinct global outside-app and inside-chat sounds
    prefsRepo.updateReceivedTone(ReceivedToneOption.MODERN_MESSENGER_ALERT.id)
    prefsRepo.updateInChatReceivedTone(ReceivedToneOption.GENTLE_GLASS_NOTIFICATION.id)

    val prefs = prefsRepo.preferencesFlow.first()
    val outside = NotificationHelper.resolveEffectiveIncomingSound(prefs, null)
    val inChat = NotificationHelper.resolveEffectiveInChatSound(prefs, null)

    assertEquals(ReceivedToneOption.MODERN_MESSENGER_ALERT.id, outside.toneId)
    assertEquals(ReceivedToneOption.GENTLE_GLASS_NOTIFICATION.id, inChat.toneId)

    // Changing global in-chat to custom storage must NOT touch global outside-app sound
    prefsRepo.updateCustomInChatIncomingSound("content://media/audio/soft_pop", "Soft Pop")
    val prefs2 = prefsRepo.preferencesFlow.first()
    val outside2 = NotificationHelper.resolveEffectiveIncomingSound(prefs2, null)
    val inChat2 = NotificationHelper.resolveEffectiveInChatSound(prefs2, null)

    assertEquals(ReceivedToneOption.MODERN_MESSENGER_ALERT.id, outside2.toneId)
    assertEquals("", outside2.customUri)
    assertEquals(ReceivedToneOption.CUSTOM_STORAGE_ID, inChat2.toneId)
    assertEquals("content://media/audio/soft_pop", inChat2.customUri)
    assertEquals("Soft Pop", inChat2.displayLabel)

    // Restoring default in-chat leaves outside-app untouched
    prefsRepo.restoreDefaultInChatReceivedTone()
    val prefs3 = prefsRepo.preferencesFlow.first()
    assertEquals(
      ReceivedToneOption.MODERN_MESSENGER_ALERT.id,
      NotificationHelper.resolveEffectiveIncomingSound(prefs3, null).toneId,
    )
    assertEquals(
      ReceivedToneOption.DEFAULT.id,
      NotificationHelper.resolveEffectiveInChatSound(prefs3, null).toneId,
    )
  }

  @Test
  fun perConversationOutsideAppAndInsideChatSoundsStayStrictlySeparatedInRoom() = runBlocking {
    val db = PdDatabase.getInstance(context)
    val dao = db.threadPreferenceDao()
    val key = "255712555666"

    withContext(Dispatchers.IO) {
      dao.setCustomNotificationSound(
        addressKey = key,
        threadId = 55L,
        soundUri = "content://media/audio/loud_boss_ring",
        soundLabel = "Loud Ring",
      )
      dao.setCustomInChatSound(
        addressKey = key,
        threadId = 55L,
        soundUri = "builtin:${ReceivedToneOption.WARM_MESSAGE_ARRIVAL.id}",
        soundLabel = "Warm Message Arrival",
      )
    }

    val threadPref = withContext(Dispatchers.IO) { dao.getByKey(key) }
    assertNotNull(threadPref)

    val prefs =
      UserPreferences(
        notificationSoundEnabled = true,
        receivedToneId = ReceivedToneOption.ELEGANT_SHORT_NOTIFICATION.id,
        inChatReceivedToneId = ReceivedToneOption.MINIMAL_DIGITAL_BELL.id,
      )

    val outside = NotificationHelper.resolveNotificationSoundForDelivery(prefs, threadPref)
    val inChat = NotificationHelper.resolveEffectiveInChatSound(prefs, threadPref)

    assertTrue(outside.isConversationOverride)
    assertEquals("content://media/audio/loud_boss_ring", outside.customUri)
    assertEquals("Loud Ring", outside.displayLabel)

    assertTrue(inChat.isConversationOverride)
    assertEquals(ReceivedToneOption.WARM_MESSAGE_ARRIVAL.id, inChat.toneId)
    assertEquals("", inChat.customUri)

    // Clearing inside-chat override falls back to global inside-chat default while preserving outside-app override
    withContext(Dispatchers.IO) {
      dao.setCustomInChatSound(addressKey = key, threadId = 55L, soundUri = null, soundLabel = null)
    }
    val afterClear = withContext(Dispatchers.IO) { dao.getByKey(key) }
    val outsideAfter = NotificationHelper.resolveNotificationSoundForDelivery(prefs, afterClear)
    val inChatAfter = NotificationHelper.resolveEffectiveInChatSound(prefs, afterClear)

    assertTrue(outsideAfter.isConversationOverride)
    assertEquals("content://media/audio/loud_boss_ring", outsideAfter.customUri)
    assertFalse(inChatAfter.isConversationOverride)
    assertEquals(ReceivedToneOption.MINIMAL_DIGITAL_BELL.id, inChatAfter.toneId)

    // Verify SmsDeliverReceiver routes in-chat sound separately from outside-app sound
    val smsReceiverFile = File("src/main/java/com/example/telephony/SmsDeliverReceiver.kt")
    if (smsReceiverFile.exists()) {
      val src = smsReceiverFile.readText()
      assertTrue(
        "SmsDeliverReceiver must resolve in-chat sound via resolveEffectiveInChatSound",
        src.contains("resolveEffectiveInChatSound"),
      )
    }
  }

  @Test
  fun migration9To10PreservesExistingOutsideSoundAndAddsNullableInChatColumns() {
    val dbFile = context.getDatabasePath("migration_9_10_test.db")
    if (dbFile.exists()) dbFile.delete()
    val helper =
      androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
        .name(dbFile.name)
        .callback(
          object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(9) {
            override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
              db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS thread_preferences (
                  addressKey TEXT NOT NULL PRIMARY KEY,
                  threadId INTEGER NOT NULL,
                  isPinned INTEGER NOT NULL,
                  isMuted INTEGER NOT NULL,
                  isArchived INTEGER NOT NULL,
                  customNotificationSoundUri TEXT,
                  customNotificationSoundLabel TEXT,
                  wallpaperId TEXT,
                  customWallpaperPath TEXT,
                  wallpaperDimAlpha REAL,
                  wallpaperFitMode TEXT,
                  isPdReactionCompatible INTEGER NOT NULL DEFAULT 0
                )
                """.trimIndent()
              )
              db.execSQL(
                "INSERT INTO thread_preferences (addressKey, threadId, isPinned, isMuted, isArchived, customNotificationSoundUri, customNotificationSoundLabel, isPdReactionCompatible) VALUES ('255712999000', 12, 0, 0, 0, 'content://audio/vip', 'VIP Tone', 0)"
              )
            }

            override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
          }
        )
        .build()
    val sqlite = androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory().create(helper).writableDatabase
    try {
      PdDatabase.MIGRATION_9_10.migrate(sqlite)
      sqlite.query(
        "SELECT customNotificationSoundUri, customNotificationSoundLabel, customInChatSoundUri, customInChatSoundLabel FROM thread_preferences WHERE addressKey = '255712999000'"
      ).use { c ->
        assertTrue(c.moveToFirst())
        assertEquals("content://audio/vip", c.getString(0))
        assertEquals("VIP Tone", c.getString(1))
        assertTrue(c.isNull(2))
        assertTrue(c.isNull(3))
      }
    } finally {
      sqlite.close()
      dbFile.delete()
    }
  }
}
