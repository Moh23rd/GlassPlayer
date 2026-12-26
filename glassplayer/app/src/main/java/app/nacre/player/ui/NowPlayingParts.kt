package app.nacre.player.ui

import app.nacre.player.ui.icons.Lucide as Icons

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.nacre.player.artwork.ArtPalette
import app.nacre.player.artwork.ArtThemeSession
import app.nacre.player.artwork.blendArgb
import app.nacre.player.bookmarks.BookmarkStore
import app.nacre.player.data.Track
import app.nacre.player.library.formatTime
import app.nacre.player.playback.DEFAULT_PLAYBACK_SPEED
import app.nacre.player.playback.EqualizerSession
import app.nacre.player.playback.PlaybackToolsSession
import app.nacre.player.playback.eqIsActive
import app.nacre.player.player.PlayerController
import app.nacre.player.player.RepeatMode
import app.nacre.player.sleep.SleepTimerSession
import app.nacre.player.sleep.SleepTimerState
import app.nacre.player.system.AudioOutputSession
import app.nacre.player.ux.HapticKind
import dev.supergooey.materialglass.components.GlassButtonSize
import dev.supergooey.materialglass.components.GlassIconButton
import dev.supergooey.materialglass.components.PressShape
import dev.supergooey.materialglass.components.PressSpring
import dev.supergooey.materialglass.glass.GlassAppearance
import dev.supergooey.materialglass.glass.GlassCorners
import dev.supergooey.materialglass.glass.GlassGroup
import dev.supergooey.materialglass.glass.GlassScope
import dev.supergooey.materialglass.glass.sizedFor
import kotlinx.coroutines.delay
import kotlin.math.pow
import kotlin.math.roundToInt

// ---------------------------------------------------------------------------
// Cover colours
// ---------------------------------------------------------------------------

/** The colours the Now Playing screen paints from the cover art. */
@Immutable
internal data class NowPlayingColours(
    /** Solid field behind the lower half; dark enough for white text. */
    val base: Color,
    /** Brighter cover tone for the soft glow when a song has no cover. */
    val glow: Color,
    /** Pale cover tint for the glass play/pause pill. */
    val halo: Color,
    /** Dark ink on the play/pause pill. */
    val onHalo: Color,
    /** Faint white tint for the round Previous / Next glass buttons. */
    val sideTint: Color,
    /** Faint white tint for the bottom glass dock. */
    val dockTint: Color,
    /** Pale artwork tint for the frosted popups: the ellipsis menu and every sheet. */
    val panelTint: Color,
    /** Ink that reads on the pale popup glass: titles, labels and icons. */
    val onPanel: Color,
    /** Deep artwork tone for the active label, icon and dot on the popup glass. */
    val panelAccent: Color,
)

/**
 * Derives the Now Playing colours from the current song's palette, with the
 * theme seed as the fallback. The base colour keeps the cover's hue but is
 * darkened until white text and white icons reach a 4.5:1 contrast; the pill
 * is a pale tone of the same cover, lightened until dark ink reads on it.
 * The popups reuse that pale cover tint (the same tint as the play/pause
 * pill), so the menu, the sheets and the Lyrics top bar carry the artwork's
 * colour too.
 *
 * When the song changes, every colour blends to the new artwork's colours
 * over [NowColourBlendMs]. While the new palette is still loading, the last
 * colours stay, so the screens never flash the plain theme colour between
 * two covers.
 */
@Composable
internal fun rememberNowPlayingColours(track: Track): NowPlayingColours {
    val scheme = MaterialTheme.colorScheme
    // The palette belongs to the song whose id it carries; until that is this
    // track, the palette is still loading (or not read yet).
    val owner = ArtThemeSession.paletteTrackId
    val palette = ArtThemeSession.palette?.takeIf { owner == track.id }
    val resolved = remember(palette, owner, track.id, scheme.primary, scheme.tertiary) {
        if (owner == track.id) coloursFor(palette, scheme) else null
    }
    // The last resolved colours: held while the next song's palette loads.
    val held = remember { NowColoursHolder() }
    if (resolved != null) held.colours = resolved
    val target = resolved ?: held.colours ?: coloursFor(null, scheme)

    val blend = tween<Color>(durationMillis = NowColourBlendMs, easing = FastOutSlowInEasing)
    val base by animateColorAsState(target.base, blend, label = "nowBase")
    val glow by animateColorAsState(target.glow, blend, label = "nowGlow")
    val halo by animateColorAsState(target.halo, blend, label = "nowHalo")
    val onHalo by animateColorAsState(target.onHalo, blend, label = "nowOnHalo")
    val panelTint by animateColorAsState(target.panelTint, blend, label = "nowPanelTint")
    val panelAccent by animateColorAsState(target.panelAccent, blend, label = "nowPanelAccent")
    return NowPlayingColours(
        base = base,
        glow = glow,
        halo = halo,
        onHalo = onHalo,
        sideTint = target.sideTint,
        dockTint = target.dockTint,
        panelTint = panelTint,
        onPanel = onHalo,
        panelAccent = panelAccent,
    )
}

