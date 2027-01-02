package app.phonokeep.player.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.zIndex
import app.phonokeep.player.data.Track
import app.phonokeep.player.library.trackArtistLinks
import app.phonokeep.player.lyrics.LyricsSource
import app.phonokeep.player.player.PlayerController
import app.phonokeep.player.player.RepeatMode
import app.phonokeep.player.player.SongSlidePart
import app.phonokeep.player.sleep.SleepTimerSession
import app.phonokeep.player.sleep.SleepTimerState
import app.phonokeep.player.ui.theme.AlloRound
import app.phonokeep.player.ui.theme.CodaLikeRed
import app.phonokeep.player.ui.theme.CodaTheme
import app.phonokeep.player.ui.theme.CodaType
import app.phonokeep.player.ui.theme.alloStyle
import app.phonokeep.player.ui.theme.sized
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.roundToInt

// ---------------------------------------------------------------------------
// Flagship player pieces, ported from Mochy's default flagship style.
// ---------------------------------------------------------------------------

/** Side margin of the player column and its controls on a phone. */
internal val PlayerHorizontalPadding = 32.dp

/** Round action buttons of the song info row (like, menu). */
internal val ActionButtonSize = 34.dp

/** Fill of a round action button at rest and while it is lit (toggled on, liked). */
internal val ActionButtonFill = Color.White.copy(alpha = 0.22f)
internal val ActionButtonLit = Color.White.copy(alpha = 0.38f)

internal fun mixF(from: Float, to: Float, by: Float): Float = from + (to - from) * by

