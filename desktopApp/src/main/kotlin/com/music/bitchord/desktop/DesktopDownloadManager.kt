package com.music.bitchord.desktop

import com.music.bitchord.data.model.Song
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Job
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption

/** Downloads resolved audio into the user's own BitChord folder. */
object DesktopDownloadManager {
    private val activeJobs = ConcurrentHashMap<String, Job>()

    /** One transfer to a file at a time: a stalled one may still be letting go when it is asked for again. */
    private val writing = ConcurrentHashMap<String, Mutex>()

    /** Transfers fetched in pieces and joined, which start again instead of carrying on. */
    internal val segmented: MutableSet<String> = ConcurrentHashMap.newKeySet()

    internal const val KEY_FOLDER = "download_folder"

    val defaultFolder: Path get() = Path.of(System.getProperty("user.home"), "Music", "ReChord")

    /** Where new downloads go. Songs saved before it was changed stay, and play, where they are. */
    fun folder(): Path = DesktopPersistence().string(KEY_FOLDER).takeIf(String::isNotBlank)
        ?.let { runCatching { Path.of(it) }.getOrNull() } ?: defaultFolder

    /** Null goes back to the usual place. False, changing nothing, when Brio cannot write there. */
    fun setFolder(path: Path?): Boolean {
        if (path != null) {
            val writable = runCatching {
                Files.createDirectories(path)
                Files.delete(Files.createTempFile(path, ".brio", ".part"))
            }.isSuccess
            if (!writable) return false
        }
        DesktopPersistence().saveString(KEY_FOLDER, path?.toAbsolutePath()?.normalize()?.takeIf { it != defaultFolder }?.toString().orEmpty())
        return true
    }

