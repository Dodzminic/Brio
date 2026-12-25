package com.music.bitchord.desktop.downloads

import com.music.bitchord.data.model.Song
import com.music.bitchord.desktop.DesktopLocalMusic
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes
import kotlin.io.path.extension
import kotlin.io.path.nameWithoutExtension
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** One file of the old folder and where its copy goes. */
internal class Bringing(val from: Path, val to: Path, val size: Long, /** Its copy is there already, from an earlier try. */ val there: Boolean, /** Something else has its name, so it gets a number. */ val renamed: Boolean) {
    val isSong get() = from.extension.lowercase() in DesktopLocalMusic.supportedExtensions
}

internal class MigrationPlan(val from: Path, val to: Path, val files: List<Bringing>, val free: Long?, /** Folders and files that could not be looked into. */ val unread: Int) {
    val songs get() = files.count { it.isSong }
    val bytes = files.sumOf { it.size }
    val toCopy = files.filterNot { it.there }
    val bytesToCopy = toCopy.sumOf { it.size }
    val renamed get() = toCopy.count { it.renamed }
    val fits get() = free == null || bytesToCopy < free
}

internal class MigrationResult(/** Songs by their old place, each now safely in its new one. */ val places: Map<Path, Path>, val copied: Int, val failed: List<Pair<Path, String>>)

/**
 * Copies the downloads of the old folder into the new one. The old folder is only ever read; what
 * was copied and proved stays noted, so stopping, at any moment and by any means, loses nothing and
 * the next try goes on from there.
 */
internal class Migration(private val library: DownloadLibrary, private val recycle: (Path) -> Boolean = SafeCopy::recycle) {

    suspend fun plan(from: Path, to: Path): MigrationPlan = withContext(Dispatchers.IO) {
        val found = mutableListOf<Pair<Path, Long>>()
        var unread = 0
        val context = currentCoroutineContext()
        Files.walkFileTree(from, object : SimpleFileVisitor<Path>() {
            override fun preVisitDirectory(dir: Path, attrs: BasicFileAttributes) = if (dir != from && to.startsWith(dir) || dir == to) FileVisitResult.SKIP_SUBTREE else FileVisitResult.CONTINUE
            override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                context.ensureActive()
                if (attrs.isRegularFile && attrs.size() > 0 && !file.fileName.toString().startsWith(".") && file.extension.lowercase().let { it in DesktopLocalMusic.supportedExtensions || it in COMPANIONS }) found += file to attrs.size()
                return FileVisitResult.CONTINUE
            }
            override fun visitFileFailed(file: Path, exc: java.io.IOException): FileVisitResult { unread++; return FileVisitResult.CONTINUE }
        })
        val taken = HashSet<String>()
        // A song and its lyrics or cue sheet share a name, and keep sharing it when it needs a number.
        val files = found.sortedBy { it.first.toString().lowercase() }.groupBy { it.first.resolveSibling(it.first.nameWithoutExtension).toString().lowercase() }.values.flatMap { group ->
            context.ensureActive()
            val wanted = group.map { (file, size) -> Triple(file, size, to.resolve(from.relativize(file).toString())) }
            val number = generateSequence(1) { it + 1 }.first { n ->
                wanted.all { (file, _, place) -> numbered(place, n).let { it.toString().lowercase() !in taken && (!Files.exists(it) || same(file, it)) } }
            }
            wanted.map { (file, size, place) -> numbered(place, number).let { taken += it.toString().lowercase(); Bringing(file, it, size, Files.exists(it), number > 1) } }
        }
        MigrationPlan(from, to, files, SafeCopy.free(to), unread)
    }

    private fun numbered(path: Path, number: Int) = if (number == 1) path else path.resolveSibling("${path.nameWithoutExtension} ($number).${path.extension}")

    private fun same(one: Path, other: Path) = runCatching { Files.size(one) == Files.size(other) && Files.mismatch(one, other) == -1L }.getOrDefault(false)

    /** Copies what [plan] lists. [brought] hears of songs in their new place, also when this is stopped halfway. */
    suspend fun run(plan: MigrationPlan, records: List<Song>, progress: (files: Int, bytes: Long) -> Unit, brought: suspend (Map<Path, Path>) -> Unit): MigrationResult = withContext(Dispatchers.IO) {
        library.seed(records)
        SafeCopy.needRoom(plan.to, plan.bytesToCopy)
        val places = LinkedHashMap<Path, Path>()
        val failed = mutableListOf<Pair<Path, String>>()
        var bytes = 0L
        var copied = 0
        try {
            plan.toCopy.map { it.to.parent }.distinct().forEach(SafeCopy::tidy)
            for (file in plan.files) {
                currentCoroutineContext().ensureActive()
                try {
                    val to = if (file.there) file.to else SafeCopy.put(file.from, file.to.parent, file.to.fileName.toString()) { done, _ -> progress(copied, bytes + done) }.path
                    if (!file.there) { copied++; bytes += file.size }
                    if (file.isSong) { note(file.from, to); places[file.from] = to }
                    progress(copied, bytes)
                } catch (stop: CancellationException) {
                    throw stop
                } catch (failure: Exception) {
                    failed += file.from to (failure.message ?: failure.javaClass.simpleName)
                    // No drive, no use trying every other song.
                    if (plan.to.root?.let(Files::exists) == false || plan.from.root?.let(Files::exists) == false) break
                }
            }
        } finally {
            withContext(kotlinx.coroutines.NonCancellable) { if (places.isNotEmpty()) brought(places) }
        }
        MigrationResult(places, copied, failed)
    }

    /** The new file takes over from the old one, which from here on is only a spare. */
    private fun note(from: Path, to: Path) {
        val old = library.at(from) ?: return library.put(SavedFile(from.toString(), "local:$from", from.nameWithoutExtension, "", spareOf = to.toString()))
        if (library.at(to) == null) library.put(old.copy(path = to.toString(), size = Files.size(to), modified = Files.getLastModifiedTime(to).toMillis()).let { if (old.size < 0) it.copy(size = -1, modified = -1) else it })
        library.put(old.copy(spareOf = to.toString()))
    }

    /** Files of the old folder whose copy is there and the same to the last byte. */
    suspend fun removable(plan: MigrationPlan): List<Bringing> = withContext(Dispatchers.IO) {
        plan.files.filter { currentCoroutineContext().ensureActive(); Files.isRegularFile(it.from) && same(it.from, it.to) }
    }

    /** Puts the old files in the Recycle Bin, each looked at once more just before. Gives back how many went. */
    suspend fun removeOld(files: List<Bringing>, progress: (Int) -> Unit): Int = withContext(Dispatchers.IO) {
        var gone = 0
        for (file in files) {
            currentCoroutineContext().ensureActive()
            if (same(file.from, file.to) && recycle(file.from) && !Files.exists(file.from)) { gone++; library.drop(file.from) }
            progress(gone)
        }
        gone
    }

    private companion object {
        /** What goes with songs: lyrics, cue sheets, covers and lists. */
        val COMPANIONS = setOf("lrc", "cue", "jpg", "jpeg", "png", "m3u", "m3u8")
    }
}
