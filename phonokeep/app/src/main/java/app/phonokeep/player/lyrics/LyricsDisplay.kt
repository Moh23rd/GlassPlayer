package app.phonokeep.player.lyrics

import kotlin.math.abs
import kotlin.math.roundToInt

/** The smallest and largest lyric text size the sheet offers, as a factor of the normal size. */
const val LYRICS_TEXT_SCALE_MIN = 0.80f
const val LYRICS_TEXT_SCALE_MAX = 1.50f

/** The normal lyric text size factor and the step between the sheet's sizes. */
const val DEFAULT_LYRICS_TEXT_SCALE = 1.0f
const val LYRICS_TEXT_SCALE_STEP = 0.05f

/** One press of a delay button moves the lyrics by this much, in milliseconds. */
const val LYRICS_DELAY_STEP_MS = 100

/** The furthest a global or a per-song lyrics delay can go, in milliseconds. */
const val LYRICS_DELAY_MAX_MS = 5_000

/**
 * How the lyrics page looks and follows the song. Saved in the app settings
 * and read by the lyrics page, so a change in the lyrics settings sheet shows at once.
 */
data class LyricsDisplaySettings(
    /** Text size factor, [LYRICS_TEXT_SCALE_MIN] through [LYRICS_TEXT_SCALE_MAX]. */
    val textScale: Float = DEFAULT_LYRICS_TEXT_SCALE,
    /** True for bold lines; false for a lighter reading weight. */
    val bold: Boolean = true,
    /** True to line the lyrics up in the middle; false to keep them left aligned. */
    val centered: Boolean = false,
    /** Global delay in milliseconds: positive shows the lines later, negative earlier. */
    val delayMs: Int = 0,
    /** True to show the cover, blurred, behind the lyrics; false for a plain colour. */
    val backdropBlur: Boolean = true,
    /** True to scroll the lines along with the song. */
    val follow: Boolean = true,
    /** True to fill timed lyrics word by word, with a soft float as each word is sung. */
    val wordAnimation: Boolean = true,
)

/** Rounds [scale] to the sheet's 5% steps inside the allowed range. */
fun sanitizeLyricsTextScale(scale: Float): Float {
    if (scale.isNaN()) return DEFAULT_LYRICS_TEXT_SCALE
    val clamped = scale.coerceIn(LYRICS_TEXT_SCALE_MIN, LYRICS_TEXT_SCALE_MAX)
    val steps = ((clamped - LYRICS_TEXT_SCALE_MIN) / LYRICS_TEXT_SCALE_STEP).roundToInt()
    return (LYRICS_TEXT_SCALE_MIN + steps * LYRICS_TEXT_SCALE_STEP)
        .coerceIn(LYRICS_TEXT_SCALE_MIN, LYRICS_TEXT_SCALE_MAX)
}

/** The text size shown in the sheet, for example 100 for the normal size. */
fun lyricsTextPercent(scale: Float): Int = (sanitizeLyricsTextScale(scale) * 100f).roundToInt()

/** Where the text size sits on the sheet's slider: 0 for the smallest size, 1 for the largest. */
fun lyricsTextFraction(scale: Float): Float =
    ((sanitizeLyricsTextScale(scale) - LYRICS_TEXT_SCALE_MIN) / (LYRICS_TEXT_SCALE_MAX - LYRICS_TEXT_SCALE_MIN))
        .coerceIn(0f, 1f)

/** The snapped text size for a slider position from 0 to 1. */
fun lyricsTextScaleAt(fraction: Float): Float {
    if (fraction.isNaN()) return DEFAULT_LYRICS_TEXT_SCALE
    return sanitizeLyricsTextScale(LYRICS_TEXT_SCALE_MIN + fraction.coerceIn(0f, 1f) * (LYRICS_TEXT_SCALE_MAX - LYRICS_TEXT_SCALE_MIN))
}

/** Clamps a delay to ±[limitMs] and rounds it to whole steps. */
fun sanitizeLyricsDelayMs(delayMs: Int, limitMs: Int = LYRICS_DELAY_MAX_MS): Int {
    val clamped = delayMs.coerceIn(-limitMs, limitMs)
    return ((clamped / LYRICS_DELAY_STEP_MS.toFloat()).roundToInt() * LYRICS_DELAY_STEP_MS)
        .coerceIn(-limitMs, limitMs)
}

/**
 * One press of a delay button: -1 moves the lyrics earlier, +1 later. The
 * value stops at the limit.
 */
fun stepLyricsDelayMs(delayMs: Int, direction: Int, limitMs: Int = LYRICS_DELAY_MAX_MS): Int {
    val current = sanitizeLyricsDelayMs(delayMs, limitMs)
    return (current + direction.coerceIn(-1, 1) * LYRICS_DELAY_STEP_MS).coerceIn(-limitMs, limitMs)
}

/** The delay in words: "0.0 s" at zero, "+0.3 s" later, "-0.2 s" earlier. */
fun lyricsDelayLabel(delayMs: Int): String {
    val tenths = sanitizeLyricsDelayMs(delayMs) / LYRICS_DELAY_STEP_MS
    val sign = if (tenths > 0) "+" else if (tenths < 0) "-" else ""
    val size = abs(tenths)
    return "$sign${size / 10}.${size % 10} s"
}

/** The delay in use for a song: the global delay plus this song's extra delay. */
fun totalLyricsDelayMs(globalDelayMs: Int, songDelayMs: Int): Int =
    sanitizeLyricsDelayMs(globalDelayMs) + sanitizeLyricsDelayMs(songDelayMs)

/**
 * The playback position to read the lyrics at. With a later delay (positive
 * milliseconds) the lines show later; an earlier delay moves them ahead.
 */
fun lyricsTimeMs(positionMs: Long, delayMs: Int): Long = positionMs - delayMs

/**
 * The playback position to seek to for a line at [lineTimeMs] under [delayMs].
 * The line is active when the position minus the delay reaches its time.
 */
fun lyricsSeekMs(lineTimeMs: Long, delayMs: Int): Long = (lineTimeMs + delayMs).coerceAtLeast(0L)

/** Saves the per-song delays as "id:ms" pairs; songs with no delay are left out. */
fun encodeLyricsSongDelays(delays: Map<Long, Int>): String =
    delays.entries
        .mapNotNull { (id, ms) -> sanitizeLyricsDelayMs(ms).takeIf { it != 0 }?.let { "$id:$it" } }
        .sortedBy { it.substringBefore(':').toLongOrNull() ?: 0L }
        .joinToString(",")

/** Reads per-song delays written by [encodeLyricsSongDelays]; broken pairs are dropped. */
fun decodeLyricsSongDelays(text: String?): Map<Long, Int> {
    if (text.isNullOrBlank()) return emptyMap()
    val out = mutableMapOf<Long, Int>()
    for (part in text.split(",")) {
        val id = part.substringBefore(':', "").toLongOrNull() ?: continue
        val ms = sanitizeLyricsDelayMs(part.substringAfter(':', "").toIntOrNull() ?: continue)
        if (ms != 0) out[id] = ms
    }
    return out
}
