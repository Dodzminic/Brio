package com.music.bitchord.desktop.resolve

import com.music.bitchord.data.Http
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.durationMillis
import com.music.bitchord.desktop.DesktopSearchClient
import com.music.bitchord.desktop.DesktopStrings
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.Request

internal class LinkTrouble(message: String) : Exception(message)

/**
 * Finds out which recording a link is to, from what each service says of it in public: its page for
 * embedding or its open catalogue. No account is used, and no sound is asked for.
 */
internal class LinkReader(
    private val get: suspend (String) -> String = ::fetch,
    private val youTube: suspend (String) -> Result<Song> = DesktopSearchClient::trackLinks,
) {
    suspend fun read(link: MusicLink): Recording = when (link) {
        is MusicLink.YouTube -> youTube(link.id).getOrElse { throw LinkTrouble(DesktopStrings["rs_no_youtube", "YouTube Music has nothing to say about that link"]) }.let { of(it, "YouTube Music") }
        is MusicLink.Spotify -> spotify(get("https://open.spotify.com/embed/track/${link.id}"))
        is MusicLink.Apple -> apple(get("https://itunes.apple.com/lookup?id=${link.id}&entity=song&country=${link.country}"), link.id)
        is MusicLink.Deezer -> deezer(get("https://api.deezer.com/track/${link.id}"))
        is MusicLink.Isrc -> deezer(get("https://api.deezer.com/track/isrc:${link.code}"))
        is MusicLink.Refused -> throw LinkTrouble(link.why)
        is MusicLink.Words -> error("words are searched for, not read")
    }

    companion object {
        fun of(song: Song, from: String) = Recording(
            song.title, song.artist, song.albumName, (song.durationMillis() / 1000).toInt().takeIf { it > 0 },
            cover = song.thumbnailUrl, videoId = song.videoId.takeIf(DesktopSearchClient::isVideoId), video = song.isVideo, from = from,
        )

        private val json = Json { ignoreUnknownKeys = true }
        private operator fun JsonElement?.get(name: String): JsonElement? = (this as? JsonObject)?.get(name)
        private val JsonElement?.text: String? get() = (this as? JsonPrimitive)?.takeIf { it.isString || it.content != "null" }?.content?.trim()?.takeIf(String::isNotEmpty)
        private fun missing(): Nothing = throw LinkTrouble(DesktopStrings["rs_no_song", "No song was found at that link. It may have been taken down, or not be available in your country"])

        fun spotify(page: String): Recording {
            val data = Regex("""<script id="__NEXT_DATA__" type="application/json">(.*?)</script>""", RegexOption.DOT_MATCHES_ALL).find(page)?.groupValues?.get(1) ?: missing()
            val track = json.parseToJsonElement(data)["props"]["pageProps"]["state"]["data"]["entity"]
            val names = (track["artists"] as? JsonArray).orEmpty().mapNotNull { it["name"].text }
            val covers = (track["visualIdentity"]["image"] as? JsonArray).orEmpty()
            return Recording(
                track["name"].text ?: track["title"].text ?: missing(), names.joinToString(", "),
                seconds = track["duration"].text?.toLongOrNull()?.let { ((it + 500) / 1000).toInt() }?.takeIf { it > 0 },
                cover = covers.maxByOrNull { it["maxWidth"].text?.toIntOrNull() ?: 0 }["url"].text,
                date = track["releaseDate"]["isoString"].text?.take(10), video = track["isMusicVideo"].text == "true", from = "Spotify",
            )
        }

        fun apple(answer: String, id: String): Recording {
            val track = (json.parseToJsonElement(answer)["results"] as? JsonArray).orEmpty().firstOrNull { it["wrapperType"].text == "track" && it["trackId"].text == id } ?: missing()
            return Recording(
                track["trackName"].text ?: missing(), track["artistName"].text.orEmpty(), track["collectionName"].text?.removeSuffix(" - Single")?.removeSuffix(" - EP"),
                track["trackTimeMillis"].text?.toLongOrNull()?.let { ((it + 500) / 1000).toInt() }, cover = track["artworkUrl100"].text?.replace("100x100bb", "600x600bb"),
                date = track["releaseDate"].text?.take(10), video = track["kind"].text == "music-video", from = "Apple Music",
            )
        }

        fun deezer(answer: String): Recording {
            val track = json.parseToJsonElement(answer)
            val names = (track["contributors"] as? JsonArray).orEmpty().mapNotNull { it["name"].text }.distinct()
            return Recording(
                track["title"].text ?: missing(), names.ifEmpty { listOfNotNull(track["artist"]["name"].text) }.joinToString(", "), track["album"]["title"].text,
                track["duration"].text?.toIntOrNull()?.takeIf { it > 0 }, track["isrc"].text, track["album"]["cover_xl"].text ?: track["album"]["cover_big"].text,
                track["release_date"].text, from = "Deezer",
            )
        }

        private val client by lazy { Http.client.newBuilder().connectTimeout(8, TimeUnit.SECONDS).readTimeout(12, TimeUnit.SECONDS).callTimeout(20, TimeUnit.SECONDS).build() }

        private suspend fun fetch(url: String): String {
            val (code, body) = try {
                runInterruptible(Dispatchers.IO) {
                    client.newCall(Request.Builder().url(url).header("User-Agent", "Mozilla/5.0").build()).execute().use { it.code to it.peekBody(MOST).string() }
                }
            } catch (failure: java.io.IOException) {
                throw LinkTrouble(DesktopStrings["rs_offline", "The service could not be reached. Check your connection and try again"])
            }
            return when (code) {
                in 200..299 -> body
                429 -> throw LinkTrouble(DesktopStrings["rs_busy", "The service asked Brio to slow down. Try again in a minute"])
                else -> missing()
            }
        }

        private const val MOST = 2L * 1024 * 1024
    }
}
