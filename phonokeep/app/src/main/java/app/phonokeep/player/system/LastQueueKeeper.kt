package app.phonokeep.player.system

import android.content.Context
import androidx.media3.common.Player
import app.phonokeep.player.data.Track
import app.phonokeep.player.library.LibraryCache
import app.phonokeep.player.library.withLibraryFacts
import app.phonokeep.player.player.QueueSnapshot
import app.phonokeep.player.player.TrackMediaItem
import app.phonokeep.player.player.restoreOriginalOrder
import app.phonokeep.player.settings.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Saves the last queue for later: the songs, the current song and its
 * position, and the shuffle, repeat and circular queue choices. The snapshot
 * lives in the settings and is what PlaybackService gives the system media
 * resume card and the headset Play button (Media3 playback resumption), and
 * what the Quick Settings tiles and Bluetooth auto-play play again after the
 * player has gone away.
 *
 * The snapshot is written when the song, the queue, the playback state or the
 * position changes, and every few seconds while music plays so the saved
 * position stays close to the real one. Clearing the queue clears the
 * snapshot; an empty player at service start does not, so a saved queue
 * survives until it is used.
 */
class LastQueueKeeper(
    context: Context,
    private val player: Player,
    scope: CoroutineScope,
) {
    private val context = context.applicationContext
    private var released = false
    private var sawQueue = false
    private var knownSource: List<Track>? = null
    private var knownById: Map<Long, Track> = emptyMap()

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            if (events.containsAny(
                    Player.EVENT_TIMELINE_CHANGED,
                    Player.EVENT_MEDIA_ITEM_TRANSITION,
                    Player.EVENT_PLAYBACK_STATE_CHANGED,
                    Player.EVENT_PLAY_WHEN_READY_CHANGED,
                    Player.EVENT_POSITION_DISCONTINUITY,
                    Player.EVENT_REPEAT_MODE_CHANGED,
                    Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED,
                )
            ) {
                save()
            }
        }
    }

    private val ticker: Job = scope.launch {
        while (isActive) {
            delay(TICK_MS)
            if (!released && (player.playWhenReady || player.isPlaying)) save()
        }
    }

    init {
        player.addListener(listener)
        sawQueue = player.mediaItemCount > 0
    }

    /** Writes the current queue and position, or clears the snapshot when the queue was emptied. */
    fun save() {
        if (released) return
        val count = player.mediaItemCount
        if (count == 0) {
            if (sawQueue) {
                sawQueue = false
                AppSettings.clearLastQueue(context)
            }
            return
        }
        // Songs restored from an old saved queue can miss their file facts; the library copy has them.
        // The lookup map is rebuilt only when the library list changes, not on every save.
        val library = LibraryCache.tracks
        if (library !== knownSource) {
            knownSource = library
            knownById = library.associateBy { it.id }
        }
        val known = knownById
        val items = (0 until count).mapNotNull { index -> TrackMediaItem.toTrack(player.getMediaItemAt(index)) }
            .map { it.withLibraryFacts(known::get) }
        if (items.isEmpty()) return
        sawQueue = true
        val index = player.currentMediaItemIndex.coerceIn(0, items.lastIndex)
        val persistent = AppSettings.shufflePersistent(context)
        val shuffled = persistent && AppSettings.shuffleEnabled(context)
        val original = if (shuffled) {
            restoreOriginalOrder(items, AppSettings.shuffleOriginalOrder(context))
        } else {
            null
        }
        val savedPosition = if (player.playbackState == Player.STATE_ENDED) {
            0L
        } else {
            player.currentPosition.coerceAtLeast(0L)
        }
        AppSettings.setLastQueue(
            context,
            QueueSnapshot(
                items = items,
                currentIndex = index,
                positionMs = savedPosition,
                shuffled = shuffled,
                originalOrder = original,
                repeatMode = AppSettings.repeatMode(context),
                circularQueue = AppSettings.circularQueue(context),
            ),
        )
    }

    /** Saves one last time and stops watching when the service is destroyed. */
    fun release() {
        if (released) return
        save()
        released = true
        ticker.cancel()
        player.removeListener(listener)
    }

    private companion object {
        /** How often the position is saved while music plays. */
        const val TICK_MS = 5_000L
    }
}
