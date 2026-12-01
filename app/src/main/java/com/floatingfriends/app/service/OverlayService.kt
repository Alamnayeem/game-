package com.floatingfriends.app.service

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.floatingfriends.app.FloatingFriendsApp
import com.floatingfriends.app.R
import com.floatingfriends.app.character.CharacterType
import com.floatingfriends.app.engine.FloatingEngine
import com.floatingfriends.app.engine.QuickControlOverlay
import com.floatingfriends.app.ui.MainActivity
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class OverlayService : LifecycleService() {

    private lateinit var windowManager: WindowManager
    private lateinit var engine: FloatingEngine
    private lateinit var quickControl: QuickControlOverlay
    private var screenReceiverRegistered = false

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> engine.onScreenOff()
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> engine.onScreenOn()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()

        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }

        windowManager = getSystemService(WindowManager::class.java)
        val repo = (application as FloatingFriendsApp).preferencesRepository

        engine = FloatingEngine(
            context = this,
            windowManager = windowManager,
            onOpenAppRequested = { openMainApp() },
            onToggleCharacterTypeRequested = { type, enabled ->
                val current = repo.settings.value.configFor(type)
                repo.updateCharacterConfig(current.copy(enabled = enabled))
            }
        )

        quickControl = QuickControlOverlay(
            context = this,
            windowManager = windowManager,
            callbacks = object : QuickControlOverlay.Callbacks {
                override fun onTogglePause() = togglePause()
                override fun onToggleHide() = toggleHide()
                override fun onStopAll() = stopSelf()
                override fun onOpenApp() = openMainApp()
            }
        )

        startForegroundCompat(buildNotification())
        registerScreenReceiver()

        val initial = repo.settings.value
        engine.start(initial)
        if (initial.quickControlEnabled) {
            quickControl.show(engine.isPaused, engine.isHidden)
        }

        lifecycleScope.launch {
            repo.settings.collectLatest { updated ->
                engine.applySettings(updated)
                if (updated.quickControlEnabled) {
                    quickControl.show(engine.isPaused, engine.isHidden)
                } else {
                    quickControl.hide()
                }
                refreshNotification()
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }

        when (intent?.action) {
            ACTION_PAUSE -> {
                engine.setPaused(true)
                quickControl.updateState(engine.isPaused, engine.isHidden)
                refreshNotification()
            }
            ACTION_RESUME -> {
                engine.setPaused(false)
                quickControl.updateState(engine.isPaused, engine.isHidden)
                refreshNotification()
            }
            ACTION_TOGGLE_PAUSE -> togglePause()
            ACTION_TOGGLE_HIDE -> toggleHide()
            ACTION_HIDE -> {
                engine.setHidden(true)
                quickControl.updateState(engine.isPaused, engine.isHidden)
                refreshNotification()
            }
            ACTION_SHOW -> {
                engine.setHidden(false)
                quickControl.updateState(engine.isPaused, engine.isHidden)
                refreshNotification()
            }
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
        }
        return START_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (::engine.isInitialized) {
            engine.refreshDisplayBounds()
        }
    }

    override fun onDestroy() {
        if (screenReceiverRegistered) {
            try {
                unregisterReceiver(screenReceiver)
            } catch (_: Exception) {
            }
            screenReceiverRegistered = false
        }
        if (::quickControl.isInitialized) {
            quickControl.hide()
        }
        if (::engine.isInitialized) {
            engine.stopAndCleanup()
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent): IBinder? {
        return super.onBind(intent)
    }

    private fun togglePause() {
        engine.setPaused(!engine.isPaused)
        quickControl.updateState(engine.isPaused, engine.isHidden)
        refreshNotification()
    }

    private fun toggleHide() {
        engine.setHidden(!engine.isHidden)
        quickControl.updateState(engine.isPaused, engine.isHidden)
        refreshNotification()
    }

    private fun openMainApp() {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        startActivity(intent)
    }

    private fun registerScreenReceiver() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        registerReceiver(screenReceiver, filter)
        screenReceiverRegistered = true
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun refreshNotification() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        nm.notify(NOTIFICATION_ID, buildNotification())
    }

    private fun buildNotification(): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val repo = (application as FloatingFriendsApp).preferencesRepository
        val settings = repo.settings.value

        val statusText = when {
            engine.isHidden -> getString(R.string.notif_status_hidden)
            engine.isPaused -> getString(R.string.notif_status_paused)
            else -> getString(R.string.notif_status_active)
        }

        val builder = NotificationCompat.Builder(this, FloatingFriendsApp.CHANNEL_OVERLAY_SERVICE)
            .setSmallIcon(R.drawable.ic_notification_butterfly)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(statusText)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)

        if (settings.showNotificationActions) {
            val pauseActionIntent = PendingIntent.getService(
                this,
                1,
                Intent(this, OverlayService::class.java).apply {
                    action = if (engine.isPaused) ACTION_RESUME else ACTION_PAUSE
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val hideActionIntent = PendingIntent.getService(
                this,
                2,
                Intent(this, OverlayService::class.java).apply {
                    action = if (engine.isHidden) ACTION_SHOW else ACTION_HIDE
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val stopActionIntent = PendingIntent.getService(
                this,
                3,
                Intent(this, OverlayService::class.java).apply { action = ACTION_STOP },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            builder.addAction(
                0,
                if (engine.isPaused) getString(R.string.action_resume) else getString(R.string.action_pause),
                pauseActionIntent
            )
            builder.addAction(
                0,
                if (engine.isHidden) getString(R.string.action_show) else getString(R.string.action_hide),
                hideActionIntent
            )
            builder.addAction(0, getString(R.string.action_stop), stopActionIntent)
        }

        return builder.build()
    }

    companion object {
        private const val NOTIFICATION_ID = 1042

        const val ACTION_START = "com.floatingfriends.app.ACTION_START"
        const val ACTION_STOP = "com.floatingfriends.app.ACTION_STOP"
        const val ACTION_PAUSE = "com.floatingfriends.app.ACTION_PAUSE"
        const val ACTION_RESUME = "com.floatingfriends.app.ACTION_RESUME"
        const val ACTION_TOGGLE_PAUSE = "com.floatingfriends.app.ACTION_TOGGLE_PAUSE"
        const val ACTION_HIDE = "com.floatingfriends.app.ACTION_HIDE"
        const val ACTION_SHOW = "com.floatingfriends.app.ACTION_SHOW"
        const val ACTION_TOGGLE_HIDE = "com.floatingfriends.app.ACTION_TOGGLE_HIDE"

        fun startOverlay(context: Context) {
            val intent = Intent(context, OverlayService::class.java).apply {
                action = ACTION_START
            }
            context.startForegroundService(intent)
        }

        fun sendAction(context: Context, action: String) {
            val intent = Intent(context, OverlayService::class.java).apply {
                this.action = action
            }
            context.startService(intent)
        }

        fun stopOverlay(context: Context) {
            context.stopService(Intent(context, OverlayService::class.java))
        }
    }
}
