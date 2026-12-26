package app.nacre.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.nacre.player.data.Track
import app.nacre.player.library.LibrarySection
import app.nacre.player.library.SortOrder
import app.nacre.player.library.groupAlbums
import app.nacre.player.library.songCountLabel
import app.nacre.player.library.sortTracks
import app.nacre.player.mixes.CollageSettings
import app.nacre.player.mixes.dailyMix
import app.nacre.player.mixes.yourMix
import app.nacre.player.player.PlayerController
import app.nacre.player.settings.AppSettings
import app.nacre.player.settings.LikedStore
import app.nacre.player.stats.HomeCard
import app.nacre.player.stats.PeriodStats
import app.nacre.player.stats.RecapPeriod
import app.nacre.player.stats.StatsStore
import app.nacre.player.stats.formatListeningMinutes
import app.nacre.player.stats.periodStats
import app.nacre.player.stats.playsLabel
import app.nacre.player.stats.recentlyPlayed
import app.nacre.player.stats.smartMix
import app.nacre.player.ui.icons.GenIcons as Icons
import dev.supergooey.materialglass.glass.GlassScope
import java.time.LocalDate
import java.time.YearMonth

/**
 * The Home tab: a calm editorial feed. A floating top bar ([PageTopBar]) with
 * the page title and the profile avatar sits over the page, which scrolls
 * behind it, then
 *  - "Made for you": Smart Mix, Daily Mix and Your Mix as collage cards,
 *  - a listening summary for this month that opens Listening stats,
 *  - rows of artwork tiles: Recently played, Recently added (with a link to
 *    Library -> Songs) and Albums (with a link to Library -> Albums).
 *
 * Every shelf is a row of square rounded artwork cards with a title and one
 * grey line below, like a music service's home feed, but flat and tonal with
 * no gradients: Material Glass stays on the fixed controls and the floating
 * bar. Each Home card can be turned off in Settings -> Appearance -> Home.
 * Loading, permission and empty states share the same top bar.
 */
@Composable
fun GlassScope.HomeTab(
    controller: PlayerController,
    tracks: List<Track>,
    loading: Boolean,
    hasPermission: Boolean,
    denied: Boolean,
    onOpenNowPlaying: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSection: (LibrarySection) -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenStats: () -> Unit,
    onOpenDailyMix: () -> Unit,
    onOpenYourMix: () -> Unit,
    onRequestPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        when {
            loading -> NacreLoading(
                message = "Reading your library…",
                modifier = Modifier.align(Alignment.Center),
            )

            !hasPermission -> LibraryAccessState(
                denied = denied,
                onRequestPermission = onRequestPermission,
                onOpenAppSettings = onOpenAppSettings,
                modifier = Modifier.align(Alignment.Center),
            )

            tracks.isEmpty() -> NoTracksState(Modifier.align(Alignment.Center))

            else -> HomeFeed(
                controller = controller,
                tracks = tracks,
                onOpenNowPlaying = onOpenNowPlaying,
                onOpenSection = onOpenSection,
                onOpenAlbum = onOpenAlbum,
                onOpenStats = onOpenStats,
                onOpenDailyMix = onOpenDailyMix,
                onOpenYourMix = onOpenYourMix,
            )
        }
        PageTopBar(
            title = "Home",
            modifier = Modifier.align(Alignment.TopCenter),
            onOpenSettings = onOpenSettings,
        )
    }
}

