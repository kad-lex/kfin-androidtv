package org.jellyfin.androidtv.ui.player.video

import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.compose.content
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.filterNotNull
import org.jellyfin.androidtv.ui.base.BaseScreen
import org.jellyfin.androidtv.ui.playback.VideoQueueManager
import org.jellyfin.androidtv.ui.playback.rewrite.RewriteMediaManager
import org.jellyfin.playback.core.PlaybackManager
import org.jellyfin.playback.core.queue.queue
import org.jellyfin.playback.jellyfin.queue.baseItem
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.playStateApi
import org.koin.android.ext.android.inject
import timber.log.Timber
import kotlin.time.Duration.Companion.milliseconds

class VideoPlayerFragment : Fragment() {
	companion object {
		const val EXTRA_POSITION: String = "position"
	}

	private val videoQueueManager by inject<VideoQueueManager>()
	private val playbackManager by inject<PlaybackManager>()
	private val api by inject<ApiClient>()
	private val navigationRepository by inject<org.jellyfin.androidtv.ui.navigation.NavigationRepository>()
	private val userPreferences by inject<org.jellyfin.androidtv.preference.UserPreferences>()

	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)

		// Create a queue from the items added to the legacy video queue
		(playbackManager.queue as org.jellyfin.playback.core.queue.QueueService).autoAdvance = false
		val queueSupplier = RewriteMediaManager.BaseItemQueueSupplier(api, videoQueueManager.getCurrentVideoQueue(), false)
		Timber.i("Created a queue with ${queueSupplier.items.size} items")
		playbackManager.queue.clear()
		playbackManager.queue.addSupplier(queueSupplier)

		// KFIN: honor the queue position the launcher stored - without this
		// the new player always started from the FIRST item, so clicking any
		// episode in the list started episode 1
		val startIndex = videoQueueManager.getCurrentMediaPosition()
		val startPosition = arguments?.getInt(EXTRA_POSITION)?.milliseconds
		lifecycleScope.launch {
			playbackManager.queue.entry.filterNotNull().first()
			if (startIndex > 0) playbackManager.queue.setIndex(startIndex)
			if (startPosition != null) {
				playbackManager.state.playState.first { it == org.jellyfin.playback.core.model.PlayState.PLAYING }
				playbackManager.state.seek(startPosition)
			}
		}

		var completedEpisodeId: java.util.UUID? = null
		lifecycleScope.launch {
			playbackManager.queue.entry.collect { entry ->
				val baseItem = entry?.baseItem
				if (baseItem?.type == org.jellyfin.sdk.model.api.BaseItemKind.EPISODE) completedEpisodeId = baseItem.id
			}
		}
		var wasPlaying = false
		var reachedEnd = false
		var completionReportedFor: java.util.UUID? = null
		lifecycleScope.launch {
			playbackManager.state.playState.collect { state ->
				val position = playbackManager.state.positionInfo
				val completed = position.duration.inWholeMilliseconds > 0 &&
					position.active.inWholeMilliseconds >= position.duration.inWholeMilliseconds * 0.95f
				if (state == org.jellyfin.playback.core.model.PlayState.PLAYING && completed) reachedEnd = true
				if (state == org.jellyfin.playback.core.model.PlayState.STOPPED && wasPlaying && reachedEnd &&
					completedEpisodeId != null && completionReportedFor != completedEpisodeId
				) {
					completionReportedFor = completedEpisodeId
					try {
						withContext(NonCancellable + Dispatchers.IO) {
							api.playStateApi.markPlayedItem(completedEpisodeId)
						}
					} catch (e: Exception) {
						Timber.w(e, "Failed to mark completed episode as played")
					}
				}
				val nextUpBehavior = userPreferences[org.jellyfin.androidtv.preference.UserPreferences.nextUpBehavior]
				if (state == org.jellyfin.playback.core.model.PlayState.STOPPED && wasPlaying && reachedEnd &&
					completedEpisodeId != null && nextUpBehavior != org.jellyfin.androidtv.preference.constant.NextUpBehavior.DISABLED
				) {
					if (org.jellyfin.androidtv.ui.player.video.KfinNextUpState.dismissed) {
						navigationRepository.goBack()
					} else {
						org.jellyfin.androidtv.ui.player.video.KfinNextUpState.suppressed = false
						org.jellyfin.androidtv.ui.player.video.KfinNextUpState.showFinal = true
					}
				}
				wasPlaying = state == org.jellyfin.playback.core.model.PlayState.PLAYING ||
					(state == org.jellyfin.playback.core.model.PlayState.PAUSED && wasPlaying)
			}
		}

		// Pause player until the initial resume
		playbackManager.state.pause()

		// KFIN: Back (incl. ESC on emulators, which bypasses the Compose key
		// handlers) first closes the option menu, then the panel, and only
		// then leaves the player
		requireActivity().onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
			override fun handleOnBackPressed() {
				val consumed = KfinPlayerBack.handler?.invoke() == true
				// KFIN: re-dispatching into the same dispatcher is a no-op
				// (reentrancy) - leave through the app router instead
				if (!consumed) navigationRepository.goBack()
			}
		})
	}

	override fun onCreateView(
		inflater: LayoutInflater,
		container: ViewGroup?,
		savedInstanceState: Bundle?
	) = content {
		BaseScreen {
			VideoPlayerScreen()
		}
	}

	override fun onPause() {
		super.onPause()

		playbackManager.state.pause()
	}

	override fun onResume() {
		super.onResume()

		playbackManager.state.unpause()
	}

	override fun onStop() {
		super.onStop()

		playbackManager.state.stop()
		(playbackManager.queue as org.jellyfin.playback.core.queue.QueueService).autoAdvance = true
	}
}
