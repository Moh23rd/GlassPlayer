package dev.moh23rd.glassplayer

import android.Manifest
import android.content.ComponentName
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.content.ContextCompat
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import dev.moh23rd.glassplayer.playback.LoudnessAnalysis
import dev.moh23rd.glassplayer.playback.PlaybackService
import dev.moh23rd.glassplayer.player.PlayerController
import dev.moh23rd.glassplayer.settings.AppSettings
import dev.moh23rd.glassplayer.settings.LikedStore
import dev.moh23rd.glassplayer.settings.LoudnessStore
import dev.moh23rd.glassplayer.ui.LibraryScreen
import dev.moh23rd.glassplayer.ui.LyricsScreen
import dev.moh23rd.glassplayer.ui.NowPlayingScreen
import dev.moh23rd.glassplayer.ui.SettingsScreen
import dev.supergooey.materialglass.ui.theme.SharedTheme

/** The app's screens. Now Playing and Lyrics need a current track; the queue is a sheet in Now Playing. */
private enum class Screen { Library, NowPlaying, Lyrics, Settings }

class MainActivity : ComponentActivity() {
    private var controller: PlayerController? = null
    private val playerState = mutableStateOf<PlayerController?>(null)
    private var connect: ListenableFuture<MediaController>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AppSettings.load(applicationContext)
        LikedStore.load(applicationContext)
        LoudnessStore.load(applicationContext)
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
                    AppNavigation(player)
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

@Composable
private fun AppNavigation(player: PlayerController) {
    // Keep the screen on while music plays when the setting is on.
    val view = LocalView.current
    val keepScreenAwake = AppSettings.keepScreenAwakeState && player.isPlaying
    DisposableEffect(keepScreenAwake) {
        view.keepScreenOn = keepScreenAwake
        onDispose { view.keepScreenOn = false }
    }

    var screen by rememberSaveable { mutableStateOf(Screen.Library) }
    // Now Playing and Lyrics need a track; fall back to the library when the queue is empty.
    val shown = if (player.currentTrack == null && (screen == Screen.NowPlaying || screen == Screen.Lyrics)) {
        Screen.Library
    } else {
        screen
    }

    BackHandler(enabled = shown != Screen.Library) {
        screen = when (shown) {
            Screen.Lyrics -> if (player.currentTrack == null) Screen.Library else Screen.NowPlaying
            else -> Screen.Library
        }
    }

    when (shown) {
        Screen.Library -> LibraryScreen(
            controller = player,
            onOpenNowPlaying = { screen = Screen.NowPlaying },
            onOpenSettings = { screen = Screen.Settings },
        )
        Screen.NowPlaying -> NowPlayingScreen(
            controller = player,
            onBack = { screen = Screen.Library },
            onOpenLyrics = { screen = Screen.Lyrics },
        )
        Screen.Lyrics -> LyricsScreen(
            controller = player,
            onBack = { screen = Screen.NowPlaying },
        )
        Screen.Settings -> SettingsScreen(controller = player, onBack = { screen = Screen.Library })
    }
}
