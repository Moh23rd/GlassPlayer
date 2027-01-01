package app.phonokeep.player.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.phonokeep.player.artwork.ArtworkLoader
import app.phonokeep.player.data.Track
import app.phonokeep.player.library.ArtistPhotoStore
import app.phonokeep.player.settings.ProfileStore
import app.phonokeep.player.ui.theme.CodaTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Colours taken from a cover: used for blurred backdrops and gradients. */
@Immutable
data class ArtPalette(val primary: Color, val secondary: Color, val base: Color)

/** Soft gradient pairs for covers that are missing or still loading. */
private val PlaceholderGradients = listOf(
    Pair(Color(0xFF8DB2F7), Color(0xFFB79CF2)),
    Pair(Color(0xFFF2A65A), Color(0xFFE86A5B)),
    Pair(Color(0xFF6FD3B4), Color(0xFF5EA8E8)),
    Pair(Color(0xFFF08DB5), Color(0xFF9C8DEB)),
    Pair(Color(0xFFF3BF62), Color(0xFFE2748A)),
    Pair(Color(0xFF79C7E8), Color(0xFF6A8DEB)),
    Pair(Color(0xFFE98A6B), Color(0xFFC467B0)),
    Pair(Color(0xFF8FD98A), Color(0xFF4FB6A8)),
)

/** The placeholder gradient of a key (album, artist, playlist name). */
fun placeholderBrush(seed: String): Brush {
    val index = ((seed.hashCode() % PlaceholderGradients.size) + PlaceholderGradients.size) % PlaceholderGradients.size
    val (a, b) = PlaceholderGradients[index]
    return Brush.linearGradient(listOf(a, b))
}

/** The placeholder gradient colours of [seed] as a palette, for a backdrop without cover art. */
fun placeholderPalette(seed: String): ArtPalette {
    val index = ((seed.hashCode() % PlaceholderGradients.size) + PlaceholderGradients.size) % PlaceholderGradients.size
    val (a, b) = PlaceholderGradients[index]
    return ArtPalette(a, b, Color(0xFF0E0A16))
}

/**
 * Loads the cover of [track] (embedded, folder or artist image). A cover already
 * decoded in memory is there on the first frame, so a song change never flashes
 * the placeholder before the real picture; any other cover is read off the main
 * thread.
 */
@Composable
fun rememberTrackArt(track: Track?, maxSizePx: Int = 512): ImageBitmap? {
    val context = LocalContext.current
    val uri = track?.uri
    val modified = track?.fileModifiedSec ?: 0L
    var art by remember(uri, modified, maxSizePx) {
        mutableStateOf(track?.let { ArtworkLoader.peekBitmap(it, maxSizePx)?.asImageBitmap() })
    }
    LaunchedEffect(uri, modified, maxSizePx) {
        val current = track
        if (current == null) {
            art = null
            return@LaunchedEffect
        }
        if (art != null) return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) { ArtworkLoader.loadBitmap(context, current, maxSizePx) }
        art = loaded?.asImageBitmap()
    }
    return art
}

/** Loads the artist photo the user picked on the artist page, off the main thread. */
@Composable
fun rememberArtistPhoto(name: String, maxSizePx: Int = 512): ImageBitmap? {
    val context = LocalContext.current
    val version = ArtistPhotoStore.version
    val path = remember(name, version) { ArtistPhotoStore.file(context, name)?.absolutePath }
    var art by remember(path, maxSizePx) { mutableStateOf<ImageBitmap?>(null) }
    // [version] is a key too: a changed photo keeps the same file path, so only
    // the version bump tells this page to read the new picture.
    LaunchedEffect(path, maxSizePx, version) {
        art = if (path == null) {
            null
        } else {
            withContext(Dispatchers.IO) {
                runCatching {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(path, bounds)
                    var sample = 1
                    while (bounds.outWidth / (sample * 2) >= maxSizePx && bounds.outHeight / (sample * 2) >= maxSizePx) sample *= 2
                    BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
                }.getOrNull()?.asImageBitmap()
            }
        }
    }
    return art
}

/** The artist's picture: the user's photo when one is set, else the art of [track]. */
@Composable
fun rememberArtistArt(name: String, track: Track?, maxSizePx: Int = 512): ImageBitmap? {
    val photo = rememberArtistPhoto(name, maxSizePx)
    if (photo != null) return photo
    return rememberTrackArt(track, maxSizePx)
}

/** Loads the listener's profile photo, off the main thread; null when none is set. */
@Composable
fun rememberProfilePhoto(maxSizePx: Int = 512): ImageBitmap? {
    val context = LocalContext.current
    val version = ProfileStore.version
    val path = remember(version) { ProfileStore.photoFile(context)?.absolutePath }
    var art by remember(path, maxSizePx) { mutableStateOf<ImageBitmap?>(null) }
    // [version] is a key too: a changed photo keeps the same file path, so only
    // the version bump tells this page to read the new picture.
    LaunchedEffect(path, maxSizePx, version) {
        art = if (path == null) {
            null
        } else {
            withContext(Dispatchers.IO) {
                runCatching {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(path, bounds)
                    var sample = 1
                    while (bounds.outWidth / (sample * 2) >= maxSizePx && bounds.outHeight / (sample * 2) >= maxSizePx) sample *= 2
                    BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
                }.getOrNull()?.asImageBitmap()
            }
        }
    }
    return art
}

