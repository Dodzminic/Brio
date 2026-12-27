package com.music.bitchord.desktop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.model.ArtistCredit
import com.music.bitchord.data.model.Song
import com.music.bitchord.desktop.refined.BrioTooltip
import com.music.bitchord.desktop.refined.FilesTab
import com.music.bitchord.ui.player.ALBUM_SEPARATOR
import com.music.bitchord.ui.player.LocalPlayerLinks
import com.music.bitchord.ui.player.PlayerLinks
import com.music.bitchord.ui.player.SongByline
import com.music.bitchord.ui.player.playerLink
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Which page a name in a player opens. A page of the service is opened by its id; a song of this computer goes to its
 * group on the page of files that holds it. Anything else is null, and the name is then only text.
 */
internal class SongPages(
    private val local: List<Song>,
    private val downloads: List<Song>,
    private val openAlbum: (browseId: String) -> Unit,
    private val openArtist: (browseId: String, name: String) -> Unit,
    private val openFiles: (downloaded: Boolean, tab: FilesTab, group: String) -> Unit,
    /** Looks a name up once it is clicked; only a page of exactly that name counts. */
    private val findArtist: (name: String) -> Unit,
) {
    /** The page of files [song] is on, and whether that is Downloads. */
    private fun home(song: Song): Pair<List<Song>, Boolean>? = when {
        local.any { it.videoId == song.videoId } -> local to false
        downloads.any { it.videoId == song.videoId } -> downloads to true
        else -> null
    }

    fun album(song: Song): (() -> Unit)? {
        song.albumId?.takeIf { it.isNotBlank() }?.let { id -> return { openAlbum(id) } }
        if (song.albumName.isNullOrBlank()) return null
        val (songs, downloaded) = home(song) ?: return null
        // Grouped only when it is clicked: a library can hold tens of thousands of files.
        return { songs.localAlbumOf(song)?.let { openFiles(downloaded, FilesTab.ALBUMS, it) } }
    }

    fun artist(song: Song, credit: ArtistCredit): (() -> Unit)? {
        credit.browseId?.takeIf { it.isNotBlank() }?.let { id -> return { openArtist(id, credit.name) } }
        if (credit.name.isBlank()) return null
        home(song)?.takeIf { song.artist.isNotBlank() }?.let { (songs, downloaded) ->
            return { openFiles(downloaded, FilesTab.ARTISTS, songs.localArtistOf(song, credit.name)) }
        }
        return if (song.videoId.startsWith("local:")) null else ({ findArtist(credit.name) })
    }
}

/** The name the Albums tab gives the album [song] is on. */
internal fun List<Song>.localAlbumOf(song: Song): String? =
    groupedByLocalAlbum().firstOrNull { (_, songs) -> songs.any { it.videoId == song.videoId } }?.key

/** One of several artists has a group of their own where a file names them alone; otherwise it is the group [song] is in. */
internal fun List<Song>.localArtistOf(song: Song, name: String): String = if (any { it.artist == name }) name else song.artist

/** The links of the song playing, for every window that shows it. */
internal object DesktopPlayerLinks {
    val current = MutableStateFlow<PlayerLinks?>(null)
}

@Composable
internal fun WithPlayerLinks(content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalPlayerLinks provides DesktopPlayerLinks.current.collectAsState().value, content = content)

/** "Artist / Album" where it fits; in less room the artist, and a small record that opens the album and names it. */
@Composable
internal fun PlayerByline(song: Song, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    val links = LocalPlayerLinks.current
    val album = song.albumName?.trim().orEmpty()
    val open = remember(links, song) { if (album.isEmpty()) null else links?.album(song) }
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier) {
        val room = constraints.maxWidth
        // An album that would be cut short is an icon where there is a page to open, and left out where there is none.
        val fits = remember(song.artist, album, style, room) {
            measurer.measure(song.artist + ALBUM_SEPARATOR + album, style, softWrap = false, maxLines = 1).size.width <= room
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            SongByline(song, style, color, { _, _ -> }, Modifier.weight(1f, fill = false), enabled = false, showAlbum = links != null && fits)
            if (!fits && open != null) Box(Modifier.padding(start = 6.dp)) {
                BrioTooltip(album) {
                    Icon(Icons.Rounded.Album, "Open the album $album", Modifier.playerLink(color, line = false, onOpen = open).padding(2.dp).size(13.dp), tint = color)
                }
            }
        }
    }
}
