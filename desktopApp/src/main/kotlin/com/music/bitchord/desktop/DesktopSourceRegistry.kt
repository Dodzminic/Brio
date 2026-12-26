package com.music.bitchord.desktop

import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.Song
import com.music.bitchord.desktop.connect.DataPreferences
import com.music.bitchord.desktop.connect.FormatCheck
import com.music.bitchord.desktop.connect.JamendoProvider
import com.music.bitchord.desktop.connect.MusicProvider
import com.music.bitchord.desktop.connect.NavidromeProvider
import com.music.bitchord.desktop.connect.ProviderAbility
import com.music.bitchord.desktop.connect.SourceHealthBook
import com.music.bitchord.desktop.connect.SourceState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeoutOrNull

/** What playback got to start with, and what is still being looked for. */
internal class DesktopLiveResolution(
    val stream: DesktopStream,
    /**
     * The substitution search that had not finished when sound started, or null when nothing is
     * outstanding.
     */
    val pendingSubstitute: Deferred<DesktopStream?>? = null,
)

internal data class DesktopSourceDescriptor(
    val id: String,
    val name: String,
    val detail: String,
    val kind: DesktopSourceKind,
    val configured: Boolean,
    val enabled: Boolean,
    val supportsLossless: Boolean,
    /** Enabled, but the ceiling in force will not let it answer a stream. */
    val skippedByQuality: Boolean = false,
)

/** Desktop counterpart of Android's SourceRegistry. */
internal object DesktopSourceRegistry {
    private class AddonProvider(override val config: DesktopSourceConfig) : MusicProvider {
        override val abilities get() = setOfNotNull(
            ProviderAbility.SEARCH, ProviderAbility.MATCH, ProviderAbility.LOSSLESS, ProviderAbility.SAVE.takeIf { saysDownloads },
        )
        override val inTrouble get() = DesktopAddonSource.inTrouble(config)
        override val saysDownloads get() = DesktopAddonSource.allowsDownloads(config)

        override suspend fun search(query: String, limit: Int) = DesktopAddonSource.search(config, query, limit)

        override suspend fun resolve(song: Song, quality: String?): Result<DesktopStream?> =
            DesktopAddonSource.stream(config, song, quality)

        override suspend fun resolveOwned(song: Song, quality: String?): Result<DesktopStream?> =
            DesktopAddonSource.stream(config, song, quality, picked = true)

        override suspend fun matches(song: Song): List<Song> = DesktopAddonSource.matches(config, song)

        override suspend fun test() = DesktopAddonSource.health(config)
    }

    private class JioProvider(override val config: DesktopSourceConfig) : MusicProvider {
        override val abilities = setOf(ProviderAbility.SEARCH, ProviderAbility.MATCH, ProviderAbility.LOSSY)
        override val inTrouble = false
        override val mayDownload = true

        override suspend fun search(query: String, limit: Int) = DesktopJioSaavn.search(query, limit)

        override suspend fun resolve(song: Song, quality: String?): Result<DesktopStream?> =
            DesktopJioSaavn.stream(song.videoId).also { answered(config, it) }

        override suspend fun matches(song: Song): List<Song> = DesktopJioSaavn.matches(song)

        override suspend fun test() = timed(config) { DesktopJioSaavn.search(TEST_QUERY, 1) }
    }

    private class YouTubeProvider(override val config: DesktopSourceConfig) : MusicProvider {
        override val abilities = setOf(ProviderAbility.SEARCH, ProviderAbility.MATCH, ProviderAbility.LOSSY)
        override val inTrouble = false
        override val mayDownload = true

        override suspend fun search(query: String, limit: Int) = DesktopSearchClient.search(query, SearchFilter.SONGS)

        override suspend fun resolve(song: Song, quality: String?): Result<DesktopStream?> =
            DesktopStreamClient.resolve(song, youtubeCeiling(quality)).map { it.copy(sourceId = config.id) }.also { answered(config, it) }

        /** Allows an unavailable module/Jio stream to fall back by identity. */
        override suspend fun matches(song: Song): List<Song> = youTubeMatches(song)

        override suspend fun test() = timed(config) { DesktopSearchClient.search(TEST_QUERY, SearchFilter.SONGS) }
    }

