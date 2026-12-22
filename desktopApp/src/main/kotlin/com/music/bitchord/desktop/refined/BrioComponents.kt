@file:OptIn(ExperimentalFoundationApi::class)

package com.music.bitchord.desktop.refined

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.TooltipArea
import androidx.compose.foundation.TooltipPlacement
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.music.bitchord.desktop.DesktopKeys
import com.music.bitchord.desktop.DesktopStrings
import com.music.bitchord.ui.components.LocalPointerHover
import com.music.bitchord.ui.components.LocalReduceMotion
import com.music.bitchord.ui.icons.BitChordIcons

/**
 * A click with Brio's answer to it: a wash under the pointer, a small press-in, and a ring when the
 * keyboard, not the mouse, brought the focus here.
 */
internal fun Modifier.brioClick(
    shape: Shape,
    enabled: Boolean = true,
    pressScale: Float = 0.97f,
    onClick: () -> Unit,
): Modifier = composed {
    val tokens = LocalBrioTokens.current
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val pressed by source.collectIsPressedAsState()
    val focused by source.collectIsFocusedAsState()
    val byKeyboard = remember(focused) { focused && System.currentTimeMillis() - DesktopKeys.lastKeyDownMs < KEY_FOCUS_MS }
    val still = LocalReduceMotion.current
    val wash by animateFloatAsState(if (hovered && enabled) 1f else 0f, brioSpec(BrioMotion.HOVER), label = "wash")
    val scale by animateFloatAsState(if (pressed && enabled && !still) pressScale else 1f, brioSpec(BrioMotion.PRESS), label = "press")
    this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .clip(shape)
        .drawWithContent {
            if (wash > 0f) answer(tokens, shape.createOutline(size, layoutDirection, this), wash)
            drawContent()
            if (byKeyboard) drawOutline(shape.createOutline(size, layoutDirection, this), tokens.accent, style = Stroke(3.dp.toPx()))
        }
        .clickable(source, indication = null, enabled = enabled, onClick = onClick)
}

private const val KEY_FOCUS_MS = 400L

/** What a control does under the pointer: Refined's plain wash, or the Studio look's own. */
private fun DrawScope.answer(tokens: BrioTokens, outline: Outline, wash: Float) {
    val fill = tokens.hover.copy(alpha = tokens.hover.alpha * wash)
    val material = tokens.material ?: return drawOutline(outline, fill)
    when (material.answer) {
        StudioAnswer.WASH -> drawOutline(outline, tokens.accent.copy(alpha = 0.10f * wash))
        // Glass catches the light along its edge.
        StudioAnswer.EDGE -> {
            drawOutline(outline, fill)
            drawOutline(outline, Brush.verticalGradient(listOf(material.rimTop.copy(alpha = material.rimTop.alpha * wash), Color.Transparent)), style = Stroke(1.5.dp.toPx()))
        }
        // A satin band across the metal, brightest at the top.
        StudioAnswer.SATIN -> drawOutline(outline, Brush.verticalGradient(listOf(tokens.text.copy(alpha = 0.12f * wash), tokens.text.copy(alpha = 0.04f * wash))))
        // Paper: a deeper tone and the hint of an edge.
        StudioAnswer.LIFT -> {
            drawOutline(outline, fill)
            drawOutline(outline, tokens.edge.copy(alpha = tokens.edge.alpha * wash), style = Stroke(1.dp.toPx()))
        }
    }
}

/**
 * Whether something now lies over these controls. A label is drawn above everything, and a control
 * that gets covered is never told that the pointer left, so its label would stay up on its own.
 */
internal val LocalBrioCovered = compositionLocalOf { false }

