package com.music.bitchord.desktop

import com.music.bitchord.data.settings.NowPlayingLayout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopModernPlayerTest {

    @Test
    fun `Modern is Classic with the cover running edge to edge`() {
        val modern = DesktopPlayerStyle.valueOf("MODERN")
        assertEquals(NowPlayingLayout.DEFAULT, modern.layout)
        assertTrue(modern.look.landscapeHeroArt == true)
        assertNull(modern.look.artworkContent)
    }

    @Test
    fun `only Modern asks for the hero cover`() {
        DesktopPlayerStyle.entries.filter { it.name != "MODERN" }
            .forEach { assertTrue(it.look.landscapeHeroArt != true, "${it.name} should keep its sleeve") }
    }
}
