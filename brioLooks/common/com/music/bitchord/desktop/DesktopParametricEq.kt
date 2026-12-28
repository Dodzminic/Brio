package com.music.bitchord.desktop

import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.math.tan

/** The shapes a parametric filter can take. [code] is what Equalizer APO and AutoEq files call it. */
internal enum class ParametricKind(val label: String, val code: String, val hasGain: Boolean) {
    PEAK("Peak", "PK", true),
    LOW_SHELF("Low shelf", "LSC", true),
    HIGH_SHELF("High shelf", "HSC", true),
    LOW_PASS("Low pass", "LPQ", false),
    HIGH_PASS("High pass", "HPQ", false),
}

/** One filter. [id] keeps its identity while it is dragged about, so the sound glides with it. */
internal data class ParametricFilter(
    val id: Int,
    val kind: ParametricKind,
    val hz: Double,
    val gainDb: Double = 0.0,
    val q: Double = DEFAULT_Q,
    val enabled: Boolean = true,
) {
    fun clean() = copy(
        hz = hz.coerceIn(MIN_HZ, MAX_HZ),
        gainDb = if (kind.hasGain) gainDb.coerceIn(-MAX_DB, MAX_DB) else 0.0,
        q = q.coerceIn(MIN_Q, MAX_Q),
    )

    companion object {
        const val MIN_HZ = 20.0
        const val MAX_HZ = 20_000.0
        const val MAX_DB = 24.0
        const val MIN_Q = 0.1
        const val MAX_Q = 20.0
        const val DEFAULT_Q = 0.707
    }
}

/** A whole tuning. [source] is where an imported one came from, kept so its maker stays credited. */
internal data class ParametricTuning(
    val filters: List<ParametricFilter> = emptyList(),
    val preampDb: Double = 0.0,
    /** Turns the whole thing down by as much as its loudest boost, so a boost cannot clip. */
    val preventClipping: Boolean = true,
    val name: String = "",
    val source: String = "",
) {
    /** What is really taken off (or added) before the filters' own effect. */
    fun effectivePreampDb(sampleRate: Int = 48_000): Double =
        // The highest band rises a little further at higher rates, so there is room for a song of any rate.
        if (preventClipping) min(preampDb, 0.0 - max(peakDb(sampleRate), peakDb(HIGHEST_RATE))) else preampDb

    /** The most any frequency is lifted; 0 when nothing is. */
    fun peakDb(sampleRate: Int = 48_000): Double {
        val active = filters.filter { it.enabled }.map { Section.of(it, sampleRate) }
        if (active.isEmpty()) return 0.0
        var peak = 0.0
        // The filters' own centres as well as a sweep: a narrow boost fits between two sweep points.
        val sweep = (0..RESPONSE_POINTS).map { 20.0 * 1000.0.pow(it.toDouble() / RESPONSE_POINTS) }
        for (hz in sweep + filters.map { it.hz }) peak = max(peak, active.sumOf { it.db(hz, sampleRate) })
        return peak
    }

    /** The combined effect of every filter at [hz], without the preamp. */
    fun responseDb(hz: Double, sampleRate: Int = 48_000): Double =
        filters.sumOf { if (it.enabled) Section.of(it, sampleRate).db(hz, sampleRate) else 0.0 }

    companion object {
        const val MAX_FILTERS = 20
        const val MAX_PREAMP_DB = 24.0
        private const val RESPONSE_POINTS = 240
        private const val HIGHEST_RATE = 192_000
    }
}

/**
 * The ten-band graphic equalizer: ten fixed peaks for the same filters the Parametric tab plays, so the two differ
 * only in how they are set. Their ids are their own, so one fades into the other when the mode changes.
 */
internal object GraphicEq {
    val BANDS_HZ = listOf(31.0, 62.0, 125.0, 250.0, 500.0, 1_000.0, 2_000.0, 4_000.0, 8_000.0, 16_000.0)
    const val RANGE_DB = 12.0

    /** An octave wide, as the bands are apart. */
    const val Q = 1.414
    private const val FIRST_ID = 1_001

