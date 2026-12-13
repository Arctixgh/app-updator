# RelayHub Testing Guide

## 1. Automated Unit & Robolectric Tests

Run the local JVM and Robolectric test suite:

```bash
./gradlew :app:testDebugUnitTest
```

Covered automated scenarios:
- **Semantic Versioning & Downgrade Protection** (`SemVerAndComparatorTest`):
  - `MAJOR.MINOR.PATCH` and prerelease (`-beta.1` < `1.0.0`) ordering
  - Strict `versionCode` comparison blocking equal or lower `versionCode`
- **Release Metadata & Checksum Parsing** (`ReleaseMetadataParserTest`):
  - Extracting `versionCode`, `minSdk`, `sha256`, and `app-release.apk` from GitHub Release JSON
  - Parsing `.sha256` checksum files (`sha256sum` multi-line and single-line formats)
  - Rejecting insecure `http://` APK assets
- **Resumable Downloader & Integrity Failures** (`ResumableApkDownloaderTest`):
  - Fresh full APK download over HTTPS (`MockWebServer`)
  - Interrupted transfer followed by HTTP `206 Partial Content` `Range: bytes=` resume
  - Fallback clean restart when server responds with `200 OK` instead of `206`
  - Exponential backoff retry on transient `5xx` / connection failures
  - Non-HTTPS URL rejection
- **Security Verifier & Corrupted APKs** (`ApkSecurityVerifierTest`):
  - Validating matching SHA-256 digests and rejecting corrupted/tampered files with wrong checksums
- **UI & Settings Flows** (`RelayHubRobolectricTest`):
  - Verifies Hub, Releases, Diagnostics, and Settings navigation and primary controls via Compose test tags.

---

## 2. End-to-End Device / Emulator Verification Matrix

### Scenario A: Fresh Installation
1. Build and install version `1.0.0` (`versionCode = 1`):
   ```bash
   ./gradlew :app:installDebug -PAPP_VERSION_NAME=1.0.0 -PAPP_VERSION_CODE=1
   ```
2. Open RelayHub -> Settings -> verify installed version shows `v1.0.0 (code 1)`.
3. Point **GitHub Releases Source** to your test repository (`owner/repo`).

### Scenario B: Normal Update Flow
1. Publish a GitHub release `v1.0.1` (`versionCode = 2`) signed with the **same keystore** as the installed app.
2. Return RelayHub to the foreground (or tap **Check for Updates** / wait for WorkManager).
3. Confirm:
   - Hub displays `Update Available: v1.0.1` and notification appears (if notifications enabled).
   - Tap **Download Update** (or let auto-download start on Wi-Fi).
   - Verify live percentage, MB progress, and speed update smoothly while switching tabs.
   - Once downloaded, verify all 4 checks pass in **Security Verification Gate** (SHA-256, Package Name, Signing Cert, Version Code).
   - Tap **Install Update** -> grant **Install unknown apps** if prompted -> confirm Android system installer dialog.
   - Relaunch RelayHub and confirm installed version is now `v1.0.1 (code 2)` and update cache was cleaned up.

### Scenario C: Interrupted & Resumed Download
1. Start downloading a release APK.
2. Tap **Pause** (or toggle Airplane Mode mid-download).
3. Check **Diagnostics -> Update Download Cache** to confirm `.part` partial buffer is retained.
4. Restore network / tap **Resume** and confirm download continues from the partial byte offset (`Resumed download via HTTP 206` in Diagnostics Audit Log).

### Scenario D: Failed Download & Retry
1. Disconnect network and tap **Check for Updates** or **Download Update**.
2. Confirm transient backoff retries appear in **Diagnostics** and error state surfaces **Retry** without crashing.
3. Reconnect network and tap **Retry** to recover cleanly.

### Scenario E: Corrupted APK / Tampered Checksum / Mismatched Signature
1. Publish a test release where the `.sha256` checksum does not match `app-release.apk` (or upload an APK signed with a different keystore).
2. Download the release in RelayHub.
3. Confirm `ApkSecurityVerifier` blocks installation with `SECURITY_VERIFICATION` error, deletes the invalid APK from `filesDir/updates/`, and never opens `PackageInstaller`.
