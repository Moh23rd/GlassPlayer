@file:OptIn(ExperimentalLayoutApi::class)

package dev.moh23rd.glassplayer.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.moh23rd.glassplayer.data.Track
import dev.moh23rd.glassplayer.library.ART_CACHE_LIMIT_OPTIONS_MB
import dev.moh23rd.glassplayer.library.ArtCache
import dev.moh23rd.glassplayer.library.DuplicateGroup
import dev.moh23rd.glassplayer.library.LibraryCache
import dev.moh23rd.glassplayer.library.LibraryEvents
import dev.moh23rd.glassplayer.library.MIN_DURATION_OPTIONS_SEC
import dev.moh23rd.glassplayer.library.MIN_TRACK_OPTIONS
import dev.moh23rd.glassplayer.library.artCacheLimitLabel
import dev.moh23rd.glassplayer.library.duplicateGroups
import dev.moh23rd.glassplayer.library.duplicateGroupsSummary
import dev.moh23rd.glassplayer.library.duplicatesToRemove
import dev.moh23rd.glassplayer.library.formatCacheSize
import dev.moh23rd.glassplayer.library.formatTime
import dev.moh23rd.glassplayer.library.groupArtists
import dev.moh23rd.glassplayer.library.hiddenByFilterCount
import dev.moh23rd.glassplayer.library.minDurationLabel
import dev.moh23rd.glassplayer.library.minTracksLabel
import dev.moh23rd.glassplayer.library.songCountLabel
import dev.moh23rd.glassplayer.library.suggestedKeeper
import dev.moh23rd.glassplayer.lyrics.ExternalLyricsStore
import dev.moh23rd.glassplayer.lyrics.LyricsFolderScanner
import dev.moh23rd.glassplayer.lyrics.lyricsFolderLabel
import dev.moh23rd.glassplayer.settings.AppSettings
import kotlinx.coroutines.launch

/**
 * The cards of Settings → Library. Each is plain Material, with its switches,
 * chips and dialogs inside the card's own section:
 * - [LibraryFiltersSection]: minimum song length and minimum songs per album
 *   and per artist.
 * - [ArtistParsingSection]: split artist names, featured artists from titles
 *   and album-artist grouping.
 * - [DuplicatesSection]: the duplicate-song finder and its review dialog.
 * - [LyricsFilesSection]: the lyrics folder picker (`.lrc` and `.ttml`
 *   files), automatic scan switch and status line.
 * - [ArtCacheSection]: the album-art cache limit and Clear cache.
 * - [MetadataEditorSection]: opens the song picker and the metadata editor.
 */

// --- Library filters ------------------------------------------------------------

