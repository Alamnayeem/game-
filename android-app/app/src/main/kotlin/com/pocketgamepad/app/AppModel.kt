package com.pocketgamepad.app

import android.content.Context
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.pocketgamepad.app.input.ControllerEngine
import com.pocketgamepad.app.input.InputSink
import com.pocketgamepad.app.model.*
import com.pocketgamepad.app.net.ConnConfig
import com.pocketgamepad.app.net.ConnectionManager
import com.pocketgamepad.app.net.Pairing
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import java.io.File

class AppModel(ctx: Context) {
    private val prefs = ctx.getSharedPreferences("pocketgamepad", Context.MODE_PRIVATE)
    val store = ProfileStore(File(ctx.filesDir, "profiles"))
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    val conn = ConnectionManager(scope)
    var hapticCallback: (() -> Unit)? = null

    val engine = ControllerEngine(object : InputSink {
        override fun key(vk: Int, down: Boolean) = conn.client.key(vk, down)
        override fun mouseButton(button: Int, down: Boolean) = conn.client.mouseButton(button, down)
        override fun scroll(delta: Int) = conn.client.scroll(delta)
        override fun axis(id: Int, value: Int) = conn.client.axis(id, value)
        override fun mouseMove(dx: Int, dy: Int) = conn.client.mouseMove(dx, dy)
        override fun haptic() { this@AppModel.hapticCallback?.invoke() }
    })

    // ---- connection settings ------------------------------------------------
    var mode by mutableStateOf(prefs.getString("mode", "wifi") ?: "wifi")
    var host by mutableStateOf(prefs.getString("host", "") ?: "")
    var port by mutableStateOf(prefs.getString("port", "38600") ?: "38600")
    var code by mutableStateOf(prefs.getString("code", "") ?: "")
    var message by mutableStateOf<String?>(null)

    // ---- profiles / editor --------------------------------------------------
    var profiles by mutableStateOf<List<Profile>>(emptyList())
    var current by mutableStateOf<Profile?>(null)
    var selectedId by mutableStateOf<String?>(null)
    var canUndo by mutableStateOf(false)
    var canRedo by mutableStateOf(false)
    var settings by mutableStateOf(loadSettings())
    private val undoStack = ArrayDeque<Profile>()
    private val redoStack = ArrayDeque<Profile>()
    private var tweaking = false

    init {
        conn.onConnected = { engine.releaseAll(); current?.let { conn.client.profile(it.name) } }
        if (store.list().isEmpty()) Presets.names.forEach { store.save(Presets.create(it)) }
        refresh()
    }

    fun refresh() { profiles = store.list() }

    private fun loadSettings() = Settings(
        haptic = prefs.getBoolean("haptic", true), opacity = prefs.getFloat("opacity", 1f),
        sizeScale = prefs.getFloat("sizeScale", 1f), margin = prefs.getFloat("margin", 0.02f), theme = prefs.getInt("theme", 0))

    fun updateSettings(s: Settings) {
        settings = s
        prefs.edit().putBoolean("haptic", s.haptic).putFloat("opacity", s.opacity)
            .putFloat("sizeScale", s.sizeScale).putFloat("margin", s.margin).putInt("theme", s.theme).apply()
    }

    // ---- connection ---------------------------------------------------------
    fun applyPairing(p: Pairing) { mode = "wifi"; host = p.host; port = p.port.toString(); code = p.code; saveConn() }

    private fun saveConn() { prefs.edit().putString("mode", mode).putString("host", host).putString("port", port).putString("code", code).apply() }

    fun connect() {
        val c = code.trim().uppercase()
        val p = port.trim().toIntOrNull()
        val h = if (mode == "usb") "127.0.0.1" else host.trim()
        message = when {
            h.isEmpty() -> "Enter the PC address (or scan the QR code)"
            p == null || p !in 1..65535 -> "Port must be 1-65535"
            c.length != 12 -> "Pairing code must be 12 characters"
            else -> null
        }
        if (message != null) return
        code = c; saveConn()
        engine.releaseAll()
        conn.start(ConnConfig(h, p!!, c, Build.MODEL ?: "Android"))
    }

