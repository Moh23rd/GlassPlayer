package app.phonokeep.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import app.phonokeep.player.playlist.PlaylistStore
import app.phonokeep.player.playlist.SmartRules
import app.phonokeep.player.playlist.SmartSort
import app.phonokeep.player.ui.theme.CodaTheme
import app.phonokeep.player.ui.theme.CodaType

/** Largest number the smart-rule fields accept, so a typed value cannot overflow. */
private const val RULE_NUMBER_MAX = 100_000

/** Reads a number typed in a rule field: blank or bad text means 0 ("any"). */
private fun ruleNumber(text: String): Int =
    text.trim().toIntOrNull()?.coerceIn(0, RULE_NUMBER_MAX) ?: 0

/** Minutes as text for a saved rule in seconds; 0 or less reads as blank ("any"). */
private fun ruleMinutes(seconds: Int): String =
    (seconds / 60).takeIf { it > 0 }?.toString().orEmpty()

/**
 * The rules written by the smart playlist editor: trimmed text rules, the
 * liked switch, the limits typed in minutes, days and songs, and the sort.
 * [app.phonokeep.player.playlist.sanitizeSmartRules] cleans them once more.
 */
internal fun rulesFromEditor(
    artist: String,
    genre: String,
    album: String,
    title: String,
    likedOnly: Boolean,
    minMinutes: String,
    maxMinutes: String,
    addedDays: String,
    limit: String,
    sort: SmartSort,
): SmartRules = SmartRules(
    artist = artist,
    genre = genre,
    album = album,
    title = title,
    likedOnly = likedOnly,
    minDurationSec = ruleNumber(minMinutes) * 60,
    maxDurationSec = ruleNumber(maxMinutes) * 60,
    addedWithinDays = ruleNumber(addedDays),
    limit = ruleNumber(limit),
    sort = sort,
)

/**
 * Edit playlist: the name (saved with Rename) and the songs in order. Each song
 * row can move one step up or down or leave the playlist; every song change
 * goes to [PlaylistStore] at once, so the list and the M3U8 copy follow.
 */
@Composable
fun EditPlaylistSheet(controller: CodaController, playlistId: String) {
    val colors = CodaTheme.colors
    val context = controller.context
    val playlist = controller.playlists.firstOrNull { it.id == playlistId }
    if (playlist == null) {
        SheetTitle("Edit playlist")
        SheetNote("Playlist not found")
        return
    }
    var name by remember(playlistId) { mutableStateOf(playlist.name) }
    val tracksById = remember(controller.allTracks, controller.tracks) {
        (controller.allTracks + controller.tracks).associateBy { it.id }
    }
    val last = playlist.trackIds.lastIndex
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 520.dp)
            .verticalScroll(rememberScrollState())
            .padding(bottom = 10.dp),
    ) {
        SheetTitle("Edit playlist")
        CodaInput(
            value = name,
            onValueChange = { name = it },
            placeholder = "Playlist name",
            modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp),
        )
        PlayPill(
            text = "Rename",
            onClick = { if (name.isNotBlank()) PlaylistStore.rename(context, playlistId, name.trim()) },
            icon = null,
            modifier = Modifier.padding(horizontal = 22.dp, vertical = 8.dp),
        )
        SheetSection("Songs")
        if (playlist.trackIds.isEmpty()) {
            CodaText(
                "No songs yet",
                style = CodaType.Secondary,
                color = colors.textSecondary,
                modifier = Modifier.padding(horizontal = 22.dp, vertical = 8.dp),
            )
        }
        playlist.trackIds.forEachIndexed { index, id ->
            val track = tracksById[id]
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CodaText(
                    "${index + 1}",
                    style = CodaType.Caption,
                    color = colors.textSecondary,
                    modifier = Modifier.width(22.dp),
                )
                Column(Modifier.weight(1f)) {
                    CodaText(track?.title ?: "Not in your library", style = CodaType.Body, maxLines = 1)
                    if (track != null) {
                        CodaText(track.artist, style = CodaType.Caption, color = colors.textSecondary, maxLines = 1)
                    }
                }
                MoveButton(CodaIcons.ArrowUp, contentDescription = "Move up", enabled = index > 0, rotated = false) {
                    PlaylistStore.moveTrack(context, playlistId, index, index - 1)
                }
                MoveButton(CodaIcons.ArrowUp, contentDescription = "Move down", enabled = index < last, rotated = true) {
                    PlaylistStore.moveTrack(context, playlistId, index, index + 1)
                }
                CircleButton(
                    CodaIcons.Trash,
                    onClick = { PlaylistStore.removeAt(context, playlistId, index) },
                    size = 32.dp,
                    iconSize = 15.dp,
                    background = colors.surface,
                    tint = colors.accent,
                    contentDescription = "Remove from playlist",
                )
            }
        }
    }
}

