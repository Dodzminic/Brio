package com.music.bitchord.desktop

import com.music.bitchord.data.model.Song
import com.music.bitchord.desktop.downloads.Downloads
import com.sun.jna.platform.win32.Guid
import com.sun.jna.platform.win32.KnownFolders
import com.sun.jna.platform.win32.Shell32Util
import java.io.IOException
import java.nio.file.AccessDeniedException
import java.nio.file.FileVisitOption
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.SimpleFileVisitor
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.attribute.BasicFileAttributes
import java.time.Instant
import java.util.EnumSet
import java.util.Locale
import java.util.concurrent.CancellationException
import kotlin.io.path.extension
import kotlin.io.path.nameWithoutExtension

/** Finds ordinary audio files without requiring an Android MediaStore. */
object DesktopLocalMusic {
    // FFmpeg decodes every one of these; the list only decides what the scan picks up.
    internal val supportedExtensions = setOf("aac", "aif", "aifc", "aiff", "ape", "dff", "dsf", "flac", "m4a", "mka", "mp3", "ogg", "opus", "wav", "webm", "wma", "wv")

    // Song has no album-artist field (it is shared with the phone), so the scan keeps it here by path.
    private val albumArtists = java.util.concurrent.ConcurrentHashMap<String, String>()

    /** What a file says that Song has no field for. */
    internal class More(val genre: String?, val year: Int?, val bitRate: Int?, val channels: Int?)

    private val more = java.util.concurrent.ConcurrentHashMap<String, More>()

    internal fun more(song: Song): More? = song.localPath?.let(more::get)

    /** Who the album holding [song] is by, when its file's tags say so. */
    internal fun albumArtist(song: Song): String? = song.localPath?.let(albumArtists::get)

    /** What a scan found, and what it could not read. The music files themselves are only read. */
    data class Scan(val songs: List<Song>, val skipped: List<Skipped>, val unavailable: List<Path> = emptyList())

    /** A folder or file the scan had to pass over, and why, in words. */
    data class Skipped(val path: String, val reason: String)

    /**
     * Reads the library. [full] re-reads every file's tags instead of the saved copies; [progress]
     * hears how many files have been read out of how many were found, from the reading threads.
     * [previous] is what the last scan found: songs on a drive that is unplugged now are kept from it.
     * [only] reads that one folder again and keeps the rest of [previous]. Once [stopped] says so the
     * scan ends with a [CancellationException]; tags read until then are kept for the next one.
     */
    fun scan(
        full: Boolean = false,
        previous: List<Song> = emptyList(),
        only: Path? = null,
        stopped: () -> Boolean = { false },
        progress: (read: Int, total: Int) -> Unit = { _, _ -> },
    ): Scan {
        val persistence = DesktopPersistence()
        val filterNonMusic = persistence.boolean(KEY_FILTER_NON_MUSIC_AUDIO, false)
        return scan(roots(), previous, filterNonMusic, full, DownloadCovers(persistence.downloads()), progress, Downloads.library::isSpare, only, stopped)
    }

    internal fun scan(
        roots: List<Path>,
        previous: List<Song>,
        filterNonMusic: Boolean,
        full: Boolean,
        covers: DownloadCovers,
        progress: (read: Int, total: Int) -> Unit = { _, _ -> },
        /** Copies in playlist folders of songs that are listed already. */
        spare: (Path) -> Boolean = { false },
        only: Path? = null,
        stopped: () -> Boolean = { false },
        inCloud: (Path) -> Boolean = ::isOnlyInCloud,
    ): Scan {
        val skipped = mutableListOf<Skipped>()
        val present = roots.filter { Files.exists(it) }
        val files = (if (only == null) present else present.filter { it == only })
            .flatMap { audioFilesUnder(it, filterNonMusic, skipped, stopped) }
            .distinct()
            .filterNot(spare)
            .filterNot { file -> inCloud(file).also { if (it) skipped += Skipped(file.toString(), "only in the cloud, not on this PC") } }
        val read = readSongs(files, skipped, full, progress, covers, stopped)
        // Asked again at the end: a drive pulled out halfway through has not lost its songs.
        val unavailable = roots.filterNot { Files.exists(it) }
        val kept = previous.filter { song -> unavailable.any { song.isUnder(it) } || (only != null && !song.isUnder(only)) }
        val songs = (read + kept)
            // By id, not path: every song of a cue sheet shares one file.
            .distinctBy(Song::videoId)
            .sortedBy { it.title.lowercase() }
        DesktopLocalTags.prune()
        if (skipped.isNotEmpty()) {
            DesktopTrackLog.log(
                "local music: ${songs.size} songs, ${skipped.size} passed over: " +
                    skipped.take(5).joinToString { "${it.path} (${it.reason})" },
            )
        }
        return Scan(songs, skipped, unavailable)
    }

