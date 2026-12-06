package org.jellyfin.androidtv.ui.home.compose

import androidx.compose.ui.graphics.Color

/**
 * KFIN: the "Обсидиан" (Obsidian) theme - the single app theme. Every style
 * token lives here; when more themes appear, color/accent changes will name
 * the theme they target.
 */
object ObsidianTheme {
	// Core surfaces
	val background = Color(0xFF0B0D12)
	val modalBackground = Color(0xFF10141F)
	val surface = Color(0xFF141821)
	val tileBackground = Color(0xFF0A0D13)
	val chipBackground = Color(0xFF1C222E)

	// Text
	val text = Color(0xFFF3F4F6)
	val textSecondary = Color(0xFF94A3B8)

	// Accent & focus
	val accent = Color(0xFF8B5CF6)
	val focus = Color.White
	val focusedButtonFill = Color(0xE6A78BFA)

	// Stream badges (player)
	val badgeDirectPlayBg = Color(0xFF12351F)
	val badgeDirectPlayText = Color(0xFF4ADE80)
	val badgeRemuxBg = Color(0xFF1C2A3A)
	val badgeRemuxText = Color(0xFF7CC7FF)
	val badgeTranscodeBg = Color(0xFF3B2410)
	val badgeTranscodeText = Color(0xFFFB923C)
}
