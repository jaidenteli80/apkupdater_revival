package com.apkupdater.ui.screen

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Alignment.Companion.CenterHorizontally
import androidx.compose.ui.Alignment.Companion.CenterVertically
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.apkupdater.BuildConfig
import com.apkupdater.R
import com.apkupdater.data.ui.GitHubSource
import com.apkupdater.data.ui.SettingsUiState
import com.apkupdater.ui.component.ButtonSetting
import com.apkupdater.ui.component.DropDownSetting
import com.apkupdater.ui.component.LargeTitle
import com.apkupdater.ui.component.LoadingImageApp
import com.apkupdater.ui.component.MediumText
import com.apkupdater.ui.component.MediumTitle
import com.apkupdater.ui.component.SegmentedButtonSetting
import com.apkupdater.ui.component.SourceIcon
import com.apkupdater.ui.component.SwitchSetting
import com.apkupdater.ui.theme.statusBarColor
import com.apkupdater.viewmodel.ActionState
import com.apkupdater.viewmodel.SettingsViewModel
import org.koin.compose.viewmodel.koinViewModel


@Composable
fun SettingsScreen(viewModel: SettingsViewModel = koinViewModel()) = Column {
	val state = viewModel.state.collectAsStateWithLifecycle().value
    val actionState = viewModel.actionState.collectAsStateWithLifecycle().value

    // Global loading bar for actions
    if (actionState !is ActionState.Idle) {
        ActionDialog(actionState, viewModel::dismissActionState)
    }

	when (state) {
		SettingsUiState.Settings -> {
			SettingsTopBar(viewModel)
			Settings(viewModel)
		}
		SettingsUiState.About -> {
			AboutTopBar(viewModel)
			About(viewModel)
		}
	}
}

@Composable
fun ActionDialog(state: ActionState, onDismiss: () -> Unit) = Dialog(
    onDismissRequest = { if (state !is ActionState.Loading) onDismiss() },
    properties = DialogProperties(
        dismissOnBackPress = state !is ActionState.Loading,
        dismissOnClickOutside = state !is ActionState.Loading,
    ),
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 8.dp
    ) {
        Column(
            modifier = Modifier.padding(24.dp).fillMaxWidth(),
            horizontalAlignment = CenterHorizontally
        ) {
            Text(
                text = when (state) {
                    is ActionState.Loading -> state.message
                    is ActionState.Success -> state.message
                    is ActionState.Error -> state.message
                    else -> ""
                },
                style = MaterialTheme.typography.titleMedium
            )
            
            if (state is ActionState.Loading) {
                Spacer(modifier = Modifier.height(16.dp))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(6.dp))
            } else {
                Spacer(modifier = Modifier.height(16.dp))
            }

            if (state !is ActionState.Loading) {
                Button(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                    Text(stringResource(android.R.string.ok))
                }
            }
        }
    }
}

