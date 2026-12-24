package dev.moh23rd.glassplayer.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.ViewSidebar
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.moh23rd.glassplayer.data.Track
import dev.moh23rd.glassplayer.library.formatTime
import dev.moh23rd.glassplayer.playlist.Playlist
import dev.moh23rd.glassplayer.player.PlayerController
import dev.moh23rd.glassplayer.settings.LikedStore
import dev.moh23rd.glassplayer.ux.HapticKind
import dev.moh23rd.glassplayer.ux.SongTapAction
import dev.moh23rd.glassplayer.ux.UxHost
import dev.moh23rd.glassplayer.ux.UxSettingsStore
import dev.moh23rd.glassplayer.ux.smoothCornerDp
import dev.supergooey.materialglass.components.GlassButtonSize
import dev.supergooey.materialglass.components.GlassIconButton
import dev.supergooey.materialglass.components.GlassIconButtonWidth
import dev.supergooey.materialglass.components.GlassSplitButton
import dev.supergooey.materialglass.glass.GlassScope

/**
 * The shared Material pieces of the app shell tabs (Home, Search, Library) and
 * their detail screens: song rows, group rows, section labels, the empty
 * states, the "Play all / Shuffle all" split button and the top header with
 * its glass sidebar and settings buttons. List content is never glass.
 */

/** Shows a short message at the bottom of the screen. */
@Composable
fun rememberNotifier(): (String) -> Unit {
    val context = LocalContext.current
    return remember(context) {
        { message -> Toast.makeText(context, message, Toast.LENGTH_SHORT).show() }
    }
}

