package com.music.bitchord.desktop

import kotlin.test.Test
import kotlin.test.assertEquals

class DesktopLocalTagsTest {
    @Test
    fun readsNumbersInEitherForm() {
        val tags = DesktopLocalTags.parse(listOf("Iris", "Goo Goo Dolls", "Dizzy Up the Girl", "11/13", "01"))
        assertEquals(DesktopLocalTagSet("Iris", "Goo Goo Dolls", "Dizzy Up the Girl", 11, 1), tags)
    }

    @Test
    fun blankOrMissingLinesAreAbsent() {
        assertEquals(DesktopLocalTagSet(), DesktopLocalTags.parse(listOf("", " ", "", "0")))
    }
}
