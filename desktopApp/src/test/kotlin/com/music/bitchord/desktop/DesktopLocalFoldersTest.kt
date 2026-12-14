package com.music.bitchord.desktop

import com.music.bitchord.data.model.Song
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DesktopLocalFoldersTest {
    private val home = System.getProperty("user.home")

    private fun file(path: String, title: String = File(path).nameWithoutExtension, album: String? = null, track: Int? = null) =
        Song(videoId = "local:$path", title = title, artist = "A", thumbnailUrl = null, fromAutoplay = false)
            .copy(localPath = path, albumName = album, trackNumber = track)

    @Test
    fun foldersAreNamedFromHome() {
        val song = file(listOf(home, "Music", "Rock", "a.mp3").joinToString(File.separator))
        assertEquals(listOf("Music", "Rock").joinToString(File.separator), folderDisplayName(song.localFolder()!!))
        assertNull(Song(videoId = "x", title = "t", artist = "a", thumbnailUrl = null, fromAutoplay = false).localFolder())
    }

    @Test
    fun folderSortGroupsByDirectory() {
        val b = file(listOf(home, "Music", "B", "1.mp3").joinToString(File.separator))
        val a2 = file(listOf(home, "Music", "A", "2.mp3").joinToString(File.separator))
        val a1 = file(listOf(home, "Music", "A", "1.mp3").joinToString(File.separator))
        assertEquals(listOf(a1, a2, b), listOf(b, a2, a1).sortedForDesktopLibrary(DesktopLibrarySort.FOLDER_ASC))
    }

    @Test
    fun albumSortFollowsTrackOrderAndPutsUntaggedLast() {
        val loose = file("x${File.separator}z.mp3", title = "z")
        val t2 = file("x${File.separator}b.mp3", title = "b", album = "Album", track = 2)
        val t1 = file("x${File.separator}c.mp3", title = "c", album = "Album", track = 1)
        assertEquals(listOf(t1, t2, loose), listOf(loose, t2, t1).sortedForDesktopLibrary(DesktopLibrarySort.ALBUM_ASC))
    }
}
