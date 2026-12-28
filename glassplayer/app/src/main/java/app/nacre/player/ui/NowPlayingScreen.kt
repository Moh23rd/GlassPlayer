package app.nacre.player.ui

import android.media.AudioManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.lerp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import app.nacre.player.data.Track
import app.nacre.player.library.LibraryCache
import app.nacre.player.library.formatTime
import app.nacre.player.library.withLibraryFacts
import app.nacre.player.library.trackArtistLinks
import app.nacre.player.lyrics.LyricLine
import app.nacre.player.lyrics.Lyrics
import app.nacre.player.lyrics.LyricsParser
import app.nacre.player.lyrics.LyricsSource
import app.nacre.player.player.PlayerController
import app.nacre.player.player.RepeatMode
import app.nacre.player.player.SongSlidePart
import app.nacre.player.system.AudioOutputSession
import app.nacre.player.ui.theme.AlloRound
import app.nacre.player.ui.theme.CodaLikeRed
import app.nacre.player.ui.theme.CodaTheme
import app.nacre.player.ui.theme.CodaType
import app.nacre.player.ui.theme.alloStyle
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class NowPlayingMode { Player, Lyrics, Queue }

/** Full-screen Now Playing layer with the lyrics and queue views on the same blurred backdrop. */
// Allo styles for the lines that change size or weight on their own; built once.
private val ArtistLineStyle = alloStyle(19f, 24f, FontWeight.Normal, tracking = 0.05f, roundness = AlloRound.Body)
// A sung line grows into the active style; the styles differ only in size, so one can blend into the other.
private val LyricActiveStyle = alloStyle(30f, 38f, FontWeight.Bold, tracking = -0.3f, roundness = AlloRound.Title)
private val LyricIdleStyle = alloStyle(25f, 33f, FontWeight.Bold, tracking = -0.2f, roundness = AlloRound.Title)
private val PlainLyricStyle = alloStyle(20f, 29f, FontWeight.SemiBold, tracking = -0.05f, roundness = AlloRound.Title)

@Composable
fun AnimatedVisibilityScope.NowPlayingOverlay(controller: CodaController) {
    val track = controller.player.currentTrack
    var mode by remember { mutableStateOf(NowPlayingMode.Player) }
    if (track == null) {
        LaunchedEffect(Unit) { controller.showNowPlaying = false }
        return
    }
    // The layer rises like a sheet: it slides up from the bottom edge with soft rounded
    // top corners and a light shadow under them, then settles flat into the screen.
    // On the way out it drops away again, and the mini player and tab bar rise back in.
    // The rise curve is shared with the pull-back of an interrupted close, so both keep step.
    val riseSpec = tween<Float>(520, easing = CodaMotion.Ease)
    val sheet = transition.animateFloat(
        transitionSpec = {
            if (targetState == EnterExitState.Visible) riseSpec else tween(360, easing = CodaMotion.Leave)
        },
        label = "nowPlayingSheet",
    ) { state -> if (state == EnterExitState.Visible) 1f else 0f }
    val hapticView = LocalView.current
    val backdropArt = rememberTrackArt(track, 256)
    val coverArt = rememberTrackArt(track, 800)
    val palette = rememberPalette(track)
    // Swipe down anywhere (clear of scrolling lists and sliders) closes Now Playing,
    // or leaves Lyrics or Queue for the player. The layer follows the finger, then
    // falls away with the release speed or springs back to rest.
    // Pull distance in px; the layer moves down by this much.
    val pull = rememberDragMotion()
    // True while the lyrics or queue list sits at its top, so a downward drag there
    // pulls the page instead of scrolling.
    var contentTop by remember { mutableStateOf(true) }
    var pageHeight by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val closeAt = with(density) { 110.dp.toPx() }
    val flingAt = with(density) { 700.dp.toPx() }
    // The layer moves at most one screen height, so a drag can never carry it further.
    val dragBy: (Float) -> Unit = { delta -> pull.dragBy(delta, 0f..pageHeight.toFloat()) }
    // Below the distance: glide back up and rest. Fast flicks close even when short.
    val settleBack: (Float) -> Unit = { velocity ->
        pull.launch {
            animateTo(
                target = 0f,
                spec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow, visibilityThreshold = 0.5f),
                initialVelocity = velocity,
            )
        }
    }
    // Past the distance or flung: run off the bottom edge, then close the layer or
    // bring the player back up from that edge.
    val fallAway: (Float) -> Unit = { velocity ->
        val fromPlayer = mode == NowPlayingMode.Player
        if (fromPlayer) CodaHaptics.gesture(hapticView) else CodaHaptics.tick(hapticView)
        pull.launch {
            animateTo(
                target = pageHeight.toFloat(),
                spec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow, visibilityThreshold = 1f),
                initialVelocity = maxOf(velocity, 0f),
            )
            if (fromPlayer) {
                controller.showNowPlaying = false
            } else {
                // The layer rests off screen; the player page rises back from the bottom edge.
                mode = NowPlayingMode.Player
                animateTo(0f, tween(CodaMotion.SLOW, easing = CodaMotion.Ease))
            }
        }
    }
    val releaseDrag: (Float) -> Unit = { velocity ->
        if (pull.value > closeAt || velocity > flingAt) fallAway(velocity) else settleBack(velocity)
    }
    LaunchedEffect(mode) { contentTop = true }
    // System Back on the lyrics or queue page goes to the player page first, like
    // the Back button there. A sheet on top takes Back for itself.
    BackHandler(enabled = mode != NowPlayingMode.Player && controller.sheet == null) {
        mode = NowPlayingMode.Player
    }
    // Close by a button or Back: stop any motion so the sheet's exit slide carries the
    // layer away cleanly. Reopen during the close: glide the pull back to rest on the rise
    // curve, so the layer moves on from where it was instead of jumping.
    LaunchedEffect(controller.showNowPlaying) {
        if (controller.showNowPlaying) {
            if (pull.value > 0f) pull.launch { animateTo(0f, riseSpec) }
        } else {
            pull.stop()
        }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { pageHeight = it.height }
            .pointerInput(mode) {
                val tracker = VelocityTracker()
                if (mode == NowPlayingMode.Player) {
                    detectVerticalDragGestures(
                        onDragStart = { tracker.resetTracking() },
                        onVerticalDrag = { change, dragAmount ->
                            // Only a downward pull moves the layer; upward drags belong to the content.
                            if (dragAmount > 0f || pull.value > 0f) {
                                change.consume()
                                tracker.addPosition(change.uptimeMillis, change.position)
                                dragBy(dragAmount)
                            }
                        },
                        onDragEnd = {
                            if (pull.value > 0f) releaseDrag(tracker.calculateVelocity().y)
                        },
                        onDragCancel = {
                            // Another gesture took over (for example a system edge swipe): rest again.
                            if (pull.value > 0f) settleBack(0f)
                        },
                    )
                } else {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        var pulling = false
                        var lastY = down.position.y
                        var total = 0f
                        var released = true
                        tracker.resetTracking()
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                // Finger lifted: the lift event carries the last travel, which
                                // matters when the system drops move events on slow frames.
                                if (pulling && change.position.y - lastY > 0f) dragBy(change.position.y - lastY)
                                break
                            }
                            val dy = change.position.y - lastY
                            val dx = change.position.x - down.position.x
                            if (!pulling) {
                                if (abs(dx) > viewConfiguration.touchSlop) {
                                    released = false
                                    break
                                }
                                val moved = change.position.y - down.position.y
                                if (abs(moved) > viewConfiguration.touchSlop) {
                                    if (moved > 0f && contentTop) {
                                        pulling = true
                                        total = moved
                                        lastY = change.position.y
                                        tracker.resetTracking()
                                        tracker.addPosition(change.uptimeMillis, change.position)
                                        dragBy(moved)
                                        change.consume()
                                    } else {
                                        released = false
                                        break
                                    }
                                }
                                continue
                            }
                            if (dy < 0f && total <= 0f) {
                                released = false
                                break
                            }
                            total += dy
                            lastY = change.position.y
                            tracker.addPosition(change.uptimeMillis, change.position)
                            dragBy(dy)
                            change.consume()
                        }
                        if (pulling) releaseDrag(if (released) tracker.calculateVelocity().y else 0f)
                    }
                }
            },
    ) {
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                val rise = sheet.value
                val corner = 28.dp.toPx() * (1f - rise)
                translationY = (1f - rise) * pageHeight + pull.value
                // Rounded top corners and a soft shadow only while the sheet travels.
                // The layer stays clipped whenever it is off its rest pose, so the blurred
                // backdrop always travels inside the sheet and never leaks over the page below.
                shape = RoundedCornerShape(corner)
                clip = corner > 0.5f || pull.value > 0.5f
                shadowElevation = 28.dp.toPx() * (1f - rise)
            },
        ) {
            BlurBackdrop(backdropArt, palette, Modifier.matchParentSize())
            // Player, lyrics and queue cross-fade with a small rise on the GPU.
            AnimatedContent(
                targetState = mode,
                modifier = Modifier.fillMaxSize(),
                transitionSpec = { CodaMotion.modeTransform() },
                label = "npMode",
            ) { current ->
                when (current) {
                    NowPlayingMode.Player -> PlayerBody(
                        controller = controller,
                        track = track,
                        onOpenLyrics = { mode = NowPlayingMode.Lyrics },
                        onOpenQueue = { mode = NowPlayingMode.Queue },
                    )
                    NowPlayingMode.Lyrics -> LyricsBody(
                        controller = controller,
                        track = track,
                        coverArt = coverArt,
                        onBack = { mode = NowPlayingMode.Player },
                        onAtTop = { contentTop = it },
                    )
                    NowPlayingMode.Queue -> QueueBody(
                        controller = controller,
                        onClose = { mode = NowPlayingMode.Player },
                        onAtTop = { contentTop = it },
                    )
                }
            }
        }
    }
}

