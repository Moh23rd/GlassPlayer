package app.nacre.player.ui

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import app.nacre.player.R

/** English UI text to the string resource that holds its translation. Generated from the UI text; do not edit by hand. */
internal val uiTextIds: Map<String, Int> = mapOf(
    "1 album" to R.string.ui_0001,
    "1 folder" to R.string.ui_0002,
    "1 hour" to R.string.ui_0003,
    "1 play" to R.string.ui_0004,
    "1 song" to R.string.ui_0005,
    "A local music player for the audio files on this phone. Playlists, likes, lyrics, stats and settings stay on the device." to R.string.ui_0006,
    "About" to R.string.ui_0007,
    "About Nacre" to R.string.ui_0008,
    "Accent colour" to R.string.ui_0009,
    "Active" to R.string.ui_0010,
    "Add audio files to your phone to fill the library." to R.string.ui_0011,
    "Add audio files to your phone, then pull to refresh the library." to R.string.ui_0012,
    "Add to Liked Songs" to R.string.ui_0013,
    "Add to playlist" to R.string.ui_0014,
    "Add to queue" to R.string.ui_0015,
    "Album" to R.string.ui_0016,
    "Album not found" to R.string.ui_0017,
    "Albums" to R.string.ui_0018,
    "Albums for You" to R.string.ui_0019,
    "All your songs, shuffled" to R.string.ui_0020,
    "Allow access" to R.string.ui_0021,
    "Allow access to audio files so Nacre can build your library on this phone." to R.string.ui_0022,
    "Appearance" to R.string.ui_0023,
    "Artist not found" to R.string.ui_0024,
    "Artists" to R.string.ui_0025,
    "Audio output" to R.string.ui_0026,
    "Blend the end of one song into the next" to R.string.ui_0027,
    "Blue" to R.string.ui_0028,
    "Browse by Genre" to R.string.ui_0029,
    "Builds Top Songs and Recently Played" to R.string.ui_0030,
    "Change photo" to R.string.ui_0031,
    "Changelog" to R.string.ui_0032,
    "Check the spelling or try a different word." to R.string.ui_0033,
    "Choose the language for the app. System default follows your phone." to R.string.ui_0034,
    "Clear" to R.string.ui_0035,
    "Create" to R.string.ui_0036,
    "Created by you" to R.string.ui_0037,
    "Crossfade" to R.string.ui_0038,
    "Daily Mix" to R.string.ui_0039,
    "Dark" to R.string.ui_0040,
    "Delete playlist" to R.string.ui_0041,
    "Edit the smart playlist to widen its rules." to R.string.ui_0042,
    "End of current song" to R.string.ui_0043,
    "Explore" to R.string.ui_0044,
    "Fade the volume out before the timer pauses" to R.string.ui_0045,
    "Favorite Artists" to R.string.ui_0046,
    "Find your music" to R.string.ui_0047,
    "Folders" to R.string.ui_0048,
    "Follow the phone" to R.string.ui_0049,
    "Fresh picks every day" to R.string.ui_0050,
    "Genres" to R.string.ui_0051,
    "Go to album" to R.string.ui_0052,
    "Go to artist" to R.string.ui_0053,
    "Green" to R.string.ui_0054,
    "Hidden folders" to R.string.ui_0055,
    "Highlights, switches and the tab bar" to R.string.ui_0056,
    "Home" to R.string.ui_0057,
    "Icons from Phosphor Icons (MIT licence)." to R.string.ui_0058,
    "It may have been deleted." to R.string.ui_0059,
    "It may have been moved or removed from your library." to R.string.ui_0060,
    "Jump over quiet parts" to R.string.ui_0061,
    "Keep screen awake" to R.string.ui_0062,
    "Keep the played songs in the queue" to R.string.ui_0063,
    "Language" to R.string.ui_0064,
    "Library" to R.string.ui_0065,
    "Light" to R.string.ui_0066,
    "Like songs or play some music and the mix fills up." to R.string.ui_0067,
    "Liked" to R.string.ui_0068,
    "Liked Songs" to R.string.ui_0069,
    "Liked songs, shuffled" to R.string.ui_0070,
    "Liked Station" to R.string.ui_0071,
    "Listening stats" to R.string.ui_0072,
    "Loading lyrics…" to R.string.ui_0073,
    "Local Library" to R.string.ui_0074,
    "Looking for audio files on this phone." to R.string.ui_0075,
    "Looking for audio outputs…" to R.string.ui_0076,
    "Made For You" to R.string.ui_0077,
    "Made for You" to R.string.ui_0078,
    "New playlist" to R.string.ui_0079,
    "No audio outputs found." to R.string.ui_0080,
    "No folders in your library yet." to R.string.ui_0081,
    "No liked songs yet" to R.string.ui_0082,
    "No lyrics for this song" to R.string.ui_0083,
    "No music yet" to R.string.ui_0084,
    "No network access" to R.string.ui_0085,
    "No playlists yet" to R.string.ui_0086,
    "No songs match" to R.string.ui_0087,
    "No songs match the rules" to R.string.ui_0088,
    "No songs yet" to R.string.ui_0089,
    "Nothing in this mix yet" to R.string.ui_0090,
    "Nothing played yet" to R.string.ui_0091,
    "NOW PLAYING" to R.string.ui_0092,
    "Off" to R.string.ui_0093,
    "Offline only" to R.string.ui_0094,
    "On" to R.string.ui_0095,
    "Open a song's menu and choose Add to playlist." to R.string.ui_0096,
    "Open-source licences" to R.string.ui_0097,
    "Opus" to R.string.ui_0098,
    "Orange" to R.string.ui_0099,
    "Pick where the music plays." to R.string.ui_0100,
    "Pink" to R.string.ui_0101,
    "Play" to R.string.ui_0102,
    "Play a song and it shows up in this list." to R.string.ui_0103,
    "Play and pause fade" to R.string.ui_0104,
    "Play next" to R.string.ui_0105,
    "Play songs to build your chart" to R.string.ui_0106,
    "Playback" to R.string.ui_0107,
    "Playback speed" to R.string.ui_0108,
    "Playback tools" to R.string.ui_0109,
    "PLAYING · SHUFFLED" to R.string.ui_0110,
    "Playlist name" to R.string.ui_0111,
    "Playlist not found" to R.string.ui_0112,
    "Playlists" to R.string.ui_0113,
    "Purple" to R.string.ui_0114,
    "Queue" to R.string.ui_0115,
    "Reading your library…" to R.string.ui_0116,
    "Recent Searches" to R.string.ui_0117,
    "Recently Added" to R.string.ui_0118,
    "Recently Played" to R.string.ui_0119,
    "Red" to R.string.ui_0120,
    "Refresh library" to R.string.ui_0121,
    "Remove from Liked Songs" to R.string.ui_0122,
    "Remove photo" to R.string.ui_0123,
    "Search by song, artist, album, genre or playlist." to R.string.ui_0124,
    "Search in album" to R.string.ui_0125,
    "Search in playlist" to R.string.ui_0126,
    "Settings" to R.string.ui_0127,
    "Shuffle" to R.string.ui_0128,
    "Shuffle album" to R.string.ui_0129,
    "Shuffle stays on after restart" to R.string.ui_0130,
    "Skip silence" to R.string.ui_0131,
    "Sleep fade" to R.string.ui_0132,
    "Sleep timer" to R.string.ui_0133,
    "Smart playlist not found" to R.string.ui_0134,
    "Smart Playlists" to R.string.ui_0135,
    "Songs" to R.string.ui_0136,
    "Songs in a hidden folder do not show in your library." to R.string.ui_0137,
    "Songs you play show up here" to R.string.ui_0138,
    "Songs, artists, albums, playlists" to R.string.ui_0139,
    "Stations for You" to R.string.ui_0140,
    "System" to R.string.ui_0141,
    "System default" to R.string.ui_0142,
    "Tap the heart on a song and it lands here." to R.string.ui_0143,
    "Teal" to R.string.ui_0144,
    "Theme" to R.string.ui_0145,
    "This phone" to R.string.ui_0146,
    "Top Picks" to R.string.ui_0147,
    "Top Songs" to R.string.ui_0148,
    "Try another search in this album." to R.string.ui_0149,
    "Try another search in this playlist." to R.string.ui_0150,
    "Turn off timer" to R.string.ui_0151,
    "Unknown album" to R.string.ui_0152,
    "Unknown artist" to R.string.ui_0153,
    "Unknown genre" to R.string.ui_0154,
    "While music plays" to R.string.ui_0155,
    "You can turn on music access in Android Settings › Apps › Nacre › Permissions." to R.string.ui_0156,
    "Your likes and plays" to R.string.ui_0157,
    "Your Mix" to R.string.ui_0158,
    "Your most played" to R.string.ui_0159,
    "Your music, offline" to R.string.ui_0160,
    "Your Station" to R.string.ui_0161,
)

