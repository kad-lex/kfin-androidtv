package org.jellyfin.androidtv.ui.settings.screen.about

import android.content.ClipData
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jellyfin.androidtv.BuildConfig
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.ui.base.CircularProgressIndicator
import org.jellyfin.androidtv.ui.base.Icon
import org.jellyfin.androidtv.ui.base.Text
import org.jellyfin.androidtv.ui.base.list.ListButton
import org.jellyfin.androidtv.ui.base.list.ListSection
import org.jellyfin.androidtv.ui.navigation.LocalRouter
import org.jellyfin.androidtv.ui.navigation.focus.focusKey
import org.jellyfin.androidtv.ui.settings.Routes
import org.jellyfin.androidtv.ui.settings.composable.SettingsColumn
import org.jellyfin.androidtv.ui.settings.util.copyAction
import org.jellyfin.androidtv.util.AppUpdater
import timber.log.Timber

@Composable
fun SettingsAboutScreen(launchedFromLogin: Boolean = false) {
	val router = LocalRouter.current

	SettingsColumn {
		if (launchedFromLogin) item {
			ListSection(
				overlineContent = { Text(stringResource(R.string.pref_login).uppercase()) },
				headingContent = { Text(stringResource(R.string.pref_about_title)) },
			)
		} else item {
			ListSection(
				overlineContent = { Text(stringResource(R.string.settings).uppercase()) },
				headingContent = { Text(stringResource(R.string.pref_about_title)) },
			)
		}

		item {
			val heading = "KFIN app version"
			val caption = "kfin-androidtv ${BuildConfig.VERSION_NAME} ${BuildConfig.BUILD_TYPE}"
			ListButton(
				// KFIN: icon hidden - the logo does not render here
				headingContent = { Text(heading) },
				captionContent = { Text(caption) },
				onClick = copyAction(ClipData.newPlainText(heading, caption)),
				modifier = Modifier.focusKey("version")
			)
		}

		item {
			val context = LocalContext.current
			val scope = rememberCoroutineScope()
			var working by remember { mutableStateOf(false) }
			var status by remember { mutableStateOf<String?>(null) }
			ListButton(
				headingContent = { Text(stringResource(R.string.kfin_update_link)) },
				captionContent = { Text(status ?: stringResource(R.string.kfin_update_caption)) },
				leadingContent = {
					if (working) CircularProgressIndicator(modifier = Modifier.size(20.dp))
					else Icon(painterResource(R.drawable.ic_upload), contentDescription = null)
				},
				enabled = !working,
				onClick = {
					scope.launch {
						working = true
						status = context.getString(R.string.kfin_update_checking)
						try {
							val release = withContext(Dispatchers.IO) { AppUpdater.findLatestRelease() }
							if (AppUpdater.isCurrentVersion(release)) {
								status = context.getString(R.string.kfin_update_none)
							} else {
								val apk = withContext(Dispatchers.IO) {
									AppUpdater.download(context, release) { progress ->
										scope.launch {
											status = if (progress == null) {
												context.getString(R.string.kfin_update_downloading)
											} else {
												context.getString(R.string.kfin_update_downloading_percent, progress)
											}
										}
									}
								}
								val installing = AppUpdater.install(context, apk)
								status = context.getString(
									if (installing) R.string.kfin_update_installing
									else R.string.kfin_update_allow_install
								)
							}
						} catch (error: Exception) {
							Timber.e(error, "KFIN update failed")
							status = context.getString(R.string.kfin_update_failed)
						} finally {
							working = false
						}
					}
				},
				modifier = Modifier.focusKey("kfin_update")
			)
		}

		item {
			val heading = stringResource(R.string.pref_device_model)
			val caption = "${Build.MANUFACTURER} ${Build.MODEL}"
			ListButton(
				leadingContent = { Icon(painterResource(R.drawable.ic_tv), contentDescription = null) },
				headingContent = { Text(heading) },
				captionContent = { Text(caption) },
				onClick = copyAction(ClipData.newPlainText(heading, caption)),
				modifier = Modifier.focusKey("device_model")
			)
		}

		item {
			ListButton(
				leadingContent = { Icon(painterResource(R.drawable.ic_guide), contentDescription = null) },
				headingContent = { Text(stringResource(R.string.licenses_link)) },
				onClick = { router.push(Routes.LICENSES) },
				modifier = Modifier.focusKey(Routes.LICENSES)
			)
		}

		if (!launchedFromLogin) item {
			ListButton(
				leadingContent = { Icon(painterResource(R.drawable.ic_flask), contentDescription = null) },
				headingContent = { Text(stringResource(R.string.pref_developer_link)) },
				onClick = { router.push(Routes.DEVELOPER) },
				modifier = Modifier.focusKey(Routes.DEVELOPER)
			)
		}
	}
}