    /** A built-in that sent a song is up. One song it could not send says nothing about the rest. */
    private fun answered(config: DesktopSourceConfig, answer: Result<DesktopStream?>) {
        if (answer.getOrNull() != null) SourceHealthBook.heard(config.id, null, null)
    }

    private suspend fun timed(config: DesktopSourceConfig, question: suspend () -> Result<*>): Result<String> {
        val began = System.nanoTime()
        val answer = question()
        SourceHealthBook.heard(config.id, answer.exceptionOrNull(), (System.nanoTime() - began) / 1_000_000)
        return answer.map { config.displayName }
    }

    /** How [config] is spoken to, or null for one Brio keeps but does not use. */
    fun provider(config: DesktopSourceConfig): MusicProvider? = when (config.kind) {
        DesktopSourceKind.ADDON -> AddonProvider(config)
        DesktopSourceKind.CUSTOM_MODULE, DesktopSourceKind.MODULE -> null
        DesktopSourceKind.JIOSAAVN -> JioProvider(config)
        DesktopSourceKind.YOUTUBE -> YouTubeProvider(config)
        DesktopSourceKind.NAVIDROME -> NavidromeProvider(config)
        DesktopSourceKind.JAMENDO -> if (JamendoProvider.allowed) JamendoProvider(config) else null
    }

    /** One real question to [config], because the listener asked for it. */
    suspend fun test(config: DesktopSourceConfig): Result<String> {
        val provider = provider(config) ?: return Result.failure(DesktopAddonException("Brio no longer uses this kind of source"))
        SourceHealthBook.checking(config.id)
        val answer = provider.test()
        // Whatever went wrong before anything was sent.
        if (SourceHealthBook.of(config.id).state == SourceState.CHECKING) SourceHealthBook.heard(config.id, answer.exceptionOrNull(), null)
        return answer
    }

    private const val TEST_QUERY = "music"

    private val MusicProvider.descriptor get() = config.descriptor()

    /** YouTube Music's copies of [song], most confident first, found by title and artist. */
    private suspend fun youTubeMatches(song: Song): List<Song> {
        if (song.title.isBlank() || song.isVideo) return emptyList()
        for (query in DesktopTrackMatcher.queries(song)) {
            val candidates = DesktopSearchClient.search(query, SearchFilter.SONGS)
                .getOrDefault(emptyList())
                .mapNotNull { (it as? SearchResult.Track)?.song }
            DesktopTrackMatcher.ranked(candidates, song).ifEmpty { null }?.let { return it }
        }
        return emptyList()
    }

    /**
     * The YouTube upload Automix measures [song] on: the row itself when it is one, else the best
     * YouTube Music match for an addon, module or JioSaavn row. Android's
     * `TrackAnalyzer.analysisUriFor` does the same.
     */
    suspend fun youTubeIdentity(song: Song): Song? = when {
        hasYouTubeOriginal(song) -> song
        // A row picked from the Addons search is that addon's or nothing — no YouTube search and
        // Opus fetch behind it just to measure it. Left unmeasured, as in a party.
        DesktopAddonSource.parseTrack(song.videoId) != null -> null
        else -> youTubeMatches(song).firstOrNull()
    }

    /** One source's answer to "which copies have you of this?", for Brio Resolve. */
    class SourceAnswer(
        val source: DesktopSourceDescriptor,
        /** What it holds, the recording asked for and other versions alike; nothing has been opened. */
        val copies: List<Song>,
        /** The source itself says its songs may be saved. */
        val saysDownloads: Boolean,
        /** Not asked, because the sound quality in Settings leaves it out. */
        val leftOut: Boolean = false,
        val silent: Boolean = false,
    )

