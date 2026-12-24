package dev.moh23rd.glassplayer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.moh23rd.glassplayer.bookmarks.BookmarkStore
import dev.moh23rd.glassplayer.settings.AppSettings
import dev.moh23rd.glassplayer.stats.HomeCard
import dev.moh23rd.glassplayer.stats.StatsStore
import dev.moh23rd.glassplayer.stats.playsLabel

/**
 * The Settings cards for listening stats, bookmarks and the Home cards. Each
 * is plain Material inside its own card:
 * - [HomeCardsSection]: one switch per Home card, in Settings → Appearance →
 *   Home.
 * - [ListeningStatsSection]: the Record listening stats switch, the saved
 *   count and Clear listening stats, in Settings → Library → Listening stats.
 * - [BookmarksSection]: the saved bookmark count and Delete all bookmarks, in
 *   Settings → Library → Audio bookmarks.
 */
@Composable
fun HomeCardsSection() {
    val context = LocalContext.current
    val cards = AppSettings.homeCardsState
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        HomeCard.entries.forEach { card ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = card.label,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = card.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = cards.shows(card),
                    onCheckedChange = { AppSettings.setHomeCardVisible(context, card, it) },
                )
            }
        }
    }
}

/** The Listening stats card in Settings → Library. */
@Composable
fun ListeningStatsSection() {
    val context = LocalContext.current
    val enabled = AppSettings.listeningStatsEnabledState
    val stats = StatsStore.stats
    val plays = stats.tracks.values.sumOf { it.plays }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "Record listening stats",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Keep local play, skip and completion counts for your stats and recaps. " +
                        "Nothing leaves your phone.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = enabled,
                onCheckedChange = { StatsStore.setEnabled(context, it) },
            )
        }
        Text(
            text = if (stats.isEmpty) {
                "No listens recorded yet."
            } else {
                "${playsLabel(plays)} recorded across ${stats.tracks.size} songs."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedButton(
            onClick = { StatsStore.clear(context) },
            enabled = !stats.isEmpty,
        ) {
            Text("Clear listening stats")
        }
    }
}

/** The Audio bookmarks card in Settings → Library. */
@Composable
fun BookmarksSection() {
    val context = LocalContext.current
    val count = BookmarkStore.bookmarks.size
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = when (count) {
                0 -> "No bookmarks yet. Tap the bookmark button in Now Playing to save a spot in a song."
                1 -> "1 bookmark saved. Jump to, rename or delete it on its song's bookmark sheet, " +
                    "or on the Listening stats screen."
                else -> "$count bookmarks saved. Jump to, rename or delete them on each song's bookmark " +
                    "sheet, or on the Listening stats screen."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedButton(
            onClick = { BookmarkStore.clear(context) },
            enabled = count > 0,
        ) {
            Text("Delete all bookmarks")
        }
    }
}
