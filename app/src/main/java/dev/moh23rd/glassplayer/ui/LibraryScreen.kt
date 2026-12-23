package dev.moh23rd.glassplayer.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.SortByAlpha
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.moh23rd.glassplayer.R
import dev.moh23rd.glassplayer.data.Track
import dev.moh23rd.glassplayer.library.LibraryCache
import dev.moh23rd.glassplayer.library.MediaStoreSource
import dev.moh23rd.glassplayer.library.SortOrder
import dev.moh23rd.glassplayer.library.filterTracks
import dev.moh23rd.glassplayer.library.formatTime
import dev.moh23rd.glassplayer.library.sortTracks
import dev.moh23rd.glassplayer.player.PlayerController
import dev.moh23rd.glassplayer.settings.LikedStore
import dev.supergooey.materialglass.components.GlassButtonSize
import dev.supergooey.materialglass.components.GlassFabMenu
import dev.supergooey.materialglass.components.GlassFabMenuItem
import dev.supergooey.materialglass.components.GlassFabSize
import dev.supergooey.materialglass.components.GlassIconButton
import dev.supergooey.materialglass.components.GlassIconButtonWidth
import dev.supergooey.materialglass.components.GlassRadialMenu
import dev.supergooey.materialglass.components.GlassRadialMenuItem
import dev.supergooey.materialglass.components.GlassRadialMenuState
import dev.supergooey.materialglass.components.GlassSplitButton
import dev.supergooey.materialglass.components.glassRadialMenuSource
import dev.supergooey.materialglass.glass.GlassScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The library: every local audio file, from MediaStore.
 *
 * Glass on the floating controls only: the search and settings [GlassIconButton]s
 * in the header, the "Play all" / shuffle [GlassSplitButton] and the sort
 * [GlassFabMenu] at the bottom, and the long-press [GlassRadialMenu] on a
 * song. The list itself is plain content on a calm gradient backdrop.
 *
 * Each song row has a heart to like or unlike the song. Liked songs are saved
 * and used by the Favor liked songs shuffle rule.
 */