    /**
     * Where to look: the chosen folders, or the usual two when none has been chosen.
     *
     * Android's equivalent is a document tree the listener grants, with "all audio folders" as the
     * unset state. There is no such permission on a desktop, so an unset folder means the two
     * places music actually lands.
     */
    internal fun roots(): List<Path> = folders().ifEmpty(::defaultRoots)

    private fun defaultRoots(): List<Path> {
        val downloads = knownFolder(KnownFolders.FOLDERID_Downloads) ?: Paths.get(System.getProperty("user.home"), "Downloads")
        return listOf(musicFolder, downloads).distinct()
    }

    /**
     * Windows can move Music and Downloads (to OneDrive, another drive), and the profile's own
     * Music folder is then empty or gone; ask Windows where they really are.
     */
    internal val musicFolder: Path by lazy { knownFolder(KnownFolders.FOLDERID_Music) ?: Paths.get(System.getProperty("user.home"), "Music") }

    private fun knownFolder(id: Guid.GUID): Path? {
        if (!System.getProperty("os.name").orEmpty().startsWith("Windows")) return null
        return runCatching { Paths.get(Shell32Util.getKnownFolderPath(id)) }.getOrNull()
    }

    /**
     * The folders (or single files) the listener added; empty for the usual two. One on a drive that
     * is unplugged is still listed, so it is never quietly swapped for somewhere else.
     */
    fun folders(): List<Path> = DesktopPersistence().run {
        savedFolders(string(KEY_LOCAL_MUSIC_FOLDERS), string(KEY_LOCAL_MUSIC_FOLDER))
    }

    /** [list] is one path a line; [single] is the one folder versions up to 1.22.10 could hold. */
    internal fun savedFolders(list: String, single: String): List<Path> =
        list.lines().filter(String::isNotBlank).ifEmpty { listOf(single).filter(String::isNotBlank) }
            .mapNotNull { runCatching { Paths.get(it) }.getOrNull() }
            .distinct()

    fun setFolders(paths: List<Path>) {
        val lines = paths.map { it.toAbsolutePath().normalize().toString() }.distinct()
        val persistence = DesktopPersistence()
        persistence.saveString(KEY_LOCAL_MUSIC_FOLDERS, lines.joinToString("\n"))
        // Kept in step for an older version, which knows one folder or none.
        persistence.saveString(KEY_LOCAL_MUSIC_FOLDER, lines.singleOrNull().orEmpty())
    }

    /**
     * Whether [file] is a cloud folder's stand-in for a file that is not on this PC. Reading its tags
     * would make OneDrive and the like download all of it.
     */
    internal fun isOnlyInCloud(file: Path): Boolean = DesktopPlatform.isWindows &&
        ((runCatching { Files.getAttribute(file, "dos:attributes") }.getOrNull() as? Int ?: 0) and NOT_ON_THIS_PC) != 0

    /** FILE_ATTRIBUTE_OFFLINE, RECALL_ON_OPEN and RECALL_ON_DATA_ACCESS. */
    private const val NOT_ON_THIS_PC = 0x1000 or 0x40000 or 0x400000

    /** Adds [paths] beside what is already looked at. Returns the ones that were new. */
    fun addFolders(paths: List<Path>): List<Path> {
        val current = roots()
        val (all, added) = withFolders(current, paths.filter { Files.isDirectory(it) || it.isAudioFile() })
        if (added.isNotEmpty()) setFolders(all)
        return added
    }

