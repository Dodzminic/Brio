package com.music.bitchord.desktop

import kotlin.math.PI
import kotlin.math.cos

/**
 * Keeps the waveform continuous where Brio itself cuts it: where a better copy of a song takes
 * over, where the output starts again after a seek, and where it is about to stop. A step in
 * the waveform is heard as a click or a pop; these remove the step without touching the music on
 * either side of a few milliseconds.
 */
internal object DesktopDeclick {
    /** How long a join takes: short enough to be inaudible, long enough to hide the step. */
    const val JOIN_MS = 6

    /** Silence after a stop, at least, so a device that replays its buffer replays nothing. */
    const val MIN_PAD_MS = 40
    const val MAX_PAD_MS = 120

    fun frames(ms: Int, sampleRate: Int): Int = (sampleRate.toLong() * ms / 1000).toInt().coerceAtLeast(1)

    /**
     * Adds [offset] to the start of a stream, fading it out over [frames] frames with a raised
     * cosine, so the stream begins where the previous one left off and is untouched after.
     * [done] frames of the join were applied to earlier blocks. Returns how many frames it
     * applied to this block.
     */
    fun join(samples: FloatArray, count: Int, channels: Int, offset: FloatArray, frames: Int, done: Int): Int {
        if (channels <= 0) return 0
        val blockFrames = count / channels
        val todo = minOf(blockFrames, frames - done).coerceAtLeast(0)
        for (frame in 0 until todo) {
            val weight = 0.5f * (1f + cos(PI * (done + frame) / frames).toFloat())
            for (channel in 0 until channels) {
                samples[frame * channels + channel] += offset[channel] * weight
            }
        }
        return todo
    }

    /**
     * What to play before a stop: [rampFrames] falling from [from] to zero, then [padFrames] of
     * silence. Written after the music, so it alters none of it.
     */
    fun tail(from: FloatArray, channels: Int, rampFrames: Int, padFrames: Int): FloatArray {
        val out = FloatArray((rampFrames + padFrames) * channels)
        for (frame in 0 until rampFrames) {
            val weight = 0.5f * (1f + cos(PI * (frame + 1) / rampFrames).toFloat())
            for (channel in 0 until channels) out[frame * channels + channel] = from[channel] * weight
        }
        return out
    }
}
