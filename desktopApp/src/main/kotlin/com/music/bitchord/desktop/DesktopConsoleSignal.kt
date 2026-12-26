package com.music.bitchord.desktop

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow

/**
 * One place in the engine where the console listens in. It copies samples and changes none, and costs nothing while
 * no console is on screen.
 *
 * shortcut: measured when a block is made, a buffer's length ahead of what is heard, as every meter in Brio is.
 */
internal class SignalTap {
    /** What has come by since the last reading. A peak is a sample's own size, 1 being full scale. */
    class Reading(
        val left: FloatArray, val right: FloatArray, val sampleRate: Int, val stereo: Boolean,
        val peakLeft: Float, val peakRight: Float, val squareLeft: Double, val squareRight: Double, val atFullScale: Long,
        /** Frames that came by since the last reading; the audio thread works in blocks, so often none. */
        val fresh: Int,
    ) {
        /** The same with only the newest [size] samples. */
        fun newest(size: Int) = if (size >= left.size) this else Reading(
            left.copyOfRange(left.size - size, left.size), right.copyOfRange(right.size - size, right.size), sampleRate, stereo, peakLeft, peakRight, squareLeft, squareRight, atFullScale, fresh,
        )
    }

    private var users = 0
    @Volatile private var on = false
    private val left = FloatArray(MAX_SIZE)
    private val right = FloatArray(MAX_SIZE)
    private var at = 0
    private var rate = 0
    private var channels = 0
    private var peakLeft = 0f
    private var peakRight = 0f
    private var squareLeft = 0.0
    private var squareRight = 0.0
    private var frames = 0
    private var full = 0L
    private var stamp = 0L

    @Synchronized fun acquire() { users++; on = true }

    @Synchronized fun release() {
        users--
        if (users > 0) return
        on = false
        forget()
    }

    private fun forget() {
        left.fill(0f)
        right.fill(0f)
        peakLeft = 0f; peakRight = 0f; squareLeft = 0.0; squareRight = 0.0; frames = 0; full = 0; stamp = 0
    }

    /** Called on the audio thread with each block. */
    fun feed(samples: FloatArray, count: Int, channels: Int, sampleRate: Int, now: Long = System.nanoTime()) {
        if (!on || count <= 0 || channels <= 0 || sampleRate <= 0) return
        synchronized(this) {
            // Samples of two rates in one window would be a spectrum of neither.
            if (rate != sampleRate) forget()
            rate = sampleRate
            this.channels = channels
            var i = 0
            while (i + channels <= count) {
                val l = samples[i]
                val r = if (channels > 1) samples[i + 1] else l
                left[at] = l
                right[at] = r
                at = (at + 1) % MAX_SIZE
                peakLeft = max(peakLeft, abs(l))
                peakRight = max(peakRight, abs(r))
                squareLeft += l.toDouble() * l
                squareRight += r.toDouble() * r
                if (abs(l) >= 1f || abs(r) >= 1f) full++
                frames++
                i += channels
            }
            stamp = now
        }
    }

    /** The newest [size] samples and what was measured since the last call; null when nothing is coming by. */
    fun read(size: Int, now: Long = System.nanoTime()): Reading? {
        if (!on) return null
        // Made before the lock: the audio thread must never wait for memory.
        return read(FloatArray(size), FloatArray(size), now)
    }

    @Synchronized private fun read(newestLeft: FloatArray, newestRight: FloatArray, now: Long): Reading? {
        if (!on || stamp == 0L || now - stamp > STALE_NS) return null
        val size = newestLeft.size
        val from = (at - size + MAX_SIZE) % MAX_SIZE
        val first = minOf(size, MAX_SIZE - from)
        for ((ring, newest) in arrayOf(left to newestLeft, right to newestRight)) {
            ring.copyInto(newest, 0, from, from + first)
            ring.copyInto(newest, first, 0, size - first)
        }
        val n = max(1, frames)
        return Reading(
            newestLeft, newestRight, rate, channels > 1,
            peakLeft, peakRight, squareLeft / n, squareRight / n, full, frames,
        ).also { peakLeft = 0f; peakRight = 0f; squareLeft = 0.0; squareRight = 0.0; frames = 0; full = 0 }
    }

    companion object {
        const val MAX_SIZE = 16_384
        private const val STALE_NS = 400_000_000L
    }
}

/** Before Brio's own shaping, and after all of it. Both are before Brio's volume, which the sink applies. */
internal object ConsoleSignal {
    val before = SignalTap()
    val after = SignalTap()
}

internal enum class SignalChannel(val label: String) { BOTH("L+R"), LEFT("LEFT"), RIGHT("RIGHT") }
internal enum class SignalAveraging(val label: String, val seconds: Double) { OFF("OFF", 0.0), FAST("FAST", 0.2), SLOW("SLOW", 1.0) }

