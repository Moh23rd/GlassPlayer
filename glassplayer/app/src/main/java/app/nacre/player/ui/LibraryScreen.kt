package app.nacre.player.ui

import app.nacre.player.ui.icons.GenIcons as Icons

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.nacre.player.data.Track
import app.nacre.player.library.AlbumGroup
import app.nacre.player.library.ArtistParsing
import app.nacre.player.library.FolderNode
import app.nacre.player.library.LibrarySection
import app.nacre.player.library.ROOT_FOLDER_NAME
import app.nacre.player.library.SortOrder
import app.nacre.player.library.albumCountLabel
import app.nacre.player.library.applyLibraryFilters
import app.nacre.player.library.buildFolderTree
import app.nacre.player.library.folderCountLabel
import app.nacre.player.library.groupAlbums
import app.nacre.player.library.groupArtists
import app.nacre.player.library.groupGenres
import app.nacre.player.library.songCountLabel
import app.nacre.player.library.sortTracks
import app.nacre.player.library.subtreeTracks
import app.nacre.player.player.PlayerController
import app.nacre.player.settings.AppSettings
import app.nacre.player.settings.LikedStore
import dev.supergooey.materialglass.components.GlassFabMenu
import dev.supergooey.materialglass.components.GlassFabMenuItem
import dev.supergooey.materialglass.components.GlassFabSize
import dev.supergooey.materialglass.components.GlassRadialMenu
import dev.supergooey.materialglass.components.GlassRadialMenuItem
import dev.supergooey.materialglass.components.GlassRadialMenuState
import dev.supergooey.materialglass.components.glassRadialMenuSource
import dev.supergooey.materialglass.glass.GlassScope

/**
 * The Library tab. Without a section it is the Library home page: a plain list
 * of the sections (Songs, Albums, Artists, Genres, Folders, Liked, Playlists)
 * and a two-column "Recently Added" grid of album covers. Tapping a section
 * opens its own page ([LibrarySection]) with a back button. Albums show as a
 * two-column cover grid; the other sections list songs or groups.
 *
 * Every page scrolls edge to edge behind the floating [PageTopBar]: the list
 * keeps [LocalShellTopInset] clear at the top, and the bar's progressive blur
 * keeps the status bar readable as content passes under it. Glass stays on the
 * floating controls only: the top-bar buttons, the "Play all / Shuffle all"
 * split button and the sort menu.
 *
 * Songs pass the Library filters from Settings → Library → Library filters
 * before they are listed or grouped; a "N songs hidden by library filters"
 * row in Songs opens Settings. Albums and artists are grouped with the saved
 * artist parsing (Settings → Library → Artist parsing). Liked and Playlists
 * use the whole library.
 */
@Composable
fun GlassScope.LibraryTab(
    controller: PlayerController,
    tracks: List<Track>,
    loading: Boolean,
    hasPermission: Boolean,
    denied: Boolean,
    section: LibrarySection?,
    onSectionChange: (LibrarySection?) -> Unit,
    onOpenDetail: (LibraryDetail) -> Unit,
    onOpenNowPlaying: () -> Unit,
    onOpenSettings: () -> Unit,
    onRequestPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
) {
    val filter = AppSettings.libraryFilterState
    val parsing = AppSettings.artistParsingState
    val visibleTracks = remember(tracks, filter, parsing) { applyLibraryFilters(tracks, filter, parsing) }
    val hiddenCount = tracks.size - visibleTracks.size
    val onBack: (() -> Unit)? = if (section != null) ({ onSectionChange(null) }) else null

    Box(modifier = Modifier.fillMaxSize()) {
        when {
            loading -> NacreLoading(
                message = "Reading your library…",
                modifier = Modifier.align(Alignment.Center),
            )

            !hasPermission -> LibraryAccessState(
                denied = denied,
                onRequestPermission = onRequestPermission,
                onOpenAppSettings = onOpenAppSettings,
                modifier = Modifier.align(Alignment.Center),
            )

            tracks.isEmpty() -> NoTracksState(Modifier.align(Alignment.Center))

            section == null -> LibraryHome(
                visibleTracks = visibleTracks,
                parsing = parsing,
                onOpenSection = { onSectionChange(it) },
                onOpenAlbum = { key -> onOpenDetail(LibraryDetail.Album(key)) },
            )

            else -> SectionPage(
                section = section,
                controller = controller,
                tracks = tracks,
                visibleTracks = visibleTracks,
                hiddenCount = hiddenCount,
                parsing = parsing,
                onOpenDetail = onOpenDetail,
                onOpenNowPlaying = onOpenNowPlaying,
                onOpenSettings = onOpenSettings,
            )
        }
        PageTopBar(
            title = section?.label ?: "Library",
            modifier = Modifier.align(Alignment.TopCenter),
            onBack = onBack,
            onOpenSettings = onOpenSettings,
        )
    }
}

