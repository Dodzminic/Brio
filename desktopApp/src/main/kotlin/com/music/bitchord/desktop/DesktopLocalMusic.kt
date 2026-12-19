package com.music.bitchord.desktop

import com.music.bitchord.data.model.Song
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
import kotlin.io.path.extension
import kotlin.io.path.nameWithoutExtension

/** Finds ordinary audio files without requiring an Android MediaStore. */
object DesktopLocalMusic {
    // FFmpeg decodes every one of these; the list only decides what the scan picks up.
    private val supportedExtensions = setOf("aac", "aif", "aifc", "aiff", "ape", "dff", "dsf", "flac", "m4a", "mka", "mp3", "ogg", "opus", "wav", "webm", "wma", "wv")

    // Song has no album-artist field (it is shared with the phone), so the scan keeps it here by path.
    private val albumArtists = java.util.concurrent.ConcurrentHashMap<String, String>()

    /** Who the album holding [song] is by, when its file's tags say so. */
    internal fun albumArtist(song: Song): String? = song.localPath?.let(albumArtists::get)

    /** What a scan found, and what it could not read. The music files themselves are only read. */
    data class Scan(val songs: List<Song>, val skipped: List<Skipped>)

    /** A folder or file the scan had to pass over, and why, in words. */
    data class Skipped(val path: String, val reason: String)

    /**
     * Reads the library. [full] re-reads every file's tags instead of the saved copies; [progress]
     * hears how many files have been read out of how many were found, from the reading threads.
     */
    fun scan(full: Boolean = false, progress: (read: Int, total: Int) -> Unit = { _, _ -> }): Scan {
        val filterNonMusic = DesktopPersistence().boolean(KEY_FILTER_NON_MUSIC_AUDIO, false)
        val skipped = mutableListOf<Skipped>()
        val files = roots()
            .filter(Files::isDirectory)
            .flatMap { audioFilesUnder(it, filterNonMusic, skipped) }
            .distinct()
        val songs = readSongs(files, skipped, full, progress)
            .distinctBy(Song::localPath)
            .sortedBy { it.title.lowercase() }
        DesktopLocalTags.prune()
        if (skipped.isNotEmpty()) {
            DesktopTrackLog.log(
                "local music: ${songs.size} songs, ${skipped.size} passed over: " +
                    skipped.take(5).joinToString { "${it.path} (${it.reason})" },
            )
        }
        return Scan(songs, skipped)
    }

    /**
     * Where to look: the chosen folder, or the usual two when none has been chosen.
     *
     * Android's equivalent is a document tree the listener grants, with "all audio folders" as the
     * unset state. There is no such permission on a desktop, so an unset folder means the two
     * places music actually lands.
     */
    internal fun roots(): List<Path> {
        val chosen = folder()
        if (chosen != null) return listOf(chosen)
        val home = Paths.get(System.getProperty("user.home"))
        // Windows can move Music and Downloads (to OneDrive, another drive), and the profile's
        // own Music folder is then empty or gone; ask Windows where they really are.
        val music = knownFolder(KnownFolders.FOLDERID_Music) ?: home.resolve("Music")
        val downloads = knownFolder(KnownFolders.FOLDERID_Downloads) ?: home.resolve("Downloads")
        return listOf(music, downloads).distinct()
    }

    private fun knownFolder(id: Guid.GUID): Path? {
        if (!System.getProperty("os.name").orEmpty().startsWith("Windows")) return null
        return runCatching { Paths.get(Shell32Util.getKnownFolderPath(id)) }.getOrNull()
    }

    /** The folder the listener picked, or null for all of them. */
    fun folder(): Path? = DesktopPersistence().string(KEY_LOCAL_MUSIC_FOLDER)
        .takeIf(String::isNotBlank)
        ?.let { runCatching { Paths.get(it) }.getOrNull() }
        ?.takeIf(Files::isDirectory)

    fun setFolder(path: Path?) {
        DesktopPersistence().saveString(KEY_LOCAL_MUSIC_FOLDER, path?.toAbsolutePath()?.toString().orEmpty())
    }

    /** What the Local Music settings row says underneath its title. */
    fun folderLabel(): String = folder()?.fileName?.toString() ?: "All audio folders"

    internal const val KEY_LOCAL_MUSIC_FOLDER = "local_music_folder"