/** The top of a tab: title, subtitle, and the glass sidebar and settings buttons. */
@Composable
fun GlassScope.TabHeader(
    title: String,
    subtitle: String,
    onOpenSidebar: (() -> Unit)?,
    onOpenSettings: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(start = 20.dp, end = 16.dp, top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (onOpenSidebar != null) {
            GlassIconButton(
                onClick = onOpenSidebar,
                size = GlassButtonSize.Medium,
                width = GlassIconButtonWidth.Default,
            ) {
                Icon(
                    imageVector = Icons.Rounded.ViewSidebar,
                    contentDescription = "Shortcuts",
                )
            }
            Spacer(Modifier.width(8.dp))
        }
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
}

/** A small heading above a group of rows inside a list. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 4.dp),
    )
}

/**
 * One song row: art (or the track number), title, artist (or [secondary]),
 * duration, a now-playing mark and a heart. Not glass: it scrolls.
 *
 * The Song tap setting decides what a tap does: play now ([onClick]), play
 * next, add to queue or ask each time. Swiping the row right plays the song
 * next, swiping it left adds it to the queue, when those gestures are on.
 */
@Composable
fun SongRow(
    track: Track,
    playing: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showLike: Boolean = true,
    trackNumber: Int = 0,
    secondary: String? = null,
) {
    val context = LocalContext.current
    val settings = UxSettingsStore.settings
    val controller = UxHost.controller
    val notify = rememberNotifier()
    val haptics = rememberAppHaptics()
    var askOpen by remember { mutableStateOf(false) }
    val playNext: (() -> Unit)? = if (controller != null) {
        {
            controller.playNext(track)
            haptics(HapticKind.Confirm)
            notify("Playing next: ${track.title}")
        }
    } else {
        null
    }
    val addToQueue: (() -> Unit)? = if (controller != null) {
        {
            controller.addToQueue(track)
            haptics(HapticKind.Confirm)
            notify("Added to queue: ${track.title}")
        }
    } else {
        null
    }
    val corner = RoundedCornerShape(smoothCornerDp(22f, settings.smoothCorners).dp)
    SwipeActionRow(
        onPlayNext = playNext,
        onAddToQueue = addToQueue,
        modifier = modifier,
    ) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(corner)
            .clickable {
                when (settings.songTapAction) {
                    SongTapAction.PlayNow -> onClick()
                    SongTapAction.PlayNext -> {
                        if (playNext != null) playNext() else onClick()
                    }
                    SongTapAction.AddToQueue -> {
                        if (addToQueue != null) addToQueue() else onClick()
                    }
                    SongTapAction.Ask -> askOpen = true
                }
            }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (trackNumber > 0) {
            Box(modifier = Modifier.size(52.dp), contentAlignment = Alignment.Center) {
                Text(
                    text = trackNumber.toString(),
                    style = MaterialTheme.typography.titleMedium,
                    color = if (playing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            AlbumArt(track = track, modifier = Modifier.size(52.dp), corner = 14.dp)
        }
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
                text = secondary ?: track.artist,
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
    if (askOpen) {
        AlertDialog(
            onDismissRequest = { askOpen = false },
            title = {
                Text(
                    text = track.title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "What should this tap do?",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(
                        onClick = {
                            askOpen = false
                            onClick()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Play now") }
                    TextButton(
                        onClick = {
                            askOpen = false
                            if (playNext != null) playNext() else onClick()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Play next") }
                    TextButton(
                        onClick = {
                            askOpen = false
                            if (addToQueue != null) addToQueue() else onClick()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Add to queue") }
                }
            },
            confirmButton = {
                TextButton(onClick = { askOpen = false }) { Text("Cancel") }
            },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        )
    }
}

/** One album, artist, genre or folder row: a leading picture or icon, a title and a subtitle. */
@Composable
fun LibraryGroupRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leading: @Composable () -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading()
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** A rounded square with a centred icon, used as the leading picture of genre and playlist rows. */
@Composable
fun LeadingIcon(icon: ImageVector, modifier: Modifier = Modifier, size: Dp = 56.dp) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size / 4))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(size * 0.46f),
        )
    }
}

/**
 * The floating "Play all / Shuffle all" glass split button used over the
 * lists: it plays [tracks] in order or shuffles them with the saved rules.
 * With [playlist] set, playback starts as that playlist and uses its own
 * equaliser when it has one. [playLabel], [shuffleLabel] and
 * [trailingDescription] let a screen name the list (for example "Play Smart
 * Mix" on Home or "Play replay mix" on a Recap).
 */
@Composable
fun GlassScope.PlayAllButton(
    controller: PlayerController,
    tracks: List<Track>,
    shuffleMode: Boolean,
    onShuffleChange: (Boolean) -> Unit,
    onPlayed: () -> Unit,
    modifier: Modifier = Modifier,
    playlist: Playlist? = null,
    playLabel: String = "Play all",
    shuffleLabel: String = "Shuffle all",
    trailingDescription: String = "Shuffle all",
) {
    GlassSplitButton(
        onLeadingClick = {
            if (tracks.isNotEmpty()) {
                if (playlist != null) {
                    if (shuffleMode) {
                        controller.playPlaylistShuffled(playlist, tracks)
                    } else {
                        controller.playPlaylist(playlist, tracks)
                    }
                } else if (shuffleMode) {
                    controller.shuffleAll(tracks)
                } else {
                    controller.playAll(tracks)
                }
                onPlayed()
            }
        },
        checked = shuffleMode,
        onCheckedChange = onShuffleChange,
        size = GlassButtonSize.Medium,
        modifier = modifier,
        trailingContentDescription = trailingDescription,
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
        Text(if (shuffleMode) shuffleLabel else playLabel)
    }
}

/** A centred empty state with an icon, a title, a plain explanation and an optional action. */
@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier = modifier.padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
            modifier = Modifier.size(72.dp),
        )
        Spacer(Modifier.height(20.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (action != null) {
            Spacer(Modifier.height(24.dp))
            action()
        }
    }
}

/** The state shown when the app has no access to the phone's audio files yet. */
@Composable
fun LibraryAccessState(
    denied: Boolean,
    onRequestPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    EmptyState(
        icon = Icons.Rounded.LibraryMusic,
        title = "Allow music access",
        body = "Glass Player needs access to audio files on this phone to show your music. Nothing leaves your device.",
        modifier = modifier,
    ) {
        Button(onClick = onRequestPermission, shape = RoundedCornerShape(50)) {
            Text("Allow access")
        }
        if (denied) {
            TextButton(onClick = onOpenAppSettings) {
                Text("Open app settings")
            }
        }
    }
}

/** The state shown when access is allowed but the phone has no songs. */
@Composable
fun NoTracksState(modifier: Modifier = Modifier) {
    EmptyState(
        icon = Icons.Rounded.Search,
        title = "No songs found",
        body = "Add some music to this phone and it will show up here.",
        modifier = modifier,
    )
}

/**
 * Details of one song: artist, album, duration and file URI. With
 * [onEditMetadata] set, the dialog also offers "Edit tags", which opens the
 * metadata editor ([MetadataEditorDialog]).
 */
@Composable
fun TrackDetailsDialog(track: Track, onDismiss: () -> Unit, onEditMetadata: (() -> Unit)? = null) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onEditMetadata != null) {
                    TextButton(onClick = onEditMetadata) { Text("Edit tags") }
                }
                TextButton(onClick = onDismiss) { Text("Close") }
            }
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

/** Shares a song file through Android's share sheet. */
fun shareTrack(context: Context, track: Track) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "audio/*"
        putExtra(Intent.EXTRA_STREAM, Uri.parse(track.uri))
        putExtra(Intent.EXTRA_SUBJECT, track.title)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching { context.startActivity(Intent.createChooser(send, "Share song")) }
}

/** Opens this app's page in the system settings (for permissions). */
fun openAppSettings(context: Context) {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", context.packageName, null),
    )
    runCatching { context.startActivity(intent) }
}
