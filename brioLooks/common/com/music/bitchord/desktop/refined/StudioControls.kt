package com.music.bitchord.desktop.refined

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

// What every editor of Brio Studio is made of, on Windows and on Android. The switch, the slider, the click and the card
// they stand on are each system's own.

@Composable
internal fun StudioGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    val tokens = LocalBrioTokens.current
    Text(title, Modifier.padding(start = 4.dp, bottom = 9.dp), color = tokens.text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
    Column(Modifier.fillMaxWidth().brioCard(tokens.shapeLarge).padding(horizontal = 16.dp, vertical = 10.dp), content = content)
    Spacer(Modifier.height(18.dp))
}

@Composable
internal fun StudioCaption(text: String) = Text(text, Modifier.padding(top = 10.dp, bottom = 2.dp), color = LocalBrioTokens.current.textDim, style = MaterialTheme.typography.labelMedium)

@Composable
internal fun StudioNote(text: String) = Text(text, Modifier.padding(vertical = 5.dp), color = LocalBrioTokens.current.textDim, style = MaterialTheme.typography.bodySmall)

@Composable
internal fun StudioLevel(title: String, value: Float, shown: String = "${(value * 100).roundToInt()}%", onDone: (() -> Unit)? = null, onChange: (Float) -> Unit) {
    val tokens = LocalBrioTokens.current
    Row(Modifier.fillMaxWidth().heightIn(min = 42.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.width(138.dp), color = tokens.text, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        RefinedSlider(value, onChange, Modifier.weight(1f), 0f..1f, 0, onDone)
        Text(shown, Modifier.width(46.dp).padding(start = 8.dp), color = tokens.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 1)
    }
}

@Composable
internal fun StudioSwitch(title: String, about: String, on: Boolean, onChange: (Boolean) -> Unit) {
    val tokens = LocalBrioTokens.current
    // One thing to a screen reader: the name, what it does, and whether it is on.
    Row(Modifier.fillMaxWidth().toggleable(on, interactionSource = null, indication = null, role = Role.Switch, onValueChange = onChange).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = tokens.text, style = MaterialTheme.typography.bodyMedium)
            Text(about, color = tokens.textDim, style = MaterialTheme.typography.bodySmall)
        }
        BrioSwitch(on, null)
    }
}

/** Choices with names of any length: they wrap, where tabs would run off the side. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun <T> StudioChoices(options: List<T>, chosen: T, label: (T) -> String, onChoose: (T) -> Unit) {
    val tokens = LocalBrioTokens.current
    FlowRow(Modifier.fillMaxWidth().padding(vertical = 6.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
        options.forEach { option ->
            val on = option == chosen
            Text(
                label(option),
                Modifier.semantics { selected = on }.brioClick(CircleShape) { onChoose(option) }
                    .background(if (on) tokens.accent else Color.Transparent, CircleShape)
                    .border(1.dp, if (on) Color.Transparent else tokens.edge, CircleShape)
                    .padding(horizontal = 13.dp, vertical = 7.dp),
                color = if (on) tokens.onAccent else tokens.textSoft,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
            )
        }
    }
}

/** A colour by its hue alone; how deep and how bright it may be is the look's business. */
@Composable
internal fun StudioHue(title: String, color: Int, saturation: Float, value: Float, onChange: (Int) -> Unit) {
    val hue = hueOf(color)
    // Kept as it was moved: rounding to a colour and back would make the handle tremble.
    var at by remember { mutableStateOf(hue) }
    val shown = if (Color.hsv(at.coerceIn(0f, 0.999f) * 360f, saturation, value).toArgb() == color) at else hue
    StudioLevel(title, shown, "${(shown * 360).roundToInt()}°") {
        at = it
        onChange(Color.hsv(it.coerceIn(0f, 0.999f) * 360f, saturation, value).toArgb())
    }
}

/** Where a colour stands on the wheel, 0 to 1; grey stands at the start. */
internal fun hueOf(color: Int): Float {
    val r = color shr 16 and 0xFF; val g = color shr 8 and 0xFF; val b = color and 0xFF
    val most = maxOf(r, g, b); val span = (most - minOf(r, g, b)).toFloat()
    if (span == 0f) return 0f
    val sixth = when (most) { r -> (g - b) / span; g -> 2 + (b - r) / span; else -> 4 + (r - g) / span }
    return (sixth / 6f).let { if (it < 0) it + 1 else it }
}
