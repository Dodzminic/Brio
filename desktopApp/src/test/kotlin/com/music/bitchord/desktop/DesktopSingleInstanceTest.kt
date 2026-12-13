package com.music.bitchord.desktop

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopSingleInstanceTest {
    @Test
    fun secondClaimDefersToTheFirst() {
        val directory = Files.createTempDirectory("rechord-instance")
        assertTrue(DesktopSingleInstance.claim(directory), "the first launch must start")
        assertFalse(DesktopSingleInstance.claim(directory), "a second launch must hand over and exit")
    }
}
