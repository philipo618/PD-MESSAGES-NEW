package com.example.telephony

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.example.domain.SimCardInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class SimEnvironmentState(
  val activeSims: List<SimCardInfo> = emptyList(),
  val hasTelephonyHardware: Boolean = false,
  val hasPhoneStatePermission: Boolean = false,
  val isEmulator: Boolean = false,
  val isAirplaneModeOn: Boolean = false,
  val systemDefaultSmsSubId: Int = SubscriptionManager.INVALID_SUBSCRIPTION_ID,
) {
  val requiresExplicitSimSelection: Boolean
    get() =
      activeSims.size > 1 &&
        (systemDefaultSmsSubId <= 0 || activeSims.none { it.subscriptionId == systemDefaultSmsSubId })
}

sealed class SimResolutionResult {
  data class Ready(
    val subscriptionId: Int,
    val sim: SimCardInfo?,
    val isEmulatorSimulated: Boolean,
  ) : SimResolutionResult()

  data class Unavailable(val reason: String) : SimResolutionResult()
}

class SimManager(private val context: Context) {

  private val subscriptionManager: SubscriptionManager? =
    context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager

  private val telephonyManager: TelephonyManager? =
    context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager

  private val _activeSims = MutableStateFlow<List<SimCardInfo>>(emptyList())
  val activeSims: StateFlow<List<SimCardInfo>> = _activeSims.asStateFlow()

  private val _environmentState = MutableStateFlow(SimEnvironmentState())
  val environmentState: StateFlow<SimEnvironmentState> = _environmentState.asStateFlow()

  private var subListenerRegistered = false
  private var broadcastReceiverRegistered = false
  private val mainHandler = Handler(Looper.getMainLooper())
  private var subscriptionsListener: SubscriptionManager.OnSubscriptionsChangedListener? = null

  private val simStateBroadcastReceiver =
    object : BroadcastReceiver() {
      override fun onReceive(ctx: Context?, intent: Intent?) {
        refreshSims()
      }
    }