@Composable
fun LibraryScreen(
    controller: PlayerController,
    onOpenNowPlaying: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current

    // --- Permission and library loading -------------------------------------
    var hasPermission by remember { mutableStateOf(MediaStoreSource.hasPermission(context)) }
    var askedOnce by rememberSaveable { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasPermission = granted
        askedOnce = true
    }
    LaunchedEffect(Unit) {
        if (!hasPermission && !askedOnce) {
            askedOnce = true
            permissionLauncher.launch(Manifest.permission.READ_MEDIA_AUDIO)
        }
    }

    var allTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    LaunchedEffect(hasPermission) {
        if (!hasPermission) {
            allTracks = emptyList()
            LibraryCache.tracks = emptyList()
            loading = false
            return@LaunchedEffect
        }
        loading = true
        allTracks = withContext(Dispatchers.IO) { MediaStoreSource.load(context) }
        LibraryCache.tracks = allTracks
        loading = false
    }

    // --- Screen state --------------------------------------------------------
    var query by rememberSaveable { mutableStateOf("") }
    var sortOrder by rememberSaveable { mutableStateOf(SortOrder.Title) }
    var shuffleMode by rememberSaveable { mutableStateOf(false) }
    var fabExpanded by remember { mutableStateOf(false) }
    var detailsTrack by remember { mutableStateOf<Track?>(null) }
    val radial = remember { GlassRadialMenuState() }
    val focusRequester = remember { FocusRequester() }

    val songs = remember(allTracks, query, sortOrder) {
        sortTracks(filterTracks(allTracks, query), sortOrder)
    }
    val notify: (String) -> Unit = remember(context) {
        { message -> Toast.makeText(context, message, Toast.LENGTH_SHORT).show() }
    }

    // --- Long-press actions ---------------------------------------------------
    val radialTrack = radial.sourceKey?.let { key ->
        (key as? Long)?.let { id ->
            songs.firstOrNull { it.id == id } ?: allTracks.firstOrNull { it.id == id }
        }
    }
    val radialItems = if (radialTrack == null) {
        emptyList()
    } else {
        listOf(
            GlassRadialMenuItem(painterResource(R.drawable.radial_play_next), "Play next") {
                controller.playNext(radialTrack)
                notify("Playing next: ${radialTrack.title}")
            },
            GlassRadialMenuItem(painterResource(R.drawable.radial_queue), "Add to queue") {
                controller.addToQueue(radialTrack)
                notify("Added to queue: ${radialTrack.title}")
            },
            GlassRadialMenuItem(painterResource(R.drawable.radial_share), "Share") {
                shareTrack(context, radialTrack)
            },
            GlassRadialMenuItem(painterResource(R.drawable.radial_info), "Details") {
                detailsTrack = radialTrack
            },
        )
    }

    GlassScope(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize()) {
            LibraryBackdrop(Modifier.matchParentSize())

            Column(modifier = Modifier.fillMaxSize()) {
                // Header: title, search and theme glass buttons.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(start = 20.dp, end = 16.dp, top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Glass Player",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = when {
                                !hasPermission -> "Local music, on your phone"
                                songs.isEmpty() -> "No songs"
                                songs.size == 1 -> "1 song"
                                else -> "${songs.size} songs"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    GlassIconButton(
                        onClick = {
                            if (query.isNotEmpty()) {
                                query = ""
                                keyboard?.hide()
                            } else {
                                focusRequester.requestFocus()
                            }
                        },
                        size = GlassButtonSize.Medium,
                        width = GlassIconButtonWidth.Default,
                    ) {
                        Icon(
                            imageVector = if (query.isNotEmpty()) Icons.Rounded.Close else Icons.Rounded.Search,
                            contentDescription = if (query.isNotEmpty()) "Clear search" else "Search",
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    GlassIconButton(
                        onClick = onOpenSettings,
                        size = GlassButtonSize.Medium,
                        width = GlassIconButtonWidth.Default,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Settings",
                        )
                    }
                }

                // Search field. Plain Material: it scrolls with the content area.
                TextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .focusRequester(focusRequester),
                    placeholder = { Text("Search songs, artists, albums") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            GlassIconButton(
                                onClick = {
                                    query = ""
                                    keyboard?.hide()
                                },
                                size = GlassButtonSize.Small,
                                width = GlassIconButtonWidth.Default,
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear search", modifier = Modifier.size(18.dp))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(28.dp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.86f),
                        disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        disabledIndicatorColor = Color.Transparent,
                    ),
                    keyboardActions = KeyboardActions(onDone = { keyboard?.hide() }),
                )

                // The list, or the loading / empty state.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    when {
                        loading -> CircularProgressIndicator(
                            modifier = Modifier.align(Alignment.Center),
                            color = MaterialTheme.colorScheme.primary,
                        )

                        songs.isEmpty() -> EmptyLibrary(
                            hasPermission = hasPermission,
                            denied = askedOnce && !hasPermission,
                            noMatches = allTracks.isNotEmpty(),
                            query = query,
                            onRequestPermission = {
                                permissionLauncher.launch(Manifest.permission.READ_MEDIA_AUDIO)
                            },
                            onOpenSettings = { openAppSettings(context) },
                            modifier = Modifier.align(Alignment.Center),
                        )

                        else -> LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(top = 4.dp, bottom = 148.dp, start = 8.dp, end = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            items(songs, key = { it.id }) { track ->
                                val playing = controller.currentTrack?.id == track.id && controller.isPlaying
                                SongRow(
                                    track = track,
                                    playing = playing,
                                    onClick = {
                                        keyboard?.hide()
                                        controller.playTrack(track, songs)
                                        onOpenNowPlaying()
                                    },
                                    modifier = Modifier
                                        .glassRadialMenuSource(radial, key = track.id)
                                        .graphicsLayer { alpha = if (radial.sourceKey == track.id) 0f else 1f },
                                )
                            }
                        }
                    }
                }
            }

            // Bottom glass controls: Play all / shuffle split button and sort FAB menu.
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                GlassSplitButton(
                    onLeadingClick = {
                        if (songs.isNotEmpty()) {
                            if (shuffleMode) controller.shuffleAll(songs) else controller.playAll(songs)
                            onOpenNowPlaying()
                        }
                    },
                    checked = shuffleMode,
                    onCheckedChange = { shuffleMode = it },
                    size = GlassButtonSize.Medium,
                    trailingContentDescription = "Shuffle all",
                    trailingStateDescription = { if (it) "Shuffle on" else "Shuffle off" },
                    trailingContent = {
                        Icon(
                            imageVector = Icons.Rounded.Shuffle,
                            contentDescription = null,
                            modifier = Modifier.size(24.dp),
                        )
                    },
                ) {
                    Icon(
                        imageVector = if (shuffleMode) Icons.Rounded.Shuffle else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(GlassButtonSize.Medium.leadingIconSize),
                    )
                    Text(if (shuffleMode) "Shuffle all" else "Play all")
                }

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
            GlassRadialMenu(
                state = radial,
                items = radialItems,
                lifted = { key ->
                    val track = (key as? Long)?.let { id ->
                        songs.firstOrNull { it.id == id } ?: allTracks.firstOrNull { it.id == id }
                    }
                    if (track != null) {
                        SongRow(track = track, playing = false, onClick = {}, showLike = false)
                    }
                },
            )
        }
    }

    detailsTrack?.let { track ->
        TrackDetailsDialog(track = track, onDismiss = { detailsTrack = null })
    }
}

