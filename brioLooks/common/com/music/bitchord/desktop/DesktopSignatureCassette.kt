package com.music.bitchord.desktop

import com.music.bitchord.nanoTime
import com.music.bitchord.ui.player.TurningMarks
import androidx.compose.ui.graphics.toArgb
import org.jetbrains.skia.Shader
import org.jetbrains.skia.PathEffect
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.ui.player.PlayerArtworkFrame
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.exp
import org.jetbrains.skia.Canvas as SkiaCanvas
import org.jetbrains.skia.BlendMode
import org.jetbrains.skia.ClipMode
import org.jetbrains.skia.ColorFilter
import org.jetbrains.skia.Image
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Path
import org.jetbrains.skia.RRect
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode

/** The Signature canvas is the render's own 3:2 picture; the shell fills 10 of its 10.8 centimetres. */
internal const val SIGNATURE_ASPECT = SignatureGeometry.WIDTH / SignatureGeometry.HEIGHT


/** The reels under a hand. Letting go keeps them where the hand left them, and the music turns them on from there. */
private class ReelHand {
    /** The reel being held, true for the left one. */
    var held by mutableStateOf<Boolean?>(null)
        private set
    private var grip by mutableStateOf(zeroRotation)
    private var moved = zeroRotation

    fun hold(left: Boolean, at: TapeRotation) {
        grip = at
        held = left
    }

    fun letGo(music: TapeRotation) {
        if (held == null) return
        moved = TapeRotation(grip.supply - music.supply, grip.takeUp - music.takeUp)
        held = null
    }

    fun shown(music: TapeRotation) = if (held != null) grip else TapeRotation(music.supply + moved.supply, music.takeUp + moved.takeUp)
}

/** How fast a reel is really turning on screen, so it blurs when it winds and never while it plays. */
internal class ReelBlur {
    private var angle = Double.NaN
    private var at = 0L
    private var speed = 0.0

    fun sample(now: Double, nanos: Long): Float {
        val dt = (nanos - at) / 1e9
        if (!angle.isNaN() && dt in 0.001..0.2) {
            val moved = abs((now - angle + 540.0).mod(360.0) - 180.0)
            speed += (moved / dt - speed) * (1 - exp(-dt * 20))
        } else if (dt >= 0.2) {
            speed = 0.0
        }
        if (dt >= 0.001) {
            angle = now
            at = nanos
        }
        return ((speed - PLAYING_FAST) / (WINDING - PLAYING_FAST)).coerceIn(0.0, 1.0).toFloat()
    }

    private companion object {
        // A nearly empty pack plays at about 270 degrees a second.
        const val PLAYING_FAST = 420.0
        const val WINDING = 1300.0
    }
}

/**
 * The Signature skin: layers rendered from the original Brio cassette, put together again here so the reels turn,
 * the tape moves from one to the other and the cover sits on the card, all from the playhead the other skins use.
 */
