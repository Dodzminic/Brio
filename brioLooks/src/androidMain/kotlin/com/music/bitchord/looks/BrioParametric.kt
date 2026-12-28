package com.music.bitchord.looks

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.music.bitchord.desktop.ParametricFilter
import com.music.bitchord.desktop.ParametricKind
import com.music.bitchord.desktop.ParametricText
import com.music.bitchord.desktop.ParametricTuning
import com.music.bitchord.desktop.ResponseGraph
import com.music.bitchord.desktop.across
import com.music.bitchord.desktop.freeSpot
import com.music.bitchord.desktop.refined.BrioButton
import com.music.bitchord.desktop.refined.BrioIconButton
import com.music.bitchord.desktop.refined.BrioSwitch
import com.music.bitchord.desktop.refined.LocalBrioTokens
import com.music.bitchord.desktop.refined.NameAsked
import com.music.bitchord.desktop.refined.RefinedSlider
import com.music.bitchord.desktop.refined.StudioCaption
import com.music.bitchord.desktop.refined.StudioChoices
import com.music.bitchord.desktop.refined.StudioNote
import com.music.bitchord.desktop.refined.StudioSwitch
import com.music.bitchord.desktop.refined.brioClick
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * The PC's parametric equalizer: filters anywhere, with the curve they really make. [text] and [kept] are how the app
 * keeps them, one line for each tuning. [onChange] says whether to write it down: not while a point is still held.
 */
@Composable
fun BrioParametric(text: String, kept: String, sampleRate: Int?, onChange: (String, Boolean) -> Unit, onKept: (String) -> Unit, modifier: Modifier = Modifier) =
    BrioDress(MaterialTheme.colorScheme.surface.luminance() > 0.5f) {
        val tuning = remember(text) { ParametricText.decode(text) ?: ParametricTuning() }
        val own = remember(kept) { kept.lines().mapNotNull(ParametricText::decode) }
        val latest by rememberUpdatedState(tuning)
        fun set(to: ParametricTuning, save: Boolean = true) =
            onChange(ParametricText.encode(to.copy(filters = to.filters.map(ParametricFilter::clean).take(ParametricTuning.MAX_FILTERS))), save)
        fun change(filter: ParametricFilter, save: Boolean = true) =
            set(latest.copy(filters = latest.filters.map { if (it.id == filter.id) filter else it }), save)

        var chosen by rememberSaveable { mutableStateOf<Int?>(null) }
        var note by remember { mutableStateOf<String?>(null) }
        var naming by remember { mutableStateOf(false) }
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val read = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) scope.launch { note = import(context, uri) { set(it); chosen = null } }
        }
        val write = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
            if (uri != null) scope.launch {
                val done = withContext(Dispatchers.IO) { runCatching { context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(ParametricText.write(latest).toByteArray()) } }.isSuccess }
                note = if (done) "Saved." else "It could not be saved there."
            }
        }

        Column(modifier) {
            ResponseGraph(tuning, sampleRate ?: 48_000, chosen, { chosen = it }, Modifier.fillMaxWidth().height(230.dp)) { filter, done -> change(filter, done) }
            StudioNote("Drag a point to move a filter. Tap a filter below for its type, width and exact numbers.")
            StudioCaption("Start from")
            Strip(factoryTunings, tuning, { set(it); chosen = null })
            if (own.isNotEmpty()) {
                StudioCaption("Your own")
                Strip(own, tuning, { set(it); chosen = null }) { gone -> onKept((own - gone).joinToString("\n", transform = ParametricText::encode)) }
            }
            tuning.filters.forEachIndexed { at, filter ->
                Filter(at + 1, filter, filter.id == chosen, { chosen = if (chosen == filter.id) null else filter.id }, ::change) {
                    set(tuning.copy(filters = tuning.filters - filter)); chosen = null
                }
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 10.dp), Arrangement.spacedBy(8.dp)) {
                BrioButton("Add filter", {
                    val id = (tuning.filters.maxOfOrNull { it.id } ?: 0) + 1
                    set(tuning.copy(filters = tuning.filters + ParametricFilter(id, ParametricKind.PEAK, freeSpot(tuning), 0.0, 1.0)))
                    chosen = id
                }, primary = true, enabled = tuning.filters.size < ParametricTuning.MAX_FILTERS)
                BrioButton("Save as", { naming = true }, enabled = tuning.filters.isNotEmpty())
                BrioButton("Import", { read.launch(arrayOf("text/*", "application/octet-stream")) })
                BrioButton("Export", { write.launch(tuning.name.ifBlank { "Brio tuning" }.replace(Regex("""[\\/:*?"<>|]"""), " ") + ".txt") }, enabled = tuning.filters.isNotEmpty())
                BrioButton("Reset", { set(ParametricTuning()); chosen = null; note = null }, enabled = tuning != ParametricTuning())
            }
            note?.let { Text(it, color = LocalBrioTokens.current.text, style = MaterialTheme.typography.bodySmall) }
            if (tuning.source.isNotBlank()) StudioNote("From ${tuning.source}. Tunings from AutoEq are by Jaakko Pasanen and the people who measured each headphone.")

            StudioSwitch("Prevent clipping", "Turns the music down by as much as the loudest boost.", tuning.preventClipping) { set(tuning.copy(preventClipping = it)) }
            val used = tuning.effectivePreampDb(sampleRate ?: 48_000)
            Dial("Preamp", "%+.1f dB".format(tuning.preampDb) + if (abs(used - tuning.preampDb) > 0.05) " (%.1f used)".format(used) else "", tuning.preampDb.toFloat(), -24f..12f, { set(latest) }) {
                set(tuning.copy(preampDb = tenth(it)), false)
            }
        }
        if (naming) NameAsked("Save tuning", tuning.name, { naming = false }) { name ->
            val clean = com.music.bitchord.desktop.ownPresetName(name.replace(Regex("\\s"), " "), own.map { it.name })
            val named = tuning.copy(name = clean)
            set(named)
            onKept((own.filterNot { it.name.equals(clean, ignoreCase = true) } + named).joinToString("\n", transform = ParametricText::encode))
        }
    }

