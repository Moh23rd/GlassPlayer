package dev.moh23rd.glassplayer.widget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceComposable
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import dev.moh23rd.glassplayer.MainActivity
import dev.moh23rd.glassplayer.R
import dev.moh23rd.glassplayer.artwork.ArtworkLoader
import dev.moh23rd.glassplayer.library.formatTime
import dev.moh23rd.glassplayer.player.RepeatMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Largest side of the cover art decoded for the widgets, in pixels. */
private const val WIDGET_ART_PX = 256

/** Loads the snapshot's cover art for the widgets, off the main thread. */
internal suspend fun loadWidgetArtwork(context: Context, snapshot: WidgetSnapshot): Bitmap? {
    val track = snapshot.toTrack() ?: return null
    return withContext(Dispatchers.IO) {
        runCatching { ArtworkLoader.loadBitmap(context.applicationContext, track, WIDGET_ART_PX) }.getOrNull()
    }
}

/** Opens the Glass Player app from a widget tap. */
@Composable
private fun openApp(): Action {
    val context = LocalContext.current
    return actionStartActivity(
        Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
    )
}

/** The rounded cover-palette card behind every widget. */
@Composable
@GlanceComposable
private fun WidgetSurface(colors: WidgetColors, content: @Composable () -> Unit) {
    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .cornerRadius(24.dp)
            .background(ColorProvider(Color(colors.background)))
            .appWidgetBackground(),
    ) {
        content()
    }
}

@Composable
private fun titleStyle(colors: WidgetColors, sizeSp: Int = 15): TextStyle = TextStyle(
    color = ColorProvider(Color(colors.onBackground)),
    fontSize = sizeSp.sp,
    fontWeight = FontWeight.Bold,
)

@Composable
private fun mutedStyle(colors: WidgetColors, sizeSp: Int = 12): TextStyle = TextStyle(
    color = ColorProvider(Color(colors.onBackgroundMuted)),
    fontSize = sizeSp.sp,
)

@Composable
private fun tinyStyle(colors: WidgetColors): TextStyle = TextStyle(
    color = ColorProvider(Color(colors.onBackgroundMuted)),
    fontSize = 10.sp,
)

/** A round widget button: a soft palette surface, or the cover accent for the main button. */
@Composable
@GlanceComposable
private fun WidgetIcon(
    iconRes: Int,
    description: String,
    onClick: Action,
    colors: WidgetColors,
    modifier: GlanceModifier = GlanceModifier,
    sizeDp: Int = 34,
    tint: Int = colors.onBackground,
    filled: Boolean = false,
) {
    Box(
        modifier = modifier
            .size(sizeDp.dp)
            .cornerRadius((sizeDp / 2).dp)
            .background(ColorProvider(Color(if (filled) colors.accent else colors.surface)))
            .clickable(onClick),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            provider = ImageProvider(iconRes),
            contentDescription = description,
            modifier = GlanceModifier.size((sizeDp * 0.54f).dp),
            colorFilter = ColorFilter.tint(ColorProvider(Color(if (filled) colors.onAccent else tint))),
        )
    }
}

/** The cover art in a rounded tile; a soft music note shows when the song has no cover. */
@Composable
@GlanceComposable
private fun WidgetArt(
    art: Bitmap?,
    colors: WidgetColors,
    sizeDp: Int,
    open: Action,
) {
    val corner = (sizeDp * 0.24f).dp
    Box(
        modifier = GlanceModifier
            .size(sizeDp.dp)
            .cornerRadius(corner)
            .background(ColorProvider(Color(colors.surface)))
            .clickable(open),
        contentAlignment = Alignment.Center,
    ) {
        if (art != null) {
            Image(
                provider = ImageProvider(art),
                contentDescription = "Album art",
                modifier = GlanceModifier.fillMaxSize().cornerRadius(corner),
                contentScale = ContentScale.Crop,
            )
        } else {
            Image(
                provider = ImageProvider(R.drawable.ic_widget_note),
                contentDescription = null,
                modifier = GlanceModifier.size((sizeDp * 0.45f).dp),
                colorFilter = ColorFilter.tint(ColorProvider(Color(colors.onBackgroundMuted))),
            )
        }
    }
}

