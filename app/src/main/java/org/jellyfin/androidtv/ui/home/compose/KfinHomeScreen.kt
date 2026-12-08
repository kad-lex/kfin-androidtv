package org.jellyfin.androidtv.ui.home.compose

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.data.repository.UserViewsRepository
import org.jellyfin.androidtv.ui.base.Icon
import org.jellyfin.androidtv.ui.player.video.playerGlassTexture
import androidx.compose.ui.draw.shadow
import org.jellyfin.androidtv.ui.base.Text
import org.jellyfin.androidtv.ui.composable.AsyncImage
import org.jellyfin.androidtv.ui.itemhandling.ItemLauncher
import org.jellyfin.androidtv.ui.navigation.Destinations
import org.jellyfin.androidtv.ui.navigation.NavigationRepository
import org.jellyfin.androidtv.ui.playback.PlaybackLauncher
import org.jellyfin.androidtv.ui.settings.compat.SettingsViewModel
import org.jellyfin.androidtv.util.apiclient.JellyfinImage
import org.jellyfin.androidtv.util.apiclient.JellyfinImageSource
import org.jellyfin.androidtv.ui.shared.extractAccentColorFromUrl
import org.jellyfin.androidtv.util.apiclient.getUrl
import org.jellyfin.androidtv.util.apiclient.itemBackdropImages
import org.jellyfin.androidtv.util.apiclient.parentBackdropImages
import org.jellyfin.androidtv.util.apiclient.itemImages
import org.jellyfin.androidtv.util.apiclient.parentImages
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.CollectionType
import org.jellyfin.sdk.model.api.ItemFields
import org.jellyfin.sdk.model.api.ItemFilter
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.SortOrder
import org.jellyfin.sdk.model.api.ImageType as SdkImageType
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinActivityViewModel
import timber.log.Timber
import java.util.UUID

// KFIN: design tokens from the home constructor spec - ALL layout/style
// decisions are local and fixed, nothing is taken from server display prefs
// KFIN: all values come from the Obsidian theme (KfinTheme.kt)
object HomeTokens {
	val background = ObsidianTheme.background
	val surface = ObsidianTheme.surface
	val text = ObsidianTheme.text
	val textSecondary = ObsidianTheme.textSecondary
	// KFIN: selection is WHITE; purple stays only as a decorative accent
	val focus = ObsidianTheme.focus
	val accent = ObsidianTheme.accent
	val cardRadius = 12.dp
	val cardGap = 11.dp
	val contentEdge = 28.dp
	val textShadow = Shadow(color = Color(0xD9000000), blurRadius = 10f, offset = androidx.compose.ui.geometry.Offset(0f, 1f))
}

data class HomeTab(
	val id: String,
	val labelRes: Int?,
	val iconRes: Int,
	val view: BaseItemDto?,
)

private data class HomeContinueItem(
	val id: UUID,
	val title: String,
	val subtitle: String,
	val rating: Float?,
	val posterUrl: String?,
	val blurHash: String?,
	val backdropUrl: String?,
	val backdropBlurHash: String?,
	val progress: Float,
	val baseItem: BaseItemDto,
	val isEpisode: Boolean,
	val overview: String,
	val genres: List<String>,
	val positionTicks: Long,
	val runtimeTicks: Long,
)

/**
 * KFIN: fully-Compose home screen (leanback-free): transparent centered-tab
 * header and the continue-watching row; the focused card's backdrop fills
 * the whole screen behind everything.
 */
