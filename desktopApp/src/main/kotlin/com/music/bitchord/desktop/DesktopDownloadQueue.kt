package com.music.bitchord.desktop

import com.music.bitchord.data.model.Song
import com.music.bitchord.desktop.downloads.Downloads
import com.music.bitchord.desktop.downloads.DownloadStep
import com.music.bitchord.desktop.downloads.Got
import com.music.bitchord.desktop.downloads.Place
import com.music.bitchord.desktop.downloads.Served
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicLong

/** Where a track is between "not on this computer" and "on it". */
sealed interface DesktopDownloadState {

    /** Accepted, waiting for the one in front of it. */
    data object Queued : DesktopDownloadState

    /** [fraction] is 0f until the length is known, which is the first thing asked for. */
    data class Running(val fraction: Float, val step: DownloadStep = DownloadStep.DOWNLOADING) : DesktopDownloadState

    /** Set aside by the listener. [restarts] when it cannot carry on from [fraction] and begins again. */
    data class Paused(val fraction: Float, val restarts: Boolean) : DesktopDownloadState

    data class Failed(val reason: String) : DesktopDownloadState
}

/** One row of the downloads manager. */
data class DesktopDownloadItem(
    val song: Song,
    val state: DesktopDownloadState,
    /** The order it was asked for in, which is the order the queue reaches it in. */
    val sequence: Long,
    /** Everywhere it is wanted: folders of playlists and albums, and null for the single downloads. Fetched once for all. */
    val places: Set<Place?> = SINGLE,
) {
    companion object { val SINGLE = setOf<Place?>(null) }
}

/** How a playlist or album being downloaded is getting on. A song counts once, however often it is in the list. */
internal data class DownloadBatch(
    val id: String,
    val title: String,
    val folder: String,
    val total: Int,
    val fetched: Int = 0,
    val reused: Int = 0,
    val there: Int = 0,
    /** Called off by the listener. */
    val skipped: Int = 0,
    val failed: Set<String> = emptySet(),
    val startedAt: Long = System.currentTimeMillis(),
) {
    val done get() = fetched + reused + there
    val settled get() = done + skipped + failed.size >= total

    /** Seconds still to go, once enough has been fetched for that to mean something. */
    fun secondsLeft(now: Long = System.currentTimeMillis()): Long? {
        val spent = now - startedAt
        if (settled || fetched < 3 || spent < 20_000) return null
        return spent / fetched * (total - done - skipped - failed.size) / 1000
    }
}

/** A song that has just arrived. */
internal class DownloadArrival(val song: Song, val path: java.nio.file.Path, val got: Got)

internal val DesktopDownloadItem.isUnderWay: Boolean get() = state is DesktopDownloadState.Queued || state is DesktopDownloadState.Running

/**
 * The download queue, and what came out of it.
 *
 * Android's `Downloads` split, kept: [active] is what is happening now and lives only in memory,
 * because a transfer interrupted by the process dying did not happen; what exists on disk is the
 * files themselves, which the library scan finds on its own.
 *
 * [WORKERS] run at once, each pulling from the same queue, so one slow track does not hold up the
 * rest and a release asked for as a whole arrives in the order it was asked for.
 */
object DesktopDownloadQueue {

    /** How many transfers run at once. Android's `DownloadService` uses the same number. */
    internal const val WORKERS = 4

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    private val sequence = AtomicLong(0)

    /** Asked for, not yet claimed by a worker. Insertion-ordered, which is queue order. */
    private val pending = LinkedHashMap<String, DesktopDownloadItem>()

    /** Claimed by a worker; the job is attached once it exists, and more places may be asked for meanwhile. */
    private class Claim(var job: Job?, val left: LinkedHashSet<Place?>)
    private val running = LinkedHashMap<String, Claim>()

    private var workers = 0

    /** How one song gets to one place; a test puts its own here. */
    internal var transfer: suspend (Song, Place?, (DownloadStep) -> Unit, (Long, Long?) -> Unit) -> Result<Served> =
        { song, place, step, progress -> Downloads.desk.serve(song, place, step, progress) }

    /** Told each time a playlist or album has nothing left under way. */
    internal var settled: suspend (DownloadBatch) -> Unit = { Downloads.desk.writeList(it.id) }

