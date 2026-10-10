package com.apkupdater.ui.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.apkupdater.R
import com.apkupdater.data.ui.AppInstalled
import com.apkupdater.data.ui.AppUpdate
import com.apkupdater.data.ui.Link
import com.apkupdater.prefs.Prefs
import com.apkupdater.util.clickableNoRipple
import com.apkupdater.util.getAppName
import org.koin.compose.koinInject

@Composable
fun GlassContainer(
	modifier: Modifier = Modifier,
	shape: Shape = RoundedCornerShape(20.dp),
	content: @Composable ColumnScope.() -> Unit
) {
	Surface(
		modifier = modifier
			.clip(shape)
			.liquidGlass(),
		color = Color.Transparent,
		tonalElevation = 8.dp,
		shadowElevation = 12.dp,
		shape = shape
	) {
		Column(modifier = Modifier.padding(12.dp)) {
			content()
		}
	}
}

@Composable
fun AppImage(app: AppInstalled, onIgnore: (String) -> Unit = {}) = Box {
	LoadingImageApp(app.packageName)
	TextBubble(app.versionCode, Modifier.align(Alignment.BottomStart))
	IgnoreIcon(
		app.ignored,
		{ onIgnore(app.packageName) },
		Modifier.align(Alignment.TopEnd).padding(4.dp)
	)
}

@Composable
fun UpdateImage(app: AppUpdate, onInstall: (Link) -> Unit = {}) = Box {
	val uriHandler = LocalUriHandler.current
	val prefs: Prefs = koinInject()
	LoadingImageApp(app.packageName)
	TextBubble(app.versionCode, Modifier.align(Alignment.BottomStart))
	InstallProgressIcon(app) { onInstall(app.link) }
	SourceIcon(
		app.source,
		Modifier
			.align(Alignment.BottomEnd)
			.padding(4.dp)
			.size(28.dp)
			.clickableNoRipple {
				if (prefs.betaTesting.get()) {
					when (val link = app.link) {
						is Link.Url -> uriHandler.openUri(link.link)
						is Link.Xapk -> uriHandler.openUri(link.link)
						else -> {}
					}
				}
			}
	)
}

@Composable
fun SearchImage(app: AppUpdate, onInstall: (Link) -> Unit = {}) = Box {
	val uriHandler = LocalUriHandler.current
	val prefs: Prefs = koinInject()
	LoadingImage(app.iconUri)
	TextBubble(app.versionCode, Modifier.align(Alignment.BottomStart))
	InstallProgressIcon(app) { onInstall(app.link) }
	SourceIcon(
		app.source,
		Modifier
			.align(Alignment.BottomEnd)
			.padding(4.dp)
			.size(28.dp)
			.clickableNoRipple {
				if (prefs.betaTesting.get()) {
					when (val link = app.link) {
						is Link.Url -> uriHandler.openUri(link.link)
						is Link.Xapk -> uriHandler.openUri(link.link)
						else -> {}
					}
				}
			}
	)
}

@Composable
fun InstalledItem(app: AppInstalled, onIgnore: (String) -> Unit = {}) = GlassContainer(
	modifier = Modifier.alpha(if (app.ignored) 0.5f else 1f)
) {
	AppImage(app, onIgnore)
	Column(Modifier.padding(top = 6.dp)) {
		ScrollableText { SmallText(app.packageName) }
		MediumTitle(app.name)
	}
}

@Composable
fun UpdateItem(app: AppUpdate, onInstall: (Link) -> Unit = {}) = GlassContainer {
	UpdateImage(app, onInstall)
	Column(Modifier.padding(top = 6.dp)) {
		ScrollableText { SmallText(app.packageName) }
		MediumTitle(app.name.ifEmpty { LocalContext.current.getAppName(app.packageName) })
	}
}

@Suppress("unused")
@Composable
fun SearchItem(app: AppUpdate, onInstall: (Link) -> Unit = {}) = GlassContainer {
	SearchImage(app, onInstall)
	Column(Modifier.padding(top = 6.dp)) {
		ScrollableText { SmallText(app.packageName) }
		MediumTitle(app.name)
	}
}

@Composable
fun DefaultErrorScreen() = Box(Modifier.fillMaxSize()) {
	HugeText(
		stringResource(R.string.something_went_wrong),
		Modifier.align(Alignment.Center),
		2
	)
}
