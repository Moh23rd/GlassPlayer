package app.phonokeep.player.sleep

/** The quick countdown lengths, in minutes, offered in the sleep timer sheet. */
val SLEEP_PRESET_MINUTES: List<Int> = listOf(5, 15, 30, 60)

/** The countdown length the sleep timer sheet opens with, in minutes. */
const val SLEEP_DEFAULT_MINUTES = 30

/** How many minutes the "+5 min" button adds to a countdown. */
const val SLEEP_ADD_MINUTES = 5

/** The longest countdown a sleeper can set: 24 hours. */
const val SLEEP_MAX_MINUTES = 24 * 60

/** How long the optional fade-out takes when a countdown reaches zero. */
const val SLEEP_FADE_DURATION_MS = 10_000L

private const val MINUTE_MS = 60_000L
private const val MAX_MS = SLEEP_MAX_MINUTES * MINUTE_MS

/**
 * The sleep timer's state. All times are based on the monotonic
 * [android.os.SystemClock.elapsedRealtime] clock, so wall-clock changes do not
 * move a running timer.
 *
 * - [Off]: no timer is set.
 * - [Countdown]: a running or paused countdown; see [Running] and [Paused].
 * - [EndOfTrack]: playback stops when the track with [trackId] ends.
 * - [Fading]: a countdown has ended and the volume is fading out until
 *   [endsAtElapsedMs]; playback pauses when the fade finishes.
 */
sealed interface SleepTimerState {
    data object Off : SleepTimerState

    sealed interface Countdown : SleepTimerState {
        val totalMs: Long
    }

    data class Running(
        override val totalMs: Long,
        val endsAtElapsedMs: Long,
    ) : Countdown

    data class Paused(
        override val totalMs: Long,
        val remainingMs: Long,
    ) : Countdown

    data class EndOfTrack(val trackId: String) : SleepTimerState

    data class Fading(val endsAtElapsedMs: Long) : SleepTimerState
}

/** The countdown length for [minutes], clamped to 1 minute through 24 hours. */
fun sleepTimerDurationMs(minutes: Int): Long =
    minutes.coerceIn(1, SLEEP_MAX_MINUTES) * MINUTE_MS

/**
 * The chosen countdown length as words for the sleep timer sheet: "45 min"
 * below one hour, and "1 h 05 min" from one hour up. The value is clamped to
 * the allowed range.
 */
fun sleepDurationLabel(minutes: Int): String {
    val clean = minutes.coerceIn(1, SLEEP_MAX_MINUTES)
    val hours = clean / 60
    val mins = clean % 60
    return if (hours == 0) "$clean min" else "$hours h ${mins.toString().padStart(2, '0')} min"
}

/**
 * The timer state after a running countdown reaches zero. With
 * [extendToEndOfSong] on and music playing, the timer does not pause at once:
 * it waits for the current song to end ([SleepTimerState.EndOfTrack]). In every
 * other case the countdown is over ([SleepTimerState.Off]).
 */
fun sleepTimerAfterCountdown(
    extendToEndOfSong: Boolean,
    playing: Boolean,
    currentTrackId: String?,
): SleepTimerState {
    val trackId = currentTrackId?.takeIf { it.isNotBlank() }
    return if (extendToEndOfSong && playing && trackId != null) {
        SleepTimerState.EndOfTrack(trackId)
    } else {
        SleepTimerState.Off
    }
}

/** Starts a fresh countdown of [minutes] at [nowElapsedMs]. */
fun startSleepCountdown(minutes: Int, nowElapsedMs: Long): SleepTimerState.Running {
    val durationMs = sleepTimerDurationMs(minutes)
    return SleepTimerState.Running(totalMs = durationMs, endsAtElapsedMs = nowElapsedMs + durationMs)
}

/**
 * Milliseconds left on a countdown at [nowElapsedMs], never below zero.
 * Returns null for states that are not a countdown.
 */
fun sleepCountdownRemainingMs(state: SleepTimerState, nowElapsedMs: Long): Long? = when (state) {
    is SleepTimerState.Running -> (state.endsAtElapsedMs - nowElapsedMs).coerceAtLeast(0L)
    is SleepTimerState.Paused -> state.remainingMs.coerceAtLeast(0L)
    else -> null
}

/** Freezes the time left on a running countdown. Playback is not touched. */
fun pauseSleepCountdown(state: SleepTimerState, nowElapsedMs: Long): SleepTimerState = when (state) {
    is SleepTimerState.Running -> SleepTimerState.Paused(
        totalMs = state.totalMs,
        remainingMs = (state.endsAtElapsedMs - nowElapsedMs).coerceAtLeast(0L),
    )
    else -> state
}

