package app.nacre.player.widget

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
import android.graphics.drawable.Drawable
import android.util.LruCache
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import app.nacre.player.LaunchActions
import app.nacre.player.MainActivity
import app.nacre.player.R
import app.nacre.player.artwork.ArtworkLoader
import app.nacre.player.settings.AppSettings
import app.nacre.player.ui.theme.CodaAccent
import kotlin.math.max
import kotlin.math.min

/**
 * Draws and updates the single home screen widget: a Now Playing card that
 * looks like the player (soft cover backdrop, cover tile, title, artist, a
 * thin progress line and previous / play-pause / next) or a calm brand card
 * when nothing is queued.
 *
 * The playback service pushes every state change through [updateAll] in the
 * same process, and ticks the progress line once a second through
 * [updateProgress], so a tap on the widget or in the app shows up with no
 * visible delay. The last snapshot is kept in its own preferences, so the
 * widget still shows the right song after a reboot or when the service is
 * started again.
 */
object NowPlayingWidget {
    const val ACTION_TOGGLE = "app.nacre.player.widget.ACTION_TOGGLE"
    const val ACTION_NEXT = "app.nacre.player.widget.ACTION_NEXT"
    const val ACTION_PREVIOUS = "app.nacre.player.widget.ACTION_PREVIOUS"
    const val ACTION_OPEN_PLAYER = LaunchActions.OPEN_PLAYER

    private const val PREFS = "nacre_widget"
    private const val KEY_ID = "track_id"
    private const val KEY_TITLE = "title"
    private const val KEY_ARTIST = "artist"
    private const val KEY_URI = "uri"
    private const val KEY_PLAYING = "is_playing"
    private const val KEY_HAS_TRACK = "has_track"
    private const val KEY_DURATION = "duration"
    private const val KEY_POSITION = "position"

