package com.apkupdater.repository

import com.apkupdater.data.github.GitHubRelease

internal data class GitHubReleaseVersion(
    val versionName: String,
    val versionCode: Long,
)

private val releaseVersionPattern = Regex(
    """(?<![A-Za-z0-9])v?(\d+\.\d+(?:\.\d+)?(?:-(?:alpha|beta|rc|preview|dev)[0-9A-Za-z.-]*)?)""",
    RegexOption.IGNORE_CASE,
)
private val releaseVersionCodePattern = Regex(
    """(?i)APKUPDATER_VERSION_CODE\s*[:=]\s*(\d+)""",
)
private val taggedVersionCodePattern = Regex(
    """(?i)(?:build|code)-?(\d+)(?:$|[-+])""",
)
private val legacyVersionCodePattern = Regex("""\((\d+)\)""")

internal fun parseGitHubReleaseVersion(release: GitHubRelease): GitHubReleaseVersion? {
    val versionName = releaseVersionPattern.find(release.tag_name)?.groupValues?.get(1)
        ?: releaseVersionPattern.find(release.name.orEmpty())?.groupValues?.get(1)
        ?: return null

    val versionCode = releaseVersionCodePattern.find(release.body.orEmpty())?.groupValues?.get(1)?.toLongOrNull()
        ?: taggedVersionCodePattern.find(release.tag_name)?.groupValues?.get(1)?.toLongOrNull()
        ?: legacyVersionCodePattern.find(release.name.orEmpty())?.groupValues?.get(1)?.toLongOrNull()
        ?: 0L

    return GitHubReleaseVersion(versionName, versionCode)
}
