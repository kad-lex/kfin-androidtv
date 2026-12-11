package org.jellyfin.androidtv.ui.player.video

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.clickable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onVisibilityChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.ui.base.Icon
import org.jellyfin.androidtv.ui.base.LocalTextStyle
import org.jellyfin.androidtv.ui.base.Text
import org.jellyfin.androidtv.ui.base.button.IconButton
import org.jellyfin.androidtv.ui.base.popover.Popover
import org.jellyfin.androidtv.ui.composable.rememberPlayerPositionInfo
import org.jellyfin.androidtv.ui.player.base.PlayerSeekbar
import org.jellyfin.playback.core.PlaybackManager
import kotlinx.coroutines.launch
import org.jellyfin.androidtv.ui.composable.rememberQueueEntry
import org.jellyfin.playback.core.backend.PlayerTrackType
import org.jellyfin.playback.core.mediastream.MediaConversionMethod
import org.jellyfin.playback.core.mediastream.MediaStreamAudioTrack
import org.jellyfin.playback.core.mediastream.MediaStreamSubtitleTrack
import org.jellyfin.playback.core.mediastream.MediaStreamVideoTrack
import org.jellyfin.playback.core.mediastream.mediaStreamFlow
import org.jellyfin.playback.jellyfin.mediastream.KfinStreamSwitcher
import org.jellyfin.playback.jellyfin.queue.baseItem
import org.jellyfin.playback.core.backend.SelectableTrack
import org.jellyfin.playback.core.model.PlayState
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.playback.core.queue.queue
import org.koin.compose.koinInject
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.DurationUnit

import java.util.UUID

object KfinSeriesTrackMemory {
	data class Selection(val audioIndex: Int? = null, val subtitleIndex: Int? = null)
	private val selections = mutableMapOf<UUID, Selection>()

	fun get(seriesId: UUID?): Selection = selections[seriesId] ?: Selection()
	fun setAudio(seriesId: UUID?, index: Int) {
		if (seriesId != null) selections[seriesId] = get(seriesId).copy(audioIndex = index)
	}
	fun setSubtitle(seriesId: UUID?, index: Int) {
		if (seriesId != null) selections[seriesId] = get(seriesId).copy(subtitleIndex = index)
	}
}

