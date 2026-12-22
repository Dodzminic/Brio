package com.music.bitchord.desktop

import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** A power-of-two Fourier transform, in place on separate real and imaginary parts. */
internal class DesktopFft(val size: Int) {
    private val cosines = FloatArray(size / 2) { cos(2 * PI * it / size).toFloat() }
    private val sines = FloatArray(size / 2) { sin(2 * PI * it / size).toFloat() }
    private val swap: IntArray

    init {
        require(size >= 2 && size and (size - 1) == 0)
        val bits = Integer.numberOfTrailingZeros(size)
        swap = IntArray(size) { Integer.reverse(it) ushr (32 - bits) }
    }

    /** Backwards is the forward transform with the parts exchanged, and is not scaled by the size. */
    fun transform(re: FloatArray, im: FloatArray, inverse: Boolean = false) {
        if (inverse) return transform(im, re)
        for (i in 0 until size) {
            val j = swap[i]
            if (j > i) {
                val r = re[i]; re[i] = re[j]; re[j] = r
                val m = im[i]; im[i] = im[j]; im[j] = m
            }
        }
        var half = 1
        while (half < size) {
            val step = size / (half * 2)
            var start = 0
            while (start < size) {
                for (k in 0 until half) {
                    val c = cosines[k * step]
                    val s = sines[k * step]
                    val a = start + k
                    val b = a + half
                    val r = re[b] * c + im[b] * s
                    val m = im[b] * c - re[b] * s
                    re[b] = re[a] - r
                    im[b] = im[a] - m
                    re[a] += r
                    im[a] += m
                }
                start += half * 2
            }
            half *= 2
        }
    }
}

/**
 * An impulse response: the recorded answer of a room, a headphone correction or a filter, which the
 * music is played through. Read from a sound file; the file itself is never changed.
 */
