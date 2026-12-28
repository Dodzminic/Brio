package com.music.bitchord.desktop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import com.music.bitchord.ui.player.TurningMarks
import org.jetbrains.skia.BlendMode
import org.jetbrains.skia.ColorFilter
import org.jetbrains.skia.Image
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Rect as SkiaRect

/** The rendered reels, which fit every reel machine. */
internal val SignatureReels = SignatureStore<Unit, SignatureParts> { _, level -> loadSignatureParts("reels", SignatureReelDeck.scale, MachineFinish.GRAPHITE, level) }

/** The same for a picture of them, which stands still: only the first position of each part. */
internal val SignatureStandingReels = SignatureStore<Unit, SignatureParts> { _, level ->
    loadSignatureParts("reels", SignatureReelDeck.scale, MachineFinish.GRAPHITE, level) { it.last() !in '1'..'7' && !it.startsWith("blur") }
}

private const val REEL_STEPS = 8
private const val REEL_STEP = 120.0 / REEL_STEPS

/** The transport's plate, for the standard player: the machine without its panel of controls. The canvas is the transport's own 720 by 440. */
@Composable
internal fun SignatureTransport(stage: SignatureStage, modifier: Modifier) = Canvas(modifier) {
    val deck = SignatureReelDeck
    val cm = size.width / deck.transport.width
    val outline = Path().apply {
        deck.outline.map { (it - deck.transport.topLeft) * cm }.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }
        close()
    }
    clipPath(outline) { cutout(stage.pictures.value?.get("body"), cm, deck.transport.topLeft) }
}

/** Rollers, tension arms and head cover, which the tape runs behind. The canvas is the transport's. */
internal fun DrawScope.signatureRollers(stage: SignatureStage, takeUp: Double) {
    val transport = SignatureReelDeck.transport
    val cm = size.width / transport.width
    cutout(stage.pictures.value?.get("over"), cm, transport.topLeft)
    DesktopReelGeometry.guides.forEach { guide ->
        rollerMarks((SignatureReelDeck.guide(guide.center, ROLLER_Z) - transport.topLeft) * cm, guide.radius * SignatureReelDeck.UNIT * SignatureReelDeck.zoom(ROLLER_Z) * cm, guide.radius, takeUp)
    }
}

/**
 * One rendered reel, turned [degrees] anticlockwise in front of a light that stays where it is: the rear flange, the tape
 * wound to [radius] of a full pack, the front flange and the cover on its label. The canvas is the square a drawn reel fills.
 */
internal fun DrawScope.signatureReel(parts: SignatureParts?, left: Boolean, degrees: Double, radius: Float, blur: Float, cover: Image?, plain: Boolean) {
    parts ?: return
    val wheel = SignatureReelDeck.wheel(left)
    val cm = size.width / wheel.width
    val side = if (left) "l" else "r"
    fun hub(z: Float) = (SignatureReelDeck.hub(left, z) - wheel.topLeft) * cm
    fun reach(centimetres: Float, z: Float) = centimetres * SignatureReelDeck.zoom(z) * cm
    fun disc(r: Float, z: Float) = Path().apply { addOval(Rect(hub(z), reach(r, z))) }
    /** A part turned from the angle it was rendered at. */
    fun turned(name: String, z: Float, by: Double, alpha: Float = 1f, filter: ColorFilter? = null) =
        rotate(-by.toFloat(), hub(z)) { cutout(parts[name], cm, wheel.topLeft, alpha, filter = filter) }
    val (index, part) = SignatureGeometry.step(degrees, REEL_STEPS, 120.0)
    val after = (index + 1) % REEL_STEPS

    turned("rear_$side$index", REAR_Z, part * REEL_STEP)
    val pack = FULL_PACK * radius
    val flange = disc(FLANGE - 0.1f, PLATE_Z)
    clipPath(disc(pack, PACK_Z)) {
        cutout(parts["pack_$side"], cm, wheel.topLeft)
        with(TurningMarks.tape) { draw(hub(PACK_Z), reach(LABEL, PACK_Z), reach(pack, PACK_Z), -degrees.toFloat(), 1 - blur) }
        // The flange stands above the tape and shades it past its own edges.
        if (!plain) translate(0.07f * cm, 0.12f * cm) { turned("plate_$side$index", PLATE_Z, part * REEL_STEP, 0.55f * (1 - blur), shade) }
    }
    drawCircle(Color(0xFF0D0806), reach(pack, PACK_Z), hub(PACK_Z), style = Stroke(0.035f * cm))
    // Beyond the tape the front flange shades the rear one.
    if (!plain) clipPath(flange) {
        clipPath(disc(pack, PACK_Z), ClipOp.Difference) { translate(0.12f * cm, 0.20f * cm) { turned("plate_$side$index", PLATE_Z, part * REEL_STEP, 0.45f * (1 - blur), shade) } }
    }
    if (plain) {
        turned("plate_$side$index", PLATE_Z, part * REEL_STEP)
    } else {
        // Each step was lit at its own angle, and one fades into the next.
        if (blur < 1f) {
            turned("plate_$side$index", PLATE_Z, part * REEL_STEP, 1 - blur)
            turned("plate_$side$after", PLATE_Z, (part - 1) * REEL_STEP, part.toFloat() * (1 - blur))
        }
        if (blur > 0f) turned("blur_$side", PLATE_Z, 0.0, blur)
    }

    // The cover printed on the hub's label, which turns; the light on the label does not.
    val label = hub(LABEL_Z)
    val r = reach(LABEL, LABEL_Z)
    clipPath(disc(LABEL, LABEL_Z)) {
        rotate(-degrees.toFloat(), label) { label(cover, label, r) }
        cutout(parts["card_$side"], cm, wheel.topLeft, mode = BlendMode.MULTIPLY)
    }
}

/** The lock that holds a reel on its spindle, turning with it; [turn] is how far it has been turned free. The canvas is the transport's. */
internal fun DrawScope.signatureLocks(parts: SignatureParts?, supply: Double, takeUp: Double, turn: Float) {
    parts ?: return
    val transport = SignatureReelDeck.transport
    val cm = size.width / transport.width
    for (left in listOf(true, false)) {
        val (index, part) = SignatureGeometry.step((if (left) supply else takeUp) - turn * 60.0, REEL_STEPS, 120.0)
        val hub = (SignatureReelDeck.hub(left, LOCK_Z) - transport.topLeft) * cm
        rotate(-(part * REEL_STEP).toFloat(), hub) { cutout(parts["lock_${if (left) "l" else "r"}$index"], cm, transport.topLeft) }
    }
}

// Depths and radii of reel_layers.py.
private const val REAR_Z = 1.14f
private const val PACK_Z = 1.92f
private const val PLATE_Z = 2.17f
private const val LABEL_Z = 2.21f
private const val LOCK_Z = 2.6f
private const val ROLLER_Z = 2.17f
private const val FLANGE = 9.30f
private const val FULL_PACK = 8.317f
private const val LABEL = 3.06f
