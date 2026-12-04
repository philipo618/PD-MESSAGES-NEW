package com.example.update

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import java.util.Locale

sealed class ApkVerificationResult {
  data class Verified(val sha256: String, val versionName: String, val versionCode: Long) : ApkVerificationResult()
  data class Failed(val reason: String) : ApkVerificationResult()
}

interface ApkVerifierDelegate {
  fun verify(
    context: Context,
    apkFile: File,
    expectedSha256: String?,
    installedVersionCode: Long = 0L,
    requireSha256: Boolean = false,
    expectedSigningCertSha256: String? = DefaultApkVerifier.EXPECTED_RELEASE_CERT_SHA256,
  ): ApkVerificationResult
}

interface PackageArchiveInspector {
  fun getArchiveInfo(context: Context, apkFile: File, flags: Int): PackageInfo?
  fun getInstalledInfo(context: Context, flags: Int): PackageInfo?
}

object DefaultPackageArchiveInspector : PackageArchiveInspector {
  override fun getArchiveInfo(context: Context, apkFile: File, flags: Int): PackageInfo? {
    val pm = context.packageManager
    val primary =
      try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
          @Suppress("DEPRECATION")
          pm.getPackageArchiveInfo(apkFile.absolutePath, flags)
        }
      } catch (_: Throwable) {
        null
      }
    if (primary != null) return primary
    // Defensive fallback on OEM ROMs if combined flags fail
    @Suppress("DEPRECATION")
    val legacyFlags = PackageManager.GET_SIGNATURES
    if (flags == legacyFlags) return null
    return try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.PackageInfoFlags.of(legacyFlags.toLong()))
      } else {
        @Suppress("DEPRECATION")
        pm.getPackageArchiveInfo(apkFile.absolutePath, legacyFlags)
      }
    } catch (_: Throwable) {
      null
    }
  }

  override fun getInstalledInfo(context: Context, flags: Int): PackageInfo? {
    val pm = context.packageManager
    return runCatching {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
      } else {
        @Suppress("DEPRECATION")
        pm.getPackageInfo(context.packageName, flags)
      }
    }.getOrNull()
  }
}

object DefaultApkVerifier : ApkVerifierDelegate {

  const val EXPECTED_RELEASE_CERT_SHA256 =
    "46d860559ab62abb762432351d7eab6605a4fcff6bffeb4fee153f35d6b7629c"

  fun normalizeFingerprint(raw: String): String =
    raw.trim()
      .removePrefix("sha256:")
      .removePrefix("SHA256:")
      .removePrefix("SHA-256:")
      .replace(":", "")
      .replace(" ", "")
      .lowercase(Locale.ROOT)

  override fun verify(
    context: Context,
    apkFile: File,
    expectedSha256: String?,
    installedVersionCode: Long,
    requireSha256: Boolean,
    expectedSigningCertSha256: String?,
  ): ApkVerificationResult =
    verifyWithInspector(
      context = context,
      apkFile = apkFile,
      expectedSha256 = expectedSha256,
      installedVersionCode = installedVersionCode,
      requireSha256 = requireSha256,
      expectedSigningCertSha256 = expectedSigningCertSha256,
      inspector = DefaultPackageArchiveInspector,
      verifySignatureBlock = true,
    )

  internal fun verifyWithInspector(
    context: Context,
    apkFile: File,
    expectedSha256: String?,
    installedVersionCode: Long,
    requireSha256: Boolean,
    expectedSigningCertSha256: String?,
    inspector: PackageArchiveInspector,
    verifySignatureBlock: Boolean = false,
  ): ApkVerificationResult {
    if (!apkFile.exists() || apkFile.length() < 1024L) {
      return ApkVerificationResult.Failed("Downloaded APK is missing or incomplete.")
    }

    // 1. Verify ZIP/APK header magic bytes ('PK\x03\x04')
    val magicOk =
      runCatching {
        FileInputStream(apkFile).use { fis ->
          val head = ByteArray(4)
          fis.read(head) == 4 &&
            head[0] == 0x50.toByte() &&
            head[1] == 0x4B.toByte() &&
            head[2] == 0x03.toByte() &&
            head[3] == 0x04.toByte()
        }
      }.getOrDefault(false)
    if (!magicOk) {
      return ApkVerificationResult.Failed("Downloaded file is not a valid Android APK package.")
    }

    // 2. Streaming SHA-256 verification
    val actualSha256 = computeSha256(apkFile)
    val normalizedExpectedSha = expectedSha256?.let(::normalizeFingerprint)?.takeIf { it.length == 64 }
    if (requireSha256 && normalizedExpectedSha == null) {
      return ApkVerificationResult.Failed("Release SHA-256 checksum metadata is missing or invalid. Download discarded.")
    }
    if (normalizedExpectedSha != null && !actualSha256.equals(normalizedExpectedSha, ignoreCase = true)) {
      return ApkVerificationResult.Failed("Security checksum mismatch (SHA-256 verification failed). Download discarded.")
    }

    // 3. Direct cryptographic APK Signature Scheme v2/v3 (and v1 fallback) verification
    var cryptoActiveCerts = emptySet<String>()
    var cryptoPastCerts = emptySet<String>()
    if (verifySignatureBlock) {
      when (val cryptoResult = ApkSigningBlockVerifier.verify(apkFile)) {
        is ApkCryptoVerificationResult.Unsigned ->
          return ApkVerificationResult.Failed(cryptoResult.reason)
        is ApkCryptoVerificationResult.Failed ->
          return ApkVerificationResult.Failed(cryptoResult.reason)
        is ApkCryptoVerificationResult.Verified -> {
          cryptoActiveCerts = cryptoResult.signerCertSha256Digests
          cryptoPastCerts = cryptoResult.pastSignerCertSha256Digests
        }
      }
    }

    // 4. Parse archive package info & verify package ID and monotonic versionCode.
    // Always combine GET_SIGNING_CERTIFICATES with GET_SIGNATURES on API 28+ (Android 9/10 AOSP
    // getPackageArchiveInfo omits collectCertificates() when only GET_SIGNING_CERTIFICATES is passed).
    @Suppress("DEPRECATION")
    val flags =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES
      } else {
        PackageManager.GET_SIGNATURES
      }

