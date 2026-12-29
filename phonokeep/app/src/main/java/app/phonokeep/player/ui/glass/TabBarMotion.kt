package app.phonokeep.player.ui.glass

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * The motion of the kit's GlassTabBar, ported from glass-tab-bar-motion.ts
 * (MIT). The laws and numbers are those of moerat's Liquid Glass
 * (unzoid/liquid-glass): the selection lifts into a lens under a press, follows
 * a drag, lengthens and thins with its speed and lands on a tab; the bar swells
 * under the press and stretches after a pointer that leaves it. All distances
 * are in dp.
 */
internal class TabSpring(var x: Float = 0f, var v: Float = 0f)

/** stepSpring of the kit's engine.ts: exact damped spring. Returns true while moving. */
internal fun stepSpring(s: TabSpring, target: Float, omega: Float, zeta: Float, dt: Float): Boolean {
    val d = s.x - target
    if (zeta > 0.9995f) {
        val b = s.v + omega * d
        val e = exp(-omega * dt)
        s.x = target + (d + b * dt) * e
        s.v = (s.v - omega * b * dt) * e
    } else {
        val wd = omega * sqrt(1f - zeta * zeta)
        val b = (s.v + zeta * omega * d) / wd
        val e = exp(-zeta * omega * dt)
        val c = cos(wd * dt)
        val sn = sin(wd * dt)
        val x = (d * c + b * sn) * e
        s.x = target + x
        s.v = e * wd * (b * c - d * sn) - zeta * omega * x
    }
    val scale = max(1f, abs(target))
    val settled = abs(s.x - target) < 5e-4f * scale && abs(s.v) < 0.005f * scale
    if (settled) {
        s.x = target
        s.v = 0f
    }
    return !settled
}

internal class Period(val omega: Float, val zeta: Float)

private fun period(response: Float, damping: Float) = Period(2f * PI.toFloat() / response, damping)

/** TAB_BAR of glass-tab-bar-motion.ts. */
internal object TabBarSpec {
    val settle = period(0.4f, 0.85f)
    val follow = period(0.2f, 0.85f)
    val size = period(0.25f, 1f)
    val rise = period(0.25f, 1f)
    val fade = period(0.4f, 1f)

    /** Lifted, the lens is this much wider and taller than the resting pill (dp), and magnifies by this much. */
    const val lift = 16f
    const val magnify = 0.16f

    /** Up for this long (seconds) at the least, however short the press. */
    const val hang = 0.22f

    /** Let go, the lens stays up until it is this near its tab (dp). */
    const val near = 8f

    /** The furthest a pull takes the bar (dp), whichever way. */
    const val pull = 32f
}

private fun clamp(x: Float, low: Float, high: Float): Float = max(low, min(high, x))

/** Past [low] and [high] a value goes on only a little further, and ever less. */
private fun soft(x: Float, low: Float, high: Float): Float {
    val edge = clamp(x, low, high)
    val tail = (high - low) / 3f
    return if (tail > 0f) edge + tail * tanh(0.55f * (x - edge) / tail) else edge
}

/** The bar's swell and pull, by its size: longer bars swell less, taller ones are heavier. */
private class Weigh(w: Float, h: Float) {
    val scale: Float
    val threshold: Float
    val hold: Period
    val release: Period

    init {
        val long = max(w, h)
        val small = long < 120f
        val t = if (small) 0f else clamp((min(w, h) - 44f) / 116f, 0f, 1f)
        val s = if (small) 0f else clamp((long - 44f) / 116f, 0f, 1f)
        scale = if (long > 0f) 1f + (16f - 12f * t) / long else 1f
        threshold = if (small) 2000f else 6000f + 18000f * t
        hold = period(0.262f + 0.052f * s, 0.625f)
        release = period(0.4f - 0.04f * s, 0.375f + 0.225f * s)
    }
}

/** The lens gives way to its own speed: speeding up it lengthens and thins, slowing down it gathers. */
private class Flex {
    val width = TabSpring(1f)
    val height = TabSpring(1f)
    val drift = TabSpring()
    private var at: Float? = null
    private var speed = 0f
    private var change = 0f
    private var sampled = false
    private var since = 0f
    private var toW = 1f
    private var toH = 1f
    private var toX = 0f
    private var byOmega = 2f * PI.toFloat() / 0.444f
    private var byZeta = 0.56f

    fun reset() {
        at = null
        sampled = false
        speed = 0f
        change = 0f
        since = 0f
        width.x = 1f
        height.x = 1f
        width.v = 0f
        height.v = 0f
        drift.x = 0f
        drift.v = 0f
        toW = 1f
        toH = 1f
        toX = 0f
    }