@Composable
fun KfinHomeScreen() {
	val api = koinInject<ApiClient>()
	val userViewsRepository = koinInject<UserViewsRepository>()
	val navigationRepository = koinInject<NavigationRepository>()
	val itemLauncher = koinInject<ItemLauncher>()
	val playbackLauncher = koinInject<PlaybackLauncher>()
	val settingsViewModel = koinActivityViewModel<SettingsViewModel>()
	val context = LocalContext.current

	val views by userViewsRepository.views.collectAsState(initial = emptyList())
	val tabs = remember(views) { buildHomeTabs(views) }

	var continueItems by remember { mutableStateOf<List<HomeContinueItem>>(emptyList()) }
	var focusedItem by remember { mutableStateOf<HomeContinueItem?>(null) }
	var dialogStack by remember { mutableStateOf<List<UUID>>(emptyList()) }

	fun mapItem(item: BaseItemDto): HomeContinueItem? {
		val isEpisode = item.type == BaseItemKind.EPISODE
		val poster = if (isEpisode) {
			item.parentImages[SdkImageType.PRIMARY]
				?: item.seriesId?.let { sid ->
					item.seriesPrimaryImageTag?.let { tag ->
						JellyfinImage(sid, JellyfinImageSource.SERIES, SdkImageType.PRIMARY, tag, null, null, null)
					}
				}
				?: item.itemImages[SdkImageType.PRIMARY]
		} else {
			item.itemImages[SdkImageType.PRIMARY]
		} ?: return null
		val backdrop = if (isEpisode) item.parentBackdropImages.firstOrNull() else null
			?: item.itemImages[SdkImageType.BACKDROP]
			?: item.itemBackdropImages.firstOrNull()
			?: item.parentImages[SdkImageType.BACKDROP]
			?: item.itemImages[SdkImageType.THUMB]
			?: item.parentImages[SdkImageType.THUMB]
		val title = if (isEpisode) item.seriesName ?: item.name.orEmpty() else item.name.orEmpty()
		val subtitle = if (isEpisode) {
			val s = item.parentIndexNumber
			val e = item.indexNumber
			if (s != null && e != null) "S$s:E$e" else ""
		} else {
			item.productionYear?.toString() ?: ""
		}
		val total = item.runTimeTicks
		val position = item.userData?.playbackPositionTicks ?: 0L
		val progress = if (total != null && total > 0) (position.toFloat() / total).coerceIn(0f, 1f) else 0f
		return HomeContinueItem(
			id = item.id,
			title = title,
			subtitle = subtitle,
			rating = item.communityRating,
			posterUrl = poster.getUrl(api, maxWidth = 320),
			blurHash = poster.blurHash,
			backdropUrl = backdrop?.getUrl(api, maxWidth = 1920),
			backdropBlurHash = backdrop?.blurHash,
			progress = progress,
			isEpisode = isEpisode,
			overview = item.overview.orEmpty(),
			genres = item.genres.orEmpty(),
			positionTicks = position,
			runtimeTicks = total ?: 0L,
			baseItem = item,
		)
	}

	// KFIN: the only content row - continue watching, 2:3 posters; retried a
	// few times so a flaky connection right after login doesn't leave it empty
	LaunchedEffect(Unit) {
		repeat(3) { attempt ->
			if (continueItems.isNotEmpty()) return@repeat
			try {
				val response = withContext(Dispatchers.IO) { api.itemsApi.getItems(
					GetItemsRequest(
						includeItemTypes = setOf(BaseItemKind.MOVIE, BaseItemKind.EPISODE),
						filters = setOf(ItemFilter.IS_RESUMABLE),
						sortBy = setOf(ItemSortBy.DATE_PLAYED),
						sortOrder = setOf(SortOrder.DESCENDING),
						limit = 20,
						recursive = true,
						enableImageTypes = setOf(SdkImageType.PRIMARY, SdkImageType.BACKDROP, SdkImageType.THUMB),
						fields = setOf(ItemFields.OVERVIEW),
						enableTotalRecordCount = false,
					)
				) }
				continueItems = response.content.items.orEmpty().mapNotNull(::mapItem)
				if (continueItems.size < 8) {
					val latest = withContext(Dispatchers.IO) {
						api.itemsApi.getItems(
							GetItemsRequest(
								includeItemTypes = setOf(BaseItemKind.MOVIE),
								sortBy = setOf(ItemSortBy.DATE_CREATED),
								sortOrder = setOf(SortOrder.DESCENDING),
								limit = 16,
								recursive = true,
								enableImageTypes = setOf(SdkImageType.PRIMARY, SdkImageType.BACKDROP, SdkImageType.THUMB),
								fields = setOf(ItemFields.OVERVIEW),
								enableTotalRecordCount = false,
							)
						)
					}
					val existingIds = continueItems.mapTo(HashSet()) { it.id }
					continueItems = continueItems + latest.content.items.orEmpty()
						.filter { it.id !in existingIds }
						.mapNotNull(::mapItem)
						.take(8 - continueItems.size)
				}
			} catch (e: Exception) {
				Timber.e(e, "KFIN home: failed to load continue watching (attempt $attempt)")
				delay(2000)
			}
		}
	}

	// KFIN: focus enters the row through the restorer - it lands on the last
	// focused card (or the first one initially), even after lazy recycling
	val rowFocusRequester = remember { FocusRequester() }
	LaunchedEffect(continueItems) {
		if (continueItems.isNotEmpty()) {
			try {
				rowFocusRequester.requestFocus()
			} catch (_: Exception) {
			}
		}
	}

	Box(
		modifier = Modifier
			.fillMaxSize()
			.background(HomeTokens.background)
	) {
		// KFIN: the focused card's backdrop fills the whole screen, crossfading
		Crossfade(targetState = focusedItem?.backdropUrl, animationSpec = tween(400), label = "homeBackdrop") { url ->
			if (url != null) {
				AsyncImage(
					url = url,
					blurHash = focusedItem?.backdropBlurHash,
					aspectRatio = 16f / 9f,
					scaleType = android.widget.ImageView.ScaleType.CENTER_CROP,
					modifier = Modifier.fillMaxSize(),
				)
			} else {
				// KFIN: generated placeholder when the item has no backdrop
				Image(
					painter = painterResource(R.drawable.kfin_backdrop_placeholder),
					contentDescription = null,
					contentScale = ContentScale.Crop,
					modifier = Modifier.fillMaxSize(),
				)
			}
		}
		// scrim so the header and row stay readable over any backdrop
		Box(
			modifier = Modifier
				.fillMaxSize()
				.background(
					Brush.verticalGradient(
						0f to Color(0x99000000),
						0.35f to Color(0x59000000),
						// KFIN: strong black fade at the bottom so the card
						// captions stay readable over any backdrop
						0.6f to Color(0xA6000000),
						1f to Color(0xF2000000),
					)
				)
		)

		Column(modifier = Modifier.fillMaxSize()) {
			Spacer(Modifier.weight(1f))
			// KFIN: focused card info - caps title, meta, overview, progress
			Crossfade(targetState = focusedItem, animationSpec = tween(250), label = "homeInfo") { item ->
				if (item != null) {
					HomeFocusedInfo(item = item)
				} else {
					Spacer(Modifier.height(150.dp))
				}
			}
			if (continueItems.isNotEmpty()) {
				HomeContinueRow(
					title = stringResource(R.string.lbl_continue_watching),
					items = continueItems,
					// KFIN: long press opens the Compose media card; episodes open their series
					onDetails = { dialogStack = listOf(it.baseItem.seriesId ?: it.id) },
					// KFIN: a click starts playback right away (resuming from the
					// saved position) - fewer clicks to the content
					onOpen = { item ->
						playbackLauncher.launch(
							context = context,
							items = listOf(item.baseItem),
							position = (item.positionTicks / 10_000L).toInt().takeIf { it > 0 },
						)
					},
					rowFocusRequester = rowFocusRequester,
					onItemFocus = { focusedItem = it },
				)
			}
			Spacer(Modifier.height(24.dp))
		}

		HomeHeader(
			tabs = tabs,
			onTab = { tab ->
				// KFIN: movies/series/collections open the Compose library page,
				// music keeps the legacy browse for now
				val view = tab.view
				if (tab.id == "favorites" && view != null) {
					navigationRepository.navigate(Destinations.kfinLibrary(view))
				} else if (view != null && (view.collectionType == CollectionType.MOVIES || view.collectionType == CollectionType.TVSHOWS || view.collectionType == CollectionType.BOXSETS || view.collectionType == CollectionType.MUSIC)) {
					navigationRepository.navigate(Destinations.kfinLibrary(view))
				} else {
					view?.let { itemLauncher.launchUserView(it) }
				}
			},
			onSearch = { navigationRepository.navigate(Destinations.search()) },
			onSettings = { settingsViewModel.show() },
			onMoveDown = {
				if (continueItems.isNotEmpty()) {
					try { rowFocusRequester.requestFocus() } catch (_: Exception) {}
				}
			},
			modifier = Modifier.align(Alignment.TopCenter),
		)

		KfinMovieDialogHost(
			itemId = dialogStack.lastOrNull(),
			stack = dialogStack,
			onClose = { dialogStack = dialogStack.dropLast(1) },
			onCloseAll = { dialogStack = emptyList() },
			onOpenItem = { dialogStack = dialogStack + it },
		)
	}
}

