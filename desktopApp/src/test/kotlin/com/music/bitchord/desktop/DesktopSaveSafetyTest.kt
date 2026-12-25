package com.music.bitchord.desktop

import java.util.prefs.Preferences
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Saved playlists must survive a save that is cut off, and entries this version cannot read. Test node only. */
class DesktopSaveSafetyTest {

    private val node: Preferences = Preferences.userRoot().node("com.music.bitchord.desktop.test.savesafety")

    @AfterTest
    fun tearDown() {
        runCatching { node.removeNode() }
    }

    @Test
    fun `a save cut off while overwriting still reads back whole`() {
        DesktopPreferenceChunks.write(node, "playlists", "old")
        // What a crash mid-save leaves: the complete copy marked done, the real value half written.
        node.put("playlists~saving.0", "new value")
        node.put("playlists~saving.done", "9")
        node.put("playlists.0", "new va")

        assertEquals("new value", DesktopPreferenceChunks.read(node, "playlists"))
    }

    @Test
    fun `a save cut off before the copy was complete keeps the old value`() {
        DesktopPreferenceChunks.write(node, "playlists", "old")
        node.put("playlists~saving.0", "half")

        assertEquals("old", DesktopPreferenceChunks.read(node, "playlists"))
    }

    @Test
    fun `a finished save leaves no copy behind`() {
        assertTrue(DesktopPreferenceChunks.write(node, "playlists", "value"))

        assertEquals("value", DesktopPreferenceChunks.read(node, "playlists"))
        assertNull(node.get("playlists~saving.0", null))
        assertNull(node.get("playlists~saving.done", null))
    }

    @Test
    fun `an unreadable playlist is kept on the next save and the old value is backed up`() {
        val store = DesktopPersistence(node)
        store.savePlaylists(listOf(DesktopPlaylist(id = "a", title = "Mine")))
        val before = DesktopPreferenceChunks.read(node, "playlists")!!
        DesktopPreferenceChunks.write(node, "playlists", "$before\n%%damaged%%")

        // The damaged entry is not shown, and saving what is shown does not delete it.
        assertEquals(listOf("Mine"), store.playlists().map { it.title })
        store.savePlaylists(store.playlists() + DesktopPlaylist(id = "b", title = "New"))

        val saved = DesktopPreferenceChunks.read(node, "playlists")!!
        assertTrue("%%damaged%%" in saved, saved)
        assertEquals(listOf("Mine", "New"), store.playlists().map { it.title })
        assertEquals("$before\n%%damaged%%", DesktopPreferenceChunks.read(node, "playlists_backup"))
    }

    @Test
    fun `an unreadable song inside a playlist is kept on the next save`() {
        val store = DesktopPersistence(node)
        store.savePlaylists(listOf(DesktopPlaylist(id = "a", title = "Mine")))
        DesktopPreferenceChunks.write(node, "playlists", DesktopPreferenceChunks.read(node, "playlists")!! + "damagedsong")

        val read = store.playlists().single()
        assertTrue(read.songs.isEmpty())
        store.savePlaylists(listOf(read.copy(title = "Renamed")))

        assertTrue(DesktopPreferenceChunks.read(node, "playlists")!!.endsWith("damagedsong"))
        assertEquals(listOf("damagedsong"), store.playlists().single().unreadableSongs)
    }

    private val sourcesKey = if (DesktopPlatform.isWindows) "source_configs_dpapi_v1" else "source_configs"

    private fun addon(id: String) = DesktopSourceConfig(id, DesktopSourceKind.ADDON, label = id, baseUrl = "https://$id.example")

    private fun DesktopPersistence.added() = sourceConfigs().filter { it.isUserAdded }.map { it.id }

    @Test
    fun `sources that cannot be read are set aside by a save and come back when they can`() {
        val store = DesktopPersistence(node)
        store.saveSourceConfigs(listOf(addon("first"), addon("second")))
        val good = DesktopPreferenceChunks.read(node, sourcesKey)!!
        DesktopPreferenceChunks.write(node, sourcesKey, "unreadable")

        // Only the built-in ones show, and a change is made in Settings.
        assertEquals(emptyList(), store.added())
        store.saveSourceConfigs(store.sourceConfigs() + addon("third"))
        assertEquals("unreadable", DesktopPreferenceChunks.read(node, "source_configs_unreadable"))
        assertEquals(listOf("third"), store.added())

        // Windows can read it again.
        DesktopPreferenceChunks.write(node, "source_configs_unreadable", good)
        assertEquals(setOf("first", "second", "third"), store.added().toSet())
        assertNull(DesktopPreferenceChunks.read(node, "source_configs_unreadable"))

        // One removed afterwards stays removed.
        store.saveSourceConfigs(store.sourceConfigs().filterNot { it.id == "first" })
        assertEquals(setOf("second", "third"), store.added().toSet())
    }

    @Test
    fun `an ordinary save sets nothing aside`() {
        val store = DesktopPersistence(node)
        store.saveSourceConfigs(listOf(addon("first")))
        store.saveSourceConfigs(listOf(addon("second")))

        assertEquals(listOf("second"), store.added())
        assertNull(DesktopPreferenceChunks.read(node, "source_configs_unreadable"))
    }
}
