package dev.moh23rd.glassplayer

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import dev.moh23rd.glassplayer.player.PlayerController
import dev.moh23rd.glassplayer.ui.LibraryScreen
import dev.moh23rd.glassplayer.ui.NowPlayingScreen
import dev.supergooey.materialglass.ui.theme.SharedTheme

class MainActivity : ComponentActivity() {
    private var controller: PlayerController? = null

    // Foreground playback only: pause as soon as the app is no longer in front.
    override fun onPause() {
        super.onPause()
        controller?.pause()
    }

    override fun onDestroy() {
        controller?.release()
        controller = null
        super.onDestroy()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SharedTheme {
                val player = remember {
                    PlayerController(applicationContext).also { controller = it }
                }
                var showNowPlaying by rememberSaveable { mutableStateOf(false) }

                BackHandler(enabled = showNowPlaying) { showNowPlaying = false }

                if (showNowPlaying && player.currentTrack != null) {
                    NowPlayingScreen(
                        controller = player,
                        onBack = { showNowPlaying = false },
                    )
                } else {
                    LibraryScreen(
                        controller = player,
                        onOpenNowPlaying = { showNowPlaying = true },
                    )
                }
            }
        }
    }
}
