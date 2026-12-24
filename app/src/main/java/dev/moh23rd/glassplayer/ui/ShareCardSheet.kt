package dev.moh23rd.glassplayer.ui

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.moh23rd.glassplayer.data.Track
import dev.moh23rd.glassplayer.lyrics.Lyrics
import dev.moh23rd.glassplayer.lyrics.LyricsSource
import dev.moh23rd.glassplayer.settings.AppSettings
import dev.moh23rd.glassplayer.share.ShareCardContent
import dev.moh23rd.glassplayer.share.ShareCardKind
import dev.moh23rd.glassplayer.share.ShareCardRenderer
import dev.moh23rd.glassplayer.share.ShareCardSize
import dev.moh23rd.glassplayer.share.ShareCardStyle
import dev.moh23rd.glassplayer.share.isDrawable
import dev.moh23rd.glassplayer.share.lyricsShareCard
import dev.moh23rd.glassplayer.share.receiptShareCard
import dev.moh23rd.glassplayer.share.shareCardText
import dev.moh23rd.glassplayer.share.songShareCard
import dev.moh23rd.glassplayer.stats.RecapPeriod
import dev.moh23rd.glassplayer.stats.StatsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.time.YearMonth
import java.util.Date
import java.util.Locale

/**
 * The plain Material share card sheet (Segment 12). It shows a preview of the
 * card and lets the listener pick the kind (song card, lyrics image or
 * listening receipt), the style (six choices) and the size (story, portrait
 * or square). "Save PNG" draws the card and saves it in
 * `Pictures/GlassPlayer`; "Share" saves it and opens Android's share sheet.
 * The chosen style and size are saved as the defaults in Settings →
 * Appearance → Share cards. Glass stays on the fixed controls; the sheet is
 * plain Material.
 *
 * [initialKind] picks the card the sheet opens with; kinds that need a song
 * ([ShareCardKind.Song], [ShareCardKind.Lyrics]) are offered when [track] is
 * set, and [ShareCardKind.Receipt] is offered when [tracks] is not empty.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ShareCardSheet(
    tracks: List<Track>,
    initialKind: ShareCardKind,
    track: Track?,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val notify = rememberNotifier()
    val scope = rememberCoroutineScope()
    val style = AppSettings.shareCardStyleState
    val size = AppSettings.shareCardSizeState
    val stats = StatsStore.stats
    val kinds = remember(track, tracks.isNotEmpty()) {
        buildList {
            if (track != null) {
                add(ShareCardKind.Song)
                add(ShareCardKind.Lyrics)
            }
            if (tracks.isNotEmpty()) add(ShareCardKind.Receipt)
        }
    }
    var kind by rememberSaveable(initialKind) {
        mutableStateOf(if (initialKind in kinds) initialKind else kinds.firstOrNull() ?: ShareCardKind.Song)
    }
    var lyrics by remember(track?.id) { mutableStateOf<Lyrics?>(null) }
    var lyricsLoaded by remember(track?.id) { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    val dateLabel = remember {
        SimpleDateFormat("d MMM yyyy", Locale.US).format(Date())
    }

    LaunchedEffect(kind, track?.id) {
        if (kind == ShareCardKind.Lyrics && track != null && !lyricsLoaded) {
            lyrics = LyricsSource.load(context, track)
            lyricsLoaded = true
        }
    }

    val content: ShareCardContent? = remember(kind, style, size, track, lyrics, stats, tracks, dateLabel) {
        when (kind) {
            ShareCardKind.Song -> track?.let { songShareCard(it, style, size, dateLabel) }
            ShareCardKind.Lyrics -> track?.let { lyricsShareCard(it, lyrics, style, size, dateLabel = dateLabel) }
            ShareCardKind.Receipt -> {
                val month = YearMonth.now()
                val period = RecapPeriod.ofMonth(month.year, month.monthValue)
                receiptShareCard(
                    stats = stats,
                    tracks = tracks,
                    periodLabel = period.label(),
                    fromSec = period.fromSec(),
                    toSec = period.toSec(),
                    style = style,
                    size = size,
                    dateLabel = dateLabel,
                )
            }
        }
    }
    val drawable = content != null && content.isDrawable

    val export: (Boolean) -> Unit = { share ->
        val card = content
        if (card != null && drawable && !saving) {
            saving = true
            scope.launch {
                val uri = withContext(Dispatchers.IO) {
                    val art = if (card.kind != ShareCardKind.Receipt && track != null) {
                        ShareCardRenderer.loadArt(context, track.uri)
                    } else {
                        null
                    }
                    val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
                    val saved = ShareCardRenderer.savePng(context, card, art, stamp)
                    art?.recycle()
                    saved
                }
                saving = false
                if (uri == null) {
                    notify("Could not save the image")
                    return@launch
                }
                if (share) {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "image/png"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        putExtra(Intent.EXTRA_TEXT, shareCardText(card))
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    runCatching { context.startActivity(Intent.createChooser(send, "Share card")) }
                    onDismiss()
                } else {
                    notify("Saved to Pictures/GlassPlayer")
                }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Share card",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (content != null) {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    ShareCardPreview(content = content, track = track)
                }
            }
            if (kinds.size > 1) {
                Text(
                    text = "Card",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    kinds.forEach { option ->
                        FilterChip(
                            selected = kind == option,
                            onClick = { kind = option },
                            label = { Text(option.label) },
                        )
                    }
                }
            }
            Text(
                text = "Style",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ShareCardStyle.entries.forEach { option ->
                    FilterChip(
                        selected = style == option,
                        onClick = { AppSettings.setShareCardStyle(context, option) },
                        label = { Text(option.label) },
                    )
                }
            }
            Text(
                text = "Size",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ShareCardSize.entries.forEach { option ->
                    FilterChip(
                        selected = size == option,
                        onClick = { AppSettings.setShareCardSize(context, option) },
                        label = { Text("${option.label} ${option.width}×${option.height}") },
                    )
                }
            }
            if (content != null && !drawable) {
                Text(
                    text = "This song has no lyrics yet, so a lyrics image can't be made. " +
                        "Pick another card or add lyrics in the file's tags.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = { export(false) },
                    enabled = drawable && !saving,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.width(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Save PNG")
                }
                OutlinedButton(
                    onClick = { export(true) },
                    enabled = drawable && !saving,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.width(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Share")
                }
            }
        }
    }
}

/**
 * A plain Material preview of the card: the same colours, text and rows the
 * PNG has, scaled to the sheet. [track] supplies the album art for a song or
 * lyrics card.
 */
