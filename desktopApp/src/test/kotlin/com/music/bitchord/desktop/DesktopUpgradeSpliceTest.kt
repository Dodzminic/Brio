package com.music.bitchord.desktop

import kotlin.test.Test
import kotlin.test.assertEquals

/** The arithmetic that lands a quality upgrade on the exact frame; see the engine's spliceIfDue. */
class DesktopUpgradeSpliceTest {

    private val usPerFrame48k = 1_000_000.0 / 48_000

    @Test
    fun `an early cue lets the old copy play exactly up to it`() {
        // 10 ms ahead at 48 kHz is 480 frames, no more and no less.
        assertEquals(480L, framesUntilSplice(nextUs = 5_000_000, spliceUs = 5_010_000, usPerFrame = usPerFrame48k))
    }

    @Test
    fun `a cue the playhead has reached or passed is due now`() {
        assertEquals(0L, framesUntilSplice(5_000_000, 5_000_000, usPerFrame48k))
        assertEquals(0L, framesUntilSplice(5_300_000, 5_000_000, usPerFrame48k))
    }

    @Test
    fun `a late cue drops exactly the audio already heard, across every channel`() {
        // 350 ms late (the repeat heard in the logs) at 44.1 kHz stereo.
        assertEquals(15_435L * 2, samplesToCatchUp(nextUs = 8_873_000 + 350_000, spliceUs = 8_873_000, sampleRate = 44_100, channels = 2))
        // An early or exact cue drops nothing.
        assertEquals(0L, samplesToCatchUp(8_000_000, 8_000_000, 44_100, 2))
        assertEquals(0L, samplesToCatchUp(7_000_000, 8_000_000, 44_100, 2))
    }
}
