package app.nacre.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.nacre.player.data.Track
import app.nacre.player.library.formatTime
import app.nacre.player.player.PlayerController
import app.nacre.player.player.QueueState
import app.nacre.player.ui.icons.Lucide as Icons

/**
 * The queue as a frosted sheet, opened from the glass queue button in Now
 * Playing and the Lyrics dock.
 *
 * The sheet shows the song count and which song is playing, the queue in play
 * order, and a clear button. Tap a song to jump to it (the sheet then closes),
 * or remove it with the close button on the row. The track that is playing is
 * marked with the animated equaliser in the primary color.
 *
 * With the Queue history switch on, the songs played before the current one
 * show above the queue under a "Played" heading. Tap one to play it again (the
 * sheet then closes), or clear the history from the heading.
 */
@Composable
fun QueueSheet(controller: PlayerController, onDismiss: () -> Unit) {
    val queue = controller.queue
    val history = controller.history
    val showHistory = controller.historyEnabled && history.isNotEmpty()

    GlassSheet(onDismissRequest = onDismiss) {
        val scheme = MaterialTheme.colorScheme
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "UP NEXT",
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.primary,
                        maxLines = 1,
                    )
                    Text(
                        text = "Queue",
                        style = MaterialTheme.typography.headlineSmall,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = queueSummary(queue),
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (queue.items.isNotEmpty()) {
                    IconButton(
                        onClick = {
                            controller.clear()
                            onDismiss()
                        },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteSweep,
                            contentDescription = "Clear queue",
                            tint = scheme.onSurfaceVariant,
                            modifier = Modifier.size(NacreIconSize.large),
                        )
                    }
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(top = 10.dp, bottom = 4.dp),
                color = scheme.outlineVariant.copy(alpha = 0.4f),
            )

            if (queue.items.isEmpty()) {
                EmptyQueue(modifier = Modifier.fillMaxWidth())
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 460.dp),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    if (showHistory) {
                        item(key = "history-header") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 8.dp, end = 0.dp, top = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "PLAYED",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = scheme.primary,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = { controller.clearHistory() }) {
                                    Text("Clear history", maxLines = 1)
                                }
                            }
                        }
                        itemsIndexed(
                            items = history,
                            key = { index, item -> "history-$index-${item.id}" },
                        ) { _, item ->
                            HistoryRow(
                                item = item,
                                onClick = {
                                    controller.playFromHistory(item)
                                    onDismiss()
                                },
                            )
                        }
                        item(key = "queue-header") {
                            Text(
                                text = "COMING UP",
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.primary,
                                modifier = Modifier.padding(start = 8.dp, top = 14.dp, bottom = 4.dp),
                            )
                        }
                    }
                    itemsIndexed(
                        items = queue.items,
                        key = { index, item -> "$index-${item.id}" },
                    ) { index, item ->
                        QueueRow(
                            item = item,
                            current = index == queue.currentIndex,
                            onClick = {
                                controller.playAt(index)
                                onDismiss()
                            },
                            onRemove = { controller.removeAt(index) },
                        )
                    }
                }
            }
        }
    }
}

/** "Nothing queued", or "12 songs · Playing 4 of 12". */
private fun queueSummary(queue: QueueState): String {
    if (queue.items.isEmpty()) return "Nothing queued"
    val count = if (queue.items.size == 1) "1 song" else "${queue.items.size} songs"
    val playing = (queue.currentIndex + 1).coerceIn(1, queue.items.size)
    return "$count · Playing $playing of ${queue.items.size}"
}

/** One song in the queue sheet: tap to jump to it, or remove it with the close button. */
@Composable
private fun QueueRow(item: Track, current: Boolean, onClick: () -> Unit, onRemove: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (current) scheme.secondaryContainer.copy(alpha = 0.55f) else androidx.compose.ui.graphics.Color.Transparent)
            .clickable(onClick = onClick)
            .padding(start = 8.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AlbumArt(track = item, modifier = Modifier.size(48.dp), corner = 11.dp)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium,
                color = if (current) scheme.primary else scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = item.artist,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        if (current) {
            NowPlayingBars(tint = scheme.primary)
        } else {
            Text(
                text = formatTime(item.durationMs),
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                color = scheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        IconButton(
            onClick = onRemove,
            modifier = Modifier.size(44.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Remove ${item.title} from queue",
                tint = scheme.onSurfaceVariant,
                modifier = Modifier.size(NacreIconSize.medium),
            )
        }
    }
}

/** One song in the played history above the queue: tap it to play it again. */
@Composable
private fun HistoryRow(item: Track, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(start = 8.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AlbumArt(track = item, modifier = Modifier.size(40.dp), corner = 10.dp)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = item.artist,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant.copy(alpha = 0.8f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = Icons.Rounded.History,
            contentDescription = "Play ${item.title} again",
            tint = scheme.onSurfaceVariant,
            modifier = Modifier.size(NacreIconSize.medium),
        )
    }
}

@Composable
private fun EmptyQueue(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(horizontal = 16.dp, vertical = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        NacreEmptyMark(Icons.AutoMirrored.Rounded.QueueMusic)
        Spacer(Modifier.height(14.dp))
        Text(
            text = "Nothing queued",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Pick a song in your library to start playing. Songs you play next or add to the queue wait here.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
