package com.music.bitchord.looks

import kotlin.concurrent.Volatile
import com.music.bitchord.desktop.DesktopCrossfeed
import com.music.bitchord.desktop.DesktopParametricEq
import com.music.bitchord.desktop.FactoryPreset
import com.music.bitchord.desktop.GraphicEq
import com.music.bitchord.desktop.ParametricFilter
import com.music.bitchord.desktop.ParametricText
import com.music.bitchord.desktop.ParametricTuning

/** A parametric tuning in the one line of text it is kept as, which is also how the PC keeps its own. */
class BrioTuning(text: String) {
    private val tuning = ParametricText.decode(text) ?: ParametricTuning()
    internal val filters: List<ParametricFilter> = tuning.filters.filter { it.enabled }

    /** What the whole song is turned down (or up) by, room for the loudest boost included. */
    val preampDb: Float = tuning.effectivePreampDb().toFloat()

    /** Nothing in it touches a sample. */
    val idle: Boolean get() = filters.isEmpty() && preampDb == 0f
    val count: Int get() = filters.size
    val name: String get() = tuning.name
}

/** How much of each side the other ear hears, for headphones. In the order of the PC's own. */
enum class BrioCrossfeed { OFF, LIGHT, MEDIUM, STRONG }

/** The PC's parametric filters and crossfeed, for one player's sound chain. Aimed from any thread, run on the sound's own. */
class BrioFilters {
    private val parametric = DesktopParametricEq()
    private val crossfeed = DesktopCrossfeed()
    @Volatile private var wanted: List<ParametricFilter> = emptyList()
    @Volatile private var level = DesktopCrossfeed.Level.OFF
    private var channels = 0

    /** Whether the last block was changed. */
    var isShaping = false
        private set

    fun aim(tuning: BrioTuning?, across: BrioCrossfeed) {
        wanted = tuning?.filters.orEmpty()
        level = DesktopCrossfeed.Level.entries[across.ordinal]
        parametric.aim(wanted)
    }

    fun configure(sampleRate: Int, channelCount: Int) {
        channels = channelCount
        parametric.configure(channelCount, sampleRate)
        crossfeed.configure(channelCount, sampleRate)
    }

    fun process(samples: FloatArray, count: Int) {
        val filtered = parametric.process(samples, count)
        crossfeed.process(samples, count, level)
        isShaping = filtered || channels == 2 && level != DesktopCrossfeed.Level.OFF
    }

    fun reset() {
        parametric.reset()
        crossfeed.reset()
        isShaping = false
    }
}

/** The ready-made settings that come with Brio on the PC, as tunings. */
internal val factoryTunings: List<ParametricTuning> = FactoryPreset.entries.filter { it != FactoryPreset.FLAT }.map { preset ->
    // Bands left alone are left out: on a phone they would only be points in the way.
    preset.tuning.copy(filters = preset.tuning.filters.filter { it.enabled }.map { it.copy(q = GraphicEq.Q) })
}
