package dev.moh23rd.glassplayer.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.moh23rd.glassplayer.data.Track
import dev.moh23rd.glassplayer.library.SortOrder
import dev.moh23rd.glassplayer.library.filterTracks
import dev.moh23rd.glassplayer.library.songCountLabel
import dev.moh23rd.glassplayer.library.sortTracks
import dev.moh23rd.glassplayer.playlist.DEFAULT_PLAYLIST_NAME
import dev.moh23rd.glassplayer.playlist.ImportMatch
import dev.moh23rd.glassplayer.playlist.MatchStatus
import dev.moh23rd.glassplayer.playlist.PLAYLIST_COLORS
import dev.moh23rd.glassplayer.playlist.PlaylistStore
import dev.moh23rd.glassplayer.playlist.SmartRules
import dev.moh23rd.glassplayer.playlist.SmartSort
import dev.moh23rd.glassplayer.playlist.importSummary
import dev.moh23rd.glassplayer.playlist.m3uPlaylistName
import dev.moh23rd.glassplayer.playlist.matchImport
import dev.moh23rd.glassplayer.playlist.parseArtistTitleList
import dev.moh23rd.glassplayer.playlist.parseExportifyCsv
import dev.moh23rd.glassplayer.playlist.parseM3u
import dev.moh23rd.glassplayer.playlist.playlistCoverTracks
import dev.moh23rd.glassplayer.playlist.playlistSubtitle
import dev.moh23rd.glassplayer.playlist.playlistTracks
import dev.moh23rd.glassplayer.playlist.resolveImport
import dev.moh23rd.glassplayer.playlist.smartPlaylistTracks
import dev.moh23rd.glassplayer.player.PlayerController
import dev.moh23rd.glassplayer.settings.AppSettings
import dev.moh23rd.glassplayer.settings.LikedStore
import dev.supergooey.materialglass.glass.GlassScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The Playlists section and its dialogs: the playlist cards (grid or list),
 * new and smart playlist dialogs, the smart rules editor, the import flow
 * (M3U8 file, Exportify CSV or a pasted "Artist - Title" list) with its
 * match review step, and the playlist settings card.
 *
 * Everything here is plain Material on the calm backdrop: no glass scrolls
 * with the lists.
 */

// --- Collage cover --------------------------------------------------------------

/**
 * The collage cover of a playlist: the art of its first four songs in a 2×2
 * grid (one song fills the square, two split it in half) over the playlist's
 * chosen colour. A playlist without songs or colour shows a playlist icon on
 * the theme's surface colour.
 */
