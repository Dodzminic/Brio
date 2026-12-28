package com.music.bitchord.ui.player

import android.content.Context
import android.widget.Toast
import com.music.bitchord.R
import com.music.bitchord.data.LocalGroups
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.Song
import com.music.bitchord.isLocalDeviceFile
import com.music.bitchord.ui.MainViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** The pages the names in a player lead to. Each is pushed over whatever page is under the player, so back from it returns there. */
class PlayerPages(private val viewModel: MainViewModel, private val context: Context, private val scope: CoroutineScope, private val leave: () -> Unit) {
    fun album(song: Song, id: String) {
        leave()
        val page = if (song.isLocalDeviceFile()) LocalGroups.albumPageId("local:all", song.albumName ?: song.title) else id
        viewModel.openDetail(page, song.albumName ?: song.title, song.artist, song.thumbnailUrl, BrowseType.ALBUM)
    }

    /**
     * A credit with a channel id opens that channel straight away. YouTube does not give one to every credited artist, on a
     * two-artist track it linked only the first, so the rest go by name, through a lookup that opens a page only when the
     * answer is that name exactly. Otherwise nothing opens, which beats opening a stranger.
     *
     * No artwork: this track's cover isn't the artist's picture, and the page fills its own in once loaded.
     */
    fun artist(song: Song, id: String?, name: String) {
        leave()
        fun open(page: String) = viewModel.openDetail(page, name, context.getString(R.string.artist), null, BrowseType.ARTIST)
        when {
            song.isLocalDeviceFile() -> open(LocalGroups.artistPageId("local:all", name))
            id != null -> open(id)
            else -> scope.launch {
                YtMusicRepository.findArtistPageId(name).getOrNull()?.let(::open)
                    ?: Toast.makeText(context, context.getString(R.string.couldnt_find, name), Toast.LENGTH_SHORT).show()
            }
        }
    }

    /** The same pages for the names on a machine and in Atmosphere; words with no page to open stay words. */
    fun links() = PlayerLinks(
        album = { song -> (song.albumId ?: "".takeIf { song.isLocalDeviceFile() && !song.albumName.isNullOrBlank() })?.let { id -> { album(song, id) } } },
        artist = { song, credit -> { artist(song, credit.browseId, credit.name) } },
        quality = {}, output = {},
    )
}