/** A calm theme gradient with two soft blurred color blobs, so the glass has something to bend. */
@Composable
private fun LibraryBackdrop(modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = modifier.background(
            Brush.verticalGradient(
                listOf(scheme.primaryContainer, scheme.surface, scheme.secondaryContainer),
            ),
        ),
    ) {
        Box(
            modifier = Modifier
                .size(340.dp)
                .align(Alignment.TopEnd)
                .offset(x = 110.dp, y = (-90).dp)
                .blur(110.dp)
                .background(scheme.tertiaryContainer.copy(alpha = 0.9f), CircleShape),
        )
        Box(
            modifier = Modifier
                .size(300.dp)
                .align(Alignment.BottomStart)
                .offset(x = (-90).dp, y = 60.dp)
                .blur(110.dp)
                .background(scheme.primary.copy(alpha = 0.32f), CircleShape),
        )
    }
}

/** One song row: art, title, artist and duration. Not glass: it scrolls. */
@Composable
private fun SongRow(
    track: Track,
    playing: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showLike: Boolean = true,
) {
    val context = LocalContext.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AlbumArt(track = track, modifier = Modifier.size(52.dp), corner = 14.dp)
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
        if (showLike) {
            val liked = track.id in LikedStore.ids
            IconButton(
                onClick = { LikedStore.toggle(context, track.id) },
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    imageVector = if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = if (liked) "Unlike ${track.title}" else "Like ${track.title}",
                    tint = if (liked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun EmptyLibrary(
    hasPermission: Boolean,
    denied: Boolean,
    noMatches: Boolean,
    query: String,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.LibraryMusic,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
            modifier = Modifier.size(72.dp),
        )
        Spacer(Modifier.height(20.dp))
        Text(
            text = when {
                !hasPermission -> "Allow music access"
                noMatches -> "No matches"
                else -> "No songs found"
            },
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = when {
                !hasPermission -> "Glass Player needs access to audio files on this phone to show your music. Nothing leaves your device."
                noMatches -> "No song, artist or album matches \"${query.trim()}\"."
                else -> "Add some music to this phone and it will show up here."
            },
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (!hasPermission) {
            Spacer(Modifier.height(24.dp))
            Button(
                onClick = onRequestPermission,
                shape = RoundedCornerShape(50),
            ) {
                Text("Allow access")
            }
            if (denied) {
                TextButton(onClick = onOpenSettings) {
                    Text("Open app settings")
                }
            }
        }
    }
}

@Composable
private fun TrackDetailsDialog(track: Track, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
        title = {
            Text(
                text = track.title,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DetailRow("Artist", track.artist)
                DetailRow("Album", track.album.ifBlank { "Unknown album" })
                DetailRow("Duration", formatTime(track.durationMs))
                DetailRow("File", track.uri)
            }
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    )
}

@Composable
private fun DetailRow(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

private fun SortOrder.icon(): ImageVector = when (this) {
    SortOrder.Title -> Icons.Rounded.SortByAlpha
    SortOrder.Artist -> Icons.Rounded.Person
    SortOrder.Recent -> Icons.Rounded.Schedule
}

private fun shareTrack(context: Context, track: Track) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "audio/*"
        putExtra(Intent.EXTRA_STREAM, Uri.parse(track.uri))
        putExtra(Intent.EXTRA_SUBJECT, track.title)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching { context.startActivity(Intent.createChooser(send, "Share song")) }
}

private fun openAppSettings(context: Context) {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", context.packageName, null),
    )
    runCatching { context.startActivity(intent) }
}
