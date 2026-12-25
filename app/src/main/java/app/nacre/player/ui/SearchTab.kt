package app.nacre.player.ui

import app.nacre.player.ui.icons.Lucide as Icons

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.nacre.player.data.Track
import app.nacre.player.library.AlbumGroup
import app.nacre.player.library.ArtistGroup
import app.nacre.player.library.DEFAULT_SEARCH_KINDS
import app.nacre.player.library.GenreGroup
import app.nacre.player.library.SearchKind
import app.nacre.player.library.SearchResults
import app.nacre.player.library.formatTime
import app.nacre.player.library.searchLibrary
import app.nacre.player.library.songCountLabel
import app.nacre.player.player.PlayerController
import app.nacre.player.playlist.Playlist
import app.nacre.player.playlist.SmartPlaylist
import app.nacre.player.settings.AppSettings
import dev.supergooey.materialglass.glass.GlassScope
import kotlinx.coroutines.launch

/** A playlist in search results: its id, name and whether it is a smart playlist. */
private data class PlaylistHit(val id: String, val name: String, val smart: Boolean)

/** One row of the flat search results list. */
private sealed interface SearchEntry {
    data class Header(val kind: SearchKind, val count: Int) : SearchEntry
    data class Note(val key: String, val text: String) : SearchEntry
    data class Song(val track: Track) : SearchEntry
    data class Album(val group: AlbumGroup) : SearchEntry
    data class Artist(val group: ArtistGroup) : SearchEntry
    data class Genre(val group: GenreGroup) : SearchEntry
    data class Playlist(val id: String, val name: String, val smart: Boolean) : SearchEntry
}

private fun entryKey(entry: SearchEntry): String = when (entry) {
    is SearchEntry.Header -> "header-${entry.kind.name}"
    is SearchEntry.Note -> "note-${entry.key}"
    is SearchEntry.Song -> "song-${entry.track.id}"
    is SearchEntry.Album -> "album-${entry.group.key}"
    is SearchEntry.Artist -> "artist-${entry.group.name.lowercase()}"
    is SearchEntry.Genre -> "genre-${entry.group.name.lowercase()}"
    is SearchEntry.Playlist -> "playlist-${if (entry.smart) "s" else "r"}-${entry.id}"
}

/**
 * The flat list of search results: for every enabled filter a heading with
 * the match count, then the results, or a short note when nothing matched.
 */
private fun buildSearchEntries(
    results: SearchResults,
    kinds: List<SearchKind>,
    query: String,
    playlistHits: List<PlaylistHit> = emptyList(),
): List<SearchEntry> {
    val shown = query.trim()
    val entries = ArrayList<SearchEntry>()
    for (kind in kinds) {
        when (kind) {
            SearchKind.Songs -> {
                entries += SearchEntry.Header(kind, results.songs.size)
                if (results.songs.isEmpty()) {
                    entries += SearchEntry.Note(kind.name, "No songs match \"$shown\".")
                } else {
                    results.songs.forEach { entries += SearchEntry.Song(it) }
                }
            }

            SearchKind.Albums -> {
                entries += SearchEntry.Header(kind, results.albums.size)
                if (results.albums.isEmpty()) {
                    entries += SearchEntry.Note(kind.name, "No albums match \"$shown\".")
                } else {
                    results.albums.forEach { entries += SearchEntry.Album(it) }
                }
            }

            SearchKind.Artists -> {
                entries += SearchEntry.Header(kind, results.artists.size)
                if (results.artists.isEmpty()) {
                    entries += SearchEntry.Note(kind.name, "No artists match \"$shown\".")
                } else {
                    results.artists.forEach { entries += SearchEntry.Artist(it) }
                }
            }

            SearchKind.Genres -> {
                entries += SearchEntry.Header(kind, results.genres.size)
                if (results.genres.isEmpty()) {
                    entries += SearchEntry.Note(kind.name, "No genres match \"$shown\".")
                } else {
                    results.genres.forEach { entries += SearchEntry.Genre(it) }
                }
            }

            SearchKind.Playlists -> {
                entries += SearchEntry.Header(kind, results.playlists.size)
                if (results.playlists.isEmpty()) {
                    entries += SearchEntry.Note(kind.name, "No playlists match \"$shown\".")
                } else {
                    results.playlists.forEach { name ->
                        val matches = playlistHits.filter { it.name == name }
                        if (matches.isEmpty()) {
                            entries += SearchEntry.Playlist(id = "", name = name, smart = false)
                        } else {
                            matches.forEach { hit ->
                                entries += SearchEntry.Playlist(hit.id, hit.name, hit.smart)
                            }
                        }
                    }
                }
            }
        }
    }
    return entries
}

