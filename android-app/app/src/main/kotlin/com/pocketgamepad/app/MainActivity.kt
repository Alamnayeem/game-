package com.pocketgamepad.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

class MainActivity : ComponentActivity() {
    private lateinit var app: AppModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        app = AppModel(applicationContext)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFF00E5FF), onPrimary = Color.Black, background = Color(0xFF0B0B10), surface = Color(0xFF1A1A22))) {
                Root(app)
            }
        }
    }

    /** Never leave keys held on the PC when the app is hidden. */
    override fun onPause() { app.engine.releaseAll(); super.onPause() }
    override fun onDestroy() { if (isFinishing) app.shutdown(); super.onDestroy() }
}

@Composable
private fun Root(app: AppModel) {
    var screen by remember { mutableStateOf("home") }
    val view = LocalView.current
    LaunchedEffect(screen) {
        val w = (view.context as android.app.Activity).window
        val c = WindowCompat.getInsetsController(w, view)
        if (screen == "home") c.show(WindowInsetsCompat.Type.systemBars())
        else { c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE; c.hide(WindowInsetsCompat.Type.systemBars()) }
    }
    BackHandler(enabled = screen != "home") { if (screen == "edit") app.refresh(); screen = "home" }
    when (screen) {
        "play" -> ControllerScreen(app, edit = false) { screen = "home" }
        "edit" -> ControllerScreen(app, edit = true) { screen = "home" }
        else -> HomeScreen(app, onPlay = { screen = "play" }, onEdit = { screen = "edit" })
    }
}
