package com.music.bitchord.desktop.downloads

import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.durationMillis
import com.music.bitchord.desktop.DesktopLocalTags
import com.music.bitchord.desktop.DesktopOriginalVersion
import com.music.bitchord.desktop.DesktopStreamFormat
import com.music.bitchord.desktop.DesktopTrackLog
import com.music.bitchord.desktop.SongLine
import com.music.bitchord.desktop.metadata.AudioIdentity
import com.music.bitchord.desktop.metadata.albumKey
import com.music.bitchord.desktop.resolve.Fit
import com.music.bitchord.desktop.resolve.Recording
import com.music.bitchord.desktop.resolve.judge
import com.music.bitchord.desktop.workspace.JsonLines
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.extension
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

/** A file Brio saved, and which recording it is. */
@Serializable
internal data class SavedFile(
    val path: String,
    val id: String,
    val title: String,
    val artist: String,
    val album: String? = null,
    val length: String? = null,
    val video: Boolean = false,
    val explicit: Boolean? = null,
    /** Fetched while the listener kept this song on YouTube's own upload. */
    val pinned: Boolean = false,
    /** The quality asked for when it was fetched, and which sources there were to ask; null when that was never noted. */
    val asked: String? = null,
    val sources: String? = null,
    /** Its size and day when it was last proved whole; anything else has to be proved again. */
    val size: Long = -1,
    val modified: Long = -1,
    /** The file this one was copied from. */
    val spareOf: String? = null,
    val gone: Boolean = false,
) {
    fun seconds(): Int? = length.durationMillis().takeIf { it > 0 }?.let { (it / 1000).toInt() }

    companion object {
        fun of(song: Song, path: Path) = SavedFile(
            path.toString(), song.videoId, song.title, song.artist, song.albumName, song.durationText, song.isVideo || song.isVideoOrigin, song.isExplicit,
            DesktopOriginalVersion.isPinned(song.videoId),
        )
    }
}

/** A playlist or album downloaded as a folder. It is known by [id]; its name may change. */
@Serializable
internal data class SavedCollection(
    val id: String,
    val title: String,
    val folder: String,
    val album: Boolean = false,
    /** Every row in order, repeats and all, each as [SongLine] writes it. */
    val songs: List<String> = emptyList(),
    val at: Long = 0,
    val gone: Boolean = false,
) {
    @Transient
    val tracks: List<Song> by lazy { songs.mapNotNull(SongLine::decode) }
}

/** How a file sounds, as far as telling a better one from a worse one goes. */
internal class Sound(val lossless: Boolean, val kbps: Int, val rate: Int, val bits: Int) {
    companion object {
        fun of(path: Path): Sound {
            val size = Files.size(path)
            val tags = DesktopLocalTags.forFile(path, size, Files.getLastModifiedTime(path).toMillis())
            return Sound(DesktopStreamFormat(tags.codec).isLossless, tags.seconds?.takeIf { it > 0 }?.let { (size * 8 / 1000 / it).toInt() } ?: 0, tags.sampleRate ?: 0, tags.bitDepth ?: 0)
        }
    }

    /** Whether [offered] is worth fetching over this. What is not said is taken to be better: a worse file must never stand in for a better one. */
    fun lessThan(offered: DesktopStreamFormat): Boolean = when {
        offered.isLossless != lossless -> offered.isLossless
        lossless -> (offered.bitDepth ?: 0) > maxOf(bits, 16) || (offered.sampleRateHz ?: 0) > maxOf(rate, 44_100)
        // The file's own rate has its cover counted in.
        else -> offered.kbps == null || kbps == 0 || offered.kbps > kbps * 1.1
    }
}

/**
 * What Brio has saved and where, on this computer only. The files themselves always have the last
 * word: an entry whose file is gone or changed is never relied on without looking.
 */
internal class DownloadLibrary(filesAt: Path?, collectionsAt: Path?) {
    private val diary = JsonLines(filesAt, SavedFile.serializer(), 500_000)
    private val shelf = JsonLines(collectionsAt, SavedCollection.serializer(), 5_000)
    private val byPath = LinkedHashMap<String, SavedFile>()
    private val byId = HashMap<String, MutableSet<String>>()
    private val byTitle = HashMap<String, MutableSet<String>>()
    private val copies = HashMap<String, MutableSet<String>>()
    private val _collections = MutableStateFlow<List<SavedCollection>>(emptyList())
    val collections: StateFlow<List<SavedCollection>> = _collections

    init {
        val lines = diary.read()
        val latest = lines.distinctBy { key(it.path) }.filterNot { it.gone }
        latest.asReversed().forEach(::index)
        if (lines.size > latest.size * 2 + 200) diary.keep { byPath[key(it.path)] == it }
        val shelves = shelf.read()
        _collections.value = shelves.distinctBy { it.id }.filterNot { it.gone }
        if (shelves.size > _collections.value.size * 3 + 20) shelf.keep { it in _collections.value }
    }

    private fun key(path: String) = path.lowercase()
    private fun titleKey(title: String) = albumKey(title)

    private fun index(file: SavedFile) {
        unindex(file.path)
        byPath[key(file.path)] = file
        byId.getOrPut(file.id, ::LinkedHashSet) += key(file.path)
        titleKey(file.title).takeIf(String::isNotEmpty)?.let { byTitle.getOrPut(it, ::LinkedHashSet) += key(file.path) }
        file.spareOf?.let { copies.getOrPut(key(it), ::LinkedHashSet) += key(file.path) }
    }

    private fun unindex(path: String) {
        val old = byPath.remove(key(path)) ?: return
        byId[old.id]?.remove(key(path))
        byTitle[titleKey(old.title)]?.remove(key(path))
        old.spareOf?.let { copies[key(it)]?.remove(key(path)) }
    }

