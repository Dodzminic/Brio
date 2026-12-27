package com.music.bitchord.desktop

import com.music.bitchord.playback.EqCurve

/** Every stage of the listener's own sound shaping, as one thing the audio thread reads whole. */
internal data class SoundShape(
    val equalizer: Boolean = false,
    val curve: EqCurve = EqCurve.FLAT,
    val balance: Float = 0f,
    /** Empty unless the equalizer is on its Parametric tab. */
    val filters: List<ParametricFilter> = emptyList(),
    val crossfeed: DesktopCrossfeed.Level = DesktopCrossfeed.Level.OFF,
    val impulse: ImpulseResponse? = null,
    /** The filters are the three knobs of the tone control. */
    val tone: Boolean = false,
) {
    /** A stage before the limiter that can push a peak past full scale. */
    val needsLimit: Boolean get() = filters.isNotEmpty() || crossfeed != DesktopCrossfeed.Level.OFF || impulse != null

    companion object {
        val NONE = SoundShape()
    }
}

/**
 * One side of a mix through the whole [SoundShape]: impulse response, parametric filters, crossfeed,
 * then the equalizer with its balance and its limiter, which so has the last word on peaks.
 */
internal class DesktopSoundShaper {
    private val convolver = DesktopConvolver()
    private val parametric = DesktopParametricEq()
    private val crossfeed = DesktopCrossfeed()
    private val equalizer = DesktopEqualizer()

    fun configure(channels: Int, sampleRate: Int) {
        convolver.configure(channels, sampleRate)
        parametric.configure(channels, sampleRate)
        crossfeed.configure(channels, sampleRate)
        equalizer.configure(channels, sampleRate)
    }

    fun reset() {
        convolver.reset()
        parametric.reset()
        crossfeed.reset()
        equalizer.reset()
    }

    fun process(samples: FloatArray, count: Int, shape: SoundShape) {
        convolver.process(samples, count, shape.impulse)
        parametric.aim(shape.filters)
        parametric.process(samples, count)
        crossfeed.process(samples, count, shape.crossfeed)
        equalizer.setTuning(shape.equalizer, shape.curve, shape.balance, shape.needsLimit)
        equalizer.process(samples, count)
    }
}
