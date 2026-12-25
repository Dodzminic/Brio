package com.music.bitchord.desktop.metadata

import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.desktop.DesktopArtworkCache
import com.music.bitchord.desktop.DesktopDownloadManager
import com.music.bitchord.desktop.DesktopLocalArtwork
import com.music.bitchord.desktop.DesktopLocalMusic
import com.music.bitchord.desktop.DesktopLocalTags
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.BasicFileAttributes
import java.util.Locale
import kotlin.io.path.nameWithoutExtension
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

internal enum class Issue(val label: String) {
    NO_ARTWORK("No artwork"),
    BROKEN_ARTWORK("Artwork cannot be read"),
    NO_TITLE("No title"),
    NO_ARTIST("No artist"),
    NO_ALBUM("No album"),
    NO_TRACK("No track number"),
    NO_DATE("No date"),
    /** Fine for most; a car unit may leave it out. */
    ARTWORK_FOR_NEW_PLAYERS("Artwork may not show on older players"),
    WRONG_NAME("The file's ending is not what it holds"),
    ;

    val artwork get() = this == NO_ARTWORK || this == BROKEN_ARTWORK
    /** What every player needs to show and sort a song. A date, and a number outside an album, are only nice to have. */
    val details get() = this in NO_TITLE..NO_ALBUM
}

/** What a file's header says of its sound. */
@Serializable
internal data class SoundFacts(val codec: String = "", val sampleRate: Int = 0, val bitDepth: Int = 0)

internal enum class LyricsKind { NONE, PLAIN, TIMED;
    companion object {
        private val TIME = Regex("""\[\d{1,3}:\d{2}([.:]\d{1,3})?]""")
        fun of(text: String?) = when { text.isNullOrBlank() -> NONE; TIME.containsMatchIn(text) -> TIMED; else -> PLAIN }
    }
}

/** What one music file holds, without its picture's bytes: a library can have many thousands. */
internal class TrackFile(
    val path: Path,
    val size: Long,
    val modified: Long,
    val container: AudioContainer,
    val fields: TagFields,
    val cover: CoverInfo?,
    val seconds: Int?,
    val issues: Set<Issue>,
    /** Why it cannot be repaired; null when it can. */
    val limit: String?,
    val sound: SoundFacts = SoundFacts(),
    val lyrics: LyricsKind = LyricsKind.NONE,
) {
    val name: String get() = path.fileName.toString()
    val title: String get() = fields[TagField.TITLE] ?: path.nameWithoutExtension
    /** It was in use or out of reach just then; another try may do better. */
    val unread get() = limit?.startsWith(UNREAD) == true
    val wantsArtwork get() = issues.any { it.artwork }
    val wantsDetails get() = issues.any { it.details }

    companion object {
        private const val UNREAD = "It could not be read"

        fun read(path: Path): TrackFile {
            val about = Files.readAttributes(path, BasicFileAttributes::class.java)
            val modified = about.lastModifiedTime().toMillis()
            var container = AudioContainer.UNKNOWN
            var limit: String? = null
            var tags = FileTags(emptyMap(), null, 0)
            val scanned = DesktopLocalTags.forFile(path, about.size(), modified)
            try {
                container = AudioContainer.of(path)
                limit = container.limit
                val format = TagFormat.of(container)
                tags = if (format != null) java.io.RandomAccessFile(path.toFile(), "r").use(format::read) else FileTags(
                    buildMap {
                        scanned.title?.let { put(TagField.TITLE, it) }; scanned.artist?.let { put(TagField.ARTIST, it) }; scanned.album?.let { put(TagField.ALBUM, it) }
                        scanned.albumArtist?.let { put(TagField.ALBUM_ARTIST, it) }
                        scanned.track?.let { put(TagField.TRACK, it.toString()) }; scanned.disc?.let { put(TagField.DISC, it.toString()) }
                    },
                    DesktopLocalArtwork.embedded(path), 0,
                )
            } catch (odd: UnsupportedLayout) {
                limit = "Left as it is: ${odd.message}"
            } catch (failure: Exception) {
                limit = "$UNREAD: ${failure.message ?: failure.javaClass.simpleName}"
            }
            val cover = tags.cover?.let(CoverInfo::of)
            val issues = buildSet {
                if (tags.cover == null) add(if (tags.pictures > 0) Issue.BROKEN_ARTWORK else Issue.NO_ARTWORK)
                else if (cover?.mime == null || cover.cut || !readable(tags.cover)) add(Issue.BROKEN_ARTWORK)
                else if (cover.troubleForOldPlayers() != null) add(Issue.ARTWORK_FOR_NEW_PLAYERS)
                if (TagField.TITLE !in tags.fields) add(Issue.NO_TITLE)
                if (TagField.ARTIST !in tags.fields) add(Issue.NO_ARTIST)
                if (TagField.ALBUM !in tags.fields) add(Issue.NO_ALBUM)
                if (TagField.TRACK !in tags.fields) add(Issue.NO_TRACK)
                if (TagField.DATE !in tags.fields && container.writable) add(Issue.NO_DATE)
                if (!container.fits(path)) add(Issue.WRONG_NAME)
            }
            return TrackFile(
                path, about.size(), modified, container, tags.fields - TagField.LYRICS, cover, scanned.seconds, issues, limit,
                SoundFacts(scanned.codec.orEmpty(), (scanned.sampleRate ?: 0) * if (scanned.codec.orEmpty().startsWith("dsd")) 8 else 1, scanned.bitDepth ?: 0), LyricsKind.of(tags.fields[TagField.LYRICS]),
            )
        }
    }
}