@Composable
internal fun SignatureCassette(
    frame: PlayerArtworkFrame,
    plain: Boolean,
    rotation: () -> TapeRotation,
    /** How far through the song the tape packs stand; the pointer on the scale reads the playhead itself. */
    tape: () -> Float,
    width: Dp,
) {
    val pictures = rememberSignatureSet(with(LocalDensity.current) { width.toPx() }, still = frame.preview && frame.reducedMotion)
    val plate by rememberSignaturePlate(pictures.value ?: return, frame.artwork)
    val live by rememberUpdatedState(frame)
    val turning by rememberUpdatedState(rotation)
    val wound by rememberUpdatedState(tape)
    val hand = remember(frame.trackKey) { ReelHand() }
    val blurs = remember { ReelBlur() to ReelBlur() }
    val seekable = frame.onScrub != null && frame.durationMs > 0
    Box(
        Modifier.fillMaxSize().then(
            if (!seekable) Modifier else Modifier.pointerInput(frame.trackKey) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val toLayer = SignatureGeometry.WIDTH / size.width
                    val left = SignatureGeometry.reelAt(down.position * toLayer) ?: return@awaitEachGesture
                    val hub = SignatureGeometry.hub(left, SignatureGeometry.PLATE_Z) / toLayer
                    fun bearing(p: Offset) = -atan2(p.y - hub.y, p.x - hub.x) * 180.0 / PI
                    val transaction = live
                    val from = transaction.shown()
                    var started = zeroRotation
                    var last = bearing(down.position)
                    var turned = 0.0
                    var grabbed = false
                    var committed = false
                    try {
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            // A press that never turns the reel stays a press, for the player's own click and long press.
                            if (!grabbed) {
                                if (!change.pressed || change.isConsumed) break
                                if ((change.position - down.position).getDistance() < viewConfiguration.touchSlop) continue
                                grabbed = true
                                started = hand.shown(turning())
                                last = bearing(change.position)
                            }
                            val now = bearing(change.position)
                            turned += (now - last + 540.0).mod(360.0) - 180.0
                            last = now
                            change.consume()
                            transaction.onScrub?.invoke(signatureScrub(from, turned, transaction.durationMs))
                            // The held reel stays under the hand; the other pays out or takes up the same tape.
                            val radii = cassetteTape.radii(live.shown(), live.durationMs)
                            val other = if (left) radii.supply / radii.takeUp else radii.takeUp / radii.supply
                            hand.hold(left, TapeRotation(started.supply + turned * (if (left) 1.0 else other), started.takeUp + turned * (if (left) other else 1.0)))
                            if (!change.pressed) {
                                transaction.onFinish()
                                committed = true
                                break
                            }
                        }
                    } finally {
                        hand.letGo(turning())
                        if (grabbed && !committed) transaction.onCancel()
                    }
                }
            },
        ),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val radii = cassetteTape.radii(wound(), live.durationMs)
            val (left, right) = hand.shown(turning())
            val set = pictures.value ?: return@Canvas
            val rear = plate ?: return@Canvas
            val nanos = nanoTime()
            drawIntoCanvas {
                val canvas = it.nativeCanvas
                canvas.save()
                canvas.scale(size.width / SignatureGeometry.WIDTH, size.height / SignatureGeometry.HEIGHT)
                canvas.drawSignature(
                    set, rear, SignatureGeometry.packRadius(radii.supply), SignatureGeometry.packRadius(radii.takeUp), left, right,
                    if (plain) 0f else blurs.first.sample(left, nanos), if (plain) 0f else blurs.second.sample(right, nanos), plain,
                    if (live.durationMs > 0) cassetteTape.progress(live.shown(), live.durationMs) else null,
                )
                canvas.restore()
            }
        }
        SignatureLabel(frame, width, pictures.value?.finish)
        // Only the reels ask for the hand, so the pointer tells what can be turned.
        if (seekable) {
            val cm = width / SignatureGeometry.VIEW_WIDTH
            for (side in listOf(true, false)) {
                val hub = SignatureGeometry.hub(side, SignatureGeometry.PLATE_Z) / SignatureGeometry.SCALE
                val r = SignatureGeometry.FLANGE_RADIUS
                Box(
                    Modifier.offset(cm * (hub.x - r), cm * (hub.y - r)).layout { measurable, _ ->
                        val side = (cm * (r * 2)).roundToPx()
                        val placed = measurable.measure(androidx.compose.ui.unit.Constraints.fixed(side, side))
                        layout(side, side) { placed.place(0, 0) }
                    }.pointerHoverIcon(reelPointer(held = hand.held == side)),
                )
            }
        }
    }
}

/** The song engraved on the metal label, beside the wordmark that is part of the render. */
@Composable
private fun SignatureLabel(frame: PlayerArtworkFrame, width: Dp, finish: SignatureFinish?) {
    val cm = width / SignatureGeometry.VIEW_WIDTH
    // Champagne is a bright metal: dark print, or the song cannot be read.
    val bright = finish == SignatureFinish.CHAMPAGNE
    val ink = if (bright) Color(0xFF2B2016) else Color(0xFFE4E5E8)
    fun size(centimetres: Float) = (cm.value * centimetres).sp
    fun at(x: Float, y: Float) = SignatureGeometry.place(x, y, SignatureGeometry.LABEL_Z) / SignatureGeometry.SCALE
    val style = TextStyle(fontWeight = FontWeight.Medium)
    @Composable
    fun line(text: String, x: Float, top: Float, w: Float, height: Float, alpha: Float, align: TextAlign = TextAlign.Start) = at(x, top).let {
        Text(
            text, color = ink.copy(alpha = if (bright) maxOf(alpha, 0.85f) else alpha), fontSize = size(height), lineHeight = size(height * 1.25f), style = style, textAlign = align,
            maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.offset(cm * it.x, cm * it.y).width(cm * w),
        )
    }
    line(frame.title, -1.85f, 2.955f, 4.25f, 0.225f, 0.95f)
    line(frame.artist, -1.85f, 2.655f, 4.25f, 0.17f, 0.68f)
    if (frame.durationMs > 0) line(playerBarTime(frame.durationMs), 2.5f, 2.80f, 0.95f, 0.2f, 0.72f, TextAlign.End)
}

