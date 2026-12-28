package app.nacre.player.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nacre.player.R
import app.nacre.player.settings.AppSettings
import app.nacre.player.ui.theme.CodaAccent
import app.nacre.player.ui.theme.CodaTheme
import app.nacre.player.ui.theme.CodaThemeMode
import app.nacre.player.ui.theme.CodaType
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** Pages of the welcome tour, in order. */
private enum class OnboardingPage(val title: String, val body: String) {
    Welcome("Welcome to Nacre", "A calm, offline music player for the songs on your phone."),
    Private("Your music stays yours", "No accounts, no ads and no internet. Playlists, likes, lyrics and stats stay on this device."),
    Style("Make it yours", "Pick a theme and an accent colour. You can change them any time in Settings."),
    Library("Bring in your music", "Allow access to audio files so Nacre can build your library on this phone."),
}

/**
 * The first-launch welcome tour: four animated pages over a soft accent glow,
 * with the app's own type, colours and controls. The third page lets the
 * listener pick a theme and accent colour right away, and the last asks for
 * audio access once. Finish or Skip remembers the tour is done.
 */
@Composable
fun OnboardingScreen(
    hasPermission: Boolean,
    requestPermission: () -> Unit,
    onDone: () -> Unit,
) {
    val colors = CodaTheme.colors
    val pages = OnboardingPage.entries
    val pager = rememberPagerState(pageCount = { pages.size })
    val scope = rememberCoroutineScope()
    val lastPage = pages.lastIndex
    val onLast = pager.currentPage == lastPage
    val next: () -> Unit = {
        if (pager.currentPage < lastPage) {
            scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
            Unit
        } else {
            onDone()
        }
    }

    Box(Modifier.fillMaxSize().background(colors.background)) {
        OnboardingBackdrop()
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            // Top bar: the app mark on the left, Skip on the right.
            Row(
                modifier = Modifier.fillMaxWidth().height(52.dp).padding(start = 22.dp, end = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BrandMark(size = 26.dp, glyphSize = 16.dp)
                Spacer(Modifier.width(8.dp))
                CodaText("Nacre", style = CodaType.CardTitle.copy(fontSize = 17.sp), maxLines = 1, modifier = Modifier.weight(1f))
                Box(Modifier.width(64.dp), contentAlignment = Alignment.CenterEnd) {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = !onLast,
                        enter = fadeIn(tween(CodaMotion.NORMAL)),
                        exit = fadeOut(tween(CodaMotion.QUICK)),
                    ) {
                        CodaText(
                            "Skip",
                            modifier = Modifier.clip(RoundedCornerShape(50)).tap(onDone).padding(horizontal = 12.dp, vertical = 10.dp),
                            style = CodaType.Button.copy(fontSize = 15.sp),
                            color = colors.accent,
                            maxLines = 1,
                        )
                    }
                }
            }
            HorizontalPager(
                state = pager,
                // The heroes drift with the swipe; clip them to the page so neighbours never peek in.
                modifier = Modifier.weight(1f).fillMaxWidth().clipToBounds(),
                beyondViewportPageCount = 1,
                pageSpacing = 0.dp,
            ) { index ->
                OnboardingPageBody(
                    page = pages[index],
                    index = index,
                    pager = pager,
                    hasPermission = hasPermission,
                    requestPermission = requestPermission,
                )
            }
            // Dots and the main action.
            Column(Modifier.fillMaxWidth().padding(start = 28.dp, end = 28.dp, top = 6.dp, bottom = 14.dp)) {
                Row(
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    repeat(pages.size) { i ->
                        val on = i == pager.currentPage
                        val width by animateDpAsState(
                            targetValue = if (on) 24.dp else 7.dp,
                            animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 500f),
                            label = "dotWidth",
                        )
                        val color by animateColorAsState(
                            targetValue = if (on) colors.accent else colors.textTertiary,
                            animationSpec = tween(CodaMotion.NORMAL, easing = CodaMotion.Ease),
                            label = "dotColor",
                        )
                        Box(
                            Modifier
                                .height(7.dp)
                                .width(width)
                                .clip(RoundedCornerShape(50))
                                .background(color)
                                .semantics { selected = on },
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))
                PlayPill(
                    text = if (onLast) "Get started" else "Next",
                    onClick = next,
                    icon = if (onLast) CodaIcons.Check else CodaIcons.ChevronRight,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** Soft accent glows in two corners so the tour has depth without a picture. */
@Composable
private fun OnboardingBackdrop() {
    val colors = CodaTheme.colors
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val glow = if (colors.dark) 0.22f else 0.14f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(colors.accent.copy(alpha = glow), Color.Transparent),
                center = Offset(w * 0.86f, h * 0.14f),
                radius = w * 0.85f,
            ),
            radius = w * 0.85f,
            center = Offset(w * 0.86f, h * 0.14f),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(colors.accent.copy(alpha = glow * 0.7f), Color.Transparent),
                center = Offset(w * 0.08f, h * 0.80f),
                radius = w * 0.70f,
            ),
            radius = w * 0.70f,
            center = Offset(w * 0.08f, h * 0.80f),
        )
    }
}

