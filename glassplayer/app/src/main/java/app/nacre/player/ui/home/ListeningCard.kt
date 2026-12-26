package app.nacre.player.ui.home

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.nacre.player.R
import app.nacre.player.library.songCountLabel
import app.nacre.player.stats.ListenEvent
import app.nacre.player.stats.PeriodStats
import app.nacre.player.stats.formatListeningMinutes
import app.nacre.player.stats.playsLabel
import app.nacre.player.ui.components.amPressable
import app.nacre.player.ui.components.rememberAmHaptics
import app.nacre.player.ui.design.NacreHaptics
import app.nacre.player.ui.design.NacreMotion
import app.nacre.player.ui.design.NacreShape
import app.nacre.player.ui.design.NacreSpace
import app.nacre.player.ui.design.NacreTheme
import app.nacre.player.ui.design.capsuleShape
import app.nacre.player.ui.icons.GenIcons
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * The Home listening card (spec 6.2): a 26 dp card with "Listening", this
 * month's total in the large title style, the month line, a small seven-day
 * bar chart in the accent colour and a chevron. Tapping the card opens
 * Listening stats; the "Your Recap" link opens the latest Recap when
 * [hasRecap] is true.
 */
@Composable
fun ListeningCard(
    monthLabel: String,
    stats: PeriodStats,
    events: List<ListenEvent>,
    nowSec: Long,
    hasRecap: Boolean,
    onClick: () -> Unit,
    onOpenRecap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NacreTheme.colors
    val type = NacreTheme.type
    val haptics = rememberAmHaptics()
    val days = remember(events, nowSec) { listeningByDay(events, nowSec) }
    val shape = RoundedCornerShape(NacreShape.card)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.bgGrouped)
            .amPressable(
                onClick = {
                    haptics(NacreHaptics.Kind.Press)
                    onClick()
                },
                scaleOnPress = true,
                pressedScale = 0.98f,
            )
            .padding(start = NacreSpace.l, end = NacreSpace.m, top = NacreSpace.l, bottom = NacreSpace.l),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.am_home_listening),
                    style = type.headline,
                    color = colors.label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(NacreSpace.xs))
                if (stats.isEmpty) {
                    Text(
                        text = stringResource(R.string.am_home_listening_empty),
                        style = type.subhead,
                        color = colors.label2,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    Text(
                        text = formatListeningMinutes(stats.minutes),
                        style = type.title1Emphasized,
                        color = colors.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = stringResource(
                            R.string.am_home_listening_line,
                            monthLabel,
                            playsLabel(stats.plays),
                            songCountLabel(stats.uniqueSongs),
                        ),
                        style = type.subhead,
                        color = colors.label2,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (hasRecap) {
                    Spacer(Modifier.height(NacreSpace.s))
                    Text(
                        text = stringResource(R.string.am_home_recap),
                        style = type.subheadEmphasized,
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
                                    onOpenRecap()
                                },
                            )
                            .padding(horizontal = NacreSpace.s, vertical = NacreSpace.xs),
                    )
                }
            }
            if (days.any { it > 0L }) {
                Spacer(Modifier.width(NacreSpace.m))
                ListeningBars(
                    days = days,
                    modifier = Modifier.size(width = 64.dp, height = 56.dp),
                )
            }
            Spacer(Modifier.width(NacreSpace.xs))
            Icon(
                imageVector = GenIcons.AutoMirrored.Rounded.ChevronRight,
                contentDescription = null,
                tint = colors.label3,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/** The minutes listened on each of the last seven days, oldest first. */
private fun listeningByDay(
    events: List<ListenEvent>,
    nowSec: Long,
    zone: ZoneId = ZoneId.systemDefault(),
): List<Long> {
    val today = Instant.ofEpochSecond(nowSec).atZone(zone).toLocalDate()
    val start = today.minusDays(6)
    val totals = LongArray(7)
    for (event in events) {
        val day = Instant.ofEpochSecond(event.atSec).atZone(zone).toLocalDate()
        val index = ChronoUnit.DAYS.between(start, day).toInt()
        if (index in 0..6) totals[index] += event.listenedMs
    }
    return totals.toList()
}

/**
 * The small seven-bar chart of the listening card: one rounded accent bar per
 * day, scaled to the busiest day; days without listening show a short track
 * tick. The bars grow from the baseline over [NacreMotion.medium]; Reduce
 * Motion shows them at full height.
 */
@Composable
private fun ListeningBars(
    days: List<Long>,
    modifier: Modifier = Modifier,
) {
    val colors = NacreTheme.colors
    val accent = colors.accent
    val empty = colors.label4
    val reduced = NacreTheme.reducedMotion
    val growth = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(days, reduced) {
        if (reduced) {
            growth.snapTo(1f)
        } else {
            growth.snapTo(0f)
            growth.animateTo(1f, NacreMotion.medium(false))
        }
    }
    Canvas(modifier = modifier) {
        val count = days.size.coerceAtLeast(1)
        val max = days.maxOrNull()?.coerceAtLeast(1L) ?: 1L
        val gap = 4.dp.toPx()
        val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(1f)
        val radius = CornerRadius(barWidth / 2f, barWidth / 2f)
        val full = size.height - barWidth
        for (index in 0 until count) {
            val value = days.getOrElse(index) { 0L }
            val x = index * (barWidth + gap)
            if (value <= 0L) {
                drawRoundRect(
                    color = empty,
                    topLeft = Offset(x, size.height - barWidth),
                    size = Size(barWidth, barWidth),
                    cornerRadius = radius,
                )
            } else {
                val height = barWidth + (value.toFloat() / max) * full * growth.value
                drawRoundRect(
                    color = accent,
                    topLeft = Offset(x, size.height - height),
                    size = Size(barWidth, height),
                    cornerRadius = radius,
                )
            }
        }
    }
}
