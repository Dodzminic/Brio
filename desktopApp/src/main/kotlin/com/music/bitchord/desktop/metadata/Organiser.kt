package com.music.bitchord.desktop.metadata

import com.music.bitchord.data.model.Song
import com.music.bitchord.desktop.DesktopCueSheet
import com.music.bitchord.desktop.DesktopLocalArtwork
import com.music.bitchord.desktop.DesktopLocalMusic
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.text.Normalizer
import kotlin.io.path.extension
import kotlin.io.path.nameWithoutExtension
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Where one file would go. [trouble] says why it stays; [note] says what is unusual about where it goes. */
internal class Move(val file: TrackFile, val to: Path, val trouble: String? = null, val note: String? = null) {
    val from get() = file.path
}

/** Ready-made ways to name files. Words in braces are the song's own; a part in square brackets goes when it would be empty. */
internal enum class FilePattern(val label: String, val text: String) {
    ALBUMS("Artist / Album / 01 Title", "{album artist}/{album}/[CD {disc}/][{track} ]{title}"),
    YEARS("Artist / Year - Album / 1-01 Title", "{album artist}/[{year} - ]{album}/[{disc}-][{track} ]{title}"),
    ARTISTS("Artist / Title", "{artist}/{title}"),
    FLAT("Artist - Title, all in one folder", "{artist} - {title}"),
    RENAME("Rename only: 01 Title, folders as they are", "{folder}/[{disc}-][{track} ]{title}"),
}

/** Names files after their tags and puts them in folders. Nothing is written over and nothing is deleted but folders left empty. */
internal object Organiser {
    val WORDS = listOf("title", "artist", "album artist", "album", "year", "genre", "track", "disc", "folder")
    private val WORD = Regex("""\{([^{}]*)}""")
    private val PART = Regex("""\[([^\[\]]*)]""")
    private val GUEST = Regex("""\s*(?:;|\s\(?feat\.?\s|\s\(?ft\.?\s).*""", RegexOption.IGNORE_CASE)
    private val RESERVED = Regex("""(?i)(con|prn|aux|nul|com[0-9¹²³]|lpt[0-9¹²³])(\..*)?""")
    private const val MOST_PART = 120
    /** Windows' own limit is 260 with the drive; older players and Explorer hold to it. */
    private const val MOST_PATH = 250

    /** What is wrong with a pattern typed by hand, or null. */
    fun troubleWith(pattern: String): String? {
        val words = WORD.findAll(pattern).map { it.groupValues[1].lowercase() }.toList()
        words.firstOrNull { it !in WORDS }?.let { return "Brio does not know {$it}" }
        if (pattern.replace(WORD, "").any { it == '{' || it == '}' } || pattern.replace(PART, "").any { it == '[' || it == ']' }) return "A bracket is not closed"
        if ("title" !in words.takeLastWhile { true } || "{title}" !in pattern.lowercase().substringAfterLast('/').substringAfterLast('\\')) return "The last part needs {title}"
        return null
    }

    /** [text] as part of a name Windows, a USB stick and a car unit all take. Letters of every language stay. */
    fun safe(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFC)
        .replace(Regex("""\s*[:/\\|]\s*""")) { if (it.value.trim() in setOf("/", "\\", "|") && it.value.length == 1) "-" else " - " }
        .replace('"', '\'').replace(Regex("""\s+"""), " ").replace(Regex("""[<>?*\p{Cntrl}]"""), "").trim()

    /** [text] as the name of one folder; empty when nothing in it can be one. */
    fun folderName(text: String): String = part(safe(text))

    private fun part(text: String): String {
        var short = text.trim()
        if (short.length > MOST_PART) short = short.take(if (short[MOST_PART - 1].isHighSurrogate()) MOST_PART - 1 else MOST_PART)
        // Windows drops these without a word, and then cannot find the file.
        short = short.trimEnd('.', ' ')
        return if (short.matches(RESERVED)) "${short}_" else short
    }

