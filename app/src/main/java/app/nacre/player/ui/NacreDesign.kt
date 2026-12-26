package app.nacre.player.ui

import android.app.Activity
import android.content.Context
import android.view.View
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import app.nacre.player.ui.icons.GenIcons as Icons
import dev.supergooey.materialglass.components.GlassButtonSize
import dev.supergooey.materialglass.components.GlassIconButton
import dev.supergooey.materialglass.glass.GlassAppearance
import dev.supergooey.materialglass.glass.GlassScope
import dev.supergooey.materialglass.ui.theme.ThemeSettings

/**
 * Nacre's design tokens. One scale for spacing, shape, icon size and motion
 * across every screen, so screens read as one product instead of a stack of
 * separate layouts.
 */
object NacreSpace {
    val xxs: Dp = 4.dp
    val xs: Dp = 8.dp
    val sm: Dp = 12.dp
    val md: Dp = 16.dp
    val lg: Dp = 20.dp
    val xl: Dp = 24.dp
    val xxl: Dp = 32.dp

    /** Vertical rhythm between major sections on a screen. */
    val section: Dp = 28.dp

    /** The common left and right page margin. */
    val gutter: Dp = 20.dp
}

/** Soft-square radii. Pills are reserved for chips and glass controls. */
object NacreRadius {
    val xs: Dp = 8.dp
    val sm: Dp = 12.dp
    val md: Dp = 16.dp
    val lg: Dp = 20.dp
    val xl: Dp = 26.dp
    val sheet: Dp = 28.dp
    val pill: Dp = 50.dp
}

/** Generative icons use the 32 px grid. UI icons are placed on these four steps only. */
object NacreIconSize {
    val small: Dp = 16.dp
    val medium: Dp = 20.dp
    val large: Dp = 24.dp
    val hero: Dp = 32.dp
}

/**
 * The one Material Glass language of the app. Every glass surface (top bar,
 * transport, dock, sheets, menu, mini player, navigation pills and icon
 * buttons) uses the same lens, the same tint strength and the same blur, so
 * blur, tint and the lit rim (the glass border) read the same everywhere.
 */
object NacreGlass {
    /**
     * Rim width, lift, light bend, colour split and backdrop blur shared by
     * every glass surface. The rim comes from the bevel, so one lens gives a
     * 48 dp button and a full bottom sheet the same edge width and the same
     * rim brightness. 12 dp of blur on top of the refraction frosts what
     * scrolls behind the glass.
     */
    val Lens: GlassAppearance = GlassAppearance(
        bevelWidth = 12.dp,
        extrusion = 4.dp,
        strength = 72f,
        aberration = 10f,
        blurRadius = 12.dp,
    )

    /** How much of its tint colour tinted glass carries: play pill, sheets and menu. */
    const val TintAlpha = 0.80f

    /**
     * Clear chrome glass on the always-dark Now Playing and Lyrics stage (top
     * bar buttons, transport side buttons, dock): a faint white lift over the
     * blurred artwork. On theme pages the same clear glass carries the page
     * surface colour (see `rememberShellNavColours`) at [TintAlpha].
     */
    val StageTint: Color = Color.White.copy(alpha = 0.14f)
}

/** Reads the phone's "Remove animations" setting and keeps it live. */
object NacreMotion {
    var reduced: Boolean by mutableStateOf(false)
        private set

    fun refresh(context: Context) {
        reduced = runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) == 0f
        }.getOrDefault(false)
    }
}

@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    DisposableEffect(context) {
        NacreMotion.refresh(context)
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                NacreMotion.refresh(context)
            }
        }
        context.contentResolver.registerContentObserver(
            Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),
            false,
            observer,
        )
        onDispose { context.contentResolver.unregisterContentObserver(observer) }
    }
    return NacreMotion.reduced
}

/**
 * Sets the status and navigation bar icon colour of the activity window.
 * MainActivity calls this once, at the root of the window, so it is the only
 * writer for that window; dialog windows set their own icons through
 * [NacreAlertDialog].
 */
