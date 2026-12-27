package com.music.bitchord.desktop.transfer

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.music.bitchord.data.model.Song
import com.music.bitchord.desktop.DesktopLocalMusic
import com.music.bitchord.desktop.downloads.SafeCopy
import com.music.bitchord.desktop.metadata.Organiser
import java.io.IOException
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import kotlin.io.path.extension
import kotlin.io.path.nameWithoutExtension
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** How the folders on the device are laid out. File names are never changed but where one could not be written. */
internal enum class TransferLayout { ORIGINAL, ARTIST_ALBUM, ALBUM_ARTIST_ALBUM }

/** What to do about a file that has the name already. */
internal enum class IfThere { SKIP, KEEP_BOTH, REPLACE }

/** One file to copy, and its place under the folder it goes to. */
internal class Sending(val from: Path, val size: Long, val place: Path, /** A file has that name already. */ val there: Boolean)

internal class LeftOut(val name: String, val why: String)

internal class TransferPlan(val to: Path, val files: List<Sending>, val left: List<LeftOut>, val free: Long?) {
    val there = files.count { it.there }

    /** What [choice] would really copy. */
    fun sent(choice: IfThere) = if (choice == IfThere.SKIP) files.filterNot { it.there } else files
    fun bytes(choice: IfThere) = sent(choice).sumOf { it.size }
    fun fits(choice: IfThere) = free == null || bytes(choice) < free
}

/** A copy as it goes, and what came of it. */
@Stable
internal class TransferRun(val plan: TransferPlan, val choice: IfThere) {
    val total = plan.bytes(choice)
    val count = plan.sent(choice).size
    var file by mutableStateOf("")
    var done by mutableStateOf(0)
    var bytes by mutableStateOf(0L)
    var elapsedMs by mutableStateOf(0L)
    var over by mutableStateOf(false)
    var stopped = false
    /** Every copy was compared with what the drive itself gave back. */
    var fromDrive = true
    val copied = mutableListOf<Path>()
    val skipped = mutableListOf<LeftOut>()
    val failed = mutableListOf<LeftOut>()

    val perSecond: Long? get() = if (elapsedMs < 1_500 || bytes == 0L) null else bytes * 1000 / elapsedMs
    /** Only once there is enough behind it to go by. */
    val secondsLeft: Long? get() = perSecond?.takeIf { elapsedMs >= 3_000 && it > 0 }?.let { (total - bytes).coerceAtLeast(0) / it }
}

/**
 * Copies music files from this PC to a folder, on a player, a card, a stick or anywhere. Files are only
 * ever read here; nothing is converted, moved or deleted, and only a file the listener said may be
 * replaced is, by a copy already proved the same as its original.
 */
