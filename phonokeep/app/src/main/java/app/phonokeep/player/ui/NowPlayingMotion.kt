package app.phonokeep.player.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.phonokeep.player.data.Track
import app.phonokeep.player.player.PlayerController
import app.phonokeep.player.player.SongSlidePart
import app.phonokeep.player.settings.AppSettings
import app.phonokeep.player.ui.theme.CodaTheme
import app.phonokeep.player.ui.theme.CodaType
import app.phonokeep.player.ui.theme.sized
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

// ---------------------------------------------------------------------------
// Motion values of the new Now Playing, taken from the Apple Music 26 motion
// spec of MeloX and the spring curves of MOCHY.
// ---------------------------------------------------------------------------

internal object NpMotion {
    /** Standard ease in-out of the page fades: cubic-bezier(0.42, 0, 0.58, 1). */
    val Standard = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)

    /** The spatial spring of a page arriving: stiffness 350, damping 40 (no bounce). */
    val Arrive = spring<Float>(dampingRatio = 1.06f, stiffness = 350f, visibilityThreshold = 0.001f)

    /** A page that springs back after a short pull: a touch of bounce, like a light sheet. */
    val SnapBack = spring<Float>(dampingRatio = 0.86f, stiffness = 420f, visibilityThreshold = 0.5f)

    /** Fade of a page on its way in, per page: lyrics 0.18 s, queue 0.30 s, player 0.22 s. */
    fun enterFade(into: NowPlayingMode): FiniteAnimationSpec<Float> = tween(
        durationMillis = when (into) {
            NowPlayingMode.Lyrics -> 180
            NowPlayingMode.Queue -> 300
            NowPlayingMode.Player -> 220
        },
        delayMillis = when (into) {
            NowPlayingMode.Lyrics -> 30
            NowPlayingMode.Queue -> 90
            NowPlayingMode.Player -> 30
        },
        easing = Standard,
    )

    /** The page on its way in starts a little small and settles to its full size. */
    fun enterScale(into: NowPlayingMode): Float = if (into == NowPlayingMode.Player) 0.95f else 0.90f

    /** A page on its way out fades in 0.18 s and drifts a little in scale. */
    const val EXIT_FADE_MS = 180
    const val EXIT_SCALE_MS = 240

    /** Share of the page height a finger must pull before the page goes back to the player. */
    const val PAGE_PULL_COMMIT = 0.26f

    /** Finger speed in dp/s that sends a lightly pulled page back to the player. */
    const val PAGE_FLING_DP = 650f

    /** Finger speed in dp/s that closes the player from a short pull on its page. */
    const val PLAYER_FLING_DP = 300f

    /** Share of the screen height a finger must pull before the player closes. */
    const val PLAYER_PULL_COMMIT = 0.30f
}

/** How a page leaves and the next page arrives inside the Now Playing card. */
private fun pageTransform(into: NowPlayingMode, outOf: NowPlayingMode): ContentTransform {
    val enter = fadeIn(NpMotion.enterFade(into)) + scaleIn(NpMotion.Arrive, initialScale = NpMotion.enterScale(into))
    val exit = fadeOut(tween(NpMotion.EXIT_FADE_MS, easing = NpMotion.Standard)) +
        scaleOut(tween(NpMotion.EXIT_SCALE_MS, easing = NpMotion.Standard), targetScale = if (outOf == NowPlayingMode.Player) 1.03f else 0.96f)
    return enter togetherWith exit
}

/** Share of a value between [a] and [b] at [t], unclamped. */
private fun mix(a: Float, b: Float, t: Float): Float = a + (b - a) * t

