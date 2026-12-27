package com.music.bitchord.desktop

import com.music.bitchord.playback.EqCurve
import com.music.bitchord.playback.EqLayout
import com.music.bitchord.playback.EqualizerPreset
import com.music.bitchord.playback.ToneControl
import com.music.bitchord.playback.ToneLevels
import com.music.bitchord.playback.manualCurve
import com.music.bitchord.playback.toneCurve
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Which of the equaliser's tabs is driving the sound.
 *
 * One at a time rather than both at once: they are two ways of describing the same curve, and
 * summing them would mean a tone pad sitting at dead centre still quietly altering whatever the
 * sliders said.
 */
internal enum class DesktopEqualizerMode {
    /** The three knobs of [ToneControl]. */
    TONE, DYNAMIC, MANUAL, GRAPHIC, PARAMETRIC
}

/** The three knobs as filters. Their ids are their own, so changing to or from another mode fades. */
internal fun ToneLevels.tuning() = ParametricTuning(
    listOf(
        Triple(ParametricKind.LOW_SHELF, ToneControl.BASS_HZ, bass), Triple(ParametricKind.PEAK, ToneControl.MID_HZ, mid), Triple(ParametricKind.HIGH_SHELF, ToneControl.TREBLE_HZ, treble),
    ).mapIndexed { at, (kind, hz, db) ->
        ParametricFilter(TONE_ID + at, kind, hz.toDouble(), db.toDouble(), (if (kind == ParametricKind.PEAK) ToneControl.MID_Q else ToneControl.SHELF_Q).toDouble(), enabled = db != 0f)
    },
)

private const val TONE_ID = 2_001

/** The listener's equaliser, kept where the rest of the desktop settings are. */
internal object DesktopEqualizerSettings {

    private val persistence = DesktopPersistence()

    private val _enabled = MutableStateFlow(persistence.boolean(KEY_ENABLED, false))
    private val _mode = MutableStateFlow(
        runCatching { DesktopEqualizerMode.valueOf(persistence.string(KEY_MODE, "")) }
            .getOrDefault(DesktopEqualizerMode.DYNAMIC),
    )
    private val _toneX = MutableStateFlow(clampStep(persistence.string(KEY_TONE_X, "0").toIntOrNull() ?: 0))
    private val _toneY = MutableStateFlow(clampStep(persistence.string(KEY_TONE_Y, "0").toIntOrNull() ?: 0))
    private val _focused = MutableStateFlow(persistence.boolean(KEY_FOCUSED, false))
    private val _balance = MutableStateFlow(
        (persistence.string(KEY_BALANCE, "0").toFloatOrNull() ?: 0f).coerceIn(-1f, 1f),
    )
    private val _bands = MutableStateFlow(readBands())
    private val _preset = MutableStateFlow(EqualizerPreset.matching(_bands.value))

    val enabled: StateFlow<Boolean> = _enabled
    val mode: StateFlow<DesktopEqualizerMode> = _mode

    /** Tone pad, horizontal: warm at -5, bright at +5. */
    val toneX: StateFlow<Int> = _toneX

    /** Tone pad, vertical: scooped at -5, mid-forward at +5. */
    val toneY: StateFlow<Int> = _toneY

    /** Tone pad bandwidth: Broad when false, Focused when true. */
    val focused: StateFlow<Boolean> = _focused

    /** Left/right trim, -1 hard left to +1 hard right. Applies to both tabs. */
    val balance: StateFlow<Float> = _balance

    /** The manual tab's seven gains, in decibels, low to high. */
    val bands: StateFlow<List<Float>> = _bands

    /** Which preset the bands currently are, or [EqualizerPreset.CUSTOM]. */
    val preset: StateFlow<EqualizerPreset> = _preset

    fun setEnabled(value: Boolean) {
        _enabled.value = value
        persistence.saveBoolean(KEY_ENABLED, value)
    }

    private const val KEY_BEFORE_TONE = "equalizer_before_tone"

