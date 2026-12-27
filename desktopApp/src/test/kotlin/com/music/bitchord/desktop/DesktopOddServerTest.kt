package com.music.bitchord.desktop

import com.sun.net.httpserver.HttpServer
import java.net.InetAddress
import java.net.InetSocketAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.Executors
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * A song read from the internet window by window, from a server that starts well and then answers
 * oddly. Whatever it sends, the song may end early; an error must never leave through FFmpeg's own
 * code, which takes the whole program down.
 */
class DesktopOddServerTest {
    private val wav: ByteArray = run {
        val samples = 44_100 * 20
        ByteBuffer.allocate(44 + samples * 2).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray()); putInt(36 + samples * 2); put("WAVEfmt ".toByteArray())
            putInt(16); putShort(1); putShort(1); putInt(44_100); putInt(88_200); putShort(2); putShort(16)
            put("data".toByteArray()); putInt(samples * 2)
            repeat(samples) { putShort(((it % 100) * 100).toShort()) }
        }.array()
    }

    /** Plays it to the end, with every window after the first answered by [odd]; how many samples came out. */
    private fun play(odd: (from: Int) -> Triple<Int, String?, ByteArray>): Long {
        val pool = Executors.newCachedThreadPool()
        val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0).apply {
            executor = pool
            createContext("/") { call ->
                val from = call.requestHeaders.getFirst("Range").substringAfter('=').substringBefore('-').toInt()
                val until = minOf(from + 512 * 1024, wav.size)
                val (code, range, body) =
                    if (from == 0) Triple(206, "bytes 0-${until - 1}/${wav.size}", wav.copyOfRange(0, until)) else odd(from)
                range?.let { call.responseHeaders.add("Content-Range", it) }
                call.sendResponseHeaders(code, if (body.isEmpty()) -1 else body.size.toLong())
                call.responseBody.use { it.write(body) }
            }
            start()
        }
        val decoder = DesktopAudioDecoder()
        try {
            decoder.open("http://127.0.0.1:${server.address.port}/song", requested = DesktopPcmFormat(44_100, 2, 4, isFloat = true), windowed = true).getOrThrow()
            var total = 0L
            while (decoder.readSamples() != null) total += decoder.sampleCount
            return total
        } finally {
            decoder.close()
            server.stop(0)
            pool.shutdownNow()
        }
    }

    private fun window(from: Int) = wav.copyOfRange(from, minOf(from + 512 * 1024, wav.size))

    @Test
    fun `a window that starts later than asked ends the song`() {
        assertTrue(play { from -> Triple(206, "bytes ${from + 4096}-${wav.size - 1}/${wav.size}", window(from)) } > 0)
    }

    @Test
    fun `the whole file instead of a window still plays`() {
        assertTrue(play { Triple(200, null, wav) } > 44_100L * 2 * 19)
    }

    @Test
    fun `a refusal ends the song`() {
        assertTrue(play { Triple(403, null, "no".toByteArray()) } > 0)
    }
}
