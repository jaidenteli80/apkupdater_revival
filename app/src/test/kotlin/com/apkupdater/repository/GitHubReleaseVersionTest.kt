package com.apkupdater.repository

import com.apkupdater.data.github.GitHubAuthor
import com.apkupdater.data.github.GitHubRelease
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GitHubReleaseVersionTest {

    @Test
    fun parsesVersionAndCodeFromReleaseTagAndBody() {
        val release = GitHubRelease(
            name = "APKUpdater Revival 3.0.0",
            tag_name = "v3.0.0-build-314",
            body = "Release notes\n<!-- APKUPDATER_VERSION_CODE: 314 -->",
            prerelease = false,
            assets = emptyList(),
            author = GitHubAuthor(""),
        )

        assertEquals(GitHubReleaseVersion("3.0.0", 314), parseGitHubReleaseVersion(release))
    }

    @Test
    fun parsesPrereleaseFromTagAndLegacyCodeFromName() {
        val release = GitHubRelease(
            name = "3.1.0-rc.2 (325)",
            tag_name = "v3.1.0-rc.2",
            prerelease = true,
            assets = emptyList(),
            author = GitHubAuthor(""),
        )

        assertEquals(GitHubReleaseVersion("3.1.0-rc.2", 325), parseGitHubReleaseVersion(release))
    }

    @Test
    fun ignoresReleaseWithoutSemanticVersion() {
        val release = GitHubRelease(
            name = "Nightly build",
            tag_name = "nightly-2026-11-02",
            prerelease = true,
            assets = emptyList(),
            author = GitHubAuthor(""),
        )

        assertNull(parseGitHubReleaseVersion(release))
    }
}
