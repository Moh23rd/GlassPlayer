package app.nacre.player.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.nacre.player.ui.design.NacreHaptics
import app.nacre.player.ui.design.NacreMotion
import app.nacre.player.ui.design.NacreSpace
import app.nacre.player.ui.design.NacreTheme
import app.nacre.player.ui.design.capsuleShape
import app.nacre.player.ux.UxSettingsStore
import kotlinx.coroutines.delay

/**
 * Runs the spec's haptics (spec 3.5) when the Haptics setting is on:
 * Press → light confirmation, Selection → clock tick, Menu → context click,
 * DragStart / DragDrop → gesture start / end. The legacy
 * `rememberAppHaptics()` stays for old screens until they are replaced.
 */
@Composable
fun rememberAmHaptics(): (NacreHaptics.Kind) -> Unit {
    val view = LocalView.current
    val enabled = UxSettingsStore.settings.haptics
    return remember(view, enabled) {
        { kind ->
            if (enabled) {
                val constant = when (kind) {
                    NacreHaptics.Kind.Press -> HapticFeedbackConstants.CONFIRM
                    NacreHaptics.Kind.Selection -> HapticFeedbackConstants.CLOCK_TICK
                    NacreHaptics.Kind.Menu -> HapticFeedbackConstants.CONTEXT_CLICK
                    NacreHaptics.Kind.DragStart -> HapticFeedbackConstants.GESTURE_START
                    NacreHaptics.Kind.DragDrop -> HapticFeedbackConstants.GESTURE_END
                }
                view.performHapticFeedback(constant)
            }
        }
    }
}

/**
 * The empty state (spec section 5): a centred 56 dp glyph in the tertiary
 * label colour, a 17 sp semibold title, an optional 15 sp secondary message
 * (at most 320 dp wide) and an optional filled action button. Give it a
 * height (for example `Modifier.fillMaxSize()`) or place it inside a centred
 * container when the page is otherwise empty.
 */
@Composable
fun AmEmptyState(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    message: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val colors = NacreTheme.colors
    val type = NacreTheme.type
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = NacreSpace.xl, vertical = NacreSpace.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.label3,
            modifier = Modifier.size(56.dp),
        )
        Spacer(Modifier.height(NacreSpace.m))
        Text(
            text = title,
            style = type.headline,
            color = colors.label,
            textAlign = TextAlign.Center,
        )
        if (message != null) {
            Spacer(Modifier.height(NacreSpace.xs))
            Text(
                text = message,
                style = type.subhead,
                color = colors.label2,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 320.dp),
            )
        }
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(NacreSpace.xl))
            AmButton(text = actionLabel, onClick = onAction)
        }
    }
}

/** One snackbar message. [id] separates two messages with the same text so the timer restarts. */
@Immutable
data class AmSnackbarMessage(
    val text: String,
    val actionLabel: String? = null,
    val onAction: (() -> Unit)? = null,
    val id: Long = System.nanoTime(),
)

/**
 * The snackbar capsule (spec section 5): a surface capsule at 94% with 15 sp
 * ink, an optional accent action and at most 520 dp width. Pass [onStage] on
 * Now Playing or Lyrics for light ink on a dark capsule. The caller places
 * it above the mini player or dock.
 */
@Composable
fun AmSnackbar(
    message: AmSnackbarMessage,
    modifier: Modifier = Modifier,
    onStage: Boolean = false,
    onAction: (() -> Unit)? = null,
) {
    val colors = NacreTheme.colors
    val type = NacreTheme.type
    val shape = capsuleShape()
    val container = if (onStage) Color(0xFF2A2A2C).copy(alpha = 0.92f) else colors.surface.copy(alpha = 0.94f)
    val content = if (onStage) colors.onStage else colors.label
    val actionTint = if (onStage) Color.White else colors.accentText
    Row(
        modifier = modifier
            .padding(horizontal = NacreSpace.l)
            .widthIn(max = 520.dp)
            .shadow(8.dp, shape, clip = false)
            .clip(shape)
            .background(container)
            .padding(horizontal = NacreSpace.l, vertical = NacreSpace.m)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(NacreSpace.m),
    ) {
        Text(
            text = message.text,
            style = type.subhead,
            color = content,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        val actionLabel = message.actionLabel
        if (actionLabel != null && onAction != null) {
            Text(
                text = actionLabel,
                style = type.subheadEmphasized,
                color = actionTint,
                maxLines = 1,
                modifier = Modifier
                    .clip(capsuleShape())
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = onAction,
                    )
                    .padding(horizontal = NacreSpace.xs, vertical = NacreSpace.xs),
            )
        }
    }
}

/**
 * The snackbar host: shows [message] in a capsule at the bottom centre, fades
 * and slides it in over [NacreMotion.medium], and calls [onDismiss] after
 * 3.5 s. The last message stays visible while the exit animation plays.
 * Place it at the bottom of the screen it belongs to (the caller adds the
 * bottom / navigation-bar inset).
 */
@Composable
fun AmSnackbarHost(
    message: AmSnackbarMessage?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onStage: Boolean = false,
    durationMillis: Long = 3500L,
) {
    val reduced = NacreTheme.reducedMotion
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    var last by remember { mutableStateOf(message) }
    if (message != null) last = message
    LaunchedEffect(message?.id) {
        if (message != null) {
            delay(durationMillis)
            currentOnDismiss()
        }
    }
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.BottomCenter,
    ) {
        AnimatedVisibility(
            visible = message != null,
            enter = fadeIn(NacreMotion.quick(reduced)) +
                slideInVertically(NacreMotion.medium(reduced)) { height -> height / 3 },
            exit = fadeOut(NacreMotion.short(reduced)) +
                slideOutVertically(NacreMotion.short(reduced)) { height -> height / 3 },
        ) {
            val shown = message ?: last
            if (shown != null) {
                AmSnackbar(
                    message = shown,
                    onStage = onStage,
                    onAction = shown.onAction?.let { action ->
                        {
                            action()
                            onDismiss()
                        }
                    },
                )
            }
        }
    }
}