internal class DeviceTransfer(
    private val roots: () -> List<Path> = DesktopLocalMusic::roots,
    /** A file Brio fetched from a service. It is not the listener's to hand on. */
    private val fetched: (Song) -> Boolean = { false },
    private val inCloud: (Path) -> Boolean = DesktopLocalMusic::isOnlyInCloud,
    private val connected: (Path) -> Boolean = { it.toAbsolutePath().root?.let(Files::exists) != false },
    /** FAT32, the usual card in a player, takes no file of 4 GB or more. */
    private val fat32: (Path) -> Boolean = { Files.getFileStore(it).type().uppercase().startsWith("FAT") },
) {
    suspend fun plan(songs: List<Song>, to: Path, layout: TransferLayout): TransferPlan = withContext(Dispatchers.IO) {
        val places = roots()
        val left = mutableListOf<LeftOut>()
        val fat = runCatching { fat32(generateSequence(to.toAbsolutePath()) { it.parent }.first(Files::exists)) }.getOrDefault(false)
        val taken = HashSet<String>()
        // A cue sheet makes many songs of one file; it goes once.
        val files = songs.distinctBy { it.localPath?.lowercase() ?: it.videoId }.mapNotNull { song ->
            currentCoroutineContext().ensureActive()
            val from = song.localPath?.let { runCatching { Path.of(it) }.getOrNull() }
            val name = from?.fileName?.toString() ?: song.title
            fun no(why: String): Sending? { left += LeftOut(name, why); return null }
            when {
                fetched(song) -> no("Brio downloaded it from a streaming service. Only your own files are copied")
                from == null -> no("It is not a file on this PC")
                !Files.isRegularFile(from) -> no("The file cannot be reached right now")
                inCloud(from) -> no("It is only in the cloud, not on this PC")
                else -> {
                    val size = runCatching { Files.size(from) }.getOrNull() ?: return@mapNotNull no("The file cannot be read")
                    val wanted = place(song, from, layout, places)
                    // Two of the lot never end up on one another.
                    val place = generateSequence(1) { it + 1 }.map { numbered(wanted, it) }.first { taken.add(it.toString().lowercase()) }
                    val target = to.resolve(place)
                    when {
                        !within(target, to) -> no("Its name cannot be used there")
                        target.toString().length > MOST_PATH -> no("Its name and folders are too long for that place")
                        fat && size >= FAT_MOST -> no("It is over 4 GB, more than a FAT32 drive takes")
                        else -> Sending(from, size, place, Files.exists(target, LinkOption.NOFOLLOW_LINKS))
                    }
                }
            }
        }
        TransferPlan(to, files, left, SafeCopy.free(to))
    }

    /** Copies what [run]'s plan lists and notes in it what happened, also when it is stopped halfway. */
    suspend fun run(run: TransferRun, clock: () -> Long = System::currentTimeMillis) = withContext(Dispatchers.IO) {
        val to = run.plan.to
        val began = clock()
        val made = LinkedHashSet<Path>()
        val library = roots().mapNotNull { runCatching { it.toRealPath() }.getOrNull() }
        val tidied = HashSet<Path>()
        val waiting = ArrayDeque(run.plan.files)
        var before = 0L
        try {
            while (waiting.isNotEmpty()) {
                currentCoroutineContext().ensureActive()
                val one = waiting.first()
                val target = to.resolve(one.place)
                val name = one.place.fileName.toString()
                fun skip(why: String) { run.skipped += LeftOut(name, why) }
                try {
                    val there = Files.exists(target, LinkOption.NOFOLLOW_LINKS)
                    if (there && run.choice == IfThere.SKIP) skip("A file with that name is there already")
                    else if (there && runCatching { Files.isSameFile(one.from, target) }.getOrDefault(false)) skip("It is the very same file")
                    else if (there && run.choice == IfThere.REPLACE && library.any { root -> runCatching { target.toRealPath().startsWith(root) }.getOrDefault(true) }) skip("The file there is in your music library, which is never written over")
                    else if (there && run.choice == IfThere.REPLACE && !Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS)) throw IOException("Something that is not a file has that name")
                    else {
                        run.file = name
                        generateSequence(target.parent) { it.parent }.takeWhile { !Files.exists(it) }.forEach(made::add)
                        SafeCopy.makeFolder(target.parent)
                        // A link on the device may not lead the copy somewhere else.
                        if (!target.parent.toRealPath().startsWith(to.toRealPath())) throw IOException("That folder leads outside the one you chose")
                        if (tidied.add(target.parent)) SafeCopy.tidy(target.parent)
                        val placed = SafeCopy.put(one.from, target.parent, name, onDrive = true, replace = there && run.choice == IfThere.REPLACE) { done, _ ->
                            run.bytes = before + done
                            run.elapsedMs = clock() - began
                        }
                        if (!placed.fromDrive) run.fromDrive = false
                        run.copied.add(placed.path)
                        before += one.size
                    }
                } catch (failure: IOException) {
                    if (!connected(to)) {
                        waiting.forEach { run.failed += LeftOut(it.place.fileName.toString(), "The device was disconnected") }
                        return@withContext
                    }
                    run.failed += LeftOut(name, failure.message ?: "It could not be copied")
                    before += one.size
                } catch (failure: SecurityException) {
                    run.failed += LeftOut(name, "Brio may not write there")
                    before += one.size
                }
                waiting.removeFirst()
                run.done = run.copied.size + run.failed.size
                run.bytes = before
                run.elapsedMs = clock() - began
            }
        } catch (stop: CancellationException) {
            run.stopped = true
            throw stop
        } finally {
            // Folders made here that got nothing in the end. One with anything in it refuses to go.
            made.sortedByDescending { it.nameCount }.forEach { runCatching { Files.delete(it) } }
            run.over = true
        }
    }

    private fun place(song: Song, from: Path, layout: TransferLayout, roots: List<Path>): Path {
        val file = Path.of(fit(from.nameWithoutExtension, from.extension))
        if (layout == TransferLayout.ORIGINAL) {
            val root = roots.filter { from.startsWith(it) && it != from }.maxByOrNull { it.nameCount }
            val folders = if (root != null) root.relativize(from).parent else from.parent?.fileName
            return folders?.map { fit(it.toString()) }?.fold(null as Path?) { path, part -> path?.resolve(part) ?: Path.of(part) }?.resolve(file) ?: file
        }
        val artist = song.artist.takeIf { it.isNotBlank() && it != "On This Computer" }
        val by = if (layout == TransferLayout.ALBUM_ARTIST_ALBUM) DesktopLocalMusic.albumArtist(song) ?: artist else artist
        return Path.of(Organiser.folderName(by.orEmpty()).ifEmpty { "Unknown Artist" }, Organiser.folderName(song.albumName.orEmpty()).ifEmpty { "Unknown Album" }).resolve(file)
    }

    /** A name as it is, or made one that Windows' and a player's file systems take. */
    private fun fit(name: String, ending: String = ""): String {
        val whole = if (ending.isEmpty()) name else "$name.$ending"
        // A name Windows keeps for itself, such as "con", comes back longer.
        if (whole.none { it in ILLEGAL || it.isISOControl() } && !whole.endsWith('.') && !whole.endsWith(' ') && Organiser.folderName(whole).let { it.length <= whole.length }) return whole
        val safe = Organiser.folderName(name).ifEmpty { "Song" }
        return if (ending.isEmpty()) safe else "$safe.$ending"
    }

    private fun numbered(path: Path, number: Int) = if (number == 1) path else path.resolveSibling("${path.nameWithoutExtension} ($number).${path.extension}")

    internal companion object {
        private const val ILLEGAL = "<>:\"/\\|?*"
        private const val MOST_PATH = 250
        private const val FAT_MOST = (4L shl 30) - 1

        fun within(target: Path, folder: Path) = target.toAbsolutePath().normalize().let { it.startsWith(folder.toAbsolutePath().normalize()) && it != folder.toAbsolutePath().normalize() }
    }
}