@Composable
fun VideoPlayerControls(
	item: BaseItemDto? = null,
	playbackManager: PlaybackManager = koinInject(),
	onPlaybackInfoClick: () -> Unit = {},
	onOpenMenu: (KfinPlayerMenu) -> Unit = {},
) {
	val playState by playbackManager.state.playState.collectAsState()
	val entryIndex by playbackManager.queue.entryIndex.collectAsState()
	val queueEntry by rememberQueueEntry(playbackManager)
	val stream by (queueEntry?.mediaStreamFlow?.collectAsState(null)
		?: remember { mutableStateOf(null) })
	// KFIN: menus prefer the BASE ITEM's media source (stable across
	// stream restarts) and fall back to the resolved stream's tracks when
	// the queue entry carries no media source info
	val audioOptions = remember(queueEntry, stream) {
		val sdk = queueEntry?.baseItem?.mediaSources
		?.maxByOrNull { it.mediaStreams?.size ?: 0 }
		?.mediaStreams.orEmpty()
		.filter { it.type == org.jellyfin.sdk.model.api.MediaStreamType.AUDIO }
		if (sdk.isNotEmpty()) {
		sdk.map { TrackOption(it.index, it.displayTitle ?: it.language ?: "Дорожка ${it.index + 1}") }
		} else {
		stream?.tracks.orEmpty().filterIsInstance<MediaStreamAudioTrack>()
			.map { TrackOption(it.index, it.displayName ?: it.codec) }
		}
	}
	val subtitleOptions = remember(queueEntry, stream) {
		val sdk = queueEntry?.baseItem?.mediaSources
		?.maxByOrNull { it.mediaStreams?.size ?: 0 }
		?.mediaStreams.orEmpty()
		.filter { it.type == org.jellyfin.sdk.model.api.MediaStreamType.SUBTITLE }
		if (sdk.isNotEmpty()) {
		sdk.map { TrackOption(it.index, it.displayTitle ?: it.language ?: "Дорожка ${it.index + 1}") }
		} else {
		stream?.tracks.orEmpty().filterIsInstance<MediaStreamSubtitleTrack>()
			.map { TrackOption(it.index, it.displayName) }
		}
	}
	val isTranscode = stream?.conversionMethod == MediaConversionMethod.Transcode
	val noiseBrush = rememberGlassNoiseBrush()
	val noiseTransition = rememberInfiniteTransition(label = "playerGlassNoise")
	val noiseOffset by noiseTransition.animateFloat(
		initialValue = 0f,
		targetValue = 64f,
		animationSpec = infiniteRepeatable(tween(8000, easing = LinearEasing), RepeatMode.Restart),
		label = "playerGlassNoiseOffset",
	)

	// KFIN: the controls live in the same black capsule panel the leanback
	// player used - title + episode line, seekbar, centered transport row
	Column(
		verticalArrangement = Arrangement.spacedBy(10.dp),
		modifier = Modifier
			.width(720.dp)
			.graphicsLayer {
				scaleX = 0.8f
				scaleY = 0.8f
				transformOrigin = TransformOrigin(0.5f, 1f)
			}
			.clip(RoundedCornerShape(16.dp))
			.background(org.jellyfin.androidtv.ui.home.compose.ObsidianTheme.modalBackground.copy(alpha = 0.6f))
			.drawBehind {
				drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(
					listOf(Color(0x14FFFFFF), Color.Transparent, Color(0x14000000)),
				))
				drawContext.canvas.save()
				drawContext.canvas.translate(noiseOffset, noiseOffset / 2f)
				drawRect(noiseBrush)
				drawContext.canvas.restore()
			}
			.border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(16.dp))
			.padding(horizontal = 20.dp, vertical = 14.dp),
	) {
		Row(verticalAlignment = Alignment.CenterVertically) {
			Column(modifier = Modifier.weight(1f)) {
				Text(
					text = when {
						item == null -> ""
						item.type == BaseItemKind.EPISODE -> item.seriesName ?: item.name.orEmpty()
						else -> item.name.orEmpty()
					},
					color = Color.White,
					fontSize = 16.sp,
					fontWeight = FontWeight.Bold,
					maxLines = 1,
					overflow = TextOverflow.Ellipsis,
				)
				val subtitle = when {
					item == null -> ""
					item.type == BaseItemKind.EPISODE -> buildString {
						append("S${item.parentIndexNumber ?: "?"}:E${item.indexNumber ?: "?"}")
						item.name?.let { append(" — ").append(it) }
					}
					else -> item.productionYear?.toString().orEmpty()
				}
				Text(
					text = subtitle,
					color = org.jellyfin.androidtv.ui.home.compose.ObsidianTheme.textSecondary,
					fontSize = 12.sp,
					maxLines = 1,
					overflow = TextOverflow.Ellipsis,
				)
				// KFIN: stream badges - resolution / HDR / audio format and, most
				// importantly, whether the server direct-plays or has to transcode
				StreamBadgesRow(stream)
			}
			Spacer(Modifier.width(12.dp))
			PositionText(playbackManager)
		}

		// KFIN: explicit focus wiring - directional search kept skipping the
		// seekbar and exited the panel (hiding it) instead
		val seekbarFocusRequester = remember { FocusRequester() }
		PlayerSeekbar(
			playbackManager = playbackManager,
			modifier = Modifier
				.fillMaxWidth()
				.focusRequester(seekbarFocusRequester),
		)

		// KFIN: the action set mirrors the leanback player. The pickers are
		// built from the resolved media STREAM (stable) instead of polling
		// ExoPlayer groups - the buttons no longer jump around.

		val streamSwitcher = remember { playbackManager.getService(KfinStreamSwitcher::class) }
		val seriesId = item?.seriesId
		androidx.compose.runtime.LaunchedEffect(seriesId, stream) {
			val currentStream = stream ?: return@LaunchedEffect
			val selection = KfinSeriesTrackMemory.get(seriesId)
			streamSwitcher?.overrides?.audioStreamIndex = selection.audioIndex?.let(audioOptions::getOrNull)?.index
			kotlinx.coroutines.delay(500)
			selection.audioIndex?.let { saved ->
				if (!isTranscode) {
					runCatching { playbackManager.backend.getSelectableTracks() }.getOrDefault(emptyList())
						.filter { it.type == PlayerTrackType.AUDIO }
						.getOrNull(saved)?.let { playbackManager.backend.selectTrack(it) }
				}
			}
			selection.subtitleIndex?.let { saved ->
				if (saved < 0) {
					playbackManager.backend.clearTracks(PlayerTrackType.SUBTITLE)
				} else {
					runCatching { playbackManager.backend.getSelectableTracks() }.getOrDefault(emptyList())
						.filter { it.type == PlayerTrackType.SUBTITLE }
						.getOrNull(saved)?.let { playbackManager.backend.selectTrack(it) }
				}
			}
		}
		val actionScope = rememberCoroutineScope()

		// KFIN: transport stays dead center, the other actions flank it on
		// the sides (navigation left, track/speed pickers right)
		Row(
			verticalAlignment = Alignment.CenterVertically,
			modifier = Modifier
				.fillMaxWidth()
				.onPreviewKeyEvent { event ->
					if (event.key == androidx.compose.ui.input.key.Key.DirectionUp &&
						event.type == androidx.compose.ui.input.key.KeyEventType.KeyDown
					) {
						runCatching { seekbarFocusRequester.requestFocus() }
						true
					} else false
				}
				.focusRestorer()
				.focusGroup()
		) {
			Row(
				horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
				verticalAlignment = Alignment.CenterVertically,
				modifier = Modifier.weight(1f),
			) {
				if (entryIndex > 0) PreviousEntryButton(playbackManager)
				if (entryIndex < playbackManager.queue.estimatedSize - 1) NextEntryButton(playbackManager)
				if (subtitleOptions.isNotEmpty()) {
					SubtitlePickerButton(
						playbackManager = playbackManager,
						tracks = subtitleOptions,
						seriesId = item?.seriesId,
						onOpenMenu = onOpenMenu,
					)
				}
				// KFIN: sound & quality on the left, like the leanback bottom row
				if (audioOptions.size > 1) {
					AudioPickerButton(
						playbackManager = playbackManager,
						tracks = audioOptions,
						seriesId = item?.seriesId,
						isTranscode = isTranscode,
						onOpenMenu = onOpenMenu,
						onRestart = { audioIndex ->
							actionScope.launch {
								streamSwitcher?.restartCurrent(
									audioStreamIndex = audioIndex,
									maxBitrateMbps = streamSwitcher.overrides.maxBitrateMbps,
								)
							}
						},
					)
				}
				if (stream != null) {
					QualityPickerButton(
						onOpenMenu = onOpenMenu,
						currentBitrate = streamSwitcher?.overrides?.maxBitrateMbps,
						onSelect = { bitrate ->
							actionScope.launch {
								streamSwitcher?.restartCurrent(
									audioStreamIndex = streamSwitcher.overrides.audioStreamIndex,
									maxBitrateMbps = bitrate,
								)
							}
						},
					)
				}
			}
			Row(
				horizontalArrangement = Arrangement.spacedBy(12.dp),
				verticalAlignment = Alignment.CenterVertically,
			) {
				RewindButton(playbackManager)
				PlayPauseButton(playbackManager, playState)
				FastForwardButton(playbackManager)
			}
			Row(
				horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.Start),
				verticalAlignment = Alignment.CenterVertically,
				modifier = Modifier.weight(1f),
			) {
				ZoomPickerButton(onOpenMenu = onOpenMenu)
				PlaybackInfoButton(onClick = onPlaybackInfoClick)
				SpeedPickerButton(playbackManager, onOpenMenu = onOpenMenu)
			}
		}
	}
}

