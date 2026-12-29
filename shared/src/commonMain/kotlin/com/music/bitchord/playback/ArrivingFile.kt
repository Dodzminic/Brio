package com.music.bitchord.playback

/**
 * Which bytes of a file are here while it is still on its way, and which are to be asked for next. It only keeps count:
 * whoever holds the connection and the disk tells it what happens. Not for several threads at once.
 *
 * With [sized] false the length the server names is not believed until the end, as for a song that it converts meanwhile.
 */
class ArrivingFile(private val sized: Boolean = true) {
    enum class Answer { GOES_ON, /** Another file than before: what is here is worth nothing. */ CHANGED, /** Nothing that could be used. */ USELESS }

    /** Of the whole file; -1 while it is not known. */
    var size = -1L
        private set
    /** Parts that are here, in order and never touching: first byte and the one behind the last. */
    private val here = ArrayList<LongArray>()
    private var at = 0L
    private var wanted = 0L
    private var parts = true
    private var losses = 0
    private var gained = 0L

    val complete get() = size >= 0 && here(0) >= size

    /** How many bytes are here from [from] on without a gap. */
    fun here(from: Long): Long = (here.firstOrNull { from >= it[0] && from < it[1] }?.get(1) ?: from) - from

    /** The byte a new connection has to begin with. What is wanted comes first, then what follows it, then what was left out before. */
    fun ask(): Long {
        // Of a file without a length nobody knows whether a second answer is the same.
        if (size < 0) here.clear()
        at = if (!parts || size < 0) 0 else gap(wanted) ?: gap(0) ?: size
        gained = 0
        return at
    }
    private fun gap(from: Long): Long? = (from + here(from)).takeIf { it < size }

    /**
     * What the server said to [ask]: 206 with where its part begins and how long the whole is, or 200 with a [length] and the
     * file from its beginning, which is also what a server says that gives no parts.
     */
    fun answered(status: Int, length: Long, partFrom: Long = -1, whole: Long = -1, givesParts: Boolean = true): Answer {
        if (status == 206) {
            if (partFrom != at || whole <= 0) return Answer.USELESS
            if (size >= 0 && size != whole) return Answer.CHANGED
            if (sized) size = whole
            return Answer.GOES_ON
        }
        if (status != 200 || length == 0L) return Answer.USELESS
        if (!givesParts || at > 0) parts = false
        at = 0
        if (size >= 0 && length != size) return Answer.CHANGED
        if (sized && length > 0) size = length
        return Answer.GOES_ON
    }

    /** Where the next bytes belong, and how many of [count] belong to the file at all. */
    val place: Long get() = at
    fun fits(count: Long): Long = if (size < 0) count else count.coerceAtMost(size - at).coerceAtLeast(0)

    /** [count] bytes were written at [place]. False when this connection has nothing new to bring. */
    fun arrived(count: Long): Boolean {
        val part = longArrayOf(at, at + count)
        if (count > 0) {
            val touching = here.filter { it[0] <= part[1] && it[1] >= part[0] }
            touching.forEach { part[0] = minOf(part[0], it[0]); part[1] = maxOf(part[1], it[1]) }
            here.removeAll(touching)
            here.add(here.count { it[0] < part[0] }, part)
        }
        at += count
        gained += count
        if (gained >= PROGRESS) losses = 0
        // Without parts the whole has to be sat through.
        return size < 0 || at < size && (!parts || here(at) == 0L)
    }

    /** The connection ended by itself without an error. False when something is missing. */
    fun ended(): Boolean {
        if (size < 0 && at > 0) size = at
        return complete
    }

    /** Somebody waits for the byte at [from]. True when it is worth going there with a new connection. */
    fun want(from: Long): Boolean {
        wanted = from
        return parts && size >= 0 && from < size && here(from) == 0L && (from < at || from > at + NEAR)
    }

    /** The connection was lost. How long to wait before the next try, or null after the third in a row. */
    fun lost(): Long? = WAITS.getOrNull(losses++)

    companion object {
        /** So much further on is reached sooner by waiting than by asking anew. */
        const val NEAR = 256L * 1024
        /** After so much a connection counts as a good one, and the tries begin again. */
        const val PROGRESS = 64L * 1024
        private val WAITS = listOf(1_000L, 3_000L, 8_000L)

        /** "bytes 100-199/5000" as the first byte and the length of the whole. */
        fun part(header: String?): Pair<Long, Long>? {
            val (from, _, whole) = Regex("""bytes\s+(\d+)-(\d+)/(\d+)""").find(header.orEmpty())?.destructured ?: return null
            return (from.toLongOrNull() ?: return null) to (whole.toLongOrNull() ?: return null)
        }

        /** How many files, given by size with the newest first, may stay: at most [most] and [bytes] together, but always the first [always]. */
        fun mayStay(sizes: List<Long>, most: Int, bytes: Long, always: Int = 3): Int {
            var sum = 0L
            return sizes.withIndex().takeWhile { (i, size) -> sum += size; i < always || i < most && sum <= bytes }.size
        }
    }
}
