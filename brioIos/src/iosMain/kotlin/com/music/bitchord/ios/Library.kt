@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.music.bitchord.ios

import com.music.bitchord.data.model.OwnLibrary
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.sources.ServerProblem
import com.music.bitchord.data.sources.SubsonicServer
import com.music.bitchord.slowWork
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import platform.Foundation.NSFileManager
import platform.Foundation.NSURL

/** The songs on this device, and those of the private server as far as they are here. Main thread only. */
internal object Library {
    class View(val all: OwnLibrary, val reading: Boolean, val unread: Int)

    private val shown = MutableStateFlow(View(OwnLibrary(emptyList()), true, 0))
    val view: StateFlow<View> get() = shown
    private var files = emptyMap<String, LocalSong>()
    private val fetched = LinkedHashMap<String, LocalSong>()
    private var again = false
    private var busy = false

    /** Reads the app's folder again. */
    fun rescan() {
        if (busy) { again = true; return }
        busy = true
        shown.value = View(shown.value.all, true, shown.value.unread)
        Player.main.launch {
            var unread = 0
            val found = withContext(slowWork) { LocalFiles.scan { unread = it } }
            files = found.associateBy { it.song.videoId }
            shown.value = View(OwnLibrary(found.map { it.song }), false, unread)
            busy = false
            Player.libraryRead()
            Party.libraryRead()
            if (again) { again = false; rescan() }
        }
    }

    /** Copies chosen files into the app's folder and reads it again. */
    fun add(urls: List<NSURL>) {
        if (urls.isEmpty()) return
        Player.main.launch {
            val added = withContext(slowWork) { LocalFiles.add(urls) }
            Player.message.value = when (added) { 0 -> "Nothing new was added"; 1 -> "1 file added"; else -> "$added files added" }
            rescan()
        }
    }

    /** Only after the listener said yes. */
    fun delete(songs: List<Song>) {
        Player.main.launch {
            withContext(slowWork) { songs.mapNotNull { files[it.videoId]?.url }.forEach { NSFileManager.defaultManager.removeItemAtURL(it, null) } }
            rescan()
        }
    }

    fun file(song: Song): LocalSong? = files[song.videoId] ?: fetched[song.videoId]?.takeIf { NSFileManager.defaultManager.fileExistsAtPath(it.url.path.orEmpty()) }
    fun has(song: Song) = song.videoId in files || song.videoId.startsWith(SubsonicServer.SONG) && PrivateServer.now != null

    suspend fun fetch(song: Song, keep: Boolean = false): LocalSong {
        file(song)?.let { return it }
        val path = PrivateServer.file(song, keep)
        val converted = PrivateServer.converts(song)
        val opened = try { withContext(slowWork) { LocalFiles.opened(song, path, converted) } } catch (e: AppleError) {
            // Not kept: the server may give something better the next time.
            NSFileManager.defaultManager.removeItemAtPath(path, null)
            throw if (converted) ServerProblem("This device cannot open ${song.localFormat?.uppercase()} files, and the server did not convert ${song.title}") else e
        }
        fetched[song.videoId] = opened
        return opened
    }

    /** A server's song that can be heard while it still comes, with its sound, which has to be closed; null when only the whole file will do. */
    suspend fun stream(song: Song, sound: (ArrivingSound) -> Unit): LocalSong? {
        val from = PrivateServer.stream(song) ?: return null
        val made = ArrivingSound(from, song).also(sound)
        return try { made.opened.await() } catch (e: CancellationException) { throw e } catch (_: Exception) {
            made.close()
            from.problem?.let { throw ServerProblem(it) }
            null
        }
    }

    /** Keeps a server's song in Brio's folder, where the server allows it. */
    fun keep(songs: List<Song>) {
        Player.main.launch {
            var kept = 0
            for (song in songs) {
                val file = runCatching { fetch(song, keep = true) }.getOrElse { Player.message.value = it.message; break }
                fun plain(text: String) = text.map { if (it in "/\\:*?\"<>|" || it < ' ') '_' else it }.joinToString("").trim('.', ' ').take(80).ifEmpty { "Unknown" }
                val end = when (file.format.codec) { "flac" -> "flac"; "alac", "aac" -> "m4a"; "mp3" -> "mp3"; "pcm" -> "wav"; else -> song.localFormat ?: "audio" }
                val name = "${plain(song.localAlbumArtist ?: song.artist)}/${plain(song.albumName ?: "Songs")}/${song.trackNumber?.let { "${it.toString().padStart(2, '0')} " }.orEmpty()}${plain(song.title)}.$end"
                kept += withContext(slowWork) { LocalFiles.copy(file.url.path.orEmpty(), name) }
            }
            if (kept > 0) { Player.message.value = if (kept == 1) "1 song saved on this device" else "$kept songs saved on this device"; rescan() }
        }
    }
}
