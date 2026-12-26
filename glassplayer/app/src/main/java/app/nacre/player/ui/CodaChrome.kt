package app.nacre.player.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nacre.player.data.Track
import app.nacre.player.library.formatTime
import app.nacre.player.player.PlayerController
import app.nacre.player.ui.theme.CodaTheme
import app.nacre.player.ui.theme.CodaType

/** The three bottom tabs. */
enum class CodaTab(val label: String, val icon: ImageVector) {
    Home("Recommended", CodaIcons.Home),
    Explore("Explore", CodaIcons.Explore),
    Library("Library", CodaIcons.Library),
}

/** "artist - album" line under a song title. */
fun trackSubtitle(track: Track): String {
    val artist = track.artist.trim()
    val album = track.album.trim()
    return when {
        artist.isNotEmpty() && album.isNotEmpty() -> "$artist - $album"
        artist.isNotEmpty() -> artist
        else -> album
    }
}

/** Bottom space a scrolling page needs to clear the floating mini player and tab bar. */
@Composable
fun chromeClearance(hasMiniPlayer: Boolean): Dp = (if (hasMiniPlayer) 158.dp else 100.dp) + navigationBarHeight()

/**
 * One song row: optional rank number or cover, title, "artist - album" line and
 * the duration. Used by the home lists, collection pages and search results.
 */
@Composable
fun TrackRow(
    track: Track,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    index: Int? = null,
    showArtwork: Boolean = true,
    dense: Boolean = false,
    subtitle: String? = null,
    isActive: Boolean = false,
    onMore: (() -> Unit)? = null,
) {
    val colors = CodaTheme.colors
    val rowHeight = if (dense) 56.dp else 64.dp
    val artSize = if (dense) 44.dp else 48.dp
    val art = if (showArtwork) rememberTrackArt(track, 160) else null
    Row(
        modifier = modifier.fillMaxWidth().height(rowHeight).tap(onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (index != null) {
            CodaText(
                text = "${index + 1}",
                modifier = Modifier.width(24.dp),
                style = CodaType.Body,
                color = if (isActive) colors.accent else colors.textSecondary,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
        if (showArtwork) {
            ArtworkImage(
                art = art,
                modifier = Modifier.size(artSize),
                corner = 8.dp,
                seed = track.album.ifBlank { track.title },
                glyph = CodaIcons.MusicNote,
                glyphSize = 18.dp,
            )
        }
        Column(Modifier.weight(1f)) {
            CodaText(track.title, style = CodaType.TrackTitle, color = if (isActive) colors.accent else colors.text, maxLines = 1)
            val sub = subtitle ?: trackSubtitle(track)
            if (sub.isNotEmpty()) CodaText(sub, style = CodaType.Secondary, color = colors.textSecondary, maxLines = 1)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            if (onMore != null) {
                Box(Modifier.size(30.dp).clip(CircleShape).tap(onMore), contentAlignment = Alignment.Center) {
                    CodaIcon(CodaIcons.More, colors.textSecondary, size = 18.dp)
                }
            }
            CodaText(formatTime(track.durationMs), style = CodaType.Secondary.copy(fontSize = 13.sp), color = colors.textSecondary, maxLines = 1)
        }
    }
}

/** Floating mini player: cover, title and the three main controls. Tap to open Now Playing. */
@Composable
fun MiniPlayer(player: PlayerController, track: Track, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val colors = CodaTheme.colors
    val art = rememberTrackArt(track, 128)
    val shape = RoundedCornerShape(50)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .shadow(14.dp, shape, clip = false, ambientColor = Color.Black.copy(alpha = 0.25f), spotColor = Color.Black.copy(alpha = 0.25f))
            .clip(shape)
            .background(colors.floatingBar)
            .tap(onOpen)
            .padding(start = 6.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ArtworkImage(art, Modifier.size(44.dp), corner = 10.dp, seed = track.album.ifBlank { track.title }, glyph = CodaIcons.MusicNote, glyphSize = 18.dp)
        Column(Modifier.weight(1f)) {
            CodaText(track.title, style = CodaType.CardTitle.copy(fontSize = 15.sp), maxLines = 1)
            CodaText(track.artist.ifBlank { "Nacre" }, style = CodaType.Secondary.copy(fontSize = 13.sp), color = colors.textSecondary, maxLines = 1)
        }
        MiniPlayerButton(CodaIcons.Previous, onClick = { player.previous() })
        Box(Modifier.size(34.dp).clip(CircleShape).tap { player.togglePlayPause() }, contentAlignment = Alignment.Center) {
            Crossfade(targetState = player.isPlaying, animationSpec = tween(160, easing = CodaMotion.Ease), label = "miniPlay") { playing ->
                CodaIcon(if (playing) CodaIcons.Pause else CodaIcons.Play, colors.text, size = 24.dp)
            }
        }
        MiniPlayerButton(CodaIcons.Next, onClick = { player.next() })
    }
}

@Composable
private fun MiniPlayerButton(icon: ImageVector, onClick: () -> Unit) {
    Box(Modifier.size(34.dp).clip(CircleShape).tap(onClick), contentAlignment = Alignment.Center) {
        CodaIcon(icon, CodaTheme.colors.text, size = 19.dp)
    }
}

/** Floating pill tab bar: a soft highlight pill glides to the selected tab on the GPU. */
@Composable
fun CodaTabBar(current: CodaTab, onSelect: (CodaTab) -> Unit, modifier: Modifier = Modifier) {
    val colors = CodaTheme.colors
    val shape = RoundedCornerShape(34.dp)
    val tabs = CodaTab.entries
    val index by animateFloatAsState(
        targetValue = tabs.indexOf(current).toFloat(),
        animationSpec = CodaMotion.settle(stiffness = 320f),
        label = "tabPill",
    )
    var innerWidth by remember { mutableIntStateOf(0) }
    val tabWidthPx = innerWidth / tabs.size.toFloat()
    val density = LocalDensity.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(62.dp)
            .shadow(14.dp, shape, clip = false, ambientColor = Color.Black.copy(alpha = 0.22f), spotColor = Color.Black.copy(alpha = 0.22f))
            .clip(shape)
            .background(colors.floatingBar),
    ) {
        Box(Modifier.matchParentSize().padding(horizontal = 6.dp).onSizeChanged { innerWidth = it.width }) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .padding(vertical = 6.dp)
                    .width(with(density) { tabWidthPx.toDp() })
                    .graphicsLayer { translationX = index * tabWidthPx }
                    .clip(RoundedCornerShape(26.dp))
                    .background(colors.accentSoft),
            )
        }
        Row(Modifier.matchParentSize().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            tabs.forEach { tab ->
                val selected = tab == current
                val tint by animateColorAsState(
                    targetValue = if (selected) colors.accent else colors.floatingInactive,
                    animationSpec = tween(220, easing = CodaMotion.Ease),
                    label = "tabTint",
                )
                Box(
                    modifier = Modifier.weight(1f).height(50.dp).clip(RoundedCornerShape(26.dp)).tap { onSelect(tab) },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        CodaIcon(tab.icon, tint, size = 22.dp)
                        CodaText(tab.label, style = CodaType.TabLabel, color = tint, maxLines = 1)
                    }
                }
            }
        }
    }
}

