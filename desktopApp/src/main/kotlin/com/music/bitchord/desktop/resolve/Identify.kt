package com.music.bitchord.desktop.resolve

import com.music.bitchord.data.Http
import com.music.bitchord.data.model.Song
import com.music.bitchord.desktop.DesktopDataHome
import com.music.bitchord.desktop.DesktopStrings
import com.music.bitchord.desktop.DesktopTrackLog
import com.music.bitchord.desktop.DesktopTrackMatcher
import com.music.bitchord.desktop.metadata.Candidate
import com.music.bitchord.desktop.metadata.MusicCatalogue
import com.music.bitchord.desktop.metadata.RepairNetwork
import com.music.bitchord.desktop.metadata.TagField
import com.music.bitchord.desktop.metadata.albumKey
import java.io.IOException
import java.net.URLEncoder
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.Request

/** An album, single or other release a recording is on, as a catalogue lists it. */
@Serializable
internal data class Release(
    val id: String, val title: String, val date: String? = null, /** "Album", "Live", "Compilation"… */ val types: List<String> = emptyList(),
    val by: String? = null, val track: Int? = null, val tracks: Int? = null, val disc: Int? = null, val official: Boolean = true,
)

/** One recording a catalogue knows. Everything here is that catalogue's word, not something Brio measured. */
@Serializable
internal data class Listing(
    val id: String, val provider: String, val title: String, val artist: String, val seconds: Int? = null,
    /** What the catalogue adds to tell it from others of the same name: "live, 1995-07-01: London". */
    val note: String = "",
    val isrcs: List<String> = emptyList(), val video: Boolean = false, val releases: List<Release> = emptyList(),
    val cover: String? = null, val genre: String? = null,
) {
    /** The release to compare with: the one [album] names, or else the plainest and earliest. */
    fun release(album: String?): Release? {
        val key = album?.let(::albumKey)?.ifEmpty { null }
        return releases.filter { key != null && albumKey(it.title) == key }.minWithOrNull(PLAINEST) ?: releases.minWithOrNull(PLAINEST)
    }

    fun coverFor(release: Release?): String? = cover ?: release?.id?.takeIf { provider == MusicBrainz.NAME }?.let { "https://coverartarchive.org/release/$it/front-500" }

    /** What a file of this recording could be given; only what the catalogue states. */
    fun tags(album: String?): Map<TagField, String> = buildMap {
        put(TagField.TITLE, title)
        put(TagField.ARTIST, artist)
        release(album)?.let { on ->
            put(TagField.ALBUM, on.title)
            on.by?.let { put(TagField.ALBUM_ARTIST, it) }
            on.date?.let { put(TagField.DATE, it) }
            on.track?.let { put(TagField.TRACK, it.toString()) }
            on.tracks?.let { put(TagField.TRACK_TOTAL, it.toString()) }
            on.disc?.let { put(TagField.DISC, it.toString()) }
        }
        genre?.let { put(TagField.GENRE, it) }
        isrcs.singleOrNull()?.let { put(TagField.ISRC, it) }
    }

    companion object {
        private val PLAINEST = compareBy<Release>({ !it.official }, { it.types.size > 1 || it.types.any { type -> type !in setOf("Album", "Single", "EP") } }, { it.date ?: "9999" })
    }
}

// ── Versions ────────────────────────────────────────────────────────────────

internal enum class RecordingKind(val label: String) {
    LIVE("Live performance"), ACOUSTIC("Acoustic version"), INSTRUMENTAL("Instrumental"), REMIX("Remix"), RADIO_EDIT("Radio edit"), EXTENDED("Extended version"),
    REMASTER("Remaster"), ALTERNATE("Alternate recording"), STUDIO("Studio recording"), UNSTATED("Version not stated"),
}

/** What kind of version something is, and what says so. Without a word about it, nothing is assumed. */
internal class KindFound(val kind: RecordingKind, val because: String)

