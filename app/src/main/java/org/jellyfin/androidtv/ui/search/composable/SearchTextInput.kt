package org.jellyfin.androidtv.ui.search.composable

import android.text.InputType
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.widget.doAfterTextChanged
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.ui.base.Icon
import org.jellyfin.androidtv.ui.base.JellyfinTheme
import org.jellyfin.androidtv.ui.player.video.playerGlassTexture

@Composable
fun SearchTextInput(
	query: String,
	onQueryChange: (query: String) -> Unit,
	onQuerySubmit: () -> Unit,
	onKeyboardRequest: () -> Unit = {},
	modifier: Modifier = Modifier,
) {
	var focused by remember { mutableStateOf(false) }
	Row(
		verticalAlignment = Alignment.CenterVertically,
		modifier = modifier
			.clip(RoundedCornerShape(40.dp))
			.background(org.jellyfin.androidtv.ui.home.compose.ObsidianTheme.modalBackground.copy(alpha = 0.6f))
			.playerGlassTexture(inverted = true)
			.border(
				width = if (focused) 2.dp else 1.dp,
				color = if (focused) org.jellyfin.androidtv.ui.home.compose.ObsidianTheme.accent else Color(0x33FFFFFF),
				shape = RoundedCornerShape(40.dp),
			)
			.padding(horizontal = 16.dp, vertical = 4.dp),
	) {
		Icon(ImageVector.vectorResource(R.drawable.ic_search), contentDescription = null)
		Spacer(Modifier.width(12.dp))
		AndroidView(
			modifier = Modifier.weight(1f),
			factory = { context ->
				EditText(context).apply {
					setSingleLine(true)
					setTextColor(android.graphics.Color.WHITE)
					setHintTextColor(android.graphics.Color.GRAY)
					textSize = 16f
					background = null
					inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
					imeOptions = EditorInfo.IME_ACTION_SEARCH
					showSoftInputOnFocus = false
					setOnClickListener { onKeyboardRequest() }
					setOnFocusChangeListener { _, hasFocus ->
						focused = hasFocus
						if (hasFocus) onKeyboardRequest()
					}
					setOnEditorActionListener { _, actionId, _ ->
						if (actionId == EditorInfo.IME_ACTION_SEARCH) {
							onQuerySubmit()
							true
						} else {
							false
						}
					}
					doAfterTextChanged { onQueryChange(it.toString()) }
				}
			},
			update = { editText ->
				if (editText.text.toString() != query) {
					editText.setText(query)
					editText.setSelection(editText.text.length)
				}
			},
		)
	}
}