    @Synchronized
    fun put(file: SavedFile) {
        if (byPath[key(file.path)] == file) return
        index(file)
        diary.add(file)
    }

    @Synchronized
    fun drop(path: Path) {
        val old = byPath[key(path.toString())] ?: return
        unindex(old.path)
        diary.add(old.copy(gone = true))
    }

    @Synchronized
    fun at(path: Path): SavedFile? = byPath[key(path.toString())]

    /** Takes in downloads made before this was kept. They are written down once they have been proved whole. */
    @Synchronized
    fun seed(records: List<Song>) = records.forEach { song ->
        val path = song.localPath ?: return@forEach
        if (key(path) !in byPath) runCatching { index(SavedFile.of(song, Path.of(path)).copy(pinned = false)) }
    }

    /** Files that are the very recording [song] is, and are there; the ones that sound best first. */
    fun filesFor(song: Song): List<SavedFile> {
        val near = synchronized(this) {
            (byId[song.videoId].orEmpty() + byTitle[titleKey(song.title)].orEmpty()).mapNotNull(byPath::get)
        }
        return near.filter { sameRecording(song, it) && isThere(it.path) }
            .map { it to runCatching { Sound.of(Path.of(it.path)) }.getOrNull() }.filter { it.second != null }
            .sortedWith(compareByDescending<Pair<SavedFile, Sound?>> { it.second!!.lossless }.thenByDescending { if (it.second!!.lossless) it.second!!.bits * it.second!!.rate else it.second!!.kbps }.thenBy { it.first.spareOf != null })
            .map { it.first }
    }

    @Synchronized
    fun inFolder(folder: Path): List<SavedFile> = byPath.values.filter { runCatching { Path.of(it.path).parent == folder }.getOrDefault(false) }

    /** Follows files that were given another place. */
    @Synchronized
    fun moved(places: Map<Path, Path>) {
        val now = places.entries.associate { key(it.key.toString()) to it.value.toString() }
        byPath.values.filter { key(it.path) in now }.forEach { old ->
            unindex(old.path)
            diary.add(old.copy(gone = true))
            old.copy(path = now.getValue(key(old.path))).let { index(it); diary.add(it) }
        }
        byPath.values.filter { it.spareOf?.let(::key) in now }.forEach { put(it.copy(spareOf = now.getValue(key(it.spareOf!!)))) }
    }

    /** A copy made for a playlist's folder, while the song itself is on this computer too: Local Music lists it once. */
    fun isSpare(path: Path): Boolean {
        val (origin, rest) = synchronized(this) {
            val origin = byPath[key(path.toString())]?.spareOf ?: return false
            origin to copies[key(origin)].orEmpty().toList()
        }
        return isThere(origin) || rest.firstOrNull(::isThere) != key(path.toString())
    }

    fun collection(id: String): SavedCollection? = _collections.value.firstOrNull { it.id == id }

    @Synchronized
    fun save(collection: SavedCollection) {
        _collections.value = listOf(collection) + _collections.value.filterNot { it.id == collection.id }
        shelf.add(collection)
    }

    /** Forgets the list. Its folder and songs stay. */
    @Synchronized
    fun forget(id: String) {
        val old = collection(id) ?: return
        _collections.value = _collections.value - old
        shelf.add(old.copy(songs = emptyList(), gone = true))
    }

    /** Whether the whole of [file] is there and can be played, remembered for as long as the file stays as it is. */
    fun proved(file: SavedFile): SavedFile? {
        val path = Path.of(file.path)
        return runCatching {
            val size = Files.size(path)
            val modified = Files.getLastModifiedTime(path).toMillis()
            if (size > 0 && file.size == size && file.modified == modified) return file
            if (size <= 0 || !isWhole(path, file.seconds())) return null
            file.copy(size = size, modified = modified).also(::put)
        }.onFailure { if (it !is java.nio.file.NoSuchFileException) DesktopTrackLog.log("downloads: '${path.fileName}' is not used: ${it.message}") }.getOrNull()
    }

    private companion object {
        fun isThere(path: String) = runCatching { Files.isRegularFile(Path.of(path)) }.getOrDefault(false)
    }
}

/**
 * Whether [have] is the recording [song] is. The same id is; otherwise title, artist, version, length,
 * album and explicit mark must all be known and agree. Anything short of that is another recording.
 */
internal fun sameRecording(song: Song, have: SavedFile): Boolean {
    val pinned = DesktopOriginalVersion.isPinned(song.videoId)
    if (have.id == song.videoId) return have.pinned == pinned
    if (pinned || have.pinned || have.video || song.isVideo || song.isVideoOrigin || have.explicit != song.isExplicit) return false
    val albums = listOf(song.albumName, have.album).map { it?.let(::albumKey).orEmpty() }
    if (albums[0].isEmpty() || albums[0] != albums[1]) return false
    val wanted = Recording(song.title, song.artist, song.albumName, song.durationText.durationMillis().takeIf { it > 0 }?.let { (it / 1000).toInt() })
    return judge(wanted, Song(have.id, have.title, have.artist, null, durationText = have.length, albumName = have.album)).fit == Fit.SAME
}

/** Reads every packet of sound: a file cut short says one length and holds another. */
internal fun isWhole(path: Path, expected: Int?): Boolean {
    val held = AudioIdentity.of(path).seconds
    if (held <= 0.0) return expected == null
    val stated = DesktopLocalTags.forFile(path, Files.size(path), Files.getLastModifiedTime(path).toMillis()).seconds
    return (stated == null || held >= stated - maxOf(1.5, stated * 0.02)) && (expected == null || held >= expected - maxOf(10.0, expected * 0.1))
}