/** Smooth step between [edge0] and [edge1]. */
private fun smooth(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/** One small, pre-shrunk bitmap of the cover used as the backdrop wash instead of a live blur. */
private fun washOf(art: ImageBitmap): ImageBitmap? = runCatching {
    val source = art.asAndroidBitmap()
    val side = 40
    android.graphics.Bitmap.createScaledBitmap(source, side, side, true).asImageBitmap()
}.getOrNull()

/** Where the moving player card sits on the screen at this moment, in px. */
private class CardSpec(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
    val corner: Float,
    val elevation: Float,
)

/**
 * The player card grows out of the mini player pill: every edge moves on one straight
 * line from the pill's outline (progress 0) to the full screen (progress 1), the corners
 * round from the pill's half height to square, and the shadow fades out on the way.
 * Only read this inside draw or layout blocks, never while composing.
 */
private fun cardSpec(morph: PlayerMorph, density: Density, w: Float, h: Float): CardSpec {
    val p = morph.progress.coerceIn(0f, 1f)
    val mini = morph.miniBounds
    val hasMini = mini.width > 0f && mini.height > 0f
    val fallbackInset = with(density) { 12.dp.toPx() }
    val miniLeft = if (hasMini) mini.left else fallbackInset
    val miniBottom = if (hasMini) mini.bottom else h - with(density) { 150.dp.toPx() }
    val miniTop = if (hasMini) mini.top else miniBottom - with(density) { 62.dp.toPx() }
    val pill = if (hasMini) mini.height * 0.5f else with(density) { 31.dp.toPx() }
    val left = miniLeft * (1f - p)
    val top = miniTop * (1f - p)
    val bottom = mix(miniBottom, h, p)
    val corner = pill * (1f - p)
    val elevation = with(density) { 24.dp.toPx() } * (1f - p)
    return CardSpec(left, top, (w - left * 2f).coerceAtLeast(1f), (bottom - top).coerceAtLeast(1f), corner, elevation)
}

/** Soft shadow under the moving card, on an empty layer of its own. */
@Composable
private fun CardShadow(morph: PlayerMorph, w: Float, h: Float) {
    val density = LocalDensity.current
    Box(
        Modifier
            .offset {
                val spec = cardSpec(morph, this, w, h)
                IntOffset(spec.left.roundToInt(), spec.top.roundToInt())
            }
            .layout { measurable, _ ->
                val spec = cardSpec(morph, density, w, h)
                val placeable = measurable.measure(Constraints.fixed(0, 0))
                layout(spec.width.roundToInt().coerceAtLeast(1), spec.height.roundToInt().coerceAtLeast(1)) {
                    placeable.place(0, 0)
                }
            }
            .graphicsLayer {
                val spec = cardSpec(morph, this, w, h)
                shape = RoundedCornerShape(spec.corner)
                shadowElevation = spec.elevation
                clip = true
            },
    )
}

/** Clips the full-screen card workspace to its moving outline at draw time. */
private fun Modifier.cardOutline(morph: PlayerMorph, w: Float, h: Float): Modifier = drawWithContent {
    val spec = cardSpec(morph, this, w, h)
    val r = CornerRadius(spec.corner, spec.corner)
    val outline = Path().apply {
        addRoundRect(
            RoundRect(
                left = spec.left,
                top = spec.top,
                right = spec.left + spec.width,
                bottom = spec.top + spec.height,
                topLeftCornerRadius = r,
                topRightCornerRadius = r,
                bottomRightCornerRadius = r,
                bottomLeftCornerRadius = r,
            ),
        )
    }
    clipPath(outline) { this@drawWithContent.drawContent() }
}

/**
 * Full-screen Now Playing layer, built as one continuous surface.
 *
 * Opening: the mini player grows into the full player on one progress value. The card's
 * outline moves from the pill's own rect to the full screen, the pill's row stays in
 * place and fades, the artwork docks from the pill's cover into the player cover, and
 * the player content rises inside the growing card. Closing runs the same motion back
 * to the pill, from a drag or from a tap.
 *
 * Inside the card the three pages (player, lyrics, queue) share one stage and one deck.
 * A page arrives from a slight scale with a quick fade on the Apple Music 26 curves and
 * the page before it fades away; the deck and the top grabber never move. On the phone
 * layout a pull down on the grabber drags the open lyrics or queue page toward the
 * player page, one to one with the finger, and lets it spring back or go back.
 */
@Composable
fun NowPlayingOverlay(controller: CodaController, morph: PlayerMorph, modifier: Modifier = Modifier) {
    val track = controller.player.currentTrack
    var mode by remember { mutableStateOf(NowPlayingResume.mode) }
    SideEffect { NowPlayingResume.mode = mode }
    if (track == null) {
        LaunchedEffect(Unit) {
            delay(3000)
            if (controller.player.currentTrack == null) controller.showNowPlaying = false
        }
        return
    }
    val hapticView = LocalView.current
    val density = LocalDensity.current
    val statusPx = with(density) { statusBarHeight().toPx() }
    val backdropArt = rememberTrackArt(track, 256)
    val coverArt = rememberTrackArt(track, 800)
    // The wash is a tiny copy of the cover stretched over the screen; no live blur runs
    // while the card moves or a song changes.
    val wash = remember(backdropArt) { backdropArt?.let { washOf(it) } }
    val loadedPalette = rememberPalette(track)
    val artPalette = remember(backdropArt) {
        backdropArt?.let { runCatching { paletteFromBitmap(it.asAndroidBitmap()) }.getOrNull() }
    }
    val placeholder = remember(track.album, track.title) { placeholderPalette(track.album.ifBlank { track.title }) }
    val palette = loadedPalette ?: artPalette ?: placeholder
    val blurred = mode != NowPlayingMode.Lyrics || AppSettings.lyricsDisplayState.backdropBlur

    var rootSize by remember { mutableStateOf(IntSize.Zero) }
    val widePx = with(density) { 720.dp.toPx() }
    val wide by remember(statusPx, widePx) {
        derivedStateOf {
            val w = rootSize.width.toFloat()
            val h = (rootSize.height - statusPx).coerceAtLeast(1f)
            w > 0f && (w > h * 1.05f || w >= widePx)
        }
    }
    // Where the open cover rests (root px): the docked cover lands there while the card moves.
    var playerCover by remember { mutableStateOf(Rect.Zero) }
    var pageCover by remember { mutableStateOf(Rect.Zero) }
    // Bottom edge of the zone that starts a close drag on the player page (root px).
    var playerZone by remember { mutableFloatStateOf(0f) }
    // Finger pull of an open page toward the player page, in px, and the page it moves.
    val pagePull = rememberDragMotion()
    var pulledPage by remember { mutableStateOf<NowPlayingMode?>(null) }

    // Read at call time, so these lambdas stay the same across the life of the overlay.
    val modeNow by rememberUpdatedState(mode)
    val onOpenLyrics = remember { { mode = if (modeNow == NowPlayingMode.Lyrics) NowPlayingMode.Player else NowPlayingMode.Lyrics } }
    val onOpenQueue = remember { { mode = if (modeNow == NowPlayingMode.Queue) NowPlayingMode.Player else NowPlayingMode.Queue } }
    val onBack = remember { { mode = NowPlayingMode.Player } }
    val onClose = remember { { controller.showNowPlaying = false } }

    // System Back goes a page at a time, back to the player first.
    BackHandler(enabled = mode != NowPlayingMode.Player && controller.sheet == null) {
        mode = NowPlayingMode.Player
    }

    // When the player closes for good (also from the Lyrics or Queue page), the next open
    // starts on the player page again; a rotation while open still resumes the same page.
    DisposableEffect(Unit) {
        onDispose {
            if (!controller.showNowPlaying && !morph.dragging && morph.progress <= 0f) {
                NowPlayingResume.mode = NowPlayingMode.Player
            }
        }
    }

    // A page pull that was cut short by a page change must not move the next page.
    LaunchedEffect(mode) {
        if (pulledPage != null && pulledPage != mode) {
            // The pull either committed (the page is on its way out) or was cancelled.
            if (pulledPage == NowPlayingMode.Player) {
                pagePull.jumpTo(0f)
                pulledPage = null
            }
        }
    }

    // The card is the live surface while it is open or follows the finger. On its way back
    // to the pill it is only a picture, so the library under it takes touches at once.
    val live = controller.showNowPlaying || morph.dragging
    val rootHeight = rootSize.height.toFloat().coerceAtLeast(1f)
    val scale = density.density
    val flingDp = 12f * scale
    val pageFling = NpMotion.PAGE_FLING_DP * scale
    val playerFling = NpMotion.PLAYER_FLING_DP * scale
    val quickFlickAt = 900f * scale
    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged {
                rootSize = it
                morph.travelPx = it.height.toFloat()
            }
            .then(
                if (live) {
                    Modifier
                        // The grabber band of an open page: read on the initial pass before any list
                        // below it, so a pull down moves the page itself instead of scrolling its list.
                        .pointerInput(mode, wide) {
                            if (wide || mode == NowPlayingMode.Player) return@pointerInput
                            val tracker = VelocityTracker()
                            val touchSlop = viewConfiguration.touchSlop
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                val band = statusPx + Np.HandleBand.toPx()
                                if (down.position.y > band) return@awaitEachGesture
                                val startMode = mode
                                tracker.resetTracking()
                                tracker.addPosition(down.uptimeMillis, down.position)
                                var lastY = down.position.y
                                var totalX = 0f
                                var totalY = 0f
                                var pulling = false
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val ch = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!ch.pressed) break
                                    val dy = ch.position.y - lastY
                                    lastY = ch.position.y
                                    if (!pulling) {
                                        totalX += abs(ch.position.x - down.position.x)
                                        totalY += dy
                                        if (totalY > touchSlop && totalY > totalX) {
                                            pulling = true
                                            pulledPage = startMode
                                            pagePull.stop()
                                            pagePull.dragBy(totalY, 0f..rootHeight)
                                            tracker.addPosition(ch.uptimeMillis, ch.position)
                                            ch.consume()
                                        } else if (abs(totalY) > touchSlop || totalX > touchSlop) {
                                            break
                                        }
                                    } else {
                                        ch.consume()
                                        tracker.addPosition(ch.uptimeMillis, ch.position)
                                        val cur = pagePull.value
                                        val next = (cur + dy).coerceAtLeast(0f)
                                        // Past the full height the page gives less and less, like a soft stop.
                                        val soft = rootHeight * 0.94f
                                        val eased = if (next > soft) soft + (next - soft) * 0.2f else next
                                        pagePull.dragBy(eased - cur, 0f..rootHeight)
                                    }
                                }
                                if (pulling) {
                                    val vy = tracker.calculateVelocity().y
                                    val pulled = pagePull.value
                                    val far = pulled > rootHeight * NpMotion.PAGE_PULL_COMMIT || (pulled > flingDp && vy > quickFlickAt)
                                    if (far || vy > pageFling) {
                                        CodaHaptics.gesture(hapticView)
                                        // The page carries on off the bottom while the player page arrives.
                                        mode = NowPlayingMode.Player
                                        pagePull.launch {
                                            animateTo(rootHeight * 1.08f, tween(170, easing = CodaMotion.Leave), initialVelocity = vy.coerceAtLeast(0f))
                                            jumpTo(0f)
                                            pulledPage = null
                                        }
                                    } else {
                                        pagePull.launch {
                                            animateTo(0f, NpMotion.SnapBack, initialVelocity = vy)
                                            pulledPage = null
                                        }
                                    }
                                }
                            }
                        }
                        .pointerInput(mode, wide, morph) {
                            val tracker = VelocityTracker()
                            // Player page and wide layout: drag down pulls the card back to the pill.
                            // On a page the grabber band above already took the pull.
                            var target = 0
                            detectVerticalDragGestures(
                                onDragStart = { offset ->
                                    tracker.resetTracking()
                                    target = 0
                                    if (mode == NowPlayingMode.Player && (wide || (playerZone > 0f && offset.y <= playerZone))) {
                                        target = 1
                                    }
                                },
                                onVerticalDrag = { change, dragAmount ->
                                    if (target == 1 && (dragAmount > 0f || morph.progress < 1f)) {
                                        if (!morph.dragging) morph.beginDrag()
                                        change.consume()
                                        tracker.addPosition(change.uptimeMillis, change.position)
                                        morph.dragByPx(-dragAmount)
                                    }
                                },
                                onDragEnd = {
                                    if (target == 1 && morph.dragging) {
                                        val velocityY = tracker.calculateVelocity().y
                                        val travel = morph.travelPx.coerceAtLeast(1f)
                                        val pulled = (1f - morph.progress) * travel
                                        val quickFlick = pulled > flingDp && velocityY > quickFlickAt
                                        if (pulled > travel * NpMotion.PLAYER_PULL_COMMIT || velocityY > playerFling || quickFlick) {
                                            CodaHaptics.gesture(hapticView)
                                            morph.endDrag(progressVelocity = -velocityY / travel)
                                            controller.showNowPlaying = false
                                        } else {
                                            morph.endDrag(progressVelocity = -velocityY / travel)
                                            morph.settle(open = true)
                                        }
                                    }
                                },
                                onDragCancel = {
                                    if (target == 1 && morph.dragging) {
                                        morph.endDrag()
                                        morph.settle(open = true)
                                    }
                                },
                            )
                        }
                } else {
                    Modifier
                },
            ),
    ) {
        // Scrim over the pages behind: it fades with the card's progress.
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                alpha = 0.45f * morph.progress.coerceIn(0f, 1f)
            }.background(Color.Black),
        )
        val rootW = (rootSize.width.takeIf { it > 0 } ?: hapticView.width).toFloat()
        val rootH = (rootSize.height.takeIf { it > 0 } ?: hapticView.height).toFloat()
        if (wide) {
            WideSheet(
                controller = controller,
                track = track,
                mode = mode,
                wash = wash,
                coverArt = coverArt,
                palette = palette,
                blurred = blurred,
                morph = morph,
                live = live,
                rootWidth = rootW,
                rootHeight = rootH,
                playerCover = playerCover,
                onPlayerCover = { playerCover = it },
                onClose = onClose,
                onBack = onBack,
                onOpenLyrics = onOpenLyrics,
                onOpenQueue = onOpenQueue,
            )
        } else {
            PortraitSheet(
                controller = controller,
                track = track,
                mode = mode,
                wash = wash,
                coverArt = coverArt,
                palette = palette,
                blurred = blurred,
                morph = morph,
                live = live,
                rootWidth = rootW,
                rootHeight = rootH,
                playerCover = playerCover,
                onPlayerCover = { playerCover = it },
                pageCover = pageCover,
                onPageCover = { pageCover = it },
                onPlayerZone = { playerZone = it.bottom },
                pagePull = { pagePull.value },
                pulledPage = pulledPage,
                onClose = onClose,
                onBack = onBack,
                onOpenLyrics = onOpenLyrics,
                onOpenQueue = onOpenQueue,
            )
        }
    }
}

