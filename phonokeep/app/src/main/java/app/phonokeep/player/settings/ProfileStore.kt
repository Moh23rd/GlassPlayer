package app.phonokeep.player.settings

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.phonokeep.player.library.writeSquarePhoto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * The listener's local profile: a name and an optional photo. Both stay on the
 * phone and can be changed at any time from the Library header and Settings.
 * [name] and [version] are Compose state, so every header and avatar updates
 * as soon as the profile changes.
 */
object ProfileStore {
    private const val PREFS = "phonokeep_profile"
    private const val KEY_NAME = "name"
    private const val DIR = "profile"
    private const val FILE = "avatar.jpg"
    private const val MAX_NAME = 40
    private const val MAX_SIDE = 768

    /** Goes up by one when the photo is saved or removed, so open pages load it again. */
    var version by mutableIntStateOf(0)
        private set

    /** The listener's name, or "" when none is set. */
    var name by mutableStateOf("")
        private set

    /** Reads the saved name. Call once when the app starts. */
    fun load(context: Context) {
        name = sanitize(prefs(context).getString(KEY_NAME, "").orEmpty())
    }

    /** Saves the trimmed name (at most [MAX_NAME] characters); an empty name clears it. */
    fun setName(context: Context, raw: String) {
        val clean = sanitize(raw)
        if (clean == name) return
        name = clean
        prefs(context).edit().apply {
            if (clean.isEmpty()) remove(KEY_NAME) else putString(KEY_NAME, clean)
        }.apply()
    }

    /** The saved profile photo file, or null when none is set. */
    fun photoFile(context: Context): File? {
        val file = File(File(context.filesDir, DIR), FILE)
        return file.takeIf { it.isFile }
    }

    /** True when the listener picked a profile photo. */
    fun hasPhoto(context: Context): Boolean = photoFile(context) != null

    /** Copies the picture at [uri] into the profile photo. Returns true when it was saved. */
    suspend fun savePhoto(context: Context, uri: Uri): Boolean {
        val app = context.applicationContext
        val dir = File(app.filesDir, DIR).apply { mkdirs() }
        val ok = withContext(Dispatchers.IO) {
            runCatching { writeSquarePhoto(app.contentResolver, uri, File(dir, FILE), MAX_SIDE) }.getOrDefault(false)
        }
        if (ok) version++
        return ok
    }

    /** Removes the profile photo; the avatar falls back to the default silhouette. */
    fun removePhoto(context: Context) {
        val file = File(File(context.filesDir, DIR), FILE)
        if (file.exists() && file.delete()) version++
    }

    private fun sanitize(raw: String): String =
        raw.trim().replace(Regex("\\s+"), " ").take(MAX_NAME)

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
