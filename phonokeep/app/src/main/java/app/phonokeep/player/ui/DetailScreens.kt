package app.phonokeep.player.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import app.phonokeep.player.data.Track
import app.phonokeep.player.library.ArtistPhotoStore
import app.phonokeep.player.library.FolderNode
import app.phonokeep.player.library.SortOrder
import app.phonokeep.player.library.albumKey
import app.phonokeep.player.library.artistGroupFor
import app.phonokeep.player.library.buildFolderTree
import app.phonokeep.player.library.filterTracks
import app.phonokeep.player.library.findFolder
import app.phonokeep.player.library.folderPageTitle
import app.phonokeep.player.library.folderSummary
import app.phonokeep.player.library.formatTime
import app.phonokeep.player.library.formatTotalDuration
import app.phonokeep.player.library.groupAlbums
import app.phonokeep.player.library.groupArtists
import app.phonokeep.player.library.groupGenres
import app.phonokeep.player.library.sortTracks
import app.phonokeep.player.library.subtreeTracks
import app.phonokeep.player.playlist.PlaylistStore
import app.phonokeep.player.playlist.buildPlaylistImport
import app.phonokeep.player.playlist.playlistSubtitle
import app.phonokeep.player.playlist.playlistTracks
import app.phonokeep.player.playlist.smartPlaylistTracks
import app.phonokeep.player.playlist.smartRuleSummary
import app.phonokeep.player.settings.AppSettings
import app.phonokeep.player.settings.LikedStore
import app.phonokeep.player.stats.playsLabel
import app.phonokeep.player.stats.recentlyPlayed
import app.phonokeep.player.stats.topSongs
import app.phonokeep.player.ui.theme.CodaLikeRed
import app.phonokeep.player.ui.theme.CodaTheme
import app.phonokeep.player.ui.theme.CodaType
import app.phonokeep.player.ui.theme.sized
import kotlinx.coroutines.launch

/** Row tap in a song list: picks or unpicks the song during selection, else runs [play]. */
private fun songRowClick(controller: CodaController, track: Track, selecting: Boolean, play: () -> Unit): () -> Unit = if (selecting) {
    { controller.toggleSelection(track.id) }
} else {
    play
}

/** Long-press and ellipsis action of a song row: hidden while songs are picked. */
private fun songMenu(controller: CodaController, track: Track, selecting: Boolean): (() -> Unit)? = if (selecting) {
    null
} else {
    { controller.sheet = CodaSheetState.TrackMenu(track) }
}

/** Top row of a detail page: back button, an optional trailing action and an in-page search field. */
@Composable
private fun DetailTopRow(
    controller: CodaController,
    query: String?,
    onQuery: (String) -> Unit,
    placeholder: String,
    circleBack: Boolean,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = CodaTheme.colors
    val focus = LocalFocusManager.current
    Column(Modifier.fillMaxWidth().padding(top = 2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BackButton(
                onBack = { controller.backDetail() },
                background = if (circleBack) colors.background.copy(alpha = 0.72f) else null,
            )
            if (trailing != null) {
                Spacer(Modifier.weight(1f))
                trailing()
            }
        }
        if (query != null) {
            SearchField(
                value = query,
                onValueChange = onQuery,
                placeholder = placeholder,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
                background = if (colors.dark) colors.surface else Color.White.copy(alpha = 0.62f),
                label = "Search",
                onSearch = { focus.clearFocus() },
            )
        }
    }
}

/**
 * Pencil button at the top right of an artist page. With no photo yet it opens the
 * photo picker; with a photo it shows a small menu to change or remove it.
 */
@Composable
private fun ArtistPhotoButton(name: String) {
    val context = LocalContext.current
    val colors = CodaTheme.colors
    val version = ArtistPhotoStore.version
    val hasPhoto = remember(name, version) { ArtistPhotoStore.hasPhoto(context, name) }
    var menuOpen by remember(name) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch { ArtistPhotoStore.save(context, name, uri) }
    }
    val pickPhoto: () -> Unit = {
        menuOpen = false
        runCatching { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    }
    val below = with(LocalDensity.current) { 46.dp.roundToPx() }
    Box {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(colors.background.copy(alpha = 0.72f))
                .tap { if (hasPhoto) menuOpen = true else pickPhoto() },
            contentAlignment = Alignment.Center,
        ) {
            CodaIcon(CodaIcons.Pencil, colors.accent, size = 21.dp, contentDescription = "Change photo")
        }
        if (menuOpen) {
            Popup(
                alignment = Alignment.TopEnd,
                offset = IntOffset(0, below),
                onDismissRequest = { menuOpen = false },
                properties = PopupProperties(focusable = true),
            ) {
                Column(
                    modifier = Modifier
                        .width(210.dp)
                        .shadow(16.dp, RoundedCornerShape(16.dp), clip = false, ambientColor = Color.Black.copy(alpha = 0.35f), spotColor = Color.Black.copy(alpha = 0.35f))
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.background)
                        .padding(vertical = 6.dp),
                ) {
                    PhotoMenuRow(CodaIcons.Pencil, "Change photo", colors.text) { pickPhoto() }
                    PhotoMenuRow(CodaIcons.Trash, "Remove photo", colors.accent) {
                        menuOpen = false
                        ArtistPhotoStore.remove(context, name)
                    }
                }
            }
        }
    }
}

/** One row of the artist photo menu: an icon and a label in the same [tint]. */
@Composable
private fun PhotoMenuRow(icon: ImageVector, label: String, tint: Color, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().tap(onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CodaIcon(icon, tint, size = 19.dp)
        CodaText(label, style = CodaType.Body.sized(16f), color = tint, maxLines = 1)
    }
}

/**
 * Big square cover art centred in a detail page. Every detail page uses the same
 * [sidePadding], [corner] and [glyphSize], so album, playlist, mix and collection
 * covers share one size and one corner while they move from page to page.
 */
@Composable
private fun HeroCover(art: ImageBitmap?, seed: String, glyph: ImageVector?, sidePadding: Int = 64, corner: Int = 22, glyphSize: Int = 56) {
    val maxSide = heroCoverMaxSide()
    Box(Modifier.fillMaxWidth().padding(top = 6.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .padding(horizontal = sidePadding.dp)
                .widthIn(max = maxSide)
                .fillMaxWidth()
                .aspectRatio(1f)
                .shadow(22.dp, RoundedCornerShape(corner.dp), clip = false, ambientColor = Color.Black.copy(alpha = 0.30f), spotColor = Color.Black.copy(alpha = 0.30f))
                .clip(RoundedCornerShape(corner.dp)),
        ) {
            ArtworkImage(art, Modifier.fillMaxSize(), corner = corner.dp, seed = seed, glyph = glyph, glyphSize = glyphSize.dp)
        }
    }
}

/**
 * Largest cover side on a detail page: 420dp on tall screens so big tablets do not
get a wall of artwork, and a compact cover on short landscape screens so the facts
 * and actions below stay in view.
 */