@Composable
fun SystemBarAppearance(lightIcons: Boolean) {
    val view = LocalView.current
    val window = (view.context as? Activity)?.window ?: return
    val controller = remember(window, view) { WindowCompat.getInsetsController(window, view) }
    SideEffect {
        controller.isAppearanceLightStatusBars = !lightIcons
        controller.isAppearanceLightNavigationBars = !lightIcons
    }
}

/**
 * Which bar polarity the visible top layer needs. AppShell sets this while a
 * single-pane dark stage (Now Playing, Lyrics) covers the shell; MainActivity
 * reads it as the one writer of the window's system-bar icon colour.
 */
object SystemBarsState {
    var darkStage by mutableStateOf(false)
}

/**
 * Window flags for every Nacre modal sheet. The scrim behind a sheet is always
 * dark, so status-bar icons stay light; the sheet covers the navigation bar,
 * so its icons follow the sheet colour.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun nacreSheetProperties(): ModalBottomSheetProperties {
    val dark = ThemeSettings.dark
    return remember(dark) {
        ModalBottomSheetProperties(
            isAppearanceLightStatusBars = false,
            isAppearanceLightNavigationBars = !dark,
        )
    }
}

/**
 * Nacre's alert dialog. It takes the same arguments as Material's AlertDialog
 * and draws the same card, but the window fills the screen so the strip behind
 * the gesture pill can keep the theme surface colour. The pill and clock then
 * follow the light or dark theme like the rest of the app, instead of the
 * system forcing light icons on the dimmed area under a small dialog window.
 *
 * Taps outside the card call [onDismissRequest]. The card sits in the safe
 * area, so it stays clear of the system bars and the keyboard.
 */
@Composable
fun NacreAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    containerColor: Color = AlertDialogDefaults.containerColor,
) {
    val density = LocalDensity.current
    val surface = MaterialTheme.colorScheme.surface
    val navBarHeight = WindowInsets.navigationBars.getBottom(density)
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        NacreDialogBars()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(onDismissRequest) {
                    detectTapGestures { onDismissRequest() }
                },
        ) {
            if (navBarHeight > 0) {
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(with(density) { navBarHeight.toDp() })
                        .background(surface),
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = NacreSpace.gutter),
                contentAlignment = Alignment.Center,
            ) {
                NacreAlertDialogCard(
                    confirmButton = confirmButton,
                    dismissButton = dismissButton,
                    title = title,
                    text = text,
                    containerColor = containerColor,
                    modifier = modifier,
                )
            }
        }
    }
}

/** The Material alert dialog card: title, text and the button row. */
@Composable
private fun NacreAlertDialogCard(
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)?,
    title: (@Composable () -> Unit)?,
    text: (@Composable () -> Unit)?,
    containerColor: Color,
    modifier: Modifier,
) {
    Box(
        modifier = Modifier
            .widthIn(min = 280.dp, max = 560.dp)
            .pointerInput(Unit) { detectTapGestures { } },
        propagateMinConstraints = true,
    ) {
        Surface(
            modifier = modifier,
            shape = AlertDialogDefaults.shape,
            color = containerColor,
            tonalElevation = AlertDialogDefaults.TonalElevation,
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
                if (title != null) {
                    CompositionLocalProvider(
                        LocalContentColor provides AlertDialogDefaults.titleContentColor,
                        LocalTextStyle provides MaterialTheme.typography.headlineSmall,
                    ) {
                        Box(Modifier.padding(bottom = 16.dp).align(Alignment.Start)) { title() }
                    }
                }
                if (text != null) {
                    CompositionLocalProvider(
                        LocalContentColor provides AlertDialogDefaults.textContentColor,
                        LocalTextStyle provides MaterialTheme.typography.bodyMedium,
                    ) {
                        Box(
                            Modifier
                                .weight(1f, fill = false)
                                .padding(bottom = 24.dp)
                                .align(Alignment.Start),
                        ) { text() }
                    }
                }
                Box(Modifier.align(Alignment.End)) {
                    CompositionLocalProvider(
                        LocalContentColor provides MaterialTheme.colorScheme.primary,
                        LocalTextStyle provides MaterialTheme.typography.labelLarge,
                    ) {
                        NacreDialogButtons(confirmButton, dismissButton)
                    }
                }
            }
        }
    }
}

