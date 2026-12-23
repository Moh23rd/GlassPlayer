package dev.moh23rd.glassplayer.playback

import dev.moh23rd.glassplayer.data.Track
import java.util.Locale
import kotlin.math.round

// --- Previous button --------------------------------------------------------

/** How the Previous button behaves. */
enum class PreviousButtonMode {
    /** After the first few seconds Previous restarts the current song; press again to go back. */
    RestartTrack,

    /** Previous always goes to the song before. */
    PreviousTrack,
}

/** The switches that change how the player handles a skip. */
data class PlaybackToolsConfig(
    val previousButtonMode: PreviousButtonMode = PreviousButtonMode.RestartTrack,
    val autoPlayOnSkip: Boolean = true,
)

/** Pressing Previous after this long into a song restarts it in [PreviousButtonMode.RestartTrack]. */
const val PREVIOUS_RESTART_THRESHOLD_MS = 3_000L

/** What a press of Previous does right now. */
enum class PreviousAction { RestartTrack, PreviousTrack }

/**
 * Decides whether the Previous button restarts the current song or goes back
 * to the song before. In [PreviousButtonMode.RestartTrack] a press past
 * [thresholdMs] restarts the song; a press within the first [thresholdMs] goes
 * back. [PreviousButtonMode.PreviousTrack] always goes back.
 */
fun previousAction(
    mode: PreviousButtonMode,
    positionMs: Long,
    thresholdMs: Long = PREVIOUS_RESTART_THRESHOLD_MS,
): PreviousAction = when (mode) {
    PreviousButtonMode.PreviousTrack -> PreviousAction.PreviousTrack
    PreviousButtonMode.RestartTrack -> if (positionMs > thresholdMs) {
        PreviousAction.RestartTrack
    } else {
        PreviousAction.PreviousTrack
    }
}

/** A Previous button choice as it reads in Settings. */
fun previousButtonLabel(mode: PreviousButtonMode): String = when (mode) {
    PreviousButtonMode.RestartTrack -> "Restart track"
    PreviousButtonMode.PreviousTrack -> "Previous track"
}

/**
 * Whether a Next or Previous press should start playback. With auto-play on
 * skip the press starts playback even while paused; with it off a skip while
 * paused leaves the player paused, and a skip while playing keeps playing.
 */
fun shouldPlayAfterSkip(autoPlayOnSkip: Boolean, playWhenReady: Boolean): Boolean =
    autoPlayOnSkip || playWhenReady

// --- Playback speed ----------------------------------------------------------

/** Slowest playback speed. */
const val MIN_PLAYBACK_SPEED = 0.25f

/** Fastest playback speed. */
const val MAX_PLAYBACK_SPEED = 3.0f

/** Playback speeds move in steps of 0.05x. */
const val PLAYBACK_SPEED_STEP = 0.05f

/** The normal speed. */
const val DEFAULT_PLAYBACK_SPEED = 1.0f

/** The speed choices offered as presets in the speed sheet. */
val PLAYBACK_SPEED_PRESETS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f, 2.5f, 3.0f)

/**
 * Clamps [speed] to 0.25x..3x and snaps it to the nearest 0.05 step. A NaN
 * speed becomes the normal 1x.
 */
fun sanitizePlaybackSpeed(speed: Float): Float {
    if (speed.isNaN()) return DEFAULT_PLAYBACK_SPEED
    val min = MIN_PLAYBACK_SPEED.toDouble()
    val max = MAX_PLAYBACK_SPEED.toDouble()
    val clamped = speed.toDouble().coerceIn(min, max)
    val steps = round((clamped - min) / PLAYBACK_SPEED_STEP.toDouble())
    val snapped = min + steps * PLAYBACK_SPEED_STEP.toDouble()
    return (round(snapped * 100.0) / 100.0).toFloat().coerceIn(MIN_PLAYBACK_SPEED, MAX_PLAYBACK_SPEED)
}

