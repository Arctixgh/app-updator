package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.RelayHubUiState
import com.example.ui.components.StatusPill
import com.example.ui.components.VerificationChecklistCard
import com.example.ui.components.formatBytes
import com.example.ui.components.formatSpeed
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.LocalRelayStatusColors
import com.example.ui.theme.MonoFontFamily
import com.example.updater.model.ReleaseInfo
import com.example.updater.model.UpdateState

@Composable
fun HubScreen(
  uiState: RelayHubUiState,
  onCheckNow: () -> Unit,
  onDownload: (ReleaseInfo) -> Unit,
  onPauseDownload: () -> Unit,
  onResumeDownload: () -> Unit,
  onCancelDownload: () -> Unit,
  onRetry: () -> Unit,
  onInstall: () -> Unit,
  onOpenUnknownSourcesSettings: () -> Unit,
  onViewChangelog: (ReleaseInfo) -> Unit,
  onRequestNotificationPermission: () -> Unit,
  onConfigureRepository: () -> Unit,
  modifier: Modifier = Modifier,
) {
  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    item {
      HeroHubBanner(uiState = uiState)
    }

    if (!uiState.hasNotificationPermission && uiState.settings.notificationsEnabled) {
      item {
        NotificationPermissionBanner(onEnable = onRequestNotificationPermission)
      }
    }

    item {
      UpdateStatusActionCard(
        uiState = uiState,
        onCheckNow = onCheckNow,
        onDownload = onDownload,
        onPauseDownload = onPauseDownload,
        onResumeDownload = onResumeDownload,
        onCancelDownload = onCancelDownload,
        onRetry = onRetry,
        onInstall = onInstall,
        onOpenUnknownSourcesSettings = onOpenUnknownSourcesSettings,
        onViewChangelog = onViewChangelog,
        onConfigureRepository = onConfigureRepository,
      )
    }

    item {
      Text(
        text = "Installed Build & Security Telemetry",
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onBackground,
      )
    }

    item {
      BuildTelemetryGrid(uiState = uiState)
    }
  }
}

