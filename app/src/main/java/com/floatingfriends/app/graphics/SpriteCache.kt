package com.floatingfriends.app.graphics

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.floatingfriends.app.R
import com.floatingfriends.app.character.SpriteCategory

/**
 * Shared, memory-conscious sprite frame cache.
 * Multiple instances of Butterfly or Bird share the exact same decoded Bitmaps,
 * avoiding duplicate heap allocations and preventing memory leaks.
 */
class SpriteCache(private val context: Context) {

    private val framesByCategory = mutableMapOf<SpriteCategory, List<Bitmap>>()
    private val decodeOptions = BitmapFactory.Options().apply {
        inPreferredConfig = Bitmap.Config.ARGB_8888
        inScaled = false
    }

    fun getFrame(category: SpriteCategory, index: Int): Bitmap? {
        val list = framesByCategory.getOrPut(category) {
            loadCategory(category)
        }
        if (list.isEmpty()) return null
        return list[((index % list.size) + list.size) % list.size]
    }

    private fun loadCategory(category: SpriteCategory): List<Bitmap> {
        val resIds = when (category) {
            SpriteCategory.BUTTERFLY_FLAP -> intArrayOf(
                R.drawable.butterfly_frame_0,
                R.drawable.butterfly_frame_1,
                R.drawable.butterfly_frame_2,
                R.drawable.butterfly_frame_3,
                R.drawable.butterfly_frame_4,
                R.drawable.butterfly_frame_5,
                R.drawable.butterfly_frame_6,
                R.drawable.butterfly_frame_7
            )
            SpriteCategory.BIRD_IDLE -> intArrayOf(
                R.drawable.bird_idle_0,
                R.drawable.bird_idle_1,
                R.drawable.bird_idle_2,
                R.drawable.bird_idle_3
            )
            SpriteCategory.BIRD_FLY -> intArrayOf(
                R.drawable.bird_fly_0,
                R.drawable.bird_fly_1,
                R.drawable.bird_fly_2,
                R.drawable.bird_fly_3,
                R.drawable.bird_fly_4,
                R.drawable.bird_fly_5
            )
            SpriteCategory.BIRD_WALK -> intArrayOf(
                R.drawable.bird_walk_0,
                R.drawable.bird_walk_1,
                R.drawable.bird_walk_2,
                R.drawable.bird_walk_3
            )
            SpriteCategory.BIRD_HOP -> intArrayOf(
                R.drawable.bird_hop_0,
                R.drawable.bird_hop_1,
                R.drawable.bird_hop_2
            )
            SpriteCategory.BIRD_LOOK -> intArrayOf(
                R.drawable.bird_look_0,
                R.drawable.bird_look_1,
                R.drawable.bird_look_2
            )
        }

        return resIds.mapNotNull { resId ->
            BitmapFactory.decodeResource(context.resources, resId, decodeOptions)
        }
    }

    fun clear() {
        val seen = HashSet<Bitmap>()
        framesByCategory.values.forEach { list ->
            list.forEach { bmp ->
                if (seen.add(bmp) && !bmp.isRecycled) {
                    bmp.recycle()
                }
            }
        }
        framesByCategory.clear()
    }
}