/** [text] beside the pointer after a short rest; a blank one shows nothing. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun BrioTooltip(text: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val tokens = LocalBrioTokens.current
    val covered = LocalBrioCovered.current
    // Taken down when covered, and not back until the pointer comes to the control again.
    var down by remember { mutableStateOf(false) }
    LaunchedEffect(covered) { if (covered) down = true }
    TooltipArea(
        tooltip = {
            if (text.isNotBlank() && !covered && !down) {
                Text(
                    text,
                    Modifier.clip(tokens.shape).background(tokens.raised).border(1.dp, tokens.edge, tokens.shape).padding(horizontal = 10.dp, vertical = 6.dp),
                    color = tokens.text,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        },
        modifier = modifier.onPointerEvent(PointerEventType.Enter) { if (!covered) down = false },
        delayMillis = 550,
        tooltipPlacement = TooltipPlacement.CursorPoint(offset = DpOffset(0.dp, 18.dp)),
        content = content,
    )
}

@Composable
internal fun BrioIconButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    active: Boolean = false,
    size: Dp = 36.dp,
    iconSize: Dp = 19.dp,
) {
    val tokens = LocalBrioTokens.current
    val ink by animateColorAsState(
        when {
            !enabled -> tokens.textDim.copy(alpha = 0.38f)
            active -> tokens.accent
            else -> tokens.textSoft
        },
        brioSpec(BrioMotion.HOVER),
        label = "iconInk",
    )
    BrioTooltip(label, modifier) {
        Box(
            Modifier.size(size).brioClick(CircleShape, enabled, pressScale = 0.92f, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, label, tint = ink, modifier = Modifier.size(iconSize)) }
    }
}

/** A text button: [primary] is filled platinum, the rest a quiet outline. */
@Composable
internal fun BrioButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    primary: Boolean = false,
    enabled: Boolean = true,
) {
    val tokens = LocalBrioTokens.current
    val ink = (if (primary) tokens.onAccent else tokens.text).copy(alpha = if (enabled) 1f else 0.45f)
    Row(
        modifier
            .height(38.dp)
            .brioClick(CircleShape, enabled, onClick = onClick)
            .then(
                if (primary) Modifier.background(tokens.accent.copy(alpha = if (enabled) 1f else 0.4f))
                else Modifier.border(1.dp, tokens.edge, CircleShape),
            )
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = ink, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(label, color = ink, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
    }
}

/** Brio's search box, wherever something can be searched or filtered. */
@Composable
internal fun BrioSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    onSearch: () -> Unit = {},
    focus: FocusRequester = remember { FocusRequester() },
    onFocusChanged: (Boolean) -> Unit = {},
    hint: String = "",
) {
    val tokens = LocalBrioTokens.current
    var focused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val edge by animateColorAsState(if (focused) tokens.textDim else tokens.edge, brioSpec(BrioMotion.HOVER), label = "searchEdge")
    val shape = RoundedCornerShape(10.dp)
    BasicTextField(
        value = query,
        onValueChange = onQueryChange,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyMedium.copy(color = tokens.text),
        cursorBrush = SolidColor(tokens.accent),
        modifier = modifier
            .focusRequester(focus)
            .onFocusChanged { focused = it.isFocused; onFocusChanged(it.isFocused) }
            .onPreviewKeyEvent { event ->
                when {
                    event.key == Key.DirectionDown -> event.type == KeyEventType.KeyDown && focusManager.moveFocus(FocusDirection.Down)
                    event.key != Key.Enter && event.key != Key.NumPadEnter && event.key != Key.Escape -> false
                    event.type != KeyEventType.KeyDown -> true
                    event.key == Key.Escape -> { focusManager.clearFocus(); true }
                    else -> { onSearch(); true }
                }
            },
        decorationBox = { field ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(38.dp)
                    .clip(shape)
                    .background(tokens.raised.copy(alpha = if (focused) 0.95f else 0.62f))
                    .border(1.dp, edge, shape)
                    .padding(start = 12.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(BitChordIcons.Search, null, tint = tokens.textDim, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text(placeholder, color = tokens.textDim, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                    field()
                }
                if (query.isNotEmpty()) {
                    BrioIconButton(Icons.Rounded.Close, DesktopStrings["clear", "Clear"], { onQueryChange("") }, size = 28.dp, iconSize = 15.dp)
                } else if (hint.isNotEmpty() && !focused) {
                    Text(
                        hint,
                        Modifier.clip(RoundedCornerShape(5.dp)).background(tokens.hover).padding(horizontal = 7.dp, vertical = 3.dp),
                        color = tokens.textDim,
                        style = MaterialTheme.typography.labelSmall,
                    )
                    Spacer(Modifier.width(4.dp))
                }
            }
        },
    )
}

/** Grows a little under the pointer, for a card and its cover; still where hover effects are off. */
@Composable
internal fun hoverScale(source: MutableInteractionSource, to: Float = 1.04f): Float {
    val hovered by source.collectIsHoveredAsState()
    val on = hovered && LocalPointerHover.current && !LocalReduceMotion.current
    return animateFloatAsState(if (on) to else 1f, brioSpec(BrioMotion.CARD), label = "hoverScale").value
}
