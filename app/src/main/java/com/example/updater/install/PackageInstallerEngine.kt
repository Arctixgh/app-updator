package com.example.updater.install

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.example.updater.diagnostics.DiagnosticLogRepository
import com.example.updater.model.DiagnosticLevel
import com.example.updater.model.ReleaseInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream

sealed class InstallSessionStartResult {
  data class Submitted(val sessionId: Int) : InstallSessionStartResult()

  data object UnknownSourcesPermissionRequired : InstallSessionStartResult()

  data class Failed(val message: String) : InstallSessionStartResult()
}

class PackageInstallerEngine(
  private val context: Context,
  private val diagnostics: DiagnosticLogRepository,
) {

  fun canRequestPackageInstalls(): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      context.packageManager.canRequestPackageInstalls()
    } else {
      true
    }
  }

  fun createUnknownSourcesSettingsIntent(): Intent {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      Intent(
        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
        Uri.parse("package:${context.packageName}"),
      )
    } else {
      Intent(Settings.ACTION_SECURITY_SETTINGS)
    }
  }

  suspend fun startInstallSession(
    apkFile: File,
    release: ReleaseInfo,
  ): InstallSessionStartResult =
    withContext(Dispatchers.IO) {
      if (!canRequestPackageInstalls()) {
        diagnostics.log(
          "Installer",
          DiagnosticLevel.WARNING,
          "Permission required",
          "Unknown app installation permission is not granted for ${context.packageName}.",
        )
        return@withContext InstallSessionStartResult.UnknownSourcesPermissionRequired
      }

      if (!apkFile.exists() || apkFile.length() == 0L) {
        return@withContext InstallSessionStartResult.Failed("Verified APK file is missing or empty.")
      }

      var session: PackageInstaller.Session? = null
      try {
        val packageInstaller = context.packageManager.packageInstaller
        val params =
          PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
              setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED)
            }
          }

        val sessionId = packageInstaller.createSession(params)
        session = packageInstaller.openSession(sessionId)

        val totalSize = apkFile.length()
        session.openWrite("relayhub_release_vc${release.versionCode ?: 0}.apk", 0, totalSize).use { out ->
          FileInputStream(apkFile).use { input ->
            input.copyTo(out, bufferSize = 32 * 1024)
          }
          session.fsync(out)
        }

        val callbackIntent =
          Intent(context, InstallResultReceiver::class.java).apply {
            action = InstallResultReceiver.ACTION_INSTALL_RESULT
            putExtra(InstallResultReceiver.EXTRA_VERSION_NAME, release.versionName)
            putExtra(InstallResultReceiver.EXTRA_VERSION_CODE, release.versionCode ?: -1L)
          }

        val pendingFlags =
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
          } else {
            PendingIntent.FLAG_UPDATE_CURRENT
          }

        val statusReceiver =
          PendingIntent.getBroadcast(context, sessionId, callbackIntent, pendingFlags)

        diagnostics.log(
          "Installer",
          DiagnosticLevel.INFO,
          "Committed PackageInstaller session #$sessionId",
          "Streaming ${totalSize} bytes for v${release.versionName}; awaiting system confirmation.",
        )

        session.commit(statusReceiver.intentSender)
        InstallSessionStartResult.Submitted(sessionId)
      } catch (e: Exception) {
        runCatching { session?.abandon() }
        val msg = e.message ?: "Failed to start PackageInstaller session."
        diagnostics.log("Installer", DiagnosticLevel.ERROR, "PackageInstaller error", msg)
        InstallSessionStartResult.Failed(msg)
      } finally {
        runCatching { session?.close() }
      }
    }
}
