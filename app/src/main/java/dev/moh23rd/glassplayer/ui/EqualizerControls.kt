package dev.moh23rd.glassplayer.ui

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.moh23rd.glassplayer.player.PlayerController
import dev.moh23rd.glassplayer.playback.EQ_CUSTOM_LABEL
import dev.moh23rd.glassplayer.playback.EQ_PRESET_CUSTOM
import dev.moh23rd.glassplayer.playback.EqualizerSession
import dev.moh23rd.glassplayer.playback.eqBandDbLabel
import dev.moh23rd.glassplayer.playback.eqFrequencyLabel
import dev.moh23rd.glassplayer.playback.eqSliderSteps
import dev.moh23rd.glassplayer.playback.snapEqLevel

/**
 * The equaliser controls: the on/off switch, the preset chips (Custom plus
 * the phone's own presets), one slider per band and "Reset to flat". Plain
 * Material; shared by the Settings card and the Now Playing sheet.
 *
 * The state comes from [EqualizerSession] (written by the service's
 * EqualizerController); every change goes to the service through
 * [PlayerController]. While a band is dragged its value is kept locally and
 * sent when the drag ends.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EqualizerControls(controller: PlayerController, modifier: Modifier = Modifier) {
    val snapshot by EqualizerSession.state.collectAsState()
    var drag by remember { mutableStateOf<Map<Int, Short>>(emptyMap()) }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        when {
            !snapshot.ready -> Text(
                text = "The equaliser starts with the player. Open a song and come back.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            !snapshot.available -> Text(
                text = "This phone does not offer a system equaliser, so these controls are not available.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            else -> {
                val overrideName = snapshot.overrideName
                if (overrideName != null) {
                    Text(
                        text = "Playlist equaliser for \"$overrideName\" is active. " +
                            "Changing a control here makes these values the app equaliser and turns the playlist equaliser off.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "System equaliser",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Shapes the sound of every song in the player. Works with the app closed " +
                                "and across crossfades.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = snapshot.enabled,
                        onCheckedChange = { controller.setEqualizerEnabled(it) },
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
                            selected = snapshot.preset == EQ_PRESET_CUSTOM,
                            onClick = { controller.selectEqualizerPreset(EQ_PRESET_CUSTOM) },
                            label = { Text(EQ_CUSTOM_LABEL) },
                        )
                        snapshot.presetNames.forEachIndexed { index, name ->
                            FilterChip(
                                selected = snapshot.preset == index,
                                onClick = { controller.selectEqualizerPreset(index) },
                                label = { Text(name) },
                            )
                        }
                    }
                }

                val min = snapshot.minLevelMb.toInt()
                val max = snapshot.maxLevelMb.toInt()
                snapshot.bandLevelsMb.forEachIndexed { index, level ->
                    val shown = drag[index] ?: level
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
                                text = eqBandDbLabel(shown.toInt()),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Slider(
                            value = shown.toFloat(),
                            onValueChange = { raw -> drag = drag + (index to snapEqLevel(raw, min, max)) },
                            onValueChangeFinished = {
                                val value = drag[index] ?: level
                                drag = drag - index
                                controller.setEqualizerBand(index, value.toInt())
                            },
                            valueRange = min.toFloat()..max.toFloat(),
                            steps = eqSliderSteps(min, max),
                        )
                    }
                }

                OutlinedButton(
                    onClick = {
                        drag = emptyMap()
                        controller.resetEqualizer()
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Reset to flat")
                }
            }
        }
    }
}

/** The equaliser part of Settings (Playback tools section): the same controls as the Now Playing sheet. */
@Composable
fun EqualizerSection(controller: PlayerController) {
    EqualizerControls(controller)
}

/**
 * The equaliser bottom sheet, opened from the glass equaliser button in Now
 * Playing. Plain Material controls; the glass stays on the Now Playing
 * buttons. Shows the same [EqualizerControls] as Settings.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EqualizerSheet(controller: PlayerController, onDismiss: () -> Unit) {
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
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
                    text = "Equaliser",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            EqualizerControls(controller)
        }
    }
}
