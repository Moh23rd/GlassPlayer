package dev.moh23rd.glassplayer.lyrics

/** One line of lyrics. [timeMs] is the line's start time, or null for plain text. */
data class LyricLine(val timeMs: Long?, val text: String)

/** A song's lyrics. [synced] is true when the lines have time tags. */
data class Lyrics(val lines: List<LyricLine>, val synced: Boolean)

/**
 * Parses LRC text and plain lyrics. Pure Kotlin, so it is unit tested on the JVM.
 *
 * Timed lines look like `[mm:ss.xx] text`, with more than one tag on a line
 * when the same words repeat. `[offset:ms]` shifts every time (positive values
 * make the lines come earlier). Header tags such as `[ar:...]` and `[ti:...]`
 * are dropped. Lines with no time tag stay as plain lyrics.
 */
object LyricsParser {
    private val timeTag = Regex("""\[(\d{1,2}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
    private val offsetTag = Regex("""\[offset:\s*([+-]?\d+)]""", RegexOption.IGNORE_CASE)
    private val headerTag = Regex("""\[(ar|ti|al|by|re|ve|length|offset):[^\]]*]""", RegexOption.IGNORE_CASE)

    /** The parsed lyrics, or null when [raw] has no lyric text. */
    fun parse(raw: String): Lyrics? {
        val text = raw.replace("\r\n", "\n").replace('\r', '\n').trim('\uFEFF').trim()
        if (text.isBlank()) return null

        val offsetMs = offsetTag.find(text)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
        val timed = mutableListOf<LyricLine>()
        val plain = mutableListOf<String>()

        for (line in text.lines()) {
            val times = timeTag.findAll(line).mapNotNull { parseTime(it) }.toList()
            val rest = timeTag.replace(line, "").trim()
            if (times.isNotEmpty()) {
                if (rest.isNotEmpty()) {
                    times.forEach { time -> timed += LyricLine((time - offsetMs).coerceAtLeast(0L), rest) }
                }
            } else {
                val stripped = headerTag.replace(line, "").trim()
                if (stripped.isNotEmpty()) plain += stripped
            }
        }

        if (timed.isNotEmpty()) {
            return Lyrics(timed.sortedBy { it.timeMs }, synced = true)
        }
        if (plain.isEmpty()) return null
        return Lyrics(plain.map { LyricLine(null, it) }, synced = false)
    }

    /** The index of the line that is playing at [positionMs], or null before the first line. */
    fun activeLineIndex(lines: List<LyricLine>, positionMs: Long): Int? {
        var active: Int? = null
        for (index in lines.indices) {
            val time = lines[index].timeMs ?: continue
            if (time <= positionMs) active = index else break
        }
        return active
    }

    private fun parseTime(match: MatchResult): Long? {
        val minutes = match.groupValues[1].toLongOrNull() ?: return null
        val seconds = match.groupValues[2].toLongOrNull() ?: return null
        val fraction = match.groupValues[3]
        val millis = if (fraction.isEmpty()) 0L else fraction.padEnd(3, '0').take(3).toLong()
        return (minutes * 60 + seconds) * 1000 + millis
    }
}