internal fun smoothstepF(x: Float): Float {
    val t = x.coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/** Song clock of the flagship: m:ss, or h:mm:ss for long songs. */
internal fun flagshipTime(ms: Long): String {
    val total = ms.coerceAtLeast(0L) / 1000L
    val h = total / 3600L
    val m = (total % 3600L) / 60L
    val s = total % 60L
    val ss = if (s < 10L) "0$s" else "$s"
    val mm = if (h > 0L && m < 10L) "0$m" else "$m"
    return if (h > 0L) "$h:$mm:$ss" else "$mm:$ss"
}

private val flagshipTitleStyle = CodaType.CardTitle.sized(22f, weight = androidx.compose.ui.text.font.FontWeight.SemiBold, lineHeight = 27f)
private val flagshipArtistStyle = alloStyle(15f, 20f, androidx.compose.ui.text.font.FontWeight.Normal, tracking = 0.04f, roundness = AlloRound.Body)
private val flagshipMenuLabelStyle = alloStyle(14f, 19f, androidx.compose.ui.text.font.FontWeight.Medium, roundness = AlloRound.Label)
private val flagshipTimeStyle = CodaType.Caption.copy(fontSize = 13.sp, lineHeight = 16.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium)
private val flagshipHoldStyle = CodaType.Caption.copy(fontSize = 13.sp, lineHeight = 16.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
private val flagshipDeckLabelStyle = CodaType.Caption.copy(fontSize = 10.sp, lineHeight = 11.sp, letterSpacing = 0.6.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium)
private val flagshipDeckSongStyle = CodaType.Body.copy(fontSize = 15.sp, lineHeight = 18.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
private val flagshipDeckLyricStyle = CodaType.TrackTitle.copy(fontSize = 17.sp, lineHeight = 21.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)

// ---------------------------------------------------------------------------
// Transport: the design's play triangle and skip pair, their swaps and flight.
// ---------------------------------------------------------------------------

private const val DesignWidth = 1172f
private val ThreeCentres = floatArrayOf(0.215f, 0.5f, 0.785f)
private val ButtonTouch = 76.dp
private const val SkipDisabledAlpha = 0.36f

/** The play triangle of Mochy's flagship transport frame, viewport 119.25 x 131.26. */
private const val PlayPathData =
    "M108.75 47.4435C122.75 55.5264 122.75 75.7336 108.75 83.8165L31.5 128.417C17.5 136.5 0 126.396 0 110.23L0 21.0297C0 4.8639 17.5 -5.23975 31.5 2.8432L108.75 47.4435Z"

/** One triangle of the skip pair, viewport 96.32 x 116.66. */
private const val SkipPathData =
    "M89.517 45.7706C98.582 51.69 98.582 64.97 89.517 70.8894L23.201 114.194C13.224 120.709 0 113.55 0 101.634L0 15.0258C0 3.11 13.224 -4.0486 23.201 2.4664L89.517 45.7706Z"

/** The shapes of the transport row, as paths in their own design units. */
internal class TransportShapes(
    val play: Path,
    val playSize: Size,
    val skip: Path,
    val skipSize: Size,
    val skipStep: Float,
    val pairWidth: Float,
    val playShift: Float,
)

@Composable
internal fun rememberTransportShapes(): TransportShapes = remember {
    TransportShapes(
        play = PathParser().parsePathString(PlayPathData).toPath(),
        playSize = Size(119.25f, 131.26f),
        skip = PathParser().parsePathString(SkipPathData).toPath(),
        skipSize = Size(96.32f, 116.66f),
        skipStep = 61f,
        pairWidth = 157.32f,
        playShift = 12.88f,
    )
}

// Play and pause swapping: the glyph squeezes small, swaps while it's tiny, then bounces back past full size.
@Stable
internal class PlayGlyphState(playing: Boolean) {
    val squash = Animatable(1f)
    var showsPause by mutableStateOf(playing)
        private set

    suspend fun swapTo(playing: Boolean) {
        if (playing == showsPause && squash.value == 1f) return
        squash.animateTo(0.5f, tween(durationMillis = 110, easing = FastOutLinearInEasing))
        showsPause = playing
        squash.animateTo(1f, spring(dampingRatio = 0.34f, stiffness = 420f))
    }
}

@Composable
internal fun rememberPlayGlyph(playing: Boolean): PlayGlyphState {
    val state = remember { PlayGlyphState(playing) }
    LaunchedEffect(playing) { state.swapTo(playing) }
    return state
}

/** Play or pause centred on the slot's centre, one frame unit being [unit] px, squashed about that centre. */
internal fun DrawScope.drawPlayGlyph(
    shapes: TransportShapes,
    glyph: PlayGlyphState,
    unit: Float,
    color: Color,
) {
    val s = glyph.squash.value
    val cx = size.width / 2f
    val cy = size.height / 2f
    withTransform({ scale(s, s, Offset(cx, cy)) }) {
        if (glyph.showsPause) {
            drawPause(cx, cy, shapes.playSize.height * unit, color)
        } else {
            val w = shapes.playSize.width * unit
            val h = shapes.playSize.height * unit
            withTransform({
                translate(cx + shapes.playShift * unit - w / 2f, cy - h / 2f)
                scale(unit, unit, Offset.Zero)
            }) {
                drawPath(shapes.play, color)
            }
        }
    }
}

// Two thick bars with fully round ends, a narrow gap.
private fun DrawScope.drawPause(cx: Float, cy: Float, playHeight: Float, color: Color) {
    val barW = playHeight * 0.29f
    val barH = playHeight * 0.86f
    val gap = playHeight * 0.145f
    val radius = CornerRadius(barW / 2f)
    drawRoundRect(color, Offset(cx - gap / 2f - barW, cy - barH / 2f), Size(barW, barH), radius)
    drawRoundRect(color, Offset(cx + gap / 2f, cy - barH / 2f), Size(barW, barH), radius)
}

// A skip button's cycle: each press moves it one step on, a spring carrying it so quick presses run together.
@Stable
internal class SkipCycleState {
    val position = Animatable(0f)
    var target by mutableIntStateOf(0)
        private set

    suspend fun step() {
        target += 1
        position.animateTo(target.toFloat(), spring(dampingRatio = 0.6f, stiffness = 320f))
    }

    // How far into the newest step it is; a long way behind it just plays the steps it's still catching up on.
    fun phase(): Float {
        val f = position.value - (target - 1)
        return if (f >= 0f) f else position.value - kotlin.math.floor(position.value)
    }
}

// The two triangles at phase f: the front one runs off and shrinks away, the back one takes its place, a new one grows in behind.
internal fun DrawScope.drawSkipGlyph(
    shapes: TransportShapes,
    phase: Float,
    unit: Float,
    color: Color,
    backwards: Boolean,
) {
    val w = shapes.skipSize.width * unit
    val h = shapes.skipSize.height * unit
    val step = shapes.skipStep * unit
    val left = size.width / 2f - shapes.pairWidth * unit / 2f
    val top = size.height / 2f - h / 2f
    val f = phase.coerceAtLeast(0f)
    val gone = f.coerceAtMost(1f)
    withTransform({ if (backwards) scale(-1f, 1f, Offset(size.width / 2f, size.height / 2f)) }) {
        skipTriangle(shapes, left, top, w, h, unit, scale = f, alpha = (f * 2.5f).coerceIn(0f, 1f), color = color)
        skipTriangle(shapes, left + step * f, top, w, h, unit, scale = 1f, alpha = 1f, color = color)
        if (gone < 1f) {
            skipTriangle(shapes, left + step + step * 0.8f * gone, top, w, h, unit, scale = 1f - gone, alpha = 1f - gone, color = color)
        }
    }
}

private fun DrawScope.skipTriangle(
    shapes: TransportShapes,
    x: Float,
    y: Float,
    w: Float,
    h: Float,
    unit: Float,
    scale: Float,
    alpha: Float,
    color: Color,
) {
    if (scale <= 0.001f || alpha <= 0.001f) return
    withTransform({
        scale(scale, scale, Offset(x + w / 2f, y + h / 2f))
        translate(x, y)
        scale(unit, unit, Offset.Zero)
    }) {
        drawPath(shapes.skip, color, alpha = alpha)
    }
}

// The mini player's buttons: their centres on the sheet, how big their glyphs are there and their colour.
internal data class MiniButtons(
    val previous: Offset?,
    val play: Offset,
    val next: Offset,
    val playHeight: Dp,
    val skipWidth: Dp,
    val tint: Color,
)

// The open player's row: its shapes and one design unit of them.
internal data class OpenButtons(val shapes: TransportShapes, val unit: Dp)

internal enum class FlightPart { PREVIOUS, PLAY, NEXT }

/** [progress] is how far the sheet is open; while it moves one set of buttons is drawn over it and both ends hide their own. */
@Stable
internal class TransportFlight(internal val progress: () -> Float) {
    internal var leaves: MiniButtons? by mutableStateOf(null)
    internal var lands: OpenButtons? by mutableStateOf(null)

    // The sheet itself, what the open row's spots are measured from, so its rising never moves them.
    internal var root: LayoutCoordinates? by mutableStateOf(null)
    internal val spots = mutableStateMapOf<FlightPart, LayoutCoordinates>()

    internal val previousCycle = SkipCycleState()
    internal val nextCycle = SkipCycleState()

    /** True from the first sliver of the open until the buttons are in place. */
    internal val flying: Boolean by derivedStateOf {
        leaves != null && lands != null && root != null && spots.size == FlightPart.entries.size &&
            progress().let { it > 0.001f && it < LandedAt }
    }
}

// A quarter of a dp from the end on any phone, so the real buttons take over without a step.
private const val LandedAt = 0.9995f

// Room for the biggest glyph at its full size, a see-through layer cuts off what's past its edge.
private val FlightBox = 96.dp

/** Tells the flight what the open row looks like, and that it's gone once it leaves. */
@Composable
internal fun FlightLanding(flight: TransportFlight, shapes: TransportShapes, unit: Dp) {
    val row = OpenButtons(shapes, unit)
    SideEffect { if (flight.lands != row) flight.lands = row }
    DisposableEffect(flight) {
        onDispose {
            flight.lands = null
            flight.spots.clear()
        }
    }
}

/** One of the open row's buttons: says where it sits and stays hidden until its travelling copy gets there. */
internal fun Modifier.landingSpot(flight: TransportFlight?, part: FlightPart): Modifier = if (flight == null) this else this
    .onPlaced { flight.spots[part] = it }
    .graphicsLayer { alpha = if (flight.flying) 0f else 1f }

private fun sheetBackdropAlpha(p: Float): Float = smoothstepF(p.coerceIn(0f, 1f) / 0.18f)

private fun buttonDrop(p: Float): Float = p + 0.35f * p * (1f - p)

/** The travelling buttons, over the mini player and the open one; [shown] is how much of the open row is up. */
@Composable
internal fun FlyingTransport(flight: TransportFlight, shown: () -> Float, player: PlayerController) {
    Box(Modifier.fillMaxSize().onPlaced { flight.root = it }) {
        val row = flight.lands ?: return@Box
        val glyph = rememberPlayGlyph(player.isPlaying)
        val shapes = row.shapes

        FlyingPart(
            flight, FlightPart.PREVIOUS, shown,
            miniUnit = { it.skipWidth / shapes.pairWidth },
            endAlpha = 1f,
        ) { color -> drawSkipGlyph(shapes, flight.previousCycle.phase(), row.unit.toPx(), color, backwards = true) }

        FlyingPart(
            flight, FlightPart.NEXT, shown,
            miniUnit = { it.skipWidth / shapes.pairWidth },
            endAlpha = 1f,
        ) { color -> drawSkipGlyph(shapes, flight.nextCycle.phase(), row.unit.toPx(), color, backwards = false) }

        FlyingPart(
            flight, FlightPart.PLAY, shown,
            miniUnit = { it.playHeight / shapes.playSize.height },
            endAlpha = 1f,
        ) { color -> drawPlayGlyph(shapes, glyph, row.unit.toPx(), color) }
    }
}

// Drawn once at its landing size and only scaled down from there, so it stays sharp all the way.
@Composable
private fun FlyingPart(
    flight: TransportFlight,
    part: FlightPart,
    shown: () -> Float,
    miniUnit: (MiniButtons) -> Dp,
    endAlpha: Float,
    draw: DrawScope.(Color) -> Unit,
) {
    Spacer(
        Modifier
            .size(FlightBox)
            .graphicsLayer { fly(flight, part, shown, miniUnit, endAlpha) }
            .drawBehind {
                val tint = flight.leaves?.tint ?: Color.White
                draw(lerp(tint, Color.White, sheetBackdropAlpha(flight.progress())))
            },
    )
}

private fun GraphicsLayerScope.fly(
    flight: TransportFlight,
    part: FlightPart,
    shown: () -> Float,
    miniUnit: (MiniButtons) -> Dp,
    endAlpha: Float,
) {
    val leaves = flight.leaves
    val lands = flight.lands
    val root = flight.root
    val spot = flight.spots[part]
    if (!flight.flying || leaves == null || lands == null || root == null || spot == null || !root.isAttached || !spot.isAttached) {
        alpha = 0f
        return
    }
    val p = flight.progress()
    val own = when (part) {
        FlightPart.PREVIOUS -> leaves.previous
        FlightPart.PLAY -> leaves.play
        FlightPart.NEXT -> leaves.next
    }
    // A back button the pill hasn't got comes out from under play.
    val from = own ?: leaves.play
    val to = root.localPositionOf(spot, Offset(spot.size.width / 2f, spot.size.height / 2f))
    val scale = mixF(miniUnit(leaves) / lands.unit, 1f, p)
    scaleX = scale
    scaleY = scale
    translationX = mixF(from.x, to.x, p) - size.width / 2f
    translationY = mixF(from.y, to.y, buttonDrop(p)) - size.height / 2f
    val out = if (own == null) smoothstepF((p - 0.25f) / 0.5f) else 1f
    // With the open row hidden the travelling one goes too, but the pill always gets its buttons back.
    val up = maxOf(shown(), 1f - p / 0.5f).coerceIn(0f, 1f)
    alpha = out * up * mixF(1f, endAlpha, p)
}

/** Holds a skip button to change the playback speed: back 0.5x, next 2x. */
internal class HoldSpeed(private val apply: (Float, Boolean) -> Unit) {
    private var saved = 0f

    fun start(factor: Float) {
        if (saved == 0f) saved = 1f
        apply((saved * factor).coerceIn(0.25f, 4f), false)
    }

    fun end() {
        if (saved == 0f) return
        saved = 0f
        apply(1f, false)
    }
}

// Each child centred on its share of the width, all on one centre line.
@Composable
private fun SlotRow(centres: FloatArray, content: @Composable () -> Unit) {
    Layout(content = content, modifier = Modifier.fillMaxWidth()) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val placeables = measurables.map { it.measure(loose) }
        val height = placeables.maxOfOrNull { it.height } ?: 0
        val width = constraints.maxWidth
        layout(width, height) {
            placeables.forEachIndexed { i, p ->
                val x = (width * centres.getOrElse(i) { 0.5f } - p.width / 2f).roundToInt()
                p.place(x, (height - p.height) / 2)
            }
        }
    }
}

// Shrinks a little under the finger and springs back, read while drawing only.
@Composable
private fun pressScale(source: MutableInteractionSource): () -> Float {
    val pressed by source.collectIsPressedAsState()
    val scale = animateFloatAsState(
        targetValue = if (pressed) 0.86f else 1f,
        animationSpec = spring(dampingRatio = 0.54f, stiffness = 720f),
        label = "flagshipPress",
    )
    return { scale.value }
}

/** The flagship transport row: previous, play/pause and next, big and centred on their shares of the width. */
@Composable
internal fun FlagshipTransportRow(
    player: PlayerController,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    flight: TransportFlight? = null,
) {
    val shapes = rememberTransportShapes()
    val hold = remember(player) { HoldSpeed { speed, songOnly -> player.setPlaybackSpeed(speed, songOnly) } }
    DisposableEffect(hold) { onDispose { hold.end() } }
    val view = LocalView.current
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val unit = (maxWidth / DesignWidth).coerceIn(if (compact) 0.14.dp else 0.18.dp, 0.42.dp)
        val touch = minOf(if (compact) 50.dp else ButtonTouch, maxWidth * 0.27f).coerceAtLeast(36.dp)
        if (flight != null) FlightLanding(flight, shapes, unit)
        val queue = player.queue
        val canPrev = queue.currentIndex > 0 || player.repeatMode != RepeatMode.Off || player.history.isNotEmpty()
        val canNext = queue.currentIndex in 0 until queue.items.lastIndex || player.repeatMode != RepeatMode.Off
        SlotRow(ThreeCentres) {
            SkipButton(
                shapes = shapes, unit = unit, backwards = true, flight = flight, compact = compact,
                enabled = canPrev,
                onClick = {
                    CodaHaptics.tick(view)
                    player.previous()
                },
                onHoldStart = { hold.start(0.5f) },
                onHoldEnd = hold::end,
                holdLabel = "0.5×", holdPulseMs = 900L,
                description = "Previous song",
                touch = touch,
            )
            PlayButton(
                shapes = shapes, unit = unit, playing = player.isPlaying, flight = flight, compact = compact,
                onClick = {
                    CodaHaptics.tick(view)
                    player.togglePlayPause()
                },
                touch = touch,
            )
            SkipButton(
                shapes = shapes, unit = unit, backwards = false, flight = flight, compact = compact,
                enabled = canNext,
                onClick = {
                    CodaHaptics.tick(view)
                    player.next()
                },
                onHoldStart = { hold.start(2f) },
                onHoldEnd = hold::end,
                holdLabel = "2×", holdPulseMs = 420L,
                description = "Next song",
                touch = touch,
            )
        }
    }
}

@Composable
private fun PlayButton(
    shapes: TransportShapes,
    unit: Dp,
    playing: Boolean,
    onClick: () -> Unit,
    touch: Dp,
    compact: Boolean,
    flight: TransportFlight? = null,
) {
    val source = remember { MutableInteractionSource() }
    val press = pressScale(source)
    val glyph = rememberPlayGlyph(playing)
    val description = if (playing) "Pause" else "Play"
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .landingSpot(flight, FlightPart.PLAY)
            .size(touch)
            .graphicsLayer {
                val s = press()
                scaleX = s
                scaleY = s
            }
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
    ) {
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind { drawPlayGlyph(shapes, glyph, unit.toPx(), Color.White) },
        )
    }
}

