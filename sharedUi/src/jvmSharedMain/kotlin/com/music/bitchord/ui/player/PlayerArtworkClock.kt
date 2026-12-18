package com.music.bitchord.ui.player

import com.music.bitchord.playback.PlaybackPosition
import kotlin.math.abs
import kotlin.math.roundToLong

/** A frame position for mechanical artwork. Rebasing changes its reference without winding tape. */
data class ArtworkClockSample(val fraction: Float, val rebase: Boolean = false)

/**
 * Smooth visual motion between the same timestamped audio readings that steer lyrics.
 * Seeking uses the scrubber's immediate preview. A paused, buffering or stale playhead
 * cannot keep the mechanism advancing indefinitely.
 */
class PlayerArtworkClock(private val position: PlaybackPosition) {
    private val clock = LyricClock(position.positionMs)
    private var advancing = false
    private var lastSeek = position.seeks

    fun sample(shown: Float, durationMs: Long, playing: Boolean, nowNanos: Long): ArtworkClockSample {
        val fraction = if (durationMs > 0 && shown.isFinite()) shown.coerceIn(0f, 1f) else 0f
        val shownMs = (fraction.toDouble() * durationMs.coerceAtLeast(0)).roundToLong()
        val nowMs = nowNanos / 1_000_000.0
        val seek = position.seeks
        val seeking = abs(shownMs - position.positionMs) > 2L
        val seekChanged = seek != lastSeek
        lastSeek = seek
        val sampledAt = position.sampledAtNanos
        val fresh = sampledAt > 0L && nowNanos - sampledAt <= MAX_SAMPLE_AGE_NANOS
        if (durationMs <= 0L || seeking || !playing || !position.advancing || !fresh || seekChanged) {
            val rebase = advancing && !seeking && !seekChanged
            clock.hold(shownMs, nowMs, seek.toLong())
            advancing = false
            return ArtworkClockSample(fraction, rebase)
        }

        val reading = LyricClockReading(position.positionMs, sampledAt / 1_000_000.0, seek.toLong(), true)
        val visualMs = clock.frame(nowMs, reading).coerceIn(0L, durationMs)
        advancing = true
        return ArtworkClockSample((visualMs.toDouble() / durationMs).toFloat())
    }

    fun reset(shown: Float, durationMs: Long, nowNanos: Long) {
        val fraction = if (durationMs > 0 && shown.isFinite()) shown.coerceIn(0f, 1f) else 0f
        lastSeek = position.seeks
        advancing = false
        clock.hold((fraction.toDouble() * durationMs.coerceAtLeast(0)).roundToLong(),
            nowNanos / 1_000_000.0, lastSeek.toLong())
    }
}

// Desktop publishes every 250 ms. Allow a delayed reading, but stop predicting after half a second.
private const val MAX_SAMPLE_AGE_NANOS = 500_000_000L
