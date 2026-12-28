package app.nacre.player.widget

/**
 * Pure widget logic, with no Android types, so it runs in JVM unit tests.
 */

/** One song that comes after the current song, shown in the tall widget. */
data class WidgetUpNext(
    val title: String,
    val artist: String,
    val uri: String,
    /** Position of the song in the player's timeline, used to play it on a tap. */
    val index: Int,
)

/** What the home screen widget shows: the song, whether it plays, where it is and what comes next. */
data class WidgetSnapshot(
    val trackId: Long = 0L,
    val title: String = "",
    val artist: String = "",
    val uri: String = "",
    val isPlaying: Boolean = false,
    val hasTrack: Boolean = false,
    val durationMs: Long = 0L,
    val positionMs: Long = 0L,
    val upNext: List<WidgetUpNext> = emptyList(),
)

/** The widget's progress bar runs from 0 to this. */
const val WIDGET_PROGRESS_MAX = 1000

/** How many songs after the current one the widget can show. */
const val WIDGET_UP_NEXT_MAX = 3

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