    /** A band at 0 dB is switched off rather than run, so a flat setting leaves every sample alone. */
    fun filters(gains: List<Double>) = BANDS_HZ.mapIndexed { at, hz ->
        val gain = (gains.getOrNull(at)?.takeIf { it.isFinite() } ?: 0.0).coerceIn(-RANGE_DB, RANGE_DB)
        ParametricFilter(FIRST_ID + at, ParametricKind.PEAK, hz, gain, Q, enabled = gain != 0.0)
    }

    /** Whether [tuning] is a setting of the ten bands. */
    fun owns(tuning: ParametricTuning) = tuning.filters.map { it.id } == BANDS_HZ.indices.map { FIRST_ID + it }

    /** [tuning] with its filters put back to the ten bands, whatever it was read from. */
    fun clean(tuning: ParametricTuning) = tuning.copy(filters = filters(BANDS_HZ.indices.map { at -> tuning.filters.firstOrNull { it.id == FIRST_ID + at }?.gainDb ?: 0.0 }))
}

/**
 * One filter's numbers: the trapezoidal state-variable filter the graphic equalizer also uses, which
 * stays stable while its settings move. The graph is worked out from these same numbers, so what
 * is drawn is what is heard, up to the top of the band where a digital filter is squeezed.
 */
internal class Section private constructor(
    private val g: Double,
    private val k: Double,
    val m0: Double,
    val m1: Double,
    val m2: Double,
) {
    val a1 = 1.0 / (1.0 + g * (g + k))
    val a2 = g * a1
    val a3 = g * a2

    /** The gain in dB at [hz], from the filter's transfer function on the unit circle. */
    fun db(hz: Double, sampleRate: Int): Double {
        val w = tan(PI * min(hz, sampleRate * 0.4999) / sampleRate)
        // H(jw) = m0 + (m1·g·jw + m2·g²) / (g² − w² + jw·g·k)
        val re = g * g - w * w
        val im = w * g * k
        val size = re * re + im * im
        val numRe = m2 * g * g
        val numIm = m1 * g * w
        val outRe = m0 + (numRe * re + numIm * im) / size
        val outIm = (numIm * re - numRe * im) / size
        return 20 * log10(hypot(outRe, outIm).coerceAtLeast(1e-9))
    }

    companion object {
        fun of(filter: ParametricFilter, sampleRate: Int) = of(filter.kind, filter.hz, filter.gainDb, filter.q, sampleRate)

        fun of(kind: ParametricKind, hz: Double, gainDb: Double, q: Double, sampleRate: Int): Section {
            val a = 10.0.pow(gainDb / 40)
            val base = tan(PI * hz.coerceIn(5.0, sampleRate * 0.45) / sampleRate)
            return when (kind) {
                ParametricKind.PEAK -> (1 / (q * a)).let { k -> Section(base, k, 1.0, k * (a * a - 1), 0.0) }
                ParametricKind.LOW_SHELF -> (1 / q).let { k -> Section(base / sqrt(a), k, 1.0, k * (a - 1), a * a - 1) }
                ParametricKind.HIGH_SHELF -> (1 / q).let { k -> Section(base * sqrt(a), k, a * a, k * (1 - a) * a, 1 - a * a) }
                ParametricKind.LOW_PASS -> Section(base, 1 / q, 0.0, 0.0, 1.0)
                ParametricKind.HIGH_PASS -> (1 / q).let { k -> Section(base, k, 1.0, -k, -1.0) }
            }
        }
    }
}

/**
 * Plays a [ParametricTuning]. Everything it is told is a target it slides to over a few hundredths of
 * a second, a filter added, removed, switched or reshaped included, so no change is heard as a click.
 */
