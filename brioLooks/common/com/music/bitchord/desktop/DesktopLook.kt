package com.music.bitchord.desktop

/** What the window wears. All run on the same playback, library and account. */
internal enum class DesktopLook(val label: String, val about: String) {
    REFINED("Refined", "Clean, dark and quiet. Brio's standard look"),
    ORIGINAL("Original", "The layout Brio had before"),
    LIQUID_GLASS("Liquid Glass", "Clear panels with lit edges over the album's colors"),
    WALLPAPER("Frosted Wallpaper", "Your Windows wallpaper behind frosted panels"),
    // Named for what it does since Brio Studio has an Atmosphere of its own; what is saved keeps the old name.
    ATMOSPHERE("Cover Color", "Deep, sandy color from the music around you"),
    GRAPHITE("Graphite", "Matte charcoal and satin silver, like fine audio gear"),
    PORCELAIN("Porcelain", "Warm ivory with dark lettering"),
    ;

    /** Refined's layout, which every look but Original stands on. */
    val refined: Boolean get() = this != ORIGINAL

    /** One of the BRIO Studio collection. */
    val studio: Boolean get() = refined && this != REFINED

    companion object {
        /** Refined unless Original was chosen; a value from another version falls back to Refined. */
        fun saved(store: DesktopPersistence): DesktopLook =
            entries.firstOrNull { it.name == store.string(DesktopAppearanceSettings.KEY_LOOK, REFINED.name) } ?: REFINED
    }
}
