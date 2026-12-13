package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.ui.RelayHubUiState
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.MonoFontFamily
import com.example.updater.model.UpdateChannel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
  uiState: RelayHubUiState,
  onSaveRepository: (owner: String, repo: String) -> Unit,
  onResetRepository: () -> Unit,
  onToggleAutoCheck: (Boolean) -> Unit,
  onToggleAutoDownload: (Boolean) -> Unit,
  onToggleNotifications: (Boolean) -> Unit,
  onToggleWifiOnly: (Boolean) -> Unit,
  onSelectChannel: (UpdateChannel) -> Unit,
  onCheckNow: () -> Unit,
  onViewLatestChangelog: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val settings = uiState.settings
  val telemetry = uiState.buildTelemetry

  var ownerInput by rememberSaveable { mutableStateOf(settings.githubOwner) }
  var repoInput by rememberSaveable { mutableStateOf(settings.githubRepo) }

  LaunchedEffect(settings.githubOwner, settings.githubRepo) {
    ownerInput = settings.githubOwner
    repoInput = settings.githubRepo
  }

  val repoInputsValid =
    ownerInput.isNotBlank() &&
      repoInput.isNotBlank() &&
      !ownerInput.contains("/") &&
      !repoInput.contains("/")

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    item {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
          imageVector = Icons.Outlined.Settings,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.width(10.dp))
        Text("Update Settings", style = MaterialTheme.typography.headlineMedium)
      }
    }

    // Target GitHub Repository
    item {
      SettingsCard(title = "GitHub Releases Source") {
        val endpointOwner = ownerInput.trim().ifBlank { "<owner>" }
        val endpointRepo = repoInput.trim().ifBlank { "<repo>" }
        Text(
          text = "HTTPS API Endpoint: https://api.github.com/repos/$endpointOwner/$endpointRepo/releases",
          style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          OutlinedTextField(
            value = ownerInput,
            onValueChange = { ownerInput = it },
            label = { Text("GitHub Owner") },
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("github_owner_input"),
          )
          OutlinedTextField(
            value = repoInput,
            onValueChange = { repoInput = it },
            label = { Text("Repository") },
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("github_repo_input"),
          )
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Button(
            onClick = { onSaveRepository(ownerInput, repoInput) },
            enabled = repoInputsValid,
            modifier = Modifier.weight(1f).testTag("save_repo_button"),
          ) {
            Text("Save & Check")
          }
          OutlinedButton(
            onClick = onResetRepository,
            modifier = Modifier.testTag("reset_repo_button"),
          ) {
            Text(if (BuildConfig.DEFAULT_GITHUB_OWNER.isNotBlank()) "Default" else "Clear")
          }
        }
        val defaultSummary =
          if (BuildConfig.DEFAULT_GITHUB_OWNER.isNotBlank() && BuildConfig.DEFAULT_GITHUB_REPO.isNotBlank()) {
            "${BuildConfig.DEFAULT_GITHUB_OWNER}/${BuildConfig.DEFAULT_GITHUB_REPO}"
          } else {
            "Set via GITHUB_REPOSITORY at CI build or configured above"
          }
        Text(
          text = "BuildConfig default: $defaultSummary",
          style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    // Automation & Network Preferences
    item {
      SettingsCard(title = "Automation & Network Policy") {
        SettingsSwitchRow(
          title = "Automatic update checking",
          subtitle = "Check on launch, foreground resume, and every 6 hours via WorkManager",
          checked = settings.autoCheckEnabled,
          onCheckedChange = onToggleAutoCheck,
          testTag = "switch_auto_check",
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        SettingsSwitchRow(
          title = "Automatic APK downloading",
          subtitle = "Download new verified releases in the background automatically",
          checked = settings.autoDownloadEnabled,
          onCheckedChange = onToggleAutoDownload,
          testTag = "switch_auto_download",
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        SettingsSwitchRow(
          title = "Download using Wi-Fi only",
          subtitle = "Defer automatic downloads on cellular or metered networks",
          checked = settings.wifiOnly,
          onCheckedChange = onToggleWifiOnly,
          testTag = "switch_wifi_only",
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        SettingsSwitchRow(
          title = "Update notifications",
          subtitle = "Show status notifications for new releases, downloads, and install results",
          checked = settings.notificationsEnabled,
          onCheckedChange = onToggleNotifications,
          testTag = "switch_notifications",
        )
      }
    }

    // Update Channel
    item {
      SettingsCard(title = "Release Channel") {
        Text(
          text = "Select Stable for production releases or Beta to include prerelease builds.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
          UpdateChannel.entries.forEachIndexed { index, channel ->
            SegmentedButton(
              selected = settings.channel == channel,
              onClick = { onSelectChannel(channel) },
              shape =
                SegmentedButtonDefaults.itemShape(
                  index = index,
                  count = UpdateChannel.entries.size,
                ),
              modifier = Modifier.testTag("channel_${channel.name.lowercase()}"),
            ) {
              Text(channel.label)
            }
          }
        }
      }
    }

    // Version & Quick Actions
    item {
      SettingsCard(title = "Version & Release Info") {
        VersionInfoRow(
          label = "Current installed version",
          value = "v${telemetry?.versionName ?: "1.0.0"} (code ${telemetry?.versionCode ?: 1})",
        )
        VersionInfoRow(
          label = "Latest available version",
          value =
            if (settings.latestKnownVersionName != null) {
              "v${settings.latestKnownVersionName} (code ${settings.latestKnownVersionCode ?: "?"})"
            } else {
              "Unknown"
            },
        )
        VersionInfoRow(
          label = "Last update check",
          value = formatTimestamp(settings.lastCheckTimestampMillis),
        )

        Spacer(Modifier.height(4.dp))

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Button(
            onClick = onCheckNow,
            modifier = Modifier.weight(1f).testTag("settings_check_now_button"),
          ) {
            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Check Now")
          }
          OutlinedButton(
            onClick = onViewLatestChangelog,
            enabled = uiState.releases.isNotEmpty(),
            modifier = Modifier.weight(1f).testTag("settings_view_changelog_button"),
          ) {
            Icon(
              Icons.Outlined.Description,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text("Changelog")
          }
        }
      }
    }
  }
}

@Composable
private fun SettingsCard(
  title: String,
  content: @Composable () -> Unit,
) {
  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(title, style = MaterialTheme.typography.titleMedium)
      content()
    }
  }
}

@Composable
private fun SettingsSwitchRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  testTag: String,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
      Text(title, style = MaterialTheme.typography.titleSmall)
      Spacer(Modifier.height(2.dp))
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      modifier = Modifier.testTag(testTag),
    )
  }
}

@Composable
private fun VersionInfoRow(label: String, value: String) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(
      text = value,
      style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
      color = MaterialTheme.colorScheme.onSurface,
    )
  }
}
