package app.nacre.player.ui.components

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.nacre.player.R
import app.nacre.player.ui.design.NacreMotion
import app.nacre.player.ui.design.NacreShape
import app.nacre.player.ui.design.NacreSpace
import app.nacre.player.ui.design.NacreTheme
import app.nacre.player.ui.design.capsuleShape
import app.nacre.player.ui.icons.GenIcons
import dev.supergooey.materialglass.glass.GlassCorners
import dev.supergooey.materialglass.glass.GlassScope
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** How tall a sheet may grow (spec 4.4). */
enum class AmSheetDetent(val maxHeightFraction: Float) {
    /** Content height, capped at half the screen. */
    Medium(0.5f),

    /** Up to 92% of the screen: queue, editors, equaliser. */
    Large(0.92f),

    /** Almost full height. */
    Full(0.96f),
}

/**
 * The shared glass sheet (spec 4.4 and section 5). It is drawn inside the
 * screen's own [GlassScope] (an [AmGlassScope] root), so the glass blurs and
 * tints the real screen behind it. Put it as the last child of that scope:
 *
 * ```
 * AmGlassScope(Modifier.fillMaxSize()) {
 *     ScreenContent()
 *     if (sheetOpen) AmSheet(onDismissRequest = { sheetOpen = false }) { ... }
 * }
 * ```
 *
 * The panel rises from the bottom with [NacreMotion.pageSpring] (fade only
 * under Reduce Motion), has 34 dp top corners, a 36×5 dp grabber and a 28%
 * black scrim. Drag the grabber down past 28 dp to close; tap the scrim,
 * press system Back or call the dismiss to close. [detent] caps the height.
 * Content is a [ColumnScope]; use [AmSheetHeader] and [AmSheetActionRow] for
 * the common rows.
 */
@Composable
fun GlassScope.AmSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    detent: AmSheetDetent = AmSheetDetent.Large,
    shapeRadius: Dp = NacreShape.sheet,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = NacreTheme.colors
    val reduced = NacreTheme.reducedMotion
    val coroutine = rememberCoroutineScope()
    var screenHeightPx by remember { mutableIntStateOf(0) }
    // 0 = resting at the bottom, 1 = fully below the screen.
    val hidden = remember { Animatable(1f) }
    var dragY by remember { mutableFloatStateOf(0f) }
    var closing by remember { mutableStateOf(false) }
    val tint = rememberGlassTint(AmGlassKind.Regular)
    val appearance = amGlassAppearance()

    val dismiss: () -> Unit = {
        if (!closing) {
            closing = true
            coroutine.launch {
                if (reduced) {
                    hidden.snapTo(1f)
                } else {
                    hidden.animateTo(1f, NacreMotion.short(reduced))
                }
                onDismissRequest()
            }
        }
    }
    val settleDrag: () -> Unit = {
        coroutine.launch {
            val settle = Animatable(dragY)
            settle.animateTo(0f, NacreMotion.standard(reduced)) { dragY = value }
        }
    }

    LaunchedEffect(Unit) {
        if (reduced) {
            hidden.snapTo(0f)
        } else {
            hidden.snapTo(1f)
            hidden.animateTo(0f, NacreMotion.pageSpring(reduced))
        }
    }
    if (LocalOnBackPressedDispatcherOwner.current != null) {
        BackHandler(onBack = dismiss)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { screenHeightPx = it.height },
    ) {
        val scrimAlpha = (1f - hidden.value).coerceIn(0f, 1f)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.scrim.copy(alpha = colors.scrim.alpha * scrimAlpha))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = dismiss,
                ),
        )
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val maxPanelHeight = (maxHeight * detent.maxHeightFraction).coerceAtLeast(120.dp)
            val panelOffset = hidden.value * screenHeightPx + dragY
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .widthIn(max = 640.dp)
                    .offset { IntOffset(0, panelOffset.roundToInt()) }
                    .heightIn(max = maxPanelHeight)
                    .glass(
                        corners = GlassCorners(
                            topStart = shapeRadius,
                            topEnd = shapeRadius,
                            bottomEnd = 0.dp,
                            bottomStart = 0.dp,
                        ),
                        tint = tint,
                        appearance = appearance,
                    )
                    // Swallow taps on the panel so they do not dismiss the sheet.
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(28.dp)
                        .pointerInput(reduced) {
                            val closeAt = 28.dp.toPx()
                            detectVerticalDragGestures(
                                onVerticalDrag = { change, amount ->
                                    change.consume()
                                    if (!closing) dragY = (dragY + amount).coerceAtLeast(0f)
                                },
                                onDragEnd = {
                                    if (!closing) {
                                        if (dragY > closeAt) dismiss() else settleDrag()
                                    }
                                },
                                onDragCancel = { if (!closing) settleDrag() },
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 36.dp, height = 5.dp)
                            .clip(capsuleShape())
                            .background(colors.label3),
                    )
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(bottom = NacreSpace.s),
                    content = content,
                )
            }
        }
    }
}

/**
 * The sheet title row: 17 sp semibold title with an optional 13 sp secondary
 * subtitle, optional [leading] content, trailing [actions] and a close
 * button (48 dp) when [onClose] is set.
 */
@Composable
fun AmSheetHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onClose: (() -> Unit)? = null,
    closeDescription: String? = null,
    leading: (@Composable () -> Unit)? = null,
    actions: (@Composable RowScope.() -> Unit)? = null,
) {
    val colors = NacreTheme.colors
    val type = NacreTheme.type
    val closeLabel = closeDescription ?: stringResource(R.string.common_close)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .padding(start = NacreSpace.l, end = NacreSpace.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(NacreSpace.s),
    ) {
        if (leading != null) leading()
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = type.headline,
                color = colors.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = type.footnote,
                    color = colors.label2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (actions != null) actions()
        if (onClose != null) {
            AmIconButton(
                icon = GenIcons.Rounded.Close,
                contentDescription = closeLabel,
                onClick = onClose,
                tint = colors.label2,
            )
        }
    }
}

/**
 * A command row for sheets (spec section 5): at least 52 dp tall, optional
 * 20 dp leading icon in the accent colour (or destructive red), 17 sp label,
 * optional trailing value text and an optional chevron. Destructive rows use
 * [NacreColors.destructiveText] and no chevron.
 */
@Composable
fun AmSheetActionRow(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    trailingText: String? = null,
    destructive: Boolean = false,
    enabled: Boolean = true,
    showChevron: Boolean = true,
) {
    val colors = NacreTheme.colors
    val type = NacreTheme.type
    val labelColor = when {
        !enabled -> colors.label3
        destructive -> colors.destructiveText
        else -> colors.label
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = NacreSpace.rowMin)
            .amPressable(onClick = onClick, enabled = enabled, role = Role.Button)
            .padding(horizontal = NacreSpace.l, vertical = NacreSpace.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(NacreSpace.m),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (destructive) colors.destructiveText else colors.accentText,
                modifier = Modifier.size(20.dp),
            )
        }
        Text(
            text = label,
            style = type.body,
            color = labelColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (trailingText != null) {
            Text(
                text = trailingText,
                style = type.subhead,
                color = colors.label2,
                maxLines = 1,
            )
        }
        if (showChevron && !destructive && enabled) {
            Icon(
                imageVector = GenIcons.AutoMirrored.Rounded.ChevronRight,
                contentDescription = null,
                tint = colors.label3,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}
