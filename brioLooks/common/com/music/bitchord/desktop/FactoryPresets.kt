package com.music.bitchord.desktop

/**
 * The ten-band settings Brio comes with: starting points for taste, not corrections measured for any headphone.
 * They live in the code, so nothing can overwrite or delete them. Every one plays with automatic headroom.
 */
internal enum class FactoryPreset(val label: String, val about: String, private vararg val gains: Double) {
    //                                                                            31   62  125  250  500   1k   2k   4k   8k  16k
    FLAT("Flat", "No change to the sound", 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0),
    BASS_BOOST("Bass Boost", "Fuller bass and kick drums", 3.5, 4.0, 3.0, 1.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0),
    SUB_BASS("Sub-Bass", "Only the deepest bass", 4.5, 2.5, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0),
    WARM("Warm", "Fuller lows, relaxed highs", 1.5, 2.0, 2.0, 1.5, 0.5, 0.0, -0.5, -1.0, -1.5, -1.5),
    VOCAL_CLARITY("Vocal Clarity", "Voices forward, less boom under them", -1.5, -1.5, -1.0, -1.0, 0.0, 1.0, 2.0, 2.0, 0.5, 0.0),
    BALANCED_V("Balanced V", "A little more bass and sparkle", 2.5, 2.5, 1.5, 0.0, -1.0, -1.0, 0.0, 1.0, 2.0, 2.0),
    TREBLE_BOOST("Treble Boost", "More air and detail", 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.5, 1.5, 3.0, 3.0),
    TREBLE_SMOOTH("Treble Smooth", "Takes the edge off sharp highs", 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, -0.5, -1.5, -2.5, -2.0),
    ROCK_METAL("Rock & Metal", "Punchy drums, clear guitars", 2.0, 3.0, 1.5, -0.5, -1.0, 0.0, 1.0, 2.0, 2.0, 1.5),
    POP("Pop", "Light bass, bright voices", 1.0, 2.0, 1.5, 0.0, -0.5, 0.5, 1.5, 1.5, 1.5, 1.0),
    JAZZ("Jazz", "Round bass, gentle cymbals", 1.0, 1.5, 1.5, 0.5, 0.0, 0.0, 0.5, 1.0, 1.0, 0.5),
    ACOUSTIC("Acoustic", "Body and string detail", 0.0, 0.5, 1.0, 0.5, 0.0, 0.5, 1.0, 1.5, 1.5, 1.0),
    ELECTRONIC("Electronic", "Deep bass, crisp highs", 3.5, 3.5, 2.0, 0.0, -1.0, 0.0, 0.5, 1.0, 2.0, 2.0),
    CLASSICAL("Classical", "Nearly flat, with a little air", 0.5, 0.5, 0.0, 0.0, 0.0, 0.0, 0.0, 0.5, 1.0, 1.5),
    NIGHT("Night Listening", "Less bass, softer highs, clear voices", -3.0, -2.5, -1.0, 0.0, 0.5, 1.0, 1.0, 0.0, -1.0, -1.5),
    ;

    val tuning = ParametricTuning(GraphicEq.filters(gains.toList()), name = label)

    companion object {
        fun named(name: String) = entries.firstOrNull { it.label.equals(name.trim(), ignoreCase = true) }
    }
}

/** The preset [live] is, of the listener's own first; null once it was changed or when it was never one. */
internal fun presetOf(live: ParametricTuning, saved: List<ParametricTuning>): ParametricTuning? {
    if (live.name.isBlank() && GraphicEq.owns(live) && live.filters.none { it.enabled }) return FactoryPreset.FLAT.tuning
    return sameName(live, saved).firstOrNull { it.filters == live.filters }
}

private fun sameName(live: ParametricTuning, saved: List<ParametricTuning>) =
    (saved + FactoryPreset.entries.map { it.tuning }).filter { it.name == live.name && GraphicEq.owns(it) == GraphicEq.owns(live) }

/** What to call [live] on screen. */
internal fun presetTitle(live: ParametricTuning, saved: List<ParametricTuning>): String = when {
    live.name.isBlank() -> if (live.filters.none { it.enabled }) "Flat" else "Not saved"
    presetOf(live, saved) != null || sameName(live, saved).isEmpty() -> live.name
    else -> "${live.name} (changed)"
}

/** The name to keep a tuning under: a factory name stays the factory's, unless the listener's own already had it. */
internal fun ownPresetName(wanted: String, taken: List<String>): String =
    if (FactoryPreset.named(wanted) != null && taken.none { it.equals(wanted.trim(), ignoreCase = true) }) "${wanted.trim()} (mine)" else wanted.trim()

/** One of the listener's own presets, whichever tab it was made in. */
internal class OwnPreset(val name: String, val kind: String, val on: Boolean, val use: () -> Unit, val delete: () -> Unit, val duplicate: (() -> Unit)?)

