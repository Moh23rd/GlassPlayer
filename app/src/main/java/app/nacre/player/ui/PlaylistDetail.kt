package app.nacre.player.ui

import app.nacre.player.ui.icons.Lucide as Icons

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.nacre.player.data.Track
import app.nacre.player.library.SortOrder
import app.nacre.player.library.filterTracks
import app.nacre.player.library.formatTime
import app.nacre.player.library.songCountLabel
import app.nacre.player.library.sortTracks
import app.nacre.player.playback.EQ_CUSTOM_LABEL
import app.nacre.player.playback.EQ_PRESET_CUSTOM
import app.nacre.player.playback.EqualizerSession
import app.nacre.player.playback.EqualizerSettings
import app.nacre.player.playback.eqBandDbLabel
import app.nacre.player.playback.eqFrequencyLabel
import app.nacre.player.playback.eqSliderSteps
import app.nacre.player.playback.sanitizeEqLevel
import app.nacre.player.playback.snapEqLevel
import app.nacre.player.playlist.PLAYLIST_COLORS
import app.nacre.player.playlist.Playlist
import app.nacre.player.playlist.PlaylistStore
import app.nacre.player.playlist.playlistSubtitle
import app.nacre.player.playlist.playlistTracks
import app.nacre.player.playlist.smartPlaylistTracks
import app.nacre.player.playlist.smartRuleSummary
import app.nacre.player.player.PlayerController
import app.nacre.player.settings.LikedStore
import dev.supergooey.materialglass.components.GlassButtonSize
import dev.supergooey.materialglass.components.GlassIconButton
import dev.supergooey.materialglass.components.GlassIconButtonWidth
import dev.supergooey.materialglass.glass.GlassScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The playlist detail screens: the Playlists list as a detail page, one
 * playlist (collage header, songs with reorder and queue actions, select mode,
 * rename, cover colour, add songs, M3U8 export and delete). The smart
 * playlist screen lives in [SmartPlaylistDetail.kt] and the playlist
 * equaliser sheet in [PlaylistEqSheet.kt].
 *
 * Glass stays on the fixed header buttons (back, equaliser, shortcuts,
 * settings) and the floating Play all / Shuffle all button; the scrolling
 * content and the dialogs are plain Material. The equaliser sheet
 * ([PlaylistEqSheet]) is frosted glass, hosted by AppShell.
 */

// --- Playlists as a detail page -----------------------------------------------------