/**
 * Artist line of Now Playing: the artists sit on one horizontal line, split so a
 * multi-artist tag never mixes names up ("Clara Vale · The Slow Pines · Atlas June").
 * A tap on a single artist opens that artist's page. With more artists a small
 * pop-up lists them, and a tap on one name opens that artist's page.
 */
@Composable
private fun ArtistLinks(
    controller: CodaController,
    track: Track,
    color: Color,
    style: TextStyle,
    modifier: Modifier = Modifier,
) {
    val names = remember(track.id, track.artist, track.title) { trackArtistLinks(track) }
    var chooserOpen by remember(track.id) { mutableStateOf(false) }
    val openArtist: (String) -> Unit = { name ->
        chooserOpen = false
        controller.showNowPlaying = false
        controller.open(CodaDetail.Artist(name))
    }
    Box(modifier) {
        Row(
            modifier = Modifier.clip(RoundedCornerShape(6.dp)).tap {
                if (names.size > 1) chooserOpen = true else openArtist(names.first())
            },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            CodaText(
                text = names.joinToString(" · "),
                style = style.copy(fontWeight = FontWeight.Medium),
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (names.size > 1) {
                CodaIcon(CodaIcons.ChevronRight, color.copy(alpha = 0.75f), size = 16.dp)
            }
        }
        if (chooserOpen) {
            ArtistChooser(names, onPick = openArtist, onDismiss = { chooserOpen = false })
        }
    }
}

/** Small pop-up above (or below) the artist line that lists every artist of the song. */
@Composable
private fun ArtistChooser(names: List<String>, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val gap = with(LocalDensity.current) { 8.dp.roundToPx() }
    val positioner = remember(gap) { ArtistPopupPosition(gap) }
    Popup(
        popupPositionProvider = positioner,
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true),
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = 200.dp, max = 300.dp)
                .shadow(18.dp, RoundedCornerShape(18.dp), clip = false, ambientColor = Color.Black.copy(alpha = 0.5f), spotColor = Color.Black.copy(alpha = 0.5f))
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF23212B))
                .padding(vertical = 6.dp),
        ) {
            CodaText(
                "Go to artist",
                style = CodaType.Caption.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.7.sp),
                color = Color.White.copy(alpha = 0.55f),
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
            )
            names.forEach { name ->
                Row(
                    modifier = Modifier.fillMaxWidth().tap { onPick(name) }.padding(horizontal = 16.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CodaIcon(CodaIcons.User, Color.White.copy(alpha = 0.8f), size = 18.dp)
                    CodaText(
                        name,
                        style = CodaType.Body.copy(fontWeight = FontWeight.Medium),
                        color = Color.White,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

/** Places a pop-up just above the anchor, or below it when there is no room above. */
private class ArtistPopupPosition(private val gap: Int) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val edge = gap * 2
        val maxX = (windowSize.width - popupContentSize.width - edge).coerceAtLeast(edge)
        val x = anchorBounds.left.coerceIn(edge, maxX)
        val above = anchorBounds.top - popupContentSize.height - gap
        val maxY = (windowSize.height - popupContentSize.height - edge).coerceAtLeast(edge)
        val y = if (above >= edge) above else (anchorBounds.bottom + gap).coerceIn(edge, maxY)
        return IntOffset(x, y)
    }
}

/** The grabber at the top of Now Playing, Lyrics and Queue; the layer's drag gesture follows the finger from here. */
@Composable
private fun DragHandle() {
    Box(
        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.width(38.dp).height(5.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.5f)))
    }
}

@Composable
private fun IconTap(icon: ImageVector, contentDescription: String, onClick: () -> Unit, tint: Color, size: Dp = 24.dp) {
    Box(Modifier.size(40.dp).clip(CircleShape).tap(onClick, pressedScale = 0.82f), contentAlignment = Alignment.Center) {
        Image(
            imageVector = icon,
            contentDescription = localizedText(contentDescription),
            modifier = Modifier.size(size),
            colorFilter = ColorFilter.tint(tint),
        )
    }
}

