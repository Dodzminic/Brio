package com.music.bitchord.desktop

import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopSpectrumTest {
    @Test
    fun aToneLightsItsOwnBand() {
        val rate = 48_000
        val tone = FloatArray(4_096 * 2) { i -> (0.5 * sin(2 * PI * 1_000 * (i / 2) / rate)).toFloat() }
        DesktopSpectrum.active = true
        try {
            Thread.sleep(20)
            DesktopSpectrum.feed(tone, tone.size, 2, rate)
            val bars = FloatArray(24)
            assertTrue(DesktopSpectrum.read(bars))
            // 1 kHz sits about halfway up a 40 Hz–16 kHz log scale.
            assertEquals(bars.indices.maxByOrNull { bars[it] }!!.toFloat(), 12f, 2f)
        } finally {
            DesktopSpectrum.active = false
        }
        assertFalse(DesktopSpectrum.read(FloatArray(24)))
    }
}
