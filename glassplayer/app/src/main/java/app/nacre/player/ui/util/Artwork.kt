package app.nacre.player.ui.util

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import app.nacre.player.artwork.ArtworkFolderScanner
import app.nacre.player.artwork.ArtworkLoader
import app.nacre.player.data.Track
import app.nacre.player.info.PerfCounter
import app.nacre.player.info.PerfMetric
import app.nacre.player.info.PerformanceRecorder
import app.nacre.player.settings.AppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Album art for the rebuilt UI: loads the [Track]'s cover off the main thread
 * through the existing offline [ArtworkLoader] (embedded picture, folder cover
 * or local artist image) and returns null while it loads or when there is no
 * cover. Pass a null track to get null. Mirrors the legacy
 * `rememberArtworkBitmap`, which stays for the old screens until they are
 * replaced.
 */
@Composable
fun rememberTrackArtwork(track: Track?, maxSizePx: Int): ImageBitmap? {
    val context = LocalContext.current
    val settings = AppSettings.artworkSettingsState
    val index = ArtworkFolderScanner.index
    val uri = track?.uri
    val modifiedSec = track?.fileModifiedSec ?: 0L
    var bitmap by remember(uri, modifiedSec, settings, maxSizePx, index) {
        mutableStateOf<ImageBitmap?>(null)
    }
    LaunchedEffect(uri, modifiedSec, settings, maxSizePx, index) {
        val current = track
        if (current == null) {
            bitmap = null
            return@LaunchedEffect
        }
        val started = System.nanoTime()
        val loaded = withContext(Dispatchers.IO) {
            ArtworkLoader.loadBitmap(context, current, maxSizePx)
        }
        PerformanceRecorder.record(PerfMetric.ArtworkLoad, (System.nanoTime() - started) / 1_000_000.0)
        if (loaded != null) PerformanceRecorder.increment(PerfCounter.ArtworkLoaded)
        bitmap = loaded?.asImageBitmap()
    }
    return bitmap
}