/**
 * The popup colours for a screen that has no cover art of its own (the
 * playlist page): the same pale artwork tint rule, built from the playlist's
 * cover [tint], or from the theme when the playlist has no colour.
 */
@Composable
internal fun rememberTintColours(tint: Int?): NowPlayingColours {
    val scheme = MaterialTheme.colorScheme
    return remember(tint, scheme.primary, scheme.tertiary) {
        coloursFor(tint?.let(::singleColourPalette), scheme)
    }
}

/** A one-colour palette for a tint that is not cover art, like a playlist cover colour. */
private fun singleColourPalette(argb: Int) = ArtPalette(
    dominant = argb,
    vibrant = argb,
    muted = argb,
    light = argb,
    dark = argb,
)

/** The colours of one artwork palette, or the theme fallback when [palette] is null. */
private fun coloursFor(palette: ArtPalette?, scheme: ColorScheme): NowPlayingColours {
    val ink = Color(0xFF0E1311)
    val base: Color
    val halo: Color
    val glow: Color
    if (palette != null) {
        // The cover's dominant colour, nudged toward its vibrant tone, keeps
        // the base rich and not muddy; quietForWhite then deepens it until
        // white text reads on it.
        base = quietForWhite(Color(blendArgb(palette.dominant, palette.vibrant, 0.35f)))
        halo = paleForDark(lerp(Color.White, Color(blendArgb(palette.light, palette.vibrant, 0.34f)), 0.56f))
        glow = Color(blendArgb(palette.vibrant, palette.dominant, 0.30f))
    } else {
        base = quietForWhite(lerp(Color(0xFF08120F), scheme.primary, 0.42f))
        halo = paleForDark(lerp(Color.White, scheme.primary, 0.32f))
        glow = lerp(Color(0xFF08120F), scheme.tertiary, 0.55f)
    }
    val onHalo = lerp(ink, base, 0.35f)
    return NowPlayingColours(
        base = base,
        glow = glow,
        halo = halo,
        onHalo = onHalo,
        sideTint = Color.White.copy(alpha = 0.16f),
        dockTint = Color.White.copy(alpha = 0.14f),
        panelTint = halo.copy(alpha = NowPanelTintAlpha),
        onPanel = onHalo,
        panelAccent = quietForWhite(lerp(base, Color.Black, 0.25f)),
    )
}

/** Holds the last resolved colours between compositions (not state: it never recomposes by itself). */
private class NowColoursHolder {
    var colours: NowPlayingColours? = null
}

/** How long the colours take to blend when the song changes. */
private const val NowColourBlendMs = 600

/** How much of the pale artwork colour the popup glass carries over the blurred screen. */
private const val NowPanelTintAlpha = 0.80f

/** Darkens [colour] toward black (keeping its hue) until white reads on it at 4.5:1. */
private fun quietForWhite(colour: Color): Color {
    var c = colour
    repeat(18) {
        if (relativeLuminance(c) <= 0.165f) return c
        c = lerp(c, Color.Black, 0.10f)
    }
    return c
}

/** Lightens [colour] toward white until dark ink reads on it at 7:1 or better. */
private fun paleForDark(colour: Color): Color {
    var c = colour
    repeat(18) {
        if (relativeLuminance(c) >= 0.55f) return c
        c = lerp(c, Color.White, 0.12f)
    }
    return c
}

private fun relativeLuminance(c: Color): Float {
    fun channel(v: Float) = if (v <= 0.03928f) v / 12.92f else ((v + 0.055f) / 1.055f).pow(2.4f)
    return 0.2126f * channel(c.red) + 0.7152f * channel(c.green) + 0.0722f * channel(c.blue)
}

// ---------------------------------------------------------------------------
// Background
// ---------------------------------------------------------------------------

/**
 * The full-bleed Now Playing backdrop: the cover fills the top of the screen
 * and fades into the solid cover colour, which carries the title, seek bar,
 * transport and dock. A song without a cover gets a soft tonal glow instead.
 * A faint top scrim keeps the status bar icons and drag handle readable over
 * light covers; a faint bottom shade grounds the controls.
 */
@Composable
internal fun NowBackdrop(
    track: Track,
    colours: NowPlayingColours,
    modifier: Modifier = Modifier,
) {
    val art = rememberArtworkBitmap(track, 1024)
    Box(modifier = modifier.fillMaxSize().background(colours.base)) {
        if (art != null) {
            Box(modifier = Modifier.fillMaxWidth().fillMaxHeight(0.60f)) {
                Image(
                    bitmap = art,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.66f to Color.Transparent,
                                0.88f to colours.base.copy(alpha = 0.82f),
                                1.0f to colours.base,
                            ),
                        ),
                )
            }
        } else {
            // No cover: a soft pale glow behind a large faint music mark.
            Box(
                modifier = Modifier.fillMaxWidth().fillMaxHeight(0.60f),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawBehind {
                            drawRect(
                                Brush.radialGradient(
                                    colorStops = arrayOf(
                                        0f to colours.halo.copy(alpha = 0.34f),
                                        0.55f to colours.glow.copy(alpha = 0.16f),
                                        1f to Color.Transparent,
                                    ),
                                    center = Offset(size.width * 0.5f, size.height * 0.44f),
                                    radius = size.width * 0.82f,
                                ),
                            )
                        },
                )
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.22f),
                    modifier = Modifier.size(148.dp).padding(bottom = 12.dp),
                )
            }
        }
        // Soft shadow under the status bar and handle.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(112.dp)
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.42f),
                        1f to Color.Transparent,
                    ),
                ),
        )
        // Deepen the lower field a little so the white content sits in ink.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.58f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.26f),
                    ),
                ),
        )
    }
}