fun buildHomeTabs(views: Collection<BaseItemDto>): List<HomeTab> {
	val tabs = mutableListOf(
		// KFIN: the home tab is icon-only
		HomeTab("home", null, R.drawable.ic_house, null)
	)
	views.firstOrNull { it.collectionType == CollectionType.MOVIES }?.let {
		tabs.add(HomeTab("movies", R.string.lbl_movies, R.drawable.ic_clapperboard, it))
	}
	views.firstOrNull { it.collectionType == CollectionType.TVSHOWS }?.let {
		tabs.add(HomeTab("series", R.string.lbl_tv_series, R.drawable.ic_tv, it))
	}
	views.firstOrNull { it.collectionType == CollectionType.MUSIC }?.let {
		tabs.add(HomeTab("music", R.string.kfin_home_tab_music, R.drawable.ic_music_note, it))
	}
	views.firstOrNull { it.collectionType == CollectionType.BOXSETS }?.let {
		tabs.add(HomeTab("collections", R.string.lbl_collections, R.drawable.ic_collections, it))
	}
	tabs.add(HomeTab("favorites", R.string.lbl_favorites, R.drawable.ic_heart, BaseItemDto(
		id = UUID.fromString("00000000-0000-0000-0000-000000000001"),
		name = "Избранное",
		type = BaseItemKind.FOLDER,
	)))
	return tabs
}

