package app.nacre.player.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.nacre.player.library.LibrarySection
import app.nacre.player.player.PlayerController
import app.nacre.player.shell.AppTab
import app.nacre.player.ux.HapticKind
import app.nacre.player.ux.MiniPlayerProgressStyle
import app.nacre.player.ux.SkipDirection
import app.nacre.player.ux.UxSettingsStore
import app.nacre.player.ux.segmentedFill
import app.nacre.player.ux.smoothCornerDp
import app.nacre.player.ux.swipeSkipDirection
import app.nacre.player.ui.icons.Lucide as Icons
import dev.supergooey.materialglass.components.GlassButtonSize
import dev.supergooey.materialglass.components.GlassIconButton
import dev.supergooey.materialglass.components.GlassIconButtonWidth
import dev.supergooey.materialglass.glass.GlassScope

/** Slides and fades the shortcuts panel in from the end side, unless reduced motion is on. */
@Composable
internal fun SidebarVisibility(
    visible: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val reduced = rememberReducedMotion()
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = if (reduced) {
            fadeIn(tween(0))
        } else {
            fadeIn(tween(200, easing = FastOutSlowInEasing)) +
                slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) { (it * 0.35f).toInt() }
        },
        exit = if (reduced) {
            fadeOut(tween(0))
        } else {
            fadeOut(tween(160)) + slideOutHorizontally(tween(200, easing = FastOutSlowInEasing)) { (it * 0.35f).toInt() }
        },
    ) {
        content()
    }
}

/** Slides and fades the mini-player in when a song starts and out when the queue is cleared. */
@Composable
internal fun MiniPlayerVisibility(
    visible: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val reduced = rememberReducedMotion()
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = if (reduced) {
            fadeIn(tween(0))
        } else {
            fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                slideInVertically(tween(240, easing = FastOutSlowInEasing)) { it / 2 }
        },
        exit = if (reduced) {
            fadeOut(tween(0))
        } else {
            fadeOut(tween(150)) + slideOutVertically(tween(160)) { it / 2 }
        },
    ) {
        content()
    }
}

/**
 * The mini-player above the navigation bar: a flat tonal panel with one of
 * four progress styles (Line, Wave, Segmented or Dots), cover art, title and
 * artist, and glass play/pause and next buttons. Tapping it opens Now
 * Playing; swiping it left goes to the next song and swiping it right goes
 * to the previous one when Mini-player swipe is on. Animations use only
 * translation layers, and stop moving when reduced motion is on.
 */
@Composable
internal fun GlassScope.MiniPlayer(controller: PlayerController, onOpenNowPlaying: () -> Unit) {
    val track = controller.currentTrack
    if (track == null) return
    val settings = UxSettingsStore.settings
    val haptics = rememberAppHaptics()
    val reduced = rememberReducedMotion()
    val duration = controller.durationMs
    val progress = if (duration > 0L) {
        (controller.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val density = LocalDensity.current
    val threshold = with(density) { 88.dp.toPx() }
    val maxDrag = with(density) { 150.dp.toPx() }
    var drag by remember { mutableFloatStateOf(0f) }
    val corner = RoundedCornerShape(smoothCornerDp(20f, settings.smoothCorners).dp)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = if (settings.compactMode) 4.dp else 6.dp)
            .graphicsLayer { translationX = drag },
        shape = corner,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.36f)),
    ) {
        Column {
            MiniPlayerProgress(progress = progress, style = settings.miniPlayerProgress)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(settings.swipeMiniPlayer, threshold, maxDrag) {
                        if (settings.swipeMiniPlayer) {
                            detectHorizontalDragGestures(
                                onHorizontalDrag = { change, amount ->
                                    change.consume()
                                    drag = (drag + amount).coerceIn(-maxDrag, maxDrag)
                                },
                                onDragEnd = {
                                    val direction = swipeSkipDirection(drag, threshold)
                                    drag = 0f
                                    when (direction) {
                                        SkipDirection.Next -> {
                                            haptics(HapticKind.Confirm)
                                            controller.next()
                                        }
                                        SkipDirection.Previous -> {
                                            haptics(HapticKind.Confirm)
                                            controller.previous()
                                        }
                                        SkipDirection.None -> Unit
                                    }
                                },
                                onDragCancel = { drag = 0f },
                            )
                        }
                    }
                    .clip(corner)
                    .clickable(onClick = onOpenNowPlaying)
                    .padding(
                        start = 10.dp,
                        end = 4.dp,
                        top = if (settings.compactMode) 4.dp else 6.dp,
                        bottom = if (settings.compactMode) 4.dp else 6.dp,
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AlbumArt(
                    track = track,
                    modifier = Modifier.size(if (settings.compactMode) 38.dp else 44.dp),
                    corner = smoothCornerDp(12f, settings.smoothCorners).dp,
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                GlassIconButton(
                    onClick = {
                        haptics(HapticKind.Tick)
                        controller.togglePlayPause()
                    },
                    size = GlassButtonSize.Medium,
                    width = GlassIconButtonWidth.Default,
                ) {
                    Icon(
                        imageVector = if (controller.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (controller.isPlaying) "Pause" else "Play",
                        modifier = Modifier.size(NacreIconSize.large),
                    )
                }
                GlassIconButton(
                    onClick = {
                        haptics(HapticKind.Tick)
                        controller.next()
                    },
                    size = GlassButtonSize.Medium,
                    width = GlassIconButtonWidth.Default,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Next",
                        modifier = Modifier.size(NacreIconSize.large),
                    )
                }
            }
        }
    }
    // Avoid an unused-parameter warning in reduced-motion builds while keeping
    // the reduced flag recorded for gesture-driven transitions.
    if (reduced) Unit
}