@Composable
fun LibraryFiltersSection() {
    val context = LocalContext.current
    val filter = AppSettings.libraryFilterState
    val tracks = LibraryCache.tracks
    val hidden = remember(tracks, filter) { hiddenByFilterCount(tracks, filter) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        FilterChoiceRow(
            title = "Minimum song length",
            options = MIN_DURATION_OPTIONS_SEC,
            selected = filter.minDurationSec,
            label = ::minDurationLabel,
            onSelect = { AppSettings.setLibraryFilter(context, filter.copy(minDurationSec = it)) },
        )
        FilterChoiceRow(
            title = "Minimum songs per album",
            options = MIN_TRACK_OPTIONS,
            selected = filter.minAlbumTracks,
            label = ::minTracksLabel,
            onSelect = { AppSettings.setLibraryFilter(context, filter.copy(minAlbumTracks = it)) },
        )
        FilterChoiceRow(
            title = "Minimum songs per artist",
            options = MIN_TRACK_OPTIONS,
            selected = filter.minArtistTracks,
            label = ::minTracksLabel,
            onSelect = { AppSettings.setLibraryFilter(context, filter.copy(minArtistTracks = it)) },
        )
        Text(
            text = if (filter.isActive) {
                "Hides $hidden of ${tracks.size} songs from Songs, Albums, Artists, Genres and Folders. " +
                    "Liked songs, playlists, Home and Search stay unfiltered."
            } else {
                "Hide short songs and songs on small albums or by small artists. Filters apply to Songs, " +
                    "Albums, Artists, Genres and Folders; Liked songs, playlists, Home and Search stay unfiltered."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun FilterChoiceRow(
    title: String,
    options: List<Int>,
    selected: Int,
    label: (Int) -> String,
    onSelect: (Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEach { option ->
                FilterChip(
                    selected = option == selected,
                    onClick = { onSelect(option) },
                    label = { Text(label(option)) },
                )
            }
        }
    }
}

// --- Artist parsing -------------------------------------------------------------

@Composable
fun ArtistParsingSection() {
    val context = LocalContext.current
    val parsing = AppSettings.artistParsingState
    val tracks = LibraryCache.tracks
    val plainCount = remember(tracks) { groupArtists(tracks).size }
    val parsedCount = remember(tracks, parsing) { groupArtists(tracks, parsing).size }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ParsingSwitch(
            title = "Split artist names",
            body = "Read ; , & feat. ft. featuring with vs. and x as separators, so \"A & B\" shows " +
                "under both artists. A slash stays, so \"AC/DC\" is one artist.",
            checked = parsing.splitSeparators,
            onChange = { AppSettings.setArtistParsing(context, parsing.copy(splitSeparators = it)) },
        )
        ParsingSwitch(
            title = "Featured artists from titles",
            body = "Add the artists named in a song title, like \"Song (feat. Name)\" or \"Song feat. Name\", " +
                "to the song's artists.",
            checked = parsing.featuredFromTitle,
            onChange = { AppSettings.setArtistParsing(context, parsing.copy(featuredFromTitle = it)) },
        )
        ParsingSwitch(
            title = "Group albums by album artist",
            body = "Keep albums with the same name by different main artists apart, so two \"Greatest Hits\" " +
                "albums no longer merge.",
            checked = parsing.albumArtistGrouping,
            onChange = { AppSettings.setArtistParsing(context, parsing.copy(albumArtistGrouping = it)) },
        )
        Text(
            text = if (parsing.isActive) {
                "Artists with this parsing: $parsedCount (plain reading: $plainCount)."
            } else {
                "All parsing is off: $plainCount artists from the artist tags."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ParsingSwitch(
    title: String,
    body: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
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
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

// --- Duplicates -------------------------------------------------------------------

@Composable
fun DuplicatesSection() {
    val tracks = LibraryCache.tracks
    val groups = remember(tracks) { duplicateGroups(tracks) }
    var showDialog by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = if (tracks.isEmpty()) "Load your library in the Library tab first." else duplicateGroupsSummary(groups),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(onClick = { showDialog = true }, enabled = groups.isNotEmpty()) {
            Text("Find duplicates")
        }
        Text(
            text = "Songs with the same title and artist, or the same title and a length within 2 seconds, " +
                "are listed as duplicates. You choose what to keep before anything is removed.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (showDialog) {
        DuplicatesDialog(groups = groups, onDismiss = { showDialog = false })
    }
}

@Composable
private fun DuplicatesDialog(groups: List<DuplicateGroup>, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val notify = rememberNotifier()
    var keepByGroup by remember(groups) {
        mutableStateOf(groups.associate { it.key to suggestedKeeper(it).id })
    }
    val toRemove = groups.flatMap { group ->
        duplicatesToRemove(group, keepByGroup[group.key] ?: suggestedKeeper(group).id)
    }
    val deleteLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            notify("Removed ${songCountLabel(toRemove.size)}")
            LibraryEvents.requestReload()
            onDismiss()
        } else {
            notify("Nothing was removed")
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Duplicates") },
        text = {
            if (groups.isEmpty()) {
                Text("No duplicate songs found.")
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(groups, key = { it.key }) { group ->
                        val keepId = keepByGroup[group.key] ?: suggestedKeeper(group).id
                        val suggestedId = suggestedKeeper(group).id
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = group.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = group.reason,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            group.tracks.forEach { track ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { keepByGroup = keepByGroup + (group.key to track.id) }
                                        .padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    RadioButton(
                                        selected = track.id == keepId,
                                        onClick = { keepByGroup = keepByGroup + (group.key to track.id) },
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = track.artist,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        val size = if (track.sizeBytes > 0) " · ${formatCacheSize(track.sizeBytes)}" else ""
                                        val hint = if (track.id == suggestedId) " · Suggested" else ""
                                        Text(
                                            text = "${formatTime(track.durationMs)}$size$hint",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (groups.isNotEmpty()) {
                TextButton(
                    enabled = toRemove.isNotEmpty(),
                    onClick = {
                        val uris = toRemove.map { Uri.parse(it.uri) }
                        val pending = runCatching {
                            MediaStore.createDeleteRequest(context.contentResolver, uris)
                        }.getOrNull()
                        if (pending == null) {
                            notify("Could not ask Android to remove the songs")
                        } else {
                            runCatching {
                                deleteLauncher.launch(IntentSenderRequest.Builder(pending.intentSender).build())
                            }.onFailure { notify("Could not ask Android to remove the songs") }
                        }
                    },
                ) {
                    Text("Remove ${songCountLabel(toRemove.size)}")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    )
}

// --- Lyrics files -----------------------------------------------------------------

@Composable
fun LyricsFilesSection() {
    val context = LocalContext.current
    val notify = rememberNotifier()
    val scope = rememberCoroutineScope()
    val autoScan = AppSettings.lrcAutoScanState
    val folderUri = AppSettings.lrcFolderUriState
    val scanning = ExternalLyricsStore.scanning
    val scanned = ExternalLyricsStore.scanned
    val totalFiles = ExternalLyricsStore.totalFiles
    val matchedFiles = ExternalLyricsStore.matchedFiles
    val matchedSongs = ExternalLyricsStore.lyrics.size
    val tracks = LibraryCache.tracks

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            AppSettings.setLrcFolderUri(context, uri.toString())
            scope.launch {
                val matched = LyricsFolderScanner.scan(context, uri.toString(), LibraryCache.tracks)
                if (ExternalLyricsStore.scanned) {
                    notify(
                        if (matched > 0) "Matched lyrics for ${songCountLabel(matched)}" else "No lyrics file matched a song",
                    )
                }
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Scan the lyrics folder automatically",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Read the folder for .lrc and .ttml files when the library loads.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = autoScan,
                onCheckedChange = { AppSettings.setLrcAutoScan(context, it) },
            )
        }
        Text(
            text = if (folderUri.isBlank()) "No lyrics folder chosen" else "Folder: ${lyricsFolderLabel(folderUri)}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { folderPicker.launch(null) }) {
                Text(if (folderUri.isBlank()) "Choose lyrics folder" else "Change folder")
            }
            OutlinedButton(
                enabled = folderUri.isNotBlank() && !scanning,
                onClick = {
                    scope.launch {
                        val matched = LyricsFolderScanner.scan(context, folderUri, LibraryCache.tracks)
                        if (ExternalLyricsStore.scanned) {
                            notify(
                                if (matched > 0) "Matched lyrics for ${songCountLabel(matched)}" else "No lyrics file matched a song",
                            )
                        } else {
                            notify("Could not read the lyrics folder")
                        }
                    }
                },
            ) {
                Text("Scan now")
            }
        }
        Text(
            text = when {
                scanning -> "Scanning the lyrics folder…"
                scanned && tracks.isEmpty() -> "No songs are loaded yet. Scan again after the Library loads."
                scanned -> "Matched $matchedSongs of ${songCountLabel(tracks.size)} from $totalFiles lyrics " +
                    "${if (totalFiles == 1) "file" else "files"} ($matchedFiles matched)."
                else -> "Choose the folder that holds your .lrc and .ttml files, then scan."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = "Android does not let the app read .lrc and .ttml files from your storage directly, so choose " +
                "the folder that holds them. Files are matched by name: Title.lrc, Artist - Title.lrc, Title - " +
                "Artist.ttml and so on, with or without a leading track number. They fill in on the Lyrics screen " +
                "when a song has no lyrics in its tags and no imported lyrics. On the Lyrics screen you can also " +
                "import a single file or edit lyrics by hand. Nothing leaves your phone.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// --- Album-art cache ----------------------------------------------------------------

@Composable
fun ArtCacheSection() {
    val context = LocalContext.current
    val notify = rememberNotifier()
    val limitMb = AppSettings.artCacheLimitMbState
    val usedBytes = ArtCache.usedBytes
    LaunchedEffect(Unit) { ArtCache.refreshUsed(context) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "Cache limit",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ART_CACHE_LIMIT_OPTIONS_MB.forEach { option ->
                FilterChip(
                    selected = option == limitMb,
                    onClick = {
                        ArtCache.setLimit(context, option)
                        notify("Album-art cache limit: ${artCacheLimitLabel(option)}")
                    },
                    label = { Text(artCacheLimitLabel(option)) },
                )
            }
        }
        Text(
            text = "Using ${formatCacheSize(usedBytes)} of ${artCacheLimitLabel(limitMb)}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedButton(
            onClick = {
                ArtCache.clear(context)
                notify("Album-art cache cleared")
            },
        ) {
            Text("Clear cache")
        }
        Text(
            text = "Album art is kept in a cache on this phone so covers load fast. Old covers are deleted " +
                "automatically when the cache passes its limit. Changing the limit clears the cache and applies at once.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// --- Metadata editor ------------------------------------------------------------------

@Composable
fun MetadataEditorSection() {
    val tracks = LibraryCache.tracks
    var picker by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Track?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "Change a song's title, artist, album, lyrics and cover, with cleanup suggestions and a safe " +
                "save that keeps a backup copy, checks the file afterwards and restores the original on failure. " +
                "You can also open it from a song's Details in the Library.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(onClick = { picker = true }, enabled = tracks.isNotEmpty()) {
            Text("Edit a song")
        }
        if (tracks.isEmpty()) {
            Text(
                text = "Load your library in the Library tab first.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    if (picker) {
        MetadataSongPickerDialog(
            tracks = tracks,
            onDismiss = { picker = false },
            onPick = { track ->
                picker = false
                editing = track
            },
        )
    }
    editing?.let { track ->
        MetadataEditorDialog(
            track = track,
            onDismiss = { editing = null },
            onSaved = {},
        )
    }
}

/** A searchable list of the songs on the phone, used to pick the song to edit. */
@Composable
private fun MetadataSongPickerDialog(
    tracks: List<Track>,
    onDismiss: () -> Unit,
    onPick: (Track) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val matches = remember(tracks, query) {
        val q = query.trim()
        if (q.isEmpty()) {
            tracks
        } else {
            tracks.filter {
                it.title.contains(q, ignoreCase = true) ||
                    it.artist.contains(q, ignoreCase = true) ||
                    it.album.contains(q, ignoreCase = true)
            }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit a song") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("Search songs") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                )
                when {
                    tracks.isEmpty() -> Text(
                        text = "No songs found. Allow music access in the Library first.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    matches.isEmpty() -> Text(
                        text = "No songs match \"$query\".",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    else -> LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                        items(matches, key = { it.id }) { track ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onPick(track) }
                                    .padding(vertical = 10.dp, horizontal = 4.dp),
                            ) {
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${track.artist} · ${track.album.ifBlank { "Unknown album" }}",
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
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    )
}
