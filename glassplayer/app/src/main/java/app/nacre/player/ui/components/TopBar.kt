package app.nacre.player.ui.components

import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.nacre.player.R
import app.nacre.player.ui.design.NacreMotion
import app.nacre.player.ui.design.NacreSpace
import app.nacre.player.ui.design.NacreTheme
import app.nacre.player.ui.icons.GenIcons
import dev.supergooey.materialglass.components.GlassButtonSize
import dev.supergooey.materialglass.glass.GlassScope

/**
 * The shared top bar (spec section 5). It has two states:
 *
 * - **Collapsed:** a full-width regular glass bar, 56 dp tall, with a back or
 *   leading glass button, a centred inline title (17 sp semibold) and optional
 *   trailing glass actions. Content scrolls behind it; add an
 *   [AmScrollEdgeFade] beneath it for a soft edge.
 * - **Expanded:** no bar background and no inline title; only the leading and
 *   trailing glass buttons float above the large title of the page.
 *
 * Call it inside the screen's [GlassScope] (an [AmGlassScope] root). The
 * caller places it and applies the status-bar inset.
 */
@Composable
fun GlassScope.AmTopBar(
    title: String,
    modifier: Modifier = Modifier,
    collapsed: Boolean = true,
    onBack: (() -> Unit)? = null,
    @StringRes backDescriptionRes: Int = R.string.common_back,
    navigationIcon: ImageVector? = null,
    @StringRes navigationDescriptionRes: Int? = null,
    onNavigationClick: (() -> Unit)? = null,
    stage: Boolean = false,
    actions: (@Composable RowScope.() -> Unit)? = null,
) {
    val colors = NacreTheme.colors
    val reduced = NacreTheme.reducedMotion
    val titleAlpha by animateFloatAsState(
        targetValue = if (collapsed) 1f else 0f,
        animationSpec = NacreMotion.quick(reduced),
        label = "amTopBarTitle",
    )
    val kind = if (stage) AmGlassKind.Stage else AmGlassKind.Regular
    val tint = rememberGlassTint(kind)
    val appearance = amGlassAppearance()
    val leadingIcon = navigationIcon ?: if (onBack != null) GenIcons.AutoMirrored.Rounded.ArrowBack else null
    val leadingClick = onNavigationClick ?: onBack
    val leadingDescription = stringResource(navigationDescriptionRes ?: backDescriptionRes)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(NacreSpace.topBarHeight),
    ) {
        // The title and the controls sit inside the glass node so they draw on
        // top of the glass; siblings would draw under the scope's glass overlay.
        Box(
            modifier = Modifier
                .matchParentSize()
                .then(
                    if (collapsed) {
                        Modifier.glass(cornerRadius = 0.dp, tint = tint, appearance = appearance)
                    } else {
                        Modifier
                    },
                ),
        ) {
            Text(
                text = title,
                style = NacreTheme.type.headline,
                color = if (stage) colors.onStage else colors.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .padding(horizontal = 72.dp)
                    .graphicsLayer { alpha = titleAlpha },
            )
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = NacreSpace.m),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (leadingIcon != null && leadingClick != null) {
                    AmGlassIconButton(
                        icon = leadingIcon,
                        contentDescription = leadingDescription,
                        onClick = leadingClick,
                        buttonSize = GlassButtonSize.Small,
                        kind = kind,
                    )
                }
                Spacer(Modifier.weight(1f))
                if (actions != null) {
                    Spacer(Modifier.width(NacreSpace.s))
                    actions()
                }
            }
        }
    }
}

/**
 * The large title block at the top of a root page or list: optional eyebrow
 * (13 sp semibold secondary), title (34 sp bold) and optional subtitle
 * (15 sp secondary), with optional trailing content at the title's trailing
 * edge. Apply the status-bar inset and [NacreSpace.screenH] margin outside.
 */
@Composable
fun AmLargeTitleHeader(
    title: String,
    modifier: Modifier = Modifier,
    eyebrow: String? = null,
    subtitle: String? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val colors = NacreTheme.colors
    val type = NacreTheme.type
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = NacreSpace.l, bottom = NacreSpace.s),
    ) {
        if (eyebrow != null) {
            Text(
                text = eyebrow,
                style = type.footnoteEmphasized,
                color = colors.label2,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(NacreSpace.xs))
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(NacreSpace.s),
        ) {
            Text(
                text = title,
                style = type.largeTitleEmphasized,
                color = colors.label,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (trailing != null) trailing()
        }
        if (subtitle != null) {
            Spacer(Modifier.height(NacreSpace.xs))
            Text(
                text = subtitle,
                style = type.subhead,
                color = colors.label2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * A soft fade behind a top bar or above a bottom bar so scrolling text does
 * not collide with controls (spec 3.4, rule 3). With [top] true it fades from
 * [color] at the top to clear at the bottom; with [top] false the other way.
 */
@Composable
fun AmScrollEdgeFade(
    modifier: Modifier = Modifier,
    color: Color = NacreTheme.colors.bg,
    height: androidx.compose.ui.unit.Dp = NacreSpace.xl,
    top: Boolean = true,
) {
    val faded = color.copy(alpha = 0.85f)
    val clear = color.copy(alpha = 0f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .background(
                Brush.verticalGradient(if (top) listOf(faded, clear) else listOf(clear, faded)),
            ),
    )
}
