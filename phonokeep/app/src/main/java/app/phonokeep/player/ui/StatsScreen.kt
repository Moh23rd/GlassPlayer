package app.phonokeep.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.phonokeep.player.library.albumKey
import app.phonokeep.player.library.albumTitle
import app.phonokeep.player.stats.NamedTally
import app.phonokeep.player.stats.SongInsight
import app.phonokeep.player.stats.StatRange
import app.phonokeep.player.stats.UNKNOWN_ARTIST
import app.phonokeep.player.stats.UNKNOWN_GENRE
import app.phonokeep.player.stats.dailyMinutes
import app.phonokeep.player.stats.daysLabel
import app.phonokeep.player.stats.formatListenTime
import app.phonokeep.player.stats.percentLabel
import app.phonokeep.player.stats.playsLabel
import app.phonokeep.player.stats.rangeStats
import app.phonokeep.player.stats.songsLabel
import app.phonokeep.player.ui.theme.CodaTheme
import app.phonokeep.player.ui.theme.CodaType
import app.phonokeep.player.ui.theme.sized
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * "MMM d" for the day labels under the listening chart, e.g. "Dec 24". The formatter is
 * built with the current locale on each call, so the in-app language picker takes
 * effect at once instead of keeping the language of the process start.
 */
internal fun dayLabel(day: LocalDate): String =
    DateTimeFormatter.ofPattern("MMM d", Locale.getDefault()).format(day)

private fun timesLabel(count: Int): String = if (count == 1) "1 time" else "$count times"

/**
 * Listening stats page: a range switch, the totals, a listening-by-day chart,
 * the parts of the day, top songs, artists, genres and albums, and a few
 * habits ("Most repeated", "Most finished", "Most skipped"). Everything is
 * worked out by [rangeStats] from the saved [app.phonokeep.player.stats.ListeningStats].
 */
