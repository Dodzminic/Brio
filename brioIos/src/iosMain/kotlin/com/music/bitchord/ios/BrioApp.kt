package com.music.bitchord.ios

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.window.ComposeUIViewController
import com.music.bitchord.data.model.PlaybackSourceType
import com.music.bitchord.data.model.Song
import com.music.bitchord.looks.BrioCassette
import com.music.bitchord.looks.BrioLooks
import com.music.bitchord.looks.BrioPlayback
import com.music.bitchord.playback.PlayQueue
import com.music.bitchord.playback.PlaybackPosition
import com.music.bitchord.playback.QueueSource
import com.music.bitchord.playback.ToneControl
import com.music.bitchord.playback.ToneLevels
import com.music.bitchord.playback.TonePreset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.newSingleThreadContext
import kotlinx.coroutines.withContext
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSProcessInfoPowerStateDidChangeNotification
import platform.Foundation.NSURL
import platform.Foundation.NSUserDefaults
import platform.Foundation.lowPowerModeEnabled
import platform.UIKit.UIAccessibilityIsReduceMotionEnabled
import platform.UIKit.UIAccessibilityReduceMotionStatusDidChangeNotification
import platform.UIKit.UIViewController

/** One song, as a screen shows it. */
class Track internal constructor(val id: String, val title: String, val artist: String, val album: String, val cover: String?, val seconds: Double)

/** All a screen needs to draw the player; a new one for every change. */
class PlayerView internal constructor(
    val track: Track?, val playing: Boolean, val queue: List<Track>, val index: Int, val hasNext: Boolean, val hasPrevious: Boolean,
    val shuffle: Boolean, /** 0 off, 1 one song, 2 all. */ val repeatMode: Int, val liked: Boolean, /** In plain words, or null. */ val problem: String?,
    val bass: Float, val mid: Float, val treble: Float,
)

/** What the library page shows. */
class LibraryView internal constructor(val tracks: List<Track>, val reading: Boolean, val unread: Int)

/**
 * The app under its screens. SwiftUI asks and is told on the main thread; files and the sound engine have one thread of
 * their own, so no screen ever waits for them and no two of them meet.
 */
@OptIn(ExperimentalCoroutinesApi::class, DelicateCoroutinesApi::class)
object BrioApp {
    private val main = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val sound = newSingleThreadContext("Brio sound")
    private val saved = NSUserDefaults.standardUserDefaults
    private const val TONE = "brio_tone"
    private const val LIKED = "brio_liked"

    // Main thread only.
    private val queue = PlayQueue()
    private var library = emptyList<LocalSong>()
    private var reading = false
    private var unread = 0
    private var liked = saved.stringArrayForKey(LIKED).orEmpty().filterIsInstance<String>().toSet()
    private var tone = ToneLevels.decode(saved.stringForKey(TONE).orEmpty())
    private var playing = false
    /** Playing when a call came in, so it may go on by itself afterwards. */
    private var waiting = false
    /** iOS stopped the engine under a paused song, so it has to be put in line again. */
    private var stale = false
    private var problem: String? = null
    private var loaded: LocalSong? = null
    private var positionMs = 0L
    private var machines = 0
    private var onPlayer: (PlayerView) -> Unit = {}
    private var onLibrary: (LibraryView) -> Unit = {}
    private val position = PlaybackPosition()
    private val changes = MutableStateFlow(0)

    // The sound thread only.
    private var deck: Deck = newDeck()
    private fun newDeck(): Deck = Deck(
        onEnded = { run -> main.launch(sound) { if (run == deck.run) withContext(Dispatchers.Main) { ended() } } },
        onHeard = BrioLooks::hear,
    )

    private lateinit var session: SoundSession
    private lateinit var lock: LockScreen

