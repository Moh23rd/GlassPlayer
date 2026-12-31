package app.phonokeep.player.lyrics

import kotlin.math.PI
import kotlin.math.sin

/**
 * Word-by-word animation for lyrics that carry word timings (enhanced LRC and
 * TTML). Pure Kotlin, so it is unit tested on the JVM; the lyrics page turns
 * these values into colour, glow and a small float of each word.
 */

/** How bright an unsung word of the line being sung is, against a fully sung word. */
const val LYRICS_UNSUNG_ALPHA = 0.55f

/** Background (harmony) lines read smaller and dimmer than the main lines. */
const val LYRICS_BACKGROUND_SCALE = 0.86f
const val LYRICS_BACKGROUND_ALPHA = 0.78f

/** The float of the word being sung, in dp, at the middle of the word. */
const val LYRICS_WORD_FLOAT_DP = 1.6f

/** A timed word with its place in the line text: [spaceAfter] is true when a gap follows it. */
data class LyricWordSlot(val word: LyricWord, val spaceAfter: Boolean)

/**
 * The words of [line] in order, each with the gap that follows it in the line
 * text. Enhanced LRC splits words into syllables ("Hel" + "lo") and word
 * pieces lose their spaces, so the gaps come from [LyricLine.text] itself.
 */
fun lyricWordSlots(line: LyricLine): List<LyricWordSlot> {
    val text = line.text
    var cursor = 0
    return line.words.mapIndexed { index, word ->
        val at = text.indexOf(word.text, cursor).takeIf { it >= 0 } ?: text.indexOf(word.text)
        if (at >= 0) {
            cursor = at + word.text.length
            LyricWordSlot(word, text.getOrNull(cursor)?.isWhitespace() == true)
        } else {
            // The word is not in the line text (unusual data): keep the words apart.
            LyricWordSlot(word, index < line.words.lastIndex)
        }
    }
}

/** How a timed word reads at a moment of the song. */
data class LyricWordState(
    /** 0 before the word starts, rising to 1 while it is sung, then 1. */
    val fill: Float,
    /** True while the word is being sung. */
    val singing: Boolean,
)

/** The state of [word] at lyric time [timeMs] (the playback position minus the delay). */
fun lyricWordState(word: LyricWord, timeMs: Long): LyricWordState {
    if (timeMs < word.startMs) return LyricWordState(0f, false)
    if (timeMs >= word.endMs) return LyricWordState(1f, false)
    val span = (word.endMs - word.startMs).coerceAtLeast(1L)
    return LyricWordState(((timeMs - word.startMs).toFloat() / span).coerceIn(0f, 1f), true)
}

/**
 * How far the word floats up while it is being sung: 0 at the start and the end
 * of the word and 1 at its middle, so the lift eases in and out.
 */
fun lyricWordLift(state: LyricWordState): Float =
    if (state.singing) sin(state.fill * PI).toFloat().coerceIn(0f, 1f) else 0f

/**
 * The colour slot of a line's singer in a duet: null when the lyrics have a
 * single singer (or none), else the singer's place in [agents] (0 for the
 * first singer, 1 for the second, and so on).
 */
fun duetTintSlot(agent: String?, agents: List<String>): Int? {
    if (agents.size < 2 || agent == null) return null
    val slot = agents.indexOf(agent)
    return if (slot >= 0) slot else null
}