private val KINDS = listOf(
    RecordingKind.LIVE to Regex("""\b(live|unplugged|concert|in session|(bbc|radio|live|peel) sessions?)\b"""),
    RecordingKind.ACOUSTIC to Regex("""\bacoustic\b"""),
    RecordingKind.INSTRUMENTAL to Regex("""\b(instrumental|karaoke|backing track)\b"""),
    RecordingKind.RADIO_EDIT to Regex("""\b(radio (edit|mix|version)|single edit|edited version|short version)\b"""),
    RecordingKind.EXTENDED to Regex("""\b(extended|club mix|12[”"″]|12 ?-?inch|long version|full length)"""),
    RecordingKind.REMIX to Regex("""\b(re-?mix(ed)?|rmx|vip mix|rework|bootleg|mashup|dub mix)\b"""),
    RecordingKind.REMASTER to Regex("""\bre-?master(ed)?\b"""),
    RecordingKind.ALTERNATE to Regex("""\b(demo|alternat(e|ive)|outtake|take \d+|early version|re-?recorded|re-?recording|rehearsal|taylor's version|cover)\b"""),
    RecordingKind.STUDIO to Regex("""\b(studio (version|recording)|album version|original (version|mix|recording))\b"""),
)

/** The words around a title: what stands in brackets or after a dash. "Live and Let Die" is not a live song. */
private fun asides(title: String) = Regex("""[(\[]([^)\]]*)[)\]]?""").findAll(title).joinToString(" ") { it.groupValues[1] } + " " + title.split(Regex("""\s+[-–—]\s+""")).drop(1).joinToString(" ")

internal fun kindOf(title: String, note: String = "", album: String? = null, types: List<String> = emptyList(), provider: String = ""): KindFound {
    fun said(key: String, text: String) = DesktopStrings["rs_$key", text]
    fun of(text: String) = KINDS.firstOrNull { (_, words) -> words.containsMatchIn(text.lowercase()) }?.first
    of(asides(title))?.let { return KindFound(it, said("kind_title", "The title says so")) }
    of(note)?.let { return KindFound(it, said("kind_note", "%s notes: “%s”").format(provider, note)) }
    if ("Live" in types) return KindFound(RecordingKind.LIVE, said("kind_live", "%s lists its release as live").format(provider))
    if ("Remix" in types) return KindFound(RecordingKind.REMIX, said("kind_remix", "%s lists its release as a remix release").format(provider))
    if ("Demo" in types) return KindFound(RecordingKind.ALTERNATE, said("kind_demo", "%s lists its release as demos").format(provider))
    album?.let { of(asides(it)) }?.takeIf { it == RecordingKind.LIVE || it == RecordingKind.REMASTER || it == RecordingKind.ACOUSTIC || it == RecordingKind.INSTRUMENTAL }?.let { return KindFound(it, said("kind_album", "The album's name says so")) }
    if (types.size == 1 && types[0] in setOf("Album", "Single", "EP")) return KindFound(RecordingKind.STUDIO, said("kind_studio", "%s marks its release as neither live, a remix nor a demo").format(provider))
    return KindFound(RecordingKind.UNSTATED, said("kind_unstated", "Nothing says which version it is"))
}

// ── Weighing ────────────────────────────────────────────────────────────────

/** How sure a match is. Words only: there is no honest percentage to give. */
internal enum class Certainty(val label: String, val detail: String) {
    STRONG("Strong match", "Everything that can be compared agrees"),
    POSSIBLE("Possible match", "Close, but something differs or is not stated. Please check it"),
    AMBIGUOUS("Ambiguous match", "More than one recording fits equally well. Please choose"),
    NONE("No reliable match", "Nothing found is surely this recording"),
}

internal class Weighed(val listing: Listing, val release: Release?, val verdict: Verdict, val kind: KindFound, /** The same ISRC on both sides. */ val identified: Boolean)

internal class Judgement(val certainty: Certainty, val ranked: List<Weighed>) {
    /** The one to put forward; still only a proposal until it is confirmed. */
    val best get() = ranked.firstOrNull()?.takeIf { certainty != Certainty.NONE }
}