internal class DesktopParametricEq {
    private class Slot(val id: Int, val kind: ParametricKind, var hz: Double, var gainDb: Double, var q: Double, channels: Int) {
        /** How much of the filter is mixed in: 0 is a wire. */
        var wet = 0.0
        /** [wet] at the end of the last stretch, which the next one starts from. */
        var wetWas = 0.0
        val s1 = DoubleArray(channels)
        val s2 = DoubleArray(channels)
        var section: Section? = null
        var moved = true
        /** No longer wanted: fading out, then dropped. */
        var leaving = false
    }

    @Volatile private var target: List<ParametricFilter> = emptyList()
    private val slots = ArrayList<Slot>()
    private var channels = 0
    private var sampleRate = 0

    /** Called with every block; keeps only a reference, so asking for the same tuning again is free. */
    fun aim(filters: List<ParametricFilter>) {
        target = filters
    }

    fun configure(channels: Int, sampleRate: Int) {
        if (channels == this.channels && sampleRate == this.sampleRate) return
        this.channels = channels.coerceAtLeast(1)
        this.sampleRate = sampleRate
        reset()
    }

    /** Starts clean on the current tuning, for a seek or a new song: nothing before it to glide from. */
    fun reset() {
        slots.clear()
        if (channels == 0) return
        target.filter { it.enabled }.forEach { slots += slotFor(it).apply { wet = 1.0; wetWas = 1.0 } }
    }

    private fun slotFor(f: ParametricFilter) = Slot(f.id, f.kind, f.hz, f.gainDb, f.q, channels)

    /** Filters [count] interleaved samples of [block] in place. True when it changed anything. */
    fun process(block: FloatArray, count: Int): Boolean {
        val wanted = target
        if (channels == 0 || sampleRate == 0 || (slots.isEmpty() && wanted.none { it.enabled })) return false
        var at = 0
        while (at < count) {
            val end = min(count, at + GLIDE_FRAMES * channels)
            glide(wanted)
            for (slot in slots) run(slot, block, at, end)
            slots.removeAll { it.wet <= 0 && it.leaving }
            at = end
        }
        return true
    }

    private fun glide(wanted: List<ParametricFilter>) {
        // A filter whose shape changed is a new one coming in while the old one fades out.
        for (f in wanted) if (f.enabled && slots.none { it.id == f.id && it.kind == f.kind }) slots += slotFor(f).apply {
            // A boost grows from nothing at the pace the headroom makes room for it, so the two never add up to too much.
            // And from a true wire: its memory is empty, so even the first half decibel at full strength would tick.
            if (kind.hasGain) { gainDb = 0.0; wet = 1.0; wetWas = 1.0; section = Section.of(kind, hz, 0.0, q, sampleRate) }
        }
        for (slot in slots) {
            val aim = wanted.firstOrNull { it.id == slot.id && it.kind == slot.kind && it.enabled }
            slot.leaving = aim == null && abs(slot.gainDb) <= 0.005
            if (aim == null) {
                if (!slot.leaving) {
                    slot.gainDb -= slot.gainDb * GLIDE
                    slot.moved = true
                    continue
                }
                slot.wet = max(0.0, slot.wet - WET_STEP)
                continue
            }
            slot.wet = min(1.0, slot.wet + WET_STEP)
            val far = abs(slot.gainDb - aim.gainDb) > 0.005 || abs(ln(slot.hz / aim.hz)) > 1e-4 || abs(ln(slot.q / aim.q)) > 1e-4
            if (far) {
                slot.gainDb += (aim.gainDb - slot.gainDb) * GLIDE
                slot.hz *= exp(ln(aim.hz / slot.hz) * GLIDE)
                slot.q *= exp(ln(aim.q / slot.q) * GLIDE)
                slot.moved = true
            } else if (slot.hz != aim.hz || slot.gainDb != aim.gainDb || slot.q != aim.q) {
                slot.hz = aim.hz
                slot.gainDb = aim.gainDb
                slot.q = aim.q
                slot.moved = true
            }
        }
    }