    /** Once, when the app starts. */
    fun start(onPlayer: (PlayerView) -> Unit, onLibrary: (LibraryView) -> Unit) {
        this.onPlayer = onPlayer
        this.onLibrary = onLibrary
        session = SoundSession(
            interrupted = { began, goOn -> main.launch { if (began) { waiting = playing; pause(); stale = true } else { if (waiting && goOn) play(); waiting = false } } },
            unplugged = { main.launch { pause() } },
            stopped = { rebuild -> main.launch { recover(rebuild) } },
        )
        lock = LockScreen(::play, ::pause, ::toggle, ::next, ::previous, ::seek)
        BrioLooks.onVolume { level -> main.launch(sound) { deck.volume(level) } }
        fun look() {
            BrioLooks.lowPower(NSProcessInfo.processInfo.lowPowerModeEnabled)
            BrioLooks.reduceMotion(UIAccessibilityIsReduceMotionEnabled())
        }
        look()
        for (name in listOf(NSProcessInfoPowerStateDidChangeNotification, UIAccessibilityReduceMotionStatusDidChangeNotification))
            NSNotificationCenter.defaultCenter.addObserverForName(name, null, null) { _ -> main.launch { look() } }
        main.launch(sound) { deck.tone(tone) }
        main.launch { while (true) { delay(250); if (playing) follow() } }
        rescan()
        tell()
    }

    // ── The library

    /** Reads the app's folder again. */
    fun rescan() {
        if (reading) return
        reading = true
        tellLibrary()
        main.launch {
            val found = withContext(Dispatchers.Default) { LocalFiles.scan { unread = it } }
            library = found
            reading = false
            tellLibrary()
        }
    }

    /** Copies files the owner chose into the app's folder and reads it again. */
    fun add(urls: List<NSURL>) { main.launch { withContext(Dispatchers.Default) { LocalFiles.add(urls) }; rescan() } }

    // ── The player

    fun playLibrary(at: Int) {
        queue.start(library.map { it.song }, at, QueueSource("Songs", PlaybackSourceType.BROWSE))
        load(andPlay = true)
    }
    fun playNext(id: String) = enqueue(id, true)
    fun playLast(id: String) = enqueue(id, false)
    private fun enqueue(id: String, next: Boolean) {
        val first = queue.current == null
        queue.add(library.firstOrNull { it.song.videoId == id }?.song ?: return, next)
        if (first) load(andPlay = false) else tell()
    }

    fun toggle() = if (playing) pause() else play()

    fun play() {
        if (loaded == null) return
        playing = true
        problem = null
        position.report(positionMs, isPlaying = true)
        tell()
        val again = stale
        val at = positionMs
        stale = false
        onDeck { session.ready(); if (again) deck.cue(at); deck.play() }
    }

    fun pause() {
        if (!playing) return
        playing = false
        tell()
        val seeks = position.seeks
        main.launch {
            val at = withContext(sound) { deck.positionMs().also { deck.pause() } }
            if (playing || seeks != position.seeks) return@launch
            positionMs = at ?: positionMs
            position.report(positionMs, isPlaying = false)
            tell()
        }
    }

    fun next() { if (queue.next()) load(andPlay = playing) }

    /** Back to the start of a song that is under way, else to the one before, as everywhere. */
    fun previous() { if (positionMs > 3_000 || !queue.previous()) seek(0) else load(andPlay = playing) }

    fun jump(to: Int) { if (queue.jump(to)) load(andPlay = true) }

    fun seek(ms: Long) {
        val song = loaded ?: return
        val to = ms.coerceIn(0, song.durationMs)
        stale = false
        positionMs = to
        position.seeks++
        position.report(to, isPlaying = playing)
        val on = playing
        tell()
        onDeck { deck.cue(to); if (on) deck.play() }
    }
    fun seekSeconds(seconds: Double) = seek((seconds * 1000).toLong())
    fun seconds(): Double = positionMs / 1000.0

    fun setShuffle(on: Boolean) { queue.shuffle(on); tell() }
    /** 0 off, 1 one song, 2 all. */
    fun setRepeat(mode: Int) { queue.repeat = PlayQueue.Repeat.entries[mode.coerceIn(0, 2)]; tell() }
    fun like() {
        val id = loaded?.song?.videoId ?: return
        liked = if (id in liked) liked - id else liked + id
        saved.setObject(liked.toList(), LIKED)
        tell()
    }

    // ── Tone

    fun setTone(bass: Float, mid: Float, treble: Float) {
        val next = ToneLevels(bass, mid, treble).clean()
        if (next == tone) return
        tone = next
        saved.setObject(next.encode(), TONE)
        tell()
        main.launch(sound) { deck.tone(next) }
    }
    val toneRange get() = ToneControl.RANGE_DB
    val toneStep get() = ToneControl.STEP_DB
    val tonePresets: List<String> get() = TonePreset.entries.map { it.label }
    fun tonePreset(at: Int) = TonePreset.entries[at].levels.let { setTone(it.bass, it.mid, it.treble) }