    /** Generated bitmaps (backdrops, cover tiles, play badges), capped at 10 MB. */
    private val bitmaps = object : LruCache<String, Bitmap>(10 * 1024) {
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

    /** Rebuilds every widget (or [onlyIds]) from the saved snapshot. */
    fun refreshFromSaved(context: Context, onlyIds: IntArray? = null) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = onlyIds ?: manager.getAppWidgetIds(ComponentName(context, NowPlayingWidgetProvider::class.java))
        if (ids.isEmpty()) return
        val snapshot = loadSnapshot(context)
        val cover = if (snapshot.hasTrack) {
            runCatching { ArtworkLoader.loadBitmapForUri(context, snapshot.uri, 360) }.getOrNull()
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

    /** Moves only the progress line, for the once-a-second tick while music plays. */
    fun updateProgress(context: Context, positionMs: Long, durationMs: Long) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, NowPlayingWidgetProvider::class.java))
        if (ids.isEmpty()) return
        val perMille = widgetProgressPerMille(positionMs, durationMs) ?: return
        val partial = RemoteViews(context.packageName, R.layout.widget_now_playing)
        partial.setProgressBar(R.id.widget_progress, WIDGET_PROGRESS_MAX, perMille, false)
        runCatching { manager.partiallyUpdateAppWidget(ids, partial) }
    }

    // --- RemoteViews ---------------------------------------------------------------

    private fun buildViews(context: Context, widgetId: Int, snapshot: WidgetSnapshot, cover: Bitmap?): RemoteViews {
        val app = context.applicationContext
        val manager = AppWidgetManager.getInstance(app)
        val options = manager.getAppWidgetOptions(widgetId)
        val density = app.resources.displayMetrics.density
        // Launchers report a size range per orientation; the middle of the range is a good guess.
        val minW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
        val maxW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0)
        val minH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
        val maxH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
        val widthDp = (if (minW > 0 && maxW > 0) (minW + maxW) / 2 else maxOf(minW, maxW)).takeIf { it > 0 } ?: 300
        val heightDp = (if (minH > 0 && maxH > 0) (minH + maxH) / 2 else maxOf(minH, maxH)).takeIf { it > 0 } ?: 125
        val widthPx = (widthDp.coerceIn(180, 640) * density).toInt().coerceAtLeast(180)
        val heightPx = (heightDp.coerceIn(80, 420) * density).toInt().coerceAtLeast(80)

        val night = (app.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val accent = AppSettings.accentColorState
        val accentArgb = (if (night) accent.dark.accent else accent.light.accent).toArgb()
        val deepArgb = (if (night) accent.dark.deep else accent.light.deep).toArgb()

        val views = RemoteViews(app.packageName, R.layout.widget_now_playing)

        // Backdrop: the blurred cover under a dark veil, or the brand gradient when idle.
        val backdropKey = if (snapshot.hasTrack && cover != null) {
            "b:${snapshot.trackId}:${widthPx}x$heightPx:$accentArgb"
        } else {
            "brand:$widthPx x $heightPx:$accentArgb".replace(" ", "")
        }
        val backdrop = bitmaps.get(backdropKey) ?: backdropBitmap(
            widthPx = widthPx,
            heightPx = heightPx,
            cornerPx = 26f * density,
            cover = if (snapshot.hasTrack) cover else null,
            accent = accentArgb,
            deep = deepArgb,
        ).also { bitmaps.put(backdropKey, it) }
        views.setImageViewBitmap(R.id.widget_backdrop, backdrop)

        // Cover tile: the song's cover, or the accent brand tile with the double note when idle.
        val coverSizePx = (84f * density).toInt().coerceAtLeast(96)
        val coverKey = "c:${snapshot.trackId}:$coverSizePx:$accentArgb"
        val coverTile = if (snapshot.hasTrack && cover != null) {
            bitmaps.get(coverKey) ?: coverTileBitmap(cover, coverSizePx, 16f * density).also { bitmaps.put(coverKey, it) }
        } else {
            brandKey(coverSizePx, accentArgb).let { key ->
                bitmaps.get(key) ?: brandTileBitmap(app, coverSizePx, 16f * density, accentArgb, deepArgb).also { bitmaps.put(key, it) }
            }
        }
        views.setImageViewBitmap(R.id.widget_cover, coverTile)
        // The preview layout paints a fallback behind the cover; clear it so the rounded tile shows the backdrop.
        views.setInt(R.id.widget_cover, "setBackgroundColor", Color.TRANSPARENT)

        if (snapshot.hasTrack) {
            views.setTextViewText(R.id.widget_title, widgetTitleLabel(snapshot.title))
            views.setTextViewText(R.id.widget_artist, widgetArtistLabel(snapshot.artist))
        } else {
            views.setTextViewText(R.id.widget_title, app.getString(R.string.ui_0381))
            views.setTextViewText(R.id.widget_artist, app.getString(R.string.ui_0382))
        }

        // Play / pause badge, drawn as a round accent button with the transport glyph.
        val badgePx = (38f * density).toInt().coerceAtLeast(48)
        val playing = snapshot.hasTrack && snapshot.isPlaying
        val badgeKey = "t:$accentArgb:${if (playing) 1 else 0}:$badgePx"
        val badge = bitmaps.get(badgeKey) ?: toggleBadgeBitmap(app, badgePx, accentArgb, playing).also { bitmaps.put(badgeKey, it) }
        views.setImageViewBitmap(R.id.widget_toggle, badge)
        views.setViewPadding(R.id.widget_toggle, 0, 0, 0, 0)
        views.setContentDescription(
            R.id.widget_toggle,
            app.getString(if (playing) R.string.ui_0268 else R.string.ui_0102),
        )

        val perMille = if (snapshot.hasTrack) widgetProgressPerMille(snapshot.positionMs, snapshot.durationMs) else null
        if (perMille != null) {
            views.setViewVisibility(R.id.widget_progress, View.VISIBLE)
            views.setProgressBar(R.id.widget_progress, WIDGET_PROGRESS_MAX, perMille, false)
        } else {
            views.setViewVisibility(R.id.widget_progress, View.INVISIBLE)
        }
        val skipVisibility = if (snapshot.hasTrack) View.VISIBLE else View.INVISIBLE
        views.setViewVisibility(R.id.widget_previous, skipVisibility)
        views.setViewVisibility(R.id.widget_next, skipVisibility)

        // Taps: the card opens the player; the three controls drive playback directly.
        val open = openPlayerIntent(app)
        views.setOnClickPendingIntent(R.id.widget_root, open)
        views.setOnClickPendingIntent(R.id.widget_cover, open)
        views.setOnClickPendingIntent(R.id.widget_title, open)
        views.setOnClickPendingIntent(R.id.widget_artist, open)
        views.setOnClickPendingIntent(R.id.widget_toggle, actionIntent(app, ACTION_TOGGLE, 1))
        views.setOnClickPendingIntent(R.id.widget_previous, actionIntent(app, ACTION_PREVIOUS, 2))
        views.setOnClickPendingIntent(R.id.widget_next, actionIntent(app, ACTION_NEXT, 3))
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

    private fun brandKey(sizePx: Int, accent: Int) = "brand-tile:$sizePx:$accent"

    // --- Bitmap drawing -------------------------------------------------------------

    private fun roundedPath(width: Float, height: Float, radius: Float): Path = Path().apply {
        addRoundRect(RectF(0f, 0f, width, height), radius, radius, Path.Direction.CW)
    }

    /** The cover cropped to a square (or whatever the card shape is) with rounded corners. */
    private fun coverTileBitmap(source: Bitmap, sizePx: Int, cornerPx: Float): Bitmap {
        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.save()
        canvas.clipPath(roundedPath(sizePx.toFloat(), sizePx.toFloat(), cornerPx))
        val side = min(source.width, source.height)
        val src = Rect((source.width - side) / 2, (source.height - side) / 2, (source.width + side) / 2, (source.height + side) / 2)
        canvas.drawBitmap(source, src, Rect(0, 0, sizePx, sizePx), paint)
        canvas.restore()
        return out
    }

    /** The accent gradient tile with the white double note: used when nothing is playing. */
    private fun brandTileBitmap(context: Context, sizePx: Int, cornerPx: Float, accent: Int, deep: Int): Bitmap {
        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.save()
        canvas.clipPath(roundedPath(sizePx.toFloat(), sizePx.toFloat(), cornerPx))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, sizePx.toFloat(), sizePx.toFloat(), accent, deep, Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, sizePx.toFloat(), sizePx.toFloat(), paint)
        tintedGlyph(context, R.drawable.ic_notification)?.let { glyph ->
            val mark = (sizePx * 0.58f).toInt()
            val left = (sizePx - mark) / 2
            val top = (sizePx - mark) / 2
            glyph.setBounds(left, top, left + mark, top + mark)
            glyph.draw(canvas)
        }
        canvas.restore()
        return out
    }

    /** The round accent play/pause button of the widget. */
    private fun toggleBadgeBitmap(context: Context, sizePx: Int, accent: Int, playing: Boolean): Bitmap {
        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent }
        val r = sizePx / 2f
        canvas.drawCircle(r, r, r, paint)
        tintedGlyph(context, if (playing) R.drawable.ic_widget_pause else R.drawable.ic_widget_play)?.let { glyph ->
            val glyphSize = (sizePx * 0.46f).toInt()
            val left = (sizePx - glyphSize) / 2 + (if (playing) 0 else sizePx / 24)
            val top = (sizePx - glyphSize) / 2
            glyph.setBounds(left, top, left + glyphSize, top + glyphSize)
            glyph.draw(canvas)
        }
        return out
    }

    private fun tintedGlyph(context: Context, resId: Int): Drawable? {
        val drawable = ContextCompat.getDrawable(context, resId)?.mutate() ?: return null
        drawable.setTint(Color.WHITE)
        return drawable
    }

    /**
     * The card backdrop: the cover blurred with a cheap shrink-and-stretch pass and
     * darkened toward the text, or the brand gradient when there is no cover.
     */
    private fun backdropBitmap(widthPx: Int, heightPx: Int, cornerPx: Float, cover: Bitmap?, accent: Int, deep: Int): Bitmap {
        val out = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.save()
        canvas.clipPath(roundedPath(widthPx.toFloat(), heightPx.toFloat(), cornerPx.coerceAtMost(min(widthPx, heightPx) / 2f)))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (cover != null) {
            // Shrink the cover to a tiny tile, then stretch it back over the card: a soft, fast blur.
            val side = min(cover.width, cover.height)
            val square = Bitmap.createBitmap(cover, (cover.width - side) / 2, (cover.height - side) / 2, side, side)
            val tiny = Bitmap.createScaledBitmap(square, 28, 28, true)
            val scale = max(widthPx / 28f, heightPx / 28f) * 1.08f
            val dw = 28f * scale
            val dh = 28f * scale
            val left = (widthPx - dw) / 2f
            val top = (heightPx - dh) / 2f
            canvas.drawBitmap(tiny, null, RectF(left, top, left + dw, top + dh), paint)
            // A dark veil, heavier on the right where the song text sits.
            paint.shader = LinearGradient(
                0f, 0f, widthPx.toFloat(), 0f,
                intArrayOf(0x59000000, 0xA8000000.toInt()),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawRect(0f, 0f, widthPx.toFloat(), heightPx.toFloat(), paint)
            paint.shader = LinearGradient(
                0f, 0f, 0f, heightPx.toFloat(),
                intArrayOf(0x1A000000, 0x66000000),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawRect(0f, 0f, widthPx.toFloat(), heightPx.toFloat(), paint)
        } else {
            paint.shader = LinearGradient(
                0f, 0f, widthPx.toFloat(), heightPx.toFloat(),
                intArrayOf(accent, deep, 0xFF17141F.toInt()),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawRect(0f, 0f, widthPx.toFloat(), heightPx.toFloat(), paint)
            paint.shader = LinearGradient(
                0f, 0f, widthPx.toFloat(), 0f,
                intArrayOf(0x33000000, 0x99000000.toInt()),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawRect(0f, 0f, widthPx.toFloat(), heightPx.toFloat(), paint)
        }
        canvas.restore()
        return out
    }
}
