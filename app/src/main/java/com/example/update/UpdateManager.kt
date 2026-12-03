package com.example.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.data.local.PreferencesRepository
import com.example.telephony.NotificationHelper
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

sealed class UpdateStatus {
  data object Idle : UpdateStatus()
  data object Checking : UpdateStatus()
  data class UpToDate(val checkedAtMs: Long) : UpdateStatus()
  data class Available(val release: AvailableReleaseInfo) : UpdateStatus()
  data class Downloading(
    val release: AvailableReleaseInfo,
    val bytesRead: Long,
    val totalBytes: Long,
  ) : UpdateStatus() {
    val progressFraction: Float
      get() =
        if (totalBytes > 0L) (bytesRead.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
        else -1f
  }
  data class ReadyToInstall(
    val release: AvailableReleaseInfo,
    val apkFile: File,
    val verifiedSha256: String,
  ) : UpdateStatus()
  data class Failed(
    val message: String,
    val release: AvailableReleaseInfo? = null,
  ) : UpdateStatus()
}

data class UpdateUiState(
  val installedVersion: String = BuildConfig.VERSION_NAME,
  val status: UpdateStatus = UpdateStatus.Idle,
  val availableRelease: AvailableReleaseInfo? = null,
  val showPulseIndicator: Boolean = false,
)

class UpdateManager(
  private val context: Context,
  private val preferencesRepository: PreferencesRepository,
  private val apiClient: ReleaseApiClient = GitHubReleaseClient(),
  private val apkVerifier: ApkVerifierDelegate = DefaultApkVerifier,
) {
  companion object {
    private const val AUTO_CHECK_MIN_INTERVAL_MS = 6L * 60L * 60L * 1000L
  }

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val json = Json { ignoreUnknownKeys = true }

  @Volatile private var installedVersion: String = readInstalledVersionName(context)
  @Volatile private var installedVersionCode: Long = readInstalledVersionCode(context)

  private val _uiState =
    MutableStateFlow(UpdateUiState(installedVersion = installedVersion))
  val uiState: StateFlow<UpdateUiState> = _uiState.asStateFlow()

  private var downloadJob: Job? = null
  private val cancelFlag = AtomicBoolean(false)
  private var networkCallbackRegistered = false

  private val networkCallback =
    object : ConnectivityManager.NetworkCallback() {
      override fun onAvailable(network: Network) {
        checkForUpdates(manual = false)
      }
    }

  init {
    restoreCachedUpdate()
  }

  fun start() {
    registerConnectivityListener()
    refreshInstalledVersion()
    checkForUpdates(manual = false)
  }

  fun stop() {
    unregisterConnectivityListener()
    downloadJob?.cancel()
  }

  fun refreshInstalledVersion() {
    val latestName = readInstalledVersionName(context)
    val latestCode = readInstalledVersionCode(context)
    installedVersion = latestName
    installedVersionCode = latestCode

    val currentAvailable = _uiState.value.availableRelease
    if (currentAvailable != null && !isReleaseNewer(currentAvailable, latestName, latestCode)) {
      NotificationHelper.cancelAppUpdateNotification(context)
      _uiState.value =
        _uiState.value.copy(
          installedVersion = latestName,
          status = UpdateStatus.Idle,
          availableRelease = null,
          showPulseIndicator = false,
        )
      scope.launch { preferencesRepository.updateCachedAvailableReleaseJson("") }
    } else if (_uiState.value.installedVersion != latestName) {
      _uiState.value = _uiState.value.copy(installedVersion = latestName)
    }
  }

  fun checkForUpdates(manual: Boolean = false) {
    scope.launch { checkForUpdatesSuspend(manual = manual) }
  }

  suspend fun checkForUpdatesSuspend(manual: Boolean = false): Boolean {
    val currentStatus = _uiState.value.status
    if (currentStatus is UpdateStatus.Checking || currentStatus is UpdateStatus.Downloading) {
      return true
    }

    refreshInstalledVersion()
    val prefs = preferencesRepository.preferencesFlow.first()
    val now = System.currentTimeMillis()
    if (!manual && prefs.lastUpdateCheckMs > 0L && (now - prefs.lastUpdateCheckMs) < AUTO_CHECK_MIN_INTERVAL_MS) {
      return true
    }

    if (!isNetworkAvailable()) {
      if (manual) {
        _uiState.value =
          _uiState.value.copy(
            status = UpdateStatus.Failed("No internet connection. Connect to Wi-Fi or mobile data and retry.")
          )
        return true
      }
      return false
    }

    if (manual) {
      _uiState.value = _uiState.value.copy(status = UpdateStatus.Checking)
    }

    return when (val res = apiClient.fetchLatestRelease(installedVersion)) {
      is ReleaseFetchResult.Found -> {
        preferencesRepository.updateLastUpdateCheckMs(now)
        val rel = res.release
        if (isReleaseNewer(rel, installedVersion, installedVersionCode)) {
          val encoded = runCatching { json.encodeToString(rel) }.getOrNull()
          if (encoded != null) {
            preferencesRepository.updateCachedAvailableReleaseJson(encoded)
          }
          val isDismissedForBanner = !manual && prefs.skippedUpdateTag == rel.tagName
          _uiState.value =
            _uiState.value.copy(
              installedVersion = installedVersion,
              status = UpdateStatus.Available(rel),
              availableRelease = rel,
              showPulseIndicator = !isDismissedForBanner,
            )

          if (!manual &&
            prefs.notificationsEnabled &&
            prefs.skippedUpdateTag != rel.tagName &&
            prefs.lastNotifiedUpdateTag != rel.tagName
          ) {
            NotificationHelper.postAppUpdateAvailableNotification(
              context = context,
              versionDisplay = rel.versionDisplay,
              tagName = rel.tagName,
              releaseTitle = rel.releaseTitle,
            )
            preferencesRepository.updateLastNotifiedUpdateTag(rel.tagName)
          }
        } else {
          preferencesRepository.updateCachedAvailableReleaseJson("")
          NotificationHelper.cancelAppUpdateNotification(context)
          _uiState.value =
            _uiState.value.copy(
              installedVersion = installedVersion,
              status = UpdateStatus.UpToDate(now),
              availableRelease = null,
              showPulseIndicator = false,
            )
        }
        true
      }
      ReleaseFetchResult.NoPublishedRelease -> {
        preferencesRepository.updateLastUpdateCheckMs(now)
        preferencesRepository.updateCachedAvailableReleaseJson("")
        NotificationHelper.cancelAppUpdateNotification(context)
        _uiState.value =
          _uiState.value.copy(
            installedVersion = installedVersion,
            status = if (manual) UpdateStatus.UpToDate(now) else UpdateStatus.Idle,
            availableRelease = null,
            showPulseIndicator = false,
          )
        true
      }
      is ReleaseFetchResult.Error -> {
        if (manual) {
          _uiState.value =
            _uiState.value.copy(
              status = UpdateStatus.Failed(res.message, _uiState.value.availableRelease),
            )
          true
        } else {
          false
        }
      }
    }
  }

  fun postponeUpdate() {
    val rel = _uiState.value.availableRelease ?: return
    NotificationHelper.cancelAppUpdateNotification(context)
    scope.launch {
      preferencesRepository.updateSkippedUpdateTag(rel.tagName)
    }
    _uiState.value = _uiState.value.copy(showPulseIndicator = false)
  }

  fun startDownloadAndVerify(onReadyToInstall: ((File) -> Unit)? = null) {
    val release = _uiState.value.availableRelease ?: return
    if (downloadJob?.isActive == true) return
    cancelFlag.set(false)

    downloadJob =
      scope.launch {
        _uiState.value =
          _uiState.value.copy(
            status = UpdateStatus.Downloading(release, 0L, release.apkSizeBytes),
          )
        // Mandatory SHA-256 verification policy: never bypass checksum validation.
        val expectedSha =
          release.expectedSha256?.let(ReleaseAssetMapper::normalizeSha256)
            ?: release.sha256AssetUrl?.let { apiClient.fetchSha256Text(it) }

        if (expectedSha.isNullOrBlank()) {
          _uiState.value =
            _uiState.value.copy(
              status =
                UpdateStatus.Failed(
                  "Release SHA-256 checksum is missing or unreadable. Download aborted for your security.",
                  release,
                ),
              showPulseIndicator = false,
            )
          return@launch
        }

        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        val targetApk = File(updatesDir, "pd_messages_${release.versionDisplay}.apk")
        updatesDir.listFiles()?.forEach { file ->
          if (file.absolutePath != targetApk.absolutePath) {
            file.delete()
          }
        }

        val downloadResult =
          apiClient.downloadApk(
            url = release.apkDownloadUrl,
            destFile = targetApk,
            expectedSizeBytes = release.apkSizeBytes,
            isCancelled = { cancelFlag.get() },
            onProgress = { read, total ->
              _uiState.value =
                _uiState.value.copy(
                  status = UpdateStatus.Downloading(release, read, total),
                )
            },
          )

        downloadResult
          .onSuccess { downloadedFile ->
            val verification =
              apkVerifier.verify(
                context = context,
                apkFile = downloadedFile,
                expectedSha256 = expectedSha,
                installedVersionCode = installedVersionCode,
                requireSha256 = true,
                expectedSigningCertSha256 = DefaultApkVerifier.EXPECTED_RELEASE_CERT_SHA256,
              )
            when (verification) {
              is ApkVerificationResult.Verified -> {
                _uiState.value =
                  _uiState.value.copy(
                    status =
                      UpdateStatus.ReadyToInstall(
                        release = release,
                        apkFile = downloadedFile,
                        verifiedSha256 = verification.sha256,
                      ),
                    showPulseIndicator = true,
                  )
                onReadyToInstall?.invoke(downloadedFile)
              }
              is ApkVerificationResult.Failed -> {
                downloadedFile.delete()
                _uiState.value =
                  _uiState.value.copy(
                    status = UpdateStatus.Failed(verification.reason, release),
                    showPulseIndicator = false,
                  )
              }
            }
          }
          .onFailure { err ->
            targetApk.delete()
            val msg =
              if (cancelFlag.get()) "Update download cancelled."
              else err.localizedMessage ?: "Failed to download APK."
            _uiState.value =
              _uiState.value.copy(
                status = UpdateStatus.Failed(msg, release),
              )
          }
      }
  }

  fun cancelDownload() {
    cancelFlag.set(true)
    downloadJob?.cancel()
    val rel = _uiState.value.availableRelease
    _uiState.value =
      _uiState.value.copy(
        status = if (rel != null) UpdateStatus.Available(rel) else UpdateStatus.Idle,
      )
  }

  /**
   * Returns true if install intent was launched, or false if unknown-app-sources permission screen was opened.
   */
  fun launchInstall(activityContext: Context, apkFile: File): Result<Boolean> =
    runCatching {
      require(apkFile.exists()) { "Downloaded APK file is no longer available." }
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
        !activityContext.packageManager.canRequestPackageInstalls()
      ) {
        val permIntent =
          Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${activityContext.packageName}"),
          ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        activityContext.startActivity(permIntent)
        return@runCatching false
      }

      val uri =
        FileProvider.getUriForFile(
          activityContext,
          "${activityContext.packageName}.fileprovider",
          apkFile,
        )
      val installIntent =
        Intent(Intent.ACTION_VIEW).apply {
          setDataAndType(uri, "application/vnd.android.package-archive")
          addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
      check(installIntent.resolveActivity(activityContext.packageManager) != null) {
        "No Android package installer activity is available on this device."
      }
      activityContext.startActivity(installIntent)
      true
    }

  private fun restoreCachedUpdate() {
    scope.launch {
      val prefs = preferencesRepository.preferencesFlow.first()
      val raw = prefs.cachedAvailableReleaseJson
      if (raw.isBlank()) return@launch
      val cached =
        runCatching { json.decodeFromString<AvailableReleaseInfo>(raw) }.getOrNull()
      if (cached == null || !isReleaseNewer(cached, installedVersion, installedVersionCode)) {
        preferencesRepository.updateCachedAvailableReleaseJson("")
        NotificationHelper.cancelAppUpdateNotification(context)
        return@launch
      }
      val current = _uiState.value
      if (current.status is UpdateStatus.Idle && current.availableRelease == null) {
        val dismissed = prefs.skippedUpdateTag == cached.tagName
        _uiState.value =
          current.copy(
            installedVersion = installedVersion,
            status = UpdateStatus.Available(cached),
            availableRelease = cached,
            showPulseIndicator = !dismissed,
          )
      }
    }
  }

  private fun isReleaseNewer(
    release: AvailableReleaseInfo,
    installedVerName: String,
    installedVerCode: Long,
  ): Boolean {
    val isNewerVersionName = VersionComparator.isNewer(release.versionDisplay, installedVerName)
    val isNewerVersionCode =
      release.declaredVersionCode == null || release.declaredVersionCode > installedVerCode
    return isNewerVersionName && isNewerVersionCode
  }

  private fun isNetworkAvailable(): Boolean {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
    val network = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(network) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
  }

  private fun registerConnectivityListener() {
    if (networkCallbackRegistered) return
    runCatching {
      val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
      val request =
        NetworkRequest.Builder()
          .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
          .build()
      cm.registerNetworkCallback(request, networkCallback)
      networkCallbackRegistered = true
    }
  }

  private fun unregisterConnectivityListener() {
    if (!networkCallbackRegistered) return
    runCatching {
      val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
      cm.unregisterNetworkCallback(networkCallback)
      networkCallbackRegistered = false
    }
  }

  private fun readInstalledVersionName(context: Context): String {
    return runCatching {
      val pkgInfo =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.PackageInfoFlags.of(0L),
          )
        } else {
          @Suppress("DEPRECATION")
          context.packageManager.getPackageInfo(context.packageName, 0)
        }
      pkgInfo.versionName?.takeIf { it.isNotBlank() } ?: BuildConfig.VERSION_NAME
    }.getOrDefault(BuildConfig.VERSION_NAME)
  }

  private fun readInstalledVersionCode(context: Context): Long {
    return runCatching {
      val pkgInfo =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.PackageInfoFlags.of(0L),
          )
        } else {
          @Suppress("DEPRECATION")
          context.packageManager.getPackageInfo(context.packageName, 0)
        }
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) pkgInfo.longVersionCode
      else @Suppress("DEPRECATION") pkgInfo.versionCode.toLong()
    }.getOrDefault(BuildConfig.VERSION_CODE.toLong())
  }
}