/** The round accent brand mark with the double note of the app icon. */
@Composable
private fun BrandMark(size: androidx.compose.ui.unit.Dp, glyphSize: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier) {
    val colors = CodaTheme.colors
    Box(
        modifier = modifier.size(size).clip(CircleShape).background(Brush.linearGradient(listOf(colors.accent, colors.accentDeep))),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_notification),
            contentDescription = null,
            colorFilter = ColorFilter.tint(Color.White),
            modifier = Modifier.size(glyphSize),
        )
    }
}

/** One page: an animated hero above the title and the body text. */
@Composable
private fun OnboardingPageBody(
    page: OnboardingPage,
    index: Int,
    pager: PagerState,
    hasPermission: Boolean,
    requestPermission: () -> Unit,
) {
    val colors = CodaTheme.colors
    // Each page is clipped to its own slot, so a drifting hero never reaches into the next page.
    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
        val heroHeight = (maxHeight * 0.56f).coerceIn(170.dp, 300.dp)
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            // The hero drifts and fades with the swipe, a little faster than the text.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(heroHeight)
                    .graphicsLayer {
                        val off = (pager.currentPage - index) + pager.currentPageOffsetFraction
                        translationX = off * size.width * 0.32f
                        alpha = (1f - abs(off) * 0.55f).coerceIn(0f, 1f)
                        val s = 1f - abs(off) * 0.06f
                        scaleX = s
                        scaleY = s
                    },
                contentAlignment = Alignment.Center,
            ) {
                when (page) {
                    OnboardingPage.Welcome -> WelcomeHero()
                    OnboardingPage.Private -> PrivateHero()
                    OnboardingPage.Style -> StyleHero()
                    OnboardingPage.Library -> LibraryHero(hasPermission = hasPermission)
                }
            }
            Spacer(Modifier.height(8.dp))
            Column(
                modifier = Modifier.fillMaxWidth().graphicsLayer {
                    val off = (pager.currentPage - index) + pager.currentPageOffsetFraction
                    translationX = off * size.width * 0.16f
                    alpha = (1f - abs(off) * 0.75f).coerceIn(0f, 1f)
                },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CodaText(
                    page.title,
                    style = CodaType.PageTitle.copy(fontSize = 28.sp, lineHeight = 34.sp),
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(8.dp))
                CodaText(
                    page.body,
                    style = CodaType.Body.copy(fontSize = 15.sp, lineHeight = 22.sp),
                    color = colors.textSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = 330.dp),
                )
                if (page == OnboardingPage.Library) {
                    Spacer(Modifier.height(16.dp))
                    AnimatedVisibility(
                        visible = !hasPermission,
                        enter = fadeIn(tween(CodaMotion.NORMAL)),
                        exit = fadeOut(tween(CodaMotion.QUICK)),
                    ) {
                        PillButton(
                            text = "Allow access",
                            onClick = requestPermission,
                            icon = CodaIcons.Check,
                            background = colors.accentSoft,
                            foreground = colors.accent,
                            height = 42.dp,
                            modifier = Modifier.padding(horizontal = 10.dp),
                        )
                    }
                    AnimatedVisibility(
                        visible = hasPermission,
                        enter = fadeIn(tween(CodaMotion.NORMAL)) + scaleIn(tween(CodaMotion.NORMAL, easing = CodaMotion.Ease), initialScale = 0.9f),
                        exit = fadeOut(tween(CodaMotion.QUICK)) + scaleOut(tween(CodaMotion.QUICK), targetScale = 0.9f),
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(colors.accentSoft)
                                .padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            CodaIcon(CodaIcons.Check, colors.accent, size = 16.dp, strokeScale = 1.1f)
                            CodaText("Music access is on", style = CodaType.Secondary.copy(fontWeight = FontWeight.SemiBold), color = colors.accent, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

/** A looping 0..1 phase that drives the smooth, slow motion of the heroes. */
@Composable
private fun rememberPhase(durationMs: Int): State<Float> {
    val transition = rememberInfiniteTransition(label = "hero")
    return transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(durationMs, easing = LinearEasing), RepeatMode.Restart),
        label = "phase",
    )
}

/** Page 1: the app mark with breathing rings, drifting note tiles and a live equaliser. */
@Composable
private fun WelcomeHero() {
    val colors = CodaTheme.colors
    val accent = colors.accent
    val accentDeep = colors.accentDeep
    val phase = rememberPhase(2600)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(260.dp)) {
            val p = phase.value
            repeat(3) { i ->
                val ring = (p + i / 3f) % 1f
                val radius = size.minDimension * (0.36f + 0.17f * ring)
                drawCircle(
                    color = accent.copy(alpha = 0.26f * (1f - ring)),
                    radius = radius,
                    style = Stroke(width = 2.dp.toPx()),
                )
            }
        }
        HeroTile(
            icon = CodaIcons.Heart,
            rotation = -12f,
            modifier = Modifier.align(Alignment.TopStart).padding(start = 26.dp, top = 26.dp),
            phase = phase,
            lag = 0f,
            amplitude = 9f,
        )
        HeroTile(
            icon = CodaIcons.Waveform,
            rotation = 10f,
            modifier = Modifier.align(Alignment.TopEnd).padding(end = 26.dp, top = 44.dp),
            phase = phase,
            lag = 0.35f,
            amplitude = 7f,
        )
        HeroTile(
            icon = CodaIcons.List,
            rotation = 8f,
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 44.dp, bottom = 44.dp),
            phase = phase,
            lag = 0.6f,
            amplitude = 8f,
        )
        HeroTile(
            icon = CodaIcons.Star,
            rotation = -8f,
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 42.dp, bottom = 54.dp),
            phase = phase,
            lag = 0.8f,
            amplitude = 6f,
        )
        // The app mark: the accent gradient with the double note.
        Box(
            modifier = Modifier
                .size(128.dp)
                .graphicsLayer {
                    val s = 1f + 0.02f * sin(phase.value * 2f * PI.toFloat())
                    scaleX = s
                    scaleY = s
                }
                .shadow(26.dp, RoundedCornerShape(36.dp), clip = false, ambientColor = accent.copy(alpha = 0.45f), spotColor = accent.copy(alpha = 0.45f))
                .clip(RoundedCornerShape(36.dp))
                .background(Brush.linearGradient(listOf(accent, accentDeep))),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_notification),
                contentDescription = null,
                colorFilter = ColorFilter.tint(Color.White),
                modifier = Modifier.size(88.dp),
            )
        }
        // A small live equaliser pill under the mark.
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .clip(RoundedCornerShape(50))
                .background(colors.surface)
                .padding(horizontal = 16.dp, vertical = 11.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(7) { i ->
                val heightFraction = (0.35f + 0.65f * abs(sin(phase.value * 2f * PI.toFloat() + i * 0.9f))).coerceIn(0.2f, 1f)
                Box(
                    Modifier
                        .width(3.dp)
                        .height((6 + 16 * heightFraction).dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (i % 2 == 0) accent else colors.textTertiary),
                )
            }
        }
    }
}