@Composable
fun GlassScope.PlaylistsDetailScreen(
    controller: PlayerController,
    tracks: List<Track>,
    onBack: () -> Unit,
    onOpenDetail: (LibraryDetail) -> Unit,
    onOpenNowPlaying: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSidebar: (() -> Unit)?,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        DetailHeader(
            title = "Playlists",
            subtitle = "Playlists, smart playlists and imports",
            onBack = onBack,
            onOpenSettings = onOpenSettings,
            onOpenSidebar = onOpenSidebar,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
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

// --- One playlist --------------------------------------------------------------------

private enum class PlaylistSongAction { PlayNext, AddToQueue, MoveUp, MoveDown, Remove }

@Composable
fun GlassScope.PlaylistDetailScreen(
    controller: PlayerController,
    tracks: List<Track>,
    id: String,
    onBack: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSidebar: (() -> Unit)?,
    onOpenPlaylistEq: (String) -> Unit,
) {
    val context = LocalContext.current
    val notify = rememberNotifier()
    val scope = rememberCoroutineScope()
    val playlist = PlaylistStore.playlists.firstOrNull { it.id == id }
    if (playlist == null) {
        Column(modifier = Modifier.fillMaxSize()) {
            DetailHeader(
                title = "Playlist",
                subtitle = "Not found",
                onBack = onBack,
                onOpenSettings = onOpenSettings,
                onOpenSidebar = onOpenSidebar,
            )
            EmptyState(
                icon = Icons.Rounded.PlaylistPlay,
                title = "Playlist not found",
                body = "This playlist is no longer there. It may have been deleted.",
                modifier = Modifier.fillMaxSize(),
            )
        }
        return
    }

    val resolved = remember(tracks, playlist.trackIds) { playlistTracks(playlist, tracks) }
    var query by rememberSaveable { mutableStateOf("") }
    val shown = remember(resolved, query) { filterTracks(resolved, query) }
    var shuffleMode by rememberSaveable { mutableStateOf(false) }
    var selectMode by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var menuOpen by remember { mutableStateOf(false) }
    var menuFor by remember { mutableStateOf<Long?>(null) }
    var showRename by remember { mutableStateOf(false) }
    var showCover by remember { mutableStateOf(false) }
    var showAdd by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }

    fun exportM3u() {
        scope.launch {
            val uri = withContext(Dispatchers.IO) { PlaylistStore.exportM3u(context, playlist.id) }
            notify(
                if (uri != null) {
                    "M3U8 saved to Download/Nacre"
                } else {
                    "Could not write the M3U8 file"
                },
            )
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        DetailHeader(
            title = playlist.name,
            subtitle = playlistSubtitle(resolved),
            onBack = onBack,
            onOpenSettings = onOpenSettings,
            onOpenSidebar = onOpenSidebar,
            trailing = {
                val ownEq = playlist.eq
                GlassIconButton(
                    onClick = { onOpenPlaylistEq(playlist.id) },
                    size = GlassButtonSize.Medium,
                    width = GlassIconButtonWidth.Default,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Equalizer,
                        contentDescription = if (ownEq != null) "Playlist equaliser is on" else "Playlist equaliser",
                        tint = if (ownEq != null && ownEq.enabled) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            LocalContentColor.current
                        },
                        modifier = Modifier.size(24.dp),
                    )
                }
            },
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 4.dp, bottom = LocalShellBottomInset.current + 104.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                item(key = "playlist-header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PlaylistCollage(
                            tracks = resolved.take(4),
                            color = playlist.coverColor,
                            modifier = Modifier.size(104.dp),
                            corner = 22.dp,
                            iconSize = 26.dp,
                        )
                        Spacer(Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = playlist.name,
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = playlistSubtitle(resolved),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (playlist.eq != null) {
                                Text(
                                    text = "Own equaliser",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
                item(key = "playlist-actions") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedButton(onClick = { showAdd = true }, shape = RoundedCornerShape(50)) {
                            Icon(Icons.Rounded.PlaylistAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Add songs")
                        }
                        Spacer(Modifier.width(8.dp))
                        TextButton(
                            onClick = {
                                selectMode = !selectMode
                                selected = emptySet()
                            },
                            enabled = resolved.isNotEmpty(),
                        ) {
                            Text(if (selectMode) "Cancel select" else "Select")
                        }
                        Spacer(Modifier.weight(1f))
                        Box {
                            IconButton(onClick = { menuOpen = true }) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = "Playlist options")
                            }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text("Rename") },
                                    onClick = {
                                        menuOpen = false
                                        showRename = true
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Cover colour") },
                                    onClick = {
                                        menuOpen = false
                                        showCover = true
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(if (playlist.m3uUri.isEmpty()) "Export M3U8" else "Update M3U8") },
                                    onClick = {
                                        menuOpen = false
                                        exportM3u()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Delete playlist") },
                                    onClick = {
                                        menuOpen = false
                                        showDelete = true
                                    },
                                )
                            }
                        }
                    }
                }
                if (resolved.isNotEmpty()) {
                    item(key = "playlist-search") {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            placeholder = { Text("Search in playlist") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            singleLine = true,
                        )
                    }
                }
                if (resolved.isEmpty()) {
                    item(key = "playlist-empty") {
                        Text(
                            text = "No songs yet. Tap Add songs to pick from your library.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                } else if (shown.isEmpty()) {
                    item(key = "playlist-no-match") {
                        Text(
                            text = "No songs in this playlist match \"${query.trim()}\".",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                } else {
                    itemsIndexed(shown, key = { _, track -> track.id }) { index, track ->
                        val originalIndex = if (query.isBlank()) index else resolved.indexOfFirst { it.id == track.id }
                        PlaylistSongRow(
                            track = track,
                            playing = controller.currentTrack?.id == track.id && controller.isPlaying,
                            selectMode = selectMode,
                            selected = track.id in selected,
                            canMoveUp = originalIndex > 0 && !selectMode && query.isBlank(),
                            canMoveDown = originalIndex in 0 until resolved.lastIndex && !selectMode && query.isBlank(),
                            menuOpen = menuFor == track.id,
                            onClick = {
                                if (selectMode) {
                                    selected = if (track.id in selected) selected - track.id else selected + track.id
                                } else {
                                    controller.playPlaylist(playlist, resolved, originalIndex.coerceAtLeast(0))
                                    onOpenNowPlaying()
                                }
                            },
                            onToggleSelect = {
                                selected = if (track.id in selected) selected - track.id else selected + track.id
                            },
                            onMenuOpen = { menuFor = track.id },
                            onMenuDismiss = { menuFor = null },
                            onAction = { action ->
                                menuFor = null
                                when (action) {
                                    PlaylistSongAction.PlayNext -> controller.playNext(track)
                                    PlaylistSongAction.AddToQueue -> controller.addToQueue(track)
                                    PlaylistSongAction.MoveUp -> {
                                        val neighbor = resolved.getOrNull(originalIndex - 1)
                                        if (neighbor != null) {
                                            PlaylistStore.moveTrackNextTo(context, playlist.id, track.id, neighbor.id)
                                        }
                                    }
                                    PlaylistSongAction.MoveDown -> {
                                        val neighbor = resolved.getOrNull(originalIndex + 1)
                                        if (neighbor != null) {
                                            PlaylistStore.moveTrackNextTo(context, playlist.id, track.id, neighbor.id)
                                        }
                                    }
                                    PlaylistSongAction.Remove ->
                                        PlaylistStore.removeTracks(context, playlist.id, setOf(track.id))
                                }
                            },
                        )
                    }
                }
            }

            if (selectMode) {
                PlaylistSelectionBar(
                    count = selected.size,
                    onRemove = {
                        val count = selected.size
                        PlaylistStore.removeTracks(context, playlist.id, selected)
                        selected = emptySet()
                        selectMode = false
                        notify("Removed ${songCountLabel(count)}")
                    },
                    onPlayNext = {
                        val chosen = resolved.filter { it.id in selected }
                        chosen.reversed().forEach { controller.playNext(it) }
                        selected = emptySet()
                        selectMode = false
                        notify("Playing ${songCountLabel(chosen.size)} next")
                    },
                    onAddToQueue = {
                        val chosen = resolved.filter { it.id in selected }
                        chosen.forEach { controller.addToQueue(it) }
                        selected = emptySet()
                        selectMode = false
                        notify("Added ${songCountLabel(chosen.size)} to the queue")
                    },
                    onDone = {
                        selected = emptySet()
                        selectMode = false
                    },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 16.dp + LocalShellBottomInset.current),
                )
            } else if (resolved.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 16.dp + LocalShellBottomInset.current),
                ) {
                    PlayAllButton(
                        controller = controller,
                        tracks = resolved,
                        shuffleMode = shuffleMode,
                        onShuffleChange = { shuffleMode = it },
                        onPlayed = onOpenNowPlaying,
                        playlist = playlist,
                    )
                }
            }
        }
    }

    if (showRename) {
        RenameDialog(
            title = "Rename playlist",
            initial = playlist.name,
            confirmLabel = "Rename",
            onDismiss = { showRename = false },
            onConfirm = { name ->
                showRename = false
                PlaylistStore.rename(context, playlist.id, name)
            },
        )
    }
    if (showCover) {
        CoverColorDialog(
            current = playlist.coverColor,
            onPick = { color -> PlaylistStore.setCoverColor(context, playlist.id, color) },
            onDismiss = { showCover = false },
        )
    }
    if (showAdd) {
        AddSongsDialog(
            existing = playlist.trackIds.toSet(),
            tracks = tracks,
            onDismiss = { showAdd = false },
            onAdd = { ids ->
                showAdd = false
                val added = PlaylistStore.addTrackIds(context, playlist.id, ids)
                notify(
                    if (added > 0) "Added ${songCountLabel(added)}" else "Those songs are already in the playlist",
                )
            },
        )
    }
    if (showDelete) {
        NacreAlertDialog(
            onDismissRequest = { showDelete = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDelete = false
                        PlaylistStore.delete(context, playlist.id)
                        notify("Deleted \"${playlist.name}\"")
                        onBack()
                    },
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDelete = false }) { Text("Cancel") }
            },
            title = { Text("Delete playlist?") },
            text = {
                Text(
                    "\"${playlist.name}\" and its M3U8 copy are removed. Your songs stay in your library.",
                )
            },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        )
    }
}

