package app.nacre.player.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.nacre.player.data.Track
import app.nacre.player.library.LibraryCache
import app.nacre.player.player.PlayerController
import app.nacre.player.share.ShareCardKind
import app.nacre.player.ux.FileInfoStore
import dev.supergooey.materialglass.glass.GlassCorners
import dev.supergooey.materialglass.glass.GlassScope
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * The glass scope and the artwork colours a [GlassSheet] builds its frosted
 * panel from. Now Playing and Lyrics provide it around their content, so a
 * sheet opened there blurs the screen behind it, like the "•••" menu.
 */
@Stable
internal class GlassSheetHost(val scope: GlassScope, val colours: NowPlayingColours)

internal val LocalGlassSheetHost = staticCompositionLocalOf<GlassSheetHost?> { null }

private val SheetCorner = 28.dp

/**
 * The shared frosted bottom sheet for Now Playing and Lyrics: the screen
 * behind it is blurred, tinted with the pale artwork colour the play/pause
 * pill uses, and edged by the lens, the same as the "•••" menu. It slides up
 * from the bottom, closes on a tap above it, on a drag of its handle down,
 * and on system back (the caller wires back to the same `onDismiss` flag).
 *
 * Inside a [GlassSheetHost] the panel draws in the screen's own glass scope.
 * Without one (for example the share card opened from Stats) it falls back
 * to the plain Material bottom sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlassSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val host = LocalGlassSheetHost.current
    if (host == null) {
        ModalBottomSheet(
            onDismissRequest = onDismissRequest,
            properties = nacreSheetProperties(),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            content()
        }
        return
    }
    val colours = host.colours
    MaterialTheme(colorScheme = rememberSheetScheme(colours)) {
        CompositionLocalProvider(LocalContentColor provides colours.onPanel) {
            GlassScopeSheet(host, onDismissRequest, modifier, content)
        }
    }
}

@Composable
private fun GlassScopeSheet(
    host: GlassSheetHost,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scope = host.scope
    val colours = host.colours
    val reduced = rememberReducedMotion()
    val coroutine = rememberCoroutineScope()
    var screenHeightPx by remember { mutableIntStateOf(0) }
    // 0 = resting at the bottom, 1 = fully below the screen.
    val hidden = remember { Animatable(1f) }
    var dragY by remember { mutableFloatStateOf(0f) }
    val dragSettle = remember { Animatable(0f) }
    var closing by remember { mutableStateOf(false) }

    val dismiss: () -> Unit = {
        if (!closing) {
            closing = true
            coroutine.launch {
                if (reduced) hidden.snapTo(1f) else hidden.animateTo(1f, tween(durationMillis = 200))
                onDismissRequest()
            }
        }
    }

    LaunchedEffect(Unit) {
        if (reduced) {
            hidden.snapTo(0f)
        } else {
            hidden.snapTo(1f)
            hidden.animateTo(
                targetValue = 0f,
                animationSpec = spring(dampingRatio = 0.88f, stiffness = Spring.StiffnessMediumLow),
            )
        }
    }

    Box(modifier = modifier.fillMaxSize().onSizeChanged { screenHeightPx = it.height }) {
        // Invisible dismiss layer: a tap above the panel closes the sheet.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = dismiss,
                ),
        )
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            // Leave the top of the screen and its status bar clear.
            val maxPanelHeight = (maxHeight - 64.dp).coerceAtLeast(120.dp)
            val panelOffset = hidden.value * screenHeightPx + dragY
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .offset { IntOffset(0, panelOffset.roundToInt()) }
                    .heightIn(max = maxPanelHeight)
                    .then(
                        with(scope) {
                            Modifier.glass(
                                corners = GlassCorners(
                                    topStart = SheetCorner,
                                    topEnd = SheetCorner,
                                    bottomEnd = 0.dp,
                                    bottomStart = 0.dp,
                                ),
                                tint = colours.panelTint,
                                appearance = NowGlassPanelAppearance,
                            )
                        },
                    )
                    // Swallow taps on the panel so they don't dismiss it.
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
            ) {
                // Handle: drag down to close, like a Material sheet.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(30.dp)
                        .pointerInput(reduced) {
                            val closeAt = 28.dp.toPx()
                            detectVerticalDragGestures(
                                onVerticalDrag = { change, amount ->
                                    change.consume()
                                    if (!closing) dragY = (dragY + amount).coerceAtLeast(0f)
                                },
                                onDragEnd = {
                                    if (closing) return@detectVerticalDragGestures
                                    if (dragY > closeAt) {
                                        dismiss()
                                        // Let the slide-out start from where the finger left it.
                                        coroutine.launch {
                                            dragSettle.snapTo(dragY)
                                            dragSettle.animateTo(0f, tween(durationMillis = 200)) { dragY = value }
                                        }
                                    } else {
                                        coroutine.launch {
                                            dragSettle.snapTo(dragY)
                                            dragSettle.animateTo(
                                                targetValue = 0f,
                                                animationSpec = spring(
                                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                                    stiffness = Spring.StiffnessMediumLow,
                                                ),
                                            ) { dragY = value }
                                        }
                                    }
                                },
                                onDragCancel = {
                                    coroutine.launch {
                                        dragSettle.snapTo(dragY)
                                        dragSettle.animateTo(0f) { dragY = value }
                                    }
                                },
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 36.dp, height = 4.dp)
                            .background(colours.onPanel.copy(alpha = 0.30f), RoundedCornerShape(50)),
                    )
                }
                Column(
                    modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
                    content = content,
                )
            }
        }
    }
}

/**
 * The Material colour scheme the sheet's controls read: ink text, the deep
 * artwork tone as the accent, and faint ink washes where a component wants a
 * container, so the pale artwork glass stays visible through them.
 */