    /** Keeps an interrupted transfer in place and resumes it when the user tries again. */
    suspend fun download(
        song: Song,
        quality: String = DesktopPersistence().string("download_quality", "LOSSLESS"),
        onProgress: (downloaded: Long, total: Long?) -> Unit = { _, _ -> },
    ): Result<Song> {
        val job = currentCoroutineContext()[Job]
        if (job != null) activeJobs[song.videoId] = job
        return try {
            require(song.localPath == null) { "This track is already local" }
            val stream = DesktopMusicSources.resolve(song, quality, forDownload = true).getOrThrow()
            val directory = folder()
            Files.createDirectories(directory)
            val safeName = fileName(song)
            // A manifest is an index of the audio, not the audio: fetched as a file it saved a few
            // KB of XML as `.flac`. Its segments are fMP4, so it can only become FLAC or M4A.
            val manifest = DesktopManifestDownload.isManifest(stream)
            val extension = stream.format.fileExtension().let { if (manifest && it != "flac") "m4a" else it }
            val target = directory.resolve("$safeName.$extension")
            val temporary = directory.resolve(".$safeName.$extension.part")
            if (manifest) segmented += song.videoId
            writing.computeIfAbsent(temporary.toString().lowercase()) { Mutex() }.withLock {
            // A WebM is finished as an Ogg file, so that is how an earlier one would be found.
            listOf(target, directory.resolve("$safeName.ogg")).take(if (extension == "webm") 2 else 1)
                .firstOrNull { Files.isRegularFile(it) && Files.size(it) > 0L }
                ?.let { return Result.success(song.savedAt(it)) }

            if (manifest) {
                // Segments are fetched and joined whole, so there is no partial file to resume.
                Files.deleteIfExists(temporary)
                Files.newOutputStream(temporary).buffered().use { output ->
                    DesktopManifestDownload.save(
                        stream,
                        extension,
                        output,
                        tempDir = java.io.File(System.getProperty("java.io.tmpdir")),
                        userAgent = DOWNLOAD_USER_AGENT,
                    ) { done, total -> onProgress(done, total) }
                }
                check(Files.size(temporary) > 0L) { "Download failed: nothing was sent" }
                return Result.success(song.savedAt(complete(temporary, target, extension, song)))
            }

            // The whole length is noted beside the part file. Bytes from another copy of the song would
            // make a broken one, so it carries on only when the source still has that same length.
            val lengthNote = directory.resolve(".$safeName.$extension.part.size")
            val expected = runCatching { Files.readString(lengthNote).trim().toLong() }.getOrNull()
            var existing = if (expected != null && Files.isRegularFile(temporary)) Files.size(temporary) else 0L
            if (expected != null && existing >= expected) existing = 0L
            fun ask(from: Long) = DesktopDownloadHttp.client.newCall(
                DesktopDownloadHttp.request(stream.url, DOWNLOAD_USER_AGENT, stream.headers, rangeFrom = from.takeIf { it > 0L }),
            ).execute()
            var answer = ask(existing)
            if (existing > 0L && answer.code != 200 && answer.totalLength(existing) != expected) {
                answer.close()
                existing = 0L
                answer = ask(0L)
            }
            var whole: Long? = null
            answer.use { response ->
                check(response.isSuccessful) { "Download failed (HTTP ${response.code})" }
                val body = response.body
                val append = existing > 0L && response.code == HTTP_PARTIAL
                val offset = if (append) existing else 0L
                val total = response.totalLength(offset)
                whole = total
                if (!append && existing > 0L) Files.deleteIfExists(temporary)
                if (total != null) Files.writeString(lengthNote, total.toString()) else Files.deleteIfExists(lengthNote)
                Files.newOutputStream(
                    temporary,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.WRITE,
                    if (append) StandardOpenOption.APPEND else StandardOpenOption.TRUNCATE_EXISTING,
                ).use { output ->
                    body.byteStream().use { input ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        var downloaded = offset
                        onProgress(downloaded, total)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            if (read == 0) continue
                            output.write(buffer, 0, read)
                            downloaded += read
                            onProgress(downloaded, total)
                        }
                    }
                }
            }
            check(Files.size(temporary) > 0L) { "Download failed: nothing was sent" }
            check(whole == null || Files.size(temporary) == whole) { "Download failed: only part of it was sent" }
            Files.deleteIfExists(lengthNote)
            Result.success(song.savedAt(complete(temporary, target, extension, song)))
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Throwable) {
            Result.failure(failure)
        } finally {
            if (job != null) activeJobs.remove(song.videoId, job)
            segmented -= song.videoId
        }
    }