    /**
     * Asks every source that is switched on which copies it has, each heard as it answers. Only names
     * and lengths come back: no stream is opened, and which copy is the right one is not decided here.
     */
    suspend fun whoHas(song: Song, heard: (SourceAnswer) -> Unit) = coroutineScope {
        val asked = playbackAdapters(null).map { it.config.id }.toSet()
        adapters().forEach { source ->
            launch(Dispatchers.IO) {
                val says = source.saysDownloads
                if (source.config.id !in asked) return@launch heard(SourceAnswer(source.descriptor, emptyList(), says, leftOut = true))
                val found = withTimeoutOrNull(SUBSTITUTE_TIMEOUT_MS) { runCatching { candidates(source, song) }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.getOrNull() }
                // The addon's word on downloads is learned with its first answer.
                heard(SourceAnswer(source.descriptor, found.orEmpty(), source.saysDownloads, silent = found == null))
            }
        }
    }

    /** What a search turns up, whether or not it is the same recording. */
    private suspend fun candidates(source: MusicProvider, song: Song): List<Song> {
        val query = DesktopTrackMatcher.queries(song).firstOrNull() ?: return emptyList()
        return source.search(query, WHO_HAS_LIMIT).getOrThrow().mapNotNull { (it as? SearchResult.Track)?.song ?: (it as? SearchResult.TopTrack)?.song }.distinctBy { it.videoId }.take(WHO_HAS_LIMIT)
    }

    /** What [copy]'s own source says it would send for it now, or null when it would send nothing playable. */
    suspend fun formatOf(copy: Song, sourceId: String): DesktopStreamFormat? {
        val source = playbackAdapters(null).firstOrNull { it.config.id == sourceId } ?: return null
        return source.resolveOwned(copy, null).getOrNull()?.takeIf { playableHere(source, it) }?.format
    }

    private const val WHO_HAS_LIMIT = 25

    /**
     * Whether resolving [song] could ask an addon for it — an addon's own row, or a YouTube row
     * with an addon ranked above YouTube to substitute it.
     *
     * Such a track is not read ahead: an addon is only asked for a stream once the track is about
     * to play, as on Android, whose read-ahead only warms sources that are
     * `worthPrefetching`.
     */
    fun mayServeFromAddon(song: Song): Boolean {
        val addons = playbackAdapters(null).filter { it.config.isUserAdded }
        if (addons.isEmpty()) return false
        if (DesktopAddonSource.parseTrack(song.videoId) != null) return true
        return hasYouTubeOriginal(song) && !song.isVideo && !DesktopOriginalVersion.isPinned(song.videoId)
    }

    private fun DesktopSourceConfig.descriptor() = DesktopSourceDescriptor(
        id = id,
        name = displayName,
        detail = if (kind.needsServer && baseUrl.isBlank()) "Setup required" else kind.detail,
        kind = kind,
        configured = isComplete,
        enabled = enabled,
        supportsLossless = kind.supportsLossless,
        skippedByQuality = enabled && !DesktopPersistence().audioQuality().permits(kind),
    )

    private fun configs(): List<DesktopSourceConfig> = DesktopPersistence().sourceConfigs()

    /**
     * The sources a *stream* may come from: enabled, complete, and permitted by the ceiling in
     * force.
     */
    private fun playbackAdapters(quality: String?, forDownload: Boolean = false): List<MusicProvider> {
        val ceiling = ceiling(quality)
        return adapters(forDownload).filter { ceiling.permits(it.config.kind) }
    }

    /**
     * For a download, minus any source that does not let its songs be saved (an addon's
     * `allowDownloads: 0`), so the next source in line serves the file.
     */
    private fun adapters(forDownload: Boolean = false): List<MusicProvider> =
        configs()
            .inSourceOrder()
            .filter { it.enabled && it.isComplete }
            .mapNotNull(::provider)
            .filterNot { forDownload && !it.mayDownload }

    fun descriptors(): List<DesktopSourceDescriptor> = configs()
        .inSourceOrder()
        .map { it.descriptor() }

    fun isEnabled(sourceId: String): Boolean = configs().firstOrNull { it.id == sourceId }?.enabled == true

    /** Searching is YouTube Music's job, and only YouTube Music's. */
    suspend fun search(query: String, filter: SearchFilter): Result<List<SearchResult>> =
        DesktopSearchClient.search(query, filter)

