package app.nacre.player.ui.design

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.supergooey.materialglass.glass.GlassAppearance

/**
 * Spacing tokens for the rebuilt UI (spec 3.2). One 4 dp rhythm: [xs] is
 * 4 dp, [s] 8 dp, [m] 12 dp, [l] 16 dp, [xl] 24 dp, [xxl] 32 dp.
 *
 * The legacy `app.nacre.player.ui.NacreSpace` stays beside this until its
 * screens are replaced (phase 11 of the spec); new code imports this one.
 */
object NacreSpace {
    val xs: Dp = 4.dp
    val s: Dp = 8.dp
    val m: Dp = 12.dp
    val l: Dp = 16.dp
    val xl: Dp = 24.dp
    val xxl: Dp = 32.dp

    /** Left and right margin on phones. */
    val screenH: Dp = 16.dp

    /** Left and right margin on windows 600 dp wide or wider. */
    val screenHWide: Dp = 20.dp

    /** Between top-level sections on Home and detail pages. */
    val sectionGap: Dp = 28.dp

    /** Between a section header and its content. */
    val headerGap: Dp = 12.dp

    /** Single-line list row. */
    val rowMin: Dp = 52.dp

    /** Two-line list row (song rows, settings rows with a subtitle). */
    val rowTwoLine: Dp = 64.dp

    /** Mini player bar and compact now-playing strip. */
    val miniRow: Dp = 56.dp

    /** Minimum touch target. */
    val touch: Dp = 48.dp

    /** Floating tab pill height. */
    val barHeight: Dp = 64.dp

    /** Top bar and mini player bar height. */
    val topBarHeight: Dp = 56.dp

    /** Artwork in a song row. */
    val artRow: Dp = 48.dp

    /** Hero artwork on album, playlist and mix pages. */
    val artHero: Dp = 160.dp

    /** Horizontal gap between grid columns. */
    val gridGapH: Dp = 16.dp

    /** Vertical gap between grid rows. */
    val gridGapV: Dp = 20.dp

    /** Wide filled and tinted buttons. */
    val buttonHeight: Dp = 50.dp

    /** Compact buttons and capsule controls. */
    val buttonCompact: Dp = 44.dp

    /** Page margin for a given window width. */
    fun screenMargin(wide: Boolean): Dp = if (wide) screenHWide else screenH
}

/**
 * Corner radii (spec 3.2). Pills are always 50%: use [capsule] for them.
 */
object NacreShape {
    /** Artwork in a song row. */
    val artRow: Dp = 6.dp

    /** Artwork in grid tiles and carousels. */
    val artTile: Dp = 8.dp

    /** Hero artwork and artwork-sized tap targets. */
    val artHero: Dp = 12.dp

    /** Context menus and compact glass cards. */
    val menu: Dp = 12.dp

    /** Inset-grouped cards. */
    val card: Dp = 26.dp

    /** Top corners of every sheet. */
    val sheet: Dp = 34.dp

    /**
     * Inner radius for a rounded child inside a rounded parent (spec 3.2):
     * outer radius minus the padding between them.
     */
    fun concentric(outer: Dp, padding: Dp): Dp = (outer - padding).coerceAtLeast(0.dp)
}

/**
 * The one material of the rebuilt UI (spec 3.4). Regular glass (blur plus
 * tint) is for floating bars, sheets and menus; clear glass (the faint white
 * stage tint) is for controls over the Now Playing and Lyrics artwork.
 *
 * These values equal the legacy `app.nacre.player.ui.NacreGlass` tokens, so
 * the old and new screens look the same during the migration.
 */
object NacreGlass {
    /** Rim, lift, refraction, colour split and blur shared by every glass surface. */
    val Lens: GlassAppearance = GlassAppearance(
        bevelWidth = 12.dp,
        extrusion = 4.dp,
        strength = 72f,
        aberration = 10f,
        blurRadius = 12.dp,
    )

    /** Flat lens for devices or modes without blur (battery saver). */
    val FallbackLens: GlassAppearance = Lens.copy(blurRadius = 0.dp, strength = 0f, aberration = 0f)

    /** How much of its tint colour regular glass carries. */
    const val TintAlpha = 0.80f

    /** Tint alpha for the opaque fallback panel. */
    const val FallbackTintAlpha = 0.96f

    /** Clear chrome on the always-dark Now Playing and Lyrics stage. */
    val StageTint: Color = Color.White.copy(alpha = 0.14f)

