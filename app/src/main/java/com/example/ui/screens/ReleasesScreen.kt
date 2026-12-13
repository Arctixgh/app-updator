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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.RelayHubUiState
import com.example.ui.components.StatusPill
import com.example.ui.components.formatBytes
import com.example.ui.theme.LocalRelayStatusColors
import com.example.ui.theme.MonoFontFamily
import com.example.updater.model.ReleaseInfo
import com.example.updater.model.VersionComparator

@Composable
fun ReleasesScreen(
  uiState: RelayHubUiState,
  onCheckNow: () -> Unit,
  onDownload: (ReleaseInfo) -> Unit,
  onViewChangelog: (ReleaseInfo) -> Unit,
  modifier: Modifier = Modifier,
) {
  val installedVersionName = uiState.buildTelemetry?.versionName ?: "1.0.0"
  val installedVersionCode = uiState.buildTelemetry?.versionCode ?: 1L
  val statusColors = LocalRelayStatusColors.current

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("GitHub Releases", style = MaterialTheme.typography.headlineMedium)
          val repoLabel =
            if (uiState.settings.githubOwner.isNotBlank() && uiState.settings.githubRepo.isNotBlank()) {
              "${uiState.settings.githubOwner}/${uiState.settings.githubRepo}"
            } else {
              "No repository set"
            }
          Text(
            text = "$repoLabel • ${uiState.settings.channel.label}",
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        OutlinedButton(
          onClick = onCheckNow,
          modifier = Modifier.testTag("releases_refresh_button"),
        ) {
          Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(6.dp))
          Text("Sync")
        }
      }
    }

    if (uiState.releases.isEmpty()) {
      item {
        Surface(
          modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
          shape = MaterialTheme.shapes.medium,
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
          Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.Inventory2,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(40.dp),
            )
            Text("No Compatible Releases Loaded", style = MaterialTheme.typography.titleMedium)
            Text(
              text =
                "Configure your GitHub owner/repo in Settings and tap Sync to inspect published releases, APK assets, and SHA-256 checksums.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
              onClick = onCheckNow,
              modifier = Modifier.testTag("empty_releases_sync_button"),
            ) {
              Text("Check GitHub Releases")
            }
          }
        }
      }
    } else {
      items(uiState.releases, key = { it.id }) { release ->
        val isUpgrade =
          VersionComparator.isUpdateAvailable(
            installedVersionName = installedVersionName,
            installedVersionCode = installedVersionCode,
            candidateVersionName = release.versionName,
            candidateVersionCode = release.versionCode,
          )
        val isInstalled = release.versionCode == installedVersionCode

        Card(
          modifier = Modifier.fillMaxWidth().testTag("release_card_${release.tagName}"),
          shape = MaterialTheme.shapes.medium,
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = release.releaseName,
                  style = MaterialTheme.typography.titleMedium,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text =
                    "Tag ${release.tagName} • code ${release.versionCode ?: "missing"} • ${
                      release.publishedAt.take(10).ifBlank { "Recent" }
                    }",
                  style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }

              when {
                isInstalled -> {
                  StatusPill(
                    text = "Installed",
                    containerColor = statusColors.successContainer,
                    contentColor = statusColors.onSuccessContainer,
                  )
                }
                release.isPrerelease -> {
                  StatusPill(
                    text = "Beta",
                    containerColor = statusColors.warningContainer,
                    contentColor = statusColors.onWarningContainer,
                  )
                }
                isUpgrade -> {
                  StatusPill(
                    text = "Upgrade",
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                  )
                }
                else -> {
                  StatusPill(
                    text = "Blocked (Older)",
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }

            Text(
              text = release.changelog,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 3,
              overflow = TextOverflow.Ellipsis,
            )

            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Outlined.VerifiedUser,
                contentDescription = null,
                tint =
                  if (release.expectedSha256 != null) statusColors.success
                  else MaterialTheme.colorScheme.error,
                modifier = Modifier.size(16.dp),
              )
              Text(
                text =
                  if (release.expectedSha256 != null) {
                    "SHA-256: ${release.expectedSha256.take(14)}… • ${
                      release.apkAsset?.let { "${it.name} (${formatBytes(it.sizeBytes)})" }
                        ?: "No APK"
                    }"
                  } else {
                    "Missing SHA-256 checksum • ${release.apkAsset?.name ?: "No APK"}"
                  },
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              OutlinedButton(
                onClick = { onViewChangelog(release) },
                modifier = Modifier.weight(1f),
              ) {
                Icon(
                  Icons.Outlined.Description,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text("Changelog")
              }

              if (isUpgrade && release.apkAsset != null) {
                Button(
                  onClick = { onDownload(release) },
                  modifier = Modifier.weight(1f),
                ) {
                  Icon(
                    Icons.Filled.CloudDownload,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                  )
                  Spacer(Modifier.width(6.dp))
                  Text("Download")
                }
              }
            }
          }
        }
      }
    }
  }
}
