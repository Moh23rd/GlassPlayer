package app.nacre.player.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nacre.player.ui.theme.CodaTheme
import app.nacre.player.ui.theme.CodaType

/**
 * Launch screen: the app mark in the accent gradient and the app name, held
 * for a moment while the playback service connects, then handed over to the
 * app with a soft fade. The mark springs in and the name drifts up after it.
 */
@Composable
fun CodaSplash() {
    val colors = CodaTheme.colors
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }
    val mark by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 240f),
        label = "splashMark",
    )
    val title by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = tween(420, delayMillis = 90, easing = CodaMotion.Ease),
        label = "splashTitle",
    )
    Box(Modifier.fillMaxSize().background(colors.background), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(96.dp)
                    .graphicsLayer {
                        scaleX = 0.84f + 0.16f * mark
                        scaleY = scaleX
                        alpha = mark.coerceIn(0f, 1f)
                    }
                    .shadow(
                        24.dp,
                        RoundedCornerShape(28.dp),
                        clip = false,
                        ambientColor = colors.accent.copy(alpha = 0.32f),
                        spotColor = colors.accent.copy(alpha = 0.32f),
                    )
                    .clip(RoundedCornerShape(28.dp))
                    .background(Brush.linearGradient(listOf(colors.accent, colors.accentDeep))),
                contentAlignment = Alignment.Center,
            ) {
                CodaIcon(CodaIcons.MusicNote, Color.White, size = 46.dp)
            }
            Spacer(Modifier.height(20.dp))
            CodaText(
                "Nacre",
                style = CodaType.DetailTitle.copy(fontSize = 26.sp, letterSpacing = 0.4.sp),
                color = colors.text,
                modifier = Modifier.graphicsLayer {
                    alpha = title
                    translationY = (1f - title) * 10.dp.toPx()
                },
            )
        }
    }
}
