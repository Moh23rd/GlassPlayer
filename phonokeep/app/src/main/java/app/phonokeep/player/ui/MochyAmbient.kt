package app.phonokeep.player.ui

import android.graphics.Bitmap
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.core.graphics.ColorUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

// ---------------------------------------------------------------------------
// Ambient backdrop of the flagship player, ported from Mochy: the cover's
// colours drift in soft pools behind the whole player and turn slowly.
// ---------------------------------------------------------------------------

/** How long the colours take to drift to a new set. */
private const val FadeMs = 1_400

/** A new set that's barely different is let go, so small changes never make it flicker. */
private const val MinChange = 0.035f

/** How often a fade hands out new colours: soft colours stepping 30 times a second look as smooth as 120. */
private const val PublishMs = 33L

internal const val ToneSeamLeft = 0
internal const val ToneSeamRight = 1
internal const val ToneDeep = 2
internal const val ToneAccent = 3

/** Not a colour you see: a grey whose level says how much of the picture under the text is near white. */
internal const val ToneGlare = 4

/** What the cover's lower end melts into under the title. */
internal const val ToneMelt = 5

/** The cover cut into a grid, each cell's own colour kept where it sits. */
internal const val GridSide = 4
internal const val ToneGrid = 6
private const val ToneCount = ToneGrid + GridSide * GridSide

private const val GlareLuma = 194
private const val GlareFrom = 0.35f
private const val GlareTo = 0.75f
private const val MeltFrom = 0.8f
private const val MeltSaturation = 0.95f
private const val MeltMostSaturation = 0.45f
private const val MeltMostLight = 0.4f
private const val BrightestTone = 0.6f

private val AmbientStart = Color(0xFF2B2A2D)

/**
 * The colours the flagship's backdrop drifts between (the cover's bottom edge left and
 * right, a deep one and an accent), plus how glaring the picture is under the text and the
 * cover's 4x4 colour grid.
 */
@Stable
class AmbientColors internal constructor(private val scope: CoroutineScope) {
    // Handed out at most 30 times a second while it fades, so a fade never redraws the player every frame.
    private var shownTones by mutableStateOf(List(ToneCount) { if (it == ToneGlare) Color.Black else AmbientStart })
    private var target: List<Color>? = null
    private var fade: Job? = null

    fun tone(index: Int): Color = shownTones[index]

    /** The grid's colours as red, green, blue, alpha for each cell, row by row, ready for the shader. */
    fun gridInto(out: FloatArray) {
        for (cell in 0 until GridSide * GridSide) {
            val c = shownTones[ToneGrid + cell]
            out[cell * 4] = c.red
            out[cell * 4 + 1] = c.green
            out[cell * 4 + 2] = c.blue
            out[cell * 4 + 3] = 1f
        }
    }

    /** 0 on dark and mid covers, up to 1 when the picture under the title is mostly white; read it while drawing. */
    fun glare(): Float = shownTones[ToneGlare].red

    fun picture(colors: List<Color>, animate: Boolean = true) {
        if (animate) ease(colors) else snap(colors)
    }

    private fun snap(next: List<Color>) {
        if (next.size < ToneCount) return
        fade?.cancel()
        target = next
        shownTones = next
    }

    private fun ease(next: List<Color>) {
        if (next.size < ToneCount) return
        val last = target
        if (last != null && last.indices.all { distance(last[it], next[it]) < MinChange }) return
        target = next
        val from = shownTones
        fade?.cancel()
        fade = scope.launch {
            val start = withFrameMillis { it }
            var handedOut = start
            while (true) {
                val now = withFrameMillis { it }
                val t = ((now - start).toFloat() / FadeMs).coerceIn(0f, 1f)
                if (t >= 1f) break
                if (now - handedOut >= PublishMs) {
                    handedOut = now
                    val k = FastOutSlowInEasing.transform(t)
                    shownTones = List(ToneCount) { lerp(from[it], next[it], k) }
                }
            }
            shownTones = next
        }
    }

