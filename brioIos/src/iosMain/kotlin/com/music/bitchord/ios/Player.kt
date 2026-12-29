@file:OptIn(ExperimentalCoroutinesApi::class, DelicateCoroutinesApi::class)

package com.music.bitchord.ios

import com.music.bitchord.data.NerdStats
import com.music.bitchord.data.TelemetryProvenance
import com.music.bitchord.data.model.PlaybackSourceType
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.durationMillis
import com.music.bitchord.data.sources.SubsonicServer
import com.music.bitchord.looks.BrioLooks
import com.music.bitchord.looks.BrioSpectrum
import com.music.bitchord.looks.BrioTuning
import com.music.bitchord.playback.PlayQueue
import com.music.bitchord.playback.PlaybackPosition
import com.music.bitchord.playback.QueueSource
import com.music.bitchord.playback.ToneLevels
import com.music.bitchord.slowWork
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.newSingleThreadContext
import kotlinx.coroutines.withContext
import platform.Foundation.NSUserDefaults
import platform.UIKit.UIApplication
import platform.UIKit.UIBackgroundTaskInvalid

/** All a screen needs to draw the player; a new one for every change. */
internal class Now(
    val song: Song? = null, val durationMs: Long = 0, val playing: Boolean = false, val loading: Boolean = false, /** Null until the file has been opened. */ val format: FileFormat? = null,
    val queue: List<Song> = emptyList(), val index: Int = -1, val hasNext: Boolean = false, val hasPrevious: Boolean = false, val shuffle: Boolean = false, val repeat: Int = 0,
    val sleep: Sleep? = null,
)
/** [atMs] by the wall clock, or null for the end of the song. */
internal class Sleep(val atMs: Long?)

/** What the engine itself reports at this moment, for the pipeline. */
internal class Heard(val engineRuns: Boolean, val shaping: Boolean, val limiting: Boolean, val outputRate: Int?, val outputChannels: Int?)

/**
 * The player under every screen. It is asked and it answers on the main thread; files and the sound engine have one thread
 * of their own, so no screen ever waits for them and no two of them meet.
 */
internal object Player {
    val main = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val sound = newSingleThreadContext("Brio sound")
    private val saved = NSUserDefaults.standardUserDefaults
    private const val PLACE = "brio_position"

    // Main thread only.
    private val queue = PlayQueue()
    private val shown = MutableStateFlow(Now())
    val now: StateFlow<Now> get() = shown
    val position = PlaybackPosition()
    val tone = Kept("tone", ToneLevels.NEUTRAL, { it.encode() }, { ToneLevels.decode(it) })
    /** Something the listener should know, in plain words. */
    val message = MutableStateFlow<String?>(null)
    private var loaded: LocalSong? = null
    private var playing = false
    private var loading: Job? = null
    /** The sound of a song that is being opened while it still comes; the deck has it afterwards. */
    private var coming: ArrivingSound? = null
    /** The song stands still because the rest of it is still on its way. */
    private var dry = false
    /** Whether a song that is still on its way is to be heard when it is here. */
    private var wanted = false
    /** Playing when a call came in, so it may go on by itself afterwards. */
    private var waiting = false
    /** iOS stopped the engine under a paused song, so it has to be put in line again. */
    private var stale = false
    private var positionMs = 0L
    private var counted = false
    private var sleep: Sleep? = null
    private var sleeper: Job? = null
    private var watchers = 0

    // The sound thread only.
    private var deck: Deck = newDeck()
    private fun newDeck(): Deck = Deck(
        later = { work -> main.launch(sound) { work() } },
        onEnded = { run -> main.launch { if (run == deckRun()) ended() } },
        onMovedOn = { run, id -> main.launch { if (run == deckRun()) movedOn(id) } },
        onDry = { run, yes -> main.launch { if (run == deckRun()) { dry = yes; position.report(positionMs, isPlaying = playing && !dry); tell() } } },
        onBroken = { run, why -> main.launch { if (run == deckRun()) broken(why) } },
        onHeard = BrioSpectrum::observe,
    )
    private suspend fun deckRun() = withContext(sound) { deck.run }

