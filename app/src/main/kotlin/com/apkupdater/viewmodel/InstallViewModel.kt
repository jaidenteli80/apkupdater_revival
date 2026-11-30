package com.apkupdater.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.apkupdater.BuildConfig
import com.apkupdater.R
import com.apkupdater.data.ui.AppInstallProgress
import com.apkupdater.data.ui.AppInstallStatus
import com.apkupdater.data.ui.AppUpdate
import com.apkupdater.data.ui.Link
import com.apkupdater.prefs.Prefs
import com.apkupdater.util.Clipboard
import com.apkupdater.util.Downloader
import com.apkupdater.util.InstallLog
import com.apkupdater.util.SessionInstaller
import com.apkupdater.util.SnackBar
import com.apkupdater.util.Stringer
import com.apkupdater.data.snack.TextSnack
import com.apkupdater.util.UpdatesNotification
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

sealed class InstallDialogState {
    data object Idle : InstallDialogState()
    data class PersistentApp(val appName: String) : InstallDialogState()
    data object PermissionRequired : InstallDialogState()
    data object PermissionDenied : InstallDialogState()
    data class SelfUpdateRequired(val selfUpdate: AppUpdate) : InstallDialogState()
    data class GenericError(
        val title: String,
        val message: String,
        val copyText: String = message,
    ) : InstallDialogState()
}


