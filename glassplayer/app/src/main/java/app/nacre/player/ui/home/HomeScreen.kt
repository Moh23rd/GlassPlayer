package app.nacre.player.ui.home

import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.nacre.player.R
import app.nacre.player.data.Track
import app.nacre.player.library.LibrarySection
import app.nacre.player.library.SortOrder
import app.nacre.player.library.albumCountLabel
import app.nacre.player.library.groupAlbums
import app.nacre.player.library.songCountLabel
import app.nacre.player.library.sortTracks
import app.nacre.player.mixes.dailyMix
import app.nacre.player.mixes.yourMix
import app.nacre.player.player.PlayerController
import app.nacre.player.playlist.PlaylistStore
import app.nacre.player.settings.AppSettings
import app.nacre.player.settings.LikedStore
import app.nacre.player.settings.ProfileStore
import app.nacre.player.stats.HomeCard
import app.nacre.player.stats.PeriodStats
import app.nacre.player.stats.RecapPeriod
import app.nacre.player.stats.StatsStore
import app.nacre.player.stats.periodStats
import app.nacre.player.stats.recapMonths
import app.nacre.player.stats.recentlyPlayed
import app.nacre.player.stats.smartMix
import app.nacre.player.ui.LocalShellBottomInset
import app.nacre.player.ui.components.AmArtwork
import app.nacre.player.ui.components.AmButton
import app.nacre.player.ui.components.AmButtonKind
import app.nacre.player.ui.components.AmEmptyState
import app.nacre.player.ui.components.AmLargeTitleHeader
import app.nacre.player.ui.components.AmScrollEdgeFade
import app.nacre.player.ui.components.AmSectionHeader
import app.nacre.player.ui.components.AmTopBar
import app.nacre.player.ui.components.amPressable
import app.nacre.player.ui.components.rememberAmHaptics
import app.nacre.player.ui.design.NacreHaptics
import app.nacre.player.ui.design.NacreMotion
import app.nacre.player.ui.design.NacreShape
import app.nacre.player.ui.design.NacreSpace
import app.nacre.player.ui.design.NacreTheme
import app.nacre.player.ui.design.capsuleShape
import app.nacre.player.ui.icons.GenIcons
import app.nacre.player.ui.util.rememberTrackArtwork
import dev.supergooey.materialglass.glass.GlassScope
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

/** Lazy list key of the large-title header; the top bar collapses once it scrolls behind the bar. */
private const val HomeHeaderKey = "am-home-header"

/**
 * The rebuilt Home tab (spec 6.2): the large greeting title above a "Listen
 * Now" hero, the month listening card, Made for You mixes, the Recently
 * played and Recently added shelves and the Explore Library shortcuts. Each
 * section follows its toggle in Settings → Home cards (the mix rows share
 * Smart Mix and Your Mix). The page scrolls edge to edge behind the glass top
 * bar, which collapses from the large title to an inline "Home" once the
 * header passes it, and keeps room at the bottom for the floating chrome
 * ([LocalShellBottomInset]).
 *
 * Loading shows skeleton tiles; without music access or with an empty library
 * the page shows an [AmEmptyState] with the actions that fix it.
 */
