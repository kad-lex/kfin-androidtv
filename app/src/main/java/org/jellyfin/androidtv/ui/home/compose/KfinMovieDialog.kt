package org.jellyfin.androidtv.ui.home.compose

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items as columnItems
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.data.repository.ItemMutationRepository
import org.jellyfin.androidtv.data.repository.ItemRepository
import org.jellyfin.androidtv.ui.base.Icon
import org.jellyfin.androidtv.ui.player.video.playerGlassTexture
import org.jellyfin.androidtv.ui.base.Text
import org.jellyfin.androidtv.ui.composable.AsyncImage
import org.jellyfin.androidtv.ui.navigation.ActivityDestinations
import org.jellyfin.androidtv.ui.playback.PlaybackLauncher
import org.jellyfin.androidtv.ui.playback.VideoQueueManager
import org.jellyfin.androidtv.ui.shared.extractAccentColorFromUrl
import org.jellyfin.androidtv.util.apiclient.getUrl
import org.jellyfin.androidtv.util.apiclient.itemImages
import org.jellyfin.androidtv.util.apiclient.primaryImage
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.api.client.extensions.tvShowsApi
import org.jellyfin.sdk.api.client.extensions.userLibraryApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.BaseItemPerson
import org.jellyfin.sdk.model.api.ImageType as SdkImageType
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.MediaStreamType
import org.jellyfin.sdk.model.api.PersonKind
import org.jellyfin.sdk.model.api.SortOrder
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import org.koin.compose.koinInject
import timber.log.Timber
import java.util.UUID
import kotlin.time.Duration.Companion.milliseconds

/**
 * KFIN: modal movie card shown over the library (per the constructor mock):
 * poster on the left (no badges), meta / quality line / overview / actions /
 * a fixed 6x2 actor grid on the right, logo slot in the top-right corner,
 * accent outline + glow around the modal. Shown in a focusable Popup so
 * D-pad and Back stay inside.
 */
@Composable
fun KfinMovieDialogHost(
	itemId: UUID?,
	onClose: () -> Unit,
	onOpenItem: (UUID) -> Unit = {},
	onCloseAll: () -> Unit = onClose,
	stack: List<UUID> = listOfNotNull(itemId),
) {
	if (itemId == null) return
	// KFIN: Back first collapses an open episode submenu, then the dialog -
	// the popup itself dismisses on back, so the logic lives here
	val episodeMenu = remember(itemId) { KfinEpisodeMenuState() }
	var closing by remember(itemId) { mutableStateOf(false) }
	LaunchedEffect(closing) {
		if (closing) {
			kotlinx.coroutines.delay(330)
			onClose()
		}
	}
	val handleBack: () -> Unit = {
		if (!episodeMenu.collapseIfExpanded()) closing = true
	}
	Popup(
		properties = PopupProperties(focusable = true),
		onDismissRequest = handleBack,
	) {
		KfinMovieDialog(itemId = itemId, onClose = onClose, onCloseAll = onCloseAll, onOpenItem = onOpenItem, stack = stack, episodeMenu = episodeMenu, onBack = handleBack, closing = closing)
	}
}

/**
 * KFIN: episode tile submenu state - the expanded tile collapses on Back
 * (instead of closing the whole dialog) and the focus returns to its tile.
 */
private class KfinEpisodeMenuState {
	var expandedId by mutableStateOf<UUID?>(null)
	var refocusId by mutableStateOf<UUID?>(null)
	// KFIN: episode whose description is shown in the overlay capsule
	var infoEpisode by mutableStateOf<BaseItemDto?>(null)

	fun collapseIfExpanded(): Boolean {
		expandedId ?: return false
		// KFIN: two-phase close - the tile grabs the focus first (via refocusId),
		// only then the buttons leave the composition. Otherwise the focus
		// flashes on the favorite button in between.
		refocusId = expandedId
		return true
	}
}

@Composable
private fun KfinMovieDialog(
	itemId: UUID,
	onClose: () -> Unit,
	onCloseAll: () -> Unit,
	onOpenItem: (UUID) -> Unit,
	stack: List<UUID>,
	episodeMenu: KfinEpisodeMenuState,
	onBack: () -> Unit,
	closing: Boolean,
) {
	val api = koinInject<ApiClient>()
	val playbackLauncher = koinInject<PlaybackLauncher>()
	val videoQueueManager = koinInject<VideoQueueManager>()
	val context = LocalContext.current

	// KFIN: keyed on itemId - switching cards (collection -> movie) must not
	// flash the previous card's content while the new one loads
	var item by remember(itemId) { mutableStateOf<BaseItemDto?>(null) }
	var itemRefresh by remember(itemId) { mutableStateOf(0) }
	var imageEditorVisible by remember(itemId) { mutableStateOf(false) }
	LaunchedEffect(itemId, itemRefresh) {
		try {
			item = withContext(Dispatchers.IO) {
				api.userLibraryApi.getItem(itemId = itemId).content
			}
		} catch (e: Exception) {
			Timber.e(e, "KFIN movie dialog: failed to load item")
		}
	}

	val playFocusRequester = remember { FocusRequester() }
	LaunchedEffect(item?.id) {
		if (item != null) {
			try { playFocusRequester.requestFocus() } catch (_: Exception) {}
		}
	}

	val backdropAlpha by animateFloatAsState(
		targetValue = if (item != null && !closing) 0.85f else 0f,
		animationSpec = tween(220, delayMillis = if (closing) 0 else 110),
		label = "mediaCardBackdropFade",
	)
	Box(
		modifier = Modifier
			.fillMaxSize()
			.background(Color.Black.copy(alpha = backdropAlpha)),
		contentAlignment = Alignment.Center,
	) {
		var cardVisible by remember(itemId) { mutableStateOf(false) }
		val cardAlpha by animateFloatAsState(if (cardVisible && !closing) 1f else 0f, tween(220, delayMillis = if (closing) 110 else 0), label = "mediaCardFade")
		val movie = item ?: return@Box
		LaunchedEffect(movie.id) { cardVisible = true }
		// KFIN: modal outline + glow use the poster's accent, same as the
		// focused card ring on the library grid
		var accent by remember { mutableStateOf(HomeTokens.accent) }
		LaunchedEffect(movie.id) {
			val posterImage = movie.itemImages[SdkImageType.PRIMARY]
			if (posterImage != null) {
				accent = extractAccentColorFromUrl(context, posterImage.getUrl(api, maxWidth = 200)) ?: HomeTokens.accent
			}
		}
		val resumeMs = movie.userData?.playbackPositionTicks?.div(10_000L)?.toInt()?.takeIf { it > 0 }
		// KFIN: the popup window must close BEFORE playback starts, otherwise it
		// stays on top of the player and swallows the remote input; the card is
		// remembered so it reopens exactly here when the player exits
		val onPlay = {
			LibraryFocusMemory.reopenDialogStack = stack.map { it.toString() }
			onCloseAll()
			playbackLauncher.launch(
				context = context,
				items = listOf(movie),
				position = resumeMs,
			)
		}
		// KFIN: a started movie also offers a from-the-beginning restart
		val onRestart = {
			LibraryFocusMemory.reopenDialogStack = stack.map { it.toString() }
			onCloseAll()
			playbackLauncher.launch(
				context = context,
				items = listOf(movie),
				position = null,
			)
		}

		Row(
			modifier = Modifier
				.width(880.dp)
				.height(470.dp)
				.graphicsLayer { alpha = cardAlpha }
				.drawBehind {
					// KFIN: accent glow around the modal (layered rects)
					val spread = 18.dp.toPx()
					for (i in 4 downTo 1) {
						val s = spread * i / 4
						drawRoundRect(
							color = accent,
							alpha = 0.10f * (1f - (i - 1f) / 4),
							topLeft = Offset(-s, -s),
							size = Size(size.width + s * 2, size.height + s * 2),
							cornerRadius = CornerRadius(20.dp.toPx() + s),
						)
					}
				}
				.clip(RoundedCornerShape(20.dp))
				.background(ObsidianTheme.modalBackground)
				.border(2.dp, accent, RoundedCornerShape(20.dp))
				.focusGroup(),
		) {
			// KFIN: left - 2:3 poster top-aligned; the freed space below holds
			// the rating / year / quality & audio badges
			Column(modifier = Modifier.padding(14.dp)) {
				MoviePoster(movie = movie)
				Spacer(Modifier.height(8.dp))
				if (movie.type == BaseItemKind.MOVIE) {
					MovieMetaRow(movie)
					Spacer(Modifier.height(5.dp))
					MovieQualityRow(movie)
				} else {
					SeriesMetaRow(series = movie)
				}
			}

			if (movie.type == BaseItemKind.SERIES) {
				// right - series column: seasons + episodes
				SeriesColumn(
					series = movie,
					playFocusRequester = playFocusRequester,
					// KFIN: playback closes the WHOLE stack - a card left open
					// would hover over the player and swallow the remote
					onClose = onCloseAll,
					menu = episodeMenu,
					onImages = { imageEditorVisible = true },
					modifier = Modifier
						.weight(1f)
						.padding(horizontal = 22.dp, vertical = 16.dp),
				)
			} else if (movie.type == BaseItemKind.MUSIC_ALBUM) {
				// right - album column: the track list
				AlbumColumn(
					album = movie,
					playFocusRequester = playFocusRequester,
					onCloseAll = onCloseAll,
					menu = episodeMenu,
					onImages = { imageEditorVisible = true },
					modifier = Modifier
						.weight(1f)
						.padding(horizontal = 22.dp, vertical = 16.dp),
				)
			} else if (movie.type == BaseItemKind.BOX_SET) {
				// right - collection column: the list of its movies
				CollectionColumn(
					collection = movie,
					playFocusRequester = playFocusRequester,
					onOpenItem = onOpenItem,
					menu = episodeMenu,
					onImages = { imageEditorVisible = true },
					modifier = Modifier
						.weight(1f)
						.padding(horizontal = 22.dp, vertical = 16.dp),
				)
			} else {
			// right - info column
			Column(
				modifier = Modifier
					.weight(1f)
					.padding(horizontal = 22.dp, vertical = 16.dp),
			) {
				MovieHeader(movie = movie)
				Spacer(Modifier.height(6.dp))
				MovieGenresRow(movie)
				val overview = movie.overview
				if (!overview.isNullOrEmpty()) {
					Spacer(Modifier.height(6.dp))
					Text(
						text = overview,
						color = Color(0xFFD7DCE4),
						fontSize = 11.sp,
						lineHeight = 15.sp,
						maxLines = 3,
						overflow = TextOverflow.Ellipsis,
					)
				}
				Spacer(Modifier.height(10.dp))
				MovieActions(
					movie = movie,
					onPlay = onPlay,
					onRestart = onRestart,
					hasResume = resumeMs != null,
					onInfo = { episodeMenu.infoEpisode = movie },
					onImages = { imageEditorVisible = true },
					onExternalPlayer = {
						LibraryFocusMemory.reopenDialogStack = stack.map { it.toString() }
						onCloseAll()
						videoQueueManager.setCurrentVideoQueue(listOf(movie))
						videoQueueManager.setCurrentMediaPosition(0)
						context.startActivity(
							ActivityDestinations.externalPlayer(context, (resumeMs ?: 0).milliseconds)
						)
					},
					playFocusRequester = playFocusRequester,
				)
				Spacer(Modifier.height(10.dp))
				MovieActorsGrid(movie = movie)
			}
			}
		}

		// KFIN: episode description capsule over the dialog (opened via "i")
		episodeMenu.infoEpisode?.let { infoEpisode ->
			EpisodeInfoCapsule(
				episode = infoEpisode,
				onClose = { episodeMenu.infoEpisode = null },
			)
		}
		if (imageEditorVisible) {
			KfinImageEditor(
				itemId = movie.id,
				onClose = { imageEditorVisible = false },
				onChanged = { itemRefresh++ },
			)
		}
	}
}

