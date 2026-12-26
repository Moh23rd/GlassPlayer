package app.nacre.player.ui

import app.nacre.player.ui.icons.GenIcons as Icons

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import app.nacre.player.data.Track
import app.nacre.player.library.FolderNode
import app.nacre.player.library.LibraryCache
import app.nacre.player.library.albumCountLabel
import app.nacre.player.library.albumTitle
import app.nacre.player.library.applyLibraryFilters
import app.nacre.player.library.buildFolderTree
import app.nacre.player.library.findFolder
import app.nacre.player.library.folderCountLabel
import app.nacre.player.library.folderName
import app.nacre.player.library.formatTotalDuration
import app.nacre.player.library.groupAlbums
import app.nacre.player.library.groupArtists
import app.nacre.player.library.groupGenres
import app.nacre.player.library.songCountLabel
import app.nacre.player.library.sortTracks
import app.nacre.player.library.SortOrder
import app.nacre.player.library.subtreeTracks
import app.nacre.player.player.PlayerController
import app.nacre.player.settings.AppSettings
import app.nacre.player.settings.LikedStore
import dev.supergooey.materialglass.components.GlassButtonSize
import dev.supergooey.materialglass.components.GlassIconButton
import dev.supergooey.materialglass.components.GlassIconButtonWidth
import dev.supergooey.materialglass.glass.GlassScope

/**
 * The screens that open from a Library section: an album, an artist, a genre,
 * a folder, Liked songs and Playlists. Each has its own top bar with a glass
 * back button, the settings button, and any list sits on the calm backdrop
 * with the persistent mini-player below.
 *
 * Album, artist, genre and folder details use the songs that pass the Library
 * filters (Settings → Library → Library filters) and group albums and artists
 * with the saved artist parsing (Settings → Library → Artist parsing), so a
 * detail screen always matches the list it was opened from. Liked songs and
 * playlists use the whole library.
 *
 * Artist and genre screens have a "Start artist radio" / "Start genre radio"
 * chip at the top of the song list: it plays an endless local stream of that
 * artist's or genre's songs and similar songs from the whole library.
 */
sealed interface LibraryDetail {
    data class Album(val key: String) : LibraryDetail
    data class Artist(val name: String) : LibraryDetail
    data class Genre(val name: String) : LibraryDetail
    data class Folder(val path: String) : LibraryDetail
    data object Liked : LibraryDetail
    data object Playlists : LibraryDetail
    data class Playlist(val id: String) : LibraryDetail
    data class SmartPlaylist(val id: String) : LibraryDetail
}

/** The subtitle of a folder row: song and folder counts; with [withCounts] also the total length. */
fun folderSubtitle(node: FolderNode, withCounts: Boolean = false): String {
    val songs = songCountLabel(node.songCount)
    val base = if (node.folders.isEmpty()) songs else "$songs · ${folderCountLabel(node.folders.size)}"
    return if (withCounts) "$base · ${formatTotalDuration(node.durationMs)}" else base
}

/** The detail screen for [detail]. */
@Composable
fun GlassScope.LibraryDetailScreen(
    controller: PlayerController,
    tracks: List<Track>,
    detail: LibraryDetail,
    applyFilters: Boolean = true,
    onBack: () -> Unit,
    onOpenDetail: (LibraryDetail) -> Unit,
    onOpenNowPlaying: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPlaylistEq: (String) -> Unit,
    onOpenArtist: (String) -> Unit = {},
) {
    val filter = AppSettings.libraryFilterState
    val parsing = AppSettings.artistParsingState
    val visibleTracks = remember(tracks, filter, parsing, applyFilters) {
        if (applyFilters) applyLibraryFilters(tracks, filter, parsing) else tracks
    }
    when (detail) {
        is LibraryDetail.Album -> AlbumDetail(controller, visibleTracks, detail.key, onBack, onOpenNowPlaying, onOpenSettings, onOpenArtist)
        is LibraryDetail.Artist -> ArtistDetail(controller, visibleTracks, detail.name, onBack, onOpenNowPlaying, onOpenSettings)
        is LibraryDetail.Genre -> GenreDetail(controller, visibleTracks, detail.name, onBack, onOpenNowPlaying, onOpenSettings)
        is LibraryDetail.Folder -> FolderDetail(controller, visibleTracks, detail.path, onBack, onOpenDetail, onOpenNowPlaying, onOpenSettings)
        LibraryDetail.Liked -> LikedDetail(controller, tracks, onBack, onOpenNowPlaying, onOpenSettings)
        LibraryDetail.Playlists -> PlaylistsDetailScreen(controller, tracks, onBack, onOpenDetail, onOpenNowPlaying, onOpenSettings)
        is LibraryDetail.Playlist -> PlaylistDetailScreen(controller, tracks, detail.id, onBack, onOpenNowPlaying, onOpenSettings, onOpenPlaylistEq)
        is LibraryDetail.SmartPlaylist -> SmartPlaylistDetailScreen(controller, tracks, detail.id, onBack, onOpenNowPlaying, onOpenSettings)
    }
}

