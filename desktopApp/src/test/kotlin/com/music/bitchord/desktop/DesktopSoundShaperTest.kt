package com.music.bitchord.desktop

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DesktopSoundShaperTest {
    private val rate = 48_000

    private fun tone(hz: Double, frames: Int, level: Double = 0.1, right: Double = 1.0) = FloatArray(frames * 2) {
        (level * sin(2 * PI * hz * (it / 2) / rate) * if (it % 2 == 1) right else 1.0).toFloat()
    }

    /** RMS of one side over the last half, in dB against [before]. */
    private fun changeDb(before: FloatArray, after: FloatArray, side: Int = 0): Double {
        fun power(x: FloatArray) = (x.size / 4 until x.size / 2).sumOf { x[it * 2 + side].toDouble().let { v -> v * v } }
        return 10 * log10(power(after) / power(before))
    }

    private fun inBlocks(samples: FloatArray, sizes: Random = Random(1), use: (FloatArray, Int) -> Unit): FloatArray {
        val out = FloatArray(samples.size)
        var at = 0
        while (at < samples.size) {
            val n = minOf(samples.size - at, sizes.nextInt(1, 3_000) * 2)
            val block = samples.copyOfRange(at, at + n)
            use(block, n)
            block.copyInto(out, at)
            at += n
        }
        return out
    }

    @Test
    fun `the graph says what the filters really do`() {
        val filters = listOf(
            ParametricFilter(1, ParametricKind.LOW_SHELF, 105.0, 5.5, 0.7),
            ParametricFilter(2, ParametricKind.PEAK, 1_800.0, -6.0, 2.4),
            ParametricFilter(3, ParametricKind.HIGH_SHELF, 9_000.0, -4.0, 0.7),
            ParametricFilter(4, ParametricKind.HIGH_PASS, 25.0, 0.0, 0.707),
            ParametricFilter(5, ParametricKind.LOW_PASS, 17_000.0, 0.0, 0.707),
            ParametricFilter(6, ParametricKind.PEAK, 4_000.0, 12.0, 1.0, enabled = false),
        )
        val tuning = ParametricTuning(filters)
        for (hz in listOf(30.0, 105.0, 400.0, 1_800.0, 2_500.0, 9_000.0, 15_000.0)) {
            val eq = DesktopParametricEq().apply { aim(filters); configure(2, rate) }
            val dry = tone(hz, rate)
            val wet = inBlocks(dry) { block, n -> eq.process(block, n) }
            val drawn = tuning.responseDb(hz, rate)
            assertTrue(abs(changeDb(dry, wet) - drawn) < 0.05, "$hz Hz: heard ${changeDb(dry, wet)}, drawn $drawn")
        }
    }

    @Test
    fun `the preamp takes back exactly the loudest boost, a narrow one too`() {
        val tuning = ParametricTuning(listOf(ParametricFilter(1, ParametricKind.PEAK, 3_333.0, 9.0, 18.0)), preampDb = 0.0)
        assertTrue(abs(tuning.effectivePreampDb() + 9.0) < 0.01, "${tuning.effectivePreampDb()}")
        assertEquals(-12.0, tuning.copy(preampDb = -12.0).effectivePreampDb())
        assertEquals(3.0, tuning.copy(preampDb = 3.0, preventClipping = false).effectivePreampDb())
        assertEquals(0.0, ParametricTuning(preampDb = 6.0).effectivePreampDb(), "with nothing boosted it still may not lift the music")
    }

    @Test
    fun `no change to the tuning is heard as a click`() {
        val eq = DesktopParametricEq().apply { configure(2, rate) }
        val a = ParametricFilter(1, ParametricKind.PEAK, 300.0, 9.0, 1.0)
        val steps = listOf(
            emptyList(), listOf(a), listOf(a.copy(gainDb = -9.0, hz = 900.0)), listOf(a.copy(kind = ParametricKind.LOW_SHELF)),
            listOf(a.copy(kind = ParametricKind.HIGH_PASS, hz = 200.0)), listOf(a.copy(enabled = false)), emptyList(),
        )
        val dry = tone(220.0, rate * 2, 0.2)
        val each = dry.size / steps.size / 2 * 2
        val out = dry.copyOf()
        steps.forEachIndexed { at, filters ->
            eq.aim(filters)
            val block = out.copyOfRange(at * each, (at + 1) * each)
            eq.process(block, block.size)
            block.copyInto(out, at * each)
        }
        // A click is a jump between neighbours far beyond what a 220 Hz tone at three times the level makes.
        val worst = (1 until each * steps.size / 2).maxOf { abs(out[it * 2] - out[it * 2 - 2]) }
        assertTrue(worst < 0.2 * 2.9 * 2 * PI * 220 / rate * 1.5, "a jump of $worst")
        assertContentEquals(dry.copyOfRange(each * steps.size - 200, each * steps.size), out.copyOfRange(each * steps.size - 200, each * steps.size), "off must be untouched")
    }

    @Test
    fun `AutoEq text is read, credited, and written back the same`() {
        val text = """
            Preamp: -6.2 dB
            Filter 1: ON LSC Fc 105 Hz Gain 5.5 dB Q 0.70
            Filter 2: ON PK Fc 2354 Hz Gain -3.1 dB Q 1.94
            Filter 3: OFF HSC Fc 10000 Hz Gain -1,5 dB Q 0.70
            Filter 4: ON PK Fc 500 Hz Gain 2.0 dB BW Oct 1.0
            Filter 5: ON XX Fc 1 Hz
        """.trimIndent()
        val read = ParametricText.read(text, "Some Headphone ParametricEQ.txt")
        assertEquals(-6.2, read.tuning.preampDb)
        assertEquals("Some Headphone ParametricEQ.txt", read.tuning.source)
        assertEquals(listOf("Filter 5: ON XX Fc 1 Hz"), read.skipped)
        assertEquals(listOf(ParametricKind.LOW_SHELF, ParametricKind.PEAK, ParametricKind.HIGH_SHELF, ParametricKind.PEAK), read.tuning.filters.map { it.kind })
        assertEquals(-1.5, read.tuning.filters[2].gainDb)
        assertEquals(false, read.tuning.filters[2].enabled)
        assertTrue(abs(read.tuning.filters[3].q - 1.414) < 0.001)

        val again = ParametricText.read(ParametricText.write(read.tuning), "x").tuning
        assertEquals(read.tuning.filters.map { it.hz to it.gainDb }, again.filters.map { it.hz to it.gainDb })
        assertEquals(read.tuning, ParametricText.decode(ParametricText.encode(read.tuning)))
    }

    @Test
    fun `an impulse response is applied exactly and without delay`() {
        val random = Random(7)
        val left = FloatArray(5_000) { (random.nextFloat() - 0.5f) * 0.01f }
        val right = FloatArray(3_100) { (random.nextFloat() - 0.5f) * 0.01f }
        val response = ImpulseResponse("test", rate, listOf(left, right))
        val prepared = response.prepareNow(rate)
        assertEquals(left.copyOf(512).toList(), prepared.head[0].toList(), "one this quiet is not turned down")
        val music = FloatArray(40_000) { random.nextFloat() - 0.5f }
        val convolver = DesktopConvolver().apply { configure(2, rate) }
        val heard = inBlocks(music) { block, n -> convolver.process(block, n, response) }
        // Once the 30 ms fade into use is over, against the textbook sum.
        for (frame in (6_000 until music.size / 2).step(97)) for ((side, taps) in listOf(left, right).withIndex()) {
            var sum = 0.0
            for (t in taps.indices) if (frame - t >= 0) sum += taps[t].toDouble() * music[(frame - t) * 2 + side]
            assertTrue(abs(sum - heard[frame * 2 + side]) < 2e-5, "frame $frame side $side: $sum, heard ${heard[frame * 2 + side]}")
        }
    }

    @Test
    fun `an impulse response never makes music louder, and keeps its pitch at another rate`() {
        // A plain copy of the music at three times the level.
        val loud = ImpulseResponse("loud", rate, listOf(floatArrayOf(3f, 0f, 0f, 0f)))
        assertEquals(1f, loud.prepareNow(rate).head[0][0])
        // A 1 kHz ringing response must still peak at 1 kHz when the music runs at twice the rate.
        val ring = FloatArray(4_800) { (sin(2 * PI * 1_000 * it / rate) * Math.exp(-it / 800.0) * 0.004).toFloat() }
        val doubled = ImpulseResponse.resample(ring, rate, rate * 2)
        fun gain(taps: FloatArray, at: Int, hz: Double): Double {
            var re = 0.0
            var im = 0.0
            taps.forEachIndexed { i, v -> re += v * kotlin.math.cos(2 * PI * hz * i / at); im += v * sin(2 * PI * hz * i / at) }
            return sqrt(re * re + im * im)
        }
        for (hz in listOf(500.0, 1_000.0, 3_000.0)) {
            val db = 20 * log10(gain(doubled, rate * 2, hz) / gain(ring, rate, hz))
            assertTrue(abs(db) < 0.05, "$hz Hz moved by $db dB")
        }
    }

    @Test
    fun `crossfeed moves bass across, leaves the middle at its level, and turns off to nothing`() {
        for (level in DesktopCrossfeed.Level.entries.drop(1)) {
            fun run(input: FloatArray): FloatArray {
                val feed = DesktopCrossfeed().apply { configure(2, rate) }
                return inBlocks(input) { block, n -> feed.process(block, n, level) }
            }
            // Something only on the left reaches the right, more so in the bass.
            val bass = run(tone(80.0, rate, right = 0.0))
            val treble = run(tone(8_000.0, rate, right = 0.0))
            fun leak(x: FloatArray) = changeDb(FloatArray(x.size) { x[it / 2 * 2] }, x, side = 1)
            assertTrue(leak(bass) in -14.0..-3.0 && leak(treble) < leak(bass) - 8, "$level: ${leak(bass)} and ${leak(treble)}")
            // Something in the middle keeps its level.
            val middle = tone(60.0, rate)
            assertTrue(abs(changeDb(middle, run(middle))) < 0.3, "$level: ${changeDb(middle, run(middle))}")
        }
        val feed = DesktopCrossfeed().apply { configure(2, rate) }
        val music = tone(440.0, rate)
        feed.process(music.copyOf(), music.size, DesktopCrossfeed.Level.STRONG)
        feed.process(music.copyOf(), music.size, DesktopCrossfeed.Level.OFF)
        val after = music.copyOf()
        feed.process(after, after.size, DesktopCrossfeed.Level.OFF)
        assertContentEquals(music, after)
    }

    @Test
    fun `with everything off not one sample changes`() {
        val shaper = DesktopSoundShaper().apply { configure(2, rate) }
        val music = FloatArray(20_000) { Random(it).nextFloat() * 2.4f - 1.2f }
        assertContentEquals(music, inBlocks(music) { block, n -> shaper.process(block, n, SoundShape.NONE) })
    }

    @Test
    fun `the heaviest shape still leaves the audio thread far ahead`() {
        val rate = 192_000
        val response = ImpulseResponse("long", rate, List(2) { FloatArray(rate * 3) { i -> if (i % 7 == 0) 1e-5f else 1e-6f } })
        response.prepareNow(rate)
        val shape = SoundShape(
            true, filters = List(20) { ParametricFilter(it, ParametricKind.PEAK, 50.0 * (it + 1), 3.0, 1.0) },
            crossfeed = DesktopCrossfeed.Level.MEDIUM, impulse = response,
        )
        val shaper = DesktopSoundShaper().apply { configure(2, rate) }
        val block = FloatArray(4_096)
        repeat(400) { shaper.process(block, block.size, shape) }
        val started = System.nanoTime()
        val blocks = 5 * rate / 2_048
        repeat(blocks) { shaper.process(block, block.size, shape) }
        val share = (System.nanoTime() - started) / 1e9 / 5
        println("three seconds of response and 20 filters at 192 kHz: ${"%.1f".format(share * 100)}% of one core")
        assertTrue(share < 0.6, "it takes $share of real time")
    }
}