/**
 * Phone layout: one card that grows from the mini player pill, holding the shared grabber,
 * the page stage (player, lyrics, queue) and the fixed deck.
 */
@Composable
private fun PortraitSheet(
    controller: CodaController,
    track: Track,
    mode: NowPlayingMode,
    wash: ImageBitmap?,
    coverArt: ImageBitmap?,
    palette: ArtPalette?,
    blurred: Boolean,
    morph: PlayerMorph,
    live: Boolean,
    rootWidth: Float,
    rootHeight: Float,
    playerCover: Rect,
    onPlayerCover: (Rect) -> Unit,
    pageCover: Rect,
    onPageCover: (Rect) -> Unit,
    onPlayerZone: (Rect) -> Unit,
    pagePull: () -> Float,
    pulledPage: NowPlayingMode?,
    onClose: () -> Unit,
    onBack: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenQueue: () -> Unit,
) {
    val w = rootWidth.coerceAtLeast(1f)
    val h = rootHeight.coerceAtLeast(1f)
    // Presence only flips at the ends of a motion, so these booleans keep the sheet from
    // recomposing on every frame of a drag.
    val miniRowShowing by remember {
        derivedStateOf { morph.progress < 0.20f && morph.miniBounds.width > 0f && morph.miniBounds.height > 0f }
    }
    val dockShowing by remember {
        derivedStateOf {
            morph.progress < 0.999f &&
                morph.miniCoverBounds.width > 0f && morph.miniCoverBounds.height > 0f
        }
    }
    val picture = rememberGraphicsLayer()
    Box(Modifier.fillMaxSize()) {
        CardShadow(morph, w, h)
        // The card: full-screen workspace clipped to the card outline at draw time.
        Box(Modifier.fillMaxSize().cardOutline(morph, w, h)) {
            MorphBackdrop(wash, palette, blurred, morph, Modifier.matchParentSize())
            // The live page while the card is open or follows the finger. On its way back to
            // the pill it sits off screen and only its recorded picture is drawn in the card,
            // so the library behind the card takes touches at once.
            PlayerPageSlot(live, { morph.progress }, picture, Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxSize().statusBarsPadding()) {
                    val dockAlpha: () -> Float = { if (morph.progress < 0.999f) 0f else 1f }
                    NpHandle(
                        label = if (mode == NowPlayingMode.Player) "Close player" else "Back",
                        onClick = { if (mode == NowPlayingMode.Player) onClose() else onBack() },
                    )
                    Box(Modifier.fillMaxWidth().weight(1f)) {
                        AnimatedContent(
                            targetState = mode,
                            modifier = Modifier.fillMaxSize(),
                            transitionSpec = { pageTransform(targetState, initialState) },
                            label = "nowPlayingPage",
                        ) { page ->
                            val active = page == mode
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    // A page pulled down by the finger follows it on the draw layer.
                                    .graphicsLayer { translationY = if (page == pulledPage) pagePull() else 0f }
                                    // A page on its way out is a picture only: it leaves the screen
                                    // reader tree and takes no touches from the first frame.
                                    .then(
                                        if (active) {
                                            Modifier
                                        } else {
                                            Modifier.clearAndSetSemantics {}.pointerInput(Unit) {
                                                awaitPointerEventScope {
                                                    while (true) awaitPointerEvent().changes.forEach { it.consume() }
                                                }
                                            }
                                        },
                                    ),
                            ) {
                                when (page) {
                                    NowPlayingMode.Player -> PlayerStage(
                                        controller = controller,
                                        track = track,
                                        holdSwipe = mode != NowPlayingMode.Player,
                                        onCoverBounds = { onPlayerCover(it) },
                                        onCloseZone = { onPlayerZone(it) },
                                        coverAlpha = dockAlpha,
                                    )
                                    NowPlayingMode.Lyrics -> LyricsStage(
                                        controller = controller,
                                        track = track,
                                        coverArt = coverArt,
                                        onBack = onBack,
                                        onHeaderCover = { if (active && mode == NowPlayingMode.Lyrics) onPageCover(it) },
                                        coverAlpha = dockAlpha,
                                    )
                                    NowPlayingMode.Queue -> QueueStage(
                                        controller = controller,
                                        track = track,
                                        coverArt = coverArt,
                                        onBack = onBack,
                                        onHeaderCover = { if (active && mode == NowPlayingMode.Queue) onPageCover(it) },
                                        coverAlpha = dockAlpha,
                                    )
                                }
                            }
                        }
                    }
                    NpDeck(
                        controller = controller,
                        track = track,
                        mode = mode,
                        onOpenLyrics = onOpenLyrics,
                        onOpenQueue = onOpenQueue,
                        announceSliders = mode == NowPlayingMode.Player,
                    )
                }
            }
            // The cover that docks between the mini player pill and the place it rests in the
            // card: the player cover, the lyrics header cover on the lyrics page, or none on
            // the queue page (the cover fades in while the queue fades out).
            if (dockShowing) {
                val lyricsDock = mode == NowPlayingMode.Lyrics && pageCover.width > 0f && pageCover.height > 0f
                val to = when {
                    lyricsDock -> pageCover
                    playerCover.width > 0f && playerCover.height > 0f -> playerCover
                    else -> morph.miniCoverBounds
                }
                val dockAlpha: () -> Float = if (mode == NowPlayingMode.Queue) {
                    { 1f - smooth(0.25f, 0.88f, morph.progress.coerceIn(0f, 1f)) }
                } else {
                    { 1f }
                }
                DockedCover(
                    art = coverArt,
                    track = track,
                    from = morph.miniCoverBounds,
                    to = to,
                    alpha = dockAlpha,
                ) { morph.progress }
            }
        }
        if (miniRowShowing) PillLift(morph, controller.player, track)
    }
}

