package com.music.bitchord.desktop

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.TooltipArea
import androidx.compose.foundation.TooltipPlacement
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/** Hardware Mode's shared palette: graphite metal, warm panel lamps. */
internal object HardwareColors {
    val metalLight = Color(0xFF4A494E)
    val metal = Color(0xFF2C2B2F)
    val metalDark = Color(0xFF17171A)
    val edge = Color(0xFF6E6D72)
    val label = Color(0xFFB9B6AF)
    val amber = Color(0xFFF2B35B)
    val keyFace = Color(0xFF2A292D)
}

/**
 * A machine's body: brushed graphite with a bevelled edge, corner screws and feet, drawn once and
 * cached until its size changes. Performance mode drops the brushing.
 */
@Composable
internal fun HardwareChassis(plain: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier.drawWithCache {
            val w = size.width
            val h = size.height
            val feet = h * 0.035f
            val body = Size(w, h - feet)
            val corner = CornerRadius(h * 0.03f)
            onDrawBehind {
                // Feet first, so the body sits on them.
                listOf(w * 0.07f, w * 0.87f).forEach { x ->
                    drawRoundRect(Color(0xFF09090A), Offset(x, h - feet * 1.6f), Size(w * 0.06f, feet * 1.6f), CornerRadius(feet * 0.4f))
                }
                drawRoundRect(
                    Brush.verticalGradient(listOf(HardwareColors.metalLight, HardwareColors.metal, HardwareColors.metalDark)),
                    Offset.Zero, body, corner,
                )
                if (!plain) brushing(Color.White, w, body.height, 0.035f, seed = 41)
                drawRoundRect(HardwareColors.edge.copy(alpha = 0.7f), Offset.Zero, body, corner, style = Stroke(h * 0.004f))
                drawRoundRect(
                    Color.Black.copy(alpha = 0.55f), Offset(h * 0.012f, h * 0.012f),
                    Size(w - h * 0.024f, body.height - h * 0.024f), corner, style = Stroke(h * 0.003f),
                )
                val inset = h * 0.035f
                listOf(
                    Offset(inset, inset), Offset(w - inset, inset),
                    Offset(inset, body.height - inset), Offset(w - inset, body.height - inset),
                ).forEach { screw(it, h * 0.011f, HardwareColors.edge) }
            }
        },
    )
}

/**
 * A push key: it travels down while pressed, shows keyboard focus with a ring, names itself for
 * screen readers and explains itself in a tooltip. [lit] glows amber, for the playing key.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
@Composable
internal fun HardwareButton(
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    lit: Boolean = false,
    enabled: Boolean = true,
    /** The rendered key this one lies over, instead of a drawn one. */
    art: SignatureKeyArt? = null,
    /** What a key that switches something stands at, for screen readers. */
    state: String? = null,
    /** Kept pressed in, as a key is while what it opened is up. */
    held: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val machine = LocalMachine.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val focused by interaction.collectIsFocusedAsState()
    val travel by animateFloatAsState(if (pressed || held) 1f else 0f, spring(stiffness = 1_400f), label = "keyTravel")
    val glow by animateFloatAsState(if (lit) 1f else 0f, tween(220), label = "keyLamp")
    val shape = RoundedCornerShape(12)
    // A click leaves the focus on a key; on the rendered ones its ring waits until the keyboard is used.
    var pointed by remember { mutableStateOf(false) }
    TooltipArea(
        // What the key opened says the rest, and stands where this would.
        tooltip = {
            if (!held) Text(
                description, color = Color.White, fontSize = 12.sp,
                modifier = Modifier.background(Color(0xE6202023), RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 4.dp),
            )
        },
        delayMillis = 600,
        tooltipPlacement = TooltipPlacement.CursorPoint(offset = androidx.compose.ui.unit.DpOffset(0.dp, 16.dp)),
        modifier = modifier,
    ) {
        Box(
            Modifier.fillMaxSize().then(
                if (art != null) Modifier.onPointerEvent(PointerEventType.Press) { pointed = true }.onPreviewKeyEvent { pointed = false; false }
                    .drawBehind { art.draw(this, travel, glow, focused && !pointed) } else Modifier
                .graphicsLayer { translationY = travel * size.height * 0.04f; scaleX = 1f - travel * 0.015f; scaleY = scaleX }
                .clip(shape)
                .background(Brush.verticalGradient(listOf(Color(0xFF3B3A3F), HardwareColors.keyFace, Color(0xFF1C1B1E))))
                .border(
                    width = if (focused) 2.dp else 1.dp,
                    color = when {
                        focused -> Color.White.copy(alpha = 0.85f)
                        else -> HardwareColors.amber.copy(alpha = 0.15f + 0.75f * glow).takeIf { glow > 0.01f } ?: Color(0xFF515056)
                    },
                    shape = shape,
                )
                .drawWithCache {
                    onDrawBehind {
                        // Pressed keys lose their top highlight; lit keys glow from inside.
                        drawRect(Color.White.copy(alpha = 0.07f * (1f - travel)), size = Size(size.width, size.height * 0.45f))
                        if (glow > 0.01f) drawRect(HardwareColors.amber.copy(alpha = 0.10f * glow))
                    }
                },
            )
                .clickable(interaction, indication = null, enabled = enabled, role = Role.Button) {
                    DesktopHardwareSounds.play(HardwareSound.KEY, machine)
                    onClick()
                }
                .pointerHoverIcon(PointerIcon.Hand)
                .semantics { contentDescription = description; state?.let { stateDescription = it } },
            contentAlignment = Alignment.Center,
        ) {
            if (art == null) content() else Box(
                Modifier.fillMaxSize().graphicsLayer {
                    val moved = art.shift(travel, size.width)
                    translationX = moved.x
                    translationY = moved.y
                    // Further into the panel, a little further from the light.
                    alpha = (if (enabled) 1f else 0.38f) * (1f - 0.15f * travel)
                },
                contentAlignment = Alignment.Center, content = content,
            )
        }
    }
}