    fun setMode(value: DesktopEqualizerMode) {
        // The equalizer's own tab is what comes back when the three knobs are left again.
        if (value == DesktopEqualizerMode.TONE && _mode.value != value) persistence.saveString(KEY_BEFORE_TONE, _mode.value.name)
        _mode.value = value
        persistence.saveString(KEY_MODE, value.name)
    }

    fun setTone(x: Int, y: Int) {
        _toneX.value = clampStep(x)
        _toneY.value = clampStep(y)
        persistence.saveString(KEY_TONE_X, _toneX.value.toString())
        persistence.saveString(KEY_TONE_Y, _toneY.value.toString())
    }

    fun setFocused(value: Boolean) {
        _focused.value = value
        persistence.saveBoolean(KEY_FOCUSED, value)
    }

    fun setBalance(value: Float) {
        _balance.value = value.coerceIn(-1f, 1f)
        persistence.saveString(KEY_BALANCE, _balance.value.toString())
    }

    /**
     * Writes the manual tab's seven gains, and renames the preset row to suit.
     *
     * Stored as one string rather than seven keys so that it is one thing to keep in step.
     */
    fun setBands(values: List<Float>) {
        val clamped = List(EqLayout.MANUAL_COUNT) {
            values.getOrElse(it) { 0f }.coerceIn(-EqLayout.MANUAL_RANGE_DB, EqLayout.MANUAL_RANGE_DB)
        }
        _bands.value = clamped
        _preset.value = EqualizerPreset.matching(clamped)
        persistence.saveString(KEY_BANDS, clamped.joinToString(","))
    }

    /** Applies a preset's curve. [EqualizerPreset.CUSTOM] carries none, so it does nothing. */
    fun setPreset(preset: EqualizerPreset) {
        if (preset == EqualizerPreset.CUSTOM) return
        setBands(preset.bands)
    }

    /** A curve of the listener's own, saved under a name of their choosing. */
    data class SavedPreset(val name: String, val bands: List<Float>)

    private val _saved = MutableStateFlow(decodeSaved(persistence.string(KEY_SAVED, "")))

    /** Saved curves, in the order they were saved. */
    val saved: StateFlow<List<SavedPreset>> = _saved

    /** Saves the bands as they are now under [name], replacing a saved curve of the same name. */
    fun savePreset(name: String) {
        val clean = name.replace(Regex("[\\t\\n\\r]"), " ").trim().take(MAX_NAME)
        if (clean.isEmpty()) return
        val others = _saved.value.filterNot { it.name.equals(clean, ignoreCase = true) }
        storeSaved(others + SavedPreset(clean, _bands.value))
    }

    fun deletePreset(name: String) = storeSaved(_saved.value.filterNot { it.name == name })

    fun applyPreset(preset: SavedPreset) = setBands(preset.bands)

    private fun storeSaved(list: List<SavedPreset>) {
        _saved.value = list
        persistence.saveString(KEY_SAVED, encodeSaved(list))
    }

    private val _tone = MutableStateFlow(ToneLevels.decode(persistence.string(KEY_TONE, "")))

    /** Bass, mid and treble. */
    val tone: StateFlow<ToneLevels> = _tone

    /** [save] as for [setTuning]. */
    fun setTone(value: ToneLevels, save: Boolean = true) {
        _tone.value = value.clean()
        if (save) persistence.saveString(KEY_TONE, _tone.value.encode())
    }

    /** Which of the two shapes the sound: never both. Either keeps its settings while the other plays. */
    enum class Shaper { OFF, TONE, EQUALIZER }

    fun shaper(enabled: Boolean, mode: DesktopEqualizerMode) = if (!enabled) Shaper.OFF else if (mode == DesktopEqualizerMode.TONE) Shaper.TONE else Shaper.EQUALIZER

