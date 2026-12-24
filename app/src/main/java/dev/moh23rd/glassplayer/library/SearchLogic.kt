package dev.moh23rd.glassplayer.library

import dev.moh23rd.glassplayer.data.Track
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * Global search: the kinds of result it can show, and the filter chips on the
 * Search tab. Playlists are searched by name; the caller passes the names of
 * the saved and smart playlists.
 */
enum class SearchKind(val label: String) {
    Songs("Songs"),
    Albums("Albums"),
    Artists("Artists"),
    Genres("Genres"),
    Playlists("Playlists"),
}

/** The filters that are on when search first opens. */
val DEFAULT_SEARCH_KINDS: Set<SearchKind> = SearchKind.entries.toSet()

/** How many recent searches are kept. */
const val SEARCH_HISTORY_LIMIT = 8

/** What one search found, by kind. Kinds turned off in the filters stay empty. */
data class SearchResults(
    val query: String,
    val songs: List<Track>,
    val albums: List<AlbumGroup>,
    val artists: List<ArtistGroup>,
    val genres: List<GenreGroup>,
    val playlists: List<String>,
) {
    /** True when nothing matched in any enabled kind. */
    val isEmpty: Boolean
        get() = songs.isEmpty() && albums.isEmpty() && artists.isEmpty() &&
            genres.isEmpty() && playlists.isEmpty()
}

/**
 * Searches [tracks] for [query] (case-insensitive): song titles, artists and
 * albums for songs; album titles and artists for albums; artist names; genre
 * names; and [playlists] by name. Only the kinds in [kinds] are searched.
 * A blank query finds nothing.
 *
 * [parsing] comes from Settings → Library → Artist parsing, so search finds
 * split artist names, featured artists from titles and album-artist groups in
 * the same way the Library sections show them.
 */
fun searchLibrary(
    tracks: List<Track>,
    query: String,
    kinds: Set<SearchKind> = DEFAULT_SEARCH_KINDS,
    playlists: List<String> = emptyList(),
    parsing: ArtistParsing = DEFAULT_ARTIST_PARSING,
): SearchResults {
    val q = query.trim()
    if (q.isEmpty()) {
        return SearchResults("", emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
    }
    fun matches(text: String): Boolean = text.contains(q, ignoreCase = true)
    val songs = if (SearchKind.Songs in kinds) {
        val hits = filterTracks(tracks, q) + tracks.filter { track ->
            artistNamesFor(track, parsing).any(::matches)
        }
        sortTracks(hits.distinctBy { it.id }, SortOrder.Title)
    } else {
        emptyList()
    }
    val albums = if (SearchKind.Albums in kinds) {
        groupAlbums(tracks, parsing).filter { matches(it.title) || matches(it.artist) }
    } else {
        emptyList()
    }
    val artists = if (SearchKind.Artists in kinds) {
        groupArtists(tracks, parsing).filter { matches(it.name) }
    } else {
        emptyList()
    }
    val genres = if (SearchKind.Genres in kinds) groupGenres(tracks).filter { matches(it.name) } else emptyList()
    val playlistHits = if (SearchKind.Playlists in kinds) playlists.filter(::matches) else emptyList()
    return SearchResults(q, songs, albums, artists, genres, playlistHits)
}

/**
 * The recent searches after searching for [query]: the query is put first,
 * an earlier copy (ignoring case) is replaced, blank text is ignored, and the
 * list keeps at most [limit] entries.
 */
fun nextSearchHistory(history: List<String>, query: String, limit: Int = SEARCH_HISTORY_LIMIT): List<String> {
    val q = query.trim()
    if (q.isEmpty()) return history
    val rest = history.filter { !it.equals(q, ignoreCase = true) }
    return (listOf(q) + rest).take(limit.coerceAtLeast(1))
}

/** Writes the recent searches as text (one URL-encoded query per line). */
fun encodeSearchHistory(history: List<String>): String =
    history.map { URLEncoder.encode(it, Charsets.UTF_8.name()) }.joinToString("\n")

/** Reads the text written by [encodeSearchHistory]. Blank and duplicate entries are dropped. */
fun decodeSearchHistory(text: String?): List<String> {
    if (text.isNullOrBlank()) return emptyList()
    return text.split('\n')
        .mapNotNull { line ->
            line.takeIf { it.isNotBlank() }?.let { raw ->
                runCatching { URLDecoder.decode(raw, Charsets.UTF_8.name()) }.getOrNull()?.trim()
            }
        }
        .filter { it.isNotEmpty() }
        .distinctBy { it.lowercase() }
        .take(SEARCH_HISTORY_LIMIT)
}