    suspend fun resolve(
        song: Song,
        quality: String?,
        excludedSourceId: String? = null,
        /** A download: addons that said `allowDownloads: 0` are left out, see [adapters]. */
        forDownload: Boolean = false,
    ): Result<DesktopStream> = runCatching {
        val available = playbackAdapters(quality, forDownload)
        val moduleReference = DesktopModuleSource.parseTrack(song.videoId)
        val addonReference = DesktopAddonSource.parseTrack(song.videoId)
        val owned = when {
            addonReference != null -> available.firstOrNull { it.config.id == addonReference.sourceId }
            song.videoId.startsWith("jiosaavn:") -> available.firstOrNull { it.config.kind == DesktopSourceKind.JIOSAAVN }
            else -> null
        }

        // A row from an addon that is out of the walk only for policy — a download from one whose
        // manifest says `allowDownloads: 0` — is looked up elsewhere, like any other track, rather
        // than refused the way a disabled source's row is. So is a row saved from a module source,
        // which Brio no longer runs.
        val heldBack = moduleReference != null || addonReference != null && owned == null &&
            configs().any { it.id == addonReference.sourceId && it.enabled && it.isComplete }
        if (!heldBack && (addonReference != null || song.videoId.startsWith("jiosaavn:"))) {
            if (owned == null) error("The source for this track is disabled or no longer configured")
            // This path has nothing to race.
            DesktopTrackLog.log(
                "resolving '${song.title}' — this row belongs to ${owned.descriptor.name}" +
                    ", asking at the ${(quality ?: DesktopPersistence().audioQuality().name).lowercase()} rung",
            )
            if (owned.config.id != excludedSourceId) {
                owned.resolveOwned(song, quality).getOrNull()
                    ?.takeIf { playableHere(owned, it) }
                    ?.let {
                        DesktopTrackLog.log(
                            "  ${owned.descriptor.name} served it at " +
                                it.format.summary.ifBlank { "an unstated format" },
                        )
                        return@runCatching it
                    }
                DesktopTrackLog.log("  ${owned.descriptor.name} had no usable stream for it")
            }
            // Android walks on to other active sources when the pinned source cannot produce a
            // stream.
            // Never YouTube under an addon's own row: its Opus is not the copy that was picked.
            for (fallback in available.filter {
                it !== owned && it.config.id != excludedSourceId &&
                    !(addonReference != null && it.config.kind == DesktopSourceKind.YOUTUBE)
            }) {
                val matched = fallback.match(song) ?: continue
                fallback.resolve(matched, quality).getOrNull()
                    ?.takeIf { playableHere(fallback, it) }
                    ?.let {
                        DesktopTrackLog.log(
                            "  fell through to ${fallback.descriptor.name} at " +
                                it.format.summary.ifBlank { "an unstated format" },
                        )
                        return@runCatching it
                    }
            }
            error("${owned.descriptor.name} did not return an audio stream")
        }

        // A normal YouTube row is offered to every higher-priority source first so a configured
        // FLAC/module or JioSaavn copy is used when available.
        for (source in available.filter {
            it.config.kind != DesktopSourceKind.YOUTUBE &&
                it.config.id != excludedSourceId &&
                !DesktopOriginalVersion.isPinned(song.videoId)
        }) {
            val matched = source.match(song) ?: continue
            source.resolve(matched, quality).getOrNull()
                ?.takeIf { playableHere(source, it) }
                ?.let { return@runCatching it }
        }
        val youtube = available.firstOrNull {
            it.config.kind == DesktopSourceKind.YOUTUBE && it.config.id != excludedSourceId
        }
            // YouTube is the non-removable fallback and is force-enabled on read.
            ?: error(
                if (excludedSourceId != null) {
                    "No other source has a copy of this track"
                } else {
                    "No enabled music source is configured"
                },
            )
        // A held-back addon row carries that addon's id, which means nothing to YouTube.
        val target = if (heldBack) youtube.match(song) ?: error("No other source has a copy of this track") else song
        youtube.resolve(target, quality).fold(
            onSuccess = { it ?: error("${youtube.descriptor.name} did not return an audio stream") },
            onFailure = { throw it },
        )
    }

