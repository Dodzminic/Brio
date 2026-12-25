package com.music.bitchord.desktop.metadata

import com.music.bitchord.desktop.DesktopTrackLog
import com.sun.jna.platform.win32.Kernel32
import com.sun.jna.platform.win32.WinBase
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.util.concurrent.ConcurrentHashMap
import kotlin.io.path.nameWithoutExtension
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

internal enum class Outcome(val label: String) { REPAIRED("Repaired"), SKIPPED("Skipped"), FAILED("Failed") }

/** What became of one file. */
internal class RepairResult(
    val path: Path,
    val outcome: Outcome,
    val note: String,
    val fields: Map<TagField, String> = emptyMap(),
    val coverChanged: Boolean = false,
    /** The .ogg made beside a WebM. */
    val made: Path? = null,
) {
    /** The file that now holds the song. */
    val holds: Path get() = made ?: path
}

/** Carries out what was approved. Each file is finished or untouched, whenever it is stopped. */
internal class RepairRunner(
    private val options: RepairOptions,
    private val catalogue: MusicCatalogue,
    private val writer: SafeTagWriter = SafeTagWriter(),
) {
    private val goneDrives = ConcurrentHashMap.newKeySet<Path>()

    suspend fun run(work: List<Proposal>, starting: (Path) -> Unit = {}, finished: (RepairResult) -> Unit = {}): List<RepairResult> = withContext(Dispatchers.IO) {
        val waiting = java.util.concurrent.ConcurrentLinkedQueue(work)
        val lanes = if (work.any { !fixedDrive(it.file.path) }) 1 else LANES
        val covers = ConcurrentHashMap<Path, ByteArray>()
        val results = coroutineScope {
            (1..lanes).map {
                async {
                    val mine = mutableListOf<RepairResult>()
                    while (isActive) {
                        val next = waiting.poll() ?: break
                        starting(next.file.path)
                        val result = one(next, covers)
                        mine += result
                        finished(result)
                    }
                    mine
                }
            }.awaitAll().flatten()
        }
        if (options.folderArt) results.filter { it.outcome == Outcome.REPAIRED }.mapNotNull { it.holds.parent }.distinct().forEach { exportCover(it) }
        results
    }

    private suspend fun one(job: Proposal, covers: ConcurrentHashMap<Path, ByteArray>): RepairResult {
        val path = job.file.path
        fun result(outcome: Outcome, note: String) = RepairResult(path, outcome, note)
        if (path.root in goneDrives) return result(Outcome.FAILED, "The drive was disconnected. The original file was not changed")
        val webm = job.file.container == AudioContainer.WEBM && options.convertWebm
        if (job.file.limit != null && !webm) return result(Outcome.SKIPPED, job.file.limit)
        if (!job.hasWork && !webm) return result(Outcome.SKIPPED, if (job.asks) "Needs your choice" else "Nothing was found to add")
        val changes = job.changes(options.preserve)
        val plan = if (null in job.left) null else job.cover ?: job.chosen?.coverUrl?.takeIf { options.embedCover && job.file.wantsArtwork && options.network != RepairNetwork.CACHE_ONLY }
            ?.let { RepairPlanner.coverAt(it, Origin.PICKED, options, catalogue) }
        val context = currentCoroutineContext()
        return try {
            val cover = plan?.load?.invoke()?.let(options.profile::prepare)
            val change = TagChange(changes.mapValues { it.value.first }, cover?.let(CoverChange::Put) ?: CoverChange.Keep)
            val lost = plan != null && cover == null
            if (change.isEmpty && !webm) return result(if (lost) Outcome.FAILED else Outcome.SKIPPED, if (lost) "The artwork could not be fetched" else "Nothing was found to add")
            val target = if (webm) oggBeside(path) ?: return result(Outcome.SKIPPED, "There is already an Ogg copy beside it") else path
            if (webm) {
                val part = target.resolveSibling(".${target.fileName}${SafeTagWriter.PART}")
                try {
                    if (!opusToOgg(path, part)) return result(Outcome.SKIPPED, "It does not hold Opus sound, so it cannot become an Ogg file")
                    // The copy has none of the WebM's own tags yet.
                    val all = TagChange(job.file.fields + change.fields, change.cover)
                    (if (all.isEmpty) WriteResult.Same else SafeTagWriter().write(part, all) { !context.isActive }).let { if (it is WriteResult.Failed) return result(Outcome.FAILED, it.reason) }
                    Files.move(part, target)
                } finally {
                    runCatching { Files.deleteIfExists(part) }
                }
                return RepairResult(path, Outcome.REPAIRED, "Made ${target.fileName} beside it. The WebM was left as it was", change.fields.mapValues { it.value!! }, cover != null, target)
            }
            when (val written = writer.write(path, change) { !context.isActive }) {
                WriteResult.Done -> RepairResult(path, Outcome.REPAIRED, describe(changes.keys, cover != null, lost), changes.mapValues { it.value.first }, cover != null)
                WriteResult.Same -> result(Outcome.SKIPPED, "Nothing needed changing")
                is WriteResult.Failed -> {
                    if (written.driveGone) path.root?.let(goneDrives::add)
                    result(Outcome.FAILED, written.reason)
                }
            }
        } catch (stop: CancellationException) {
            throw stop
        } catch (failure: Throwable) {
            DesktopTrackLog.log("metadata: ${path.fileName}: ${failure.javaClass.simpleName}: ${failure.message}")
            result(Outcome.FAILED, "It could not be changed: ${failure.message ?: failure.javaClass.simpleName}")
        }
    }

    private fun describe(fields: Set<TagField>, cover: Boolean, lost: Boolean): String {
        val parts = listOfNotNull("artwork".takeIf { cover }) + fields.map { it.label.lowercase() }
        return "Added " + parts.joinToString(", ") + if (lost) ". The artwork could not be fetched" else ""
    }

    private fun oggBeside(webm: Path): Path? = webm.resolveSibling("${webm.nameWithoutExtension}.ogg").takeUnless(Files::exists)

    companion object {
        private const val LANES = 2
        private val PICTURES = listOf("cover.jpg", "folder.jpg", "cover.png", "folder.png", "front.jpg", "albumart.jpg")

        /** A stick or a card is written one file at a time: two at once only make it slower. */
        fun fixedDrive(path: Path): Boolean = runCatching { Kernel32.INSTANCE.GetDriveType(path.toAbsolutePath().root.toString()) == WinBase.DRIVE_FIXED }.getOrDefault(true)

        /**
         * Puts the album's cover beside its songs as cover.jpg, for units that look there. Only where
         * every song says it is of one and the same album, and never over a picture that is there.
         */
        fun exportCover(folder: Path): Boolean = runCatching {
            if (PICTURES.any { Files.exists(folder.resolve(it)) }) return false
            val files = Files.list(folder).use { all -> all.filter { Files.isRegularFile(it) && it.fileName.toString().substringAfterLast('.').lowercase() in com.music.bitchord.desktop.DesktopLocalMusic.supportedExtensions }.toList() }
            val tags = files.map { file -> TagFormat.of(AudioContainer.of(file))?.let { format -> java.io.RandomAccessFile(file.toFile(), "r").use(format::read) } ?: return false }
            val albums = tags.map { it.fields[TagField.ALBUM]?.let(::albumKey) to (it.fields[TagField.ALBUM_ARTIST] ?: it.fields[TagField.ARTIST])?.lowercase() }.distinct()
            if (albums.size != 1 || albums.single().first.isNullOrEmpty()) return false
            val cover = tags.firstNotNullOfOrNull { it.cover?.takeIf(::readable) }?.let(ArtworkProfile.COMPATIBLE::prepare) ?: return false
            Files.write(folder.resolve("cover.jpg"), cover, StandardOpenOption.CREATE_NEW)
            true
        }.getOrDefault(false)
    }
}
