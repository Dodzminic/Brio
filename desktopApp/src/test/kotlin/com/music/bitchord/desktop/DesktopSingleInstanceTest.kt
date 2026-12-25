package com.music.bitchord.desktop

import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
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

    @Test
    fun theInstallerCanAskTheRunningCopyToQuit() {
        val directory = Files.createTempDirectory("rechord-instance")
        val asked = CountDownLatch(1)
        val before = DesktopSingleInstance.onQuit
        DesktopSingleInstance.onQuit = asked::countDown
        try {
            assertTrue(DesktopSingleInstance.claim(directory))
            assertTrue(DesktopSingleInstance.askToQuit(directory))
            assertTrue(asked.await(5, TimeUnit.SECONDS), "the running copy must hear it")
            assertFalse(DesktopSingleInstance.askToQuit(Files.createTempDirectory("rechord-none")), "nobody there to ask")
        } finally {
            DesktopSingleInstance.onQuit = before
        }
    }
}
