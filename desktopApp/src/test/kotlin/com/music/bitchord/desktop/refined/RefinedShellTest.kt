package com.music.bitchord.desktop.refined

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.desktop.DesktopDestination
import com.music.bitchord.desktop.DesktopPersistence
import java.util.prefs.Preferences
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RefinedShellTest {

    private val node = Preferences.userRoot().node("brio-refined-test-${System.nanoTime()}")

    @AfterTest
    fun cleanUp() = node.removeNode()

    @Test
    fun `the sidebar stays within its limits and folds when dragged well under them`() {
        val size = SidebarSize(DesktopPersistence(node))
        assertEquals(SidebarSize.DEFAULT, size.width)
        size.drag(900f)
        assertEquals(SidebarSize.MAX, size.width)
        size.drag(150f)
        assertEquals(SidebarSize.MIN, size.width)
        assertFalse(size.folded)
        size.drag(90f)
        assertTrue(size.folded)
        assertEquals(SidebarSize.MIN, size.width, "folding keeps the width to open to")
        size.drag(260f)
        assertFalse(size.folded)
    }

    @Test
    fun `the sidebar opens next time as it was left`() {
        SidebarSize(DesktopPersistence(node)).apply { drag(276f); toggle() }
        val again = SidebarSize(DesktopPersistence(node))
        assertEquals(276f, again.width)
        assertTrue(again.folded)
    }

    @Test
    fun `the shell draws at the smallest and a common size`() {
        for ((name, width, height) in listOf(Triple("shell-1280", 1280, 720), Triple("shell-900", 900, 600))) {
            val png = refinedPicture(name, width, height) {
                val tokens = BrioTokens()
                Box {
                    RefinedAtmosphere(null, transparentBase = false)
                    Row {
                        if (width > 980) Box(Modifier.padding(8.dp).clip(tokens.shapeLarge).background(tokens.panel)) { RefinedSidebar(sidebar()) }
                        Column { RefinedTopBar(topBar(compact = width < 980)) }
                    }
                }
            }
            assertTrue(png.size > 10_000)
        }
    }

    private fun sidebar() = RefinedSidebarArgs(
        DesktopDestination.LIBRARY, true, false,
        listOf(
            ShelfItem("Liked Music", "", null, null, "VLLM"),
            ShelfItem("A playlist with quite a long name to it", "", null, null, "VL1"),
        ),
        emptyList(), "VL1", {}, {}, {}, {}, {},
    )

    private fun topBar(compact: Boolean) = RefinedTopBarArgs(
        compact, "", {}, {}, false, {}, true, {}, false, {}, null, {}, 0.6f, {}, {}, {}, {}, null,
    )
}
