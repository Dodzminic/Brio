package com.music.bitchord.playback

import com.music.bitchord.data.model.PlaybackSourceType
import com.music.bitchord.data.model.Song
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlayQueueTest {
    private val source = QueueSource("Songs", PlaybackSourceType.BROWSE)
    private fun song(id: String) = Song(id, id, "artist", null)
    private fun PlayQueue.ids() = songs.joinToString("") { it.videoId }
    private fun playing(ids: String, at: Int) = PlayQueue().apply { start(ids.map { song("$it") }, at, source) }

    @Test fun `an empty queue goes nowhere`() {
        val queue = PlayQueue()
        assertFalse(queue.next() || queue.next(ended = true) || queue.previous() || queue.jump(0) || queue.hasNext || queue.hasPrevious)
        queue.shuffle(true)
        queue.start(emptyList(), 0, source)
        assertNull(queue.current)
        queue.add(song("a"), next = true)
        assertEquals("a", queue.current?.videoId)
    }

    @Test fun `it stops at the end unless everything repeats`() {
        val queue = playing("abc", 1)
        assertTrue(queue.next())
        assertFalse(queue.next())
        assertEquals("c", queue.current?.videoId)
        queue.repeat = PlayQueue.Repeat.ALL
        assertTrue(queue.next())
        assertEquals("a", queue.current?.videoId)
        assertTrue(queue.previous())
        assertEquals("c", queue.current?.videoId)
    }

    @Test fun `one song repeats only when it ran out by itself`() {
        val queue = playing("ab", 0)
        queue.repeat = PlayQueue.Repeat.ONE
        assertTrue(queue.next(ended = true))
        assertEquals("a", queue.current?.videoId)
        assertTrue(queue.next())
        assertEquals("b", queue.current?.videoId)
    }

    @Test fun `what was queued by hand comes first and survives a new list`() {
        val queue = playing("abc", 0)
        queue.add(song("x"), next = false)
        queue.add(song("y"), next = false)
        queue.add(song("z"), next = true)
        assertEquals("azxybc", queue.ids())
        queue.start("de".map { song("$it") }, 0, source)
        assertEquals("dzxye", queue.ids())
    }

    @Test fun `shuffle keeps what plays and gives the old order back`() {
        val queue = playing("abcdefgh", 2)
        queue.shuffle(true)
        assertEquals("abc", queue.ids().take(3))
        assertEquals("abcdefgh".toSet(), queue.ids().toSet())
        assertTrue(queue.ids() != "abcdefgh")
        queue.shuffle(false)
        assertEquals("abcdefgh", queue.ids())
    }

    @Test fun `a list started shuffled begins with the chosen song and can be put in order`() {
        val queue = PlayQueue().apply { shuffle(true); start("abcde".map { song("$it") }, 3, source) }
        assertEquals("d" to 0, queue.current?.videoId to queue.index)
        queue.shuffle(false)
        assertEquals("dabce", queue.ids())
    }

    @Test fun `the same song twice is two entries`() {
        val queue = playing("ab", 0)
        queue.add(song("a"), next = true)
        assertEquals(3, queue.songs.map { it.queueEntryId }.toSet().size)
        assertTrue(queue.jump(2))
        assertEquals("b", queue.current?.videoId)
    }
}