abstract class InstallViewModel(
    protected val downloader: Downloader,
    protected val installer: SessionInstaller,
    protected val prefs: Prefs,
    protected val snackBar: SnackBar,
    protected val stringer: Stringer,
    protected val installLog: InstallLog,
    protected val notification: UpdatesNotification,
    protected val clipboard: Clipboard,
): ViewModel() {

    private var lastProgressUpdate = 0L
    private val maxProgressMap = mutableMapOf<Int, Int>()
    protected val installJobs = ConcurrentHashMap<Int, Job>()
    protected val installNames = ConcurrentHashMap<Int, String>()

    protected val _dialogState = MutableStateFlow<InstallDialogState>(InstallDialogState.Idle)
    val dialogState = _dialogState.asStateFlow()

    private var waitingForPermission = false

    fun dismissDialog() {
        _dialogState.value = InstallDialogState.Idle
    }

    fun copyError(message: String) = viewModelScope.launch {
        val report = buildString {
            appendLine("=== APKUpdater Revival installation error ===")
            appendLine("App Version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("Android SDK: ${android.os.Build.VERSION.SDK_INT} (Release: ${android.os.Build.VERSION.RELEASE})")
            appendLine()
            appendLine(message)
            appendLine()
            appendLine("Recent install logs:")
            appendLine(installLog.logs().value.takeLast(40).joinToString("\n").ifEmpty { "No install logs recorded." })
        }

        try {
            withContext(Dispatchers.Main.immediate) {
                clipboard.copy(report, "APKUpdater Revival Error")
            }
            snackBar.snackBar(viewModelScope, TextSnack("Error details copied to clipboard."))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            installLog.logError("Could not copy installation error", error)
            snackBar.snackBar(viewModelScope, TextSnack("Could not copy error details."))
        }
    }

    fun openPermissionSettings() {
        _dialogState.value = InstallDialogState.Idle
        waitingForPermission = true
        installer.openInstallSettings()
    }

    fun checkPermissionOnResume() {
        if (waitingForPermission) {
            waitingForPermission = false
            if (!installer.isRootInstallActive() && !installer.checkPermission()) {
                _dialogState.value = InstallDialogState.PermissionDenied
            }
        }
    }
    fun cleanErrorMessage(rawMessage: String?): String {
        if (rawMessage.isNullOrBlank()) return "An error occurred during installation. Please try again."
        val msg = rawMessage.trim()

        return when {
            msg.contains("StandaloneCoroutine", true) || msg.contains("cancelled", true) || msg.contains("JobCancellationException", true) ->
                "The installation was stopped or cancelled."

            msg.contains("UPDATE_INCOMPATIBLE", true) || msg.contains("signatures do not match", true) || msg.contains("REJECTED_BY_BUILDTYPE", true) || msg.contains("-3001") ->
                "Signature Mismatch: Update signature does not match installed version. Please uninstall the app first to update."

            msg.contains("VERIFICATION_FAILURE", true) || msg.contains("BLOCKED", true) ->
                "Blocked by Google Play Protect. Tap 'More details' -> 'Install anyway' in the system popup."

            msg.contains("PARSE_FAILED_NOT_APK", true) || msg.contains("not a valid APK", true) ->
                "The downloaded file is corrupted or not a valid APK. Please try another source."

            msg.contains("MISSING_SHARED_LIBRARY", true) ->
                "Missing required system library for this application."

            msg.contains("persistent", true) ->
                "This is a persistent system app and cannot be updated directly."

            msg.contains("Empty stream", true) || msg.contains("No APKs found", true) ->
                "The update file appears to be empty or corrupted. Please try refreshing."

            msg.contains("Session failure", true) || msg.contains("Root Crash", true) ->
                "The installer session encountered an error. Please try again."

            else -> {
                val cleaned = msg.replace(Regex("^(Install Error|Root Error|Session failure|Root failed|java\\.lang\\.\\w+Exception):\\s*", RegexOption.IGNORE_CASE), "")
                if (cleaned.isBlank()) "An error occurred during installation. Please try again." else cleaned
            }
        }
    }

    fun checkSelfUpdateRequired(update: AppUpdate, availableUpdates: List<AppUpdate>): Boolean {
        if (update.packageName == BuildConfig.APPLICATION_ID) return false
        val selfUpdate = availableUpdates.find { it.packageName == BuildConfig.APPLICATION_ID }
        if (selfUpdate != null) {
            _dialogState.value = InstallDialogState.SelfUpdateRequired(selfUpdate)
            return true
        }
        return false
    }

    fun install(update: AppUpdate, availableUpdates: List<AppUpdate> = emptyList()) {
        installDirectly(update, availableUpdates)
    }

    fun installDirectly(update: AppUpdate, availableUpdates: List<AppUpdate> = emptyList()) {
        installLog.log("Update clicked for ${update.name}")
        installNames[update.id] = update.name

        if (checkSelfUpdateRequired(update, availableUpdates)) {
            return
        }
        
        if (update.isPersistent) {
            installLog.log("Cannot update persistent app: ${update.packageName}")
            _dialogState.value = InstallDialogState.PersistentApp(update.name)
            return
        }

        if (!installer.isRootInstallActive() && !installer.checkPermission()) {
            installLog.log("Permission required for ${update.packageName}")
            _dialogState.value = InstallDialogState.PermissionRequired
            return
        }

        notification.showStatus(update.name, stringer.get(R.string.notif_checking))
        updateAppStatus(update.id, stringer.get(R.string.notif_checking))
        
        val job = if (installer.isRootInstallActive()) {
            installLog.log("Starting root install for ${update.name}")
            downloadAndRootInstall(update)
        } else {
            installLog.log("Starting standard install for ${update.name}")
            downloadAndInstall(update)
        }
        installJobs[update.id] = job
        job.invokeOnCompletion { installJobs.remove(update.id) }
    }

    protected fun subscribeToInstallStatus() = installLog.status().onEach {
        sendInstallSnack(it)
        val appName = installNames[it.id] ?: "App"
        if (it.success) {
            installLog.log("Install success for ID: ${it.id}")
            updateAppStatus(it.id, "Done!")
            notification.showStatus(appName, stringer.get(R.string.notif_success))
            maxProgressMap.remove(it.id)
            installNames.remove(it.id)
            finishInstall(it.id).join()
        } else {
            installLog.log("Install failed for ID: ${it.id}. Error: ${it.errorMessage}")
            notification.showStatus(appName, stringer.get(R.string.notif_failed))
            maxProgressMap.remove(it.id)
            installNames.remove(it.id)
            installLog.emitProgress(AppInstallProgress(it.id, 0L))
            cancelInstall(it.id).join()
        }
    }.launchIn(viewModelScope)

    protected fun subscribeToInstallProgress(
        block: (AppInstallProgress) -> Unit,
    ) = installLog.progress().onEach { progressEvent ->
        val id = progressEvent.id
        val total = progressEvent.total ?: 0L
        val current = progressEvent.progress ?: 0L
        val appName = installNames[id] ?: "App"
        
        var progressPercent = if (total > 0) {
            val p = ((current.toFloat() / total.toFloat()) * 100).toInt()
            if (p >= 98) 100 else p
        } else {
            0
        }
        
        val lastMax = maxProgressMap[id] ?: 0
        if (progressPercent < lastMax) {
            progressPercent = lastMax
        } else {
            maxProgressMap[id] = progressPercent
        }
        
        block(progressEvent.copy(progress = current))

        val now = System.currentTimeMillis()
        if ((now - lastProgressUpdate) > 300) {
            lastProgressUpdate = now
            val statusText = if (progressPercent >= 100) "Installing..." else "Downloading... $progressPercent%"
            notification.updateProgress(appName, statusText, progressPercent, total <= 0L)
        }
    }.launchIn(viewModelScope)

    protected suspend fun downloadAndInstall(id: Int, packageName: String, link: Link) {
        installLog.emitProgress(AppInstallProgress(id, 0L))
        installLog.log("Download started for $packageName")
        notification.showStatus(packageName, stringer.get(R.string.notif_downloading))
        updateAppStatus(id, stringer.get(R.string.notif_downloading))

        try {
            val rootInstall = installer.isRootInstallActive()
            val started = when (link) {
                Link.Empty -> throw IOException("This source did not provide a download URL.")
                is Link.Url -> downloadAndInstallFromUrl(id, packageName, link.link, link.size)
                is Link.Xapk -> downloadAndInstallFromUrl(id, packageName, link.link, 0L)
            }
            if (!started || rootInstall) return

            val nextStatus = stringer.get(R.string.notif_confirm)
            installLog.log("$nextStatus $packageName")
            notification.showStatus(packageName, nextStatus)
            updateAppStatus(id, nextStatus)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.e("InstallViewModel", "Error in downloadAndInstall.", error)
            installLog.logError("Download failed for $packageName", error)
            val message = "Download failed: ${error.message ?: "The source did not return a usable APK."}"
            installLog.log("$message for $packageName")
            notification.showStatus(packageName, stringer.get(R.string.notif_failed))
            installLog.emitStatus(
                AppInstallStatus(
                    success = false,
                    id = id,
                    snack = true,
                    errorMessage = message
                )
            )
        }
    }

    private suspend fun downloadAndInstallFromUrl(
        id: Int,
        packageName: String,
        url: String,
        declaredSize: Long
    ): Boolean {
        val response = downloader.downloadResponse(url)
            ?: throw IOException("The source could not download the file.")
        response.use {
            val body = it.body
            val responseSize = body.contentLength()
            val totalSize = responseSize.takeIf { size -> size > 0 }
                ?: declaredSize.takeIf { size -> size > 0 }
                ?: 0L
            installLog.emitProgress(AppInstallProgress(id, 0L, totalSize))
            return installer.install(id, packageName, body.byteStream())
        }
    }

    open fun cancelInstall(id: Int): Job {
        installJobs[id]?.cancel()
        return viewModelScope.launch {
            // Placeholder
        }
    }

    protected abstract fun sendInstallSnack(log: AppInstallStatus)
    protected abstract fun downloadAndInstall(update: AppUpdate): Job
    protected abstract fun downloadAndRootInstall(update: AppUpdate): Job
    protected abstract fun finishInstall(id: Int): Job
    protected abstract fun updateAppStatus(id: Int, status: String)
}
