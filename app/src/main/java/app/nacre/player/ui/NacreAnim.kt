package app.nacre.player.ui

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween

/**
 * Nacre's motion language: one set of durations, curves and springs that every
 * screen shares, so tab changes, sheets, overlays, lists and small state swaps
 * all move at the same pace. Glass controls (buttons, the transport row, the
 * bottom bar) keep the Material expressive springs in materialglass; the app's
 * own screens use the tokens below.
 *
 * The rule of thumb: quick for feedback (a tint or a press), medium for
 * content entering, short for content leaving, and page for whole-screen
 * changes. Every function takes [reduced] (the phone's "Remove animations"
 * setting) and returns an instant spec when it is on.
 */
object NacreTime {
    /** Press feedback and tiny state changes. */
    const val Quick = 140

    /** Leaving content. Shorter than entering, so the way is clear first. */
    const val Short = 200

    /** Entering content: rows, sheets, tabs. */
    const val Medium = 300

    /** Whole-screen changes: tabs, overlays, pages. */
    const val Page = 340

    /** Colour blends between covers and themes. */
    const val Colour = 480

    /** A long ambient loop, such as the loading dots. */
    const val Ambient = 1200
}

/** The curves the tween tokens use. */
object NacreCurve {
    /** Everyday easing: starts briskly, lands softly. */
    val Standard: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    /** Entering content: quick start, long calm settle. */
    val Enter: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

    /** Leaving content: slow start, quick and clean exit. */
    val Exit: Easing = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

    /** Constant speed for marquees, progress and ambient loops. */
    val Linear: Easing = LinearEasing
}

/** Tween tokens: plain duration and curve pairs, all instant with [reduced]. */
object NacreTween {
    private fun <T> spec(ms: Int, easing: Easing, reduced: Boolean): TweenSpec<T> =
        tween(durationMillis = if (reduced) 0 else ms, easing = easing)

    fun <T> quick(reduced: Boolean = false): TweenSpec<T> = spec(NacreTime.Quick, NacreCurve.Standard, reduced)
    fun <T> enter(reduced: Boolean = false): TweenSpec<T> = spec(NacreTime.Medium, NacreCurve.Enter, reduced)
    fun <T> exit(reduced: Boolean = false): TweenSpec<T> = spec(NacreTime.Short, NacreCurve.Exit, reduced)
    fun <T> page(reduced: Boolean = false): TweenSpec<T> = spec(NacreTime.Page, NacreCurve.Enter, reduced)

    /** State colour and blur blends: a tab tint, a lyric line softening. */
    fun <T> blend(reduced: Boolean = false): TweenSpec<T> = spec(260, NacreCurve.Standard, reduced)

    /** Cover and theme palette blends, slower so the whole stage can follow. */
    fun <T> colour(reduced: Boolean = false): TweenSpec<T> = spec(NacreTime.Colour, NacreCurve.Standard, reduced)

    /** Press-in: short and crisp, so the release can bounce back. */
    fun <T> press(reduced: Boolean = false): TweenSpec<T> = spec(90, NacreCurve.Standard, reduced)

    /** A constant-speed loop of [ms] (marquee, collage, equaliser). */
    fun <T> ambient(ms: Int): TweenSpec<T> = tween(durationMillis = ms, easing = NacreCurve.Linear)
}

/** Spring tokens for layout moves. */
object NacreSpring {
    private fun <T> spec(damping: Float, stiffness: Float, reduced: Boolean): AnimationSpec<T> =
        if (reduced) tween(0) else spring(dampingRatio = damping, stiffness = stiffness)

    /** Soft and calm: bottom bar expand, selection highlight presence. */
    fun <T> gentle(reduced: Boolean = false): AnimationSpec<T> = spec(0.86f, 320f, reduced)

    /** A touch livelier: an indicator sliding to its new slot, a button bouncing back. */
    fun <T> snappy(reduced: Boolean = false): AnimationSpec<T> = spec(0.78f, 520f, reduced)

    /** A sheet rising into place: no wobble at the top, a gentle settle. */
    fun <T> sheet(reduced: Boolean = false): AnimationSpec<T> = spec(0.9f, 380f, reduced)

    /** A dragged sheet returning home: smooth, no overshoot. */
    fun <T> settle(reduced: Boolean = false): AnimationSpec<T> = spec(0.95f, 360f, reduced)
}
