package com.example.updater.security

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import com.example.updater.diagnostics.DiagnosticLogRepository
import com.example.updater.model.ApkVerificationReport
import com.example.updater.model.DiagnosticLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

class ApkSecurityVerifier(
  private val context: Context,
  private val diagnostics: DiagnosticLogRepository,
) {

  suspend fun verifyDownloadedApk(
    apkFile: File,
    expectedSha256: String?,
  ): ApkVerificationReport =
    withContext(Dispatchers.IO) {
      val computedSha256 = computeFileSha256(apkFile)
      val normalizedExpected = expectedSha256?.trim()?.lowercase()?.takeIf { it.length == 64 }
      val sha256Match =
        normalizedExpected != null && computedSha256.equals(normalizedExpected, ignoreCase = true)

      val installedInfo = getInstalledPackageInfo()
      val installedVersionCode = getVersionCodeCompat(installedInfo)
      val installedSignatures = extractSignaturesSha256(installedInfo)

      val archiveInfo = getArchivePackageInfo(apkFile.absolutePath)
      val apkPackageName = archiveInfo?.packageName
      val packageNameMatch = apkPackageName != null && apkPackageName == context.packageName

      val apkVersionCode = archiveInfo?.let { getVersionCodeCompat(it) }
      val versionCodeUpgradeValid =
        apkVersionCode != null && apkVersionCode > installedVersionCode

      val apkSignatures = archiveInfo?.let { extractSignaturesSha256(it) }.orEmpty()
      val signatureMatch =
        installedSignatures.isNotEmpty() &&
          apkSignatures.isNotEmpty() &&
          apkSignatures.any { it in installedSignatures }

      val report =
        ApkVerificationReport(
          sha256Match = sha256Match,
          computedSha256 = computedSha256,
          expectedSha256 = normalizedExpected,
          packageNameMatch = packageNameMatch,
          apkPackageName = apkPackageName,
          signatureMatch = signatureMatch,
          apkSigningCertSha256 = apkSignatures.firstOrNull(),
          installedSigningCertSha256 = installedSignatures.firstOrNull(),
          versionCodeUpgradeValid = versionCodeUpgradeValid,
          apkVersionCode = apkVersionCode,
          installedVersionCode = installedVersionCode,
        )

      if (report.isValid) {
        diagnostics.log(
          "Security",
          DiagnosticLevel.SUCCESS,
          "APK verification passed",
          "SHA-256, packageName, signing cert, and versionCode ($apkVersionCode > $installedVersionCode) verified.",
        )
      } else {
        diagnostics.log(
          "Security",
          DiagnosticLevel.ERROR,
          "APK verification failed",
          buildFailureSummary(report),
        )
      }

      report
    }

  fun getInstalledSigningCertFingerprint(): String {
    val installedInfo = runCatching { getInstalledPackageInfo() }.getOrNull() ?: return "Unavailable"
    return extractSignaturesSha256(installedInfo).firstOrNull() ?: "Unavailable"
  }

  fun computeFileSha256(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(16 * 1024)
    FileInputStream(file).use { input ->
      while (true) {
        val read = input.read(buffer)
        if (read == -1) break
        digest.update(buffer, 0, read)
      }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
  }

  fun buildFailureSummary(report: ApkVerificationReport): String {
    val reasons = mutableListOf<String>()
    if (!report.sha256Match) {
      if (report.expectedSha256 == null) {
        reasons += "Missing expected SHA-256 checksum in release metadata/assets"
      } else {
        reasons += "SHA-256 mismatch (computed ${report.computedSha256.take(12)}…)"
      }
    }
    if (!report.packageNameMatch) {
      reasons += "Package mismatch (APK=${report.apkPackageName}, expected=${context.packageName})"
    }
    if (!report.signatureMatch) {
      reasons += "Signing certificate does not match installed app"
    }
    if (!report.versionCodeUpgradeValid) {
      reasons +=
        "Downgrade/invalid versionCode blocked (APK=${report.apkVersionCode}, installed=${report.installedVersionCode})"
    }
    return reasons.joinToString("; ")
  }

  @Suppress("DEPRECATION")
  private fun getInstalledPackageInfo(): PackageInfo {
    val pm = context.packageManager
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      val flags = PackageManager.GET_SIGNING_CERTIFICATES.toLong()
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(flags))
      } else {
        pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
      }
    } else {
      pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
    }
  }

  @Suppress("DEPRECATION")
  private fun getArchivePackageInfo(apkPath: String): PackageInfo? {
    val pm = context.packageManager
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      val flags = PackageManager.GET_SIGNING_CERTIFICATES.toLong()
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        pm.getPackageArchiveInfo(apkPath, PackageManager.PackageInfoFlags.of(flags))
      } else {
        pm.getPackageArchiveInfo(apkPath, PackageManager.GET_SIGNING_CERTIFICATES)
      }
    } else {
      pm.getPackageArchiveInfo(apkPath, PackageManager.GET_SIGNATURES)
    }
  }

  @Suppress("DEPRECATION")
  private fun getVersionCodeCompat(info: PackageInfo): Long {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      info.longVersionCode
    } else {
      info.versionCode.toLong()
    }
  }

  @Suppress("DEPRECATION")
  private fun extractSignaturesSha256(info: PackageInfo): Set<String> {
    val signatures: Array<Signature> =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val signingInfo = info.signingInfo
        when {
          signingInfo == null -> emptyArray()
          signingInfo.hasMultipleSigners() -> signingInfo.apkContentsSigners
          else -> signingInfo.signingCertificateHistory
        }
      } else {
        info.signatures ?: emptyArray()
      }

    return signatures.map { sig ->
      val digest = MessageDigest.getInstance("SHA-256").digest(sig.toByteArray())
      digest.joinToString(":") { "%02X".format(it) }
    }.toSet()
  }
}