    private lateinit var session: SoundSession
    private lateinit var lock: LockScreen

    /** Once, when the app starts. */
    fun start() {
        session = SoundSession(
            interrupted = { began, goOn -> main.launch { if (began) { waiting = playing; halt(); stale = true } else { if (waiting && goOn) go(); waiting = false } } },
            unplugged = { main.launch { halt() } },
            stopped = { rebuild -> main.launch { recover(rebuild) } },
        )
        lock = LockScreen(main, ::play, ::pause, ::toggle, ::next, ::previous, ::seek)
        main.launch { Settings.volume.flow.collect { level -> withContext(sound) { deck.volume(level) } } }
        shape()
        main.launch { while (true) { delay(250); if (playing) follow() } }
    }

    // ── What to play

    /** The library was read; what was on when the app was closed lies there again, silent. */
    fun libraryRead() {
        if (queue.songs.isEmpty()) {
            val left = Shelf.queue() ?: return
            queue.repeat = PlayQueue.Repeat.entries[left.repeat.coerceIn(0, 2)]
            val there = left.songs.filter { Library.has(it) }
            val at = left.songs.getOrNull(left.index)
            if (there.isEmpty()) return tell()
            queue.restore(there, there.indexOf(at).coerceAtLeast(0), left.shuffle)
            load(andPlay = false, atMs = if (at in there) saved.integerForKey(PLACE).toLong() else 0)
        } else lineUp()
    }

    fun play(songs: List<Song>, at: Int, from: String, type: PlaybackSourceType = PlaybackSourceType.BROWSE) {
        if (songs.isEmpty() || Party.on && !Party.leaveFirst()) return
        queue.start(songs, at.coerceIn(songs.indices), QueueSource(from, type))
        load(andPlay = true)
        keepQueue()
    }
    fun playShuffled(songs: List<Song>, from: String) {
        if (songs.isEmpty()) return
        queue.shuffle(true)
        play(songs, songs.indices.random(), from)
    }
    fun add(song: Song, next: Boolean) {
        if (Party.on) { message.value = "Songs on this device cannot be added to a party."; return }
        val first = queue.current == null
        queue.add(song, next)
        if (first) load(andPlay = false) else changed()
        message.value = if (next) "Plays next" else "Added to the queue"
    }

    // ── What a key does. In a party it asks the party, which answers for everybody.

    fun toggle() = if (playing || wanted) pause() else play()
    fun play() { if (Party.on) Party.key { play(positionMs) } else go() }
    fun pause() { if (Party.on) Party.key { pause(positionMs) } else halt() }
    fun next() { if (Party.on) Party.key { next() } else if (queue.next()) { load(andPlay = playing || wanted); keepQueue() } }
    /** Back to the start of a song that is under way, else to the one before, as everywhere. */
    fun previous() {
        if (Party.on) Party.key { previous() }
        else if (positionMs > 3_000 || !queue.previous()) place(0) else { load(andPlay = playing || wanted); keepQueue() }
    }
    fun seek(ms: Long) { if (Party.on) Party.key { seek(ms) } else place(ms) }
    fun jump(to: Int) { if (!Party.on && queue.jump(to)) { load(andPlay = true); keepQueue() } }

    fun setShuffle(on: Boolean) { queue.shuffle(on); changed() }
    /** 0 off, 1 one song, 2 all. */
    fun setRepeat(mode: Int) { queue.repeat = PlayQueue.Repeat.entries[mode.coerceIn(0, 2)]; changed() }
    fun remove(at: Int) { if (queue.remove(at)) changed() }
    fun remove(entries: Set<String>) { queue.songs.indices.reversed().filter { queue.songs[it].queueEntryId in entries }.forEach(queue::remove); changed() }
    fun move(from: Int, to: Int) { if (queue.move(from, to)) changed() }
    fun clear() { queue.clear(); changed() }

