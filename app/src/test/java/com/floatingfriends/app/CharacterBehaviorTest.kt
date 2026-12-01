package com.floatingfriends.app

import com.floatingfriends.app.character.BirdCharacter
import com.floatingfriends.app.character.ButterflyCharacter
import com.floatingfriends.app.character.CharacterState
import com.floatingfriends.app.character.CharacterType
import com.floatingfriends.app.character.ScreenBounds
import com.floatingfriends.app.data.CharacterConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CharacterBehaviorTest {

    private val bounds = ScreenBounds(0f, 0f, 1080f, 2200f)

    @Test
    fun butterflyStaysWithinScreenBoundsAcrossUpdates() {
        val butterfly = ButterflyCharacter("b0", 50f, 50f, 160, 160)
        val cfg = CharacterConfig(type = CharacterType.BUTTERFLY)
        repeat(400) {
            butterfly.update(0.033f, bounds, listOf(butterfly), cfg)
            assertTrue(butterfly.x >= bounds.minX)
            assertTrue(butterfly.y >= bounds.minY)
            assertTrue(butterfly.x <= bounds.maxX - butterfly.widthPx)
            assertTrue(butterfly.y <= bounds.maxY - butterfly.heightPx)
        }
    }

    @Test
    fun butterflyDoubleTapTriggersSurpriseState() {
        val butterfly = ButterflyCharacter("b1", 200f, 200f, 160, 160)
        val cfg = CharacterConfig(type = CharacterType.BUTTERFLY, doubleTapReactionEnabled = true)
        butterfly.onDoubleTap(bounds, cfg)
        assertEquals(CharacterState.SURPRISE, butterfly.state)
    }

    @Test
    fun birdStaysWithinScreenBoundsAndReactsToTap() {
        val bird = BirdCharacter("bd0", 400f, 1600f, 160, 160)
        val cfg = CharacterConfig(type = CharacterType.BIRD, tapReactionEnabled = true)
        bird.onSingleTap(cfg)
        assertEquals(CharacterState.TOUCH_REACT, bird.state)

        repeat(400) {
            bird.update(0.033f, bounds, listOf(bird), cfg)
            assertTrue(bird.x >= bounds.minX)
            assertTrue(bird.y >= bounds.minY)
            assertTrue(bird.x <= bounds.maxX - bird.widthPx)
            assertTrue(bird.y <= bounds.maxY - bird.heightPx)
        }
    }
}
