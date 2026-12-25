package com.music.bitchord.desktop.metadata

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.music.bitchord.data.model.Song
import com.music.bitchord.desktop.DesktopArtworkCache
import com.music.bitchord.desktop.DesktopLocalArtwork
import com.music.bitchord.desktop.DesktopLocalMusic
import com.music.bitchord.desktop.DesktopStrings
import com.music.bitchord.desktop.DesktopTrackLog
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Which files the studio is looking at. */
internal class StudioSource(val label: String, val places: List<Path>, /** Files only, already known, so nothing is searched for. */ val files: Boolean = false) {
    /** A whole drive is a great deal to change at one click, so it is asked about by name. */
    val wholeDrive: Path? get() = places.firstOrNull { !files && it.toAbsolutePath().let { path -> path == path.root } }
}

internal enum class StudioPage { FILES, REPAIR, WORKING, RESULTS }

internal enum class StudioFilter(val key: String, val label: String) {
    ALL("all", "All files"), ISSUES("issues", "Needs attention"), ARTWORK("artwork", "Missing artwork"), DETAILS("details", "Incomplete details"), LIMITED("limited", "Cannot be changed");

    fun shows(file: TrackFile) = when (this) {
        ALL -> true
        ISSUES -> file.limit == null && (file.wantsArtwork || file.wantsDetails)
        ARTWORK -> file.wantsArtwork
        DETAILS -> file.wantsDetails
        LIMITED -> file.limit != null
    }
}

/** What has been typed or chosen for the songs in the editor, and not written yet. */
internal data class StudioDraft(val fields: Map<TagField, String> = emptyMap(), val cover: CoverChange = CoverChange.Keep, /** What is only for one file: its number, or what it was identified as. */ val each: Map<Path, Map<TagField, String>> = emptyMap()) {
    val isEmpty get() = fields.isEmpty() && each.isEmpty() && cover == CoverChange.Keep
    fun change(file: Path) = TagChange((fields + each[file].orEmpty()).mapValues { TagChange.clean(it.key, it.value) }, cover)
}

/**
 * The studio's state and its work. It belongs to the app rather than to the window it is shown in,
 * so a repair goes on when that is closed and can be looked at again.
 */
