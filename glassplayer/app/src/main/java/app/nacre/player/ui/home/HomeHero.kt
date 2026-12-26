package app.nacre.player.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.nacre.player.R
import app.nacre.player.data.Track
import app.nacre.player.ui.components.AmArtwork
import app.nacre.player.ui.components.AmIconButton
import app.nacre.player.ui.components.amPressable
import app.nacre.player.ui.components.rememberAmHaptics
import app.nacre.player.ui.design.NacreColors
import app.nacre.player.ui.design.NacreHaptics
import app.nacre.player.ui.design.NacreShape
import app.nacre.player.ui.design.NacreSpace
import app.nacre.player.ui.design.NacreTheme
import app.nacre.player.ui.icons.GenIcons
import app.nacre.player.ui.util.rememberTrackArtwork

/**
 * The Home "Listen Now" hero (spec 6.2): a wide 26 dp tile with a 4:3 collage
 * of the covers under a dark gradient, the "pick up where you left off"
 * eyebrow, the last song's title and artist, and a white round Play button.
 * Without listening history it shows the fallback mix (the Your Mix covers)
 * and says to start listening. Tapping the tile or the button calls [onPlay].
 */
@Composable
fun ListenNowHero(
    recent: List<Track>,
    fallbackMix: List<Track>,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val type = NacreTheme.type
    val haptics = rememberAmHaptics()
    val shape = RoundedCornerShape(NacreShape.card)
    // Stage colours: white ink on a dark scrim, the same in both themes.
    val stage = NacreColors.dark().bg
    val ink = NacreColors.dark().onStage
    val hasHistory = recent.isNotEmpty()
    val coverTracks = remember(recent, fallbackMix) {
        if (hasHistory) recent.take(4) else fallbackMix.take(4)
    }
    val last = recent.firstOrNull()
    val eyebrow = stringResource(if (hasHistory) R.string.am_home_pick_up else R.string.am_home_start_listening)
    val title = last?.title ?: stringResource(R.string.am_home_hero_empty_title)
    val subtitle = last?.artist ?: stringResource(R.string.am_home_hero_empty_subtitle)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(4f / 3f)
            .clip(shape)
            .amPressable(
                onClick = {
                    haptics(NacreHaptics.Kind.Press)
                    onPlay()
                },
                scaleOnPress = true,
                pressedScale = 0.985f,
                pressedFill = false,
                pressFill = ink.copy(alpha = 0.10f),
            ),
    ) {
        TrackCollage(
            tracks = coverTracks,
            cells = 4,
            corner = 0.dp,
            modifier = Modifier.matchParentSize(),
        )
        // Dark gradient so the white text passes 4.5:1 on any cover.
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        0f to stage.copy(alpha = 0.12f),
                        0.45f to stage.copy(alpha = 0.45f),
                        1f to stage.copy(alpha = 0.88f),
                    ),
                ),
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 18.dp, end = 76.dp, bottom = NacreSpace.l),
        ) {
            Text(
                text = eyebrow,
                style = type.footnoteEmphasized,
                color = ink.copy(alpha = 0.75f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(NacreSpace.xs))
            Text(
                text = title,
                style = type.title2Emphasized,
                color = ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = type.subhead,
                color = ink.copy(alpha = 0.75f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        AmIconButton(
            icon = GenIcons.Rounded.PlayArrow,
            contentDescription = stringResource(R.string.am_home_play_mix),
            onClick = onPlay,
            tint = stage,
            size = 44.dp,
            iconSize = 24.dp,
            background = ink,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(NacreSpace.m),
        )
    }
}

/**
 * A square collage of cover art: 2 × 2 for [cells] = 4 or 3 × 3 for 9, with
 * the missing cells left as placeholders. Used for the Listen Now hero and
 * the mix covers; the caller clips and sizes it with [modifier].
 */
@Composable
fun TrackCollage(
    tracks: List<Track>,
    cells: Int,
    modifier: Modifier = Modifier,
    corner: Dp = NacreShape.card,
) {
    val colors = NacreTheme.colors
    val side = if (cells == 9) 3 else 2
    val bitmaps = (0 until side * side).map { index ->
        rememberTrackArtwork(tracks.getOrNull(index), 192)
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(corner))
            .background(colors.fill),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            for (row in 0 until side) {
                Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    for (col in 0 until side) {
                        val index = row * side + col
                        AmArtwork(
                            bitmap = bitmaps[index],
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            cornerRadius = 0.dp,
                            placeholderColor = colors.fill,
                            showPlaceholderGlyph = side == 2,
                        )
                    }
                }
            }
        }
    }
}
