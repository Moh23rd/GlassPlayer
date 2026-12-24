package dev.moh23rd.glassplayer.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.moh23rd.glassplayer.artwork.ArtThemeSession
import dev.moh23rd.glassplayer.artwork.ArtworkFolderScanner
import dev.moh23rd.glassplayer.artwork.ArtworkLoader
import dev.moh23rd.glassplayer.artwork.NowPlayingBackground
import dev.moh23rd.glassplayer.artwork.artGradient
import dev.moh23rd.glassplayer.data.Track
import dev.moh23rd.glassplayer.info.PerfCounter
import dev.moh23rd.glassplayer.info.PerfMetric
import dev.moh23rd.glassplayer.info.PerformanceRecorder
import dev.moh23rd.glassplayer.settings.AppSettings
import dev.supergooey.materialglass.ui.theme.ThemeSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Loads the cover for [track] off the main thread as an [ImageBitmap] sized
 * to at most [maxSizePx] pixels. It reloads when the artwork settings, the
 * artwork folder scan or the song file change.
 */
@Composable
fun rememberArtworkBitmap(track: Track, maxSizePx: Int): ImageBitmap? {
    val context = LocalContext.current
    val settings = AppSettings.artworkSettingsState
    val index = ArtworkFolderScanner.index
    var bitmap by remember(track.uri, track.fileModifiedSec, settings, maxSizePx, index) {
        mutableStateOf<ImageBitmap?>(null)
    }
    LaunchedEffect(track.uri, track.fileModifiedSec, settings, maxSizePx, index) {
        val started = System.nanoTime()
        val loaded = withContext(Dispatchers.IO) { ArtworkLoader.loadBitmap(context, track, maxSizePx) }
        PerformanceRecorder.record(PerfMetric.ArtworkLoad, (System.nanoTime() - started) / 1_000_000.0)
        if (loaded != null) PerformanceRecorder.increment(PerfCounter.ArtworkLoaded)
        bitmap = loaded?.asImageBitmap()
    }
    return bitmap
}

/**
 * Album art for [track], resolved offline from its embedded picture, a folder
 * cover file or a local artist image. A soft music note shows while it loads
 * or when no source has an image.
 */
@Composable
fun AlbumArt(
    track: Track,
    modifier: Modifier = Modifier,
    corner: Dp = 16.dp,
    contentScale: ContentScale = ContentScale.Crop,
) {
    val art = rememberArtworkBitmap(track, 512)
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(corner))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.MusicNote,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
            modifier = Modifier.fillMaxSize(0.36f),
        )
        if (art != null) {
            Image(
                bitmap = art,
                contentDescription = null,
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * The full-screen Now Playing and Lyrics backdrop: a blurred cover, a gradient
 * built from the cover's colours, or the app theme gradient. The choice comes
 * from Settings → Appearance → Now Playing; the global theme switch forces
 * the theme gradient for every song. A dark
 * overlay keeps white text and glass controls readable on any background.
 *
 * With "Blur on player open" on, the blur eases in; with the master blur
 * switch off, no blur is drawn. "Blur behind navigation" adds a stronger
 * blurred band behind the system navigation bar.
 */
@Composable
fun AlbumBackdrop(track: Track, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val settings = AppSettings.nowPlayingSettingsState
    val palette = ArtThemeSession.palette?.takeIf { ArtThemeSession.paletteTrackId == track.id }
    val background = settings.background
    val forceTheme = settings.globalTheme || background == NowPlayingBackground.ThemeGradient
    val showArt = !forceTheme && background == NowPlayingBackground.BlurredCover
    val art = if (showArt) rememberArtworkBitmap(track, 320) else null
    val themeGradient = listOf(scheme.primaryContainer, scheme.surface, scheme.tertiaryContainer)
    val coverGradient = palette?.let { artGradient(it, ThemeSettings.dark).map { color -> Color(color) } } ?: themeGradient
    val baseColors = if (forceTheme) themeGradient else coverGradient

    var opened by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { opened = true }
    val blurTarget = if (settings.blurEnabled && showArt) 44.dp else 0.dp
    val blurRadius by animateDpAsState(
        targetValue = if (opened || !settings.blurOnOpen) blurTarget else 0.dp,
        animationSpec = tween(durationMillis = if (settings.blurOnOpen) 420 else 0),
        label = "backdropBlur",
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(baseColors)),
    ) {
        if (showArt && art != null) {
            Image(
                bitmap = art,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (blurRadius > 0.dp) Modifier.blur(blurRadius) else Modifier)
                    .graphicsLayer { alpha = 0.92f },
            )
        }
        // Darken the backdrop so white text and glass controls read on any cover.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = if (ThemeSettings.dark) 0.52f else 0.42f)),
        )
        // An extra blurred band behind the system navigation bar.
        if (showArt && art != null && settings.blurEnabled && settings.blurBehindNavigation) {
            val navHeight = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            if (navHeight > 0.dp) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(navHeight + 24.dp)
                        .clipToBounds(),
                ) {
                    Image(
                        bitmap = art,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        alignment = Alignment.BottomCenter,
                        modifier = Modifier
                            .fillMaxSize()
                            .blur(64.dp)
                            .graphicsLayer { alpha = 0.9f },
                    )
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.24f)))
                }
            }
        }
    }
}

/** A calm theme gradient, so the glass has something to bend. */
@Composable
fun CalmBackdrop(modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        scheme.primaryContainer.copy(alpha = 0.55f),
                        scheme.surface,
                        scheme.surface,
                    ),
                ),
            ),
    )
}

/** One seed color choice. A null seed means "use the wallpaper's colors". */
@Composable
fun SeedSwatch(seed: Color?, selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val fill = if (seed == null) {
        Modifier.background(
            Brush.sweepGradient(listOf(scheme.primary, scheme.tertiary, scheme.secondary, scheme.primary)),
        )
    } else {
        Modifier.background(seed)
    }
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .then(fill)
            .then(if (selected) Modifier.border(3.dp, scheme.onSurface, CircleShape) else Modifier)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (seed == null) {
            Icon(
                imageVector = Icons.Rounded.Wallpaper,
                contentDescription = "Wallpaper colours",
                tint = Color.White,
                modifier = Modifier.padding(8.dp),
            )
        }
    }
}

/** A plain Material card for the settings sections. Glass stays on the floating controls only. */
@Composable
fun SettingsCard(title: String, content: @Composable () -> Unit) {
    androidx.compose.material3.Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.9f),
        tonalElevation = 2.dp,
    ) {
        androidx.compose.foundation.layout.Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(14.dp),
        ) {
            androidx.compose.material3.Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            content()
        }
    }
}

/**
 * One category of the Settings screen: a section heading with its cards below
 * it. Settings stay organised in sections (Appearance, Playback, Library,
 * Playback tools, About); new settings go into the section they belong to.
 */
@Composable
fun SettingsSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 8.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

/**
 * A plain Material card with a small title, the same look as [SettingsCard],
 * for the content screens outside Settings (Listening stats, Recaps). Glass
 * stays on the fixed floating controls; scrolling content is plain Material.
 */
@Composable
fun ContentCard(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.9f),
        tonalElevation = 2.dp,
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            content()
        }
    }
}
