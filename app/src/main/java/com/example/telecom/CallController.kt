package com.example.telecom

import android.content.Context
import android.net.Uri
import android.os.Build
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.CallEndpoint
import android.telecom.DisconnectCause
import android.telecom.InCallService
import android.telecom.PhoneAccountHandle
import android.telecom.VideoProfile
import androidx.annotation.RequiresApi
import com.example.data.contacts.ContactsRepository
import com.example.data.local.ContactAvatarDao
import com.example.domain.Categorizer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ManagedCallState {
  DIALING,
  CONNECTING,
  RINGING,
  ACTIVE,
  HOLDING,
  DISCONNECTING,
  DISCONNECTED,
  SELECT_PHONE_ACCOUNT,
  UNKNOWN,
  ;

  val isTerminal: Boolean
    get() = this == DISCONNECTED || this == DISCONNECTING

  val statusChipText: String
    get() =
      when (this) {
        DIALING -> "DIALING"
        CONNECTING -> "CONNECTING"
        RINGING -> "INCOMING"
        ACTIVE -> "CONNECTED"
        HOLDING -> "ON HOLD"
        DISCONNECTING -> "ENDING"
        DISCONNECTED -> "ENDED"
        SELECT_PHONE_ACCOUNT -> "SELECT SIM"
        UNKNOWN -> "CALLING"
      }

  val footerLabel: String
    get() =
      when (this) {
        DIALING -> "Dialing…"
        CONNECTING -> "Connecting…"
        RINGING -> "Incoming Call"
        ACTIVE -> "Active Call"
        HOLDING -> "On Hold"
        DISCONNECTING -> "Ending…"
        DISCONNECTED -> "Call Ended"
        SELECT_PHONE_ACCOUNT -> "Select SIM"
        UNKNOWN -> "Calling…"
      }
}

sealed interface CallRecordingCapability {
  data class Unsupported(val reason: String) : CallRecordingCapability
  data object Ready : CallRecordingCapability
}

data class CallSessionSnapshot(
  val callId: String,
  val state: ManagedCallState,
  val phoneNumber: String,
  val contactDisplayName: String,
  val contactPhotoUri: String?,
  val carrierName: String,
  val signalLevel: Int, // -1 if unavailable, else 0..4
  val connectTimeMillis: Long, // strictly 0L until state == ACTIVE
  val canHold: Boolean,
  val canSwap: Boolean,
  val canMerge: Boolean,
  val disconnectReason: String? = null,
  val isSavedContact: Boolean = false,
)

data class CallUiState(
  val primaryCall: CallSessionSnapshot? = null,
  val secondaryCall: CallSessionSnapshot? = null,
  val isMuted: Boolean = false,
  val audioRoute: Int = CallAudioState.ROUTE_EARPIECE,
  val supportedAudioRoutes: Int = CallAudioState.ROUTE_EARPIECE or CallAudioState.ROUTE_SPEAKER,
  val recordingCapability: CallRecordingCapability =
    CallRecordingCapability.Unsupported(
      "Android 10+ restricts remote carrier call recording for third-party dialer apps."
    ),
  val statusMessage: String? = null,
) {
  val hasCalls: Boolean get() = primaryCall != null
  val isSpeakerOn: Boolean get() = (audioRoute and CallAudioState.ROUTE_SPEAKER) != 0
  val isBluetoothOn: Boolean get() = (audioRoute and CallAudioState.ROUTE_BLUETOOTH) != 0
  val isHeadsetOn: Boolean get() = (audioRoute and CallAudioState.ROUTE_WIRED_HEADSET) != 0
  val shouldUseProximitySensor: Boolean
    get() =
      primaryCall != null &&
        !primaryCall.state.isTerminal &&
        !isSpeakerOn &&
        !isBluetoothOn &&
        !isHeadsetOn
}

interface CallControlAdapter {
  val callId: String
  fun answer()
  fun rejectOrDisconnect()
  fun hold()
  fun unhold()
  fun swapWithOther()
  fun conferenceWith(other: CallControlAdapter)
  fun playDtmfTone(digit: Char)
  fun stopDtmfTone()
  fun snapshot(context: Context, contactsRepo: ContactsRepository?): CallSessionSnapshot
}