// KFIN: transparent header - centered tabs, selection is the white strip
// under the FOCUSED item only
@Composable
fun HomeHeader(
	tabs: List<HomeTab>,
	onTab: (HomeTab) -> Unit,
	onSearch: () -> Unit,
	onSettings: () -> Unit,
	onMoveDown: () -> Unit,
	modifier: Modifier = Modifier,
) {
	Box(
		modifier = modifier
			.fillMaxWidth()
			.height(46.dp)
			.padding(horizontal = HomeTokens.contentEdge)
			.onKeyEvent { keyEvent ->
				if (keyEvent.type == androidx.compose.ui.input.key.KeyEventType.KeyDown &&
					keyEvent.key == androidx.compose.ui.input.key.Key.DirectionDown
				) {
					onMoveDown()
					true
				} else false
			},
	) {
		Row(
			modifier = Modifier
				.align(Alignment.Center)
				.focusGroup(),
			horizontalArrangement = Arrangement.spacedBy(4.dp),
			verticalAlignment = Alignment.CenterVertically,
		) {
			tabs.forEach { tab ->
				HomeTabButton(tab = tab, onClick = { onTab(tab) })
			}
		}
		Row(
			modifier = Modifier
				.align(Alignment.CenterEnd)
				.focusGroup(),
			horizontalArrangement = Arrangement.spacedBy(6.dp),
			verticalAlignment = Alignment.CenterVertically,
		) {
			HomeRoundButton(iconRes = R.drawable.ic_search, label = stringResource(R.string.lbl_search), onClick = onSearch)
			val settingsFocusRequester = remember { FocusRequester() }
			DisposableEffect(Unit) {
				org.jellyfin.androidtv.ui.shared.toolbar.CatalogBarFocus.setSettingsFocusAction {
					settingsFocusRequester.requestFocus()
				}
				onDispose { org.jellyfin.androidtv.ui.shared.toolbar.CatalogBarFocus.setSettingsFocusAction(null) }
			}
			// KFIN: the settings dialog anchors itself under this button
			Box(modifier = Modifier.focusRequester(settingsFocusRequester).onGloballyPositioned {
				org.jellyfin.androidtv.ui.shared.toolbar.CatalogBarFocus.settingsButtonBottomY = it.boundsInRoot().bottom
			}) {
				HomeRoundButton(iconRes = R.drawable.ic_settings, label = stringResource(R.string.lbl_settings), onClick = onSettings)
			}
		}
	}
}