/** Where something that is about to be written comes from, best first. */
internal enum class Origin(val label: String) {
    FILE("The file's own artwork"),
    DOWNLOAD("Brio's download record"),
    LIBRARY("Brio's library"),
    SAVED("Saved artwork"),
    ALBUM("Another song of the album"),
    CATALOGUE("Apple Music catalogue"),
    NAME("The file's name"),
    PICKED("Chosen by you"),
}

/** A cover to come: its bytes are only fetched when its file's turn comes. */
internal class CoverPlan(val origin: Origin, /** Set when it still has to be fetched. */ val url: String?, val load: suspend () -> ByteArray?)

/** What Brio would write in one file. */
internal class Proposal(
    val file: TrackFile,
    /** What is certain. */
    val fields: Map<TagField, Pair<String, Origin>>,
    val cover: CoverPlan?,
    /** Releases it may be from; the listener has to say which. */
    val candidates: List<Candidate> = emptyList(),
    val chosen: Candidate? = null,
    /** Something is still missing that only a lookup could tell, and none was allowed or none worked. */
    val needsLookup: Boolean = false,
    /** What the listener would rather keep as it is; null in it stands for the artwork. */
    val left: Set<TagField?> = emptySet(),
) {
    val asks get() = candidates.isNotEmpty() && chosen == null
    val hasWork get() = fields.any { it.key !in left } || bringsCover && null !in left || chosen?.fields.orEmpty().any { it.key !in left }
    val bringsCover get() = cover != null || chosen?.coverUrl != null

    fun choose(candidate: Candidate?) = Proposal(file, fields, cover, candidates, candidate, needsLookup, left)
    fun leave(what: TagField?) = Proposal(file, fields, cover, candidates, chosen, needsLookup, if (what in left) left - what else left + what)

    /** The certain and the chosen together; what the file already says is never among them. */
    fun changes(preserve: Boolean, all: Boolean = false): Map<TagField, Pair<String, Origin>> {
        val picked = chosen?.fields.orEmpty().filter { (field, value) -> field !in fields && (field !in file.fields || !preserve && file.fields[field] != value) }
        return (fields + picked.mapValues { it.value to Origin.PICKED }).filterKeys { all || it !in left }
    }
}

/** Every song Brio has a record of, found again by where its file is or, for one copied elsewhere, by its name and length. */
internal class KnownSongs(downloads: List<Song>, library: List<Song> = emptyList()) {
    private val byPath = downloads.filter { it.localPath != null }.associateBy { it.localPath!!.lowercase() }
    // One file can be on record twice, once for each place it was downloaded from.
    private val byName = downloads.filter { it.localPath != null }.distinctBy { it.localPath!!.lowercase() }.groupBy { nameKey(Path.of(it.localPath!!)) }
    /** Songs Brio has played or listed, by the name a download of theirs would have been given. */
    private val bySavedName = library.filter { !it.videoId.startsWith("local:") && it.title.isNotBlank() && it.artist.isNotBlank() }
        .groupBy { DesktopDownloadManager.fileName(it).lowercase() }
    private val byId = library.filter { !it.videoId.startsWith("local:") }.groupBy { it.videoId }

