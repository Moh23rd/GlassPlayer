package app.nacre.player.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.nacre.player.R
import app.nacre.player.data.Track
import app.nacre.player.ui.components.AmCarousel
import app.nacre.player.ui.components.AmIconButton
import app.nacre.player.ui.components.AmSectionHeader
import app.nacre.player.ui.components.amPressable
import app.nacre.player.ui.components.rememberAmHaptics
import app.nacre.player.ui.design.NacreColors
import app.nacre.player.ui.design.NacreHaptics
import app.nacre.player.ui.design.NacreShape
import app.nacre.player.ui.design.NacreSpace
import app.nacre.player.ui.design.NacreTheme
import app.nacre.player.ui.icons.GenIcons

/** One card of the Home "Made for You" section (spec 6.2). */
enum class HomeMixKind {
    /** Smart Mix: tap plays the mix. */
    Smart,

    /** Daily Mix: tap opens the Daily Mix screen. */
    Daily,

    /** Your Mix: tap opens the Your Mix screen. */
    Your,

    /** The 9-up Your Mix Collage: tap opens the Your Mix screen. */
    Collage,
}

/** A Made for You card: its [kind] and the songs behind its cover. */
data class HomeMix(val kind: HomeMixKind, val tracks: List<Track>)

/**
 * "Made for You": a carousel of 168 dp mix tiles when two or more mixes are
 * on, or a single wide card when only one is. [onPlay] is the play button on
 * a cover; [onClick] is a tap on the card itself.
 */
@Composable
fun MadeForYouSection(
    mixes: List<HomeMix>,
    onPlay: (HomeMix) -> Unit,
    onClick: (HomeMix) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (mixes.isEmpty()) return
    Column(modifier = modifier) {
        AmSectionHeader(
            title = stringResource(R.string.am_home_made_for_you),
            modifier = Modifier.padding(horizontal = NacreSpace.screenH),
        )
        Spacer(Modifier.height(NacreSpace.headerGap))
        if (mixes.size == 1) {
            val only = mixes.first()
            MixWideCard(
                mix = only,
                onPlay = if (only.kind == HomeMixKind.Collage) null else { { onPlay(only) } },
                onClick = { onClick(only) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = NacreSpace.screenH),
            )
        } else {
            AmCarousel {
                items(mixes, key = { it.kind }) { mix ->
                    MixTile(
                        mix = mix,
                        onPlay = if (mix.kind == HomeMixKind.Collage) null else { { onPlay(mix) } },
                        onClick = { onClick(mix) },
                        modifier = Modifier.width(168.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun mixTitle(kind: HomeMixKind): String = stringResource(
    when (kind) {
        HomeMixKind.Smart -> R.string.am_home_smart_mix
        HomeMixKind.Daily -> R.string.am_home_daily_mix
        HomeMixKind.Your -> R.string.am_home_your_mix
        HomeMixKind.Collage -> R.string.am_home_collage
    },
)

@Composable
private fun mixDescription(kind: HomeMixKind): String = stringResource(
    when (kind) {
        HomeMixKind.Smart -> R.string.am_home_smart_mix_desc
        HomeMixKind.Daily -> R.string.am_home_daily_mix_desc
        HomeMixKind.Your -> R.string.am_home_your_mix_desc
        HomeMixKind.Collage -> R.string.am_home_collage_desc
    },
)

/** One mix tile: 26 dp cover with the 2 × 2 collage (or 3 × 3 for the collage tile) and a play button. */
@Composable
private fun MixTile(
    mix: HomeMix,
    onPlay: (() -> Unit)?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NacreTheme.colors
    val type = NacreTheme.type
    val haptics = rememberAmHaptics()
    val stage = NacreColors.dark().bg
    val ink = NacreColors.dark().onStage
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(NacreSpace.m))
            .amPressable(
                onClick = {
                    haptics(NacreHaptics.Kind.Press)
                    onClick()
                },
                scaleOnPress = true,
                pressedScale = 0.97f,
            )
            .padding(bottom = NacreSpace.xs),
    ) {
        Box(modifier = Modifier.fillMaxWidth().aspectRatio(1f)) {
            TrackCollage(
                tracks = mix.tracks,
                cells = if (mix.kind == HomeMixKind.Collage) 9 else 4,
                corner = NacreShape.card,
                modifier = Modifier.matchParentSize(),
            )
            if (onPlay != null) {
                AmIconButton(
                    icon = GenIcons.Rounded.PlayArrow,
                    contentDescription = stringResource(R.string.am_home_play_mix),
                    onClick = onPlay,
                    tint = stage,
                    size = 40.dp,
                    iconSize = 22.dp,
                    background = ink,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(NacreSpace.s),
                )
            }
        }
        Spacer(Modifier.height(NacreSpace.s))
        Text(
            text = mixTitle(mix.kind),
            style = type.subheadEmphasized,
            color = colors.label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = mixDescription(mix.kind),
            style = type.footnote,
            color = colors.label2,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The single-mix layout: a wide card with the cover on the leading side and the play button trailing. */
@Composable
private fun MixWideCard(
    mix: HomeMix,
    onPlay: (() -> Unit)?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NacreTheme.colors
    val type = NacreTheme.type
    val haptics = rememberAmHaptics()
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(NacreShape.card))
            .background(colors.bgGrouped)
            .amPressable(
                onClick = {
                    haptics(NacreHaptics.Kind.Press)
                    onClick()
                },
                scaleOnPress = true,
                pressedScale = 0.98f,
            )
            .padding(NacreSpace.m),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(NacreSpace.m),
    ) {
        TrackCollage(
            tracks = mix.tracks,
            cells = if (mix.kind == HomeMixKind.Collage) 9 else 4,
            modifier = Modifier.size(96.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = mixTitle(mix.kind),
                style = type.headline,
                color = colors.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = mixDescription(mix.kind),
                style = type.subhead,
                color = colors.label2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (onPlay != null) {
            AmIconButton(
                icon = GenIcons.Rounded.PlayArrow,
                contentDescription = stringResource(R.string.am_home_play_mix),
                onClick = onPlay,
                tint = colors.accentInk,
                size = 44.dp,
                background = colors.accent,
            )
        }
    }
}