@Composable
fun HomeTabButton(
	tab: HomeTab,
	onClick: () -> Unit,
) {
	var focused by remember { mutableStateOf(false) }
	val focusProgress = rememberKfinFocusProgress(focused)
	Box(
		modifier = Modifier
			.onFocusChanged { focused = it.hasFocus }
			.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
			.padding(horizontal = 10.dp, vertical = 6.dp),
	) {
		Column(horizontalAlignment = Alignment.CenterHorizontally) {
			Row(verticalAlignment = Alignment.CenterVertically) {
				Icon(
					imageVector = ImageVector.vectorResource(tab.iconRes),
					contentDescription = null,
					tint = if (focused) HomeTokens.text else HomeTokens.textSecondary,
					modifier = Modifier.size(13.dp),
				)
			}
			Spacer(Modifier.height(5.dp))
		}
		Box(modifier = Modifier.matchParentSize()) {
			Box(
				modifier = Modifier
					.align(Alignment.BottomCenter)
					.fillMaxWidth()
					.height(2.dp)
					.graphicsLayer {
						alpha = focusProgress
						scaleX = 0.92f + 0.08f * focusProgress
						scaleY = 0.92f + 0.08f * focusProgress
					}
					.accentGlowOutside(if (focused) HomeTokens.accent else null, 0.4f * focusProgress, 1.dp, 5.6.dp)
					.clip(RoundedCornerShape(1.dp))
					.background(HomeTokens.accent)
			)
		}
	}
}

@Composable
fun HomeRoundButton(
	iconRes: Int,
	label: String,
	onClick: () -> Unit,
) {
	var focused by remember { mutableStateOf(false) }
	val focusProgress = rememberKfinFocusProgress(focused)
	Box(
		modifier = Modifier
			.onFocusChanged { focused = it.hasFocus }
			.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
			.padding(horizontal = 6.dp),
	) {
		Column(horizontalAlignment = Alignment.CenterHorizontally) {
			Box(
				modifier = Modifier
					.size(24.dp)
					.clip(CircleShape),
				contentAlignment = Alignment.Center,
			) {
				Icon(
					imageVector = ImageVector.vectorResource(iconRes),
					contentDescription = label,
					tint = if (focused) HomeTokens.text else HomeTokens.textSecondary,
					modifier = Modifier.size(14.dp),
				)
			}
			Spacer(Modifier.height(3.dp))
		}
		Box(modifier = Modifier.matchParentSize()) {
			Box(
				modifier = Modifier
					.align(Alignment.BottomCenter)
					.fillMaxWidth()
					.height(2.dp)
					.graphicsLayer {
						alpha = focusProgress
						scaleX = 0.92f + 0.08f * focusProgress
						scaleY = 0.92f + 0.08f * focusProgress
					}
					.accentGlowOutside(if (focused) HomeTokens.accent else null, 0.4f * focusProgress, 1.dp, 5.6.dp)
					.clip(RoundedCornerShape(1.dp))
					.background(HomeTokens.accent)
			)
		}
	}
}