    private fun nameKey(path: Path) = path.nameWithoutExtension.lowercase()

    fun forFile(file: Path, size: Long, seconds: Int?): Song? {
        byPath[file.toString().lowercase()]?.let { return it }
        val copied = byName[nameKey(file)].orEmpty().singleOrNull { record ->
            val own = Path.of(record.localPath!!)
            if (runCatching { Files.size(own) == size }.getOrDefault(false)) return@singleOrNull true
            val length = record.durationText?.let(::secondsOf)
                ?: runCatching { Files.readAttributes(own, BasicFileAttributes::class.java) }.getOrNull()?.let { DesktopLocalTags.forFile(own, it.size(), it.lastModifiedTime().toMillis()).seconds }
            seconds != null && length != null && kotlin.math.abs(length - seconds) <= 2
        }
        if (copied != null) return copied
        return bySavedName[nameKey(file)].orEmpty().filter { song ->
            val length = song.durationText?.let(::secondsOf)
            seconds != null && length != null && kotlin.math.abs(length - seconds) <= 2
        }.let { same -> same.firstOrNull { !it.albumName.isNullOrBlank() && it.thumbnailUrl != null } ?: same.firstOrNull() }
    }

    /** Other places the same song is kept: a playlist, the history. */
    fun others(song: Song): List<Song> = byId[song.videoId].orEmpty()
}

internal fun secondsOf(text: String): Int? = text.split(':').map { it.trim().toIntOrNull() ?: return null }.fold(0) { all, part -> all * 60 + part }

/** What a repair is asked to do. */
internal class RepairOptions(
    val profile: ArtworkProfile = ArtworkProfile.COMPATIBLE,
    val network: RepairNetwork = RepairNetwork.DATA_SAVER,
    val preserve: Boolean = true,
    /** Also redraw sound artwork that older players may leave out. */
    val redraw: Boolean = false,
    val folderArt: Boolean = false,
    /** Also make an .ogg beside each WebM, which can hold the cover. */
    val convertWebm: Boolean = false,
    val embedTags: Boolean = true,
    val embedCover: Boolean = true,
)

/** Works out, in the order the best evidence comes in, what each file is missing. Nothing is written here. */
internal class RepairPlanner(private val known: KnownSongs, private val catalogue: MusicCatalogue, private val options: RepairOptions) {

    suspend fun plan(files: List<TrackFile>, all: List<TrackFile> = files, progress: (Int) -> Unit = {}): List<Proposal> = withContext(Dispatchers.IO) {
        val mates = all.filter { it.cover != null && Issue.BROKEN_ARTWORK !in it.issues && it.fields[TagField.ALBUM] != null }.groupBy(::albumOf)
        val done = java.util.concurrent.atomic.AtomicInteger()
        coroutineScope {
            files.chunked(maxOf(1, files.size / LANES + 1)).map { lane ->
                async { lane.map { file -> ensureActive(); plan(file, mates).also { progress(done.incrementAndGet()) } } }
            }.awaitAll().flatten()
        }
    }

    private fun albumOf(file: TrackFile) = listOf(file.path.parent?.toString()?.lowercase(), albumKey(file.fields[TagField.ALBUM].orEmpty()), (file.fields[TagField.ALBUM_ARTIST] ?: file.fields[TagField.ARTIST]).orEmpty().lowercase())

