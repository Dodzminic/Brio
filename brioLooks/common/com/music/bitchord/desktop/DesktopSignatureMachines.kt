package com.music.bitchord.desktop

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/**
 * Where everything on a Signature machine sits, in centimetres from the middle of its front: x right, y up, z towards
 * the viewer. The numbers are those of the script in tools/signature that rendered it; as with the cassette, the
 * camera keeps the front undistorted and a depth is only a scale about the camera's axis.
 */
internal abstract class SignatureMachine(
    /** Its pictures: /signature/[folder]. */
    val folder: String,
    val viewWidth: Float,
    val viewHeight: Float,
    private val viewY: Float,
    private val eyeY: Float,
    private val eyeZ: Float,
    /** Packed pixels in a centimetre at the front. */
    val scale: Float,
) {
    /** A point on the machine in centimetres from the top left of the picture. */
    fun place(x: Float, y: Float, z: Float): Offset {
        val k = zoom(z)
        return Offset(x * k + viewWidth / 2, viewHeight / 2 + viewY - (eyeY + (y - eyeY) * k))
    }

    fun zoom(z: Float) = eyeZ / (eyeZ - z)

    /** The same for a part [w] by [h] around ([x], [y]). */
    fun area(x: Float, y: Float, w: Float, h: Float, z: Float) = Rect(place(x - w / 2, y + h / 2, z), place(x + w / 2, y - h / 2, z))

    /** The front of a key standing out, and pushed in. */
    abstract val keyZ: Float
    abstract val keyInZ: Float

    /** How far a key's front moves for the eye when it goes in, seen at [middle]. */
    fun recede(middle: Offset): Offset {
        val eye = place(0f, eyeY, 0f)
        val back = zoom(keyInZ) / zoom(keyZ) - 1f
        return Offset((middle.x - eye.x) * back, (middle.y - eye.y) * back)
    }

    abstract val eject: Rect?
    abstract val shuffle: Rect
    abstract val repeat: Rect
    abstract val previous: Rect
    abstract val play: Rect
    abstract val next: Rect
    abstract val mute: Rect
    abstract val standard: Rect

    /** Favorite, Lyrics, Queue, Output, More. */
    abstract val functions: List<Rect>
    open val cue: Rect? = null

    abstract val display: Rect
    /** Where the cassette, the reels or the record are drawn, and the opening around them. */
    abstract val mechanism: Rect
    abstract val bay: Rect
    abstract val dial: Rect
    /** Where the volume is written. */
    abstract val level: Rect

    /** The knob's radius; everything drawn on it follows. */
    abstract val knobRadius: Float
    /** Teeth of its grip, as kit.knob cuts them. */
    protected abstract val knobTeeth: Int

    /** Which picture of the grip stands for a knob turned [degrees] clockwise: they cover one tooth, and the light stays put. */
    fun grip(degrees: Float): Int {
        val tooth = 360.0 / knobTeeth
        return floor((-degrees).toDouble().mod(tooth) / tooth * KNOB_STEPS).toInt().coerceIn(0, KNOB_STEPS - 1)
    }

    /** What its door or dust cover is called among its pictures, which show it on its way open. */
    open val cover: String? = null

    /** The cover's glass, corner by corner from the top left, with the cover [openness] of the way open. */
    open fun glass(openness: Float): List<Offset> = emptyList()

    /** A pane [w] by [h] in a door hinged below it at ([x], [hinge], [z]), its middle [up] from the hinge and its face [out] of the door, [degrees] open. */
    protected fun pane(x: Float, hinge: Float, z: Float, w: Float, h: Float, up: Float, out: Float, degrees: Float): List<Offset> {
        val a = degrees * PI / 180
        fun at(side: Int, v: Float) = place(x + side * w / 2, hinge + (v * cos(a) - out * sin(a)).toFloat(), z + (v * sin(a) + out * cos(a)).toFloat())
        return listOf(at(-1, up + h / 2), at(1, up + h / 2), at(1, up - h / 2), at(-1, up - h / 2))
    }

    protected abstract fun meterAt(left: Boolean): Offset
    protected abstract val meterW: Float
    abstract val meterH: Float
    protected abstract val needleZ: Float
    abstract val faceZ: Float

    fun meter(left: Boolean) = meterAt(left).let { area(it.x, it.y, meterW - 0.26f, meterH - 0.26f, needleZ) }

    /** Both ends of a needle at [travel], 0 on the scale's first mark and 1 on its last, at the depth [z]. */
    fun needle(left: Boolean, travel: Float, z: Float = needleZ): Pair<Offset, Offset> {
        val angle = (132.0 - 84.0 * travel) * PI / 180
        val middle = meterAt(left)
        val pivot = middle.y - meterH * 0.60f
        val reach = meterH * 0.93f
        fun at(r: Float) = place(middle.x + r * cos(angle).toFloat(), pivot + r * sin(angle).toFloat(), z)
        return at(reach * 0.15f) to at(reach * 1.05f)
    }

    companion object {
        const val KNOB_STEPS = 4
        const val COVER_STEPS = 8
    }
}

