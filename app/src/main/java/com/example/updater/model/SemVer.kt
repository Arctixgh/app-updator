package com.example.updater.model

/**
 * Semantic Versioning (SemVer 2.0.0) parser and comparator.
 * Supports optional leading 'v', MAJOR.MINOR.PATCH, prerelease (-beta.1), and build metadata (+123).
 */
data class SemVer(
  val major: Int,
  val minor: Int,
  val patch: Int,
  val preRelease: List<String> = emptyList(),
  val raw: String = "$major.$minor.$patch",
) : Comparable<SemVer> {

  val isPrerelease: Boolean
    get() = preRelease.isNotEmpty()

  override fun compareTo(other: SemVer): Int {
    if (major != other.major) return major.compareTo(other.major)
    if (minor != other.minor) return minor.compareTo(other.minor)
    if (patch != other.patch) return patch.compareTo(other.patch)

    // Normal version has higher precedence than pre-release version (1.0.0 > 1.0.0-alpha)
    if (preRelease.isEmpty() && other.preRelease.isEmpty()) return 0
    if (preRelease.isEmpty()) return 1
    if (other.preRelease.isEmpty()) return -1

    val maxSize = maxOf(preRelease.size, other.preRelease.size)
    for (i in 0 until maxSize) {
      val left = preRelease.getOrNull(i) ?: return -1
      val right = other.preRelease.getOrNull(i) ?: return 1
      if (left == right) continue

      val leftNum = left.toLongOrNull()
      val rightNum = right.toLongOrNull()
      return when {
        leftNum != null && rightNum != null -> leftNum.compareTo(rightNum)
        leftNum != null -> -1 // Numeric identifiers always have lower precedence than non-numeric
        rightNum != null -> 1
        else -> left.compareTo(right)
      }
    }
    return 0
  }

  override fun toString(): String =
    buildString {
      append("$major.$minor.$patch")
      if (preRelease.isNotEmpty()) {
        append("-")
        append(preRelease.joinToString("."))
      }
    }

  companion object {
    private val SEMVER_REGEX =
      Regex("""^v?(\d+)\.(\d+)\.(\d+)(?:-([0-9A-Za-z.-]+))?(?:\+([0-9A-Za-z.-]+))?$""")

    fun parseOrNull(input: String): SemVer? {
      val trimmed = input.trim()
      val match = SEMVER_REGEX.matchEntire(trimmed) ?: return null
      val major = match.groupValues[1].toIntOrNull() ?: return null
      val minor = match.groupValues[2].toIntOrNull() ?: return null
      val patch = match.groupValues[3].toIntOrNull() ?: return null
      val pre =
        match.groupValues[4]
          .takeIf { it.isNotBlank() }
          ?.split('.')
          ?.filter { it.isNotBlank() }
          ?: emptyList()
      return SemVer(major = major, minor = minor, patch = patch, preRelease = pre, raw = trimmed)
    }
  }
}

/**
 * Evaluates whether a candidate release is strictly newer and safe to install over the running build.
 * Requires versionCode validation alongside semantic versioning to prevent downgrades.
 */
object VersionComparator {
  fun isUpdateAvailable(
    installedVersionName: String,
    installedVersionCode: Long,
    candidateVersionName: String,
    candidateVersionCode: Long?,
  ): Boolean {
    // Reject if candidate has no valid positive versionCode or would downgrade/reinstall same code
    if (candidateVersionCode == null || candidateVersionCode <= installedVersionCode) {
      return false
    }

    val installedSemVer = SemVer.parseOrNull(installedVersionName)
    val candidateSemVer = SemVer.parseOrNull(candidateVersionName)

    return if (installedSemVer != null && candidateSemVer != null) {
      // Allow upgrade when SemVer increases OR when versionCode strictly increased on hotfix/build
      candidateSemVer >= installedSemVer
    } else {
      true
    }
  }
}