    /**
     * Resolves a track for immediate playback, racing the sources ranked above YouTube against
     * YouTube itself.
     */
    suspend fun resolveLive(
        song: Song,
        quality: String?,
        excludedSourceId: String? = null,
    ): Result<DesktopLiveResolution> = runCatching {
        val available = playbackAdapters(quality)
        val owned = DesktopAddonSource.parseTrack(song.videoId) != null ||
            DesktopModuleSource.parseTrack(song.videoId) != null ||
            song.videoId.startsWith("jiosaavn:")
        if (owned) {
            return@runCatching DesktopLiveResolution(resolve(song, quality, excludedSourceId).getOrThrow())
        }

        val youtube = available.firstOrNull {
            it.config.kind == DesktopSourceKind.YOUTUBE && it.config.id != excludedSourceId
        }
        val higher = if (DesktopOriginalVersion.isPinned(song.videoId)) {
            // Sent back to YouTube's own upload by hand.
            DesktopTrackLog.log("'${song.title}' is pinned to YouTube's original by the listener")
            emptyList()
        } else {
            available.filter {
                it.config.kind != DesktopSourceKind.YOUTUBE && it.config.id != excludedSourceId
            }
        }
        lastAsked = higher.map { it.config }
        // Nothing outranks YouTube, so there is no race to run — this is the plain resolve.
        if (higher.isEmpty() || youtube == null) {
            return@runCatching DesktopLiveResolution(resolve(song, quality, excludedSourceId).getOrThrow())
        }

        // Both legs are parented to the registry's own scope rather than the caller's.
        DesktopTrackLog.log(
            "resolving '${song.title}' by '${song.artist}' — racing " +
                higher.joinToString { it.descriptor.name } + " against YouTube",
        )
        if (song.isVideo) {
            // A video upload is another recording, and can be another song altogether — the sources
            // are never asked to stand in for one.
            DesktopTrackLog.log("  this row is a video upload, so no source will be asked to match it")
        } else {
            DesktopTrackLog.log(
                "  asking for: " + DesktopTrackMatcher.queries(song).joinToString(" | ").ifBlank { "(nothing)" },
            )
        }
        val lookup = scope.async {
            withTimeoutOrNull(SUBSTITUTE_TIMEOUT_MS) { firstSubstitute(higher, song, quality) }
        }
        val fallback = scope.async { youtube.resolve(song, quality).getOrNull() }

        val quick: DesktopStream? = select {
            lookup.onAwait { it }
            // A YouTube leg that finished without a URL has not won anything.
            fallback.onAwait { stream -> if (stream != null) null else lookup.await() }
        }

        if (quick != null) {
            fallback.cancel()
            DesktopTrackLog.log(
                "substituted: '${song.title}' served by ${sourceNameFor(quick)} over YouTube" +
                    " at ${quick.format.summary.ifBlank { "an unstated format" }}",
            )
            // Winning the race is not the same as being the best copy.
            return@runCatching DesktopLiveResolution(quick, betterThan(quick, higher, song, quality))
        }

        val youtubeStream = fallback.await()
            ?: lookup.await()
            ?: error("No enabled music source could play this track")
        // Still running means it lost the race rather than ran out of answers.
        val pending = lookup.takeIf { it.isActive && upgradesWanted() }
        if (pending == null) lookup.cancel()
        if (pending != null) {
            DesktopTrackLog.log("'${song.title}' started on YouTube while the other sources keep looking")
        }
        DesktopLiveResolution(youtubeStream, pending)
    }

    /**
     * A patient second look for a copy that beats the one now playing, or null when nothing could.
     */
    private fun betterThan(
        playing: DesktopStream,
        candidates: List<MusicProvider>,
        song: Song,
        quality: String?,
    ): Deferred<DesktopStream?>? {
        if (playing.format.isLossless || !upgradesWanted()) return null
        val winnerRank = configs().firstOrNull { it.id == playing.sourceId }?.kind?.rank
            ?: DesktopSourceKind.YOUTUBE.rank
        val better = candidates.filter { it.config.kind.rank < winnerRank }
        if (better.isEmpty()) return null
        DesktopTrackLog.log(
            "still looking for a better copy of '${song.title}' from " +
                better.joinToString { it.descriptor.name },
        )
        // The registry's own scope, like both legs of the race above: this outlives the call that
        // started it by design.
        return scope.async { withTimeoutOrNull(UPGRADE_TIMEOUT_MS) { firstSubstitute(better, song, quality, GRACE_MS) } }
    }