/** The cassette deck of tools/signature/deck_layers.py. */
internal object SignatureDeck : SignatureMachine("deck", 44.6f, 23f, 0.6f, 20f, 120f, 55f) {
    private const val WELL_X = -11.9f
    private const val WELL_Y = 1.6f
    private const val WELL_W = 17.2f
    private const val WELL_H = 11.7f

    override val keyZ = 1.70f
    override val keyInZ = 1.34f
    private fun key(x: Float, w: Float) = area(x, -6.4f, w, 1.9f, keyZ)
    override val eject = key(-17.9f, 5f)
    override val shuffle = key(-11.9f, 5f)
    override val repeat = key(-5.9f, 5f)
    override val previous = key(0.2f, 4.8f)
    override val play = key(5.5f, 4.8f)
    override val next = key(10.8f, 4.8f)
    override val mute = key(15.7f, 2.9f)
    override val standard = key(18.9f, 2.9f)
    override val functions = List(5) { area(5.5f + (it - 2) * 3.175f, -4.2f, 2.7f, 1.5f, keyZ) }

    override val display = area(5.5f, -0.4f, 15.4f, 5f, 0.6f)
    override val mechanism = area(WELL_X, WELL_Y + 0.2f, SignatureGeometry.VIEW_WIDTH * 1.3f, SignatureGeometry.VIEW_HEIGHT * 1.3f, -1.2f)
    override val bay = area(WELL_X, WELL_Y, WELL_W, WELL_H, 0f)
    override val dial = place(17.3f, 2.6f, 2.83f).let { Rect(it, 2.9f) }
    override val level = area(17.3f, -1.9f, 5f, 1.4f, 1f)
    override val knobRadius = 2.55f
    override val knobTeeth = 183

    override fun meterAt(left: Boolean) = Offset(if (left) 1.65f else 9.35f, 5.1f)
    override val meterW = 6.9f
    override val meterH = 4.3f
    override val needleZ = 0.64f
    override val faceZ = 0.5f

    private const val DOOR_DEGREES = 34f
    override val cover = "door"

    override fun glass(openness: Float) =
        pane(WELL_X, WELL_Y - WELL_H / 2 + 0.1f, 0.35f, WELL_W - 0.9f, WELL_H - 1.75f, WELL_H / 2 + 0.35f, 0.28f, DOOR_DEGREES * openness.coerceIn(0f, 1f))
}

/** Machines whose controls stand on machine_kit.py's control panel, [size] times its own 22 by 27, around ([x], [y]). */
internal abstract class SignaturePanelMachine(
    folder: String, viewWidth: Float, viewHeight: Float, viewY: Float, eyeY: Float, eyeZ: Float, scale: Float,
    private val x: Float, private val y: Float, private val size: Float,
    /** Rows of keys beside the knob, two in each. */
    private val rows: Int,
) : SignatureMachine(folder, viewWidth, viewHeight, viewY, eyeY, eyeZ, scale) {
    override val keyZ = 1.70f * size
    override val keyInZ = 1.34f * size
    private fun part(px: Float, py: Float, w: Float, h: Float, z: Float) = area(x + px * size, y + py * size, w * size, h * size, z)
    private fun key(px: Float, py: Float, w: Float, h: Float) = part(px, py, w, h, keyZ)
    protected fun corner(index: Int): Rect {
        val row = index / 2
        return key(3.0f + 4.95f * (index % 2), if (rows == 2) floatArrayOf(-8.0f, -11.0f)[row] else floatArrayOf(-7.3f, -9.35f, -11.4f)[row], 4.4f, if (rows == 2) 2.3f else 1.8f)
    }

    override val functions = List(5) { key(4.1f * (it - 2), -1.7f, 3.7f, 1.7f) }
    override val previous = key(-6.85f, -4.5f, 6.4f, 2.1f)
    override val play = key(0f, -4.5f, 6.4f, 2.1f)
    override val next = key(6.85f, -4.5f, 6.4f, 2.1f)
    override val display = part(0f, 2.9f, 19.8f, 5.4f, 0.6f * size)
    override val dial = place(x - 6.4f * size, y - 9.5f * size, 2.55f * size).let { Rect(it, 2.5f * size) }
    override val level = part(-1.5f, -10.2f, 4f, 1.5f, size)
    override val knobRadius = 2.2f * size
    override val knobTeeth = 158
    override fun meterAt(left: Boolean) = Offset(x + (if (left) -5.1f else 5.1f) * size, y + 9.4f * size)
    override val meterW = 9.2f * size
    override val meterH = 5.2f * size
    override val needleZ = 0.64f * size
    override val faceZ = 0.5f * size
}