/** Small round arrow for the song order; [rotated] turns the up arrow into a down arrow. */
@Composable
private fun MoveButton(icon: ImageVector, contentDescription: String, enabled: Boolean, rotated: Boolean, onClick: () -> Unit) {
    val colors = CodaTheme.colors
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(RoundedCornerShape(50))
            .background(colors.surface)
            .then(if (enabled) Modifier.tap(onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        CodaIcon(
            icon,
            tint = if (enabled) colors.text else colors.textTertiary,
            modifier = if (rotated) Modifier.rotate(180f) else Modifier,
            size = 15.dp,
            contentDescription = contentDescription,
        )
    }
}

/**
 * Smart playlist editor: make a new smart playlist when [smartId] is null, or
 * change the name and rules of the saved one. Rule fields left blank (or 0)
 * match any song. Save writes the rules to [PlaylistStore]; an existing smart
 * playlist can also be deleted here.
 */
@Composable
fun SmartPlaylistSheet(controller: CodaController, smartId: String?) {
    val context = controller.context
    val existing = smartId?.let { id -> controller.smartPlaylists.firstOrNull { it.id == id } }
    if (smartId != null && existing == null) {
        SheetTitle("Edit smart playlist")
        SheetNote("Smart playlist not found")
        return
    }
    val rules = existing?.rules ?: SmartRules()
    var name by remember(smartId) { mutableStateOf(existing?.name.orEmpty()) }
    var artist by remember(smartId) { mutableStateOf(rules.artist) }
    var genre by remember(smartId) { mutableStateOf(rules.genre) }
    var album by remember(smartId) { mutableStateOf(rules.album) }
    var title by remember(smartId) { mutableStateOf(rules.title) }
    var likedOnly by remember(smartId) { mutableStateOf(rules.likedOnly) }
    var minMinutes by remember(smartId) { mutableStateOf(ruleMinutes(rules.minDurationSec)) }
    var maxMinutes by remember(smartId) { mutableStateOf(ruleMinutes(rules.maxDurationSec)) }
    var addedDays by remember(smartId) { mutableStateOf(rules.addedWithinDays.takeIf { it > 0 }?.toString().orEmpty()) }
    var limit by remember(smartId) { mutableStateOf(rules.limit.takeIf { it > 0 }?.toString().orEmpty()) }
    var sort by remember(smartId) { mutableStateOf(rules.sort) }
    val sorts = SmartSort.entries
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 520.dp)
            .verticalScroll(rememberScrollState())
            .padding(bottom = 10.dp),
    ) {
        SheetTitle(if (existing == null) "New smart playlist" else "Edit smart playlist")
        CodaInput(
            value = name,
            onValueChange = { name = it },
            placeholder = "Playlist name",
            modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp),
        )
        SheetSection("Rules")
        SheetNote("Blank fields match any song.")
        CodaInput(
            value = artist,
            onValueChange = { artist = it },
            placeholder = "Artist",
            modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 4.dp),
        )
        CodaInput(
            value = genre,
            onValueChange = { genre = it },
            placeholder = "Genre",
            modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 4.dp),
        )
        CodaInput(
            value = album,
            onValueChange = { album = it },
            placeholder = "Album",
            modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 4.dp),
        )
        CodaInput(
            value = title,
            onValueChange = { title = it },
            placeholder = "Title",
            modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 4.dp),
        )
        SheetToggle("Liked songs only", checked = likedOnly) { likedOnly = it }
        CodaInput(
            value = minMinutes,
            onValueChange = { minMinutes = it },
            placeholder = "Shortest (minutes)",
            modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 4.dp),
        )
        CodaInput(
            value = maxMinutes,
            onValueChange = { maxMinutes = it },
            placeholder = "Longest (minutes)",
            modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 4.dp),
        )
        CodaInput(
            value = addedDays,
            onValueChange = { addedDays = it },
            placeholder = "Added in the last (days)",
            modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 4.dp),
        )
        CodaInput(
            value = limit,
            onValueChange = { limit = it },
            placeholder = "Song limit",
            modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 4.dp),
        )
        SheetSection("Sort")
        ChipRow(sorts.map { it.label }, sorts.indexOf(sort)) { sort = sorts[it] }
        PlayPill(
            text = "Save",
            onClick = {
                val built = rulesFromEditor(
                    artist = artist,
                    genre = genre,
                    album = album,
                    title = title,
                    likedOnly = likedOnly,
                    minMinutes = minMinutes,
                    maxMinutes = maxMinutes,
                    addedDays = addedDays,
                    limit = limit,
                    sort = sort,
                )
                if (existing == null) {
                    val created = PlaylistStore.createSmart(context, name.trim().ifEmpty { "New smart playlist" }, built)
                    controller.sheet = null
                    controller.open(CodaDetail.Smart(created.id))
                } else {
                    PlaylistStore.renameSmart(context, existing.id, name.trim().ifEmpty { existing.name })
                    PlaylistStore.updateSmartRules(context, existing.id, built)
                    controller.sheet = null
                }
            },
            icon = null,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 8.dp),
        )
        if (existing != null) {
            SheetAction(CodaIcons.Trash, "Delete smart playlist", destructive = true) {
                PlaylistStore.deleteSmart(context, existing.id)
                controller.sheet = null
                if ((controller.detail as? CodaDetail.Smart)?.id == existing.id) controller.backDetail()
            }
        }
    }
}
