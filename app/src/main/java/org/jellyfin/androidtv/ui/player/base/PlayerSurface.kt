package org.jellyfin.androidtv.ui.player.base

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.flow.MutableStateFlow
import org.jellyfin.playback.core.PlaybackManager
import org.jellyfin.playback.core.ui.PlayerSurfaceView
import org.koin.compose.koinInject

/**
 * KFIN: video zoom modes, cycled from the player panel:
 * 0 = fit (letterbox), 1 = fill (crop), 2 = stretch.
 */
object KfinPlayerZoom {
	val mode = MutableStateFlow(0)
}

@Composable
fun PlayerSurface(
	modifier: Modifier = Modifier,
	playbackManager: PlaybackManager = koinInject(),
) {
	val videoSize by playbackManager.state.videoSize.collectAsState()
	val zoom by KfinPlayerZoom.mode.collectAsState()

	BoxWithConstraints(
		modifier = modifier.clipToBounds(),
		contentAlignment = Alignment.Center,
	) {
		val aspect = if (videoSize.width > 0 && videoSize.height > 0)
			videoSize.width.toFloat() / videoSize.height.toFloat()
		else null

		val surfaceModifier = when {
			aspect == null -> Modifier.fillMaxSize()
			zoom == 0 -> Modifier.fillMaxSize().aspectRatio(aspect)
			zoom == 1 -> {
				val boxAspect = maxWidth.value / maxHeight.value
				if (aspect > boxAspect) Modifier.fillMaxHeight().aspectRatio(aspect)
				else Modifier.fillMaxWidth().aspectRatio(aspect)
			}
			else -> Modifier.fillMaxSize()
		}

		AndroidView(
			factory = { context -> PlayerSurfaceView(context) },
			modifier = surfaceModifier,
			update = { view ->
				view.playbackManager = playbackManager
			}
		)
	}
}