    /** Whether a better copy may be looked for once a song has one it can play. */
    private fun upgradesWanted(): Boolean = DataPreferences.mayUpgrade()

    /**
     * The first usable stream from any of [sources], each asked in parallel. With [graceMs], for when
     * nobody is waiting, the others get that much longer and the best of what arrived is taken; equal
     * copies go by the listener's own order.
     */
    private suspend fun firstSubstitute(
        sources: List<MusicProvider>,
        song: Song,
        quality: String?,
        graceMs: Long = 0L,
    ): DesktopStream? = coroutineScope {
        val all = sources.map { source -> async { openBest(source, song, quality) } }
        val running = all.toMutableList()
        try {
            while (running.isNotEmpty()) {
                val done = select<Deferred<DesktopStream?>> {
                    running.forEach { candidate -> candidate.onAwait { candidate } }
                }
                running -= done
                val first = done.await() ?: continue
                if (graceMs <= 0 || running.isEmpty()) return@coroutineScope first
                withTimeoutOrNull(graceMs) { running.joinAll() }
                return@coroutineScope all.filter { it.isCompleted }.mapNotNull { it.await() }.best(quality)
            }
            null
        } finally {
            running.forEach { it.cancel() }
        }
    }

    /**
     * The best copy any source above YouTube holds of a song that is still to come. Nobody is
     * waiting, so every source is heard out, where the live race takes the first to answer. What is
     * promised is opened and measured before it counts.
     */
    suspend fun lookAhead(song: Song, quality: String?): DesktopStream? {
        if (!upgradesWanted() || song.isVideo || !hasYouTubeOriginal(song) || DesktopOriginalVersion.isPinned(song.videoId)) return null
        val offered = coroutineScope {
            playbackAdapters(quality)
                .filter { it.config.kind != DesktopSourceKind.YOUTUBE }
                .map { source -> async { withTimeoutOrNull(UPGRADE_TIMEOUT_MS) { openBest(source, song, quality) } } }
                .awaitAll()
                .filterNotNull()
        }
        return firstTrue(offered, quality, FormatCheck::verified)
    }

    /** The best of [offered] that is what it says, opening no more of them than it takes to know. */
    internal suspend fun firstTrue(offered: List<DesktopStream>, quality: String?, verify: suspend (DesktopStream) -> DesktopStream?): DesktopStream? {
        val left = offered.toMutableList()
        var held: DesktopStream? = null
        while (left.isNotEmpty()) {
            val next = left.best(quality) ?: break
            if (held != null && betterOf(held, next, quality) === held) break
            left.removeAt(left.indexOfFirst { it === next })
            held = betterOf(held, verify(next) ?: continue, quality)
        }
        return held
    }

    private fun List<DesktopStream>.best(quality: String?): DesktopStream? =
        fold<DesktopStream, DesktopStream?>(null) { held, next -> betterOf(held, next, quality) }

    /** The sources ranked above YouTube when a song was last looked up. */
    @Volatile
    private var lastAsked: List<DesktopSourceConfig> = emptyList()

    /**
     * Whether one of them is refusing or failing, so a better copy cannot be ruled out. Memory only:
     * the audio thread asks.
     */
    fun leftUnanswered(): Boolean = lastAsked.any {
        // With upgrades off nobody waited for the answer, so nothing can be said about it either.
        !upgradesWanted() || if (it.kind == DesktopSourceKind.ADDON) DesktopAddonSource.inTrouble(it) else SourceHealthBook.troubled(it.id)
    }

    /** Whether a [stream] found earlier may still serve [song], after any change in Settings since. */
    fun usable(song: Song, stream: DesktopStream, quality: String?): Boolean =
        !DesktopOriginalVersion.isPinned(song.videoId) &&
            playbackAdapters(quality).any { it.config.id == stream.sourceId && playableHere(it, stream) }

    /** Whether a copy found after the fact is worth interrupting playback for. */
    internal fun worthSwapping(candidate: DesktopStreamFormat, playing: DesktopStreamFormat?): Boolean {
        if (candidate.isLossless) return true
        val gain = (candidate.kbps ?: return false) - (playing?.kbps ?: return false)
        return gain >= UPGRADE_MIN_GAIN_KBPS
    }

