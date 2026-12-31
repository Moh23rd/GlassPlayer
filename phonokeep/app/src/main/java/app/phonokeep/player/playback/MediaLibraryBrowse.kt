package app.phonokeep.player.playback

import app.phonokeep.player.Brand
import app.phonokeep.player.data.Track
import app.phonokeep.player.library.AlbumGroup
import app.phonokeep.player.library.ArtistGroup
import app.phonokeep.player.library.ArtistParsing
import app.phonokeep.player.library.DEFAULT_ARTIST_PARSING
import app.phonokeep.player.library.SortOrder
import app.phonokeep.player.library.groupAlbums
import app.phonokeep.player.library.groupArtists
import app.phonokeep.player.library.sortTracks
import app.phonokeep.player.mixes.PersonalMix
import app.phonokeep.player.playlist.Playlist
import app.phonokeep.player.playlist.SmartPlaylist
import app.phonokeep.player.playlist.smartPlaylistTracks
import java.util.Locale

/**
 * The browse tree the media library session offers to Android Auto, Android
 * Automotive OS and voice assistants. Plain Kotlin, so the tree and the search
 * can be unit tested: the service only turns [BrowseEntry] into media items.
 *
 * The tree: the root lists Artists, Albums, Playlists and the personal mixes
 * (Made For You). It has exactly four sections because Android Auto and
 * Android Automotive OS show at most four root tabs; a fifth section could be
 * dropped by the car. Artists hold their songs, albums hold their songs in
 * track order, playlists hold their songs in playlist order and mixes hold the
 * songs of the current rotation. Every level below a section folder can also
 * be played as a whole; the service expands a container into its songs when a
 * browser asks to play it.
 */
object BrowseIds {
    const val ROOT = "phonokeep/root"
    const val ARTISTS = "phonokeep/artists"
    const val ALBUMS = "phonokeep/albums"
    const val PLAYLISTS = "phonokeep/playlists"
    const val MIXES = "phonokeep/mixes"
    const val TRACK_PREFIX = "phonokeep/track/"
    const val ARTIST_PREFIX = "phonokeep/artist/"
    const val ALBUM_PREFIX = "phonokeep/album/"
    const val PLAYLIST_PREFIX = "phonokeep/playlist/"
    const val MIX_PREFIX = "phonokeep/mix/"

    fun track(id: Long): String = TRACK_PREFIX + id

    fun artist(name: String): String = ARTIST_PREFIX + name

    fun album(key: String): String = ALBUM_PREFIX + key

    fun playlist(id: String): String = PLAYLIST_PREFIX + id

    fun mix(key: String): String = MIX_PREFIX + key

    /**
     * The song id of a track media id, or of a plain MediaStore id like the ones
     * the app's own queue uses. Null for every other media id.
     */
    fun trackIdOf(mediaId: String): Long? {
        if (mediaId.startsWith(TRACK_PREFIX)) return mediaId.removePrefix(TRACK_PREFIX).toLongOrNull()
        return mediaId.toLongOrNull()
    }
}

/** What a browse entry is, so the service can give it the right media type. */
enum class BrowseKind { Root, Artists, Albums, Playlists, Mixes, Artist, Album, Playlist, Mix, Track }

/**
 * One item of the browse tree. [track] is set for playable song entries.
 * [playable] is true when the entry can start playback: a song, or a
 * container with at least one song (played as its whole list in order).
 */
data class BrowseEntry(
    val id: String,
    val title: String,
    val kind: BrowseKind,
    val artist: String = "",
    val album: String = "",
    val playable: Boolean = false,
    val artworkUri: String = "",
    val track: Track? = null,
)

/**
 * The library as one browse session sees it. Built by [buildBrowseSnapshot];
 * lookups are plain map finds, so the service can answer a browse call from
 * the same data until the snapshot is rebuilt.
 */
