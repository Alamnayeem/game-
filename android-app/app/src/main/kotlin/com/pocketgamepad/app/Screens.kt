package com.pocketgamepad.app

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import com.pocketgamepad.app.model.*
import com.pocketgamepad.app.net.PairingUri
import com.pocketgamepad.app.net.PocketClient

/** Plain-language hints for the most common connection failures. */
fun diagnose(msg: String?, mode: String): String {
    val m = (msg ?: "").lowercase()
    return when {
        "wrong pairing" in m -> "The pairing code does not match. Copy the 12-character code from the PC receiver window."
        "busy" in m -> "The PC is already connected to another device or connection. Wait a moment, or disconnect the other one."
        "refused" in m -> if (mode == "usb") "Nothing is listening. Start the receiver, then on the PC run: adb reverse tcp:38600 tcp:38600"
            else "The PC refused the connection. Make sure the receiver is running and the port matches."
        "timed out" in m || "unreachable" in m || "no route" in m -> if (mode == "usb") "No reply. Check USB debugging is authorised and run: adb reverse tcp:38600 tcp:38600"
            else "No reply. Phone and PC must be on the same Wi-Fi/hotspot. Allow the receiver in Windows Firewall (Private network)."
        "unable to resolve" in m || "unknownhost" in m -> "That address is not valid. Use the PC's IP address such as 192.168.0.12."
        msg.isNullOrEmpty() -> ""
        else -> "Connection problem: $msg"
    }
}

@Composable
fun HomeScreen(app: AppModel, onPlay: () -> Unit, onEdit: () -> Unit) {
    val ctx = LocalContext.current
    val status by app.conn.status.collectAsState()
    var exportTarget by remember { mutableStateOf<Profile?>(null) }
    var renameTarget by remember { mutableStateOf<Profile?>(null) }

    val scan = rememberLauncherForActivityResult(ScanContract()) { r ->
        val txt = r.contents
        if (txt != null) {
            val p = PairingUri.parse(txt)
            if (p != null) { app.applyPairing(p); app.message = "Pairing code loaded. Tap Connect." } else app.message = "That QR code is not from Pocket Gamepad Receiver"
        }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val t = try { ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } } catch (e: Exception) { null }
            if (t == null) app.message = "Could not read that file" else app.importText(t)
        }
    }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val p = exportTarget
        if (uri != null && p != null) {
            try { ctx.contentResolver.openOutputStream(uri)?.use { it.write(ProfileJson.toJson(p).toByteArray(Charsets.UTF_8)) }; app.message = "Exported '${p.name}'" }
            catch (e: Exception) { app.message = "Export failed: ${e.message}" }
        }
    }

    Row(Modifier.fillMaxSize().background(Color(0xFF0B0B10)).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        // ---------------- left: connection + settings ----------------
        Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("POCKET GAMEPAD", style = MaterialTheme.typography.headlineSmall, color = Color(0xFF00E5FF))
            Card { Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Connection", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = app.mode == "wifi", onClick = { app.mode = "wifi" }, label = { Text("Wi-Fi") })
                    FilterChip(selected = app.mode == "usb", onClick = { app.mode = "usb" }, label = { Text("USB (ADB)") })
                }
                if (app.mode == "wifi") OutlinedTextField(app.host, { app.host = it }, label = { Text("PC IP address") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                else Text("USB: on the PC run  adb reverse tcp:38600 tcp:38600", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(app.port, { app.port = it.filter(Char::isDigit).take(5) }, label = { Text("Port") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                OutlinedTextField(app.code, { app.code = it.uppercase().take(12) }, label = { Text("Pairing code (12 characters)") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { scan.launch(ScanOptions().setPrompt("Scan the QR code in Pocket Gamepad Receiver").setBeepEnabled(false).setOrientationLocked(false)) }) { Text("Scan QR") }
                    val active = status.state == PocketClient.State.CONNECTED || status.state == PocketClient.State.CONNECTING
                    if (active) Button(onClick = { app.disconnect() }) { Text("Disconnect") } else Button(onClick = { app.connect() }) { Text("Connect") }
                }
                val (txt, col) = when (status.state) {
                    PocketClient.State.CONNECTED -> "Connected" to Color(0xFF69F0AE)
                    PocketClient.State.CONNECTING -> (if (status.attempt > 0) "Reconnecting (try ${status.attempt})…" else "Connecting…") to Color(0xFFFFC107)
                    PocketClient.State.FAILED -> "Failed" to Color(0xFFFF5252)
                    PocketClient.State.DISCONNECTED -> "Not connected" to Color.Gray
                }
                Text(txt, color = col, style = MaterialTheme.typography.titleSmall)
                val hint = diagnose(status.message, app.mode)
                if (hint.isNotEmpty()) Text(hint, style = MaterialTheme.typography.bodySmall)
                app.message?.let { Text(it, color = Color(0xFFFFC107), style = MaterialTheme.typography.bodySmall) }
            } }
            Card { Column(Modifier.padding(12.dp)) {
                val s = app.settings
                Text("Display & feel", style = MaterialTheme.typography.titleMedium)
                Row(verticalAlignment = Alignment.CenterVertically) { Switch(s.haptic, { app.updateSettings(s.copy(haptic = it)) }); Text("  Haptic feedback") }
                Text("Control opacity", style = MaterialTheme.typography.labelMedium)
                Slider(s.opacity, { app.updateSettings(s.copy(opacity = it)) }, valueRange = 0.3f..1f)
                Text("Button size", style = MaterialTheme.typography.labelMedium)
                Slider(s.sizeScale, { app.updateSettings(s.copy(sizeScale = it)) }, valueRange = 0.7f..1.4f)
                Text("Screen margin", style = MaterialTheme.typography.labelMedium)
                Slider(s.margin, { app.updateSettings(s.copy(margin = it)) }, valueRange = 0f..0.1f)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Themes.names.forEachIndexed { i, n -> FilterChip(selected = s.theme == i, onClick = { app.updateSettings(s.copy(theme = i)) }, label = { Text(n) }) }
                }
            } }
        }
        // ---------------- right: profiles ----------------
        Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Game profiles", style = MaterialTheme.typography.titleLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                var open by remember { mutableStateOf(false) }
                Box {
                    Button(onClick = { open = true }) { Text("New from preset ▾") }
                    DropdownMenu(open, { open = false }) {
                        Presets.names.forEach { n -> DropdownMenuItem(text = { Text(n) }, onClick = { open = false; app.newProfile(n) }) }
                    }
                }
                OutlinedButton(onClick = { importer.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }) { Text("Import JSON") }
            }
            app.profiles.forEach { p ->
                Card { Row(Modifier.padding(10.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Column(Modifier.weight(1f)) { Text(p.name, style = MaterialTheme.typography.titleSmall); Text("${p.controls.size} controls", style = MaterialTheme.typography.bodySmall) }
                    Button(onClick = { app.open(p); onPlay() }) { Text("Play") }
                    OutlinedButton(onClick = { app.open(p); onEdit() }) { Text("Edit") }
                    var menu by remember { mutableStateOf(false) }
                    Box {
                        TextButton(onClick = { menu = true }) { Text("⋮") }
                        DropdownMenu(menu, { menu = false }) {
                            DropdownMenuItem(text = { Text("Rename") }, onClick = { menu = false; renameTarget = p })
                            DropdownMenuItem(text = { Text("Duplicate") }, onClick = { menu = false; app.duplicateProfile(p) })
                            DropdownMenuItem(text = { Text("Export JSON") }, onClick = { menu = false; exportTarget = p; exporter.launch(p.name.replace(Regex("[^A-Za-z0-9 _-]"), "_") + ".json") })
                            DropdownMenuItem(text = { Text("Delete") }, onClick = { menu = false; app.deleteProfile(p.id) })
                        }
                    }
                } }
            }
        }
    }
    renameTarget?.let { p ->
        var name by remember(p.id) { mutableStateOf(p.name) }
        AlertDialog(onDismissRequest = { renameTarget = null }, title = { Text("Rename profile") },
            text = { OutlinedTextField(name, { name = it.take(40) }, singleLine = true) },
            confirmButton = { TextButton(onClick = { app.renameProfile(p, name); renameTarget = null }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { renameTarget = null }) { Text("Cancel") } })
    }
}

