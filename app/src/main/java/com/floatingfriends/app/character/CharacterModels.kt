package com.floatingfriends.app.character

enum class CharacterType(
    val prefKey: String,
    val displayName: String,
    val baseSizeDp: Int
) {
    BUTTERFLY("butterfly", "Butterfly", 76),
    BIRD("bird", "Bird", 78)
}

enum class CharacterState {
    IDLE,
    FLY,
    HOVER,
    LANDING,
    REST,
    TAKEOFF,
    WALK,
    HOP,
    LOOK_AROUND,
    SURPRISE,
    DRAGGING,
    TOUCH_REACT
}

enum class MovementMode(
    val id: String,
    val label: String,
    val speedMultiplier: Float,
    val restFrequency: Float
) {
    NATURAL("natural", "Natural", 1.0f, 1.0f),
    PLAYFUL("playful", "Playful", 1.35f, 0.55f),
    CALM("calm", "Calm", 0.68f, 1.45f),
    EDGE_PERCH("edge_perch", "Edge Perch", 0.90f, 1.85f);

    companion object {
        fun fromId(id: String?): MovementMode =
            entries.firstOrNull { it.id == id } ?: NATURAL
    }
}