internal fun weigh(wanted: Recording, listing: Listing): Weighed {
    val on = listing.release(wanted.album)
    val kind = kindOf(listing.title, listing.note, on?.title, on?.types.orEmpty(), listing.provider)
    val mine = kindOf(wanted.title, album = wanted.album)
    // Its title alone may not name its version; what its catalogue notes is put beside it, where the matcher looks.
    val told = if (mine.kind == kind.kind) asides(wanted.title).trim().ifEmpty { null } else when (kind.kind) {
        RecordingKind.LIVE -> "live"; RecordingKind.ACOUSTIC -> "acoustic"; RecordingKind.INSTRUMENTAL -> "instrumental"; RecordingKind.REMIX -> "remix"
        RecordingKind.EXTENDED -> "extended"; RecordingKind.REMASTER -> "remaster"; else -> null
    }
    val quiet = kindOf(listing.title).kind == RecordingKind.UNSTATED
    val verdict = judge(wanted.copy(videoId = null, video = false), Song(
        "", if (told == null || !quiet) listing.title else "${listing.title} ($told)", listing.artist, null, durationText = listing.seconds?.let(::clock), albumName = on?.title, isVideo = listing.video,
    ))
    var fit = verdict.fit
    val agrees = verdict.agrees.toMutableList()
    val differs = verdict.differs.toMutableList()
    val identified = wanted.isrc != null && listing.isrcs.any { it.equals(wanted.isrc, true) }
    if (identified) {
        agrees.add(0, DesktopStrings["rs_isrc_same", "ISRC %s"].format(wanted.isrc))
        // The code is the recording's own, but a tag can carry a wrong one: the title or the length has to bear it out.
        val near = wanted.seconds != null && listing.seconds != null && kotlin.math.abs(wanted.seconds - listing.seconds) <= 2
        fit = if (near && !verdict.anotherSong) Fit.SAME else Fit.CHECK
    } else if (wanted.isrc != null && listing.isrcs.isNotEmpty()) {
        differs += DesktopStrings["rs_isrc_other", "Listed with another ISRC"]
        fit = maxOf(fit, Fit.CHECK)
    }
    val edits = setOf(RecordingKind.RADIO_EDIT, RecordingKind.EXTENDED, RecordingKind.ALTERNATE)
    if (!identified && fit == Fit.SAME && mine.kind != kind.kind && (mine.kind in edits || kind.kind in edits)) {
        fit = Fit.CHECK
        differs += DesktopStrings["rs_kind_${kind.kind.name.lowercase()}", kind.kind.label]
    }
    // Two live takes of one song can be as long as each other.
    if (!identified && fit == Fit.SAME && kind.kind == RecordingKind.LIVE && (wanted.album == null || on == null || albumKey(wanted.album) != albumKey(on.title))) {
        fit = Fit.CHECK
        differs += DesktopStrings["rs_other_take", "It could be another performance"]
    }
    return Weighed(listing, on, Verdict(fit, verdict.version, agrees, differs).also { it.anotherSong = verdict.anotherSong && !identified }, kind, identified)
}

/** Puts [listings] in order for [wanted], and says how sure the first of them is. */
internal fun classify(wanted: Recording, listings: List<Listing>): Judgement {
    val album = wanted.album?.let(::albumKey)?.ifEmpty { null }
    fun onAlbum(one: Weighed) = album != null && one.release != null && albumKey(one.release.title) == album
    val ranked = listings.distinctBy { it.provider to it.id }.map { weigh(wanted, it) }.filterNot { it.verdict.anotherSong }
        .sortedWith(compareBy<Weighed> { !it.identified }.thenBy { it.verdict.fit }.thenBy { !onAlbum(it) }.thenBy { it.verdict.differs.size }.thenBy { it.release?.date ?: "9999" })
    val same = ranked.filter { it.verdict.fit == Fit.SAME }
    val certainty = when {
        same.isEmpty() -> if (ranked.any { it.verdict.fit == Fit.CHECK }) Certainty.POSSIBLE else Certainty.NONE
        same.count { it.identified } == 1 -> Certainty.STRONG
        else -> {
            val left = same.filter { it.identified }.ifEmpty { same.filter(::onAlbum) }.ifEmpty { same }
            // Two catalogues naming one release are one answer. Two recordings in one catalogue are two.
            val one = left.groupBy { it.listing.provider }.values.all { it.size == 1 } && left.mapNotNull { it.release?.title?.let(::albumKey) }.distinct().size <= 1
            if (one) Certainty.STRONG else Certainty.AMBIGUOUS
        }
    }
    return Judgement(certainty, ranked)
}