// KFIN: continue watching - 2:3 posters; focus = hover (lift, scale, white
// ring) and publishes the item so the page background follows it
@Composable
private fun HomeContinueRow(
	title: String,
	items: List<HomeContinueItem>,
	onOpen: (HomeContinueItem) -> Unit,
	onDetails: (HomeContinueItem) -> Unit,
	rowFocusRequester: FocusRequester,
	onItemFocus: (HomeContinueItem) -> Unit,
) {
	Column(modifier = Modifier.zIndex(1f)) {
		// KFIN: the heading is a non-breaking space - invisible but keeps the
		// line height so the row geometry does not shift
		Text(
			text = " ",
			color = HomeTokens.text,
			fontSize = 15.sp,
			fontWeight = FontWeight.Bold,
			style = TextStyle(shadow = HomeTokens.textShadow),
			modifier = Modifier.padding(horizontal = HomeTokens.contentEdge),
		)
		Spacer(Modifier.height(8.dp))
		LazyRow(
			horizontalArrangement = Arrangement.spacedBy(HomeTokens.cardGap),
			contentPadding = PaddingValues(horizontal = HomeTokens.contentEdge, vertical = 10.dp),
			modifier = Modifier
				.focusRequester(rowFocusRequester)
				.focusRestorer(rowFocusRequester),
		) {
			items(items, key = { it.id }) { item ->
				HomeContinueCard(
					item = item,
					onClick = { onOpen(item) },
					onLongClick = { onDetails(item) },
					onFocus = { onItemFocus(item) },
				)
			}
		}
	}
}

@Composable
private fun HomeContinueCard(
	item: HomeContinueItem,
	onClick: () -> Unit,
	onLongClick: () -> Unit,
	onFocus: () -> Unit,
	modifier: Modifier = Modifier,
) {
	var focused by remember { mutableStateOf(false) }
	val scale by animateFloatAsState(if (focused) 1.05f else 1f, tween(180), label = "cardScale")
	val lift by animateFloatAsState(if (focused) -4f else 0f, tween(180), label = "cardLift")
	val glowAlpha = rememberKfinFocusProgress(focused)
	// KFIN: breathing glow - a continuous sine wave driven per frame (no
	// tween segments, so no visible transition steps); runs ONLY on the
	// focused card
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

	// KFIN: the glow color comes from the card's own poster
	val context = LocalContext.current
	var accent by remember(item.posterUrl) { mutableStateOf<Color?>(null) }
	LaunchedEffect(item.posterUrl) {
		accent = extractAccentColorFromUrl(context, item.posterUrl)
	}

	Column(
		modifier = modifier
			.width(110.dp)
			.graphicsLayer {
				scaleX = scale
				scaleY = scale
				translationY = lift
			}
			.onFocusChanged {
				focused = it.hasFocus
				if (it.hasFocus) onFocus()
			}
			.combinedClickable(
				interactionSource = remember { MutableInteractionSource() },
				indication = null,
				onClick = onClick,
				onLongClick = onLongClick,
			),
	) {
		Box(
			modifier = Modifier
				.width(110.dp)
				.height(165.dp)
				.accentGlow(accent, glowAlpha * breath.floatValue)
				.shadow(6.dp, RoundedCornerShape(HomeTokens.cardRadius))
				.clip(RoundedCornerShape(HomeTokens.cardRadius))
				.background(HomeTokens.surface)
				.border(
					width = if (focused) 2.dp else 1.dp,
					// KFIN: the ring uses the card's own accent (same as the glow)
					color = if (focused) (accent ?: HomeTokens.focus) else Color(0x1AFFFFFF),
					shape = RoundedCornerShape(HomeTokens.cardRadius),
				),
		) {
			if (item.posterUrl != null) {
				AsyncImage(
					url = item.posterUrl,
					blurHash = item.blurHash,
					aspectRatio = 2f / 3f,
					scaleType = android.widget.ImageView.ScaleType.CENTER_CROP,
					modifier = Modifier
						.fillMaxSize()
						.padding(if (focused) 2.dp else 1.dp)
						.clip(RoundedCornerShape(HomeTokens.cardRadius - 2.dp)),
				)
			}
			Box(modifier = Modifier.matchParentSize().playerGlassTexture())
			// KFIN: rating badges removed
			// KFIN: watch progress - full-width purple bar at the bottom edge
			Box(
				modifier = Modifier
					.align(Alignment.BottomCenter)
					.fillMaxWidth()
					.height(6.dp)
					.background(Color(0x66000000))
			) {
				Box(
					modifier = Modifier
						.fillMaxWidth(item.progress)
						.height(6.dp)
						.background(HomeTokens.accent)
				)
			}
		}
	}
}

