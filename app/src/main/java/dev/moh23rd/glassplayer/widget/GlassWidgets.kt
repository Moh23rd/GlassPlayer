package dev.moh23rd.glassplayer.widget

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceComposable
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent

/**
 * Base for the Glass Player widgets. Loads the saved widget snapshot, the
 * widget settings and the song's local cover art, then draws the composable
 * inside [provideContent]. Widgets run in the launcher process with no
 * service, so everything they draw comes from the saved snapshot and local
 * files; nothing touches the network.
 */
abstract class GlassWidget : GlanceAppWidget() {
    protected suspend fun provideGlassContent(
        context: Context,
        content: @Composable @GlanceComposable (WidgetSnapshot, Bitmap?, WidgetSettings) -> Unit,
    ) {
        val app = context.applicationContext
        WidgetStore.ensureLoaded(app)
        WidgetSettingsStore.ensureLoaded(app)
        val snapshot = WidgetStore.snapshot
        val art = loadWidgetArtwork(app, snapshot)
        val settings = WidgetSettingsStore.settings
        provideContent {
            content(snapshot, art, settings)
        }
    }
}

/** 4x1 bar widget: cover, song, progress and play/pause with next. */
class BarWidget : GlassWidget() {
    override val sizeMode: SizeMode = SizeMode.Single

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideGlassContent(context) { snapshot, art, settings ->
            BarWidgetContent(snapshot, art, settings)
        }
    }
}

/** 4x2 controls widget: full controls with shuffle and repeat. */
class ControlsWidget : GlassWidget() {
    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(DpSize(250.dp, 110.dp), DpSize(320.dp, 150.dp)),
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideGlassContent(context) { snapshot, art, settings ->
            ControlsWidgetContent(snapshot, art, settings)
        }
    }
}

/** 2x2 grid widget: cover and song with playback controls. */
class GridWidget : GlassWidget() {
    override val sizeMode: SizeMode = SizeMode.Single

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideGlassContent(context) { snapshot, art, settings ->
            GridWidgetContent(snapshot, art, settings)
        }
    }
}

/** Pill widget: 2x1 and 4x1 sizes, chosen from the widget width. */
class PillWidget : GlassWidget() {
    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(DpSize(120.dp, 44.dp), DpSize(250.dp, 44.dp), DpSize(320.dp, 44.dp)),
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideGlassContent(context) { snapshot, art, settings ->
            PillWidgetContent(snapshot, art, settings)
        }
    }
}

/** Live lyrics widget: the current and next synced line, with play/pause. */
class LyricsWidget : GlassWidget() {
    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(DpSize(250.dp, 100.dp), DpSize(320.dp, 140.dp)),
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideGlassContent(context) { snapshot, art, settings ->
            LyricsWidgetContent(snapshot, art, settings)
        }
    }
}

/** The home-screen receiver for the 4x1 bar widget. */
class BarWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = BarWidget()
}

/** The home-screen receiver for the 4x2 controls widget. */
class ControlsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ControlsWidget()
}

/** The home-screen receiver for the 2x2 grid widget. */
class GridWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = GridWidget()
}

/** The home-screen receiver for the pill widget (2x1 and 4x1). */
class PillWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = PillWidget()
}

/** The home-screen receiver for the live lyrics widget. */
class LyricsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = LyricsWidget()
}