@Stable
internal class MetadataStudio(
    private val scope: CoroutineScope,
    private val downloads: () -> List<Song>,
    private val local: () -> List<Song>,
    /** Everything played or listed that is not a file here; read away from the drawing thread. */
    private val library: () -> List<Song>,
    private val changed: suspend (List<RepairResult>, edited: Boolean) -> Unit,
    private val fetch: (RepairNetwork) -> MusicCatalogue = ::MusicCatalogue,
    private val settings: MetadataSettings = MetadataSettings(),
    private val diary: RepairHistory = RepairHistory(),
    private val backups: TagBackups = TagBackups(),
    private val cache: TrackCache = TrackCache(),
    /** Told where files went when Brio gave them another name or place, before anything reads the library again. */
    private val relocated: suspend (Map<Path, Path>) -> Unit = {},
) {

    /** The studio is up in a window of its own. */
    var open by mutableStateOf(false)
    /** Set while Brio Metadata is open: shows the studio's files there, in place of a window. */
    var home: (() -> Unit)? = null
    /** How far down the list of files is, which outlives a visit to another page. */
    val scroll = LazyListState()
    var page by mutableStateOf(StudioPage.FILES)
        private set
    var source by mutableStateOf<StudioSource?>(null)
        private set

    // ── What was found ──
    var files by mutableStateOf<List<TrackFile>>(emptyList())
        private set
    var skipped by mutableStateOf<List<DesktopLocalMusic.Skipped>>(emptyList())
        private set
    /** Files read out of files found; null when nothing is being read. */
    var scanning by mutableStateOf<Pair<Int, Int>?>(null)
        private set
    var filter by mutableStateOf(StudioFilter.ALL)
    var query by mutableStateOf("")
    var ticked by mutableStateOf<Set<Path>>(emptySet())
        private set
    /** The song open in the editor when none are ticked. */
    var focused by mutableStateOf<Path?>(null)
        private set

    // ── The editor ──
    var draft by mutableStateOf(StudioDraft())
    var reviewing by mutableStateOf(false)
    var saving by mutableStateOf(false)
        private set
    var savedNote by mutableStateOf<String?>(null)

    // ── The repair ──
    var options by mutableStateOf(RepairOptions())
        private set
    var proposals by mutableStateOf<List<Proposal>>(emptyList())
        private set
    var planning by mutableStateOf<Pair<Int, Int>?>(null)
        private set
    /** Whether the catalogue has been asked, or only this computer. */
    var lookedUp by mutableStateOf(false)
        private set
    var trouble by mutableStateOf<String?>(null)
        private set
    var results by mutableStateOf<List<RepairResult>>(emptyList())
        private set
    var workTotal by mutableStateOf(0)
        private set
    var current by mutableStateOf("")
        private set
    var stopped by mutableStateOf(false)
        private set
    var usedBytes by mutableStateOf(0L)
        private set


    private val read = ConcurrentHashMap<Path, TrackFile>()
    private val loaded = java.util.concurrent.atomic.AtomicBoolean()
    private var reading: Job? = null
    private var work: Job? = null
    private var target: List<TrackFile> = emptyList()

    /** Changes being taken back, or files being moved: done out of all. */
    var turning by mutableStateOf<Pair<Int, Int>?>(null)
        private set
    private var turn: Job? = null

    val busy get() = page == StudioPage.WORKING || saving || turning != null

    /** The songs the editor is about. */
    val editing: List<TrackFile> get() = if (ticked.isNotEmpty()) files.filter { it.path in ticked } else files.filter { it.path == focused }

    val shown: List<TrackFile> get() {
        val wanted = query.trim()
        return files.filter { file ->
            filter.shows(file) && (wanted.isEmpty() || file.name.contains(wanted, true) || file.fields.values.any { it.contains(wanted, true) } || file.path.parent?.toString().orEmpty().contains(wanted, true))
        }
    }

    // ── Opening ──

    fun showDownloads() = show(StudioSource(DesktopStrings["downloads", "Downloads"], paths(downloads()), files = true))
    fun showLibrary() = show(StudioSource(DesktopStrings["local_music", "Local Music"], paths(local()), files = true))
    fun showEverything() = show(StudioSource(DesktopStrings["md_all_music", "All your music"], paths(downloads() + local()), files = true))
    fun showSongs(songs: List<Song>, label: String, repair: Boolean = false) = show(StudioSource(label, paths(songs), files = true), repair)
    fun showFiles(files: List<TrackFile>, label: String, repair: Boolean = false, only: StudioFilter = StudioFilter.ALL, edit: Boolean = false, draft: StudioDraft? = null) = show(StudioSource(label, files.map { it.path }, files = true), repair, only, edit, draft)
    fun showFolders(folders: List<Path>) = show(StudioSource(folders.joinToString(", "), folders))

    /** Songs without a file here, or sharing one with the rest of a cue sheet, come out as their files. */
    private fun paths(songs: List<Song>) = songs.mapNotNull { song -> song.localPath?.let { runCatching { Path.of(it) }.getOrNull() } }.distinct()

    /** [repair] goes straight on to what can be repaired in everything that is found, and [edit] to the editor with all of it. */
    fun show(next: StudioSource, repair: Boolean = false, only: StudioFilter = StudioFilter.ALL, edit: Boolean = false, draft: StudioDraft? = null) {
        home?.invoke() ?: run { open = true }
        // Work under way is shown rather than pushed aside.
        if (busy) return
        source = next
        page = StudioPage.FILES
        filter = only
        query = ""
        ticked = emptySet()
        focused = null
        forget()
        scroll.requestScrollToItem(0)
        scan(repair, edit, draft)
    }

    // ── The whole library, for Brio Metadata's own pages ──

    /** Every song of Brio's that has a file, as last read; null until it has been. */
    var all by mutableStateOf<List<TrackFile>?>(null)
        private set
    var checking by mutableStateOf<Pair<Int, Int>?>(null)
        private set
    private var check: Job? = null

    /** Reads the library's files. One that has not changed since it was last read is only looked at. */
    /** How many songs Brio has here. A page watches it, as at the start Local Music may not have been read yet. */
    val owned: Int get() = downloads().size + local().size

    fun checkLibrary() {
        if (check?.isActive == true) return
        check = scope.launch {
            try {
                do {
                    val had = owned
                    val found = withContext(Dispatchers.IO) { paths(downloads() + local()).filter(Files::isRegularFile) }
                    checking = 0 to found.size
                    all = refresh(found, mutableListOf()) { checking = it to found.size }
                } while (owned != had)
            } finally {
                checking = null
            }
        }
    }

    var history by mutableStateOf<List<RepairRun>?>(null)
        private set

    /** The goes at files whose old tags or places are still kept. */
    var undoable by mutableStateOf<Set<Long>>(emptySet())
        private set
    var undoNote by mutableStateOf<String?>(null)

    fun readHistory() {
        scope.launch {
            withContext(Dispatchers.IO) {
                val noted = diary.read()
                val kept = backups.runs()
                // Brio was closed or stopped in the middle of these, so nothing was noted at their end.
                if (!busy) (kept - noted.map { it.at }.toSet()).forEach { at ->
                    val songs = backups.copies(at).mapNotNull { runCatching { backups.read(it).song }.getOrNull() } + backups.moved(at).map { Path.of(it.to) }
                    if (songs.isEmpty()) backups.drop(at)
                    else diary.add(RepairRun.of(at, false, DesktopStrings["md_interrupted", "Interrupted before it finished"], songs.map { RepairResult(it, Outcome.REPAIRED, "Changed before the interruption") }, stopped = true, kind = if (backups.moved(at).isEmpty()) "" else RepairRun.MOVE))
                }
                diary.read().sortedByDescending { it.at } to backups.runs().toSet()
            }.let { (runs, kept) -> history = runs; undoable = kept }
        }
    }
    fun clearHistory() { scope.launch { withContext(Dispatchers.IO) { diary.clear(); backups.clear() }; history = emptyList(); undoable = emptySet() } }

    private suspend fun note(run: RepairRun) {
        if (run.total == 0) return
        withContext(Dispatchers.IO) { diary.add(run); backups.trim() }
        history = history?.let { listOf(run) + it }
        undoable = withContext(Dispatchers.IO) { backups.runs().toSet() }
    }

    /** Puts back what [run] changed, newest change first. A file changed again since is left alone and says so. */
    fun undo(run: RepairRun) {
        if (busy) return
        undoNote = null
        turning = 0 to 0
        turn = scope.launch {
            val done = mutableListOf<RepairResult>()
            var stopped = false
            try {
                if (run.kind == RepairRun.MOVE) done += Organiser.undo(run.at, backups) { at, all -> turning = at to all }
                else withContext(Dispatchers.IO) {
                    val copies = backups.copies(run.at)
                    val writer = SafeTagWriter()
                    for ((at, copy) in copies.withIndex()) {
                        turning = at to copies.size
                        val kept = runCatching { backups.read(copy) }.getOrNull()
                        if (kept == null) { done += RepairResult(copy, Outcome.FAILED, "The backup of its tags is damaged"); continue }
                        when (val result = writer.restore(kept.song, kept.tags) { !isActive }) {
                            is WriteResult.Failed -> done += RepairResult(kept.song, Outcome.FAILED, result.reason)
                            else -> { backups.done(run.at, copy); done += RepairResult(kept.song, Outcome.REPAIRED, "Put back as it was", runCatching { TrackFile.read(kept.song).fields }.getOrDefault(emptyMap()), true) }
                        }
                    }
                }
            } catch (stop: CancellationException) {
                stopped = true
                throw stop
            } finally {
                withContext(NonCancellable) {
                    val back = done.filter { it.outcome == Outcome.REPAIRED }
                    if (run.kind == RepairRun.MOVE) arrived(back.associate { it.path to it.holds }) else took(back, edited = run.byHand)
                    note(RepairRun.of(System.currentTimeMillis(), run.byHand, run.place, done, stopped, kind = RepairRun.UNDO))
                    undoNote = done.firstOrNull { it.outcome == Outcome.FAILED }?.let { DesktopStrings["md_undo_some", "%1\$s put back, %2\$s not. %3\$s: %4\$s"].format(count(back.size), count(done.size - back.size), it.path.fileName, it.note) }
                        ?: DesktopStrings["md_undone", "%s put back exactly as before"].format(count(back.size))
                    turning = null
                }
            }
        }
    }

    fun stopTurning() { turn?.cancel() }

    /** Carries out [plan]: each file is moved whole or not at all, and can be moved back. */
    fun organise(plan: List<Move>, place: String) {
        val moves = plan.filter { it.trouble == null && it.from != it.to }
        if (busy || moves.isEmpty()) return
        turning = 0 to moves.size
        undoNote = null
        turn = scope.launch {
            val at = System.currentTimeMillis()
            val done = java.util.concurrent.CopyOnWriteArrayList<RepairResult>()
            var stopped = false
            try {
                withContext(Dispatchers.IO) { Organiser.run(at, moves, backups, { !isActive }) { done += it; turning = done.size to moves.size } }
                stopped = done.size < moves.size
            } catch (stop: CancellationException) {
                stopped = true
                throw stop
            } finally {
                withContext(NonCancellable) {
                    val gone = done.filter { it.outcome == Outcome.REPAIRED }
                    arrived(gone.associate { it.path to it.holds })
                    note(RepairRun.of(at, false, place, done.toList(), stopped, kind = RepairRun.MOVE))
                    undoNote = done.firstOrNull { it.outcome == Outcome.FAILED }?.let { DesktopStrings["md_moved_some", "%1\$s moved, %2\$s not. %3\$s: %4\$s"].format(count(gone.size), count(done.size - gone.size), it.path.fileName, it.note) }
                        ?: DesktopStrings["md_moved", "%s moved. You can undo this in Repair History"].format(count(gone.size))
                    turning = null
                }
            }
        }
    }

    /** Songs that are there more than once, as last looked for. */
    var duplicates by mutableStateOf<List<DuplicateGroup>?>(null)
        private set
    var comparing by mutableStateOf<Pair<Int, Int>?>(null)
        private set
    private var comparison: Job? = null

    fun findDuplicates() {
        val songs = all ?: return
        if (comparing != null) return
        duplicates = null
        comparing = 0 to 0
        comparison = scope.launch {
            try {
                duplicates = withContext(Dispatchers.IO) { Duplicates.find(songs, { !isActive }) { done, total -> comparing = done to total } }
            } finally {
                comparing = null
            }
        }
    }

    fun stopComparing() { comparison?.cancel() }

    /** The one folder being organized, or null for all the music Brio knows. */
    var organiseRoot by mutableStateOf<Path?>(null)
        private set
    var organiseFiles by mutableStateOf<List<TrackFile>?>(null)
        private set
    private var organiseScan: Job? = null

    fun organiseIn(folder: Path?) {
        organiseScan?.cancel()
        organiseRoot = folder
        organiseFiles = null
        if (folder != null) organiseScan = scope.launch {
            val missed = mutableListOf<DesktopLocalMusic.Skipped>()
            organiseFiles = refresh(withContext(Dispatchers.IO) { MetadataScanner.find(listOf(folder), missed) }, missed)
        }
    }

    /** Files that are somewhere else now, here and in everything of Brio's that names them. */
    private suspend fun arrived(places: Map<Path, Path>) {
        if (places.isEmpty()) return
        relocated(places)
        places.keys.forEach(read::remove)
        val by = refresh(places.values.toList(), mutableListOf()).associateBy { it.path }
        fun now(file: TrackFile) = places[file.path]?.let(by::get) ?: file
        files = files.map(::now)
        all = all?.map(::now)
        source = source?.let { if (it.files) StudioSource(it.label, it.places.map { path -> places[path] ?: path }, true) else it }
        ticked = ticked.mapTo(LinkedHashSet()) { places[it] ?: it }
        focused = focused?.let { places[it] ?: it }
        organiseFiles = organiseFiles?.map(::now)
        duplicates = null
    }

    fun rescan() { if (!busy) scan(false) }

    private fun scan(repair: Boolean, edit: Boolean = false, prepared: StudioDraft? = null) {
        val from = source ?: return
        reading?.cancel()
        scanning = 0 to 0
        files = emptyList()
        reading = scope.launch {
            try {
                val missed = mutableListOf<DesktopLocalMusic.Skipped>()
                val found = withContext(Dispatchers.IO) { if (from.files) from.places.filter(Files::isRegularFile) else MetadataScanner.find(from.places, missed) }
                scanning = 0 to found.size
                files = refresh(found, missed) { scanning = it to found.size }
                skipped = missed
                if (files.size == 1) focused = files.single().path
                else if (edit) ticked = files.mapTo(LinkedHashSet()) { it.path }
                if (prepared != null) { draft = prepared; reviewing = !prepared.isEmpty }
                if (repair && files.isNotEmpty()) startRepair(files)
            } finally {
                scanning = null
            }
        }
    }

    /** Every song of Brio's that has a file, read now. */
    suspend fun readAll(): List<TrackFile> = read(withContext(Dispatchers.IO) { paths(downloads() + local()) })
    suspend fun read(files: List<Path>): List<TrackFile> = refresh(withContext(Dispatchers.IO) { files.filter(Files::isRegularFile) }, mutableListOf())

    /** Reads [paths], or takes what was read before when the file has not changed since. */
    private suspend fun refresh(paths: List<Path>, missed: MutableList<DesktopLocalMusic.Skipped>, progress: (Int) -> Unit = {}): List<TrackFile> = withContext(Dispatchers.IO) {
        if (loaded.compareAndSet(false, true)) cache.load(read)
        val kept = paths.mapNotNull { path ->
            read[path]?.takeIf { old -> !old.unread && runCatching { Files.size(path) == old.size && Files.getLastModifiedTime(path).toMillis() == old.modified }.getOrDefault(false) }
        }.associateBy { it.path }
        val fresh = MetadataScanner.read(paths.filter { it !in kept }, missed) { progress(kept.size + it) }.associateBy { it.path }
        fresh.forEach { (path, file) -> read[path] = file }
        if (fresh.isNotEmpty()) cache.save(read.values)
        paths.mapNotNull { fresh[it] ?: kept[it] }
    }

    // ── Choosing ──

    fun focus(path: Path) { if (!saving && !reviewing) { if (focused != path || ticked.isNotEmpty()) forget(); ticked = emptySet(); focused = path } }
    fun tick(path: Path) { if (!saving) { forget(); ticked = if (path in ticked) ticked.minusElement(path) else ticked.plusElement(path) } }
    fun tickAll(paths: List<Path>) { if (!saving) { forget(); ticked = if (ticked.containsAll(paths)) emptySet() else paths.toSet() } }
    fun closeEditor() { forget(); ticked = emptySet(); focused = null }
    private fun forget() { draft = StudioDraft(); reviewing = false; savedNote = null }

    // ── Editing ──

    fun set(field: TagField, value: String, was: String? = null) {
        savedNote = null
        val now = was ?: editing.map { it.fields[field].orEmpty() }.distinct().singleOrNull()
        draft = draft.copy(fields = if (now != null && value == now) draft.fields - field else draft.fields + (field to value), each = without(field))
    }

    /** Numbers the ticked songs by their files' names, each disc on its own. */
    fun number() { savedNote = null; draft = draft.copy(fields = draft.fields - listOf(TagField.TRACK_TOTAL, TagField.DISC, TagField.DISC_TOTAL), each = numbered(editing)) }
    /** Leaves [field] out of what is about to be written. */
    fun leaveOut(field: TagField) { draft = draft.copy(fields = draft.fields - field); if (draft.isEmpty) reviewing = false }
    fun leaveNumbers() { draft = draft.copy(each = emptyMap()); if (draft.isEmpty) reviewing = false }
    /** Leaves one thing about one file as it is. */
    fun leaveOut(file: Path, field: TagField) { draft = draft.copy(each = draft.each.mapValues { (path, said) -> if (path == file) said - field else said }.filterValues { it.isNotEmpty() }); if (draft.isEmpty) reviewing = false }
    private fun without(field: TagField) = draft.each.mapValues { it.value - field }.filterValues { it.isNotEmpty() }

    /** The words inside one song, which a list of thousands does not carry about. */
    suspend fun lyricsOf(file: TrackFile): String = withContext(Dispatchers.IO) { tagsOf(file.path)?.fields?.get(TagField.LYRICS).orEmpty() }

    fun setCover(change: CoverChange) { savedNote = null; draft = draft.copy(cover = change) }
    fun revert() = forget()

    /** Takes the picture at [path] as the new cover, prepared the way the chosen profile says. */
    fun useImage(path: Path) {
        val profile = settings.profile
        scope.launch {
            val made = withContext(Dispatchers.IO) { runCatching { if (Files.size(path) > MAX_TAG) null else profile.prepare(Files.readAllBytes(path)) }.getOrNull() }
            if (made == null) savedNote = DesktopStrings["md_not_a_picture", "Brio cannot read that picture"] else setCover(CoverChange.Put(made))
        }
    }

    /** The artwork Brio kept for this song outside its file, or null. */
    suspend fun savedCover(file: TrackFile): ByteArray? = withContext(Dispatchers.IO) {
        val record = KnownSongs(downloads()).forFile(file.path, file.size, file.seconds)
        (DesktopLocalArtwork.saved(file.path) ?: record?.localPath?.let { DesktopLocalArtwork.saved(Path.of(it)) } ?: record?.thumbnailUrl?.let(DesktopArtworkCache::saved))
            ?.takeIf(::readable)?.let(settings.profile::prepare)
    }

    fun save() {
        val wanted = draft
        val songs = editing
        if (busy || wanted.isEmpty || songs.isEmpty()) return
        saving = true
        reviewing = false
        savedNote = null
        scope.launch {
            val at = System.currentTimeMillis()
            val done = mutableListOf<RepairResult>()
            val writer = SafeTagWriter(keep = backups.keeper(at))
            var same = 0
            var refused: Pair<TrackFile, String>? = null
            var refusals = 0
            val refusedAll = mutableListOf<RepairResult>()
            try {
                withContext(Dispatchers.IO) {
                    for (song in songs) { val change = wanted.change(song.path); when (val result = song.limit?.let { WriteResult.Failed(it) } ?: writer.write(song.path, change)) {
                        WriteResult.Done -> done += RepairResult(song.path, Outcome.REPAIRED, "", change.fields.mapValues { it.value.orEmpty() }, change.cover != CoverChange.Keep)
                        WriteResult.Same -> same++
                        is WriteResult.Failed -> { refusals++; refused = refused ?: (song to result.reason); refusedAll += RepairResult(song.path, Outcome.FAILED, result.reason) }
                    } }
                }
                took(done, edited = true)
                val fields = wanted.fields.keys + wanted.each.values.flatMap { it.keys }
                val written = fields.distinct().joinToString(", ") { it.label.lowercase() }.ifEmpty { "artwork" } + if (wanted.cover != CoverChange.Keep && fields.isNotEmpty()) ", artwork" else ""
                note(RepairRun.of(at, true, source?.label.orEmpty(), done.map { RepairResult(it.path, it.outcome, "Changed $written") } + refusedAll))
                draft = if (refusals == 0) StudioDraft() else draft
                savedNote = when {
                    refusals == 0 -> DesktopStrings["md_saved", "Saved in %s. The sound is unchanged"].format(count(done.size + same))
                    songs.size == 1 -> refused!!.second
                    else -> DesktopStrings["md_saved_some", "Saved in %1\$s, refused by %2\$s. %3\$s: %4\$s"].format(count(done.size), count(refusals), refused!!.first.name, refused!!.second)
                }
            } finally {
                saving = false
            }
        }
    }

    // ── Repairing ──

    fun startRepair(chosen: List<TrackFile>) {
        if (busy || chosen.isEmpty()) return
        target = chosen
        options = RepairOptions(settings.profile, settings.network, settings.preserve, folderArt = settings.folderArt)
        results = emptyList()
        page = StudioPage.REPAIR
        plan(online = false)
    }

    /** A changed choice is worked out again from what is on this computer; nothing is fetched for it. */
    var filePattern: String by settings::filePattern
    fun customCover(px: Int, kb: Int) = settings.customCover(px, kb)

    fun choose(next: RepairOptions) {
        options = next
        plan(online = false)
    }

    /** Asks the catalogue about what this computer could not tell. */
    fun lookUp() = plan(online = true)

    private fun plan(online: Boolean) {
        work?.cancel()
        val before = options
        val all = files
        val again = if (online) proposals.filter { it.needsLookup }.map { it.file } else target
        planning = 0 to again.size
        trouble = null
        work = scope.launch {
            try {
                val catalogue = fetch(if (online) before.network else RepairNetwork.CACHE_ONLY)
                val songs = downloads()
                val known = withContext(Dispatchers.IO) { KnownSongs(songs, library()) }
                val made = RepairPlanner(known, catalogue, before).plan(again, all) { planning = it to again.size }
                if (online) {
                    val by = made.associateBy { it.file.path }
                    proposals = proposals.map { by[it.file.path] ?: it }
                    usedBytes += catalogue.bytes.get()
                    trouble = catalogue.trouble
                } else {
                    proposals = made
                    usedBytes = 0
                }
                lookedUp = online
            } finally {
                if (work === coroutineContextJob()) planning = null
            }
        }
    }

    private suspend fun coroutineContextJob() = kotlin.coroutines.coroutineContext[Job]

    fun stopPlanning() { work?.cancel(); planning = null }

    /** Keeps one thing in one file as it is, or takes that back. */
    fun leave(proposal: Proposal, what: TagField?) { proposals = proposals.map { if (it === proposal) it.leave(what) else it } }
    fun pick(proposal: Proposal, candidate: Candidate?) { proposals = proposals.map { if (it === proposal) it.choose(candidate) else it } }

    /** What would be written if it were started now. */
    val ready: List<Proposal> get() = proposals.filter { it.hasWork || it.file.container == AudioContainer.WEBM && options.convertWebm }

    /** How much looking up the rest may take, as an amount that is only ever a guess. */
    fun estimate(): Long {
        val rest = proposals.filter { it.needsLookup }
        val covers = rest.filter { it.file.wantsArtwork && it.cover == null }.map { it.file.fields[TagField.ALBUM]?.let { album -> album + it.file.path.parent } ?: it.file.path.toString() }.distinct().size
        return rest.size * LOOKUP_BYTES + covers * if (options.network == RepairNetwork.FULL) LARGE_COVER_BYTES else SMALL_COVER_BYTES
    }

    fun repair() = run(ready)

    fun tryFailedAgain() {
        val failed = results.filter { it.outcome == Outcome.FAILED }.map { it.path }.toSet()
        run(proposals.filter { it.file.path in failed })
    }

    private fun run(jobs: List<Proposal>) {
        if (busy || jobs.isEmpty()) return
        val chosen = options
        results = emptyList()
        workTotal = jobs.size
        current = ""
        stopped = false
        page = StudioPage.WORKING
        val at = System.currentTimeMillis()
        work = scope.launch {
            val catalogue = fetch(chosen.network)
            val done = java.util.concurrent.ConcurrentLinkedQueue<RepairResult>()
            try {
                RepairRunner(chosen, catalogue, SafeTagWriter(keep = backups.keeper(at))).run(jobs, { current = it.fileName.toString() }) { result ->
                    done += result
                    results = done.toList()
                }
            } catch (stop: CancellationException) {
                stopped = true
                throw stop
            } catch (failure: Exception) {
                DesktopTrackLog.log("metadata: repair ended early: ${failure.message}")
            } finally {
                // What was finished before a stop is just as finished.
                withContext(NonCancellable) {
                    results = done.toList()
                    usedBytes += catalogue.bytes.get()
                    took(done.filter { it.outcome == Outcome.REPAIRED }, edited = false)
                    note(RepairRun.of(at, false, source?.label.orEmpty(), done.toList(), stopped, catalogue.bytes.get()))
                    page = StudioPage.RESULTS
                }
            }
        }
    }

    fun stopWork() { stopped = true; scope.launch { work?.cancelAndJoin() } }

    /** Back to the files, with what is in them now. */
    fun backToFiles() {
        if (page == StudioPage.WORKING) return
        stopPlanning()
        page = StudioPage.FILES
        ticked = emptySet()
        forget()
    }

    /** Reads the changed files again, here and in the rest of Brio. */
    private suspend fun took(done: List<RepairResult>, edited: Boolean) {
        if (done.isEmpty()) return
        val paths = done.flatMap { listOfNotNull(it.path, it.made) }
        val by = refresh(paths, mutableListOf()).associateBy { it.path }
        files = files.map { by[it.path] ?: it } + by.values.filter { new -> files.none { it.path == new.path } }
        all = all?.map { by[it.path] ?: it }
        organiseFiles = organiseFiles?.map { by[it.path] ?: it }
        duplicates = null
        changed(done, edited)
    }

    /** What was dropped on the window while the studio is up: a picture is a cover, anything else is somewhere to look. */
    fun dropped(paths: List<Path>) {
        if (busy) return
        val picture = paths.singleOrNull()?.takeIf { it.fileName?.toString().orEmpty().substringAfterLast('.').lowercase() in PICTURES }
        when {
            picture != null -> if (page == StudioPage.FILES && editing.isNotEmpty()) useImage(picture)
            paths.isNotEmpty() -> showFolders(paths)
        }
    }

    companion object {
        val PICTURES = setOf("jpg", "jpeg", "png", "webp", "bmp")
        // Measured on a handful of answers; both are shown as estimates.
        private const val LOOKUP_BYTES = 8L * 1024
        private const val SMALL_COVER_BYTES = 160L * 1024
        private const val LARGE_COVER_BYTES = 520L * 1024

        fun count(files: Int) = if (files == 1) DesktopStrings["md_one_file", "1 file"] else DesktopStrings["md_n_files", "%,d files"].format(files)

        /** The fields that can be the same all over an album. A title, a track's number or its ISRC never can. */
        val SHARED = TagField.entries - setOf(TagField.TITLE, TagField.TRACK, TagField.ISRC, TagField.LYRICS)
    }
}