    /** Null switches it off; 0 is the end of this song. */
    fun sleepIn(minutes: Int?) {
        sleeper?.cancel()
        sleep = minutes?.let { Sleep(if (it == 0) null else com.music.bitchord.wallClock() + it * 60_000L) }
        sleep?.atMs?.let { sleeper = main.launch { delay(minutes!! * 60_000L); sleep = null; halt(); tell() } }
        lineUp()
        tell()
    }

    // ── Sound

    fun setTone(levels: ToneLevels) { tone.value = levels.clean(); shape() }
    /** The equalizer and the crossfeed as they are set now. */
    fun shape() {
        val levels = if (Settings.equalizer.value == Equalizer.TONE) tone.value else ToneLevels.NEUTRAL
        val tuning = if (Settings.equalizer.value == Equalizer.PARAMETRIC) BrioTuning(Settings.parametric.value) else null
        val across = Settings.crossfeed.value
        main.launch(sound) { deck.tone(levels); deck.shape(tuning, across) }
    }
    suspend fun heard(): Heard = withContext(sound) { val out = deck.outputFormat(); Heard(deck.engineRuns, deck.shaping, deck.limiting, out?.sampleRate?.toInt()?.takeIf { it > 0 }, out?.channelCount?.toInt()?.takeIf { it > 0 }) }

    /** Needles, speakers and lights read along only while something that shows them is on screen. */
    fun watched(yes: Boolean) {
        watchers = (watchers + if (yes) 1 else -1).coerceAtLeast(0)
        val on = watchers > 0
        main.launch(sound) { deck.listen(on) }
    }

    // ── For the party, which plays the listener's own copy

    val at: Long get() = positionMs
    val isPlaying: Boolean get() = playing || wanted
    val currentId: String? get() = queue.current?.videoId
    fun partyShows(song: Song, atMs: Long, play: Boolean) {
        queue.start(listOf(song), 0, QueueSource("Listen Together", PlaybackSourceType.BROWSE))
        queue.clear()
        load(andPlay = play, atMs = atMs)
    }
    fun partyPlaces(atMs: Long, play: Boolean) { if (loaded == null) { wanted = play; return }; place(atMs, play) }
    fun partyRests() { stop(); tell() }
    /** Back to what was on before the party. */
    fun partyOver() { stop(); queue.restore(emptyList(), 0, false); libraryRead(); tell() }

    // ── Inside

    private fun go() {
        if (loading != null) { wanted = true; return tell() }
        if (loaded == null) { if (queue.current != null) load(andPlay = true, atMs = positionMs); return }
        playing = true
        position.report(positionMs, isPlaying = !dry)
        tell()
        val again = stale
        val at = positionMs
        stale = false
        onDeck { session.ready(); if (again) deck.cue(at); deck.play() }
    }

    private fun halt() {
        wanted = false
        if (!playing) return tell()
        playing = false
        tell()
        val seeks = position.seeks
        main.launch {
            val at = withContext(sound) { deck.positionMs().also { deck.pause() } }
            if (playing || seeks != position.seeks) return@launch
            positionMs = at ?: positionMs
            position.report(positionMs, isPlaying = false)
            keepPlace()
            tell()
        }
    }

    private fun place(ms: Long, play: Boolean = playing) {
        val song = loaded ?: return
        val to = ms.coerceIn(0, song.durationMs)
        stale = false
        playing = play
        positionMs = to
        position.seeks++
        position.report(to, isPlaying = play)
        keepPlace()
        tell()
        onDeck { deck.cue(to); if (play) { session.ready(); deck.play() } else deck.pause() }
        lineUp()
    }

    private fun stop() {
        loading?.cancel()
        loading = null
        coming?.close()
        coming = null
        loaded = null
        playing = false
        wanted = false
        dry = false
        main.launch(sound) { deck.rest() }
    }

    private fun ended() {
        if (Party.on) return Party.ended()
        if (sleep?.atMs == null && sleep != null) { sleep = null; queue.next(); load(andPlay = false); return keepQueue() }
        if (queue.next(ended = true)) { load(andPlay = true); keepQueue() } else { halt(); place(0, false) }
    }