    /**
     * [current] with [paths] added, and those that were new. One that a folder already covers is left
     * out, by whichever name or drive letter it was reached; one that covers others takes their place.
     */
    internal fun withFolders(current: List<Path>, paths: List<Path>): Pair<List<Path>, List<Path>> {
        val all = current.toMutableList()
        val added = mutableListOf<Path>()
        fun Path.isIn(other: Path) = startsWith(other.toAbsolutePath().normalize()) || real().startsWith(other.real())
        paths.map { it.toAbsolutePath().normalize() }.sortedBy { it.nameCount }.forEach { path ->
            if (all.any { path.isIn(it) }) return@forEach
            all.removeAll { it.toAbsolutePath().normalize().isIn(path) }
            all.add(path)
            added.add(path)
        }
        return all to added
    }

    private fun Path.real(): Path = runCatching { toRealPath() }.getOrElse { toAbsolutePath().normalize() }

    /** Stops looking in [path]. Its files are left exactly as they are. */
    fun removeFolder(path: Path) = setFolders(roots() - path)

    /** The first folder the listener picked, or null for all of them. */
    fun folder(): Path? = folders().firstOrNull()

    fun setFolder(path: Path?) = setFolders(listOfNotNull(path))

    /** What the Local Music settings row says underneath its title. */
    fun folderLabel(): String = folders().let { chosen ->
        when (chosen.size) {
            0 -> "All audio folders"
            1 -> chosen.single().run { fileName ?: this }.toString()
            else -> "${chosen.size} folders"
        }
    }

    internal const val KEY_LOCAL_MUSIC_FOLDER = "local_music_folder"
    internal const val KEY_LOCAL_MUSIC_FOLDERS = "local_music_folders"

    private fun Path.isAudioFile() = extension.lowercase(Locale.ROOT) in supportedExtensions && Files.isRegularFile(this)

    internal fun Song.isUnder(root: Path): Boolean =
        localPath?.let { runCatching { Paths.get(it).startsWith(root) }.getOrDefault(false) } == true

    /** Opens [folder] itself in Explorer. False when it is not there to open. */
    fun openFolder(folder: Path): Boolean = Files.isDirectory(folder) && runCatching {
        java.awt.Desktop.getDesktop().open(folder.toFile())
    }.onFailure { DesktopTrackLog.log("could not open '$folder': ${it.message}") }.isSuccess

    /**
     * Opens the file's folder with the file selected. Only Explorer is asked to look: the file is
     * neither opened nor touched. False when it is no longer there; nothing else is opened instead.
     */
    fun showInFolder(file: Path): Boolean {
        if (!Files.exists(file)) return false
        return runCatching {
            if (System.getProperty("os.name").orEmpty().startsWith("Windows")) {
                ProcessBuilder("explorer.exe", "/select,${file.toAbsolutePath()}").start()
            } else {
                java.awt.Desktop.getDesktop().open(file.toAbsolutePath().parent.toFile())
            }
        }.onFailure { DesktopTrackLog.log("could not show '$file' in its folder: ${it.message}") }.isSuccess
    }

    /**
     * What a drop onto the window plays: the audio files among [paths], and every one inside a
     * dropped folder, in name order within each folder and in the order they were dropped.
     */
    fun songsFrom(paths: List<Path>): List<Song> = paths.flatMap { path ->
        when {
            Files.isDirectory(path) ->
                scanDirectory(path, filterNonMusic = false, skipped = mutableListOf())
                    .sortedWith(compareBy({ it.localPath.orEmpty().lowercase() }, { DesktopCueSheet.segmentOf(it.videoId)?.start ?: 0L }))
            Files.isRegularFile(path) && path.extension.lowercase() in supportedExtensions ->
                path.toSongs(DesktopCueSheet.forFiles(listOf(path))[path])
            else -> emptyList()
        }
    }

    /**
     * Every audio file under [root], however deep. Files.walk stopped at four levels and gave up on
     * the whole root at the first folder it could not open, so one locked folder hid every song.
     * Here an unreadable folder or file is noted in [skipped] and the walk carries on.
     */
    internal fun scanDirectory(root: Path, filterNonMusic: Boolean, skipped: MutableList<Skipped>): List<Song> =
        readSongs(audioFilesUnder(root, filterNonMusic, skipped), skipped, fresh = false, { _, _ -> })

