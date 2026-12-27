package com.music.bitchord.lab

import org.junit.Assert.assertEquals
import org.junit.Test

class LabFormTest {
    @Test
    fun `the window decides, not the device`() {
        assertEquals(LabForm.PHONE, LabForm.of(320f, 568f))
        assertEquals(LabForm.PHONE, LabForm.of(412f, 915f))
        assertEquals(LabForm.PHONE_WIDE, LabForm.of(915f, 412f))
        assertEquals(LabForm.PHONE_WIDE, LabForm.of(568f, 320f))
        assertEquals(LabForm.TABLET, LabForm.of(800f, 1280f))
        assertEquals(LabForm.TABLET_WIDE, LabForm.of(1280f, 800f))
        // Half a tablet beside another app, and a folding phone opened.
        assertEquals(LabForm.PHONE, LabForm.of(590f, 800f))
        assertEquals(LabForm.TABLET, LabForm.of(673f, 841f))
    }

    @Test
    fun `test songs never overlap their words`() = labSongs.forEach { song ->
        val words = song.lines.flatMap { it.words }
        assert(words.all { it.endMs > it.startMs } && words.zipWithNext().all { (a, b) -> b.startMs >= a.endMs }) { song.title }
        assert(words.last().endMs < song.durationMs) { song.title }
    }
}
