package org.jellyfin.androidtv.ui.home.compose

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.Fragment
import androidx.fragment.compose.content
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.constant.Extras
import androidx.compose.ui.draw.shadow
import org.jellyfin.androidtv.ui.player.video.playerGlassTexture
import org.jellyfin.androidtv.ui.base.Text
import org.jellyfin.androidtv.ui.composable.AsyncImage
import org.jellyfin.androidtv.ui.navigation.Destinations
import org.jellyfin.androidtv.ui.navigation.NavigationRepository
import org.jellyfin.androidtv.util.apiclient.getUrl
import org.jellyfin.androidtv.util.apiclient.itemImages
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.CollectionType
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.SortOrder
import org.jellyfin.sdk.model.api.ImageType as SdkImageType
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import org.koin.compose.koinInject
import timber.log.Timber
import java.util.UUID

// KFIN: survives fragment recreation by the router (in-memory only)
object LibraryFocusMemory {
	var folderId: String? = null
	var itemId: String? = null
	// KFIN: playback was started from a modal card - reopen the dialog STACK
	// on return (grid -> collection -> movie), plus the exact season / episode
	// the playback came from
	var reopenDialogStack: List<String>? = null
	var reopenSeasonId: String? = null
	var reopenEpisodeId: String? = null
	// KFIN: the movie row clicked inside a collection card - refocused when
	// navigating back from that movie to the collection
	var collectionLastMovieId: String? = null
}

private data class LibraryItem(
	val id: UUID,
	val posterUrl: String?,
	val blurHash: String?,
	val rating: Float?,
	val unplayedCount: Int?,
	val played: Boolean,
	val progress: Float,
)

/**
 * KFIN: Compose library page (movies / series): recently added row of 7 big
 * cards on top, a 9-wide poster grid below, placeholder background, the same
 * focus style as home (white ring + lift + accent glow), badges and progress.
 */
