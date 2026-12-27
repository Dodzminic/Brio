package com.music.bitchord.desktop

import com.music.bitchord.playback.EqCurve
import com.music.bitchord.playback.EqLayout
import com.music.bitchord.playback.ToneControl
import com.music.bitchord.playback.ToneLevels
import com.music.bitchord.playback.TonePreset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.cos
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What the three knobs really do to samples, measured, with no ears involved. */
class DesktopToneControlTest {
    private fun shape(levels: ToneLevels, on: Boolean = true) = levels.tuning().let { tuning ->
        SoundShape(
            on, EqCurve(FloatArray(EqLayout.SLOTS), FloatArray(EqLayout.SLOTS) { 0.707f }, tuning.effectivePreampDb().toFloat()),
            filters = if (on) tuning.filters.filter { it.enabled } else emptyList(), tone = true,
        )
    }

    private fun sine(hz: Double, rate: Int, seconds: Double, level: Double = 0.25, side: Int? = null) = FloatArray((rate * seconds).toInt() * 2) {
        if (side != null && it % 2 != side) 0f else (level * sin(2 * PI * hz * (it / 2) / rate)).toFloat()
    }

    private fun DesktopSoundShaper.run(music: FloatArray, block: Int = 1_024, shape: (Int) -> SoundShape): FloatArray {
        val out = music.copyOf()
        for (at in out.indices step block) {
            val part = out.copyOfRange(at, minOf(out.size, at + block))
            process(part, part.size, shape(at))
            part.copyInto(out, at)
        }
        return out
    }

    /** The level of [hz] in the last half of [music], one side, by correlation. */
    private fun level(music: FloatArray, hz: Double, rate: Int, side: Int = 0): Double {
        var re = 0.0; var im = 0.0; var n = 0
        val cycle = rate / hz
        val frames = (((music.size / 4) / cycle).toInt() * cycle).toInt()
        for (i in music.size / 2 - frames until music.size / 2) { val w = 2 * PI * hz * i / rate; re += music[i * 2 + side] * cos(w); im += music[i * 2 + side] * sin(w); n++ }
        return 2 * hypot(re, im) / n
    }

    private fun gainDb(levels: ToneLevels, hz: Double, rate: Int): Double {
        val shaper = DesktopSoundShaper().apply { configure(2, rate) }
        val shape = shape(levels)
        return 20 * log10(level(shaper.run(sine(hz, rate, 1.0)) { shape }, hz, rate) / 0.25)
    }

    private val rates = listOf(44_100, 48_000, 96_000, 192_000)

    @Test
    fun `each knob does to every frequency what its number says, at every rate`() {
        val all = listOf(ToneLevels(bass = 6f), ToneLevels(bass = -6f), ToneLevels(mid = 6f), ToneLevels(treble = 6f), ToneLevels(treble = -6f), ToneLevels(6f, 6f, 6f), ToneLevels(3f, -2f, 1.5f))
        for (rate in rates) for (levels in all) for (hz in listOf(25.0, 60.0, 110.0, 400.0, 1_000.0, 3_000.0, 7_000.0, 12_000.0, 18_000.0)) {
            val tuning = levels.tuning()
            val expected = tuning.responseDb(hz, rate) + tuning.effectivePreampDb()
            val heard = gainDb(levels, hz, rate)
            assertTrue(abs(heard - expected) < 0.05, "$levels at $hz Hz, $rate: $heard, not $expected")
        }
    }

