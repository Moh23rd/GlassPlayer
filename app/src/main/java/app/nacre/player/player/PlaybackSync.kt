package app.nacre.player.player

import java.util.concurrent.CopyOnWriteArrayList

/**
 * In-process change notices from PlaybackService to a connected
 * [PlayerController]. The playback service and the app share one process, so
 * after a widget changes shuffle or repeat the service calls
 * [notifyChanged] and the app's queue and mode buttons follow at once, even
 * when the media player event itself did not change (for example repeat
 * Off → All while the circular queue is on).
 */
/** The current session's shuffle state, shared even when Persistent shuffle is off. */
data class SessionShuffleState(
    val shuffled: Boolean,
    val originalOrderIds: List<Long>,
)

object PlaybackSync {
    private val listeners = CopyOnWriteArrayList<() -> Unit>()

    @Volatile
    private var sessionShuffle: SessionShuffleState? = null

    @Volatile
    private var activePlaylist: String? = null

    /** Publishes the live queue's shuffle state for the app, service and widgets in this process. */
    fun publishShuffleState(shuffled: Boolean, originalOrderIds: List<Long>) {
        sessionShuffle = SessionShuffleState(shuffled, originalOrderIds)
    }

    /** The live shuffle state, or null before a queue has published one in this process. */
    fun shuffleState(): SessionShuffleState? = sessionShuffle

    /** Publishes the playlist whose queue is playing (null for any other queue). */
    fun publishActivePlaylistId(id: String?) {
        activePlaylist = id
    }

    /** The playlist id of the live queue, or null when it did not start from a playlist. */
    fun activePlaylistId(): String? = activePlaylist

    fun addListener(listener: () -> Unit) {
        if (listener !in listeners) listeners.add(listener)
    }

    fun removeListener(listener: () -> Unit) {
        listeners.remove(listener)
    }

    fun notifyChanged() {
        listeners.toList().forEach { listener -> runCatching { listener() } }
    }
}
