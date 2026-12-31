package app.phonokeep.player.playback

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import app.phonokeep.player.data.Track
import app.phonokeep.player.player.LONG_TRACK_START_SLACK_MS
import app.phonokeep.player.player.LongTrackSession
import app.phonokeep.player.player.TrackMediaItem
import app.phonokeep.player.player.resumePositionFor
import app.phonokeep.player.settings.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Remembers the playback position of long tracks: mixes, audiobooks and other
 * songs of 15 minutes or more (see LongTrackSession). A long track resumes
 * where the listener left it, even when another song played in between; its
 * saved position is cleared when the track ends.
 *
 * The keeper watches the service's player, so it works with the app closed and
 * for every way playback starts (notification, lock screen, headphones, widget,
 * Quick Settings tile, car and voice). The position is saved when the track is
 * paused, seeked, left or ends, and every few seconds while it plays; it is
 * kept in the app settings by track id.
 *
 * A track that starts at its top (a new song, a row tap or an automatic change)
 * gets the saved position as soon as the player reports it. A track started at
 * an explicit position (a restored last queue or a car request) keeps that
 * position. The seek goes through [seekTo], which in PlaybackService is
 * [CrossfadePlayer.seekInFade], so a resume into a track that is fading in does
 * not cut the crossfade short.
 */
