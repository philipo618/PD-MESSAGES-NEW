package com.example.telecom

import android.content.Intent
import android.os.Build
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.CallEndpoint
import android.telecom.InCallService
import com.example.PdMessagesApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class PdInCallService : InCallService() {

  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private var proximityManager: CallProximityManager? = null
  private var stateCollectJob: Job? = null
  private var lastLaunchedCallId: String? = null

  override fun onCreate() {
    super.onCreate()
    val app = applicationContext as? PdMessagesApp
    if (app != null) {
      CallController.initialize(app, app.contactsRepository, app.database.contactAvatarDao())
    }
    proximityManager = CallProximityManager(this)
    CallNotificationHelper.ensureCallChannel(this)

    stateCollectJob =
      serviceScope.launch {
        CallController.uiState.collectLatest { state ->
          val primary = state.primaryCall
          proximityManager?.updateForCallState(state.shouldUseProximitySensor)
          if (primary == null) {
            CallNotificationHelper.cancelCallNotification(this@PdInCallService)
            lastLaunchedCallId = null
          } else {
            CallNotificationHelper.postCallNotification(this@PdInCallService, primary)
          }
        }
      }
  }

  override fun onCallAdded(call: Call) {
    super.onCallAdded(call)
    CallController.onCallAdded(this, call)

    serviceScope.launch {
      val app = applicationContext as? PdMessagesApp
      // Custom PD Call Interface MUST default to OFF until user explicitly enables it
      val callInterfaceEnabled =
        runCatching { app?.preferencesRepository?.preferencesFlow?.first()?.pdCallInterfaceEnabled ?: false }
          .getOrDefault(false)
      val primary = CallController.uiState.value.primaryCall
      if (callInterfaceEnabled && primary != null && lastLaunchedCallId != primary.callId) {
        lastLaunchedCallId = primary.callId
        val launchIntent =
          Intent(this@PdInCallService, CallActivity::class.java).apply {
            flags =
              Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
          }
        // On Android 14+, CallStyle notification carries fullScreenIntent for incoming calls when permitted.
        if (primary.state != ManagedCallState.RINGING || CallNotificationHelper.canUseFullScreenIntentCompat(this@PdInCallService)) {
          runCatching { startActivity(launchIntent) }
        }
      }
    }
  }

  override fun onCallRemoved(call: Call) {
    super.onCallRemoved(call)
    CallController.onCallRemoved(call)
  }

  @Deprecated("Deprecated in API 34 in favor of CallEndpoint callbacks; retained for minSdk 24..33 compatibility")
  override fun onCallAudioStateChanged(audioState: CallAudioState?) {
    @Suppress("DEPRECATION")
    super.onCallAudioStateChanged(audioState)
    CallController.onCallAudioStateChanged(audioState)
  }

  override fun onCallEndpointChanged(callEndpoint: CallEndpoint) {
    super.onCallEndpointChanged(callEndpoint)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
      CallController.onCallEndpointChanged(callEndpoint)
    }
  }

  override fun onAvailableCallEndpointsChanged(availableEndpoints: List<CallEndpoint>) {
    super.onAvailableCallEndpointsChanged(availableEndpoints)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
      CallController.onAvailableCallEndpointsChanged(availableEndpoints)
    }
  }

  override fun onMuteStateChanged(isMuted: Boolean) {
    super.onMuteStateChanged(isMuted)
    CallController.onMuteStateChanged(isMuted)
  }

  override fun onDestroy() {
    stateCollectJob?.cancel()
    proximityManager?.releaseProximity()
    proximityManager = null
    CallController.attachAudioHost(null)
    CallNotificationHelper.cancelCallNotification(this)
    serviceScope.cancel()
    super.onDestroy()
  }
}
