package app.phonokeep.player.playlist

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.phonokeep.player.data.Track
import app.phonokeep.player.library.LibraryCache
import app.phonokeep.player.playback.EqualizerSettings
import app.phonokeep.player.settings.AppSettings
import java.util.UUID

/**
 * The saved playlists and smart playlists.
 *
 * Both lists are Compose state, so every playlist card, detail screen and
 * search result updates as soon as one changes. The lists are saved as text
 * in the app settings ([encodePlaylists], [encodeSmartPlaylists]).
 *
 * Regular playlists also keep their M3U8 copy up to date: when a playlist has
 * a linked file in Download/Phonokeep, or "Sync M3U8 files" is on in
 * Settings, every change (tracks, order, name) rewrites that file.
 */
object PlaylistStore {
    /** The regular playlists, in the order they show in the Playlists section. */
    var playlists: List<Playlist> by mutableStateOf(emptyList())
        private set

    /** The smart playlists, shown after the regular ones. */
    var smartPlaylists: List<SmartPlaylist> by mutableStateOf(emptyList())
        private set

    /** Reads the saved playlists. Call once when the app starts. */
    fun load(context: Context) {
        val savedRegular = decodePlaylists(AppSettings.playlistsText(context)).distinctBy { it.id }
        val savedSmart = decodeSmartPlaylists(AppSettings.smartPlaylistsText(context)).distinctBy { it.id }
        val (regular, smart) = repairDuplicateNames(savedRegular, savedSmart)
        playlists = regular
        smartPlaylists = smart
        if (regular != savedRegular) AppSettings.setPlaylistsText(context, encodePlaylists(regular))
        if (smart != savedSmart) AppSettings.setSmartPlaylistsText(context, encodeSmartPlaylists(smart))
    }

    private fun newId(prefix: String): String = prefix + UUID.randomUUID().toString().take(8)

    private fun allNames(): List<String> = playlists.map { it.name } + smartPlaylists.map { it.name }

    /** Makes every playlist name unique across regular and smart playlists, keeping their order. */
    private fun repairDuplicateNames(
        regular: List<Playlist>,
        smart: List<SmartPlaylist>,
    ): Pair<List<Playlist>, List<SmartPlaylist>> {
        val used = ArrayList<String>(regular.size + smart.size)
        val fixedRegular = regular.map { playlist ->
            val name = uniquePlaylistName(playlist.name, used)
            used += name
            if (name == playlist.name) playlist else playlist.copy(name = name)
        }
        val fixedSmart = smart.map { playlist ->
            val name = uniquePlaylistName(playlist.name, used)
            used += name
            if (name == playlist.name) playlist else playlist.copy(name = name)
        }
        return fixedRegular to fixedSmart
    }

    /** Replaces every regular and smart playlist (after a backup restore) and saves both lists. */
    fun replaceAll(context: Context, regular: List<Playlist>, smart: List<SmartPlaylist>) {
        val (fixedRegular, fixedSmart) = repairDuplicateNames(regular.distinctBy { it.id }, smart.distinctBy { it.id })
        playlists = fixedRegular
        smartPlaylists = fixedSmart
        AppSettings.setPlaylistsText(context, encodePlaylists(fixedRegular))
        AppSettings.setSmartPlaylistsText(context, encodeSmartPlaylists(fixedSmart))
        // Restored playlists keep their linked M3U8 URI, so refresh those files too.
        fixedRegular.filter { it.m3uUri.isNotEmpty() }.forEach { syncM3u(context, it.id) }
    }

    private fun savePlaylists(context: Context, updated: List<Playlist>) {
        playlists = updated
        AppSettings.setPlaylistsText(context, encodePlaylists(updated))
    }

    private fun saveSmart(context: Context, updated: List<SmartPlaylist>) {
        smartPlaylists = updated
        AppSettings.setSmartPlaylistsText(context, encodeSmartPlaylists(updated))
    }

    // --- Regular playlists ------------------------------------------------------------

