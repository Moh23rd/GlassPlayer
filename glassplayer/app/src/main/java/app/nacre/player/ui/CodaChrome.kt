package app.nacre.player.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nacre.player.data.Track
import app.nacre.player.library.formatTime
import app.nacre.player.player.PlayerController
import app.nacre.player.player.swipeNeighbour
import app.nacre.player.ui.glass.Glass
import app.nacre.player.ui.glass.GlassTabBar
import app.nacre.player.ui.glass.GlassTabItem
import app.nacre.player.ui.theme.CodaTheme
import app.nacre.player.ui.theme.CodaType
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
 * cover and title follow the finger inside the pill and the song on that side
 * slides in beside them, while the glass and the two controls stay in place.
 * A short pull springs back; a longer one, or a quick flick, carries the next
 * song into the pill. A song that changes from anywhere else slides in from
 * the side it came from.
 */
@Composable
fun MiniPlayer(player: PlayerController, track: Track, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(50)
    val density = LocalDensity.current
    val view = LocalView.current
    // Width of the part that slides (cover and text), in px.
    var windowPx by remember { mutableIntStateOf(1) }
    // The slide of the cover and text, in px: the finger moves it, and the carry,
    // settle and entrance motions run on it. 0 is at rest.
    val slide = rememberDragMotion()
    // The song the pill showed before this one, so a song that changes from outside
    // the swipe gesture can enter from the side of the queue it came from.
    val shown = remember { ShownTrack(track.id) }
    val swipedTo = remember { mutableStateOf<Long?>(null) }
    val entrance = remember(track.id) {
        val previous = shown.id
        shown.id = track.id
        val queue = player.queue
        when {
            previous == track.id -> 0f
            swipedTo.value == track.id -> 0f
            queue.items.getOrNull(queue.currentIndex - 1)?.id == previous -> windowPx.toFloat()
            queue.items.getOrNull(queue.currentIndex + 1)?.id == previous -> -windowPx.toFloat()
            else -> 0f
        }
    }
    val enter = remember(track.id) { Animatable(entrance) }
    LaunchedEffect(track.id) {
        if (enter.value != 0f) enter.animateTo(0f, tween(CodaMotion.NORMAL, easing = CodaMotion.Ease))
    }
    val queue = player.queue
    val nextTrack = remember(queue, player.repeatMode, player.circularQueue) {
        swipeNeighbour(queue, player.repeatMode, player.circularQueue, forward = true)
    }
    val prevTrack = remember(queue, player.repeatMode, player.circularQueue) {
        swipeNeighbour(queue, player.repeatMode, player.circularQueue, forward = false)
    }
    val settle = spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow, visibilityThreshold = 0.5f)
    val carry = spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium, visibilityThreshold = 0.5f)
    // Same height as the tab bar, with the cover inset equally from the top and bottom
    // and clear of the pill's curve: a 46 dp cover in a 62 dp pill, 8 dp from each edge.
    Glass(
        modifier = modifier
            .fillMaxWidth()
            .height(62.dp)
            .shadow(16.dp, shape, clip = false, ambientColor = Color.Black.copy(alpha = 0.22f), spotColor = Color.Black.copy(alpha = 0.22f))
            .pointerInput(density) {
                val tracker = VelocityTracker()
                detectHorizontalDragGestures(
                    onDragStart = { tracker.resetTracking() },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        tracker.addPosition(change.uptimeMillis, change.position)
                        val width = windowPx.toFloat()
                        val forward = slide.value < 0f || (slide.value == 0f && dragAmount < 0f)
                        val open = swipeNeighbour(player.queue, player.repeatMode, player.circularQueue, forward) != null
                        // A side with no song gives a little and springs back.
                        val limit = if (open) width else width * 0.3f
                        slide.dragBy(if (open) dragAmount else dragAmount * 0.3f, -limit..limit)
                    },
                    onDragEnd = {
                        val velocity = tracker.calculateVelocity().x
                        val distance = slide.value
                        val forward = distance < 0f || (distance == 0f && velocity < 0f)
                        val target = swipeNeighbour(player.queue, player.repeatMode, player.circularQueue, forward)
                        val commitAt = maxOf(windowPx * 0.28f, with(density) { 40.dp.toPx() })
                        val flingAt = with(density) { 480.dp.toPx() }
                        if (target != null && (abs(distance) > commitAt || abs(velocity) > flingAt)) {
                            swipedTo.value = target.id
                            CodaHaptics.gesture(view)
                            slide.launch {
                                // The finger's speed carries into the slide when it points the same way.
                                val kick = if (forward) velocity.coerceAtMost(0f) else velocity.coerceAtLeast(0f)
                                animateTo(if (forward) -windowPx.toFloat() else windowPx.toFloat(), carry, initialVelocity = kick)
                                if (forward) player.next() else player.previousTrack()
                                jumpTo(0f)
                            }
                        } else {
                            slide.launch { animateTo(0f, settle, initialVelocity = velocity) }
                        }
                    },
                    onDragCancel = { slide.launch { animateTo(0f, settle) } },
                )
            }
            .tap(onOpen, onClickLabel = "Open player"),
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(start = 8.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Cover and text slide together inside this window; the pill and the
            // two controls never move.
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clipToBounds()
                    .onSizeChanged { windowPx = it.width.coerceAtLeast(1) },
            ) {
                MiniPlayerSlide(track, offsetX = { slide.value + enter.value })
                nextTrack?.let { MiniPlayerSlide(it, offsetX = { slide.value + enter.value + windowPx }, hidden = true) }
                prevTrack?.let { MiniPlayerSlide(it, offsetX = { slide.value + enter.value - windowPx }, hidden = true) }
            }
            MiniPlayerPlay(player)
            MiniPlayerButton(CodaIcons.Next, contentDescription = "Next song", onClick = { player.next() })
        }
    }
}

/** The last song a MiniPlayer drew; kept across recompositions without causing them. */
private class ShownTrack(var id: Long)

/**
 * One song's cover and text in the sliding window of the mini player. A
 * neighbour waiting off the window is hidden from screen readers.
 */
@Composable
private fun MiniPlayerSlide(track: Track, offsetX: () -> Float, hidden: Boolean = false) {
    val colors = CodaTheme.colors
    val art = rememberTrackArt(track, 128)
    Row(
        modifier = Modifier
            .fillMaxSize()
            .then(if (hidden) Modifier.clearAndSetSemantics {} else Modifier)
            .graphicsLayer { translationX = offsetX() },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ArtworkImage(art, Modifier.size(46.dp), corner = 14.dp, seed = track.album.ifBlank { track.title }, glyph = CodaIcons.MusicNote, glyphSize = 19.dp)
        Column(Modifier.weight(1f)) {
            CodaText(track.title, style = CodaType.CardTitle.copy(fontSize = 15.sp), color = colors.text, maxLines = 1)
            CodaText(track.artist.ifBlank { "Unknown artist" }, style = CodaType.Secondary, color = colors.textSecondary, maxLines = 1)
        }
    }
}

/** The play/pause control of the mini player; it stays still while the songs slide. */
@Composable
private fun MiniPlayerPlay(player: PlayerController) {
    val colors = CodaTheme.colors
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
