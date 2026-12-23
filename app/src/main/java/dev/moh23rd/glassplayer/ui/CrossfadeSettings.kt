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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.moh23rd.glassplayer.data.Track
import dev.moh23rd.glassplayer.library.MediaStoreSource
import dev.moh23rd.glassplayer.playback.CROSSFADE_OPTIONS_MS
import dev.moh23rd.glassplayer.playback.CrossfadeCurve
import dev.moh23rd.glassplayer.playback.CrossfadeRule
import dev.moh23rd.glassplayer.playback.addOrUpdateCrossfadeRule
import dev.moh23rd.glassplayer.playback.crossfadeDurationLabel
import dev.moh23rd.glassplayer.playback.removeCrossfadeRule
import dev.moh23rd.glassplayer.settings.AppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The crossfade part of the Settings Playback card: the on/off switch, the
 * default length and curve chips, the smart crossfade switch, and the list of
 * custom transitions for chosen song pairs. Plain Material controls inside the
 * Settings card; no glass.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CrossfadeSection() {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(AppSettings.crossfadeEnabled(context)) }
    var durationMs by remember { mutableStateOf(AppSettings.crossfadeMs(context)) }
    var curve by remember { mutableStateOf(AppSettings.crossfadeCurve(context)) }
    var smartEnabled by remember { mutableStateOf(AppSettings.smartCrossfadeEnabled(context)) }
    var rules by remember { mutableStateOf(AppSettings.crossfadeRules(context)) }
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<CrossfadeRule?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Crossfade",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Fade each song into the next one instead of a hard change.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = enabled,
                onCheckedChange = {
                    enabled = it
                    AppSettings.setCrossfadeEnabled(context, it)
                },
            )
        }

        Text(
            text = "Crossfade length",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CROSSFADE_OPTIONS_MS.forEach { option ->
                FilterChip(
                    selected = option == durationMs,
                    onClick = {
                        durationMs = option
                        AppSettings.setCrossfadeMs(context, option)
                    },
                    label = { Text(crossfadeDurationLabel(option)) },
                )
            }
        }

        Text(
            text = "Fade curve",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CrossfadeCurve.entries.forEach { option ->
                FilterChip(
                    selected = option == curve,
                    onClick = {
                        curve = option
                        AppSettings.setCrossfadeCurve(context, option)
                    },
                    label = { Text(option.label) },
                )
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Smart crossfade",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "When both songs have a BPM tag and their tempos match, fade on whole bars " +
                        "of the outgoing song with a smooth curve, up to the chosen length.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = smartEnabled,
                onCheckedChange = {
                    smartEnabled = it
                    AppSettings.setSmartCrossfadeEnabled(context, it)
                },
            )
        }

        Text(
            text = "Song pair transitions",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = "A pair rule applies only when the first song ends by itself and the second one " +
                "follows. It overrides the crossfade above: pick a length and curve, or \"No crossfade\" " +
                "to play that pair gaplessly.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (rules.isEmpty()) {
            Text(
                text = "No custom transitions yet. Add one to set a special fade from one song into the next.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        rules.forEach { rule ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { editing = rule }
                        .padding(vertical = 6.dp),
                ) {
                    Text(
                        text = "${rule.fromTitle} → ${rule.toTitle}",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = crossfadeRuleSummary(rule),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = {
                        rules = removeCrossfadeRule(rules, rule.fromId, rule.toId)
                        AppSettings.setCrossfadeRules(context, rules)
                    },
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Delete transition from ${rule.fromTitle} to ${rule.toTitle}",
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
        OutlinedButton(onClick = { adding = true }) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Add transition")
        }
    }

    if (adding) {
        CrossfadeRuleDialog(
            existing = null,
            onDismiss = { adding = false },
            onDelete = null,
            onSave = { rule ->
                rules = addOrUpdateCrossfadeRule(rules, rule)
                AppSettings.setCrossfadeRules(context, rules)
                adding = false
            },
        )
    }
    editing?.let { rule ->
        CrossfadeRuleDialog(
            existing = rule,
            onDismiss = { editing = null },
            onDelete = {
                rules = removeCrossfadeRule(rules, rule.fromId, rule.toId)
                AppSettings.setCrossfadeRules(context, rules)
                editing = null
            },
            onSave = { updated ->
                rules = addOrUpdateCrossfadeRule(rules, updated)
                AppSettings.setCrossfadeRules(context, rules)
                editing = null
            },
        )
    }
}

