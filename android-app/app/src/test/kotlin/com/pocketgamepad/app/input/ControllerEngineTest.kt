package com.pocketgamepad.app.input

import com.pocketgamepad.app.model.*
import org.junit.Assert.*
import org.junit.Test

class RecordingSink : InputSink {
    val ev = ArrayList<String>()
    override fun key(vk: Int, down: Boolean) { ev.add("key:$vk:${if (down) "down" else "up"}") }
    override fun mouseButton(button: Int, down: Boolean) { ev.add("mb:$button:${if (down) "down" else "up"}") }
    override fun scroll(delta: Int) { ev.add("scroll:$delta") }
    override fun axis(id: Int, value: Int) { ev.add("axis:$id:$value") }
    override fun mouseMove(dx: Int, dy: Int) { ev.add("move:$dx:$dy") }
}

class ControllerEngineTest {
    // Screen 2000x1000, no margin. Centre px = (cx*2000, cy*1000); half height = size*500.
    private fun btn(id: String, cx: Float, cy: Float, vararg a: String, mode: PressMode = PressMode.HOLD, turbo: Int = 100, visible: Boolean = true) =
        ControlSpec(id = id, type = ControlType.BUTTON, cx = cx, cy = cy, size = 0.2f, actions = a.toList(), mode = mode, turboMs = turbo, visible = visible)

    private fun engine(vararg c: ControlSpec): Pair<ControllerEngine, RecordingSink> {
        val s = RecordingSink(); val e = ControllerEngine(s)
        e.setLayout(c.toList(), Metrics(2000f, 1000f, 0f, 1f)); return e to s
    }

    @Test fun twoButtonsAtOnce() {
        val (e, s) = engine(btn("a", 0.8f, 0.7f, "K:32"), btn("b", 0.9f, 0.5f, "K:17"))
        assertTrue(e.onDown(0, 1600f, 700f, 0)); assertTrue(e.onDown(1, 1800f, 500f, 5))
        assertEquals(listOf("key:32:down", "key:17:down"), s.ev)
        e.onUp(0, 50); assertEquals("key:32:up", s.ev.last()); assertEquals(3, s.ev.size)
        e.onUp(1, 60); assertEquals("key:17:up", s.ev.last())
    }

    @Test fun missesEmptySpaceAndHidden() {
        val (e, s) = engine(btn("h", 0.5f, 0.5f, "K:65", visible = false))
        assertFalse(e.onDown(0, 1000f, 500f, 0)); assertFalse(e.onDown(1, 5f, 5f, 0)); assertTrue(s.ev.isEmpty())
    }

    @Test fun comboPressesAllKeys() {
        val (e, s) = engine(btn("c", 0.5f, 0.5f, "K:160", "K:65"))
        e.onDown(0, 1000f, 500f, 0); assertEquals(listOf("key:160:down", "key:65:down"), s.ev)
        e.onUp(0, 10); assertEquals(listOf("key:160:down", "key:65:down", "key:160:up", "key:65:up"), s.ev)
    }

    @Test fun toggleStaysDownUntilSecondPress() {
        val (e, s) = engine(btn("t", 0.5f, 0.5f, "K:17", mode = PressMode.TOGGLE))
        e.onDown(0, 1000f, 500f, 0); e.onUp(0, 10)
        assertEquals(listOf("key:17:down"), s.ev)
        e.onDown(0, 1000f, 500f, 20); assertEquals("key:17:up", s.ev.last()); e.onUp(0, 30); assertEquals(2, s.ev.size)
    }

    @Test fun turboPulsesAndEndsReleased() {
        val (e, s) = engine(btn("r", 0.5f, 0.5f, "K:1", mode = PressMode.TURBO, turbo = 100))
        e.onDown(0, 1000f, 500f, 0)
        e.tick(49); assertEquals(1, s.ev.size)
        e.tick(50); e.tick(100)
        assertEquals(listOf("key:1:down", "key:1:up", "key:1:down"), s.ev)
        e.onUp(0, 110); assertEquals("key:1:up", s.ev.last())
        e.tick(500); assertEquals(4, s.ev.size) // no further pulses after release
    }

    @Test fun sameKeyOnTwoControlsIsRefCounted() {
        val (e, s) = engine(btn("a", 0.3f, 0.5f, "K:32"), btn("b", 0.7f, 0.5f, "K:32"))
        e.onDown(0, 600f, 500f, 0); e.onDown(1, 1400f, 500f, 1)
        assertEquals(listOf("key:32:down"), s.ev)
        e.onUp(0, 5); assertEquals(1, s.ev.size)
        e.onUp(1, 6); assertEquals(listOf("key:32:down", "key:32:up"), s.ev)
    }

    private fun stick(dz: Float = 0f, sens: Float = 1f, range: Float = 1f, ix: Boolean = false, pair: Int = 0) =
        ControlSpec(id = "s", type = ControlType.STICK, cx = 0.15f, cy = 0.7f, size = 0.4f, deadZone = dz, sensitivity = sens, range = range, invertX = ix, axisPair = pair)
    // centre (300,700), half 200