/** The heart button: like red, with a short pop each time it is tapped. */
@Composable
private fun LikeTap(liked: Boolean, onClick: () -> Unit, iconSize: Dp = 24.dp) {
    val pop = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val tint by animateColorAsState(
        targetValue = if (liked) CodaLikeRed else Color.White,
        animationSpec = tween(220, easing = CodaMotion.Ease),
        label = "likeTint",
    )
    Box(
        modifier = Modifier.size(40.dp).clip(CircleShape).tap(
            onClick = {
                onClick()
                scope.launch {
                    pop.snapTo(0.76f)
                    pop.animateTo(1f, spring(dampingRatio = 0.38f, stiffness = 540f))
                }
            },
            pressedScale = 0.86f,
        ),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            imageVector = if (liked) CodaFilledIcons.Heart else CodaIcons.Heart,
            contentDescription = localizedText(if (liked) "Remove from Liked Songs" else "Add to Liked Songs"),
            modifier = Modifier.size(iconSize).graphicsLayer { scaleX = pop.value; scaleY = pop.value },
            colorFilter = ColorFilter.tint(tint),
        )
    }
}

/**
 * Cover with the swipe song gesture: drag left for the next song, right for the
 * previous one. The covers slide inside a fixed window: the cover of the song
 * on that side waits beside the current one and lands in place on release,
 * while the window and its shadow stay still. A short pull springs back.
 */
@Composable
private fun ArtworkCarousel(player: PlayerController, track: Track, swipe: SongSwipe, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(22.dp)
    // While the music is paused the cover rests a little smaller; it grows back when the music plays.
    val restScale by animateFloatAsState(
        targetValue = if (player.isPlaying) 1f else 0.90f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 300f, visibilityThreshold = 0.001f),
        label = "artworkRest",
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .graphicsLayer {
                scaleX = restScale
                scaleY = restScale
            }
            .shadow(24.dp, shape, clip = false, ambientColor = Color.Black.copy(alpha = 0.5f), spotColor = Color.Black.copy(alpha = 0.5f))
            .clip(shape)
            .onSizeChanged { swipe.windowPx = it.width.coerceAtLeast(1) }
            .songSwipe(swipe, player),
    ) {
        ArtworkSlide(track, offsetX = { swipe.offset }, description = "Cover art for ${track.title}")
        swipe.next?.let { ArtworkSlide(it, offsetX = { swipe.offset + swipe.windowPx }, hidden = true) }
        swipe.prev?.let { ArtworkSlide(it, offsetX = { swipe.offset - swipe.windowPx }, hidden = true) }
    }
}

/** One song's cover in the sliding window of the Now Playing carousel. */
@Composable
private fun ArtworkSlide(track: Track, offsetX: () -> Float, hidden: Boolean = false, description: String? = null) {
    val slide = Modifier.fillMaxSize().songSlide(offsetX, hidden)
    ArtworkImage(
        art = rememberTrackArt(track, 800),
        modifier = if (hidden || description == null) slide else slide.semantics { contentDescription = description },
        corner = 22.dp,
        seed = track.album.ifBlank { track.title },
        glyph = CodaIcons.MusicNote,
        glyphSize = 72.dp,
    )
}

/**
 * The main Now Playing page: cover, title row, progress, transport, volume and the
 * bottom links. Tall screens keep one column with the cover on top; landscape phones
 * and tablets put the cover on the left and the controls on the right. A short screen
 * scales the cover down so every control still fits above the bottom bar.
 */
@Composable
private fun PlayerBody(
    controller: CodaController,
    track: Track,
    onOpenLyrics: () -> Unit,
    onOpenQueue: () -> Unit,
) {
    // One swipe drives the cover and the title line together.
    val swipe = rememberSongSwipe(controller.player, track.id, SongSlidePart.NowPlaying)
    BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding()) {
        val twoPane = maxWidth > maxHeight * 1.05f || maxWidth >= 720.dp
        if (twoPane) {
            val paneWidth = ((maxWidth - 72.dp) / 2).coerceAtLeast(120.dp)
            val paneHeight = (maxHeight - navigationBarHeight() - 16.dp).coerceAtLeast(140.dp)
            PlayerWide(controller, track, swipe, onOpenLyrics, onOpenQueue, paneWidth, paneHeight)
        } else {
            // The cover takes what is left above and below the fixed controls.
            val artMax = (maxHeight - 320.dp - navigationBarHeight()).coerceIn(140.dp, (maxWidth - 48.dp).coerceAtLeast(140.dp))
            PlayerTall(controller, track, swipe, onOpenLyrics, onOpenQueue, artMax)
        }
    }
}

@Composable
private fun PlayerTall(
    controller: CodaController,
    track: Track,
    swipe: SongSwipe,
    onOpenLyrics: () -> Unit,
    onOpenQueue: () -> Unit,
    artMax: Dp,
) {
    val player = controller.player
    Column(Modifier.fillMaxSize()) {
        // The drag handle is no control for screen readers, so the page has a
        // labelled Close button in the same top band.
        Box(Modifier.fillMaxWidth()) {
            DragHandle()
            CircleButton(
                icon = CodaIcons.Close,
                onClick = { controller.showNowPlaying = false },
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 14.dp),
                contentDescription = "Close player",
                background = Color.White.copy(alpha = 0.16f),
                tint = Color.White,
                size = 36.dp,
                iconSize = 18.dp,
            )
        }
        Column(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 24.dp)) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                ArtworkCarousel(player, track, swipe, Modifier.padding(top = 4.dp).widthIn(max = artMax))
            }
            Spacer(Modifier.height(16.dp))
            PlayerTitleRow(controller, track, swipe)
            Spacer(Modifier.height(10.dp))
            ProgressSection(player, track, qualityLabel(track))
            Spacer(Modifier.weight(1f))
            TransportRow(player)
            Spacer(Modifier.weight(1f))
            VolumeRow()
            Spacer(Modifier.height(12.dp))
        }
        // Output pill: the active audio output; tap it to pick another one.
        Box(
            Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.38f))))
                .navigationBarsPadding(),
        ) {
            OutputRow(controller, onOpenQueue, onOpenLyrics, Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 6.dp))
        }
    }
}

@Composable
private fun PlayerWide(
    controller: CodaController,
    track: Track,
    swipe: SongSwipe,
    onOpenLyrics: () -> Unit,
    onOpenQueue: () -> Unit,
    paneWidth: Dp,
    paneHeight: Dp,
) {
    val player = controller.player
    // As tall as the pane allows, never wider than the pane, with a calm cap on big tablets.
    val cover = minOf(paneWidth - 4.dp, paneHeight, 460.dp).coerceAtLeast(120.dp)
    Column(Modifier.fillMaxSize()) {
        // The two panes sit in the middle of the screen. On tall tablets their block keeps
        // a calm height instead of stretching the controls to the top and bottom edges.
        Box(Modifier.fillMaxWidth().weight(1f).cutoutSidePadding(), contentAlignment = Alignment.Center) {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(max = 560.dp).padding(horizontal = 24.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    ArtworkCarousel(player, track, swipe, Modifier.widthIn(max = cover))
                }
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    PlayerTitleRow(controller, track, swipe, showClose = true)
                    Spacer(Modifier.height(10.dp))
                    ProgressSection(player, track, qualityLabel(track))
                    Spacer(Modifier.weight(1f))
                    TransportRow(player)
                    Spacer(Modifier.weight(1f))
                    VolumeRow()
                    Spacer(Modifier.height(14.dp))
                    OutputRow(controller, onOpenQueue, onOpenLyrics)
                }
            }
        }
        Spacer(Modifier.navigationBarsPadding())
    }
}

