package com.music.bitchord.desktop

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopCrashReportTest {

    @Test
    fun `a crash file names the startup stage and is written once per error`() {
        val home = Files.createTempDirectory("brio-crash-test")
        val realHome = System.getProperty("user.home")
        System.setProperty("user.home", home.toString())
        try {
            DesktopCrashReport.stage = "services"
            val error = IllegalStateException("boom")
            val file = assertNotNull(DesktopCrashReport.write(error, "main"))
            assertTrue(file.startsWith(home))
            val text = Files.readString(file)
            assertTrue("Startup stage: services" in text, text)
            assertTrue("Install folder has non-English letters:" in text, text)
            assertTrue("IllegalStateException: boom" in text, text)
            // The same error reaching the default handler on the way out is not saved twice.
            assertNull(DesktopCrashReport.write(error, "main"))
            assertEquals(1, Files.list(file.parent).use { files -> files.filter { "crash-" in it.fileName.toString() }.count() })
        } finally {
            System.setProperty("user.home", realHome)
        }
    }
}