class BrowseSnapshot(
    private val allTracks: List<Track>,
    private val ordering: List<Track>,
    private val artists: List<ArtistGroup>,
    private val albums: List<AlbumGroup>,
    private val playlists: List<Playlist>,
    private val smartPlaylists: List<SmartPlaylist>,
    private val mixes: List<PersonalMix>,
    private val likedIds: Set<Long>,
    private val nowSec: Long,
    private val labels: Map<String, String>,
    private val mixLabels: Map<String, String>,
    private val tracksById: Map<Long, Track>,
) {
    private fun trackEntry(track: Track) = BrowseEntry(
        id = BrowseIds.track(track.id),
        title = track.title,
        kind = BrowseKind.Track,
        artist = track.artist,
        album = track.album,
        playable = true,
        artworkUri = track.uri,
        track = track,
    )

    private fun artistEntry(group: ArtistGroup) = BrowseEntry(
        id = BrowseIds.artist(group.name),
        title = group.name,
        kind = BrowseKind.Artist,
        artist = group.name,
        playable = group.tracks.isNotEmpty(),
        artworkUri = group.tracks.firstOrNull()?.uri.orEmpty(),
    )

    private fun albumEntry(group: AlbumGroup) = BrowseEntry(
        id = BrowseIds.album(group.key),
        title = group.title,
        kind = BrowseKind.Album,
        artist = group.artist,
        album = group.title,
        playable = group.tracks.isNotEmpty(),
        artworkUri = group.cover.uri,
    )

    private fun regularTracks(playlist: Playlist): List<Track> =
        playlist.trackIds.mapNotNull { tracksById[it] }

    private fun smartTracks(smart: SmartPlaylist): List<Track> =
        smartPlaylistTracks(allTracks, smart.rules, likedIds, nowSec)

    private fun playlistEntry(playlist: Playlist): BrowseEntry {
        val tracks = regularTracks(playlist)
        return BrowseEntry(
            id = BrowseIds.playlist(playlist.id),
            title = playlist.name,
            kind = BrowseKind.Playlist,
            playable = tracks.isNotEmpty(),
            artworkUri = tracks.firstOrNull()?.uri.orEmpty(),
        )
    }

    private fun smartEntry(smart: SmartPlaylist): BrowseEntry {
        val tracks = smartTracks(smart)
        return BrowseEntry(
            id = BrowseIds.playlist(smart.id),
            title = smart.name,
            kind = BrowseKind.Playlist,
            playable = tracks.isNotEmpty(),
            artworkUri = tracks.firstOrNull()?.uri.orEmpty(),
        )
    }

    private fun mixEntry(mix: PersonalMix) = BrowseEntry(
        id = BrowseIds.mix(mix.key),
        title = mixLabels[mix.key] ?: mix.title,
        kind = BrowseKind.Mix,
        playable = mix.tracks.isNotEmpty(),
        artworkUri = mix.tracks.firstOrNull()?.uri.orEmpty(),
    )

    // The four root tabs. Android Auto shows at most four root children, so the
    // root has no more than that and the mixes tab is never the one dropped.
    private val sectionEntries: List<BrowseEntry> by lazy {
        listOf(
            BrowseEntry(BrowseIds.ARTISTS, labels[BrowseIds.ARTISTS].orEmpty(), BrowseKind.Artists),
            BrowseEntry(BrowseIds.ALBUMS, labels[BrowseIds.ALBUMS].orEmpty(), BrowseKind.Albums),
            BrowseEntry(BrowseIds.PLAYLISTS, labels[BrowseIds.PLAYLISTS].orEmpty(), BrowseKind.Playlists),
            BrowseEntry(BrowseIds.MIXES, labels[BrowseIds.MIXES].orEmpty(), BrowseKind.Mixes),
        )
    }

    /** The top of the tree: the app itself. */
    fun root(): BrowseEntry = BrowseEntry(BrowseIds.ROOT, Brand.NAME, BrowseKind.Root)

    private fun artistByName(name: String): ArtistGroup? = artists.firstOrNull { it.name == name }

    private fun albumByKey(key: String): AlbumGroup? = albums.firstOrNull { it.key == key }

    private fun mixByKey(key: String): PersonalMix? = mixes.firstOrNull { it.key == key }

    private fun playlistById(id: String): Playlist? = playlists.firstOrNull { it.id == id }

    private fun smartById(id: String): SmartPlaylist? = smartPlaylists.firstOrNull { it.id == id }

    private fun playlistChildren(id: String): List<BrowseEntry>? =
        playlistById(id)?.let { regularTracks(it) }?.map(::trackEntry)
            ?: smartById(id)?.let { smartTracks(it) }?.map(::trackEntry)

    /**
     * The children of [parentId]: the root sections, then the songs of an
     * artist, album, playlist or mix. Null when [parentId] is not a node with
     * children.
     */
    fun children(parentId: String): List<BrowseEntry>? = when {
        parentId == BrowseIds.ROOT -> sectionEntries
        parentId == BrowseIds.ARTISTS -> artists.map(::artistEntry)
        parentId == BrowseIds.ALBUMS -> albums.map(::albumEntry)
        parentId == BrowseIds.PLAYLISTS -> playlists.map(::playlistEntry) + smartPlaylists.map(::smartEntry)
        parentId == BrowseIds.MIXES -> mixes.map(::mixEntry)
        parentId.startsWith(BrowseIds.ARTIST_PREFIX) ->
            artistByName(parentId.removePrefix(BrowseIds.ARTIST_PREFIX))?.tracks?.map(::trackEntry)
        parentId.startsWith(BrowseIds.ALBUM_PREFIX) ->
            albumByKey(parentId.removePrefix(BrowseIds.ALBUM_PREFIX))?.tracks?.map(::trackEntry)
        parentId.startsWith(BrowseIds.PLAYLIST_PREFIX) ->
            playlistChildren(parentId.removePrefix(BrowseIds.PLAYLIST_PREFIX))
        parentId.startsWith(BrowseIds.MIX_PREFIX) ->
            mixByKey(parentId.removePrefix(BrowseIds.MIX_PREFIX))?.tracks?.map(::trackEntry)
        else -> null
    }

    /** One node by its media id, or null when the id is not part of the tree. */
    fun item(id: String): BrowseEntry? = when {
        id == BrowseIds.ROOT -> root()
        id == BrowseIds.ARTISTS || id == BrowseIds.ALBUMS || id == BrowseIds.PLAYLISTS || id == BrowseIds.MIXES ->
            sectionEntries.firstOrNull { it.id == id }
        id.startsWith(BrowseIds.ARTIST_PREFIX) ->
            artistByName(id.removePrefix(BrowseIds.ARTIST_PREFIX))?.let(::artistEntry)
        id.startsWith(BrowseIds.ALBUM_PREFIX) ->
            albumByKey(id.removePrefix(BrowseIds.ALBUM_PREFIX))?.let(::albumEntry)
        id.startsWith(BrowseIds.PLAYLIST_PREFIX) ->
            id.removePrefix(BrowseIds.PLAYLIST_PREFIX).let { pid ->
                playlistById(pid)?.let(::playlistEntry) ?: smartById(pid)?.let(::smartEntry)
            }
        id.startsWith(BrowseIds.MIX_PREFIX) ->
            mixByKey(id.removePrefix(BrowseIds.MIX_PREFIX))?.let(::mixEntry)
        id.startsWith(BrowseIds.TRACK_PREFIX) ->
            BrowseIds.trackIdOf(id)?.let(tracksById::get)?.let(::trackEntry)
        else -> null
    }

    /**
     * The songs to play for [mediaId]: a song, or every song of a playable
     * container in play order. Null when the id cannot be played. A plain
     * MediaStore song id (the app's own queue item) plays that song too.
     */
    fun tracksFor(mediaId: String): List<Track>? = when {
        mediaId.startsWith(BrowseIds.ARTIST_PREFIX) ->
            artistByName(mediaId.removePrefix(BrowseIds.ARTIST_PREFIX))?.tracks
        mediaId.startsWith(BrowseIds.ALBUM_PREFIX) ->
            albumByKey(mediaId.removePrefix(BrowseIds.ALBUM_PREFIX))?.tracks
        mediaId.startsWith(BrowseIds.PLAYLIST_PREFIX) ->
            mediaId.removePrefix(BrowseIds.PLAYLIST_PREFIX).let { pid ->
                playlistById(pid)?.let(::regularTracks) ?: smartById(pid)?.let(::smartTracks)
            }
        mediaId.startsWith(BrowseIds.MIX_PREFIX) ->
            mixByKey(mediaId.removePrefix(BrowseIds.MIX_PREFIX))?.tracks
        else -> BrowseIds.trackIdOf(mediaId)?.let(tracksById::get)?.let { listOf(it) }
    }

    /**
     * Songs, albums, artists, playlists and mixes that match [query], songs
     * first. Matching ignores case and looks in titles, artists and albums.
     */
    fun search(query: String): List<BrowseEntry> {
        val needle = query.trim().lowercase(Locale.ROOT)
        if (needle.isEmpty()) return emptyList()
        fun matches(text: String): Boolean = text.lowercase(Locale.ROOT).contains(needle)
        val songs = ordering
            .filter { matches(it.title) || matches(it.artist) || matches(it.album) }
            .map(::trackEntry)
        val albums = albums
            .filter { matches(it.title) || matches(it.artist) }
            .map(::albumEntry)
        val artists = artists
            .filter { matches(it.name) }
            .map(::artistEntry)
        val playlistEntries = playlists
            .filter { matches(it.name) }
            .map(::playlistEntry) + smartPlaylists.filter { matches(it.name) }.map(::smartEntry)
        val mixEntries = mixes
            .filter { matches(mixLabels[it.key] ?: it.title) }
            .map(::mixEntry)
        return songs + albums + artists + playlistEntries + mixEntries
    }
}