@Composable
private fun MoviePoster(
	movie: BaseItemDto,
) {
	val api = koinInject<ApiClient>()
	val poster = movie.itemImages[SdkImageType.PRIMARY]
	val progress = movie.userData?.let { ud ->
		val total = movie.runTimeTicks
		if (total != null && total > 0) (ud.playbackPositionTicks.toFloat() / total).coerceIn(0f, 1f) else 0f
	} ?: 0f

	// KFIN: native 2:3 poster ratio (square for music), no side cropping
	val square = movie.type == BaseItemKind.MUSIC_ALBUM
	Box(
		modifier = Modifier
			.width(250.dp)
			.height(if (square) 250.dp else 375.dp)
			.shadow(6.dp, RoundedCornerShape(14.dp))
			.clip(RoundedCornerShape(14.dp))
			.background(ObsidianTheme.tileBackground)
			.border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(14.dp)),
	) {
		if (poster != null) {
			AsyncImage(
				url = poster.getUrl(api, maxWidth = 600),
				blurHash = poster.blurHash,
				aspectRatio = if (square) 1f else 2f / 3f,
				scaleType = android.widget.ImageView.ScaleType.CENTER_CROP,
				modifier = Modifier.fillMaxSize(),
			)
		}
		Box(modifier = Modifier.matchParentSize().playerGlassTexture())
		// KFIN: series posters stay completely clean; movies get the same
		// bottom progress bar as the grid cards
		if (movie.type != BaseItemKind.SERIES && progress > 0f) {
			Box(
				modifier = Modifier
					.align(Alignment.BottomCenter)
					.fillMaxWidth()
					.height(6.dp)
					.background(Color(0x66000000))
			) {
				Box(
					modifier = Modifier
						.fillMaxWidth(progress)
						.height(6.dp)
						.background(HomeTokens.accent)
				)
			}
		}
	}
}

@Composable
private fun MovieHeader(
	movie: BaseItemDto,
) {
	val api = koinInject<ApiClient>()
	val logo = movie.itemImages[SdkImageType.LOGO]
	Row(verticalAlignment = Alignment.CenterVertically) {
		Text(
			text = movie.name.orEmpty().uppercase(),
			color = HomeTokens.text,
			fontSize = 24.sp,
			fontWeight = FontWeight.ExtraBold,
			maxLines = 1,
			overflow = TextOverflow.Ellipsis,
			modifier = Modifier.weight(1f),
		)
		// KFIN: fixed logo slot in the top-right corner; the logo scales to fit
		Box(
			modifier = Modifier
				.width(170.dp)
				.height(46.dp),
			contentAlignment = Alignment.CenterEnd,
		) {
			if (logo != null) {
				AsyncImage(
					url = logo.getUrl(api, maxWidth = 400),
					blurHash = null,
					scaleType = android.widget.ImageView.ScaleType.FIT_CENTER,
					modifier = Modifier.fillMaxSize(),
				)
			} else {
				movie.productionYear?.let {
					Text(
						text = it.toString(),
						color = HomeTokens.accent,
						fontSize = 16.sp,
						fontWeight = FontWeight.ExtraBold,
					)
				}
			}
		}
	}
}

