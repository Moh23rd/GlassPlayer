package dev.moh23rd.glassplayer.ui

import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.moh23rd.glassplayer.player.PlayerController
import dev.moh23rd.glassplayer.sleep.SLEEP_ADD_MINUTES
import dev.moh23rd.glassplayer.sleep.SLEEP_FADE_DURATION_MS
import dev.moh23rd.glassplayer.sleep.SLEEP_MAX_MINUTES
import dev.moh23rd.glassplayer.sleep.SLEEP_PRESET_MINUTES
import dev.moh23rd.glassplayer.sleep.SleepTimerSession
import dev.moh23rd.glassplayer.sleep.SleepTimerState
import dev.moh23rd.glassplayer.sleep.formatSleepRemaining
import dev.moh23rd.glassplayer.sleep.sleepCountdownRemainingMs
import kotlinx.coroutines.delay

/**
 * The sleep timer bottom sheet, opened from the glass bedtime button in Now
 * Playing. All controls are plain Material; the glass stays on the Now
 * Playing button and top bar.
 *
 * The sheet mirrors [SleepTimerSession], which the service updates, so it
 * always shows the timer that is really running. Closing the sheet leaves the
 * timer in PlaybackService.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SleepTimerSheet(controller: PlayerController, onDismiss: () -> Unit) {
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
    val snapshot by SleepTimerSession.state.collectAsState()
    var showCustomTime by rememberSaveable { mutableStateOf(false) }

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
                    imageVector = Icons.Rounded.Bedtime,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp),
                )
                Text(
                    text = "Sleep timer",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            when (val timer = snapshot.timer) {
                SleepTimerState.Off -> OffContent(
                    fadeOut = snapshot.fadeOut,
                    onPreset = { minutes -> controller.startSleepTimer(minutes) },
                    onCustom = { showCustomTime = true },
                    onEndOfTrack = { controller.stopAtEndOfTrack() },
                    onFadeOutChange = { controller.setSleepFadeOut(it) },
                )
                is SleepTimerState.Countdown -> CountdownContent(
                    timer = timer,
                    fadeOut = snapshot.fadeOut,
                    onPause = { controller.pauseSleepTimer() },
                    onResume = { controller.resumeSleepTimer() },
                    onAddFive = { controller.addFiveMinutesToSleepTimer() },
                    onCancel = { controller.cancelSleepTimer() },
                    onFadeOutChange = { controller.setSleepFadeOut(it) },
                )
                is SleepTimerState.EndOfTrack -> EndOfTrackContent(
                    title = controller.currentTrack?.title,
                    onCancel = { controller.cancelSleepTimer() },
                )
                is SleepTimerState.Fading -> FadingContent(
                    onCancel = { controller.cancelSleepTimer() },
                )
            }
        }
    }

    if (showCustomTime) {
        CustomSleepTimeDialog(
            onDismiss = { showCustomTime = false },
            onConfirm = { minutes ->
                showCustomTime = false
                controller.startSleepTimer(minutes)
            },
        )
    }
}

@Composable
private fun OffContent(
    fadeOut: Boolean,
    onPreset: (Int) -> Unit,
    onCustom: () -> Unit,
    onEndOfTrack: () -> Unit,
    onFadeOutChange: (Boolean) -> Unit,
) {
    Text(
        text = "Stop the music after a set time.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SLEEP_PRESET_MINUTES.forEach { minutes ->
            FilledTonalButton(onClick = { onPreset(minutes) }) {
                Text("$minutes min")
            }
        }
        OutlinedButton(onClick = onCustom) {
            Text("Custom time")
        }
    }
    OutlinedButton(onClick = onEndOfTrack, modifier = Modifier.fillMaxWidth()) {
        Icon(
            imageVector = Icons.Rounded.MusicNote,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text("Stop at end of this song")
    }
    FadeOutRow(fadeOut = fadeOut, onCheckedChange = onFadeOutChange)
}

@Composable
private fun CountdownContent(
    timer: SleepTimerState.Countdown,
    fadeOut: Boolean,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onAddFive: () -> Unit,
    onCancel: () -> Unit,
    onFadeOutChange: (Boolean) -> Unit,
) {
    val running = timer is SleepTimerState.Running
    val now = rememberElapsedNow(active = running)
    val remainingMs = sleepCountdownRemainingMs(timer, now) ?: 0L
    val totalMs = timer.totalMs.coerceAtLeast(1L)
    val fraction = (remainingMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)

    Text(
        text = formatSleepRemaining(remainingMs),
        style = MaterialTheme.typography.displayMedium,
        color = MaterialTheme.colorScheme.onSurface,
    )
    LinearProgressIndicator(
        progress = { fraction },
        modifier = Modifier.fillMaxWidth(),
    )
    Text(
        text = if (running) {
            "Music pauses when the timer ends."
        } else {
            "Timer paused. Music keeps playing."
        },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        FilledTonalButton(
            onClick = if (running) onPause else onResume,
            modifier = Modifier.weight(1f),
        ) {
            Text(if (running) "Pause timer" else "Resume timer", maxLines = 1)
        }
        FilledTonalButton(
            onClick = onAddFive,
            modifier = Modifier.weight(1f),
        ) {
            Text("+$SLEEP_ADD_MINUTES min", maxLines = 1)
        }
    }
    OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) {
        Text("Cancel timer")
    }
    FadeOutRow(fadeOut = fadeOut, onCheckedChange = onFadeOutChange)
}

@Composable
private fun EndOfTrackContent(title: String?, onCancel: () -> Unit) {
    Text(
        text = "Stopping at the end of this song.",
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
    )
    if (!title.isNullOrBlank()) {
        Text(
            text = "\u201C$title\u201D",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
    OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) {
        Text("Cancel timer")
    }
}

@Composable
private fun FadingContent(onCancel: () -> Unit) {
    Text(
        text = "Fading out\u2026",
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
    )
    Text(
        text = "The music will pause in a moment.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) {
        Text("Cancel timer")
    }
}

@Composable
private fun FadeOutRow(fadeOut: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Fade out",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "Lower the volume over ${SLEEP_FADE_DURATION_MS / 1000} seconds when the timer ends.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = fadeOut, onCheckedChange = onCheckedChange)
    }
}

/** Re-reads elapsed real time every 200 ms while a countdown runs, for the clock text. */
@Composable
private fun rememberElapsedNow(active: Boolean): Long {
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        while (true) {
            now = SystemClock.elapsedRealtime()
            delay(200L)
        }
    }
    // While the countdown runs, read the clock directly so resuming a paused
    // timer never shows a stale remaining time for a frame.
    return if (active) maxOf(now, SystemClock.elapsedRealtime()) else now
}

@Composable
private fun CustomSleepTimeDialog(
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    var text by rememberSaveable { mutableStateOf("") }
    val minutes = text.toIntOrNull()?.takeIf { it in 1..SLEEP_MAX_MINUTES }
    val invalid = text.isNotEmpty() && minutes == null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Custom sleep timer") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { input -> text = input.filter { it.isDigit() }.take(4) },
                label = { Text("Minutes") },
                singleLine = true,
                isError = invalid,
                supportingText = {
                    Text(
                        text = if (invalid) {
                            "Enter 1 to $SLEEP_MAX_MINUTES minutes"
                        } else {
                            "1 to $SLEEP_MAX_MINUTES minutes"
                        },
                    )
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(
                    onDone = { minutes?.let(onConfirm) },
                ),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { minutes?.let(onConfirm) },
                enabled = minutes != null,
            ) {
                Text("Start")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}
