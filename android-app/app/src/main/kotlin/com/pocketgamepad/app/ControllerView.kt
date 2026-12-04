package com.pocketgamepad.app

import android.content.Context
import android.graphics.*
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import com.pocketgamepad.app.input.Metrics
import com.pocketgamepad.app.model.*
import kotlin.math.hypot
import kotlin.math.min

/** Custom-drawn controller surface. Play mode feeds MotionEvents to the engine; edit mode selects and drags controls. */
class ControllerView(ctx: Context) : View(ctx) {
    private var app: AppModel? = null
    var editMode = false
    private var controls: List<ControlSpec> = emptyList()
    private var settings = Settings()
    private var selectedId: String? = null
    var onSelect: ((String?) -> Unit)? = null
    var onDrag: ((String, Float, Float) -> Unit)? = null
    var onDragEnd: (() -> Unit)? = null

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 4f }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; color = Color.WHITE; typeface = Typeface.DEFAULT_BOLD }
    private val dash = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 5f; color = Color.WHITE; pathEffect = DashPathEffect(floatArrayOf(14f, 10f), 0f)
    }
    private val path = Path()
    private var metrics = Metrics()

    private var dragId: String? = null
    private var grabDx = 0f
    private var grabDy = 0f
    private var downX = 0f
    private var downY = 0f
    private var dragging = false

    private val ticker = object : Runnable {
        override fun run() {
            val a = app ?: return
            if (!editMode) { a.engine.tick(SystemClock.uptimeMillis()); if (a.engine.hasActivity()) invalidate() }
            postOnAnimation(this)
        }
    }

    fun attach(model: AppModel) {
        app = model
        keepScreenOn = true
        model.hapticCallback = { if (settings.haptic) performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }
    }

    fun setState(list: List<ControlSpec>, s: Settings, selected: String?) {
        controls = list; settings = s; selectedId = selected
        pushLayout(); invalidate()
    }

    private fun pushLayout() {
        metrics = Metrics(width.toFloat().coerceAtLeast(1f), height.toFloat().coerceAtLeast(1f), settings.margin, settings.sizeScale)
        app?.engine?.setLayout(controls, metrics)
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { super.onSizeChanged(w, h, ow, oh); pushLayout() }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); postOnAnimation(ticker) }
    override fun onDetachedFromWindow() {
        removeCallbacks(ticker); app?.engine?.releaseAll(); app?.hapticCallback = null; super.onDetachedFromWindow()
    }

    // ---- touch --------------------------------------------------------------
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (editMode) return editTouch(e)
        val eng = app?.engine ?: return false
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val i = e.actionIndex
                eng.onDown(e.getPointerId(i), e.getX(i), e.getY(i), e.eventTime)
            }
            MotionEvent.ACTION_MOVE -> for (i in 0 until e.pointerCount) eng.onMove(e.getPointerId(i), e.getX(i), e.getY(i), e.eventTime)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> eng.onUp(e.getPointerId(e.actionIndex), e.eventTime)
            MotionEvent.ACTION_CANCEL -> eng.releaseAll()
        }
        invalidate()
        return true
    }

    private fun editTouch(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val hit = controls.asReversed().firstOrNull { metrics.contains(it, e.x, e.y) }
                onSelect?.invoke(hit?.id)
                dragId = if (hit != null && !hit.locked) hit.id else null
                if (hit != null) { grabDx = e.x - metrics.px(hit); grabDy = e.y - metrics.py(hit) }
                downX = e.x; downY = e.y; dragging = false
            }
            MotionEvent.ACTION_MOVE -> {
                val id = dragId
                if (id != null) {
                    if (!dragging && hypot(e.x - downX, e.y - downY) > 12f) dragging = true
                    if (dragging) onDrag?.invoke(id, metrics.fracX(e.x - grabDx), metrics.fracY(e.y - grabDy))
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { if (dragging) onDragEnd?.invoke(); dragId = null; dragging = false }
        }
        return true
    }

    // ---- drawing ------------------------------------------------------------
    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(0xFF0B0B10.toInt())
        if (editMode) drawGrid(canvas)
        val eng = app?.engine
        for (c in controls) {
            if (!c.visible && !editMode) continue
            val base = if (c.color == 0) Themes.accent(settings.theme) else c.color
            var a = (c.opacity * settings.opacity).coerceIn(0.1f, 1f)
            if (!c.visible) a *= 0.3f
            val pressed = !editMode && eng?.isPressed(c.id) == true
            val cx = metrics.px(c); val cy = metrics.py(c)
            val hw = metrics.halfW(c); val hh = metrics.halfH(c)
            fill.color = base; fill.alpha = (255 * a * if (pressed) 0.9f else 0.28f).toInt()
            stroke.color = base; stroke.alpha = (255 * a).toInt()
            when (c.type) {
                ControlType.BUTTON, ControlType.MOUSEPAD -> {
                    val shape = if (c.type == ControlType.MOUSEPAD) Shape.ROUNDED else c.shape
                    drawShape(canvas, shape, cx, cy, hw, hh)
                    val label = if (c.type == ControlType.MOUSEPAD && c.label.isEmpty()) "MOUSE" else c.label
                    text.textSize = hh * (if (label.length > 3) 0.55f else 0.8f)
                    text.alpha = (255 * a).toInt().coerceAtLeast(120)
                    canvas.drawText(label, cx, cy + text.textSize * 0.35f, text)
                }
                ControlType.STICK -> {
                    canvas.drawOval(cx - hw, cy - hh, cx + hw, cy + hh, fill)
                    canvas.drawOval(cx - hw, cy - hh, cx + hw, cy + hh, stroke)
                    val t = eng?.thumb(c.id)
                    val tx = if (t != null) t.first * hw * min(c.range, 1f) else 0f
                    val ty = if (t != null) t.second * hh * min(c.range, 1f) else 0f
                    fill.alpha = (255 * a * (if (t != null) 0.9f else 0.55f)).toInt()
                    canvas.drawCircle(cx + tx, cy + ty, hh * 0.42f, fill)
                    text.textSize = hh * 0.35f; text.alpha = (255 * a).toInt().coerceAtLeast(120)
                    if (c.label.isNotEmpty()) canvas.drawText(c.label, cx + tx, cy + ty + text.textSize * 0.35f, text)
                }
                ControlType.DPAD -> drawDpad(canvas, c, cx, cy, hh, base, a, eng?.dpadDirs(c.id) ?: emptySet())
            }
            if (editMode && c.id == selectedId) {
                canvas.drawRect(cx - hw - 8, cy - hh - 8, cx + hw + 8, cy + hh + 8, dash)
            }
            if (editMode && c.locked) { text.textSize = 26f; text.alpha = 255; canvas.drawText("🔒", cx + hw - 14, cy - hh + 26, text) }
        }
    }

    private fun drawShape(canvas: Canvas, s: Shape, cx: Float, cy: Float, hw: Float, hh: Float) {
        val r = RectF(cx - hw, cy - hh, cx + hw, cy + hh)
        when (s) {
            Shape.CIRCLE -> { canvas.drawOval(r, fill); canvas.drawOval(r, stroke) }
            Shape.ROUNDED -> { val rad = min(hw, hh) * 0.5f; canvas.drawRoundRect(r, rad, rad, fill); canvas.drawRoundRect(r, rad, rad, stroke) }
            Shape.SQUARE -> { canvas.drawRect(r, fill); canvas.drawRect(r, stroke) }
        }
    }

    private fun drawDpad(canvas: Canvas, c: ControlSpec, cx: Float, cy: Float, r: Float, base: Int, a: Float, dirs: Set<Int>) {
        // 0 up, 1 down, 2 left, 3 right
        val vecs = arrayOf(floatArrayOf(0f, -1f), floatArrayOf(0f, 1f), floatArrayOf(-1f, 0f), floatArrayOf(1f, 0f))
        for (i in 0..3) {
            val (dx, dy) = vecs[i][0] to vecs[i][1]
            val px = -dy; val py = dx // perpendicular
            path.reset()
            path.moveTo(cx + dx * r * 0.25f + px * r * 0.3f, cy + dy * r * 0.25f + py * r * 0.3f)
            path.lineTo(cx + dx * r * 0.25f - px * r * 0.3f, cy + dy * r * 0.25f - py * r * 0.3f)
            path.lineTo(cx + dx * r * 0.95f - px * r * 0.3f, cy + dy * r * 0.95f - py * r * 0.3f)
            path.lineTo(cx + dx * r * 0.95f + px * r * 0.3f, cy + dy * r * 0.95f + py * r * 0.3f)
            path.close()
            fill.color = base; fill.alpha = (255 * a * (if (i in dirs) 0.9f else 0.28f)).toInt()
            stroke.color = base; stroke.alpha = (255 * a).toInt()
            canvas.drawPath(path, fill); canvas.drawPath(path, stroke)
        }
    }

    private fun drawGrid(canvas: Canvas) {
        stroke.color = Color.WHITE; stroke.alpha = 18; stroke.strokeWidth = 2f
        var x = 0f
        while (x < width) { canvas.drawLine(x, 0f, x, height.toFloat(), stroke); x += width / 12f }
        var y = 0f
        while (y < height) { canvas.drawLine(0f, y, width.toFloat(), y, stroke); y += height / 6f }
        stroke.strokeWidth = 4f
    }
}
