package dev.moh23rd.glassplayer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.moh23rd.glassplayer.playlist.SmartRules
import dev.moh23rd.glassplayer.playlist.SmartSort

/**
 * The smart playlist name and rule editor: the dialog for a new smart
 * playlist or for editing the rules of one, and the rule editor itself
 * ([SmartRulesEditor]) that draws the text rules, liked-only switch, minutes,
 * days added, limit and order chips. Plain Material, shared with the smart
 * playlist detail screen.
 */

/**
 * A dialog for a new smart playlist or for editing the rules of one: the
 * playlist name and the rule editor.
 */
@Composable
fun SmartPlaylistDialog(
    title: String,
    confirmLabel: String,
    initialName: String,
    initialRules: SmartRules,
    onDismiss: () -> Unit,
    onConfirm: (String, SmartRules) -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    var rules by remember { mutableStateOf(initialRules) }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { onConfirm(name, rules) }) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    placeholder = { Text("Smart playlist") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                SmartRulesEditor(rules = rules, onChange = { rules = it })
            }
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    )
}

/**
 * The smart playlist rule editor: text rules on artist, genre, album and
 * title, liked songs only, a length range in minutes, "added in the last N
 * days", a song limit and the order. Blank text and 0 mean "any" and "no
 * limit".
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SmartRulesEditor(rules: SmartRules, onChange: (SmartRules) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "Rules. Leave a field empty to allow anything.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        RuleField("Artist contains", rules.artist, { onChange(rules.copy(artist = it)) }, Modifier.fillMaxWidth())
        RuleField("Genre contains", rules.genre, { onChange(rules.copy(genre = it)) }, Modifier.fillMaxWidth())
        RuleField("Album contains", rules.album, { onChange(rules.copy(album = it)) }, Modifier.fillMaxWidth())
        RuleField("Title contains", rules.title, { onChange(rules.copy(title = it)) }, Modifier.fillMaxWidth())

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Liked songs only",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Only songs with a heart.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = rules.likedOnly,
                onCheckedChange = { onChange(rules.copy(likedOnly = it)) },
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RuleField(
                label = "Min minutes",
                value = if (rules.minDurationSec > 0) (rules.minDurationSec / 60).toString() else "",
                onChange = { raw ->
                    val minutes = raw.filter { it.isDigit() }.take(3).toIntOrNull() ?: 0
                    onChange(rules.copy(minDurationSec = minutes * 60))
                },
                modifier = Modifier.weight(1f),
                numeric = true,
            )
            RuleField(
                label = "Max minutes",
                value = if (rules.maxDurationSec > 0) (rules.maxDurationSec / 60).toString() else "",
                onChange = { raw ->
                    val minutes = raw.filter { it.isDigit() }.take(3).toIntOrNull() ?: 0
                    onChange(rules.copy(maxDurationSec = minutes * 60))
                },
                modifier = Modifier.weight(1f),
                numeric = true,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RuleField(
                label = "Added in last days",
                value = if (rules.addedWithinDays > 0) rules.addedWithinDays.toString() else "",
                onChange = { raw ->
                    val days = raw.filter { it.isDigit() }.take(4).toIntOrNull() ?: 0
                    onChange(rules.copy(addedWithinDays = days))
                },
                modifier = Modifier.weight(1f),
                numeric = true,
            )
            RuleField(
                label = "Limit songs",
                value = if (rules.limit > 0) rules.limit.toString() else "",
                onChange = { raw ->
                    val limit = raw.filter { it.isDigit() }.take(4).toIntOrNull() ?: 0
                    onChange(rules.copy(limit = limit))
                },
                modifier = Modifier.weight(1f),
                numeric = true,
            )
        }

        Text(
            text = "Order",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SmartSort.entries.forEach { sort ->
                FilterChip(
                    selected = rules.sort == sort,
                    onClick = { onChange(rules.copy(sort = sort)) },
                    label = { Text(sort.label) },
                )
            }
        }
    }
}

@Composable
private fun RuleField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    numeric: Boolean = false,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        modifier = modifier,
        keyboardOptions = if (numeric) {
            KeyboardOptions(keyboardType = KeyboardType.Number)
        } else {
            KeyboardOptions.Default
        },
    )
}