    private fun distance(a: Color, b: Color): Float =
        maxOf(abs(a.red - b.red), abs(a.green - b.green), abs(a.blue - b.blue))
}

@Composable
fun rememberAmbientColors(): AmbientColors {
    val scope = rememberCoroutineScope()
    return remember(scope) { AmbientColors(scope) }
}

/** Four tones, the glare and the melt from a frame's pixels. */
internal fun ambientTones(pixels: IntArray, width: Int, height: Int): List<Color> {
    val left = 0
    val right = width
    val top = 0
    val bottom = height
    val span = bottom - top
    val midX = (left + right) / 2
    val seamTop = top + (span * 0.6f).toInt()
    val accentBottom = top + (span * 0.4f).toInt()
    val step = if (width * height > 4_000) 3 else 1

    fun average(x0: Int, x1: Int, y0: Int, y1: Int): Color {
        var r = 0L
        var g = 0L
        var b = 0L
        var n = 0
        var y = y0
        while (y < y1) {
            val row = y * width
            var x = x0
            while (x < x1) {
                val c = pixels[row + x]
                r += (c shr 16) and 0xFF
                g += (c shr 8) and 0xFF
                b += c and 0xFF
                n++
                x += step
            }
            y += step
        }
        if (n == 0) return Color.Black
        return Color(red = (r / n).toInt(), green = (g / n).toInt(), blue = (b / n).toInt())
    }

    // The share of near-white pixels, not the average, so white snow beside a black coat still counts as glaring.
    fun glare(x0: Int, x1: Int, y0: Int, y1: Int): Color {
        var bright = 0
        var n = 0
        var y = y0
        while (y < y1) {
            val row = y * width
            var x = x0
            while (x < x1) {
                val c = pixels[row + x]
                val luma = (54 * ((c shr 16) and 0xFF) + 183 * ((c shr 8) and 0xFF) + 19 * (c and 0xFF)) shr 8
                if (luma >= GlareLuma) bright++
                n++
                x += step
            }
            y += step
        }
        if (n == 0) return Color.Black
        val level = ((bright.toFloat() / n - GlareFrom) / (GlareTo - GlareFrom)).coerceIn(0f, 1f)
        return Color(level, level, level)
    }

    val grid = List(GridSide * GridSide) { cell ->
        val col = cell % GridSide
        val row = cell / GridSide
        val x0 = left + (right - left) * col / GridSide
        val x1 = left + (right - left) * (col + 1) / GridSide
        val y0 = top + span * row / GridSide
        val y1 = top + span * (row + 1) / GridSide
        vividTone(average(x0, maxOf(x1, x0 + 1), y0, maxOf(y1, y0 + 1)))
    }

    return listOf(
        tone(average(left, midX, seamTop, bottom), minLight = 0.14f, maxLight = 0.44f, saturation = 1.05f),
        tone(average(midX, right, seamTop, bottom), minLight = 0.14f, maxLight = 0.44f, saturation = 1.05f),
        tone(average(left, right, top, bottom), minLight = 0.08f, maxLight = 0.26f, saturation = 0.9f),
        tone(average(left, right, top, accentBottom), minLight = 0.16f, maxLight = 0.42f, saturation = 1.25f),
        glare(left, right, seamTop, bottom),
        meltTone(average(left, right, top + (span * MeltFrom).toInt(), bottom)),
    ) + grid
}

/** The ambient tones of a small cover bitmap, or null when the bitmap has no pixels. */
internal fun tonesFromBitmap(bitmap: Bitmap?): List<Color>? {
    if (bitmap == null || bitmap.width <= 0 || bitmap.height <= 0) return null
    val w = bitmap.width
    val h = bitmap.height
    val pixels = IntArray(w * h)
    bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
    return ambientTones(pixels, w, h)
}

