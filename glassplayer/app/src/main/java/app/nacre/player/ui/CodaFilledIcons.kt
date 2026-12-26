package app.nacre.player.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Filled glyphs for the transport buttons, likes and stars. */
object CodaFilledIcons {
    val Play: ImageVector by lazy { filled("PlayFilled", "M7 4.5v15l13-7.5z") }
    val Pause: ImageVector by lazy { filled("PauseFilled", "M7 5h3.6v14H7z", "M13.4 5H17v14h-3.6z") }
    val Previous: ImageVector by lazy { filled("PreviousFilled", "M12.3 6v12l-8.6-6z", "M20.6 6v12l-8.3-6z") }
    val Next: ImageVector by lazy { filled("NextFilled", "M11.7 6v12l8.6-6z", "M3.4 6v12l8.3-6z") }
    val Heart: ImageVector by lazy { filled("HeartFilled", "M2 9.5a5.5 5.5 0 0 1 9.591-3.676.56.56 0 0 0 .818 0A5.49 5.49 0 0 1 22 9.5c0 2.29-1.5 4-3 5.5l-5.492 5.313a2 2 0 0 1-3 .019L5 15c-1.5-1.5-3-3.2-3-5.5") }
    val Star: ImageVector by lazy { filled("StarFilled", "M11.525 2.295a.53.53 0 0 1 .95 0l2.31 4.679a2.123 2.123 0 0 0 1.595 1.16l5.166.756a.53.53 0 0 1 .294.904l-3.736 3.638a2.123 2.123 0 0 0-.611 1.878l.882 5.14a.53.53 0 0 1-.771.56l-4.618-2.428a2.122 2.122 0 0 0-1.973 0L6.396 21.01a.53.53 0 0 1-.77-.56l.881-5.139a2.122 2.122 0 0 0-.611-1.879L2.16 9.795a.53.53 0 0 1 .294-.906l5.165-.755a2.122 2.122 0 0 0 1.597-1.16z") }
}

private fun filled(name: String, vararg paths: String): ImageVector {
    val builder = ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
    paths.forEach { d ->
        builder.addPath(
            pathData = addPathNodes(d),
            fill = SolidColor(Color.Black),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.4f,
            strokeLineJoin = StrokeJoin.Round,
        )
    }
    return builder.build()
}