/** One song row of a playlist: art, title, artist, time and the song menu; a checkbox in select mode. */
@Composable
private fun PlaylistSongRow(
    track: Track,
    playing: Boolean,
    selectMode: Boolean,
    selected: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    menuOpen: Boolean,
    onClick: () -> Unit,
    onToggleSelect: () -> Unit,
    onMenuOpen: () -> Unit,
    onMenuDismiss: () -> Unit,
    onAction: (PlaylistSongAction) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selectMode) {
            Checkbox(checked = selected, onCheckedChange = { onToggleSelect() })
            Spacer(Modifier.width(4.dp))
        }
        AlbumArt(track = track, modifier = Modifier.size(48.dp), corner = 12.dp)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleMedium,
                color = if (playing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = track.artist,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        if (playing) {
            Icon(
                imageVector = Icons.Rounded.GraphicEq,
                contentDescription = "Now playing",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .padding(end = 6.dp)
                    .size(18.dp),
            )
        }
        Text(
            text = formatTime(track.durationMs),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!selectMode) {
            Box {
                IconButton(onClick = onMenuOpen, modifier = Modifier.size(40.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "Options for ${track.title}",
                        modifier = Modifier.size(20.dp),
                    )
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = onMenuDismiss) {
                    DropdownMenuItem(
                        text = { Text("Play next") },
                        onClick = { onAction(PlaylistSongAction.PlayNext) },
                    )
                    DropdownMenuItem(
                        text = { Text("Add to queue") },
                        onClick = { onAction(PlaylistSongAction.AddToQueue) },
                    )
                    DropdownMenuItem(
                        text = { Text("Move up") },
                        onClick = { onAction(PlaylistSongAction.MoveUp) },
                        enabled = canMoveUp,
                    )
                    DropdownMenuItem(
                        text = { Text("Move down") },
                        onClick = { onAction(PlaylistSongAction.MoveDown) },
                        enabled = canMoveDown,
                    )
                    DropdownMenuItem(
                        text = { Text("Remove from playlist") },
                        onClick = { onAction(PlaylistSongAction.Remove) },
                    )
                }
            }
        }
    }
}