    /**
     * A second look, asked from scratch once the first one has settled for nothing better.
     *
     * The live race deliberately takes the first copy that beats YouTube, so a slower lossless
     * source can still be searching when a lossy one wins — and a source that answered HTTP 502
     * that minute may well answer properly now. Mirrors Android's `SourceResolver.upgradeFor`.
     */
    suspend fun upgradeFor(
        song: Song,
        playing: DesktopStream?,
        quality: String? = null,
    ): DesktopStream? {
        if (!upgradesWanted()) return null
        // This is an explicit second look. Empty catalogue answers and failed/expired stream URLs
        // from the first pass must not make the retry a cache hit.
        DesktopAddonSource.clearCompletedTrackCalls()
        val playingRank = configs().firstOrNull { it.id == playing?.sourceId }?.kind?.rank
            ?: DesktopSourceKind.YOUTUBE.rank
        val better = playbackAdapters(quality).filter {
            it.config.kind != DesktopSourceKind.YOUTUBE && it.config.kind.rank < playingRank
        }
        if (better.isEmpty()) return null
        DesktopTrackLog.log(
            "asking ${better.joinToString { it.descriptor.name }} again for a better copy of " +
                "'${song.title}'",
        )
        return withTimeoutOrNull(UPGRADE_TIMEOUT_MS) { firstSubstitute(better, song, quality, GRACE_MS) }
    }

    /**
     * The best copy [source] can actually serve for [song], or null when it has none.
     *
     * More than one row is opened, because a catalogue that holds a track can still fail on the
     * particular row matched first — and rows advertising the tier being asked for go first.
     */
    private suspend fun openBest(
        source: MusicProvider,
        song: Song,
        quality: String?,
    ): DesktopStream? {
        val matches = source.matches(song)
        if (matches.isEmpty()) {
            // A leg cancelled by a sibling winning the race has not missed anything.
            if (currentCoroutineContext().isActive) {
                val answered = !source.inTrouble
                if (answered) SourceHealthBook.matched(source.config.id, found = false)
                DesktopTrackLog.log("${source.descriptor.name} ${if (answered) "has no copy of" else "could not say whether it has"} '${song.title}'")
            }
            return null
        }
        SourceHealthBook.matched(source.config.id, found = true)
        val wantsLossless = ceiling(quality).wantsLossless
        var settleFor: DesktopStream? = null
        for (match in preferred(matches, song, wantsLossless, cdFirst(quality)).take(STREAM_ATTEMPTS)) {
            val stream = source.resolve(match, quality).getOrNull() ?: continue
            if (!playableHere(source, stream)) continue
            val served = stream.format
            if (!wantsLossless || served.isLossless || served.isDolbyAtmos) {
                DesktopTrackLog.log(
                    "${source.descriptor.name} matched '${match.title}' by '${match.artist}'" +
                        " → ${served.summary.ifBlank { "an unstated format" }}",
                )
                return stream
            }
            DesktopTrackLog.log(
                "${source.descriptor.name} offered ${served.summary.ifBlank { "an unstated format" }}" +
                    " for '${match.title}'; looking further",
            )
            // The floor is the best of what was refused, not the first of it.
            settleFor = betterOf(settleFor, stream, quality)
        }
        if (settleFor == null && currentCoroutineContext().isActive) {
            DesktopTrackLog.log("${source.descriptor.name} matched '${song.title}' but returned no stream")
        }
        return settleFor
    }

    /** The matching rows in the order they are worth opening. */
    internal fun preferred(matches: List<Song>, target: Song, wantsLossless: Boolean, cdFirst: Boolean = false): List<Song> {
        val sameLength = matches.filter { DesktopTrackMatcher.withinSeconds(it, target, SAME_RECORDING_SEC) }
        val eligible = sameLength.ifEmpty { matches }
        if (!wantsLossless) return eligible
        // Stable, so the confidence order the matcher produced survives inside each tier.
        return eligible.sortedByDescending { if (it.sourceQuality != DesktopModuleSource.LOSSLESS) 0 else if (cdFirst && it.sourceHiRes) 1 else 2 }
    }

