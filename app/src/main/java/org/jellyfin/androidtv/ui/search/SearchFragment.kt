package org.jellyfin.androidtv.ui.search

import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.Fragment
import androidx.fragment.compose.content
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.ui.base.Text
import org.jellyfin.androidtv.ui.composable.AsyncImage
import org.jellyfin.androidtv.ui.home.compose.HomeTokens
import org.jellyfin.androidtv.ui.home.compose.KfinMovieDialogHost
import org.jellyfin.androidtv.ui.home.compose.accentGlow
import org.jellyfin.androidtv.ui.player.video.playerGlassTexture
import org.jellyfin.androidtv.ui.navigation.Destinations
import org.jellyfin.androidtv.ui.navigation.NavigationRepository
import org.jellyfin.androidtv.ui.search.composable.SearchTextInput
import org.jellyfin.androidtv.ui.search.composable.KfinSearchKeyboard
import org.jellyfin.androidtv.ui.search.composable.SearchVoiceInput
import org.jellyfin.androidtv.ui.shared.extractAccentColorFromUrl
import org.jellyfin.androidtv.util.apiclient.getUrl
import org.jellyfin.androidtv.util.apiclient.itemImages
import org.jellyfin.androidtv.util.speech.rememberSpeechRecognizerAvailability
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ImageType as SdkImageType
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import java.util.UUID

/**
 * KFIN: search screen in the Obsidian style - the leanback result rows are
 * replaced with a Compose grid of our cards; movies / series / collections /
 * albums open in the modal card, other kinds keep the legacy details page.
 */
class SearchFragment : Fragment() {
	companion object {
		const val EXTRA_QUERY = "query"
	}

	override fun onCreateView(
		inflater: LayoutInflater,
		container: ViewGroup?,
		savedInstanceState: Bundle?
	) = content {
		val viewModel = koinViewModel<SearchViewModel>()
		val navigationRepository = koinInject<NavigationRepository>()
		var query by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }
		val textInputFocusRequester = remember { FocusRequester() }
		val resultFocusRequester = remember { FocusRequester() }
		val speechRecognizerAvailability = rememberSpeechRecognizerAvailability()

		// KFIN: modal card navigation stack, same as the library pages
		var dialogStack by remember { mutableStateOf<List<UUID>>(emptyList()) }
		var keyboardVisible by remember { mutableStateOf(false) }
		androidx.activity.compose.BackHandler(enabled = keyboardVisible) {
			keyboardVisible = false
			textInputFocusRequester.requestFocus()
		}

		val results by viewModel.searchResultsFlow.collectAsStateWithLifecycle()

		LaunchedEffect(Unit) {
			val extraQuery = arguments?.getString(EXTRA_QUERY)
			if (!extraQuery.isNullOrBlank()) {
				query = query.copy(text = extraQuery)
				viewModel.searchImmediately(extraQuery)
				resultFocusRequester.requestFocus()
			} else {
				textInputFocusRequester.requestFocus()
			}
		}

