package app.phonokeep.player.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.text.TextPaint
import android.util.LruCache
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import app.phonokeep.player.LaunchActions
import app.phonokeep.player.MainActivity
import app.phonokeep.player.R
import app.phonokeep.player.artwork.ArtworkLoader
import app.phonokeep.player.i18n.AppLocaleStore
import app.phonokeep.player.settings.AppSettings
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Draws and updates the home screen widgets. One provider covers four shapes,
 * chosen from the widget's current size:
 *
 *  - **compact** (about 2 x 2 cells): app note top right, song and artist at the
 *    bottom left, play / pause glyph at the bottom right;
 *  - **wide** (4 x 2 cells and wider): the same as compact with more room;
 *  - **pillar** (narrow and tall, about 2 x 4 cells): app note top right, then
 *    the song, artist and the previous / play-pause / next glyphs;
 *  - **tall** (4 x 3 cells and taller, and large square shapes): the same stack
 *    as pillar, with a wide gap that opens over the artwork.
 *
 * The song's artwork fills the whole card, sharp and in full colour (centre
 * cropped from the cover, never blurred). Only a soft shade toward the bottom
 * keeps the white song and artist readable on any cover. The app note is the
 * only mark at the top; the play / pause and skip glyphs are plain white icons
 * with no shape behind them. Text size, padding and glyph sizes follow the
 * card's size, so every shape and every resize stays in proportion. Text is
 * sized in dp, never in sp, so a large system font size never blows up the card.
 * The song and artist start small and are fit to the card with the real font:
 * a long text shrinks and wraps to more lines until the whole title and the
 * whole artist name are shown, at every widget size.
 * Each glyph is smaller than its touch box (the icon has inner padding), and the
 * play / pause glyph stays close to the skip glyphs instead of filling the card.
 *
 * The playback service pushes every state change through [updateAll] in the
 * same process, so a tap on the widget or in the app shows up with no visible
 * delay. The last snapshot is kept in its own preferences, so the widget still
 * shows the right song after a reboot or when the service is started again.
 */
object NowPlayingWidget {
    const val ACTION_TOGGLE = "app.phonokeep.player.widget.ACTION_TOGGLE"
    const val ACTION_NEXT = "app.phonokeep.player.widget.ACTION_NEXT"
    const val ACTION_PREVIOUS = "app.phonokeep.player.widget.ACTION_PREVIOUS"
    const val ACTION_OPEN_PLAYER = LaunchActions.OPEN_PLAYER

    private const val PREFS = "phonokeep_widget"
    private const val KEY_ID = "track_id"
    private const val KEY_TITLE = "title"
    private const val KEY_ARTIST = "artist"
    private const val KEY_URI = "uri"
    private const val KEY_PLAYING = "is_playing"
    private const val KEY_HAS_TRACK = "has_track"
    private const val KEY_DURATION = "duration"
    private const val KEY_POSITION = "position"

    /** The flat ink behind everything: idle cards, and the tone that cards without art are eased into. */
    private val Ink = 0xFF14121A.toInt()

    /** A light, even veil over the cover art (about a tenth of black): just a little dim, never dull. */
    private val ART_DIM = 0x1A000000

    /** Corner radius of the card in dp. */
    private const val CORNER_DP = 24f

    /** Smallest cover read for a widget, in px: small cards stay sharp, big ones ask for more. */
    private const val MIN_COVER_PX = 384
    private const val MAX_COVER_PX = 1280

    /** The four shapes of the widget. */
    private enum class Kind { Compact, Pillar, Wide, Tall }

    /** Room for the widget texts in dp: the column width both share and the height share of each. */
    private data class TextRoom(val columnDp: Float, val titleHeightDp: Float, val artistHeightDp: Float)

    /** Sizes of one card, all in dp, worked out from the card's size in dp. */
    private class Metrics(
        val padDp: Float,
        val brandDp: Float,
        val titleDp: Float,
        val artistDp: Float,
        val toggleDp: Float,
        val gapDp: Float,
        val skipDp: Float,
        val skipPadDp: Float,
    ) {
        /** Inner padding of the play / pause glyph, so the glyph never fills its touch box. */
        val togglePadDp: Float get() = toggleDp * GLYPH_PAD
    }

