package com.music.bitchord.desktop

import com.music.bitchord.playback.EqLayout
import java.awt.Rectangle
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SignatureConsoleTest {
    private fun sine(hz: Double, rate: Int, frames: Int, left: Float, right: Float) =
        FloatArray(frames * 2) { i -> (sin(2 * PI * hz * (i / 2) / rate) * (if (i % 2 == 0) left else right)).toFloat() }

    private fun SignalTap.heard(samples: FloatArray, channels: Int = 2, rate: Int = 48_000) = apply { acquire(); feed(samples, samples.size, channels, rate, now = 1_000) }

    @Test
    fun `a tap copies and never touches the sound, and is still while nobody looks`() {
        val samples = sine(1_000.0, 48_000, 4_800, 0.5f, 0.25f)
        val before = samples.copyOf()
        val tap = SignalTap()
        tap.feed(samples, samples.size, 2, 48_000, now = 1_000)
        assertNull(tap.read(2_048, now = 1_000))
        tap.heard(samples)
        assertTrue(before.contentEquals(samples))
        val reading = assertNotNull(tap.read(2_048, now = 1_000))
        assertEquals(0.5f, reading.peakLeft, 0.001f)
        assertEquals(0.25f, reading.peakRight, 0.001f)
        // A sine's own level is 3 dB under its peak.
        assertEquals(-9.03, 10 * log10(reading.squareLeft), 0.05)
        assertEquals(0, reading.atFullScale)
        // Nothing for half a second is no signal, not a level of nothing.
        assertNull(tap.read(2_048, now = 600_000_000))
        tap.release()
        assertNull(tap.read(2_048, now = 1_000))
    }

    @Test
    fun `full scale, silence, mono and a change of rate are told apart`() {
        assertEquals(1, SignalTap().heard(floatArrayOf(1f, 0.2f, 0.5f, 0.5f)).read(2_048, 1_000)!!.atFullScale)
        assertEquals(0f, SignalTap().heard(FloatArray(960)).read(2_048, 1_000)!!.peakLeft)
        val mono = SignalTap().heard(floatArrayOf(0.1f, 0.4f), channels = 1).read(2_048, 1_000)!!
        assertFalse(mono.stereo)
        assertEquals(mono.peakLeft, mono.peakRight)
        val tap = SignalTap().heard(sine(100.0, 48_000, 4_000, 1f, 1f))
        tap.feed(FloatArray(20) { 0.1f }, 20, 2, 96_000, now = 1_000)
        val reading = tap.read(2_048, 1_000)!!
        assertEquals(96_000, reading.sampleRate)
        assertTrue(reading.left.count { it != 0f } == 10, "samples of the old rate must be gone")
    }

    @Test
    fun `the spectrum puts a tone at its frequency and level at every rate and size`() {
        for (rate in listOf(44_100, 48_000, 96_000, 192_000)) for (size in SpectrumAnalyser.SIZES) {
            val reading = SignalTap().heard(sine(1_000.0, rate, SignalTap.MAX_SIZE, 0.5f, 0f), rate = rate).read(size, 1_000)!!
            val shown = SpectrumAnalyser(size).next(reading, SignalChannel.LEFT, SignalAveraging.OFF, 0.04)
            val top = shown.indices.maxBy { shown[it] }
            assertEquals(-6.0, shown[top].toDouble(), 1.5, "$rate Hz, $size")
            assertTrue(abs(SpectrumAnalyser.hz(top.toDouble()) - 1_000) < 40 + rate.toDouble() / size * 1.5, "$rate Hz, $size: ${SpectrumAnalyser.hz(top.toDouble())}")
            assertTrue(SpectrumAnalyser(size).next(reading, SignalChannel.RIGHT, SignalAveraging.OFF, 0.04).all { it == SpectrumAnalyser.FLOOR_DB })
        }
    }

    @Test
    fun `averaging settles on the same level and out of phase channels do not cancel`() {
        val samples = sine(1_000.0, 48_000, SignalTap.MAX_SIZE, 0.5f, -0.5f)
        val reading = SignalTap().heard(samples).read(4_096, 1_000)!!
        val slow = SpectrumAnalyser(4_096)
        slow.next(reading, SignalChannel.BOTH, SignalAveraging.SLOW, 0.04)
        val settled = (1..200).map { slow.next(reading, SignalChannel.BOTH, SignalAveraging.SLOW, 0.04) }.last().max()
        assertEquals(-6f, settled, 1f)
    }

    @Test
    fun `peaks rise at once, fall, are held and let go`() {
        val loud = SignalTap.Reading(FloatArray(0), FloatArray(0), 48_000, true, 0.5f, 1f, 0.125, 0.5, 3, fresh = 4_800)
        val first = PeakReading().next(loud, 0.04, hold = true)
        assertEquals(-6.02f, first.left, 0.01f)
        assertEquals(0f, first.headroomDb)
        assertEquals(3, first.atFullScale)
        // Between two blocks the level stands; it is not silence.
        assertEquals(first.rmsLeft, first.next(SignalTap.Reading(FloatArray(0), FloatArray(0), 48_000, true, 0f, 0f, 0.0, 0.0, 0, fresh = 0), 0.04, true).rmsLeft)
        assertEquals(-9.03f, first.rmsLeft, 0.01f)
        val later = first.next(null, 0.5, hold = true)
        assertEquals(-16.02f, later.left, 0.01f)
        assertEquals(-6.02f, later.heldLeft, 0.01f)
        assertEquals(later.left, first.next(null, 0.5, hold = false).heldLeft)
        assertNull(PeakReading().headroomDb)
    }

    /** The tone pad's curve on the console is worked out by the parametric tab's sums: they must be what is heard. */
    @Test
    fun `dynamic and manual curves are the ones the sound goes through`() {
        val gains = FloatArray(EqLayout.SLOTS).also { it[EqLayout.TONE_LOW] = 5f; it[3] = -6f; it[EqLayout.SLOTS - 1] = 4f }
        val qs = FloatArray(EqLayout.SLOTS) { 0.9f }
        for (rate in listOf(44_100, 96_000)) for (hz in listOf(60.0, 175.0, 1_000.0, 8_000.0)) {
            val samples = sine(hz, rate, rate, 0.1f, 0.1f)
            val equalizer = DesktopEqualizer().apply { configure(2, rate); setTuning(true, com.music.bitchord.playback.EqCurve(gains, qs, 0f), 0f, false) }
            // The gains glide: the second half is measured.
            equalizer.process(samples, samples.size)
            val half = samples.drop(samples.size / 2)
            val heard = 20 * log10(sqrt(half.sumOf { it.toDouble() * it } / half.size) * sqrt(2.0) / 0.1)
            val drawn = curveFilters(com.music.bitchord.playback.EqCurve(gains, qs, 0f)).sumOf { if (it.enabled) Section.of(it, rate).db(hz, rate) else 0.0 }
            assertEquals(drawn, heard, 0.15, "$hz Hz at $rate")
        }
    }

    @Test
    fun `encoders come back to what they were set to`() {
        for (hz in listOf(20.0, 440.0, 20_000.0)) assertEquals(hz, EncoderScale.hz(EncoderScale.ofHz(hz)), hz * 0.001)
        for (q in listOf(0.1, 0.71, 20.0)) assertEquals(q, EncoderScale.q(EncoderScale.ofQ(q)), 0.011)
        for (db in listOf(-12.0, 0.0, 3.5)) assertEquals(db, EncoderScale.db(EncoderScale.of(db, 12.0), 12.0), 0.001)
    }

    @Test
    fun `both faces have every picture and nothing hangs over an edge`() {
        for (machine in listOf(SignatureConsole, AnalogEqualizer)) {
            val index = signatureIndex(machine.folder)
            val rows = machine.keys.values.map { "pressed_${it.first}" }.distinct()
            for (part in listOf("body", "cap") + List(SignatureMachine.KNOB_STEPS) { "knob_$it" } + rows) {
                for (finish in listOf("", "_platinum", "_champagne", "_black")) assertTrue(part + finish in index || part in index, "${machine.folder} $part$finish")
            }
            val all = machine.keys.values.map { it.second } + machine.displays.values + machine.knobs.keys.map(machine::knob)
            all.forEach { assertTrue(it.left >= 0 && it.top >= 0 && it.right <= machine.viewWidth && it.bottom <= machine.viewHeight, "$it") }
            for (a in all.indices) for (b in 0 until a) assertFalse(all[a].deflate(0.05f).overlaps(all[b].deflate(0.05f)), "${machine.folder}: ${all[a]} over ${all[b]}")
            // The cap's own picture was made in the middle of the fifth slot.
            val cap = index.getValue("cap")
            assertEquals(machine.capMiddle(4, 0f).x, cap.center.x / machine.scale, 0.15f)
            assertEquals(machine.capMiddle(4, 0f).y, cap.center.y / machine.scale, 0.35f)
        }
    }

    @Test
    fun `a console window comes back only where a screen still is`() {
        val main = Rectangle(0, 0, 1_536, 864)
        val second = Rectangle(1_536, 0, 1_920, 1_080)
        assertEquals(Rectangle(1_600, 50, 1_200, 800), consoleBounds("1600,50,1200,800", listOf(main, second), main))
        assertTrue(main.contains(consoleBounds("1600,50,1200,800", listOf(main), main)))
        assertTrue(main.contains(consoleBounds("rubbish", listOf(main), main)))
    }

    @Test
    fun `a graphic setting is known by its bands and a parametric one is not taken for it`() {
        assertTrue(GraphicEq.owns(GraphicEq.clean(ParametricTuning())))
        assertTrue(GraphicEq.owns(ParametricText.decode(ParametricText.encode(GraphicEq.clean(ParametricTuning(name = "x"))))!!))
        assertFalse(GraphicEq.owns(ParametricTuning(List(10) { ParametricFilter(it + 1, ParametricKind.PEAK, 100.0) })))
    }
}
