package com.pocketgamepad.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.pocketgamepad.app.model.*

private val SWATCHES = listOf(0xFF00E5FF, 0xFFFF5252, 0xFF69F0AE, 0xFFB388FF, 0xFFFFC107, 0xFF2196F3, 0xFFF44336, 0xFF4CAF50, 0xFFFFFFFF)
    .map { it.toInt() }

@Composable
private fun SliderRow(label: String, value: Float, range: ClosedFloatingPointRange<Float>, fmt: (Float) -> String, onChange: (Float) -> Unit, onDone: () -> Unit) {
    Column {
        Text("$label: ${fmt(value)}", style = MaterialTheme.typography.labelMedium)
        Slider(value = value.coerceIn(range.start, range.endInclusive), onValueChange = onChange, onValueChangeFinished = onDone, valueRange = range)
    }
}

@Composable
private fun ActionPicker(label: String, keysOnly: Boolean, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }) { Text(label) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (!keysOnly) {
                listOf(Actions.MOUSE_LEFT, Actions.MOUSE_RIGHT, Actions.MOUSE_MIDDLE, Actions.SCROLL_UP, Actions.SCROLL_DOWN).forEach { a ->
                    DropdownMenuItem(text = { Text(Actions.label(a)) }, onClick = { open = false; onPick(a) })
                }
            }
            Actions.keys.forEach { (name, vk) ->
                DropdownMenuItem(text = { Text(name) }, onClick = { open = false; onPick(Actions.key(vk)) })
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditorPanel(app: AppModel, onExit: () -> Unit, modifier: Modifier = Modifier) {
    val profile = app.current ?: return
    val sel = profile.controls.firstOrNull { it.id == app.selectedId }
    var confirmDiscard by remember { mutableStateOf(false) }

    Column(modifier.background(Color(0xFF15151C)).padding(10.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Editing: ${profile.name}", style = MaterialTheme.typography.titleMedium)
        Text("Drag controls on the left. Tap one to edit it.", style = MaterialTheme.typography.bodySmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onClick = { app.undo() }, enabled = app.canUndo) { Text("Undo") }
            OutlinedButton(onClick = { app.redo() }, enabled = app.canRedo) { Text("Redo") }
            OutlinedButton(onClick = { app.resetToSaved() }) { Text("Reset") }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(onClick = { app.saveCurrent(); onExit() }) { Text("Save & play-lock") }
            OutlinedButton(onClick = { confirmDiscard = true }) { Text("Discard") }
        }
        HorizontalDivider()
        Text("Add control", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onClick = { app.addControl(ControlSpec(label = "?", actions = listOf(Actions.key("Space")))) }) { Text("Button") }
            OutlinedButton(onClick = { app.addControl(ControlSpec(type = ControlType.STICK, label = "L", size = 0.36f, opacity = 0.7f)) }) { Text("Stick") }
            OutlinedButton(onClick = { app.addControl(ControlSpec(type = ControlType.DPAD, size = 0.3f, opacity = 0.7f, actions = listOf("K:38", "K:40", "K:37", "K:39"))) }) { Text("D-pad") }
            OutlinedButton(onClick = { app.addControl(ControlSpec(type = ControlType.MOUSEPAD, label = "MOUSE", size = 0.4f, aspect = 1.6f, shape = Shape.ROUNDED, opacity = 0.5f)) }) { Text("Mouse pad") }
        }
        HorizontalDivider()
        if (sel == null) {
            Text("No control selected.", style = MaterialTheme.typography.bodyMedium)
        } else {
            val id = sel.id
            Text("Selected: ${sel.type.name.lowercase()}", style = MaterialTheme.typography.labelLarge)
            OutlinedTextField(
                value = sel.label, onValueChange = { v -> app.liveUpdate(id) { it.copy(label = v.take(12)) } },
                label = { Text("Label") }, singleLine = true, keyboardOptions = KeyboardOptions.Default)
            SliderRow("Size", sel.size, 0.08f..0.6f, { "%.0f%%".format(it * 100) }, { v -> app.liveUpdate(id) { it.copy(size = v) } }, { app.endLive() })
            if (sel.type == ControlType.BUTTON || sel.type == ControlType.MOUSEPAD)
                SliderRow("Width ratio", sel.aspect, 0.5f..3f, { "%.1f".format(it) }, { v -> app.liveUpdate(id) { it.copy(aspect = v) } }, { app.endLive() })
            SliderRow("Opacity", sel.opacity, 0.1f..1f, { "%.0f%%".format(it * 100) }, { v -> app.liveUpdate(id) { it.copy(opacity = v) } }, { app.endLive() })

            Text("Colour", style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { app.update(id) { it.copy(color = 0) } }) { Text("Theme") }
                SWATCHES.forEach { col -> Box(Modifier.size(30.dp).background(Color(col), CircleShape).clickable { app.update(id) { it.copy(color = col) } }) }
            }

            when (sel.type) {
                ControlType.BUTTON -> {
                    Text("Shape", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Shape.values().forEach { s -> FilterChip(selected = sel.shape == s, onClick = { app.update(id) { it.copy(shape = s) } }, label = { Text(s.name.lowercase()) }) }
                    }
                    Text("Keys / mouse (tap to remove; add several for a combo)", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        sel.actions.forEachIndexed { i, a ->
                            FilterChip(selected = true, onClick = { app.update(id) { it.copy(actions = it.actions.filterIndexed { j, _ -> j != i }) } }, label = { Text(Actions.label(a) + " ✕") })
                        }
                    }
                    if (sel.actions.size < 6) ActionPicker("+ Add key / mouse", false) { a -> app.update(id) { it.copy(actions = it.actions + a) } }
                    Text("Press mode", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PressMode.values().forEach { m -> FilterChip(selected = sel.mode == m, onClick = { app.update(id) { it.copy(mode = m) } }, label = { Text(m.name.lowercase()) }) }
                    }
                    if (sel.mode == PressMode.TURBO)
                        SliderRow("Turbo interval", sel.turboMs.toFloat(), 40f..500f, { "%.0f ms".format(it) }, { v -> app.liveUpdate(id) { it.copy(turboMs = v.toInt()) } }, { app.endLive() })
                }
                ControlType.STICK -> {
                    Text("Stick role", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = sel.axisPair == 0, onClick = { app.update(id) { it.copy(axisPair = 0) } }, label = { Text("Move (WASD)") })
                        FilterChip(selected = sel.axisPair == 1, onClick = { app.update(id) { it.copy(axisPair = 1) } }, label = { Text("Look (mouse)") })
                    }
                    SliderRow("Dead zone", sel.deadZone, 0f..0.6f, { "%.0f%%".format(it * 100) }, { v -> app.liveUpdate(id) { it.copy(deadZone = v) } }, { app.endLive() })
                    SliderRow("Sensitivity", sel.sensitivity, 0.3f..2.5f, { "%.2f".format(it) }, { v -> app.liveUpdate(id) { it.copy(sensitivity = v) } }, { app.endLive() })
                    SliderRow("Range", sel.range, 0.5f..1.5f, { "%.2f".format(it) }, { v -> app.liveUpdate(id) { it.copy(range = v) } }, { app.endLive() })
                    Row { Switch(checked = sel.invertX, onCheckedChange = { c -> app.update(id) { it.copy(invertX = c) } }); Text("  Invert X") }
                    Row { Switch(checked = sel.invertY, onCheckedChange = { c -> app.update(id) { it.copy(invertY = c) } }); Text("  Invert Y") }
                }
                ControlType.DPAD -> {
                    val keys = (0..3).map { sel.actions.getOrNull(it) ?: listOf("K:38", "K:40", "K:37", "K:39")[it] }
                    listOf("Up", "Down", "Left", "Right").forEachIndexed { i, n ->
                        ActionPicker("$n: ${Actions.label(keys[i])}", true) { a -> app.update(id) { c -> c.copy(actions = keys.mapIndexed { j, k -> if (j == i) a else k }) } }
                    }
                }
                ControlType.MOUSEPAD -> {
                    SliderRow("Pointer speed", sel.sensitivity, 0.3f..4f, { "%.2f".format(it) }, { v -> app.liveUpdate(id) { it.copy(sensitivity = v) } }, { app.endLive() })
                    Text("Tap = left click. Drag = move pointer.", style = MaterialTheme.typography.bodySmall)
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = { app.update(id) { it.copy(visible = !it.visible) } }) { Text(if (sel.visible) "Hide" else "Show") }
                OutlinedButton(onClick = { app.update(id) { it.copy(locked = !it.locked) } }) { Text(if (sel.locked) "Unlock" else "Lock") }
                OutlinedButton(onClick = { app.duplicateSelected() }) { Text("Duplicate") }
                OutlinedButton(onClick = { app.deleteSelected() }) { Text("Delete") }
            }
        }
    }
    if (confirmDiscard) AlertDialog(
        onDismissRequest = { confirmDiscard = false },
        title = { Text("Discard changes?") }, text = { Text("Edits since the last save will be lost.") },
        confirmButton = { TextButton(onClick = { confirmDiscard = false; app.refresh(); onExit() }) { Text("Discard") } },
        dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Keep editing") } })
}
