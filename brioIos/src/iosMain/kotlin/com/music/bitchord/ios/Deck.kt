@file:OptIn(ExperimentalForeignApi::class)

package com.music.bitchord.ios

import com.music.bitchord.looks.BrioCrossfeed
import com.music.bitchord.looks.BrioFilters
import com.music.bitchord.looks.BrioTuning
import com.music.bitchord.playback.EqLayout
import com.music.bitchord.playback.PeakLimiter
import com.music.bitchord.playback.ToneControl
import com.music.bitchord.playback.ToneLevels
import kotlin.concurrent.Volatile
import kotlin.math.abs
import kotlin.math.asinh
import kotlin.math.ln
import kotlin.math.pow
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.autoreleasepool
import kotlinx.cinterop.get
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.set
import kotlinx.cinterop.value
import platform.AVFAudio.AVAudioEngine
import platform.AVFAudio.AVAudioFile
import platform.AVFAudio.AVAudioFormat
import platform.AVFAudio.AVAudioPCMBuffer
import platform.AVFAudio.AVAudioPlayerNode
import platform.AVFAudio.AVAudioPlayerNodeCompletionDataPlayedBack
import platform.AVFAudio.AVAudioUnitEQ
import platform.AVFAudio.AVAudioUnitEQFilterParameters
import platform.AVFAudio.AVAudioUnitEQFilterTypeHighShelf
import platform.AVFAudio.AVAudioUnitEQFilterTypeLowShelf
import platform.AVFAudio.AVAudioUnitEQFilterTypeParametric
import platform.Foundation.NSError
import platform.Foundation.NSURL

/** Apple's own way of failing, as an exception. */
internal class AppleError(message: String) : Exception(message)
internal fun <T> asked(what: String, call: (CPointer<ObjCObjectVar<NSError?>>) -> T): T = memScoped {
    val error = alloc<ObjCObjectVar<NSError?>>()
    val answer = call(error.ptr)
    error.value?.let { throw AppleError("$what: ${it.localizedDescription}") }
    if (answer == false) throw AppleError(what)
    answer
}

/**
 * One song after another through Apple's engine. A file is read in pieces of a tenth of a second, which go through Brio's own
 * parametric filters, crossfeed and limiter (the PC's and Android's, not Apple's) and are put in line half a second ahead.
 * After that Apple's node, its three tone filters and its mixer have them. With nothing switched on a piece is left exactly
 * as the decoder gave it.
 *
 * Where the next song has the same sample rate and channels, its first piece follows the last one of this song without a
 * gap; another format needs the engine to be set up anew, which is heard as a short pause.
 *
 * Everything here is called by one thread only. [later] brings the engine's own callbacks back to it.
 */
