package com.music.bitchord.desktop.downloads

import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.durationMillis
import com.music.bitchord.data.model.isUnresolvedSpotify
import com.music.bitchord.desktop.DesktopCueSheet
import com.music.bitchord.desktop.DesktopDownloadManager
import com.music.bitchord.desktop.DesktopDownloadManager.savedAt
import com.music.bitchord.desktop.DesktopPersistence
import com.music.bitchord.desktop.DesktopStream
import com.music.bitchord.desktop.DesktopTrackLog
import com.music.bitchord.desktop.SongLine
import com.music.bitchord.desktop.metadata.Organiser
import com.music.bitchord.desktop.metadata.hex
import com.music.bitchord.desktop.workspace.JsonLines
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import kotlin.io.path.extension
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/** What is being done for a song right now. */
enum class DownloadStep(val key: String, val label: String) {
    CHECKING("d_step_checking", "Checking your files"),
    DOWNLOADING("d_step_downloading", "Downloading"),
    COPYING("d_step_copying", "Copying the one you have"),
    TAGGING("d_step_tagging", "Adding details and cover"),
    VERIFYING("d_step_verifying", "Checking the result"),
}

/** Where one song of a playlist or album goes. */
data class Place(val collection: String, val folder: String, /** Its file's name, before the ending. */ val base: String, val album: Boolean = false, val track: Int? = null)

internal enum class Got { FETCHED, REUSED, THERE }

internal class Served(val path: Path, val got: Got, /** What to put on record, when it is not there already. */ val record: Song?)

/** What downloading a playlist or album would come to. Nothing has been done yet. */
internal class DownloadPlan(
    val collection: SavedCollection,
    val songs: List<Pair<Song, Place>>,
    val there: Int,
    val reused: Int,
    val reusedBytes: Long,
    val fetched: Int,
    /** A guess from the songs' lengths, on the high side. */
    val fetchedBytes: Long,
    /** Spotify songs with no match yet, or parts of one long file. */
    val left: Int,
    val free: Long?,
) {
    val bytes get() = reusedBytes + fetchedBytes
    val tight get() = free != null && bytes > free
    /** Big enough to be asked about first. */
    val large get() = tight || bytes > LARGE || fetched + reused > MANY

    private companion object {
        const val LARGE = 500L shl 20
        const val MANY = 100
    }
}

