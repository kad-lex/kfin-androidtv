package org.jellyfin.androidtv.ui.presentation

import android.graphics.Typeface
import android.widget.TextView
import androidx.leanback.widget.Presenter
import androidx.leanback.widget.RowHeaderPresenter

class CustomRowHeaderPresenter(
	// KFIN: the downward shift is tuned for the home rows - on tight pages
	// (details/actor) it pushes the title under the cards
	private val translateDown: Boolean = true,
) : RowHeaderPresenter() {
	override fun onSelectLevelChanged(holder: ViewHolder) = Unit

	override fun onBindViewHolder(holder: Presenter.ViewHolder, item: Any?) {
		super.onBindViewHolder(holder, item)
		// KFIN: row titles are bold uppercase like the rest of the headers
		(holder.view as? TextView)?.let { view ->
			val family = view.typeface
			view.setTypeface(family ?: Typeface.DEFAULT, Typeface.BOLD)
			view.text = view.text?.toString()?.uppercase()
		}
		// KFIN: raised 5px from the previous position (home rows only)
		if (translateDown) {
			val density = holder.view.resources.displayMetrics.density
			holder.view.translationY = 12f * density - 9f
		} else {
			holder.view.translationY = 0f
		}
	}
}