@Composable
private fun rememberSheetScheme(colours: NowPlayingColours): ColorScheme {
    val ink = colours.onPanel
    val base = colours.base
    val accent = colours.panelAccent
    val pale = colours.halo
    return remember(ink, base, accent, pale) {
        lightColorScheme(
            primary = accent,
            onPrimary = pale,
            primaryContainer = accent,
            onPrimaryContainer = pale,
            inversePrimary = pale,
            secondary = accent,
            onSecondary = pale,
            secondaryContainer = ink.copy(alpha = 0.10f),
            onSecondaryContainer = ink,
            tertiary = accent,
            onTertiary = pale,
            tertiaryContainer = ink.copy(alpha = 0.10f),
            onTertiaryContainer = ink,
            background = Color.Transparent,
            onBackground = ink,
            surface = Color.Transparent,
            onSurface = ink,
            surfaceVariant = ink.copy(alpha = 0.08f),
            onSurfaceVariant = ink.copy(alpha = 0.72f),
            surfaceTint = accent,
            inverseSurface = ink,
            inverseOnSurface = pale,
            error = Color(0xFF8C2A1E),
            onError = Color.White,
            outline = ink.copy(alpha = 0.50f),
            outlineVariant = ink.copy(alpha = 0.20f),
            scrim = Color.Black,
            surfaceBright = Color.Transparent,
            surfaceContainer = ink.copy(alpha = 0.05f),
            surfaceContainerHigh = ink.copy(alpha = 0.08f),
            surfaceContainerHighest = ink.copy(alpha = 0.10f),
            surfaceContainerLow = ink.copy(alpha = 0.04f),
            surfaceContainerLowest = Color.Transparent,
            surfaceDim = Color.Transparent,
        )
    }
}

/** Which Now Playing popup is open: the "•••" menu or one of the frosted sheets. */
@Stable
internal class NowOverlays {
    var menu by mutableStateOf(false)
    var fileInfo by mutableStateOf(false)
    var lyricsEditor by mutableStateOf(false)
    var share by mutableStateOf(false)
    var sleepTimer by mutableStateOf(false)
    var speed by mutableStateOf(false)
    var abRepeat by mutableStateOf(false)
    var equalizer by mutableStateOf(false)
    var output by mutableStateOf(false)
    var queue by mutableStateOf(false)
    var bookmarks by mutableStateOf(false)
    var whySong by mutableStateOf(false)

