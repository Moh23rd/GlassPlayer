package app.nacre.player.ui.glass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nacre.player.ui.CodaText
import app.nacre.player.ui.theme.CodaTheme
import app.nacre.player.ui.theme.CodaType

/** Kit button heights: 32, 40, 48 or 64 px. One height per row. */
enum class GlassButtonSize(val height: Dp, val padH: Dp, val icon: Dp, val gap: Dp) {
    Sm(32.dp, 14.dp, 16.dp, 6.dp),
    Md(40.dp, 18.dp, 18.dp, 7.dp),
    Lg(48.dp, 22.dp, 20.dp, 8.dp),
    Xl(64.dp, 28.dp, 22.dp, 9.dp),
}

enum class GlassMaterial { Clear, Tinted }

enum class GlassIconPosition { Start, End }

/** The kit's PRESS spring: {omega 16, zeta 0.6}. */
internal val GlassPress = spring<Float>(dampingRatio = 0.6f, stiffness = 16f * 16f)

/** Press feedback shared by the glass buttons: a small give and the kit's press light. */
@Composable
private fun rememberPress(source: MutableInteractionSource): Pair<Float, Float> {
    val pressed by source.collectIsPressedAsState()
    val press = remember { Animatable(0f) }
    LaunchedEffect(pressed) {
        press.animateTo(if (pressed) 1f else 0f, GlassPress)
    }
    return press.value to press.value
}

/**
 * A button made of glass. Clear glass bends the page behind it; tinted glass
 * takes [tint] and adds light and shadow. Pressing gives a little and lights it.
 */
@Composable
fun GlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    iconPosition: GlassIconPosition = GlassIconPosition.End,
    size: GlassButtonSize = GlassButtonSize.Md,
    material: GlassMaterial = GlassMaterial.Clear,
    tint: Color = CodaTheme.colors.accent,
    contentColor: Color? = null,
    enabled: Boolean = true,
    fillWidth: Boolean = false,
) {
    val palette = LocalGlassPalette.current
    val source = remember { MutableInteractionSource() }
    val (press, light) = rememberPress(source)
    val ink = contentColor ?: if (material == GlassMaterial.Tinted) Color.White else palette.text
    val body = modifier
        .height(size.height)
        .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
        .alpha(if (enabled) 1f else 0.45f)
        .graphicsLayer {
            val s = 1f - 0.05f * press
            scaleX = s
            scaleY = s
        }
        .clickable(
            interactionSource = source,
            indication = null,
            enabled = enabled,
            role = Role.Button,
            onClick = onClick,
        )
    Glass(
        modifier = body,
        corner = GlassCorner.Pill,
        tone = if (material == GlassMaterial.Tinted) tint else null,
        light = light,
    ) {
        Row(
            modifier = Modifier.height(size.height).padding(horizontal = size.padH),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(size.gap, Alignment.CenterHorizontally),
        ) {
            if (icon != null && iconPosition == GlassIconPosition.Start) ButtonIcon(icon, ink, size, press)
            CodaText(
                text = text,
                style = if (size == GlassButtonSize.Sm) CodaType.Button.copy(fontSize = 14.sp, lineHeight = 18.sp) else CodaType.Button,
                color = ink,
                maxLines = 1,
            )
            if (icon != null && iconPosition == GlassIconPosition.End) ButtonIcon(icon, ink, size, press)
        }
    }
}

@Composable
private fun ButtonIcon(icon: ImageVector, tint: Color, size: GlassButtonSize, press: Float) {
    Image(
        imageVector = icon,
        contentDescription = null,
        modifier = Modifier.size(size.icon).graphicsLayer {
            val s = 1f + 0.06f * press
            scaleX = s
            scaleY = s
        },
        colorFilter = ColorFilter.tint(tint),
    )
}

/** An icon-only glass button. Give it a [contentDescription]: icon-only controls need a name. */
@Composable
fun GlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    iconSize: Dp = 19.dp,
    material: GlassMaterial = GlassMaterial.Clear,
    tint: Color = CodaTheme.colors.accent,
    tintContent: Color? = null,
    enabled: Boolean = true,
) {
    val palette = LocalGlassPalette.current
    val source = remember { MutableInteractionSource() }
    val (press, light) = rememberPress(source)
    val ink = tintContent ?: if (material == GlassMaterial.Tinted) Color.White else palette.text
    Glass(
        modifier = modifier
            .size(size)
            .alpha(if (enabled) 1f else 0.45f)
            .graphicsLayer {
                val s = 1f - 0.06f * press
                scaleX = s
                scaleY = s
            }
            .clickable(
                interactionSource = source,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        corner = GlassCorner.Pill,
        tone = if (material == GlassMaterial.Tinted) tint else null,
        light = light,
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(size)) {
            Image(
                imageVector = icon,
                contentDescription = contentDescription,
                modifier = Modifier.size(iconSize),
                colorFilter = ColorFilter.tint(ink),
            )
        }
    }
}

/**
 * Two or more actions sharing one glass body (the kit's Button Group), split
 * by fine hairlines. Items sit 0 px apart: one body, so nothing needs to melt.
 * Clear glass where a backdrop is behind it (Now Playing), the frosted surface elsewhere.
 */
@Composable
fun GlassButtonGroup(
    modifier: Modifier = Modifier,
    height: Dp = 48.dp,
    tone: Color? = null,
    content: @Composable RowScope.() -> Unit,
) {
    Glass(
        modifier = modifier.height(height),
        corner = GlassCorner.Pill,
        tone = tone,
    ) {
        Row(
            modifier = Modifier.height(height),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

/** One action inside a [GlassButtonGroup]. */
@Composable
fun RowScope.GlassGroupAction(
    text: String,
    icon: ImageVector,
    contentDescription: String? = null,
    onClick: () -> Unit,
    iconSize: Dp = 20.dp,
    enabled: Boolean = true,
    contentColor: Color = LocalGlassPalette.current.text,
) {
    val source = remember { MutableInteractionSource() }
    val (press, _) = rememberPress(source)
    Box(
        modifier = Modifier
            .fillMaxHeight()
            .alpha(if (enabled) 1f else 0.45f)
            .graphicsLayer {
                val s = 1f - 0.05f * press
                scaleX = s
                scaleY = s
            }
            .clickable(
                interactionSource = source,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Image(
                imageVector = icon,
                contentDescription = contentDescription ?: text,
                modifier = Modifier.size(iconSize),
                colorFilter = ColorFilter.tint(contentColor),
            )
            CodaText(text, style = CodaType.Button.copy(fontSize = 14.sp, lineHeight = 18.sp), color = contentColor, maxLines = 1)
        }
    }
}

/** A fine hairline between two actions of a group. */
@Composable
fun GlassGroupDivider(height: Dp = 20.dp, color: Color = LocalGlassPalette.current.text) {
    Box(
        Modifier
            .width(1.dp)
            .height(height)
            .drawBehind { drawRect(color.copy(alpha = 0.18f)) }
    )
}
