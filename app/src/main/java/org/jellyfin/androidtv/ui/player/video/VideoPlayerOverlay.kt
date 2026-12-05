package org.jellyfin.androidtv.ui.player.video

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.jellyfin.androidtv.ui.composable.rememberQueueEntry
import org.jellyfin.androidtv.ui.player.base.PlayerOverlayLayout
import org.jellyfin.androidtv.ui.player.base.rememberPlayerOverlayVisibility
import org.jellyfin.androidtv.ui.player.base.toast.MediaToastRegistry
import org.jellyfin.androidtv.ui.player.base.toast.MediaToasts
import org.jellyfin.playback.core.PlaybackManager
import org.jellyfin.playback.jellyfin.queue.baseItem
import org.jellyfin.playback.jellyfin.queue.baseItemFlow
import org.koin.compose.koinInject

/**
 * KFIN: fragment-level back bridge - ESC/remote Back reaching the activity's
 * OnBackPressedDispatcher bypasses the Compose key handlers entirely, so the
 * fragment asks this handler first (close menu -> hide panel -> leave).
 */
object KfinPlayerBack {
	var handler: (() -> Boolean)? = null
}

@Composable
fun VideoPlayerOverlay(
	modifier: Modifier = Modifier,
	playbackManager: PlaybackManager = koinInject(),
	mediaToastRegistry: MediaToastRegistry,
) {
	// KFIN: an option menu open in the player window (rendered inline, NOT
	// as a Popup - popup focus re-homing made the panel buttons jump)
	var menuSpec by remember { mutableStateOf<KfinPlayerMenu?>(null) }
	val menuScope = androidx.compose.runtime.rememberCoroutineScope()
	val closeMenu: () -> Unit = {
		val spec = menuSpec
		menuSpec = null
		spec?.openerFocus?.let { requester ->
			menuScope.launch {
				kotlinx.coroutines.delay(100)
				runCatching { requester.requestFocus() }
			}
		}
	}

	// KFIN: while paused (or a menu is open) the controls stay on screen
	val playState by playbackManager.state.playState.collectAsState()
	val visibilityState = rememberPlayerOverlayVisibility(
		pinned = playState == org.jellyfin.playback.core.model.PlayState.PAUSED || menuSpec != null,
	)
	var showPlaybackInfo by remember { mutableStateOf(false) }

	// KFIN: register the back bridge for the fragment (see KfinPlayerBack).
	// rememberUpdatedState - the visibility state object is recreated every
	// recomposition; capturing the first instance read a stale visible=false
	// and Back fell through to exiting the player
	val currentVisibility = androidx.compose.runtime.rememberUpdatedState(visibilityState)
	androidx.compose.runtime.DisposableEffect(Unit) {
		KfinPlayerBack.handler = {
			val visibility = currentVisibility.value
			when {
				showPlaybackInfo -> {
					showPlaybackInfo = false
					true
				}
				menuSpec != null -> {
					closeMenu()
					true
				}
				visibility.visible -> {
					visibility.hide()
					true
				}
				else -> false
			}
		}
		onDispose { KfinPlayerBack.handler = null }
	}

	val entry by rememberQueueEntry(playbackManager)
	val item = entry?.run { baseItemFlow.collectAsState(baseItem) }?.value

	var swallowedBackUp by remember { mutableStateOf(false) }
	Box(
		modifier = modifier.onPreviewKeyEvent { event ->
			// KFIN: Back first closes an open option menu, then (handled by the
			// overlay layout) the panel, and only then leaves the player; the
			// KeyUp of a consumed Back press is swallowed as well - otherwise
			// it fires onBackPressed and exits the player in the same click
			if (event.key != Key.Back) return@onPreviewKeyEvent false
			if (event.type == KeyEventType.KeyDown) {
				when {
					// KFIN: the playback info panel closes first - it is not
					// focusable, so without this Back slid past it and hid the
					// panel underneath while the info kept floating
					showPlaybackInfo -> {
						showPlaybackInfo = false
						swallowedBackUp = true
						true
					}
					menuSpec != null -> {
						closeMenu()
						swallowedBackUp = true
						true
					}
					else -> false
				}
			} else {
				if (swallowedBackUp) {
					swallowedBackUp = false
					true
				} else false
			}
		},
	) {
		PlayerOverlayLayout(
			visibilityState = visibilityState,
			// KFIN: no top header - the title lives inside the controls capsule,
			// same as the leanback player panel
			header = null,
			onBackOverride = {
				if (menuSpec != null) {
					closeMenu()
					true
				} else false
			},
			controls = {
				VideoPlayerControls(
					item = item,
					playbackManager = playbackManager,
					onPlaybackInfoClick = { showPlaybackInfo = !showPlaybackInfo },
					onOpenMenu = { menuSpec = it },
				)
			},
		)

		menuSpec?.let { spec ->
			PlayerMenuContent(menu = spec, onClose = closeMenu)
		}

		// KFIN: playback info in the common menu style - a capsule above the
		// panel, screen-centered (same placement as the option menus)
		if (showPlaybackInfo) {
			Box(
				modifier = Modifier.fillMaxSize(),
				contentAlignment = Alignment.BottomCenter,
			) {
				PlaybackInfoOverlay(
					playbackManager = playbackManager,
					modifier = Modifier.padding(bottom = 190.dp)
				)
			}
		}

		MediaToasts(mediaToastRegistry)
	}
}