    /** The next song followed by itself, without a gap. */
    private fun movedOn(id: String) {
        val next = queue.upNext
        if (next?.queueEntryId != id) return ended()
        queue.next(ended = true)
        val file = Library.file(next) ?: return ended()
        begin(file, 0)
        playing = true
        position.seeks++
        position.report(0, isPlaying = true)
        tell()
        lineUp()
        keepQueue()
    }

    private fun begin(file: LocalSong, atMs: Long) {
        loaded = file
        positionMs = atMs
        counted = false
        val format = file.format
        BrioLooks.display(if (format.codec == "pcm") "pcm_" else format.codec, format.sampleRateHz, format.channels)
        NerdStats.onTrackTransition(file.song.videoId)
        NerdStats.publish(NerdStats.Snapshot(
            mimeType = when (format.codec) { "flac" -> "audio/flac"; "alac" -> "audio/alac"; "pcm" -> "audio/raw"; "aac" -> "audio/mp4a-latm"; "mp3" -> "audio/mpeg"; else -> null },
            // Of a file that is mostly sound, so a large cover makes it a little too high.
            bitrateKbps = if (file.durationMs > 0 && format.bytes > 0) (format.bytes * 8 / file.durationMs).toInt() else null, bitrateProvenance = TelemetryProvenance.DERIVED,
            sampleRateHz = format.sampleRateHz, channels = format.channels, bitDepth = format.bits.takeIf { it > 0 }, mediaId = file.song.videoId,
        ), NerdStats.currentGeneration)
    }

    private fun load(andPlay: Boolean, atMs: Long = 0) {
        loading?.cancel()
        loading = null
        coming?.close()
        coming = null
        dry = false
        val song = queue.current ?: return
        PrivateServer.only(setOf(song.videoId))
        stale = false
        val file = Library.file(song)
        if (file != null) return put(file, andPlay, atMs)
        positionMs = atMs
        if (!song.videoId.startsWith(SubsonicServer.SONG)) return refuse("${song.title} is not in Brio's folder any more.")
        // From the private server: silent until enough of it is here.
        loaded = null
        playing = false
        wanted = andPlay
        position.seeks++
        position.report(atMs, isPlaying = false)
        main.launch(sound) { deck.rest() }
        loading = main.launch {
            val came = try { Library.stream(song) { coming = it } ?: Library.fetch(song).also { coming = null } } catch (e: CancellationException) { throw e } catch (e: Exception) { loading = null; return@launch refuse(e.message ?: "The server did not answer") }
            val sound = coming
            loading = null
            coming = null
            put(came, wanted, positionMs, sound)
            // As soon as all of it is here, the next one may come.
            if (sound != null) { runCatching { Library.fetch(song) }; if (loaded === came) lineUp() }
        }
        tell()
    }

    /** The rest of a song did not come after every try. It stays where it is, and the play key tries again from there. */
    private fun broken(why: String) {
        position.report(positionMs, isPlaying = false)
        keepPlace()
        refuse(why)
    }

    private fun refuse(why: String) {
        stop()
        message.value = why
        tell()
    }

    private fun put(file: LocalSong, andPlay: Boolean, atMs: Long, sound: ArrivingSound? = null) {
        wanted = false
        playing = andPlay
        dry = sound != null
        begin(file, atMs.coerceIn(0, file.durationMs))
        val at = positionMs
        position.seeks++
        position.report(at, isPlaying = andPlay && !dry)
        tell()
        val id = queue.current?.queueEntryId ?: file.song.videoId
        onDeck { deck.load(id, at) { sound ?: FileSound(file.url) }; if (andPlay) { session.ready(); deck.play() } }
        lineUp()
    }

