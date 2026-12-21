package com.music.bitchord.desktop

import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/** What [DesktopDecodeAhead] reads from: a decoder, or a stand-in for one in tests. */
internal interface DesktopSampleSource {
    /** The next block as interleaved floats, or null at the end. The array may be reused. */
    fun readSamples(): FloatArray?

    /** How much of the array [readSamples] returned is actually this block. */
    val sampleCount: Int

    fun seek(micros: Long): Boolean

    fun close()
}

/**
 * Decodes a track a few seconds ahead of the speakers, on a thread of its own.
 *
 * The audio thread used to call the decoder directly, and the decoder reads straight from the
 * network: a YouTube stream stops for a whole 512 KiB range request every half-minute or so, and a
 * lossless stream waits on its socket whenever the connection hiccups. WASAPI holds only a fifth
 * of a second, so any read slower than that was heard as a gap of a few milliseconds. Here those
 * waits land on this thread while the audio thread plays what was decoded earlier.
 *
 * Only this thread touches [source] once constructed — seeks and the close are handed to it — so
 * the native decoder never sees two threads.
 */
internal class DesktopDecodeAhead(
    private val source: DesktopSampleSource,
    val outputFormat: DesktopPcmFormat,
    val durationUs: Long?,
    val measuredFormat: DesktopStreamFormat?,
    /** How far ahead to decode, in samples across all channels. */
    private val aheadSamples: Int = outputFormat.sampleRate * outputFormat.channels * AHEAD_SECONDS,
    name: String = "BitChord-Decode",
    /** Where [source] already stands, when it was moved before it was handed over. */
    startUs: Long = 0L,
) {

    private val lock = ReentrantLock()
    /** Signalled when there is something for the audio thread to take. */
    private val ready = lock.newCondition()
    /** Signalled when the worker has room, a seek, or a close to act on. */
    private val wake = lock.newCondition()

    private val queue = ArrayDeque<FloatArray>()
    private var queuedSamples = 0
    private var ended = false
    private var closed = false
    private var pendingSeekUs: Long? = null
    /** Bumped by every seek, so a block decoded before it is never played after it. */
    private var generation = 0
    /** Whether a block has been handed out since the last seek; a wait before the first is a load. */
    private var started = false
    /** Where the last seek went, and what has been taken since: together, [positionUs]. */
    private var baseUs = startUs
    private var takenSamples = 0L

    /** How much of the array [readSamples] returned is actually this block. */
    var sampleCount: Int = 0
        private set

    /** How much must be back after running dry mid-play before [readable] says go again. */
    private val rebufferSamples = minOf(
        aheadSamples,
        outputFormat.sampleRate * outputFormat.channels * REBUFFER_SECONDS,
    )

    /** Ran dry mid-play and is refilling up to [rebufferSamples]; a start or seek never counts. */
    var refilling = false
        get() = lock.withLock { field }
        private set

    /**
     * Whether [readSamples] would return without waiting. After running dry mid-play it stays false
     * until [REBUFFER_SECONDS] are back, so a slow connection gives one clean pause, not a stutter.
     * A track's start and a seek need only the first block.
     */
    fun readable(): Boolean = lock.withLock {
        if (ended || closed) return true
        if (queue.isEmpty() && started) refilling = true
        if (refilling && queuedSamples >= rebufferSamples) refilling = false
        !refilling && queue.isNotEmpty()
    }

    private val worker = Thread(::decodeLoop, name).apply {
        isDaemon = true
        // Above the UI, below the audio thread itself.
        priority = Thread.NORM_PRIORITY + 1
        start()
    }

    /** The next decoded block, waiting for the decoder only if it has fallen behind. */
    fun readSamples(): FloatArray? = lock.withLock {
        if (queue.isEmpty() && !ended && !closed) {
            val waitedFrom = System.nanoTime()
            while (queue.isEmpty() && !ended && !closed) ready.await()
            val waitedMs = (System.nanoTime() - waitedFrom) / 1_000_000
            if (started && waitedMs >= STARVED_LOG_MS) {
                DesktopTrackLog.log("decode-ahead ran dry: the audio thread waited ${waitedMs}ms for the decoder")
            }
        }
        val block = queue.removeFirstOrNull()
        if (block == null) {
            sampleCount = 0
            return null
        }
        queuedSamples -= block.size
        takenSamples += block.size
        started = true
        wake.signal()
        sampleCount = block.size
        block
    }

    /**
     * Waits up to [timeoutMs] for decoded audio without taking any. False when the decoder ended or
     * failed first, or ran out of time — a copy that would play only silence or skip straight on.
     */
    fun awaitAudio(timeoutMs: Long): Boolean = lock.withLock {
        var left = java.util.concurrent.TimeUnit.MILLISECONDS.toNanos(timeoutMs)
        while (queue.isEmpty() && !ended && !closed && left > 0) left = ready.awaitNanos(left)
        queue.isNotEmpty()
    }

    /**
     * Waits up to [timeoutMs] for the whole decode-ahead window to fill. Filling [AHEAD_SECONDS] of
     * audio within that many seconds means the stream arrives at least as fast as it plays.
     */
    fun awaitFilled(timeoutMs: Long): Boolean = lock.withLock {
        var left = java.util.concurrent.TimeUnit.MILLISECONDS.toNanos(timeoutMs)
        while (queuedSamples < aheadSamples && !ended && !closed && left > 0) left = ready.awaitNanos(left)
        queuedSamples >= aheadSamples || ended
    }

    /** Samples (across all channels) decoded and waiting, without taking any. */
    fun queued(): Int = lock.withLock { queuedSamples }

    /** The source time of the next sample [readSamples] will return. */
    fun positionUs(): Long = lock.withLock { positionLocked() }

    private fun positionLocked(): Long =
        baseUs + takenSamples / outputFormat.channels * 1_000_000L / outputFormat.sampleRate

    /**
     * A mono copy of [fromUs] until [untilUs], taking nothing from the queue. Null unless all of it
     * is decoded and waiting.
     */
    fun window(fromUs: Long, untilUs: Long): FloatArray? = lock.withLock {
        val channels = outputFormat.channels
        val headUs = positionLocked()
        var skip = ((fromUs - headUs) * outputFormat.sampleRate / 1_000_000L).toInt() * channels
        val mono = FloatArray(((untilUs - fromUs) * outputFormat.sampleRate / 1_000_000L).toInt())
        if (fromUs < headUs || skip + mono.size * channels > queuedSamples) return null
        var at = 0
        for (block in queue) {
            if (skip >= block.size) {
                skip -= block.size
                continue
            }
            var index = skip
            skip = 0
            while (index < block.size && at < mono.size) {
                var sum = 0f
                for (channel in 0 until channels) sum += block[index + channel]
                mono[at++] = sum / channels
                index += channels
            }
            if (at == mono.size) break
        }
        mono
    }

    /**
     * Throws away the next [samples] (across all channels) without a network seek, waiting for the
     * decoder only if it has not got that far yet. Returns how many were dropped: fewer at the end.
     */
    fun skip(samples: Long): Long = lock.withLock {
        var left = samples
        while (left > 0) {
            while (queue.isEmpty() && !ended && !closed) ready.await()
            val head = queue.removeFirstOrNull() ?: break
            if (head.size <= left) {
                left -= head.size
                queuedSamples -= head.size
            } else {
                queue.addFirst(head.copyOfRange(left.toInt(), head.size))
                queuedSamples -= left.toInt()
                left = 0
            }
            wake.signal()
        }
        takenSamples += samples - left
        samples - left
    }

    /** Moves to [micros]; whatever was decoded ahead of the old position is thrown away. */
    fun seek(micros: Long): Boolean {
        lock.withLock {
            generation++
            queue.clear()
            queuedSamples = 0
            ended = false
            started = false
            refilling = false
            pendingSeekUs = micros
            baseUs = micros
            takenSamples = 0L
            wake.signal()
        }
        return true
    }

    /** Stops decoding; the decoder itself is closed by the worker, once any read in flight returns. */
    fun close() {
        lock.withLock {
            closed = true
            queue.clear()
            queuedSamples = 0
            wake.signal()
            ready.signalAll()
        }
    }

    private fun decodeLoop() {
        try {
            while (true) {
                var seekTo: Long? = null
                val decodingFor = lock.withLock {
                    while (!closed && pendingSeekUs == null && (ended || queuedSamples >= aheadSamples)) {
                        wake.await()
                    }
                    if (closed) return
                    seekTo = pendingSeekUs
                    pendingSeekUs = null
                    generation
                }
                val micros = seekTo
                if (micros != null) {
                    if (!source.seek(micros)) DesktopTrackLog.log("decode-ahead: seek to ${micros / 1_000}ms failed")
                    continue
                }

                val decoded = try {
                    source.readSamples()?.copyOf(source.sampleCount)
                } catch (failure: Exception) {
                    DesktopTrackLog.log("decode-ahead: decoder failed, ending the track: ${failure.message}")
                    null
                }
                lock.withLock {
                    // A seek came in while this block was being read; it belongs to the old position.
                    if (decodingFor != generation) return@withLock
                    // Close came in while this block was being read. Committing it would leave the
                    // queue non-empty after close, and the caller's very next readSamples() — which
                    // the contract says is null — would return this block instead. Seen on Windows
                    // CI, where scheduling lets the caller's close win this race consistently;
                    // Linux's timing hides it. The block dies with the closed reader.
                    if (closed) return@withLock
                    if (decoded == null) {
                        ended = true
                    } else if (decoded.isNotEmpty()) {
                        queue.addLast(decoded)
                        queuedSamples += decoded.size
                    }
                    ready.signalAll()
                }
            }
        } catch (_: InterruptedException) {
            // Closing the app; the decoder goes with the process.
        } finally {
            runCatching { source.close() }
        }
    }

    internal companion object {
        /** Long enough to ride out a slow range request or a reconnect. */
        const val AHEAD_SECONDS = 8

        /** Refilled after running dry before playing on. */
        const val REBUFFER_SECONDS = 2

        /** Waits shorter than this are ordinary scheduling, not a network stall worth logging. */
        const val STARVED_LOG_MS = 20L
    }
}
