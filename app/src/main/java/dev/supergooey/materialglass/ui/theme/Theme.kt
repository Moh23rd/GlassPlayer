package dev.supergooey.materialglass.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.core.view.WindowCompat
import com.materialkolor.DynamicMaterialExpressiveTheme
import com.materialkolor.PaletteStyle

private val SeedGreen = Color(0xFF4CAF50)

/** The seed colors to pick from. Null uses the wallpaper's. */
val Seeds: List<Color?> = listOf(
    null,
    Color(0xFF3F6FD8), // blue (the default)
    Color(0xFF009688), // teal
    SeedGreen,
    Color(0xFFFFC107), // amber
    Color(0xFFFF7043), // coral
    Color(0xFFE91E63), // pink
    Color(0xFF7E57C2), // purple
)

/** Light, dark, or follow the phone's system theme. */
enum class ThemeMode(val label: String) {
    System("System"),
    Light("Light"),
    Dark("Dark"),
}

/** The dark-theme choice for [mode], given whether the phone is in dark mode now. */
fun resolveThemeDark(mode: ThemeMode, systemDark: Boolean): Boolean = when (mode) {
    ThemeMode.System -> systemDark
    ThemeMode.Light -> false
    ThemeMode.Dark -> true
}

/** Reads a saved [ThemeMode] name, or null when it is unknown. */
fun decodeThemeMode(name: String?): ThemeMode? = ThemeMode.entries.firstOrNull { it.name == name }

/**
 * The app's one theme state. The Library and Now Playing screens read it
 * through [SharedTheme], and the theme panel writes it, so a palette picked
 * in one carries into the other. Lives as long as the app's process does.
 */
object ThemeSettings {
    /** Light, dark or system. */
    var mode: ThemeMode by mutableStateOf(ThemeMode.Light)

    /** The resolved dark flag, kept in step by [SharedTheme] for screens that read it directly. */
    var dark: Boolean by mutableStateOf(false)

    /** When true, the colours come from the wallpaper instead of [seed]. */
    var dynamicColor: Boolean by mutableStateOf(false)

    /** True black backgrounds and near-black containers in the dark theme. */
    var amoled: Boolean by mutableStateOf(false)

    /** When true, the app colours come from the current song's cover art. */
    var useArtworkColours: Boolean by mutableStateOf(false)

    /** The seed pulled from the current song's cover art, or null when it has none. */
    var artSeed: Color? by mutableStateOf(null)

    /** Null seeds from the wallpaper. Blue by default. */
    var seed: Color? by mutableStateOf(Seeds[1])
    var style: PaletteStyle by mutableStateOf(PaletteStyle.TonalSpot)

    /** Interface scale factor from Settings -> Appearance -> Layout. */
    var interfaceScale: Float by mutableStateOf(1f)

    /** True uses the platform system font; false uses the app's own type style. */
    var systemFont: Boolean by mutableStateOf(true)

    /** Steps [seed] to the next of [Seeds], wrapping around. */
    fun nextSeed() {
        seed = Seeds[(Seeds.indexOf(seed) + 1) % Seeds.size]
    }
}

/**
 * @param seedColor builds the color scheme from this color, in
 * [paletteStyle]. Null uses the wallpaper's dynamic colors. With a seed, changing it or
 * [darkTheme] animates every color role to the new scheme.
 * @param paletteStyle how the scheme is built from [seedColor]. TonalSpot,
 * the default, is what Android runs on the wallpaper: calm, with secondary
 * and tertiary close to primary. Expressive moves their hues further apart.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MaterialGlassTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    seedColor: Color? = null,
    paletteStyle: PaletteStyle = PaletteStyle.TonalSpot,
    typography: Typography = Typography,
    content: @Composable () -> Unit
) {
    if (seedColor != null) {
        // Material Kolor's theme builds the same scheme and, with `animate`,
        // tweens every color role when the seed or dark mode changes.
        DynamicMaterialExpressiveTheme(
            seedColor = seedColor,
            isDark = darkTheme,
            style = paletteStyle,
            motionScheme = MotionScheme.expressive(),
            typography = typography,
            animate = true,
            content = content,
        )
    } else {
        val context = LocalContext.current
        MaterialExpressiveTheme(
            colorScheme = if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context),
            motionScheme = MotionScheme.expressive(),
            typography = typography,
            content = content,
        )
    }
}

/**
 * The true-black version of a dark color scheme: black surfaces and
 * near-black containers, so an AMOLED screen saves power on black pixels.
 */