/** The small engraved caption under or over a control. */
@Composable
internal fun HardwareLabel(text: String, size: Dp, modifier: Modifier = Modifier, color: Color = HardwareColors.label) {
    Text(
        // Never below 8 sp, so labels stay readable in a small window.
        text.uppercase(), color = color, fontSize = (size.value * 0.5f).coerceAtLeast(8f).sp, fontWeight = FontWeight.SemiBold,
        letterSpacing = (size.value * 0.06f).sp, maxLines = 1, softWrap = false, modifier = modifier,
    )
}

/** Knob travel: seven-o'clock to five-o'clock, as on most hi-fi gear. */
internal object KnobTravel {
    const val START_DEGREES = -135f
    const val SWEEP_DEGREES = 270f

    fun angle(value: Float) = START_DEGREES + SWEEP_DEGREES * value.coerceIn(0f, 1f)

    /** The value after one detent step up or down, landing on the detent grid. */
    fun step(value: Float, steps: Int, detents: Int): Float =
        ((value * detents).roundToInt() + steps).coerceIn(0, detents) / detents.toFloat()
}

/**
 * A rotary knob for a 0..1 value. Drag up or right to turn it up, use the mouse wheel, or focus it
 * and use the arrow keys (Page Up/Down for big steps, Home/End for the stops). Screen readers see
 * it as an adjustable slider.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun RotaryKnob(
    value: Float,
    onValueChange: (Float) -> Unit,
    description: String,
    stateText: String,
    plain: Boolean,
    modifier: Modifier = Modifier,
    detents: Int = 50,
    /** Draws the knob turned that many degrees, instead of the drawn one. */
    face: (DrawScope.(degrees: Float, focused: Boolean) -> Unit)? = null,
) {
    val current by rememberUpdatedState(value)
    val change by rememberUpdatedState(onValueChange)
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Box(
        modifier
            .semantics {
                contentDescription = description
                stateDescription = stateText
                progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..1f, detents - 1)
                setProgress { change(it.coerceIn(0f, 1f)); true }
            }
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                val next = when (event.key) {
                    Key.DirectionUp, Key.DirectionRight -> KnobTravel.step(current, 1, detents)
                    Key.DirectionDown, Key.DirectionLeft -> KnobTravel.step(current, -1, detents)
                    Key.PageUp -> KnobTravel.step(current, 5, detents)
                    Key.PageDown -> KnobTravel.step(current, -5, detents)
                    Key.MoveHome -> 0f
                    Key.MoveEnd -> 1f
                    else -> return@onKeyEvent false
                }
                change(next)
                true
            }
            .focusable(interactionSource = interaction)
            .onPointerEvent(PointerEventType.Scroll) { event ->
                val delta = event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                if (delta != 0f) {
                    event.changes.forEach { it.consume() }
                    change(KnobTravel.step(current, if (delta < 0) 1 else -1, detents))
                }
            }
            .pointerInput(Unit) {
                // Counted from the hand, not from the value last drawn: several moves can arrive within one frame.
                var held = 0f
                detectDragGestures(onDragStart = { held = current }) { pointer, drag ->
                    pointer.consume()
                    held = (held + (drag.x - drag.y) / (size.height * 2.2f)).coerceIn(0f, 1f)
                    change(held)
                }
            }
            .pointerHoverIcon(PointerIcon.Hand),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            if (face != null) {
                face(KnobTravel.angle(value), focused)
                return@Canvas
            }
            val r = size.minDimension / 2
            val c = center
            // Scale ticks around the knob, brighter up to the current setting.
            for (i in 0..30) {
                val t = i / 30f
                val a = Math.toRadians((KnobTravel.angle(t) - 90).toDouble())
                val dir = Offset(kotlin.math.cos(a).toFloat(), kotlin.math.sin(a).toFloat())
                val on = t <= value + 1e-4f
                drawLine(
                    if (on) HardwareColors.amber.copy(alpha = 0.9f) else HardwareColors.label.copy(alpha = 0.35f),
                    c + dir * (r * 0.88f), c + dir * (r * (if (i % 5 == 0) 1f else 0.95f)), r * 0.018f,
                )
            }
            val body = r * 0.78f
            drawCircle(Color.Black.copy(alpha = 0.5f), body * 1.04f, c + Offset(0f, r * 0.04f))
            // Knurled skirt, then the brushed cap.
            drawCircle(Brush.sweepGradient(listOf(Color(0xFF55545A), Color(0xFF1E1E21), Color(0xFF6A696F), Color(0xFF1E1E21), Color(0xFF55545A)), c), body, c)
            if (!plain) for (i in 0 until 72) {
                rotate(i * 5f, c) { drawLine(Color.Black.copy(alpha = 0.35f), Offset(c.x, c.y - body), Offset(c.x, c.y - body * 0.9f), r * 0.012f) }
            }
            val cap = body * 0.84f
            drawCircle(
                Brush.sweepGradient(listOf(Color(0xFFB9B8BD), Color(0xFF5E5D63), Color(0xFFD6D5DA), Color(0xFF55545A), Color(0xFFB9B8BD)), c),
                cap, c,
            )
            drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.18f), Color.Transparent), c - Offset(cap * 0.3f, cap * 0.4f), cap), cap, c)
            rotate(KnobTravel.angle(value), c) {
                drawLine(HardwareColors.amber, Offset(c.x, c.y - cap * 0.92f), Offset(c.x, c.y - cap * 0.45f), r * 0.045f, StrokeCap.Round)
            }
            if (focused) drawCircle(Color.White.copy(alpha = 0.8f), r * 0.99f, c, style = Stroke(r * 0.02f))
        }
    }
}

