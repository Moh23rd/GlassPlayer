package app.nacre.player.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nacre.player.data.Track
import app.nacre.player.library.formatTime
import app.nacre.player.player.PlayerController
import app.nacre.player.ui.glass.Glass
import app.nacre.player.ui.glass.GlassTabBar
import app.nacre.player.ui.glass.GlassTabItem
import app.nacre.player.ui.theme.CodaTheme
import app.nacre.player.ui.theme.CodaType
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

/** The three bottom tabs. */
enum class CodaTab(val label: String, val icon: ImageVector) {
    Home("Home", CodaIcons.Home),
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
fun chromeClearance(hasMiniPlayer: Boolean): Dp = (if (hasMiniPlayer) 160.dp else 100.dp) + navigationBarHeight()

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
                    CodaIcon(CodaIcons.More, colors.textSecondary, size = 18.dp, contentDescription = "More options")
                }
            }
            CodaText(formatTime(track.durationMs), style = CodaType.Secondary, color = colors.textSecondary, maxLines = 1)
        }
    }
}

/**
 * Floating mini player: a pill of clear glass that bends the page behind it,
 * with the cover, title and the two controls (play/pause and next). Tap to open
 * Now Playing. Swipe left for the next song or right for the previous one: the
 * pill follows the finger and either springs back or slides out while the new
 * song slides in.
 */
@Composable
fun MiniPlayer(player: PlayerController, track: Track, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(50)
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val view = LocalView.current
    var widthPx by remember { mutableIntStateOf(1) }
    // Offset in px. The finger moves it directly; the settle and the track-change slides
    // are animations that write it frame by frame.
    var offset by remember { mutableFloatStateOf(0f) }
    var direction by remember { mutableIntStateOf(1) }
    val commitAt = with(density) { 56.dp.toPx() }
    val flingAt = with(density) { 480.dp.toPx() }
    val settle = spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow, visibilityThreshold = 0.5f)
    // One motion at a time: a drag, a settle or a track change cancels the one before it.
    // Drag steps arrive faster than frames, so they set the value directly; a step queued
    // per event could otherwise catch an animation halfway and leave the pill stuck.
    val motionJob = remember { mutableStateOf<Job?>(null) }
    val startMotion: (suspend () -> Unit) -> Unit = { step ->
        motionJob.value?.cancel()
        motionJob.value = scope.launch { step() }
    }
    // Same height as the tab bar, with the cover inset equally from the top and bottom
    // and clear of the pill's curve: a 46 dp cover in a 62 dp pill, 8 dp from each edge.
    Glass(
        modifier = modifier
            .fillMaxWidth()
            .height(62.dp)
            .onSizeChanged { widthPx = it.width.coerceAtLeast(1) }
            .shadow(16.dp, shape, clip = false, ambientColor = Color.Black.copy(alpha = 0.22f), spotColor = Color.Black.copy(alpha = 0.22f))
            .pointerInput(track.id) {
                val tracker = VelocityTracker()
                detectHorizontalDragGestures(
                    onDragStart = { tracker.resetTracking() },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        tracker.addPosition(change.uptimeMillis, change.position)
                        val limit = widthPx * 0.42f
                        motionJob.value?.cancel()
                        offset = (offset + dragAmount).coerceIn(-limit, limit)
                    },
                    onDragEnd = {
                        val velocity = tracker.calculateVelocity().x
                        val dir = if (offset < 0f) 1 else -1
                        if (abs(offset) > commitAt || abs(velocity) > flingAt) {
                            direction = dir
                            CodaHaptics.gesture(view)
                            startMotion {
                                animate(offset, dir * widthPx * 0.5f, animationSpec = tween(CodaMotion.QUICK, easing = CodaMotion.Leave)) { value, _ -> offset = value }
                                if (dir > 0) player.next() else player.previousTrack()
                                offset = -dir * widthPx * 0.14f
                                animate(offset, 0f, animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow)) { value, _ -> offset = value }
                            }
                        } else {
                            startMotion { animate(offset, 0f, animationSpec = settle) { value, _ -> offset = value } }
                        }
                    },
                    onDragCancel = {
                        startMotion { animate(offset, 0f, animationSpec = settle) { value, _ -> offset = value } }
                    },
                )
            }
            .graphicsLayer {
                translationX = offset
                val fraction = abs(offset) / widthPx
                alpha = (1f - fraction * 1.2f).coerceIn(0.3f, 1f)
            }
            .tap(onOpen, onClickLabel = "Open player"),
    ) {
        AnimatedContent(
            targetState = track,
            contentKey = { it.id },
            modifier = Modifier.fillMaxSize(),
            transitionSpec = {
                val forward = direction > 0
                (slideInHorizontally(tween(CodaMotion.NORMAL, easing = CodaMotion.Ease)) { w -> if (forward) w / 2 else -w / 2 } +
                    fadeIn(tween(CodaMotion.NORMAL, easing = CodaMotion.Ease))) togetherWith
                    (slideOutHorizontally(tween(CodaMotion.QUICK, easing = CodaMotion.Leave)) { w -> if (forward) -w / 2 else w / 2 } +
                        fadeOut(tween(CodaMotion.QUICK, easing = CodaMotion.Leave)))
            },
            label = "miniTrack",
        ) { shown ->
            MiniPlayerContent(player, shown)
        }
    }
}

