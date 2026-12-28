package com.music.bitchord.ui.components

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MotionPaceTest {
    private fun fps(nanos: Long) = 1_000_000_000.0 / nanos

    @Test
    fun aSixtyHertzScreenKeepsEveryFrameOfRealMovement() {
        assertEquals(0L, MotionPace.of(60, 60).machineNanos)
        assertEquals(30.0, fps(MotionPace.of(60, 60).decorNanos), 0.1)
    }

    @Test
    fun aFastScreenIsHeldNearSixtyInWholeFrames() {
        listOf(120 to 60.0, 144 to 72.0, 165 to 55.0, 240 to 60.0).forEach { (hz, expected) ->
            val pace = MotionPace.of(hz, 60)
            assertEquals(expected, fps(pace.machineNanos), 0.1, "$hz Hz")
            assertEquals(2 * pace.machineNanos, pace.decorNanos, "the beats line up at $hz Hz")
        }
    }

    @Test
    fun anUnknownRefreshRateCountsAsSixty() {
        assertEquals(MotionPace.of(60, 60), MotionPace.of(0, 60))
        assertEquals(MotionPace.of(60, 60), MotionPace.of(-1, 60))
    }

    @Test
    fun theNextBeatIsAlwaysAheadAndOnTheGrid() {
        val period = 18_000_000L
        listOf(0L, 1L, 5_000_000L, 17_999_999L, 18_000_000L, -4_000_000L).forEach { now ->
            val beat = beatAfter(now, period)
            assertTrue(beat - now in 1..period)
            assertEquals(0L, Math.floorMod(beat, period))
        }
    }

    @Test
    fun countedFramesAreEvenOnEveryScreen() {
        listOf(60 to 1, 90 to 1, 120 to 2, 144 to 2).forEach { (hz, every) ->
            val frame = 1_000_000_000L / hz
            var last = 0L
            // The time a frame says is that of the screen itself, and hardly strays.
            val drawn = (1..240).filter { n -> val now = n * frame + (n % 3 - 1) * frame / 25; frameIsDue(last, now, 16_666_667L).also { if (it) last = now } }
            assertEquals(setOf(every), drawn.zipWithNext { a, b -> b - a }.toSet(), "$hz Hz")
        }
    }

    @Test
    fun loopsOfOnePaceKeepItsRate() = runBlocking {
        val period = 20_000_000L
        val counts = List(3) { async(Dispatchers.Default) { var n = 0; withTimeoutOrNull(1_000) { while (true) { awaitBeat(period); n++ } }; n } }.awaitAll()
        // 50 at best; a busy test machine wakes late now and then, but never early.
        counts.forEach { assertTrue(it in 20..51, "$it beats in a second") }
    }
}
