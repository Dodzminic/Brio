package com.music.bitchord.desktop.connect

import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.Song
import com.music.bitchord.desktop.DesktopSourceConfig
import com.music.bitchord.desktop.DesktopStream

/** What a provider says it can do; the page shows exactly these. */
internal enum class ProviderAbility(private val key: String, private val fallback: String) {
    SEARCH("search", "Search"),
    MATCH("match", "Finds your songs by title, artist and length"),
    LOSSLESS("lossless", "Can stream lossless"),
    LOSSY("lossy", "Compressed audio"),
    SAVE("save", "Allows downloads"),
    SIGN_IN("sign_in", "Needs a sign-in or key"),
    ;

    val label: String get() = words("ability_$key", fallback)
}

/** One place music can come from. Each fails on its own: an error is an answer, never a crash of the others. */
internal interface MusicProvider {
    val config: DesktopSourceConfig
    val abilities: Set<ProviderAbility>

    /** Whether its last answer was a refusal or a fault, so "nothing better" cannot be concluded from it. */
    val inTrouble: Boolean get() = SourceHealthBook.troubled(config.id)

    /** Whether the source itself lets its songs be saved. */
    val saysDownloads: Boolean get() = false

    /** Whether a download may be taken from it at all. */
    val mayDownload: Boolean get() = saysDownloads

    suspend fun search(query: String, limit: Int): Result<List<SearchResult>>

    /** Every copy it holds of [song], most confident first; empty rather than a guess. */
    suspend fun matches(song: Song): List<Song>

    suspend fun match(song: Song): Song? = matches(song).firstOrNull()

    suspend fun resolve(song: Song, quality: String?): Result<DesktopStream?>

    /** [resolve] for a row this source owns, played as itself rather than as a match. */
    suspend fun resolveOwned(song: Song, quality: String?): Result<DesktopStream?> = resolve(song, quality)

    /** Asks it for real, because the listener pressed Test. */
    suspend fun test(): Result<String>
}
