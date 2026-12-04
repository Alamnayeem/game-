package com.pocketgamepad.app.model

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ProfileTests {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun everyPresetRoundTripsThroughJson() {
        for (n in Presets.names) {
            val p = Presets.create(n)
            assertEquals(p, ProfileJson.fromJson(ProfileJson.toJson(p)))
        }
    }
    @Test fun presetsAreValid() {
        for (n in Presets.names) {
            val p = Presets.create(n)
            assertEquals(p.controls.size, p.controls.map { it.id }.toSet().size)
            p.controls.forEach { c -> c.actions.forEach { assertTrue("$n: $it", Actions.isValid(it)) } }
            p.controls.filter { it.type == ControlType.DPAD }.forEach { assertEquals(4, it.actions.size) }
        }
        assertTrue(Presets.create("Custom").controls.isEmpty())
    }
    @Test fun importRegeneratesIds() {
        val p = Presets.create("FPS")
        val q = ProfileJson.fromJson(ProfileJson.toJson(p), regenerateIds = true)
        assertNotEquals(p.id, q.id); assertEquals(p.controls.size, q.controls.size)
        assertTrue(q.controls.map { it.id }.intersect(p.controls.map { it.id }.toSet()).isEmpty())
    }
    @Test fun malformedImportsAreRejected() {
        val bad = listOf("", "not json", "{}", """{"format":"x","version":1,"name":"a","controls":[]}""",
            """{"format":"pocketgamepad-profile","version":9,"name":"a","controls":[]}""",
            """{"format":"pocketgamepad-profile","version":1,"name":"","controls":[]}""",
            """{"format":"pocketgamepad-profile","version":1,"name":"a"}""",
            """{"format":"pocketgamepad-profile","version":1,"name":"a","controls":[{"type":"NOPE"}]}""",
            """{"format":"pocketgamepad-profile","version":1,"name":"a","controls":[{"type":"BUTTON","actions":["K:999"]}]}""")
        for (t in bad) try { ProfileJson.fromJson(t); fail("accepted: $t") } catch (e: ProfileFormatException) { }
    }
    @Test fun outOfRangeValuesAreClamped() {
        val c = ProfileJson.fromJson("""{"format":"pocketgamepad-profile","version":1,"name":"a","controls":[{"type":"STICK","cx":9,"cy":-3,"size":50,"deadZone":5,"sensitivity":99,"turboMs":1}]}""").controls[0]
        assertEquals(1f, c.cx, 0f); assertEquals(0f, c.cy, 0f); assertEquals(0.6f, c.size, 0f)
        assertEquals(0.9f, c.deadZone, 0f); assertEquals(4f, c.sensitivity, 0f); assertEquals(30, c.turboMs)
    }
    @Test fun tooManyControlsRejected() {
        val many = (1..101).joinToString(",") { """{"type":"BUTTON"}""" }
        try { ProfileJson.fromJson("""{"format":"pocketgamepad-profile","version":1,"name":"a","controls":[$many]}"""); fail() } catch (e: ProfileFormatException) { }
    }
    @Test fun duplicateControlIdsAreFixed() {
        val p = ProfileJson.fromJson("""{"format":"pocketgamepad-profile","version":1,"name":"a","controls":[{"id":"x","type":"BUTTON"},{"id":"x","type":"BUTTON"}]}""")
        assertEquals(2, p.controls.map { it.id }.toSet().size)
    }

    @Test fun storePersistsAndReloads() {
        val dir = File(tmp.root, "profiles")
        val s1 = ProfileStore(dir)
        val p = Presets.create("GTA").copy(name = "My GTA")
        s1.save(p)
        val s2 = ProfileStore(dir) // simulates app restart
        assertEquals(listOf(p), s2.list())
        val edited = p.copy(controls = p.controls.map { it.copy(cx = 0.25f) })
        s2.save(edited)
        assertEquals(edited, ProfileStore(dir).list().single())
        s2.delete(p.id); assertTrue(s2.list().isEmpty())
    }
    @Test fun corruptFilesAreIgnored() {
        val dir = File(tmp.root, "p2"); val s = ProfileStore(dir)
        s.save(Presets.create("Racing")); File(dir, "broken.json").writeText("{{{")
        assertEquals(1, s.list().size)
    }
    @Test fun uniqueNames() {
        val s = ProfileStore(File(tmp.root, "p3"))
        s.save(Profile(name = "FPS", controls = emptyList()))
        assertEquals("FPS 2", s.uniqueName("FPS")); assertEquals("Other", s.uniqueName("Other"))
        s.save(Profile(name = "FPS 2", controls = emptyList())); assertEquals("FPS 3", s.uniqueName("FPS"))
    }
    @Test fun exportThenImportThroughStore() {
        val s = ProfileStore(File(tmp.root, "p4"))
        val text = ProfileJson.toJson(Presets.create("Football"))
        val imported = ProfileJson.fromJson(text, regenerateIds = true); s.save(imported)
        assertEquals(Presets.create("Football").controls.size, s.list().single().controls.size)
    }
}
