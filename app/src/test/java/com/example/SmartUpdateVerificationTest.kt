package com.example

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageInfo
import android.content.pm.ResolveInfo
import android.content.pm.Signature
import android.content.pm.SigningInfo
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.PreferencesRepository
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
import com.example.update.UpdateStatus
import com.example.update.VersionComparator
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetworkCapabilities

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SmartUpdateVerificationTest {

  private lateinit var context: Application
  private lateinit var tempDir: File

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    tempDir = File(context.cacheDir, "smart_update_tests_${System.nanoTime()}").apply { mkdirs() }
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    val caps = ShadowNetworkCapabilities.newInstance()
    shadowOf(caps).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    shadowOf(cm).setNetworkCapabilities(cm.activeNetwork, caps)
  }

  @After
  fun tearDown() {
    tempDir.deleteRecursively()
  }

  private fun createValidApkStubFile(name: String = "release.apk"): File {
    val file = File(tempDir, name)
    val bytes = ByteArray(2048) { 0x11 }
    bytes[0] = 0x50 // 'P'
    bytes[1] = 0x4B // 'K'
    bytes[2] = 0x03
    bytes[3] = 0x04
    file.writeBytes(bytes)
    return file
  }

  private fun buildSignedPackageInfo(
    packageName: String,
    versionCode: Long,
    versionName: String,
    certPayload: ByteArray?,
  ): PackageInfo {
    val info =
      PackageInfo().apply {
        this.packageName = packageName
        this.longVersionCode = versionCode
        this.versionName = versionName
      }
    if (certPayload != null) {
      val sig = Signature(certPayload)
      val sInfo = SigningInfo()
      shadowOf(sInfo).setSignatures(arrayOf(sig))
      shadowOf(sInfo).setPastSigningCertificates(arrayOf(sig))
      info.signingInfo = sInfo
    }
    return info
  }

  private fun sha256Hex(bytes: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

  private suspend fun waitUntil(timeoutMs: Long = 3_000L, predicate: () -> Boolean) {
    withTimeout(timeoutMs) {
      while (!predicate()) {
        delay(20L)
      }
    }
  }

  // -------------------------------------------------------------------------
  // 1. Version comparison & Release tag parsing
  // -------------------------------------------------------------------------

  @Test
  fun versionComparisonAndTagParsingHandleUpgradeEquivalentAndDowngradeCases() {
    assertEquals("1.1", VersionComparator.normalizeTagToVersion("v1.1"))
    assertEquals("1.1.0", VersionComparator.normalizeTagToVersion(" V1.1.0 "))
    assertEquals("0.0.0", VersionComparator.normalizeTagToVersion("   "))

    assertTrue(VersionComparator.isNewer("v1.1", "1.0"))
    assertTrue(VersionComparator.isNewer("1.1.0", "1.0"))
    assertTrue(VersionComparator.isNewer("1.1.1", "1.1"))
    assertFalse(VersionComparator.isNewer("1.1.0", "1.1"))
    assertFalse(VersionComparator.isNewer("1.0", "1.1"))
    assertFalse(VersionComparator.isNewer("1.1-beta1", "1.1"))
    assertTrue(VersionComparator.isNewer("1.1", "1.1-beta1"))
  }

  // -------------------------------------------------------------------------
  // 2. APK asset selection & invalid release filtering
  // -------------------------------------------------------------------------

  @Test
  fun releaseMapperIgnoresDebugUnsignedPrereleaseHttpAndNonApkAssets() {
    val debugOnlyRelease =
      GitHubReleaseDto(
        tagName = "v1.1",
        assets =
          listOf(
            GitHubReleaseAssetDto(
              name = "app-debug.apk",
              browserDownloadUrl = "https://github.com/philipo618/PD-MESSAGES-NEW/releases/download/v1.1/app-debug.apk",
              size = 10_000_000L,
            ),
            GitHubReleaseAssetDto(
              name = "app-unsigned.apk",
              browserDownloadUrl = "https://github.com/philipo618/PD-MESSAGES-NEW/releases/download/v1.1/app-unsigned.apk",
              size = 10_000_000L,
            ),
            GitHubReleaseAssetDto(
              name = "PD-MESSAGES-v1.1.zip",
              browserDownloadUrl = "https://github.com/philipo618/PD-MESSAGES-NEW/releases/download/v1.1/PD-MESSAGES-v1.1.zip",
              size = 10_000_000L,
            ),
          ),
      )
    assertNull("Debug/unsigned/zip only release must be ignored", ReleaseAssetMapper.mapRelease(debugOnlyRelease))

    val prereleaseDto =
      GitHubReleaseDto(
        tagName = "v1.2",
        prerelease = true,
        assets =
          listOf(
            GitHubReleaseAssetDto(
              name = "PD-MESSAGES-v1.2.apk",
              browserDownloadUrl = "https://github.com/philipo618/PD-MESSAGES-NEW/releases/download/v1.2/PD-MESSAGES-v1.2.apk",
              size = 12_000_000L,
            ),
          ),
      )
    assertNull("Prerelease must be ignored", ReleaseAssetMapper.mapRelease(prereleaseDto))

    val insecureHttpDto =
      GitHubReleaseDto(
        tagName = "v1.2",
        assets =
          listOf(
            GitHubReleaseAssetDto(
              name = "PD-MESSAGES-v1.2.apk",
              browserDownloadUrl = "http://github.com/philipo618/PD-MESSAGES-NEW/releases/download/v1.2/PD-MESSAGES-v1.2.apk",
              size = 12_000_000L,
            ),
          ),
      )
    assertNull("Non-HTTPS APK asset must be rejected", ReleaseAssetMapper.mapRelease(insecureHttpDto))
  }

  @Test
  fun releaseMapperSelectsReleaseApkExactSha256AssetAndDeclaredVersionCode() {
    val dto =
      GitHubReleaseDto(
        tagName = "v1.1",
        name = "PD MESSAGES v1.1",
        publishedAt = "2026-12-02T10:00:00Z",
        body =
          """
          - Improved SMS reliability
          versionCode: 2
          """.trimIndent(),
        assets =
          listOf(
            GitHubReleaseAssetDto(
              name = "PD-MESSAGES-debug.apk",
              browserDownloadUrl = "https://github.com/philipo618/PD-MESSAGES-NEW/releases/download/v1.1/PD-MESSAGES-debug.apk",
              size = 12_000_000L,
            ),
            GitHubReleaseAssetDto(
              name = "PD-MESSAGES-debug.apk.sha256",
              browserDownloadUrl = "https://github.com/philipo618/PD-MESSAGES-NEW/releases/download/v1.1/PD-MESSAGES-debug.apk.sha256",
              size = 90L,
            ),
            GitHubReleaseAssetDto(
              name = "PD-MESSAGES-v1.1.apk",
              browserDownloadUrl = "https://github.com/philipo618/PD-MESSAGES-NEW/releases/download/v1.1/PD-MESSAGES-v1.1.apk",
              size = 13_000_000L,
            ),
            GitHubReleaseAssetDto(
              name = "PD-MESSAGES-v1.1.apk.sha256",
              browserDownloadUrl = "https://github.com/philipo618/PD-MESSAGES-NEW/releases/download/v1.1/PD-MESSAGES-v1.1.apk.sha256",
              size = 90L,
            ),
          ),
      )

    val mapped = ReleaseAssetMapper.mapRelease(dto)
    assertNotNull(mapped)
    assertEquals("1.1", mapped!!.versionDisplay)
    assertEquals(2L, mapped.declaredVersionCode)
    assertEquals("PD-MESSAGES-v1.1.apk", mapped.apkAssetName)
    assertTrue(mapped.sha256AssetUrl!!.endsWith("PD-MESSAGES-v1.1.apk.sha256"))
  }

  // -------------------------------------------------------------------------
  // 3. DefaultApkVerifier security & compatibility checks
  // -------------------------------------------------------------------------

  @Test
  fun defaultApkVerifierRejectsCorruptChecksumWrongPackageUnsignedWrongCertAndDowngrade() {
    val certA = "pd-messages-trusted-cert".toByteArray()
    val certB = "untrusted-attacker-cert".toByteArray()
    val certASha = sha256Hex(certA)

    val apk = createValidApkStubFile("candidate.apk")
    val actualFileSha = DefaultApkVerifier.computeSha256(apk)
    val installedPkg = buildSignedPackageInfo(context.packageName, 2L, "1.1", certA)
    var nextArchivePkg: PackageInfo? = buildSignedPackageInfo(context.packageName, 3L, "1.2", certA)

    val inspector =
      object : com.example.update.PackageArchiveInspector {
        override fun getArchiveInfo(context: Context, apkFile: File, flags: Int): PackageInfo? = nextArchivePkg
        override fun getInstalledInfo(context: Context, flags: Int): PackageInfo? = installedPkg
      }

    // (a) Invalid checksum
    val badChecksum =
      DefaultApkVerifier.verifyWithInspector(
        context = context,
        apkFile = apk,
        expectedSha256 = "0".repeat(64),
        installedVersionCode = 2L,
        requireSha256 = true,
        expectedSigningCertSha256 = certASha,
        inspector = inspector,
      )
    assertTrue(badChecksum is ApkVerificationResult.Failed)

    // (b) Missing required checksum
    val missingChecksum =
      DefaultApkVerifier.verifyWithInspector(
        context = context,
        apkFile = apk,
        expectedSha256 = null,
        installedVersionCode = 2L,
        requireSha256 = true,
        expectedSigningCertSha256 = certASha,
        inspector = inspector,
      )
    assertTrue(missingChecksum is ApkVerificationResult.Failed)

    // (c) Wrong package ID
    nextArchivePkg = buildSignedPackageInfo("com.malicious.clone", 3L, "1.2", certA)
    val wrongPkg =
      DefaultApkVerifier.verifyWithInspector(
        context = context,
        apkFile = apk,
        expectedSha256 = actualFileSha,
        installedVersionCode = 2L,
        requireSha256 = true,
        expectedSigningCertSha256 = certASha,
        inspector = inspector,
      )
    assertTrue(wrongPkg is ApkVerificationResult.Failed)
    assertTrue((wrongPkg as ApkVerificationResult.Failed).reason.contains("Package ID mismatch"))

    // (d) Equal or lower versionCode
    nextArchivePkg = buildSignedPackageInfo(context.packageName, 2L, "1.1", certA)
    val sameVersion =
      DefaultApkVerifier.verifyWithInspector(
        context = context,
        apkFile = apk,
        expectedSha256 = actualFileSha,
        installedVersionCode = 2L,
        requireSha256 = true,
        expectedSigningCertSha256 = certASha,
        inspector = inspector,
      )
    assertTrue(sameVersion is ApkVerificationResult.Failed)
    assertTrue((sameVersion as ApkVerificationResult.Failed).reason.contains("versionCode"))

    // (e) Unsigned APK
    nextArchivePkg = buildSignedPackageInfo(context.packageName, 3L, "1.2", null)
    val unsigned =
      DefaultApkVerifier.verifyWithInspector(
        context = context,
        apkFile = apk,
        expectedSha256 = actualFileSha,
        installedVersionCode = 2L,
        requireSha256 = true,
        expectedSigningCertSha256 = certASha,
        inspector = inspector,
      )
    assertTrue(unsigned is ApkVerificationResult.Failed)
    assertTrue((unsigned as ApkVerificationResult.Failed).reason.contains("unsigned", ignoreCase = true))

    // (f) Mismatched signing certificate against pinned PD MESSAGES release fingerprint
    nextArchivePkg = buildSignedPackageInfo(context.packageName, 3L, "1.2", certB)
    val wrongCert =
      DefaultApkVerifier.verifyWithInspector(
        context = context,
        apkFile = apk,
        expectedSha256 = actualFileSha,
        installedVersionCode = 2L,
        requireSha256 = true,
        expectedSigningCertSha256 = DefaultApkVerifier.EXPECTED_RELEASE_CERT_SHA256,
        inspector = inspector,
      )
    assertTrue(wrongCert is ApkVerificationResult.Failed)
    assertTrue((wrongCert as ApkVerificationResult.Failed).reason.contains("certificate", ignoreCase = true))

    // (g) Valid APK + normalized colon/uppercase fingerprint passes
    nextArchivePkg = buildSignedPackageInfo(context.packageName, 3L, "1.2", certA)
    val formattedColonUpper = certASha.uppercase().chunked(2).joinToString(":")
    val valid =
      DefaultApkVerifier.verifyWithInspector(
        context = context,
        apkFile = apk,
        expectedSha256 = actualFileSha.uppercase(),
        installedVersionCode = 2L,
        requireSha256 = true,
        expectedSigningCertSha256 = formattedColonUpper,
        inspector = inspector,
      )
    assertTrue("Expected Verified but got $valid", valid is ApkVerificationResult.Verified)
    assertEquals(3L, (valid as ApkVerificationResult.Verified).versionCode)
  }

  // -------------------------------------------------------------------------
  // 4. UpdateManager orchestration, failure cleanup, and installer flow
  // -------------------------------------------------------------------------

  @Test
  fun updateManagerHandlesDiscoveryErrorsDownloadFailureAndVerificationRejectionSafely() = runBlocking {
    val prefsRepo = PreferencesRepository(context)
    val release =
      AvailableReleaseInfo(
        tagName = "v9.9",
        versionDisplay = "9.9",
        releaseTitle = "PD MESSAGES 9.9",
        publishedAtIso = "2026-12-02T00:00:00Z",
        formattedReleaseDate = "Dec 2, 2026",
        changelogBullets = listOf("Verified update"),
        apkAssetName = "PD-MESSAGES-v9.9.apk",
        apkDownloadUrl = "https://github.com/philipo618/PD-MESSAGES-NEW/releases/download/v9.9/PD-MESSAGES-v9.9.apk",
        apkSizeBytes = 2048L,
        expectedSha256 = "a".repeat(64),
        declaredVersionCode = 99L,
      )

    // (a) Network error on manual check surfaces UpdateStatus.Failed without pulse
    val errorManager =
      UpdateManager(
        context = context,
        preferencesRepository = prefsRepo,
        apiClient =
          object : ReleaseApiClient {
            override suspend fun fetchLatestRelease(installedVersion: String) =
              ReleaseFetchResult.Error("Timeout reaching GitHub API")
            override suspend fun fetchSha256Text(url: String): String? = null
            override suspend fun downloadApk(
              url: String,
              destFile: File,
              expectedSizeBytes: Long,
              isCancelled: () -> Boolean,
              onProgress: (Long, Long) -> Unit,
            ): Result<File> = Result.failure(IllegalStateException("unused"))
          },
      )
    errorManager.checkForUpdates(manual = true)
    waitUntil { errorManager.uiState.value.status is UpdateStatus.Failed }
    assertEquals(com.example.update.UpdatePhase.CHECK_FAILED, errorManager.uiState.value.phase)
    assertFalse(errorManager.uiState.value.showPulseIndicator)

    // (b) Verification failure deletes file & preserves Green Pulse indicator while blocking install
    val stubApk = createValidApkStubFile("verified_fail.apk")
    val badVerifierManager =
      UpdateManager(
        context = context,
        preferencesRepository = prefsRepo,
        apiClient =
          object : ReleaseApiClient {
            override suspend fun fetchLatestRelease(installedVersion: String) =
              ReleaseFetchResult.Found(release)
            override suspend fun fetchSha256Text(url: String): String? = null
            override suspend fun downloadApk(
              url: String,
              destFile: File,
              expectedSizeBytes: Long,
              isCancelled: () -> Boolean,
              onProgress: (Long, Long) -> Unit,
            ): Result<File> {
              stubApk.copyTo(destFile, overwrite = true)
              onProgress(destFile.length(), destFile.length())
              return Result.success(destFile)
            }
          },
        apkVerifier =
          object : ApkVerifierDelegate {
            override fun verify(
              context: Context,
              apkFile: File,
              expectedSha256: String?,
              installedVersionCode: Long,
              requireSha256: Boolean,
              expectedSigningCertSha256: String?,
            ) = ApkVerificationResult.Failed("Certificate mismatch")
          },
      )

    badVerifierManager.checkForUpdates(manual = true)
    waitUntil { badVerifierManager.uiState.value.status is UpdateStatus.Available }
    assertTrue(badVerifierManager.uiState.value.showPulseIndicator)

    badVerifierManager.startDownloadAndVerify()
    waitUntil { badVerifierManager.uiState.value.status is UpdateStatus.Failed }
    assertEquals(com.example.update.UpdatePhase.VERIFICATION_FAILED, badVerifierManager.uiState.value.phase)
    assertEquals(release, badVerifierManager.uiState.value.availableRelease)
    assertTrue(
      "Green Pulse availability badge must remain visible across verification failure",
      badVerifierManager.uiState.value.showPulseIndicator,
    )
    val expectedCacheApk = File(context.cacheDir, "updates/pd_messages_9.9.apk")
    assertFalse("Rejected APK must be deleted", expectedCacheApk.exists())
  }

  @Test
  fun updateManagerEqualOrLowerVersionCodeIsNotPresentedAsUpdate() = runBlocking {
    val prefsRepo = PreferencesRepository(context)
    val pm = shadowOf(context.packageManager)
    pm.installPackage(buildSignedPackageInfo(context.packageName, 2L, "1.1", "cert".toByteArray()))

    val sameCodeRelease =
      AvailableReleaseInfo(
        tagName = "v1.2",
        versionDisplay = "1.2",
        releaseTitle = "PD MESSAGES 1.2",
        publishedAtIso = "2026-12-02T00:00:00Z",
        formattedReleaseDate = "Dec 2, 2026",
        changelogBullets = listOf("Should be skipped"),
        apkAssetName = "PD-MESSAGES-v1.2.apk",
        apkDownloadUrl = "https://github.com/philipo618/PD-MESSAGES-NEW/releases/download/v1.2/PD-MESSAGES-v1.2.apk",
        apkSizeBytes = 2048L,
        declaredVersionCode = 2L,
      )

    val mgr =
      UpdateManager(
        context = context,
        preferencesRepository = prefsRepo,
        apiClient =
          object : ReleaseApiClient {
            override suspend fun fetchLatestRelease(installedVersion: String) =
              ReleaseFetchResult.Found(sameCodeRelease)
            override suspend fun fetchSha256Text(url: String): String? = null
            override suspend fun downloadApk(
              url: String,
              destFile: File,
              expectedSizeBytes: Long,
              isCancelled: () -> Boolean,
              onProgress: (Long, Long) -> Unit,
            ): Result<File> = Result.failure(IllegalStateException("unused"))
          },
      )
    mgr.checkForUpdates(manual = true)
    waitUntil { mgr.uiState.value.status is UpdateStatus.UpToDate }
    assertNull(mgr.uiState.value.availableRelease)
    assertFalse(mgr.uiState.value.showPulseIndicator)
  }

  @Test
  fun launchInstallChecksUnknownSourcesPermissionAndInstallerAvailability() {
    val prefsRepo = PreferencesRepository(context)
    val mgr = UpdateManager(context, prefsRepo)
    val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
    val apk = File(updatesDir, "pd_messages_1.2.apk")
    createValidApkStubFile("src.apk").copyTo(apk, overwrite = true)

    val pm = shadowOf(context.packageManager)

    // 1. Permission denied -> opens ACTION_MANAGE_UNKNOWN_APP_SOURCES and returns false
    pm.setCanRequestPackageInstalls(false)
    val permResult = mgr.launchInstall(context, apk)
    assertTrue(permResult.isSuccess)
    assertFalse(permResult.getOrThrow())
    val permIntent = shadowOf(context).nextStartedActivity
    assertNotNull(permIntent)
    assertEquals(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, permIntent.action)

    // 2. Permission granted but no installer activity -> returns failure gracefully
    pm.setCanRequestPackageInstalls(true)
    val noInstallerResult = mgr.launchInstall(context, apk)
    assertTrue(noInstallerResult.isFailure)

    // 3. Permission granted + installer registered -> launches ACTION_VIEW with FileProvider grant
    val installerResolve =
      ResolveInfo().apply {
        activityInfo =
          ActivityInfo().apply {
            packageName = "com.android.packageinstaller"
            name = "com.android.packageinstaller.InstallStart"
          }
      }
    val probeIntent =
      Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(
          android.net.Uri.parse("content://${context.packageName}.fileprovider/updates_cache/pd_messages_1.2.apk"),
          "application/vnd.android.package-archive",
        )
      }
    pm.addResolveInfoForIntent(probeIntent, installerResolve)

    val launchResult = mgr.launchInstall(context, apk)
    assertTrue(launchResult.isSuccess)
    assertTrue(launchResult.getOrThrow())
    val started = shadowOf(context).nextStartedActivity
    assertNotNull(started)
    assertEquals(Intent.ACTION_VIEW, started.action)
    assertEquals("application/vnd.android.package-archive", started.type)
    assertTrue((started.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)
  }
}
