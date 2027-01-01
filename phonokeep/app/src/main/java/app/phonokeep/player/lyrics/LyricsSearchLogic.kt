package app.phonokeep.player.lyrics

/** One line of one song that holds the search words. */
data class LyricsLineHit(
    /** The line's place in the song's lyrics, 0 for the first line. */
    val line: Int,
    /** The line's start time in milliseconds, or null for plain lyrics. */
    val timeMs: Long?,
    /** The matched text: the line itself, or its translation when only that matched. */
    val text: String,
)

/** One song whose lyrics hold the search words, with its matching lines. */
data class LyricsSongHit(val trackId: Long, val lines: List<LyricsLineHit>)

/** The most matching lines one song shows in the search results. */
const val MAX_LYRICS_HITS_PER_SONG = 3

/**
 * Finds [query] in the lines of every song's lyrics. [texts] holds the raw
 * lyrics text of each song (song id to text, in LRC, enhanced LRC, plain text
 * or TTML); songs with no lyrics are left out. A line matches when its text or
 * one of its translations holds [query] (case does not matter); the hit shows
 * the line, or the translation when only that matched. Songs come back in the
 * order they were given, each with at most [MAX_LYRICS_HITS_PER_SONG] lines.
 * A blank query finds nothing. Pure Kotlin, so it is unit tested on the JVM.
 */
fun searchLyricsTexts(query: String, texts: List<Pair<Long, String>>): List<LyricsSongHit> {
    val needle = query.trim()
    if (needle.isEmpty()) return emptyList()
    val hits = mutableListOf<LyricsSongHit>()
    for ((trackId, raw) in texts) {
        val lyrics = LyricsParser.parse(raw) ?: continue
        val lines = mutableListOf<LyricsLineHit>()
        for ((index, line) in lyrics.lines.withIndex()) {
            if (line.text.contains(needle, ignoreCase = true)) {
                lines += LyricsLineHit(line = index, timeMs = line.timeMs, text = line.text)
            } else {
                val translated = line.translations.firstOrNull { it.text.contains(needle, ignoreCase = true) }
                if (translated != null) lines += LyricsLineHit(line = index, timeMs = line.timeMs, text = translated.text)
            }
            if (lines.size >= MAX_LYRICS_HITS_PER_SONG) break
        }
        if (lines.isNotEmpty()) hits += LyricsSongHit(trackId = trackId, lines = lines)
    }
    return hits
}