    private fun words(file: TrackFile, folder: String): Map<String, String> {
        fun tag(field: TagField) = file.fields[field]?.let(::safe).orEmpty()
        val artist = tag(TagField.ARTIST)
        val disc = file.fields[TagField.DISC]?.toIntOrNull()
        val discs = maxOf(disc ?: 1, file.fields[TagField.DISC_TOTAL]?.toIntOrNull() ?: 1)
        return mapOf(
            "title" to tag(TagField.TITLE).ifEmpty { safe(file.path.nameWithoutExtension) },
            "artist" to artist.ifEmpty { "Unknown Artist" },
            "album artist" to tag(TagField.ALBUM_ARTIST).ifEmpty { safe(artist.replace(GUEST, "")) }.ifEmpty { "Unknown Artist" },
            "album" to tag(TagField.ALBUM).ifEmpty { "Unknown Album" },
            "year" to file.fields[TagField.DATE].orEmpty().take(4).takeIf { it.length == 4 && it.all(Char::isDigit) }.orEmpty(),
            "genre" to tag(TagField.GENRE),
            "track" to file.fields[TagField.TRACK]?.toIntOrNull()?.let { "%02d".format(it) }.orEmpty(),
            "disc" to (disc?.toString()?.takeIf { discs > 1 }).orEmpty(),
            "folder" to folder,
        )
    }

    /** [file]'s new place under [root], by [pattern]. */
    fun target(file: TrackFile, pattern: String, root: Path): Path {
        val folder = file.path.parent?.takeIf { it.startsWith(root) }?.let { root.relativize(it).toString() }.orEmpty()
        val words = words(file, folder)
        fun fill(text: String) = WORD.replace(text) { words[it.groupValues[1].lowercase()].orEmpty() }
        val filled = fill(PART.replace(pattern) { optional ->
            val inside = optional.groupValues[1]
            if (WORD.findAll(inside).any { words[it.groupValues[1].lowercase()].isNullOrEmpty() }) "" else inside
        })
        val parts = filled.split('/', '\\').map(::part).filter(String::isNotEmpty)
        val name = parts.lastOrNull() ?: file.path.nameWithoutExtension
        return parts.dropLast(1).fold(root) { place, one -> place.resolve(one) }.resolve("$name.${ending(file)}")
    }

    /** What the file goes by, or for one named wrongly what it really is. */
    private fun ending(file: TrackFile) = if (file.container.fits(file.path)) file.path.extension else file.container.extensions.first()

    /** Where every one of [files] would go. Nothing is touched. */
    fun plan(files: List<TrackFile>, pattern: String, rootOf: (Path) -> Path?): List<Move> {
        val sheets = DesktopCueSheet.forFiles(files.map { it.path }).keys
        val wanted = files.map { file -> file to rootOf(file.path)?.let { target(file, pattern, it) } }
        val taken = HashSet<String>()
        // Those already in place keep it; the rest find what is left.
        return wanted.sortedByDescending { (file, to) -> file.path == to }.map { (file, to) ->
            when {
                to == null -> Move(file, file.path, "It is not in one of your music folders")
                file.path in sheets -> Move(file, file.path, "A cue sheet names this file")
                file.unread || file.container == AudioContainer.UNKNOWN -> Move(file, file.path, "It could not be read")
                TagField.TITLE !in file.fields && TagField.ARTIST !in file.fields -> Move(file, file.path, "It has no title or artist to be named after")
                else -> {
                    var place: Path = to
                    var number = 2
                    fun same(path: Path) = path.toString().equals(file.path.toString(), true)
                    while (place.toString().lowercase() in taken || !same(place) && Files.exists(place)) place = to.resolveSibling("${to.nameWithoutExtension} (${number++}).${to.extension}")
                    taken += place.toString().lowercase()
                    val long = place.toString().length > MOST_PATH
                    Move(file, if (long) file.path else place, if (long) "The new name would be too long for Windows" else null, if (place != to) "Another file has that name, so a number was added" else null)
                }
            }
        }.sortedWith(compareBy(byName) { it.to.toString() })
    }