    private fun readSongs(
        files: List<Path>,
        skipped: MutableList<Skipped>,
        fresh: Boolean,
        progress: (read: Int, total: Int) -> Unit,
        covers: DownloadCovers? = null,
        stopped: () -> Boolean = { false },
    ): List<Song> {
        val read = java.util.concurrent.atomic.AtomicInteger()
        progress(0, files.size)
        val sheets = DesktopCueSheet.forFiles(files)
        // Parallel: the first scan of a library opens every file once for its cover. One file that
        // cannot be read is passed over, not the whole list.
        return files.parallelStream().map { file ->
            if (stopped()) throw CancellationException("scan stopped")
            val songs = runCatching { file.toSongs(sheets[file], fresh, covers) }.getOrElse {
                synchronized(skipped) { skipped += Skipped(file.toString(), reasonFor(it)) }
                emptyList()
            }
            progress(read.incrementAndGet(), files.size)
            songs
        }.toList().flatten()
    }

    /** The file as one song, or as the songs its cue [sheet] lists. */
    private fun Path.toSongs(sheet: DesktopCueSheet.Sheet?, fresh: Boolean = false, covers: DownloadCovers? = null): List<Song> {
        val whole = toSong(fresh, covers)
        // Songs starting past the end belong to some other file's sheet. Unknown length: trust the sheet.
        val seconds = whole.durationText?.durationSeconds()?.takeIf { it > 0 }
        val tracks = sheet?.tracks.orEmpty()
            .filter { seconds == null || it.start < seconds * DesktopCueSheet.FRAMES_PER_SECOND }
        if (sheet == null || tracks.size < 2) return listOf(whole)
        val albumArtist = whole.localPath?.let(albumArtists::get)
        if (albumArtist == null) sheet.albumArtist?.let { by -> whole.localPath?.let { albumArtists[it] = by } }
        return tracks.map { track ->
            val length = (track.end?.toDouble()?.div(DesktopCueSheet.FRAMES_PER_SECOND) ?: seconds)
                ?.minus(track.start.toDouble() / DesktopCueSheet.FRAMES_PER_SECOND)
            whole.copy(
                videoId = DesktopCueSheet.idOf(whole.videoId, track),
                title = track.title ?: "Track ${track.number}",
                artist = track.artist ?: sheet.albumArtist ?: whole.artist,
                albumName = sheet.album ?: whole.albumName,
                trackNumber = (whole.trackNumber ?: 0) / 1000 * 1000 + track.number,
                durationText = length?.takeIf { it > 0 }?.let { clockText(it.toInt()) },
                // The size is the whole album's, not this song's.
                localFileSizeBytes = null,
            )
        }
    }