// --- Library home -------------------------------------------------------------

/** The Library home page: the section list, then the Recently Added album grid. */
@Composable
private fun LibraryHome(
    visibleTracks: List<Track>,
    parsing: ArtistParsing,
    onOpenSection: (LibrarySection) -> Unit,
    onOpenAlbum: (String) -> Unit,
) {
    val recentlyAdded = remember(visibleTracks, parsing) {
        groupAlbums(visibleTracks, parsing).sortedByDescending { album -> album.tracks.maxOf { it.dateAddedSec } }
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = LocalShellTopInset.current + 8.dp,
            bottom = LocalShellBottomInset.current + 24.dp,
        ),
    ) {
        items(LibrarySection.entries, key = { item -> "category-${item.name}" }) { item ->
            LibraryCategoryRow(section = item, onClick = { onOpenSection(item) })
        }
        if (recentlyAdded.isNotEmpty()) {
            item(key = "recently-added-title") {
                Text(
                    text = "Recently Added",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 26.dp, bottom = 12.dp),
                )
            }
            items(recentlyAdded.chunked(2), key = { chunk -> "recently-added-${chunk.first().key}" }) { chunk ->
                AlbumGridRow(chunk = chunk, onOpenAlbum = onOpenAlbum)
            }
        }
    }
}

/** One section row on the Library home page: icon, name and a chevron. */
@Composable
private fun LibraryCategoryRow(section: LibrarySection, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 20.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = section.icon(),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(NacreIconSize.large),
        )
        Spacer(Modifier.width(14.dp))
        Text(
            text = section.label,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            modifier = Modifier.size(NacreIconSize.medium),
        )
    }
}

/** One row of the two-column album grid: two cells, or one and a filler. */
@Composable
private fun AlbumGridRow(chunk: List<AlbumGroup>, onOpenAlbum: (String) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, bottom = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        chunk.forEach { album ->
            AlbumGridCell(
                album = album,
                onClick = { onOpenAlbum(album.key) },
                modifier = Modifier.weight(1f),
            )
        }
        if (chunk.size == 1) Spacer(Modifier.weight(1f))
    }
}

/** One album card: square cover, title and artist. */
@Composable
private fun AlbumGridCell(album: AlbumGroup, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(bottom = 4.dp),
    ) {
        AlbumArt(
            track = album.cover,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
            corner = 14.dp,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = album.title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = album.artist,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// --- Section pages --------------------------------------------------------------

/** The page of one Library section: Songs, Albums, Artists, Genres, Folders, Liked or Playlists. */
@Composable
private fun GlassScope.SectionPage(
    section: LibrarySection,
    controller: PlayerController,
    tracks: List<Track>,
    visibleTracks: List<Track>,
    hiddenCount: Int,
    parsing: ArtistParsing,
    onOpenDetail: (LibraryDetail) -> Unit,
    onOpenNowPlaying: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    when (section) {
        LibrarySection.Songs -> SongsSection(
            controller = controller,
            tracks = visibleTracks,
            hiddenCount = hiddenCount,
            onOpenNowPlaying = onOpenNowPlaying,
            onOpenSettings = onOpenSettings,
        )

        LibrarySection.Albums -> AlbumsSection(
            tracks = visibleTracks,
            parsing = parsing,
            onOpenAlbum = { key -> onOpenDetail(LibraryDetail.Album(key)) },
        )

        LibrarySection.Artists -> ArtistsSection(
            tracks = visibleTracks,
            parsing = parsing,
            onOpenArtist = { name -> onOpenDetail(LibraryDetail.Artist(name)) },
        )

        LibrarySection.Genres -> GenresSection(
            tracks = visibleTracks,
            onOpenGenre = { name -> onOpenDetail(LibraryDetail.Genre(name)) },
        )

        LibrarySection.Folders -> FoldersSection(
            controller = controller,
            tracks = visibleTracks,
            onOpenFolder = { path -> onOpenDetail(LibraryDetail.Folder(path)) },
            onOpenNowPlaying = onOpenNowPlaying,
        )

        LibrarySection.Liked -> LikedSection(
            controller = controller,
            tracks = tracks,
            onOpenNowPlaying = onOpenNowPlaying,
        )

        LibrarySection.Playlists -> Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = LocalShellTopInset.current + 4.dp),
        ) {
            PlaylistsContent(
                controller = controller,
                tracks = tracks,
                onOpenPlaylist = { id -> onOpenDetail(LibraryDetail.Playlist(id)) },
                onOpenSmartPlaylist = { id -> onOpenDetail(LibraryDetail.SmartPlaylist(id)) },
            )
        }
    }
}

