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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.phonokeep.player.library.albumKey
import app.phonokeep.player.library.albumTitle
import app.phonokeep.player.playlist.PlaylistStore
import app.phonokeep.player.stats.UNKNOWN_ARTIST
import app.phonokeep.player.stats.UNKNOWN_GENRE
import app.phonokeep.player.stats.daysLabel
import app.phonokeep.player.stats.formatListenTime
import app.phonokeep.player.stats.playsLabel
import app.phonokeep.player.stats.reportYears
import app.phonokeep.player.stats.songsLabel
import app.phonokeep.player.stats.yearPlaylistTracks
import app.phonokeep.player.stats.yearReport
import app.phonokeep.player.ui.theme.CodaTheme
import app.phonokeep.player.ui.theme.CodaType
import app.phonokeep.player.ui.theme.sized
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** "Jan" for month 1..12 in the current language; the day does not matter. */
private fun monthShortLabel(year: Int, month: Int): String =
    DateTimeFormatter.ofPattern("MMM", Locale.getDefault()).format(LocalDate.of(year, month, 1))

/** "January" for month 1..12 in the current language. */
private fun monthNameLabel(year: Int, month: Int): String =
    DateTimeFormatter.ofPattern("MMMM", Locale.getDefault()).format(LocalDate.of(year, month, 1))

/**
 * Year report page: pick a year and see its listening time, active days, top
 * song, artist, album and genre, the first song heard that year, plays per
 * month, the best month and day, and a button that saves the year's songs as
 * a playlist. Everything is worked out by [yearReport] from the saved daily,
 * monthly and yearly song totals, so the whole year stays right even after
 * older listens drop out of the event list.
 */