@Composable
fun GlassScope.HomeScreen(
    controller: PlayerController,
    tracks: List<Track>,
    loading: Boolean,
    hasPermission: Boolean,
    denied: Boolean,
    onOpenNowPlaying: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSection: (LibrarySection) -> Unit,
    onOpenStats: () -> Unit,
    onOpenRecap: (RecapPeriod) -> Unit,
    onOpenDailyMix: () -> Unit,
    onOpenYourMix: () -> Unit,
    onRequestPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onOpenSetupWizard: () -> Unit,
    onRescan: () -> Unit,
) {
    val colors = NacreTheme.colors
    val density = LocalDensity.current
    val stats = StatsStore.stats
    val month = remember(stats) {
        val ym = YearMonth.now()
        RecapPeriod.ofMonth(ym.year, ym.monthValue)
    }
    val monthStats = remember(stats, tracks, month) {
        periodStats(stats, tracks, month.fromSec(), month.toSec(), limit = 1)
    }
    val avatar = rememberHomeAvatar(monthStats, tracks)
    val greeting = stringResource(greetingRes())
    val homeTitle = stringResource(R.string.am_tab_home)
    val statusTop = with(density) { WindowInsets.statusBars.getTop(this).toDp() }
    val contentTop = statusTop + NacreSpace.topBarHeight
    val topBarBottomPx = with(density) { contentTop.toPx() }
    val bottomInset = LocalShellBottomInset.current
    val feed = !loading && hasPermission && tracks.isNotEmpty()
    val listState = rememberLazyListState()
    // The top bar collapses once the bottom edge of the large-title header
    // scrolls up to the bar. The header reports its position after every
    // placement; the flag only changes when the threshold is crossed.
    val collapsedState = remember { mutableStateOf(false) }
    val collapsed = collapsedState.value
    LaunchedEffect(feed) { if (!feed) collapsedState.value = false }
    val onHeaderBottom: (Float) -> Unit = { bottomPx ->
        val nowCollapsed = bottomPx <= topBarBottomPx
        if (nowCollapsed != collapsedState.value) collapsedState.value = nowCollapsed
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when {
            loading -> HomeStatePage(eyebrow = greeting, contentTop = contentTop, bottomInset = bottomInset) {
                HomeSkeleton(
                    modifier = Modifier.padding(top = NacreSpace.l),
                )
            }

            !hasPermission -> HomeStatePage(eyebrow = greeting, contentTop = contentTop, bottomInset = bottomInset) {
                AmEmptyState(
                    icon = GenIcons.Rounded.LibraryMusic,
                    title = stringResource(R.string.am_home_access_title),
                    message = stringResource(R.string.am_home_access_body),
                    actionLabel = stringResource(R.string.am_home_allow_access),
                    onAction = onRequestPermission,
                    modifier = Modifier.padding(top = NacreSpace.xxl),
                )
                if (denied) {
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        AmButton(
                            text = stringResource(R.string.am_home_open_app_settings),
                            onClick = onOpenAppSettings,
                            kind = AmButtonKind.Plain,
                        )
                    }
                }
            }

            tracks.isEmpty() -> HomeStatePage(eyebrow = greeting, contentTop = contentTop, bottomInset = bottomInset) {
                AmEmptyState(
                    icon = GenIcons.Rounded.MusicNote,
                    title = stringResource(R.string.am_home_library_empty_title),
                    message = stringResource(R.string.am_home_library_empty_body),
                    actionLabel = stringResource(R.string.am_home_setup_folders),
                    onAction = onOpenSetupWizard,
                    modifier = Modifier.padding(top = NacreSpace.xxl),
                )
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    AmButton(
                        text = stringResource(R.string.am_home_rescan),
                        onClick = onRescan,
                        kind = AmButtonKind.Plain,
                    )
                }
            }

            else -> HomeFeed(
                controller = controller,
                tracks = tracks,
                listState = listState,
                onHeaderBottom = onHeaderBottom,
                eyebrow = greeting,
                contentTop = contentTop,
                bottomInset = bottomInset,
                onOpenNowPlaying = onOpenNowPlaying,
                onOpenSection = onOpenSection,
                onOpenStats = onOpenStats,
                onOpenRecap = onOpenRecap,
                onOpenDailyMix = onOpenDailyMix,
                onOpenYourMix = onOpenYourMix,
            )
        }

        // The top bar floats over the page; the fade under it keeps scrolling
        // text from colliding with the status bar while it is collapsed.
        if (collapsed) {
            AmScrollEdgeFade(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(contentTop + NacreSpace.xl),
                color = colors.bg,
                top = true,
            )
        }
        AmTopBar(
            title = homeTitle,
            collapsed = collapsed,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.statusBars),
            actions = {
                HomeAvatarButton(artwork = avatar, onClick = onOpenSettings)
            },
        )
    }
}

/** The greeting eyebrow above the Home title: morning, afternoon, evening or night. */
@StringRes
private fun greetingRes(): Int = when (LocalTime.now().hour) {
    in 5..11 -> R.string.am_home_greeting_morning
    in 12..16 -> R.string.am_home_greeting_afternoon
    in 17..21 -> R.string.am_home_greeting_evening
    else -> R.string.am_home_greeting_night
}

