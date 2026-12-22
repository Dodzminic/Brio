package com.music.bitchord.desktop

import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.extension
import kotlin.io.path.nameWithoutExtension

/**
 * Cue sheets: an album kept as one long file, with a small text file saying where each song starts.
 * Each song is listed on its own and played as a stretch of that file. Neither file is changed.
 */
internal object DesktopCueSheet {
    /** A cue sheet counts in CD frames, 75 to the second; every CD rate holds a whole number of samples in one. */
    const val FRAMES_PER_SECOND = 75

    data class Track(
        val number: Int,
        val title: String?,
        val artist: String?,
        /** Where it starts, in CD frames, and where the next one does; null plays to the file's end. */
        val start: Long,
        val end: Long?,
    )

    /** The songs one FILE line of a sheet covers. */
    data class Sheet(val file: String, val album: String?, val albumArtist: String?, val tracks: List<Track>)

    /** The stretch of a file one song is, in CD frames. */
    data class Segment(val start: Long, val end: Long?)

    private val SEGMENT = Regex("""#cue=(\d+)-(\d*)$""")

    /** A song's id: its file's own, with the stretch it plays. It holds everything needed to play it again. */
    fun idOf(fileId: String, track: Track) = "$fileId#cue=${track.start}-${track.end ?: ""}"

    fun segmentOf(songId: String): Segment? {
        if ("#cue=" !in songId) return null
        val (start, end) = SEGMENT.find(songId)?.destructured ?: return null
        val from = start.toLongOrNull() ?: return null
        return Segment(from, end.toLongOrNull()?.takeIf { it > from })
    }

    fun parse(text: String): List<Sheet> {
        var album: String? = null
        var albumArtist: String? = null
        val sheets = mutableListOf<Pair<String, MutableList<Track>>>()
        var number = 0
        var title: String? = null
        var artist: String? = null
        var inTrack = false
        for (raw in text.lineSequence()) {
            val line = raw.trim().removePrefix("\uFEFF")
            val word = line.substringBefore(' ').uppercase()
            val rest = line.substringAfter(' ', "").trim()
            when (word) {
                "FILE" -> {
                    // FILE "Album.flac" WAVE: the name may hold spaces, the type after it never does.
                    val name = if (rest.startsWith('"')) rest.drop(1).substringBefore('"') else rest.substringBeforeLast(' ')
                    sheets += name to mutableListOf()
                }
                "TRACK" -> {
                    inTrack = rest.substringAfter(' ', "").trim().equals("AUDIO", ignoreCase = true)
                    number = rest.substringBefore(' ').toIntOrNull() ?: (number + 1)
                    title = null
                    artist = null
                }
                "TITLE" -> if (number == 0) album = unquoted(rest) else title = unquoted(rest)
                "PERFORMER" -> if (number == 0) albumArtist = unquoted(rest) else artist = unquoted(rest)
                "INDEX" -> if (inTrack && rest.substringBefore(' ').toIntOrNull() == 1) {
                    val at = frames(rest.substringAfter(' ', "").trim())
                    if (at != null) sheets.lastOrNull()?.second?.add(Track(number, title, artist, at, null))
                }
            }
        }
        return sheets.map { (file, tracks) ->
            Sheet(
                file, album, albumArtist,
                tracks.mapIndexed { at, track -> track.copy(end = tracks.getOrNull(at + 1)?.start) }
                    .filter { it.end == null || it.end > it.start },
            )
        }
    }

    /** "mm:ss:ff", where minutes may pass 99 on a long file. */
    internal fun frames(time: String): Long? {
        val parts = time.split(':').map { it.toLongOrNull()?.takeIf { n -> n >= 0 } ?: return null }
        if (parts.size != 3 || parts[1] >= 60 || parts[2] >= FRAMES_PER_SECOND) return null
        return (parts[0] * 60 + parts[1]) * FRAMES_PER_SECOND + parts[2]
    }

    private fun unquoted(text: String) = text.trim().removeSurrounding("\"").trim().takeIf(String::isNotEmpty)

    /**
     * The sheets beside [files] that split one of them into songs, by that file. A sheet that only
     * lists files already cut up says nothing the files do not, and is left alone.
     */
    fun forFiles(files: List<Path>): Map<Path, Sheet> {
        val found = LinkedHashMap<Path, Sheet>()
        files.groupBy { it.parent }.forEach { (folder, inside) ->
            if (folder == null) return@forEach
            val cues = runCatching {
                Files.newDirectoryStream(folder) { it.extension.equals("cue", ignoreCase = true) }.use { it.sorted() }
            }.getOrDefault(emptyList())
            for (cue in cues) {
                val sheets = runCatching { parse(read(cue)) }
                    .onFailure { DesktopTrackLog.log("cue sheet could not be read: ${it.message}") }
                    .getOrDefault(emptyList())
                for (sheet in sheets) {
                    if (sheet.tracks.size < 2) continue
                    audioFor(sheet.file, cue, inside)?.let { found.putIfAbsent(it, sheet) }
                }
            }
        }
        return found
    }

    /** The file a sheet names; or, as sheets often still say .wav after a rip was packed, the one of the same name. */
    private fun audioFor(named: String, cue: Path, files: List<Path>): Path? {
        val name = named.replace('\\', '/').substringAfterLast('/')
        val stem = name.substringBeforeLast('.')
        return files.firstOrNull { it.fileName.toString().equals(name, ignoreCase = true) }
            ?: files.filter { it.nameWithoutExtension.equals(stem, ignoreCase = true) }.singleOrNull()
            ?: files.filter { it.nameWithoutExtension.equals(cue.nameWithoutExtension, ignoreCase = true) }.singleOrNull()
    }

    /** Sheets are UTF-8 or whatever the ripping PC used; the first is recognisable, the second is Windows' own. */
    private fun read(cue: Path): String {
        if (Files.size(cue) > MAX_BYTES) error("${cue.fileName} is too big to be a cue sheet")
        val bytes = Files.readAllBytes(cue)
        val strict = Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
        return runCatching { strict.decode(java.nio.ByteBuffer.wrap(bytes)).toString() }.getOrElse {
            val own = System.getProperty("native.encoding")?.let { name -> runCatching { Charset.forName(name) }.getOrNull() }
            String(bytes, own ?: Charsets.ISO_8859_1)
        }
    }

    private const val MAX_BYTES = 1L shl 20
}