/** The select-mode bar at the bottom of a playlist: Remove, Play next, Add to queue and Done. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun PlaylistSelectionBar(
    count: Int,
    onRemove: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    NacrePanel(modifier = modifier) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "${songCountLabel(count)} selected",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 10.dp),
                )
                TextButton(onClick = onDone) { Text("Done", maxLines = 1) }
            }
            androidx.compose.foundation.layout.FlowRow(
                modifier = Modifier.padding(start = 2.dp, bottom = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(0.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                TextButton(onClick = onRemove, enabled = count > 0) { Text("Remove", maxLines = 1) }
                TextButton(onClick = onPlayNext, enabled = count > 0) { Text("Play next", maxLines = 1) }
                TextButton(onClick = onAddToQueue, enabled = count > 0) { Text("Add to queue", maxLines = 1) }
            }
        }
    }
}

// --- Dialogs ---------------------------------------------------------------------------

/** A one-field dialog: asks for a new name for a playlist or smart playlist. */
@Composable
fun RenameDialog(
    title: String,
    initial: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var name by remember { mutableStateOf(initial) }
    NacreAlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { onConfirm(name) }) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Name") },
                singleLine = true,
            )
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    )
}

/** Picks the cover colour of a playlist from [PLAYLIST_COLORS], or the default theme colour. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CoverColorDialog(current: Int?, onPick: (Int?) -> Unit, onDismiss: () -> Unit) {
    NacreAlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
        title = { Text("Cover colour") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "The collage cover sits on this colour. Default follows the theme.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    PLAYLIST_COLORS.forEach { color ->
                        val isSelected = current == color
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(Color(color))
                                .border(
                                    width = if (isSelected) 3.dp else 1.dp,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        Color.Black.copy(alpha = 0.15f)
                                    },
                                    shape = CircleShape,
                                )
                                .clickable { onPick(color) },
                        )
                    }
                }
                OutlinedButton(
                    onClick = { onPick(null) },
                    enabled = current != null,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Default colour")
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    )
}

/** Picks songs from the library that the playlist does not have yet. */
@Composable
private fun AddSongsDialog(
    existing: Set<Long>,
    tracks: List<Track>,
    onDismiss: () -> Unit,
    onAdd: (List<Long>) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var picked by remember { mutableStateOf<Set<Long>>(emptySet()) }
    val available = remember(tracks, existing) { sortTracks(tracks.filter { it.id !in existing }, SortOrder.Title) }
    val shown = remember(available, query) { filterTracks(available, query) }
    NacreAlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = { onAdd(available.filter { it.id in picked }.map { it.id }) },
                enabled = picked.isNotEmpty(),
            ) {
                Text(if (picked.isEmpty()) "Add songs" else "Add ${songCountLabel(picked.size)}")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
        title = { Text("Add songs") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search your library") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                when {
                    available.isEmpty() -> Text(
                        text = "Every song in your library is already in this playlist.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    shown.isEmpty() -> Text(
                        text = "No songs match \"${query.trim()}\".",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    else -> LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        items(shown, key = { it.id }) { track ->
                            val checked = track.id in picked
                            fun toggle() {
                                picked = if (checked) picked - track.id else picked + track.id
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { toggle() }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(checked = checked, onCheckedChange = { toggle() })
                                AlbumArt(track = track, modifier = Modifier.size(40.dp), corner = 10.dp)
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = track.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = track.artist,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    )
}