/** What every widget shows when nothing is playing (or the last queue is empty). */
@Composable
@GlanceComposable
private fun WidgetEmpty(colors: WidgetColors, compact: Boolean = false) {
    val open = openApp()
    Row(
        modifier = GlanceModifier
            .fillMaxSize()
            .padding(horizontal = if (compact) 10.dp else 16.dp, vertical = 8.dp)
            .clickable(open),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            provider = ImageProvider(R.drawable.ic_widget_note),
            contentDescription = null,
            modifier = GlanceModifier.size(if (compact) 22.dp else 30.dp),
            colorFilter = ColorFilter.tint(ColorProvider(Color(colors.accent))),
        )
        Spacer(GlanceModifier.width(10.dp))
        Column(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Glass Player",
                style = titleStyle(colors, if (compact) 13 else 15),
                maxLines = 1,
            )
            Text(
                text = if (compact) "Tap to open" else "Nothing playing · Tap to open",
                style = mutedStyle(colors, if (compact) 10 else 12),
                maxLines = 1,
            )
        }
    }
}

/** 4x1 bar: cover, song, progress line, play/pause and next. */
@Composable
@GlanceComposable
internal fun BarWidgetContent(snapshot: WidgetSnapshot, art: Bitmap?, settings: WidgetSettings) {
    val colors = widgetColors(snapshot.palette, settings.followCoverPalette)
    WidgetSurface(colors) {
        if (!snapshot.hasTrack) {
            WidgetEmpty(colors)
            return@WidgetSurface
        }
        val open = openApp()
        Row(
            modifier = GlanceModifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WidgetArt(art, colors, 46, open)
            Spacer(GlanceModifier.width(10.dp))
            Column(modifier = GlanceModifier.defaultWeight().clickable(open)) {
                Text(snapshot.title, style = titleStyle(colors, 14), maxLines = 1)
                Text(snapshot.artist, style = mutedStyle(colors, 11), maxLines = 1)
                Spacer(GlanceModifier.height(4.dp))
                LinearProgressIndicator(
                    progress = snapshot.progress,
                    modifier = GlanceModifier.fillMaxWidth().height(3.dp),
                    color = ColorProvider(Color(colors.accent)),
                    backgroundColor = ColorProvider(Color(colors.track)),
                )
            }
            Spacer(GlanceModifier.width(8.dp))
            WidgetIcon(
                iconRes = if (snapshot.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play,
                description = if (snapshot.isPlaying) "Pause" else "Play",
                onClick = actionRunCallback<WidgetPlayPauseAction>(),
                colors = colors,
                sizeDp = 38,
                filled = true,
            )
            Spacer(GlanceModifier.width(6.dp))
            WidgetIcon(
                iconRes = R.drawable.ic_widget_next,
                description = "Next",
                onClick = actionRunCallback<WidgetNextAction>(),
                colors = colors,
                sizeDp = 38,
            )
        }
    }
}

/** 4x2 full controls: cover, song, progress with times, shuffle, previous, play, next and repeat. */
@Composable
@GlanceComposable
internal fun ControlsWidgetContent(snapshot: WidgetSnapshot, art: Bitmap?, settings: WidgetSettings) {
    val colors = widgetColors(snapshot.palette, settings.followCoverPalette)
    WidgetSurface(colors) {
        if (!snapshot.hasTrack) {
            WidgetEmpty(colors)
            return@WidgetSurface
        }
        val open = openApp()
        val wide = LocalSize.current.width >= 300.dp
        val artSize = if (wide) 82 else 64
        val button = if (wide) 34 else 27
        val playButton = if (wide) 44 else 35
        val gap = if (wide) 4.dp else 2.dp
        Row(
            modifier = GlanceModifier.fillMaxSize().padding(horizontal = if (wide) 14.dp else 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WidgetArt(art, colors, artSize, open)
            Spacer(GlanceModifier.width(if (wide) 12.dp else 8.dp))
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    text = snapshot.title,
                    style = titleStyle(colors, if (wide) 15 else 14),
                    maxLines = 1,
                    modifier = GlanceModifier.clickable(open),
                )
                Text(
                    text = snapshot.artist,
                    style = mutedStyle(colors, if (wide) 12 else 11),
                    maxLines = 1,
                    modifier = GlanceModifier.clickable(open),
                )
                Spacer(GlanceModifier.height(if (wide) 8.dp else 5.dp))
                LinearProgressIndicator(
                    progress = snapshot.progress,
                    modifier = GlanceModifier.fillMaxWidth().height(4.dp),
                    color = ColorProvider(Color(colors.accent)),
                    backgroundColor = ColorProvider(Color(colors.track)),
                )
                Spacer(GlanceModifier.height(2.dp))
                Row(modifier = GlanceModifier.fillMaxWidth()) {
                    Text(formatTime(snapshot.positionMs), style = tinyStyle(colors), maxLines = 1)
                    Spacer(GlanceModifier.defaultWeight())
                    Text(formatTime(snapshot.durationMs), style = tinyStyle(colors), maxLines = 1)
                }
                Spacer(GlanceModifier.height(if (wide) 6.dp else 4.dp))
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val shuffleOn = snapshot.shuffled
                    WidgetIcon(
                        iconRes = R.drawable.ic_widget_shuffle,
                        description = if (shuffleOn) "Shuffle on" else "Shuffle off",
                        onClick = actionRunCallback<WidgetShuffleAction>(),
                        colors = colors,
                        sizeDp = button,
                        tint = if (shuffleOn) colors.accent else colors.onBackgroundMuted,
                    )
                    Spacer(GlanceModifier.width(gap))
                    WidgetIcon(
                        iconRes = R.drawable.ic_widget_previous,
                        description = "Previous",
                        onClick = actionRunCallback<WidgetPreviousAction>(),
                        colors = colors,
                        sizeDp = button,
                    )
                    Spacer(GlanceModifier.width(gap))
                    WidgetIcon(
                        iconRes = if (snapshot.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play,
                        description = if (snapshot.isPlaying) "Pause" else "Play",
                        onClick = actionRunCallback<WidgetPlayPauseAction>(),
                        colors = colors,
                        sizeDp = playButton,
                        filled = true,
                    )
                    Spacer(GlanceModifier.width(gap))
                    WidgetIcon(
                        iconRes = R.drawable.ic_widget_next,
                        description = "Next",
                        onClick = actionRunCallback<WidgetNextAction>(),
                        colors = colors,
                        sizeDp = button,
                    )
                    Spacer(GlanceModifier.width(gap))
                    val repeat = snapshot.repeatMode
                    WidgetIcon(
                        iconRes = if (repeat == RepeatMode.One) R.drawable.ic_widget_repeat_one else R.drawable.ic_widget_repeat,
                        description = when (repeat) {
                            RepeatMode.Off -> "Repeat off"
                            RepeatMode.All -> "Repeat all"
                            RepeatMode.One -> "Repeat one"
                        },
                        onClick = actionRunCallback<WidgetRepeatAction>(),
                        colors = colors,
                        sizeDp = button,
                        tint = if (repeat == RepeatMode.Off) colors.onBackgroundMuted else colors.accent,
                    )
                }
            }
        }
    }
}