/**
 * A lever switch with two or three real positions. Click moves it to the next one; the arrow keys
 * move it either way.
 */
@Composable
internal fun HardwareSwitch(
    positions: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    description: String,
    modifier: Modifier = Modifier,
    // A vertical lever (the turntable's cue) runs bottom to top.
    vertical: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val machine = LocalMachine.current
    val lever by animateFloatAsState(selected.toFloat(), spring(dampingRatio = 0.7f, stiffness = 900f), label = "lever")
    val last = positions.lastIndex.coerceAtLeast(1)
    Box(
        modifier
            .semantics { contentDescription = description; stateDescription = positions[selected] }
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (event.key) {
                    Key.DirectionRight, Key.DirectionUp -> onSelect((selected + 1).coerceAtMost(positions.lastIndex))
                    Key.DirectionLeft, Key.DirectionDown -> onSelect((selected - 1).coerceAtLeast(0))
                    else -> return@onKeyEvent false
                }
                true
            }
            .clickable(interaction, indication = null, role = Role.Switch) {
                DesktopHardwareSounds.play(HardwareSound.KEY, machine)
                onSelect((selected + 1) % positions.size)
            }
            .pointerHoverIcon(PointerIcon.Hand),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            // Drawn horizontally; a vertical lever is the same drawing turned a quarter, so its top is the last position.
            val w = if (vertical) size.height else size.width
            val h = if (vertical) size.width else size.height
            rotate(if (vertical) -90f else 0f, center) {
            translate(center.x - w / 2f, center.y - h / 2f) {
            val slotY = h * 0.5f
            drawRoundRect(Color(0xFF0C0C0E), Offset(w * 0.08f, slotY - h * 0.09f), Size(w * 0.84f, h * 0.18f), CornerRadius(h * 0.09f))
            val x = w * 0.15f + w * 0.70f * (lever / last)
            drawCircle(Color.Black.copy(alpha = 0.5f), h * 0.2f, Offset(x + h * 0.03f, slotY + h * 0.05f))
            drawCircle(
                Brush.radialGradient(listOf(Color(0xFFE2E1E5), Color(0xFF6E6D72)), Offset(x - h * 0.06f, slotY - h * 0.07f), h * 0.24f),
                h * 0.19f, Offset(x, slotY),
            )
            }
            }
            if (focused) drawRoundRect(Color.White.copy(alpha = 0.8f), Offset.Zero, size, CornerRadius(h * 0.2f), style = Stroke(h * 0.04f))
        }
    }
}

