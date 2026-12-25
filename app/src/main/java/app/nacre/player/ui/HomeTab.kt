package app.nacre.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.nacre.player.data.Track
import app.nacre.player.library.LibrarySection
import app.nacre.player.library.SortOrder
import app.nacre.player.library.formatTime
import app.nacre.player.library.groupAlbums
import app.nacre.player.library.songCountLabel
import app.nacre.player.library.sortTracks
import app.nacre.player.mixes.dailyMix
import app.nacre.player.mixes.yourMix
import app.nacre.player.player.PlayerController
import app.nacre.player.settings.AppSettings
import app.nacre.player.settings.LikedStore
import app.nacre.player.stats.HomeCard
import app.nacre.player.stats.PeriodStats
import app.nacre.player.stats.RecapPeriod
import app.nacre.player.stats.ResumePoint
import app.nacre.player.stats.StatsStore
import app.nacre.player.stats.continueListening
import app.nacre.player.stats.formatListeningMinutes
import app.nacre.player.stats.periodStats
import app.nacre.player.stats.playsLabel
import app.nacre.player.stats.recentlyPlayed
import app.nacre.player.stats.smartMix
import app.nacre.player.ui.icons.Lucide as Icons
import dev.supergooey.materialglass.glass.GlassScope
import java.time.LocalDate
import java.time.YearMonth

