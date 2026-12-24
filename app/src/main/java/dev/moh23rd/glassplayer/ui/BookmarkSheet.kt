package dev.moh23rd.glassplayer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.moh23rd.glassplayer.bookmarks.Bookmark
import dev.moh23rd.glassplayer.bookmarks.BookmarkStore
import dev.moh23rd.glassplayer.bookmarks.bookmarksForTrack
import dev.moh23rd.glassplayer.data.Track
import dev.moh23rd.glassplayer.library.formatTime
import dev.moh23rd.glassplayer.player.PlayerController

/**
 * The plain Material bottom sheet for the audio bookmarks of the song in
 * [controller], opened from the bookmark glass button in Now Playing. It adds
 * a bookmark at the current position with an optional name; tap a bookmark to
 * jump to it, rename it or delete it. Glass stays on the Now Playing controls;
 * the sheet is plain Material.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookmarkSheet(controller: PlayerController, onDismiss: () -> Unit) {
    val track = controller.currentTrack ?: return
    val context = LocalContext.current
    val notify = rememberNotifier()
    val all = BookmarkStore.bookmarks
    val list = remember(all, track.id) { bookmarksForTrack(all, track.id) }
    var label by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<Bookmark?>(null) }
    var deleting by remember { mutableStateOf<Bookmark?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Bookmarks",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "${track.title} · ${track.artist}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            OutlinedTextField(
                value = label,
                onValueChange = { label = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Name (optional)") },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
            )
            Button(
                onClick = {
                    val position = controller.positionMs
                    BookmarkStore.add(context, track.id, position, label)
                    label = ""
                    notify("Bookmark saved at ${formatTime(position)}")
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(50),
            ) {
                Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Bookmark this position (${formatTime(controller.positionMs)})")
            }
            if (list.isEmpty()) {
                Text(
                    text = "No bookmarks in this song yet. Mark a spot to jump back to it later.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 6.dp),
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    list.forEach { bookmark ->
                        BookmarkRow(
                            bookmark = bookmark,
                            track = track,
                            onJump = {
                                controller.seekTo(bookmark.positionMs)
                                onDismiss()
                            },
                            onRename = { editing = bookmark },
                            onDelete = { deleting = bookmark },
                        )
                    }
                }
            }
        }
    }

    editing?.let { bookmark ->
        RenameBookmarkDialog(
            bookmark = bookmark,
            onDismiss = { editing = null },
            onRename = { newLabel ->
                BookmarkStore.rename(context, bookmark.id, newLabel)
                editing = null
            },
        )
    }
    deleting?.let { bookmark ->
        DeleteBookmarkDialog(
            bookmark = bookmark,
            onDismiss = { deleting = null },
            onDelete = {
                BookmarkStore.delete(context, bookmark.id)
                deleting = null
            },
        )
    }
}

/** One bookmark row: tap to jump to the position, with rename and delete buttons. */
@Composable
fun BookmarkRow(
    bookmark: Bookmark,
    track: Track,
    onJump: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onJump)
            .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Bookmark,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = bookmark.label,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${formatTime(bookmark.positionMs)} · ${track.title}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onRename, modifier = Modifier.size(40.dp)) {
            Icon(
                imageVector = Icons.Rounded.Edit,
                contentDescription = "Rename ${bookmark.label}",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(40.dp)) {
            Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = "Delete ${bookmark.label}",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/** Asks for a new name for [bookmark]. A blank name goes back to the default. */
@Composable
fun RenameBookmarkDialog(bookmark: Bookmark, onDismiss: () -> Unit, onRename: (String) -> Unit) {
    var text by remember(bookmark.id) { mutableStateOf(bookmark.label) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename bookmark") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Name") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
            )
        },
        confirmButton = {
            TextButton(onClick = { onRename(text) }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    )
}

/** Asks before deleting [bookmark]. */
@Composable
fun DeleteBookmarkDialog(bookmark: Bookmark, onDismiss: () -> Unit, onDelete: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete bookmark?") },
        text = { Text("“${bookmark.label}” at ${formatTime(bookmark.positionMs)} will be removed.") },
        confirmButton = {
            TextButton(onClick = onDelete) { Text("Delete") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    )
}
