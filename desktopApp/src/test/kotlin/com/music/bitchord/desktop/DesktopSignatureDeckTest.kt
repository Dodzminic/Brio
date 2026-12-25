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
    private val g = SignatureDeckGeometry

    @Test
    fun `controls keep clear of each other and inside the picture`() {
        val parts = listOf(g.eject, g.shuffle, g.repeat, g.previous, g.play, g.next, g.mute, g.standard, g.display, g.well, g.dial, g.meter(true), g.meter(false)) + g.functions
        for ((i, a) in parts.withIndex()) {
            assertTrue(a.left > 0 && a.top > 0 && a.right < g.VIEW_WIDTH && a.bottom < g.VIEW_HEIGHT, "$a")
            for (b in parts.drop(i + 1)) assertTrue(!a.overlaps(b), "$a over $b")
        }
        // The pushed-in picture and the door's hold every place they are drawn at.
        fun Rect.holds(b: Rect) = left <= b.left && top <= b.top && right >= b.right && bottom >= b.bottom
        for (key in g.functions + listOf(g.eject, g.shuffle, g.repeat, g.previous, g.play, g.next, g.mute, g.standard)) assertTrue(g.keys.area.holds(key.inflate(0.1f)), "$key")
        for (open in listOf(0f, 0.5f, 1f)) for (p in g.glass(open)) assertTrue(g.door.area.contains(p), "$open $p")
    }

    @Test
    fun `needles stand on the printed mark of the level that was measured`() {
        fun bearing(travel: Float) = g.needle(true, travel).let { (foot, tip) -> Math.toDegrees(atan2(foot.y - tip.y, tip.x - foot.x).toDouble()) }
        assertEquals(132.0, bearing(VuBallistics.travel(-20.0)), 0.1)
        assertEquals(48.0, bearing(VuBallistics.travel(3.0)), 0.1)
        // deck_layers.py prints 0 VU at this angle: the scale is linear in volts.
        val zero = 132 - 84 * (1 - 0.1) / (Math.pow(10.0, 3 / 20.0) - 0.1)
        assertEquals(zero, bearing(VuBallistics.travel(0.0)), 0.1)
        // Both meters are the same meter.
        val apart = g.needle(false, 0.4f).first - g.needle(true, 0.4f).first
        assertEquals(apart.x, (g.needle(false, 0.9f).second - g.needle(true, 0.9f).second).x, 1e-3f)
        assertEquals(0f, apart.y, 1e-3f)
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
        assertEquals(g.whole.w to g.whole.h, size("deck/body"))
        assertEquals(g.keys.w to g.keys.h, size("deck/pressed"))
        repeat(g.DOOR_STEPS) { assertEquals(g.door.w to g.door.h, size("deck/door_$it")) }
        repeat(g.KNOB_STEPS) { assertEquals(g.knob.w to g.knob.h, size("deck/knob_$it")) }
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
        assertEquals(Offset(g.VIEW_WIDTH / 2, g.VIEW_HEIGHT / 2 + 0.6f), g.place(0f, 0f, 0f))
    }
}
