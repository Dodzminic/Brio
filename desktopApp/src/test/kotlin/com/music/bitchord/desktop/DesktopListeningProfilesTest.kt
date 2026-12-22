package com.music.bitchord.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopListeningProfilesTest {
    @Test
    fun `profiles are kept whole, and a damaged list is only empty`() {
        val tuning = ParametricText.encode(ParametricTuning(listOf(ParametricFilter(1, ParametricKind.PEAK, 3_000.0, 6.0, 2.0)), name = "Mine"))
        val list = DesktopListeningProfiles.EXAMPLES + ListeningProfile("IEM \"two\"", SoundSettings(equalizer = true, equalizerMode = "PARAMETRIC", tuning = tuning), "{0.0}.x", "USB DAC")
        assertEquals(list, DesktopListeningProfiles.decode(DesktopListeningProfiles.encode(list)))
        assertEquals(emptyList(), DesktopListeningProfiles.decode("{broken"))
        assertEquals(-6f, DesktopListeningProfiles.preampOf(list.last().sound), 0.01f)
    }

    @Test
    fun `names never clash`() {
        assertEquals("Pure 3", DesktopListeningProfiles.free(" pure ".trim().replaceFirstChar(Char::uppercase), listOf("pure", "Pure 2")))
        assertEquals("Profile", DesktopListeningProfiles.free("  ", emptyList()))
    }

    @Test
    fun `a profile is in use when it sounds the same, whatever the switched off stages hold`() {
        val plain = SoundSettings()
        assertTrue(plain.matches(plain.copy(toneX = 3, bands = listOf(1f, 2f), impulse = "room.wav", replayGainPreamp = 4f, customBufferMs = 77)))
        assertFalse(plain.matches(plain.copy(crossfeed = "LIGHT")))
        assertFalse(plain.copy(equalizer = true).matches(plain.copy(equalizer = true, toneX = 3)))
        assertEquals("No effects", plain.summary())
    }

    @Test
    fun `no example raises the level by itself`() {
        for (profile in DesktopListeningProfiles.EXAMPLES) {
            assertEquals(0f, profile.sound.replayGainPreamp)
            assertEquals(0f, DesktopListeningProfiles.preampOf(profile.sound))
        }
    }
}