/**
 * The Lyrics backdrop: the full cover, blurred deeply over the cover's base
 * colour, so the lyrics stay easy to read while the artwork still colours
 * the screen. A dark artwork-tinted shade weights the middle and bottom
 * behind the text. A song without a cover gets the same soft glow and faint
 * music mark as Now Playing.
 */
@Composable
internal fun NowBlurredBackdrop(
    track: Track,
    colours: NowPlayingColours,
    modifier: Modifier = Modifier,
    blur: Dp = 58.dp,
) {
    val art = rememberArtworkBitmap(track, 1024)
    Box(modifier = modifier.fillMaxSize().background(colours.base)) {
        if (art != null) {
            Image(
                bitmap = art,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    // Overscan so the blur never shows a clear edge at the screen sides.
                    .graphicsLayer {
                        scaleX = 1.22f
                        scaleY = 1.22f
                    }
                    .blur(blur, edgeTreatment = BlurredEdgeTreatment.Unbounded),
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        drawRect(
                            Brush.radialGradient(
                                colorStops = arrayOf(
                                    0f to colours.halo.copy(alpha = 0.34f),
                                    0.55f to colours.glow.copy(alpha = 0.16f),
                                    1f to Color.Transparent,
                                ),
                                center = Offset(size.width * 0.5f, size.height * 0.40f),
                                radius = size.width * 0.95f,
                            ),
                        )
                    },
            )
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.10f),
                modifier = Modifier.align(Alignment.Center).size(168.dp),
            )
        }
        // Artwork-tinted shade: lifts the white lyrics off the blurred colours.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to colours.base.copy(alpha = 0.58f),
                        0.34f to colours.base.copy(alpha = 0.42f),
                        1f to colours.base.copy(alpha = 0.66f),
                    ),
                ),
        )
    }
}

/** The small drag handle pill at the top centre of the sheet. */
@Composable
internal fun NowGrabber(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxWidth().height(28.dp), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .size(width = 40.dp, height = 5.dp)
                .background(Color.White.copy(alpha = 0.46f), RoundedCornerShape(50)),
        )
    }
}

// ---------------------------------------------------------------------------
// Seek bar
// ---------------------------------------------------------------------------

/**
 * The thin seek line from the design: a white fill on a faint track with a
 * round head, elapsed time at the left and remaining time (`-m:ss`) at the
 * right. Tap to seek, drag to scrub; the seek is sent when the finger lifts.
 */
