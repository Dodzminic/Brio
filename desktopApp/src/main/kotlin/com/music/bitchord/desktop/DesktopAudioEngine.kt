package com.music.bitchord.desktop

import com.music.bitchord.data.model.Song
import com.music.bitchord.desktop.connect.DataPreferences
import com.music.bitchord.desktop.connect.FormatCheck
import com.music.bitchord.data.settings.AutomixPerformanceMode
import com.music.bitchord.data.settings.MixBlend
import com.music.bitchord.data.settings.SmartAnalysis
import com.music.bitchord.data.settings.TrackAnalysisState
import com.music.bitchord.data.settings.TransitionWindow
import com.music.bitchord.playback.EqCurve
import com.music.bitchord.playback.TransitionFilter
import com.music.bitchord.playback.smart.CrossfadeMode
import com.music.bitchord.playback.smart.TransitionPlan
import com.music.bitchord.playback.smart.TransitionStyle
import com.music.bitchord.playback.smart.TransitionTrackInfo
import com.music.bitchord.playback.smart.echoTailSeconds
import com.music.bitchord.playback.smart.planTransition
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.ceil

/** Playback, decoded here rather than behind JavaFX. */
/**
 * Interleaved samples the blend has fed the incoming decoder, as that track's own elapsed time.
 *
 * A crossfade plays the incoming track underneath the outgoing one for the whole fade, so by the
 * time it becomes current it is already seconds in. Reporting its start instead left the scrubber
 * and the lyrics a fade-length behind the audio — words arriving late, fixable only by dragging
 * the scrubber.
 */
internal fun blendElapsedUs(samples: Long, channels: Int, sampleRate: Int): Long {
    if (sampleRate <= 0 || channels <= 0 || samples <= 0L) return 0L
    return (samples / channels) * 1_000_000L / sampleRate
}

/**
 * Output frames the playing copy still has to write before a better copy cued at [spliceUs] takes
 * over; 0 once it is due. [nextUs] is the source position the next written frame carries.
 */
internal fun framesUntilSplice(nextUs: Long, spliceUs: Long, usPerFrame: Double): Long =
    if (spliceUs <= nextUs || usPerFrame <= 0.0) 0L else ceil((spliceUs - nextUs) / usPerFrame).toLong()

/** Samples (across all channels) a copy cued at [spliceUs] drops to catch up with [nextUs]. */
internal fun samplesToCatchUp(nextUs: Long, spliceUs: Long, sampleRate: Int, channels: Int): Long =
    if (nextUs <= spliceUs || sampleRate <= 0 || channels <= 0) 0L
    else ((nextUs - spliceUs) * sampleRate + 500_000L) / 1_000_000L * channels

