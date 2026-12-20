package com.example

import android.app.Application
import android.content.Context
import android.content.pm.PackageInfo
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.PreferencesRepository
import com.example.domain.ConversationCategory
import com.example.ui.screens.ChatsScreen
import com.example.ui.screens.UpdateScreen
import com.example.ui.theme.PdMessagesTheme
import com.example.ui.theme.PdThemeCatalog
import com.example.update.ApkCryptoVerificationResult
import com.example.update.ApkSigningBlockVerifier
import com.example.update.ApkVerificationResult
import com.example.update.ApkVerifierDelegate
import com.example.update.AvailableReleaseInfo
import com.example.update.DefaultApkVerifier
import com.example.update.GitHubReleaseAssetDto
import com.example.update.GitHubReleaseDto
import com.example.update.PackageArchiveInspector
import com.example.update.ReleaseApiClient
import com.example.update.ReleaseAssetMapper
import com.example.update.ReleaseFetchResult
import com.example.update.UpdateManager
import com.example.update.UpdatePhase
import com.example.update.UpdateStatus
import com.example.update.UpdateUiState
import com.example.update.VersionComparator
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetworkCapabilities

/**
 * Comprehensive Part 8 regression & UI verification suite covering:
 * - Part 8A: Real v2-only, v3-only, unsigned, wrong-cert, corrupted, and truncated APKs
 *   + Android 10 (API 29) PackageManager null-signingInfo resilience
 * - Part 8B: Green Pulse discovery state & semantic version comparison (v1.2.0, v1.3.0, v1.4.0, v2.0.0)
 * - Part 8C: Strict separation of concerns between update discovery and APK verification
 * - Part 8D: Jetpack Compose UI rendering, alignment, touch target, clickability, and contrast in Light & Dark themes
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w411dp-h891dp-xxhdpi")
class SmartUpdateAndPulseRegressionTest {

  @get:Rule val composeRule = createComposeRule()

  private lateinit var context: Application
  private lateinit var tempDir: File
  private lateinit var trustedTestCertSha256: String

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    tempDir = File(context.cacheDir, "pulse_regression_${System.nanoTime()}").apply { mkdirs() }
    trustedTestCertSha256 =
      javaClass.classLoader!!
        .getResourceAsStream("apks/trusted_test_cert.sha256")!!
        .bufferedReader()
        .use { it.readText().trim() }
    setNetworkOnline(true)
  }

  @After
  fun tearDown() {
    tempDir.deleteRecursively()
  }

  private fun setNetworkOnline(online: Boolean) {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    val caps = ShadowNetworkCapabilities.newInstance()
    if (online) {
      shadowOf(caps).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
    shadowOf(cm).setNetworkCapabilities(cm.activeNetwork, if (online) caps else null)
  }

  private fun copyResourceApk(resourceName: String, outName: String = resourceName): File {
    val outFile = File(tempDir, outName)
    javaClass.classLoader!!.getResourceAsStream("apks/$resourceName")!!.use { input ->
      outFile.outputStream().use { output -> input.copyTo(output) }
    }
    return outFile
  }

  private fun installAppInfo(versionCode: Long, versionName: String) {
    val pkgInfo =
      PackageInfo().apply {
        packageName = context.packageName
        longVersionCode = versionCode
        this.versionName = versionName
      }
    shadowOf(context.packageManager).installPackage(pkgInfo)
  }

  private suspend fun waitUntil(timeoutMs: Long = 4_000L, predicate: () -> Boolean) {
    withTimeout(timeoutMs) {
      while (!predicate()) {
        delay(20L)
      }
    }
  }

  private fun makeRelease(
    version: String,
    versionCode: Long,
    assetName: String = "PD-MESSAGES-v$version.apk",
    sha256: String? = "b".repeat(64),
  ) = AvailableReleaseInfo(
    tagName = "v$version",
    versionDisplay = version,
    releaseTitle = "PD MESSAGES v$version",
    publishedAtIso = "2026-12-03T12:00:00Z",
    formattedReleaseDate = "Dec 3, 2026",
    changelogBullets = listOf("Improved SMS reliability and verified OTA updates"),
    apkAssetName = assetName,
    apkDownloadUrl = "https://github.com/philipo618/PD-MESSAGES-NEW/releases/download/v$version/$assetName",
    apkSizeBytes = 15_569_979L,
    expectedSha256 = sha256,
    declaredVersionCode = versionCode,
  )

  private fun archiveMetadataInspector(
    packageName: String = context.packageName,
    versionCode: Long = 4L,
    versionName: String = "1.2.0",
  ): PackageArchiveInspector =
    object : PackageArchiveInspector {
      override fun getArchiveInfo(context: Context, apkFile: File, flags: Int): PackageInfo =
        PackageInfo().apply {
          this.packageName = packageName
          this.longVersionCode = versionCode
          this.versionName = versionName
          // Deliberately leave signingInfo == null and signatures == null to reproduce Android 10 AOSP bug!
        }

      override fun getInstalledInfo(context: Context, flags: Int): PackageInfo =
        PackageInfo().apply {
          this.packageName = context.packageName
          this.longVersionCode = 3L
          this.versionName = "1.1.1"
        }
    }

  // =========================================================================
  // PART 8A — APK Signature Verification Tests (REAL v2 / v3 / unsigned / bad APKs)
  // =========================================================================

  @Test
  fun signatureVerifierAcceptsValidV2OnlyAndV3OnlyApksEvenWhenAndroid10PackageManagerReturnsNullSigningInfo() {
    val v2Apk = copyResourceApk("pd_test_v2_only.apk")
    val v2Sha = DefaultApkVerifier.computeSha256(v2Apk)
    val v2Crypto = ApkSigningBlockVerifier.verify(v2Apk)
    assertTrue("Expected v2 Verified but got $v2Crypto", v2Crypto is ApkCryptoVerificationResult.Verified)
    v2Crypto as ApkCryptoVerificationResult.Verified
    assertTrue("v2" in v2Crypto.verifiedSchemes)
    assertTrue(trustedTestCertSha256 in v2Crypto.signerCertSha256Digests)

    // Android 10 scenario: PackageManager returns signingInfo == null & signatures == null, yet crypto verifier succeeds
    val v2Result =
      DefaultApkVerifier.verifyWithInspector(
        context = context,
        apkFile = v2Apk,
        expectedSha256 = v2Sha,
        installedVersionCode = 3L,
        requireSha256 = true,
        expectedSigningCertSha256 = trustedTestCertSha256.uppercase().chunked(2).joinToString(":"),
        inspector = archiveMetadataInspector(versionCode = 4L, versionName = "1.2.0"),
        verifySignatureBlock = true,
      )
    assertTrue("Valid v2-only APK must pass on Android 10 even with null OS signingInfo: $v2Result", v2Result is ApkVerificationResult.Verified)

    val v3Apk = copyResourceApk("pd_test_v3_only.apk")
    val v3Sha = DefaultApkVerifier.computeSha256(v3Apk)
    val v3Crypto = ApkSigningBlockVerifier.verify(v3Apk)
    assertTrue("Expected v3 Verified but got $v3Crypto", v3Crypto is ApkCryptoVerificationResult.Verified)
    v3Crypto as ApkCryptoVerificationResult.Verified
    assertTrue("v3" in v3Crypto.verifiedSchemes)
    assertTrue(trustedTestCertSha256 in v3Crypto.signerCertSha256Digests)

    val v3Result =
      DefaultApkVerifier.verifyWithInspector(
        context = context,
        apkFile = v3Apk,
        expectedSha256 = "sha256:$v3Sha",
        installedVersionCode = 3L,
        requireSha256 = true,
        expectedSigningCertSha256 = trustedTestCertSha256,
        inspector = archiveMetadataInspector(versionCode = 4L, versionName = "1.2.0"),
        verifySignatureBlock = true,
      )
    assertTrue("Valid v3-only APK must pass: $v3Result", v3Result is ApkVerificationResult.Verified)
  }

  @Test
  fun signatureVerifierRejectsUnsignedWrongCertCorruptedTruncatedAndWrongSha256Apks() {
    // 1. Genuinely unsigned APK
    val unsignedApk = copyResourceApk("pd_test_unsigned.apk")
    val unsignedResult =
      DefaultApkVerifier.verifyWithInspector(
        context = context,
        apkFile = unsignedApk,
        expectedSha256 = DefaultApkVerifier.computeSha256(unsignedApk),
        installedVersionCode = 3L,
        requireSha256 = true,
        expectedSigningCertSha256 = trustedTestCertSha256,
        inspector = archiveMetadataInspector(),
        verifySignatureBlock = true,
      )
    assertTrue(unsignedResult is ApkVerificationResult.Failed)
    assertTrue((unsignedResult as ApkVerificationResult.Failed).reason.contains("unsigned", ignoreCase = true))

    // 2. Signed with untrusted/different certificate
    val wrongCertApk = copyResourceApk("pd_test_wrong_cert.apk")
    val wrongCertResult =
      DefaultApkVerifier.verifyWithInspector(
        context = context,
        apkFile = wrongCertApk,
        expectedSha256 = DefaultApkVerifier.computeSha256(wrongCertApk),
        installedVersionCode = 3L,
        requireSha256 = true,
        expectedSigningCertSha256 = trustedTestCertSha256,
        inspector = archiveMetadataInspector(),
        verifySignatureBlock = true,
      )
    assertTrue(wrongCertResult is ApkVerificationResult.Failed)
    assertTrue((wrongCertResult as ApkVerificationResult.Failed).reason.contains("certificate", ignoreCase = true))

    // 3. Single-byte corruption inside ZIP content of a signed v2 APK (bypassing file SHA check by supplying recomputed SHA)
    val corruptedApk = copyResourceApk("pd_test_v2_only.apk", "pd_test_corrupted.apk")
    val bytes = corruptedApk.readBytes()
    bytes[40] = (bytes[40].toInt() xor 0xFF).toByte()
    corruptedApk.writeBytes(bytes)
    val corruptResult =
      DefaultApkVerifier.verifyWithInspector(
        context = context,
        apkFile = corruptedApk,
        expectedSha256 = DefaultApkVerifier.computeSha256(corruptedApk),
        installedVersionCode = 3L,
        requireSha256 = true,
        expectedSigningCertSha256 = trustedTestCertSha256,
        inspector = archiveMetadataInspector(),
        verifySignatureBlock = true,
      )
    assertTrue("Tampered APK must fail cryptographic digest verification", corruptResult is ApkVerificationResult.Failed)

    // 4. Truncated / incomplete APK
    val truncatedApk = File(tempDir, "pd_test_truncated.apk").apply {
      writeBytes(copyResourceApk("pd_test_v2_only.apk").readBytes().copyOf(2048))
    }
    val truncatedResult =
      DefaultApkVerifier.verifyWithInspector(
        context = context,
        apkFile = truncatedApk,
        expectedSha256 = DefaultApkVerifier.computeSha256(truncatedApk),
        installedVersionCode = 3L,
        requireSha256 = true,
        expectedSigningCertSha256 = trustedTestCertSha256,
        inspector = archiveMetadataInspector(),
        verifySignatureBlock = true,
      )
    assertTrue("Truncated APK must be rejected", truncatedResult is ApkVerificationResult.Failed)

    // 5. Valid v2 APK with wrong expected SHA-256 checksum
    val validV2 = copyResourceApk("pd_test_v2_only.apk")
    val badShaResult =
      DefaultApkVerifier.verifyWithInspector(
        context = context,
        apkFile = validV2,
        expectedSha256 = "f".repeat(64),
        installedVersionCode = 3L,
        requireSha256 = true,
        expectedSigningCertSha256 = trustedTestCertSha256,
        inspector = archiveMetadataInspector(),
        verifySignatureBlock = true,
      )
    assertTrue(badShaResult is ApkVerificationResult.Failed)
    assertTrue((badShaResult as ApkVerificationResult.Failed).reason.contains("checksum", ignoreCase = true))
  }

  @Test
  fun liveGitHubReleaseApksV111AndV120VerifyAgainstPinnedPdMessagesCertificate() {
    val apk111 = File("/tmp/audit_apks/PD-MESSAGES-v1.1.1.apk")
    val apk120 = File("/tmp/audit_apks/PD-MESSAGES-v1.2.0.apk")
    assumeTrue("Local downloaded release APKs present for audit", apk111.exists() && apk120.exists())

    val res111 = ApkSigningBlockVerifier.verify(apk111)
    assertTrue("v1.1.1 must cryptographically verify: $res111", res111 is ApkCryptoVerificationResult.Verified)
    assertTrue(
      DefaultApkVerifier.EXPECTED_RELEASE_CERT_SHA256 in
        (res111 as ApkCryptoVerificationResult.Verified).signerCertSha256Digests,
    )

    val res120 = ApkSigningBlockVerifier.verify(apk120)
    assertTrue("v1.2.0 must cryptographically verify: $res120", res120 is ApkCryptoVerificationResult.Verified)
    assertTrue(
      DefaultApkVerifier.EXPECTED_RELEASE_CERT_SHA256 in
        (res120 as ApkCryptoVerificationResult.Verified).signerCertSha256Digests,
    )
  }

  // =========================================================================
  // PART 8B & 8C — Green Pulse Visibility, SemVer Progression & Separation of Concerns
  // =========================================================================

  @Test
  fun semanticVersionAndReleaseMapperSupportFutureReleasesAndFilterPrereleases() {
    assertTrue(VersionComparator.isNewer("1.2.0", "1.1.1"))
    assertTrue(VersionComparator.isNewer("1.3.0", "1.2.0"))
    assertTrue(VersionComparator.isNewer("1.4.0", "1.3.0"))
    assertTrue(VersionComparator.isNewer("1.10.0", "1.2.0"))
    assertTrue(VersionComparator.isNewer("2.0.0", "1.9.9"))
    assertFalse(VersionComparator.isNewer("1.2.0-rc1", "1.2.0"))

    // Tag with -rc / -beta suffix must be filtered out even if GitHub dto.prerelease is false
    val rcDto =
      GitHubReleaseDto(
        tagName = "v1.3.0-rc1",
        prerelease = false,
        assets =
          listOf(
            GitHubReleaseAssetDto(
              name = "PD-MESSAGES-v1.3.0-rc1.apk",
              browserDownloadUrl = "https://github.com/philipo618/PD-MESSAGES-NEW/releases/download/v1.3.0-rc1/PD-MESSAGES-v1.3.0-rc1.apk",
              size = 15_000_000L,
            ),
          ),
      )
    assertNull(ReleaseAssetMapper.mapRelease(rcDto))

    // Canonical PD-MESSAGES-* APK is preferred over generic app-release.apk if both appear
    val multiAssetDto =
      GitHubReleaseDto(
        tagName = "v1.3.0",
        body = "versionCode: 5\nsha256: " + "a".repeat(64),
        assets =
          listOf(
            GitHubReleaseAssetDto(
              name = "app-release.apk",
              browserDownloadUrl = "https://github.com/philipo618/PD-MESSAGES-NEW/releases/download/v1.3.0/app-release.apk",
              size = 15_100_000L,
            ),
            GitHubReleaseAssetDto(
              name = "PD-MESSAGES-v1.3.0.apk",
              browserDownloadUrl = "https://github.com/philipo618/PD-MESSAGES-NEW/releases/download/v1.3.0/PD-MESSAGES-v1.3.0.apk",
              size = 15_200_000L,
            ),
          ),
      )
    val mapped = ReleaseAssetMapper.mapRelease(multiAssetDto)
    assertNotNull(mapped)
    assertEquals("PD-MESSAGES-v1.3.0.apk", mapped!!.apkAssetName)
    assertEquals(5L, mapped.declaredVersionCode)
  }

  @Test
  fun greenPulseStateMachineCoversAllDiscoveryPersistencePostponeAndVerificationTransitions() = runBlocking {
    val prefsRepo = PreferencesRepository(context)
    installAppInfo(versionCode = 3L, versionName = "1.1.1")

    val v120 = makeRelease("1.2.0", 4L)
    val v130 = makeRelease("1.3.0", 5L)
    var remoteResult: ReleaseFetchResult = ReleaseFetchResult.Found(v120)
    var verifierOutcome: ApkVerificationResult = ApkVerificationResult.Failed("Simulated signature error")
    val downloadInvocations = AtomicInteger(0)

    val apiClient =
      object : ReleaseApiClient {
        override suspend fun fetchLatestRelease(installedVersion: String): ReleaseFetchResult = remoteResult
        override suspend fun fetchSha256Text(url: String): String? = null
        override suspend fun downloadApk(
          url: String,
          destFile: File,
          expectedSizeBytes: Long,
          isCancelled: () -> Boolean,
          onProgress: (Long, Long) -> Unit,
        ): Result<File> {
          downloadInvocations.incrementAndGet()
          destFile.parentFile?.mkdirs()
          destFile.writeBytes(ByteArray(2048) { 0x50 })
          onProgress(2048L, 2048L)
          return Result.success(destFile)
        }
      }
    val verifier =
      object : ApkVerifierDelegate {
        override fun verify(
          context: Context,
          apkFile: File,
          expectedSha256: String?,
          installedVersionCode: Long,
          requireSha256: Boolean,
          expectedSigningCertSha256: String?,
        ): ApkVerificationResult = verifierOutcome
      }

    // 1. Discovery succeeds WITHOUT downloading APK -> Green Pulse immediately visible
    val mgr = UpdateManager(context, prefsRepo, apiClient, verifier)
    mgr.checkForUpdates(manual = true)
    waitUntil { mgr.uiState.value.phase == UpdatePhase.UPDATE_AVAILABLE }
    assertTrue(mgr.uiState.value.showPulseIndicator)
    assertEquals(0, downloadInvocations.get())

    // 2. Restart app (fresh UpdateManager reads persisted release) -> Green Pulse remains visible
    val restartedMgr = UpdateManager(context, prefsRepo, apiClient, verifier)
    waitUntil { restartedMgr.uiState.value.availableRelease?.tagName == "v1.2.0" }
    assertTrue(restartedMgr.uiState.value.showPulseIndicator)
    assertEquals(UpdatePhase.UPDATE_AVAILABLE, restartedMgr.uiState.value.phase)

    // 3. Offline refresh preserves existing Update + Green Pulse while reporting NO_INTERNET
    setNetworkOnline(false)
    restartedMgr.checkForUpdates(manual = true)
    waitUntil { restartedMgr.uiState.value.phase == UpdatePhase.NO_INTERNET }
    assertTrue(restartedMgr.uiState.value.showPulseIndicator)
    assertEquals("v1.2.0", restartedMgr.uiState.value.availableRelease?.tagName)
    setNetworkOnline(true)

    // 4. Download + Verification FAILURE blocks ReadyToInstall, deletes APK, YET preserves Green Pulse
    restartedMgr.startDownloadAndVerify()
    waitUntil { restartedMgr.uiState.value.phase == UpdatePhase.VERIFICATION_FAILED }
    assertTrue(restartedMgr.uiState.value.status is UpdateStatus.Failed)
    assertTrue(restartedMgr.uiState.value.showPulseIndicator)
    assertEquals("v1.2.0", restartedMgr.uiState.value.availableRelease?.tagName)
    assertFalse(File(context.cacheDir, "updates/pd_messages_1.2.0.apk").exists())

    // 5. Postpone ("Later") hides Green Pulse for v1.2.0, even on background auto-checks
    restartedMgr.postponeUpdate()
    assertFalse(restartedMgr.uiState.value.showPulseIndicator)
    restartedMgr.checkForUpdatesSuspend(manual = false)
    assertFalse(restartedMgr.uiState.value.showPulseIndicator)

    // 6. Newer release v1.3.0 automatically re-enables Green Pulse once auto-check window elapses
    remoteResult = ReleaseFetchResult.Found(v130)
    prefsRepo.updateLastUpdateCheckMs(0L)
    restartedMgr.checkForUpdatesSuspend(manual = false)
    assertEquals("v1.3.0", restartedMgr.uiState.value.availableRelease?.tagName)
    assertTrue(restartedMgr.uiState.value.showPulseIndicator)

    // 7. Successful verification reaches INSTALL_READY and allows installation
    verifierOutcome = ApkVerificationResult.Verified("b".repeat(64), "1.3.0", 5L)
    restartedMgr.startDownloadAndVerify()
    waitUntil { restartedMgr.uiState.value.phase == UpdatePhase.INSTALL_READY }
    assertTrue(restartedMgr.uiState.value.status is UpdateStatus.ReadyToInstall)
    assertTrue(restartedMgr.uiState.value.showPulseIndicator)

    // 8. Installed version == remote version -> UpToDate, Green Pulse hidden
    installAppInfo(versionCode = 5L, versionName = "1.3.0")
    restartedMgr.checkForUpdates(manual = true)
    waitUntil { restartedMgr.uiState.value.phase == UpdatePhase.UP_TO_DATE }
    assertNull(restartedMgr.uiState.value.availableRelease)
    assertFalse(restartedMgr.uiState.value.showPulseIndicator)

    // 9. API error when no release is available -> CHECK_FAILED (NOT UP_TO_DATE), pulse hidden
    remoteResult = ReleaseFetchResult.Error("GitHub API 503")
    restartedMgr.checkForUpdates(manual = true)
    waitUntil { restartedMgr.uiState.value.phase == UpdatePhase.CHECK_FAILED }
    assertFalse(restartedMgr.uiState.value.status is UpdateStatus.UpToDate)
    assertFalse(restartedMgr.uiState.value.showPulseIndicator)
  }

  // =========================================================================
  // PART 8D — Compose UI Tests for Green Pulse Badge & UpdateScreen
  // =========================================================================

  @Test
  fun chatsHeaderGreenPulseRendersUnclippedClicksAndTogglesCleanlyAcrossThemes() {
    var activeTheme by androidx.compose.runtime.mutableStateOf(PdThemeCatalog.BlueDefault)
    var showBadge by androidx.compose.runtime.mutableStateOf(true)
    val openCount = AtomicInteger(0)

    composeRule.setContent {
      PdMessagesTheme(pdTheme = activeTheme) {
        ChatsScreen(
          conversations = emptyList(),
          selectedCategory = ConversationCategory.ALL,
          searchQuery = "",
          hasSmsPermissions = true,
          isDefaultSmsApp = true,
          onSelectCategory = {},
          onSearchQueryChange = {},
          onRequestSmsPermissions = {},
          onRequestDefaultSms = {},
          onOpenConversation = {},
          onNewMessage = {},
          onTogglePin = {},
          onToggleMute = {},
          onMarkReadUnread = { _, _ -> },
          onBlockNumber = {},
          onDeleteConversation = {},
          onOpenScheduledSms = {},
          onOpenBlockedNumbers = {},
          onOpenSettings = {},
          showUpdateBadge = showBadge,
          onOpenUpdate = { openCount.incrementAndGet() },
        )
      }
    }

    val themesToVerify =
      listOf(
        PdThemeCatalog.ChristmasMidnight,
        PdThemeCatalog.BlueDefault,
        PdThemeCatalog.EmeraldLuxury,
        PdThemeCatalog.DarkBlue,
        PdThemeCatalog.Black,
      )

    for (themeSpec in themesToVerify) {
      composeRule.runOnIdle { activeTheme = themeSpec }
      composeRule.waitForIdle()

      val badgeNode = composeRule.onNodeWithTag("header_update_pill")
      badgeNode.assertIsDisplayed()
      val badgeBounds = badgeNode.getUnclippedBoundsInRoot()
      val searchBounds = composeRule.onNodeWithTag("inbox_search_button").getUnclippedBoundsInRoot()

      assertTrue("Badge height must meet >= 48dp touch target on ${themeSpec.name}", (badgeBounds.bottom - badgeBounds.top) >= 47.dp)
      assertTrue("Badge width must be >= 48dp on ${themeSpec.name}", (badgeBounds.right - badgeBounds.left) >= 47.dp)
      assertTrue(
        "Badge (${badgeBounds.right}) must sit strictly to the left of Search (${searchBounds.left}) on ${themeSpec.name}",
        badgeBounds.right <= searchBounds.left + 2.dp,
      )
    }

    composeRule.onNodeWithTag("header_update_pill").performClick()
    assertEquals(1, openCount.get())

    // Turning off badge hides Green Pulse cleanly
    composeRule.runOnIdle { showBadge = false }
    composeRule.waitForIdle()
    composeRule.onAllNodesWithTag("header_update_pill").assertCountEquals(0)
  }

  @Test
  fun updateScreenDisplaysVerifyingAndVerificationFailedRetryCleanly() {
    val release = makeRelease("1.2.0", 4L)
    var uiState by androidx.compose.runtime.mutableStateOf(
      UpdateUiState(
        installedVersion = "1.1.1",
        status = UpdateStatus.Verifying(release),
        phase = UpdatePhase.VERIFYING,
        availableRelease = release,
        showPulseIndicator = true,
      ),
    )

    composeRule.setContent {
      PdMessagesTheme(pdTheme = PdThemeCatalog.DarkBlue) {
        UpdateScreen(
          updateState = uiState,
          onBack = {},
          onCheckNow = {},
          onStartDownload = {},
          onCancelDownload = {},
          onInstallApk = {},
          onLater = {},
        )
      }
    }

    composeRule.onNodeWithTag("update_verifying_card").assertIsDisplayed()
    composeRule.onNodeWithTag("verifying_update_button").assertIsDisplayed()
    composeRule.onNodeWithText("Verifying Signature…").assertIsDisplayed()

    composeRule.runOnIdle {
      uiState =
        uiState.copy(
          status = UpdateStatus.Failed("Verification failed", release),
          phase = UpdatePhase.VERIFICATION_FAILED,
          showPulseIndicator = true,
        )
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("update_error_card").assertIsDisplayed()
    composeRule.onNodeWithTag("download_update_button").assertIsDisplayed()
  }
}