/**
 * The Search tab: global search across songs, albums, artists, genres and
 * playlists. Filter chips pick which kinds to search; recent searches are
 * saved and shown while the box is empty. Songs can be multi-selected for
 * Play, Play next and Add to queue. Tapping a song plays the song results as
 * the queue, so playback continues through the matches. The "Locate current
 * song" button scrolls to the playing song when it is among the song results.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GlassScope.SearchTab(
    controller: PlayerController,
    tracks: List<Track>,
    playlists: List<Playlist>,
    smartPlaylists: List<SmartPlaylist>,
    loading: Boolean,
    hasPermission: Boolean,
    denied: Boolean,
    onOpenNowPlaying: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSidebar: (() -> Unit)?,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenGenre: (String) -> Unit,
    onOpenPlaylist: (String) -> Unit = {},
    onOpenSmartPlaylist: (String) -> Unit = {},
    onRequestPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
) {
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    val notify = rememberNotifier()
    val scope = rememberCoroutineScope()
    var query by rememberSaveable { mutableStateOf("") }
    var enabled by rememberSaveable { mutableStateOf(DEFAULT_SEARCH_KINDS) }
    var selectMode by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf<Set<Long>>(emptySet()) }
    val listState = rememberLazyListState()
    val history = AppSettings.searchHistoryState
    val currentTrack = controller.currentTrack
    val kinds = remember(enabled) { SearchKind.entries.filter { it in enabled } }
    val playlistHits = remember(playlists, smartPlaylists) {
        playlists.map { PlaylistHit(it.id, it.name, smart = false) } +
            smartPlaylists.map { PlaylistHit(it.id, it.name, smart = true) }
    }
    val parsing = AppSettings.artistParsingState
    val results = remember(tracks, query, enabled, playlistHits, parsing) {
        searchLibrary(tracks, query, enabled, playlists = playlistHits.map { it.name }, parsing = parsing)
    }
    val entries = remember(results, kinds, query, playlistHits) {
        buildSearchEntries(results, kinds, query, playlistHits)
    }

    LaunchedEffect(query, enabled) {
        selected = emptySet()
        selectMode = false
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TabHeader(
            title = "Search",
            subtitle = "Find anything in your library",
            onOpenSidebar = onOpenSidebar,
            onOpenSettings = onOpenSettings,
        )

        // Search field: a tonal rounded rectangle that matches Nacre's panel family.
        TextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = NacreSpace.gutter, vertical = 6.dp),
            placeholder = {
                Text(
                    text = "Search your library",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    modifier = Modifier.size(NacreIconSize.medium),
                )
            },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(
                        onClick = {
                            query = ""
                            keyboard?.hide()
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear search",
                            modifier = Modifier.size(NacreIconSize.medium),
                        )
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.86f),
                disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                disabledIndicatorColor = Color.Transparent,
            ),
            keyboardActions = KeyboardActions(
                onSearch = {
                    keyboard?.hide()
                    AppSettings.addSearchHistory(context, query)
                },
                onDone = {
                    keyboard?.hide()
                    AppSettings.addSearchHistory(context, query)
                },
            ),
        )

        // Filter chips: which kinds of result to search. One scrollable row so
        // they never push the results off screen at large font scales.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = NacreSpace.gutter, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SearchKind.entries.forEach { kind ->
                NacreChip(
                    text = kind.label,
                    selected = kind in enabled,
                    onClick = {
                        enabled = if (kind in enabled) enabled - kind else enabled + kind
                    },
                )
            }
        }

        if (query.isNotBlank() && currentTrack != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 8.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = {
                        val index = entries.indexOfFirst { it is SearchEntry.Song && it.track.id == currentTrack.id }
                        if (index >= 0) {
                            scope.launch { listState.animateScrollToItem(index) }
                        } else {
                            notify("The current song is not in these results")
                        }
                    },
                ) {
                    Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(NacreIconSize.small))
                    Spacer(Modifier.width(4.dp))
                    Text("Locate current song")
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            when {
                loading -> NacreLoading(
                    message = "Searching your library…",
                    modifier = Modifier.align(Alignment.Center),
                )

                !hasPermission -> LibraryAccessState(
                    denied = denied,
                    onRequestPermission = onRequestPermission,
                    onOpenAppSettings = onOpenAppSettings,
                    modifier = Modifier.align(Alignment.Center),
                )

                tracks.isEmpty() -> NoTracksState(Modifier.align(Alignment.Center))

                query.isBlank() -> HistoryView(
                    history = history,
                    onPick = { item ->
                        query = item
                        AppSettings.addSearchHistory(context, item)
                    },
                    onClear = { AppSettings.clearSearchHistory(context) },
                )

                kinds.isEmpty() -> EmptyState(
                    icon = Icons.Rounded.Search,
                    title = "No filters on",
                    body = "Turn on a filter above to search songs, albums, artists, genres or playlists.",
                    modifier = Modifier.fillMaxSize(),
                )

                else -> {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 8.dp,
                            end = 8.dp,
                            bottom = LocalShellBottomInset.current + 16.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        itemsIndexed(entries, key = { _, entry -> entryKey(entry) }) { _, entry ->
                            when (entry) {
                                is SearchEntry.Header -> SearchHeaderRow(
                                    entry = entry,
                                    onToggleSelect = if (entry.kind == SearchKind.Songs && entry.count > 0) {
                                        {
                                            selectMode = !selectMode
                                            selected = emptySet()
                                        }
                                    } else {
                                        null
                                    },
                                    selectMode = selectMode,
                                )

                                is SearchEntry.Note -> Text(
                                    text = entry.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                )

                                is SearchEntry.Song -> {
                                    val track = entry.track
                                    if (selectMode) {
                                        SelectableSongRow(
                                            track = track,
                                            checked = track.id in selected,
                                            onToggle = {
                                                selected = if (track.id in selected) selected - track.id else selected + track.id
                                            },
                                            modifier = Modifier.padding(horizontal = 4.dp),
                                        )
                                    } else {
                                        SongRow(
                                            track = track,
                                            playing = currentTrack?.id == track.id && controller.isPlaying,
                                            onClick = {
                                                AppSettings.addSearchHistory(context, query)
                                                controller.playTrack(track, results.songs)
                                                onOpenNowPlaying()
                                            },
                                            modifier = Modifier
                                                .animateItem()
                                                .padding(horizontal = 4.dp),
                                        )
                                    }
                                }

                                is SearchEntry.Album -> LibraryGroupRow(
                                    title = entry.group.title,
                                    subtitle = "${entry.group.artist} · ${songCountLabel(entry.group.tracks.size)}",
                                    onClick = {
                                        AppSettings.addSearchHistory(context, query)
                                        onOpenAlbum(entry.group.key)
                                    },
                                    modifier = Modifier.padding(horizontal = 4.dp),
                                ) {
                                    AlbumArt(track = entry.group.cover, modifier = Modifier.size(56.dp), corner = 14.dp)
                                }

                                is SearchEntry.Artist -> LibraryGroupRow(
                                    title = entry.group.name,
                                    subtitle = songCountLabel(entry.group.tracks.size),
                                    onClick = {
                                        AppSettings.addSearchHistory(context, query)
                                        onOpenArtist(entry.group.name)
                                    },
                                    modifier = Modifier.padding(horizontal = 4.dp),
                                ) {
                                    AlbumArt(track = entry.group.tracks.first(), modifier = Modifier.size(56.dp), corner = 28.dp)
                                }

                                is SearchEntry.Genre -> LibraryGroupRow(
                                    title = entry.group.name,
                                    subtitle = songCountLabel(entry.group.tracks.size),
                                    onClick = {
                                        AppSettings.addSearchHistory(context, query)
                                        onOpenGenre(entry.group.name)
                                    },
                                    modifier = Modifier.padding(horizontal = 4.dp),
                                ) {
                                    LeadingIcon(icon = Icons.Rounded.Category)
                                }

                                is SearchEntry.Playlist -> LibraryGroupRow(
                                    title = entry.name,
                                    subtitle = if (entry.smart) "Smart playlist" else "Playlist",
                                    onClick = {
                                        AppSettings.addSearchHistory(context, query)
                                        if (entry.smart) {
                                            onOpenSmartPlaylist(entry.id)
                                        } else {
                                            onOpenPlaylist(entry.id)
                                        }
                                    },
                                    modifier = Modifier.padding(horizontal = 4.dp),
                                ) {
                                    LeadingIcon(icon = Icons.Rounded.PlaylistPlay)
                                }
                            }
                        }
                    }

                }
            }
        }

        // The selection bar takes real layout space below the results, so it
        // never covers the last row and can grow with the system font scale.
        if (selectMode && query.isNotBlank() && entries.isNotEmpty() && hasPermission && tracks.isNotEmpty()) {
            SelectionBar(
                selectedCount = selected.size,
                onPlay = {
                    val chosen = results.songs.filter { it.id in selected }
                    if (chosen.isNotEmpty()) {
                        AppSettings.addSearchHistory(context, query)
                        controller.playAll(chosen)
                        selectMode = false
                        selected = emptySet()
                        keyboard?.hide()
                        onOpenNowPlaying()
                    }
                },
                onPlayNext = {
                    val chosen = results.songs.filter { it.id in selected }
                    if (chosen.isNotEmpty()) {
                        if (controller.queue.isEmpty) {
                            controller.playAll(chosen)
                            onOpenNowPlaying()
                        } else {
                            chosen.reversed().forEach { controller.playNext(it) }
                            notify("Playing next: ${songCountLabel(chosen.size)}")
                        }
                        selectMode = false
                        selected = emptySet()
                    }
                },
                onAddToQueue = {
                    val chosen = results.songs.filter { it.id in selected }
                    if (chosen.isNotEmpty()) {
                        chosen.forEach { controller.addToQueue(it) }
                        notify("Added to queue: ${songCountLabel(chosen.size)}")
                        selectMode = false
                        selected = emptySet()
                    }
                },
                onDone = {
                    selectMode = false
                    selected = emptySet()
                },
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun SearchHeaderRow(
    entry: SearchEntry.Header,
    onToggleSelect: (() -> Unit)?,
    selectMode: Boolean,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 4.dp, top = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "${entry.kind.label.uppercase()} · ${entry.count}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (onToggleSelect != null) {
            TextButton(onClick = onToggleSelect) {
                Text(if (selectMode) "Done" else "Select")
            }
        }
    }
}

/** One song in select mode: a checkbox, art, title and artist. */
@Composable
private fun SelectableSongRow(
    track: Track,
    checked: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onToggle)
            .padding(start = 4.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = { onToggle() })
        AlbumArt(track = track, modifier = Modifier.size(52.dp), corner = 11.dp)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${track.artist} · ${formatTime(track.durationMs)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** The action bar shown while songs are selected in the search results: a flat tonal panel, never a floating card. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SelectionBar(
    selectedCount: Int,
    onPlay: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    NacrePanel(modifier = modifier) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (selectedCount == 1) "1 selected" else "$selectedCount selected",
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
            FlowRow(
                modifier = Modifier.padding(start = 2.dp, bottom = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(0.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                TextButton(onClick = onPlay, enabled = selectedCount > 0) { Text("Play", maxLines = 1) }
                TextButton(onClick = onPlayNext, enabled = selectedCount > 0) { Text("Play next", maxLines = 1) }
                TextButton(onClick = onAddToQueue, enabled = selectedCount > 0) { Text("Add to queue", maxLines = 1) }
            }
        }
    }
}

/** The recent searches, shown while the search box is empty. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HistoryView(history: List<String>, onPick: (String) -> Unit, onClear: () -> Unit) {
    if (history.isEmpty()) {
        EmptyState(
            icon = Icons.Rounded.Search,
            title = "Search your music",
            body = "Find songs, albums, artists, genres and playlists by name. Your recent searches show here.",
            modifier = Modifier.fillMaxSize(),
        )
        return
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = NacreSpace.gutter, vertical = 10.dp)
            .padding(bottom = LocalShellBottomInset.current),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "YOUR HISTORY",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                )
                Text(
                    text = "Recent searches",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            TextButton(onClick = onClear) { Text("Clear", maxLines = 1) }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            history.forEach { item ->
                NacreChip(
                    text = item,
                    selected = false,
                    icon = Icons.Rounded.History,
                    onClick = { onPick(item) },
                )
            }
        }
    }
}
