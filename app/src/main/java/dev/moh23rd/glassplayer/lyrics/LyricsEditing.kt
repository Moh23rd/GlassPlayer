package dev.moh23rd.glassplayer.lyrics

import java.util.Locale
import kotlin.math.abs

/** The step of the larger lyrics sync buttons, in milliseconds. */
const val LYRICS_SYNC_STEP_MS = 500L

/** The step of the fine lyrics sync buttons, in milliseconds. */
const val LYRICS_SYNC_FINE_STEP_MS = 100L

/** A signed time offset in seconds, like "0 s", "+0.5 s" or "−1.2 s". */
fun lyricsOffsetLabel(ms: Long): String {
    if (ms == 0L) return "0 s"
    val sign = if (ms > 0L) "+" else "−"
    val seconds = abs(ms) / 1000.0
    val text = if (abs(ms) % 1000L == 0L) seconds.toLong().toString() else String.format(Locale.ROOT, "%.1f", seconds)
    return "$sign$text s"
}

private val lrcLineTag = Regex("""\[(\d{1,2}):(\d{1,2})(?:([.:])(\d{1,3}))?]""")
private val lrcWordTag = Regex("""<(\d{1,2}):(\d{1,2})(?:([.:])(\d{1,3}))?>""")
private val ttmlTimeAttr = Regex("""\b(begin|end)\s*=\s*("([^"]*)"|'([^']*)')""")

/**
 * Moves every timestamp in [raw] by [deltaMs] (positive values make the lines
 * later, negative values earlier; no time goes below zero) and returns the
 * new text. Enhanced LRC word tags, LRC line tags and TTML `begin` / `end`
 * values are shifted; the tag shapes and fraction digits stay as they are.
 * Plain text comes back unchanged.
 */
fun shiftLyricsTimes(raw: String, deltaMs: Long): String {
    if (deltaMs == 0L || raw.isEmpty()) return raw
    if (TtmlParser.looksLikeTtml(raw)) {
        return ttmlTimeAttr.replace(raw) { match ->
            val quoted = match.groupValues[2]
            val quote = if (quoted.startsWith("\"")) "\"" else "'"
            val value = match.groupValues[3].ifEmpty { match.groupValues[4] }
            val time = TtmlParser.parseTime(value) ?: return@replace match.value
            val shifted = (time + deltaMs).coerceAtLeast(0L)
            "${match.groupValues[1]}=$quote${TtmlParser.formatTime(shifted)}$quote"
        }
    }
    val shiftedLines = lrcLineTag.replace(raw) { match -> shiftLrcTag(match, deltaMs, '[', ']') }
    return lrcWordTag.replace(shiftedLines) { match -> shiftLrcTag(match, deltaMs, '<', '>') }
}

private fun shiftLrcTag(match: MatchResult, deltaMs: Long, open: Char, close: Char): String {
    val minutes = match.groupValues[1].toLongOrNull() ?: return match.value
    val seconds = match.groupValues[2].toLongOrNull() ?: return match.value
    val separator = match.groupValues[3]
    val fraction = match.groupValues[4]
    val digits = fraction.length
    val fractionMs = when (digits) {
        0 -> 0L
        1 -> fraction.toLong() * 100
        2 -> fraction.toLong() * 10
        else -> fraction.take(3).toLong()
    }
    val total = ((minutes * 60 + seconds) * 1000 + fractionMs + deltaMs).coerceAtLeast(0L)
    val totalMinutes = total / 60_000L
    val secs = (total / 1000L) % 60L
    val millis = total % 1000L
    val fractionText = when (digits) {
        0 -> ""
        1 -> "$separator${millis / 100}"
        2 -> "$separator${(millis / 10).toString().padStart(2, '0')}"
        else -> "$separator${millis.toString().padStart(3, '0')}"
    }
    val mm = totalMinutes.toString().padStart(2, '0')
    val ss = secs.toString().padStart(2, '0')
    return "$open$mm:$ss$fractionText$close"
}

/**
 * The indexes of the lines whose text holds [query] (case does not matter).
 * A blank query finds nothing.
 */
fun searchLyrics(lines: List<LyricLine>, query: String): List<Int> {
    val needle = query.trim()
    if (needle.isEmpty()) return emptyList()
    return lines.indices.filter { lines[it].text.contains(needle, ignoreCase = true) }
}

/**
 * Saves imported or edited lyrics as text, one record per line:
 * `<track id><tab><escaped lyrics>`. Newlines, tabs and backslashes inside the
 * lyrics are escaped, so a record never spans two lines.
 */
fun encodeImportedLyrics(lyrics: Map<Long, String>): String =
    lyrics.entries
        .filter { it.key > 0L && it.value.isNotBlank() }
        .sortedBy { it.key }
        .joinToString("\n") { (id, text) -> "$id\t${escapeLyricsText(text)}" }

/** Reads the text written by [encodeImportedLyrics]. Bad or broken lines are skipped. */
fun decodeImportedLyrics(text: String?): Map<Long, String> {
    if (text.isNullOrBlank()) return emptyMap()
    val result = LinkedHashMap<Long, String>()
    for (line in text.lines()) {
        val tab = line.indexOf('\t')
        if (tab <= 0) continue
        val id = line.substring(0, tab).trim().toLongOrNull() ?: continue
        if (id <= 0L) continue
        val value = unescapeLyricsText(line.substring(tab + 1))
        if (value.isNotBlank()) result[id] = value
    }
    return result
}

private fun escapeLyricsText(text: String): String = buildString {
    for (ch in text) {
        when (ch) {
            '\\' -> append("\\\\")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            else -> append(ch)
        }
    }
}

private fun unescapeLyricsText(text: String): String = buildString {
    var index = 0
    while (index < text.length) {
        val ch = text[index]
        if (ch == '\\' && index + 1 < text.length) {
            when (text[index + 1]) {
                'n' -> {
                    append('\n')
                    index += 2
                }
                'r' -> {
                    append('\r')
                    index += 2
                }
                't' -> {
                    append('\t')
                    index += 2
                }
                '\\' -> {
                    append('\\')
                    index += 2
                }
                else -> {
                    append(ch)
                    index++
                }
            }
        } else {
            append(ch)
            index++
        }
    }
}