    @Test
    fun `a knob reaches its number in its own part and leaves the others alone`() {
        fun db(levels: ToneLevels, hz: Double) = levels.tuning().responseDb(hz)
        println("tone: bass +6 " + listOf(20, 30, 60, 110, 250, 500, 1000).joinToString { "$it:%.2f".format(db(ToneLevels(bass = 6f), it.toDouble())) })
        println("tone: mid +6 " + listOf(60, 250, 500, 1000, 2000, 4000, 10000).joinToString { "$it:%.2f".format(db(ToneLevels(mid = 6f), it.toDouble())) })
        println("tone: treble +6 " + listOf(1000, 2000, 4000, 7000, 10000, 16000, 20000).joinToString { "$it:%.2f".format(db(ToneLevels(treble = 6f), it.toDouble())) })
        println("tone: all +6 peak %.2f".format(ToneLevels(6f, 6f, 6f).tuning().peakDb()))
        assertTrue(db(ToneLevels(bass = 6f), 25.0) > 5.5 && db(ToneLevels(bass = 6f), 1_000.0) < 0.3)
        assertTrue(db(ToneLevels(treble = 6f), 18_000.0) > 5.0 && db(ToneLevels(treble = 6f), 1_000.0) < 0.3)
        assertEquals(6.0, db(ToneLevels(mid = 6f), 1_000.0), 0.01)
        assertTrue(db(ToneLevels(mid = 6f), 60.0) < 0.6 && db(ToneLevels(mid = 6f), 16_000.0) < 0.6)
    }

    @Test
    fun `Android's curve from the same knobs is the same sound`() {
        for (levels in TonePreset.entries.map { it.levels } + ToneLevels(6f, 6f, 6f)) {
            val curve = ToneControl.curve(levels)
            val tuning = levels.tuning()
            assertEquals(listOf(levels.bass, levels.mid, levels.treble), listOf(curve.gainsDb[EqLayout.BASS], curve.gainsDb[EqLayout.MID], curve.gainsDb[EqLayout.TREBLE]))
            assertEquals(tuning.filters.map { it.hz.toFloat() to it.q.toFloat() }, listOf(EqLayout.BASS, EqLayout.MID, EqLayout.TREBLE).map { EqLayout.slots[it].frequencyHz to curve.qs[it] })
            assertTrue(abs(curve.preampDb - tuning.effectivePreampDb()) < 0.1, "$levels: ${curve.preampDb} and ${tuning.effectivePreampDb()}")
        }
    }

    @Test
    fun `at neutral and when off, not one sample changes`() {
        val random = Random(3)
        val music = FloatArray(96_000) { random.nextFloat() * 2 - 1 }
        for (shape in listOf(SoundShape.NONE, shape(ToneLevels.NEUTRAL), shape(ToneLevels.NEUTRAL, on = false), shape(ToneLevels(6f, 0f, 0f), on = false)))
            assertContentEquals(music, DesktopSoundShaper().apply { configure(2, 48_000) }.run(music) { shape })
        // And again once it was on and has been turned off.
        val shaper = DesktopSoundShaper().apply { configure(2, 48_000) }
        val on = shape(ToneLevels(6f, -3f, 6f)); val off = shape(ToneLevels(6f, -3f, 6f), on = false)
        val out = shaper.run(music) { if (it < 30_000) on else off }
        assertFalse(out.copyOfRange(10_000, 20_000).contentEquals(music.copyOfRange(10_000, 20_000)))
        assertContentEquals(music.copyOfRange(80_000, 96_000), out.copyOfRange(80_000, 96_000))
    }

    @Test
    fun `music at full scale never clips and the level never jumps up`() {
        for (rate in rates) for (levels in listOf(ToneLevels(6f, 6f, 6f), ToneLevels(6f, 0f, 0f), ToneLevels(0f, 0f, 6f), ToneLevels(-6f, 6f, -6f))) {
            val shape = shape(levels)
            for (hz in listOf(30.0, 110.0, 1_000.0, 7_000.0, 15_000.0)) {
                val out = DesktopSoundShaper().apply { configure(2, rate) }.run(sine(hz, rate, 0.5, 1.0)) { shape }
                assertTrue(out.maxOf { abs(it) } <= 1.0005f, "$levels at $hz Hz, $rate: ${out.maxOf { abs(it) }}")
                // Loudest frequency at most as loud as it came in.
                assertTrue(gainAt(levels, hz, rate) < 0.02)
            }
        }
    }

    private fun gainAt(levels: ToneLevels, hz: Double, rate: Int) = levels.tuning().let { it.responseDb(hz, rate) + it.effectivePreampDb() }

