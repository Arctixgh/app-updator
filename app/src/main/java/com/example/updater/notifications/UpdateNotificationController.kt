package com.example.updater.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.updater.model.ReleaseInfo

class UpdateNotificationController(private val context: Context) {

  init {
    ensureChannels()
  }

  private fun ensureChannels() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val manager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

      val alertChannel =
        NotificationChannel(
            CHANNEL_ALERTS,
            "Update Alerts",
            NotificationManager.IMPORTANCE_HIGH,
          )
          .apply {
            description =
              "Notifications for new releases, completed downloads, installation results, and errors."
          }

      val progressChannel =
        NotificationChannel(
            CHANNEL_PROGRESS,
            "Update Downloads",
            NotificationManager.IMPORTANCE_LOW,
          )
          .apply {
            description = "Live progress while downloading verified APK updates."
            setSound(null, null)
          }

      manager.createNotificationChannel(alertChannel)
      manager.createNotificationChannel(progressChannel)
    }
  }

  fun hasNotificationPermission(): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
    } else {
      true
    }
  }

  fun notifyUpdateAvailable(release: ReleaseInfo, enabled: Boolean) {
    if (!canPost(enabled)) return
    val openIntent = launchAppPendingIntent(EXTRA_OPEN_UPDATES)
    val notification =
      NotificationCompat.Builder(context, CHANNEL_ALERTS)
        .setSmallIcon(R.drawable.ic_stat_update)
        .setContentTitle("Update available: v${release.versionName}")
        .setContentText("Build ${release.versionCode ?: "latest"} is ready to download.")
        .setStyle(
          NotificationCompat.BigTextStyle()
            .bigText(
              "Version ${release.versionName} (code ${release.versionCode ?: "?"}) was published on GitHub Releases."
            )
        )
        .setContentIntent(openIntent)
        .setAutoCancel(true)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .build()

    NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_ALERT, notification)
  }

  fun notifyDownloading(release: ReleaseInfo, progressPercent: Int, enabled: Boolean) {
    if (!canPost(enabled)) return
    val cancelIntent =
      Intent(context, NotificationActionReceiver::class.java).apply {
        action = ACTION_CANCEL_DOWNLOAD
      }
    val cancelPending =
      PendingIntent.getBroadcast(
        context,
        101,
        cancelIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val notification =
      NotificationCompat.Builder(context, CHANNEL_PROGRESS)
        .setSmallIcon(R.drawable.ic_stat_update)
        .setContentTitle("Downloading RelayHub v${release.versionName}")
        .setContentText("$progressPercent% complete")
        .setProgress(100, progressPercent.coerceIn(0, 100), progressPercent <= 0)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setContentIntent(launchAppPendingIntent(EXTRA_OPEN_UPDATES))
        .addAction(0, "Cancel", cancelPending)
        .build()

    NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_PROGRESS, notification)
  }

  fun notifyDownloadCompletedAndReady(release: ReleaseInfo, enabled: Boolean) {
    cancelProgressNotification()
    if (!canPost(enabled)) return

    val installPending = launchAppPendingIntent(EXTRA_TRIGGER_INSTALL)

    val completedNotification =
      NotificationCompat.Builder(context, CHANNEL_ALERTS)
        .setSmallIcon(R.drawable.ic_stat_update)
        .setContentTitle("Download completed — Ready to install")
        .setContentText("RelayHub v${release.versionName} passed SHA-256 & signature checks. Tap to install.")
        .setContentIntent(installPending)
        .setAutoCancel(true)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .addAction(0, "Install", installPending)
        .build()

    NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_ALERT, completedNotification)
  }

  fun notifyDownloadFailed(release: ReleaseInfo?, reason: String, enabled: Boolean) {
    cancelProgressNotification()
    if (!canPost(enabled)) return

    val retryIntent =
      Intent(context, NotificationActionReceiver::class.java).apply {
        action = ACTION_RETRY_DOWNLOAD
      }
    val retryPending =
      PendingIntent.getBroadcast(
        context,
        102,
        retryIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val title =
      if (release != null) "Update download failed (v${release.versionName})"
      else "Update download failed"

    val notification =
      NotificationCompat.Builder(context, CHANNEL_ALERTS)
        .setSmallIcon(R.drawable.ic_stat_update)
        .setContentTitle(title)
        .setContentText(reason)
        .setStyle(NotificationCompat.BigTextStyle().bigText(reason))
        .setContentIntent(launchAppPendingIntent(EXTRA_OPEN_UPDATES))
        .setAutoCancel(true)
        .addAction(0, "Retry", retryPending)
        .build()

    NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_ALERT, notification)
  }

  fun notifyInstallResult(
    success: Boolean,
    cancelled: Boolean,
    release: ReleaseInfo?,
    detail: String,
    enabled: Boolean,
  ) {
    cancelProgressNotification()
    if (!canPost(enabled)) return

    val title =
      when {
        success -> "Update installed successfully"
        cancelled -> "Update installation cancelled"
        else -> "Update installation failed"
      }
    val versionSuffix = release?.let { " (v${it.versionName})" }.orEmpty()

    val notification =
      NotificationCompat.Builder(context, CHANNEL_ALERTS)
        .setSmallIcon(R.drawable.ic_stat_update)
        .setContentTitle("$title$versionSuffix")
        .setContentText(detail)
        .setStyle(NotificationCompat.BigTextStyle().bigText(detail))
        .setContentIntent(launchAppPendingIntent(EXTRA_OPEN_UPDATES))
        .setAutoCancel(true)
        .build()

    NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_ALERT, notification)
  }

  fun cancelProgressNotification() {
    NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID_PROGRESS)
  }

  private fun canPost(enabled: Boolean): Boolean = enabled && hasNotificationPermission()

  private fun launchAppPendingIntent(actionTag: String): PendingIntent {
    val intent =
      Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        putExtra(EXTRA_ACTION_TAG, actionTag)
      }
    return PendingIntent.getActivity(
      context,
      actionTag.hashCode(),
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }

  companion object {
    const val CHANNEL_ALERTS = "relayhub_update_alerts"
    const val CHANNEL_PROGRESS = "relayhub_update_progress"
    const val NOTIFICATION_ID_ALERT = 4001
    const val NOTIFICATION_ID_PROGRESS = 4002

    const val ACTION_CANCEL_DOWNLOAD = "com.example.updater.ACTION_CANCEL_DOWNLOAD"
    const val ACTION_RETRY_DOWNLOAD = "com.example.updater.ACTION_RETRY_DOWNLOAD"

    const val EXTRA_ACTION_TAG = "relayhub_action_tag"
    const val EXTRA_OPEN_UPDATES = "open_updates"
    const val EXTRA_TRIGGER_INSTALL = "trigger_install"
  }
}