/** Continues a paused countdown from the time it had left. */
fun resumeSleepCountdown(state: SleepTimerState, nowElapsedMs: Long): SleepTimerState = when (state) {
    is SleepTimerState.Paused -> SleepTimerState.Running(
        totalMs = state.totalMs,
        endsAtElapsedMs = nowElapsedMs + state.remainingMs.coerceAtLeast(0L),
    )
    else -> state
}

/**
 * Adds [minutes] to a running or paused countdown. The remaining time and the
 * total time stop at 24 hours. Other states and non-positive minutes are
 * returned unchanged.
 */
fun extendSleepCountdown(state: SleepTimerState, minutes: Int, nowElapsedMs: Long): SleepTimerState {
    if (minutes <= 0) return state
    val extraMs = minutes.coerceAtMost(SLEEP_MAX_MINUTES) * MINUTE_MS
    return when (state) {
        is SleepTimerState.Running -> {
            val remainingMs = (state.endsAtElapsedMs - nowElapsedMs).coerceAtLeast(0L)
            val nextRemainingMs = (remainingMs + extraMs).coerceAtMost(MAX_MS)
            state.copy(
                totalMs = (state.totalMs + extraMs).coerceAtMost(MAX_MS),
                endsAtElapsedMs = nowElapsedMs + nextRemainingMs,
            )
        }
        is SleepTimerState.Paused -> state.copy(
            totalMs = (state.totalMs + extraMs).coerceAtMost(MAX_MS),
            remainingMs = (state.remainingMs + extraMs).coerceAtMost(MAX_MS),
        )
        else -> state
    }
}

// --- saved countdown --------------------------------------------------------

/**
 * A countdown saved in settings so it survives the playback service stopping.
 * The live countdown runs on the monotonic elapsed-realtime clock. While
 * running, [endWallMs] is its end on the wall clock ([System.currentTimeMillis]),
 * which also holds across a reboot; while paused, [remainingMs] is the time left.
 */
data class SavedSleepCountdown(
    val totalMs: Long,
    val endWallMs: Long? = null,
    val remainingMs: Long? = null,
    /** True when the timer waits for the current song to end instead of pausing at once. */
    val extendToEndOfSong: Boolean = false,
)

/**
 * The saved copy of [countdown] at [nowElapsedMs] / [nowWallMs]. Null when the
 * countdown has no time left, so an expired timer is not saved.
 */
fun toSavedSleepCountdown(
    countdown: SleepTimerState.Countdown,
    nowElapsedMs: Long,
    nowWallMs: Long,
    extendToEndOfSong: Boolean = false,
): SavedSleepCountdown? = when (countdown) {
    is SleepTimerState.Running -> {
        val remainingMs = (countdown.endsAtElapsedMs - nowElapsedMs).coerceAtLeast(0L)
        if (remainingMs <= 0L) {
            null
        } else {
            SavedSleepCountdown(
                totalMs = countdown.totalMs,
                endWallMs = nowWallMs + remainingMs,
                extendToEndOfSong = extendToEndOfSong,
            )
        }
    }
    is SleepTimerState.Paused -> {
        val remainingMs = countdown.remainingMs.coerceAtLeast(0L)
        if (remainingMs <= 0L) {
            null
        } else {
            SavedSleepCountdown(
                totalMs = countdown.totalMs,
                remainingMs = remainingMs,
                extendToEndOfSong = extendToEndOfSong,
            )
        }
    }
}

/**
 * The live countdown for [saved] at [nowElapsedMs] / [nowWallMs], or null when
 * its time is over.
 */
fun restoreSleepCountdown(
    saved: SavedSleepCountdown,
    nowElapsedMs: Long,
    nowWallMs: Long,
): SleepTimerState.Countdown? {
    val endWallMs = saved.endWallMs
    val remainingMs = when {
        endWallMs != null -> endWallMs - nowWallMs
        saved.remainingMs != null -> saved.remainingMs
        else -> 0L
    }
    if (remainingMs <= 0L) return null
    return if (endWallMs != null) {
        SleepTimerState.Running(totalMs = saved.totalMs, endsAtElapsedMs = nowElapsedMs + remainingMs)
    } else {
        SleepTimerState.Paused(totalMs = saved.totalMs, remainingMs = remainingMs)
    }
}

/**
 * The timer to show while the playback service may not be running: the live
 * timer when there is one, else the saved countdown restored at the given
 * clocks. Off when no timer is set or the saved one has ended.
 */
