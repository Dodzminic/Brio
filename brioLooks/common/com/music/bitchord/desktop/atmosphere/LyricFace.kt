package com.music.bitchord.desktop.atmosphere

internal enum class FaceKind(val label: String) {
    SANS("Modern sans"), SERIF("Elegant serif"), GOTHIC("Gothic and blackletter"), METAL("Heavy metal"), CONDENSED("Condensed"), HAND("Handwritten"),
    VINTAGE("Vintage"), MONO("Digital and monospace"), PUNK("Punk and grunge"), OWN("My fonts"),
}

/** One font the lyrics can wear. [id] is what a preset remembers. */
internal class LyricFace(val id: String, val label: String, val kind: FaceKind)

/** The fonts that come with Brio, under free licences (see resources/lyricfonts). */
internal val BRIO_FACES = listOf(
    LyricFace("inter", "Inter", FaceKind.SANS),
    LyricFace("playfair-display", "Playfair Display", FaceKind.SERIF),
    LyricFace("manufacturing-consent", "Manufacturing Consent", FaceKind.GOTHIC),
    LyricFace("grenze-gotisch", "Grenze Gotisch", FaceKind.GOTHIC),
    LyricFace("pirata-one", "Pirata One", FaceKind.GOTHIC),
    LyricFace("metal-mania", "Metal Mania", FaceKind.METAL),
    LyricFace("anton", "Anton", FaceKind.CONDENSED),
    LyricFace("caveat", "Caveat", FaceKind.HAND),
    LyricFace("limelight", "Limelight", FaceKind.VINTAGE),
    LyricFace("righteous", "Righteous", FaceKind.VINTAGE),
    LyricFace("share-tech-mono", "Share Tech Mono", FaceKind.MONO),
    LyricFace("permanent-marker", "Permanent Marker", FaceKind.PUNK),
)
