package com.example

import android.app.Application
import com.example.updater.UpdateManager
import com.example.updater.data.GitHubApiFactory
import com.example.updater.data.GitHubReleaseRepository
import com.example.updater.data.UpdateSettingsRepository
import com.example.updater.diagnostics.DiagnosticLogRepository
import com.example.updater.download.NetworkMonitor
import com.example.updater.download.ResumableApkDownloader
import com.example.updater.install.PackageInstallerEngine
import com.example.updater.notifications.UpdateNotificationController
import com.example.updater.security.ApkSecurityVerifier

class RelayHubApplication : Application() {

  lateinit var updateManager: UpdateManager
    private set

  override fun onCreate() {
    super.onCreate()
    val diagnostics = DiagnosticLogRepository()
    val okHttpClient = GitHubApiFactory.createOkHttpClient(enableDebugLogging = BuildConfig.DEBUG)
    val api = GitHubApiFactory.createApi(okHttpClient)

    val settingsRepository = UpdateSettingsRepository(this)
    val releaseRepository = GitHubReleaseRepository(api, diagnostics)
    val downloader = ResumableApkDownloader(this, okHttpClient, diagnostics)
    val securityVerifier = ApkSecurityVerifier(this, diagnostics)
    val installerEngine = PackageInstallerEngine(this, diagnostics)
    val notificationController = UpdateNotificationController(this)
    val networkMonitor = NetworkMonitor(this)

    updateManager =
      UpdateManager(
        context = this,
        settingsRepository = settingsRepository,
        releaseRepository = releaseRepository,
        downloader = downloader,
        securityVerifier = securityVerifier,
        installerEngine = installerEngine,
        notificationController = notificationController,
        networkMonitor = networkMonitor,
        diagnostics = diagnostics,
      )

    updateManager.initializeLifecycleAndScheduler()
  }
}
