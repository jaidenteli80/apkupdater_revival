package com.apkupdater.repository

import android.util.Log
import com.apkupdater.data.ui.AppUpdate
import com.apkupdater.prefs.Prefs
import com.apkupdater.util.combine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flow

class SearchRepository(
    private val fdroidRepository: FdroidRepository,
    private val izzyRepository: FdroidRepository,
    private val aptoideRepository: AptoideRepository,
    private val gitHubRepository: GitHubRepository,
    private val apkPureRepository: ApkPureRepository,
    private val gitLabRepository: GitLabRepository,
    private val prefs: Prefs,
) {

    fun search(text: String) = flow {
        val sources = mutableListOf<Flow<Result<List<AppUpdate>>>>()
        if (prefs.useFdroid.get()) sources.add(fdroidRepository.search(text))
        if (prefs.useIzzy.get()) sources.add(izzyRepository.search(text))
        if (prefs.useAptoide.get()) sources.add(aptoideRepository.search(text))
        if (prefs.useGitHub.get()) sources.add(gitHubRepository.search(text))
        if (prefs.useApkPure.get()) sources.add(apkPureRepository.search(text))
        if (prefs.useGitLab.get()) sources.add(gitLabRepository.search(text))

        if (sources.isNotEmpty()) {
            sources.combine { sourceResults ->
                val results = sourceResults.mapNotNull { it.getOrNull() }
                val failures = sourceResults.mapNotNull { it.exceptionOrNull() }

                if (results.isEmpty() && failures.isNotEmpty()) {
                    val failure = failures.first()
                    failures.drop(1).forEach(failure::addSuppressed)
                    emit(Result.failure(failure))
                } else {
                    val flattened = results.asSequence()
                        .flatten()
                        .groupBy(AppUpdate::packageName)
                        .values
                        .asSequence()
                        .map { updates ->
                            updates.reduce { current, candidate ->
                                if (
                                    isNewerUpdate(
                                        candidate.versionCode,
                                        candidate.version,
                                        current.versionCode,
                                        current.version,
                                    )
                                ) candidate else current
                            }
                        }
                        .sortedBy(AppUpdate::name)
                        .toList()
                    emit(Result.success(flattened))
                }
            }.collect()
        } else {
            emit(Result.success(emptyList()))
        }
    }.catch {
        emit(Result.failure(it))
        Log.e("SearchRepository", "Error searching.", it)
    }

}
