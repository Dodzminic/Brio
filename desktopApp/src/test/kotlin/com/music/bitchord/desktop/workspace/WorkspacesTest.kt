package com.music.bitchord.desktop.workspace

import com.music.bitchord.desktop.DesktopDestination
import com.music.bitchord.desktop.DesktopPersistence
import java.nio.file.Files
import java.util.prefs.Preferences
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.builtins.serializer

class WorkspacesTest {
    private val node = Preferences.userRoot().node("brio-workspace-test-${System.nanoTime()}")
    private val store = DesktopPersistence(node)

    @AfterTest
    fun clean() = node.removeNode()

    @Test
    fun `the first start keeps the wordmark a look has been showing`() {
        assertEquals(BrioWorkspace.BRIO, Workspaces(store, studioLook = false).current)
        assertEquals(BrioWorkspace.STUDIO, Workspaces(store, studioLook = true).current)
    }

    @Test
    fun `brio opens where it was closed, unless one workspace was chosen to start in`() {
        Workspaces(store, false).open(BrioWorkspace.RESOLVE)
        assertEquals(BrioWorkspace.RESOLVE, Workspaces(store, false).current)
        Workspaces(store, false).startIn(BrioWorkspace.METADATA)
        Workspaces(store, false).open(BrioWorkspace.STUDIO)
        assertEquals(BrioWorkspace.METADATA, Workspaces(store, false).current)
        Workspaces(store, false).startIn(null)
        assertEquals(BrioWorkspace.STUDIO, Workspaces(store, false).current)
        store.saveString(Workspaces.KEY_LAST, "something newer")
        assertEquals(BrioWorkspace.BRIO, Workspaces(store, false).current)
    }

    @Test
    fun `a listening page opens in the listening workspace last used`() {
        val spaces = Workspaces(store, false)
        spaces.open(BrioWorkspace.STUDIO)
        spaces.open(BrioWorkspace.METADATA)
        assertEquals(BrioWorkspace.STUDIO, spaces.homeOf(DesktopDestination.SEARCH, listeningPage = true))
        assertEquals(BrioWorkspace.METADATA, spaces.homeOf(DesktopDestination.METADATA_ALBUMS, listeningPage = false))
    }

    @Test
    fun `every page belongs to one workspace and is in its sidebar`() {
        assertTrue(BrioWorkspace.BRIO.places.isEmpty() && BrioWorkspace.STUDIO.places.isEmpty())
        assertEquals(DesktopDestination.entries.filter { it.workspace != null }, BrioWorkspace.entries.flatMap { it.places }.map { it.destination })
        assertEquals(listOf(DesktopDestination.LISTEN_NOW, DesktopDestination.LISTEN_NOW, DesktopDestination.METADATA, DesktopDestination.RESOLVE), BrioWorkspace.entries.map { it.first })
    }

    @Test
    fun `a diary keeps its newest lines and passes over a broken one`() {
        val folder = Files.createTempDirectory("brio-diary")
        try {
            val file = folder.resolve("in/diary.jsonl")
            val diary = JsonLines(file, String.serializer(), 10)
            assertTrue(diary.read().isEmpty())
            repeat(40) { diary.add("entry $it") }
            assertEquals("entry 39", diary.read().first())
            assertTrue(diary.read().size in 10..15, "${diary.read().size}")
            Files.writeString(file, Files.readString(file) + "{cut off")
            assertEquals("entry 39", diary.read().first())
            diary.keep { it != "entry 39" }
            assertEquals("entry 38", diary.read().first())
            diary.clear()
            assertTrue(diary.read().isEmpty())
            assertNull(JsonLines(null, String.serializer(), 5).also { it.add("x") }.read().firstOrNull())
        } finally {
            folder.toFile().deleteRecursively()
        }
    }
}