/** [downloads] as they should read after [done]: only the records of files that changed are touched. */
internal fun recordsAfter(downloads: List<Song>, done: List<RepairResult>, edited: Boolean): List<Song> {
    val by = done.associateBy { it.path.toString().lowercase() }
    return downloads.map { song ->
        val result = song.localPath?.lowercase()?.let(by::get) ?: return@map song
        val file = result.holds
        val about = runCatching { Files.readAttributes(file, java.nio.file.attribute.BasicFileAttributes::class.java) }.getOrNull() ?: return@map song
        fun said(field: TagField) = result.fields[field]?.takeIf(String::isNotBlank)
        song.copy(
            title = if (edited) said(TagField.TITLE) ?: song.title else song.title,
            artist = if (edited) said(TagField.ARTIST) ?: song.artist else song.artist,
            albumName = if (edited) said(TagField.ALBUM) ?: song.albumName else song.albumName ?: said(TagField.ALBUM),
            thumbnailUrl = if (edited && result.coverChanged) DesktopLocalArtwork.urlFor(file, about.size(), about.lastModifiedTime().toMillis()) ?: song.thumbnailUrl else song.thumbnailUrl,
            localPath = file.toString(),
            localUri = file.toUri().toString(),
            localFileSizeBytes = about.size(),
            localDateModifiedSeconds = about.lastModifiedTime().toMillis() / 1000,
        )
    }
}
