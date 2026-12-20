package com.music.bitchord.desktop

import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DesktopAnalogSkinsTest {
    @Test
    fun unknownOrMissingSkinsFallBackToTheDefaults() {
        assertEquals(CassetteSkin.TRANSPARENT, DesktopAnalogSkins.parse("", CassetteSkin.TRANSPARENT))
        assertEquals(CassetteSkin.TRANSPARENT, DesktopAnalogSkins.parse("BOOMBOX", CassetteSkin.TRANSPARENT))
        assertEquals(CassetteSkin.DECK, DesktopAnalogSkins.parse("DECK", CassetteSkin.TRANSPARENT))
        assertEquals(ReelSkin.MASTER_DECK, DesktopAnalogSkins.parse("MASTER_DECK", ReelSkin.CLEAR))
    }

    @Test
    fun silenceRestsTheNeedleAndTheScaleEndsAreItsStops() {
        assertEquals(0f, VuBallistics.position(0f))
        assertEquals(0f, VuBallistics.travel(-40.0))
        assertEquals(1f, VuBallistics.travel(10.0))
    }

    @Test
    fun zeroVuIsMinusEighteenDbfsRms() {
        val rms = 10.0.pow(VuBallistics.REFERENCE_DBFS / 20)
        val atReference = VuBallistics.position((rms * rms).toFloat())
        assertEquals(VuBallistics.travel(0.0), atReference, 1e-4f)
        // On a voltage-linear scale 0 VU sits well right of centre.
        assertTrue(atReference in 0.6f..0.75f)
    }

    @Test
    fun theNeedleSettlesInAboutThreeHundredMillisecondsWithASmallOvershoot() {
        var state = NeedleState(0f, 0f)
        var highest = 0f
        repeat(18) {
            state = VuBallistics.swing(state, 0.8f, 1.0 / 60)
            highest = maxOf(highest, state.position)
        }
        assertTrue(state.position in 0.78f..0.82f, "needle at ${state.position} after 300 ms")
        repeat(30) {
            state = VuBallistics.swing(state, 0.8f, 1.0 / 60)
            highest = maxOf(highest, state.position)
        }
        assertTrue(highest > 0.8f && highest < 0.8f * 1.03f, "overshoot peaked at $highest")
        assertEquals(state, VuBallistics.swing(state, 0.8f, 0.0))
    }

    @Test
    fun theNeedleStopsAtThePinsAndPeakLightsFade() {
        var state = NeedleState(0f, 0f)
        repeat(60) { state = VuBallistics.swing(state, 5f, 1.0 / 60) }
        assertTrue(state.position <= 1.06f)
        assertEquals(1f, VuBallistics.fadeLight(0.2f, true, 0.1))
        assertTrue(VuBallistics.fadeLight(1f, false, 0.3) < 0.05f)
    }
}
