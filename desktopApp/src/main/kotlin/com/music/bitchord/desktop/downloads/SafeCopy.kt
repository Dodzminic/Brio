package com.music.bitchord.desktop.downloads

import java.io.IOException
import java.nio.channels.FileChannel
import java.nio.file.AccessDeniedException
import java.nio.file.FileAlreadyExistsException
import java.nio.file.FileSystemException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import kotlin.io.path.extension
import kotlin.io.path.nameWithoutExtension
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Puts a file somewhere else without ever showing half of it or writing over anything. */
internal object SafeCopy {
    const val PART = ".brio-copy"
    private const val SPARE = 16L shl 20
    private const val LEFT_BEHIND_MS = 10 * 60_000L
    private val busy = ConcurrentHashMap<String, Mutex>()

    class Placed(val path: Path, /** The same file under a second name, taking no more space. */ val linked: Boolean)

    /** Space that can still be used where [folder] is or would be, or null when it cannot be told. */
    fun free(folder: Path): Long? = runCatching { Files.getFileStore(generateSequence(folder.toAbsolutePath()) { it.parent }.first(Files::exists)).usableSpace }.getOrNull()

    /** Whether the drive [folder] is on can give one file two names. */
    fun canLink(folder: Path): Boolean = runCatching { Files.getFileStore(generateSequence(folder.toAbsolutePath()) { it.parent }.first(Files::exists)).type().uppercase() in setOf("NTFS", "REFS") }.getOrDefault(false)

    fun needRoom(folder: Path, bytes: Long) {
        val free = free(folder) ?: return
        if (free < bytes + SPARE) throw IOException("There is not enough free space: ${mb(bytes)} is needed and ${mb(free)} is free")
    }

    private fun mb(bytes: Long) = "${(bytes + (1 shl 20) - 1) shr 20} MB"

    fun makeFolder(folder: Path) {
        if (folder.toAbsolutePath().root?.let(Files::exists) == false) throw IOException("The drive is not connected")
        try {
            Files.createDirectories(folder)
        } catch (failure: AccessDeniedException) {
            throw IOException("Brio may not write in $folder")
        }
    }

    /** [folder]/[name], or that name with a number when something already has it. */
    fun names(folder: Path, name: String): Sequence<Path> = generateSequence(1) { it + 1 }.map { number ->
        val plain = folder.resolve(name)
        if (number == 1) plain else plain.resolveSibling("${plain.nameWithoutExtension} ($number).${plain.extension}")
    }

    /** Gives [part] the first free one of its names. Another file is never replaced, not even one that arrives this instant. */
    fun settle(part: Path, folder: Path, name: String): Path {
        for (to in names(folder, name)) try {
            return Files.move(part, to)
        } catch (_: FileAlreadyExistsException) { }
        error("unreachable")
    }

    /** Copies [from] into [folder] as [name]; with [link], as a second name for the same file where the drive can do that. */
    suspend fun put(from: Path, folder: Path, name: String, link: Boolean = false, progress: (Long, Long) -> Unit = { _, _ -> }): Placed {
        makeFolder(folder)
        if (link) linked(from, folder, name)?.let { return Placed(it, true) }
        val part = folder.resolve(".$name$PART")
        return busy.computeIfAbsent(part.toString().lowercase()) { Mutex() }.withLock {
            val size = Files.size(from)
            val stamp = Files.getLastModifiedTime(from)
            needRoom(folder, size)
            try {
                val sum = MessageDigest.getInstance("SHA-256")
                val buffer = ByteArray(1 shl 18)
                Files.newOutputStream(part).use { out ->
                    Files.newInputStream(from).use { source ->
                        var done = 0L
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = source.read(buffer)
                            if (read < 0) break
                            out.write(buffer, 0, read)
                            sum.update(buffer, 0, read)
                            done += read
                            progress(done, size)
                        }
                    }
                }
                FileChannel.open(part, StandardOpenOption.WRITE).use { it.force(true) }
                val back = MessageDigest.getInstance("SHA-256")
                Files.newInputStream(part).use { copy ->
                    while (true) { currentCoroutineContext().ensureActive(); val read = copy.read(buffer); if (read < 0) break; back.update(buffer, 0, read) }
                }
                if (Files.size(part) != size || !sum.digest().contentEquals(back.digest())) throw IOException("The copy did not come out the same, so it was not kept")
                if (Files.size(from) != size || Files.getLastModifiedTime(from) != stamp) throw IOException("The song changed while it was being copied")
                Files.setLastModifiedTime(part, stamp)
                Placed(settle(part, folder, name), false)
            } catch (failure: FileSystemException) {
                throw plain(failure, folder)
            } finally {
                runCatching { Files.deleteIfExists(part) }
            }
        }
    }

    private fun linked(from: Path, folder: Path, name: String): Path? {
        for (to in names(folder, name)) try {
            return Files.createLink(to, from)
        } catch (_: FileAlreadyExistsException) {
            continue
        } catch (_: UnsupportedOperationException) {
            return null
        } catch (_: IOException) {
            // Another drive, or one whose format has no such thing: it is copied instead.
            return null
        }
        return null
    }

    private fun plain(failure: FileSystemException, folder: Path): IOException = when {
        folder.toAbsolutePath().root?.let(Files::exists) == false -> IOException("The drive was disconnected")
        failure is AccessDeniedException -> IOException("Brio may not write in $folder")
        else -> failure
    }

    /** Half copies a power cut left in [folder]. Only names made here are looked at. */
    fun tidy(folder: Path) {
        runCatching {
            Files.newDirectoryStream(folder) { it.fileName.toString().let { name -> name.startsWith(".") && name.endsWith(PART) } }.use { it.toList() }
                .filter { System.currentTimeMillis() - Files.getLastModifiedTime(it).toMillis() > LEFT_BEHIND_MS }.forEach { runCatching { Files.delete(it) } }
        }
    }

    /** Into the Recycle Bin, from which it can be put back. */
    fun recycle(path: Path): Boolean = runCatching {
        val desktop = java.awt.Desktop.getDesktop()
        desktop.isSupported(java.awt.Desktop.Action.MOVE_TO_TRASH) && desktop.moveToTrash(path.toFile())
    }.getOrDefault(false)
}
