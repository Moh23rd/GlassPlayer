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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.moh23rd.glassplayer.data.Track
import dev.moh23rd.glassplayer.library.LibrarySection
import dev.moh23rd.glassplayer.library.SortOrder
import dev.moh23rd.glassplayer.library.formatTime
import dev.moh23rd.glassplayer.library.groupAlbums
import dev.moh23rd.glassplayer.library.songCountLabel
import dev.moh23rd.glassplayer.library.sortTracks
import dev.moh23rd.glassplayer.player.PlayerController
import dev.moh23rd.glassplayer.mixes.CollageSettings
import dev.moh23rd.glassplayer.mixes.dailyMix
import dev.moh23rd.glassplayer.mixes.yourMix
import dev.moh23rd.glassplayer.settings.AppSettings
import dev.moh23rd.glassplayer.settings.LikedStore
import dev.moh23rd.glassplayer.stats.HomeCard
import dev.moh23rd.glassplayer.stats.PeriodStats
import dev.moh23rd.glassplayer.stats.RecapPeriod
import dev.moh23rd.glassplayer.stats.ResumePoint
import dev.moh23rd.glassplayer.stats.StatsStore
import dev.moh23rd.glassplayer.stats.continueListening
import dev.moh23rd.glassplayer.stats.formatListeningMinutes
import dev.moh23rd.glassplayer.stats.periodStats
import dev.moh23rd.glassplayer.stats.playsLabel
import dev.moh23rd.glassplayer.stats.recentlyPlayed
import dev.moh23rd.glassplayer.stats.smartMix
import dev.supergooey.materialglass.glass.GlassScope
import java.time.LocalDate
import java.time.YearMonth