/**
 * Title, artist links, like and more; the wide layout carries the Close button in
 * this row. The title and artist line slide with the cover swipe; the like, more
 * and Close buttons stay in place.
 */
@Composable
private fun PlayerTitleRow(controller: CodaController, track: Track, swipe: SongSwipe, showClose: Boolean = false) {
    val liked = track.id in controller.liked
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        // The title window is narrower than the cover, so its slide is scaled to its
        // own width on every frame: the neighbours land in place when the cover does,
        // and a window built fresh uses its real width from the first frame.
        var titleWindowPx by remember { mutableIntStateOf(1) }
        val share: () -> Float = { titleWindowPx.toFloat() / swipe.windowPx.coerceAtLeast(1) }
        Box(
            modifier = Modifier
                .weight(1f)
                .padding(end = 4.dp)
                .clipToBounds()
                .onSizeChanged { titleWindowPx = it.width.coerceAtLeast(1) },
        ) {
            TitleSlide(controller, track, offsetX = { swipe.offset * share() })
            swipe.next?.let { TitleSlide(controller, it, offsetX = { swipe.offset * share() + titleWindowPx }, hidden = true) }
            swipe.prev?.let { TitleSlide(controller, it, offsetX = { swipe.offset * share() - titleWindowPx }, hidden = true) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            LikeTap(liked = liked, onClick = { controller.toggleLike(track) })
            IconTap(CodaIcons.More, contentDescription = "More options", onClick = { controller.sheet = CodaSheetState.NowPlayingMore(track) }, tint = Color.White)
            if (showClose) {
                CircleButton(
                    icon = CodaIcons.Close,
                    onClick = { controller.showNowPlaying = false },
                    modifier = Modifier.padding(start = 6.dp),
                    contentDescription = "Close player",
                    background = Color.White.copy(alpha = 0.16f),
                    tint = Color.White,
                    size = 36.dp,
                    iconSize = 18.dp,
                )
            }
        }
    }
}

/** One song's title and artist line in the sliding window of the title row. */
@Composable
private fun TitleSlide(controller: CodaController, track: Track, offsetX: () -> Float, hidden: Boolean = false) {
    Column(modifier = Modifier.fillMaxWidth().songSlide(offsetX, hidden)) {
        CodaText(track.title, style = CodaType.SectionTitle, color = Color.White, maxLines = 1)
        ArtistLinks(
            controller = controller,
            track = track,
            color = Color.White.copy(alpha = 0.86f),
            style = ArtistLineStyle,
        )
    }
}

/** Output pill and the Queue and Lyrics links. */
@Composable
private fun OutputRow(controller: CodaController, onOpenQueue: () -> Unit, onOpenLyrics: () -> Unit, modifier: Modifier = Modifier) {
    val output by AudioOutputSession.state.collectAsState()
    val outputName = output.active?.name ?: "This phone"
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(Color.White.copy(alpha = 0.12f))
                .tap { controller.sheet = CodaSheetState.AudioOutput }
                .padding(start = 12.dp, end = 9.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CodaIcon(CodaIcons.Device, Color.White, size = 18.dp)
            Spacer(Modifier.width(7.dp))
            CodaText(
                outputName,
                style = CodaType.Secondary.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
                color = Color.White.copy(alpha = 0.95f),
                maxLines = 1,
                modifier = Modifier.widthIn(max = 190.dp),
            )
            Spacer(Modifier.width(3.dp))
            CodaIcon(CodaIcons.ChevronRight, Color.White.copy(alpha = 0.7f), size = 15.dp)
        }
        Spacer(Modifier.weight(1f))
        IconTap(CodaIcons.Queue, contentDescription = "Queue", onClick = onOpenQueue, tint = Color.White)
        Spacer(Modifier.width(4.dp))
        IconTap(CodaIcons.Lyrics, contentDescription = "Lyrics", onClick = onOpenLyrics, tint = Color.White)
    }
}

/**
 * Progress bar, elapsed and remaining time and the quality badge. Only this small
 * part reads the position tick, so the rest of the player does not redraw every 250 ms.
 */
@Composable
private fun ProgressSection(player: PlayerController, track: Track, quality: String) {
    val duration = player.durationMs
    val position = player.positionMs
    var scrub by remember(track.id) { mutableStateOf<Float?>(null) }
    val fraction = scrub ?: if (duration > 0L) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
    Column(Modifier.fillMaxWidth()) {
        ProgressSlider(
            fraction = fraction,
            scrubbing = scrub != null,
            valueText = "${formatTime(scrub?.let { (it * duration).toLong() } ?: position)} / ${formatTime(duration)}",
            onValueChange = { scrub = it },
            onValueChangeFinished = {
                scrub?.let { player.seekToFraction(it) }
                scrub = null
            },
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            CodaText(
                formatTime(scrub?.let { (it * duration).toLong() } ?: position),
                style = CodaType.Secondary,
                color = Color.White.copy(alpha = 0.8f),
            )
            Spacer(Modifier.weight(1f))
            OutlinedBadge(quality)
            Spacer(Modifier.weight(1f))
            CodaText(
                "-" + formatTime((duration - position).coerceAtLeast(0L)),
                style = CodaType.Secondary,
                color = Color.White.copy(alpha = 0.8f),
            )
        }
    }
}

/**
 * Progress bar: glides between the position updates so it never jumps, and
 * follows the finger at once while the user drags. Only this small composable
 * reads the animated value; its Canvas redraw is drawn by the GPU.
 */
@Composable
private fun ProgressSlider(fraction: Float, scrubbing: Boolean, valueText: String, onValueChange: (Float) -> Unit, onValueChangeFinished: () -> Unit) {
    val shown by animateFloatAsState(
        targetValue = fraction,
        animationSpec = if (scrubbing) snap() else tween(250, easing = LinearEasing),
        label = "progress",
    )
    CodaSlider(
        value = shown,
        onValueChange = onValueChange,
        onValueChangeFinished = onValueChangeFinished,
        activeColor = Color.White,
        inactiveColor = Color.White.copy(alpha = 0.30f),
        height = 22.dp,
        trackHeight = 5.dp,
        label = "Playback position",
        valueText = valueText,
    )
}

