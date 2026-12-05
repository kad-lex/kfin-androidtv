package org.jellyfin.androidtv.ui.player.video

import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.compose.content
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import org.jellyfin.androidtv.ui.base.BaseScreen
import org.jellyfin.androidtv.ui.playback.VideoQueueManager
import org.jellyfin.androidtv.ui.playback.rewrite.RewriteMediaManager
import org.jellyfin.playback.core.PlaybackManager
import org.jellyfin.playback.core.queue.queue
import org.jellyfin.sdk.api.client.ApiClient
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

	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)

		// Create a queue from the items added to the legacy video queue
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
			if (startIndex > 0) playbackManager.queue.setIndex(startIndex)
			startPosition?.let { playbackManager.state.seek(it) }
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
	}
}