/** Places the buttons like Material: confirm first, wrapped in reading order. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NacreDialogButtons(
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)?,
) {
    val direction = LocalLayoutDirection.current
    CompositionLocalProvider(LocalLayoutDirection provides direction.flip()) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                confirmButton()
                dismissButton?.invoke()
            }
        }
    }
}

private fun LayoutDirection.flip(): LayoutDirection =
    when (this) {
        LayoutDirection.Ltr -> LayoutDirection.Rtl
        LayoutDirection.Rtl -> LayoutDirection.Ltr
    }

/**
 * Sets the bar icon colours of the dialog window that hosts this composable.
 * A dialog has its own window, so the activity's bar colours do not reach it.
 * The dim behind the status bar is dark, so its icons stay light; the
 * navigation-bar icons follow the light or dark theme.
 */
@Composable
private fun NacreDialogBars() {
    val view = LocalView.current
    var parent = view.parent
    while (parent != null && parent !is DialogWindowProvider) parent = (parent as? View)?.parent
    val window = (parent as? DialogWindowProvider)?.window ?: return
    val controller = remember(window, view) { WindowCompat.getInsetsController(window, view) }
    val dark = ThemeSettings.dark
    SideEffect {
        controller.isAppearanceLightStatusBars = false
        controller.isAppearanceLightNavigationBars = !dark
    }
}

/**
 * Nacre's backdrop: the plain theme surface with two very soft pools of tonal
 * colour in opposite corners. There is no dot lattice, no pattern and no
 * raster, so every page shares one calm ground. It spans the whole viewport
 * behind the system bars.
 */
@Composable
fun NacreBackdrop(modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.surface.luminance() < 0.5f
    Canvas(modifier = modifier.fillMaxSize().background(scheme.surface)) {
        drawCircle(
            color = scheme.primary.copy(alpha = if (dark) 0.10f else 0.06f),
            radius = size.width * 0.78f,
            center = Offset(size.width * 1.06f, -size.height * 0.03f),
        )
        drawCircle(
            color = scheme.tertiary.copy(alpha = if (dark) 0.08f else 0.05f),
            radius = size.width * 0.68f,
            center = Offset(-size.width * 0.12f, size.height * 0.80f),
        )
    }
}

/**
 * A plain theme page. It is the same ground as [NacreBackdrop], so Settings,
 * info panels and the setup wizard do not look different from the tabs.
 */
@Composable
fun PlainPageBackdrop(modifier: Modifier = Modifier) {
    NacreBackdrop(modifier)
}

private fun Color.luminance(): Float = 0.2126f * red + 0.7152f * green + 0.0722f * blue

/** One Nacre choice chip: a soft square with a flat tonal fill. */
@Composable
fun NacreChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(NacreRadius.sm)
    val container = if (selected) scheme.primary else scheme.surfaceContainerLow.copy(alpha = 0.72f)
    val content = if (selected) scheme.onPrimary else scheme.onSurfaceVariant
    Row(
        modifier = modifier
            .clip(shape)
            .background(container)
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (icon != null) {
            androidx.compose.material3.Icon(
                imageVector = icon,
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(NacreIconSize.small),
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
            color = content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * A section heading with an optional small eyebrow, a title and a trailing
 * action. Section heads use weight and space for hierarchy, not bigger cards.
 */
@Composable
fun NacreSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    eyebrow: String? = null,
    action: (@Composable RowScope.() -> Unit)? = null,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (eyebrow != null) {
            Text(
                text = eyebrow.uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.4.sp),
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (action != null) action()
        }
    }
}

/** A quiet loading state: three breathing dots and a short line of text. */
@Composable
fun NacreLoading(message: String, modifier: Modifier = Modifier, tint: Color = MaterialTheme.colorScheme.onSurface) {
    val reduced = rememberReducedMotion()
    val transition = rememberInfiniteTransition(label = "nacreLoading")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(NacreTween.ambient(NacreTime.Ambient), RepeatMode.Restart),
        label = "nacreLoadingPhase",
    )
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
            repeat(3) { index ->
                val local = if (reduced) 0.45f else {
                    val shifted = (phase + index / 3f) % 1f
                    (1f - kotlin.math.abs(shifted * 2f - 1f)).coerceIn(0.25f, 1f)
                }
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .graphicsLayer { alpha = local }
                        .background(tint, CircleShape),
                )
            }
        }
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = tint.copy(alpha = 0.72f),
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 280.dp),
        )
    }
}