@Composable
private fun HomeFeed(
    controller: PlayerController,
    tracks: List<Track>,
    onOpenNowPlaying: () -> Unit,
    onOpenSection: (LibrarySection) -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenStats: () -> Unit,
    onOpenDailyMix: () -> Unit,
    onOpenYourMix: () -> Unit,
) {
    val cards = AppSettings.homeCardsState
    val parsing = AppSettings.artistParsingState
    val stats = StatsStore.stats
    val likedIds = LikedStore.ids
    val recentAdded = remember(tracks) { sortTracks(tracks, SortOrder.Recent) }
    val albums = remember(tracks, parsing) { groupAlbums(tracks, parsing) }
    val playedRecently = remember(stats, tracks) { recentlyPlayed(stats, tracks, limit = 12) }
    val nowSec = remember(stats) { System.currentTimeMillis() / 1000L }
    val mix = remember(stats, tracks, likedIds, nowSec) { smartMix(tracks, stats, likedIds, nowSec) }
    val exclusions = AppSettings.mixExclusionsState
    val collageSettings = AppSettings.collageSettingsState
    val today = LocalDate.now()
    val dayMix = remember(stats, tracks, likedIds, exclusions, today, nowSec) {
        dailyMix(tracks, stats, likedIds, exclusions, today, nowSec)
    }
    val collageMix = remember(stats, tracks, likedIds, exclusions, nowSec) {
        yourMix(tracks, stats, likedIds, exclusions, nowSec)
    }
    val month = remember(stats) {
        val ym = YearMonth.now()
        RecapPeriod.ofMonth(ym.year, ym.monthValue)
    }
    val monthStats = remember(stats, tracks, month) {
        periodStats(stats, tracks, month.fromSec(), month.toSec(), limit = 1)
    }
    val showSmartMix = cards.shows(HomeCard.SmartMix) && mix.isNotEmpty()
    val showDailyMix = cards.shows(HomeCard.DailyMix) && dayMix.isNotEmpty()
    val showYourMix = cards.shows(HomeCard.YourMix) && collageMix.isNotEmpty()
    val showMixShelf = showSmartMix || showDailyMix || showYourMix

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        // Start below the overlay top bar and end clear of the floating navigation bar.
        contentPadding = PaddingValues(
            top = LocalShellTopInset.current + 8.dp,
            bottom = LocalShellBottomInset.current + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(26.dp),
    ) {
        if (showMixShelf) {
            item(key = "mixes") {
                HomeShelf(title = "Made for you") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = NacreSpace.gutter),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        if (showSmartMix) {
                            item(key = "smart") {
                                MixCard(
                                    title = "Smart Mix",
                                    subtitle = "Top plays and likes",
                                    tracks = mix,
                                    collage = collageSettings,
                                    onClick = {
                                        controller.playAll(mix)
                                        onOpenNowPlaying()
                                    },
                                )
                            }
                        }
                        if (showDailyMix) {
                            item(key = "daily") {
                                MixCard(
                                    title = "Daily Mix",
                                    subtitle = "Refreshed each day",
                                    tracks = dayMix,
                                    collage = collageSettings,
                                    onClick = onOpenDailyMix,
                                )
                            }
                        }
                        if (showYourMix) {
                            item(key = "yours") {
                                MixCard(
                                    title = "Your Mix",
                                    subtitle = "Your listening collage",
                                    tracks = collageMix,
                                    collage = collageSettings,
                                    onClick = onOpenYourMix,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (cards.shows(HomeCard.ListeningStats)) {
            item(key = "listening-stats") {
                ListeningCard(
                    monthLabel = month.label(),
                    monthStats = monthStats,
                    onClick = onOpenStats,
                    modifier = Modifier
                        .animateItem()
                        .padding(horizontal = NacreSpace.gutter),
                )
            }
        }

        if (cards.shows(HomeCard.RecentlyPlayed) && playedRecently.isNotEmpty()) {
            item(key = "recently-played") {
                HomeShelf(title = "Recently played", modifier = Modifier.animateItem()) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = NacreSpace.gutter),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(playedRecently, key = { "recent-${it.id}" }) { track ->
                            TrackTile(
                                track = track,
                                size = 148.dp,
                                onClick = {
                                    controller.playTrack(track, playedRecently)
                                    onOpenNowPlaying()
                                },
                            )
                        }
                    }
                }
            }
        }

        if (cards.shows(HomeCard.RecentlyAdded)) {
            item(key = "recently-added") {
                HomeShelf(
                    title = "Recently added",
                    onSeeAll = { onOpenSection(LibrarySection.Songs) },
                    modifier = Modifier.animateItem(),
                ) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = NacreSpace.gutter),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(recentAdded.take(12), key = { "added-${it.id}" }) { track ->
                            TrackTile(
                                track = track,
                                size = 148.dp,
                                onClick = {
                                    controller.playTrack(track, recentAdded)
                                    onOpenNowPlaying()
                                },
                            )
                        }
                    }
                }
            }
        }

        if (albums.isNotEmpty()) {
            item(key = "albums") {
                HomeShelf(
                    title = "Albums",
                    onSeeAll = { onOpenSection(LibrarySection.Albums) },
                    modifier = Modifier.animateItem(),
                ) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = NacreSpace.gutter),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(albums.take(12), key = { "album-${it.key}" }) { album ->
                            TrackTile(
                                track = album.cover,
                                size = 148.dp,
                                titleOverride = album.title,
                                subtitleOverride = album.artist,
                                onClick = { onOpenAlbum(album.key) },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** A bold shelf title with an optional chevron that opens the full list, and the shelf's row below. */
@Composable
private fun HomeShelf(
    title: String,
    onSeeAll: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = NacreSpace.gutter, end = if (onSeeAll != null) 8.dp else NacreSpace.gutter),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (onSeeAll != null) {
                IconButton(onClick = onSeeAll, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ChevronRight,
                        contentDescription = "See all $title",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(NacreIconSize.medium),
                    )
                }
            }
        }
        content()
    }
}