@Composable
fun ControllerScreen(app: AppModel, edit: Boolean, onExit: () -> Unit) {
    val profile = app.current ?: return
    Row(Modifier.fillMaxSize().background(Color(0xFF0B0B10))) {
        Box(Modifier.weight(1f).fillMaxHeight()) {
            AndroidView(
                factory = { c ->
                    ControllerView(c).also { v ->
                        v.attach(app)
                        v.onSelect = { app.selectedId = it }
                        v.onDrag = { id, x, y -> app.liveUpdate(id) { it.copy(cx = x, cy = y) } }
                        v.onDragEnd = { app.endLive() }
                    }
                },
                update = { v -> v.editMode = edit; v.setState(profile.controls, app.settings, app.selectedId) },
                modifier = Modifier.fillMaxSize())
            if (!edit) PlayOverlay(app, onExit)
        }
        if (edit) EditorPanel(app, onExit, Modifier.width(300.dp).fillMaxHeight())
    }
}

/** Small status pill. Long-press to leave play mode, so a stray tap can never close the controller. */
@Composable
private fun PlayOverlay(app: AppModel, onExit: () -> Unit) {
    val st by app.conn.status.collectAsState()
    val dot = when (st.state) { PocketClient.State.CONNECTED -> Color(0xFF69F0AE); PocketClient.State.CONNECTING -> Color(0xFFFFC107); else -> Color(0xFFFF5252) }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Surface(color = Color(0x66000000), shape = MaterialTheme.shapes.large, modifier = Modifier.padding(top = 4.dp).pointerInput(Unit) { detectTapGestures(onLongPress = { onExit() }) }) {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).background(dot, androidx.compose.foundation.shape.CircleShape))
                Text("  " + (if (st.state == PocketClient.State.CONNECTED) "Connected" else "Not connected") + " · hold to exit", style = MaterialTheme.typography.labelSmall, color = Color.White)
            }
        }
    }
}
