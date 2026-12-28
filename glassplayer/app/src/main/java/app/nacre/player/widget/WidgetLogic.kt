package app.nacre.player.widget

/**
 * Pure widget logic, with no Android types, so it runs in JVM unit tests.
 */

/** What the home screen widget shows: the song, whether it plays, and where it is. */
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

/** The widget's progress bar runs from 0 to this. */
const val WIDGET_PROGRESS_MAX = 1000

/**
 * The progress bar position in per-mille for [positionMs] of a [durationMs] song,
 * or null when the bar cannot show a position (no song, or an unknown length).
 */
fun widgetProgressPerMille(positionMs: Long, durationMs: Long): Int? {
    if (durationMs <= 0L) return null
    val fraction = positionMs.coerceIn(0L, durationMs).toDouble() / durationMs.toDouble()
    return (fraction * WIDGET_PROGRESS_MAX).toInt().coerceIn(0, WIDGET_PROGRESS_MAX)
}

/** "artist" as the widget shows it: a blank artist becomes "Unknown artist". */
fun widgetArtistLabel(artist: String): String = artist.trim().ifEmpty { "Unknown artist" }

/** "title" as the widget shows it: a blank title becomes "Unknown title". */
fun widgetTitleLabel(title: String): String = title.trim().ifEmpty { "Unknown title" }
