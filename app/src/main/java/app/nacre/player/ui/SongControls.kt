package app.nacre.player.ui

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.nacre.player.data.Track
import app.nacre.player.library.formatTime
import app.nacre.player.playlist.Playlist
import app.nacre.player.player.PlayerController
import app.nacre.player.settings.LikedStore
import app.nacre.player.ux.HapticKind
import app.nacre.player.ux.SongTapAction
import app.nacre.player.ux.UxHost
import app.nacre.player.ux.UxSettingsStore
import app.nacre.player.ux.smoothCornerDp
import app.nacre.player.ui.icons.Lucide as Icons
import dev.supergooey.materialglass.components.GlassButtonSize
import dev.supergooey.materialglass.components.GlassIconButton
import dev.supergooey.materialglass.components.GlassIconButtonWidth
import dev.supergooey.materialglass.components.GlassSplitButton
import dev.supergooey.materialglass.glass.GlassScope

/**
 * The shared pieces of the main tabs and detail screens: the editorial
 * header, song and group rows, section labels, empty states, the glass
 * "Play all / Shuffle all" split button, and the Lucide-icon dialogs.
 */

/** Shows a short message at the bottom of the screen. */
@Composable
fun rememberNotifier(): (String) -> Unit {
    val context = LocalContext.current
    return remember(context) {
        { message -> Toast.makeText(context, message, Toast.LENGTH_SHORT).show() }
    }
}

/**
 * The top of Home, Search and Library: the Nacre wordmark and two glass
 * icon buttons on the first line, then the large page title and one-line
 * status below. The background stays full-bleed behind the status bar; only
 * this content is inset.
 */
@Composable
fun GlassScope.TabHeader(
    title: String,
    subtitle: String,
    onOpenSidebar: (() -> Unit)?,
    onOpenSettings: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(start = NacreSpace.gutter, end = NacreSpace.sm, top = 6.dp, bottom = 4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NacreWordmark(modifier = Modifier.weight(1f))
            if (onOpenSidebar != null) {
                GlassIconButton(
                    onClick = onOpenSidebar,
                    size = GlassButtonSize.Medium,
                    width = GlassIconButtonWidth.Default,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ViewSidebar,
                        contentDescription = "Shortcuts",
                        modifier = Modifier.size(NacreIconSize.large),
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
                    modifier = Modifier.size(NacreIconSize.large),
                )
            }
        }
        Text(
            text = title,
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(end = 8.dp),
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp, end = 8.dp),
        )
    }
}

/** A small overline above a group of rows inside a list. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(start = 8.dp, end = 8.dp, top = 14.dp, bottom = 4.dp),
    )
}

/**
 * One song row: art (or the track number), title, artist (or [secondary]),
 * duration, an animated playing mark and a heart. Flat on the page, not a
 * floating card. Swipe right to play next, swipe left to add to the queue.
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
    val corner = RoundedCornerShape(14.dp)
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
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (trackNumber > 0) {
                Box(modifier = Modifier.size(52.dp), contentAlignment = Alignment.Center) {
                    Text(
                        text = trackNumber.toString().padStart(2, '0'),
                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace),
                        color = if (playing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                AlbumArt(track = track, modifier = Modifier.size(52.dp), corner = 11.dp)
            }
            Spacer(Modifier.width(12.dp))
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
            if (playing) {
                NowPlayingBars(
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 6.dp, end = 4.dp),
                )
            } else {
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = formatTime(track.durationMs),
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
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
                        modifier = Modifier.size(NacreIconSize.medium),
                    )
                }
            }
        }
    }
    if (askOpen) {
        NacreAlertDialog(
            onDismissRequest = { askOpen = false },
            title = {
                Text(
                    text = track.title,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "What should a song tap do?",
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

/** One album, artist, genre or folder row: a leading picture or icon, title, subtitle and a chevron. */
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
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading()
        Spacer(Modifier.width(12.dp))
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
        Spacer(Modifier.width(6.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier.size(NacreIconSize.medium),
        )
    }
}

/** A tonal rounded square with a centred Lucide icon, used for genre and playlist rows. */
@Composable
fun LeadingIcon(icon: ImageVector, modifier: Modifier = Modifier, size: Dp = 56.dp) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(NacreIconSize.large),
        )
    }
}

/**
 * The floating glass "Play all / Shuffle all" split button over lists. It
 * plays [tracks] in order or shuffles them with the saved rules. With
 * [playlist] set, playback starts as that playlist and uses its own equaliser.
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
                modifier = Modifier.size(NacreIconSize.large),
            )
        },
    ) {
        Icon(
            imageVector = if (shuffleMode) Icons.Rounded.Shuffle else Icons.Rounded.PlayArrow,
            contentDescription = null,
            modifier = Modifier.size(GlassButtonSize.Medium.leadingIconSize),
        )
        Text(if (shuffleMode) shuffleLabel else playLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A centred empty state with a crafted tonal mark, title, explanation and optional action. */
@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier = modifier.padding(horizontal = NacreSpace.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        NacreEmptyMark(icon)
        Spacer(Modifier.height(NacreSpace.lg))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 320.dp),
        )
        if (action != null) {
            Spacer(Modifier.height(NacreSpace.xl))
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
        title = "Let Nacre read your music",
        body = "Nacre needs access to audio files on this phone to show and play your music. Everything stays on this device.",
        modifier = modifier,
    ) {
        Button(onClick = onRequestPermission, shape = RoundedCornerShape(12.dp)) {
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
        icon = Icons.Rounded.MusicNote,
        title = "No songs here yet",
        body = "Add music to this phone. Nacre will find it and keep it available offline.",
        modifier = modifier,
    )
}

/**
 * Details of one song: artist, album, duration and file URI. With
 * [onEditMetadata] set, the dialog also offers "Edit tags".
 */
@Composable
fun TrackDetailsDialog(track: Track, onDismiss: () -> Unit, onEditMetadata: (() -> Unit)? = null) {
    NacreAlertDialog(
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
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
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