    fun use(shaper: Shaper) {
        when (shaper) {
            Shaper.OFF -> Unit
            Shaper.TONE -> setMode(DesktopEqualizerMode.TONE)
            Shaper.EQUALIZER -> if (_mode.value == DesktopEqualizerMode.TONE) {
                setMode(DesktopEqualizerMode.entries.firstOrNull { it.name == persistence.string(KEY_BEFORE_TONE, "") && it != DesktopEqualizerMode.TONE } ?: DesktopEqualizerMode.DYNAMIC)
            }
        }
        setEnabled(shaper != Shaper.OFF)
    }

    /** Whether there is anything to do to the sound: three knobs at 0 leave every sample alone. */
    fun shaping(): Boolean = _enabled.value && (_mode.value != DesktopEqualizerMode.TONE || !_tone.value.neutral || _balance.value != 0f)

    /** The curve the current tab describes, ready for [DesktopEqualizer.setTuning]. */
    fun curve() = when (_mode.value) {
        DesktopEqualizerMode.DYNAMIC -> toneCurve(_toneX.value, _toneY.value, _focused.value)
        DesktopEqualizerMode.MANUAL -> manualCurve(_bands.value)
        // The filters are a stage of their own; only their preamp goes through here.
        DesktopEqualizerMode.TONE, DesktopEqualizerMode.GRAPHIC, DesktopEqualizerMode.PARAMETRIC -> EqCurve(
            FloatArray(EqLayout.SLOTS), FloatArray(EqLayout.SLOTS) { 0.707f }, playing()!!.effectivePreampDb().toFloat(),
        )
    }

    /** The tuning the mode in charge plays; null for the two modes that are a curve instead. Never both. */
    fun playing(): ParametricTuning? = when (_mode.value) {
        DesktopEqualizerMode.TONE -> _tone.value.tuning()
        DesktopEqualizerMode.GRAPHIC -> _graphic.value
        DesktopEqualizerMode.PARAMETRIC -> _tuning.value
        else -> null
    }

    /** The filters to play, empty while a mode without any is in charge. */
    fun filters(): List<ParametricFilter> = if (_enabled.value) playing()?.filters.orEmpty().filter { it.enabled } else emptyList()

    private val _graphic = MutableStateFlow(GraphicEq.clean(ParametricText.decode(persistence.string(KEY_GRAPHIC, "")) ?: ParametricTuning()))

    /** The ten graphic bands and their preamp, kept apart from the parametric tuning. */
    val graphic: StateFlow<ParametricTuning> = _graphic

    /** [save] as for [setTuning]. */
    fun setGraphic(value: ParametricTuning, save: Boolean = true) {
        _graphic.value = GraphicEq.clean(value)
        if (save) persistence.saveString(KEY_GRAPHIC, ParametricText.encode(_graphic.value))
    }

    fun setGraphicBand(band: Int, gainDb: Double, save: Boolean = true) =
        setGraphic(_graphic.value.copy(filters = GraphicEq.filters(_graphic.value.filters.map { it.gainDb }.toMutableList().also { it[band] = gainDb })), save)

    private val _tuning = MutableStateFlow(ParametricText.decode(persistence.string(KEY_TUNING, "")) ?: ParametricTuning())

    /** The parametric tab's filters and preamp. */
    val tuning: StateFlow<ParametricTuning> = _tuning

    /** [save] is off while a point is being dragged: the registry is written once, when it is let go. */
    fun setTuning(value: ParametricTuning, save: Boolean = true) {
        _tuning.value = value.copy(filters = value.filters.map(ParametricFilter::clean).take(ParametricTuning.MAX_FILTERS))
        if (save) persistence.saveString(KEY_TUNING, ParametricText.encode(_tuning.value))
    }

    private val _savedTunings = MutableStateFlow(persistence.string(KEY_TUNINGS, "").lines().mapNotNull(ParametricText::decode))

    /** Tunings kept by name, in the order they were saved. */
    val savedTunings: StateFlow<List<ParametricTuning>> = _savedTunings