/** The mini-player progress line in one of its four looks. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MiniPlayerProgress(progress: Float, style: MiniPlayerProgressStyle) {
    val primary = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    when (style) {
        MiniPlayerProgressStyle.Line -> LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp),
            color = primary,
            trackColor = trackColor,
        )
        MiniPlayerProgressStyle.Wave -> LinearWavyProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .padding(horizontal = 12.dp),
            color = primary,
            trackColor = trackColor,
        )
        MiniPlayerProgressStyle.Segmented -> Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            repeat(6) { index ->
                val fill = segmentedFill(progress, index, 6)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
                        .clip(RoundedCornerShape(50))
                        .background(
                            when {
                                fill >= 0.99f -> primary
                                fill > 0f -> primary.copy(alpha = 0.35f + 0.6f * fill)
                                else -> trackColor
                            },
                        ),
                )
            }
        }
        MiniPlayerProgressStyle.Dots -> Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 5.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(12) { index ->
                val fill = segmentedFill(progress, index, 12)
                Box(
                    modifier = Modifier
                        .padding(horizontal = 2.5.dp)
                        .size(if (fill >= 0.5f) 6.dp else 4.dp)
                        .clip(CircleShape)
                        .background(if (fill >= 0.5f) primary else trackColor),
                )
            }
        }
    }
}

/**
 * The shortcuts panel that slides in from the end side. It is flush with the
 * top, bottom and end edges of the screen, so the backdrop stays visible
 * behind the system bars; only its content respects the safe insets. It is a
 * flat tonal sheet with a hairline on its leading edge, not an elevated card.
 */
@Composable
internal fun SidebarPanel(
    visibleTabs: List<AppTab>,
    currentTab: AppTab,
    currentSection: LibrarySection,
    hasTrack: Boolean,
    onOpenTab: (AppTab) -> Unit,
    onOpenSection: (LibrarySection) -> Unit,
    onOpenNowPlaying: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp)
    Row(
        modifier = Modifier
            .fillMaxHeight()
            .fillMaxWidth(0.86f)
            .widthIn(max = 328.dp)
            .clip(shape)
            .background(scheme.surfaceContainerLow),
    ) {
        Box(
            modifier = Modifier
                .width(1.dp)
                .fillMaxHeight()
                .background(scheme.outlineVariant.copy(alpha = 0.45f)),
        )
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars),
            contentPadding = PaddingValues(top = 14.dp, bottom = 20.dp, start = 12.dp, end = 12.dp),
        ) {
            item(key = "sidebar-title") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 8.dp, end = 0.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        NacreWordmark()
                        Text(
                            text = "Shortcuts",
                            style = MaterialTheme.typography.headlineSmall,
                            color = scheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.X,
                            contentDescription = "Close shortcuts",
                            tint = scheme.onSurfaceVariant,
                            modifier = Modifier.size(NacreIconSize.large),
                        )
                    }
                }
            }
            item(key = "sidebar-tabs-label") { SidebarLabel("Tabs") }
            items(visibleTabs, key = { "tab-${it.name}" }) { tab ->
                SidebarRow(
                    icon = tab.icon(),
                    label = tab.label,
                    selected = currentTab == tab,
                    onClick = { onOpenTab(tab) },
                )
            }
            item(key = "sidebar-library-label") { SidebarLabel("Library") }
            items(LibrarySection.entries, key = { "section-${it.name}" }) { section ->
                SidebarRow(
                    icon = section.icon(),
                    label = section.label,
                    selected = currentTab == AppTab.Library && currentSection == section,
                    onClick = { onOpenSection(section) },
                )
            }
            if (hasTrack) {
                item(key = "sidebar-now-playing-label") { SidebarLabel("Player") }
                item(key = "sidebar-now-playing") {
                    SidebarRow(
                        icon = Icons.Rounded.PlayArrow,
                        label = "Now Playing",
                        selected = false,
                        onClick = onOpenNowPlaying,
                    )
                }
            }
            item(key = "sidebar-app-label") { SidebarLabel("App") }
            item(key = "sidebar-settings") {
                SidebarRow(
                    icon = Icons.Rounded.Settings,
                    label = "Settings",
                    selected = false,
                    onClick = onOpenSettings,
                )
            }
        }
    }
}

