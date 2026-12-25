package com.music.bitchord.desktop

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import kotlin.math.atan2
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.jetbrains.skia.Image

class DesktopSignatureDeckTest {
    private val g = SignatureDeck
    private val machines = HardwareDevice.entries.map { it.signature }
    private fun Rect.holds(b: Rect) = left <= b.left && top <= b.top && right >= b.right && bottom >= b.bottom
    private val SignatureMachine.keys get() = functions + listOfNotNull(eject, shuffle, repeat, previous, play, next, mute, standard, cue)

    /** Where a part of [machine] is drawn, in centimetres. */
    private fun shown(machine: SignatureMachine, part: String) = signatureIndex(machine.folder).getValue(part).let { Rect(it.left / machine.scale, it.top / machine.scale, it.right / machine.scale, it.bottom / machine.scale) }

    @Test
    fun `controls keep clear of each other and inside the picture`() {
        for (m in machines) {
            val parts = m.keys + listOf(m.display, m.bay, m.dial, m.meter(true), m.meter(false))
            for ((i, a) in parts.withIndex()) {
                assertTrue(a.left > 0 && a.top > 0 && a.right < m.viewWidth && a.bottom < m.viewHeight, "${m.folder} $a")
                for (b in parts.drop(i + 1)) assertTrue(!a.overlaps(b), "${m.folder} $a over $b")
            }
            // The pushed-in picture and the cover's hold every place they are drawn at.
            val pressed = shown(m, "pressed")
            for (key in m.keys) assertTrue(pressed.holds(key), "${m.folder} $key in $pressed")
            assertTrue(shown(m, "knob_0").holds(Rect(m.dial.center, m.knobRadius)), "${m.folder} knob")
            for (i in listOf(0, 3, 7)) for (p in m.glass(i / 7f)) assertTrue(shown(m, "${m.cover}_$i").inflate(0.1f).contains(p), "${m.folder} $i $p in ${shown(m, "${m.cover}_$i")}")
        }
    }

    @Test
    fun `needles stand on the printed mark of the level that was measured`() {
        for (m in machines) {
            fun bearing(travel: Float) = m.needle(true, travel).let { (foot, tip) -> Math.toDegrees(atan2(foot.y - tip.y, tip.x - foot.x).toDouble()) }
            assertEquals(132.0, bearing(VuBallistics.travel(-20.0)), 0.1)
            assertEquals(48.0, bearing(VuBallistics.travel(3.0)), 0.1)
            // The scripts print 0 VU at this angle: the scale is linear in volts.
            val zero = 132 - 84 * (1 - 0.1) / (Math.pow(10.0, 3 / 20.0) - 0.1)
            assertEquals(zero, bearing(VuBallistics.travel(0.0)), 0.1)
            // Both meters are the same meter.
            val apart = m.needle(false, 0.4f).first - m.needle(true, 0.4f).first
            assertEquals(apart.x, (m.needle(false, 0.9f).second - m.needle(true, 0.9f).second).x, 1e-3f)
            assertEquals(0f, apart.y, 1e-3f)
        }
    }

    @Test
    fun `the stylus reaches every groove and the arm its rest`() {
        val t = SignatureTurntable
        val at = t.geometry(1000f)
        val record = com.music.bitchord.ui.player.turntablePlaces(at)
        for (i in 0..10) assertEquals(at.outer + (at.inner - at.outer) * i / 10f, (record.tip(i / 10f) - at.center).getDistance(), 0.5f)
        // On its rest the tube points straight to the front, which is the first picture as it was rendered.
        val (index, part, turn) = t.armStep(record.swing(at.rest))
        assertEquals(0, index)
        assertEquals(0f, part, 0.02f)
        assertEquals(0f, turn, 0.1f)
        // The last groove is still within the pictures.
        assertTrue(t.armStep(record.swing(1f)).let { it.first < t.ARM_STEPS - 1 && it.third < 5.01f })
    }

    @Test
    fun `the knob's grip repeats with every tooth`() {
        val tooth = 360f / 183
        assertEquals(0, g.grip(0f))
        assertEquals((0..3).toSet(), (0..40).map { g.grip(it * tooth / 40) }.toSet())
        for (i in -100..100) assertEquals(g.grip(i * 1.37f + 0.01f), g.grip(i * 1.37f + 0.01f + tooth * 9), "$i")
    }

