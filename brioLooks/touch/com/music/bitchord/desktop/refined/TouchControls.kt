package com.music.bitchord.desktop.refined

import com.music.bitchord.sharedui.resources.brio_save
import com.music.bitchord.sharedui.resources.brio_cancel
import com.music.bitchord.sharedui.resources.Res
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onPlaced
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.music.bitchord.ui.components.LocalReduceMotion

// The PC's controls as a finger wants them, under the PC's names, so the editors in brioLooks/common are one and the same
// on both. Whatever can be touched is at least forty-eight tall to the finger, however small it looks.

internal fun Modifier.brioClick(shape: Shape, enabled: Boolean = true, pressScale: Float = 0.97f, onClick: () -> Unit): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val still = LocalReduceMotion.current
    val wash = LocalBrioTokens.current.hover
    val scale by animateFloatAsState(if (pressed && enabled && !still) pressScale else 1f, brioSpec(BrioMotion.PRESS), label = "press")
    minimumInteractiveComponentSize()
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .clip(shape)
        .drawBehind { if (pressed && enabled) drawRect(wash) }
        .clickable(source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
}

/** A card lying on the page: rows of settings, a gallery tile. */
@Composable
internal fun Modifier.brioCard(shape: Shape): Modifier {
    val tokens = LocalBrioTokens.current
    val material = tokens.material ?: return clip(shape).background(tokens.panel.copy(alpha = 0.72f)).border(1.dp, tokens.edge, shape)
    return clip(shape).background(tokens.panel.copy(alpha = (material.pane * 0.9f + 0.1f).coerceIn(0.45f, 1f)))
        .border(1.dp, if (tokens.light) Brush.linearGradient(listOf(tokens.edge, tokens.edge)) else Brush.verticalGradient(listOf(material.rimTop, material.rimBottom)), shape)
}

@Composable
internal fun BrioIconButton(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, active: Boolean = false, size: Dp = 40.dp, iconSize: Dp = 22.dp, tint: Color? = null) {
    val tokens = LocalBrioTokens.current
    val ink by animateColorAsState(if (!enabled) tokens.textDim.copy(alpha = 0.38f) else if (active) tokens.accent else tokens.textSoft, brioSpec(BrioMotion.HOVER), label = "ink")
    Box(modifier.brioClick(CircleShape, enabled, pressScale = 0.92f, onClick = onClick).size(size), Alignment.Center) { Icon(icon, label, Modifier.size(iconSize), tint ?: ink) }
}

/** A text button: [primary] is filled, the rest a quiet outline. */
@Composable
internal fun BrioButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, primary: Boolean = false, enabled: Boolean = true) {
    val tokens = LocalBrioTokens.current
    val ink = (if (primary) tokens.onAccent else tokens.text).copy(alpha = if (enabled) 1f else 0.45f)
    Row(
        modifier.brioClick(CircleShape, enabled, onClick = onClick)
            .then(if (primary) Modifier.background(tokens.accent.copy(alpha = if (enabled) 1f else 0.4f)) else Modifier.border(1.dp, tokens.edge, CircleShape))
            .heightIn(min = 40.dp).padding(horizontal = 16.dp, vertical = 6.dp),
        Arrangement.Center, Alignment.CenterVertically,
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(18.dp), ink); Spacer(Modifier.width(8.dp)) }
        Text(label, color = ink, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
    }
}

/** One choice of a few. It scrolls sideways where the screen is narrower than its names. */
@Composable
internal fun BrioTabs(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val tokens = LocalBrioTokens.current
    val scroll = rememberScrollState()
    var middle by remember { mutableIntStateOf(0) }
    // The chosen one is never half out of sight.
    LaunchedEffect(middle, scroll.maxValue) { scroll.animateScrollTo((middle - scroll.viewportSize / 2).coerceIn(0, scroll.maxValue)) }
    Row(modifier.clip(CircleShape).background(tokens.raised.copy(alpha = if (tokens.light) 0.8f else 0.42f)).horizontalScroll(scroll).selectableGroup().padding(horizontal = 3.dp)) {
        options.forEachIndexed { index, label ->
            val on by animateFloatAsState(if (index == selected) 1f else 0f, brioSpec(BrioMotion.TAB), label = "tab")
            Box(Modifier.onPlaced { if (index == selected) middle = it.boundsInParent().center.x.toInt() }.selectable(index == selected, remember { MutableInteractionSource() }, null, role = Role.Tab) { onSelect(index) }.heightIn(min = 48.dp), Alignment.Center) {
                Text(
                    label, Modifier.background(tokens.accent.copy(alpha = on), CircleShape).padding(horizontal = 12.dp, vertical = 9.dp),
                    color = androidx.compose.ui.graphics.lerp(tokens.textSoft, tokens.onAccent, on), style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false,
                )
            }
        }
    }
}

