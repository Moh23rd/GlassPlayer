package app.nacre.player.ui.glass

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role as SemanticsRole
import androidx.compose.ui.unit.dp
import app.nacre.player.ui.CodaHaptics
import app.nacre.player.ui.CodaIcon
import app.nacre.player.ui.CodaMotion
import app.nacre.player.ui.CodaText
import app.nacre.player.ui.theme.CodaTheme
import app.nacre.player.ui.theme.CodaType
import java.util.Random

/**
 * The static frosted tab bar: one calm pill of blurred page content with a
 * fine, fixed film grain over it, so the bar feels like etched glass instead
 * of flat paint. Taps switch tabs with a quiet accent pill that slides to the
 * chosen tab and a short press-in on the tab under the finger. Unlike the
 * liquid glass bar there is no lens and no drag: the surface never moves.
 */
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
    val grain = remember { grainBrush() }
    // A light dusting of grain: present up close, never louder than the icons.
    val grainAlpha = if (palette.dark) 0.22f else 0.16f
    val selectedTint = if (colors.dark) colors.accent else colors.accentDeep
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(GlassTokens.TabBarHeight)
            .runeGlass(
                backdrop = backdrop,
                shape = shape,
                tint = palette.surface.copy(alpha = if (palette.dark) 0.50f else 0.46f),
                fallback = palette.surface,
                blur = 18.dp,
                refract = false,
            )
            .drawWithCache {
                onDrawBehind {
                    drawRect(brush = grain, alpha = grainAlpha)
                }
            },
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
        // The chosen-tab marker: a soft accent lens resting on the frosted bar.
        Box(
            Modifier
                .offset(x = pillX, y = 5.dp)
                .width((tabWidth - inset * 2).coerceAtLeast(0.dp))
                .height((maxHeight - 10.dp).coerceAtLeast(0.dp))
                .background(colors.accent.copy(alpha = if (colors.dark) 0.22f else 0.14f), shape),
        )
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

/** A small tile of static film grain: fine light and dark specks, tiled as a shader. */
private fun grainBrush(): ShaderBrush {
    val size = 160
    val pixels = IntArray(size * size)
    val random = Random(11)
    for (i in pixels.indices) {
        val strength = random.nextInt(256)
        val light = random.nextBoolean()
        val alpha = if (light) (strength * 0.46f).toInt() else (strength * 0.34f).toInt()
        pixels[i] = (alpha shl 24) or if (light) 0xFFFFFF else 0x000000
    }
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    bitmap.setPixels(pixels, 0, size, 0, 0, size, size)
    return ShaderBrush(ImageShader(bitmap.asImageBitmap(), TileMode.Repeated, TileMode.Repeated))
}