@Composable
private fun HeroTile(
    icon: ImageVector,
    rotation: Float,
    modifier: Modifier = Modifier,
    phase: State<Float>,
    lag: Float,
    amplitude: Float,
) {
    val colors = CodaTheme.colors
    Box(
        modifier = modifier
            .graphicsLayer {
                val bob = sin((phase.value + lag) * 2f * PI.toFloat()) * amplitude
                translationY = bob.dp.toPx()
                rotationZ = rotation
            }
            .size(52.dp)
            .shadow(10.dp, RoundedCornerShape(16.dp), clip = false, ambientColor = Color.Black.copy(alpha = 0.12f), spotColor = Color.Black.copy(alpha = 0.12f))
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surface)
            .border(1.dp, colors.background.copy(alpha = 0.7f), RoundedCornerShape(16.dp)),
        contentAlignment = Alignment.Center,
    ) {
        CodaIcon(icon, colors.accent, size = 24.dp)
    }
}

/** Page 2: a fanned stack of library cards with an "Offline only" pill in front. */
@Composable
private fun PrivateHero() {
    val colors = CodaTheme.colors
    val phase = rememberPhase(3200)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        FanCard(
            icon = CodaIcons.List,
            brush = Brush.linearGradient(listOf(colors.surfaceStrong, colors.surface)),
            tint = colors.text,
            startRotation = 13f,
            offsetX = 56f,
            offsetY = -12f,
            phase = phase,
            lag = 0.3f,
        )
        FanCard(
            icon = CodaIcons.Heart,
            brush = Brush.linearGradient(listOf(colors.accent, colors.accentDeep)),
            tint = Color.White,
            startRotation = -12f,
            offsetX = -58f,
            offsetY = -4f,
            phase = phase,
            lag = 0.1f,
        )
        FanCard(
            icon = CodaIcons.MusicNote,
            brush = Brush.linearGradient(listOf(colors.surfaceStrong, colors.surface)),
            tint = colors.accent,
            startRotation = 0f,
            offsetX = 0f,
            offsetY = 22f,
            phase = phase,
            lag = 0.5f,
            front = true,
        )
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 6.dp)
                .shadow(12.dp, RoundedCornerShape(50), clip = false, ambientColor = Color.Black.copy(alpha = 0.16f), spotColor = Color.Black.copy(alpha = 0.16f))
                .clip(RoundedCornerShape(50))
                .background(colors.background)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            CodaIcon(CodaIcons.Check, colors.accent, size = 16.dp, strokeScale = 1.1f)
            CodaText("Offline only", style = CodaType.Secondary.copy(fontWeight = FontWeight.SemiBold), color = colors.text, maxLines = 1)
        }
    }
}

