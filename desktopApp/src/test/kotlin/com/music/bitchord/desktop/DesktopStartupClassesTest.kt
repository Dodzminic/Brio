package com.music.bitchord.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DesktopStartupClassesTest {
    @Test
    fun theListStillFitsTheBuild() {
        val names = DesktopStartupClasses.names()
        assertTrue(names.size > 5_000, "only ${names.size} classes listed")
        val loader = javaClass.classLoader
        val gone = names.count { runCatching { Class.forName(it, false, loader) }.isFailure }
        assertTrue(gone < names.size / 5, "$gone of ${names.size} are gone: run tools/perf/startup-classes.sh")
    }

    @Test
    fun aSmallPcKeepsItsCoresForTheStart() = assertEquals(emptyList(), DesktopStartupClasses.loadAhead(cores = 2))

    @Test
    fun theHelpersFinish() = DesktopStartupClasses.loadAhead(cores = 8).forEach {
        it.join(60_000)
        assertTrue(!it.isAlive)
    }
}
