package com.music.bitchord.desktop

import com.music.bitchord.playback.EqCurve
import com.music.bitchord.playback.EqLayout
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FaderMotionTest {
    private val rate = 48_000
    private val frame = 1.0 / 60
    private val feels = listOf(MotionFeel(), MotionFeel(1f, 1f, 0f), MotionFeel(1f, 0f, 1f), MotionFeel(0f, 1f, 1f))

    /** Plays [song] past a tap and a motor, as the console does: levels 25 times a second, a picture 60 times. */
    private fun watch(song: FloatArray, motion: FaderMotion, feel: MotionFeel = MotionFeel(), motor: FaderMotor = FaderMotor(), each: (Double, FaderMotor, BandLevels) -> Unit = { _, _, _ -> }): FaderMotor {
        val tap = SignalTap().apply { acquire() }
        val listener = BandListener()
        val block = rate / 25 * 2
        for (n in 0 until song.size / block) {
            val now = 1_000L + n * 40_000_000L
            tap.feed(song.copyOfRange(n * block, (n + 1) * block), block, 2, rate, now)
            val levels = listener.next(tap.read(BandListener.sizeAt(rate), now)!!, 0.04)
            motor.hear(levels.db, 0.04, feel)
            repeat(2) { motor.step(if (levels.sounding) motion else null, feel, 0.02); each(n * 0.04 + it * 0.02, motor, levels) }
        }
        return motor
    }

    private fun song(seconds: Double, at: (Double) -> Double) = FloatArray((seconds * rate).toInt() * 2) { at((it / 2).toDouble() / rate).toFloat() }
    private fun drum(t: Double, every: Double) = (t % every).let { 0.8 * exp(-it * 18) * sin(2 * PI * 62 * it) }

    @Test
    fun `a song at a higher rate than the last is heard from what was read for the last`() {
        val listener = BandListener()
        for (rate in listOf(44_100, 96_000, 192_000)) {
            val tap = SignalTap().apply { acquire() }
            val sound = FloatArray(2 * SignalTap.MAX_SIZE) { (0.5 * sin(2 * PI * 1_000 * (it / 2) / rate)).toFloat() }
            tap.feed(sound, sound.size, 2, rate, 1L)
            val levels = listener.next(tap.read(BandListener.sizeAt(44_100), 1L)!!, 0.04)
            assertEquals(5, levels.db.indices.maxBy { levels.db[it] }, "1 kHz at $rate")
        }
    }

    @Test
    fun `the meters keep to the beat of everything else that moves`() {
        val beat = 18_181_818L // 55 a second, as on a 165 Hz screen
        assertEquals(2 * beat, metersEvery(40, beat))
        assertEquals(6 * beat, metersEvery(100, beat))
        assertEquals(40_000_000L, metersEvery(40, 0), "a 60 Hz screen, where every frame is a beat")
        assertEquals(100_000_000L, metersEvery(40, 100_000_000L), "never less than one beat")
    }

    @Test
    fun `no motion changes a sample of the sound or a number of the equalizer`() {
        val tuning = FactoryPreset.ROCK_METAL.tuning
        val written = ParametricText.encode(tuning)
        val noise = Random(7).let { r -> FloatArray(rate * 2 * 2) { (r.nextFloat() - 0.5f) * 1.6f } }
        fun play(motion: FaderMotion?, feel: MotionFeel): FloatArray {
            val shape = SoundShape(equalizer = true, curve = EqCurve(FloatArray(EqLayout.SLOTS), FloatArray(EqLayout.SLOTS) { 0.707f }, tuning.effectivePreampDb().toFloat()), filters = tuning.filters.filter { it.enabled })
            val shaper = DesktopSoundShaper().apply { configure(2, rate) }
            val tap = SignalTap().apply { if (motion != null) acquire() }
            val listener = BandListener()
            val motor = FaderMotor()
            val out = FloatArray(noise.size)
            val block = 1_920 * 2
            var moved = 0f
            for (n in 0 until noise.size / block) {
                val part = noise.copyOfRange(n * block, (n + 1) * block)
                shaper.process(part, part.size, shape)
                tap.feed(part, part.size, 2, rate, 1_000L + n * 40_000_000L)
                part.copyInto(out, n * block)
                if (motion != null) {
                    motor.hear(listener.next(tap.read(4_096, 1_000L + n * 40_000_000L)!!, 0.04).db, 0.04, feel)
                    repeat(2) { motor.step(motion, feel, 0.02) }
                    moved = maxOf(moved, motor.offsets.maxOf(::abs))
                }
            }
            if (motion == FaderMotion.WAVE) assertTrue(moved > 0.5f)
            if (motion == FaderMotion.AUTHENTIC) assertEquals(0f, moved)
            return out
        }
        val plain = play(null, MotionFeel())
        for (motion in FaderMotion.entries) for (feel in feels) assertContentEquals(plain, play(motion, feel), "$motion $feel")
        assertEquals(written, ParametricText.encode(tuning))
    }

    @Test
    fun `reactive moves the fader of the frequencies that got louder`() {
        for ((band, hz) in GraphicEq.BANDS_HZ.withIndex().drop(1)) {
            val top = FloatArray(10)
            watch(song(4.0) { t -> 0.02 * sin(2 * PI * hz * t) * if (t > 3) 15 else 1 }, FaderMotion.REACTIVE) { t, motor, _ -> if (t in 3.05..3.5) motor.offsets.forEachIndexed { i, o -> top[i] = maxOf(top[i], o) } }
            assertEquals(band, top.indices.maxBy { top[it] }, "$hz Hz: ${top.toList()}")
            assertTrue(top[band] > 2.5f, "$hz Hz moves ${top[band]}")
        }
    }

    @Test
    fun `pulse finds the beats that are there and makes up none`() {
        for (every in listOf(0.75, 0.5, 0.4)) {
            val found = watch(song(8.0) { t -> drum(t, every) + 0.05 * sin(2 * PI * 880 * t) }, FaderMotion.PULSE).beats
            assertEquals(8 / every, found.toDouble(), 2.0, "a beat every $every s")
        }
        assertEquals(0, watch(song(6.0) { t -> 0.4 * sin(2 * PI * 62 * t) + 0.2 * sin(2 * PI * 440 * t) }, FaderMotion.PULSE).beats.let { if (it <= 1) 0 else it }, "a steady tone has no beat")
        watch(song(3.0) { drum(it, 0.5) }, FaderMotion.PULSE) { _, motor, _ -> assertTrue(motor.offsets.all { it == motor.offsets[0] }, "all ten together") }
    }

    @Test
    fun `every motion is a motor's, without jumps or jitter, and stays in the slot`() {
        for (motion in FaderMotion.entries) for (feel in feels) {
            val was = FloatArray(10)
            val speed = FloatArray(10)
            watch(song(6.0) { t -> drum(t, 0.5) + 0.1 * sin(2 * PI * 2_000 * t) * (1 + sin(2 * PI * 3 * t)) }, motion, feel) { _, motor, _ ->
                motor.offsets.forEachIndexed { i, at ->
                    val now = (at - was[i]) / 0.02f
                    assertTrue(abs(now) <= FaderMotor.FASTEST + 1, "$motion $feel runs at $now")
                    assertTrue(abs(now - speed[i]) <= 900 * 0.02f * 2 + 1, "$motion $feel jerks")
                    for (gain in listOf(-12f, -3f, 0f, 9f, 12f)) assertTrue(FaderMotor.drawn(gain, at) in -12.001f..12.001f)
                    was[i] = at; speed[i] = now
                }
            }
        }
        // A wave turns round twice a pass and no more.
        val path = mutableListOf<Float>()
        watch(song(10.0) { 0.3 * sin(2 * PI * 440 * it) }, FaderMotion.WAVE) { _, motor, _ -> path += motor.offsets[3] }
        val turns = path.zipWithNext { a, b -> b - a }.zipWithNext().count { (a, b) -> a * b < 0 }
        assertTrue(turns in 4..7, "$turns turns in 10 s at 0.29 a second")
    }

    @Test
    fun `silence and pause bring every fader back exactly, and a hand at once`() {
        for (motion in FaderMotion.entries) {
            // Loud, then nothing at all.
            val motor = watch(song(6.0) { t -> if (t < 3) drum(t, 0.5) + 0.1 * sin(2 * PI * 1_000 * t) else 0.0 }, motion)
            assertTrue(motor.atRest, "$motion after silence")
            for (i in 0 until 10) assertEquals(-3f, FaderMotor.drawn(-3f, motor.offsets[i]))
        }
        for (feel in feels) {
            val motor = watch(song(3.0) { 0.3 * sin(2 * PI * 440 * it) }, FaderMotion.WAVE, feel)
            assertFalse(motor.atRest)
            repeat(18) { motor.step(null, feel, frame, firmly = true) }
            assertTrue(motor.offsets.all { abs(it) < 0.1f }, "$feel, 0.3 s after a touch: ${motor.offsets.toList()}")
        }
        val motor = watch(song(3.0) { 0.3 * sin(2 * PI * 440 * it) }, FaderMotion.WAVE)
        motor.home()
        assertTrue(motor.atRest)
    }

    @Test
    fun `the feel comes back from storage and nonsense is the default`() {
        val feel = MotionFeel(0.25f, 0.8f, 1f)
        assertEquals(feel, MotionFeel.of(feel.stored()))
        for (odd in listOf("", "1,2", "a,b,c", "NaN,0,0")) assertEquals(MotionFeel(), MotionFeel.of(odd))
        assertEquals(MotionFeel(1f, 0f, 1f), MotionFeel.of("9,-4,1"))
    }

    @Test
    fun `the console's own spectrum is the same whether the faders listen or not`() {
        val samples = song(1.0) { 0.4 * sin(2 * PI * 300 * it) }
        fun reading(size: Int) = SignalTap().run { acquire(); feed(samples, samples.size, 2, rate, 1_000); read(size, 1_000)!! }
        for (size in SpectrumAnalyser.SIZES) assertContentEquals(reading(size).left, reading(16_384).newest(size).left)
    }
}