    @Test
    fun `turning it on, off and about makes no click`() {
        val rate = 48_000
        val dry = sine(220.0, rate, 3.0, 0.5)
        val steps = listOf(
            SoundShape.NONE, shape(ToneLevels(6f, 0f, 0f)), shape(ToneLevels(-6f, 6f, 0f)), shape(ToneLevels(-6f, 6f, 0f), on = false),
            shape(ToneLevels(0f, -6f, 6f)), shape(ToneLevels.NEUTRAL), shape(ToneLevels(0f, 6f, 0f)), SoundShape.NONE,
        )
        val out = DesktopSoundShaper().apply { configure(2, rate) }.run(dry, 512) { steps[(it.toLong() * steps.size / dry.size).toInt()] }
        // The second difference of a pure tone is tiny; a click is a corner in it.
        val bend = 2 * PI * 220 / rate
        val worst = (2 until out.size / 2).maxOf { abs(out[it * 2] - 2 * out[it * 2 - 2] + out[it * 2 - 4]) }
        assertTrue(worst < 0.5 * bend * bend * 2.5, "a corner of $worst, the tone's own is ${0.5 * bend * bend}")
    }

    @Test
    fun `a knob swept from end to end stays smooth`() {
        val rate = 48_000
        val dry = sine(110.0, rate, 2.0, 0.5)
        val sweep = (0..24).map { shape(ToneLevels(bass = it / 2f - 6f)) }
        val out = DesktopSoundShaper().apply { configure(2, rate) }.run(dry, 960) { sweep[(it.toLong() * 25 / dry.size).toInt()] }
        val bend = 2 * PI * 110 / rate
        val worst = (2 until out.size / 2).maxOf { abs(out[it * 2] - 2 * out[it * 2 - 2] + out[it * 2 - 4]) }
        assertTrue(worst < 0.5 * bend * bend * 4 + 1e-6, "a corner of $worst, the tone's own is ${0.5 * bend * bend}")
    }

    @Test
    fun `left and right stay apart`() {
        val out = DesktopSoundShaper().apply { configure(2, 44_100) }.run(sine(100.0, 44_100, 0.5, side = 0)) { shape(ToneLevels(6f, 6f, 6f)) }
        assertTrue((0 until out.size / 2).all { out[it * 2 + 1] == 0f })
    }

    @Test
    fun `the pipeline names it, and never calls the sound untouched`() {
        val on = DesktopAudioPipeline(outputApi = "WASAPI", equalizerEnabled = true, parametricFilters = 2, toneControl = true)
        assertEquals(listOf("Tone control is on"), on.processing())
        assertEquals(PathState.PROCESSING, on.state())
        assertTrue(on.bitPerfect!!.startsWith("No"))
        assertFalse(on.copy(equalizerEnabled = false, parametricFilters = 0, toneControl = false).processing().any())
    }

    @Test
    fun `knob values are kept to their steps and their reach`() {
        assertEquals(ToneLevels(3f, 0f, -6f), ToneLevels.decode("3.1, nonsense, -40"))
        assertEquals(ToneLevels(1.5f, -2f, 6f), ToneLevels.decode(ToneLevels(1.5f, -2f, 6f).encode()))
        assertEquals(ToneLevels.NEUTRAL, ToneLevels.decode(""))
        assertEquals(0f, ToneControl.clean(Float.NaN))
        assertEquals(listOf("0 dB", "+3.0 dB", "\u22121.5 dB"), listOf(toneDb(0f), toneDb(3f), toneDb(-1.5f)))
        val profile = SoundSettings(equalizer = true, equalizerMode = DesktopEqualizerMode.TONE.name, tone = "6.0,0.0,0.0")
        assertEquals("Tone control", profile.summary())
        assertTrue(abs(DesktopListeningProfiles.preampOf(profile) + 6f) < 0.1f)
        assertFalse(profile.matches(profile.copy(tone = "5.0,0.0,0.0")))
        assertTrue(profile.copy(equalizer = false).matches(profile.copy(equalizer = false, tone = "")))
    }
}
