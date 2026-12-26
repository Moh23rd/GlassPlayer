package app.nacre.player.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.nacre.player.ui.design.NacreHaptics
import app.nacre.player.ui.design.NacreSpace
import app.nacre.player.ui.design.NacreTheme
import app.nacre.player.ui.design.capsuleShape

/**
 * A section header: 22 sp bold title at the leading edge and an optional
 * accent "See All"-style action at the trailing edge. Use above a carousel or
 * grid, inside the page margin.
 */
@Composable
fun AmSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val colors = NacreTheme.colors
    val type = NacreTheme.type
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(NacreSpace.s),
    ) {
        Text(
            text = title,
            style = type.title2Emphasized,
            color = colors.label,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (actionLabel != null && onAction != null) {
            val haptics = rememberAmHaptics()
            Text(
                text = actionLabel,
                style = type.subhead,
                color = colors.accentText,
                maxLines = 1,
                modifier = Modifier
                    .clip(capsuleShape())
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = {
                            haptics(NacreHaptics.Kind.Press)
                            onAction()
                        },
                    )
                    .padding(horizontal = NacreSpace.m, vertical = NacreSpace.m),
            )
        }
    }
}

/**
 * A small secondary label above an [AmGroupCard] or between list groups:
 * 13 sp semibold secondary text. Apply the page margin outside.
 */
@Composable
fun AmGroupLabel(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = NacreTheme.type.footnoteEmphasized,
        color = NacreTheme.colors.label2,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.padding(start = NacreSpace.l, end = NacreSpace.l, top = NacreSpace.l, bottom = NacreSpace.s),
    )
}

/** Hairline between rows inside an [AmGroupCard]; inset from the leading edge by [startIndent]. */
@Composable
fun AmGroupDivider(
    modifier: Modifier = Modifier,
    startIndent: Dp = NacreSpace.l,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = startIndent)
            .height(0.5.dp)
            .background(NacreTheme.colors.separator),
    )
}

/** A 0.5 dp hairline in the separator colour. */
@Composable
fun AmHairline(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(0.5.dp)
            .background(NacreTheme.colors.separator),
    )
}
