package com.music.bitchord.lab

/** The four shapes a window can have. Only the window counts: half a tablet is a phone, an opened folding phone is a tablet. */
internal enum class LabForm(val rail: Boolean, val beside: Boolean) {
    PHONE(rail = false, beside = false),
    PHONE_WIDE(rail = true, beside = true),
    TABLET(rail = true, beside = false),
    TABLET_WIDE(rail = true, beside = true);

    companion object {
        fun of(width: Float, height: Float): LabForm = when {
            height < 480 && width > height -> PHONE_WIDE
            width < 600 -> PHONE
            width < 900 -> TABLET
            else -> TABLET_WIDE
        }
    }
}
