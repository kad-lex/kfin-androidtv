package org.jellyfin.playback.core.backend

/**
 * KFIN: a selectable text/audio track of the currently playing media, used by
 * the player UI to build subtitle and audio track pickers.
 */
enum class PlayerTrackType { SUBTITLE, AUDIO }

data class SelectableTrack(
	val type: PlayerTrackType,
	val groupIndex: Int,
	val trackIndex: Int,
	val name: String,
	val selected: Boolean,
)
