package app.nacre.player.library

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale

/**
 * Artist photos picked by the user on an artist page. Each photo is kept as a
 * square JPEG in the app's own files folder, named after the artist, so the
 * music files and their tags stay untouched. With no photo the artist page
 * shows the default art again.
 */
object ArtistPhotoStore {
    /** Goes up by one when a photo is saved or removed, so open pages load it again. */
    var version by mutableIntStateOf(0)
        private set

    private const val DIR = "artist_photos"
    private const val MAX_SIDE = 768

    /** The saved photo file of [artist], or null when the artist has none. */
    fun file(context: Context, artist: String): File? {
        val name = key(artist) ?: return null
        val file = File(File(context.filesDir, DIR), "$name.jpg")
        return file.takeIf { it.isFile }
    }

    /** True when the user picked a photo for [artist]. */
    fun hasPhoto(context: Context, artist: String): Boolean = file(context, artist) != null

    /** Copies the picture at [uri] into a square artist photo on a worker thread. Returns true when it was saved. */
    suspend fun save(context: Context, artist: String, uri: Uri): Boolean {
        val name = key(artist) ?: return false
        val app = context.applicationContext
        val dir = File(app.filesDir, DIR).apply { mkdirs() }
        val ok = withContext(Dispatchers.IO) {
            runCatching { writeSquare(app.contentResolver, uri, File(dir, "$name.jpg")) }.getOrDefault(false)
        }
        if (ok) version++
        return ok
    }

    /** Removes the picked photo of [artist]; the page falls back to the default art. */
    fun remove(context: Context, artist: String) {
        val name = key(artist) ?: return
        val file = File(File(context.filesDir, DIR), "$name.jpg")
        if (file.exists() && file.delete()) version++
    }

    private fun writeSquare(resolver: ContentResolver, uri: Uri, target: File): Boolean {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) } ?: return false
        val side = minOf(decoded.width, decoded.height)
        if (side <= 0) return false
        // The page shows the photo in a circle, so keep the centre square.
        val square = Bitmap.createBitmap(decoded, (decoded.width - side) / 2, (decoded.height - side) / 2, side, side)
        val saved = runCatching {
            FileOutputStream(target).use { out -> square.compress(Bitmap.CompressFormat.JPEG, 90, out) }
        }.getOrDefault(false)
        if (square !== decoded) square.recycle()
        decoded.recycle()
        if (!saved) target.delete()
        return saved
    }

    private fun key(artist: String): String? {
        val clean = artist.trim().lowercase(Locale.ROOT)
        if (clean.isEmpty()) return null
        val digest = MessageDigest.getInstance("SHA-256").digest(clean.toByteArray(Charsets.UTF_8))
        return digest.take(12).joinToString("") { "%02x".format(it) }
    }
}