/**
 * Landscape and tablet layout: the same card, with the cover in the left pane and the
 * header, the page (controls, lyrics or queue) and the bottom bar in the right pane.
 * Lyrics and the queue open in the right pane, so the cover never moves; the grabber
 * sits at the top centre of the card.
 */
@Composable
private fun WideSheet(
    controller: CodaController,
    track: Track,
    mode: NowPlayingMode,
    wash: ImageBitmap?,
    coverArt: ImageBitmap?,
    palette: ArtPalette?,
    blurred: Boolean,
    morph: PlayerMorph,
    live: Boolean,
    rootWidth: Float,
    rootHeight: Float,
    playerCover: Rect,
    onPlayerCover: (Rect) -> Unit,
    onClose: () -> Unit,
    onBack: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenQueue: () -> Unit,
) {
    val w = rootWidth.coerceAtLeast(1f)
    val h = rootHeight.coerceAtLeast(1f)
    val miniRowShowing by remember {
        derivedStateOf { morph.progress < 0.20f && morph.miniBounds.width > 0f && morph.miniBounds.height > 0f }
    }
    val dockShowing by remember {
        derivedStateOf {
            morph.progress < 0.999f &&
                morph.miniCoverBounds.width > 0f && morph.miniCoverBounds.height > 0f
        }
    }
    val picture = rememberGraphicsLayer()
    val player = controller.player
    // One swipe drives the cover and the shared title line.
    val swipe = rememberSongSwipe(player, track.id, SongSlidePart.NowPlaying)
    // A double tap on the cover adds the song to Liked Songs; a song already liked stays liked.
    var likeBump by remember(track.id) { mutableIntStateOf(0) }
    val likeFromCover: () -> Unit = {
        if (track.id !in controller.liked) {
            controller.toggleLike(track)
            likeBump++
        }
    }
    Box(Modifier.fillMaxSize()) {
        CardShadow(morph, w, h)
        Box(Modifier.fillMaxSize().cardOutline(morph, w, h)) {
            MorphBackdrop(wash, palette, blurred, morph, Modifier.matchParentSize())
            PlayerPageSlot(live, { morph.progress }, picture, Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize().statusBarsPadding()) {
                    BoxWithConstraints(Modifier.fillMaxSize()) {
                        val cover = minOf(maxHeight - 8.dp, maxWidth * 0.36f).coerceAtLeast(120.dp)
                        Row(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
                            Box(Modifier.fillMaxHeight().weight(1f), contentAlignment = Alignment.Center) {
                                ArtworkCarousel(
                                    player = player,
                                    track = track,
                                    swipe = swipe,
                                    onDoubleTapLike = likeFromCover,
                                    modifier = Modifier.size(cover),
                                    onBounds = onPlayerCover,
                                    coverAlpha = { if (morph.progress < 0.999f) 0f else 1f },
                                )
                            }
                            Spacer(Modifier.width(22.dp))
                            Column(Modifier.weight(1f).fillMaxHeight().navigationBarsPadding()) {
                                Spacer(Modifier.height(26.dp))
                                WideHeader(
                                    controller = controller,
                                    track = track,
                                    swipe = swipe,
                                    mode = mode,
                                    likeBump = likeBump,
                                )
                                Spacer(Modifier.height(4.dp))
                                Box(Modifier.fillMaxWidth().weight(1f)) {
                                    AnimatedContent(
                                        targetState = mode,
                                        modifier = Modifier.fillMaxSize(),
                                        transitionSpec = { pageTransform(targetState, initialState) },
                                        label = "widePage",
                                    ) { page ->
                                        val active = page == mode
                                        Box(
                                            Modifier.fillMaxSize().then(
                                                if (active) {
                                                    Modifier
                                                } else {
                                                    Modifier.clearAndSetSemantics {}.pointerInput(Unit) {
                                                        awaitPointerEventScope {
                                                            while (true) awaitPointerEvent().changes.forEach { it.consume() }
                                                        }
                                                    }
                                                },
                                            ),
                                        ) {
                                            when (page) {
                                                NowPlayingMode.Player -> Column(Modifier.fillMaxSize()) {
                                                    ProgressBlock(player, track, qualityLabel(track)) { controller.sheet = CodaSheetState.SongInfo(track) }
                                                    SleepTimerBar(controller, Modifier.padding(top = 6.dp))
                                                    Spacer(Modifier.weight(1f))
                                                    TransportRow(player, compact = true)
                                                    Spacer(Modifier.weight(1f))
                                                    VolumeLine()
                                                }
                                                NowPlayingMode.Lyrics -> LyricsStage(
                                                    controller = controller,
                                                    track = track,
                                                    coverArt = coverArt,
                                                    onBack = onBack,
                                                    showHeader = false,
                                                    compact = true,
                                                    sidePad = 0.dp,
                                                )
                                                NowPlayingMode.Queue -> QueueStage(
                                                    controller = controller,
                                                    track = track,
                                                    coverArt = coverArt,
                                                    onBack = onBack,
                                                    showHeader = false,
                                                    compact = true,
                                                    sidePad = 0.dp,
                                                )
                                            }
                                        }
                                    }
                                }
                                Spacer(Modifier.height(2.dp))
                                DeckBar(controller, mode, onOpenLyrics, onOpenQueue)
                            }
                        }
                    }
                    NpHandle(
                        label = if (mode == NowPlayingMode.Player) "Close player" else "Back",
                        onClick = { if (mode == NowPlayingMode.Player) onClose() else onBack() },
                        modifier = Modifier.align(Alignment.TopCenter),
                    )
                }
            }
            if (dockShowing) {
                val to = when {
                    playerCover.width > 0f && playerCover.height > 0f -> playerCover
                    else -> morph.miniCoverBounds
                }
                val dockAlpha: () -> Float = if (mode == NowPlayingMode.Queue) {
                    { 1f - smooth(0.25f, 0.88f, morph.progress.coerceIn(0f, 1f)) }
                } else {
                    { 1f }
                }
                DockedCover(
                    art = coverArt,
                    track = track,
                    from = morph.miniCoverBounds,
                    to = to,
                    alpha = dockAlpha,
                ) { morph.progress }
            }
        }
        if (miniRowShowing) PillLift(morph, controller.player, track)
    }
}