@Composable
internal fun BrioSwitch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, enabled: Boolean = true) {
    val tokens = LocalBrioTokens.current
    Switch(
        checked, onCheckedChange, enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedThumbColor = tokens.onAccent, checkedTrackColor = tokens.accent, checkedBorderColor = Color.Transparent,
            uncheckedThumbColor = tokens.textSoft, uncheckedTrackColor = tokens.raised, uncheckedBorderColor = tokens.edge,
        ),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RefinedSlider(value: Float, onValueChange: (Float) -> Unit, modifier: Modifier, range: ClosedFloatingPointRange<Float>, steps: Int, onFinished: (() -> Unit)?) {
    val tokens = LocalBrioTokens.current
    Slider(
        value, onValueChange, modifier, onValueChangeFinished = onFinished, valueRange = range, steps = steps,
        thumb = { Box(Modifier.size(20.dp).background(tokens.accent, CircleShape)) },
        track = { state ->
            val span = state.valueRange.endInclusive - state.valueRange.start
            val done = if (span > 0f) ((state.value - state.valueRange.start) / span).coerceIn(0f, 1f) else 0f
            Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(tokens.text.copy(alpha = 0.18f)).drawBehind { drawRect(tokens.accent, size = Size(size.width * done, size.height)) })
        },
    )
}

@Composable
internal fun BrioChevron(open: Boolean, tint: Color, modifier: Modifier = Modifier) {
    val turn by animateFloatAsState(if (open) 180f else 0f, brioSpec(BrioMotion.MENU_IN), label = "chevron")
    Icon(Icons.Rounded.ExpandMore, null, modifier.rotate(turn), tint)
}

/** A short list hung off its button. Put it in the same Box. shortcut: a list inside a list is shown opened out, under its name. */
@Suppress("UNUSED_PARAMETER")
@Composable
internal fun BrioMenu(expanded: Boolean, onDismiss: () -> Unit, entries: List<BrioMenuEntry>, alignEnd: Boolean = false, minWidth: Dp = 208.dp) {
    val tokens = LocalBrioTokens.current
    DropdownMenu(expanded, onDismiss, Modifier.widthIn(min = minWidth), shape = tokens.shapeLarge, containerColor = tokens.raised) { Entries(entries, onDismiss) }
}

