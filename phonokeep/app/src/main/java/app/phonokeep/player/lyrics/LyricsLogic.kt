package app.phonokeep.player.lyrics

import java.util.Locale

/** One word (or syllable) with its own start and end time inside a timed line. */
data class LyricWord(val startMs: Long, val endMs: Long, val text: String)

/**
 * One translated line in another language, from a TTML file. [lang] is the file's
 * language tag, for example "fr" or "zh-Hans".
 */
data class LyricTranslation(val lang: String, val text: String)

/**
 * One line of lyrics. [timeMs] is the line's start time, or null for plain
 * text. [endMs] is the line's end time when the source gives one (TTML).
 * [words] holds word timings (TTML or enhanced LRC) and is empty when the line
 * has only line timing. [agent] is the duet singer id (TTML `ttm:agent`, for
 * example "v1"). [background] is true for backing vocals. [translations]
 * holds the line in other languages when the file gives them (TTML), in file order.
 */
data class LyricLine(
    val timeMs: Long?,
    val text: String,
    val endMs: Long? = null,
    val words: List<LyricWord> = emptyList(),
    val agent: String? = null,
    val background: Boolean = false,
    val translations: List<LyricTranslation> = emptyList(),
)

/**
 * A song's lyrics. [synced] is true when the lines have time tags.
 * [wordSynced] is true when at least one line has word timings. [agents] lists
 * the duet singer ids in the order they first appear.
 */
data class Lyrics(
    val lines: List<LyricLine>,
    val synced: Boolean,
    val wordSynced: Boolean = false,
    val agents: List<String> = emptyList(),
) {
    /** The languages of the line translations, in the order they first appear. */
    val translationLanguages: List<String>
        get() = lines.flatMap { line -> line.translations.map { it.lang } }
            .distinctBy { it.lowercase(Locale.ROOT) }
}

/** The text of this line in [language] (language tags compare without case), or null when it has none. */
fun LyricLine.translationFor(language: String?): String? {
    if (language.isNullOrBlank()) return null
    return translations.firstOrNull { it.lang.equals(language, ignoreCase = true) }?.text
}

/** The whole lyrics as plain text, one line per row, for copying. */
fun Lyrics.plainText(): String =
    lines.mapNotNull { line -> line.text.trim().takeIf { it.isNotEmpty() } }.joinToString("\n")

/**
 * The name of a translation language tag in [locale], for example "fr" to
 * "French" or "zh-Hans" to "Chinese (Simplified)". The tag itself comes back
 * when there is no name for it.
 */
fun translationLanguageLabel(tag: String, locale: Locale = Locale.getDefault()): String {
    val clean = tag.trim().replace('_', '-')
    if (clean.isEmpty()) return ""
    val parsed = runCatching { Locale.forLanguageTag(clean) }.getOrNull() ?: return clean
    val name = parsed.getDisplayName(locale).trim()
    return name.ifEmpty { clean }
}

/**
 * Parses LRC text (plain and enhanced with word tags), plain lyrics and TTML.
 * Pure Kotlin, so it is unit tested on the JVM.
 *
 * Timed lines look like `[mm:ss.xx] text`, with more than one tag on a line
 * when the same words repeat. `[offset:ms]` shifts every time (positive values
 * make the lines come earlier). Header tags such as `[ar:...]` and `[ti:...]`
 * are dropped. Enhanced LRC lines carry word tags like
 * `[00:12.00] <00:12.00>Hel<00:12.40>lo`; words get their own start and end
 * times. Text that starts with `<tt` or `<?xml` and holds a `<tt` element is
 * read as TTML by [TtmlParser]. Lines with no time tag stay as plain lyrics.
 */