interface AudioRouteHost {
  fun setMutedState(muted: Boolean)
  fun setAudioRouteState(route: Int)
}

object CallController {

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

  private val _uiState = MutableStateFlow(CallUiState())
  val uiState: StateFlow<CallUiState> = _uiState.asStateFlow()

  private var appContext: Context? = null
  private var contactsRepo: ContactsRepository? = null
  private var avatarDao: ContactAvatarDao? = null
  private var audioRouteHost: AudioRouteHost? = null

  private val activeAdapters = linkedMapOf<String, CallControlAdapter>()
  private val platformCallToId = mutableMapOf<Call, String>()
  private val callbacksByCall = mutableMapOf<Call, Call.Callback>()
  private var availableEndpointsCache: List<CallEndpoint> = emptyList()
  private var nextAdapterId = 1

  fun initialize(
    context: Context,
    contactsRepository: ContactsRepository,
    contactAvatarDao: ContactAvatarDao? = null,
  ) {
    appContext = context.applicationContext
    contactsRepo = contactsRepository
    avatarDao = contactAvatarDao
  }

  internal fun attachAudioHost(host: AudioRouteHost?) {
    audioRouteHost = host
  }

  fun onCallAdded(service: InCallService, call: Call) {
    appContext = service.applicationContext
    attachAudioHost(
      object : AudioRouteHost {
        override fun setMutedState(muted: Boolean) {
          runCatching { service.setMuted(muted) }
        }

        override fun setAudioRouteState(route: Int) {
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val targetType = mapRouteMaskToEndpointType(route)
            val match = availableEndpointsCache.firstOrNull { it.endpointType == targetType }
            if (match != null) {
              runCatching {
                service.requestCallEndpointChange(match, service.mainExecutor) { }
              }
              return
            }
          }
          @Suppress("DEPRECATION")
          runCatching { service.setAudioRoute(route) }
        }
      }
    )

    val id = "call_${nextAdapterId++}"
    platformCallToId[call] = id
    val adapter = TelecomCallAdapter(id, call)