/** Where a cover's hinge runs. */
internal enum class Hinge { BOTTOM, TOP, LEFT }

/**
 * A hinged acrylic cover over [content]. [openness] 0 is shut, 1 is fully open; the cover turns
 * about its hinge in perspective, with a smoked tint and a reflection that fades as it opens.
 */
@Composable
internal fun HingedCover(
    openness: () -> Float,
    hinge: Hinge,
    plain: Boolean,
    modifier: Modifier = Modifier,
    glass: CoverGlass = CoverGlass.SMOKED,
) {
    Box(
        modifier.graphicsLayer {
            val angle = 105f * openness().coerceIn(0f, 1f)
            cameraDistance = 14f * density
            transformOrigin = when (hinge) {
                Hinge.BOTTOM -> TransformOrigin(0.5f, 1f)
                Hinge.TOP -> TransformOrigin(0.5f, 0f)
                Hinge.LEFT -> TransformOrigin(0f, 0.5f)
            }
            when (hinge) {
                Hinge.BOTTOM -> rotationX = angle
                Hinge.TOP -> rotationX = -angle
                Hinge.LEFT -> rotationY = -angle
            }
            // Past edge-on the cover shows its back; it stays faint rather than vanishing.
            alpha = if (angle > 88f) 0.55f else 1f
        }.drawWithCache {
            val corner = CornerRadius(size.minDimension * 0.03f)
            onDrawBehind {
                // Smoked, nearly clear acrylic: a light darkening, a bright bevel and one soft diagonal glare.
                when (glass) {
                    CoverGlass.CLEAR -> drawRoundRect(Color(0xFF0E1014).copy(alpha = 0.06f), cornerRadius = corner)
                    CoverGlass.SMOKED -> drawRoundRect(Color(0xFF0E1014).copy(alpha = if (plain) 0.24f else 0.18f), cornerRadius = corner)
                    CoverGlass.FROSTED -> drawRoundRect(Color(0xFFD9DEE5).copy(alpha = 0.34f), cornerRadius = corner)
                }
                val edge = size.minDimension * 0.006f
                drawRoundRect(Color.White.copy(alpha = 0.32f), cornerRadius = corner, style = Stroke(edge))
                drawRoundRect(
                    Color.White.copy(alpha = 0.10f), Offset(edge * 3f, edge * 3f), Size(size.width - edge * 6f, size.height - edge * 6f),
                    corner, style = Stroke(edge),
                )
                if (!plain) {
                    drawRoundRect(
                        Brush.linearGradient(
                            0f to Color.Transparent, 0.30f to Color.Transparent, 0.38f to Color.White.copy(alpha = 0.09f),
                            0.46f to Color.Transparent, 0.70f to Color.Transparent, 0.74f to Color.White.copy(alpha = 0.05f),
                            0.78f to Color.Transparent,
                            start = Offset.Zero, end = Offset(size.width, size.height),
                        ),
                        cornerRadius = corner,
                    )
                }
            }
        },
    )
}