@Composable
fun GlassScope.DetailHeader(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
) {
    val chrome = rememberShellNavColours()
    // Glass action row on top, then the editorial title block at full width so
    // long album, artist and folder names get two lines even on narrow phones.
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassIconButton(
                onClick = onBack,
                size = GlassButtonSize.Medium,
                width = GlassIconButtonWidth.Default,
                containerColor = chrome.tint,
                contentColor = chrome.content,
                tintAlpha = 1f,
                appearance = NacreGlass.Lens,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    modifier = Modifier.size(NacreIconSize.large),
                )
            }
            Spacer(Modifier.weight(1f))
            if (trailing != null) {
                trailing()
                Spacer(Modifier.width(8.dp))
            }
            ProfileAvatarButton(onClick = onOpenSettings)
        }
        Column(modifier = Modifier.padding(start = 6.dp, end = 8.dp, top = 2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// --- Album -------------------------------------------------------------------

@Composable
private fun GlassScope.AlbumDetail(
    controller: PlayerController,
    tracks: List<Track>,
    key: String,
    onBack: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenArtist: (String) -> Unit = {},
) {
    val parsing = AppSettings.artistParsingState
    val album = remember(tracks, key, parsing) { groupAlbums(tracks, parsing).firstOrNull { it.key == key } }
    Column(modifier = Modifier.fillMaxSize()) {
        DetailHeader(
            title = album?.title ?: "Album",
            subtitle = album?.let { "${it.artist} · ${songCountLabel(it.tracks.size)}" } ?: "Not in the library",
            onBack = onBack,
            onOpenSettings = onOpenSettings,
        )
        if (album == null) {
            EmptyState(
                icon = Icons.Rounded.Album,
                title = "Album not found",
                body = "This album is no longer in your library.",
                modifier = Modifier.fillMaxSize(),
            )
            return@Column
        }
        val listState = rememberLazyListState()
        var shuffleMode by rememberSaveable { mutableStateOf(false) }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = LocalShellBottomInset.current + 88.dp),
            ) {
                item(key = "album-header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AlbumArt(track = album.cover, modifier = Modifier.size(112.dp), corner = 16.dp)
                        Spacer(Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = album.title,
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            // The artist line under the album title opens the
                            // artist page; the chevron marks it as a link.
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable { onOpenArtist(album.artist) }
                                    .padding(end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = album.artist,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = "Open artist",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Text(
                                text = "${songCountLabel(album.tracks.size)} · ${formatTotalDuration(album.tracks.sumOf { it.durationMs })}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                items(album.tracks, key = { it.id }) { track ->
                    SongRow(
                        track = track,
                        playing = controller.currentTrack?.id == track.id && controller.isPlaying,
                        onClick = {
                            controller.playTrack(track, album.tracks)
                            onOpenNowPlaying()
                        },
                        trackNumber = track.trackNumber,
                        modifier = Modifier
                            .animateItem()
                            .padding(horizontal = 8.dp),
                    )
                }
            }
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 16.dp + LocalShellBottomInset.current),
            ) {
                PlayAllButton(
                    controller = controller,
                    tracks = album.tracks,
                    shuffleMode = shuffleMode,
                    onShuffleChange = { shuffleMode = it },
                    onPlayed = onOpenNowPlaying,
                )
            }
        }
    }
}

// --- Artist and genre --------------------------------------------------------

@Composable
private fun GlassScope.ArtistDetail(
    controller: PlayerController,
    tracks: List<Track>,
    name: String,
    onBack: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val parsing = AppSettings.artistParsingState
    val artist = remember(tracks, name, parsing) {
        groupArtists(tracks, parsing).firstOrNull { it.name.equals(name, ignoreCase = true) }
    }
    Column(modifier = Modifier.fillMaxSize()) {
        DetailHeader(
            title = artist?.name ?: name,
            subtitle = artist?.let { "${songCountLabel(it.tracks.size)} · ${albumCountLabel(it.albumCount)}" }
                ?: "Not in the library",
            onBack = onBack,
            onOpenSettings = onOpenSettings,
        )
        if (artist == null) {
            EmptyState(
                icon = Icons.Rounded.Album,
                title = "Artist not found",
                body = "This artist is no longer in your library.",
                modifier = Modifier.fillMaxSize(),
            )
            return@Column
        }
        DetailTrackList(
            controller = controller,
            tracks = artist.tracks,
            onOpenNowPlaying = onOpenNowPlaying,
            secondary = { albumTitle(it) },
            radioLabel = "Start artist radio",
            onStartRadio = {
                controller.startRadioFromArtist(artist.name, LibraryCache.tracks.ifEmpty { tracks })
                onOpenNowPlaying()
            },
        )
    }
}

