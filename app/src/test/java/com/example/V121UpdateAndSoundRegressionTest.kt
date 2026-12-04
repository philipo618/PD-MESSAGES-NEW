package com.example

import android.Manifest
import android.app.Application
import android.app.KeyguardManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.core.app.RemoteInput
import androidx.test.core.app.ApplicationProvider
import com.example.audio.MessageTonePlayer
import com.example.audio.ReceivedToneOption
import com.example.audio.SentToneOption
import com.example.data.local.PdDatabase
import com.example.data.local.PreferencesRepository
import com.example.data.local.UserPreferences
import com.example.domain.SimCardInfo
import com.example.telephony.ActiveChatTracker
import com.example.telephony.NotificationActionReceiver
import com.example.telephony.NotificationHelper
import com.example.telephony.SimEnvironmentState
import com.example.telephony.SmsDeliverReceiver
import com.example.telephony.SmsEngine
import com.example.ui.screens.ConversationScreen
import com.example.ui.screens.NotificationSettingsScreen
import com.example.ui.theme.PdMessagesTheme
import com.example.update.ApkSigningBlockVerifier
import com.example.update.ApkVerificationResult
import com.example.update.ApkVerifierDelegate
import com.example.update.AvailableReleaseInfo
import com.example.update.DefaultApkVerifier
import com.example.update.GitHubReleaseAssetDto
import com.example.update.GitHubReleaseDto
import com.example.update.ReleaseApiClient
import com.example.update.ReleaseAssetMapper
import com.example.update.ReleaseFetchResult
import com.example.update.UpdateManager
import com.example.update.UpdatePhase
import com.example.update.UpdateStatus
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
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
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowMediaPlayer
import org.robolectric.shadows.ShadowNetworkCapabilities
import org.robolectric.shadows.ShadowSubscriptionManager

