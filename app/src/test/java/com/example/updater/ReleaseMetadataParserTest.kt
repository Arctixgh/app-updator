package com.example.updater

import com.example.updater.data.GitHubAssetDto
import com.example.updater.data.GitHubReleaseDto
import com.example.updater.data.ReleaseMetadataParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseMetadataParserTest {

  private val sampleHash = "a".repeat(64)

  @Test
  fun `parses RELAYHUB_META block and selects app-release apk and sha256 asset`() {
    val dto =
      GitHubReleaseDto(
        id = 101L,
        tagName = "v1.0.1",
        name = "RelayHub v1.0.1",
        body =
          """
          <!-- RELAYHUB_META versionCode=2 minSdk=24 sha256=$sampleHash -->
          ## What's Changed
          - Faster resumable downloads
          """
            .trimIndent(),
        prerelease = false,
        publishedAt = "2026-12-13T10:00:00Z",
        assets =
          listOf(
            GitHubAssetDto(
              name = "app-debug.apk",
              browserDownloadUrl = "https://github.com/org/repo/releases/download/v1.0.1/app-debug.apk",
              size = 1024L,
            ),
            GitHubAssetDto(
              name = "app-release.apk",
              browserDownloadUrl = "https://github.com/org/repo/releases/download/v1.0.1/app-release.apk",
              size = 4096L,
            ),
            GitHubAssetDto(
              name = "app-release.apk.sha256",
              browserDownloadUrl =
                "https://github.com/org/repo/releases/download/v1.0.1/app-release.apk.sha256",
              size = 80L,
            ),
          ),
      )

    val parsed = ReleaseMetadataParser.parseRelease(dto)
    assertEquals("1.0.1", parsed.versionName)
    assertEquals(2L, parsed.versionCode)
    assertEquals(24, parsed.minSdk)
    assertEquals(sampleHash, parsed.expectedSha256)
    assertNotNull(parsed.apkAsset)
    assertEquals("app-release.apk", parsed.apkAsset?.name)
    assertEquals("app-release.apk.sha256", parsed.checksumAsset?.name)
    assertTrue(parsed.changelog.contains("Faster resumable downloads"))
  }

  @Test
  fun `ignores non-https apk assets`() {
    val dto =
      GitHubReleaseDto(
        id = 102L,
        tagName = "v1.0.2",
        body = "versionCode: 3",
        assets =
          listOf(
            GitHubAssetDto(
              name = "app-release.apk",
              browserDownloadUrl = "http://insecure.example.com/app-release.apk",
              size = 2048L,
            )
          ),
      )

    val parsed = ReleaseMetadataParser.parseRelease(dto)
    assertNull(parsed.apkAsset)
  }

  @Test
  fun `parses sha256sum file matching target apk filename`() {
    val otherHash = "b".repeat(64)
    val targetHash = "c".repeat(64)
    val content =
      """
      $otherHash  app-debug.apk
      $targetHash  app-release.apk
      """.trimIndent()

    val resolved = ReleaseMetadataParser.parseChecksumAssetContent(content, "app-release.apk")
    assertEquals(targetHash, resolved)
  }
}