/**
 * One page of [entries]. Media3 pages start at 0; a page size of 0 or less
 * asks for everything. An empty list means the page is past the end.
 */
fun browsePage(entries: List<BrowseEntry>, page: Int, pageSize: Int): List<BrowseEntry> {
    if (entries.isEmpty()) return emptyList()
    val size = if (pageSize <= 0) entries.size else pageSize
    val index = page.coerceAtLeast(0)
    val from = index.toLong() * size
    if (from >= entries.size) return emptyList()
    val start = from.toInt()
    return entries.subList(start, minOf(start + size, entries.size))
}

/**
 * Builds the browse snapshot from the visible library songs, the saved
 * playlists, the liked songs and the personal mixes. [localize] turns the app's
 * section and mix labels into the app language; names of songs, artists,
 * albums and playlists are shown as they are.
 */
fun buildBrowseSnapshot(
    tracks: List<Track>,
    playlists: List<Playlist>,
    smartPlaylists: List<SmartPlaylist>,
    likedIds: Set<Long>,
    mixes: List<PersonalMix>,
    parsing: ArtistParsing = DEFAULT_ARTIST_PARSING,
    nowSec: Long = System.currentTimeMillis() / 1000L,
    localize: (String) -> String = { it },
): BrowseSnapshot {
    val labels = mapOf(
        BrowseIds.ARTISTS to localize("Artists"),
        BrowseIds.ALBUMS to localize("Albums"),
        BrowseIds.PLAYLISTS to localize("Playlists"),
        BrowseIds.MIXES to localize("Made For You"),
    )
    val mixLabels = mixes.associate { it.key to localize(it.title) }
    return BrowseSnapshot(
        allTracks = tracks,
        ordering = sortTracks(tracks, SortOrder.Title),
        artists = groupArtists(tracks, parsing),
        albums = groupAlbums(tracks, parsing),
        playlists = playlists,
        smartPlaylists = smartPlaylists,
        mixes = mixes,
        likedIds = likedIds,
        nowSec = nowSec,
        labels = labels,
        mixLabels = mixLabels,
        tracksById = tracks.associateBy { it.id },
    )
}