/** The shared header of the wide right pane: title, artist, like, lyrics settings and more. */
@Composable
private fun WideHeader(
    controller: CodaController,
    track: Track,
    swipe: SongSwipe,
    mode: NowPlayingMode,
    likeBump: Int,
) {
    val liked = track.id in controller.liked
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        var titleWindowPx by remember { mutableIntStateOf(1) }
        val share: () -> Float = { titleWindowPx.toFloat() / swipe.windowPx.coerceAtLeast(1) }
        Box(
            modifier = Modifier
                .weight(1f)
                .padding(end = 6.dp)
                .clipToBounds()
                .onSizeChanged { titleWindowPx = it.width.coerceAtLeast(1) },
        ) {
            TitleSlide(controller, track, offsetX = { swipe.offset * share() })
            swipe.next?.let { TitleSlide(controller, it, offsetX = { swipe.offset * share() + titleWindowPx }, hidden = true) }
            swipe.prev?.let { TitleSlide(controller, it, offsetX = { swipe.offset * share() - titleWindowPx }, hidden = true) }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            if (mode == NowPlayingMode.Lyrics) {
                NpIconButton(CodaIcons.Settings, contentDescription = "Lyrics settings", onClick = { controller.sheet = CodaSheetState.LyricsSettings(track) })
            }
            LikeTap(liked = liked, onClick = { controller.toggleLike(track) }, iconSize = 21.dp, bump = likeBump)
            NpCircleButton(icon = CodaIcons.More, contentDescription = "More options", onClick = { controller.sheet = CodaSheetState.NowPlayingMore(track) })
        }
    }
}