/**
 * KFIN: after a picker menu closes the focus must return to ITS button -
 * otherwise the popup teardown dumps it on a neighbour (the "i glitch")
 */
@Composable
private fun rememberPickerFocus(): Pair<FocusRequester, () -> Unit> {
	val requester = remember { FocusRequester() }
	val scope = rememberCoroutineScope()
	val restore: () -> Unit = {
		scope.launch {
			// KFIN: one delayed request - repeated steals made the highlight
			// visibly jump between the button and its neighbours
			kotlinx.coroutines.delay(120)
			runCatching { requester.requestFocus() }
		}
	}
	return requester to restore
}

@Composable
private fun StreamBadgesRow(stream: org.jellyfin.playback.core.mediastream.PlayableMediaStream?) {
	if (stream == null) return
	val videoTrack = stream.tracks.filterIsInstance<MediaStreamVideoTrack>().firstOrNull()
	val audioTrack = stream.tracks.filterIsInstance<MediaStreamAudioTrack>().firstOrNull()

	// KFIN: resolution classes are named by HEIGHT (1080p/1440p/2160p)
	val resolution = videoTrack?.height?.let { h ->
		when {
			h > 1440 -> "4K"
			h >= 1400 -> "2K"
			h >= 1000 -> "1080p"
			h >= 700 -> "720p"
			else -> null
		}
	}
	val hdr = videoTrack?.videoRange?.uppercase()?.let { range ->
		when {
			"DOVI" in range || "DOLBY" in range -> "Dolby Vision"
			"HDR10_PLUS" in range || "HDR10+" in range -> "HDR10+"
			"HDR" in range -> "HDR10"
			"HLG" in range -> "HLG"
			else -> "SDR"
		}
	}
	val audio = audioTrack?.let { track ->
		val codec = track.codec.uppercase().let {
			when {
				"EAC3" in it || "E-AC-3" in it -> "EAC3"
				"AC3" in it -> "AC3"
				"DTS" in it -> "DTS"
				"TRUEHD" in it -> "TrueHD"
				"AAC" in it -> "AAC"
				"FLAC" in it -> "FLAC"
				"PCM" in it -> "PCM"
				else -> it.take(6)
			}
		}
		val channels = when {
			track.channels >= 8 -> " 7.1"
			track.channels >= 6 -> " 5.1"
			track.channels == 2 -> " 2.0"
			else -> ""
		}
		codec + channels
	}

	Row(
		horizontalArrangement = Arrangement.spacedBy(5.dp),
		verticalAlignment = Alignment.CenterVertically,
		modifier = Modifier.padding(top = 3.dp),
	) {
		// KFIN: the playback method is the headline badge - green when the
		// client understands the server signal as-is, loud orange when the
		// server has to transcode it
		when (stream.conversionMethod) {
			MediaConversionMethod.None -> PlayerBadge("DIRECT PLAY", org.jellyfin.androidtv.ui.home.compose.ObsidianTheme.badgeDirectPlayBg, org.jellyfin.androidtv.ui.home.compose.ObsidianTheme.badgeDirectPlayText)
			MediaConversionMethod.Remux -> PlayerBadge("REMUX", org.jellyfin.androidtv.ui.home.compose.ObsidianTheme.badgeRemuxBg, org.jellyfin.androidtv.ui.home.compose.ObsidianTheme.badgeRemuxText)
			MediaConversionMethod.Transcode -> PlayerBadge("TRANSCODE", org.jellyfin.androidtv.ui.home.compose.ObsidianTheme.badgeTranscodeBg, org.jellyfin.androidtv.ui.home.compose.ObsidianTheme.badgeTranscodeText)
		}
		resolution?.let { PlayerBadge(it) }
		hdr?.let { PlayerBadge(it) }
		audio?.let { PlayerBadge(it) }
	}
}