@Composable
private fun GlassScope.GenreDetail(
    controller: PlayerController,
    tracks: List<Track>,
    name: String,
    onBack: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val genre = remember(tracks, name) {
        groupGenres(tracks).firstOrNull { it.name.equals(name, ignoreCase = true) }
    }
    Column(modifier = Modifier.fillMaxSize()) {
        DetailHeader(
            title = genre?.name ?: name,
            subtitle = genre?.let { songCountLabel(it.tracks.size) } ?: "Not in the library",
            onBack = onBack,
            onOpenSettings = onOpenSettings,
        )
        if (genre == null) {
            EmptyState(
                icon = Icons.Rounded.PlaylistPlay,
                title = "Genre not found",
                body = "This genre is no longer in your library.",
                modifier = Modifier.fillMaxSize(),
            )
            return@Column
        }
        DetailTrackList(
            controller = controller,
            tracks = genre.tracks,
            onOpenNowPlaying = onOpenNowPlaying,
            radioLabel = "Start genre radio",
            onStartRadio = {
                controller.startRadioFromGenre(genre.name, LibraryCache.tracks.ifEmpty { tracks })
                onOpenNowPlaying()
            },
        )
    }
}

/**
 * A list of songs with the floating Play all / Shuffle all button. With
 * [onStartRadio] set, a [radioLabel] chip at the top starts radio from this
 * list's artist or genre.
 */
@Composable
private fun GlassScope.DetailTrackList(
    controller: PlayerController,
    tracks: List<Track>,
    onOpenNowPlaying: () -> Unit,
    secondary: ((Track) -> String)? = null,
    radioLabel: String = "Start radio",
    onStartRadio: (() -> Unit)? = null,
) {
    var shuffleMode by rememberSaveable { mutableStateOf(false) }
    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 4.dp, bottom = LocalShellBottomInset.current + 88.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (onStartRadio != null) {
                item(key = "start-radio") {
                    NacreChip(
                        text = radioLabel,
                        selected = false,
                        icon = Icons.Rounded.Radio,
                        onClick = onStartRadio,
                        modifier = Modifier.padding(start = 8.dp, top = 8.dp, bottom = 2.dp),
                    )
                }
            }
            items(tracks, key = { it.id }) { track ->
                SongRow(
                    track = track,
                    playing = controller.currentTrack?.id == track.id && controller.isPlaying,
                    onClick = {
                        controller.playTrack(track, tracks)
                        onOpenNowPlaying()
                    },
                    secondary = secondary?.invoke(track),
                    modifier = Modifier.animateItem(),
                )
            }
        }
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 16.dp + LocalShellBottomInset.current),
        ) {
            PlayAllButton(
                controller = controller,
                tracks = tracks,
                shuffleMode = shuffleMode,
                onShuffleChange = { shuffleMode = it },
                onPlayed = onOpenNowPlaying,
            )
        }
    }
}

// --- Folder ------------------------------------------------------------------

