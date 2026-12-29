package app.phonokeep.player.playback

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What the Now Playing speed and A-B repeat controls show, and the skip silence switch in Settings. */
data class PlaybackToolsSnapshot(
    val abRepeat: ABRepeatState = ABRepeatState(),
    val defaultSpeed: Float = DEFAULT_PLAYBACK_SPEED,
    val currentSpeed: Float = DEFAULT_PLAYBACK_SPEED,
    val speedIsSongOnly: Boolean = false,
    val trackId: Long? = null,
    val skipSilence: Boolean = false,
)

/**
 * In-process holder for the playback tools state (playback speed and A-B
 * repeat).
 *
 * [PlaybackToolsController] in PlaybackService is the only writer. The UI
 * reads [state], so reopening the app or rotating the screen shows the speed
 * and loop marks the service is using.
 */
object PlaybackToolsSession {
    private val _state = MutableStateFlow(PlaybackToolsSnapshot())
    val state: StateFlow<PlaybackToolsSnapshot> = _state.asStateFlow()

    fun publish(snapshot: PlaybackToolsSnapshot) {
        _state.value = snapshot
    }

    fun reset() {
        _state.value = PlaybackToolsSnapshot()
    }
}
