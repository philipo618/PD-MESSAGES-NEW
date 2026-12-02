package com.example.update

import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class GitHubReleaseAssetDto(
  val name: String = "",
  @SerialName("browser_download_url") val browserDownloadUrl: String = "",
  val size: Long = 0L,
  @SerialName("content_type") val contentType: String = "",
  val digest: String? = null,
)

@Serializable
data class GitHubReleaseDto(
  @SerialName("tag_name") val tagName: String = "",
  val name: String = "",
  val body: String = "",
  @SerialName("published_at") val publishedAt: String = "",
  val draft: Boolean = false,
  val prerelease: Boolean = false,
  @SerialName("html_url") val htmlUrl: String = "",
  val assets: List<GitHubReleaseAssetDto> = emptyList(),
)

data class AvailableReleaseInfo(
  val tagName: String,
  val versionDisplay: String,
  val releaseTitle: String,
  val publishedAtIso: String,
  val formattedReleaseDate: String,
  val changelogBullets: List<String>,
  val apkAssetName: String,
  val apkDownloadUrl: String,
  val apkSizeBytes: Long,
  val expectedSha256: String? = null,
  val sha256AssetUrl: String? = null,
  val htmlUrl: String = "",
)

data class ParsedVersion(
  val parts: List<Int>,
  val isPreRelease: Boolean,
  val preReleaseTag: String,
)

object VersionComparator {

  fun normalizeTagToVersion(tagOrVersion: String): String {
    val clean = tagOrVersion.trim()
      .removePrefix("v")
      .removePrefix("V")
      .trim()
    return clean.ifBlank { "0.0.0" }
  }

  fun parse(raw: String): ParsedVersion {
    val normalized = normalizeTagToVersion(raw)
    val withoutBuild = normalized.substringBefore("+")
    val corePart = withoutBuild.substringBefore("-")
    val prePart = if ("-" in withoutBuild) withoutBuild.substringAfter("-") else ""
    val numbers =
      corePart.split('.')
        .map { seg -> seg.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }
        .ifEmpty { listOf(0) }
    return ParsedVersion(
      parts = numbers,
      isPreRelease = prePart.isNotBlank(),
      preReleaseTag = prePart.lowercase(Locale.ROOT),
    )
  }

  /**
   * Returns > 0 if [remote] is newer than [installed], 0 if equal, < 0 if older.
   * Note: "1.0" and "1.0.0" are treated as equivalent.
   */
  fun compare(remote: String, installed: String): Int {
    val a = parse(remote)
    val b = parse(installed)
    val maxLen = maxOf(a.parts.size, b.parts.size)
    for (i in 0 until maxLen) {
      val av = a.parts.getOrElse(i) { 0 }
      val bv = b.parts.getOrElse(i) { 0 }
      if (av != bv) return av.compareTo(bv)
    }
    if (a.isPreRelease != b.isPreRelease) {
      return if (!a.isPreRelease) 1 else -1
    }
    return a.preReleaseTag.compareTo(b.preReleaseTag)
  }

  fun isNewer(remote: String, installed: String): Boolean = compare(remote, installed) > 0
}

object ReleaseAssetMapper {

  private val sha256HexRegex = Regex("""(?i)\b([a-f0-9]{64})\b""")
  private val sha256LineRegex = Regex("""(?im)(?:sha-?256|checksum)\s*[:=]\s*([a-f0-9]{64})\b""")

  fun mapRelease(dto: GitHubReleaseDto): AvailableReleaseInfo? {
    if (dto.draft) return null
    val tag = dto.tagName.trim()
    if (tag.isBlank()) return null

    // Strictly choose .apk release assets and ignore .zip, .aab, unsigned APKs when signed exists
    val apkCandidates =
      dto.assets.filter { asset ->
        val lowerName = asset.name.trim().lowercase(Locale.ROOT)
        lowerName.endsWith(".apk") && asset.browserDownloadUrl.startsWith("https://", ignoreCase = true)
      }
    if (apkCandidates.isEmpty()) return null

    val chosenApk =
      apkCandidates.sortedByDescending { asset ->
        val lower = asset.name.lowercase(Locale.ROOT)
        var score = 0
        if ("release" in lower) score += 4
        if ("pd" in lower || "messages" in lower) score += 2
        if ("unsigned" !in lower) score += 3
        if ("debug" !in lower) score += 1
        score
      }.first()

    val sha256Asset =
      dto.assets.firstOrNull { asset ->
        val lower = asset.name.trim().lowercase(Locale.ROOT)
        (lower.endsWith(".sha256") || lower.endsWith(".sha256sum") || lower == "${chosenApk.name.lowercase(Locale.ROOT)}.sha256") &&
          asset.browserDownloadUrl.startsWith("https://", ignoreCase = true)
      }

    val digestHex =
      chosenApk.digest
        ?.removePrefix("sha256:")
        ?.trim()
        ?.takeIf { sha256HexRegex.matches(it) }
        ?: sha256LineRegex.find(dto.body)?.groupValues?.getOrNull(1)

    return AvailableReleaseInfo(
      tagName = tag,
      versionDisplay = VersionComparator.normalizeTagToVersion(tag),
      releaseTitle = dto.name.ifBlank { "PD MESSAGES ${VersionComparator.normalizeTagToVersion(tag)}" },
      publishedAtIso = dto.publishedAt,
      formattedReleaseDate = formatReleaseDate(dto.publishedAt),
      changelogBullets = parseChangelogBullets(dto.body),
      apkAssetName = chosenApk.name,
      apkDownloadUrl = chosenApk.browserDownloadUrl,
      apkSizeBytes = chosenApk.size.coerceAtLeast(0L),
      expectedSha256 = digestHex?.lowercase(Locale.ROOT),
      sha256AssetUrl = sha256Asset?.browserDownloadUrl,
      htmlUrl = dto.htmlUrl,
    )
  }

  fun parseChangelogBullets(body: String): List<String> {
    if (body.isBlank()) {
      return listOf("Performance improvements and SMS reliability updates")
    }
    val lines =
      body.lines()
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .filterNot { it.startsWith("#") || sha256LineRegex.containsMatchIn(it) }
        .map { line ->
          line
            .removePrefix("- ")
            .removePrefix("* ")
            .removePrefix("• ")
            .replace(Regex("""^\d+\.\s+"""), "")
            .replace("**", "")
            .trim()
        }
        .filter { it.isNotBlank() && it.length > 2 }
    return if (lines.isEmpty()) {
      listOf("Bug fixes and messaging improvements")
    } else {
      lines.take(8)
    }
  }

  fun formatReleaseDate(isoTimestamp: String): String {
    if (isoTimestamp.isBlank()) return "Recent Release"
    val patterns =
      listOf(
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
        "yyyy-MM-dd'T'HH:mm:ssXXX",
        "yyyy-MM-dd",
      )
    for (pattern in patterns) {
      try {
        val parser =
          SimpleDateFormat(pattern, Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
          }
        val date = parser.parse(isoTimestamp.trim()) ?: continue
        val out = SimpleDateFormat("MMM d, yyyy", Locale.US)
        return out.format(date)
      } catch (_: Throwable) {}
    }
    return isoTimestamp.substringBefore("T")
  }

  fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "Unknown size"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1.0) {
      String.format(Locale.US, "%.1f MB", mb)
    } else {
      val kb = (bytes / 1024.0).coerceAtLeast(1.0)
      String.format(Locale.US, "%.0f KB", kb)
    }
  }
}
