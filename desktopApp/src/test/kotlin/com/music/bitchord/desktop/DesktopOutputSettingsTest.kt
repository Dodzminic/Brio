package com.music.bitchord.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopOutputSettingsTest {

    @Test
    fun `each device keeps its own settings and unset ones stay unset`() {
        val all = linkedMapOf(
            "{0.0.0}.{a}" to OutputDeviceSettings(exclusive = true, buffer = OutputBuffer.CUSTOM, customMs = 80),
            "{0.0.0}.{b}" to OutputDeviceSettings(buffer = OutputBuffer.STABLE),
        )
        assertEquals(all, OutputDeviceSettings.decode(OutputDeviceSettings.encode(all)))
        assertNull(OutputDeviceSettings.decode(OutputDeviceSettings.encode(all))["{0.0.0}.{b}"]?.exclusive)
    }

    @Test
    fun `damaged saved settings are skipped, not trusted`() {
        val read = OutputDeviceSettings.decode("\n\tTRUE\nx\tmaybe\tNOPE\tten\ny\ttrue\tLOW_LATENCY\t999999")
        assertEquals(setOf("y"), read.keys)
        assertEquals(OutputDeviceSettings.MAX_MS, read.getValue("y").customMs)
    }

    @Test
    fun `only the most recent devices are kept`() {
        val many = (1..60).associate { "d$it" to OutputDeviceSettings(exclusive = true) }
        val kept = OutputDeviceSettings.decode(OutputDeviceSettings.encode(many))
        assertEquals(OutputDeviceSettings.MAX_DEVICES, kept.size)
        assertTrue("d60" in kept && "d1" !in kept)
    }

    @Test
    fun `automatic asks for nothing and custom stays inside safe lengths`() {
        assertEquals(0, bufferMillis(OutputBuffer.AUTOMATIC, 500))
        assertEquals(OutputDeviceSettings.MIN_MS, bufferMillis(OutputBuffer.CUSTOM, 1))
        assertEquals(OutputDeviceSettings.MAX_MS, bufferMillis(OutputBuffer.CUSTOM, 90_000))
    }

    @Test
    fun `leaving out a stage that held the music down is called louder`() {
        val quiet = details(hardware = false, percent = 20)
        assertEquals(3, DesktopPureMode.louder(-8f, -6f, quiet, alreadyExclusive = false).size)
        assertEquals(8f, DesktopPureMode.louder(-8f, 0f, null, alreadyExclusive = true).single().db)
        assertTrue(DesktopPureMode.louder(4f, 0f, details(hardware = true, percent = 20), alreadyExclusive = false).isEmpty())
        assertTrue(DesktopPureMode.louder(null, 0f, quiet, alreadyExclusive = true).isEmpty())
        assertTrue(DesktopPureMode.louder(null, 0f, details(hardware = null, percent = 20), alreadyExclusive = false).isEmpty())
    }

    @Test
    fun `a real device answers for itself without being opened`() {
        // Only where there is a sound device; nothing is played.
        if (!DesktopPlatform.isWindows || !DesktopWindowsAudio.isAvailable) return
        val devices = DesktopWindowsAudio.devices().orEmpty()
        for (device in devices) {
            val details = assertNotNull(DesktopWindowsAudio.details(device.id))
            val probe = assertNotNull(DesktopWindowsAudio.probe(device.id))
            println("device: $details\n  $probe")
            assertEquals(device.id, details.id)
            assertTrue(details.volumePercent == null || details.volumePercent in 0..100)
        }
    }

    private fun details(hardware: Boolean?, percent: Int) =
        DesktopWindowsAudio.Details("id", null, null, null, null, null, null, hardware, percent, null)
}