// --- Songs ---------------------------------------------------------------------

@Composable
private fun GlassScope.SongsSection(
    controller: PlayerController,
    tracks: List<Track>,
    hiddenCount: Int,
    onOpenNowPlaying: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    var sortOrder by rememberSaveable { mutableStateOf(SortOrder.Title) }
    var shuffleMode by rememberSaveable { mutableStateOf(false) }
    var fabExpanded by remember { mutableStateOf(false) }
    var detailsTrack by remember { mutableStateOf<Track?>(null) }
    var editorTrack by remember { mutableStateOf<Track?>(null) }
    val context = LocalContext.current
    val radial = remember { GlassRadialMenuState() }
    val notify = rememberNotifier()
    val songs = remember(tracks, sortOrder) { sortTracks(tracks, sortOrder) }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = LocalShellTopInset.current + 6.dp,
                bottom = LocalShellBottomInset.current + 88.dp,
                start = 8.dp,
                end = 8.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (hiddenCount > 0) {
                item(key = "hidden-notice") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "$hiddenCount ${if (hiddenCount == 1) "song" else "songs"} hidden by library filters",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onOpenSettings) { Text("Change") }
                    }
                }
            }
            items(songs, key = { it.id }) { track ->
                val playing = controller.currentTrack?.id == track.id && controller.isPlaying
                SongRow(
                    track = track,
                    playing = playing,
                    onClick = {
                        controller.playTrack(track, songs)
                        onOpenNowPlaying()
                    },
                    modifier = Modifier
                        .animateItem()
                        .glassRadialMenuSource(radial, key = track.id)
                        .graphicsLayer { alpha = if (radial.sourceKey == track.id) 0f else 1f },
                )
            }
        }

        // Bottom glass controls: Play all / shuffle split button and sort FAB menu.
        // A Box, not a Row: the closed FAB menu is as wide as its widest
        // label, so a Row would push the FAB past the trailing edge.
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, bottom = 16.dp + LocalShellBottomInset.current),
        ) {
            PlayAllButton(
                controller = controller,
                tracks = songs,
                shuffleMode = shuffleMode,
                onShuffleChange = { shuffleMode = it },
                onPlayed = onOpenNowPlaying,
                modifier = Modifier.align(Alignment.BottomStart),
            )
            GlassFabMenu(
                modifier = Modifier.align(Alignment.BottomEnd),
                expanded = fabExpanded,
                onExpandedChange = { fabExpanded = it },
                fabSize = GlassFabSize.Medium,
                appearance = NacreGlass.Lens,
                tintAlpha = NacreGlass.TintAlpha,
                fabIcon = { _ ->
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Sort,
                        contentDescription = "Sort songs",
                        modifier = Modifier.fillMaxSize(),
                    )
                },
            ) {
                SortOrder.entries.forEach { order ->
                    val selected = order == sortOrder
                    GlassFabMenuItem(
                        onClick = {
                            sortOrder = order
                            fabExpanded = false
                        },
                        icon = {
                            Icon(
                                imageVector = if (selected) Icons.Rounded.Check else order.icon(),
                                contentDescription = null,
                            )
                        },
                        text = { Text(order.label) },
                    )
                }
            }
        }

        // Long-press menu, drawn over the list.
        val radialTrack = radial.sourceKey?.let { key ->
            (key as? Long)?.let { id -> songs.firstOrNull { it.id == id } }
        }
        // Keep all four items defined while the menu is closed too. The menu
        // reads the item count when a long press opens it to lay out the arc,
        // so an empty closed list would leave it with no items to show.
        val playNextPainter = rememberVectorPainter(Icons.AutoMirrored.Rounded.PlaylistPlay)
        val queuePainter = rememberVectorPainter(Icons.AutoMirrored.Rounded.QueueMusic)
        val sharePainter = rememberVectorPainter(Icons.Rounded.Share)
        val infoPainter = rememberVectorPainter(Icons.Rounded.Info)
        val radialItems = listOf(
            GlassRadialMenuItem(playNextPainter, "Play next") {
                radialTrack?.let { track ->
                    controller.playNext(track)
                    notify("Playing next: ${track.title}")
                }
            },
            GlassRadialMenuItem(queuePainter, "Add to queue") {
                radialTrack?.let { track ->
                    controller.addToQueue(track)
                    notify("Added to queue: ${track.title}")
                }
            },
            GlassRadialMenuItem(sharePainter, "Share") {
                radialTrack?.let { track -> shareTrack(context, track) }
            },
            GlassRadialMenuItem(infoPainter, "Details") {
                radialTrack?.let { track -> detailsTrack = track }
            },
        )
        GlassRadialMenu(
            state = radial,
            items = radialItems,
            appearance = NacreGlass.Lens,
            tintAlpha = NacreGlass.TintAlpha,
            lifted = { key ->
                val track = (key as? Long)?.let { id -> songs.firstOrNull { it.id == id } }
                if (track != null) {
                    SongRow(track = track, playing = false, onClick = {}, showLike = false)
                }
            },
        )
    }

    detailsTrack?.let { track ->
        TrackDetailsDialog(
            track = track,
            onDismiss = { detailsTrack = null },
            onEditMetadata = {
                detailsTrack = null
                editorTrack = track
            },
        )
    }
    editorTrack?.let { track ->
        MetadataEditorDialog(track = track, onDismiss = { editorTrack = null })
    }
}

