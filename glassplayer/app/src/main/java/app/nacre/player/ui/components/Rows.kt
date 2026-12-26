package app.nacre.player.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nacre.player.R
import app.nacre.player.ui.design.NacreHaptics
import app.nacre.player.ui.design.NacreShape
import app.nacre.player.ui.design.NacreSpace
import app.nacre.player.ui.design.NacreTheme
import app.nacre.player.ui.design.capsuleShape
import app.nacre.player.ui.design.tabular
import app.nacre.player.ui.icons.GenIcons

/**
 * The explicit-content badge: an 11 sp "E" in a 14 dp rounded square. Place
 * it next to a title (song rows, album metadata).
 */
@Composable
fun AmExplicitBadge(modifier: Modifier = Modifier) {
    val colors = NacreTheme.colors
    Box(
        modifier = modifier
            .size(14.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(colors.label3),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "E",
            style = NacreTheme.type.caption2Emphasized.copy(fontSize = 10.sp, lineHeight = 12.sp, letterSpacing = 0.sp),
            color = colors.label2,
            maxLines = 1,
        )
    }
}

/**
 * A song row (spec section 5): 64 dp tall (52 dp when [singleLine]), 48 dp
 * artwork in a 6 dp corner or an [index] number on album pages, a 17 sp title
 * over a 15 sp artist line (tappable when [onArtistClick] is set) with an
 * optional album after a dot, then a liked heart, the duration and a ••• 44 dp
 * target.
 *
 * The current track shows accent text and a small [AmBars] badge over the
 * artwork (or in place of the index). Pressing fills the row with `fill`;
 * long-press opens the context menu through [onLongClick]. [trailing]
 * replaces the heart, duration and ••• when the caller needs its own controls.
 */
