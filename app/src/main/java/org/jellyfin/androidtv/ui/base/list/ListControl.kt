package org.jellyfin.androidtv.ui.base.list

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import org.jellyfin.androidtv.ui.base.JellyfinTheme
import org.jellyfin.androidtv.ui.base.LocalShapes
import org.jellyfin.androidtv.ui.home.compose.ObsidianTheme
import org.jellyfin.androidtv.ui.home.compose.accentGlowOutside

object ListControlDefaults {
	@ReadOnlyComposable
	@Composable
	fun colors(
		containerColor: Color = JellyfinTheme.colorScheme.listButton,
		focusedContainerColor: Color = Color.Transparent,
	) = ListControlColors(
		containerColor = containerColor,
		focusedContainerColor = focusedContainerColor,
	)
}

@Composable
fun ListControl(
	headingContent: @Composable () -> Unit,
	modifier: Modifier = Modifier,
	enabled: Boolean = true,
	interactionSource: InteractionSource? = null,
	colors: ListControlColors = ListControlDefaults.colors(),
	overlineContent: (@Composable () -> Unit)? = null,
	captionContent: (@Composable () -> Unit)? = null,
	leadingContent: (@Composable () -> Unit)? = null,
	trailingContent: (@Composable () -> Unit)? = null,
	footerContent: (@Composable () -> Unit)? = null,
) {
	@Suppress("NAME_SHADOWING")
	val interactionSource = interactionSource ?: remember { MutableInteractionSource() }
	val focused by interactionSource.collectIsFocusedAsState()
	val pressed by interactionSource.collectIsPressedAsState()

	val active = enabled && (focused || pressed)
	val focusProgress by animateFloatAsState(
		targetValue = if (active) 1f else 0f,
		animationSpec = tween(280, easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)),
		label = "listFocusCrossfade",
	)
	val backgroundColor = when {
		!enabled -> colors.containerColor
		active -> colors.focusedContainerColor
		else -> colors.containerColor
	}
	val controlShape = LocalShapes.current.large
	val breath = remember { mutableFloatStateOf(1f) }
	LaunchedEffect(active) {
		if (active) {
			val periodNs = 3_600_000_000f
			while (true) {
				withFrameNanos { now ->
					val phase = (now % periodNs.toLong()) / periodNs
					breath.floatValue = 0.78f + 0.22f * kotlin.math.sin(phase * 2f * Math.PI.toFloat()).toFloat()
				}
				kotlinx.coroutines.delay(33)
			}
		} else {
			breath.floatValue = 1f
		}
	}

	Box(
		modifier = modifier
			.fillMaxWidth()
			// KFIN: item height matches the watch button
			.padding(vertical = 6.dp)
			.accentGlowOutside(if (active) Color(0xFF8B5CF6) else null, breath.floatValue * 0.8f * focusProgress, 16.dp)
			.background(backgroundColor, controlShape)
			.alpha(if (enabled) 1f else 0.4f),
	) {
		// KFIN: selection is a 2dp purple outline (same as the home strip)
		if (focusProgress > 0f) {
			Box(
				modifier = Modifier
					.matchParentSize()
					.graphicsLayer {
						alpha = focusProgress
						scaleX = 0.92f + 0.08f * focusProgress
						scaleY = 0.92f + 0.08f * focusProgress
					}
					.border(2.dp, Color(0xFF8B5CF6).copy(alpha = 0.8f), controlShape)
			)
		}
		val headingColor = JellyfinTheme.colorScheme.listHeadline
		// KFIN: icons follow the text colour so they stay visible on the white fill
		org.jellyfin.androidtv.ui.base.ProvideTextStyle(
			value = org.jellyfin.androidtv.ui.base.LocalTextStyle.current.copy(color = headingColor)
		) {
		ListItemContent(
			headingContent = headingContent,
			overlineContent = overlineContent,
			captionContent = captionContent,
			leadingContent = leadingContent,
			trailingContent = trailingContent,
			footerContent = footerContent,
			headingStyle = JellyfinTheme.typography.listHeadline
				.copy(color = headingColor),
		)
		}
	}
}