    val callback =
      object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) {
          if (state == Call.STATE_DISCONNECTED) {
            // Remove immediately so terminal calls never emit an ongoing call notification
            removePlatformCall(call)
          } else {
            rebuildState()
          }
        }

        override fun onDetailsChanged(call: Call, details: Call.Details) {
          val rawState =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
              details.state
            } else {
              @Suppress("DEPRECATION")
              call.state
            }
          if (rawState == Call.STATE_DISCONNECTED) {
            removePlatformCall(call)
          } else {
            rebuildState()
          }
        }
      }
    val initialRawState =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        call.details?.state ?: Call.STATE_NEW
      } else {
        @Suppress("DEPRECATION")
        call.state
      }
    if (initialRawState == Call.STATE_DISCONNECTED) {
      // Never register a call that is already disconnected
      platformCallToId.remove(call)
      return
    }
    callbacksByCall[call] = callback
    call.registerCallback(callback)
    activeAdapters[id] = adapter
    rebuildState()

    // Also resolve custom contact avatar from Room asynchronously if available
    scope.launch { enrichCustomAvatarForCall(id) }
  }

  fun onCallRemoved(call: Call) {
    removePlatformCall(call)
  }

  internal fun resolveCallId(call: Call): String? = platformCallToId[call]

  private fun removePlatformCall(call: Call) {
    callbacksByCall.remove(call)?.let { cb -> runCatching { call.unregisterCallback(cb) } }
    val id = platformCallToId.remove(call) ?: return
    activeAdapters.remove(id)
    rebuildState()
  }

  fun onCallAudioStateChanged(audioState: CallAudioState?) {
    if (audioState == null) return
    _uiState.update {
      it.copy(
        isMuted = audioState.isMuted,
        audioRoute = audioState.route,
        supportedAudioRoutes = audioState.supportedRouteMask,
      )
    }
  }

  fun onMuteStateChanged(isMuted: Boolean) {
    _uiState.update { it.copy(isMuted = isMuted) }
  }

  @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
  fun onCallEndpointChanged(endpoint: CallEndpoint) {
    val routeMask = mapEndpointTypeToRouteMask(endpoint.endpointType)
    _uiState.update { it.copy(audioRoute = routeMask) }
  }

  @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
  fun onAvailableCallEndpointsChanged(endpoints: List<CallEndpoint>) {
    availableEndpointsCache = endpoints
    var mask = 0
    endpoints.forEach { ep -> mask = mask or mapEndpointTypeToRouteMask(ep.endpointType) }
    if (mask == 0) mask = CallAudioState.ROUTE_EARPIECE or CallAudioState.ROUTE_SPEAKER
    _uiState.update { it.copy(supportedAudioRoutes = mask) }
  }

  @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
  private fun mapEndpointTypeToRouteMask(endpointType: Int): Int =
    when (endpointType) {
      CallEndpoint.TYPE_SPEAKER -> CallAudioState.ROUTE_SPEAKER
      CallEndpoint.TYPE_BLUETOOTH -> CallAudioState.ROUTE_BLUETOOTH
      CallEndpoint.TYPE_WIRED_HEADSET -> CallAudioState.ROUTE_WIRED_HEADSET
      else -> CallAudioState.ROUTE_EARPIECE
    }

  @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
  private fun mapRouteMaskToEndpointType(route: Int): Int =
    when {
      (route and CallAudioState.ROUTE_SPEAKER) != 0 -> CallEndpoint.TYPE_SPEAKER
      (route and CallAudioState.ROUTE_BLUETOOTH) != 0 -> CallEndpoint.TYPE_BLUETOOTH
      (route and CallAudioState.ROUTE_WIRED_HEADSET) != 0 -> CallEndpoint.TYPE_WIRED_HEADSET
      else -> CallEndpoint.TYPE_EARPIECE
    }

  internal fun addAdapterForTest(adapter: CallControlAdapter) {
    activeAdapters[adapter.callId] = adapter
    rebuildState()
  }

  internal fun removeAdapterForTest(callId: String) {
    activeAdapters.remove(callId)
    rebuildState()
  }

  internal fun clearAllForTest() {
    activeAdapters.clear()
    platformCallToId.clear()
    callbacksByCall.clear()
    audioRouteHost = null
    _uiState.value = CallUiState()
  }

  internal fun notifyAdapterUpdatedForTest() {
    rebuildState()
  }

  private fun rebuildState() {
    val ctx = appContext
    val list =
      activeAdapters.values.map { adapter ->
        adapter.snapshot(ctx ?: throw IllegalStateException("CallController not initialized"), contactsRepo)
      }
    val ordered =
      list.sortedBy { snap ->
        when (snap.state) {
          ManagedCallState.RINGING -> 0
          ManagedCallState.ACTIVE -> 1
          ManagedCallState.DIALING,
          ManagedCallState.CONNECTING -> 2
          ManagedCallState.HOLDING -> 3
          else -> 4
        }
      }
    _uiState.update { current ->
      current.copy(
        primaryCall = ordered.getOrNull(0),
        secondaryCall = ordered.getOrNull(1),
      )
    }
  }

  private suspend fun enrichCustomAvatarForCall(callId: String) {
    val dao = avatarDao ?: return
    val current = _uiState.value.primaryCall?.takeIf { it.callId == callId }
      ?: _uiState.value.secondaryCall?.takeIf { it.callId == callId }
      ?: return
    if (!current.contactPhotoUri.isNullOrBlank()) return
    val key = Categorizer.matchKey(current.phoneNumber)
    if (key.isBlank()) return
    val entity = dao.getByPhoneKey(key) ?: return
    val path = entity.customImagePath?.takeIf { it.isNotBlank() } ?: return
    val uri = Uri.fromFile(java.io.File(path)).toString()
    _uiState.update { state ->
      state.copy(
        primaryCall =
          state.primaryCall?.let {
            if (it.callId == callId && it.contactPhotoUri.isNullOrBlank()) it.copy(contactPhotoUri = uri) else it
          },
        secondaryCall =
          state.secondaryCall?.let {
            if (it.callId == callId && it.contactPhotoUri.isNullOrBlank()) it.copy(contactPhotoUri = uri) else it
          },
      )
    }
  }

  fun answerPrimaryCall() {
    val primaryId = _uiState.value.primaryCall?.callId ?: return
    activeAdapters[primaryId]?.answer()
  }

  fun answerCall(callId: String) {
    val adapter = activeAdapters[callId] ?: _uiState.value.primaryCall?.callId?.let { activeAdapters[it] }
    adapter?.answer()
  }

  fun rejectOrEndPrimaryCall() {
    val primaryId = _uiState.value.primaryCall?.callId ?: return
    activeAdapters[primaryId]?.rejectOrDisconnect()
  }

  fun rejectOrEndCall(callId: String) {
    val adapter = activeAdapters[callId] ?: _uiState.value.primaryCall?.callId?.let { activeAdapters[it] }
    adapter?.rejectOrDisconnect()
  }

  fun toggleHoldPrimaryCall() {
    val primary = _uiState.value.primaryCall ?: return
    val adapter = activeAdapters[primary.callId] ?: return
    if (primary.state == ManagedCallState.HOLDING) {
      adapter.unhold()
    } else if (primary.canHold && primary.state == ManagedCallState.ACTIVE) {
      adapter.hold()
    }
  }

  fun swapCalls() {
    val primary = _uiState.value.primaryCall ?: return
    val adapter = activeAdapters[primary.callId] ?: return
    adapter.swapWithOther()
  }

  fun mergeCalls() {
    val primary = _uiState.value.primaryCall ?: return
    val secondary = _uiState.value.secondaryCall ?: return
    val a1 = activeAdapters[primary.callId] ?: return
    val a2 = activeAdapters[secondary.callId] ?: return
    a1.conferenceWith(a2)
  }

  fun toggleMute() {
    val next = !_uiState.value.isMuted
    audioRouteHost?.setMutedState(next)
    _uiState.update { it.copy(isMuted = next) }
  }

  fun toggleSpeaker() {
    val current = _uiState.value
    val nextRoute =
      if (current.isSpeakerOn) CallAudioState.ROUTE_WIRED_OR_EARPIECE
      else CallAudioState.ROUTE_SPEAKER
    selectAudioRoute(nextRoute)
  }

  fun selectAudioRoute(route: Int) {
    audioRouteHost?.setAudioRouteState(route)
    _uiState.update { it.copy(audioRoute = route) }
  }

  fun playDtmf(digit: Char) {
    val primaryId = _uiState.value.primaryCall?.callId ?: return
    activeAdapters[primaryId]?.playDtmfTone(digit)
  }

  fun stopDtmf() {
    val primaryId = _uiState.value.primaryCall?.callId ?: return
    activeAdapters[primaryId]?.stopDtmfTone()
  }

  fun clearStatusMessage() {
    _uiState.update { it.copy(statusMessage = null) }
  }

  fun setStatusMessage(message: String) {
    _uiState.update { it.copy(statusMessage = message) }
  }

  private class TelecomCallAdapter(
    override val callId: String,
    val call: Call,
  ) : CallControlAdapter {

    override fun answer() {
      runCatching { call.answer(VideoProfile.STATE_AUDIO_ONLY) }
    }

    override fun rejectOrDisconnect() {
      val state = mapPlatformState(call)
      if (state == ManagedCallState.RINGING) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
          runCatching { call.reject(Call.REJECT_REASON_DECLINED) }
        } else {
          runCatching { call.reject(false, null) }
        }
      } else {
        runCatching { call.disconnect() }
      }
    }

    override fun hold() {
      runCatching { call.hold() }
    }

    override fun unhold() {
      runCatching { call.unhold() }
    }

    override fun swapWithOther() {
      runCatching {
        if (call.details?.can(Call.Details.CAPABILITY_SWAP_CONFERENCE) == true) {
          call.swapConference()
        } else if (mapPlatformState(call) == ManagedCallState.HOLDING) {
          call.unhold()
        } else {
          call.hold()
        }
      }
    }

    override fun conferenceWith(other: CallControlAdapter) {
      val otherPlatform = (other as? TelecomCallAdapter)?.call ?: return
      runCatching { call.conference(otherPlatform) }
    }

    override fun playDtmfTone(digit: Char) {
      runCatching { call.playDtmfTone(digit) }
    }

    override fun stopDtmfTone() {
      runCatching { call.stopDtmfTone() }
    }

    override fun snapshot(
      context: Context,
      contactsRepo: ContactsRepository?,
    ): CallSessionSnapshot {
      val details = call.details
      val rawNumber = details?.handle?.schemeSpecificPart?.trim().orEmpty()
      val contactMatch =
        if (rawNumber.isNotBlank()) contactsRepo?.findContactForAddress(rawNumber) else null
      val displayName =
        contactMatch?.name?.takeIf { it.isNotBlank() }
          ?: details?.callerDisplayName?.takeIf { it.isNotBlank() }
          ?: details?.let {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
              it.contactDisplayName?.takeIf { name -> name.isNotBlank() }
            } else {
              null
            }
          }
          ?: rawNumber.ifBlank { "Unknown Caller" }
      val photoUri =
        contactMatch?.photoUri
          ?: details?.let {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
              it.contactPhotoUri?.toString()
            } else {
              null
            }
          }
      val mappedState = mapPlatformState(call)
      val accountHandle: PhoneAccountHandle? = details?.accountHandle
      val carrier = CallDialerHelper.resolveCarrierLabel(context, accountHandle)
      val signal = CallDialerHelper.resolveSignalBarsLevel(context, accountHandle)
      val connectMillis =
        if (mappedState == ManagedCallState.ACTIVE) {
          (details?.connectTimeMillis ?: 0L).takeIf { it > 0L } ?: System.currentTimeMillis()
        } else {
          0L
        }
      val capabilities = details?.callCapabilities ?: 0
      val disconnectLabel =
        if (mappedState == ManagedCallState.DISCONNECTED) {
          val cause: DisconnectCause? = details?.disconnectCause
          cause?.label?.toString()?.takeIf { it.isNotBlank() }
            ?: cause?.description?.toString()?.takeIf { it.isNotBlank() }
        } else {
          null
        }
      val hasSavedContact = !contactMatch?.name.isNullOrBlank()
      return CallSessionSnapshot(
        callId = callId,
        state = mappedState,
        phoneNumber = rawNumber.ifBlank { "Private Number" },
        contactDisplayName = displayName,
        contactPhotoUri = photoUri,
        carrierName = carrier,
        signalLevel = signal,
        connectTimeMillis = connectMillis,
        canHold = (capabilities and Call.Details.CAPABILITY_HOLD) != 0 ||
          (capabilities and Call.Details.CAPABILITY_SUPPORT_HOLD) != 0,
        canSwap = (capabilities and Call.Details.CAPABILITY_SWAP_CONFERENCE) != 0,
        canMerge = (capabilities and Call.Details.CAPABILITY_MERGE_CONFERENCE) != 0,
        disconnectReason = disconnectLabel,
        isSavedContact = hasSavedContact,
      )
    }

    private fun mapPlatformState(call: Call): ManagedCallState {
      val rawState =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
          call.details?.state ?: Call.STATE_NEW
        } else {
          @Suppress("DEPRECATION")
          call.state
        }
      return when (rawState) {
        Call.STATE_DIALING -> ManagedCallState.DIALING
        Call.STATE_CONNECTING -> ManagedCallState.CONNECTING
        Call.STATE_RINGING -> ManagedCallState.RINGING
        Call.STATE_ACTIVE -> ManagedCallState.ACTIVE
        Call.STATE_HOLDING -> ManagedCallState.HOLDING
        Call.STATE_DISCONNECTING -> ManagedCallState.DISCONNECTING
        Call.STATE_DISCONNECTED -> ManagedCallState.DISCONNECTED
        Call.STATE_SELECT_PHONE_ACCOUNT -> ManagedCallState.SELECT_PHONE_ACCOUNT
        else -> ManagedCallState.UNKNOWN
      }
    }
  }
}
