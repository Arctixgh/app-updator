package com.example.updater

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.os.Build
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.example.updater.data.GitHubReleaseRepository
import com.example.updater.data.ReleaseFetchResult
import com.example.updater.data.UpdateSettingsRepository
import com.example.updater.diagnostics.DiagnosticLogRepository
import com.example.updater.download.DownloadResult
import com.example.updater.download.NetworkMonitor
import com.example.updater.download.ResumableApkDownloader
import com.example.updater.install.InstallSessionStartResult
import com.example.updater.install.PackageInstallerEngine
import com.example.updater.model.AppBuildTelemetry
import com.example.updater.model.CacheTelemetry
import com.example.updater.model.DiagnosticEvent
import com.example.updater.model.DiagnosticLevel
import com.example.updater.model.RateLimitInfo
import com.example.updater.model.ReleaseInfo
import com.example.updater.model.UpdateChannel
import com.example.updater.model.UpdateErrorType
import com.example.updater.model.UpdateSettings
import com.example.updater.model.UpdateState
import com.example.updater.notifications.UpdateNotificationController
import com.example.updater.security.ApkSecurityVerifier
import com.example.updater.worker.UpdateCheckWorker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

sealed interface UpdaterUiEffect {
  data class LaunchInstallConfirmation(val intent: Intent) : UpdaterUiEffect

  data class OpenUnknownSourcesSettings(val intent: Intent) : UpdaterUiEffect
}

