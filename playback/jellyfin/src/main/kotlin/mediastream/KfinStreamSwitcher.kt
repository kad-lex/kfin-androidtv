package org.jellyfin.playback.jellyfin.mediastream

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jellyfin.playback.core.mediastream.mediaStream
import org.jellyfin.playback.core.plugin.PlayerService
import org.jellyfin.playback.core.queue.queue

/**
 * KFIN: stream overrides applied on the next (re-)resolution - the audio
 * stream index and the max video bitrate for transcoding.
 */
class KfinStreamOverrides {
	var audioStreamIndex: Int? = null
	// KFIN: max streaming bitrate in Mbps (null = profile default); like the
	// leanback quality menu this caps the BITRATE only - the server keeps the
	// original resolution and direct-plays whenever the source fits the cap
	var maxBitrateMbps: Float? = null
}

/**
 * KFIN: re-resolves the current queue entry with new overrides and restarts
 * playback at the same position - the same mechanism the leanback player
 * used for its quality and audio menus on transcoded streams.
 */
class KfinStreamSwitcher(
	private val resolver: JellyfinMediaStreamResolver,
	val overrides: KfinStreamOverrides,
) : PlayerService() {
	suspend fun restartCurrent(audioStreamIndex: Int?, maxBitrateMbps: Float?) {
		overrides.audioStreamIndex = audioStreamIndex
		overrides.maxBitrateMbps = maxBitrateMbps

		val entry = manager.queue.entry.value ?: return
		val position = state.positionInfo.active
		// KFIN: the resolve does network IO - keep it off the main thread
		val stream = withContext(Dispatchers.IO) { resolver.getStream(entry) } ?: return
		entry.mediaStream = stream

		withContext(Dispatchers.Main) {
			manager.backend.playItem(entry)
			state.seek(position)
			state.play()
		}
	}
}
