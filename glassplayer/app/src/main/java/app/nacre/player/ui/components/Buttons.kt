package app.nacre.player.ui.components

import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.nacre.player.R
import app.nacre.player.ui.design.NacreHaptics
import app.nacre.player.ui.design.NacreMotion
import app.nacre.player.ui.design.NacreSpace
import app.nacre.player.ui.design.NacreTheme
import app.nacre.player.ui.design.capsuleShape
import app.nacre.player.ui.icons.GenIcons

/**
 * The shared press response for every tappable row, tile and button (spec
 * 3.5): a pressed fill (`fill`) under the finger, and an optional 0.96 scale
 * that springs back with [NacreMotion.snappy]. No ripple. Reduce Motion drops
 * the scale and keeps the fill.
 *
 * Apply a clip before this modifier when the shape is rounded; the fill and
 * scale then stay inside the shape.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.amPressable(
    onClick: () -> Unit,
    enabled: Boolean = true,
    role: Role? = Role.Button,
    onClickLabel: String? = null,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
    scaleOnPress: Boolean = false,
    pressedScale: Float = 0.96f,
    pressedFill: Boolean = true,
    pressFill: Color? = null,
): Modifier {
    val colors = NacreTheme.colors
    val reduced = NacreTheme.reducedMotion
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && scaleOnPress && !reduced) pressedScale else 1f,
        animationSpec = NacreMotion.snappy(reduced),
        label = "amPressScale",
    )
    val fill = pressFill ?: colors.fill
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .drawBehind {
            if (pressed && pressedFill) drawRect(color = fill)
        }
        .combinedClickable(
            interactionSource = interaction,
            indication = null,
            enabled = enabled,
            onClickLabel = onClickLabel,
            role = role,
            onLongClickLabel = onLongClickLabel,
            onLongClick = onLongClick,
            onClick = onClick,
        )
}

/** The three button kinds of spec section 5. */
enum class AmButtonKind {
    /** Capsule in the accent colour with white ink: the primary action (Play). */
    Filled,

    /** Capsule in a soft accent tint: the secondary action (Shuffle). */
    Tinted,

    /** Accent text only: tertiary actions and "See All" style buttons. */
    Plain,
}

/**
 * The shared button: capsule, 50 dp tall (44 dp for [AmButtonKind.Plain]),
 * 17 sp semibold label, optional 18 dp glyph. Filled and Tinted buttons press
 * with a small 0.97 scale; a disabled button dims to 35%. Fill the width with
 * `Modifier.weight(1f)` inside an [AmPlaySplit] row.
 */
@Composable
fun AmButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: AmButtonKind = AmButtonKind.Filled,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    val colors = NacreTheme.colors
    val type = NacreTheme.type
    val haptics = rememberAmHaptics()
    val container = when (kind) {
        AmButtonKind.Filled -> colors.accent
        AmButtonKind.Tinted -> colors.accentSoft
        AmButtonKind.Plain -> Color.Transparent
    }
    val content = when (kind) {
        AmButtonKind.Filled -> colors.accentInk
        AmButtonKind.Tinted, AmButtonKind.Plain -> colors.accentText
    }
    val labelStyle = if (kind == AmButtonKind.Plain) type.body else type.headline
    val shape = capsuleShape()
    val horizontal = if (kind == AmButtonKind.Plain) NacreSpace.m else NacreSpace.xl
    Row(
        modifier = modifier
            .height(if (kind == AmButtonKind.Plain) NacreSpace.buttonCompact else NacreSpace.buttonHeight)
            .graphicsLayer { alpha = if (enabled) 1f else 0.35f }
            .clip(shape)
            .background(container)
            .amPressable(
                onClick = {
                    haptics(NacreHaptics.Kind.Press)
                    onClick()
                },
                enabled = enabled,
                scaleOnPress = kind != AmButtonKind.Plain,
                pressedScale = 0.97f,
                pressFill = if (kind == AmButtonKind.Filled) Color.White.copy(alpha = 0.14f) else colors.fill,
            )
            .padding(horizontal = horizontal),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = text,
            style = labelStyle,
            color = content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * A content-layer icon button in a round 48 dp target with a 22 dp glyph and
 * a circular press fill (0.92 scale). Optional [background] draws a backplate
 * for dark stages and toolbars; [tint] overrides the label colour (use the
 * stage ink tokens on artwork).
 */
@Composable
fun AmIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color? = null,
    enabled: Boolean = true,
    size: Dp = NacreSpace.touch,
    iconSize: Dp = 22.dp,
    background: Color? = null,
) {
    val colors = NacreTheme.colors
    val haptics = rememberAmHaptics()
    val ink = tint ?: colors.label
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .then(if (background != null) Modifier.background(background) else Modifier)
            .amPressable(
                onClick = {
                    haptics(NacreHaptics.Kind.Press)
                    onClick()
                },
                enabled = enabled,
                pressedFill = background == null,
                scaleOnPress = true,
                pressedScale = 0.92f,
            )
            .graphicsLayer { alpha = if (enabled) 1f else 0.35f },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = ink,
            modifier = Modifier.size(iconSize),
        )
    }
}

/**
 * The detail-page action row: a wide filled Play button, a wide tinted
 * Shuffle button and (when [onMore] is set) a ••• icon button, 12 dp apart.
 * The two wide buttons share the row equally. Place it inside the page
 * margin.
 */
@Composable
fun AmPlaySplit(
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    modifier: Modifier = Modifier,
    onMore: (() -> Unit)? = null,
    @StringRes moreDescriptionRes: Int = R.string.am_more_options,
    @StringRes playLabelRes: Int = R.string.am_play,
    @StringRes shuffleLabelRes: Int = R.string.am_shuffle,
    playEnabled: Boolean = true,
    shuffleEnabled: Boolean = true,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(NacreSpace.m),
    ) {
        AmButton(
            text = stringResource(playLabelRes),
            onClick = onPlay,
            modifier = Modifier.weight(1f),
            kind = AmButtonKind.Filled,
            icon = GenIcons.Rounded.PlayArrow,
            enabled = playEnabled,
        )
        AmButton(
            text = stringResource(shuffleLabelRes),
            onClick = onShuffle,
            modifier = Modifier.weight(1f),
            kind = AmButtonKind.Tinted,
            icon = GenIcons.Rounded.Shuffle,
            enabled = shuffleEnabled,
        )
        if (onMore != null) {
            AmIconButton(
                icon = GenIcons.Rounded.MoreVert,
                contentDescription = stringResource(moreDescriptionRes),
                onClick = onMore,
            )
        }
    }
}

/**
 * A filter or selection chip: 32 dp capsule, 13 sp semibold label, optional
 * 14 dp glyph. Selected chips take the soft accent fill and accent text;
 * unselected chips sit on `fill`. Selecting gives a Selection haptic.
 */
@Composable
fun AmChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    val colors = NacreTheme.colors
    val haptics = rememberAmHaptics()
    val interaction = remember { MutableInteractionSource() }
    val content = if (selected) colors.accentText else colors.label
    Row(
        modifier = modifier
            .height(32.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.35f }
            .clip(capsuleShape())
            .background(if (selected) colors.accentSoft else colors.fill)
            .selectable(
                selected = selected,
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Tab,
                onClick = {
                    haptics(NacreHaptics.Kind.Selection)
                    onClick()
                },
            )
            .padding(horizontal = NacreSpace.m),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(14.dp),
            )
        }
        Text(
            text = text,
            style = NacreTheme.type.footnoteEmphasized,
            color = content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
