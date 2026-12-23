package dev.moh23rd.glassplayer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import dev.moh23rd.glassplayer.library.LibraryCache
import dev.moh23rd.glassplayer.playback.LoudnessAnalysis
import dev.moh23rd.glassplayer.playback.MAX_REPLAYGAIN_PREAMP_DB
import dev.moh23rd.glassplayer.playback.MIN_REPLAYGAIN_PREAMP_DB
import dev.moh23rd.glassplayer.playback.REPLAYGAIN_PREAMP_STEP_DB
import dev.moh23rd.glassplayer.playback.ReplayGainMode
import dev.moh23rd.glassplayer.playback.needsLoudnessAnalysis
import dev.moh23rd.glassplayer.playback.preampLabel
import dev.moh23rd.glassplayer.playback.sanitizePreampDb
import dev.moh23rd.glassplayer.settings.AppSettings
import dev.moh23rd.glassplayer.settings.LoudnessStore
import kotlin.math.roundToInt

/** The slider stops between -12 and +12 dB in 0.5 dB steps. */
private val PreampSliderSteps =
    ((MAX_REPLAYGAIN_PREAMP_DB - MIN_REPLAYGAIN_PREAMP_DB) / REPLAYGAIN_PREAMP_STEP_DB).roundToInt() - 1

/**
 * The loudness part of Settings (Playback section): ReplayGain mode (Off,
 * Track, Album), the pre-amp, the clipping guard, the charging analysis
 * switch and the local EBU R128 analysis with its progress and "Analyze songs
 * now" button. Plain Material controls inside the Settings card; no glass.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LoudnessSection() {
    val context = LocalContext.current
    var mode by remember { mutableStateOf(AppSettings.replayGainMode(context)) }
    var preamp by remember { mutableStateOf(AppSettings.replayGainPreampDb(context)) }
    var preventClipping by remember { mutableStateOf(AppSettings.replayGainPreventClipping(context)) }
    var analyzeCharging by remember { mutableStateOf(AppSettings.analyzeWhileCharging(context)) }
    val analysis by LoudnessAnalysis.state.collectAsState()

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "ReplayGain",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "Sets each song's volume from its loudness, so quiet and loud songs sound even. " +
                    "Track uses each song's own value; Album uses the album value when a song has one. " +
                    "Songs without a ReplayGain tag use the local loudness analysis when one exists.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ReplayGainMode.entries.forEach { option ->
                    FilterChip(
                        selected = mode == option,
                        onClick = {
                            mode = option
                            AppSettings.setReplayGainMode(context, option)
                        },
                        label = { Text(option.label) },
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Pre-amp",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = preampLabel(preamp),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Slider(
                value = preamp.toFloat(),
                onValueChange = { raw -> preamp = sanitizePreampDb(raw.toDouble()) },
                onValueChangeFinished = { AppSettings.setReplayGainPreampDb(context, preamp) },
                valueRange = MIN_REPLAYGAIN_PREAMP_DB.toFloat()..MAX_REPLAYGAIN_PREAMP_DB.toFloat(),
                steps = PreampSliderSteps,
            )
            Text(
                text = "Added to every ReplayGain value. Raise it for quiet headphones; lower it to leave more headroom.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Prevent clipping",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Lower the gain when a song's peak would go above full scale, so boosted songs do not distort.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = preventClipping,
                onCheckedChange = {
                    preventClipping = it
                    AppSettings.setReplayGainPreventClipping(context, it)
                },
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Analyze while charging",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Measure the loudness of songs without ReplayGain tags while the phone charges. " +
                        "Results are saved with the song and measured again when the file changes.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = analyzeCharging,
                onCheckedChange = {
                    analyzeCharging = it
                    AppSettings.setAnalyzeWhileCharging(context, it)
                    LoudnessAnalysis.setChargingWatch(context, it)
                },
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Local loudness analysis",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (analysis.running) {
                val step = if (analysis.total > 0) {
                    "Analyzing ${(analysis.done + 1).coerceAtMost(analysis.total)} of ${analysis.total}"
                } else {
                    "Analyzing"
                }
                val title = analysis.currentTitle.takeIf { it.isNotBlank() }?.let { ": $it" }.orEmpty()
                Text(
                    text = "$step$title",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                )
                LinearProgressIndicator(
                    progress = { analysis.progress },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (analysis.chargingRun) {
                        Text(
                            text = "Running while charging",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                    }
                    TextButton(onClick = { LoudnessAnalysis.cancel() }) {
                        Text("Stop")
                    }
                }
            } else {
                val tracks = LibraryCache.tracks
                val pending = tracks.count { needsLoudnessAnalysis(it, LoudnessStore.get(it)) }
                Text(
                    text = when {
                        tracks.isEmpty() -> "Open the Library once so the songs are loaded."
                        pending == 0 -> "All ${tracks.size} songs in the library are analyzed."
                        else -> "$pending of ${tracks.size} songs have no analysis yet. EBU R128 loudness is " +
                            "measured on this phone; nothing leaves the device."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (tracks.isNotEmpty() && pending > 0) {
                    OutlinedButton(
                        onClick = { LoudnessAnalysis.startNow(context) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Analyze songs now")
                    }
                }
            }
        }
    }
}
