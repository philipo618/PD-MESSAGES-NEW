package com.example

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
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
import com.example.telephony.NotificationActionReceiver
import com.example.telephony.NotificationHelper
import com.example.telephony.SimEnvironmentState
import com.example.telephony.SimManager
import com.example.telephony.SmsEngine
import com.example.ui.screens.ConversationScreen
import com.example.ui.screens.NotificationSettingsScreen
import com.example.ui.theme.PdMessagesTheme
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.Dispatchers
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
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSubscriptionManager

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w411dp-h891dp-xxhdpi")
class SoundAndQuickReplyRegressionTest {

  @get:Rule val composeRule = createComposeRule()

  private lateinit var context: Application
  private lateinit var prefsRepo: PreferencesRepository
  private lateinit var db: PdDatabase

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    prefsRepo = PreferencesRepository(context)
    db = PdDatabase.getInstance(context)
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
    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    nm.cancelAll()
  }

  @After
  fun tearDown() {
    MessageTonePlayer.releaseAll()
    ShadowSubscriptionManager.reset()
    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    nm.cancelAll()
    runBlocking(Dispatchers.IO) { db.clearAllTables() }
  }

  private fun seedActiveSim(subId: Int = 7, slotIndex: Int = 0) {
    val subInfo =
      ShadowSubscriptionManager.SubscriptionInfoBuilder.newBuilder()
        .setId(subId)
        .setSimSlotIndex(slotIndex)
        .setDisplayName("SIM 1")
        .setCarrierName("Vodacom")
        .setCountryIso("tz")
        .buildSubscriptionInfo()
    val sm = context.getSystemService(SubscriptionManager::class.java)
    shadowOf(sm).setActiveSubscriptionInfos(subInfo)
    ShadowSubscriptionManager.setDefaultSmsSubscriptionId(subId)
    val tm = context.getSystemService(TelephonyManager::class.java)
    shadowOf(tm).setSimState(TelephonyManager.SIM_STATE_READY)
    shadowOf(tm).setSimState(slotIndex, TelephonyManager.SIM_STATE_READY)
  }

  @Test
  fun quickReplyAndSimManagerRunSafelyOnAndroid10WorkerThreadWithoutLooper() {
    seedActiveSim(subId = 7)
    val latch = CountDownLatch(1)
    val workerFailure = AtomicReference<Throwable?>(null)
    val looperOnWorker = AtomicReference<Looper?>(null)

    val thread =
      Thread {
        try {
          looperOnWorker.set(Looper.myLooper())
          // Exact scenario that crashed Android 10 (API 29) before fix:
          // SimManager.<init> and Quick Reply handleAction invoked on non-Looper worker thread.
          val standaloneSimManager = SimManager(context)
          standaloneSimManager.refreshSims()
          assertTrue(standaloneSimManager.activeSims.value.isNotEmpty())

          val receiver = NotificationActionReceiver()
          val intent =
            Intent(NotificationHelper.ACTION_QUICK_REPLY).apply {
              putExtra(NotificationHelper.EXTRA_ADDRESS, "+255712345678")
              putExtra(NotificationHelper.EXTRA_THREAD_ID, 55L)
              putExtra(NotificationHelper.EXTRA_SENDER_TITLE, "JOHN NZOVU")
              putExtra(NotificationHelper.EXTRA_MESSAGE_PREVIEW, "Check quick reply")
              putExtra(SmsEngine.EXTRA_SUBSCRIPTION_ID, 7)
            }
          val results =
            Bundle().apply {
              putCharSequence(NotificationHelper.KEY_QUICK_REPLY, "Niko njiani")
            }
          RemoteInput.addResultsToIntent(
            arrayOf(RemoteInput.Builder(NotificationHelper.KEY_QUICK_REPLY).build()),
            intent,
            results,
          )
          runBlocking(Dispatchers.IO) {
            receiver.handleAction(context, intent)
          }
        } catch (t: Throwable) {
          workerFailure.set(t)
        } finally {
          latch.countDown()
        }
      }
    thread.start()
    assertTrue(latch.await(10, TimeUnit.SECONDS))
    assertNull("Worker thread must genuinely have no Looper", looperOnWorker.get())
    assertNull(
      "Quick reply and SimManager must never throw Looper.prepare() crash off main thread",
      workerFailure.get(),
    )

    val sent = runBlocking { db.localMessageStatusDao().observeAllOnce() }
      .filter { it.address == "+255712345678" }
    assertEquals(1, sent.size)
    assertEquals("Niko njiani", sent.first().displayBody)

    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    val active = nm.activeNotifications.firstOrNull()?.notification
    assertNotNull(active)
    assertFalse(
      "Quick reply must not post failure notification",
      active!!.extras.getCharSequence("android.title")?.toString().orEmpty().contains("not sent"),
    )
  }

  @Test
  fun all12SoundAssetsExistWithValidWavHeadersAndDistinctCategories() {
    val builtInOut = SentToneOption.entries
    val builtInIn = ReceivedToneOption.entries
    assertEquals(6, builtInOut.size)
    assertEquals(6, builtInIn.size)

    val allRawIds = (builtInOut.map { it.rawResId } + builtInIn.map { it.rawResId }).toSet()
    assertEquals("All 12 sound options must point to unique raw resources", 12, allRawIds.size)

    fun parseAndValidateWav(resId: Int): Pair<Int, Int> {
      val bytes = context.resources.openRawResource(resId).use { it.readBytes() }
      assertTrue("WAV file must be larger than header + 1000 bytes", bytes.size > 1044)
      assertEquals("RIFF", String(bytes, 0, 4))
      assertEquals("WAVE", String(bytes, 8, 4))
      assertEquals("fmt ", String(bytes, 12, 4))
      fun leShort(offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or ((bytes[offset + 1].toInt() and 0xFF) shl 8)
      fun leInt(offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or
          ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
          ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
          ((bytes[offset + 3].toInt() and 0xFF) shl 24)
      assertEquals("Must be uncompressed PCM", 1, leShort(20))
      assertEquals("Must be mono", 1, leShort(22))
      assertEquals("Sample rate must be 48000 Hz", 48000, leInt(24))
      assertEquals("Bits per sample must be 16", 16, leShort(34))
      assertEquals("data", String(bytes, 36, 4))
      val dataSize = leInt(40)
      assertTrue("Data chunk size must match file", dataSize >= 4800 && 44 + dataSize <= bytes.size)
      var maxAmp = 0
      var i = 44
      while (i + 1 < 44 + dataSize) {
        val sample = (bytes[i].toInt() and 0xFF) or (bytes[i + 1].toInt() shl 8)
        val absSample = kotlin.math.abs(sample)
        if (absSample > maxAmp) maxAmp = absSample
        i += 2
      }
      assertTrue("Sound asset must not be silent placeholder", maxAmp > 1000)
      val durationMs = (dataSize / 2) * 1000 / 48000
      return durationMs to maxAmp
    }

    val outDurations = builtInOut.map { parseAndValidateWav(it.rawResId).first }
    val inDurations = builtInIn.map { parseAndValidateWav(it.rawResId).first }
    assertTrue("Outgoing confirmations should stay brief (<= 250 ms)", outDurations.all { it in 50..250 })
    assertTrue("Incoming alerts should be longer & distinct (>= 300 ms)", inDurations.all { it >= 300 })

    // Warm up SoundPool and verify preview/stop lifecycle for both categories without error
    MessageTonePlayer.warmUp(context)
    MessageTonePlayer.previewSentTone(context, SentToneOption.SOFT_DIGITAL_TAP.id)
    MessageTonePlayer.previewReceivedTone(context, ReceivedToneOption.SOFT_INCOMING_CHIME.id)
    MessageTonePlayer.stopPlayback()
    assertNull(MessageTonePlayer.activePreviewKey.value)
  }

  @Test
  fun instantSendHapticTriggersSynchronouslyOnTapEvenBeforeAsyncSendCallbackCompletes() {
    @Suppress("DEPRECATION")
    val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
    shadowOf(vibrator).setHasVibrator(true)

    // Ensure any prior test's 80ms haptic debounce window has elapsed
    Thread.sleep(95)

    var asyncCallbackToCompleteLater: ((Boolean) -> Unit)? = null
    var effectAtDispatchInvocation = -1

    composeRule.setContent {
      PdMessagesTheme {
        ConversationScreen(
          address = "+255700123456",
          contactName = "Asha",
          contactPhotoUri = null,
          messages = emptyList(),
          preferences = UserPreferences(outgoingHapticEnabled = true, sentMessageSoundEnabled = true),
          activeSims = listOf(SimCardInfo(7, 0, "Vodacom", "Vodacom", "", "", "tz", isDefaultSms = true)),
          simEnvironmentState = SimEnvironmentState(hasTelephonyHardware = true, hasPhoneStatePermission = true),
          selectedSubId = 7,
          isDefaultSmsApp = true,
          hasSmsPermissions = true,
          onBack = {},
          onSendMessage = { _, _, onSent ->
            // Capture vibrator state right when async SMS dispatch begins (before callback completes)
            effectAtDispatchInvocation = shadowOf(vibrator).effectId
            asyncCallbackToCompleteLater = onSent
          },
          onSelectSim = {},
          onDeleteMessage = {},
          onBlockContact = {},
          onOpenScheduleForContact = {},
          onShowNotice = {},
        )
      }
    }

    composeRule.onNodeWithTag("message_composer_input").performTextInput("Instant haptic test")
    composeRule.onNodeWithTag("send_sms_button").performClick()
    composeRule.waitForIdle()

    // Async callback has NOT completed yet, yet synchronous haptic must have fired immediately!
    assertNotNull(asyncCallbackToCompleteLater)
    assertEquals(
      "Vibrator EFFECT_CLICK must fire synchronously on send tap before async SMS dispatch callback begins",
      VibrationEffect.EFFECT_CLICK,
      effectAtDispatchInvocation,
    )
    assertEquals(
      "ShadowVibrator must record EFFECT_CLICK from synchronous send tap",
      VibrationEffect.EFFECT_CLICK,
      shadowOf(vibrator).effectId,
    )

    // Complete async rejection: draft must remain intact
    asyncCallbackToCompleteLater?.invoke(false)
    composeRule.waitForIdle()

    // Verify disabled preference does not invoke vibrator even after debounce window
    Thread.sleep(95)
    @Suppress("DEPRECATION")
    vibrator.vibrate(VibrationEffect.createOneShot(10L, 50))
    assertEquals(10L, shadowOf(vibrator).milliseconds)
    MessageTonePlayer.triggerSendHaptic(context, enabled = false)
    assertEquals("Disabled outgoing haptic must not override vibrator state", 10L, shadowOf(vibrator).milliseconds)
  }

  @Test
  fun redesignedSoundSettingsShowsAll12AudioOptionsWithPerRowPreviewButtons() {
    var selectedSent = ""
    var selectedReceived = ""

    composeRule.setContent {
      PdMessagesTheme {
        NotificationSettingsScreen(
          preferences = UserPreferences(),
          hasNotificationPermission = true,
          onBack = {},
          onRequestNotificationPermission = {},
          onToggleNotifications = {},
          onTogglePreview = {},
          onToggleVibrate = {},
          onToggleSentSound = {},
          onToggleInChatIncomingSound = {},
          onSelectSentTone = { id, _ -> selectedSent = id },
          onSelectReceivedTone = { id, _ -> selectedReceived = id },
        )
      }
    }

    SentToneOption.entries.forEach { option ->
      composeRule.onNodeWithTag("sent_tone_chip_${option.id}").performScrollTo().assertIsDisplayed()
      composeRule.onNodeWithTag("preview_sent_tone_${option.id}").performScrollTo().assertIsDisplayed()
    }
    ReceivedToneOption.entries.forEach { option ->
      composeRule.onNodeWithTag("received_tone_chip_${option.id}").performScrollTo().assertIsDisplayed()
      composeRule.onNodeWithTag("preview_received_tone_${option.id}").performScrollTo().assertIsDisplayed()
    }

    composeRule.onNodeWithTag("preview_sent_tone_${SentToneOption.MODERN_BUBBLE_POP.id}").performScrollTo().performClick()
    composeRule.onNodeWithTag("sent_tone_chip_${SentToneOption.MODERN_BUBBLE_POP.id}").performScrollTo().performClick()
    composeRule.onNodeWithTag("received_tone_chip_${ReceivedToneOption.MINIMAL_DIGITAL_BELL.id}").performScrollTo().performClick()

    composeRule.onAllNodesWithTag("choose_sent_custom_audio_btn").let {
      assertEquals(0, it.fetchSemanticsNodes().size)
    }
    composeRule.onAllNodesWithTag("choose_received_custom_audio_btn").let {
      assertEquals(0, it.fetchSemanticsNodes().size)
    }

    assertEquals(SentToneOption.MODERN_BUBBLE_POP.id, selectedSent)
    assertEquals(ReceivedToneOption.MINIMAL_DIGITAL_BELL.id, selectedReceived)
    MessageTonePlayer.stopPlayback()
  }
}
