package org.jellyfin.androidtv.ui.browsing

import android.os.Bundle
import android.view.View
import androidx.leanback.app.RowsSupportFragment

open class AutoFocusRowsFragment : RowsSupportFragment() {
	// KFIN: pill pages (season episodes) need the 28dp content edge and tight
	// row spacing - applied here so the style survives view recreation
	// (returning from an episode/playback rebuilds the view)
	var pillMode = false

	override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
		super.onViewCreated(view, savedInstanceState)

		if (pillMode) {
			val density = resources.displayMetrics.density
			verticalGridView.setPadding((28 * density).toInt(), 0, 0, verticalGridView.paddingBottom)
			verticalGridView.setVerticalSpacing((2 * density).toInt())
		} else {
			// KFIN: rows span edge to edge; freed width becomes the gap between cards
			verticalGridView.setPadding(0, verticalGridView.paddingTop, 0, verticalGridView.paddingBottom)
		}

		// KFIN: the container (EdgeFadeFrameLayout) erases content alpha at the edges

		verticalGridView.requestFocus()
	}
}