/** 2x2 grid: cover and song on top, progress line, then previous, play/pause and next. */
@Composable
@GlanceComposable
internal fun GridWidgetContent(snapshot: WidgetSnapshot, art: Bitmap?, settings: WidgetSettings) {
    val colors = widgetColors(snapshot.palette, settings.followCoverPalette)
    WidgetSurface(colors) {
        if (!snapshot.hasTrack) {
            WidgetEmpty(colors, compact = true)
            return@WidgetSurface
        }
        val open = openApp()
        Column(modifier = GlanceModifier.fillMaxSize().padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                WidgetArt(art, colors, 56, open)
                Spacer(GlanceModifier.width(10.dp))
                Column(modifier = GlanceModifier.defaultWeight().clickable(open)) {
                    Text(snapshot.title, style = titleStyle(colors, 14), maxLines = 1)
                    Text(snapshot.artist, style = mutedStyle(colors, 11), maxLines = 1)
                }
            }
            Spacer(GlanceModifier.height(6.dp))
            LinearProgressIndicator(
                progress = snapshot.progress,
                modifier = GlanceModifier.fillMaxWidth().height(3.dp),
                color = ColorProvider(Color(colors.accent)),
                backgroundColor = ColorProvider(Color(colors.track)),
            )
            Spacer(GlanceModifier.defaultWeight())
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                WidgetIcon(
                    iconRes = R.drawable.ic_widget_previous,
                    description = "Previous",
                    onClick = actionRunCallback<WidgetPreviousAction>(),
                    colors = colors,
                    sizeDp = 32,
                )
                Spacer(GlanceModifier.width(8.dp))
                WidgetIcon(
                    iconRes = if (snapshot.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play,
                    description = if (snapshot.isPlaying) "Pause" else "Play",
                    onClick = actionRunCallback<WidgetPlayPauseAction>(),
                    colors = colors,
                    sizeDp = 38,
                    filled = true,
                )
                Spacer(GlanceModifier.width(8.dp))
                WidgetIcon(
                    iconRes = R.drawable.ic_widget_next,
                    description = "Next",
                    onClick = actionRunCallback<WidgetNextAction>(),
                    colors = colors,
                    sizeDp = 32,
                )
            }
        }
    }
}