@Composable
private fun PlayerBadge(
	text: String,
	background: Color = org.jellyfin.androidtv.ui.home.compose.ObsidianTheme.chipBackground,
	foreground: Color = org.jellyfin.androidtv.ui.home.compose.ObsidianTheme.textSecondary,
) {
	Box(
		modifier = Modifier
			.clip(RoundedCornerShape(5.dp))
			.background(background)
			.padding(horizontal = 5.dp, vertical = 1.dp),
	) {
		Text(
			text = text,
			color = foreground,
			fontSize = 9.sp,
			fontWeight = FontWeight.SemiBold,
			maxLines = 1,
		)
	}
}

@Composable
private fun SubtitlePickerButton(
	playbackManager: PlaybackManager,
	tracks: List<TrackOption>,
	seriesId: UUID?,
	onOpenMenu: (KfinPlayerMenu) -> Unit,
) {
	val (focusRequester, _) = rememberPickerFocus()
	var selected by remember(seriesId) { mutableStateOf(KfinSeriesTrackMemory.get(seriesId).subtitleIndex ?: -1) }
	val offLabel = stringResource(R.string.kfin_off)
	IconButton(
		onClick = {
			val labels = listOf(offLabel) + tracks.map { it.label }
			onOpenMenu(KfinPlayerMenu(
				items = labels,
				checkedIndex = selected + 1,
				columnsOverride = 1,
					wideItems = true,
				openerFocus = focusRequester,
			) { index ->
				selected = index - 1
				KfinSeriesTrackMemory.setSubtitle(seriesId, selected)
				val exoSubs = runCatching { playbackManager.backend.getSelectableTracks() }
					.getOrDefault(emptyList())
					.filter { it.type == PlayerTrackType.SUBTITLE }
				if (index == 0) {
					playbackManager.backend.clearTracks(PlayerTrackType.SUBTITLE)
				} else {
					exoSubs.getOrNull(index - 1)?.let { playbackManager.backend.selectTrack(it) }
				}
			})
		},
		modifier = Modifier.focusRequester(focusRequester),
	) {
		Icon(
			imageVector = ImageVector.vectorResource(R.drawable.ic_select_subtitle),
			contentDescription = stringResource(R.string.lbl_subtitle_track),
		)
	}
}
@Composable
private fun AudioPickerButton(
	playbackManager: PlaybackManager,
	tracks: List<TrackOption>,
	seriesId: UUID?,
	isTranscode: Boolean,
	onRestart: (Int) -> Unit,
	onOpenMenu: (KfinPlayerMenu) -> Unit,
) {
	val (focusRequester, _) = rememberPickerFocus()
	var selected by remember(seriesId) { mutableStateOf(KfinSeriesTrackMemory.get(seriesId).audioIndex ?: 0) }
	IconButton(
		onClick = {
			onOpenMenu(KfinPlayerMenu(
				items = tracks.map { it.label },
				checkedIndex = selected.coerceIn(0, tracks.size - 1),
				columnsOverride = 1,
					wideItems = true,
				openerFocus = focusRequester,
			) { index ->
				selected = index
				KfinSeriesTrackMemory.setAudio(seriesId, index)
				val track = tracks.getOrNull(index) ?: return@KfinPlayerMenu
				if (isTranscode) {
					// KFIN: transcoded streams carry one audio track - restart
					// the stream with the chosen AudioStreamIndex (leanback way)
					onRestart(track.index)
				} else {
					val exoAudio = runCatching { playbackManager.backend.getSelectableTracks() }
						.getOrDefault(emptyList())
						.filter { it.type == PlayerTrackType.AUDIO }
					exoAudio.getOrNull(index)?.let { playbackManager.backend.selectTrack(it) }
				}
			})
		},
		modifier = Modifier.focusRequester(focusRequester),
	) {
		Icon(
			imageVector = ImageVector.vectorResource(R.drawable.ic_select_audio),
			contentDescription = stringResource(R.string.lbl_audio_track),
		)
	}
}
@Composable
private fun QualityPickerButton(
	currentBitrate: Float?,
	onSelect: (Float?) -> Unit,
	onOpenMenu: (KfinPlayerMenu) -> Unit,
) {
	val (focusRequester, _) = rememberPickerFocus()
	// KFIN: the leanback ladder - a bitrate cap only, the resolution always
	// stays original; "Direct Play" lifts the cap (profile default)
	val bitrates = listOf(200f, 180f, 140f, 120f, 110f, 100f, 90f, 80f, 70f, 60f, 50f, 40f, 30f, 20f, 15f, 10f, 5f, 3f, 2f, 1f, 0.72f, 0.42f)
	val options: List<Pair<String, Float?>> = listOf("Direct Play" to null) +
		bitrates.map { bitrate ->
			val label = if (bitrate >= 1f) "${bitrate.toInt()} Мбит/с" else "${(bitrate * 1000).toInt()} Кбит/с"
			label to bitrate
		}
	IconButton(
		onClick = {
			onOpenMenu(KfinPlayerMenu(
				items = options.map { it.first },
				checkedIndex = options.indexOfFirst { it.second == currentBitrate }.coerceAtLeast(0),
				openerFocus = focusRequester,
			) { index -> onSelect(options.getOrNull(index)?.second) })
		},
		modifier = Modifier.focusRequester(focusRequester),
	) {
		Icon(
			imageVector = ImageVector.vectorResource(R.drawable.ic_select_quality),
			contentDescription = stringResource(R.string.kfin_quality),
		)
	}
}
@Composable
private fun ZoomPickerButton(
	onOpenMenu: (KfinPlayerMenu) -> Unit,
) {
	val (focusRequester, _) = rememberPickerFocus()
	val mode by org.jellyfin.androidtv.ui.player.base.KfinPlayerZoom.mode.collectAsState()
	val modes = listOf(stringResource(R.string.kfin_zoom_fit), stringResource(R.string.kfin_zoom_fill), stringResource(R.string.kfin_zoom_stretch))
	IconButton(
		onClick = {
			onOpenMenu(KfinPlayerMenu(
				items = modes,
				checkedIndex = mode.coerceIn(0, modes.size - 1),
				openerFocus = focusRequester,
			) { index -> org.jellyfin.androidtv.ui.player.base.KfinPlayerZoom.mode.value = index })
		},
		modifier = Modifier.focusRequester(focusRequester),
	) {
		Icon(
			imageVector = ImageVector.vectorResource(R.drawable.ic_aspect_ratio),
			contentDescription = stringResource(R.string.kfin_zoom_mode),
		)
	}
}
@Composable
private fun SpeedPickerButton(
	playbackManager: PlaybackManager,
	onOpenMenu: (KfinPlayerMenu) -> Unit,
) {
	val (focusRequester, _) = rememberPickerFocus()
	val speed by playbackManager.state.speed.collectAsState()
	val normalSpeedLabel = stringResource(R.string.kfin_speed_normal)
	IconButton(
		onClick = {
			val options = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
			onOpenMenu(KfinPlayerMenu(
				items = options.map { if (it == 1.0f) normalSpeedLabel else "${it}x" },
				checkedIndex = options.indexOfFirst { it == speed }.coerceAtLeast(0),
				openerFocus = focusRequester,
			) { index -> options.getOrNull(index)?.let { playbackManager.state.setSpeed(it) } })
		},
		modifier = Modifier.focusRequester(focusRequester),
	) {
		Icon(
			imageVector = ImageVector.vectorResource(R.drawable.ic_playback_speed),
			contentDescription = stringResource(R.string.lbl_playback_speed),
		)
	}
}
/**
 * KFIN: an open option menu of the player panel. Rendered IN the player
 * window (not a Popup) - popup dismissal made the framework re-home the
 * focus to a random neighbour, which read as buttons "jumping".
 */
