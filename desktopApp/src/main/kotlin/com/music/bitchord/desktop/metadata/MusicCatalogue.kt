package com.music.bitchord.desktop.metadata

import com.music.bitchord.data.Http
import com.music.bitchord.data.model.Song
import com.music.bitchord.desktop.DesktopArtworkCache
import com.music.bitchord.desktop.DesktopDataHome
import com.music.bitchord.desktop.DesktopTrackLog
import com.music.bitchord.desktop.DesktopTrackMatcher
import java.net.URLEncoder
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request

/** One release a catalogue says a song is on. */
internal class Candidate(val fields: TagFields, val coverUrl: String?, val seconds: Int?, /** On a collection by many artists. */ val compilation: Boolean) {
    val album: String get() = fields[TagField.ALBUM].orEmpty()

    fun song() = Song(
        "", fields[TagField.TITLE].orEmpty(), fields[TagField.ARTIST].orEmpty(), coverUrl,
        durationText = seconds?.let { "%d:%02d".format(Locale.ROOT, it / 60, it % 60) }, albumName = album,
    )
}

/** Asks over the network. A test puts its own in its place. */
internal fun interface Fetch {
    /** The answer's status and body; throws when there is no connection. */
    fun get(url: String): Pair<Int, ByteArray>
}

/**
 * Everything a repair fetches goes through here, so that "cache only" can be kept to in one place,
 * the same thing is asked for once, and what was used can be added up.
 */
internal class MusicCatalogue(
    private val mode: RepairNetwork,
    private val fetch: Fetch = Online,
    private val memory: Path? = usualMemory(),
    private val pause: Long = LOOKUP_PAUSE_MS,
) {
    val requests = AtomicInteger()
    val bytes = AtomicLong()

    /** Why lookups stopped for good in this run, in words. */
    @Volatile
    var trouble: String? = null
        private set

    private val pictures = java.util.concurrent.ConcurrentHashMap<String, CompletableDeferred<ByteArray?>>()
    private val turns = Semaphore(PICTURES_AT_ONCE)

    private suspend fun get(url: String): ByteArray? {
        check(mode != RepairNetwork.CACHE_ONLY) { "nothing may be fetched" }
        requests.incrementAndGet()
        val (status, body) = runInterruptible(Dispatchers.IO) { fetch.get(url) }
        bytes.addAndGet(body.size.toLong())
        if (status == 403 || status == 429) trouble = "The music catalogue asked Brio to slow down. Try the rest again in a few minutes"
        return body.takeIf { status in 200..299 }
    }

    /** Releases holding [title] by [artist]; empty when there are none, null when it could not be asked. */
    suspend fun find(title: String, artist: String): List<Candidate>? {
        val words = "$artist $title".trim()
        val country = Locale.getDefault().country.takeIf { it.length == 2 } ?: "US"
        val saved = memory?.resolve(MessageDigest.getInstance("SHA-1").digest("$country|${words.lowercase()}".toByteArray()).hex() + ".json")
        saved?.let { file -> runCatching { parse(Files.readString(file)) }.getOrNull()?.let { return it } }
        if (mode == RepairNetwork.CACHE_ONLY || trouble != null) return null
        return asking.withLock {
            if (trouble != null) return null
            // The service allows about twenty questions a minute, whoever in Brio is asking.
            delay(lastAsked + pause - System.currentTimeMillis())
            lastAsked = System.currentTimeMillis()
            val url = "https://itunes.apple.com/search?media=music&entity=song&limit=25&country=$country&term=" + URLEncoder.encode(words, Charsets.UTF_8)
            val body = try {
                get(url)
            } catch (stop: kotlinx.coroutines.CancellationException) {
                throw stop
            } catch (failure: Exception) {
                trouble = "The music catalogue could not be reached"
                DesktopTrackLog.log("metadata: catalogue: ${failure.javaClass.simpleName}")
                null
            }?.toString(Charsets.UTF_8)

            val found = body?.let { runCatching { parse(it) }.getOrNull() } ?: return@withLock null
            saved?.let { file -> runCatching { Files.createDirectories(file.parent); Files.writeString(file, body) } }
            found
        }
    }

    private fun parse(body: String): List<Candidate> {
        val rows = (JSON.parseToJsonElement(body) as JsonObject)["results"] as? JsonArray ?: return emptyList()
        return rows.mapNotNull { row ->
            fun text(name: String) = TagChange.clean(runCatching { (row as JsonObject)[name]?.jsonPrimitive?.content }.getOrNull())
            val by = text("collectionArtistName")
            Candidate(
                buildMap {
                    put(TagField.TITLE, text("trackName") ?: return@mapNotNull null)
                    put(TagField.ARTIST, text("artistName") ?: return@mapNotNull null)
                    text("collectionName")?.let { put(TagField.ALBUM, it.removeSuffix(" - Single").removeSuffix(" - EP")) }
                    put(TagField.ALBUM_ARTIST, by ?: getValue(TagField.ARTIST))
                    text("releaseDate")?.take(10)?.takeIf { Regex("""\d{4}-\d\d-\d\d""").matches(it) }?.let { put(TagField.DATE, it) }
                    text("primaryGenreName")?.takeIf { it != "Music" }?.let { put(TagField.GENRE, it) }
                    listOf("trackNumber" to TagField.TRACK, "trackCount" to TagField.TRACK_TOTAL, "discNumber" to TagField.DISC, "discCount" to TagField.DISC_TOTAL)
                        .forEach { (name, field) -> numbers(text(name)).first?.let { put(field, it) } }
                },
                text("artworkUrl100"),
                text("trackTimeMillis")?.toLongOrNull()?.let { ((it + 500) / 1000).toInt() },
                by.equals("Various Artists", true),
            )
        }
    }

    /** The picture at [url], from Brio's own cache when it is there. Each one is fetched once, however many ask. */
    suspend fun picture(url: String): ByteArray? {
        val mine = CompletableDeferred<ByteArray?>()
        pictures.putIfAbsent(url, mine)?.let { return it.await() }
        var found: ByteArray? = null
        try {
            found = DesktopArtworkCache.saved(url)
            if (found == null && mode != RepairNetwork.CACHE_ONLY) found = turns.withPermit {
                runCatching { get(url) }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.getOrNull()?.takeIf(::readable)
            }?.also { DesktopArtworkCache.save(url, it) }
            return found
        } finally {
            mine.complete(found)
            // Kept on disk from here on; holding every cover of a large library in memory would not do.
            if (found != null) pictures.remove(url, mine)
        }
    }

    companion object {
        private val JSON = Json { ignoreUnknownKeys = true }
        private const val PICTURES_AT_ONCE = 3
        private val asking = Mutex()

        @Volatile
        private var lastAsked = 0L
        private const val LOOKUP_PAUSE_MS = 3_100L

        private fun usualMemory(): Path? = runCatching {
            val cache = System.getenv("XDG_CACHE_HOME")?.takeIf(String::isNotBlank) ?: "${System.getProperty("user.home")}/.cache"
            Path.of(cache, DesktopDataHome.FOLDER, "metadata-lookups")
        }.getOrNull()

        /** The address of Apple's cover at [px]; other addresses are sized by the caller. */
        fun sized(url: String, px: Int) = url.replace("100x100bb", "${px}x${px}bb")
    }

    private object Online : Fetch {
        // No cookies are held by this client, so none are sent.
        private val client = Http.client.newBuilder().connectTimeout(8, TimeUnit.SECONDS).readTimeout(12, TimeUnit.SECONDS).callTimeout(25, TimeUnit.SECONDS).build()

        override fun get(url: String): Pair<Int, ByteArray> = client.newCall(Request.Builder().url(url).header("User-Agent", "Mozilla/5.0").build()).execute().use { answer ->
            if (answer.body.contentLength() > MOST) answer.code to ByteArray(0) else answer.code to answer.body.bytes()
        }
        private const val MOST = 16L * 1024 * 1024
    }
}