class UpdateManager(
  private val context: Context,
  val settingsRepository: UpdateSettingsRepository,
  val releaseRepository: GitHubReleaseRepository,
  val downloader: ResumableApkDownloader,
  val securityVerifier: ApkSecurityVerifier,
  val installerEngine: PackageInstallerEngine,
  val notificationController: UpdateNotificationController,
  val networkMonitor: NetworkMonitor,
  val diagnostics: DiagnosticLogRepository,
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

  val settingsFlow: Flow<UpdateSettings> = settingsRepository.settingsFlow
  val releasesFlow: StateFlow<List<ReleaseInfo>> = releaseRepository.releases
  val rateLimitFlow: StateFlow<RateLimitInfo?> = releaseRepository.rateLimit
  val diagnosticEventsFlow: StateFlow<List<DiagnosticEvent>> = diagnostics.events

  private val _updateState = MutableStateFlow<UpdateState>(UpdateState.Idle)
  val updateState: StateFlow<UpdateState> = _updateState.asStateFlow()

  private val _buildTelemetry = MutableStateFlow(readBuildTelemetry())
  val buildTelemetry: StateFlow<AppBuildTelemetry> = _buildTelemetry.asStateFlow()

  private val _cacheTelemetry = MutableStateFlow(downloader.getCacheTelemetry())
  val cacheTelemetry: StateFlow<CacheTelemetry> = _cacheTelemetry.asStateFlow()

  private val _uiEffects = MutableSharedFlow<UpdaterUiEffect>(extraBufferCapacity = 8)
  val uiEffects: SharedFlow<UpdaterUiEffect> = _uiEffects.asSharedFlow()

  private var checkJob: Job? = null
  private var downloadJob: Job? = null
  private var lastTrackedRelease: ReleaseInfo? = null
  private var lastCheckAttemptElapsedMs: Long = 0L

  private val foregroundObserver =
    object : DefaultLifecycleObserver {
      override fun onStart(owner: LifecycleOwner) {
        refreshSystemTelemetry()
        scope.launch {
          val settings = settingsRepository.getCurrentSettings()
          val now = android.os.SystemClock.elapsedRealtime()
          val cooldownElapsed =
            lastCheckAttemptElapsedMs == 0L || (now - lastCheckAttemptElapsedMs) >= FOREGROUND_CHECK_COOLDOWN_MS
          if (settings.autoCheckEnabled && cooldownElapsed) {
            checkForUpdates(force = false, triggerSource = "Foreground")
          }
        }
      }
    }

  fun initializeLifecycleAndScheduler() {
    ProcessLifecycleOwner.get().lifecycle.addObserver(foregroundObserver)
    scope.launch {
      val settings = settingsRepository.getCurrentSettings()
      syncBackgroundSchedule(settings)
      if (settings.autoCheckEnabled) {
        checkForUpdates(force = false, triggerSource = "App Launch")
      }
    }
  }

  fun refreshSystemTelemetry() {
    _buildTelemetry.value = readBuildTelemetry()
    _cacheTelemetry.value = downloader.getCacheTelemetry()
  }

  suspend fun syncBackgroundSchedule(settings: UpdateSettings) {
    if (settings.autoCheckEnabled) {
      UpdateCheckWorker.schedulePeriodic(context, wifiOnly = settings.wifiOnly)
      diagnostics.log(
        "Scheduler",
        DiagnosticLevel.INFO,
        "Periodic background checks active",
        "WorkManager interval: 6h (Wi-Fi only: ${settings.wifiOnly}).",
      )
    } else {
      UpdateCheckWorker.cancelPeriodic(context)
      diagnostics.log(
        "Scheduler",
        DiagnosticLevel.INFO,
        "Periodic background checks paused",
        "Automatic update checking is turned off.",
      )
    }
  }

  fun checkForUpdates(force: Boolean = true, triggerSource: String = "Manual") {
    val current = _updateState.value
    if (
      current is UpdateState.Checking ||
        current is UpdateState.Downloading ||
        current is UpdateState.Verifying ||
        current is UpdateState.Installing
    ) {
      return
    }
    if (!force && checkJob?.isActive == true) return

    checkJob?.cancel()
    checkJob =
      scope.launch {
        lastCheckAttemptElapsedMs = android.os.SystemClock.elapsedRealtime()
        val settings = settingsRepository.getCurrentSettings()
        val telemetry = readBuildTelemetry()
        _buildTelemetry.value = telemetry

        if (settings.githubOwner.isBlank() || settings.githubRepo.isBlank()) {
          diagnostics.log(
            "Updater",
            DiagnosticLevel.INFO,
            "GitHub source not configured",
            "Set a GitHub owner and repository in Settings to check for updates.",
          )
          _updateState.value = UpdateState.NotConfigured
          return@launch
        }

        _updateState.value = UpdateState.Checking

        diagnostics.log(
          "Updater",
          DiagnosticLevel.INFO,
          "Checking for updates ($triggerSource)",
          "Target: ${settings.githubOwner}/${settings.githubRepo}, Channel: ${settings.channel.label}, Installed: v${telemetry.versionName} (${telemetry.versionCode}).",
        )

        val result =
          releaseRepository.fetchReleasesAndEvaluate(
            owner = settings.githubOwner,
            repo = settings.githubRepo,
            channel = settings.channel,
            installedVersionName = telemetry.versionName,
            installedVersionCode = telemetry.versionCode,
            deviceSdkInt = Build.VERSION.SDK_INT,
          )

        val now = System.currentTimeMillis()
        when (result) {
          is ReleaseFetchResult.Success -> {
            settingsRepository.recordCheckResult(
              timestampMillis = now,
              latestVersionName = result.latestChannelRelease?.versionName,
              latestVersionCode = result.latestChannelRelease?.versionCode,
            )
            val update = result.compatibleUpdate
            if (update == null) {
              downloader.cleanupStaleFiles(keepVersionCode = null)
              refreshSystemTelemetry()
              _updateState.value = UpdateState.UpToDate(now, result.latestChannelRelease)
              return@launch
            }

            lastTrackedRelease = update
            downloader.cleanupStaleFiles(keepVersionCode = update.versionCode)

            // If APK is already downloaded and passes security verification, mark ReadyToInstall
            val cachedApk = downloader.targetApkFile(update)
            if (cachedApk.exists() && cachedApk.length() > 0L) {
              val cachedReport =
                securityVerifier.verifyDownloadedApk(cachedApk, update.expectedSha256)
              if (cachedReport.isValid) {
                refreshSystemTelemetry()
                _updateState.value = UpdateState.ReadyToInstall(update, cachedApk, cachedReport)
                notificationController.notifyDownloadCompletedAndReady(
                  update,
                  settings.notificationsEnabled,
                )
                return@launch
              } else {
                cachedApk.delete()
              }
            }

            notificationController.notifyUpdateAvailable(update, settings.notificationsEnabled)

            if (settings.autoDownloadEnabled) {
              val networkOk =
                !settings.wifiOnly || networkMonitor.isUnmeteredWifiConnected()
              if (networkOk) {
                startDownloadInternal(update, settings.notificationsEnabled)
              } else {
                diagnostics.log(
                  "Downloader",
                  DiagnosticLevel.INFO,
                  "Auto-download deferred",
                  "Waiting for unmetered Wi-Fi (${networkMonitor.networkSummary()}).",
                )
                _updateState.value = UpdateState.UpdateAvailable(update, waitingForWifi = true)
              }
            } else {
              _updateState.value = UpdateState.UpdateAvailable(update, waitingForWifi = false)
            }
          }

          is ReleaseFetchResult.RateLimited -> {
            _updateState.value =
              UpdateState.Error(
                type = UpdateErrorType.RATE_LIMITED,
                message = result.message,
                recoverable = true,
              )
          }

          is ReleaseFetchResult.Failure -> {
            val type =
              if (result.isNetworkError) UpdateErrorType.NETWORK
              else UpdateErrorType.INVALID_CONFIG
            _updateState.value =
              UpdateState.Error(type = type, message = result.message, recoverable = true)
          }
        }
      }
  }

  fun startDownload(release: ReleaseInfo, bypassWifiOnly: Boolean = true) {
    scope.launch {
      val settings = settingsRepository.getCurrentSettings()
      if (!bypassWifiOnly && settings.wifiOnly && !networkMonitor.isUnmeteredWifiConnected()) {
        _updateState.value = UpdateState.UpdateAvailable(release, waitingForWifi = true)
        return@launch
      }
      startDownloadInternal(release, settings.notificationsEnabled)
    }
  }

  private fun startDownloadInternal(release: ReleaseInfo, notificationsEnabled: Boolean) {
    if (downloadJob?.isActive == true) return
    lastTrackedRelease = release
    downloadJob =
      scope.launch {
        val partialLen =
          downloader.partialApkFile(release).takeIf { it.exists() }?.length() ?: 0L
        _updateState.value =
          UpdateState.Downloading(
            release = release,
            downloadedBytes = partialLen,
            totalBytes = release.apkAsset?.sizeBytes ?: 0L,
            speedBytesPerSec = 0L,
            isPaused = false,
          )

        var lastNotifiedPercent = -1
        var lastNotifyTime = 0L

        try {
          val result =
            downloader.downloadReleaseApk(release) { progress ->
              val downloadingState =
                UpdateState.Downloading(
                  release = release,
                  downloadedBytes = progress.downloadedBytes,
                  totalBytes = progress.totalBytes,
                  speedBytesPerSec = progress.speedBytesPerSec,
                  isPaused = false,
                )
              _updateState.value = downloadingState

              val now = System.currentTimeMillis()
              val pct = downloadingState.progressPercent
              if (pct != lastNotifiedPercent && (now - lastNotifyTime >= 600L || pct == 100)) {
                lastNotifiedPercent = pct
                lastNotifyTime = now
                notificationController.notifyDownloading(release, pct, notificationsEnabled)
              }
            }

          refreshSystemTelemetry()
          when (result) {
            is DownloadResult.Completed -> {
              verifyAndPrepareInstall(release, result.apkFile, notificationsEnabled)
            }

            is DownloadResult.Paused -> {
              _updateState.value =
                UpdateState.Downloading(
                  release = release,
                  downloadedBytes = result.downloadedBytes,
                  totalBytes = result.totalBytes,
                  speedBytesPerSec = 0L,
                  isPaused = true,
                )
              notificationController.cancelProgressNotification()
            }

            is DownloadResult.Failed -> {
              notificationController.notifyDownloadFailed(
                release,
                result.message,
                notificationsEnabled,
              )
              _updateState.value =
                UpdateState.Error(
                  type =
                    if (result.isNetworkFailure) UpdateErrorType.NETWORK
                    else UpdateErrorType.STORAGE,
                  message = result.message,
                  release = release,
                  recoverable = true,
                )
            }
          }
        } catch (_: CancellationException) {
          refreshSystemTelemetry()
        }
      }
  }

  private suspend fun verifyAndPrepareInstall(
    release: ReleaseInfo,
    apkFile: File,
    notificationsEnabled: Boolean,
  ) {
    _updateState.value = UpdateState.Verifying(release)
    val report = securityVerifier.verifyDownloadedApk(apkFile, release.expectedSha256)
    if (report.isValid) {
      _updateState.value = UpdateState.ReadyToInstall(release, apkFile, report)
      notificationController.notifyDownloadCompletedAndReady(release, notificationsEnabled)
    } else {
      // Never retain or install an APK that failed integrity or signature verification
      runCatching { apkFile.delete() }
      refreshSystemTelemetry()
      val summary = securityVerifier.buildFailureSummary(report)
      notificationController.notifyDownloadFailed(
        release,
        "Security verification failed: $summary",
        notificationsEnabled,
      )
      _updateState.value =
        UpdateState.Error(
          type = UpdateErrorType.SECURITY_VERIFICATION,
          message = summary,
          release = release,
          verificationReport = report,
          recoverable = true,
        )
    }
  }

  fun pauseDownload() {
    val current = _updateState.value as? UpdateState.Downloading ?: return
    downloadJob?.cancel()
    downloadJob = null
    notificationController.cancelProgressNotification()
    _updateState.value = current.copy(isPaused = true, speedBytesPerSec = 0L)
    refreshSystemTelemetry()
  }

  fun resumeDownload() {
    val current = _updateState.value as? UpdateState.Downloading ?: return
    if (!current.isPaused) return
    startDownload(current.release, bypassWifiOnly = true)
  }

  fun cancelDownload(deletePartialFile: Boolean = true) {
    val currentRelease =
      when (val s = _updateState.value) {
        is UpdateState.Downloading -> s.release
        else -> lastTrackedRelease
      }
    downloadJob?.cancel()
    downloadJob = null
    notificationController.cancelProgressNotification()
    if (deletePartialFile && currentRelease != null) {
      downloader.cleanupForRelease(currentRelease)
    }
    refreshSystemTelemetry()
    _updateState.value =
      if (currentRelease != null) UpdateState.UpdateAvailable(currentRelease)
      else UpdateState.Idle
  }

  fun retryCurrentOrLastRelease() {
    val targetRelease =
      when (val s = _updateState.value) {
        is UpdateState.Error -> s.release ?: lastTrackedRelease
        is UpdateState.Downloading -> s.release
        is UpdateState.UpdateAvailable -> s.release
        else -> lastTrackedRelease
      }
    if (targetRelease != null) {
      startDownload(targetRelease, bypassWifiOnly = true)
    } else {
      checkForUpdates(force = true, triggerSource = "Retry")
    }
  }

  fun installReadyApk() {
    val (release, apkFile) =
      when (val s = _updateState.value) {
        is UpdateState.ReadyToInstall -> s.release to s.apkFile
        is UpdateState.InstallCancelled -> {
          val r = s.release
          val f = s.apkFile
          if (r != null && f != null) r to f else return
        }
        else -> return
      }

    scope.launch {
      if (!installerEngine.canRequestPackageInstalls()) {
        val intent = installerEngine.createUnknownSourcesSettingsIntent()
        _uiEffects.tryEmit(UpdaterUiEffect.OpenUnknownSourcesSettings(intent))
        return@launch
      }

      // Re-verify right before handoff to PackageInstaller
      val recheck = securityVerifier.verifyDownloadedApk(apkFile, release.expectedSha256)
      if (!recheck.isValid) {
        runCatching { apkFile.delete() }
        _updateState.value =
          UpdateState.Error(
            type = UpdateErrorType.SECURITY_VERIFICATION,
            message = securityVerifier.buildFailureSummary(recheck),
            release = release,
            verificationReport = recheck,
          )
        return@launch
      }

      _updateState.value = UpdateState.Installing(release)
      when (val startRes = installerEngine.startInstallSession(apkFile, release)) {
        is InstallSessionStartResult.Submitted -> Unit
        is InstallSessionStartResult.UnknownSourcesPermissionRequired -> {
          _updateState.value = UpdateState.ReadyToInstall(release, apkFile, recheck)
          _uiEffects.tryEmit(
            UpdaterUiEffect.OpenUnknownSourcesSettings(
              installerEngine.createUnknownSourcesSettingsIntent()
            )
          )
        }
        is InstallSessionStartResult.Failed -> {
          _updateState.value =
            UpdateState.Error(
              type = UpdateErrorType.INSTALL_FAILED,
              message = startRes.message,
              release = release,
            )
        }
      }
    }
  }

  fun openUnknownAppSourcesSettings() {
    _uiEffects.tryEmit(
      UpdaterUiEffect.OpenUnknownSourcesSettings(
        installerEngine.createUnknownSourcesSettingsIntent()
      )
    )
  }

  fun onSystemInstallConfirmationRequired(confirmIntent: Intent) {
    diagnostics.log(
      "Installer",
      DiagnosticLevel.INFO,
      "System confirmation requested",
      "Launching Android package installation confirmation dialog.",
    )
    val emitted = _uiEffects.tryEmit(UpdaterUiEffect.LaunchInstallConfirmation(confirmIntent))
    if (!emitted) {
      runCatching {
        confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(confirmIntent)
      }
    }
  }

  fun onInstallSucceeded() {
    val release =
      when (val s = _updateState.value) {
        is UpdateState.Installing -> s.release
        else -> lastTrackedRelease
      }
    diagnostics.log(
      "Installer",
      DiagnosticLevel.SUCCESS,
      "Installation confirmed by Android",
      "PackageInstaller reported STATUS_SUCCESS for ${release?.tagName ?: "update"}.",
    )
    downloader.cleanupAllUpdatesCache()
    refreshSystemTelemetry()
    _updateState.value = UpdateState.Installed(release)
    scope.launch {
      val settings = settingsRepository.getCurrentSettings()
      notificationController.notifyInstallResult(
        success = true,
        cancelled = false,
        release = release,
        detail = "RelayHub has been updated to the latest release.",
        enabled = settings.notificationsEnabled,
      )
    }
  }

  fun onInstallCancelled(reason: String) {
    val release =
      when (val s = _updateState.value) {
        is UpdateState.Installing -> s.release
        else -> lastTrackedRelease
      }
    val apkFile = release?.let { downloader.targetApkFile(it) }?.takeIf { it.exists() }
    diagnostics.log(
      "Installer",
      DiagnosticLevel.WARNING,
      "Installation cancelled",
      reason,
    )
    _updateState.value = UpdateState.InstallCancelled(release, apkFile)
    scope.launch {
      val settings = settingsRepository.getCurrentSettings()
      notificationController.notifyInstallResult(
        success = false,
        cancelled = true,
        release = release,
        detail = reason,
        enabled = settings.notificationsEnabled,
      )
    }
  }

  fun onInstallFailed(reason: String) {
    val release =
      when (val s = _updateState.value) {
        is UpdateState.Installing -> s.release
        else -> lastTrackedRelease
      }
    diagnostics.log(
      "Installer",
      DiagnosticLevel.ERROR,
      "Installation failed",
      reason,
    )
    _updateState.value =
      UpdateState.Error(
        type = UpdateErrorType.INSTALL_FAILED,
        message = reason,
        release = release,
        recoverable = true,
      )
    scope.launch {
      val settings = settingsRepository.getCurrentSettings()
      notificationController.notifyInstallResult(
        success = false,
        cancelled = false,
        release = release,
        detail = reason,
        enabled = settings.notificationsEnabled,
      )
    }
  }

  fun clearCache() {
    downloader.cleanupAllUpdatesCache()
    refreshSystemTelemetry()
    val current = _updateState.value
    if (current is UpdateState.ReadyToInstall || current is UpdateState.InstallCancelled) {
      lastTrackedRelease?.let {
        _updateState.value = UpdateState.UpdateAvailable(it)
      } ?: run { _updateState.value = UpdateState.Idle }
    }
  }

  suspend fun saveGitHubRepository(owner: String, repo: String) {
    settingsRepository.updateGitHubRepository(owner, repo)
    diagnostics.log(
      "Settings",
      DiagnosticLevel.INFO,
      "Updated GitHub source",
      "Repository target set to ${owner.trim()}/${repo.trim()}.",
    )
    checkForUpdates(force = true, triggerSource = "Repo Updated")
  }

  suspend fun resetGitHubRepository() {
    settingsRepository.resetGitHubRepositoryToDefault()
    val settings = settingsRepository.getCurrentSettings()
    if (settings.githubOwner.isBlank() || settings.githubRepo.isBlank()) {
      diagnostics.log(
        "Settings",
        DiagnosticLevel.INFO,
        "Cleared GitHub source",
        "No BuildConfig default configured; waiting for repository input.",
      )
      _updateState.value = UpdateState.NotConfigured
    } else {
      diagnostics.log(
        "Settings",
        DiagnosticLevel.INFO,
        "Reset GitHub source",
        "Restored BuildConfig default: ${settings.githubOwner}/${settings.githubRepo}.",
      )
      checkForUpdates(force = true, triggerSource = "Repo Reset")
    }
  }

  suspend fun setAutoCheck(enabled: Boolean) {
    settingsRepository.setAutoCheckEnabled(enabled)
    syncBackgroundSchedule(settingsRepository.getCurrentSettings())
  }

  suspend fun setAutoDownload(enabled: Boolean) {
    settingsRepository.setAutoDownloadEnabled(enabled)
  }

  suspend fun setNotificationsEnabled(enabled: Boolean) {
    settingsRepository.setNotificationsEnabled(enabled)
    if (!enabled) {
      notificationController.cancelProgressNotification()
    }
  }

  suspend fun setWifiOnly(wifiOnly: Boolean) {
    settingsRepository.setWifiOnly(wifiOnly)
    syncBackgroundSchedule(settingsRepository.getCurrentSettings())
  }

  suspend fun setChannel(channel: UpdateChannel) {
    settingsRepository.setChannel(channel)
    diagnostics.log(
      "Settings",
      DiagnosticLevel.INFO,
      "Switched update channel",
      "Active release channel: ${channel.label}.",
    )
    checkForUpdates(force = true, triggerSource = "Channel Switch")
  }

  @Suppress("DEPRECATION")
  private fun readBuildTelemetry(): AppBuildTelemetry {
    val pm = context.packageManager
    val info: PackageInfo =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        pm.getPackageInfo(context.packageName, PackageManagerCompatFlags)
      } else {
        pm.getPackageInfo(context.packageName, 0)
      }
    val versionCode =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode
      else info.versionCode.toLong()
    val minSdk =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
        info.applicationInfo?.minSdkVersion ?: 24
      } else {
        24
      }
    val targetSdk = info.applicationInfo?.targetSdkVersion ?: 36
    return AppBuildTelemetry(
      packageName = context.packageName,
      versionName = info.versionName ?: "1.0.0",
      versionCode = versionCode,
      signingCertSha256 = securityVerifier.getInstalledSigningCertFingerprint(),
      canRequestPackageInstalls = installerEngine.canRequestPackageInstalls(),
      minSdk = minSdk,
      targetSdk = targetSdk,
    )
  }

  companion object {
    private const val FOREGROUND_CHECK_COOLDOWN_MS = 3 * 60 * 1000L
    private val PackageManagerCompatFlags =
      android.content.pm.PackageManager.PackageInfoFlags.of(0L)
  }
}
