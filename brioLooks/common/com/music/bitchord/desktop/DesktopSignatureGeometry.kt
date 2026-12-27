package com.music.bitchord.desktop

import androidx.compose.ui.geometry.Offset
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Where everything in the Signature cassette sits, in centimetres from the middle of the shell: x right, y up,
 * z towards the viewer. The numbers are those of tools/signature/cassette_layers.py, which rendered the layers.
 * Its camera keeps planes parallel to the shell undistorted, so a depth is only a scale about the camera's axis.
 */
internal object SignatureGeometry {
    const val SCALE = 144f
    const val VIEW_WIDTH = 10.8f
    const val VIEW_HEIGHT = 7.2f
    const val WIDTH = VIEW_WIDTH * SCALE
    const val HEIGHT = VIEW_HEIGHT * SCALE
    private const val EYE_X = -4f
    private const val EYE_Y = 6.5f
    private const val EYE_Z = 36f

    const val HUB_X = 2.125f
    const val HUB_Y = 0.35f
    const val HUB_RADIUS = 1.06f
    const val FULL_RADIUS = 1.97f
    const val FLANGE_RADIUS = 2.06f
    const val PLATE_Z = 0.365f
    const val REAR_Z = -0.33f
    const val TEETH_Z = 0f
    const val PACK_Z = 0.31f
    const val CARD_Z = -0.44f
    const val LABEL_Z = 0.645f
    /** The open middle of a hub, at the rim nearest the viewer. */
    const val BORE_Z = 0.46f
    const val BORE_RADIUS = 0.57f
    const val LIP_RADIUS = 0.29f
    private const val ROLLER_X = 3.95f
    private const val ROLLER_Y = -2.42f
    private const val ROLLER_RADIUS = 0.25f

    fun zoom(z: Float) = EYE_Z / (EYE_Z - z)

    /** A point on the cassette, in the layers' own pixels. */
    fun place(x: Float, y: Float, z: Float): Offset {
        val k = zoom(z)
        return Offset((EYE_X + (x - EYE_X) * k + VIEW_WIDTH / 2) * SCALE, (VIEW_HEIGHT / 2 - EYE_Y - (y - EYE_Y) * k) * SCALE)
    }

    fun hub(left: Boolean, z: Float) = place(if (left) -HUB_X else HUB_X, HUB_Y, z)

    fun rollerLip(left: Boolean) = place(if (left) -ROLLER_X else ROLLER_X, ROLLER_Y, 0.42f)

    /** The corner pack_layers.py cut a square of [size] pixels from, around the hub at depth [z]. */
    fun corner(left: Boolean, z: Float, size: Int) = hub(left, z).let {
        Offset((it.x - size / 2f).roundToInt().toFloat(), (it.y - size / 2f).roundToInt().toFloat())
    }

    /** The wound radius on this model of a [pack] measured by the tape simulation: the same share of the tape's area. */
    fun packRadius(pack: Double): Float {
        val share = ((pack * pack - 100.0) / (23.0 * 23.0 - 100.0)).coerceIn(0.0, 1.0).toFloat()
        return sqrt(HUB_RADIUS * HUB_RADIUS + share * (FULL_RADIUS * FULL_RADIUS - HUB_RADIUS * HUB_RADIUS))
    }

    /** Where the tape leaves the roller and where it meets a pack of [radius], along their common tangent. */
    fun tapeRun(left: Boolean, radius: Float): Pair<Offset, Offset> {
        val pack = Triple(if (left) -HUB_X else HUB_X, HUB_Y, radius)
        val roller = Triple(if (left) -ROLLER_X else ROLLER_X, ROLLER_Y, ROLLER_RADIUS)
        // The tape runs anticlockwise: off the left pack, round both rollers, onto the right one.
        val (from, to) = if (left) pack to roller else roller to pack
        val length = hypot(to.first - from.first, to.second - from.second)
        val dx = (to.first - from.first) / length
        val dy = (to.second - from.second) / length
        val s = (from.third - to.third) / length
        val c = sqrt(1 - s * s)
        val nx = dy * c + dx * s
        val ny = -dx * c + dy * s
        fun touch(p: Triple<Float, Float, Float>) = Offset(p.first + nx * p.third, p.second + ny * p.third)
        return touch(roller) to touch(pack)
    }

    /** Which of [count] rendered steps over [period] degrees comes before [angle], and how far past it the reel is, 0..1. */
    fun step(angle: Double, count: Int, period: Double): Pair<Int, Float> {
        val at = angle.mod(period) / period * count
        val index = floor(at).toInt().coerceIn(0, count - 1)
        return index to (at - index).toFloat()
    }

    /** The reel under a point in the layers' pixels: true for the left one, false for the right, null for neither. */
    fun reelAt(point: Offset): Boolean? = listOf(true, false).firstOrNull {
        (point - hub(it, PLATE_Z)).getDistance() <= FLANGE_RADIUS * SCALE * zoom(PLATE_Z)
    }
}

/** Seconds of music in one turn of a reel by hand: quick enough to cross a song, fine enough to find a bar. */
internal const val SIGNATURE_TURN_SECONDS = 12.0

/** How far turning a reel by [degrees] anticlockwise moves the playhead: both reels wind forwards that way. */
internal fun signatureScrub(from: Float, degrees: Double, durationMs: Long): Float =
    if (durationMs <= 0L) from else (from + degrees / 360.0 * SIGNATURE_TURN_SECONDS * 1000.0 / durationMs).toFloat().coerceIn(0f, 1f)