    /** True while the menu or any sheet covers the screen. */
    val anyOpen: Boolean
        get() = menu || fileInfo || lyricsEditor || share || sleepTimer || speed || abRepeat ||
            equalizer || output || queue || bookmarks || whySong

    /** Closes the top overlay (a sheet over the menu); false when none is open. */
    fun closeTop(): Boolean = when {
        lyricsEditor -> { lyricsEditor = false; true }
        fileInfo -> { fileInfo = false; true }
        share -> { share = false; true }
        sleepTimer -> { sleepTimer = false; true }
        speed -> { speed = false; true }
        abRepeat -> { abRepeat = false; true }
        equalizer -> { equalizer = false; true }
        output -> { output = false; true }
        queue -> { queue = false; true }
        bookmarks -> { bookmarks = false; true }
        whySong -> { whySong = false; true }
        menu -> { menu = false; true }
        else -> false
    }
}

@Composable
internal fun rememberNowOverlays(): NowOverlays = remember { NowOverlays() }

/**
 * Every frosted sheet of Now Playing and Lyrics, in one place: both screens
 * open the same set. Draw it last in the screen's Box, above the controls.
 * [shareKind] picks the card the share sheet starts on; [activeLyricLine] is
 * the lyric line the Lyrics share card shows.
 */
@Composable
internal fun NowSheets(
    overlays: NowOverlays,
    controller: PlayerController,
    track: Track,
    shareKind: ShareCardKind = ShareCardKind.Song,
    activeLyricLine: Int? = null,
) {
    val context = LocalContext.current
    // Read the store version so the file info sheet updates when a read finishes.
    val infoVersion = FileInfoStore.version
    val fileInfo = remember(infoVersion, track.id) { FileInfoStore.info(track) }
    LaunchedEffect(track.id, track.fileModifiedSec) {
        FileInfoStore.ensure(context, track)
    }

    if (overlays.fileInfo) {
        FileInfoSheet(
            track = track,
            info = fileInfo,
            loaded = FileInfoStore.isLoaded(track.id),
            onDismiss = { overlays.fileInfo = false },
        )
    }
    if (overlays.lyricsEditor) {
        LyricsEditorSheet(
            controller = controller,
            track = track,
            onDismiss = { overlays.lyricsEditor = false },
        )
    }
    if (overlays.share) {
        ShareCardSheet(
            tracks = LibraryCache.tracks,
            initialKind = shareKind,
            track = track,
            activeLineIndex = activeLyricLine,
            onDismiss = { overlays.share = false },
        )
    }
    if (overlays.sleepTimer) {
        SleepTimerSheet(controller = controller, onDismiss = { overlays.sleepTimer = false })
    }
    if (overlays.speed) {
        SpeedSheet(controller = controller, onDismiss = { overlays.speed = false })
    }
    if (overlays.abRepeat) {
        ABRepeatSheet(controller = controller, onDismiss = { overlays.abRepeat = false })
    }
    if (overlays.equalizer) {
        EqualizerSheet(controller = controller, onDismiss = { overlays.equalizer = false })
    }
    if (overlays.output) {
        OutputSheet(controller = controller, onDismiss = { overlays.output = false })
    }
    if (overlays.queue) {
        QueueSheet(controller = controller, onDismiss = { overlays.queue = false })
    }
    if (overlays.bookmarks) {
        BookmarkSheet(controller = controller, onDismiss = { overlays.bookmarks = false })
    }
    if (overlays.whySong) {
        WhySongSheet(
            controller = controller,
            track = track,
            tracks = LibraryCache.tracks,
            onShareCard = {
                overlays.whySong = false
                overlays.share = true
            },
            onDismiss = { overlays.whySong = false },
        )
    }
}