/** The reel-to-reel of tools/signature/reel_layers.py: its transport follows [DesktopReelGeometry], a unit of which is [UNIT] centimetres. */
internal object SignatureReelDeck : SignaturePanelMachine("reeldeck", 66.7f, 29.8f, -0.1f, 20f, 120f, 40f, 21.55f, 0f, 1f, rows = 2) {
    const val UNIT = 0.05776f
    private const val MIDDLE = -11.25f
    /** Half way up the tape, where it meets the rollers. */
    private const val TAPE_Z = 1.07f

    override val eject = null
    override val shuffle = corner(0)
    override val repeat = corner(1)
    override val mute = corner(2)
    override val standard = corner(3)
    override val bay = area(MIDDLE, 0f, 42.6f, 27f, 0.6f)
    /** The whole 720 by 440 of the transport's own drawing. */
    val transport = area(MIDDLE, 0f, DesktopReelGeometry.WIDTH * UNIT, DesktopReelGeometry.HEIGHT * UNIT, TAPE_Z)
    // DesktopReelToReelArtwork leaves this much room around the transport.
    override val mechanism = Rect(transport.center.x - transport.width / 2 / 0.98f, transport.center.y - transport.height / 2 / 0.90f, transport.center.x + transport.width / 2 / 0.98f, transport.center.y + transport.height / 2 / 0.90f)
    /** The transport alone, for the standard player, and its outline: past its right cheek the panel of controls begins. */
    val alone = Rect(0f, 0f, viewWidth / 2 + 10.5f, viewHeight)
    val outline = listOf(Offset.Zero, place(10.24f, 13.6f, -16f).let { Offset(it.x, 0f) }, place(10.24f, 13.6f, -16f), place(10.44f, 13.6f, 0.95f), place(10.44f, -13.6f, 0.95f), Offset(alone.right - 0.1f, viewHeight), Offset(0f, viewHeight))

    /** The middle of a reel at the depth [z]. */
    fun hub(left: Boolean, z: Float): Offset {
        val at = if (left) DesktopReelGeometry.leftHub else DesktopReelGeometry.rightHub
        return place(MIDDLE + (at.x - 360f) * UNIT, (220f - at.y) * UNIT, z)
    }

    /** A roller of [DesktopReelGeometry.guides] at the depth [z]. */
    fun guide(at: ReelPoint, z: Float): Offset = place(MIDDLE + (at.x - 360f) * UNIT, (220f - at.y) * UNIT, z)

    /** The square a drawn reel fills. */
    fun wheel(left: Boolean) = Rect(hub(left, TAPE_Z), DesktopReelGeometry.OUTER_RADIUS * UNIT * zoom(TAPE_Z))
}

/** The turntable of tools/signature/turntable_layers.py, seen from above: up is towards its back, and depth is height. */
internal object SignatureTurntable : SignaturePanelMachine("turntable", 76.4f, 39f, 0.2f, -60f, 500f, 40f, 23.2f, 0f, 1.3f, rows = 3) {
    private const val MIDDLE = -14.5f
    private const val PLATTER_X = MIDDLE - 4.6f
    private const val PLATTER_Y = 0.6f
    private const val PIVOT_X = MIDDLE + 17.2f
    private const val PIVOT_Y = 10.2f
    /** The record's surface, which the stylus touches, and the arm above it. */
    private const val RECORD_Z = 2f
    private const val ARM_Z = 3.15f
    const val RECORD_RADIUS = 15.05f
    const val LABEL_RADIUS = 5.12f

    /** The stylus against the pivot, with the arm on its rest pointing straight to the front. */
    private const val REACH = 23.48f
    /** The headshell is bent: the stylus stands this many degrees further round than the tube. */
    private const val BEND = 2.82f

    override val shuffle = corner(0)
    override val repeat = corner(1)
    override val mute = corner(2)
    override val standard = corner(3)
    override val eject = corner(4)
    override val cue = corner(5)
    /** The deck without its panel: all the standard player shows. */
    override val mechanism = Rect(0f, 0f, viewWidth / 2 + 8.75f, viewHeight)
    override val bay = area(MIDDLE, 0f, 45f, 34.6f, 0f)

    val arm = place(PIVOT_X, PIVOT_Y, ARM_Z)
    const val ARM_STEPS = 11
    private const val ARM_STEP = 5f

