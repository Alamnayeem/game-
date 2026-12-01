package com.floatingfriends.app.character

import com.floatingfriends.app.data.CharacterConfig
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/**
 * Bird behavior engine (distinct from Butterfly):
 * - Swooping winged flight across the screen
 * - Perching/landing on bottom or edge safe zones
 * - Walking short distances horizontally with stride animation
 * - Parabolic hopping jumps with gravity
 * - Curious head-turning (LOOK_AROUND) and idle breathing
 * - Chirp/heart/note reactions on tap & playful hop-dance on double-tap
 */
class BirdCharacter(
    id: String,
    initialX: Float,
    initialY: Float,
    widthPx: Int,
    heightPx: Int
) : BaseFloatingCharacter(id, CharacterType.BIRD, initialX, initialY, widthPx, heightPx) {

    private var hopVelocityY = 0f
    private var hopGroundY = initialY
    private var hopCountRemaining = 0
    private var walkSpeedX = 0f
    private var perchY = initialY

    init {
        state = CharacterState.IDLE
        stateDuration = randomBetween(1.4f, 2.6f)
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

        val animRate = when (state) {
            CharacterState.FLY, CharacterState.TAKEOFF -> 14.0f
            CharacterState.WALK -> 9.0f
            CharacterState.HOP -> 6.0f
            CharacterState.LOOK_AROUND -> 3.0f
            CharacterState.DRAGGING -> 12.0f
            else -> 3.5f
        }
        animClock += dt * animRate * animScale

        if (state == CharacterState.DRAGGING) {
            return
        }

        stateTimer += dt

        when (state) {
            CharacterState.IDLE -> {
                vx = 0f
                vy = 0f
                if (stateTimer >= stateDuration) {
                    choosePerchedNextBehavior(bounds, config)
                }
            }

            CharacterState.LOOK_AROUND -> {
                vx = 0f
                vy = 0f
                // Occasional curious head turn flip
                if (Random.nextFloat() < dt * 1.1f) {
                    facingRight = !facingRight
                }
                if (stateTimer >= stateDuration) {
                    choosePerchedNextBehavior(bounds, config)
                }
            }

            CharacterState.WALK -> {
                x += walkSpeedX * speedScale * dt
                facingRight = walkSpeedX >= 0f
                val maxLeft = (bounds.maxX - widthPx).coerceAtLeast(bounds.minX)
                if (x <= bounds.minX + 12f) {
                    x = bounds.minX + 12f
                    walkSpeedX = abs(walkSpeedX)
                } else if (x >= maxLeft - 12f) {
                    x = maxLeft - 12f
                    walkSpeedX = -abs(walkSpeedX)
                }
                if (stateTimer >= stateDuration) {
                    state = CharacterState.LOOK_AROUND
                    stateTimer = 0f
                    stateDuration = randomBetween(1.0f, 2.0f)
                }
            }

            CharacterState.HOP -> {
                val gravity = 680f
                hopVelocityY += gravity * dt
                x += vx * dt
                y += hopVelocityY * dt
                if (y >= hopGroundY) {
                    y = hopGroundY
                    hopCountRemaining--
                    if (hopCountRemaining > 0) {
                        hopVelocityY = -215f
                        vx = (if (facingRight) 1f else -1f) * randomBetween(45f, 95f) * speedScale
                    } else {
                        vx = 0f
                        vy = 0f
                        state = CharacterState.IDLE
                        stateTimer = 0f
                        stateDuration = randomBetween(1.2f, 2.5f)
                    }
                }
            }

            CharacterState.TAKEOFF -> {
                vy = -240f * speedScale
                vx = (if (facingRight) 1f else -1f) * 140f * speedScale
                x += vx * dt
                y += vy * dt
                if (stateTimer >= stateDuration) {
                    pickFlightTarget(bounds)
                    state = CharacterState.FLY
                    stateTimer = 0f
                    stateDuration = randomBetween(2.2f, 4.2f)
                }
            }

            CharacterState.FLY -> {
                steerSwoopFlight(dt, others, baseSpeed = 230f * speedScale)
                val dist = hypot(targetX - x, targetY - y)
                if (dist < 40f || stateTimer >= stateDuration) {
                    if (Random.nextFloat() < 0.52f * config.movementMode.restFrequency) {
                        pickPerchTarget(bounds)
                        state = CharacterState.LANDING
                        stateTimer = 0f
                        stateDuration = 4.0f
                    } else {
                        pickFlightTarget(bounds)
                        stateTimer = 0f
                        stateDuration = randomBetween(2.0f, 4.0f)
                    }
                }
            }

            CharacterState.LANDING -> {
                steerSwoopFlight(dt, emptyList(), baseSpeed = 175f * speedScale)
                val dist = hypot(targetX - x, targetY - y)
                if (dist < 22f || stateTimer >= stateDuration) {
                    vx = 0f
                    vy = 0f
                    perchY = y
                    state = CharacterState.LOOK_AROUND
                    stateTimer = 0f
                    stateDuration = randomBetween(1.5f, 3.0f) * config.movementMode.restFrequency
                }
            }

            CharacterState.TOUCH_REACT -> {
                // Cheerful small bounce
                val bounce = abs(sin((stateTimer / stateDuration) * Math.PI.toFloat() * 2f))
                y = perchY - bounce * 26f
                if (stateTimer >= stateDuration) {
                    y = perchY
                    state = CharacterState.LOOK_AROUND
                    stateTimer = 0f
                    stateDuration = 1.2f
                }
            }

            else -> {
                state = CharacterState.IDLE
                stateTimer = 0f
                stateDuration = 1.4f
            }
        }

        if (vx > 10f) facingRight = true
        else if (vx < -10f) facingRight = false

        clampToBounds(bounds)
    }

    private fun steerSwoopFlight(
        dt: Float,
        others: List<FloatingCharacter>,
        baseSpeed: Float
    ) {
        val dx = targetX - x
        val dy = targetY - y
        val dist = hypot(dx, dy).coerceAtLeast(1f)
        val arrive = (dist / 100f).coerceIn(0.4f, 1.0f)
        val desiredVx = (dx / dist) * baseSpeed * arrive
        val desiredVy = (dy / dist) * baseSpeed * arrive
        val (sepX, sepY) = computeSeparation(others)

        val accel = 3.8f * dt
        vx += (desiredVx + sepX - vx) * accel
        vy += (desiredVy + sepY - vy) * accel
        x += vx * dt
        y += vy * dt
    }

    private fun choosePerchedNextBehavior(bounds: ScreenBounds, config: CharacterConfig) {
        val roll = Random.nextFloat()
        stateTimer = 0f
        when {
            roll < 0.24f -> {
                state = CharacterState.LOOK_AROUND
                stateDuration = randomBetween(1.2f, 2.6f)
            }
            roll < 0.48f -> {
                state = CharacterState.WALK
                walkSpeedX = (if (Random.nextBoolean()) 1f else -1f) * randomBetween(42f, 76f)
                stateDuration = randomBetween(1.1f, 2.2f)
            }
            roll < 0.72f -> {
                startHop(count = Random.nextInt(1, 4), bounds = bounds)
            }
            else -> {
                state = CharacterState.TAKEOFF
                stateDuration = 0.45f
            }
        }
    }

    private fun startHop(count: Int, bounds: ScreenBounds) {
        hopGroundY = y.coerceAtMost((bounds.maxY - heightPx).coerceAtLeast(bounds.minY))
        hopCountRemaining = count
        hopVelocityY = -225f
        vx = (if (facingRight) 1f else -1f) * randomBetween(50f, 95f)
        state = CharacterState.HOP
        stateTimer = 0f
        stateDuration = 3.0f
    }

    private fun pickFlightTarget(bounds: ScreenBounds) {
        val maxLeft = (bounds.maxX - widthPx).coerceAtLeast(bounds.minX + 10f)
        val maxTop = (bounds.maxY - heightPx).coerceAtLeast(bounds.minY + 10f)
        targetX = randomBetween(bounds.minX + 20f, maxLeft - 20f)
        targetY = randomBetween(bounds.minY + 30f, maxTop - 40f)
    }

    private fun pickPerchTarget(bounds: ScreenBounds) {
        val maxLeft = (bounds.maxX - widthPx).coerceAtLeast(bounds.minX + 10f)
        val maxTop = (bounds.maxY - heightPx).coerceAtLeast(bounds.minY + 10f)
        // Birds prefer landing near the bottom ledge or side edges
        when (Random.nextInt(3)) {
            0 -> {
                targetX = randomBetween(bounds.minX + 40f, maxLeft - 40f)
                targetY = maxTop - randomBetween(12f, 48f)
            }
            1 -> {
                targetX = bounds.minX + 8f
                targetY = randomBetween(bounds.minY + 140f, maxTop - 60f)
            }
            else -> {
                targetX = maxLeft - 8f
                targetY = randomBetween(bounds.minY + 140f, maxTop - 60f)
            }
        }
    }

    override fun onSingleTap(config: CharacterConfig) {
        if (!config.tapReactionEnabled) return
        emitParticle(ParticleKind.NOTE)
        perchY = y
        state = CharacterState.TOUCH_REACT
        stateTimer = 0f
        stateDuration = 0.65f
    }

    override fun onDoubleTap(bounds: ScreenBounds, config: CharacterConfig) {
        if (!config.doubleTapReactionEnabled) return
        emitParticle(ParticleKind.HEART)
        // Playful hop burst or quick fly-away swoop
        if (state == CharacterState.FLY || state == CharacterState.LANDING) {
            pickFlightTarget(bounds)
            state = CharacterState.FLY
            stateTimer = 0f
            stateDuration = 2.0f
        } else {
            startHop(count = 3, bounds = bounds)
        }
    }

    override fun onLongPressReaction() {
        emitParticle(ParticleKind.HEART)
        state = CharacterState.LOOK_AROUND
        stateTimer = 0f
        stateDuration = 2.0f
    }

    override fun onDragEnd(bounds: ScreenBounds) {
        clampToBounds(bounds)
        perchY = y
        // If released high up in the air, glide/fly smoothly; if near bottom, hop-land
        val nearBottom = y > bounds.minY + bounds.height * 0.75f
        if (nearBottom) {
            state = CharacterState.IDLE
            stateTimer = 0f
            stateDuration = 1.2f
        } else {
            pickFlightTarget(bounds)
            state = CharacterState.FLY
            stateTimer = 0f
            stateDuration = 2.5f
        }
    }

    override fun triggerBehaviorAction(action: String, bounds: ScreenBounds) {
        when (action) {
            "hop" -> {
                emitParticle(ParticleKind.NOTE)
                startHop(count = 2, bounds = bounds)
            }
            "land" -> {
                pickPerchTarget(bounds)
                state = CharacterState.LANDING
                stateTimer = 0f
                stateDuration = 3.5f
            }
            "fly" -> {
                state = CharacterState.TAKEOFF
                stateTimer = 0f
                stateDuration = 0.45f
            }
        }
    }

    override fun getCurrentFrameSpec(): FrameSpec {
        return when (state) {
            CharacterState.FLY, CharacterState.TAKEOFF, CharacterState.LANDING, CharacterState.DRAGGING -> {
                val idx = (animClock.toInt() % 6 + 6) % 6
                val tilt = (vy * 0.06f).coerceIn(-18f, 18f) * (if (facingRight) 1f else -1f)
                FrameSpec(
                    category = SpriteCategory.BIRD_FLY,
                    frameIndex = idx,
                    flipHorizontal = !facingRight,
                    rotationDeg = tilt,
                    particleKind = particleKind,
                    particleProgress = particleProgress()
                )
            }
            CharacterState.WALK -> {
                val idx = (animClock.toInt() % 4 + 4) % 4
                FrameSpec(
                    category = SpriteCategory.BIRD_WALK,
                    frameIndex = idx,
                    flipHorizontal = !facingRight,
                    particleKind = particleKind,
                    particleProgress = particleProgress()
                )
            }
            CharacterState.HOP -> {
                val idx = when {
                    hopVelocityY < -60f -> 1
                    hopVelocityY > 80f -> 2
                    else -> 0
                }
                FrameSpec(
                    category = SpriteCategory.BIRD_HOP,
                    frameIndex = idx,
                    flipHorizontal = !facingRight,
                    particleKind = particleKind,
                    particleProgress = particleProgress()
                )
            }
            CharacterState.LOOK_AROUND -> {
                val idx = (animClock.toInt() % 3 + 3) % 3
                FrameSpec(
                    category = SpriteCategory.BIRD_LOOK,
                    frameIndex = idx,
                    flipHorizontal = !facingRight,
                    particleKind = particleKind,
                    particleProgress = particleProgress()
                )
            }
            else -> {
                val idx = (animClock.toInt() % 4 + 4) % 4
                FrameSpec(
                    category = SpriteCategory.BIRD_IDLE,
                    frameIndex = idx,
                    flipHorizontal = !facingRight,
                    particleKind = particleKind,
                    particleProgress = particleProgress()
                )
            }
        }
    }

    private fun particleProgress(): Float =
        if (particleKind == ParticleKind.NONE) 0f else (1f - particleTimer / particleDuration)
}