    private val _active = MutableStateFlow<Map<String, DesktopDownloadItem>>(emptyMap())

    /** Everything queued, running or just failed, keyed by videoId. */
    val active: StateFlow<Map<String, DesktopDownloadItem>> = _active

    private val _batches = MutableStateFlow<Map<String, DownloadBatch>>(emptyMap())

    /** Playlists and albums asked for since Brio started, until they are cleared away. */
    internal val batches: StateFlow<Map<String, DownloadBatch>> = _batches

    private val _arrived = MutableStateFlow<List<DownloadArrival>>(emptyList())

    /** The last few songs to arrive, newest first. */
    internal val arrived: StateFlow<List<DownloadArrival>> = _arrived

    private val _finished = MutableSharedFlow<Song>(extraBufferCapacity = 64)

    /** Tracks that reached disk, for the library to record. */
    val finished: SharedFlow<Song> = _finished

    /**
     * Adds [song] to the queue, unless it is already in it.
     *
     * A second tap on a track already queued or running is a no-op rather than a second transfer:
     * the row it would produce is the same row.
     */
    fun enqueue(song: Song) = enqueueAll(listOf(song))

    fun enqueueAll(songs: List<Song>) = add(songs.map { it to DesktopDownloadItem.SINGLE })

    /** Asks for a whole playlist or album. */
    internal fun enqueue(batch: DownloadBatch, songs: List<Pair<Song, Place>>) {
        // Asked for again while under way: what is not in it yet is all that is added.
        val fresh = synchronized(lock) {
            val before = _batches.value[batch.id]?.takeUnless { it.settled }
            val under = if (before == null) emptySet() else _active.value.filterValues { item -> item.places.any { it?.collection == batch.id } }.keys
            val fresh = songs.filter { it.first.videoId !in under }
            _batches.value += batch.id to (before?.copy(total = before.total + fresh.size) ?: batch.copy(total = fresh.size))
            if (fresh.isEmpty() && before == null) scope.launch { settled(batch) }
            fresh
        }
        add(fresh.map { (song, place) -> song to setOf(place) })
    }

    /** Takes a finished playlist or album off the list. */
    internal fun clearBatch(id: String) = synchronized(lock) { if (_batches.value[id]?.settled == true) _batches.value -= id }

    internal fun clearArrived() { _arrived.value = emptyList() }

    /** One pass and one update however many there are: a list can have thousands. */
    private fun add(asked: List<Pair<Song, Set<Place?>>>) {
        val items = synchronized(lock) {
            asked.filter { it.first.videoId.isNotBlank() }.mapNotNull { (song, places) ->
                val id = song.videoId
                running[id]?.let { it.left += places; return@mapNotNull null }
                val waiting = pending[id]
                // A paused or failed one that is asked for again goes on for all it was wanted for.
                val lists = places.mapTo(HashSet()) { it?.collection }
                val aside = _active.value[id]?.takeIf { waiting == null }?.places.orEmpty().filterNot { it?.collection in lists }.toSet()
                (waiting?.copy(places = waiting.places + places) ?: DesktopDownloadItem(song, DesktopDownloadState.Queued, sequence.incrementAndGet(), aside + places))
                    .also { pending[id] = it }
            }
        }
        if (items.isEmpty()) return
        recount(items.associate { it.song.videoId to it.places }) { batch, id -> batch.copy(failed = batch.failed - id) }
        _active.update { it + items.associateBy { item -> item.song.videoId } }
        ensureWorkers()
    }

    /** Changes the count of every batch that wants one of the songs in [places]. */
    private fun recount(places: Map<String, Set<Place?>>, change: (DownloadBatch, String) -> DownloadBatch) {
        if (places.values.all { all -> all.all { it == null } }) return
        val ended = mutableListOf<DownloadBatch>()
        synchronized(lock) {
            val now = _batches.value.toMutableMap()
            for ((id, all) in places) for (place in all) {
                val batch = now[place?.collection ?: continue] ?: continue
                now[batch.id] = change(batch, id)
            }
            now.values.filterTo(ended) { it.settled && _batches.value[it.id]?.settled == false }
            _batches.value = now
        }
        ended.forEach { batch -> scope.launch { settled(batch) } }
    }