@Composable
internal fun NowSeekBar(
    positionMs: Long,
    durationMs: Long,
    onSeekFraction: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val playerFraction = if (durationMs <= 0L) 0f else (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
    var scrub by remember { mutableStateOf<Float?>(null) }
    val fraction = scrub ?: playerFraction
    val timeStyle = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum")
    val timeColor = Color.White.copy(alpha = 0.84f)

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp)
                .pointerInput(durationMs) {
                    detectTapGestures { position ->
                        if (size.width > 0) {
                            onSeekFraction((position.x / size.width).coerceIn(0f, 1f))
                        }
                    }
                }
                .pointerInput(durationMs) {
                    detectHorizontalDragGestures(
                        onDragStart = { position ->
                            if (size.width > 0) scrub = (position.x / size.width).coerceIn(0f, 1f)
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            if (size.width > 0) scrub = (change.position.x / size.width).coerceIn(0f, 1f)
                        },
                        onDragEnd = {
                            val target = scrub
                            scrub = null
                            if (target != null) onSeekFraction(target)
                        },
                        onDragCancel = { scrub = null },
                    )
                },
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val trackHeight = 4.dp.toPx()
                val cy = size.height / 2f
                val radius = CornerRadius(trackHeight / 2f, trackHeight / 2f)
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.24f),
                    topLeft = Offset(0f, cy - trackHeight / 2f),
                    size = Size(size.width, trackHeight),
                    cornerRadius = radius,
                )
                val activeX = size.width * fraction
                if (activeX > 0.5f) {
                    drawRoundRect(
                        color = Color.White,
                        topLeft = Offset(0f, cy - trackHeight / 2f),
                        size = Size(activeX.coerceAtLeast(trackHeight), trackHeight),
                        cornerRadius = radius,
                    )
                }
                val headRadius = if (scrub != null) 7.dp.toPx() else 5.5.dp.toPx()
                drawCircle(
                    color = Color.White,
                    radius = headRadius,
                    center = Offset(
                        x = activeX.coerceIn(headRadius, (size.width - headRadius).coerceAtLeast(headRadius)),
                        y = cy,
                    ),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = formatTime((fraction * durationMs).toLong()),
                style = timeStyle,
                color = timeColor,
            )
            Text(
                text = "-" + formatTime((durationMs * (1f - fraction)).toLong()),
                style = timeStyle,
                color = timeColor,
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Transport: Previous, Play/Pause, Next
// ---------------------------------------------------------------------------

/** Fixed sizes of the redesigned transport row: 72 + 8 + 148 + 8 + 72 = 308dp. */
internal object NowTransportDefaults {
    val Height: Dp = 72.dp
    val SideWidth: Dp = 72.dp
    val PlayWidth: Dp = 148.dp
    val Spacing: Dp = 8.dp
    val SideIconSize: Dp = 28.dp
    val PlayIconSize: Dp = 34.dp

    /** Softer spring that shoves a pressed button's neighbors, as in GlassMediaControls. */
    const val ShoveStiffness = 60f
    const val ShoveDamping = 0.45f
    const val TintAlpha = 0.82f

    val Appearance: GlassAppearance = GlassAppearance().sizedFor(Height)
}

/**
 * The redesigned transport row from the design, with MaterialGlass:
 * a round glass Previous button, a pale glass Play/Pause pill in the cover's
 * tint, and a round glass Next button. Previous and Next stay visible while
 * paused. All three sit in one [GlassGroup]; a press squishes the button
 * into the pressed rounded rect, scales it up and shoves its neighbors, the
 * way every MaterialGlass control presses.
 */
@Composable
internal fun GlassScope.NowTransport(
    playing: Boolean,
    colours: NowPlayingColours,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spatialSpec = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    val pressedCorner = PressShape.corner(NowTransportDefaults.Height)
    val sideCorner = NowTransportDefaults.Height / 2
    val group = remember { GlassGroup(mergeRadius = 0.dp) }
    val prevPress = remember { Animatable(0f) }
    val playPress = remember { Animatable(0f) }
    val nextPress = remember { Animatable(0f) }
    val prevShove = remember { Animatable(0f) }
    val playShove = remember { Animatable(0f) }
    val nextShove = remember { Animatable(0f) }
    val shoveSpec = spring<Float>(
        dampingRatio = NowTransportDefaults.ShoveDamping,
        stiffness = NowTransportDefaults.ShoveStiffness,
    )
    val sideTint = colours.sideTint
    val playTint = colours.halo.copy(alpha = NowTransportDefaults.TintAlpha)

    Layout(
        modifier = modifier,
        content = {
            NowTransportButton(
                press = prevPress,
                shove = prevShove,
                spatialSpec = spatialSpec,
                shoveSpec = shoveSpec,
                restCorner = sideCorner,
                pressedCorner = pressedCorner,
                tint = sideTint,
                group = group,
                onClick = onPrevious,
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipPrevious,
                    contentDescription = "Previous track",
                    tint = Color.White,
                    modifier = Modifier.size(NowTransportDefaults.SideIconSize),
                )
            }
            NowTransportButton(
                press = playPress,
                shove = playShove,
                spatialSpec = spatialSpec,
                shoveSpec = shoveSpec,
                restCorner = sideCorner,
                pressedCorner = pressedCorner,
                tint = playTint,
                group = group,
                onClick = onPlayPause,
            ) {
                Crossfade(
                    targetState = playing,
                    animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                    label = "playPauseIcon",
                ) { isPlaying ->
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = colours.onHalo,
                        modifier = Modifier.size(NowTransportDefaults.PlayIconSize),
                    )
                }
            }
            NowTransportButton(
                press = nextPress,
                shove = nextShove,
                spatialSpec = spatialSpec,
                shoveSpec = shoveSpec,
                restCorner = sideCorner,
                pressedCorner = pressedCorner,
                tint = sideTint,
                group = group,
                onClick = onNext,
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = "Next track",
                    tint = Color.White,
                    modifier = Modifier.size(NowTransportDefaults.SideIconSize),
                )
            }
        },
    ) { measurables, constraints ->
        val height = NowTransportDefaults.Height.roundToPx()
        val spacing = NowTransportDefaults.Spacing.roundToPx()
        val sideBase = NowTransportDefaults.SideWidth.toPx()
        val playBase = NowTransportDefaults.PlayWidth.toPx()
        val sideGrowth = PressShape.growth(NowTransportDefaults.SideWidth).toPx()
        val playGrowth = PressShape.growth(NowTransportDefaults.PlayWidth).toPx()

        // Presses trade space between the buttons, as in GlassMediaControls:
        // the pressed button grows with its press, its neighbors give up room
        // with its lagging shove, and the row's total width never changes.
        val l = prevPress.value.coerceAtLeast(0f)
        val p = playPress.value.coerceAtLeast(0f)
        val n = nextPress.value.coerceAtLeast(0f)
        val ls = prevShove.value
        val ps = playShove.value
        val ns = nextShove.value
        val leftWidth = (sideBase + l * sideGrowth - ps * playGrowth / 2f).roundToInt()
        val rightWidth = (sideBase + n * sideGrowth - ps * playGrowth / 2f).roundToInt()
        val playWidth = (playBase + p * playGrowth - (ls + ns) * sideGrowth)
            .roundToInt().coerceAtLeast(0)
        val leftGap = spacing - ((l - ls) * sideGrowth + (p - ps) * playGrowth / 2f).roundToInt()
        val rightGap = spacing - ((n - ns) * sideGrowth + (p - ps) * playGrowth / 2f).roundToInt()

        val widths = intArrayOf(leftWidth, playWidth, rightWidth)
        val ownScale = floatArrayOf(PressShape.scale(l), PressShape.scale(p), PressShape.scale(n))
        val tops = IntArray(3)
        val measured = measurables.mapIndexed { i, measurable ->
            val w = widths[i].coerceAtLeast(0)
            val h = height * ownScale[i]
            tops[i] = ((height - h) / 2f).roundToInt()
            val bottom = ((height + h) / 2f).roundToInt()
            measurable.measure(
                constraints.copy(
                    minWidth = w,
                    maxWidth = w,
                    minHeight = (bottom - tops[i]).coerceAtLeast(0),
                    maxHeight = (bottom - tops[i]).coerceAtLeast(0),
                ),
            )
        }
        val playX = leftWidth + leftGap
        val nextX = playX + playWidth + rightGap
        val totalWidth = nextX + rightWidth
        layout(totalWidth.coerceAtMost(constraints.maxWidth), height) {
            measured[0].placeRelative(0, tops[0])
            measured[1].placeRelative(playX, tops[1])
            measured[2].placeRelative(nextX, tops[2])
        }
    }
}

