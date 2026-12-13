package com.example.updater.data

import com.example.updater.model.ReleaseAsset
import com.example.updater.model.ReleaseInfo
import com.example.updater.model.SemVer

/**
 * Extracts semantic version, versionCode, minSdk, APK asset, and SHA-256 checksum
 * from GitHub Release DTOs and optional checksum asset payloads.
 */
object ReleaseMetadataParser {

  private val VERSION_CODE_REGEX =
    Regex("""(?im)^\s*(?:[-*]\s*)?(?:version[_ ]?code|build)\s*[:=]\s*(\d+)\b""")
  private val MIN_SDK_REGEX =
    Regex("""(?im)^\s*(?:[-*]\s*)?min[_ ]?sdk\s*[:=]\s*(\d+)\b""")
  private val SHA256_LINE_REGEX =
    Regex("""(?im)^\s*(?:[-*]\s*)?(?:sha-?256(?:\s+checksum)?)\s*[:=]\s*`?([0-9a-fA-F]{64})`?""")
  private val RAW_SHA256_REGEX = Regex("""\b([0-9a-fA-F]{64})\b""")
  private val META_COMMENT_REGEX =
    Regex("""<!--\s*RELAYHUB_META\s+([^>]+?)-->""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))

  fun parseRelease(dto: GitHubReleaseDto): ReleaseInfo {
    val body = dto.body.orEmpty()
    val tagSemVer = SemVer.parseOrNull(dto.tagName)
    val versionName = tagSemVer?.toString() ?: dto.tagName.removePrefix("v").trim()

    val metaFields = parseMetaComment(body)
    val versionCode =
      metaFields["versionCode"]?.toLongOrNull()
        ?: VERSION_CODE_REGEX.find(body)?.groupValues?.getOrNull(1)?.toLongOrNull()
        ?: parseVersionCodeFromAssetNames(dto.assets)

    val minSdk =
      metaFields["minSdk"]?.toIntOrNull()
        ?: MIN_SDK_REGEX.find(body)?.groupValues?.getOrNull(1)?.toIntOrNull()

    val bodySha256 =
      metaFields["sha256"]?.takeIf { isValidSha256(it) }?.lowercase()
        ?: SHA256_LINE_REGEX.find(body)?.groupValues?.getOrNull(1)?.lowercase()

    val apkAssetDto = selectApkAsset(dto.assets)
    val checksumAssetDto = selectChecksumAsset(dto.assets, apkAssetDto?.name)

    val cleanedChangelog = stripMetaComment(body).ifBlank { "No release notes provided." }

    return ReleaseInfo(
      id = dto.id,
      tagName = dto.tagName,
      releaseName = dto.name?.takeIf { it.isNotBlank() } ?: dto.tagName,
      versionName = versionName,
      versionCode = versionCode,
      isPrerelease = dto.prerelease || (tagSemVer?.isPrerelease == true),
      publishedAt = dto.publishedAt.orEmpty(),
      changelog = cleanedChangelog,
      htmlUrl = dto.htmlUrl.orEmpty(),
      apkAsset =
        apkAssetDto?.let {
          ReleaseAsset(
            name = it.name,
            downloadUrl = it.browserDownloadUrl,
            sizeBytes = it.size,
            contentType = it.contentType ?: "application/vnd.android.package-archive",
          )
        },
      checksumAsset =
        checksumAssetDto?.let {
          ReleaseAsset(
            name = it.name,
            downloadUrl = it.browserDownloadUrl,
            sizeBytes = it.size,
            contentType = it.contentType ?: "text/plain",
          )
        },
      expectedSha256 = bodySha256,
      minSdk = minSdk,
    )
  }

  fun parseChecksumAssetContent(content: String, expectedApkFileName: String? = null): String? {
    val lines = content.lineSequence().map { it.trim() }.filter { it.isNotBlank() }.toList()
    if (lines.isEmpty()) return null

    if (expectedApkFileName != null) {
      val matchingLine =
        lines.firstOrNull { line ->
          line.contains(expectedApkFileName, ignoreCase = true) && RAW_SHA256_REGEX.containsMatchIn(line)
        }
      if (matchingLine != null) {
        return RAW_SHA256_REGEX.find(matchingLine)?.groupValues?.getOrNull(1)?.lowercase()
      }
    }

    return lines.firstNotNullOfOrNull { line ->
      RAW_SHA256_REGEX.find(line)?.groupValues?.getOrNull(1)?.lowercase()
    }
  }

  private fun parseMetaComment(body: String): Map<String, String> {
    val match = META_COMMENT_REGEX.find(body) ?: return emptyMap()
    val payload = match.groupValues[1]
    val map = mutableMapOf<String, String>()
    Regex("""([A-Za-z0-9_]+)\s*=\s*([^\s]+)""").findAll(payload).forEach { pair ->
      map[pair.groupValues[1]] = pair.groupValues[2]
    }
    return map
  }

  private fun stripMetaComment(body: String): String =
    META_COMMENT_REGEX.replace(body, "").trim()

  private fun selectApkAsset(assets: List<GitHubAssetDto>): GitHubAssetDto? {
    val apkAssets =
      assets.filter {
        it.name.endsWith(".apk", ignoreCase = true) &&
          it.browserDownloadUrl.startsWith("https://", ignoreCase = true)
      }
    if (apkAssets.isEmpty()) return null
    return apkAssets.firstOrNull { it.name.equals("app-release.apk", ignoreCase = true) }
      ?: apkAssets.firstOrNull { it.name.contains("release", ignoreCase = true) }
      ?: apkAssets.first()
  }

  private fun selectChecksumAsset(
    assets: List<GitHubAssetDto>,
    apkName: String?,
  ): GitHubAssetDto? {
    val httpsAssets =
      assets.filter { it.browserDownloadUrl.startsWith("https://", ignoreCase = true) }
    if (apkName != null) {
      httpsAssets
        .firstOrNull {
          it.name.equals("$apkName.sha256", ignoreCase = true) ||
            it.name.equals("$apkName.sha256sum", ignoreCase = true)
        }
        ?.let {
          return it
        }
    }
    return httpsAssets.firstOrNull {
      val lower = it.name.lowercase()
      lower.endsWith(".sha256") ||
        lower.endsWith(".sha256sum") ||
        lower == "checksums.txt" ||
        lower == "sha256sums.txt"
    }
  }

  private fun parseVersionCodeFromAssetNames(assets: List<GitHubAssetDto>): Long? {
    val regex = Regex("""(?:^|[-_])vc(\d+)(?:[-_.]|$)""", RegexOption.IGNORE_CASE)
    return assets.firstNotNullOfOrNull { asset ->
      regex.find(asset.name)?.groupValues?.getOrNull(1)?.toLongOrNull()
    }
  }

  fun isValidSha256(candidate: String): Boolean =
    candidate.trim().matches(Regex("""^[0-9a-fA-F]{64}$"""))
}
