package dev.moh23rd.glassplayer.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.moh23rd.glassplayer.library.Track
import dev.moh23rd.glassplayer.library.loadTracks
import dev.moh23rd.glassplayer.playback.CrossfadeCurve
import dev.moh23rd.glassplayer.playback.CrossfadeRule
import dev.moh23rd.glassplayer.playback.CROSSFADE_OPTIONS_MS
import dev.moh23rd.glassplayer.playback.crossfadeDurationLabel
import dev.moh23rd.glassplayer.playback.sanitizeCrossfadeMs
import dev.moh23rd.glassplayer.settings.AppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The crossfade part of the Playback settings card: the on/off switch, the
 * default fade length, the volume curve and the list of saved song-pair
 * transitions. Tapping a saved rule opens the same dialog to edit it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CrossfadeSection() {
    val context = LocalContext.current
    val settings = remember { AppSettings(context) }
    var enabled by remember { mutableStateOf(settings.crossfadeEnabled) }
    var durationMs by remember { mutableStateOf(settings.crossfadeMs) }
    var curve by remember { mutableStateOf(settings.crossfadeCurve) }
    var rules by remember { mutableStateOf(settings.crossfadeRules) }
    // null = closed, otherwise the rule being edited or added.
    var editing by remember { mutableStateOf<CrossfadeRule?>(null) }
    var dialogOpen by remember { mutableStateOf(false) }

    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Spacer(Modifier.size(12.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Crossfade", style = MaterialTheme.typography.titleSmall)
            Text(
                "Blend each song into the next one instead of a hard cut.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = enabled,
            onCheckedChange = { checked ->
                enabled = checked
                settings.crossfadeEnabled = checked
            },
        )
    }
    Spacer(Modifier.size(8.dp))
    Text(
        "Crossfade length",
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.size(4.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CROSSFADE_OPTIONS_MS.forEach { option ->
            FilterChip(
                selected = durationMs == option,
                onClick = {
                    durationMs = option
                    settings.crossfadeMs = option
                },
                label = { Text(crossfadeDurationLabel(option)) },
            )
        }
    }
    Spacer(Modifier.size(8.dp))
    Text(
        "Volume curve",
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.size(4.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CrossfadeCurve.entries.forEach { option ->
            FilterChip(
                selected = curve == option,
                onClick = {
                    curve = option
                    settings.crossfadeCurve = option
                },
                label = { Text(option.label) },
            )
        }
    }
    Spacer(Modifier.size(12.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "Custom transitions",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        TextButton(
            onClick = {
                editing = null
                dialogOpen = true
            },
            enabled = rules.size < MAX_CROSSFADE_RULES,
        ) {
            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text("Add transition")
        }
    }
    Text(
        "Pick two songs to set their own fade length or turn crossfade off between " +
            "them. A pair rule only applies when the first song ends into the second, " +
            "and it replaces the length and curve above.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (rules.isEmpty()) {
        Spacer(Modifier.size(8.dp))
        Text(
            "No custom transitions yet.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    } else {
        rules.forEach { rule ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        editing = rule
                        dialogOpen = true
                    }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "${rule.fromTitle} → ${rule.toTitle}",
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        crossfadeRuleSummary(rule),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = {
                    settings.crossfadeRules = rules.filterNot { it == rule }
                    rules = settings.crossfadeRules
                    if (editing == rule) dialogOpen = false
                }) {
                    Icon(Icons.Filled.Delete, contentDescription = "Delete transition")
                }
            }
        }
    }
    if (dialogOpen) {
        CrossfadeRuleDialog(
            initial = editing,
            onDismiss = { dialogOpen = false },
            onDelete = { rule ->
                settings.crossfadeRules = rules.filterNot { it == rule }
                rules = settings.crossfadeRules
                dialogOpen = false
            },
            onSave = { rule ->
                settings.crossfadeRules = rules.filterNot { it == rule }
                rules = settings.crossfadeRules
                dialogOpen = false
            },
        )
    }
}

/** One line under a saved rule that says what it does. */
fun crossfadeRuleSummary(rule: CrossfadeRule): String {
    if (rule.durationMs <= 0) return "No crossfade"
    val curve = rule.curve ?: return crossfadeDurationLabel(rule.durationMs)
    return "${crossfadeDurationLabel(rule.durationMs)} · ${curve.label}"
}

/**
 * The dialog that adds or edits one song-pair transition. The listener picks
 * the song that has to be playing and the song that comes next, then the fade
 * length (one of the standard lengths or "No crossfade") and the curve. A
 * curve left on "Default" follows the Settings curve and length above.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CrossfadeRuleDialog(
    initial: CrossfadeRule?,
    onDismiss: () -> Unit,
    onDelete: (CrossfadeRule) -> Unit,
    onSave: (CrossfadeRule) -> Unit,
) {
    val context = LocalContext.current
    val settings = remember { AppSettings(context) }
    val scope = rememberCoroutineScope()
    val defaultDurationMs = remember { settings.crossfadeMs }
    var tracks by remember { mutableStateOf<List<Track>?>(null) }
    var fromTrack by remember { mutableStateOf<Track?>(null) }
    var toTrack by remember { mutableStateOf<Track?>(null) }
    var durationMs by remember { mutableStateOf(initial?.durationMs ?: defaultDurationMs) }
    var noCrossfade by remember { mutableStateOf(initial != null && initial.durationMs <= 0) }
    var curve by remember { mutableStateOf(initial?.curve) }
    var picking by remember { mutableStateOf(0) }

    androidx.compose.runtime.LaunchedEffect(Unit) {
        val loaded = withContext(Dispatchers.IO) { loadTracks(context) }
        tracks = loaded
        if (initial != null) {
            fromTrack = loaded.firstOrNull { it.id == initial.fromId }
            toTrack = loaded.firstOrNull { it.id == initial.toId }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        androidx.compose.foundation.layout.Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 32.dp),
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.foundation.layout.Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.shapes.extraLarge)
                    .padding(20.dp),
            ) {
                Text(
                    if (initial == null) "Add transition" else "Edit transition",
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(Modifier.size(12.dp))
                SongSlot(
                    label = "When this song is playing",
                    title = fromTrack?.title ?: initial?.fromTitle,
                    onClick = { picking = 1 },
                )
                Spacer(Modifier.size(8.dp))
                SongSlot(
                    label = "And then this song starts",
                    title = toTrack?.title ?: initial?.toTitle,
                    onClick = { picking = 2 },
                )
                Spacer(Modifier.size(12.dp))
                Text(
                    "Transition length",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.size(4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !noCrossfade && durationMs == defaultDurationMs,
                        onClick = {
                            noCrossfade = false
                            durationMs = defaultDurationMs
                        },
                        label = { Text("Default (${crossfadeDurationLabel(defaultDurationMs)})") },
                    )
                    CROSSFADE_OPTIONS_MS.forEach { option ->
                        FilterChip(
                            selected = !noCrossfade && durationMs == option && option != defaultDurationMs,
                            onClick = {
                                noCrossfade = false
                                durationMs = option
                            },
                            label = { Text(crossfadeDurationLabel(option)) },
                        )
                    }
                    FilterChip(
                        selected = noCrossfade,
                        onClick = { noCrossfade = true },
                        label = { Text("No crossfade") },
                    )
                }
                if (!noCrossfade) {
                    Spacer(Modifier.size(8.dp))
                    Text(
                        "Curve",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.size(4.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = curve == null,
                            onClick = { curve = null },
                            label = { Text("Default") },
                        )
                        CrossfadeCurve.entries.forEach { option ->
                            FilterChip(
                                selected = curve == option,
                                onClick = { curve = option },
                                label = { Text(option.label) },
                            )
                        }
                    }
                }
                Spacer(Modifier.size(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (initial != null) {
                        TextButton(onClick = { onDelete(initial) }) {
                            Text("Delete", color = MaterialTheme.colorScheme.error)
                        }
                        Spacer(Modifier.weight(1f))
                    }
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Spacer(Modifier.size(8.dp))
                    OutlinedButton(
                        enabled = fromTrack != null && toTrack != null && fromTrack?.id != toTrack?.id,
                        onClick = {
                            val from = fromTrack ?: return@OutlinedButton
                            val to = toTrack ?: return@OutlinedButton
                            val rule = CrossfadeRule(
                                fromId = from.id,
                                toId = to.id,
                                fromTitle = from.title,
                                toTitle = to.title,
                                durationMs = if (noCrossfade) 0L else sanitizeCrossfadeMs(durationMs),
                                curve = if (noCrossfade) null else curve,
                            )
                            onSave(rule)
                        },
                    ) {
                        Text("Save")
                    }
                }
            }
        }
    }

    if (picking != 0) {
        SongPickerDialog(
            tracks = tracks,
            title = if (picking == 1) "Choose the first song" else "Choose the next song",
            onDismiss = { picking = 0 },
            onPick = { track ->
                if (picking == 1) fromTrack = track else toTrack = track
                picking = 0
            },
        )
    }
}

/** One song choice in the rule dialog. */
@Composable
private fun SongSlot(label: String, title: String?, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                title ?: "Choose a song",
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (title == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

/** A plain searchable list of the device's songs, loaded when the dialog opens. */
@Composable
private fun SongPickerDialog(
    tracks: List<Track>?,
    title: String,
    onDismiss: () -> Unit,
    onPick: (Track) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(tracks, query) {
        val list = tracks.orEmpty()
        if (query.isBlank()) {
            list
        } else {
            val needle = query.trim()
            list.filter {
                it.title.contains(needle, ignoreCase = true) ||
                    it.artist.contains(needle, ignoreCase = true) ||
                    it.album.contains(needle, ignoreCase = true)
            }
        }
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        androidx.compose.foundation.layout.Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.shapes.extraLarge)
                .padding(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close")
                }
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                placeholder = { Text("Search songs") },
            )
            Spacer(Modifier.size(8.dp))
            if (tracks == null) {
                Text(
                    "Loading songs…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else if (filtered.isEmpty()) {
                Text(
                    "No songs found.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                    items(filtered, key = { it.id }) { track ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPick(track) }
                                .padding(vertical = 10.dp),
                        ) {
                            Text(
                                track.title,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (track.artist.isNotBlank()) {
                                Text(
                                    track.artist,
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
}