// ---------------------------------------------------------------------------
// Card content plumbing
// ---------------------------------------------------------------------------

/**
 * The player content while it is the live surface or only a picture on its way back to the
 * pill. The content [content] stays composed in the same place either way: while [live] it
 * takes touches and screen readers and fades and rises with the card progress; otherwise
 * it sits off screen, hidden from screen readers, and records itself into [picture] again
 * on every frame, while a picture of it is drawn in the card at the same place and rise.
 * So no touch sticks to the page while the card closes, and the library under the card
 * answers at once.
 */
@Composable
private fun PlayerPageSlot(
    live: Boolean,
    progress: () -> Float,
    picture: GraphicsLayer,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier.then(
            if (live) {
                Modifier.pageRise(progress)
            } else {
                Modifier.recordedOffScreen(progress, picture)
            },
        ),
    ) {
        content()
    }
    if (!live) {
        Box(
            Modifier
                .fillMaxSize()
                .zIndex(0.5f)
                .pageRise(progress)
                .drawWithContent { drawLayer(picture) },
        )
    }
}

/** Fade and rise of the player content in the card, read from the card progress at draw time. */
private fun Modifier.pageRise(progress: () -> Float): Modifier = graphicsLayer {
    val m = progress().coerceIn(0f, 1f)
    val t = smooth(0.25f, 0.88f, m)
    alpha = t
    translationY = (1f - t) * 18.dp.toPx()
}

