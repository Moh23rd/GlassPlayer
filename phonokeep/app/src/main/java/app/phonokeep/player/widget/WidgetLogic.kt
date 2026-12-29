package app.phonokeep.player.widget

/**
 * Pure widget logic, with no Android types, so it runs in JVM unit tests.
 */

/** What the home screen widget shows: the song, whether it plays and where it is. */
data class WidgetSnapshot(
    val trackId: Long = 0L,
    val title: String = "",
    val artist: String = "",
    val uri: String = "",
    val isPlaying: Boolean = false,
    val hasTrack: Boolean = false,
    val durationMs: Long = 0L,
    val positionMs: Long = 0L,
)

/** "artist" as the widget shows it: a blank artist becomes "Unknown artist". */
fun widgetArtistLabel(artist: String): String = artist.trim().ifEmpty { "Unknown artist" }

/** "title" as the widget shows it: a blank title becomes "Unknown title". */
fun widgetTitleLabel(title: String): String = title.trim().ifEmpty { "Unknown title" }

/** Text size and line count chosen for one widget text so the whole text stays visible. */
data class WidgetTextFit(val sizeDp: Float, val lines: Int)

private val WHITESPACE = Regex("\\s+")

/**
 * Greedy word wrap: how many lines [text] takes at [sizeDp] in [maxWidthDp].
 * [measure] returns the single-line width in dp of a text at a text size in dp.
 * A word wider than the whole line breaks between characters, the way TextView breaks it.
 */
fun widgetLineCount(text: String, sizeDp: Float, maxWidthDp: Float, measure: (String, Float) -> Float): Int {
    val words = text.trim().split(WHITESPACE).filter { it.isNotEmpty() }
    if (words.isEmpty()) return 1
    fun fits(s: String): Boolean = measure(s, sizeDp) <= maxWidthDp
    var lines = 1
    var line = ""
    for (word in words) {
        val joined = if (line.isEmpty()) word else "$line $word"
        if (fits(joined)) {
            line = joined
            continue
        }
        if (line.isNotEmpty()) {
            lines++
            line = ""
        }
        // One word wider than a whole line: fill the line by characters.
        var rest = word
        while (rest.isNotEmpty()) {
            if (fits(rest)) {
                line = rest
                break
            }
            var cut = 1
            while (cut < rest.length && fits(rest.substring(0, cut + 1))) cut++
            line = rest.substring(0, cut)
            rest = rest.substring(cut)
            if (rest.isNotEmpty()) {
                lines++
                line = ""
            }
        }
    }
    return lines
}

/**
 * Picks the size and line count for one widget text so the whole text is visible in
 * [maxWidthDp] by [maxHeightDp]: the largest size from [baseDp] down to [minDp] (in
 * [stepDp] steps) at which the wrapped text fits, where a line of [sizeDp] text is
 * [lineHeight] times [sizeDp] tall. Text too long for the room even at [minDp] keeps
 * [minDp] and as many lines as the height holds, so the card never overflows.
 */
fun fitWidgetText(
    text: String,
    baseDp: Float,
    minDp: Float,
    maxWidthDp: Float,
    maxHeightDp: Float,
    lineHeight: Float,
    stepDp: Float = 0.25f,
    measure: (String, Float) -> Float,
): WidgetTextFit {
    val floor = minDp.coerceAtMost(baseDp)
    var size = baseDp
    while (size >= floor - 0.001f) {
        val lines = widgetLineCount(text, size, maxWidthDp, measure)
        if (lines * size * lineHeight <= maxHeightDp + 0.001f) {
            return WidgetTextFit(size.coerceAtLeast(floor), lines)
        }
        size -= stepDp
    }
    val room = (maxHeightDp / (floor * lineHeight)).toInt().coerceAtLeast(1)
    return WidgetTextFit(floor, room)
}
