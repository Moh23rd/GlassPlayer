package dev.moh23rd.glassplayer.ui

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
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
import dev.supergooey.materialglass.components.GlassButtonSize
import dev.supergooey.materialglass.components.GlassIconButton
import dev.supergooey.materialglass.components.GlassIconButtonWidth
import dev.supergooey.materialglass.glass.GlassScope
import kotlinx.coroutines.delay

/** Which full-screen overlay sits above the tabs, if any. */
private enum class Overlay { None, NowPlaying, Lyrics, Settings }

/**
 * The app shell: Home, Search and Library tabs in a bottom navigation bar,
 * a persistent mini-player above the bar, the Now Playing, Lyrics and
 * Settings overlays, and a right-hand shortcuts sidebar.
 *
 * The shell owns the library load (one MediaStore read, kept in
 * [LibraryCache]) and the overlay/tab state. Glass lives on the fixed
 * floating controls only: the sidebar/settings buttons in each tab header,
 * the shortcuts button, the "Play all / Shuffle all" split button, the sort
 * menu and the mini-player's play/next buttons. Tabs, the mini-player pill,
 * the sidebar and lists are plain Material on the calm backdrop.
 *
 * Tab visibility and order come from Settings → Appearance → App shell, and
 * the shortcuts sidebar mirrors the visible tabs plus every Library section.
 * The shell loads the library again when [LibraryEvents] asks for it (after
 * the metadata editor saved tags or the duplicate finder removed files) and
 * scans the chosen `.lrc` folder when the library loads and Lyric files
 * auto-scan is on.
 */