@Composable
private fun GlassScope.NowTransportButton(
    press: Animatable<Float, *>,
    shove: Animatable<Float, *>,
    spatialSpec: AnimationSpec<Float>,
    shoveSpec: AnimationSpec<Float>,
    restCorner: Dp,
    pressedCorner: Dp,
    tint: Color,
    group: GlassGroup,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    PressSpring(interactionSource, press, spatialSpec, shove, shoveSpec)

    // The spring can overshoot below 0; the shader clamps each radius.
    val corner by animateDpAsState(
        targetValue = if (pressed) pressedCorner else restCorner,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "transportCorner",
    )

    Box(
        modifier = Modifier
            .glass(
                corners = GlassCorners(corner),
                tint = tint,
                group = group,
                appearance = NowTransportDefaults.Appearance,
            )
            // No ripple: the shape morph, resize and blending are the indication.
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

// ---------------------------------------------------------------------------
// Bottom dock: speed, lyrics, output, queue, sleep timer
// ---------------------------------------------------------------------------

private val NowDockHeight = 58.dp

/**
 * The bottom glass dock from the design: one rounded glass pill with the
 * five main tools, evenly spaced. Speed, output and sleep timer show a small
 * dot when they are changed or active.
 */
@Composable
internal fun GlassScope.NowDock(
    colours: NowPlayingColours,
    speedActive: Boolean,
    outputActive: Boolean,
    sleepActive: Boolean,
    lyricsActive: Boolean = false,
    onSpeed: () -> Unit,
    onLyrics: () -> Unit,
    onOutput: () -> Unit,
    onQueue: () -> Unit,
    onSleep: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val appearance = remember { GlassAppearance().sizedFor(NowDockHeight) }
    Box(
        modifier = modifier
            .widthIn(max = 320.dp)
            .fillMaxWidth()
            .height(NowDockHeight)
            .glass(
                cornerRadius = NowDockHeight / 2,
                tint = colours.dockTint,
                appearance = appearance,
            ),
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DockButton(
                icon = Icons.Rounded.Speed,
                description = if (speedActive) "Playback speed, changed" else "Playback speed",
                active = speedActive,
                onClick = onSpeed,
            )
            DockButton(
                icon = Icons.Rounded.Lyrics,
                description = if (lyricsActive) "Lyrics, open" else "Lyrics",
                active = lyricsActive,
                onClick = onLyrics,
            )
            DockButton(
                icon = Icons.Rounded.Speaker,
                description = if (outputActive) "Audio output, pinned" else "Audio output",
                active = outputActive,
                onClick = onOutput,
            )
            DockButton(
                icon = Icons.AutoMirrored.Rounded.QueueMusic,
                description = "Show queue",
                active = false,
                onClick = onQueue,
            )
            DockButton(
                icon = Icons.Rounded.Bedtime,
                description = if (sleepActive) "Sleep timer on" else "Sleep timer",
                active = sleepActive,
                onClick = onSleep,
            )
        }
    }
}

@Composable
private fun DockButton(
    icon: ImageVector,
    description: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.84f else 1f,
        animationSpec = if (pressed) {
            tween(durationMillis = 90)
        } else {
            spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
        },
        label = "dockPress",
    )
    Box(
        modifier = Modifier
            .size(48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = Color.White.copy(alpha = if (active) 1f else 0.80f),
            modifier = Modifier.size(24.dp),
        )
        if (active) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 4.dp)
                    .size(5.dp)
                    .background(Color.White, CircleShape),
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Title marquee

/**
 * A single-line title that scrolls in a continuous marquee when it is wider
 * than the space it has. A horizontal linear-gradient alpha mask fades both
 * edges of the viewport, so text dissolves at the left and right boundaries
 * instead of cutting off.
 *
 * The text starts flush with the left edge, pauses, then glides left at a
 * constant speed. After the title has passed, it repeats after a short gap;
 * the loop point is seamless because the second copy lands exactly where the
 * first one started. The left fade is off at rest so the first letter is
 * never dimmed; it fades in as the line starts to move. Titles that fit, and
 * screens with reduced motion, stay still.
 */
@Composable
internal fun MarqueeText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    fade: Dp = 22.dp,
    gap: Dp = 56.dp,
    speed: Dp = 34.dp,
    initialPauseMs: Int = 1400,
) {
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val reduced = rememberReducedMotion()
    val measurer = rememberTextMeasurer()
    val textWidthPx = remember(text, style, density, layoutDirection, measurer) {
        measurer.measure(
            text = text,
            style = style,
            softWrap = false,
            maxLines = 1,
            density = density,
            layoutDirection = layoutDirection,
        ).size.width
    }
    var viewportWidthPx by remember { mutableIntStateOf(0) }
    val measured = viewportWidthPx > 0
    val scrolls = !reduced && measured && textWidthPx > viewportWidthPx

    if (!scrolls) {
        Text(
            text = text,
            style = style,
            color = color,
            maxLines = 1,
            // Before the first measure, clip instead of adding an ellipsis:
            // that keeps the first frame identical to the marquee's rest
            // frame, so a title that overflows never flashes "…".
            overflow = if (measured) TextOverflow.Ellipsis else TextOverflow.Clip,
            modifier = modifier.onSizeChanged { viewportWidthPx = it.width },
        )
        return
    }

    val fadePx = with(density) { fade.toPx() }
    val gapPx = with(density) { gap.toPx() }
    val speedPxPerSecond = with(density) { speed.toPx() }
    val cycle = textWidthPx + gapPx
    val scroll = remember { Animatable(0f) }
    LaunchedEffect(text, cycle, speedPxPerSecond, initialPauseMs) {
        scroll.snapTo(0f)
        val cycleMs = ((cycle / speedPxPerSecond) * 1000f).toInt().coerceAtLeast(800)
        while (true) {
            delay(initialPauseMs.toLong())
            scroll.animateTo(cycle, tween(durationMillis = cycleMs, easing = LinearEasing))
            scroll.snapTo(0f)
        }
    }

    Box(
        modifier = modifier
            .onSizeChanged { viewportWidthPx = it.width }
            .clipToBounds()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                val w = size.width
                if (w <= 0f) return@drawWithContent
                // The left edge only fades once the line has moved: at the
                // rest position (and at the seamless loop point) the first
                // letter sits right at the boundary, so it stays solid.
                val leftFade = minOf(scroll.value, cycle - scroll.value, fadePx).coerceAtLeast(0f)
                val rightFade = minOf(fadePx, w)
                val leftStop = (leftFade / w).coerceIn(0f, 0.5f)
                val rightStop = (1f - rightFade / w).coerceIn(0.5f, 1f)
                val mask = if (leftFade > 0.5f) {
                    Brush.horizontalGradient(
                        0f to Color.Transparent,
                        leftStop to Color.Black,
                        rightStop to Color.Black,
                        1f to Color.Transparent,
                    )
                } else {
                    Brush.horizontalGradient(
                        0f to Color.Black,
                        rightStop to Color.Black,
                        1f to Color.Transparent,
                    )
                }
                drawRect(brush = mask, blendMode = BlendMode.DstIn)
            },
    ) {
        Row(
            modifier = Modifier
                .wrapContentWidth(unbounded = true, align = Alignment.Start)
                .graphicsLayer { translationX = -scroll.value },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = text,
                style = style,
                color = color,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Visible,
            )
            Spacer(Modifier.width(gap))
            Text(
                text = text,
                style = style,
                color = color,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Visible,
            )
        }
    }
}

