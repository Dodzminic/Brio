package com.music.bitchord

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RecentTest {
    @Test fun `the one not used for longest goes first`() {
        val recent = Recent<String, Int>(2)
        recent["a"] = 1
        recent["b"] = 2
        assertEquals(1, recent["a"])
        recent["c"] = 3
        assertNull(recent["b"])
        assertEquals(listOf<Int?>(1, 3), listOf(recent["a"], recent["c"]))
        recent["c"] = 4
        assertEquals(2 to 4, recent.size to recent["c"])
    }
}
