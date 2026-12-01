package com.floatingfriends.app.graphics

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import com.floatingfriends.app.character.FloatingCharacter
import com.floatingfriends.app.character.ParticleKind
import com.floatingfriends.app.data.CharacterConfig
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Lightweight transparent overlay View bound to a single FloatingCharacter.
 * Each character owns its own compact WindowManager window so touch events
 * outside this View's bounds pass directly through to underlying apps.
 */
@SuppressLint("ViewConstructor")
class FloatingCharacterView(
    context: Context,
    val character: FloatingCharacter,
    private val spriteCache: SpriteCache,
    private var config: CharacterConfig,
    private val listener: InteractionListener
) : View(context) {

    interface InteractionListener {
        fun onSingleTap(view: FloatingCharacterView)
        fun onDoubleTap(view: FloatingCharacterView)
        fun onLongPress(view: FloatingCharacterView)
        fun onDragStart(view: FloatingCharacterView)
        fun onDragDelta(view: FloatingCharacterView, dx: Float, dy: Float)
        fun onDragEnd(view: FloatingCharacterView)
    }

    // Pre-allocated drawing objects (zero per-frame allocations)
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val particlePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val drawMatrix = Matrix()
    private val heartPath = Path()

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private var lastRawX = 0f
    private var lastRawY = 0f
    private var startRawX = 0f
    private var startRawY = 0f
    private var isDragging = false

    private val gestureDetector = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean = true

            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                if (!isDragging && config.tapReactionEnabled) {
                    listener.onSingleTap(this@FloatingCharacterView)
                }
                return true
            }

            override fun onDoubleTap(e: MotionEvent): Boolean {
                if (!isDragging && config.doubleTapReactionEnabled) {
                    listener.onDoubleTap(this@FloatingCharacterView)
                }
                return true
            }

            override fun onLongPress(e: MotionEvent) {
                if (!isDragging && config.longPressMenuEnabled) {
                    listener.onLongPress(this@FloatingCharacterView)
                }
            }
        }
    )

    init {
        setBackgroundColor(Color.TRANSPARENT)
        isClickable = true
        isFocusable = false
    }

    fun updateConfig(newConfig: CharacterConfig) {
        this.config = newConfig
        bitmapPaint.alpha = (newConfig.opacity.coerceIn(0.2f, 1.0f) * 255f).toInt()
        invalidate()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        gestureDetector.onTouchEvent(event)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startRawX = event.rawX
                startRawY = event.rawY
                lastRawX = event.rawX
                lastRawY = event.rawY
                isDragging = false
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (!config.dragEnabled) return true
                val totalDx = event.rawX - startRawX
                val totalDy = event.rawY - startRawY
                if (!isDragging && (abs(totalDx) > touchSlop || abs(totalDy) > touchSlop)) {
                    isDragging = true
                    listener.onDragStart(this)
                }
                if (isDragging) {
                    val dx = event.rawX - lastRawX
                    val dy = event.rawY - lastRawY
                    lastRawX = event.rawX
                    lastRawY = event.rawY
                    listener.onDragDelta(this, dx, dy)
                }
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (isDragging) {
                    isDragging = false
                    listener.onDragEnd(this)
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val spec = character.getCurrentFrameSpec()
        val bitmap = spriteCache.getFrame(spec.category, spec.frameIndex) ?: return

        bitmapPaint.alpha = (config.opacity.coerceIn(0.2f, 1.0f) * 255f).toInt()

        val bw = bitmap.width.toFloat()
        val bh = bitmap.height.toFloat()
        val baseScaleX = (w * 0.88f) / bw
        val baseScaleY = (h * 0.88f) / bh
        val fitScale = minOf(baseScaleX, baseScaleY)

        val sx = fitScale * spec.scaleX * (if (spec.flipHorizontal) -1f else 1f)
        val sy = fitScale * spec.scaleY

        drawMatrix.reset()
        drawMatrix.postTranslate(-bw * 0.5f, -bh * 0.5f)
        drawMatrix.postScale(sx, sy)
        drawMatrix.postRotate(spec.rotationDeg)
        drawMatrix.postTranslate(w * 0.5f, h * 0.54f)

        canvas.drawBitmap(bitmap, drawMatrix, bitmapPaint)

        if (spec.particleKind != ParticleKind.NONE) {
            drawReactionParticle(canvas, w, h, spec.particleKind, spec.particleProgress)
        }
    }

    private fun drawReactionParticle(
        canvas: Canvas,
        w: Float,
        h: Float,
        kind: ParticleKind,
        progress: Float
    ) {
        val t = progress.coerceIn(0f, 1f)
        val alpha = ((1f - t) * 255f).toInt().coerceIn(0, 255)
        val cx = w * 0.5f
        val topY = h * 0.24f - t * (h * 0.20f)

        when (kind) {
            ParticleKind.SPARKLE -> {
                particlePaint.style = Paint.Style.FILL
                particlePaint.color = Color.argb(alpha, 251, 191, 36)
                for (i in 0 until 5) {
                    val angle = (i / 5f) * 6.283f + t * 1.4f
                    val dist = (w * 0.14f) + t * (w * 0.18f)
                    val px = cx + cos(angle) * dist
                    val py = h * 0.35f + sin(angle) * dist * 0.7f - t * 14f
                    canvas.drawCircle(px, py, (1f - t * 0.5f) * (w * 0.032f), particlePaint)
                }
            }
            ParticleKind.HEART -> {
                particlePaint.style = Paint.Style.FILL
                particlePaint.color = Color.argb(alpha, 244, 63, 94)
                val r = w * 0.065f
                heartPath.reset()
                heartPath.moveTo(cx, topY + r * 1.3f)
                heartPath.cubicTo(cx - r * 1.6f, topY + r * 0.2f, cx - r * 1.1f, topY - r * 1.1f, cx, topY - r * 0.2f)
                heartPath.cubicTo(cx + r * 1.1f, topY - r * 1.1f, cx + r * 1.6f, topY + r * 0.2f, cx, topY + r * 1.3f)
                canvas.drawPath(heartPath, particlePaint)
            }
            ParticleKind.NOTE -> {
                particlePaint.style = Paint.Style.FILL
                particlePaint.color = Color.argb(alpha, 14, 165, 233)
                val r = w * 0.042f
                val nx = cx + sin(t * 5f) * (w * 0.06f)
                canvas.drawCircle(nx, topY, r, particlePaint)
                particlePaint.strokeWidth = r * 0.55f
                canvas.drawLine(nx + r * 0.7f, topY, nx + r * 0.7f, topY - r * 2.6f, particlePaint)
                canvas.drawLine(nx + r * 0.7f, topY - r * 2.6f, nx + r * 2.1f, topY - r * 2.1f, particlePaint)
            }
            ParticleKind.NONE -> Unit
        }
    }
}
