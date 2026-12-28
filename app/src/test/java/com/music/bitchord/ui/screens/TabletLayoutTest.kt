package com.music.bitchord.ui.screens

import androidx.compose.ui.unit.dp
import com.music.bitchord.data.model.Song
import com.music.bitchord.ui.components.railWidth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TabletLayoutTest {
    @Test
    fun onlyATabletGetsTheSideStrip() {
        assertEquals("phone upright", 0.dp, railWidth(411.dp, 914.dp))
        assertEquals("phone sideways", 0.dp, railWidth(914.dp, 411.dp))
        assertEquals("car screen", 0.dp, railWidth(1024.dp, 600.dp))
        assertEquals("half a lying tablet", 0.dp, railWidth(635.dp, 800.dp))
        assertTrue("signs only upright", railWidth(800.dp, 1280.dp) in 1.dp..100.dp)
        assertTrue("with words lying down", railWidth(1280.dp, 800.dp) > 180.dp)
    }

    @Test
    fun aPhoneListHasNoColumnsAndTheTitleKeepsRoom() {
        assertTrue(SongColumn.fitting(411.dp).isEmpty())
        for (width in 640..1400 step 20) {
            val taken = SongColumn.fitting(width.dp).fold(0.dp) { sum, column -> sum + column.width }
            assertTrue("$width leaves too little for the title", width.dp - taken >= 330.dp)
        }
    }

    @Test
    fun qualityStatesOnlyWhatTheFileStates() {
        val bare = Song(videoId = "a", title = "a", artist = "a", thumbnailUrl = null)
        assertNull(fileQuality(bare))
        assertEquals("FLAC · 24/96", fileQuality(bare.copy(localFormat = "FLAC", localBitsPerSample = 24, localSampleRateHz = 96_000)))
        assertEquals("MP3 · 44.1 kHz", fileQuality(bare.copy(localFormat = "MP3", localSampleRateHz = 44_100)))
    }
}