    /** Creates a playlist with a free name (and optional songs) and returns it. */
    fun create(context: Context, name: String, trackIds: List<Long> = emptyList()): Playlist {
        val now = System.currentTimeMillis()
        val created = newPlaylist(newId("p-"), uniquePlaylistName(name, allNames()), now, trackIds)
        savePlaylists(context, playlists + created)
        syncM3u(context, created.id)
        return created
    }

    /** Renames a playlist (keeping all playlist names unique) and refreshes its M3U8 copy. */
    fun rename(context: Context, id: String, name: String) {
        playlists.firstOrNull { it.id == id } ?: return
        val others = playlists.filter { it.id != id }.map { it.name } + smartPlaylists.map { it.name }
        val clean = uniquePlaylistName(name, others)
        val updated = renamePlaylist(playlists, id, clean, System.currentTimeMillis())
        if (updated === playlists) return
        savePlaylists(context, updated)
        syncM3u(context, id)
    }

    /** Deletes a playlist and its linked M3U8 file. */
    fun delete(context: Context, id: String) {
        val existing = playlists.firstOrNull { it.id == id } ?: return
        savePlaylists(context, deletePlaylist(playlists, id))
        if (existing.m3uUri.isNotEmpty()) M3uFiles.delete(context, existing.m3uUri)
    }

    /** Appends [tracks] that the playlist does not have yet; returns how many were added. */
    fun addTracks(context: Context, id: String, tracks: List<Track>): Int =
        addTrackIds(context, id, tracks.map { it.id })

    /** Appends song ids that the playlist does not have yet; returns how many were added. */
    fun addTrackIds(context: Context, id: String, trackIds: List<Long>): Int {
        val before = playlists.firstOrNull { it.id == id }?.trackIds?.size ?: return 0
        val updated = addTracksToPlaylist(playlists, id, trackIds, System.currentTimeMillis())
        if (updated === playlists) return 0
        savePlaylists(context, updated)
        syncM3u(context, id)
        val after = playlists.firstOrNull { it.id == id }?.trackIds?.size ?: before
        return after - before
    }

    /** Removes the song at [index] and refreshes the M3U8 copy. */
    fun removeAt(context: Context, id: String, index: Int) {
        val updated = removeTrackAt(playlists, id, index, System.currentTimeMillis())
        if (updated === playlists) return
        savePlaylists(context, updated)
        syncM3u(context, id)
    }

    /** Removes every listed song and refreshes the M3U8 copy. */
    fun removeTracks(context: Context, id: String, trackIds: Set<Long>) {
        val updated = removeTracksFromPlaylist(playlists, id, trackIds, System.currentTimeMillis())
        if (updated === playlists) return
        savePlaylists(context, updated)
        syncM3u(context, id)
    }

    /** Moves a song to another place in the playlist and refreshes the M3U8 copy. */
    fun moveTrack(context: Context, id: String, from: Int, to: Int) {
        val updated = moveTrackInPlaylist(playlists, id, from, to, System.currentTimeMillis())
        if (updated === playlists) return
        savePlaylists(context, updated)
        syncM3u(context, id)
    }

    /** Moves a song next to a visible neighbour and refreshes the M3U8 copy. */
    fun moveTrackNextTo(context: Context, id: String, trackId: Long, neighborId: Long) {
        val updated = moveTrackNextToNeighbor(playlists, id, trackId, neighborId, System.currentTimeMillis())
        if (updated === playlists) return
        savePlaylists(context, updated)
        syncM3u(context, id)
    }

    /** Saves a changed playlist (cover colour, equaliser) and refreshes its M3U8 copy. */
    fun update(context: Context, playlist: Playlist) {
        val updated = updatePlaylist(playlists, playlist, System.currentTimeMillis())
        if (updated === playlists) return
        savePlaylists(context, updated)
        syncM3u(context, playlist.id)
    }