internal class ImpulseResponse(
    val name: String,
    val sampleRate: Int,
    /** One for both sides, or left and right. */
    val channels: List<FloatArray>,
) {
    val seconds: Double get() = channels.first().size.toDouble() / sampleRate

    /** How late the main hit sits in the file: a delay every sound played through it gets. */
    val delayMs: Double
        get() = channels.maxOf { c -> c.indices.maxBy { abs(c[it]) } } * 1000.0 / sampleRate

    /** The response cut into blocks and transformed, for music at [rate]. */
    class Prepared(val rate: Int, val block: Int, val head: List<FloatArray>, val re: List<Array<FloatArray>>, val im: List<Array<FloatArray>>)

    private val ready = ConcurrentHashMap<Int, Prepared>()
    private val preparing = ConcurrentHashMap.newKeySet<Int>()

    /** The response for [rate], or null while it is being worked out on another thread. */
    fun at(rate: Int): Prepared? = ready[rate] ?: run {
        if (preparing.add(rate)) {
            Thread({ runCatching { prepareNow(rate) }.onFailure { DesktopTrackLog.log("impulse response failed: ${it.message}") } }, "impulse-response")
                .apply { isDaemon = true; priority = Thread.NORM_PRIORITY - 1 }.start()
        }
        null
    }

    fun prepareNow(rate: Int): Prepared = ready.getOrPut(rate) {
        val taps = channels.map { resample(it, sampleRate, rate) }
        val block = if (rate <= 50_000) 512 else if (rate <= 100_000) 1024 else 2048
        val level = levelFor(taps)
        taps.forEach { t -> for (i in t.indices) t[i] *= level }
        val fft = DesktopFft(block * 2)
        val parts = max(0, ceil((taps.maxOf { it.size } - block).toDouble() / block).toInt())
        val re = taps.map { Array(parts) { FloatArray(block * 2) } }
        val im = taps.map { Array(parts) { FloatArray(block * 2) } }
        taps.forEachIndexed { c, t ->
            for (p in 0 until parts) {
                val from = (p + 1) * block
                if (from < t.size) t.copyInto(re[c][p], 0, from, min(t.size, from + block))
                fft.transform(re[c][p], im[c][p])
            }
        }
        Prepared(rate, block, taps.map { it.copyOf(block) }, re, im)
    }

    /** Never above 1: a response that would lift some frequency past full scale is turned down to fit. */
    private fun levelFor(taps: List<FloatArray>): Float {
        val size = Integer.highestOneBit(max(2, taps.maxOf { it.size } * 2 - 1)) * 2
        val fft = DesktopFft(size)
        var loudest = 0f
        for (t in taps) {
            val re = t.copyOf(size)
            val im = FloatArray(size)
            fft.transform(re, im)
            for (i in 0..size / 2) loudest = max(loudest, sqrt(re[i] * re[i] + im[i] * im[i]))
        }
        return if (loudest > 1f) 1f / loudest else 1f
    }

    companion object {
        const val MAX_SECONDS = 3.0
        private const val MAX_BYTES = 64L shl 20

        /** Reads one with the player's own decoder. Not for the UI or audio thread. */
        fun read(file: Path): Result<ImpulseResponse> = runCatching {
            require(Files.size(file) <= MAX_BYTES) { "The file is too big to be an impulse response" }
            val decoder = DesktopAudioDecoder()
            try {
                decoder.open(file.toString(), requested = DesktopPcmFormat(48_000, 2, bytesPerSample = 4, isFloat = true)).getOrThrow()
                val source = decoder.measuredFormat?.channels ?: 2
                require(source <= 2) { "It has $source channels. Brio plays mono and stereo impulse responses" }
                val rate = decoder.outputFormat.sampleRate
                val limit = (MAX_SECONDS * rate).toInt()
                val left = FloatArray(limit)
                val right = FloatArray(limit)
                var n = 0
                while (true) {
                    val block = decoder.readSamples() ?: break
                    for (i in 0 until decoder.sampleCount / 2) {
                        require(n < limit) { "It is longer than ${MAX_SECONDS.toInt()} seconds" }
                        left[n] = block[i * 2]
                        right[n++] = block[i * 2 + 1]
                    }
                }
                val end = (0 until n).lastOrNull { abs(left[it]) > 1e-7f || abs(right[it]) > 1e-7f }
                requireNotNull(end) { "It is silent" }
                val l = left.copyOf(end + 1)
                ImpulseResponse(file.fileName.toString(), rate, if (source == 1) listOf(l) else listOf(l, right.copyOf(end + 1)))
            } finally {
                decoder.close()
            }
        }

        /** Band-limited resampling, scaled so the filter it describes keeps its level. */
        internal fun resample(taps: FloatArray, from: Int, to: Int): FloatArray {
            if (from == to) return taps.copyOf()
            val ratio = to.toDouble() / from
            val cut = min(1.0, ratio)
            val reach = 32 / cut
            return FloatArray(ceil(taps.size * ratio).toInt()) { n ->
                val centre = n / ratio
                var sum = 0.0
                for (i in max(0, ceil(centre - reach).toInt())..min(taps.lastIndex, (centre + reach).toInt())) {
                    val t = (i - centre) * cut
                    val sinc = if (abs(t) < 1e-9) 1.0 else sin(PI * t) / (PI * t)
                    sum += taps[i] * sinc * (0.5 + 0.5 * cos(PI * (i - centre) / reach))
                }
                (sum * cut / ratio).toFloat()
            }
        }
    }
}

/**
 * Plays music through an [ImpulseResponse] without adding any delay of its own: the first stretch of
 * the response is worked out sample by sample, and the rest a block at a time by Fourier transform.
 */
internal class DesktopConvolver {
    private var playing: ImpulseResponse.Prepared? = null
    private var channels = 0
    private var sampleRate = 0
    private var wet = 0f
    private var fft = DesktopFft(2)

    /** Input blocks already transformed, newest at [newest]; one ring for each side. */
    private var pastRe = emptyArray<Array<FloatArray>>()
    private var pastIm = emptyArray<Array<FloatArray>>()
    private var newest = 0
    private var filled = 0

    /** The block before this one and this one, for each side. */
    private var input = emptyArray<FloatArray>()
    /** What earlier blocks still have to say in this one. */
    private var tail = emptyArray<FloatArray>()
    private var direct = FloatArray(0)
    private var sumRe = FloatArray(0)
    private var sumIm = FloatArray(0)

    fun configure(channels: Int, sampleRate: Int) {
        if (channels == this.channels && sampleRate == this.sampleRate) return
        this.channels = channels
        this.sampleRate = sampleRate
        playing = null
        wet = 0f
    }