@Composable
private fun Entries(entries: List<BrioMenuEntry>, onDismiss: () -> Unit) {
    val tokens = LocalBrioTokens.current
    entries.forEach { entry ->
        when (entry) {
            BrioMenuEntry.Divider -> HorizontalDivider(Modifier.padding(vertical = 4.dp), color = tokens.edge)
            is BrioMenuEntry.Header -> Text(entry.title, Modifier.padding(horizontal = 14.dp, vertical = 8.dp), color = tokens.textDim, style = MaterialTheme.typography.labelMedium)
            is BrioMenuEntry.Note -> Text(entry.text, Modifier.widthIn(max = 280.dp).padding(horizontal = 14.dp, vertical = 8.dp), color = tokens.textDim, style = MaterialTheme.typography.bodySmall)
            is BrioMenuEntry.Slider -> if (entry.visible) Column(Modifier.width(260.dp).padding(horizontal = 14.dp)) { StudioLevel(entry.label, entry.value, onDone = entry.onDone, onChange = entry.onValue) }
            is BrioMenuEntry.Item -> {
                val ink = (if (entry.destructive) tokens.danger else tokens.text).copy(alpha = if (entry.enabled) 1f else 0.4f)
                if (entry.submenu != null) {
                    Text(entry.label, Modifier.padding(horizontal = 14.dp, vertical = 8.dp), color = tokens.textDim, style = MaterialTheme.typography.labelMedium)
                    Entries(entry.submenu, onDismiss)
                } else DropdownMenuItem(
                    text = {
                        Column {
                            Text(entry.label, color = ink, style = MaterialTheme.typography.bodyMedium, fontWeight = if (entry.selected) FontWeight.SemiBold else null)
                            if (entry.about.isNotEmpty()) Text(entry.about, color = tokens.textDim, style = MaterialTheme.typography.bodySmall)
                        }
                    },
                    onClick = { entry.onClick(); if (!entry.keepOpen) onDismiss() },
                    leadingIcon = entry.icon?.let { icon -> { Icon(icon, null, Modifier.size(20.dp), ink) } },
                    trailingIcon = when {
                        entry.end != null -> entry.end
                        entry.selected -> { { Icon(Icons.Rounded.Check, null, Modifier.size(18.dp), tokens.accent) } }
                        entry.value.isNotEmpty() -> { { Text(entry.value, color = tokens.textDim, style = MaterialTheme.typography.bodySmall) } }
                        else -> null
                    },
                    enabled = entry.enabled,
                )
            }
        }
    }
}

/** A button that says what is chosen and opens the choices. */
@Composable
internal fun BrioDropdown(label: String, entries: List<BrioMenuEntry>, modifier: Modifier = Modifier, icon: ImageVector? = null, alignEnd: Boolean = true) {
    val tokens = LocalBrioTokens.current
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Row(
            Modifier.brioClick(tokens.shape, pressScale = 0.98f) { open = true }.background(tokens.raised.copy(alpha = 0.42f)).border(1.dp, tokens.edge, tokens.shape).heightIn(min = 40.dp).padding(start = 12.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) { Icon(icon, null, Modifier.size(17.dp), tokens.textDim); Spacer(Modifier.width(8.dp)) }
            Text(label, color = tokens.text, style = MaterialTheme.typography.bodyMedium, maxLines = 1, softWrap = false)
            Spacer(Modifier.width(4.dp))
            BrioChevron(open, tokens.textDim, Modifier.size(18.dp))
        }
        BrioMenu(open, { open = false }, entries, alignEnd)
    }
}

/** Asks before something that cannot be taken back. [action] names what will happen. */
@Composable
internal fun BrioConfirm(title: String, detail: String, action: String, onConfirm: () -> Unit, onDismiss: () -> Unit) =
    BrioAlert(title, onDismiss, action, { onConfirm(); onDismiss() }) { Text(detail) }

@Composable
internal fun BrioAlert(title: String, onDismiss: () -> Unit, action: String, onAction: () -> Unit, can: Boolean = true, content: @Composable () -> Unit) {
    val tokens = LocalBrioTokens.current
    AlertDialog(
        onDismiss, confirmButton = { BrioButton(action, onAction, primary = true, enabled = can) },
        dismissButton = { BrioButton(stringResource(Res.string.brio_cancel), onDismiss) },
        title = { Text(title, fontWeight = FontWeight.SemiBold) }, text = content,
        shape = tokens.shapeLarge, containerColor = tokens.panel, titleContentColor = tokens.text, textContentColor = tokens.textSoft, tonalElevation = 0.dp,
    )
}

/** Asks for a name. */
@Composable
internal fun NameAsked(title: String, initial: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    val tokens = LocalBrioTokens.current
    var name by remember { mutableStateOf(initial) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val save = { if (name.isNotBlank()) { onSave(name.trim()); onDismiss() } }
    BrioAlert(title, onDismiss, stringResource(Res.string.brio_save), save, name.isNotBlank()) {
        OutlinedTextField(
            name, { name = it.take(32) }, Modifier.focusRequester(focus).fillMaxWidth(), singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { save() }),
            colors = OutlinedTextFieldDefaults.colors(focusedTextColor = tokens.text, unfocusedTextColor = tokens.text, focusedBorderColor = tokens.accent, unfocusedBorderColor = tokens.edge, cursorColor = tokens.accent),
        )
    }
}