    /** Sets or clears the playlist's cover colour. */
    fun setCoverColor(context: Context, id: String, color: Int?) {
        val existing = playlists.firstOrNull { it.id == id } ?: return
        if (existing.coverColor == color) return
        update(context, existing.copy(coverColor = color))
    }

    /** Sets or clears the playlist's own equaliser (null means use the app equaliser). */
    fun setEq(context: Context, id: String, eq: EqualizerSettings?) {
        val existing = playlists.firstOrNull { it.id == id } ?: return
        if (existing.eq == eq) return
        update(context, existing.copy(eq = eq))
    }

    // --- Smart playlists -----------------------------------------------------------------

    /** Creates a smart playlist with a free name and returns it. */
    fun createSmart(context: Context, name: String, rules: SmartRules): SmartPlaylist {
        val now = System.currentTimeMillis()
        val created = newSmartPlaylist(newId("s-"), uniquePlaylistName(name, allNames()), rules, now)
        saveSmart(context, smartPlaylists + created)
        return created
    }

    /** Renames a smart playlist (keeping all playlist names unique). */
    fun renameSmart(context: Context, id: String, name: String) {
        smartPlaylists.firstOrNull { it.id == id } ?: return
        val others = playlists.map { it.name } + smartPlaylists.filter { it.id != id }.map { it.name }
        val clean = uniquePlaylistName(name, others)
        val updated = renameSmartPlaylist(smartPlaylists, id, clean, System.currentTimeMillis())
        if (updated === smartPlaylists) return
        saveSmart(context, updated)
    }

    /** Replaces a smart playlist's rules. */
    fun updateSmartRules(context: Context, id: String, rules: SmartRules) {
        val updated = updateSmartRules(smartPlaylists, id, rules, System.currentTimeMillis())
        if (updated === smartPlaylists) return
        saveSmart(context, updated)
    }

    /** Deletes a smart playlist. */
    fun deleteSmart(context: Context, id: String) {
        val updated = deleteSmartPlaylist(smartPlaylists, id)
        if (updated.size == smartPlaylists.size) return
        saveSmart(context, updated)
    }

    // --- M3U8 copies ---------------------------------------------------------------------

    /**
     * Writes the M3U8 copy for the playlist with [id] when it has a linked
     * file or "Sync M3U8 files" is on ([force] writes one either way) and
     * saves the file's URI. Uses the songs currently in [LibraryCache].
     */
    fun syncM3u(context: Context, id: String, force: Boolean = false) {
        val playlist = playlists.firstOrNull { it.id == id } ?: return
        if (!force && playlist.m3uUri.isEmpty() && !AppSettings.m3uSyncState) return
        // Before the library is loaded, an existing linked copy must not be
        // overwritten with an empty playlist.
        if (playlist.trackIds.isNotEmpty() && LibraryCache.tracks.isEmpty()) return
        val tracks = playlistTracks(playlist, LibraryCache.tracks)
        val uri = M3uFiles.write(context, playlist, tracks, playlist.m3uUri.ifEmpty { null }) ?: return
        if (uri == playlist.m3uUri) return
        savePlaylists(context, playlists.map { if (it.id == id) it.copy(m3uUri = uri) else it })
    }

    /** Writes an M3U8 copy of [id] now and returns its URI, or null when it failed. */
    fun exportM3u(context: Context, id: String): String? {
        val playlist = playlists.firstOrNull { it.id == id } ?: return null
        val tracks = playlistTracks(playlist, LibraryCache.tracks)
        val uri = M3uFiles.write(context, playlist, tracks, playlist.m3uUri.ifEmpty { null }) ?: return null
        if (uri != playlist.m3uUri) {
            savePlaylists(context, playlists.map { if (it.id == id) it.copy(m3uUri = uri) else it })
        }
        return uri
    }

    /** Writes M3U8 copies for every regular playlist (after "Sync M3U8 files" is turned on). */
    fun syncAll(context: Context) {
        if (LibraryCache.tracks.isEmpty()) return
        playlists.forEach { syncM3u(context, it.id, force = true) }
    }
}