/**
 * The Home tab: one editorial page on Nacre's flat backdrop. A full-bleed
 * "on deck" hero carries the loaded or half-finished song; below it sit
 * quick actions, the collection of personal mixes, a compact listening
 * summary, and horizontal strips for recently played and albums. Every card
 * can be turned off in Settings → Appearance → Home. Glass is reserved for
 * fixed controls: the header buttons, the top bars, and the floating
 * "Play Smart Mix / Shuffle Smart Mix" split button.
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
        loading -> "Reading your library…"
        tracks.isEmpty() -> "No songs found yet"
        else -> "${songCountLabel(tracks.size)} · offline"
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TabHeader(
            title = "Home",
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
    val showJumpBack = cards.shows(HomeCard.JumpBack) && current != null
    val showContinueHero = !showJumpBack && cards.shows(HomeCard.ContinueListening) && resume != null
    val showContinueStrip =
        current != null && cards.shows(HomeCard.ContinueListening) && resume != null && resume.track.id != current.id
    val showSmartMix = cards.shows(HomeCard.SmartMix) && mix.isNotEmpty()
    val showDailyMix = cards.shows(HomeCard.DailyMix) && dayMix.isNotEmpty()
    val showYourMix = cards.shows(HomeCard.YourMix) && collageMix.isNotEmpty()
    val showMixShelf = showSmartMix || showDailyMix || showYourMix

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            // Keep the end of the page clear of the floating navigation bar.
            contentPadding = PaddingValues(bottom = LocalShellBottomInset.current + 24.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            if (showJumpBack && current != null) {
                item(key = "jump-back") {
                    HomeHero(
                        track = current,
                        eyebrow = "Jump back in",
                        isPlaying = controller.isPlaying,
                        positionMs = controller.positionMs,
                        durationMs = controller.durationMs,
                        onOpen = onOpenNowPlaying,
                        onPlay = { controller.togglePlayPause() },
                        onNext = { controller.next() },
                        modifier = Modifier.animateItem(),
                    )
                }
            } else if (showContinueHero && resume != null) {
                item(key = "continue-hero") {
                    HomeHero(
                        track = resume.track,
                        eyebrow = "Continue listening",
                        isPlaying = false,
                        positionMs = resume.positionMs,
                        durationMs = resume.track.durationMs,
                        pickUp = true,
                        onOpen = onOpenNowPlaying,
                        onPlay = {
                            controller.resumeTrack(resume.track, tracks, resume.positionMs)
                            onOpenNowPlaying()
                        },
                        onNext = {
                            val index = tracks.indexOfFirst { it.id == resume.track.id }
                            val next = tracks.getOrNull(index + 1) ?: tracks.firstOrNull()
                            if (next != null) {
                                controller.playTrack(next, tracks)
                                onOpenNowPlaying()
                            }
                        },
                        modifier = Modifier.animateItem(),
                    )
                }
            }

            if (showContinueStrip && resume != null) {
                item(key = "continue-listening") {
                    ContinueStrip(
                        point = resume,
                        onResume = {
                            controller.resumeTrack(resume.track, tracks, resume.positionMs)
                            onOpenNowPlaying()
                        },
                        modifier = Modifier
                            .animateItem()
                            .padding(horizontal = NacreSpace.gutter),
                    )
                }
            }

            item(key = "shortcuts") {
                QuickActions(
                    onShuffleAll = {
                        controller.shuffleAll(tracks)
                        onOpenNowPlaying()
                    },
                    onOpenSearch = onOpenSearch,
                    onOpenLiked = onOpenLiked,
                    onOpenAlbums = { onOpenSection(LibrarySection.Albums) },
                    onOpenFolders = { onOpenSection(LibrarySection.Folders) },
                    onOpenPlaylists = { onOpenSection(LibrarySection.Playlists) },
                    modifier = Modifier.animateItem(),
                )
            }

            if (showMixShelf) {
                item(key = "mixes") {
                    Column(
                        modifier = Modifier.animateItem(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        HomeSectionTitle(
                            eyebrow = "FOR YOU",
                            title = "Made from your listening",
                            modifier = Modifier.padding(horizontal = NacreSpace.gutter),
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = NacreSpace.gutter),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            if (showSmartMix) {
                                item(key = "smart") {
                                    MixTile(
                                        eyebrow = "SMART MIX",
                                        title = "Your top plays, together",
                                        meta = "${songCountLabel(mix.size)} · ready to play",
                                        tracks = mix,
                                        onClick = null,
                                    )
                                }
                            }
                            if (showDailyMix) {
                                item(key = "daily") {
                                    MixTile(
                                        eyebrow = "DAILY MIX",
                                        title = "Today's mix",
                                        meta = "${songCountLabel(dayMix.size)} · refreshed each day",
                                        tracks = dayMix,
                                        onClick = onOpenDailyMix,
                                    )
                                }
                            }
                            if (showYourMix) {
                                item(key = "yours") {
                                    MixTile(
                                        eyebrow = "YOUR MIX",
                                        title = "A collage of your taste",
                                        meta = "${songCountLabel(collageMix.size)} · changes as you listen",
                                        tracks = collageMix,
                                        onClick = onOpenYourMix,
                                        collage = collageSettings,
                                    )
                                }
                            }
                        }
                        if (showSmartMix) {
                            PlayAllButton(
                                controller = controller,
                                tracks = mix,
                                shuffleMode = shuffleMode,
                                onShuffleChange = { shuffleMode = it },
                                onPlayed = onOpenNowPlaying,
                                modifier = Modifier.padding(horizontal = NacreSpace.gutter),
                                playLabel = "Play Smart Mix",
                                shuffleLabel = "Shuffle Smart Mix",
                                trailingDescription = "Shuffle Smart Mix",
                            )
                        }
                    }
                }
            }

            if (cards.shows(HomeCard.ListeningStats)) {
                item(key = "listening-stats") {
                    ListeningPanel(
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
                    Column(
                        modifier = Modifier.animateItem(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        HomeSectionTitle(
                            eyebrow = "ON REPEAT",
                            title = "Recently played",
                            modifier = Modifier.padding(horizontal = NacreSpace.gutter),
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = NacreSpace.gutter),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            items(playedRecently, key = { it.id }) { track ->
                                TrackTile(
                                    track = track,
                                    size = 140.dp,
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
                        modifier = Modifier
                            .animateItem()
                            .padding(horizontal = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 8.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            HomeSectionTitle(
                                eyebrow = "NEW IN YOUR LIBRARY",
                                title = "Recently added",
                                modifier = Modifier.weight(1f),
                            )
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
                            )
                        }
                    }
                }
            }

            if (albums.isNotEmpty()) {
                item(key = "albums") {
                    Column(
                        modifier = Modifier.animateItem(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        HomeSectionTitle(
                            eyebrow = "FROM YOUR COLLECTION",
                            title = "Albums",
                            modifier = Modifier.padding(horizontal = NacreSpace.gutter),
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = NacreSpace.gutter),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            items(albums.take(10), key = { it.key }) { album ->
                                TrackTile(
                                    track = album.cover,
                                    size = 140.dp,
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
}

/** A small overline and a large section title used between Home shelves. */
@Composable
private fun HomeSectionTitle(eyebrow: String, title: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = eyebrow,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * The full-bleed hero: square artwork touching both screen edges with a
 * translucent status pill over it, then title, artist, progress, glass-free
 * filled controls and an "Open player" link.
 */
@Composable
private fun HomeHero(
    track: Track,
    eyebrow: String,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    onOpen: () -> Unit,
    onPlay: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    pickUp: Boolean = false,
) {
    val progress = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    val statusLabel = when {
        pickUp -> "PICK UP"
        isPlaying -> "PLAYING"
        else -> "PAUSED"
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            AlbumArt(
                track = track,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.06f),
                corner = 0.dp,
            )
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(NacreSpace.gutter)
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.58f))
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                if (isPlaying) {
                    NowPlayingBars(tint = Color.White, modifier = Modifier.size(14.dp))
                } else {
                    Icon(
                        imageVector = if (pickUp) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(NacreIconSize.small),
                    )
                }
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    maxLines = 1,
                )
            }
        }
        Column(
            modifier = Modifier.padding(start = NacreSpace.gutter, end = NacreSpace.gutter, top = 16.dp),
        ) {
            Text(
                text = eyebrow.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = track.title,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = if (track.album.isNotBlank()) "${track.artist} · ${track.album}" else track.artist
            Text(
                text = meta,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 3.dp),
            )
            if (durationMs > 0L) {
                Spacer(Modifier.height(14.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.26f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress)
                            .height(3.dp)
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.primary),
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "${formatTime(positionMs)} / ${formatTime(durationMs)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FilledIconButton(
                    onClick = onPlay,
                    modifier = Modifier.size(56.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play ${track.title}",
                        modifier = Modifier.size(NacreIconSize.large),
                    )
                }
                FilledTonalIconButton(
                    onClick = onNext,
                    modifier = Modifier.size(56.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Next song",
                        modifier = Modifier.size(NacreIconSize.large),
                    )
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onOpen) {
                    Text("Open player", maxLines = 1)
                    Spacer(Modifier.width(2.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ChevronRight,
                        contentDescription = null,
                        modifier = Modifier.size(NacreIconSize.small),
                    )
                }
            }
        }
    }
}

