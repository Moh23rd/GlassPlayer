package app.phonokeep.player.library

import app.phonokeep.player.data.Track
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale

/**
 * The Library sections: Songs, Albums, Artists, Genres, Folders, Liked and
 * Playlists. Each is a list at the top of the Library tab; tapping an album,
 * artist, genre or folder opens its detail screen.
 */
enum class LibrarySection(val label: String) {
    Songs("Songs"),
    Albums("Albums"),
    Artists("Artists"),
    Genres("Genres"),
    Folders("Folders"),
    Liked("Liked"),
    Playlists("Playlists"),
}

/** The name of a folder shown at the storage root. */
const val ROOT_FOLDER_NAME = "Storage"

/** The page title of the folder browser at the storage root. */
const val FOLDERS_TITLE = "Folders"

const val UNKNOWN_ALBUM = "Unknown album"
const val UNKNOWN_ARTIST = "Unknown artist"
const val UNKNOWN_GENRE = "Unknown genre"

// --- Albums, artists and genres ---------------------------------------------

/** One album: its songs in track order and the song whose art is the cover. */
data class AlbumGroup(
    val key: String,
    val title: String,
    val artist: String,
    val tracks: List<Track>,
    val cover: Track,
)

/** One artist: their songs and how many albums they span. */
data class ArtistGroup(
    val name: String,
    val tracks: List<Track>,
    val albumCount: Int,
)

/** One genre: its songs in title order. */
data class GenreGroup(
    val name: String,
    val tracks: List<Track>,
)

/** The album name shown for [track], or "Unknown album" when it has none. */
fun albumTitle(track: Track): String = track.album.trim().ifEmpty { UNKNOWN_ALBUM }

/** The grouping key of an album: its name, ignoring case. */
fun albumKey(track: Track): String = albumTitle(track).lowercase(Locale.ROOT)

/** The artist name shown for [track], or "Unknown artist" when it has none. */
fun artistName(track: Track): String = track.artist.trim().ifEmpty { UNKNOWN_ARTIST }

/** The genre shown for [track], or "Unknown genre" when it has none. */
fun genreName(track: Track): String = track.genre.trim().ifEmpty { UNKNOWN_GENRE }

/** Orders songs by track number (unnumbered songs after numbered ones), then by title. */
fun sortByTrackNumber(tracks: List<Track>): List<Track> = tracks.sortedWith(
    compareBy<Track> { if (it.trackNumber > 0) 0 else 1 }
        .thenBy { if (it.trackNumber > 0) it.trackNumber else 0 }
        .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title },
)

/** Orders songs by album name, then track number, then title. */
fun sortByAlbumThenTrack(tracks: List<Track>): List<Track> = tracks.sortedWith(
    compareBy<Track, String>(String.CASE_INSENSITIVE_ORDER) { albumTitle(it) }
        .thenBy { if (it.trackNumber > 0) 0 else 1 }
        .thenBy { if (it.trackNumber > 0) it.trackNumber else 0 }
        .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title },
)

/**
 * Groups [tracks] into albums by album name (ignoring case). Albums of several
 * artists are named after the artist with the most songs in them. Songs in an
 * album are in track order; the cover is the album's first song.
 *
 * [parsing] comes from Settings → Library → Artist parsing: with
 * [ArtistParsing.albumArtistGrouping] on, albums with the same name by
 * different main artists stay apart, and each group's key includes the main
 * artist (see [albumGroupingKey]).
 */
fun groupAlbums(
    tracks: List<Track>,
    parsing: ArtistParsing = DEFAULT_ARTIST_PARSING,
): List<AlbumGroup> =
    tracks.groupBy { albumGroupingKey(it, parsing) }.map { (key, list) ->
        val sorted = sortByTrackNumber(list)
        AlbumGroup(
            key = key,
            title = mostCommonSpelling(list.map(::albumTitle)),
            artist = mostCommonArtist(list),
            tracks = sorted,
            cover = sorted.first(),
        )
    }.sortedWith(
        compareBy<AlbumGroup, String>(String.CASE_INSENSITIVE_ORDER) { it.title }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.artist },
    )

