package app.nacre.player.ui

import app.nacre.player.ui.icons.Lucide as Icons

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.nacre.player.data.Track
import app.nacre.player.library.songCountLabel
import app.nacre.player.playlist.PlaylistStore
import app.nacre.player.playlist.smartPlaylistTracks
import app.nacre.player.playlist.smartRuleSummary
import app.nacre.player.player.PlayerController
import app.nacre.player.settings.LikedStore
import dev.supergooey.materialglass.glass.GlassScope

// --- One smart playlist -------------------------------------------------------------------

@Composable
fun GlassScope.SmartPlaylistDetailScreen(
    controller: PlayerController,
    tracks: List<Track>,
    id: String,
    onBack: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSidebar: (() -> Unit)?,
) {
    val context = LocalContext.current
    val notify = rememberNotifier()
    val smart = PlaylistStore.smartPlaylists.firstOrNull { it.id == id }
    if (smart == null) {
        Column(modifier = Modifier.fillMaxSize()) {
            DetailHeader(
                title = "Smart playlist",
                subtitle = "Not found",
                onBack = onBack,
                onOpenSettings = onOpenSettings,
                onOpenSidebar = onOpenSidebar,
            )
            EmptyState(
                icon = Icons.Rounded.AutoAwesome,
                title = "Smart playlist not found",
                body = "This smart playlist is no longer there. It may have been deleted.",
                modifier = Modifier.fillMaxSize(),
            )
        }
        return
    }

    val likedIds = LikedStore.ids
    val nowSec = remember(tracks, smart.rules, likedIds) { System.currentTimeMillis() / 1000L }
    val resolved = remember(tracks, smart.rules, likedIds, nowSec) {
        smartPlaylistTracks(tracks, smart.rules, likedIds, nowSec)
    }
    var shuffleMode by rememberSaveable { mutableStateOf(false) }
    var showEdit by remember { mutableStateOf(false) }
    var showRename by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        DetailHeader(
            title = smart.name,
            subtitle = "Smart · ${smartRuleSummary(smart.rules)}",
            onBack = onBack,
            onOpenSettings = onOpenSettings,
            onOpenSidebar = onOpenSidebar,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 4.dp, bottom = LocalShellBottomInset.current + 88.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                item(key = "smart-rules") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(20.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = smartRuleSummary(smart.rules),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "${songCountLabel(resolved.size)} in your library match now.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                item(key = "smart-actions") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        OutlinedButton(onClick = { showEdit = true }, shape = RoundedCornerShape(50)) {
                            Text("Edit rules")
                        }
                        TextButton(onClick = { showRename = true }) { Text("Rename") }
                        TextButton(onClick = { showDelete = true }) { Text("Delete") }
                    }
                }
                if (resolved.isEmpty()) {
                    item(key = "smart-empty") {
                        Text(
                            text = "No songs in your library match these rules yet. Edit the rules, or add or like songs.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                } else {
                    items(resolved, key = { it.id }) { track ->
                        SongRow(
                            track = track,
                            playing = controller.currentTrack?.id == track.id && controller.isPlaying,
                            onClick = {
                                controller.playTrack(track, resolved)
                                onOpenNowPlaying()
                            },
                        )
                    }
                }
            }
            if (resolved.isNotEmpty()) {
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
                    )
                }
            }
        }
    }

    if (showEdit) {
        SmartPlaylistDialog(
            title = "Edit rules",
            confirmLabel = "Save",
            initialName = smart.name,
            initialRules = smart.rules,
            onDismiss = { showEdit = false },
            onConfirm = { name, rules ->
                showEdit = false
                PlaylistStore.renameSmart(context, smart.id, name)
                PlaylistStore.updateSmartRules(context, smart.id, rules)
            },
        )
    }
    if (showRename) {
        RenameDialog(
            title = "Rename smart playlist",
            initial = smart.name,
            confirmLabel = "Rename",
            onDismiss = { showRename = false },
            onConfirm = { name ->
                showRename = false
                PlaylistStore.renameSmart(context, smart.id, name)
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
                        PlaylistStore.deleteSmart(context, smart.id)
                        notify("Deleted \"${smart.name}\"")
                        onBack()
                    },
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDelete = false }) { Text("Cancel") }
            },
            title = { Text("Delete smart playlist?") },
            text = {
                Text("\"${smart.name}\" is removed. Your songs and likes stay as they are.")
            },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        )
    }
}
