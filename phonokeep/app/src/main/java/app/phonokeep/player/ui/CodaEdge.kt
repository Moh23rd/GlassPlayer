package app.phonokeep.player.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.blur.BlurRadiusSpec
import androidx.compose.ui.graphics.blur.BlurStop
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.phonokeep.player.ui.theme.CodaTheme

/** Height of the status bar inset. */
@Composable
fun statusBarHeight(): Dp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

/** Height of the bottom system bar inset. */
@Composable
fun navigationBarHeight(): Dp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

/** Keeps content out of side cutouts (waterfall edges). Zero on phones with top cutouts only. */
@Composable
fun Modifier.cutoutSidePadding(): Modifier =
    windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))

/**
 * Room to leave on both sides of a strip centred on the screen for a camera cutout or a side
 * system bar: the larger of the left and right insets, so the strip stays centred instead of
 * sliding away from one side.
 */
@Composable
fun sideSystemInset(): Dp {
    val cutout = WindowInsets.displayCutout.asPaddingValues()
    val bars = WindowInsets.navigationBars.asPaddingValues()
    val direction = LocalLayoutDirection.current
    return maxOf(
        cutout.calculateLeftPadding(direction),
        cutout.calculateRightPadding(direction),
        bars.calculateLeftPadding(direction),
        bars.calculateRightPadding(direction),
    )
}

/**
 * Top edge effect for pages that scroll up. The page draws edge-to-edge and
 * gets a progressive blur at the top: the blur is strongest at the status bar
 * and falls off to zero at [bandHeight], so scrolled content fades into a soft
 * frosted strip instead of being cut. A light wash of [tint] sits on top so
 * the status bar icons stay readable.
 *
 * Uses the platform progressive blur (Android 13 and newer).
 *
 * @param visible true while the page is scrolled up; the blur eases in.
 * @param bandHeight how far below the top of the page the blur reaches.
 * @param tint colour washed over the band (usually the page background).
 */
@Composable
fun ScrollEdgeBlur(
    visible: Boolean,
    bandHeight: Dp,
    modifier: Modifier = Modifier,
    tint: Color = CodaTheme.colors.background,
    content: @Composable () -> Unit,
) {
    val strength by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(CodaMotion.NORMAL + 20, easing = CodaMotion.Ease),
        label = "edgeBlur",
    )
    Box(modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .blur {
                    if (strength >= 0.01f) {
                        val total = size.height.value.coerceAtLeast(1f)
                        val end = (bandHeight.value / total).coerceIn(0.02f, 1f)
                        val peak = 26.dp * strength
                        blurRadiusSpec = BlurRadiusSpec.verticalGradient(
                            listOf(
                                BlurStop(0f, peak),
                                BlurStop(end * 0.5f, peak * 0.4f),
                                BlurStop(end, 0.dp),
                                BlurStop(1f, 0.dp),
                            ),
                        )
                        edgeTreatment = BlurredEdgeTreatment.Rectangle
                    }
                },
        ) {
            content()
        }
        if (strength >= 0.01f) {
            Box(
                modifier = Modifier.fillMaxWidth().height(bandHeight).drawBehind {
                    drawRect(
                        brush = Brush.verticalGradient(
                            0f to tint.copy(alpha = tint.alpha * 0.50f * strength),
                            0.5f to tint.copy(alpha = tint.alpha * 0.20f * strength),
                            1f to Color.Transparent,
                        ),
                    )
                },
            )
        }
    }
}

/**
 * Horizontal shelf that fades out at the right edge while more cards wait off
 * screen, so a card is never shown with a hard cut.
 */
@Composable
fun ShelfRow(
    modifier: Modifier = Modifier,
    spacing: Dp = 14.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp),
    fade: Color = CodaTheme.colors.background,
    content: LazyListScope.() -> Unit,
) {
    val state = rememberLazyListState()
    val alpha by animateFloatAsState(
        targetValue = if (state.canScrollForward) 1f else 0f,
        animationSpec = tween(240, easing = CodaMotion.Ease),
        label = "shelfFade",
    )
    val fadeWidth = 40.dp
    Box(
        modifier
            .fillMaxWidth()
            .drawWithContent {
                drawContent()
                if (alpha > 0.01f) {
                    val w = fadeWidth.toPx()
                    drawRect(
                        brush = Brush.horizontalGradient(
                            listOf(fade.copy(alpha = 0f), fade.copy(alpha = 0.96f * alpha)),
                            startX = size.width - w,
                            endX = size.width,
                        ),
                        topLeft = Offset(size.width - w, 0f),
                        size = Size(w, size.height),
                    )
                }
            },
    ) {
        LazyRow(
            state = state,
            modifier = Modifier.fillMaxWidth(),
            contentPadding = contentPadding,
            horizontalArrangement = Arrangement.spacedBy(spacing),
            content = content,
        )
    }
}
