package com.pocketgamepad.app.model

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

class ProfileFormatException(msg: String) : Exception(msg)

/** JSON profile format v1 ("pocketgamepad-profile"). Import validates and clamps everything. */
object ProfileJson {
    const val FORMAT = "pocketgamepad-profile"
    const val VERSION = 1
    const val MAX_CONTROLS = 100
    private val ID_RE = Regex("^[A-Za-z0-9-]{1,40}$")

    fun toJson(p: Profile): String {
        val arr = JSONArray()
        p.controls.forEach { arr.put(control(it)) }
        return JSONObject().put("format", FORMAT).put("version", VERSION).put("id", p.id)
            .put("name", p.name).put("controls", arr).toString(2)
    }

    private fun control(c: ControlSpec): JSONObject = JSONObject()
        .put("id", c.id).put("type", c.type.name).put("label", c.label)
        .put("cx", c.cx.toDouble()).put("cy", c.cy.toDouble()).put("size", c.size.toDouble())
        .put("aspect", c.aspect.toDouble()).put("color", c.color).put("opacity", c.opacity.toDouble())
        .put("shape", c.shape.name).put("visible", c.visible).put("locked", c.locked)
        .put("actions", JSONArray(c.actions)).put("mode", c.mode.name).put("turboMs", c.turboMs)
        .put("axisPair", c.axisPair).put("deadZone", c.deadZone.toDouble())
        .put("sensitivity", c.sensitivity.toDouble()).put("range", c.range.toDouble())
        .put("invertX", c.invertX).put("invertY", c.invertY)

    fun fromJson(text: String, regenerateIds: Boolean = false): Profile {
        val o = try { JSONObject(text) } catch (e: JSONException) { throw ProfileFormatException("Not a valid JSON file") }
        if (o.optString("format") != FORMAT) throw ProfileFormatException("Not a Pocket Gamepad profile")
        if (o.optInt("version", -1) != VERSION) throw ProfileFormatException("Unsupported profile version")
        val name = o.optString("name", "").trim().take(40)
        if (name.isEmpty()) throw ProfileFormatException("Profile has no name")
        val arr = o.optJSONArray("controls") ?: throw ProfileFormatException("Profile has no controls list")
        if (arr.length() > MAX_CONTROLS) throw ProfileFormatException("Too many controls (max $MAX_CONTROLS)")
        val seen = HashSet<String>()
        val controls = (0 until arr.length()).map { i ->
            val co = arr.optJSONObject(i) ?: throw ProfileFormatException("Control #$i is not an object")
            parseControl(co, seen, regenerateIds)
        }
        val id = o.optString("id", "")
        return Profile(if (regenerateIds || !ID_RE.matches(id)) newId() else id, name, controls)
    }

    private inline fun <reified T : Enum<T>> enumOf(s: String, what: String): T =
        try { enumValueOf<T>(s) } catch (e: IllegalArgumentException) { throw ProfileFormatException("Unknown $what: '$s'") }

    private fun f(co: JSONObject, key: String, lo: Float, hi: Float, def: Float): Float {
        val v = co.optDouble(key, def.toDouble())
        return if (v.isNaN() || v.isInfinite()) def else v.toFloat().coerceIn(lo, hi)
    }

    private fun parseControl(co: JSONObject, seen: HashSet<String>, regen: Boolean): ControlSpec {
        var id = co.optString("id", "")
        if (regen || !ID_RE.matches(id) || !seen.add(id)) { id = newId(); while (!seen.add(id)) id = newId() }
        val acts = ArrayList<String>()
        val a = co.optJSONArray("actions")
        if (a != null) {
            if (a.length() > 6) throw ProfileFormatException("Too many actions on a control")
            for (i in 0 until a.length()) {
                val s = a.optString(i, "")
                if (!Actions.isValid(s)) throw ProfileFormatException("Invalid action '$s'")
                acts.add(s)
            }
        }
        return ControlSpec(
            id = id,
            type = enumOf(co.optString("type"), "control type"),
            label = co.optString("label", "").take(12),
            cx = f(co, "cx", 0f, 1f, 0.5f), cy = f(co, "cy", 0f, 1f, 0.5f),
            size = f(co, "size", 0.05f, 0.6f, 0.17f), aspect = f(co, "aspect", 0.3f, 4f, 1f),
            color = co.optInt("color", 0), opacity = f(co, "opacity", 0.1f, 1f, 0.8f),
            shape = enumOf(co.optString("shape", "CIRCLE"), "shape"),
            visible = co.optBoolean("visible", true), locked = co.optBoolean("locked", false),
            actions = acts, mode = enumOf(co.optString("mode", "HOLD"), "mode"),
            turboMs = co.optInt("turboMs", 100).coerceIn(30, 2000),
            axisPair = co.optInt("axisPair", 0).coerceIn(0, 1),
            deadZone = f(co, "deadZone", 0f, 0.9f, 0.12f), sensitivity = f(co, "sensitivity", 0.1f, 4f, 1f),
            range = f(co, "range", 0.3f, 1.5f, 1f),
            invertX = co.optBoolean("invertX", false), invertY = co.optBoolean("invertY", false)
        )
    }
}
