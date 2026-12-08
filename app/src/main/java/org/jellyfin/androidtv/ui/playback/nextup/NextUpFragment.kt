package org.jellyfin.androidtv.ui.playback.nextup

import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.fragment.app.Fragment
import androidx.fragment.compose.content
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.data.service.BackgroundService
import org.jellyfin.androidtv.preference.UserPreferences
import org.jellyfin.androidtv.preference.constant.NEXTUP_TIMER_DISABLED
import org.jellyfin.androidtv.ui.background.AppBackground
import org.jellyfin.androidtv.ui.base.JellyfinTheme
import org.jellyfin.androidtv.ui.base.LocalTextStyle
import org.jellyfin.androidtv.ui.base.ProvideTextStyle
import org.jellyfin.androidtv.ui.base.Text
import org.jellyfin.androidtv.ui.base.button.Button
import org.jellyfin.androidtv.ui.base.button.ProgressButton
import org.jellyfin.androidtv.ui.composable.AsyncImage
import org.jellyfin.androidtv.ui.composable.FixedMotionDurationScale
import org.jellyfin.androidtv.ui.composable.modifier.overscan
import org.jellyfin.androidtv.ui.navigation.Destinations
import org.jellyfin.androidtv.ui.navigation.NavigationRepository
import org.jellyfin.androidtv.util.apiclient.getUrl
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.model.serializer.toUUIDOrNull
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import org.jellyfin.androidtv.ui.player.video.playerGlassTexture
import java.util.UUID

@Composable
fun NextUpScreen(
	itemId: UUID,
) {
	val api = koinInject<ApiClient>()
	val navigationRepository = koinInject<NavigationRepository>()
	val backgroundService = koinInject<BackgroundService>()
	val viewModel = koinViewModel<NextUpViewModel>()

	val state by viewModel.state.collectAsState()

	LaunchedEffect(itemId) {
		viewModel.setItemId(itemId)
	}

	val item by viewModel.item.collectAsState()
	if (item == null) return

	LaunchedEffect(item?.baseItem) {
		backgroundService.setBackground(item?.baseItem)
	}

	LaunchedEffect(state) {
		when (state) {
			// Open next item
			NextUpState.PLAY_NEXT -> navigationRepository.navigate(Destinations.videoPlayerNew(0), true)
			// Close activity
			NextUpState.CLOSE -> navigationRepository.goBack()
			// Unknown state
			else -> Unit
		}
	}

	val focusRequester = remember { FocusRequester() }

	Box {
		// KFIN: no logo on the next-up screen

		// Overlay
		NextUpOverlay(
			modifier = Modifier
				.align(Alignment.BottomEnd)
				.focusRequester(focusRequester),
			item = requireNotNull(item),
			onConfirm = { viewModel.playNext() },
			onCancel = { viewModel.close() },
		)
	}

	LaunchedEffect(focusRequester) {
		focusRequester.requestFocus()
	}
}

