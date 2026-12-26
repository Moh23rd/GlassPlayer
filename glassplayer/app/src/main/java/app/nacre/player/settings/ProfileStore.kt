package app.nacre.player.settings

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/** The listener's saved photo: its file path, and a stamp that changes when the photo is replaced. */
data class ProfilePhoto(val path: String, val stamp: Long)

/**
 * The listener's profile: a display name and a circle photo, kept on the phone
 * only. Settings → Profile edits them; the profile avatar in the tab headers
 * shows the photo or the first letter of the name.
 */
object ProfileStore {
    private const val PREFS = "nacre_profile"
    private const val KEY_NAME = "name"

    /** The name shown before the listener picks one, and when the field is left blank. */
    private const val DEFAULT_NAME = "You"

    private const val AVATAR_FILE = "profile_avatar.jpg"
    private const val AVATAR_MAX_PX = 640

    private val NoPhoto = ProfilePhoto("", 0L)

    /** The saved name. */
    var nameState by mutableStateOf(DEFAULT_NAME)
        private set

    /** The saved photo; an empty path when there is none. */
    var photoState by mutableStateOf(NoPhoto)
        private set

    /** Reads the saved name and notes whether the photo file exists. */
    fun load(context: Context) {
        val prefs = prefs(context)
        nameState = prefs.getString(KEY_NAME, null)?.trim().orEmpty().ifEmpty { DEFAULT_NAME }
        val file = photoFile(context)
        photoState = if (file.exists()) ProfilePhoto(file.absolutePath, file.lastModified()) else NoPhoto
    }

    /** The name to show: the saved name, or [DEFAULT_NAME] when it is blank. */
    fun displayName(): String = nameState.trim().ifEmpty { DEFAULT_NAME }

    /** The first letter of the name, for the avatar when there is no photo. */
    fun initial(): String = displayName().take(1).uppercase()

    /** Saves [name]. A blank name falls back to [DEFAULT_NAME]. */
    fun saveName(context: Context, name: String) {
        val clean = name.trim().ifEmpty { DEFAULT_NAME }
        nameState = clean
        prefs(context).edit().putString(KEY_NAME, clean).apply()
    }

    /** The file the profile photo is saved in. */
    fun photoFile(context: Context): File = File(context.applicationContext.filesDir, AVATAR_FILE)

    /** Notes the photo file that [importPhoto] wrote, so every avatar reloads. */
    fun refreshPhoto(context: Context) {
        val file = photoFile(context)
        photoState = if (file.exists()) {
            ProfilePhoto(file.absolutePath, System.currentTimeMillis())
        } else {
            NoPhoto
        }
    }

    /** Removes the saved photo. The avatar falls back to the name's initial. */
    fun removePhoto(context: Context) {
        photoFile(context).delete()
        photoState = NoPhoto
    }

    /**
     * Copies the image at [uri] into the profile photo file: centre-cropped to
     * a square and scaled down to [AVATAR_MAX_PX] pixels, so the avatar stays
     * small and sharp. Returns true on success. Call [refreshPhoto] on the main
     * thread after this returns true.
     */
    suspend fun importPhoto(context: Context, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val width = bounds.outWidth
            val height = bounds.outHeight
            if (width <= 0 || height <= 0) return@runCatching false

            var sample = 1
            while (width / (sample * 2) >= AVATAR_MAX_PX && height / (sample * 2) >= AVATAR_MAX_PX) sample *= 2
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
                ?: return@runCatching false

            val side = minOf(decoded.width, decoded.height)
            val square = if (decoded.width == decoded.height) {
                decoded
            } else {
                Bitmap.createBitmap(
                    decoded,
                    (decoded.width - side) / 2,
                    (decoded.height - side) / 2,
                    side,
                    side,
                ).also { if (it !== decoded) decoded.recycle() }
            }
            val target = if (side > AVATAR_MAX_PX) {
                Bitmap.createScaledBitmap(square, AVATAR_MAX_PX, AVATAR_MAX_PX, true)
                    .also { if (it !== square) square.recycle() }
            } else {
                square
            }

            val temp = File(context.applicationContext.filesDir, "$AVATAR_FILE.tmp")
            val wrote = FileOutputStream(temp).use { out ->
                target.compress(Bitmap.CompressFormat.JPEG, 90, out)
            }
            target.recycle()
            if (!wrote) {
                temp.delete()
                return@runCatching false
            }
            val file = photoFile(context)
            if (file.exists()) file.delete()
            if (!temp.renameTo(file)) {
                temp.copyTo(file, overwrite = true)
                temp.delete()
            }
            file.exists()
        }.getOrDefault(false)
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