    private suspend fun plan(file: TrackFile, mates: Map<List<String?>, List<TrackFile>>): Proposal {
        val webm = file.container == AudioContainer.WEBM && options.convertWebm
        if (file.limit != null && !webm) return Proposal(file, emptyMap(), null)
        val record = known.forFile(file.path, file.size, file.seconds)
        val others = record?.let(known::others).orEmpty()
        val found = linkedMapOf<TagField, Pair<String, Origin>>()
        fun offer(field: TagField, value: String?, origin: Origin) {
            val clean = TagChange.clean(value) ?: return
            if (field in found) return
            val now = file.fields[field]
            if (now == null || !options.preserve && now != clean && origin != Origin.NAME) found[field] = clean to origin
        }
        if (record != null) {
            offer(TagField.TITLE, record.title, Origin.DOWNLOAD)
            offer(TagField.ARTIST, record.artist.takeUnless { it == UNKNOWN }, Origin.DOWNLOAD)
            offer(TagField.ALBUM, record.albumName, Origin.DOWNLOAD)
            offer(TagField.TRACK, record.trackNumber?.rem(1000)?.takeIf { it > 0 }?.toString(), Origin.DOWNLOAD)
            offer(TagField.ALBUM, others.firstNotNullOfOrNull { it.albumName?.takeIf(String::isNotBlank) }, Origin.LIBRARY)
        }
        fun now(field: TagField) = file.fields[field] ?: found[field]?.first
        // Without tags or a record, all there is to go by is "Artist - Title" in the name.
        val named = file.path.nameWithoutExtension.split(" - ", limit = 2).map(String::trim).takeIf { it.size == 2 && it.none(String::isBlank) }
        val sure = now(TagField.TITLE) != null && now(TagField.ARTIST) != null
        val title = now(TagField.TITLE) ?: named?.get(1)?.replace(Regex("""^\d{1,2}[.\s]+"""), "")
        val artist = now(TagField.ARTIST) ?: named?.get(0)

        var cover: CoverPlan? = null
        val wantsCover = options.embedCover && (file.wantsArtwork || webm)
        if (wantsCover) {
            // A video's still picture is no album cover: it is used only when nothing better is found.
            val still = record?.thumbnailUrl?.contains("ytimg.com") == true
            if (!still) cover = record?.let { saved(it, others) }
            // Found for this very file before, and shown beside it ever since.
            if (cover == null && DesktopLocalArtwork.saved(file.path)?.let(::readable) == true) cover = CoverPlan(Origin.SAVED, null) { DesktopLocalArtwork.saved(file.path) }
            if (cover == null) cover = mates[albumOf(file)]?.firstOrNull { it !== file }?.let { mate -> CoverPlan(Origin.ALBUM, null) { coverOf(mate.path) } }
            if (cover == null && !still) cover = record?.thumbnailUrl?.let { fetched(it, Origin.DOWNLOAD) }
        } else if (options.embedCover && options.redraw && Issue.ARTWORK_FOR_NEW_PLAYERS in file.issues) {
            cover = CoverPlan(Origin.FILE, null) { coverOf(file.path) }
        }

        var match: Match = Match.None
        var needsLookup = false
        val missing = LOOKED_UP.any { now(it) == null } || !sure || !options.preserve
        if (title != null && artist != null && (options.embedTags && missing || wantsCover && cover == null)) {
            val target = Song("", title, artist, null, durationText = file.seconds?.let { "%d:%02d".format(Locale.ROOT, it / 60, it % 60) }, albumName = now(TagField.ALBUM))
            val answers = catalogue.find(DesktopLookupTitle.of(title), artist.substringBefore(','))
            if (answers == null) needsLookup = true else match = matchOf(answers, target, file.seconds != null)
        } else if (title == null || artist == null) needsLookup = true
        (match as? Match.Sure)?.candidate?.let { release ->
            release.fields.forEach { (field, value) -> if (!sure || field != TagField.TITLE && field != TagField.ARTIST) offer(field, value, Origin.CATALOGUE) }
            if (wantsCover && cover == null) cover = release.coverUrl?.let { fetched(it, Origin.CATALOGUE) }
        }
        if (wantsCover && cover == null) cover = record?.let { saved(it, others) ?: it.thumbnailUrl?.let { url -> fetched(url, Origin.DOWNLOAD) } }
        return Proposal(
            file, if (options.embedTags) found else emptyMap(), cover,
            (match as? Match.Ask)?.candidates.orEmpty(),
            needsLookup = needsLookup && (missing || wantsCover && cover == null),
        )
    }

    /** The cover Brio already holds for a download, whole and on this computer. */
    private fun saved(record: Song, others: List<Song>): CoverPlan? {
        val own = record.localPath?.let { path -> { DesktopLocalArtwork.saved(Path.of(path)) ?: coverOf(Path.of(path)) } }
        if (own?.invoke()?.let(::readable) == true) return CoverPlan(Origin.SAVED, null) { own() }
        return (listOf(record) + others).mapNotNull { it.thumbnailUrl }.distinct().firstOrNull { url -> DesktopArtworkCache.saved(url)?.let { readable(it) && CoverInfo.of(it).width >= SMALLEST_SAVED } == true }
            ?.let { url -> CoverPlan(Origin.SAVED, null) { DesktopArtworkCache.saved(url) } }
    }

