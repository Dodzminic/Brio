package com.music.bitchord.data.sources

import com.music.bitchord.wallClock
import kotlin.concurrent.Volatile
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/** Google took the sign-in back, or the listener did on Google's own pages. */
class SignedOut : Exception("Google has ended this sign-in. Add the account again.")

private const val DAY = 86_400_000L
private const val MONTH = 30 * DAY

/** One YouTube profile. [refresh] is a secret and belongs in the device's keychain; the rest is what Google says of the profile. */
@Serializable
class YouTubeAccount(val id: String, val name: String, val handle: String, val picture: String?, val refresh: String, val checkedMs: Long) {
    /** Google allows no more than 30 days without asking again. */
    fun fresh(now: Long) = if (now - checkedMs in 0..MONTH) this else YouTubeAccount(id, "YouTube profile", "", null, refresh, checkedMs)
    fun due(now: Long) = now - checkedMs !in 0..DAY
    override fun toString() = "YouTubeAccount"
}

/**
 * Google's sign-in for apps on a phone, by its published rules (RFC 8252 with PKCE): the listener signs in on Google's own page, in
 * a browser that Brio cannot look into, and chooses the profile there. Brio is handed a token that may only read. [id] names the app
 * and is no secret; apps of this kind have none.
 */
class GoogleClient(val id: String, private val ask: suspend (Asked) -> Reply) {
    /** [form] makes it a POST; [token] goes into the header. Neither is ever shown or logged. */
    class Asked(val address: String, val token: String? = null, val form: String? = null)
    class Reply(val status: Int, val text: String)
    class Tokens(val access: String, val refresh: String?, val untilMs: Long)

    val valid get() = Regex("""\d+-[a-z0-9]+\.apps\.googleusercontent\.com""").matches(id)
    /** What the phone listens for on the way back. */
    val scheme = id.split('.').asReversed().joinToString(".")
    private val back = "$scheme:/signed-in"

    fun page(challenge: String, state: String) = "https://accounts.google.com/o/oauth2/v2/auth?" + form(
        "client_id" to id, "redirect_uri" to back, "response_type" to "code", "scope" to SCOPE, "code_challenge" to challenge, "code_challenge_method" to "S256", "state" to state, "prompt" to "select_account",
    )

    /** The one-time code Google led back with; null when the listener said no. Somebody else's answer is refused. */
    fun code(returned: String, state: String): String? {
        val said = returned.substringAfter('?', "").substringBefore('#').split('&').associate { it.substringBefore('=') to unescaped(it.substringAfter('=', "")) }
        if (!returned.startsWith("$back?") || said["state"] != state) throw ServerProblem("That answer did not belong to this sign-in. Try again.")
        if (said["error"] == "access_denied") return null
        return said["code"]?.ifBlank { null } ?: throw ServerProblem("Google did not finish the sign-in")
    }

    suspend fun tokens(code: String, verifier: String) = asked(form("client_id" to id, "code" to code, "code_verifier" to verifier, "grant_type" to "authorization_code", "redirect_uri" to back))
    suspend fun renewed(refresh: String) = asked(form("client_id" to id, "refresh_token" to refresh, "grant_type" to "refresh_token"))
    /** Google forgets that Brio may read. True when it did, or had already. */
    suspend fun revoke(token: String) = ask(Asked("https://oauth2.googleapis.com/revoke", form = form("token" to token))).status in listOf(200, 400)

    private suspend fun asked(form: String): Tokens {
        val reply = ask(Asked("https://oauth2.googleapis.com/token", form = form))
        val said = runCatching { json.parseToJsonElement(reply.text) as JsonObject }.getOrDefault(JsonObject(emptyMap()))
        if (said.text("error") == "invalid_grant") throw SignedOut()
        if (reply.status == 0) throw ServerProblem("Google did not answer")
        val access = said.text("access_token")
        if (reply.status !in 200..299 || access.isEmpty()) throw ServerProblem("Google did not accept the sign-in (HTTP ${reply.status})")
        if (said.text("scope").let { it.isNotEmpty() && SCOPE !in it.split(' ') }) throw ServerProblem("Brio needs the permission to view your YouTube account. Add it again and leave that box ticked.")
        return Tokens(access, said.text("refresh_token").ifEmpty { null }, wallClock() + ((said.text("expires_in").toLongOrNull() ?: 3_600) - 60) * 1_000)
    }

    internal suspend fun read(address: String, token: String) = ask(Asked(address, token))

    companion object {
        /** Look, never change. */
        const val SCOPE = "https://www.googleapis.com/auth/youtube.readonly"
        private fun form(vararg parts: Pair<String, String>) = parts.joinToString("&") { "${it.first}=${SubsonicServer.escaped(it.second)}" }
        private fun unescaped(text: String): String {
            val out = ArrayList<Byte>()
            var at = 0
            while (at < text.length) {
                val byte = if (text[at] == '%' && at + 2 < text.length) text.substring(at + 1, at + 3).toIntOrNull(16) else null
                if (byte != null) { out += byte.toByte(); at += 3 } else { text[at].toString().encodeToByteArray().forEach(out::add); at++ }
            }
            return out.toByteArray().decodeToString()
        }
    }
}

/** What YouTube's official Data API shows one profile. Nothing here is kept: it is asked again whenever it is looked at. */
class YouTubeData(private val client: GoogleClient, private val refresh: String, private var tokens: GoogleClient.Tokens? = null) {
    class Clip(val id: String, val title: String, val channel: String, val picture: String?)
    class List(val id: String, val title: String, val count: Int, val picture: String?)
    /** [next] asks for more; null at the end. */
    class Part<T>(val all: kotlin.collections.List<T>, val next: String?)

    private val one = Mutex()
    @Volatile private var over = false