fun ColorScheme.amoledBlack(): ColorScheme = copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceDim = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF070707),
    surfaceContainer = Color(0xFF0B0B0B),
    surfaceContainerHigh = Color(0xFF121212),
    surfaceContainerHighest = Color(0xFF181818),
    surfaceBright = Color(0xFF1E1E1E),
    surfaceVariant = Color(0xFF161616),
)

/**
 * [ThemeSettings] as a theme, with system bar icons to match and
 * `onSurface` content. Always built from a seed, so changing any setting
 * animates every color role rather than swapping the scheme and resetting
 * the content: with dynamic colour on, or with no seed picked, it seeds from
 * the wallpaper's primary, which in Tonal spot comes out nearly identical to
 * the wallpaper's own scheme.
 */
@Composable
fun SharedTheme(content: @Composable () -> Unit) {
    val mode = ThemeSettings.mode
    val systemDark = isSystemInDarkTheme()
    val dark = resolveThemeDark(mode, systemDark)
    SideEffect { ThemeSettings.dark = dark }
    SystemBarIcons(dark = dark)
    val context = LocalContext.current
    val wallpaperSeed = remember(context) { dynamicLightColorScheme(context).primary }
    val coverSeed = ThemeSettings.artSeed
    val seedColor = when {
        ThemeSettings.dynamicColor -> wallpaperSeed
        ThemeSettings.useArtworkColours && coverSeed != null -> coverSeed
        else -> ThemeSettings.seed ?: wallpaperSeed
    }
    val typography = remember(ThemeSettings.systemFont) { appTypography(ThemeSettings.systemFont) }
    val baseDensity = LocalDensity.current
    val scale = ThemeSettings.interfaceScale.coerceIn(0.8f, 1.4f)
    val scaledDensity = remember(baseDensity, scale) {
        Density(baseDensity.density * scale, baseDensity.fontScale)
    }
    CompositionLocalProvider(LocalDensity provides scaledDensity) {
        MaterialGlassTheme(
            darkTheme = dark,
            seedColor = seedColor,
            paletteStyle = ThemeSettings.style,
            typography = typography,
        ) {
            val scheme = MaterialTheme.colorScheme
            val adjusted = if (ThemeSettings.amoled && dark) scheme.amoledBlack() else scheme
            MaterialTheme(colorScheme = adjusted, typography = typography) {
                CompositionLocalProvider(LocalContentColor provides adjusted.onSurface, content = content)
            }
        }
    }
}

/**
 * Dark status and nav bar icons on the light theme, light ones on the dark,
 * whatever the system theme. Restores the previous look on leaving.
 */
@Composable
private fun SystemBarIcons(dark: Boolean) {
    val view = LocalView.current
    val window = (view.context as? Activity)?.window ?: return
    val controller = remember(window, view) { WindowCompat.getInsetsController(window, view) }
    DisposableEffect(controller) {
        val status = controller.isAppearanceLightStatusBars
        val nav = controller.isAppearanceLightNavigationBars
        onDispose {
            controller.isAppearanceLightStatusBars = status
            controller.isAppearanceLightNavigationBars = nav
        }
    }
    SideEffect {
        controller.isAppearanceLightStatusBars = !dark
        controller.isAppearanceLightNavigationBars = !dark
    }
}