/** KFIN: a picker entry - stable id + label, from either data source */
data class TrackOption(val index: Int, val label: String)

class KfinPlayerMenu(
	val items: List<String>,
	val checkedIndex: Int,
	val columnsOverride: Int? = null,
	val wideItems: Boolean = false,
	val openerFocus: FocusRequester? = null,
	val onSelect: (Int) -> Unit,
)

@Composable
private fun rememberGlassNoiseBrush(): ShaderBrush = remember {
	val size = 64
	val random = java.util.Random(7L)
	val pixels = IntArray(size * size) {
		val shade = random.nextInt(256)
		(shade / 40 shl 24) or (shade shl 16) or (shade shl 8) or shade
	}
	val bitmap = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
	bitmap.setPixels(pixels, 0, size, 0, 0, size, size)
	ShaderBrush(ImageShader(bitmap.asImageBitmap(), TileMode.Repeated, TileMode.Repeated))
}

@Composable
fun PlayerMenuContent(
	menu: KfinPlayerMenu,
	onClose: () -> Unit,
) {
	val columns = menu.columnsOverride ?: if (menu.items.size > 8) 3 else menu.items.size
	val checkedFocusRequester = remember { FocusRequester() }
	Box(
		modifier = Modifier.fillMaxSize(),
		contentAlignment = Alignment.BottomCenter,
	) {
		Column(
			modifier = Modifier
				.padding(bottom = 190.dp)
				.clip(RoundedCornerShape(12.dp))
				.background(org.jellyfin.androidtv.ui.home.compose.ObsidianTheme.modalBackground.copy(alpha = 0.6f))
				.playerGlassTexture()
				.border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(12.dp))
				.padding(8.dp),
		) {
			menu.items.chunked(columns).forEachIndexed { rowIndex, rowItems ->
				Row(horizontalArrangement = Arrangement.Start) {
					rowItems.forEachIndexed { columnIndex, label ->
						val index = rowIndex * columns + columnIndex
						PlayerMenuPill(
							label = label,
							wide = menu.wideItems,
							checked = index == menu.checkedIndex,
							onClick = {
								menu.onSelect(index)
								onClose()
							},
							modifier = if (index == menu.checkedIndex) Modifier.focusRequester(checkedFocusRequester) else Modifier,
						)
					}
				}
			}
		}
	}
	LaunchedEffect(menu) {
		kotlinx.coroutines.delay(80)
		try { checkedFocusRequester.requestFocus() } catch (_: Exception) {}
	}
}