/** The shared empty-state mark: an icon on a quiet tonal pearl, with one offset dot. */
@Composable
fun NacreEmptyMark(icon: ImageVector, modifier: Modifier = Modifier, tint: Color = MaterialTheme.colorScheme.primary) {
    Box(modifier = modifier.size(96.dp), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .size(78.dp)
                .background(tint.copy(alpha = 0.12f), CircleShape),
        )
        Box(
            modifier = Modifier
                .size(56.dp)
                .background(MaterialTheme.colorScheme.surfaceContainerLow, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.material3.Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(NacreIconSize.hero),
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 12.dp, end = 12.dp)
                .size(8.dp)
                .background(MaterialTheme.colorScheme.tertiary, CircleShape),
        )
    }
}

/** Four animated bars that mark the row or card that is playing. Static with reduced motion. */
@Composable
fun NowPlayingBars(modifier: Modifier = Modifier, tint: Color = MaterialTheme.colorScheme.primary, barWidth: Dp = 2.5.dp, height: Dp = 16.dp) {
    val reduced = rememberReducedMotion()
    val transition = rememberInfiniteTransition(label = "nacreBars")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 2f * kotlin.math.PI.toFloat(),
        animationSpec = infiniteRepeatable(NacreTween.ambient(1300), RepeatMode.Restart),
        label = "nacreBarsPhase",
    )
    val levels = floatArrayOf(0.48f, 0.88f, 0.64f, 1.0f)
    Canvas(modifier = modifier.size(width = barWidth * 4 + 9.dp, height = height)) {
        val gap = (size.width - barWidth.toPx() * 4) / 3f
        for (index in 0 until 4) {
            val wave = if (reduced) levels[index] else {
                (0.42f + 0.58f * (0.5f + 0.5f * kotlin.math.sin(phase + index * 1.35f))).coerceIn(0.25f, 1f)
            }
            val h = size.height * wave
            val x = index * (barWidth.toPx() + gap)
            drawRoundRect(
                color = tint,
                topLeft = Offset(x, (size.height - h) / 2f),
                size = androidx.compose.ui.geometry.Size(barWidth.toPx(), h),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(barWidth.toPx() / 2f, barWidth.toPx() / 2f),
            )
        }
    }
}

/** A small editorial wordmark, used at the top of the main tabs. */
@Composable
fun NacreWordmark(modifier: Modifier = Modifier, tint: Color = MaterialTheme.colorScheme.primary) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            modifier = Modifier
                .size(18.dp)
                .background(tint, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.material3.Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.surface,
                modifier = Modifier.size(10.dp),
            )
        }
        Text(
            text = "NACRE",
            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 2.4.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

/**
 * The one MaterialGlass top bar used by Now Playing, Lyrics, Settings and the
 * info panels: a glass back button on the leading edge, a one-line title that
 * ellipsizes, and optional trailing glass buttons. Callers align it and apply
 * the status-bar inset; the bar itself never moves the background, so artwork
 * and backdrop run behind the system bar.
 */
@Composable
fun GlassScope.NacreTopBar(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    backDescription: String = "Back",
    titleColor: Color = Color.Unspecified,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val chrome = rememberShellNavColours()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // The same clear chrome glass as the shell's buttons and the other
        // top bars: one tint, one blur and one rim across the app.
        GlassIconButton(
            onClick = onBack,
            size = GlassButtonSize.Medium,
            containerColor = chrome.tint,
            contentColor = chrome.content,
            tintAlpha = 1f,
            appearance = NacreGlass.Lens,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = backDescription,
                modifier = Modifier.size(NacreIconSize.medium),
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = titleColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(start = 4.dp),
        )
        if (trailing != null) trailing()
    }
}