@Composable
private fun heroCoverMaxSide(): Dp {
    val cfg = LocalConfiguration.current
    val shortLandscape = cfg.screenHeightDp < 480 && cfg.screenWidthDp > cfg.screenHeightDp
    return if (shortLandscape) (cfg.screenHeightDp - 130).coerceIn(160, 300).dp else 420.dp
}

/** Album page: tinted backdrop, large cover, facts, actions and the numbered track list. */
@Composable
fun AlbumScreen(controller: CodaController, key: String) {
    val colors = CodaTheme.colors
    val tracks = controller.tracks
    val parsing = controller.parsing
    val album = remember(tracks, parsing, key) { groupAlbums(tracks, parsing).firstOrNull { it.key == key } }
    val hasMini = controller.player.currentTrack != null
    if (album == null) {
        PageScroll(chromeClearance(hasMini), onRefresh = { controller.refreshLibraryNow() }) {
            DetailTopRow(controller, null, {}, "", circleBack = false)
            EmptyState(CodaIcons.Album, "Album not found", "It may have been moved or removed from your library.")
        }
        return
    }
    val coverArt = rememberTrackArt(album.cover, 800)
    val backdropArt = rememberTrackArt(album.cover, 256)
    val palette = rememberPalette(album.cover)
    val artistArt = rememberArtistArt(album.artist, album.tracks.firstOrNull(), 96)
    val likedIds = controller.liked
    val allLiked = remember(album.tracks, likedIds) { album.tracks.isNotEmpty() && album.tracks.all { it.id in likedIds } }
    val variedArtists = remember(album.tracks) { album.tracks.map { it.artist.trim() }.distinct().size > 1 }
    val context = controller.context
    var query by remember { mutableStateOf("") }
    val visible = remember(album.tracks, query) { if (query.isBlank()) album.tracks else filterTracks(album.tracks, query) }
    val currentId = controller.player.currentTrack?.id
    val selecting = controller.selecting
    val selectedIds = controller.selectedIds

    Box(Modifier.fillMaxSize()) {
        LightArtBackdrop(backdropArt, palette, Modifier.matchParentSize())
        PageScroll(bottomPad = chromeClearance(hasMini), edgeTint = Color.Transparent, onRefresh = { controller.refreshLibraryNow() }) {
            if (selecting) {
                SelectionTopRow(controller, visible.map { it.id })
            } else {
                DetailTopRow(controller, query, { query = it }, "Search in album", circleBack = false, trailing = { SelectButton(controller) })
            }
            HeroCover(coverArt, album.title, CodaIcons.Album)
            Spacer(Modifier.height(16.dp))
            CodaText(
                album.title,
                style = CodaType.DetailTitle,
                textAlign = TextAlign.Center,
                maxLines = 2,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ArtworkImage(artistArt, Modifier.size(28.dp), shape = CircleShape, seed = album.artist, glyph = CodaIcons.User, glyphSize = 14.dp)
                Spacer(Modifier.width(4.dp))
                CodaText(
                    album.artist,
                    style = CodaType.CardTitle,
                    maxLines = 1,
                    // The padding sits inside the tap area, so the artist name is easy to hit.
                    modifier = Modifier.clip(RoundedCornerShape(50)).tap { controller.open(CodaDetail.Artist(album.artist)) }.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
            Spacer(Modifier.height(6.dp))
            CodaText(
                "${songsLabel(album.tracks.size)} · ${formatTotalDuration(album.tracks.sumOf { it.durationMs })}",
                style = CodaType.Secondary,
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircleButton(
                    icon = if (allLiked) CodaFilledIcons.Star else CodaIcons.Star,
                    onClick = { album.tracks.forEach { LikedStore.setLiked(context, it.id, !allLiked) } },
                    contentDescription = if (allLiked) "Remove from Liked Songs" else "Add to Liked Songs",
                    background = colors.background.copy(alpha = 0.72f),
                    tint = if (allLiked) CodaLikeRed else colors.text,
                    size = 46.dp,
                    iconSize = 21.dp,
                )
                Spacer(Modifier.width(12.dp))
                PlayPill(
                    text = "Play",
                    onClick = { controller.playAll(album.tracks) },
                    icon = CodaFilledIcons.Play,
                    background = colors.text,
                    foreground = colors.background,
                )
                Spacer(Modifier.width(12.dp))
                CircleButton(
                    icon = CodaIcons.More,
                    onClick = { controller.sheet = CodaSheetState.AlbumMenu(album.key) },
                    contentDescription = "More options",
                    background = colors.background.copy(alpha = 0.72f),
                    size = 46.dp,
                    iconSize = 21.dp,
                )
            }
            Spacer(Modifier.height(18.dp))
            visible.forEach { track ->
                TrackRow(
                    track = track,
                    onClick = songRowClick(controller, track, selecting) { controller.play(track, album.tracks) },
                    index = album.tracks.indexOf(track),
                    showArtwork = false,
                    subtitle = if (variedArtists) track.artist.trim() else "",
                    isActive = track.id == currentId,
                    onMore = songMenu(controller, track, selecting),
                    selecting = selecting,
                    selected = selecting && track.id in selectedIds,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
            if (visible.isEmpty()) {
                EmptyState(CodaIcons.Search, "No songs match", "Try another search in this album.")
            }
        }
    }
}

/** Artist page: circular portrait, facts, actions, top songs and the albums shelf. */
@Composable
fun ArtistScreen(controller: CodaController, name: String) {
    val colors = CodaTheme.colors
    val tracks = controller.tracks
    val parsing = controller.parsing
    val artist = remember(tracks, parsing, name) { artistGroupFor(tracks, name, parsing) }
    val hasMini = controller.player.currentTrack != null
    if (artist == null) {
        PageScroll(chromeClearance(hasMini), onRefresh = { controller.refreshLibraryNow() }) {
            DetailTopRow(controller, null, {}, "", circleBack = false)
            EmptyState(CodaIcons.Artist, "Artist not found", "It may have been moved or removed from your library.")
        }
        return
    }
    val lead = artist.tracks.firstOrNull()
    val portraitArt = rememberArtistArt(name, lead, 600)
    // The backdrop follows the artist's picture: the user's photo when one is set, else the
    // lead track's art. A changed photo loads again, so the blur and the gradient colours
    // take the new picture's colours at once.
    val palette = rememberImagePalette(portraitArt)
    val stats = controller.stats
    val ranked = remember(artist.tracks, stats) {
        val top = topSongs(stats, artist.tracks, 0L, Long.MAX_VALUE, 5).map { it.track }
        if (top.isNotEmpty()) top else artist.tracks.take(5)
    }
    val albums = remember(artist.tracks, parsing) { groupAlbums(artist.tracks, parsing) }
    val currentId = controller.player.currentTrack?.id
    val selecting = controller.selecting
    val selectedIds = controller.selectedIds

    Box(Modifier.fillMaxSize()) {
        LightArtBackdrop(portraitArt, palette, Modifier.matchParentSize())
        PageScroll(bottomPad = chromeClearance(hasMini), edgeTint = Color.Transparent, onRefresh = { controller.refreshLibraryNow() }) {
            if (selecting) {
                SelectionTopRow(controller, ranked.map { it.id })
            } else {
                DetailTopRow(
                    controller, null, {}, "", circleBack = false,
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SelectButton(controller, show = ranked.isNotEmpty())
                            ArtistPhotoButton(name)
                        }
                    },
                )
            }
            Box(Modifier.fillMaxWidth().padding(top = 6.dp), contentAlignment = Alignment.Center) {
                Box(
                    Modifier
                        .size(188.dp)
                        .shadow(22.dp, CircleShape, clip = false, ambientColor = Color.Black.copy(alpha = 0.30f), spotColor = Color.Black.copy(alpha = 0.30f))
                        .clip(CircleShape),
                ) {
                    ArtworkImage(portraitArt, Modifier.fillMaxSize(), shape = CircleShape, seed = name, glyph = CodaIcons.User, glyphSize = 72.dp)
                }
            }
            Spacer(Modifier.height(16.dp))
            CodaText(name, style = CodaType.DetailTitle, textAlign = TextAlign.Center, maxLines = 2, modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp))
            Spacer(Modifier.height(6.dp))
            CodaText(
                "${songsLabel(artist.tracks.size)} · ${albumsLabel(artist.albumCount)}",
                style = CodaType.Secondary,
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircleButton(
                    icon = CodaIcons.Shuffle,
                    onClick = { controller.shuffle(artist.tracks) },
                    contentDescription = "Shuffle",
                    background = colors.background.copy(alpha = 0.72f),
                    size = 46.dp,
                    iconSize = 20.dp,
                )
                Spacer(Modifier.width(12.dp))
                PlayPill(
                    text = "Play",
                    onClick = { controller.playAll(artist.tracks) },
                    icon = CodaFilledIcons.Play,
                    background = colors.text,
                    foreground = colors.background,
                )
            }
            SectionHeader(title = "Top Songs")
            ranked.forEach { track ->
                TrackRow(
                    track = track,
                    onClick = songRowClick(controller, track, selecting) { controller.play(track, artist.tracks) },
                    isActive = track.id == currentId,
                    onMore = songMenu(controller, track, selecting),
                    selecting = selecting,
                    selected = selecting && track.id in selectedIds,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
            if (albums.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                // Opens the albums of this artist only, not the whole library.
                SectionHeader(title = "Albums", onClick = { controller.open(CodaDetail.ArtistAlbums(name)) })
                ShelfRow {
                    items(albums, key = { it.key }) { album ->
                        AlbumShelfCard(album, onClick = { controller.open(CodaDetail.Album(album.key)) }, width = 148.dp)
                    }
                }
            }
        }
    }
}

/** Albums of one artist, opened from the Albums link on that artist's page. */
@Composable
fun ArtistAlbumsScreen(controller: CodaController, name: String) {
    val colors = CodaTheme.colors
    val tracks = controller.tracks
    val parsing = controller.parsing
    val albums = remember(tracks, parsing, name) {
        val artist = artistGroupFor(tracks, name, parsing)
        if (artist == null) emptyList() else groupAlbums(artist.tracks, parsing)
    }
    val hasMini = controller.player.currentTrack != null
    PageScroll(bottomPad = chromeClearance(hasMini), onRefresh = { controller.refreshLibraryNow() }) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BackButton(onBack = { controller.backDetail() })
            Column(Modifier.weight(1f).padding(start = 4.dp)) {
                CodaText("Albums", style = CodaType.DetailTitle, maxLines = 1)
                CodaText(
                    "$name · ${albumsLabel(albums.size)}",
                    style = CodaType.Secondary,
                    color = colors.textSecondary,
                    maxLines = 1,
                )
            }
        }
        if (albums.isEmpty()) {
            EmptyState(CodaIcons.Album, "Album not found", "It may have been moved or removed from your library.")
        } else {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                albums.chunked(2).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { album ->
                            Box(Modifier.weight(1f)) {
                                AlbumGridCell(album, onClick = { controller.open(CodaDetail.Album(album.key)) })
                            }
                        }
                        if (row.size == 1) Box(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

/** Items at the top of the playlist page that come before the song rows: the top row and the cover block. */
private const val PLAYLIST_HEADER_ITEMS = 2

/**
 * Playlist page: cover with the heart, creator line, actions and the numbered songs.
 * Each song row has a drag handle: hold it to lift the row and drag it to a new
 * place, with the same smooth movement and screen-reader actions as the queue.
 * The new order is saved to the playlist when the finger lifts.
 */
@Composable
fun PlaylistScreen(controller: CodaController, id: String) {
    val colors = CodaTheme.colors
    val playlist = controller.playlists.firstOrNull { it.id == id }
    val hasMini = controller.player.currentTrack != null
    if (playlist == null) {
        PageScroll(chromeClearance(hasMini), onRefresh = { controller.refreshLibraryNow() }) {
            DetailTopRow(controller, null, {}, "", circleBack = true)
            EmptyState(CodaIcons.List, "Playlist not found", "It may have been deleted.")
        }
        return
    }
    val context = controller.context
    val tracks = remember(playlist.trackIds, controller.tracks) { playlistTracks(playlist, controller.tracks) }
    val art = rememberTrackArt(tracks.firstOrNull(), 700)
    val backdropArt = rememberTrackArt(tracks.firstOrNull(), 256)
    val palette = rememberPalette(tracks.firstOrNull())
    val likedIds = controller.liked
    val allLiked = remember(tracks, likedIds) { tracks.isNotEmpty() && tracks.all { it.id in likedIds } }
    var query by remember { mutableStateOf("") }
    val visible = remember(tracks, query) { if (query.isBlank()) tracks else filterTracks(tracks, query) }
    // The songs can be dragged into a new order while the whole list shows; a search
    // narrows the list, so the rows have no handles then.
    val selecting = controller.selecting
    val canReorder = query.isBlank() && tracks.size > 1 && !selecting
    val currentId = controller.player.currentTrack?.id
    val selectedIds = controller.selectedIds
    val state = rememberLazyListState()
    val view = LocalView.current
    val density = LocalDensity.current
    val top = statusBarHeight()
    val bottomPad = chromeClearance(hasMini)
    // The rows as shown. A drag moves them here at once, so the list follows the finger
    // without waiting for the saved playlist; the playlist takes the new order on drop.
    val entries = remember(visible, currentId) {
        mutableStateListOf<ReorderEntry>().apply {
            visible.forEach { track -> add(ReorderEntry(track, key = track.id, active = track.id == currentId)) }
        }
    }
    val reorder = remember(entries, playlist.id) {
        ReorderState(
            entries = entries,
            listState = state,
            firstRowItem = PLAYLIST_HEADER_ITEMS,
            onStep = { CodaHaptics.step(view) },
            onDrop = { from, to ->
                // [entries] is already in the new order: the moved song sits at [to], and the
                // neighbour it passed sits on the side it came from. The saved playlist can
                // hold songs that are not in the library, so move by song ids, not row numbers.
                val moved = entries.getOrNull(to)?.track?.id
                val neighbour = entries.getOrNull(if (from < to) to - 1 else to + 1)?.track?.id
                if (moved != null && neighbour != null) {
                    PlaylistStore.moveTrackNextTo(context, playlist.id, moved, neighbour)
                }
            },
        )
    }
    val dragging = reorder.draggingKey != null
    val scrolled by remember(state) { derivedStateOf { state.firstVisibleItemIndex > 0 || state.firstVisibleItemScrollOffset > 0 } }

    Box(Modifier.fillMaxSize()) {
        LightArtBackdrop(backdropArt, palette, Modifier.matchParentSize())
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val heightPx = constraints.maxHeight.toFloat()
            val topEdgePx = with(density) { (top + 24.dp).toPx() }
            val bottomEdgePx = heightPx - with(density) { (navigationBarHeight() + 24.dp).toPx() }
            ScrollEdgeBlur(visible = scrolled, bandHeight = top + 22.dp, modifier = Modifier.fillMaxSize(), tint = Color.Transparent) {
                Box(Modifier.fillMaxSize().reorderHandleDrag(reorder, view), contentAlignment = Alignment.TopCenter) {
                    LazyColumn(
                        state = state,
                        modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth().fillMaxHeight(),
                        contentPadding = PaddingValues(top = top, bottom = bottomPad),
                    ) {
                        item(key = "top") {
                            if (selecting) {
                                SelectionTopRow(controller, visible.map { it.id })
                            } else {
                                DetailTopRow(
                                    controller, query, { query = it }, "Search in playlist", circleBack = true,
                                    trailing = { SelectButton(controller, show = tracks.isNotEmpty()) },
                                )
                            }
                        }
                        item(key = "cover") {
                            Column {
                                HeroCover(art, playlist.name, CodaIcons.Heart)
                                Spacer(Modifier.height(14.dp))
                                CodaText(playlist.name, style = CodaType.DetailTitle, textAlign = TextAlign.Center, maxLines = 2, modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp))
                                Spacer(Modifier.height(8.dp))
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                    ProfileAvatar(24.dp)
                                    Spacer(Modifier.width(6.dp))
                                    CodaText("Created by you", style = CodaType.Secondary, color = colors.textSecondary, maxLines = 1)
                                }
                                Spacer(Modifier.height(4.dp))
                                CodaText(playlistSubtitle(tracks), style = CodaType.Secondary, color = colors.textSecondary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                                Spacer(Modifier.height(14.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    CircleButton(
                                        icon = if (allLiked) CodaFilledIcons.Heart else CodaIcons.Heart,
                                        onClick = { tracks.forEach { LikedStore.setLiked(context, it.id, !allLiked) } },
                                        contentDescription = if (allLiked) "Remove from Liked Songs" else "Add to Liked Songs",
                                        background = colors.background.copy(alpha = 0.72f),
                                        tint = if (allLiked) CodaLikeRed else colors.text,
                                        size = 46.dp,
                                        iconSize = 20.dp,
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    PlayPill(
                                        text = "Play",
                                        onClick = { controller.playAll(tracks) },
                                        icon = CodaFilledIcons.Play,
                                        background = colors.text,
                                        foreground = colors.background,
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    CircleButton(
                                        icon = CodaIcons.More,
                                        onClick = { controller.sheet = CodaSheetState.PlaylistMenu(playlist) },
                                        contentDescription = "More options",
                                        background = colors.background.copy(alpha = 0.72f),
                                        size = 46.dp,
                                        iconSize = 21.dp,
                                    )
                                }
                                Spacer(Modifier.height(16.dp))
                            }
                        }
                        if (tracks.isEmpty()) {
                            item(key = "empty") {
                                EmptyState(CodaIcons.List, "No songs yet", "Open a song's menu and choose Add to playlist.")
                            }
                        }
                        itemsIndexed(entries, key = { _, entry -> entry.key }) { index, entry ->
                            val held = entry.key == reorder.draggingKey
                            // The held row floats over its neighbours; the rows it passes glide aside.
                            // The padding stays outside the lift layer, so the drag shadow wraps the row itself.
                            val rowModifier = Modifier.padding(horizontal = 8.dp).then(reorderRowModifier(held, reorder))
                            // The handle drags the row up and down; a screen reader moves it with the two actions.
                            val handleDrag = if (canReorder) rememberReorderHandleModifier(reorder, entry.key) else Modifier
                            PlaylistRow(
                                track = entry.track,
                                // A filtered row keeps the number of its place in the whole playlist.
                                index = if (query.isBlank()) index else tracks.indexOf(entry.track),
                                active = entry.active,
                                held = held,
                                onClick = {
                                    if (selecting) {
                                        controller.toggleSelection(entry.track.id)
                                    } else if (reorder.draggingKey == null) {
                                        controller.play(entry.track, tracks)
                                    }
                                },
                                onMore = { controller.sheet = CodaSheetState.TrackMenu(entry.track) },
                                modifier = rowModifier,
                                reorderable = canReorder,
                                dragHandle = handleDrag,
                                selecting = selecting,
                                selected = selecting && entry.track.id in selectedIds,
                                onMoveUp = if (canReorder && index > 0) ({ CodaHaptics.tick(view); reorder.move(entry.key, -1) }) else null,
                                onMoveDown = if (canReorder && index < entries.lastIndex) ({ CodaHaptics.tick(view); reorder.move(entry.key, 1) }) else null,
                            )
                        }
                        if (tracks.isNotEmpty() && visible.isEmpty()) {
                            item(key = "nomatch") {
                                EmptyState(CodaIcons.Search, "No songs match", "Try another search in this playlist.")
                            }
                        }
                    }
                }
            }
            // The held row stays under the finger as the list moves, and the list scrolls on its
            // own near the top and the bottom edges, so a long playlist can be reordered too.
            ReorderEffects(
                reorder = reorder,
                listState = state,
                dragging = dragging,
                topEdgePx = topEdgePx,
                bottomEdgePx = bottomEdgePx,
            )
        }
    }
}

/**
 * One song row of the playlist page: its number, title and "artist - album" line,
 * the ellipsis button, the length and, when [reorderable], the drag handle. A tap
 * on the row plays the song; the ellipsis or a press and hold on the row opens the
 * same song menu; a drag on the handle moves the row.
 */
@Composable
private fun PlaylistRow(
    track: Track,
    index: Int,
    active: Boolean,
    onClick: () -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
    held: Boolean = false,
    reorderable: Boolean = false,
    dragHandle: Modifier = Modifier,
    selecting: Boolean = false,
    selected: Boolean = false,
    onMoveUp: (() -> Unit)? = null,
    onMoveDown: (() -> Unit)? = null,
) {
    val colors = CodaTheme.colors
    // A lifted row gets a solid card that matches the page, so its text reads cleanly
    // over the rows it passes; an active song keeps its accent tint over that card.
    val card = if (colors.dark) colors.surface else colors.background
    val heldFill = if (active) lerp(card, colors.accent, 0.14f) else card
    val fill by animateColorAsState(
        targetValue = when {
            held -> heldFill
            active -> colors.accent.copy(alpha = 0.12f)
            else -> Color.Transparent
        },
        animationSpec = tween(if (held) 120 else 220, easing = CodaMotion.Ease),
        label = "playlistActive",
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(64.dp)
            .clip(ReorderRowShape)
            .background(fill),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val rowInput = if (selecting) {
            Modifier.toggleable(value = selected, role = Role.Checkbox, onValueChange = { onClick() })
        } else {
            Modifier.tap(onClick, onLongClick = onMore)
        }
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .then(rowInput)
                .padding(start = 8.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (selecting) {
                SelectionCheck(selected)
            } else {
                CodaText(
                    text = "${index + 1}",
                    modifier = Modifier.width(24.dp),
                    style = CodaType.Body,
                    color = if (active) colors.accent else colors.textSecondary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }
            Column(Modifier.weight(1f)) {
                val titleColor = if (active || (selecting && selected)) colors.accent else colors.text
                CodaText(track.title, style = CodaType.TrackTitle, color = titleColor, maxLines = 1)
                val sub = trackSubtitle(track)
                if (sub.isNotEmpty()) CodaText(sub, style = CodaType.Secondary, color = colors.textSecondary, maxLines = 1)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                if (!selecting) {
                    Box(Modifier.size(30.dp).clip(CircleShape).tap(onMore), contentAlignment = Alignment.Center) {
                        CodaIcon(CodaIcons.More, colors.textSecondary, size = 18.dp, contentDescription = "More options")
                    }
                }
                CodaText(formatTime(track.durationMs), style = CodaType.Secondary, color = colors.textSecondary, maxLines = 1)
            }
        }
        if (reorderable) {
            ReorderHandle(
                title = track.title,
                onMoveUp = onMoveUp,
                onMoveDown = onMoveDown,
                modifier = dragHandle,
                tint = colors.textSecondary.copy(alpha = 0.7f),
            )
        }
    }
}

/** Track list page for a smart playlist, with its rule summary on top. */
@Composable
fun SmartPlaylistScreen(controller: CodaController, id: String) {
    val colors = CodaTheme.colors
    val smart = controller.smartPlaylists.firstOrNull { it.id == id }
    val hasMini = controller.player.currentTrack != null
    if (smart == null) {
        PageScroll(chromeClearance(hasMini), onRefresh = { controller.refreshLibraryNow() }) {
            DetailTopRow(controller, null, {}, "", circleBack = true)
            EmptyState(CodaIcons.Shuffle, "Smart playlist not found", "It may have been deleted.")
        }
        return
    }
    val likedIds = controller.liked
    val tracks = remember(smart.rules, smart.name, controller.tracks, likedIds) {
        smartPlaylistTracks(controller.tracks, smart.rules, likedIds, System.currentTimeMillis() / 1000L)
    }
    val currentId = controller.player.currentTrack?.id
    val selecting = controller.selecting
    val selectedIds = controller.selectedIds
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.matchParentSize().background(colors.background))
        PageScroll(bottomPad = chromeClearance(hasMini), onRefresh = { controller.refreshLibraryNow() }) {
            if (selecting) {
                SelectionTopRow(controller, tracks.map { it.id })
            } else {
                DetailTopRow(controller, null, {}, "", circleBack = true, trailing = { SelectButton(controller, show = tracks.isNotEmpty()) })
            }
            HeroCover(rememberTrackArt(tracks.firstOrNull(), 600), smart.name, CodaIcons.Shuffle)
            Spacer(Modifier.height(14.dp))
            CodaText(smart.name, style = CodaType.DetailTitle, textAlign = TextAlign.Center, maxLines = 2, modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp))
            Spacer(Modifier.height(6.dp))
            CodaText(
                smartRuleSummary(smart.rules),
                style = CodaType.Secondary,
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 30.dp),
            )
            Spacer(Modifier.height(4.dp))
            CodaText(songsLabel(tracks.size), style = CodaType.Secondary, color = colors.textSecondary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                CircleButton(CodaIcons.Shuffle, onClick = { controller.shuffle(tracks) }, contentDescription = "Shuffle", background = colors.surface, size = 46.dp, iconSize = 20.dp)
                Spacer(Modifier.width(12.dp))
                PlayPill("Play", onClick = { controller.playAll(tracks) }, icon = CodaFilledIcons.Play, background = colors.text, foreground = colors.background)
                Spacer(Modifier.width(12.dp))
                CircleButton(CodaIcons.Pencil, onClick = { controller.sheet = CodaSheetState.SmartPlaylist(smart.id) }, contentDescription = "Edit smart playlist", background = colors.surface, size = 46.dp, iconSize = 20.dp)
            }
            Spacer(Modifier.height(16.dp))
            if (tracks.isEmpty()) EmptyState(CodaIcons.Shuffle, "No songs match the rules", "Edit the smart playlist to widen its rules.")
            tracks.forEach { track ->
                TrackRow(
                    track = track,
                    onClick = songRowClick(controller, track, selecting) { controller.play(track, tracks) },
                    showArtwork = true,
                    isActive = track.id == currentId,
                    onMore = songMenu(controller, track, selecting),
                    selecting = selecting,
                    selected = selecting && track.id in selectedIds,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
        }
    }
}

/** Genre page: songs that carry the genre. */
@Composable
fun GenreScreen(controller: CodaController, name: String) {
    val colors = CodaTheme.colors
    val hasMini = controller.player.currentTrack != null
    val tracks = remember(controller.tracks, name) { groupGenres(controller.tracks).firstOrNull { it.name.equals(name, ignoreCase = true) }?.tracks.orEmpty() }
    val art = rememberTrackArt(tracks.firstOrNull(), 600)
    val backdrop = rememberTrackArt(tracks.firstOrNull(), 256)
    val palette = rememberPalette(tracks.firstOrNull())
    val currentId = controller.player.currentTrack?.id
    val selecting = controller.selecting
    val selectedIds = controller.selectedIds
    Box(Modifier.fillMaxSize()) {
        LightArtBackdrop(backdrop, palette, Modifier.matchParentSize())
        PageScroll(bottomPad = chromeClearance(hasMini), edgeTint = Color.Transparent, onRefresh = { controller.refreshLibraryNow() }) {
            if (selecting) {
                SelectionTopRow(controller, tracks.map { it.id })
            } else {
                DetailTopRow(controller, null, {}, "", circleBack = false, trailing = { SelectButton(controller, show = tracks.isNotEmpty()) })
            }
            HeroCover(art, name, CodaIcons.Waveform)
            Spacer(Modifier.height(14.dp))
            CodaText(name, style = CodaType.DetailTitle, textAlign = TextAlign.Center, maxLines = 2, modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp))
            Spacer(Modifier.height(6.dp))
            CodaText(songsLabel(tracks.size), style = CodaType.Secondary, color = colors.textSecondary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                CircleButton(CodaIcons.Shuffle, onClick = { controller.shuffle(tracks) }, contentDescription = "Shuffle", background = colors.background.copy(alpha = 0.72f), size = 46.dp, iconSize = 20.dp)
                Spacer(Modifier.width(12.dp))
                PlayPill("Play", onClick = { controller.playAll(tracks) }, icon = CodaFilledIcons.Play, background = colors.text, foreground = colors.background)
            }
            Spacer(Modifier.height(16.dp))
            if (tracks.isEmpty()) {
                EmptyState(CodaIcons.Waveform, "No songs in this genre", "Songs tagged with this genre show up here.")
            }
            tracks.forEach { track ->
                TrackRow(
                    track = track,
                    onClick = songRowClick(controller, track, selecting) { controller.play(track, tracks) },
                    showArtwork = true,
                    isActive = track.id == currentId,
                    onMore = songMenu(controller, track, selecting),
                    selecting = selecting,
                    selected = selecting && track.id in selectedIds,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
        }
    }
}

/** Folder page: its subfolders and songs, with Play and Shuffle for the whole folder. */
@Composable
fun FolderScreen(controller: CodaController, path: String) {
    val colors = CodaTheme.colors
    val hasMini = controller.player.currentTrack != null
    val tracks = controller.tracks
    val root = remember(tracks) { buildFolderTree(tracks) }
    val node = remember(root, path) { findFolder(root, path) }
    if (node == null) {
        PageScroll(bottomPad = chromeClearance(hasMini), onRefresh = { controller.refreshLibraryNow() }) {
            DetailTopRow(controller, null, {}, "", circleBack = false)
            EmptyState(CodaIcons.Folder, "Folder not found", "It may have been moved or removed from your library.")
        }
        return
    }
    val all = remember(node) { subtreeTracks(node) }
    val art = rememberTrackArt(node.cover, 700)
    val backdrop = rememberTrackArt(node.cover, 256)
    val palette = rememberPalette(node.cover)
    val currentId = controller.player.currentTrack?.id
    val selecting = controller.selecting
    val selectedIds = controller.selectedIds
    val title = folderPageTitle(path)
    Box(Modifier.fillMaxSize()) {
        LightArtBackdrop(backdrop, palette, Modifier.matchParentSize())
        PageScroll(bottomPad = chromeClearance(hasMini), edgeTint = Color.Transparent, onRefresh = { controller.refreshLibraryNow() }) {
            if (selecting) {
                SelectionTopRow(controller, node.tracks.map { it.id })
            } else {
                DetailTopRow(controller, null, {}, "", circleBack = true, trailing = { SelectButton(controller, show = node.tracks.isNotEmpty()) })
            }
            HeroCover(art, title, CodaIcons.Folder)
            Spacer(Modifier.height(14.dp))
            CodaText(title, style = CodaType.DetailTitle, textAlign = TextAlign.Center, maxLines = 2, modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp))
            Spacer(Modifier.height(6.dp))
            CodaText(
                folderSummary(node),
                style = CodaType.Secondary,
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            if (all.isEmpty()) {
                EmptyState(CodaIcons.Folder, "No songs yet", "Add audio files to your phone to fill the library.")
            } else {
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    CircleButton(CodaIcons.Shuffle, onClick = { controller.shuffle(all) }, contentDescription = "Shuffle", background = colors.background.copy(alpha = 0.72f), size = 46.dp, iconSize = 20.dp)
                    Spacer(Modifier.width(12.dp))
                    PlayPill("Play", onClick = { controller.playAll(all) }, icon = CodaFilledIcons.Play, background = colors.text, foreground = colors.background)
                }
                Spacer(Modifier.height(16.dp))
                if (node.folders.isNotEmpty() && node.path.isNotEmpty()) {
                    SectionHeader(title = "Folders")
                }
                node.folders.forEach { folder ->
                    FolderRow(folder, onClick = { controller.open(CodaDetail.Folder(folder.path)) })
                }
                if (node.tracks.isNotEmpty() && node.folders.isNotEmpty()) {
                    SectionHeader(title = "Songs")
                }
                node.tracks.forEach { track ->
                    TrackRow(
                        track = track,
                        onClick = songRowClick(controller, track, selecting) { controller.play(track, all) },
                        showArtwork = true,
                        isActive = track.id == currentId,
                        onMore = songMenu(controller, track, selecting),
                        selecting = selecting,
                        selected = selecting && track.id in selectedIds,
                        modifier = Modifier.padding(horizontal = 8.dp),
                    )
                }
            }
        }
    }
}

/** One subfolder row: its cover, name, song count and length, and a chevron. */
@Composable
private fun FolderRow(node: FolderNode, onClick: () -> Unit) {
    val colors = CodaTheme.colors
    val art = rememberTrackArt(node.cover, 160)
    Row(
        modifier = Modifier.fillMaxWidth().tap(onClick).padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        ArtworkImage(art, Modifier.size(56.dp), corner = 12.dp, seed = node.name, glyph = CodaIcons.Folder, glyphSize = 22.dp)
        Column(Modifier.weight(1f)) {
            CodaText(node.name, style = CodaType.CardTitle, maxLines = 1)
            CodaText(
                folderSummary(node),
                style = CodaType.Secondary.sized(13f),
                color = colors.textSecondary,
                maxLines = 1,
            )
        }
        CodaIcon(CodaIcons.ChevronRight, colors.textTertiary, size = 18.dp)
    }
}

/** Daily Mix and Your Mix pages. */
@Composable
fun MixScreen(controller: CodaController, kind: MixKind) {
    val colors = CodaTheme.colors
    val hasMini = controller.player.currentTrack != null
    val likedIds = controller.liked
    val stats = controller.stats
    val tracks = remember(kind, controller.tracks, likedIds, stats, AppSettings.mixExclusionsState) {
        controller.mixTracks(kind)
    }
    val lead = if (kind == MixKind.Yours) tracks.lastOrNull() else tracks.firstOrNull()
    val glyph = when (kind) {
        MixKind.Daily -> CodaIcons.Waveform
        MixKind.Yours -> CodaIcons.Waves
        MixKind.OnRepeat -> CodaIcons.Repeat
        MixKind.Forgotten -> CodaIcons.History
        MixKind.Loved -> CodaIcons.Heart
        MixKind.Fresh -> CodaIcons.Star
        MixKind.Recommended -> CodaIcons.Waveform
    }
    val art = rememberTrackArt(lead, 700)
    val backdrop = rememberTrackArt(lead, 256)
    val palette = rememberPalette(lead)
    val currentId = controller.player.currentTrack?.id
    val selecting = controller.selecting
    val selectedIds = controller.selectedIds
    Box(Modifier.fillMaxSize()) {
        LightArtBackdrop(backdrop, palette, Modifier.matchParentSize())
        PageScroll(bottomPad = chromeClearance(hasMini), edgeTint = Color.Transparent, onRefresh = { controller.refreshLibraryNow() }) {
            if (selecting) {
                SelectionTopRow(controller, tracks.map { it.id })
            } else {
                DetailTopRow(controller, null, {}, "", circleBack = true, trailing = { SelectButton(controller, show = tracks.isNotEmpty()) })
            }
            HeroCover(art, kind.title, glyph)
            Spacer(Modifier.height(14.dp))
            CodaText(kind.title, style = CodaType.DetailTitle, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp))
            Spacer(Modifier.height(6.dp))
            CodaText(kind.subtitle, style = CodaType.Secondary, color = colors.textSecondary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(4.dp))
            CodaText(songsLabel(tracks.size), style = CodaType.Secondary, color = colors.textSecondary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                CircleButton(CodaIcons.Shuffle, onClick = { controller.shuffle(tracks) }, contentDescription = "Shuffle", background = colors.background.copy(alpha = 0.72f), size = 46.dp, iconSize = 20.dp)
                Spacer(Modifier.width(12.dp))
                PlayPill("Play", onClick = { controller.playAll(tracks) }, icon = CodaFilledIcons.Play, background = colors.text, foreground = colors.background)
            }
            Spacer(Modifier.height(16.dp))
            if (tracks.isEmpty()) {
                when (kind) {
                    MixKind.Daily, MixKind.Yours ->
                        EmptyState(CodaIcons.Waveform, "Nothing in this mix yet", "Like songs or play some music and the mix fills up.")
                    MixKind.OnRepeat ->
                        EmptyState(glyph, "Nothing on repeat yet", "Play a song three times or more in two weeks and it shows up here.")
                    MixKind.Forgotten ->
                        EmptyState(glyph, "Nothing back in rotation yet", "Songs you loved and have not heard in a while show up here.")
                    MixKind.Loved ->
                        EmptyState(glyph, "Nothing loved for good yet", "Finish songs again and again and they show up here.")
                    MixKind.Fresh ->
                        EmptyState(glyph, "No fresh picks yet", "Songs from artists you like that you have not played show up here.")
                    MixKind.Recommended ->
                        EmptyState(glyph, "No recommendations yet", "Play and like songs and your personal picks build up here.")
                }
            }
            tracks.forEachIndexed { index, track ->
                TrackRow(
                    track = track,
                    onClick = songRowClick(controller, track, selecting) { controller.play(track, tracks) },
                    index = index,
                    showArtwork = false,
                    isActive = track.id == currentId,
                    onMore = songMenu(controller, track, selecting),
                    selecting = selecting,
                    selected = selecting && track.id in selectedIds,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
        }
    }
}

/** Collection pages behind the "see all" links: Liked, Recent, Songs, Top Songs, Albums, Artists, Playlists. */
@Composable
fun CollectionScreen(controller: CodaController, kind: CollectionKind) {
    val colors = CodaTheme.colors
    val tracks = controller.tracks
    val likedIds = controller.liked
    val stats = controller.stats
    val parsing = controller.parsing
    val hasMini = controller.player.currentTrack != null
    val pickContext = controller.context
    val pickScope = rememberCoroutineScope()
    var importMessage by remember { mutableStateOf<String?>(null) }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            pickScope.launch {
                val picked = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching {
                        val text = pickContext.contentResolver.openInputStream(uri)
                            ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                        text to pickedFileName(pickContext, uri)
                    }.getOrNull()
                }
                if (picked == null) {
                    importMessage = "The playlist could not be imported."
                } else {
                    val result = buildPlaylistImport(picked.first, picked.second, controller.tracks)
                    if (result.error == null && result.hasMatches) {
                        val created = PlaylistStore.create(pickContext, result.name, result.matched.map { it.id })
                        importMessage = null
                        controller.open(CodaDetail.Playlist(created.id))
                    } else {
                        importMessage = if (result.error != null) "The playlist could not be imported." else "No songs in this list match your library."
                    }
                }
            }
        }
    }

    if (kind == CollectionKind.Albums || kind == CollectionKind.Artists || kind == CollectionKind.Playlists) {
        PageScroll(bottomPad = chromeClearance(hasMini), onRefresh = { controller.refreshLibraryNow() }) {
            Row(Modifier.fillMaxWidth().padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                BackButton(onBack = { controller.backDetail() })
                CodaText(kind.title, style = CodaType.DetailTitle, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(12.dp))
            }
            when (kind) {
                CollectionKind.Albums -> {
                    val albums = remember(tracks, parsing) { groupAlbums(tracks, parsing) }
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        albums.chunked(2).forEach { row ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                row.forEach { album ->
                                    Box(Modifier.weight(1f)) { AlbumGridCell(album, onClick = { controller.open(CodaDetail.Album(album.key)) }) }
                                }
                                if (row.size == 1) Box(Modifier.weight(1f))
                            }
                        }
                    }
                }
                CollectionKind.Artists -> {
                    val artists = remember(tracks, parsing) { groupArtists(tracks, parsing) }
                    artists.forEach { artist ->
                        Row(
                            modifier = Modifier.fillMaxWidth().tap { controller.open(CodaDetail.Artist(artist.name)) }.padding(horizontal = 20.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            ArtworkImage(rememberArtistArt(artist.name, artist.tracks.firstOrNull(), 160), Modifier.size(56.dp), shape = CircleShape, seed = artist.name, glyph = CodaIcons.User, glyphSize = 22.dp)
                            Column(Modifier.weight(1f)) {
                                CodaText(artist.name, style = CodaType.CardTitle, maxLines = 1)
                                CodaText("${songsLabel(artist.tracks.size)} · ${albumsLabel(artist.albumCount)}", style = CodaType.Secondary.sized(13f), color = colors.textSecondary, maxLines = 1)
                            }
                            CodaIcon(CodaIcons.ChevronRight, colors.textTertiary, size = 18.dp)
                        }
                    }
                }
                else -> {
                    val cells = buildList {
                        add(PlaylistCell("Liked Songs", songsLabel(tracks.count { it.id in likedIds }), null, "liked", CodaIcons.Heart, true) { controller.open(CodaDetail.Collection(CollectionKind.Liked)) })
                        controller.playlists.forEach { p ->
                            val list = playlistTracks(p, tracks)
                            add(PlaylistCell(p.name, playlistSubtitle(list), list.firstOrNull(), p.name, CodaIcons.List, false) { controller.open(CodaDetail.Playlist(p.id)) })
                        }
                        controller.smartPlaylists.forEach { sp ->
                            val list = smartPlaylistTracks(tracks, sp.rules, likedIds, System.currentTimeMillis() / 1000L)
                            add(PlaylistCell(sp.name, smartRuleSummary(sp.rules), list.firstOrNull(), sp.name, CodaIcons.Shuffle, false) { controller.open(CodaDetail.Smart(sp.id)) })
                        }
                    }
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        cells.chunked(2).forEach { row ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                row.forEach { cell ->
                                    Box(Modifier.weight(1f)) {
                                        PlaylistCover(
                                            art = rememberTrackArt(cell.track, 320),
                                            seed = cell.seed,
                                            glyph = cell.glyph,
                                            badge = null,
                                            onClick = cell.onClick,
                                            accentCover = cell.accent,
                                            title = cell.title,
                                            subtitle = cell.subtitle,
                                        )
                                    }
                                }
                                if (row.size == 1) Box(Modifier.weight(1f))
                            }
                        }
                    }
                    // Two actions in two equal halves: the icon and its label are one tap target,
                    // so each label has its own room and never runs into the next action.
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(50))
                                .tap({ controller.sheet = CodaSheetState.NewPlaylist(emptyList()) })
                                .padding(vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(Modifier.size(36.dp).clip(CircleShape).background(colors.surface), contentAlignment = Alignment.Center) {
                                CodaIcon(CodaIcons.Plus, colors.accent, size = 18.dp)
                            }
                            CodaText("New playlist", style = CodaType.TrackTitle, color = colors.accent, maxLines = 1)
                        }
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(50))
                                .tap({ importLauncher.launch(arrayOf("*/*")) })
                                .padding(vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(Modifier.size(36.dp).clip(CircleShape).background(colors.surface), contentAlignment = Alignment.Center) {
                                CodaIcon(CodaIcons.UploadSimple, colors.accent, size = 18.dp)
                            }
                            CodaText("Import playlist", style = CodaType.TrackTitle, color = colors.accent, maxLines = 1)
                        }
                    }
                    val importNote = importMessage
                    if (importNote != null) {
                        CodaText(
                            importNote,
                            style = CodaType.Secondary,
                            color = colors.accent,
                            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp),
                        )
                    }
                }
            }
        }
        return
    }

    val list: List<Track> = remember(tracks, likedIds, stats, kind) {
        when (kind) {
            CollectionKind.Liked -> sortTracks(tracks.filter { it.id in likedIds }, SortOrder.Title)
            CollectionKind.Recent -> recentlyPlayed(stats, tracks, 50)
            CollectionKind.TopSongs -> {
                val ranked = topSongs(stats, tracks, 0L, Long.MAX_VALUE, 50).map { it.track }
                if (ranked.isNotEmpty()) ranked else sortTracks(tracks, SortOrder.Title)
            }
            else -> sortTracks(tracks, SortOrder.Title)
        }
    }
    val lead = if (kind == CollectionKind.Liked) null else list.firstOrNull()
    val art = rememberTrackArt(lead, 700)
    val backdrop = rememberTrackArt(lead, 256)
    val palette = rememberPalette(lead)
    val currentId = controller.player.currentTrack?.id
    val selecting = controller.selecting
    val selectedIds = controller.selectedIds
    val accent = kind == CollectionKind.Liked
    val glyph = when (kind) {
        CollectionKind.Liked -> CodaIcons.Heart
        CollectionKind.Recent -> CodaIcons.Clock
        CollectionKind.TopSongs -> CodaIcons.Stats
        else -> CodaIcons.MusicNote
    }
    val subtitle = when (kind) {
        CollectionKind.Recent -> if (list.isEmpty()) "Songs you play show up here" else "${songsLabel(list.size)} · most recent first"
        CollectionKind.TopSongs -> if (list.isEmpty()) "Play songs to build your chart" else "${songsLabel(list.size)} · most played first"
        else -> songsLabel(list.size)
    }

    Box(Modifier.fillMaxSize()) {
        LightArtBackdrop(if (accent) null else backdrop, if (accent) null else palette, Modifier.matchParentSize())
        PageScroll(bottomPad = chromeClearance(hasMini), edgeTint = Color.Transparent, onRefresh = { controller.refreshLibraryNow() }) {
            if (selecting) {
                SelectionTopRow(controller, list.map { it.id })
            } else {
                DetailTopRow(controller, null, {}, "", circleBack = true, trailing = { SelectButton(controller, show = list.isNotEmpty()) })
            }
            if (accent) {
                // The Liked cover uses the accent gradient tile.
                val maxSide = heroCoverMaxSide()
                Box(Modifier.fillMaxWidth().padding(top = 6.dp), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier
                            .padding(horizontal = 64.dp)
                            .widthIn(max = maxSide)
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .shadow(22.dp, RoundedCornerShape(22.dp), clip = false, ambientColor = Color.Black.copy(alpha = 0.30f), spotColor = Color.Black.copy(alpha = 0.30f))
                            .clip(RoundedCornerShape(22.dp))
                            .background(Brush.linearGradient(listOf(colors.accent, colors.accentDeep))),
                        contentAlignment = Alignment.Center,
                    ) {
                        CodaIcon(CodaIcons.Heart, Color.White, size = 56.dp)
                    }
                }
            } else {
                HeroCover(art, kind.title, glyph)
            }
            Spacer(Modifier.height(14.dp))
            CodaText(kind.title, style = CodaType.DetailTitle, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp))
            Spacer(Modifier.height(6.dp))
            CodaText(subtitle, style = CodaType.Secondary, color = colors.textSecondary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp))
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                CircleButton(CodaIcons.Shuffle, onClick = { controller.shuffle(list) }, contentDescription = "Shuffle", background = colors.background.copy(alpha = 0.72f), size = 46.dp, iconSize = 20.dp)
                Spacer(Modifier.width(12.dp))
                PlayPill("Play", onClick = { controller.playAll(list) }, icon = CodaFilledIcons.Play, background = colors.text, foreground = colors.background)
            }
            Spacer(Modifier.height(16.dp))
            if (list.isEmpty()) {
                EmptyState(
                    icon = glyph,
                    title = when (kind) {
                        CollectionKind.Liked -> "No liked songs yet"
                        CollectionKind.Recent -> "Nothing played yet"
                        else -> "No songs yet"
                    },
                    subtitle = when (kind) {
                        CollectionKind.Liked -> "Tap the heart on a song and it lands here."
                        CollectionKind.Recent -> "Play a song and it shows up in this list."
                        else -> "Add audio files to your phone to fill the library."
                    },
                )
            }
            list.forEachIndexed { index, track ->
                TrackRow(
                    track = track,
                    onClick = songRowClick(controller, track, selecting) { controller.play(track, list) },
                    index = if (kind == CollectionKind.TopSongs) index else null,
                    showArtwork = kind != CollectionKind.TopSongs,
                    isActive = track.id == currentId,
                    onMore = songMenu(controller, track, selecting),
                    selecting = selecting,
                    selected = selecting && track.id in selectedIds,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
        }
    }
}

/** The display name of a picked document, for the playlist name of an import. */
private fun pickedFileName(context: android.content.Context, uri: android.net.Uri): String {
    runCatching {
        context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val name = cursor.getString(0)
                if (!name.isNullOrBlank()) return name
            }
        }
    }
    return uri.lastPathSegment.orEmpty().substringAfterLast('/')
}

private data class PlaylistCell(
    val title: String,
    val subtitle: String,
    val track: Track?,
    val seed: String,
    val glyph: ImageVector,
    val accent: Boolean,
    val onClick: () -> Unit,
)