// ── Asking ──────────────────────────────────────────────────────────────────

/** The catalogue asked Brio to wait; [seconds] when it said how long. */
internal class Busy(val seconds: Long?) : Exception()

internal class Answer(val status: Int, val body: String, val retryAfter: Long? = null)
internal fun interface Ask { /** Throws [IOException] when there is no connection. */ fun get(url: String): Answer }

/** MusicBrainz's open database: free, without an account, one question a second at most. */
internal class MusicBrainz(private val ask: Ask = Online, private val memory: Path? = usualMemory(), private val pause: Long = 1_100) {
    /** Recordings registered under [isrc]. */
    suspend fun byIsrc(isrc: String) = query("isrc:" + isrc.filter(Char::isLetterOrDigit))

    suspend fun find(title: String, artist: String, seconds: Int? = null): List<Listing> {
        val bare = title.replace(Regex("""[(\[][^)\]]*[)\]]?"""), " ").replace(Regex("""\s+(feat\.?|ft\.?|featuring)\s.*""", RegexOption.IGNORE_CASE), "").replace(Regex("""\s+[-–—]\s+.*"""), "").trim().ifEmpty { title.trim() }
        val by = DesktopTrackMatcher.primaryArtist(artist)
        val kind = kindOf(title).kind
        // Of a song with hundreds of takes only a few are sent, so a version that was named is asked for by name.
        val also = when (kind) { RecordingKind.UNSTATED, RecordingKind.STUDIO -> ""; RecordingKind.LIVE -> " AND (comment:live OR recording:live OR secondarytype:live)"; else -> kind.label.substringBefore(' ').lowercase().let { " AND (comment:$it OR recording:$it OR release:$it)" } }
        // A well-known song has hundreds of recordings, of which the first few need not hold the right one: its length narrows them down.
        val long = seconds?.let { " AND dur:[${(it - 4).coerceAtLeast(0) * 1000} TO ${(it + 4) * 1000}]" }.orEmpty()
        val first = query("recording:${quoted(bare)}" + (if (by.isEmpty()) "" else " AND artist:${quoted(by)}") + also + long)
        return if (first.isEmpty() && also + long != "") query("recording:${quoted(bare)}" + if (by.isEmpty()) "" else " AND artist:${quoted(by)}") else first
    }

    private fun quoted(text: String) = "\"" + text.replace("\\", " ").replace("\"", " ").trim() + "\""

    private suspend fun query(words: String): List<Listing> {
        val saved = memory?.resolve(MessageDigest.getInstance("SHA-1").digest(words.lowercase().toByteArray()).joinToString("") { "%02x".format(it) } + ".json")
        fun known() = saved?.let { file -> runCatching { if (System.currentTimeMillis() - Files.getLastModifiedTime(file).toMillis() < KEEP_MS) JSON.decodeFromString(FORM, Files.readString(file)) else null }.getOrNull() }
        known()?.let { return it }
        return turn.withLock {
            // Asked by someone else while this one waited.
            known()?.let { return@withLock it }
            delay(last + pause - System.currentTimeMillis())
            val answer = try { runInterruptible(Dispatchers.IO) { ask.get("https://musicbrainz.org/ws/2/recording?fmt=json&limit=$MOST&query=" + URLEncoder.encode(words, Charsets.UTF_8)) } } finally { last = System.currentTimeMillis() }
            if (answer.status == 503 || answer.status == 429 || answer.status == 403) { DesktopTrackLog.log("resolve: MusicBrainz answered ${answer.status}"); throw Busy(answer.retryAfter) }
            if (answer.status >= 500) throw IOException("status ${answer.status}")
            check(answer.status in 200..299) { "status ${answer.status}" }
            val found = parse(answer.body)
            if (saved != null) runCatching {
                Files.createDirectories(saved.parent)
                val part = saved.resolveSibling("${saved.fileName}.part")
                Files.writeString(part, JSON.encodeToString(FORM, found))
                Files.move(part, saved, StandardCopyOption.REPLACE_EXISTING)
            }
            found
        }
    }

