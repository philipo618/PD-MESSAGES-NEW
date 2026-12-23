package com.example.telecom

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.PdMessagesApp
import com.example.data.local.UserPreferences
import com.example.ui.screens.CallScreen
import com.example.ui.theme.PdMessagesTheme
import com.example.ui.theme.PdThemeCatalog
import kotlinx.coroutines.delay

class CallActivity : ComponentActivity() {

  private var proximityManager: CallProximityManager? = null

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    configureLockScreenWindow()
    enableEdgeToEdge()

    val app = applicationContext as PdMessagesApp
    proximityManager = CallProximityManager(this)

    setContent {
      val preferences by app.preferencesRepository.preferencesFlow.collectAsStateWithLifecycle(
        initialValue = UserPreferences()
      )
      val callState by CallController.uiState.collectAsStateWithLifecycle()
      val contacts by app.contactsRepository.contacts.collectAsStateWithLifecycle()
      val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
      val activeTheme =
        PdThemeCatalog.resolveEffectiveTheme(
          appearanceMode = preferences.themeAppearanceMode,
          themeId = preferences.themeId,
          systemIsDark = systemDark,
        )
      val phoneTypography =
        com.example.ui.theme.PhoneTypographySpec(
          customEnabled = preferences.phoneCustomFontEnabled,
          fontFamily = preferences.phoneFontStyle.fontFamily,
          fontSizeSp = preferences.phoneFontSizeSp,
          fontWeight = preferences.phoneFontWeight.bodyWeight,
          textColorOverride = com.example.ui.theme.parseOptionalHexColor(preferences.phoneTextColorHex),
          keypadDigitColorOverride = com.example.ui.theme.parseOptionalHexColor(preferences.phoneKeypadDigitColorHex),
          secondaryTextColorOverride = com.example.ui.theme.parseOptionalHexColor(preferences.phoneSecondaryTextColorHex),
          dialInputColorOverride = com.example.ui.theme.parseOptionalHexColor(preferences.phoneDialInputColorHex),
        )

      LaunchedEffect(callState.shouldUseProximitySensor) {
        proximityManager?.updateForCallState(callState.shouldUseProximitySensor)
      }

      val isRinging = callState.primaryCall?.state == ManagedCallState.RINGING
      LaunchedEffect(isRinging) {
        updateKeepScreenOn(isRinging)
      }

      LaunchedEffect(callState.hasCalls) {
        if (!callState.hasCalls) {
          updateKeepScreenOn(false)
          delay(650L)
          if (!CallController.uiState.value.hasCalls) {
            finishAndRemoveTask()
          }
        }
      }

      PdMessagesTheme(
        pdTheme = activeTheme,
        fontStyle = preferences.fontStyle,
        fontWeightOption = preferences.fontWeight,
        fontSizeSp = preferences.fontSizeSp,
        defaultAvatarStyle = preferences.defaultAvatarStyle,
        phoneTypography = phoneTypography,
      ) {
        CallScreen(
          callState = callState,
          preferences = preferences,
          contacts = contacts,
          onAnswerCall = { CallController.answerPrimaryCall() },
          onRejectOrEndCall = { CallController.rejectOrEndPrimaryCall() },
          onToggleHold = { CallController.toggleHoldPrimaryCall() },
          onToggleMute = { CallController.toggleMute() },
          onToggleSpeaker = { CallController.toggleSpeaker() },
          onSelectAudioRoute = { route -> CallController.selectAudioRoute(route) },
          onSwapCalls = { CallController.swapCalls() },
          onMergeCalls = { CallController.mergeCalls() },
          onPlayDtmf = { digit -> CallController.playDtmf(digit) },
          onStopDtmf = { CallController.stopDtmf() },
          onDialAdditionalNumber = { number ->
            CallDialerHelper.placeCall(
              context = this@CallActivity,
              rawNumber = number,
              preferredSubId = preferences.defaultSubscriptionId,
              allowPermissionPrompt = false,
            )
          },
          onOpenSystemDialer = {
            CallDialerHelper.openSystemDialFallback(
              context = this@CallActivity,
              cleanNumber = "",
              reason = "Opened system dialer.",
            )
          },
          onClearStatusMessage = { CallController.clearStatusMessage() },
          onDismissCallScreen = { finishAndRemoveTask() },
        )
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    configureLockScreenWindow()
  }

  internal fun configureLockScreenWindow() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
      setShowWhenLocked(true)
      setTurnScreenOn(true)
    } else {
      @Suppress("DEPRECATION")
      window.addFlags(
        WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
          WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
      )
    }
  }

  private fun updateKeepScreenOn(keepOn: Boolean) {
    if (keepOn) {
      window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    } else {
      window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
  }

  override fun onDestroy() {
    updateKeepScreenOn(false)
    proximityManager?.releaseProximity()
    proximityManager = null
    super.onDestroy()
  }
}