// KFIN: soft accent halo drawn OUTSIDE the card bounds - layered rounded
// rects fake the blur so it works on every Android version (no BlurMaskFilter)
fun Modifier.accentGlow(color: Color?, alpha: Float): Modifier = this.drawBehind {
	if (color == null || alpha <= 0f) return@drawBehind
	val maxSpread = 14.dp.toPx()
	val corner = HomeTokens.cardRadius.toPx()
	val layers = 8
	for (i in layers downTo 1) {
		val spread = maxSpread * i / layers
		val layerAlpha = 0.14f * alpha * (1f - (i - 1f) / layers)
		drawRoundRect(
			color = color,
			alpha = layerAlpha,
			topLeft = Offset(-spread, -spread),
			size = Size(size.width + spread * 2, size.height + spread * 2),
			cornerRadius = CornerRadius(corner + spread),
		)
	}
}

@Composable
fun rememberKfinFocusProgress(active: Boolean): Float = androidx.compose.animation.core.animateFloatAsState(
	targetValue = if (active) 1f else 0f,
	animationSpec = androidx.compose.animation.core.tween(
		280,
		easing = androidx.compose.animation.core.CubicBezierEasing(0.22f, 1f, 0.36f, 1f),
	),
	label = "kfinFocusCrossfade",
).value