// ---------------------------------------------------------------------------
// "•••" menu: the frosted glass panel with the rare actions

private val NowMenuWidth = 236.dp

/**
 * The glass of every popup panel (the "•••" menu and all bottom sheets): a
 * narrow bevel so the panel reads as one sheet, little colour split, and a
 * backdrop blur that softens the art and text behind it without turning the
 * panel into flat colour. The tint comes from [NowPlayingColours.panelTint],
 * the same pale artwork tint as the play/pause pill.
 */
internal val NowGlassPanelAppearance = GlassAppearance(
    bevelWidth = 12.dp,
    extrusion = 4.dp,
    strength = 70f,
    aberration = 10f,
    blurRadius = 10.dp,
)

/**
 * A round glass icon button wearing the same artwork tint and ink as the
 * frosted popups, for the Lyrics top bar (back and "•••").
 */
@Composable
internal fun GlassScope.NowGlassIconButton(
    colours: NowPlayingColours,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    GlassIconButton(
        onClick = onClick,
        modifier = modifier,
        size = GlassButtonSize.Medium,
        containerColor = colours.panelTint,
        contentColor = colours.onPanel,
        tintAlpha = 1f,
        content = content,
    )
}

/** Where the "•••" button sits in the screen's own coordinates, for the menu panel. */
@Stable
internal class NowMenuAnchor {
    private var buttonInRoot by mutableStateOf<Rect?>(null)
    private var originInRoot by mutableStateOf(Offset.Zero)

