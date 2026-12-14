package com.music.bitchord.data.lyrics

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LyricsMatchTest {
    private fun synced(vararg starts: Long) = starts.map { LyricLine(it, "line $it") }

    @Test
    fun lyricsThatRunPastTheSongDoNotFit() {
        assertTrue(fitsDuration(synced(1_000, 170_000), 180_000))
        assertTrue(fitsDuration(synced(1_000, 184_000), 180_000))
        assertFalse(fitsDuration(synced(1_000, 240_000), 180_000))
    }

    @Test
    fun unsyncedOrUnknownLengthAlwaysFits() {
        assertTrue(fitsDuration(synced(0, 0), 60_000))
        assertTrue(fitsDuration(synced(1_000, 900_000), 0))
    }

    @Test
    fun editTagsAreStrippedFromTheSearchTitle() {
        assertEquals("Iris", "Iris (Slowed + Reverb)".forLyricsSearch())
        assertEquals("archangel", "archangel [sped up]".forLyricsSearch())
        assertEquals("Song", "Song (2011 Remaster)".forLyricsSearch())
        assertEquals("Song (Live)", "Song (Live)".forLyricsSearch())
    }
}
