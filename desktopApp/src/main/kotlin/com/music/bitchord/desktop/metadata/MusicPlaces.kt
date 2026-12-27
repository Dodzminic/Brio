package com.music.bitchord.desktop.metadata

import com.sun.jna.platform.win32.Kernel32
import com.sun.jna.platform.win32.WinBase
import java.nio.file.Files
import java.nio.file.Path

/** An album as its files name it. */
internal class AlbumGroup(val name: String, val artist: String, val files: List<TrackFile>) {
    val unnamed get() = name.isEmpty()
    val noArtwork = files.count { it.wantsArtwork }
    val noDetails = files.count { it.wantsDetails }
    val needs = files.count { it.limit == null && (it.wantsArtwork || it.wantsDetails) }
    /** One with a picture, to stand for the album. */
    val face = files.firstOrNull { !it.wantsArtwork } ?: files.first()
    val key = "$name|$artist"
}

/** Songs that name the same album by the same artist; those naming none come together, first. */
internal fun albumsOf(files: List<TrackFile>): List<AlbumGroup> = files
    .groupBy { file ->
        val album = file.fields[TagField.ALBUM].orEmpty().trim()
        if (album.isEmpty()) "" to "" else albumKey(album).ifEmpty { album } to (file.fields[TagField.ALBUM_ARTIST] ?: file.fields[TagField.ARTIST]?.split(FEATURED)?.first()).orEmpty().trim().lowercase()
    }
    .map { (key, songs) ->
        val first = songs.first().fields
        if (key.first.isEmpty()) AlbumGroup("", "", songs) else AlbumGroup(first.getValue(TagField.ALBUM).trim(), (first[TagField.ALBUM_ARTIST] ?: first[TagField.ARTIST]?.split(FEATURED)?.first()).orEmpty().trim(), songs)
    }
    .sortedWith(compareBy<AlbumGroup> { !it.unnamed }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name })

private val FEATURED = Regex("""\s*(?:,|;| feat\.? | ft\.? | & )\s*""", RegexOption.IGNORE_CASE)

/** A folder holding music files itself, not only in folders below it. */
internal class FolderGroup(val path: Path, val files: List<TrackFile>) {
    val needs = files.count { it.limit == null && (it.wantsArtwork || it.wantsDetails) }
}

internal fun foldersOf(files: List<TrackFile>): List<FolderGroup> = files.filter { it.path.parent != null }.groupBy { it.path.parent }
    .map { (folder, songs) -> FolderGroup(folder, songs) }.sortedBy { it.path.toString().lowercase() }

/** A USB stick or card that is plugged in. */
internal class MusicDrive(val root: Path, val name: String, val kind: String, val size: Long, val free: Long, val readOnly: Boolean)

internal object MusicDrives {
    /**
     * The drives Windows calls removable, asked for now. An external hard disk calls itself fixed and
     * is not told apart from one inside the computer, so it is reached through Folders instead.
     */
    fun now(): List<MusicDrive> = java.io.File.listRoots().orEmpty().map { it.toPath() }.filter(::removable).mapNotNull { root ->
        // A card reader with nothing in it is a drive with no store to ask.
        runCatching { Files.getFileStore(root).let { MusicDrive(root, it.name().ifBlank { "USB drive" }, it.type(), it.totalSpace, it.usableSpace, it.isReadOnly) } }.getOrNull()
    }

    /** Whether [path] is on a drive that is made to be unplugged. */
    fun isRemovable(path: Path): Boolean = path.toAbsolutePath().root?.let(::removable) == true

    private fun removable(root: Path) = runCatching { Kernel32.INSTANCE.GetDriveType(root.toString()) == WinBase.DRIVE_REMOVABLE }.getOrDefault(false)
}