/**
 * The Home tab: a landing page of plain Material cards on the calm backdrop.
 * The cards, in order, are Jump back in (the song loaded in the player),
 * Continue listening (a song left part way, with Resume), Smart Mix (built
 * from top plays, likes and new songs), Daily Mix (likes and listening
 * history, refreshed each day), Your Mix (a small collage of the mix),
 * Listening stats (this month, with a link to the stats screen), Recently
 * played, Recently added, a strip of albums and the shortcuts. Each card can
 * be turned off in Settings → Appearance → Home.
 *
 * Glass stays on the fixed floating controls: the sidebar and settings
 * buttons in the header and the "Play Smart Mix / Shuffle Smart Mix" split
 * button over the list. Cards and lists are plain Material; list cards use
 * item animations when they are added or removed.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GlassScope.HomeTab(
    controller: PlayerController,
    tracks: List<Track>,
    loading: Boolean,
    hasPermission: Boolean,
    denied: Boolean,
    onOpenNowPlaying: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSidebar: (() -> Unit)?,
    onOpenSearch: () -> Unit,
    onOpenSection: (LibrarySection) -> Unit,
    onOpenLiked: () -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenStats: () -> Unit,
    onOpenDailyMix: () -> Unit,
    onOpenYourMix: () -> Unit,
    onRequestPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
) {
    val current = controller.currentTrack
    val subtitle = when {
        current != null -> if (controller.isPlaying) "Playing ${current.title}" else "Paused: ${current.title}"
        !hasPermission -> "Local music, on your phone"
        loading -> "Loading songs…"
        tracks.isEmpty() -> "No songs"
        else -> "Your music, offline"
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TabHeader(
            title = "Glass Player",
            subtitle = subtitle,
            onOpenSidebar = onOpenSidebar,
            onOpenSettings = onOpenSettings,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            when {
                loading -> CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center),
                    color = MaterialTheme.colorScheme.primary,
                )

                !hasPermission -> LibraryAccessState(
                    denied = denied,
                    onRequestPermission = onRequestPermission,
                    onOpenAppSettings = onOpenAppSettings,
                    modifier = Modifier.align(Alignment.Center),
                )

                tracks.isEmpty() -> NoTracksState(Modifier.align(Alignment.Center))

                else -> HomeContent(
                    controller = controller,
                    tracks = tracks,
                    onOpenNowPlaying = onOpenNowPlaying,
                    onOpenSearch = onOpenSearch,
                    onOpenSection = onOpenSection,
                    onOpenLiked = onOpenLiked,
                    onOpenAlbum = onOpenAlbum,
                    onOpenStats = onOpenStats,
                    onOpenDailyMix = onOpenDailyMix,
                    onOpenYourMix = onOpenYourMix,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GlassScope.HomeContent(
    controller: PlayerController,
    tracks: List<Track>,
    onOpenNowPlaying: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSection: (LibrarySection) -> Unit,
    onOpenLiked: () -> Unit,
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
    val resume = remember(stats, tracks) { continueListening(stats, tracks) }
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
    var shuffleMode by rememberSaveable { mutableStateOf(false) }
    val current = controller.currentTrack
    val showMix = cards.shows(HomeCard.SmartMix) && mix.isNotEmpty()

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 12.dp,
                end = 12.dp,
                top = 8.dp,
                bottom = if (showMix) 112.dp else 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            if (cards.shows(HomeCard.JumpBack) && current != null) {
                item(key = "jump-back") {
                    JumpBackCard(
                        controller = controller,
                        track = current,
                        onClick = onOpenNowPlaying,
                        modifier = Modifier.animateItem(),
                    )
                }
            }

            if (cards.shows(HomeCard.ContinueListening) && resume != null && resume.track.id != current?.id) {
                item(key = "continue-listening") {
                    ContinueCard(
                        point = resume,
                        onResume = {
                            controller.resumeTrack(resume.track, tracks, resume.positionMs)
                            onOpenNowPlaying()
                        },
                        modifier = Modifier.animateItem(),
                    )
                }
            }

            if (cards.shows(HomeCard.SmartMix) && mix.isNotEmpty()) {
                item(key = "smart-mix") {
                    SmartMixCard(mix = mix, modifier = Modifier.animateItem())
                }
            }

            if (cards.shows(HomeCard.DailyMix) && dayMix.isNotEmpty()) {
                item(key = "daily-mix") {
                    DailyMixCard(mix = dayMix, onClick = onOpenDailyMix, modifier = Modifier.animateItem())
                }
            }

            if (cards.shows(HomeCard.YourMix) && collageMix.isNotEmpty()) {
                item(key = "your-mix") {
                    YourMixCard(
                        mix = collageMix,
                        settings = collageSettings,
                        onClick = onOpenYourMix,
                        modifier = Modifier.animateItem(),
                    )
                }
            }

            if (cards.shows(HomeCard.ListeningStats)) {
                item(key = "listening-stats") {
                    ListeningStatsCard(
                        monthLabel = month.label(),
                        monthStats = monthStats,
                        onClick = onOpenStats,
                        modifier = Modifier.animateItem(),
                    )
                }
            }

            if (cards.shows(HomeCard.RecentlyPlayed) && playedRecently.isNotEmpty()) {
                item(key = "recently-played") {
                    Column(
                        modifier = Modifier.animateItem(),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        HomeHeading(text = "Recently played", modifier = Modifier.padding(start = 8.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            items(playedRecently, key = { it.id }) { track ->
                                RecentlyPlayedCard(
                                    track = track,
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
                    Column(
                        modifier = Modifier.animateItem(),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            HomeHeading(text = "Recently added", modifier = Modifier.weight(1f))
                            TextButton(onClick = { onOpenSection(LibrarySection.Songs) }) {
                                Text("See all")
                            }
                        }
                        recentAdded.take(5).forEach { track ->
                            SongRow(
                                track = track,
                                playing = current?.id == track.id && controller.isPlaying,
                                onClick = {
                                    controller.playTrack(track, recentAdded)
                                    onOpenNowPlaying()
                                },
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                        }
                    }
                }
            }

            // A strip of albums; tapping one opens its detail screen.
            item(key = "albums") {
                Column(
                    modifier = Modifier.animateItem(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    HomeHeading(text = "Albums", modifier = Modifier.padding(start = 8.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        items(albums.take(10), key = { it.key }) { album ->
                            Column(
                                modifier = Modifier
                                    .width(134.dp)
                                    .clip(RoundedCornerShape(24.dp))
                                    .clickable { onOpenAlbum(album.key) },
                            ) {
                                AlbumArt(track = album.cover, modifier = Modifier.size(134.dp), corner = 24.dp)
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = album.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = album.artist,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            // Shortcuts to the tabs and library sections.
            item(key = "shortcuts") {
                Column(
                    modifier = Modifier.animateItem(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    HomeHeading(text = "Shortcuts", modifier = Modifier.padding(start = 8.dp))
                    FlowRow(
                        modifier = Modifier.padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AssistChip(
                            onClick = {
                                controller.shuffleAll(tracks)
                                onOpenNowPlaying()
                            },
                            label = { Text("Shuffle all") },
                            leadingIcon = { Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        )
                        AssistChip(
                            onClick = onOpenSearch,
                            label = { Text("Search") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        )
                        AssistChip(
                            onClick = onOpenLiked,
                            label = { Text("Liked") },
                            leadingIcon = { Icon(Icons.Rounded.FavoriteBorder, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        )
                        AssistChip(
                            onClick = { onOpenSection(LibrarySection.Albums) },
                            label = { Text("Albums") },
                            leadingIcon = { Icon(Icons.Rounded.Album, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        )
                        AssistChip(
                            onClick = { onOpenSection(LibrarySection.Folders) },
                            label = { Text("Folders") },
                            leadingIcon = { Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        )
                        AssistChip(
                            onClick = { onOpenSection(LibrarySection.Playlists) },
                            label = { Text("Playlists") },
                            leadingIcon = { Icon(Icons.Rounded.PlaylistPlay, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        )
                    }
                }
            }
        }

        // The floating glass control over Home: play or shuffle the Smart Mix.
        if (showMix) {
            PlayAllButton(
                controller = controller,
                tracks = mix,
                shuffleMode = shuffleMode,
                onShuffleChange = { shuffleMode = it },
                onPlayed = onOpenNowPlaying,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(16.dp),
                playLabel = "Play Smart Mix",
                shuffleLabel = "Shuffle Smart Mix",
                trailingDescription = "Shuffle Smart Mix",
            )
        }
    }
}

/** A small heading above a Home card or strip. */
@Composable
private fun HomeHeading(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier,
    )
}

