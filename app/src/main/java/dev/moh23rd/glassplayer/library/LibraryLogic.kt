package dev.moh23rd.glassplayer.library

import dev.moh23rd.glassplayer.data.Track
import java.util.Locale

/** How the library list is ordered. */
enum class SortOrder(val label: String) {
    Title("Title"),
    Artist("Artist"),
    Recent("Recently added"),
}

/** Songs whose title, artist or album contains [query], ignoring case. A blank query keeps every song. */
fun filterTracks(tracks: List<Track>, query: String): List<Track> {
    val q = query.trim()
    if (q.isEmpty()) return tracks
    return tracks.filter { track ->
        track.title.contains(q, ignoreCase = true) ||
            track.artist.contains(q, ignoreCase = true) ||
            track.album.contains(q, ignoreCase = true)
    }
}

/** Returns a new list sorted by [order]. Title, Artist and Recent are all stable and ignore case. */
fun sortTracks(tracks: List<Track>, order: SortOrder): List<Track> = when (order) {
    SortOrder.Title -> tracks.sortedWith(
        compareBy<Track, String>(String.CASE_INSENSITIVE_ORDER) { it.title }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.artist },
    )

    SortOrder.Artist -> tracks.sortedWith(
        compareBy<Track, String>(String.CASE_INSENSITIVE_ORDER) { it.artist }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.album }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title },
    )

    SortOrder.Recent -> tracks.sortedWith(
        compareByDescending<Track> { it.dateAddedSec }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title },
    )
}

/** Formats milliseconds as `m:ss`, or `h:mm:ss` from one hour on. Negative values show as `0:00`. */
fun formatTime(ms: Long): String {
    val total = ms.coerceAtLeast(0L) / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) {
        String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%d:%02d", m, s)
    }
}