/** A quiet panel for a half-finished song when another song is loaded in the player. */
@Composable
private fun ContinueStrip(
    point: ResumePoint,
    onResume: () -> Unit,
    modifier: Modifier = Modifier,
) {
    NacrePanel(
        modifier = modifier
            .clip(RoundedCornerShape(NacreRadius.lg))
            .clickable(onClick = onResume),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AlbumArt(track = point.track, modifier = Modifier.size(56.dp), corner = 12.dp)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "CONTINUE LISTENING",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                )
                Text(
                    text = point.track.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${point.track.artist} · stopped at ${formatTime(point.positionMs)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Rounded.PlayCircle,
                contentDescription = "Resume ${point.track.title}",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp),
            )
        }
    }
}

/** The five quick actions under the hero. */
@Composable
private fun QuickActions(
    onShuffleAll: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenLiked: () -> Unit,
    onOpenAlbums: () -> Unit,
    onOpenFolders: () -> Unit,
    onOpenPlaylists: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = NacreSpace.gutter),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            QuickAction(
                icon = Icons.Rounded.Shuffle,
                label = "Shuffle all",
                onClick = onShuffleAll,
                emphasized = true,
            )
        }
        item {
            QuickAction(icon = Icons.Rounded.Search, label = "Search", onClick = onOpenSearch)
        }
        item {
            QuickAction(icon = Icons.Rounded.FavoriteBorder, label = "Liked", onClick = onOpenLiked)
        }
        item {
            QuickAction(icon = Icons.Rounded.Album, label = "Albums", onClick = onOpenAlbums)
        }
        item {
            QuickAction(icon = Icons.Rounded.Folder, label = "Folders", onClick = onOpenFolders)
        }
        item {
            QuickAction(icon = Icons.Rounded.PlaylistPlay, label = "Playlists", onClick = onOpenPlaylists)
        }
    }
}

@Composable
private fun QuickAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    emphasized: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .width(74.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .background(
                    color = if (emphasized) scheme.primary else scheme.surfaceContainerHigh,
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (emphasized) scheme.onPrimary else scheme.onSurface,
                modifier = Modifier.size(NacreIconSize.large),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = if (emphasized) scheme.onSurface else scheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** One large tile in the "Made from your listening" shelf. */
@Composable
private fun MixTile(
    eyebrow: String,
    title: String,
    meta: String,
    tracks: List<Track>,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    collage: app.nacre.player.mixes.CollageSettings = AppSettings.collageSettingsState,
) {
    NacrePanel(modifier = modifier.width(292.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(16.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = eyebrow,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(12.dp))
            CollageMiniGrid(
                tracks = tracks.take(4),
                settings = collage,
                size = 86.dp,
            )
        }
    }
}

/** The compact "this month" listening summary with a link to the full stats screen. */
@Composable
private fun ListeningPanel(
    monthLabel: String,
    monthStats: PeriodStats,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    NacrePanel(
        modifier = modifier
            .clip(RoundedCornerShape(NacreRadius.lg))
            .clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "$monthLabel · LISTENING",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (monthStats.isEmpty) {
                Text(
                    text = "Your month starts with the next song you play.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = formatListeningMinutes(monthStats.minutes),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "minutes listened",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = playsLabel(monthStats.plays),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                        Text(
                            text = "${songCountLabel(monthStats.uniqueSongs)} played",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Open listening stats",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(NacreIconSize.medium),
                )
            }
        }
    }
}

/** A square cover tile with a two-line caption: used for recently played songs and albums. */
@Composable
private fun TrackTile(
    track: Track,
    size: androidx.compose.ui.unit.Dp,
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
        AlbumArt(track = track, modifier = Modifier.size(size), corner = 12.dp)
        Spacer(Modifier.height(8.dp))
        Text(
            text = titleOverride ?: track.title,
            style = MaterialTheme.typography.titleSmall,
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