@Composable
fun YearReportScreen(controller: CodaController) {
    val colors = CodaTheme.colors
    val context = LocalContext.current
    val hasMini = controller.player.currentTrack != null
    val stats = controller.stats
    val tracks = controller.tracks
    // The clock for the year list and the default year: one value per stats change.
    val nowSec = remember(stats) { System.currentTimeMillis() / 1000L }
    val years = remember(stats, nowSec) { reportYears(stats, nowSec) }
    var picked by rememberSaveable { mutableStateOf(years.firstOrNull() ?: 0) }
    // A year that is gone (stats cleared or restored) falls back to the newest one offered.
    val year = if (picked in years) picked else years.firstOrNull() ?: picked
    val report = remember(stats, tracks, year) { yearReport(stats, tracks, year) }
    var savedName by remember(year) { mutableStateOf<String?>(null) }

    Box(Modifier.fillMaxSize()) {
        LightArtBackdrop(null, null, Modifier.matchParentSize())
        PageScroll(bottomPad = chromeClearance(hasMini), edgeTint = Color.Transparent) {
            Row(Modifier.fillMaxWidth().padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                BackButton(onBack = { controller.backDetail() })
                CodaText("Year report", style = CodaType.DetailTitle, modifier = Modifier.weight(1f), maxLines = 1)
                Spacer(Modifier.width(12.dp))
            }

            // --- Year picker: every year with saved totals plus the current year, newest first. ---
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                years.forEach { option ->
                    RangeChip(option.toString(), selected = option == year) { picked = option }
                }
            }

            if (report.isEmpty) {
                EmptyState(CodaIcons.Stats, "Nothing played in this year yet", "Play songs and your stats build up here.")
                return@PageScroll
            }

            // --- Totals: listening time in the year, plays and songs, then active days. ---
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 5.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(colors.surface)
                    .padding(horizontal = 18.dp, vertical = 16.dp),
            ) {
                CodaText(
                    "LISTENING TIME · $year",
                    style = CodaType.Caption.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.7.sp),
                    color = colors.textSecondary,
                    maxLines = 1,
                )
                Spacer(Modifier.height(4.dp))
                CodaText(formatListenTime(report.listenedMs), style = CodaType.PageTitle.sized(34f), maxLines = 1)
                Spacer(Modifier.height(4.dp))
                CodaText(
                    "${playsLabel(report.plays)} · ${songsLabel(report.songs)}",
                    style = CodaType.Secondary,
                    color = colors.textSecondary,
                    maxLines = 1,
                )
            }
            StatCardRow(
                left = "Active days" to daysLabel(report.activeDays),
                right = "Plays" to "${report.plays}",
            )

            // --- Top of the year: the first entry of each top list. ---
            val topSong = report.topSongs.firstOrNull()
            if (topSong != null) {
                val songQueue = remember(report.topSongs) { report.topSongs.map { it.track } }
                val currentId = controller.player.currentTrack?.id
                SectionHeader(title = "Top songs")
                TrackRow(
                    track = topSong.track,
                    onClick = { controller.play(topSong.track, songQueue) },
                    showArtwork = false,
                    isActive = topSong.track.id == currentId,
                    subtitle = "${playsLabel(topSong.plays)} · ${formatListenTime(topSong.listenedMs)}",
                    onMore = { controller.sheet = CodaSheetState.TrackMenu(topSong.track) },
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
            report.topArtists.firstOrNull()?.let { artist ->
                SectionHeader(title = "Top artists")
                NamedTallyRow(
                    tally = artist,
                    detail = "${playsLabel(artist.plays)} · ${songsLabel(artist.songs)}",
                    onClick = if (artist.name != UNKNOWN_ARTIST) {
                        { controller.open(CodaDetail.Artist(artist.name)) }
                    } else {
                        null
                    },
                )
            }
            report.topGenres.firstOrNull()?.let { genre ->
                SectionHeader(title = "Top genres")
                NamedTallyRow(
                    tally = genre,
                    detail = "${playsLabel(genre.plays)} · ${formatListenTime(genre.listenedMs)}",
                    onClick = if (genre.name != UNKNOWN_GENRE) {
                        { controller.open(CodaDetail.Genre(genre.name)) }
                    } else {
                        null
                    },
                )
            }
            report.topAlbums.firstOrNull()?.let { album ->
                SectionHeader(title = "Top albums")
                val sample = remember(album.name, tracks) {
                    tracks.firstOrNull { albumTitle(it).equals(album.name, ignoreCase = true) }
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
                    ArtworkImage(art, Modifier.size(44.dp), corner = 10.dp, seed = album.name, glyph = CodaIcons.Album, glyphSize = 18.dp)
                    Column(Modifier.weight(1f)) {
                        CodaText(album.name, style = CodaType.TrackTitle, maxLines = 1)
                        CodaText("${playsLabel(album.plays)} · ${songsLabel(album.songs)}", style = CodaType.Secondary, color = colors.textSecondary, maxLines = 1)
                    }
                    if (sample != null) CodaIcon(CodaIcons.ChevronRight, colors.textTertiary, size = 18.dp)
                }
            }

            // --- First song heard in the year, with the day it was heard. ---
            report.firstSong?.let { first ->
                SectionHeader(title = "First song of the year")
                val firstDay = remember(first.atSec) {
                    Instant.ofEpochSecond(first.atSec).atZone(ZoneId.systemDefault()).toLocalDate()
                }
                TrackRow(
                    track = first.track,
                    onClick = { controller.play(first.track) },
                    showArtwork = false,
                    isActive = first.track.id == controller.player.currentTrack?.id,
                    subtitle = dayLabel(firstDay),
                    onMore = { controller.sheet = CodaSheetState.TrackMenu(first.track) },
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }

            // --- Plays by month: twelve bars, January first. ---
            SectionHeader(title = "Plays by month")
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                val maxPlays = report.months.maxOfOrNull { it.plays } ?: 0
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(112.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.surface)
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    report.months.forEach { month ->
                        val fraction = if (maxPlays <= 0) 0f else (month.plays.toFloat() / maxPlays).coerceIn(0f, 1f)
                        val color = if (month.plays <= 0) colors.separator else colors.accent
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
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    CodaText(monthShortLabel(year, 1), style = CodaType.Caption, color = colors.textSecondary, maxLines = 1)
                    CodaText(monthShortLabel(year, 7), style = CodaType.Caption, color = colors.textSecondary, maxLines = 1)
                    CodaText(monthShortLabel(year, 12), style = CodaType.Caption, color = colors.textSecondary, maxLines = 1)
                }
                val bestMonth = report.bestMonth
                val bestDay = report.bestDay
                if (bestMonth != null || bestDay != null) {
                    Spacer(Modifier.height(8.dp))
                    if (bestMonth != null) {
                        YearFactRow(
                            label = "Best month",
                            value = "${monthNameLabel(year, bestMonth.month)} · ${formatListenTime(bestMonth.listenedMs)}",
                        )
                    }
                    if (bestDay != null) {
                        YearFactRow(
                            label = "Best day",
                            value = "${dayLabel(bestDay)} · ${formatListenTime(report.bestDayMs)}",
                        )
                    }
                }
            }

            // --- Save the year's songs as a playlist named after the year. ---
            if (report.topSongs.isNotEmpty()) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PlayPill(
                        text = "Save as playlist",
                        onClick = {
                            val ids = yearPlaylistTracks(stats, tracks, year).map { it.id }
                            if (ids.isNotEmpty()) {
                                val created = PlaylistStore.create(context, year.toString(), ids)
                                savedName = created.name
                            }
                        },
                        icon = CodaIcons.Plus,
                    )
                    savedName?.let { name ->
                        CodaText(
                            "Saved as playlist · $name",
                            style = CodaType.Secondary,
                            color = colors.textSecondary,
                            maxLines = 1,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

/** One line under the month chart: a label on the left and its value on the right. */
@Composable
private fun YearFactRow(label: String, value: String) {
    val colors = CodaTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        CodaText(label, style = CodaType.Secondary, color = colors.textSecondary, maxLines = 1)
        CodaText(value, style = CodaType.Secondary.copy(fontWeight = FontWeight.Medium), color = colors.text, maxLines = 1)
    }
}
