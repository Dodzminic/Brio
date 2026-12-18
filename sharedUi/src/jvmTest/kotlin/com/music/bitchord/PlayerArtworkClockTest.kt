package com.music.bitchord

import com.music.bitchord.playback.PlaybackPosition
import com.music.bitchord.ui.player.PlayerArtworkClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class PlayerArtworkClockTest {
    private val origin = 1_000_000_000L
    private val duration = 180_000L
    private fun fraction(positionMs: Long) = positionMs.toFloat() / duration

    @Test
    fun artworkAdvancesEveryFrameBetweenQuarterSecondAudioReports() {
        val position = PlaybackPosition()
        val clock = PlayerArtworkClock(position)
        var latestReport = 0L
        var preceding = -1f
        for (frame in 0..300) {
            val elapsed = frame * 1000L / 60L
            val now = origin + elapsed * 1_000_000L
            if (frame % 15 == 0) {
                latestReport = elapsed
                position.report(latestReport, now)
            }
            val sample = clock.sample(fraction(latestReport), duration, true, now)
            assertFalse(sample.rebase)
            assertTrue("Stopped on frame $frame", sample.fraction > preceding)
            assertTrue("Drift on frame $frame", abs(sample.fraction * duration - elapsed) < 50f)
            preceding = sample.fraction
        }
    }

    @Test
    fun staleOrPausedPlaybackRebasesAndStopsInsteadOfRewinding() {
        val position = PlaybackPosition().apply { report(1000L, origin) }
        val clock = PlayerArtworkClock(position)
        clock.sample(fraction(1000), duration, true, origin)
        val advancing = clock.sample(fraction(1000), duration, true, origin + 200_000_000L)
        assertTrue(advancing.fraction > fraction(1000))
        val stopped = clock.sample(fraction(1000), duration, false, origin + 210_000_000L)
        assertTrue(stopped.rebase)
        assertEquals(fraction(1000), stopped.fraction, 0f)
        assertEquals(stopped.fraction, clock.sample(fraction(1000), duration, false,
            origin + 400_000_000L).fraction, 0f)

        position.report(1000L, origin + 500_000_000L)
        clock.sample(fraction(1000), duration, true, origin + 500_000_000L)
        val stale = clock.sample(fraction(1000), duration, true, origin + 1_100_000_000L)
        assertTrue(stale.rebase)
        assertEquals(fraction(1000), stale.fraction, 0f)
    }

    @Test
    fun scrubPreviewAndSeekUseTheirImmediatePositionsInEitherDirection() {
        val position = PlaybackPosition().apply { report(10_000L, origin) }
        val clock = PlayerArtworkClock(position)
        clock.sample(fraction(10_000), duration, true, origin)
        val forward = clock.sample(0.8f, duration, true, origin + 16_000_000L)
        val backward = clock.sample(0.2f, duration, true, origin + 32_000_000L)
        assertEquals(0.8f, forward.fraction, 0f)
        assertEquals(0.2f, backward.fraction, 0f)
        assertFalse(backward.rebase)
        position.seeks++
        position.report(36_000L, origin + 50_000_000L)
        val landed = clock.sample(0.2f, duration, true, origin + 50_000_000L)
        assertEquals(0.2f, landed.fraction, 0f)
        assertFalse(landed.rebase)
    }
}