@Composable
private fun ShareCardPreview(content: ShareCardContent, track: Track?) {
    val style = content.style
    val textColor = Color(style.textColor)
    val accentColor = Color(style.accentColor)
    Box(
        modifier = Modifier
            .fillMaxWidth(0.62f)
            .aspectRatio(content.size.width.toFloat() / content.size.height.toFloat())
            .clip(RoundedCornerShape(18.dp))
            .background(Brush.linearGradient(listOf(Color(style.topColor), Color(style.bottomColor))))
            .padding(14.dp),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Text(
                text = content.eyebrow.uppercase(Locale.ROOT),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, letterSpacing = 1.sp),
                color = textColor.copy(alpha = 0.82f),
                maxLines = 1,
            )
            Spacer(Modifier.height(6.dp))
            when (content.kind) {
                ShareCardKind.Song -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (track != null) {
                            AlbumArt(
                                track = track,
                                modifier = Modifier
                                    .aspectRatio(1f)
                                    .fillMaxHeight(),
                                corner = 12.dp,
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = content.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.sp, lineHeight = 15.sp),
                        color = textColor,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = content.artist,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                        color = textColor.copy(alpha = 0.84f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val meta = listOf(content.album, content.durationLabel).filter { it.isNotBlank() }.joinToString(" · ")
                    if (meta.isNotBlank()) {
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp),
                            color = textColor.copy(alpha = 0.64f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                ShareCardKind.Lyrics -> {
                    Text(
                        text = content.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.sp),
                        color = textColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = content.artist,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp),
                        color = textColor.copy(alpha = 0.74f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (content.lyricLines.isEmpty()) {
                            Text(
                                text = "No lyrics for this song yet.",
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                                color = textColor.copy(alpha = 0.72f),
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                content.lyricLines.forEachIndexed { index, line ->
                                    Text(
                                        text = line,
                                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 10.sp, lineHeight = 13.sp),
                                        color = textColor.copy(alpha = if (index == 0) 1f else 0.78f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }

                ShareCardKind.Receipt -> {
                    Text(
                        text = content.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp),
                        color = textColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = content.artist,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp),
                        color = textColor.copy(alpha = 0.74f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(6.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        content.receiptRows.take(8).forEach { row ->
                            Row(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = row.label,
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp),
                                    color = textColor.copy(alpha = 0.72f),
                                    maxLines = 1,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = row.value,
                                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 9.sp),
                                    color = textColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = content.footer.uppercase(Locale.ROOT),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, letterSpacing = 1.sp),
                    color = accentColor,
                    maxLines = 1,
                )
                if (content.dateLabel.isNotBlank()) {
                    Text(
                        text = content.dateLabel,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 8.sp),
                        color = textColor.copy(alpha = 0.62f),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
