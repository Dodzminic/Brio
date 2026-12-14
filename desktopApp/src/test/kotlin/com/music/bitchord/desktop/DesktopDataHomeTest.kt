package com.music.bitchord.desktop

import java.util.UUID
import java.util.prefs.Preferences
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DesktopDataHomeTest {
    // A throwaway parent stands in for the user root, so the real settings are never touched.
    private val root: Preferences = Preferences.userRoot().node("rechord-test-${UUID.randomUUID()}")

    @AfterTest
    fun cleanUp() = root.removeNode()

    @Test
    fun copiesSharedSettingsOnceAndLeavesThemInPlace() {
        root.node("com.music.bitchord.desktop").apply { put("volume.0", "0.5"); node("child").put("k", "v") }
        root.node("com.music.bitchord.desktop.stats").put("plays", "7")

        DesktopDataHome.migrateLegacyPreferences(root)

        val own = root.node(DesktopDataHome.PREFS_NODE)
        assertEquals("0.5", own.get("volume.0", null))
        assertEquals("v", own.node("child").get("k", null))
        assertEquals("7", root.node(DesktopDataHome.STATS_NODE).get("plays", null))
        assertEquals("0.5", root.node("com.music.bitchord.desktop").get("volume.0", null), "BitChord's copy stays")

        // Later changes on either side never flow across again.
        root.node("com.music.bitchord.desktop").put("volume.0", "0.9")
        own.remove("volume.0")
        DesktopDataHome.migrateLegacyPreferences(root)
        assertNull(own.get("volume.0", null))
    }

    @Test
    fun fillsInMissingSettingsButNeverOverwritesOnesReChordHas() {
        root.node("com.music.bitchord.desktop").apply {
            put("volume.0", "0.5"); put("queue.0", "[a]"); put("history.0", "old-part-1"); put("history.1", "old-part-2")
        }
        root.node(DesktopDataHome.PREFS_NODE).apply { put("volume.0", "0.2"); put("history.0", "new") }

        DesktopDataHome.migrateLegacyPreferences(root)

        assertEquals("0.2", root.node(DesktopDataHome.PREFS_NODE).get("volume.0", null))
        assertEquals("[a]", root.node(DesktopDataHome.PREFS_NODE).get("queue.0", null))
        assertNull(root.node(DesktopDataHome.PREFS_NODE).get("history.1", null), "a split value is never mixed")
    }
}
