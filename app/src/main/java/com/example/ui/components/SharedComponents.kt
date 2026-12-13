package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalRelayStatusColors
import com.example.ui.theme.MonoFontFamily
import com.example.updater.model.ApkVerificationReport
import com.example.updater.model.ReleaseInfo
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun formatBytes(bytes: Long): String {
  if (bytes <= 0L) return "0 B"
  val kb = 1024.0
  val mb = kb * 1024.0
  val gb = mb * 1024.0
  return when {
    bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
    bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
    bytes >= kb -> String.format(Locale.US, "%.1f KB", bytes / kb)
    else -> "$bytes B"
  }
}

fun formatSpeed(bytesPerSec: Long): String {
  if (bytesPerSec <= 0L) return "Calculating…"
  return "${formatBytes(bytesPerSec)}/s"
}

fun formatTimestamp(millis: Long): String {
  if (millis <= 0L) return "Never"
  val sdf = SimpleDateFormat("MMM d, HH:mm:ss", Locale.getDefault())
  return sdf.format(Date(millis))
}

fun formatEpochSeconds(epochSeconds: Long): String {
  if (epochSeconds <= 0L) return "Unknown"
  val sdf = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
  return sdf.format(Date(epochSeconds * 1000L))
}

@Composable
fun StatusPill(
  text: String,
  containerColor: Color,
  contentColor: Color,
  icon: ImageVector? = null,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    color = containerColor,
    contentColor = contentColor,
    shape = RoundedCornerShape(50),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      if (icon != null) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          modifier = Modifier.size(14.dp),
        )
      }
      Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
      )
    }
  }
}

@Composable
fun VerificationChecklistCard(
  report: ApkVerificationReport,
  modifier: Modifier = Modifier,
) {
  val statusColors = LocalRelayStatusColors.current
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.small,
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(
        text = "Security Verification Gate",
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurface,
      )
      VerificationCheckItem(
        label = "SHA-256 Integrity Checksum",
        passed = report.sha256Match,
        detail = report.computedSha256.take(16) + "…",
        passColor = statusColors.success,
      )
      VerificationCheckItem(
        label = "Package Name Match",
        passed = report.packageNameMatch,
        detail = report.apkPackageName ?: "Unknown",
        passColor = statusColors.success,
      )
      VerificationCheckItem(
        label = "Signing Certificate Match",
        passed = report.signatureMatch,
        detail = report.apkSigningCertSha256?.take(17) ?: "Missing signature",
        passColor = statusColors.success,
      )
      VerificationCheckItem(
        label = "Anti-Downgrade Version Code",
        passed = report.versionCodeUpgradeValid,
        detail = "APK ${report.apkVersionCode ?: "?"} > Installed ${report.installedVersionCode}",
        passColor = statusColors.success,
      )
    }
  }
}

@Composable
private fun VerificationCheckItem(
  label: String,
  passed: Boolean,
  detail: String,
  passColor: Color,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.weight(1f),
    ) {
      Icon(
        imageVector = if (passed) Icons.Filled.CheckCircle else Icons.Filled.Error,
        contentDescription = if (passed) "Verified" else "Failed",
        tint = if (passed) passColor else MaterialTheme.colorScheme.error,
        modifier = Modifier.size(16.dp),
      )
      Spacer(modifier = Modifier.width(8.dp))
      Text(
        text = label,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurface,
      )
    }
    Text(
      text = detail,
      style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChangelogBottomSheet(
  release: ReleaseInfo,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .navigationBarsPadding()
          .padding(horizontal = 20.dp)
          .padding(bottom = 24.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Outlined.Description,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
          )
          Spacer(modifier = Modifier.width(10.dp))
          Column {
            Text(
              text = release.releaseName,
              style = MaterialTheme.typography.titleLarge,
            )
            Text(
              text =
                "v${release.versionName} • code ${release.versionCode ?: "?"} • ${
                  release.apkAsset?.let { formatBytes(it.sizeBytes) } ?: "No APK"
                }",
              style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        IconButton(
          onClick = onDismiss,
          modifier = Modifier.testTag("close_changelog_button"),
        ) {
          Icon(imageVector = Icons.Filled.Close, contentDescription = "Close changelog")
        }
      }

      Spacer(modifier = Modifier.height(12.dp))
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
      Spacer(modifier = Modifier.height(12.dp))

      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
      ) {
        Text(
          text = release.changelog,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
        if (!release.expectedSha256.isNullOrBlank()) {
          Spacer(modifier = Modifier.height(16.dp))
          Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = MaterialTheme.shapes.small,
          ) {
            Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
              Text(
                text = "Expected APK SHA-256",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text = release.expectedSha256,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
          }
        }
      }
    }
  }
}
