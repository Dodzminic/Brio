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

/** Where the sound of one song comes from, in pieces of a tenth of a second. The sound thread asks, and is never kept waiting. */
internal interface Sound {
    val format: AVAudioFormat
    val frames: Long
    /** From [frame] on. [wake] is called, on any thread, when there is sound again after there was none. */
    fun from(frame: Long, wake: () -> Unit)
    /** Null when there is none: at the end, or not yet. */
    fun piece(): AVAudioPCMBuffer?
    /** Nothing more will come; because of a [problem], or because that was the song. */
    val over: Boolean
    val problem: String? get() = null
    /** The listener heard it stop. */
    fun ranDry() = Unit
    fun close() = Unit
}

/** A file that lies here whole. */
internal class FileSound(url: NSURL) : Sound {
    private val file = asked("This file cannot be read") { AVAudioFile(forReading = url, error = it) }
    override val format: AVAudioFormat get() = file.processingFormat
    override val frames: Long get() = file.length
    override val over get() = true
    override fun from(frame: Long, wake: () -> Unit) { file.framePosition = frame }
    override fun piece(): AVAudioPCMBuffer? {
        if (file.length - file.framePosition <= 0) return null
        val buffer = AVAudioPCMBuffer(format, frameCapacity = (format.sampleRate / 10).toInt().coerceAtLeast(1024).toUInt())
        // The last frames of some files are only promised: whatever cannot be read is the end.
        val read = runCatching { asked("This file cannot be read") { file.readIntoBuffer(buffer, it) } }.isSuccess
        return buffer.takeIf { read && it.frameLength > 0u }
    }
}

/**
 * One song after another through Apple's engine. A file is read in pieces of a tenth of a second, which go through Brio's own
 * parametric filters, crossfeed and limiter (the PC's and Android's, not Apple's) and are put in line half a second ahead.
 * After that Apple's node, its three tone filters and its mixer have them. With nothing switched on a piece is left exactly
 * as the decoder gave it.
 *
 * Where the next song has the same sample rate and channels, its first piece follows the last one of this song without a
 * gap; another format needs the engine to be set up anew, which is heard as a short pause. A song that is still on its way
 * may run dry: then it stands still where it is and goes on by itself.
 *
 * Everything here is called by one thread only. [later] brings the engine's own callbacks back to it.
 */
internal class Deck(
    private val later: (() -> Unit) -> Unit,
    /** The song ran out and none followed by itself. */
    private val onEnded: (run: Int) -> Unit,
    /** The song asked for by [following] is being heard now. */
    private val onMovedOn: (run: Int, id: String) -> Unit,
    /** The song stands still because the rest of it is still on its way, or goes on. */
    private val onDry: (run: Int, dry: Boolean) -> Unit,
    /** The rest of the song will not come. */
    private val onBroken: (run: Int, why: String) -> Unit,
    private val onHeard: (FloatArray, Int, Int, Int) -> Unit,
) {
    private class Reel(val id: String, val sound: Sound) {
        val rate = sound.format.sampleRate
        val channels = sound.format.channelCount.toInt()
        val durationMs = if (rate > 0) (sound.frames * 1000 / rate).toLong() else 0L
        /** The frame that goes in line next. */
        var next = 0L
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
    /** Everything in line has been heard, and nothing more is here yet. */
    private var dry = false
    private var on = false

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
    fun load(id: String, atMs: Long = 0, open: () -> Sound) {
        silence()
        following = null
        reel?.sound?.close()
        val next = Reel(id, open())
        if (reel?.fits(next) != true) {
            engine.stop()
            engine.disconnectNodeOutput(node)
            engine.disconnectNodeOutput(tone)
            engine.connect(node, to = tone, format = next.sound.format)
            engine.connect(tone, to = engine.mainMixerNode, format = next.sound.format)
            filters.configure(next.rate.toInt(), next.channels)
            limiter.configure(next.rate.toInt())
        }
        reel = next
        cue(atMs)
    }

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
        reel.firstFrame = (ms * reel.rate / 1000).toLong().coerceIn(0, (reel.sound.frames - 1).coerceAtLeast(0))
        reel.next = reel.firstFrame
        reel.sound.from(reel.firstFrame) { later { if (reading === reel) goOn(reel) } }
        reading = reel
        lined = 0
        fill()
    }

    /** More of the song is here. */
    private fun goOn(reel: Reel) {
        if (dry) {
            // The node counted on in silence, so it begins anew from the frame it stopped at.
            silence()
            reading = reel
            reel.nodeStart = 0
            reel.firstFrame = reel.next
            lined = 0
            fill()
            if (on && engine.running) node.play()
            if (!dry) onDry(run, false)
        } else fill()
    }

    fun play() {
        if (!engine.running) asked("The sound could not be started") { engine.startAndReturnError(it) }
        node.play()
        on = true
    }

    fun pause() {
        on = false
        node.pause()
        engine.pause()
    }

    /** Nothing is on: a song is still on its way, or there is none. */
    fun rest() { on = false; silence(); reel?.sound?.close(); engine.pause() }

    private fun silence() {
        run++
        waiting = 0
        dry = false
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
        val buffer = from.sound.piece() ?: return when {
            !from.sound.over -> {
                if (waiting == 0 && !dry) { dry = true; if (lined > 0) from.sound.ranDry(); onDry(mine, true) }
                false
            }
            // What is in line is still heard.
            from.sound.problem != null -> { if (waiting == 0) { reading = null; onBroken(mine, from.sound.problem.orEmpty()) }; false }
            else -> follow(from)
        }
        change(buffer, from)
        lined += buffer.frameLength.toLong()
        from.next += buffer.frameLength.toLong()
        waiting++
        node.scheduleBuffer(buffer) { later { if (mine == run) { waiting--; runCatching { fill() } } } }
        return true
    }

    /** This song is read to its end: the next one goes in line behind it, or its last sound is waited for. */
    private fun follow(from: Reel): Boolean {
        val mine = run
        val next = following?.let { (id, url) -> runCatching { Reel(id, FileSound(url)) }.getOrNull() }?.takeIf { it.fits(from) }
        following = null
        reading = null
        val said: () -> Unit = if (next == null) ({ onEnded(mine) }) else {
            next.nodeStart = lined
            reading = next;
            { from.sound.close(); reel = next; onMovedOn(mine, next.id) }
        }
        // One silent frame tells when the last sound has really been heard.
        val mark = AVAudioPCMBuffer(from.sound.format, frameCapacity = 1u).apply { frameLength = 1u }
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
        if (dry) return (reel.next * 1000 / reel.rate).toLong().coerceAtMost(reel.durationMs)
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
        reel?.sound?.close()
        engine.stop()
    }

    private companion object { const val PIECES = 5 }
}

/** A filter's Q as the octaves it spans, which is what Apple asks for. */
internal fun octaves(q: Float): Float = (2 / ln(2.0) * asinh(1 / (2.0 * q))).toFloat()
