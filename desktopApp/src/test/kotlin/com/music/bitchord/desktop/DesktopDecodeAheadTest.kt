package com.music.bitchord.desktop

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopDecodeAheadTest {

    /** Blocks of [blockSize] samples, each filled with its own index; [blocks] of them per pass. */
    private class CountingSource(private val blocks: Int, private val blockSize: Int = 4) : DesktopSampleSource {
        @Volatile var next = 0
        @Volatile var closedOn: Thread? = null
        val closed = CountDownLatch(1)
        /** Held while a read should look like a stalled network fetch. */
        @Volatile var stall: CountDownLatch? = null
        private val buffer = FloatArray(blockSize)

        override var sampleCount: Int = 0
            private set

        override fun readSamples(): FloatArray? {
            stall?.await()
            if (next >= blocks) return null
            buffer.fill(next.toFloat())
            next++
            sampleCount = blockSize
            return buffer
        }

        override fun seek(micros: Long): Boolean {
            next = (micros / 1_000).toInt()
            return true
        }

        override fun close() {
            closedOn = Thread.currentThread()
            closed.countDown()
        }
    }

    private fun ahead(source: DesktopSampleSource, aheadSamples: Int = 16) = DesktopDecodeAhead(
        source = source,
        outputFormat = DesktopPcmFormat(44_100, 2, 4, isFloat = true),
        durationUs = null,
        measuredFormat = null,
        aheadSamples = aheadSamples,
    )

    @Test
    fun `plays every block in order and then ends`() {
        val reader = ahead(CountingSource(blocks = 10))
        val seen = generateSequence { reader.readSamples()?.copyOf(reader.sampleCount) }.map { it.first().toInt() }.toList()
        assertEquals((0 until 10).toList(), seen)
        assertNull(reader.readSamples())
        reader.close()
    }

    @Test
    fun `skip drops whole and partial blocks, then reads on from the exact sample`() {
        // Blocks of 4 samples valued 0,0,0,0 / 1,1,1,1 / ...; skipping 6 lands mid-block 1.
        val reader = ahead(CountingSource(blocks = 10))
        assertEquals(6L, reader.skip(6))
        val rest = reader.readSamples()!!.copyOf(reader.sampleCount)
        assertEquals(listOf(1f, 1f), rest.toList())
        assertEquals(2f, reader.readSamples()!![0])
        // At the end it reports how few it could drop.
        assertEquals(28L, reader.skip(100))
        assertNull(reader.readSamples())
        reader.close()
    }

    @Test
    fun `after running dry mid-play it refills before playing on, but a start needs one block`() {
        // Every read waits on this latch, like a stalled network fetch.
        val source = CountingSource(blocks = 100).apply { stall = CountDownLatch(1) }
        val reader = ahead(source) // 16 samples ahead; the refill target is capped at that
        assertTrue(!reader.readable(), "nothing decoded yet")
        source.stall!!.countDown()
        assertTrue(reader.awaitFilled(2_000))
        assertTrue(reader.readable(), "a start plays as soon as audio is there")

        // The connection stalls again and the queue is played out.
        source.stall = CountDownLatch(1)
        repeat(4) { reader.readSamples() }
        assertTrue(!reader.readable(), "ran dry mid-play")
        source.stall!!.countDown()
        assertTrue(reader.awaitFilled(2_000))
        assertTrue(reader.readable(), "refilled")
        reader.close()
    }

    @Test
    fun `awaitAudio says whether a copy produced sound, without taking any`() {
        val playing = ahead(CountingSource(blocks = 3))
        assertTrue(playing.awaitAudio(2_000))
        // Nothing was taken: the first block is still the first one played.
        assertEquals(0f, playing.readSamples()!![0])
        playing.close()

        // A copy that ends before any sound, as a broken stream does, is refused rather than
        // handed over to end the song early.
        val empty = ahead(CountingSource(blocks = 0))
        assertEquals(false, empty.awaitAudio(2_000))
        empty.close()

        // One still waiting on the network when time runs out is refused too.
        val stalled = CountingSource(blocks = 3).apply { stall = CountDownLatch(1) }
        val waiting = ahead(stalled)
        assertEquals(false, waiting.awaitAudio(50))
        stalled.stall?.countDown()
        waiting.close()
    }

    @Test
    fun `holds a copy, not the decoder's reused buffer`() {
        val reader = ahead(CountingSource(blocks = 3))
        val first = reader.readSamples()!!
        Thread.sleep(50)
        assertEquals(0f, first[0])
        reader.close()
    }

    @Test
    fun `a seek drops what was decoded ahead of the old position`() {
        val reader = ahead(CountingSource(blocks = 1_000))
        assertEquals(0f, reader.readSamples()!![0])
        Thread.sleep(50)
        reader.seek(500_000)
        assertEquals(500f, reader.readSamples()!![0])
        assertEquals(501f, reader.readSamples()!![0])
        reader.close()
    }

    @Test
    fun `a seek while a read is stalled never plays the stale block`() {
        val source = CountingSource(blocks = 1_000)
        val reader = ahead(source, aheadSamples = 4)
        assertEquals(0f, reader.readSamples()!![0])
        Thread.sleep(50)
        // The worker is now parked on a full queue holding block 1; stall its next read mid-flight.
        source.stall = CountDownLatch(1)
        reader.readSamples()
        Thread.sleep(50)
        reader.seek(700_000)
        source.stall!!.countDown()
        source.stall = null
        assertEquals(700f, reader.readSamples()!![0])
        reader.close()
    }

    @Test
    fun `seeking after the end plays again`() {
        val reader = ahead(CountingSource(blocks = 2))
        while (reader.readSamples() != null) Unit
        reader.seek(0)
        assertEquals(0f, reader.readSamples()!![0])
        reader.close()
    }

    @Test
    fun `the decoder is closed on the worker, not the caller`() {
        val source = CountingSource(blocks = 1_000)
        val reader = ahead(source)
        reader.readSamples()
        reader.close()
        assertTrue(source.closed.await(2, TimeUnit.SECONDS))
        assertTrue(source.closedOn !== Thread.currentThread())
        assertNull(reader.readSamples())
    }
}
