package com.music.bitchord.ios

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.music.bitchord.data.model.OwnLibrary
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.sources.YouTubeData
import com.music.bitchord.looks.StudioRoom

internal sealed interface Page {
    data object Songs : Page
    data object Albums : Page
    data object Artists : Page
    data object Genres : Page
    data object Folders : Page
    data object Years : Page
    data object HiRes : Page
    data object Newest : Page
    data object MostPlayed : Page
    data object Playlists : Page
    data object Favorites : Page
    data object History : Page
    data object Settings : Page
    data object Sound : Page
    data object Party : Page
    data object Server : Page
    data object About : Page
    data object YouTube : Page
    /** Videos of YouTube: a playlist by its id, or "liked", "popular" or "search" with the words as [title]. */
    data class Clips(val id: String, val title: String) : Page
    class Watch(val clips: List<YouTubeData.Clip>) : Page { override fun toString() = "Watch ${clips.first().id}" }
    data class Group(val key: String) : Page
    data class Own(val id: String) : Page
    data class Remote(val id: String, val title: String, val detail: String, val cover: String?, val album: Boolean) : Page
    data class Paper(val title: String, val file: String) : Page
}

/** Songs a drawer is about. [playlist] is the own playlist they stand in, [playing] whether the player asked. */
internal class About(val songs: List<Song>, val playlist: String? = null, val playing: Boolean = false)
internal class Question(val title: String, val text: String, val yes: String, val act: () -> Unit)

/** Where the listener is, and what lies over it. Main thread only. */
internal object Go {
    var tab by mutableStateOf(Tab.HOME)
        private set
    val stack = mutableStateListOf<Page>()
    var player by mutableStateOf(false)
    var studio by mutableStateOf<StudioRoom?>(null)
    var sound by mutableStateOf(false)
    var pipeline by mutableStateOf(false)
    var sleep by mutableStateOf(false)
    var offset by mutableStateOf(false)
    var menu by mutableStateOf<About?>(null)
    var adding by mutableStateOf<List<Song>?>(null)
    /** What to call something: its title, the words that stand there now, and what happens then. */
    var naming by mutableStateOf<Triple<String, String, (String) -> Unit>?>(null)
    var asking by mutableStateOf<Question?>(null)
    var account by mutableStateOf(false)
    /** This copy of Brio cannot sign in with Google. */
    var unready by mutableStateOf(false)

    fun to(next: Tab) { stack.clear(); tab = next }
    fun open(page: Page) { player = false; if (stack.lastOrNull() != page) stack += page }
    /** From the rail, where every place is one step away. */
    fun only(page: Page) { stack.clear(); stack += page }
    fun back() { stack.removeLastOrNull() }
    /** One video takes the place of another; the way back leads to the list. */
    fun watch(clips: List<YouTubeData.Clip>) { if (stack.lastOrNull() is Page.Watch) stack.removeLast(); open(Page.Watch(clips.take(50))) }

    fun album(song: Song): (() -> Unit)? = groupOf(song) { albums }
    fun artist(song: Song): (() -> Unit)? = groupOf(song) { artists }
    private fun groupOf(song: Song, kind: OwnLibrary.() -> List<OwnLibrary.Group>): (() -> Unit)? {
        val group = Library.view.value.all.takeIf { it[song.videoId] != null }?.kind()?.firstOrNull { all -> all.songs.any { it.videoId == song.videoId } } ?: return null
        return { open(Page.Group(group.key)) }
    }
}
