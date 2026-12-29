package com.music.bitchord.data.sources

import com.music.bitchord.data.model.Song
import com.music.bitchord.wallClock
import kotlin.concurrent.Volatile
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/** Why a server gave nothing, in words that never repeat its address, because the address carries the sign-in. */
class ServerProblem(message: String) : Exception(message)

/** Where a listener's own server is and who asks. [secret] is "salt:token" with a [user], or an API key without one; never a password. */
class ServerSignIn(val address: String, val user: String, val secret: String)

/**
 * The listener's own Navidrome server, or another that speaks the OpenSubsonic API, for the iPhone and iPad. The rules are
 * those of Android's NavidromeSource, which stands on Android's own network code: nothing but https, no second try after a
 * refused sign-in (that locks accounts), a pause when the server asks for one, and the file as it is.
 */
class SubsonicServer(private val signIn: ServerSignIn, private val ask: suspend (address: String) -> Reply) {
    class Reply(val status: Int, val text: String, val retryAfterSeconds: Long? = null)
    class Record(val id: String, val title: String, val artist: String, val cover: String?)

    @Volatile private var refused: String? = null
    @Volatile private var restUntil = 0L

    /** Its name and version. */
    suspend fun hello(): String = call("ping").let { listOf(it.text("type").replaceFirstChar(Char::uppercase).ifBlank { "OpenSubsonic" }, it.text("serverVersion").substringBefore(' ')) }
        .filter(String::isNotBlank).joinToString(" ")

    /** Whether this account may keep songs. Not known counts as no. */
    suspend fun letsSave(): Boolean = runCatching { (call("getUser", "username" to signIn.user)["user"] as? JsonObject)?.text("downloadRole") == "true" }.getOrDefault(false)

    suspend fun search(text: String, most: Int = 50): List<Song> = if (text.isBlank()) emptyList() else
        call("search3", "query" to text, "songCount" to "$most", "artistCount" to "0", "albumCount" to "0").part("searchResult3").songs("song")

    /** [kind] is "newest", "alphabeticalByName", "frequent" or "recent". */
    suspend fun albums(kind: String, from: Int = 0, most: Int = 60): List<Record> =
        call("getAlbumList2", "type" to kind, "size" to "$most", "offset" to "$from").part("albumList2").list("album").mapNotNull { it.record("name", it.text("artist")) }
    suspend fun album(id: String): List<Song> = call("getAlbum", "id" to id).part("album").songs("song")
    suspend fun playlists(): List<Record> = call("getPlaylists").part("playlists").list("playlist").mapNotNull { it.record("name", "") }
    suspend fun playlist(id: String): List<Song> = call("getPlaylist", "id" to id).part("playlist").songs("entry")

    /**
     * Where the file itself is read; it carries the sign-in, so it is made for one request and never kept, shown or logged.
     * [converted] asks for an MP3 made from it, which is what a server gives that is allowed to convert.
     */
    fun fileAddress(id: String, converted: Boolean = false): String {
        mayAsk()
        return if (converted) address("stream", "id" to id, "format" to "mp3", "maxBitRate" to "320") else address("stream", "id" to id, "format" to "raw")
    }
    fun coverAddress(id: String, px: Int): String = address("getCoverArt", "id" to id, "size" to "$px")

    private fun JsonObject.record(name: String, detail: String): Record? {
        return Record(text("id").ifBlank { return null }, text(name).ifBlank { return null }, detail, text("coverArt").ifBlank { null }?.let { COVER + it })
    }

    private fun JsonObject.songs(name: String) = list(name).mapNotNull { track ->
        val id = track.text("id").ifBlank { return@mapNotNull null }
        val suffix = track.text("suffix").lowercase()
        val seconds = track.number("duration")
        val rate = track.number("samplingRate")
        val bits = track.number("bitDepth")
        // What the server has to convert is not heard as it lies there, so nothing is promised about it.
        val lossless = suffix in LOSSLESS && !converts(suffix)
        Song(
            videoId = SONG + id, title = track.text("title").ifBlank { return@mapNotNull null }, artist = track.text("artist"), albumName = track.text("album").ifBlank { null },
            thumbnailUrl = track.text("coverArt").ifBlank { null }?.let { COVER + it },
            durationText = seconds?.let { "${it / 60}:${(it % 60).toString().padStart(2, '0')}" }, trackNumber = track.number("track"), localDiscNumber = track.number("discNumber"),
            sourceQuality = if (lossless) "LOSSLESS" else null, sourceHiRes = lossless && ((bits ?: 0) > 16 || (rate ?: 0) > 48_000), localFormat = suffix.ifBlank { null },
        )
    }