    private fun run(slot: Slot, block: FloatArray, from: Int, end: Int) {
        val before = slot.section
        val c = before?.takeIf { !slot.moved }
            ?: Section.of(slot.kind, slot.hz, slot.gainDb, slot.q, sampleRate).also { slot.section = it; slot.moved = false }
        if ((before != null && before !== c) || slot.wetWas != slot.wet) return slide(slot, before ?: c, c, block, from, end)
        val wet = slot.wet
        for (channel in 0 until channels) {
            var s1 = slot.s1[channel]
            var s2 = slot.s2[channel]
            var i = from + channel
            while (i < end) {
                val x = block[i].toDouble()
                val v3 = x - s2
                val v1 = c.a1 * s1 + c.a2 * v3
                val v2 = s2 + c.a2 * s1 + c.a3 * v3
                s1 = 2 * v1 - s1
                s2 = 2 * v2 - s2
                block[i] = (x + wet * (c.m0 * x + c.m1 * v1 + c.m2 * v2 - x)).toFloat()
                i += channels
            }
            // Decayed to nothing: denormal numbers are slow enough to cause a dropout.
            slot.s1[channel] = if (abs(s1) < 1e-15) 0.0 else s1
            slot.s2[channel] = if (abs(s2) < 1e-15) 0.0 else s2
        }
    }

    /** As [run], with every number moving a little each sample: a jump of even 1 dB would tick. */
    private fun slide(slot: Slot, a: Section, b: Section, block: FloatArray, from: Int, end: Int) {
        val step = 1.0 / max(1, (end - from) / channels)
        for (channel in 0 until channels) {
            var s1 = slot.s1[channel]
            var s2 = slot.s2[channel]
            var i = from + channel
            var t = 0.0
            while (i < end) {
                t += step
                val x = block[i].toDouble()
                val v3 = x - s2
                val v1 = (a.a1 + (b.a1 - a.a1) * t) * s1 + (a.a2 + (b.a2 - a.a2) * t) * v3
                val v2 = s2 + (a.a2 + (b.a2 - a.a2) * t) * s1 + (a.a3 + (b.a3 - a.a3) * t) * v3
                s1 = 2 * v1 - s1
                s2 = 2 * v2 - s2
                val y = (a.m0 + (b.m0 - a.m0) * t) * x + (a.m1 + (b.m1 - a.m1) * t) * v1 + (a.m2 + (b.m2 - a.m2) * t) * v2
                block[i] = (x + (slot.wetWas + (slot.wet - slot.wetWas) * t) * (y - x)).toFloat()
                i += channels
            }
            slot.s1[channel] = s1
            slot.s2[channel] = s2
        }
        slot.wetWas = slot.wet
    }

    private companion object {
        const val GLIDE_FRAMES = 64
        const val GLIDE = 0.08
        const val WET_STEP = 1.0 / 20
    }
}

/**
 * Reads and writes the text form AutoEq publishes and Equalizer APO loads:
 * `Preamp: -6.2 dB` and `Filter 1: ON PK Fc 105 Hz Gain -2.6 dB Q 0.70`.
 */
internal object ParametricText {
    private val PREAMP = Regex("""^\s*Preamp:\s*([-+]?[\d.,]+)\s*dB""", RegexOption.IGNORE_CASE)
    private val FILTER = Regex("""^\s*Filter\s*\d*:\s*(ON|OFF)\s+([A-Z]+)\s*(.*)$""", RegexOption.IGNORE_CASE)
    private val KINDS = mapOf(
        "PK" to ParametricKind.PEAK, "PEQ" to ParametricKind.PEAK, "MODAL" to ParametricKind.PEAK,
        "LS" to ParametricKind.LOW_SHELF, "LSC" to ParametricKind.LOW_SHELF, "LSQ" to ParametricKind.LOW_SHELF,
        "HS" to ParametricKind.HIGH_SHELF, "HSC" to ParametricKind.HIGH_SHELF, "HSQ" to ParametricKind.HIGH_SHELF,
        "LP" to ParametricKind.LOW_PASS, "LPQ" to ParametricKind.LOW_PASS,
        "HP" to ParametricKind.HIGH_PASS, "HPQ" to ParametricKind.HIGH_PASS,
    )

