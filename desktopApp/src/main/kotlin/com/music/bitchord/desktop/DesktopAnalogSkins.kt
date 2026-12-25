package com.music.bitchord.desktop

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** The Cassette player's looks. The mechanics are shared; only the materials differ. */
internal enum class CassetteSkin(val label: String, val blurb: String) {
    SIGNATURE("Signature", "Clear acrylic, platinum reels and champagne hubs, photographed from the original Brio cassette"),
    TRANSPARENT("Transparent", "A clear shell with the cover on its label"),
    STUDIO("Studio", "Brushed charcoal metal with a silver label"),
    CLASSIC("Classic", "Warm ivory with the cover and burgundy stripes"),
    DECK("Deck", "Seated in a graphite deck with stereo VU meters"),
}

/** The Reel-to-Reel player's looks, over the same transport and tape. */
internal enum class ReelSkin(val label: String, val blurb: String) {
    CLEAR("Clear", "Two clear reels with the cover at the hub"),
    REFERENCE("Reference", "Brushed-silver aluminium reels"),
    HERITAGE("Heritage", "Champagne-gold reels with cream labels"),
    MASTER_DECK("Master Deck", "Dark metal reels on a graphite machine with VU meters"),
}

/** Each player keeps its own skin. An unknown saved name falls back to the default look. */
internal object DesktopAnalogSkins {
    private const val KEY_CASSETTE = "cassette_skin"
    private const val KEY_REEL = "reel_skin"
    private val persistence by lazy { DesktopPersistence() }

    private val _cassette = MutableStateFlow(parse(persistence.string(KEY_CASSETTE), CassetteSkin.TRANSPARENT))
    val cassette: StateFlow<CassetteSkin> = _cassette
    private val _reel = MutableStateFlow(parse(persistence.string(KEY_REEL), ReelSkin.CLEAR))
    val reel: StateFlow<ReelSkin> = _reel

    fun setCassette(skin: CassetteSkin) {
        persistence.saveString(KEY_CASSETTE, skin.name)
        _cassette.value = skin
    }

    fun setReel(skin: ReelSkin) {
        persistence.saveString(KEY_REEL, skin.name)
        _reel.value = skin
    }

    internal inline fun <reified E : Enum<E>> parse(saved: String?, default: E): E =
        enumValues<E>().firstOrNull { it.name == saved } ?: default
}
