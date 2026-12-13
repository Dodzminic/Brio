package com.music.bitchord.desktop

import kotlin.test.Test
import kotlin.test.assertEquals

class DesktopEqualizerPresetsTest {
    @Test
    fun savedPresetsSurviveAStoreAndRead() {
        val list = listOf(
            DesktopEqualizerSettings.SavedPreset("Car, loud", listOf(3f, 1.5f, 0f, -2f, 0f, 1f, 4f)),
            DesktopEqualizerSettings.SavedPreset("Night", listOf(-1f, 0f, 0f, 0f, 0f, 0f, -3f)),
        )
        assertEquals(list, DesktopEqualizerSettings.decodeSaved(DesktopEqualizerSettings.encodeSaved(list)))
        assertEquals(emptyList(), DesktopEqualizerSettings.decodeSaved(""))
        assertEquals(emptyList(), DesktopEqualizerSettings.decodeSaved("no tab here\n\t1,2"))
    }
}
