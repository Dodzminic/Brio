package com.music.bitchord.desktop.resolve

import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.durationMillis
import com.music.bitchord.desktop.DesktopStrings
import com.music.bitchord.desktop.DesktopTrackMatcher
import com.music.bitchord.desktop.metadata.albumKey
import java.util.Locale
import kotlin.math.abs
import kotlinx.serialization.Serializable

/** The recording being looked for, as the place it was found describes it. */
@Serializable
internal data class Recording(
    val title: String,
    val artist: String,
    val album: String? = null,
    val seconds: Int? = null,
    val isrc: String? = null,
    val cover: String? = null,
    val date: String? = null,
    /** Its own YouTube upload, when that is where it came from. */
    val videoId: String? = null,
    /** That upload is a video, whose sound can differ from the released song's. */
    val video: Boolean = false,
    /** Who described it: "Spotify", "Deezer"… */
    val from: String = "",
) {
    /** As the app's matcher wants it. Never marked as a video: the released song is what is looked for. */
    fun song() = Song(
        videoId.orEmpty(), title, artist, cover, durationText = seconds?.let(::clock), albumName = album,
    )
}

internal fun clock(seconds: Int): String = "%d:%02d".format(Locale.ROOT, seconds / 60, seconds % 60)

internal enum class Fit { SAME, CHECK, OTHER }

/** Whether a copy is the recording asked for, and what that rests on. */
internal class Verdict(val fit: Fit, /** What kind of version it is, when it is another one. */ val version: String?, val agrees: List<String>, val differs: List<String>) {
    /** Not a version of it at all. */
    var anotherSong = false
}

/** The kinds of version a title can name, in the order they matter. */
private val VERSIONS = listOf(
    setOf("live", "concert", "unplugged", "session", "sessions") to ("rs_live" to "Live"),
    setOf("acoustic") to ("rs_acoustic" to "Acoustic"),
    setOf("cover", "karaoke") to ("rs_cover" to "Cover"),
    setOf("instrumental", "backing") to ("rs_instrumental" to "Instrumental"),
    setOf("vocals", "vocal", "acapella", "acappella", "stem", "stems") to ("rs_vocals" to "Vocals only"),
    setOf("sped", "slowed", "reverb", "nightcore", "lofi") to ("rs_altered" to "Altered speed or effects"),
    setOf("remix", "remixes", "rmx", "refix", "flip", "bootleg", "mashup", "medley", "dub", "vip", "rework") to ("rs_remix" to "Remix"),
    setOf("demo") to ("rs_demo" to "Demo"),
    setOf("edit", "extended", "mix") to ("rs_edit" to "Edited or extended"),
)

private val REMASTER = Regex("""\bre-?master(ed)?\b""", RegexOption.IGNORE_CASE)

/**
 * Compares [copy] with [wanted]. Title, artist, version and length must all agree for it to be the
 * same recording; anything that cannot be told is said and left to the listener, never assumed.
 */
