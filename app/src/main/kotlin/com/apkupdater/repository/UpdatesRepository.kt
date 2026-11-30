package com.apkupdater.repository

import android.util.Log
import com.apkupdater.data.ui.AppInstalled
import com.apkupdater.data.ui.AppUpdate
import com.apkupdater.prefs.Prefs
import com.apkupdater.util.cleanVersion
import io.github.g00fy2.versioncompare.Version
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock


class UpdatesRepository(
    private val appsRepository: AppsRepository,
    private val gitHubRepository: GitHubRepository,
    private val fdroidRepository: FdroidRepository,
    @Suppress("unused") private val izzyRepository: FdroidRepository,
    private val aptoideRepository: AptoideRepository,
    private val apkPureRepository: ApkPureRepository,
    private val gitLabRepository: GitLabRepository,
    private val prefs: Prefs,
) {

    fun updates(): Flow<List<AppUpdate>> = channelFlow {
        appsRepository.getApps().collect { result ->
            result.onSuccess { apps ->
                val filtered = apps.filterNot(AppInstalled::ignored)
                val allUpdates = mutableMapOf<String, AppUpdate>()
                val updatesMutex = Mutex()
                val ignoredVersions = prefs.ignoredVersions.get().toHashSet()

                val sources = mutableListOf<Flow<List<AppUpdate>>>()
                
                fun addSource(flow: Flow<List<AppUpdate>>, name: String) {
                    sources.add(
                        flow.catch { e ->
                            Log.e("UpdatesRepository", "Error in source $name", e)
                            emit(emptyList())
                        },
                    )
                }

                if (prefs.useGitHub.get()) {
                    addSource(gitHubRepository.updates(filtered), "GitHub")
                } else {
                    addSource(gitHubRepository.selfUpdates(), "APKUpdater")
                }
                if (prefs.useFdroid.get()) addSource(fdroidRepository.updates(filtered), "Fdroid")
                if (prefs.useIzzy.get()) addSource(izzyRepository.updates(filtered), "Izzy")
                if (prefs.useAptoide.get()) addSource(aptoideRepository.updates(filtered), "Aptoide")
                if (prefs.useApkPure.get()) addSource(apkPureRepository.updates(filtered), "ApkPure")
                if (prefs.useGitLab.get()) addSource(gitLabRepository.updates(filtered), "GitLab")

                if (sources.isEmpty()) {
                    send(emptyList())
                    return@onSuccess
                }

                sources.forEach { sourceFlow ->
                    launch(Dispatchers.IO) {
                        sourceFlow.catch { e ->
                            Log.e("UpdatesRepository", "Error collecting source", e)
                            emit(emptyList())
                        }.collect { sourceUpdates ->
                            Log.d("UpdatesRepository", "Source returned ${sourceUpdates.size} update(s)")
                            updatesMutex.withLock {
                                sourceUpdates.forEach { update ->
                                    if (update.id !in ignoredVersions) {
                                        val existing = allUpdates[update.packageName]
                                        val shouldReplace = existing?.let { current ->
                                            isNewerUpdate(
                                                update.versionCode,
                                                update.version,
                                                current.versionCode,
                                                current.version,
                                            )
                                        } ?: true
                                        if (shouldReplace) {
                                            val app = apps.find { it.packageName == update.packageName }
                                            allUpdates[update.packageName] = update.copy(isPersistent = app?.isPersistent ?: false)
                                        }
                                    }
                                }
                                val sortedList = allUpdates.values
                                    .sortedBy { it.name.ifEmpty { it.packageName }.lowercase() }
                                send(sortedList)
                            }
                        }
                    }
                }
            }.onFailure {
                Log.e("UpdatesRepository", "Error getting apps", it)
                send(emptyList())
            }
        }
    }

    fun ignoreVersion(id: Int) {
        val ignored = prefs.ignoredVersions.get().toMutableList()
        ignored.add(id)
        prefs.ignoredVersions.put(ignored)
    }

}

internal fun isNewerUpdate(
    candidateVersionCode: Long,
    candidateVersion: String,
    existingVersionCode: Long,
    existingVersion: String,
): Boolean {
    if (candidateVersionCode > 0 && existingVersionCode > 0) {
        return candidateVersionCode > existingVersionCode
    }

    return runCatching {
        Version(cleanVersion(candidateVersion)) > Version(cleanVersion(existingVersion))
    }.getOrDefault(defaultValue = false)
}