/**
 * Comprehensive v1.2.1 regression suite verifying:
 * - Smart Auto Update continuity for 1.2.0 -> 1.2.1 -> 1.3.0 & v2/v3 signature enforcement
 * - Active-chat-only incoming/outgoing sound rules (foreground + screen ON/unlocked + matching chat)
 * - Complete separation between in-app chat sounds and Android OS SMS notifications
 * - Removal of System Default / System Notification & Custom Audio options
 * - Full selection + independent persistence across all 6 incoming and all 6 outgoing chat sounds
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w411dp-h891dp-xxhdpi")
class V121UpdateAndSoundRegressionTest {

  @get:Rule val composeRule = createComposeRule()

  private lateinit var context: Application
  private lateinit var prefsRepo: PreferencesRepository
  private lateinit var db: PdDatabase
  private lateinit var tempDir: File

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    prefsRepo = PreferencesRepository(context)
    db = PdDatabase.getInstance(context)
    tempDir = File(context.cacheDir, "v121_reg_${System.nanoTime()}").apply { mkdirs() }
    runBlocking(Dispatchers.IO) { db.clearAllTables() }

    Settings.Global.putInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0)
    shadowOf(context).grantPermissions(
      Manifest.permission.SEND_SMS,
      Manifest.permission.READ_SMS,
      Manifest.permission.RECEIVE_SMS,
      Manifest.permission.READ_PHONE_STATE,
      Manifest.permission.POST_NOTIFICATIONS,
    )
    shadowOf(context.packageManager).setSystemFeature(PackageManager.FEATURE_TELEPHONY, true)
    NotificationHelper.ensureChannels(context)
    (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancelAll()

    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    val caps = ShadowNetworkCapabilities.newInstance()
    shadowOf(caps).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    shadowOf(cm).setNetworkCapabilities(cm.activeNetwork, caps)

    val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    am.ringerMode = AudioManager.RINGER_MODE_NORMAL
    val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    shadowOf(pm).setIsInteractive(true)
    val km = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
    shadowOf(km).setKeyguardLocked(false)

    ActiveChatTracker.clearActiveChat()
    ActiveChatTracker.setAppForeground(false)
    MessageTonePlayer.releaseAll()
  }

  @After
  fun tearDown() {
    MessageTonePlayer.releaseAll()
    ActiveChatTracker.clearActiveChat()
    ActiveChatTracker.setAppForeground(false)
    ShadowSubscriptionManager.reset()
    (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancelAll()
    runBlocking(Dispatchers.IO) { db.clearAllTables() }
    tempDir.deleteRecursively()
  }

  // =========================================================================
  // Part 6.1 — Smart Auto Update v1.2.1 Continuity & Verification
  // =========================================================================

  @Test
  fun appBuildConfigIsVersion121WithVersionCode5() {
    assertEquals("com.aistudio.pdmessages.pdxsmq", BuildConfig.APPLICATION_ID)
    assertTrue("Expected versionCode >= 5, was ${BuildConfig.VERSION_CODE}", BuildConfig.VERSION_CODE >= 5)
    assertTrue(
      "Expected versionName >= 1.2.1, was ${BuildConfig.VERSION_NAME}",
      BuildConfig.VERSION_NAME == "1.2.1" ||
        com.example.update.VersionComparator.isNewer(BuildConfig.VERSION_NAME, "1.2.1"),
    )
  }

  @Test
  fun smartAutoUpdateDetectsV130FromV121AndRejectsCorruptedOrWrongSignedApks(): Unit = runBlocking {
    val pkgInfo =
      PackageInfo().apply {
        packageName = context.packageName
        longVersionCode = 5L
        versionName = "1.2.1"
      }
    shadowOf(context.packageManager).installPackage(pkgInfo)

    val v130Release =
      AvailableReleaseInfo(
        tagName = "v1.3.0",
        versionDisplay = "1.3.0",
        releaseTitle = "PD MESSAGES v1.3.0",
        publishedAtIso = "2026-12-05T10:00:00Z",
        formattedReleaseDate = "Dec 5, 2026",
        changelogBullets = listOf("Future release"),
        apkAssetName = "PD-MESSAGES-v1.3.0.apk",
        apkDownloadUrl = "https://github.com/philipo618/PD-MESSAGES-NEW/releases/download/v1.3.0/PD-MESSAGES-v1.3.0.apk",
        apkSizeBytes = 24_500_000L,
        expectedSha256 = "a".repeat(64),
        declaredVersionCode = 6L,
      )

    val verifiedApk =
      File(tempDir, "PD-MESSAGES-v1.3.0.apk").apply {
        writeBytes(byteArrayOf(0x50, 0x4B, 0x03, 0x04, 1, 2))
      }

    val client =
      object : ReleaseApiClient {
        override suspend fun fetchLatestRelease(installedVersion: String): ReleaseFetchResult =
          ReleaseFetchResult.Found(v130Release)

        override suspend fun fetchSha256Text(url: String): String? = "a".repeat(64)

        override suspend fun downloadApk(
          url: String,
          destFile: File,
          expectedSizeBytes: Long,
          isCancelled: () -> Boolean,
          onProgress: (bytesRead: Long, totalBytes: Long) -> Unit,
        ): Result<File> {
          destFile.parentFile?.mkdirs()
          verifiedApk.copyTo(destFile, overwrite = true)
          onProgress(expectedSizeBytes, expectedSizeBytes)
          return Result.success(destFile)
        }
      }

    val verifier =
      object : ApkVerifierDelegate {
        override fun verify(
          context: Context,
          apkFile: File,
          expectedSha256: String?,
          installedVersionCode: Long,
          requireSha256: Boolean,
          expectedSigningCertSha256: String?,
        ): ApkVerificationResult =
          ApkVerificationResult.Verified(sha256 = "a".repeat(64), versionName = "1.3.0", versionCode = 6L)
      }

    val manager =
      UpdateManager(
        context = context,
        preferencesRepository = prefsRepo,
        apiClient = client,
        apkVerifier = verifier,
      )

    manager.checkForUpdates(manual = true)
    withTimeout(3_000L) {
      while (manager.uiState.value.status !is UpdateStatus.Available) {
        delay(20L)
      }
    }
    assertTrue(manager.uiState.value.showPulseIndicator)

    // Verified APK reaches INSTALL_READY, and postponeUpdate() clears Green Pulse
    manager.startDownloadAndVerify()
    withTimeout(3_000L) {
      while (manager.uiState.value.phase != UpdatePhase.INSTALL_READY) {
        delay(20L)
      }
    }
    assertTrue(manager.uiState.value.status is UpdateStatus.ReadyToInstall)
    manager.postponeUpdate()
    assertFalse(manager.uiState.value.showPulseIndicator)

    // Real crypto verifier rejects wrong-cert and truncated APKs
    val wrongCertStream =
      this@V121UpdateAndSoundRegressionTest.javaClass.classLoader!!
        .getResourceAsStream("apks/pd_test_wrong_cert.apk")!!
    val wrongCertApk =
      File(tempDir, "wrong.apk").apply {
        wrongCertStream.use { it.copyTo(outputStream()) }
      }
    val wrongResult =
      DefaultApkVerifier.verify(
        context = context,
        apkFile = wrongCertApk,
        expectedSha256 = null,
        installedVersionCode = 5L,
      )
    assertTrue(wrongResult is ApkVerificationResult.Failed)

    val truncatedApk = File(tempDir, "truncated.apk").apply { writeBytes(byteArrayOf(0x50, 0x4B, 0x03, 0x04)) }
    val blockCheck = ApkSigningBlockVerifier.verify(truncatedApk)
    assertTrue(blockCheck is com.example.update.ApkCryptoVerificationResult.Failed)

    // Once user is on v1.3.0 (versionCode 6), checkForUpdates returns UpToDate and clears Green Pulse
    val updatedPkgInfo =
      PackageInfo().apply {
        packageName = context.packageName
        versionName = "1.3.0"
        @Suppress("DEPRECATION")
        versionCode = 6
      }
    shadowOf(context.packageManager).installPackage(updatedPkgInfo)
    val upToDateManager =
      UpdateManager(
        context = context,
        preferencesRepository = prefsRepo,
        apiClient = client,
        apkVerifier = verifier,
      )
    upToDateManager.checkForUpdates(manual = true)
    withTimeout(3_000L) {
      while (upToDateManager.uiState.value.status !is UpdateStatus.UpToDate) {
        delay(20L)
      }
    }
    assertFalse(upToDateManager.uiState.value.showPulseIndicator)
  }

  // =========================================================================
  // Part 6.2 — Active-Chat-Only Sound, Deduplication & Notification Separation
  // =========================================================================

  @Test
  fun activeChatVisibilityRequiresMatchingChatForegroundInteractiveScreenAndUnlockedKeyguard() {
    val chatA = "+255712111111"
    val chatB = "+255712222222"
    val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    val km = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager

    // 1. User in Inbox (no active chat)
    ActiveChatTracker.setAppForeground(true)
    assertFalse(ActiveChatTracker.isConversationVisibleToUser(context, chatA))

    // 2. User opens Chat A in foreground with screen ON & unlocked -> ONLY Chat A is visible
    val tokenA = ActiveChatTracker.setActiveChatAddress(chatA)
    assertTrue(ActiveChatTracker.isConversationVisibleToUser(context, chatA))
    assertFalse(ActiveChatTracker.isConversationVisibleToUser(context, chatB))

    // 3. Navigation transition race: Chat B opens BEFORE Chat A's onDispose runs
    val tokenB = ActiveChatTracker.setActiveChatAddress(chatB)
    ActiveChatTracker.clearActiveChatIfMatches(chatA, tokenA)
    assertTrue("Chat B must stay active when Chat A's stale onDispose fires", ActiveChatTracker.isConversationVisibleToUser(context, chatB))
    assertFalse(ActiveChatTracker.isConversationVisibleToUser(context, chatA))

    // 4. Screen OFF -> not visible even if Chat B is active & app foreground
    shadowOf(pm).setIsInteractive(false)
    assertFalse(ActiveChatTracker.isConversationVisibleToUser(context, chatB))
    shadowOf(pm).setIsInteractive(true)

    // 5. Keyguard locked -> not visible
    shadowOf(km).setKeyguardLocked(true)
    assertFalse(ActiveChatTracker.isConversationVisibleToUser(context, chatB))
    shadowOf(km).setKeyguardLocked(false)

    // 6. App backgrounded (ON_PAUSE) -> not visible
    ActiveChatTracker.setAppForeground(false)
    assertFalse(ActiveChatTracker.isConversationVisibleToUser(context, chatB))

    ActiveChatTracker.clearActiveChatIfMatches(chatB, tokenB)
  }

  @Test
  fun notificationSettingsRemovesUnwantedOptionsAndAll6IncomingAnd6OutgoingOptionsSelectAndPersistIndependently() {
    val latestPrefsRef = java.util.concurrent.atomic.AtomicReference(UserPreferences())

    composeRule.setContent {
      val collectedPrefs by prefsRepo.preferencesFlow.collectAsState(initial = UserPreferences())
      latestPrefsRef.set(collectedPrefs)
      val scope = rememberCoroutineScope()

      PdMessagesTheme {
        NotificationSettingsScreen(
          preferences = collectedPrefs,
          hasNotificationPermission = true,
          onBack = {},
          onRequestNotificationPermission = {},
          onToggleNotifications = { enabled -> scope.launch { prefsRepo.updateNotificationsEnabled(enabled) } },
          onTogglePreview = { enabled -> scope.launch { prefsRepo.updateNotificationPreview(enabled) } },
          onToggleVibrate = { enabled -> scope.launch { prefsRepo.updateNotificationVibrate(enabled) } },
          onToggleSentSound = { enabled -> scope.launch { prefsRepo.updateSentMessageSound(enabled) } },
          onToggleOutgoingHaptic = { enabled -> scope.launch { prefsRepo.updateOutgoingHapticEnabled(enabled) } },
          onToggleInChatIncomingSound = { enabled -> scope.launch { prefsRepo.updateInChatIncomingSound(enabled) } },
          onSelectSentTone = { id, _ -> scope.launch { prefsRepo.updateSentTone(id) } },
          onSelectReceivedTone = { id, _ -> scope.launch { prefsRepo.updateReceivedTone(id) } },
          onRestoreDefaultSentTone = { scope.launch { prefsRepo.restoreDefaultSentTone() } },
          onRestoreDefaultReceivedTone = { scope.launch { prefsRepo.restoreDefaultReceivedTone() } },
        )
      }
    }

    composeRule.waitForIdle()

    // Unwanted options must NOT appear anywhere in UI
    assertEquals(0, composeRule.onAllNodesWithText("System Default").fetchSemanticsNodes().size)
    assertEquals(0, composeRule.onAllNodesWithText("System Notification").fetchSemanticsNodes().size)
    assertEquals(0, composeRule.onAllNodesWithText("Custom Audio").fetchSemanticsNodes().size)
    assertEquals(0, composeRule.onAllNodesWithText("Choose Custom Audio").fetchSemanticsNodes().size)
    assertEquals(0, composeRule.onAllNodesWithTag("choose_sent_custom_audio_btn").fetchSemanticsNodes().size)
    assertEquals(0, composeRule.onAllNodesWithTag("choose_received_custom_audio_btn").fetchSemanticsNodes().size)

    // Test ALL 6 incoming sound options can be selected in turn and persist accurately
    for (option in ReceivedToneOption.entries) {
      composeRule.onNodeWithTag("received_tone_chip_${option.id}").performScrollTo().performClick()
      composeRule.waitUntil(timeoutMillis = 3_000L) {
        latestPrefsRef.get().receivedToneId == option.id
      }
      assertEquals(option.id, latestPrefsRef.get().receivedToneId)
    }

    // Lock incoming selection to ELEGANT_SHORT_NOTIFICATION (last item), then select ALL 6 outgoing options:
    // Outgoing selections must NEVER overwrite or reset incoming selection!
    val chosenIncoming = ReceivedToneOption.ELEGANT_SHORT_NOTIFICATION
    composeRule.onNodeWithTag("received_tone_chip_${chosenIncoming.id}").performScrollTo().performClick()
    composeRule.waitUntil(timeoutMillis = 3_000L) { latestPrefsRef.get().receivedToneId == chosenIncoming.id }

    for (sentOption in SentToneOption.entries) {
      composeRule.onNodeWithTag("sent_tone_chip_${sentOption.id}").performScrollTo().performClick()
      composeRule.waitUntil(timeoutMillis = 3_000L) { latestPrefsRef.get().sentToneId == sentOption.id }
      assertEquals(sentOption.id, latestPrefsRef.get().sentToneId)
      assertEquals(
        "Selecting outgoing tone ${sentOption.id} must NEVER overwrite incoming tone!",
        chosenIncoming.id,
        latestPrefsRef.get().receivedToneId,
      )
    }

    // Re-read from DataStore to confirm true persistence
    val persisted = runBlocking { prefsRepo.preferencesFlow.first() }
    assertEquals(SentToneOption.entries.last().id, persisted.sentToneId)
    assertEquals(chosenIncoming.id, persisted.receivedToneId)
  }

  @Test
  fun outgoingChatSoundPlaysOnlyWhenActiveConversationIsVisibleAndForeground() {
    val activeAddress = "+255712345678"
    val playerCreations = java.util.concurrent.atomic.AtomicInteger(0)
    ShadowMediaPlayer.setCreateListener { _, _ -> playerCreations.incrementAndGet() }

    // Ensure BURST_COOLDOWN_MS doesn't suppress
    Thread.sleep(500)

    var sendCallbacks = 0
    composeRule.setContent {
      PdMessagesTheme {
        ConversationScreen(
          address = activeAddress,
          contactName = "Juma",
          contactPhotoUri = null,
          messages = emptyList(),
          preferences = UserPreferences(sentMessageSoundEnabled = true, outgoingHapticEnabled = false),
          activeSims = listOf(SimCardInfo(7, 0, "Vodacom", "Vodacom", "", "", "tz", isDefaultSms = true)),
          simEnvironmentState = SimEnvironmentState(hasTelephonyHardware = true, hasPhoneStatePermission = true),
          selectedSubId = 7,
          isDefaultSmsApp = true,
          hasSmsPermissions = true,
          onBack = {},
          onSendMessage = { _, _, onSent ->
            sendCallbacks++
            onSent(true)
          },
          onSelectSim = {},
          onDeleteMessage = {},
          onBlockContact = {},
          onOpenScheduleForContact = {},
          onShowNotice = {},
        )
      }
    }

    // 1. Backgrounded -> sending must NOT trigger outgoing sound
    ActiveChatTracker.setAppForeground(false)
    composeRule.onNodeWithTag("message_composer_input").performTextInput("Hello bg")
    composeRule.onNodeWithTag("send_sms_button").performClick()
    composeRule.waitForIdle()
    ShadowLooper.idleMainLooper()
    assertEquals(1, sendCallbacks)
    assertEquals("Background send must stay silent", 0, playerCreations.get())

    // 2. Screen OFF -> sending must NOT trigger outgoing sound
    Thread.sleep(500)
    ActiveChatTracker.setAppForeground(true)
    val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    shadowOf(pm).setIsInteractive(false)
    composeRule.onNodeWithTag("message_composer_input").performTextInput("Hello screen off")
    composeRule.onNodeWithTag("send_sms_button").performClick()
    composeRule.waitForIdle()
    ShadowLooper.idleMainLooper()
    assertEquals(2, sendCallbacks)
    assertEquals("Screen-off send must stay silent", 0, playerCreations.get())

    // 3. Foreground + active chat + screen ON -> outgoing sound triggers once!
    Thread.sleep(500)
    shadowOf(pm).setIsInteractive(true)
    ActiveChatTracker.setActiveChatAddress(activeAddress)
    composeRule.onNodeWithTag("message_composer_input").performTextInput("Hello active")
    composeRule.onNodeWithTag("send_sms_button").performClick()
    composeRule.waitForIdle()
    ShadowLooper.idleMainLooper()
    assertEquals(3, sendCallbacks)
    assertEquals("Active foreground chat send should play outgoing tone", 1, playerCreations.get())
  }

  @Test
  fun incomingNotificationsAreCompletelyDecoupledFromInChatSoundSettingsAndDeduplicateIncomingSoundEvents(): Unit = runBlocking {
    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    val sender = "+255712888999"

    // Track MediaPlayer instantiations via ShadowMediaPlayer
    val mediaPlays = java.util.concurrent.atomic.AtomicInteger(0)
    ShadowMediaPlayer.setCreateListener { _, _ -> mediaPlays.incrementAndGet() }

    // 1. Disabling inChatIncomingSoundEnabled must NOT silence normal incoming Android notifications
    prefsRepo.updateNotificationsEnabled(true)
    prefsRepo.updateInChatIncomingSound(false)
    prefsRepo.updateReceivedTone(ReceivedToneOption.ELEGANT_SHORT_NOTIFICATION.id)

    NotificationHelper.postIncomingSmsNotification(
      context = context,
      address = sender,
      senderTitle = "Amina",
      messagePreview = "Outside active chat",
      threadId = 22L,
      showPreview = true,
      vibrate = true,
      soundEnabled = true,
    )
    ShadowLooper.idleMainLooper()

    val posted = nm.activeNotifications.firstOrNull()?.notification
    assertNotNull("Normal incoming OS notification must be posted", posted)
    assertEquals(
      "OS notification must use system sound channel regardless of in-chat tone choice",
      NotificationHelper.CHANNEL_INCOMING_SMS,
      posted!!.channelId,
    )
    assertEquals(
      "NotificationHelper must NEVER play MessageTonePlayer audio",
      0,
      mediaPlays.get(),
    )

    // 2. Notification quick reply NEVER triggers MessageTonePlayer
    val subInfo =
      ShadowSubscriptionManager.SubscriptionInfoBuilder.newBuilder()
        .setId(7)
        .setSimSlotIndex(0)
        .setDisplayName("SIM 1")
        .setCarrierName("Vodacom")
        .setCountryIso("tz")
        .buildSubscriptionInfo()
    val sm = context.getSystemService(SubscriptionManager::class.java)
    shadowOf(sm).setActiveSubscriptionInfos(subInfo)
    ShadowSubscriptionManager.setDefaultSmsSubscriptionId(7)
    val tm = context.getSystemService(TelephonyManager::class.java)
    shadowOf(tm).setSimState(TelephonyManager.SIM_STATE_READY)

    val replyIntent =
      Intent(NotificationHelper.ACTION_QUICK_REPLY).apply {
        putExtra(NotificationHelper.EXTRA_ADDRESS, sender)
        putExtra(NotificationHelper.EXTRA_THREAD_ID, 22L)
        putExtra(NotificationHelper.EXTRA_SENDER_TITLE, "Amina")
        putExtra(NotificationHelper.EXTRA_MESSAGE_PREVIEW, "Outside active chat")
        putExtra(SmsEngine.EXTRA_SUBSCRIPTION_ID, 7)
      }
    val bundle = Bundle().apply { putCharSequence(NotificationHelper.KEY_QUICK_REPLY, "Ok thanks") }
    RemoteInput.addResultsToIntent(
      arrayOf(RemoteInput.Builder(NotificationHelper.KEY_QUICK_REPLY).build()),
      replyIntent,
      bundle,
    )
    NotificationActionReceiver().handleAction(context, replyIntent)
    ShadowLooper.idleMainLooper()
    assertEquals("Notification quick reply must never play chat sounds", 0, mediaPlays.get())

    // 3. Deduplication prevents duplicate playback for the same (sender, timestamp) event
    Thread.sleep(500)
    val eventKey = "255712888999|1700000500000"
    MessageTonePlayer.playReceivedIfEnabled(
      context = context,
      enabled = true,
      toneId = ReceivedToneOption.GENTLE_GLASS_NOTIFICATION.id,
      eventKey = eventKey,
    )
    ShadowLooper.idleMainLooper()
    assertEquals(1, mediaPlays.get())

    Thread.sleep(500)
    // Re-emitted same eventKey must be deduplicated
    MessageTonePlayer.playReceivedIfEnabled(
      context = context,
      enabled = true,
      toneId = ReceivedToneOption.GENTLE_GLASS_NOTIFICATION.id,
      eventKey = eventKey,
    )
    ShadowLooper.idleMainLooper()
    assertEquals("Duplicate incoming event must not replay sound", 1, mediaPlays.get())
  }
}
