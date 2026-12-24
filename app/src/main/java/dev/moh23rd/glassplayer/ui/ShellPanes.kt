package dev.moh23rd.glassplayer.ui

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.moh23rd.glassplayer.artwork.ArtThemeSession
import dev.moh23rd.glassplayer.artwork.ArtworkFolderScanner
import dev.moh23rd.glassplayer.library.LibraryCache
import dev.moh23rd.glassplayer.library.LibraryEvents
import dev.moh23rd.glassplayer.library.LibrarySection
import dev.moh23rd.glassplayer.library.MediaStoreSource
import dev.moh23rd.glassplayer.lyrics.LyricsFolderScanner
import dev.moh23rd.glassplayer.player.PlayerController
import dev.moh23rd.glassplayer.playlist.PlaylistStore
import dev.moh23rd.glassplayer.settings.AppSettings
import dev.moh23rd.glassplayer.shell.AppTab
import dev.moh23rd.glassplayer.shell.DEFAULT_TABS
import dev.moh23rd.glassplayer.shell.resolveDefaultTab
import dev.moh23rd.glassplayer.shell.sanitizeTabs
import dev.moh23rd.glassplayer.stats.RecapPeriod
import dev.moh23rd.glassplayer.ux.HapticKind
import dev.moh23rd.glassplayer.ux.MiniPlayerProgressStyle
import dev.moh23rd.glassplayer.ux.NavLayout
import dev.moh23rd.glassplayer.ux.SkipDirection
import dev.moh23rd.glassplayer.ux.UxSettingsStore
import dev.moh23rd.glassplayer.ux.isSplitLayout
import dev.moh23rd.glassplayer.ux.resolveNavLayout
import dev.moh23rd.glassplayer.ux.segmentedFill
import dev.moh23rd.glassplayer.ux.sidebarWidthDp
import dev.moh23rd.glassplayer.ux.smoothCornerDp
import dev.moh23rd.glassplayer.ux.swipeSkipDirection
import dev.supergooey.materialglass.components.GlassButtonSize
import dev.supergooey.materialglass.components.GlassHorizontalFloatingToolbar
import dev.supergooey.materialglass.components.GlassIconButton
import dev.supergooey.materialglass.components.GlassIconButtonWidth
import dev.supergooey.materialglass.components.GlassToolbarItem
import dev.supergooey.materialglass.glass.GlassScope
import kotlinx.coroutines.delay

/** Slides and fades the shortcuts sidebar in from the right. */
@Composable
internal fun SidebarVisibility(
    visible: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn() + slideInHorizontally { it },
        exit = fadeOut() + slideOutHorizontally { it },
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
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn(tween(220)) + slideInVertically(tween(220)) { it / 2 },
        exit = fadeOut(tween(150)) + slideOutVertically(tween(150)) { it / 2 },
    ) {
        content()
    }
}

/**
 * The mini-player above the navigation bar: a plain Material pill with one
 * of four progress styles (Line, Wave, Segmented or Dots), the art, the title
 * and artist, and glass play/pause and next buttons. Tapping the pill opens
 * Now Playing; swiping it left goes to the next song and swiping it right
 * goes to the previous one when Mini-player swipe is on.
 */
@Composable
internal fun GlassScope.MiniPlayer(controller: PlayerController, onOpenNowPlaying: () -> Unit) {
    val track = controller.currentTrack
    if (track == null) return
    val settings = UxSettingsStore.settings
    val haptics = rememberAppHaptics()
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
    val corner = RoundedCornerShape(smoothCornerDp(24f, settings.smoothCorners).dp)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = if (settings.compactMode) 4.dp else 6.dp)
            .graphicsLayer {
                translationX = drag
                rotationZ = if (maxDrag > 0f) drag / maxDrag * 1.5f else 0f
            },
        shape = corner,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 3.dp,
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
                        top = if (settings.compactMode) 5.dp else 8.dp,
                        bottom = if (settings.compactMode) 5.dp else 8.dp,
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
                        modifier = Modifier.size(24.dp),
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
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
    }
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
                .height(3.dp),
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

/** The right-hand shortcuts sidebar, a plain Material panel. */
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
    Surface(
        modifier = Modifier
            .fillMaxHeight()
            .width(300.dp),
        shape = RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 6.dp,
        shadowElevation = 12.dp,
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 20.dp, bottom = 20.dp, start = 8.dp, end = 8.dp),
        ) {
            item(key = "sidebar-title") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Shortcuts",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .clickable(onClick = onDismiss),
                    ) {
                        Text(
                            text = "Close",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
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
        modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 4.dp),
    )
}

@Composable
private fun SidebarRow(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    val container = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer
    val content = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 1.dp)
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = container,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(22.dp))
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
    }
}

/** The persistent navigation rail for medium-wide screens and tablets. */
@Composable
internal fun NavigationRailPane(
    cornerDp: Float,
    visibleTabs: List<AppTab>,
    currentTab: AppTab,
    onOpenTab: (AppTab) -> Unit,
    onOpenSettings: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxHeight()
            .width(84.dp),
        shape = RoundedCornerShape(topEnd = cornerDp.dp, bottomEnd = cornerDp.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp,
    ) {
        NavigationRail(
            modifier = Modifier
                .fillMaxHeight()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(vertical = 12.dp),
            containerColor = androidx.compose.ui.graphics.Color.Transparent,
        ) {
            visibleTabs.forEach { tab ->
                NavigationRailItem(
                    selected = currentTab == tab,
                    onClick = { onOpenTab(tab) },
                    icon = { Icon(tab.icon(), contentDescription = null) },
                    label = {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                            maxLines = 1,
                            softWrap = false,
                        )
                    },
                )
            }
            Spacer(Modifier.weight(1f))
            NavigationRailItem(
                selected = false,
                onClick = onOpenSettings,
                icon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                label = {
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                        maxLines = 1,
                        softWrap = false,
                    )
                },
            )
        }
    }
}

/** The persistent sidebar for large tablets and unfolded foldables. */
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
    Surface(
        modifier = Modifier
            .fillMaxHeight()
            .width(widthDp.dp),
        shape = RoundedCornerShape(topEnd = cornerDp.dp, bottomEnd = cornerDp.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 2.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(vertical = 16.dp),
        ) {
            Text(
                text = "Glass Player",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(start = 20.dp, bottom = 8.dp),
            )
            SidebarLabel("Tabs")
            visibleTabs.forEach { tab ->
                SidebarRow(
                    icon = tab.icon(),
                    label = tab.label,
                    selected = currentTab == tab,
                    onClick = { onOpenTab(tab) },
                )
            }
            if (hasTrack) {
                SidebarLabel("Player")
                SidebarRow(
                    icon = Icons.Rounded.PlayArrow,
                    label = "Now Playing",
                    selected = false,
                    onClick = onOpenNowPlaying,
                )
            }
            SidebarLabel("App")
            SidebarRow(
                icon = Icons.Rounded.Settings,
                label = "Settings",
                selected = false,
                onClick = onOpenSettings,
            )
        }
    }
}