@Composable
fun AmSongRow(
    title: String,
    artist: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    album: String? = null,
    artwork: ImageBitmap? = null,
    placeholderColor: Color = Color.Unspecified,
    index: Int? = null,
    showArtwork: Boolean = true,
    singleLine: Boolean = false,
    isCurrent: Boolean = false,
    isPlaying: Boolean = false,
    isLiked: Boolean = false,
    isExplicit: Boolean = false,
    duration: String? = null,
    onArtistClick: (() -> Unit)? = null,
    onMoreClick: (() -> Unit)? = null,
    @StringRes moreDescriptionRes: Int = R.string.am_more_options,
    @StringRes likedDescriptionRes: Int = R.string.am_liked,
    onLongClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = NacreTheme.colors
    val type = NacreTheme.type
    val haptics = rememberAmHaptics()
    val height = if (singleLine) NacreSpace.rowMin else NacreSpace.rowTwoLine
    val moreDescription = stringResource(moreDescriptionRes)
    val likedDescription = stringResource(likedDescriptionRes)
    val longPress: (() -> Unit)? = onLongClick?.let { action ->
        {
            haptics(NacreHaptics.Kind.Menu)
            action()
        }
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .amPressable(
                onClick = onClick,
                role = Role.Button,
                onLongClick = longPress,
                onClickLabel = null,
            )
            .padding(end = NacreSpace.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Leading slot: index or artwork (or a lone playing badge).
        when {
            index != null -> {
                Spacer(Modifier.width(NacreSpace.l))
                Box(modifier = Modifier.width(20.dp), contentAlignment = Alignment.Center) {
                    if (isCurrent) {
                        AmBars(animating = isPlaying, tint = colors.accentText, height = 14.dp)
                    } else {
                        Text(
                            text = index.toString(),
                            style = type.body.tabular(),
                            color = colors.label2,
                            maxLines = 1,
                        )
                    }
                }
                Spacer(Modifier.width(NacreSpace.m))
            }

            showArtwork -> {
                Spacer(Modifier.width(NacreSpace.l))
                Box(modifier = Modifier.size(NacreSpace.artRow)) {
                    AmArtwork(
                        bitmap = artwork,
                        modifier = Modifier.fillMaxSize(),
                        cornerRadius = NacreShape.artRow,
                        placeholderColor = placeholderColor,
                        showPlaceholderGlyph = false,
                    )
                    if (isCurrent) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(2.dp)
                                .size(18.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(colors.bg.copy(alpha = 0.86f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            AmBars(animating = isPlaying, tint = colors.accentText, height = 8.dp, barWidth = 1.5.dp)
                        }
                    }
                }
                Spacer(Modifier.width(NacreSpace.m))
            }

            isCurrent -> {
                Spacer(Modifier.width(NacreSpace.l))
                Box(modifier = Modifier.width(20.dp), contentAlignment = Alignment.Center) {
                    AmBars(animating = isPlaying, tint = colors.accentText, height = 14.dp)
                }
                Spacer(Modifier.width(NacreSpace.m))
            }

            else -> Spacer(Modifier.width(NacreSpace.l))
        }

        // Title and second line.
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = title,
                    style = if (isCurrent) type.bodyEmphasized else type.body,
                    color = if (isCurrent) colors.accentText else colors.label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (isExplicit) AmExplicitBadge()
            }
            if (!singleLine) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onArtistClick != null) {
                        Text(
                            text = artist,
                            style = type.subhead,
                            color = colors.accentText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .clip(capsuleShape())
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    role = Role.Button,
                                    onClick = onArtistClick,
                                )
                                .padding(vertical = 4.dp),
                        )
                        if (album != null) {
                            Text(
                                text = " · $album",
                                style = type.subhead,
                                color = colors.label2,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    } else {
                        Text(
                            text = artist,
                            style = type.subhead,
                            color = colors.label2,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (album != null) {
                            Text(
                                text = " · $album",
                                style = type.subhead,
                                color = colors.label2,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }

        // Trailing controls.
        if (trailing != null) {
            trailing()
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = NacreSpace.xs),
            ) {
                if (isLiked) {
                    Icon(
                        imageVector = GenIcons.Rounded.Favorite,
                        contentDescription = likedDescription,
                        tint = colors.accent,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(NacreSpace.xs))
                }
                if (duration != null) {
                    Text(
                        text = duration,
                        style = type.footnote.tabular(),
                        color = colors.label2,
                        maxLines = 1,
                    )
                }
                if (onMoreClick != null) {
                    AmIconButton(
                        icon = GenIcons.Rounded.MoreVert,
                        contentDescription = moreDescription,
                        onClick = onMoreClick,
                        size = 44.dp,
                        iconSize = 20.dp,
                        tint = colors.label2,
                    )
                }
            }
        }
    }
}

/**
 * A generic list row (spec section 5): at least 52 dp tall, 17 sp label at the
 * leading edge, optional 28 dp icon (a glyph, a soft accent tile with
 * [iconTint], or a solid [iconTileColor] tile), optional trailing [value],
 * optional chevron and optional [trailing] content such as a switch. When
 * [onClick] is set the whole row presses with the shared fill.
 */
@Composable
fun AmListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconTint: Color? = null,
    iconTileColor: Color? = null,
    value: String? = null,
    showChevron: Boolean = false,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = NacreTheme.colors
    val type = NacreTheme.type
    val base = modifier.fillMaxWidth()
    val pressable = if (onClick != null) {
        base.amPressable(onClick = onClick, enabled = enabled, role = Role.Button)
    } else {
        base
    }
    Row(
        modifier = pressable
            .heightIn(min = NacreSpace.rowMin)
            .padding(horizontal = NacreSpace.l, vertical = NacreSpace.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(NacreSpace.m),
    ) {
        if (icon != null) {
            val glyphTint = when {
                iconTileColor != null -> Color.White
                iconTint != null -> iconTint
                else -> colors.label2
            }
            val tileColor = when {
                iconTileColor != null -> iconTileColor
                iconTint != null -> iconTint.copy(alpha = 0.16f)
                else -> Color.Transparent
            }
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(tileColor),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = glyphTint,
                    modifier = Modifier.size(if (iconTileColor != null) 16.dp else 18.dp),
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = type.body,
                color = if (enabled) colors.label else colors.label3,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = type.footnote,
                    color = colors.label2,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (value != null) {
            Text(
                text = value,
                style = type.body,
                color = colors.label2,
                maxLines = 1,
            )
        }
        if (trailing != null) trailing()
        if (showChevron && trailing == null) {
            Icon(
                imageVector = GenIcons.AutoMirrored.Rounded.ChevronRight,
                contentDescription = null,
                tint = colors.label3,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

/**
 * An inset-grouped card (spec section 5): 26 dp rounded corners, `surface`
 * fill, rows inside with [AmGroupDivider] hairlines, an optional 13 sp
 * secondary [header] above and [footer] caption below. Apply the page margin
 * outside. Compose the rows as [AmListRow]s (or any custom rows).
 */
@Composable
fun AmGroupCard(
    modifier: Modifier = Modifier,
    header: String? = null,
    footer: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = NacreTheme.colors
    Column(modifier = modifier.fillMaxWidth()) {
        if (header != null) AmGroupLabel(header)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(NacreShape.card))
                .background(colors.surface),
            content = content,
        )
        if (footer != null) {
            Text(
                text = footer,
                style = NacreTheme.type.footnote,
                color = colors.label2,
                modifier = Modifier.padding(horizontal = NacreSpace.l, vertical = NacreSpace.s),
            )
        }
    }
}

/**
 * A token-styled switch: accent track with white thumb when on, `fill` track
 * with a secondary thumb when off. Toggling gives a Selection haptic.
 */
@Composable
fun AmSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    description: String? = null,
) {
    val colors = NacreTheme.colors
    val haptics = rememberAmHaptics()
    Switch(
        checked = checked,
        onCheckedChange = { value ->
            haptics(NacreHaptics.Kind.Selection)
            onCheckedChange(value)
        },
        modifier = modifier.semantics { if (description != null) contentDescription = description },
        enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedThumbColor = Color.White,
            checkedTrackColor = colors.accent,
            checkedBorderColor = Color.Transparent,
            checkedIconColor = Color.Transparent,
            uncheckedThumbColor = colors.label2,
            uncheckedTrackColor = colors.fill,
            uncheckedBorderColor = colors.label4,
            uncheckedIconColor = Color.Transparent,
            disabledCheckedThumbColor = Color.White.copy(alpha = 0.6f),
            disabledCheckedTrackColor = colors.accent.copy(alpha = 0.40f),
            disabledCheckedBorderColor = Color.Transparent,
            disabledUncheckedThumbColor = colors.label3,
            disabledUncheckedTrackColor = colors.fill,
            disabledUncheckedBorderColor = colors.label4,
        ),
    )
}

/**
 * A drag handle for reorderable rows (queue, playlist edit): a 44 dp target
 * with a 20 dp three-line glyph in the tertiary label colour. The drag
 * gesture itself is wired by the list that owns the row.
 */
@Composable
fun AmMoveHandle(
    modifier: Modifier = Modifier,
    @StringRes descriptionRes: Int = R.string.am_reorder,
) {
    Box(
        modifier = modifier.size(NacreSpace.buttonCompact),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = GenIcons.Rounded.Menu,
            contentDescription = stringResource(descriptionRes),
            tint = NacreTheme.colors.label3,
            modifier = Modifier.size(20.dp),
        )
    }
}
