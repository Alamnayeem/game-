package com.pocketgamepad.app.model

import java.util.UUID

enum class ControlType { BUTTON, STICK, DPAD, MOUSEPAD }
enum class Shape { CIRCLE, ROUNDED, SQUARE }
enum class PressMode { HOLD, TOGGLE, TURBO }

fun newId(): String = UUID.randomUUID().toString().take(8)

/**
 * One on-screen control. Position/size are fractions so layouts scale to any screen:
 * cx, cy = centre as fraction of screen width/height; size = height as fraction of screen height;
 * width = size * aspect.
 */
data class ControlSpec(
    val id: String = newId(),
    val type: ControlType = ControlType.BUTTON,
    val label: String = "",
    val cx: Float = 0.5f,
    val cy: Float = 0.5f,
    val size: Float = 0.17f,
    val aspect: Float = 1f,
    val color: Int = 0,            // 0 = theme accent
    val opacity: Float = 0.8f,
    val shape: Shape = Shape.CIRCLE,
    val visible: Boolean = true,
    val locked: Boolean = false,   // locked controls cannot be dragged in the editor
    val actions: List<String> = emptyList(), // BUTTON: combo; DPAD: up,down,left,right
    val mode: PressMode = PressMode.HOLD,
    val turboMs: Int = 100,
    val axisPair: Int = 0,         // STICK: 0 = left stick (axes 0,1), 1 = right stick (axes 2,3)
    val deadZone: Float = 0.12f,
    val sensitivity: Float = 1f,   // STICK: output gain; MOUSEPAD: pointer speed
    val range: Float = 1f,
    val invertX: Boolean = false,
    val invertY: Boolean = false
)

data class Profile(val id: String = newId(), val name: String, val controls: List<ControlSpec>)

data class Settings(
    val haptic: Boolean = true,
    val opacity: Float = 1f,
    val sizeScale: Float = 1f,
    val margin: Float = 0.02f,
    val theme: Int = 0
)

object Themes {
    val names = listOf("Neon", "Fire", "Matrix", "Violet")
    val accents = intArrayOf(0xFF00E5FF.toInt(), 0xFFFF5252.toInt(), 0xFF69F0AE.toInt(), 0xFFB388FF.toInt())
    fun accent(i: Int) = accents[i.coerceIn(0, accents.size - 1)]
}
