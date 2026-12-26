package app.nacre.player.ui

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith

/**
 * One calm motion language for the whole app.
 *
 * Every transition moves content with graphicsLayer alpha and offsets
 * (RenderNode properties on the render thread), so the GPU draws the frames
 * without relayout. Easing is a soft deceleration and springs never overshoot.
 */
object CodaMotion {
    /** Entrances: quick start, long soft landing. */
    val Ease = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

    /** Exits: calm, symmetric ease. */
    val Leave = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)

    const val QUICK = 160
    const val NORMAL = 260
    const val SLOW = 320

    /** Spring with no bounce: settles softly. */
    fun <T> settle(stiffness: Float = 380f): FiniteAnimationSpec<T> =
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = stiffness)

    /** Fade up from below by a slice of the content height (modal layers, chips). */
    fun riseEnter(fraction: Float = 24f, duration: Int = SLOW): EnterTransition =
        fadeIn(tween(NORMAL, easing = Ease)) +
            slideInVertically(tween(duration, easing = Ease)) { (it / fraction).toInt() }

    /** Fade down by a slice of the content height. */
    fun sinkExit(fraction: Float = 24f, duration: Int = NORMAL): ExitTransition =
        fadeOut(tween(QUICK, easing = Leave)) +
            slideOutVertically(tween(duration, easing = Leave)) { (it / fraction).toInt() }

    /** Fade in from the side by a slice of the width (pushed pages). */
    fun slideInFrom(fraction: Float = 12f, duration: Int = SLOW): EnterTransition =
        fadeIn(tween(NORMAL, delayMillis = 30, easing = Ease)) +
            slideInHorizontally(tween(duration, easing = Ease)) { (it / fraction).toInt() }

    /** Fade out toward the side by a slice of the width. */
    fun slideOutTo(fraction: Float = 12f, duration: Int = NORMAL): ExitTransition =
        fadeOut(tween(QUICK, easing = Leave)) +
            slideOutHorizontally(tween(duration, easing = Leave)) { (it / fraction).toInt() }

    /** Pushed pages: the new page drifts in from the right (or back from the left), the old one fades away. */
    fun pageTransform(forward: Boolean): ContentTransform =
        (slideInFrom(if (forward) 14f else -22f) togetherWith slideOutTo(if (forward) -22f else 14f))

    /** Tabs: a plain calm cross-fade with a small upward drift. */
    fun tabTransform(): ContentTransform =
        (fadeIn(tween(NORMAL, delayMillis = 30, easing = Ease)) +
            slideInVertically(tween(SLOW, easing = Ease)) { it / 48 })
            .togetherWith(fadeOut(tween(QUICK, easing = Leave)))

    /** Now Playing views (player, lyrics, queue): a soft cross-fade with a tiny rise. */
    fun modeTransform(): ContentTransform =
        (fadeIn(tween(NORMAL, delayMillis = 40, easing = Ease)) +
            slideInVertically(tween(SLOW, easing = Ease)) { it / 44 })
            .togetherWith(fadeOut(tween(QUICK, easing = Leave)))
}
