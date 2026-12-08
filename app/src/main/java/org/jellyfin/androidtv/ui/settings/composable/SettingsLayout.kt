package org.jellyfin.androidtv.ui.settings.composable

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import org.jellyfin.design.Tokens
import org.jellyfin.androidtv.ui.player.video.playerGlassTexture

@Composable
fun SettingsLayout(
	modifier: Modifier = Modifier,
	content: @Composable BoxScope.() -> Unit,
) {
	val panelShape = RoundedCornerShape(24.dp)

	Box(
		modifier = modifier
			.padding(
				start = Tokens.Space.spaceMd,
				end = Tokens.Space.spaceMd,
				bottom = Tokens.Space.spaceMd
			)
			.clip(panelShape)
			.background(Color(0xFF10141F).copy(alpha = 0.8f))
			.playerGlassTexture()
			.border(width = 1.dp, color = Color(0x24FFFFFF), shape = panelShape)
			.width(350.dp)
			.height(490.dp)
			.focusRestorer(),
		content = content
	)
}
