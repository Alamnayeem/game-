package com.floatingfriends.app.data

import android.content.Context
import android.content.SharedPreferences
import com.floatingfriends.app.character.CharacterType
import com.floatingfriends.app.character.MovementMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class PreferencesRepository(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private fun loadSettings(): AppSettings {
        return AppSettings(
            butterfly = loadCharacterConfig(CharacterType.BUTTERFLY),
            bird = loadCharacterConfig(CharacterType.BIRD),
            powerMode = PowerMode.fromId(prefs.getString(KEY_POWER_MODE, PowerMode.BALANCED.id)),
            quickControlEnabled = prefs.getBoolean(KEY_QUICK_CONTROL, true),
            showNotificationActions = prefs.getBoolean(KEY_SHOW_NOTIFICATION_ACTIONS, true),
            autoStartOnBoot = prefs.getBoolean(KEY_AUTO_START_ON_BOOT, false)
        )
    }

    private fun loadCharacterConfig(type: CharacterType): CharacterConfig {
        val prefix = type.prefKey
        val defaultConfig = AppSettings().configFor(type)
        return CharacterConfig(
            type = type,
            enabled = prefs.getBoolean("${prefix}_enabled", defaultConfig.enabled),
            instanceCount = prefs.getInt("${prefix}_count", defaultConfig.instanceCount).coerceIn(1, 5),
            sizeScale = prefs.getFloat("${prefix}_size", defaultConfig.sizeScale).coerceIn(0.5f, 1.8f),
            moveSpeed = prefs.getFloat("${prefix}_move_speed", defaultConfig.moveSpeed).coerceIn(0.4f, 2.0f),
            animSpeed = prefs.getFloat("${prefix}_anim_speed", defaultConfig.animSpeed).coerceIn(0.5f, 2.0f),
            opacity = prefs.getFloat("${prefix}_opacity", defaultConfig.opacity).coerceIn(0.25f, 1.0f),
            movementMode = MovementMode.fromId(
                prefs.getString("${prefix}_mode", defaultConfig.movementMode.id)
            ),
            tapReactionEnabled = prefs.getBoolean("${prefix}_tap", true),
            doubleTapReactionEnabled = prefs.getBoolean("${prefix}_double_tap", true),
            longPressMenuEnabled = prefs.getBoolean("${prefix}_long_press", true),
            dragEnabled = prefs.getBoolean("${prefix}_drag", true)
        )
    }

    fun updateCharacterConfig(config: CharacterConfig) {
        val prefix = config.type.prefKey
        prefs.edit().apply {
            putBoolean("${prefix}_enabled", config.enabled)
            putInt("${prefix}_count", config.instanceCount.coerceIn(1, 5))
            putFloat("${prefix}_size", config.sizeScale.coerceIn(0.5f, 1.8f))
            putFloat("${prefix}_move_speed", config.moveSpeed.coerceIn(0.4f, 2.0f))
            putFloat("${prefix}_anim_speed", config.animSpeed.coerceIn(0.5f, 2.0f))
            putFloat("${prefix}_opacity", config.opacity.coerceIn(0.25f, 1.0f))
            putString("${prefix}_mode", config.movementMode.id)
            putBoolean("${prefix}_tap", config.tapReactionEnabled)
            putBoolean("${prefix}_double_tap", config.doubleTapReactionEnabled)
            putBoolean("${prefix}_long_press", config.longPressMenuEnabled)
            putBoolean("${prefix}_drag", config.dragEnabled)
            apply()
        }
        val current = _settings.value
        _settings.value = when (config.type) {
            CharacterType.BUTTERFLY -> current.copy(butterfly = config)
            CharacterType.BIRD -> current.copy(bird = config)
        }
    }

    fun updateGlobalSettings(
        powerMode: PowerMode = _settings.value.powerMode,
        quickControlEnabled: Boolean = _settings.value.quickControlEnabled,
        showNotificationActions: Boolean = _settings.value.showNotificationActions,
        autoStartOnBoot: Boolean = _settings.value.autoStartOnBoot
    ) {
        prefs.edit().apply {
            putString(KEY_POWER_MODE, powerMode.id)
            putBoolean(KEY_QUICK_CONTROL, quickControlEnabled)
            putBoolean(KEY_SHOW_NOTIFICATION_ACTIONS, showNotificationActions)
            putBoolean(KEY_AUTO_START_ON_BOOT, autoStartOnBoot)
            apply()
        }
        _settings.value = _settings.value.copy(
            powerMode = powerMode,
            quickControlEnabled = quickControlEnabled,
            showNotificationActions = showNotificationActions,
            autoStartOnBoot = autoStartOnBoot
        )
    }

    fun restoreDefaults() {
        prefs.edit().clear().apply()
        _settings.value = AppSettings()
    }

    companion object {
        private const val PREFS_NAME = "floating_friends_prefs"
        private const val KEY_POWER_MODE = "global_power_mode"
        private const val KEY_QUICK_CONTROL = "global_quick_control"
        private const val KEY_SHOW_NOTIFICATION_ACTIONS = "global_show_notif_actions"
        private const val KEY_AUTO_START_ON_BOOT = "global_auto_start_boot"

        // Runtime service status flow shared across Activity and OverlayService
        private val _overlayStatus = MutableStateFlow(OverlayStatus())
        val overlayStatus: StateFlow<OverlayStatus> = _overlayStatus.asStateFlow()

        fun publishOverlayStatus(status: OverlayStatus) {
            _overlayStatus.value = status
        }
    }
}