/** One mix in "Made for you": a tonal sleeve holding the 2 × 2 collage, with title and one grey line below. */
@Composable
private fun MixCard(
    title: String,
    subtitle: String,
    tracks: List<Track>,
    collage: CollageSettings,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(NacreRadius.lg)
    Column(
        modifier = modifier
            .width(160.dp)
            .clip(RoundedCornerShape(NacreRadius.md))
            .clickable(onClick = onClick)
            .padding(bottom = 4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(160.dp)
                .clip(shape)
                .background(scheme.surfaceContainerLow.copy(alpha = 0.82f)),
            contentAlignment = Alignment.Center,
        ) {
            CollageMiniGrid(
                tracks = tracks.take(4),
                settings = collage,
                size = 138.dp,
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = scheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The compact "this month" listening summary; tapping opens Listening stats. */
@Composable
private fun ListeningCard(
    monthLabel: String,
    monthStats: PeriodStats,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    NacrePanel(
        modifier = modifier
            .clip(RoundedCornerShape(NacreRadius.lg))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(start = 18.dp, end = 14.dp, top = 16.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "$monthLabel · LISTENING".uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (monthStats.isEmpty) {
                    Text(
                        text = "Your month starts with the next song you play.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    Text(
                        text = formatListeningMinutes(monthStats.minutes),
                        style = MaterialTheme.typography.headlineMedium,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "listened · ${playsLabel(monthStats.plays)} · ${songCountLabel(monthStats.uniqueSongs)} played",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ChevronRight,
                contentDescription = null,
                tint = scheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.size(NacreIconSize.medium),
            )
        }
    }
}

/** A square rounded artwork tile with a title and one grey line below: used by the Home shelves. */
@Composable
private fun TrackTile(
    track: Track,
    size: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    titleOverride: String? = null,
    subtitleOverride: String? = null,
) {
    Column(
        modifier = modifier
            .width(size)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(bottom = 4.dp),
    ) {
        AlbumArt(track = track, modifier = Modifier.size(size), corner = 16.dp)
        Spacer(Modifier.height(8.dp))
        Text(
            text = titleOverride ?: track.title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = subtitleOverride ?: track.artist,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
