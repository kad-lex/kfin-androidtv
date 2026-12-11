package org.jellyfin.androidtv.ui.home.compose

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.ui.base.Text
import org.jellyfin.androidtv.ui.composable.AsyncImage
import org.jellyfin.androidtv.ui.player.video.playerGlassTexture
import org.jellyfin.androidtv.ui.shared.radialFocusGlow
import org.jellyfin.androidtv.ui.shared.rememberRadialFocusProgress
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.remoteImageApi
import org.jellyfin.sdk.api.client.extensions.libraryStructureApi
import org.jellyfin.sdk.model.api.ImageType
import org.jellyfin.sdk.model.api.RemoteImageInfo
import org.koin.compose.koinInject
import timber.log.Timber
import java.util.UUID

private val editableImageTypes = listOf(
	ImageType.PRIMARY to R.string.kfin_poster,
	ImageType.BACKDROP to R.string.kfin_backdrop,
	ImageType.LOGO to R.string.kfin_logo,
	ImageType.THUMB to R.string.kfin_thumb,
)

@Composable
fun KfinImageEditor(
	itemId: UUID,
	onClose: () -> Unit,
	onChanged: () -> Unit,
) {
	val api = koinInject<ApiClient>()
	val scope = rememberCoroutineScope()
	var selectedType by remember { mutableStateOf(ImageType.PRIMARY) }
	var images by remember { mutableStateOf<List<RemoteImageInfo>>(emptyList()) }
	var allImages by remember { mutableStateOf<List<RemoteImageInfo>>(emptyList()) }
	var selectedLanguage by remember { mutableStateOf("en") }
	var loading by remember { mutableStateOf(true) }
	var applying by remember { mutableStateOf(false) }
	var message by remember { mutableStateOf<String?>(null) }
	val typeFocus = remember { FocusRequester() }
	val noImagesForLanguage = stringResource(R.string.kfin_no_images_for_language, selectedLanguage.uppercase())
	val imagesError = stringResource(R.string.kfin_images_error)
	val noImagesForSelectedLanguage = stringResource(R.string.kfin_no_images_language)
	val uploadingImage = stringResource(R.string.kfin_uploading_image)
	val imageApplied = stringResource(R.string.kfin_image_applied)
	val imageApplyFailed = stringResource(R.string.kfin_image_apply_failed)

	fun loadImages(type: ImageType) {
		scope.launch {
			loading = true
			message = null
			try {
				images = withContext(Dispatchers.IO) {
					api.remoteImageApi.getRemoteImages(
						itemId = itemId,
						type = type,
						includeAllLanguages = true,
					).content.images.orEmpty()
				}
				allImages = images
				images = allImages.filter {
					selectedLanguage == "*" || it.language.isNullOrBlank() || it.language.equals(selectedLanguage, ignoreCase = true)
				}
				if (images.isEmpty()) message = noImagesForLanguage
			} catch (e: Exception) {
				Timber.e(e, "KFIN image editor: failed to load remote images")
				images = emptyList()
				message = imagesError
			} finally {
				loading = false
			}
		}
	}

	LaunchedEffect(itemId) {
		selectedLanguage = withContext(Dispatchers.IO) {
			runCatching {
				api.libraryStructureApi.getVirtualFolders().content
					.firstNotNullOfOrNull { folder ->
						folder.libraryOptions?.preferredMetadataLanguage?.takeIf { it.isNotBlank() }
					}
			}.getOrNull()
		}?.substringBefore('-')?.lowercase() ?: "en"
		loadImages(selectedType)
		kotlinx.coroutines.delay(100)
		runCatching { typeFocus.requestFocus() }
	}
	BackHandler(onBack = onClose)

	Box(
		modifier = Modifier
			.fillMaxSize()
			.background(Color.Black.copy(alpha = 0.82f)),
		contentAlignment = Alignment.Center,
	) {
		Column(
			modifier = Modifier
				.width(920.dp)
				.height(540.dp)
				.clip(RoundedCornerShape(20.dp))
				.background(ObsidianTheme.modalBackground.copy(alpha = 0.94f))
				.playerGlassTexture(animated = false)
				.border(1.dp, Color(0x55FFFFFF), RoundedCornerShape(20.dp))
				.padding(20.dp)
				.focusGroup(),
		) {
			Column {
				Text(stringResource(R.string.kfin_images), color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
				Text(
					stringResource(R.string.kfin_images_subtitle),
					color = HomeTokens.textSecondary,
					fontSize = 11.sp,
				)
			}
			Spacer(Modifier.height(14.dp))
			Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
				editableImageTypes.forEach { (type, label) ->
					val selected = selectedType == type
					EditorActionPill(
						text = stringResource(label),
						selected = selected,
						modifier = if (type == ImageType.PRIMARY) Modifier.focusRequester(typeFocus) else Modifier,
						onClick = {
							if (!applying && selectedType != type) {
								selectedType = type
								loadImages(type)
							}
						},
					)
				}
			}
			Spacer(Modifier.height(8.dp))
			Row(verticalAlignment = Alignment.CenterVertically) {
				Text(stringResource(R.string.kfin_language), color = HomeTokens.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
				Spacer(Modifier.width(12.dp))
				val languages = buildList {
					add("*")
					add(selectedLanguage)
					addAll(allImages.mapNotNull { it.language?.takeIf(String::isNotBlank) })
				}.distinctBy { it.lowercase() }
				LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
					languages.forEach { language ->
						item(key = language) {
							EditorActionPill(
								text = if (language == "*") stringResource(R.string.kfin_all) else language,
								selected = selectedLanguage.equals(language, ignoreCase = true),
								onClick = {
									selectedLanguage = language
									images = allImages.filter {
										language == "*" || it.language.isNullOrBlank() || it.language.equals(language, ignoreCase = true)
									}
									message = if (images.isEmpty()) noImagesForSelectedLanguage else null
								},
							)
						}
					}
				}
			}
			Spacer(Modifier.height(8.dp))
			message?.let {
				Text(it, color = if (applying) HomeTokens.textSecondary else HomeTokens.accent, fontSize = 12.sp)
				Spacer(Modifier.height(6.dp))
			}
			when {
				loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
					Text(stringResource(R.string.kfin_searching_images), color = HomeTokens.textSecondary)
				}
				else -> LazyVerticalGrid(
					columns = GridCells.Fixed(5),
					horizontalArrangement = Arrangement.spacedBy(10.dp),
					verticalArrangement = Arrangement.spacedBy(10.dp),
					contentPadding = PaddingValues(bottom = 8.dp),
					modifier = Modifier.fillMaxSize().focusGroup(),
				) {
					items(images, key = { it.url ?: "${it.providerName}_${it.hashCode()}" }) { image ->
						RemoteImageCard(
							image = image,
							type = selectedType,
							enabled = !applying,
							onClick = {
								val url = image.url ?: return@RemoteImageCard
								scope.launch {
									applying = true
									message = uploadingImage
									try {
										withContext(Dispatchers.IO) {
											api.remoteImageApi.downloadRemoteImage(itemId, selectedType, url)
										}
										message = imageApplied
										onChanged()
									} catch (e: Exception) {
										Timber.e(e, "KFIN image editor: failed to apply image")
										message = imageApplyFailed
									} finally {
										applying = false
									}
								}
							},
						)
					}
				}
			}
		}
	}
}

