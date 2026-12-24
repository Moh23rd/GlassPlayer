package dev.moh23rd.glassplayer

import android.Manifest
import android.content.ComponentName
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.content.ContextCompat
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import dev.moh23rd.glassplayer.artwork.AppIcons
import dev.moh23rd.glassplayer.library.ArtCache
import dev.moh23rd.glassplayer.bookmarks.BookmarkStore
import dev.moh23rd.glassplayer.playback.LoudnessAnalysis
import dev.moh23rd.glassplayer.playback.PlaybackService
import dev.moh23rd.glassplayer.playlist.PlaylistStore
import dev.moh23rd.glassplayer.player.PlayerController
import dev.moh23rd.glassplayer.settings.AppSettings
import dev.moh23rd.glassplayer.settings.LikedStore
import dev.moh23rd.glassplayer.settings.LoudnessStore
import dev.moh23rd.glassplayer.stats.StatsStore
import dev.moh23rd.glassplayer.ui.AppShell
import dev.moh23rd.glassplayer.ux.UxHost
import dev.moh23rd.glassplayer.ux.UxSettingsStore
import dev.moh23rd.glassplayer.widget.WidgetSettingsStore
import dev.moh23rd.glassplayer.widget.WidgetStore
import dev.supergooey.materialglass.ui.theme.SharedTheme

class MainActivity : ComponentActivity() {
    private var controller: PlayerController? = null
    private val playerState = mutableStateOf<PlayerController?>(null)
    private var connect: ListenableFuture<MediaController>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AppSettings.load(applicationContext)
        UxSettingsStore.load(applicationContext)
        WidgetSettingsStore.load(applicationContext)
        WidgetStore.ensureLoaded(applicationContext)
        AppIcons.syncIfNeeded(applicationContext)
        ArtCache.configure(applicationContext)
        LikedStore.load(applicationContext)
        PlaylistStore.load(applicationContext)
        LoudnessStore.load(applicationContext)
        StatsStore.load(applicationContext)
        BookmarkStore.load(applicationContext)
        if (AppSettings.analyzeWhileCharging(applicationContext)) {
            LoudnessAnalysis.setChargingWatch(applicationContext, true)
        }

        // Connect to the playback service's MediaSession. The service owns
        // the ExoPlayer, so playback keeps going when this activity is gone.
        val token = SessionToken(applicationContext, ComponentName(applicationContext, PlaybackService::class.java))
        val future = MediaController.Builder(applicationContext, token).buildAsync()
        connect = future
        future.addListener(
            {
                if (isDestroyed) return@addListener
                runCatching { future.get() }.onSuccess { mediaController ->
                    val player = PlayerController(mediaController, applicationContext)
                    controller = player
                    UxHost.controller = player
                    playerState.value = player
                }
            },
            ContextCompat.getMainExecutor(applicationContext),
        )

        setContent {
            SharedTheme {
                NotificationPermission()
                val player = playerState.value
                if (player == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.surface),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                } else {
                    AppRoot(player)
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
        UxHost.controller = null
        super.onDestroy()
    }
}

/** Asks for notification permission so the playback notification can show. */
@Composable
private fun NotificationPermission() {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}

/**
 * The app root once the player is connected: keeps the screen on while music
 * plays when the setting is on, then hands over to the app shell (tabs,
 * persistent mini-player, Now Playing, Lyrics and Settings).
 */
@Composable
private fun AppRoot(player: PlayerController) {
    val view = LocalView.current
    val keepScreenAwake = AppSettings.keepScreenAwakeState && player.isPlaying
    DisposableEffect(keepScreenAwake) {
        view.keepScreenOn = keepScreenAwake
        onDispose { view.keepScreenOn = false }
    }
    AppShell(player)
}