    suspend fun profile(): YouTubeAccount {
        val mine = read("channels", "part" to "snippet", "mine" to "true").items().firstOrNull() ?: throw ServerProblem("This Google account has no YouTube profile yet. Make one on youtube.com, then add it here.")
        val about = mine.part("snippet")
        return YouTubeAccount(mine.text("id"), about.text("title"), about.text("customUrl"), about.picture(), refresh, wallClock())
    }

    suspend fun playlists(page: String? = null) = read("playlists", "part" to "snippet,contentDetails", "mine" to "true", "maxResults" to "50", "pageToken" to page).let { all ->
        Part(all.items().map { List(it.text("id"), it.part("snippet").text("title"), it.part("contentDetails").text("itemCount").toIntOrNull() ?: 0, it.part("snippet").picture()) }, all.next())
    }

    /** Videos that were deleted or made private stay in a playlist without their name; they are left out. */
    suspend fun playlist(id: String, page: String? = null) = read("playlistItems", "part" to "snippet", "playlistId" to id, "maxResults" to "50", "pageToken" to page).let { all ->
        Part(all.items().mapNotNull { item -> item.part("snippet").let { it.clip(it.part("resourceId").text("videoId"), "videoOwnerChannelTitle") } }.filter { it.channel.isNotEmpty() }, all.next())
    }

    suspend fun liked(page: String? = null) = videos("myRating" to "like", "pageToken" to page)
    /** The music that is watched most in a country now. */
    suspend fun popular(country: String, page: String? = null) = videos("chart" to "mostPopular", "videoCategoryId" to MUSIC, "regionCode" to country.ifBlank { "US" }, "pageToken" to page)
    /** Google gives an app only 100 searches a day for all its listeners together, so ask when the listener says so and not at every letter. */
    suspend fun search(text: String) = read("search", "part" to "snippet", "type" to "video", "videoCategoryId" to MUSIC, "videoEmbeddable" to "true", "maxResults" to "25", "q" to text).let { all ->
        Part(all.items().mapNotNull { it.part("snippet").clip(it.part("id").text("videoId"), "channelTitle") }, null)
    }

    private suspend fun videos(vararg which: Pair<String, String?>) = read("videos", "part" to "snippet", "maxResults" to "50", *which).let { all -> Part(all.items().mapNotNull { it.part("snippet").clip(it.text("id"), "channelTitle") }, all.next()) }

    private suspend fun token(again: Boolean): String = one.withLock {
        tokens?.takeIf { !again && wallClock() < it.untilMs }?.access ?: client.renewed(refresh).also { tokens = it }.access
    }

    private suspend fun read(what: String, vararg asked: Pair<String, String?>): JsonObject {
        if (over) throw SignedOut()
        val address = "https://www.googleapis.com/youtube/v3/$what?" + asked.filter { it.second != null }.joinToString("&") { "${it.first}=${SubsonicServer.escaped(it.second!!)}" }
        try {
            var reply = client.read(address, token(false))
            if (reply.status == 401) reply = client.read(address, token(true))
            if (reply.status == 401) throw SignedOut()
            val said = runCatching { json.parseToJsonElement(reply.text) as JsonObject }.getOrDefault(JsonObject(emptyMap()))
            if (reply.status in 200..299) return said
            val why = (said.part("error")["errors"] as? JsonArray)?.filterIsInstance<JsonObject>()?.firstOrNull()?.text("reason").orEmpty()
            throw ServerProblem(when {
                reply.status == 0 -> "YouTube did not answer"
                why in listOf("quotaExceeded", "dailyLimitExceeded", "rateLimitExceeded", "userRateLimitExceeded") || reply.status == 429 -> "Brio has used up what YouTube allows it for today. It works again after midnight in California."
                why == "insufficientPermissions" || why == "ACCESS_TOKEN_SCOPE_INSUFFICIENT" -> "Brio may not look at this account. Add it again and leave the box for YouTube ticked."
                why == "channelNotFound" || reply.status == 404 -> "YouTube does not have that any more"
                else -> "YouTube answered HTTP ${reply.status}"
            })
        } catch (e: SignedOut) { over = true; throw e }
    }

    private fun JsonObject.items() = (get("items") as? JsonArray).orEmpty().filterIsInstance<JsonObject>()
    private fun JsonObject.next() = text("nextPageToken").ifEmpty { null }
    private fun JsonObject.picture() = part("thumbnails").let { all -> listOf("medium", "high", "default").firstNotNullOfOrNull { all.part(it).text("url").ifEmpty { null } } }?.takeIf { it.startsWith("https://") }
    private fun JsonObject.clip(id: String, by: String) = if (Regex("[A-Za-z0-9_-]{11}").matches(id)) Clip(id, plain(text("title")), plain(text(by)), picture()) else null

    companion object {
        private const val MUSIC = "10"
        /** YouTube's search writes a few signs as web pages do. */
        internal fun plain(text: String) = text.replace("&quot;", "\"").replace("&#39;", "'").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")

        /**
         * YouTube's own player with [ids] one after another. YouTube allows its videos nowhere else: with their picture, their ads
         * and in sight, never as sound alone, saved or in the background.
         */
        fun player(ids: kotlin.collections.List<String>) = "https://www.youtube.com/embed/${ids.first()}?playsinline=1&autoplay=1&rel=0" + ids.drop(1).take(49).let { if (it.isEmpty()) "" else "&playlist=" + it.joinToString(",") }
    }
}

private val json = Json { ignoreUnknownKeys = true }
private fun JsonObject.text(name: String): String = runCatching { get(name)?.jsonPrimitive?.contentOrNull }.getOrNull().orEmpty()
private fun JsonObject.part(name: String): JsonObject = get(name) as? JsonObject ?: JsonObject(emptyMap())