class DesktopPlaybackEngine internal constructor(
    private val onEnded: () -> Unit,
    private val onCrossfaded: (Song) -> Unit,
    private val sink: DesktopAudioSink,
) {
    constructor(onEnded: () -> Unit, onCrossfaded: (Song) -> Unit = {}) : this(onEnded, onCrossfaded, DesktopAudioSink())

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(DesktopPlaybackState())
    val state: StateFlow<DesktopPlaybackState> = _state.asStateFlow()

    /** Automix's evidence. */
    private val analyzer = DesktopTrackAnalyzer(
        performance = { automixPerformance },
        // Automix is off in a party, so whatever was queued for it before the party began is
        // dropped rather than run to completion.
        stopped = { DesktopListenTogether.state.value.inParty },
    )
    private val commands = ConcurrentLinkedQueue<Command>()
    private val running = AtomicBoolean(true)

    // The output sheet changes the persisted mixer directly. Observe that single source of truth
    // here so both the shared main-player sheet and the desktop settings dialog move the live
    // stream, on Windows and Linux alike.
    private var observedOutputDevice = DesktopAudioDevices.selected.value
    private val outputDeviceJob = scope.launch {
        DesktopAudioDevices.selected.collect { selected ->
            if (selected != observedOutputDevice) {
                observedOutputDevice = selected
                commands += Command.Reconfigure
            }
        }
    }

    init {
        // Keeps Windows awake while this engine plays; released on pause, stop and [release].
        scope.launch { DesktopPower.follow(state.map { it.isPlaying }) }
        // Windows' endpoint watcher bumps the same signal from the OS's own push; Linux asks the
        // kernel on a poll — see [DesktopLinuxAudioWatcher]. A device change reconfigures a
        // playing line only when the line was opened on a per-device mixer that is no longer
        // there; the plain `default` mixer follows the desktop's routing on its own under
        // PipeWire, so it needs no help.
        DesktopLinuxAudioWatcher.ensureStarted()
        scope.launch {
            DesktopAudioDevices.changes.collect {
                if (DesktopPlatform.isWindows) return@collect // its native side moves the stream itself
                observedOutputDevice.let { chosen ->
                    if (chosen != DesktopAudioDevices.SYSTEM_DEFAULT &&
                        DesktopAudioDevices.mixerFor(chosen) == null
                    ) {
                        // The stored device is gone: fall back to the system default rather than
                        // leaving playback pointed at a mixer that no longer exists.
                        DesktopAudioDevices.select(DesktopAudioDevices.SYSTEM_DEFAULT)
                        observedOutputDevice = DesktopAudioDevices.SYSTEM_DEFAULT
                        commands += Command.Reconfigure
                    }
                }
            }
        }
    }

    /** The song played to its very end and the next one follows on by itself, without [onEnded]. */
    @Volatile var onPlayedOut: () -> Unit = {}

    private var resolveJob: Job? = null
    private var upgradeJob: Job? = null
    private var nextResolveJob: Job? = null

    /** What the listener set. [playbackSpeed] and its kin are what is used, which Pure Mode overrides. */
    @Volatile private var chosenSpeed = 1f
    private val pure: Boolean get() = DesktopPureMode.active.value
    private val playbackSpeed: Float get() = if (pure) 1f else chosenSpeed
    @Volatile private var volume = 1f
    @Volatile private var paused = true
    // Volatile, every one of them: these are set from the UI thread when a setting changes and read
    // from the audio thread on the next block.
    @Volatile private var chosenQuality = "HIGH"

    /** What sources are asked for now: the listener's choice, or less while Windows says the connection is metered. */
    private val audioQuality: String
        get() = DesktopMusicSources.ceiling(chosenQuality).let { if (it.name == chosenQuality) DataPreferences.limited(it).name else chosenQuality }
    @Volatile private var chosenCrossfade = 0
    @Volatile private var chosenAutomix = false
    /** Whether a manual skip may blend into the next track instead of cutting; see [transitionSecondsFor]. */
    @Volatile private var chosenSkipMix = false
    private val crossfadeSeconds: Int get() = if (pure) 0 else chosenCrossfade
    private val automixEnabled: Boolean get() = chosenAutomix && !pure
    private val skipMixEnabled: Boolean get() = chosenSkipMix && !pure
    /**
     * Apple-style Automix phrase length in bars: 0 leaves the adaptive planner in
     * charge, 8 or 16 asks the shared planner for a mix of exactly that many bars.
     */
    @Volatile private var automixPhraseBars = 0
    @Volatile private var nextSong: Song? = null

    /** [nextSong]'s downloaded file, when it has one, for its analysis. */
    @Volatile private var nextLocalStream: DesktopStream? = null

    /**
     * The track whose incoming deck is open and ready to blend into, read from outside the audio
     * thread only to answer [beginSkipMix] — a manual skip can only mix when this already names the
     * song being skipped to. It is set when a [Command.Upcoming] lands and cleared once the deck is
     * promoted, flushed or dropped.
     */
    @Volatile private var nextDeckOpenId: String? = null

    /** Whether that deck is DSD going out as it is, which cannot be blended into. */
    @Volatile private var nextDeckDop = false

    /** Whether a blend is currently running, so a second skip cannot interrupt one at its seam. */
    @Volatile private var blendActive = false

    /**
     * A [nextSong] an addon may serve, not yet resolved: it is held until the transition into it
     * is close, then armed by [armAddonUpcoming].
     */
    private val awaitingArm = java.util.concurrent.atomic.AtomicReference<Song?>(null)
    private var retryingSongId: String? = null

    /** Owned by the audio thread once handed over; never touched from outside. */
    private class Track(
        val song: Song,
        val decoder: DesktopDecodeAhead,
        val stream: DesktopStream,
        /**
         * Where in this track its first rendered sample sits.
         *
         * A `var` because Automix moves it: cueing the incoming track to a downbeat seeks its
         * decoder, and a position published against an unmoved start is short by the whole cue.
         */
        var startUs: Long,
        var replayGain: DesktopVolumeLeveling.Tags? = null,
        /** How it is being sent, for a DSD file; null for everything else. */
        val dsdPlan: DesktopDsd.Plan? = null,
    ) {
        /** Its samples are DSD bits, which nothing between here and the device may touch. */
        val dop: Boolean get() = decoder.outputFormat.dop

        var finished = false

        /** Compared with the copy playing and found to be the same recording; see [alignToPlaying]. */
        var verified = false
        /** How much later the same moment sits in this copy than in the one it takes over from. */
        var alignUs = 0L
        /** On top of [replayGain]: keeps an upgraded song as loud as it was. */
        var trimDb = 0f
        /** The level its last block went out at, so a change can start from there. */
        var playedGain = Float.NaN
        /** The end of the copy before it, still fading out underneath. */
        var join: DesktopUpgradeJoin.Blend? = null
        /** The rest of a block cut short at a handover, ready to play. */
        var leftover: FloatArray? = null

        /** Where the copy playing hands over to this one, on the playing copy's clock. */
        val spliceUs: Long get() = startUs - alignUs

        /** The level applied to it in dB, or null when it is left alone. */
        fun levelDb(): Float? {
            if (DesktopPureMode.active.value || dop) return null
            val gain = DesktopVolumeLeveling.gainDb(replayGain, song.videoId)
            return if (trimDb == 0f) gain else (gain ?: 0f) + trimDb
        }

        /** Drops what was rendered for an output or a position that is gone. */
        fun dropRendered() {
            join = null
            leftover = null
        }
        var tempo: DesktopTempoBuffer? = null
        var tempoRate = 1.0
        var tempoEaseStep = 0.0
        var tempoEaseEveryFrames = 0L
        var tempoEaseNextFrame = Long.MAX_VALUE
        var tempoOutputFrames = 0L
        /** The stretch has eased out and [tempo] is only playing off what it still held. */
        var tempoDrained = false
        /** Brings this track to the output stream's rate, when the two differ; see [readSource]. */
        var converter: DesktopRateConverter? = null

        /** Back to the decoder at the listener's speed, dropping any beatmatch stretch. */
        fun dropTempo() {
            // The converter's history is from before whatever moved the decoder.
            converter = null
            dropRendered()
            tempo = null
            tempoRate = 1.0
            tempoEaseStep = 0.0
            tempoEaseNextFrame = Long.MAX_VALUE
            tempoDrained = false
        }
    }

    private sealed interface Command {
        class Start(val track: Track, val playWhenReady: Boolean) : Command
        /** Replaces only the playing deck; a quality upgrade must not discard the prepared next deck. */
        class ReplaceCurrent(val track: Track, val playWhenReady: Boolean) : Command
        class Upcoming(val track: Track) : Command
        /** [old], opened again for an output that changed; see [replan]. */
        class Replanned(val old: Track, val track: Track) : Command
        /** A better copy of the incoming track, found after it was opened; see [upgradeIncoming]. */
        class ReplaceUpcoming(val track: Track) : Command
        class SeekTo(val millis: Long) : Command
        /** Blend into the already-prepared next track right now, over [fadeSeconds]. */
        class MixNow(val fadeSeconds: Int) : Command
        data object ClearUpcoming : Command
        data object Reconfigure : Command
        data object Flush : Command
    }

    private val thread = Thread(::pump, "BitChord-Audio").apply {
        isDaemon = true
        priority = Thread.NORM_PRIORITY + 2
        start()
    }

    // ---- the surface the application uses -------------------------------

    fun load(song: Song, playWhenReady: Boolean = true, startAtMs: Long = 0L) {
        retryingSongId = null
        loadInternal(
            song,
            playWhenReady,
            excludedSourceId = refusedSources[song.videoId],
            startAtMs = startAtMs.coerceAtLeast(0L),
        )
    }

    /**
     * Sources that handed over a URL they could not actually serve, by track.
     *
     * Remembered for the session, not just for the retry: without it every play of the same track
     * asks the same dead source again and waits for it to fail before falling back.
     */
    private val refusedSources = ConcurrentHashMap<String, String>()

    private fun loadInternal(
        song: Song,
        playWhenReady: Boolean,
        excludedSourceId: String? = null,
        startAtMs: Long = 0L,
        /** Why the first attempt failed, when this call is the retry. */
        priorFailure: Throwable? = null,
    ) {
        resolveJob?.cancel()
        nextResolveJob?.cancel()
        upgradeJob?.cancel()
        commands += Command.Flush
        searchingBetterFor = null
        quietSearchFor = null
        losslessNextFor = null
        incomingSearchingFor = null
        _state.value = DesktopPlaybackState(song = song, volume = volume, isLoading = true)
        resolveJob = scope.launch {
            // Only when the file is really there: a download record can outlive the file it names,
            // and handing the decoder a path that is not there fails as "could not open stream"
            // with nothing to say why. A missing one falls through to the sources instead.
            // The plain path, not a file:// URI. FFmpeg does not percent-decode what it is given,
            // so a URI for "Justin Bieber - Peaches (feat. …).m4a" sent it looking for a file
            // literally named "Justin%20Bieber%20-%20…" and it answered ENOENT for a file that was
            // sitting right there.
            val localUrl = DesktopDownloadManager.savedFile(song)?.toAbsolutePath()?.toString()
            // A file from Local Music exists nowhere else: no source can stand in for it, so a
            // deleted file or an unplugged drive is said as such instead of searched for online.
            if (localUrl == null && song.videoId.startsWith("local:")) {
                DesktopTrackLog.log("local file missing for '${song.title}'")
                _state.value = DesktopPlaybackState(
                    song = song,
                    volume = volume,
                    error = "This file can't be found. If it is on a removable drive, plug it in and try again.",
                )
                return@launch
            }
            if (localUrl == null) DataPreferences.refresh()
            val ahead = if (localUrl == null && excludedSourceId == null) foundAhead(song) else null
            val resolved = (
                (localUrl?.let(::DesktopStream) ?: ahead)?.let { Result.success(DesktopLiveResolution(it)) }
                    ?: DesktopMusicSources.resolveLive(song, audioQuality, excludedSourceId)
                ).map { applyUpgradeChoice(song, it) }
            // A newer load cancelled this one while it resolved. Its result, a failure included (the
            // cancellation itself comes back as one), is not this player's state any more: written
            // anyway, it put the old song and a "was cancelled" error over the one now playing.
            if (!isActive) {
                resolved.getOrNull()?.pendingSubstitute?.cancel()
                return@launch
            }
            resolved.fold(
                onSuccess = { live ->
                    val opened = openTrack(song, live.stream, startAtMs)
                    if (!isActive) {
                        opened.getOrNull()?.decoder?.close()
                        live.pendingSubstitute?.cancel()
                        return@launch
                    }
                    opened.fold(
                        onSuccess = { track ->
                            // Only while the badge can come true: a song that may not change copy
                            // still finishes its search, for the next time it is played.
                            searchingBetterFor = song.videoId.takeIf {
                                live.pendingSubstitute != null &&
                                    DesktopQualityUpgrade.midSongAllowed(DesktopQualityUpgrade.mode.value, sink.wantsExclusive)
                            }
                            quietSearchFor = song.videoId.takeIf { live.pendingSubstitute != null && searchingBetterFor == null }
                            commands += Command.Start(track, playWhenReady)
                            live.pendingSubstitute?.let { watchForUpgrade(song, it) }
                        },
                        onFailure = { failure ->
                            if (ahead != null) {
                                // Most likely an address that expired while it waited: nothing
                                // against the source, so it is asked again like any other.
                                DesktopTrackLog.log("the copy of '${song.title}' found ahead would not open: ${failure.message}")
                                DesktopUpgradeAhead.forget(song)
                                loadInternal(song, playWhenReady, startAtMs = startAtMs)
                            } else {
                                retryAfterFailure(song, playWhenReady, live.stream, failure)
                            }
                        },
                    )
                },
                onFailure = { failure ->
                    val reported = priorFailure ?: failure
                    _state.value = DesktopPlaybackState(
                        song = song,
                        volume = volume,
                        error = reported.message ?: "Playback failed",
                    )
                },
            )
        }
    }

    /** The copy of [song] the look-ahead found, if it is still good; see [DesktopUpgradeAhead]. */
    private fun foundAhead(song: Song): DesktopStream? =
        DesktopUpgradeAhead.find(song, audioQuality)?.also {
            DesktopTrackLog.log(
                "'${song.title}' starts on ${it.format.summary.ifBlank { "the copy" }} found ahead, " +
                    "from ${DesktopMusicSources.sourceNameFor(it)}",
            )
        }

    /** Finds better copies of the [songs] to come, so each starts on one. */
    suspend fun lookAhead(songs: List<Song>) = withContext(Dispatchers.IO) {
        DataPreferences.refresh()
        DesktopUpgradeAhead.prepare(songs, audioQuality)
    }

    /** Opens a decoder on [stream], off the audio thread. */
    private suspend fun openTrack(song: Song, stream: DesktopStream, startAtMs: Long, dopFailed: String? = null): Result<Track> =
        withContext(Dispatchers.IO) {
            val decoder = DesktopAudioDecoder()
            decoder.open(
                url = stream.url,
                headers = stream.headers,
                // Float throughout: the processors work in it and the sink converts once, at the
                // end.
                requested = DesktopPcmFormat(44_100, 2, bytesPerSample = 4, isFloat = true),
                windowed = stream.windowedReads,
                transport = stream.transport,
                segment = DesktopCueSheet.segmentOf(song.videoId).takeIf { stream.isLocalFile },
                dsd = { source ->
                    DesktopDsd.plan(
                        source.sampleRateHz ?: 0, source.codec, source.channels, DesktopDsd.pcmRate.value,
                        DesktopDsd.currentOutput(sink.wantsExclusive, volume, playbackSpeed, dopFailed),
                    ).also { plan ->
                        DesktopTrackLog.log("'${song.title}' is ${source.codecLabel}: ${if (plan.dop) "DoP" else "PCM"} at ${plan.sampleRate} Hz${plan.note?.let { " ($it)" } ?: ""}")
                    }
                },
            ).map {
                if (startAtMs > 0) decoder.seek(startAtMs * 1_000)
                FormatCheck.note(stream, decoder.measuredFormat)
                // From here the decoder belongs to its own read-ahead thread: the audio thread only
                // ever takes what has already been decoded, so a slow network read is not a gap.
                val ahead = DesktopDecodeAhead(
                    source = decoder,
                    outputFormat = decoder.outputFormat,
                    durationUs = decoder.durationUs,
                    measuredFormat = decoder.measuredFormat,
                    name = "BitChord-Decode ${song.title.take(24)}",
                    startUs = startAtMs * 1_000,
                )
                val tags = decoder.replayGainTags ?: stream.takeIf { it.isLocalFile }?.let {
                    runCatching { DesktopVolumeLeveling.measuredTags(java.nio.file.Path.of(it.url), DesktopCueSheet.segmentOf(song.videoId)) }.getOrNull()
                }
                Track(song, ahead, stream, startAtMs * 1_000, tags, decoder.dsdPlan)
            }.onFailure { decoder.close() }
        }

    /**
     * A source that cannot actually be decoded is struck off and the track asked for again, once.
     */
    private fun retryAfterFailure(song: Song, playWhenReady: Boolean, stream: DesktopStream, failure: Throwable) {
        if (retryingSongId != song.videoId) {
            retryingSongId = song.videoId
            DesktopTrackLog.log("could not decode '${song.title}' from ${DesktopMusicSources.sourceNameFor(stream)}: ${failure.message}")
            stream.sourceId?.let { refusedSources[song.videoId] = it }
            loadInternal(song, playWhenReady, excludedSourceId = stream.sourceId, priorFailure = failure)
        } else {
            _state.value = DesktopPlaybackState(
                song = song,
                volume = volume,
                error = "Could not play this track: ${failure.message}",
            )
        }
    }

    /**
     * The second look: a track that started on YouTube because the other sources were still
     * searching gets swapped once one of them answers.
     */
    private fun watchForUpgrade(song: Song, pending: Deferred<DesktopStream?>) {
        upgradeJob = scope.launch {
            try {
                if (take(song, runCatching { pending.await() }.getOrNull())) return@launch
                // The live race takes the first copy that beats YouTube, so a slower lossless
                // source can still be searching when a lossy one wins — and a source that failed
                // that minute may answer properly now. Android asks again; so does this.
                repeat(LOSSLESS_FOLLOW_UPS) {
                    val current = _state.value
                    if (current.song?.videoId != song.videoId) return@launch
                    if (current.streamFormat?.isLossless == true) return@launch
                    if (current.streamFormat?.isDolbyAtmos == true) return@launch
                    if (!DesktopMusicSources.ceiling(audioQuality).wantsLossless) return@launch
                    val playing = DesktopStream(url = "", format = current.streamFormat ?: DesktopStreamFormat(), sourceId = current.streamSourceId)
                    if (take(song, DesktopMusicSources.upgradeFor(song, playing, audioQuality))) return@launch
                }
                DesktopTrackLog.log("no better copy of '${song.title}' was found")
            } finally {
                // Settled either way: the badge stops saying "upgrading" the moment the search
                // stops, never on a timer.
                // Only this song's: by now the queue may have blended on to another whose own
                // search is still running.
                if (searchingBetterFor == song.videoId) searchingBetterFor = null
                if (quietSearchFor == song.videoId) quietSearchFor = null
                _state.update {
                    if (it.song?.videoId == song.videoId) {
                        it.copy(searchingBetter = false, betterCopy = betterCopyOf(song.videoId))
                    } else {
                        it
                    }
                }
            }
        }
    }

    /**
     * Direct Source Stream: holds the start of a song a little while for the better copy. Not in a
     * party, where everyone else would be waiting for this computer. Otherwise the search carries on
     * behind the song.
     */
    private suspend fun applyUpgradeChoice(song: Song, live: DesktopLiveResolution): DesktopLiveResolution {
        val pending = live.pendingSubstitute ?: return live
        if (DesktopQualityUpgrade.mode.value != QualityUpgrade.WAIT || DesktopListenTogether.state.value.inParty) return live
        val better = kotlinx.coroutines.withTimeoutOrNull(DesktopQualityUpgrade.WAIT_MS) {
            runCatching { pending.await()?.let { FormatCheck.verified(it) } }.getOrNull()
        }
        return when {
            better != null && DesktopMusicSources.worthSwapping(better.format, live.stream.format) -> {
                DesktopTrackLog.log("waited for ${better.format.summary} of '${song.title}' before starting")
                DesktopLiveResolution(better)
            }
            better == null && pending.isActive -> {
                // Not ready in time: start now, and let the search finish for the next time it plays.
                DesktopTrackLog.log("better copy of '${song.title}' not ready in ${DesktopQualityUpgrade.WAIT_MS / 1000}s; starting on what was found")
                live
            }
            else -> DesktopLiveResolution(live.stream)
        }
    }

    /** Swaps [better] in when it is worth the break, and says whether the question is settled. */
    private suspend fun take(song: Song, offered: DesktopStream?): Boolean {
        if (offered == null) return false
        // One that has passed off compressed audio as lossless before is measured before anything else.
        val trusted = !offered.format.isLossless || FormatCheck.believed(offered)
        var better = if (trusted) offered else FormatCheck.verified(offered) ?: return false
        val current = _state.value
        if (current.song?.videoId != song.videoId) return true
        if (!DesktopMusicSources.worthSwapping(better.format, current.streamFormat)) {
            DesktopTrackLog.log(
                "keeping '${song.title}' on what is playing — " +
                    "${DesktopMusicSources.sourceNameFor(better)} offered nothing better",
            )
            return false
        }
        val upgrade = DesktopQualityUpgrade.mode.value
        val leftMs = current.durationMs - current.positionMs
        val notNow = when {
            !DesktopQualityUpgrade.midSongAllowed(upgrade, sink.wantsExclusive) ->
                upgrade.label + if (sink.wantsExclusive) ", WASAPI Exclusive" else ""
            current.durationMs > 0 && leftMs < MIN_LEFT_MS -> "the song is nearly over"
            else -> null
        }
        if (notNow != null) {
            // Kept for the next time, once it is known to be what its source says.
            if (trusted) better = FormatCheck.verified(better) ?: return false
            if (!DesktopMusicSources.worthSwapping(better.format, current.streamFormat)) return false
            DesktopUpgradeAhead.remember(song, better, audioQuality)
            if (better.format.isLossless) losslessNextFor = song.videoId
            DesktopTrackLog.log(
                "found ${better.format.summary.ifBlank { "a better copy" }} of '${song.title}'; " +
                    "not switching mid-song ($notNow)",
            )
            return true
        }
        DesktopTrackLog.log(
            "upgrading '${song.title}' to ${better.format.summary.ifBlank { "another rendition" }}" +
                " from ${DesktopMusicSources.sourceNameFor(better)}",
        )
        // The song starts on it the next time it is played, unless the swap turns it down.
        DesktopUpgradeAhead.remember(song, better, audioQuality)
        swapStream(song, better, current.positionMs, automatic = true)
        // Found out just now: the other sources are worth asking after all.
        return !trusted || !better.format.isLossless || FormatCheck.believed(better)
    }

    /**
     * Re-opens the current track on a different stream, carrying the playhead over. An [automatic]
     * change has to prove it is the same recording first; one the listener asked for does not.
     */
    // Suspends until the copy is handed to the audio thread or turned down, so the "upgrading"
    // badge, cleared when the upgrade search returns, stays up while the copy is still opening.
    internal suspend fun swapStream(song: Song, stream: DesktopStream, positionMs: Long, automatic: Boolean) {
        run {
            val openStarted = System.nanoTime()
            // Not cancelled mid-open: a copy opened and then dropped would keep its decoder thread.
            // A cancel lands in the cue below, which closes it.
            withContext(kotlinx.coroutines.NonCancellable) { openTrack(song, stream, positionMs) }.fold(
                onSuccess = { track ->
                    DesktopTrackLog.log(
                        "  opened the new copy in ${(System.nanoTime() - openStarted) / 1_000_000}ms; " +
                            "bringing it to ${_state.value.positionMs / 1000}s",
                    )
                    val refused = try {
                        if (automatic && !asGoodAsSaid(stream, track)) {
                            CueRefusal.NOT_BETTER
                        } else if (automatic) {
                            // Aimed again once if the listener seeks away while the two are compared.
                            // And once more, later in the song, if a quiet opening left it unsure.
                            val first = cueAtPlayhead(song, track, positionMs) ?: alignToPlaying(song, track)
                            if (first == CueRefusal.MISSED || (first == CueRefusal.UNSURE && laterInSong(song))) {
                                cueAtPlayhead(song, track, track.startUs / 1_000) ?: alignToPlaying(song, track)
                            } else {
                                first
                            }
                        } else {
                            cueAtPlayhead(song, track, positionMs)
                        }
                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                        // The song changed under it (the upgrade job is cancelled on every load).
                        track.decoder.close()
                        throw cancelled
                    }
                    val latest = _state.value
                    if (latest.song?.videoId != song.videoId) {
                        track.decoder.close()
                        return@fold
                    }
                    if (refused != null) {
                        // The old copy is still playing; it stays, rather than handing over to a
                        // copy that would go silent, stutter, or end the song early.
                        track.decoder.close()
                        // Nor should the song start on it next time.
                        if (automatic && refused != CueRefusal.MISSED) DesktopUpgradeAhead.forget(song)
                        DesktopTrackLog.log(
                            "the copy of '${song.title}' from ${DesktopMusicSources.sourceNameFor(stream)} " +
                                "${refused.logged}; keeping the one playing",
                        )
                        refused.shown?.let { shown -> _state.update { it.copy(error = shown) } }
                        return@fold
                    }
                    commands += Command.ReplaceCurrent(track, playWhenReady = latest.isPlaying)
                },
                onFailure = { failure ->
                    DesktopTrackLog.log(
                        "could not open the copy of '${song.title}' from " +
                            "${DesktopMusicSources.sourceNameFor(stream)}: ${failure.message}",
                    )
                    _state.update { it.copy(
                        error = "Could not switch version: ${failure.message ?: "that copy would not open"}",
                    ) }
                },
            )
        }
    }

    /** Whether what the decoder found in [track] still beats what is playing, whatever its source said. */
    private fun asGoodAsSaid(stream: DesktopStream, track: Track): Boolean {
        val measured = track.decoder.measuredFormat ?: return true
        if (stream.isDolbyAtmos) return true
        return DesktopMusicSources.worthSwapping(measured.copy(kbps = measured.kbps ?: stream.format.kbps), _state.value.streamFormat)
    }

    /**
     * Brings a freshly opened copy of the playing song to the live playhead with audio already
     * decoded, so the swap is heard as a seamless change, not a gap. Resolving and opening it can
     * take a few seconds, and reaching sound after a seek takes a network round trip of its own,
     * so the second try aims that far ahead. Before it is trusted, the first try also checks the
     * copy arrives at least as fast as it plays. Null when cued, else why it was turned down.
     */
    private suspend fun cueAtPlayhead(song: Song, track: Track, openedAtMs: Long): CueRefusal? {
        var cuedAtMs = openedAtMs
        var lastWaitMs = 0L
        repeat(CUE_ATTEMPTS) { attempt ->
            val live = _state.value
            if (live.song?.videoId != song.videoId) return CueRefusal.GONE
            // Aimed ahead, not at a guess of when the seek lands: the audio thread plays the old
            // copy up to this exact frame (or drops the difference) before it hands over.
            val wantedMs = live.positionMs + if (live.isPlaying && attempt > 0) lastWaitMs + CUE_LEAD_MS else 0L
            if (kotlin.math.abs(wantedMs - cuedAtMs) >= UPGRADE_RESEEK_THRESHOLD_MS) {
                val seekStarted = System.nanoTime()
                val sought = track.decoder.seek(wantedMs * 1_000)
                DesktopTrackLog.log(
                    "  cue ${attempt + 1}: seek to ${wantedMs}ms ${if (sought) "accepted" else "refused"} " +
                        "in ${(System.nanoTime() - seekStarted) / 1_000_000}ms",
                )
                track.startUs = wantedMs * 1_000
                cuedAtMs = wantedMs
            } else if (attempt > 0) {
                return null
            }
            val began = System.nanoTime()
            if (!withContext(Dispatchers.IO) { track.decoder.awaitAudio(CUE_TIMEOUT_MS) }) {
                DesktopTrackLog.log("  cue ${attempt + 1}: no audio within ${CUE_TIMEOUT_MS / 1000}s")
                return CueRefusal.SILENT
            }
            lastWaitMs = (System.nanoTime() - began) / 1_000_000
            DesktopTrackLog.log("  cue ${attempt + 1}: first audio after ${lastWaitMs}ms")
            if (attempt == 0) {
                val fillStarted = System.nanoTime()
                val keepsUp = withContext(Dispatchers.IO) { track.decoder.awaitFilled(KEEP_UP_MS) }
                DesktopTrackLog.log(
                    "  cue 1: ${DesktopDecodeAhead.AHEAD_SECONDS}s buffered " +
                        if (keepsUp) "in ${(System.nanoTime() - fillStarted) / 1_000_000}ms" else "not reached in ${KEEP_UP_MS}ms",
                )
                if (!keepsUp) return CueRefusal.TOO_SLOW
            }
        }
        return null
    }

    /**
     * Compares the cued [copy] with the audio playing, both already decoded, and sets it up to take
     * over at the same moment of the music and at the same loudness. Null when it is ready, else why
     * the song stays on the copy it has.
     */
    private suspend fun alignToPlaying(song: Song, copy: Track): CueRefusal? {
        val playing = current?.takeIf { it.song.videoId == song.videoId } ?: return CueRefusal.GONE
        val lengths = listOf(playing, copy).map { it.decoder.durationUs ?: 0L }
        if (lengths.all { it > 0 } && kotlin.math.abs(lengths[0] - lengths[1]) > MAX_LENGTH_DIFFERENCE_US) {
            DesktopTrackLog.log("  lengths differ: ${lengths[0] / 1_000}ms playing, ${lengths[1] / 1_000}ms offered")
            return CueRefusal.UNMATCHED
        }
        val lag = DesktopUpgradeJoin.MAX_LAG_US
        repeat(ALIGN_POLLS) {
            if (current !== playing) return CueRefusal.GONE
            // Moves on with the playing copy, whose read-ahead may not reach the cue yet.
            val playingUs = playing.decoder.positionUs()
            val from = maxOf(copy.startUs + lag, playingUs + ALIGN_MARGIN_US)
            val until = from + DesktopUpgradeJoin.WINDOW_US
            // A seek has taken the playing copy out of this one's reach.
            if (until + lag > copy.startUs + READ_AHEAD_US || copy.startUs - playingUs > 2 * READ_AHEAD_US) return CueRefusal.MISSED
            val old = playing.decoder.window(from, until)
            val new = if (old == null) null else copy.decoder.window(from - lag, until + lag)
            if (old != null && new != null) {
                val match = withContext(Dispatchers.Default) {
                    DesktopUpgradeJoin.compare(old, playing.decoder.outputFormat.sampleRate, new, copy.decoder.outputFormat.sampleRate)
                }
                DesktopTrackLog.log(
                    "  compared: ${(match.likeness * 100).toInt()}% alike, ${match.offsetUs / 1_000.0}ms apart, " +
                        "${"%.1f".format(java.util.Locale.ROOT, match.levelDb)} dB, at ${from / 1_000}ms",
                )
                if (!match.sameRecording) return if (match.unsure) CueRefusal.UNSURE else CueRefusal.UNMATCHED
                copy.alignUs = match.offsetUs
                // The level heard so far is kept: the new file's own tags would move it mid-song.
                copy.replayGain = playing.replayGain
                copy.trimDb = playing.trimDb + match.levelDb
                copy.verified = true
                return null
            }
            delay(ALIGN_POLL_MS)
        }
        return CueRefusal.MISSED
    }

    /** Waits for [SECOND_LOOK_MS] more of [song] to play. False when too little of it is left. */
    private suspend fun laterInSong(song: Song): Boolean {
        val from = _state.value.positionMs
        while (true) {
            val now = _state.value
            if (now.song?.videoId != song.videoId) return false
            if (now.durationMs - now.positionMs < MIN_LEFT_MS) return false
            // Either way: a seek has moved to other music just as well.
            if (kotlin.math.abs(now.positionMs - from) >= SECOND_LOOK_MS) return true
            delay(ALIGN_POLL_MS)
        }
    }

    /** Why a copy was not swapped in: what the log says, and what the player shows. */
    private enum class CueRefusal(val logged: String, val shown: String?) {
        GONE("was ready after the song changed", null),
        UNMATCHED("could not be confirmed as the same recording", null),
        UNSURE("was too unlike the one playing to be sure of", null),
        MISSED("could not be compared with the one playing in time", null),
        NOT_BETTER("is not the quality its source said", null),
        SILENT("gave no audio", "Could not switch version: that copy would not play"),
        TOO_SLOW(
            "arrives slower than it plays",
            "Stayed on this version: the connection is too slow for the better copy",
        ),
    }

    /** Re-opens the current track, keeping the playhead. */
    fun reloadCurrent(forceSourceRefresh: Boolean = false) {
        val current = _state.value
        val song = current.song ?: return
        if (forceSourceRefresh) DesktopAddonSource.clearCompletedTrackCalls()
        upgradeJob?.cancel()
        DesktopTrackLog.log(
            "re-opening '${song.title}' — pinned to the original: " +
                "${DesktopOriginalVersion.isPinned(song.videoId)}",
        )
        scope.launch {
            DesktopMusicSources.resolve(song, audioQuality).fold(
                onSuccess = { stream ->
                    if (_state.value.song?.videoId != song.videoId) return@fold
                    DesktopTrackLog.log("re-opened from ${DesktopMusicSources.sourceNameFor(stream)}")
                    swapStream(song, stream, current.positionMs, automatic = false)
                },
                onFailure = { failure ->
                    DesktopTrackLog.log("could not re-open '${song.title}': ${failure.message}")
                    _state.update { it.copy(
                        error = "Could not switch version: ${failure.message ?: "no source answered"}",
                    ) }
                },
            )
        }
    }

    fun togglePlayPause() {
        if (paused) play() else pause()
    }

    fun play() {
        paused = false
        // Pressing play is the answer to whatever stopped playback; the next failure says so again.
        _state.update { it.copy(isPlaying = true, error = null) }
    }

    fun pause() {
        paused = true
        _state.update { it.copy(isPlaying = false) }
    }

    fun seekTo(positionMs: Long) {
        // TEMP seek diagnostics: who asked, so a seek undone by a second one shows up.
        DesktopTrackLog.log(
            "seek requested: ${positionMs}ms (at ${_state.value.positionMs}ms) from " +
                Throwable().stackTrace.drop(1).take(6).joinToString(" < ") { "${it.fileName}:${it.lineNumber}" },
        )
        commands += Command.SeekTo(positionMs.coerceAtLeast(0))
    }

    fun setPlaybackSpeed(speed: Float) {
        chosenSpeed = speed.coerceIn(0.25f, 3.0f)
    }

    fun setVolume(value: Float) {
        volume = value.coerceIn(0f, 1f)
        sink.gain = volume
        _state.update { it.copy(volume = volume) }
    }

    /** Sets the source quality ceiling used the next time a track is resolved. */
    fun setAudioQuality(quality: String) {
        chosenQuality = quality.uppercase()
    }

    fun setCrossfadeSeconds(seconds: Int) {
        val wanted = seconds.coerceIn(0, MAX_CROSSFADE_SECONDS)
        if (wanted == chosenCrossfade) return
        chosenCrossfade = wanted
        if (crossfadeSeconds == 0 && !automixEnabled && !skipMixEnabled) prepareNext(nextSong)
    }

    /** Enables Android's separate Automix setting. */
    fun setAutomixEnabled(enabled: Boolean) {
        if (enabled == chosenAutomix) return
        chosenAutomix = enabled
        if (!enabled && crossfadeSeconds == 0 && !skipMixEnabled) prepareNext(nextSong)
    }

    /** Enables blending into the next track on a manual skip; see [beginSkipMix]. */
    fun setSkipMixEnabled(enabled: Boolean) {
        if (enabled == chosenSkipMix) return
        chosenSkipMix = enabled
        if (!enabled && !automixEnabled && crossfadeSeconds == 0) prepareNext(nextSong)
    }

    /**
     * Sets the Apple-style Automix phrase length. Only 8 or 16 bars are meaningful;
     * anything else (including 0) turns the fixed-phrase mix off and hands timing
     * back to the adaptive planner.
     */
    fun setAutomixPhraseBars(bars: Int) {
        automixPhraseBars = if (bars == 8 || bars == 16) bars else 0
    }

    /**
     * Asks the engine to blend into the already-prepared next track right now, rather than waiting
     * for the outgoing one to run out. Returns whether such a blend could be started — a manual
     * skip only mixes when the incoming deck for [nextVideoId] is already open (it is whenever
     * Automix or a Crossfade length is set) and no blend is already under way; otherwise the caller
     * does an ordinary cut, exactly as before. The mix itself runs on the audio thread; this just
     * queues it.
     */
    fun beginSkipMix(nextVideoId: String, fadeSeconds: Int): Boolean {
        if (blendActive || nextDeckOpenId != nextVideoId) return false
        // DSD can only be cut to, never mixed.
        if (nextDeckDop || current?.dop == true) return false
        commands += Command.MixNow(fadeSeconds.coerceIn(2, MAX_CROSSFADE_SECONDS * 2))
        return true
    }

    /** Resolves and prepares the next queue item without starting it. */
    fun prepareNext(song: Song?) {
        // Past the midpoint of a blend the player already shows the incoming song, and the app
        // answers that by asking for the track *after* it — which would clear the upcoming track
        // this blend is still playing. Held until the blend ends, and then carried out.
        synchronized(blendLock) {
            if (displaySwitched) {
                deferredNext = song
                hasDeferredNext = true
                return
            }
        }
        nextResolveJob?.cancel()
        clearUpcoming()
        if (song == null) return
        // A download plays from its file, here as in [loadInternal] — never from whichever source
        // would have answered for it.
        val local = DesktopDownloadManager.savedFile(song)?.toAbsolutePath()?.toString()?.let { DesktopStream(it) }
        // With nothing to mix, a song on this computer is still opened ahead, so it follows the last
        // one without a gap. One that has to be fetched is not: that would cost data for songs
        // that may never play, and ask an add-on before its turn.
        if (transitionSecondsFor(song) == 0 && local == null) return
        nextSong = song
        nextLocalStream = local
        // Measured on YouTube Opus (or the file) whatever will end up serving it, so Automix has
        // its analysis without anything being fetched from the source that will play it.
        if (automixEnabled && !song.isVideoOrigin) {
            analyzer.request(song, local, song.durationText.durationSeconds())
        }
        if (local == null && DesktopMusicSources.mayServeFromAddon(song)) {
            // Android does not read an addon's track ahead; it is asked for a stream only once the
            // track is about to play. Held here and armed shortly before the transition — see
            // [armAddonUpcoming].
            DesktopTrackLog.log("'${song.title}' may come from an addon, so it is not read ahead")
            awaitingArm.set(song)
            return
        }
        resolveUpcoming(song, local)
    }

    /**
     * Resolves [song] (or takes its file) and opens it as the incoming track, off the audio thread.
     *
     * [race] is for a track armed shortly before its transition: the sources ranked above YouTube
     * are raced against it, as when a track is started by hand, so the blend never waits on a slow
     * addon — an addon routinely takes 10-15s to answer, which outlasted the arming lead and left
     * the marker on the scrubber with no transition behind it. Whatever the race was still waiting
     * on is swapped in when it answers; see [upgradeIncoming].
     */
    private fun resolveUpcoming(song: Song, local: DesktopStream? = null, race: Boolean = false) {
        nextResolveJob = scope.launch {
            val askedAt = System.nanoTime()
            if (local == null) DataPreferences.refresh()
            val ahead = if (local == null) foundAhead(song) else null
            val resolved: Result<DesktopLiveResolution> = when {
                local != null -> Result.success(DesktopLiveResolution(local))
                ahead != null -> Result.success(DesktopLiveResolution(ahead))
                race -> DesktopMusicSources.resolveLive(song, audioQuality)
                else -> DesktopMusicSources.resolve(song, audioQuality).map { DesktopLiveResolution(it) }
            }
            resolved.fold(
                onSuccess = { live ->
                    openTrack(song, live.stream, startAtMs = 0).fold(
                        onSuccess = { track ->
                            // A newer [prepareNext] may have asked for another track while this one
                            // was resolving.
                            if (nextSong?.videoId != song.videoId) {
                                track.decoder.close()
                                live.pendingSubstitute?.cancel()
                                return@fold
                            }
                            DesktopTrackLog.log(
                                "incoming '${song.title}' ready from ${DesktopMusicSources.sourceNameFor(live.stream)}" +
                                    " in ${(System.nanoTime() - askedAt) / 1_000_000}ms",
                            )
                            commands += Command.Upcoming(track)
                            live.pendingSubstitute?.let { upgradeIncoming(song, track.stream, it) }
                        },
                        onFailure = { failure ->
                            DesktopTrackLog.log("could not open incoming '${song.title}': ${failure.message}")
                            live.pendingSubstitute?.cancel()
                            if (nextSong?.videoId != song.videoId) return@fold
                            if (ahead != null) {
                                DesktopUpgradeAhead.forget(song)
                                resolveUpcoming(song, race = race)
                            } else {
                                nextSong = null
                            }
                        },
                    )
                },
                onFailure = { failure ->
                    DesktopTrackLog.log("could not resolve incoming '${song.title}': ${failure.message}")
                    if (nextSong?.videoId == song.videoId) nextSong = null
                },
            )
        }
    }

    /**
     * Swaps in the better copy a raced resolve of the incoming track was still waiting on.
     *
     * Not a child of [nextResolveJob]: the next [prepareNext] cancels that the moment the blend
     * moves the queue on, and by then this answer belongs to the track now playing.
     */
    private fun upgradeIncoming(song: Song, opened: DesktopStream, pending: Deferred<DesktopStream?>) {
        // The player says "upgrading" for this track from the moment it is shown, mid-blend.
        incomingSearchingFor = song.videoId
        scope.launch {
            val better = runCatching { pending.await() }.getOrNull()
                ?.takeIf { DesktopMusicSources.worthSwapping(it.format, opened.format) }
            if (better == null) {
                settleIncomingSearch(song)
                return@launch
            }
            // Not heard yet: the incoming deck itself is replaced, with nothing to interrupt.
            if (upcoming?.song?.videoId == song.videoId && fadeRemaining <= 0 && !displaySwitched) {
                openTrack(song, better, startAtMs = 0).fold(
                    onSuccess = { track ->
                        val keepsUp = withContext(Dispatchers.IO) { track.decoder.awaitFilled(KEEP_UP_MS) }
                        // As for the playing track: a copy that cannot fill its buffer in time
                        // would stall the moment it starts, so the one already waiting stays.
                        if (keepsUp) {
                            DesktopTrackLog.log("incoming '${song.title}' upgraded ahead to ${better.format.summary}")
                            commands += Command.ReplaceUpcoming(track)
                        } else {
                            DesktopTrackLog.log("incoming '${song.title}': better copy arrives slower than it plays; keeping the one waiting")
                            track.decoder.close()
                            settleIncomingSearch(song)
                        }
                    },
                    onFailure = { settleIncomingSearch(song) },
                )
                return@launch
            }
            playingUpgrade(song, better)
        }
    }

    /** The incoming track's search is over without anything for the playing-track upgrade. */
    private fun settleIncomingSearch(song: Song) {
        if (incomingSearchingFor != song.videoId) return
        incomingSearchingFor = null
        _state.update { if (it.song?.videoId == song.videoId) it.copy(searchingBetter = false) else it }
    }

    /**
     * Hands a better copy of [song] to the ordinary playing-track upgrade, once the blend into it
     * has finished — [replaceCurrent] refuses anything mid-blend.
     */
    private fun playingUpgrade(song: Song, better: DesktopStream) {
        scope.launch {
            repeat(BLEND_WAIT_POLLS) {
                val playing = _state.value.song?.videoId == song.videoId
                if (playing && !displaySwitched && fadeRemaining <= 0) {
                    // Handed over: from here the search is the playing track's, and ends with it.
                    searchingBetterFor = song.videoId
                    if (incomingSearchingFor == song.videoId) incomingSearchingFor = null
                    watchForUpgrade(song, kotlinx.coroutines.CompletableDeferred(better))
                    return@launch
                }
                // Skipped past, or never reached.
                if (!playing && upcoming?.song?.videoId != song.videoId) {
                    settleIncomingSearch(song)
                    return@launch
                }
                delay(BLEND_WAIT_POLL_MS)
            }
            settleIncomingSearch(song)
        }
    }

    fun release() {
        analyzer.release()
        running.set(false)
        resolveJob?.cancel()
        nextResolveJob?.cancel()
        upgradeJob?.cancel()
        thread.interrupt()
        scope.cancel()
    }

    /**
     * [release], then waits for the audio thread to close its decoders and the output stream.
     *
     * For quitting. exitProcess tears native libraries down underneath any thread still inside
     * them, and the audio thread is always inside FFmpeg or WASAPI — quitting from the tray
     * mid-song ended in a native crash rather than a clean exit.
     */
    fun shutdown(timeoutMs: Long = 2_000) {
        release()
        runCatching { thread.join(timeoutMs) }
    }

    private fun clearUpcoming() {
        nextSong = null
        nextLocalStream = null
        awaitingArm.set(null)
        commands += Command.ClearUpcoming
    }

    private fun transitionSecondsFor(next: Song?): Int = when {
        next == null -> 0
        crossfadeSeconds > 0 -> crossfadeSeconds
        automixEnabled -> AUTOMIX_FALLBACK_SECONDS
        // Skip-mix needs the incoming deck open to blend into, even when neither Automix nor a
        // Crossfade length would otherwise prepare one.
        skipMixEnabled -> AUTOMIX_FALLBACK_SECONDS
        else -> 0
    }

    // ---- the audio thread -----------------------------------------------

    @Volatile private var current: Track? = null
    private var reopenAtBoundary = false
    private var upcoming: Track? = null
    private var speedProcessor: DesktopAudioSpeed? = null
    /** One widener per side of a mix, because widening is a property of a track. */
    private var spatial: DesktopSpatialAudio? = null
    private var spatialIncoming: DesktopSpatialAudio? = null

    /**
     * One equaliser over each side of a mix, matching Android's per-player pair.
     *
     * Ahead of the transition filter for the reason Android's chain gives: the equaliser belongs to
     * the listener and the whole session, while the filter belongs to one handoff and has to have
     * the last word on it.
     */
    private var equalizer = DesktopSoundShaper()
    private var equalizerIncoming = DesktopSoundShaper()
    private var silence: DesktopSilenceSkipper? = null

    /** The playing track's heard position, on the sink's played-frame count; see [play]. */
    private val playhead = DesktopPlayhead()
    private var fadeRemaining = 0
    private var fadeTotal = 0
    /** Fade plus any echo/roll/reverb tail. [fadeTotal] remains the nominal fader span. */
    private var transitionTotal = 0
    private var transitionEcho: DesktopTransitionEcho? = null

    /**
     * Beat-roll and reverb-tail sends on the outgoing deck, for a smart transition whose plan asked
     * for no echo. The echo already owns "repeats as it leaves" when the planner chose one; these
     * are the subtler variant — a frozen 1/4- or 1/8-beat roll plus a decaying tail — and never
     * stack with it. [beatRepeatLatched] flips once, at the point the roll freezes.
     */
    private var transitionBeatRepeat: DesktopTransitionBeatRepeat? = null
    private var transitionReverb: DesktopTransitionReverb? = null

    /**
     * The one rotating texture send on the outgoing deck — flanger, crush, phaser, vibrato or
     * stereo width — chosen per transition by [chooseTexture] from what the plan reports about the
     * pair. Only one is live at a time, and, like the roll and reverb, it never arms alongside an
     * echo; the echo already owns "repeats as it leaves".
     */
    private var transitionTexture: DesktopTransitionTexture? = null
    private var beatRepeatActive = false
    private var beatRepeatLatched = false
    private var reverbActive = false
    private var textureActive = false

    /**
     * Samples of the incoming track already rendered under the outgoing one.
     *
     * A blend plays the next track for the whole length of the fade before it
     * becomes the current one, so at handover it is seconds in — not at its
     * start. Android has no equivalent because it crossfades between two whole
     * players and the session simply moves onto the one already playing; here
     * there is a single sink, so what the incoming track has actually consumed
     * has to be counted to be known.
     */
    private var incomingSourceFrames = 0.0
    private var mixed = FloatArray(0)
    private var endPadding = FloatArray(0)
    private val transitionGains = FloatArray(2)
    private var currentReadCount = 0
    private var incomingReadCount = 0

    /**
     * Output frames handed to the sink, on the same count as [DesktopAudioSink.framesPlayed]:
     * the difference is what is queued but not yet heard. Re-synced wherever the sink drops or
     * restarts its queue.
     */
    private var framesWritten = 0L

    /**
     * Whether the player has already moved to the incoming song. Set halfway through a blend,
     * matching Android: the outgoing song stays on screen while it is the louder of the two, and
     * the incoming one takes over the moment it is. The audio carries on blending to the end.
     */
    @Volatile private var displaySwitched = false
    private val blendLock = Any()
    private var deferredNext: Song? = null
    private var hasDeferredNext = false

    /** One filter over each side of a mix. */
    private val outgoingFilter = TransitionFilter()
    private val incomingFilter = TransitionFilter()

    /** The plan the running fade was started from, for the filter ride. */
    private var activePlan: TransitionPlan? = null

    private fun pump() {
        try {
            while (running.get()) {
                runCatching { step() }.onFailure { failure ->
                    if (failure is InterruptedException) return
                    DesktopTrackLog.log("audio thread recovered from: ${failure.message}")
                }
            }
        } finally {
            closeEverything()
        }
    }

    private fun step() {
        drainCommands()
        val track = current
        if (track == null || paused) {
            // Release the output for other apps. Finish the queued frames so resuming needs
            // neither a network seek nor a jump over samples the user never heard.
            if (bufferingSince != 0L) {
                // Stopped to refill: a drain would never progress, so let what is queued play out.
                bufferingSince = 0L
                sink.resume()
                if (_state.value.buffering) _state.update { it.copy(buffering = false) }
            }
            if (sink.isOpen && sink.requestedExclusive) {
                sink.drain()
                sink.close()
            } else if (paused) sink.pause()
            if (paused && fadeRemaining > 0) publishBlend(playing = false)
            Thread.sleep(20)
            return
        }
        if (replanning === track) {
            // Being opened again another way: nothing more of this copy may go out.
            Thread.sleep(5)
            return
        }
        if (mustReplan(track)) return replan(track)
        // Even at 1x the incoming deck can still hold audio converted at the outgoing rate.
        // Empty its FIFO (and any tempo easing) before the first read at the new rate.
        if (track.tempoDrained && track.tempo?.available == 0) {
            track.tempo = null
            track.tempoDrained = false
        }
        if (!sink.isOpen || sink.settingsChanged ||
            (reopenAtBoundary && track.tempo == null)
        ) {
            if (sink.isOpen) sink.drain()
            reconfigureSink()
            if (paused || !sink.isOpen) return
        }
        // Never wait on the network here: that wedges pause and skip, and a running exclusive
        // stream replays its last buffer meanwhile (the scratched-CD loop). Stop it and refill.
        if ((track.tempo?.available ?: 0) == 0 && !track.decoder.readable()) {
            if (bufferingSince == 0L) {
                bufferingSince = System.nanoTime()
                sink.pause()
                DesktopTrackLog.log("waiting for audio of '${track.song.title}'; output stopped")
                if (track.decoder.refilling && _state.value.streamFormat?.isLossless == true) {
                    _state.update { it.copy(streamStruggling = true) }
                }
            }
            pendingSwap?.let { swap ->
                // The playing copy is stalled: the better copy takes over from right here instead,
                // rather than after the stall plays out to its cue.
                val nextUs = nextUs(track)
                if (swap.spliceUs > nextUs) {
                    swap.startUs = (nextUs + swap.alignUs).coerceAtLeast(0L)
                    swap.decoder.seek(swap.startUs)
                }
                if (spliceIfDue(track, swap)) {
                    // Re-entered on the next step, which stops the new output until its audio is in.
                    bufferingSince = 0L
                    return
                }
            }
            if (!_state.value.buffering && System.nanoTime() - bufferingSince > SPINNER_DELAY_NANOS) {
                _state.update { it.copy(buffering = true) }
            }
            Thread.sleep(20)
            return
        }
        if (bufferingSince != 0L) {
            DesktopTrackLog.log("audio ready after ${(System.nanoTime() - bufferingSince) / 1_000_000}ms; output started")
            bufferingSince = 0L
            if (_state.value.buffering) _state.update { it.copy(buffering = false) }
        }
        sink.resume()
        pendingSwap?.let { swap -> if (spliceIfDue(track, swap)) return }
        if (track.dop) return playDop(track)

        val blockStartUs = if (pendingSwap != null) nextUs(track) else 0L
        val block = readCurrent(track)
        var count = currentReadCount
        // Stop the old copy exactly where the waiting better copy starts, keeping the rest of the
        // block for the overlap. Counted on the decoder's clock, so the listener's speed is no matter.
        pendingSwap?.let { swap ->
            if (block == null || track.tempo != null) return@let
            val channels = sink.format.channels.coerceAtLeast(1)
            val untilSplice = framesUntilSplice(blockStartUs, swap.spliceUs, 1_000_000.0 / sink.format.sampleRate) * channels
            // Zero means already past it: the old copy plays on while the late one builds a cushion.
            if (untilSplice in 1 until count) {
                track.leftover = block.copyOfRange(untilSplice.toInt(), count)
                count = untilSplice.toInt()
            }
        }
        if (block == null) {
            if (fadeRemaining > 0 && upcoming != null) {
                val channels = sink.format.channels.coerceAtLeast(1)
                val wanted = MIX_END_PADDING_FRAMES * channels
                if (endPadding.size < wanted) endPadding = FloatArray(wanted)
                java.util.Arrays.fill(endPadding, 0, wanted, 0f)
                val (blended, blendedCount) = blend(track, endPadding, wanted)
                val (stretched, stretchedCount) = stretch(blended, blendedCount)
                play(track, stretched, stretchedCount)
                publishPosition(track)
                return
            }
            finishTrack(track)
            return
        }
        if (count == 0) return

        val (blended, blendedCount) = blend(track, block, count)
        val quiet = silence?.also { it.enabled = skipSilenceEnabled && !pure }
        val skippedBefore = quiet?.skippedFrames ?: 0L
        val trimmed = quiet?.process(blended, blendedCount) ?: blended
        val trimmedCount = quiet?.outputCount ?: blendedCount
        val skipped = (quiet?.skippedFrames ?: 0L) - skippedBefore
        val (stretched, stretchedCount) = stretch(trimmed, trimmedCount)
        play(track, stretched, stretchedCount, skipped)
        publishPosition(track)
    }

    /** Plays the next block of DSD as it is: no level, no effect, no mix, no speed. */
    private fun playDop(track: Track) {
        val block = track.decoder.readSamples() ?: return finishTrack(track)
        play(track, block, track.decoder.sampleCount)
        if (sink.lostMillis > 0) return replan(track, "the device stopped taking it")
        publishPosition(track)
    }

    /**
     * The DSD song being opened again because the way it was sent no longer holds. Audio thread, or
     * the opening itself once it has failed.
     */
    @Volatile private var replanning: Track? = null

    /** Where the listener moved to while that was going on. Audio thread only. */
    private var replanSeekMs: Long? = null

    /**
     * Whether [track] is DSD on its way out in a form its output no longer suits: another device or
     * mode was chosen, or, over DoP, Brio's volume or speed was touched or DoP was turned off.
     */
    private fun mustReplan(track: Track): Boolean {
        val plan = track.dsdPlan ?: return false
        val device = DesktopAudioDevices.selected.value
        if (plan.dop) return !DesktopDsd.stillDop(plan, device, sink.wantsExclusive, DesktopAudioDevices.dopUpTo.value, volume, playbackSpeed)
        return plan.output.device != device || plan.output.exclusive != sink.wantsExclusive
    }

    /**
     * Opens [track]'s file again from where it is heard, for the output as it is now. [dopFailed]
     * says why DoP is not to be tried this time. Opened off the audio thread; the output is let go
     * first, so a DAC reading DSD is never handed what comes next.
     */
    private fun replan(track: Track, dopFailed: String? = null) {
        if (fadeRemaining > 0 || displaySwitched) {
            fadeRemaining = 0
            blendActive = false
            endBlend()
        }
        dropPendingSwap()
        val positionMs = (playhead.at(sink.framesPlayed()) / 1_000).coerceAtLeast(0L)
        DesktopTrackLog.log("opening '${track.song.title}' again at ${positionMs}ms for the output as it is now${dopFailed?.let { ": $it" } ?: ""}")
        replanSeekMs = null
        replanning = track
        if (track.dop) sink.flush()
        if (sink.isOpen) sink.close()
        scope.launch {
            withContext(kotlinx.coroutines.NonCancellable) { openTrack(track.song, track.stream, positionMs, dopFailed) }.fold(
                onSuccess = { commands += Command.Replanned(track, it) },
                onFailure = { failure ->
                    if (replanning === track) {
                        paused = true
                        _state.update { it.copy(isPlaying = false, error = "Could not play this track: ${failure.message}") }
                        replanning = null
                    }
                },
            )
        }
    }

    /**
     * Lets a DAC settle on DSD before the music: a moment of DSD silence, which the position does
     * not count. Without it the first notes are lost, or start with a click, while it switches over.
     */
    private fun leadIn(track: Track, positionUs: Long) {
        if (!track.dop || !sink.format.dop || paused) return
        val frames = sink.format.sampleRate * DOP_LEAD_IN_MS / 1_000
        sink.resume()
        sink.write(FloatArray(frames * sink.format.channels), frames * sink.format.channels)
        framesWritten += frames
        playhead.reset(sink.framesPlayed(), positionUs - (framesWritten - sink.framesPlayed()) * 1_000_000L / sink.format.sampleRate, usPerFrame(track))
    }

    /**
     * Hands a block to the sink, first telling [playhead] how it maps onto [track]: at what rate,
     * and how much silence was cut ahead of it. Recorded against the frame it starts on, so it
     * takes effect when that frame is heard rather than a queue's length early.
     */
    private fun play(track: Track, samples: FloatArray, count: Int, skippedFrames: Long = 0L) {
        val rate = sink.format.sampleRate
        if (rate > 0) {
            val deck = deckRate(track)
            playhead.change(
                frame = framesWritten,
                usPerFrame = usPerFrame(track),
                // Cut before the listener's stretch, so it is the deck's time, not the speaker's.
                skippedUs = skippedFrames.coerceAtLeast(0L) * 1_000_000.0 / rate * deck,
            )
        }
        val written = sink.write(samples, count)
        // The output kept failing (unplugged, or Windows changed its format and the new stream
        // would not start). Stop rather than run the song on in silence; play tries again.
        if (!paused && (sink.lostMillis > DEVICE_LOST_PAUSE_MS || written < 0)) {
            DesktopTrackLog.log("audio output lost for ${sink.lostMillis} ms; pausing")
            pause()
            _state.update { it.copy(error = "Lost the audio device. Press play to continue.") }
        }
        framesWritten += count / sink.format.channels.coerceAtLeast(1)
        if (count > 0 && _state.value.awaitingAudio) _state.update { it.copy(awaitingAudio = false) }
        // DSD bits are not levels: the meters rest rather than show something made up.
        if (sink.format.dop) return
        DesktopSpectrum.feed(samples, count, sink.format.channels, sink.format.sampleRate)
        DesktopVuMeter.feed(samples, count, sink.format.channels)
        DesktopBassMeter.feed(samples, count, sink.format.channels, sink.format.sampleRate)
        DesktopSoundMonitor.feed(samples, count, sink.format.channels, sink.format.sampleRate)
        ConsoleSignal.after.feed(samples, count, sink.format.channels, sink.format.sampleRate)
    }

    /** The beatmatch stretch [track] is actually rendered at — [DesktopTempoBuffer]'s clamp included. */
    private fun deckRate(track: Track): Double =
        if (track.tempo != null && !track.tempoDrained) track.tempoRate.coerceIn(1.0, 1.1) else 1.0

    /** Source time each output frame of [track] covers: the listener's speed times the deck's. */
    private fun usPerFrame(track: Track): Double =
        1_000_000.0 / sink.format.sampleRate.coerceAtLeast(1) * playbackSpeed * deckRate(track)

    /** The source time of the next sample [readSource] gives for [track], or a close one mid-stretch. */
    private fun nextUs(track: Track): Long {
        if (track.tempo != null) return playhead.peek(framesWritten)
        val rendered = (track.leftover?.size ?: 0) / sink.format.channels.coerceAtLeast(1)
        return track.decoder.positionUs() - (track.converter?.heldUs ?: 0L) -
            rendered * 1_000_000L / sink.format.sampleRate.coerceAtLeast(1)
    }

    /** Starts [playhead] over: what the speakers are playing right now is [positionUs] of [track]. */
    private fun resetPlayhead(track: Track, positionUs: Long) {
        playhead.reset(sink.framesPlayed(), positionUs, usPerFrame(track))
    }

    /** Mixes the outgoing track with the one coming in, when a crossfade is running. */
    /** Mixes the outgoing track with the one coming in, filtering each side. */
    private fun blend(track: Track, block: FloatArray, count: Int): Pair<FloatArray, Int> {
        val incoming = upcoming
        // Widened first, whether or not a mix is running, then equalised.
        widen(spatial, track, block, count)
        if (!sink.format.dop) ConsoleSignal.before.feed(block, count, sink.format.channels, sink.format.sampleRate)
        equalise(equalizer, block, count)
        if (fadeRemaining <= 0 || incoming == null) return block to count

        if (mixed.size < count) mixed = FloatArray(count)
        val other = readIncoming(incoming, count)
        val otherCount = incomingReadCount
        val incomingRate = deckRate(incoming)
        incomingSourceFrames += otherCount.toDouble() / sink.format.channels.coerceAtLeast(1) * incomingRate
        if (other != null) {
            widen(spatialIncoming, incoming, other, otherCount)
            equalise(equalizerIncoming, other, otherCount)
        }
        val channels = sink.format.channels.coerceAtLeast(1)
        val plan = activePlan
        val subBlock = TransitionFilter.GLIDE_FRAMES * channels

        var index = 0
        while (index < count) {
            val progress = ((transitionTotal - fadeRemaining).toFloat() / fadeTotal.coerceAtLeast(1))
            val styleProgress = progress.coerceIn(0f, 1f)
            plan?.let { DesktopTransitionRide.aim(it, styleProgress, outgoingFilter, incomingFilter) }
            outgoingFilter.advance()
            incomingFilter.advance()

            if (plan != null) DesktopTransitionRide.gains(plan, styleProgress, transitionGains)
            val out = if (plan != null) transitionGains[0] else kotlin.math.sqrt(1f - styleProgress)
            val into = if (plan != null) transitionGains[1] else kotlin.math.sqrt(styleProgress)
            // Equal-power gains sum past 1 — up to 1.41 at the midpoint — and two loud masters
            // peaking together would be clipped hard by the sink. A smooth trim of
            // 1 / sqrt(out + into) holds that to 1.19 for at most 1.5 dB, and reshapes nothing:
            // the same trim Android's two players take.
            val outgoingLevel = if (plan != null && plan.echoSeconds > 0.0) {
                DesktopTransitionRide.echoLevel(plan, progress)
            } else {
                out
            }
            val trim = 1f / kotlin.math.sqrt((outgoingLevel + into).coerceAtLeast(1f))
            val stop = minOf(count, index + subBlock)
            val span = stop - index
            while (index < stop) {
                val channel = index % channels
                var leaving = outgoingFilter.filter(channel, block[index])
                if (plan != null && plan.echoSeconds > 0.0) {
                    val echoAt = DesktopTransitionRide.echoAt(plan)
                    val echoFrom = DesktopTransitionRide.echoFrom(plan)
                    if (progress >= echoFrom) {
                        val send = if (progress >= echoAt) 0f else ((progress - echoFrom) / (echoAt - echoFrom)).coerceIn(0f, 1f)
                        val kill = DesktopTransitionRide.echoKill(plan)
                        val dry = (1f - ((progress - echoAt) / kill).coerceIn(0f, 1f))
                        leaving = transitionEcho?.process(leaving, send, dry) ?: leaving
                    }
                }
                val arriving = if (index < otherCount) {
                    incomingFilter.filter(channel, other!![index])
                } else {
                    0f
                }
                // Post-fader sends on the outgoing deck: a frozen beat-roll and a reverb tail. Added
                // after the fader so they keep sounding once the outgoing dry has faded to nothing,
                // ringing out over the incoming track through the extended tail.
                var fxSend = 0f
                if (beatRepeatActive) {
                    val roll = transitionBeatRepeat
                    if (roll != null) {
                        if (progress >= ROLL_START && !beatRepeatLatched) {
                            roll.latch()
                            beatRepeatLatched = true
                        }
                        // Fed every sample so the ring always holds the last slice of live audio.
                        val wet = roll.process(leaving, 1f, 0f)
                        val ramp = ((progress - ROLL_START) / (1f - ROLL_START)).coerceIn(0f, 1f) * ROLL_SEND
                        fxSend += wet * ramp
                    }
                }
                if (reverbActive) {
                    val reverb = transitionReverb
                    if (reverb != null) {
                        val ramp = ((progress - REVERB_START) / (1f - REVERB_START)).coerceIn(0f, 1f) * REVERB_SEND
                        // Only fed once the ramp opens, so the tail is of the outgoing's exit, not a
                        // wash of its whole fade; afterwards it rings from the combs' own feedback.
                        if (ramp > 0f) fxSend += reverb.process(channel, leaving) * ramp
                    }
                }
                if (textureActive) {
                    val texture = transitionTexture
                    if (texture != null) {
                        val ramp = ((progress - TEXTURE_START) / (1f - TEXTURE_START)).coerceIn(0f, 1f) * TEXTURE_SEND
                        if (ramp > 0f) fxSend += texture.process(channel, leaving) * ramp
                    }
                }
                mixed[index] = ((leaving * out + arriving * into) + fxSend) * trim
                index++
            }
            fadeRemaining -= span
        }
        val progress = ((transitionTotal - fadeRemaining).toFloat() / fadeTotal.coerceAtLeast(1))
        val handoffAt = plan?.let(DesktopTransitionRide::handoffAt) ?: DISPLAY_SWITCH_AT
        if (!displaySwitched && progress >= handoffAt && fadeRemaining > 0) switchDisplay(incoming)
        if (fadeRemaining <= 0) promoteUpcoming() else publishBlend(playing = true)
        return mixed to count
    }

    /** Reads the playing deck, preserving a tempo buffer inherited from its incoming handoff. */
    private fun readCurrent(track: Track): FloatArray? {
        val tempo = track.tempo ?: run {
            val block = readSource(track)
            currentReadCount = if (block == null) 0 else sourceReadCount
            return block
        }
        while (tempo.available == 0) {
            val source = readSource(track) ?: run {
                currentReadCount = 0
                return null
            }
            tempo.speed = track.tempoRate.toFloat()
            tempo.push(source, sourceReadCount)
        }
        val block = tempo.take(DEFAULT_TEMPO_OUTPUT_SAMPLES)
        currentReadCount = tempo.outputCount
        advanceTempoEase(track, currentReadCount / sink.format.channels.coerceAtLeast(1))
        if (track.tempoRate <= 1.0 && !track.tempoDrained) {
            // Nothing more is pushed from here; what the stretcher holds is queued unstretched and
            // the decoder takes over once it has played.
            tempo.finish()
            track.tempoDrained = true
        }
        return block
    }

    /** Supplies exactly one outgoing block of the incoming deck, retaining any stretched surplus. */
    private fun readIncoming(track: Track, wanted: Int): FloatArray? {
        // Always through a buffer, even unstretched. Read raw, the incoming deck gave one decoder
        // block per outgoing block whatever its size: a shorter one (Opus hands over 20ms at a
        // time) left the rest of the mix block silent, and a longer one had its end cut off — the
        // crackle all through an Automix blend. At 1x the buffer is a plain FIFO, and once the
        // track is promoted [readCurrent] drains it and goes back to the decoder.
        val tempo = track.tempo ?: DesktopTempoBuffer(
            sink.format.channels.coerceAtLeast(1),
            sink.format.sampleRate,
        ).also { track.tempo = it }
        while (tempo.available < wanted) {
            val source = readSource(track) ?: break
            tempo.speed = track.tempoRate.toFloat()
            tempo.push(source, sourceReadCount)
        }
        if (tempo.available == 0) {
            incomingReadCount = 0
            return null
        }
        val block = tempo.take(wanted)
        incomingReadCount = tempo.outputCount
        return block
    }

    /** How much of the array [readSource] returned is this block. */
    private var sourceReadCount = 0

    /**
     * The next block of [track], at the output stream's rate.
     *
     * The stream is opened at the rate of the track that started it, and a decoder hands over its
     * file's own rate. Mixed in unconverted — the incoming track of every Automix blend whose rate
     * differed — 48 kHz audio on a 44.1 kHz stream plays 8% slow and a semitone and a half flat,
     * and stayed that way for the rest of the track, until Next reopened the stream at its rate.
     * Android never meets it: each of its players has its own output.
     */
    private fun readSource(track: Track): FloatArray? {
        track.leftover?.let { rest ->
            track.leftover = null
            sourceReadCount = rest.size
            return rest
        }
        val block = readUnlevelled(track) ?: return null
        // Each block is the reader's own copy, so it is scaled in place.
        val gain = DesktopVolumeLeveling.linear(track.levelDb())
        val before = track.playedGain.takeIf { !it.isNaN() } ?: gain
        // A setting changed mid-song slides there over the block; a jump would tick.
        if (before != gain) for (i in 0 until sourceReadCount) block[i] *= before + (gain - before) * (i / 2 * 2) / sourceReadCount
        else if (gain != 1f) for (i in 0 until sourceReadCount) block[i] *= gain
        track.playedGain = gain
        track.join?.let {
            it.mix(block, sourceReadCount)
            if (it.finished) track.join = null
        }
        return block
    }

    /** What [track] would have played next, up to the length of a blend, without waiting for more. */
    private fun remainderOf(track: Track): FloatArray {
        val channels = sink.format.channels.coerceAtLeast(1)
        val out = FloatArray(DesktopDeclick.frames(DesktopUpgradeJoin.BLEND_MS, sink.format.sampleRate) * channels)
        var have = 0
        while (have < out.size && (track.leftover != null || track.decoder.queued() > 0)) {
            val block = readSource(track) ?: break
            val count = minOf(sourceReadCount, out.size - have)
            System.arraycopy(block, 0, out, have, count)
            have += count
        }
        return out.copyOf(have)
    }

    private fun readUnlevelled(track: Track): FloatArray? {
        val block = track.decoder.readSamples() ?: return null
        val count = track.decoder.sampleCount
        val from = track.decoder.outputFormat.sampleRate
        val to = sink.format.sampleRate
        if (from <= 0 || to <= 0 || from == to) {
            track.converter = null
            sourceReadCount = count
            return block
        }
        val converter = track.converter?.takeIf { it.fromRate == from && it.toRate == to }
            ?: DesktopRateConverter(from, to, sink.format.channels.coerceAtLeast(1)).also {
                DesktopTrackLog.log("converting '${track.song.title}' from $from Hz to the stream's $to Hz")
                track.converter = it
            }
        val converted = converter.process(block, count)
        sourceReadCount = converter.outputCount
        return converted
    }

    /** Eases a promoted beatmatch stretch back by at most 0.75% on each beat. */
    private fun advanceTempoEase(track: Track, outputFrames: Int) {
        if (track.tempoEaseStep <= 0.0 || outputFrames <= 0) return
        track.tempoOutputFrames += outputFrames
        while (track.tempoOutputFrames >= track.tempoEaseNextFrame && track.tempoRate > 1.0) {
            track.tempoRate = (track.tempoRate - track.tempoEaseStep).coerceAtLeast(1.0)
            track.tempoEaseNextFrame += track.tempoEaseEveryFrames
        }
        if (track.tempoRate <= 1.0001) track.tempoRate = 1.0
    }

    /** Widens one track's samples, unless the audio is Dolby Atmos. */
    private fun widen(widener: DesktopSpatialAudio?, track: Track, samples: FloatArray, count: Int) {
        val processor = widener ?: return
        processor.enabled = spatialEnabled && !pure && !track.stream.isDolbyAtmos
        processor.process(samples, count)
    }

    /** The listener's own tuning, applied to one side of the mix. */
    private fun equalise(processor: DesktopSoundShaper, samples: FloatArray, count: Int) {
        processor.process(samples, count, if (pure) SoundShape.NONE else soundShape)
    }

    private fun stretch(samples: FloatArray, count: Int): Pair<FloatArray, Int> {
        val processor = speedProcessor ?: return samples to count
        processor.speed = playbackSpeed
        val out = processor.process(samples, count)
        return out to processor.outputCount
    }

    /** Another song was picked and its [Command.Flush] waits: what ends or follows on now is nobody's any more. */
    private fun pickedAnother() = commands.any { it === Command.Flush }

    /** End of a track. */
    private fun finishTrack(track: Track) {
        if (pickedAnother()) return
        dropPendingSwap()
        upcoming?.let { next ->
            if (fadeRemaining > 0 || displaySwitched) {
                promoteUpcoming()
                return
            }
            onPlayedOut()
            val gapless = sink.format.sameLine(next.decoder.outputFormat)
            promoteUpcoming(joined = gapless)
            // Another rate: the last song plays out, then the output opens again at this one's own.
            if (!gapless) reopenAtBoundary = true
            return
        }
        track.finished = true
        sink.drain()
        if (sink.requestedExclusive) sink.close()
        current = null
        track.decoder.close()
        // Playing out takes a moment. A song picked in it would be skipped by this one's end.
        if (pickedAnother()) return
        _state.update {
            it.copy(isPlaying = false, positionMs = it.durationMs, positionSampledAtNanos = System.nanoTime())
        }
        onEnded()
    }

    /** [joined] when it follows straight on from the last song's final sample, with no mix between. */
    private fun promoteUpcoming(joined: Boolean = false) {
        val incoming = upcoming ?: return
        dropPendingSwap()
        val plan = activePlan
        activePlan = null
        transitionEcho = null
        transitionBeatRepeat = null
        transitionReverb = null
        transitionTexture = null
        beatRepeatActive = false
        beatRepeatLatched = false
        reverbActive = false
        textureActive = false
        outgoingFilter.open()
        incomingFilter.open()
        current?.decoder?.close()
        current = incoming
        if (incoming.tempo != null && incoming.tempoRate > 1.0) {
            val steps = ceil((incoming.tempoRate - 1.0) / TEMPO_STEP_PER_BEAT).toInt().coerceAtLeast(1)
            incoming.tempoEaseStep = (incoming.tempoRate - 1.0) / steps
            incoming.tempoEaseEveryFrames = (
                (plan?.beatSeconds ?: 0.0).takeIf { it > 0.0 } ?: EASE_FALLBACK_SECONDS
                ).times(sink.format.sampleRate).toLong().coerceAtLeast(1L)
            incoming.tempoEaseNextFrame = incoming.tempoOutputFrames + incoming.tempoEaseEveryFrames
        }
        // The equalisers swap with the tracks they belong to. The incoming one has been filtering
        // this track for the whole crossfade, and its sections — a 60 Hz shelf above all — are
        // ringing with that audio; handing the track over to the other one instead would hand it
        // the outgoing track's history at the seam.
        // Joined end to end there was no incoming side, and the same filters carry on across the seam.
        if (!joined) {
            val promoted = equalizerIncoming
            equalizerIncoming = equalizer
            equalizer = promoted
        }
        // Whichever is now idle starts the next incoming track clean.
        equalizerIncoming.reset()
        upcoming = null
        nextSong = null
        fadeRemaining = 0
        if (!joined) speedProcessor?.reset()
        // Where the incoming track really is, not where it starts. Published as
        // its start left the scrubber and the lyrics a whole fade behind the
        // audio, which only a manual seek could put right.
        // Less what is still queued in the sink: [playhead] restarts from the played-frame count
        // here, so the queued audio — this track's — is counted again as it plays out.
        val handoverUs = incoming.startUs + incomingElapsedUs() - queuedSourceUs(deckRate(incoming))
        resetPlayhead(incoming, handoverUs)
        // A blend still has one final block at the previous rate to write. Switch only after
        // that block and the old endpoint's queued audio have finished on the audio thread.
        reopenAtBoundary = sink.requestedExclusive && !sink.format.sameLine(incoming.decoder.outputFormat)
        DesktopTrackLog.log(
            (if (joined) "gapless: " else "transition complete: ") + "'${incoming.song.title}' resumes at " +
                "${"%.1f".format(handoverUs / 1_000_000.0)}s " +
                "(cued ${"%.1f".format(incoming.startUs / 1_000_000.0)}s " +
                "+ ${"%.1f".format(incomingElapsedUs() / 1_000_000.0)}s blended)",
        )
        publishTrack(incoming, isPlaying = !paused, positionUs = handoverUs.coerceAtLeast(0L))
        incomingSourceFrames = 0.0
        val announced = displaySwitched
        endBlend()
        nextDeckOpenId = null
        blendActive = false
        if (!announced) onCrossfaded(incoming.song)
    }

    /**
     * Moves the player onto the incoming song halfway through the blend: its title, its
     * artwork, its position — and the app's queue, through [onCrossfaded]. The audio is
     * untouched and keeps blending to the end; [promoteUpcoming] then only retires the
     * outgoing decoder.
     */
    private fun switchDisplay(incoming: Track) {
        synchronized(blendLock) { displaySwitched = true }
        DesktopTrackLog.log("blend midpoint: showing '${incoming.song.title}'")
        publishTrack(incoming, isPlaying = !paused, positionUs = incomingHeardUs(incoming))
        onCrossfaded(incoming.song)
    }

    /**
     * Clears everything a blend leaves behind — the scrubber's beat, the switched display — and
     * carries out a [prepareNext] that arrived while it ran. Called however the blend ended.
     */
    private fun endBlend() {
        DesktopPlayerSettings.smartMixBlend.value = null
        var had = false
        var next: Song? = null
        synchronized(blendLock) {
            displaySwitched = false
            had = hasDeferredNext
            next = deferredNext
            hasDeferredNext = false
            deferredNext = null
        }
        if (had) prepareNext(next)
    }

    /** Source time of audio written to the sink but not yet heard. */
    private fun queuedSourceUs(deckRate: Double = 1.0): Long {
        val rate = sink.format.sampleRate
        if (rate <= 0) return 0L
        val queued = (framesWritten - sink.framesPlayed()).coerceAtLeast(0L)
        return (queued * 1_000_000L / rate * playbackSpeed * deckRate).toLong()
    }

    /** Where in the incoming track the listener is right now, mid-blend. */
    private fun incomingHeardUs(incoming: Track): Long =
        (incoming.startUs + incomingElapsedUs() - queuedSourceUs(deckRate(incoming))).coerceAtLeast(incoming.startUs)

    /**
     * Tells the shared scrubber where the blend's beats fall — see Android's
     * `CrossfadeController.publishBlend`, whose rules this follows: the grid of whichever song is
     * the louder, placed against what is heard rather than what is decoded, and only re-sent when
     * it has moved further than a tick's jitter.
     */
    private fun publishBlend(playing: Boolean) {
        if (!automixEnabled) return
        val track = current ?: return
        val incoming = upcoming ?: return
        val last = DesktopPlayerSettings.smartMixBlend.value
        if (last != null && !playing && !last.playing) return
        val listenerSpeed = playbackSpeed.toDouble().takeIf { it > 0.0 } ?: 1.0
        val outgoingHeardUs = _state.value.let { state ->
            if (state.song?.videoId == track.song.videoId) state.positionMs * 1_000 else null
        } ?: outgoingHeardUs()
        val sides = listOf(
            Triple(analyzer.analysisFor(track.song.videoId), outgoingHeardUs, listenerSpeed * track.tempoRate),
            Triple(analyzer.analysisFor(incoming.song.videoId), incomingHeardUs(incoming), listenerSpeed * incoming.tempoRate),
        ).let { if (displaySwitched) it.reversed() else it }
        val side = sides.firstOrNull { (analysis, _, _) -> analysis.beatInterval > 0.0 || analysis.bpm > 0.0 }
        var beatMs = 0f
        var anchor = 0L
        if (side != null) {
            val (analysis, heardUs, speed) = side
            val beat = if (analysis.beatInterval > 0.0) analysis.beatInterval else 60.0 / analysis.bpm
            val sinceBeat = ((heardUs / 1_000_000.0 - analysis.firstBeat) % beat + beat) % beat
            beatMs = (beat * 1000.0 / speed).toFloat()
            anchor = System.nanoTime() - (sinceBeat / speed * 1e9).toLong()
        }
        if (last != null && last.playing == playing && sameGrid(last, beatMs, anchor)) return
        DesktopPlayerSettings.smartMixBlend.value = MixBlend(beatMs = beatMs, beatAnchorNanos = anchor, playing = playing)
    }

    /** The outgoing track's heard position, from the sink's clock — [publishPosition]'s sum. */
    private fun outgoingHeardUs(): Long = playhead.at(sink.framesPlayed())

    private fun sameGrid(last: MixBlend, beatMs: Float, anchor: Long): Boolean {
        if (beatMs <= 0f || last.beatMs <= 0f) return beatMs <= 0f && last.beatMs <= 0f
        if (kotlin.math.abs(beatMs - last.beatMs) > beatMs * 0.005f) return false
        val beatNanos = (beatMs * 1_000_000.0).toLong().coerceAtLeast(1L)
        val offset = Math.floorMod(anchor - last.beatAnchorNanos, beatNanos)
        return minOf(offset, beatNanos - offset) <= ANCHOR_TOLERANCE_NANOS
    }

    private fun drainCommands() {
        while (true) {
            when (val command = commands.poll() ?: return) {
                is Command.Start -> startTrack(command.track, command.playWhenReady)
                is Command.Replanned -> {
                    // Skipped past, or replanned again, while it was opening: nobody's any more.
                    if (current === command.old && replanning === command.old) {
                        replanning = null
                        startTrack(command.track, playWhenReady = !paused)
                        replanSeekMs?.let(::performSeek)
                    } else command.track.decoder.close()
                }
                is Command.ReplaceCurrent -> replaceCurrent(command.track, command.playWhenReady)
                is Command.Upcoming -> {
                    upcoming?.decoder?.close()
                    upcoming = command.track
                    nextDeckDop = command.track.dop
                    nextDeckOpenId = command.track.song.videoId
                }
                is Command.ReplaceUpcoming -> {
                    val track = command.track
                    if (upcoming?.song?.videoId == track.song.videoId && fadeRemaining <= 0 && !displaySwitched) {
                        DesktopTrackLog.log(
                            "incoming '${track.song.title}' upgraded to " +
                                "${track.stream.format.summary.ifBlank { "another rendition" }} before its transition",
                        )
                        upcoming?.decoder?.close()
                        upcoming = track
                        nextDeckDop = track.dop
                        settleIncomingSearch(track.song)
                    } else {
                        // The blend began while it was opening: it is heard on the playing deck instead.
                        track.decoder.close()
                        playingUpgrade(track.song, track.stream)
                    }
                }
                is Command.SeekTo -> performSeek(command.millis)
                is Command.MixNow -> startSkipMix(command.fadeSeconds)
                Command.Reconfigure -> reconfigureSink()
                Command.ClearUpcoming -> {
                    upcoming?.decoder?.close()
                    upcoming = null
                    nextDeckOpenId = null
                    val wasBlending = fadeRemaining > 0
                    fadeRemaining = 0
                    blendActive = false
                    if (wasBlending) endBlend()
                }
                Command.Flush -> {
                    dropPendingSwap()
                    current?.decoder?.close()
                    current = null
                    upcoming?.decoder?.close()
                    upcoming = null
                    nextDeckOpenId = null
                    fadeRemaining = 0
                    blendActive = false
                    sink.flush()
                    if (sink.requestedExclusive) sink.close()
                    reopenAtBoundary = false
                    framesWritten = sink.framesPlayed()
                    endBlend()
                }
            }
        }
    }

    /**
     * Starts a skip-mix on the audio thread: the already-open [upcoming] deck blends in over the
     * remaining seconds, capped at the requested length, instead of the outgoing track cutting. The
     * request is gated in [beginSkipMix], which only queues it when the incoming deck is open and no
     * blend is running; this just builds the forced plan the shared [armIncomingBlend] arms with.
     */
    private fun startSkipMix(fadeSeconds: Int) {
        val outgoing = current ?: return
        val incoming = upcoming ?: return
        if (fadeRemaining > 0) return
        if (outgoing.dop || incoming.dop) {
            // Became DSD since it was asked: cut to it instead, or the skip would do nothing.
            sink.flush()
            promoteUpcoming()
            reopenAtBoundary = true
            return
        }
        val positionMs = _state.value.positionMs
        val remainingOutMs = (outgoing.decoder.durationUs ?: 0L).let { if (it > 0) it / 1_000 - positionMs else Long.MAX_VALUE }
        val remainingInMs = incoming.decoder.durationUs?.let { it / 1_000 } ?: Long.MAX_VALUE
        val fade = fadeSeconds.toDouble()
            .coerceAtMost(remainingOutMs / 1000.0)
            .coerceAtMost(remainingInMs / 1000.0)
            .coerceAtLeast(2.0)
        val nowSec = positionMs / 1000.0
        val plan = TransitionPlan(
            shouldStart = true,
            transitionStart = nowSec,
            transitionEnd = nowSec + fade,
            fadeSeconds = fade,
            transitionStyle = TransitionStyle.EQUAL_POWER,
        )
        DesktopTrackLog.log("skip-mix into '${incoming.song.title}': ${"%.1f".format(fade)}s")
        armIncomingBlend(incoming, plan)
    }

    /**
     * Installs a better rendition without treating it as a new queue item.
     *
     * The old full [Command.Flush] path also closed [upcoming]. Analysis is keyed by song id, so
     * Stats for nerds still said both tracks were measured even though the incoming decoder had
     * vanished; with no incoming deck there could be neither a seekbar marker nor an Automix.
     */
    private fun replaceCurrent(track: Track, playWhenReady: Boolean) {
        // An upgrade that arrives after the handoff has begun is no longer worth interrupting the
        // audible transition. Keep the running pair intact and retire the unused decoder.
        if (fadeRemaining > 0 || displaySwitched) {
            track.decoder.close()
            return
        }
        if (current == null) {
            startTrack(track, playWhenReady)
            return
        }
        // Handed over in [spliceIfDue], on the frame the playing copy reaches this one's start.
        dropPendingSwap()
        pendingSwap = track
        DesktopTrackLog.log("  new copy ready; handing over at ${track.startUs / 1_000}ms")
    }

    /** When the playing track ran dry and the output was stopped to refill; 0 while playing. */
    private var bufferingSince = 0L

    /** A better copy of the playing track, waiting for the playhead to reach its start. */
    private var pendingSwap: Track? = null

    private fun dropPendingSwap() {
        pendingSwap?.decoder?.close()
        pendingSwap = null
    }

    /**
     * Hands over to [swap] once [track] has written up to the sample it starts on: nothing queued
     * is thrown away and nothing is heard twice. A copy cued behind the playhead drops the
     * difference from its own decoded audio rather than seeking again. True once handed over.
     */
    private fun spliceIfDue(track: Track, swap: Track): Boolean {
        if (fadeRemaining > 0 || displaySwitched) {
            DesktopTrackLog.log("  better copy of '${swap.song.title}' dropped: a transition began first")
            dropPendingSwap()
            return false
        }
        // The listener turned upgrades off, or WASAPI Exclusive on, while the copy waited.
        if (swap.verified && !DesktopQualityUpgrade.midSongAllowed(DesktopQualityUpgrade.mode.value, sink.wantsExclusive)) {
            DesktopTrackLog.log("  better copy of '${swap.song.title}' dropped: it may not change mid-song now")
            dropPendingSwap()
            return false
        }
        val nextUs = nextUs(track)
        if (framesUntilSplice(nextUs, swap.spliceUs, 1_000_000.0 / sink.format.sampleRate.coerceAtLeast(1)) > 0) return false
        val lateUs = nextUs - swap.spliceUs
        if (lateUs > MAX_SPLICE_CATCH_UP_US) {
            DesktopTrackLog.log("  better copy of '${swap.song.title}' dropped: cued ${lateUs / 1_000}ms behind")
            dropPendingSwap()
            return false
        }
        val decoded = swap.decoder.outputFormat
        // The output stays open: closing it for a new rate is a gap in the middle of the song. In the
        // shared mixer Windows converts the rate anyway, so Brio does it until the song ends.
        // Exclusive output is never fed a converted copy; there the device itself changes rate.
        val sameOutput = sink.isOpen &&
            sink.isUsingSelection(DesktopAudioDevices.selected.value) &&
            sink.format.dop == decoded.dop &&
            (sink.format.sampleRate == decoded.sampleRate || !sink.requestedExclusive) &&
            sink.format.channels == decoded.channels
        // Unasked, it never costs a gap: it waits for the output, or for a beatmatch to ease out.
        if (swap.verified && (!sameOutput || track.tempo != null)) return false
        val catchUp = samplesToCatchUp(nextUs, swap.spliceUs, decoded.sampleRate, decoded.channels)
        // A late copy that has only just reached the playhead would run dry the moment it took
        // over (seen: a 661 ms stop). The old copy plays on until the new one holds a cushion.
        val cushion = decoded.sampleRate.toLong() * decoded.channels * DesktopDecodeAhead.REBUFFER_SECONDS
        if (catchUp > 0 && swap.decoder.queued() < catchUp + cushion) return false
        swap.decoder.skip(catchUp)
        pendingSwap = null
        swap.startUs += lateUs.coerceAtLeast(0L)
        DesktopTrackLog.log(
            "  handed over at ${swap.startUs / 1_000}ms" +
                if (lateUs > 0) " (caught up ${lateUs / 1_000}ms)" else " (on the frame)",
        )
        activePlan = null
        transitionEcho = null
        transitionBeatRepeat = null
        transitionReverb = null
        transitionTexture = null
        beatRepeatActive = false
        beatRepeatLatched = false
        reverbActive = false
        textureActive = false
        outgoingFilter.open()
        incomingFilter.open()
        if (!sameOutput) {
            // The device has to change format: let the old copy finish playing first, so the
            // reopen costs a short silence but nothing is skipped or heard twice. Resumed first
            // in case it was stopped to refill, where a drain would never progress.
            sink.resume()
            sink.drain()
            startTrack(swap, playWhenReady = !paused)
            // Starts from the silence the drain left, without a step. Shared mixer only: exclusive
            // output changes copy mid-song only when the listener asks for another version.
            if (!sink.requestedExclusive) sink.fadeIn()
            DesktopTrackLog.log(
                "  output reopened for the new copy: ${track.decoder.outputFormat.sampleRate} Hz → " +
                    "${sink.format.sampleRate} Hz, ${sink.format.channels} ch, " +
                    "${sink.outputApi(DesktopWindowsAudio.deviceFormat())}",
            )
            return true
        }
        // The new copy's frames queue straight behind the old one's, and the playhead carries on
        // from where the old copy stopped. A copy known to be the same recording overlaps what the
        // old one had left; any other, or one whose old copy ran dry, joins in a few ms.
        val tail = if (swap.verified) remainderOf(track) else FloatArray(0)
        val overlapMs = tail.size / sink.format.channels * 1_000L / sink.format.sampleRate
        if (overlapMs > DesktopDeclick.JOIN_MS) {
            swap.join = DesktopUpgradeJoin.Blend(tail, sink.format.channels)
        } else if (!sink.requestedExclusive) {
            sink.smoothJoin()
        }
        if (swap.alignUs != 0L) playhead.shift(framesWritten, swap.alignUs)
        DesktopTrackLog.log(
            "  joined on the same output (${sink.format.sampleRate} Hz, ${sink.format.channels} ch) over ${overlapMs}ms" +
                if (decoded.sampleRate != sink.format.sampleRate) "; ${decoded.sampleRate} Hz copy converted until the song ends" else "",
        )
        track.decoder.close()
        current = swap
        publishTrack(swap, isPlaying = !paused, positionUs = playhead.peek(sink.framesPlayed()))
        return true
    }

    private fun startTrack(track: Track, playWhenReady: Boolean) {
        if (pendingSwap !== track) dropPendingSwap()
        pendingSwap = null
        reopenAtBoundary = false
        // Never the one being started: a restart of the current track would otherwise close the
        // decoder it is about to read from.
        if (current !== track) current?.decoder?.close()
        current = track
        track.dropRendered()
        fadeRemaining = 0

        val decoded = track.decoder.outputFormat
        // Only renegotiate when the device would actually have to change.
        val output = if (
            !sink.isOpen ||
            !sink.isUsingSelection(DesktopAudioDevices.selected.value) ||
            !sink.format.sameLine(decoded)
        ) {
            sink.open(decoded.copy(bytesPerSample = precisionBytes(), isFloat = preferFloat))
        } else {
            Result.success(sink.format)
        }
        output.onFailure { failure ->
            if (track.dop) {
                paused = !playWhenReady
                resetPlayhead(track, track.startUs)
                publishTrack(track, isPlaying = playWhenReady)
                return replan(track, failure.message ?: "the device refused it")
            }
            paused = true
            DesktopTrackLog.log("audio output failed: ${failure.message}")
            _state.update { it.copy(isPlaying = false, error = "No audio output: ${failure.message}") }
            return
        }
        sink.gain = volume
        framesWritten = sink.framesPlayed()
        speedProcessor = DesktopAudioSpeed(sink.format.channels, sink.format.sampleRate)
        spatial = DesktopSpatialAudio(sink.format.channels, sink.format.sampleRate)
        spatialIncoming = DesktopSpatialAudio(sink.format.channels, sink.format.sampleRate)
        equalizer.configure(sink.format.channels, sink.format.sampleRate)
        equalizerIncoming.configure(sink.format.channels, sink.format.sampleRate)
        silence = DesktopSilenceSkipper(sink.format.channels, sink.format.sampleRate)
            .apply { enabled = skipSilenceEnabled }
        outgoingFilter.configure(sink.format.channels, sink.format.sampleRate)
        incomingFilter.configure(sink.format.channels, sink.format.sampleRate)
        resetPlayhead(track, track.startUs)
        paused = !playWhenReady
        leadIn(track, track.startUs)
        publishTrack(track, isPlaying = playWhenReady)
    }

    /** Reopens the output on the current decoder, keeping the track playing. */
    private fun reconfigureSink() {
        val track = current ?: return
        if (paused && !sink.isOpen) return
        val decoded = if (reopenAtBoundary && track.tempo != null) {
            track.decoder.outputFormat.copy(sampleRate = sink.format.sampleRate)
        } else {
            reopenAtBoundary = false
            track.decoder.outputFormat
        }
        // Where the next block written carries on from: what was queued on the old line is dropped
        // with it, and the decoder is already past it.
        val positionUs = playhead.peek(framesWritten)
        track.dropRendered()
        sink.open(decoded.copy(bytesPerSample = precisionBytes(), isFloat = preferFloat))
            .onSuccess {
                sink.gain = volume
                framesWritten = sink.framesPlayed()
                // Mid-song, so start from silence without a step; exclusive output stays bit-exact.
                if (!sink.requestedExclusive) sink.fadeIn()
                buildChain()
                // A reopened line counts frames from zero again, so the clock has to be rebased
                // onto wherever the track had got to.
                resetPlayhead(track, positionUs)
                leadIn(track, positionUs)
            }
            .onFailure { failure ->
                if (track.dop) return@onFailure replan(track, failure.message ?: "the device refused it")
                if (!sink.isOpen) pause()
                _state.update { it.copy(error = "No audio output: ${failure.message}") }
            }
    }

    private fun buildChain() {
        speedProcessor = DesktopAudioSpeed(sink.format.channels, sink.format.sampleRate)
        spatial = DesktopSpatialAudio(sink.format.channels, sink.format.sampleRate)
        spatialIncoming = DesktopSpatialAudio(sink.format.channels, sink.format.sampleRate)
        equalizer.configure(sink.format.channels, sink.format.sampleRate)
        equalizerIncoming.configure(sink.format.channels, sink.format.sampleRate)
        silence = DesktopSilenceSkipper(sink.format.channels, sink.format.sampleRate)
            .apply { enabled = skipSilenceEnabled }
        outgoingFilter.configure(sink.format.channels, sink.format.sampleRate)
        incomingFilter.configure(sink.format.channels, sink.format.sampleRate)
    }

    /** Asks for a track to be analysed, if Automix is on and there is anything to analyse. */
    private fun requestAnalysis(track: Track) {
        if (!automixEnabled) return
        val seconds = (track.decoder.durationUs ?: 0L) / 1_000_000.0
        val known = seconds.takeIf { it > 0 }
            ?: (track.song.durationText.durationSeconds())
        analyzer.request(track.song, track.stream, known)
    }

    /** Measures the pair around the playhead — the playing track first, then the one after it. */
    private fun requestAnalysisAround(track: Track) {
        if (!automixEnabled) return
        val next = upcoming
        // A track held back from read-ahead has no decoder yet, but is measured all the same.
        val held = if (next == null) nextSong else null
        if (track.song.isVideoOrigin || next?.song?.isVideoOrigin == true || held?.isVideoOrigin == true) return
        requestAnalysis(track)
        next?.let(::requestAnalysis)
        held?.let { analyzer.request(it, nextLocalStream, it.durationText.durationSeconds()) }
    }

    private fun performSeek(millis: Long) {
        // Past the midpoint the listener is looking at — and seeking in — the incoming song, so
        // the blend is finished on the spot and the seek lands on that one.
        if (displaySwitched && upcoming != null) promoteUpcoming()
        // The listener moved: the waiting better copy takes the seek instead of a cue that is gone.
        pendingSwap?.let { swap ->
            pendingSwap = null
            startTrack(swap, playWhenReady = !paused)
        }
        val track = current ?: return
        if (replanning === track) {
            // The copy being opened takes it: this one is not heard again.
            replanSeekMs = millis
            _state.update { it.copy(positionMs = millis, positionSampledAtNanos = System.nanoTime(), seeks = it.seeks + 1) }
            return
        }
        val landed = track.decoder.seek(millis * 1_000)
        // TEMP seek diagnostics.
        DesktopTrackLog.log("seek performed: ${millis}ms on '${track.song.title}' ${if (landed) "ok" else "FAILED"}")
        // The stretcher still holds audio from before the seek, which would play first; and a
        // listener who has moved the playhead is past the handoff, so the ease ends here — as it
        // does on Android.
        track.dropTempo()
        sink.flush()
        framesWritten = sink.framesPlayed()
        speedProcessor?.reset()
        spatial?.reset()
        spatialIncoming?.reset()
        // A seek is not a continuous signal, so the filters are cleared rather than left ringing
        // with the audio from before it — a strong band otherwise rings that state out over the
        // first moments of the new position.
        equalizer.reset()
        equalizerIncoming.reset()
        silence?.reset()
        resetPlayhead(track, millis * 1_000)
        leadIn(track, millis * 1_000)
        // Cleared by [play] once the first of the new position's audio is on its way out.
        _state.update {
            it.copy(
                positionMs = millis,
                positionSampledAtNanos = System.nanoTime(),
                seeks = it.seeks + 1,
                awaitingAudio = true,
            )
        }
    }

    /** The track a second look is running for, started as it began playing. */
    @Volatile
    private var searchingBetterFor: String? = null

    /** As [searchingBetterFor], for a song that keeps its copy whatever is found. */
    @Volatile
    private var quietSearchFor: String? = null

    /** The song a lossless copy was found for that could not be used while it plays. */
    @Volatile
    private var losslessNextFor: String? = null

    private fun betterCopyOf(videoId: String): BetterCopy = when (videoId) {
        losslessNextFor -> BetterCopy.NEXT_PLAY
        quietSearchFor -> BetterCopy.LOOKING
        else -> if (DesktopSourceRegistry.leftUnanswered()) BetterCopy.UNANSWERED else BetterCopy.SETTLED
    }

    /**
     * The incoming track whose raced resolve is still waiting on a better copy — see
     * [upgradeIncoming]. Separate from [searchingBetterFor] because both can be running at once:
     * the playing track's search and the next one's.
     */
    @Volatile
    private var incomingSearchingFor: String? = null

    /** How much of the incoming track the blend has already played, in source time. */
    private fun incomingElapsedUs(): Long =
        (incomingSourceFrames * 1_000_000.0 / sink.format.sampleRate.coerceAtLeast(1)).toLong()

    private fun publishTrack(track: Track, isPlaying: Boolean, positionUs: Long = track.startUs) {
        _state.value = DesktopPlaybackState(
            song = track.song,
            isPlaying = isPlaying,
            volume = volume,
            isLoading = false,
            positionMs = positionUs / 1_000,
            positionSampledAtNanos = System.nanoTime(),
            // A track opened, or the playing one replaced, starts the playhead somewhere new.
            seeks = _state.value.seeks + 1,
            durationMs = (track.decoder.durationUs ?: 0L) / 1_000,
            // What the decoder is actually being fed, falling back to what the source promised only
            // until something has been measured.
            streamFormat = track.decoder.measuredFormat ?: track.stream.format,
            streamSourceId = track.stream.sourceId,
            searchingBetter = track.song.videoId.let { it == searchingBetterFor || it == incomingSearchingFor },
            betterCopy = if (track.stream.isLocalFile) BetterCopy.NOT_SOUGHT else betterCopyOf(track.song.videoId),
            smartAnalysis = analysisStatus(track),
        )
    }

    /** Position from what the device has actually rendered, not from what has been decoded. */
    private fun publishPosition(track: Track) {
        val format = sink.format
        if (format.sampleRate == 0) return
        if (displaySwitched) {
            val incoming = upcoming ?: return
            val positionMs = incomingHeardUs(incoming) / 1_000
            val sampledAt = System.nanoTime()
            if (_state.value.positionMs / 250 == positionMs / 250) return
            _state.update {
                it.copy(
                    positionMs = positionMs,
                    positionSampledAtNanos = sampledAt,
                    isPlaying = !paused,
                    mixing = isSmartMixInProgress(),
                )
            }
            return
        }
        val positionMs = (playhead.at(sink.framesPlayed()) / 1_000).coerceAtLeast(0)
        // Taken with the reading, here on the audio thread: see DesktopPlaybackState.
        val sampledAt = System.nanoTime()
        if (_state.value.song?.videoId != track.song.videoId) return
        requestAnalysisAround(track)
        val status = analysisStatus(track)
        // Published when the clock moves *or* when Automix's answer does.
        val moved = _state.value.positionMs / 250 != positionMs / 250
        if (!moved && _state.value.smartAnalysis == status) return
        _state.update {
            it.copy(
                positionMs = positionMs,
                positionSampledAtNanos = sampledAt,
                isPlaying = !paused,
                smartAnalysis = status,
                mixing = isSmartMixInProgress(),
            )
        }

        maybeStartCrossfade(track, positionMs)
    }

    /**
     * Matches Android's Automix signal: a plain equal-power fallback is still a crossfade, but it
     * does not light the Automix animation unless analysis changed the style, cue or tempo.
     */
    private fun isSmartMixInProgress(): Boolean {
        val plan = activePlan ?: return false
        return automixEnabled && fadeRemaining > 0 && (
            plan.transitionStyle == TransitionStyle.DJ_BLEND ||
                plan.transitionStyle == TransitionStyle.DJ_FILTER ||
                plan.incomingCueTime > 0.0 ||
                plan.incomingPlaybackRate != 1.0
            )
    }

    /** Both halves of the next transition, for the player's Automix line. */
    private fun analysisStatus(track: Track): SmartAnalysis = SmartAnalysis(
        current = analyzer.stateFor(track.song.videoId),
        next = analyzer.stateFor(upcoming?.song?.videoId ?: nextSong?.videoId.orEmpty()),
    )

    private fun maybeStartCrossfade(track: Track, positionMs: Long) {
        val incoming = upcoming
        if (incoming == null) {
            // A next track not open yet — held back from read-ahead, or still resolving — is
            // still planned for on its catalogue length, so the marker shows from the start of the
            // song rather than only once the incoming deck is open.
            val held = nextSong
            val duration = (track.decoder.durationUs ?: 0L) / 1_000
            if (held == null || duration <= 0) {
                _state.update { it.copy(transitionWindow = null) }
                return
            }
            val nextMs = (held.durationText.durationSeconds() * 1_000).toLong()
            val plan = transitionPlan(track, held, nextMs, positionMs, duration)
            publishTransitionWindow(track, plan, duration)
            armAddonUpcoming(held, plan, positionMs, duration)
            return
        }
        if (fadeRemaining > 0) return
        if (track.dop || incoming.dop) {
            // DSD plays to its end and the next song follows: there is no mix to announce.
            if (_state.value.transitionWindow != null) _state.update { it.copy(transitionWindow = null) }
            return
        }
        val duration = (track.decoder.durationUs ?: return) / 1_000
        if (duration <= 0) return

        val plan = transitionPlan(track, incoming.song, (incoming.decoder.durationUs ?: 0L) / 1_000, positionMs, duration)
        publishTransitionWindow(track, plan, duration)

        if (!plan.shouldStart || plan.blocked) return
        armIncomingBlend(incoming, plan)
    }

    /**
     * Open the blend that is already armed on both decks. Shared by the position-gated planner and
     * by a manual skip that asks to mix now: the only difference is which [TransitionPlan] is handed
     * in, so both routes get the same cue, tempo, echo and texture arming.
     */
    private fun armIncomingBlend(incoming: Track, plan: TransitionPlan) {
        val seconds = plan.fadeSeconds.takeIf { it > 0 } ?: return
        // A planned transition says where the incoming track should be entered, which is the whole
        // difference between Automix and a crossfade.
        if (plan.incomingCueTime > 0) {
            val cueUs = (plan.incomingCueTime * 1_000_000).toLong()
            incoming.decoder.seek(cueUs)
            // The track now begins here, and every position reported for it is measured from it.
            // Left at zero, the scrubber and the lyrics ran the whole cue behind the audio for the
            // rest of the track — which only a manual seek could put right.
            incoming.startUs = cueUs
        }
        DesktopTrackLog.log(
            "transition into '${incoming.song.title}': ${"%.1f".format(seconds)}s" +
                ", ${plan.transitionStyle}" +
                (if (plan.transitionBeats > 0) ", ${plan.transitionBeats} beats" else "") +
                (if (plan.incomingCueTime > 0) ", cued at ${"%.1f".format(plan.incomingCueTime)}s" else ""),
        )
        fadeTotal = (seconds * sink.format.sampleRate * sink.format.channels).toInt()
        val echoTail = (echoTailSeconds(plan.echoSeconds) * sink.format.sampleRate * sink.format.channels).toInt()
        // The beat-roll and reverb-tail are the subtler alternative to a planned echo, so they only
        // arm on a smart DJ transition the planner gave no echo to, and never stack with one.
        val djStyle = plan.transitionStyle == TransitionStyle.DJ_BLEND ||
            plan.transitionStyle == TransitionStyle.DJ_FILTER
        val noEcho = plan.echoSeconds <= 0.0
        beatRepeatActive = noEcho && djStyle && plan.beatSeconds > 0.0 && plan.transitionBeats >= 4
        reverbActive = noEcho && djStyle
        val textureKind = if (noEcho && djStyle) chooseTexture(plan) else TransitionTexture.NONE
        textureActive = textureKind != TransitionTexture.NONE
        beatRepeatLatched = false
        transitionBeatRepeat = if (beatRepeatActive) {
            val division = if (plan.beatSeconds < EIGHTH_NOTE_MAX_BEAT_SECONDS) 2.0 else 1.0
            DesktopTransitionBeatRepeat(sink.format.sampleRate, sink.format.channels)
                .also { it.configure(plan.beatSeconds / division) }
        } else null
        transitionReverb = if (reverbActive) {
            DesktopTransitionReverb(sink.format.sampleRate, sink.format.channels).also { it.reset() }
        } else null
        transitionTexture = if (textureActive) {
            newTexture(textureKind, sink.format.sampleRate, sink.format.channels).also { it.reset() }
        } else null
        val fxTail = (
            (if (beatRepeatActive) ROLL_TAIL_SECONDS else 0.0) +
                (if (reverbActive) REVERB_TAIL_SECONDS else 0.0) +
                (if (textureActive) TEXTURE_TAIL_SECONDS else 0.0)
            ).let { (it * sink.format.sampleRate * sink.format.channels).toInt() }
        transitionTotal = fadeTotal + echoTail + fxTail
        fadeRemaining = transitionTotal
        incomingSourceFrames = 0.0
        activePlan = plan
        incoming.tempo = if (plan.incomingPlaybackRate > 1.0001) {
            DesktopTempoBuffer(sink.format.channels, sink.format.sampleRate).also {
                it.speed = plan.incomingPlaybackRate.toFloat()
            }
        } else null
        incoming.tempoRate = plan.incomingPlaybackRate.coerceAtLeast(1.0)
        transitionEcho = if (plan.echoSeconds > 0.0) {
            DesktopTransitionEcho(sink.format.sampleRate, sink.format.channels).also { it.configure(plan.echoSeconds) }
        } else null
        outgoingFilter.flush()
        incomingFilter.flush()
        blendActive = true
    }

    /**
     * Which texture the outgoing tail gets for this plan, read from what the planner already knows
     * about the pair rather than from a user choice — one effect is applied per transition, never a
     * stack. Fast, sparse material takes the bit-crush; a tempo gap between the two grids takes the
     * phaser's whoosh to bridge it; slow, sustained material takes the vibrato's pitch sway; two
     * vocals singing over each other take the stereo spread to pull them apart. The flanger is the
     * default when nothing more specific applies.
     */
    private fun chooseTexture(plan: TransitionPlan): TransitionTexture {
        val bpm = plan.outgoingBpm
        if (bpm <= 0.0) return TransitionTexture.FLANGER
        val gap = kotlin.math.abs(plan.incomingBpm - plan.outgoingBpm)
        return when {
            plan.vocalOverlap >= 0.5 -> TransitionTexture.STEREO
            bpm >= 128.0 && plan.vocalOverlap <= 0.15 -> TransitionTexture.CRUSH
            gap > 4.0 -> TransitionTexture.PHASER
            bpm < 95.0 -> TransitionTexture.VIBRATO
            else -> TransitionTexture.FLANGER
        }
    }

    private fun newTexture(
        kind: TransitionTexture,
        sampleRate: Int,
        channels: Int,
    ): DesktopTransitionTexture = when (kind) {
        TransitionTexture.CRUSH -> DesktopTransitionCrush(sampleRate, channels)
        TransitionTexture.PHASER -> DesktopTransitionPhaser(sampleRate, channels)
        TransitionTexture.VIBRATO -> DesktopTransitionVibrato(sampleRate, channels)
        TransitionTexture.STEREO -> DesktopTransitionStereo(sampleRate, channels)
        else -> DesktopTransitionFlanger(sampleRate, channels)
    }

    /** The marker on the scrubber, showing where the mix will happen before it happens. */
    private fun publishTransitionWindow(track: Track, plan: TransitionPlan, duration: Long) {
        val status = analysisStatus(track)
        val markable = !plan.blocked &&
            plan.markerVisible &&
            status.current == TrackAnalysisState.ANALYSED &&
            status.next in MEASURED_ENOUGH_TO_ENTER_ON
        _state.update {
            it.copy(
                transitionWindow = if (markable) {
                    TransitionWindow(
                        start = (plan.transitionStart * 1_000.0 / duration).toFloat().coerceIn(0f, 1f),
                        end = (plan.transitionEnd * 1_000.0 / duration).toFloat().coerceIn(0f, 1f),
                    )
                } else {
                    null
                },
            )
        }
    }

    /**
     * Resolves the held-back addon track once the transition into it is [ADDON_ARM_LEAD_MS] away —
     * Android's arming, with a longer lead because an addon is slower to answer than a cache.
     *
     * The plan is made on the next song's catalogue length, since it has no decoder yet; the
     * analysis it reads is already there, measured on YouTube Opus. A track that would not blend
     * is armed the same distance before its end, so the hand-over is still gapless.
     */
    private fun armAddonUpcoming(song: Song, plan: TransitionPlan, positionMs: Long, duration: Long) {
        if (awaitingArm.get() !== song) return
        val startMs = if (!plan.blocked && plan.fadeSeconds > 0) {
            (plan.transitionStart * 1_000).toLong()
        } else {
            duration - transitionSecondsFor(song) * 1_000L
        }
        if (startMs - positionMs > ADDON_ARM_LEAD_MS) return
        // Whichever of this thread and a newer [prepareNext] gets there first owns it.
        if (!awaitingArm.compareAndSet(song, null)) return
        DesktopTrackLog.log(
            "arming '${song.title}' ${"%.1f".format((startMs - positionMs).coerceAtLeast(0) / 1_000.0)}s " +
                "before its transition",
        )
        resolveUpcoming(song, race = true)
    }

    /** What the shared planner makes of this pair. */
    private fun transitionPlan(
        track: Track,
        next: Song,
        nextDurationMs: Long,
        positionMs: Long,
        durationMs: Long,
    ): TransitionPlan {
        val manualSeconds = crossfadeSeconds
        val smart = automixEnabled
        if (!smart && manualSeconds <= 0) return TransitionPlan()
        return planTransition(
            analysis = analyzer.analysisFor(track.song.videoId),
            nextAnalysis = analyzer.analysisFor(next.videoId),
            currentTrack = track.song.transitionInfo(durationMs),
            nextTrack = next.transitionInfo(nextDurationMs),
            currentTime = positionMs / 1_000.0,
            duration = durationMs / 1_000.0,
            fadeSeconds = if (manualSeconds > 0) manualSeconds.toDouble() else AUTOMIX_FALLBACK_SECONDS.toDouble(),
            mode = if (smart) CrossfadeMode.SMART else CrossfadeMode.STANDARD,
            advanced = smart,
            // A fixed phrase length only means anything under Automix; a manual
            // crossfade keeps its slider length.
            phraseBars = if (smart) automixPhraseBars else 0,
            // The last/first 30 s window; the phone's planner calls leave it off.
            mixWindow = true,
        )
    }

    private fun closeEverything() {
        dropPendingSwap()
        current?.decoder?.close()
        upcoming?.decoder?.close()
        current = null
        upcoming = null
        sink.close()
    }

    // ---- output precision ------------------------------------------------

    @Volatile private var preferFloat = false
    @Volatile private var spatialEnabled = false

    @Volatile private var soundShape = SoundShape.NONE
    @Volatile private var skipSilenceEnabled = false
    @Volatile private var automixPerformance = AutomixPerformanceMode.BALANCED

    /** Android's "Automix performance": how much CPU background analysis may use. */
    fun setAutomixPerformance(mode: AutomixPerformanceMode) {
        automixPerformance = mode
    }

    /** Android's "Spatial audio". */
    /**
     * Aims the equaliser and the stages beside it.
     *
     * The curve is rendered by the caller because working out the make-up attenuation walks the
     * whole response ([EqCurve]), and the audio thread is the one place that must not do that.
     */
    internal fun setSound(shape: SoundShape) {
        soundShape = shape
    }

    fun setEqualizer(enabled: Boolean, curve: EqCurve, balance: Float) =
        setSound(soundShape.copy(equalizer = enabled, curve = curve, balance = balance.coerceIn(-1f, 1f)))

    fun setSpatialAudio(enabled: Boolean) {
        spatialEnabled = enabled
    }

    /** Android's "Skip silence", on the same terms. */
    fun setSkipSilence(enabled: Boolean) {
        skipSilenceEnabled = enabled
        if (!enabled) silence?.reset()
    }

    private fun precisionBytes(): Int = if (preferFloat) 4 else 2

    /** Android's "Output precision", which is two rungs there and two here. */
    fun setOutputPrecision(mode: String) {
        val wanted = mode.uppercase() == "FLOAT_32"
        if (wanted == preferFloat) return
        preferFloat = wanted
        commands += Command.Reconfigure
    }

    /** The level in dB the song playing would get under other levelling settings; null with nothing playing. */
    internal fun levelWith(choice: DesktopVolumeLeveling.Choice): Float? =
        current?.let { DesktopVolumeLeveling.gainDb(it.replayGain, it.song.videoId, choice) ?: 0f }

    /** The file on this PC that is playing, with its part of it for a cue sheet's song; null for a stream. */
    internal fun playingFile(): Pair<java.nio.file.Path, DesktopCueSheet.Segment?>? = current?.takeIf { it.stream.isLocalFile }?.let {
        runCatching { java.nio.file.Path.of(it.stream.url) to DesktopCueSheet.segmentOf(it.song.videoId) }.getOrNull()
    }

    /**
     * The whole signal chain as it stands, for the pipeline readout: what arrived, what decoded it,
     * whether it is being resampled, what is processing it, and what it is being written to.
     */
    internal fun pipeline(): DesktopAudioPipeline {
        val track = current
        val decoded = track?.decoder?.outputFormat
        val out = sink.format
        val device = sink.deviceFormat
        val direct = device?.takeIf { it.exclusive }
        val dop = track?.dop == true
        val shape = if (pure || dop) SoundShape.NONE else soundShape
        // What FFmpeg actually found in the stream wins over what its URL said: a YouTube stream's
        // URL only names the container ("webm"), not the Opus inside it.
        val advertised = track?.stream?.format
        val measured = track?.decoder?.measuredFormat
        val source = when {
            measured == null -> advertised
            advertised == null -> measured
            else -> advertised.copy(
                codec = measured.codec ?: advertised.codec,
                // The rate the stream was picked at; a decoder often cannot state one for Opus.
                kbps = advertised.kbps ?: measured.kbps,
                sampleRateHz = measured.sampleRateHz ?: advertised.sampleRateHz,
                bitDepth = measured.bitDepth ?: advertised.bitDepth,
                channels = measured.channels ?: advertised.channels,
            )
        }
        return DesktopAudioPipeline(
            sourceFormat = source,
            decoderName = measured?.codec ?: advertised?.codec,
            decodedSampleRateHz = decoded?.sampleRate,
            decodedChannels = decoded?.channels,
            outputSampleRateHz = out.sampleRate.takeIf { sink.isOpen },
            outputChannels = out.channels.takeIf { sink.isOpen },
            outputIsFloat = direct?.isFloat ?: out.isFloat.takeIf { sink.isOpen },
            outputBytesPerSample = direct?.containerBytes ?: out.bytesPerSample.takeIf { sink.isOpen },
            deviceName = sink.deviceName,
            deviceBus = sink.deviceBus,
            outputApi = sink.outputApi(device),
            device = device.takeIf { sink.isOpen },
            bufferBytes = direct?.bufferBytes ?: sink.bufferBytes,
            speedChanged = playbackSpeed != 1f || track?.tempo != null,
            mixing = blendActive,
            // The balance is the equalizer's own trim: it does nothing while that is off.
            balanceChanged = shape.equalizer && shape.balance != 0f,
            measuredPcm = measured,
            equalizerEnabled = shape.equalizer,
            equalizerPreampDb = shape.curve.preampDb.takeIf { shape.equalizer },
            parametricFilters = shape.filters.count { it.enabled }.takeIf { shape.equalizer } ?: 0,
            crossfeed = shape.crossfeed.takeIf { it != DesktopCrossfeed.Level.OFF }?.label,
            toneControl = shape.equalizer && shape.tone,
            impulseResponse = shape.impulse?.name,
            pureMode = pure,
            exclusiveRefusal = sink.exclusiveRefusal.takeIf { sink.isOpen },
            dop = dop,
            dsdNote = track?.dsdPlan?.note,
            skipSilence = skipSilenceEnabled && !pure && !dop,
            // As the processor itself decides: Atmos streams are never widened.
            spatialAudio = spatialEnabled && !pure && !dop && track?.stream?.isDolbyAtmos != true,
            levelingDb = track?.levelDb(),
            appVolume = volume,
        )
    }

    /** What the device actually accepted, for the settings screen to report. */
    fun outputSummary(): String = if (!sink.isOpen) "Not started" else with(sink.format) {
        val depth = if (isFloat) "32-bit float" else "${bytesPerSample * 8}-bit"
        "$depth · ${sampleRate / 1000.0} kHz · ${if (channels == 2) "stereo" else "$channels ch"}"
    }

    companion object {
        /** How many times a lossy substitute is asked to be beaten before the question is closed. */
        private const val LOSSLESS_FOLLOW_UPS = 2

        /** Avoid a decoder seek for sub-tick drift while an upgraded rendition is opening. */
        private const val UPGRADE_RESEEK_THRESHOLD_MS = 250L
        /** Tries at bringing a swapped-in copy to the playhead; see [cueAtPlayhead]. */
        private const val CUE_ATTEMPTS = 2
        /** How far past the expected seek time the second cue aims; seeks varied 1.7–7.7 s in logs. */
        private const val CUE_LEAD_MS = 2_000L
        /** A wait shorter than this shows no spinner, so a brief hiccup does not flash one. */
        private const val SPINNER_DELAY_NANOS = 400_000_000L
        private const val READ_AHEAD_US = DesktopDecodeAhead.AHEAD_SECONDS * 1_000_000L
        /** A cue further behind the playhead than its decode-ahead holds is given up on. */
        private const val MAX_SPLICE_CATCH_UP_US = READ_AHEAD_US
        /** How long a swapped-in copy may take to produce sound before it is given up on. */
        private const val CUE_TIMEOUT_MS = 10_000L

        /** Nearer the end than this, a better copy is kept for the next time; as on Android. */
        private const val MIN_LEFT_MS = 20_000L

        /** How much further into the song an unsure comparison is made again: past a quiet opening. */
        private const val SECOND_LOOK_MS = 20_000L
        /** Lengths further apart than this are different edits, whatever the title says. */
        private const val MAX_LENGTH_DIFFERENCE_US = 2_000_000L
        /** How long the playing copy's read-ahead gets to reach the part being compared. */
        private const val ALIGN_POLLS = 150
        private const val ALIGN_POLL_MS = 100L
        /** Room for the audio thread to read on while the two are copied out. */
        private const val ALIGN_MARGIN_US = 300_000L

        /** A copy must fill its decode-ahead window this fast, or it would stall while playing. */
        private val KEEP_UP_MS = DesktopDecodeAhead.AHEAD_SECONDS * 1_000L
        /** How long the output may fail to play before playback pauses and says so. */
        private const val DEVICE_LOST_PAUSE_MS = 3_000L
        /** DSD silence ahead of a DSD song; DACs mute for about this long while they change over. */
        private const val DOP_LEAD_IN_MS = 200

        /** Enough of a measurement on the incoming track to cue into it. */
        val MEASURED_ENOUGH_TO_ENTER_ON = setOf(
            TrackAnalysisState.ANALYSED,
            TrackAnalysisState.REFINING,
        )

        /** Where in a blend the player moves to the incoming song: halfway, as on Android. */
        private const val DISPLAY_SWITCH_AT = 0.5f

        /** Jitter tolerated in a republished beat anchor; see [publishBlend]. */
        private const val ANCHOR_TOLERANCE_NANOS = 25_000_000L

        private const val MIX_END_PADDING_FRAMES = 2_048
        private const val DEFAULT_TEMPO_OUTPUT_SAMPLES = 4_096
        private const val TEMPO_STEP_PER_BEAT = 0.0075
        private const val EASE_FALLBACK_SECONDS = 0.5

        /**
         * How far ahead of its transition a held-back addon track is resolved and opened. Android
         * arms 4s ahead from a disk cache; an addon has a network round trip or two and a fresh
         * stream to open, and an incoming track that is not ready by the transition misses it.
         */
        // An addon such as Lossless Bridge can take a minute to find a song and open it on a
        // slow connection; armed this early, the next song is usually ready in its better copy.
        private const val ADDON_ARM_LEAD_MS = 90_000L

        /** How long a better copy waits for the blend into its track to finish: up to a minute. */
        private const val BLEND_WAIT_POLLS = 300
        private const val BLEND_WAIT_POLL_MS = 200L

        const val MAX_CROSSFADE_SECONDS = 12
        const val AUTOMIX_FALLBACK_SECONDS = 6

        // ---- outgoing-track FX for a smart transition the planner gave no echo ----
        // A beat faster than this slices on the 1/8 (half-beat); slower material rolls on the 1/4
        // (whole beat), so the repeat never turns into a machine-gun at high tempi.
        private const val EIGHTH_NOTE_MAX_BEAT_SECONDS = 0.4
        /** Where in the fade the roll freezes and starts repeating, and how loud its send peaks. */
        private const val ROLL_START = 0.55f
        private const val ROLL_SEND = 0.5f
        /** Extra blend time so the roll and the reverb ring out after the outgoing dry is gone. */
        private const val ROLL_TAIL_SECONDS = 0.9
        private const val REVERB_TAIL_SECONDS = 1.4
        /** The reverb opens over the last part of the fade and holds through the tail. */
        private const val REVERB_START = 0.5f
        private const val REVERB_SEND = 0.55f
        /** The texture send widens or grits the outgoing tail over the last stretch of the fade. */
        private const val TEXTURE_START = 0.4f
        private const val TEXTURE_SEND = 0.4f
        private const val TEXTURE_TAIL_SECONDS = 0.6
    }
}
