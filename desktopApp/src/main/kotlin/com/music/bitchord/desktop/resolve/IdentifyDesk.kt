package com.music.bitchord.desktop.resolve

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.durationMillis
import com.music.bitchord.desktop.DesktopAudioDecoder
import com.music.bitchord.desktop.DesktopPcmFormat
import com.music.bitchord.desktop.DesktopStreamFormat
import com.music.bitchord.desktop.DesktopStrings
import com.music.bitchord.desktop.DesktopTrackLog
import com.music.bitchord.desktop.SoundPicture
import com.music.bitchord.desktop.metadata.StudioDraft
import com.music.bitchord.desktop.metadata.TagField
import com.music.bitchord.desktop.metadata.TrackFile
import com.music.bitchord.desktop.workspace.JsonLines
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import kotlin.io.path.nameWithoutExtension
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

internal enum class Standing { WAITING, LOOKED, FAILED }

/** One song to identify and what came of it. [confirmed] is the listener's own word, which nothing here changes by itself. */
@Serializable
internal data class Identified(
    val key: String, val wanted: Recording, val file: String? = null, val at: Long = 0, val standing: Standing = Standing.WAITING,
    val listings: List<Listing> = emptyList(), val trouble: String = "", val confirmed: String? = null, val confirmedAt: Long = 0,
) {
    val judgement: Judgement by lazy { classify(wanted, listings) }
    val chosen: Listing? get() = confirmed?.let { id -> listings.firstOrNull { it.id == id } }

    companion object {
        fun of(file: TrackFile): Identified {
            // A file without tags is often named "01 - Artist - Title".
            val parts = file.path.nameWithoutExtension.replace(Regex("""^\d{1,3}[\s._-]+"""), "").split(Regex("""\s+[-–—]\s+"""), 2)
            val named = file.fields[TagField.TITLE] == null
            val title = file.fields[TagField.TITLE] ?: parts.last().trim()
            val artist = file.fields[TagField.ARTIST] ?: parts.takeIf { named && it.size == 2 }?.first()?.trim().orEmpty()
            return Identified(
                "file:" + file.path.toString().lowercase(),
                Recording(title, artist, file.fields[TagField.ALBUM], file.seconds, file.fields[TagField.ISRC], date = file.fields[TagField.DATE], from = if (named) FROM_NAME else FROM_FILE), file.path.toString(),
            )
        }

        fun of(song: Song): Identified? = if (song.title.isBlank()) null else of(LinkReader.of(song, "Brio").copy(videoId = null))
            .let { found -> song.localPath?.let { found.copy(key = "file:" + it.lowercase(), file = it) } ?: found }

        fun of(recording: Recording) = Identified("song:" + listOf(recording.title.lowercase(), recording.artist.lowercase(), recording.seconds ?: "").joinToString("|"), recording)

        const val FROM_FILE = "tags"
        const val FROM_NAME = "name"
    }
}

/**
 * Everything identified, on this computer only. Each change is one line added to a file, the newest
 * line of a song standing, so a power cut costs at most the line being written.
 */
internal class MatchBook(private val file: Path? = JsonLines.place("resolve-matches.jsonl")) {
    private val json = Json { ignoreUnknownKeys = true }
    private val by = LinkedHashMap<String, Identified>()

    @Synchronized
    fun load(): List<Identified> {
        by.clear()
        val lines = runCatching { file?.takeIf(Files::exists)?.let(Files::readAllLines) }.getOrNull().orEmpty().filter(String::isNotBlank)
        lines.forEach { line -> runCatching { json.decodeFromString(Identified.serializer(), line) }.getOrNull()?.let { if (it.at < 0) by.remove(it.key) else { by.remove(it.key); by[it.key] = it } } }
        // What the listener confirmed is never dropped to make room.
        val over = by.values.count { it.confirmed == null } - MOST
        if (over > 0) by.values.filter { it.confirmed == null }.take(over).forEach { by.remove(it.key) }
        if (over > 0 || lines.size > by.size * 2 + 200) write()
        return by.values.toList()
    }

    @Synchronized
    fun put(entries: List<Identified>) {
        entries.forEach { by.remove(it.key); by[it.key] = it }
        append(entries)
    }

