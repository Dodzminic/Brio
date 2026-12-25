package com.music.bitchord.desktop

import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.FilterMipmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import com.music.bitchord.ui.components.LocalReduceMotion
import com.music.bitchord.ui.player.HardwareTurntable
import com.music.bitchord.ui.player.PlayerArtworkFrame
import com.music.bitchord.ui.player.TurningMarks
import com.music.bitchord.ui.player.TurntableArt
import com.music.bitchord.ui.player.TurntableGeometry
import org.jetbrains.skia.BlendMode
import org.jetbrains.skia.ColorFilter
import org.jetbrains.skia.Image
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect as SkiaRect

/** The rendered record, which fits every turntable. */
internal val SignatureRecords = SignatureStore<Unit, SignatureParts> { _, level -> loadSignatureParts("record", SignatureTurntable.scale, MachineFinish.GRAPHITE, level) }

/** Any part's own shape in black, for the shadow it throws. */
internal val shade = ColorFilter.makeBlend(0xFF000000.toInt(), BlendMode.SRC_IN)

/** What the shared turntable draws here: the arm and places of [stage], and the rendered record when it is chosen. */
@Composable
internal fun rememberTurntableArt(stage: SignatureStage?, pixels: Float): TurntableArt? {
    val saved by DesktopAnalogSkins.record.collectAsState()
    val record = (LocalHardwareLook.current?.record ?: saved) == RecordSkin.SIGNATURE && !SignatureRecords.failed.collectAsState().value
    val disc = if (record) SignatureRecords.rememberSet(Unit, signatureLevel(pixels, SignatureTurntable.mechanism.width * SignatureTurntable.scale)) else null
    val plain by DesktopAppearanceSettings.performanceMode.collectAsState()
    if (stage == null && disc == null) return null
    return remember(stage?.pictures, disc, plain) {
        TurntableArt(
            geometry = stage?.let { { size -> SignatureTurntable.geometry(size.width) } },
            arm = stage?.let { { swing, raised -> signatureArm(it.pictures.value, swing, raised, plain) } },
            record = disc?.let { { artwork, geometry, turned, held, modifier -> SignatureRecord(it, artwork, geometry, turned, held, modifier) } },
        )
    }
}

/** The arm on its pivot, pointing at [swing] degrees: the picture lit nearest that angle, turned the rest of the way. */
private fun DrawScope.signatureArm(parts: SignatureParts?, swing: Float, raised: Float, plain: Boolean) {
    parts ?: return
    val cm = size.width / SignatureTurntable.mechanism.width
    val pivot = SignatureTurntable.arm * cm
    val (index, part, turn) = SignatureTurntable.armStep(swing)
    // What it throws on the record grows and softens as it is lifted.
    val away = 0.42f + 0.55f * raised
    for (pass in if (plain) 1..1 else 0..2) translate((away + pass * 0.10f) * cm, (away * 1.3f + pass * 0.12f) * cm) {
        rotate(turn, pivot) { cutout(parts["arm_$index"], cm, alpha = (if (plain) 0.34f else 0.15f) - 0.03f * raised, filter = shade) }
    }
    scale(1f + raised * 0.018f, 1f + raised * 0.018f, pivot) {
        rotate(turn, pivot) { cutout(parts["arm_$index"], cm) }
        if (!plain && part > 0.01f) rotate(turn - 5f, pivot) { cutout(parts["arm_${index + 1}"], cm, alpha = part) }
    }
}

