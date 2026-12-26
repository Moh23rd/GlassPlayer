package app.nacre.player.ui.components

import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import app.nacre.player.ui.design.NacreGlass
import app.nacre.player.ui.design.NacreTheme
import dev.supergooey.materialglass.components.GlassButtonSize
import dev.supergooey.materialglass.components.GlassIconButton
import dev.supergooey.materialglass.glass.GlassAppearance
import dev.supergooey.materialglass.glass.GlassScope

/** Which glass family a control uses (spec 3.4). Never mix the two on one screen. */
enum class AmGlassKind {
    /** Blurred regular glass for bars, menus, sheets and top-bar buttons. */
    Regular,

    /** Clear glass for controls over artwork on Now Playing and Lyrics. */
    Stage,
}

/**
 * The lens in use: the shared [NacreGlass.Lens], or the flat fallback when the
 * phone is in battery saver.
 */
@Composable
fun amGlassAppearance(): GlassAppearance =
    if (NacreTheme.glassFallback) NacreGlass.FallbackLens else NacreGlass.Lens

/**
 * The tint for glass of [kind]: surface at 0.80 (or near-opaque in fallback)
 * for regular glass; white 14% for stage glass.
 */
@Composable
fun rememberGlassTint(kind: AmGlassKind = AmGlassKind.Regular): Color {
    val colors = NacreTheme.colors
    val fallback = NacreTheme.glassFallback
    return when (kind) {
        AmGlassKind.Regular ->
            if (fallback) colors.surface.copy(alpha = NacreGlass.FallbackTintAlpha) else colors.glassTint

        AmGlassKind.Stage ->
            if (fallback) NacreGlass.StageTintFallback else colors.stageTint
    }
}

/**
 * The one host for rebuilt screens: every glass element declared inside draws
 * with the shared lens. The scope's content is the backdrop the glass blurs
 * and tints, so keep it at the screen root (sheets and menus that belong to
 * the screen sit inside the same scope, on top of the content).
 */
@Composable
fun AmGlassScope(
    modifier: Modifier = Modifier,
    content: @Composable GlassScope.() -> Unit,
) {
    GlassScope(modifier = modifier, appearance = amGlassAppearance(), content = content)
}

/**
 * A round glass icon button in the screen's own glass scope (top bars, the
 * Now Playing dock, floating actions). [GlassButtonSize.Small] is 40 dp and
 * [GlassButtonSize.Medium] 56 dp. With [kind] = [AmGlassKind.Stage] it is
 * clear stage glass with white ink.
 */
@Composable
fun GlassScope.AmGlassIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    buttonSize: GlassButtonSize = GlassButtonSize.Small,
    kind: AmGlassKind = AmGlassKind.Regular,
    enabled: Boolean = true,
    contentColor: Color? = null,
) {
    val colors = NacreTheme.colors
    val ink = contentColor ?: if (kind == AmGlassKind.Stage) colors.onStage else colors.label
    GlassIconButton(
        onClick = { if (enabled) onClick() },
        modifier = modifier,
        size = buttonSize,
        containerColor = rememberGlassTint(kind),
        contentColor = if (enabled) ink else ink.copy(alpha = 0.35f),
        tintAlpha = 1f,
        appearance = amGlassAppearance(),
    ) {
        Icon(imageVector = icon, contentDescription = contentDescription)
    }
}