    // ── The cassette deck

    /** The Signature deck as a screen of its own. [onMore] and [onOutput] are its keys of those names. */
    fun cassette(onClose: () -> Unit, onMore: () -> Unit, onOutput: () -> Unit): UIViewController = ComposeUIViewController {
        val change by changes.collectAsState()
        playback(change, onMore)?.let { BrioCassette(it, onOutput, onClose) }
    }

    /** The needles read along only while the deck is on screen. */
    fun cassetteShown(shown: Boolean) {
        machines = (machines + if (shown) 1 else -1).coerceAtLeast(0)
        val on = machines > 0
        main.launch(sound) { deck.listen(on) }
    }

    @Suppress("UNUSED_PARAMETER")
    private fun playback(change: Int, onMore: () -> Unit): BrioPlayback? = loaded?.let { now ->
        BrioPlayback(
            song = queue.current ?: now.song, queue = queue.songs, queueIndex = queue.index, isPlaying = playing, isLoading = false,
            position = position, durationMs = now.durationMs, liked = now.song.videoId in liked, shuffle = queue.shuffle, repeatMode = queue.repeat.ordinal,
            hasPrevious = true, hasNext = queue.hasNext, lyrics = null, lyricsUnavailable = true,
            onPlayPause = ::toggle, onPrevious = ::previous, onNext = ::next, onSeek = ::seek, onToggleLike = ::like,
            onToggleShuffle = { setShuffle(!queue.shuffle) }, onSetRepeat = ::setRepeat, onJumpTo = ::jump, onOpenMenu = onMore,
        )
    }

    // ── Inside

    private fun ended() {
        if (queue.next(ended = true)) load(andPlay = true) else { pause(); seek(0) }
    }

    private fun load(andPlay: Boolean) {
        val song = queue.current?.let { now -> library.firstOrNull { it.song.videoId == now.videoId } }
        if (song == null) { loaded = null; playing = false; problem = "This file is not in Brio's folder any more."; return tell() }
        loaded = song
        playing = andPlay
        problem = null
        stale = false
        positionMs = 0
        position.seeks++
        position.report(0, isPlaying = andPlay)
        BrioLooks.display(song.format.codec, song.format.sampleRateHz, song.format.channels)
        tell()
        onDeck { deck.load(song.url); if (andPlay) { session.ready(); deck.play() } }
    }

    /** What the engine refuses is said, and shown as not playing: the screen never disagrees with the sound. */
    private fun onDeck(work: () -> Unit) {
        main.launch(sound) {
            val failed = runCatching(work).exceptionOrNull() ?: return@launch
            withContext(Dispatchers.Main) { playing = false; problem = failed.message ?: "The sound could not be started"; tell() }
        }
    }

    private suspend fun follow() {
        val at = withContext(sound) { deck.positionMs() } ?: return
        if (!playing) return
        positionMs = at
        position.report(at, isPlaying = true)
    }

    /** Puts the song back where it was after iOS stopped the engine. */
    private fun recover(rebuild: Boolean) {
        val song = loaded ?: return
        val at = positionMs
        val on = playing
        val level = BrioLooks.volume.value
        val levels = tone
        val shown = machines > 0
        onDeck {
            if (rebuild) {
                runCatching { deck.close() }
                deck = newDeck().apply { tone(levels); volume(level); listen(shown); load(song.url) }
            } else if (deck.engineRuns) return@onDeck
            deck.cue(at)
            if (on) { session.ready(); deck.play() }
        }
    }

    private fun track(song: Song, ms: Long) = Track(song.queueEntryId ?: song.videoId, song.title, song.artist, song.albumName.orEmpty(), song.thumbnailUrl?.removePrefix("file://"), ms / 1000.0)

    private fun tell() {
        val lengths = library.associate { it.song.videoId to it.durationMs }
        val now = loaded
        onPlayer(PlayerView(
            now?.let { track(it.song, it.durationMs) }, playing, queue.songs.map { track(it, lengths[it.videoId] ?: 0) }, queue.index, queue.hasNext, now != null,
            queue.shuffle, queue.repeat.ordinal, now?.song?.videoId in liked, problem, tone.bass, tone.mid, tone.treble,
        ))
        lock.show(now, positionMs, playing)
        changes.value++
    }

    private fun tellLibrary() = onLibrary(LibraryView(library.map { track(it.song, it.durationMs) }, reading, unread))
}
