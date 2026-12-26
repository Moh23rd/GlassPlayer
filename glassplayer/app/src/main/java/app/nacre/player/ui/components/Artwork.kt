package app.nacre.player.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.nacre.player.ui.design.NacreMotion
import app.nacre.player.ui.design.NacreShape
import app.nacre.player.ui.design.NacreTheme
import app.nacre.player.ui.icons.GenIcons

/**
 * Artwork with the shared placeholder, corner and cross-fade. [bitmap] is
 * null while art loads or when a track has none; the placeholder is a tile in
 * [placeholderColor] (default: the theme's fill) with a note glyph, so lists
 * never jump when art arrives. Art changes cross-fade over 180 ms; Reduce
 * Motion swaps at once.
 *
 * [shadow] adds a soft dark elevation for hero artwork (album pages, Now
 * Playing). Keep it off inside lists and grids.
 */
@Composable
fun AmArtwork(
    bitmap: ImageBitmap?,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = NacreShape.artTile,
    placeholderColor: Color = Color.Unspecified,
    contentDescription: String? = null,
    showPlaceholderGlyph: Boolean = true,
    shadow: Boolean = false,
) {
    val colors = NacreTheme.colors
    val reduced = NacreTheme.reducedMotion
    val shape = RoundedCornerShape(cornerRadius)
    val holder = if (placeholderColor.isSpecified) placeholderColor else colors.fill
    Box(
        modifier = modifier
            .then(
                if (shadow) {
                    Modifier.shadow(
                        elevation = 16.dp,
                        shape = shape,
                        clip = false,
                        ambientColor = Color.Black,
                        spotColor = Color.Black,
                    )
                } else {
                    Modifier
                },
            )
            .clip(shape)
            .background(holder),
        contentAlignment = Alignment.Center,
    ) {
        Crossfade(
            targetState = bitmap,
            animationSpec = NacreMotion.fade(reduced),
            label = "amArtwork",
        ) { image ->
            if (image != null) {
                Image(
                    bitmap = image,
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    if (showPlaceholderGlyph) {
                        Icon(
                            imageVector = GenIcons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = colors.label3,
                            modifier = Modifier.fillMaxSize(0.40f),
                        )
                    }
                }
            }
        }
    }
}