    @Test
    fun `the door falls towards the viewer about its lower edge`() {
        val shut = g.glass(0f)
        val open = g.glass(1f)
        assertTrue(open[0].y > shut[0].y + 1f)
        assertTrue((open[3] - shut[3]).getDistance() < 1.2f)
        assertTrue(open[1].x - open[0].x > shut[1].x - shut[0].x)
    }

    @Test
    fun `every finish and the deck ship with all their pictures`() {
        fun size(path: String) = assertNotNull(javaClass.getResourceAsStream("/signature/$path.webp"), path).use { Image.makeFromEncoded(it.readBytes()).use { p -> p.width to p.height } }
        val reel = listOf("l", "r").flatMap { s -> listOf("pack_$s", "blur_$s") + List(8) { "plate_$s$it" } + List(8) { "rear_$s$it" } + List(16) { "teeth_$s$it" } }
        for (name in listOf("base", "mask", "front") + reel) {
            val first = size("platinum/$name")
            for (finish in SignatureFinish.entries) assertEquals(first, size("${finish.folder}/$name"), "$finish $name")
        }
        for (folder in machines.map { it.folder } + listOf("reels", "record")) for ((name, box) in signatureIndex(folder)) {
            // Parts seen through others are packed at half their size.
            val (w, h) = size("$folder/$name")
            val part = if (name.startsWith("rear_") || name.startsWith("cover_")) 2 else 1
            assertTrue(kotlin.math.abs(box.width / part - w) <= 1 && kotlin.math.abs(box.height / part - h) <= 1, "$folder/$name $box $w $h")
        }
        for (m in machines) {
            val names = signatureIndex(m.folder).keys
            for (part in listOf("body", "pressed")) for (finish in MachineFinish.entries) assertTrue((if (finish == MachineFinish.GRAPHITE) part else part + "_" + finish.name.lowercase()) in names, "${m.folder} $part $finish")
            repeat(SignatureMachine.KNOB_STEPS) { assertTrue("knob_$it" in names) }
            m.cover?.let { cover -> repeat(SignatureMachine.COVER_STEPS) { assertTrue("${cover}_$it" in names) } }
        }
        repeat(SignatureTurntable.ARM_STEPS) { assertTrue("arm_$it" in signatureIndex("turntable")) }
    }

    private class Pictures(override val level: Float) : SignaturePictures

    @Test
    fun `the player behind the dialog keeps its finish while another is tried`() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val store = SignatureStore<SignatureFinish, Pictures> { finish, level -> if (finish == SignatureFinish.BLACK) gate.await(); Pictures(level) }
        val player = Any()
        val preview = Any()
        suspend fun until(met: (Map<SignatureFinish, Pictures>) -> Boolean) = withTimeout(12_000) { store.sets.first(met) }
        store.acquire(player, SignatureFinish.PLATINUM, 0.75f)
        until { it[SignatureFinish.PLATINUM]?.level == 0.75f }
        store.acquire(preview, SignatureFinish.GRAPHITE, 0.25f)
        assertEquals(0.75f, until { SignatureFinish.GRAPHITE in it }[SignatureFinish.PLATINUM]?.level)
        // The finish left behind goes after a while; the player's own stays.
        store.acquire(preview, SignatureFinish.CHAMPAGNE, 0.25f)
        assertEquals(setOf(SignatureFinish.PLATINUM, SignatureFinish.CHAMPAGNE), until { SignatureFinish.GRAPHITE !in it && it.size == 2 }.keys)
        // One that was left before it arrived never takes its place.
        store.acquire(preview, SignatureFinish.BLACK, 0.25f)
        store.release(preview)
        gate.complete(Unit)
        assertNull(until { SignatureFinish.CHAMPAGNE !in it }[SignatureFinish.BLACK])
        assertTrue(!store.failed.value)
        store.release(player)
    }

    @Test
    fun `cassettes leave and enter the deck at the top`() {
        for (i in 0..100) {
            assertTrue(DesktopCassetteExchange.outgoing(i / 100f, 1).y <= 0f)
            assertTrue(DesktopCassetteExchange.incoming(i / 100f, -1).y <= 0f)
        }
        assertEquals(Offset(g.viewWidth / 2, g.viewHeight / 2 + 0.6f), g.place(0f, 0f, 0f))
    }
}