object LyricsParser {
    private val timeTag = Regex("""\[(\d{1,2}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
    private val wordTag = Regex("""<(\d{1,2}):(\d{1,2})(?:[.:](\d{1,3}))?>""")
    private val offsetTag = Regex("""\[offset:\s*([+-]?\d+)]""", RegexOption.IGNORE_CASE)
    private val headerTag = Regex("""\[(ar|ti|al|by|re|ve|length|offset):[^\]]*]""", RegexOption.IGNORE_CASE)
    private val spaces = Regex("""\s+""")
    private const val LAST_WORD_MS = 1_000L

    /** The parsed lyrics, or null when [raw] has no lyric text. */
    fun parse(raw: String): Lyrics? {
        val text = raw.replace("\r\n", "\n").replace('\r', '\n').trim('\uFEFF').trim()
        if (text.isBlank()) return null
        if (TtmlParser.looksLikeTtml(text)) return TtmlParser.parse(text)

        val offsetMs = offsetTag.find(text)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
        val timed = mutableListOf<TimedLine>()
        val plain = mutableListOf<String>()

        for (line in text.lines()) {
            val times = timeTag.findAll(line).mapNotNull { parseTime(it) }.toList()
            val rest = timeTag.replace(line, "").trim()
            if (times.isNotEmpty()) {
                if (rest.isNotEmpty()) {
                    val (lineText, words) = parseWords(rest, offsetMs)
                    times.forEach { time ->
                        val shifted = (time - offsetMs).coerceAtLeast(0L)
                        val shift = shifted - (times.first() - offsetMs).coerceAtLeast(0L)
                        val shiftedWords = words.map { word ->
                            val start = (word.startMs + shift).coerceAtLeast(0L)
                            word.copy(startMs = start, endMs = (word.endMs + shift).coerceAtLeast(start))
                        }
                        timed += TimedLine(shifted, lineText, shiftedWords)
                    }
                }
            } else {
                val stripped = headerTag.replace(line, "").trim()
                if (stripped.isNotEmpty()) plain += stripped
            }
        }

        if (timed.isNotEmpty()) {
            val sorted = timed.sortedBy { it.timeMs }
            val lines = sorted.mapIndexed { index, entry ->
                val nextTime = sorted.drop(index + 1).firstOrNull { it.timeMs > entry.timeMs }?.timeMs
                val words = entry.words.mapIndexed { wordIndex, word ->
                    val nextWordStart = entry.words.getOrNull(wordIndex + 1)?.startMs
                    val end = when {
                        nextWordStart != null -> nextWordStart
                        nextTime != null -> nextTime
                        else -> word.startMs + LAST_WORD_MS
                    }
                    word.copy(endMs = end.coerceAtLeast(word.startMs))
                }
                LyricLine(timeMs = entry.timeMs, text = entry.text, words = words)
            }
            return Lyrics(lines = lines, synced = true, wordSynced = lines.any { it.words.isNotEmpty() })
        }
        if (plain.isEmpty()) return null
        return Lyrics(plain.map { LyricLine(null, it) }, synced = false)
    }

    /**
     * The index of the line that is playing at [positionMs], or null before the
     * first line. When a background line starts at the same time as a main
     * line, the main line stays the active one.
     */
    fun activeLineIndex(lines: List<LyricLine>, positionMs: Long): Int? {
        var active: Int? = null
        for (index in lines.indices) {
            val time = lines[index].timeMs ?: continue
            if (time > positionMs) break
            val current = active
            if (current == null) {
                active = index
            } else {
                val currentTime = lines[current].timeMs ?: Long.MIN_VALUE
                active = when {
                    time > currentTime -> index
                    time == currentTime && lines[current].background && !lines[index].background -> index
                    else -> current
                }
            }
        }
        return active
    }

    /** The index of the word that is being sung at [positionMs], or null before the first word. */
    fun activeWordIndex(line: LyricLine, positionMs: Long): Int? {
        var active: Int? = null
        for (index in line.words.indices) {
            if (line.words[index].startMs <= positionMs) active = index else break
        }
        return active
    }

    private data class TimedLine(val timeMs: Long, val text: String, val words: List<LyricWord>)

    /** Splits an enhanced LRC line into its text and its timed words. */
    private fun parseWords(rest: String, offsetMs: Long): Pair<String, List<LyricWord>> {
        val matches = wordTag.findAll(rest).toList()
        if (matches.isEmpty()) return rest to emptyList()
        val text = rest.replace(wordTag, "").replace(spaces, " ").trim()
        val words = mutableListOf<LyricWord>()
        matches.forEachIndexed { index, match ->
            val time = parseTime(match) ?: return@forEachIndexed
            val end = if (index + 1 < matches.size) matches[index + 1].range.first else rest.length
            val piece = rest.substring(match.range.last + 1, end).trim()
            if (piece.isNotEmpty()) {
                val start = (time - offsetMs).coerceAtLeast(0L)
                words += LyricWord(startMs = start, endMs = start, text = piece)
            }
        }
        if (words.isEmpty()) return text to emptyList()
        val leading = rest.substring(0, matches.first().range.first).replace(spaces, " ").trim()
        if (leading.isNotEmpty()) {
            words.add(0, LyricWord(startMs = words.first().startMs, endMs = words.first().startMs, text = leading))
        }
        return text to words
    }

    private fun parseTime(match: MatchResult): Long? {
        val minutes = match.groupValues[1].toLongOrNull() ?: return null
        val seconds = match.groupValues[2].toLongOrNull() ?: return null
        val fraction = match.groupValues[3]
        val millis = if (fraction.isEmpty()) 0L else fraction.padEnd(3, '0').take(3).toLong()
        return (minutes * 60 + seconds) * 1000 + millis
    }
}