    /** The two pictures of the arm either side of a swing on screen, how far it is between them, and what is left to turn it by. */
    fun armStep(swing: Float): Triple<Int, Float, Float> {
        val turned = swing - 90f - BEND
        val at = (turned / ARM_STEP).coerceIn(0f, ARM_STEPS - 1f)
        val index = at.toInt().coerceAtMost(ARM_STEPS - 2)
        return Triple(index, at - index, turned - index * ARM_STEP)
    }

    /** Record and arm for the shared turntable, in a space [width] pixels wide that shows [mechanism]. */
    fun geometry(width: Float): com.music.bitchord.ui.player.TurntableGeometry {
        val cm = width / mechanism.width
        val center = place(PLATTER_X, PLATTER_Y, RECORD_Z)
        val pivot = place(PIVOT_X, PIVOT_Y, RECORD_Z)
        val k = zoom(RECORD_Z) * cm
        val across = PIVOT_X - PLATTER_X
        val along = PIVOT_Y - PLATTER_Y
        // Where the stylus hangs when the tube points straight to the front.
        val bend = BEND * PI.toFloat() / 180
        val rest = kotlin.math.hypot(across - REACH * sin(bend), along - REACH * cos(bend))
        return com.music.bitchord.ui.player.TurntableGeometry(center * cm, RECORD_RADIUS * k, pivot * cm, REACH * k, FIRST * k, LAST * k, (FIRST - rest) / (FIRST - LAST))
    }

    private const val FIRST = 14.3f
    private const val LAST = 6.2f

    override val cover = "cover"
    private const val COVER_DEGREES = 80f

    override fun glass(openness: Float): List<Offset> {
        val a = COVER_DEGREES * openness.coerceIn(0f, 1f) * PI / 180
        fun at(side: Int, deep: Float) = place(MIDDLE + side * 22.2f, (17.3 - deep * cos(a) + 5.4 * sin(a)).toFloat(), (0.25 + deep * sin(a) + 5.4 * cos(a)).toFloat())
        return listOf(at(-1, 0.3f), at(1, 0.3f), at(1, 34.3f), at(-1, 34.3f))
    }
}

/** The boombox of tools/signature/boombox_layers.py. */
internal object SignatureBoombox : SignatureMachine("boombox", 59f, 34.4f, 2f, 16f, 120f, 45f) {
    private const val WELL_Y = -2.2f
    private const val WELL_W = 15.5f
    private const val WELL_H = 10.5f
    private const val TAPE = 1.17f

    override val keyZ = 1.20f
    override val keyInZ = 0.84f
    private fun top(index: Int) = area(3.25f * (index - 2.5f), 4.75f, 2.95f, 1.6f, keyZ)
    private fun middle(index: Int) = area(6.5f * (index - 1), -8.75f, 6.2f, 1.75f, keyZ)
    private fun low(index: Int) = area(4.875f * (index - 1.5f), -11.1f, 4.575f, 1.6f, keyZ)
    override val functions = List(5, ::top)
    override val standard = top(5)
    override val previous = middle(0)
    override val play = middle(1)
    override val next = middle(2)
    override val eject = low(0)
    override val shuffle = low(1)
    override val repeat = low(2)
    override val mute = low(3)

    override val display = area(2f, 9.4f, 20.2f, 4.2f, 0.1f)
    override val mechanism = area(0f, WELL_Y + 0.2f, SignatureGeometry.VIEW_WIDTH * TAPE, SignatureGeometry.VIEW_HEIGHT * TAPE, -1.2f)
    override val bay = area(0f, WELL_Y, WELL_W, WELL_H, 0f)
    override val dial = place(20.6f, 9.2f, 2.05f).let { Rect(it, 2.45f) }
    override val level = area(14.9f, 9.3f, 4.6f, 1.5f, 0.5f)
    override val knobRadius = 2.15f
    override val knobTeeth = 154
    override fun meterAt(left: Boolean) = Offset(if (left) -21.2f else -12.9f, 9.4f)
    override val meterW = 7f
    override val meterH = 4.4f
    override val needleZ = 0.14f
    override val faceZ = 0f

    override val cover = "door"
    override fun glass(openness: Float) =
        pane(0f, WELL_Y - WELL_H / 2 + 0.1f, 0.1f, WELL_W - 0.9f, WELL_H - 1.6f, WELL_H / 2 + 0.3f, 0.3f, 34f * openness.coerceIn(0f, 1f))

    /** Pictures of a driver from rest to all the way out. */
    const val CONES = 7
}

/** The rendered machine of each device. */
internal val HardwareDevice.signature: SignatureMachine
    get() = when (this) {
        HardwareDevice.CASSETTE -> SignatureDeck
        HardwareDevice.REEL_TO_REEL -> SignatureReelDeck
        HardwareDevice.TURNTABLE -> SignatureTurntable
        HardwareDevice.BOOMBOX -> SignatureBoombox
    }
