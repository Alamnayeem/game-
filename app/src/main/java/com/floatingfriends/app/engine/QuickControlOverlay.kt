package com.floatingfriends.app.engine

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Optional compact movable floating quick-control button.
 * Allows Pause/Resume, Hide/Show, and Stop All from anywhere without obstructing phone usage.
 */
class QuickControlOverlay(
    private val context: Context,
    private val windowManager: WindowManager,
    private val callbacks: Callbacks
) {
    interface Callbacks {
        fun onTogglePause()
        fun onToggleHide()
        fun onStopAll()
        fun onOpenApp()
    }

    private var rootView: LinearLayout? = null
    private var menuColumn: LinearLayout? = null
    private var toggleButton: TextView? = null
    private var pauseItem: TextView? = null
    private var hideItem: TextView? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var expanded = false

    private val density = context.resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    @SuppressLint("ClickableViewAccessibility")
    fun show(paused: Boolean, hidden: Boolean) {
        if (rootView != null) {
            updateState(paused, hidden)
            return
        }

        val pad = (10 * density).roundToInt()
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.END
        }

        val pill = TextView(context).apply {
            text = "FF"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            gravity = Gravity.CENTER
            val size = (42 * density).roundToInt()
            minWidth = size
            minHeight = size
            background = GradientDrawable().apply {
                setColor(Color.argb(225, 30, 64, 175))
                cornerRadius = 21 * density
                setStroke((1.5f * density).roundToInt(), Color.argb(140, 255, 255, 255))
            }
            elevation = 8 * density
        }

        val menu = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                setColor(Color.argb(242, 15, 23, 42))
                cornerRadius = 14 * density
                setStroke((1 * density).roundToInt(), Color.argb(64, 255, 255, 255))
            }
            elevation = 10 * density
        }

        fun makeAction(label: String, color: Int = Color.WHITE, onClick: () -> Unit): TextView {
            return TextView(context).apply {
                text = label
                setTextColor(color)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setPadding(pad, (7 * density).roundToInt(), pad, (7 * density).roundToInt())
                setOnClickListener {
                    expanded = false
                    menu.visibility = View.GONE
                    onClick()
                }
            }
        }

        val pauseBtn = makeAction(if (paused) "Resume" else "Pause") { callbacks.onTogglePause() }
        val hideBtn = makeAction(if (hidden) "Show Friends" else "Hide Friends") { callbacks.onToggleHide() }
        val appBtn = makeAction("Open App") { callbacks.onOpenApp() }
        val stopBtn = makeAction("Stop All", Color.rgb(248, 113, 113)) { callbacks.onStopAll() }

        menu.addView(pauseBtn)
        menu.addView(hideBtn)
        menu.addView(appBtn)
        menu.addView(stopBtn)

        container.addView(pill)
        container.addView(menu)

        val screenW = context.resources.displayMetrics.widthPixels
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (screenW - 58 * density).roundToInt().coerceAtLeast(0)
            y = (220 * density).roundToInt()
        }

        var startRawX = 0f
        var startRawY = 0f
        var startX = 0
        var startY = 0
        var dragging = false

        pill.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startRawX = event.rawX
                    startRawY = event.rawY
                    startX = params.x
                    startY = params.y
                    dragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - startRawX
                    val dy = event.rawY - startRawY
                    if (!dragging && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                        dragging = true
                    }
                    if (dragging) {
                        params.x = (startX + dx).roundToInt().coerceAtLeast(0)
                        params.y = (startY + dy).roundToInt().coerceAtLeast(0)
                        if (container.isAttachedToWindow) {
                            try {
                                windowManager.updateViewLayout(container, params)
                            } catch (_: Exception) {
                            }
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!dragging) {
                        expanded = !expanded
                        menu.visibility = if (expanded) View.VISIBLE else View.GONE
                    }
                    true
                }
                else -> false
            }
        }

        try {
            windowManager.addView(container, params)
            rootView = container
            menuColumn = menu
            toggleButton = pill
            pauseItem = pauseBtn
            hideItem = hideBtn
            layoutParams = params
        } catch (_: Exception) {
        }
    }

    fun updateState(paused: Boolean, hidden: Boolean) {
        pauseItem?.text = if (paused) "Resume" else "Pause"
        hideItem?.text = if (hidden) "Show Friends" else "Hide Friends"
        toggleButton?.alpha = if (paused || hidden) 0.72f else 1.0f
    }

    fun hide() {
        rootView?.let { v ->
            try {
                windowManager.removeViewImmediate(v)
            } catch (_: Exception) {
            }
        }
        rootView = null
        menuColumn = null
        toggleButton = null
        pauseItem = null
        hideItem = null
        layoutParams = null
        expanded = false
    }
}