@Composable
fun AppShell(player: PlayerController) {
    val context = LocalContext.current
    val notify = rememberNotifier()

    // Read the live settings state, so changes in Settings apply at once.
    val visibleTabs = sanitizeTabs(AppSettings.visibleTabsState).ifEmpty { DEFAULT_TABS }
    val defaultTab = resolveDefaultTab(AppSettings.defaultTabState, visibleTabs)
    var currentTab by remember { mutableStateOf(defaultTab) }
    var librarySection by remember { mutableStateOf(LibrarySection.Songs) }
    var detail by remember { mutableStateOf<LibraryDetail?>(null) }
    var detailFromTab by remember { mutableStateOf(AppTab.Library) }
    var overlay by remember { mutableStateOf(Overlay.None) }
    var sidebarOpen by remember { mutableStateOf(false) }
    var hasPermission by remember { mutableStateOf(MediaStoreSource.hasPermission(context)) }
    var denied by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var tracks by remember { mutableStateOf(LibraryCache.tracks) }

    // If the current tab was hidden in Settings, fall back to the default tab.
    LaunchedEffect(visibleTabs, defaultTab) {
        if (currentTab !in visibleTabs) {
            currentTab = defaultTab
            detail = null
        }
    }

    val loadLibrary: () -> Unit = {
        hasPermission = MediaStoreSource.hasPermission(context)
        if (hasPermission) {
            loading = true
            try {
                val fresh = MediaStoreSource.load(context)
                LibraryCache.tracks = fresh
                tracks = fresh
            } catch (_: Exception) {
                notify("Could not read your music")
            } finally {
                loading = false
            }
        }
    }

    // Load the library again when a tool changes files (metadata editor, duplicates).
    val reloadToken = LibraryEvents.reloadToken
    LaunchedEffect(reloadToken) {
        if (reloadToken > 0) loadLibrary()
    }

    // Scan the chosen lyrics folder for .lrc files when the library loads.
    val lrcAutoScan = AppSettings.lrcAutoScanState
    val lrcFolder = AppSettings.lrcFolderUriState
    LaunchedEffect(tracks, lrcAutoScan, lrcFolder) {
        if (lrcAutoScan && lrcFolder.isNotEmpty() && tracks.isNotEmpty()) {
            LyricsFolderScanner.scan(context, lrcFolder, tracks)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasPermission = granted
        denied = !granted
        if (granted) loadLibrary()
    }
    val requestPermission: () -> Unit = { permissionLauncher.launch(Manifest.permission.READ_MEDIA_AUDIO) }

    // Ask for permission at start, and refresh when the app comes back to the front.
    LaunchedEffect(Unit) {
        if (!MediaStoreSource.hasPermission(context)) {
            requestPermission()
        }
        loadLibrary()
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val granted = MediaStoreSource.hasPermission(context)
                if (granted && (!hasPermission || tracks.isEmpty()) && !loading) {
                    loadLibrary()
                }
                if (granted) denied = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Keep the mini-player's progress bar moving while a song plays.
    val playing = player.isPlaying
    LaunchedEffect(playing) {
        while (playing) {
            player.refreshProgress()
            delay(250)
        }
    }

    val openDetail: (LibraryDetail, AppTab) -> Unit = { target, from ->
        detail = target
        detailFromTab = from
    }

    val closeDetail: () -> Unit = {
        val current = detail
        if (current is LibraryDetail.Folder && current.path.isNotEmpty()) {
            val parent = current.path.substringBeforeLast('/', "")
            detail = LibraryDetail.Folder(parent)
            librarySection = LibrarySection.Folders
        } else {
            detail = null
            currentTab = detailFromTab
        }
    }

    // System back: close overlays first, then the detail screen, then return to the default tab.
    BackHandler(enabled = overlay != Overlay.None) {
        overlay = when (overlay) {
            Overlay.Lyrics -> Overlay.NowPlaying
            else -> Overlay.None
        }
    }
    BackHandler(enabled = overlay == Overlay.None && sidebarOpen) { sidebarOpen = false }
    BackHandler(enabled = overlay == Overlay.None && !sidebarOpen && detail != null) { closeDetail() }
    BackHandler(enabled = overlay == Overlay.None && !sidebarOpen && detail == null && currentTab != defaultTab) {
        currentTab = defaultTab
    }

    val onOpenSidebar: (() -> Unit)? = if (AppSettings.sidebarShortcutsState) {
        { sidebarOpen = true }
    } else {
        null
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // The shell (tabs, mini-player, navigation bar) lives in one glass scope.
        GlassScope(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.fillMaxSize()) {
                CalmBackdrop(Modifier.matchParentSize())

                Column(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    ) {
                        val activeDetail = detail
                        when {
                            activeDetail != null -> LibraryDetailScreen(
                                controller = player,
                                tracks = tracks,
                                detail = activeDetail,
                                onBack = closeDetail,
                                onOpenDetail = { next -> detail = next },
                                onOpenNowPlaying = { overlay = Overlay.NowPlaying },
                                onOpenSettings = { overlay = Overlay.Settings },
                                onOpenSidebar = onOpenSidebar,
                            )

                            currentTab == AppTab.Home -> HomeTab(
                                controller = player,
                                tracks = tracks,
                                loading = loading,
                                hasPermission = hasPermission,
                                denied = denied,
                                onOpenNowPlaying = { overlay = Overlay.NowPlaying },
                                onOpenSettings = { overlay = Overlay.Settings },
                                onOpenSidebar = onOpenSidebar,
                                onOpenSearch = { currentTab = AppTab.Search },
                                onOpenSection = { section ->
                                    librarySection = section
                                    currentTab = AppTab.Library
                                },
                                onOpenLiked = { openDetail(LibraryDetail.Liked, AppTab.Home) },
                                onOpenAlbum = { key -> openDetail(LibraryDetail.Album(key), AppTab.Home) },
                                onRequestPermission = requestPermission,
                                onOpenAppSettings = { openAppSettings(context) },
                            )

                            currentTab == AppTab.Search -> SearchTab(
                                controller = player,
                                tracks = tracks,
                                playlists = PlaylistStore.playlists,
                                smartPlaylists = PlaylistStore.smartPlaylists,
                                loading = loading,
                                hasPermission = hasPermission,
                                denied = denied,
                                onOpenNowPlaying = { overlay = Overlay.NowPlaying },
                                onOpenSettings = { overlay = Overlay.Settings },
                                onOpenSidebar = onOpenSidebar,
                                onOpenAlbum = { key -> openDetail(LibraryDetail.Album(key), AppTab.Search) },
                                onOpenArtist = { name -> openDetail(LibraryDetail.Artist(name), AppTab.Search) },
                                onOpenGenre = { name -> openDetail(LibraryDetail.Genre(name), AppTab.Search) },
                                onOpenPlaylist = { id -> openDetail(LibraryDetail.Playlist(id), AppTab.Search) },
                                onOpenSmartPlaylist = { id -> openDetail(LibraryDetail.SmartPlaylist(id), AppTab.Search) },
                                onRequestPermission = requestPermission,
                                onOpenAppSettings = { openAppSettings(context) },
                            )

                            else -> LibraryTab(
                                controller = player,
                                tracks = tracks,
                                loading = loading,
                                hasPermission = hasPermission,
                                denied = denied,
                                section = librarySection,
                                onSectionChange = { librarySection = it },
                                onOpenDetail = { target -> openDetail(target, AppTab.Library) },
                                onOpenNowPlaying = { overlay = Overlay.NowPlaying },
                                onOpenSettings = { overlay = Overlay.Settings },
                                onOpenSidebar = onOpenSidebar,
                                onRequestPermission = requestPermission,
                                onOpenAppSettings = { openAppSettings(context) },
                            )
                        }
                    }

                    MiniPlayer(
                        controller = player,
                        onOpenNowPlaying = { overlay = Overlay.NowPlaying },
                    )

                    NavigationBar {
                        visibleTabs.forEach { tab ->
                            NavigationBarItem(
                                selected = currentTab == tab && detail == null,
                                onClick = {
                                    if (currentTab == tab) {
                                        detail = null
                                    } else {
                                        currentTab = tab
                                        detail = null
                                    }
                                },
                                icon = { Icon(tab.icon(), contentDescription = null) },
                                label = { Text(tab.label) },
                            )
                        }
                    }
                }
            }
        }

        // Sidebar: plain Material, above the shell and below the overlays.
        if (sidebarOpen) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clickable(onClick = { sidebarOpen = false }),
            )
        }
        AnimatedVisibility(
            visible = sidebarOpen,
            enter = fadeIn() + slideInHorizontally { it },
            exit = fadeOut() + slideOutHorizontally { it },
            modifier = Modifier.align(Alignment.CenterEnd),
        ) {
            SidebarPanel(
                visibleTabs = visibleTabs,
                currentTab = currentTab,
                currentSection = librarySection,
                hasTrack = player.currentTrack != null,
                onOpenTab = { tab ->
                    currentTab = tab
                    detail = null
                    sidebarOpen = false
                },
                onOpenSection = { section ->
                    librarySection = section
                    currentTab = AppTab.Library
                    detail = null
                    sidebarOpen = false
                },
                onOpenNowPlaying = {
                    sidebarOpen = false
                    overlay = Overlay.NowPlaying
                },
                onOpenSettings = {
                    sidebarOpen = false
                    overlay = Overlay.Settings
                },
                onDismiss = { sidebarOpen = false },
            )
        }

        // Now Playing, Lyrics and Settings cover the shell, each with its own glass scope.
        if (overlay == Overlay.NowPlaying) {
            NowPlayingScreen(
                controller = player,
                onBack = { overlay = Overlay.None },
                onOpenLyrics = { overlay = Overlay.Lyrics },
            )
        }
        if (overlay == Overlay.Lyrics) {
            LyricsScreen(controller = player, onBack = { overlay = Overlay.NowPlaying })
        }
        if (overlay == Overlay.Settings) {
            SettingsScreen(controller = player, onBack = { overlay = Overlay.None })
        }
    }
}