    /** Opaque stage tint when blur is off. */
    val StageTintFallback: Color = Color.White.copy(alpha = 0.20f)
}

/**
 * Colour tokens (spec 3.3): a fixed neutral layer over the existing theme, so
 * screens never read raw Material roles. Built by [NacreColors.light] and
 * [NacreColors.dark]; [NacreTheme] provides the current set.
 */
@Immutable
data class NacreColors(
    val dark: Boolean,
    /** Page background. */
    val bg: Color,
    /** Grouped pages and sheet backs. */
    val bgGrouped: Color,
    /** Rows and cards on a grouped background. */
    val surface: Color,
    /** Primary text. */
    val label: Color,
    /** Secondary text. */
    val label2: Color,
    /** Placeholders, disabled text, chevrons. */
    val label3: Color,
    /** Hairlines and inactive controls. */
    val label4: Color,
    /** Row hairlines. */
    val separator: Color,
    /** Pressed fill, chip and field background. */
    val fill: Color,
    /** Brand fill: Play, active tab, liked hearts, progress. */
    val accent: Color,
    /** Accent for text and glyphs; darkened or lightened to pass 4.5:1 on [bg]. */
    val accentText: Color,
    /** Accent at 16% (light) or 30% (dark): tinted buttons and chips. */
    val accentSoft: Color,
    /** Text and glyphs on [accent]. */
    val accentInk: Color,
    /** Destructive fill. */
    val destructive: Color,
    /** Destructive text; passes 4.5:1 on [bg]. */
    val destructiveText: Color,
    /** Shell and top-bar glass tint: surface at [NacreGlass.TintAlpha]. */
    val glassTint: Color,
    /** Clear stage glass on Now Playing and Lyrics. */
    val stageTint: Color,
    /** Primary ink on the artwork stage. */
    val onStage: Color,
    /** Secondary ink on the artwork stage. */
    val onStage2: Color,
    /** Tertiary ink on the artwork stage. */
    val onStage3: Color,
    /** Circular button backs on the stage. */
    val stageFill: Color,
    /** Scrim behind sheets, menus and dialogs. */
    val scrim: Color,
) {
    companion object {
        /** Music Red, the default accent (approximate published value). */
        val MusicRed: Color = Color(0xFFFA2D48)

        /** Lifted Music Red for dark backgrounds. */
        val MusicRedDark: Color = Color(0xFFFF3750)

        val DestructiveLight: Color = Color(0xFFFF3B30)
        val DestructiveDark: Color = Color(0xFFFF453A)

        fun light(accent: Color = MusicRed): NacreColors {
            val bg = Color(0xFFFFFFFF)
            return NacreColors(
                dark = false,
                bg = bg,
                bgGrouped = Color(0xFFF2F2F7),
                surface = Color(0xFFFFFFFF),
                label = Color.Black,
                label2 = Color.Black.copy(alpha = 0.60f),
                label3 = Color.Black.copy(alpha = 0.30f),
                label4 = Color.Black.copy(alpha = 0.18f),
                separator = Color.Black.copy(alpha = 0.12f),
                fill = Color.Black.copy(alpha = 0.06f),
                accent = accent,
                accentText = ensureContrast(accent, bg),
                accentSoft = accent.copy(alpha = 0.16f),
                accentInk = Color.White,
                destructive = DestructiveLight,
                destructiveText = ensureContrast(DestructiveLight, bg),
                glassTint = Color.White.copy(alpha = NacreGlass.TintAlpha),
                stageTint = NacreGlass.StageTint,
                onStage = Color.White,
                onStage2 = Color.White.copy(alpha = 0.60f),
                onStage3 = Color.White.copy(alpha = 0.30f),
                stageFill = Color.White.copy(alpha = 0.12f),
                scrim = Color.Black.copy(alpha = 0.28f),
            )
        }

        fun dark(accent: Color = MusicRedDark, amoled: Boolean = false): NacreColors {
            val bg = Color.Black
            val grouped = if (amoled) Color(0xFF121214) else Color(0xFF1C1C1E)
            val surface = if (amoled) Color(0xFF1C1C1E) else Color(0xFF2C2C2E)
            return NacreColors(
                dark = true,
                bg = bg,
                bgGrouped = grouped,
                surface = surface,
                label = Color.White,
                label2 = Color.White.copy(alpha = 0.60f),
                label3 = Color.White.copy(alpha = 0.30f),
                label4 = Color.White.copy(alpha = 0.16f),
                separator = Color.White.copy(alpha = 0.15f),
                fill = Color.White.copy(alpha = 0.10f),
                accent = accent,
                accentText = ensureContrast(accent, bg),
                accentSoft = accent.copy(alpha = 0.30f),
                accentInk = Color.White,
                destructive = DestructiveDark,
                destructiveText = ensureContrast(DestructiveDark, bg),
                glassTint = surface.copy(alpha = NacreGlass.TintAlpha),
                stageTint = NacreGlass.StageTint,
                onStage = Color.White,
                onStage2 = Color.White.copy(alpha = 0.60f),
                onStage3 = Color.White.copy(alpha = 0.30f),
                stageFill = Color.White.copy(alpha = 0.12f),
                scrim = Color.Black.copy(alpha = 0.28f),
            )
        }
    }
}