/** Playlists and albums as folders: what is there already is used, and only the rest is fetched. */
internal class DownloadDesk(
    val library: DownloadLibrary,
    private val store: DesktopPersistence = DesktopPersistence(),
    /** How a song is fetched and what a source would send; a test has its own. */
    private val fetch: suspend (Song, String, Path, String, DesktopStream?, (DownloadStep) -> Unit, (Long, Long?) -> Unit) -> Result<Song> = DesktopDownloadManager::download,
    private val ask: suspend (Song, String) -> DesktopStream = DesktopDownloadManager::source,
    private val recycle: (Path) -> Boolean = SafeCopy::recycle,
) {
    val settings = DownloadSettings(store)
    /** One at a time: a drive asked to copy four files at once is slower at all of them. */
    private val copying = Semaphore(1)

    private fun seed() = library.seed(store.downloads())

    /** Which sources there are to ask, without saying who they are. */
    private fun sources(): String = store.sourceConfigs().filter { it.enabled }.joinToString("\n") { it.id }
        .let { java.security.MessageDigest.getInstance("SHA-256").digest(it.toByteArray()).hex().take(12) }

    private fun rank(quality: String?) = when (quality) { "LOSSLESS" -> 2; "HIGH" -> 1; "STANDARD" -> 0; else -> -1 }

    /** Whether [file] is as good as what was asked for, without asking anyone: it is lossless, or the same sources were already asked for as much. */
    private fun surelyEnough(file: SavedFile, quality: String, sources: String) =
        rank(file.asked) >= rank(quality) && file.sources == sources || Sound.of(Path.of(file.path)).lossless

    /** Sees to it that [song] is at [place], or among the single downloads when that is null. */
    suspend fun serve(song: Song, place: Place?, step: (DownloadStep) -> Unit, progress: (Long, Long?) -> Unit): Result<Served> = try {
        Result.success(withContext(Dispatchers.IO) { put(song, place, step, progress) })
    } catch (stop: CancellationException) {
        throw stop
    } catch (failure: Exception) {
        Result.failure(failure)
    }

    private suspend fun put(song: Song, place: Place?, step: (DownloadStep) -> Unit, progress: (Long, Long?) -> Unit): Served {
        step(DownloadStep.CHECKING)
        seed()
        val quality = settings.quality
        val sources = sources()
        val mode = settings.mode
        val folder = place?.let { Path.of(it.folder) } ?: DesktopDownloadManager.singles(store)
        val base = place?.base ?: DesktopDownloadManager.fileName(song)
        val recorded = store.downloads().any { it.videoId == song.videoId && DesktopDownloadManager.isSaved(it) }
        fun served(path: Path, got: Got) = Served(path, got, song.savedAt(path).takeIf { !recorded && song.localPath == null })

        // The listener's own file is the recording itself: there is nothing to choose or fetch.
        song.localPath?.let { own ->
            val file = Path.of(own)
            if (!Files.isRegularFile(file)) throw java.io.IOException(if (file.root?.let(Files::exists) == false) "The drive with this song is not connected" else "The song's own file is no longer there")
            library.inFolder(folder).firstOrNull { it.id == song.videoId && library.proved(it) != null }?.let { return served(Path.of(it.path), Got.THERE) }
            if (place == null || mode == StorageMode.SINGLE || file.parent == folder) return served(file, Got.THERE)
            // Never a second name for it: what is done to the playlist's file must not reach the listener's own.
            return served(copy(song, SavedFile.of(song, file), folder, base, link = false, step, progress), Got.REUSED)
        }

        var offered: DesktopStream? = null
        suspend fun enough(file: SavedFile): SavedFile? {
            val whole = library.proved(file) ?: return null
            if (surelyEnough(whole, quality, sources)) return whole
            val offer = offered ?: ask(song, quality).also { offered = it }
            if (Sound.of(Path.of(whole.path)).lessThan(offer.format)) return null
            return whole.copy(asked = quality, sources = sources).also(library::put)
        }
        val (here, elsewhere) = library.filesFor(song).partition { Path.of(it.path).parent == folder }
        here.firstOrNull { enough(it) != null }?.let { return served(Path.of(it.path), Got.THERE) }
        if (settings.reuse || mode == StorageMode.SINGLE) elsewhere.firstOrNull { enough(it) != null }?.let { have ->
            if (mode == StorageMode.SINGLE) return served(Path.of(have.path), Got.REUSED)
            val best = library.at(Path.of(have.path)) ?: have
            return served(copy(song, best, folder, base, link = mode == StorageMode.SAVER, step, progress), Got.REUSED)
        }

        val into = if (mode == StorageMode.SINGLE && place != null && !place.album) DesktopDownloadManager.singles(store) else folder
        val name = if (into == folder) base else DesktopDownloadManager.fileName(song)
        val tagged = if (place?.album == true && song.trackNumber == null) song.copy(trackNumber = place.track) else song
        val saved = fetch(tagged, quality, into, name, offered, step, progress).getOrThrow()
        val path = Path.of(saved.localPath!!)
        library.put(
            SavedFile.of(song, path).copy(asked = quality, sources = sources).let { file ->
                // Proved here when it can be, so that using it again needs no second reading.
                if (runCatching { isWhole(path, file.seconds()) }.getOrDefault(false)) file.copy(size = Files.size(path), modified = Files.getLastModifiedTime(path).toMillis()) else file
            },
        )
        return Served(path, Got.FETCHED, saved)
    }

    private suspend fun copy(song: Song, have: SavedFile, folder: Path, base: String, link: Boolean, step: (DownloadStep) -> Unit, progress: (Long, Long?) -> Unit): Path = copying.withPermit {
        step(DownloadStep.COPYING)
        val from = Path.of(have.path)
        val name = DownloadLayout.fitted(folder, base, from.extension) + "." + from.extension
        val placed = SafeCopy.put(from, folder, name, link) { done, all -> progress(done, all) }
        step(DownloadStep.VERIFYING)
        library.put(
            have.copy(
                path = placed.path.toString(), id = song.videoId, title = song.title, artist = song.artist, album = song.albumName ?: have.album, length = song.durationText ?: have.length,
                spareOf = have.spareOf ?: have.path, size = Files.size(placed.path), modified = Files.getLastModifiedTime(placed.path).toMillis(),
            ),
        )
        placed.path
    }

    // ── Playlists and albums ────────────────────────────────────────────────

    /** Works out what downloading a list would take. [artist] is who an album is by. */
    suspend fun plan(id: String, title: String, artist: String, album: Boolean, songs: List<Song>): DownloadPlan = withContext(Dispatchers.IO) {
        seed()
        val quality = settings.quality
        val sources = sources()
        val mode = settings.mode
        val folder = folderFor(id, title, artist, album)
        val usable = songs.filterNot { it.isUnresolvedSpotify || DesktopCueSheet.segmentOf(it.videoId) != null }
        val links = mode == StorageMode.SAVER && SafeCopy.canLink(folder)
        val discs = usable.maxOfOrNull(::discOf) ?: 1
        val tasks = usable.withIndex().distinctBy { it.value.videoId }.map { (at, song) ->
            val track = song.trackNumber?.rem(1000)?.takeIf { it > 0 } ?: (at + 1)
            song to Place(
                id, folder.toString(),
                if (album) DownloadLayout.inAlbum(song, track, discOf(song), discs) else DownloadLayout.inPlaylist(song, at + 1, usable.size, settings.numbers),
                album, track,
            )
        }
        var there = 0; var reused = 0; var reusedBytes = 0L; var fetched = 0; var fetchedBytes = 0L
        for ((song, _) in tasks) {
            val own = song.localPath?.let(Path::of)
            val have = if (own != null) emptyList() else library.filesFor(song).filter { surelyEnough(it, quality, sources) }
            val here = if (own != null) library.inFolder(folder).any { it.id == song.videoId && Files.exists(Path.of(it.path)) } else have.any { Path.of(it.path).parent == folder }
            val source = own?.takeIf(Files::isRegularFile) ?: have.firstOrNull()?.takeIf { settings.reuse || mode == StorageMode.SINGLE }?.let { Path.of(it.path) }
            when {
                here -> there++
                source != null -> {
                    reused++
                    val free = mode == StorageMode.SINGLE || links && own == null && source.root == folder.root
                    if (!free) reusedBytes += Files.size(source)
                }
                else -> { fetched++; fetchedBytes += (song.durationText.durationMillis().takeIf { it > 0 } ?: USUAL_MS) / 8 * GUESS_KBPS.getValue(quality.takeIf(GUESS_KBPS::containsKey) ?: "LOSSLESS") }
            }
        }
        DownloadPlan(
            SavedCollection(id, title, folder.toString(), album, usable.map { SongLine.encode(it.copy(setVideoId = null)) }, System.currentTimeMillis()),
            tasks, there, reused, reusedBytes, fetched, fetchedBytes, songs.size - usable.size, SafeCopy.free(folder),
        )
    }

    private fun discOf(song: Song): Int = song.localDiscNumber ?: ((song.trackNumber ?: 0) / 1000).coerceAtLeast(1)

    /** The list's folder from last time, whatever it is called now; else a new one that nothing else uses. */
    private fun folderFor(id: String, title: String, artist: String, album: Boolean): Path {
        val root = DesktopDownloadManager.folder(store)
        library.collection(id)?.let { Path.of(it.folder) }?.takeIf { it.startsWith(root) }?.let { return it }
        val taken = library.collections.value.filter { it.id != id }.mapTo(HashSet()) { it.folder.lowercase() }
        val wanted = if (album) DownloadLayout.albumFolder(root, artist, title) else DownloadLayout.playlistFolder(root, title)
        return generateSequence(1) { it + 1 }.map { if (it == 1) wanted else wanted.resolveSibling("${wanted.fileName} ($it)") }
            .first { it.toString().lowercase() !in taken && (!Files.exists(it) || isEmpty(it)) }
    }

    private fun isEmpty(folder: Path) = runCatching { Files.newDirectoryStream(folder).use { !it.iterator().hasNext() } }.getOrDefault(false)

    /** Notes the list and makes its folder ready. Its songs are fetched by the queue. */
    suspend fun begin(plan: DownloadPlan) = withContext(Dispatchers.IO) {
        val folder = Path.of(plan.collection.folder)
        SafeCopy.makeFolder(folder)
        SafeCopy.tidy(folder)
        library.save(plan.collection)
    }

    /** The files a saved list has now, one for each of its rows; null for a song that is not there. */
    fun filesOf(collection: SavedCollection): List<Path?> {
        val folder = Path.of(collection.folder)
        val by = HashMap<String, Path?>()
        val single = settings.mode == StorageMode.SINGLE
        return collection.tracks.map { song ->
            by.getOrPut(song.videoId) {
                val all = if (song.localPath != null) library.inFolder(folder).filter { it.id == song.videoId }.map { Path.of(it.path) }.filter(Files::isRegularFile)
                else library.filesFor(song).map { Path.of(it.path) }
                all.firstOrNull { it.parent == folder } ?: (all.firstOrNull() ?: song.localPath?.let(Path::of)?.takeIf(Files::isRegularFile)).takeIf { single }
            }
        }
    }

    /** Writes the list as an .m3u8 beside its songs. */
    suspend fun writeList(id: String): Path? = withContext(Dispatchers.IO) {
        val collection = library.collection(id) ?: return@withContext null
        if (!settings.lists && settings.mode != StorageMode.SINGLE) return@withContext null
        runCatching {
            val rows = collection.tracks.zip(filesOf(collection)).mapNotNull { (song, file) -> file?.let { song to it } }
            if (rows.isEmpty()) null else PlaylistFile.write(Path.of(collection.folder), collection.title, rows)
        }.onFailure { DesktopTrackLog.log("downloads: the list for '${collection.title}' was not written: ${it.message}") }.getOrNull()
    }

    /** Files in the list's folder that it no longer names. Nothing happens to them unless the listener says so. */
    fun leftOver(collection: SavedCollection): List<Path> {
        val ids = collection.tracks.mapTo(HashSet()) { it.videoId }
        return library.inFolder(Path.of(collection.folder)).filter { it.id !in ids }.map { Path.of(it.path) }.filter(Files::isRegularFile).sorted()
    }

    /** Puts [files] in the Recycle Bin and gives back those that went. */
    suspend fun remove(files: List<Path>): List<Path> = withContext(Dispatchers.IO) { files.filter { recycle(it) && !Files.exists(it) }.onEach(library::drop) }

    /** Records whose file is gone point to another copy of the song, or go. */
    fun recordsWithout(gone: List<Path>, records: List<Song>): List<Song> {
        val paths = gone.mapTo(HashSet()) { it.toString().lowercase() }
        return records.mapNotNull { song ->
            if (song.localPath?.lowercase() !in paths) song
            else library.filesFor(song.copy(localPath = null)).firstOrNull()?.let { song.savedAt(Path.of(it.path)).copy(localDateAddedSeconds = song.localDateAddedSeconds) }
        }
    }

    private companion object {
        /** Kilobits a second, a little above what each quality usually comes to. */
        val GUESS_KBPS = mapOf("LOSSLESS" to 1000L, "HIGH" to 320L, "STANDARD" to 160L)
        const val USUAL_MS = 240_000L
    }
}

