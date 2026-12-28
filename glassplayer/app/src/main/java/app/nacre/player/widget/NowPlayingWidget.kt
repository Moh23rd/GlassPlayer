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
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.os.Bundle
import android.util.LruCache
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import app.nacre.player.LaunchActions
import app.nacre.player.MainActivity
import app.nacre.player.R
import app.nacre.player.artwork.ArtworkLoader
import app.nacre.player.settings.AppSettings
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Draws and updates the home screen widgets. One provider covers four shapes,
 * chosen from the widget's current size:
 *
 *  - **compact** (about 2 x 2 cells): header, song and artist at the bottom
 *    left, flower play / pause badge at the bottom right;
 *  - **wide** (4 x 2 cells and wider): the same as compact with more room;
 *  - **pillar** (narrow and tall, about 2 x 4 cells): header, then the song,
 *    artist, a thin progress line and previous / flower play-pause / next;
 *  - **tall** (4 x 3 cells and taller, and large square shapes): the same
 *    stack as pillar, with a wide gap that opens over the artwork.
 *
 * The song's artwork fills the whole card, softly blurred under a flat dark
 * veil. Over it sit the equaliser bars and NOW PLAYING at the top left, the
 * app note at the top right, the song and artist at the bottom left, and the
 * white scalloped flower with the ink play / pause glyph.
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

    /** The flat ink behind everything: idle cards, and the tone that cards without art are eased into. */
    private val Ink = 0xFF14121A.toInt()

    /** Alpha of the flat black veil over the blurred artwork, 0..255. */
    private const val VEIL_ALPHA = 140

    /** Corner radius of the card in dp. */
    private const val CORNER_DP = 24f

    /** The four shapes of the widget. */
    private enum class Kind { Compact, Pillar, Wide, Tall }

    /** Generated bitmaps (backdrops, flowers), capped at 12 MB. */
    private val bitmaps = object : LruCache<String, Bitmap>(12 * 1024) {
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

    /** Moves the progress line of the pillar and tall cards, for the once-a-second tick while music plays. */
    fun updateProgress(context: Context, positionMs: Long, durationMs: Long) {
        val app = context.applicationContext
        val manager = AppWidgetManager.getInstance(app)
        val ids = manager.getAppWidgetIds(ComponentName(app, NowPlayingWidgetProvider::class.java))
        if (ids.isEmpty()) return
        val perMille = widgetProgressPerMille(positionMs, durationMs) ?: return
        for (id in ids) {
            val options = runCatching { manager.getAppWidgetOptions(id) }.getOrNull() ?: continue
            val (widthDp, heightDp) = widgetSize(app, options)
            val kind = kindFor(widthDp, heightDp)
            if (kind != Kind.Pillar && kind != Kind.Tall) continue
            val partial = RemoteViews(app.packageName, layoutOf(kind))
            partial.setProgressBar(R.id.widget_progress, WIDGET_PROGRESS_MAX, perMille, false)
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

    /**
     * The shape for a size: narrow and tall gets the full controls, narrow and
     * short gets the compact card. A wider card gets the full controls when it has
     * real height (4 x 3 cells, 4 x 4 cells and larger squares); a short wide card
     * keeps the flower badge only, like compact.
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
        val withProgress = kind == Kind.Pillar || kind == Kind.Tall

        // Backdrop: the cover blurred under a flat dark veil, or a plain deep tone without art.
        val baseTone = blend(Ink, if (hasTrack) deepArgb else accentArgb, if (hasTrack) 0.34f else 0.12f)
        val backdropKey = "b4:${snapshot.trackId}:$hasTrack:${if (art != null) 1 else 0}:${widthPx}x$heightPx:$baseTone"
        val backdrop = bitmaps.get(backdropKey)
            ?: backdropBitmap(widthPx, heightPx, CORNER_DP * density, art, baseTone).also { bitmaps.put(backdropKey, it) }
        views.setImageViewBitmap(R.id.widget_backdrop, backdrop)

        // Song and artist (or the idle invitation).
        views.setTextViewText(R.id.widget_title, if (hasTrack) widgetTitleLabel(snapshot.title) else app.getString(R.string.ui_0381))
        views.setTextViewText(R.id.widget_artist, if (hasTrack) widgetArtistLabel(snapshot.artist) else app.getString(R.string.ui_0382))

        // A short wide card (landscape 4 x 2) uses slightly smaller type so the row keeps its room.
        if (kind == Kind.Wide && heightDp < 150) {
            views.setTextViewTextSize(R.id.widget_title, TypedValue.COMPLEX_UNIT_SP, 17f)
            views.setTextViewTextSize(R.id.widget_artist, TypedValue.COMPLEX_UNIT_SP, 12f)
        }

        // The flower play / pause badge: white scallops, ink glyph. It grows and shrinks with the card.
        val flowerDp = when (kind) {
            Kind.Compact -> (min(widthDp, heightDp) * 0.25f).coerceIn(30f, 52f)
            Kind.Wide -> (heightDp * 0.25f).coerceIn(36f, 58f)
            Kind.Pillar -> (widthDp * 0.32f).coerceIn(34f, 56f)
            Kind.Tall -> (heightDp * 0.20f + 8f).coerceIn(44f, 62f)
        }
        val flowerPx = (flowerDp * density).toInt().coerceAtLeast(24)
        val flowerKey = "f1:${if (playing) 1 else 0}:$flowerPx"
        val flower = bitmaps.get(flowerKey) ?: toggleBitmap(flowerPx, playing).also { bitmaps.put(flowerKey, it) }
        views.setImageViewBitmap(R.id.widget_toggle, flower)
        views.setViewLayoutWidth(R.id.widget_toggle, flowerDp, TypedValue.COMPLEX_UNIT_DIP)
        views.setViewLayoutHeight(R.id.widget_toggle, flowerDp, TypedValue.COMPLEX_UNIT_DIP)
        views.setViewPadding(R.id.widget_toggle, 0, 0, 0, 0)
        views.setContentDescription(R.id.widget_toggle, app.getString(if (playing) R.string.ui_0268 else R.string.ui_0102))

        // The pillar and tall cards carry the thin progress line and the skip buttons.
        if (withProgress) {
            val perMille = if (hasTrack) widgetProgressPerMille(snapshot.positionMs, snapshot.durationMs) else null
            if (perMille != null) {
                views.setViewVisibility(R.id.widget_progress, View.VISIBLE)
                views.setProgressBar(R.id.widget_progress, WIDGET_PROGRESS_MAX, perMille, false)
            } else {
                // Keeps the line's space so the controls never jump when a song starts.
                views.setViewVisibility(R.id.widget_progress, View.INVISIBLE)
            }
            val skips = if (hasTrack) View.VISIBLE else View.GONE
            views.setViewVisibility(R.id.widget_previous, skips)
            views.setViewVisibility(R.id.widget_next, skips)
        }

        // Taps: the card and its texts open the player (or the app when idle); the controls drive playback.
        val open = if (hasTrack) openPlayerIntent(app) else openAppIntent(app)
        views.setOnClickPendingIntent(R.id.widget_root, open)
        views.setOnClickPendingIntent(R.id.widget_header, open)
        views.setOnClickPendingIntent(R.id.widget_title, open)
        views.setOnClickPendingIntent(R.id.widget_artist, open)
        views.setOnClickPendingIntent(R.id.widget_toggle, actionIntent(app, ACTION_TOGGLE, 1))
        if (withProgress) {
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

    /**
     * The card itself: the artwork cropped to the card, blurred and stretched back
     * over the whole card, then darkened by one flat black veil. With no cover the
     * [tone] fills the card. The corners are rounded here, so the launcher's crop
     * always shows a clean edge.
     */
    private fun backdropBitmap(widthPx: Int, heightPx: Int, cornerPx: Float, cover: Bitmap?, tone: Int): Bitmap {
        val out = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.save()
        canvas.clipPath(roundedPath(widthPx.toFloat(), heightPx.toFloat(), cornerPx.coerceAtMost(min(widthPx, heightPx) / 2f)))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (cover != null) {
            canvas.drawBitmap(blurredCover(cover, widthPx, heightPx), 0f, 0f, paint)
            paint.color = Color.BLACK
            paint.alpha = VEIL_ALPHA
            canvas.drawRect(0f, 0f, widthPx.toFloat(), heightPx.toFloat(), paint)
        } else {
            paint.color = tone
            paint.alpha = 0xFF
            canvas.drawRect(0f, 0f, widthPx.toFloat(), heightPx.toFloat(), paint)
        }
        canvas.restore()
        return out
    }

    /** The cover cropped to the card's shape and softly blurred: a small copy is box-blurred twice and stretched back. */
    private fun blurredCover(cover: Bitmap, widthPx: Int, heightPx: Int): Bitmap {
        val smallW = 64
        val smallH = (smallW * heightPx.toFloat() / widthPx.toFloat()).roundToInt().coerceIn(24, 96)
        val aspect = widthPx.toFloat() / heightPx.toFloat()
        val src = if (cover.width.toFloat() / cover.height.toFloat() > aspect) {
            val sw = (cover.height * aspect).roundToInt().coerceIn(1, cover.width)
            val left = (cover.width - sw) / 2
            Rect(left, 0, left + sw, cover.height)
        } else {
            val sh = (cover.width / aspect).roundToInt().coerceIn(1, cover.height)
            val top = (cover.height - sh) / 2
            Rect(0, top, cover.width, top + sh)
        }
        val small = Bitmap.createBitmap(smallW, smallH, Bitmap.Config.ARGB_8888)
        Canvas(small).drawBitmap(cover, src, Rect(0, 0, smallW, smallH), Paint(Paint.FILTER_BITMAP_FLAG))
        boxBlur(small, 1)
        boxBlur(small, 1)
        return Bitmap.createScaledBitmap(small, widthPx, heightPx, true)
    }

    /** In-place sliding-window blur of a small bitmap, [radius] pixels to each side. */
    private fun boxBlur(bitmap: Bitmap, radius: Int) {
        val w = bitmap.width
        val h = bitmap.height
        if (w < 2 || h < 2 || radius < 1) return
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val tmp = IntArray(w * h)
        val div = radius * 2 + 1
        // Horizontal pass.
        for (y in 0 until h) {
            val row = y * w
            var r = 0
            var g = 0
            var b = 0
            for (i in -radius..radius) {
                val p = pixels[row + i.coerceIn(0, w - 1)]
                r += (p shr 16) and 0xFF
                g += (p shr 8) and 0xFF
                b += p and 0xFF
            }
            for (x in 0 until w) {
                tmp[row + x] = (0xFF shl 24) or ((r / div) shl 16) or ((g / div) shl 8) or (b / div)
                val out = pixels[row + (x - radius).coerceIn(0, w - 1)]
                val inn = pixels[row + (x + radius + 1).coerceIn(0, w - 1)]
                r += ((inn shr 16) and 0xFF) - ((out shr 16) and 0xFF)
                g += ((inn shr 8) and 0xFF) - ((out shr 8) and 0xFF)
                b += (inn and 0xFF) - (out and 0xFF)
            }
        }
        // Vertical pass.
        for (x in 0 until w) {
            var r = 0
            var g = 0
            var b = 0
            for (i in -radius..radius) {
                val p = tmp[i.coerceIn(0, h - 1) * w + x]
                r += (p shr 16) and 0xFF
                g += (p shr 8) and 0xFF
                b += p and 0xFF
            }
            for (y in 0 until h) {
                pixels[y * w + x] = (0xFF shl 24) or ((r / div) shl 16) or ((g / div) shl 8) or (b / div)
                val out = tmp[(y - radius).coerceIn(0, h - 1) * w + x]
                val inn = tmp[(y + radius + 1).coerceIn(0, h - 1) * w + x]
                r += ((inn shr 16) and 0xFF) - ((out shr 16) and 0xFF)
                g += ((inn shr 8) and 0xFF) - ((out shr 8) and 0xFF)
                b += (inn and 0xFF) - (out and 0xFF)
            }
        }
        bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
    }

    /** The scalloped white flower with the ink play or pause glyph, drawn at [sizePx]. */
    private fun toggleBitmap(sizePx: Int, playing: Boolean): Bitmap {
        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val cx = sizePx / 2f
        val cy = sizePx / 2f
        // Eight soft lobes: the radius swings between the valley and the peak as the angle turns.
        val peak = sizePx / 2f * 0.98f
        val valley = peak * 0.775f
        val flower = Path()
        val steps = 96
        for (i in 0 until steps) {
            val t = 2.0 * Math.PI * i / steps
            val r = (peak + valley) / 2f + (peak - valley) / 2f * cos(8.0 * t).toFloat()
            val x = cx + r * cos(t).toFloat()
            val y = cy + r * sin(t).toFloat()
            if (i == 0) flower.moveTo(x, y) else flower.lineTo(x, y)
        }
        flower.close()
        val white = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.WHITE
        }
        canvas.drawPath(flower, white)
        val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Ink
            style = Paint.Style.FILL
        }
        if (playing) {
            val barW = sizePx * 0.112f
            val barH = sizePx * 0.36f
            val gap = sizePx * 0.095f
            val top = cy - barH / 2f
            val corner = barW * 0.42f
            canvas.drawRoundRect(RectF(cx - gap / 2f - barW, top, cx - gap / 2f, top + barH), corner, corner, ink)
            canvas.drawRoundRect(RectF(cx + gap / 2f, top, cx + gap / 2f + barW, top + barH), corner, corner, ink)
        } else {
            val w = sizePx * 0.29f
            val h = sizePx * 0.36f
            val off = sizePx * 0.035f
            val baseX = cx - w / 2f + off
            val tri = Path().apply {
                moveTo(baseX, cy - h / 2f)
                lineTo(cx + w / 2f + off, cy)
                lineTo(baseX, cy + h / 2f)
                close()
            }
            // The round join and a stroke of its own soften the corners of the play triangle.
            ink.style = Paint.Style.FILL_AND_STROKE
            ink.strokeJoin = Paint.Join.ROUND
            ink.strokeWidth = sizePx * 0.08f
            canvas.drawPath(tri, ink)
        }
        return out
    }
}
