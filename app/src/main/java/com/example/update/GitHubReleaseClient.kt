package com.example.update

import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

sealed class ReleaseFetchResult {
  data class Found(val release: AvailableReleaseInfo) : ReleaseFetchResult()
  data object NoPublishedRelease : ReleaseFetchResult()
  data class Error(val message: String) : ReleaseFetchResult()
}

interface ReleaseApiClient {
  suspend fun fetchLatestRelease(installedVersion: String): ReleaseFetchResult
  suspend fun fetchSha256Text(url: String): String?
  suspend fun downloadApk(
    url: String,
    destFile: File,
    expectedSizeBytes: Long,
    isCancelled: () -> Boolean,
    onProgress: (bytesRead: Long, totalBytes: Long) -> Unit,
  ): Result<File>
}

class GitHubReleaseClient(
  private val owner: String = GITHUB_OWNER,
  private val repo: String = GITHUB_REPO,
) : ReleaseApiClient {

  companion object {
    const val GITHUB_OWNER = "philipo618"
    const val GITHUB_REPO = "PD-MESSAGES-NEW"
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 20_000
    private val sha256Regex = Regex("""(?i)\b([a-f0-9]{64})\b""")
  }

  private val json = Json { ignoreUnknownKeys = true }

  override suspend fun fetchLatestRelease(installedVersion: String): ReleaseFetchResult =
    withContext(Dispatchers.IO) {
      try {
        val listUrl = "https://api.github.com/repos/$owner/$repo/releases?per_page=20"
        val (listCode, listBody) = executeGet(listUrl)
        when (listCode) {
          in 200..299 -> {
            val releases = json.decodeFromString<List<GitHubReleaseDto>>(listBody)
            val mapped =
              releases
                .asSequence()
                .filter { !it.draft && !it.prerelease }
                .mapNotNull(ReleaseAssetMapper::mapRelease)
                .maxWithOrNull { a, b -> VersionComparator.compare(a.versionDisplay, b.versionDisplay) }
            if (mapped != null) ReleaseFetchResult.Found(mapped)
            else ReleaseFetchResult.NoPublishedRelease
          }
          404 -> {
            val latestUrl = "https://api.github.com/repos/$owner/$repo/releases/latest"
            val (code, body) = executeGet(latestUrl)
            when (code) {
              in 200..299 -> {
                val dto = json.decodeFromString<GitHubReleaseDto>(body)
                val mapped = ReleaseAssetMapper.mapRelease(dto)
                  ?: return@withContext ReleaseFetchResult.NoPublishedRelease
                ReleaseFetchResult.Found(mapped)
              }
              404 -> ReleaseFetchResult.NoPublishedRelease
              403, 429 -> ReleaseFetchResult.Error("GitHub rate limit reached. Please try again shortly.")
              else -> ReleaseFetchResult.Error("Unable to reach update server (HTTP $code).")
            }
          }
          403, 429 -> ReleaseFetchResult.Error("GitHub rate limit reached. Please try again shortly.")
          else -> ReleaseFetchResult.Error("Unable to reach update server (HTTP $listCode).")
        }
      } catch (e: Throwable) {
        ReleaseFetchResult.Error(e.localizedMessage ?: "Network unavailable while checking updates.")
      }
    }

  override suspend fun fetchSha256Text(url: String): String? =
    withContext(Dispatchers.IO) {
      if (!url.startsWith("https://", ignoreCase = true)) return@withContext null
      runCatching {
        val (code, body) = executeGet(url)
        if (code in 200..299) {
          sha256Regex.find(body)?.groupValues?.getOrNull(1)?.let(ReleaseAssetMapper::normalizeSha256)
        } else {
          null
        }
      }.getOrNull()
    }

  override suspend fun downloadApk(
    url: String,
    destFile: File,
    expectedSizeBytes: Long,
    isCancelled: () -> Boolean,
    onProgress: (bytesRead: Long, totalBytes: Long) -> Unit,
  ): Result<File> =
    withContext(Dispatchers.IO) {
      runCatching {
        require(url.startsWith("https://", ignoreCase = true)) {
          "Insecure download URL blocked. Only HTTPS release downloads are allowed."
        }
        destFile.parentFile?.mkdirs()
        val tempFile = File(destFile.parentFile, "${destFile.name}.part")
        if (tempFile.exists()) tempFile.delete()

        val conn = openFollowedConnection(url, acceptHeader = "application/octet-stream")
        try {
          val code = conn.responseCode
          require(code in 200..299) { "Download failed with HTTP $code." }
          val contentLength = conn.contentLengthLong
          val totalBytes = contentLength.takeIf { it > 0L } ?: expectedSizeBytes.coerceAtLeast(-1L)
          val buffer = ByteArray(16 * 1024)
          var totalRead = 0L
          conn.inputStream.use { input ->
            FileOutputStream(tempFile).use { output ->
              while (true) {
                if (isCancelled()) {
                  throw IllegalStateException("Download cancelled.")
                }
                val read = input.read(buffer)
                if (read == -1) break
                output.write(buffer, 0, read)
                totalRead += read
                onProgress(totalRead, totalBytes)
              }
              output.fd.sync()
            }
          }
          require(totalRead > 1024L) { "Downloaded APK file is incomplete or empty." }
          if (contentLength > 0L) {
            require(totalRead == contentLength) {
              "Incomplete APK download ($totalRead of $contentLength bytes)."
            }
          }
          if (destFile.exists()) destFile.delete()
          check(tempFile.renameTo(destFile)) { "Could not finalize downloaded APK file." }
          destFile
        } catch (t: Throwable) {
          tempFile.delete()
          destFile.delete()
          throw t
        } finally {
          conn.disconnect()
        }
      }
    }

  private fun executeGet(url: String): Pair<Int, String> {
    val conn = openFollowedConnection(url, acceptHeader = "application/vnd.github+json")
    return try {
      val code = conn.responseCode
      val stream = if (code in 200..299) conn.inputStream else conn.errorStream
      val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
      code to text
    } finally {
      conn.disconnect()
    }
  }

  private fun openFollowedConnection(url: String, acceptHeader: String): HttpURLConnection {
    var currentUrl = url
    var redirects = 0
    while (true) {
      val conn =
        (URL(currentUrl).openConnection() as HttpURLConnection).apply {
          requestMethod = "GET"
          connectTimeout = CONNECT_TIMEOUT_MS
          readTimeout = READ_TIMEOUT_MS
          instanceFollowRedirects = false
          setRequestProperty("Accept", acceptHeader)
          setRequestProperty("User-Agent", "PD-MESSAGES-Android")
        }
      val status = conn.responseCode
      if (status in setOf(HttpURLConnection.HTTP_MOVED_TEMP, HttpURLConnection.HTTP_MOVED_PERM, HttpURLConnection.HTTP_SEE_OTHER, 307, 308)) {
        val location = conn.getHeaderField("Location").orEmpty()
        conn.disconnect()
        require(location.startsWith("https://", ignoreCase = true) && redirects < 5) {
          "Invalid or excessive HTTPS redirect."
        }
        currentUrl = location
        redirects++
      } else {
        return conn
      }
    }
  }
}