/**
 * Motion tokens (spec 3.5): durations, curves and springs. Every function takes
 * [reduced] (the phone's Remove animations setting) and returns an instant
 * spec when it is true.
 */
object NacreMotion {
    /** Press feedback and tiny state changes. */
    const val Quick = 140

    /** Leaving content. */
    const val Short = 200

    /** Entering content: rows, sheets, tabs. */
    const val Medium = 300

    /** Whole-screen changes. */
    const val Page = 340

    /** Colour blends between covers and themes. */
    const val Colour = 480

    /** A loop for ambient indicators. */
    const val Ambient = 1200

    /** Press-in scale time. */
    const val PressIn = 90

    val Standard: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val Enter: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    val Exit: Easing = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
    val Linear: Easing = LinearEasing

    private fun <T> tweenMs(ms: Int, easing: Easing, reduced: Boolean): FiniteAnimationSpec<T> =
        tween(durationMillis = if (reduced) 0 else ms, easing = easing)

    fun <T> quick(reduced: Boolean = false): FiniteAnimationSpec<T> = tweenMs(Quick, Standard, reduced)
    fun <T> short(reduced: Boolean = false): FiniteAnimationSpec<T> = tweenMs(Short, Exit, reduced)
    fun <T> medium(reduced: Boolean = false): FiniteAnimationSpec<T> = tweenMs(Medium, Enter, reduced)
    fun <T> page(reduced: Boolean = false): FiniteAnimationSpec<T> = tweenMs(Page, Enter, reduced)
    fun <T> colour(reduced: Boolean = false): FiniteAnimationSpec<T> = tweenMs(Colour, Standard, reduced)
    fun <T> press(reduced: Boolean = false): FiniteAnimationSpec<T> = tweenMs(PressIn, Standard, reduced)
    fun <T> fade(reduced: Boolean = false): FiniteAnimationSpec<T> = tweenMs(if (reduced) 0 else 180, Linear, reduced)

    fun <T> ambient(ms: Int = Ambient): FiniteAnimationSpec<T> = tween(durationMillis = ms, easing = Linear)

    private fun <T> springMs(damping: Float, stiffness: Float, reduced: Boolean): AnimationSpec<T> =
        if (reduced) tween(durationMillis = 0) else spring(dampingRatio = damping, stiffness = stiffness)

    /** Default movement: chips, artwork shrink, mini player expand. */
    fun <T> standard(reduced: Boolean = false): AnimationSpec<T> = springMs(1.0f, 420f, reduced)

    /** Buttons pressing back, toggles, the like pop. */
    fun <T> snappy(reduced: Boolean = false): AnimationSpec<T> = springMs(0.86f, 560f, reduced)

    /** The like button pop only; keep bounce small elsewhere. */
    fun <T> bouncy(reduced: Boolean = false): AnimationSpec<T> = springMs(0.72f, 420f, reduced)

    /** Page and artwork morphs, and sheet slides. */
    fun <T> pageSpring(reduced: Boolean = false): AnimationSpec<T> = springMs(0.95f, 380f, reduced)
}

/**
 * Haptic kinds (spec 3.5). Run them through `rememberAmHaptics()` in
 * `ui/components/Feedback.kt`, which honours the Haptics setting.
 */
object NacreHaptics {
    enum class Kind {
        /** Light impact: Play/Pause, transport, Like, tabs. */
        Press,

        /** Selection tick: chips, sort options, lyric line changes. */
        Selection,

        /** Long-press opens a context menu. */
        Menu,

        /** A dragged item takes hold. */
        DragStart,

        /** A dragged item drops. */
        DragDrop,
    }
}
