package org.jellyfin.androidtv.preference.constant

import org.jellyfin.androidtv.R
import org.jellyfin.preference.PreferenceEnum

enum class AppTheme(
	override val nameRes: Int,
) : PreferenceEnum {
	/**
	 * KFIN: the single app theme - Obsidian. All current styles live here;
	 * future themes will be added as new entries on request.
	 */
	DARK(R.string.pref_theme_dark),
}
