package com.music.bitchord.ui.screens

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals

class BrioPagesTest {
    @Test
    fun `tiles fill a page without ever being too narrow`() {
        assertEquals(1, tilesAcross(288.dp, 150.dp, 4)) // the smallest phone keeps names whole
        assertEquals(2, tilesAcross(379.dp, 150.dp, 4))
        assertEquals(4, tilesAcross(1200.dp, 150.dp, 4))
        assertEquals(1, tilesAcross(0.dp, 150.dp, 4))
    }
}
