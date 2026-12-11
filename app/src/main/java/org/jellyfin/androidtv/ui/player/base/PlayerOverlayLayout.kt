package org.jellyfin.androidtv.ui.player.base

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jellyfin.androidtv.ui.base.JellyfinTheme
import org.jellyfin.androidtv.ui.composable.modifier.overscan
import timber.log.Timber
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

@Composable
fun PlayerOverlayLayout(
	modifier: Modifier = Modifier,
	visibilityState: PlayerOverlayVisibilityState = rememberPlayerOverlayVisibility(),
	header: (@Composable () -> Unit)? = null,
	controls: (@Composable () -> Unit)? = null,
	// KFIN: lets an in-window overlay (the option menus) consume Back before
	// the panel hides
	onBackOverride: (() -> Boolean)? = null,
	interactionEnabled: Boolean = true,
) {
	// KFIN: the key that woke the overlay up also has its KeyUp swallowed -
	// otherwise the release landed on the focused button and e.g. paused
	// the video right as the panel appeared
	val swallowKeyUp = remember { mutableStateOf<Key?>(null) }
	val surfaceFocusRequester = remember { FocusRequester() }
	LaunchedEffect(visibilityState.visible, interactionEnabled) {
		if (!visibilityState.visible && interactionEnabled) {
			surfaceFocusRequester.requestFocus()
		}
	}
	LaunchedEffect(interactionEnabled) {
		if (interactionEnabled) {
			delay(300)
			surfaceFocusRequester.requestFocus()
		}
	}

	Box(
	modifier = modifier
		.fillMaxSize()
		.focusRequester(surfaceFocusRequester)
		.focusable()
		.onPreviewKeyEvent {
			if (!interactionEnabled) return@onPreviewKeyEvent false
			if (it.type == KeyEventType.KeyUp && swallowKeyUp.value == it.key) {
				swallowKeyUp.value = null
				return@onPreviewKeyEvent true
			}

			// KFIN: reset the hide timer on key DOWNS only, and never for Back -
			// the KeyUp of the very Back press that hid the panel re-showed it
			// through this branch (the state recomposition lags a frame)
			if (it.type == KeyEventType.KeyDown && it.key != Key.Back && visibilityState.visible) {
				visibilityState.show()
			}

			// Otherwise, only act on key down
			if (it.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false

			if (it.key == Key.Back && visibilityState.visible) {
				if (onBackOverride?.invoke() != true) visibilityState.hide()
				// KFIN: the KeyUp of this press must be swallowed too - an
				// unconsumed Back KeyUp triggers onBackPressed and closes the
				// whole player right after the panel hid
				swallowKeyUp.value = Key.Back
				true
			} else if ((it.key == Key.DirectionCenter || it.key == Key.DirectionUp || it.key == Key.DirectionDown) && !visibilityState.visible) {
				// KFIN: the panel wakes up on UP, DOWN or OK while the video plays
				// fullscreen; the waking press is swallowed whole
				swallowKeyUp.value = it.key
				visibilityState.show()
				true
			} else {
				false
			}
		}
) {
	if (header != null) {
		AnimatedVisibility(
			visible = visibilityState.visible,
			modifier = Modifier
				.align(Alignment.TopCenter),
			enter = slideInVertically() + fadeIn(),
			exit = slideOutVertically() + fadeOut(),
		) {
			Box(
				modifier = Modifier
					.fillMaxWidth()
					.fillMaxHeight(1f / 3)
					.background(
						brush = Brush.verticalGradient(
							colors = listOf(
								Color.Black.copy(alpha = 0.8f),
								Color.Transparent,
							)
						)
					)
					.overscan()
			) {
				header()
			}
		}
	}

	if (controls != null) {
		AnimatedVisibility(
			visible = visibilityState.visible,
			modifier = Modifier
				.align(Alignment.BottomCenter),
			enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
			exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
		) {
			// Focus trap to detect when controls need to be closed by moving the focus up
			Box(
				modifier = Modifier
					.fillMaxWidth()
					.height(0.dp)
					.focusTarget()
			)

			Box(
				contentAlignment = Alignment.BottomCenter,
				modifier = Modifier
					.fillMaxWidth()
					// KFIN: wrap the content - the fixed 1/3 height clipped the
					// capsule's action row (subtitles / audio / speed)
					.wrapContentHeight()
					.overscan()
					.focusProperties {
						// Hide overlay when focus is moved out by going up
						onExit = {
							if (requestedFocusDirection == FocusDirection.Up) {
								Timber.i("Hide reason: focus moved up")
								visibilityState.hide()
								cancelFocusChange()
							}
						}
					},
			) {
				JellyfinTheme(
					colorScheme = JellyfinTheme.colorScheme.copy(
						button = Color.Transparent
					)
				) {
					controls()
				}
			}
		}
	}
}
}

data class PlayerOverlayVisibilityState(
	val visible: Boolean,

	val toggle: () -> Unit,
	val show: () -> Unit,
	val hide: () -> Unit,
)

@Composable
fun rememberPlayerOverlayVisibility(
	timeout: Duration = 5.seconds,
	// KFIN: pinned (paused playback) keeps the panel open until resumed
	pinned: Boolean = false,
): PlayerOverlayVisibilityState {
	val scope = rememberCoroutineScope()
	var timerVisible by remember { mutableStateOf(false) }
	var timerJob by remember { mutableStateOf<Job?>(null) }
	val pinnedState = androidx.compose.runtime.rememberUpdatedState(pinned)

	fun show() {
		timerJob?.cancel()
		timerVisible = true
		timerJob = scope.launch {
			delay(timeout)
			if (!pinnedState.value) timerVisible = false
		}
	}

	// KFIN: pause pins the panel; resuming restarts the auto-hide timer
	LaunchedEffect(pinned) {
		if (pinned) {
			timerJob?.cancel()
			timerVisible = true
		}
	}

	fun hide() {
		timerJob?.cancel()
		timerJob = null
		timerVisible = false
	}

	fun toggle() {
		if (timerVisible) hide()
		else show()
	}

	// Force visibility when not the active window, reset timer when it changes
	// to make sure popups keep the overlay visible
	val windowInfo = LocalWindowInfo.current
	val visible = timerVisible || !windowInfo.isWindowFocused

	var previousIsWindowFocused by remember { mutableStateOf(windowInfo.isWindowFocused) }
	LaunchedEffect(windowInfo.isWindowFocused) {
		if (windowInfo.isWindowFocused != previousIsWindowFocused) show()
		previousIsWindowFocused = windowInfo.isWindowFocused
	}

	return PlayerOverlayVisibilityState(
		visible = visible,
		toggle = ::toggle,
		show = ::show,
		hide = ::hide,
	)
}
