package com.music.bitchord.desktop.resolve

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.music.bitchord.data.model.Song
import com.music.bitchord.desktop.DesktopModuleSource
import com.music.bitchord.desktop.DesktopSourceRegistry
import com.music.bitchord.desktop.DesktopStreamFormat
import com.music.bitchord.desktop.DesktopStrings
import com.music.bitchord.desktop.workspace.JsonLines
import java.nio.file.Path
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

/** One recording looked for, and what became of it. */
@Serializable
internal data class ResolveEntry(
    val at: Long,
    val recording: Recording,
    val same: Int = 0,
    val copies: Int = 0,
    /** "played" or "saved", with [source]; empty when it was only looked for. */
    val did: String = "",
    val source: String = "",
)

/** Recordings looked for, kept on this computer only. */
internal class ResolveHistory(file: Path? = JsonLines.place("resolve-history.jsonl")) {
    private val lines = JsonLines(file, ResolveEntry.serializer(), 300)
    fun add(entry: ResolveEntry) = lines.add(entry)
    fun read(): List<ResolveEntry> = gather(lines.read())
    fun forget(entry: ResolveEntry) = lines.keep { it.recording.key != entry.recording.key }
    fun clear() = lines.clear()

    companion object {
        val Recording.key get() = listOf(title.lowercase(), artist.lowercase(), seconds)

        /** A line for each recording: when it was last looked for, and the last thing done with it. */
        fun gather(newestFirst: List<ResolveEntry>): List<ResolveEntry> = newestFirst.groupBy { it.recording.key }.values.map { all ->
            val counted = all.firstOrNull { it.did.isEmpty() }
            val done = all.firstOrNull { it.did.isNotEmpty() }
            all.first().copy(same = counted?.same ?: 0, copies = counted?.copies ?: 0, did = done?.did.orEmpty(), source = done?.source.orEmpty())
        }
    }
}

/** One source's copy of what was looked for. */
internal class Copy(val song: Song, val source: DesktopSourceRegistry.SourceAnswer, val verdict: Verdict) {
    val key get() = "${source.source.id}|${song.videoId}"
    /** The quality its source claims, for putting the better first. It is a claim until it has been asked for. */
    val claim: Int = when {
        song.sourceQuality == DesktopModuleSource.LOSSLESS -> if (song.sourceHiRes) 3 else 2
        song.sourceQuality == "HIGH" -> 1
        else -> 0
    }
}

/** What a source said when asked what it would send for a copy. */
internal sealed interface QualityCheck {
    data object Asking : QualityCheck
    data class Offers(val format: DesktopStreamFormat) : QualityCheck
    data object Nothing : QualityCheck
}

/**
 * Brio Resolve's state: what was pasted, which recording that is, and the copies of it that the
 * listener's own sources have. It finds and compares; playing and saving are the app's own.
 */