    /**
     * Drops [videoId] from the queue, or stops it if it is one of the ones running.
     *
     * Dropping it from [running] is what makes this safe in the gap between a track being dequeued
     * and its job existing: a cancel landing in that window finds no job to stop, but [onRunning]
     * then finds the id it was told to run is no longer wanted and stops it on arrival.
     */
    fun cancel(videoId: String) {
        stop(setOf(videoId))
    }

    private fun stop(ids: Set<String>) {
        val before = _active.value
        val places = HashMap<String, Set<Place?>>()
        val jobs = synchronized(lock) {
            ids.mapNotNull { id ->
                val waiting = pending.remove(id)
                val claim = running.remove(id)
                places[id] = claim?.left?.toSet() ?: waiting?.places ?: before[id]?.places.orEmpty()
                claim?.job
            }
        }
        jobs.forEach { it.cancel() }
        ids.forEach(DesktopDownloadManager::cancel)
        // A download called off is not something anyone needs reminding to check on, so it leaves
        // the manager rather than sitting in it as a permanent "cancelled" row.
        _active.update { it - ids }
        recount(places) { batch, id -> batch.copy(skipped = batch.skipped + 1, failed = batch.failed - id) }
    }

    /** Stops [videoId] but keeps its row, and what has arrived so far, for [retry] to carry on with. */
    fun pause(videoId: String) = pauseAll(listOf(videoId))

    fun pauseAll(ids: Collection<String> = _active.value.keys.toList()) {
        val now = _active.value
        val items = ids.mapNotNull { now[it] }.filter { it.isUnderWay }
        val jobs = mutableListOf<Job>()
        val paused = synchronized(lock) {
            items.associate { item ->
                val id = item.song.videoId
                val restarts = id in DesktopDownloadManager.segmented
                val fraction = (item.state as? DesktopDownloadState.Running)?.takeIf { it.step == DownloadStep.DOWNLOADING }?.fraction?.takeUnless { restarts } ?: 0f
                pending.remove(id)
                val claim = running.remove(id)
                claim?.job?.let(jobs::add)
                id to item.copy(state = DesktopDownloadState.Paused(fraction, restarts), places = claim?.left?.toSet() ?: item.places)
            }
        }
        _active.update { current -> current + paused.filterKeys(current::containsKey) }
        jobs.forEach { it.cancel() }
        paused.keys.forEach(DesktopDownloadManager::cancel)
    }

    fun cancelAll() = stop(_active.value.keys.toSet())

    /** Drops the finished and failed rows, leaving whatever is still going. */
    fun clearFinished() {
        _active.update { current ->
            current.filterValues { it.state !is DesktopDownloadState.Failed }
        }
    }

    /** Puts a failed or paused track back at the end of the queue. */
    fun retry(videoId: String) = retryAll(listOf(videoId))

    /** As [retry] for many; those under way are left alone. */
    fun retryAll(ids: Collection<String> = _active.value.keys.toList()) {
        val items = ids.mapNotNull(_active.value::get).filterNot { it.isUnderWay }
        add(items.map { it.song to it.places })
    }

    private fun ensureWorkers() {
        val toStart = synchronized(lock) {
            val wanted = minOf(WORKERS, pending.size + running.size)
            val starting = (wanted - workers).coerceAtLeast(0)
            workers += starting
            starting
        }
        repeat(toStart) { scope.launch { work() } }
    }

