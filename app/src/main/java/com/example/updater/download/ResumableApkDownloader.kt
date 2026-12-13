package com.example.updater.download

import android.content.Context
import com.example.updater.diagnostics.DiagnosticLogRepository
import com.example.updater.model.CacheTelemetry
import com.example.updater.model.DiagnosticLevel
import com.example.updater.model.ReleaseInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

data class DownloadProgressSnapshot(
  val downloadedBytes: Long,
  val totalBytes: Long,
  val speedBytesPerSec: Long,
)

sealed class DownloadResult {
  data class Completed(val apkFile: File) : DownloadResult()

  data class Paused(val downloadedBytes: Long, val totalBytes: Long) : DownloadResult()

  data class Failed(val message: String, val isNetworkFailure: Boolean) : DownloadResult()
}

class ResumableApkDownloader(
  private val context: Context,
  private val okHttpClient: OkHttpClient,
  private val diagnostics: DiagnosticLogRepository,
) {

  private val updatesDir: File
    get() = File(context.filesDir, "updates").apply { if (!exists()) mkdirs() }

  fun targetApkFile(release: ReleaseInfo): File {
    val code = release.versionCode ?: release.id
    return File(updatesDir, "relayhub_update_vc$code.apk")
  }

  fun partialApkFile(release: ReleaseInfo): File {
    val code = release.versionCode ?: release.id
    return File(updatesDir, "relayhub_update_vc$code.apk.part")
  }

  fun getCacheTelemetry(): CacheTelemetry {
    val files = updatesDir.listFiles().orEmpty()
    val totalBytes = files.sumOf { it.length() }
    val partCount = files.count { it.name.endsWith(".part") }
    val apkCount = files.count { it.name.endsWith(".apk") }
    return CacheTelemetry(
      totalBytes = totalBytes,
      partFileCount = partCount,
      verifiedApkCount = apkCount,
    )
  }

  fun cleanupAllUpdatesCache() {
    updatesDir.listFiles()?.forEach { file ->
      runCatching { file.delete() }
    }
    diagnostics.log(
      "Downloader",
      DiagnosticLevel.INFO,
      "Update cache cleared",
      "Removed all temporary .part and cached .apk update artifacts.",
    )
  }

  fun cleanupForRelease(release: ReleaseInfo) {
    runCatching { partialApkFile(release).delete() }
    runCatching { targetApkFile(release).delete() }
  }

  fun cleanupStaleFiles(keepVersionCode: Long?) {
    val keepApk = keepVersionCode?.let { "relayhub_update_vc$it.apk" }
    val keepPart = keepVersionCode?.let { "relayhub_update_vc$it.apk.part" }
    updatesDir.listFiles()?.forEach { file ->
      if (file.name != keepApk && file.name != keepPart) {
        runCatching { file.delete() }
      }
    }
  }

  suspend fun downloadReleaseApk(
    release: ReleaseInfo,
    onProgress: (DownloadProgressSnapshot) -> Unit,
  ): DownloadResult =
    withContext(Dispatchers.IO) {
      val asset = release.apkAsset
        ?: return@withContext DownloadResult.Failed("Release contains no APK asset.", false)

      if (!asset.downloadUrl.startsWith("https://", ignoreCase = true)) {
        return@withContext DownloadResult.Failed(
          "Blocked non-HTTPS APK URL: ${asset.downloadUrl}",
          false,
        )
      }

      val finalFile = targetApkFile(release)
      if (finalFile.exists() && asset.sizeBytes > 0L && finalFile.length() == asset.sizeBytes) {
        diagnostics.log(
          "Downloader",
          DiagnosticLevel.INFO,
          "Reusing cached APK",
          "Found complete cached artifact (${finalFile.length()} bytes).",
        )
        onProgress(DownloadProgressSnapshot(finalFile.length(), finalFile.length(), 0L))
        return@withContext DownloadResult.Completed(finalFile)
      }

      val partFile = partialApkFile(release)
      var attempt = 0
      val maxAttempts = 3
      var lastError: Exception? = null

      while (attempt < maxAttempts) {
        currentCoroutineContext().ensureActive()
        try {
          val existingBytes = if (partFile.exists()) partFile.length() else 0L
          val requestBuilder =
            Request.Builder()
              .url(asset.downloadUrl)
              .header("User-Agent", "RelayHub-Android-Updater")
          if (existingBytes > 0L) {
            requestBuilder.header("Range", "bytes=$existingBytes-")
          }

          val response = okHttpClient.newCall(requestBuilder.build()).execute()
          response.use { resp ->
            if (!resp.request.url.isHttps) {
              throw IOException("Rejected redirect to non-HTTPS URL: ${resp.request.url}")
            }

            if (resp.code == 416) {
              // Range not satisfiable: reset partial file and retry cleanly
              partFile.delete()
              throw IOException("Server returned HTTP 416; reset partial buffer.")
            }

            if (!resp.isSuccessful && resp.code != 206) {
              throw IOException("HTTP ${resp.code} downloading APK: ${resp.message}")
            }

            val isResuming = resp.code == 206 && existingBytes > 0L
            if (!isResuming && existingBytes > 0L) {
              partFile.delete()
            }

            val body = resp.body ?: throw IOException("Empty HTTP response body")
            val contentLength = body.contentLength().coerceAtLeast(0L)
            val totalExpected =
              when {
                isResuming && contentLength > 0L -> existingBytes + contentLength
                asset.sizeBytes > 0L -> asset.sizeBytes
                contentLength > 0L -> contentLength
                else -> 0L
              }

            if (isResuming) {
              diagnostics.log(
                "Downloader",
                DiagnosticLevel.INFO,
                "Resumed download via HTTP 206",
                "Resuming from byte $existingBytes of $totalExpected.",
              )
            } else {
              diagnostics.log(
                "Downloader",
                DiagnosticLevel.INFO,
                "Started fresh download",
                "Downloading ${asset.name} (${totalExpected} bytes).",
              )
            }

            var downloaded = if (isResuming) existingBytes else 0L
            onProgress(DownloadProgressSnapshot(downloaded, totalExpected, 0L))

            val buffer = ByteArray(16 * 1024)
            var lastTickTime = System.currentTimeMillis()
            var bytesSinceTick = 0L
            var currentSpeed = 0L

            body.byteStream().use { input ->
              FileOutputStream(partFile, isResuming).use { output ->
                while (true) {
                  currentCoroutineContext().ensureActive()
                  val read = input.read(buffer)
                  if (read == -1) break
                  output.write(buffer, 0, read)
                  downloaded += read
                  bytesSinceTick += read

                  val now = System.currentTimeMillis()
                  val elapsed = now - lastTickTime
                  if (elapsed >= 250L) {
                    currentSpeed = (bytesSinceTick * 1000L) / elapsed.coerceAtLeast(1L)
                    lastTickTime = now
                    bytesSinceTick = 0L
                    onProgress(DownloadProgressSnapshot(downloaded, totalExpected, currentSpeed))
                  }
                }
                output.flush()
              }
            }

            onProgress(DownloadProgressSnapshot(downloaded, totalExpected, currentSpeed))

            if (totalExpected > 0L && partFile.length() != totalExpected) {
              throw IOException(
                "Incomplete transfer: received ${partFile.length()} of $totalExpected bytes."
              )
            }

            if (finalFile.exists()) finalFile.delete()
            if (!partFile.renameTo(finalFile)) {
              partFile.copyTo(finalFile, overwrite = true)
              partFile.delete()
            }

            diagnostics.log(
              "Downloader",
              DiagnosticLevel.SUCCESS,
              "Download completed",
              "Saved ${finalFile.name} (${finalFile.length()} bytes).",
            )
            return@withContext DownloadResult.Completed(finalFile)
          }
        } catch (ce: CancellationException) {
          val partialLen = if (partFile.exists()) partFile.length() else 0L
          diagnostics.log(
            "Downloader",
            DiagnosticLevel.WARNING,
            "Download paused or cancelled",
            "Retained $partialLen bytes in .part cache for resume.",
          )
          throw ce
        } catch (e: IOException) {
          lastError = e
          if (attempt < maxAttempts - 1) {
            val backoffMs = 1500L shl attempt
            diagnostics.log(
              "Downloader",
              DiagnosticLevel.WARNING,
              "Download interrupted, retrying",
              "${e.message ?: "IO error"} — retrying in ${backoffMs}ms.",
            )
            delay(backoffMs)
            attempt++
          } else {
            break
          }
        } catch (e: Exception) {
          val msg = e.message ?: "Unexpected download error"
          diagnostics.log("Downloader", DiagnosticLevel.ERROR, "Download failed", msg)
          return@withContext DownloadResult.Failed(msg, isNetworkFailure = false)
        }
      }

      val errMsg = lastError?.message ?: "Network timeout or transfer failure."
      diagnostics.log("Downloader", DiagnosticLevel.ERROR, "Download failed after retries", errMsg)
      DownloadResult.Failed(errMsg, isNetworkFailure = true)
    }
}
