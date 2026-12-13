package com.example.updater.data

import com.example.updater.diagnostics.DiagnosticLogRepository
import com.example.updater.model.DiagnosticLevel
import com.example.updater.model.RateLimitInfo
import com.example.updater.model.ReleaseInfo
import com.example.updater.model.SemVer
import com.example.updater.model.UpdateChannel
import com.example.updater.model.VersionComparator
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.IOException

sealed class ReleaseFetchResult {
  data class Success(
    val releases: List<ReleaseInfo>,
    val compatibleUpdate: ReleaseInfo?,
    val latestChannelRelease: ReleaseInfo?,
    val rateLimit: RateLimitInfo?,
  ) : ReleaseFetchResult()

  data class RateLimited(val resetEpochSeconds: Long, val message: String) : ReleaseFetchResult()

  data class Failure(val message: String, val isNetworkError: Boolean) : ReleaseFetchResult()
}

class GitHubReleaseRepository(
  private val api: GitHubReleasesApi,
  private val diagnostics: DiagnosticLogRepository,
) {
  private val _rateLimit = MutableStateFlow<RateLimitInfo?>(null)
  val rateLimit: StateFlow<RateLimitInfo?> = _rateLimit.asStateFlow()

  private val _releases = MutableStateFlow<List<ReleaseInfo>>(emptyList())
  val releases: StateFlow<List<ReleaseInfo>> = _releases.asStateFlow()

  suspend fun fetchReleasesAndEvaluate(
    owner: String,
    repo: String,
    channel: UpdateChannel,
    installedVersionName: String,
    installedVersionCode: Long,
    deviceSdkInt: Int,
  ): ReleaseFetchResult {
    val cleanOwner = owner.trim()
    val cleanRepo = repo.trim()
    if (cleanOwner.isBlank() || cleanRepo.isBlank() || cleanOwner.contains("/") || cleanRepo.contains("/")) {
      val msg = "Invalid GitHub repository configuration: '$cleanOwner/$cleanRepo'"
      diagnostics.log("GitHub API", DiagnosticLevel.ERROR, "Invalid repository config", msg)
      return ReleaseFetchResult.Failure(msg, isNetworkError = false)
    }

    var attempt = 0
    val maxAttempts = 3
    var lastError: Exception? = null

    while (attempt < maxAttempts) {
      try {
        val response = api.getReleases(cleanOwner, cleanRepo)
        val rateLimitInfo = extractRateLimit(response.headers())
        if (rateLimitInfo != null) {
          _rateLimit.value = rateLimitInfo
        }

        if (response.isSuccessful) {
          val dtos = response.body().orEmpty().filterNot { it.draft }
          val parsed =
            dtos.map { ReleaseMetadataParser.parseRelease(it) }
              .filter { release ->
                channel == UpdateChannel.BETA || !release.isPrerelease
              }
              .sortedWith(releaseComparator)

          val enriched =
            parsed.map { release ->
              if (release.expectedSha256 == null && release.checksumAsset != null) {
                val resolvedHash = fetchChecksumFromAsset(release)
                if (resolvedHash != null) release.copy(expectedSha256 = resolvedHash) else release
              } else {
                release
              }
            }

          _releases.value = enriched

          val latestChannelRelease = enriched.firstOrNull()
          val compatibleUpdate =
            enriched.firstOrNull { candidate ->
              val sdkOk = candidate.minSdk == null || deviceSdkInt >= candidate.minSdk
              val hasHttpsApk =
                candidate.apkAsset?.downloadUrl?.startsWith("https://", ignoreCase = true) == true
              sdkOk &&
                hasHttpsApk &&
                VersionComparator.isUpdateAvailable(
                  installedVersionName = installedVersionName,
                  installedVersionCode = installedVersionCode,
                  candidateVersionName = candidate.versionName,
                  candidateVersionCode = candidate.versionCode,
                )
            }

          diagnostics.log(
            category = "GitHub API",
            level = if (compatibleUpdate != null) DiagnosticLevel.SUCCESS else DiagnosticLevel.INFO,
            title = "Fetched ${enriched.size} release(s) from $cleanOwner/$cleanRepo",
            detail =
              buildString {
                append("Channel: ${channel.label}. ")
                if (compatibleUpdate != null) {
                  append(
                    "Compatible update found: v${compatibleUpdate.versionName} (code ${compatibleUpdate.versionCode})."
                  )
                } else {
                  append("No newer compatible release above code $installedVersionCode.")
                }
                rateLimitInfo?.let {
                  append(" Rate limit: ${it.remaining}/${it.limit}.")
                }
              },
          )

          return ReleaseFetchResult.Success(
            releases = enriched,
            compatibleUpdate = compatibleUpdate,
            latestChannelRelease = latestChannelRelease,
            rateLimit = rateLimitInfo,
          )
        }

        val code = response.code()
        if (code == 403 || code == 429) {
          val reset = rateLimitInfo?.resetEpochSeconds ?: 0L
          val msg =
            if (rateLimitInfo != null && rateLimitInfo.remaining == 0) {
              "GitHub API rate limit exceeded. Resets at epoch $reset."
            } else {
              "GitHub API access throttled (HTTP $code)."
            }
          diagnostics.log("GitHub API", DiagnosticLevel.WARNING, "Rate limited (HTTP $code)", msg)
          return ReleaseFetchResult.RateLimited(resetEpochSeconds = reset, message = msg)
        }

        if (code == 404) {
          val msg =
            "Repository '$cleanOwner/$cleanRepo' was not found or is private (HTTP 404). Verify the repo is public and has published releases."
          diagnostics.log("GitHub API", DiagnosticLevel.WARNING, "Repository not found", msg)
          return ReleaseFetchResult.Failure(msg, isNetworkError = false)
        }

        if (code in 500..599 && attempt < maxAttempts - 1) {
          val backoffMs = (1000L shl attempt)
          diagnostics.log(
            "GitHub API",
            DiagnosticLevel.WARNING,
            "Transient server error (HTTP $code)",
            "Retrying in ${backoffMs}ms (attempt ${attempt + 1}/$maxAttempts).",
          )
          delay(backoffMs)
          attempt++
          continue
        }

        val msg = "GitHub API returned HTTP $code: ${response.message()}"
        diagnostics.log("GitHub API", DiagnosticLevel.ERROR, "API request failed", msg)
        return ReleaseFetchResult.Failure(msg, isNetworkError = false)
      } catch (e: IOException) {
        lastError = e
        if (attempt < maxAttempts - 1) {
          val backoffMs = (1000L shl attempt)
          diagnostics.log(
            "GitHub API",
            DiagnosticLevel.WARNING,
            "Network error, retrying",
            "${e.message ?: "IO failure"} — backoff ${backoffMs}ms.",
          )
          delay(backoffMs)
          attempt++
        } else {
          break
        }
      } catch (e: Exception) {
        val msg = e.message ?: "Unexpected error fetching releases."
        diagnostics.log("GitHub API", DiagnosticLevel.ERROR, "Release check exception", msg)
        return ReleaseFetchResult.Failure(msg, isNetworkError = false)
      }
    }

    val errMsg = lastError?.message ?: "Network error contacting GitHub Releases."
    diagnostics.log("GitHub API", DiagnosticLevel.ERROR, "Network check failed", errMsg)
    return ReleaseFetchResult.Failure(errMsg, isNetworkError = true)
  }

  private suspend fun fetchChecksumFromAsset(release: ReleaseInfo): String? {
    val checksumUrl = release.checksumAsset?.downloadUrl ?: return null
    if (!checksumUrl.startsWith("https://", ignoreCase = true)) return null
    return runCatching {
      val res = api.fetchTextAsset(checksumUrl)
      if (res.isSuccessful) {
        res.body()?.let { body ->
          ReleaseMetadataParser.parseChecksumAssetContent(body, release.apkAsset?.name)
        }
      } else {
        null
      }
    }.getOrNull()
  }

  private fun extractRateLimit(headers: okhttp3.Headers): RateLimitInfo? {
    val limit = headers["X-RateLimit-Limit"]?.toIntOrNull() ?: return null
    val remaining = headers["X-RateLimit-Remaining"]?.toIntOrNull() ?: return null
    val reset = headers["X-RateLimit-Reset"]?.toLongOrNull() ?: 0L
    return RateLimitInfo(limit = limit, remaining = remaining, resetEpochSeconds = reset)
  }

  companion object {
    private val releaseComparator = Comparator<ReleaseInfo> { a, b ->
      val codeA = a.versionCode
      val codeB = b.versionCode
      if (codeA != null && codeB != null && codeA != codeB) {
        return@Comparator codeB.compareTo(codeA)
      }
      val semA = SemVer.parseOrNull(a.versionName)
      val semB = SemVer.parseOrNull(b.versionName)
      if (semA != null && semB != null) {
        return@Comparator semB.compareTo(semA)
      }
      b.publishedAt.compareTo(a.publishedAt)
    }
  }
}