/** A playlist other players read: UTF-8, one line for each row, in order. */
internal object PlaylistFile {
    private const val MARK = "#BRIO"

    fun write(folder: Path, title: String, rows: List<Pair<Song, Path>>): Path {
        SafeCopy.makeFolder(folder)
        val text = buildString {
            append("#EXTM3U\n$MARK\n#PLAYLIST:${line(title)}\n")
            for ((song, file) in rows) {
                val seconds = (song.durationText.durationMillis() / 1000).takeIf { it > 0 } ?: -1
                append("#EXTINF:$seconds,${line(song.artist)} - ${line(song.title)}\n${reference(folder, file)}\n")
            }
        }
        // Somebody else's list by that name is left as it is.
        val target = SafeCopy.names(folder, "${folder.fileName}.m3u8").first { !Files.exists(it) || isOurs(it) }
        if (Files.exists(target) && Files.readString(target) == text) return target
        val part = folder.resolve(".${target.fileName}${SafeCopy.PART}")
        try {
            Files.writeString(part, text, StandardCharsets.UTF_8)
            Files.move(part, target, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            Files.deleteIfExists(part)
        }
        return target
    }

    /** From the list to the file, so that both can be moved together; the whole path only when they are on different drives. */
    fun reference(folder: Path, file: Path): String {
        if (folder.root != file.root) return file.toString()
        val relative = folder.relativize(file).toString().replace('\\', '/')
        // A line that starts with # is a remark.
        return if (relative.startsWith("#")) "./$relative" else relative
    }

    private fun isOurs(file: Path) = runCatching { Files.newBufferedReader(file).use { reader -> reader.readLine(); reader.readLine() == MARK } }.getOrDefault(false)

    private fun line(text: String) = text.replace(Regex("""\p{Cntrl}+"""), " ").trim()
}

/** The one Brio uses. */
internal object Downloads {
    val library by lazy { DownloadLibrary(JsonLines.place("downloads.jsonl"), JsonLines.place("download-lists.jsonl")) }
    val desk by lazy { DownloadDesk(library) }
}
