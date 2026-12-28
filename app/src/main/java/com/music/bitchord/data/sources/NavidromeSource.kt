package com.music.bitchord.data.sources

import com.music.bitchord.data.Http
import com.music.bitchord.data.TrackLog
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.sources.addon.AddonException
import com.music.bitchord.data.sources.addon.AddonNotFound
import com.music.bitchord.data.sources.addon.AddonUnavailable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import java.util.concurrent.TimeUnit

/** The listener's own Navidrome server, or another that speaks the OpenSubsonic API; the PC's NavidromeProvider on the phone. */
class NavidromeSource(override val config: SourceConfig) : MusicSource, SourceRegistry.ConfigBacked {

    override val configId: String get() = config.id
    override val kind: SourceKind get() = config.kind
    override val displayName: String get() = config.displayName

    /**
     * Why the server turned this sign-in down. It is not asked again after that: repeating a wrong
     * password locks accounts. Editing the source, or switching it off and on, builds a new one.
     */
    @Volatile
    private var refused: String? = null

    /** Until when the server asked to be left alone. */
    @Volatile
    private var restUntil = 0L

    override suspend fun health(): SourceHealth = try {
        val hello = call("ping")
        SourceRegistry.updatePolicy(configId, letsSave(), checkValidLossless = false, qualityOptions = emptyList())
        SourceHealth.Ok(
            listOf(hello.text("type").replaceFirstChar(Char::uppercase).ifBlank { "OpenSubsonic" }, hello.text("serverVersion").substringBefore(' '))
                .filter(String::isNotBlank).joinToString(" "),
        )
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (failure: Exception) {
        val reason = failure.message.orEmpty()
        if (failure is AddonException) SourceHealth.Rejected(reason) else SourceHealth.Unreachable(reason)
    }

    /** Whether the server lets this person save songs. Not known counts as no. */
    private suspend fun letsSave(): Boolean = try {
        (call("getUser", "username" to config.user)["user"] as? JsonObject)?.text("downloadRole") == "true"
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        false
    }

    override suspend fun search(query: String, limit: Int, waitForAll: Boolean, request: StreamRequest?): List<Song> {
        if (query.isBlank()) return emptyList()
        val found = call("search3", "query" to query, "songCount" to "$limit", "artistCount" to "0", "albumCount" to "0")
        return ((found["searchResult3"] as? JsonObject)?.get("song") as? JsonArray).orEmpty()
            .mapNotNull { (it as? JsonObject)?.let(::row) }
    }

    private fun row(track: JsonObject): Song? {
        val id = track.text("id").ifBlank { return null }
        val format = format(track)
        val lossless = format.isLossless == true
        return Song(
            videoId = SourceRegistry.trackKey(configId, id),
            title = track.text("title").ifBlank { return null },
            artist = track.text("artist"),
            albumName = track.text("album").ifBlank { null },
            // shortcut: no cover, because its address carries the sign-in and would be saved with the song; fetch it to a file if covers are wanted.
            thumbnailUrl = null,
            durationText = track.number("duration")?.let { "${it / 60}:${"%02d".format(Locale.ROOT, it % 60)}" },
            sourceQuality = if (lossless) ModuleSource.LOSSLESS else null,
            sourceHiRes = lossless && ((format.bitDepth ?: 0) > 16 || (format.sampleRateHz ?: 0) > 48_000),
        )
    }

    private fun format(track: JsonObject) = StreamFormat(
        codec = track.text("suffix").lowercase(Locale.ROOT).ifBlank { null },
        kbps = track.number("bitRate"),
        sampleRateHz = track.number("samplingRate"),
        bitDepth = track.number("bitDepth"),
    )

    /** The file as it is, whatever [request] says: a server asked for anything else converts it. */
    override suspend fun stream(trackId: String, request: StreamRequest): SourceStream? {
        val track = try {
            call("getSong", "id" to trackId)["song"] as? JsonObject
        } catch (_: AddonNotFound) {
            null
        } ?: return null
        return SourceStream(
            url = address("stream", "id" to trackId, "format" to "raw").toString(),
            format = format(track),
            durationSec = track.number("duration"),
        )
    }

    private fun address(what: String, vararg params: Pair<String, String>): HttpUrl {
        val base = config.baseUrl.toHttpUrlOrNull() ?: throw AddonException("That is not a server address")
        return base.newBuilder().addPathSegments("rest/$what.view").apply {
            if (config.user.isBlank()) {
                addQueryParameter("apiKey", config.secret)
            } else {
                addQueryParameter("u", config.user)
                addQueryParameter("s", config.secret.substringBefore(':'))
                addQueryParameter("t", config.secret.substringAfter(':'))
            }
            addQueryParameter("v", "1.16.1")
            addQueryParameter("c", "Brio")
            addQueryParameter("f", "json")
            params.forEach { (name, value) -> addQueryParameter(name, value) }
        }.build()
    }

    private suspend fun call(what: String, vararg params: Pair<String, String>): JsonObject = withContext(Dispatchers.IO) {
        refused?.let { throw AddonException(it) }
        if (System.currentTimeMillis() < restUntil) throw AddonUnavailable("The server asked for a pause")
        if (config.baseUrl.startsWith("http://", ignoreCase = true) && !cleartextPermitted(config.baseUrl)) throw AddonException("This Brio only opens https addresses")
        val request = Request.Builder().url(address(what, *params)).header("Accept", "application/json").header("User-Agent", "Brio").build()
        val body = try {
            http.newCall(request).execute().use { answer ->
                when (val code = answer.code) {
                    in 200..299 -> answer.body?.byteStream()?.use { readBounded(it, MAX_ANSWER_BYTES) }?.decodeToString().orEmpty()
                    in 300..399 -> throw AddonException("That address leads to another one. Enter that one instead")
                    401 -> refuse("The server did not accept the sign-in")
                    403 -> refuse("The server refused Brio (HTTP 403)")
                    429 -> {
                        restUntil = System.currentTimeMillis() + (answer.header("Retry-After")?.toLongOrNull() ?: 60L) * 1_000L
                        throw AddonUnavailable("The server asked for a pause")
                    }
                    else -> throw AddonUnavailable("The server answered HTTP $code")
                }
            }
        } catch (_: IOException) {
            // The library's own message can repeat the address, and the address carries the sign-in.
            throw AddonUnavailable("The server did not answer")
        }
        val inner = runCatching { (json.parseToJsonElement(body) as JsonObject)["subsonic-response"] as JsonObject }
            .getOrElse { throw AddonException("That address answered, but not as a music server") }
        if (inner.text("status") == "ok") return@withContext inner
        // The API reports its errors inside an ordinary "200 OK".
        when (val code = (inner["error"] as? JsonObject)?.text("code")?.toIntOrNull()) {
            in 40..44 -> refuse("The server did not accept the sign-in")
            50 -> throw AddonException("This account is not allowed to do that")
            70 -> throw AddonNotFound()
            else -> throw AddonUnavailable("The server reported an error (${code ?: "no code"})")
        }
    }

    private fun refuse(reason: String): Nothing {
        refused = reason
        TrackLog.w(TAG, "$displayName: $reason")
        throw AddonException(reason)
    }

    companion object {
        private const val TAG = "Brio"
        private const val MAX_ANSWER_BYTES = 4L * 1024 * 1024
        private val json = Json { ignoreUnknownKeys = true }
        private val http: OkHttpClient by lazy {
            Http.transportClient.newBuilder().followRedirects(false).followSslRedirects(false).callTimeout(15, TimeUnit.SECONDS).build()
        }

        /** The server's own address, whichever of its pages was pasted. */
        fun address(raw: String): String {
            val typed = raw.trim().substringBefore('?').substringBefore('#').trimEnd('/').removeSuffix("/rest").removeSuffix("/app").trimEnd('/')
            return if (typed.isEmpty() || "://" in typed) typed else "https://$typed"
        }

        /** What is kept in place of a password: the salted form the API accepts, from which the password cannot be read back. */
        fun seal(password: String): String {
            val salt = ByteArray(12).also(SecureRandom()::nextBytes).hex()
            return "$salt:" + MessageDigest.getInstance("MD5").digest((password + salt).toByteArray()).hex()
        }

        /**
         * [old] as the editor's fields change it, or null while they are not enough. An empty [password]
         * keeps the stored sign-in, but only for the same server and account: it is never sent elsewhere.
         */
        fun edited(old: SourceConfig, url: String, user: String, password: String): SourceConfig? {
            val base = address(url)
            val name = user.trim()
            val secret = when {
                password.isNotBlank() -> if (name.isEmpty()) password.trim() else seal(password)
                base == old.baseUrl && name == old.user -> old.secret
                else -> ""
            }
            if (base.isEmpty() || secret.isEmpty()) return null
            return old.copy(baseUrl = base, user = name, secret = secret)
        }

        private fun ByteArray.hex() = joinToString("") { "%02x".format(it) }
        private fun JsonObject.text(name: String): String = runCatching { get(name)?.jsonPrimitive?.contentOrNull }.getOrNull().orEmpty()
        private fun JsonObject.number(name: String): Int? = text(name).toDoubleOrNull()?.toInt()?.takeIf { it > 0 }
    }
}