/** KFIN: all badges are accent purple with white text */
@Composable
private fun Badge(text: String, highlight: Boolean = false) {
	Box(
		modifier = Modifier
			.clip(RoundedCornerShape(6.dp))
			.background(HomeTokens.accent)
			.padding(horizontal = 6.dp, vertical = 2.dp),
	) {
		Text(text = text, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
	}
}

@Composable
private fun MovieMetaRow(movie: BaseItemDto) {
	val dateFormat = remember { java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy", java.util.Locale.getDefault()) }
	Row(verticalAlignment = Alignment.CenterVertically) {
		movie.communityRating?.let {
			Text(text = "★ %.1f".format(it), color = Color(0xFFFBBF24), fontSize = 11.sp, fontWeight = FontWeight.Bold)
			Spacer(Modifier.width(8.dp))
		}
		movie.criticRating?.let {
			Text(text = "🍅 ${it.toInt()}%", color = Color(0xFF4ADE80), fontSize = 11.sp, fontWeight = FontWeight.Bold)
			Spacer(Modifier.width(8.dp))
		}
		movie.premiereDate?.let {
			Text(
				text = dateFormat.format(it),
				color = HomeTokens.textSecondary,
				fontSize = 11.sp,
			)
			Spacer(Modifier.width(8.dp))
		}
		movie.officialRating?.let {
			Badge(it, highlight = true)
			Spacer(Modifier.width(6.dp))
		}
		val hasSubs = movie.mediaSources?.firstOrNull()?.mediaStreams.orEmpty().any { it.type == MediaStreamType.SUBTITLE }
		if (hasSubs) {
			Badge("CC")
		}
	}
}

/** KFIN: resolution label of the first video stream (4K / 1080p / 720p) */
private fun resolutionLabel(item: BaseItemDto): String? {
	val video = item.mediaSources?.firstOrNull()?.mediaStreams.orEmpty()
		.firstOrNull { it.type == MediaStreamType.VIDEO } ?: return null
	// KFIN: resolution classes are named by HEIGHT (1080p/1440p/2160p) -
	// width-based tiers mislabeled 1920x1440 files as 1080p
	val h = video.height ?: return null
	return when {
		h >= 2100 -> "4K"
		h >= 1400 -> "2K"
		h >= 1000 -> "1080p"
		h >= 700 -> "720p"
		else -> null
	}
}

/** KFIN: quality badges in one row, from the first media source (4K/HDR/DTS-HD/5.1...) */
@Composable
private fun MovieQualityRow(movie: BaseItemDto) {
	val source = movie.mediaSources?.firstOrNull() ?: return
	val streams = source.mediaStreams.orEmpty()
	val labels = mutableListOf<String>()

	streams.firstOrNull { it.type == MediaStreamType.VIDEO }?.let { video ->
		val w = video.width ?: 0
		when {
			w >= 3800 -> labels += "4K"
			w >= 1900 -> labels += "1080p"
			w >= 1200 -> labels += "720p"
		}
		val range = "${video.videoRangeType} ${video.videoRange}".uppercase()
		when {
			"DOVI" in range || "DOLBY" in range -> labels += "Dolby Vision"
			"HDR" in range -> labels += "HDR"
		}
	}
	streams.firstOrNull { it.type == MediaStreamType.AUDIO }?.let { audio ->
		val profile = (audio.profile ?: "").uppercase().replace(" ", "")
		val codec = (audio.codec ?: "").uppercase().replace("-", "")
		when {
			"DOLBYATMOS" in profile || "ATMOS" in profile -> labels += "Atmos"
			"DTSHD" in profile || "DTSHD" in codec || "DTSX" in profile -> labels += "DTS-HD"
			"TRUEHD" in profile || "TRUEHD" in codec -> labels += "TrueHD"
			"EAC3" in codec -> labels += "EAC3"
			"AC3" in codec -> labels += "AC3"
			"DTS" in codec -> labels += "DTS"
		}
		when {
			(audio.channels ?: 0) >= 8 -> labels += "7.1"
			(audio.channels ?: 0) >= 6 -> labels += "5.1"
		}
	}
	if (labels.isEmpty()) return
	Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
		labels.forEach { Badge(it) }
	}
}

@Composable
private fun MovieGenresRow(movie: BaseItemDto) {
	// KFIN: runtime is meaningless for series (it is the first episode's)
	val runtimeMin = if (movie.type == BaseItemKind.SERIES) 0L else (movie.runTimeTicks ?: 0L) / 600_000_000L
	val genres = movie.genres.orEmpty()
	Row(verticalAlignment = Alignment.CenterVertically) {
		if (genres.isNotEmpty()) {
			Text(
				text = genres.joinToString(" / "),
				color = Color(0xFFAEB6C2),
				fontSize = 11.sp,
				fontWeight = FontWeight.SemiBold,
				maxLines = 1,
				overflow = TextOverflow.Ellipsis,
				modifier = Modifier.weight(1f, fill = false),
			)
		}
		if (runtimeMin > 0) {
			if (genres.isNotEmpty()) Spacer(Modifier.width(10.dp))
			Text(
				text = "Длится: " + if (runtimeMin >= 60) "${runtimeMin / 60}ч ${runtimeMin % 60}мин" else "$runtimeMin мин",
				color = HomeTokens.textSecondary,
				fontSize = 11.sp,
			)
		}
	}
}

@Composable
private fun ActionPill(
	text: String,
	icon: Int?,
	primary: Boolean,
	focusRequester: FocusRequester? = null,
	onClick: () -> Unit,
) {
	var focused by remember { mutableStateOf(false) }
	val shape = RoundedCornerShape(24.dp)
	val focusProgress = rememberKfinFocusProgress(focused)
	val glowAlpha = rememberKfinGlowAlpha(focused) * focusProgress
	Row(
		verticalAlignment = Alignment.CenterVertically,
		modifier = Modifier
			.height(38.dp)
			.accentGlowOutside(if (focused) HomeTokens.accent else null, glowAlpha * 0.8f, 24.dp)
			.clip(shape)
			.background(if (primary) Color.White else ObsidianTheme.chipBackground)
			.border(2.dp, if (focused) HomeTokens.accent.copy(alpha = 0.8f) else Color(0x26FFFFFF), shape)
			.onFocusChanged { focused = it.hasFocus }
			.then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
			.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
			.padding(horizontal = 16.dp),
	) {
		if (icon != null) {
			Icon(
				imageVector = ImageVector.vectorResource(icon),
				contentDescription = null,
				tint = if (primary) Color(0xE6000000) else Color.White,
				modifier = Modifier.size(14.dp),
			)
			Spacer(Modifier.width(7.dp))
		}
		Text(
			text = text.uppercase(),
			color = if (primary) Color(0xE6000000) else Color.White,
			fontSize = 12.sp,
			fontWeight = FontWeight.Bold,
		)
	}
}

@Composable
private fun ActionCircle(
	icon: Int,
	active: Boolean,
	contentDescription: String?,
	onClick: () -> Unit,
) {
	var focused by remember { mutableStateOf(false) }
	val focusProgress = rememberKfinFocusProgress(focused)
	val glowAlpha = rememberKfinGlowAlpha(focused) * focusProgress
	Box(
		modifier = Modifier
			.size(38.dp)
			.accentGlowOutside(if (focused) HomeTokens.accent else null, glowAlpha * 0.8f, 19.dp)
			.clip(CircleShape)
			.background(if (active) HomeTokens.accent else ObsidianTheme.chipBackground)
			.border(2.dp, if (focused) HomeTokens.accent.copy(alpha = 0.8f) else Color(0x26FFFFFF), CircleShape)
			.onFocusChanged { focused = it.hasFocus }
			.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
		contentAlignment = Alignment.Center,
	) {
		Icon(
			imageVector = ImageVector.vectorResource(icon),
			contentDescription = contentDescription,
			tint = Color.White,
			modifier = Modifier.size(16.dp),
		)
	}
}

@Composable
private fun MovieActions(
	movie: BaseItemDto,
	onPlay: () -> Unit,
	onRestart: () -> Unit,
	hasResume: Boolean,
	onExternalPlayer: () -> Unit,
	onInfo: () -> Unit,
	onImages: () -> Unit,
	playFocusRequester: FocusRequester,
) {
	val mutationRepository = koinInject<ItemMutationRepository>()
	val scope = rememberCoroutineScope()
	var played by remember(movie.id) { mutableStateOf(movie.userData?.played ?: false) }
	var favorite by remember(movie.id) { mutableStateOf(movie.userData?.isFavorite ?: false) }

	Row(
		verticalAlignment = Alignment.CenterVertically,
		horizontalArrangement = Arrangement.spacedBy(10.dp),
	) {
		if (hasResume) {
			// KFIN: started content shows resume + restart instead of plain play
			ActionPill(
				text = "Продолжить",
				icon = R.drawable.ic_play,
				primary = false,
				focusRequester = playFocusRequester,
				onClick = onPlay,
			)
			ActionPill(
				text = "Заново",
				icon = null,
				primary = false,
				onClick = onRestart,
			)
		} else {
			ActionPill(
				text = stringResource(R.string.lbl_play),
				icon = R.drawable.ic_play,
				primary = false,
				focusRequester = playFocusRequester,
				onClick = onPlay,
			)
		}
		ActionPill(
			text = stringResource(R.string.lbl_external_player),
			icon = R.drawable.ic_external_player,
			primary = false,
			onClick = onExternalPlayer,
		)
		ActionCircle(
			icon = R.drawable.ic_check,
			active = played,
			contentDescription = "played",
		) {
			val newValue = !played
			played = newValue
			scope.launch(Dispatchers.IO) {
				try {
					mutationRepository.setPlayed(movie.id, newValue)
				} catch (e: Exception) {
					Timber.e(e, "KFIN movie dialog: setPlayed failed")
				}
			}
		}
		ActionCircle(
			icon = R.drawable.ic_heart,
			active = favorite,
			contentDescription = "favorite",
		) {
			val newValue = !favorite
			favorite = newValue
			scope.launch(Dispatchers.IO) {
				try {
					mutationRepository.setFavorite(movie.id, newValue)
				} catch (e: Exception) {
					Timber.e(e, "KFIN movie dialog: setFavorite failed")
				}
			}
		}
		// KFIN: "i" opens the full description in the overlay capsule
		var infoFocused by remember { mutableStateOf(false) }
		val infoFocusProgress = rememberKfinFocusProgress(infoFocused)
			val infoGlowAlpha = rememberKfinGlowAlpha(infoFocused) * infoFocusProgress
		Box(
			modifier = Modifier
				.size(38.dp)
				.accentGlowOutside(if (infoFocused) HomeTokens.accent else null, infoGlowAlpha * 0.8f, 19.dp)
				.clip(CircleShape)
				.background(ObsidianTheme.chipBackground)
				.border(2.dp, if (infoFocused) HomeTokens.accent.copy(alpha = 0.8f) else Color(0x26FFFFFF), CircleShape)
				.onFocusChanged { infoFocused = it.hasFocus }
				.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onInfo),
			contentAlignment = Alignment.Center,
		) {
			Text(text = "i", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
		}
		ActionCircle(
			icon = R.drawable.ic_image,
			active = false,
			contentDescription = "Изображения",
			onClick = onImages,
		)
	}
}

@Composable
private fun MovieActorsGrid(
	movie: BaseItemDto,
) {
	val actors = movie.people.orEmpty().filter { it.type == PersonKind.ACTOR }.take(12)
	if (actors.isEmpty()) return
	LazyVerticalGrid(
		columns = GridCells.Fixed(6),
		modifier = Modifier
			.fillMaxWidth()
			.height(216.dp),
		horizontalArrangement = Arrangement.spacedBy(8.dp),
		verticalArrangement = Arrangement.spacedBy(8.dp),
		userScrollEnabled = false,
	) {
		items(actors, key = { it.id }) { person ->
			ActorCard(person = person)
		}
	}
}

@Composable
private fun ActorCard(
	person: BaseItemPerson,
) {
	val api = koinInject<ApiClient>()
	val image = person.primaryImage
	val shape = RoundedCornerShape(10.dp)
	// KFIN: actors are informational only - not focusable, not clickable
	Column {
		Box(
			modifier = Modifier
				.fillMaxWidth()
				.aspectRatio(1f)
				.clip(shape)
				.background(ObsidianTheme.chipBackground),
			contentAlignment = Alignment.Center,
		) {
			if (image != null) {
				AsyncImage(
					url = image.getUrl(api, maxWidth = 200),
					blurHash = image.blurHash,
					aspectRatio = 1f,
					scaleType = android.widget.ImageView.ScaleType.CENTER_CROP,
					modifier = Modifier.fillMaxSize(),
				)
			} else {
				val initials = person.name.orEmpty().split(" ")
					.mapNotNull { it.firstOrNull()?.uppercase() }
					.take(2)
					.joinToString("")
				Text(
					text = initials,
					color = Color.White,
					fontSize = 14.sp,
					fontWeight = FontWeight.Bold,
				)
			}
			val role = person.role.orEmpty()
			if (role.isNotEmpty()) {
				Box(
					modifier = Modifier
						.align(Alignment.BottomCenter)
						.padding(4.dp)
						.clip(RoundedCornerShape(5.dp))
						.background(HomeTokens.accent)
						.padding(horizontal = 5.dp, vertical = 1.dp),
				) {
					Text(
						text = role.uppercase(),
						color = Color.White,
						fontSize = 7.sp,
						fontWeight = FontWeight.SemiBold,
						maxLines = 1,
						overflow = TextOverflow.Ellipsis,
					)
				}
			}
		}
		Spacer(Modifier.height(3.dp))
		// KFIN: the caption below is the actor's real name
		Text(
			text = person.name.orEmpty(),
			color = HomeTokens.textSecondary,
			fontSize = 8.sp,
			fontWeight = FontWeight.SemiBold,
			maxLines = 1,
			overflow = TextOverflow.Ellipsis,
			textAlign = TextAlign.Center,
			modifier = Modifier.fillMaxWidth(),
		)
	}
}

// ---------------------------------------------------------------------------
// KFIN: series variant of the modal - season selector + episode list
// ---------------------------------------------------------------------------

@Composable
private fun SeriesColumn(
	series: BaseItemDto,
	playFocusRequester: FocusRequester,
	onClose: () -> Unit,
	menu: KfinEpisodeMenuState,
	onImages: () -> Unit,
	modifier: Modifier = Modifier,
) {
	val api = koinInject<ApiClient>()
	val playbackLauncher = koinInject<PlaybackLauncher>()
	val videoQueueManager = koinInject<VideoQueueManager>()
	val mutationRepository = koinInject<ItemMutationRepository>()
	val context = LocalContext.current
	val scope = rememberCoroutineScope()

	var seasons by remember { mutableStateOf<List<BaseItemDto>>(emptyList()) }
	var selectedSeasonId by remember { mutableStateOf<UUID?>(null) }
	var episodes by remember { mutableStateOf<List<BaseItemDto>>(emptyList()) }
	// KFIN: consumed once when the dialog reopens after playback - restores
	// the exact season and episode the playback was started from
	val reopenSeasonId = remember { LibraryFocusMemory.reopenSeasonId.also { LibraryFocusMemory.reopenSeasonId = null } }
	val reopenEpisodeId = remember { LibraryFocusMemory.reopenEpisodeId.also { LibraryFocusMemory.reopenEpisodeId = null } }
	val episodeListState = androidx.compose.foundation.lazy.rememberLazyListState()
	var episodeViewport by remember { mutableStateOf(0 to 0) }
	val reopenEpisodeFocusRequester = remember { FocusRequester() }

	LaunchedEffect(series.id) {
		try {
			val result = withContext(Dispatchers.IO) {
				api.tvShowsApi.getSeasons(
					seriesId = series.id,
					isMissing = false,
					fields = ItemRepository.itemFields,
				).content.items
			}
			seasons = result
			selectedSeasonId = result.firstOrNull { it.id.toString() == reopenSeasonId }?.id
				?: result.firstOrNull()?.id
		} catch (e: Exception) {
			Timber.e(e, "KFIN series dialog: failed to load seasons")
		}
	}
	LaunchedEffect(selectedSeasonId) {
		val seasonId = selectedSeasonId ?: return@LaunchedEffect
		try {
			episodes = withContext(Dispatchers.IO) {
				api.tvShowsApi.getEpisodes(
					seriesId = series.id,
					seasonId = seasonId,
					isMissing = false,
					fields = ItemRepository.itemFields,
				).content.items
			}
		} catch (e: Exception) {
			Timber.e(e, "KFIN series dialog: failed to load episodes")
		}
	}
	// KFIN: after reopening, move the focus back to the episode that played
	LaunchedEffect(episodes) {
		if (reopenEpisodeId == null || episodes.isEmpty()) return@LaunchedEffect
		val index = episodes.indexOfFirst { it.id.toString() == reopenEpisodeId }
		if (index < 0) return@LaunchedEffect
		episodeListState.scrollToItem(index)
		kotlinx.coroutines.delay(350)
		try { reopenEpisodeFocusRequester.requestFocus() } catch (_: Exception) {}
	}
	// KFIN: on a fresh open the initial focus lands on the first episode as
	// soon as the list arrives (the requester attaches only then)
	LaunchedEffect(episodes) {
		if (reopenEpisodeId != null || episodes.isEmpty()) return@LaunchedEffect
		kotlinx.coroutines.delay(100)
		try { playFocusRequester.requestFocus() } catch (_: Exception) {}
	}

	var favorite by remember(series.id) { mutableStateOf(series.userData?.isFavorite ?: false) }

	// KFIN: close the popup before any playback launch - otherwise it stays
	// on top of the player and swallows the remote input; the dialog, season
	// and episode are remembered so the return lands exactly here
	val rememberPosition: (UUID?) -> Unit = { episodeId ->
		LibraryFocusMemory.reopenDialogStack = listOf(series.id.toString())
		LibraryFocusMemory.reopenSeasonId = selectedSeasonId?.toString()
		LibraryFocusMemory.reopenEpisodeId = episodeId?.toString()
	}
	val playFrom: (Int, Boolean) -> Unit = { index, fromStart ->
		val startEpisode = episodes.getOrNull(index)
		val resume = if (fromStart) null else {
			startEpisode?.userData?.playbackPositionTicks?.div(10_000L)?.toInt()?.takeIf { it > 0 }
		}
		rememberPosition(startEpisode?.id)
		onClose()
		playbackLauncher.launch(
			context = context,
			items = episodes,
			position = resume,
			itemsPosition = index,
		)
	}
	val playExternal: (Int) -> Unit = { index ->
		val startEpisode = episodes.getOrNull(index)
		if (startEpisode != null) {
			val resume = startEpisode.userData?.playbackPositionTicks?.div(10_000L)?.toInt()?.takeIf { it > 0 }
			rememberPosition(startEpisode.id)
			onClose()
			videoQueueManager.setCurrentVideoQueue(episodes)
			videoQueueManager.setCurrentMediaPosition(index)
			context.startActivity(ActivityDestinations.externalPlayer(context, (resume ?: 0).milliseconds))
		}
	}

	Column(modifier = modifier) {
		MovieHeader(movie = series)
		Spacer(Modifier.height(6.dp))
		MovieGenresRow(series)
		val overview = series.overview
		if (!overview.isNullOrEmpty()) {
			Spacer(Modifier.height(6.dp))
			Text(
				text = overview,
				color = Color(0xFFD7DCE4),
				fontSize = 11.sp,
				lineHeight = 15.sp,
				maxLines = 2,
				overflow = TextOverflow.Ellipsis,
			)
		}
		Spacer(Modifier.height(10.dp))
		// KFIN: only the favorite toggle stays above the list; playback and
		// the watched check live in the episode tile submenu
		Row(
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(10.dp),
		) {
			ActionCircle(
				icon = R.drawable.ic_heart,
				active = favorite,
				contentDescription = "favorite",
			) {
				val newValue = !favorite
				favorite = newValue
				scope.launch(Dispatchers.IO) {
					try {
						mutationRepository.setFavorite(series.id, newValue)
					} catch (e: Exception) {
						Timber.e(e, "KFIN series dialog: setFavorite failed")
					}
				}
			}
			// KFIN: "i" opens the series description in the overlay capsule
			var infoFocused by remember { mutableStateOf(false) }
			val infoFocusProgress = rememberKfinFocusProgress(infoFocused)
			val infoGlowAlpha = rememberKfinGlowAlpha(infoFocused) * infoFocusProgress
			Box(
				modifier = Modifier
					.size(38.dp)
					.accentGlowOutside(if (infoFocused) HomeTokens.accent else null, infoGlowAlpha * 0.8f, 19.dp)
					.clip(CircleShape)
					.background(ObsidianTheme.chipBackground)
					.border(2.dp, if (infoFocused) HomeTokens.accent.copy(alpha = 0.8f) else Color(0x26FFFFFF), CircleShape)
					.onFocusChanged { infoFocused = it.hasFocus }
					.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
						menu.infoEpisode = series
					},
				contentAlignment = Alignment.Center,
			) {
				Text(text = "i", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
			}
			ActionCircle(icon = R.drawable.ic_image, active = false, contentDescription = "Изображения", onClick = onImages)
		}
		Spacer(Modifier.height(10.dp))
		if (seasons.isNotEmpty()) {
			SeasonRow(
				seasons = seasons,
				selectedSeasonId = selectedSeasonId,
				episodeCount = episodes.size,
				onSelect = { selectedSeasonId = it },
			)
			Spacer(Modifier.height(6.dp))
		}
		LazyColumn(
			state = episodeListState,
			verticalArrangement = Arrangement.spacedBy(6.dp),
			contentPadding = PaddingValues(vertical = 16.dp),
			modifier = Modifier
				.fillMaxWidth()
				.weight(1f),
		) {
			columnItems(episodes, key = { it.id }) { episode ->
				val index = episodes.indexOfFirst { it.id == episode.id }
				EpisodeRow(
					episode = episode,
					expanded = menu.expandedId == episode.id,
					refocus = menu.refocusId == episode.id,
					onClick = {
					episodeViewport = episodeListState.firstVisibleItemIndex to episodeListState.firstVisibleItemScrollOffset
					menu.expandedId = if (menu.expandedId == episode.id) null else episode.id
				},
					onCollapse = { if (menu.expandedId == episode.id) menu.expandedId = null },
				onFocused = {
					if (menu.expandedId == null) {
						scope.launch { episodeListState.animateScrollToItem(index) }
					}
				},
				onActionFocus = {
					scope.launch { episodeListState.scrollToItem(episodeViewport.first, episodeViewport.second) }
				},
					onScrimClick = { if (menu.expandedId == episode.id) menu.refocusId = episode.id },
					onRefocusHandled = {
						if (menu.refocusId == episode.id) {
							menu.refocusId = null
							menu.expandedId = null
						}
					},
					onResume = { if (index >= 0) playFrom(index, false) },
					onRestart = { if (index >= 0) playFrom(index, true) },
					onExternal = { if (index >= 0) playExternal(index) },
					onInfo = { menu.infoEpisode = episode },
					modifier = when {
						episode.id.toString() == reopenEpisodeId -> Modifier.focusRequester(reopenEpisodeFocusRequester)
						// KFIN: on a fresh open the first episode takes the initial focus
						reopenEpisodeId == null && episode.id == episodes.firstOrNull()?.id ->
							Modifier.focusRequester(playFocusRequester)
						else -> Modifier
					},
				)
			}
		}
	}
}

@Composable
private fun SeriesMetaRow(series: BaseItemDto) {
	Row(verticalAlignment = Alignment.CenterVertically) {
		series.communityRating?.let {
			Text(text = "★ %.1f".format(it), color = Color(0xFFFBBF24), fontSize = 11.sp, fontWeight = FontWeight.Bold)
			Spacer(Modifier.width(8.dp))
		}
		series.productionYear?.let {
			Text(text = it.toString(), color = HomeTokens.textSecondary, fontSize = 11.sp)
			Spacer(Modifier.width(8.dp))
		}
		when (series.status?.uppercase()) {
			"CONTINUING" -> {
				Box(
					modifier = Modifier
						.clip(RoundedCornerShape(6.dp))
						.background(Color(0xFF12351F))
						.padding(horizontal = 6.dp, vertical = 2.dp),
				) {
					Text(text = "ПРОДОЛЖАЕТСЯ", color = Color(0xFF4ADE80), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
				}
				Spacer(Modifier.width(6.dp))
			}
			"ENDED" -> {
				Box(
					modifier = Modifier
						.clip(RoundedCornerShape(6.dp))
						.background(ObsidianTheme.chipBackground)
						.padding(horizontal = 6.dp, vertical = 2.dp),
				) {
					Text(text = "ЗАВЕРШЁН", color = HomeTokens.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
				}
				Spacer(Modifier.width(6.dp))
			}
			else -> {}
		}
		series.officialRating?.let {
			Badge(it)
		}
	}
}

@Composable
private fun SeasonRow(
	seasons: List<BaseItemDto>,
	selectedSeasonId: UUID?,
	episodeCount: Int,
	onSelect: (UUID) -> Unit,
) {
	val selected = seasons.firstOrNull { it.id == selectedSeasonId }
	Row(verticalAlignment = Alignment.CenterVertically) {
		Text(
			text = "Сезон ${selected?.indexNumber ?: ""}".trim(),
			color = HomeTokens.text,
			fontSize = 13.sp,
			fontWeight = FontWeight.Bold,
		)
		if (episodeCount > 0) {
			Spacer(Modifier.width(8.dp))
			Box(
				modifier = Modifier
					.clip(RoundedCornerShape(10.dp))
					.background(ObsidianTheme.chipBackground)
					.padding(horizontal = 7.dp, vertical = 2.dp),
			) {
				Text(text = episodeCount.toString(), color = HomeTokens.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
			}
		}
		Spacer(Modifier.width(12.dp))
		seasons.forEach { season ->
			val isSelected = season.id == selectedSeasonId
			var focused by remember { mutableStateOf(false) }
			val focusProgress = rememberKfinFocusProgress(focused)
	val glowAlpha = rememberKfinGlowAlpha(focused) * focusProgress
			Box(
				modifier = Modifier
					.padding(end = 6.dp)
					.accentGlowOutside(if (focused) HomeTokens.accent else null, glowAlpha * 0.8f, 8.dp)
					.clip(RoundedCornerShape(8.dp))
					.background(ObsidianTheme.tileBackground)
					.border(2.dp, if (focused) HomeTokens.accent.copy(alpha = 0.8f) else Color.Transparent, RoundedCornerShape(8.dp))
					.onFocusChanged { focused = it.hasFocus }
					.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
						onSelect(season.id)
					}
					.padding(horizontal = 8.dp, vertical = 4.dp),
			) {
				Text(
					text = "С${season.indexNumber ?: "?"}",
					color = if (isSelected) Color.White else HomeTokens.textSecondary,
					fontSize = 11.sp,
					fontWeight = FontWeight.Bold,
				)
			}
		}
	}
}

@Composable
private fun EpisodeRow(
	episode: BaseItemDto,
	expanded: Boolean,
	refocus: Boolean,
	onClick: () -> Unit,
	onCollapse: () -> Unit,
	onFocused: () -> Unit,
	onActionFocus: () -> Unit,
	onScrimClick: () -> Unit,
	onRefocusHandled: () -> Unit,
	onResume: () -> Unit,
	onRestart: () -> Unit,
	onExternal: () -> Unit,
	onInfo: () -> Unit,
	modifier: Modifier = Modifier,
) {
	var focused by remember { mutableStateOf(false) }
	val focusProgress = rememberKfinFocusProgress(focused)
	val shape = RoundedCornerShape(10.dp)
	val breath = remember { androidx.compose.runtime.mutableFloatStateOf(1f) }
	LaunchedEffect(focused) {
		if (focused) {
			val periodNs = 3_600_000_000f
			while (true) {
				androidx.compose.runtime.withFrameNanos { now ->
					val phase = (now % periodNs.toLong()) / periodNs
					breath.floatValue = 0.78f + 0.22f * kotlin.math.sin(phase * 2f * Math.PI.toFloat()).toFloat()
				}
				kotlinx.coroutines.delay(33)
			}
		} else {
			breath.floatValue = 1f
		}
	}
	val runtimeMin = (episode.runTimeTicks ?: 0L) / 600_000_000L
	val progress = episode.userData?.let { ud ->
		val total = episode.runTimeTicks
		if (total != null && total > 0) (ud.playbackPositionTicks.toFloat() / total).coerceIn(0f, 1f) else 0f
	} ?: 0f
	val isPlayedInitial = episode.userData?.played ?: false
	var isPlayed by remember(episode.id) { mutableStateOf(isPlayedInitial) }
	val mutationRepository = koinInject<ItemMutationRepository>()
	val actionFocusRequester = remember { FocusRequester() }
	val tileFocusRequester = remember { FocusRequester() }
	val focusScope = rememberCoroutineScope()
	val crossfade by animateFloatAsState(if (expanded) 1f else 0f, tween(225), label = "episodeActionsCrossfade")

	// KFIN: expanding a tile moves the focus onto its first action button
	LaunchedEffect(expanded) {
		if (expanded) {
			kotlinx.coroutines.delay(80)
			try { actionFocusRequester.requestFocus() } catch (_: Exception) {}
			onActionFocus()
		}
	}
	// KFIN: closing via Back / scrim click - grab the focus back onto the tile
	// FIRST, then let the caller remove the buttons (no focus flash in between)
	LaunchedEffect(refocus) {
		if (refocus) {
			try { tileFocusRequester.requestFocus() } catch (_: Exception) {}
			onRefocusHandled()
		}
	}

	Box(
		modifier = modifier
			.fillMaxWidth()
			.accentGlowOutside(if (focused) HomeTokens.accent else null, breath.floatValue * 0.441f * focusProgress, 10.dp)
			.clip(shape)
			.background(ObsidianTheme.tileBackground)
			// KFIN: all episode tiles look the same; only the focused one gets
			// the accent frame
			.border(
				width = 2.dp,
				color = if (focused) HomeTokens.accent.copy(alpha = 0.8f) else Color.Transparent,
				shape = shape,
			)
			.onFocusChanged {
				focused = it.hasFocus
				if (it.hasFocus) onFocused()
				// KFIN: submenu logic - the tile closes when the focus really
				// leaves it; the check is delayed because expanding swaps the
				// focused click layer for the buttons (a transient focus loss)
				if (!it.hasFocus && expanded) {
					focusScope.launch {
						kotlinx.coroutines.delay(150)
						if (!focused) onCollapse()
					}
				}
			},
	) {
		Column(modifier = Modifier.graphicsLayer { alpha = 1f - crossfade }) {
			Row(
				verticalAlignment = Alignment.CenterVertically,
				modifier = Modifier
					.fillMaxWidth()
					.padding(horizontal = 10.dp, vertical = 6.dp),
			) {
				Column(modifier = Modifier.weight(1f)) {
					Row(verticalAlignment = Alignment.CenterVertically) {
						episode.indexNumber?.let {
							Text(
								text = "E%02d".format(it),
								color = HomeTokens.accent,
								fontSize = 11.sp,
								fontWeight = FontWeight.ExtraBold,
							)
							Spacer(Modifier.width(7.dp))
						}
						Text(
							text = episode.name.orEmpty(),
							color = HomeTokens.text,
							fontSize = 12.sp,
							fontWeight = FontWeight.Bold,
							maxLines = 1,
							overflow = TextOverflow.Ellipsis,
							modifier = Modifier.weight(1f, fill = false),
						)
					}
					Spacer(Modifier.height(2.dp))
					// KFIN: the overview line is always reserved so every tile
					// keeps the same height, with or without a description
					Text(
						text = episode.overview.orEmpty(),
						color = HomeTokens.textSecondary,
						fontSize = 10.sp,
						maxLines = 1,
						overflow = TextOverflow.Ellipsis,
					)
				}
				Spacer(Modifier.width(10.dp))
				when {
					isPlayed -> Text(text = "✓", color = Color(0xFF4ADE80), fontSize = 13.sp, fontWeight = FontWeight.Bold)
					progress > 0f -> Text(
						text = "${(progress * 100).toInt()}%",
						color = HomeTokens.accent,
						fontSize = 11.sp,
						fontWeight = FontWeight.Bold,
					)
				}
				Spacer(Modifier.width(8.dp))
				// KFIN: runtime with the resolution badge under it
				Column(horizontalAlignment = Alignment.End) {
					Text(
						text = if (runtimeMin > 0) "$runtimeMin мин" else "",
						color = HomeTokens.textSecondary,
						fontSize = 10.sp,
					)
					resolutionLabel(episode)?.let { res ->
						Spacer(Modifier.height(2.dp))
						Badge(res)
					}
				}
			}
			// KFIN: unfinished episodes get the grid-style progress bar at the
			// row bottom, thick enough to stay visible under the focus frame
			if (!isPlayed && progress > 0f) {
				Box(
					modifier = Modifier
						.fillMaxWidth()
						.height(6.dp)
						.background(Color(0x66000000))
				) {
					Box(
						modifier = Modifier
							.fillMaxWidth(progress)
							.height(6.dp)
							.background(HomeTokens.accent)
					)
				}
			}
		}
		// KFIN: the click layer stays in the composition even when expanded -
		// removing it made the focus jump to the favorite button for a moment
		Box(
			modifier = Modifier
				.matchParentSize()
				.focusRequester(tileFocusRequester)
				.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
		)
		if (expanded) {
			// KFIN: expanded tile - darkened scrim with the action buttons on
			// top; clicking the scrim collapses the submenu
			Row(
				verticalAlignment = Alignment.CenterVertically,
				horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
				modifier = Modifier
					.matchParentSize()
					.graphicsLayer { alpha = crossfade }
					.background(Color(0xE6000000))
					.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onScrimClick)
					.padding(horizontal = 10.dp),
			) {
				if (progress > 0f) {
					EpisodeActionPill(
						text = "Продолжить",
						focusRequester = actionFocusRequester,
						onClick = onResume,
					)
				}
				EpisodeActionPill(
					text = if (progress > 0f) "Заново" else stringResource(R.string.lbl_play),
					focusRequester = if (progress > 0f) null else actionFocusRequester,
					onClick = onRestart,
				)
				EpisodeActionPill(
					text = stringResource(R.string.lbl_external_player),
					focusRequester = null,
					onClick = onExternal,
				)
				// KFIN: the watched check moved here from above the list
				EpisodeActionCircle(
					active = isPlayed,
				) {
					val newValue = !isPlayed
					isPlayed = newValue
					focusScope.launch(Dispatchers.IO) {
						try {
							mutationRepository.setPlayed(episode.id, newValue)
						} catch (e: Exception) {
							Timber.e(e, "KFIN episode tile: setPlayed failed")
						}
					}
				}
				// KFIN: "i" opens the episode description in an overlay capsule
				EpisodeActionInfoCircle(onClick = onInfo)
			}
		}
	}
}

@Composable
private fun EpisodeActionCircle(
	active: Boolean,
	onClick: () -> Unit,
) {
	var focused by remember { mutableStateOf(false) }
	val focusProgress = rememberKfinFocusProgress(focused)
	val glowAlpha = rememberKfinGlowAlpha(focused) * focusProgress
	Box(
		modifier = Modifier
			.size(28.dp)
			.accentGlowOutside(if (focused) HomeTokens.accent else null, glowAlpha * 0.8f, 14.dp)
			.clip(CircleShape)
			.background(if (active) HomeTokens.accent else ObsidianTheme.chipBackground)
			.border(2.dp, if (focused) HomeTokens.accent.copy(alpha = 0.8f) else Color(0x26FFFFFF), CircleShape)
			.onFocusChanged { focused = it.hasFocus }
			.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
		contentAlignment = Alignment.Center,
	) {
		Icon(
			imageVector = ImageVector.vectorResource(R.drawable.ic_check),
			contentDescription = "played",
			tint = Color.White,
			modifier = Modifier.size(12.dp),
		)
	}
}

@Composable
private fun EpisodeActionInfoCircle(
	onClick: () -> Unit,
) {
	var focused by remember { mutableStateOf(false) }
	val focusProgress = rememberKfinFocusProgress(focused)
	val glowAlpha = rememberKfinGlowAlpha(focused) * focusProgress
	Box(
		modifier = Modifier
			.size(28.dp)
			.accentGlowOutside(if (focused) HomeTokens.accent else null, glowAlpha * 0.8f, 14.dp)
			.clip(CircleShape)
			.background(ObsidianTheme.chipBackground)
			.border(2.dp, if (focused) HomeTokens.accent.copy(alpha = 0.8f) else Color(0x26FFFFFF), CircleShape)
			.onFocusChanged { focused = it.hasFocus }
			.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
		contentAlignment = Alignment.Center,
	) {
		Text(
			text = "i",
			color = Color.White,
			fontSize = 13.sp,
			fontWeight = FontWeight.Bold,
		)
	}
}

@Composable
private fun EpisodeActionPill(
	text: String,
	focusRequester: FocusRequester?,
	onClick: () -> Unit,
) {
	var focused by remember { mutableStateOf(false) }
	val shape = RoundedCornerShape(16.dp)
	Box(
		modifier = Modifier
			.height(28.dp)
			.clip(shape)
			.background(ObsidianTheme.chipBackground)
			.border(2.dp, if (focused) HomeTokens.accent.copy(alpha = 0.8f) else Color(0x26FFFFFF), shape)
			.onFocusChanged { focused = it.hasFocus }
			.then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
			.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
			.padding(horizontal = 12.dp),
		contentAlignment = Alignment.Center,
	) {
		Text(
			text = text.uppercase(),
			color = Color.White,
			fontSize = 10.sp,
			fontWeight = FontWeight.Bold,
			maxLines = 1,
		)
	}
}

/**
 * KFIN: episode description capsule shown over the dialog (episode tile "i"
 * button). Styled like the episode tile; its own focusable popup so Back and
 * D-pad stay inside and Back closes only the capsule.
 */
@Composable
private fun EpisodeInfoCapsule(
	episode: BaseItemDto,
	onClose: () -> Unit,
) {
	var visible by remember(episode.id) { mutableStateOf(false) }
	var closing by remember(episode.id) { mutableStateOf(false) }
	val cardAlpha by animateFloatAsState(if (visible && !closing) 1f else 0f, tween(220, delayMillis = if (closing) 110 else 0), label = "infoCardFade")
	val backdropAlpha by animateFloatAsState(if (visible && !closing) 0.6f else 0f, tween(220, delayMillis = if (closing) 0 else 110), label = "infoBackdropFade")
	LaunchedEffect(episode.id) { visible = true }
	LaunchedEffect(closing) {
		if (closing) {
			kotlinx.coroutines.delay(330)
			onClose()
		}
	}
	Popup(
		properties = PopupProperties(focusable = true),
		onDismissRequest = { closing = true },
	) {
		Box(
			modifier = Modifier
				.fillMaxSize()
				.background(Color.Black.copy(alpha = backdropAlpha))
				.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = { closing = true }),
			contentAlignment = Alignment.Center,
		) {
			Column(
				modifier = Modifier
					.width(560.dp)
					.graphicsLayer { alpha = cardAlpha }
					.clip(RoundedCornerShape(10.dp))
					.background(ObsidianTheme.tileBackground)
					.border(2.dp, HomeTokens.accent, RoundedCornerShape(10.dp))
					.padding(horizontal = 16.dp, vertical = 12.dp),
			) {
				Row(verticalAlignment = Alignment.CenterVertically) {
					episode.indexNumber?.let {
						Text(
							text = "E%02d".format(it),
							color = HomeTokens.accent,
							fontSize = 14.sp,
							fontWeight = FontWeight.ExtraBold,
						)
						Spacer(Modifier.width(8.dp))
					}
					Text(
						text = episode.name.orEmpty(),
						color = HomeTokens.text,
						fontSize = 15.sp,
						fontWeight = FontWeight.Bold,
						maxLines = 2,
						overflow = TextOverflow.Ellipsis,
						modifier = Modifier.weight(1f, fill = false),
					)
				}
				Spacer(Modifier.height(6.dp))
				val overview = episode.overview
				Text(
					text = if (overview.isNullOrEmpty()) "Описание отсутствует" else overview,
					color = if (overview.isNullOrEmpty()) HomeTokens.textSecondary else Color(0xFFD7DCE4),
					fontSize = 11.sp,
					lineHeight = 16.sp,
					maxLines = 10,
					overflow = TextOverflow.Ellipsis,
				)
				val runtimeMin = (episode.runTimeTicks ?: 0L) / 600_000_000L
				if (runtimeMin > 0 && episode.type != BaseItemKind.SERIES) {
					Spacer(Modifier.height(6.dp))
					Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
						Text(text = "$runtimeMin мин", color = HomeTokens.textSecondary, fontSize = 10.sp)
					}
				}
			}
		}
	}
}