@Composable
private fun SkipButton(
    shapes: TransportShapes,
    unit: Dp,
    backwards: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    onHoldStart: () -> Unit,
    onHoldEnd: () -> Unit,
    holdLabel: String,
    holdPulseMs: Long,
    description: String,
    touch: Dp,
    compact: Boolean,
    flight: TransportFlight? = null,
) {
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val cycle = remember(flight, backwards) { (if (backwards) flight?.previousCycle else flight?.nextCycle) ?: SkipCycleState() }
    val press = remember { Animatable(1f) }
    var pressed by remember { mutableStateOf(false) }
    var holding by remember { mutableStateOf(false) }
    // The triangles keep running while it's held, so the button itself shows it's going faster or slower.
    LaunchedEffect(holding) {
        while (holding) {
            launch { cycle.step() }
            delay(holdPulseMs)
        }
    }
    val badgeState = animateFloatAsState(
        targetValue = if (holding) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 520f),
        label = "flagshipHoldBadge",
    )
    val showBadge by remember { derivedStateOf { badgeState.value > 0.01f } }
    val holdMs = if (compact) 380L else 420L
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .landingSpot(flight, if (backwards) FlightPart.PREVIOUS else FlightPart.NEXT)
            .size(touch)
            .graphicsLayer {
                scaleX = press.value
                scaleY = press.value
                alpha = if (enabled) 1f else SkipDisabledAlpha
            }
            .pointerInput(enabled, holdMs) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown()
                    pressed = true
                    scope.launch { press.animateTo(0.86f, spring(dampingRatio = 0.54f, stiffness = 720f)) }
                    var held = false
                    val up = withTimeoutOrNull(holdMs) {
                        while (true) {
                            val event = awaitPointerEvent()
                            val ch = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!ch.pressed) return@withTimeoutOrNull ch
                        }
                        null
                    }
                    if (up == null) {
                        // Still down after the hold delay: press and hold.
                        held = true
                        holding = true
                        onHoldStart()
                        while (true) {
                            val event = awaitPointerEvent()
                            val ch = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!ch.pressed) break
                        }
                        holding = false
                        onHoldEnd()
                    } else {
                        if (up.pressed.not()) {
                            scope.launch { cycle.step() }
                            onClick()
                        }
                    }
                    pressed = false
                    scope.launch { press.animateTo(1f, spring(dampingRatio = 0.54f, stiffness = 720f)) }
                }
            }
            .semantics {
                contentDescription = description
                role = Role.Button
                onClick {
                    scope.launch { cycle.step() }
                    CodaHaptics.tick(view)
                    onClick()
                    true
                }
            },
    ) {
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind { drawSkipGlyph(shapes, cycle.phase(), unit.toPx(), Color.White, backwards) },
        )
        if (showBadge) {
            CodaText(
                holdLabel,
                style = flagshipHoldStyle,
                color = Color.Black,
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .graphicsLayer {
                        val b = badgeState.value
                        alpha = b.coerceIn(0f, 1f)
                        val s = 0.6f + 0.4f * b
                        scaleX = s
                        scaleY = s
                        translationY = -(4.dp.toPx() + 12.dp.toPx() * b)
                    }
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.92f))
                    .padding(horizontal = 9.dp, vertical = 2.dp),
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Song info row: title, artist, like button and the chevron that opens the menu.
// ---------------------------------------------------------------------------

internal val flagshipLikeLabel = { liked: Boolean -> if (liked) "Remove from Liked Songs" else "Add to Liked Songs" }

/** Round like button of the flagship: an outline heart at rest, a filled one when liked. */
@Composable
internal fun FlagshipLikeButton(
    liked: Boolean,
    likeBurst: LikeBurstState?,
    slot: LikeSlot,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tint by animateColorAsState(
        targetValue = if (liked) Color.White else Color.White.copy(alpha = 0.88f),
        animationSpec = tween(220, easing = CodaMotion.Ease),
        label = "flagshipLikeTint",
    )
    val fill by animateColorAsState(
        targetValue = if (liked) ActionButtonLit else ActionButtonFill,
        animationSpec = tween(220, easing = CodaMotion.Ease),
        label = "flagshipLikeFill",
    )
    val label = if (liked) "Remove from Liked Songs" else "Add to Liked Songs"
    Box(
        modifier = modifier
            .size(ActionButtonSize)
            .likeButtonTarget(likeBurst, slot)
            .clip(CircleShape)
            .background(fill)
            .tap(onClick = onClick, pressedScale = 0.88f)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        FlagshipHeartIcon(filled = liked, tint = tint, size = 18.dp)
    }
}

private const val HeartPathData =
    "M240,102c0,70-103.79,126.66-108.21,129a8,8,0,0,1-7.58,0C119.79,228.66,16,172,16,102A62.07,62.07,0,0,1,78,40c20.65,0,38.73,8.88,50,23.89C139.27,48.88,157.35,40,178,40A62.07,62.07,0,0,1,240,102Z"