@Composable
private fun MiniPlayerContent(player: PlayerController, track: Track) {
    val colors = CodaTheme.colors
    val art = rememberTrackArt(track, 128)
    Row(
        modifier = Modifier.fillMaxSize().padding(start = 8.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ArtworkImage(art, Modifier.size(46.dp), corner = 14.dp, seed = track.album.ifBlank { track.title }, glyph = CodaIcons.MusicNote, glyphSize = 19.dp)
        Column(Modifier.weight(1f)) {
            CodaText(track.title, style = CodaType.CardTitle.copy(fontSize = 15.sp), color = colors.text, maxLines = 1)
            CodaText(track.artist.ifBlank { "Unknown artist" }, style = CodaType.Secondary, color = colors.textSecondary, maxLines = 1)
        }
        Box(Modifier.size(34.dp).clip(CircleShape).tap({ player.togglePlayPause() }, pressedScale = 0.84f), contentAlignment = Alignment.Center) {
            AnimatedContent(
                targetState = player.isPlaying,
                transitionSpec = {
                    (fadeIn(tween(CodaMotion.QUICK, easing = CodaMotion.Ease)) + scaleIn(tween(CodaMotion.NORMAL, easing = CodaMotion.Ease), initialScale = 0.55f)) togetherWith
                        (fadeOut(tween(100, easing = CodaMotion.Leave)) + scaleOut(tween(CodaMotion.QUICK, easing = CodaMotion.Leave), targetScale = 0.55f))
                },
                label = "miniPlay",
            ) { playing ->
                CodaIcon(
                    if (playing) CodaFilledIcons.Pause else CodaFilledIcons.Play,
                    colors.text,
                    size = 24.dp,
                    contentDescription = if (playing) "Pause" else "Play",
                )
            }
        }
        MiniPlayerButton(CodaIcons.Next, contentDescription = "Next song", onClick = { player.next() })
    }
}

@Composable
private fun MiniPlayerButton(icon: ImageVector, contentDescription: String, onClick: () -> Unit) {
    Box(Modifier.size(34.dp).clip(CircleShape).tap(onClick, pressedScale = 0.8f), contentAlignment = Alignment.Center) {
        CodaIcon(icon, CodaTheme.colors.text, size = 19.dp, contentDescription = contentDescription)
    }
}

/**
 * Floating tab bar, the glass kit's GlassTabBar: the selection lifts into a
 * lens that follows a press and a drag, lands on a tab, and magnifies the
 * icon and word under it.
 */
@Composable
fun CodaTabBar(current: CodaTab, onSelect: (CodaTab) -> Unit, modifier: Modifier = Modifier) {
    val tabs = CodaTab.entries
    val view = LocalView.current
    GlassTabBar(
        items = tabs.map { GlassTabItem(it.label, it.icon) },
        selectedIndex = tabs.indexOf(current).coerceAtLeast(0),
        onSelect = { index ->
            tabs.getOrNull(index)?.let { tab ->
                CodaHaptics.tick(view)
                onSelect(tab)
            }
        },
        modifier = modifier,
    )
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
    // On wide screens the floating chrome stays a comfortable width in the middle of the display.
    Column(
        modifier = modifier.widthIn(max = 560.dp).fillMaxWidth().navigationBarsPadding().cutoutSidePadding().padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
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
        CodaIcon(CodaIcons.ChevronLeft, tint, size = 26.dp, contentDescription = "Back")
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
