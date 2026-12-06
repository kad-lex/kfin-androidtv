package org.jellyfin.androidtv.ui.settings.composable

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import org.jellyfin.androidtv.ui.base.dialog.DialogBase
import org.jellyfin.androidtv.ui.shared.toolbar.CatalogBarFocus

@Composable
fun SettingsDialog(
	visible: Boolean,
	onDismissRequest: () -> Unit,
	modifier: Modifier = Modifier,
	screen: @Composable BoxScope.() -> Unit,
) {
	val duration = 280
	DialogBase(
		visible = visible,
		onDismissRequest = onDismissRequest,
		modifier = modifier,
		dimBackground = false,
		contentAlignment = Alignment.TopStart,
		enterTransition = fadeIn(animationSpec = tween(duration)),
		exitTransition = fadeOut(animationSpec = tween(duration)),
	) {
		var contentWidth by remember { mutableStateOf(0) }
		var screenWidth by remember { mutableStateOf(0) }
		val density = LocalDensity.current
		Box(modifier = Modifier.fillMaxSize().onSizeChanged { screenWidth = it.width }) {
			Box(
				modifier = Modifier
					.align(Alignment.TopStart)
					.offset {
						val belowY = CatalogBarFocus.settingsButtonBottomY
						IntOffset(
							x = if (screenWidth > 0 && contentWidth > 0) (screenWidth - contentWidth - 10) else 0,
							y = if (belowY >= 0) belowY.roundToInt() + 8
							else with(density) { 76.dp.toPx() }.roundToInt()
						)
					}
					.wrapContentSize()
					.graphicsLayer {
						scaleX = 0.75f
						scaleY = 0.75f
						transformOrigin = TransformOrigin(1f, 0f)
					}
					.onSizeChanged { contentWidth = it.width }
			) {
				SettingsLayout {
					screen()
				}
			}
		}
	}
}