/** A spectrum in dB on [POINTS] log-spaced frequencies from 20 Hz to 20 kHz; a full-scale sine reads 0. */
internal class SpectrumAnalyser(private val size: Int) {
    private val fft = DesktopFft(size)
    private val window = FloatArray(size) { (0.5 - 0.5 * cos(2 * PI * it / size)).toFloat() }
    private val re = FloatArray(size)
    private val im = FloatArray(size)
    private val bins = DoubleArray(size / 2)
    private val power = DoubleArray(size / 2)
    private var rate = 0
    private var channel: SignalChannel? = null

    fun next(reading: SignalTap.Reading, channel: SignalChannel, averaging: SignalAveraging, dt: Double): FloatArray {
        bins.fill(0.0)
        // Left and right are added as power, so what is in only one of them, or out of phase, still counts.
        if (channel != SignalChannel.RIGHT) add(reading.left, if (channel == SignalChannel.BOTH) 0.5 else 1.0)
        if (channel != SignalChannel.LEFT) add(reading.right, if (channel == SignalChannel.BOTH) 0.5 else 1.0)
        val fresh = rate != reading.sampleRate || this.channel != channel
        rate = reading.sampleRate
        this.channel = channel
        val share = if (fresh || averaging.seconds <= 0) 1.0 else 1 - exp(-dt / averaging.seconds)
        for (b in power.indices) power[b] += (bins[b] - power[b]) * share
        val perBin = rate.toDouble() / size
        return FloatArray(POINTS) { i ->
            val from = hz(i - 0.5) / perBin
            val to = hz(i + 0.5) / perBin
            if (from >= size / 2) return@FloatArray FLOOR_DB
            val first = from.toInt().coerceIn(1, size / 2 - 1)
            // Several points to a bin, low down: between two bins the line goes straight from one to the other.
            if (to - from < 1) {
                val at = (hz(i.toDouble()) / perBin).coerceIn(1.0, size / 2 - 1.0)
                val low = at.toInt()
                val high = (low + 1).coerceAtMost(size / 2 - 1)
                fun db(bin: Int) = 10 * log10(power[bin] + 1e-14)
                return@FloatArray (db(low) + (db(high) - db(low)) * (at - low)).toFloat().coerceAtLeast(FLOOR_DB)
            }
            var most = 0.0
            for (b in first..to.toInt().coerceIn(first, size / 2 - 1)) most = max(most, power[b])
            (10 * log10(most + 1e-14)).toFloat().coerceAtLeast(FLOOR_DB)
        }
    }

    private fun add(samples: FloatArray, share: Double) {
        for (i in 0 until size) re[i] = samples[i] * window[i]
        im.fill(0f)
        fft.transform(re, im)
        val whole = (size / 4.0) * (size / 4.0)
        for (b in bins.indices) bins[b] += (re[b].toDouble() * re[b] + im[b].toDouble() * im[b]) / whole * share
    }

    companion object {
        const val POINTS = 220
        const val FLOOR_DB = -100f
        val SIZES = listOf(2_048, 4_096, 8_192, 16_384)
        fun hz(point: Double) = 20.0 * 1_000.0.pow(point / (POINTS - 1))
    }
}

internal fun dbfs(level: Float): Float = if (level <= 1e-6f) -120f else 20 * log10(level)

/** Peak bars of one tap: they rise at once and fall 20 dB a second, and the highest stays until it is let go. */
internal data class PeakReading(
    val left: Float = -120f, val right: Float = -120f, val heldLeft: Float = -120f, val heldRight: Float = -120f,
    /** Mean squares over about a third of a second. */
    val squareLeft: Double = 0.0, val squareRight: Double = 0.0, val atFullScale: Long = 0,
) {
    val rmsLeft get() = rms(squareLeft)
    val rmsRight get() = rms(squareRight)
    private fun rms(square: Double) = if (square <= 1e-12) -120f else (10 * log10(square)).toFloat()

    /** What is left between the loudest sample held and full scale. */
    val headroomDb: Float? get() = max(heldLeft, heldRight).takeIf { it > -119f }?.let { 0f - it }

    fun next(reading: SignalTap.Reading?, dt: Double, hold: Boolean): PeakReading {
        val fall = (20 * dt).toFloat()
        val l = max(left - fall, reading?.let { dbfs(it.peakLeft) } ?: -120f).coerceAtLeast(-120f)
        val r = max(right - fall, reading?.let { dbfs(it.peakRight) } ?: -120f).coerceAtLeast(-120f)
        // A look between two blocks has nothing new to say; no reading at all is silence.
        fun mean(was: Double, now: Double?) = if (reading == null || now == null) 0.0 else if (reading.fresh == 0) was else if (was == 0.0) now else was + (now - was) * (1 - exp(-reading.fresh / (0.3 * reading.sampleRate)))
        return PeakReading(
            l, r, if (hold) max(heldLeft, l) else l, if (hold) max(heldRight, r) else r,
            mean(squareLeft, reading?.squareLeft), mean(squareRight, reading?.squareRight), atFullScale + (reading?.atFullScale ?: 0),
        )
    }
}