/** Jump back in: the song loaded in the player, with play/pause, next and progress. */
@Composable
private fun JumpBackCard(
    controller: PlayerController,
    track: Track,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val duration = controller.durationMs
    val progress = if (duration > 0L) (controller.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f) else 0f
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
        tonalElevation = 2.dp,
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Jump back in",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = if (controller.isPlaying) "Playing" else "Paused",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                AlbumArt(track = track, modifier = Modifier.size(68.dp), corner = 18.dp)
                Spacer(Modifier.width(16.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(8.dp))
                FilledIconButton(
                    onClick = { controller.togglePlayPause() },
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = if (controller.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (controller.isPlaying) "Pause" else "Play",
                        modifier = Modifier.size(24.dp),
                    )
                }
                Spacer(Modifier.width(6.dp))
                FilledTonalIconButton(
                    onClick = { controller.next() },
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Next",
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = formatTime(controller.positionMs),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = formatTime(duration),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** Continue listening: a song stopped part way, with Resume. */
@Composable
private fun ContinueCard(
    point: ResumePoint,
    onResume: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .clickable(onClick = onResume),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
        tonalElevation = 2.dp,
    ) {
        Row(
            modifier = Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AlbumArt(track = point.track, modifier = Modifier.size(56.dp), corner = 16.dp)
            Spacer(Modifier.width(16.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "Continue listening",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = point.track.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Stopped at ${formatTime(point.positionMs)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(10.dp))
            FilledTonalIconButton(
                onClick = onResume,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Resume ${point.track.title} at ${formatTime(point.positionMs)}",
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

/** Smart Mix: the mix of top plays, likes and new songs, with three covers. */
@Composable
private fun SmartMixCard(mix: List<Track>, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.82f),
        tonalElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Made for you",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                        )
                    }
                    Text(
                        text = "Smart Mix",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                Box(
                    modifier = Modifier
                        .width(108.dp)
                        .height(56.dp),
                ) {
                    mix.take(3).reversed().forEachIndexed { index, track ->
                        AlbumArt(
                            track = track,
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .padding(start = (index * 26).dp)
                                .size(56.dp),
                            corner = 28.dp,
                        )
                    }
                }
            }
            Text(
                text = "${mix.size} songs from your top plays, likes and new songs. " +
                    "Use the glass button below to play or shuffle it.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f),
            )
        }
    }
}

/** Daily Mix: the mix refreshed each day, with three covers; tap the card for the Daily Mix screen. */
@Composable
private fun DailyMixCard(mix: List<Track>, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
        tonalElevation = 2.dp,
    ) {
        Row(
            modifier = Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Today,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Refreshed today",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Text(
                    text = "Daily Mix",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "${songCountLabel(mix.size)} from your likes and listening history",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(12.dp))
            Box(
                modifier = Modifier
                    .width(108.dp)
                    .height(56.dp),
            ) {
                mix.take(3).reversed().forEachIndexed { index, track ->
                    AlbumArt(
                        track = track,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(start = (index * 26).dp)
                            .size(56.dp),
                        corner = 28.dp,
                    )
                }
            }
        }
    }
}

/** Your Mix: a small preview of the collage; tap the card for the Your Mix collage screen. */
@Composable
private fun YourMixCard(
    mix: List<Track>,
    settings: CollageSettings,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.86f),
        tonalElevation = 1.dp,
    ) {
        Row(
            modifier = Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.GridView,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Collage",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
                    )
                }
                Text(
                    text = "Your Mix",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                Text(
                    text = "${songCountLabel(mix.size)} in a 3 × 3 collage · ${settings.shape.label.lowercase()} tiles, " +
                        "${settings.motion.label.lowercase()} motion",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.82f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(12.dp))
            CollageMiniGrid(tracks = mix.take(4), settings = settings)
        }
    }
}

