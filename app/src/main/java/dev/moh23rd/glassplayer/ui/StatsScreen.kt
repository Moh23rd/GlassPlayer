package dev.moh23rd.glassplayer.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.moh23rd.glassplayer.bookmarks.Bookmark
import dev.moh23rd.glassplayer.bookmarks.BookmarkStore
import dev.moh23rd.glassplayer.bookmarks.sortedBookmarks
import dev.moh23rd.glassplayer.data.Track
import dev.moh23rd.glassplayer.player.PlayerController
import dev.moh23rd.glassplayer.share.ShareCardKind
import dev.moh23rd.glassplayer.stats.RecapPeriod
import dev.moh23rd.glassplayer.stats.StatsStore
import dev.moh23rd.glassplayer.stats.formatListeningMinutes
import dev.moh23rd.glassplayer.stats.periodStats
import dev.moh23rd.glassplayer.stats.playsLabel
import dev.moh23rd.glassplayer.stats.recapMonths
import dev.moh23rd.glassplayer.stats.recapYears
import dev.moh23rd.glassplayer.stats.skipsLabel
import dev.moh23rd.glassplayer.stats.songsLabel
import dev.supergooey.materialglass.components.GlassHorizontalFloatingToolbar
import dev.supergooey.materialglass.glass.GlassScope
import java.time.ZoneId

