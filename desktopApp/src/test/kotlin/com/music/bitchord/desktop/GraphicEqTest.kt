package com.music.bitchord.desktop

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

class GraphicEqTest {
    private fun tone(hz: Double, rate: Int) = FloatArray(rate * 2) { (0.1 * sin(2 * PI * hz * (it / 2) / rate)).toFloat() }

    /** The level of the second half, where the filters have settled. */
    private fun level(x: FloatArray) = x.drop(x.size / 2).let { 20 * log10(sqrt(it.sumOf { s -> s.toDouble() * s } / it.size)) }

    @Test
    fun `every band does what its fader says, at every common rate`() {
        val gains = listOf(6.0, -3.0, 4.5, 0.0, -12.0, 12.0, 2.0, -6.0, 8.0, 3.0)
        val tuning = ParametricTuning(GraphicEq.filters(gains))
        for (rate in listOf(44_100, 48_000, 96_000, 192_000)) for (hz in GraphicEq.BANDS_HZ) {
            val dry = tone(hz, rate)
            val wet = dry.copyOf().also { DesktopParametricEq().apply { aim(tuning.filters); configure(2, rate) }.process(it, it.size) }
            assertTrue(abs(level(wet) - level(dry) - tuning.responseDb(hz, rate)) < 0.1, "$hz Hz at $rate")
        }
    }

    @Test
    fun `headroom covers the bands added together, not only the highest`() {
        val tuning = ParametricTuning(GraphicEq.filters(List(10) { if (it in 4..6) 6.0 else 0.0 }))
        assertTrue(tuning.peakDb() > 7.0, "neighbours add up: ${tuning.peakDb()}")
        for (rate in listOf(44_100, 48_000, 96_000, 192_000)) {
            val all = ParametricTuning(GraphicEq.filters(List(10) { 12.0 }))
            assertTrue(all.peakDb(rate) + all.effectivePreampDb() < 0.1, "$rate: ${all.peakDb(rate)} against ${all.effectivePreampDb()}")
        }
    }

    @Test
    fun `flat leaves every sample alone`() {
        val dry = tone(1_000.0, 48_000)
        val wet = dry.copyOf().also { DesktopSoundShaper().apply { configure(2, 48_000) }.process(it, it.size, SoundShape(equalizer = true, filters = GraphicEq.filters(List(10) { 0.0 }).filter { f -> f.enabled })) }
        assertContentEquals(dry, wet)
    }

    @Test
    fun `a stored setting comes back, and a damaged one is only flat`() {
        val gains = List(10) { it - 4.5 }
        val kept = ParametricText.decode(ParametricText.encode(ParametricTuning(GraphicEq.filters(gains), -2.0)))!!
        assertEquals(gains, GraphicEq.clean(kept).filters.map { it.gainDb })
        assertEquals(List(10) { 0.0 }, GraphicEq.clean(ParametricTuning(listOf(ParametricFilter(3, ParametricKind.LOW_PASS, 90.0)))).filters.map { it.gainDb })
        assertEquals(12.0, GraphicEq.filters(listOf(99.0, Double.NaN))[0].gainDb)
    }

    @Test
    fun `the player hides its volume bar by the switch in Settings`() {
        assertSame(DesktopAppearanceSettings.hideVolumeBar, DesktopPlayerSettings.hideVolumeBar)
    }
}
