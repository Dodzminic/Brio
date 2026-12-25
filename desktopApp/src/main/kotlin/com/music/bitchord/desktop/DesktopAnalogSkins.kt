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

/** The materials the Signature cassette comes in; each has its own rendered pictures. */
internal enum class SignatureFinish(val label: String) {
    PLATINUM("Platinum"),
    GRAPHITE("Graphite"),
    CHAMPAGNE("Champagne"),
    BLACK("Brushed Black"),
    FROSTED("Frosted Clear"),
    ;

    val folder get() = name.lowercase()
}

/** The Reel-to-Reel player's looks, over the same transport and tape. */
internal enum class ReelSkin(val label: String, val blurb: String) {
    SIGNATURE("Signature", "Brushed metal reels with the cover on their labels, photographed from Brio's own 3D model"),
    CLEAR("Clear", "Two clear reels with the cover at the hub"),
    REFERENCE("Reference", "Brushed-silver aluminium reels"),
    HERITAGE("Heritage", "Champagne-gold reels with cream labels"),
    MASTER_DECK("Master Deck", "Dark metal reels on a graphite machine with VU meters"),
}

/** The record on a turntable: the one its player style has always had, or the rendered one. */
internal enum class RecordSkin(val label: String, val blurb: String) {
    ORIGINAL("Original", "The record this style has always had"),
    SIGNATURE("Signature", "Fine grooves with the cover on the label, photographed from Brio's own 3D model"),
}

/** The skins that differ inside a machine. Deck is a housing of its own, and draws the Transparent cassette there. */
internal val hardwareCassettes = CassetteSkin.entries - CassetteSkin.DECK

/** Metal reels only: a machine turns Clear into Reference. */
internal val hardwareReels = ReelSkin.entries - ReelSkin.CLEAR

internal val CassetteSkin.inMachine get() = if (this == CassetteSkin.DECK) CassetteSkin.TRANSPARENT else this
internal val ReelSkin.inMachine get() = if (this == ReelSkin.CLEAR) ReelSkin.REFERENCE else this

/** Each player keeps its own skin. An unknown saved name falls back to the default look. */
internal object DesktopAnalogSkins {
    private const val KEY_CASSETTE = "cassette_skin"
    private const val KEY_REEL = "reel_skin"
    private const val KEY_FINISH = "signature_finish"
    private val persistence by lazy { DesktopPersistence() }

    private val _cassette = MutableStateFlow(parse(persistence.string(KEY_CASSETTE), CassetteSkin.TRANSPARENT))
    val cassette: StateFlow<CassetteSkin> = _cassette
    private val _reel = MutableStateFlow(parse(persistence.string(KEY_REEL), ReelSkin.CLEAR))
    val reel: StateFlow<ReelSkin> = _reel
    private val _finish = MutableStateFlow(parse(persistence.string(KEY_FINISH), SignatureFinish.PLATINUM))
    val finish: StateFlow<SignatureFinish> = _finish

    private const val KEY_RECORD = "record_skin"
    private val _record = MutableStateFlow(parse(persistence.string(KEY_RECORD), RecordSkin.ORIGINAL))
    val record: StateFlow<RecordSkin> = _record

    fun setRecord(skin: RecordSkin) {
        persistence.saveString(KEY_RECORD, skin.name)
        _record.value = skin
    }

    fun setCassette(skin: CassetteSkin) {
        persistence.saveString(KEY_CASSETTE, skin.name)
        _cassette.value = skin
    }

    fun setReel(skin: ReelSkin) {
        persistence.saveString(KEY_REEL, skin.name)
        _reel.value = skin
    }

    fun setFinish(finish: SignatureFinish) {
        persistence.saveString(KEY_FINISH, finish.name)
        _finish.value = finish
    }

    internal inline fun <reified E : Enum<E>> parse(saved: String?, default: E): E =
        enumValues<E>().firstOrNull { it.name == saved } ?: default
}
