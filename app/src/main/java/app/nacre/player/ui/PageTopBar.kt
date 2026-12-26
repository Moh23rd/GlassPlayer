package app.nacre.player.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.nacre.player.ui.icons.GenIcons as Icons
import dev.supergooey.materialglass.components.GlassButtonSize
import dev.supergooey.materialglass.components.GlassIconButton
import dev.supergooey.materialglass.components.GlassIconButtonWidth
import dev.supergooey.materialglass.glass.GlassScope
import dev.supergooey.materialglass.glass.backdropFade

/** Sizes of the floating page top bar shared by Home and Library. */
object ShellTopDefaults {
    /** Height of the title row below the status bar. */
    val ContentHeight: Dp = 64.dp

    /** How far the blur and tint reach below the title row. */
    val FadeTail: Dp = 12.dp

    /** Blur radius at the very top of the screen. */
    val BlurRadius: Dp = 36.dp
}

/**
 * The space tab pages keep clear at the top for [PageTopBar]: the status bar
 * plus its title row. AppShell provides it around the tab content; screens
 * outside the shell get 0 dp.
 */
internal val LocalShellTopInset = compositionLocalOf { 0.dp }

/**
 * The top bar of Home and Library (and their section pages). The page scrolls
 * edge to edge behind it: a progressive blur that fades to clear below the
 * title row, with a surface tint that fades out with it, keeps the status bar
 * and the title readable while content passes underneath. Glass stays on the
 * floating controls: the back button (section pages) and the profile avatar.
 *
 * Callers place it over their scrolling content, aligned to the top:
 * `PageTopBar(..., modifier = Modifier.align(Alignment.TopCenter))`.
 */
@Composable
fun GlassScope.PageTopBar(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    backDescription: String = "Back",
    onOpenSettings: (() -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val statusTop = with(density) { WindowInsets.statusBars.getTop(this).toDp() }
    val stripHeight = statusTop + ShellTopDefaults.ContentHeight + ShellTopDefaults.FadeTail
    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(
                backdropFade(
                    blurRadius = ShellTopDefaults.BlurRadius,
                    tint = scheme.surface.copy(alpha = 0.88f),
                ),
            ),
    ) {
        // Sizes the frosted band: strong blur and tint at the top, clear at the
        // bottom. The title row below is drawn on top of the band, crisp.
        Spacer(
            modifier = Modifier
                .fillMaxWidth()
                .height(stripHeight),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .height(ShellTopDefaults.ContentHeight)
                .padding(start = if (onBack != null) 12.dp else NacreSpace.gutter, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) {
                // The shell's clear chrome glass, so this top bar matches the
                // navigation bar, the mini player and the other top bars.
                val chrome = rememberShellNavColours()
                GlassIconButton(
                    onClick = onBack,
                    size = GlassButtonSize.Medium,
                    width = GlassIconButtonWidth.Default,
                    containerColor = chrome.tint,
                    contentColor = chrome.content,
                    tintAlpha = 1f,
                    appearance = NacreGlass.Lens,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = backDescription,
                        modifier = Modifier.size(NacreIconSize.large),
                    )
                }
                Spacer(Modifier.width(10.dp))
            }
            Text(
                text = title,
                style = if (onBack != null) {
                    MaterialTheme.typography.headlineMedium
                } else {
                    MaterialTheme.typography.displaySmall
                },
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
            )
            if (trailing != null) {
                trailing()
                Spacer(Modifier.width(8.dp))
            }
            if (onOpenSettings != null) {
                ProfileAvatarButton(onClick = onOpenSettings)
            }
        }
    }
}
