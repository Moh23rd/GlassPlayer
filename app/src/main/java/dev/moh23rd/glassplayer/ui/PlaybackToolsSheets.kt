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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Loop
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.moh23rd.glassplayer.library.formatTime
import dev.moh23rd.glassplayer.player.PlayerController
import dev.moh23rd.glassplayer.playback.MAX_PLAYBACK_SPEED
import dev.moh23rd.glassplayer.playback.MIN_AB_REPEAT_GAP_MS
import dev.moh23rd.glassplayer.playback.MIN_PLAYBACK_SPEED
import dev.moh23rd.glassplayer.playback.PLAYBACK_SPEED_PRESETS
import dev.moh23rd.glassplayer.playback.PLAYBACK_SPEED_STEP
import dev.moh23rd.glassplayer.playback.PlaybackToolsSession
import dev.moh23rd.glassplayer.playback.parsePlaybackSpeed
import dev.moh23rd.glassplayer.playback.playbackSpeedLabel
import dev.moh23rd.glassplayer.playback.sanitizePlaybackSpeed
import kotlin.math.roundToInt

/** The slider stops between 0.25x and 3x: one per 0.05 step. */
private val SpeedSliderSteps =
    ((MAX_PLAYBACK_SPEED - MIN_PLAYBACK_SPEED) / PLAYBACK_SPEED_STEP).roundToInt() - 1