/** Fallback tones built from the artwork palette when the cover pixels are not at hand. */
internal fun tonesFromPalette(palette: ArtPalette?): List<Color> {
    val primary = palette?.primary ?: Color(0xFF3B2A5A)
    val secondary = palette?.secondary ?: Color(0xFF1B1630)
    val base = palette?.base ?: Color(0xFF171226)
    val seamL = tone(primary, 0.14f, 0.44f, 1.05f)
    val seamR = tone(secondary, 0.14f, 0.44f, 1.05f)
    val deep = tone(base, 0.08f, 0.26f, 0.9f)
    val accent = tone(primary, 0.16f, 0.42f, 1.25f)
    val grid = List(GridSide * GridSide) { cell ->
        val t = (cell % GridSide) / (GridSide - 1f) * 0.6f + (cell / GridSide) / (GridSide - 1f) * 0.4f
        vividTone(lerp(primary, secondary, t))
    }
    return listOf(seamL, seamR, deep, accent, Color.Black, meltTone(secondary)) + grid
}

private fun Color.light(): Float = 0.2126f * red + 0.7152f * green + 0.0722f * blue

private fun Color.noBrighterThan(most: Float): Color {
    val now = light()
    if (now <= most) return this
    val k = most / now
    return Color(red * k, green * k, blue * k)
}

private fun meltTone(color: Color): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(color.toArgb(), hsl)
    hsl[1] = (hsl[1] * MeltSaturation).coerceAtMost(MeltMostSaturation)
    return Color(ColorUtils.HSLToColor(hsl)).noBrighterThan(MeltMostLight)
}

private fun vividTone(color: Color): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(color.toArgb(), hsl)
    val colourful = ((hsl[1] - 0.06f) / 0.2f).coerceIn(0f, 1f)
    hsl[1] = (hsl[1] * (1f + 0.45f * colourful) + 0.08f * colourful).coerceAtMost(0.9f)
    hsl[2] = 0.1f + 0.42f * hsl[2]
    return Color(ColorUtils.HSLToColor(hsl)).noBrighterThan(BrightestTone)
}

private fun tone(color: Color, minLight: Float, maxLight: Float, saturation: Float): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(color.toArgb(), hsl)
    hsl[1] = (hsl[1] * saturation).coerceAtMost(0.62f)
    hsl[2] = hsl[2].coerceIn(minLight, maxLight)
    return Color(ColorUtils.HSLToColor(hsl)).noBrighterThan(BrightestTone)
}

// The clock's loop, in seconds: every drift in the shader turns a whole number of times in it, so the wrap never shows.
private const val LoopSeconds = 100f

// The colours are soft pools, so a quarter of the pixels scaled back up look the same at a sixteenth of the work.
private const val Downscale = 4

// The drift is slow, so 30 steps a second look like 120 and redraw a quarter as often.
private const val StepsPerSecond = 30f

// The cover's grid of colours spread over the screen, each cell a soft pool in its own place.
private const val AmbientShaderSource = """
uniform float2 resolution;
uniform float time;
uniform float4 grid[16];

const float TAU = 6.2831853;

half4 main(float2 fragCoord) {
    float2 uv = fragCoord / resolution;
    float t = time * TAU / 100.0;

    float2 c = uv - 0.5;
    c.x *= resolution.x / max(resolution.y, 1.0);
    float a = 0.32 * sin(t) + 0.12 * sin(t * 3.0 + 1.1);
    float s = 1.0 + 0.07 * sin(t * 2.0 + 0.6);
    c = float2(c.x * cos(a) - c.y * sin(a), c.x * sin(a) + c.y * cos(a)) / s;

    c += 0.06 * float2(sin(c.y * 4.5 + t * 2.0), cos(c.x * 4.0 - t * 3.0));
    c += 0.035 * float2(sin((c.x + c.y) * 7.0 - t * 4.0), cos((c.x - c.y) * 6.0 + t * 5.0));

    float2 g = clamp((c + 0.5) * 4.0 - 0.5, -1.0, 4.0);
    float3 col = float3(0.0);
    float sum = 0.0001;
    for (int i = 0; i < 16; i++) {
        float fi = float(i);
        float row = floor(fi / 4.0);
        float2 d = g - float2(fi - row * 4.0, row);
        float w = exp(-dot(d, d) * 1.25);
        col += grid[i].rgb * w;
        sum += w;
    }
    col /= sum;

    col *= 1.0 - 0.16 * smoothstep(0.6, 1.0, uv.y);
    float grain = fract(sin(dot(fragCoord, float2(12.9898, 78.233))) * 43758.5453);
    col += (grain - 0.5) / 255.0;
    return half4(half3(col), 1.0);
}
"""

