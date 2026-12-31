package app.phonokeep.player.library

import android.content.ContentResolver
import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.core.net.toUri

/**
 * Watches MediaStore for song changes. [onSongsChanged] runs on the main thread
 * when a song is added, removed or changed on any storage volume. Notices for
 * pictures, videos and downloads are left out.
 */
class LibraryWatcher(context: Context, private val onSongsChanged: () -> Unit) {
    private val resolver: ContentResolver = context.applicationContext.contentResolver
    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean, uri: Uri?) {
            if (isAudioChange(uri?.toString())) onSongsChanged()
        }
    }
    private var watching = false

    /** Starts watching. Calling it again while started does nothing. */
    fun start() {
        if (watching) return
        watching = true
        // The whole MediaStore: one registration covers internal storage, memory
        // cards and cards that are mounted while the app is open.
        runCatching { resolver.registerContentObserver(MEDIA_STORE_URI, true, observer) }
    }

    /** Stops watching. Calling it when not started does nothing. */
    fun stop() {
        if (!watching) return
        watching = false
        runCatching { resolver.unregisterContentObserver(observer) }
    }

    companion object {
        /** The root of every MediaStore collection. */
        val MEDIA_STORE_URI: Uri = "content://media".toUri()
    }
}
