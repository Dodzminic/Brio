package com.music.bitchord.data.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class OwnLibraryTest {
    private fun song(id: String, title: String, artist: String, album: String? = null, track: Int? = null, lead: String? = null, length: String? = null, path: String = "$id.flac") =
        Song(id, title, artist, null, durationText = length, albumName = album, trackNumber = track, localAlbumArtist = lead, localPath = path)

    private val library = OwnLibrary(listOf(
        song("1", "Second", "Ana", "Tide", 2, "Ana", "3:20", "Ana/2.flac"), song("2", "First", "Ana feat. Bo", "Tide", 1, "Ana", "2:00", "Ana/1.flac"),
        song("3", "Élan", "Bo", "Tide", 1, "Bo"), song("4", "First (Live)", "Ana", length = "5:10"),
    ))

    @Test fun `an album with a guest is one, and one name by two artists is two`() {
        assertEquals(listOf("Ana" to listOf("2", "1"), "Bo" to listOf("3")), library.albums.map { it.detail to it.songs.map { s -> s.videoId } })
        assertEquals(listOf("Ana", "Bo"), library.artists.map { it.title })
        assertEquals(listOf("Ana"), library.folders.map { it.title })
        assertEquals("Tide", library.group(library.albums[1].key)?.title)
    }

    @Test fun `search takes every word and no accents`() {
        assertEquals(listOf("3"), library.search("elan bo").map { it.videoId })
        assertEquals(emptyList(), library.search("  ").map { it.videoId })
        assertEquals(setOf("1", "2", "3"), library.search("tide").map { it.videoId }.toSet())
    }

    @Test fun `a playlist file finds its songs again and says what is not here`() {
        val text = OwnLibrary.m3u(library.songs)
        assertEquals(library.songs.map { it.videoId } to 0, library.listed(text).let { (all, gone) -> all.map { it.videoId } to gone })
        val other = "\uFEFF#EXTM3U\r\n#EXTINF:120,Ana - First\r\nD:\\Music\\x.flac\r\nC:\\a\\3.flac\r\nnothing.mp3\r\n"
        assertEquals(listOf("2", "3") to 1, library.listed(other).let { (all, gone) -> all.map { it.videoId } to gone })
    }

    @Test fun `only the same recording counts as the same song`() {
        assertEquals("2", library.same("First (feat. Bo)", "ANA", 121_000)?.videoId)
        assertEquals("4", library.same("First", "Ana", 310_000)?.videoId)
        assertNull(library.same("First", "Ana", 200_000))
        assertNull(library.same("First", "Somebody", 120_000))
        assertNull(library.same("", "Ana", null))
    }
}
