package com.music.bitchord.desktop

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import org.jetbrains.skia.BlendMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.Paint
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Rect as SkiaRect

/** The deck's pictures: its body without tape, door and needles, every key pushed in, the door on its way down, and the knob's grip. */
internal class SignatureDeckSet(override val level: Float, val body: Image, val pressed: Image, val door: List<Image>, val knob: List<Image>) : SignaturePictures {
    val images = listOf(body, pressed) + door + knob
}

internal val SignatureDeckAssets = SignatureStore<Unit, SignatureDeckSet> { _, level ->
    coroutineScope {
        fun picture(name: String) = async(Dispatchers.Default) { signaturePicture("deck/$name", level) }
        val body = picture("body")
        val pressed = picture("pressed")
        val door = List(SignatureDeckGeometry.DOOR_STEPS) { picture("door_$it") }
        val knob = List(SignatureDeckGeometry.KNOB_STEPS) { picture("knob_$it") }
        SignatureDeckSet(level, body.await(), pressed.await(), door.awaitAll(), knob.awaitAll())
    }
}

/** Draws [image], cut out at [cut], onto a canvas whose own top left stands at [origin] centimetres and is [cm] pixels to one. */
private fun DrawScope.cutout(image: Image, cut: SignatureDeckGeometry.Cut, cm: Float, origin: Offset = Offset.Zero, alpha: Float = 1f, mode: BlendMode = BlendMode.SRC_OVER) {
    val to = cut.area.translate(-origin)
    drawIntoCanvas { canvas ->
        Paint().use {
            it.setAlphaf(alpha)
            it.blendMode = mode
            canvas.nativeCanvas.drawImageRect(image, SkiaRect.makeWH(image.width.toFloat(), image.height.toFloat()),
                SkiaRect.makeLTRB(to.left * cm, to.top * cm, to.right * cm, to.bottom * cm), SamplingMode.LINEAR, it, true)
        }
    }
}

@Composable
internal fun SignatureDeckBody(pictures: State<SignatureDeckSet?>, modifier: Modifier) = Canvas(modifier) {
    val cm = size.width / SignatureDeckGeometry.VIEW_WIDTH
    // The light it takes from the shelf it stands on.
    val foot = Offset(size.width / 2, size.height * 0.955f)
    drawContext.canvas.save()
    drawContext.canvas.translate(foot.x, foot.y)
    drawContext.canvas.scale(1f, 0.07f)
    drawCircle(Brush.radialGradient(0f to Color.Black.copy(alpha = 0.75f), 0.75f to Color.Black.copy(alpha = 0.5f), 1f to Color.Transparent, center = Offset.Zero, radius = size.width * 0.5f), size.width * 0.5f, Offset.Zero)
    drawContext.canvas.restore()
    cutout(pictures.value?.body ?: return@Canvas, SignatureDeckGeometry.whole, cm)
}

/** The door over the bay, folding down towards the viewer: frame and reflections rendered, the glass tinted as the listener chose. */
@Composable
internal fun SignatureDeckDoor(pictures: State<SignatureDeckSet?>, openness: () -> Float, glass: CoverGlass, plain: Boolean, modifier: Modifier) = Canvas(modifier) {
    val steps = pictures.value?.door ?: return@Canvas
    val cm = size.width / SignatureDeckGeometry.VIEW_WIDTH
    val open = openness().coerceIn(0f, 1f)
    val tint = when (glass) {
        CoverGlass.CLEAR -> null
        CoverGlass.SMOKED -> Color(0xFF08090B).copy(alpha = 0.12f)
        CoverGlass.FROSTED -> Color(0xFFD9DEE5).copy(alpha = 0.34f)
    }
    if (tint != null) {
        val pane = Path()
        SignatureDeckGeometry.glass(open).forEachIndexed { i, p -> if (i == 0) pane.moveTo(p.x * cm, p.y * cm) else pane.lineTo(p.x * cm, p.y * cm) }
        pane.close()
        drawPath(pane, tint)
    }
    val at = open * (steps.size - 1)
    val index = at.toInt().coerceAtMost(steps.size - 1)
    val part = at - index
    if (part < 0.01f || plain) {
        cutout(steps[if (part > 0.5f) index + 1 else index], SignatureDeckGeometry.door, cm)
    } else {
        // One step dissolves into the next, both parts adding up to one door.
        drawIntoCanvas { it.nativeCanvas.saveLayer(null, null) }
        cutout(steps[index], SignatureDeckGeometry.door, cm, alpha = 1 - part)
        cutout(steps[index + 1], SignatureDeckGeometry.door, cm, alpha = part, mode = BlendMode.PLUS)
        drawIntoCanvas { it.restore() }
    }
}