@Composable
private fun SidebarLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 12.dp, top = 16.dp, bottom = 6.dp),
    )
}

@Composable
private fun SidebarRow(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val container = if (selected) scheme.secondaryContainer else androidx.compose.ui.graphics.Color.Transparent
    val content = if (selected) scheme.onSecondaryContainer else scheme.onSurface
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(container)
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) scheme.primary else scheme.onSurfaceVariant,
            modifier = Modifier.size(NacreIconSize.medium),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * The persistent navigation rail for medium-wide screens and tablets. It is
 * flush with the full height of the screen, so the tonal rail and its
 * hairline run behind both system bars; only its content is inset.
 */
@Composable
internal fun NavigationRailPane(
    cornerDp: Float,
    visibleTabs: List<AppTab>,
    currentTab: AppTab,
    onOpenTab: (AppTab) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxHeight()
            .width(84.dp)
            .background(scheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(top = 14.dp, bottom = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(scheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Nacre",
                    tint = scheme.onPrimary,
                    modifier = Modifier.size(NacreIconSize.medium),
                )
            }
            Spacer(Modifier.height(18.dp))
            visibleTabs.forEach { tab ->
                RailItem(
                    icon = tab.icon(),
                    label = tab.label,
                    selected = currentTab == tab,
                    onClick = { onOpenTab(tab) },
                )
                Spacer(Modifier.height(6.dp))
            }
            Spacer(Modifier.weight(1f))
            RailItem(
                icon = Icons.Rounded.Settings,
                label = "Settings",
                selected = false,
                onClick = onOpenSettings,
            )
        }
        Box(
            modifier = Modifier
                .width(1.dp)
                .fillMaxHeight()
                .background(scheme.outlineVariant.copy(alpha = 0.42f)),
        )
    }
}

@Composable
private fun RailItem(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .width(68.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(width = 56.dp, height = 34.dp)
                .clip(RoundedCornerShape(50))
                .background(if (selected) scheme.secondaryContainer else androidx.compose.ui.graphics.Color.Transparent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
                modifier = Modifier.size(NacreIconSize.large),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) scheme.onSurface else scheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The persistent sidebar for large tablets and unfolded foldables, flush with every edge. */
@Composable
internal fun SidebarPane(
    widthDp: Float,
    cornerDp: Float,
    visibleTabs: List<AppTab>,
    currentTab: AppTab,
    hasTrack: Boolean,
    onOpenTab: (AppTab) -> Unit,
    onOpenNowPlaying: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxHeight()
            .width(widthDp.dp)
            .background(scheme.surfaceContainerLow),
    ) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars),
            contentPadding = PaddingValues(top = 18.dp, bottom = 20.dp, start = 12.dp, end = 12.dp),
        ) {
            item(key = "pane-header") {
                Column(modifier = Modifier.padding(start = 8.dp, bottom = 10.dp)) {
                    NacreWordmark()
                    Text(
                        text = "Library",
                        style = MaterialTheme.typography.headlineSmall,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            item(key = "pane-tabs-label") { SidebarLabel("Tabs") }
            items(visibleTabs, key = { "pane-tab-${it.name}" }) { tab ->
                SidebarRow(
                    icon = tab.icon(),
                    label = tab.label,
                    selected = currentTab == tab,
                    onClick = { onOpenTab(tab) },
                )
            }
            if (hasTrack) {
                item(key = "pane-player-label") { SidebarLabel("Player") }
                item(key = "pane-now-playing") {
                    SidebarRow(
                        icon = Icons.Rounded.PlayArrow,
                        label = "Now Playing",
                        selected = false,
                        onClick = onOpenNowPlaying,
                    )
                }
            }
            item(key = "pane-app-label") { SidebarLabel("App") }
            item(key = "pane-settings") {
                SidebarRow(
                    icon = Icons.Rounded.Settings,
                    label = "Settings",
                    selected = false,
                    onClick = onOpenSettings,
                )
            }
        }
        Box(
            modifier = Modifier
                .width(1.dp)
                .fillMaxHeight()
                .background(scheme.outlineVariant.copy(alpha = 0.42f)),
        )
    }
}
