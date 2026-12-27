package com.music.bitchord.desktop

import com.music.bitchord.data.model.ArtistCredit
import com.music.bitchord.data.model.Song
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** Which page a name in a player opens, and when it is only text. */
class DesktopPlayerLinksTest {
    private var opened = ""
    private val local = listOf(
        Song("local:1", "One", "Ana & Ben", null, albumName = "Harbor"),
        Song("local:2", "Two", "Ana", null, albumName = "Harbor"),
        Song("local:3", "Three", "Cleo", null, albumName = "Tides"),
        Song("local:4", "Four", "", null),
    )
    private val downloads = listOf(Song("abc", "Kept", "Dora", null, albumName = "Rain"))
    private val pages = SongPages(
        local, downloads,
        openAlbum = { opened = "album $it" },
        openArtist = { id, name -> opened = "artist $id $name" },
        openFiles = { downloaded, tab, group -> opened = "${if (downloaded) "downloads" else "local"} $tab $group" },
        findArtist = { opened = "find $it" },
    )

    private fun (() -> Unit)?.go(): String { opened = ""; assertNotNull(this)(); return opened }

    @Test
    fun `a page of the service opens by its id`() {
        val song = Song("xyz", "Song", "Eli", null, albumName = "Glass", albumId = "MPRE1")
        assertEquals("album MPRE1", pages.album(song).go())
        assertEquals("artist UC1 Eli", pages.artist(song, ArtistCredit("Eli", "UC1")).go())
        assertEquals("find Eli", pages.artist(song, ArtistCredit("Eli", null)).go())
        assertNull(pages.album(song.copy(albumId = null)), "a name alone is never guessed at")
        assertNull(pages.album(song.copy(albumId = "", albumName = null)))
    }

    @Test
    fun `a song of this computer opens its own group`() {
        assertEquals("local ALBUMS " + local.localAlbumOf(local[2]), pages.album(local[2]).go())
        assertEquals("local ARTISTS Ana", pages.artist(local[0], ArtistCredit("Ana", null)).go())
        assertEquals("local ARTISTS Ana & Ben", pages.artist(local[0], ArtistCredit("Ben", null)).go(), "Ben is nowhere alone")
        assertEquals("downloads ARTISTS Dora", pages.artist(downloads[0], ArtistCredit("Dora", null)).go())
        assertNull(pages.album(local[3]))
        assertNull(pages.artist(local[3], ArtistCredit("", null)))
    }

    @Test
    fun `a file that is in no library is only text`() {
        val stray = Song("local:9", "Dropped in", "Finn", null, albumName = "Loose")
        assertNull(pages.album(stray))
        assertNull(pages.artist(stray, ArtistCredit("Finn", null)))
    }
}
