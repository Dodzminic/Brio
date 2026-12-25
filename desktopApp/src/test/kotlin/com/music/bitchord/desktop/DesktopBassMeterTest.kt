package com.music.bitchord.desktop

import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DesktopBassMeterTest {
    @BeforeTest fun listen() = DesktopBassMeter.acquire()
    @AfterTest fun rest() = DesktopBassMeter.release()

    /** Plays half a second of a tone at [hz] in blocks, [left] and [right] loud, and reads what the cones would. */
    private fun play(hz: Double, left: Float, right: Float, rate: Int = 48_000, channels: Int = 2): Pair<Float, Float> {
        val block = FloatArray(rate / 50 * channels)
        repeat(25) { b ->
            for (f in 0 until rate / 50) {
                val s = sin(2 * PI * hz * (b * (rate / 50) + f) / rate).toFloat()
                block[f * channels] = s * left
                if (channels > 1) block[f * channels + 1] = s * right
            }
            val before = block.copyOf()
            DesktopBassMeter.feed(block, block.size, channels, rate)
            assertContentEquals(before, block, "the music is only read")
        }
        val now = System.nanoTime()
        return DesktopBassMeter.left(now) to DesktopBassMeter.right(now)
    }

    @Test
    fun `only bass is measured, at every rate`() {
        for (rate in listOf(44_100, 48_000, 96_000, 192_000)) {
            // Between two peaks the reading sinks a little, the more the slower the wave: by a fifth at 40 Hz.
            for (hz in listOf(40.0, 60.0, 90.0)) assertTrue(play(hz, 0.5f, 0.5f, rate).first in 0.39f..0.52f, "$hz at $rate")
            for (hz in listOf(3.0, 1_000.0, 8_000.0)) assertTrue(play(hz, 0.5f, 0.5f, rate).first < 0.03f, "$hz at $rate")
        }
    }

    @Test
    fun `each side moves its own cone`() {
        play(60.0, 0f, 0f)
        Thread.sleep(300)
        val (l, r) = play(60.0, 0.6f, 0f)
        assertTrue(l > 0.5f && r < 0.001f, "$l $r")
        val mono = play(60.0, 0.4f, 0f, channels = 1)
        assertEquals(mono.first, mono.second)
    }

    @Test
    fun `silence and a stopped song let the cones go`() {
        assertTrue(play(60.0, 0.8f, 0.8f).first > 0.7f)
        assertTrue(play(60.0, 0f, 0f).first < 0.003f)
        play(60.0, 0.8f, 0.8f)
        assertEquals(0f, DesktopBassMeter.left(System.nanoTime() + 300_000_000))
        // A bad sample does not stay in the filters.
        DesktopBassMeter.feed(floatArrayOf(Float.NaN, Float.NaN), 2, 2, 48_000)
        play(60.0, 0f, 0f)
        assertEquals(0.5f, play(60.0, 0.5f, 0.5f).first, 0.06f)
    }

    @Test
    fun `a cone goes out quickly, comes back softly and rests`() {
        val beat = ConeMotion.target(0.5f, 100)
        assertEquals(1f, beat)
        assertEquals(0f, ConeMotion.target(0.5f, 0))
        assertEquals(0f, ConeMotion.target(0f, 100))
        assertEquals(0f, ConeMotion.target(0.016f, 100)) // A loud 1 kHz tone, as the filters leave it.
        val out = ConeMotion.follow(0f, beat, 0.03)
        val back = 1 - ConeMotion.follow(1f, 0f, 0.03)
        assertTrue(out > 0.75f && back < 0.4f, "$out $back")
        var at = 1f
        repeat(60) { at = ConeMotion.follow(at, 0f, 1.0 / 60) }
        assertEquals(0f, at)
    }
}