@Composable
private fun PlayerMenuPill(
	label: String,
	wide: Boolean,
	checked: Boolean,
	onClick: () -> Unit,
	modifier: Modifier = Modifier,
) {
	var focused by remember { mutableStateOf(false) }
	Row(
		verticalAlignment = Alignment.CenterVertically,
		modifier = modifier
			.then(if (wide) Modifier.widthIn(max = 600.dp) else Modifier.width(150.dp))
			.padding(2.dp)
			.clip(RoundedCornerShape(999.dp))
			.background(if (focused) org.jellyfin.androidtv.ui.home.compose.ObsidianTheme.focusedButtonFill else Color.Transparent)
			.onFocusChanged { focused = it.hasFocus }
			.clickable(
				interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
				indication = null,
				onClick = onClick,
			)
			.padding(horizontal = 16.dp, vertical = 10.dp),
	) {
		if (checked) {
			Text(
				text = "✓",
				color = if (focused) Color(0xFF8B5CF6) else Color(0xFF8B5CF6),
				fontSize = 15.sp,
				fontWeight = FontWeight.Bold,
			)
			Spacer(Modifier.width(8.dp))
		}
		Text(
			text = label,
			color = if (focused) org.jellyfin.androidtv.ui.home.compose.ObsidianTheme.background else org.jellyfin.androidtv.ui.home.compose.ObsidianTheme.text,
			fontSize = 15.sp,
			maxLines = 1,
			overflow = TextOverflow.Ellipsis,
		)
	}
}

