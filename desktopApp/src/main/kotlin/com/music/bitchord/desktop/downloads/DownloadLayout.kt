package com.music.bitchord.desktop.downloads

import com.music.bitchord.data.model.Song
import com.music.bitchord.desktop.DesktopDownloadManager
import com.music.bitchord.desktop.DesktopPersistence
import com.music.bitchord.desktop.metadata.Organiser
import java.io.IOException
import java.nio.file.Path

/** How a playlist's folder comes by a song that is already on this computer. */
internal enum class StorageMode(val label: String, val detail: String) {
    PORTABLE("Portable folders", "Every playlist folder holds its own copy of each song, so it can go onto a USB stick by itself. Uses the most space"),
    SAVER("Storage saver", "A song in several playlists takes up space once, where the drive allows it. Copied to another drive, each folder is complete. Other programs that change a song in one folder can change it in the rest; Brio does not"),
    SINGLE("Single library", "One file for each song. Playlists are lists that point to it, so a playlist folder does not work by itself on another device"),
}

/** The choices under Settings > Downloads that decide where a file goes. */
internal class DownloadSettings(private val store: DesktopPersistence = DesktopPersistence()) {
    var playlists: Boolean
        get() = store.boolean("download_playlist_folders", true)
        set(value) = store.saveBoolean("download_playlist_folders", value)
    var albums: Boolean
        get() = store.boolean("download_album_folders", true)
        set(value) = store.saveBoolean("download_album_folders", value)
    var reuse: Boolean
        get() = store.boolean("download_reuse", true)
        set(value) = store.saveBoolean("download_reuse", value)
    var numbers: Boolean
        get() = store.boolean("download_numbers", false)
        set(value) = store.saveBoolean("download_numbers", value)
    var lists: Boolean
        get() = store.boolean("download_playlist_files", true)
        set(value) = store.saveBoolean("download_playlist_files", value)
    var mode: StorageMode
        get() = runCatching { StorageMode.valueOf(store.string("download_storage")) }.getOrDefault(StorageMode.PORTABLE)
        set(value) = store.saveString("download_storage", value.name)
    val quality: String get() = store.string("download_quality", "LOSSLESS")
}

/** Names and folders. Nothing here touches a file. */
internal object DownloadLayout {
    const val SINGLES = "Downloads"
    const val PLAYLISTS = "Playlists"
    const val ALBUMS = "Albums"
    /** Windows' own limit is 260; what is kept back is for the working name beside a file. */
    private const val MOST_PATH = 240
    private const val LEAST_NAME = 12

    fun playlistFolder(root: Path, title: String): Path = root.resolve(PLAYLISTS).resolve(Organiser.folderName(title).ifEmpty { "Playlist" })

    fun albumFolder(root: Path, artist: String, title: String): Path =
        root.resolve(ALBUMS).resolve(Organiser.folderName(artist).ifEmpty { "Unknown Artist" }).resolve(Organiser.folderName(title).ifEmpty { "Unknown Album" })

    /** What a song in a playlist's folder is called, before its ending; [of] is how long the list is. */
    fun inPlaylist(song: Song, number: Int, of: Int, numbers: Boolean): String =
        if (numbers) number.toString().padStart(maxOf(2, of.toString().length), '0') + " " + DesktopDownloadManager.fileName(song) else DesktopDownloadManager.fileName(song)

    fun inAlbum(song: Song, track: Int, disc: Int, discs: Int): String =
        (if (discs > 1) "$disc-" else "") + "%02d ".format(track) + Organiser.safe(song.title).ifEmpty { song.videoId }

    /** [base] cut to what fits in [folder] with [ending], never through the middle of a letter. */
    fun fitted(folder: Path, base: String, ending: String): String {
        val room = MOST_PATH - folder.toAbsolutePath().toString().length - 1 - ending.length - 1
        if (room < LEAST_NAME) throw IOException("The folder's path is too long for Windows. Choose a download folder nearer the start of the drive")
        val short = if (base.length <= room) base else base.take(if (base[room - 1].isHighSurrogate()) room - 1 else room)
        return short.trimEnd('.', ' ').ifEmpty { "Song" }
    }

    /** The folders as they would be, for Settings to show. */
    fun example(root: Path, flat: Boolean, settings: DownloadSettings): List<String> = buildList {
        val number = if (settings.numbers) "01 " else ""
        add(root.toString())
        add((if (flat) "" else "    $SINGLES\\") .ifEmpty { "    " } + "Artist - Song.flac")
        if (settings.playlists) {
            if (settings.mode != StorageMode.SINGLE) add("    $PLAYLISTS\\Late Night Drive\\${number}Artist - Song.flac")
            if (settings.lists || settings.mode == StorageMode.SINGLE) add("    $PLAYLISTS\\Late Night Drive\\Late Night Drive.m3u8")
        }
        if (settings.albums) add("    $ALBUMS\\Artist\\Album\\01 Song.flac")
    }
}