// ---------------------------------------------------------------------------
// KFIN: collection variant of the modal - the list of movies in the set
// ---------------------------------------------------------------------------

@Composable
private fun CollectionColumn(
	collection: BaseItemDto,
	playFocusRequester: FocusRequester,
	onOpenItem: (UUID) -> Unit,
	menu: KfinEpisodeMenuState,
	onImages: () -> Unit,
	modifier: Modifier = Modifier,
) {
	val api = koinInject<ApiClient>()
	val mutationRepository = koinInject<ItemMutationRepository>()
	val scope = rememberCoroutineScope()

	var movies by remember { mutableStateOf<List<BaseItemDto>>(emptyList()) }
	// KFIN: consumed when the card reopens after a movie - the focus returns
	// to the exact row the movie was opened from
	val refocusMovieId = remember { LibraryFocusMemory.collectionLastMovieId.also { LibraryFocusMemory.collectionLastMovieId = null } }
	val refocusMovieRequester = remember { FocusRequester() }
	LaunchedEffect(collection.id) {
		try {
			movies = withContext(Dispatchers.IO) {
				api.itemsApi.getItems(
					GetItemsRequest(
						parentId = collection.id,
						includeItemTypes = setOf(BaseItemKind.MOVIE),
						sortBy = setOf(ItemSortBy.PREMIERE_DATE),
						sortOrder = setOf(SortOrder.ASCENDING),
						limit = 200,
					)
				).content.items.orEmpty()
			}
		} catch (e: Exception) {
			Timber.e(e, "KFIN collection dialog: failed to load movies")
		}
	}
	// KFIN: initial focus - the first movie, or the row the user came back from
	LaunchedEffect(movies) {
		if (movies.isEmpty()) return@LaunchedEffect
		kotlinx.coroutines.delay(100)
		try {
			if (movies.any { it.id.toString() == refocusMovieId }) refocusMovieRequester.requestFocus()
			else playFocusRequester.requestFocus()
		} catch (_: Exception) {}
	}

	var favorite by remember(collection.id) { mutableStateOf(collection.userData?.isFavorite ?: false) }

	Column(modifier = modifier) {
		MovieHeader(movie = collection)
		Spacer(Modifier.height(6.dp))
		collection.childCount?.let {
			Text(
				text = "$it фильмов",
				color = HomeTokens.textSecondary,
				fontSize = 11.sp,
			)
		}
		val overview = collection.overview
		if (!overview.isNullOrEmpty()) {
			Spacer(Modifier.height(6.dp))
			Text(
				text = overview,
				color = Color(0xFFD7DCE4),
				fontSize = 11.sp,
				lineHeight = 15.sp,
				maxLines = 2,
				overflow = TextOverflow.Ellipsis,
			)
		}
		Spacer(Modifier.height(10.dp))
		Row(
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(10.dp),
		) {
			ActionCircle(
				icon = R.drawable.ic_heart,
				active = favorite,
				contentDescription = "favorite",
			) {
				val newValue = !favorite
				favorite = newValue
				scope.launch(Dispatchers.IO) {
					try {
						mutationRepository.setFavorite(collection.id, newValue)
					} catch (e: Exception) {
						Timber.e(e, "KFIN collection dialog: setFavorite failed")
					}
				}
			}
			// KFIN: "i" opens the collection description in the overlay capsule
			var infoFocused by remember { mutableStateOf(false) }
			val infoFocusProgress = rememberKfinFocusProgress(infoFocused)
			val infoGlowAlpha = rememberKfinGlowAlpha(infoFocused) * infoFocusProgress
			Box(
				modifier = Modifier
					.size(38.dp)
					.accentGlowOutside(if (infoFocused) HomeTokens.accent else null, infoGlowAlpha * 0.8f, 19.dp)
					.clip(CircleShape)
					.background(ObsidianTheme.chipBackground)
					.border(2.dp, if (infoFocused) HomeTokens.accent.copy(alpha = 0.8f) else Color(0x26FFFFFF), CircleShape)
					.onFocusChanged { infoFocused = it.hasFocus }
					.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
						menu.infoEpisode = collection
					},
				contentAlignment = Alignment.Center,
			) {
				Text(text = "i", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
			}
			ActionCircle(icon = R.drawable.ic_image, active = false, contentDescription = "Изображения", onClick = onImages)
		}
		Spacer(Modifier.height(10.dp))
		LazyColumn(
			verticalArrangement = Arrangement.spacedBy(6.dp),
			contentPadding = PaddingValues(vertical = 16.dp),
			modifier = Modifier
				.fillMaxWidth()
				.weight(1f),
		) {
			columnItems(movies, key = { it.id }) { movieItem ->
				CollectionMovieRow(
					movie = movieItem,
					onClick = {
						LibraryFocusMemory.collectionLastMovieId = movieItem.id.toString()
						onOpenItem(movieItem.id)
					},
					modifier = when {
						movieItem.id.toString() == refocusMovieId -> Modifier.focusRequester(refocusMovieRequester)
						refocusMovieId == null && movieItem.id == movies.firstOrNull()?.id ->
							Modifier.focusRequester(playFocusRequester)
						else -> Modifier
					},
				)
			}
		}
	}
}

