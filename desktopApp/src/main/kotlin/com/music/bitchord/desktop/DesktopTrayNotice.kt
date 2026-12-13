package com.music.bitchord.desktop

/** Tells the listener where ReChord went when it leaves the screen but keeps playing. */
internal object DesktopTrayNotice {

    @Volatile
    private var shown = false

    /** Once a session: after that the listener knows where to find it. */
    fun stillPlaying() {
        if (shown) return
        shown = true
        DesktopAwtTray.notify(
            DesktopStrings["d_still_playing_title", "ReChord is still playing"],
            DesktopStrings[
                "d_still_playing_body",
                "Click the ReChord icon by the clock to open it, or right-click it and choose Quit. Ctrl+Q quits from the window.",
            ],
        )
    }
}
