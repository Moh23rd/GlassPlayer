package app.phonokeep.player.player

/**
 * Rules for remembering the playback position of long tracks: mixes,
 * audiobooks and other tracks of 15 minutes or more.
 *
 * The app saves the position of each long track while it plays, resumes the
 * track there the next time it starts (also after another song played), and
 * clears the saved position when the track reaches its end. Short tracks keep
 * no position of their own; the last queue restores them as before.
 *
 * Plain Kotlin, so the rules are unit tested on the JVM. The saved text lives
 * in the app settings, and LongTrackKeeper in PlaybackService does the saving
 * and resuming while the player runs, through [LongTrackSession].
 */

/** Tracks at least this long (15 minutes) keep their own playback position. */
const val LONG_TRACK_MIN_MS = 15L * 60L * 1000L

/** A position this close to the end of a track counts as the end, so it is not saved. */
const val LONG_TRACK_END_GAP_MS = 5_000L

/**
 * A start this close to the top of a track still counts as "from the top" and
 * resumes the saved position. The player may report a few milliseconds of
 * progress when a song starts.
 */
const val LONG_TRACK_START_SLACK_MS = 1_000L

/** True when a track of [durationMs] is long enough to keep a saved playback position. */
fun isLongTrack(durationMs: Long): Boolean = durationMs >= LONG_TRACK_MIN_MS

/**
 * The position playback starts from for the track [trackId] of length
 * [durationMs], given the saved [positions]: the saved position for a long
 * track. Zero when nothing is saved, the track is short, or the saved position
 * is at or near the end.
 */
fun resumePositionFor(positions: Map<Long, Long>, trackId: Long, durationMs: Long): Long {
    if (!isLongTrack(durationMs)) return 0L
    val saved = positions[trackId] ?: return 0L
    return if (isSavedPosition(saved, durationMs)) saved else 0L
}

/**
 * The saved [positions] after playback of the track [trackId] (length
 * [durationMs]) is at [positionMs]. A long track's position is stored so the
 * track resumes there later. Position zero, a position at or near the end and
 * any position of a short track remove the entry instead. The same map comes
 * back when nothing changes.
 */
fun withLongTrackPosition(
    positions: Map<Long, Long>,
    trackId: Long,
    positionMs: Long,
    durationMs: Long,
): Map<Long, Long> {
    if (!isLongTrack(durationMs)) return positions
    if (!isSavedPosition(positionMs, durationMs)) {
        if (trackId !in positions) return positions
        return positions - trackId
    }
    if (positions[trackId] == positionMs) return positions
    return positions + (trackId to positionMs)
}

/** True when [positionMs] is a real place to resume [durationMs] of a long track from. */
private fun isSavedPosition(positionMs: Long, durationMs: Long): Boolean =
    positionMs > 0L && positionMs < durationMs - LONG_TRACK_END_GAP_MS

/** The track the player holds now: its id, length and last known position, in ms. */
data class LongTrackActive(val trackId: Long, val durationMs: Long, val positionMs: Long)

/**
 * The long-track memory without Android: the saved positions and the track
 * the player holds now. LongTrackKeeper tells it what the player did, writes
 * [positions] to the settings when they change, and seeks when a start gives
 * a resume position.
 *
 * The track starts from its top (or within [LONG_TRACK_START_SLACK_MS] of it)
 * when it is a new start, a rebuilt queue (for example a row tap) or an
 * automatic change; that is when it resumes its saved position. A start at a
 * later position (a restored last queue or a car request) keeps that position.
 * A seek to the top, Repeat One and the end of a track clear the saved one.
 */
class LongTrackSession(initial: Map<Long, Long> = emptyMap()) {
    /** The saved positions by track id. Replaced, not edited, when one changes. */
    var positions: Map<Long, Long> = initial
        private set

    /** The track the player holds now, or null when nothing is timed. */
    var active: LongTrackActive? = null
        private set

    /** Makes [trackId] the active track without saving or resuming. */
    fun focus(trackId: Long, durationMs: Long, positionMs: Long) {
        active = LongTrackActive(trackId, durationMs, positionMs.coerceAtLeast(0L))
    }

    /**
     * [trackId] started at [startPositionMs] (0 from the top). Returns the
     * saved position to seek to when it is a long track with a saved position
     * and it started from the top; otherwise null.
     */
    fun started(trackId: Long, durationMs: Long, startPositionMs: Long): Long? {
        val start = startPositionMs.coerceAtLeast(0L)
        focus(trackId, durationMs, start)
        if (start > LONG_TRACK_START_SLACK_MS) return null
        return resumePositionFor(positions, trackId, durationMs).takeIf { it > 0L }
    }

    /**
     * The active track was left for another song, the queue changed or the
     * queue emptied. Its position is saved, unless [ended] is true (the track
     * reached its end) or the place was still its top (it never got going).
     */
    fun left(ended: Boolean = false, positionMs: Long? = null) {
        val track = active ?: return
        if (ended) {
            remember(track.trackId, track.durationMs, track.durationMs)
            return
        }
        val at = (positionMs ?: track.positionMs).coerceAtLeast(0L)
        if (at > 0L) remember(track.trackId, track.durationMs, at)
    }

    /** Saves [positionMs] for one track; zero and the end clear its entry instead. */
    fun remember(trackId: Long, durationMs: Long, positionMs: Long) {
        positions = withLongTrackPosition(positions, trackId, positionMs, durationMs)
    }

    /** The active track moved to [positionMs] by a seek: save it, or clear it at the top and the end. */
    fun moved(positionMs: Long) {
        val track = active ?: return
        val at = positionMs.coerceAtLeast(0L)
        active = track.copy(positionMs = at)
        remember(track.trackId, track.durationMs, at)
    }

    /** The active track is at [positionMs] without a seek (it played on, paused or buffered). */
    fun tracked(positionMs: Long) {
        val track = active ?: return
        active = track.copy(positionMs = positionMs.coerceAtLeast(0L))
    }

    /** Saves the active track's place, unless it is still at its top (not started yet). */
    fun save() {
        val track = active ?: return
        if (track.positionMs > 0L) remember(track.trackId, track.durationMs, track.positionMs)
    }

    /** The active track reached its end: its saved place is cleared. */
    fun ended() {
        val track = active ?: return
        active = track.copy(positionMs = 0L)
        remember(track.trackId, track.durationMs, track.durationMs)
    }

    /** Forgets the active track (the queue was cleared). */
    fun clearActive() {
        active = null
    }
}

/**
 * Writes the saved positions as plain text: one "trackId|positionMs" line per
 * long track, sorted by track id. An empty map gives an empty string.
 */
fun encodeLongTrackPositions(positions: Map<Long, Long>): String = positions.entries
    .filter { (id, position) -> id > 0L && position > 0L }
    .sortedBy { it.key }
    .joinToString("\n") { (id, position) -> "$id|$position" }

/** Reads the text written by [encodeLongTrackPositions]. Bad lines are skipped. */
fun decodeLongTrackPositions(text: String?): Map<Long, Long> {
    if (text.isNullOrBlank()) return emptyMap()
    val positions = LinkedHashMap<Long, Long>()
    text.lineSequence().forEach { line ->
        val parts = line.split('|')
        if (parts.size != 2) return@forEach
        val id = parts[0].trim().toLongOrNull() ?: return@forEach
        val position = parts[1].trim().toLongOrNull() ?: return@forEach
        if (id > 0L && position > 0L) positions[id] = position
    }
    return positions
}