/** What a key of the deck looks like: nothing at rest, for the body shows it; its own part of the pushed-in picture as it travels. */
internal class SignatureKeyArt(private val pictures: State<SignatureDeckSet?>, private val area: Rect) {
    fun draw(scope: DrawScope, travel: Float, glow: Float, focused: Boolean) = with(scope) {
        val cm = size.width / area.width
        if (travel > 0.01f) pictures.value?.let {
            // The gap around the key is part of the picture, and so is its upper side, seen from above.
            val gap = 0.10f * cm
            clipRect(-gap, -0.28f * cm, size.width + gap, size.height + gap) { cutout(it.pressed, SignatureDeckGeometry.keys, cm, area.topLeft, travel.coerceIn(0f, 1f)) }
        }
        if (glow > 0.01f) {
            drawRect(Brush.radialGradient(listOf(HardwareColors.amber.copy(alpha = 0.16f * glow), Color.Transparent), radius = size.width * 0.45f))
        }
        if (focused) drawRoundRect(Color.White.copy(alpha = 0.85f), cornerRadius = CornerRadius(0.11f * cm), style = Stroke(0.05f * cm))
    }

    /** How far the lettering moves with the key's front, in pixels of a key [width] pixels wide. */
    fun shift(travel: Float, width: Float): Offset {
        val middle = area.center
        val x = (middle.x - SignatureDeckGeometry.VIEW_WIDTH / 2)
        val eye = SignatureDeckGeometry.place(0f, 20f, 0f).y
        val back = (120f - SignatureDeckGeometry.KEY_Z) / (120f - SignatureDeckGeometry.KEY_IN_Z) - 1f
        return Offset(x * back, (middle.y - eye) * back) * (travel * width / area.width)
    }
}

/** The knob at [degrees]: the light stays on it while the knurling and the champagne index go round. The canvas is the dial's own square. */
internal fun DrawScope.signatureKnob(pictures: SignatureDeckSet?, degrees: Float, focused: Boolean) {
    pictures ?: return
    val dial = SignatureDeckGeometry.dial
    val cm = size.width / dial.width
    cutout(pictures.knob[SignatureDeckGeometry.grip(degrees)], SignatureDeckGeometry.knob, cm, dial.topLeft)
    rotate(degrees, center) {
        val w = 0.14f * cm
        val top = Offset(center.x - w / 2, center.y - 2.08f * cm)
        val mark = Size(w, 0.87f * cm)
        drawRoundRect(Color.Black.copy(alpha = 0.45f), top - Offset(0.03f * cm, 0.03f * cm), Size(mark.width + 0.06f * cm, mark.height + 0.06f * cm), CornerRadius(w / 2))
        drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFFF3D2A4), Color(0xFFB98A5A)), top.x, top.x + w), top, mark, CornerRadius(w / 3))
    }
    if (focused) drawCircle(Color.White.copy(alpha = 0.8f), 2.72f * cm, center, style = Stroke(0.05f * cm))
}

/** One needle and its peak light over the rendered face, both from the level Brio measured. The canvas is the whole deck's. */
@Composable
internal fun SignatureDeckMeter(channel: VuChannel, left: Boolean, plain: Boolean, modifier: Modifier) = Canvas(modifier) {
    val cm = size.width / SignatureDeckGeometry.VIEW_WIDTH
    val window = SignatureDeckGeometry.meter(left)
    // The hood covers the needle's foot.
    val hood = window.bottom - SignatureDeckGeometry.METER_H * 0.105f
    clipRect(window.left * cm, window.top * cm, window.right * cm, hood * cm) {
        if (!plain) {
            val (foot, tip) = SignatureDeckGeometry.needle(left, channel.needle, SignatureDeckGeometry.FACE_Z)
            val fall = Offset(0.06f, 0.05f)
            drawLine(Color.Black.copy(alpha = 0.20f), (foot + fall) * cm, (tip + fall) * cm, 0.06f * cm, StrokeCap.Round)
        }
        val (foot, tip) = SignatureDeckGeometry.needle(left, channel.needle)
        val middle = foot + (tip - foot) * 0.5f
        drawLine(Color(0xFF15110E), foot * cm, tip * cm, 0.026f * cm)
        drawLine(Color(0xFF15110E), foot * cm, middle * cm, 0.040f * cm)
        val lamp = Offset(window.right - 0.45f, hood - 0.40f) * cm
        translate(lamp.x, lamp.y) { peakLight(channel.light, Offset.Zero, 0.11f * cm, plain) }
    }
}