@Composable
private fun EditorActionPill(
	text: String,
	selected: Boolean = false,
	modifier: Modifier = Modifier,
	onClick: () -> Unit,
) {
	var focused by remember { mutableStateOf(false) }
	val focusProgress = rememberKfinFocusProgress(focused)
	val glowProgress = org.jellyfin.androidtv.ui.shared.rememberRadialFocusProgress(focused)
	val shape = RoundedCornerShape(24.dp)
	Box(
		contentAlignment = Alignment.Center,
		modifier = modifier
			.height(38.dp)
			.clip(shape)
			.radialFocusGlow(glowProgress.value)
			.background(if (selected) HomeTokens.accent.copy(alpha = 0.2f) else ObsidianTheme.chipBackground)
			.then(if (focused) Modifier.playerGlassTexture(animated = false) else Modifier)
			.border(2.dp, if (focusProgress > 0f) HomeTokens.accent.copy(alpha = 0.8f * focusProgress) else Color(0x26FFFFFF), shape)
			.onFocusChanged { focused = it.hasFocus }
			.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
			.padding(horizontal = 16.dp),
	) {
		Text(
			text = text.uppercase(),
			color = Color.White,
			fontSize = 12.sp,
			fontWeight = FontWeight.Bold,
		)
	}
}

@Composable
private fun RemoteImageCard(
	image: RemoteImageInfo,
	type: ImageType,
	enabled: Boolean,
	onClick: () -> Unit,
) {
	var focused by remember { mutableStateOf(false) }
	val focusProgress = rememberKfinFocusProgress(focused)
	val ratio = if (type == ImageType.PRIMARY) 2f / 3f else 16f / 9f
	Column(
		modifier = Modifier
			.fillMaxWidth()
			.onFocusChanged { focused = it.hasFocus }
			.clickable(
				interactionSource = remember { MutableInteractionSource() },
				indication = null,
				onClick = { if (enabled) onClick() },
			),
	) {
		Box(
			modifier = Modifier
				.fillMaxWidth()
				.aspectRatio(ratio)
				.accentGlowOutside(if (focused) HomeTokens.accent else null, 0.6f * focusProgress, 12.dp)
				.clip(RoundedCornerShape(12.dp))
				.background(HomeTokens.surface)
				.border(
					2.dp,
					if (focusProgress > 0f) HomeTokens.accent.copy(alpha = 0.8f * focusProgress) else Color(0x44FFFFFF),
					RoundedCornerShape(12.dp),
				),
		) {
			AsyncImage(
				url = image.thumbnailUrl ?: image.url,
				aspectRatio = image.width?.takeIf { it > 0 }?.let { width ->
					image.height?.takeIf { it > 0 }?.let { height -> width.toFloat() / height }
				} ?: ratio,
				scaleType = if (type == ImageType.LOGO) {
					android.widget.ImageView.ScaleType.FIT_CENTER
				} else {
					android.widget.ImageView.ScaleType.CENTER_CROP
				},
				modifier = Modifier
					.fillMaxSize()
					.padding(if (type == ImageType.LOGO) 8.dp else 0.dp),
			)
		}
		Spacer(Modifier.height(4.dp))
		Text(image.providerName.orEmpty(), color = HomeTokens.text, fontSize = 10.sp, maxLines = 1)
		Text(
			listOfNotNull(
				image.width?.let { w -> image.height?.let { h -> "${w}×${h}" } },
				image.language?.takeIf { it.isNotBlank() },
			).joinToString(" · "),
			color = HomeTokens.textSecondary,
			fontSize = 9.sp,
			maxLines = 1,
		)
	}
}
