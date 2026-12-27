package com.music.bitchord.desktop

import com.music.bitchord.data.innertube.StreamResolver
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

/** Reads a remote file in bounded windows rather than as one open-ended request. */
internal class DesktopRangeStream(
    private val url: String,
    private val headers: Map<String, String> = emptyMap(),
    private val windowBytes: Int = DEFAULT_WINDOW,
) {

    /** Total length in bytes, or -1 until the first response has stated one. */
    var length: Long = -1L
        private set

    private var position = 0L
    private var window = ByteArray(0)

    /** Where [window] starts in the file; -1 when nothing is held. */
    private var windowStart = -1L

    /** Where the next read will come from. */
    fun position(): Long = position

    fun seek(offset: Long) {
        position = offset.coerceAtLeast(0)
    }

    /**
     * Fills up to [count] bytes at the current position, returning how many — or -1 at the end of
     * the file.
     */
    fun read(into: ByteArray, count: Int): Int {
        if (count <= 0) return 0
        if (length >= 0 && position >= length) return -1
        // Asked again after fetching: a server may answer with another part of the file than the one asked for.
        if (!holds(position) && !(fetchWindowFor(position) && holds(position))) return -1
        val offset = (position - windowStart).toInt()
        val available = window.size - offset
        if (available <= 0) return -1
        val taken = minOf(count, available)
        System.arraycopy(window, offset, into, 0, taken)
        position += taken
        return taken
    }

    private fun holds(at: Long): Boolean =
        windowStart >= 0 && at >= windowStart && at < windowStart + window.size

    /** Fetches the window containing [at]. */
    private fun fetchWindowFor(at: Long): Boolean {
        val start = at - (at % windowBytes)
        val end = start + windowBytes - 1
        val request = HttpRequest.newBuilder(URI.create(url))
            // 512 KiB in 45 s is ~11 KB/s: below Opus's own rate, so a connection Opus can play on
            // is never timed out window after window (20 s needed ~26 KB/s).
            .timeout(Duration.ofSeconds(45))
            .header("Range", "bytes=$start-$end")
            .header("Accept", "*/*")
            // Anything else would arrive compressed and the byte offsets the caller is counting in
            // would stop meaning anything.
            .header("Accept-Encoding", "identity")
        headers.forEach { (name, value) -> runCatching { request.header(name, value) } }

        // A failed read used to end the file there, so one slow window or a dropped connection on
        // weak Wi-Fi ended the song early. Network failures and busy servers are retried with
        // growing waits; a refusal is final, as before.
        val built = request.GET().build()
        var response: HttpResponse<ByteArray>? = null
        for (attempt in 0 until FETCH_ATTEMPTS) {
            response = runCatching { client.send(built, HttpResponse.BodyHandlers.ofByteArray()) }
                .onFailure { DesktopTrackLog.log("range read at byte $start failed (try ${attempt + 1}): ${it.message}") }
                .getOrNull()
            val status = response?.statusCode() ?: 0
            if (status in 200..299 || (status in 400..499 && status != 429)) break
            if (attempt == FETCH_ATTEMPTS - 1) break
            try {
                Thread.sleep(RETRY_BASE_MS shl attempt)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                return false
            }
        }
        if (response == null) return false
        if (response.statusCode() !in 200..299) {
            // A URL cleared before playback has been refused mid-track: tell the resolver, as the
            // phone's ChunkedDataSource does, so it forgets it and benches the client that minted it.
            DesktopTrackLog.log("range read refused: HTTP ${response.statusCode()} at byte $start")
            StreamResolver.onPlaybackRefused(url, response.statusCode())
            return false
        }

        val body = response.body()
        // A server that honoured the range says where the bytes came from and how many there are in
        // total.
        val stated = response.headers().firstValue("content-range").orElse(null)
        if (stated != null) {
            windowStart = stated.substringAfter("bytes ").substringBefore('-').trim().toLongOrNull() ?: start
            length = stated.substringAfterLast('/').trim().toLongOrNull() ?: length
        } else {
            windowStart = 0
            length = body.size.toLong()
        }
        window = body
        if (length < 0) length = windowStart + body.size
        return body.isNotEmpty()
    }

    private companion object {
        /** Comfortably inside what Google will serve. */
        const val DEFAULT_WINDOW = 512 * 1024

        /** Tries at one window before the file is treated as ended: waits of 0.5, 1 and 2 s between. */
        const val FETCH_ATTEMPTS = 4
        const val RETRY_BASE_MS = 500L

        val client: HttpClient = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(15))
            .build()
    }
}