@Composable
private fun FanCard(
    icon: ImageVector,
    brush: Brush,
    tint: Color,
    startRotation: Float,
    offsetX: Float,
    offsetY: Float,
    phase: State<Float>,
    lag: Float,
    front: Boolean = false,
) {
    val shape = RoundedCornerShape(28.dp)
    Box(
        modifier = Modifier
            .graphicsLayer {
                val sway = sin((phase.value + lag) * 2f * PI.toFloat())
                translationX = (offsetX + sway * 4f).dp.toPx()
                translationY = (offsetY + sway * 6f).dp.toPx()
                rotationZ = startRotation + sway * 2.2f
            }
            .size(if (front) 168.dp else 148.dp)
            .then(if (front) Modifier.shadow(20.dp, shape, clip = false, ambientColor = Color.Black.copy(alpha = 0.22f), spotColor = Color.Black.copy(alpha = 0.22f)) else Modifier)
            .clip(shape)
            .background(brush)
            .border(1.dp, Color.White.copy(alpha = 0.18f), shape),
        contentAlignment = Alignment.Center,
    ) {
        CodaIcon(icon, tint, size = if (front) 64.dp else 46.dp)
    }
}

/** Page 3: theme and accent pickers that recolor the app on the spot. */
@Composable
private fun StyleHero() {
    val colors = CodaTheme.colors
    val context = androidx.compose.ui.platform.LocalContext.current
    val shape = RoundedCornerShape(28.dp)
    Column(
        modifier = Modifier
            .widthIn(max = 330.dp)
            .fillMaxWidth()
            .shadow(16.dp, shape, clip = false, ambientColor = Color.Black.copy(alpha = 0.10f), spotColor = Color.Black.copy(alpha = 0.10f))
            .clip(shape)
            .background(colors.surface)
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        CodaText(
            localizedText("Theme").uppercase(),
            style = CodaType.Caption.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.7.sp),
            color = colors.textSecondary,
            maxLines = 1,
        )
        Row(
            modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(colors.background.copy(alpha = 0.6f)).padding(3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CodaThemeMode.entries.forEach { option ->
                val on = option == AppSettings.themeModeState
                val pill by animateColorAsState(
                    targetValue = if (on) (if (colors.dark) colors.surfaceStrong else colors.background) else Color.Transparent,
                    animationSpec = tween(180, easing = CodaMotion.Ease),
                    label = "tourThemePill",
                )
                val label by animateColorAsState(
                    targetValue = if (on) colors.text else colors.textSecondary,
                    animationSpec = tween(180, easing = CodaMotion.Ease),
                    label = "tourThemeLabel",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(pill)
                        .semantics { selected = on }
                        .tap { AppSettings.setThemeMode(context, option) }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CodaText(
                        option.label,
                        style = CodaType.Secondary.copy(fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium),
                        color = label,
                        maxLines = 1,
                    )
                }
            }
        }
        CodaText(
            localizedText("Accent colour").uppercase(),
            style = CodaType.Caption.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.7.sp),
            color = colors.textSecondary,
            maxLines = 1,
            modifier = Modifier.padding(top = 4.dp),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CodaAccent.entries.forEach { option ->
                val on = option == AppSettings.accentColorState
                val label = localizedText(option.label)
                val shades = if (colors.dark) option.dark else option.light
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .then(if (on) Modifier.border(2.dp, colors.text, CircleShape) else Modifier)
                        .semantics {
                            contentDescription = label
                            selected = on
                        }
                        .tap { AppSettings.setAccentColor(context, option) },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(24.dp).clip(CircleShape).background(shades.accent), contentAlignment = Alignment.Center) {
                        if (on) CodaIcon(CodaIcons.Check, Color.White, size = 13.dp, strokeScale = 1.15f)
                    }
                }
            }
        }
    }
}

