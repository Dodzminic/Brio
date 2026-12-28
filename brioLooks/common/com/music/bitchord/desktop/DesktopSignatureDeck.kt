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
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import org.jetbrains.skia.BlendMode
import org.jetbrains.skia.ColorFilter
import org.jetbrains.skia.Image
import org.jetbrains.skia.Paint
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Rect as SkiaRect

/** One rendered part, and the place in centimetres from the picture's top left where it belongs. */
internal class SignaturePart(val image: Image, val area: Rect)

/** The parts of one folder by name; a step of a moving part ends in its number. */
internal class SignatureParts(override val level: Float, private val parts: Map<String, SignaturePart>) : SignaturePictures {
    operator fun get(name: String): SignaturePart? = parts[name]
    val images get() = parts.values.map { it.image }
}

/**
 * Loads /signature/[folder], whose index.txt names each part with its place in packed pixels, [scale] to a centimetre.
 * A part that differs between finishes has one picture for each, named for it; graphite's has the plain name.
 */
internal suspend fun loadSignatureParts(folder: String, scale: Float, finish: MachineFinish, level: Float, wanted: (String) -> Boolean = { true }): SignatureParts = coroutineScope {
    val index = signatureIndex(folder)
    val others = MachineFinish.entries.map { "_" + it.name.lowercase() }
    val own = "_" + finish.name.lowercase()
    index.filterKeys { name -> others.none { name.endsWith(it) } && wanted(name) }.map { (name, box) ->
        val dressed = (name + own).takeIf { it in index }
        async(Dispatchers.Default) {
            val at = dressed?.let(index::getValue) ?: box
            name to SignaturePart(signaturePicture("$folder/${dressed ?: name}", level), Rect(at.left / scale, at.top / scale, at.right / scale, at.bottom / scale))
        }
    }.awaitAll().toMap().let { SignatureParts(level, it) }
}

internal fun signatureIndex(folder: String): Map<String, Rect> =
    checkNotNull(signatureFile("signature/$folder/index.txt")) { "No Signature pictures in $folder" }.decodeToString().let { text ->
        text.lineSequence().filter { it.isNotBlank() }.associate { line ->
            val (name, x, y, w, h) = line.trim().split(' ')
            name to Rect(x.toFloat(), y.toFloat(), x.toFloat() + w.toFloat(), y.toFloat() + h.toFloat())
        }
    }

internal val SignatureMachines = SignatureStore<Pair<SignatureMachine, MachineFinish>, SignatureParts> { (machine, finish), level ->
    loadSignatureParts(machine.folder, machine.scale, finish, level)
}

/** A rendered machine on screen, and its pictures while they are loaded. */
internal class SignatureStage(val machine: SignatureMachine, val pictures: State<SignatureParts?>) {
    val ready get() = pictures.value != null
}

/** Draws [part] onto a canvas whose own top left stands at [origin] centimetres and is [cm] pixels to one. */
internal fun DrawScope.cutout(part: SignaturePart?, cm: Float, origin: Offset = Offset.Zero, alpha: Float = 1f, mode: BlendMode = BlendMode.SRC_OVER, filter: ColorFilter? = null) {
    part ?: return
    val to = part.area.translate(-origin)
    drawIntoCanvas { canvas ->
        Paint().use {
            it.setAlphaf(alpha)
            it.blendMode = mode
            it.colorFilter = filter
            canvas.nativeCanvas.drawImageRect(part.image, SkiaRect.makeWH(part.image.width.toFloat(), part.image.height.toFloat()),
                SkiaRect.makeLTRB(to.left * cm, to.top * cm, to.right * cm, to.bottom * cm), SamplingMode.LINEAR, it, true)
        }
    }
}

@Composable
internal fun SignatureBody(stage: SignatureStage, modifier: Modifier) = Canvas(modifier) {
    val cm = size.width / stage.machine.viewWidth
    // The light it takes from the shelf it stands on.
    val foot = Offset(size.width / 2, size.height * 0.955f)
    drawContext.canvas.save()
    drawContext.canvas.translate(foot.x, foot.y)
    drawContext.canvas.scale(1f, 0.07f)
    drawCircle(Brush.radialGradient(0f to Color.Black.copy(alpha = 0.75f), 0.75f to Color.Black.copy(alpha = 0.5f), 1f to Color.Transparent, center = Offset.Zero, radius = size.width * 0.5f), size.width * 0.5f, Offset.Zero)
    drawContext.canvas.restore()
    cutout(stage.pictures.value?.get("body"), cm)
}

