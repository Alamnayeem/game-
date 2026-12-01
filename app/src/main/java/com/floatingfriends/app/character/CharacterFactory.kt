package com.floatingfriends.app.character

object CharacterFactory {
    fun create(
        type: CharacterType,
        id: String,
        initialX: Float,
        initialY: Float,
        widthPx: Int,
        heightPx: Int
    ): FloatingCharacter {
        return when (type) {
            CharacterType.BUTTERFLY -> ButterflyCharacter(id, initialX, initialY, widthPx, heightPx)
            CharacterType.BIRD -> BirdCharacter(id, initialX, initialY, widthPx, heightPx)
        }
    }
}
