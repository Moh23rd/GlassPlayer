package dev.moh23rd.glassplayer.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.glance.appwidget.GlanceAppWidgetReceiver

/**
 * Asks the launcher to pin one Glass Player widget on the home screen. When
 * the launcher does not support pin requests, [isSupported] is false and
 * Settings tells the listener to add widgets from the launcher instead.
 */
object WidgetPinner {
    /** The receiver that hosts [kind]. */
    fun receiverFor(kind: WidgetKind): Class<out GlanceAppWidgetReceiver> = when (kind) {
        WidgetKind.Bar -> BarWidgetReceiver::class.java
        WidgetKind.Controls -> ControlsWidgetReceiver::class.java
        WidgetKind.Grid -> GridWidgetReceiver::class.java
        WidgetKind.Pill -> PillWidgetReceiver::class.java
        WidgetKind.Lyrics -> LyricsWidgetReceiver::class.java
    }

    /** True when the launcher supports the Android pin-widget request. */
    fun isSupported(context: Context): Boolean =
        runCatching { AppWidgetManager.getInstance(context).isRequestPinAppWidgetSupported }.getOrDefault(false)

    /** Asks the launcher to pin [kind]; returns true when the request was sent. */
    fun requestPin(context: Context, kind: WidgetKind): Boolean {
        val manager = runCatching { AppWidgetManager.getInstance(context) }.getOrNull() ?: return false
        if (!manager.isRequestPinAppWidgetSupported) return false
        val component = ComponentName(context.applicationContext, receiverFor(kind))
        return runCatching { manager.requestPinAppWidget(component, null, null) }.getOrDefault(false)
    }
}
