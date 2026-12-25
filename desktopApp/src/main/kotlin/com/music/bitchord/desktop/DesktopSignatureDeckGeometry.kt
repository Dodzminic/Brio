package com.music.bitchord.desktop

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/**
 * Where everything on the Signature deck sits, in centimetres from the middle of its front: x right, y up, z towards
 * the viewer. The numbers are those of tools/signature/deck_layers.py, which rendered it; as with the cassette, its
 * camera keeps the front undistorted and a depth is only a scale about the camera's axis.
 */
internal object SignatureDeckGeometry {
    /** Packed pixels in a centimetre at the front. */
    const val SCALE = 55f
    const val VIEW_WIDTH = 44.6f
    const val VIEW_HEIGHT = 23f
    private const val VIEW_Y = 0.6f
    const val WIDTH = VIEW_WIDTH * SCALE
    private const val EYE_Y = 20f
    private const val EYE_Z = 120f

    private const val WELL_X = -11.9f
    private const val WELL_Y = 1.6f
    private const val WELL_W = 17.2f
    private const val WELL_H = 11.7f

    /** The front of a key standing out, and pushed in. */
    const val KEY_Z = 1.70f
    const val KEY_IN_Z = 1.34f

    const val METER_W = 6.9f
    const val METER_H = 4.3f
    private const val METER_Y = 5.1f
    const val NEEDLE_Z = 0.64f
    const val FACE_Z = 0.5f

    const val KNOB_X = 17.3f
    const val KNOB_Y = 2.6f
    const val KNOB_CAP_Z = 2.83f
    private const val KNOB_TEETH = 183

    const val DOOR_STEPS = 8
    const val DOOR_DEGREES = 34f
    const val KNOB_STEPS = 4

    /** A point on the deck in centimetres from the top left of the picture. */
    fun place(x: Float, y: Float, z: Float): Offset {
        val k = EYE_Z / (EYE_Z - z)
        return Offset(x * k + VIEW_WIDTH / 2, VIEW_HEIGHT / 2 + VIEW_Y - (EYE_Y + (y - EYE_Y) * k))
    }

    /** The same for a part [w] by [h] around ([x], [y]). */
    fun area(x: Float, y: Float, w: Float, h: Float, z: Float) = Rect(place(x - w / 2, y + h / 2, z), place(x + w / 2, y - h / 2, z))

    /** The cut-outs of pack_layers.py, whole packed pixels in the whole picture. */
    class Cut(left: Float, bottom: Float, right: Float, top: Float) {
        // Many edges fall on half a pixel, where Float here and double in Python would round apart: both lean up a little.
        private fun pixel(centimetres: Float) = floor(centimetres * SCALE + 0.501f).toInt()
        val x = pixel(left + VIEW_WIDTH / 2)
        val y = pixel(VIEW_HEIGHT / 2 + VIEW_Y - top)
        val w = pixel(right + VIEW_WIDTH / 2) - x
        val h = pixel(VIEW_HEIGHT / 2 + VIEW_Y - bottom) - y

        /** In centimetres from the top left of the picture. */
        val area get() = Rect(x / SCALE, y / SCALE, (x + w) / SCALE, (y + h) / SCALE)
    }

    val whole = Cut(-VIEW_WIDTH / 2, VIEW_Y - VIEW_HEIGHT / 2, VIEW_WIDTH / 2, VIEW_Y + VIEW_HEIGHT / 2)
    val keys = Cut(-21f, -8f, 21f, -3f)
    val knob = Cut(KNOB_X - 3.4f, KNOB_Y - 3.6f, KNOB_X + 3.4f, KNOB_Y + 3.2f)
    val door = Cut(WELL_X - 10.2f, WELL_Y - 6.6f, WELL_X + 9.3f, WELL_Y + 6.8f)

    private fun key(x: Float, w: Float) = area(x, -6.4f, w, 1.9f, KEY_Z)

    val eject = key(-17.9f, 5f)
    val shuffle = key(-11.9f, 5f)
    val repeat = key(-5.9f, 5f)
    val previous = key(0.2f, 4.8f)
    val play = key(5.5f, 4.8f)
    val next = key(10.8f, 4.8f)
    val mute = key(15.7f, 2.9f)
    val standard = key(18.9f, 2.9f)

    /** Favorite, Lyrics, Queue, Output, More. */
    val functions = List(5) { area(5.5f + (it - 2) * 3.175f, -4.2f, 2.7f, 1.5f, KEY_Z) }

    val display = area(5.5f, -0.4f, 15.4f, 5f, 0.6f)
    val cassette = area(WELL_X, WELL_Y + 0.2f, SignatureGeometry.VIEW_WIDTH * 1.3f, SignatureGeometry.VIEW_HEIGHT * 1.3f, -1.2f)
    val well = area(WELL_X, WELL_Y, WELL_W, WELL_H, 0f)
    val dial = place(KNOB_X, KNOB_Y, KNOB_CAP_Z).let { Rect(it, 2.9f) }
    val level = area(KNOB_X, -1.9f, 5f, 1.4f, 1f)

    fun meter(left: Boolean) = area(meterX(left), METER_Y, METER_W - 0.26f, METER_H - 0.26f, NEEDLE_Z)

    private fun meterX(left: Boolean) = if (left) 1.65f else 9.35f

    /** Both ends of a needle at [travel], 0 on the scale's first mark and 1 on its last, at the depth [z]. */
    fun needle(left: Boolean, travel: Float, z: Float = NEEDLE_Z): Pair<Offset, Offset> {
        val angle = (132.0 - 84.0 * travel) * PI / 180
        val pivot = METER_Y - METER_H * 0.60f
        val reach = METER_H * 0.93f
        fun at(r: Float) = place(meterX(left) + r * cos(angle).toFloat(), pivot + r * sin(angle).toFloat(), z)
        return at(reach * 0.15f) to at(reach * 1.05f)
    }

    /** Which picture of the grip stands for a knob turned [degrees] clockwise: they cover one tooth, and the light stays put. */
    fun grip(degrees: Float): Int {
        val tooth = 360.0 / KNOB_TEETH
        return floor((-degrees).toDouble().mod(tooth) / tooth * KNOB_STEPS).toInt().coerceIn(0, KNOB_STEPS - 1)
    }

    /** The door's glass, corner by corner from the top left, with the door [openness] of the way down. */
    fun glass(openness: Float): List<Offset> {
        val a = DOOR_DEGREES * openness.coerceIn(0f, 1f) * PI / 180
        fun at(side: Int, up: Float): Offset {
            val y = up * cos(a) - 0.28 * sin(a)
            val z = up * sin(a) + 0.28 * cos(a)
            return place(WELL_X + side * (WELL_W - 0.9f) / 2, WELL_Y - WELL_H / 2 + 0.1f + y.toFloat(), 0.35f + z.toFloat())
        }
        val middle = WELL_H / 2 + 0.35f
        val half = (WELL_H - 1.75f) / 2
        return listOf(at(-1, middle + half), at(1, middle + half), at(1, middle - half), at(-1, middle - half))
    }
}
