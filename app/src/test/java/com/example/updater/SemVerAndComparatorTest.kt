package com.example.updater

import com.example.updater.model.SemVer
import com.example.updater.model.VersionComparator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SemVerAndComparatorTest {

  @Test
  fun `parses valid semantic versions with optional v prefix and prerelease`() {
    val stable = SemVer.parseOrNull("v1.2.3")
    assertNotNull(stable)
    assertEquals(1, stable!!.major)
    assertEquals(2, stable.minor)
    assertEquals(3, stable.patch)
    assertFalse(stable.isPrerelease)

    val beta = SemVer.parseOrNull("1.2.3-beta.2+build45")
    assertNotNull(beta)
    assertTrue(beta!!.isPrerelease)
    assertTrue(stable > beta)
  }

  @Test
  fun `returns null for invalid semantic version`() {
    assertNull(SemVer.parseOrNull("not-a-version"))
    assertNull(SemVer.parseOrNull("1.2"))
  }

  @Test
  fun `prerelease numeric identifiers compare numerically`() {
    val b2 = SemVer.parseOrNull("1.0.0-beta.2")!!
    val b10 = SemVer.parseOrNull("1.0.0-beta.10")!!
    assertTrue(b10 > b2)
  }

  @Test
  fun `version comparator blocks downgrades and equal versionCode`() {
    assertFalse(
      VersionComparator.isUpdateAvailable(
        installedVersionName = "1.0.1",
        installedVersionCode = 5L,
        candidateVersionName = "1.0.2",
        candidateVersionCode = 5L,
      )
    )
    assertFalse(
      VersionComparator.isUpdateAvailable(
        installedVersionName = "1.0.1",
        installedVersionCode = 5L,
        candidateVersionName = "1.0.0",
        candidateVersionCode = 4L,
      )
    )
    assertFalse(
      VersionComparator.isUpdateAvailable(
        installedVersionName = "1.0.0",
        installedVersionCode = 1L,
        candidateVersionName = "1.0.1",
        candidateVersionCode = null,
      )
    )
  }

  @Test
  fun `version comparator accepts valid upgrade with higher versionCode`() {
    assertTrue(
      VersionComparator.isUpdateAvailable(
        installedVersionName = "1.0.0",
        installedVersionCode = 1L,
        candidateVersionName = "1.0.1",
        candidateVersionCode = 2L,
      )
    )
  }
}
