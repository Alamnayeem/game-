package com.floatingfriends.app.character

import com.floatingfriends.app.data.CharacterConfig
import kotlin.math.hypot
import kotlin.random.Random

data class ScreenBounds(
    val minX: Float,
    val minY: Float,
    val maxX: Float,
    val maxY: Float
) {
    val width: Float get() = (maxX - minX).coerceAtLeast(100f)
    val height: Float get() = (maxY - minY).coerceAtLeast(100f)
}

enum class SpriteCategory {
    BUTTERFLY_FLAP,
    BIRD_IDLE,
    BIRD_FLY,
    BIRD_WALK,
    BIRD_HOP,
    BIRD_LOOK
}

enum class ParticleKind {
    NONE,
    SPARKLE,
    HEART,
    NOTE
}

data class FrameSpec(
    val category: SpriteCategory,
    val frameIndex: Int,
    val flipHorizontal: Boolean = false,
    val rotationDeg: Float = 0f,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val particleKind: ParticleKind = ParticleKind.NONE,
    val particleProgress: Float = 0f
)

/**
 * Extensible contract for any virtual floating character.
 * Future characters (e.g., Cat, Firefly, Bee) only need to implement this interface
 * and register in CharacterFactory without touching FloatingEngine or OverlayService.
 */
interface FloatingCharacter {
    val id: String
    val type: CharacterType
    var x: Float
    var y: Float
    var vx: Float
    var vy: Float
    var widthPx: Int
    var heightPx: Int
    var state: CharacterState
    var facingRight: Boolean

    fun update(
        dtSeconds: Float,
        bounds: ScreenBounds,
        others: List<FloatingCharacter>,
        config: CharacterConfig
    )

    fun onSingleTap(config: CharacterConfig)
    fun onDoubleTap(bounds: ScreenBounds, config: CharacterConfig)
    fun onLongPressReaction()
    fun onDragStart()
    fun onDragMove(dx: Float, dy: Float, bounds: ScreenBounds)
    fun onDragEnd(bounds: ScreenBounds)
    fun triggerBehaviorAction(action: String, bounds: ScreenBounds)
    fun getCurrentFrameSpec(): FrameSpec
}

abstract class BaseFloatingCharacter(
    override val id: String,
    override val type: CharacterType,
    initialX: Float,
    initialY: Float,
    override var widthPx: Int,
    override var heightPx: Int
) : FloatingCharacter {

    override var x: Float = initialX
    override var y: Float = initialY
    override var vx: Float = 0f
    override var vy: Float = 0f
    override var state: CharacterState = CharacterState.IDLE
    override var facingRight: Boolean = true

    protected var stateTimer: Float = 0f
    protected var stateDuration: Float = 1.5f
    protected var animClock: Float = Random.nextFloat() * 10f
    protected var targetX: Float = initialX
    protected var targetY: Float = initialY

    protected var particleKind: ParticleKind = ParticleKind.NONE
    protected var particleTimer: Float = 0f
    protected val particleDuration: Float = 0.85f

    protected fun emitParticle(kind: ParticleKind) {
        particleKind = kind
        particleTimer = particleDuration
    }

    protected fun tickParticle(dt: Float) {
        if (particleTimer > 0f) {
            particleTimer = (particleTimer - dt).coerceAtLeast(0f)
            if (particleTimer <= 0f) {
                particleKind = ParticleKind.NONE
            }
        }
    }

    protected fun clampToBounds(bounds: ScreenBounds) {
        val maxLeft = (bounds.maxX - widthPx).coerceAtLeast(bounds.minX)
        val maxTop = (bounds.maxY - heightPx).coerceAtLeast(bounds.minY)
        if (x < bounds.minX) {
            x = bounds.minX
            if (vx < 0f) vx = -vx * 0.5f
        } else if (x > maxLeft) {
            x = maxLeft
            if (vx > 0f) vx = -vx * 0.5f
        }
        if (y < bounds.minY) {
            y = bounds.minY
            if (vy < 0f) vy = -vy * 0.5f
        } else if (y > maxTop) {
            y = maxTop
            if (vy > 0f) vy = -vy * 0.5f
        }
    }

    protected fun computeSeparation(others: List<FloatingCharacter>): Pair<Float, Float> {
        var pushX = 0f
        var pushY = 0f
        val myCx = x + widthPx * 0.5f
        val myCy = y + heightPx * 0.5f
        val minDist = (widthPx * 1.15f).coerceAtLeast(110f)

        for (other in others) {
            if (other.id == id) continue
            val oCx = other.x + other.widthPx * 0.5f
            val oCy = other.y + other.heightPx * 0.5f
            val dx = myCx - oCx
            val dy = myCy - oCy
            val dist = hypot(dx, dy)
            if (dist > 0.5f && dist < minDist) {
                val strength = ((minDist - dist) / minDist) * 140f
                pushX += (dx / dist) * strength
                pushY += (dy / dist) * strength
            } else if (dist <= 0.5f) {
                pushX += 60f
                pushY -= 40f
            }
        }
        return pushX to pushY
    }

    override fun onDragStart() {
        state = CharacterState.DRAGGING
        vx = 0f
        vy = 0f
        stateTimer = 0f
    }

    override fun onDragMove(dx: Float, dy: Float, bounds: ScreenBounds) {
        x += dx
        y += dy
        if (dx > 1.5f) facingRight = true
        else if (dx < -1.5f) facingRight = false
        clampToBounds(bounds)
    }

    override fun onDragEnd(bounds: ScreenBounds) {
        clampToBounds(bounds)
        state = CharacterState.HOVER
        stateTimer = 0f
        stateDuration = 0.6f
    }

    protected fun randomBetween(min: Float, max: Float): Float =
        min + Random.nextFloat() * (max - min)
}