private fun SortOrder.icon(): ImageVector = when (this) {
    SortOrder.Title -> Icons.Rounded.SortByAlpha
    SortOrder.Artist -> Icons.Rounded.Person
    SortOrder.Recent -> Icons.Rounded.Schedule
}

// --- Albums, artists and genres ------------------------------------------------

@Composable
private fun AlbumsSection(tracks: List<Track>, parsing: ArtistParsing, onOpenAlbum: (String) -> Unit) {
    val albums = remember(tracks, parsing) { groupAlbums(tracks, parsing) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = LocalShellTopInset.current + 6.dp,
            bottom = LocalShellBottomInset.current + 24.dp,
        ),
    ) {
        items(albums.chunked(2), key = { chunk -> "album-${chunk.first().key}" }) { chunk ->
            AlbumGridRow(chunk = chunk, onOpenAlbum = onOpenAlbum)
        }
    }
}

@Composable
private fun ArtistsSection(tracks: List<Track>, parsing: ArtistParsing, onOpenArtist: (String) -> Unit) {
    val artists = remember(tracks, parsing) { groupArtists(tracks, parsing) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 8.dp,
            end = 8.dp,
            top = LocalShellTopInset.current + 6.dp,
            bottom = LocalShellBottomInset.current + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        items(artists, key = { it.name.lowercase() }) { artist ->
            LibraryGroupRow(
                title = artist.name,
                subtitle = "${songCountLabel(artist.tracks.size)} · ${albumCountLabel(artist.albumCount)}",
                onClick = { onOpenArtist(artist.name) },
                modifier = Modifier.animateItem(),
            ) {
                AlbumArt(track = artist.tracks.first(), modifier = Modifier.size(56.dp), corner = 28.dp)
            }
        }
    }
}

@Composable
private fun GenresSection(tracks: List<Track>, onOpenGenre: (String) -> Unit) {
    val genres = remember(tracks) { groupGenres(tracks) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 8.dp,
            end = 8.dp,
            top = LocalShellTopInset.current + 6.dp,
            bottom = LocalShellBottomInset.current + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        items(genres, key = { it.name.lowercase() }) { genre ->
            LibraryGroupRow(
                title = genre.name,
                subtitle = songCountLabel(genre.tracks.size),
                onClick = { onOpenGenre(genre.name) },
                modifier = Modifier.animateItem(),
            ) {
                LeadingIcon(icon = Icons.Rounded.Category)
            }
        }
    }
}

