package app.phonokeep.player.settings

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * The songs the listener liked (hearted). They are saved in the app settings,
 * so the hearts come back after a restart, and the Favor liked songs shuffle
 * rule uses [ids]. The Library tab's Liked section lists them.
 *
 * [ids] is Compose state, so every heart on screen updates as soon as one is
 * tapped.
 */
object LikedStore {
    /** Ids of the liked songs. */
    var ids: Set<Long> by mutableStateOf(emptySet())
        private set

    /** Reads the saved liked songs. Call once when the app starts. */
    fun load(context: Context) {
        ids = AppSettings.likedTrackIds(context)
    }

    /** Whether the song with [trackId] is liked. */
    fun isLiked(trackId: Long): Boolean = trackId in ids

    /** Hearts or unhearts [trackId] and saves the change. */
    fun toggle(context: Context, trackId: Long) {
        setLiked(context, trackId, trackId !in ids)
    }

    /** Replaces every liked song id (after a backup restore) and saves the set. */
    fun replaceAll(context: Context, newIds: Set<Long>) {
        ids = newIds
        AppSettings.setLikedTrackIds(context, newIds)
    }

    /** Hearts ([liked] true) or unhearts [trackId] and saves the change. */
    fun setLiked(context: Context, trackId: Long, liked: Boolean) {
        val updated = if (liked) ids + trackId else ids - trackId
        if (updated == ids) return
        ids = updated
        AppSettings.setLikedTrackIds(context, updated)
    }

    /** Hearts ([liked] true) or unhearts every song in [trackIds] and saves the change once. */
    fun setLiked(context: Context, trackIds: Collection<Long>, liked: Boolean) {
        if (trackIds.isEmpty()) return
        val updated = if (liked) ids + trackIds else ids - trackIds.toSet()
        if (updated == ids) return
        ids = updated
        AppSettings.setLikedTrackIds(context, updated)
    }
}
