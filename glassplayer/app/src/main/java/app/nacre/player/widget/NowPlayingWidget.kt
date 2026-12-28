package app.nacre.player.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.util.LruCache
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import app.nacre.player.LaunchActions
import app.nacre.player.MainActivity
import app.nacre.player.R
import app.nacre.player.artwork.ArtworkLoader
import app.nacre.player.library.formatTime
import app.nacre.player.settings.AppSettings
import java.util.Random
import kotlin.math.max
import kotlin.math.min

/**
 * Draws and updates the home screen widgets. One provider covers four shapes,
 * chosen from the widget's current size:
 *
 *  - **compact** (about 2 x 2 cells): the cover with a play badge on its corner,
 *    the title and the artist, centred on the frosted card;
 *  - **pillar** (narrow and tall, about 2 x 4 cells): the cover, song, artist,
 *    progress line with its times and one play-pause button, stacked;
 *  - **wide** (4 x 2 cells and wider): the cover on the left, the song, artist,
 *    progress line with its times and previous / play-pause / next on the right;
 *  - **tall** (4 x 3 cells and taller): the player and its controls above an
 *    "Up next" list of the following songs (as many rows as the height holds).
 *    A tap on a row plays that song.
 *
 * Every card is a deep frosted tone drawn from the song's cover, with the cover
 * blurred under a flat veil and the same fine grain as the app's frosted chrome.
 * Its corners are soft, the type is white on the tone, and the controls stay
 * plain: skip glyphs and one frosted round play / pause button.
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
    const val ACTION_PLAY_INDEX = "app.nacre.player.widget.ACTION_PLAY_INDEX"
    const val EXTRA_INDEX = "app.nacre.player.widget.EXTRA_INDEX"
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

    /** The neutral base of the card: a deep ink that every cover tone is eased into. */
    private val IdleBase = 0xFF16141B.toInt()

    /** The four shapes of the widget. */
    private enum class Kind { Compact, Pillar, Wide, Tall }

    /** Generated bitmaps (backdrops, cover tiles, badges, queue thumbs), capped at 10 MB. */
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

    /** Moves the progress line and the elapsed time, for the once-a-second tick while music plays. */
    fun updateProgress(context: Context, positionMs: Long, durationMs: Long) {
        val app = context.applicationContext
        val manager = AppWidgetManager.getInstance(app)
        val ids = manager.getAppWidgetIds(ComponentName(app, NowPlayingWidgetProvider::class.java))
        if (ids.isEmpty()) return
        val perMille = widgetProgressPerMille(positionMs, durationMs) ?: return
        val elapsed = formatTime(positionMs)
        for (id in ids) {
            val options = runCatching { manager.getAppWidgetOptions(id) }.getOrNull() ?: continue
            val (widthDp, heightDp) = widgetSize(app, options)
            val partial = RemoteViews(app.packageName, layoutOf(kindFor(widthDp, heightDp)))
            partial.setProgressBar(R.id.widget_progress, WIDGET_PROGRESS_MAX, perMille, false)
            partial.setTextViewText(R.id.widget_elapsed, elapsed)
            runCatching { manager.partiallyUpdateAppWidget(id, partial) }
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

    private fun kindFor(widthDp: Int, heightDp: Int): Kind = when {
        widthDp < 225 && heightDp >= 270 -> Kind.Pillar
        widthDp < 225 -> Kind.Compact
        heightDp >= 230 && heightDp * 1.2f >= widthDp -> Kind.Tall
        else -> Kind.Wide
    }

    private fun layoutOf(kind: Kind): Int = when (kind) {
        Kind.Compact -> R.layout.widget_now_playing_compact
        Kind.Pillar -> R.layout.widget_now_playing_pillar
        Kind.Wide -> R.layout.widget_now_playing
        Kind.Tall -> R.layout.widget_now_playing_tall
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

        // Card tone: the cover's own deep colour, or a quiet tint of the accent when idle.
        val tone = when {
            art != null -> toneOf(art)
            hasTrack -> blend(IdleBase, deepArgb, 0.30f)
            else -> blend(IdleBase, accentArgb, 0.16f)
        }
        val cornerPx = (if (kind == Kind.Compact) 24f else 26f) * density
        val artKey = if (art != null) 1 else 0
        val backdropKey = "b3:${snapshot.trackId}:$hasTrack:$artKey:${widthPx}x$heightPx:${cornerPx.toInt()}:$tone"
        val backdrop = bitmaps.get(backdropKey) ?: backdropBitmap(widthPx, heightPx, cornerPx, art, tone).also { bitmaps.put(backdropKey, it) }
        views.setImageViewBitmap(R.id.widget_backdrop, backdrop)

        // Song and artist (or the idle invitation).
        views.setTextViewText(R.id.widget_title, if (hasTrack) widgetTitleLabel(snapshot.title) else app.getString(R.string.ui_0381))
        views.setTextViewText(R.id.widget_artist, if (hasTrack) widgetArtistLabel(snapshot.artist) else app.getString(R.string.ui_0382))

        // Cover tile: the song's cover, or the flat accent tile with the white double note.
        val coverDp = when (kind) {
            Kind.Compact -> minOf(widthDp - 24f, heightDp - 64f, 128f).coerceAtLeast(52f)
            Kind.Pillar -> minOf(widthDp - 20f, 112f).coerceAtLeast(56f)
            Kind.Wide -> minOf(widthDp * 0.30f, heightDp - 24f, 108f).coerceAtLeast(60f)
            Kind.Tall -> (widthDp * 0.30f).coerceIn(64f, 92f)
        }
        val coverPx = (coverDp * density).toInt().coerceAtLeast(40)
        val coverCornerPx = coverDp * (if (kind == Kind.Compact || kind == Kind.Pillar) 0.24f else 0.20f) * density
        views.setViewLayoutWidth(R.id.widget_cover, coverDp, TypedValue.COMPLEX_UNIT_DIP)
        views.setViewLayoutHeight(R.id.widget_cover, coverDp, TypedValue.COMPLEX_UNIT_DIP)
        val coverKey = "c3:${snapshot.trackId}:$hasTrack:$artKey:$coverPx:${coverCornerPx.toInt()}:$accentArgb:$deepArgb"
        val coverTile = if (art != null) {
            bitmaps.get(coverKey) ?: coverTileBitmap(art, coverPx, coverCornerPx).also { bitmaps.put(coverKey, it) }
        } else {
            bitmaps.get(coverKey) ?: brandTileBitmap(app, coverPx, coverCornerPx, accentArgb).also { bitmaps.put(coverKey, it) }
        }
        views.setImageViewBitmap(R.id.widget_cover, coverTile)
        // The preview layout paints a fallback behind the cover; clear it so the rounded tile shows the backdrop.
        views.setInt(R.id.widget_cover, "setBackgroundColor", Color.TRANSPARENT)

        // Play / pause: a frosted round button with the white transport glyph.
        // A short wide card (landscape 4 x 2) has no room for the times row.
        val shortWide = kind == Kind.Wide && heightDp < 135
        val toggleDp = when (kind) {
            Kind.Compact -> (coverDp * 0.42f).coerceIn(24f, 36f)
            Kind.Pillar -> 48f
            Kind.Wide -> if (shortWide) 38f else 44f
            Kind.Tall -> 46f
        }
        val togglePx = (toggleDp * density).toInt().coerceAtLeast(24)
        val toggleKey = "t2:${if (playing) 1 else 0}:$togglePx"
        val toggle = bitmaps.get(toggleKey) ?: toggleBitmap(app, togglePx, playing).also { bitmaps.put(toggleKey, it) }
        views.setImageViewBitmap(R.id.widget_toggle, toggle)
        views.setViewPadding(R.id.widget_toggle, 0, 0, 0, 0)
        if (kind == Kind.Compact || kind == Kind.Pillar || shortWide) {
            views.setViewLayoutWidth(R.id.widget_toggle, toggleDp, TypedValue.COMPLEX_UNIT_DIP)
            views.setViewLayoutHeight(R.id.widget_toggle, toggleDp, TypedValue.COMPLEX_UNIT_DIP)
        }
        views.setContentDescription(R.id.widget_toggle, app.getString(if (playing) R.string.ui_0268 else R.string.ui_0102))

        // Progress line and its two times.
        val perMille = if (hasTrack) widgetProgressPerMille(snapshot.positionMs, snapshot.durationMs) else null
        if (perMille != null) {
            views.setViewVisibility(R.id.widget_progress, View.VISIBLE)
            views.setProgressBar(R.id.widget_progress, WIDGET_PROGRESS_MAX, perMille, false)
            views.setViewVisibility(R.id.widget_elapsed, if (shortWide) View.GONE else View.VISIBLE)
            views.setViewVisibility(R.id.widget_total, if (shortWide) View.GONE else View.VISIBLE)
            views.setTextViewText(R.id.widget_elapsed, formatTime(snapshot.positionMs))
            views.setTextViewText(R.id.widget_total, formatTime(snapshot.durationMs))
        } else {
            views.setViewVisibility(R.id.widget_progress, View.GONE)
            views.setViewVisibility(R.id.widget_elapsed, View.GONE)
            views.setViewVisibility(R.id.widget_total, View.GONE)
        }

        // The three controls show only when there is a song to control.
        val controls = if (hasTrack) View.VISIBLE else View.GONE
        views.setViewVisibility(R.id.widget_previous, controls)
        views.setViewVisibility(R.id.widget_toggle, controls)
        views.setViewVisibility(R.id.widget_next, controls)

        // The tall card carries the songs that come next, as many rows as its height holds.
        if (kind == Kind.Tall) {
            val maxRows = when {
                heightDp >= 340 -> 3
                heightDp >= 280 -> 2
                else -> 1
            }
            setUpNext(app, views, snapshot, density, accentArgb, maxRows)
        }

        // Taps: the card opens the player (or the app when idle); the controls drive playback.
        val open = if (hasTrack) openPlayerIntent(app) else openAppIntent(app)
        views.setOnClickPendingIntent(R.id.widget_root, open)
        views.setOnClickPendingIntent(R.id.widget_cover, open)
        views.setOnClickPendingIntent(R.id.widget_title, open)
        views.setOnClickPendingIntent(R.id.widget_artist, open)
        views.setOnClickPendingIntent(R.id.widget_toggle, actionIntent(app, ACTION_TOGGLE, 1))
        views.setOnClickPendingIntent(R.id.widget_previous, actionIntent(app, ACTION_PREVIOUS, 2))
        views.setOnClickPendingIntent(R.id.widget_next, actionIntent(app, ACTION_NEXT, 3))
        return views
    }

    /** Fills the "Up next" rows of the tall card (up to [maxRows]), or hides the list when the queue ends. */
    private fun setUpNext(app: Context, views: RemoteViews, snapshot: WidgetSnapshot, density: Float, accentArgb: Int, maxRows: Int) {
        val items = snapshot.upNext.take(WIDGET_UP_NEXT_MAX).take(maxRows)
        views.setViewVisibility(R.id.widget_up_next, if (items.isEmpty()) View.GONE else View.VISIBLE)
        val rowIds = intArrayOf(R.id.widget_up_next_row_0, R.id.widget_up_next_row_1, R.id.widget_up_next_row_2)
        val coverIds = intArrayOf(R.id.widget_up_next_cover_0, R.id.widget_up_next_cover_1, R.id.widget_up_next_cover_2)
        val titleIds = intArrayOf(R.id.widget_up_next_title_0, R.id.widget_up_next_title_1, R.id.widget_up_next_title_2)
        val artistIds = intArrayOf(R.id.widget_up_next_artist_0, R.id.widget_up_next_artist_1, R.id.widget_up_next_artist_2)
        val thumbPx = (30 * density).toInt().coerceAtLeast(24)
        for (i in 0 until WIDGET_UP_NEXT_MAX) {
            val item = items.getOrNull(i)
            if (item == null) {
                views.setViewVisibility(rowIds[i], View.GONE)
                continue
            }
            views.setViewVisibility(rowIds[i], View.VISIBLE)
            views.setTextViewText(titleIds[i], item.title)
            views.setTextViewText(artistIds[i], item.artist)
            views.setImageViewBitmap(coverIds[i], upNextCover(app, item.uri, thumbPx, accentArgb))
            views.setContentDescription(rowIds[i], "${item.title}, ${item.artist}")
            views.setOnClickPendingIntent(rowIds[i], actionIntent(app, ACTION_PLAY_INDEX, 4 + i, item.index))
        }
    }

    private fun upNextCover(app: Context, uri: String, sizePx: Int, accentArgb: Int): Bitmap {
        val key = "u:$uri:$sizePx:$accentArgb"
        bitmaps.get(key)?.let { return it }
        val source = runCatching { ArtworkLoader.loadBitmapForUri(app, uri, 96) }.getOrNull()
        val out = if (source != null) coverTileBitmap(source, sizePx, sizePx * 0.24f) else brandTileBitmap(app, sizePx, sizePx * 0.24f, accentArgb)
        bitmaps.put(key, out)
        return out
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

    private fun actionIntent(context: Context, action: String, requestCode: Int, index: Int? = null): PendingIntent {
        val intent = Intent(context, NowPlayingWidgetProvider::class.java).setAction(action)
        if (index != null) intent.putExtra(EXTRA_INDEX, index)
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    // --- Colours and grain ----------------------------------------------------------

    /** [base] moved [amount] of the way toward [tint]. */
    private fun blend(base: Int, tint: Int, amount: Float): Int {
        fun channel(shift: Int): Int {
            val b = (base shr shift) and 0xFF
            val t = (tint shr shift) and 0xFF
            return (b + (t - b) * amount).toInt().coerceIn(0, 255)
        }
        return Color.rgb(channel(16), channel(8), channel(0))
    }

    /** The card tone of a cover: its average colour, deepened and eased into the ink base. */
    private fun toneOf(cover: Bitmap): Int {
        val side = min(cover.width, cover.height)
        val square = Bitmap.createBitmap(cover, (cover.width - side) / 2, (cover.height - side) / 2, side, side)
        val tiny = Bitmap.createScaledBitmap(square, 12, 12, false)
        var r = 0
        var g = 0
        var b = 0
        for (y in 0 until 12) {
            for (x in 0 until 12) {
                val p = tiny.getPixel(x, y)
                r += (p shr 16) and 0xFF
                g += (p shr 8) and 0xFF
                b += p and 0xFF
            }
        }
        val avg = Color.rgb(r / 144, g / 144, b / 144)
        val deep = blend(Color.BLACK, avg, 0.46f)
        return blend(IdleBase, deep, 0.82f)
    }

    /** Fine film grain, the same etch as the app's frosted chrome, in a repeating tile. */
    private val grainTile: Bitmap by lazy {
        val size = 128
        val half = size / 2
        val random = Random(23)
        val clumps = FloatArray(half * half) { random.nextFloat() }
        val pixels = IntArray(size * size)
        for (y in 0 until size) {
            for (x in 0 until size) {
                val clump = clumps[(y / 2) * half + (x / 2)]
                val v = (clump * 0.58f + random.nextFloat() * 0.42f) * 2f - 1f
                val light = v > 0f
                val s = v * v * v * (if (light) 0.36f else 0.32f)
                val alpha = (s * 255f).toInt().coerceIn(0, 255)
                pixels[y * size + x] = (alpha shl 24) or if (light) 0xFFFFFF else 0x000000
            }
        }
        Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).apply { setPixels(pixels, 0, size, 0, 0, size, size) }
    }

    // --- Bitmap drawing -------------------------------------------------------------

    private fun roundedPath(width: Float, height: Float, radius: Float): Path = Path().apply {
        addRoundRect(RectF(0f, 0f, width, height), radius, radius, Path.Direction.CW)
    }

    /** The cover cropped to a square with rounded corners. */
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

    /** The flat accent tile with the white double note: the cover when a song has no art, and when idle. */
    private fun brandTileBitmap(context: Context, sizePx: Int, cornerPx: Float, accent: Int): Bitmap {
        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.save()
        canvas.clipPath(roundedPath(sizePx.toFloat(), sizePx.toFloat(), cornerPx))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent }
        canvas.drawRect(0f, 0f, sizePx.toFloat(), sizePx.toFloat(), paint)
        tintedGlyph(context, R.drawable.ic_notification)?.let { glyph ->
            val mark = (sizePx * 0.56f).toInt()
            val left = (sizePx - mark) / 2
            val top = (sizePx - mark) / 2
            glyph.setBounds(left, top, left + mark, top + mark)
            glyph.draw(canvas)
        }
        canvas.restore()
        return out
    }

    /** The frosted round play / pause button: a light glass circle with a one-pixel rim and the white glyph. */
    private fun toggleBitmap(context: Context, sizePx: Int, playing: Boolean): Bitmap {
        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val r = sizePx / 2f
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x2EFFFFFF
            style = Paint.Style.FILL
        }
        canvas.drawCircle(r, r, r - 0.5f, fill)
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x59FFFFFF
            style = Paint.Style.STROKE
            strokeWidth = (sizePx * 0.022f).coerceAtLeast(1f)
        }
        canvas.drawCircle(r, r, r - stroke.strokeWidth / 2f, stroke)
        tintedGlyph(context, if (playing) R.drawable.ic_widget_pause else R.drawable.ic_widget_play)?.let { glyph ->
            val glyphSize = (sizePx * (if (playing) 0.40f else 0.42f)).toInt()
            val left = (sizePx - glyphSize) / 2 + (if (playing) 0 else sizePx / 28)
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
     * The card itself: the cover shrunk and stretched back into a soft blur, a flat
     * veil of its deep [tone] over it, and the fine grain on top. With no cover the
     * [tone] is plain. The card corners are rounded here, so the launcher's crop
     * always shows a clean edge.
     */
    private fun backdropBitmap(widthPx: Int, heightPx: Int, cornerPx: Float, cover: Bitmap?, tone: Int): Bitmap {
        val out = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.save()
        canvas.clipPath(roundedPath(widthPx.toFloat(), heightPx.toFloat(), cornerPx.coerceAtMost(min(widthPx, heightPx) / 2f)))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (cover != null) {
            val side = min(cover.width, cover.height)
            val square = Bitmap.createBitmap(cover, (cover.width - side) / 2, (cover.height - side) / 2, side, side)
            // Shrink the cover to a tiny tile, then stretch it back over the card: a soft, fast blur.
            val tiny = Bitmap.createScaledBitmap(square, 18, 18, true)
            val scale = max(widthPx / 18f, heightPx / 18f)
            val dw = 18f * scale
            val dh = 18f * scale
            val left = (widthPx - dw) / 2f
            val top = (heightPx - dh) / 2f
            canvas.drawBitmap(tiny, null, RectF(left, top, left + dw, top + dh), paint)
            // One flat veil of the cover's deep tone; the blurred art stays as a soft light under it.
            paint.color = tone
            paint.alpha = 0xD2
            canvas.drawRect(0f, 0f, widthPx.toFloat(), heightPx.toFloat(), paint)
        } else {
            paint.color = tone
            paint.alpha = 0xFF
            canvas.drawRect(0f, 0f, widthPx.toFloat(), heightPx.toFloat(), paint)
        }
        val etch = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            alpha = (0.16f * 255f).toInt()
            shader = BitmapShader(grainTile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        }
        canvas.drawRect(0f, 0f, widthPx.toFloat(), heightPx.toFloat(), etch)
        canvas.restore()
        return out
    }
}