/** The flagship's heart: filled when liked, a clean outline when not. */
@Composable
internal fun FlagshipHeartIcon(filled: Boolean, tint: Color, size: Dp, modifier: Modifier = Modifier) {
    val path = remember { PathParser().parsePathString(HeartPathData).toPath() }
    androidx.compose.foundation.Canvas(modifier.size(size)) {
        val s = this.size.width / 256f
        withTransform({ scale(s, s, Offset.Zero) }) {
            if (filled) {
                drawPath(path, tint)
            } else {
                drawPath(
                    path,
                    tint,
                    style = Stroke(width = 2.dp.toPx() / s, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
        }
    }
}

/** Round chevron button: points up at rest and turns down while its menu is open. */
@Composable
internal fun FlagshipChevronButton(
    open: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val turn by animateFloatAsState(
        targetValue = if (open) 180f else 0f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 480f),
        label = "chevronTurn",
    )
    Box(
        modifier = modifier
            .size(ActionButtonSize)
            .clip(CircleShape)
            .background(ActionButtonFill)
            .tap(onClick = onClick, pressedScale = 0.88f)
            .semantics { contentDescription = "More options" },
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.foundation.Canvas(Modifier.size(18.dp)) {
            val w = size.width
            val h = size.height
            val stroke = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            withTransform({ rotate(turn, Offset(w / 2f, h / 2f)) }) {
                val chevron = Path().apply {
                    moveTo(w * 0.16f, h * 0.62f)
                    lineTo(w * 0.5f, h * 0.28f)
                    lineTo(w * 0.84f, h * 0.62f)
                }
                drawPath(chevron, Color.White.copy(alpha = 0.92f), style = stroke)
            }
        }
    }
}

/** Title and artist of the song, the way the flagship sets them over the melted cover. */
@Composable
internal fun FlagshipTitleBlock(
    controller: CodaController,
    track: Track,
    modifier: Modifier = Modifier,
    onTitlePlaced: (Offset) -> Unit = {},
) {
    Column(modifier) {
        Box(Modifier.onGloballyPositioned { onTitlePlaced(it.positionInRoot()) }) {
            MarqueeText(
                text = track.title,
                style = flagshipTitleStyle,
                color = Color.White,
            )
        }
        ArtistLinks(
            controller = controller,
            track = track,
            color = Color.White.copy(alpha = 0.70f),
            style = flagshipArtistStyle,
        )
    }
}

// ---------------------------------------------------------------------------
// Seek block: the bar opens under the finger, stretches past its ends, and
// its times grow and drop as the bar opens.
// ---------------------------------------------------------------------------

private val SeekStretchMax = 26.dp
private val TimeDrop = 4.dp
private const val TimeGrow = 0.1f
private const val TimeRestAlpha = 0.85f
private val BarRest = Color.White.copy(alpha = 0.34f)
private val BarFill = Color.White
private val SeekExpandSpring = spring<Float>(dampingRatio = 0.62f, stiffness = 520f, visibilityThreshold = 0.001f)

@Composable
internal fun FlagshipSeekBlock(
    player: PlayerController,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = PlayerHorizontalPadding,
) {
    val view = LocalView.current
    val duration = player.durationMs
    var position by remember { mutableLongStateOf(player.positionMs) }
    var drag by remember { mutableStateOf<Float?>(null) }
    var pendingSeek by remember { mutableStateOf<Long?>(null) }
    var dragging by remember { mutableStateOf(false) }
    val expand = remember { Animatable(0f) }
    val stretch = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val lastBucket = remember { intArrayOf(Int.MIN_VALUE) }

    LaunchedEffect(player) {
        while (true) {
            position = player.positionMs
            pendingSeek?.let { if (abs(player.positionMs - it) < 1_500L) pendingSeek = null }
            delay(33)
        }
    }
    LaunchedEffect(pendingSeek) {
        if (pendingSeek == null) return@LaunchedEffect
        delay(1_500)
        pendingSeek = null
    }
    val shownMs = drag?.let { if (duration > 0) (it.coerceIn(0f, 1f) * duration).toLong() else 0L }
        ?: pendingSeek
        ?: position
    val fraction = when {
        drag != null -> drag!!
        duration > 0L -> ((pendingSeek ?: position).toFloat() / duration).coerceIn(0f, 1f)
        else -> 0f
    }
    val elapsed = flagshipTime(shownMs)
    val total = flagshipTime(duration)

    Column(modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
                .padding(horizontal = horizontalPadding),
        ) {
            androidx.compose.foundation.Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(duration) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            down.consume()
                            val width = size.width.toFloat().coerceAtLeast(1f)
                            val maxStretch = SeekStretchMax.toPx()
                            if (!dragging) {
                                dragging = true
                                scope.launch { expand.animateTo(1f, SeekExpandSpring) }
                            }
                            CodaHaptics.tick(view)
                            lastBucket[0] = (down.position.x / width * 20f).toInt()
                            var raw = down.position.x / width
                            drag = raw.coerceIn(0f, 1f)
                            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                val over = when {
                                    raw < 0f -> (raw * width).coerceAtLeast(-maxStretch)
                                    raw > 1f -> ((raw - 1f) * width).coerceAtMost(maxStretch)
                                    else -> 0f
                                }
                                stretch.snapTo(over)
                            }
                            while (true) {
                                val event = awaitPointerEvent()
                                val ch = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!ch.pressed) break
                                raw = ch.position.x / width
                                drag = raw.coerceIn(0f, 1f)
                                val bucket = (raw.coerceIn(0f, 1f) * 20f).toInt()
                                if (bucket != lastBucket[0]) {
                                    lastBucket[0] = bucket
                                    CodaHaptics.tick(view)
                                }
                                scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                    val over = when {
                                        raw < 0f -> (raw * width).coerceAtLeast(-maxStretch)
                                        raw > 1f -> ((raw - 1f) * width).coerceAtMost(maxStretch)
                                        else -> 0f
                                    }
                                    stretch.snapTo(over)
                                }
                                ch.consume()
                            }
                            val target = if (duration > 0L) (raw.coerceIn(0f, 1f) * duration).toLong() else 0L
                            lastBucket[0] = Int.MIN_VALUE
                            drag = null
                            dragging = false
                            CodaHaptics.tick(view)
                            player.seekTo(target)
                            pendingSeek = target
                            scope.launch { expand.animateTo(0f, SeekExpandSpring) }
                            scope.launch { stretch.animateTo(0f, spring(dampingRatio = 0.45f, stiffness = 420f)) }
                        }
                    }
                    .semantics {
                        contentDescription = "Playback position"
                        progressBarRangeInfo = ProgressBarRangeInfo(fraction.coerceIn(0f, 1f), 0f..1f)
                        stateDescription = "$elapsed of $total"
                        setProgress { value ->
                            val target = (value.coerceIn(0f, 1f) * duration).toLong()
                            player.seekTo(target)
                            pendingSeek = target
                            true
                        }
                    },
            ) {
                val w = size.width
                val h = size.height
                val cy = h / 2f
                val e = expand.value
                val barH = mixF(5.dp.toPx(), 9.dp.toPx(), e)
                val r = CornerRadius(barH / 2f)
                val s = stretch.value
                val left = if (s < 0f) s else 0f
                val right = w + if (s > 0f) s else 0f
                drawRoundRect(BarRest, Offset(left, cy - barH / 2f), Size(right - left, barH), r)
                val fillRight = left + (right - left) * fraction.coerceIn(0f, 1f)
                if (fillRight > left + 0.5f) {
                    drawRoundRect(BarFill, Offset(left, cy - barH / 2f), Size(fillRight - left, barH), r)
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPadding + 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val e = expand.value
            val s = stretch.value
            val scale = 1f + TimeGrow * e
            val alpha = TimeRestAlpha + (1f - TimeRestAlpha) * e
            CodaText(
                elapsed,
                style = flagshipTimeStyle,
                color = Color.White.copy(alpha = alpha),
                maxLines = 1,
                modifier = Modifier.graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationY = -TimeDrop.toPx() * e
                    translationX = if (s < 0f) s else 0f
                    transformOrigin = TransformOrigin(0f, 0.5f)
                },
            )
            CodaText(
                total,
                style = flagshipTimeStyle,
                color = Color.White.copy(alpha = alpha),
                maxLines = 1,
                modifier = Modifier.graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationY = -TimeDrop.toPx() * e
                    translationX = if (s > 0f) s else 0f
                    transformOrigin = TransformOrigin(1f, 0.5f)
                },
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Bottom card deck: lyrics ticker in front, the next song peeking behind.
// ---------------------------------------------------------------------------

internal val PlayerCardHeight = 46.dp
internal val PlayerCardCorner = 24.dp
internal val PeekOffset = 7.dp
internal val PlayerDeckHeight = PlayerCardHeight + PeekOffset
private val BottomBleed = 100.dp
private val DeckArtworkSize = 28.dp
private val DeckArtworkShape = RoundedCornerShape(DeckArtworkSize * 0.3f)
private val PeekInset = 10.dp
private const val BackCardScale = 0.94f
private val FlipDistance = 70.dp
private val LyricContentStart = 18.dp
private val QueueContentStart = 14.dp

/** Front and back fill and border of a deck card: front at rest, back behind it. */
private const val FrontFill = 0.025f
private const val FrontBorder = 0.08f
private const val BackFill = 0.012f
private const val BackBorder = 0.04f
private val CardBorderWidth = 1.15.dp

/**
 * The flagship card deck under the controls: a lyric ticker card in front of a card that
 * shows the next song, peeking over its top edge. Swipe up to bring the other card to the
 * front, or tap to open the front card's page.
 */
@Composable
internal fun FlagshipDeck(
    controller: CodaController,
    track: Track,
    onOpenPage: (NowPlayingMode) -> Unit,
    onDeckRect: (Rect) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val density = LocalDensity.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val player = controller.player
    val queue = player.queue
    var frontQueue by remember { mutableStateOf(false) }
    val flip = remember { Animatable(0f) }
    val flipDistancePx = with(density) { FlipDistance.toPx() }

    val nextTrack = remember(queue.items, queue.currentIndex, player.repeatMode) {
        val items = queue.items
        val next = items.getOrNull(queue.currentIndex + 1)
        next ?: if (player.repeatMode != RepeatMode.Off && items.size > 1) items.firstOrNull() else null
    }
    // The current lyric line, read a few times a second from the song's own lyrics.
    var lines by remember(track.id) { mutableStateOf<List<Pair<Long, String>>>(emptyList()) }
    var lyricLine by remember(track.id) { mutableStateOf("") }
    LaunchedEffect(track.id) {
        val lyrics = runCatching { LyricsSource.load(controller.context, track) }.getOrNull()
        lines = lyrics?.lines.orEmpty().mapNotNull { line ->
            val time = line.timeMs ?: return@mapNotNull null
            if (line.text.isBlank()) null else time to line.text
        }
        lyricLine = currentLyricLine(lines, 0L)
    }
    LaunchedEffect(track.id, lines) {
        while (true) {
            lyricLine = currentLyricLine(lines, player.positionMs)
            delay(120)
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(PlayerDeckHeight)
            .onGloballyPositioned { coords ->
                val bounds = coords.boundsInRoot()
                val cardH = with(density) { PlayerCardHeight.toPx() }
                val bleed = with(density) { BottomBleed.toPx() }
                onDeckRect(Rect(bounds.left, bounds.bottom - cardH, bounds.right, bounds.bottom + bleed))
            }
            // Upward drag flips the cards; a downward drag is left for the sheet to close.
            .pointerInput(Unit) {
                val slop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var claimed = false
                    var travelled = 0f
                    var dragAccum = 0f
                    val tracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        val dy = change.positionChange().y
                        travelled += dy
                        if (!claimed) {
                            if (travelled < -slop) {
                                claimed = true
                                dragAccum = 0f
                                tracker.resetTracking()
                            } else if (travelled > slop) {
                                break
                            }
                        }
                        if (claimed) {
                            change.consume()
                            tracker.addPosition(change.uptimeMillis, change.position)
                            dragAccum += -dy
                            val frac = (abs(dragAccum) / flipDistancePx).coerceIn(0f, 1f)
                            val target = if (!frontQueue) frac else 1f - frac
                            scope.launch(start = CoroutineStart.UNDISPATCHED) { flip.snapTo(target) }
                        }
                    }
                    if (claimed) {
                        val velPx = -tracker.calculateVelocity().y
                        val velProgress = (velPx / flipDistancePx.coerceAtLeast(1f)).coerceIn(-6f, 6f)
                        val shouldFlip = abs(dragAccum) >= flipDistancePx * 0.35f || velProgress > 1.8f
                        val wasQueue = frontQueue
                        if (shouldFlip) {
                            CodaHaptics.tick(view)
                            frontQueue = !frontQueue
                        }
                        val signedVel = if (!wasQueue) velProgress else -velProgress
                        scope.launch {
                            flip.animateTo(if (frontQueue) 1f else 0f, spring(dampingRatio = 0.78f, stiffness = 340f), initialVelocity = signedVel)
                        }
                    }
                }
            },
    ) {
        val order = if (frontQueue) listOf(false, true) else listOf(true, false)
        for (queueCard in order) {
            key(queueCard) {
                DeckCard(
                    queueCard = queueCard,
                    frontness = { if (queueCard) flip.value else 1f - flip.value },
                    compact = compact,
                    onClick = {
                        CodaHaptics.tick(view)
                        onOpenPage(if (queueCard) NowPlayingMode.Queue else NowPlayingMode.Lyrics)
                    },
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(PlayerCardHeight),
                ) {
                    if (queueCard) {
                        DeckNextSong(track = nextTrack)
                    } else {
                        DeckLyricTicker(text = lyricLine, hasLyrics = lines.isNotEmpty())
                    }
                }
            }
        }
    }
}