@Composable
private fun TransportRow(player: PlayerController) {
    val shuffleOn = player.queue.shuffled
    val repeat = player.repeatMode
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        TransportToggle(CodaIcons.Shuffle, contentDescription = "Shuffle", active = shuffleOn, onClick = { player.setShuffle(!shuffleOn) })
        TransportButton(CodaFilledIcons.Previous, contentDescription = "Previous song", onClick = { player.previous() }, size = 34.dp)
        PlayPauseButton(player)
        TransportButton(CodaFilledIcons.Next, contentDescription = "Next song", onClick = { player.next() }, size = 34.dp)
        TransportToggle(
            icon = if (repeat == RepeatMode.One) CodaIcons.RepeatOne else CodaIcons.Repeat,
            contentDescription = if (repeat == RepeatMode.One) "Repeat one" else "Repeat",
            active = repeat != RepeatMode.Off,
            onClick = { player.cycleRepeat() },
        )
    }
}

/** Play/pause: the icon swaps with a short spring so the button never looks frozen. */
@Composable
private fun PlayPauseButton(player: PlayerController) {
    Box(Modifier.size(66.dp).clip(CircleShape).tap({ player.togglePlayPause() }, pressedScale = 0.86f), contentAlignment = Alignment.Center) {
        AnimatedContent(
            targetState = player.isPlaying,
            transitionSpec = {
                (fadeIn(tween(CodaMotion.QUICK, easing = CodaMotion.Ease)) +
                    scaleIn(spring(dampingRatio = 0.5f, stiffness = 520f), initialScale = 0.55f)) togetherWith
                    (fadeOut(tween(110, easing = CodaMotion.Leave)) +
                        scaleOut(tween(CodaMotion.QUICK, easing = CodaMotion.Leave), targetScale = 0.55f))
            },
            label = "playPause",
        ) { playing ->
            Image(
                imageVector = if (playing) CodaFilledIcons.Pause else CodaFilledIcons.Play,
                contentDescription = localizedText(if (playing) "Pause" else "Play"),
                modifier = Modifier.size(46.dp),
                colorFilter = ColorFilter.tint(Color.White),
            )
        }
    }
}

@Composable
private fun TransportButton(icon: ImageVector, contentDescription: String, onClick: () -> Unit, size: Dp) {
    Box(Modifier.size(54.dp).clip(CircleShape).tap(onClick, pressedScale = 0.8f), contentAlignment = Alignment.Center) {
        Image(imageVector = icon, contentDescription = localizedText(contentDescription), modifier = Modifier.size(size), colorFilter = ColorFilter.tint(Color.White))
    }
}

@Composable
private fun TransportToggle(icon: ImageVector, contentDescription: String, active: Boolean, onClick: () -> Unit) {
    val fill by animateColorAsState(
        targetValue = if (active) Color.White.copy(alpha = 0.18f) else Color.Transparent,
        animationSpec = tween(200, easing = CodaMotion.Ease),
        label = "toggleFill",
    )
    val tint by animateColorAsState(
        targetValue = if (active) Color.White else Color.White.copy(alpha = 0.85f),
        animationSpec = tween(200, easing = CodaMotion.Ease),
        label = "toggleTint",
    )
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(fill)
            .tap(onClick, pressedScale = 0.84f)
            // Screen readers announce whether the toggle is on.
            .semantics { toggleableState = if (active) ToggleableState.On else ToggleableState.Off },
        contentAlignment = Alignment.Center,
    ) {
        Image(
            imageVector = icon,
            contentDescription = localizedText(contentDescription),
            modifier = Modifier.size(22.dp),
            colorFilter = ColorFilter.tint(tint),
        )
    }
}

@Composable
private fun VolumeRow() {
    val context = LocalContext.current
    val audio = remember { context.getSystemService(AudioManager::class.java) }
    val max = remember { (audio?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 1).coerceAtLeast(1) }
    var volume by remember { mutableIntStateOf(audio?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0) }
    val fraction = (volume.toFloat() / max).coerceIn(0f, 1f)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        CodaIcon(CodaIcons.VolumeLow, Color.White.copy(alpha = 0.9f), size = 20.dp)
        CodaSlider(
            value = fraction,
            onValueChange = { f ->
                val v = (f * max).roundToInt().coerceIn(0, max)
                if (audio != null) runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0) }
                volume = v
            },
            modifier = Modifier.weight(1f),
            activeColor = Color.White,
            inactiveColor = Color.White.copy(alpha = 0.30f),
            height = 24.dp,
            trackHeight = 5.dp,
            label = "Volume",
            valueText = "${(fraction * 100).roundToInt()}%",
        )
        CodaIcon(CodaIcons.VolumeHigh, Color.White.copy(alpha = 0.9f), size = 20.dp)
    }
}

