package com.example.updater.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import com.example.updater.model.UpdateChannel
import com.example.updater.model.UpdateSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.updateSettingsDataStore: DataStore<Preferences> by
  preferencesDataStore(name = "relayhub_update_settings")

class UpdateSettingsRepository(private val context: Context) {

  private object Keys {
    val GITHUB_OWNER = stringPreferencesKey("github_owner")
    val GITHUB_REPO = stringPreferencesKey("github_repo")
    val AUTO_CHECK = booleanPreferencesKey("auto_check_enabled")
    val AUTO_DOWNLOAD = booleanPreferencesKey("auto_download_enabled")
    val NOTIFICATIONS = booleanPreferencesKey("notifications_enabled")
    val WIFI_ONLY = booleanPreferencesKey("wifi_only")
    val CHANNEL = stringPreferencesKey("update_channel")
    val LAST_CHECK_TS = longPreferencesKey("last_check_timestamp")
    val LATEST_VERSION_NAME = stringPreferencesKey("latest_known_version_name")
    val LATEST_VERSION_CODE = longPreferencesKey("latest_known_version_code")
  }

  val settingsFlow: Flow<UpdateSettings> =
    context.updateSettingsDataStore.data.map { prefs ->
      val channelStr = prefs[Keys.CHANNEL] ?: UpdateChannel.STABLE.name
      val channel =
        runCatching { UpdateChannel.valueOf(channelStr) }.getOrDefault(UpdateChannel.STABLE)
      UpdateSettings(
        githubOwner = prefs[Keys.GITHUB_OWNER]?.takeIf { it.isNotBlank() }
          ?: BuildConfig.DEFAULT_GITHUB_OWNER,
        githubRepo = prefs[Keys.GITHUB_REPO]?.takeIf { it.isNotBlank() }
          ?: BuildConfig.DEFAULT_GITHUB_REPO,
        autoCheckEnabled = prefs[Keys.AUTO_CHECK] ?: true,
        autoDownloadEnabled = prefs[Keys.AUTO_DOWNLOAD] ?: false,
        notificationsEnabled = prefs[Keys.NOTIFICATIONS] ?: true,
        wifiOnly = prefs[Keys.WIFI_ONLY] ?: true,
        channel = channel,
        lastCheckTimestampMillis = prefs[Keys.LAST_CHECK_TS] ?: 0L,
        latestKnownVersionName = prefs[Keys.LATEST_VERSION_NAME],
        latestKnownVersionCode = prefs[Keys.LATEST_VERSION_CODE],
      )
    }

  suspend fun getCurrentSettings(): UpdateSettings = settingsFlow.first()

  suspend fun updateGitHubRepository(owner: String, repo: String) {
    context.updateSettingsDataStore.edit { prefs ->
      prefs[Keys.GITHUB_OWNER] = owner.trim()
      prefs[Keys.GITHUB_REPO] = repo.trim()
    }
  }

  suspend fun resetGitHubRepositoryToDefault() {
    context.updateSettingsDataStore.edit { prefs ->
      prefs.remove(Keys.GITHUB_OWNER)
      prefs.remove(Keys.GITHUB_REPO)
    }
  }

  suspend fun setAutoCheckEnabled(enabled: Boolean) {
    context.updateSettingsDataStore.edit { it[Keys.AUTO_CHECK] = enabled }
  }

  suspend fun setAutoDownloadEnabled(enabled: Boolean) {
    context.updateSettingsDataStore.edit { it[Keys.AUTO_DOWNLOAD] = enabled }
  }

  suspend fun setNotificationsEnabled(enabled: Boolean) {
    context.updateSettingsDataStore.edit { it[Keys.NOTIFICATIONS] = enabled }
  }

  suspend fun setWifiOnly(wifiOnly: Boolean) {
    context.updateSettingsDataStore.edit { it[Keys.WIFI_ONLY] = wifiOnly }
  }

  suspend fun setChannel(channel: UpdateChannel) {
    context.updateSettingsDataStore.edit { it[Keys.CHANNEL] = channel.name }
  }

  suspend fun recordCheckResult(
    timestampMillis: Long,
    latestVersionName: String?,
    latestVersionCode: Long?,
  ) {
    context.updateSettingsDataStore.edit { prefs ->
      prefs[Keys.LAST_CHECK_TS] = timestampMillis
      if (latestVersionName != null) {
        prefs[Keys.LATEST_VERSION_NAME] = latestVersionName
      }
      if (latestVersionCode != null) {
        prefs[Keys.LATEST_VERSION_CODE] = latestVersionCode
      }
    }
  }
}
