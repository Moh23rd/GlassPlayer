package app.phonokeep.player.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.phonokeep.player.Brand
import app.phonokeep.player.R
import app.phonokeep.player.settings.AppSettings
import app.phonokeep.player.ui.theme.CodaAccent
import app.phonokeep.player.ui.theme.CodaTheme
import app.phonokeep.player.ui.theme.CodaThemeMode
import app.phonokeep.player.ui.theme.CodaType
import app.phonokeep.player.ui.theme.sized
import kotlinx.coroutines.launch

/** Pages of the welcome tour, in order. */
private enum class OnboardingPage(val title: String, val body: String) {
    Welcome("Welcome to ${Brand.NAME}", "A calm, offline music player for the songs on your phone."),
    Private("Your music stays yours", "No accounts, no ads and no tracking. Playlists, likes, lyrics and stats stay on this device."),
    Style("Make it yours", "Pick a theme and an accent colour. You can change them any time in Settings."),
    Library("Bring in your music", "Allow access to audio files so ${Brand.NAME} can build your library on this phone."),
}

/**
 * The first-launch welcome tour: four calm pages on a plain background, in
 * strict theme colours with one accent and no gradients. Each page shows one
 * simple flat picture above its title and body; the third page lets the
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Top bar: the app mark and name on the left, Skip on the right.
        Row(
            modifier = Modifier.fillMaxWidth().height(52.dp).padding(start = 22.dp, end = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BrandMark(size = 24.dp, glyphSize = 14.dp)
            Spacer(Modifier.width(8.dp))
            CodaText(Brand.NAME, style = CodaType.CardTitle.sized(17f), maxLines = 1, modifier = Modifier.weight(1f))
            AnimatedVisibility(
                visible = !onLast,
                enter = fadeIn(tween(CodaMotion.NORMAL)),
                exit = fadeOut(tween(CodaMotion.QUICK)),
            ) {
                CodaText(
                    "Skip",
                    modifier = Modifier.clip(CircleShape).tap(onDone).padding(horizontal = 12.dp, vertical = 10.dp),
                    style = CodaType.Button.sized(15f),
                    color = colors.accent,
                    maxLines = 1,
                )
            }
        }
        HorizontalPager(
            state = pager,
            modifier = Modifier.weight(1f).fillMaxWidth().clipToBounds(),
        ) { index ->
            OnboardingPageBody(
                page = pages[index],
                hasPermission = hasPermission,
                requestPermission = requestPermission,
            )
        }
        // Page dots and the main action.
        Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 16.dp)) {
            Row(
                modifier = Modifier.align(Alignment.CenterHorizontally),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(pages.size) { i ->
                    val on = i == pager.currentPage
                    val width by animateDpAsState(
                        targetValue = if (on) 22.dp else 6.dp,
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
                            .height(6.dp)
                            .width(width)
                            .clip(CircleShape)
                            .background(color)
                            .semantics { selected = on },
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
            // The label fades over as the tour reaches its last page, so the button
            // never swaps between "Next" and "Get started" in a single frame.
            AnimatedContent(
                targetState = onLast,
                transitionSpec = {
                    fadeIn(tween(CodaMotion.NORMAL, easing = CodaMotion.Ease)) togetherWith
                        fadeOut(tween(CodaMotion.QUICK, easing = CodaMotion.Leave))
                },
                label = "tourAction",
            ) { last ->
                PlayPill(
                    text = if (last) "Get started" else "Next",
                    onClick = next,
                    icon = null,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** The app mark in one flat accent colour: a round tile with the white double note. */
@Composable
private fun BrandMark(size: Dp, glyphSize: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.size(size).clip(CircleShape).background(CodaTheme.colors.accent),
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

/** One page: a flat picture above the title and body. Nothing moves inside the page. */
@Composable
private fun OnboardingPageBody(
    page: OnboardingPage,
    hasPermission: Boolean,
    requestPermission: () -> Unit,
) {
    val colors = CodaTheme.colors
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Short windows (a phone on its side, split screen) get smaller pictures and a
        // scrolling page, so the picture never draws over the words and the pickers and
        // every control stays reachable.
        val compact = maxHeight < 460.dp
        val content: @Composable ColumnScope.() -> Unit = {
            Box(
                modifier = (if (compact) Modifier.padding(vertical = 10.dp) else Modifier.weight(1f))
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                when (page) {
                    OnboardingPage.Welcome -> WelcomeHero(small = compact)
                    OnboardingPage.Private -> PrivateHero(small = compact)
                    OnboardingPage.Style -> StyleHero(small = compact)
                    OnboardingPage.Library -> LibraryHero(hasPermission = hasPermission, small = compact)
                }
            }
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            CodaText(
                page.title,
                style = CodaType.PageTitle.copy(fontSize = 28.sp, lineHeight = 34.sp),
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(10.dp))
            CodaText(
                page.body,
                style = CodaType.Body.copy(fontSize = 15.sp, lineHeight = 22.sp),
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 320.dp),
            )
            if (page == OnboardingPage.Library) {
                Spacer(Modifier.height(18.dp))
                // One fixed slot holds the button and the chip, so the hero and the copy
                // above never shift while they cross-fade as music access turns on.
                Box(Modifier.height(46.dp), contentAlignment = Alignment.Center) {
                    Crossfade(
                        targetState = hasPermission,
                        animationSpec = tween(CodaMotion.NORMAL, easing = CodaMotion.Ease),
                        label = "tourAccess",
                    ) { granted ->
                        if (granted) {
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(colors.accentSoft)
                                    .padding(horizontal = 14.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                CodaIcon(CodaIcons.Check, colors.accent, size = 16.dp, strokeScale = 1.1f)
                                CodaText("Music access is on", style = CodaType.Secondary.copy(fontWeight = FontWeight.SemiBold), color = colors.accent, maxLines = 1)
                            }
                        } else {
                            PillButton(
                                text = "Allow access",
                                onClick = requestPermission,
                                icon = CodaIcons.Check,
                                background = colors.accentSoft,
                                foreground = colors.accent,
                                height = 44.dp,
                                modifier = Modifier.padding(horizontal = 10.dp),
                            )
                        }
                    }
                }
            }
            }
        }
        if (compact) {
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 8.dp),
                content = content,
            )
        } else {
            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 8.dp),
                content = content,
            )
        }
    }
}

