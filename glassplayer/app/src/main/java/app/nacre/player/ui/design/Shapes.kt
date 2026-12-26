package app.nacre.player.ui.design

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Shape factories for the [NacreShape] tokens. Compose draws circular-corner
 * rounded rectangles; the tokens already carry the radii to use, so no extra
 * smoothing is applied.
 */

/** A stadium shape: chips, capsule buttons, pills. */
fun capsuleShape(): Shape = RoundedCornerShape(percent = 50)

/** A rounded rectangle with the same radius on every corner. */
fun roundedShape(radius: Dp): Shape = RoundedCornerShape(radius)

/** A sheet panel: rounded top corners, square bottom corners. */
fun sheetShape(radius: Dp = NacreShape.sheet): Shape =
    RoundedCornerShape(topStart = radius, topEnd = radius, bottomEnd = 0.dp, bottomStart = 0.dp)

/** A context menu card. */
fun menuShape(): Shape = RoundedCornerShape(NacreShape.menu)

/** An inset-grouped card. */
fun cardShape(): Shape = RoundedCornerShape(NacreShape.card)

/** Artwork at the token for a song row. */
fun rowArtShape(): Shape = RoundedCornerShape(NacreShape.artRow)

/** Artwork at the token for grid tiles. */
fun tileArtShape(): Shape = RoundedCornerShape(NacreShape.artTile)

/** Artwork at the token for hero artwork. */
fun heroArtShape(): Shape = RoundedCornerShape(NacreShape.artHero)
