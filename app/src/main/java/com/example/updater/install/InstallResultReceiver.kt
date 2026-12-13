package com.example.updater.install

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import com.example.RelayHubApplication

class InstallResultReceiver : BroadcastReceiver() {

  override fun onReceive(context: Context, intent: Intent) {
    if (intent.action != ACTION_INSTALL_RESULT) return
    val app = context.applicationContext as? RelayHubApplication ?: return

    val status =
      intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
    val statusMessage = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)

    when (status) {
      PackageInstaller.STATUS_PENDING_USER_ACTION -> {
        val confirmIntent: Intent? =
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
          } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_INTENT)
          }
        if (confirmIntent != null) {
          app.updateManager.onSystemInstallConfirmationRequired(confirmIntent)
        } else {
          app.updateManager.onInstallFailed("Missing system confirmation intent from PackageInstaller.")
        }
      }

      PackageInstaller.STATUS_SUCCESS -> {
        app.updateManager.onInstallSucceeded()
      }

      PackageInstaller.STATUS_FAILURE_ABORTED -> {
        app.updateManager.onInstallCancelled(
          statusMessage ?: "Installation was cancelled by the user."
        )
      }

      PackageInstaller.STATUS_FAILURE_BLOCKED,
      PackageInstaller.STATUS_FAILURE_CONFLICT,
      PackageInstaller.STATUS_FAILURE_INCOMPATIBLE,
      PackageInstaller.STATUS_FAILURE_INVALID,
      PackageInstaller.STATUS_FAILURE_STORAGE,
      PackageInstaller.STATUS_FAILURE -> {
        val readable =
          when (status) {
            PackageInstaller.STATUS_FAILURE_BLOCKED -> "Installation blocked by device policy or Play Protect."
            PackageInstaller.STATUS_FAILURE_CONFLICT -> "Package conflict with an existing installation."
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> "APK is incompatible with this device."
            PackageInstaller.STATUS_FAILURE_INVALID -> "Invalid or corrupted APK package."
            PackageInstaller.STATUS_FAILURE_STORAGE -> "Insufficient storage space to install update."
            else -> statusMessage ?: "PackageInstaller reported installation failure."
          }
        app.updateManager.onInstallFailed(readable)
      }
    }
  }

  companion object {
    const val ACTION_INSTALL_RESULT = "com.example.updater.ACTION_INSTALL_RESULT"
    const val EXTRA_VERSION_NAME = "extra_version_name"
    const val EXTRA_VERSION_CODE = "extra_version_code"
  }
}