@Composable
private fun PlayPauseButton(
	playbackManager: PlaybackManager,
	playState: PlayState,
) {
	val focusRequester = remember { FocusRequester() }
	val focusScope = rememberCoroutineScope()
	IconButton(
		onClick = {
			when (playState) {
				PlayState.STOPPED,
				PlayState.ERROR -> playbackManager.state.play()

				PlayState.PLAYING -> playbackManager.state.pause()
				PlayState.PAUSED -> playbackManager.state.unpause()
			}
		},
		modifier = Modifier
			.focusRequester(focusRequester)
			.onVisibilityChanged {
				focusScope.launch {
					kotlinx.coroutines.delay(50)
					focusRequester.requestFocus()
				}
			}
	) {
		AnimatedContent(playState) { playState ->
			when (playState) {
				PlayState.PLAYING -> {
					Icon(
						imageVector = ImageVector.vectorResource(R.drawable.ic_pause),
						contentDescription = stringResource(R.string.lbl_pause),
					)
				}

				PlayState.STOPPED,
				PlayState.PAUSED,
				PlayState.ERROR -> {
					Icon(
						imageVector = ImageVector.vectorResource(R.drawable.ic_play),
						contentDescription = stringResource(R.string.lbl_play),
					)
				}
			}
		}
	}
}