    companion object {
        const val NAME = "MusicBrainz"
        private const val MOST = 10
        private const val KEEP_MS = 60L * 24 * 60 * 60 * 1000
        private val JSON = Json { ignoreUnknownKeys = true }
        private val FORM = ListSerializer(Listing.serializer())
        // One turn for the whole app: the limit is on this computer, not on whoever asks.
        private val turn = Mutex()
        @Volatile private var last = 0L

        private fun usualMemory(): Path? = runCatching {
            Path.of(System.getenv("XDG_CACHE_HOME")?.takeIf(String::isNotBlank) ?: "${System.getProperty("user.home")}/.cache", DesktopDataHome.FOLDER, "resolve-lookups")
        }.getOrNull()

        private operator fun JsonElement?.get(name: String): JsonElement? = (this as? JsonObject)?.get(name)
        private val JsonElement?.text: String? get() = (this as? JsonPrimitive)?.takeIf { it.isString || it.content != "null" }?.content?.trim()?.takeIf(String::isNotEmpty)
        private val JsonElement?.all: List<JsonElement> get() = (this as? JsonArray).orEmpty()
        private fun credit(of: JsonElement?) = of.all.joinToString("") { (it["name"].text ?: it["artist"]["name"].text).orEmpty() + ((it["joinphrase"] as? JsonPrimitive)?.content ?: "") }.trim().ifEmpty { null }

        fun parse(body: String): List<Listing> {
            val rows = checkNotNull(JSON.parseToJsonElement(body)["recordings"] as? JsonArray) { "no recordings in the answer" }
            return rows.mapNotNull { row ->
                Listing(
                    row["id"].text ?: return@mapNotNull null, NAME, row["title"].text ?: return@mapNotNull null, credit(row["artist-credit"]).orEmpty(),
                    row["length"].text?.toLongOrNull()?.takeIf { it > 0 }?.let { ((it + 500) / 1000).toInt() }, row["disambiguation"].text.orEmpty(),
                    row["isrcs"].all.mapNotNull { it.text ?: it["id"].text }, row["video"].text == "true",
                    row["releases"].all.mapNotNull { on ->
                        val medium = on["media"].all.firstOrNull()
                        val group = on["release-group"]
                        Release(
                            on["id"].text ?: return@mapNotNull null, on["title"].text ?: return@mapNotNull null, on["date"].text,
                            listOfNotNull(group["primary-type"].text) + group["secondary-types"].all.mapNotNull { it.text },
                            credit(on["artist-credit"]), medium["track"].all.firstOrNull()["number"].text?.toIntOrNull() ?: medium["track-offset"].text?.toIntOrNull()?.plus(1),
                            medium["track-count"].text?.toIntOrNull(), medium["position"].text?.toIntOrNull(), (on["status"].text ?: "Official") == "Official",
                        )
                    }.take(25),
                )
            }
        }
    }