/** Page 4: a library tile with live bars and a check badge once music access is on. */
@Composable
private fun LibraryHero(hasPermission: Boolean) {
    val colors = CodaTheme.colors
    val accent = colors.accent
    val phase = rememberPhase(2200)
    val badgeScale by animateFloatAsState(
        targetValue = if (hasPermission) 1f else 0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 380f),
        label = "accessBadge",
    )
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .size(188.dp)
                .clip(RoundedCornerShape(46.dp))
                .background(Brush.linearGradient(if (colors.dark) listOf(colors.surfaceStrong, colors.surface) else listOf(colors.accentSoft, colors.background)))
                .border(1.dp, colors.accent.copy(alpha = 0.18f), RoundedCornerShape(46.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                modifier = Modifier.height(86.dp).padding(horizontal = 26.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                repeat(6) { i ->
                    val beat = 0.28f + 0.72f * abs(sin(phase.value * 2f * PI.toFloat() + i * 0.85f))
                    Box(
                        Modifier
                            .width(8.dp)
                            .height((86 * beat).dp)
                            .clip(RoundedCornerShape(50))
                            .background(if (i == 1 || i == 4) colors.accentDeep else accent),
                    )
                }
            }
        }
        // The check badge pops in over the corner once access is granted.
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .graphicsLayer {
                    val d = 96.dp.toPx()
                    translationX = d
                    translationY = d
                    scaleX = badgeScale
                    scaleY = badgeScale
                    alpha = badgeScale.coerceIn(0f, 1f)
                }
                .size(46.dp)
                .shadow(10.dp, CircleShape, clip = false, ambientColor = Color.Black.copy(alpha = 0.2f), spotColor = Color.Black.copy(alpha = 0.2f))
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(accent, colors.accentDeep))),
            contentAlignment = Alignment.Center,
        ) {
            CodaIcon(CodaIcons.Check, Color.White, size = 22.dp, strokeScale = 1.2f)
        }
        // Quiet ripple rings behind the tile while access is still off.
        Canvas(Modifier.size(250.dp)) {
            val p = phase.value
            repeat(2) { i ->
                val ring = (p + i / 2f) % 1f
                drawCircle(
                    color = accent.copy(alpha = 0.20f * (1f - ring)),
                    radius = size.minDimension * (0.36f + 0.16f * ring),
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
                )
            }
        }
    }
}