/** Count phrases: English pattern to the resource of the matching "%d ..." template. */
internal val uiCountPatterns: List<Pair<Regex, Int>> = listOf(
    Regex("^(\\d+) songs$") to R.string.ui_t_songs,
    Regex("^(\\d+) albums$") to R.string.ui_t_albums,
    Regex("^(\\d+) folders$") to R.string.ui_t_folders,
    Regex("^(\\d+) artists$") to R.string.ui_t_artists,
    Regex("^(\\d+) plays$") to R.string.ui_t_plays,
    Regex("^(\\d+) minutes$") to R.string.ui_t_minutes,
    Regex("^(\\d+) min$") to R.string.ui_t_min,
)

/**
 * Shows [text] in the language picked in Settings. Text that is not in the
 * generated map stays as written; "a · b" details translate each part, and
 * count phrases ("12 songs") use the translated "%d songs" template.
 */
@Composable
internal fun localizedText(text: String): String {
    val context = LocalContext.current
    val config = LocalConfiguration.current
    if (text.isEmpty()) return text
    return remember(text, config) { translateUiText(context, text) }
}

private fun translateUiText(context: Context, text: String): String {
    uiTextIds[text]?.let { id -> return runCatching { context.getString(id) }.getOrDefault(text) }
    if (" \u00b7 " in text) {
        val parts = text.split(" \u00b7 ")
        val translated = parts.map { part -> translateUiText(context, part) }
        if (translated != parts) return translated.joinToString(" \u00b7 ")
    }
    for ((pattern, id) in uiCountPatterns) {
        val match = pattern.matchEntire(text) ?: continue
        val count = match.groupValues.getOrNull(1)?.toLongOrNull() ?: continue
        return runCatching { context.getString(id, count) }.getOrDefault(text)
    }
    return text
}
