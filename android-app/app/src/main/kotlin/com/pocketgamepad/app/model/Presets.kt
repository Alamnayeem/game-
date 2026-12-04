package com.pocketgamepad.app.model

/** Editable sample layouts. They are starting points, not guarantees that a game supports these keys. */
object Presets {
    val names = listOf("GTA", "Racing", "FPS", "Football", "Platformer", "Custom")

    private const val GREEN = 0xFF4CAF50.toInt()
    private const val RED = 0xFFF44336.toInt()
    private const val BLUE = 0xFF2196F3.toInt()
    private const val YELLOW = 0xFFFFC107.toInt()
    private val ARROWS = listOf(Actions.key("Up"), Actions.key("Down"), Actions.key("Left"), Actions.key("Right"))

    private fun k(n: String) = Actions.key(n)

    private fun btn(label: String, cx: Float, cy: Float, vararg a: String, size: Float = 0.16f, color: Int = 0,
                    shape: Shape = Shape.CIRCLE, aspect: Float = 1f, mode: PressMode = PressMode.HOLD) =
        ControlSpec(type = ControlType.BUTTON, label = label, cx = cx, cy = cy, size = size, color = color,
            shape = shape, aspect = aspect, actions = a.toList(), mode = mode)

    private fun shoulder(label: String, cx: Float, cy: Float, vararg a: String) =
        btn(label, cx, cy, *a, size = 0.11f, shape = Shape.ROUNDED, aspect = 1.6f)

    private fun small(label: String, cx: Float, a: String) =
        btn(label, cx, 0.9f, a, size = 0.08f, shape = Shape.ROUNDED, aspect = 1.9f)

    private fun stick(pair: Int, cx: Float, cy: Float, size: Float = 0.38f) =
        ControlSpec(type = ControlType.STICK, label = if (pair == 0) "L" else "R", cx = cx, cy = cy, size = size, axisPair = pair, opacity = 0.7f)

    private fun dpad(cx: Float, cy: Float, size: Float = 0.30f, keys: List<String> = ARROWS) =
        ControlSpec(type = ControlType.DPAD, cx = cx, cy = cy, size = size, actions = keys, opacity = 0.7f)

    private fun face(a: String, b: String, x: String, y: String, la: String, lb: String, lx: String, ly: String) = listOf(
        btn("A", 0.86f, 0.82f, a, color = GREEN), btn("B", 0.94f, 0.65f, b, color = RED),
        btn("X", 0.78f, 0.65f, x, color = BLUE), btn("Y", 0.86f, 0.48f, y, color = YELLOW)
    ).mapIndexed { i, c -> c.copy(label = listOf(la, lb, lx, ly)[i].ifEmpty { c.label }) }

    fun create(name: String): Profile = when (name) {
        "GTA" -> Profile(name = "GTA style", controls = listOf(
            stick(0, 0.16f, 0.68f), stick(1, 0.62f, 0.70f, 0.34f), dpad(0.38f, 0.70f)
        ) + face(k("Space"), k("F"), k("R"), k("Q"), "Run", "Car", "Rld", "Cvr") + listOf(
            shoulder("Aim", 0.06f, 0.24f, Actions.MOUSE_RIGHT), shoulder("Fire", 0.94f, 0.24f, Actions.MOUSE_LEFT),
            shoulder("Duck", 0.06f, 0.10f, k("Ctrl")), shoulder("Brake", 0.94f, 0.10f, k("Space")),
            small("Menu", 0.56f, k("Esc")), small("Map", 0.44f, k("Tab"))))
        "Racing" -> Profile(name = "Racing", controls = listOf(
            stick(0, 0.16f, 0.68f), dpad(0.38f, 0.72f, 0.26f, listOf(k("Up"), k("Down"), k("Left"), k("Right")))
        ) + face(k("Space"), k("Shift"), k("H"), k("C"), "Hbrk", "Nitro", "Horn", "Cam") + listOf(
            btn("GAS", 0.92f, 0.12f, k("W"), size = 0.18f, shape = Shape.ROUNDED, aspect = 1.6f, color = GREEN),
            btn("BRK", 0.08f, 0.12f, k("S"), size = 0.18f, shape = Shape.ROUNDED, aspect = 1.6f, color = RED),
            shoulder("◄Look", 0.06f, 0.30f, k("Q")), shoulder("Look►", 0.94f, 0.30f, k("E")),
            small("Menu", 0.56f, k("Esc")), small("Map", 0.44f, k("Tab"))))
        "FPS" -> Profile(name = "FPS shooter", controls = listOf(
            stick(0, 0.16f, 0.68f), stick(1, 0.62f, 0.70f, 0.34f),
            btn("Jump", 0.90f, 0.80f, k("Space")), btn("Rld", 0.80f, 0.64f, k("R"), color = BLUE),
            btn("Crch", 0.90f, 0.50f, k("Ctrl"), mode = PressMode.TOGGLE, color = YELLOW),
            btn("Knife", 0.78f, 0.86f, k("V"), size = 0.12f, color = RED),
            shoulder("Aim", 0.06f, 0.24f, Actions.MOUSE_RIGHT), shoulder("FIRE", 0.94f, 0.24f, Actions.MOUSE_LEFT),
            shoulder("Sprint", 0.06f, 0.10f, k("Shift")), shoulder("Swap", 0.94f, 0.10f, k("Q")),
            small("Menu", 0.56f, k("Esc")), small("Tab", 0.44f, k("Tab"))))
        "Football" -> Profile(name = "Football", controls = listOf(
            stick(0, 0.16f, 0.68f), dpad(0.38f, 0.72f, 0.26f)
        ) + face(k("J"), k("K"), k("L"), k("I"), "Pass", "Shoot", "Thru", "Lob") + listOf(
            shoulder("Sprint", 0.06f, 0.24f, k("Shift")), shoulder("Skill", 0.94f, 0.24f, k("U")),
            shoulder("Pro", 0.06f, 0.10f, k("Ctrl")), shoulder("Fin", 0.94f, 0.10f, k("Space")),
            small("Menu", 0.56f, k("Esc")), small("Tab", 0.44f, k("Tab"))))
        "Platformer" -> Profile(name = "Platformer", controls = listOf(
            dpad(0.20f, 0.68f, 0.40f),
            btn("Jump", 0.88f, 0.76f, k("Space"), size = 0.22f, color = GREEN),
            btn("Run", 0.72f, 0.80f, k("Shift"), size = 0.18f, color = RED),
            btn("Act", 0.80f, 0.52f, k("Z"), color = BLUE), btn("Item", 0.93f, 0.50f, k("X"), color = YELLOW),
            small("Start", 0.56f, k("Esc")), small("Select", 0.44f, k("Tab"))))
        else -> Profile(name = "Custom", controls = emptyList())
    }
}