    /** Share of the play / pause box that stays empty around the glyph. */
    private const val GLYPH_PAD = 0.22f

    /** Weight of the song title and the artist line, as in the widget layouts. */
    private const val TITLE_WEIGHT = 690
    private const val ARTIST_WEIGHT = 480

    /** Smallest text size a long song or artist shrinks to, in dp. */
    private const val TITLE_MIN_DP = 7.5f
    private const val ARTIST_MIN_DP = 7f

    /** Share of the free height the title may take; the artist gets the rest. */
    private const val TITLE_SHARE = 0.60f

    /** Gap between the text column and the play / pause glyph, as in the compact and wide layouts. */
    private const val COMPACT_TOGGLE_GAP_DP = 6f
    private const val WIDE_TOGGLE_GAP_DP = 8f

    /** Generated backdrops, capped at 24 MB. */
    private val bitmaps = object : LruCache<String, Bitmap>(24 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = max(1, value.byteCount / 1024)
    }

    /** Saves the snapshot so the next update or a restart starts from the same state. */
    fun saveSnapshot(context: Context, snapshot: WidgetSnapshot) {
        prefs(context).edit()
            .putLong(KEY_ID, snapshot.trackId)
            .putString(KEY_TITLE, snapshot.title)
            .putString(KEY_ARTIST, snapshot.artist)
            .putString(KEY_URI, snapshot.uri)
            .putBoolean(KEY_PLAYING, snapshot.isPlaying)
            .putBoolean(KEY_HAS_TRACK, snapshot.hasTrack)
            .putLong(KEY_DURATION, snapshot.durationMs)
            .putLong(KEY_POSITION, snapshot.positionMs)
            .apply()
    }

    /** The saved snapshot, or the last saved queue as a paused card when none was saved yet. */
    fun loadSnapshot(context: Context): WidgetSnapshot {
        val p = prefs(context)
        if (p.contains(KEY_HAS_TRACK)) {
            return WidgetSnapshot(
                trackId = p.getLong(KEY_ID, 0L),
                title = p.getString(KEY_TITLE, "").orEmpty(),
                artist = p.getString(KEY_ARTIST, "").orEmpty(),
                uri = p.getString(KEY_URI, "").orEmpty(),
                isPlaying = p.getBoolean(KEY_PLAYING, false),
                hasTrack = p.getBoolean(KEY_HAS_TRACK, false),
                durationMs = p.getLong(KEY_DURATION, 0L),
                positionMs = p.getLong(KEY_POSITION, 0L),
            )
        }
        val last = AppSettings.lastQueue(context) ?: return WidgetSnapshot()
        if (last.items.isEmpty()) return WidgetSnapshot()
        val track = last.items.getOrNull(last.currentIndex.coerceIn(0, last.items.lastIndex)) ?: return WidgetSnapshot()
        return WidgetSnapshot(
            trackId = track.id,
            title = widgetTitleLabel(track.title),
            artist = widgetArtistLabel(track.artist),
            uri = track.uri,
            isPlaying = false,
            hasTrack = true,
            durationMs = track.durationMs,
            positionMs = last.positionMs.coerceAtLeast(0L),
        )
    }

    /**
     * The cover size in px for the placed widgets: the largest side any of them shows, so
     * the artwork has its full resolution on the biggest card and stays sharp on every
     * resize. Without a placed widget, a sensible default.
     */
    fun coverSizePx(context: Context): Int {
        val app = context.applicationContext
        val manager = AppWidgetManager.getInstance(app)
        val density = app.resources.displayMetrics.density
        val ids = manager.getAppWidgetIds(ComponentName(app, NowPlayingWidgetProvider::class.java))
        var largest = 0
        for (id in ids) {
            val options = runCatching { manager.getAppWidgetOptions(id) }.getOrNull() ?: continue
            val (widthDp, heightDp) = widgetSize(app, options)
            largest = max(largest, max(widthDp, heightDp))
        }
        if (largest <= 0) return MIN_COVER_PX
        return (largest * density).roundToInt().coerceIn(MIN_COVER_PX, MAX_COVER_PX)
    }