@Composable
fun NextUpOverlay(
	modifier: Modifier = Modifier,
	item: NextUpItemData,
	onConfirm: () -> Unit,
	onCancel: () -> Unit,
	autoConfirm: Boolean = true,
	timerOverrideMillis: Int? = null,
	onMoveDown: () -> Unit = onCancel,
) = ProvideTextStyle(JellyfinTheme.typography.default.copy(color = Color.White)) {
	val api = koinInject<ApiClient>()
	val userPreferences = koinInject<UserPreferences>()
	val confirmTimer = remember { Animatable(0f) }
	LaunchedEffect(item) {
		if (!autoConfirm) return@LaunchedEffect
		val durationMillis = timerOverrideMillis ?: userPreferences[UserPreferences.nextUpTimeout]
		if (durationMillis == NEXTUP_TIMER_DISABLED) {
			// Make sure to cancel any running timer
			confirmTimer.snapTo(0f)
		} else {
			withContext(FixedMotionDurationScale) {
				confirmTimer.animateTo(
					targetValue = 1f,
					animationSpec = tween(
						durationMillis = durationMillis,
						easing = LinearEasing,
					),
				)
			}
			onConfirm()
		}
	}

	val focusRequester = remember { FocusRequester() }
	LaunchedEffect(item) {
		kotlinx.coroutines.delay(100)
		runCatching { focusRequester.requestFocus() }
	}
	Row(
		horizontalArrangement = Arrangement.spacedBy(16.dp),
		modifier = modifier
			.padding(bottom = 8.dp)
			.width(576.dp)
			.clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
			.background(org.jellyfin.androidtv.ui.home.compose.ObsidianTheme.modalBackground.copy(alpha = 0.6f))
			.playerGlassTexture()
			.border(1.dp, Color(0x33FFFFFF), androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
			.padding(16.dp)
			.onKeyEvent {
				if (it.key == Key.DirectionDown && it.type == KeyEventType.KeyDown) {
					onMoveDown()
					true
				} else false
			}
			.focusRestorer(focusRequester)
	) {
		item.thumbnail?.let { thumbnail ->
			Box(
				modifier = Modifier
					.align(Alignment.CenterVertically)
					.width(240.dp)
					.aspectRatio(16f / 9f)
					.shadow(6.dp, androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
					.clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
					.background(org.jellyfin.androidtv.ui.home.compose.HomeTokens.surface),
			) {
				AsyncImage(
					modifier = Modifier.fillMaxSize(),
					url = thumbnail.getUrl(api, maxWidth = 1280),
					blurHash = thumbnail.blurHash,
					aspectRatio = 16f / 9f,
					scaleType = android.widget.ImageView.ScaleType.CENTER_CROP,
				)
				Box(Modifier.matchParentSize().playerGlassTexture())
				Box(
					Modifier
						.matchParentSize()
						.border(1.dp, Color(0x66FFFFFF), androidx.compose.foundation.shape.RoundedCornerShape(12.dp)),
				)
			}
		}

		// KFIN: the text block sits directly right of the preview (16dp gap
		// from the row's spacedBy) instead of being pushed to the far edge

		Column(
			modifier = Modifier
				.align(Alignment.CenterVertically)
				.weight(1f),
			horizontalAlignment = Alignment.Start,
		) {
			Text(
				text = stringResource(R.string.lbl_next_up),
				style = LocalTextStyle.current.copy(fontSize = 34.sp),
			)
			Spacer(Modifier.height(4.dp))

			Text(
				text = item.title,
				style = LocalTextStyle.current.copy(fontSize = 16.sp),
				overflow = TextOverflow.Ellipsis,
				maxLines = 1,
			)
			Spacer(Modifier.height(16.dp))

			Row(
				modifier = Modifier
					.focusGroup()
					.focusRestorer(focusRequester)
			) {
				Button(onClick = onCancel) {
					Text(stringResource(R.string.btn_cancel))
				}

				Spacer(Modifier.width(8.dp))

				val coroutineScope = rememberCoroutineScope()
				ProgressButton(
					progress = confirmTimer.value,
					onClick = onConfirm,
					modifier = Modifier
						.focusRequester(focusRequester)
						.onFocusChanged { state ->
							// Cancel timer if focus is moved away from the button
							if (!state.isFocused) {
								coroutineScope.launch {
									confirmTimer.snapTo(0f)
								}
							}
						},
				) {
					Text(stringResource(R.string.watch_now))
				}
			}
		}
	}
}

class NextUpFragment : Fragment() {
	companion object {
		const val ARGUMENT_ITEM_ID = "item_id"
	}

	override fun onCreateView(
		inflater: LayoutInflater,
		container: ViewGroup?,
		savedInstanceState: Bundle?,
	) = content {
		val id = remember(arguments) { arguments?.getString(ARGUMENT_ITEM_ID)?.toUUIDOrNull() }
		if (id != null) {
			NextUpScreen(
				itemId = id,
			)
		}
	}
}
