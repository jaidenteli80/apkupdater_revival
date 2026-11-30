package com.apkupdater.repository

import android.util.Log
import com.apkupdater.data.apkpure.AppInfoForUpdate
import com.apkupdater.data.apkpure.AppUpdateResponse
import com.apkupdater.data.apkpure.DeviceHeader
import com.apkupdater.data.apkpure.GetAppUpdate
import com.apkupdater.data.apkpure.toAppUpdate
import com.apkupdater.data.ui.AppInstalled
import com.apkupdater.data.ui.getApp
import com.apkupdater.data.ui.getSignature
import com.apkupdater.prefs.Prefs
import com.apkupdater.service.ApkPureService
import com.google.gson.GsonBuilder
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow


class ApkPureRepository(
    private val service: ApkPureService,
    private val prefs: Prefs,
) {

    private val header = GsonBuilder().create().toJson(DeviceHeader())

    fun updates(apps: List<AppInstalled>) = flow {
        val info = apps.map { (_, packageName, _, versionCode) ->
            AppInfoForUpdate(packageName, versionCode)
        }
        val (_, appUpdates) = service.getAppUpdate(header, GetAppUpdate(info))
        val updates = appUpdates.asSequence()
            .filter { (packageName, _, _, signatures) ->
                filterSignature(signatures, apps.getSignature(packageName))
            }
            .filter(::filterPreRelease)
            .map { response ->
                val (packageName) = response
                response.toAppUpdate(apps.getApp(packageName))
            }
            .toList()
        emit(updates)
    }.catch {
        Log.e("ApkPureRepository", it.message, it)
        emit(emptyList())
    }

    fun search(text: String) = flow {
        val (_, searchData) = service.search(header, text)
        val info = searchData.data.asSequence()
            .mapNotNull { (results) ->
                results.firstOrNull()?.let { (isAd, appInfo) ->
                    if (isAd) {
                        null
                    } else {
                        val (packageName) = appInfo
                        AppInfoForUpdate(package_name = packageName, version_code = 0L, is_system = false)
                    }
                }
            }
            .toList()
        val (_, appUpdates) = service.getAppUpdate(header, GetAppUpdate(info))
        val updates = appUpdates.asSequence()
            .filter(::filterPreRelease)
            .map { it.toAppUpdate(null) }
            .toList()
        emit(Result.success(updates))
    }.catch {
        Log.e("ApkPureRepository", it.message, it)
        emit(Result.failure(it))
    }

    private fun filterPreRelease(update: AppUpdateResponse): Boolean =
        !isIgnoredRelease(
            version = update.version_name,
            ignorePreRelease = prefs.ignorePreRelease.get(),
            ignoreAlpha = prefs.ignoreAlpha.get(),
            ignoreBeta = prefs.ignoreBeta.get(),
        )

    private fun filterSignature(signatures: List<String>, signature: String) = when {
        signatures.isEmpty() -> true
        signature.isEmpty() -> true
        signatures.any { it.equals(signature, ignoreCase = true) } -> true
        else -> false
    }

}