// --- Folders -------------------------------------------------------------------

@Composable
private fun GlassScope.FoldersSection(
    controller: PlayerController,
    tracks: List<Track>,
    onOpenFolder: (String) -> Unit,
    onOpenNowPlaying: () -> Unit,
) {
    val context = LocalContext.current
    val excluded = AppSettings.excludedFoldersState
    val root = remember(tracks, excluded) { buildFolderTree(tracks, excluded) }
    val playable = remember(root) { subtreeTracks(root) }
    var shuffleMode by rememberSaveable { mutableStateOf(false) }
    var showHidden by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 8.dp,
                end = 8.dp,
                top = LocalShellTopInset.current + 6.dp,
                bottom = LocalShellBottomInset.current + if (playable.isEmpty()) 24.dp else 88.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (excluded.isNotEmpty()) {
                item(key = "hidden-folders") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${folderCountLabel(excluded.size)} hidden",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { showHidden = true }) { Text("Show hidden") }
                    }
                }
            }
            items(root.folders, key = { it.path }) { node ->
                LibraryGroupRow(
                    title = node.name,
                    subtitle = folderSubtitle(node, withCounts = true),
                    onClick = { onOpenFolder(node.path) },
                ) {
                    FolderCover(node)
                }
            }
            if (root.tracks.isNotEmpty()) {
                item(key = "root-label") { SectionLabel("Files in $ROOT_FOLDER_NAME") }
                itemsIndexed(root.tracks, key = { _, track -> "root-${track.id}" }) { _, track ->
                    SongRow(
                        track = track,
                        playing = controller.currentTrack?.id == track.id && controller.isPlaying,
                        onClick = {
                            controller.playTrack(track, root.tracks)
                            onOpenNowPlaying()
                        },
                    )
                }
            }
        }
        if (playable.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 16.dp + LocalShellBottomInset.current),
            ) {
                PlayAllButton(
                    controller = controller,
                    tracks = playable,
                    shuffleMode = shuffleMode,
                    onShuffleChange = { shuffleMode = it },
                    onPlayed = onOpenNowPlaying,
                )
            }
        }
    }

    if (showHidden) {
        NacreAlertDialog(
            onDismissRequest = { showHidden = false },
            confirmButton = {
                TextButton(onClick = { showHidden = false }) { Text("Done") }
            },
            title = { Text("Hidden folders") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Hidden folders stay out of folder browsing. Restore one to show it again.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    excluded.sorted().forEach { path ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = path,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = { AppSettings.includeFolder(context, path) }) { Text("Restore") }
                        }
                    }
                }
            },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        )
    }
}

/** The picture of a folder row: the art of its first song, or a plain folder icon. */
@Composable
fun FolderCover(node: FolderNode, modifier: Modifier = Modifier) {
    val cover = node.cover
    if (cover != null) {
        AlbumArt(track = cover, modifier = modifier.size(56.dp), corner = 12.dp)
    } else {
        LeadingIcon(icon = Icons.Rounded.Folder, modifier = modifier, size = 56.dp)
    }
}

// --- Liked songs ----------------------------------------------------------------

@Composable
private fun GlassScope.LikedSection(
    controller: PlayerController,
    tracks: List<Track>,
    onOpenNowPlaying: () -> Unit,
) {
    val likedIds = LikedStore.ids
    val liked = remember(tracks, likedIds) { sortTracks(tracks.filter { it.id in likedIds }, SortOrder.Title) }
    if (liked.isEmpty()) {
        EmptyState(
            icon = Icons.Rounded.FavoriteBorder,
            title = "No liked songs yet",
            body = "Tap the heart on a song to add it here. Liked songs also play more often with the Favor liked songs shuffle rule.",
            modifier = Modifier.fillMaxSize(),
        )
        return
    }
    var shuffleMode by rememberSaveable { mutableStateOf(false) }
    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 8.dp,
                end = 8.dp,
                top = LocalShellTopInset.current + 6.dp,
                bottom = LocalShellBottomInset.current + 88.dp,
            ),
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
                tracks = liked,
                shuffleMode = shuffleMode,
                onShuffleChange = { shuffleMode = it },
                onPlayed = onOpenNowPlaying,
            )
        }
    }
}