/**
 * Groups [tracks] into artists by artist name (ignoring case). Each artist's
 * songs are in album and track order, with the number of albums they span.
 *
 * [parsing] comes from Settings → Library → Artist parsing: with
 * [ArtistParsing.splitSeparators] on, an artist tag such as "A & B" puts the
 * song under both artists; with [ArtistParsing.featuredFromTitle] on, the
 * featured artists named in the song title get the song too (see
 * [artistNamesFor]).
 */
fun groupArtists(
    tracks: List<Track>,
    parsing: ArtistParsing = DEFAULT_ARTIST_PARSING,
): List<ArtistGroup> {
    val buckets = LinkedHashMap<String, MutableList<Track>>()
    val spellings = HashMap<String, LinkedHashMap<String, Int>>()
    for (track in tracks) {
        for (name in artistNamesFor(track, parsing)) {
            val key = name.lowercase(Locale.ROOT)
            buckets.getOrPut(key) { mutableListOf() } += track
            val counts = spellings.getOrPut(key) { LinkedHashMap() }
            counts[name] = (counts[name] ?: 0) + 1
        }
    }
    return buckets.map { (key, list) ->
        val name = spellings[key].orEmpty().entries
            .sortedWith(
                compareByDescending<Map.Entry<String, Int>> { it.value }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.key },
            )
            .first().key
        ArtistGroup(
            name = name,
            tracks = sortByAlbumThenTrack(list),
            albumCount = list.map { albumGroupingKey(it, parsing) }.distinct().size,
        )
    }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
}

/**
 * Groups [tracks] into genres by genre name (ignoring case). Each genre's
 * songs are in title order.
 */
fun groupGenres(tracks: List<Track>): List<GenreGroup> =
    tracks.groupBy { genreName(it).lowercase(Locale.ROOT) }.values.map { list ->
        GenreGroup(
            name = genreName(list.first()),
            tracks = sortTracks(list, SortOrder.Title),
        )
    }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })

/** The spelling that appears most often in [values] (ignoring case); a tie goes to the first seen. */
private fun mostCommonSpelling(values: List<String>): String {
    val counts = LinkedHashMap<String, Pair<String, Int>>()
    for (value in values) {
        val key = value.lowercase(Locale.ROOT)
        val current = counts[key]
        counts[key] = if (current == null) value to 1 else current.first to current.second + 1
    }
    return counts.values.sortedByDescending { it.second }.first().first
}

private fun mostCommonArtist(tracks: List<Track>): String {
    val counts = LinkedHashMap<String, Pair<String, Int>>()
    for (track in tracks) {
        val name = artistName(track)
        val key = name.lowercase(Locale.ROOT)
        val current = counts[key]
        counts[key] = if (current == null) name to 1 else current.first to current.second + 1
    }
    return counts.values
        .sortedWith(
            compareByDescending<Pair<String, Int>> { it.second }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.first },
        )
        .first()
        .first
}

// --- Folders -----------------------------------------------------------------

/**
 * Normalises a folder path: slashes trimmed, empty parts and "." removed.
 * "Music/Album/" becomes "Music/Album"; a blank path is the storage root "".
 */
fun folderPathOf(relativePath: String?): String =
    relativePath.orEmpty()
        .split('/')
        .map { it.trim() }
        .filter { it.isNotEmpty() && it != "." }
        .joinToString("/")

/** The folder name shown in lists: the last part of [path], or "Storage" for the root. */
fun folderName(path: String): String = folderPathOf(path).substringAfterLast('/').ifEmpty { ROOT_FOLDER_NAME }

