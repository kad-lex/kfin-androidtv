package org.jellyfin.androidtv.ui.player.video

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jellyfin.androidtv.ui.composable.rememberQueueEntry
import org.jellyfin.androidtv.ui.player.base.PlayerOverlayLayout
import org.jellyfin.androidtv.ui.player.base.rememberPlayerOverlayVisibility
import org.jellyfin.androidtv.ui.player.base.toast.MediaToastRegistry
import org.jellyfin.androidtv.ui.player.base.toast.MediaToasts
import org.jellyfin.playback.core.PlaybackManager
import org.jellyfin.playback.jellyfin.queue.baseItem
import org.jellyfin.playback.jellyfin.queue.baseItemFlow
import org.koin.compose.koinInject
import org.jellyfin.androidtv.ui.composable.rememberPlayerPositionInfo
import org.jellyfin.androidtv.ui.playback.nextup.NextUpItemData
import org.jellyfin.androidtv.ui.playback.nextup.NextUpOverlay
import org.jellyfin.androidtv.ui.playback.VideoQueueManager
import org.jellyfin.androidtv.ui.navigation.Destinations
import org.jellyfin.androidtv.ui.navigation.NavigationRepository
import org.jellyfin.androidtv.util.apiclient.itemImages
import org.jellyfin.androidtv.util.sdk.getDisplayName
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.tvShowsApi
import org.jellyfin.sdk.model.api.ImageType
import androidx.compose.ui.platform.LocalContext
import kotlin.time.Duration.Companion.seconds

/**
 * KFIN: fragment-level back bridge - ESC/remote Back reaching the activity's
 * OnBackPressedDispatcher bypasses the Compose key handlers entirely, so the
 * fragment asks this handler first (close menu -> hide panel -> leave).
 */
object KfinPlayerBack {
	var handler: (() -> Boolean)? = null
}

object KfinPlayerInput {
	var handler: ((android.view.KeyEvent) -> Boolean)? = null
}

object KfinNextUpState {
	var dismissed by mutableStateOf(false)
	var showFinal by mutableStateOf(false)
	var suppressed by mutableStateOf(false)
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
	var renderedMenuSpec by remember { mutableStateOf<KfinPlayerMenu?>(null) }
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

	// KFIN: option menus stay open; playback controls hide after five seconds, including while paused
	val visibilityState = rememberPlayerOverlayVisibility(pinned = menuSpec != null)
	var showPlaybackInfo by remember { mutableStateOf(false) }
	var quickSeekVisible by remember { mutableStateOf(false) }
	var quickSeekPosition by remember { mutableStateOf<kotlin.time.Duration?>(null) }
	var quickSeekJob by remember { mutableStateOf<Job?>(null) }

	fun finishQuickSeek() {
		quickSeekJob?.cancel()
		quickSeekJob = null
		quickSeekPosition?.let(playbackManager.state::seek)
		playbackManager.state.setScrubbing(false)
		quickSeekPosition = null
		quickSeekVisible = false
	}

	fun quickSeek(key: Key) {
		val info = playbackManager.state.positionInfo
		if (info.duration <= kotlin.time.Duration.ZERO) return
		val current = quickSeekPosition ?: info.active
		val amount = if (key == Key.DirectionRight) {
			playbackManager.options.defaultFastForwardAmount()
		} else {
			-playbackManager.options.defaultRewindAmount()
		}
		playbackManager.state.setScrubbing(true)
		quickSeekPosition = (current + amount).coerceIn(kotlin.time.Duration.ZERO, info.duration)
		quickSeekVisible = true
		quickSeekJob?.cancel()
		quickSeekJob = menuScope.launch {
			delay(1000)
			finishQuickSeek()
		}
	}

