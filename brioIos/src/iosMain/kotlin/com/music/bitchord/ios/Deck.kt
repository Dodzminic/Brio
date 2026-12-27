@file:OptIn(ExperimentalForeignApi::class)

package com.music.bitchord.ios

import com.music.bitchord.playback.EqLayout
import com.music.bitchord.playback.ToneControl
import com.music.bitchord.playback.ToneLevels
import kotlin.math.asinh
import kotlin.math.ln
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.get
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import platform.AVFAudio.AVAudioEngine
import platform.AVFAudio.AVAudioFile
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
 * One file after another through Apple's engine: player, tone, mixer. Everything here is called by one thread only; the
 * engine's own callbacks only say [onEnded] and [onHeard].
 *
 * shortcut: the next file is opened when the last one ends, so there is a short gap between songs; schedule it ahead on
 * the same node once albums that run on without a pause matter.
 */
internal class Deck(private val onEnded: (run: Int) -> Unit, private val onHeard: (FloatArray, Int, Int, Int) -> Unit) {
    private val engine = AVAudioEngine()
    private val node = AVAudioPlayerNode()
    private val tone = AVAudioUnitEQ(numberOfBands = 3u)
    private var file: AVAudioFile? = null
    private var firstFrame = 0L
    private var listening = false
    /** Each start has a number, so the end of one that was cut short is not taken for the end of the one after. */
    var run = 0
        private set

    init {
        engine.attachNode(node)
        engine.attachNode(tone)
        tone(ToneLevels.NEUTRAL)
    }

    private val rate get() = file?.processingFormat?.sampleRate ?: 0.0
    val durationMs: Long get() = file?.let { if (rate > 0) (it.length * 1000 / rate).toLong() else 0L } ?: 0L
    val engineRuns: Boolean get() = engine.running

    /** Throws when the file cannot be read. Nothing is heard until [play]. */
    fun load(url: NSURL) {
        silence()
        val next = asked("This file cannot be read") { AVAudioFile(forReading = url, error = it) }
        if (next.processingFormat != file?.processingFormat) {
            engine.stop()
            engine.disconnectNodeOutput(node)
            engine.disconnectNodeOutput(tone)
            engine.connect(node, to = tone, format = next.processingFormat)
            engine.connect(tone, to = engine.mainMixerNode, format = next.processingFormat)
        }
        file = next
        cue(0)
    }

    /** Puts what is left of the file from [ms] on in line; play or pause stays as it was only through [play]. */
    fun cue(ms: Long) {
        val file = file ?: return
        silence()
        firstFrame = (ms * rate / 1000).toLong().coerceIn(0, (file.length - 1).coerceAtLeast(0))
        val left = file.length - firstFrame
        if (left <= 0) return
        val mine = run
        node.scheduleSegment(
            file, startingFrame = firstFrame, frameCount = left.coerceAtMost(UInt.MAX_VALUE.toLong()).toUInt(), atTime = null,
            completionCallbackType = AVAudioPlayerNodeCompletionDataPlayedBack,
        ) { onEnded(mine) }
    }

    fun play() {
        if (!engine.running) asked("The sound could not be started") { engine.startAndReturnError(it) }
        node.play()
    }

    fun pause() {
        node.pause()
        engine.pause()
    }

    private fun silence() {
        run++
        node.stop()
    }

    /** Where the song is, as the engine's own clock has it; null while it does not run. */
    fun positionMs(): Long? {
        val now = node.lastRenderTime?.let { node.playerTimeForNodeTime(it) } ?: return null
        return if (rate > 0) ((firstFrame + now.sampleTime.coerceAtLeast(0)) * 1000 / rate).toLong().coerceAtMost(durationMs) else null
    }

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

    /** Reads along behind the volume, for the machine's needles; only while one is shown. */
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
}

/** A filter's Q as the octaves it spans, which is what Apple asks for. */
internal fun octaves(q: Float): Float = (2 / ln(2.0) * asinh(1 / (2.0 * q))).toFloat()
