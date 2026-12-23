package dev.moh23rd.glassplayer.playback

/** The play/pause fade length used until the listener picks another one. */
const val DEFAULT_PLAY_PAUSE_FADE_MS = 100

/** The longest play/pause fade the app accepts. */
const val MAX_PLAY_PAUSE_FADE_MS = 2_000

/** The fade lengths offered in Settings, in milliseconds. Zero turns the fade off. */
val PLAY_PAUSE_FADE_OPTIONS_MS: List<Int> = listOf(0, 100, 250, 500, 1_000)

/** Clamps a saved or typed fade length to 0 through 2000 milliseconds. */
fun sanitizePlayPauseFadeMs(ms: Int): Int = ms.coerceIn(0, MAX_PLAY_PAUSE_FADE_MS)

/**
 * The volume partway through a play/pause fade. The volume moves in a straight
 * line from [startVolume] to [targetVolume] over [durationMs].
 */
fun playPauseFadeVolume(
    startVolume: Float,
    targetVolume: Float,
    elapsedMs: Long,
    durationMs: Long,
): Float {
    if (durationMs <= 0L) return targetVolume
    val progress = (elapsedMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    return startVolume + (targetVolume - startVolume) * progress
}

/** How a fade length reads in Settings: "Off", "100 ms" or "1 s". */
fun playPauseFadeLabel(ms: Int): String {
    val value = sanitizePlayPauseFadeMs(ms)
    return when {
        value == 0 -> "Off"
        value % 1_000 == 0 -> "${value / 1_000} s"
        else -> "$value ms"
    }
}
