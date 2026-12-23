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
import dev.moh23rd.glassplayer.player.ShuffleScope
import dev.moh23rd.glassplayer.player.shuffleScopeLabel
import dev.moh23rd.glassplayer.settings.AppSettings

/**
 * The shuffle part of Settings: the shuffle scope, the shuffle rules and the
 * Persistent shuffle switch. Plain Material controls inside the Settings card;
 * no glass.
 *
 * The scope and rules are saved when they are changed and apply the next time
 * shuffle is turned on. Persistent shuffle goes through the player controller,
 * which saves or clears the shuffle switch and the original queue order.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShuffleSection(controller: PlayerController) {
    val context = LocalContext.current
    var scope by remember { mutableStateOf(AppSettings.shuffleScope(context)) }
    var favorLiked by remember { mutableStateOf(AppSettings.shuffleFavorLiked(context)) }
    var spreadArtists by remember { mutableStateOf(AppSettings.shuffleSpreadArtists(context)) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Shuffle scope",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "Current queue mixes the songs already queued after the current one. " +
                    "Whole library keeps the playing song and puts the whole library after it, shuffled. " +
                    "The choice applies the next time shuffle is turned on.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ShuffleScope.entries.forEach { option ->
                    FilterChip(
                        selected = scope == option,
                        onClick = {
                            scope = option
                            AppSettings.setShuffleScope(context, option)
                        },
                        label = { Text(shuffleScopeLabel(option)) },
                    )
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Favor liked songs",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Liked songs (the heart in the Library and Now Playing) come earlier and more " +
                        "often in the shuffle.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = favorLiked,
                onCheckedChange = {
                    favorLiked = it
                    AppSettings.setShuffleFavorLiked(context, it)
                },
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Spread out artists",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Avoid two songs by the same artist playing back to back in the shuffle.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = spreadArtists,
                onCheckedChange = {
                    spreadArtists = it
                    AppSettings.setShuffleSpreadArtists(context, it)
                },
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Persistent shuffle",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Keep shuffle on or off across app and service restarts. When shuffle is on, " +
                        "the original queue order is saved so turning shuffle off restores it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = controller.shufflePersistent,
                onCheckedChange = { controller.updateShufflePersistent(it) },
            )
        }
    }
}
