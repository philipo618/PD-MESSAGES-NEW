package com.example.update

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

sealed class ApkVerificationResult {
  data class Verified(val sha256: String, val versionName: String, val versionCode: Long) : ApkVerificationResult()
  data class Failed(val reason: String) : ApkVerificationResult()
}

interface ApkVerifierDelegate {
  fun verify(context: Context, apkFile: File, expectedSha256: String?): ApkVerificationResult
}

object DefaultApkVerifier : ApkVerifierDelegate {

  override fun verify(context: Context, apkFile: File, expectedSha256: String?): ApkVerificationResult {
    if (!apkFile.exists() || apkFile.length() < 1024L) {
      return ApkVerificationResult.Failed("Downloaded APK is missing or incomplete.")
    }

    // 1. Verify ZIP/APK header magic bytes ('PK\x03\x04')
    val magicOk =
      runCatching {
        FileInputStream(apkFile).use { fis ->
          val head = ByteArray(4)
          fis.read(head) == 4 && head[0] == 0x50.toByte() && head[1] == 0x4B.toByte()
        }
      }.getOrDefault(false)
    if (!magicOk) {
      return ApkVerificationResult.Failed("Downloaded file is not a valid Android APK package.")
    }

    // 2. Streaming SHA-256 verification when checksum metadata is present
    val actualSha256 = computeSha256(apkFile)
    if (!expectedSha256.isNullOrBlank() && !actualSha256.equals(expectedSha256.trim(), ignoreCase = true)) {
      return ApkVerificationResult.Failed("Security checksum mismatch (SHA-256 verification failed). Download discarded.")
    }

    // 3. Parse archive package info & verify package ID and signing certificate match installed app
    val pm = context.packageManager
    val flags =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES
      else @Suppress("DEPRECATION") PackageManager.GET_SIGNATURES

    val archiveInfo =
      try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
          @Suppress("DEPRECATION")
          pm.getPackageArchiveInfo(apkFile.absolutePath, flags)
        }
      } catch (_: Throwable) {
        null
      } ?: return ApkVerificationResult.Failed("Could not inspect downloaded APK package metadata.")

    if (archiveInfo.packageName != context.packageName) {
      return ApkVerificationResult.Failed(
        "Package ID mismatch (${archiveInfo.packageName} != ${context.packageName})."
      )
    }

    val installedInfo =
      runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
          @Suppress("DEPRECATION")
          pm.getPackageInfo(context.packageName, flags)
        }
      }.getOrNull()

    val installedCerts = installedInfo?.let(::extractSignatureDigests).orEmpty()
    val archiveCerts = extractSignatureDigests(archiveInfo)
    if (installedCerts.isNotEmpty() && archiveCerts.isNotEmpty()) {
      val sharesSigner = installedCerts.any { it in archiveCerts }
      if (!sharesSigner) {
        return ApkVerificationResult.Failed(
          "APK signing certificate does not match the installed PD MESSAGES app."
        )
      }
    }

    val archiveVersionCode =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) archiveInfo.longVersionCode
      else @Suppress("DEPRECATION") archiveInfo.versionCode.toLong()
    val archiveVersionName = archiveInfo.versionName ?: "Unknown"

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

  private fun extractSignatureDigests(info: PackageInfo): Set<String> {
    val sigs: Array<out Signature> =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val signingInfo = info.signingInfo ?: return emptySet()
        (if (signingInfo.hasMultipleSigners()) signingInfo.apkContentsSigners
        else signingInfo.signingCertificateHistory).orEmpty()
      } else {
        @Suppress("DEPRECATION")
        info.signatures.orEmpty()
      }
    val md = MessageDigest.getInstance("SHA-256")
    return sigs.map { sig ->
      md.reset()
      md.digest(sig.toByteArray()).joinToString("") { "%02x".format(it) }
    }.toSet()
  }
}