/** A state page (loading, no access, empty library): the large Home title then [content]. */
@Composable
private fun HomeStatePage(
    eyebrow: String,
    contentTop: Dp,
    bottomInset: Dp,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(top = contentTop)
            .padding(bottom = bottomInset),
    ) {
        AmLargeTitleHeader(
            title = stringResource(R.string.am_tab_home),
            eyebrow = eyebrow,
            modifier = Modifier.padding(horizontal = NacreSpace.screenH),
        )
        content()
    }
}

/** The Home feed with the library loaded. */
@Composable
private fun HomeFeed(
    controller: PlayerController,
    tracks: List<Track>,
    listState: LazyListState,
    onHeaderBottom: (Float) -> Unit,
    eyebrow: String,
    contentTop: Dp,
    bottomInset: Dp,
    onOpenNowPlaying: () -> Unit,
    onOpenSection: (LibrarySection) -> Unit,
    onOpenStats: () -> Unit,
    onOpenRecap: (RecapPeriod) -> Unit,
    onOpenDailyMix: () -> Unit,
    onOpenYourMix: () -> Unit,
) {
    val stats = StatsStore.stats
    val likedIds = LikedStore.ids
    val cards = AppSettings.homeCardsState
    val parsing = AppSettings.artistParsingState
    val exclusions = AppSettings.mixExclusionsState
    val recentAdded = remember(tracks) { sortTracks(tracks, SortOrder.Recent) }
    val albums = remember(tracks, parsing) { groupAlbums(tracks, parsing) }
    val playlists = PlaylistStore.playlists
    val playedRecently = remember(stats, tracks) { recentlyPlayed(stats, tracks, limit = 12) }
    val nowSec = remember(stats) { System.currentTimeMillis() / 1000L }
    val today = LocalDate.now()
    val mix = remember(stats, tracks, likedIds, nowSec) { smartMix(tracks, stats, likedIds, nowSec) }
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
    val latestRecap = remember(stats) { recapMonths(stats).firstOrNull() }
    val seen = remember { mutableSetOf<String>() }
    val currentId = controller.currentTrack?.id
    val playing = controller.isPlaying

    val mixes = remember(cards, mix, dayMix, collageMix) {
        buildList {
            if (cards.shows(HomeCard.SmartMix) && mix.isNotEmpty()) add(HomeMix(HomeMixKind.Smart, mix))
            if (cards.shows(HomeCard.DailyMix) && dayMix.isNotEmpty()) add(HomeMix(HomeMixKind.Daily, dayMix))
            if (cards.shows(HomeCard.YourMix) && collageMix.isNotEmpty()) {
                add(HomeMix(HomeMixKind.Your, collageMix))
                add(HomeMix(HomeMixKind.Collage, collageMix))
            }
        }
    }
    val playHero: () -> Unit = {
        if (playedRecently.isNotEmpty()) {
            controller.playAll(playedRecently)
        } else {
            controller.shuffleAll(tracks)
        }
        onOpenNowPlaying()
    }
    val playMix: (HomeMix) -> Unit = { item ->
        if (item.tracks.isNotEmpty()) {
            controller.playAll(item.tracks)
            onOpenNowPlaying()
        }
    }
    val openMix: (HomeMix) -> Unit = { item ->
        when (item.kind) {
            HomeMixKind.Smart -> playMix(item)
            HomeMixKind.Daily -> onOpenDailyMix()
            HomeMixKind.Your, HomeMixKind.Collage -> onOpenYourMix()
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = contentTop, bottom = bottomInset + NacreSpace.xl),
        verticalArrangement = Arrangement.spacedBy(NacreSpace.sectionGap),
    ) {
        item(key = HomeHeaderKey) {
            AmLargeTitleHeader(
                title = stringResource(R.string.am_tab_home),
                eyebrow = eyebrow,
                modifier = Modifier
                    .padding(horizontal = NacreSpace.screenH)
                    .onGloballyPositioned { coords ->
                        onHeaderBottom(coords.positionInRoot().y + coords.size.height)
                    },
            )
        }

        item(key = "hero") {
            HomeEntrance("hero", seen, index = 0) {
                ListenNowHero(
                    recent = playedRecently,
                    fallbackMix = collageMix.ifEmpty { recentAdded },
                    onPlay = playHero,
                    modifier = Modifier.padding(horizontal = NacreSpace.screenH),
                )
            }
        }

        if (cards.shows(HomeCard.ListeningStats)) {
            item(key = "listening") {
                HomeEntrance("listening", seen, index = 1) {
                    ListeningCard(
                        monthLabel = month.label(),
                        stats = monthStats,
                        events = stats.events,
                        nowSec = nowSec,
                        hasRecap = latestRecap != null,
                        onClick = onOpenStats,
                        onOpenRecap = { latestRecap?.let(onOpenRecap) },
                        modifier = Modifier.padding(horizontal = NacreSpace.screenH),
                    )
                }
            }
        }

        if (mixes.isNotEmpty()) {
            item(key = "made-for-you") {
                HomeEntrance("made-for-you", seen, index = 2) {
                    MadeForYouSection(
                        mixes = mixes,
                        onPlay = playMix,
                        onClick = openMix,
                    )
                }
            }
        }

        if (cards.shows(HomeCard.RecentlyPlayed) && playedRecently.isNotEmpty()) {
            item(key = "recently-played") {
                HomeEntrance("recently-played", seen, index = 3) {
                    TrackShelf(
                        title = stringResource(R.string.am_home_recently_played),
                        tracks = playedRecently,
                        onPlay = { track ->
                            controller.playTrack(track, playedRecently)
                            onOpenNowPlaying()
                        },
                        currentId = currentId,
                        isPlaying = playing,
                    )
                }
            }
        }

        if (cards.shows(HomeCard.RecentlyAdded) && recentAdded.isNotEmpty()) {
            item(key = "recently-added") {
                HomeEntrance("recently-added", seen, index = 4) {
                    TrackShelf(
                        title = stringResource(R.string.am_home_recently_added),
                        tracks = recentAdded.take(12),
                        onPlay = { track ->
                            controller.playTrack(track, recentAdded)
                            onOpenNowPlaying()
                        },
                        actionLabel = stringResource(R.string.am_see_all),
                        onAction = { onOpenSection(LibrarySection.Songs) },
                        currentId = currentId,
                        isPlaying = playing,
                    )
                }
            }
        }

        item(key = "explore") {
            HomeEntrance("explore", seen, index = 5) {
                Column(modifier = Modifier.padding(horizontal = NacreSpace.screenH)) {
                    AmSectionHeader(title = stringResource(R.string.am_home_explore))
                    Spacer(Modifier.height(NacreSpace.headerGap))
                    Row(horizontalArrangement = Arrangement.spacedBy(NacreSpace.m)) {
                        ExploreCard(
                            icon = GenIcons.Rounded.MusicNote,
                            title = stringResource(R.string.am_home_songs),
                            count = songCountLabel(tracks.size),
                            onClick = { onOpenSection(LibrarySection.Songs) },
                            modifier = Modifier.weight(1f),
                        )
                        if (albums.isNotEmpty()) {
                            ExploreCard(
                                icon = GenIcons.Rounded.Album,
                                title = stringResource(R.string.am_home_albums),
                                count = albumCountLabel(albums.size),
                                onClick = { onOpenSection(LibrarySection.Albums) },
                                modifier = Modifier.weight(1f),
                            )
                        } else {
                            ExploreCard(
                                icon = GenIcons.Rounded.QueueMusic,
                                title = stringResource(R.string.am_home_playlists),
                                count = if (playlists.size == 1) {
                                    stringResource(R.string.am_home_playlist_count_one)
                                } else {
                                    stringResource(R.string.am_home_playlist_count, playlists.size)
                                },
                                onClick = { onOpenSection(LibrarySection.Playlists) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Fades and rises a Home section in once, on the first load: each section
 * waits 20 ms more than the one before (at most six steps) and then animates
 * over [NacreMotion.medium]. Reduce Motion, and sections seen before, show at
 * once. [seen] holds the keys already shown for this Home visit.
 */
@Composable
private fun HomeEntrance(
    key: String,
    seen: MutableSet<String>,
    index: Int,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val reduced = NacreTheme.reducedMotion
    val enter = remember(key) {
        if (reduced || !seen.add(key)) null else Animatable(0f)
    }
    if (enter != null) {
        LaunchedEffect(key) {
            delay(index.coerceIn(0, 6) * 20L)
            enter.animateTo(1f, NacreMotion.medium(false))
        }
    }
    val travel = with(LocalDensity.current) { 14.dp.toPx() }
    Box(
        modifier = modifier.graphicsLayer {
            val progress = enter?.value ?: 1f
            alpha = progress
            translationY = (1f - progress) * travel
        },
    ) {
        content()
    }
}

/** One Explore Library shortcut: accent glyph, title and count on a 26 dp card. */
@Composable
private fun ExploreCard(
    icon: ImageVector,
    title: String,
    count: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NacreTheme.colors
    val type = NacreTheme.type
    val haptics = rememberAmHaptics()
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(NacreShape.card))
            .background(colors.bgGrouped)
            .amPressable(
                onClick = {
                    haptics(NacreHaptics.Kind.Press)
                    onClick()
                },
                scaleOnPress = true,
                pressedScale = 0.97f,
            )
            .padding(NacreSpace.l),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.accent,
            modifier = Modifier.size(24.dp),
        )
        Spacer(Modifier.height(NacreSpace.m))
        Text(
            text = title,
            style = type.headline,
            color = colors.label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = count,
            style = type.subhead,
            color = colors.label2,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * The profile / avatar button of the Home top bar: the cover of this month's
 * most played artist when there is one, else a gradient circle with the
 * listener's initial. It sits in a 48 dp touch target and opens Settings.
 */
@Composable
private fun GlassScope.HomeAvatarButton(
    artwork: ImageBitmap?,
    onClick: () -> Unit,
) {
    val colors = NacreTheme.colors
    val type = NacreTheme.type
    val haptics = rememberAmHaptics()
    val label = stringResource(R.string.am_home_avatar)
    Box(
        modifier = Modifier
            .size(NacreSpace.touch)
            .clip(CircleShape)
            .amPressable(
                onClick = {
                    haptics(NacreHaptics.Kind.Press)
                    onClick()
                },
                scaleOnPress = true,
                pressedScale = 0.94f,
            )
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        if (artwork != null) {
            AmArtwork(
                bitmap = artwork,
                modifier = Modifier.size(36.dp),
                cornerRadius = 18.dp,
                showPlaceholderGlyph = false,
            )
        } else {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            listOf(colors.accent, colors.accent.copy(alpha = 0.55f)),
                        ),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = ProfileStore.initial(),
                    style = type.subheadEmphasized,
                    color = colors.accentInk,
                )
            }
        }
    }
}

/** The cover of this month's most played artist, or null when there is no such artist with a song. */
@Composable
private fun rememberHomeAvatar(monthStats: PeriodStats, tracks: List<Track>): ImageBitmap? {
    val topArtist = monthStats.topArtists.firstOrNull()?.name
    val track = remember(tracks, topArtist) {
        topArtist?.takeIf { it.isNotBlank() }?.let { name ->
            tracks.firstOrNull { it.artist.equals(name, ignoreCase = true) }
        }
    }
    return rememberTrackArtwork(track, 128)
}

/** Skeleton placeholders for a cold library scan: the hero and three tiles, pulsing unless Reduce Motion. */
@Composable
private fun HomeSkeleton(modifier: Modifier = Modifier) {
    val colors = NacreTheme.colors
    val reduced = NacreTheme.reducedMotion
    val transition = rememberInfiniteTransition(label = "homeSkeleton")
    val pulse by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "homeSkeletonAlpha",
    )
    val alpha = if (reduced) 0.7f else pulse
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = NacreSpace.screenH)
            .graphicsLayer { this.alpha = alpha },
        verticalArrangement = Arrangement.spacedBy(NacreSpace.l),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(4f / 3f)
                .clip(RoundedCornerShape(NacreShape.card))
                .background(colors.bgGrouped),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(NacreSpace.m)) {
            repeat(3) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(NacreSpace.s),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(NacreShape.artTile))
                            .background(colors.bgGrouped),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.8f)
                            .height(12.dp)
                            .clip(capsuleShape())
                            .background(colors.bgGrouped),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.55f)
                            .height(10.dp)
                            .clip(capsuleShape())
                            .background(colors.bgGrouped),
                    )
                }
            }
        }
    }
}