/** Slim pill: 2x1 shows cover, song and play/pause; a wider 4x1 adds previous and next. */
@Composable
@GlanceComposable
internal fun PillWidgetContent(snapshot: WidgetSnapshot, art: Bitmap?, settings: WidgetSettings) {
    val colors = widgetColors(snapshot.palette, settings.followCoverPalette)
    val compact = widgetPillCompact(LocalSize.current.width.value)
    WidgetSurface(colors) {
        if (!snapshot.hasTrack) {
            WidgetEmpty(colors, compact = true)
            return@WidgetSurface
        }
        val open = openApp()
        Row(
            modifier = GlanceModifier.fillMaxSize().padding(horizontal = if (compact) 8.dp else 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WidgetArt(art, colors, if (compact) 32 else 38, open)
            Spacer(GlanceModifier.width(8.dp))
            Column(modifier = GlanceModifier.defaultWeight().clickable(open)) {
                Text(snapshot.title, style = titleStyle(colors, if (compact) 13 else 14), maxLines = 1)
                Text(snapshot.artist, style = mutedStyle(colors, if (compact) 10 else 11), maxLines = 1)
            }
            if (!compact) {
                Spacer(GlanceModifier.width(6.dp))
                WidgetIcon(
                    iconRes = R.drawable.ic_widget_previous,
                    description = "Previous",
                    onClick = actionRunCallback<WidgetPreviousAction>(),
                    colors = colors,
                    sizeDp = 32,
                )
                Spacer(GlanceModifier.width(4.dp))
            }
            WidgetIcon(
                iconRes = if (snapshot.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play,
                description = if (snapshot.isPlaying) "Pause" else "Play",
                onClick = actionRunCallback<WidgetPlayPauseAction>(),
                colors = colors,
                sizeDp = if (compact) 32 else 34,
                filled = true,
            )
            if (!compact) {
                Spacer(GlanceModifier.width(4.dp))
                WidgetIcon(
                    iconRes = R.drawable.ic_widget_next,
                    description = "Next",
                    onClick = actionRunCallback<WidgetNextAction>(),
                    colors = colors,
                    sizeDp = 32,
                )
            }
        }
    }
}

/** Live lyrics: the current synced line in large text and the next line under it. */
@Composable
@GlanceComposable
internal fun LyricsWidgetContent(snapshot: WidgetSnapshot, art: Bitmap?, settings: WidgetSettings) {
    val colors = widgetColors(snapshot.palette, settings.followCoverPalette)
    WidgetSurface(colors) {
        if (!snapshot.hasTrack) {
            WidgetEmpty(colors)
            return@WidgetSurface
        }
        val open = openApp()
        Column(
            modifier = GlanceModifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    provider = ImageProvider(R.drawable.ic_widget_note),
                    contentDescription = null,
                    modifier = GlanceModifier.size(16.dp),
                    colorFilter = ColorFilter.tint(ColorProvider(Color(colors.accent))),
                )
                Spacer(GlanceModifier.width(6.dp))
                Text(
                    text = "${snapshot.title} · ${snapshot.artist}",
                    style = mutedStyle(colors, 11),
                    maxLines = 1,
                    modifier = GlanceModifier.defaultWeight().clickable(open),
                )
                Spacer(GlanceModifier.width(6.dp))
                WidgetIcon(
                    iconRes = if (snapshot.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play,
                    description = if (snapshot.isPlaying) "Pause" else "Play",
                    onClick = actionRunCallback<WidgetPlayPauseAction>(),
                    colors = colors,
                    sizeDp = 30,
                    filled = true,
                )
            }
            Spacer(GlanceModifier.height(8.dp))
            if (snapshot.lyricPlaceholder.isNotBlank()) {
                Text(
                    text = snapshot.lyricPlaceholder,
                    style = TextStyle(
                        color = ColorProvider(Color(colors.onBackgroundMuted)),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    ),
                    maxLines = 2,
                    modifier = GlanceModifier.fillMaxWidth().clickable(open),
                )
            } else {
                Text(
                    text = snapshot.lyricCurrent.ifBlank { "♪" },
                    style = TextStyle(
                        color = ColorProvider(Color(colors.onBackground)),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    ),
                    maxLines = 2,
                    modifier = GlanceModifier.fillMaxWidth().clickable(open),
                )
                if (settings.showNextLyric && snapshot.lyricNext.isNotBlank()) {
                    Spacer(GlanceModifier.height(4.dp))
                    Text(
                        text = snapshot.lyricNext,
                        style = TextStyle(
                            color = ColorProvider(Color(colors.onBackgroundMuted)),
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center,
                        ),
                        maxLines = 1,
                        modifier = GlanceModifier.fillMaxWidth().clickable(open),
                    )
                }
            }
        }
    }
}