/** What a catalogue's answers amount to for one song. */
internal sealed interface Match {
    data object None : Match
    /** The same recording, on a release there is no doubt about. */
    class Sure(val candidate: Candidate) : Match
    /** The right song, but more than one release, or something Brio could not check: the listener decides. */
    class Ask(val candidates: List<Candidate>) : Match
}

/**
 * Picks among [answers] for [song]. Title, artist, version (live, acoustic, slowed, remix…) and
 * length must all agree; [checked] is false when the length of the file is not known.
 */
internal fun matchOf(answers: List<Candidate>, song: Song, checked: Boolean): Match {
    val by = answers.associateBy { it.song() }
    val same = DesktopTrackMatcher.ranked(by.keys.toList(), song).filter { DesktopTrackMatcher.withinSeconds(it, song, MATCH_SECONDS) }.map(by::getValue)
    val loose = if (same.isEmpty()) DesktopTrackMatcher.ranked(by.keys.toList(), song).map(by::getValue) else emptyList()
    if (same.isEmpty()) return if (loose.isEmpty()) Match.None else Match.Ask(oneEach(loose))
    val album = song.albumName?.let(::albumKey)?.takeIf(String::isNotEmpty)
    if (album != null) {
        same.firstOrNull { albumKey(it.album) == album }?.let { return if (checked) Match.Sure(it) else Match.Ask(oneEach(same)) }
        // It names an album no answer is on: whichever was picked, its number and date would be another's.
        return Match.None
    }
    val own = same.filterNot { it.compilation }.ifEmpty { return Match.Ask(oneEach(same)) }
    return if (checked && own.distinctBy { albumKey(it.album) }.size == 1) Match.Sure(own.first()) else Match.Ask(oneEach(own))
}

private fun oneEach(all: List<Candidate>) = all.distinctBy { albumKey(it.album) }.sortedBy { it.fields[TagField.DATE] ?: "9999" }.take(6)

/** An album's name without its packaging, so "Hybrid Theory (Bonus Edition)" is "Hybrid Theory". */
internal fun albumKey(name: String): String = java.text.Normalizer.normalize(name.lowercase(Locale.ROOT), java.text.Normalizer.Form.NFD)
    .replace(Regex("""\s*[(\[][^)\]]*(deluxe|edition|version|remaster|bonus|expanded|explicit)[^)\]]*[)\]]"""), "").removeSuffix(" - single").removeSuffix(" - ep")
    .filter { it.isLetterOrDigit() }

private const val MATCH_SECONDS = 3