/** Lyrics page: small header with the song facts, then the big scrolling lines. */
@Composable
private fun LyricsBody(controller: CodaController, track: Track, coverArt: ImageBitmap?, onBack: () -> Unit, onAtTop: (Boolean) -> Unit) {
    val player = controller.player
    val liked = track.id in controller.liked
    var lyrics by remember(track.id) { mutableStateOf<Lyrics?>(null) }
    var loaded by remember(track.id) { mutableStateOf(false) }
    LaunchedEffect(track.id) {
        loaded = false
        lyrics = LyricsSource.load(controller.context, track)
        loaded = true
    }
    val current = lyrics
    val syncedState = rememberLazyListState()
    val plainScroll = rememberScrollState()
    val syncedTop = remember(syncedState) { derivedStateOf { !syncedState.canScrollBackward } }
    val plainTop = remember(plainScroll) { derivedStateOf { plainScroll.value == 0 } }
    val synced = current?.synced == true
    val atTop by remember(synced, syncedTop, plainTop) { derivedStateOf { if (synced) syncedTop.value else plainTop.value } }
    LaunchedEffect(atTop) { onAtTop(atTop) }
    // The lines fade up when they arrive instead of popping in.
    val reveal = remember(track.id) { Animatable(0f) }
    LaunchedEffect(track.id, current) {
        if (current != null) {
            reveal.snapTo(0f)
            reveal.animateTo(1f, tween(440, easing = CodaMotion.Ease))
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val compact = maxHeight < 480.dp
        val topPad = statusBarHeight() + if (compact) 74.dp else 108.dp
        val nav = navigationBarHeight()
        // On wide displays the lines keep a comfortable reading measure in the middle.
        val side = ((maxWidth - 680.dp) / 2).coerceAtLeast(if (compact) 20.dp else 24.dp)
        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    // Loading and empty states show at once; loaded lines rise in softly.
                    val shown = if (current != null) reveal.value else 1f
                    alpha = shown
                    translationY = (1f - shown) * 16.dp.toPx()
                },
            ) {
                when {
                    current == null && !loaded -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CodaText("Loading lyrics…", style = CodaType.Body, color = Color.White.copy(alpha = 0.6f))
                    }
                    current == null || current.lines.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CodaText("No lyrics for this song", style = CodaType.CardTitle, color = Color.White.copy(alpha = 0.75f))
                    }
                    current.synced -> {
                        val scrolled = syncedState.firstVisibleItemIndex > 0 || syncedState.firstVisibleItemScrollOffset > 0
                        ScrollEdgeBlur(visible = scrolled, bandHeight = topPad + 16.dp, modifier = Modifier.fillMaxSize(), tint = Color.Transparent) {
                            SyncedLyrics(
                                lyrics = current,
                                player = player,
                                state = syncedState,
                                topPad = topPad,
                                bottomPad = (if (compact) 160.dp else 240.dp) + nav,
                                sidePad = side,
                                compact = compact,
                                onSeek = { player.seekTo(it) },
                            )
                        }
                    }
                    else -> ScrollEdgeBlur(visible = plainScroll.value > 0, bandHeight = topPad + 16.dp, modifier = Modifier.fillMaxSize(), tint = Color.Transparent) {
                        PlainLyrics(current.lines, plainScroll, topPad, 120.dp + nav, side, compact)
                    }
                }
            }
            // Bottom fade: lines dissolve before the system navigation bar.
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(72.dp + nav).background(
                    Brush.verticalGradient(0f to Color.Transparent, 0.5f to Color.Black.copy(alpha = 0.20f), 1f to Color.Black.copy(alpha = 0.52f)),
                ),
            )
            // Header keeps a soft dark scrim so the title stays clear over scrolling lines.
            Column(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.90f),
                            0.85f to Color.Black.copy(alpha = 0.82f),
                            1f to Color.Transparent,
                        ),
                    )
                    .statusBarsPadding()
                    .padding(bottom = if (compact) 12.dp else 20.dp),
            ) {
                // The drag handle is no control for screen readers, so the header has
                // a labelled Back button in the same top band, like the Queue page.
                if (!compact) {
                    Box(Modifier.fillMaxWidth()) {
                        DragHandle()
                        CircleButton(
                            icon = CodaIcons.Close,
                            onClick = onBack,
                            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 14.dp),
                            contentDescription = "Back",
                            background = Color.White.copy(alpha = 0.16f),
                            tint = Color.White,
                            size = 36.dp,
                            iconSize = 18.dp,
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 10.dp, top = if (compact) 10.dp else 2.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // Tap the cover at the top to go back to the player page.
                    val coverBackLabel = localizedText("Back to player")
                    Box(
                        modifier = Modifier
                            .size(if (compact) 44.dp else 60.dp)
                            .clip(RoundedCornerShape(13.dp))
                            // The cover has no text, so its description names the button; no second click label.
                            .tap(onBack, pressedScale = 0.92f)
                            .semantics { contentDescription = coverBackLabel },
                    ) {
                        ArtworkImage(
                            coverArt,
                            Modifier.fillMaxSize(),
                            corner = 13.dp,
                            seed = track.album.ifBlank { track.title },
                            glyph = CodaIcons.MusicNote,
                            glyphSize = 22.dp,
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        CodaText(track.title, style = CodaType.CardTitle.copy(fontSize = 17.sp), color = Color.White, maxLines = 1)
                        ArtistLinks(
                            controller = controller,
                            track = track,
                            color = Color.White.copy(alpha = 0.82f),
                            style = CodaType.Secondary.copy(fontSize = 15.sp),
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LikeTap(liked = liked, onClick = { controller.toggleLike(track) }, iconSize = 22.dp)
                        IconTap(CodaIcons.More, contentDescription = "More options", onClick = { controller.sheet = CodaSheetState.NowPlayingMore(track) }, tint = Color.White)
                        if (compact) {
                            Spacer(Modifier.width(2.dp))
                            CircleButton(
                                icon = CodaIcons.Close,
                                onClick = onBack,
                                contentDescription = "Back",
                                background = Color.White.copy(alpha = 0.16f),
                                tint = Color.White,
                                size = 36.dp,
                                iconSize = 18.dp,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SyncedLyrics(
    lyrics: Lyrics,
    player: PlayerController,
    state: LazyListState,
    topPad: Dp,
    bottomPad: Dp,
    sidePad: Dp,
    compact: Boolean,
    onSeek: (Long) -> Unit,
) {
    val lines = lyrics.lines
    // Only the active line index is state here, so the page redraws when the line changes, not on every tick.
    val activeState = remember(lines, player) { derivedStateOf { LyricsParser.activeLineIndex(lines, player.positionMs) } }
    val active = activeState.value
    LaunchedEffect(active) {
        if (active != null && lines.isNotEmpty()) {
            // Keep the line being sung in the upper part of the page, with the next lines in view below it.
            val target = (active - if (compact) 1 else 2).coerceIn(0, lines.size - 1)
            state.animateScrollToItem(target)
        }
    }
    LazyColumn(
        state = state,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = topPad + if (compact) 18.dp else 40.dp, bottom = bottomPad, start = sidePad, end = sidePad),
        verticalArrangement = Arrangement.spacedBy(if (compact) 12.dp else 16.dp),
    ) {
        itemsIndexed(lines) { index, line ->
            val distance = if (active == null) 99 else abs(index - active)
            SyncedLyricLine(line = line, active = index == active, distance = distance, onSeek = onSeek)
        }
    }
}

/**
 * One synced line. The line being sung grows into the larger bold style, brightens
 * and picks up a soft glow; the line that was just sung settles back. Size, glow
 * and brightness move on the same calm curve, so the page breathes with the song.
 * A tap on any line seeks the song to that line.
 */
@Composable
private fun SyncedLyricLine(line: LyricLine, active: Boolean, distance: Int, onSeek: (Long) -> Unit) {
    val targetAlpha = when {
        active -> 1f
        distance == 1 -> 0.50f
        distance == 2 -> 0.30f
        distance == 3 -> 0.20f
        else -> 0.14f
    }
    val emphasis by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = tween(if (active) 460 else 380, easing = CodaMotion.Ease),
        label = "lyricGrow",
    )
    val alpha by animateFloatAsState(targetAlpha, tween(if (active) 420 else 360, easing = CodaMotion.Ease), label = "lyricAlpha")
    val baseStyle = lerp(LyricIdleStyle, LyricActiveStyle, emphasis)
    val style = if (emphasis > 0.01f) {
        baseStyle.copy(shadow = Shadow(Color.White.copy(alpha = 0.22f * emphasis), Offset.Zero, blurRadius = 16f))
    } else {
        baseStyle
    }
    CodaText(
        text = line.text.ifBlank { " " },
        style = style,
        color = Color.White.copy(alpha = alpha),
        // No clip: the soft glow of a growing line must be free to spread past the text box.
        modifier = Modifier
            .fillMaxWidth()
            .then(if (line.timeMs != null) Modifier.tap(onClick = { onSeek(line.timeMs) }, pressedScale = 0.985f) else Modifier),
    )
}

@Composable
private fun PlainLyrics(lines: List<LyricLine>, scroll: ScrollState, topPad: Dp, bottomPad: Dp, sidePad: Dp, compact: Boolean) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(start = sidePad, end = sidePad, top = topPad + if (compact) 14.dp else 16.dp, bottom = bottomPad),
        verticalArrangement = Arrangement.spacedBy(if (compact) 12.dp else 15.dp),
    ) {
        lines.forEach { line ->
            CodaText(
                line.text,
                style = PlainLyricStyle,
                color = Color.White.copy(alpha = 0.88f),
            )
        }
    }
}

/** Shape of a queue row: its fill, its clip and the shadow of a row lifted by a drag. */
private val QueueRowShape = RoundedCornerShape(14.dp)

/** A queue row as the queue page shows it: the song, a stable key for the move animations and whether it plays now. */
private class QueueEntry(val track: Track, val key: Long, val active: Boolean)

/**
 * Drag-to-reorder state of the queue page. While a drag runs the rows move in
 * [entries] at once, so the list follows the finger without waiting for the
 * player; the player's queue takes the new order when the finger lifts. The
 * held row stays under the finger: [fingerY] is where the finger holds the
 * row's middle, and the row's offset from its slot is taken again whenever the
 * list reorders, scrolls or lays out.
 */
@Stable
private class QueueReorderState(
    private val entries: SnapshotStateList<QueueEntry>,
    private val listState: LazyListState,
    private val onStep: () -> Unit,
    private val onDrop: (from: Int, to: Int) -> Unit,
) {
    /** Key of the row held by the finger, or null when no drag runs. */
    var draggingKey by mutableStateOf<Long?>(null)
        private set

    /** Vertical offset of the held row from its slot, in px. */
    var dragOffset by mutableFloatStateOf(0f)
        private set

    /** Index of the held row in [entries]; it changes as the row passes its neighbours. */
    var dragIndex by mutableIntStateOf(-1)
        private set

    /** Where the finger holds the row, in the list viewport: the row's middle in px. */
    var fingerY by mutableFloatStateOf(0f)
        private set

    private var fromIndex = -1

    // LazyColumn rows start at index 1: index 0 is the "NOW PLAYING" header.
    private fun slotOf(index: Int): LazyListItemInfo? =
        listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index + 1 }

    /** Starts dragging the row with [key]. */
    fun start(key: Long) {
        val index = entries.indexOfFirst { it.key == key }
        val slot = slotOf(index) ?: return
        fromIndex = index
        dragIndex = index
        draggingKey = key
        fingerY = slot.offset + slot.size / 2f
        dragOffset = 0f
    }

    /** Moves the finger by [dy] px. */
    fun drag(dy: Float) {
        if (draggingKey == null) return
        fingerY += dy
        followSlot()
        passNeighbours()
    }

    /** Puts the row back under the finger after the list scrolled or changed its layout. */
    fun followSlot() {
        if (draggingKey == null) return
        val slot = slotOf(dragIndex) ?: return
        dragOffset = fingerY - (slot.offset + slot.size / 2f)
    }

    /** Moves the held row past its neighbours when its middle passes theirs. */
    fun passNeighbours() {
        if (draggingKey == null) return
        val rows = listState.layoutInfo.visibleItemsInfo.filter { it.index > 0 }
        if (rows.isEmpty()) return
        val center = fingerY
        val target = rows.firstOrNull { center >= it.offset && center < it.offset + it.size }
            ?: if (center < rows.first().offset) rows.first() else rows.last()
        val targetIndex = (target.index - 1).coerceIn(0, entries.lastIndex)
        if (targetIndex == dragIndex) return
        entries.add(targetIndex, entries.removeAt(dragIndex))
        dragIndex = targetIndex
        onStep()
    }

    /**
     * Lifts the finger. The queue takes the new order at once when the row moved;
     * a cancelled drag keeps the order shown as well.
     */
    fun finish() {
        val key = draggingKey
        val from = fromIndex
        val to = dragIndex
        draggingKey = null
        dragOffset = 0f
        dragIndex = -1
        fromIndex = -1
        if (key != null && from >= 0 && to >= 0 && from != to) onDrop(from, to)
    }

    /** Moves the row with [key] by [direction] places (-1 up, +1 down), for the screen-reader actions. */
    fun move(key: Long, direction: Int) {
        if (draggingKey != null) return
        val from = entries.indexOfFirst { it.key == key }
        val to = from + direction
        if (from !in entries.indices || to !in entries.indices) return
        entries.add(to, entries.removeAt(from))
        onDrop(from, to)
    }
}

/** Queue page: the playing song and everything after it, on the same blurred backdrop. */
@Composable
private fun QueueBody(controller: CodaController, onClose: () -> Unit, onAtTop: (Boolean) -> Unit) {
    val player = controller.player
    val queue = player.queue
    val nav = navigationBarHeight()
    val state = rememberLazyListState()
    val view = LocalView.current
    val density = LocalDensity.current
    val atTop by remember(state) { derivedStateOf { !state.canScrollBackward } }
    // The rows as shown. A drag moves them here at once, so the list follows the finger
    // without waiting for the player; the player's queue takes the new order on drop.
    val entries = remember(queue.items, queue.currentIndex) {
        mutableStateListOf<QueueEntry>().apply {
            queue.items.forEachIndexed { index, track ->
                add(QueueEntry(track, key = index.toLong(), active = index == queue.currentIndex))
            }
        }
    }
    val reorder = remember(entries) {
        QueueReorderState(
            entries = entries,
            listState = state,
            onStep = { CodaHaptics.step(view) },
            onDrop = { from, to -> player.moveQueueItem(from, to) },
        )
    }
    // A held row handle keeps the page from pulling down: the drag belongs to the row.
    // The hold is told to the page at once on the touch down, before the move that starts
    // the drag, so the pull gesture never takes the drag over.
    var handleHeld by remember { mutableStateOf(false) }
    LaunchedEffect(atTop, handleHeld) { if (!handleHeld) onAtTop(atTop) }
    val dragging = reorder.draggingKey != null
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val compact = maxHeight < 480.dp
        val topPad = statusBarHeight() + if (compact) 64.dp else 100.dp
        // On wide displays the rows keep a comfortable measure in the middle.
        val side = ((maxWidth - 680.dp) / 2).coerceAtLeast(14.dp)
        val scrolled = state.firstVisibleItemIndex > 0 || state.firstVisibleItemScrollOffset > 0
        val heightPx = constraints.maxHeight.toFloat()
        Box(Modifier.fillMaxSize()) {
            ScrollEdgeBlur(visible = scrolled, bandHeight = topPad + 12.dp, modifier = Modifier.fillMaxSize(), tint = Color.Transparent) {
                LazyColumn(
                    state = state,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = side, end = side, top = topPad, bottom = 44.dp + nav),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    item {
                        CodaText(
                            if (queue.shuffled) "PLAYING · SHUFFLED" else "NOW PLAYING",
                            style = CodaType.Caption.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.7.sp),
                            color = Color.White.copy(alpha = 0.62f),
                            modifier = Modifier.padding(start = 10.dp, top = 8.dp, bottom = 6.dp),
                        )
                    }
                    itemsIndexed(entries, key = { _, entry -> entry.key }) { index, entry ->
                        val held = entry.key == reorder.draggingKey
                        // The held row floats over its neighbours; the rows it passes glide aside.
                        val rowModifier = if (held) {
                            Modifier.zIndex(1f).graphicsLayer {
                                translationY = reorder.dragOffset
                                scaleX = 1.02f
                                scaleY = 1.02f
                                shape = QueueRowShape
                                shadowElevation = 12.dp.toPx()
                            }
                        } else {
                            Modifier.animateItem()
                        }
                        // The handle drags the row up and down; a screen reader moves it with the two actions.
                        val handleDrag = Modifier.pointerInput(reorder, entry.key) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                handleHeld = true
                                onAtTop(false)
                                var started = false
                                try {
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                        if (!change.pressed) break
                                        if (!started && abs(change.position.y - down.position.y) > viewConfiguration.touchSlop) {
                                            started = true
                                            reorder.start(entry.key)
                                            CodaHaptics.tick(view)
                                        }
                                        if (started) {
                                            reorder.drag(change.positionChange().y)
                                            change.consume()
                                        }
                                    }
                                } finally {
                                    if (started) {
                                        CodaHaptics.gesture(view)
                                        reorder.finish()
                                    }
                                    handleHeld = false
                                    onAtTop(!state.canScrollBackward)
                                }
                            }
                        }
                        QueueRow(
                            track = entry.track,
                            active = entry.active,
                            onClick = { if (reorder.draggingKey == null) player.playAt(index) },
                            modifier = rowModifier,
                            dragHandle = handleDrag,
                            onMoveUp = if (index > 0) ({ CodaHaptics.tick(view); reorder.move(entry.key, -1) }) else null,
                            onMoveDown = if (index < entries.lastIndex) ({ CodaHaptics.tick(view); reorder.move(entry.key, 1) }) else null,
                        )
                    }
                }
            }
            // Bottom fade under the last rows.
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(44.dp + nav).background(
                    Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.45f))),
                ),
            )
            Column(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.90f),
                            0.85f to Color.Black.copy(alpha = 0.82f),
                            1f to Color.Transparent,
                        ),
                    )
                    .statusBarsPadding()
                    .padding(bottom = if (compact) 10.dp else 20.dp),
            ) {
                if (!compact) DragHandle()
                Row(
                    Modifier.fillMaxWidth().padding(start = 22.dp, end = 14.dp, top = if (compact) 8.dp else 0.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CodaText("Queue", style = CodaType.SectionTitle, color = Color.White, modifier = Modifier.weight(1f))
                    CircleButton(CodaIcons.Close, onClick = onClose, contentDescription = "Back", background = Color.White.copy(alpha = 0.16f), tint = Color.White, size = 36.dp, iconSize = 18.dp)
                }
            }
        }
        // The held row stays under the finger as the list moves, and the list scrolls on its
        // own near the top and the bottom edges, so a long queue can be reordered too.
        LaunchedEffect(reorder, dragging) {
            if (!dragging) return@LaunchedEffect
            val topEdge = with(density) { topPad.toPx() } + with(density) { 24.dp.toPx() }
            val bottomEdge = heightPx - with(density) { (nav + 44.dp).toPx() }
            val zone = with(density) { 72.dp.toPx() }
            val maxStep = with(density) { 18.dp.toPx() }
            while (true) {
                withFrameNanos { }
                val center = reorder.fingerY
                val up = ((topEdge + zone - center) / zone).coerceIn(0f, 1f)
                val down = ((center - (bottomEdge - zone)) / zone).coerceIn(0f, 1f)
                val step = if (up > 0f) -maxStep * up else maxStep * down
                if (step != 0f) {
                    state.scrollBy(step)
                    reorder.followSlot()
                    reorder.passNeighbours()
                }
            }
        }
        // A swap, a scroll or a new layout moves the held row's slot: follow it there.
        LaunchedEffect(reorder) {
            snapshotFlow {
                val index = reorder.dragIndex
                if (reorder.draggingKey == null || index < 0) {
                    null
                } else {
                    state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index + 1 }?.let { it.offset to it.size }
                }
            }.filterNotNull().collect {
                reorder.followSlot()
                reorder.passNeighbours()
            }
        }
    }
}

