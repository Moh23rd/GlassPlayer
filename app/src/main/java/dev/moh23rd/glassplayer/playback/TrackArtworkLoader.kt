package dev.moh23rd.glassplayer.playback

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.ListeningExecutorService
import com.google.common.util.concurrent.MoreExecutors
import java.util.concurrent.Callable
import java.util.concurrent.Executors

/**
 * Album art for the media session, read from the picture embedded in the
 * audio file. Each MediaItem's artworkUri is its audio file's content URI, so
 * media3 asks this loader for the cover when it builds the notification and
 * the lock screen metadata. Both use the same [BitmapLoader] on the session.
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

    /** Reads the picture embedded in the audio file at [uri]. */
    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> = submit {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(appContext, uri)
            val picture = retriever.embeddedPicture ?: error("The audio file has no embedded picture")
            BitmapFactory.decodeByteArray(picture, 0, picture.size) ?: error("Cannot decode the embedded picture")
        } finally {
            runCatching { retriever.release() }
        }
    }

    /** Stops the worker thread. Called when the service is destroyed. */
    fun release() {
        executor.shutdownNow()
    }

    private fun submit(work: () -> Bitmap): ListenableFuture<Bitmap> =
        executor.submit(Callable { work() })
}
