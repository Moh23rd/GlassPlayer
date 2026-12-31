package app.phonokeep.player

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import app.phonokeep.player.diagnostics.DiagnosticsLog
import app.phonokeep.player.i18n.AppLocaleStore
import app.phonokeep.player.library.ArtCache
import app.phonokeep.player.lyrics.ImportedLyricsStore
import app.phonokeep.player.playback.LoudnessAnalysis
import app.phonokeep.player.playback.PlaybackService
import app.phonokeep.player.player.PlayerController
import app.phonokeep.player.playlist.PlaylistStore
import app.phonokeep.player.settings.AppSettings
import app.phonokeep.player.mixes.MixStore
import app.phonokeep.player.settings.LikedStore
import app.phonokeep.player.settings.LoudnessStore
import app.phonokeep.player.settings.ProfileStore
import app.phonokeep.player.stats.StatsStore
import app.phonokeep.player.ui.CodaApp
import app.phonokeep.player.ui.CodaNavSession
import app.phonokeep.player.ui.CodaMotion
import app.phonokeep.player.ui.CodaSplash
import app.phonokeep.player.ui.theme.CodaTheme
import kotlinx.coroutines.delay

/**
 * The one screen of the app. It connects to the playback service, loads the
 * saved feature data, and shows [CodaApp] on top of the local media library.
 * A short splash screen holds the app mark while the service connects, then
 * fades into the app.
 */
class MainActivity : ComponentActivity() {
    private var controller: PlayerController? = null
    private val playerState = mutableStateOf<PlayerController?>(null)
    private var connect: ListenableFuture<MediaController>? = null

    /** A launcher shortcut or widget tap waiting for the app to open its page. */
    private val launchAction = mutableStateOf<String?>(null)

    // Android 12 and older have no per-app language: give the screen the chosen language here.
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocaleStore.localizedContext(newBase))
    }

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

        // A fresh launch starts at Home; a screen re-created by a rotation or a restore
        // after process death comes back to the page the listener was on.
        if (savedInstanceState == null) CodaNavSession.reset() else CodaNavSession.restore(savedInstanceState)

        // A widget tap or launcher shortcut asks for a page (player, search, shuffle all).
        // Read it only on a fresh launch: a screen re-created by a rotation or a restore
        // still carries the old intent, and running its action again would open that page
        // by itself.
        if (savedInstanceState == null) launchAction.value = intent?.action?.takeIf { it in LaunchActions.all }

        // Load the saved feature data the pages read.
        AppSettings.load(applicationContext)
        DiagnosticsLog.load(applicationContext)
        ProfileStore.load(applicationContext)
        ArtCache.configure(applicationContext)
        LikedStore.load(applicationContext)
        MixStore.load(applicationContext)
        PlaylistStore.load(applicationContext)
        LoudnessStore.load(applicationContext)
        LoudnessAnalysis.setChargingWatch(applicationContext, AppSettings.analyzeWhileCharging(applicationContext))
        StatsStore.load(applicationContext)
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
                // Android 12 and older have no per-app language: rebuild the screen when the
                // language is changed (in Settings, or by restoring a backup).
                val startedRevision = remember { AppLocaleStore.revision }
                val languageRevision = AppLocaleStore.revision
                LaunchedEffect(languageRevision) {
                    if (languageRevision != startedRevision) recreate()
                }
                val player = playerState.value
                // Only a fresh launch shows the splash. A screen recreated by a
                // rotation or restored after process death goes straight to the app.
                var splash by rememberSaveable { mutableStateOf(savedInstanceState == null) }
                // Hold the splash for a short breath after the service connects,
                // so the hand-over to the app stays calm.
                LaunchedEffect(player != null) {
                    if (player != null) {
                        delay(520)
                        splash = false
                    }
                }
                Box(Modifier.fillMaxSize().background(CodaTheme.colors.background)) {
                    if (player != null) {
                        CodaApp(
                            player = player,
                            launchAction = launchAction.value,
                            onLaunchActionHandled = {
                                launchAction.value = null
                                // Drop the launch action from the intent too, so nothing can
                                // pick it up again later.
                                intent?.action = null
                            },
                        )
                    }
                    AnimatedVisibility(
                        visible = splash,
                        exit = fadeOut(tween(CodaMotion.SLOW, easing = CodaMotion.Leave)) +
                            scaleOut(tween(CodaMotion.SLOW, easing = CodaMotion.Leave), targetScale = 1.06f),
                    ) {
                        CodaSplash()
                    }
                }
            }
        }
    }

    /** A shortcut or widget tap while the app is already open (singleTop launch). */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val action = intent.action?.takeIf { it in LaunchActions.all }
        if (action != null) launchAction.value = action
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        CodaNavSession.save(outState)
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