@Composable
private fun CollectionMovieRow(
	movie: BaseItemDto,
	onClick: () -> Unit,
	modifier: Modifier = Modifier,
) {
	var focused by remember { mutableStateOf(false) }
	val shape = RoundedCornerShape(10.dp)
	val focusProgress = rememberKfinFocusProgress(focused)
	val glowAlpha = rememberKfinGlowAlpha(focused) * focusProgress
	val runtimeMin = (movie.runTimeTicks ?: 0L) / 600_000_000L
	val progress = movie.userData?.let { ud ->
		val total = movie.runTimeTicks
		if (total != null && total > 0) (ud.playbackPositionTicks.toFloat() / total).coerceIn(0f, 1f) else 0f
	} ?: 0f
	val isPlayed = movie.userData?.played ?: false

	Column(
		modifier = modifier
			.fillMaxWidth()
			.accentGlowOutside(if (focused) HomeTokens.accent else null, glowAlpha * 0.8f, 10.dp)
			.clip(shape)
			.background(ObsidianTheme.tileBackground)
			.border(
				width = 2.dp,
				color = if (focused) HomeTokens.accent.copy(alpha = 0.8f) else Color.Transparent,
				shape = shape,
			)
			.onFocusChanged { focused = it.hasFocus }
			.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
	) {
		Row(
			verticalAlignment = Alignment.CenterVertically,
			modifier = Modifier
				.fillMaxWidth()
				.padding(horizontal = 10.dp, vertical = 6.dp),
		) {
			Column(modifier = Modifier.weight(1f)) {
				Text(
					text = movie.name.orEmpty(),
					color = HomeTokens.text,
					fontSize = 12.sp,
					fontWeight = FontWeight.Bold,
					maxLines = 1,
					overflow = TextOverflow.Ellipsis,
				)
				Spacer(Modifier.height(2.dp))
				// KFIN: the year line is always reserved so every tile keeps the
				// same height
				Text(
					text = movie.productionYear?.toString().orEmpty(),
					color = HomeTokens.textSecondary,
					fontSize = 10.sp,
					maxLines = 1,
				)
			}
			Spacer(Modifier.width(10.dp))
			when {
				isPlayed -> Text(text = "✓", color = Color(0xFF4ADE80), fontSize = 13.sp, fontWeight = FontWeight.Bold)
				progress > 0f -> Text(
					text = "${(progress * 100).toInt()}%",
					color = HomeTokens.accent,
					fontSize = 11.sp,
					fontWeight = FontWeight.Bold,
				)
			}
			if (runtimeMin > 0) {
				Spacer(Modifier.width(8.dp))
				Text(text = "$runtimeMin мин", color = HomeTokens.textSecondary, fontSize = 10.sp)
			}
		}
		if (!isPlayed && progress > 0f) {
			Box(
				modifier = Modifier
					.fillMaxWidth()
					.height(6.dp)
					.background(Color(0x66000000))
			) {
				Box(
					modifier = Modifier
						.fillMaxWidth(progress)
						.height(6.dp)
						.background(HomeTokens.accent)
				)
			}
		}
	}
}