@Stable
internal class ResolveDesk(
    private val scope: CoroutineScope,
    private val reader: LinkReader = LinkReader(),
    private val search: suspend (String) -> Result<List<Song>>,
    private val whoHas: suspend (Song, (DesktopSourceRegistry.SourceAnswer) -> Unit) -> Unit,
    private val formatOf: suspend (Song, String) -> DesktopStreamFormat?,
    private val diary: ResolveHistory = ResolveHistory(),
) {
    var input by mutableStateOf("")
    /** Working out which recording is meant. */
    var reading by mutableStateOf(false)
        private set
    var trouble by mutableStateOf<String?>(null)
        private set
    /** What the words typed could mean, for the listener to choose from. */
    var meanings by mutableStateOf<List<Song>>(emptyList())
        private set
    var wanted by mutableStateOf<Recording?>(null)
        private set
    /** The sources are being asked. */
    var asking by mutableStateOf(false)
        private set
    var answers by mutableStateOf<List<DesktopSourceRegistry.SourceAnswer>>(emptyList())
        private set
    /** Every copy, the surest first and the better claimed quality first among equals. */
    var copies by mutableStateOf<List<Copy>>(emptyList())
        private set
    val checks = mutableStateMapOf<String, QualityCheck>()
    var history by mutableStateOf<List<ResolveEntry>?>(null)
        private set

    private var job: Job? = null

    fun of(fit: Fit) = copies.filter { it.verdict.fit == fit }

    fun look() {
        val link = MusicLink.of(input) ?: return
        begin()
        if (link is MusicLink.Refused) { trouble = link.why; return }
        job = scope.launch {
            reading = true
            try {
                if (link is MusicLink.Words) {
                    meanings = search(link.text).getOrThrow().take(MEANINGS)
                    if (meanings.isEmpty()) trouble = DesktopStrings["rs_no_meaning", "Nothing was found for those words. Try the song's name and the artist"]
                } else {
                    val found = reader.read(link)
                    reading = false
                    find(found)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                trouble = (failure as? LinkTrouble)?.message ?: DesktopStrings["rs_failed", "That could not be looked up just now. Check your connection and try again"]
            } finally {
                // A newer search has already set this for itself.
                if (job === coroutineContext[Job]) reading = false
            }
        }
    }

    /** One of the [meanings], or a song from anywhere in Brio. */
    fun choose(song: Song, from: String = "YouTube Music") = again(LinkReader.of(song, from))

    fun again(recording: Recording) {
        begin()
        job = scope.launch { find(recording) }
    }

    fun clear() { begin(); input = "" }

    private fun begin() {
        job?.cancel()
        reading = false
        asking = false
        trouble = null
        meanings = emptyList()
        wanted = null
        answers = emptyList()
        copies = emptyList()
        checks.clear()
    }

    private suspend fun find(recording: Recording) {
        wanted = recording
        asking = true
        try {
            coroutineScope {
                val here = this
                // Heard on whichever thread the source answered; taken in on this one.
                whoHas(recording.song()) { answer -> here.launch { take(recording, answer) } }
            }
            remember(ResolveEntry(System.currentTimeMillis(), recording, of(Fit.SAME).size, copies.size))
        } finally {
            if (wanted === recording) asking = false
        }
    }

    private suspend fun take(recording: Recording, answer: DesktopSourceRegistry.SourceAnswer) {
        val judged = withContext(Dispatchers.Default) { answer.copies.map { Copy(it, answer, judge(recording, it)) } }
        answers = answers + answer
        copies = (copies + judged).distinctBy { it.key }.sortedWith(compareBy<Copy> { it.verdict.fit }.thenBy { it.verdict.anotherSong }.thenByDescending { it.claim }.thenBy { it.verdict.differs.size })
    }

    /** Asks the copy's source what it would send. Only ever at the listener's own request. */
    fun check(copy: Copy) {
        if (checks[copy.key] == QualityCheck.Asking) return
        checks[copy.key] = QualityCheck.Asking
        scope.launch {
            val format = try {
                withContext(Dispatchers.IO) { formatOf(copy.song, copy.source.source.id) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            // The list may be about another recording by now.
            if (copies.any { it.key == copy.key }) checks[copy.key] = format?.let { QualityCheck.Offers(it) } ?: QualityCheck.Nothing
        }
    }

    /**
     * The copy as the app should play or save it. A copy that is the recording takes the name, album
     * and artwork the recording was described with; any other keeps its own, so it is never passed off.
     */
    fun song(copy: Copy): Song {
        val recording = wanted ?: return copy.song
        if (copy.verdict.fit != Fit.SAME) return copy.song
        return copy.song.copy(
            title = recording.title,
            artist = recording.artist.ifBlank { copy.song.artist },
            albumName = copy.song.albumName ?: recording.album,
            thumbnailUrl = recording.cover?.takeIf { !recording.video } ?: copy.song.thumbnailUrl,
        )
    }

    fun played(copy: Copy) = did("played", copy)
    fun saved(copy: Copy) = did("saved", copy)

    private fun did(what: String, copy: Copy) {
        val recording = wanted ?: return
        scope.launch { remember(ResolveEntry(System.currentTimeMillis(), recording, did = what, source = copy.source.source.name)) }
    }

    fun readHistory() { scope.launch { history = withContext(Dispatchers.IO) { diary.read() } } }
    fun forget(entry: ResolveEntry) { scope.launch { history = withContext(Dispatchers.IO) { diary.forget(entry); diary.read() } } }
    fun clearHistory() { scope.launch { withContext(Dispatchers.IO) { diary.clear() }; history = emptyList() } }

    private suspend fun remember(entry: ResolveEntry) {
        val now = withContext(Dispatchers.IO) { diary.add(entry); if (history != null) diary.read() else null }
        if (now != null) history = now
    }

    private companion object { const val MEANINGS = 12 }
}