@Composable
fun KfinLibraryScreen(folder: BaseItemDto, resumeTick: Int = 0) {
	val api = koinInject<ApiClient>()
	val navigationRepository = koinInject<NavigationRepository>()
	val context = LocalContext.current
	val itemLauncher = koinInject<org.jellyfin.androidtv.ui.itemhandling.ItemLauncher>()
	val settingsViewModel = org.koin.compose.viewmodel.koinActivityViewModel<org.jellyfin.androidtv.ui.settings.compat.SettingsViewModel>()

	val isFavorites = folder.id.toString() == "00000000-0000-0000-0000-000000000001"
	val isSeries = folder.collectionType == CollectionType.TVSHOWS
	// KFIN: collections and music get the plain grid - no "recently added" row
	val isCollections = folder.collectionType == CollectionType.BOXSETS
	val isMusic = folder.collectionType == CollectionType.MUSIC
	val gridOnly = isCollections || isMusic || isFavorites
	val itemKinds = if (isFavorites) setOf(BaseItemKind.MOVIE, BaseItemKind.SERIES, BaseItemKind.MUSIC_ALBUM, BaseItemKind.BOX_SET) else emptySet()
	val itemKind = when {
		isSeries -> BaseItemKind.SERIES
		isCollections -> BaseItemKind.BOX_SET
		isMusic -> BaseItemKind.MUSIC_ALBUM
		else -> BaseItemKind.MOVIE
	}

	var recent by remember { mutableStateOf<List<LibraryItem>>(emptyList()) }
	var gridItems by remember { mutableStateOf<List<LibraryItem>>(emptyList()) }
	var totalCount by remember { mutableIntStateOf(Int.MAX_VALUE) }
	var loadingMore by remember { mutableStateOf(false) }
	// KFIN: the SERVER offset is tracked separately from gridItems.size -
	// items without posters are dropped locally, so the filtered list size
	// lags behind and paging by it re-fetches overlaps and stalls
	var serverOffset by remember { mutableIntStateOf(0) }

	fun BaseItemDto.toLibraryItem(): LibraryItem? {
		val poster = itemImages[SdkImageType.PRIMARY] ?: return null
		val position = userData?.playbackPositionTicks ?: 0L
		val total = runTimeTicks
		return LibraryItem(
			id = id,
			posterUrl = poster.getUrl(api, maxWidth = 320),
			blurHash = poster.blurHash,
			rating = communityRating,
			unplayedCount = if (isSeries) userData?.unplayedItemCount else null,
			played = userData?.played == true,
			progress = if (total != null && total > 0)
				(position.toFloat() / total).coerceIn(0f, 1f) else 0f,
		)
	}

	LaunchedEffect(folder.id) {
		if (gridOnly) return@LaunchedEffect
		try {
			val response = withContext(Dispatchers.IO) { api.itemsApi.getItems(
				GetItemsRequest(
					parentId = folder.id,
					recursive = true,
					includeItemTypes = setOf(itemKind),
					sortBy = setOf(ItemSortBy.DATE_CREATED),
					sortOrder = setOf(SortOrder.DESCENDING),
					// KFIN: over-fetch - BoxSets and already watched titles are
					// dropped below, a bare limit=7 would thin out the row
					limit = 25,
					// KFIN: ungroup collections - without this the server swaps
					// movies for their BoxSets (excludeItemTypes is ignored)
					collapseBoxSetItems = false,
					enableImageTypes = setOf(SdkImageType.PRIMARY),
					enableTotalRecordCount = false,
				)
			) }
			recent = response.content.items.orEmpty()
				// KFIN: belt and braces on top of collapseBoxSetItems - keep only
				// the real kind; collections live on their own page. Watched
				// titles are skipped too - the row is for fresh discoveries
				.filter { it.type == itemKind && it.userData?.played != true }
				.mapNotNull { it.toLibraryItem() }
				.take(7)
		} catch (e: Exception) {
			Timber.e(e, "KFIN library: failed to load recent")
		}
	}

	// KFIN: pixel size of a grid card (93dp x 3/2) - the cache warmup must
	// request exactly this size to share cache entries with the visible cards
	val gridDensity = androidx.compose.ui.platform.LocalDensity.current
	val gridCardWidthPx = with(gridDensity) { 93.dp.roundToPx() }
	val gridCardHeightPx = with(gridDensity) { if (isMusic) 93.dp.roundToPx() else (93.dp * 3 / 2).roundToPx() }

	suspend fun loadGridPage(startIndex: Int) {
		try {
			val response = withContext(Dispatchers.IO) { api.itemsApi.getItems(
				GetItemsRequest(
					parentId = if (isFavorites) null else folder.id,
					recursive = true,
					includeItemTypes = if (isFavorites) itemKinds else setOf(itemKind),
					isFavorite = if (isFavorites) true else null,
					sortBy = if (folder.collectionType == CollectionType.MOVIES) {
						setOf(ItemSortBy.SORT_NAME, ItemSortBy.PREMIERE_DATE)
					} else {
						setOf(ItemSortBy.SORT_NAME)
					},
					sortOrder = setOf(SortOrder.ASCENDING),
					startIndex = startIndex,
					limit = 60,
					// KFIN: ungroup collections - without this the server swaps
					// movies for their BoxSets (excludeItemTypes is ignored);
					// not applied on the collections page itself
					collapseBoxSetItems = if (gridOnly) null else false,
					enableImageTypes = setOf(SdkImageType.PRIMARY),
					enableTotalRecordCount = startIndex == 0,
				)
			) }
			// KFIN: without enableTotalRecordCount the server reports a bogus
			// count (= page size) which killed the pagination after page 2 -
			// only page 1 asks for the count, only page 1 may set it
			if (startIndex == 0) totalCount = response.content.totalRecordCount ?: totalCount
			val rawItems = response.content.items.orEmpty()
			val orderedItems = if (folder.collectionType == CollectionType.MOVIES) {
				rawItems.sortedWith(compareBy(
					{ item: BaseItemDto ->
						(item.sortName ?: item.name.orEmpty())
							.split(Regex("\\s+"))
							.filter { it.isNotBlank() }
							.take(2)
							.joinToString(" ")
							.lowercase()
					},
					{ item: BaseItemDto -> item.premiereDate },
					{ item: BaseItemDto -> item.sortName ?: item.name.orEmpty() },
				))
			} else {
				rawItems
			}
			serverOffset = startIndex + rawItems.size
			// KFIN: BoxSets leak through includeItemTypes=Movie on grouped views -
			// keep only the real kind, collections live on their own page
			val page = orderedItems.mapNotNull { if (isFavorites || it.type == itemKind) it.toLibraryItem() else null }
			// KFIN: warm the image cache for the whole page so rows above and
			// below the screen edge are already loaded while scrolling; the
			// request uses the grid card's exact pixel size - a sizeless warmup
			// decodes at the original size and the cards miss the cache
			val loader = coil3.SingletonImageLoader.get(context)
			page.forEach { libItem ->
				libItem.posterUrl?.let { url ->
					loader.enqueue(
						coil3.request.ImageRequest.Builder(context)
							.data(url)
							.size(gridCardWidthPx, gridCardHeightPx)
							.build()
					)
				}
			}
			// KFIN: dedupe by id - overlapping pages crash LazyVerticalGrid
			// with "key was already used"
			gridItems = if (startIndex == 0) page
			else {
				val existing = gridItems.mapTo(HashSet()) { it.id }
				gridItems + page.filter { it.id !in existing }
			}
		} catch (e: Exception) {
			Timber.e(e, "KFIN library: failed to load grid page $startIndex")
		}
	}

	LaunchedEffect(folder.id) { loadGridPage(0) }

	val gridState = rememberLazyGridState()
	// KFIN: infinite scroll - snapshotFlow actually reacts to scrolling (the
	// old effect only re-ran on size changes, so page 2 never loaded)
	LaunchedEffect(gridState) {
		// KFIN: keyed on size/offset too, so appending a page re-evaluates the
		// trigger - a page of posterless items advances the offset without
		// changing the list and would otherwise stall the pager
		snapshotFlow {
			Triple(
				gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0,
				gridItems.size,
				serverOffset,
			)
		}.collect { (lastVisible, size, offset) ->
			// KFIN: start the next page ~4 rows before the loaded edge (was
			// ~2) - fast scrolls caught up with the old headroom; the page
			// offset comes from the server counter, not the filtered list
			if (!loadingMore && size > 0 && offset < totalCount && lastVisible >= size - 36) {
				loadingMore = true
				loadGridPage(offset)
				loadingMore = false
			}
		}
	}

	val recentRowFocusRequester = remember { FocusRequester() }
	val gridFocusRequester = remember { FocusRequester() }
	// KFIN: collections have no recent row - the first grid card takes the
	// initial focus and the header's "down"
	val firstGridCardFocusRequester = remember { FocusRequester() }
	// KFIN: the clicked card regains focus when coming back from its details;
	// stored in a process-wide holder because the router recreates the fragment
	var lastClickedId by remember {
		mutableStateOf(if (LibraryFocusMemory.folderId == folder.id.toString()) LibraryFocusMemory.itemId else null)
	}
	val restoreFocusRequester = remember { FocusRequester() }
	// KFIN: movies and collections open as a modal card over the library; the
	// stack supports grid -> collection -> movie navigation with Back popping
	// one level at a time
	var dialogStack by remember { mutableStateOf<List<java.util.UUID>>(emptyList()) }

	// KFIN: focus logic runs on every RESUME (the composition often survives
	// navigation, so plain LaunchedEffects never re-fire)
	var restoredForTick by remember { mutableIntStateOf(-1) }
	LaunchedEffect(recent, gridItems, resumeTick) {
		if (resumeTick == 0 || restoredForTick == resumeTick) return@LaunchedEffect
		// KFIN: coming back from the player - reopen the modal card the
		// playback was started from, exactly where it was left
		val reopenStack = LibraryFocusMemory.reopenDialogStack
		if (reopenStack != null) {
			restoredForTick = resumeTick
			LibraryFocusMemory.reopenDialogStack = null
			dialogStack = reopenStack.map { UUID.fromString(it) }
			return@LaunchedEffect
		}
		val id = lastClickedId
		if (id == null) {
			if (recent.isNotEmpty()) {
				restoredForTick = resumeTick
				try { recentRowFocusRequester.requestFocus() } catch (_: Exception) {}
			} else if (gridItems.isNotEmpty()) {
				// KFIN: collections - no recent row, focus the first grid card
				restoredForTick = resumeTick
				try { firstGridCardFocusRequester.requestFocus() } catch (_: Exception) {}
			}
			return@LaunchedEffect
		}
		val inRecent = recent.any { it.id.toString() == id }
		val gridIdx = gridItems.indexOfFirst { it.id.toString() == id }
		if (!inRecent && gridIdx < 0) return@LaunchedEffect
		restoredForTick = resumeTick
		if (!inRecent) {
			gridState.scrollToItem(gridIdx + 2)
		}
		// KFIN: wait out the back-transition, then re-request a few times
		kotlinx.coroutines.delay(400)
		repeat(3) { attempt ->
			val ok = try { restoreFocusRequester.requestFocus() } catch (_: Exception) { false }
			Timber.w("KFIN restore attempt=%d ok=%b gridIdx=%d", attempt, ok, gridIdx)
			kotlinx.coroutines.delay(250)
		}
	}

	Box(
		modifier = Modifier
			.fillMaxSize()
			.background(HomeTokens.background)
	) {
		// KFIN: placeholder background - no per-card art on library pages
		Image(
			painter = painterResource(R.drawable.kfin_backdrop_placeholder),
			contentDescription = null,
			contentScale = ContentScale.Crop,
			modifier = Modifier.fillMaxSize(),
		)
		Box(
			modifier = Modifier
				.fillMaxSize()
				.background(
					Brush.verticalGradient(
						0f to Color(0xB3000000),
						0.4f to Color(0x99000000),
						1f to Color(0xE6000000),
					)
				)
		)

		// KFIN: one scroll container - the recent row is a full-span grid item
		// and scrolls away together with the grid
		LazyVerticalGrid(
			// KFIN: the grid clips at its own bounds (the screen edges), the
			// 28dp content padding only positions the cards - edge cards can
			// zoom and glow into the padding unclipped
			columns = GridCells.Fixed(9),
			state = gridState,
			horizontalArrangement = Arrangement.spacedBy(8.dp),
			verticalArrangement = Arrangement.spacedBy(10.dp),
			contentPadding = PaddingValues(start = HomeTokens.contentEdge, end = HomeTokens.contentEdge, bottom = 8.dp),
			modifier = Modifier
				.fillMaxSize()
				.focusRequester(gridFocusRequester)
				.focusRestorer(gridFocusRequester),
		) {
			// KFIN: the status bar scrolls away with the grid like everything else
			item(span = { GridItemSpan(maxLineSpan) }, key = "header") {
				Box(modifier = Modifier.requiredWidth(960.dp)) {
					HomeHeader(
						tabs = buildHomeTabsFromContext(),
						onTab = { tab ->
							val view = tab.view
							when {
								view == null -> navigationRepository.goBack()
								tab.id == "favorites" -> navigationRepository.navigate(Destinations.kfinLibrary(view), true)
								view.collectionType == CollectionType.MOVIES || view.collectionType == CollectionType.TVSHOWS || view.collectionType == CollectionType.BOXSETS || view.collectionType == CollectionType.MUSIC ->
									navigationRepository.navigate(Destinations.kfinLibrary(view), true)
								else -> itemLauncher.launchUserView(view)
							}
						},
						onSearch = { navigationRepository.navigate(Destinations.search()) },
						onSettings = { settingsViewModel.show() },
						onMoveDown = {
							val restored = try {
								recentRowFocusRequester.requestFocus()
							} catch (_: Exception) { false }
							if (!restored) {
								// KFIN: collections have no recent row - land on
								// the first grid card instead
								try { firstGridCardFocusRequester.requestFocus() } catch (_: Exception) {}
							}
						},
					)
				}
			}
			if (recent.isNotEmpty()) {
				item(span = { GridItemSpan(maxLineSpan) }, key = "recent") {
					// KFIN: the span item starts at x=0 - requiredWidth makes the
					// row truly full-screen (content padding keeps the 28dp inset)
					Column(
						modifier = Modifier
							.requiredWidth(960.dp),
					) {
						// KFIN: blank heading - keeps the line height so the layout stays
						Text(
							text = " ",
							color = HomeTokens.text,
							fontSize = 14.sp,
							fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
							modifier = Modifier.padding(horizontal = HomeTokens.contentEdge),
						)
						Spacer(Modifier.height(8.dp))
						// KFIN: full-bleed row - the 28dp inset lives in the content
						// padding, so edge cards can zoom/glow past it unclipped
						LazyRow(
							horizontalArrangement = Arrangement.spacedBy(HomeTokens.cardGap),
							contentPadding = PaddingValues(horizontal = HomeTokens.contentEdge, vertical = 10.dp),
							// KFIN: all 7 cards fit - the row never scrolls
							userScrollEnabled = false,
							modifier = Modifier
								.focusRequester(recentRowFocusRequester)
								.focusRestorer(recentRowFocusRequester),
						) {
							items(recent, key = { it.id }) { item ->
								LibraryCard(
									item = item,
									// KFIN: 7 cards with slack so the row never
									// needs to scroll (focus scroll cut the first card)
									cardWidth = 117.dp,
									onClick = {
										lastClickedId = item.id.toString()
										LibraryFocusMemory.folderId = folder.id.toString()
										LibraryFocusMemory.itemId = item.id.toString()
										dialogStack = listOf(item.id)
									},
									modifier = if (item.id.toString() == lastClickedId) Modifier.focusRequester(restoreFocusRequester) else Modifier,
								)
							}
						}
						Spacer(Modifier.height(6.dp))
					}
				}
			}
			items(gridItems, key = { it.id }) { item ->
				LibraryCard(
					item = item,
					cardWidth = 93.dp,
					square = isMusic,
					onClick = {
						lastClickedId = item.id.toString()
						LibraryFocusMemory.folderId = folder.id.toString()
						LibraryFocusMemory.itemId = item.id.toString()
						dialogStack = listOf(item.id)
					},
					modifier = when {
						item.id.toString() == lastClickedId -> Modifier.focusRequester(restoreFocusRequester)
						// KFIN: collections - the first card is the focus entry point
						item.id == gridItems.firstOrNull()?.id -> Modifier.focusRequester(firstGridCardFocusRequester)
						else -> Modifier
					},
				)
			}
		}

		// KFIN: modal movie card over the library; closing returns focus to the card
		KfinMovieDialogHost(
			itemId = dialogStack.lastOrNull(),
			stack = dialogStack,
			onClose = {
				// KFIN: Back pops one level; leaving the last card returns the
				// focus to the grid card it was opened from
				dialogStack = dialogStack.dropLast(1)
				if (dialogStack.isEmpty()) {
					try { restoreFocusRequester.requestFocus() } catch (_: Exception) {}
				}
			},
			// KFIN: playback closes the whole stack at once
			onCloseAll = { dialogStack = emptyList() },
			// KFIN: clicking a movie inside a collection card pushes it on top
			onOpenItem = { dialogStack = dialogStack + it },
		)
	}
}

