package com.music.bitchord.ios

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.sources.SubsonicServer
import com.music.bitchord.looks.StudioRoom
import com.music.bitchord.ui.components.PAGE_GUTTER
import com.music.bitchord.ui.components.PillTextField
import com.music.bitchord.ui.icons.BitChordIcons
import com.music.bitchord.wallClock

private val Song.own get() = videoId.startsWith(LocalFiles.OWN)

/** Everything that opens over a page. One at a time, the newest on top. */
@Composable
internal fun Drawers() {
    if (Go.account) AccountCard { Go.account = false }
    Guests()
    Go.menu?.let { about -> SongMenu(about) { Go.menu = null } }
    Go.adding?.let { songs -> AddTo(songs) { Go.adding = null } }
    Go.naming?.let { (title, first, then) -> Naming(title, first, { Go.naming = null }, then) }
    if (Go.pipeline) Pipeline { Go.pipeline = false }
    if (Go.sleep) SleepTimer { Go.sleep = false }
    if (Go.sound) Drawer("Equalizer", { Go.sound = false }) { SoundRoom() }
    Go.asking?.let { ask ->
        Drawer(ask.title, { Go.asking = null }) {
            Note(ask.text)
            Row(Modifier.fillMaxWidth().padding(PAGE_GUTTER), Arrangement.spacedBy(10.dp)) {
                Key("Cancel", Modifier.weight(1f)) { Go.asking = null }
                Key(ask.yes, Modifier.weight(1f), main = true) { Go.asking = null; ask.act() }
            }
        }
    }
}

@Composable
private fun SongMenu(about: About, close: () -> Unit) {
    val songs = about.songs
    val song = songs.singleOrNull()
    val liked by Shelf.favorites.collectAsState()
    @Composable fun row(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector, about: String? = null, act: () -> Unit) = Line(title, about, icon = icon, onClick = { close(); act() })
    Drawer(song?.title ?: "${songs.size} songs", close) {
        if (song != null) Note(listOfNotNull(song.artist, song.albumName).filter { it.isNotBlank() }.joinToString(", "))
        if (!about.playing) {
            // Next means next: the last of several is put there first.
            row("Play next", BitChordIcons.Queue) { songs.asReversed().forEach { Player.add(it, true) } }
            row("Add to the queue", Icons.AutoMirrored.Rounded.QueueMusic) { songs.forEach { Player.add(it, false) } }
        }
        if (song != null) {
            val likes = liked.any { it.videoId == song.videoId }
            row(if (likes) "Remove from favorites" else "Add to favorites", if (likes) BitChordIcons.HeartFilled else BitChordIcons.Heart) { Shelf.like(song); Player.tell() }
        }
        row("Add to a playlist", BitChordIcons.Plus) { Go.adding = songs }
        if (song != null) {
            Go.album(song)?.let { go -> row("Go to the album", Icons.Rounded.Album, act = go) }
            Go.artist(song)?.let { go -> row("Go to the artist", Icons.Rounded.Person, act = go) }
        }
        if (about.playing) {
            row("Brio Studio", Icons.Rounded.Palette) { Go.studio = StudioRoom.PLAYERS }
            row("Equalizer", Icons.Rounded.Tune) { Go.sound = true }
            row("Sleep timer", Icons.Rounded.Bedtime) { Go.sleep = true }
            row("Move the lyrics earlier or later", Icons.Rounded.Timer) { Go.offset = true }
            row("Listen together", Icons.Rounded.Group) { Go.open(Page.Party) }
        }
        about.playlist?.let { list -> row("Remove from this playlist", Icons.Rounded.RemoveCircleOutline) { val gone = songs.map { it.videoId }.toSet(); Shelf.change(list) { all -> all.filter { it.videoId !in gone } } } }
        val remote = songs.filter { it.videoId.startsWith(SubsonicServer.SONG) }
        if (remote.isNotEmpty() && PrivateServer.mayKeep.value) row("Save on this device", BitChordIcons.Download, "The server allows this account to.") { Library.keep(remote) }
        val own = songs.filter { it.own }
        if (own.isNotEmpty() && about.playlist == null) row(if (own.size == 1) "Delete the file" else "Delete ${own.size} files", Icons.Rounded.Delete) {
            Go.asking = Question(
                if (own.size == 1) "Delete this file?" else "Delete ${own.size} files?",
                (if (own.size == 1) "\"${own.first().title}\" is" else "They are") + " removed from Brio's folder on this device. This cannot be undone.", "Delete",
            ) { Library.delete(own) }
        }
    }
}

@Composable
private fun AddTo(songs: List<Song>, close: () -> Unit) {
    val lists by Shelf.playlists.collectAsState()
    Drawer("Add to a playlist", close) {
        Line("New playlist", icon = BitChordIcons.Plus, onClick = { close(); Go.naming = Triple("New playlist", "") { Shelf.make(it, songs); Player.message.value = "Added to $it" } })
        lists.forEach { list ->
            Line(list.title, count(list.songs.size), icon = BitChordIcons.Library, onClick = { close(); songs.forEach { Shelf.addTo(list.id, it) }; Player.message.value = "Added to ${list.title}" })
        }
    }
}

@Composable
private fun Naming(title: String, first: String, close: () -> Unit, then: (String) -> Unit) {
    var name by remember { mutableStateOf(first) }
    val done = { if (name.isNotBlank()) { close(); then(name.trim()) } }
    Drawer(title, close) {
        PillTextField(name, { name = it.take(80) }, "Name", Modifier.padding(horizontal = PAGE_GUTTER, vertical = 8.dp), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { done() }))
        Key("Save", Modifier.fillMaxWidth().padding(PAGE_GUTTER), main = true, enabled = name.isNotBlank(), onClick = done)
    }
}

@Composable
private fun SleepTimer(close: () -> Unit) {
    val sleep = Player.now.collectAsState().value.sleep
    Drawer("Sleep timer", close) {
        if (sleep != null) Note(sleep.atMs?.let { "Stops in about ${((it - wallClock()) / 60_000 + 1).coerceAtLeast(1)} min." } ?: "Stops at the end of this song.")
        listOf(5, 15, 30, 45, 60, 90).forEach { Line("$it minutes", icon = BitChordIcons.Clock, onClick = { close(); Player.sleepIn(it) }) }
        Line("End of this song", icon = BitChordIcons.MusicNote, onClick = { close(); Player.sleepIn(0) })
        if (sleep != null) Line("Switch off", icon = Icons.Rounded.RemoveCircleOutline, onClick = { close(); Player.sleepIn(null) })
    }
}

internal fun count(songs: Int) = if (songs == 1) "1 song" else "$songs songs"