/** The icon of a tab in the bottom bar and the shortcuts sidebar. */
fun AppTab.icon(): ImageVector = when (this) {
    AppTab.Home -> Icons.Rounded.Home
    AppTab.Search -> Icons.Rounded.Search
    AppTab.Library -> Icons.Rounded.LibraryMusic
}

/** The icon of a Library section in the shortcuts sidebar. */
fun LibrarySection.icon(): ImageVector = when (this) {
    LibrarySection.Songs -> Icons.Rounded.LibraryMusic
    LibrarySection.Albums -> Icons.Rounded.Album
    LibrarySection.Artists -> Icons.Rounded.Person
    LibrarySection.Genres -> Icons.Rounded.Category
    LibrarySection.Folders -> Icons.Rounded.Folder
    LibrarySection.Liked -> Icons.Rounded.FavoriteBorder
    LibrarySection.Playlists -> Icons.Rounded.PlaylistPlay
}

/**
 * The mini-player above the navigation bar: a plain Material pill with a
 * thin progress bar, the art, the title and artist, and glass play/pause and
 * next buttons. Tapping the pill opens Now Playing.
 */
@Composable
private fun GlassScope.MiniPlayer(controller: PlayerController, onOpenNowPlaying: () -> Unit) {
    val track = controller.currentTrack
    if (track == null) return
    val duration = controller.durationMs
    val progress = if (duration > 0L) {
        (controller.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 3.dp,
    ) {
        Column {
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .clickable(onClick = onOpenNowPlaying)
                    .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AlbumArt(track = track, modifier = Modifier.size(44.dp), corner = 12.dp)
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
                    onClick = { controller.togglePlayPause() },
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
                    onClick = { controller.next() },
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

/** The right-hand shortcuts sidebar, a plain Material panel. */
@Composable
private fun SidebarPanel(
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
