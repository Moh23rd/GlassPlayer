package app.nacre.player.ui.onboarding

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.nacre.player.R
import app.nacre.player.ui.design.NacreMotion
import app.nacre.player.ui.design.NacreSpace
import app.nacre.player.ui.design.NacreTheme
import app.nacre.player.ui.design.ProvideNacreTheme
import kotlinx.coroutines.delay

/** The spinner is held back this long so a fast start never flashes it. */
private const val LOADING_DELAY_MS = 800L

/**
 * The rebuilt splash (spec section 6.1): a plain background with the Nacre
 * mark at 96 dp, the app name in Title3 below and the tagline in subhead.
 * No glass and no controls. When start-up takes more than 800 ms, a 20 dp
 * accent spinner and a short "Starting playback…" line fades in at the
 * bottom. The background blends from the theme surface to `bg` over the
 * Colour duration (instant with Reduce Motion).
 */
@Composable
fun SplashScreen(modifier: Modifier = Modifier) {
    ProvideNacreTheme {
        SplashBody(modifier)
    }
}

@Composable
private fun SplashBody(modifier: Modifier = Modifier) {
    val colors = NacreTheme.colors
    val type = NacreTheme.type
    val reduced = NacreTheme.reducedMotion
    val startColor = MaterialTheme.colorScheme.surface
    var firstFrame by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { firstFrame = true }
    val background by animateColorAsState(
        targetValue = if (firstFrame) colors.bg else startColor,
        animationSpec = NacreMotion.colour(reduced),
        label = "splashBackground",
    )
    var showLoading by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(LOADING_DELAY_MS)
        showLoading = true
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(background),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = NacreSpace.xxl),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            NacreMark(modifier = Modifier.size(96.dp))
            Spacer(Modifier.height(NacreSpace.l))
            Text(
                text = stringResource(R.string.app_name),
                style = type.title3Emphasized,
                color = colors.label,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(NacreSpace.xs))
            Text(
                text = stringResource(R.string.splash_tagline),
                style = type.subhead,
                color = colors.label2,
                textAlign = TextAlign.Center,
            )
        }
        if (showLoading) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 44.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = colors.accent,
                    strokeWidth = 2.dp,
                )
                Spacer(Modifier.height(NacreSpace.m))
                Text(
                    text = stringResource(R.string.splash_starting),
                    style = type.footnote,
                    color = colors.label2,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/**
 * The launcher mark: the jade launcher background with the ivory pearl and
 * play mark on top, cropped the same way an adaptive launcher icon is (the
 * layers draw at 1.5x on the 108 dp canvas so the safe zone fills the tile).
 */
@Composable
private fun NacreMark(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.clip(RoundedCornerShape(24.dp)),
    ) {
        Image(
            painter = painterResource(R.drawable.ic_launcher_background),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
        )
        Image(
            painter = painterResource(R.drawable.ic_launcher_foreground),
            contentDescription = null,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = 1.5f
                    scaleY = 1.5f
                },
            contentScale = ContentScale.Crop,
        )
    }
}
