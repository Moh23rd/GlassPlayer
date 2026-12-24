package dev.moh23rd.glassplayer.playback

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.ListeningExecutorService
import com.google.common.util.concurrent.MoreExecutors
import dev.moh23rd.glassplayer.artwork.ArtworkLoader
import java.util.concurrent.Callable
import java.util.concurrent.Executors

/**
 * Album art for the media session. Each MediaItem's artworkUri is its audio
 * file's content URI, so media3 asks this loader for the cover when it builds
 * the notification and the lock screen metadata. It uses the same artwork
 * sources as the screens (embedded cover, folder cover, local artist image)
 * and decodes at a notification-friendly size. Both use the same [BitmapLoader]
 * on the session.
 *
 * The work runs on one background thread; the caller gets a future, so the
 * player and the notification never block on file reads.
 */
@OptIn(UnstableApi::class)
class TrackArtworkLoader(context: Context) : BitmapLoader {
    private val appContext = context.applicationContext
    private val executor: ListeningExecutorService = MoreExecutors.listeningDecorator(
        Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "glass-artwork").apply { isDaemon = true }
        },
    )

    override fun supportsMimeType(mimeType: String): Boolean = Util.isBitmapFactorySupportedMimeType(mimeType)

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> = submit {
        BitmapFactory.decodeByteArray(data, 0, data.size) ?: error("Cannot decode the artwork")
    }

    /** Reads the cover for the audio file at [uri], from the same sources as the screens. */
    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> = submit {
        ArtworkLoader.loadBitmapForUri(appContext, uri.toString(), 512)
            ?: error("The song has no usable artwork")
    }

    /** Stops the worker thread. Called when the service is destroyed. */
    fun release() {
        executor.shutdownNow()
    }

    private fun submit(work: () -> Bitmap): ListenableFuture<Bitmap> =
        executor.submit(Callable { work() })
}