@Composable
fun About(viewModel: SettingsViewModel) = LazyColumn(
	modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
	contentPadding = PaddingValues(vertical = 16.dp),
	verticalArrangement = Arrangement.spacedBy(12.dp)
) {
	item {
		Surface(
			modifier = Modifier.fillMaxWidth(),
			shape = RoundedCornerShape(28.dp),
			color = MaterialTheme.colorScheme.primaryContainer
		) {
			Column(
				modifier = Modifier.fillMaxWidth().padding(24.dp),
				horizontalAlignment = CenterHorizontally
			) {
				LoadingImageApp(BuildConfig.APPLICATION_ID, Modifier.size(88.dp))
				Spacer(Modifier.height(8.dp))
				Text(
					text = stringResource(R.string.app_name),
					style = MaterialTheme.typography.headlineSmall,
					fontWeight = FontWeight.SemiBold,
					color = MaterialTheme.colorScheme.onPrimaryContainer
				)
				Spacer(Modifier.height(4.dp))
				Text(
					text = stringResource(R.string.about_version_code, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE),
					style = MaterialTheme.typography.labelLarge,
					color = MaterialTheme.colorScheme.primary
				)
				Spacer(Modifier.height(8.dp))
				Text(
					text = stringResource(R.string.about_tagline),
					style = MaterialTheme.typography.bodyMedium,
					color = MaterialTheme.colorScheme.onPrimaryContainer
				)
			}
		}
	}
	item {
		Text(
			text = stringResource(R.string.about_project_section),
			style = MaterialTheme.typography.titleMedium,
			modifier = Modifier.padding(start = 4.dp, top = 4.dp)
		)
	}
	item {
		AboutItem(
			stringResource(R.string.about_source_title),
			stringResource(R.string.about_source_body),
			"https://github.com/jaidenteli80/apkupdater_revival/releases",
			{ SourceIcon(GitHubSource, Modifier.size(44.dp).align(CenterVertically)) }
		)
	}
	item {
		AboutItem(
			stringResource(R.string.about_report_title),
			stringResource(R.string.about_report_body),
			"https://github.com/jaidenteli80/apkupdater_revival/issues/new",
			{ SourceIcon(GitHubSource, Modifier.size(44.dp).align(CenterVertically)) }
		)
	}
	item {
		OutlinedCard(Modifier.fillMaxWidth()) {
			Column(Modifier.fillMaxWidth().padding(16.dp)) {
				MediumTitle(stringResource(R.string.about_diagnostics_title))
				MediumText(stringResource(R.string.about_diagnostics_body), maxLines = 3)
				Spacer(Modifier.height(12.dp))
				Button(
					onClick = { viewModel.copyAppLogs() },
					modifier = Modifier.fillMaxWidth()
				) {
					Icon(painterResource(R.drawable.ic_copy), contentDescription = null, modifier = Modifier.size(18.dp))
					Spacer(Modifier.width(8.dp))
					Text(stringResource(R.string.about_diagnostics_title))
				}
			}
		}
	}
}

@Composable
fun AboutItem(
	title: String,
	body: String,
	link: String,
	icon: @Composable RowScope.() -> Unit,
	handler: UriHandler = LocalUriHandler.current
) = OutlinedCard(
	Modifier.fillMaxWidth().clickable { handler.openUri(link) }
) {
	Row(
		modifier = Modifier.fillMaxWidth().padding(16.dp),
		verticalAlignment = CenterVertically
	) {
		icon()
		Column(Modifier.padding(start = 16.dp)) {
			MediumTitle(title)
			MediumText(body, maxLines = 2)
		}
	}
}

