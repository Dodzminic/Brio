package com.music.bitchord.desktop

import com.music.bitchord.desktop.DesktopPerformanceProfile.BALANCED
import com.music.bitchord.desktop.DesktopPerformanceProfile.EFFICIENCY
import com.music.bitchord.desktop.DesktopPerformanceProfile.MAXIMUM
import java.util.prefs.Preferences
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DesktopPerformanceTest {
    private val node = Preferences.userRoot().node("brio-test-performance-${System.nanoTime()}")
    private val store = DesktopPersistence(node)

    @AfterTest
    fun drop() = node.removeNode()

    @Test
    fun aNewListenerGetsBalanced() = assertEquals(BALANCED, DesktopPerformance.saved(store))

    @Test
    fun theOldSwitchCarriesOver() {
        store.saveBoolean(DesktopPerformance.KEY_OLD_SWITCH, true)
        assertEquals(EFFICIENCY, DesktopPerformance.saved(store))
        store.saveBoolean(DesktopPerformance.KEY_OLD_SWITCH, false)
        assertEquals(BALANCED, DesktopPerformance.saved(store))
    }

    @Test
    fun theChoiceSurvivesARestartAndAnOlderBrioStillReadsIt() {
        DesktopPerformanceProfile.entries.forEach { profile ->
            DesktopPerformance.save(profile, store)
            assertEquals(profile, DesktopPerformance.saved(store))
            assertEquals(profile == EFFICIENCY, store.boolean(DesktopPerformance.KEY_OLD_SWITCH, false))
        }
    }

    @Test
    fun aProfileFromALaterVersionFallsBackToTheSwitch() {
        store.saveString(DesktopPerformance.KEY_PROFILE, "STUDIO")
        assertEquals(BALANCED, DesktopPerformance.saved(store))
    }

    @Test
    fun choosingAProfileLeavesTheOwnersOwnChoicesAlone() {
        store.saveBoolean(DesktopAppearanceSettings.KEY_GRAIN, false)
        store.saveBoolean(DesktopAppearanceSettings.KEY_LIQUID_GLASS, true)
        DesktopPerformance.save(EFFICIENCY, store)
        DesktopPerformance.save(BALANCED, store)
        assertEquals(false, store.boolean(DesktopAppearanceSettings.KEY_GRAIN, true))
        assertEquals(true, store.boolean(DesktopAppearanceSettings.KEY_LIQUID_GLASS, false))
    }

    @Test
    fun moreQualityNeverMeansLessOfAnything() {
        listOf(60, 165).forEach { hz ->
            assertTrue(EFFICIENCY.pace(hz).machineNanos > BALANCED.pace(hz).machineNanos)
            assertTrue(BALANCED.pace(hz).machineNanos >= MAXIMUM.pace(hz).machineNanos)
        }
        assertEquals(0L, MAXIMUM.pace(165).machineNanos, "Maximum moves at the screen's own rate")
        assertTrue(EFFICIENCY.coverCacheMb < BALANCED.coverCacheMb && BALANCED.coverCacheMb < MAXIMUM.coverCacheMb)
    }
}
