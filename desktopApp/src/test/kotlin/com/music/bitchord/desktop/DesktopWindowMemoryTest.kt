package com.music.bitchord.desktop

import java.awt.Rectangle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DesktopWindowMemoryTest {
    @Test fun savedPlacementReadsBack() {
        val saved = DesktopWindowMemory.Saved(Rectangle(-1200, 40, 1525, 975), maximized = true)
        assertEquals(saved, DesktopWindowMemory.parse(DesktopWindowMemory.format(saved)))
    }

    @Test fun damagedValuesAreIgnored() {
        assertNull(DesktopWindowMemory.parse(null))
        assertNull(DesktopWindowMemory.parse(""))
        assertNull(DesktopWindowMemory.parse("10,10,800"))
        assertNull(DesktopWindowMemory.parse("10,10,0,600,false"))
        assertNull(DesktopWindowMemory.parse("10,10,800,600,maybe"))
    }
}