    /**
     * Asks for a folder with the platform's own chooser.
     *
     * Swing's, not a drawn one: this is a file-system question, and the desktop already has an
     * answer for it that knows about bookmarks, hidden files and network mounts.
     */
    fun chooseFolder(): Path? = runCatching {
        val chooser = javax.swing.JFileChooser(folder()?.toFile() ?: java.io.File(System.getProperty("user.home")))
        chooser.fileSelectionMode = javax.swing.JFileChooser.DIRECTORIES_ONLY
        chooser.dialogTitle = "Local music folder"
        if (chooser.showOpenDialog(null) != javax.swing.JFileChooser.APPROVE_OPTION) return null
        chooser.selectedFile?.toPath()
    }.getOrNull()

    /**
     * Opens the file's folder with the file selected. Only Explorer is asked to look: the file is
     * neither opened nor touched.
     */
    fun showInFolder(file: Path) {
        runCatching {
            if (System.getProperty("os.name").orEmpty().startsWith("Windows")) {
                ProcessBuilder("explorer.exe", "/select,${file.toAbsolutePath()}").start()
            } else {
                java.awt.Desktop.getDesktop().open(file.toAbsolutePath().parent.toFile())
            }
        }.onFailure { DesktopTrackLog.log("could not show '$file' in its folder: ${it.message}") }
    }

    /**
     * What a drop onto the window plays: the audio files among [paths], and every one inside a
     * dropped folder, in name order within each folder and in the order they were dropped.
     */
    fun songsFrom(paths: List<Path>): List<Song> = paths.flatMap { path ->
        when {
            Files.isDirectory(path) ->
                scanDirectory(path, filterNonMusic = false, skipped = mutableListOf())
                    .sortedBy { it.localPath.orEmpty().lowercase() }
            Files.isRegularFile(path) && path.extension.lowercase() in supportedExtensions -> listOf(path.toSong())
            else -> emptyList()
        }
    }

    /**
     * Every audio file under [root], however deep. Files.walk stopped at four levels and gave up on
     * the whole root at the first folder it could not open, so one locked folder hid every song.
     * Here an unreadable folder or file is noted in [skipped] and the walk carries on.
     */
    internal fun scanDirectory(root: Path, filterNonMusic: Boolean, skipped: MutableList<Skipped>): List<Song> =
        readSongs(audioFilesUnder(root, filterNonMusic, skipped), skipped, fresh = false) { _, _ -> }

    private fun readSongs(
        files: List<Path>,
        skipped: MutableList<Skipped>,
        fresh: Boolean,
        progress: (read: Int, total: Int) -> Unit,
    ): List<Song> {
        val read = java.util.concurrent.atomic.AtomicInteger()
        progress(0, files.size)
        // Parallel: the first scan of a library opens every file once for its cover. One file that
        // cannot be read is passed over, not the whole list.
        return files.parallelStream().map { file ->
            val song = runCatching { file.toSong(fresh) }.getOrElse {
                synchronized(skipped) { skipped += Skipped(file.toString(), reasonFor(it)) }
                null
            }
            progress(read.incrementAndGet(), files.size)
            song
        }.toList().filterNotNull()
    }

    /** The audio files under [root], found without opening any of them. */
    internal fun audioFilesUnder(root: Path, filterNonMusic: Boolean, skipped: MutableList<Skipped>): List<Path> {
        val found = mutableListOf<Path>()
        runCatching {
            // Links are not followed; the depth only stops a pathological tree.
            Files.walkFileTree(root, EnumSet.noneOf(FileVisitOption::class.java), MAX_DEPTH, object : SimpleFileVisitor<Path>() {
                override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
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
        return found
    }

    private fun reasonFor(failure: Throwable): String = when (failure) {
        is AccessDeniedException -> "access denied"
        is NoSuchFileException -> "no longer there"
        else -> failure.message?.takeIf(String::isNotBlank) ?: failure.javaClass.simpleName
    }

    /** Deep enough for any real library; only stops a folder loop from running forever. */
    private const val MAX_DEPTH = 32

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

    private fun Path.toSong(freshTags: Boolean = false): Song {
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
            ),
            localUri = absolutePath.toUri().toString(),
            localPath = absolutePath.toString(),
            localDateAddedSeconds = added.epochSecond,
            localDateModifiedSeconds = modified?.epochSecond,
            sourceQuality = codec,
            sourceHiRes = hiRes,
        )
    }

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
            codec.startsWith("dsd_") -> "DSD"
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
