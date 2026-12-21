package com.music.bitchord.desktop

import com.music.bitchord.data.model.Song
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The look-ahead, and the stricter match it and the live race both use for JioSaavn. */
class DesktopUpgradeAheadTest {

    private fun song(id: String, title: String = id, length: String? = "3:20", album: String? = null, artist: String = "Artist") =
        Song(videoId = id, title = title, artist = artist, thumbnailUrl = null, durationText = length, albumName = album)

    private val flac = DesktopStream("https://example.invalid/a.flac", DesktopStreamFormat(codec = "flac"), sourceId = "addon")
    private val anySource = { _: Song, _: DesktopStream, _: String? -> true }

    @Test
    fun `songs to come are looked up once and found again until something changes`() = runBlocking {
        val asked = mutableListOf<String>()
        val songs = listOf(song("ahead-1"), song("ahead-2"), song("local:3"))
        repeat(2) {
            DesktopUpgradeAhead.prepare(songs, "LOSSLESS") { wanted, _ ->
                asked += wanted.videoId
                if (wanted.videoId == "ahead-2") error("server down") else flac
            }
        }
        // A failure is asked again, a found copy is not, and a file on this computer never is.
        assertEquals(listOf("ahead-1", "ahead-2", "ahead-2"), asked)
        assertEquals(flac, DesktopUpgradeAhead.find(songs[0], "LOSSLESS", anySource))
        assertNull(DesktopUpgradeAhead.find(songs[0], "LOW", anySource), "another quality was asked for")
        assertNull(DesktopUpgradeAhead.find(songs[0], "LOSSLESS") { _, _, _ -> false }, "its source was switched off")
        DesktopUpgradeAhead.forget(songs[0])
        assertNull(DesktopUpgradeAhead.find(songs[0], "LOSSLESS", anySource))
    }

    @Test
    fun `the songs looked up are the ones Next would play`() {
        val songs = listOf("a", "b", "c", "d").map { song(it) }
        val queue = DesktopQueue(songs = songs, index = 2)
        assertEquals(listOf("d"), queue.upcomingFor("c", 3, repeatAll = false).map { it.videoId })
        assertEquals(listOf("d", "a", "b"), queue.upcomingFor("c", 3, repeatAll = true).map { it.videoId })
        assertEquals(emptyList(), queue.upcomingFor("elsewhere", 3, repeatAll = true))
    }

    @Test
    fun `JioSaavn answers only with a verified recording`() {
        val wanted = song("yt", "Tum Hi Ho", "4:22")
        val right = song("1", "Tum Hi Ho", "4:21", album = "Aashiqui 2")
        assertEquals(listOf(right), DesktopJioSaavn.sameRecording(listOf(right), wanted))
        assertEquals(emptyList(), DesktopJioSaavn.sameRecording(listOf(song("2", length = "4:26", album = "Aashiqui 2")), wanted))
        val otherAlbum = song("3", "Tum Hi Ho", "4:26", album = "Love Covers")
        assertEquals(emptyList(), DesktopJioSaavn.sameRecording(listOf(right, otherAlbum), wanted), "two albums, no way to choose")
        assertEquals(emptyList(), DesktopJioSaavn.sameRecording(listOf(right), wanted.copy(durationText = null)))
        assertEquals(emptyList(), DesktopJioSaavn.sameRecording(listOf(right.copy(artist = "Unknown Artist")), wanted))
    }
}
