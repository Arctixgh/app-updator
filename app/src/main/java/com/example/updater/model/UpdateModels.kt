package com.example.updater.model

import java.io.File

enum class UpdateChannel(val label: String) {
  STABLE("Stable"),
  BETA("Beta"),
}

data class UpdateSettings(
  val githubOwner: String,
  val githubRepo: String,
  val autoCheckEnabled: Boolean = true,
  val autoDownloadEnabled: Boolean = false,
  val notificationsEnabled: Boolean = true,
  val wifiOnly: Boolean = true,
  val channel: UpdateChannel = UpdateChannel.STABLE,
  val lastCheckTimestampMillis: Long = 0L,
  val latestKnownVersionName: String? = null,
  val latestKnownVersionCode: Long? = null,
)

data class ReleaseAsset(
  val name: String,
  val downloadUrl: String,
  val sizeBytes: Long,
  val contentType: String,
)

data class ReleaseInfo(
  val id: Long,
  val tagName: String,
  val releaseName: String,
  val versionName: String,
  val versionCode: Long?,
  val isPrerelease: Boolean,
  val publishedAt: String,
  val changelog: String,
  val htmlUrl: String,
  val apkAsset: ReleaseAsset?,
  val checksumAsset: ReleaseAsset?,
  val expectedSha256: String?,
  val minSdk: Int?,
)

data class RateLimitInfo(
  val limit: Int,
  val remaining: Int,
  val resetEpochSeconds: Long,
)

data class ApkVerificationReport(
  val sha256Match: Boolean,
  val computedSha256: String,
  val expectedSha256: String?,
  val packageNameMatch: Boolean,
  val apkPackageName: String?,
  val signatureMatch: Boolean,
  val apkSigningCertSha256: String?,
  val installedSigningCertSha256: String?,
  val versionCodeUpgradeValid: Boolean,
  val apkVersionCode: Long?,
  val installedVersionCode: Long,
) {
  val isValid: Boolean
    get() = sha256Match && packageNameMatch && signatureMatch && versionCodeUpgradeValid
}

enum class UpdateErrorType {
  NETWORK,
  RATE_LIMITED,
  INVALID_CONFIG,
  SECURITY_VERIFICATION,
  STORAGE,
  PERMISSION_REQUIRED,
  INSTALL_FAILED,
  UNKNOWN,
}

sealed interface UpdateState {
  data object Idle : UpdateState

  data object NotConfigured : UpdateState

  data object Checking : UpdateState

  data class UpToDate(val checkedAtMillis: Long, val latestRelease: ReleaseInfo? = null) :
    UpdateState

  data class UpdateAvailable(
    val release: ReleaseInfo,
    val waitingForWifi: Boolean = false,
  ) : UpdateState

  data class Downloading(
    val release: ReleaseInfo,
    val downloadedBytes: Long,
    val totalBytes: Long,
    val speedBytesPerSec: Long,
    val isPaused: Boolean = false,
  ) : UpdateState {
    val progressPercent: Int
      get() =
        if (totalBytes > 0L) ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
        else 0
  }

  data class Verifying(val release: ReleaseInfo) : UpdateState

  data class ReadyToInstall(
    val release: ReleaseInfo,
    val apkFile: File,
    val verificationReport: ApkVerificationReport,
  ) : UpdateState

  data class Installing(val release: ReleaseInfo) : UpdateState

  data class Installed(val release: ReleaseInfo?) : UpdateState

  data class InstallCancelled(val release: ReleaseInfo?, val apkFile: File?) : UpdateState

  data class Error(
    val type: UpdateErrorType,
    val message: String,
    val release: ReleaseInfo? = null,
    val verificationReport: ApkVerificationReport? = null,
    val recoverable: Boolean = true,
  ) : UpdateState
}

enum class DiagnosticLevel {
  INFO,
  SUCCESS,
  WARNING,
  ERROR,
}

data class DiagnosticEvent(
  val id: Long,
  val timestampMillis: Long,
  val category: String,
  val level: DiagnosticLevel,
  val title: String,
  val detail: String,
)

data class AppBuildTelemetry(
  val packageName: String,
  val versionName: String,
  val versionCode: Long,
  val signingCertSha256: String,
  val canRequestPackageInstalls: Boolean,
  val minSdk: Int,
  val targetSdk: Int,
)

data class CacheTelemetry(
  val totalBytes: Long,
  val partFileCount: Int,
  val verifiedApkCount: Int,
)