    @Synchronized
    fun remove(entries: List<Identified>) {
        entries.forEach { by.remove(it.key) }
        // A line that says it is gone.
        append(entries.map { Identified(it.key, Recording("", ""), at = -1) })
    }

    private fun append(entries: List<Identified>) {
        val target = file ?: return
        if (entries.isEmpty()) return
        runCatching {
            Files.createDirectories(target.parent)
            Files.writeString(target, entries.joinToString("") { json.encodeToString(Identified.serializer(), it) + "\n" }, StandardOpenOption.CREATE, StandardOpenOption.APPEND)
        }.onFailure { DesktopTrackLog.log("resolve: matches were not saved: ${it.javaClass.simpleName}") }
    }

    private fun write() {
        val target = file ?: return
        runCatching {
            val part = target.resolveSibling("${target.fileName}.part")
            Files.write(part, by.values.map { json.encodeToString(Identified.serializer(), it) })
            Files.move(part, target, StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private companion object { const val MOST = 20_000 }
}

/** What Brio itself read from a file's sound, as against what a catalogue says of the song. */
internal class FileSound(val format: DesktopStreamFormat, val size: Long)

/**
 * The state behind Resolve's Identify page: songs waiting to be identified, what was found for each,
 * and what the listener confirmed. One question at a time, slowly, and it can be stopped and gone on
 * with, also after Brio was closed.
 */
@Stable
internal class IdentifyDesk(
    private val scope: CoroutineScope,
    private val finder: Finder = Finder(),
    private val reader: LinkReader = LinkReader(),
    private val book: MatchBook = MatchBook(),
    private val patience: Long = 1_500,
) {
    /** Newest last; null until it has been read. */
    var entries by mutableStateOf<List<Identified>?>(null)
        private set
    /** Done out of all in this go; null when it is not running. */
    var running by mutableStateOf<Pair<Int, Int>?>(null)
        private set
    /** Reading files to be added. */
    var adding by mutableStateOf(false)
        private set
    /** Why it stopped by itself, or that it waits for a catalogue. */
    var note by mutableStateOf<String?>(null)
        private set
    /** The one being compared. */
    var open by mutableStateOf<String?>(null)
    /** Looking for other candidates by hand. */
    var searching by mutableStateOf(false)
        private set
    var searchTrouble by mutableStateOf<String?>(null)
        private set

    private var job: Job? = null
    private var search: Job? = null
    /** One change of the list at a time, in the order they were asked for. */
    private val turn = Mutex()

    val opened: Identified? get() = open?.let { key -> entries?.firstOrNull { it.key == key } }
    val waiting: Int get() = entries?.count { it.standing == Standing.WAITING } ?: 0

    fun load() { if (entries == null) scope.launch { turn.withLock { known() } } }

    private suspend fun known(): List<Identified> = entries ?: withContext(Dispatchers.Default) { book.load().onEach { it.judgement } }.also { entries = it }

    private suspend fun put(changed: List<Identified>) {
        if (changed.isEmpty()) return
        // Weighed here, away from the drawing thread, which would otherwise do it for thousands at once.
        withContext(Dispatchers.Default) { changed.forEach { it.judgement } }
        val by = changed.associateBy { it.key }
        val now = known()
        entries = now.map { by[it.key] ?: it } + changed.filter { one -> now.none { it.key == one.key } }
        withContext(Dispatchers.IO) { book.put(changed) }
    }

    /**
     * Adds what [find] comes up with and starts. A song already looked up is left alone unless what is
     * known of it has changed, and one the listener confirmed always is.
     */
    fun add(find: suspend () -> List<Identified>) {
        if (adding) return
        adding = true
        note = null
        scope.launch {
            try {
                val found = withContext(Dispatchers.IO) { find() }.distinctBy { it.key }
                val fresh = turn.withLock {
                    val old = known().associateBy { it.key }
                    found.filter { one -> old[one.key].let { it == null || it.confirmed == null && (it.standing == Standing.FAILED || it.wanted != one.wanted) } }.also { put(it) }
                }
                if (fresh.isEmpty()) note = if (found.isEmpty()) DesktopStrings["rs_add_none", "No songs were found there"] else DesktopStrings["rs_add_known", "All of those have been looked up already"]
                if (found.size == 1) open = found.single().key
                if (waiting > 0) start()
            } finally {
                adding = false
            }
        }
    }

    /** Looks up everything that waits, one after the other. */
    fun start() {
        if (job?.isActive == true) return
        note = null
        job = scope.launch {
            var done = 0
            try {
                while (true) {
                    val next = turn.withLock { known() }.firstOrNull { it.standing == Standing.WAITING } ?: break
                    running = done to done + waiting
                    val listings = try {
                        patiently { finder.find(next.wanted) } ?: return@launch
                    } catch (stop: CancellationException) {
                        throw stop
                    } catch (odd: Exception) {
                        DesktopTrackLog.log("resolve: ${odd.javaClass.simpleName}: ${odd.message}")
                        settle(next) { it.copy(standing = Standing.FAILED, at = System.currentTimeMillis(), trouble = DesktopStrings["rs_odd_answer", "The catalogue's answer could not be used"]) }
                        done++
                        continue
                    }
                    settle(next) { it.copy(standing = Standing.LOOKED, at = System.currentTimeMillis(), listings = listings, trouble = "") }
                    done++
                }
                note = null
            } finally {
                running = null
            }
        }
    }

    /** Tries again after longer and longer waits. Null when it gave up: what waits stays waiting, and nothing found before is touched. */
    private suspend fun patiently(find: suspend () -> List<Listing>): List<Listing>? {
        for (attempt in 0..TRIES) {
            val wait = try {
                return find().also { note = null }
            } catch (busy: Busy) {
                note = DesktopStrings["rs_waiting", "The catalogue asked Brio to slow down. Waiting…"]
                busy.seconds?.let { it * 1_000 } ?: 0
            } catch (offline: IOException) {
                note = DesktopStrings["rs_retrying", "The catalogue cannot be reached. Trying again…"]
                0
            }
            if (attempt < TRIES) delay(maxOf(wait, patience shl attempt).coerceAtMost(30_000))
        }
        note = DesktopStrings["rs_paused", "Paused: the catalogue cannot be reached just now. Everything found so far is kept; press Continue later"]
        return null
    }

    /** Applies [change] to [one] as it is now, which may have been confirmed or removed meanwhile. */
    private suspend fun settle(one: Identified, change: (Identified) -> Identified) = turn.withLock {
        known().firstOrNull { it.key == one.key }?.takeIf { it.confirmed == null && it.wanted == one.wanted }?.let { put(listOf(change(it))) }
    }

    fun stop() { job?.cancel(); note = null }

    /** Looks these up again, but never one that was confirmed. */
    fun retry(which: List<Identified>) {
        scope.launch {
            // What was found before stays until there is something newer.
            turn.withLock { val keys = which.mapTo(HashSet()) { it.key }; put(known().filter { it.key in keys && it.confirmed == null }.map { it.copy(standing = Standing.WAITING, trouble = "") }) }
            start()
        }
    }

    fun confirm(one: Identified, listing: Listing) = change(one) { it.copy(confirmed = listing.id, confirmedAt = System.currentTimeMillis(), standing = Standing.LOOKED, listings = (it.listings + listing).distinctBy(Listing::id)) }

    /** Confirms the sure ones among [which] together. The rest are left for the listener. */
    fun confirmSure(which: List<Identified>) = scope.launch {
        turn.withLock {
            val keys = which.mapTo(HashSet()) { it.key }
            val now = System.currentTimeMillis()
            put(known().filter { it.key in keys && it.sure }.map { it.copy(confirmed = it.judgement.best!!.listing.id, confirmedAt = now) })
        }
    }

    /** Takes back a confirmation; what was found stays. */
    fun unconfirm(one: Identified) = change(one) { it.copy(confirmed = null, confirmedAt = 0) }

    private fun change(one: Identified, how: (Identified) -> Identified) { scope.launch { turn.withLock { known().firstOrNull { it.key == one.key }?.let { put(listOf(how(it))) } } } }

    fun remove(which: List<Identified>) {
        scope.launch {
            val keys = which.mapTo(HashSet()) { it.key }
            turn.withLock { entries = known().filterNot { it.key in keys }; withContext(Dispatchers.IO) { book.remove(which) } }
            if (open in keys) open = null
        }
    }

    /** Files Brio moved or renamed keep what was found for them. */
    suspend fun moved(places: Map<Path, Path>) = turn.withLock {
        val to = places.entries.associate { "file:" + it.key.toString().lowercase() to it.value.toString() }
        val gone = known().filter { it.key in to }
        if (gone.isEmpty()) return@withLock
        val now = gone.map { it.copy(key = "file:" + to.getValue(it.key).lowercase(), file = to.getValue(it.key)) }
        val keys = gone.mapTo(HashSet()) { it.key }
        entries = known().filterNot { it.key in keys }
        withContext(Dispatchers.IO) { book.remove(gone) }
        put(now)
    }

    fun searchTroubleOff() { search?.cancel(); searching = false; searchTrouble = null }

    /** More candidates for [one], from words, an ISRC or a link the listener gave. */
    fun look(one: Identified, words: String) {
        search?.cancel()
        searchTrouble = null
        searching = true
        search = scope.launch {
            try {
                val found = finder.words(words, reader)
                if (found.isEmpty()) searchTrouble = DesktopStrings["rs_look_none", "Nothing was found for that"]
                else turn.withLock { known().firstOrNull { it.key == one.key }?.let { put(listOf(it.copy(listings = (found.take(BY_HAND) + it.listings).distinctBy(Listing::id).take(MOST_LISTED).let { list -> it.chosen?.let { own -> (list + own).distinctBy(Listing::id) } ?: list }, standing = Standing.LOOKED, at = System.currentTimeMillis()))) } }
            } catch (stop: CancellationException) {
                throw stop
            } catch (failure: Exception) {
                searchTrouble = (failure as? LinkTrouble)?.message ?: DesktopStrings["rs_failed", "That could not be looked up just now. Check your connection and try again"]
            } finally {
                if (search === coroutineContext[Job]) searching = false
            }
        }
    }

    internal companion object {
        private const val TRIES = 7
        private const val BY_HAND = 8
        private const val MOST_LISTED = 16
        val Identified.sure get() = confirmed == null && standing == Standing.LOOKED && judgement.certainty == Certainty.STRONG

        /** What Metadata's editor is to show for these files: only what is confirmed and differs from what they hold. */
        fun draft(which: List<Identified>, files: List<TrackFile>): StudioDraft {
            val by = which.associateBy { it.key }
            val each = files.mapNotNull { file ->
                val one = by["file:" + file.path.toString().lowercase()] ?: return@mapNotNull null
                val listing = one.chosen ?: return@mapNotNull null
                file.path to listing.tags(file.fields[TagField.ALBUM]).filter { (field, value) -> file.fields[field] != value && !(field == TagField.DATE && file.fields[field].orEmpty().startsWith(value)) }
            }.filter { it.second.isNotEmpty() }.toMap()
            // One song is put into the editor's own fields, where each can be typed over.
            return if (files.size == 1) StudioDraft(each.values.firstOrNull().orEmpty()) else StudioDraft(each = each)
        }

        /** Opens the file with the player's own decoder and says what it found. */
        fun sound(file: Path): FileSound? = runCatching {
            val decoder = DesktopAudioDecoder()
            try {
                decoder.open(file.toString(), requested = DesktopPcmFormat(44_100, 2, bytesPerSample = 4, isFloat = true)).getOrThrow()
                decoder.measuredFormat?.let { FileSound(it, Files.size(file)) }
            } finally {
                decoder.close()
            }
        }.getOrNull()

        /** Where a song's sound ends, in Hz: the highest band that is heard in at least a twentieth of it. Null when it is close to silent. */
        fun highest(picture: SoundPicture): Int? {
            val columns = picture.columns
            fun level(column: Int, row: Int) = picture.levels[column * SoundPicture.ROWS + row].toInt() and 0xff
            val heard = 255 * (1 - AUDIBLE_DB / SoundPicture.FLOOR_DB)
            val row = (SoundPicture.ROWS - 1 downTo 0).firstOrNull { row -> (0 until columns).count { level(it, row) >= heard } * 20 >= columns } ?: return null
            return (row + 1) * picture.sampleRate / 2 / SoundPicture.ROWS
        }
        private const val AUDIBLE_DB = -85.0
    }
}
