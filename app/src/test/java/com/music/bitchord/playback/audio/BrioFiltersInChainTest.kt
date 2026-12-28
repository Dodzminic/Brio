package com.music.bitchord.playback.audio

import com.music.bitchord.data.settings.EqualizerMode
import com.music.bitchord.looks.BrioCrossfeed
import com.music.bitchord.looks.BrioTuning
import com.music.bitchord.playback.ToneLevels
import kotlin.math.PI
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BrioFiltersInChainTest {
    /** One 1 kHz peak of +6 dB, headroom made for it. */
    private val peak = "0.0\ttrue\tTest\t\t1,PEAK,1000.0,6.0,1.0,true"

    private fun tone(hz: Double, frames: Int = 4_096) = AudioBlock(2, frames).apply {
        for (i in 0 until frames) { val v = (0.25 * sin(2 * PI * hz * i / 48_000)).toFloat(); samples[i * 2] = v; samples[i * 2 + 1] = v }
        setFrameCount(frames)
    }

    private fun level(block: AudioBlock) = sqrt(block.samples.drop(block.sampleCount / 2).sumOf { (it * it).toDouble() } / (block.sampleCount / 2))

    @Test fun nothingAskedLeavesEverySample() {
        val chain = DspChain().apply { configure(48_000, 2) }
        val block = tone(1_000.0)
        val before = block.samples.copyOf()
        chain.filters.aim(null, BrioCrossfeed.OFF)
        chain.process(block)
        assertArrayEquals(before, block.samples, 0f)
        assertFalse(chain.filters.isShaping)
    }

    @Test fun aPeakLiftsItsOwnToneAndNotAnother() {
        fun gain(hz: Double): Double {
            val chain = DspChain()
            chain.filters.aim(BrioTuning(peak), BrioCrossfeed.OFF)
            chain.configure(48_000, 2)
            val block = tone(hz)
            val before = level(block)
            chain.filters.process(block.samples, block.sampleCount)
            assertTrue(chain.filters.isShaping)
            return 20 * log10(level(block) / before)
        }
        assertEquals(6.0, gain(1_000.0), 0.1)
        assertEquals(0.0, gain(60.0), 0.2)
    }

    @Test fun headroomIsMadeAndAnEmptyTuningIsIdle() {
        assertEquals(-6f, BrioTuning(peak).preampDb, 0.1f)
        assertTrue(BrioTuning("").idle)
        assertTrue(BrioTuning("not a tuning").idle)
        fun shapes(on: Boolean, line: String, balance: Float = 0f) = equalizerShapes(on, EqualizerMode.PARAMETRIC, ToneLevels.NEUTRAL, BrioTuning(line), balance)
        assertTrue(shapes(true, peak))
        assertFalse(shapes(false, peak))
        assertFalse(shapes(true, ""))
        assertTrue(shapes(true, "", 0.5f))
    }

    @Test fun crossfeedReachesTheOtherEarAndCostsPoints() {
        val chain = DspChain().apply { configure(48_000, 2) }
        chain.filters.aim(null, BrioCrossfeed.STRONG)
        val block = tone(200.0).apply { for (i in 0 until frameCount) samples[i * 2 + 1] = 0f }
        chain.filters.process(block.samples, block.sampleCount)
        assertTrue((0 until block.frameCount).maxOf { block.samples[it * 2 + 1] } > 0.05f)
        val inputs = AudioFidelity.Inputs(routeKind = com.music.bitchord.playback.AudioRouting.Kind.WIRED, outputExact = true)
        assertTrue(AudioFidelity.assess(inputs).score > AudioFidelity.assess(inputs.copy(crossfeedActive = true)).score)
    }
}
