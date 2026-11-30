package com.apkupdater.repository

import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.net.toUri
import com.apkupdater.data.gitlab.GitLabApps
import com.apkupdater.data.gitlab.GitLabAssets
import com.apkupdater.data.ui.AppInstalled
import com.apkupdater.data.ui.AppUpdate
import com.apkupdater.data.ui.GitLabSource
import com.apkupdater.data.ui.Link
import com.apkupdater.data.ui.getApp
import com.apkupdater.prefs.Prefs
import com.apkupdater.service.GitLabService
import com.apkupdater.util.combine
import com.apkupdater.util.filterVersionTag
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flow


class GitLabRepository(
    private val service: GitLabService,
    private val prefs: Prefs,
) {

    fun updates(apps: List<AppInstalled>) = flow {
        val checks = mutableListOf<Flow<List<AppUpdate>>>()

        GitLabApps.forEach { (packageName, user, repo) ->
            apps.getApp(packageName)?.version?.let { installedVersion ->
                checks.add(checkApp(apps, user, repo, packageName, installedVersion))
            }
        }

        if (checks.isEmpty()) {
            emit(emptyList())
        } else {
            checks.combine { all ->
                emit(all.flatMap { it })
            }.collect()
        }
    }.catch {
        emit(emptyList())
        Log.e("GitLabRepository", "Error fetching releases.", it)
    }

    fun search(text: String) = flow {
        val checks = mutableListOf<Flow<List<AppUpdate>>>()

        GitLabApps.forEach { (packageName, user, repo) ->
            if (repo.contains(other = text, ignoreCase = true) 
                || user.contains(other = text, ignoreCase = true) 
                || packageName.contains(other = text, ignoreCase = true)) {
                checks.add(checkApp(null, user, repo, packageName, "?"))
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
        Log.e("GitLabRepository", "Error searching.", it)
    }

    private fun checkApp(
        apps: List<AppInstalled>?,
        user: String,
        repo: String,
        packageName: String,
        currentVersion: String,
    ) = flow {
        val ignorePreRelease = prefs.ignorePreRelease.get()
        val ignoreAlpha = prefs.ignoreAlpha.get()
        val ignoreBeta = prefs.ignoreBeta.get()
        val release = service.getReleases(user, repo).firstOrNull { (tagName, _, assets, _) ->
            val version = filterVersionTag(tagName)
            val releaseAllowed = !isIgnoredRelease(
                version = tagName,
                ignorePreRelease = ignorePreRelease,
                ignoreAlpha = ignoreAlpha,
                ignoreBeta = ignoreBeta,
            )
            val versionIsNew = when (currentVersion) {
                "?" -> true
                else -> isNewerUpdate(0L, version, 0L, currentVersion)
            }
            val hasApk = findApkAsset(assets).isNotEmpty()
            when {
                !releaseAllowed -> false
                !versionIsNew -> false
                else -> hasApk
            }
        }

        if (release == null) {
            emit(emptyList())
        } else {
            val app = apps?.getApp(packageName)
            val apk = findApkAsset(release.assets)
            emit(
                listOf(
                    AppUpdate(
                        name = repo,
                        packageName = packageName,
                        version = release.tag_name,
                        oldVersion = app?.version ?: "?",
                        versionCode = 0L,
                        oldVersionCode = app?.versionCode ?: 0L,
                        source = GitLabSource,
                        link = Link.Url(apk),
                        whatsNew = release.description,
                        iconUri = if (apps == null) release.author.avatar_url.toUri() else Uri.EMPTY,
                    ),
                ),
            )
        }
    }.catch {
        emit(emptyList())
        Log.e("GitLabRepository", "Error fetching releases for $packageName.", it)
    }

    private fun findApkAsset(assets: GitLabAssets): String {
        data class Candidate(val name: String, val url: String)

        val candidates = assets.links.mapNotNull { asset ->
            val url = asset.direct_asset_url?.takeIf(String::isNotBlank) ?: asset.url
            val name = asset.name.orEmpty().ifBlank { url.toUri().lastPathSegment.orEmpty() }
            val isApk = when {
                name.endsWith(".apk", ignoreCase = true) -> true
                url.toUri().lastPathSegment?.endsWith(".apk", ignoreCase = true) == true -> true
                else -> false
            }
            if (isApk) Candidate(name, url) else null
        }
        if (candidates.isEmpty()) return ""
        if (candidates.size == 1) return candidates.first().url

        Build.SUPPORTED_ABIS.forEach { abi ->
            candidates.firstOrNull { it.name.contains(abi, ignoreCase = true) }?.let { return it.url }
        }
        candidates.firstOrNull {
            it.name.contains("universal", ignoreCase = true) ||
                it.name.contains("noarch", ignoreCase = true)
        }?.let { return it.url }

        val knownAbis = listOf("arm64-v8a", "armeabi-v7a", "armeabi", "x86_64", "x86")
        val hasArchitectureVariants = candidates.any { candidate ->
            knownAbis.any { abi -> candidate.name.contains(abi, ignoreCase = true) }
        }
        return if (hasArchitectureVariants) "" else candidates.first().url
    }

}
