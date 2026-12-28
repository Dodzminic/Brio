package com.music.bitchord.data.model

import com.music.bitchord.withoutMarks
import kotlin.math.abs

/** Songs that lie on the device, put together the ways a listener looks for them. Knows nothing of files. */
class OwnLibrary(songs: List<Song>) {
    /** Several songs under one name. [key] stays the same as long as the name does. */
    class Group(val key: String, val title: String, val detail: String, val cover: String?, val songs: List<Song>)

    val songs: List<Song> = songs.sortedWith(compareBy({ plain(it.title) }, { plain(it.artist) }))
    private val byId = songs.associateBy { it.videoId }
    operator fun get(id: String): Song? = byId[id]

    /** A record of one name by two artists is two albums; one with guests stays one, by its album artist. */
    val albums: List<Group> = songs.filter { !it.albumName.isNullOrBlank() }
        .groupBy { plain(it.albumName.orEmpty()) + "/" + plain(it.localAlbumArtist ?: it.artist) }
        .map { (key, all) ->
            val inOrder = all.sortedWith(compareBy({ it.localDiscNumber ?: 1 }, { it.trackNumber ?: Int.MAX_VALUE }, { plain(it.title) }))
            Group("album:$key", all.first().albumName.orEmpty(), all.first().localAlbumArtist ?: all.first().artist, all.firstNotNullOfOrNull { it.thumbnailUrl }, inOrder)
        }.sortedBy { plain(it.title) }

    val artists: List<Group> = group("artist", songs) { it.localAlbumArtist ?: it.artist }
    val genres: List<Group> = group("genre", songs) { it.localGenre }
    val folders: List<Group> = group("folder", songs) { it.localPath?.substringBeforeLast('/', "") }

    private fun group(kind: String, songs: List<Song>, name: (Song) -> String?): List<Group> = songs
        .filter { !name(it).isNullOrBlank() }.groupBy { plain(name(it).orEmpty()) }
        .map { (key, all) ->
            Group("$kind:$key", name(all.first()).orEmpty(), "", all.firstNotNullOfOrNull { it.thumbnailUrl }, all.sortedWith(compareBy({ plain(it.albumName.orEmpty()) }, { it.localDiscNumber ?: 1 }, { it.trackNumber ?: Int.MAX_VALUE }, { plain(it.title) })))
        }.sortedBy { plain(it.title) }

    fun group(key: String): Group? = (albums + artists + genres + folders).firstOrNull { it.key == key }

    /** Every word has to stand somewhere in the title, the artist or the album. Songs whose title begins with it come first. */
    fun search(text: String): List<Song> {
        val words = plain(text).split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        return songs.filter { song -> plain("${song.title} ${song.artist} ${song.albumName.orEmpty()}").let { all -> words.all { it in all } } }
            .sortedBy { !plain(it.title).startsWith(words.first()) }
    }

    /**
     * The same recording as somebody else's [title] by [artist]. Only a sure answer counts: the names have to be the same and,
     * where both are known, the lengths too, so a live version is not taken for the studio's.
     */
    fun same(title: String, artist: String, durationMs: Long?): Song? {
        val name = core(title)
        val by = core(artist)
        if (name.isEmpty()) return null
        return songs.filter { song ->
            val own = core(song.artist)
            core(song.title) == name && own.isNotEmpty() && by.isNotEmpty() && (own in by || by in own) &&
                (durationMs == null || durationMs <= 0 || song.durationMillis() <= 0 || abs(song.durationMillis() - durationMs) <= SAME_MS)
        }.minByOrNull { abs(it.durationMillis() - (durationMs ?: 0)) }
    }

    companion object {
        private const val SAME_MS = 3_000L
        private val ASIDE = Regex("""[(\[][^)\]]*[)\]]""")
        private val GUEST = Regex("""\b(feat|ft|featuring)\b.*""")

        internal fun plain(text: String) = withoutMarks(text).lowercase().trim()
        /** Without guests, remarks in brackets and signs; the remark stays where nothing else is left. */
        internal fun core(text: String): String {
            val all = plain(text)
            fun letters(from: String) = from.filter { it.isLetterOrDigit() }
            return letters(GUEST.replace(ASIDE.replace(all, " "), "")).ifEmpty { letters(all) }
        }
    }
}
