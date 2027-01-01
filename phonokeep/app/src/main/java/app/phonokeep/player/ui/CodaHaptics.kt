package app.phonokeep.player.ui

import android.view.HapticFeedbackConstants
import android.view.View
import app.phonokeep.player.settings.AppSettings

/**
 * Soft, short haptic ticks for taps and gestures, behind the Haptic feedback
 * switch in Settings. Every tick uses one of the phone's own short haptic
 * effects, so the feel is light and follows the phone maker's tuning: the
 * "context click" tick for a tap, the soft "gesture end" pulse when a swipe
 * lands. Nothing plays while the switch is off.
 */
object CodaHaptics {
    /** A soft tick for a tap on a button, row, card or switch. */
    fun tick(view: View?) {
        play(view, HapticFeedbackConstants.CONTEXT_CLICK)
    }

    /** A soft pulse for the end of a gesture: a swipe that changed the song or closed a page. */
    fun gesture(view: View?) {
        play(view, HapticFeedbackConstants.GESTURE_END)
    }

    /** A short tick for each step of a drag: a queue row passing another row. */
    fun step(view: View?) {
        play(view, HapticFeedbackConstants.CLOCK_TICK)
    }

    /** A short tick for each row a picker wheel turns past, like a real dial. */
    fun wheelStep(view: View?) {
        play(view, HapticFeedbackConstants.CLOCK_TICK)
    }

    /** A soft tick when a picker wheel comes to rest on a value. */
    fun wheelSettle(view: View?) {
        play(view, HapticFeedbackConstants.CONTEXT_CLICK)
    }

    private fun play(view: View?, effect: Int) {
        if (view == null || !AppSettings.hapticFeedbackState) return
        runCatching { view.performHapticFeedback(effect) }
    }
}
