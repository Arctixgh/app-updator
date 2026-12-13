package com.example.updater.worker

import android.content.Context
import android.os.Build
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.RelayHubApplication
import com.example.updater.data.ReleaseFetchResult
import com.example.updater.download.DownloadResult
import com.example.updater.model.DiagnosticLevel
import java.util.concurrent.TimeUnit

class UpdateCheckWorker(
  appContext: Context,
  params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

  override suspend fun doWork(): Result {
    val app = applicationContext as? RelayHubApplication ?: return Result.failure()
    val manager = app.updateManager
    val settings = manager.settingsRepository.getCurrentSettings()

    if (!settings.autoCheckEnabled || settings.githubOwner.isBlank() || settings.githubRepo.isBlank()) {
      return Result.success()
    }

    val telemetry = manager.buildTelemetry.value
    manager.diagnostics.log(
      "WorkManager",
      DiagnosticLevel.INFO,
      "Running periodic background check",
      "Checking ${settings.githubOwner}/${settings.githubRepo} (${settings.channel.label}).",
    )

    return when (
      val fetchResult =
        manager.releaseRepository.fetchReleasesAndEvaluate(
          owner = settings.githubOwner,
          repo = settings.githubRepo,
          channel = settings.channel,
          installedVersionName = telemetry.versionName,
          installedVersionCode = telemetry.versionCode,
          deviceSdkInt = Build.VERSION.SDK_INT,
        )
    ) {
      is ReleaseFetchResult.Success -> {
        manager.settingsRepository.recordCheckResult(
          timestampMillis = System.currentTimeMillis(),
          latestVersionName = fetchResult.latestChannelRelease?.versionName,
          latestVersionCode = fetchResult.latestChannelRelease?.versionCode,
        )

        val update = fetchResult.compatibleUpdate
        if (update != null) {
          manager.notificationController.notifyUpdateAvailable(
            update,
            settings.notificationsEnabled,
          )
          val canAutoDownload =
            settings.autoDownloadEnabled &&
              (!settings.wifiOnly || manager.networkMonitor.isUnmeteredWifiConnected())

          if (canAutoDownload) {
            val dlRes =
              manager.downloader.downloadReleaseApk(update) { progress ->
                val pct =
                  if (progress.totalBytes > 0L) {
                    ((progress.downloadedBytes * 100L) / progress.totalBytes).toInt().coerceIn(0, 100)
                  } else 0
                manager.notificationController.notifyDownloading(
                  update,
                  pct,
                  settings.notificationsEnabled,
                )
              }
            when (dlRes) {
              is DownloadResult.Completed -> {
                val report =
                  manager.securityVerifier.verifyDownloadedApk(
                    dlRes.apkFile,
                    update.expectedSha256,
                  )
                if (report.isValid) {
                  manager.notificationController.notifyDownloadCompletedAndReady(
                    update,
                    settings.notificationsEnabled,
                  )
                } else {
                  runCatching { dlRes.apkFile.delete() }
                  manager.notificationController.notifyDownloadFailed(
                    update,
                    manager.securityVerifier.buildFailureSummary(report),
                    settings.notificationsEnabled,
                  )
                }
              }

              is DownloadResult.Failed -> {
                manager.notificationController.notifyDownloadFailed(
                  update,
                  dlRes.message,
                  settings.notificationsEnabled,
                )
                if (dlRes.isNetworkFailure && runAttemptCount < 3) {
                  return Result.retry()
                }
              }

              is DownloadResult.Paused -> Unit
            }
          }
        }
        Result.success()
      }

      is ReleaseFetchResult.RateLimited -> {
        // Do not aggressively retry when GitHub API rate limit is exhausted
        Result.success()
      }

      is ReleaseFetchResult.Failure -> {
        if (fetchResult.isNetworkError && runAttemptCount < 3) Result.retry()
        else Result.failure()
      }
    }
  }

  companion object {
    const val WORK_NAME = "relayhub_periodic_update_check"

    fun schedulePeriodic(context: Context, wifiOnly: Boolean) {
      val networkType =
        if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED
      val constraints =
        Constraints.Builder()
          .setRequiredNetworkType(networkType)
          .setRequiresBatteryNotLow(true)
          .build()

      val request =
        PeriodicWorkRequestBuilder<UpdateCheckWorker>(6, TimeUnit.HOURS)
          .setConstraints(constraints)
          .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
          .build()

      WorkManager.getInstance(context)
        .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    fun cancelPeriodic(context: Context) {
      WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }
  }
}
