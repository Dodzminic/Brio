package com.music.bitchord.desktop

import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.text.Normalizer
import java.time.Duration
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * A cover Discord can show for a song whose own art isn't on the web (a local file): Discord only
 * takes http links. Looked up by artist and title on Apple Music, then Deezer, and only taken when
 * the artist and title match, so a wrong album never goes up on someone's profile.
 */
internal object DesktopDiscordArtwork {
    private val http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build()
    private val json = Json { ignoreUnknownKeys = true }
    /** Misses are kept too (as ""), so a song with no match is asked about once per run. */
    private val found = ConcurrentHashMap<String, String>()

    /** [own] when it is already a web link, else a looked-up cover, else null (Discord's app icon). */
    suspend fun forSong(own: String?, title: String, artist: String, source: String): String? {
        if (own != null && own.startsWith("http")) return own
        if (source == "off" || title.isBlank()) return null
        val key = "$source|${fold(artist)}|${fold(title)}"
        found[key]?.let { return it.ifEmpty { null } }
        val hit = withContext(Dispatchers.IO) {
            val order = when (source) {
                "apple" -> listOf(::apple)
                "deezer" -> listOf(::deezer)
                else -> listOf(::apple, ::deezer)
            }
            order.firstNotNullOfOrNull { runCatching { it(title, artist) }.getOrNull() }
        }
        found[key] = hit.orEmpty()
        return hit
    }

    private fun apple(title: String, artist: String): String? {
        val body = get("https://itunes.apple.com/search?entity=song&limit=10&term=" + enc("$artist $title")) ?: return null
        val results = json.parseToJsonElement(body).let { (it as JsonObject)["results"] as? JsonArray } ?: return null
        return results.asSequence().mapNotNull { it as? JsonObject }
            .firstOrNull { matches(it.text("trackName"), it.text("artistName"), title, artist) }
            ?.text("artworkUrl100")?.takeIf(String::isNotBlank)
            ?.replace("100x100bb", "600x600bb")
    }

    private fun deezer(title: String, artist: String): String? {
        val body = get("https://api.deezer.com/search/track?limit=10&q=" + enc("$artist $title")) ?: return null
        val results = json.parseToJsonElement(body).let { (it as JsonObject)["data"] as? JsonArray } ?: return null
        return results.asSequence().mapNotNull { it as? JsonObject }
            .firstOrNull { matches(it.text("title"), (it["artist"] as? JsonObject)?.text("name"), title, artist) }
            ?.let { (it["album"] as? JsonObject)?.text("cover_xl") }
            ?.takeIf(String::isNotBlank)
    }

    private fun get(url: String): String? {
        val request = HttpRequest.newBuilder(URI(url)).timeout(Duration.ofSeconds(6))
            .header("User-Agent", "Brio").GET().build()
        val response = http.send(request, HttpResponse.BodyHandlers.ofString())
        return response.body().takeIf { response.statusCode() == 200 }
    }

    private fun JsonObject.text(name: String): String? = runCatching { this[name]?.jsonPrimitive?.content }.getOrNull()

    private fun enc(text: String) = URLEncoder.encode(text, Charsets.UTF_8)

    /** Same song when the titles agree up to "(feat. …)" / " - Remastered" tails and the artists overlap. */
    internal fun matches(foundTitle: String?, foundArtist: String?, title: String, artist: String): Boolean {
        val t1 = fold(core(foundTitle ?: return false))
        val t2 = fold(core(title))
        if (t1.isEmpty() || t2.isEmpty() || !(t1 == t2 || t1.startsWith(t2) || t2.startsWith(t1))) return false
        val a1 = fold(foundArtist ?: return false)
        val a2 = fold(artist)
        return a2.isEmpty() || a1.contains(a2) || a2.contains(a1)
    }

    private fun core(title: String) = title.substringBefore(" (").substringBefore(" [").substringBefore(" - ")

    private fun fold(text: String) = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "")
        .replace(Regex("[^\\p{L}\\p{N}]+"), "")
}
