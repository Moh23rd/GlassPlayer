package dev.moh23rd.glassplayer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.moh23rd.glassplayer.player.PlayerController
import dev.moh23rd.glassplayer.playback.PreviousButtonMode
import dev.moh23rd.glassplayer.playback.previousButtonLabel
import dev.moh23rd.glassplayer.settings.AppSettings

/**
 * The playback tools part of Settings: skip silence, the Previous button
 * choice, auto-play on skip and the queue history switch. Plain Material
 * controls inside the Settings card; no glass.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlaybackToolsSection(controller: PlayerController) {
    val context = LocalContext.current
    var skipSilence by remember { mutableStateOf(AppSettings.skipSilenceEnabled(context)) }
    var previousMode by remember { mutableStateOf(AppSettings.previousButtonMode(context)) }
    var autoPlayOnSkip by remember { mutableStateOf(AppSettings.autoPlayOnSkip(context)) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Skip silence",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Jump over silent parts of a song while it plays.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = skipSilence,
                onCheckedChange = {
                    skipSilence = it
                    controller.setSkipSilence(it)
                },
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Previous button",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "Restart track: after the first few seconds, Previous restarts the current song; " +
                    "press it again to go back. Previous track: Previous always goes back a song. " +
                    "Applies to the app, the notification, the lock screen and your headphones.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PreviousButtonMode.entries.forEach { option ->
                    FilterChip(
                        selected = previousMode == option,
                        onClick = {
                            previousMode = option
                            AppSettings.setPreviousButtonMode(context, option)
                        },
                        label = { Text(previousButtonLabel(option)) },
                    )
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Auto-play on skip",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Pressing next or previous while paused starts playback, from the app, " +
                        "the notification, the lock screen or your headphones. When off, the new song " +
                        "stays paused.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = autoPlayOnSkip,
                onCheckedChange = {
                    autoPlayOnSkip = it
                    AppSettings.setAutoPlayOnSkip(context, it)
                },
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Queue history",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Show the songs you played above the current song in the Queue screen.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = controller.historyEnabled,
                onCheckedChange = { controller.updateHistoryEnabled(it) },
            )
        }
    }
}