@Composable
fun Settings(viewModel: SettingsViewModel) = LazyColumn {
	item {
		LargeTitle(stringResource(R.string.settings_ui), Modifier.padding(start = 16.dp, top = 16.dp))

		SwitchSetting(
			checked = viewModel.getPlayTextAnimations(),
			onCheckedChange = { viewModel.setPlayTextAnimations(it) },
			text = stringResource(R.string.play_text_animations),
			icon = R.drawable.ic_animation
		)
		SegmentedButtonSetting(
			stringResource(R.string.theme),
			listOf(
				stringResource(R.string.theme_system),
				stringResource(R.string.theme_dark),
				stringResource(R.string.theme_light)
			),
			{ viewModel.getTheme() },
			{ viewModel.setTheme(it) },
			R.drawable.ic_theme
		)
	}

	item {
		LargeTitle(stringResource(R.string.settings_sources), Modifier.padding(start = 16.dp, top = 16.dp))
		SwitchSetting(
			checked = viewModel.getUseGitHub(),
			onCheckedChange = { viewModel.setUseGitHub(it) },
			text = stringResource(R.string.source_github),
			icon = R.drawable.ic_github
		)
		SwitchSetting(
			checked = viewModel.getUseGitLab(),
			onCheckedChange = { viewModel.setUseGitLab(it) },
			text = stringResource(R.string.source_gitlab),
			icon = R.drawable.ic_gitlab
		)
		SwitchSetting(
			checked = viewModel.getUseFdroid(),
			onCheckedChange = { viewModel.setUseFdroid(it) },
			text = stringResource(R.string.source_fdroid),
			icon = R.drawable.ic_fdroid
		)
		SwitchSetting(
			checked = viewModel.getUseIzzy(),
			onCheckedChange = { viewModel.setUseIzzy(it) },
			text = stringResource(R.string.source_izzy),
			icon = R.drawable.ic_izzy
		)
		SwitchSetting(
			checked = viewModel.getUseAptoide(),
			onCheckedChange = { viewModel.setUseAptoide(it) },
			text = stringResource(R.string.source_aptoide),
			icon = R.drawable.ic_aptoide
		)
		SwitchSetting(
			checked = viewModel.getUseApkPure(),
			onCheckedChange = { viewModel.setUseApkPure(it) },
			text = stringResource(R.string.source_apkpure),
			icon = R.drawable.ic_apkpure
		)
	}

	item {
		LargeTitle(stringResource(R.string.settings_options), Modifier.padding(start = 16.dp, top = 16.dp))
		SwitchSetting(
			checked = viewModel.rootStatus.collectAsStateWithLifecycle().value,
			onCheckedChange = { viewModel.setRootInstall(it) },
			text = stringResource(R.string.root_install),
			icon = R.drawable.ic_root,
			optimistic = false
		)
		SwitchSetting(
			checked = viewModel.getIgnoreAlpha(),
			onCheckedChange = { viewModel.setIgnoreAlpha(it) },
			text = stringResource(R.string.ignore_alpha),
			icon = R.drawable.ic_alpha
		)
		SwitchSetting(
			checked = viewModel.getIgnoreBeta(),
			onCheckedChange = { viewModel.setIgnoreBeta(it) },
			text = stringResource(R.string.ignore_beta),
			icon = R.drawable.ic_beta
		)
		SwitchSetting(
			checked = viewModel.getIgnorePreRelease(),
			onCheckedChange = { viewModel.setIgnorePreRelease(it) },
			text = stringResource(R.string.ignore_preRelease),
			icon = R.drawable.ic_pre_release
		)
		SwitchSetting(
			checked = viewModel.getUseSafeStores(),
			onCheckedChange = { viewModel.setUseSafeStores(it) },
			text = stringResource(R.string.use_safe_stores),
			icon = R.drawable.ic_safe
		)
	}

	item {
		val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
		LargeTitle("Periodic Background Checks", Modifier.padding(start = 16.dp, top = 16.dp))
		SwitchSetting(
			checked = viewModel.getEnableAlarm(),
			onCheckedChange = { viewModel.setEnableAlarm(it, launcher) },
			text = "Check for Updates in Background",
			icon = R.drawable.ic_alarm
		)
		DropDownSetting(
			text = "Preferred Check Hour",
			options = (0..23).map { hour ->
				val displayHour = when (hour % 12) {
					0 -> 12
					else -> hour % 12
				}
				"$displayHour ${if (hour < 12) "AM" else "PM"}"
			},
			getValue = { viewModel.getAlarmHour() },
			setValue = { viewModel.setAlarmHour(it) },
			icon = R.drawable.ic_hour,
			width = 120
		)
		SegmentedButtonSetting(
			"Check Frequency",
			listOf(
				stringResource(R.string.settings_alarm_daily),
				stringResource(R.string.settings_alarm_3day),
				stringResource(R.string.settings_alarm_weekly)
			),
			{ viewModel.getAlarmFrequency() },
			{ viewModel.setAlarmFrequency(it) },
			R.drawable.ic_frequency
		)
	}
	item {
		LargeTitle(stringResource(R.string.settings_utils), Modifier.padding(start = 16.dp, top = 16.dp))
		ButtonSetting(
			stringResource(R.string.copy_app_list),
			{ viewModel.copyAppList() },
			R.drawable.ic_root,
			R.drawable.ic_copy
		)
		ButtonSetting(
			stringResource(R.string.copy_app_logs),
			{ viewModel.copyAppLogs() },
			R.drawable.ic_root,
			R.drawable.ic_copy
		)
	}
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsTopBar(viewModel: SettingsViewModel) = TopAppBar(
	title = { Text(stringResource(R.string.tab_settings)) },
	colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.statusBarColor()),
	windowInsets = WindowInsets(0),
	actions = {
		IconButton(onClick = { viewModel.setAbout() }) {
			Icon(painterResource(R.drawable.ic_info), stringResource(R.string.about))
		}
	},
	navigationIcon = {
		Box(Modifier.minimumInteractiveComponentSize().size(40.dp), Alignment.Center) {
			Icon(Icons.Filled.Settings, "Tab Icon")
		}
	}
)

@Composable
fun AboutTopBar(viewModel: SettingsViewModel) = TopAppBar(
	title = { Text(stringResource(R.string.about)) },
	colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.statusBarColor()),
	windowInsets = WindowInsets(0),
	navigationIcon = {
		IconButton(onClick = { viewModel.setSettings() }) {
			Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
		}
	}
)