    /** [skipped] names the lines that could not be used, so nothing is left out silently. */
    data class Read(val tuning: ParametricTuning, val skipped: List<String>)

    fun read(text: String, name: String): Read {
        var preamp = 0.0
        val filters = mutableListOf<ParametricFilter>()
        val skipped = mutableListOf<String>()
        for (line in text.lines()) {
            PREAMP.find(line)?.let { preamp = number(it.groupValues[1]) ?: 0.0 }
            val (on, code, rest) = FILTER.find(line)?.destructured ?: continue
            val kind = KINDS[code.uppercase(Locale.ROOT)]
            val hz = value(rest, "Fc")
            if (code.equals("None", ignoreCase = true)) continue
            if (kind == null || hz == null || hz <= 0 || filters.size == ParametricTuning.MAX_FILTERS) {
                skipped += line.trim()
                continue
            }
            // "BW Oct 1.0" is the other way of writing a width.
            val q = value(rest, "Q") ?: value(rest, "Oct")?.let { octaves -> sqrt(2.0.pow(octaves)) / (2.0.pow(octaves) - 1) }
            filters += ParametricFilter(
                filters.size + 1, kind, hz, value(rest, "Gain") ?: 0.0, q ?: ParametricFilter.DEFAULT_Q, on.equals("ON", ignoreCase = true),
            ).clean()
        }
        val limit = ParametricTuning.MAX_PREAMP_DB
        return Read(ParametricTuning(filters, preamp.coerceIn(-limit, limit), name = name, source = name), skipped)
    }

    fun write(tuning: ParametricTuning): String = buildString {
        appendLine("Preamp: %.1f dB".format(Locale.ROOT, tuning.effectivePreampDb()))
        tuning.filters.forEachIndexed { at, f ->
            append("Filter %d: %s %s Fc %.1f Hz".format(Locale.ROOT, at + 1, if (f.enabled) "ON" else "OFF", f.kind.code, f.hz))
            if (f.kind.hasGain) append(" Gain %.1f dB".format(Locale.ROOT, f.gainDb))
            appendLine(" Q %.3f".format(Locale.ROOT, f.q))
        }
    }

    private fun value(text: String, after: String): Double? =
        Regex("""\b$after\s+([-+]?[\d.,]+)""", RegexOption.IGNORE_CASE).find(text)?.let { number(it.groupValues[1]) }

    private fun number(text: String): Double? = text.replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }

    /** One line of settings storage; the text above loses the ids and the switches it has no words for. */
    fun encode(t: ParametricTuning): String = listOf(
        t.preampDb.toString(), t.preventClipping.toString(), clean(t.name), clean(t.source),
        t.filters.joinToString(";") { "${it.id},${it.kind.name},${it.hz},${it.gainDb},${it.q},${it.enabled}" },
    ).joinToString("\t")

    fun decode(line: String): ParametricTuning? {
        val parts = line.split('\t').takeIf { it.size >= 5 } ?: return null
        val filters = parts[4].split(';').filter(String::isNotBlank).mapNotNull { text ->
            val f = text.split(',').takeIf { it.size == 6 } ?: return@mapNotNull null
            ParametricFilter(
                f[0].toIntOrNull() ?: return@mapNotNull null,
                ParametricKind.entries.firstOrNull { it.name == f[1] } ?: return@mapNotNull null,
                f[2].toDoubleOrNull() ?: return@mapNotNull null,
                f[3].toDoubleOrNull() ?: 0.0, f[4].toDoubleOrNull() ?: ParametricFilter.DEFAULT_Q, f[5].toBoolean(),
            ).clean()
        }.distinctBy { it.id }.take(ParametricTuning.MAX_FILTERS)
        val limit = ParametricTuning.MAX_PREAMP_DB
        return ParametricTuning(filters, (parts[0].toDoubleOrNull() ?: 0.0).coerceIn(-limit, limit), parts[1].toBoolean(), parts[2], parts[3])
    }

    private fun clean(text: String) = text.replace(Regex("[\\t\\r\\n]"), " ").trim()
}