@Composable
fun rememberKfinGlowAlpha(active: Boolean): Float {
	val breath = remember { androidx.compose.runtime.mutableFloatStateOf(1f) }
	LaunchedEffect(active) {
		if (active) {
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
	return breath.floatValue
}

fun Modifier.accentGlowOutside(color: Color?, alpha: Float, cornerRadius: androidx.compose.ui.unit.Dp, maxSpread: androidx.compose.ui.unit.Dp = 14.dp): Modifier = this.drawBehind {
	if (color == null || alpha <= 0f) return@drawBehind
	val canvas = drawContext.canvas.nativeCanvas
	val clipPath = android.graphics.Path().apply {
		addRoundRect(
			0f, 0f, size.width, size.height,
			cornerRadius.toPx(), cornerRadius.toPx(),
			android.graphics.Path.Direction.CW,
		)
	}
	val checkpoint = canvas.save()
	canvas.clipOutPath(clipPath)
	val maxSpread = maxSpread.toPx()
	val corner = cornerRadius.toPx()
	val layers = 8
	for (i in layers downTo 1) {
		val spread = maxSpread * i / layers
		val layerAlpha = 0.14f * alpha * (1f - (i - 1f) / layers)
		drawRoundRect(
			color = color,
			alpha = layerAlpha,
			topLeft = Offset(-spread, -spread),
			size = Size(size.width + spread * 2, size.height + spread * 2),
			cornerRadius = CornerRadius(corner + spread),
		)
	}
	canvas.restoreToCount(checkpoint)
}

// KFIN: focused card info block above the row (constructor mock): caps
// title, type/year/genres meta, overview, progress line with the remainder
@Composable
private fun HomeFocusedInfo(item: HomeContinueItem) {
	Column(
		modifier = Modifier
			.padding(start = HomeTokens.contentEdge)
			.width(320.dp)
			.height(75.dp)
			.padding(horizontal = 12.dp, vertical = 6.dp),
		verticalArrangement = Arrangement.Bottom,
	) {
		Text(
			text = item.title.uppercase(),
			color = HomeTokens.text,
			fontSize = 15.sp,
			fontWeight = FontWeight.ExtraBold,
			maxLines = 1,
			overflow = TextOverflow.Ellipsis,
			style = TextStyle(shadow = HomeTokens.textShadow),
		)
		Spacer(Modifier.height(4.dp))
		val typeLabel = if (item.isEpisode) item.subtitle else stringResource(R.string.kfin_home_type_movie)
		val metaAccent = listOfNotNull(
			typeLabel.takeIf { it.isNotEmpty() },
			if (item.isEpisode) null else item.subtitle.takeIf { it.isNotEmpty() },
		).joinToString(" • ")
		Row {
			if (metaAccent.isNotEmpty()) {
				Text(
					text = metaAccent,
					color = HomeTokens.accent,
					fontSize = 6.sp,
					fontWeight = FontWeight.SemiBold,
					style = TextStyle(shadow = HomeTokens.textShadow),
				)
			}
			if (item.genres.isNotEmpty()) {
				Text(
					text = (if (metaAccent.isNotEmpty()) " • " else "") + item.genres.take(3).joinToString(" • "),
					color = HomeTokens.textSecondary,
					fontSize = 6.sp,
					maxLines = 1,
					overflow = TextOverflow.Ellipsis,
					style = TextStyle(shadow = HomeTokens.textShadow),
				)
			}
		}
		// KFIN: no overview in the info block
		Spacer(Modifier.height(4.dp))
		if (item.runtimeTicks > 0) {
			val percent = (item.progress * 100).toInt()
			Row(modifier = Modifier.fillMaxWidth()) {
				Text(
					text = stringResource(
						R.string.kfin_home_watched_format,
						percent,
						formatTicksHms(item.positionTicks),
						formatTicksHms(item.runtimeTicks),
					),
					color = HomeTokens.text,
					fontSize = 5.5.sp,
					style = TextStyle(shadow = HomeTokens.textShadow),
				)
				Spacer(Modifier.weight(1f))
				val remainingMin = ((item.runtimeTicks - item.positionTicks).coerceAtLeast(0)) / 600_000_000L
				if (remainingMin > 0) {
					Text(
						text = stringResource(R.string.kfin_home_remaining_format, formatMinutesShort(remainingMin)),
						color = HomeTokens.text,
						fontWeight = FontWeight.SemiBold,
						fontSize = 5.5.sp,
						style = TextStyle(shadow = HomeTokens.textShadow),
					)
				}
			}
			Spacer(Modifier.height(5.dp))
			Box(
				modifier = Modifier
					.fillMaxWidth()
					.height(3.dp)
					.clip(RoundedCornerShape(1.5.dp))
					.background(Color(0x59000000))
			) {
				Box(
					modifier = Modifier
						.fillMaxWidth(item.progress)
						.height(6.dp)
						.accentGlowOutside(
							HomeTokens.accent,
							alpha = 0.2f + item.progress * 0.8f,
							cornerRadius = 3.dp,
							maxSpread = 6.dp,
						)
						.clip(RoundedCornerShape(3.dp))
						.background(HomeTokens.accent)
				)
			}
		}
		Spacer(Modifier.height(10.dp))
	}
}

private fun formatTicksHms(ticks: Long): String {
	val totalSeconds = ticks / 10_000_000L
	val h = totalSeconds / 3600
	val m = (totalSeconds % 3600) / 60
	val sec = totalSeconds % 60
	return "%d:%02d:%02d".format(h, m, sec)
}

private fun formatMinutesShort(totalMinutes: Long): String {
	val h = totalMinutes / 60
	val m = totalMinutes % 60
	return when {
		h > 0 && m > 0 -> "$h ч $m мин"
		h > 0 -> "$h ч"
		else -> "$m мин"
	}
}