/**
 * Off screen and hidden from screen readers, recording the content into [picture] again on
 * every frame, so the content can never take a touch or stop one in the player's place.
 */
private fun Modifier.recordedOffScreen(progress: () -> Float, picture: GraphicsLayer): Modifier = this
    .offset { IntOffset(-100_000, 0) }
    .clearAndSetSemantics {}
    .drawWithContent {
        // Read the progress so the picture is recorded again every frame.
        progress()
        picture.record { this@drawWithContent.drawContent() }
    }

/**
 * The cover that docks between the mini player pill and the place it rests in the card.
 * One shared cover moves smoothly from the pill's cover into the big cover (12 dp
 * corners) and back. Position, size, corners, shadow and opacity read the morph value in
 * the layer, so the dock never recomposes or re-lays out the page.
 */
@Composable
private fun DockedCover(
    art: ImageBitmap?,
    track: Track,
    from: Rect,
    to: Rect,
    alpha: () -> Float = { 1f },
    p: () -> Float,
) {
    if (from.width <= 0f || from.height <= 0f || to.width <= 0f || to.height <= 0f) return
    val density = LocalDensity.current
    val toW = with(density) { to.width.toDp() }
    val toH = with(density) { to.height.toDp() }
    val toCorner = with(density) { Np.CoverCorner.toPx() }
    Box(
        modifier = Modifier
            .zIndex(3.5f)
            .offset { IntOffset(to.left.roundToInt(), to.top.roundToInt()) }
            .size(toW, toH)
            .graphicsLayer {
                val v = p().coerceIn(0f, 1f)
                val t = v * v * (3f - 2f * v)
                transformOrigin = TransformOrigin(0f, 0f)
                translationX = mix(from.left, to.left, t) - to.left
                translationY = mix(from.top, to.top, t) - to.top
                scaleX = mix(from.width, to.width, t) / to.width.coerceAtLeast(1f)
                scaleY = mix(from.height, to.height, t) / to.height.coerceAtLeast(1f)
                shape = RoundedCornerShape(mix(14f, toCorner, t))
                clip = true
                this.alpha = alpha()
                // A soft shadow under the cover while it sits in the player.
                val shadow = 26.dp.toPx() * smooth(0.7f, 1f, v)
                shadowElevation = shadow
                ambientShadowColor = Color.Black.copy(alpha = 0.34f)
                spotShadowColor = Color.Black.copy(alpha = 0.34f)
            },
    ) {
        ArtworkImage(
            art,
            Modifier.fillMaxSize(),
            corner = 0.dp,
            seed = track.album.ifBlank { track.title },
            glyph = CodaIcons.MusicNote,
            glyphSize = 56.dp,
        )
    }
}

/**
 * Backdrop of the moving card: the pill's surface colour at rest, which fades into the
 * artwork backdrop as the card grows. In dark theme the base is the song's own deep
 * colour; in light theme it is the light surface, so the card starts the way the pill
 * looks and turns into the artwork backdrop instead of flashing dark.
 */
@Composable
private fun MorphBackdrop(
    wash: ImageBitmap?,
    palette: ArtPalette?,
    blurred: Boolean,
    morph: PlayerMorph,
    modifier: Modifier = Modifier,
) {
    val colors = CodaTheme.colors
    val base = if (colors.dark) palette?.base ?: Color(0xFF171226) else colors.surface
    Box(modifier) {
        Box(Modifier.matchParentSize().background(base))
        Box(
            Modifier.matchParentSize().graphicsLayer {
                alpha = smooth(0f, 0.10f, morph.progress.coerceIn(0f, 1f))
            },
        ) {
            NowPlayingBackdrop(wash, palette, blurred, Modifier.matchParentSize())
        }
    }
}

/**
 * The pill's own row stays where the pill rests while the card grows out of it, then fades
 * out as the card's backdrop and player content take over. Its cover slot is empty: the
 * docked cover draws the artwork above the card at that spot.
 */
