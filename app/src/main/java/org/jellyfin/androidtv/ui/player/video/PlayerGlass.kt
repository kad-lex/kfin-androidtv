package org.jellyfin.androidtv.ui.player.video

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap

@Composable
fun Modifier.playerGlassTexture(animated: Boolean = true, inverted: Boolean = false): Modifier = composed {
	val brush = rememberPlayerGlassNoiseBrush()
	val transition = rememberInfiniteTransition(label = "playerGlassTexture")
	val animatedOffset by transition.animateFloat(
		initialValue = 0f,
		targetValue = 64f,
		animationSpec = infiniteRepeatable(tween(8000, easing = LinearEasing), RepeatMode.Restart),
		label = "playerGlassTextureOffset",
	)
	val offset = if (animated) animatedOffset else 0f
	drawBehind {
		drawRect(
			Brush.verticalGradient(
				if (inverted) listOf(Color(0x14000000), Color.Transparent, Color(0x14FFFFFF))
				else listOf(Color(0x14FFFFFF), Color.Transparent, Color(0x14000000)),
			),
		)
		drawContext.canvas.save()
		drawContext.canvas.translate(offset, offset / 2f)
		drawRect(brush)
		drawContext.canvas.restore()
	}
}

private fun rememberPlayerGlassNoiseBrush(): ShaderBrush {
	val size = 64
	val random = java.util.Random(7L)
	val pixels = IntArray(size * size) {
		val shade = random.nextInt(256)
		(shade / 40 shl 24) or (shade shl 16) or (shade shl 8) or shade
	}
	val bitmap = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
	bitmap.setPixels(pixels, 0, size, 0, 0, size, size)
	return ShaderBrush(ImageShader(bitmap.asImageBitmap(), TileMode.Repeated, TileMode.Repeated))
}
