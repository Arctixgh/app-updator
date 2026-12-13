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
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.RelayHubUiState
import com.example.ui.components.StatusPill
import com.example.ui.components.formatBytes
import com.example.ui.components.formatEpochSeconds
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.LocalRelayStatusColors
import com.example.ui.theme.MonoFontFamily
import com.example.updater.model.DiagnosticLevel

@Composable
fun DiagnosticsScreen(
  uiState: RelayHubUiState,
  onClearCache: () -> Unit,
  onClearLogs: () -> Unit,
  onOpenUnknownSourcesSettings: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val statusColors = LocalRelayStatusColors.current
  val telemetry = uiState.buildTelemetry
  val rateLimit = uiState.rateLimit

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      Text("Updater Diagnostics", style = MaterialTheme.typography.headlineMedium)
      Spacer(Modifier.height(4.dp))
      Text(
        text = "Live API health, cryptographic fingerprints, cache buffer, and audit log.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    item {
      Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Outlined.Security,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text("Security & API Health", style = MaterialTheme.typography.titleMedium)
          }

          DiagnosticRow("API Transport", "HTTPS-only (TLS enforced)")
          DiagnosticRow(
            "Last Update Check",
            formatTimestamp(uiState.settings.lastCheckTimestampMillis),
          )
          DiagnosticRow(
            "GitHub Rate Limit",
            if (rateLimit != null) {
              "${rateLimit.remaining} / ${rateLimit.limit} (resets ${formatEpochSeconds(rateLimit.resetEpochSeconds)})"
            } else {
              "Not yet queried"
            },
          )
          DiagnosticRow("Active Network", uiState.networkSummary)
          DiagnosticRow(
            "Unknown App Sources",
            if (telemetry?.canRequestPackageInstalls == true) "Granted" else "Permission Required",
          )
          if (telemetry?.canRequestPackageInstalls == false) {
            Button(
              onClick = onOpenUnknownSourcesSettings,
              modifier = Modifier.fillMaxWidth().testTag("diagnostics_unknown_sources_button"),
            ) {
              Text("Grant Unknown App Install Permission")
            }
          }

          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
              "Installed Signing Certificate (SHA-256)",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text = telemetry?.signingCertSha256 ?: "Unavailable",
              style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
        }
      }
    }

    item {
      Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(16.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f),
          ) {
            Icon(
              imageVector = Icons.Outlined.Storage,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.width(10.dp))
            Column {
              Text("Update Download Cache", style = MaterialTheme.typography.titleSmall)
              Text(
                text =
                  "${formatBytes(uiState.cacheTelemetry.totalBytes)} • ${uiState.cacheTelemetry.partFileCount} partial • ${uiState.cacheTelemetry.verifiedApkCount} APK",
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          OutlinedButton(
            onClick = onClearCache,
            modifier = Modifier.testTag("clear_cache_button"),
          ) {
            Icon(
              Icons.Outlined.DeleteOutline,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text("Clear")
          }
        }
      }
    }

    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          "Audit Event Log (${uiState.diagnosticEvents.size})",
          style = MaterialTheme.typography.titleMedium,
        )
        if (uiState.diagnosticEvents.isNotEmpty()) {
          TextButton(
            onClick = onClearLogs,
            modifier = Modifier.testTag("clear_logs_button"),
          ) {
            Text("Clear Log")
          }
        }
      }
    }

    if (uiState.diagnosticEvents.isEmpty()) {
      item {
        Surface(
          shape = MaterialTheme.shapes.medium,
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = "No updater events recorded yet in this session.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp),
          )
        }
      }
    } else {
      items(uiState.diagnosticEvents, key = { it.id }) { event ->
        val (bg, fg) =
          when (event.level) {
            DiagnosticLevel.SUCCESS -> statusColors.successContainer to statusColors.onSuccessContainer
            DiagnosticLevel.WARNING -> statusColors.warningContainer to statusColors.onWarningContainer
            DiagnosticLevel.ERROR ->
              MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
            DiagnosticLevel.INFO ->
              MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
          }
        Surface(
          shape = MaterialTheme.shapes.small,
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              StatusPill(text = event.category, containerColor = bg, contentColor = fg)
              Text(
                text = formatTimestamp(event.timestampMillis),
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Text(event.title, style = MaterialTheme.typography.titleSmall)
            Text(
              event.detail,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun DiagnosticRow(label: String, value: String) {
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
