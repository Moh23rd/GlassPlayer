package dev.moh23rd.glassplayer.share

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/**
 * Draws the share cards (Segment 12) as PNG images and saves them on the
 * phone. The text, styles, sizes and file names come from [ShareCardLogic],
 * which is unit tested on the JVM; this file is the Android drawing part and
 * needs a device to see the result.
 *
 * Cards are drawn with plain Canvas shapes and the platform font, so no
 * fonts or libraries are added. Saving goes through MediaStore into
 * `Pictures/GlassPlayer`; no storage permission is needed for the app's own
 * images.
 */
object ShareCardRenderer {
    /** The folder under Pictures that holds saved cards. */
    const val ALBUM_FOLDER = "GlassPlayer"

    /**
     * Loads the album art at [uri] as a software bitmap, scaled down so its
     * longest side is at most [maxSize] pixels. Returns null when the file has
     * no picture or cannot be read.
     */
    fun loadArt(context: Context, uri: String, maxSize: Int = 720): Bitmap? = runCatching {
        val source = ImageDecoder.createSource(context.contentResolver, Uri.parse(uri))
        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val width = info.size.width
            val height = info.size.height
            val longest = max(max(width, height), 1)
            if (longest > maxSize) {
                val scale = maxSize.toFloat() / longest
                decoder.setTargetSize(max(1, (width * scale).toInt()), max(1, (height * scale).toInt()))
            }
        }
    }.getOrNull()

    /** Draws [content] to a new bitmap of the card's size. [art] is the album cover, or null. */
    fun render(content: ShareCardContent, art: Bitmap?): Bitmap {
        val width = content.size.width
        val height = content.size.height
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val w = width.toFloat()
        val h = height.toFloat()
        val style = content.style
        val text = argb(style.textColor)
        val accent = argb(style.accentColor)

        val background = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, w, h, argb(style.topColor), argb(style.bottomColor), Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, w, h, background)
        drawDecor(canvas, content.style, w, h, accent)

        val pad = w * 0.08f

        // Footer: the app name on the left and the date on the right.
        val footer = paint(withAlpha(text, 0.74f), w * 0.03f, bold = true, letterSpacing = 0.08f)
        canvas.drawText(content.footer.uppercase(Locale.ROOT), pad, h - pad, footer)
        if (content.dateLabel.isNotBlank()) {
            val datePaint = paint(withAlpha(text, 0.6f), w * 0.03f).apply { textAlign = Paint.Align.RIGHT }
            canvas.drawText(content.dateLabel, w - pad, h - pad, datePaint)
        }

        when (content.kind) {
            ShareCardKind.Song -> drawSong(canvas, content, art, w, h, pad, text, accent)
            ShareCardKind.Lyrics -> drawLyrics(canvas, content, w, h, pad, text, accent)
            ShareCardKind.Receipt -> drawReceipt(canvas, content, w, h, pad, text, accent)
        }
        return bitmap
    }

    /**
     * Renders [content] and saves it as a PNG in `Pictures/GlassPlayer`.
     * [stamp] is the date and time part of the file name. Returns the saved
     * image's Uri, or null when saving failed. Blocking; call off the main
     * thread.
     */
    fun savePng(context: Context, content: ShareCardContent, art: Bitmap?, stamp: String): Uri? {
        val bitmap = render(content, art)
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, shareCardFileName(content, stamp))
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$ALBUM_FOLDER")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = runCatching { resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) }.getOrNull() ?: return null
        val saved = runCatching {
            resolver.openOutputStream(uri)?.use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) } ?: false
        }.getOrDefault(false)
        if (!saved) {
            runCatching { resolver.delete(uri, null, null) }
            bitmap.recycle()
            return null
        }
        val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
        runCatching { resolver.update(uri, done, null, null) }
        bitmap.recycle()
        return uri
    }

    // --- Card drawing ------------------------------------------------------------

    private fun drawSong(
        canvas: Canvas,
        content: ShareCardContent,
        art: Bitmap?,
        w: Float,
        h: Float,
        pad: Float,
        text: Int,
        accent: Int,
    ) {
        val eyebrow = paint(withAlpha(text, 0.82f), w * 0.03f, bold = true, letterSpacing = 0.12f)
        canvas.drawText(content.eyebrow.uppercase(Locale.ROOT), pad, pad + eyebrow.textSize, eyebrow)

        val artTop = pad + eyebrow.textSize * 2.2f
        val artSize = min(w - pad * 2f, h * 0.42f)
        val rect = RectF(pad, artTop, pad + artSize, artTop + artSize)
        val radius = artSize * 0.11f
        if (art != null) {
            val path = Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }
            canvas.save()
            canvas.clipPath(path)
            val scale = max(rect.width() / art.width, rect.height() / art.height)
            val dw = art.width * scale
            val dh = art.height * scale
            val dst = RectF(
                rect.centerX() - dw / 2f,
                rect.centerY() - dh / 2f,
                rect.centerX() + dw / 2f,
                rect.centerY() + dh / 2f,
            )
            canvas.drawBitmap(art, null, dst, Paint(Paint.FILTER_BITMAP_FLAG))
            canvas.restore()
        } else {
            val box = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(accent, 0.22f) }
            canvas.drawRoundRect(rect, radius, radius, box)
            val note = paint(withAlpha(accent, 0.9f), artSize * 0.22f, bold = true).apply { textAlign = Paint.Align.CENTER }
            canvas.drawText("♪", rect.centerX(), rect.centerY() + artSize * 0.08f, note)
        }

        var y = rect.bottom + pad * 0.7f
        val titlePaint = paint(text, w * 0.075f, bold = true)
        for (line in wrapText(content.title, titlePaint, w - pad * 2f, 2)) {
            y += titlePaint.textSize * 1.05f
            canvas.drawText(line, pad, y, titlePaint)
        }
        val artistPaint = paint(withAlpha(text, 0.84f), w * 0.042f)
        y += artistPaint.textSize * 1.5f
        canvas.drawText(fitLine(content.artist, artistPaint, w - pad * 2f), pad, y, artistPaint)
        val meta = listOf(content.album, content.durationLabel).filter { it.isNotBlank() }.joinToString(" · ")
        if (meta.isNotBlank()) {
            val metaPaint = paint(withAlpha(text, 0.64f), w * 0.032f)
            y += metaPaint.textSize * 1.55f
            canvas.drawText(fitLine(meta, metaPaint, w - pad * 2f), pad, y, metaPaint)
        }
        val bar = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent }
        val barTop = y + pad * 0.4f
        val barHeight = w * 0.012f
        canvas.drawRoundRect(RectF(pad, barTop, pad + w * 0.18f, barTop + barHeight), barHeight / 2f, barHeight / 2f, bar)
    }

    private fun drawLyrics(
        canvas: Canvas,
        content: ShareCardContent,
        w: Float,
        h: Float,
        pad: Float,
        text: Int,
        accent: Int,
    ) {
        val eyebrow = paint(withAlpha(text, 0.82f), w * 0.03f, bold = true, letterSpacing = 0.12f)
        canvas.drawText(content.eyebrow.uppercase(Locale.ROOT), pad, pad + eyebrow.textSize, eyebrow)

        var y = pad + eyebrow.textSize * 2.2f
        val titlePaint = paint(text, w * 0.062f, bold = true)
        for (line in wrapText(content.title, titlePaint, w - pad * 2f, 1)) {
            y += titlePaint.textSize
            canvas.drawText(line, pad, y, titlePaint)
        }
        val artistPaint = paint(withAlpha(text, 0.74f), w * 0.038f)
        y += artistPaint.textSize * 1.6f
        canvas.drawText(fitLine(content.artist, artistPaint, w - pad * 2f), pad, y, artistPaint)

        y += pad * 0.5f
        val bar = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent }
        val barHeight = w * 0.01f
        canvas.drawRoundRect(RectF(pad, y, pad + w * 0.14f, y + barHeight), barHeight / 2f, barHeight / 2f, bar)

        val lines = content.lyricLines.take(MAX_LYRICS_CARD_LINES)
        val linePaint = paint(text, w * 0.052f, bold = true)
        val lineGap = linePaint.textSize * 1.7f
        val areaTop = y + pad * 0.8f
        val areaBottom = h - pad * 2.2f
        val total = lines.size * lineGap
        var ly = areaTop + max(0f, (areaBottom - areaTop - total) / 2f) + linePaint.textSize
        for ((index, line) in lines.withIndex()) {
            linePaint.alpha = if (index == 0) 255 else 205
            canvas.drawText(fitLine(line, linePaint, w - pad * 2f), pad, ly, linePaint)
            ly += lineGap
        }
    }

    private fun drawReceipt(
        canvas: Canvas,
        content: ShareCardContent,
        w: Float,
        h: Float,
        pad: Float,
        text: Int,
        accent: Int,
    ) {
        val eyebrow = paint(withAlpha(text, 0.82f), w * 0.03f, bold = true, letterSpacing = 0.12f)
        canvas.drawText(content.eyebrow.uppercase(Locale.ROOT), pad, pad + eyebrow.textSize, eyebrow)

        var y = pad + eyebrow.textSize * 2.4f
        val titlePaint = paint(text, w * 0.085f, bold = true)
        y += titlePaint.textSize
        canvas.drawText(fitLine(content.title, titlePaint, w - pad * 2f), pad, y, titlePaint)
        val subPaint = paint(withAlpha(text, 0.74f), w * 0.036f)
        y += subPaint.textSize * 1.6f
        canvas.drawText(fitLine(content.artist, subPaint, w - pad * 2f), pad, y, subPaint)

        y += pad * 0.5f
        val divider = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(text, 0.22f)
            strokeWidth = max(2f, w * 0.002f)
        }
        canvas.drawLine(pad, y, w - pad, y, divider)

        val rows = content.receiptRows
        val rowTop = y + pad * 0.4f
        val footerTop = h - pad * 2.4f
        val rowHeight = if (rows.isEmpty()) 0f else min(w * 0.105f, (footerTop - rowTop) / rows.size)
        val labelPaint = paint(withAlpha(text, 0.72f), w * 0.034f)
        val valuePaint = paint(text, w * 0.04f, bold = true).apply { textAlign = Paint.Align.RIGHT }
        val half = (w - pad * 2f) * 0.5f
        var ry = rowTop
        for (row in rows) {
            val bottom = ry + rowHeight
            val baseline = (ry + bottom) / 2f + valuePaint.textSize * 0.35f
            canvas.drawText(fitLine(row.label, labelPaint, half - w * 0.02f), pad, baseline, labelPaint)
            canvas.drawText(fitLine(row.value, valuePaint, half - w * 0.02f), w - pad, baseline, valuePaint)
            ry = bottom
            canvas.drawLine(pad, ry, w - pad, ry, divider)
        }
        val bar = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent }
        val barHeight = w * 0.012f
        val barTop = footerTop - pad * 0.15f
        canvas.drawRoundRect(RectF(pad, barTop, pad + w * 0.16f, barTop + barHeight), barHeight / 2f, barHeight / 2f, bar)
    }

    /** Decoration behind the text that gives each style its own look. */
    private fun drawDecor(canvas: Canvas, style: ShareCardStyle, w: Float, h: Float, accent: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        when (style) {
            ShareCardStyle.Classic -> {
                paint.color = accent
                canvas.drawRect(0f, 0f, w, h * 0.012f, paint)
            }

            ShareCardStyle.Gradient -> {
                paint.color = withAlpha(accent, 0.22f)
                canvas.drawCircle(w * 0.88f, h * 0.1f, w * 0.3f, paint)
                paint.color = withAlpha(Color.WHITE, 0.12f)
                canvas.drawCircle(w * 0.08f, h * 0.82f, w * 0.24f, paint)
                canvas.drawCircle(w * 0.94f, h * 0.62f, w * 0.16f, paint)
            }

            ShareCardStyle.Sunset -> {
                paint.color = withAlpha(accent, 0.28f)
                canvas.drawCircle(w * 0.82f, h * 0.14f, w * 0.26f, paint)
                paint.color = withAlpha(Color.WHITE, 0.09f)
                canvas.drawRect(0f, h * 0.88f, w, h, paint)
            }

            ShareCardStyle.Vinyl -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = w * 0.012f
                paint.color = withAlpha(accent, 0.16f)
                val cx = w * 0.86f
                val cy = h * 0.1f
                for (i in 1..6) canvas.drawCircle(cx, cy, w * 0.05f * i, paint)
            }

            ShareCardStyle.Paper -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = w * 0.008f
                paint.color = withAlpha(accent, 0.55f)
                val inset = w * 0.035f
                canvas.drawRect(inset, inset, w - inset, h - inset, paint)
            }

            ShareCardStyle.Neon -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = w * 0.016f
                paint.color = withAlpha(accent, 0.3f)
                canvas.drawCircle(w * 0.88f, h * 0.1f, w * 0.24f, paint)
                paint.strokeWidth = w * 0.008f
                paint.color = withAlpha(accent, 0.18f)
                canvas.drawCircle(w * 0.88f, h * 0.1f, w * 0.34f, paint)
                canvas.drawCircle(w * 0.06f, h * 0.9f, w * 0.2f, paint)
            }
        }
    }

    // --- Drawing helpers ---------------------------------------------------------

    private fun argb(value: Long): Int = (value and 0xFFFFFFFFL).toInt()

    private fun withAlpha(color: Int, alpha: Float): Int = Color.argb(
        (alpha.coerceIn(0f, 1f) * 255f).toInt(),
        Color.red(color),
        Color.green(color),
        Color.blue(color),
    )

    private fun paint(
        color: Int,
        size: Float,
        bold: Boolean = false,
        letterSpacing: Float = 0f,
    ): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        textSize = size
        typeface = Typeface.create(Typeface.DEFAULT, if (bold) Typeface.BOLD else Typeface.NORMAL)
        this.letterSpacing = letterSpacing
    }

    /** One line of [text], cut with an ellipsis when it is wider than [maxWidth]. */
    private fun fitLine(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var cut = text
        while (cut.isNotEmpty() && paint.measureText("$cut…") > maxWidth) cut = cut.dropLast(1)
        return cut.trimEnd() + "…"
    }

    /** Breaks [text] into at most [maxLines] lines that fit [maxWidth]; more text ends with an ellipsis. */
    private fun wrapText(text: String, paint: Paint, maxWidth: Float, maxLines: Int): List<String> {
        if (text.isBlank() || maxLines <= 0) return emptyList()
        val words = text.trim().split(Regex("\\s+"))
        val lines = ArrayList<String>()
        var current = ""
        var consumed = 0
        for ((index, raw) in words.withIndex()) {
            var word = raw
            while (true) {
                val candidate = if (current.isEmpty()) word else "$current $word"
                if (paint.measureText(candidate) <= maxWidth) {
                    current = candidate
                    consumed = index + 1
                    break
                }
                if (current.isNotEmpty()) {
                    lines += current
                    current = ""
                    if (lines.size >= maxLines) break
                    continue
                }
                // A single word wider than a line: cut it where it fits and carry the rest over.
                val count = paint.breakText(word, true, maxWidth, null).coerceIn(1, word.length)
                if (count >= word.length) {
                    current = word
                    consumed = index + 1
                    break
                }
                lines += word.take(count)
                word = word.drop(count)
                consumed = index
                if (lines.size >= maxLines) break
            }
            if (lines.size >= maxLines) break
        }
        if (current.isNotEmpty() && lines.size < maxLines) {
            lines += current
            consumed = words.size
        }
        if (consumed < words.size && lines.isNotEmpty()) {
            var last = lines.last()
            while (last.isNotEmpty() && paint.measureText("$last…") > maxWidth) last = last.dropLast(1)
            lines[lines.size - 1] = last.trimEnd() + "…"
        }
        return lines
    }
}