/** The title of a folder page: the folder's own name, or "Folders" at the storage root. */
fun folderPageTitle(path: String): String = folderPathOf(path).let { if (it.isEmpty()) FOLDERS_TITLE else folderName(it) }

/** The parent of [path]: "Music/Album" gives "Music", "Music" gives "", the root gives null. */
fun parentFolder(path: String): String? {
    val clean = folderPathOf(path)
    if (clean.isEmpty()) return null
    val index = clean.lastIndexOf('/')
    return if (index < 0) "" else clean.substring(0, index)
}

/** True when [path] is one of [excludedFolders] or is inside one of them. */
fun isFolderExcluded(path: String, excludedFolders: Set<String>): Boolean {
    val target = folderPathOf(path)
    if (target.isEmpty()) return false
    return excludedFolders.any { raw ->
        val excluded = folderPathOf(raw)
        excluded.isNotEmpty() && (target == excluded || target.startsWith("$excluded/"))
    }
}

/**
 * One folder in the folder tree: its immediate subfolders and the songs stored
 * directly in it. [songCount] and [durationMs] include subfolders. [cover] is
 * the art of its first song, or of its first subfolder with a song.
 */
data class FolderNode(
    val path: String,
    val name: String,
    val folders: List<FolderNode>,
    val tracks: List<Track>,
    val cover: Track?,
) {
    val songCount: Int get() = tracks.size + folders.sumOf { it.songCount }
    val durationMs: Long get() = tracks.sumOf { it.durationMs } + folders.sumOf { it.durationMs }
}

/**
 * Builds the folder tree for [tracks]. Songs in a folder excluded by
 * [excludedFolders] (or inside an excluded folder) are left out, with their
 * subfolders. Subfolders are sorted by name; songs in a folder are in track
 * number order. The returned root node is the storage root "".
 */
fun buildFolderTree(tracks: List<Track>, excludedFolders: Set<String> = emptySet()): FolderNode {
    val root = FolderBuilder("", ROOT_FOLDER_NAME)
    for (track in tracks) {
        val folder = folderPathOf(track.folder)
        if (folder.isNotEmpty() && isFolderExcluded(folder, excludedFolders)) continue
        var node = root
        var path = ""
        for (part in folder.split('/')) {
            if (part.isEmpty()) continue
            path = if (path.isEmpty()) part else "$path/$part"
            node = node.folders.getOrPut(path) { FolderBuilder(path, part) }
        }
        node.tracks += track
    }
    return root.build()
}

private class FolderBuilder(val path: String, val name: String) {
    val folders = LinkedHashMap<String, FolderBuilder>()
    val tracks = mutableListOf<Track>()

    fun build(): FolderNode {
        val children = folders.values
            .map { it.build() }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
        val sortedTracks = sortByTrackNumber(tracks)
        val cover = sortedTracks.firstOrNull() ?: children.firstNotNullOfOrNull { it.cover }
        return FolderNode(
            path = path,
            name = name,
            folders = children,
            tracks = sortedTracks,
            cover = cover,
        )
    }
}

/** Finds the folder at [path] in [root], or null when it is not in the tree (missing or hidden). */
fun findFolder(root: FolderNode, path: String): FolderNode? {
    val target = folderPathOf(path)
    if (target.isEmpty()) return root
    var node = root
    var prefix = ""
    for (part in target.split('/')) {
        if (part.isEmpty()) continue
        prefix = if (prefix.isEmpty()) part else "$prefix/$part"
        node = node.folders.firstOrNull { it.path == prefix } ?: return null
    }
    return node
}

/**
 * Every song of [node] and its subfolders, in play order: the folder's own
 * songs in track order, then each subfolder in name order. This is what
 * "Play all with subfolders" plays.
 */
fun subtreeTracks(node: FolderNode): List<Track> =
    node.tracks + node.folders.flatMap { subtreeTracks(it) }

