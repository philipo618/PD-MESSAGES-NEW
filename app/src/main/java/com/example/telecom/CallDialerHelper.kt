package com.example.telecom

import android.Manifest
import android.annotation.SuppressLint
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telephony.PhoneNumberUtils
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.example.domain.Categorizer
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

sealed interface CallDispatchResult {
  data class PlacedViaTelecom(val formattedNumber: String) : CallDispatchResult

  data class OpenedDialerFallback(val formattedNumber: String, val reason: String) : CallDispatchResult

  data class NeedsCallPermission(val formattedNumber: String) : CallDispatchResult

  data class Failed(val reason: String) : CallDispatchResult
}

object CallDialerHelper {

  private const val CALL_DEBOUNCE_WINDOW_MS = 1800L
  private val debounceLock = Any()

  @Volatile private var lastDialedKey: String = ""
  @Volatile private var lastDialedTimestampMs: Long = 0L

  internal fun resetDebounceForTest() {
    synchronized(debounceLock) {
      lastDialedKey = ""
      lastDialedTimestampMs = 0L
    }
  }

  fun isDefaultDialer(context: Context): Boolean {
    return try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val roleManager = context.getSystemService(RoleManager::class.java)
        roleManager?.isRoleHeld(RoleManager.ROLE_DIALER) == true
      } else {
        val telecom = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
        telecom?.defaultDialerPackage == context.packageName
      }
    } catch (_: Throwable) {
      false
    }
  }

  fun createRequestDialerRoleIntent(context: Context): Intent? {
    return try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val roleManager = context.getSystemService(RoleManager::class.java) ?: return null
        if (roleManager.isRoleAvailable(RoleManager.ROLE_DIALER)) {
          roleManager.createRequestRoleIntent(RoleManager.ROLE_DIALER)
        } else {
          null
        }
      } else {
        Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER).apply {
          putExtra(TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, context.packageName)
        }
      }
    } catch (_: Throwable) {
      null
    }
  }

  fun hasCallPhonePermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) ==
      PackageManager.PERMISSION_GRANTED

  fun hasReadCallLogPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG) ==
      PackageManager.PERMISSION_GRANTED

  fun hasWriteCallLogPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALL_LOG) ==
      PackageManager.PERMISSION_GRANTED

  fun hasReadContactsPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
      PackageManager.PERMISSION_GRANTED

  fun hasWriteContactsPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CONTACTS) ==
      PackageManager.PERMISSION_GRANTED

  fun hasAnswerPhoneCallsPermission(context: Context): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      ContextCompat.checkSelfPermission(context, Manifest.permission.ANSWER_PHONE_CALLS) ==
        PackageManager.PERMISSION_GRANTED
    } else {
      true
    }

  fun hasTelephonyHardware(context: Context): Boolean =
    runCatching {
      context.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)
    }.getOrDefault(false)

  fun isAirplaneModeOn(context: Context): Boolean =
    runCatching {
      Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) != 0
    }.getOrDefault(false)

  fun sanitizeDialNumber(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return ""
    val sb = StringBuilder()
    trimmed.forEachIndexed { idx, ch ->
      if (ch.isDigit() || (ch == '+' && idx == 0) || ch == '*' || ch == '#') {
        sb.append(ch)
      }
    }
    return sb.toString()
  }

  fun isEmergencyNumber(context: Context, rawNumber: String): Boolean {
    val clean = sanitizeDialNumber(rawNumber)
    if (clean.isBlank()) return false
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      val telephony = context.getSystemService(TelephonyManager::class.java)
      val platformResult =
        runCatching { telephony?.isEmergencyNumber(clean) == true }.getOrDefault(false)
      if (platformResult) return true
    }
    @Suppress("DEPRECATION")
    return runCatching { PhoneNumberUtils.isEmergencyNumber(clean) }.getOrDefault(false)
  }

  fun isDialableNumber(context: Context, rawNumber: String): Boolean {
    val clean = sanitizeDialNumber(rawNumber)
    if (clean.isBlank()) return false
    if (isEmergencyNumber(context, clean)) return true
    val digits = clean.count { it.isDigit() }
    val isMmiOrUssd = (clean.contains('*') || clean.contains('#')) && digits >= 1
    return isMmiOrUssd || Categorizer.isValidRecipient(clean)
  }

  fun formatDisplayNumber(
    context: Context,
    rawNumber: String,
    preferredCountryIso: String? = null,
  ): String {
    val trimmed = rawNumber.trim()
    if (trimmed.isEmpty()) return ""
    if (trimmed.contains('*') || trimmed.contains('#')) return trimmed
    val telephony = context.getSystemService(TelephonyManager::class.java)
    val countryIso =
      preferredCountryIso?.trim()?.takeIf { it.length == 2 }?.uppercase(Locale.US)
        ?: telephony?.networkCountryIso?.trim()?.takeIf { it.length == 2 }?.uppercase(Locale.US)
        ?: telephony?.simCountryIso?.trim()?.takeIf { it.length == 2 }?.uppercase(Locale.US)
        ?: Locale.getDefault().country.takeIf { it.length == 2 }?.uppercase(Locale.US)
        ?: "US"
    val formatted = runCatching { PhoneNumberUtils.formatNumber(trimmed, countryIso) }.getOrNull()
    return formatted?.takeIf { it.isNotBlank() } ?: trimmed
  }

  @SuppressLint("MissingPermission")
  fun placeCall(
    context: Context,
    rawNumber: String,
    preferredSubId: Int = -1,
    allowPermissionPrompt: Boolean = true,
  ): CallDispatchResult {
    val cleanNumber = sanitizeDialNumber(rawNumber)
    if (!isDialableNumber(context, cleanNumber)) {
      return CallDispatchResult.Failed("Phone number is invalid or too short to dial.")
    }

    val isEmergency = isEmergencyNumber(context, cleanNumber)
    if (!isEmergency) {
      if (!hasTelephonyHardware(context)) {
        return CallDispatchResult.Failed("This device does not have cellular calling hardware.")
      }
      if (isAirplaneModeOn(context)) {
        return CallDispatchResult.Failed("Airplane Mode is active. Turn off Airplane Mode to place calls.")
      }
      val simError = checkSimReadinessFailure(context, preferredSubId)
      if (simError != null) {
        return CallDispatchResult.Failed(simError)
      }
    }

    val matchKey = Categorizer.matchKey(cleanNumber).ifBlank { cleanNumber }
    val activePrimary = CallController.uiState.value.primaryCall
    if (activePrimary != null &&
      !activePrimary.state.isTerminal &&
      (activePrimary.state == ManagedCallState.DIALING || activePrimary.state == ManagedCallState.CONNECTING) &&
      Categorizer.matchKey(activePrimary.phoneNumber) == matchKey
    ) {
      return CallDispatchResult.Failed("Already dialing ${formatDisplayNumber(context, cleanNumber)}.")
    }

    val now = System.currentTimeMillis()
    synchronized(debounceLock) {
      if (lastDialedKey == matchKey && (now - lastDialedTimestampMs) < CALL_DEBOUNCE_WINDOW_MS) {
        return CallDispatchResult.Failed("Call request already sent. Please wait a moment.")
      }
      lastDialedKey = matchKey
      lastDialedTimestampMs = now
    }

    if (!hasCallPhonePermission(context)) {
      if (isEmergency) {
        return openSystemDialFallback(
          context = context,
          cleanNumber = cleanNumber,
          reason = "Emergency number prepared in system dialer.",
        )
      }
      if (allowPermissionPrompt) {
        synchronized(debounceLock) {
          lastDialedKey = ""
          lastDialedTimestampMs = 0L
        }
        return CallDispatchResult.NeedsCallPermission(cleanNumber)
      }
      return openSystemDialFallback(
        context = context,
        cleanNumber = cleanNumber,
        reason = "Call permission is not granted. Opened dialer.",
      )
    }

    val uri = Uri.fromParts("tel", cleanNumber, null)
    val telecom = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
    if (telecom != null) {
      try {
        val extras = Bundle()
        val matchingAccount = findPhoneAccountForSubId(context, telecom, preferredSubId)
        if (matchingAccount != null) {
          extras.putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, matchingAccount)
        }
        telecom.placeCall(uri, extras)
        return CallDispatchResult.PlacedViaTelecom(cleanNumber)
      } catch (_: SecurityException) {
        // Fallback below
      } catch (_: Throwable) {
        // Fallback below
      }
    }

    return try {
      val callIntent =
        Intent(Intent.ACTION_CALL, uri).apply {
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
      context.startActivity(callIntent)
      CallDispatchResult.PlacedViaTelecom(cleanNumber)
    } catch (_: Throwable) {
      openSystemDialFallback(
        context = context,
        cleanNumber = cleanNumber,
        reason =
          if (isEmergency) "Emergency call handed off to system emergency dialer."
          else "Direct SIM call could not start automatically. Opened dialer.",
      )
    }
  }

  @SuppressLint("MissingPermission")
  private fun checkSimReadinessFailure(
    context: Context,
    preferredSubId: Int,
  ): String? {
    val telecom = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
    val telephony = context.getSystemService(TelephonyManager::class.java)
    val hasPhoneState =
      ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) ==
        PackageManager.PERMISSION_GRANTED

    if (hasPhoneState) {
      val subManager = context.getSystemService(SubscriptionManager::class.java)
      val activeSubs = runCatching { subManager?.activeSubscriptionInfoList.orEmpty() }.getOrDefault(emptyList())
      val accounts =
        if (hasCallPhonePermission(context)) {
          runCatching { telecom?.callCapablePhoneAccounts.orEmpty() }.getOrDefault(emptyList())
        } else {
          emptyList()
        }
      if (activeSubs.isEmpty() && accounts.isEmpty()) {
        val simState = runCatching { telephony?.simState ?: TelephonyManager.SIM_STATE_ABSENT }.getOrDefault(TelephonyManager.SIM_STATE_ABSENT)
        if (simState != TelephonyManager.SIM_STATE_READY) {
          return "No active SIM card detected. Insert or enable a SIM card to place calls."
        }
      }
      if (preferredSubId > 0 && activeSubs.isNotEmpty() && activeSubs.none { it.subscriptionId == preferredSubId }) {
        return "Selected SIM is no longer active. Choose another SIM to place this call."
      }
    } else {
      val simState = runCatching { telephony?.simState ?: TelephonyManager.SIM_STATE_UNKNOWN }.getOrDefault(TelephonyManager.SIM_STATE_UNKNOWN)
      if (simState == TelephonyManager.SIM_STATE_ABSENT) {
        return "No SIM card detected. Insert a SIM card to place calls."
      }
    }
    return null
  }

  fun openSystemDialFallback(
    context: Context,
    cleanNumber: String,
    reason: String,
  ): CallDispatchResult {
    return try {
      val telUri =
        if (cleanNumber.isBlank()) Uri.parse("tel:")
        else Uri.fromParts("tel", cleanNumber, null)
      val dialIntent =
        Intent(Intent.ACTION_DIAL, telUri).apply {
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
      val candidates = context.packageManager.queryIntentActivities(dialIntent, 0)
      val externalPkg =
        candidates
          .firstOrNull { it.activityInfo?.packageName != context.packageName }
          ?.activityInfo
          ?.packageName
      if (!externalPkg.isNullOrBlank()) {
        dialIntent.setPackage(externalPkg)
      } else if (isDefaultDialer(context) || candidates.none { it.activityInfo?.packageName != context.packageName }) {
        return CallDispatchResult.Failed("No external dialer app is available on this device.")
      }
      context.startActivity(dialIntent)
      CallDispatchResult.OpenedDialerFallback(cleanNumber, reason)
    } catch (e: Throwable) {
      CallDispatchResult.Failed(e.localizedMessage ?: "No phone app is available on this device.")
    }
  }

  @SuppressLint("MissingPermission")
  private fun findPhoneAccountForSubId(
    context: Context,
    telecom: TelecomManager,
    preferredSubId: Int,
  ): PhoneAccountHandle? {
    if (preferredSubId <= 0) return null
    if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) !=
      PackageManager.PERMISSION_GRANTED
    ) {
      return null
    }
    return try {
      val accounts = telecom.callCapablePhoneAccounts
      val telephony = context.getSystemService(TelephonyManager::class.java)
      val subManager = context.getSystemService(SubscriptionManager::class.java)
      val targetSub =
        runCatching { subManager?.activeSubscriptionInfoList.orEmpty() }
          .getOrDefault(emptyList())
          .firstOrNull { it.subscriptionId == preferredSubId }
      val targetIccId = targetSub?.iccId?.trim().orEmpty()

      accounts.firstOrNull { handle ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && telephony != null) {
          val byTm =
            runCatching {
              val tmForHandle = telephony.createForPhoneAccountHandle(handle)
              tmForHandle?.subscriptionId == preferredSubId
            }.getOrDefault(false)
          if (byTm) return@firstOrNull true
        }
        val handleId = handle.id.trim()
        handleId == preferredSubId.toString() ||
          handleId.contains(preferredSubId.toString()) ||
          (targetIccId.isNotEmpty() && handleId.contains(targetIccId, ignoreCase = true))
      }
    } catch (_: Throwable) {
      null
    }
  }

  @SuppressLint("MissingPermission")
  fun resolveCarrierLabel(
    context: Context,
    accountHandle: PhoneAccountHandle?,
  ): String {
    val telecom = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
    if (accountHandle != null && telecom != null) {
      val accountLabel =
        runCatching { telecom.getPhoneAccount(accountHandle)?.label?.toString()?.trim() }
          .getOrNull()
          ?.takeIf { !it.isNullOrBlank() }
      if (accountLabel != null) return accountLabel.uppercase()
    }

    if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) ==
      PackageManager.PERMISSION_GRANTED
    ) {
      val telephony = context.getSystemService(TelephonyManager::class.java)
      if (telephony != null) {
        if (accountHandle != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
          val scoped = runCatching { telephony.createForPhoneAccountHandle(accountHandle) }.getOrNull()
          val op = scoped?.networkOperatorName?.trim()?.takeIf { it.isNotEmpty() }
            ?: scoped?.simOperatorName?.trim()?.takeIf { it.isNotEmpty() }
          if (op != null) return op.uppercase()
        }
        val fallbackOp =
          telephony.networkOperatorName?.trim()?.takeIf { it.isNotEmpty() }
            ?: telephony.simOperatorName?.trim()?.takeIf { it.isNotEmpty() }
        if (fallbackOp != null) return fallbackOp.uppercase()
      }
      val subManager = context.getSystemService(SubscriptionManager::class.java)
      val activeSubName =
        runCatching { subManager?.activeSubscriptionInfoList?.firstOrNull()?.carrierName?.toString()?.trim() }
          .getOrNull()
          ?.takeIf { !it.isNullOrBlank() }
      if (activeSubName != null) return activeSubName.uppercase()
    }
    return "SIM NETWORK"
  }

  @SuppressLint("MissingPermission")
  fun resolveSignalBarsLevel(
    context: Context,
    accountHandle: PhoneAccountHandle?,
  ): Int {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return -1
    if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) !=
      PackageManager.PERMISSION_GRANTED
    ) {
      return -1
    }
    return try {
      val telephony = context.getSystemService(TelephonyManager::class.java) ?: return -1
      val scoped =
        if (accountHandle != null) {
          runCatching { telephony.createForPhoneAccountHandle(accountHandle) }.getOrNull() ?: telephony
        } else {
          telephony
        }
      val level = scoped.signalStrength?.level ?: -1
      if (level in 0..4) level else -1
    } catch (_: Throwable) {
      -1
    }
  }

  fun isCallBackgroundReadable(
    context: Context,
    pathOrUri: String?,
  ): Boolean {
    val clean = pathOrUri?.trim().orEmpty()
    if (clean.isEmpty()) return false
    return try {
      if (clean.startsWith("content://", ignoreCase = true) ||
        clean.startsWith("file://", ignoreCase = true)
      ) {
        val uri = Uri.parse(clean)
        context.contentResolver.openInputStream(uri)?.use { stream ->
          stream.read() != -1
        } == true
      } else {
        val file = File(clean)
        file.exists() && file.isFile && file.canRead() && file.length() > 0L
      }
    } catch (_: Throwable) {
      false
    }
  }

  fun saveCustomCallBackgroundSafUri(
    context: Context,
    sourceUri: Uri,
  ): String? {
    val persisted =
      runCatching {
        context.contentResolver.takePersistableUriPermission(
          sourceUri,
          Intent.FLAG_GRANT_READ_URI_PERMISSION,
        )
        true
      }.getOrDefault(false)

    val uriReadable =
      runCatching {
        context.contentResolver.openInputStream(sourceUri)?.use { it.read() != -1 } == true
      }.getOrDefault(false)

    if (persisted && uriReadable) {
      clearCustomCallBackgroundFiles(context)
      return sourceUri.toString()
    }
    return saveCustomCallBackgroundFromUri(context, sourceUri)
  }

  fun saveCustomCallBackgroundFromUri(
    context: Context,
    sourceUri: Uri,
  ): String? {
    return try {
      val dir = File(context.filesDir, "call_backgrounds").apply { mkdirs() }
      dir.listFiles()?.forEach { old -> old.delete() }
      val destFile = File(dir, "call_bg_${System.currentTimeMillis()}.jpg")
      context.contentResolver.openInputStream(sourceUri)?.use { input ->
        FileOutputStream(destFile).use { output ->
          input.copyTo(output)
        }
      } ?: return null
      if (destFile.length() > 0L) destFile.absolutePath else null
    } catch (_: Throwable) {
      null
    }
  }

  fun clearCustomCallBackgroundFiles(context: Context) {
    runCatching {
      File(context.filesDir, "call_backgrounds").listFiles()?.forEach { it.delete() }
    }
  }
}
