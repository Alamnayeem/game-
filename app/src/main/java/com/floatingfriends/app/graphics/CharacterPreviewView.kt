package com.floatingfriends.app.graphics

import android.content.Context
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import com.floatingfriends.app.character.BirdCharacter
import com.floatingfriends.app.character.ButterflyCharacter
import com.floatingfriends.app.character.CharacterType
import com.floatingfriends.app.character.FloatingCharacter
import com.floatingfriends.app.character.ScreenBounds
import com.floatingfriends.app.data.AppSettings
import kotlin.math.hypot

/**
 * Interactive in-app preview stage on the Home screen.
 * Runs the real Butterfly and Bird state machines inside the preview box
 * so users can tap and watch their animations before starting the overlay service.
 */
class CharacterPreviewView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val spriteCache = SpriteCache(context)
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val drawMatrix = Matrix()
    private val handler = Handler(Looper.getMainLooper())

    private var appSettings = AppSettings()
    private var butterfly: ButterflyCharacter? = null
    private var bird: BirdCharacter? = null
    private var lastFrameMs = 0L
    private var running = false

    private val tickRunnable = object : Runnable {
        override fun run() {
            if (!running) return
            val now = System.currentTimeMillis()
            val dt = if (lastFrameMs == 0L) 0.033f else ((now - lastFrameMs) / 1000f).coerceIn(0.005f, 0.06f)
            lastFrameMs = now
            stepSimulation(dt)
            invalidate()
            handler.postDelayed(this, 33L)
        }
    }

    fun setSettings(settings: AppSettings) {
        this.appSettings = settings
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0) {
            val charSize = (minOf(w, h) * 0.42f).toInt().coerceIn(90, 190)
            if (butterfly == null) {
                butterfly = ButterflyCharacter(
                    id = "preview_butterfly",
                    initialX = w * 0.22f,
                    initialY = h * 0.22f,
                    widthPx = charSize,
                    heightPx = charSize
                )
            }
            if (bird == null) {
                bird = BirdCharacter(
                    id = "preview_bird",
                    initialX = w * 0.56f,
                    initialY = h * 0.52f,
                    widthPx = charSize,
                    heightPx = charSize
                )
            }
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        running = true
        lastFrameMs = 0L
        handler.post(tickRunnable)
    }

    override fun onDetachedFromWindow() {
        running = false
        handler.removeCallbacks(tickRunnable)
        spriteCache.clear()
        super.onDetachedFromWindow()
    }

    private fun stepSimulation(dt: Float) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val bounds = ScreenBounds(8f, 8f, w - 8f, h - 8f)
        val active = mutableListOf<FloatingCharacter>()
        if (appSettings.butterfly.enabled) butterfly?.let { active.add(it) }
        if (appSettings.bird.enabled) bird?.let { active.add(it) }

        butterfly?.takeIf { appSettings.butterfly.enabled }?.update(dt, bounds, active, appSettings.butterfly)
        bird?.takeIf { appSettings.bird.enabled }?.update(dt, bounds, active, appSettings.bird)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            val tx = event.x
            val ty = event.y
            val b = butterfly?.takeIf { appSettings.butterfly.enabled }
            val bd = bird?.takeIf { appSettings.bird.enabled }
            val bDist = b?.let { hypot(tx - (it.x + it.widthPx * 0.5f), ty - (it.y + it.heightPx * 0.5f)) } ?: Float.MAX_VALUE
            val bdDist = bd?.let { hypot(tx - (it.x + it.widthPx * 0.5f), ty - (it.y + it.heightPx * 0.5f)) } ?: Float.MAX_VALUE

            if (bDist < bdDist && b != null && bDist < b.widthPx) {
                b.onSingleTap(appSettings.butterfly)
                performClick()
                return true
            } else if (bd != null && bdDist < bd.widthPx) {
                bd.onSingleTap(appSettings.bird)
                performClick()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean = super.performClick()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (appSettings.butterfly.enabled) {
            butterfly?.let { drawCharacter(canvas, it, appSettings.configFor(CharacterType.BUTTERFLY).opacity) }
        }
        if (appSettings.bird.enabled) {
            bird?.let { drawCharacter(canvas, it, appSettings.configFor(CharacterType.BIRD).opacity) }
        }
    }

    private fun drawCharacter(canvas: Canvas, character: FloatingCharacter, opacity: Float) {
        val spec = character.getCurrentFrameSpec()
        val bmp = spriteCache.getFrame(spec.category, spec.frameIndex) ?: return
        bitmapPaint.alpha = (opacity.coerceIn(0.2f, 1.0f) * 255f).toInt()

        val w = character.widthPx.toFloat()
        val h = character.heightPx.toFloat()
        val bw = bmp.width.toFloat()
        val bh = bmp.height.toFloat()
        val scale = minOf((w * 0.9f) / bw, (h * 0.9f) / bh)
        val sx = scale * spec.scaleX * (if (spec.flipHorizontal) -1f else 1f)
        val sy = scale * spec.scaleY

        drawMatrix.reset()
        drawMatrix.postTranslate(-bw * 0.5f, -bh * 0.5f)
        drawMatrix.postScale(sx, sy)
        drawMatrix.postRotate(spec.rotationDeg)
        drawMatrix.postTranslate(character.x + w * 0.5f, character.y + h * 0.5f)
        canvas.drawBitmap(bmp, drawMatrix, bitmapPaint)
    }
}