    /** The button's rect in the screen's coordinates, or null before its first layout. */
    val rect: Rect?
        get() = buttonInRoot?.let { rect ->
            Rect(
                left = rect.left - originInRoot.x,
                top = rect.top - originInRoot.y,
                right = rect.right - originInRoot.x,
                bottom = rect.bottom - originInRoot.y,
            )
        }

    /** Call on the screen's root: it records where the screen starts on the root. */
    fun onRootPositioned(coordinates: LayoutCoordinates) {
        originInRoot = coordinates.positionInRoot()
    }

    /** Call on the "•••" button: it records where the button sits on the root. */
    fun onButtonPositioned(coordinates: LayoutCoordinates) {
        buttonInRoot = coordinates.boundsInRoot()
    }
}

/** The tool states that the dock dots, the menu labels and the sheets show. */
@Immutable
internal data class NowControlState(
    val shuffled: Boolean,
    val repeat: RepeatMode,
    val sleepTimerActive: Boolean,
    val speedChanged: Boolean,
    val abRepeatMarked: Boolean,
    val equalizerActive: Boolean,
    val bookmarksActive: Boolean,
    val outputPinned: Boolean,
)

/** Reads the playback sessions and stores once, for both Now Playing and Lyrics. */
@Composable
internal fun rememberNowControlState(controller: PlayerController, track: Track): NowControlState {
    val output by AudioOutputSession.state.collectAsState()
    val sleepTimer by SleepTimerSession.state.collectAsState()
    val tools by PlaybackToolsSession.state.collectAsState()
    val equalizer by EqualizerSession.state.collectAsState()
    return NowControlState(
        shuffled = controller.queue.shuffled,
        repeat = controller.repeatMode,
        sleepTimerActive = sleepTimer.timer != SleepTimerState.Off,
        speedChanged = tools.currentSpeed != DEFAULT_PLAYBACK_SPEED,
        abRepeatMarked = tools.abRepeat.startMs != null,
        equalizerActive = eqIsActive(equalizer.enabled, equalizer.bandLevelsMb),
        bookmarksActive = BookmarkStore.bookmarks.any { it.trackId == track.id },
        outputPinned = !output.followsSystem,
    )
}

/**
 * The "•••" menu with its actions wired: the same menu on Now Playing and on
 * Lyrics. [onEditLyrics] adds the "Edit lyrics" item (Lyrics screen only).
 */
@Composable
internal fun GlassScope.NowMenu(
    overlays: NowOverlays,
    state: NowControlState,
    colours: NowPlayingColours,
    anchor: Rect?,
    controller: PlayerController,
    haptics: (HapticKind) -> Unit,
    onEditLyrics: (() -> Unit)? = null,
) {
    if (!overlays.menu) return
    NowMenuOverlay(
        anchor = anchor,
        colours = colours,
        shuffled = state.shuffled,
        repeat = state.repeat,
        abRepeatMarked = state.abRepeatMarked,
        bookmarksActive = state.bookmarksActive,
        equalizerActive = state.equalizerActive,
        onDismiss = { overlays.menu = false },
        onShuffle = {
            controller.setShuffle(!state.shuffled)
            haptics(HapticKind.Tick)
        },
        onRepeat = {
            controller.cycleRepeat()
            haptics(HapticKind.Tick)
        },
        onABRepeat = { overlays.abRepeat = true },
        onBookmarks = { overlays.bookmarks = true },
        onEqualizer = { overlays.equalizer = true },
        onWhy = { overlays.whySong = true },
        onShare = { overlays.share = true },
        onFileInfo = { overlays.fileInfo = true },
        onEditLyrics = onEditLyrics,
    )
}

/**
 * The "•••" menu, drawn inside the screen's own glass scope so its panel is
 * real glass: the screen behind it is blurred, tinted by the artwork and
 * edged by the lens, exactly like the rest of the interface. It floats just
 * above the "•••" button, right-aligned to it, and falls back below or
 * clamps when the screen is too short; then the item list scrolls.
 *
 * [anchor] is the button's bounds in the screen's coordinates. Pass
 * [onEditLyrics] on the Lyrics screen to add its "Edit lyrics" item.
 */