/** Page 1: the app tile resting on a plain surface tile. Two flat tones, one note. */
@Composable
private fun WelcomeHero(small: Boolean = false) {
    val colors = CodaTheme.colors
    val outer = RoundedCornerShape(if (small) 22.dp else 44.dp)
    val inner = RoundedCornerShape(if (small) 15.dp else 30.dp)
    Box(
        modifier = Modifier.size(if (small) 96.dp else 188.dp).clip(outer).background(colors.surface),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier.size(if (small) 56.dp else 112.dp).clip(inner).background(colors.accent),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_notification),
                contentDescription = null,
                colorFilter = ColorFilter.tint(Color.White),
                modifier = Modifier.size(if (small) 34.dp else 66.dp),
            )
        }
    }
}

/** Page 2: the three promises of the app, written as a plain list like the Settings pages. */
@Composable
private fun PrivateHero(small: Boolean = false) {
    val colors = CodaTheme.colors
    val rows = listOf(
        Triple(CodaIcons.User, "No account", "Nothing to sign up for"),
        Triple(CodaIcons.Close, "No ads", "Nothing to skip or dismiss"),
        Triple(CodaIcons.DownloadSimple, "Works offline", "Your files stay on this phone"),
    )
    val iconBox = if (small) 28.dp else 36.dp
    Column(
        modifier = Modifier
            .widthIn(max = 330.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(colors.surface)
            .padding(vertical = 4.dp),
    ) {
        rows.forEachIndexed { index, (icon, title, note) ->
            if (index > 0) {
                Box(Modifier.fillMaxWidth().padding(start = if (small) 54.dp else 62.dp).height(1.dp).background(colors.separator))
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = if (small) 6.dp else 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier.size(iconBox).clip(RoundedCornerShape(if (small) 8.dp else 10.dp)).background(colors.background),
                    contentAlignment = Alignment.Center,
                ) {
                    CodaIcon(icon, colors.accent, size = if (small) 16.dp else 19.dp)
                }
                Column(Modifier.weight(1f)) {
                    CodaText(title, style = CodaType.TrackTitle.copy(fontWeight = FontWeight.SemiBold), color = colors.text, maxLines = 1)
                    CodaText(note, style = CodaType.Secondary, color = colors.textSecondary, maxLines = 1)
                }
                CodaIcon(CodaIcons.Check, colors.accent, size = 17.dp, strokeScale = 1.1f)
            }
        }
    }
}

/** Page 3: theme and accent pickers that recolor the app on the spot. */
@Composable
private fun StyleHero(small: Boolean = false) {
    val colors = CodaTheme.colors
    val context = androidx.compose.ui.platform.LocalContext.current
    val track = if (colors.dark) colors.background else colors.surfaceStrong
    val card = RoundedCornerShape(24.dp)
    Column(
        modifier = Modifier
            .widthIn(max = 330.dp)
            .fillMaxWidth()
            .clip(card)
            .background(colors.surface)
            .padding(horizontal = 16.dp, vertical = if (small) 10.dp else 16.dp),
        verticalArrangement = Arrangement.spacedBy(if (small) 6.dp else 10.dp),
    ) {
        CodaText(
            localizedText("Theme"),
            style = CodaType.Secondary.copy(fontWeight = FontWeight.SemiBold),
            color = colors.textSecondary,
            maxLines = 1,
        )
        Row(
            modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(track).padding(3.dp),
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
            localizedText("Accent colour"),
            style = CodaType.Secondary.copy(fontWeight = FontWeight.SemiBold),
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

/** Page 4: a flat equaliser tile that fills with the accent colour once music access is on. */
@Composable
private fun LibraryHero(hasPermission: Boolean, small: Boolean = false) {
    val colors = CodaTheme.colors
    val tile by animateColorAsState(
        targetValue = if (hasPermission) colors.accent else colors.surface,
        animationSpec = tween(260, easing = CodaMotion.Ease),
        label = "libraryTile",
    )
    val levels = listOf(0.44f, 0.82f, 0.60f, 1f, 0.52f, 0.72f)
    val tileShape = RoundedCornerShape(if (small) 22.dp else 44.dp)
    val barArea = if (small) 48 else 96
    Box(
        modifier = Modifier.size(if (small) 96.dp else 188.dp).clip(tileShape).background(tile),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier.height(barArea.dp),
            horizontalArrangement = Arrangement.spacedBy(if (small) 5.dp else 9.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            levels.forEachIndexed { i, level ->
                val accentBar = i == 1 || i == 4
                val barColor = when {
                    hasPermission && accentBar -> Color.White
                    hasPermission -> Color.White.copy(alpha = 0.64f)
                    accentBar -> colors.accent
                    else -> colors.textTertiary
                }
                Box(
                    Modifier
                        .width(if (small) 6.dp else 11.dp)
                        .height((barArea * level).dp)
                        .clip(CircleShape)
                        .background(barColor),
                )
            }
        }
    }
}