    /** Keeps the tuning in charge under [name], and says which name it got: a factory preset's own is never taken. */
    fun saveTuning(name: String): String {
        val clean = ownPresetName(name.replace(Regex("[\\t\\n\\r]"), " ").trim().take(MAX_NAME), _savedTunings.value.map { it.name })
        if (clean.isEmpty()) return clean
        val graphic = _mode.value == DesktopEqualizerMode.GRAPHIC
        if (graphic) setGraphic(_graphic.value.copy(name = clean)) else setTuning(_tuning.value.copy(name = clean))
        // A graphic and a parametric tuning may share a name: saving one never takes the other.
        storeTunings(_savedTunings.value.filterNot { it.name.equals(clean, ignoreCase = true) && GraphicEq.owns(it) == graphic } + playingOrTuning())
        return clean
    }

    /** Puts on a copy of [kept] that is the listener's own to change. */
    fun duplicateTuning(kept: ParametricTuning): String {
        val copy = kept.copy(name = DesktopListeningProfiles.free("${kept.name.take(MAX_NAME - 5)} copy", _savedTunings.value.map { it.name }))
        storeTunings(_savedTunings.value + copy)
        recall(copy)
        return copy.name
    }

    private fun playingOrTuning() = if (_mode.value == DesktopEqualizerMode.GRAPHIC) _graphic.value else _tuning.value

    /** Puts a kept tuning on, in the mode it was made in. */
    fun recall(kept: ParametricTuning) {
        val graphic = GraphicEq.owns(kept)
        if (graphic) setGraphic(kept) else setTuning(kept)
        setMode(if (graphic) DesktopEqualizerMode.GRAPHIC else DesktopEqualizerMode.PARAMETRIC)
    }

    fun deleteTuning(kept: ParametricTuning) = storeTunings(_savedTunings.value - kept)

    private fun storeTunings(list: List<ParametricTuning>) {
        _savedTunings.value = list
        persistence.saveString(KEY_TUNINGS, list.joinToString("\n", transform = ParametricText::encode))
    }

    private fun readBands(): List<Float> {
        val stored = persistence.string(KEY_BANDS, "")
            .split(",")
            .mapNotNull { it.trim().toFloatOrNull() }
        // Padded rather than rejected: a file written by a build with a different band count should
        // restore the ones it does have.
        return List(EqLayout.MANUAL_COUNT) {
            stored.getOrElse(it) { 0f }.coerceIn(-EqLayout.MANUAL_RANGE_DB, EqLayout.MANUAL_RANGE_DB)
        }
    }

    private fun clampStep(value: Int) = value.coerceIn(-EqLayout.TONE_STEPS, EqLayout.TONE_STEPS)

    private const val KEY_TONE = "tone_control"
    private const val KEY_ENABLED = "equalizer_enabled"
    private const val KEY_MODE = "equalizer_mode"
    private const val KEY_TONE_X = "equalizer_tone_x"
    private const val KEY_TONE_Y = "equalizer_tone_y"
    private const val KEY_FOCUSED = "equalizer_focused"
    private const val KEY_BALANCE = "equalizer_balance"
    private const val KEY_BANDS = "equalizer_bands"
    private const val KEY_SAVED = "equalizer_saved_presets"
    private const val KEY_TUNING = "equalizer_parametric"
    private const val KEY_GRAPHIC = "equalizer_graphic"
    private const val KEY_TUNINGS = "equalizer_parametric_saved"
    private const val MAX_NAME = 32

    /** One preset a line: its name, a tab, then its gains as setBands stores them. */
    internal fun encodeSaved(list: List<SavedPreset>): String =
        list.joinToString("\n") { "${it.name}\t${it.bands.joinToString(",")}" }

    internal fun decodeSaved(text: String): List<SavedPreset> = text.lines().mapNotNull { line ->
        val name = line.substringBefore('\t', "").trim()
        val bands = line.substringAfter('\t', "").split(",").mapNotNull { it.trim().toFloatOrNull() }
        if (name.isEmpty() || bands.isEmpty()) null else SavedPreset(name, bands)
    }
}