    private suspend fun work() {
        try {
            while (true) {
                val item = takeNext() ?: return
                val id = item.song.videoId
                _active.update { if (stillWanted(id)) it + (id to item.copy(state = DesktopDownloadState.Running(0f, DownloadStep.CHECKING))) else it }
                while (true) {
                    val next = synchronized(lock) { running[id]?.left?.let { left -> if (left.isEmpty()) null else listOf(left.first()) } }
                    if (next == null) {
                        // The row goes before the claim does, so that asking again just now makes a new one of each.
                        val over = synchronized(lock) {
                            val claim = running[id]
                            if (claim != null && claim.left.isNotEmpty()) return@synchronized false
                            if (claim != null) { running.remove(id); _active.update { it - id } }
                            true
                        }
                        if (over) break else continue
                    }
                    val place = next.single()
                    val result = runCatching {
                        // A job of its own, so calling one song off leaves this worker to fetch the next.
                        supervisorScope {
                            val fetching = async(start = CoroutineStart.LAZY) { fetch(id, item, place) }
                            onRunning(id, fetching)
                            fetching.await()
                        }
                    }.getOrElse { Result.failure(it) }
                    val served = result.getOrElse { cause ->
                        failed(id, item, cause)
                        null
                    } ?: break
                    // Paused or called off at the last moment: it is counted when it is asked for again.
                    val counts = synchronized(lock) { running[id]?.left?.remove(place) == true }
                    served.record?.let { _finished.emit(it) }
                    _arrived.update { (listOf(DownloadArrival(item.song, served.path, served.got)) + it.filterNot { old -> old.path == served.path }).take(MOST_ARRIVED) }
                    if (counts) recount(mapOf(id to setOf(place))) { batch, _ ->
                        when (served.got) {
                            Got.FETCHED -> batch.copy(fetched = batch.fetched + 1)
                            Got.REUSED -> batch.copy(reused = batch.reused + 1)
                            Got.THERE -> batch.copy(there = batch.there + 1)
                        }
                    }
                }
            }
        } finally {
            synchronized(lock) { workers-- }
        }
    }

    private suspend fun fetch(id: String, item: DesktopDownloadItem, place: Place?): Result<Served> {
        var step = DownloadStep.CHECKING
        var shown = 0f
        fun show(fraction: Float) = _active.update { current ->
            // Only while it is still the running row: a cancel removes it and a pause
            // sets it aside, and writing here would undo either.
            if (current[id]?.state !is DesktopDownloadState.Running) current
            else current + (id to item.copy(state = DesktopDownloadState.Running(fraction, step)))
        }
        return transfer(item.song, place, { step = it; shown = 0f; show(0f) }) { downloaded, total ->
            val fraction = if (total != null && total > 0L) (downloaded.toDouble() / total).toFloat().coerceIn(0f, 1f) else 0f
            // A song arrives in tens of thousands of pieces; the row need not be told of each.
            if (fraction - shown >= 0.005f || fraction < shown || fraction == 1f && shown < 1f) { shown = fraction; show(fraction) }
        }
    }

    private fun failed(id: String, item: DesktopDownloadItem, cause: Throwable) {
        // A cancelled transfer already left the manager; it is not a failure to report.
        val left = synchronized(lock) {
            if (cause is kotlinx.coroutines.CancellationException || _active.value[id]?.state !is DesktopDownloadState.Running) return
            running.remove(id)?.left?.toSet() ?: return
        }
        val reason = cause.message?.takeIf(String::isNotBlank) ?: "The download did not finish"
        _active.update { it + (id to item.copy(state = DesktopDownloadState.Failed(reason), places = left)) }
        recount(mapOf(id to left)) { batch, song -> batch.copy(failed = batch.failed + song) }
        DesktopTrackLog.log("download failed for '${item.song.title}' — $reason")
    }

    /**
     * The next track to fetch, or null when the queue is empty.
     *
     * Claims it as running under the same lock that removed it, so there is no instant where a
     * track is in neither the queue nor the running slot and a [cancel] for it would quietly do
     * nothing.
     */
    private fun takeNext(): DesktopDownloadItem? = synchronized(lock) {
        val entry = pending.entries.firstOrNull() ?: return null
        pending.remove(entry.key)
        running[entry.key] = Claim(null, LinkedHashSet(entry.value.places))
        entry.value
    }

    private fun stillWanted(videoId: String) = synchronized(lock) { videoId in running }

    /** Attaches the job fetching [videoId], unless it has been cancelled meanwhile. */
    private fun onRunning(videoId: String, job: Job?) {
        val cancelled = synchronized(lock) {
            val claim = running[videoId] ?: return@synchronized true
            claim.job = job
            false
        }
        if (cancelled) job?.cancel()
    }

    private const val MOST_ARRIVED = 5
}