@Composable
fun PlaylistCollage(
    tracks: List<Track>,
    color: Int?,
    modifier: Modifier = Modifier,
    corner: Dp = 16.dp,
    iconSize: Dp = 24.dp,
) {
    val scheme = MaterialTheme.colorScheme
    val base = color?.let { Color(it) } ?: scheme.surfaceContainerHighest
    val iconTint = if (color != null) Color.Black.copy(alpha = 0.55f) else scheme.onSurfaceVariant.copy(alpha = 0.6f)
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(corner))
            .background(base),
        contentAlignment = Alignment.Center,
    ) {
        when {
            tracks.isEmpty() -> Icon(
                imageVector = Icons.Rounded.PlaylistPlay,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(iconSize * 1.6f),
            )

            tracks.size == 1 -> AlbumArt(track = tracks[0], modifier = Modifier.fillMaxSize(), corner = 0.dp)

            else -> {
                val gap = 2.dp
                if (tracks.size == 2) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(gap),
                    ) {
                        CollageCell(tracks[0], iconTint, Modifier.weight(1f).fillMaxHeight(), iconSize)
                        CollageCell(tracks[1], iconTint, Modifier.weight(1f).fillMaxHeight(), iconSize)
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(gap),
                    ) {
                        Row(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(gap),
                        ) {
                            CollageCell(tracks.getOrNull(0), iconTint, Modifier.weight(1f).fillMaxHeight(), iconSize)
                            CollageCell(tracks.getOrNull(1), iconTint, Modifier.weight(1f).fillMaxHeight(), iconSize)
                        }
                        Row(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(gap),
                        ) {
                            CollageCell(tracks.getOrNull(2), iconTint, Modifier.weight(1f).fillMaxHeight(), iconSize)
                            CollageCell(tracks.getOrNull(3), iconTint, Modifier.weight(1f).fillMaxHeight(), iconSize)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CollageCell(track: Track?, iconTint: Color, modifier: Modifier, iconSize: Dp) {
    if (track != null) {
        AlbumArt(track = track, modifier = modifier, corner = 0.dp)
    } else {
        Box(
            modifier = modifier.background(Color.Black.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

// --- The Playlists section ---------------------------------------------------------

private enum class ImportKind { M3u, Csv }

private data class PendingImport(val name: String, val matches: List<ImportMatch>)

/**
 * The Playlists section: a grid or list of the saved playlists and smart
 * playlists, with New playlist, Import and New smart playlist actions and a
 * view toggle (saved in Settings). Tapping a card opens its detail screen.
 */
@Composable
fun GlassScope.PlaylistsContent(
    controller: PlayerController,
    tracks: List<Track>,
    onOpenPlaylist: (String) -> Unit,
    onOpenSmartPlaylist: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val notify = rememberNotifier()
    val scope = rememberCoroutineScope()
    val grid = AppSettings.playlistsGridViewState
    val playlists = PlaylistStore.playlists
    val smartPlaylists = PlaylistStore.smartPlaylists
    val likedIds = LikedStore.ids
    val nowSec = remember(tracks, smartPlaylists) { System.currentTimeMillis() / 1000L }

    var showNew by remember { mutableStateOf(false) }
    var showNewSmart by remember { mutableStateOf(false) }
    var showImport by remember { mutableStateOf(false) }
    var showPaste by remember { mutableStateOf(false) }
    var review by remember { mutableStateOf<PendingImport?>(null) }
    var pendingKind by remember { mutableStateOf<ImportKind?>(null) }

    val documentLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val kind = pendingKind
        pendingKind = null
        if (uri == null || kind == null) return@rememberLauncherForActivityResult
        val fallbackName = documentName(context, uri)?.let(::stripPlaylistExtension) ?: "Imported playlist"
        scope.launch {
            val text = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }.getOrNull()
            }
            if (text == null) {
                notify("Could not read the file")
                return@launch
            }
            if (kind == ImportKind.M3u) {
                val queries = parseM3u(text)
                if (queries.isEmpty()) {
                    notify("No songs found in this M3U file")
                    return@launch
                }
                val name = m3uPlaylistName(text) ?: fallbackName
                review = PendingImport(name, matchImport(queries, tracks))
            } else {
                val parsed = parseExportifyCsv(text)
                if (parsed.error != null) {
                    notify(parsed.error)
                    return@launch
                }
                review = PendingImport(fallbackName, matchImport(parsed.queries, tracks))
            }
        }
    }
    val pickFile: (ImportKind) -> Unit = { kind ->
        pendingKind = kind
        documentLauncher.launch(arrayOf("*/*"))
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(onClick = { showNew = true }, shape = RoundedCornerShape(50)) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("New playlist")
            }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(onClick = { showImport = true }, shape = RoundedCornerShape(50)) {
                Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Import")
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { AppSettings.setPlaylistsGridView(context, !grid) }) {
                Icon(
                    imageVector = if (grid) Icons.Rounded.ViewList else Icons.Rounded.GridView,
                    contentDescription = if (grid) "Show playlists as a list" else "Show playlists as a grid",
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AssistChip(
                onClick = { showNewSmart = true },
                label = { Text("New smart playlist") },
                leadingIcon = {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                },
            )
        }

        if (playlists.isEmpty() && smartPlaylists.isEmpty()) {
            EmptyState(
                icon = Icons.Rounded.PlaylistPlay,
                title = "No playlists yet",
                body = "Create a playlist, build a smart playlist from rules, or import an M3U8 file, " +
                    "an Exportify CSV or a pasted list of songs.",
                modifier = Modifier.fillMaxSize(),
            )
        } else if (grid) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 148.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                gridItems(playlists, key = { "playlist-${it.id}" }) { playlist ->
                    val resolved = remember(tracks, playlist.trackIds) { playlistTracks(playlist, tracks) }
                    PlaylistCard(
                        title = playlist.name,
                        subtitle = playlistSubtitle(resolved),
                        cover = resolved.take(4),
                        color = playlist.coverColor,
                        smart = false,
                        onClick = { onOpenPlaylist(playlist.id) },
                    )
                }
                if (smartPlaylists.isNotEmpty()) {
                    item(key = "smart-label", span = { GridItemSpan(maxLineSpan) }) {
                        SectionLabel("Smart playlists")
                    }
                    gridItems(smartPlaylists, key = { "smart-${it.id}" }) { smart ->
                        val resolved = remember(tracks, smart.rules, likedIds) {
                            smartPlaylistTracks(tracks, smart.rules, likedIds, nowSec)
                        }
                        PlaylistCard(
                            title = smart.name,
                            subtitle = "Smart · ${songCountLabel(resolved.size)}",
                            cover = resolved.take(4),
                            color = null,
                            smart = true,
                            onClick = { onOpenSmartPlaylist(smart.id) },
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                items(playlists, key = { "playlist-${it.id}" }) { playlist ->
                    val resolved = remember(tracks, playlist.trackIds) { playlistTracks(playlist, tracks) }
                    LibraryGroupRow(
                        title = playlist.name,
                        subtitle = playlistSubtitle(resolved),
                        onClick = { onOpenPlaylist(playlist.id) },
                    ) {
                        PlaylistCollage(
                            tracks = playlistCoverTracks(playlist, tracks, 4),
                            color = playlist.coverColor,
                            modifier = Modifier.size(56.dp),
                            corner = 14.dp,
                            iconSize = 18.dp,
                        )
                    }
                }
                if (smartPlaylists.isNotEmpty()) {
                    item(key = "smart-label") { SectionLabel("Smart playlists") }
                    items(smartPlaylists, key = { "smart-${it.id}" }) { smart ->
                        val resolved = remember(tracks, smart.rules, likedIds) {
                            smartPlaylistTracks(tracks, smart.rules, likedIds, nowSec)
                        }
                        LibraryGroupRow(
                            title = smart.name,
                            subtitle = "Smart · ${songCountLabel(resolved.size)}",
                            onClick = { onOpenSmartPlaylist(smart.id) },
                        ) {
                            PlaylistCollage(
                                tracks = resolved.take(4),
                                color = null,
                                modifier = Modifier.size(56.dp),
                                corner = 14.dp,
                                iconSize = 18.dp,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showNew) {
        NewPlaylistDialog(
            onDismiss = { showNew = false },
            onCreate = { name ->
                showNew = false
                val created = PlaylistStore.create(context, name)
                notify("Created \"${created.name}\"")
                onOpenPlaylist(created.id)
            },
        )
    }
    if (showNewSmart) {
        SmartPlaylistDialog(
            title = "New smart playlist",
            confirmLabel = "Create",
            initialName = "",
            initialRules = SmartRules(),
            onDismiss = { showNewSmart = false },
            onConfirm = { name, rules ->
                showNewSmart = false
                val created = PlaylistStore.createSmart(context, name, rules)
                notify("Created \"${created.name}\"")
                onOpenSmartPlaylist(created.id)
            },
        )
    }
    if (showImport) {
        AlertDialog(
            onDismissRequest = { showImport = false },
            confirmButton = {
                TextButton(onClick = { showImport = false }) { Text("Cancel") }
            },
            title = { Text("Import playlists") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ImportOption(
                        title = "M3U or M3U8 file",
                        body = "Reads the song list and matches it to your library.",
                    ) {
                        showImport = false
                        pickFile(ImportKind.M3u)
                    }
                    ImportOption(
                        title = "Exportify CSV file",
                        body = "Uses the Track Name and Artist Name(s) columns.",
                    ) {
                        showImport = false
                        pickFile(ImportKind.Csv)
                    }
                    ImportOption(
                        title = "Paste an \"Artist - Title\" list",
                        body = "One song per line, then review the matches.",
                    ) {
                        showImport = false
                        showPaste = true
                    }
                }
            },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        )
    }
    if (showPaste) {
        PasteListDialog(
            onDismiss = { showPaste = false },
            onReview = { text ->
                showPaste = false
                val queries = parseArtistTitleList(text)
                if (queries.isEmpty()) {
                    notify("No songs found in the pasted list")
                } else {
                    review = PendingImport("Pasted playlist", matchImport(queries, tracks))
                }
            },
        )
    }
    review?.let { pending ->
        ImportReviewDialog(
            pending = pending,
            onDismiss = { review = null },
            onImport = { name, chosen ->
                review = null
                val created = PlaylistStore.create(context, name, chosen.map { it.id })
                notify("Imported ${songCountLabel(created.trackIds.size)} into \"${created.name}\"")
                onOpenPlaylist(created.id)
            },
        )
    }
}

/** One card in the grid of playlists: the collage cover, name and count. */
@Composable
private fun PlaylistCard(
    title: String,
    subtitle: String,
    cover: List<Track>,
    color: Int?,
    smart: Boolean,
    onClick: () -> Unit,
) {
    androidx.compose.material3.Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.9f),
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PlaylistCollage(
                tracks = cover,
                color = color,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f),
                corner = 18.dp,
                iconSize = 32.dp,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (smart) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = subtitle,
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

// --- Dialogs ----------------------------------------------------------------------

/** Asks for the name of a new playlist. A blank name becomes "New playlist". */
@Composable
private fun NewPlaylistDialog(onDismiss: () -> Unit, onCreate: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { onCreate(name) }) { Text("Create") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
        title = { Text("New playlist") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Name") },
                placeholder = { Text(DEFAULT_PLAYLIST_NAME) },
                singleLine = true,
            )
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    )
}

/** Asks for a pasted "Artist - Title" list, one song per line. */
@Composable
private fun PasteListDialog(onDismiss: () -> Unit, onReview: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { onReview(text) }, enabled = text.isNotBlank()) { Text("Review matches") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
        title = { Text("Paste a song list") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "One song per line as \"Artist - Title\" (a title alone also works).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = { Text("The Wolves - Blue Moon\nJazz Trio - Moon River") },
                    minLines = 6,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    )
}

/** One import source in the "Import playlists" dialog. */
@Composable
private fun ImportOption(title: String, body: String, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * The match review step of an import: every wanted song with its result.
 * Clear matches show the song that will be added; ambiguous rows show the
 * candidates as chips to pick one; missing songs are skipped. The playlist
 * name can be changed, and the confirm button adds the chosen songs.
 */
@Composable
private fun ImportReviewDialog(
    pending: PendingImport,
    onDismiss: () -> Unit,
    onImport: (String, List<Track>) -> Unit,
) {
    var name by remember { mutableStateOf(pending.name) }
    var choices by remember { mutableStateOf<Map<Int, Long>>(emptyMap()) }
    val summary = remember(pending.matches) { importSummary(pending.matches) }
    val resolved = remember(pending.matches, choices) { resolveImport(pending.matches, choices) }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { onImport(name, resolved) }, enabled = resolved.isNotEmpty()) {
                Text(if (resolved.isEmpty()) "Import" else "Import ${songCountLabel(resolved.size)}")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
        title = { Text("Review import") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Playlist name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = "${summary.matched} found · ${summary.ambiguous} need a choice · ${summary.missing} not found",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(pending.matches) { index, match ->
                        ImportMatchRow(
                            match = match,
                            chosenId = choices[index],
                            onChoose = { id -> choices = choices + (index to id) },
                        )
                    }
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ImportMatchRow(match: ImportMatch, chosenId: Long?, onChoose: (Long) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val (icon, tint, detail) = when (match.status) {
                MatchStatus.Matched -> Triple(
                    Icons.Rounded.CheckCircle,
                    MaterialTheme.colorScheme.primary,
                    "Will add: ${match.track?.title.orEmpty()} · ${match.track?.artist.orEmpty()}",
                )

                MatchStatus.Ambiguous -> Triple(
                    Icons.Rounded.HelpOutline,
                    MaterialTheme.colorScheme.tertiary,
                    "Pick one of ${match.candidates.size}",
                )

                MatchStatus.Missing -> Triple(
                    Icons.Rounded.ErrorOutline,
                    MaterialTheme.colorScheme.error,
                    "Not in your library; skipped",
                )
            }
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = match.query.label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (match.status == MatchStatus.Ambiguous) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                match.candidates.forEach { candidate ->
                    FilterChip(
                        selected = chosenId == candidate.id,
                        onClick = { onChoose(candidate.id) },
                        label = { Text("${candidate.title} · ${candidate.artist}") },
                    )
                }
            }
        }
    }
}

// --- Settings card -------------------------------------------------------------------

// --- Small helpers ---------------------------------------------------------------------

private fun stripPlaylistExtension(name: String): String {
    val lower = name.lowercase()
    val base = when {
        lower.endsWith(".m3u8") -> name.dropLast(5)
        lower.endsWith(".m3u") -> name.dropLast(4)
        lower.endsWith(".csv") -> name.dropLast(4)
        else -> name
    }
    return base.trim().ifEmpty { "Imported playlist" }
}

private fun documentName(context: Context, uri: Uri): String? = runCatching {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0) else null
    }
}.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')
