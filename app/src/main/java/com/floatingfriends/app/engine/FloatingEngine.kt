package com.floatingfriends.app.engine

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.floatingfriends.app.character.CharacterFactory
import com.floatingfriends.app.character.CharacterType
import com.floatingfriends.app.character.FloatingCharacter
import com.floatingfriends.app.character.ScreenBounds
import com.floatingfriends.app.data.AppSettings
import com.floatingfriends.app.data.OverlayRunState
import com.floatingfriends.app.data.OverlayStatus
import com.floatingfriends.app.data.PreferencesRepository
import com.floatingfriends.app.graphics.FloatingCharacterView
import com.floatingfriends.app.graphics.SpriteCache
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Coordinates all floating overlay characters, display bounds, frame scheduling,
 * touch interactions, and WindowManager lifecycle.
 */
class FloatingEngine(
    private val context: Context,
    private val windowManager: WindowManager,
    private val onOpenAppRequested: () -> Unit,
    private val onToggleCharacterTypeRequested: (CharacterType, Boolean) -> Unit
) {

    private data class CharacterSlot(
        val character: FloatingCharacter,
        val view: FloatingCharacterView,
        val params: WindowManager.LayoutParams
    )

    private val handler = Handler(Looper.getMainLooper())
    private val spriteCache = SpriteCache(context)
    private val slots = mutableListOf<CharacterSlot>()
    private val allCharacters = mutableListOf<FloatingCharacter>()

    private var currentSettings = AppSettings()
    private var bounds = computeScreenBounds()
    private var contextMenuView: View? = null

    var isPaused: Boolean = false
        private set
    var isHidden: Boolean = false
        private set
    var isScreenOff: Boolean = false
        private set

    private var loopRunning = false
    private var lastTickMs = 0L

    private val frameRunnable = object : Runnable {
        override fun run() {
            if (!loopRunning) return
            val now = System.currentTimeMillis()
            val dt = if (lastTickMs == 0L) 0.033f else ((now - lastTickMs) / 1000f).coerceIn(0.004f, 0.08f)
            lastTickMs = now

            if (!isPaused && !isScreenOff && !isHidden) {
                stepFrame(dt)
            }

            val targetFps = currentSettings.powerMode.targetFps.coerceIn(12, 60)
            val delayMs = (1000L / targetFps).coerceAtLeast(16L)
            handler.postDelayed(this, delayMs)
        }
    }

    fun start(settings: AppSettings) {
        currentSettings = settings
        bounds = computeScreenBounds()
        rebuildSlots(settings)
        if (!loopRunning) {
            loopRunning = true
            lastTickMs = 0L
            handler.post(frameRunnable)
        }
        publishStatus()
    }

    fun applySettings(settings: AppSettings) {
        val old = currentSettings
        currentSettings = settings

        val structureChanged =
            old.butterfly.enabled != settings.butterfly.enabled ||
                old.butterfly.instanceCount != settings.butterfly.instanceCount ||
                old.butterfly.sizeScale != settings.butterfly.sizeScale ||
                old.bird.enabled != settings.bird.enabled ||
                old.bird.instanceCount != settings.bird.instanceCount ||
                old.bird.sizeScale != settings.bird.sizeScale

        if (structureChanged) {
            rebuildSlots(settings)
        } else {
            for (slot in slots) {
                slot.view.updateConfig(settings.configFor(slot.character.type))
            }
        }
        publishStatus()
    }

    fun refreshDisplayBounds() {
        bounds = computeScreenBounds()
        for (slot in slots) {
            val maxX = (bounds.maxX - slot.character.widthPx).coerceAtLeast(bounds.minX)
            val maxY = (bounds.maxY - slot.character.heightPx).coerceAtLeast(bounds.minY)
            slot.character.x = slot.character.x.coerceIn(bounds.minX, maxX)
            slot.character.y = slot.character.y.coerceIn(bounds.minY, maxY)
            slot.params.x = slot.character.x.roundToInt()
            slot.params.y = slot.character.y.roundToInt()
            safeUpdateView(slot.view, slot.params)
        }
    }

    fun setPaused(paused: Boolean) {
        isPaused = paused
        lastTickMs = 0L
        publishStatus()
    }

    fun setHidden(hidden: Boolean) {
        isHidden = hidden
        dismissContextMenu()
        val visibility = if (hidden) View.GONE else View.VISIBLE
        for (slot in slots) {
            slot.view.visibility = visibility
        }
        publishStatus()
    }

    fun onScreenOff() {
        isScreenOff = true
        dismissContextMenu()
    }

    fun onScreenOn() {
        isScreenOff = false
        lastTickMs = 0L
    }

    fun stopAndCleanup() {
        loopRunning = false
        handler.removeCallbacksAndMessages(null)
        dismissContextMenu()
        clearAllSlots()
        spriteCache.clear()
        PreferencesRepository.publishOverlayStatus(OverlayStatus(runState = OverlayRunState.STOPPED))
    }

    private fun rebuildSlots(settings: AppSettings) {
        dismissContextMenu()
        clearAllSlots()

        spawnForType(CharacterType.BUTTERFLY, settings)
        spawnForType(CharacterType.BIRD, settings)

        if (isHidden) {
            slots.forEach { it.view.visibility = View.GONE }
        }
    }

    private fun spawnForType(type: CharacterType, settings: AppSettings) {
        val cfg = settings.configFor(type)
        if (!cfg.enabled) return

        val density = context.resources.displayMetrics.density
        val sizePx = (type.baseSizeDp * density * cfg.sizeScale).roundToInt().coerceIn(84, 420)
        val maxX = (bounds.maxX - sizePx).coerceAtLeast(bounds.minX + 10f)
        val maxY = (bounds.maxY - sizePx).coerceAtLeast(bounds.minY + 10f)

        for (i in 0 until cfg.instanceCount.coerceIn(1, 5)) {
            val initX = bounds.minX + Random.nextFloat() * (maxX - bounds.minX)
            val initY = bounds.minY + Random.nextFloat() * (maxY - bounds.minY)
            val character = CharacterFactory.create(
                type = type,
                id = "${type.prefKey}_$i",
                initialX = initX,
                initialY = initY,
                widthPx = sizePx,
                heightPx = sizePx
            )

            val params = WindowManager.LayoutParams(
                sizePx,
                sizePx,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = initX.roundToInt()
                y = initY.roundToInt()
            }

            val view = FloatingCharacterView(
                context = context,
                character = character,
                spriteCache = spriteCache,
                config = cfg,
                listener = viewInteractionListener
            )

            try {
                windowManager.addView(view, params)
                slots.add(CharacterSlot(character, view, params))
                allCharacters.add(character)
            } catch (_: Exception) {
                // Ignore if overlay permission was revoked mid-session
            }
        }
    }

    private fun clearAllSlots() {
        for (slot in slots) {
            try {
                windowManager.removeViewImmediate(slot.view)
            } catch (_: Exception) {
            }
        }
        slots.clear()
        allCharacters.clear()
    }

    private fun stepFrame(dt: Float) {
        for (slot in slots) {
            val cfg = currentSettings.configFor(slot.character.type)
            slot.character.update(dt, bounds, allCharacters, cfg)
            val nx = slot.character.x.roundToInt()
            val ny = slot.character.y.roundToInt()
            if (slot.params.x != nx || slot.params.y != ny) {
                slot.params.x = nx
                slot.params.y = ny
                safeUpdateView(slot.view, slot.params)
            }
            slot.view.invalidate()
        }
    }

    private fun safeUpdateView(view: View, params: WindowManager.LayoutParams) {
        if (view.isAttachedToWindow) {
            try {
                windowManager.updateViewLayout(view, params)
            } catch (_: Exception) {
            }
        }
    }

    private val viewInteractionListener = object : FloatingCharacterView.InteractionListener {
        override fun onSingleTap(view: FloatingCharacterView) {
            dismissContextMenu()
            val cfg = currentSettings.configFor(view.character.type)
            view.character.onSingleTap(cfg)
            view.invalidate()
        }

        override fun onDoubleTap(view: FloatingCharacterView) {
            dismissContextMenu()
            val cfg = currentSettings.configFor(view.character.type)
            view.character.onDoubleTap(bounds, cfg)
            view.invalidate()
        }

        override fun onLongPress(view: FloatingCharacterView) {
            view.character.onLongPressReaction()
            showContextMenu(view)
        }

        override fun onDragStart(view: FloatingCharacterView) {
            dismissContextMenu()
            view.character.onDragStart()
        }

        override fun onDragDelta(view: FloatingCharacterView, dx: Float, dy: Float) {
            val slot = slots.firstOrNull { it.view === view } ?: return
            slot.character.onDragMove(dx, dy, bounds)
            slot.params.x = slot.character.x.roundToInt()
            slot.params.y = slot.character.y.roundToInt()
            safeUpdateView(slot.view, slot.params)
            slot.view.invalidate()
        }

        override fun onDragEnd(view: FloatingCharacterView) {
            view.character.onDragEnd(bounds)
            view.invalidate()
        }
    }

    private fun showContextMenu(anchorView: FloatingCharacterView) {
        dismissContextMenu()
        val char = anchorView.character
        val density = context.resources.displayMetrics.density
        val pad = (10 * density).roundToInt()

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                setColor(Color.argb(242, 22, 27, 38))
                cornerRadius = 16 * density
                setStroke((1 * density).roundToInt(), Color.argb(70, 255, 255, 255))
            }
            elevation = 12 * density
        }

        val title = TextView(context).apply {
            text = char.type.displayName
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(pad / 2, 0, pad / 2, pad / 2)
        }
        container.addView(title)

        fun addMenuItem(label: String, onClick: () -> Unit) {
            val item = TextView(context).apply {
                text = label
                setTextColor(Color.argb(235, 226, 232, 240))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setPadding(pad, (8 * density).roundToInt(), pad, (8 * density).roundToInt())
                setOnClickListener {
                    dismissContextMenu()
                    onClick()
                }
            }
            container.addView(item)
        }

        if (char.type == CharacterType.BUTTERFLY) {
            addMenuItem("Flutter & Surprise") { char.triggerBehaviorAction("surprise", bounds) }
            addMenuItem("Land & Rest") { char.triggerBehaviorAction("land", bounds) }
            addMenuItem("Take Off") { char.triggerBehaviorAction("fly", bounds) }
        } else {
            addMenuItem("Playful Hop") { char.triggerBehaviorAction("hop", bounds) }
            addMenuItem("Perch & Look") { char.triggerBehaviorAction("land", bounds) }
            addMenuItem("Fly Away") { char.triggerBehaviorAction("fly", bounds) }
        }
        addMenuItem("Hide ${char.type.displayName}") {
            onToggleCharacterTypeRequested(char.type, false)
        }
        addMenuItem("Open Floating Friends") { onOpenAppRequested() }
        addMenuItem("Close Menu") { }

        val menuParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            val desiredX = char.x.roundToInt() + char.widthPx / 2
            val desiredY = char.y.roundToInt() - (40 * density).roundToInt()
            x = desiredX.coerceIn(bounds.minX.roundToInt(), (bounds.maxX - 180 * density).roundToInt().coerceAtLeast(bounds.minX.roundToInt()))
            y = desiredY.coerceIn(bounds.minY.roundToInt(), (bounds.maxY - 220 * density).roundToInt().coerceAtLeast(bounds.minY.roundToInt()))
        }

        try {
            windowManager.addView(container, menuParams)
            contextMenuView = container
        } catch (_: Exception) {
        }
    }

    private fun dismissContextMenu() {
        contextMenuView?.let { v ->
            try {
                windowManager.removeViewImmediate(v)
            } catch (_: Exception) {
            }
        }
        contextMenuView = null
    }

    private fun computeScreenBounds(): ScreenBounds {
        val metrics = windowManager.currentWindowMetrics
        val insets = metrics.windowInsets.getInsetsIgnoringVisibility(
            WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
        )
        val rect = metrics.bounds
        return ScreenBounds(
            minX = insets.left.toFloat(),
            minY = insets.top.toFloat(),
            maxX = (rect.width() - insets.right).toFloat(),
            maxY = (rect.height() - insets.bottom).toFloat()
        )
    }

    private fun publishStatus() {
        val runState = when {
            !loopRunning -> OverlayRunState.STOPPED
            isPaused -> OverlayRunState.PAUSED
            else -> OverlayRunState.RUNNING
        }
        PreferencesRepository.publishOverlayStatus(
            OverlayStatus(
                runState = runState,
                hidden = isHidden,
                activeButterflyCount = slots.count { it.character.type == CharacterType.BUTTERFLY },
                activeBirdCount = slots.count { it.character.type == CharacterType.BIRD }
            )
        )
    }
}