    @Test fun stickFullRightThenRelease() {
        val (e, s) = engine(stick())
        e.onDown(0, 300f, 700f, 0); e.onMove(0, 500f, 700f, 1)
        assertEquals("axis:0:32767", s.ev.last())
        e.onUp(0, 2); assertTrue(s.ev.contains("axis:0:0"))
    }
    @Test fun stickDeadZoneSuppressesSmallMoves() {
        val (e, s) = engine(stick(dz = 0.2f))
        e.onDown(0, 300f, 700f, 0); e.onMove(0, 320f, 700f, 1) // 10% deflection < 20% dead zone
        assertTrue(s.ev.isEmpty())
    }
    @Test fun stickInvertSensitivityRange() {
        val (e, s) = engine(stick(sens = 2f, ix = true))
        e.onDown(0, 300f, 700f, 0); e.onMove(0, 400f, 700f, 1) // 50% * 2 = 100%, inverted
        assertEquals("axis:0:-32767", s.ev.last())
        val (e2, s2) = engine(stick(range = 0.5f))
        e2.onDown(0, 300f, 700f, 0); e2.onMove(0, 400f, 700f, 1) // 100 px = full travel at range 0.5
        assertEquals("axis:0:32767", s2.ev.last())
    }
    @Test fun rightStickUsesAxes2And3() {
        val (e, s) = engine(stick(pair = 1))
        e.onDown(0, 300f, 700f, 0); e.onMove(0, 300f, 500f, 1)
        assertEquals("axis:3:-32767", s.ev.last())
    }

    @Test fun stickPlusTwoButtonsSimultaneously() {
        val (e, s) = engine(stick(), btn("a", 0.8f, 0.7f, "K:32"), btn("b", 0.9f, 0.5f, "K:17"))
        e.onDown(0, 300f, 700f, 0); e.onDown(1, 1600f, 700f, 1); e.onDown(2, 1800f, 500f, 2)
        e.onMove(0, 500f, 700f, 3); e.onMove(1, 1650f, 650f, 3) // sliding off a button keeps it held
        assertTrue(s.ev.containsAll(listOf("key:32:down", "key:17:down", "axis:0:32767")))
        assertFalse(s.ev.contains("key:32:up"))
        e.onUp(1, 5); e.onUp(0, 6); e.onUp(2, 7)
        assertTrue(s.ev.containsAll(listOf("key:32:up", "key:17:up", "axis:0:0")))
    }

    private val dpad = ControlSpec(id = "d", type = ControlType.DPAD, cx = 0.2f, cy = 0.7f, size = 0.3f) // centre (400,700), half 150
    @Test fun dpadDiagonalThenSwitch() {
        val (e, s) = engine(dpad)
        e.onDown(0, 520f, 580f, 0)
        assertEquals(setOf("key:38:down", "key:39:down"), s.ev.toSet())
        e.onMove(0, 280f, 700f, 1)
        assertTrue(s.ev.containsAll(listOf("key:38:up", "key:39:up", "key:37:down")))
        e.onUp(0, 2); assertEquals("key:37:up", s.ev.last())
    }
    @Test fun dpadCentreIsNeutral() {
        val (e, s) = engine(dpad); e.onDown(0, 405f, 702f, 0); assertTrue(s.ev.isEmpty())
    }

    @Test fun mousePadMovesAndTaps() {
        val pad = ControlSpec(id = "m", type = ControlType.MOUSEPAD, cx = 0.5f, cy = 0.5f, size = 0.4f, aspect = 2f)
        val (e, s) = engine(pad)
        e.onDown(0, 1000f, 500f, 0); e.onMove(0, 1010f, 500f, 10)
        assertEquals("move:16:0", s.ev.last())
        e.onUp(0, 20); assertFalse(s.ev.any { it.startsWith("mb:") }) // was a drag, not a tap
        val (e2, s2) = engine(pad)
        e2.onDown(0, 1000f, 500f, 0); e2.onUp(0, 100)
        assertEquals(listOf("mb:1:down", "mb:1:up"), s2.ev)
    }

    @Test fun scrollAndMouseButtonActions() {
        val (e, s) = engine(btn("w", 0.3f, 0.5f, Actions.SCROLL_UP), btn("f", 0.7f, 0.5f, Actions.MOUSE_RIGHT))
        e.onDown(0, 600f, 500f, 0); e.onDown(1, 1400f, 500f, 1)
        assertEquals(listOf("scroll:120", "mb:2:down"), s.ev)
        e.onUp(1, 2); assertEquals("mb:2:up", s.ev.last())
    }

    @Test fun releaseAllClearsEverything() {
        val (e, s) = engine(stick(), btn("a", 0.8f, 0.7f, "K:32"))
        e.onDown(0, 300f, 700f, 0); e.onMove(0, 500f, 700f, 1); e.onDown(1, 1600f, 700f, 2)
        e.releaseAll()
        assertTrue(s.ev.contains("key:32:up")); assertTrue(s.ev.contains("axis:0:0"))
        assertFalse(e.hasActivity())
        e.releaseAll(); val n = s.ev.size; e.releaseAll(); assertEquals(n, s.ev.size) // idempotent
    }

    @Test fun marginShrinksPlayArea() {
        val s = RecordingSink(); val e = ControllerEngine(s)
        e.setLayout(listOf(btn("a", 1.0f, 0.5f, "K:1")), Metrics(2000f, 1000f, 0.1f, 1f)) // cx=1.0 -> x = 1800
        assertFalse(e.onDown(0, 1990f, 500f, 0)); assertTrue(e.onDown(1, 1800f, 500f, 0))
    }
}