/** How a pair rule reads in its list row: "No crossfade" or "5 s · Smooth". */
fun crossfadeRuleSummary(rule: CrossfadeRule): String {
    if (rule.durationMs <= 0) return "No crossfade"
    val curveLabel = rule.curve?.label ?: "Default curve"
    return "${crossfadeDurationLabel(rule.durationMs)} · $curveLabel"
}

private enum class PickTarget { From, To }

/**
 * Adds or edits one song-pair transition: pick the first song, the next song,
 * the fade length (or No crossfade) and the curve (or Default).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CrossfadeRuleDialog(
    existing: CrossfadeRule?,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)?,
    onSave: (CrossfadeRule) -> Unit,
) {
    val context = LocalContext.current
    var tracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        tracks = withContext(Dispatchers.IO) { MediaStoreSource.load(context, readBpm = false) }
        loading = false
    }

    var fromId by remember { mutableStateOf(existing?.fromId) }
    var fromTitle by remember { mutableStateOf(existing?.fromTitle.orEmpty()) }
    var toId by remember { mutableStateOf(existing?.toId) }
    var toTitle by remember { mutableStateOf(existing?.toTitle.orEmpty()) }
    var durationMs by remember { mutableStateOf(existing?.durationMs ?: AppSettings.crossfadeMs(context)) }
    var curve by remember { mutableStateOf(existing?.curve) }
    var picker by remember { mutableStateOf<PickTarget?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "New transition" else "Edit transition") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SongSlot(
                    label = "From",
                    title = fromTitle,
                    placeholder = "Choose the first song",
                    onClick = { picker = PickTarget.From },
                )
                SongSlot(
                    label = "Into",
                    title = toTitle,
                    placeholder = "Choose the next song",
                    onClick = { picker = PickTarget.To },
                )
                if (fromId != null && toId != null && fromId == toId) {
                    Text(
                        text = "Choose two different songs.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                when {
                    loading -> Text(
                        text = "Loading your songs…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    tracks.isEmpty() -> Text(
                        text = "No songs found. Allow music access in the Library first.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Text(
                    text = "Fade",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = durationMs == 0,
                        onClick = { durationMs = 0 },
                        label = { Text("No crossfade") },
                    )
                    CROSSFADE_OPTIONS_MS.forEach { option ->
                        FilterChip(
                            selected = durationMs == option,
                            onClick = { durationMs = option },
                            label = { Text(crossfadeDurationLabel(option)) },
                        )
                    }
                }

                Text(
                    text = "Curve",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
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
        },
        confirmButton = {
            TextButton(
                enabled = fromId != null && toId != null && fromId != toId,
                onClick = {
                    val start = fromId ?: return@TextButton
                    val end = toId ?: return@TextButton
                    onSave(CrossfadeRule(start, end, fromTitle, toTitle, durationMs, curve))
                },
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) { Text("Delete") }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )

    val target = picker
    if (target != null) {
        SongPickerDialog(
            title = if (target == PickTarget.From) "Choose the first song" else "Choose the next song",
            tracks = tracks,
            onDismiss = { picker = null },
            onPick = { track ->
                if (target == PickTarget.From) {
                    fromId = track.id
                    fromTitle = track.title
                } else {
                    toId = track.id
                    toTitle = track.title
                }
                picker = null
            },
        )
    }
}

@Composable
private fun SongSlot(label: String, title: String, placeholder: String, onClick: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
            Text(
                text = title.ifBlank { placeholder },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (title.isBlank()) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )
        }
    }
}

/** A searchable list of the songs on the phone, used to pick one side of a transition. */
@Composable
private fun SongPickerDialog(
    title: String,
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
        title = { Text(title) },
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
                                    text = track.artist,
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
    )
}