    /** [x]: the lens's centre on the bar; [w], [h]: the size it is on its way to. */
    fun step(dt: Float, x: Float, w: Float, h: Float): Boolean {
        since += dt
        val drawn = x + drift.x * width.x
        val cur = at
        if (cur == null || since > 0.05f + 1e-9f) {
            sampled = false
            at = drawn
            speed = 0f
            change = 0f
            since = 0f
        } else if (since >= 0.4f / 120f) {
            val next = cur + 0.3f * (drawn - cur)
            val weight = if (sampled) 0.3f else 1f
            val now = speed + weight * ((next - cur) / since - speed)
            change += weight * ((abs(now) - abs(speed)) / since - change)
            speed = now
            at = next
            sampled = true
            since = 0f
        }
        val a = stepSpring(width, toW, byOmega, byZeta, dt)
        val b = stepSpring(height, toH, byOmega, byZeta, dt)
        val c = stepSpring(drift, toX, byOmega, byZeta, dt)
        val t = clamp((min(w, h) - 37f) / 33f, 0f, 1f)
        val room = 10f + 90f * t
        val low = 0.9f - 0.15f * t
        val high = 1.1f + 0.05f * t
        val push = if (abs(change) < 0.001f) 0f else change / (2000f + 500f * t)
        val widest = min(high, 1f + room / w)
        val thinnest = max(low, 1f - room / h)
        val sx = soft(1f + push * (widest - 1f), max(low, 1f - room / w), widest)
        val sy = soft(1f + push * (thinnest - 1f), thinnest, min(high, 1f + room / h))
        toW = sx
        toH = sy
        toX = (((1f - sx) * w) / 2f) * (if (speed < -0.001f) -1f else 1f)
        byOmega = 2f * PI.toFloat() / (0.444f + 0.056f * t)
        byZeta = 0.56f + 0.34f * t
        return a || b || c || abs(sx - width.x) > 1e-4f || abs(sy - height.x) > 1e-4f
    }
}

internal data class BarFrame(val x: Float = 0f, val y: Float = 0f, val sx: Float = 1f, val sy: Float = 1f)

internal data class LensFrame(val x: Float = 0f, val w: Float = 0f, val grow: Float = 0f, val sy: Float = 1f)

internal data class TabBarFrame(
    val bar: BarFrame = BarFrame(),
    val lens: LensFrame = LensFrame(),
    /** How far the glass is up (0–1). */
    val up: Float = 0f,
    /** How lifted the lens is (0–1). */
    val size: Float = 0f,
    val moving: Boolean = false,
)

internal class TabBarMotion {
    data class Slot(val x: Float, val w: Float, val off: Boolean = false)

    private var barW = 0f
    private var barH = 0f
    private var _slots: List<Slot> = emptyList()

    /** A tab's resting slot along the bar (dp from the bar's left): its centre and width. */
    val slots: List<Slot> get() = _slots

    private var index = 0
    private val x = TabSpring()
    private val width = TabSpring()
    private var goal = 0f
    private var wide = 0f
    private var how: Period = TabBarSpec.settle

    // The glass going up and down.
    private val lift = TabSpring()
    private val clear = TabSpring()
    private var raised = false
    private var raisedFor = 0f
    private var lowered = false
    private var arriving = false
    private val flex = Flex()
    private var bending = false

    // The bar under the press.
    private var weight = Weigh(0f, 0f)
    private val grow = TabSpring(1f)
    private val pullX = TabSpring()
    private val pullY = TabSpring()
    private val strain = TabSpring()
    private var to = floatArrayOf(1f, 0f, 0f, 0f)
    private var hold: Hold? = null

    private class Hold(val index: Int, val fromX: Float, val fromY: Float, var over: Int, var dragged: Boolean)

    var frame = TabBarFrame()
        private set

    /** True while anything is still moving (or held): the frame loop steps only then. */
    var busy = false
        private set

    private fun centre(i: Int): Float = _slots.getOrNull(i)?.x ?: (barW / 2f)

    private fun travel(i: Int, target: Float, by: Period) {
        goal = target
        wide = _slots.getOrNull(i)?.w ?: wide
        how = by
    }

    /** New measurements: at rest, the selection is simply there. */
    fun layout(w: Float, h: Float, slots: List<Slot>) {
        barW = w
        barH = h
        _slots = slots
        weight = Weigh(w, h)
        if (hold == null) travel(index, centre(index), TabBarSpec.settle)
        busy = true
    }

    /** The tab at a point along the bar; the chosen one keeps what it shares with its neighbours. */
    private fun tabAt(px: Float): Int {
        fun inside(i: Int): Boolean {
            val s = _slots.getOrNull(i) ?: return false
            return px >= s.x - s.w / 2f && px < s.x + s.w / 2f
        }
        if (inside(index)) return index
        return _slots.indices.firstOrNull { inside(it) } ?: -1
    }

    /** The tab nearest to a point, for a pointer that has left the bar. */
    private fun nearest(px: Float): Int =
        _slots.indices.minByOrNull { abs(_slots[it].x - px) } ?: 0

