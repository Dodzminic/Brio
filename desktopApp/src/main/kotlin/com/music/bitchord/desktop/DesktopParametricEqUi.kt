package com.music.bitchord.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.desktop.refined.BrioChevron
import com.music.bitchord.desktop.refined.BrioMenu
import com.music.bitchord.desktop.refined.BrioSwitch
import com.music.bitchord.desktop.refined.DesktopAlert
import com.music.bitchord.desktop.refined.DialogAction
import com.music.bitchord.desktop.refined.brioChoices
import com.music.bitchord.desktop.refined.brioClick
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.file.Files
import java.util.Locale
import kotlin.math.abs

/** The equalizer's third tab: filters placed anywhere, with the curve they really make. */
@Composable
internal fun ParametricTab() {
    val tuning by DesktopEqualizerSettings.tuning.collectAsState()
    val saved = DesktopEqualizerSettings.savedTunings.collectAsState().value.filterNot(GraphicEq::owns)
    var chosen by remember { mutableStateOf<Int?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    var naming by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<Removal?>(null) }
    val scope = rememberCoroutineScope()
    val rate = DesktopPlayerHost.pipeline.collectAsState().value.outputSampleRateHz ?: 48_000
    val inset = Modifier.padding(horizontal = panelInset(22.dp))

    fun change(filter: ParametricFilter, save: Boolean = true) =
        DesktopEqualizerSettings.setTuning(tuning.copy(filters = tuning.filters.map { if (it.id == filter.id) filter else it }), save)

    Column(Modifier.padding(top = 14.dp)) {
        ResponseGraph(tuning, rate, chosen, { chosen = it }, inset.fillMaxWidth().height(230.dp)) { filter, done ->
            // Read afresh: a drag outlives the composition it began in.
            val now = DesktopEqualizerSettings.tuning.value
            DesktopEqualizerSettings.setTuning(now.copy(filters = now.filters.map { if (it.id == filter.id) filter else it }), done)
        }
        Text(
            "Drag a point to move a filter. The wheel over the graph makes the chosen one wider or narrower.",
            inset.padding(top = 8.dp), DesktopSecondary, style = MaterialTheme.typography.bodySmall,
        )
        Column(inset.padding(top = 10.dp), Arrangement.spacedBy(6.dp)) {
            tuning.filters.forEachIndexed { at, filter ->
                FilterRow(at + 1, filter, filter.id == chosen, { chosen = filter.id }, ::change) {
                    DesktopEqualizerSettings.setTuning(tuning.copy(filters = tuning.filters - filter))
                }
            }
        }
        Row(inset.fillMaxWidth().padding(top = 10.dp).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
            DialogAction("Add filter", {
                val id = (tuning.filters.maxOfOrNull { it.id } ?: 0) + 1
                DesktopEqualizerSettings.setTuning(tuning.copy(filters = tuning.filters + ParametricFilter(id, ParametricKind.PEAK, freeSpot(tuning), 0.0, 1.0)))
                chosen = id
            }, tuning.filters.size < ParametricTuning.MAX_FILTERS)
            DialogAction("Save as…", { naming = true }, tuning.filters.isNotEmpty())
            DialogAction("Import", {
                scope.launch { importTuning { DesktopEqualizerSettings.setTuning(it); chosen = null }?.let { note = it } }
            })
            DialogAction("Export", {
                scope.launch { exportTuning(tuning)?.let { note = it } }
            }, tuning.filters.isNotEmpty())
            DialogAction("Reset", { DesktopEqualizerSettings.setTuning(ParametricTuning()); chosen = null; note = null }, tuning != ParametricTuning())
        }
        note?.let { Text(it, inset.padding(top = 6.dp), PanelInk, style = MaterialTheme.typography.bodySmall) }
        if (tuning.source.isNotBlank()) Text(
            "From ${tuning.source}. Tunings from AutoEq are by Jaakko Pasanen and the people who measured each headphone.",
            inset.padding(top = 6.dp), DesktopSecondary, style = MaterialTheme.typography.bodySmall,
        )

        if (saved.isNotEmpty()) Row(inset.fillMaxWidth().padding(top = 8.dp).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            saved.forEach { kept ->
                val on = kept.name == tuning.name && kept.filters == tuning.filters
                Row(
                    Modifier.clip(CircleShape).background(PanelInk.copy(alpha = if (on) 0.16f else 0.06f))
                        .clickable { DesktopEqualizerSettings.setTuning(kept); chosen = null }.padding(start = 12.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(kept.name, color = PanelInk, style = MaterialTheme.typography.bodySmall)
                    IconButton({ removing = Removal(kept.name) { DesktopEqualizerSettings.deleteTuning(kept) } }, Modifier.size(28.dp)) {
                        Icon(Icons.Rounded.Close, "Delete ${kept.name}", tint = DesktopSecondary, modifier = Modifier.size(14.dp))
                    }
                }
            }
        }

        PreampControls(tuning, inset) { value, save -> DesktopEqualizerSettings.setTuning(value, save) }
    }
    removing?.let { RemovalQuestion(it) { removing = null } }
    if (naming) NameDialog("Save tuning", tuning.name, { naming = false }) { DesktopEqualizerSettings.saveTuning(it) }
}

/** Asks for a file and hands over the tuning in it. What came of it, in words; null when nobody chose a file. */
internal suspend fun importTuning(onRead: (ParametricTuning) -> Unit): String? {
    val file = DesktopFolderPicker.file("Import a parametric tuning", "AutoEq or Equalizer APO text", "txt") ?: return null
    val read = withContext(Dispatchers.IO) {
        runCatching {
            require(Files.size(file) < 1_000_000) { "too big" }
            ParametricText.read(Files.readString(file), file.fileName.toString().substringBeforeLast('.'))
        }.getOrNull()
    }
    return when {
        read == null -> "That file could not be read."
        read.tuning.filters.isEmpty() -> "No filters were found in that file."
        else -> {
            onRead(read.tuning)
            "${read.tuning.filters.size} filters imported" +
                if (read.skipped.isEmpty()) "." else ". ${read.skipped.size} could not be used: ${read.skipped.first()}"
        }
    }
}

/** Asks where to and writes [tuning] there. */
internal suspend fun exportTuning(tuning: ParametricTuning): String? {
    val name = tuning.name.ifBlank { "Brio tuning" }.replace(Regex("""[\\/:*?"<>|]"""), " ")
    val file = DesktopFolderPicker.save("Export this tuning", "$name.txt") ?: return null
    return withContext(Dispatchers.IO) {
        runCatching { Files.writeString(file, ParametricText.write(tuning)) }
    }.fold({ "Saved to ${file.fileName}." }, { "It could not be saved there." })
}

/** Preamp and clipping prevention, for either tuning made of filters. */
@Composable
internal fun PreampControls(tuning: ParametricTuning, modifier: Modifier, onChange: (ParametricTuning, save: Boolean) -> Unit) {
    val rate = DesktopPlayerHost.pipeline.collectAsState().value.outputSampleRateHz ?: 48_000
    Row(modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Prevent clipping", color = PanelInk, style = MaterialTheme.typography.bodyMedium)
            Text("Turns the music down by as much as the loudest boost.", color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
        }
        BrioSwitch(tuning.preventClipping, { onChange(tuning.copy(preventClipping = it), true) })
    }
    Row(modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Preamp", color = PanelInk, style = MaterialTheme.typography.bodyMedium)
        DesktopBareSlider(
            tuning.preampDb.toFloat(), { onChange(tuning.copy(preampDb = Math.round(it * 10) / 10.0), false) },
            Modifier.weight(1f).padding(horizontal = 12.dp), -24f..12f,
            onValueChangeFinished = { onChange(tuning, true) },
        )
        val used = tuning.effectivePreampDb(rate)
        Text(
            "%+.1f dB".format(tuning.preampDb) + if (abs(used - tuning.preampDb) > 0.05) " (%.1f used)".format(used) else "",
            color = DesktopSecondary, style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
internal fun NameDialog(title: String, initial: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val save = { if (name.isNotBlank()) { onSave(name); onDismiss() } }
    DesktopAlert(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                name, { name = it.take(32) }, Modifier.focusRequester(focus), singleLine = true, placeholder = { Text("Name") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { save() }),
            )
        },
        confirmButton = { DialogAction(DesktopStrings["d_save", "Save"], save, name.isNotBlank(), primary = true) },
        dismissButton = { DialogAction(DesktopStrings["d_cancel", "Cancel"], onDismiss) },
    )
}

@Composable
private fun FilterRow(number: Int, filter: ParametricFilter, chosen: Boolean, onChoose: () -> Unit, onChange: (ParametricFilter) -> Unit, onRemove: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(PanelInk.copy(alpha = if (chosen) 0.11f else 0.045f))
            .clickable(onClick = onChoose)
            .padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
    ) {
        Text("$number", Modifier.width(16.dp), DesktopSecondary, style = MaterialTheme.typography.labelMedium)
        Box(Modifier.weight(1f)) {
            var open by remember { mutableStateOf(false) }
            Row(
                Modifier.fillMaxWidth().brioClick(RoundedCornerShape(6.dp), pressScale = 0.98f) { open = true }.background(PanelInk.copy(alpha = 0.06f)).padding(start = 8.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(filter.kind.label, Modifier.weight(1f), PanelInk, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                BrioChevron(open, DesktopSecondary, Modifier.size(15.dp))
            }
            BrioMenu(open, { open = false }, brioChoices(ParametricKind.entries, filter.kind, { it.label }) { onChange(filter.copy(kind = it)) }, minWidth = 170.dp)
        }
        NumberField(filter.hz, "Hz", 0, 80) { onChange(filter.copy(hz = it)) }
        if (filter.kind.hasGain) NumberField(filter.gainDb, "dB", 1, 62) { onChange(filter.copy(gainDb = it)) } else Spacer(Modifier.width(62.dp))
        NumberField(filter.q, "Q", 2, 58) { onChange(filter.copy(q = it)) }
        BrioSwitch(filter.enabled, { onChange(filter.copy(enabled = it)) })
        IconButton(onRemove, Modifier.size(28.dp)) {
            Icon(Icons.Rounded.Close, "Remove filter $number", tint = DesktopSecondary, modifier = Modifier.size(14.dp))
        }
    }
}

/** A number that is typed: taken on Enter or when the field is left, put back when it is not a number. */
@Composable
private fun NumberField(value: Double, unit: String, decimals: Int, width: Int, onDone: (Double) -> Unit) {
    val shown = "%.${decimals}f".format(Locale.ROOT, value)
    var text by remember(shown) { mutableStateOf(shown) }
    val focus = LocalFocusManager.current
    fun take() {
        val typed = text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }
        if (typed != null && text != shown) onDone(typed)
        text = shown
    }
    Row(
        Modifier.width(width.dp).clip(RoundedCornerShape(6.dp)).background(PanelInk.copy(alpha = 0.06f)).padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicTextField(
            text, { text = it.take(8) }, Modifier.weight(1f).onFocusChanged { if (!it.isFocused) take() },
            textStyle = MaterialTheme.typography.bodySmall.copy(color = PanelInk, textAlign = TextAlign.End), singleLine = true,
            cursorBrush = SolidColor(PanelInk), keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        )
        Text(unit, Modifier.padding(start = 3.dp), DesktopSecondary, fontSize = 10.sp)
    }
}