    val archiveInfo =
      inspector.getArchiveInfo(context, apkFile, flags)
        ?: return ApkVerificationResult.Failed("Could not inspect downloaded APK package metadata.")

    if (archiveInfo.packageName != context.packageName) {
      return ApkVerificationResult.Failed(
        "Package ID mismatch (${archiveInfo.packageName} != ${context.packageName})."
      )
    }

    val archiveVersionCode =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) archiveInfo.longVersionCode
      else @Suppress("DEPRECATION") archiveInfo.versionCode.toLong()
    val archiveVersionName = archiveInfo.versionName ?: "Unknown"

    if (installedVersionCode > 0L && archiveVersionCode <= installedVersionCode) {
      return ApkVerificationResult.Failed(
        "Downloaded APK versionCode ($archiveVersionCode) is not newer than installed version ($installedVersionCode)."
      )
    }

    // 5. Combine OS-reported certificates with cryptographically verified v2/v3 block certificates
    val (osActiveCerts, osPastCerts) = extractSignatureAndHistoryDigests(archiveInfo)
    if (cryptoActiveCerts.isNotEmpty() && osActiveCerts.isNotEmpty() && osActiveCerts.none { it in cryptoActiveCerts }) {
      return ApkVerificationResult.Failed("APK signing certificate does not match verified package signature.")
    }

    val activeCerts = if (osActiveCerts.isNotEmpty()) osActiveCerts else cryptoActiveCerts
    if (activeCerts.isEmpty()) {
      return ApkVerificationResult.Failed("Downloaded APK is unsigned or has no readable signing certificate.")
    }
    val lineageCerts = activeCerts + osPastCerts + cryptoPastCerts

    val installedInfo = inspector.getInstalledInfo(context, flags)
    val installedCerts = installedInfo?.let(::extractSignatureDigests).orEmpty()
    if (installedCerts.isNotEmpty() && installedCerts.none { it in lineageCerts }) {
      return ApkVerificationResult.Failed(
        "APK signing certificate does not match the installed PD MESSAGES app."
      )
    }

    if (!expectedSigningCertSha256.isNullOrBlank()) {
      val normalizedExpectedCert = normalizeFingerprint(expectedSigningCertSha256)
      if (normalizedExpectedCert !in lineageCerts) {
        return ApkVerificationResult.Failed(
          "APK signing certificate does not match the authorized PD MESSAGES release certificate."
        )
      }
    }

    return ApkVerificationResult.Verified(
      sha256 = actualSha256,
      versionName = archiveVersionName,
      versionCode = archiveVersionCode,
    )
  }

  fun computeSha256(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val buf = ByteArray(16 * 1024)
    FileInputStream(file).use { fis ->
      while (true) {
        val read = fis.read(buf)
        if (read == -1) break
        digest.update(buf, 0, read)
      }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
  }

  private fun extractSignatureDigests(info: PackageInfo): Set<String> =
    extractSignatureAndHistoryDigests(info).first

  private fun extractSignatureAndHistoryDigests(info: PackageInfo): Pair<Set<String>, Set<String>> {
    val activeSigs = linkedSetOf<Signature>()
    val historySigs = linkedSetOf<Signature>()

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      val signingInfo = info.signingInfo
      if (signingInfo != null) {
        activeSigs += signingInfo.apkContentsSigners.orEmpty()
        historySigs += signingInfo.signingCertificateHistory.orEmpty()
      }
    }

    @Suppress("DEPRECATION")
    val legacySigs = info.signatures.orEmpty()
    if (activeSigs.isEmpty() && legacySigs.isNotEmpty()) {
      activeSigs += legacySigs
    }

    val md = MessageDigest.getInstance("SHA-256")
    fun digestSet(sigs: Collection<Signature>): Set<String> =
      sigs.map { sig ->
        md.reset()
        md.digest(sig.toByteArray()).joinToString("") { "%02x".format(it) }
      }.toSet()

    return digestSet(activeSigs) to digestSet(historySigs)
  }
}
