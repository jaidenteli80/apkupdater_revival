package com.apkupdater.data.github


data class GitHubRelease(
    val name: String? = null,
    val prerelease: Boolean = false,
    val draft: Boolean = false,
    val assets: List<GitHubReleaseAsset>? = emptyList(),
    val tag_name: String = "",
    val author: GitHubAuthor? = null,
    val body: String? = ""
)