@Composable
private fun buildHomeTabsFromContext(): List<HomeTab> {
	val userViewsRepository = koinInject<org.jellyfin.androidtv.data.repository.UserViewsRepository>()
	val views by userViewsRepository.views.collectAsState(initial = emptyList())
	return remember(views) { buildHomeTabs(views) }
}

// KFIN: poster card without captions - rating badge (movies) or unplayed
// count (series), progress bar when started; focus = ring + lift + glow
@Composable
private fun LibraryCard(
	item: LibraryItem,
	cardWidth: Dp,
	onClick: () -> Unit,
	modifier: Modifier = Modifier,
	// KFIN: music album covers are square
	square: Boolean = false,
) {
	var focused by remember { mutableStateOf(false) }
	val scale by animateFloatAsState(if (focused) 1.05f else 1f, tween(180), label = "libCardScale")
	val lift by animateFloatAsState(if (focused) -4f else 0f, tween(180), label = "libCardLift")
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

	val context = LocalContext.current
	var accent by remember(item.posterUrl) { mutableStateOf<Color?>(null) }
	LaunchedEffect(item.posterUrl) {
		accent = org.jellyfin.androidtv.ui.shared.extractAccentColorFromUrl(context, item.posterUrl)
	}

	Box(
		// KFIN: the focusable/layout node keeps STATIC bounds; the scale, lift
		// and glow live on the inner visual box. When the scaled node itself
		// was focusable, its grown bounds at the screen edge re-triggered the
		// grid's bring-into-view on every horizontal focus move - the grid
		// visibly jerked left/right at the bottom row
		modifier = modifier
			.width(cardWidth)
			.height(if (square) cardWidth else cardWidth * 3 / 2)
			.onFocusChanged { focused = it.hasFocus }
			.combinedClickable(
				interactionSource = remember { MutableInteractionSource() },
				indication = null,
				onClick = onClick,
			),
	) {
		Box(
			modifier = Modifier
				.fillMaxSize()
				.graphicsLayer {
					scaleX = scale
					scaleY = scale
					translationY = lift
				}
				.accentGlow(accent, glowAlpha * breath.floatValue)
				.shadow(6.dp, RoundedCornerShape(HomeTokens.cardRadius))
				.clip(RoundedCornerShape(HomeTokens.cardRadius))
				.background(HomeTokens.surface),
		) {
		if (item.posterUrl != null) {
			AsyncImage(
				url = item.posterUrl,
				blurHash = item.blurHash,
				aspectRatio = if (square) 1f else 2f / 3f,
				scaleType = android.widget.ImageView.ScaleType.CENTER_CROP,
				modifier = Modifier
					.fillMaxSize()
					.padding(if (focused) 2.dp else 1.dp)
					.clip(RoundedCornerShape(HomeTokens.cardRadius - 2.dp)),
			)
		}
		Box(modifier = Modifier.matchParentSize().playerGlassTexture())
		// KFIN: only watched checks and unplayed counts - rating badges
		// removed (they clashed with the other badges)
		val badgeText = when {
			item.played -> "✓"
			item.unplayedCount != null && item.unplayedCount > 0 -> item.unplayedCount.toString()
			else -> null
		}
		if (badgeText != null) {
			Box(
				modifier = Modifier
					.align(Alignment.TopEnd)
					.padding(5.dp)
					.clip(RoundedCornerShape(6.dp))
					// KFIN: badges are purple with white text
					.background(HomeTokens.accent)
					.padding(horizontal = 5.dp, vertical = 2.dp),
			) {
				Text(
					text = badgeText,
					color = Color.White,
					fontSize = 9.sp,
					fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
				)
			}
		}
		if (item.progress > 0f) {
			Box(
				modifier = Modifier
					.align(Alignment.BottomCenter)
					.fillMaxWidth()
					.height(5.dp)
					.background(Color(0x66000000))
			) {
				Box(
					modifier = Modifier
						.fillMaxWidth(item.progress)
						.height(5.dp)
						.background(HomeTokens.accent)
				)
			}
		}
		// KFIN: the ring lives in an overlay ON TOP of the poster - a border
		// modifier draws under the content and the poster covered its inner dp
		Box(
			modifier = Modifier
				.matchParentSize()
				.border(
					width = if (focused) 2.dp else 1.dp,
					// KFIN: the ring uses the card's own accent (same as the glow);
					// the resting outline is 1dp but twice as opaque (was 0x1A)
					color = if (focused) (accent ?: HomeTokens.focus) else Color(0x33FFFFFF),
					shape = RoundedCornerShape(HomeTokens.cardRadius),
				),
		)
		}
	}
}

class KfinLibraryFragment : Fragment() {
	// KFIN: bumped on every resume so the screen re-runs the focus restore
	private val resumeTick = androidx.compose.runtime.mutableIntStateOf(0)

	override fun onResume() {
		super.onResume()
		resumeTick.intValue++
	}

	override fun onCreateView(
		inflater: android.view.LayoutInflater,
		container: android.view.ViewGroup?,
		savedInstanceState: android.os.Bundle?,
	) = content {
		val folder = remember(arguments) {
			arguments?.getString(Extras.Folder)?.let {
				Json.Default.decodeFromString(BaseItemDto.serializer(), it)
			}
		}
		if (folder != null) {
			KfinLibraryScreen(folder = folder, resumeTick = resumeTick.intValue)
		}
	}
}