/** The palette of [track]'s cover, or null while loading or without a cover. */
@Composable
fun rememberPalette(track: Track?): ArtPalette? {
    val context = LocalContext.current
    val uri = track?.uri
    val modified = track?.fileModifiedSec ?: 0L
    var palette by remember(uri, modified) { mutableStateOf<ArtPalette?>(null) }
    LaunchedEffect(uri, modified) {
        val current = track
        if (current == null) {
            palette = null
            return@LaunchedEffect
        }
        palette = withContext(Dispatchers.IO) {
            ArtworkLoader.loadBitmap(context, current, 64)?.let { paletteFromBitmap(it) }
        }
    }
    return palette
}

/**
 * The palette of [art] (for example an artist's picture), or null while there is
 * no picture. The palette is taken again for each new picture, so a changed
 * photo brings its own colours to the gradients drawn from it.
 */
@Composable
fun rememberImagePalette(art: ImageBitmap?): ArtPalette? {
    var palette by remember(art) { mutableStateOf<ArtPalette?>(null) }
    LaunchedEffect(art) {
        val current = art
        palette = if (current == null) {
            null
        } else {
            withContext(Dispatchers.Default) {
                runCatching { paletteFromBitmap(current.asAndroidBitmap()) }.getOrNull()
            }
        }
    }
    return palette
}

/** Picks the dominant vivid colour of a cover and builds a matching pair of shades. */
fun paletteFromBitmap(bitmap: Bitmap): ArtPalette {
    val side = 24
    val small = Bitmap.createScaledBitmap(bitmap, side, side, true)
    val pixels = IntArray(side * side)
    small.getPixels(pixels, 0, side, 0, 0, side, side)
    val sums = HashMap<Int, FloatArray>()
    val hsv = FloatArray(3)
    for (c in pixels) {
        val a = (c ushr 24) and 0xFF
        if (a < 128) continue
        val r = (c shr 16) and 0xFF
        val g = (c shr 8) and 0xFF
        val b = c and 0xFF
        android.graphics.Color.RGBToHSV(r, g, b, hsv)
        val s = hsv[1]
        val v = hsv[2]
        if (v > 0.94f && s < 0.08f) continue
        if (v < 0.06f) continue
        val w = 0.2f + s * (0.4f + 0.6f * v)
        val key = ((r / 48) shl 16) or ((g / 48) shl 8) or (b / 48)
        val acc = sums.getOrPut(key) { FloatArray(4) }
        acc[0] += r * w
        acc[1] += g * w
        acc[2] += b * w
        acc[3] += w
    }
    val best = sums.values.maxByOrNull { it[3] }
    if (best == null || best[3] <= 0f) {
        return ArtPalette(Color(0xFF6B5AA6), Color(0xFF3C2F63), Color(0xFF171226))
    }
    val r = (best[0] / best[3]).toInt().coerceIn(0, 255)
    val g = (best[1] / best[3]).toInt().coerceIn(0, 255)
    val b = (best[2] / best[3]).toInt().coerceIn(0, 255)
    android.graphics.Color.RGBToHSV(r, g, b, hsv)
    var h = hsv[0]
    var s = hsv[1]
    var v = hsv[2]
    if (s < 0.12f) {
        // Greyscale cover: keep it neutral.
        s = 0.06f
        v = v.coerceIn(0.35f, 0.62f)
    } else {
        s = s.coerceIn(0.32f, 0.9f)
        v = v.coerceIn(0.5f, 0.86f)
    }
    val primary = Color(android.graphics.Color.HSVToColor(floatArrayOf(h, s, v)))
    val secondHue = (h + 30f) % 360f
    val secondary = Color(android.graphics.Color.HSVToColor(floatArrayOf(secondHue, (s * 0.9f).coerceIn(0.25f, 0.9f), (v * 0.66f).coerceIn(0.28f, 0.7f))))
    val base = Color(android.graphics.Color.HSVToColor(floatArrayOf(secondHue, (s * 0.7f).coerceIn(0.2f, 0.7f), (v * 0.2f).coerceIn(0.08f, 0.2f))))
    return ArtPalette(primary, secondary, base)
}

/**
 * Fades from 0 to 1 each time [key] changes to a non-null value, so a cover read from
 * the phone eases in over its placeholder instead of popping in. With [instant] the
 * picture is already there and shows at once. Read it inside a graphicsLayer so the
 * fade is drawn by the GPU without recomposing.
 */
