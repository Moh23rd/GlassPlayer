package app.nacre.player.ui

import app.nacre.player.ui.icons.Lucide as Icons

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.nacre.player.playback.EQ_CUSTOM_LABEL
import app.nacre.player.playback.EQ_PRESET_CUSTOM
import app.nacre.player.playback.EqualizerSession
import app.nacre.player.playback.EqualizerSettings
import app.nacre.player.playback.eqBandDbLabel
import app.nacre.player.playback.eqFrequencyLabel
import app.nacre.player.playback.eqSliderSteps
import app.nacre.player.playback.sanitizeEqLevel
import app.nacre.player.playback.snapEqLevel
import app.nacre.player.playlist.Playlist
import app.nacre.player.playlist.PlaylistStore
import app.nacre.player.player.PlayerController

// --- Per-playlist equaliser sheet ---------------------------------------------------------

/**
 * The playlist's own equaliser: a frosted glass sheet opened from the
 * equaliser button in the playlist header. It takes the playlist's cover
 * colour, like the other pop-ups. Turning "Own equaliser" on seeds the
 * playlist equaliser from what the app equaliser shows now; presets and band
 * sliders edit the playlist's values; Save stores them on the playlist and
 * applies them at once when the playlist is the one playing.
 *
 * AppShell hosts it in the shell's glass scope, so it blurs the screen behind
 * it and slides up from the bottom of the window.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlaylistEqSheet(controller: PlayerController, playlist: Playlist, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val notify = rememberNotifier()
    val snapshot by EqualizerSession.state.collectAsState()
    val devicePresetBands = snapshot.presetBandLevels
    var draft by remember(playlist.id) { mutableStateOf(playlist.eq) }
    var drag by remember { mutableStateOf<Map<Int, Short>>(emptyMap()) }
    val bandCount = snapshot.bandLevelsMb.size
    val min = snapshot.minLevelMb.toInt()
    val max = snapshot.maxLevelMb.toInt()

    fun save() {
        val saved = draft
        val finalEq = saved?.let { eq ->
            val bands = if (bandCount > 0) {
                List(bandCount) { index ->
                    eq.bandLevelsMb.getOrElse(index) { snapshot.bandLevelsMb.getOrElse(index) { 0 } }
                }
            } else {
                eq.bandLevelsMb
            }
            eq.copy(bandLevelsMb = bands)
        }
        PlaylistStore.setEq(context, playlist.id, finalEq)
        PlaylistStore.playlists.firstOrNull { it.id == playlist.id }?.let { controller.updatePlaylistEq(it) }
        notify(
            if (finalEq != null) {
                "Saved the equaliser for \"${playlist.name}\""
            } else {
                "\"${playlist.name}\" now uses the app equaliser"
            },
        )
        onDismiss()
    }

    GlassSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Equalizer,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp),
                )
                Text(
                    text = "Playlist equaliser",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Text(
                text = "Used while \"${playlist.name}\" plays, instead of the app equaliser. " +
                    "With the switch off the playlist uses the app equaliser.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Own equaliser",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Saved with this playlist only.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = draft != null,
                    onCheckedChange = { on ->
                        drag = emptyMap()
                        draft = if (on) {
                            EqualizerSettings(
                                enabled = true,
                                preset = snapshot.preset,
                                bandLevelsMb = snapshot.bandLevelsMb,
                            )
                        } else {
                            null
                        }
                    },
                )
            }

            val current = draft
            if (current == null) {
                Text(
                    text = "This playlist uses the app equaliser. Turn on Own equaliser to give it its own curve.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else if (!snapshot.available) {
                Text(
                    text = "The equaliser starts with the player, and this phone needs a system equaliser. " +
                        "Play a song, then come back to set the bands. You can still save the switch below.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text(
                    text = "Preset",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = current.preset == EQ_PRESET_CUSTOM,
                        onClick = { draft = current.copy(preset = EQ_PRESET_CUSTOM) },
                        label = { Text(EQ_CUSTOM_LABEL) },
                    )
                    snapshot.presetNames.forEachIndexed { index, name ->
                        FilterChip(
                            selected = current.preset == index,
                            onClick = {
                                drag = emptyMap()
                                // Show and save the device's bands for the chosen preset
                                // instead of keeping the previous preset's curve.
                                val bands = when {
                                    index == snapshot.preset && snapshot.bandLevelsMb.isNotEmpty() ->
                                        snapshot.bandLevelsMb
                                    devicePresetBands.getOrNull(index)?.isNotEmpty() == true ->
                                        devicePresetBands.getOrNull(index).orEmpty()
                                    else -> snapshot.bandLevelsMb.ifEmpty { current.bandLevelsMb }
                                }
                                draft = current.copy(preset = index, bandLevelsMb = bands)
                            },
                            label = { Text(name) },
                        )
                    }
                }
                snapshot.bandLevelsMb.forEachIndexed { index, fallback ->
                    val level = drag[index] ?: current.bandLevelsMb.getOrElse(index) { fallback }
                    val hz = snapshot.bandCenterHz.getOrNull(index) ?: 0
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = eqFrequencyLabel(hz).ifBlank { "Band ${index + 1}" },
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = eqBandDbLabel(level.toInt()),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Slider(
                            value = level.toFloat(),
                            onValueChange = { raw -> drag = drag + (index to snapEqLevel(raw, min, max)) },
                            onValueChangeFinished = {
                                val value = drag[index] ?: level
                                drag = drag - index
                                val bands = List(bandCount) { i ->
                                    if (i == index) {
                                        value
                                    } else {
                                        current.bandLevelsMb.getOrElse(i) {
                                            snapshot.bandLevelsMb.getOrElse(i) { 0 }
                                        }
                                    }
                                }
                                draft = current.copy(preset = EQ_PRESET_CUSTOM, bandLevelsMb = bands)
                            },
                            valueRange = min.toFloat()..max.toFloat(),
                            steps = eqSliderSteps(min, max),
                        )
                    }
                }
                OutlinedButton(
                    onClick = {
                        drag = emptyMap()
                        draft = current.copy(
                            preset = EQ_PRESET_CUSTOM,
                            bandLevelsMb = List(bandCount) { sanitizeEqLevel(0, min, max) },
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Reset to flat")
                }
            }

            Button(onClick = { save() }, modifier = Modifier.fillMaxWidth()) {
                Text("Save")
            }
        }
    }
}
