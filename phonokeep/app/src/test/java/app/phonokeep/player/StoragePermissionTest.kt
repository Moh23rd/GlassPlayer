package app.phonokeep.player

import android.Manifest
import app.phonokeep.player.library.MediaStoreSource
import org.junit.Assert.assertEquals
import org.junit.Test

/** Which storage permission the app asks for to read songs, by Android version. */
class StoragePermissionTest {
    @Test
    fun androidTwelveAndOlderAskForStoragePermission() {
        for (sdk in 29..32) {
            assertEquals("SDK $sdk", Manifest.permission.READ_EXTERNAL_STORAGE, MediaStoreSource.audioPermissionFor(sdk))
        }
    }

    @Test
    fun androidThirteenAndNewerAskForAudioPermission() {
        for (sdk in 33..37) {
            assertEquals("SDK $sdk", Manifest.permission.READ_MEDIA_AUDIO, MediaStoreSource.audioPermissionFor(sdk))
        }
    }
}