@Composable
private fun PillLift(morph: PlayerMorph, player: PlayerController, track: Track) {
    val colors = CodaTheme.colors
    val mixToWhite = smooth(0f, 0.10f, morph.progress.coerceIn(0f, 1f))
    val ink = lerp(colors.text, Color.White, mixToWhite)
    val subInk = lerp(if (colors.dark) colors.textSecondary else colors.floatingInactive, Color.White.copy(alpha = 0.78f), mixToWhite)
    Box(
        Modifier
            .offset {
                val mini = morph.miniBounds
                IntOffset(mini.left.roundToInt(), mini.top.roundToInt())
            }
            .layout { measurable, _ ->
                val mini = morph.miniBounds
                val mw = mini.width.roundToInt().coerceAtLeast(1)
                val mh = mini.height.roundToInt().coerceAtLeast(1)
                val placeable = measurable.measure(Constraints.fixed(mw, mh))
                layout(mw, mh) { placeable.place(0, 0) }
            }
            .clearAndSetSemantics {}
            .graphicsLayer { alpha = 1f - smooth(0.02f, 0.20f, morph.progress.coerceIn(0f, 1f)) },
    ) {
        PillLiftRow(player, track, ink, subInk)
    }
}

/** The mini player pill's row at rest: an empty cover slot, title, artist, play and next. */
@Composable
private fun PillLiftRow(player: PlayerController, track: Track, ink: Color, subInk: Color) {
    Row(
        modifier = Modifier.fillMaxSize().padding(start = 8.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Spacer(Modifier.size(46.dp))
        Column(Modifier.weight(1f)) {
            CodaText(track.title, style = CodaType.CardTitle.sized(15f), color = ink, maxLines = 1)
            CodaText(track.artist.ifBlank { "Unknown artist" }, style = CodaType.Secondary, color = subInk, maxLines = 1)
        }
        Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) {
            CodaIcon(if (player.isPlaying) CodaFilledIcons.Pause else CodaFilledIcons.Play, ink, size = 24.dp)
        }
        Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) {
            CodaIcon(CodaIcons.Next, ink, size = 19.dp)
        }
    }
}

// ---------------------------------------------------------------------------
// Backdrop
// ---------------------------------------------------------------------------

/** One song's colours for the backdrop: its wash bitmap, palette and blurred flag. */
@Immutable
private data class BackdropWash(val art: ImageBitmap?, val palette: ArtPalette?, val blurred: Boolean)

/**
 * The artwork-coloured backdrop of the player, the lyrics and the queue.
 *
 * It draws the tiny wash copy of the cover stretched over the whole area (a smooth blurred
 * colour field with no live blur effect), over a matching palette gradient, under a light
 * black veil and a soft legibility shade (light at the top, deeper under the deck) so
 * white text reads on bright covers. When the song changes the old colours fade under the
 * new ones while the cover slides, so the backdrop never snaps or flashes black. It is the
 * same artwork colour from the first frame of the open drag.
 */
@Composable
private fun NowPlayingBackdrop(
    wash: ImageBitmap?,
    palette: ArtPalette?,
    blurred: Boolean,
    modifier: Modifier = Modifier,
) {
    val current = BackdropWash(wash, palette, blurred)
    var shown by remember { mutableStateOf(current) }
    var leaving by remember { mutableStateOf<BackdropWash?>(null) }
    val fade = remember { Animatable(1f) }
    LaunchedEffect(current) {
        if (current == shown) return@LaunchedEffect
        val hadContent = shown.art != null || shown.palette != null
        leaving = if (hadContent) shown else null
        shown = current
        if (hadContent) {
            fade.snapTo(0f)
            fade.animateTo(1f, tween(CodaMotion.SLOW + 40, easing = CodaMotion.Ease))
            leaving = null
        } else {
            fade.snapTo(1f)
        }
    }
    Box(modifier) {
        leaving?.let { prev -> BackdropLayer(prev.art, prev.palette, prev.blurred, Modifier.matchParentSize()) }
        BackdropLayer(shown.art, shown.palette, shown.blurred, Modifier.matchParentSize().graphicsLayer { alpha = fade.value })
    }
}

/** One song's backdrop colours: palette gradient, stretched wash cover, veil and legibility shade. */
@Composable
private fun BackdropLayer(art: ImageBitmap?, palette: ArtPalette?, blurred: Boolean, modifier: Modifier = Modifier) {
    val primary = palette?.primary ?: Color(0xFF5B4A8A)
    val secondary = palette?.secondary ?: Color(0xFF33264F)
    val base = palette?.base ?: Color(0xFF171226)
    Box(modifier) {
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(0f to primary, 0.55f to secondary, 1f to lerp(secondary, base, 0.5f)),
            ),
        )
        if (art != null && blurred) {
            Image(
                bitmap = art,
                contentDescription = null,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    scaleX = 1.35f
                    scaleY = 1.35f
                },
                contentScale = ContentScale.Crop,
            )
        }
        // A light black veil softens the colours, like a blurred cover under the iOS 26 player.
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.10f)))
        // Legibility shade: a little deeper at the very top (status bar and grabber), barely
        // there in the middle, deeper under the deck where the small text sits.
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.26f),
                    0.16f to Color.Black.copy(alpha = 0.10f),
                    0.40f to Color.Black.copy(alpha = 0.04f),
                    0.60f to Color.Black.copy(alpha = 0.12f),
                    1f to Color.Black.copy(alpha = 0.50f),
                ),
            ),
        )
    }
}