    private object Online : Ask {
        /** It answers only programs that say which they are, by name and version. Nothing about the listener is in it. */
        private val NAMED = "Brio/" + (System.getProperty("jpackage.app-version") ?: "1.22")
        private val client by lazy { Http.client.newBuilder().connectTimeout(8, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS).callTimeout(25, TimeUnit.SECONDS).build() }
        override fun get(url: String): Answer = client.newCall(Request.Builder().url(url).header("User-Agent", NAMED).header("Accept", "application/json").build()).execute().use {
            Answer(it.code, it.peekBody(4L * 1024 * 1024).string(), it.header("Retry-After")?.toLongOrNull())
        }
    }
}

/**
 * Looks a recording up: by its ISRC, then by name in MusicBrainz, and in Apple's catalogue only when
 * that left it open. Throws [Busy] or [IOException] when it could not ask, which is not "no match".
 */
internal class Finder(private val brainz: MusicBrainz = MusicBrainz(), private val apple: suspend (String, String) -> List<Candidate>? = { title, artist -> MusicCatalogue(RepairNetwork.DATA_SAVER).find(title, artist) }) {
    suspend fun find(wanted: Recording): List<Listing> {
        val found = mutableListOf<Listing>()
        wanted.isrc?.let { found += brainz.byIsrc(it) }
        if (classify(wanted, found).certainty == Certainty.STRONG) return kept(wanted, found)
        if (wanted.title.isNotBlank()) {
            found += brainz.find(wanted.title, wanted.artist, wanted.seconds)
            // Nothing that long is it; perhaps the length is what differs.
            if (wanted.seconds != null && classify(wanted, found).certainty == Certainty.NONE) found += brainz.find(wanted.title, wanted.artist)
            if (classify(wanted, found).certainty != Certainty.STRONG && wanted.artist.isNotBlank()) found += (apple(wanted.title, wanted.artist) ?: if (found.isEmpty()) throw IOException("the second catalogue did not answer") else emptyList()).map(::of)
        }
        return kept(wanted, found)
    }

    /** What the listener typed or pasted, for putting a match right by hand. */
    suspend fun words(text: String, reader: LinkReader): List<Listing> = when (val link = MusicLink.of(text)) {
        null -> emptyList()
        is MusicLink.Words -> link.text.split(Regex("""\s+[-–—]\s+"""), 2).let { parts -> if (parts.size == 2) brainz.find(parts[1], parts[0]) + brainz.find(parts[0], parts[1]) else brainz.find(link.text, "") }.distinctBy { it.id }
        is MusicLink.Isrc -> brainz.byIsrc(link.code).ifEmpty { listOf(of(reader.read(link))) }
        is MusicLink.Refused -> throw LinkTrouble(link.why)
        else -> listOf(of(reader.read(link)))
    }

    private fun kept(wanted: Recording, found: List<Listing>) = classify(wanted, found).ranked.take(KEPT).map { it.listing }

    companion object {
        private const val KEPT = 12

        fun of(one: Candidate) = Listing(
            listOf(one.fields[TagField.TITLE], one.fields[TagField.ARTIST], one.album, one.fields[TagField.TRACK], one.seconds).joinToString("|"), "Apple Music",
            one.fields[TagField.TITLE].orEmpty(), one.fields[TagField.ARTIST].orEmpty(), one.seconds, cover = one.coverUrl?.let { MusicCatalogue.sized(it, 600) }, genre = one.fields[TagField.GENRE],
            releases = listOf(Release("", one.album, one.fields[TagField.DATE], if (one.compilation) listOf("Compilation") else emptyList(), one.fields[TagField.ALBUM_ARTIST], one.fields[TagField.TRACK]?.toIntOrNull(), one.fields[TagField.TRACK_TOTAL]?.toIntOrNull(), one.fields[TagField.DISC]?.toIntOrNull())).filter { it.title.isNotEmpty() },
        )

        fun of(one: Recording) = Listing(
            listOf(one.title, one.artist, one.album, one.seconds).joinToString("|"), one.from.ifEmpty { "Link" }, one.title, one.artist, one.seconds, isrcs = listOfNotNull(one.isrc), video = one.video, cover = one.cover,
            releases = listOfNotNull(one.album?.let { Release("", it, one.date) }),
        )
    }
}