internal fun judge(wanted: Recording, copy: Song): Verdict {
    val agrees = mutableListOf<String>()
    val differs = mutableListOf<String>()
    fun said(key: String, text: String) = DesktopStrings["rs_$key", text]
    if (wanted.videoId != null && copy.videoId == wanted.videoId) {
        if (!wanted.video && !copy.isVideo) return Verdict(Fit.SAME, null, listOf(said("own", "The very recording the link is to")), emptyList())
        return Verdict(Fit.CHECK, said("video", "Video"), listOf(said("own", "The very recording the link is to")), listOf(said("video_detail", "A video's sound can differ from the released song")))
    }
    val mine = DesktopTrackMatcher.parseTitle(plain(wanted.title), plain(wanted.artist))
    val theirs = DesktopTrackMatcher.parseTitle(plain(copy.title), plain(copy.artist))
    // The matcher reads Latin letters only; a name in another script is compared as it is written.
    val scripts = listOf(wanted.title, copy.title).map(::otherLetters)
    var fit = Fit.SAME
    fun lower(to: Fit) { if (to > fit) fit = to }

    if (mine.core == theirs.core && scripts[0] == scripts[1] && mine.core + scripts[0] != "") agrees += said("title", "Title")
    else if (mine.core.isEmpty() || theirs.core.isEmpty() || mine.core == theirs.core) { lower(Fit.CHECK); differs += said("title_unsure", "The titles could not be compared") }
    // How its length or album compare says nothing of a song that is not this one.
    else return Verdict(Fit.OTHER, null, agrees, listOf(said("title_other", "Another song"))).also { it.anotherSong = true }

    var version: String? = null
    if (mine.versions != theirs.versions) {
        lower(Fit.OTHER)
        val odd = (theirs.versions - mine.versions).ifEmpty { mine.versions - theirs.versions }
        val named = VERSIONS.firstOrNull { (words, _) -> odd.any { it in words } }?.second?.let { (key, text) -> DesktopStrings[key, text] } ?: said("version", "Another version")
        // The one asked for is the live one, say, and this is not.
        version = if (theirs.versions.containsAll(mine.versions)) named else said("not_that_version", "Not the version asked for")
        differs += version
    }
    val wasRemastered = REMASTER.containsMatchIn("${wanted.title} ${wanted.album.orEmpty()}")
    val isRemastered = REMASTER.containsMatchIn("${copy.title} ${copy.albumName.orEmpty()}")
    if (wasRemastered != isRemastered) {
        lower(Fit.CHECK)
        version = version ?: if (isRemastered) said("remaster", "Remaster") else said("not_remaster", "Not marked as the remaster")
        differs += if (isRemastered) said("remaster", "Remaster") else said("not_remaster", "Not marked as the remaster")
    }

    // The matcher alone knows how artists are credited; the titles and lengths are taken out of the question.
    fun known(name: String) = name.isNotBlank() && !name.trim().lowercase().startsWith("unknown artist")
    when {
        !known(wanted.artist) || !known(copy.artist) -> { lower(Fit.CHECK); differs += said("artist_unsure", "The artist is not stated") }
        otherLetters(wanted.artist) + otherLetters(copy.artist) != "" && albumKey(wanted.artist) != albumKey(copy.artist) && listOf(wanted.artist, copy.artist).any { name -> plain(name).none { it in 'a'..'z' || it in 'A'..'Z' || it.isDigit() } } -> { lower(Fit.CHECK); differs += said("artist_script", "The artist is written differently") }
        DesktopTrackMatcher.best(listOf(Song("", "x", plain(copy.artist), null)), Song("", "x", plain(wanted.artist), null)) != null -> agrees += said("artist", "Artist")
        else -> { lower(Fit.OTHER); differs += said("artist_other", "By another artist") }
    }

    val length = (copy.durationMillis() / 1000).toInt().takeIf { it > 0 }
    if (wanted.seconds == null || length == null) { lower(Fit.CHECK); differs += said("length_unsure", "The length is not stated") }
    else {
        val gap = length - wanted.seconds
        when {
            abs(gap) <= SAME_LENGTH -> agrees += said("length", "Length")
            else -> {
                lower(if (abs(gap) <= NEAR_LENGTH) Fit.CHECK else Fit.OTHER)
                differs += (if (gap > 0) said("longer", "%s longer") else said("shorter", "%s shorter")).format(if (abs(gap) < 60) said("n_seconds", "%d seconds").format(abs(gap)) else clock(abs(gap)))
                if (fit == Fit.OTHER && version == null && said("artist_other", "By another artist") !in differs) version = said("edit", "Edited or extended")
            }
        }
    }
    val albums = listOf(wanted.album, copy.albumName).map { it?.let(::albumKey)?.ifEmpty { null } }
    if (albums.all { it != null }) { if (albums[0] == albums[1]) agrees += said("album", "Album") else differs += said("album_other", "On another release") }
    if (copy.isVideo) { lower(Fit.CHECK); version = version ?: said("video", "Video"); differs += said("video_detail", "A video's sound can differ from the released song") }
    return Verdict(fit, version, agrees, differs)
}

/** Without accents, so that "Beyoncé" typed as "Beyonce" is still Beyoncé. */
internal fun plain(text: String): String = java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFD).replace(MARKS, "")
private val MARKS = Regex("""\p{Mn}""")

private fun otherLetters(text: String) = java.text.Normalizer.normalize(plain(text), java.text.Normalizer.Form.NFKC).lowercase(Locale.ROOT).filter { it.isLetter() && it !in 'a'..'z' }

private const val SAME_LENGTH = 2
private const val NEAR_LENGTH = 30