@Composable
internal fun GlassScope.NowMenuOverlay(
    anchor: Rect?,
    colours: NowPlayingColours,
    shuffled: Boolean,
    repeat: RepeatMode,
    abRepeatMarked: Boolean,
    bookmarksActive: Boolean,
    equalizerActive: Boolean,
    onDismiss: () -> Unit,
    onShuffle: () -> Unit,
    onRepeat: () -> Unit,
    onABRepeat: () -> Unit,
    onBookmarks: () -> Unit,
    onEqualizer: () -> Unit,
    onWhy: () -> Unit,
    onShare: () -> Unit,
    onFileInfo: () -> Unit,
    onEditLyrics: (() -> Unit)? = null,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        // Invisible dismiss layer: a tap outside the panel closes the menu.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
        )
        if (anchor != null) {
            Layout(
                modifier = Modifier.fillMaxSize(),
                content = {
                    Box(
                        modifier = Modifier
                            .width(NowMenuWidth)
                            .glass(
                                corners = GlassCorners(NacreRadius.lg),
                                tint = colours.panelTint,
                                appearance = NowGlassPanelAppearance,
                            )
                            // Swallow taps on the panel so they don't dismiss it.
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {},
                            ),
                    ) {
                        Column(
                            modifier = Modifier
                                .verticalScroll(rememberScrollState())
                                .padding(vertical = 6.dp),
                        ) {
                            NowMenuItem(
                                colours = colours,
                                icon = Icons.Rounded.Shuffle,
                                label = if (shuffled) "Shuffle on" else "Shuffle",
                                active = shuffled,
                                onClick = { onShuffle(); onDismiss() },
                            )
                            NowMenuItem(
                                colours = colours,
                                icon = if (repeat == RepeatMode.One) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                label = repeatLabel(repeat),
                                active = repeat != RepeatMode.Off,
                                onClick = { onRepeat(); onDismiss() },
                            )
                            NowMenuItem(
                                colours = colours,
                                icon = Icons.Rounded.Loop,
                                label = if (abRepeatMarked) "A-B repeat on" else "A-B repeat",
                                active = abRepeatMarked,
                                onClick = { onABRepeat(); onDismiss() },
                            )
                            NowMenuDivider(colours)
                            NowMenuItem(
                                colours = colours,
                                icon = Icons.Rounded.BookmarkAdd,
                                label = "Bookmarks",
                                active = bookmarksActive,
                                onClick = { onBookmarks(); onDismiss() },
                            )
                            NowMenuItem(
                                colours = colours,
                                icon = Icons.Rounded.Equalizer,
                                label = if (equalizerActive) "Equaliser on" else "Equaliser",
                                active = equalizerActive,
                                onClick = { onEqualizer(); onDismiss() },
                            )
                            NowMenuDivider(colours)
                            NowMenuItem(
                                colours = colours,
                                icon = Icons.Rounded.Lightbulb,
                                label = "Why this song?",
                                onClick = { onWhy(); onDismiss() },
                            )
                            NowMenuItem(
                                colours = colours,
                                icon = Icons.Rounded.Share,
                                label = "Share card",
                                onClick = { onShare(); onDismiss() },
                            )
                            NowMenuItem(
                                colours = colours,
                                icon = Icons.Rounded.Info,
                                label = "File info",
                                onClick = { onFileInfo(); onDismiss() },
                            )
                            if (onEditLyrics != null) {
                                NowMenuDivider(colours)
                                NowMenuItem(
                                    colours = colours,
                                    icon = Icons.Rounded.Edit,
                                    label = "Edit lyrics",
                                    onClick = { onEditLyrics(); onDismiss() },
                                )
                            }
                        }
                    }
                },
            ) { measurables, constraints ->
                val margin = 16.dp.roundToPx()
                val gap = 8.dp.roundToPx()
                val widthPx = NowMenuWidth.roundToPx()
                    .coerceAtMost((constraints.maxWidth - margin * 2).coerceAtLeast(0))
                val card = measurables.first().measure(
                    Constraints(
                        minWidth = widthPx,
                        maxWidth = widthPx,
                        minHeight = 0,
                        maxHeight = (constraints.maxHeight - margin * 2).coerceAtLeast(0),
                    ),
                )
                val x = (anchor.right.roundToInt() - card.width)
                    .coerceIn(margin, (constraints.maxWidth - margin - card.width).coerceAtLeast(margin))
                val above = anchor.top.roundToInt() - gap - card.height
                val below = anchor.bottom.roundToInt() + gap
                val y = when {
                    above >= margin -> above
                    below + card.height <= constraints.maxHeight - margin -> below
                    else -> (constraints.maxHeight - margin - card.height).coerceAtLeast(margin)
                }
                layout(constraints.maxWidth, constraints.maxHeight) { card.place(x, y) }
            }
        }
    }
}

private fun repeatLabel(repeat: RepeatMode): String = when (repeat) {
    RepeatMode.Off -> "Repeat off"
    RepeatMode.All -> "Repeat all"
    RepeatMode.One -> "Repeat one"
}

@Composable
private fun NowMenuItem(
    colours: NowPlayingColours,
    icon: ImageVector,
    label: String,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val highlight by animateColorAsState(
        targetValue = if (pressed) colours.onPanel.copy(alpha = 0.09f) else Color.Transparent,
        animationSpec = tween(durationMillis = 90),
        label = "menuItemPress",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp)
            .height(46.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(highlight)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (active) colours.panelAccent else colours.onPanel.copy(alpha = 0.72f),
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(14.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = if (active) colours.panelAccent else colours.onPanel,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun NowMenuDivider(colours: NowPlayingColours) {
    HorizontalDivider(
        color = colours.onPanel.copy(alpha = 0.16f),
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
    )
}
