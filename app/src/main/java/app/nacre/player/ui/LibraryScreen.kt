package app.nacre.player.ui

import app.nacre.player.ui.icons.Lucide as Icons

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.nacre.player.data.Track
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
import dev.supergooey.materialglass.components.GlassFabMenu
import dev.supergooey.materialglass.components.GlassFabMenuItem
import dev.supergooey.materialglass.components.GlassFabSize
import dev.supergooey.materialglass.components.GlassRadialMenu
import dev.supergooey.materialglass.components.GlassRadialMenuItem
import dev.supergooey.materialglass.components.GlassRadialMenuState
import dev.supergooey.materialglass.components.glassRadialMenuSource
import dev.supergooey.materialglass.glass.GlassScope
import kotlinx.coroutines.launch

/**
 * The Library tab: the songs on this phone, grouped into sections. A row of
 * plain Material chips picks the section: Songs, Albums, Artists, Genres,
 * Folders, Liked or Playlists. Albums, artists, genres and folders open their
 * own detail screens (see [LibraryDetailScreen]); Playlists shows the playlist
 * cards and opens each playlist's detail screen.
 *
 * The songs pass the Library filters from Settings → Library → Library
 * filters before they are grouped; a "N songs hidden by library filters" row
 * with Change opens Settings. Liked and Playlists use the whole library.
 * Albums and artists are grouped with the saved artist parsing
 * (Settings → Library → Artist parsing).
 *
 * Glass stays on the fixed floating controls: the sidebar and settings
 * buttons in the header, the "Play all / Shuffle all" split button and the
 * sort menu. Lists and chips are plain content.
 */
@Composable
fun GlassScope.LibraryTab(
    controller: PlayerController,
    tracks: List<Track>,
    loading: Boolean,
    hasPermission: Boolean,
    denied: Boolean,
    section: LibrarySection,
    onSectionChange: (LibrarySection) -> Unit,
    onOpenDetail: (LibraryDetail) -> Unit,
    onOpenNowPlaying: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSidebar: (() -> Unit)?,
    onRequestPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
) {
    val filter = AppSettings.libraryFilterState
    val parsing = AppSettings.artistParsingState
    val visibleTracks = remember(tracks, filter, parsing) { applyLibraryFilters(tracks, filter, parsing) }
    val hiddenCount = tracks.size - visibleTracks.size
    val albumCount = remember(visibleTracks, parsing) { groupAlbums(visibleTracks, parsing).size }
    val subtitle = when {
        !hasPermission -> "Local music, on your phone"
        loading -> "Loading songs…"
        tracks.isEmpty() -> "No songs"
        hiddenCount > 0 -> "${songCountLabel(visibleTracks.size)} · ${albumCountLabel(albumCount)} · $hiddenCount hidden"
        else -> "${songCountLabel(tracks.size)} · ${albumCountLabel(albumCount)}"
    }
    val filteredSection = section != LibrarySection.Liked && section != LibrarySection.Playlists

    Column(modifier = Modifier.fillMaxSize()) {
        TabHeader(
            title = "Library",
            subtitle = subtitle,
            onOpenSidebar = onOpenSidebar,
            onOpenSettings = onOpenSettings,
        )
        SectionChips(selected = section, onSelect = onSectionChange)
        if (hasPermission && !loading && tracks.isNotEmpty() && filteredSection && hiddenCount > 0) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 8.dp),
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
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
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

                filteredSection && visibleTracks.isEmpty() -> EmptyState(
                    icon = Icons.Rounded.Search,
                    title = "No songs pass the filters",
                    body = "Library filters hide $hiddenCount of ${tracks.size} songs. Clear or lower them in Settings → Library → Library filters.",
                    modifier = Modifier.align(Alignment.Center),
                ) {
                    Button(onClick = onOpenSettings, shape = RoundedCornerShape(12.dp)) {
                        Text("Open library settings")
                    }
                }

                section == LibrarySection.Songs -> SongsSection(controller, visibleTracks, onOpenNowPlaying)
                section == LibrarySection.Albums -> AlbumsSection(visibleTracks, parsing) { key ->
                    onOpenDetail(LibraryDetail.Album(key))
                }
                section == LibrarySection.Artists -> ArtistsSection(visibleTracks, parsing) { name ->
                    onOpenDetail(LibraryDetail.Artist(name))
                }
                section == LibrarySection.Genres -> GenresSection(visibleTracks) { name ->
                    onOpenDetail(LibraryDetail.Genre(name))
                }
                section == LibrarySection.Folders -> FoldersSection(
                    controller = controller,
                    tracks = visibleTracks,
                    onOpenFolder = { path -> onOpenDetail(LibraryDetail.Folder(path)) },
                    onOpenNowPlaying = onOpenNowPlaying,
                )

                section == LibrarySection.Liked -> LikedContent(controller, tracks, onOpenNowPlaying)
                else -> PlaylistsContent(
                    controller = controller,
                    tracks = tracks,
                    onOpenPlaylist = { id -> onOpenDetail(LibraryDetail.Playlist(id)) },
                    onOpenSmartPlaylist = { id -> onOpenDetail(LibraryDetail.SmartPlaylist(id)) },
                )
            }
        }
    }
}

