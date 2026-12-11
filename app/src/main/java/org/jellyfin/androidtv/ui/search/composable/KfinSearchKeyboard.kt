package org.jellyfin.androidtv.ui.search.composable

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jellyfin.androidtv.ui.base.Text
import org.jellyfin.androidtv.ui.home.compose.HomeTokens
import org.jellyfin.androidtv.ui.home.compose.ObsidianTheme
import java.util.Locale

@Composable
fun KfinSearchKeyboard(
	onText: (String) -> Unit,
	onBackspace: () -> Unit,
	onSubmit: () -> Unit,
) {
	val hasRussian = remember { Locale.getDefault().language == "ru" }
	var english by remember { mutableStateOf(!hasRussian) }
	val firstKey = remember { FocusRequester() }
	LaunchedEffect(Unit) {
		kotlinx.coroutines.delay(350)
		runCatching { firstKey.requestFocus() }
	}
	val rows = if (english) {
		listOf("1234567890", "qwertyuiop", "asdfghjkl", "zxcvbnm")
	} else {
		listOf("1234567890", "йцукенгшщзхъ", "фывапролджэ", "ячсмитьбю")
	}
	Column(
		modifier = Modifier
			.padding(top = 10.dp)
			.clip(RoundedCornerShape(16.dp))
			.background(ObsidianTheme.modalBackground.copy(alpha = 0.75f))
			.border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(16.dp))
			.padding(10.dp),
		horizontalAlignment = Alignment.CenterHorizontally,
	) {
		rows.forEachIndexed { rowIndex, letters ->
			Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
				letters.forEachIndexed { index, letter ->
					SearchKey(
						text = letter.toString(),
						modifier = if (rowIndex == 0 && index == 0) Modifier.focusRequester(firstKey) else Modifier,
						onClick = { onText(letter.toString()) },
					)
				}
			}
			Spacer(Modifier.height(5.dp))
		}
		Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
			if (hasRussian) {
				SearchKey(text = if (english) "RU" else "EN", width = 58.dp, onClick = { english = !english })
			}
			SearchKey(text = if (english) "Space" else "Пробел", width = 150.dp, onClick = { onText(" ") })
			SearchKey(text = "⌫", width = 58.dp, onClick = onBackspace)
			SearchKey(text = if (english) "Search" else "Найти", width = 100.dp, onClick = onSubmit)
		}
	}
}

@Composable
private fun SearchKey(
	text: String,
	modifier: Modifier = Modifier,
	width: androidx.compose.ui.unit.Dp = 40.dp,
	onClick: () -> Unit,
) {
	var focused by remember { mutableStateOf(false) }
	Box(
		contentAlignment = Alignment.Center,
		modifier = modifier
			.width(width)
			.height(34.dp)
			.clip(RoundedCornerShape(8.dp))
			.background(if (focused) HomeTokens.accent else ObsidianTheme.chipBackground)
			.border(1.dp, if (focused) HomeTokens.accent else Color(0x22FFFFFF), RoundedCornerShape(8.dp))
			.onFocusChanged { focused = it.hasFocus }
			.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
	) {
		Text(text, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
	}
}
