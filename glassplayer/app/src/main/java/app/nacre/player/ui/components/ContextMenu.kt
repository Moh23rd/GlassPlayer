package app.nacre.player.ui.components

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.nacre.player.ui.design.NacreHaptics
import app.nacre.player.ui.design.NacreMotion
import app.nacre.player.ui.design.NacreShape
import app.nacre.player.ui.design.NacreSpace
import app.nacre.player.ui.design.NacreTheme
import app.nacre.player.ui.icons.GenIcons
import dev.supergooey.materialglass.glass.GlassScope

/**
 * One row of an [AmContextMenu] (spec 6.10). Rows with the same [group] sit
 * together; a 8 dp gap separates groups. [checked] shows a check mark (true)
 * or reserves its space (false) for toggle rows; [trailingText] shows a
 * secondary value; [destructive] colours the row and its icon red.
 */
@Immutable
data class AmContextItem(
    val label: String,
    val onClick: () -> Unit,
    val icon: ImageVector? = null,
    val trailingText: String? = null,
    val destructive: Boolean = false,
    val enabled: Boolean = true,
    val checked: Boolean? = null,
    val group: Int = 0,
)

/**
 * The glass context menu (spec section 5): a 12 dp rounded glass card, at
 * most 300 dp wide, 12 dp vertical padding, 44 dp rows (20 dp icon, 17 sp
 * label, optional trailing value, optional check mark) grouped with 8 dp
 * gaps. It opens as an overlay in the screen's own [GlassScope] at [align]
 * over a 20% scrim, scales in from its anchor corner with
 * [NacreMotion.snappy], and closes on a tap outside, system Back, or after
 * an item runs.
 *
 * Use it inside an [AmGlassScope] root, after the screen content:
 * `AmContextMenu(visible = menuOpen, onDismissRequest = { menuOpen = false }, items = items)`.
 */
@Composable
fun GlassScope.AmContextMenu(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    items: List<AmContextItem>,
    modifier: Modifier = Modifier,
    alignment: Alignment = Alignment.TopEnd,
    header: (@Composable () -> Unit)? = null,
) {
    if (!visible || items.isEmpty()) return
    val reduced = NacreTheme.reducedMotion
    val tint = rememberGlassTint(AmGlassKind.Regular)
    val appearance = amGlassAppearance()
    val appear = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        if (reduced) {
            appear.snapTo(1f)
        } else {
            appear.snapTo(0f)
            appear.animateTo(1f, NacreMotion.snappy(reduced))
        }
    }
    if (LocalOnBackPressedDispatcherOwner.current != null) {
        BackHandler(onBack = onDismissRequest)
    }

    val originX = when {
        alignment == Alignment.TopEnd || alignment == Alignment.BottomEnd -> 1f
        alignment == Alignment.TopStart || alignment == Alignment.BottomStart -> 0f
        else -> 0.5f
    }
    val originY = if (alignment == Alignment.BottomEnd || alignment == Alignment.BottomStart || alignment == Alignment.BottomCenter) 1f else 0f

    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = appear.value }
                .background(Color.Black.copy(alpha = 0.20f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismissRequest,
                ),
        )
        Column(
            modifier = Modifier
                .align(alignment)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(NacreSpace.l)
                .widthIn(min = 232.dp, max = 300.dp)
                .graphicsLayer {
                    alpha = appear.value
                    val scale = 0.94f + 0.06f * appear.value
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(originX, originY)
                }
                .glass(cornerRadius = NacreShape.menu, tint = tint, appearance = appearance)
                .padding(vertical = NacreSpace.m),
        ) {
            if (header != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = NacreSpace.l, vertical = NacreSpace.s),
                ) {
                    header()
                }
                AmGroupDivider(startIndent = NacreSpace.l)
                Spacer(Modifier.height(NacreSpace.s))
            }
            items.forEachIndexed { index, item ->
                if (index > 0 && item.group != items[index - 1].group) {
                    Spacer(Modifier.height(NacreSpace.s))
                }
                ContextMenuRow(
                    item = item,
                    onClick = {
                        onDismissRequest()
                        item.onClick()
                    },
                )
            }
        }
    }
}

@Composable
private fun ContextMenuRow(
    item: AmContextItem,
    onClick: () -> Unit,
) {
    val colors = NacreTheme.colors
    val haptics = rememberAmHaptics()
    val ink = when {
        !item.enabled -> colors.label3
        item.destructive -> colors.destructiveText
        else -> colors.label
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .amPressable(
                onClick = {
                    haptics(NacreHaptics.Kind.Press)
                    onClick()
                },
                enabled = item.enabled,
                role = Role.Button,
            )
            .padding(horizontal = NacreSpace.l, vertical = NacreSpace.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(NacreSpace.m),
    ) {
        if (item.icon != null) {
            Icon(
                imageVector = item.icon,
                contentDescription = null,
                tint = if (item.destructive) colors.destructiveText else colors.label2,
                modifier = Modifier.size(20.dp),
            )
        }
        Text(
            text = item.label,
            style = NacreTheme.type.body,
            color = ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (item.trailingText != null) {
            Text(
                text = item.trailingText,
                style = NacreTheme.type.subhead,
                color = colors.label2,
                maxLines = 1,
            )
        }
        if (item.checked == true) {
            Icon(
                imageVector = GenIcons.Rounded.Check,
                contentDescription = null,
                tint = colors.accentText,
                modifier = Modifier.size(18.dp),
            )
        } else if (item.checked == false) {
            Spacer(Modifier.size(18.dp))
        }
    }
}