fun displayedSleepTimer(
    live: SleepTimerState,
    saved: SavedSleepCountdown?,
    nowElapsedMs: Long,
    nowWallMs: Long,
): SleepTimerState {
    if (live != SleepTimerState.Off) return live
    if (saved == null) return SleepTimerState.Off
    return restoreSleepCountdown(saved, nowElapsedMs, nowWallMs) ?: SleepTimerState.Off
}

/**
 * Saves a countdown as text: "r:totalMs:endWallMs" while running,
 * "p:totalMs:remainingMs" while paused. ":1" is added when the timer waits
 * for the end of the current song instead of pausing at once.
 */
fun encodeSavedSleepCountdown(saved: SavedSleepCountdown): String {
    val kind = if (saved.endWallMs != null) "r" else "p"
    val timeMs = saved.endWallMs ?: saved.remainingMs ?: 0L
    val text = "$kind:${saved.totalMs}:$timeMs"
    return if (saved.extendToEndOfSong) "$text:1" else text
}

/** Reads a countdown written by [encodeSavedSleepCountdown]; null when the text is missing or broken. */
fun decodeSavedSleepCountdown(text: String?): SavedSleepCountdown? {
    val parts = text?.split(":") ?: return null
    if (parts.size != 3 && parts.size != 4) return null
    val totalMs = parts[1].toLongOrNull() ?: return null
    val timeMs = parts[2].toLongOrNull() ?: return null
    if (totalMs <= 0L || timeMs < 0L) return null
    val extendToEndOfSong = when (parts.getOrNull(3)) {
        null, "0" -> false
        "1" -> true
        else -> return null
    }
    return when (parts[0]) {
        "r" -> SavedSleepCountdown(
            totalMs = totalMs,
            endWallMs = timeMs,
            remainingMs = null,
            extendToEndOfSong = extendToEndOfSong,
        )
        "p" -> SavedSleepCountdown(
            totalMs = totalMs,
            endWallMs = null,
            remainingMs = timeMs,
            extendToEndOfSong = extendToEndOfSong,
        )
        else -> null
    }
}

/**
 * Formats milliseconds left as "MM:SS", or "H:MM:SS" from one hour up.
 * Seconds are rounded up, so a timer that has just started shows its full
 * length and a timer shows "00:00" only when no time is left.
 */
fun formatSleepRemaining(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L) + 999L) / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        "$hours:${minutes.twoDigits()}:${seconds.twoDigits()}"
    } else {
        "${minutes.twoDigits()}:${seconds.twoDigits()}"
    }
}

/**
 * The playback volume for a fade that has run for [elapsedMs] of [durationMs].
 * The fade goes from 1 (full volume) down to 0 in a straight line.
 */
fun sleepFadeVolume(elapsedMs: Long, durationMs: Long = SLEEP_FADE_DURATION_MS): Float {
    if (durationMs <= 0L) return 0f
    val progress = (elapsedMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    return 1f - progress
}

/**
 * What the player's sleep timer bar shows for [state] at [nowElapsedMs]. Null when no
 * timer is set. [title] is the time left, or the end-of-song note when the timer stops
 * with the current song; [subtitle] names the timer and its state.
 */
data class SleepTimerBanner(
    val title: String,
    val subtitle: String,
    val paused: Boolean,
    val fading: Boolean,
    val canPause: Boolean,
    val canAddTime: Boolean,
)

/** The bar text for [state] at [nowElapsedMs]; null when the timer is off. */
fun sleepTimerBanner(state: SleepTimerState, nowElapsedMs: Long): SleepTimerBanner? = when (state) {
    SleepTimerState.Off -> null
    is SleepTimerState.Running -> SleepTimerBanner(
        title = formatSleepRemaining((state.endsAtElapsedMs - nowElapsedMs).coerceAtLeast(0L)),
        subtitle = "Sleep timer",
        paused = false,
        fading = false,
        canPause = true,
        canAddTime = true,
    )
    is SleepTimerState.Paused -> SleepTimerBanner(
        title = formatSleepRemaining(state.remainingMs),
        subtitle = "Sleep timer · Paused",
        paused = true,
        fading = false,
        canPause = true,
        canAddTime = true,
    )
    is SleepTimerState.EndOfTrack -> SleepTimerBanner(
        title = "End of current song",
        subtitle = "Sleep timer",
        paused = false,
        fading = false,
        canPause = false,
        canAddTime = false,
    )
    is SleepTimerState.Fading -> SleepTimerBanner(
        title = formatSleepRemaining((state.endsAtElapsedMs - nowElapsedMs).coerceAtLeast(0L)),
        subtitle = "Sleep timer · Fading out",
        paused = false,
        fading = true,
        canPause = false,
        canAddTime = false,
    )
}

private fun Long.twoDigits(): String = toString().padStart(2, '0')
