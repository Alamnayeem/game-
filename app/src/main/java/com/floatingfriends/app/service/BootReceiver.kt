package com.floatingfriends.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.floatingfriends.app.data.PreferencesRepository

/**
 * Respects user preference: only restarts overlays on device boot if
 * the user explicitly enabled autoStartOnBoot AND overlay permission is granted.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_LOCKED_BOOT_COMPLETED) {
            val repo = PreferencesRepository(context)
            if (repo.settings.value.autoStartOnBoot && Settings.canDrawOverlays(context)) {
                OverlayService.startOverlay(context)
            }
        }
    }
}
