package com.music.bitchord.desktop

/** Where each profile template starts. They say nothing of a model and change nothing about the output device. */
internal enum class ProfileTemplate(
    val label: String,
    val about: String,
    private val preset: FactoryPreset? = null,
    private val crossfeed: DesktopCrossfeed.Level = DesktopCrossfeed.Level.OFF,
    private val replayGain: DesktopVolumeLeveling.Mode = DesktopVolumeLeveling.Mode.OFF,
    private val normalize: Boolean = false,
) {
    EVERYDAY("Everyday Listening", "Evens out online songs, tone unchanged", normalize = true),
    IEM("IEM Listening", "Softer highs and light crossfeed", FactoryPreset.TREBLE_SMOOTH, DesktopCrossfeed.Level.LIGHT),
    HEADPHONES("Headphones", "Light crossfeed, album volume kept", crossfeed = DesktopCrossfeed.Level.LIGHT, replayGain = DesktopVolumeLeveling.Mode.ALBUM),
    SPEAKERS("Desktop Speakers", "Clear voices, less desk boom", FactoryPreset.VOCAL_CLARITY),
    CRITICAL("Critical Listening", "Equalizer and effects off"),
    LATE_NIGHT("Late Night", "Less bass, even volume", FactoryPreset.NIGHT, replayGain = DesktopVolumeLeveling.Mode.TRACK, normalize = true),
    ;

    /** [now] with this template's equalizer and effects. The output, balance and the other tabs' settings stay the listener's. */
    fun on(now: SoundSettings): SoundSettings {
        val leveled = replayGain != DesktopVolumeLeveling.Mode.OFF
        return now.copy(
            // Pure Mode would leave the rest out; the one template that has nothing on may keep it.
            pureMode = now.pureMode && this == CRITICAL,
            equalizer = preset != null,
            equalizerMode = if (preset != null) DesktopEqualizerMode.GRAPHIC.name else now.equalizerMode,
            graphic = preset?.let { ParametricText.encode(it.tuning) } ?: now.graphic,
            crossfeed = crossfeed.name, impulseOn = false, spatial = false,
            replayGain = replayGain.name, normalize = normalize,
            replayGainPreamp = if (leveled) 0f else now.replayGainPreamp, preventClipping = leveled || now.preventClipping,
        )
    }
}