    /** The audio files under [root], found without opening any of them. */
    internal fun audioFilesUnder(root: Path, filterNonMusic: Boolean, skipped: MutableList<Skipped>, stopped: () -> Boolean = { false }): List<Path> {
        val found = mutableListOf<Path>()
        runCatching {
            // Links are not followed; the depth only stops a pathological tree.
            Files.walkFileTree(root, EnumSet.noneOf(FileVisitOption::class.java), MAX_DEPTH, object : SimpleFileVisitor<Path>() {
                override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                    if (stopped()) return FileVisitResult.TERMINATE
                    if (attrs.isRegularFile && file.extension.lowercase() in supportedExtensions &&
                        (!filterNonMusic || isMusic(file))
                    ) {
                        found.add(file)
                    }
                    return FileVisitResult.CONTINUE
                }

                override fun visitFileFailed(file: Path, exc: IOException): FileVisitResult {
                    skipped += Skipped(file.toString(), reasonFor(exc))
                    return FileVisitResult.CONTINUE
                }
            })
        }.onFailure { skipped += Skipped(root.toString(), reasonFor(it)) }
        if (stopped()) throw CancellationException("scan stopped")
        return found
    }

    private fun reasonFor(failure: Throwable): String = when (failure) {
        is AccessDeniedException -> "access denied"
        is NoSuchFileException -> "no longer there"
        else -> failure.message?.takeIf(String::isNotBlank) ?: failure.javaClass.simpleName
    }

    /** Deep enough for any real library; only stops a folder loop from running forever. */
    internal const val MAX_DEPTH = 32

    /**
     * Android reads MediaStore's `IS_MUSIC`, `IS_ALARM`, `IS_NOTIFICATION` and `IS_RINGTONE` flags
     * and a 30-second floor. A filesystem states none of that, so the same intent is read off the
     * name, the folder and the size — a clip short enough to be a system sound is a small file,
     * and probing every track's real duration would mean decoding the whole library on every scan.
     */
    internal fun isMusic(path: Path): Boolean {
        if (path.extension.lowercase(Locale.ROOT) == "wav") return false
        if (runCatching { Files.size(path) }.getOrDefault(Long.MAX_VALUE) < MIN_MUSIC_BYTES) return false
        // Windows separators too, or none of the folder markers below could ever match there.
        val haystack = path.toString().replace('\\', '/').lowercase(Locale.ROOT)
        return NON_MUSIC_MARKERS.none { it in haystack }
    }

    /** Folders and names that hold something other than music. */
    private val NON_MUSIC_MARKERS = listOf(
        "/ringtones/", "/notifications/", "/alarms/", "/ui/", "/recordings/", "/voice recorder/",
        "voice note", "voicenote", "recording", "ringtone", "notification", "alarm",
    )

    /**
     * The size below which a file cannot hold thirty seconds of music — thirty seconds of even a
     * 64 kbps stream is a quarter of a megabyte.
     */
    private const val MIN_MUSIC_BYTES = 240L * 1024

    internal const val KEY_FILTER_NON_MUSIC_AUDIO = "filter_non_music_audio"

    /**
     * [record] with what its saved file says about itself: format, depth, rate, size and length. The
     * title, artist and cover stay the record's own.
     */
    fun described(record: Song): Song {
        val file = DesktopDownloadManager.savedFile(record) ?: return record
        val read = runCatching { file.toSong() }.getOrNull() ?: return record
        return record.copy(
            thumbnailUrl = record.thumbnailUrl ?: read.thumbnailUrl,
            albumName = record.albumName ?: read.albumName,
            durationText = record.durationText ?: read.durationText,
            localFormat = read.localFormat,
            localSampleRateHz = read.localSampleRateHz,
            localBitsPerSample = read.localBitsPerSample,
            localFileSizeBytes = read.localFileSizeBytes,
            localDateAddedSeconds = record.localDateAddedSeconds ?: read.localDateAddedSeconds,
            localDateModifiedSeconds = read.localDateModifiedSeconds,
        )
    }

    private fun Path.toSong(freshTags: Boolean = false, covers: DownloadCovers? = null): Song {
        val absolutePath = toAbsolutePath().normalize()
        val attributes = runCatching {
            Files.readAttributes(absolutePath, BasicFileAttributes::class.java)
        }.getOrNull()
        val modified = attributes?.lastModifiedTime()?.toInstant()
        val added = attributes?.creationTime()?.toInstant() ?: modified ?: Instant.now()
        val identity = absolutePath.toString()
        val parsed = parseFileName(nameWithoutExtension)
        val tags = DesktopLocalTags.forFile(absolutePath, attributes?.size() ?: 0L, modified?.toEpochMilli() ?: 0L, freshTags)
        val (codec, hiRes) = localQuality(extension, tags)
        tags.albumArtist?.let { albumArtists[identity] = it } ?: albumArtists.remove(identity)
        more[identity] = More(tags.genre, tags.year, tags.bitRate, tags.channels)
        return Song(
            videoId = "local:$identity",
            // The file's own tags win; the name is the fallback for untagged files.
            title = tags.title ?: parsed.title,
            artist = tags.artist ?: parsed.artist,
            albumName = tags.album,
            // shortcut: disc is folded in (disc*1000+track) because Song has no disc field; split it if a screen ever shows the number.
            trackNumber = tags.track?.let { track -> (tags.disc ?: 0) * 1000 + track },
            thumbnailUrl = DesktopLocalArtwork.urlFor(
                absolutePath,
                attributes?.size() ?: 0L,
                modified?.toEpochMilli() ?: 0L,
                covers?.forFile(absolutePath),
            ),
            durationText = tags.seconds?.let(::clockText),
            localUri = absolutePath.toUri().toString(),
            localPath = absolutePath.toString(),
            localDateAddedSeconds = added.epochSecond,
            localDateModifiedSeconds = modified?.epochSecond,
            sourceQuality = codec,
            sourceHiRes = hiRes,
            // FFmpeg counts DSD in bytes of eight one-bit samples; the file's own rate is eight times that.
            localFormat = if (codec == "DSD") DesktopDsd.name(tags.sampleRate?.times(8)) ?: codec else codec,
            localSampleRateHz = if (codec == "DSD") tags.sampleRate?.times(8) else tags.sampleRate,
            // Only where it means something: a lossy file has no bit depth of its own.
            localBitsPerSample = tags.bitDepth?.takeIf { codec in LOSSLESS_LABELS && codec != "DSD" },
            localFileSizeBytes = attributes?.size(),
        )
    }

    internal fun clockText(seconds: Int): String =
        if (seconds >= 3600) "%d:%02d:%02d".format(Locale.ROOT, seconds / 3600, seconds / 60 % 60, seconds % 60)
        else "%d:%02d".format(Locale.ROOT, seconds / 60, seconds % 60)

    /**
     * The label a local file is shown with, and whether it is Hi-Res, from the codec its header
     * states; the extension is only the fallback for a file FFmpeg could not open. Lossless labels
     * (FLAC, ALAC, WAV, AIFF, APE, WV, DSD) earn the lossless badge; anything lossy keeps a plain
     * name, whatever its container. Hi-Res: lossless above 16-bit or above 48 kHz, and DSD.
     */
    internal fun localQuality(extension: String, tags: DesktopLocalTagSet): Pair<String, Boolean> {
        val ext = extension.lowercase(Locale.ROOT)
        val codec = tags.codec?.lowercase(Locale.ROOT)
        val label = when {
            codec == null -> when (ext) {
                "flac" -> "FLAC"
                "dsf", "dff" -> "DSD"
                "wav" -> "WAV"
                "aif", "aiff", "aifc" -> "AIFF"
                "aac", "m4a" -> "AAC"
                "ogg" -> "OGG"
                "webm" -> "OPUS"
                else -> ext.uppercase(Locale.ROOT)
            }
            codec == "flac" -> "FLAC"
            codec == "alac" -> "ALAC"
            DesktopDsd.isDsd(codec) -> "DSD"
            codec == "ape" -> "APE"
            codec == "wavpack" -> "WV"
            codec.startsWith("pcm_") -> if (ext.startsWith("aif")) "AIFF" else "WAV"
            codec == "aac" -> "AAC"
            codec == "mp3" -> "MP3"
            codec == "opus" -> "OPUS"
            codec == "vorbis" -> "OGG"
            codec == "wmalossless" -> "WMA LOSSLESS"
            codec.startsWith("wma") -> "WMA"
            else -> codec.uppercase(Locale.ROOT)
        }
        val lossless = label in LOSSLESS_LABELS
        val hiRes = label == "DSD" ||
            lossless && ((tags.bitDepth ?: 0) > 16 || (tags.sampleRate ?: 0) > 48_000)
        return label to hiRes
    }

    private val LOSSLESS_LABELS = setOf("FLAC", "ALAC", "WAV", "AIFF", "APE", "WV", "DSD", "WMA LOSSLESS")

    private fun parseFileName(name: String): ParsedName {
        val parts = name.split(" - ", limit = 2)
        return if (parts.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank()) {
            ParsedName(title = parts[1].trim(), artist = parts[0].trim())
        } else {
            ParsedName(title = name, artist = "On This Computer")
        }
    }

    private data class ParsedName(val title: String, val artist: String)
}