@Composable
private fun RewindButton(
	playbackManager: PlaybackManager,
) = IconButton(
	onClick = { playbackManager.state.rewind() },
) {
	Icon(
		imageVector = ImageVector.vectorResource(R.drawable.ic_rewind),
		contentDescription = stringResource(R.string.rewind),
	)
}

@Composable
private fun FastForwardButton(
	playbackManager: PlaybackManager,
) = IconButton(
	onClick = { playbackManager.state.fastForward() },
) {
	Icon(
		imageVector = ImageVector.vectorResource(R.drawable.ic_fast_forward),
		contentDescription = stringResource(R.string.fast_forward),
	)
}

@Composable
private fun PreviousEntryButton(
	playbackManager: PlaybackManager,
) {
	val entryIndex by playbackManager.queue.entryIndex.collectAsState()
	val coroutineScope = rememberCoroutineScope()

	IconButton(
		enabled = entryIndex > 0,
		onClick = {
			coroutineScope.launch {
				playbackManager.queue.previous()
			}
		},
	) {
		Icon(
			imageVector = ImageVector.vectorResource(R.drawable.ic_previous),
			contentDescription = stringResource(R.string.lbl_prev_item),
		)
	}
}

@Composable
private fun NextEntryButton(
	playbackManager: PlaybackManager,
) {
	val entryIndex by playbackManager.queue.entryIndex.collectAsState()
	val coroutineScope = rememberCoroutineScope()

	IconButton(
		enabled = entryIndex < playbackManager.queue.estimatedSize - 1,
		onClick = {
			coroutineScope.launch {
				playbackManager.queue.next()
			}
		},
	) {
		Icon(
			imageVector = ImageVector.vectorResource(R.drawable.ic_next),
			contentDescription = stringResource(R.string.lbl_next_item),
		)
	}
}

private fun Duration.formatted(includeHours: Boolean): String {
	val totalSeconds = toInt(DurationUnit.SECONDS)
	val hours = totalSeconds / 3600
	val minutes = (totalSeconds % 3600) / 60
	val seconds = totalSeconds % 60

	return if (includeHours) "%02d:%02d:%02d".format(hours, minutes, seconds)
	else "%02d:%02d".format(minutes, seconds)
}

@Composable
private fun PositionText(
	playbackManager: PlaybackManager,
) {
	val positionInfo by rememberPlayerPositionInfo(playbackManager, precision = 1.seconds)
	if (positionInfo.duration == Duration.ZERO) return

	val text by remember {
		derivedStateOf {
			val includeHours = positionInfo.duration.inWholeMinutes >= 60
			val activeFormatted = positionInfo.active.formatted(includeHours)
			val durationFormatted = positionInfo.duration.formatted(includeHours)

			"$activeFormatted / $durationFormatted"
		}
	}

	Text(
		text = text,
		style = LocalTextStyle.current.copy(color = Color.White)
	)
}

@Composable
private fun MoreOptionsButton(
	content: @Composable () -> Unit,
) = Box {
	var expanded by remember { mutableStateOf(false) }
	IconButton(
		onClick = { expanded = true },
	) {
		Icon(
			imageVector = ImageVector.vectorResource(R.drawable.ic_more),
			contentDescription = stringResource(R.string.lbl_other_options),
		)
	}

	Popover(
		expanded = expanded,
		onDismissRequest = { expanded = false },
		alignment = Alignment.TopCenter,
		offset = DpOffset(0.dp, (-5).dp)
	) {
		Row(
			horizontalArrangement = Arrangement.spacedBy(12.dp),
			modifier = Modifier
				.padding(4.dp)
		) {
			content()
		}
	}
}

@Composable
fun PlaybackInfoButton(
	onClick: () -> Unit,
) = IconButton(
	onClick = onClick,
) {
	Icon(
		imageVector = ImageVector.vectorResource(R.drawable.ic_info),
		contentDescription = stringResource(R.string.playback_info),
	)
}
