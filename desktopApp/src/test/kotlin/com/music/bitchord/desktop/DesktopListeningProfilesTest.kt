package com.music.bitchord.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopListeningProfilesTest {
    @Test
    fun `profiles are kept whole, and a damaged list is only empty`() {
        val tuning = ParametricText.encode(ParametricTuning(listOf(ParametricFilter(1, ParametricKind.PEAK, 3_000.0, 6.0, 2.0)), name = "Mine"))
        val list = ProfileTemplate.entries.map { ListeningProfile(it.label, it.on(SoundSettings())) } + ListeningProfile("IEM \"two\"", SoundSettings(equalizer = true, equalizerMode = "PARAMETRIC", tuning = tuning), "{0.0}.x", "USB DAC")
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
    fun `no template raises the level by itself`() {
        for (template in ProfileTemplate.entries) {
            val sound = template.on(SoundSettings(replayGainPreamp = 9f, preventClipping = false))
            if (sound.replayGain != "OFF") { assertEquals(0f, sound.replayGainPreamp); assertTrue(sound.preventClipping) }
            val lift = if (sound.equalizer) ParametricText.decode(sound.graphic)!!.peakDb() else 0.0
            assertTrue(DesktopListeningProfiles.preampOf(sound) + lift <= 0.01, template.label)
        }
    }

    @Test
    fun `a template leaves the output and the listener's own settings alone`() {
        val mine = SoundSettings(
            exclusive = true, buffer = "CUSTOM", customBufferMs = 77, toneX = 3, bands = listOf(1f, 2f), balance = 0.2f, impulseOn = true, impulse = "room.wav",
            tuning = ParametricText.encode(ParametricTuning(listOf(ParametricFilter(1, ParametricKind.PEAK, 3_000.0, 6.0, 2.0)), name = "Mine")),
        )
        for (template in ProfileTemplate.entries) {
            val sound = template.on(mine)
            assertEquals(listOf(true, "CUSTOM", 77, 3, mine.bands, 0.2f, "room.wav", mine.tuning), listOf(sound.exclusive, sound.buffer, sound.customBufferMs, sound.toneX, sound.bands, sound.balance, sound.impulse, sound.tuning))
            assertFalse(sound.impulseOn)
            assertEquals(template == ProfileTemplate.CRITICAL, template.on(mine.copy(pureMode = true)).pureMode)
        }
        assertEquals(6, ProfileTemplate.entries.map { it.on(mine).copy(graphic = "") to it.on(mine).graphic }.distinct().size, "each is its own")
    }

    @Test
    fun `a template is offered until there is a profile of its name`() {
        val taken = listOf(ListeningProfile("late night", SoundSettings()))
        assertEquals(ProfileTemplate.entries - ProfileTemplate.LATE_NIGHT, DesktopListeningProfiles.templatesLeft(taken))
    }

    @Test
    fun `profiles from before the templates still read`() {
        val old = """[{"name":"Everyday","sound":{"normalize":true}},{"name":"IEM Tuning","sound":{"equalizer":true,"equalizerMode":"PARAMETRIC"},"device":"x","deviceName":"USB DAC"}]"""
        assertEquals(listOf("Everyday", "IEM Tuning"), DesktopListeningProfiles.decode(old).map { it.name })
        assertEquals("USB DAC", DesktopListeningProfiles.decode(old)[1].deviceName)
    }
}
