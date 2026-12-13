# RelayHub Automatic Update System — Setup & Architecture Guide

## 1. Overview

RelayHub implements a production-ready, self-contained automatic update system under `com.example.updater` backed by **GitHub Releases** over HTTPS.

### Core Modules
- `com.example.updater.model` — `SemVer` comparator, `VersionComparator` (enforces both semantic versioning and strict `versionCode` upgrade checks), `UpdateState`, `UpdateSettings`, `ReleaseInfo`, and `ApkVerificationReport`.
- `com.example.updater.data` — `UpdateSettingsRepository` (DataStore), `GitHubReleasesApi` (Retrofit + Moshi + `HttpsOnlyInterceptor`), `ReleaseMetadataParser`, and `GitHubReleaseRepository` (rate-limit tracking + exponential backoff).
- `com.example.updater.download` — `ResumableApkDownloader` (HTTP `Range: bytes=` 206 resumability, `.part` temporary buffering, timeouts, backoff retries, cache cleanup) and `NetworkMonitor`.
- `com.example.updater.security` — `ApkSecurityVerifier` (streaming SHA-256 verification, `packageName` match, signing certificate SHA-256 verification, and anti-downgrade `versionCode` verification).
- `com.example.updater.install` — `PackageInstallerEngine` (`PackageInstaller.Session` + `canRequestPackageInstalls()` handling) and `InstallResultReceiver`.
- `com.example.updater.notifications` — `UpdateNotificationController` & `NotificationActionReceiver`.
- `com.example.updater.worker` — `UpdateCheckWorker` (WorkManager periodic checks & background auto-download).

---

## 2. Configuring Your GitHub Repository

1. **Compile-time default (`BuildConfig`)**:
   - By default, `app/build.gradle.kts` reads `GITHUB_REPOSITORY` from the CI environment (`owner/repo`) or Gradle properties `-PGITHUB_REPO_OWNER=... -PGITHUB_REPO_NAME=...`.
   - When built inside GitHub Actions, `BuildConfig.DEFAULT_GITHUB_OWNER` and `BuildConfig.DEFAULT_GITHUB_REPO` are automatically populated from `${{ github.repository }}`.
2. **Runtime configuration**:
   - Open **Settings -> GitHub Releases Source** in the app to edit the `owner` and `repo` at any time without rebuilding.

---

## 3. GitHub Actions Release Pipeline Setup

The workflow in `.github/workflows/release.yml` builds, signs, verifies, and publishes releases automatically.

### Required Repository Secrets
Configure these secrets in **GitHub -> Settings -> Secrets and variables -> Actions**:

| Secret Name | Description |
|---|---|
| `KEYSTORE_BASE64` | Base64-encoded `.jks` signing keystore (`base64 -w 0 my-upload-key.jks`) with key alias `upload` |
| `STORE_PASSWORD` | Password for the release keystore |
| `KEY_PASSWORD` | Password for the `upload` key alias |

> **Important**: Every update APK **must** be signed with the exact same signing key as the installed app, otherwise `ApkSecurityVerifier` and Android's `PackageInstaller` will reject the update.

### Publishing a Release
- **Via Git Tag**:
  ```bash
  git tag v1.0.1
  git push origin v1.0.1
  ```
- **Via Manual Dispatch**:
  Run **Actions -> Android Release Pipeline -> Run workflow**, enter `version_name` (e.g., `1.0.1` or `1.1.0-beta.1`), and optionally leave `version_code` blank to auto-increment above the highest published GitHub Release.

### Expected GitHub Release Structure
The workflow publishes:
- **Tag**: `v1.0.1` (tags with `-alpha`, `-beta`, `-rc` are automatically marked as prereleases for the Beta channel)
- **Assets**:
  - `app-release.apk`
  - `app-release.apk.sha256`
- **Release Notes**:
  Includes `<!-- RELAYHUB_META versionCode=2 minSdk=24 sha256=<64-hex> -->` plus human-readable changelog and checksum summary.

---

## 4. Security Guarantees

1. **HTTPS-Only**: `HttpsOnlyInterceptor` blocks non-HTTPS requests and any redirect to `http://`.
2. **Downgrade Protection**: `VersionComparator` and `ApkSecurityVerifier` both reject any release or APK whose `versionCode <= installedVersionCode`.
3. **SHA-256 Verification**: Downloaded APKs are hashed via streaming `MessageDigest("SHA-256")` and compared against the release checksum before installation is allowed.
4. **Package & Certificate Verification**: `PackageManager.getPackageArchiveInfo` confirms `packageName == context.packageName` and verifies that the archive's signing certificate SHA-256 matches the currently installed application.
5. **Android Installation Restrictions**: Standard apps cannot silently install APKs. RelayHub checks `canRequestPackageInstalls()`, directs users to `Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES` when needed, and awaits Android's `PackageInstaller` `STATUS_SUCCESS` callback before confirming installation.
