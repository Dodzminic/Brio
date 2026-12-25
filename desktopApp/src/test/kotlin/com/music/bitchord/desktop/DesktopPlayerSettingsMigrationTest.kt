package com.music.bitchord.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Settings saved by earlier versions, read by this one. Nothing here touches the listener's own. */
class DesktopPlayerSettingsMigrationTest {
    private fun saved(vararg values: Pair<String, String>): (String) -> String? = mapOf(*values)::get

    @Test
    fun `Pulse becomes Poster with its edge moving as it did`() {
        val old = saved("now_playing_style" to "PULSE")
        assertEquals(DesktopPlayerStyle.POSTER, savedPlayerStyle(old))
        val edge = PosterEdge.load(old)
        assertTrue(edge.pulse)
        assertEquals(2.6f, edge.boost)
        assertEquals(1f, edge.pace)
        assertFalse(PosterEdge.load(saved("now_playing_style" to "POSTER")).pulse)
        assertFalse(PosterEdge.load(saved()).pulse)
    }

    @Test
    fun `a style saved as a layout before there were styles still counts`() {
        assertEquals(DesktopPlayerStyle.VINYL, savedPlayerStyle(saved("now_playing_layout" to "VINYL")))
        assertEquals(DesktopPlayerStyle.CLASSIC, savedPlayerStyle(saved("now_playing_style" to "GONE")))
    }

    @Test
    fun `what all machines shared stands for each until it has its own`() {
        val old = mapOf("hardware_glass" to "CLEAR", "hardware_speed" to "QUICK", "hardware_sounds" to "on", "hardware_sound_level" to "60")
        for (device in HardwareDevice.entries) {
            assertEquals(
                MachineSettings(glass = CoverGlass.CLEAR, speed = HardwareSpeed.QUICK, sounds = true, soundLevel = 60),
                MachineSettings.load(device, old::get),
            )
        }
        val store = old.toMutableMap()
        val own = MachineSettings(MachineLook.SIGNATURE, MachineFinish.CHAMPAGNE, CoverGlass.FROSTED, HardwareSpeed.INSTANT, false, 5, SpeakerGrille.CLASSIC, false, 90)
        own.save(HardwareDevice.BOOMBOX, store::put)
        assertEquals(own, MachineSettings.load(HardwareDevice.BOOMBOX, store::get))
        assertEquals(CoverGlass.CLEAR, MachineSettings.load(HardwareDevice.CASSETTE, store::get).glass)
    }

    @Test
    fun `the Signature cassette keeps the deck it came with, and later goes its own way`() {
        val old = mapOf("cassette_skin" to "SIGNATURE")
        assertEquals(MachineLook.SIGNATURE, MachineSettings.load(HardwareDevice.CASSETTE, old::get).look)
        assertEquals(MachineLook.ORIGINAL, MachineSettings.load(HardwareDevice.BOOMBOX, old::get).look)
        assertEquals(MachineLook.ORIGINAL, MachineSettings.load(HardwareDevice.CASSETTE, saved("cassette_skin" to "STUDIO")).look)
        val split = old + ("machine_CASSETTE_look" to "ORIGINAL")
        assertEquals(MachineLook.ORIGINAL, MachineSettings.load(HardwareDevice.CASSETTE, split::get).look)
    }

    @Test
    fun `each player keeps its own display mode`() {
        val read = saved("display_mode" to "HARDWARE", "display_mode_VINYL" to "STANDARD")
        assertEquals(DisplayMode.HARDWARE, savedDisplayMode(DesktopPlayerStyle.TURNTABLE, read))
        assertEquals(DisplayMode.STANDARD, savedDisplayMode(DesktopPlayerStyle.VINYL, read))
    }
}
