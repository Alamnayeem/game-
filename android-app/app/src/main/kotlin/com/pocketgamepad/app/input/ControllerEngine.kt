package com.pocketgamepad.app.input

import com.pocketgamepad.app.model.*
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

interface InputSink {
    fun key(vk: Int, down: Boolean)
    fun mouseButton(button: Int, down: Boolean)
    fun scroll(delta: Int)
    fun axis(id: Int, value: Int)
    fun mouseMove(dx: Int, dy: Int)
    fun haptic() {}
}

/** Screen geometry shared by hit-testing, drawing and the editor. */
class Metrics(val w: Float = 1f, val h: Float = 1f, val margin: Float = 0f, val sizeScale: Float = 1f) {
    fun px(c: ControlSpec) = w * margin + c.cx * w * (1 - 2 * margin)
    fun py(c: ControlSpec) = h * margin + c.cy * h * (1 - 2 * margin)
    fun halfH(c: ControlSpec) = c.size * h * sizeScale / 2f
    fun halfW(c: ControlSpec) = halfH(c) * c.aspect
    fun fracX(x: Float) = ((x - w * margin) / (w * (1 - 2 * margin))).coerceIn(0f, 1f)
    fun fracY(y: Float) = ((y - h * margin) / (h * (1 - 2 * margin))).coerceIn(0f, 1f)
    fun contains(c: ControlSpec, x: Float, y: Float): Boolean {
        val dx = x - px(c)
        val dy = y - py(c)
        val round = c.type == ControlType.STICK || c.type == ControlType.DPAD ||
            (c.type == ControlType.BUTTON && c.shape == Shape.CIRCLE)
        return if (round) {
            val a = dx / halfW(c); val b = dy / halfH(c); a * a + b * b <= 1f
        } else abs(dx) <= halfW(c) && abs(dy) <= halfH(c)
    }
}

/**
 * Pure-Kotlin multi-touch logic (no Android classes) so it can be unit-tested on the JVM.
 * Every pointer is bound to the control it first touched until it lifts.
 * Identical actions held by several controls are reference-counted so one release never cancels another.
 */
class ControllerEngine(private val sink: InputSink) {
    private class P(val id: Int, val c: ControlSpec, var x: Float, var y: Float, val downX: Float, val downY: Float, val downT: Long) {
        var moved = false; var rx = 0f; var ry = 0f
    }
    private class T(var nextAt: Long, var down: Boolean)

    private var controls: List<ControlSpec> = emptyList()
    private var m = Metrics()
    private val pointers = HashMap<Int, P>()
    private val toggled = HashSet<String>()
    private val held = HashMap<String, Int>()
    private val axisLast = IntArray(4)
    private val dpad = HashMap<String, Set<Int>>()
    private val thumbs = HashMap<String, Pair<Float, Float>>()
    private val turbo = HashMap<Int, T>()
    private val defaultDpad = listOf("K:38", "K:40", "K:37", "K:39") // up, down, left, right

    @Synchronized fun setLayout(list: List<ControlSpec>, metrics: Metrics) { controls = list; m = metrics }
    @Synchronized fun hasActivity() = pointers.isNotEmpty() || toggled.isNotEmpty()
    @Synchronized fun isPressed(id: String) = toggled.contains(id) || pointers.values.any { it.c.id == id }
    @Synchronized fun thumb(id: String): Pair<Float, Float>? = thumbs[id]
    @Synchronized fun dpadDirs(id: String): Set<Int> = dpad[id] ?: emptySet()

    // ---- action plumbing -------------------------------------------------
    private fun fire(a: String, down: Boolean) {
        val p = Actions.parse(a) ?: return
        when (p.kind) {
            'K' -> sink.key(p.arg.toInt(), down)
            'M' -> sink.mouseButton(when (p.arg) { "L" -> 1; "R" -> 2; else -> 3 }, down)
            'S' -> if (down) sink.scroll(if (p.arg == "U") 120 else -120)
        }
    }
    private fun press(a: String) { val n = (held[a] ?: 0) + 1; held[a] = n; if (n == 1) fire(a, true) }
    private fun release(a: String) {
        val n = held[a] ?: return
        if (n <= 1) { held.remove(a); fire(a, false) } else held[a] = n - 1
    }
    private fun pressAll(c: ControlSpec) = c.actions.forEach { press(it) }
    private fun releaseAll(c: ControlSpec) = c.actions.forEach { release(it) }

    // ---- touch input -------------------------------------------------------
    @Synchronized fun onDown(id: Int, x: Float, y: Float, now: Long): Boolean {
        if (pointers.containsKey(id)) up(id, now)
        val c = controls.asReversed().firstOrNull { cand ->
            cand.visible && m.contains(cand, x, y) &&
                !(cand.type != ControlType.BUTTON && pointers.values.any { it.c.id == cand.id })
        } ?: return false
        val p = P(id, c, x, y, x, y, now)
        pointers[id] = p
        when (c.type) {
            ControlType.BUTTON -> {
                when (c.mode) {
                    PressMode.HOLD -> pressAll(c)
                    PressMode.TOGGLE -> if (toggled.remove(c.id)) releaseAll(c) else { toggled.add(c.id); pressAll(c) }
                    PressMode.TURBO -> { pressAll(c); turbo[id] = T(now + half(c), true) }
                }
                sink.haptic()
            }
            ControlType.STICK -> updateStick(p)
            ControlType.DPAD -> updateDpad(p)
            ControlType.MOUSEPAD -> {}
        }
        return true
    }

