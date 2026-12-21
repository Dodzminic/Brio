package com.music.bitchord.desktop

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Synthetic PCM around the places Brio cuts the waveform itself: a better copy joining mid-song,
 * and a stop. A click is a sample-to-sample jump far larger than the music's own.
 */
class DesktopDeclickTest {
    private val rate = 48_000
    private val channels = 2

    /** A stereo 1 kHz tone at 0.8, starting [phaseMs] into its cycle. */
    private fun tone(frames: Int, phaseMs: Double): FloatArray = FloatArray(frames * channels) { index ->
        val t = (index / channels) / rate.toDouble() + phaseMs / 1000.0
        (0.8 * sin(2 * PI * 1000 * t)).toFloat()
    }

    private fun maxStep(samples: FloatArray, from: FloatArray): Float {
        var worst = 0f
        var previous = from.copyOf()
        for (frame in 0 until samples.size / channels) {
            for (channel in 0 until channels) {
                val value = samples[frame * channels + channel]
                worst = maxOf(worst, abs(value - previous[channel]))
                previous[channel] = value
            }
        }
        return worst
    }

    /** The tone's own largest step: 0.8 × 2π × 1000 / 48000 ≈ 0.105. */
    private val naturalStep = (0.8 * 2 * PI * 1000 / 48_000).toFloat()

    @Test
    fun aMisalignedCopyJoinsWithoutAStep() {
        // The old copy ends a quarter cycle away from where the new one begins: the worst case.
        val old = tone(480, 0.0)
        val last = old.copyOfRange(old.size - channels, old.size)
        val raw = tone(2_000, 0.25 + 480.0 / rate * 1000)
        assertTrue(maxStep(raw, last) > 0.5f, "the fixture must contain a click to remove")

        val joined = raw.copyOf()
        val frames = DesktopDeclick.frames(DesktopDeclick.JOIN_MS, rate)
        val offset = FloatArray(channels) { last[it] - joined[it] }
        DesktopDeclick.join(joined, joined.size, channels, offset, frames, 0)

        assertTrue(maxStep(joined, last) < naturalStep * 2.5f, "worst step ${maxStep(joined, last)}")
        // Past the join the music is untouched.
        for (index in frames * channels until joined.size) assertEquals(raw[index], joined[index])
    }

    @Test
    fun aJoinSplitAcrossBlocksMatchesOneBlock() {
        val raw = tone(1_000, 0.3)
        val offset = floatArrayOf(0.6f, -0.4f)
        val frames = DesktopDeclick.frames(DesktopDeclick.JOIN_MS, rate)
        val whole = raw.copyOf().also { DesktopDeclick.join(it, it.size, channels, offset, frames, 0) }

        val pieces = raw.copyOf()
        var done = 0
        var at = 0
        while (at < pieces.size) {
            val block = pieces.copyOfRange(at, minOf(pieces.size, at + 100 * channels))
            done += DesktopDeclick.join(block, block.size, channels, offset, frames, done)
            block.copyInto(pieces, at)
            at += block.size
        }
        assertTrue(whole.contentEquals(pieces))
    }

    @Test
    fun aStopFallsToSilenceAndLeavesTheDeviceSilentBehindIt() {
        val from = floatArrayOf(0.9f, -0.7f)
        val ramp = DesktopDeclick.frames(DesktopDeclick.JOIN_MS, rate)
        val pad = DesktopDeclick.frames(DesktopDeclick.MIN_PAD_MS, rate)
        val tail = DesktopDeclick.tail(from, channels, ramp, pad)

        assertEquals((ramp + pad) * channels, tail.size)
        assertTrue(maxStep(tail, from) < 0.01f, "worst step ${maxStep(tail, from)}")
        // The ramp ends exactly at zero, and everything after it is silence.
        for (index in (ramp - 1) * channels until tail.size) assertEquals(0f, abs(tail[index]), "sample $index")
        assertFalse(tail.any { it.isNaN() || abs(it) > 1f })
    }

    @Test
    fun exclusiveOutputNeverChangesCopyMidSong() {
        assertTrue(DesktopQualityUpgrade.midSongAllowed(QualityUpgrade.AUTOMATIC, exclusive = false))
        assertFalse(DesktopQualityUpgrade.midSongAllowed(QualityUpgrade.AUTOMATIC, exclusive = true))
        QualityUpgrade.entries.filter { it != QualityUpgrade.AUTOMATIC }.forEach {
            assertFalse(DesktopQualityUpgrade.midSongAllowed(it, exclusive = false), it.name)
        }
    }

    @Test
    fun choicesSavedByTheLastVersionCarryOver() {
        assertEquals(QualityUpgrade.AUTOMATIC, DesktopQualityUpgrade.stored(""))
        assertEquals(QualityUpgrade.AUTOMATIC, DesktopQualityUpgrade.stored("AUTOMATIC"))
        assertEquals(QualityUpgrade.WAIT, DesktopQualityUpgrade.stored("WAIT"))
        assertEquals(QualityUpgrade.NEXT_TRACK, DesktopQualityUpgrade.stored("NEXT_TRACK"))
        assertEquals(QualityUpgrade.NEXT_TRACK, DesktopQualityUpgrade.stored("STANDARD"))
    }

    @Test
    fun diagnosticsHideAddressesAndSecrets() {
        val line = "opened https://cdn.example/audio?sig=abc123&id=9 with token=SECRET cookie: SAPISID=xyz"
        val clean = DesktopTrackLog.redact(line)
        assertFalse("abc123" in clean || "SECRET" in clean || "example" in clean || "xyz" in clean, clean)
        assertTrue("opened" in clean)
    }
}
