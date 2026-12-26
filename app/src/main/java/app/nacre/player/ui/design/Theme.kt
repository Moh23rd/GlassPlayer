package app.nacre.player.ui.design

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import dev.supergooey.materialglass.ui.theme.Seeds
import dev.supergooey.materialglass.ui.theme.ThemeSettings
import java.util.Locale

/** Everything the rebuilt screens read from the design layer at once. */
@Immutable
data class NacreThemeState(
    val colors: NacreColors,
    val type: NacreType,
    val reducedMotion: Boolean,
    val glassFallback: Boolean,
)

/** Default state so a preview or a screen outside [ProvideNacreTheme] still draws. */
private val DefaultNacreTheme = NacreThemeState(
    colors = NacreColors.dark(),
    type = nacreType(FontFamily.Default, Locale.ROOT),
    reducedMotion = false,
    glassFallback = false,
)

val LocalNacreTheme = staticCompositionLocalOf { DefaultNacreTheme }

/** Accessors for the current design tokens: `NacreTheme.colors`, `.type`, `.reducedMotion`, `.glassFallback`. */
object NacreTheme {
    val colors: NacreColors
        @Composable @ReadOnlyComposable get() = LocalNacreTheme.current.colors

    val type: NacreType
        @Composable @ReadOnlyComposable get() = LocalNacreTheme.current.type

    val reducedMotion: Boolean
        @Composable @ReadOnlyComposable get() = LocalNacreTheme.current.reducedMotion

    val glassFallback: Boolean
        @Composable @ReadOnlyComposable get() = LocalNacreTheme.current.glassFallback
}

/**
 * The accent for the current theme (spec 3.3): Music Red by default. When the
 * user picks another seed, a dynamic wallpaper colour or artwork colours in
 * Theme settings, the accent follows the theme's primary colour instead.
 */
@Composable
fun rememberNacreAccent(dark: Boolean): Color {
    val scheme = MaterialTheme.colorScheme
    val custom = ThemeSettings.dynamicColor ||
        ThemeSettings.useArtworkColours ||
        ThemeSettings.seed != Seeds[1]
    return if (custom) {
        scheme.primary
    } else if (dark) {
        NacreColors.MusicRedDark
    } else {
        NacreColors.MusicRed
    }
}

/**
 * Provides the design tokens for the rebuilt UI. It reads the existing theme
 * state ([ThemeSettings] and the Material colour scheme) and adds the three
 * things a token cannot know by itself: the accent in use, whether the phone
 * asks for reduced motion, and whether glass must fall back to an opaque
 * panel (battery saver).
 *
 * Call it inside the app's theme (after `SharedTheme`). It does not build a
 * Material theme of its own.
 */
@Composable
fun ProvideNacreTheme(
    dark: Boolean = ThemeSettings.dark,
    amoled: Boolean = ThemeSettings.amoled,
    accent: Color = rememberNacreAccent(dark),
    content: @Composable () -> Unit,
) {
    val family = MaterialTheme.typography.bodyLarge.fontFamily ?: FontFamily.Default
    val reduced = rememberNacreReducedMotion()
    val fallback = rememberNacreGlassFallback()
    val colors = remember(dark, amoled, accent) {
        if (dark) NacreColors.dark(accent, amoled) else NacreColors.light(accent)
    }
    val type = remember(family) { nacreType(family) }
    val state = remember(colors, type, reduced, fallback) {
        NacreThemeState(colors = colors, type = type, reducedMotion = reduced, glassFallback = fallback)
    }
    CompositionLocalProvider(LocalNacreTheme provides state, content = content)
}

/** Reads the phone's Remove animations setting (animator scale 0) and keeps it live. */
@Composable
fun rememberNacreReducedMotion(): Boolean {
    val context = LocalContext.current.applicationContext
    var reduced by remember { mutableStateOf(readAnimatorScaleZero(context)) }
    DisposableEffect(context) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                reduced = readAnimatorScaleZero(context)
            }
        }
        context.contentResolver.registerContentObserver(
            Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),
            false,
            observer,
        )
        reduced = readAnimatorScaleZero(context)
        onDispose { context.contentResolver.unregisterContentObserver(observer) }
    }
    return reduced
}

private fun readAnimatorScaleZero(context: Context): Boolean = runCatching {
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
}.getOrDefault(false)

/**
 * True while the phone is in battery saver: glass uses [NacreGlass.FallbackLens]
 * and near-opaque tints, so no live blur runs.
 */
@Composable
fun rememberNacreGlassFallback(): Boolean {
    val context = LocalContext.current.applicationContext
    val power = remember(context) { context.getSystemService(PowerManager::class.java) }
    var fallback by remember(power) { mutableStateOf(power?.isPowerSaveMode == true) }
    DisposableEffect(context, power) {
        if (power == null) return@DisposableEffect onDispose {}
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(receiverContext: Context?, intent: Intent?) {
                fallback = power.isPowerSaveMode
            }
        }
        context.registerReceiver(receiver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED))
        fallback = power.isPowerSaveMode
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }
    return fallback
}