@Composable
fun StatsScreen(controller: CodaController) {
    val colors = CodaTheme.colors
    val hasMini = controller.player.currentTrack != null
    val stats = controller.stats
    val tracks = controller.tracks
    var range by rememberSaveable { mutableStateOf(StatRange.FourWeeks) }
    // The clock for the range windows and the day chart: one value per stats change.
    val nowSec = remember(stats) { System.currentTimeMillis() / 1000L }

    Box(Modifier.fillMaxSize()) {
        LightArtBackdrop(null, null, Modifier.matchParentSize())
        PageScroll(bottomPad = chromeClearance(hasMini), edgeTint = Color.Transparent) {
            Row(Modifier.fillMaxWidth().padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                BackButton(onBack = { controller.backDetail() })
                CodaText("Listening stats", style = CodaType.DetailTitle, modifier = Modifier.weight(1f), maxLines = 1)
                Spacer(Modifier.width(12.dp))
            }

            if (stats.isEmpty) {
                EmptyState(CodaIcons.Stats, "No listening history yet", "Play songs and your stats build up here.")
                return@PageScroll
            }

            val data = remember(stats, tracks, range, nowSec) { rangeStats(stats, tracks, range, nowSec) }
            val daily = remember(stats, nowSec) { dailyMinutes(stats, nowSec, 28) }
            val summary = data.summary

            // --- Year report: a recap of any year, month by month. ---
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(colors.surface)
                    .tap { controller.open(CodaDetail.YearReport) }
                    .padding(horizontal = 18.dp, vertical = 15.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier.size(40.dp).clip(RoundedCornerShape(50)).background(colors.accentSoft),
                    contentAlignment = Alignment.Center,
                ) {
                    CodaIcon(CodaIcons.Stats, colors.accent, size = 19.dp)
                }
                Column(Modifier.weight(1f)) {
                    CodaText("Year report", style = CodaType.TrackTitle, maxLines = 1)
                    CodaText("Your year in music", style = CodaType.Secondary, color = colors.textSecondary, maxLines = 1)
                }
                CodaIcon(CodaIcons.ChevronRight, colors.textTertiary, size = 18.dp)
            }

            // --- Range switch: 4 weeks, 6 months or all time. ---
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatRange.entries.forEach { option ->
                    RangeChip(option.label, selected = option == range) { range = option }
                }
            }
            if (summary.isEmpty) {
                CodaText(
                    "Nothing played in this range yet. Try a longer range.",
                    style = CodaType.Secondary,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                )
            }

            // --- Totals: listening time, then six small cards in two columns. ---
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    // The same 5 dp outer gap as the stat cards below, so all cards space evenly.
                    .padding(horizontal = 20.dp, vertical = 5.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(colors.surface)
                    .padding(horizontal = 18.dp, vertical = 16.dp),
            ) {
                CodaText(
                    "LISTENING TIME · ${range.label.uppercase(Locale.ROOT)}",
                    style = CodaType.Caption.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.7.sp),
                    color = colors.textSecondary,
                    maxLines = 1,
                )
                Spacer(Modifier.height(4.dp))
                CodaText(formatListenTime(summary.listenedMs), style = CodaType.PageTitle.sized(34f), maxLines = 1)
                Spacer(Modifier.height(4.dp))
                CodaText(
                    "${playsLabel(summary.plays)} · ${songsLabel(summary.songs)}",
                    style = CodaType.Secondary,
                    color = colors.textSecondary,
                    maxLines = 1,
                )
            }
            StatCardRow(
                left = "Artists" to "${summary.artists}",
                right = "Active days" to "${summary.activeDays}",
            )
            StatCardRow(
                left = "Longest streak" to daysLabel(summary.longestStreak),
                right = "Current streak" to daysLabel(summary.currentStreak),
            )
            StatCardRow(
                left = "Finished to the end" to percentLabel(summary.completionRate),
                right = "Skips" to "${summary.skips}",
            )

            // --- Listening by day: the last four weeks as bars. ---
            SectionHeader(title = "Listening by day")
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                val maxMs = daily.maxOfOrNull { it.listenedMs } ?: 0L
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(112.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.surface)
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    daily.forEachIndexed { index, day ->
                        val fraction = if (maxMs <= 0L) 0f else (day.listenedMs.toFloat() / maxMs).coerceIn(0f, 1f)
                        val color = when {
                            day.listenedMs <= 0L -> colors.separator
                            index == daily.lastIndex -> colors.accent
                            else -> colors.accent.copy(alpha = 0.45f)
                        }
                        Box(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight(if (fraction > 0f) fraction.coerceAtLeast(0.07f) else 0.04f)
                                .clip(RoundedCornerShape(3.dp))
                                .background(color),
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                if (daily.isNotEmpty()) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        CodaText(dayLabel(daily.first().day), style = CodaType.Caption, color = colors.textSecondary, maxLines = 1)
                        CodaText(dayLabel(daily[daily.size / 2].day), style = CodaType.Caption, color = colors.textSecondary, maxLines = 1)
                        CodaText("Today", style = CodaType.Caption, color = colors.textSecondary, maxLines = 1)
                    }
                }
                val bestDay = summary.bestDay
                if (bestDay != null && summary.bestDayMs > 0L) {
                    Spacer(Modifier.height(6.dp))
                    CodaText(
                        "Best day: ${dayLabel(bestDay)} · ${formatListenTime(summary.bestDayMs)}",
                        style = CodaType.Secondary,
                        color = colors.textSecondary,
                        maxLines = 1,
                    )
                }
            }

            // --- When you listen: morning, afternoon, evening and night. ---
            SectionHeader(title = "When you listen")
            val dayTotalMs = data.parts.sumOf { it.listenedMs }
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                data.parts.forEach { slot ->
                    val share = slot.share(dayTotalMs)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(Modifier.width(82.dp)) {
                            CodaText(slot.part.label, style = CodaType.Secondary.copy(fontWeight = FontWeight.Medium), color = colors.text, maxLines = 1)
                            CodaText(slot.part.hours, style = CodaType.Caption, color = colors.textTertiary, maxLines = 1)
                        }
                        Box(
                            Modifier
                                .weight(1f)
                                .height(10.dp)
                                .clip(RoundedCornerShape(50))
                                .background(colors.surface),
                        ) {
                            if (share > 0f) {
                                Box(
                                    Modifier
                                        .fillMaxWidth(share.coerceAtLeast(0.05f))
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(50))
                                        .background(colors.accent),
                                )
                            }
                        }
                        CodaText(
                            formatListenTime(slot.listenedMs),
                            style = CodaType.Caption.copy(fontWeight = FontWeight.Medium),
                            color = colors.textSecondary,
                            maxLines = 1,
                            textAlign = TextAlign.End,
                            modifier = Modifier.width(74.dp),
                        )
                    }
                }
            }

            // --- Top songs: tap a row to play it with the rest of the top songs. ---
            if (data.songs.isNotEmpty()) {
                val songQueue = remember(data.songs) { data.songs.map { it.track } }
                val currentId = controller.player.currentTrack?.id
                SectionHeader(title = "Top songs")
                data.songs.forEachIndexed { index, tally ->
                    TrackRow(
                        track = tally.track,
                        onClick = { controller.play(tally.track, songQueue) },
                        index = index,
                        showArtwork = false,
                        isActive = tally.track.id == currentId,
                        subtitle = "${playsLabel(tally.plays)} · ${formatListenTime(tally.listenedMs)}",
                        onMore = { controller.sheet = CodaSheetState.TrackMenu(tally.track) },
                        modifier = Modifier.padding(horizontal = 8.dp),
                    )
                }
            }

            // --- Top artists and genres: tap to open the page. ---
            if (data.artists.isNotEmpty()) {
                SectionHeader(title = "Top artists")
                data.artists.forEach { tally ->
                    NamedTallyRow(
                        tally = tally,
                        detail = "${playsLabel(tally.plays)} · ${songsLabel(tally.songs)}",
                        onClick = if (tally.name != UNKNOWN_ARTIST) {
                            { controller.open(CodaDetail.Artist(tally.name)) }
                        } else {
                            null
                        },
                    )
                }
            }
            if (data.genres.isNotEmpty()) {
                SectionHeader(title = "Top genres")
                data.genres.forEach { tally ->
                    NamedTallyRow(
                        tally = tally,
                        detail = "${playsLabel(tally.plays)} · ${formatListenTime(tally.listenedMs)}",
                        onClick = if (tally.name != UNKNOWN_GENRE) {
                            { controller.open(CodaDetail.Genre(tally.name)) }
                        } else {
                            null
                        },
                    )
                }
            }

            // --- Top albums: cover, name and totals; tap to open the album. ---
            if (data.albums.isNotEmpty()) {
                SectionHeader(title = "Top albums")
                data.albums.forEach { tally ->
                    val sample = remember(tally.name, tracks) {
                        tracks.firstOrNull { albumTitle(it).equals(tally.name, ignoreCase = true) }
                    }
                    val art = rememberTrackArt(sample, 128)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (sample != null) Modifier.tap { controller.open(CodaDetail.Album(albumKey(sample))) } else Modifier)
                            .padding(horizontal = 20.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ArtworkImage(art, Modifier.size(44.dp), corner = 10.dp, seed = tally.name, glyph = CodaIcons.Album, glyphSize = 18.dp)
                        Column(Modifier.weight(1f)) {
                            CodaText(tally.name, style = CodaType.TrackTitle, maxLines = 1)
                            CodaText("${playsLabel(tally.plays)} · ${songsLabel(tally.songs)}", style = CodaType.Secondary, color = colors.textSecondary, maxLines = 1)
                        }
                        if (sample != null) CodaIcon(CodaIcons.ChevronRight, colors.textTertiary, size = 18.dp)
                    }
                }
            }

            // --- Habits: the songs that stand out in this range. ---
            val highlights = buildList {
                data.mostRepeated?.let { add(Triple(CodaIcons.Repeat, "Most repeated", it) to playsLabel(it.count)) }
                data.mostCompleted?.let { add(Triple(CodaIcons.Check, "Most finished", it) to "Finished ${timesLabel(it.count)}") }
                data.mostSkipped?.let { add(Triple(CodaIcons.Close, "Most skipped", it) to "Skipped ${timesLabel(it.count)}") }
            }
            if (highlights.isNotEmpty()) {
                SectionHeader(title = "Your habits")
                highlights.forEach { (item, detail) ->
                    val (icon, label, insight) = item
                    InsightRow(icon, label, insight, detail) { controller.play(insight.track) }
                }
            }

            CodaText(
                "Stats are kept on this phone. You can turn listening stats off in Settings.",
                style = CodaType.Caption,
                color = colors.textTertiary,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp),
            )
        }
    }
}