/**
 * Reads a typed speed such as "1.25", "1,25" or "2x". Returns null when the
 * text is not a number in 0.25..3. A value between two steps snaps to the
 * nearest 0.05 step.
 */
fun parsePlaybackSpeed(text: String): Float? {
    var cleaned = text.trim()
    if (cleaned.endsWith("x", ignoreCase = true)) cleaned = cleaned.dropLast(1).trim()
    cleaned = cleaned.replace(',', '.')
    if (cleaned.isEmpty()) return null
    val value = cleaned.toFloatOrNull() ?: return null
    if (value.isNaN() || value.isInfinite()) return null
    if (value < MIN_PLAYBACK_SPEED || value > MAX_PLAYBACK_SPEED) return null
    return sanitizePlaybackSpeed(value)
}

/** A speed as it reads in the speed sheet: "1x", "1.25x", "0.75x". */
fun playbackSpeedLabel(speed: Float): String {
    val clean = sanitizePlaybackSpeed(speed)
    val number = if (clean == clean.toInt().toFloat()) {
        clean.toInt().toString()
    } else {
        String.format(Locale.US, "%.2f", clean).trimEnd('0').trimEnd('.')
    }
    return "${number}x"
}

// --- A-B repeat ---------------------------------------------------------------

/** The shortest allowed A-B loop: B must be at least this far after A. */
const val MIN_AB_REPEAT_GAP_MS = 500L

/**
 * The A-B repeat marks for the current song. [startMs] is A; [endMs] is B and
 * is set only once A exists and B is at least [MIN_AB_REPEAT_GAP_MS] after A.
 * An empty state means A-B repeat is off.
 */
data class ABRepeatState(
    val startMs: Long? = null,
    val endMs: Long? = null,
) {
    /** True when A is set and B is still missing. */
    val hasStart: Boolean get() = startMs != null && endMs == null

    /** True when both marks are set and playback loops between them. */
    val isLooping: Boolean get() = startMs != null && endMs != null
}

/** Sets A at [positionMs] and drops any earlier B. */
fun abRepeatSetStart(positionMs: Long): ABRepeatState =
    ABRepeatState(startMs = positionMs.coerceAtLeast(0L))

/**
 * Sets B at [positionMs] when A is set and [positionMs] is at least 500 ms
 * after A. Otherwise the state does not change. [durationMs], when known,
 * clamps B to the end of the song.
 */
fun abRepeatSetEnd(state: ABRepeatState, positionMs: Long, durationMs: Long = 0L): ABRepeatState {
    val start = state.startMs ?: return state
    val end = if (durationMs > 0L) positionMs.coerceIn(0L, durationMs) else positionMs.coerceAtLeast(0L)
    if (end - start < MIN_AB_REPEAT_GAP_MS) return state
    return ABRepeatState(startMs = start, endMs = end)
}

/**
 * The position to jump back to when the song reaches B, or null when the
 * loop is not active or [positionMs] is still before B.
 */
fun abRepeatLoopTarget(state: ABRepeatState, positionMs: Long): Long? {
    val start = state.startMs ?: return null
    val end = state.endMs ?: return null
    return if (positionMs >= end) start else null
}

// --- Queue history --------------------------------------------------------------

/** Most played songs the queue history keeps. */
const val MAX_QUEUE_HISTORY = 50

/**
 * Adds [track] to the played history (oldest first) and returns the new list.
 * Only the newest [limit] songs are kept. Playing the same song again right
 * away does not add a second copy.
 */
fun addToHistory(history: List<Track>, track: Track, limit: Int = MAX_QUEUE_HISTORY): List<Track> {
    if (limit <= 0) return emptyList()
    val base = if (history.lastOrNull()?.id == track.id) history.dropLast(1) else history
    return (base + track).takeLast(limit)
}

/** Removes every entry with [trackId] from the history. Used when a song is removed from the queue. */
fun removeFromHistory(history: List<Track>, trackId: Long): List<Track> =
    history.filterNot { it.id == trackId }