    fun disconnect() { conn.stop(); engine.releaseAll() }

    fun shutdown() { conn.stop(); engine.releaseAll(); scope.cancel() }

    // ---- profile list operations -----------------------------------------------
    fun open(p: Profile) { current = p; undoStack.clear(); redoStack.clear(); tweaking = false; selectedId = null; flags(); conn.client.profile(p.name) }

    fun newProfile(preset: String) {
        val p = Presets.create(preset); store.save(p.copy(name = store.uniqueName(p.name))); refresh()
    }
    fun deleteProfile(id: String) { store.delete(id); refresh() }
    fun duplicateProfile(p: Profile) {
        store.save(p.copy(id = newId(), name = store.uniqueName(p.name + " copy"), controls = p.controls.map { it.copy(id = newId()) })); refresh()
    }
    fun renameProfile(p: Profile, name: String) {
        val n = name.trim().take(40); if (n.isNotEmpty()) { store.save(p.copy(name = n)); refresh() }
    }
    fun importText(text: String): Boolean = try {
        if (text.length > 1_000_000) throw ProfileFormatException("File too large")
        val p = ProfileJson.fromJson(text, regenerateIds = true)
        store.save(p.copy(name = store.uniqueName(p.name))); refresh(); message = "Imported '${p.name}'"; true
    } catch (e: ProfileFormatException) { message = "Import failed: ${e.message}"; false }

    // ---- editor operations -----------------------------------------------------
    private fun flags() { canUndo = undoStack.isNotEmpty(); canRedo = redoStack.isNotEmpty() }

    private fun pushUndo() {
        current?.let { undoStack.addLast(it); if (undoStack.size > 60) undoStack.removeFirst(); redoStack.clear() }
        flags()
    }

    /** Discrete edit: one undo step. */
    fun change(f: (Profile) -> Profile) { val c = current ?: return; pushUndo(); tweaking = false; current = f(c) }

    /** Continuous edit (drag, slider, typing): a single undo step until [endLive]. */
    fun live(f: (Profile) -> Profile) { val c = current ?: return; if (!tweaking) { pushUndo(); tweaking = true }; current = f(c) }
    fun endLive() { tweaking = false }

    fun update(id: String, f: (ControlSpec) -> ControlSpec) = change { p -> p.copy(controls = p.controls.map { if (it.id == id) f(it) else it }) }
    fun liveUpdate(id: String, f: (ControlSpec) -> ControlSpec) = live { p -> p.copy(controls = p.controls.map { if (it.id == id) f(it) else it }) }

    fun undo() { val c = current ?: return; val u = undoStack.removeLastOrNull() ?: return; redoStack.addLast(c); current = u; tweaking = false; flags() }
    fun redo() { val c = current ?: return; val r = redoStack.removeLastOrNull() ?: return; undoStack.addLast(c); current = r; tweaking = false; flags() }

    fun addControl(c: ControlSpec) { change { it.copy(controls = it.controls + c) }; selectedId = c.id }
    fun deleteSelected() { val id = selectedId ?: return; change { p -> p.copy(controls = p.controls.filter { it.id != id }) }; selectedId = null }
    fun duplicateSelected() {
        val c = current?.controls?.firstOrNull { it.id == selectedId } ?: return
        addControl(c.copy(id = newId(), cx = (c.cx + 0.05f).coerceAtMost(1f), cy = (c.cy + 0.05f).coerceAtMost(1f), locked = false))
    }
    fun saveCurrent() { current?.let { store.save(it); refresh() } }
    /** Reload the last saved version (discard edits) as a single undoable step. */
    fun resetToSaved() {
        val c = current ?: return
        val saved = store.list().firstOrNull { it.id == c.id } ?: return
        change { saved }; selectedId = null
    }
}