private val sharedAmbientShader: Any? by lazy {
    if (Build.VERSION.SDK_INT >= 33) runCatching { RuntimeShader(AmbientShaderSource) }.getOrNull() else null
}

private class RuntimeShaderBrush(private val shader: RuntimeShader) : ShaderBrush() {
    override fun createShader(size: Size): Shader = shader
}

/** The cover's colours drifting under the player; time is in seconds and loops every 100. */
@Composable
fun AmbientBackdrop(
    colors: AmbientColors,
    modifier: Modifier = Modifier,
    time: () -> Float,
) {
    val currentTime by rememberUpdatedState(time)
    // Only tells the drawing when the next step is due, however often the clock itself ticks.
    val step by remember { derivedStateOf { floor(currentTime() * StepsPerSecond) } }
    val shader = sharedAmbientShader as? RuntimeShader
    Spacer(
        modifier = modifier
            .downscaledLayer()
            .then(
                if (shader != null && Build.VERSION.SDK_INT >= 33) {
                    Modifier.drawWithCache {
                        val brush = RuntimeShaderBrush(shader)
                        val grid = FloatArray(GridSide * GridSide * 4)
                        onDrawBehind {
                            colors.gridInto(grid)
                            shader.setFloatUniform("resolution", size.width, size.height)
                            shader.setFloatUniform("time", step / StepsPerSecond)
                            shader.setFloatUniform("grid", grid)
                            drawRect(brush)
                        }
                    }
                } else {
                    Modifier.drawWithCache {
                        val deep = colors.tone(ToneDeep)
                        val radius = size.maxDimension * 0.55f
                        val blobs = listOf(
                            colors.tone(ToneSeamLeft),
                            colors.tone(ToneSeamRight),
                            colors.tone(ToneAccent),
                        ).map { tone ->
                            Brush.radialGradient(
                                colors = listOf(tone, tone.copy(alpha = 0f)),
                                center = Offset.Zero,
                                radius = radius,
                            )
                        }
                        onDrawBehind {
                            drawRect(deep)
                            val t = step / StepsPerSecond * (2f * PI.toFloat() / LoopSeconds)
                            blobs.forEachIndexed { i, brush ->
                                val cx = size.width * (0.25f + 0.5f * (i % 2) + 0.14f * sin(t * (i + 1) + i * 1.7f))
                                val cy = size.height * (0.55f + 0.18f * i / 2f + 0.08f * cos(t * (i + 2) + i))
                                translate(cx, cy) {
                                    drawCircle(brush, radius = radius, center = Offset.Zero)
                                }
                            }
                        }
                    }
                },
            ),
    )
}

/** Lays the content out a quarter the size and draws it into a small layer of its own, scaled back up to fill the space. */
private fun Modifier.downscaledLayer(): Modifier = layout { measurable, constraints ->
    val width = if (constraints.hasBoundedWidth) constraints.maxWidth else constraints.minWidth
    val height = if (constraints.hasBoundedHeight) constraints.maxHeight else constraints.minHeight
    val small = measurable.measure(
        Constraints.fixed(
            ((width + Downscale - 1) / Downscale).coerceAtLeast(1),
            ((height + Downscale - 1) / Downscale).coerceAtLeast(1),
        )
    )
    layout(width, height) {
        small.placeWithLayer(0, 0) {
            scaleX = Downscale.toFloat()
            scaleY = Downscale.toFloat()
            transformOrigin = TransformOrigin(0f, 0f)
            compositingStrategy = CompositingStrategy.Offscreen
        }
    }
}