    private fun fetched(url: String, origin: Origin): CoverPlan? {
        if (options.network == RepairNetwork.CACHE_ONLY || !url.startsWith("http")) return null
        return coverAt(url, origin, options, catalogue)
    }

    companion object {
        private const val LANES = 3
        private const val UNKNOWN = "On This Computer"
        /** A thumbnail made for a list is too small to go into a file when a proper one can be had. */
        private const val SMALLEST_SAVED = 300
        private val LOOKED_UP = listOf(TagField.ALBUM, TagField.DATE, TagField.TRACK, TagField.GENRE)

        fun coverAt(url: String, origin: Origin, options: RepairOptions, catalogue: MusicCatalogue): CoverPlan {
            val px = when {
                options.network != RepairNetwork.FULL -> options.network.coverPx
                options.profile == ArtworkProfile.ORIGINAL -> ArtworkProfile.ORIGINAL.px
                else -> options.profile.px
            }
            val sized = MusicCatalogue.sized(url, px).artworkAt(px) ?: url
            return CoverPlan(origin, sized) { catalogue.picture(sized) }
        }

        fun coverOf(file: Path): ByteArray? = tagsOf(file)?.cover ?: DesktopLocalArtwork.embedded(file)
    }
}

/** A title as a catalogue would file it: without "(feat. …)" and other asides that are not versions. */
internal object DesktopLookupTitle {
    fun of(title: String): String = title.replace(Regex("""\s*[(\[](feat|ft|with|official|lyric|audio|video)[^)\]]*[)\]]""", RegexOption.IGNORE_CASE), "").trim().ifEmpty { title }
}

/** Everything Brio reads in [file]'s tags, or null for one it cannot read them in itself. */
internal fun tagsOf(file: Path): FileTags? = runCatching { TagFormat.of(AudioContainer.of(file))?.let { format -> java.io.RandomAccessFile(file.toFile(), "r").use(format::read) } }.getOrNull()

/** The audio files under the chosen places, and what they hold. */
internal object MetadataScanner {
    /** Finds every audio file under [places], first putting right anything an interrupted repair left there. */
    fun find(places: List<Path>, skipped: MutableList<DesktopLocalMusic.Skipped>): List<Path> = places.flatMap { place ->
        if (Files.isDirectory(place)) { recover(place); DesktopLocalMusic.audioFilesUnder(place, false, skipped) } else listOf(place).filter(Files::isRegularFile)
    }.map { it.toAbsolutePath().normalize() }.distinct().sortedBy { it.toString().lowercase() }

    fun recover(place: Path): Int = runCatching {
        val folders = mutableSetOf<Path>()
        Files.walkFileTree(place, emptySet(), DesktopLocalMusic.MAX_DEPTH, object : java.nio.file.SimpleFileVisitor<Path>() {
            override fun visitFile(file: Path, attrs: BasicFileAttributes) = java.nio.file.FileVisitResult.CONTINUE.also {
                val name = file.fileName.toString()
                if (name.startsWith(".") && (name.endsWith(SafeTagWriter.PART) || name.endsWith(SafeTagWriter.ASIDE))) folders.add(file.parent)
            }
            override fun visitFileFailed(file: Path, exc: java.io.IOException) = java.nio.file.FileVisitResult.CONTINUE
        })
        folders.sumOf(SafeTagWriter::recover)
    }.getOrDefault(0)

    suspend fun read(files: List<Path>, skipped: MutableList<DesktopLocalMusic.Skipped>, progress: (Int) -> Unit): List<TrackFile> = withContext(Dispatchers.IO) {
        val done = java.util.concurrent.atomic.AtomicInteger()
        coroutineScope {
            files.chunked(maxOf(1, files.size / LANES + 1)).map { lane ->
                async {
                    lane.mapNotNull { file ->
                        ensureActive()
                        runCatching { TrackFile.read(file) }.onFailure { synchronized(skipped) { skipped += DesktopLocalMusic.Skipped(file.toString(), it.message ?: it.javaClass.simpleName) } }.getOrNull()
                            .also { progress(done.incrementAndGet()) }
                    }
                }
            }.awaitAll().flatten()
        }
    }

    private const val LANES = 4
}