@Composable
private fun GlassScope.FolderDetail(
    controller: PlayerController,
    tracks: List<Track>,
    path: String,
    onBack: () -> Unit,
    onOpenDetail: (LibraryDetail) -> Unit,
    onOpenNowPlaying: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    val notify = rememberNotifier()
    val excluded = AppSettings.excludedFoldersState
    val root = remember(tracks, excluded) { buildFolderTree(tracks, excluded) }
    val node = remember(root, path) { findFolder(root, path) }
    val folderPath = node?.path
    var shuffleMode by rememberSaveable { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxSize()) {
        DetailHeader(
            title = node?.name ?: folderName(path),
            subtitle = node?.let { folderSubtitle(it, withCounts = true) } ?: "Hidden or missing",
            onBack = onBack,
            onOpenSettings = onOpenSettings,
            trailing = if (folderPath != null && folderPath.isNotEmpty()) {
                {
                    val chrome = rememberShellNavColours()
                    GlassIconButton(
                        onClick = {
                            AppSettings.excludeFolder(context, folderPath)
                            notify("Folder hidden")
                            onBack()
                        },
                        size = GlassButtonSize.Medium,
                        width = GlassIconButtonWidth.Default,
                        containerColor = chrome.tint,
                        contentColor = chrome.content,
                        tintAlpha = 1f,
                        appearance = NacreGlass.Lens,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VisibilityOff,
                            contentDescription = "Hide folder",
                            modifier = Modifier.size(NacreIconSize.large),
                        )
                    }
                }
            } else {
                null
            },
        )
        if (node == null) {
            EmptyState(
                icon = Icons.Rounded.Folder,
                title = "Folder not found",
                body = "This folder is hidden or no longer in your library.",
                modifier = Modifier.fillMaxSize(),
            )
            return@Column
        }
        val playList = remember(node) { subtreeTracks(node) }
        val childFolders = node.folders
        val ownTracks = node.tracks
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 8.dp,
                    end = 8.dp,
                    top = 4.dp,
                    bottom = LocalShellBottomInset.current + if (playList.isEmpty()) 16.dp else 88.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                items(childFolders, key = { "folder-${it.path}" }) { child ->
                    LibraryGroupRow(
                        title = child.name,
                        subtitle = folderSubtitle(child, withCounts = true),
                        onClick = { onOpenDetail(LibraryDetail.Folder(child.path)) },
                    ) {
                        FolderCover(child)
                    }
                }
                if (ownTracks.isNotEmpty()) {
                    if (childFolders.isNotEmpty()) {
                        item(key = "songs-label") { SectionLabel("${songCountLabel(ownTracks.size)} in this folder") }
                    }
                    items(ownTracks, key = { "track-${it.id}" }) { track ->
                        SongRow(
                            track = track,
                            playing = controller.currentTrack?.id == track.id && controller.isPlaying,
                            onClick = {
                                controller.playTrack(track, playList)
                                onOpenNowPlaying()
                            },
                            trackNumber = track.trackNumber,
                            secondary = albumTitle(track),
                        )
                    }
                }
                if (childFolders.isEmpty() && ownTracks.isEmpty()) {
                    item(key = "empty") {
                        Text(
                            text = "This folder has no songs.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            }
            if (playList.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 16.dp + LocalShellBottomInset.current),
                ) {
                    PlayAllButton(
                        controller = controller,
                        tracks = playList,
                        shuffleMode = shuffleMode,
                        onShuffleChange = { shuffleMode = it },
                        onPlayed = onOpenNowPlaying,
                    )
                }
            }
        }
    }
}

// --- Liked and playlists -----------------------------------------------------

/** The Liked songs content, used by the Liked section and the Liked detail screen. */
@Composable
fun GlassScope.LikedContent(controller: PlayerController, tracks: List<Track>, onOpenNowPlaying: () -> Unit) {
    val likedIds = LikedStore.ids
    val liked = remember(tracks, likedIds) { sortTracks(tracks.filter { it.id in likedIds }, SortOrder.Title) }
    var shuffleMode by rememberSaveable { mutableStateOf(false) }
    if (liked.isEmpty()) {
        EmptyState(
            icon = Icons.Rounded.FavoriteBorder,
            title = "No liked songs yet",
            body = "Tap the heart on a song to add it here. Liked songs also play more often with the Favor liked songs shuffle rule.",
            modifier = Modifier.fillMaxSize(),
        )
        return
    }
    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 4.dp, bottom = LocalShellBottomInset.current + 88.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            items(liked, key = { it.id }) { track ->
                SongRow(
                    track = track,
                    playing = controller.currentTrack?.id == track.id && controller.isPlaying,
                    onClick = {
                        controller.playTrack(track, liked)
                        onOpenNowPlaying()
                    },
                )
            }
        }
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 16.dp + LocalShellBottomInset.current),
        ) {
            PlayAllButton(
                controller = controller,
                tracks = liked,
                shuffleMode = shuffleMode,
                onShuffleChange = { shuffleMode = it },
                onPlayed = onOpenNowPlaying,
            )
        }
    }
}

/** The Playlists content, used by the Playlists section and the Playlists detail screen. */
@Composable
fun GlassScope.LikedDetail(
    controller: PlayerController,
    tracks: List<Track>,
    onBack: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val likedIds = LikedStore.ids
    val count = remember(tracks, likedIds) { tracks.count { it.id in likedIds } }
    Column(modifier = Modifier.fillMaxSize()) {
        DetailHeader(
            title = "Liked",
            subtitle = songCountLabel(count),
            onBack = onBack,
            onOpenSettings = onOpenSettings,
        )
        Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
            LikedContent(controller = controller, tracks = tracks, onOpenNowPlaying = onOpenNowPlaying)
        }
    }
}
