package app.nacre.player.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nacre.player.artwork.ArtThemeSession
import app.nacre.player.artwork.ArtworkFolderScanner
import app.nacre.player.artwork.ArtworkLoader
import app.nacre.player.artwork.NowPlayingBackground
import app.nacre.player.artwork.blendArgb
import app.nacre.player.data.Track
import app.nacre.player.info.PerfCounter
import app.nacre.player.info.PerfMetric
import app.nacre.player.info.PerformanceRecorder
import app.nacre.player.settings.AppSettings
import app.nacre.player.ui.icons.Lucide as Icons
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
 * cover file or a local artist image. While it loads or when there is no
 * cover, a quiet tonal field carries the Lucide music mark.
 */
@Composable
fun AlbumArt(
    track: Track,
    modifier: Modifier = Modifier,
    corner: Dp = 16.dp,
    contentScale: ContentScale = ContentScale.Crop,
) {
    val art = rememberArtworkBitmap(track, 512)
    val shape = RoundedCornerShape(corner)
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .clip(shape)
            .background(scheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                color = scheme.primary.copy(alpha = 0.16f),
                radius = size.minDimension * 0.42f,
                center = Offset(size.width * 0.80f, size.height * 0.18f),
            )
            drawCircle(
                color = scheme.tertiary.copy(alpha = 0.12f),
                radius = size.minDimension * 0.34f,
                center = Offset(size.width * 0.16f, size.height * 0.88f),
            )
        }
        Icon(
            imageVector = Icons.Rounded.MusicNote,
            contentDescription = null,
            tint = scheme.onSurfaceVariant.copy(alpha = 0.62f),
            modifier = Modifier.fillMaxSize(0.34f),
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
 * The full-screen Now Playing and Lyrics backdrop. It always fills the whole
 * viewport behind the system bars: a blurred cover on a deep flat scrim, or
 * when the cover is not the chosen background, a flat ink field built from
 * the cover palette or the theme seed with a fine dot lattice and flat tonal
 * discs. No vertical gradient is used; white text and glass read on every
 * backdrop in both light and dark themes.
 */
@Composable
fun AlbumBackdrop(track: Track, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val settings = AppSettings.nowPlayingSettingsState
    val palette = ArtThemeSession.palette?.takeIf { ArtThemeSession.paletteTrackId == track.id }
    val background = settings.background
    val forceTheme = settings.globalTheme || background == NowPlayingBackground.ThemeGradient
    val showArt = !forceTheme && background == NowPlayingBackground.BlurredCover
    val art = if (showArt) rememberArtworkBitmap(track, 512) else null
    val reduced = rememberReducedMotion()

    var opened by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { opened = true }
    val blurTarget = if (settings.blurEnabled && showArt) 46.dp else 0.dp
    val blurRadius by animateDpAsState(
        targetValue = if (opened || !settings.blurOnOpen || reduced) blurTarget else 0.dp,
        animationSpec = tween(durationMillis = if (settings.blurOnOpen && !reduced) 420 else 0),
        label = "backdropBlur",
    )

    // The base ink is always dark so the white content stays above 4.5:1.
    val ink = Color(0xFF08120F)
    val paletteBase = palette?.let { Color(blendArgb(it.dark, 0xFF000000.toInt(), 0.30f)) } ?: ink
    val themeBase = lerp(ink, scheme.primary, 0.16f)
    val baseColor = if (forceTheme) themeBase else if (showArt) ink else paletteBase
    val pearlA = palette?.let { Color(it.vibrant) } ?: scheme.primary
    val pearlB = palette?.let { Color(it.muted) } ?: scheme.tertiary

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(baseColor),
    ) {
        if (showArt && art != null) {
            Image(
                bitmap = art,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (blurRadius > 0.dp) Modifier.blur(blurRadius) else Modifier)
                    .graphicsLayer { alpha = 0.96f },
            )
            // One flat cinematic scrim; no gradient.
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.56f)),
            )
            if (settings.blurEnabled && settings.blurBehindNavigation) {
                val navHeight = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                if (navHeight > 0.dp) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(navHeight + 28.dp)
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
                        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.42f)))
                    }
                }
            }
        } else {
            Canvas(Modifier.fillMaxSize()) {
                val spacing = 24.dp.toPx()
                val dot = Color.White.copy(alpha = 0.10f)
                var y = spacing / 2f
                while (y < size.height) {
                    var x = spacing / 2f
                    while (x < size.width) {
                        drawCircle(dot, 0.9.dp.toPx(), Offset(x, y))
                        x += spacing
                    }
                    y += spacing
                }
                drawCircle(
                    color = pearlA.copy(alpha = 0.20f),
                    radius = size.width * 0.66f,
                    center = Offset(size.width * 1.02f, size.height * 0.12f),
                )
                drawCircle(
                    color = pearlB.copy(alpha = 0.15f),
                    radius = size.width * 0.54f,
                    center = Offset(-size.width * 0.08f, size.height * 0.86f),
                )
            }
        }
    }
}

/** Nacre's backdrop, under the name the app shell and pages use. */
@Composable
fun CalmBackdrop(modifier: Modifier = Modifier) {
    NacreBackdrop(modifier)
}

/** One seed color choice. A null seed means "use the wallpaper's colors". */
@Composable
fun SeedSwatch(seed: Color?, selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val colors = listOf(scheme.primary, scheme.tertiary, scheme.secondary, scheme.primaryContainer)
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .then(
                if (selected) Modifier.border(2.dp, scheme.onSurface, CircleShape) else Modifier,
            )
            .padding(4.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (seed == null) {
            Canvas(Modifier.fillMaxSize()) {
                val half = size.width / 2f
                drawRect(colors[0], Offset(0f, 0f), Size(half, half))
                drawRect(colors[1], Offset(half, 0f), Size(half, half))
                drawRect(colors[2], Offset(0f, half), Size(half, half))
                drawRect(colors[3], Offset(half, half), Size(half, half))
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(seed, CircleShape),
            )
        }
    }
}

/** Nacre's quiet panel: a flat tonal surface with a hairline, never a floating shadow card. */
@Composable
fun NacrePanel(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(NacreRadius.lg)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(scheme.surfaceContainerLow.copy(alpha = 0.80f))
            .border(1.dp, scheme.outlineVariant.copy(alpha = 0.38f), shape),
        content = content,
    )
}

/** A settings panel: small title row and its controls on one tonal surface. */
@Composable
fun SettingsCard(title: String, content: @Composable () -> Unit) {
    NacrePanel {
        Column(
            modifier = Modifier.padding(horizontal = NacreSpace.lg, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .background(MaterialTheme.colorScheme.primary, CircleShape),
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.3.sp),
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            content()
        }
    }
}

/**
 * One category of the Settings screen: a large editorial heading with its
 * panels below it.
 */
@Composable
fun SettingsSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(22.dp)
                    .height(2.dp)
                    .background(MaterialTheme.colorScheme.primary),
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

/**
 * A tonal panel with a small heading for content screens outside Settings
 * (Listening stats, Recaps, licences, device facts).
 */
@Composable
fun ContentCard(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    NacrePanel(modifier) {
        Column(
            modifier = Modifier.padding(horizontal = NacreSpace.lg, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title.uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.3.sp),
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
            }
            content()
        }
    }
}
