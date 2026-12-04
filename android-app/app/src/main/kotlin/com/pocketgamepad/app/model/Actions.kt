package com.pocketgamepad.app.model

class ParsedAction(val kind: Char, val arg: String)

/** Action strings: "K:<windows VK>", "M:L|R|M" (mouse buttons), "S:U|D" (scroll). */
object Actions {
    const val MOUSE_LEFT = "M:L"
    const val MOUSE_RIGHT = "M:R"
    const val MOUSE_MIDDLE = "M:M"
    const val SCROLL_UP = "S:U"
    const val SCROLL_DOWN = "S:D"

    val keys: List<Pair<String, Int>> = buildList {
        for (c in 'A'..'Z') add(c.toString() to c.code)
        for (c in '0'..'9') add(c.toString() to c.code)
        for (i in 1..12) add("F$i" to (0x6F + i))
        addAll(listOf(
            "Space" to 0x20, "Enter" to 0x0D, "Esc" to 0x1B, "Tab" to 0x09, "Backspace" to 0x08,
            "Shift" to 0xA0, "Ctrl" to 0xA2, "Alt" to 0xA4, "Caps" to 0x14,
            "Up" to 0x26, "Down" to 0x28, "Left" to 0x25, "Right" to 0x27,
            "Ins" to 0x2D, "Del" to 0x2E, "Home" to 0x24, "End" to 0x23, "PgUp" to 0x21, "PgDn" to 0x22,
            "," to 0xBC, "." to 0xBE, "/" to 0xBF, ";" to 0xBA, "'" to 0xDE, "[" to 0xDB, "]" to 0xDD,
            "-" to 0xBD, "=" to 0xBB, "`" to 0xC0, "\\" to 0xDC
        ))
    }
    private val nameByVk: Map<Int, String> = keys.associate { it.second to it.first }

    fun key(vk: Int) = "K:$vk"
    fun key(name: String): String = key(keys.first { it.first == name }.second)

    fun parse(a: String): ParsedAction? {
        if (a.length < 3 || a[1] != ':') return null
        val arg = a.substring(2)
        return when (a[0]) {
            'K' -> arg.toIntOrNull()?.takeIf { it in 1..254 }?.let { ParsedAction('K', arg) }
            'M' -> if (arg == "L" || arg == "R" || arg == "M") ParsedAction('M', arg) else null
            'S' -> if (arg == "U" || arg == "D") ParsedAction('S', arg) else null
            else -> null
        }
    }

    fun isValid(a: String) = parse(a) != null

    fun label(a: String): String {
        val p = parse(a) ?: return a
        return when (p.kind) {
            'K' -> nameByVk[p.arg.toInt()] ?: "VK${p.arg}"
            'M' -> when (p.arg) { "L" -> "Mouse L"; "R" -> "Mouse R"; else -> "Mouse M" }
            else -> if (p.arg == "U") "Scroll Up" else "Scroll Down"
        }
    }
}
