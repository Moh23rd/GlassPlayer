package app.phonokeep.player.ui.glass

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role as SemanticsRole
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.phonokeep.player.ui.CodaIcon
import app.phonokeep.player.ui.CodaText
import app.phonokeep.player.ui.theme.CodaColors
import app.phonokeep.player.ui.theme.CodaTheme
import app.phonokeep.player.ui.theme.CodaType

/** One section of a [GlassTabBar]: an icon drawn at 24 dp and one short word. */
data class GlassTabItem(val label: String, val icon: ImageVector)

private const val ROW_IN = 4f
private const val PILL_OVER = 2f

/**
 * The kit's GlassTabBar: a floating bar of glass for the main sections of the
 * app. Press a tab and the selection comes to it and lifts into a lens that
 * magnifies the icon and its word; drag and the lens follows, longer and
 * thinner while it speeds up; let go and it lands on the tab under the finger.
 * The bar swells under the press and stretches after a finger that leaves it.
 */
@Composable
fun GlassTabBar(
    items: List<GlassTabItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = CodaTheme.colors
    val palette = LocalGlassPalette.current
    val density = LocalDensity.current
    val motion = remember { TabBarMotion() }
    val frame = remember { mutableStateOf(motion.frame) }
    // Bumped whenever the motion starts: restarts the frame loop, which stops once everything settles.
    var wake by remember { mutableIntStateOf(0) }
    // The gesture handler outlives recompositions, so it reads the latest inputs.
    val currentItems by rememberUpdatedState(items)
    val currentSelected by rememberUpdatedState(selectedIndex)
    val currentOnSelect by rememberUpdatedState(onSelect)

    LaunchedEffect(selectedIndex) {
        motion.select(selectedIndex.coerceIn(0, items.lastIndex.coerceAtLeast(0)))
        wake++
    }
    // Step the motion on the frame clock only while it moves, so an idle bar holds no frames.
    LaunchedEffect(motion, wake) {
        var last = 0L
        while (motion.busy) {
            androidx.compose.runtime.withFrameNanos { now ->
                val dt = if (last == 0L) 0f else (now - last) / 1_000_000_000f
                last = now
                if (dt > 0f && motion.busy) {
                    // The spring step is exact for any dt, so a slow frame still lands on time.
                    motion.step(dt.coerceAtMost(0.25f))
                    frame.value = motion.frame
                }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(GlassTokens.TabBarHeight)
            .onSizeChanged { size ->
                val w = size.width / density.density
                val h = size.height / density.density
                val n = items.size.coerceAtLeast(1)
                val col = (w - 2f * ROW_IN) / n
                motion.layout(w, h, List(n) { i -> TabBarMotion.Slot(ROW_IN + col * (i + 0.5f), col) })
                wake++
            }
            .pointerInput(items.size) {
                val n = items.size
                if (n == 0) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown()
                    if (!motion.press(down.position.x / density.density, down.position.y / density.density)) {
                        return@awaitEachGesture
                    }
                    wake++
                    down.consume()
                    val id = down.id
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == id } ?: break
                        if (!change.pressed) {
                            change.consume()
                            break
                        }
                        if (change.positionChanged()) {
                            motion.move(change.position.x / density.density, change.position.y / density.density)
                            change.consume()
                        }
                    }
                    val landed = motion.release(choose = true)
                    wake++
                    if (landed in currentItems.indices && landed != currentSelected) currentOnSelect(landed)
                }
            }
    ) {
        Box(
            Modifier.matchParentSize().graphicsLayer {
                val b = frame.value.bar
                translationX = b.x * density.density
                translationY = b.y * density.density
                scaleX = b.sx
                scaleY = b.sy
            }
        ) {
            Glass(modifier = Modifier.fillMaxSize()) {
                // The resting selection: a quiet dark pill under the chosen tab, hidden while the lens is up.
                Box(
                    Modifier.matchParentSize().drawBehind {
                        val f = frame.value
                        val s = motion.slots.getOrNull(selectedIndex) ?: return@drawBehind
                        val pillW = (s.w + 2f * PILL_OVER) * density.density
                        val pillH = size.height - 8.dp.toPx()
                        val top = 4.dp.toPx()
                        val alpha = palette.restingPill.alpha * (1f - f.up).coerceIn(0f, 1f)
                        drawRoundRect(
                            color = palette.restingPill.copy(alpha = alpha),
                            topLeft = Offset(s.x * density.density - pillW / 2f, top),
                            size = Size(pillW, pillH),
                            cornerRadius = CornerRadius(pillH / 2f, pillH / 2f),
                        )
                    }
                )
                // The travelling lens sits behind the labels, so the magnified tab keeps full contrast.
                Box(
                    Modifier.matchParentSize().drawBehind {
                        drawTabLens(
                            f = frame.value,
                            palette = palette,
                            colors = colors,
                            barH = size.height,
                            rowInPx = ROW_IN * density.density,
                        )
                    }
                )
                // Icons and words. The chosen one magnifies with the lifted lens.
                Row(
                    modifier = Modifier.matchParentSize().padding(horizontal = ROW_IN.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    items.forEachIndexed { i, item ->
                        val isSelected = i == selectedIndex
                        // The deep accent pair keeps the chosen word readable on the light glass.
                        val selectedTint = if (colors.dark) colors.accent else colors.accentDeep
                        val tint = if (isSelected) selectedTint else colors.floatingInactive
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                // One tab node per section for screen readers and UI tests; the
                                // bar's drag gesture stays on the parent pointer input.
                                .semantics(mergeDescendants = true) {
                                    role = SemanticsRole.Tab
                                    this.selected = isSelected
                                    onClick {
                                        if (i != currentSelected) currentOnSelect(i)
                                        true
                                    }
                                }
                                .graphicsLayer {
                                    val s = 1f + (if (isSelected) TabBarSpec.magnify * frame.value.size else 0f)
                                    scaleX = s
                                    scaleY = s
                                },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(1.dp, Alignment.CenterVertically),
                        ) {
                            CodaIcon(item.icon, tint, size = 24.dp)
                            CodaText(item.label, style = CodaType.TabLabel, color = tint, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawTabLens(f: TabBarFrame, palette: GlassPalette, colors: CodaColors, barH: Float, rowInPx: Float) {
    val up = f.up.coerceIn(0f, 1f)
    if (up <= 0.01f) return
    val w = (f.lens.w * density).coerceAtLeast(1f)
    val h = ((barH - 8.dp.toPx() + f.lens.grow * density) * f.lens.sy).coerceAtLeast(1f)
    val cx = f.lens.x * density
    val cy = barH / 2f
    val top = cy - h / 2f
    val left = cx - w / 2f
    val r = CornerRadius(h / 2f, h / 2f)

    // Soft shadow round the lens.
    drawRoundRect(
        color = Color.Black.copy(alpha = if (palette.dark) 0.34f else 0.14f),
        topLeft = Offset(left, top + 2.5.dp.toPx()),
        size = Size(w, h),
        cornerRadius = r,
        alpha = up,
    )
    // Frosted lens, lit from above like the bar.
    val topAlpha = if (palette.dark) 0.20f else 0.52f
    val bottomAlpha = if (palette.dark) 0.09f else 0.22f
    drawRoundRect(
        brush = Brush.verticalGradient(
            listOf(Color.White.copy(alpha = topAlpha), Color.White.copy(alpha = bottomAlpha)),
            startY = top,
            endY = top + h,
        ),
        topLeft = Offset(left, top),
        size = Size(w, h),
        cornerRadius = r,
        alpha = up,
    )
    // A fine line round it.
    val lw = 1.dp.toPx()
    if (w > lw && h > lw) {
        drawRoundRect(
            brush = Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0.80f), Color.White.copy(alpha = 0.16f)),
                startY = top,
                endY = top + h,
            ),
            topLeft = Offset(left + lw / 2f, top + lw / 2f),
            size = Size(w - lw, h - lw),
            cornerRadius = CornerRadius((h - lw) / 2f, (h - lw) / 2f),
            style = Stroke(lw),
            alpha = up,
        )
    }
    // A quiet accent hairline at the foot, so the lift reads on light pages too.
    if (!palette.dark) {
        drawRoundRect(
            color = colors.accent.copy(alpha = 0.10f * up),
            topLeft = Offset(left + rowInPx, top + h - 1.5.dp.toPx()),
            size = Size((w - 2f * rowInPx).coerceAtLeast(0f), 1.5.dp.toPx()),
            cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx()),
        )
    }
}
