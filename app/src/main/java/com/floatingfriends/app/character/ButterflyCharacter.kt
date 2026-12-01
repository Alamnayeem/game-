package com.floatingfriends.app.character

import com.floatingfriends.app.data.CharacterConfig
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/**
 * Butterfly behavior engine:
 * - Graceful sinusoidal flutter flight with smooth acceleration/deceleration
 * - Hovering in mid-air with brisk wingbeats
 * - Landing on safe screen edges or floating perches, resting with slow wing flaps
 * - Sudden surprise darting away on double-tap or startle
 */
class ButterflyCharacter(
    id: String,
    initialX: Float,
    initialY: Float,
    widthPx: Int,
    heightPx: Int
) : BaseFloatingCharacter(id, CharacterType.BUTTERFLY, initialX, initialY, widthPx, heightPx) {

    private var flutterPhase = Random.nextFloat() * 6.28f
    private var spinAngle = 0f
    private var wingRateMultiplier = 1.0f
    private var perchLeftEdge = true

    init {
        state = CharacterState.FLY
        stateDuration = randomBetween(2.6f, 4.8f)
    }

    override fun update(
        dtSeconds: Float,
        bounds: ScreenBounds,
        others: List<FloatingCharacter>,
        config: CharacterConfig
    ) {
        val dt = dtSeconds.coerceIn(0.001f, 0.08f)
        tickParticle(dt)

        val speedScale = config.moveSpeed * config.movementMode.speedMultiplier
        val animScale = config.animSpeed

        // Update wing animation speed based on state
        wingRateMultiplier = when (state) {
            CharacterState.REST -> 0.35f
            CharacterState.IDLE -> 0.55f
            CharacterState.HOVER -> 1.15f
            CharacterState.FLY -> 1.30f
            CharacterState.TAKEOFF, CharacterState.SURPRISE -> 1.95f
            CharacterState.TOUCH_REACT -> 1.75f
            CharacterState.DRAGGING -> 1.45f
            else -> 1.0f
        }
        animClock += dt * 11.5f * animScale * wingRateMultiplier
        flutterPhase += dt * 4.5f

        if (state == CharacterState.DRAGGING) {
            spinAngle *= 0.85f
            return
        }

        stateTimer += dt

        when (state) {
            CharacterState.IDLE, CharacterState.REST -> {
                vx *= 0.88f
                vy *= 0.88f
                // Subtle gentle drift when hovering-idle, stationary when resting on edge
                if (state == CharacterState.IDLE) {
                    y += sin(flutterPhase) * 8f * dt
                }
                if (stateTimer >= stateDuration) {
                    enterTakeoff(bounds)
                }
            }

            CharacterState.HOVER -> {
                vx *= 0.90f
                vy *= 0.90f
                y += sin(flutterPhase * 1.4f) * 18f * dt
                x += cos(flutterPhase * 0.9f) * 10f * dt
                if (stateTimer >= stateDuration) {
                    pickNextAirState(bounds, config)
                }
            }

            CharacterState.TAKEOFF -> {
                val liftSpeed = -210f * speedScale
                vy += (liftSpeed - vy) * (dt * 4.5f)
                val sideDir = if (perchLeftEdge) 1f else -1f
                vx += (sideDir * 110f * speedScale - vx) * (dt * 3.5f)
                x += vx * dt
                y += vy * dt
                if (stateTimer >= stateDuration) {
                    pickFlightTarget(bounds)
                    state = CharacterState.FLY
                    stateTimer = 0f
                    stateDuration = randomBetween(2.8f, 5.5f)
                }
            }

            CharacterState.FLY -> {
                steerTowardTarget(dt, bounds, others, baseSpeed = 165f * speedScale)
                // Add organic butterfly flutter wave perpendicular to travel
                y += sin(flutterPhase * 1.7f) * 28f * dt

                val dist = hypot(targetX - x, targetY - y)
                if (dist < 42f || stateTimer >= stateDuration) {
                    pickNextAirState(bounds, config)
                }
            }

            CharacterState.LANDING -> {
                steerTowardTarget(dt, bounds, emptyList(), baseSpeed = 125f * speedScale)
                val dist = hypot(targetX - x, targetY - y)
                if (dist < 24f || stateTimer >= stateDuration) {
                    vx = 0f
                    vy = 0f
                    state = CharacterState.REST
                    stateTimer = 0f
                    stateDuration = randomBetween(2.4f, 5.2f) * config.movementMode.restFrequency
                }
            }

            CharacterState.SURPRISE -> {
                steerTowardTarget(dt, bounds, others, baseSpeed = 340f * speedScale)
                if (stateTimer >= stateDuration) {
                    state = CharacterState.HOVER
                    stateTimer = 0f
                    stateDuration = randomBetween(0.9f, 1.6f)
                }
            }

            CharacterState.TOUCH_REACT -> {
                vx *= 0.92f
                vy *= 0.92f
                y -= 26f * dt
                spinAngle = sin((stateTimer / stateDuration) * Math.PI.toFloat() * 2f) * 24f
                if (stateTimer >= stateDuration) {
                    spinAngle = 0f
                    pickFlightTarget(bounds)
                    state = CharacterState.FLY
                    stateTimer = 0f
                    stateDuration = randomBetween(2.4f, 4.4f)
                }
            }

            else -> {
                state = CharacterState.HOVER
                stateTimer = 0f
                stateDuration = 1.0f
            }
        }

        if (vx > 8f) facingRight = true
        else if (vx < -8f) facingRight = false

        clampToBounds(bounds)
    }

    private fun steerTowardTarget(
        dt: Float,
        bounds: ScreenBounds,
        others: List<FloatingCharacter>,
        baseSpeed: Float
    ) {
        val dx = targetX - x
        val dy = targetY - y
        val dist = hypot(dx, dy).coerceAtLeast(1f)
        // Smooth ease-in/out near target
        val arriveFactor = (dist / 120f).coerceIn(0.35f, 1.0f)
        val desiredVx = (dx / dist) * baseSpeed * arriveFactor
        val desiredVy = (dy / dist) * baseSpeed * arriveFactor

        val (sepX, sepY) = computeSeparation(others)

        val accel = 3.2f * dt
        vx += (desiredVx + sepX - vx) * accel
        vy += (desiredVy + sepY - vy) * accel

        x += vx * dt
        y += vy * dt
    }

    private fun pickNextAirState(bounds: ScreenBounds, config: CharacterConfig) {
        val roll = Random.nextFloat()
        val perchBias = 0.25f * config.movementMode.restFrequency
        stateTimer = 0f
        when {
            roll < perchBias -> {
                pickLandingTarget(bounds)
                state = CharacterState.LANDING
                stateDuration = 4.5f
            }
            roll < perchBias + 0.26f -> {
                state = CharacterState.HOVER
                stateDuration = randomBetween(1.1f, 2.5f)
            }
            roll < perchBias + 0.38f -> {
                state = CharacterState.IDLE
                stateDuration = randomBetween(1.2f, 2.4f)
            }
            else -> {
                pickFlightTarget(bounds)
                state = CharacterState.FLY
                stateDuration = randomBetween(2.5f, 5.2f)
            }
        }
    }

    private fun enterTakeoff(bounds: ScreenBounds) {
        perchLeftEdge = x < (bounds.minX + bounds.width * 0.5f)
        state = CharacterState.TAKEOFF
        stateTimer = 0f
        stateDuration = 0.55f
    }

    private fun pickFlightTarget(bounds: ScreenBounds) {
        val maxLeft = (bounds.maxX - widthPx).coerceAtLeast(bounds.minX + 10f)
        val maxTop = (bounds.maxY - heightPx).coerceAtLeast(bounds.minY + 10f)
        targetX = randomBetween(bounds.minX + 16f, maxLeft - 16f)
        targetY = randomBetween(bounds.minY + 24f, maxTop - 24f)
    }

    private fun pickLandingTarget(bounds: ScreenBounds) {
        val maxLeft = (bounds.maxX - widthPx).coerceAtLeast(bounds.minX + 10f)
        val maxTop = (bounds.maxY - heightPx).coerceAtLeast(bounds.minY + 10f)
        // Land gracefully on left edge, right edge, or upper-middle safe ledge
        when (Random.nextInt(3)) {
            0 -> {
                perchLeftEdge = true
                targetX = bounds.minX + 6f
                targetY = randomBetween(bounds.minY + 80f, maxTop - 120f)
            }
            1 -> {
                perchLeftEdge = false
                targetX = maxLeft - 6f
                targetY = randomBetween(bounds.minY + 80f, maxTop - 120f)
            }
            else -> {
                targetX = randomBetween(bounds.minX + 60f, maxLeft - 60f)
                targetY = maxTop - randomBetween(20f, 90f)
            }
        }
    }

    override fun onSingleTap(config: CharacterConfig) {
        if (!config.tapReactionEnabled) return
        emitParticle(ParticleKind.SPARKLE)
        state = CharacterState.TOUCH_REACT
        stateTimer = 0f
        stateDuration = 0.75f
    }

    override fun onDoubleTap(bounds: ScreenBounds, config: CharacterConfig) {
        if (!config.doubleTapReactionEnabled) return
        emitParticle(ParticleKind.HEART)
        // Startle / Surprise dart to opposite quadrant of screen
        val midX = bounds.minX + bounds.width * 0.5f
        val midY = bounds.minY + bounds.height * 0.5f
        val maxLeft = (bounds.maxX - widthPx).coerceAtLeast(bounds.minX + 10f)
        val maxTop = (bounds.maxY - heightPx).coerceAtLeast(bounds.minY + 10f)
        targetX = if (x < midX) randomBetween(midX, maxLeft - 20f) else randomBetween(bounds.minX + 20f, midX)
        targetY = if (y < midY) randomBetween(midY, maxTop - 30f) else randomBetween(bounds.minY + 30f, midY)
        state = CharacterState.SURPRISE
        stateTimer = 0f
        stateDuration = 1.1f
    }

    override fun onLongPressReaction() {
        emitParticle(ParticleKind.SPARKLE)
        state = CharacterState.HOVER
        stateTimer = 0f
        stateDuration = 2.0f
    }

    override fun triggerBehaviorAction(action: String, bounds: ScreenBounds) {
        when (action) {
            "surprise" -> {
                emitParticle(ParticleKind.SPARKLE)
                pickFlightTarget(bounds)
                state = CharacterState.SURPRISE
                stateTimer = 0f
                stateDuration = 1.1f
            }
            "land" -> {
                pickLandingTarget(bounds)
                state = CharacterState.LANDING
                stateTimer = 0f
                stateDuration = 3.5f
            }
            "fly" -> {
                enterTakeoff(bounds)
            }
        }
    }

    override fun getCurrentFrameSpec(): FrameSpec {
        val frameIdx = (animClock.toInt() % 8 + 8) % 8
        val bankingDeg = when (state) {
            CharacterState.DRAGGING -> (sin(flutterPhase * 2f) * 8f)
            CharacterState.TOUCH_REACT -> spinAngle
            CharacterState.REST -> if (perchLeftEdge) 12f else -12f
            else -> {
                val angle = (atan2(vy.toDouble(), (vx.let { if (it >= 0) it.coerceAtLeast(35f) else it.coerceAtMost(-35f) }).toDouble()) * 180.0 / Math.PI).toFloat()
                (angle * 0.25f).coerceIn(-22f, 22f)
            }
        }
        val squash = 1f + 0.04f * sin(flutterPhase * 2f)
        return FrameSpec(
            category = SpriteCategory.BUTTERFLY_FLAP,
            frameIndex = frameIdx,
            flipHorizontal = !facingRight,
            rotationDeg = bankingDeg,
            scaleX = squash,
            scaleY = 1f / squash,
            particleKind = particleKind,
            particleProgress = if (particleKind == ParticleKind.NONE) 0f else (1f - particleTimer / particleDuration)
        )
    }
}