enum class DesktopLibrarySort {
    TITLE_ASC,
    TITLE_DESC,
    DATE_ADDED,
    DATE_MODIFIED,
    TRACK_NUMBER,
    DATE_ADDED_OLDEST,
    ARTIST_ASC,
    ALBUM_ASC,
    FILENAME_ASC,
    FOLDER_ASC,
}

/** The folder a local file sits in, or null for a song that isn't a file on this computer. */
/**
 * Local songs by album, A to Z. Two albums of one name by different album artists (two "Greatest
 * Hits") stay apart, and only then is the artist added to the name. Untagged files group by name.
 */
internal fun List<Song>.groupedByLocalAlbum(
    albumArtist: (Song) -> String? = DesktopLocalMusic::albumArtist,
): List<Map.Entry<String, List<Song>>> {
    val byAlbum = groupBy { (it.albumName?.takeIf(String::isNotBlank) ?: "Unknown Album") to albumArtist(it).orEmpty() }
    val sameName = byAlbum.keys.groupingBy { it.first }.eachCount()
    return byAlbum.entries.associate { (key, songs) ->
        val (name, artist) = key
        (if (sameName.getValue(name) > 1 && artist.isNotEmpty()) "$name · $artist" else name) to songs
    }.entries.sortedBy { it.key.lowercase() }
}