    /** Puts the song's name and cover inside it and gives it its own name, with the ending that is true of it. */
    private suspend fun complete(temporary: Path, target: Path, extension: String, song: Song): Path {
        val finished = DesktopDownloadTags.finish(temporary, extension, song)
        var file = target
        if (finished.extension != extension) {
            val name = target.fileName.toString().removeSuffix(".$extension")
            file = generateSequence(1) { it + 1 }.map { target.resolveSibling(if (it == 1) "$name.${finished.extension}" else "$name ($it).${finished.extension}") }.first { !Files.exists(it) }
        }
        runCatching {
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        }.getOrElse {
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING)
        }
        if (!finished.whole) DesktopDownloadTags.later(file)
        return file
    }

    /** What a download of [song] is called, without its ending. */
    internal fun fileName(song: Song): String =
        "${song.artist} - ${song.title}".replace(ILLEGAL_FILENAME, "_").trim().take(180).ifBlank { song.videoId }

    private fun Song.savedAt(file: Path) = copy(
        localUri = file.toUri().toString(),
        localPath = file.toString(),
        localDateAddedSeconds = System.currentTimeMillis() / 1_000,
    )

    /** The length of the whole file, from a full answer or one that carries on from [offset]. */
    private fun okhttp3.Response.totalLength(offset: Long): Long? =
        header("Content-Range")?.substringAfterLast('/')?.toLongOrNull()?.takeIf { it > 0L }
            ?: body.contentLength().takeIf { it > 0L && isSuccessful }?.let { it + if (code == HTTP_PARTIAL) offset else 0L }

    fun cancel(videoId: String) {
        activeJobs[videoId]?.cancel(CancellationException("Download cancelled"))
    }

    /**
     * The file saved for [song], or null when the record has outlived it.
     *
     * A download record is a claim about a folder this app does not own: the listener is expected
     * to manage it with a file manager, so an entry can name a file that has since been moved or
     * deleted. Android checks before it answers for the same reason — without it the player is
     * handed a path that is simply not there and the track refuses to play, saying only "could not
     * open stream".
     */
    fun savedFile(song: Song): Path? {
        val path = song.localPath?.let { runCatching { Path.of(it) }.getOrNull() }
            ?: song.localUri?.takeIf { it.startsWith("file:") }
                ?.let { runCatching { Path.of(URI(it)) }.getOrNull() }
            ?: return null
        return path.takeIf { Files.isRegularFile(it) && runCatching { Files.size(it) > 0 }.getOrDefault(false) }
    }

    /** Whether [song] is really on this computer, rather than merely recorded as being. */
    fun isSaved(song: Song): Boolean = savedFile(song) != null

    /**
     * The records that still name a file, with the rest dropped. One on a drive that is unplugged is
     * kept: the file is out of reach, not known to be gone.
     *
     * A claim that has just been shown to be false is not worth keeping to be shown false again on
     * the next play.
     */
    fun verified(downloads: List<Song>): List<Song> = downloads.filter { isSaved(it) || !driveOf(it) }

    /** Whether the drive or share holding [song] is there; true when it cannot be told. */
    private fun driveOf(song: Song): Boolean =
        song.localPath?.let { path -> runCatching { Path.of(path).root?.let { Files.exists(it) } }.getOrNull() } ?: true

    /** Songs sitting in [folder] that none of [records] mentions. */
    fun unrecorded(records: List<Song>, folder: Path = folder()): List<Song> {
        val known = records.mapNotNullTo(HashSet()) { it.localPath?.lowercase() }
        return DesktopLocalMusic.songsFrom(listOf(folder)).filter { it.localPath?.lowercase() !in known }
    }

    /** Deletes the file saved for [song]. Returns whether there was one to delete. */
    fun delete(song: Song): Boolean {
        // One song of a cue sheet shares its file with the rest of the album.
        if (DesktopCueSheet.segmentOf(song.videoId) != null) return false
        val file = savedFile(song) ?: return false
        return runCatching { Files.deleteIfExists(file) }
            .onFailure { DesktopTrackLog.log("could not delete the download of '${song.title}': ${it.message}") }
            .getOrDefault(false)
    }

    /**
     * Deletes the files saved for [songs] and gives back the songs that no longer have one. A file on
     * a drive that is away, or that something holds open, is still there, so its song is left out.
     */
    fun deleteAll(songs: List<Song>): List<Song> = songs.filter { song ->
        val file = song.localPath?.let { runCatching { Path.of(it) }.getOrNull() } ?: return@filter true
        when {
            Files.exists(file) -> delete(song) || !Files.exists(file)
            else -> file.root == null || Files.exists(file.root)
        }
    }

    private fun DesktopStreamFormat.fileExtension(): String {
        val codec = codec.orEmpty().substringAfterLast('/').substringBefore(';').lowercase()
        return when (codec) {
            "flac" -> "flac"
            "wav", "wave" -> "wav"
            "alac" -> "m4a"
            "aac" -> "m4a"
            "mp3" -> "mp3"
            "ogg", "opus" -> "ogg"
            "webm" -> "webm"
            else -> "m4a"
        }
    }

    private const val HTTP_PARTIAL = 206
    private const val DOWNLOAD_USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/141.0.0.0 Safari/537.36"
    private val ILLEGAL_FILENAME = Regex("[\\\\/:*?\"<>|\\u0000-\\u001F]")
}
