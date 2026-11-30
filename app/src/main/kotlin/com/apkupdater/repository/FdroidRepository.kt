package com.apkupdater.repository

import android.os.Build
import android.util.Log
import com.apkupdater.data.fdroid.FdroidApp
import com.apkupdater.data.fdroid.FdroidData
import com.apkupdater.data.fdroid.FdroidUpdate
import com.apkupdater.data.fdroid.toAppUpdate
import com.apkupdater.data.ui.AppInstalled
import com.apkupdater.data.ui.Source
import com.apkupdater.data.ui.getApp
import com.apkupdater.prefs.Prefs
import com.apkupdater.service.FdroidService
import com.google.gson.Gson
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import java.io.InputStream
import java.util.jar.JarInputStream


class FdroidRepository(
    private val service: FdroidService,
    private val url: String,
    private val source: Source,
    private val prefs: Prefs,
) {
    private val arch = Build.SUPPORTED_ABIS.toSet()
    private val api = Build.VERSION.SDK_INT

    fun updates(apps: List<AppInstalled>) = flow {
        val response = service.getJar("${url}index-v1.jar")
        val (packages, fdroidApps) = jarToJson(response.byteStream())
        val installedApps = apps.associateBy { it.packageName }
        val updates = fdroidApps
            .asSequence()
            .mapNotNull { app ->
                val installed = installedApps[app.packageName] ?: return@mapNotNull null
                if (!filterSignature(installed, app)) return@mapNotNull null

                val apk = selectLatestCompatiblePackage(
                    packages = packages[app.packageName].orEmpty(),
                    sdk = api,
                    supportedAbis = arch,
                    installedVersionCode = installed.versionCode,
                    ignoreAlpha = prefs.ignoreAlpha.get(),
                    ignoreBeta = prefs.ignoreBeta.get(),
                    ignorePreRelease = prefs.ignorePreRelease.get(),
                ) ?: return@mapNotNull null

                FdroidUpdate(apk, app)
            }
            .parseUpdates(apps)
        emit(updates)
    }.catch {
        emit(emptyList())
        Log.e("FdroidRepository", "Error looking for updates.", it)
    }

    fun search(text: String) = flow {
        val response = service.getJar("${url}index-v1.jar")
        val (packages, fdroidApps) = jarToJson(response.byteStream())
        val updates = fdroidApps
            .asSequence()
            .filter {
                it.name.contains(text, ignoreCase = true) ||
                    it.packageName.contains(text, ignoreCase = true) ||
                    packages[it.packageName].orEmpty().any { pkg -> pkg.apkName.contains(text, ignoreCase = true) }
            }
            .mapNotNull { app ->
                val apk = selectLatestCompatiblePackage(
                    packages = packages[app.packageName].orEmpty(),
                    sdk = api,
                    supportedAbis = arch,
                    installedVersionCode = null,
                    ignoreAlpha = prefs.ignoreAlpha.get(),
                    ignoreBeta = prefs.ignoreBeta.get(),
                    ignorePreRelease = prefs.ignorePreRelease.get(),
                ) ?: return@mapNotNull null
                FdroidUpdate(apk, app)
            }
            .parseUpdates(null)
        emit(Result.success(updates))
    }.catch {
        emit(Result.failure(it))
        Log.e("FdroidRepository", "Error searching.", it)
    }

    private fun Sequence<FdroidUpdate>.parseUpdates(apps: List<AppInstalled>?) = this
        .filter { it.apk.minSdkVersion <= api }
        .filter { filterArch(it) }
        .filter { filterAlpha(it) }
        .filter { filterBeta(it) }
        .map { it.toAppUpdate(apps?.getApp(it.app.packageName), source, url) }
        .toList()

    private fun filterSignature(installed: AppInstalled, update: FdroidApp) = when {
        update.allowedAPKSigningKeys.isEmpty() -> true
        installed.signatureSha256.isEmpty() -> true
        update.allowedAPKSigningKeys.contains(installed.signatureSha256) -> true
        else -> false
    }

    private fun filterAlpha(update: FdroidUpdate) = when {
        prefs.ignoreAlpha.get() && update.apk.versionName.contains("alpha", true) -> false
        else -> true
    }

    private fun filterBeta(update: FdroidUpdate) = when {
        prefs.ignoreBeta.get() && update.apk.versionName.contains("beta", true) -> false
        else -> true
    }

    private fun filterArch(update: FdroidUpdate) = when {
        update.apk.nativecode.isEmpty() -> true
        update.apk.nativecode.intersect(arch).isNotEmpty() -> true
        else -> false
    }

    private fun jarToJson(stream: InputStream): FdroidData {
        JarInputStream(stream).use { jar ->
            var entry = jar.nextJarEntry
            while (entry != null) {
                if (entry.name == "index-v1.json") {
                    return Gson().fromJson(jar.reader(), FdroidData::class.java)
                }
                entry = jar.nextJarEntry
            }
        }
        return FdroidData()
    }

}

internal fun selectLatestCompatiblePackage(
    packages: List<com.apkupdater.data.fdroid.FdroidPackage>,
    sdk: Int,
    supportedAbis: Set<String>,
    installedVersionCode: Long?,
    ignoreAlpha: Boolean,
    ignoreBeta: Boolean,
    ignorePreRelease: Boolean = false,
) = packages.asSequence()
    .filter { it.minSdkVersion <= sdk }
    .filter { it.nativecode.isEmpty() || it.nativecode.any(supportedAbis::contains) }
    .filter { installedVersionCode == null || (it.versionCode > installedVersionCode) }
    .filterNot {
        isIgnoredRelease(
            version = it.versionName,
            ignorePreRelease = ignorePreRelease,
            ignoreAlpha = ignoreAlpha,
            ignoreBeta = ignoreBeta,
        )
    }
    .maxByOrNull { it.versionCode }