    /** Forgets the sound so far, for a seek. */
    fun reset() {
        playing?.let(::load)
    }

    private fun load(p: ImpulseResponse.Prepared) {
        playing = p
        val parts = p.re.first().size
        fft = DesktopFft(p.block * 2)
        pastRe = Array(2) { Array(parts) { FloatArray(p.block * 2) } }
        pastIm = Array(2) { Array(parts) { FloatArray(p.block * 2) } }
        input = Array(2) { FloatArray(p.block * 2) }
        tail = Array(2) { FloatArray(p.block) }
        direct = FloatArray(p.block)
        sumRe = FloatArray(p.block * 2)
        sumIm = FloatArray(p.block * 2)
        newest = 0
        filled = 0
    }

    /** Filters [count] interleaved stereo samples of [block] in place; [wanted] null fades out of use. */
    fun process(block: FloatArray, count: Int, wanted: ImpulseResponse?) {
        if (channels != 2 || sampleRate == 0 || (wanted == null && wet == 0f)) return
        val next = wanted?.at(sampleRate)
        if (next != null && next !== playing && wet == 0f) load(next)
        val p = playing ?: return
        val rising = next === p
        val step = 1f / (sampleRate * FADE_SECONDS)
        var frame = 0
        val frames = count / 2
        while (frame < frames) {
            val n = min(frames - frame, p.block - filled)
            var after = wet
            for (side in 0..1) {
                val x = input[side]
                for (i in 0 until n) x[p.block + filled + i] = block[(frame + i) * 2 + side]
                val taps = p.head[min(side, p.head.lastIndex)]
                direct.fill(0f, 0, n)
                // By tap rather than by sample, which the JIT turns into vector code.
                for (t in taps.indices) {
                    val h = taps[t]
                    if (h == 0f) continue
                    val from = p.block + filled - t
                    for (i in 0 until n) direct[i] += h * x[from + i]
                }
                after = wet
                for (i in 0 until n) {
                    after = if (rising) min(1f, after + step) else max(0f, after - step)
                    val at = (frame + i) * 2 + side
                    block[at] += after * (direct[i] + tail[side][filled + i] - block[at])
                }
            }
            wet = after
            filled += n
            frame += n
            if (filled == p.block) turn(p)
        }
    }

    /** A block is full: transform it, and work out what all blocks so far add to the next one. */
    private fun turn(p: ImpulseResponse.Prepared) {
        val parts = p.re.first().size
        filled = 0
        if (parts > 0) newest = (newest + 1) % parts
        for (side in 0..1) {
            val x = input[side]
            if (parts > 0) {
                val re = pastRe[side][newest]
                val im = pastIm[side][newest]
                x.copyInto(re)
                im.fill(0f)
                fft.transform(re, im)
                sumRe.fill(0f)
                sumIm.fill(0f)
                val c = min(side, p.re.lastIndex)
                for (part in 0 until parts) {
                    val at = Math.floorMod(newest - part, parts)
                    addProduct(pastRe[side][at], pastIm[side][at], p.re[c][part], p.im[c][part])
                }
                for (i in 1 until p.block) {
                    sumRe[fft.size - i] = sumRe[i]
                    sumIm[fft.size - i] = -sumIm[i]
                }
                fft.transform(sumRe, sumIm, inverse = true)
                val scale = 1f / fft.size
                for (i in 0 until p.block) tail[side][i] = sumRe[p.block + i] * scale
            }
            x.copyInto(x, 0, p.block, p.block * 2)
        }
    }

    private fun addProduct(aRe: FloatArray, aIm: FloatArray, bRe: FloatArray, bIm: FloatArray) {
        val re = sumRe
        val im = sumIm
        // Up to the middle only: the music is real, so the rest is the same numbers mirrored.
        val end = re.size / 2 + 1
        for (i in 0 until end) re[i] += aRe[i] * bRe[i] - aIm[i] * bIm[i]
        for (i in 0 until end) im[i] += aRe[i] * bIm[i] + aIm[i] * bRe[i]
    }

    private companion object {
        const val FADE_SECONDS = 0.03f
    }
}