class LongTrackKeeper(
    context: Context,
    private val player: Player,
    scope: CoroutineScope,
    private val seekTo: (Long) -> Unit = player::seekTo,
    private val clock: () -> Long = SystemClock::elapsedRealtime,
) {
    private val context = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val session = LongTrackSession(AppSettings.longTrackPositions(this.context))
    private var released = false
    private var lastSavedAtMs = 0L

    private val listener = object : Player.Listener {
        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int,
        ) {
            if (!released) recording { onDiscontinuity(oldPosition, newPosition, reason) }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (!released) recording { onTransition(mediaItem, reason) }
        }

        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            if (!released) recording { syncCurrent() }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (released || playbackState != Player.STATE_ENDED) return
            recording {
                val track = currentTrack() ?: return@recording
                if (session.active?.trackId != track.id) session.focus(track.id, track.durationMs, 0L)
                session.ended()
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (released || isPlaying) return
            // A pause (or a buffer stall): save the exact place at once.
            recording {
                syncCurrent()
                val track = currentTrack()
                if (track != null && session.active?.trackId == track.id) {
                    session.tracked(player.currentPosition)
                    session.save()
                }
            }
        }
    }

    private val ticker: Job = scope.launch {
        while (isActive) {
            delay(TICK_MS)
            if (!released) recording { tick() }
        }
    }

    init {
        val track = currentTrack()
        if (track != null) {
            val resume = session.started(track.id, track.durationMs, player.currentPosition)
            if (resume != null) postResume(track.id, resume)
        }
        player.addListener(listener)
    }

    /**
     * Runs [block]; when the saved positions changed, writes them to the
     * settings and starts the save wait of the ticker again.
     */
    private inline fun <T> recording(block: () -> T): T {
        val before = session.positions
        val result = block()
        if (session.positions !== before) {
            AppSettings.setLongTrackPositions(context, session.positions)
            lastSavedAtMs = clock()
        }
        return result
    }

    /** The player moved its position: a seek, Repeat One, a rebuilt queue or another song. */
    @OptIn(UnstableApi::class)
    private fun onDiscontinuity(old: Player.PositionInfo, new: Player.PositionInfo, reason: Int) {
        val oldItem = old.mediaItem
        val newItem = new.mediaItem
        val oldTrack = oldItem?.let(TrackMediaItem::toTrack)
        val newTrack = newItem?.let(TrackMediaItem::toTrack)
        val newPosition = new.positionMs.coerceAtLeast(0L)
        if (oldTrack?.id != newTrack?.id) {
            // Another song (or no song) became current.
            if (oldTrack != null) {
                if (reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION) {
                    // The old track ended (a crossfade into the next song counts too).
                    session.remember(oldTrack.id, oldTrack.durationMs, oldTrack.durationMs)
                } else {
                    val leftAt = old.positionMs.coerceAtLeast(0L)
                    val tracked = session.active?.takeIf { it.trackId == oldTrack.id }?.positionMs ?: 0L
                    val at = if (leftAt > 0L) leftAt else tracked
                    if (at > 0L) session.remember(oldTrack.id, oldTrack.durationMs, at)
                }
            }
            if (newTrack == null) {
                session.clearActive()
            } else {
                val resume = session.started(newTrack.id, newTrack.durationMs, newPosition)
                if (resume != null) postResume(newTrack.id, resume)
            }
            return
        }
        val track = newTrack ?: oldTrack ?: return
        if (reason == Player.DISCONTINUITY_REASON_REMOVE) {
            // The queue was replaced or rebuilt around the same song (for example
            // when the song's row is tapped in the library). A start from the top
            // resumes the saved place, as a new song does.
            restartOrResume(track, newPosition)
            return
        }
        if (reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION) {
            // The track ended and the next play is another copy of the same song
            // (for example a crossfade between two copies): the old play is over.
            session.remember(track.id, track.durationMs, track.durationMs)
            session.focus(track.id, track.durationMs, newPosition)
            return
        }
        // The same media item: a seek, or Repeat One starting over. The top and
        // the end clear the saved place; any other position is saved.
        if (session.active?.trackId != track.id) session.focus(track.id, track.durationMs, newPosition)
        session.moved(newPosition)
    }

    /** The player moved to another item (or its queue changed its current item). */
    private fun onTransition(mediaItem: MediaItem?, reason: Int) {
        val newTrack = mediaItem?.let(TrackMediaItem::toTrack)
        val active = session.active
        val sameTrack = active != null && active.trackId == newTrack?.id
        if (active != null && !sameTrack) {
            val ended = reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ||
                reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT
            session.left(ended = ended)
            if (newTrack == null) {
                session.clearActive()
            } else {
                startNew(newTrack)
            }
            return
        }
        if (sameTrack && newTrack != null) {
            when (reason) {
                Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT -> {
                    // Repeat One started the song again from the top.
                    session.left(ended = true)
                    session.focus(newTrack.id, newTrack.durationMs, 0L)
                }
                Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED -> {
                    // A new queue can hold the same song as its current one; a start
                    // from the top (a row tap) resumes the saved place.
                    restartOrResume(newTrack, player.currentPosition)
                }
            }
            return
        }
        if (newTrack != null) startNew(newTrack)
    }

    /** [track] became the current song at the player's current position. */
    private fun startNew(track: Track) {
        val start = player.currentPosition.coerceAtLeast(0L)
        val resume = session.started(track.id, track.durationMs, start)
        if (resume != null) postResume(track.id, resume)
    }

    /**
     * The current track was set again at [positionMs] (a rebuilt queue or a
     * row tap). A start from the top resumes the saved place; a start at an
     * explicit position is saved as where the track is now.
     */
    private fun restartOrResume(track: Track, positionMs: Long) {
        val at = positionMs.coerceAtLeast(0L)
        val previous = session.active?.takeIf { it.trackId == track.id }?.positionMs ?: 0L
        if (previous > 0L) session.remember(track.id, track.durationMs, previous)
        val resume = session.started(track.id, track.durationMs, at)
        if (resume != null) {
            postResume(track.id, resume)
        } else if (at > LONG_TRACK_START_SLACK_MS) {
            session.remember(track.id, track.durationMs, at)
        }
    }

    /**
     * Brings the active track in line with the player's current song when a
     * change came without a transition callback (a queue edit, a pause or a
     * tick). A song that is back at its top while it had played further is a
     * rebuilt queue and resumes its saved place.
     */
    private fun syncCurrent() {
        val track = currentTrack()
        val active = session.active
        if (track == null) {
            if (active != null) {
                session.left()
                session.clearActive()
            }
            return
        }
        if (active?.trackId == track.id) {
            val position = player.currentPosition.coerceAtLeast(0L)
            if (position <= LONG_TRACK_START_SLACK_MS && active.positionMs > LONG_TRACK_START_SLACK_MS) {
                restartOrResume(track, position)
            }
            return
        }
        if (active != null) session.left()
        startNew(track)
    }

    /** Saves the current track's place now and then while it plays. */
    private fun tick() {
        syncCurrent()
        val track = currentTrack() ?: return
        if (session.active?.trackId != track.id) return
        if (!player.playWhenReady && !player.isPlaying) return
        session.tracked(player.currentPosition)
        if (clock() - lastSavedAtMs >= SAVE_INTERVAL_MS) session.save()
    }

    /**
     * Seeks to the saved position of [trackId] after the player reports the
     * start, unless the song changed or already moved on. The seek goes
     * through [seekTo], which keeps a running crossfade going.
     */
    private fun postResume(trackId: Long, saved: Long) {
        mainHandler.post {
            if (released) return@post
            val current = currentTrack() ?: return@post
            if (current.id != trackId) return@post
            if (player.currentPosition > LONG_TRACK_START_SLACK_MS) return@post
            if (resumePositionFor(session.positions, current.id, current.durationMs) != saved) return@post
            seekTo(saved)
        }
    }

    /** The song the player holds now, or null when the queue is empty. */
    private fun currentTrack(): Track? = player.currentMediaItem?.let(TrackMediaItem::toTrack)

    /** Saves one last time and stops watching when the service is destroyed. */
    fun release() {
        if (released) return
        recording {
            val track = currentTrack()
            if (track != null && session.active?.trackId == track.id) {
                session.tracked(player.currentPosition)
                session.save()
            } else if (session.active != null) {
                session.left()
            }
        }
        released = true
        ticker.cancel()
        player.removeListener(listener)
        mainHandler.removeCallbacksAndMessages(null)
    }

    private companion object {
        /** How often the ticker looks at the player. */
        const val TICK_MS = 1_000L

        /** How often a playing long track's position is written. */
        const val SAVE_INTERVAL_MS = 5_000L
    }
}