/** The door over the bay, folding down towards the viewer: frame and reflections rendered, the glass tinted as the listener chose. */
@Composable
internal fun SignatureDoor(stage: SignatureStage, openness: () -> Float, glass: CoverGlass, plain: Boolean, modifier: Modifier) = Canvas(modifier) {
    val set = stage.pictures.value ?: return@Canvas
    val steps = List(SignatureMachine.COVER_STEPS) { set["${stage.machine.cover}_$it"] }
    val cm = size.width / stage.machine.viewWidth
    val open = openness().coerceIn(0f, 1f)
    val tint = when (glass) {
        CoverGlass.CLEAR -> null
        CoverGlass.SMOKED -> Color(0xFF08090B).copy(alpha = 0.12f)
        CoverGlass.FROSTED -> Color(0xFFD9DEE5).copy(alpha = 0.34f)
    }
    if (tint != null) {
        val pane = Path()
        stage.machine.glass(open).forEachIndexed { i, p -> if (i == 0) pane.moveTo(p.x * cm, p.y * cm) else pane.lineTo(p.x * cm, p.y * cm) }
        pane.close()
        drawPath(pane, tint)
    }
    val at = open * (steps.size - 1)
    val index = at.toInt().coerceAtMost(steps.size - 1)
    val part = at - index
    // A picture made a few degrees away, stretched until its pane lies where the pane is now: no edge is ever seen twice.
    val now = stage.machine.glass(open)
    fun step(number: Int, alpha: Float, mode: BlendMode = BlendMode.SRC_OVER) {
        val made = stage.machine.glass(number / (steps.size - 1f))
        val wide = (now[1].x + now[2].x - now[0].x - now[3].x) / (made[1].x + made[2].x - made[0].x - made[3].x)
        val high = (now[2].y - now[0].y) / (made[2].y - made[0].y)
        translate(((now[0].x + now[1].x) - (made[0].x + made[1].x) * wide) / 2 * cm, (now[0].y - made[0].y * high) * cm) {
            scale(wide, high, Offset.Zero) { cutout(steps[number], cm, alpha = alpha, mode = mode) }
        }
    }
    if (part < 0.01f || plain) {
        step(if (part > 0.5f) index + 1 else index, 1f)
    } else {
        // One step dissolves into the next, both parts adding up to one door.
        drawIntoCanvas { it.nativeCanvas.saveLayer(null, null) }
        step(index, 1 - part)
        step(index + 1, part, BlendMode.PLUS)
        drawIntoCanvas { it.restore() }
    }
}

/** What a key of a rendered machine looks like: nothing at rest, for the body shows it; its own part of the pushed-in picture as it travels. */
internal class SignatureKeyArt(private val stage: SignatureStage, private val area: Rect, private val pressed: String = "pressed") {
    fun draw(scope: DrawScope, travel: Float, glow: Float, focused: Boolean) = with(scope) {
        val cm = size.width / area.width
        if (travel > 0.01f) stage.pictures.value?.let {
            // The gap around the key is part of the picture, and so is its upper side, seen from above.
            val gap = 0.10f * cm
            clipRect(-gap, -0.28f * cm, size.width + gap, size.height + gap) { cutout(it[pressed], cm, area.topLeft, travel.coerceIn(0f, 1f)) }
        }
        if (glow > 0.01f) {
            drawRect(Brush.radialGradient(listOf(HardwareColors.amber.copy(alpha = 0.16f * glow), Color.Transparent), radius = size.width * 0.45f))
        }
        if (focused) drawRoundRect(Color.White.copy(alpha = 0.85f), cornerRadius = CornerRadius(0.11f * cm), style = Stroke(0.05f * cm))
    }

    /** How far the lettering moves with the key's front, in pixels of a key [width] pixels wide. */
    fun shift(travel: Float, width: Float): Offset = stage.machine.recede(area.center) * (travel * width / area.width)
}

/** The knob at [degrees]: the light stays on it while the knurling and the champagne index go round. The canvas is the dial's own square. */
internal fun DrawScope.signatureKnob(stage: SignatureStage, degrees: Float, focused: Boolean) {
    val pictures = stage.pictures.value ?: return
    val dial = stage.machine.dial
    val cm = size.width / dial.width
    cutout(pictures["knob_${stage.machine.grip(degrees)}"], cm, dial.topLeft)
    // What is drawn on it was measured on the deck's knob.
    val u = cm * stage.machine.knobRadius / SignatureDeck.knobRadius
    rotate(degrees, center) {
        val w = 0.14f * u
        val top = Offset(center.x - w / 2, center.y - 2.08f * u)
        val mark = Size(w, 0.87f * u)
        drawRoundRect(Color.Black.copy(alpha = 0.45f), top - Offset(0.03f * u, 0.03f * u), Size(mark.width + 0.06f * u, mark.height + 0.06f * u), CornerRadius(w / 2))
        drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFFF3D2A4), Color(0xFFB98A5A)), top.x, top.x + w), top, mark, CornerRadius(w / 3))
    }
    if (focused) drawCircle(Color.White.copy(alpha = 0.8f), 2.72f * u, center, style = Stroke(0.05f * u))
}

/** One needle and its peak light over the rendered face, both from the level Brio measured. The canvas is the whole machine's. */
@Composable
internal fun SignatureMeter(machine: SignatureMachine, channel: VuChannel, left: Boolean, plain: Boolean, modifier: Modifier) = Canvas(modifier) {
    val cm = size.width / machine.viewWidth
    val window = machine.meter(left)
    // The hood covers the needle's foot.
    val hood = window.bottom - machine.meterH * 0.105f
    clipRect(window.left * cm, window.top * cm, window.right * cm, hood * cm) {
        if (!plain) {
            val (foot, tip) = machine.needle(left, channel.needle, machine.faceZ)
            val fall = Offset(0.06f, 0.05f)
            drawLine(Color.Black.copy(alpha = 0.20f), (foot + fall) * cm, (tip + fall) * cm, 0.06f * cm, StrokeCap.Round)
        }
        val (foot, tip) = machine.needle(left, channel.needle)
        val middle = foot + (tip - foot) * 0.5f
        drawLine(Color(0xFF15110E), foot * cm, tip * cm, 0.026f * cm)
        drawLine(Color(0xFF15110E), foot * cm, middle * cm, 0.040f * cm)
        val lamp = Offset(window.right - 0.45f, hood - 0.40f) * cm
        translate(lamp.x, lamp.y) { peakLight(channel.light, Offset.Zero, 0.11f * cm, plain) }
    }
}