// ---------------------------------------------------------------------------
// KFIN: music album variant of the modal - the track list (like series
// episodes); clicking a track starts audio playback from it
// ---------------------------------------------------------------------------

@Composable
private fun AlbumColumn(
	album: BaseItemDto,
	playFocusRequester: FocusRequester,
	onCloseAll: () -> Unit,
	menu: KfinEpisodeMenuState,
	onImages: () -> Unit,
	modifier: Modifier = Modifier,
) {
	val api = koinInject<ApiClient>()
	val playbackLauncher = koinInject<PlaybackLauncher>()
	val mutationRepository = koinInject<ItemMutationRepository>()
	val context = LocalContext.current
	val scope = rememberCoroutineScope()

	var tracks by remember { mutableStateOf<List<BaseItemDto>>(emptyList()) }
	LaunchedEffect(album.id) {
		try {
			tracks = withContext(Dispatchers.IO) {
				api.itemsApi.getItems(
					GetItemsRequest(
						parentId = album.id,
						includeItemTypes = setOf(BaseItemKind.AUDIO),
						limit = 500,
					)
				).content.items.orEmpty().sortedWith(
					// KFIN: disc number first, then the track number
					compareBy({ it.parentIndexNumber ?: 1 }, { it.indexNumber ?: Int.MAX_VALUE })
				)
			}
		} catch (e: Exception) {
			Timber.e(e, "KFIN album dialog: failed to load tracks")
		}
	}
	LaunchedEffect(tracks) {
		if (tracks.isEmpty()) return@LaunchedEffect
		kotlinx.coroutines.delay(100)
		try { playFocusRequester.requestFocus() } catch (_: Exception) {}
	}

	var favorite by remember(album.id) { mutableStateOf(album.userData?.isFavorite ?: false) }

	Column(modifier = modifier) {
		MovieHeader(movie = album)
		Spacer(Modifier.height(6.dp))
		Row(verticalAlignment = Alignment.CenterVertically) {
			album.albumArtist?.takeIf { it.isNotEmpty() }?.let {
				Text(text = it, color = HomeTokens.textSecondary, fontSize = 11.sp)
				Spacer(Modifier.width(8.dp))
			}
			album.productionYear?.let {
				Text(text = it.toString(), color = HomeTokens.textSecondary, fontSize = 11.sp)
			}
		}
		Spacer(Modifier.height(10.dp))
		Row(
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(10.dp),
		) {
			ActionCircle(
				icon = R.drawable.ic_heart,
				active = favorite,
				contentDescription = "favorite",
			) {
				val newValue = !favorite
				favorite = newValue
				scope.launch(Dispatchers.IO) {
					try {
						mutationRepository.setFavorite(album.id, newValue)
					} catch (e: Exception) {
						Timber.e(e, "KFIN album dialog: setFavorite failed")
					}
				}
			}
			var infoFocused by remember { mutableStateOf(false) }
			val infoFocusProgress = rememberKfinFocusProgress(infoFocused)
			val infoGlowAlpha = rememberKfinGlowAlpha(infoFocused) * infoFocusProgress
			Box(
				modifier = Modifier
					.size(38.dp)
					.accentGlowOutside(if (infoFocused) HomeTokens.accent else null, infoGlowAlpha * 0.8f, 19.dp)
					.clip(CircleShape)
					.background(ObsidianTheme.chipBackground)
					.border(2.dp, if (infoFocused) HomeTokens.accent.copy(alpha = 0.8f) else Color(0x26FFFFFF), CircleShape)
					.onFocusChanged { infoFocused = it.hasFocus }
					.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
						menu.infoEpisode = album
					},
				contentAlignment = Alignment.Center,
			) {
				Text(text = "i", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
			}
			ActionCircle(icon = R.drawable.ic_image, active = false, contentDescription = "Изображения", onClick = onImages)
		}
		Spacer(Modifier.height(10.dp))
		LazyColumn(
			verticalArrangement = Arrangement.spacedBy(6.dp),
			contentPadding = PaddingValues(vertical = 16.dp),
			modifier = Modifier
				.fillMaxWidth()
				.weight(1f),
		) {
			columnItems(tracks, key = { it.id }) { track ->
				val index = tracks.indexOfFirst { it.id == track.id }
				TrackRow(
					track = track,
					onClick = {
						LibraryFocusMemory.reopenDialogStack = listOf(album.id.toString())
						onCloseAll()
						playbackLauncher.launch(
							context = context,
							items = tracks,
							itemsPosition = index.coerceAtLeast(0),
						)
					},
					modifier = if (track.id == tracks.firstOrNull()?.id) {
						Modifier.focusRequester(playFocusRequester)
					} else Modifier,
				)
			}
		}
	}
}

