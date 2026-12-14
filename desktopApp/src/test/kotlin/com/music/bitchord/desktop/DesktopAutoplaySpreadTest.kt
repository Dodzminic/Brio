package com.music.bitchord.desktop

import com.music.bitchord.data.model.Song
import kotlin.test.Test
import kotlin.test.assertEquals

class DesktopAutoplaySpreadTest {
    private fun song(id: String, artist: String) = Song(videoId = id, title = id, artist = artist, thumbnailUrl = null, fromAutoplay = false)

    @Test
    fun sameArtistIsSpreadApart() {
        val songs = listOf(song("a1", "Drake"), song("a2", "Drake"), song("b1", "Gunna"), song("c1", "SZA"))
        val ids = DesktopAutoplay.spreadArtists(songs, after = song("now", "Drake")).map { it.videoId }
        assertEquals(listOf("b1", "a1", "c1", "a2"), ids)
    }

    @Test
    fun keepsEverySongWhenNoSpreadIsPossible() {
        val songs = listOf(song("a1", "Drake"), song("a2", "Drake & 21 Savage"))
        assertEquals(listOf("a1", "a2"), DesktopAutoplay.spreadArtists(songs).map { it.videoId })
    }
}