private fun currentLyricLine(lines: List<Pair<Long, String>>, positionMs: Long): String {
    if (lines.isEmpty()) return ""
    var current = ""
    for (line in lines) {
        if (line.first <= positionMs + 150L) current = line.second else break
    }
    return current.ifEmpty { lines.first().second }
}

@Composable
private fun DeckCard(
    queueCard: Boolean,
    frontness: () -> Float,
    compact: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val label = if (queueCard) "Queue" else "Lyrics"
    val cardModifier = modifier
        .graphicsLayer {
            val f = frontness().coerceIn(0f, 1f)
            val scale = mixF(BackCardScale, 1f, f)
            scaleX = scale
            scaleY = scale
            translationY = -mixF(PeekOffset.toPx(), 0f, f)
            transformOrigin = TransformOrigin(0.5f, 1f)
        }
        .drawBehind {
            val f = frontness().coerceIn(0f, 1f)
            val inset = mixF(PeekInset.toPx(), 0f, f)
            val corner = PlayerCardCorner.toPx()
            val scale = mixF(BackCardScale, 1f, f)
            val otherF = 1f - f
            val otherScale = mixF(BackCardScale, 1f, otherF)
            val peek = PeekOffset.toPx()
            val thisTop = size.height * scale + mixF(peek, 0f, f)
            val otherTop = size.height * otherScale + mixF(peek, 0f, otherF)
            val exposed = (thisTop - otherTop) / scale
            val bottom = size.height + BottomBleed.toPx()
            val visibleBottom = if (exposed > 0f) minOf(exposed, bottom) else bottom
            if (visibleBottom <= 0f) return@drawBehind
            clipRect(bottom = visibleBottom) {
                val topLeft = Offset(inset, 0f)
                val cardSize = Size(size.width - inset * 2f, bottom)
                drawRoundRect(
                    color = Color.White.copy(alpha = mixF(BackFill, FrontFill, f)),
                    topLeft = topLeft,
                    size = cardSize,
                    cornerRadius = CornerRadius(corner, corner),
                )
                drawRoundRect(
                    color = Color.White.copy(alpha = mixF(BackBorder, FrontBorder, f)),
                    topLeft = topLeft,
                    size = cardSize,
                    cornerRadius = CornerRadius(corner, corner),
                    style = Stroke(width = CardBorderWidth.toPx()),
                )
            }
        }
        .clip(RoundedCornerShape(topStart = PlayerCardCorner, topEnd = PlayerCardCorner))
        .clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            role = Role.Button,
            onClickLabel = if (queueCard) "Open queue" else "Open lyrics",
            onClick = onClick,
        )
        .semantics { contentDescription = label }
    Box(cardModifier) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val f = frontness().coerceIn(0f, 1f)
                    alpha = f * f * (3f - 2f * f)
                },
            content = content,
        )
    }
}