/** The section picker: one Nacre chip per Library section in a single scrollable row. */
@Composable
private fun SectionChips(selected: LibrarySection, onSelect: (LibrarySection) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = NacreSpace.gutter, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        LibrarySection.entries.forEach { section ->
            NacreChip(
                text = section.label,
                selected = section == selected,
                onClick = { onSelect(section) },
            )
        }
    }
}

// --- Songs -------------------------------------------------------------------

@Composable
private fun GlassScope.SongsSection(controller: PlayerController, tracks: List<Track>, onOpenNowPlaying: () -> Unit) {
    var sortOrder by rememberSaveable { mutableStateOf(SortOrder.Title) }
    var shuffleMode by rememberSaveable { mutableStateOf(false) }
    var fabExpanded by remember { mutableStateOf(false) }
    var detailsTrack by remember { mutableStateOf<Track?>(null) }
    var editorTrack by remember { mutableStateOf<Track?>(null) }
    val context = LocalContext.current
    val radial = remember { GlassRadialMenuState() }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val notify = rememberNotifier()
    val songs = remember(tracks, sortOrder) { sortTracks(tracks, sortOrder) }
    val currentId = controller.currentTrack?.id

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (currentId != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 8.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = {
                            val index = songs.indexOfFirst { it.id == currentId }
                            if (index >= 0) {
                                scope.launch { listState.animateScrollToItem(index) }
                            } else {
                                notify("The current song is not in this list")
                            }
                        },
                    ) {
                        Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(NacreIconSize.small))
                        Spacer(Modifier.width(4.dp))
                        Text("Locate current song")
                    }
                }
            }
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    top = 4.dp,
                    bottom = LocalShellBottomInset.current + 88.dp,
                    start = 8.dp,
                    end = 8.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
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
        }

        // Bottom glass controls: Play all / shuffle split button and sort FAB menu.
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, bottom = 16.dp + LocalShellBottomInset.current),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            PlayAllButton(
                controller = controller,
                tracks = songs,
                shuffleMode = shuffleMode,
                onShuffleChange = { shuffleMode = it },
                onPlayed = onOpenNowPlaying,
            )
            GlassFabMenu(
                expanded = fabExpanded,
                onExpandedChange = { fabExpanded = it },
                fabSize = GlassFabSize.Medium,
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

// --- Albums, artists and genres ----------------------------------------------

@Composable
private fun AlbumsSection(tracks: List<Track>, parsing: ArtistParsing, onOpenAlbum: (String) -> Unit) {
    val albums = remember(tracks, parsing) { groupAlbums(tracks, parsing) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 8.dp,
            end = 8.dp,
            top = 4.dp,
            bottom = LocalShellBottomInset.current + 16.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        items(albums, key = { it.key }) { album ->
            LibraryGroupRow(
                title = album.title,
                subtitle = "${album.artist} · ${songCountLabel(album.tracks.size)}",
                onClick = { onOpenAlbum(album.key) },
                modifier = Modifier.animateItem(),
            ) {
                AlbumArt(track = album.cover, modifier = Modifier.size(56.dp), corner = 12.dp)
            }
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
            top = 4.dp,
            bottom = LocalShellBottomInset.current + 16.dp,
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
            top = 4.dp,
            bottom = LocalShellBottomInset.current + 16.dp,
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

// --- Folders -----------------------------------------------------------------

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
                top = 4.dp,
                bottom = LocalShellBottomInset.current + if (playable.isEmpty()) 16.dp else 88.dp,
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