/** Reads the tuning in a chosen file and says what came of it. */
private suspend fun import(context: Context, uri: Uri, onRead: (ParametricTuning) -> Unit): String {
    val found = withContext(Dispatchers.IO) {
        runCatching {
            val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
            // A tuning is a few lines: a file with more than this in it is something else.
            val text = context.contentResolver.openInputStream(uri)!!.use { input ->
                val buffer = ByteArray(MOST_BYTES + 1)
                var size = 0
                while (size < buffer.size) { val got = input.read(buffer, size, buffer.size - size); if (got < 0) break; size += got }
                require(size <= MOST_BYTES) { "too big" }
                String(buffer, 0, size)
            }
            ParametricText.read(text, name.orEmpty().substringBeforeLast('.'))
        }.getOrNull()
    } ?: return "That file could not be read."
    if (found.tuning.filters.isEmpty()) return "No filters were found in that file."
    onRead(found.tuning)
    return "${found.tuning.filters.size} filters imported" + if (found.skipped.isEmpty()) "." else ". ${found.skipped.size} could not be used: ${found.skipped.first()}"
}

private const val MOST_BYTES = 200_000

@Composable
private fun Strip(all: List<ParametricTuning>, now: ParametricTuning, onUse: (ParametricTuning) -> Unit, onDelete: ((ParametricTuning) -> Unit)? = null) {
    val tokens = LocalBrioTokens.current
    var asked by remember { mutableStateOf<ParametricTuning?>(null) }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        all.forEach { one ->
            val on = one.name == now.name && one.filters == now.filters
            Row(Modifier.background(if (on) tokens.accent else tokens.raised, RoundedCornerShape(50)), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    one.name, Modifier.brioClick(RoundedCornerShape(50)) { onUse(one) }.padding(start = 14.dp, end = if (onDelete == null) 14.dp else 4.dp, top = 11.dp, bottom = 11.dp),
                    color = if (on) tokens.onAccent else tokens.text, style = MaterialTheme.typography.labelLarge, maxLines = 1,
                )
                if (onDelete != null) BrioIconButton(Icons.Rounded.Close, "Delete ${one.name}", { asked = one }, size = 36.dp, iconSize = 16.dp, tint = if (on) tokens.onAccent else tokens.textSoft)
            }
        }
    }
    asked?.let { gone ->
        com.music.bitchord.desktop.refined.BrioAlert("Delete ${gone.name}?", { asked = null }, stringResource(android.R.string.ok), { onDelete?.invoke(gone); asked = null }, true) { StudioNote("What is playing now stays as it is.") }
    }
}