/** One range pill: filled with the text colour when picked. */
@Composable
internal fun RangeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = CodaTheme.colors
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) colors.text else colors.surface)
            .semantics { this.selected = selected }
            .tap(onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        CodaText(
            label,
            style = CodaType.Secondary.copy(fontWeight = FontWeight.SemiBold),
            color = if (selected) colors.background else colors.text,
            maxLines = 1,
        )
    }
}

/** One row of two small stat cards: a value over its label. */
@Composable
internal fun StatCardRow(left: Pair<String, String>, right: Pair<String, String>) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        StatCard(label = left.first, value = left.second, modifier = Modifier.weight(1f))
        StatCard(label = right.first, value = right.second, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    val colors = CodaTheme.colors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(colors.surface)
            .padding(horizontal = 16.dp, vertical = 13.dp),
    ) {
        CodaText(value, style = CodaType.SectionTitle.sized(24f), maxLines = 1)
        Spacer(Modifier.height(2.dp))
        CodaText(label, style = CodaType.Secondary, color = colors.textSecondary, maxLines = 1)
    }
}

/** One artist or genre row: name over a detail line, with a chevron when it opens a page. */
@Composable
internal fun NamedTallyRow(tally: NamedTally, detail: String, onClick: (() -> Unit)?) {
    val colors = CodaTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.tap(onClick) else Modifier)
            .padding(horizontal = 20.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            CodaText(tally.name, style = CodaType.TrackTitle, maxLines = 1)
            CodaText(detail, style = CodaType.Secondary, color = colors.textSecondary, maxLines = 1)
        }
        if (onClick != null) CodaIcon(CodaIcons.ChevronRight, colors.textTertiary, size = 18.dp)
    }
}

/** One habit row: icon, label over the song title, and the count at the end. Tap plays the song. */
@Composable
private fun InsightRow(icon: ImageVector, label: String, insight: SongInsight, detail: String, onClick: () -> Unit) {
    val colors = CodaTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().tap(onClick).padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier.size(40.dp).clip(RoundedCornerShape(50)).background(colors.accentSoft),
            contentAlignment = Alignment.Center,
        ) {
            CodaIcon(icon, colors.accent, size = 19.dp)
        }
        Column(Modifier.weight(1f)) {
            CodaText(label, style = CodaType.Caption, color = colors.textSecondary, maxLines = 1)
            CodaText(insight.track.title, style = CodaType.TrackTitle, maxLines = 1)
        }
        CodaText(detail, style = CodaType.Secondary, color = colors.textSecondary, maxLines = 1)
    }
}