    private fun address(what: String, vararg params: Pair<String, String>): String {
        val who = if (signIn.user.isBlank()) listOf("apiKey" to signIn.secret) else listOf("u" to signIn.user, "s" to signIn.secret.substringBefore(':'), "t" to signIn.secret.substringAfter(':'))
        return "${signIn.address}/rest/$what.view?" + (who + listOf("v" to "1.16.1", "c" to "Brio", "f" to "json") + params).joinToString("&") { "${it.first}=${escaped(it.second)}" }
    }

    private fun mayAsk() {
        refused?.let { throw ServerProblem(it) }
        if (wallClock() < restUntil) throw ServerProblem("The server asked for a pause")
        if (!signIn.address.startsWith("https://", ignoreCase = true)) throw ServerProblem("Brio only opens https addresses")
    }

    private suspend fun call(what: String, vararg params: Pair<String, String>): JsonObject {
        mayAsk()
        return checked(ask(address(what, *params)))
    }

    /** What a reply holds; throws with the reason when that is an error. Also for what came in place of a song. */
    fun checked(reply: Reply): JsonObject {
        when (reply.status) {
            in 200..299 -> Unit
            in 300..399 -> throw ServerProblem("That address leads to another one. Enter that one instead")
            401 -> refuse("The server did not accept the sign-in")
            403 -> refuse("The server refused Brio (HTTP 403)")
            429 -> { restUntil = wallClock() + (reply.retryAfterSeconds ?: 60L) * 1_000L; throw ServerProblem("The server asked for a pause") }
            0 -> throw ServerProblem("The server did not answer")
            else -> throw ServerProblem("The server answered HTTP ${reply.status}")
        }
        val inner = runCatching { (json.parseToJsonElement(reply.text) as JsonObject)["subsonic-response"] as JsonObject }.getOrElse { throw ServerProblem("That address answered, but not as a music server") }
        if (inner.text("status") == "ok") return inner
        // The API reports its errors inside an ordinary "200 OK".
        when (val code = inner.part("error").text("code").toIntOrNull()) {
            in 40..44 -> refuse("The server did not accept the sign-in")
            50 -> throw ServerProblem("This account is not allowed to do that")
            70 -> throw ServerProblem("The server does not have that any more")
            else -> throw ServerProblem("The server reported an error (${code ?: "no code"})")
        }
    }

    private fun refuse(reason: String): Nothing { refused = reason; throw ServerProblem(reason) }

    companion object {
        /** What a song and a cover of the server are called inside Brio: no address and no sign-in. */
        const val SONG = "navidrome:"
        const val COVER = "navidrome-cover:"
        private val LOSSLESS = setOf("flac", "alac", "wav", "aif", "aiff", "ape", "wv", "dsf", "dff")
        /** What an iPhone cannot open. */
        private val FOREIGN = setOf("opus", "ogg", "oga", "ape", "wv", "dsf", "dff", "wma", "mka", "webm", "tta", "tak", "mpc", "shn")
        private val json = Json { ignoreUnknownKeys = true }

        /** Whether a file of this kind is only heard after the server has converted it, and so never as it is. */
        fun converts(suffix: String?) = suffix?.lowercase() in FOREIGN

        /** The server's own address, whichever of its pages was pasted. */
        fun address(typed: String): String {
            val plain = typed.trim().substringBefore('?').substringBefore('#').trimEnd('/').removeSuffix("/rest").removeSuffix("/app").trimEnd('/')
            return if (plain.isEmpty() || "://" in plain) plain else "https://$plain"
        }

        internal fun escaped(text: String): String = buildString {
            for (byte in text.encodeToByteArray()) {
                val c = (byte.toInt() and 0xFF).toChar()
                if (c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c in "-._~") append(c) else append('%').append((byte.toInt() and 0xFF).toString(16).uppercase().padStart(2, '0'))
            }
        }

        private fun JsonObject.text(name: String): String = runCatching { get(name)?.jsonPrimitive?.contentOrNull }.getOrNull().orEmpty()
        private fun JsonObject.number(name: String): Int? = text(name).toDoubleOrNull()?.toInt()?.takeIf { it > 0 }
        private fun JsonObject.part(name: String): JsonObject = get(name) as? JsonObject ?: JsonObject(emptyMap())
        private fun JsonObject.list(name: String): List<JsonObject> = (get(name) as? JsonArray).orEmpty().filterIsInstance<JsonObject>()
    }
}
