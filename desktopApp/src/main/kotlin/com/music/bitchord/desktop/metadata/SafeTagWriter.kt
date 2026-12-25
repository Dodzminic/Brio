package com.music.bitchord.desktop.metadata

import java.io.RandomAccessFile
import java.nio.channels.FileChannel
import java.nio.file.AccessDeniedException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.FileSystemException
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.nio.file.attribute.BasicFileAttributeView
import java.nio.file.attribute.DosFileAttributeView
import java.util.concurrent.CancellationException

internal sealed interface WriteResult {
    data object Done : WriteResult
    /** Nothing in it needed changing. */
    data object Same : WriteResult
    class Failed(val reason: String, /** The drive itself is gone, so there is no use going on. */ val driveGone: Boolean = false) : WriteResult
}

/** A file's tags as they were before a change, and the mark of what that change left there. */
internal class KeptTags(val container: String, val bytes: ByteArray, val after: String)

internal fun sha256(bytes: ByteArray): String = java.security.MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

/**
 * Changes a music file's tags without ever putting its sound at risk. The new file is written whole
 * beside the old one, pushed out to the drive, read back and compared; only then does it take the
 * old one's place. Whatever goes wrong before that, the original has not been touched.
 */
internal class SafeTagWriter(
    /** Told of the old tags once the new file is proved good and before it takes the old one's place. If this fails, nothing is replaced. */
    private val keep: ((Path, KeptTags) -> Unit)? = null,
    /** Lets a test stop the work at a chosen moment, as a pulled-out drive would. */
    private val step: (Step, Path) -> Unit = { _, _ -> },
) {
    enum class Step { WRITING, WRITTEN, CHECKED, SET_ASIDE, SWAPPED }

    fun write(file: Path, change: TagChange, cancelled: () -> Boolean = { false }): WriteResult = safely(file) { part -> replace(file, part, change, cancelled) }

    /**
     * Puts back the tags [kept] holds, which makes the file what it was byte for byte. Refused when the
     * tags are no longer the ones that were written then: whoever changed them since would lose that.
     */
    fun restore(file: Path, kept: KeptTags, cancelled: () -> Boolean = { false }): WriteResult = safely(file) { part ->
        val format = AudioContainer.of(file).takeIf { it.name == kept.container }?.let(TagFormat::of) ?: return@safely WriteResult.Failed("The file is no longer the one that was changed")
        val now = RandomAccessFile(file.toFile(), "r").use(format::aside)
        if (now.contentEquals(kept.bytes)) return@safely WriteResult.Same
        if (sha256(now) != kept.after) return@safely WriteResult.Failed("Its tags were changed again after this. Undo the later change first")
        remake(file, part, kept.bytes.size.toLong(), format, cancelled, { source, out -> format.restore(source, kept.bytes, out) }) {
            if (RandomAccessFile(part.toFile(), "r").use(format::aside).contentEquals(kept.bytes)) null else "The old tags did not read back correctly, so the file was left as it was"
        }
    }

    private inline fun safely(file: Path, work: (Path) -> WriteResult): WriteResult {
        val part = file.resolveSibling(".${file.fileName}$PART")
        return try {
            if (!Files.isRegularFile(file)) throw NoSuchFileException(file.toString())
            if (Files.readAttributes(file, java.nio.file.attribute.DosFileAttributes::class.java).isReadOnly) return WriteResult.Failed("The file is marked read-only")
            work(part)
        } catch (stop: CancellationException) {
            throw stop
        } catch (failure: Throwable) {
            WriteResult.Failed(reason(failure, file), gone(file))
        } finally {
            runCatching { Files.deleteIfExists(part) }
        }
    }

    private fun replace(file: Path, part: Path, change: TagChange, cancelled: () -> Boolean): WriteResult {
        val container = AudioContainer.of(file)
        val format = TagFormat.of(container) ?: return WriteResult.Failed(container.limit ?: "Brio cannot write tags in this file")
        val before = read(file, format)
        val wanted = change.on(before.fields)
        if (wanted == before.fields && (change.cover == CoverChange.Keep || change.cover == CoverChange.Remove && before.pictures == 0 ||
                (change.cover as? CoverChange.Put)?.bytes?.contentEquals(before.cover) == true)
        ) return WriteResult.Same
        val old = if (keep == null) null else RandomAccessFile(file.toFile(), "r").use(format::aside)
        return remake(file, part, ((change.cover as? CoverChange.Put)?.bytes?.size ?: 0) * 2L, format, cancelled, { source, out -> format.write(source, change, out) }) {
            val after = read(part, format)
            val cover = when (val asked = change.cover) { CoverChange.Keep -> before.cover; CoverChange.Remove -> null; is CoverChange.Put -> asked.bytes }
            when {
                !says(wanted, after.fields) -> "The new tags did not read back correctly, so the file was left as it was"
                !after.cover.contentEquals(cover) -> "The artwork did not read back correctly, so the file was left as it was"
                else -> {
                    if (old != null) try {
                        keep!!(file, KeptTags(container.name, old, sha256(RandomAccessFile(part.toFile(), "r").use(format::aside))))
                    } catch (failure: Exception) {
                        return WriteResult.Failed("The old tags could not be backed up, so the file was left as it was: ${failure.message ?: failure.javaClass.simpleName}")
                    }
                    null
                }
            }
        }
    }

    /** Writes [file] anew, proves its sound is the same and that [trouble] finds none, and only then swaps it in. */
    private inline fun remake(
        file: Path, part: Path, more: Long, format: TagFormat, noinline cancelled: () -> Boolean,
        write: (RandomAccessFile, java.io.OutputStream) -> Unit, trouble: () -> String?,
    ): WriteResult {
        val size = Files.size(file)
        val room = Files.getFileStore(file).usableSpace
        val needed = size + more + SPARE
        if (room < needed) return WriteResult.Failed("There is not enough free space on the drive: ${needed / MB} MB is needed for a moment, ${room / MB} MB is free")

        val sound = AudioIdentity.payload(file, format)
        val identity = AudioIdentity.of(file, cancelled)
        val stamp = Files.getLastModifiedTime(file)
        step(Step.WRITING, part)
        Files.newOutputStream(part).buffered(1 shl 17).use { out ->
            RandomAccessFile(file.toFile(), "r").use { source ->
                write(source, object : java.io.FilterOutputStream(out) {
                    override fun write(bytes: ByteArray, from: Int, count: Int) {
                        if (cancelled()) throw CancellationException()
                        out.write(bytes, from, count)
                    }
                })
            }
        }
        // Out of Windows' memory and onto the drive, which matters most for one that can be pulled out.
        FileChannel.open(part, StandardOpenOption.WRITE).use { it.force(true) }
        step(Step.WRITTEN, part)

        if (AudioIdentity.payload(part, format) != sound || AudioIdentity.of(part, cancelled) != identity) return WriteResult.Failed("The sound could not be proved unchanged, so the file was left as it was")
        trouble()?.let { return WriteResult.Failed(it) }
        step(Step.CHECKED, part)
        if (cancelled()) throw CancellationException()
        // Something else changed it while this was going on: its change must not be lost.
        if (Files.size(file) != size || Files.getLastModifiedTime(file) != stamp) return WriteResult.Failed("Another program changed the file at the same moment")
        keepLooks(file, part)
        swap(file, part)
        return WriteResult.Done
    }

    /** The day it arrived is what "Date added" goes by, and a hidden file stays hidden. */
    private fun keepLooks(from: Path, to: Path) {
        runCatching {
            val times = Files.getFileAttributeView(from, BasicFileAttributeView::class.java).readAttributes()
            Files.getFileAttributeView(to, BasicFileAttributeView::class.java).setTimes(null, null, times.creationTime())
        }
        runCatching {
            val old = Files.getFileAttributeView(from, DosFileAttributeView::class.java).readAttributes()
            Files.getFileAttributeView(to, DosFileAttributeView::class.java).apply { setHidden(old.isHidden); setSystem(old.isSystem); setArchive(true) }
        }
    }

    private fun swap(file: Path, part: Path) {
        val created = runCatching { Files.getAttribute(file, "creationTime") }.getOrNull()
        val journalled = runCatching { Files.getFileStore(file).type() }.getOrNull().equals("NTFS", true)
        if (journalled) {
            try {
                Files.move(part, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
                step(Step.SWAPPED, file)
                // Windows gives a file that replaces another the old one's birthday only sometimes.
                created?.let { runCatching { Files.setAttribute(file, "creationTime", it) } }
                return
            } catch (_: AtomicMoveNotSupportedException) { }
        }
        // FAT and exFAT keep no journal: the original is set aside under a name [recover] knows.
        val aside = file.resolveSibling(".${file.fileName}$ASIDE")
        Files.deleteIfExists(aside)
        Files.move(file, aside)
        try {
            step(Step.SET_ASIDE, file)
            Files.move(part, file)
            step(Step.SWAPPED, file)
        } catch (failure: Throwable) {
            runCatching { if (!Files.exists(file)) Files.move(aside, file) }
            throw failure
        }
        Files.deleteIfExists(aside)
        created?.let { runCatching { Files.setAttribute(file, "creationTime", it) } }
    }

    private fun read(file: Path, format: TagFormat): FileTags = RandomAccessFile(file.toFile(), "r").use(format::read)

    /** Whether [now] says what was [asked]; some formats hold only the year of a date, or no total without a number. */
    private fun says(asked: TagFields, now: TagFields): Boolean = TagField.entries.all { field ->
        val want = asked[field]
        val got = now[field]
        when {
            want == got -> true
            field == TagField.TRACK_TOTAL && TagField.TRACK !in asked || field == TagField.DISC_TOTAL && TagField.DISC !in asked -> true
            field == TagField.DATE -> want != null && got != null && want.take(4) == got.take(4)
            field == TagField.GENRE -> want != null && got == Id3.genreName(want)
            else -> false
        }
    }

    private fun gone(file: Path) = file.toAbsolutePath().root?.let { !Files.exists(it) } == true

    private fun reason(failure: Throwable, file: Path): String = when {
        gone(file) -> "The drive was disconnected. The original file was not changed"
        failure is UnsupportedLayout -> "Left as it is: ${failure.message}"
        failure is NoSuchFileException -> "The file is no longer there"
        failure is AccessDeniedException -> "The file is in use or protected. Stop playing it, or check that you may change it"
        failure is FileSystemException && failure.reason.orEmpty().contains("being used", true) -> "The file is in use. Stop playing it and try again"
        failure is java.io.IOException && failure.message.orEmpty().let { "write protect" in it.lowercase() } -> "The drive is write-protected"
        else -> "It could not be changed: ${failure.message ?: failure.javaClass.simpleName}"
    }

    companion object {
        const val PART = ".brio-tags"
        const val ASIDE = ".brio-original"
        private const val SPARE = 1L * 1024 * 1024
        private const val MB = 1024 * 1024

        /**
         * Puts right what a pulled-out drive or a power cut left in [folder]: an original that was set
         * aside goes back to its name when nothing whole took its place, and half-written files go.
         * Only names Brio itself makes are looked at. Returns how many songs were put back.
         */
        fun recover(folder: Path): Int {
            var restored = 0
            runCatching {
                Files.newDirectoryStream(folder) { it.fileName.toString().let { name -> name.startsWith(".") && (name.endsWith(PART) || name.endsWith(ASIDE)) } }.use { it.toList() }.forEach { left ->
                    val name = left.fileName.toString()
                    // Something still being worked on is not a leftover.
                    if (System.currentTimeMillis() - Files.getLastModifiedTime(left).toMillis() < STILL_AT_WORK_MS && name.endsWith(PART)) return@forEach
                    if (name.endsWith(PART)) { runCatching { Files.deleteIfExists(left) }; return@forEach }
                    val file = folder.resolve(name.removePrefix(".").removeSuffix(ASIDE))
                    runCatching {
                        val whole = Files.isRegularFile(file) && runCatching { AudioIdentity.of(file).sameSound(AudioIdentity.of(left)) }.getOrDefault(false)
                        if (whole) Files.deleteIfExists(left)
                        else {
                            // What stands in its place is not whole; the original is.
                            AudioIdentity.of(left)
                            Files.move(left, file, StandardCopyOption.REPLACE_EXISTING)
                            restored++
                        }
                    }
                }
            }
            return restored
        }

        private const val STILL_AT_WORK_MS = 10 * 60_000L
    }
}
