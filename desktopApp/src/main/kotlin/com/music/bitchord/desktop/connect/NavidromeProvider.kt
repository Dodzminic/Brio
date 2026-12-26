package com.music.bitchord.desktop.connect

import com.music.bitchord.data.model.Song
import com.music.bitchord.desktop.DesktopAddonException
import com.music.bitchord.desktop.DesktopAddonNotFound
import com.music.bitchord.desktop.DesktopModuleSource
import com.music.bitchord.desktop.DesktopSourceConfig
import com.music.bitchord.desktop.DesktopStream
import com.music.bitchord.desktop.DesktopStreamFormat
import com.music.bitchord.desktop.DesktopTrackMatcher
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale

/** The listener's own Navidrome server, or another that speaks the OpenSubsonic API. Nobody needs one to use Brio. */
internal class NavidromeProvider(override val config: DesktopSourceConfig) : ServerProvider() {
    override val saysDownloads get() = config.allowDownloads

    override fun sure(fits: List<Song>, song: Song) = DesktopTrackMatcher.settled(fits, song)

    override suspend fun songs(query: String, limit: Int): List<Song> {
        val found = call("search3", mapOf("query" to query, "songCount" to "$limit", "artistCount" to "0", "albumCount" to "0"))
        return ((found["searchResult3"] as? JsonObject)?.get("song") as? JsonArray).orEmpty()
            .mapNotNull { (it as? JsonObject)?.let(::row) }
    }

    private fun row(track: JsonObject): Song? {
        val id = track.text("id").ifBlank { return null }
        val format = format(track)
        return Song(
            videoId = key(id),
            title = track.text("title").ifBlank { return null },
            artist = track.text("artist"),
            albumName = track.text("album").ifBlank { null },
            // shortcut: no cover, because its address carries the sign-in and would be saved with the song; fetch it to a file if covers are wanted.
            thumbnailUrl = null,
            durationText = track.number("duration")?.let(::clock),
            sourceQuality = if (format.isLossless) DesktopModuleSource.LOSSLESS else null,
            sourceHiRes = format.isLossless && ((format.bitDepth ?: 0) > 16 || (format.sampleRateHz ?: 0) > 48_000),
        )
    }

    private fun format(track: JsonObject) = DesktopStreamFormat(
        codec = track.text("suffix").lowercase(Locale.ROOT).ifBlank { null },
        kbps = track.number("bitRate"),
        sampleRateHz = track.number("samplingRate"),
        bitDepth = track.number("bitDepth"),
    )

    override suspend fun resolve(song: Song, quality: String?): Result<DesktopStream?> = attempt {
        val id = trackOf(song) ?: return@attempt null
        val track = call("getSong", mapOf("id" to id))["song"] as? JsonObject ?: return@attempt null
        DesktopStream(
            // The file as it is: a server asked for anything else converts it.
            url = endpoint("stream") + "?" + (signIn() + mapOf("id" to id, "format" to "raw")).entries.joinToString("&") { "${it.key}=${URLEncoder.encode(it.value, Charsets.UTF_8)}" },
            format = format(track),
            sourceId = config.id,
            durationSec = track.number("duration"),
        )
    }

    override suspend fun test(): Result<String> = attempt {
        val hello = call("ping", emptyMap(), byHand = true)
        listOf(hello.text("type").replaceFirstChar(Char::uppercase).ifBlank { "OpenSubsonic" }, hello.text("serverVersion").substringBefore(' '))
            .filter(String::isNotBlank).joinToString(" ")
    }

    /** Whether the server lets this person save songs. Not known counts as no. */
    suspend fun letsSave(): Boolean = attempt {
        (call("getUser", mapOf("username" to config.user))["user"] as? JsonObject)?.text("downloadRole") == "true"
    }.getOrDefault(false)

    private fun endpoint(what: String): String = "${address(config.baseUrl)}/rest/$what.view"

    private fun signIn(): Map<String, String> = buildMap {
        if (config.user.isBlank()) put("apiKey", config.secret)
        else {
            put("u", config.user)
            put("s", config.secret.substringBefore(':'))
            put("t", config.secret.substringAfter(':'))
        }
        put("v", "1.16.1"); put("c", "Brio"); put("f", "json")
    }

    private suspend fun call(what: String, params: Map<String, String>, byHand: Boolean = false): JsonObject =
        ask(endpoint(what), signIn() + params, byHand) { inside(it) }.let(::inside)

    /** The answer itself. The API reports its errors inside an ordinary "200 OK". */
    private fun inside(answer: JsonObject): JsonObject {
        val inner = answer["subsonic-response"] as? JsonObject ?: throw DesktopAddonException("That address answered, but not as a music server")
        if (inner.text("status") == "ok") return inner
        when (val code = (inner["error"] as? JsonObject)?.text("code")?.toIntOrNull()) {
            40, 41, 42, 43, 44 -> throw SourceSignIn("The server did not accept the sign-in")
            50 -> throw SourceRefused("This account is not allowed to do that")
            70 -> throw DesktopAddonNotFound()
            else -> throw DesktopAddonException("The server reported an error (${code ?: "no code"})")
        }
    }

    companion object {
        /** The server's own address, whichever of its pages was pasted. */
        fun address(raw: String): String = raw.trim().substringBefore('?').substringBefore('#').trimEnd('/').removeSuffix("/rest").removeSuffix("/app").trimEnd('/')

        /** What is kept in place of a password: the salted form the API accepts, from which the password cannot be read back. */
        fun seal(password: String): String {
            val salt = ByteArray(12).also(SecureRandom()::nextBytes).hex()
            return "$salt:" + MessageDigest.getInstance("MD5").digest((password + salt).toByteArray()).hex()
        }

        private fun ByteArray.hex() = joinToString("") { "%02x".format(it) }
    }
}