  fun hasTelephonyHardware(): Boolean =
    context.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)

  fun hasPhoneStatePermission(): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) ==
      PackageManager.PERMISSION_GRANTED

  fun hasPhoneNumbersPermission(): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_NUMBERS) ==
        PackageManager.PERMISSION_GRANTED || hasPhoneStatePermission()
    } else {
      hasPhoneStatePermission()
    }

  fun isAirplaneModeOn(): Boolean =
    try {
      Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) != 0
    } catch (_: Throwable) {
      false
    }

  fun isEmulatorEnvironment(): Boolean = detectEmulator()

  fun startListening() {
    refreshSims()
    if (!subListenerRegistered && subscriptionManager != null && hasPhoneStatePermission()) {
      if (Looper.myLooper() == Looper.getMainLooper()) {
        registerSubscriptionsListenerOnMain()
      } else {
        mainHandler.post { registerSubscriptionsListenerOnMain() }
      }
    }
    if (!broadcastReceiverRegistered) {
      try {
        val filter =
          IntentFilter().apply {
            addAction(Intent.ACTION_AIRPLANE_MODE_CHANGED)
            addAction("android.intent.action.SIM_STATE_CHANGED")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
              addAction(SubscriptionManager.ACTION_DEFAULT_SMS_SUBSCRIPTION_CHANGED)
            }
          }
        ContextCompat.registerReceiver(
          context,
          simStateBroadcastReceiver,
          filter,
          ContextCompat.RECEIVER_EXPORTED,
        )
        broadcastReceiverRegistered = true
      } catch (_: Throwable) {}
    }
  }

  private fun registerSubscriptionsListenerOnMain() {
    if (subListenerRegistered || subscriptionManager == null || !hasPhoneStatePermission()) return
    try {
      val listener =
        subscriptionsListener
          ?: object : SubscriptionManager.OnSubscriptionsChangedListener() {
            override fun onSubscriptionsChanged() {
              refreshSims()
            }
          }.also { subscriptionsListener = it }

      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        subscriptionManager.addOnSubscriptionsChangedListener(
          ContextCompat.getMainExecutor(context),
          listener,
        )
      } else {
        @Suppress("DEPRECATION")
        subscriptionManager.addOnSubscriptionsChangedListener(listener)
      }
      subListenerRegistered = true
    } catch (_: SecurityException) {
      // Permission revoked dynamically
    } catch (_: Throwable) {
      // Ignore OEM/test subscription listener errors
    }
  }

  fun stopListening() {
    if (subListenerRegistered && subscriptionManager != null) {
      val listener = subscriptionsListener
      if (listener != null) {
        try {
          subscriptionManager.removeOnSubscriptionsChangedListener(listener)
        } catch (_: Throwable) {}
      }
      subscriptionsListener = null
      subListenerRegistered = false
    }
    if (broadcastReceiverRegistered) {
      try {
        context.unregisterReceiver(simStateBroadcastReceiver)
      } catch (_: Throwable) {}
      broadcastReceiverRegistered = false
    }
  }

  @SuppressLint("MissingPermission")
  fun refreshSims() {
    val hasHardware = hasTelephonyHardware()
    val hasPerm = hasPhoneStatePermission()
    val isEmulator = isEmulatorEnvironment()
    val airplaneMode = isAirplaneModeOn()
    val systemDefaultSmsSub = safeGetDefaultSmsSubscriptionId()

    if (!hasHardware) {
      _activeSims.value = emptyList()
      _environmentState.value =
        SimEnvironmentState(
          activeSims = emptyList(),
          hasTelephonyHardware = false,
          hasPhoneStatePermission = hasPerm,
          isEmulator = isEmulator,
          isAirplaneModeOn = airplaneMode,
          systemDefaultSmsSubId = systemDefaultSmsSub,
        )
      return
    }

    if (!hasPerm) {
      val simState = safeSimState(telephonyManager)
      val fallbackSims =
        if (simState == TelephonyManager.SIM_STATE_READY) {
          val carrier =
            telephonyManager?.simOperatorName?.takeIf { it.isNotBlank() }
              ?: telephonyManager?.networkOperatorName?.takeIf { it.isNotBlank() }
              ?: ""
          val mccMnc = telephonyManager?.simOperator.orEmpty()
          val country = telephonyManager?.simCountryIso.orEmpty()
          listOf(
            SimCardInfo(
              subscriptionId = systemDefaultSmsSub,
              slotIndex = 0,
              displayName = if (carrier.isNotBlank()) carrier else "Active SIM",
              carrierName = carrier,
              phoneNumber = "",
              mccMnc = mccMnc,
              countryIso = country,
              isDefaultSms = systemDefaultSmsSub > 0,
              isSimulatedEmulator = isEmulator,
            )
          )
        } else {
          emptyList()
        }
      _activeSims.value = fallbackSims
      _environmentState.value =
        SimEnvironmentState(
          activeSims = fallbackSims,
          hasTelephonyHardware = true,
          hasPhoneStatePermission = false,
          isEmulator = isEmulator,
          isAirplaneModeOn = airplaneMode,
          systemDefaultSmsSubId = systemDefaultSmsSub,
        )
      return
    }

    val rawInfos: List<SubscriptionInfo> =
      try {
        subscriptionManager?.activeSubscriptionInfoList.orEmpty()
      } catch (_: SecurityException) {
        emptyList()
      } catch (_: Throwable) {
        emptyList()
      }

    val resolvedList =
      rawInfos
        .filter { info -> isSubscriptionActiveAndReady(info) }
        .sortedBy { it.simSlotIndex }
        .map { info ->
          val subId = info.subscriptionId
          val slotIdx = info.simSlotIndex.coerceAtLeast(0)
          val subTm =
            try {
              telephonyManager?.createForSubscriptionId(subId)
            } catch (_: Throwable) {
              null
            }

          val number =
            if (hasPhoneNumbersPermission()) {
              if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                try {
                  subscriptionManager?.getPhoneNumber(subId).orEmpty()
                } catch (_: Throwable) {
                  ""
                }
              } else {
                @Suppress("DEPRECATION")
                info.number.orEmpty()
              }
            } else {
              ""
            }

          val mccMnc =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
              listOfNotNull(info.mccString, info.mncString).joinToString("")
                .ifBlank { subTm?.simOperator.orEmpty() }
            } else {
              subTm?.simOperator.orEmpty()
            }

          val carrier =
            info.carrierName?.toString().orEmpty()
              .ifBlank { subTm?.simOperatorName.orEmpty() }
              .ifBlank { subTm?.networkOperatorName.orEmpty() }

          val display =
            info.displayName?.toString().orEmpty()
              .ifBlank { carrier }
              .ifBlank { "SIM ${slotIdx + 1}" }

          SimCardInfo(
            subscriptionId = subId,
            slotIndex = slotIdx,
            displayName = display,
            carrierName = carrier,
            phoneNumber = number,
            mccMnc = mccMnc,
            countryIso = info.countryIso.orEmpty(),
            isEmbedded = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && info.isEmbedded,
            isDefaultSms = subId == systemDefaultSmsSub,
            isSimulatedEmulator = isEmulator,
          )
        }

    _activeSims.value = resolvedList
    _environmentState.value =
      SimEnvironmentState(
        activeSims = resolvedList,
        hasTelephonyHardware = true,
        hasPhoneStatePermission = true,
        isEmulator = isEmulator,
        isAirplaneModeOn = airplaneMode,
        systemDefaultSmsSubId = systemDefaultSmsSub,
      )
  }

  private fun isSubscriptionActiveAndReady(info: SubscriptionInfo): Boolean {
    if (info.subscriptionId <= 0 || info.simSlotIndex < 0) return false
    val subTm =
      try {
        telephonyManager?.createForSubscriptionId(info.subscriptionId)
      } catch (_: Throwable) {
        null
      }
    val state =
      when {
        subTm != null -> safeSimState(subTm)
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O -> safeSlotSimState(info.simSlotIndex)
        else -> safeSimState(telephonyManager)
      }
    return when (state) {
      TelephonyManager.SIM_STATE_ABSENT,
      TelephonyManager.SIM_STATE_PIN_REQUIRED,
      TelephonyManager.SIM_STATE_PUK_REQUIRED,
      TelephonyManager.SIM_STATE_NETWORK_LOCKED,
      TelephonyManager.SIM_STATE_PERM_DISABLED,
      TelephonyManager.SIM_STATE_CARD_IO_ERROR,
      TelephonyManager.SIM_STATE_CARD_RESTRICTED -> false
      else -> true // READY or UNKNOWN (test/vendor shadow) when activeSubscriptionInfoList returned it
    }
  }

  fun resolveSendingSubscription(preferredSubId: Int): SimResolutionResult {
    refreshSims()
    val env = _environmentState.value
    if (!env.hasTelephonyHardware) {
      return SimResolutionResult.Unavailable(
        "This device does not have cellular SMS telephony hardware."
      )
    }
    if (env.isAirplaneModeOn) {
      return SimResolutionResult.Unavailable(
        "Airplane Mode is active. Disable Airplane Mode to send SMS."
      )
    }

    val sims = env.activeSims
    if (sims.isEmpty()) {
      val state = safeSimState(telephonyManager)
      if (!env.hasPhoneStatePermission && state == TelephonyManager.SIM_STATE_UNKNOWN) {
        val sysDefault = env.systemDefaultSmsSubId
        return if (sysDefault > 0) {
          SimResolutionResult.Ready(
            subscriptionId = sysDefault,
            sim = null,
            isEmulatorSimulated = env.isEmulator,
          )
        } else {
          SimResolutionResult.Unavailable(
            "SIM detection requires Phone State permission or an active default SMS SIM."
          )
        }
      }
      val reason =
        when (state) {
          TelephonyManager.SIM_STATE_PIN_REQUIRED -> "SIM card is locked (PIN required)."
          TelephonyManager.SIM_STATE_PUK_REQUIRED -> "SIM card is PUK locked."
          TelephonyManager.SIM_STATE_NETWORK_LOCKED -> "SIM card is network locked."
          TelephonyManager.SIM_STATE_PERM_DISABLED -> "SIM card is permanently disabled."
          else -> "No active SIM card detected. Insert or enable a SIM card to send SMS."
        }
      return SimResolutionResult.Unavailable(reason)
    }

    // Explicit user choice (> 0): verify that specific subscription is still active & ready
    if (preferredSubId > 0) {
      val chosen = sims.firstOrNull { it.subscriptionId == preferredSubId }
      return if (chosen != null) {
        SimResolutionResult.Ready(
          subscriptionId = chosen.subscriptionId,
          sim = chosen,
          isEmulatorSimulated = env.isEmulator,
        )
      } else {
        SimResolutionResult.Unavailable(
          "Selected SIM is inactive or was removed. Please select an active SIM."
        )
      }
    }

    // System Default mode (preferredSubId <= 0): respect Android's default SMS subscription
    val systemDefault = env.systemDefaultSmsSubId
    if (systemDefault > 0) {
      val matchedDefault = sims.firstOrNull { it.subscriptionId == systemDefault }
      if (matchedDefault != null) {
        return SimResolutionResult.Ready(
          subscriptionId = matchedDefault.subscriptionId,
          sim = matchedDefault,
          isEmulatorSimulated = env.isEmulator,
        )
      }
    }

    // Only one active SIM on device: safe & unambiguous
    if (sims.size == 1) {
      val onlySim = sims.first()
      return SimResolutionResult.Ready(
        subscriptionId = onlySim.subscriptionId,
        sim = onlySim,
        isEmulatorSimulated = env.isEmulator,
      )
    }

    // Dual-SIM with OS set to "Ask every time" (INVALID_SUBSCRIPTION_ID) and no explicit app override
    return SimResolutionResult.Unavailable(
      "Multiple active SIMs detected and system default SMS SIM is not set. Please select SIM 1 or SIM 2 before sending."
    )
  }

  fun resolveEffectiveSubscriptionId(preferredSubId: Int): Int? {
    return when (val res = resolveSendingSubscription(preferredSubId)) {
      is SimResolutionResult.Ready -> res.subscriptionId
      is SimResolutionResult.Unavailable -> null
    }
  }

  private fun safeGetDefaultSmsSubscriptionId(): Int =
    try {
      SubscriptionManager.getDefaultSmsSubscriptionId()
    } catch (_: Throwable) {
      SubscriptionManager.INVALID_SUBSCRIPTION_ID
    }

  private fun safeSimState(tm: TelephonyManager?): Int =
    try {
      tm?.simState ?: TelephonyManager.SIM_STATE_ABSENT
    } catch (_: Throwable) {
      TelephonyManager.SIM_STATE_ABSENT
    }

  private fun safeSlotSimState(slotIndex: Int): Int =
    try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        telephonyManager?.getSimState(slotIndex) ?: TelephonyManager.SIM_STATE_ABSENT
      } else {
        safeSimState(telephonyManager)
      }
    } catch (_: Throwable) {
      TelephonyManager.SIM_STATE_ABSENT
    }

  companion object {
    fun detectEmulator(): Boolean {
      val fingerprint = Build.FINGERPRINT.orEmpty().lowercase()
      val model = Build.MODEL.orEmpty().lowercase()
      val hardware = Build.HARDWARE.orEmpty().lowercase()
      val brand = Build.BRAND.orEmpty().lowercase()
      val device = Build.DEVICE.orEmpty().lowercase()
      val product = Build.PRODUCT.orEmpty().lowercase()
      val manufacturer = Build.MANUFACTURER.orEmpty().lowercase()
      return fingerprint.startsWith("generic") ||
        fingerprint.startsWith("unknown") ||
        fingerprint.contains("emulator") ||
        model.contains("google_sdk") ||
        model.contains("emulator") ||
        model.contains("android sdk built for") ||
        model.contains("sdk_gphone") ||
        hardware.contains("goldfish") ||
        hardware.contains("ranchu") ||
        hardware.contains("vbox86") ||
        manufacturer.contains("genymotion") ||
        (brand.startsWith("generic") && device.startsWith("generic")) ||
        product.contains("sdk_gphone") ||
        product.contains("emulator") ||
        product.contains("vbox86p")
    }
  }
}
