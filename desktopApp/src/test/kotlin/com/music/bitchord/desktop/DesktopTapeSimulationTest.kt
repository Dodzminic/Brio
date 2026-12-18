package com.music.bitchord.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DesktopTapeSimulationTest {
    private val tape = DesktopTapeSimulation()
    private val duration = 240_000L

    @Test
    fun conservesTapeAreaAcrossTheTrack() {
        val first = tape.radii(0f, duration)
        val last = tape.radii(1f, duration)
        assertEquals(first.supply, last.takeUp, 0.00001)
        assertEquals(first.takeUp, last.supply, 0.00001)
        val area = first.supply * first.supply + first.takeUp * first.takeUp
        for (i in 0..100) {
            val pack = tape.radii(i / 100f, duration)
            assertEquals(area, pack.supply * pack.supply + pack.takeUp * pack.takeUp, 0.001)
        }
    }

    @Test
    fun emptyHubTurnsFasterAndRewindReversesBothHubs() {
        val start = tape.rotationDelta(0f, 0.01f, duration)
        val end = tape.rotationDelta(0.99f, 1f, duration)
        assertTrue(start.takeUp > start.supply && start.supply > 0)
        assertTrue(end.supply > end.takeUp && end.takeUp > 0)
        val rewind = tape.rotationDelta(0.01f, 0f, duration)
        assertEquals(-start.supply, rewind.supply, 0.00001)
        assertEquals(-start.takeUp, rewind.takeUp, 0.00001)
    }

    @Test
    fun invalidDurationsAndProgressStaySafe() {
        val zero = tape.radii(0f, duration)
        assertEquals(zero, tape.radii(Float.NaN, duration))
        assertEquals(zero, tape.radii(0.7f, 0))
        assertEquals(zero, tape.radii(-1f, duration))
        assertEquals(TapeRotation(0.0, 0.0), tape.rotationDelta(0f, 1f, -1))
        assertEquals(tape.radii(1f, duration), tape.radii(2f, duration))
    }

    @Test
    fun reelMotionStopsWithoutNewPlaybackPositionAndReversesOnSeek() {
        val motion = TapeReelMotion(tape, 0.5f)
        repeat(30) {
            assertEquals(TapeRotation(0.0, 0.0), motion.sample(0.5f, duration, 1.0 / 60))
        }
        val forward = motion.sample(0.501f, duration, 1.0 / 60)
        assertTrue(forward.supply > 0 && forward.takeUp > 0)
        repeat(30) { motion.sample(0.501f, duration, 1.0 / 60) }
        val stopped = motion.sample(0.501f, duration, 1.0 / 60)
        assertEquals(stopped, motion.sample(0.501f, duration, 1.0 / 60))
        val rewind = motion.sample(0.49f, duration, 1.0 / 60)
        assertTrue(rewind.supply < stopped.supply && rewind.takeUp < stopped.takeUp)
    }

    @Test
    fun rebasingAPredictedPositionDoesNotUnwindTheReels() {
        val motion = TapeReelMotion(tape, 0.5f)
        val forward = motion.sample(0.501f, duration, 1.0 / 60)
        motion.rebase(0.5f, duration)
        val coast = motion.sample(0.5f, duration, 1.0 / 60)
        assertTrue(coast.supply >= forward.supply && coast.takeUp >= forward.takeUp)
        repeat(30) { motion.sample(0.5f, duration, 1.0 / 60) }
        val stopped = motion.sample(0.5f, duration, 1.0 / 60)
        assertEquals(stopped, motion.sample(0.5f, duration, 1.0 / 60))
    }
}