// Paced to the shader's 30 hz step so 120 hz screens aren't woken four times per actual redraw.
private const val AmbientWakeMillis = 30L

/** Its own clock for the ambient backdrop: seconds inside the 100 s loop. */
@Composable
fun rememberAmbientClock(running: Boolean): () -> Float {
    val time = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        while (isActive) {
            withInfiniteAnimationFrameNanos { nanos ->
                time.floatValue = ((nanos / 1_000_000L) % (LoopSeconds * 1000f).toLong()) / 1000f
            }
            delay(AmbientWakeMillis)
        }
    }
    return { time.floatValue }
}

/** Works out the ambient tones of the small cover bitmap away from the main thread. */
internal suspend fun ambientTonesFor(art: Bitmap?): List<Color>? = withContext(Dispatchers.Default) {
    runCatching { tonesFromBitmap(art) }.getOrNull()
}

// ---------------------------------------------------------------------------
// Cover frost and melt: the lower end of the big cover melts into its own
// colour under the title, and a blurred copy of the cover sits under it all.
// ---------------------------------------------------------------------------

// Shares of the screen: the colour starts rising well above the title and is all there by the title's top.
private const val MeltTop = 0.38f
private const val MeltFull = 0.535f
// Held past the seek bar's times, then eased off so the blurred cover shows through again further down.
private const val MeltHold = 0.62f
private const val MeltEased = 0.8f
private const val MeltStrength = 0.88f
private const val MeltLow = 0.6f
private const val RiseSteps = 12

private fun meltBrush(colour: Color): Brush {
    val stops = ArrayList<Pair<Float, Color>>(RiseSteps + 5)
    stops += 0f to colour.copy(alpha = 0f)
    for (i in 0..RiseSteps) {
        val t = i / RiseSteps.toFloat()
        val screen = MeltTop + (MeltFull - MeltTop) * t
        stops += screen to colour.copy(alpha = MeltStrength * t * t * (3f - 2f * t))
    }
    stops += MeltHold to colour.copy(alpha = MeltStrength)
    stops += MeltEased to colour.copy(alpha = MeltLow)
    stops += 1f to colour.copy(alpha = MeltLow)
    return Brush.verticalGradient(*stops.toTypedArray())
}

/** The cover's lower end melting into its own colour; lies above the cover and under the frost and text. */
@Composable
fun CoverMeltLayer(colors: AmbientColors, alpha: () -> Float, modifier: Modifier = Modifier) {
    Spacer(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val melt = meltBrush(colors.tone(ToneMelt))
                onDrawBehind {
                    val a = alpha().coerceIn(0f, 1f)
                    if (a > 0.004f) drawRect(melt, alpha = a)
                }
            },
    )
}

/** A blurred copy of the cover below the sharp one, fading in under the cover's bottom edge. */
@Composable
fun CoverFrostLayer(
    art: androidx.compose.ui.graphics.ImageBitmap?,
    palette: ArtPalette?,
    coverShare: Float,
    alphaProvider: () -> Float,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = alphaProvider().coerceIn(0f, 1f)
                compositingStrategy = CompositingStrategy.Offscreen
            }
            .drawWithCache {
                val start = (coverShare - 0.09f).coerceIn(0f, 1f)
                val full = (coverShare + 0.06f).coerceIn(0f, 1f)
                val mask = Brush.verticalGradient(
                    0f to Color.Transparent,
                    start to Color.Transparent,
                    full to Color.Black,
                    1f to Color.Black,
                )
                onDrawWithContent {
                    drawContent()
                    drawRect(mask, blendMode = BlendMode.DstIn)
                }
            },
    ) {
        BlurBackdrop(art, palette, Modifier.fillMaxSize(), true)
    }
}
