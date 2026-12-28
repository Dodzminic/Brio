package com.music.bitchord.playback

import com.music.bitchord.data.model.QueueTier
import com.music.bitchord.data.model.Song
import com.music.bitchord.playback.QueueTimeline.asQueueEntry

/** What plays, what comes next and in which order, by the rules of [QueueTimeline]. Plays nothing itself; used by one thread. */
class PlayQueue {
    enum class Repeat { OFF, ONE, ALL }

    var songs: List<Song> = emptyList()
        private set
    var index = -1
        private set
    var shuffle = false
        private set
    var repeat = Repeat.OFF
    /** The entries in the order they had before they were shuffled. */
    private var order: List<String?> = emptyList()

    val current: Song? get() = songs.getOrNull(index)
    val hasNext: Boolean get() = index in songs.indices && (index < songs.lastIndex || repeat == Repeat.ALL)
    val hasPrevious: Boolean get() = index > 0 || repeat == Repeat.ALL && songs.isNotEmpty()
    /** What is heard when this song runs out by itself. */
    val upNext: Song? get() = if (repeat == Repeat.ONE) current else if (!hasNext) null else songs[(index + 1) % songs.size]

    /** Plays [list] from [at]; what was queued by hand stays next in line. */
    fun start(list: List<Song>, at: Int, source: QueueSource) {
        val built = QueueTimeline.buildContextQueue(songs, index, list, at, source)
        order = built.timeline.map { it.queueEntryId }
        songs = if (shuffle) QueueTimeline.shuffledStartingOrder(built.timeline, built.startIndex) else built.timeline
        index = if (songs.isEmpty()) -1 else if (shuffle) 0 else built.startIndex
    }

    /** Moves on. [ended]: the song ran out by itself, so repeating one song plays it again. False when nothing is left. */
    fun next(ended: Boolean = false): Boolean {
        if (songs.isEmpty() || ended && repeat == Repeat.ONE) return songs.isNotEmpty()
        if (!hasNext) return false
        index = (index + 1) % songs.size
        return true
    }

    fun previous(): Boolean {
        if (!hasPrevious) return false
        index = if (index > 0) index - 1 else songs.lastIndex
        return true
    }

    fun jump(to: Int): Boolean {
        val plan = QueueTimeline.computeJumpOrder(songs.map { it.queueTier }, index, to) ?: return false
        songs = plan.newOrderIndices.map(songs::get)
        index = plan.newTargetIndex
        return true
    }

    /** By hand: right after this song, or behind what was queued by hand before. */
    fun add(song: Song, next: Boolean) {
        val entry = song.copy(queueEntryId = null).asQueueEntry(QueueTier.USER_QUEUE)
        val at = QueueTimeline.findUserQueueInsertionIndex(songs, index, next)
        songs = songs.take(at) + entry + songs.drop(at)
        order = order + entry.queueEntryId
        if (index < 0) index = 0
    }

    /** Only what is still to come changes places, and it finds its old order again. */
    fun shuffle(on: Boolean) {
        if (on == shuffle) return
        shuffle = on
        val coming = songs.drop(index + 1)
        val tiers = coming.map { it.queueTier }
        val places = if (on) QueueTimeline.shuffledUpcomingOrder(tiers) else
            QueueTimeline.sectionedOrder(coming.indices.sortedBy { order.indexOf(coming[it].queueEntryId) }, tiers)
        songs = songs.take(index + 1) + places.map(coming::get)
    }
    /** Takes one entry out; the song that plays stays where it is. */
    fun remove(at: Int): Boolean {
        if (at !in songs.indices || at == index) return false
        songs = songs.filterIndexed { i, _ -> i != at }
        if (at < index) index--
        return true
    }

    /** One entry to another place among those still to come. */
    fun move(from: Int, to: Int): Boolean {
        if (from !in index + 1..songs.lastIndex || to !in index + 1..songs.lastIndex) return false
        songs = songs.toMutableList().apply { add(to, removeAt(from)) }
        return true
    }

    /** Nothing comes after this song any more. */
    fun clear() { songs = songs.take(index + 1) }

    /** As it was left when the app was closed; [list] keeps its entries' own order. */
    fun restore(list: List<Song>, at: Int, shuffled: Boolean) {
        songs = list.map { it.asQueueEntry(it.queueTier) }
        order = songs.map { it.queueEntryId }
        index = if (songs.isEmpty()) -1 else at.coerceIn(songs.indices)
        shuffle = shuffled
    }
}