    @Synchronized fun onMove(id: Int, x: Float, y: Float, now: Long) {
        val p = pointers[id] ?: return
        when (p.c.type) {
            ControlType.STICK -> { p.x = x; p.y = y; updateStick(p) }
            ControlType.DPAD -> { p.x = x; p.y = y; updateDpad(p) }
            ControlType.MOUSEPAD -> {
                if (hypot(x - p.downX, y - p.downY) > 12f) p.moved = true
                val k = 1.6f * p.c.sensitivity
                p.rx += (x - p.x) * k; p.ry += (y - p.y) * k
                val ix = p.rx.toInt(); val iy = p.ry.toInt()
                if (ix != 0 || iy != 0) { p.rx -= ix; p.ry -= iy; sink.mouseMove(ix, iy) }
                p.x = x; p.y = y
            }
            ControlType.BUTTON -> {}
        }
    }

    @Synchronized fun onUp(id: Int, now: Long) = up(id, now)

    private fun up(id: Int, now: Long) {
        val p = pointers.remove(id) ?: return
        val c = p.c
        when (c.type) {
            ControlType.BUTTON -> when (c.mode) {
                PressMode.HOLD -> releaseAll(c)
                PressMode.TOGGLE -> {}
                PressMode.TURBO -> { val t = turbo.remove(id); if (t != null && t.down) releaseAll(c) }
            }
            ControlType.STICK -> { setAxis(c.axisPair * 2, 0); setAxis(c.axisPair * 2 + 1, 0); thumbs.remove(c.id) }
            ControlType.DPAD -> { (dpad.remove(c.id) ?: emptySet()).forEach { release(dpadAction(c, it)) } }
            ControlType.MOUSEPAD -> if (!p.moved && now - p.downT < 250) {
                sink.mouseButton(1, true); sink.mouseButton(1, false)
            }
        }
    }

    /** Call regularly (e.g. every frame) to drive turbo/rapid-fire. */
    @Synchronized fun tick(now: Long) {
        for ((pid, t) in turbo) {
            val c = pointers[pid]?.c ?: continue
            val h = half(c)
            var guard = 0
            while (now >= t.nextAt && guard++ < 4) {
                if (t.down) releaseAll(c) else pressAll(c)
                t.down = !t.down
                t.nextAt += h
            }
            if (guard >= 4 && now >= t.nextAt) t.nextAt = now + h // fell far behind; resync
        }
    }

    /** Releases every key/button/axis. Called on disconnect, reconnect, pause and cancel. */
    @Synchronized fun releaseAll() {
        pointers.clear(); toggled.clear(); turbo.clear(); dpad.clear(); thumbs.clear()
        val acts = held.keys.toList()
        held.clear()
        acts.forEach { fire(it, false) }
        for (i in 0..3) setAxis(i, 0)
    }

    // ---- helpers -----------------------------------------------------------
    private fun half(c: ControlSpec) = maxOf(15, c.turboMs / 2).toLong()
    private fun dpadAction(c: ControlSpec, i: Int) = c.actions.getOrNull(i) ?: defaultDpad[i]

    private fun setAxis(id: Int, v: Int) {
        if (axisLast[id] != v) { axisLast[id] = v; sink.axis(id, v) }
    }

    private fun updateStick(p: P) {
        val c = p.c
        val r = maxOf(1f, m.halfH(c) * c.range)
        var nx = (p.x - m.px(c)) / r
        var ny = (p.y - m.py(c)) / r
        val len = hypot(nx, ny)
        if (len > 1f) { nx /= len; ny /= len }
        val l = minOf(len, 1f)
        thumbs[c.id] = Pair(nx, ny)
        var vx = 0f; var vy = 0f
        if (l >= c.deadZone && l > 0f) {
            val k = (l - c.deadZone) / (1f - c.deadZone) / l
            vx = nx * k; vy = ny * k
        }
        vx = (vx * c.sensitivity).coerceIn(-1f, 1f) * (if (c.invertX) -1 else 1)
        vy = (vy * c.sensitivity).coerceIn(-1f, 1f) * (if (c.invertY) -1 else 1)
        setAxis(c.axisPair * 2, (vx * 32767f).roundToInt())
        setAxis(c.axisPair * 2 + 1, (vy * 32767f).roundToInt())
    }

    private fun updateDpad(p: P) {
        val c = p.c
        val dx = p.x - m.px(c); val dy = p.y - m.py(c)
        val d = hypot(dx, dy)
        val now = HashSet<Int>()
        if (d >= 0.2f * m.halfH(c)) {
            val ux = dx / d; val uy = dy / d
            if (uy < -0.38f) now.add(0)
            if (uy > 0.38f) now.add(1)
            if (ux < -0.38f) now.add(2)
            if (ux > 0.38f) now.add(3)
        }
        val prev = dpad[c.id] ?: emptySet()
        for (i in prev - now) release(dpadAction(c, i))
        val added = now - prev
        for (i in added) press(dpadAction(c, i))
        if (added.isNotEmpty()) sink.haptic()
        dpad[c.id] = now
    }
}