/** Listening stats: this month's minutes and plays, and the top artist, with a link to the stats screen. */
@Composable
private fun ListeningStatsCard(
    monthLabel: String,
    monthStats: PeriodStats,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
        tonalElevation = 2.dp,
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Listening stats",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "See stats",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            if (monthStats.isEmpty) {
                Text(
                    text = "Nothing played yet in $monthLabel",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Play a song and your minutes, plays and top artist show here.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatTile(
                        value = formatListeningMinutes(monthStats.minutes),
                        label = "in $monthLabel",
                        modifier = Modifier.weight(1f),
                    )
                    StatTile(
                        value = playsLabel(monthStats.plays),
                        label = "played",
                        modifier = Modifier.weight(1f),
                    )
                }
                val topArtist = monthStats.topArtists.firstOrNull()
                Text(
                    text = if (topArtist != null) {
                        "Top artist: ${topArtist.name} · ${playsLabel(topArtist.plays)}"
                    } else {
                        "No top artist yet"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** One song in the Recently played strip. */
@Composable
private fun RecentlyPlayedCard(track: Track, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .width(134.dp)
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = onClick),
    ) {
        AlbumArt(track = track, modifier = Modifier.size(134.dp), corner = 24.dp)
        Spacer(Modifier.height(8.dp))
        Text(
            text = track.title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = track.artist,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
