package dev.moh23rd.glassplayer.ui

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.moh23rd.glassplayer.data.Track
import dev.moh23rd.glassplayer.library.LibrarySection
import dev.moh23rd.glassplayer.library.SortOrder
import dev.moh23rd.glassplayer.library.formatTime
import dev.moh23rd.glassplayer.library.groupAlbums
import dev.moh23rd.glassplayer.library.sortTracks
import dev.moh23rd.glassplayer.player.PlayerController
import dev.moh23rd.glassplayer.settings.AppSettings
import dev.supergooey.materialglass.glass.GlassScope

/**
 * The Home tab: a landing page with shortcuts to the library sections, the
 * song that was playing ("Jump back in"), the newest songs and a strip of
 * albums. Plain Material cards and rows on the calm backdrop; glass stays on
 * the sidebar and settings buttons in the header. Home cards grow in
 * Segment 11.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GlassScope.HomeTab(
    controller: PlayerController,
    tracks: List<Track>,
    loading: Boolean,
    hasPermission: Boolean,
    denied: Boolean,
    onOpenNowPlaying: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSidebar: (() -> Unit)?,
    onOpenSearch: () -> Unit,
    onOpenSection: (LibrarySection) -> Unit,
    onOpenLiked: () -> Unit,
    onOpenAlbum: (String) -> Unit,
    onRequestPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
) {
    val current = controller.currentTrack
    val subtitle = when {
        current != null -> if (controller.isPlaying) "Playing ${current.title}" else "Paused: ${current.title}"
        !hasPermission -> "Local music, on your phone"
        loading -> "Loading songs…"
        tracks.isEmpty() -> "No songs"
        else -> "Your music, offline"
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TabHeader(
            title = "Glass Player",
            subtitle = subtitle,
            onOpenSidebar = onOpenSidebar,
            onOpenSettings = onOpenSettings,
        )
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

                !hasPermission -> LibraryAccessState(
                    denied = denied,
                    onRequestPermission = onRequestPermission,
                    onOpenAppSettings = onOpenAppSettings,
                    modifier = Modifier.align(Alignment.Center),
                )

                tracks.isEmpty() -> NoTracksState(Modifier.align(Alignment.Center))

                else -> HomeContent(
                    controller = controller,
                    tracks = tracks,
                    onOpenNowPlaying = onOpenNowPlaying,
                    onOpenSearch = onOpenSearch,
                    onOpenSection = onOpenSection,
                    onOpenLiked = onOpenLiked,
                    onOpenAlbum = onOpenAlbum,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HomeContent(
    controller: PlayerController,
    tracks: List<Track>,
    onOpenNowPlaying: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSection: (LibrarySection) -> Unit,
    onOpenLiked: () -> Unit,
    onOpenAlbum: (String) -> Unit,
) {
    val recent = remember(tracks) { sortTracks(tracks, SortOrder.Recent) }
    val parsing = AppSettings.artistParsingState
    val albums = remember(tracks, parsing) { groupAlbums(tracks, parsing) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        // Jump back in: the song that is loaded in the player.
        item(key = "jump-back") {
            val track = controller.currentTrack
            if (track != null) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
                    tonalElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(28.dp))
                        .clickable(onClick = onOpenNowPlaying),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "Jump back in",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AlbumArt(track = track, modifier = Modifier.size(56.dp), corner = 14.dp)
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
                                    text = "${track.artist} · ${formatTime(controller.positionMs)} / ${formatTime(controller.durationMs)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(onClick = { controller.togglePlayPause() }) {
                                Icon(
                                    imageVector = if (controller.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (controller.isPlaying) "Pause" else "Play",
                                )
                            }
                            IconButton(onClick = { controller.next() }) {
                                Icon(imageVector = Icons.Rounded.SkipNext, contentDescription = "Next")
                            }
                        }
                    }
                }
            }
        }

        // Shortcuts to the tabs and library sections.
        item(key = "shortcuts") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Shortcuts",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AssistChip(
                        onClick = {
                            controller.shuffleAll(tracks)
                            onOpenNowPlaying()
                        },
                        label = { Text("Shuffle all") },
                        leadingIcon = { Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    )
                    AssistChip(
                        onClick = onOpenSearch,
                        label = { Text("Search") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    )
                    AssistChip(
                        onClick = onOpenLiked,
                        label = { Text("Liked") },
                        leadingIcon = { Icon(Icons.Rounded.FavoriteBorder, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    )
                    AssistChip(
                        onClick = { onOpenSection(LibrarySection.Albums) },
                        label = { Text("Albums") },
                        leadingIcon = { Icon(Icons.Rounded.Album, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    )
                    AssistChip(
                        onClick = { onOpenSection(LibrarySection.Folders) },
                        label = { Text("Folders") },
                        leadingIcon = { Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    )
                    AssistChip(
                        onClick = { onOpenSection(LibrarySection.Playlists) },
                        label = { Text("Playlists") },
                        leadingIcon = { Icon(Icons.Rounded.PlaylistPlay, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    )
                }
            }
        }

        // The newest songs.
        item(key = "recent") {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Recently added",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
                recent.take(5).forEach { track ->
                    SongRow(
                        track = track,
                        playing = controller.currentTrack?.id == track.id && controller.isPlaying,
                        onClick = {
                            controller.playTrack(track, recent)
                            onOpenNowPlaying()
                        },
                    )
                }
            }
        }

        // A strip of albums; tapping one opens its detail screen.
        item(key = "albums") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Albums",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(albums.take(8), key = { it.key }) { album ->
                        Column(
                            modifier = Modifier
                                .width(136.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .clickable { onOpenAlbum(album.key) },
                        ) {
                            AlbumArt(track = album.cover, modifier = Modifier.size(136.dp), corner = 20.dp)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = album.title,
                                style = MaterialTheme.typography.titleSmall,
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
                }
            }
        }
    }
}