/** Writes the hidden folder paths as text (one URL-encoded path per line). */
fun encodeFolderList(folders: Set<String>): String =
    folders.map(::folderPathOf)
        .filter { it.isNotEmpty() }
        .distinct()
        .sorted()
        .joinToString("\n") { URLEncoder.encode(it, Charsets.UTF_8.name()) }

/** Reads the text written by [encodeFolderList]. Missing or bad lines are ignored. */
fun decodeFolderList(text: String?): Set<String> {
    if (text.isNullOrBlank()) return emptySet()
    return text.split('\n')
        .mapNotNull { line ->
            line.takeIf { it.isNotBlank() }?.let { raw ->
                runCatching { URLDecoder.decode(raw, Charsets.UTF_8.name()) }.getOrNull()
            }
        }
        .map(::folderPathOf)
        .filter { it.isNotEmpty() }
        .toSet()
}

// --- Hidden folders ---------------------------------------------------------

/** [tracks] without the songs stored in a hidden folder or inside one of them. */
fun visibleTracks(tracks: List<Track>, excludedFolders: Set<String>): List<Track> =
    if (excludedFolders.isEmpty()) tracks else tracks.filter { !isFolderExcluded(it.folder, excludedFolders) }

/**
 * The artist links on Now Playing: every artist on its own (the artist tag
 * split on separators) plus the featured artists named in the title, so a
 * song with several artists links each one to the right artist page.
 */
fun trackArtistLinks(track: Track): List<String> =
    (splitArtists(artistName(track)) + featuredArtists(track.title))
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinctBy { it.lowercase(Locale.ROOT) }
        .ifEmpty { listOf(UNKNOWN_ARTIST) }

/**
 * The artist page for [name]: every song where [name] is one of the artists
 * [trackArtistLinks] lists, or one the artist parsing settings read from the
 * tags. A tap on one artist of a multi-artist song opens that artist, and
 * their page also holds their solo songs and their other collaborations.
 */
fun artistGroupFor(
    tracks: List<Track>,
    name: String,
    parsing: ArtistParsing = DEFAULT_ARTIST_PARSING,
): ArtistGroup? {
    val target = name.trim().lowercase(Locale.ROOT)
    if (target.isEmpty()) return null
    val namesOf = { track: Track -> trackArtistLinks(track) + artistNamesFor(track, parsing) }
    val list = tracks.filter { track -> namesOf(track).any { it.lowercase(Locale.ROOT) == target } }
    if (list.isEmpty()) return null
    val spelling = list.mapNotNull { track -> namesOf(track).firstOrNull { it.lowercase(Locale.ROOT) == target } }
        .groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: name.trim()
    return ArtistGroup(
        name = spelling,
        tracks = sortByAlbumThenTrack(list),
        albumCount = list.map { albumGroupingKey(it, parsing) }.distinct().size,
    )
}

// --- Labels ------------------------------------------------------------------

/** "1 song" or "N songs". */
fun songCountLabel(count: Int): String = if (count == 1) "1 song" else "$count songs"

/** "1 album" or "N albums". */
fun albumCountLabel(count: Int): String = if (count == 1) "1 album" else "$count albums"

/** "1 folder" or "N folders". */
fun folderCountLabel(count: Int): String = if (count == 1) "1 folder" else "$count folders"

/** "N songs · 1 h 05 min" for a folder and everything inside it. */
fun folderSummary(node: FolderNode): String = "${songCountLabel(node.songCount)} · ${formatTotalDuration(node.durationMs)}"

/** A total length in minutes: "42 min", "1 h 05 min", or "<1 min" for under a minute. */
fun formatTotalDuration(ms: Long): String {
    val minutes = ms.coerceAtLeast(0L) / 60_000L
    if (minutes <= 0L) return "<1 min"
    val hours = minutes / 60
    val rest = minutes % 60
    return if (hours > 0) "$hours h ${rest.toString().padStart(2, '0')} min" else "$minutes min"
}