/** Back to front, in the layers' own pixels. [plain] keeps one picture for each part and drops the blending. */
internal fun SkiaCanvas.drawSignature(
    set: SignatureSet, rear: Image, supply: Float, takeUp: Float, left: Double, right: Double, leftBlur: Float, rightBlur: Float, plain: Boolean,
    progress: Float?,
) {
    val all = Rect.makeWH(SignatureGeometry.WIDTH, SignatureGeometry.HEIGHT)
    Paint().use { paint ->
        paint.isAntiAlias = true
        fun picture(image: Image, alpha: Float = 1f, to: Rect = all) {
            paint.setAlphaf(alpha)
            drawImageRect(image, Rect.makeWH(image.width.toFloat(), image.height.toFloat()), to, SamplingMode.LINEAR, paint, true)
        }
        /** A cut-out turned by [degrees] anticlockwise about its hub from the angle it was rendered at. */
        fun turned(image: Image, isLeft: Boolean, z: Float, size: Int, degrees: Double, alpha: Float = 1f) {
            val hub = SignatureGeometry.hub(isLeft, z)
            val corner = SignatureGeometry.corner(isLeft, z, size)
            save()
            rotate(-degrees.toFloat(), hub.x, hub.y)
            picture(image, alpha, Rect.makeXYWH(corner.x, corner.y, size.toFloat(), size.toFloat()))
            restore()
        }
        picture(set.shadow)
        picture(rear)
        for (isLeft in listOf(true, false)) {
            val reel = if (isLeft) set.left else set.right
            val radius = if (isLeft) supply else takeUp
            val angle = if (isLeft) left else right
            val blur = if (isLeft) leftBlur else rightBlur
            val (index, part) = SignatureGeometry.step(angle, SIGNATURE_PLATES, 120.0)
            turned(reel.rear[index], isLeft, SignatureGeometry.REAR_Z, PLATE_SIZE, part * PLATE_STEP)
            tapeRun(isLeft, radius, right)
            // The roller's front lip stands before the tape that runs round it.
            val lip = SignatureGeometry.rollerLip(isLeft)
            save()
            clipRRect(disc(lip, SignatureGeometry.LIP_RADIUS * SignatureGeometry.SCALE), ClipMode.INTERSECT, true)
            picture(rear)
            restore()
            pack(reel.pack, isLeft, radius, plain) { at, r ->
                save()
                translate(at.x, at.y)
                rotate(-angle.toFloat())
                Paint().use { it.shader = wound; it.setAlphaf(1 - blur); drawCircle(0f, 0f, r, it) }
                restore()
                // The flange stands a hair above the tape and shades it just past its own edge.
                if (!plain) shade.let { dark ->
                    paint.colorFilter = dark
                    save()
                    translate(2.4f, 4.2f)
                    turned(reel.plate[index], isLeft, SignatureGeometry.PLATE_Z, PLATE_SIZE, part * PLATE_STEP, 0.5f * (1 - blur))
                    restore()
                    paint.colorFilter = null
                }
            }
            if (plain) {
                turned(reel.plate[index], isLeft, SignatureGeometry.PLATE_Z, PLATE_SIZE, part * PLATE_STEP)
            } else {
                // The light stays where it is while the metal turns: each step was lit at its own angle, and one fades into the next.
                if (blur < 1f) {
                    turned(reel.plate[index], isLeft, SignatureGeometry.PLATE_Z, PLATE_SIZE, part * PLATE_STEP, 1 - blur)
                    turned(reel.plate[(index + 1) % SIGNATURE_PLATES], isLeft, SignatureGeometry.PLATE_Z, PLATE_SIZE, (part - 1) * PLATE_STEP, part * (1 - blur))
                }
                if (blur > 0f) turned(reel.blur, isLeft, SignatureGeometry.PLATE_Z, PLATE_SIZE, 0.0, blur)
            }
        }
        picture(set.front)
        if (progress != null) {
            // The scale printed on the shell, read by a champagne pointer: its ends are the ends of the song.
            val tip = SignatureGeometry.place(-1f + 2f * progress, -0.88f, 0.607f)
            paint.setAlphaf(1f)
            paint.color = 0xFFE9BE86.toInt()
            Path().moveTo(tip.x, tip.y).lineTo(tip.x - 7f, tip.y + 13f).lineTo(tip.x + 7f, tip.y + 13f).closePath().use { drawPath(it, paint) }
        }
        for (isLeft in listOf(true, false)) {
            val angle = (if (isLeft) left else right) + TEETH_STEP / 2
            val (index, part) = SignatureGeometry.step(angle, SIGNATURE_TEETH, 60.0)
            turned((if (isLeft) set.left else set.right).teeth[index], isLeft, SignatureGeometry.TEETH_Z, TEETH_SIZE, (part - 0.5f) * TEETH_STEP)
        }
    }
}

