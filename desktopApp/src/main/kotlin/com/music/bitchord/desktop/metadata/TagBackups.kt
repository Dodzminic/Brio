package com.music.bitchord.desktop.metadata

import com.music.bitchord.desktop.workspace.JsonLines
import java.io.DataInputStream
import java.io.DataOutputStream
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** One file given another name or place. */
@Serializable
internal data class Moved(val from: String, val to: String)

/**
 * What files' tags were before Brio changed them, a folder for each go at them, on this computer only.
 * Each is written before its music file is touched, so whatever stops the work, what was done can be undone.
 */
internal class TagBackups(private val home: Path? = JsonLines.place("metadata-backups")) {
    class Kept(val copy: Path, val song: Path, val tags: KeptTags)

    private fun folder(run: Long): Path? = home?.resolve(run.toString())

    /** What a [SafeTagWriter] is given to back up with; null where nothing can be kept. */
    fun keeper(run: Long): ((Path, KeptTags) -> Unit)? = folder(run)?.let { folder ->
        { song, tags ->
            Files.createDirectories(folder)
            val copy = folder.resolve(nameFor(song))
            DataOutputStream(GZIPOutputStream(Files.newOutputStream(copy)).buffered()).use { out ->
                out.writeUTF(song.toString()); out.writeUTF(tags.container); out.writeUTF(tags.after)
                out.writeInt(tags.bytes.size); out.write(tags.bytes)
            }
            FileChannel.open(copy, StandardOpenOption.WRITE).use { it.force(true) }
        }
    }

    private fun nameFor(song: Path) = sha256(song.toString().lowercase().toByteArray()).take(24) + COPY

    /** The goes at files that can still be undone, newest first. */
    fun runs(): List<Long> = list(home).mapNotNull { it.fileName.toString().toLongOrNull() }.sortedDescending()

    private fun list(folder: Path?): List<Path> = runCatching { folder?.takeIf(Files::isDirectory)?.let { dir -> Files.list(dir).use { it.toList() } } }.getOrNull().orEmpty()

    fun copies(run: Long): List<Path> = list(folder(run)).filter { it.fileName.toString().endsWith(COPY) }

    fun read(copy: Path): Kept = DataInputStream(GZIPInputStream(Files.newInputStream(copy)).buffered()).use { from ->
        val song = Path.of(from.readUTF())
        val container = from.readUTF()
        val after = from.readUTF()
        Kept(copy, song, KeptTags(container, ByteArray(small(from.readInt().toLong())).also(from::readFully), after))
    }

    /** Noted before the file is moved, so one that was not is told by still being where it was. */
    fun noteMove(run: Long, move: Moved) {
        val folder = Files.createDirectories(folder(run) ?: return)
        FileChannel.open(folder.resolve(MOVES), StandardOpenOption.CREATE, StandardOpenOption.APPEND).use {
            it.write(java.nio.ByteBuffer.wrap((Json.encodeToString(Moved.serializer(), move) + "\n").toByteArray()))
            it.force(true)
        }
    }

    /** Newest first, the order to undo them in. */
    fun moved(run: Long): List<Moved> = runCatching { folder(run)?.resolve(MOVES)?.takeIf(Files::isRegularFile)?.let(Files::readAllLines) }.getOrNull().orEmpty()
        .mapNotNull { line -> runCatching { Json.decodeFromString(Moved.serializer(), line) }.getOrNull() }.asReversed()

    /** Forgets what has been put back, and the folder with the last of it. */
    fun done(run: Long, copy: Path) { runCatching { Files.deleteIfExists(copy) }; closeEmpty(run) }

    fun doneMoving(run: Long, left: List<Moved>) {
        folder(run)?.resolve(MOVES)?.let { file -> runCatching { if (left.isEmpty()) Files.deleteIfExists(file) else Files.write(file, left.asReversed().map { Json.encodeToString(Moved.serializer(), it) }) } }
        closeEmpty(run)
    }

    private fun closeEmpty(run: Long) { runCatching { folder(run)?.takeIf { list(it).isEmpty() }?.let(Files::deleteIfExists) } }

    fun drop(run: Long) { val folder = folder(run) ?: return; list(folder).forEach { runCatching { Files.deleteIfExists(it) } }; closeEmpty(run) }

    fun clear() = runs().forEach(::drop)

    fun bytes(run: Long): Long = list(folder(run)).sumOf { runCatching { Files.size(it) }.getOrDefault(0L) }

    /** Lets the oldest go once they take more than [most] together; the newest always stays. */
    fun trim(most: Long = MOST_BYTES) {
        var sum = 0L
        runs().forEachIndexed { at, run -> sum += bytes(run); if (at > 0 && sum > most) drop(run) }
    }

    companion object {
        private const val COPY = ".tags"
        private const val MOVES = "moves.jsonl"
        const val MOST_BYTES = 1L shl 30
    }
}