@Composable
private fun DeckLyricTicker(text: String, hasLyrics: Boolean) {
    Box(
        modifier = Modifier.fillMaxSize().padding(start = LyricContentStart, end = LyricContentStart),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (text.isNotEmpty()) {
            Crossfade(targetState = text, animationSpec = tween(260, easing = CodaMotion.Ease), label = "deckLyric") { line ->
                CodaText(
                    line,
                    style = flagshipDeckLyricStyle,
                    color = Color.White.copy(alpha = 0.92f),
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
            }
        } else {
            CodaText(
                if (hasLyrics) "" else "Lyrics",
                style = flagshipDeckLyricStyle,
                color = Color.White.copy(alpha = 0.5f),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun DeckNextSong(track: Track?) {
    val art = if (track != null) rememberTrackArt(track, 96) else null
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().height(PlayerCardHeight).padding(horizontal = QueueContentStart),
    ) {
        if (track != null) {
            ArtworkImage(
                art,
                Modifier.size(DeckArtworkSize),
                corner = DeckArtworkSize * 0.3f,
                seed = track.album.ifBlank { track.title },
                glyph = CodaIcons.MusicNote,
                glyphSize = 12.dp,
            )
        } else {
            Box(Modifier.size(DeckArtworkSize).clip(DeckArtworkShape).background(Color.White.copy(alpha = 0.10f)))
        }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f).clipToBounds()) {
            CodaText(
                "NEXT SONG",
                style = flagshipDeckLabelStyle,
                color = Color.White.copy(alpha = 0.5f),
                maxLines = 1,
            )
            CodaText(
                if (track != null) listOfNotNull(track.title, track.artist.takeIf { it.isNotBlank() }).joinToString(" - ") else "End of queue",
                style = flagshipDeckSongStyle,
                color = if (track != null) Color.White else Color.White.copy(alpha = 0.55f),
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Expand menu of the chevron: shuffle, repeat, sleep timer, output and more.
// ---------------------------------------------------------------------------

@Composable
internal fun FlagshipExpandMenu(
    controller: CodaController,
    track: Track,
    chevronBounds: Rect?,
    rootHeightPx: Float,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val player = controller.player
    val density = LocalDensity.current
    val view = LocalView.current
    val bg = remember { Animatable(0f) }
    val itemAnims = remember { List(5) { Animatable(0f) } }
    LaunchedEffect(Unit) {
        launch { bg.animateTo(0.34f, tween(220)) }
        itemAnims.forEachIndexed { i, a ->
            launch {
                delay(i * 32L)
                a.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 460f))
            }
        }
    }
    // The menu grows upward from just above the chevron.
    val bottomPad: Dp = if (chevronBounds != null && rootHeightPx > 0f) {
        ((rootHeightPx - chevronBounds.top) / density.density).toFloat().dp + 14.dp
    } else {
        0.dp
    }
    val dim by remember { derivedStateOf { bg.value } }
    Box(
        modifier = modifier
            .fillMaxSize()
            .drawBehind { drawRect(Color.Black.copy(alpha = dim)) }
            .pointerInput(Unit) { detectTapGestures(onTap = { onDismiss() }) },
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = PlayerHorizontalPadding, bottom = bottomPad)
                .widthIn(max = 320.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.End,
        ) {
            val lit = { on: Boolean -> if (on) ActionButtonLit else ActionButtonFill }
            MenuToggleItem(
                label = "Shuffle", description = "Shuffle", icon = CodaIcons.Shuffle,
                on = player.queue.shuffled, fill = lit(player.queue.shuffled),
                anim = { itemAnims[0].value },
                onToggle = {
                    CodaHaptics.tick(view)
                    player.setShuffle(!player.queue.shuffled)
                },
            )
            val repeat = player.repeatMode
            MenuToggleItem(
                label = if (repeat == RepeatMode.One) "Repeat one" else "Repeat",
                description = if (repeat == RepeatMode.One) "Repeat one" else "Repeat",
                icon = if (repeat == RepeatMode.One) CodaIcons.RepeatOne else CodaIcons.Repeat,
                on = repeat != RepeatMode.Off, fill = lit(repeat != RepeatMode.Off),
                anim = { itemAnims[1].value },
                onToggle = {
                    CodaHaptics.tick(view)
                    player.cycleRepeat()
                },
            )
            MenuActionItem(
                label = "Sleep timer", icon = CodaIcons.Moon,
                anim = { itemAnims[2].value },
                onClick = {
                    onDismiss()
                    controller.sheet = CodaSheetState.SleepTimer
                },
            )
            MenuActionItem(
                label = "Device output", icon = CodaIcons.Device,
                anim = { itemAnims[3].value },
                onClick = {
                    onDismiss()
                    controller.sheet = CodaSheetState.AudioOutput
                },
            )
            MenuActionItem(
                label = "More options", icon = CodaIcons.More,
                anim = { itemAnims[4].value },
                onClick = {
                    onDismiss()
                    controller.sheet = CodaSheetState.NowPlayingMore(track)
                },
            )
        }
    }
}

@Composable
private fun MenuItemRow(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    active: Boolean,
    anim: () -> Float,
    modifier: Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .graphicsLayer {
                val a = anim().coerceIn(0f, 1.25f)
                alpha = a.coerceIn(0f, 1f)
                translationY = (1f - a) * 26.dp.toPx()
                val s = 0.75f + 0.25f * a
                scaleX = s
                scaleY = s
                transformOrigin = TransformOrigin(1f, 0.5f)
            }
            .padding(vertical = 2.dp),
    ) {
        CodaText(
            label,
            style = flagshipMenuLabelStyle,
            color = Color.White.copy(alpha = 0.92f),
            maxLines = 1,
        )
        Box(
            modifier = Modifier.size(ActionButtonSize).clip(CircleShape).background(if (active) ActionButtonLit else ActionButtonFill),
            contentAlignment = Alignment.Center,
        ) {
            CodaIcon(icon, if (active) Color.White else Color.White.copy(alpha = 0.85f), size = 18.dp)
        }
    }
}

@Composable
private fun MenuToggleItem(
    label: String,
    description: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    on: Boolean,
    fill: Color,
    anim: () -> Float,
    onToggle: () -> Unit,
) {
    val state = if (on) ToggleableState.On else ToggleableState.Off
    MenuItemRow(
        label = label,
        icon = icon,
        active = on,
        anim = anim,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(role = Role.Button, onClick = onToggle)
            .semantics {
                contentDescription = description
                toggleableState = state
            },
    )
}

@Composable
private fun MenuActionItem(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    anim: () -> Float,
    onClick: () -> Unit,
) {
    MenuItemRow(
        label = label,
        icon = icon,
        active = false,
        anim = anim,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(role = Role.Button, onClick = onClick),
    )
}

// ---------------------------------------------------------------------------
// Player handle: a bar that bends into a chevron when pressed or while closing.
// ---------------------------------------------------------------------------

private val HandleLength = 100.dp
private val HandleThickness = 5.dp
private val HandleCentreBelowStatusBar = 10.dp
private val ChevronLength = 44.dp
private val ChevronDepth = 10.dp
private val HandleTargetWidth = 150.dp
private val HandleTargetHeight = 28.dp

@Composable
internal fun FlagshipHandle(
    label: String,
    closing: Boolean,
    touchSignal: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val bend = remember { Animatable(0f) }
    LaunchedEffect(pressed, closing) {
        bend.animateTo(if (pressed || closing) 1f else 0f, spring(dampingRatio = 0.82f, stiffness = 420f))
    }
    var idle by remember { mutableStateOf(false) }
    LaunchedEffect(touchSignal, label) {
        idle = false
        delay(4_000L)
        idle = true
    }
    val alpha by animateFloatAsState(if (idle) 0.15f else 0.6f, tween(if (idle) 900 else 220), label = "handleAlpha")
    val statusTop = statusBarHeight()
    val density = LocalDensity.current
    Box(
        modifier = modifier
            .offset(y = statusTop + HandleCentreBelowStatusBar - HandleTargetHeight / 2)
            .size(HandleTargetWidth, HandleTargetHeight)
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label }
            .graphicsLayer {
                this.alpha = alpha
                compositingStrategy = CompositingStrategy.ModulateAlpha
            }
            .drawWithCache {
                val path = Path()
                val stroke = Stroke(width = HandleThickness.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                val barHalf = (HandleLength - HandleThickness).toPx() / 2f
                val chevronHalf = (ChevronLength - HandleThickness).toPx() / 2f
                val depthPx = ChevronDepth.toPx()
                val cx = size.width / 2f
                val cy = size.height / 2f
                onDrawBehind {
                    val b = bend.value
                    val half = mixF(barHalf, chevronHalf, b)
                    val depth = depthPx * b
                    path.reset()
                    path.moveTo(cx - half, cy - depth / 2f)
                    path.lineTo(cx, cy + depth / 2f)
                    path.lineTo(cx + half, cy - depth / 2f)
                    drawPath(path, Color.White, style = stroke)
                }
            },
    )
}

// ---------------------------------------------------------------------------
// Cover block of the phone player: full width, 63% of the height, edge to edge.
// ---------------------------------------------------------------------------

private const val CoverHeightShare = 0.63f

@Composable
internal fun FlagshipCoverBlock(
    controller: CodaController,
    track: Track,
    coverArt: ImageBitmap?,
    swipe: SongSwipe,
    likeBurst: LikeBurstState,
    modifier: Modifier = Modifier,
    onBounds: (Rect) -> Unit = {},
) {
    val player = controller.player
    val view = LocalView.current
    var origin by remember { mutableStateOf(Offset.Zero) }
    val playingScale by animateFloatAsState(
        targetValue = if (player.isPlaying) 1.05f else 1.0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 220f, visibilityThreshold = 0.001f),
        label = "coverPlayScale",
    )
    Box(
        modifier = modifier
            .clipToBounds()
            .onGloballyPositioned {
                origin = it.positionInRoot()
                onBounds(it.boundsInRoot())
            }
            .onSizeChanged { swipe.windowPx = it.width.coerceAtLeast(1) }
            .songSwipe(swipe, player)
            .pointerInput(track.id) {
                detectTapGestures(
                    onTap = { controller.sheet = CodaSheetState.SongInfo(track) },
                    onDoubleTap = { pos ->
                        CodaHaptics.tick(view)
                        likeBurst.likeFromDoubleTap(origin + pos, track.id in controller.liked) { controller.toggleLike(track) }
                    },
                )
            },
    ) {
        Box(Modifier.fillMaxSize().graphicsLayer {
            scaleX = playingScale
            scaleY = playingScale
            transformOrigin = TransformOrigin(0.5f, 0.5f)
        }) {
            CoverArtSlide(track, coverArt, offsetX = { swipe.offset }, description = "Cover art for ${track.title}")
            swipe.next?.let { CoverArtSlide(it, null, offsetX = { swipe.offset + swipe.windowPx }, hidden = true) }
            swipe.prev?.let { CoverArtSlide(it, null, offsetX = { swipe.offset - swipe.windowPx }, hidden = true) }
        }
    }
}

@Composable
private fun CoverArtSlide(
    track: Track,
    art: ImageBitmap?,
    offsetX: () -> Float,
    hidden: Boolean = false,
    description: String? = null,
) {
    val shown = art ?: rememberTrackArt(track, 800)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .songSlide(offsetX, hidden)
            .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier),
    ) {
        ArtworkImage(
            shown,
            Modifier.fillMaxSize(),
            corner = 0.dp,
            seed = track.album.ifBlank { track.title },
            glyph = CodaIcons.MusicNote,
            glyphSize = 64.dp,
        )
    }
}