/** The uneven sheen of the wound tape, round the middle of a pack. */
private val wound by lazy {
    val stops = TurningMarks.tape.stops
    Shader.makeSweepGradient(0f, 0f, stops.map { it.second.toArgb() }.toIntArray(), stops.map { it.first }.toFloatArray())
}
private val CASSETTE_RUN = floatArrayOf(40f, 42f, 24f, 29f, 48f, 37f)

private const val PLATE_SIZE = 612
private const val TEETH_SIZE = 172
private const val PLATE_STEP = 120.0 / SIGNATURE_PLATES
private const val TEETH_STEP = 60.0 / SIGNATURE_TEETH

/** The wound tape: its edge through the depth of the shell, then its lit face as far out as the tape now reaches. */
private fun SkiaCanvas.pack(face: Image, left: Boolean, radius: Float, plain: Boolean, onFace: (Offset, Float) -> Unit) {
    save()
    clipRRect(disc(SignatureGeometry.hub(left, SignatureGeometry.BORE_Z), SignatureGeometry.BORE_RADIUS * SignatureGeometry.SCALE), ClipMode.DIFFERENCE, true)
    Paint().use { paint ->
        paint.isAntiAlias = true
        val steps = if (plain) 2 else 14
        for (i in 0 until steps) {
            val t = i / (steps - 1f)
            val z = -0.31f + 0.62f * t
            val lit = 0.45f + 0.55f * t
            paint.color = (0xFF shl 24) or ((44 * lit).toInt() shl 16) or ((29 * lit).toInt() shl 8) or (22 * lit).toInt()
            val at = SignatureGeometry.hub(left, z)
            drawCircle(at.x, at.y, radius * SignatureGeometry.SCALE * SignatureGeometry.zoom(z), paint)
        }
    }
    val at = SignatureGeometry.hub(left, SignatureGeometry.PACK_Z)
    val r = radius * SignatureGeometry.SCALE * SignatureGeometry.zoom(SignatureGeometry.PACK_Z)
    save()
    clipRRect(disc(at, r), ClipMode.INTERSECT, true)
    val corner = SignatureGeometry.corner(left, SignatureGeometry.PACK_Z, PLATE_SIZE)
    drawImageRect(face, Rect.makeWH(face.width.toFloat(), face.height.toFloat()), Rect.makeXYWH(corner.x, corner.y, PLATE_SIZE.toFloat(), PLATE_SIZE.toFloat()), SamplingMode.LINEAR, null, true)
    onFace(at, r)
    restore()
    restore()
}

private fun disc(at: Offset, r: Float) = RRect.makeXYWH(at.x - r, at.y - r, r * 2, r * 2, r)

/** The length of tape between a pack and its roller, seen as the thin band it is. */
private fun SkiaCanvas.tapeRun(left: Boolean, radius: Float, takeUp: Double) {
    val (roller, pack) = SignatureGeometry.tapeRun(left, radius)
    val corners = listOf(roller to -0.3f, roller to 0.3f, pack to 0.3f, pack to -0.3f).map { (p, z) -> SignatureGeometry.place(p.x, p.y, z) }
    val band: Path = Path().moveTo(corners[0].x, corners[0].y).lineTo(corners[1].x, corners[1].y).lineTo(corners[2].x, corners[2].y).lineTo(corners[3].x, corners[3].y).closePath()
    Paint().use { paint ->
        paint.isAntiAlias = true
        paint.color = 0xFF3B2A21.toInt()
        band.use { drawPath(it, paint) }
        paint.color = 0xFF6E5140.toInt()
        paint.strokeWidth = 1.6f
        drawLine(corners[1].x, corners[1].y, corners[2].x, corners[2].y, paint)
        // Lighter stretches run along with the tape, down on the left and up on the right: four rounds of the pattern to a turn.
        val run = (takeUp / 360 * 4 * CASSETTE_RUN.sum()).toFloat()
        for (inset in softSteps(9f)) PathEffect.makeDash(shorter(CASSETTE_RUN, inset), (if (left) run else -run) - inset).use { dash ->
            paint.pathEffect = dash
            paint.color = 0x46E0AE86
            paint.strokeWidth = 3f
            drawLine(corners[1].x, corners[1].y, corners[2].x, corners[2].y, paint)
        }
    }
}