@Composable
private fun TrackRow(
	track: BaseItemDto,
	onClick: () -> Unit,
	modifier: Modifier = Modifier,
) {
	var focused by remember { mutableStateOf(false) }
	val shape = RoundedCornerShape(10.dp)
	val focusProgress = rememberKfinFocusProgress(focused)
	val glowAlpha = rememberKfinGlowAlpha(focused) * focusProgress
	val runtimeMin = (track.runTimeTicks ?: 0L) / 600_000_000L
	val runtimeSec = ((track.runTimeTicks ?: 0L) / 10_000_000L) % 60
	val isPlayed = track.userData?.played ?: false

	Row(
		verticalAlignment = Alignment.CenterVertically,
		modifier = modifier
			.fillMaxWidth()
			.accentGlowOutside(if (focused) HomeTokens.accent else null, glowAlpha * 0.8f, 10.dp)
			.clip(shape)
			.background(ObsidianTheme.tileBackground)
			.border(
				width = 2.dp,
				color = if (focused) HomeTokens.accent.copy(alpha = 0.8f) else Color.Transparent,
				shape = shape,
			)
			.onFocusChanged { focused = it.hasFocus }
			.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
			.padding(horizontal = 10.dp, vertical = 8.dp),
	) {
		track.indexNumber?.let {
			Text(
				text = "%02d".format(it),
				color = HomeTokens.accent,
				fontSize = 11.sp,
				fontWeight = FontWeight.ExtraBold,
			)
			Spacer(Modifier.width(8.dp))
		}
		Text(
			text = track.name.orEmpty(),
			color = HomeTokens.text,
			fontSize = 12.sp,
			fontWeight = FontWeight.Bold,
			maxLines = 1,
			overflow = TextOverflow.Ellipsis,
			modifier = Modifier.weight(1f),
		)
		if (isPlayed) {
			Spacer(Modifier.width(8.dp))
			Text(text = "✓", color = Color(0xFF4ADE80), fontSize = 13.sp, fontWeight = FontWeight.Bold)
		}
		if (runtimeMin > 0 || runtimeSec > 0) {
			Spacer(Modifier.width(8.dp))
			Text(
				text = "%d:%02d".format(runtimeMin, runtimeSec),
				color = HomeTokens.textSecondary,
				fontSize = 10.sp,
			)
		}
	}
}