/** The record in front of a light that stays where it is; what turns is the cover on its label. */
@Composable
private fun SignatureRecord(parts: State<SignatureParts?>, artwork: Any?, geometry: (androidx.compose.ui.geometry.Size) -> TurntableGeometry, turned: () -> Float, held: () -> Float, modifier: Modifier) {
    val cover by rememberSignatureCover(artwork)
    Canvas(modifier) {
        val set = parts.value ?: return@Canvas
        val disc = set["record"] ?: return@Canvas
        val g = geometry(size)
        val up = held().coerceIn(0f, 1f)
        val cm = g.radius * 2 / disc.area.width
        val origin = disc.area.center - g.center / cm
        val fall = Offset(0.10f + 0.9f * up, 0.16f + 1.5f * up) * cm
        drawCircle(
            Brush.radialGradient(0.90f to Color.Black.copy(alpha = 0.55f - 0.2f * up), 1f to Color.Transparent, center = g.center + fall, radius = g.radius * (1.035f + 0.06f * up)),
            g.radius * (1.035f + 0.06f * up), g.center + fall,
        )
        scale(1f + up * 0.05f, 1f + up * 0.05f, g.center) {
            cutout(disc, cm, origin)
            val r = SignatureTurntable.LABEL_RADIUS / SignatureTurntable.RECORD_RADIUS * g.radius
            with(TurningMarks.vinyl) { draw(g.center, r * 1.12f, g.radius * 0.975f, turned()) }
            clipPath(Path().apply { addOval(Rect(g.center, r)) }) {
                rotate(turned(), g.center) { label(cover, g.center, r) }
                cutout(set["label"], cm, origin, mode = BlendMode.MULTIPLY)
            }
            // The hole at the middle shows the spindle.
            drawCircle(Color(0xFF0A0A0B), r * 0.082f, g.center)
            drawCircle(Brush.radialGradient(listOf(Color(0xFFF2F2F4), Color(0xFF77787D)), g.center - Offset(r, r) * 0.02f, r * 0.07f), r * 0.064f * (1 - up), g.center)
        }
    }
}

/** Smaller copies are used for a small label, so a sharp cover does not shimmer as it turns. */
private val LABEL_SAMPLING = FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR)

/** A round label with [cover] on it, or plain dark paper. */
internal fun DrawScope.label(cover: Image?, middle: Offset, radius: Float) {
    if (cover == null) {
        drawCircle(Brush.linearGradient(listOf(Color(0xFF4A4B51), Color(0xFF1C1D21)), middle - Offset(radius, radius), middle + Offset(radius, radius)), radius, middle)
        return
    }
    val edge = minOf(cover.width, cover.height).toFloat()
    drawIntoCanvas {
        it.nativeCanvas.drawImageRect(cover, SkiaRect.makeXYWH((cover.width - edge) / 2, (cover.height - edge) / 2, edge, edge),
            SkiaRect.makeXYWH(middle.x - radius, middle.y - radius, radius * 2, radius * 2), LABEL_SAMPLING, null as Paint?, true)
    }
}

/** The Signature turntable in the standard player: the deck alone, without its panel or dust cover. */
@Composable
internal fun SignatureTurntableArtwork(frame: PlayerArtworkFrame, modifier: Modifier) = BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
    val machine = SignatureTurntable
    val shown = machine.mechanism
    val width = minOf(maxWidth, maxHeight * (shown.width / shown.height)) * 0.98f
    val pixels = with(LocalDensity.current) { width.toPx() }
    val reduced = frame.reducedMotion || LocalReduceMotion.current
    val transition = rememberMechanicalTransition(frame.trackKey, frame.previousKey, frame.nextKey, reduced || frame.preview)
    val failed by SignatureMachines.failed.collectAsState()
    val finish = rememberMachineSettings(HardwareDevice.TURNTABLE).finish
    val stage = if (failed) null else SignatureStage(machine, SignatureMachines.rememberSet(machine to finish, signatureLevel(pixels, shown.width * machine.scale)))
    Box(Modifier.size(width, width * (shown.height / shown.width))) {
        if (stage != null) Canvas(Modifier.fillMaxSize()) { clipRect { cutout(stage.pictures.value?.get("body"), size.width / shown.width) } }
        HardwareTurntable(
            frame.artwork, frame.trackKey, frame.playing, frame.durationMs, frame.shown, frame.onScrub, frame.onFinish, frame.onCancel,
            exchange = { transition.progress.value }, forward = transition.direction == TransitionDirection.FORWARD,
            accent = frame.accent, modifier = Modifier.fillMaxSize(), art = rememberTurntableArt(stage, pixels),
        )
    }
}
