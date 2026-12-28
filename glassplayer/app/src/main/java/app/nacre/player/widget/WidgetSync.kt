package app.nacre.player.widget

import android.content.Context
import android.graphics.Bitmap
import androidx.media3.common.C
import androidx.media3.common.Player
import app.nacre.player.player.TrackMediaItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Keeps the home screen widget in step with [player] inside PlaybackService.
 *
 * Every change of song, queue, play state or position publishes a fresh
 * [WidgetSnapshot] to the widget at once; the cover follows from a background
 * read. While music plays, a one-second tick moves only the progress line.
 * When the service goes away the last song stays on the card, shown as paused.
 */
class WidgetSync(
    context: Context,
    private val player: Player,
    private val scope: CoroutineScope,
    private val loadCover: (String) -> Bitmap?,
) {
    private val context = context.applicationContext
    private var coverTrackId = -1L
    private var cover: Bitmap? = null
    private var coverJob: Job? = null
    private var released = false
    private var lastSnapshot: WidgetSnapshot? = null

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            if (events.containsAny(
                    Player.EVENT_TIMELINE_CHANGED,
                    Player.EVENT_MEDIA_ITEM_TRANSITION,
                    Player.EVENT_PLAYBACK_STATE_CHANGED,
                    Player.EVENT_PLAY_WHEN_READY_CHANGED,
                    Player.EVENT_IS_PLAYING_CHANGED,
                    Player.EVENT_POSITION_DISCONTINUITY,
                )
            ) {
                publish()
            }
        }
    }

    private val ticker: Job = scope.launch {
        while (isActive) {
            delay(1_000L)
            if (!released && player.isPlaying) {
                NowPlayingWidget.updateProgress(context, player.currentPosition, durationOf())
            }
        }
    }

    init {
        player.addListener(listener)
        // A service that starts empty (the widget woke it to play the last queue) keeps the
        // saved card until the queue is really there, so the card never flashes idle.
        if (player.currentMediaItem != null) publish()
    }

    private fun durationOf(): Long {
        val reported = player.duration
        if (reported != C.TIME_UNSET && reported > 0L) return reported
        return player.currentMediaItem?.let { TrackMediaItem.toTrack(it) }?.durationMs ?: 0L
    }

    private fun snapshotOf(): WidgetSnapshot {
        val track = player.currentMediaItem?.let { TrackMediaItem.toTrack(it) } ?: return WidgetSnapshot()
        val ended = player.playbackState == Player.STATE_ENDED
        // The songs right after the current one, for the queue in the tall widget.
        val upNext = if (ended) {
            emptyList()
        } else {
            buildList {
                val count = player.mediaItemCount
                val from = player.currentMediaItemIndex + 1
                if (from in 0 until count) {
                    for (i in from until minOf(count, from + WIDGET_UP_NEXT_MAX)) {
                        val next = TrackMediaItem.toTrack(player.getMediaItemAt(i)) ?: continue
                        add(WidgetUpNext(widgetTitleLabel(next.title), widgetArtistLabel(next.artist), next.uri, i))
                    }
                }
            }
        }
        return WidgetSnapshot(
            trackId = track.id,
            title = track.title,
            artist = track.artist,
            uri = track.uri,
            isPlaying = player.playWhenReady && !ended,
            hasTrack = true,
            durationMs = durationOf(),
            positionMs = if (ended) 0L else player.currentPosition.coerceAtLeast(0L),
            upNext = upNext,
        )
    }

    /** Reads the player and pushes the current state to the widget. */
    fun publish() {
        if (released) return
        val snapshot = snapshotOf()
        lastSnapshot = snapshot
        NowPlayingWidget.saveSnapshot(context, snapshot)
        if (!snapshot.hasTrack) {
            coverTrackId = -1L
            cover = null
            coverJob?.cancel()
            NowPlayingWidget.updateAll(context, snapshot, null)
            return
        }
        if (snapshot.trackId != coverTrackId) {
            // Show the new song's text and controls first; the cover follows from disk.
            coverTrackId = snapshot.trackId
            cover = null
            NowPlayingWidget.updateAll(context, snapshot, null)
            coverJob?.cancel()
            val uri = snapshot.uri
            val trackId = snapshot.trackId
            coverJob = scope.launch {
                val bitmap = withContext(Dispatchers.IO) { runCatching { loadCover(uri) }.getOrNull() }
                if (released || coverTrackId != trackId) return@launch
                cover = bitmap
                lastSnapshot?.let { NowPlayingWidget.updateAll(context, it, bitmap) }
            }
        } else {
            NowPlayingWidget.updateAll(context, snapshot, cover)
        }
        NowPlayingWidget.updateProgress(context, snapshot.positionMs, snapshot.durationMs)
    }

    /** Stops watching the player, leaving the last song on the card as paused. */
    fun release() {
        if (released) return
        released = true
        player.removeListener(listener)
        ticker.cancel()
        coverJob?.cancel()
        val snapshot = lastSnapshot ?: return
        val stopped = snapshot.copy(
            isPlaying = false,
            positionMs = if (player.playbackState == Player.STATE_ENDED) 0L else player.currentPosition.coerceAtLeast(0L),
            upNext = emptyList(),
        )
        NowPlayingWidget.saveSnapshot(context, stopped)
        // Keep the cover the card already has, so a paused card still shows the song's art.
        NowPlayingWidget.updateAll(context, stopped, cover)
    }
}
