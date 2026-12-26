package app.nacre.player.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.nacre.player.ui.design.NacreHaptics
import app.nacre.player.ui.design.NacreMotion
import app.nacre.player.ui.design.NacreShape
import app.nacre.player.ui.design.NacreSpace
import app.nacre.player.ui.design.NacreTheme

/**
 * An artwork tile (spec section 5): a square cover in an 8 dp corner (a 12 dp
 * hero corner is for detail pages), a 15 sp semibold title up to two lines
 * and a 13 sp secondary subtitle on one line. [round] makes a centred avatar
 * column (56–96 dp) for artists. The cover scales to 0.97 under the finger;
 * the current track shows an accent [AmBars] badge at the cover's top-right
 * corner (or the caller's [badge]).
 *
 * Pass [size] for carousel tiles and round avatars; leave it null in a grid
 * cell so the tile fills the column width.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AmArtworkTile(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    artwork: ImageBitmap? = null,
    placeholderColor: Color = Color.Unspecified,
    round: Boolean = false,
    size: Dp? = null,
    isCurrent: Boolean = false,
    isPlaying: Boolean = false,
    maxTitleLines: Int = 2,
    badge: (@Composable BoxScope.() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
) {
    val colors = NacreTheme.colors
    val type = NacreTheme.type
    val reduced = NacreTheme.reducedMotion
    val haptics = rememberAmHaptics()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reduced) 0.97f else 1f,
        animationSpec = NacreMotion.snappy(reduced),
        label = "amTilePress",
    )
    val longPress: (() -> Unit)? = onLongClick?.let { action ->
        {
            haptics(NacreHaptics.Kind.Menu)
            action()
        }
    }
    val clickable = if (onClick != null || longPress != null) {
        Modifier.combinedClickable(
            interactionSource = interaction,
            indication = null,
            role = Role.Button,
            onClickLabel = onClickLabel,
            onLongClickLabel = null,
            onLongClick = longPress,
            onClick = {
                if (onClick != null) {
                    haptics(NacreHaptics.Kind.Press)
                    onClick()
                }
            },
        )
    } else {
        Modifier
    }
    val textAlign = if (round) TextAlign.Center else TextAlign.Start
    val alignment = if (round) Alignment.CenterHorizontally else Alignment.Start
    val corner = if (round) 999.dp else NacreShape.artTile

    Column(
        modifier = modifier
            .then(if (size != null) Modifier.width(size) else Modifier.fillMaxWidth())
            .then(clickable),
        horizontalAlignment = alignment,
    ) {
        Box(
            modifier = Modifier
                .then(if (size != null) Modifier.size(size) else Modifier.fillMaxWidth().aspectRatio(1f))
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                },
        ) {
            AmArtwork(
                bitmap = artwork,
                modifier = Modifier.fillMaxSize(),
                cornerRadius = corner,
                placeholderColor = placeholderColor,
                shadow = colors.dark,
            )
            if (badge != null) {
                Box(modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)) { badge() }
            } else if (isCurrent) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(colors.surface.copy(alpha = 0.92f)),
                    contentAlignment = Alignment.Center,
                ) {
                    AmBars(animating = isPlaying, tint = colors.accent, height = 10.dp, barWidth = 2.dp)
                }
            }
        }
        Spacer(Modifier.height(if (round) NacreSpace.xs else NacreSpace.s))
        Text(
            text = title,
            style = type.subheadEmphasized,
            color = if (isCurrent) colors.accentText else colors.label,
            textAlign = textAlign,
            maxLines = maxTitleLines,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth(),
        )
        if (subtitle != null) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = type.footnote,
                color = colors.label2,
                textAlign = textAlign,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/**
 * A horizontal carousel of tiles (spec section 5): 16 dp start padding, 12 dp
 * between tiles and 8 dp end padding so the next tile peeks at the trailing
 * edge. Tiles scroll freely; place the caller's `AmArtworkTile(size = 152.dp)`
 * or 132 dp compact tiles inside.
 */
@Composable
fun AmCarousel(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(start = NacreSpace.screenH, end = NacreSpace.s),
    gap: Dp = NacreSpace.m,
    content: LazyListScope.() -> Unit,
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(gap),
        content = content,
    )
}

/**
 * The library grid (spec section 5): two columns on phones, three on windows
 * 600 dp wide or wider, 16 dp column gap and 20 dp row gap, 16 dp side
 * padding. Size the grid with [modifier] (usually `Modifier.fillMaxSize()`).
 */
@Composable
fun AmGrid(
    modifier: Modifier = Modifier,
    columns: Int? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = NacreSpace.screenH, vertical = NacreSpace.l),
    horizontalGap: Dp = NacreSpace.gridGapH,
    verticalGap: Dp = NacreSpace.gridGapV,
    content: LazyGridScope.() -> Unit,
) {
    BoxWithConstraints(modifier = modifier) {
        val count = columns ?: if (maxWidth >= 600.dp) 3 else 2
        LazyVerticalGrid(
            columns = GridCells.Fixed(count),
            modifier = Modifier.fillMaxSize(),
            contentPadding = contentPadding,
            horizontalArrangement = Arrangement.spacedBy(horizontalGap),
            verticalArrangement = Arrangement.spacedBy(verticalGap),
            content = content,
        )
    }
}