@Composable
private fun rememberArtFade(key: Any?, durationMs: Int = CodaMotion.NORMAL, instant: Boolean = false): () -> Float {
    val fade = remember { Animatable(if (instant) 1f else 0f) }
    LaunchedEffect(key) {
        if (key != null) {
            if (instant) {
                fade.snapTo(1f)
            } else {
                fade.snapTo(0f)
                fade.animateTo(1f, tween(durationMs, easing = CodaMotion.Ease))
            }
        }
    }
    return { fade.value }
}

/** Square cover image with rounded corners; a soft gradient and glyph show while there is no art. */
@Composable
fun ArtworkImage(
    art: ImageBitmap?,
    modifier: Modifier = Modifier,
    corner: Dp = 8.dp,
    shape: Shape = RoundedCornerShape(corner),
    seed: String = "",
    glyph: ImageVector? = null,
    glyphColor: Color = Color.White.copy(alpha = 0.9f),
    glyphSize: Dp = 22.dp,
) {
    // A cover that is already there for the first frame (one held in memory) shows at once;
    // a cover that arrives later fades in over the placeholder.
    val artAtStart = remember { art != null }
    Box(modifier.clip(shape).background(placeholderBrush(seed)), contentAlignment = Alignment.Center) {
        // The glyph sits under the cover: it shows while there is no art, and the cover
        // eases in over it as soon as the phone has read the picture.
        if (glyph != null) CodaIcon(glyph, glyphColor, size = glyphSize)
        if (art != null) {
            val fade = rememberArtFade(art, instant = artAtStart)
            Image(
                bitmap = art,
                contentDescription = null,
                modifier = Modifier.fillMaxSize().graphicsLayer { alpha = fade() },
                contentScale = ContentScale.Crop,
            )
        }
    }
}

/**
 * Full-screen blurred cover backdrop with a dark shade so white text stays readable.
 * With [blurred] false the cover photo is left out and only its colours and the shade show.
 */
@Composable
fun BlurBackdrop(
    art: ImageBitmap?,
    palette: ArtPalette?,
    modifier: Modifier = Modifier,
    blurred: Boolean = true,
) {
    val primary = palette?.primary ?: Color(0xFF4B3A7A)
    val secondary = palette?.secondary ?: Color(0xFF2A1F4A)
    Box(modifier) {
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    listOf(
                        primary,
                        secondary,
                        Color(0xFF0B0710),
                    ),
                ),
            ),
        )
        if (art != null && blurred) {
            // The blurred picture eases in over the palette colours once the cover is read.
            val fade = rememberArtFade(art, CodaMotion.SLOW + 80)
            Image(
                bitmap = art,
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = 1.45f
                        scaleY = 1.45f
                        alpha = fade()
                    }
                    .blur(64.dp, edgeTreatment = androidx.compose.ui.draw.BlurredEdgeTreatment.Unbounded),
                contentScale = ContentScale.Crop,
            )
        }
        // Soft dark shade so white text reads on bright covers too.
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.40f)))
        // Colour wash: a touch of the cover tint above, deep shade below.
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to primary.copy(alpha = 0.18f),
                    0.5f to Color.Transparent,
                    1f to Color(0xFF0A0610).copy(alpha = 0.62f),
                ),
            ),
        )
        // Top shade so the status bar and header read on bright covers.
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.42f),
                    0.22f to Color.Black.copy(alpha = 0.12f),
                    0.4f to Color.Transparent,
                ),
            ),
        )
    }
}

/** Light tinted page background for detail pages: blurred cover under a white wash. */
@Composable
fun LightArtBackdrop(art: ImageBitmap?, palette: ArtPalette?, modifier: Modifier = Modifier) {
    val dark = CodaTheme.colors.dark
    val primary = palette?.primary ?: if (dark) Color(0xFF3A3452) else Color(0xFFE7E2F2)
    val secondary = palette?.secondary ?: if (dark) Color(0xFF262238) else Color(0xFFD8D2E8)
    Box(modifier) {
        Box(
            Modifier.fillMaxSize().background(
                if (dark) {
                    Brush.verticalGradient(listOf(primary.copy(alpha = 0.38f), secondary.copy(alpha = 0.30f), Color(0xFF0C0A12)))
                } else {
                    Brush.verticalGradient(listOf(primary.copy(alpha = 0.42f), secondary.copy(alpha = 0.26f), Color(0xFFFFFFFF)))
                },
            ),
        )
        if (art != null && !dark) {
            val fade = rememberArtFade(art, CodaMotion.SLOW + 80)
            Image(
                bitmap = art,
                contentDescription = null,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    scaleX = 1.5f
                    scaleY = 1.5f
                    alpha = 0.55f * fade()
                }.blur(70.dp, edgeTreatment = androidx.compose.ui.draw.BlurredEdgeTreatment.Unbounded),
                contentScale = ContentScale.Crop,
            )
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.White.copy(alpha = 0.35f), 0.55f to Color.White.copy(alpha = 0.55f), 1f to Color.White.copy(alpha = 0.96f))))
        }
    }
}
