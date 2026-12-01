package com.floatingfriends.app.data

import com.floatingfriends.app.character.CharacterType
import com.floatingfriends.app.character.MovementMode

enum class PowerMode(
    val id: String,
    val label: String,
    val targetFps: Int,
    val description: String
) {
    BATTERY_SAVER("battery_saver", "Battery Saver", 18, "18 FPS · Minimal CPU & battery impact"),
    BALANCED("balanced", "Balanced", 30, "30 FPS · Smooth motion with low battery use"),
    PERFORMANCE("performance", "Performance", 60, "60 FPS · Ultra-fluid wing and feather animation");

    companion object {
        fun fromId(id: String?): PowerMode =
            entries.firstOrNull { it.id == id } ?: BALANCED
    }
}

data class CharacterConfig(
    val type: CharacterType,
    val enabled: Boolean = true,
    val instanceCount: Int = 1,
    val sizeScale: Float = 1.0f,
    val moveSpeed: Float = 1.0f,
    val animSpeed: Float = 1.0f,
    val opacity: Float = 0.95f,
    val movementMode: MovementMode = MovementMode.NATURAL,
    val tapReactionEnabled: Boolean = true,
    val doubleTapReactionEnabled: Boolean = true,
    val longPressMenuEnabled: Boolean = true,
    val dragEnabled: Boolean = true
)

data class AppSettings(
    val butterfly: CharacterConfig = CharacterConfig(
        type = CharacterType.BUTTERFLY,
        enabled = true,
        instanceCount = 1,
        sizeScale = 1.0f,
        moveSpeed = 1.0f,
        animSpeed = 1.0f,
        opacity = 0.96f,
        movementMode = MovementMode.NATURAL
    ),
    val bird: CharacterConfig = CharacterConfig(
        type = CharacterType.BIRD,
        enabled = true,
        instanceCount = 1,
        sizeScale = 1.0f,
        moveSpeed = 1.0f,
        animSpeed = 1.0f,
        opacity = 0.98f,
        movementMode = MovementMode.NATURAL
    ),
    val powerMode: PowerMode = PowerMode.BALANCED,
    val quickControlEnabled: Boolean = true,
    val showNotificationActions: Boolean = true,
    val autoStartOnBoot: Boolean = false
) {
    fun configFor(type: CharacterType): CharacterConfig = when (type) {
        CharacterType.BUTTERFLY -> butterfly
        CharacterType.BIRD -> bird
    }
}

enum class OverlayRunState {
    STOPPED,
    RUNNING,
    PAUSED
}

data class OverlayStatus(
    val runState: OverlayRunState = OverlayRunState.STOPPED,
    val hidden: Boolean = false,
    val activeButterflyCount: Int = 0,
    val activeBirdCount: Int = 0
)
