package com.music.bitchord.desktop

import com.music.bitchord.playback.EqCurve
import com.music.bitchord.playback.EqLayout
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FactoryPresetTest {
    private val rates = listOf(44_100, 48_000, 96_000, 192_000)

    private fun shape(t: ParametricTuning) = SoundShape(
        equalizer = true, curve = EqCurve(FloatArray(EqLayout.SLOTS), FloatArray(EqLayout.SLOTS) { 0.707f }, t.effectivePreampDb().toFloat()), filters = t.filters.filter { it.enabled },
    )

    private fun tone(hz: Double, rate: Int, frames: Int, level: Double) = FloatArray(frames * 2) { (level * sin(2 * PI * hz * (it / 2) / rate)).toFloat() }

    @Test
    fun `fifteen gentle presets, each with room for its own boosts at every rate`() {
        assertEquals(15, FactoryPreset.entries.map { it.label.lowercase() }.distinct().size)
        for (preset in FactoryPreset.entries) {
            assertTrue(preset.tuning.preventClipping && preset.tuning.preampDb == 0.0)
            assertTrue(preset.tuning.filters.all { abs(it.gainDb) <= 4.5 }, preset.label)
            for (rate in rates) {
                assertTrue(preset.tuning.peakDb(rate) < 6.0, "${preset.label}: ${preset.tuning.peakDb(rate)}")
                assertTrue(preset.tuning.peakDb(rate) + preset.tuning.effectivePreampDb() < 0.1, "${preset.label} at $rate: ${preset.tuning.peakDb(rate)} against ${preset.tuning.effectivePreampDb()}")
            }
        }
        assertTrue(FactoryPreset.FLAT.tuning.filters.none { it.enabled })
    }

    @Test
    fun `at full scale every preset plays what its curve says, without clipping`() {
        for (preset in FactoryPreset.entries) for (hz in GraphicEq.BANDS_HZ + listOf(44.0, 90.0, 5_600.0)) {
            val out = tone(hz, 48_000, 24_000, 1.0)
            DesktopSoundShaper().apply { configure(2, 48_000) }.process(out, out.size, shape(preset.tuning))
            val level = sqrt(out.drop(out.size / 2).sumOf { it.toDouble() * it } / (out.size / 2) * 2)
            // The limiter would show as a level under the curve's.
            val expected = preset.tuning.responseDb(hz) + preset.tuning.effectivePreampDb()
            assertTrue(out.all { abs(it) <= 1f }, "${preset.label} at $hz")
            assertEquals(expected, 20 * log10(level), 0.15, "${preset.label} at $hz")
        }
    }

    @Test
    fun `changing presets in the middle of a loud song neither clips nor steps`() {
        for (from in FactoryPreset.entries) for (to in FactoryPreset.entries) if (from != to) {
            val rate = 48_000
            val out = tone(62.0, rate, 9_600, 0.98)
            val shaper = DesktopSoundShaper().apply { configure(2, rate) }
            val block = 480 * 2
            for (at in 0 until out.size / block) {
                val part = out.copyOfRange(at * block, (at + 1) * block)
                shaper.process(part, part.size, shape(if (at < 10) from.tuning else to.tuning))
                part.copyInto(out, at * block)
            }
            assertTrue(out.all { abs(it) <= 1f }, "${from.label} to ${to.label} clips")
            // A 62 Hz tone moves 0.008 a sample at most; anything well over that is a tick.
            val step = (4_800..9_598).maxOf { abs(out[it * 2 + 2] - out[it * 2]) }
            assertTrue(step < 0.012f, "${from.label} to ${to.label} steps by $step")
        }
    }

    @Test
    fun `a preset comes back from storage as itself, and is known until it is changed`() {
        for (preset in FactoryPreset.entries) {
            val back = GraphicEq.clean(ParametricText.decode(ParametricText.encode(preset.tuning))!!)
            assertEquals(preset.tuning, back)
            assertEquals(preset.tuning, presetOf(back, emptyList()))
            assertEquals(preset.label, presetTitle(back, emptyList()))
        }
        val changed = FactoryPreset.WARM.tuning.copy(filters = GraphicEq.filters(List(10) { 1.0 }))
        assertNull(presetOf(changed, emptyList()))
        assertEquals("Warm (changed)", presetTitle(changed, emptyList()))
        assertEquals("Warm", presetTitle(changed, listOf(changed)), "the listener's own of that name is theirs")
        assertEquals("Flat", presetTitle(GraphicEq.clean(ParametricTuning()), emptyList()))
        // Turning automatic headroom off does not make it another preset.
        assertEquals("Warm", presetTitle(FactoryPreset.WARM.tuning.copy(preventClipping = false), emptyList()))
    }

    @Test
    fun `a factory name is never taken, and an older preset of that name stays`() {
        assertEquals("Warm (mine)", ownPresetName(" Warm ", emptyList()))
        assertEquals("warm", ownPresetName("warm", listOf("Warm")))
        assertEquals("Evening", ownPresetName("Evening", emptyList()))
        assertEquals("", ownPresetName("  ", emptyList()))
    }
}
