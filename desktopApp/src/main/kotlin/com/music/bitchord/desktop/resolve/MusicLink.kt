package com.music.bitchord.desktop.resolve

import com.music.bitchord.desktop.DesktopStrings
import java.net.URI
import java.net.URLDecoder

/** What was pasted: a link to one song, a recording's own code, or words to look for. */
internal sealed interface MusicLink {
    data class YouTube(val id: String) : MusicLink
    data class Spotify(val id: String) : MusicLink
    data class Apple(val id: String, val country: String) : MusicLink
    data class Deezer(val id: String) : MusicLink
    /** An ISRC: the code a recording is registered under, the same in every catalogue. */
    data class Isrc(val code: String) : MusicLink
    data class Words(val text: String) : MusicLink
    /** A link Brio understands well enough to say why it cannot use it. */
    data class Refused(val why: String) : MusicLink

    companion object {
        private val VIDEO = Regex("""[A-Za-z0-9_-]{11}""")
        private val SPOTIFY = Regex("""[A-Za-z0-9]{22}""")
        private val NUMBER = Regex("""\d{1,18}""")
        private val CODE = Regex("""[A-Z]{2}[A-Z0-9]{3}\d{7}""")

        fun of(input: String): MusicLink? {
            val text = input.trim()
            if (text.isEmpty()) return null
            if (text.startsWith("spotify:track:")) return text.removePrefix("spotify:track:").substringBefore('?').takeIf(SPOTIFY::matches)?.let(::Spotify) ?: broken()
            val code = text.removePrefix("ISRC").trimStart(':', ' ').replace("-", "").uppercase()
            if (CODE.matches(code)) return Isrc(code)
            val spaced = text.any(Char::isWhitespace)
            val address = when {
                spaced -> null
                text.startsWith("http://", true) || text.startsWith("https://", true) -> text
                KNOWN.any { text.startsWith(it, true) } -> "https://$text"
                else -> null
            } ?: return if (text.contains("://")) broken() else Words(text.take(200))
            val uri = runCatching { URI(address) }.getOrNull() ?: return broken()
            val host = uri.host?.lowercase()?.removePrefix("www.") ?: return broken()
            val path = uri.path.orEmpty().split('/').filter(String::isNotEmpty)
            fun query(name: String) = uri.rawQuery?.split('&')?.firstOrNull { it.startsWith("$name=") }?.substringAfter('=')?.let { runCatching { URLDecoder.decode(it, Charsets.UTF_8) }.getOrNull() }
            return when {
                host == "youtu.be" -> path.firstOrNull()?.takeIf(VIDEO::matches)?.let(::YouTube) ?: broken()
                host == "youtube.com" || host == "music.youtube.com" || host == "m.youtube.com" -> when {
                    query("v") != null -> query("v")?.takeIf(VIDEO::matches)?.let(::YouTube) ?: broken()
                    path.firstOrNull() in setOf("shorts", "live", "embed") -> path.getOrNull(1)?.takeIf(VIDEO::matches)?.let(::YouTube) ?: broken()
                    else -> oneSong()
                }
                host == "open.spotify.com" || host == "play.spotify.com" -> {
                    // A shared link may carry a language first: /intl-de/track/…
                    val at = path.indexOf("track")
                    if (at < 0) oneSong() else path.getOrNull(at + 1)?.takeIf(SPOTIFY::matches)?.let(::Spotify) ?: broken()
                }
                host == "music.apple.com" || host == "itunes.apple.com" -> {
                    val country = path.firstOrNull()?.takeIf { it.length == 2 && it.all { letter -> letter in 'a'..'z' } } ?: "us"
                    val song = query("i") ?: path.last().takeIf { "song" in path }
                    if (song == null) oneSong() else song.takeIf(NUMBER::matches)?.let { Apple(it, country) } ?: broken()
                }
                host == "deezer.com" -> {
                    val at = path.indexOf("track")
                    if (at < 0) oneSong() else path.getOrNull(at + 1)?.takeIf(NUMBER::matches)?.let(::Deezer) ?: broken()
                }
                host in SHORT -> Refused(DesktopStrings["rs_short_link", "That is a shortened link. Open it in your browser and paste the full address it leads to"])
                else -> Refused(DesktopStrings["rs_unknown_site", "Brio can read song links from YouTube, YouTube Music, Spotify, Apple Music and Deezer. For anything else, type the song and artist"])
            }
        }

        private val KNOWN = listOf("youtu.be/", "youtube.com/", "www.youtube.com/", "music.youtube.com/", "open.spotify.com/", "music.apple.com/", "deezer.com/", "www.deezer.com/")
        private val SHORT = setOf("spotify.link", "link.deezer.com", "deezer.page.link", "apple.co")
        private fun broken() = Refused(DesktopStrings["rs_broken_link", "That link is not complete. Copy it again from the song's Share menu"])
        private fun oneSong() = Refused(DesktopStrings["rs_one_song", "That link is to an album, a playlist or an artist. Paste a link to one song"])
    }
}