    suspend fun run(at: Long, moves: List<Move>, backups: TagBackups, cancelled: () -> Boolean, finished: (RepairResult) -> Unit) = withContext(Dispatchers.IO) {
        for (move in moves) {
            if (cancelled()) break
            val lyrics = move.from.resolveSibling("${move.from.nameWithoutExtension}.lrc")
            val result = one(move.from, move.to) { backups.noteMove(at, Moved(move.from.toString(), move.to.toString())) }
            if (result == null) {
                // Timed lyrics beside a song only work under its name.
                if (Files.isRegularFile(lyrics)) move.to.resolveSibling("${move.to.nameWithoutExtension}.lrc").let { to -> one(lyrics, to) { backups.noteMove(at, Moved(lyrics.toString(), to.toString())) } }
                closeEmpty(move.from.parent)
            }
            finished(if (result == null) RepairResult(move.from, Outcome.REPAIRED, "Now ${move.to}", made = move.to) else RepairResult(move.from, Outcome.FAILED, result))
        }
    }

    /** Null when it went, or why it did not. */
    private fun one(from: Path, to: Path, note: () -> Unit = {}): String? = try {
        val case = from.toString().equals(to.toString(), true)
        when {
            from.root?.let(Files::exists) == false -> "The drive was disconnected. The file was not moved"
            !Files.isRegularFile(from) -> "The file is no longer there"
            !case && Files.exists(to) -> "There is already a file by that name"
            else -> {
                val saved = DesktopLocalArtwork.saved(from)
                Files.createDirectories(to.parent)
                if (Files.getFileStore(from) != Files.getFileStore(to.parent)) "It would have to be copied to another drive" else {
                    note()
                    // Only a change of capitals may land on itself; anything else must never replace a file.
                    if (case) Files.move(from, to, StandardCopyOption.ATOMIC_MOVE) else Files.move(from, to)
                    saved?.let { DesktopLocalArtwork.keep(to, it) }
                    null
                }
            }
        }
    } catch (there: FileAlreadyExistsException) {
        "There is already a file by that name"
    } catch (failure: Exception) {
        if (from.root?.let(Files::exists) == false) "The drive was disconnected. The file was not moved"
        else if (failure is java.nio.file.AccessDeniedException || failure is java.nio.file.FileSystemException && failure.reason.orEmpty().contains("being used", true)) "The file is in use or protected. Stop playing it, or check that you may change it"
        else "It could not be moved: ${failure.message ?: failure.javaClass.simpleName}"
    }

    /** A folder with anything at all in it stays. */
    private fun closeEmpty(folder: Path?) {
        var now = folder
        repeat(3) { if (now?.parent == null || runCatching { Files.delete(now!!) }.isFailure) return; now = now?.parent }
    }

    suspend fun undo(run: Long, backups: TagBackups, progress: (Int, Int) -> Unit): List<RepairResult> = withContext(Dispatchers.IO) {
        val moves = backups.moved(run)
        val left = moves.toMutableList()
        val done = mutableListOf<RepairResult>()
        try {
            moves.forEachIndexed { at, move ->
                ensureActive()
                progress(at, moves.size)
                val from = Path.of(move.from)
                val to = Path.of(move.to)
                // Noted, but stopped before it went.
                if (!Files.exists(to) && Files.exists(from)) { left.remove(move); return@forEachIndexed }
                val trouble = one(to, from)
                if (trouble == null) { left.remove(move); closeEmpty(to.parent) }
                if (to.extension.lowercase() in DesktopLocalMusic.supportedExtensions)
                    done += if (trouble == null) RepairResult(to, Outcome.REPAIRED, "Back at $from", made = from) else RepairResult(to, Outcome.FAILED, trouble)
            }
        } finally {
            backups.doneMoving(run, left)
        }
        done
    }
}

/** Brio's own words for songs whose files moved: a song on this PC is known by its path, so its name changes too. */
internal class Relocation(places: Map<Path, Path>) {
    private val by = places.entries.associate { it.key.toString().lowercase() to it.value }

    fun id(id: String): String = if (!id.startsWith(LOCAL)) id else by[id.removePrefix(LOCAL).lowercase()]?.let { LOCAL + it } ?: id

    fun song(song: Song): Song {
        val to = song.localPath?.lowercase()?.let(by::get)
        val id = id(song.videoId)
        return if (to == null && id == song.videoId) song
        else song.copy(videoId = id, localPath = to?.toString() ?: song.localPath, localUri = to?.toUri()?.toString() ?: song.localUri)
    }

    fun songs(songs: List<Song>): List<Song> = songs.map(::song).let { if (it == songs) songs else it }

    private companion object { const val LOCAL = "local:" }
}