		Box(modifier = Modifier.fillMaxSize()) {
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
						androidx.compose.ui.graphics.Brush.verticalGradient(
							0f to Color(0xB3000000),
							0.4f to Color(0x99000000),
							1f to Color(0xE6000000),
						)
					)
			)

			Column {
				// KFIN: the global status bar provides navigation; no second toolbar here
				val searchTop = with(LocalDensity.current) {
					val barBottom = org.jellyfin.androidtv.ui.shared.toolbar.CatalogBarFocus.settingsButtonBottomY
					if (barBottom >= 0) (barBottom + 20).toDp() else 76.dp
				}
				Row(
					horizontalArrangement = Arrangement.spacedBy(12.dp),
					verticalAlignment = Alignment.CenterVertically,
					modifier = Modifier
						.focusRestorer()
						.focusGroup()
						.padding(start = 28.dp, end = 28.dp, top = searchTop)
				) {
					if (speechRecognizerAvailability) {
						SearchVoiceInput(
							onQueryChange = { query = query.copy(text = it) },
							onQuerySubmit = {
								viewModel.searchImmediately(query.text)
								resultFocusRequester.requestFocus()
							}
						)
					}

					SearchTextInput(
						query = query.text,
						onQueryChange = {
							query = query.copy(text = it)
							viewModel.searchDebounced(query.text)
						},
						onQuerySubmit = {
							keyboardVisible = false
							viewModel.searchImmediately(query.text)
							// Note: We MUST change the focus to somewhere else when the keyboard is submitted because some vendors (like Amazon)
							// will otherwise just keep showing a (fullscreen) keyboard, soft-locking the app.
							resultFocusRequester.requestFocus()
						},
						onKeyboardRequest = { keyboardVisible = true },
						modifier = Modifier
							.weight(1f)
							.focusRequester(textInputFocusRequester),
					)
				}

				if (keyboardVisible) {
					Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
						KfinSearchKeyboard(
							onText = {
								query = query.copy(text = query.text + it)
								viewModel.searchDebounced(query.text)
							},
							onBackspace = {
								query = query.copy(text = query.text.dropLast(1))
								viewModel.searchDebounced(query.text)
							},
							onSubmit = {
								keyboardVisible = false
								viewModel.searchImmediately(query.text)
								resultFocusRequester.requestFocus()
							},
						)
					}
				}

				val nonEmptyGroups = results.filter { it.items.isNotEmpty() }
				LazyVerticalGrid(
					columns = GridCells.Fixed(8),
					horizontalArrangement = Arrangement.spacedBy(10.dp),
					verticalArrangement = Arrangement.spacedBy(12.dp),
					contentPadding = PaddingValues(start = 28.dp, end = 28.dp, top = 12.dp, bottom = 24.dp),
					modifier = Modifier
						.fillMaxSize()
						.focusGroup()
						.focusRequester(resultFocusRequester)
						.focusRestorer(resultFocusRequester),
				) {
					nonEmptyGroups.forEach { group ->
						item(span = { GridItemSpan(maxLineSpan) }, key = "header_${group.labelRes}") {
							Text(
								text = stringResource(group.labelRes),
								color = HomeTokens.text,
								fontSize = 15.sp,
								fontWeight = FontWeight.Bold,
								modifier = Modifier.padding(top = 6.dp),
							)
						}
						items(group.items.toList(), key = { it.id }) { item ->
							SearchResultCard(
								item = item,
								onClick = {
									when (item.type) {
										BaseItemKind.MOVIE,
										BaseItemKind.SERIES,
										BaseItemKind.BOX_SET,
										BaseItemKind.MUSIC_ALBUM -> dialogStack = listOf(item.id)
										// KFIN: an episode opens its SERIES card, not the
										// legacy details page
										BaseItemKind.EPISODE -> item.seriesId?.let { dialogStack = listOf(it) }
											?: navigationRepository.navigate(Destinations.itemDetails(item.id))
										else -> navigationRepository.navigate(Destinations.itemDetails(item.id))
									}
								},
							)
						}
					}
				}
			}

			// KFIN: modal item card over the search results
			KfinMovieDialogHost(
				itemId = dialogStack.lastOrNull(),
				stack = dialogStack,
				onClose = { dialogStack = dialogStack.dropLast(1) },
				onCloseAll = { dialogStack = emptyList() },
				onOpenItem = { dialogStack = dialogStack + it },
			)
		}
	}
}

@Composable
private fun SearchResultCard(
	item: BaseItemDto,
	onClick: () -> Unit,
) {
	val api = koinInject<ApiClient>()
	val context = LocalContext.current
	var focused by remember { mutableStateOf(false) }
	val scale by animateFloatAsState(if (focused) 1.05f else 1f, tween(180), label = "searchCardScale")

	val poster = remember(item.id) { item.itemImages[SdkImageType.PRIMARY] }
	val posterUrl = remember(item.id) { poster?.getUrl(api, maxWidth = 320) }
	var accent by remember(item.id) { mutableStateOf<Color?>(null) }
	LaunchedEffect(posterUrl) {
		accent = extractAccentColorFromUrl(context, posterUrl)
	}

	val caption = when (item.type) {
		BaseItemKind.EPISODE -> item.seriesName ?: item.name.orEmpty()
		else -> item.name.orEmpty()
	}

	Column(
		modifier = Modifier
			.width(104.dp)
			.onFocusChanged { focused = it.hasFocus }
			.combinedClickable(
				interactionSource = remember { MutableInteractionSource() },
				indication = null,
				onClick = onClick,
			),
	) {
		Box(
			modifier = Modifier
				.width(104.dp)
				.height(156.dp)
				.graphicsLayer {
					scaleX = scale
					scaleY = scale
				}
				.accentGlow(accent, if (focused) 1f else 0f)
				.shadow(6.dp, RoundedCornerShape(HomeTokens.cardRadius))
				.clip(RoundedCornerShape(HomeTokens.cardRadius))
				.background(HomeTokens.surface),
		) {
			if (posterUrl != null) {
				AsyncImage(
					url = posterUrl,
					blurHash = poster?.blurHash,
					aspectRatio = 2f / 3f,
					scaleType = android.widget.ImageView.ScaleType.CENTER_CROP,
					modifier = Modifier.fillMaxSize(),
				)
			}
			Box(modifier = Modifier.matchParentSize().playerGlassTexture())
			// KFIN: the ring lives in an overlay ON TOP of the poster
			Box(
				modifier = Modifier
					.matchParentSize()
					.border(
						width = if (focused) 2.dp else 1.dp,
						color = if (focused) (accent ?: HomeTokens.focus) else Color(0x33FFFFFF),
						shape = RoundedCornerShape(HomeTokens.cardRadius),
					),
			)
		}
		Text(
			text = caption,
			color = if (focused) HomeTokens.text else HomeTokens.textSecondary,
			fontSize = 10.sp,
			fontWeight = FontWeight.SemiBold,
			maxLines = 2,
			overflow = TextOverflow.Ellipsis,
			modifier = Modifier.padding(top = 4.dp),
		)
	}
}
