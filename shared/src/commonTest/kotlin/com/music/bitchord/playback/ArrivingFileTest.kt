package com.music.bitchord.playback

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ArrivingFileTest {
    private val song = ByteArray(1_000_000) { (it * 31 + it / 977).toByte() }
    private val asked = mutableListOf<Long>()

    /** A server that gives [song] in small pieces, and a connection that breaks after [breaks] bytes, once for each. */
    private inner class Way(val file: ArrivingFile, var parts: Boolean = true, val named: Boolean = true, breaks: List<Int> = emptyList()) {
        val disk = ByteArray(song.size)
        private val breaks = ArrayDeque(breaks)
        private var left = Int.MAX_VALUE
        private var open = false
        var waits = 0L

        fun connect() {
            val from = file.ask()
            asked += from
            left = breaks.removeFirstOrNull() ?: Int.MAX_VALUE
            open = true
            val said = if (from > 0 && parts) file.answered(206, song.size - from, from, song.size.toLong()) else file.answered(200, if (named) song.size.toLong() else -1)
            assertEquals(ArrivingFile.Answer.GOES_ON, said)
        }
        /** One piece; false when the file is whole. */
        fun step(): Boolean {
            if (!open) connect()
            val at = file.place.toInt()
            val count = file.fits(minOf(7_001, song.size - at, left).toLong()).toInt()
            song.copyInto(disk, at, at, at + count)
            val more = file.arrived(count.toLong())
            left -= count
            if (left <= 0) { open = false; waits += checkNotNull(file.lost()) }
            else if (file.place >= song.size && file.ended()) return false
            else if (!more) { open = false; if (file.complete) return false }
            return true
        }
        fun read(from: Int, count: Int): ByteArray {
            var at = from
            while (at < from + count) {
                val here = file.here(at.toLong()).toInt()
                if (here > 0) at += here else { if (file.want(at.toLong())) open = false; step() }
            }
            return disk.copyOfRange(from, from + count)
        }
        fun rest() { while (step()) Unit }
    }

    @Test fun `a lost connection goes on from the same place`() {
        val way = Way(ArrivingFile(), breaks = listOf(300_000, 200_000))
        way.rest()
        assertContentEquals(song, way.disk)
        assertEquals(listOf(0L, 300_000L, 500_000L), asked)
        assertEquals(2_000, way.waits)
    }

    @Test fun `the index at the end and a place in the middle are fetched first, the rest later`() {
        val way = Way(ArrivingFile())
        assertContentEquals(song.copyOfRange(0, 100), way.read(0, 100))
        assertContentEquals(song.copyOfRange(990_000, 1_000_000), way.read(990_000, 10_000))
        assertContentEquals(song.copyOfRange(600_000, 610_000), way.read(600_000, 10_000))
        assertFalse(way.file.complete)
        way.rest()
        assertContentEquals(song, way.disk)
        assertTrue(way.file.complete)
        assertEquals(listOf(0L, 990_000L, 600_000L), asked.take(3))
        assertEquals(4, asked.size)
    }

    @Test fun `without parts it is sat through from the beginning`() {
        val way = Way(ArrivingFile(), parts = false, breaks = listOf(300_000))
        way.read(900_000, 10)
        way.rest()
        assertContentEquals(song, way.disk)
    }

    @Test fun `a song that is converted meanwhile begins anew and is whole only at its end`() {
        val way = Way(ArrivingFile(sized = false), named = false, breaks = listOf(300_000))
        way.step()
        assertEquals(-1, way.file.size)
        way.rest()
        assertEquals(listOf(0L, 0L), asked)
        assertContentEquals(song, way.disk)
        assertEquals(song.size.toLong(), way.file.size)
    }

    @Test fun `three tries in a row, and new ones after some progress`() {
        val file = ArrivingFile()
        file.ask(); file.answered(200, 1_000_000)
        assertEquals(listOf<Long?>(1_000, 3_000, 8_000, null), List(4) { file.lost() })
        file.ask(); file.answered(200, 1_000_000); file.arrived(ArrivingFile.PROGRESS)
        assertEquals(1_000, file.lost())
    }

    @Test fun `another file under the same name is not mixed with the first`() {
        val file = ArrivingFile()
        file.ask(); file.answered(200, 1_000); file.arrived(500)
        assertEquals(500, file.ask())
        assertEquals(ArrivingFile.Answer.CHANGED, file.answered(206, 600, 500, 1_100))
        assertEquals(ArrivingFile.Answer.USELESS, file.answered(206, 600, 400, 1_000))
        assertEquals(ArrivingFile.Answer.USELESS, file.answered(416, 0))
        assertFalse(file.ended())
    }

    @Test fun `more than was promised is left out`() {
        val file = ArrivingFile()
        file.ask(); file.answered(200, 1_000)
        assertEquals(1_000, file.fits(5_000))
        assertFalse(file.arrived(1_000))
        assertTrue(file.complete)
    }

    @Test fun `parts of a file are read from the header`() {
        assertEquals(100L to 5_000L, ArrivingFile.part("bytes 100-199/5000"))
        assertNull(ArrivingFile.part("bytes 100-199/*"))
        assertNull(ArrivingFile.part(null))
    }

    @Test fun `songs stay by number and by size, the newest in any case`() {
        assertEquals(30, ArrivingFile.mayStay(List(40) { 1L }, 30, 1_000))
        assertEquals(10, ArrivingFile.mayStay(List(40) { 100L }, 30, 1_000))
        assertEquals(3, ArrivingFile.mayStay(List(40) { 900L }, 30, 1_000))
        assertEquals(0, ArrivingFile.mayStay(emptyList(), 30, 1_000))
    }
}
