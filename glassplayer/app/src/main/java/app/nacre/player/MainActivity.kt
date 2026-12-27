package app.nacre.player

import android.content.ComponentName
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import app.nacre.player.bookmarks.BookmarkStore
import app.nacre.player.info.ExperimentalStore
import app.nacre.player.library.ArtCache
import app.nacre.player.lyrics.ImportedLyricsStore
import app.nacre.player.playback.LoudnessAnalysis
import app.nacre.player.playback.PlaybackService
import app.nacre.player.player.PlayerController
import app.nacre.player.playlist.PlaylistStore
import app.nacre.player.settings.AppSettings
import app.nacre.player.settings.LikedStore
import app.nacre.player.settings.LoudnessStore
import app.nacre.player.stats.StatsStore
import app.nacre.player.ui.CodaApp
import app.nacre.player.ui.CodaIcon
import app.nacre.player.ui.CodaIcons
import app.nacre.player.ui.theme.CodaTheme

/**
 * The one screen of the app. It connects to the playback service, loads the
 * saved feature data, and shows [CodaApp] on top of the local media library.
 */
class MainActivity : ComponentActivity() {
    private var controller: PlayerController? = null
    private val playerState = mutableStateOf<PlayerController?>(null)
    private var connect: ListenableFuture<MediaController>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
        )
        window.isNavigationBarContrastEnforced = false
        // Draw into the display cutout too, so no screen is clipped by it.
        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }

        // Load the saved feature data the pages read.
        AppSettings.load(applicationContext)
        ExperimentalStore.load(applicationContext)
        ArtCache.configure(applicationContext)
        LikedStore.load(applicationContext)
        PlaylistStore.load(applicationContext)
        LoudnessStore.load(applicationContext)
        LoudnessAnalysis.setChargingWatch(applicationContext, AppSettings.analyzeWhileCharging(applicationContext))
        StatsStore.load(applicationContext)
        BookmarkStore.load(applicationContext)
        ImportedLyricsStore.ensureLoaded(applicationContext)

        // Connect to the playback service's MediaSession. The service owns the
        // player, so music keeps playing when this screen goes away.
        val token = SessionToken(applicationContext, ComponentName(applicationContext, PlaybackService::class.java))
        val future = MediaController.Builder(applicationContext, token).buildAsync()
        connect = future
        future.addListener(
            {
                if (isDestroyed) return@addListener
                runCatching { future.get() }.onSuccess { mediaController ->
                    val player = PlayerController(mediaController, applicationContext)
                    controller = player
                    playerState.value = player
                }
            },
            ContextCompat.getMainExecutor(applicationContext),
        )

        setContent {
            CodaTheme {
                val player = playerState.value
                if (player == null) {
                    Box(
                        modifier = Modifier.fillMaxSize().background(CodaTheme.colors.background),
                        contentAlignment = Alignment.Center,
                    ) {
                        CodaIcon(CodaIcons.MusicNote, CodaTheme.colors.textTertiary, size = 56.dp)
                    }
                } else {
                    CodaApp(player)
                }
            }
        }
    }

    override fun onDestroy() {
        playerState.value = null
        connect?.cancel(true)
        connect = null
        controller?.release()
        controller = null
        super.onDestroy()
    }
}