/** One filter: a line while it is left alone, all its numbers once it is tapped. */
@Composable
private fun Filter(number: Int, filter: ParametricFilter, open: Boolean, onOpen: () -> Unit, onChange: (ParametricFilter, Boolean) -> Unit, onRemove: () -> Unit) {
    val tokens = LocalBrioTokens.current
    val now by rememberUpdatedState(filter)
    Column(Modifier.padding(vertical = 3.dp).fillMaxWidth().background(tokens.text.copy(alpha = if (open) 0.09f else 0.045f), RoundedCornerShape(12.dp)).padding(horizontal = 12.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).brioClick(RoundedCornerShape(8.dp), onClick = onOpen).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("$number", Modifier.width(24.dp), color = tokens.textDim, style = MaterialTheme.typography.labelLarge)
                Column {
                    Text(filter.kind.label, color = tokens.text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Text(listOfNotNull(hertz(filter.hz), if (filter.kind.hasGain) "%+.1f dB".format(filter.gainDb) else null, "Q %.2f".format(filter.q)).joinToString("   "), color = tokens.textDim, style = MaterialTheme.typography.bodySmall)
                }
            }
            BrioSwitch(filter.enabled, { onChange(filter.copy(enabled = it), true) })
        }
        if (open) {
            StudioChoices(ParametricKind.entries, filter.kind, { it.label }) { onChange(filter.copy(kind = it), true) }
            Dial("Frequency", hertz(filter.hz), across(filter.hz), 0f..1f, { onChange(now, true) }, "Hz", "%.0f".format(Locale.ROOT, filter.hz), { onChange(filter.copy(hz = it), true) }) {
                onChange(now.copy(hz = 20.0 * 1_000.0.pow(it.toDouble())), false)
            }
            if (filter.kind.hasGain) Dial("Gain", "%+.1f dB".format(filter.gainDb), filter.gainDb.toFloat(), -24f..24f, { onChange(now, true) }, "dB", "%.1f".format(Locale.ROOT, filter.gainDb), { onChange(filter.copy(gainDb = it), true) }) {
                onChange(now.copy(gainDb = tenth(it)), false)
            }
            // Even steps to the ear: from very wide to very narrow, by ratio.
            Dial("Width (Q)", "%.2f".format(filter.q), (kotlin.math.ln(filter.q / 0.1) / kotlin.math.ln(200.0)).toFloat(), 0f..1f, { onChange(now, true) }, "Q", "%.2f".format(Locale.ROOT, filter.q), { onChange(filter.copy(q = it), true) }) {
                onChange(now.copy(q = 0.1 * 200.0.pow(it.toDouble())), false)
            }
            BrioButton("Remove filter", onRemove, Modifier.padding(bottom = 12.dp))
        }
    }
}

/** A slider with its number, which can be tapped to type it. */
@Composable
private fun Dial(title: String, shown: String, value: Float, range: ClosedFloatingPointRange<Float>, onDone: () -> Unit, unit: String = "", typed: String = "", onTyped: ((Double) -> Unit)? = null, onChange: (Float) -> Unit) {
    val tokens = LocalBrioTokens.current
    var asking by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), color = tokens.text, style = MaterialTheme.typography.bodyMedium)
        Text(shown, if (onTyped != null) Modifier.brioClick(RoundedCornerShape(6.dp)) { asking = true }.background(tokens.raised, RoundedCornerShape(6.dp)).padding(horizontal = 10.dp, vertical = 7.dp) else Modifier, color = tokens.textSoft, style = MaterialTheme.typography.bodySmall)
    }
    RefinedSlider(value.coerceIn(range), onChange, Modifier.fillMaxWidth(), range, 0, onDone)
    if (asking) NameAsked("$title, $unit", typed, { asking = false }) { text -> text.replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }?.let { onTyped?.invoke(it) } }
}

private fun tenth(value: Float) = (value * 10).roundToInt() / 10.0
private fun hertz(hz: Double) = if (hz >= 1_000) "%.2f kHz".format(hz / 1_000) else "%.0f Hz".format(hz)

/** Crossfeed, for headphones. */
@Composable
fun BrioCrossfeedChoice(chosen: BrioCrossfeed, onChoose: (BrioCrossfeed) -> Unit, modifier: Modifier = Modifier) = BrioDress(MaterialTheme.colorScheme.surface.luminance() > 0.5f) {
    Column(modifier) {
        Text(stringResource(R.string.brio_crossfeed), color = LocalBrioTokens.current.text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        val names = listOf(stringResource(R.string.brio_crossfeed_off), stringResource(R.string.brio_crossfeed_light), stringResource(R.string.brio_crossfeed_medium), stringResource(R.string.brio_crossfeed_strong))
        StudioChoices(BrioCrossfeed.entries, chosen, { names[it.ordinal] }, onChoose)
        StudioNote(stringResource(R.string.brio_crossfeed_about))
        Spacer(Modifier.height(8.dp))
    }
}