internal class Deck(
    private val later: (() -> Unit) -> Unit,
    /** The song ran out and none followed by itself. */
    private val onEnded: (run: Int) -> Unit,
    /** The song asked for by [following] is being heard now. */
    private val onMovedOn: (run: Int, id: String) -> Unit,
    private val onHeard: (FloatArray, Int, Int, Int) -> Unit,
) {
    private class Reel(val id: String, val file: AVAudioFile) {
        val rate = file.processingFormat.sampleRate
        val channels = file.processingFormat.channelCount.toInt()
        val durationMs = if (rate > 0) (file.length * 1000 / rate).toLong() else 0L
        /** Where in the node's own count this song begins, and with which of its frames. */
        var nodeStart = 0L
        var firstFrame = 0L
        fun fits(other: Reel) = rate == other.rate && channels == other.channels
    }

    private val engine = AVAudioEngine()
    private val node = AVAudioPlayerNode()
    private val tone = AVAudioUnitEQ(numberOfBands = 3u)
    private val filters = BrioFilters()
    private val limiter = PeakLimiter()
    private var tuning: BrioTuning? = null
    private var preamp = 1f
    private var preampNow = 1f

    /** Being heard. */
    private var reel: Reel? = null
    /** Being read: the same, or already the one after it. */
    private var reading: Reel? = null
    private var following: Pair<String, NSURL>? = null
    /** In frames of the node: how much is in line already. */
    private var lined = 0L
    private var waiting = 0
    private var listening = false

    /** Whether Brio itself changed the last piece. */
    @Volatile var shaping = false
        private set
    /** The limiter caught a peak in the last piece. */
    @Volatile var limiting = false
        private set
    /** Each start has a number, so the end of one that was cut short is not taken for the end of the one after. */
    @Volatile var run = 0
        private set

    init {
        engine.attachNode(node)
        engine.attachNode(tone)
        tone(ToneLevels.NEUTRAL)
    }

    val engineRuns: Boolean get() = engine.running

    /** Throws when the file cannot be read. Nothing is heard until [play]. */
    fun load(id: String, url: NSURL, atMs: Long = 0) {
        silence()
        following = null
        val next = open(id, url)
        if (reel?.fits(next) != true) {
            engine.stop()
            engine.disconnectNodeOutput(node)
            engine.disconnectNodeOutput(tone)
            engine.connect(node, to = tone, format = next.file.processingFormat)
            engine.connect(tone, to = engine.mainMixerNode, format = next.file.processingFormat)
            filters.configure(next.rate.toInt(), next.channels)
            limiter.configure(next.rate.toInt())
        }
        reel = next
        cue(atMs)
    }

    private fun open(id: String, url: NSURL) = Reel(id, asked("This file cannot be read") { AVAudioFile(forReading = url, error = it) })

    /** What comes after this song. Opened only when this one has been read to its end. */
    fun following(id: String?, url: NSURL?) { following = if (id != null && url != null) id to url else null }

    /** Puts the song in line from [ms] on; play or pause stays as it was only through [play]. */
    fun cue(ms: Long) {
        val reel = reel ?: return
        silence()
        filters.reset()
        limiter.reset()
        preampNow = preamp
        reel.nodeStart = 0
        reel.firstFrame = (ms * reel.rate / 1000).toLong().coerceIn(0, (reel.file.length - 1).coerceAtLeast(0))
        reel.file.framePosition = reel.firstFrame
        reading = reel
        lined = 0
        fill()
    }

    fun play() {
        if (!engine.running) asked("The sound could not be started") { engine.startAndReturnError(it) }
        node.play()
    }

    fun pause() {
        node.pause()
        engine.pause()
    }

    /** Nothing is on: a song is still on its way, or there is none. */
    fun rest() { silence(); engine.pause() }

    private fun silence() {
        run++
        waiting = 0
        reading = null
        node.stop()
    }

    private fun fill() {
        while (waiting < PIECES) if (!autoreleasepool { piece() }) return
    }

    /** Reads, changes and lines up one piece. False when there is no more. */
    private fun piece(): Boolean {
        val from = reading ?: return false
        val mine = run
        val left = from.file.length - from.file.framePosition
        if (left <= 0) return follow(from)
        val most = (from.rate / 10).toInt().coerceAtLeast(1024)
        val buffer = AVAudioPCMBuffer(from.file.processingFormat, frameCapacity = most.toUInt())
        // The last frames of some files are only promised: whatever cannot be read is the end.
        val read = runCatching { asked("This file cannot be read") { from.file.readIntoBuffer(buffer, it) } }.isSuccess
        if (!read || buffer.frameLength == 0u) return follow(from)
        change(buffer, from)
        lined += buffer.frameLength.toLong()
        waiting++
        node.scheduleBuffer(buffer) { later { if (mine == run) { waiting--; runCatching { fill() } } } }
        return true
    }

    /** This song is read to its end: the next one goes in line behind it, or its last sound is waited for. */
    private fun follow(from: Reel): Boolean {
        val mine = run
        val next = following?.let { (id, url) -> runCatching { open(id, url) }.getOrNull() }?.takeIf { it.fits(from) }
        following = null
        reading = null
        val said: () -> Unit = if (next == null) ({ onEnded(mine) }) else {
            next.nodeStart = lined
            reading = next;
            { reel = next; onMovedOn(mine, next.id) }
        }
        // One silent frame tells when the last sound has really been heard.
        val mark = AVAudioPCMBuffer(from.file.processingFormat, frameCapacity = 1u).apply { frameLength = 1u }
        mark.floatChannelData?.let { for (c in 0 until from.channels) it[c]?.set(0, 0f) }
        if (next == null) lined++ else next.nodeStart = ++lined
        node.scheduleBuffer(mark, completionCallbackType = AVAudioPlayerNodeCompletionDataPlayedBack) { _ -> later { if (mine == run) said() } }
        return next != null
    }

    private fun change(buffer: AVAudioPCMBuffer, from: Reel) {
        val sides = buffer.floatChannelData ?: return
        val frames = buffer.frameLength.toInt()
        val channels = from.channels
        if (tuning == null && !filters.isShaping && across == BrioCrossfeed.OFF && preampNow == 1f && preamp == 1f) { shaping = false; limiting = false; return }
        val all = FloatArray(frames * channels)
        for (c in 0 until channels) { val side = sides[c] ?: return; for (i in 0 until frames) all[i * channels + c] = side[i] }
        // Turned down before the filters lift anything, and slowly, so that a new setting never clicks.
        val step = (preamp - preampNow) / frames
        for (i in 0 until frames) { preampNow += step; for (c in 0 until channels) all[i * channels + c] *= preampNow }
        preampNow = preamp
        filters.process(all, all.size)
        var caught = false
        for (i in 0 until frames) {
            var peak = 0f
            for (c in 0 until channels) peak = maxOf(peak, abs(all[i * channels + c]))
            val gain = limiter.gainFor(peak)
            if (gain < 1f) { caught = true; for (c in 0 until channels) all[i * channels + c] *= gain }
        }
        for (c in 0 until channels) { val side = sides[c] ?: return; for (i in 0 until frames) side[i] = all[i * channels + c] }
        shaping = filters.isShaping || preampNow != 1f
        limiting = caught
    }

    private var across = BrioCrossfeed.OFF

    /** Heard half a second later, when the pieces already in line are through. */
    fun shape(wanted: BrioTuning?, crossfeed: BrioCrossfeed) {
        tuning = wanted?.takeUnless { it.idle }
        across = crossfeed
        preamp = tuning?.let { 10f.pow(it.preampDb / 20) } ?: 1f
        filters.aim(tuning, crossfeed)
    }

    /** Where the song is, as the engine's own clock has it; null while it does not run. */
    fun positionMs(): Long? {
        val reel = reel ?: return null
        val now = node.lastRenderTime?.let { node.playerTimeForNodeTime(it) } ?: return null
        if (reel.rate <= 0) return null
        return ((reel.firstFrame + (now.sampleTime - reel.nodeStart).coerceAtLeast(0)) * 1000 / reel.rate).toLong().coerceAtMost(reel.durationMs)
    }

    /** What the engine gives the phone's output. */
    fun outputFormat(): AVAudioFormat? = engine.outputNode.outputFormatForBus(0u).takeIf { engine.running }

    fun volume(level: Float) { engine.mainMixerNode.outputVolume = level }

    /** Brio's own corners and widths, on Apple's filters; those have not been measured. The largest boost is taken off first, as on the PC. */
    fun tone(levels: ToneLevels) {
        val curve = ToneControl.curve(levels)
        fun band(at: Int, type: Long, hz: Float, slot: Int) = (tone.bands[at] as AVAudioUnitEQFilterParameters).run {
            filterType = type
            frequency = hz
            gain = curve.gainsDb[slot]
            bandwidth = octaves(curve.qs[slot])
            bypass = curve.gainsDb[slot] == 0f
        }
        band(0, AVAudioUnitEQFilterTypeLowShelf, ToneControl.BASS_HZ, EqLayout.BASS)
        band(1, AVAudioUnitEQFilterTypeParametric, ToneControl.MID_HZ, EqLayout.MID)
        band(2, AVAudioUnitEQFilterTypeHighShelf, ToneControl.TREBLE_HZ, EqLayout.TREBLE)
        tone.globalGain = curve.preampDb
        tone.bypass = levels.neutral
    }

    /** Reads along behind the volume, for needles, speakers and lights; only while one is shown. */
    fun listen(on: Boolean) {
        if (on == listening) return
        listening = on
        val mixer = engine.mainMixerNode
        if (!on) return mixer.removeTapOnBus(0u)
        mixer.installTapOnBus(0u, bufferSize = 1024u, format = null) { buffer, _ ->
            val channels = buffer?.format?.channelCount?.toInt() ?: return@installTapOnBus
            val from = buffer.floatChannelData ?: return@installTapOnBus
            val frames = buffer.frameLength.toInt()
            val out = FloatArray(frames * channels)
            for (c in 0 until channels) { val side = from[c] ?: continue; for (i in 0 until frames) out[i * channels + c] = side[i] }
            onHeard(out, out.size, channels, buffer.format.sampleRate.toInt())
        }
    }

    fun close() {
        listen(false)
        silence()
        engine.stop()
    }

    private companion object { const val PIECES = 5 }
}

/** A filter's Q as the octaves it spans, which is what Apple asks for. */
internal fun octaves(q: Float): Float = (2 / ln(2.0) * asinh(1 / (2.0 * q))).toFloat()
