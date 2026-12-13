package com.example.updater

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.updater.data.GitHubApiFactory
import com.example.updater.data.GitHubReleaseRepository
import com.example.updater.data.HttpsOnlyInterceptor
import com.example.updater.data.ReleaseFetchResult
import com.example.updater.diagnostics.DiagnosticLogRepository
import com.example.updater.download.DownloadResult
import com.example.updater.download.ResumableApkDownloader
import com.example.updater.model.ReleaseAsset
import com.example.updater.model.ReleaseInfo
import com.example.updater.model.UpdateChannel
import com.example.updater.security.ApkSecurityVerifier
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.security.MessageDigest

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GitHubReleaseRepositoryAndDownloaderTest {

  @Test
  fun `fetches releases, filters stable vs beta channel, and reads rate limit headers`() = runTest {
    val diagnostics = DiagnosticLogRepository()
    val payload =
      """
      [
        {
          "id": 2,
          "tag_name": "v1.1.0-beta.1",
          "name": "Beta 1",
          "body": "<!-- RELAYHUB_META versionCode=3 sha256=${"d".repeat(64)} -->\nBeta fixes",
          "draft": false,
          "prerelease": true,
          "published_at": "2026-12-13T09:00:00Z",
          "assets": [
            {
              "name": "app-release.apk",
              "browser_download_url": "https://github.com/org/app/releases/download/v1.1.0-beta.1/app-release.apk",
              "size": 100
            }
          ]
        },
        {
          "id": 1,
          "tag_name": "v1.0.1",
          "name": "Stable 1.0.1",
          "body": "<!-- RELAYHUB_META versionCode=2 sha256=${"e".repeat(64)} -->\nStable fix",
          "draft": false,
          "prerelease": false,
          "published_at": "2026-12-12T09:00:00Z",
          "assets": [
            {
              "name": "app-release.apk",
              "browser_download_url": "https://github.com/org/app/releases/download/v1.0.1/app-release.apk",
              "size": 100
            }
          ]
        }
      ]
      """.trimIndent()

    val client =
      OkHttpClient.Builder()
        .addInterceptor(HttpsOnlyInterceptor())
        .addInterceptor { chain ->
          Response.Builder()
            .request(chain.request())
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .header("X-RateLimit-Limit", "60")
            .header("X-RateLimit-Remaining", "58")
            .header("X-RateLimit-Reset", "1765640000")
            .body(payload.toResponseBody("application/json".toMediaType()))
            .build()
        }
        .build()

    val repo = GitHubReleaseRepository(GitHubApiFactory.createApi(client), diagnostics)

    val stableRes =
      repo.fetchReleasesAndEvaluate("org", "app", UpdateChannel.STABLE, "1.0.0", 1L, 34)
    assertTrue(stableRes is ReleaseFetchResult.Success)
    val stableSuccess = stableRes as ReleaseFetchResult.Success
    assertEquals(1, stableSuccess.releases.size)
    assertEquals("1.0.1", stableSuccess.compatibleUpdate?.versionName)
    assertEquals(58, stableSuccess.rateLimit?.remaining)

    val betaRes =
      repo.fetchReleasesAndEvaluate("org", "app", UpdateChannel.BETA, "1.0.0", 1L, 34)
    assertTrue(betaRes is ReleaseFetchResult.Success)
    val betaSuccess = betaRes as ReleaseFetchResult.Success
    assertEquals(2, betaSuccess.releases.size)
    assertEquals("1.1.0-beta.1", betaSuccess.compatibleUpdate?.versionName)
  }

  @Test
  fun `handles GitHub 403 rate limit gracefully`() = runTest {
    val diagnostics = DiagnosticLogRepository()
    val client =
      OkHttpClient.Builder()
        .addInterceptor { chain ->
          Response.Builder()
            .request(chain.request())
            .protocol(Protocol.HTTP_1_1)
            .code(403)
            .message("Forbidden")
            .header("X-RateLimit-Limit", "60")
            .header("X-RateLimit-Remaining", "0")
            .header("X-RateLimit-Reset", "1765645000")
            .body("{}".toResponseBody("application/json".toMediaType()))
            .build()
        }
        .build()

    val repo = GitHubReleaseRepository(GitHubApiFactory.createApi(client), diagnostics)
    val res = repo.fetchReleasesAndEvaluate("org", "app", UpdateChannel.STABLE, "1.0.0", 1L, 34)
    assertTrue(res is ReleaseFetchResult.RateLimited)
  }

  @Test
  fun `downloader supports HTTP 206 Range resume and verifier rejects corrupted sha256`() =
    runTest {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val diagnostics = DiagnosticLogRepository()
      val fullBytes = ByteArray(1024) { (it % 251).toByte() }
      val expectedHash =
        MessageDigest.getInstance("SHA-256")
          .digest(fullBytes)
          .joinToString("") { "%02x".format(it) }

      val release =
        ReleaseInfo(
          id = 99L,
          tagName = "v2.0.0",
          releaseName = "v2.0.0",
          versionName = "2.0.0",
          versionCode = 99L,
          isPrerelease = false,
          publishedAt = "2026-12-13T00:00:00Z",
          changelog = "Test",
          htmlUrl = "https://github.com/org/app/releases/tag/v2.0.0",
          apkAsset =
            ReleaseAsset(
              name = "app-release.apk",
              downloadUrl = "https://github.com/org/app/releases/download/v2.0.0/app-release.apk",
              sizeBytes = fullBytes.size.toLong(),
              contentType = "application/vnd.android.package-archive",
            ),
          checksumAsset = null,
          expectedSha256 = expectedHash,
          minSdk = 24,
        )

      val client =
        OkHttpClient.Builder()
          .addInterceptor(HttpsOnlyInterceptor())
          .addInterceptor { chain ->
            val range = chain.request().header("Range")
            if (range != null && range.startsWith("bytes=")) {
              val start = range.removePrefix("bytes=").removeSuffix("-").toInt()
              val remaining = fullBytes.copyOfRange(start, fullBytes.size)
              Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(206)
                .message("Partial Content")
                .header("Content-Range", "bytes $start-${fullBytes.size - 1}/${fullBytes.size}")
                .body(remaining.toResponseBody("application/octet-stream".toMediaType()))
                .build()
            } else {
              Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body(fullBytes.toResponseBody("application/octet-stream".toMediaType()))
                .build()
            }
          }
          .build()

      val downloader = ResumableApkDownloader(context, client, diagnostics)
      downloader.cleanupAllUpdatesCache()

      // Simulate interrupted partial file (first 400 bytes already on disk)
      val partFile = downloader.partialApkFile(release)
      partFile.writeBytes(fullBytes.copyOfRange(0, 400))

      val result = downloader.downloadReleaseApk(release) {}
      assertTrue(result is DownloadResult.Completed)
      val completedFile = (result as DownloadResult.Completed).apkFile
      assertArrayEquals(fullBytes, completedFile.readBytes())

      val verifier = ApkSecurityVerifier(context, diagnostics)
      assertEquals(expectedHash, verifier.computeFileSha256(completedFile))

      // Corrupted checksum must fail verification
      val corruptedReport = verifier.verifyDownloadedApk(completedFile, "0".repeat(64))
      assertFalse(corruptedReport.sha256Match)
      assertFalse(corruptedReport.isValid)
    }
}