    /** Tells the deck what comes after this song, and fetches it when it lies on the server; not before this one is here. */
    private fun lineUp() {
        val next = queue.upNext.takeUnless { Party.on || sleep != null && sleep?.atMs == null }
        val file = next?.let(Library::file)
        val id = next?.queueEntryId
        main.launch(sound) { deck.following(id.takeIf { file != null }, file?.url) }
        PrivateServer.only(setOf(loaded?.song?.videoId, queue.current?.videoId, next?.videoId))
        if (loaded == null || queue.current?.let { it.videoId.startsWith(SubsonicServer.SONG) && Library.file(it) == null } == true) return
        if (next != null && file == null && next.videoId.startsWith(SubsonicServer.SONG)) main.launch {
            if (runCatching { Library.fetch(next) }.isSuccess && queue.upNext?.queueEntryId == id && Library.file(next) != null) lineUp()
        }
    }

    /** What the engine refuses is said, and shown as not playing: the screen never disagrees with the sound. */
    private fun onDeck(work: () -> Unit) {
        main.launch(sound) {
            val failed = runCatching(work).exceptionOrNull() ?: return@launch
            withContext(Dispatchers.Main) { playing = false; dry = false; message.value = failed.message ?: "The sound could not be started"; position.report(positionMs, isPlaying = false); tell() }
        }
    }

    private var keptAt = 0L
    private suspend fun follow() {
        val seeks = position.seeks
        val at = withContext(sound) { deck.positionMs() } ?: return
        if (!playing || seeks != position.seeks) return
        positionMs = at
        position.report(at, isPlaying = !dry)
        val song = loaded ?: return
        if (!counted && at >= minOf(30_000, song.durationMs / 2)) { counted = true; Shelf.played(song.song) }
        if (at - keptAt !in 0..5_000) keepPlace()
    }

    private fun keepPlace() { keptAt = positionMs; if (!Party.on) saved.setInteger(positionMs, PLACE) }
    private fun keepQueue() {
        if (Party.on) return
        val songs = queue.songs
        val at = queue.index
        val shuffle = queue.shuffle
        val repeat = queue.repeat.ordinal
        writing?.cancel()
        writing = main.launch { delay(400); withContext(slowWork) { Shelf.keepQueue(songs, at, shuffle, repeat) } }
    }
    private var writing: Job? = null

    /** Puts the song back where it was after iOS stopped the engine. */
    private fun recover(rebuild: Boolean) {
        val file = loaded ?: return
        val at = positionMs
        val on = playing
        val id = queue.current?.queueEntryId ?: file.song.videoId
        val level = Settings.volume.value
        val listens = watchers > 0
        val whole = Library.file(file.song)
        fun renewed() { runCatching { deck.close() }; deck = newDeck().apply { volume(level); listen(listens) } }
        if (rebuild && whole == null) {
            main.launch(sound) { renewed() }
            shape()
            return load(on, at)
        }
        onDeck {
            if (rebuild) {
                renewed()
                deck.load(id, at) { FileSound(whole!!.url) }
            } else if (deck.engineRuns) return@onDeck else deck.cue(at)
            if (on) { session.ready(); deck.play() }
        }
        shape()
        lineUp()
    }

    private fun changed() { lineUp(); keepQueue(); tell() }

    fun tell() {
        val song = queue.current
        val file = loaded
        val ms = file?.durationMs ?: song?.durationMillis() ?: 0
        shown.value = Now(
            song, ms, playing, loading != null || dry, file?.format, queue.songs, queue.index,
            if (Party.on) Party.hasNext else queue.hasNext, song != null, queue.shuffle, queue.repeat.ordinal, sleep,
        )
        lock.show(song, ms, positionMs, playing && !dry)
        hold(loading != null && wanted || playing && dry)
    }

    private var needed = false
    private var task = UIBackgroundTaskInvalid
    /** While music is awaited and none is heard, iOS would soon stop the app in the background; it gives about half a minute when asked. */
    private fun hold(on: Boolean) {
        if (on == needed) return
        needed = on
        // A moment longer, until the engine really runs.
        if (!on) main.launch { delay(1_000); if (!needed) letGo() }
        else if (task == UIBackgroundTaskInvalid) task = UIApplication.sharedApplication.beginBackgroundTaskWithExpirationHandler(::letGo)
    }
    private fun letGo() { if (task != UIBackgroundTaskInvalid) UIApplication.sharedApplication.endBackgroundTask(task); task = UIBackgroundTaskInvalid }
}
