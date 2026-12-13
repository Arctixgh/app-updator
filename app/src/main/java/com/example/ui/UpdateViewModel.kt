package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.RelayHubApplication
import com.example.updater.UpdateManager
import com.example.updater.UpdaterUiEffect
import com.example.updater.model.AppBuildTelemetry
import com.example.updater.model.CacheTelemetry
import com.example.updater.model.DiagnosticEvent
import com.example.updater.model.RateLimitInfo
import com.example.updater.model.ReleaseInfo
import com.example.updater.model.UpdateChannel
import com.example.updater.model.UpdateSettings
import com.example.updater.model.UpdateState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class RelayHubUiState(
  val settings: UpdateSettings =
    UpdateSettings(
      githubOwner = BuildConfig.DEFAULT_GITHUB_OWNER,
      githubRepo = BuildConfig.DEFAULT_GITHUB_REPO,
    ),
  val updateState: UpdateState = UpdateState.Idle,
  val releases: List<ReleaseInfo> = emptyList(),
  val rateLimit: RateLimitInfo? = null,
  val buildTelemetry: AppBuildTelemetry? = null,
  val cacheTelemetry: CacheTelemetry = CacheTelemetry(0L, 0, 0),
  val diagnosticEvents: List<DiagnosticEvent> = emptyList(),
  val networkSummary: String = "Checking…",
  val isUnmeteredWifi: Boolean = false,
  val hasNotificationPermission: Boolean = true,
  val selectedChangelogRelease: ReleaseInfo? = null,
)

class UpdateViewModel(application: Application) : AndroidViewModel(application) {

  private val manager: UpdateManager =
    (application as RelayHubApplication).updateManager

  private val selectedChangelog = MutableStateFlow<ReleaseInfo?>(null)
  private val networkRefreshTrigger = MutableStateFlow(0L)

  val uiEffects: SharedFlow<UpdaterUiEffect> = manager.uiEffects

  val uiState: StateFlow<RelayHubUiState> =
    combine(
      manager.settingsFlow,
      manager.updateState,
      manager.releasesFlow,
      manager.rateLimitFlow,
      manager.buildTelemetry,
      manager.cacheTelemetry,
      manager.diagnosticEventsFlow,
      selectedChangelog,
      networkRefreshTrigger,
    ) { values ->
      @Suppress("UNCHECKED_CAST")
      val settings = values[0] as UpdateSettings
      val updateState = values[1] as UpdateState
      val releases = values[2] as List<ReleaseInfo>
      val rateLimit = values[3] as RateLimitInfo?
      val telemetry = values[4] as AppBuildTelemetry
      val cache = values[5] as CacheTelemetry
      val events = values[6] as List<DiagnosticEvent>
      val changelog = values[7] as ReleaseInfo?

      RelayHubUiState(
        settings = settings,
        updateState = updateState,
        releases = releases,
        rateLimit = rateLimit,
        buildTelemetry = telemetry,
        cacheTelemetry = cache,
        diagnosticEvents = events,
        networkSummary = manager.networkMonitor.networkSummary(),
        isUnmeteredWifi = manager.networkMonitor.isUnmeteredWifiConnected(),
        hasNotificationPermission = manager.notificationController.hasNotificationPermission(),
        selectedChangelogRelease = changelog,
      )
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue = RelayHubUiState(),
    )

  fun refreshTelemetry() {
    manager.refreshSystemTelemetry()
    networkRefreshTrigger.value = System.currentTimeMillis()
  }

  fun checkForUpdatesNow() {
    refreshTelemetry()
    manager.checkForUpdates(force = true, triggerSource = "Manual")
  }

  fun startDownload(release: ReleaseInfo) {
    manager.startDownload(release, bypassWifiOnly = true)
  }

  fun pauseDownload() {
    manager.pauseDownload()
  }

  fun resumeDownload() {
    manager.resumeDownload()
  }

  fun cancelDownload() {
    manager.cancelDownload(deletePartialFile = true)
  }

  fun retryAction() {
    manager.retryCurrentOrLastRelease()
  }

  fun installReadyApk() {
    manager.installReadyApk()
  }

  fun openUnknownSourcesSettings() {
    manager.openUnknownAppSourcesSettings()
  }

  fun openChangelog(release: ReleaseInfo) {
    selectedChangelog.value = release
  }

  fun closeChangelog() {
    selectedChangelog.value = null
  }

  fun openLatestChangelog() {
    val current = uiState.value
    val target =
      when (val s = current.updateState) {
        is UpdateState.UpdateAvailable -> s.release
        is UpdateState.Downloading -> s.release
        is UpdateState.ReadyToInstall -> s.release
        is UpdateState.UpToDate -> s.latestRelease ?: current.releases.firstOrNull()
        else -> current.releases.firstOrNull()
      }
    if (target != null) {
      selectedChangelog.value = target
    }
  }

  fun saveGitHubRepository(owner: String, repo: String) {
    viewModelScope.launch {
      manager.saveGitHubRepository(owner, repo)
    }
  }

  fun resetGitHubRepository() {
    viewModelScope.launch {
      manager.resetGitHubRepository()
    }
  }

  fun setAutoCheck(enabled: Boolean) {
    viewModelScope.launch { manager.setAutoCheck(enabled) }
  }

  fun setAutoDownload(enabled: Boolean) {
    viewModelScope.launch { manager.setAutoDownload(enabled) }
  }

  fun setNotificationsEnabled(enabled: Boolean) {
    viewModelScope.launch { manager.setNotificationsEnabled(enabled) }
  }

  fun setWifiOnly(wifiOnly: Boolean) {
    viewModelScope.launch { manager.setWifiOnly(wifiOnly) }
  }

  fun setChannel(channel: UpdateChannel) {
    viewModelScope.launch { manager.setChannel(channel) }
  }

  fun clearCache() {
    manager.clearCache()
  }

  fun clearDiagnosticLogs() {
    manager.diagnostics.clear()
  }
}