/**
 * The playback speed bottom sheet, opened from the glass speed button in Now
 * Playing. Plain Material controls; the glass stays on the Now Playing buttons.
 *
 * Speeds run from 0.25x to 3x in 0.05 steps, with presets, a fine-tune slider
 * and a typed value. With "This song only" on, a choice applies to the
 * current song only; with it off, the choice becomes the default for every
 * song. The sheet mirrors [PlaybackToolsSession], so it shows the speed the
 * service is using and follows the song when it changes.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SpeedSheet(controller: PlayerController, onDismiss: () -> Unit) {
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
    val tools by PlaybackToolsSession.state.collectAsState()
    val current = tools.currentSpeed
    var thisSongOnly by remember { mutableStateOf(tools.speedIsSongOnly) }
    var slider by remember { mutableFloatStateOf(current) }
    var showTyped by rememberSaveable { mutableStateOf(false) }

    // Follow the service when the song changes or a speed choice comes back.
    LaunchedEffect(tools.trackId, tools.speedIsSongOnly) {
        thisSongOnly = tools.speedIsSongOnly
    }
    LaunchedEffect(current, tools.trackId) {
        slider = current
    }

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
                    imageVector = Icons.Rounded.Speed,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp),
                )
                Text(
                    text = "Playback speed",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = playbackSpeedLabel(current),
                    style = MaterialTheme.typography.displayMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = if (tools.speedIsSongOnly) {
                        "This song only. Other songs play at ${playbackSpeedLabel(tools.defaultSpeed)}."
                    } else {
                        "Default for all songs."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Text(
                text = "Presets",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PLAYBACK_SPEED_PRESETS.forEach { preset ->
                    FilterChip(
                        selected = current == preset,
                        onClick = { controller.setPlaybackSpeed(preset, thisSongOnly) },
                        label = { Text(playbackSpeedLabel(preset)) },
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Fine tune",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Slider(
                    value = slider,
                    onValueChange = { raw -> slider = sanitizePlaybackSpeed(raw) },
                    onValueChangeFinished = { controller.setPlaybackSpeed(slider, thisSongOnly) },
                    valueRange = MIN_PLAYBACK_SPEED..MAX_PLAYBACK_SPEED,
                    steps = SpeedSliderSteps,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = playbackSpeedLabel(MIN_PLAYBACK_SPEED),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = playbackSpeedLabel(MAX_PLAYBACK_SPEED),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            OutlinedButton(onClick = { showTyped = true }, modifier = Modifier.fillMaxWidth()) {
                Text("Type a speed")
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "This song only",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Apply speed changes to the current song only. Other songs keep the default.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = thisSongOnly,
                    onCheckedChange = { thisSongOnly = it },
                )
            }
        }
    }

    if (showTyped) {
        SpeedInputDialog(
            initial = current,
            onDismiss = { showTyped = false },
            onConfirm = { speed ->
                showTyped = false
                controller.setPlaybackSpeed(speed, thisSongOnly)
            },
        )
    }
}

/** A typed playback speed in 0.25x..3x. Values between steps snap to the nearest 0.05. */
@Composable
private fun SpeedInputDialog(
    initial: Float,
    onDismiss: () -> Unit,
    onConfirm: (Float) -> Unit,
) {
    var text by rememberSaveable { mutableStateOf(playbackSpeedLabel(initial).removeSuffix("x")) }
    val parsed = parsePlaybackSpeed(text)
    val invalid = text.isNotEmpty() && parsed == null
    val range = "${playbackSpeedLabel(MIN_PLAYBACK_SPEED)} to ${playbackSpeedLabel(MAX_PLAYBACK_SPEED)}"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Type a speed") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { input ->
                    text = input
                        .filter { it.isDigit() || it == '.' || it == ',' || it == 'x' || it == 'X' }
                        .take(6)
                },
                label = { Text("Speed (x)") },
                singleLine = true,
                isError = invalid,
                supportingText = {
                    Text(text = if (invalid) "Enter $range" else "$range, in steps of 0.05")
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(
                    onDone = { parsed?.let(onConfirm) },
                ),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { parsed?.let(onConfirm) },
                enabled = parsed != null,
            ) {
                Text("Set")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

/**
 * The A-B repeat bottom sheet, opened from the glass A-B button in Now
 * Playing. Plain Material controls; the glass stays on the Now Playing buttons.
 *
 * Set A at the start of the part, play on to its end and set B (at least half
 * a second after A). Playback then loops between the two marks. Clear turns
 * the loop off; a new song clears the marks too. The sheet mirrors
 * [PlaybackToolsSession] and shows the live position from [controller].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ABRepeatSheet(controller: PlayerController, onDismiss: () -> Unit) {
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
    val tools by PlaybackToolsSession.state.collectAsState()
    val ab = tools.abRepeat
    val start = ab.startMs
    val end = ab.endMs
    val positionMs = controller.positionMs
    val canSetB = start != null && positionMs - start >= MIN_AB_REPEAT_GAP_MS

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
                    imageVector = Icons.Rounded.Loop,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp),
                )
                Text(
                    text = "A-B repeat",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            when {
                ab.isLooping && start != null && end != null -> {
                    Text(
                        text = "${formatTime(start)} – ${formatTime(end)}",
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Looping this part of the song. Playback jumps back to A each time it reaches B.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ab.hasStart && start != null -> {
                    Text(
                        text = "A at ${formatTime(start)}",
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = if (canSetB) {
                            "Now play on (or seek) to the end of the part, then set B."
                        } else {
                            "Play or seek at least half a second past A to set B."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                else -> {
                    Text(
                        text = "Loop a part of this song",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Play to where the part starts and set A. Then play on to its end and set B. " +
                            "Playback loops between the two marks until you clear them or the song changes.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Text(
                text = "Now at ${formatTime(positionMs)}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FilledTonalButton(
                    onClick = { controller.setABStart() },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(if (start == null) "Set A" else "Move A here", maxLines = 1)
                }
                FilledTonalButton(
                    onClick = { controller.setABEnd() },
                    enabled = canSetB,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(if (ab.isLooping) "Move B here" else "Set B", maxLines = 1)
                }
            }
            if (start != null) {
                OutlinedButton(onClick = { controller.clearABRepeat() }, modifier = Modifier.fillMaxWidth()) {
                    Text("Clear A-B repeat")
                }
            }
        }
    }
}
