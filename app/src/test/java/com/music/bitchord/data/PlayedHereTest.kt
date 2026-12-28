package com.music.bitchord.data

import com.music.bitchord.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PlayedHereTest {
    @get:Rule val folder = TemporaryFolder()

    private fun song(id: String) = Song(videoId = id, title = "Song $id\nlive", artist = "Artist", thumbnailUrl = null)

    @Test fun `newest first, each song once, and it stays small`() {
        PlayedHere.init(folder.root)
        listOf("a", "b", "a").forEach { PlayedHere.write(song(it)) }
        assertEquals(listOf("a", "b"), PlayedHere.load().map { it.videoId })
        repeat(1_001) { PlayedHere.write(song("n$it")) }
        assertEquals("n1000", PlayedHere.load().first().videoId)
        assertEquals(500, PlayedHere.load().size)
    }

    @Test fun `a broken line costs only itself, and clearing leaves nothing`() {
        PlayedHere.init(folder.root)
        PlayedHere.write(song("a"))
        File(folder.root, "played-here.jsonl").appendText("{half\n")
        PlayedHere.write(song("b"))
        assertEquals(listOf("b", "a"), PlayedHere.load().map { it.videoId })
        PlayedHere.erase()
        assertEquals(emptyList<Song>(), PlayedHere.load())
    }
}
