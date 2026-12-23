package dev.moh23rd.glassplayer.ui

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import dev.moh23rd.glassplayer.data.Track
import dev.supergooey.materialglass.components.GlassButtonSize
import dev.supergooey.materialglass.ui.theme.Seeds
import dev.supergooey.materialglass.ui.theme.ThemeSettings

/**
 * Album art for [track], loaded by Coil from the audio file's embedded
 * picture. A soft music note shows while it loads or when the file has none.
 */
@Composable
fun AlbumArt(
    track: Track,
    modifier: Modifier = Modifier,
    corner: Dp = 16.dp,
    contentScale: ContentScale = ContentScale.Crop,
) {
    val context = LocalContext.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(corner))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.MusicNote,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
            modifier = Modifier.fillMaxSize(0.36f),
        )
        AsyncImage(
            model = remember(track.uri) {
                ImageRequest.Builder(context).data(Uri.parse(track.uri)).crossfade(true).build()
            },
            contentDescription = null,
            contentScale = contentScale,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/**
 * Small popup card for light/dark mode and the seed color. A plain Material
 * surface: glass stays on the fixed floating controls only.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BoxScope.ThemePanel(onDismiss: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            ),
    )
    Surface(
        modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(top = 68.dp, end = 16.dp)
            .width(304.dp),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 3.dp,
        shadowElevation = 8.dp,
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (ThemeSettings.dark) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = "Dark theme",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Switch(checked = ThemeSettings.dark, onCheckedChange = { ThemeSettings.dark = it })
            }
            Text(
                text = "Seed colour",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Seeds.forEach { seed ->
                    SeedSwatch(
                        seed = seed,
                        selected = seed == ThemeSettings.seed,
                        onClick = { ThemeSettings.seed = seed },
                    )
                }
            }
        }
    }
}

/** One seed color choice. A null seed means "use the wallpaper's colors". */
@Composable
private fun SeedSwatch(seed: Color?, selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val fill = if (seed == null) {
        Modifier.background(
            Brush.sweepGradient(listOf(scheme.primary, scheme.tertiary, scheme.secondary, scheme.primary)),
        )
    } else {
        Modifier.background(seed)
    }
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .then(fill)
            .then(if (selected) Modifier.border(3.dp, scheme.onSurface, CircleShape) else Modifier)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (seed == null) {
            Icon(
                imageVector = Icons.Rounded.Wallpaper,
                contentDescription = "Wallpaper colours",
                tint = Color.White,
                modifier = Modifier.padding(8.dp),
            )
        }
    }
}

/** Height of the glass media controls, for spacing other content around them. */
val MediaControlsHeight: Dp = 96.dp

/** Height of the small glass buttons used in the top bars. */
val SmallGlassButton: GlassButtonSize = GlassButtonSize.Small