// ---------------------------------------------------------------------------
// Phone player page: cover, melt, info row, seek, transport and deck.
// ---------------------------------------------------------------------------

/**
 * The flagship phone player. [hidden] fades everything out when a page opens, what the
 * overlay drives from the page progress. Full screen, top edge to bottom edge.
 */
@Composable
internal fun FlagshipPortraitPlayer(
    controller: CodaController,
    track: Track,
    coverArt: ImageBitmap?,
    palette: ArtPalette?,
    ambient: AmbientColors,
    likeBurst: LikeBurstState,
    flight: TransportFlight,
    hidden: Boolean,
    onOpenPage: (NowPlayingMode) -> Unit,
    onDeckRect: (Rect) -> Unit,
    onCoverRect: (Rect) -> Unit,
    onTitlePlaced: (Offset) -> Unit,
    rootHeightPx: Float,
    modifier: Modifier = Modifier,
) {
    val player = controller.player
    val swipe = rememberSongSwipe(player, track.id, SongSlidePart.NowPlaying)
    var menuOpen by remember(track.id) { mutableStateOf(false) }
    var chevronBounds by remember { mutableStateOf<Rect?>(null) }
    LaunchedEffect(hidden) { if (hidden) menuOpen = false }
    BoxWithConstraints(modifier.fillMaxSize()) {
        val h = maxHeight
        val coverH = h * CoverHeightShare
        CoverFrostLayer(
            art = coverArt,
            palette = palette,
            coverShare = CoverHeightShare,
            alphaProvider = { 0.62f },
            modifier = Modifier.matchParentSize(),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(coverH),
        ) {
            FlagshipCoverBlock(
                controller = controller,
                track = track,
                coverArt = coverArt,
                swipe = swipe,
                likeBurst = likeBurst,
                modifier = Modifier.fillMaxSize(),
                onBounds = onCoverRect,
            )
        }
        CoverMeltLayer(ambient, alpha = { 1f }, modifier = Modifier.matchParentSize())

        // Bottom controls column, width capped like Mochy's 600dp, bottom gap from the deck and the 0.19 h rhythm.
        // The deck's content keeps clear of the system navigation bar while its card body runs past the bottom edge.
        val deckLift = navigationBarHeight()
        val belowControls = PlayerDeckHeight + deckLift
        val transportGap = ((h * 0.19f) - 37.dp - belowControls + 30.dp) / 2
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .padding(bottom = belowControls + transportGap.coerceAtLeast(0.dp)),
        ) {
            Spacer(Modifier.height(20.dp))
            SleepTimerBar(controller, Modifier.padding(horizontal = PlayerHorizontalPadding - 6.dp).padding(bottom = 10.dp))
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = PlayerHorizontalPadding),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FlagshipTitleBlock(
                    controller = controller,
                    track = track,
                    modifier = Modifier.weight(1f),
                    onTitlePlaced = onTitlePlaced,
                )
                val liked = track.id in controller.liked
                FlagshipLikeButton(
                    liked = liked,
                    likeBurst = likeBurst,
                    slot = LikeSlot.PLAYER,
                    onClick = { likeBurst.likeFromButton(LikeSlot.PLAYER, liked) { controller.toggleLike(track) } },
                )
                FlagshipChevronButton(
                    open = menuOpen,
                    onClick = {
                        menuOpen = !menuOpen
                        if (menuOpen) chevronBounds = null
                    },
                    modifier = Modifier.onGloballyPositioned { chevronBounds = it.boundsInRoot() },
                )
            }
            Spacer(Modifier.height(16.dp))
            Box(Modifier.offset(y = (-6).dp)) {
                FlagshipSeekBlock(player)
            }
            Spacer(Modifier.height((transportGap - 6.dp).coerceAtLeast(0.dp)))
            FlagshipTransportRow(player, modifier = Modifier.padding(horizontal = 6.dp), flight = flight)
        }
        FlagshipDeck(
            controller = controller,
            track = track,
            onOpenPage = onOpenPage,
            onDeckRect = onDeckRect,
            modifier = Modifier.align(Alignment.BottomCenter).widthIn(max = 600.dp).padding(horizontal = 26.dp).padding(bottom = deckLift),
        )
        if (menuOpen) {
            FlagshipExpandMenu(
                controller = controller,
                track = track,
                chevronBounds = chevronBounds,
                rootHeightPx = rootHeightPx,
                onDismiss = { menuOpen = false },
                modifier = Modifier.zIndex(5f),
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Wide player: cover on the left fading into the ambient, the controls in the
// right panel, and the same deck under them. Pages take the right panel.
// ---------------------------------------------------------------------------

internal const val LandscapeFullCoverWidthShare = 0.48f
internal const val LandscapeFullCoverAspect = 1.12f
private val LandscapeSideButtonsRoom = ActionButtonSize + 28.dp
private val LandscapePanelGutter = 26.dp

/** Width of the full-height cover in the wide player, in dp. */
internal fun landscapeCoverWidth(w: Dp, h: Dp): Dp = minOf(h * LandscapeFullCoverAspect, w * LandscapeFullCoverWidthShare)

/**
 * The wide (landscape tablet and phone landscape) flagship player. The cover fills the
 * left side, the controls sit in the right panel. When [page] is not Player the page
 * content replaces the right panel controls.
 */
@Composable
internal fun FlagshipWidePlayer(
    controller: CodaController,
    track: Track,
    coverArt: ImageBitmap?,
    palette: ArtPalette?,
    ambient: AmbientColors,
    likeBurst: LikeBurstState,
    flight: TransportFlight,
    page: NowPlayingMode,
    pageProgress: Float,
    onOpenPage: (NowPlayingMode) -> Unit,
    onTitlePlaced: (Offset) -> Unit,
    onPageCoverRect: (Rect) -> Unit,
    modifier: Modifier = Modifier,
    pageContent: @Composable () -> Unit,
) {
    val player = controller.player
    val view = LocalView.current
    val density = LocalDensity.current
    val navBottom = navigationBarHeight()
    var menuOpen by remember(track.id) { mutableStateOf(false) }
    var chevronBounds by remember { mutableStateOf<Rect?>(null) }
    val hidden = pageProgress > 0.5f
    LaunchedEffect(hidden) { if (hidden) menuOpen = false }
    val p = pageProgress.coerceIn(0f, 1f)

    BoxWithConstraints(modifier.fillMaxSize()) {
        val w = maxWidth
        val h = maxHeight
        val coverW = landscapeCoverWidth(w, h)
        val panelStart = coverW
        val panelEnd = w - LandscapeSideButtonsRoom
        val panelW = (panelEnd - panelStart).coerceAtLeast(120.dp)

        // Left cover: full height, fading into the ambient at its right edge.
        Box(Modifier.width(coverW).fillMaxHeight().clipToBounds()) {
            val playingScale by animateFloatAsState(
                targetValue = if (player.isPlaying) 1.02f else 1.0f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 200f, visibilityThreshold = 0.001f),
                label = "wideCoverScale",
            )
            var origin by remember { mutableStateOf(Offset.Zero) }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = playingScale
                        scaleY = playingScale
                    }
                    .onGloballyPositioned {
                        origin = it.positionInRoot()
                        onPageCoverRect(it.boundsInRoot())
                    }
                    .pointerInput(track.id) {
                        detectTapGestures(
                            onTap = { controller.sheet = CodaSheetState.SongInfo(track) },
                            onDoubleTap = { pos ->
                                CodaHaptics.tick(view)
                                likeBurst.likeFromDoubleTap(origin + pos, track.id in controller.liked) { controller.toggleLike(track) }
                            },
                        )
                    },
            ) {
                CoverArtSlide(track, coverArt, offsetX = { 0f }, description = "Cover art for ${track.title}")
            }
            // The cover's right edge melts into the ambient colour of the backdrop.
            Box(
                Modifier
                    .fillMaxHeight()
                    .width(coverW * 0.24f)
                    .align(Alignment.CenterEnd)
                    .drawBehind {
                        val seam = ambient.tone(ToneSeamLeft).copy(alpha = 0.96f)
                        drawRect(
                            Brush.horizontalGradient(
                                0f to seam.copy(alpha = 0f),
                                1f to seam,
                            ),
                        )
                    },
            )
        }

        // Right panel: player controls while no page is open.
        if (p < 0.5f) {
            Box(
                modifier = Modifier
                    .offset(x = panelStart)
                    .width(panelW)
                    .fillMaxHeight(),
            ) {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .fillMaxWidth()
                        .padding(horizontal = LandscapePanelGutter),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FlagshipTitleBlock(
                            controller = controller,
                            track = track,
                            modifier = Modifier.weight(1f),
                            onTitlePlaced = onTitlePlaced,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    if (SleepTimerBarActive()) {
                        SleepTimerBar(controller, Modifier.padding(bottom = 8.dp))
                    }
                    FlagshipSeekBlock(player, horizontalPadding = 0.dp)
                    Spacer(Modifier.height(6.dp))
                    FlagshipTransportRow(player, modifier = Modifier.padding(horizontal = 2.dp), compact = true, flight = flight)
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 4.dp, bottom = 16.dp + navBottom),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val liked = track.id in controller.liked
                    FlagshipLikeButton(
                        liked = liked,
                        likeBurst = likeBurst,
                        slot = LikeSlot.PLAYER,
                        onClick = { likeBurst.likeFromButton(LikeSlot.PLAYER, liked) { controller.toggleLike(track) } },
                    )
                    FlagshipChevronButton(
                        open = menuOpen,
                        onClick = { menuOpen = !menuOpen },
                        modifier = Modifier.onGloballyPositioned { chevronBounds = it.boundsInRoot() },
                    )
                }
                FlagshipDeck(
                    controller = controller,
                    track = track,
                    onOpenPage = onOpenPage,
                    onDeckRect = {},
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(start = 26.dp, end = 26.dp + LandscapeSideButtonsRoom)
                        .padding(bottom = navBottom),
                )
                if (menuOpen) {
                    FlagshipExpandMenu(
                        controller = controller,
                        track = track,
                        chevronBounds = chevronBounds,
                        rootHeightPx = with(density) { h.toPx() },
                        onDismiss = { menuOpen = false },
                        modifier = Modifier.zIndex(5f),
                    )
                }
            }
        }

        // Page fills the right panel.
        if (p > 0f) {
            Box(
                modifier = Modifier
                    .offset(x = panelStart)
                    .width(panelW)
                    .fillMaxHeight()
                    .graphicsLayer {
                        alpha = p
                        translationY = (1f - p) * 18.dp.toPx()
                    }
                    .statusBarsPadding()
                    .navigationBarsPadding(),
            ) {
                pageContent()
            }
        }
    }
}