/**
 * Listening stats: the local play, skip and completion totals, the top songs,
 * artists, albums and genres, the monthly and yearly Recaps, and every audio
 * bookmark. Opened from the Listening stats card on Home.
 *
 * Glass sits on the fixed top bar ([GlassHorizontalFloatingToolbar] with the
 * back button) only; the cards and lists are plain Material on the calm
 * backdrop. Tapping a top song plays the top songs from it; tapping a recap
 * opens [RecapScreen]; tapping a bookmark plays its song from the mark, and
 * "Share listening receipt" opens [ShareCardSheet] for this month's receipt.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StatsScreen(
    controller: PlayerController,
    tracks: List<Track>,
    onBack: () -> Unit,
    onOpenRecap: (RecapPeriod) -> Unit,
    onOpenNowPlaying: () -> Unit,
) {
    val context = LocalContext.current
    val stats = StatsStore.stats
    val bookmarks = BookmarkStore.bookmarks
    val byId = remember(tracks) { tracks.associateBy { it.id } }
    val zone = remember { ZoneId.systemDefault() }
    val months = remember(stats, zone) { recapMonths(stats, zone) }
    val years = remember(stats, zone) { recapYears(stats, zone) }
    val allTime = remember(stats, tracks) { periodStats(stats, tracks, 0L, Long.MAX_VALUE, limit = 10) }
    var editing by remember { mutableStateOf<Bookmark?>(null) }
    var deleting by remember { mutableStateOf<Bookmark?>(null) }
    var showReceipt by remember { mutableStateOf(false) }

    GlassScope(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize()) {
            CalmBackdrop(Modifier.matchParentSize())

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .windowInsetsPadding(WindowInsets.navigationBars),
            ) {
                // Room for the floating toolbar above.
                Spacer(Modifier.height(96.dp))

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 40.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    // --- Overview ------------------------------------------------------
                    item(key = "overview") {
                        ContentCard(title = "Overview") {
                            if (allTime.isEmpty) {
                                Text(
                                    text = "No listens recorded yet. Play a song and your minutes, play counts " +
                                        "and top songs show here.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else {
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    StatTile(
                                        value = formatListeningMinutes(allTime.minutes),
                                        label = "listened",
                                        modifier = Modifier.weight(1f),
                                    )
                                    StatTile(
                                        value = playsLabel(allTime.plays),
                                        label = "played",
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    StatTile(
                                        value = allTime.completions.toString(),
                                        label = "finished",
                                        modifier = Modifier.weight(1f),
                                    )
                                    StatTile(
                                        value = skipsLabel(allTime.skips),
                                        label = "skipped",
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                Text(
                                    text = "${songsLabel(allTime.uniqueSongs)} played",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                FilledTonalButton(onClick = { showReceipt = true }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Share,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("Share listening receipt")
                                }
                            }
                        }
                    }

                    // --- Recaps --------------------------------------------------------
                    item(key = "recaps") {
                        ContentCard(title = "Recaps") {
                            if (months.isEmpty() && years.isEmpty()) {
                                Text(
                                    text = "Monthly and yearly recaps are ready after you listen. " +
                                        "Play a song to start your first recap.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else {
                                Text(
                                    text = "Monthly",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    months.forEach { period ->
                                        FilledTonalButton(
                                            onClick = { onOpenRecap(period) },
                                            shape = RoundedCornerShape(50),
                                            contentPadding = PaddingValues(horizontal = 18.dp),
                                        ) {
                                            Text(period.label())
                                        }
                                    }
                                }
                                if (years.isNotEmpty()) {
                                    Text(
                                        text = "Yearly",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        years.forEach { period ->
                                            FilledTonalButton(
                                                onClick = { onOpenRecap(period) },
                                                shape = RoundedCornerShape(50),
                                                contentPadding = PaddingValues(horizontal = 18.dp),
                                            ) {
                                                Text(period.label())
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // --- Top lists -----------------------------------------------------
                    val top = allTime.topSongs
                    if (top.isNotEmpty()) {
                        item(key = "top-songs") {
                            ContentCard(title = "Top songs") {
                                val queue = top.map { it.track }
                                top.take(5).forEachIndexed { index, count ->
                                    RankedTrackRow(
                                        rank = index + 1,
                                        track = count.track,
                                        detail = "${playsLabel(count.plays)} · ${formatListeningMinutes(count.listenedMs / 60_000L)}",
                                        onClick = {
                                            controller.playTrack(count.track, queue)
                                            onOpenNowPlaying()
                                        },
                                    )
                                }
                            }
                        }
                    }
                    if (allTime.topArtists.isNotEmpty()) {
                        item(key = "top-artists") {
                            ContentCard(title = "Top artists") {
                                allTime.topArtists.forEachIndexed { index, item ->
                                    NameRow(
                                        rank = index + 1,
                                        name = item.name,
                                        detail = "${playsLabel(item.plays)} · ${formatListeningMinutes(item.listenedMs / 60_000L)}",
                                    )
                                }
                            }
                        }
                    }
                    if (allTime.topAlbums.isNotEmpty()) {
                        item(key = "top-albums") {
                            ContentCard(title = "Top albums") {
                                allTime.topAlbums.forEachIndexed { index, item ->
                                    NameRow(
                                        rank = index + 1,
                                        name = item.name,
                                        detail = "${playsLabel(item.plays)} · ${formatListeningMinutes(item.listenedMs / 60_000L)}",
                                    )
                                }
                            }
                        }
                    }
                    if (allTime.topGenres.isNotEmpty()) {
                        item(key = "top-genres") {
                            ContentCard(title = "Top genres") {
                                allTime.topGenres.forEachIndexed { index, item ->
                                    NameRow(
                                        rank = index + 1,
                                        name = item.name,
                                        detail = "${playsLabel(item.plays)} · ${formatListeningMinutes(item.listenedMs / 60_000L)}",
                                    )
                                }
                            }
                        }
                    }

                    // --- Bookmarks -----------------------------------------------------
                    item(key = "bookmarks") {
                        ContentCard(title = "Bookmarks") {
                            if (bookmarks.isEmpty()) {
                                Text(
                                    text = "No bookmarks yet. Tap the bookmark button in Now Playing to save " +
                                        "a spot in a song.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else {
                                sortedBookmarks(bookmarks).forEach { bookmark ->
                                    val track = byId[bookmark.trackId]
                                    if (track != null) {
                                        BookmarkRow(
                                            bookmark = bookmark,
                                            track = track,
                                            onJump = {
                                                controller.resumeTrack(track, tracks, bookmark.positionMs)
                                                onOpenNowPlaying()
                                            },
                                            onRename = { editing = bookmark },
                                            onDelete = { deleting = bookmark },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // The top bar: back FAB and the title.
            GlassHorizontalFloatingToolbar(
                showFab = true,
                onFabClick = onBack,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(top = 8.dp),
                fabIcon = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        modifier = Modifier.fillMaxSize(),
                    )
                },
            ) {
                Text(
                    text = "Listening stats",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp),
                )
            }
        }
    }

    editing?.let { bookmark ->
        RenameBookmarkDialog(
            bookmark = bookmark,
            onDismiss = { editing = null },
            onRename = { label ->
                BookmarkStore.rename(context, bookmark.id, label)
                editing = null
            },
        )
    }
    deleting?.let { bookmark ->
        DeleteBookmarkDialog(
            bookmark = bookmark,
            onDismiss = { deleting = null },
            onDelete = {
                BookmarkStore.delete(context, bookmark.id)
                deleting = null
            },
        )
    }
    if (showReceipt) {
        ShareCardSheet(
            tracks = tracks,
            initialKind = ShareCardKind.Receipt,
            track = null,
            onDismiss = { showReceipt = false },
        )
    }
}

/** A big number with a small caption, used on Home, the stats screen and the recaps. */
@Composable
fun StatTile(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    contentColor: Color? = null,
    labelColor: Color? = null,
) {
    val valueColor = contentColor ?: MaterialTheme.colorScheme.onSurface
    val captionColor = labelColor ?: MaterialTheme.colorScheme.onSurfaceVariant
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = captionColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** A song row with its rank, plays and listened time. Tapping it plays the list from there. */
@Composable
fun RankedTrackRow(
    rank: Int,
    track: Track,
    detail: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = rank.toString(),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.width(28.dp),
        )
        AlbumArt(track = track, modifier = Modifier.size(48.dp), corner = 12.dp)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = track.artist.ifBlank { "Unknown artist" },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = detail,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
        )
    }
}

/** A ranked artist, album or genre row with its plays and listened time. */
@Composable
fun NameRow(
    rank: Int,
    name: String,
    detail: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = rank.toString(),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.width(28.dp),
        )
        Text(
            text = name,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = detail,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
