package com.music.bitchord.desktop

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The signals are those of EBU Tech 3341 and 3342, made here, with the tolerances they allow. */
class DesktopLoudnessTest {
    private fun LoudnessMeter.tone(rate: Int, seconds: Double, dbfs: Double, hz: Double = 1_000.0, phase: Double = 0.0) {
        val level = 10.0.pow(dbfs / 20)
        val frames = (rate * seconds).toInt()
        var done = 0
        while (done < frames) {
            val n = minOf(4_096, frames - done)
            feed(FloatArray(n * 2) { (level * sin(2 * PI * hz * (done + it / 2) / rate + phase)).toFloat() }, n * 2)
            done += n
        }
    }

    @Test
    fun `a stereo tone at -23 dBFS is -23 LUFS at every rate`() {
        for (rate in listOf(44_100, 48_000, 96_000, 192_000)) {
            val lufs = LoudnessMeter(rate).apply { tone(rate, 20.0, -23.0) }.result().lufs!!
            assertTrue(abs(lufs + 23) < 0.1, "$rate Hz: $lufs")
        }
    }

    @Test
    fun `quiet stretches are gated out`() {
        val meter = LoudnessMeter(48_000)
        for ((seconds, db) in listOf(10.0 to -72.0, 10.0 to -36.0, 60.0 to -23.0, 10.0 to -36.0, 10.0 to -72.0)) meter.tone(48_000, seconds, db)
        assertTrue(abs(meter.result().lufs!! + 23) < 0.1, "${meter.result().lufs}")
        val second = LoudnessMeter(48_000)
        for ((seconds, db) in listOf(20.0 to -26.0, 20.1 to -20.0, 20.0 to -26.0)) second.tone(48_000, seconds, db)
        assertTrue(abs(second.result().lufs!! + 23) < 0.1, "${second.result().lufs}")
    }

    @Test
    fun `the loudness range is the distance between quiet and loud`() {
        for ((a, b, expected) in listOf(Triple(-20.0, -30.0, 10.0), Triple(-20.0, -15.0, 5.0), Triple(-40.0, -20.0, 20.0))) {
            val meter = LoudnessMeter(48_000)
            meter.tone(48_000, 20.0, a)
            meter.tone(48_000, 20.0, b)
            assertTrue(abs(meter.result().rangeLu!! - expected) <= 1.0, "$a to $b: ${meter.result().rangeLu}")
        }
    }

    @Test
    fun `a peak between two samples is found`() {
        // A quarter of the sample rate at 45 degrees: every sample is 3 dB below the real top.
        val meter = LoudnessMeter(48_000).apply { tone(48_000, 2.0, -6.0, 12_000.0, PI / 4) }
        val result = meter.result()
        assertTrue(abs(Loudness.db(result.samplePeak) + 9.0) < 0.1, "sample peak ${Loudness.db(result.samplePeak)}")
        assertTrue(Loudness.db(result.truePeak) in -6.4..-5.8, "true peak ${Loudness.db(result.truePeak)}")
    }

    @Test
    fun `silence has no loudness`() {
        val result = LoudnessMeter(44_100).apply { feed(FloatArray(441_000), 441_000) }.result()
        assertNull(result.lufs)
        assertNull(result.rangeLu)
        assertEquals("k" to result, DesktopSoundReport.decode(DesktopSoundReport.encode("k", result)))
    }

    @Test
    fun `gain from a measurement, with the preamp and the peak kept in hand`() {
        val tags = DesktopVolumeLeveling.tagsFrom(Loudness(-10.0, 5.0, 0.9, 1.0))!!
        val mode = DesktopVolumeLeveling.Mode.TRACK
        assertEquals(-8f, DesktopVolumeLeveling.replayGainDb(tags, mode, true))
        assertEquals(-3f, DesktopVolumeLeveling.replayGainDb(tags, mode, true, 5f))
        assertEquals(0f, DesktopVolumeLeveling.replayGainDb(tags, mode, true, 11f), "the preamp may not push the peak past full scale")
        assertEquals(3f, DesktopVolumeLeveling.replayGainDb(tags, mode, false, 11f))
        // Another set of settings can be tried without switching anything on.
        val other = DesktopVolumeLeveling.Choice(mode, 2f, true, DesktopVolumeLeveling.Untagged.LOWER, -9f, false)
        assertEquals(-6f, DesktopVolumeLeveling.gainDb(tags, null, other))
        assertEquals(-9f, DesktopVolumeLeveling.gainDb(null, null, other))
        assertEquals(null, DesktopVolumeLeveling.gainDb(tags, null, other.copy(mode = DesktopVolumeLeveling.Mode.OFF)))
    }
}
