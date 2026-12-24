package dev.moh23rd.glassplayer.ui

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.moh23rd.glassplayer.data.Track
import dev.moh23rd.glassplayer.ux.AudioFileInfo
import dev.moh23rd.glassplayer.ux.HapticKind
import dev.moh23rd.glassplayer.ux.NavBarCorner
import dev.moh23rd.glassplayer.ux.RowSwipeAction
import dev.moh23rd.glassplayer.ux.UxSettingsStore
import dev.moh23rd.glassplayer.ux.fileInfoRows
import dev.moh23rd.glassplayer.ux.rowSwipeAction
import dev.moh23rd.glassplayer.ux.smoothCornerDp

/** Runs haptic feedback for gestures when the Haptics setting is on. */
@Composable
fun rememberAppHaptics(): (HapticKind) -> Unit {
    val view = LocalView.current
    val enabled = UxSettingsStore.settings.haptics
    return remember(view, enabled) {
        { kind ->
            if (enabled) {
                val constant = when (kind) {
                    HapticKind.Tick -> HapticFeedbackConstants.CLOCK_TICK
                    HapticKind.Confirm -> HapticFeedbackConstants.CONFIRM
                    HapticKind.Gesture -> HapticFeedbackConstants.CONTEXT_CLICK
                }
                view.performHapticFeedback(constant)
            }
        }
    }
}

/**
 * Lets a song row be swiped right to play next and left to add to the queue.
 * The wrapped row stays unchanged when both actions are off.
 */
@Composable
fun SwipeActionRow(
    onPlayNext: (() -> Unit)?,
    onAddToQueue: (() -> Unit)?,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val settings = UxSettingsStore.settings
    val allowNext = onPlayNext != null && settings.swipeRowToPlayNext
    val allowQueue = onAddToQueue != null && settings.swipeRowToQueue
    if (!allowNext && !allowQueue) {
        Box(modifier) { content() }
        return
    }
    val haptics = rememberAppHaptics()
    val corner = RoundedCornerShape(smoothCornerDp(22f, settings.smoothCorners).dp)
    val density = LocalDensity.current
    val threshold = with(density) { 72.dp.toPx() }
    val maxDrag = with(density) { 160.dp.toPx() }
    var offset by remember { mutableFloatStateOf(0f) }
    Box(modifier.clip(corner)) {
        if (offset > 0f && allowNext) {
            Row(
                modifier = Modifier
                    .matchParentSize()
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .padding(start = 20.dp, end = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = "Play next",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
        if (offset < 0f && allowQueue) {
            Row(
                modifier = Modifier
                    .matchParentSize()
                    .background(MaterialTheme.colorScheme.secondaryContainer)
                    .padding(start = 20.dp, end = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            ) {
                Text(
                    text = "Add to queue",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Box(
            modifier = Modifier
                .then(
                    if (offset != 0f) {
                        Modifier.background(MaterialTheme.colorScheme.surfaceContainerLow, corner)
                    } else {
                        Modifier
                    },
                )
                .graphicsLayer { translationX = offset }
                .pointerInput(allowNext, allowQueue, threshold, maxDrag) {
                    detectHorizontalDragGestures(
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            offset = (offset + dragAmount).coerceIn(-maxDrag, maxDrag)
                        },
                        onDragEnd = {
                            val action = rowSwipeAction(offset, threshold, allowQueue, allowNext)
                            offset = 0f
                            when (action) {
                                RowSwipeAction.AddToQueue -> {
                                    haptics(HapticKind.Confirm)
                                    onAddToQueue?.invoke()
                                }
                                RowSwipeAction.PlayNext -> {
                                    haptics(HapticKind.Confirm)
                                    onPlayNext?.invoke()
                                }
                                RowSwipeAction.None -> Unit
                            }
                        },
                        onDragCancel = { offset = 0f },
                    )
                },
        ) {
            content()
        }
    }
}

/**
 * A thin scrollbar drawn at the end side of a list when the Scrollbar setting
 * is on. Place it in the same Box as the LazyColumn, aligned to CenterEnd.
 */
@Composable
fun AppScrollbar(state: LazyListState, modifier: Modifier = Modifier) {
    if (!UxSettingsStore.settings.showScrollbar) return
    val total = state.layoutInfo.totalItemsCount
    val visible = state.layoutInfo.visibleItemsInfo
    if (total <= 0 || visible.isEmpty()) return
    val first = visible.first().index
    val last = visible.last().index
    val shown = (last - first + 1).coerceAtLeast(1)
    val thumbFraction = (shown.toFloat() / total.toFloat()).coerceIn(0.08f, 1f)
    val maxFirst = (total - shown).coerceAtLeast(1)
    val scrollFraction = (first.toFloat() / maxFirst.toFloat()).coerceIn(0f, 1f)
    val color = MaterialTheme.colorScheme.onSurface
    Canvas(modifier.width(4.dp).fillMaxHeight()) {
        val radius = CornerRadius(size.width / 2f, size.width / 2f)
        val thumbHeight = (size.height * thumbFraction).coerceAtLeast(size.width)
        val top = (size.height - thumbHeight) * scrollFraction
        drawRoundRect(
            color = color.copy(alpha = 0.10f),
            cornerRadius = radius,
        )
        drawRoundRect(
            color = color.copy(alpha = 0.45f),
            topLeft = Offset(0f, top),
            size = Size(size.width, thumbHeight),
            cornerRadius = radius,
        )
    }
}

/** Plain Material sheet with the audio file facts: codec, bitrate, sample rate, bit depth, channels and path. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileInfoSheet(track: Track, info: AudioFileInfo?, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "File info",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (info == null) {
                Text(
                    text = "Reading the file…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            fileInfoRows(track, info).forEach { (label, value) ->
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = label.uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = value,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

/** Live preview of the chosen navigation-bar corner radius. */
@Composable
fun NavBarCornerPreview(corner: NavBarCorner, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(64.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f)),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .width(200.dp)
                .height(38.dp)
                .clip(RoundedCornerShape(corner.radiusDp.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                repeat(3) { index ->
                    Box(
                        modifier = Modifier
                            .size(if (index == 0) 10.dp else 7.dp)
                            .clip(CircleShape)
                            .background(
                                if (index == 0) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.45f)
                                },
                            ),
                    )
                }
            }
        }
    }
}
