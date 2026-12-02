package com.example.security

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

object AppLockManager {

  private const val PBKDF2_ITERATIONS = 15_000
  private const val KEY_LENGTH_BITS = 256
  private const val SALT_BYTES = 16

  data class PinHashResult(val hashBase64: String, val saltBase64: String)

  fun hashPin(pin: String): PinHashResult {
    val salt = ByteArray(SALT_BYTES)
    SecureRandom().nextBytes(salt)
    val hash = deriveKey(pin.toCharArray(), salt)
    return PinHashResult(
      hashBase64 = hash.toHexString(),
      saltBase64 = salt.toHexString(),
    )
  }

  fun verifyPin(pin: String, storedHashBase64: String, storedSaltBase64: String): Boolean {
    if (pin.isBlank() || storedHashBase64.isBlank() || storedSaltBase64.isBlank()) return false
    return try {
      val salt = storedSaltBase64.hexToByteArray()
      val expectedHash = storedHashBase64.hexToByteArray()
      val candidateHash = deriveKey(pin.toCharArray(), salt)
      MessageDigest.isEqual(expectedHash, candidateHash)
    } catch (_: Throwable) {
      false
    }
  }

  private fun ByteArray.toHexString(): String =
    joinToString(separator = "") { "%02x".format(it) }

  private fun String.hexToByteArray(): ByteArray {
    require(length % 2 == 0)
    return chunked(2).map { it.toInt(16).toByte() }.toByteArray()
  }

  private fun deriveKey(chars: CharArray, salt: ByteArray): ByteArray {
    val spec = PBEKeySpec(chars, salt, PBKDF2_ITERATIONS, KEY_LENGTH_BITS)
    return try {
      val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
      factory.generateSecret(spec).encoded
    } finally {
      spec.clearPassword()
    }
  }

  fun canAuthenticateWithBiometricOrCredential(context: Context): Boolean {
    val manager = BiometricManager.from(context)
    val authenticators =
      BiometricManager.Authenticators.BIOMETRIC_STRONG or
        BiometricManager.Authenticators.BIOMETRIC_WEAK or
        BiometricManager.Authenticators.DEVICE_CREDENTIAL
    return manager.canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS
  }

  fun showBiometricPrompt(
    activity: FragmentActivity,
    title: String = "Unlock PD MESSAGES",
    subtitle: String = "Verify your identity to access your messages",
    onSuccess: () -> Unit,
    onError: (String) -> Unit,
  ) {
    val executor = ContextCompat.getMainExecutor(activity)
    val prompt =
      BiometricPrompt(
        activity,
        executor,
        object : BiometricPrompt.AuthenticationCallback() {
          override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
            super.onAuthenticationSucceeded(result)
            onSuccess()
          }

          override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
            super.onAuthenticationError(errorCode, errString)
            if (
              errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON &&
                errorCode != BiometricPrompt.ERROR_CANCELED
            ) {
              onError(errString.toString())
            }
          }
        },
      )

    val authenticators =
      BiometricManager.Authenticators.BIOMETRIC_STRONG or
        BiometricManager.Authenticators.BIOMETRIC_WEAK or
        BiometricManager.Authenticators.DEVICE_CREDENTIAL

    val info =
      BiometricPrompt.PromptInfo.Builder()
        .setTitle(title)
        .setSubtitle(subtitle)
        .setAllowedAuthenticators(authenticators)
        .build()

    prompt.authenticate(info)
  }
}