    private fun pullTo(px: Float, py: Float) {
        val h = hold ?: return
        // Within the bar only a quarter of the way counts; past its edge, all of it.
        fun along(now: Float, start: Float, length: Float): Float {
            val way = now - start
            val inside = clamp(now, 0f, length) - clamp(start, 0f, length)
            return sign(way) * min(TabBarSpec.pull / max(1f, length), (abs(way) - 0.75f * abs(inside)) / weight.threshold)
        }
        val dx = along(px, h.fromX, barW)
        val dy = along(py, h.fromY, barH)
        to = floatArrayOf(weight.scale, dx * barW, dy * barH, abs(dx) - abs(dy))
    }

    fun press(px: Float, py: Float): Boolean {
        val i = tabAt(px)
        if (i < 0 || _slots.getOrNull(i)?.off == true) return false
        arriving = false
        lowered = false
        hold = Hold(i, px, py, i, false)
        pullTo(px, py)
        travel(i, centre(i), TabBarSpec.settle)
        raised = true
        raisedFor = 0f
        busy = true
        return true
    }

    fun move(px: Float, py: Float) {
        val h = hold ?: return
        val way = px - h.fromX
        val next = tabAt(px)
        h.over = if (next >= 0) next else nearest(px)
        pullTo(px, py)
        if (way == 0f && !h.dragged) return
        h.dragged = true
        val half = (_slots.getOrNull(h.over)?.w ?: wide) / 2f
        travel(h.over, clamp(centre(h.index) + way, half, max(half, barW - half)), TabBarSpec.follow)
        busy = true
    }

    /** Let go: the selection lands on the tab under the pointer. The tab it lands on. */
    fun release(choose: Boolean): Int {
        val h = hold ?: return index
        hold = null
        val over = h.over
        to = floatArrayOf(1f, 0f, 0f, 0f)
        if (choose && _slots.getOrNull(over)?.off != true) index = over
        travel(index, centre(index), TabBarSpec.settle)
        arriving = abs(x.x - goal) >= TabBarSpec.near
        lowered = !arriving
        busy = true
        return index
    }

    /** Chosen from outside (the value changed): the pill slides there, and stays a pill. */
    fun select(i: Int) {
        if (hold != null || i == index || i !in _slots.indices) return
        index = i
        travel(i, centre(i), TabBarSpec.settle)
        busy = true
    }

    val selected: Int get() = index

    fun step(dt: Float) {
        val a = stepSpring(x, goal, how.omega, how.zeta, dt)
        val b = stepSpring(width, wide, TabBarSpec.size.omega, TabBarSpec.size.zeta, dt)
        if (arriving && abs(x.x - goal) < TabBarSpec.near) {
            arriving = false
            lowered = true
        }
        raisedFor += dt
        if (lowered && raisedFor >= TabBarSpec.hang) {
            raised = false
            lowered = false
        }
        val c = stepSpring(lift, if (raised) 1f else 0f, TabBarSpec.rise.omega, TabBarSpec.rise.zeta, dt)
        val out = if (raised) TabBarSpec.rise else TabBarSpec.fade
        val d = stepSpring(clear, if (raised) 1f else 0f, out.omega, out.zeta, dt)
        val by = if (hold != null) weight.hold else weight.release
        val e = stepSpring(grow, to[0], by.omega, by.zeta, dt)
        val f = stepSpring(pullX, to[1], by.omega, by.zeta, dt)
        val g = stepSpring(pullY, to[2], by.omega, by.zeta, dt)
        val hh = stepSpring(strain, to[3], by.omega, by.zeta, dt)
        val sx = max(0.01f, grow.x + strain.x)
        val sy = max(0.01f, grow.x - strain.x)
        // On until the lens has its own shape back: let go of sooner, it would snap to it.
        if (raised || c || d || bending) {
            bending = flex.step(
                dt,
                barW / 2f + pullX.x * sx + (x.x - barW / 2f) * sx,
                wide + (if (raised) TabBarSpec.lift else 0f),
                barH - 8f + (if (raised) TabBarSpec.lift else 0f),
            )
        } else {
            flex.reset()
        }
        frame = TabBarFrame(
            bar = BarFrame(pullX.x * sx, pullY.x * sy, sx, sy),
            lens = LensFrame(
                x = x.x + flex.drift.x * flex.width.x,
                w = (width.x + TabBarSpec.lift * lift.x) * flex.width.x,
                grow = TabBarSpec.lift * lift.x,
                sy = flex.height.x,
            ),
            up = clamp(clear.x, 0f, 1f),
            size = lift.x,
            moving = a || b || c || d || e || f || g || hh || arriving || lowered,
        )
        busy = a || b || c || d || e || f || g || hh || bending || arriving || lowered || hold != null
    }
}