/** True while a sleep timer is set, so the player only pads for the bar when it is there. */
@Composable
private fun SleepTimerBarActive(): Boolean {
    val snapshot by SleepTimerSession.state.collectAsState()
    return snapshot.timer !is SleepTimerState.Off
}

// ---------------------------------------------------------------------------
// Artist line of the player (moved here from the old player design).
// ---------------------------------------------------------------------------

/**
 * Artist line of Now Playing: the artists sit on one horizontal line, split so a
 * multi-artist tag never mixes names up ("Clara Vale · The Slow Pines · Atlas June").
 * A tap on a single artist opens that artist's page. With more artists a small
 * pop-up lists them, and a tap on one name opens that artist's page.
 */
@Composable
internal fun ArtistLinks(
    controller: CodaController,
    track: Track,
    color: Color,
    style: androidx.compose.ui.text.TextStyle,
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
            MarqueeText(
                text = names.joinToString(" · "),
                style = style.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Medium),
                color = color,
                modifier = Modifier.weight(1f, fill = false),
                fadeEdge = 16.dp,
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
                style = CodaType.Caption.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, letterSpacing = 0.7.sp),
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
                        style = CodaType.Body.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Medium),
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

/** Artist line style of the lyrics and queue page headers. */
internal val flagshipHeaderArtistStyle = alloStyle(14f, 19f, androidx.compose.ui.text.font.FontWeight.Normal, tracking = 0.04f, roundness = AlloRound.Body)

/** Round header button of the lyrics and queue pages (settings, more). */
@Composable
internal fun FlagshipHeaderButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(ActionButtonSize)
            .clip(CircleShape)
            .background(ActionButtonFill)
            .tap(onClick = onClick, pressedScale = 0.88f)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        CodaIcon(icon, Color.White.copy(alpha = 0.9f), size = 18.dp)
    }
}

/**
 * Sleep timer bar: the time left, or the end-of-song note, with pause or resume,
 * +5 minutes and turn off. Shown only while a timer is set.
 */
@Composable
internal fun SleepTimerBar(controller: CodaController, modifier: Modifier = Modifier) {
    val snapshot by SleepTimerSession.state.collectAsState()
    val timer = snapshot.timer
    if (timer is SleepTimerState.Off) return
    // The countdown and the fade change every second; read the clock only while they run.
    val ticking = timer is SleepTimerState.Running || timer is SleepTimerState.Fading
    var now by remember { mutableLongStateOf(android.os.SystemClock.elapsedRealtime()) }
    LaunchedEffect(ticking) {
        now = android.os.SystemClock.elapsedRealtime()
        while (ticking) {
            delay(200)
            now = android.os.SystemClock.elapsedRealtime()
        }
    }
    val banner = app.phonokeep.player.sleep.sleepTimerBanner(timer, now) ?: return
    val player = controller.player
    val controlFill = Color.White.copy(alpha = 0.14f)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Color.White.copy(alpha = 0.12f))
            .padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CodaIcon(if (banner.fading) CodaIcons.VolumeLow else CodaIcons.Moon, Color.White.copy(alpha = 0.9f), size = 17.dp)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            CodaText(
                banner.title,
                style = CodaType.Secondary.sized(15f, weight = androidx.compose.ui.text.font.FontWeight.SemiBold),
                color = Color.White,
                maxLines = 1,
            )
            CodaText(
                banner.subtitle,
                style = CodaType.Caption.sized(11f),
                color = Color.White.copy(alpha = 0.75f),
                maxLines = 1,
            )
        }
        if (banner.canPause) {
            CircleButton(
                icon = if (banner.paused) CodaFilledIcons.Play else CodaFilledIcons.Pause,
                onClick = { if (banner.paused) player.resumeSleepTimer() else player.pauseSleepTimer() },
                contentDescription = if (banner.paused) "Resume sleep timer" else "Pause sleep timer",
                background = controlFill,
                tint = Color.White,
                size = 34.dp,
                iconSize = 15.dp,
            )
        }
        if (banner.canAddTime) {
            Spacer(Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .height(34.dp)
                    .clip(RoundedCornerShape(50))
                    .background(controlFill)
                    .tap({ player.addFiveMinutesToSleepTimer() })
                    .padding(horizontal = 11.dp),
                contentAlignment = Alignment.Center,
            ) {
                CodaText(
                    "+5 min",
                    style = CodaType.Caption.sized(13f, weight = androidx.compose.ui.text.font.FontWeight.SemiBold),
                    color = Color.White,
                    maxLines = 1,
                )
            }
        }
        Spacer(Modifier.width(6.dp))
        CircleButton(
            icon = CodaIcons.Close,
            onClick = { player.cancelSleepTimer() },
            contentDescription = "Turn off timer",
            background = controlFill,
            tint = Color.White,
            size = 34.dp,
            iconSize = 14.dp,
        )
    }
}