internal fun Song.localFolder(): String? = localPath?.let { runCatching { Paths.get(it).parent?.toString() }.getOrNull() }

/** A folder as the Folders tab names it: under the home folder it drops that prefix, so it stays short. */
internal fun folderDisplayName(folder: String): String {
    val home = System.getProperty("user.home")
    return if (folder.startsWith(home, ignoreCase = true) && folder.length > home.length) {
        folder.substring(home.length).trimStart('\\', '/')
    } else {
        folder
    }
}

enum class DesktopLibraryView {
    LIST,
    GRID,
}

fun List<Song>.sortedForDesktopLibrary(sort: DesktopLibrarySort): List<Song> = when (sort) {
    DesktopLibrarySort.TITLE_ASC -> sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER, Song::title))
    DesktopLibrarySort.TITLE_DESC -> sortedWith(compareByDescending(String.CASE_INSENSITIVE_ORDER, Song::title))
    DesktopLibrarySort.DATE_ADDED -> sortedWith(
        compareByDescending<Song> { it.localDateAddedSeconds ?: Long.MIN_VALUE }
            .thenBy(String.CASE_INSENSITIVE_ORDER, Song::title),
    )
    // Album, then disc and track (folded into trackNumber as disc*1000+track); untagged files last.
    DesktopLibrarySort.TRACK_NUMBER -> sortedWith(
        compareBy<Song> { it.trackNumber == null }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.albumName.orEmpty() }
            .thenBy { it.trackNumber ?: 0 }
            .thenBy(String.CASE_INSENSITIVE_ORDER, Song::title),
    )
    DesktopLibrarySort.DATE_MODIFIED -> sortedWith(
        compareByDescending<Song> { it.localDateModifiedSeconds ?: Long.MIN_VALUE }
            .thenBy(String.CASE_INSENSITIVE_ORDER, Song::title),
    )
    DesktopLibrarySort.DATE_ADDED_OLDEST -> sortedWith(
        compareBy<Song> { it.localDateAddedSeconds ?: Long.MAX_VALUE }
            .thenBy(String.CASE_INSENSITIVE_ORDER, Song::title),
    )
    DesktopLibrarySort.ARTIST_ASC -> sortedWith(
        compareBy<Song, String>(String.CASE_INSENSITIVE_ORDER) { it.artist }.thenBy(String.CASE_INSENSITIVE_ORDER, Song::title),
    )
    // Album, then the album's own track order.
    DesktopLibrarySort.ALBUM_ASC -> sortedWith(
        compareBy<Song> { it.albumName.isNullOrBlank() }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.albumName.orEmpty() }
            .thenBy { it.trackNumber ?: Int.MAX_VALUE }
            .thenBy(String.CASE_INSENSITIVE_ORDER, Song::title),
    )
    DesktopLibrarySort.FILENAME_ASC -> sortedWith(
        compareBy<Song, String>(String.CASE_INSENSITIVE_ORDER) { song ->
            song.localPath?.substringAfterLast('\\')?.substringAfterLast('/') ?: song.title
        },
    )
    DesktopLibrarySort.FOLDER_ASC -> sortedWith(
        compareBy<Song, String>(String.CASE_INSENSITIVE_ORDER) { it.localFolder().orEmpty() }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.localPath.orEmpty() },
    )
}
