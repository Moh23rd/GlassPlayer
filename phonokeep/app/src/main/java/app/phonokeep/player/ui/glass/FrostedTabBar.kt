package app.phonokeep.player.ui.glass

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role as SemanticsRole
import androidx.compose.ui.unit.dp
import app.phonokeep.player.ui.CodaHaptics
import app.phonokeep.player.ui.CodaIcon
import app.phonokeep.player.ui.CodaMotion
import app.phonokeep.player.ui.CodaText
import app.phonokeep.player.ui.theme.CodaTheme
import app.phonokeep.player.ui.theme.CodaType
import java.util.Random

/**
 * The frosted look of the bottom chrome: the tab bar and the mini player share
 * one static glass. It is a calm blur of the page behind, a milky tint and a
 * flat rim (no lens and no shine), with a fine film grain over it, so the two
 * pills read as the same etched glass.
 */
private val FrostBlur = 26.dp
private val FrostShadow = 14.dp

/** Blur radius of the tab bar and the mini player. */
internal val FrostedBlur = FrostBlur

/** The static frosted tab bar: one calm pill of blurred page content with fine film grain. */
@Composable
fun FrostedTabBar(
    items: List<GlassTabItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = CodaTheme.colors
    val palette = LocalGlassPalette.current
    val backdrop = LocalGlassBackdrop.current
    val view = LocalView.current
    val shape = RoundedCornerShape(50)
    val grain = rememberGrain()
    val grainAlpha = grainAlphaFor(palette)
    val selectedTint = if (colors.dark) colors.accent else colors.accentDeep
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(GlassTokens.TabBarHeight)
            .frostedShadow(shape)
            .frostedSurface(backdrop, shape, palette),
    ) {
        val count = items.size.coerceAtLeast(1)
        val tabWidth = maxWidth / count
        val inset = 4.dp
        val chosen = selectedIndex.coerceIn(0, count - 1)
        val pillX by animateDpAsState(
            targetValue = tabWidth * chosen + inset,
            animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 420f),
            label = "tabPill",
        )
        // The chosen-tab marker: a flat accent lens resting on the frosted bar.
        val marker = RoundedCornerShape(50)
        Box(
            Modifier
                .offset(x = pillX, y = 5.dp)
                .width((tabWidth - inset * 2).coerceAtLeast(0.dp))
                .height((maxHeight - 10.dp).coerceAtLeast(0.dp))
                .background(colors.accent.copy(alpha = if (colors.dark) 0.20f else 0.12f), marker)
                .border(1.dp, colors.accent.copy(alpha = if (colors.dark) 0.28f else 0.16f), marker),
        )
        // Fine grain over the glass and the marker, under the icons.
        Box(Modifier.matchParentSize().grainOverlay(grain, grainAlpha))
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            items.forEachIndexed { index, item ->
                val isSelected = index == selectedIndex
                val tint by animateColorAsState(
                    targetValue = if (isSelected) selectedTint else colors.floatingInactive,
                    animationSpec = tween(CodaMotion.NORMAL, easing = CodaMotion.Ease),
                    label = "tabTint",
                )
                val source = remember { MutableInteractionSource() }
                val pressed by source.collectIsPressedAsState()
                val scale by animateFloatAsState(
                    targetValue = if (pressed) 0.90f else 1f,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 700f),
                    label = "tabPress",
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .selectable(
                            selected = isSelected,
                            interactionSource = source,
                            indication = null,
                            role = SemanticsRole.Tab,
                            onClick = {
                                if (!isSelected) {
                                    CodaHaptics.tick(view)
                                    onSelect(index)
                                }
                            },
                        )
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(1.dp, Alignment.CenterVertically),
                ) {
                    CodaIcon(item.icon, tint, size = 24.dp)
                    CodaText(item.label, style = CodaType.TabLabel, color = tint, maxLines = 1)
                }
            }
        }
    }
}

// --- Shared frosted surface: tab bar and mini player ---------------------------------

/** The fine film grain of the frosted chrome, made once and reused by both pills. */
@Composable
internal fun rememberGrain(): ShaderBrush = remember { grainBrush() }

/** How strongly the grain shows on the frosted glass of [palette]. */
internal fun grainAlphaFor(palette: GlassPalette): Float = if (palette.dark) 0.42f else 0.36f

/**
 * The shared frosted glass: a static blur (no lens, no refraction), a milky tint
 * and one flat rim colour. The content behind stays calm and soft.
 */
@Composable
internal fun Modifier.frostedSurface(backdrop: RuneBackdrop?, shape: Shape, palette: GlassPalette): Modifier = runeGlass(
    backdrop = backdrop,
    shape = shape,
    tint = palette.surface.copy(alpha = if (palette.dark) 0.62f else 0.58f),
    fallback = palette.surface,
    blur = FrostBlur,
    refract = false,
    rim = if (palette.dark) Color.White.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.60f),
)

/** A soft, low shadow that lifts a frosted pill off the page. */
internal fun Modifier.frostedShadow(shape: Shape): Modifier = shadow(
    FrostShadow,
    shape,
    clip = false,
    ambientColor = Color.Black.copy(alpha = 0.14f),
    spotColor = Color.Black.copy(alpha = 0.14f),
)

/** Draws the fine grain over a frosted surface. */
internal fun Modifier.grainOverlay(grain: ShaderBrush, alpha: Float): Modifier =
    drawWithCache { onDrawBehind { drawRect(brush = grain, alpha = alpha) } }

/**
 * A small tile of film grain: soft two-pixel clumps with a fine per-pixel jitter,
 * light and dark specks mixed together. Strong specks are rare, so the grain
 * shows as an even etch and never as digital noise. The tile repeats with no seam.
 */
private fun grainBrush(): ShaderBrush {
    val size = 128
    val half = size / 2
    val random = Random(23)
    val clumps = FloatArray(half * half) { random.nextFloat() }
    val pixels = IntArray(size * size)
    for (y in 0 until size) {
        for (x in 0 until size) {
            val clump = clumps[(y / 2) * half + (x / 2)]
            val fine = random.nextFloat()
            val v = (clump * 0.58f + fine * 0.42f) * 2f - 1f
            val light = v > 0f
            val s = v * v * v * (if (light) 0.36f else 0.32f)
            val alpha = (s * 255f).toInt().coerceIn(0, 255)
            pixels[y * size + x] = (alpha shl 24) or if (light) 0xFFFFFF else 0x000000
        }
    }
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    bitmap.setPixels(pixels, 0, size, 0, 0, size, size)
    return ShaderBrush(ImageShader(bitmap.asImageBitmap(), TileMode.Repeated, TileMode.Repeated))
}
