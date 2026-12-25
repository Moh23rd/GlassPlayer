package app.nacre.player

import android.Manifest
import android.content.ComponentName
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.content.ContextCompat
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import app.nacre.player.artwork.AppIcons
import app.nacre.player.bookmarks.BookmarkStore
import app.nacre.player.info.ExperimentalStore
import app.nacre.player.info.PerfMetric
import app.nacre.player.info.PerformanceRecorder
import app.nacre.player.library.ArtCache
import app.nacre.player.onboarding.OnboardingStore
import app.nacre.player.onboarding.shouldShowWhatsNew
import app.nacre.player.onboarding.splashRemainingMs
import app.nacre.player.playback.LoudnessAnalysis
import app.nacre.player.playback.PlaybackService
import app.nacre.player.player.PlayerController
import app.nacre.player.playlist.PlaylistStore
import app.nacre.player.settings.AppSettings
import app.nacre.player.settings.LikedStore
import app.nacre.player.settings.LoudnessStore
import app.nacre.player.stats.StatsStore
import app.nacre.player.ui.AppShell
import app.nacre.player.ui.InfoPanel
import app.nacre.player.ui.NacreBackdrop
import app.nacre.player.ui.NacreLoading
import app.nacre.player.ui.SystemBarAppearance
import app.nacre.player.ui.SystemBarsState
import app.nacre.player.ui.NacreMotion
import app.nacre.player.ui.InfoPanelScreen
import app.nacre.player.ui.SetupWizard
import app.nacre.player.ui.SplashScreen
import app.nacre.player.ui.WhatsNewDialog
import app.nacre.player.ux.UxHost
import app.nacre.player.ux.UxSettingsStore
import app.nacre.player.widget.WidgetSettingsStore
import app.nacre.player.widget.WidgetStore
import dev.supergooey.materialglass.ui.theme.SharedTheme
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private var controller: PlayerController? = null
    private val playerState = mutableStateOf<PlayerController?>(null)
    private var connect: ListenableFuture<MediaController>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        val startedAt = SystemClock.elapsedRealtime()
        super.onCreate(savedInstanceState)
        // Draw every screen behind both system bars. Their backgrounds stay
        // transparent; only interactive controls and text honour safe insets.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
        )
        window.isNavigationBarContrastEnforced = false
        NacreMotion.refresh(applicationContext)
        AppSettings.load(applicationContext)
        ExperimentalStore.load(applicationContext)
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

        // Read the Segment 17 onboarding state once: fresh installs see the
        // setup wizard; an upgrade sees What's New once for the new version.
        val onboarding = OnboardingStore.state(applicationContext)
        val installedVersionCode = OnboardingStore.versionCode(applicationContext)
        val installedVersionName = OnboardingStore.versionName(applicationContext)
        val initialSetupComplete = onboarding.setupDone
        val initialShowWhatsNew = shouldShowWhatsNew(onboarding, installedVersionCode)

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
                    PerformanceRecorder.record(
                        PerfMetric.AppStart,
                        (SystemClock.elapsedRealtime() - startedAt).toDouble(),
                    )
                }
            },
            ContextCompat.getMainExecutor(applicationContext),
        )

        setContent {
            SharedTheme {
                // The one writer of the window's system-bar icon colour: light
                // icons over a single-pane dark stage, theme polarity otherwise.
                val themeDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
                SystemBarAppearance(lightIcons = themeDark || SystemBarsState.darkStage)
                val player = playerState.value
                var splashDone by remember { mutableStateOf(false) }
                var setupComplete by remember { mutableStateOf(initialSetupComplete) }
                var showWhatsNew by remember { mutableStateOf(initialShowWhatsNew) }
                var showChangelog by remember { mutableStateOf(false) }

                // Keep the splash up until the player is connected and the
                // shortest splash time has passed.
                LaunchedEffect(player != null) {
                    if (player != null) {
                        val remaining = splashRemainingMs(SystemClock.elapsedRealtime() - startedAt)
                        if (remaining > 0L) delay(remaining)
                        splashDone = true
                    }
                }

                val dismissWhatsNew = {
                    OnboardingStore.markWhatsNewSeen(applicationContext, installedVersionCode)
                    showWhatsNew = false
                }

                when {
                    !splashDone -> SplashScreen()
                    !setupComplete -> SetupWizard(
                        onDone = {
                            OnboardingStore.markSetupDone(applicationContext, installedVersionCode)
                            setupComplete = true
                            showWhatsNew = false
                        },
                    )
                    player == null -> Box(modifier = Modifier.fillMaxSize()) {
                        NacreBackdrop(Modifier.matchParentSize())
                        NacreLoading(
                            message = "Connecting to playback…",
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }
                    else -> {
                        NotificationPermission()
                        if (showChangelog) {
                            InfoPanelScreen(
                                panel = InfoPanel.Changelog,
                                onBack = { showChangelog = false },
                            )
                        } else {
                            AppRoot(player)
                        }
                        if (showWhatsNew) {
                            WhatsNewDialog(
                                versionName = installedVersionName,
                                onDismiss = dismissWhatsNew,
                                onOpenChangelog = {
                                    dismissWhatsNew()
                                    showChangelog = true
                                },
                            )
                        }
                    }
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
