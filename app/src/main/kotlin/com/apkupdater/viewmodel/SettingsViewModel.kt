package com.apkupdater.viewmodel

import android.os.Build
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkManager
import com.apkupdater.BuildConfig
import com.apkupdater.data.ui.SettingsUiState
import com.apkupdater.prefs.Prefs
import com.apkupdater.repository.AppsRepository
import com.apkupdater.ui.theme.isDarkTheme
import com.apkupdater.util.Clipboard
import com.apkupdater.util.InstallLog
import com.apkupdater.util.Themer
import com.apkupdater.util.UpdatesNotification
import com.apkupdater.worker.UpdatesWorker
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext


class SettingsViewModel(
    private val prefs: Prefs,
    private val notification: UpdatesNotification,
    private val workManager: WorkManager,
	private val clipboard: Clipboard,
	private val appsRepository: AppsRepository,
	private val installLog: InstallLog,
	private val gson: Gson = GsonBuilder().setPrettyPrinting().create(),
	private val themer: Themer
) : ViewModel() {

	val state = MutableStateFlow<SettingsUiState>(SettingsUiState.Settings)
	
	private val _actionState = MutableStateFlow<ActionState>(ActionState.Idle)
	val actionState: StateFlow<ActionState> = _actionState.asStateFlow()

	fun setPlayTextAnimations(b: Boolean) = prefs.playTextAnimations.put(b)
	fun getPlayTextAnimations() = prefs.playTextAnimations.get()
	fun setIgnoreAlpha(b: Boolean) = prefs.ignoreAlpha.put(b)
	fun getIgnoreAlpha() = prefs.ignoreAlpha.get()
	fun setIgnoreBeta(b: Boolean) = prefs.ignoreBeta.put(b)
	fun getIgnoreBeta() = prefs.ignoreBeta.get()
	fun setIgnorePreRelease(b: Boolean) = prefs.ignorePreRelease.put(b)
	fun getIgnorePreRelease() = prefs.ignorePreRelease.get()
	fun getUseSafeStores() = prefs.useSafeStores.get()
	fun setUseSafeStores(b: Boolean) = prefs.useSafeStores.put(b)
	fun getUseFdroid() = prefs.useFdroid.get()
	fun setUseFdroid(b: Boolean) = prefs.useFdroid.put(b)
	fun getUseIzzy() = prefs.useIzzy.get()
	fun setUseIzzy(b: Boolean) = prefs.useIzzy.put(b)
	fun getUseGitHub() = prefs.useGitHub.get()
	fun setUseGitHub(b: Boolean) = prefs.useGitHub.put(b)
	fun getUseGitLab() = prefs.useGitLab.get()
	fun setUseGitLab(b: Boolean) = prefs.useGitLab.put(b)
	fun getUseAptoide() = prefs.useAptoide.get()
	fun setUseAptoide(b: Boolean) = prefs.useAptoide.put(b)
	fun getUseApkPure() = prefs.useApkPure.get()
	fun setUseApkPure(b: Boolean) = prefs.useApkPure.put(b)
	fun getEnableAlarm() = prefs.enableAlarm.get()
	fun getAlarmHour() = prefs.alarmHour.get()
	fun getAlarmFrequency() = prefs.alarmFrequency.get()
	fun getTheme() = prefs.theme.get()

	private val _rootStatus = MutableStateFlow(prefs.rootInstall.get())
	val rootStatus = _rootStatus

	fun setTheme(theme: Int) {
		prefs.theme.put(theme)
		themer.setTheme(isDarkTheme(theme))
	}

	fun setRootInstall(b: Boolean) {
		if (b) {
			_actionState.value = ActionState.Loading("Requesting Root Access...")
			viewModelScope.launch(Dispatchers.IO) {
				if (Shell.getShell().isRoot) {
					prefs.rootInstall.put(true)
					_rootStatus.value = true
					_actionState.value = ActionState.Success("Root Access Granted")
				} else {
					prefs.rootInstall.put(false)
					_rootStatus.value = false
					_actionState.value = ActionState.Error("Root Access Denied or Not Available")
				}
			}
		} else {
			prefs.rootInstall.put(false)
			_rootStatus.value = false
			_actionState.value = ActionState.Idle
		}
	}

	fun setAlarmFrequency(frequency: Int) {
		prefs.alarmFrequency.put(frequency)
		if (getEnableAlarm()) UpdatesWorker.launch(workManager) else UpdatesWorker.cancel(workManager)
	}

	fun setEnableAlarm(b: Boolean, launcher: ManagedActivityResultLauncher<String, Boolean>) {
		prefs.enableAlarm.put(b)
		if (b) {
			notification.checkNotificationPermission(launcher)
			UpdatesWorker.launch(workManager)
		} else {
			UpdatesWorker.cancel(workManager)
		}
	}

	fun setAlarmHour(hour: Int) {
		prefs.alarmHour.put(hour)
		if (getEnableAlarm()) UpdatesWorker.launch(workManager) else UpdatesWorker.cancel(workManager)
	}

	fun setAbout() {
		state.value = SettingsUiState.About
	}

	fun setSettings() {
		state.value = SettingsUiState.Settings
	}

	fun dismissActionState() {
		_actionState.value = ActionState.Idle
	}

	fun copyAppList() = viewModelScope.launch {
		_actionState.value = ActionState.Loading("Generating App List...")
		try {
			val apps = withContext(Dispatchers.IO) {
				appsRepository.getApps().first().getOrThrow()
			}
			val appList = withContext(Dispatchers.IO) { gson.toJson(apps) }
			withContext(Dispatchers.Main.immediate) {
				clipboard.copy(appList, "App List")
				_actionState.value = ActionState.Success("App List Copied to Clipboard")
			}
		} catch (cancelled: CancellationException) {
			throw cancelled
		} catch (error: Exception) {
			installLog.logError("Could not generate or copy app list", error)
			_actionState.value = ActionState.Error("Failed to generate or copy app list: ${error.message.orEmpty()}")
		}
	}

	fun copyAppLogs() = viewModelScope.launch {
		_actionState.value = ActionState.Loading("Preparing Diagnostics...")
		try {
			val detailedLogs = withContext(Dispatchers.IO) {
				val rawLogs = installLog.logs().value.joinToString("\n")
				buildString {
					appendLine("=== APKUpdater Revival Diagnostic Report ===")
					appendLine("App Version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
					appendLine("Package: ${BuildConfig.APPLICATION_ID}")
					appendLine("Android SDK: ${Build.VERSION.SDK_INT} (Release: ${Build.VERSION.RELEASE})")
					appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (Brand: ${Build.BRAND}, Product: ${Build.PRODUCT})")
					appendLine("Root Install Enabled: ${prefs.rootInstall.get()}")
					appendLine("----------------------------------------")
					appendLine(rawLogs.ifEmpty { "No installation events recorded yet." })
				}
			}
			withContext(Dispatchers.Main.immediate) {
				clipboard.copy(detailedLogs, "APKUpdater Revival Diagnostics")
				_actionState.value = ActionState.Success("Diagnostics Copied to Clipboard")
			}
		} catch (cancelled: CancellationException) {
			throw cancelled
		} catch (error: Exception) {
			installLog.logError("Could not copy diagnostic logs", error)
			_actionState.value = ActionState.Error("Could not copy diagnostics: ${error.message.orEmpty()}")
		}
	}

}

sealed class ActionState {
	data object Idle : ActionState()
	data class Loading(val message: String) : ActionState()
	data class Success(val message: String) : ActionState()
	data class Error(val message: String) : ActionState()
}