	// KFIN: register the back bridge for the fragment (see KfinPlayerBack).
	// rememberUpdatedState - the visibility state object is recreated every
	// recomposition; capturing the first instance read a stale visible=false
	// and Back fell through to exiting the player
	val currentVisibility = androidx.compose.runtime.rememberUpdatedState(visibilityState)
	androidx.compose.runtime.DisposableEffect(Unit) {
		KfinPlayerBack.handler = {
			val visibility = currentVisibility.value
			when {
				quickSeekVisible -> {
					finishQuickSeek()
					true
				}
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
	val entryItem = entry?.run { baseItemFlow.collectAsState(baseItem) }?.value
	var lastItem by remember { mutableStateOf<org.jellyfin.sdk.model.api.BaseItemDto?>(null) }
	androidx.compose.runtime.LaunchedEffect(entryItem) {
		if (entryItem != null) lastItem = entryItem
	}
	val item = entryItem ?: lastItem
	val positionInfo by rememberPlayerPositionInfo(playbackManager)
	val api = koinInject<ApiClient>()
	val videoQueueManager = koinInject<VideoQueueManager>()
	val navigationRepository = koinInject<NavigationRepository>()
	val context = LocalContext.current
	androidx.compose.runtime.LaunchedEffect(item?.id) {
		KfinNextUpState.dismissed = false
		KfinNextUpState.showFinal = false
		KfinNextUpState.suppressed = false
	}
	val remaining = positionInfo.duration - positionInfo.active
	val nextUpVisible = item?.type == org.jellyfin.sdk.model.api.BaseItemKind.EPISODE &&
		KfinNextUpState.showFinal && !KfinNextUpState.dismissed
	val nextUpActive = androidx.compose.runtime.rememberUpdatedState(nextUpVisible)
	var activityWakeKey by remember { mutableStateOf<Int?>(null) }
	androidx.compose.runtime.DisposableEffect(Unit) {
		KfinPlayerInput.handler = { event ->
			val visibility = currentVisibility.value
			when {
				event.action == android.view.KeyEvent.ACTION_UP && activityWakeKey == event.keyCode -> {
					activityWakeKey = null
					true
				}
				event.action == android.view.KeyEvent.ACTION_DOWN && !nextUpActive.value && !visibility.visible &&
					event.keyCode in listOf(
						android.view.KeyEvent.KEYCODE_DPAD_CENTER,
						android.view.KeyEvent.KEYCODE_DPAD_UP,
						android.view.KeyEvent.KEYCODE_DPAD_DOWN,
						android.view.KeyEvent.KEYCODE_ENTER,
					) -> {
					activityWakeKey = event.keyCode
					visibility.show()
					true
				}
				else -> false
			}
		}
		onDispose { KfinPlayerInput.handler = null }
	}

	var swallowedBackUp by remember { mutableStateOf(false) }
	Box(
		modifier = modifier.onPreviewKeyEvent { event ->
			if (!nextUpVisible && !visibilityState.visible &&
				(event.key == Key.DirectionLeft || event.key == Key.DirectionRight)
			) {
				if (event.type == KeyEventType.KeyDown) quickSeek(event.key)
				return@onPreviewKeyEvent true
			}
			if (quickSeekVisible && (event.key == Key.DirectionUp || event.key == Key.DirectionDown)) {
				if (event.type == KeyEventType.KeyDown) {
					finishQuickSeek()
					visibilityState.show()
				}
				return@onPreviewKeyEvent true
			}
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
			interactionEnabled = !nextUpVisible,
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

		AnimatedVisibility(
			visible = quickSeekVisible,
			modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 42.dp),
			enter = fadeIn(),
			exit = fadeOut(),
		) {
			org.jellyfin.androidtv.ui.base.Seekbar(
				progress = quickSeekPosition ?: positionInfo.active,
				duration = positionInfo.duration,
				enabled = false,
				colors = org.jellyfin.androidtv.ui.base.SeekbarDefaults.colors(
					progressColor = androidx.compose.ui.graphics.Color(0xFF8B5CF6),
				),
				modifier = Modifier
					.fillMaxWidth()
					.padding(horizontal = 96.dp)
					.height(4.dp),
			)
		}

		if (menuSpec != null) renderedMenuSpec = menuSpec
		AnimatedVisibility(
			visible = menuSpec != null,
			enter = fadeIn(animationSpec = androidx.compose.animation.core.tween(220)),
			exit = fadeOut(animationSpec = androidx.compose.animation.core.tween(220)),
		) {
			renderedMenuSpec?.let { spec ->
				PlayerMenuContent(menu = spec, onClose = closeMenu)
			}
		}

		// KFIN: playback info in the common menu style - a capsule above the
		// panel, screen-centered (same placement as the option menus)
		AnimatedVisibility(
			visible = showPlaybackInfo,
			enter = fadeIn(animationSpec = androidx.compose.animation.core.tween(220)),
			exit = fadeOut(animationSpec = androidx.compose.animation.core.tween(220)),
		) {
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

		if (item != null) {
			var nextEpisode by remember(item.id) { mutableStateOf<org.jellyfin.sdk.model.api.BaseItemDto?>(null) }
			androidx.compose.runtime.LaunchedEffect(nextUpVisible, item.id) {
				val seriesId = item.seriesId
				if (nextUpVisible && seriesId != null) {
					val adjacent = runCatching {
						withContext(NonCancellable + Dispatchers.IO) {
							api.tvShowsApi.getEpisodes(
								seriesId = seriesId,
								adjacentTo = item.id,
								isMissing = false,
								limit = 3,
							).content.items
						}
					}.getOrElse { error ->
						timber.log.Timber.w(error, "Unable to load next episode")
						emptyList()
					}
					val currentIndex = adjacent.indexOfFirst { it.id == item.id }
					nextEpisode = adjacent.getOrNull(currentIndex + 1)
				}
			}
			AnimatedVisibility(
				visible = nextUpVisible && nextEpisode != null,
				modifier = Modifier.align(Alignment.TopCenter).padding(top = 28.dp),
				enter = fadeIn() + slideInVertically { -it },
				exit = fadeOut() + slideOutVertically { -it },
			) {
			val episode = nextEpisode ?: return@AnimatedVisibility
			val nextItem = NextUpItemData(
				baseItem = episode,
				id = episode.id,
				title = episode.getDisplayName(context),
				thumbnail = episode.itemImages[ImageType.PRIMARY],
				logo = null,
			)
			NextUpOverlay(
				modifier = Modifier,
				item = nextItem,
				autoConfirm = true,
				timerOverrideMillis = 10_000,
				onCancel = {
					KfinNextUpState.dismissed = true
					KfinNextUpState.showFinal = false
					navigationRepository.goBack()
				},
				onConfirm = {
					val next = nextEpisode ?: return@NextUpOverlay
					menuScope.launch {
						videoQueueManager.setCurrentVideoQueue(listOf(next))
						videoQueueManager.setCurrentMediaPosition(0)
						KfinNextUpState.dismissed = true
						KfinNextUpState.showFinal = false
						navigationRepository.navigate(Destinations.videoPlayerNew(0), true)
					}
				},
			)
			}
		}

		MediaToasts(mediaToastRegistry)
	}
}