    /** "Prefer Lossless" takes CD quality over Hi-Res, for its smaller size. */
    private fun cdFirst(quality: String?) = ceiling(quality) == DesktopAudioQuality.PREFER_LOSSLESS

    /**
     * Which of two renditions of the same recording is the better one; the one held when they are
     * equal, so copies are compared in the listener's order. A source caught passing off compressed
     * audio as lossless is not taken at its word again.
     */
    internal fun betterOf(current: DesktopStream?, candidate: DesktopStream, quality: String?): DesktopStream {
        val held = current ?: return candidate
        val a = candidate.format
        val b = held.format
        val lossless = FormatCheck.believed(candidate)
        if (lossless != FormatCheck.believed(held)) return if (lossless) candidate else held
        if (lossless) {
            // Not stated counts as CD quality, never as more.
            fun size(format: DesktopStreamFormat) = (format.bitDepth ?: 16) * 1_000_000L + (format.sampleRateHz ?: 44_100)
            fun hiRes(format: DesktopStreamFormat) = (format.bitDepth ?: 16) > 16 || (format.sampleRateHz ?: 44_100) > 48_000
            if (cdFirst(quality) && hiRes(a) != hiRes(b)) return if (hiRes(a)) held else candidate
            return if (size(a) > size(b)) candidate else held
        }
        if (a.isDolbyAtmos != b.isDolbyAtmos) return if (a.isDolbyAtmos) candidate else held
        return if ((a.kbps ?: 0) > (b.kbps ?: 0)) candidate else held
    }

    private fun playableHere(source: MusicProvider, stream: DesktopStream): Boolean {
        if (stream.isDolbyAtmos && !DesktopCodecs.supportsDolbyAtmos) {
            DesktopTrackLog.log(
                "${source.descriptor.name} offered a Dolby Atmos rendition, " +
                    "which this build has no E-AC-3 decoder for",
            )
            return false
        }
        if (stream.isDolbyAtmos && !DesktopAddonSettings.dolbyAtmosEnabled) {
            DesktopTrackLog.log(
                "${source.descriptor.name} offered a Dolby Atmos rendition, which is switched off",
            )
            return false
        }
        return true
    }

    /** Whether this row has a YouTube upload behind it to go back to. */
    fun hasYouTubeOriginal(song: Song): Boolean =
        DesktopAddonSource.parseTrack(song.videoId) == null &&
            DesktopModuleSource.parseTrack(song.videoId) == null &&
            !song.videoId.startsWith("jiosaavn:") &&
            song.videoId.isNotBlank()

    /** The configured source a stream came from, for a log line. */
    internal fun sourceNameFor(stream: DesktopStream): String =
        configs().firstOrNull { it.id == stream.sourceId }?.displayName ?: "a configured source"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** How long the live path waits on the sources before starting on whatever YouTube has. */
    private const val SUBSTITUTE_TIMEOUT_MS = 20_000L

    /**
     * The patient second look's budget. Longer than the race's, because nobody is waiting on the
     * first note by then and a cold addon routinely needs more than one call to settle.
     */
    private const val UPGRADE_TIMEOUT_MS = 90_000L

    /** How much longer the other sources get once a better copy has turned up and nobody is waiting. */
    private const val GRACE_MS = 2_000L

    /** How many matched rows are opened before a source is written off. */
    private const val STREAM_ATTEMPTS = 3

    /** The runtime agreement that says two rows are the same recording. */
    private const val SAME_RECORDING_SEC = 2

    /** The smallest bitrate gain worth a break in the audio for. */
    private const val UPGRADE_MIN_GAIN_KBPS = 96

    /** The ceiling a call is made under: an explicit override, else the stored rung. */
    internal fun ceiling(qualityOverride: String?): DesktopAudioQuality =
        qualityOverride?.let { override ->
            DesktopAudioQuality.entries.firstOrNull { it.name.equals(override, ignoreCase = true) }
        } ?: DesktopPersistence().audioQuality()

    private fun youtubeCeiling(qualityOverride: String?): Int = ceiling(qualityOverride).maxKbps
}