    /** Rebuilds every widget (or [onlyIds]) from the saved snapshot. */
    fun refreshFromSaved(context: Context, onlyIds: IntArray? = null) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = onlyIds ?: manager.getAppWidgetIds(ComponentName(context, NowPlayingWidgetProvider::class.java))
        if (ids.isEmpty()) return
        val snapshot = loadSnapshot(context)
        val cover = if (snapshot.hasTrack) {
            runCatching { ArtworkLoader.loadBitmapForUri(context, snapshot.uri, coverSizePx(context)) }.getOrNull()
        } else {
            null
        }
        for (id in ids) {
            runCatching { manager.updateAppWidget(id, buildViews(context, id, snapshot, cover)) }
        }
    }

    /** Pushes a new playback state to every placed widget. */
    fun updateAll(context: Context, snapshot: WidgetSnapshot, cover: Bitmap?) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, NowPlayingWidgetProvider::class.java))
        if (ids.isEmpty()) return
        for (id in ids) {
            runCatching { manager.updateAppWidget(id, buildViews(context, id, snapshot, cover)) }
        }
    }

    // --- Size and shape -------------------------------------------------------------

    /**
     * The widget's size in dp for the current orientation. A launcher reports the
     * range the widget takes in portrait and in landscape: the narrow, tall pair
     * (min width, max height) is portrait, the wide, short pair (max width, min
     * height) is landscape.
     */
    private fun widgetSize(context: Context, options: Bundle): Pair<Int, Int> {
        val minW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
        val maxW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0)
        val minH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
        val maxH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
        val landscape = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val width = (if (landscape) maxW.takeIf { it > 0 } ?: minW else minW.takeIf { it > 0 } ?: maxW).takeIf { it > 0 } ?: 300
        val height = (if (landscape) minH.takeIf { it > 0 } ?: maxH else maxH.takeIf { it > 0 } ?: minH).takeIf { it > 0 } ?: 125
        return width.coerceIn(80, 640) to height.coerceIn(80, 640)
    }

    /**
     * The shape for a size: narrow and tall gets the full controls, narrow and
     * short gets the compact card. A wider card gets the full controls when it has
     * real height (4 x 3 cells, 4 x 4 cells and larger squares); a short wide card
     * keeps the play / pause glyph beside the song only, like compact.
     */
    private fun kindFor(widthDp: Int, heightDp: Int): Kind = when {
        widthDp < 225 && heightDp >= 260 -> Kind.Pillar
        widthDp < 225 -> Kind.Compact
        heightDp >= 200 && heightDp * 1.6f >= widthDp -> Kind.Tall
        else -> Kind.Wide
    }

    private fun layoutOf(kind: Kind): Int = when (kind) {
        Kind.Compact -> R.layout.widget_now_playing_compact
        Kind.Pillar -> R.layout.widget_now_playing_pillar
        Kind.Wide -> R.layout.widget_now_playing
        Kind.Tall -> R.layout.widget_now_playing_tall
    }

    /**
     * Text, glyph and padding sizes for a card. Every value grows with the card and is
     * held between a smallest and a largest sensible size, so the same layout reads well
     * from the smallest 2 x 2 card to a large square, and every resize stays in proportion.
     * The factors stay modest so small cards keep a quiet, readable scale: text never
     * takes more than a small share of the card, and the play / pause box stays close to
     * the size of the song line instead of dwarfing it.
     */
    private fun metricsFor(kind: Kind, widthDp: Int, heightDp: Int): Metrics = when (kind) {
        Kind.Compact -> {
            val s = min(widthDp, heightDp).toFloat()
            Metrics(
                padDp = (s * 0.095f).coerceIn(10f, 16f),
                brandDp = (s * 0.085f).coerceIn(10f, 14f),
                titleDp = (s * 0.080f).coerceIn(9.5f, 12.5f),
                artistDp = (s * 0.062f).coerceIn(8.5f, 10.5f),
                toggleDp = (s * 0.22f).coerceIn(26f, 38f),
                gapDp = 0f,
                skipDp = 0f,
                skipPadDp = 0f,
            )
        }
        Kind.Wide -> {
            val w = widthDp.toFloat()
            val h = heightDp.toFloat()
            Metrics(
                padDp = (h * 0.105f).coerceIn(11f, 20f),
                brandDp = (h * 0.115f).coerceIn(12f, 20f),
                titleDp = min(w * 0.048f, h * 0.105f).coerceIn(10.5f, 15f),
                artistDp = min(w * 0.034f, h * 0.075f).coerceIn(8.5f, 11f),
                toggleDp = (h * 0.30f).coerceIn(30f, 50f),
                gapDp = 0f,
                skipDp = 0f,
                skipPadDp = 0f,
            )
        }
        Kind.Pillar -> {
            val w = widthDp.toFloat()
            val toggle = (w * 0.27f).coerceIn(28f, 46f)
            val skip = toggle * 0.80f
            Metrics(
                padDp = (w * 0.095f).coerceIn(10f, 18f),
                brandDp = (w * 0.095f).coerceIn(10f, 16f),
                titleDp = (w * 0.092f).coerceIn(9.5f, 14f),
                artistDp = (w * 0.068f).coerceIn(8.5f, 10.5f),
                toggleDp = toggle,
                gapDp = (toggle * 0.26f).coerceIn(6f, 12f),
                skipDp = skip,
                skipPadDp = skip * 0.22f,
            )
        }
        Kind.Tall -> {
            val s = min(widthDp, heightDp).toFloat()
            val toggle = (s * 0.16f).coerceIn(32f, 50f)
            val skip = toggle * 0.86f
            Metrics(
                padDp = (s * 0.070f).coerceIn(12f, 24f),
                brandDp = (s * 0.068f).coerceIn(12f, 20f),
                titleDp = min(widthDp * 0.048f, heightDp * 0.060f).coerceIn(10.5f, 15f),
                artistDp = min(widthDp * 0.034f, heightDp * 0.042f).coerceIn(8.5f, 11f),
                toggleDp = toggle,
                gapDp = (toggle * 0.28f).coerceIn(7f, 14f),
                skipDp = skip,
                skipPadDp = skip * 0.22f,
            )
        }
    }

    /**
     * The space the song and artist texts get, in dp, on a card of [widthDp] by [heightDp]:
     * the column beside the play / pause glyph on compact and wide cards, or the full
     * content width on pillar and tall cards; and the free height left above the controls,
     * with 60% for the title and 40% for the artist.
     */
    private fun textRoomFor(kind: Kind, widthDp: Int, heightDp: Int, m: Metrics): TextRoom {
        val w = widthDp.toFloat()
        val h = heightDp.toFloat()
        val columnDp = when (kind) {
            Kind.Compact -> w - 2 * m.padDp - m.toggleDp - COMPACT_TOGGLE_GAP_DP
            Kind.Wide -> w - 2 * m.padDp - m.toggleDp - WIDE_TOGGLE_GAP_DP
            Kind.Pillar, Kind.Tall -> w - 2 * m.padDp
        }.coerceAtLeast(16f)
        val freeDp = when (kind) {
            Kind.Compact, Kind.Wide -> h - 2 * m.padDp - m.brandDp
            Kind.Pillar, Kind.Tall -> h - 2 * m.padDp - m.brandDp - m.gapDp - m.toggleDp
        }.coerceAtLeast(16f)
        return TextRoom(
            columnDp = columnDp,
            titleHeightDp = freeDp * TITLE_SHARE,
            artistHeightDp = freeDp * (1f - TITLE_SHARE),
        )
    }

    /**
     * Picks the size and line count for one widget text with the real font, so the whole
     * text fits its column and its height share: the base size, or smaller for a long
     * text, wrapped to as many lines as it needs. The title's negative letter spacing is
     * left out of the measure, which only makes the measured width a little wider than
     * the drawn text, so the fit stays on the safe side.
     */
    private fun fitTextFor(
        app: Context,
        text: String,
        weight: Int,
        baseDp: Float,
        minDp: Float,
        widthDp: Float,
        maxHeightDp: Float,
    ): WidgetTextFit {
        val density = app.resources.displayMetrics.density
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG)
        val font = runCatching { app.resources.getFont(R.font.allo_variable) }.getOrNull()
        paint.typeface = if (font != null) {
            Typeface.create(font, weight, false)
        } else {
            Typeface.create(Typeface.DEFAULT, if (weight >= 600) Typeface.BOLD else Typeface.NORMAL)
        }
        paint.textSize = baseDp * density
        val fm = paint.fontMetrics
        // Line height as a share of the text size, read from the font itself.
        val lineHeight = ((fm.descent - fm.ascent + fm.leading) / paint.textSize).coerceIn(1.05f, 1.8f)
        val fitWidthDp = (widthDp - 1f).coerceAtLeast(8f)
        return fitWidgetText(text, baseDp, minDp, fitWidthDp, maxHeightDp, lineHeight) { s, sizeDp ->
            paint.textSize = sizeDp * density
            paint.measureText(s) / density
        }
    }

    // --- RemoteViews ---------------------------------------------------------------

    private fun buildViews(context: Context, widgetId: Int, snapshot: WidgetSnapshot, cover: Bitmap?): RemoteViews {
        val app = context.applicationContext
        val manager = AppWidgetManager.getInstance(app)
        val options = manager.getAppWidgetOptions(widgetId)
        val density = app.resources.displayMetrics.density
        val (widthDp, heightDp) = widgetSize(app, options)
        val kind = kindFor(widthDp, heightDp)
        val widthPx = (widthDp * density).toInt().coerceAtLeast(1)
        val heightPx = (heightDp * density).toInt().coerceAtLeast(1)

        val night = (app.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val accent = AppSettings.accentColorState
        val accentArgb = (if (night) accent.dark.accent else accent.light.accent).toArgb()
        val deepArgb = (if (night) accent.dark.deep else accent.light.deep).toArgb()

        val views = RemoteViews(app.packageName, layoutOf(kind))
        val hasTrack = snapshot.hasTrack
        val playing = hasTrack && snapshot.isPlaying
        val art = if (hasTrack) cover else null
        val withControls = kind == Kind.Pillar || kind == Kind.Tall
        val metrics = metricsFor(kind, widthDp, heightDp)

        // Backdrop: the cover itself, centre-cropped and sharp, dimmed a little over the
        // whole card so the controls stay clear on bright covers, with a soft shade toward
        // the bottom for the text. Without a cover, a plain deep tone fills the card.
        val baseTone = blend(Ink, if (hasTrack) deepArgb else accentArgb, if (hasTrack) 0.34f else 0.12f)
        val backdropKey = "s2:${snapshot.trackId}:$hasTrack:${if (art != null) 1 else 0}:${widthPx}x$heightPx:$baseTone"
        val backdrop = bitmaps.get(backdropKey)
            ?: backdropBitmap(widthPx, heightPx, CORNER_DP * density, art, baseTone).also { bitmaps.put(backdropKey, it) }
        views.setImageViewBitmap(R.id.widget_backdrop, backdrop)

        // Song and artist (or the idle invitation). The base sizes are small and in dp, not
        // sp, so the system font size never changes the widget's layout. Each text is then
        // fit to the room that is left: it shrinks and, when it must, wraps to more lines,
        // so the whole title and the whole artist name show on every card size.
        // The widget text follows the app language on Android 12 and older too.
        val text = AppLocaleStore.localizedContext(app)
        val titleText = if (hasTrack) widgetTitleLabel(snapshot.title) else text.getString(R.string.ui_0381)
        val artistText = if (hasTrack) widgetArtistLabel(snapshot.artist) else text.getString(R.string.ui_0382)
        val room = textRoomFor(kind, widthDp, heightDp, metrics)
        val titleFit = fitTextFor(app, titleText, TITLE_WEIGHT, metrics.titleDp, TITLE_MIN_DP, room.columnDp, room.titleHeightDp)
        val artistFit = fitTextFor(app, artistText, ARTIST_WEIGHT, metrics.artistDp, ARTIST_MIN_DP, room.columnDp, room.artistHeightDp)
        views.setTextViewText(R.id.widget_title, titleText)
        views.setTextViewText(R.id.widget_artist, artistText)
        views.setTextViewTextSize(R.id.widget_title, TypedValue.COMPLEX_UNIT_DIP, titleFit.sizeDp)
        views.setTextViewTextSize(R.id.widget_artist, TypedValue.COMPLEX_UNIT_DIP, artistFit.sizeDp)
        views.setInt(R.id.widget_title, "setMaxLines", titleFit.lines)
        views.setInt(R.id.widget_artist, "setMaxLines", artistFit.lines)

        // Padding around the content, the app note in the top right corner and its size.
        val padPx = (metrics.padDp * density).roundToInt()
        views.setViewPadding(R.id.widget_content, padPx, padPx, padPx, padPx)
        // Sizing individual views inside a widget needs Android 12; Android 11 keeps the layout sizes.
        val sizesViews = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        if (sizesViews) {
            views.setViewLayoutWidth(R.id.widget_brand, metrics.brandDp, TypedValue.COMPLEX_UNIT_DIP)
            views.setViewLayoutHeight(R.id.widget_brand, metrics.brandDp, TypedValue.COMPLEX_UNIT_DIP)
        }

        // The play / pause glyph alone: a plain white icon, no badge behind it, sized to the card.
        views.setImageViewResource(R.id.widget_toggle, if (playing) R.drawable.ic_widget_pause else R.drawable.ic_widget_play)
        if (sizesViews) {
            views.setViewLayoutWidth(R.id.widget_toggle, metrics.toggleDp, TypedValue.COMPLEX_UNIT_DIP)
            views.setViewLayoutHeight(R.id.widget_toggle, metrics.toggleDp, TypedValue.COMPLEX_UNIT_DIP)
        }
        // The touch box keeps its size; the glyph inside is padded so it stays small and quiet.
        val togglePad = (metrics.togglePadDp * density).roundToInt()
        views.setViewPadding(R.id.widget_toggle, togglePad, togglePad, togglePad, togglePad)
        views.setContentDescription(R.id.widget_toggle, text.getString(if (playing) R.string.ui_0268 else R.string.ui_0102))

        // The pillar and tall cards carry the previous and next glyphs under the song.
        if (withControls) {
            val skips = if (hasTrack) View.VISIBLE else View.GONE
            views.setViewVisibility(R.id.widget_previous, skips)
            views.setViewVisibility(R.id.widget_next, skips)
            // The gap above the controls and the boxes around the skip glyphs follow the
            // same scale as the glyphs, so the row stays centred and never clips.
            if (sizesViews) {
                views.setViewLayoutHeight(R.id.widget_controls_gap, metrics.gapDp, TypedValue.COMPLEX_UNIT_DIP)
                for (box in intArrayOf(R.id.widget_previous_box, R.id.widget_next_box)) {
                    views.setViewLayoutHeight(box, metrics.toggleDp, TypedValue.COMPLEX_UNIT_DIP)
                }
            }
            for (id in intArrayOf(R.id.widget_previous, R.id.widget_next)) {
                if (sizesViews) {
                    views.setViewLayoutWidth(id, metrics.skipDp, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutHeight(id, metrics.skipDp, TypedValue.COMPLEX_UNIT_DIP)
                }
                val skipPad = (metrics.skipPadDp * density).roundToInt()
                views.setViewPadding(id, skipPad, skipPad, skipPad, skipPad)
            }
        }

        // Taps: the card and its texts open the player (or the app when idle); the glyphs drive playback.
        val open = if (hasTrack) openPlayerIntent(app) else openAppIntent(app)
        views.setOnClickPendingIntent(R.id.widget_root, open)
        views.setOnClickPendingIntent(R.id.widget_title, open)
        views.setOnClickPendingIntent(R.id.widget_artist, open)
        views.setOnClickPendingIntent(R.id.widget_toggle, actionIntent(app, ACTION_TOGGLE, 1))
        if (withControls) {
            views.setOnClickPendingIntent(R.id.widget_previous, actionIntent(app, ACTION_PREVIOUS, 2))
            views.setOnClickPendingIntent(R.id.widget_next, actionIntent(app, ACTION_NEXT, 3))
        }
        return views
    }

    private fun openPlayerIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_OPEN_PLAYER
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        return PendingIntent.getActivity(
            context,
            10,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    /** Opens the app with no action, used when nothing is playing. */
    private fun openAppIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        return PendingIntent.getActivity(
            context,
            11,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun actionIntent(context: Context, action: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, NowPlayingWidgetProvider::class.java).setAction(action)
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    // --- Colours and drawing ------------------------------------------------------

    /** [base] moved [amount] of the way toward [tint]. */
    private fun blend(base: Int, tint: Int, amount: Float): Int {
        fun channel(shift: Int): Int {
            val b = (base shr shift) and 0xFF
            val t = (tint shr shift) and 0xFF
            return (b + (t - b) * amount).toInt().coerceIn(0, 255)
        }
        return Color.rgb(channel(16), channel(8), channel(0))
    }

    private fun roundedPath(width: Float, height: Float, radius: Float): Path = Path().apply {
        addRoundRect(RectF(0f, 0f, width, height), radius, radius, Path.Direction.CW)
    }

    /** The part of [cover] that fills a [widthPx] x [heightPx] card: the largest centred crop of the same aspect. */
    private fun centerCropRect(cover: Bitmap, widthPx: Int, heightPx: Int): Rect {
        val aspect = widthPx.toFloat() / heightPx.toFloat()
        return if (cover.width.toFloat() / cover.height.toFloat() > aspect) {
            val sw = (cover.height * aspect).roundToInt().coerceIn(1, cover.width)
            val left = (cover.width - sw) / 2
            Rect(left, 0, left + sw, cover.height)
        } else {
            val sh = (cover.width / aspect).roundToInt().coerceIn(1, cover.height)
            val top = (cover.height - sh) / 2
            Rect(0, top, cover.width, top + sh)
        }
    }

    /**
     * The card itself: the artwork in full sharpness, centre-cropped to the card, with a
     * light dim over the whole picture (about a tenth of black) so the controls stay clear
     * on bright covers, then a soft shade that keeps the middle open and deepens toward
     * the bottom under the title and glyphs, so white text reads on any cover. The dim is
     * kept light on purpose: the cover stays bright and colourful. With no cover the
     * [tone] fills the card. The corners are rounded here, so the launcher's crop always
     * shows a clean edge.
     */
    private fun backdropBitmap(widthPx: Int, heightPx: Int, cornerPx: Float, cover: Bitmap?, tone: Int): Bitmap {
        val out = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.save()
        canvas.clipPath(roundedPath(widthPx.toFloat(), heightPx.toFloat(), cornerPx.coerceAtMost(min(widthPx, heightPx) / 2f)))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (cover != null) {
            canvas.drawBitmap(cover, centerCropRect(cover, widthPx, heightPx), RectF(0f, 0f, widthPx.toFloat(), heightPx.toFloat()), paint)
            // A light even veil over the whole cover: a little dim, never dull.
            paint.shader = null
            paint.color = ART_DIM
            canvas.drawRect(0f, 0f, widthPx.toFloat(), heightPx.toFloat(), paint)
            paint.shader = LinearGradient(
                0f, 0f, 0f, heightPx.toFloat(),
                intArrayOf(0x45000000.toInt(), 0x14000000, 0x00000000, 0x33000000, 0x9E000000.toInt()),
                floatArrayOf(0f, 0.2f, 0.42f, 0.68f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawRect(0f, 0f, widthPx.toFloat(), heightPx.toFloat(), paint)
        } else {
            paint.color = tone
            paint.alpha = 0xFF
            canvas.drawRect(0f, 0f, widthPx.toFloat(), heightPx.toFloat(), paint)
        }
        canvas.restore()
        return out
    }
}
