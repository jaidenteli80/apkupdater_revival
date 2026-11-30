package com.apkupdater.repository

import android.net.Uri
import android.os.Build
import androidx.core.net.toUri
import android.util.Log
import com.apkupdater.BuildConfig
import com.apkupdater.data.github.GitHubApps
import com.apkupdater.data.github.GitHubRelease
import com.apkupdater.data.github.GitHubReleaseAsset
import com.apkupdater.data.ui.AppInstalled
import com.apkupdater.data.ui.AppUpdate
import com.apkupdater.data.ui.GitHubSource
import com.apkupdater.data.ui.Link
import com.apkupdater.data.ui.getApp
import com.apkupdater.prefs.Prefs
import com.apkupdater.service.GitHubService
import com.apkupdater.util.cleanVersion
import com.apkupdater.util.combine
import com.apkupdater.util.filterVersionTag
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flow


class GitHubRepository(
    private val service: GitHubService,
    private val prefs: Prefs,
) {

    fun updates(apps: List<AppInstalled>) = flow {
        val checks = mutableListOf(selfCheck())

        GitHubApps.forEachIndexed { i, (packageName, user, repo, extra) ->
            if (i != 0) {
                apps.getApp(packageName)?.version?.let { installedVersion ->
                    checks.add(checkApp(apps, user, repo, packageName, installedVersion, extra))
                }
            }
        }

        checks.combine { all ->
            emit(all.flatMap { it })
        }.collect()
    }.catch {
        emit(emptyList())
        Log.e("GitHubRepository", "Error fetching releases.", it)
    }

    fun selfUpdates(): Flow<List<AppUpdate>> = selfCheck()

    fun search(text: String) = flow {
        val checks = mutableListOf<Flow<List<AppUpdate>>>()

        GitHubApps.forEach { (packageName, user, repo, _) ->
            val matchesQuery = sequenceOf(repo, user, packageName)
                .any { it.contains(other = text, ignoreCase = true) }
            if (matchesQuery) {
                checks.add(checkApp(null, user, repo, packageName, "?", null))
            }
        }

        if (checks.isEmpty()) {
            emit(Result.success(emptyList()))
        } else {
            checks.combine { all ->
                val r = all.flatMap { it }
                emit(Result.success(r))
            }.collect()
        }
    }.catch {
        emit(Result.failure(it))
        Log.e("GitHubRepository", "Error searching.", it)
    }

    private fun selfCheck() = flow {
        val selfUpdate = service.getReleases("jaidenteli80", "apkupdater_revival")
            .asSequence()
            .filterNot { it.draft }
            .filter(::filterPreRelease)
            .mapNotNull { release ->
                val version = parseGitHubReleaseVersion(release) ?: return@mapNotNull null
                val apkAsset = findApkAssetArch(release.assets.orEmpty(), null)
                val downloadUrl = apkAsset.browser_download_url.orEmpty()
                if (
                    downloadUrl.isBlank() ||
                    !isNewerUpdate(
                        version.versionCode,
                        version.versionName,
                        BuildConfig.VERSION_CODE.toLong(),
                        BuildConfig.VERSION_NAME,
                    )
                ) {
                    null
                } else {
                    Triple(release, version, apkAsset)
                }
            }
            .firstOrNull()

        if (selfUpdate == null) {
            emit(emptyList())
        } else {
            val (release, version, apkAsset) = selfUpdate
            emit(
                listOf(
                    AppUpdate(
                        name = "APKUpdater Revival",
                        packageName = BuildConfig.APPLICATION_ID,
                        version = version.versionName,
                        oldVersion = BuildConfig.VERSION_NAME,
                        versionCode = version.versionCode,
                        oldVersionCode = BuildConfig.VERSION_CODE.toLong(),
                        source = GitHubSource,
                        link = Link.Url(apkAsset.browser_download_url.orEmpty(), apkAsset.size),
                        whatsNew = release.body.orEmpty(),
                    ),
                )
            )
        }
    }.catch {
        emit(emptyList())
        Log.e("GitHubRepository", "Error checking self-update.", it)
    }

    private fun checkApp(
        apps: List<AppInstalled>?,
        user: String,
        repo: String,
        packageName: String,
        currentVersion: String,
        extra: Regex?,
    ) = flow {
        val releases = service.getReleases(user, repo)
            .asSequence()
            .filterNot { it.draft }
            .filter(::filterPreRelease)
            .filter { release ->
                when (packageName) {
                    "com.apkupdater.ci" -> release.name.orEmpty().contains("CI-Release-3.x")
                    else -> true
                }
            }
            .filter {
                findApkAssetArch(it.assets.orEmpty(), extra).browser_download_url.orEmpty().isNotBlank()
            }
            .toList()

        val release = releases.firstOrNull()
        val shouldEmitRelease = when {
            release == null -> false
            currentVersion == "?" -> true
            else -> isNewerUpdate(
                0L,
                filterVersionTag(release.tag_name),
                0L,
                currentVersion,
            )
        }
        if (!shouldEmitRelease) {
            emit(emptyList())
        } else {
            val selectedRelease = checkNotNull(release)
            val app = apps?.getApp(packageName)
            val apkAsset = findApkAssetArch(selectedRelease.assets.orEmpty(), extra)
            emit(
                listOf(
                    AppUpdate(
                        name = repo,
                        packageName = packageName,
                        version = cleanVersion(selectedRelease.tag_name),
                        oldVersion = app?.version ?: "?",
                        versionCode = 0L,
                        oldVersionCode = app?.versionCode ?: 0L,
                        source = GitHubSource,
                        link = Link.Url(apkAsset.browser_download_url.orEmpty(), apkAsset.size),
                        whatsNew = selectedRelease.body.orEmpty(),
                        iconUri = if (apps == null) {
                            selectedRelease.author?.avatar_url.orEmpty().toUri()
                        } else {
                            Uri.EMPTY
                        },
                    ),
                ),
            )
        }
    }.catch {
        emit(emptyList())
        Log.e("GitHubRepository", "Error fetching releases for $packageName.", it)
    }

    private fun filterPreRelease(release: GitHubRelease): Boolean =
        !isIgnoredRelease(
            version = "${release.name.orEmpty()} ${release.tag_name}",
            ignorePreRelease = prefs.ignorePreRelease.get(),
            ignoreAlpha = prefs.ignoreAlpha.get(),
            ignoreBeta = prefs.ignoreBeta.get(),
            isPreRelease = release.prerelease,
        )

    private fun isApkAsset(asset: GitHubReleaseAsset): Boolean = when {
        asset.name?.endsWith(".apk", ignoreCase = true) == true -> true
        asset.browser_download_url.orEmpty().toUri().lastPathSegment?.endsWith(".apk", ignoreCase = true) == true -> true
        else -> false
    }

    private fun assetName(asset: GitHubReleaseAsset): String =
        asset.name.orEmpty().ifBlank { asset.browser_download_url.orEmpty().toUri().lastPathSegment.orEmpty() }

    private fun findApkAssetArch(
        assets: List<GitHubReleaseAsset>,
        extra: Regex?,
    ): GitHubReleaseAsset {
        val apks = assets.asSequence()
            .filter(::isApkAsset)
            .filter { filterExtra(it, extra) }
            .toList()

        if (apks.isEmpty()) return GitHubReleaseAsset(0L, "")
        if (apks.size == 1) return apks.first()

        Build.SUPPORTED_ABIS.forEach { abi ->
            apks.firstOrNull { assetName(it).contains(abi, ignoreCase = true) }?.let { return it }
        }

        apks.firstOrNull {
            val name = assetName(it)
            name.contains("universal", ignoreCase = true) ||
                name.contains("noarch", ignoreCase = true)
        }?.let { return it }

        val knownAbis = listOf("arm64-v8a", "armeabi-v7a", "armeabi", "x86_64", "x86")
        val hasArchitectureVariants = apks.any { asset ->
            knownAbis.any { abi -> assetName(asset).contains(abi, ignoreCase = true) }
        }
        if (hasArchitectureVariants) return GitHubReleaseAsset(0L, "")

        return apks.maxByOrNull { it.size } ?: GitHubReleaseAsset(0L, "")
    }

    private fun filterExtra(asset: GitHubReleaseAsset, extra: Regex?) = when(extra) {
        null -> true
        else -> asset.browser_download_url.orEmpty().matches(extra)
    }

}