@Composable
private fun QueueRow(
    track: Track,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    dragHandle: Modifier = Modifier,
    onMoveUp: (() -> Unit)? = null,
    onMoveDown: (() -> Unit)? = null,
) {
    val art = rememberTrackArt(track, 128)
    val fill by animateColorAsState(
        targetValue = if (active) Color.White.copy(alpha = 0.16f) else Color.Transparent,
        animationSpec = tween(220, easing = CodaMotion.Ease),
        label = "queueActive",
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(QueueRowShape)
            .background(fill),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .tap(onClick)
                .padding(start = 8.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ArtworkImage(art, Modifier.size(44.dp), corner = 8.dp, seed = track.album.ifBlank { track.title }, glyph = CodaIcons.MusicNote, glyphSize = 17.dp)
            Column(Modifier.weight(1f)) {
                CodaText(track.title, style = CodaType.TrackTitle, color = if (active) CodaTheme.colors.accent else Color.White, maxLines = 1)
                CodaText(trackSubtitle(track), style = CodaType.Secondary.copy(fontSize = 13.sp), color = Color.White.copy(alpha = 0.68f), maxLines = 1)
            }
            CodaText(formatTime(track.durationMs), style = CodaType.Secondary.copy(fontSize = 13.sp), color = Color.White.copy(alpha = 0.6f), maxLines = 1)
        }
        // Drag handle: hold and drag the row to a new place; a screen reader uses the two actions.
        Box(
            modifier = dragHandle
                .size(46.dp)
                .clip(CircleShape)
                .semantics(mergeDescendants = true) {
                    contentDescription = "Reorder ${track.title}"
                    val actions = buildList {
                        if (onMoveUp != null) add(CustomAccessibilityAction("Move up") { onMoveUp(); true })
                        if (onMoveDown != null) add(CustomAccessibilityAction("Move down") { onMoveDown(); true })
                    }
                    if (actions.isNotEmpty()) customActions = actions
                },
            contentAlignment = Alignment.Center,
        ) {
            CodaIcon(CodaIcons.DragHandle, Color.White.copy(alpha = 0.42f), size = 20.dp)
        }
    }
}

/** The codec badge shown under the progress bar ("FLAC · Lossless", "MP3", …). */
fun qualityLabel(track: Track): String {
    // MediaStore URIs carry no file extension: read the codec from the file name.
    // A song restored from an old saved queue can miss its file name; the library copy still has it.
    val live = track.withLibraryFacts { id -> LibraryCache.tracks.firstOrNull { it.id == id } }
    val name = live.displayName.ifBlank { track.uri.substringAfterLast('/').substringAfterLast("%2F") }.lowercase()
    val ext = name.substringAfterLast('.', "")
    val codec = when (ext) {
        "flac" -> "FLAC"
        "mp3" -> "MP3"
        "m4a", "aac" -> "AAC"
        "ogg", "opus" -> "Opus"
        "wav" -> "WAV"
        "wma" -> "WMA"
        "ape" -> "APE"
        "alac" -> "ALAC"
        "aiff", "aif" -> "AIFF"
        "dsf" -> "DSD"
        else -> ext.uppercase().ifEmpty { "AUDIO" }
    }
    val lossless = ext in setOf("flac", "wav", "ape", "alac", "aiff", "aif", "dsf")
    return if (lossless) "$codec · Lossless" else codec
}