/** Bottom chrome stack: mini player above the tab bar. */
@Composable
fun BottomChrome(
    player: PlayerController,
    currentTab: CodaTab,
    onSelectTab: (CodaTab) -> Unit,
    onOpenPlayer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth().navigationBarsPadding().cutoutSidePadding().padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // The mini player rises in on the first song; the old track rides down if the queue is cleared.
        // contentKey: a track change while it is shown updates the text with no new animation.
        AnimatedContent(
            targetState = player.currentTrack,
            contentKey = { it != null },
            transitionSpec = { CodaMotion.riseEnter(fraction = 2f) togetherWith CodaMotion.sinkExit(fraction = 2f) },
            label = "miniPlayer",
        ) { track ->
            if (track != null) MiniPlayer(player, track, onOpenPlayer)
        }
        CodaTabBar(currentTab, onSelectTab, Modifier.padding(horizontal = 4.dp))
    }
}

/** Round back button used in pushed detail pages. */
@Composable
fun BackButton(onBack: () -> Unit, modifier: Modifier = Modifier, background: Color? = null, tint: Color = CodaTheme.colors.accent) {
    Box(
        modifier = modifier.size(38.dp).clip(CircleShape).then(if (background != null) Modifier.background(background) else Modifier).tap(onBack),
        contentAlignment = Alignment.Center,
    ) {
        CodaIcon(CodaIcons.ChevronLeft, tint, size = 26.dp)
    }
}

/** Large page title line (iOS large title) with an optional trailing button. */
@Composable
fun LargeTitle(title: String, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        CodaText(title, style = CodaType.PageTitle, modifier = Modifier.weight(1f), maxLines = 1)
        if (trailing != null) trailing()
    }
}