@Composable
private fun HeroHubBanner(uiState: RelayHubUiState) {
  val telemetry = uiState.buildTelemetry
  Card(
    modifier = Modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.large,
    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
  ) {
    Box(modifier = Modifier.fillMaxWidth().height(168.dp)) {
      Image(
        painter = painterResource(id = R.drawable.img_release_hero_1797183790562),
        contentDescription = "RelayHub release hub banner",
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
      )
      Box(
        modifier =
          Modifier
            .fillMaxSize()
            .background(
              Brush.verticalGradient(
                colors =
                  listOf(
                    Color(0xCC0F172A),
                    Color(0xE60F172A),
                  )
              )
            )
      )
      Column(
        modifier = Modifier.fillMaxSize().padding(18.dp),
        verticalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          StatusPill(
            text = "${uiState.settings.channel.label} Channel",
            containerColor = Color(0x3360A5FA),
            contentColor = Color(0xFFDBEAFE),
            icon = Icons.Filled.Security,
          )
          Text(
            text =
              "v${telemetry?.versionName ?: "1.0.0"} (${telemetry?.versionCode ?: 1})",
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
            color = Color(0xFFE2E8F0),
          )
        }

        Column {
          Text(
            text = "RelayHub Release Center",
            style = MaterialTheme.typography.headlineMedium,
            color = Color.White,
          )
          Spacer(modifier = Modifier.height(4.dp))
          val repoDisplay =
            if (uiState.settings.githubOwner.isNotBlank() && uiState.settings.githubRepo.isNotBlank()) {
              "${uiState.settings.githubOwner}/${uiState.settings.githubRepo}"
            } else {
              "Not configured (set in Settings)"
            }
          Text(
            text = "Source: $repoDisplay",
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
            color = Color(0xFFCBD5E1),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}

@Composable
private fun NotificationPermissionBanner(onEnable: () -> Unit) {
  val statusColors = LocalRelayStatusColors.current
  Surface(
    shape = MaterialTheme.shapes.medium,
    color = statusColors.warningContainer,
    contentColor = statusColors.onWarningContainer,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.padding(14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.weight(1f),
      ) {
        Icon(
          imageVector = Icons.Outlined.NotificationsActive,
          contentDescription = null,
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
          text = "Allow notifications to receive alerts when background updates are ready.",
          style = MaterialTheme.typography.bodySmall,
        )
      }
      TextButton(
        onClick = onEnable,
        modifier = Modifier.testTag("grant_notifications_button"),
      ) {
        Text("Allow")
      }
    }
  }
}

@Composable
private fun UpdateStatusActionCard(
  uiState: RelayHubUiState,
  onCheckNow: () -> Unit,
  onDownload: (ReleaseInfo) -> Unit,
  onPauseDownload: () -> Unit,
  onResumeDownload: () -> Unit,
  onCancelDownload: () -> Unit,
  onRetry: () -> Unit,
  onInstall: () -> Unit,
  onOpenUnknownSourcesSettings: () -> Unit,
  onViewChangelog: (ReleaseInfo) -> Unit,
  onConfigureRepository: () -> Unit,
) {
  val statusColors = LocalRelayStatusColors.current
  val canInstall = uiState.buildTelemetry?.canRequestPackageInstalls == true

  Card(
    modifier = Modifier.fillMaxWidth().testTag("update_status_card"),
    shape = MaterialTheme.shapes.medium,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    AnimatedContent(
      targetState = uiState.updateState,
      label = "update_state_transition",
    ) { state ->
      Column(
        modifier = Modifier.fillMaxWidth().padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        when (state) {
          is UpdateState.Idle -> {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text("Automatic Update Engine Ready", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                  "Last checked: ${formatTimestamp(uiState.settings.lastCheckTimestampMillis)}",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              StatusPill(
                text = "Idle",
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Button(
              onClick = onCheckNow,
              modifier = Modifier.fillMaxWidth().testTag("check_updates_button"),
            ) {
              Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(8.dp))
              Text(stringResource(R.string.action_check_updates))
            }
          }

          is UpdateState.NotConfigured -> {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text("Configure GitHub Release Source", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                  "Enter your GitHub owner and repository name in Settings to enable automatic release checks.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              StatusPill(
                text = "Setup",
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
              )
            }
            Button(
              onClick = onConfigureRepository,
              modifier = Modifier.fillMaxWidth().testTag("configure_repo_button"),
            ) {
              Text("Configure Repository")
            }
          }

          is UpdateState.Checking -> {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
              Column {
                Text("Checking GitHub Releases…", style = MaterialTheme.typography.titleMedium)
                Text(
                  "Verifying latest release metadata over HTTPS",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
          }

          is UpdateState.UpToDate -> {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
              ) {
                Icon(
                  imageVector = Icons.Filled.CheckCircle,
                  contentDescription = "Up to date",
                  tint = statusColors.success,
                  modifier = Modifier.size(26.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                  Text("You're up to date", style = MaterialTheme.typography.titleMedium)
                  Text(
                    "Checked ${formatTimestamp(state.checkedAtMillis)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
              StatusPill(
                text = "Verified",
                containerColor = statusColors.successContainer,
                contentColor = statusColors.onSuccessContainer,
              )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              Button(
                onClick = onCheckNow,
                modifier = Modifier.weight(1f).testTag("check_updates_button"),
              ) {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Check Again")
              }
              if (state.latestRelease != null) {
                OutlinedButton(
                  onClick = { onViewChangelog(state.latestRelease) },
                  modifier = Modifier.testTag("view_changelog_button"),
                ) {
                  Text("Changelog")
                }
              }
            }
          }

          is UpdateState.UpdateAvailable -> {
            val release = state.release
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "Update Available: v${release.versionName}",
                  style = MaterialTheme.typography.titleLarge,
                )
                Text(
                  text =
                    "Build code ${release.versionCode ?: "?"} • ${
                      release.apkAsset?.let { formatBytes(it.sizeBytes) } ?: "APK"
                    }",
                  style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              StatusPill(
                text = if (release.isPrerelease) "Beta" else "New",
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                icon = Icons.Filled.SystemUpdate,
              )
            }

            if (state.waitingForWifi) {
              Surface(
                color = statusColors.warningContainer,
                contentColor = statusColors.onWarningContainer,
                shape = MaterialTheme.shapes.small,
              ) {
                Text(
                  text = "Auto-download deferred: Wi-Fi only is enabled. Tap Download to fetch now.",
                  style = MaterialTheme.typography.bodySmall,
                  modifier = Modifier.fillMaxWidth().padding(10.dp),
                )
              }
            }

            Text(
              text = release.changelog,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 3,
              overflow = TextOverflow.Ellipsis,
            )

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Button(
                onClick = { onDownload(release) },
                modifier = Modifier.weight(1f).testTag("download_update_button"),
              ) {
                Icon(
                  Icons.Filled.CloudDownload,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.action_download_update))
              }
              OutlinedButton(
                onClick = { onViewChangelog(release) },
                modifier = Modifier.testTag("view_changelog_button"),
              ) {
                Icon(
                  Icons.Outlined.Description,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text("Notes")
              }
            }
          }

          is UpdateState.Downloading -> {
            val pct = state.progressPercent
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text =
                    if (state.isPaused) "Download Paused (v${state.release.versionName})"
                    else "Downloading v${state.release.versionName}…",
                  style = MaterialTheme.typography.titleMedium,
                )
                Text(
                  text =
                    "${formatBytes(state.downloadedBytes)} / ${
                      if (state.totalBytes > 0) formatBytes(state.totalBytes) else "?"
                    } • ${if (state.isPaused) "Resumable" else formatSpeed(state.speedBytesPerSec)}",
                  style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              StatusPill(
                text = "$pct%",
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
              )
            }

            if (state.totalBytes > 0L) {
              LinearProgressIndicator(
                progress = { (pct / 100f).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(MaterialTheme.shapes.extraSmall),
              )
            } else {
              LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(MaterialTheme.shapes.extraSmall),
              )
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              if (state.isPaused) {
                Button(
                  onClick = onResumeDownload,
                  modifier = Modifier.weight(1f).testTag("resume_download_button"),
                ) {
                  Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(6.dp))
                  Text(stringResource(R.string.action_resume))
                }
              } else {
                OutlinedButton(
                  onClick = onPauseDownload,
                  modifier = Modifier.weight(1f).testTag("pause_download_button"),
                ) {
                  Icon(Icons.Filled.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(6.dp))
                  Text(stringResource(R.string.action_pause))
                }
              }
              OutlinedButton(
                onClick = onCancelDownload,
                colors =
                  ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.testTag("cancel_download_button"),
              ) {
                Text(stringResource(R.string.action_cancel))
              }
            }
          }

          is UpdateState.Verifying -> {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
              Column {
                Text("Verifying APK Security…", style = MaterialTheme.typography.titleMedium)
                Text(
                  "Checking SHA-256 hash, package name, and signing certificate",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }

          is UpdateState.ReadyToInstall -> {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "Ready to Install v${state.release.versionName}",
                  style = MaterialTheme.typography.titleLarge,
                )
                Text(
                  text = "Verified by SHA-256 & signing certificate",
                  style = MaterialTheme.typography.bodySmall,
                  color = statusColors.success,
                )
              }
              StatusPill(
                text = "Verified",
                containerColor = statusColors.successContainer,
                contentColor = statusColors.onSuccessContainer,
                icon = Icons.Filled.CheckCircle,
              )
            }

            VerificationChecklistCard(report = state.verificationReport)

            if (!canInstall) {
              Surface(
                color = statusColors.warningContainer,
                contentColor = statusColors.onWarningContainer,
                shape = MaterialTheme.shapes.small,
              ) {
                Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                  Text(
                    text = "Allow Unknown App Installs",
                    style = MaterialTheme.typography.labelLarge,
                  )
                  Spacer(modifier = Modifier.height(4.dp))
                  Text(
                    text = "Android requires enabling \"Install unknown apps\" for RelayHub before opening the system installer.",
                    style = MaterialTheme.typography.bodySmall,
                  )
                }
              }
              Button(
                onClick = onOpenUnknownSourcesSettings,
                modifier = Modifier.fillMaxWidth().testTag("grant_unknown_sources_button"),
              ) {
                Text("Open Install Permission Settings")
              }
            } else {
              Button(
                onClick = onInstall,
                modifier = Modifier.fillMaxWidth().testTag("install_update_button"),
              ) {
                Icon(
                  Icons.Filled.InstallMobile,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.action_install_update))
              }
            }
          }

          is UpdateState.Installing -> {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
              Column {
                Text(
                  "Awaiting Android Installer Confirmation…",
                  style = MaterialTheme.typography.titleMedium,
                )
                Text(
                  "Complete installation in the system prompt to apply v${state.release.versionName}.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }

          is UpdateState.Installed -> {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = statusColors.success,
              )
              Spacer(Modifier.width(10.dp))
              Column {
                Text("Installation Confirmed", style = MaterialTheme.typography.titleMedium)
                Text(
                  text =
                    state.release?.let { "v${it.versionName} was confirmed by PackageInstaller." }
                      ?: "Update installed successfully.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            Button(
              onClick = onCheckNow,
              modifier = Modifier.fillMaxWidth().testTag("check_updates_button"),
            ) {
              Text("Refresh Status")
            }
          }

          is UpdateState.InstallCancelled -> {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                imageVector = Icons.Filled.WarningAmber,
                contentDescription = null,
                tint = statusColors.warning,
              )
              Spacer(Modifier.width(10.dp))
              Column {
                Text("Installation Cancelled", style = MaterialTheme.typography.titleMedium)
                Text(
                  "The verified APK is still cached locally. You can retry installation anytime.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              if (state.apkFile != null) {
                Button(
                  onClick = onInstall,
                  modifier = Modifier.weight(1f).testTag("install_update_button"),
                ) {
                  Text("Install Again")
                }
              }
              OutlinedButton(
                onClick = onCheckNow,
                modifier = Modifier.testTag("check_updates_button"),
              ) {
                Text("Check Updates")
              }
            }
          }

          is UpdateState.Error -> {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                imageVector = Icons.Filled.ErrorOutline,
                contentDescription = "Error",
                tint = MaterialTheme.colorScheme.error,
              )
              Spacer(Modifier.width(10.dp))
              Column {
                Text(
                  text = "Update Error (${state.type.name.replace('_', ' ')})",
                  style = MaterialTheme.typography.titleMedium,
                  color = MaterialTheme.colorScheme.error,
                )
                Text(
                  text = state.message,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            state.verificationReport?.let { VerificationChecklistCard(report = it) }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              Button(
                onClick = onRetry,
                modifier = Modifier.weight(1f).testTag("retry_update_button"),
              ) {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.action_retry))
              }
              OutlinedButton(
                onClick = onCheckNow,
                modifier = Modifier.testTag("check_updates_button"),
              ) {
                Text("Re-check")
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun BuildTelemetryGrid(uiState: RelayHubUiState) {
  val telemetry = uiState.buildTelemetry
  val statusColors = LocalRelayStatusColors.current

  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      TelemetryTile(
        icon = Icons.Outlined.Memory,
        label = "Installed Version",
        value = "v${telemetry?.versionName ?: "1.0.0"}",
        subValue = "versionCode ${telemetry?.versionCode ?: 1}",
        modifier = Modifier.weight(1f),
      )
      TelemetryTile(
        icon = Icons.Outlined.Wifi,
        label = "Network Policy",
        value = if (uiState.settings.wifiOnly) "Wi-Fi Only" else "Any Network",
        subValue = uiState.networkSummary,
        modifier = Modifier.weight(1f),
      )
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      val installPermGranted = telemetry?.canRequestPackageInstalls == true
      TelemetryTile(
        icon = Icons.Outlined.Shield,
        label = "Installer Permission",
        value = if (installPermGranted) "Granted" else "Not Granted",
        subValue = if (installPermGranted) "PackageInstaller ready" else "Tap Ready card to allow",
        accentColor = if (installPermGranted) statusColors.success else statusColors.warning,
        modifier = Modifier.weight(1f),
      )
      TelemetryTile(
        icon = Icons.Outlined.Fingerprint,
        label = "Signing Cert SHA-256",
        value = telemetry?.signingCertSha256?.take(14)?.plus("…") ?: "Loading…",
        subValue = telemetry?.packageName ?: "com.example",
        modifier = Modifier.weight(1f),
      )
    }
  }
}

@Composable
private fun TelemetryTile(
  icon: ImageVector,
  label: String,
  value: String,
  subValue: String,
  modifier: Modifier = Modifier,
  accentColor: Color = MaterialTheme.colorScheme.primary,
) {
  Surface(
    modifier = modifier,
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = accentColor,
          modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
          text = label,
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Text(
        text = value,
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = subValue,
        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}
