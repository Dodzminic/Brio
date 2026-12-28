@file:OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.music.bitchord.ios

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sell
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.OwnLibrary
import com.music.bitchord.data.model.PlaybackSourceType
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.UiState
import com.music.bitchord.data.model.durationMillis
import com.music.bitchord.data.sources.SubsonicServer
import com.music.bitchord.looks.PhoneFiles
import com.music.bitchord.ui.screens.BrioPlace
import com.music.bitchord.ui.screens.BrioStat
import com.music.bitchord.ui.screens.BrioTiles
import com.music.bitchord.ui.components.PAGE_GUTTER
import com.music.bitchord.ui.components.PillSegmentedControl
import com.music.bitchord.ui.components.SearchField
import com.music.bitchord.ui.components.SongRow
import com.music.bitchord.ui.icons.BitChordIcons
import com.music.bitchord.ui.player.PlayerBackHandler
import com.music.bitchord.ui.screens.HomeScreen
import kotlinx.coroutines.delay
import platform.UniformTypeIdentifiers.UTType
import platform.UniformTypeIdentifiers.UTTypeAudio
import platform.UniformTypeIdentifiers.UTTypePlainText
import platform.UniformTypeIdentifiers.UTTypeFolder
import androidx.compose.foundation.layout.size
import com.music.bitchord.ui.components.LocalBrioStyle
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.ic_logo
import org.jetbrains.compose.resources.painterResource

/** Apple's own Files picker. Only copies are made; what the listener chose stays where it is. */
internal fun addFiles() = PhoneFiles.chooseMany(listOf(UTTypeAudio), Library::add)
internal fun addFolder() = PhoneFiles.chooseMany(listOf(UTTypeFolder), Library::add)

// ── Songs in a list, wherever they stand

/** What is ticked in the list on screen. */
internal class Ticks { var on by mutableStateOf<Set<String>?>(null) }

@Composable
internal fun rememberTicks(): Ticks {
    val ticks = remember { Ticks() }
    PlayerBackHandler(ticks.on != null && !Go.player) { ticks.on = null }
    return ticks
}

internal fun LazyListScope.songs(list: List<Song>, from: String, type: PlaybackSourceType, now: Now, ticks: Ticks, playlist: String? = null, numbers: Boolean = false, keys: String = "") =
    itemsIndexed(list, key = { at, song -> "$keys${song.videoId}/$at" }) { at, song ->
        val ticked = ticks.on
        fun tick() { ticks.on = ((ticked.orEmpty()).let { if (song.videoId in it) it - song.videoId else it + song.videoId }).ifEmpty { null } }
        SongRow(
            song, { if (ticked != null) tick() else Player.play(list, at, from, type) }, onLongPress = ::tick, onMore = { Go.menu = About(listOf(song), playlist) },
            onSwipeToQueue = { Player.add(song, false) }, trackNumber = if (numbers) song.trackNumber ?: at + 1 else null,
            isCurrent = now.song?.videoId == song.videoId, isPlaying = now.playing, selected = ticked != null && song.videoId in ticked,
        )
    }

/** Shown in place of a page's own keys while songs are ticked. */
@Composable
internal fun TickKeys(ticks: Ticks, list: List<Song>, playlist: String? = null) {
    val picked = ticks.on ?: return
    val songs = list.filter { it.videoId in picked }.distinctBy { it.videoId }
    Text("${picked.size}", style = MaterialTheme.typography.titleMedium)
    IconButton({ ticks.on = if (picked.size == list.size) null else list.map { it.videoId }.toSet() }) { Icon(BitChordIcons.Check, "Choose all") }
    IconButton({ ticks.on = null; Go.menu = About(songs, playlist) }) { Icon(Icons.Rounded.MoreHoriz, "What to do with them") }
    IconButton({ ticks.on = null }) { Icon(Icons.Rounded.Close, "Done choosing") }
}

@Composable
internal fun PlayKeys(songs: List<Song>, from: String, type: PlaybackSourceType) = Row(Modifier.padding(horizontal = PAGE_GUTTER, vertical = 10.dp).widthIn(max = 460.dp).fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
    Key("Play", Modifier.weight(1f), main = true, icon = BitChordIcons.Play, enabled = songs.isNotEmpty()) { Player.setShuffle(false); Player.play(songs, 0, from, type) }
    Key("Shuffle", Modifier.weight(1f), icon = BitChordIcons.Shuffle, enabled = songs.isNotEmpty()) { Player.playShuffled(songs, from) }
}

/** A record, an artist, a playlist: its cover, its name and its songs. */
@Composable
internal fun SongPage(title: String, detail: String, cover: String?, list: List<Song>, type: PlaybackSourceType, playlist: String? = null, numbers: Boolean = false, note: String? = null, actions: @Composable () -> Unit = {}) {
    val now by Player.now.collectAsState()
    val ticks = rememberTicks()
    PageList("", actions = { if (ticks.on != null) TickKeys(ticks, list, playlist) else actions() }) {
        item(key = "head") {
            FlowRow(Modifier.fillMaxWidth().padding(horizontal = PAGE_GUTTER), Arrangement.spacedBy(20.dp), Arrangement.spacedBy(12.dp)) {
                Cover(cover, 168.dp, 12.dp)
                Column(Modifier.widthIn(min = 160.dp, max = 460.dp).padding(top = 8.dp)) {
                    Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                    if (detail.isNotBlank()) Text(detail, style = MaterialTheme.typography.bodyLarge, color = quiet())
                    val minutes = list.sumOf { it.durationMillis() } / 60_000
                    Text(count(list.size) + if (minutes > 0) ", $minutes min" else "", style = MaterialTheme.typography.bodyMedium, color = quiet())
                }
            }
            if (list.isNotEmpty()) PlayKeys(list, title, type)
            if (note != null) Note(note)
        }
        songs(list, title, type, now, ticks, playlist, numbers)
    }
}

@Composable
internal fun GroupPage(key: String) {
    val view by Library.view.collectAsState()
    val group = remember(view, key) { view.all.group(key) }
    if (group == null) { if (!view.reading) LaunchedEffect(Unit) { Go.back() }; return }
    val album = key.startsWith("album:")
    SongPage(group.title.substringAfterLast('/'), group.detail, group.cover, group.songs, PlaybackSourceType.BROWSE, numbers = album)
}

@Composable
internal fun OwnListPage(id: String) {
    val lists by Shelf.playlists.collectAsState()
    val list = lists.firstOrNull { it.id == id }
    if (list == null) { LaunchedEffect(Unit) { Go.back() }; return }
    SongPage(list.title, "", list.songs.firstNotNullOfOrNull { it.thumbnailUrl }, list.songs, PlaybackSourceType.BROWSE, playlist = id, note = "Hold a song on any page and choose Add to a playlist.".takeIf { list.songs.isEmpty() }) {
        if (list.songs.any { it.localPath != null }) IconButton({ exportPlaylist(list) }) { Icon(Icons.Rounded.IosShare, "Save as a playlist file") }
        IconButton({ Go.naming = Triple("Rename the playlist", list.title) { Shelf.change(id, title = it) } }) { Icon(Icons.Rounded.Edit, "Rename the playlist") }
        IconButton({ Go.asking = Question("Delete this playlist?", "\"${list.title}\" is removed. Its songs stay in your library.", "Delete") { Shelf.delete(id) } }) { Icon(Icons.Rounded.Delete, "Delete the playlist") }
    }
}

@Composable
internal fun FavoritesPage() {
    val list by Shelf.favorites.collectAsState()
    SongPage("Favorites", "", list.firstNotNullOfOrNull { it.thumbnailUrl }, list, PlaybackSourceType.BROWSE, note = "Songs you mark with the heart come here.".takeIf { list.isEmpty() })
}

@Composable
internal fun SongsPage() {
    val view by Library.view.collectAsState()
    val now by Player.now.collectAsState()
    val order by Settings.order.flow.collectAsState()
    val ticks = rememberTicks()
    val list = remember(view, order) {
        when (order) {
            SongOrder.TITLE -> view.all.songs
            SongOrder.ARTIST -> view.all.artists.flatMap { it.songs }.let { it + (view.all.songs - it.toSet()) }
            SongOrder.ALBUM -> view.all.albums.flatMap { it.songs }.let { it + (view.all.songs - it.toSet()) }
            SongOrder.NEWEST -> view.all.songs.sortedByDescending { it.localDateAddedSeconds ?: 0 }
        }
    }
    PageList("Songs", actions = { TickKeys(ticks, list) }) {
        item(key = "head") {
            PillSegmentedControl(SongOrder.entries.map { it.label }, order.ordinal, { Settings.order.value = SongOrder.entries[it] }, Modifier.padding(horizontal = PAGE_GUTTER, vertical = 6.dp).widthIn(max = 520.dp).fillMaxWidth())
            PlayKeys(list, "Songs", PlaybackSourceType.BROWSE)
            Unread(view.unread)
        }
        if (list.isEmpty()) item { AddMusic(view.reading) }
        songs(list, "Songs", PlaybackSourceType.BROWSE, now, ticks)
    }
}

@Composable
private fun Unread(files: Int) { if (files > 0) Note(if (files == 1) "1 file could not be read and is left out." else "$files files could not be read and are left out.") }

/** Pictures with a name under them, as many beside each other as fit. */
@Composable
internal fun <T> Tiles(all: List<T>, title: (T) -> String, detail: (T) -> String, cover: (T) -> String?, onOpen: (T) -> Unit) = BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = PAGE_GUTTER)) {
    val across = (maxWidth / 164.dp).toInt().coerceIn(2, 7)
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        all.chunked(across).forEach { row ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp)) {
                repeat(across) { at ->
                    val one = row.getOrNull(at)
                    Column(Modifier.weight(1f).then(if (one != null) Modifier.clip(RoundedCornerShape(12.dp)).clickable { onOpen(one) } else Modifier)) {
                        if (one != null) {
                            BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(1f)) { Cover(cover(one), maxWidth, 12.dp) }
                            Text(title(one), Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(detail(one), style = MaterialTheme.typography.bodySmall, color = quiet(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

/** Rows of [Tiles] one by one, so that only those in sight are made. */
internal fun <T> LazyListScope.tiles(all: List<T>, across: Int, title: (T) -> String, detail: (T) -> String, cover: (T) -> String?, onOpen: (T) -> Unit) =
    all.chunked(across).forEach { row -> item { Box(Modifier.padding(bottom = 16.dp)) { Tiles(row, title, detail, cover, onOpen) } } }

@Composable
internal fun GroupsPage(title: String, groups: OwnLibrary.() -> List<OwnLibrary.Group>, asRows: ImageVector? = null) {
    val view by Library.view.collectAsState()
    val all = remember(view) { view.all.groups() }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val across = tilesIn(maxWidth.value)
        PageList(title) {
            if (all.isEmpty()) item { if (view.all.songs.isEmpty()) AddMusic(view.reading) else Note("None of your files say so.") }
            if (asRows == null) tiles(all, across, { it.title }, { it.detail.ifBlank { count(it.songs.size) } }, { it.cover }) { Go.open(Page.Group(it.key)) }
            else all.forEach { group -> item(key = group.key) { Line(group.title, count(group.songs.size), icon = asRows, onClick = { Go.open(Page.Group(group.key)) }) } }
        }
    }
}
/** How many covers [Tiles] sets beside each other, less the page's edges and the notch's. */
internal fun tilesIn(width: Float) = ((width - 2 * PAGE_GUTTER.value) / 164).toInt().coerceIn(2, 7)

@Composable
internal fun PlaylistsPage() {
    val lists by Shelf.playlists.collectAsState()
    val liked by Shelf.favorites.collectAsState()
    PageList("Playlists", actions = { IconButton({ newPlaylist() }) { Icon(Icons.Rounded.Add, "New playlist") } }) {
        item { Line("Favorites", count(liked.size), icon = BitChordIcons.HeartFilled, onClick = { Go.open(Page.Favorites) }) }
        lists.forEach { list -> item(key = list.id) { Line(list.title, count(list.songs.size), icon = Icons.AutoMirrored.Rounded.PlaylistPlay, onClick = { Go.open(Page.Own(list.id)) }) } }
        item { Row(Modifier.padding(PAGE_GUTTER)) { Key("New playlist", icon = BitChordIcons.Plus) { newPlaylist() } } }
    }
}
private fun newPlaylist() { Go.naming = Triple("New playlist", "") { Go.open(Page.Own(Shelf.make(it).id)) } }

@Composable
internal fun HistoryPage() {
    val past by Shelf.history.collectAsState()
    val now by Player.now.collectAsState()
    val ticks = rememberTicks()
    val list = remember(past) { past.map { it.song } }
    PageList("History", actions = {
        if (ticks.on != null) TickKeys(ticks, list)
        else if (list.isNotEmpty()) IconButton({ Go.asking = Question("Clear the history?", "What you listened to is forgotten on this device. It was never sent anywhere.", "Clear", Shelf::forgetHistory) }) { Icon(Icons.Rounded.Delete, "Clear the history") }
    }) {
        if (list.isEmpty()) item { Note("Songs come here once you have heard half of them, or half a minute.") }
        songs(list, "History", PlaybackSourceType.HISTORY, now, ticks)
    }
}

// ── Nothing there yet

@Composable
internal fun AddMusic(reading: Boolean) = Column(Modifier.padding(horizontal = PAGE_GUTTER, vertical = 24.dp).widthIn(max = 520.dp), Arrangement.spacedBy(12.dp)) {
    if (reading) { Text("Reading your music", style = MaterialTheme.typography.titleMedium); return@Column }
    Text("Bring your music", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
    Text("Choose songs or whole folders from the Files app. You can also copy music into Brio's folder from a computer.", style = MaterialTheme.typography.bodyLarge, color = quiet())
    Key("Choose songs", Modifier.fillMaxWidth(), main = true, icon = BitChordIcons.MusicNote, onClick = ::addFiles)
    Key("Choose a folder", Modifier.fillMaxWidth(), icon = Icons.Rounded.Folder, onClick = ::addFolder)
    Key("Connect a private server", Modifier.fillMaxWidth(), icon = Icons.Rounded.Cloud) { Go.open(Page.Server) }
}

// ── The four tabs

private fun Song.card() = ShelfItem(title, artist, thumbnailUrl, videoId, null, albumTitle = albumName)
private fun OwnLibrary.Group.card() = ShelfItem(title, detail.ifBlank { count(songs.size) }, cover, null, key)

@Composable
internal fun HomePage(sign: Boolean) {
    val view by Library.view.collectAsState()
    val past by Shelf.history.collectAsState()
    val liked by Shelf.favorites.collectAsState()
    val lists by Shelf.playlists.collectAsState()
    val now by Player.now.collectAsState()
    val state = rememberLazyListState()
    val recents = remember(past) { past.map { it.song }.distinctBy { it.videoId }.take(24) }
    val newest = remember(view) { view.all.albums.sortedByDescending { group -> group.songs.maxOf { it.localDateAddedSeconds ?: 0 } }.take(20) }
    val shelves = remember(recents, newest, liked, lists, view) {
        listOf(
            HomeShelf("Recents", recents.map { it.card() }),
            HomeShelf("New on this device", newest.map { it.card() }),
            HomeShelf("Favorites", liked.take(20).map { it.card() }),
            HomeShelf("Your playlists", lists.map { ShelfItem(it.title, count(it.songs.size), it.songs.firstNotNullOfOrNull { s -> s.thumbnailUrl }, null, it.id) }),
            HomeShelf("Artists", view.all.artists.sortedByDescending { it.songs.size }.take(20).map { it.card() }),
        ).filter { it.items.isNotEmpty() }
    }
    if (shelves.isEmpty()) {
        PageList("Home", top = true, actions = { Corner { HistoryKey() } }) { item { AddMusic(view.reading) } }
        return
    }
    val byId = remember(recents, liked) { (recents + liked).associateBy { it.videoId } }
    val top = WindowInsets.safeDrawing.only(WindowInsetsSides.Top).asPaddingValues().calculateTopPadding()
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
        HomeScreen(
            state = UiState.Success(shelves), listState = state,
            onItemClick = { item, shelf ->
                val song = item.videoId?.let(byId::get)
                val key = item.browseId
                when {
                    song != null -> (if (shelf == "Favorites") liked else recents).let { list -> Player.play(list, list.indexOfFirst { it.videoId == song.videoId }, shelf) }
                    key != null -> Go.open(if (key.startsWith("own:")) Page.Own(key) else Page.Group(key))
                }
            },
            onRetry = Library::rescan, refreshing = view.reading, onRefresh = Library::rescan, pullState = rememberPullToRefreshState(),
            contentPadding = PaddingValues(top = top + 24.dp, bottom = LocalFoot.current + 16.dp), title = "Home",
            onItemLongPress = { item -> item.videoId?.let(byId::get)?.let { Go.menu = About(listOf(it)) } }, currentSong = now.song, isPlaying = now.playing,
        )
        if (state.firstVisibleItemIndex == 0 && state.firstVisibleItemScrollOffset < 60) {
            // The Original look has Brio's sign where the others have the page's name; a side bar shows it already.
            if (sign && !LocalBrioStyle.current) Icon(painterResource(Res.drawable.ic_logo), "Brio", Modifier.padding(start = PAGE_GUTTER, top = top + 12.dp).size(34.dp))
            Box(Modifier.align(Alignment.TopEnd).padding(top = top + 6.dp)) { Corner { HistoryKey() } }
        }
    }
}

/** Android's rounded corner at the top of every tab: what the page can do, and who is signed in. */
@Composable
private fun Corner(keys: @Composable () -> Unit = {}) = Row(Modifier.padding(end = 8.dp).clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)), verticalAlignment = Alignment.CenterVertically) { keys(); AccountKey() }

@Composable
private fun HistoryKey() = IconButton({ Go.open(Page.History) }) { Icon(Icons.Rounded.History, "History") }

private class Spot(val icon: ImageVector, val name: String, val about: String?, val page: Page)

@Composable
private fun Spots(all: List<Spot>) = Box(Modifier.padding(top = 6.dp, bottom = 8.dp)) { BrioTiles(all.size) { at, cell -> all[at].let { BrioPlace(it.icon, it.name, it.about, { Go.open(it.page) }, cell) } } }

internal fun newest(all: OwnLibrary) = all.songs.sortedByDescending { it.localDateAddedSeconds ?: 0 }.take(100)
/** By the history, so clearing that begins again. Only what is on this device. */
internal fun mostPlayed(all: OwnLibrary, past: List<Played>) = past.groupingBy { it.song.videoId }.eachCount().entries.sortedByDescending { it.value }.mapNotNull { all[it.key] }.take(100)

@Composable
internal fun PickedPage(title: String, none: String, pick: (OwnLibrary, List<Played>) -> List<Song>) {
    val view by Library.view.collectAsState()
    val past by Shelf.history.collectAsState()
    val list = remember(view, past) { pick(view.all, past) }
    SongPage(title, "", list.firstNotNullOfOrNull { it.thumbnailUrl }, list, PlaybackSourceType.BROWSE, note = none.takeIf { list.isEmpty() })
}

/** What the listener made and what was heard; the files themselves are under Local Music, as on Android. */
@Composable
internal fun LibraryPage() {
    val view by Library.view.collectAsState()
    val liked by Shelf.favorites.collectAsState()
    val lists by Shelf.playlists.collectAsState()
    val past by Shelf.history.collectAsState()
    val server by PrivateServer.state.collectAsState()
    val label by PrivateServer.label.flow.collectAsState()
    val account by Accounts.view.collectAsState()
    // How long each song was really heard is not written down, so there are no minutes here.
    val facts = remember(past) {
        val songs = past.map { it.song }
        fun top(name: (Song) -> String?) = songs.filter { !name(it).isNullOrBlank() }.groupBy { OwnLibrary.plain(name(it)!!) }.values.maxByOrNull { it.size }
        listOfNotNull(
            Triple("Top song", top { "${it.title}/${it.artist}" }) { s: Song -> s.title }, Triple("Top artist", top { it.artist }) { s: Song -> s.artist }, Triple("Top album", top { it.albumName }) { s: Song -> s.albumName.orEmpty() },
        ).mapNotNull { (about, all, name) -> all?.let { Fact(about, name(it.first()), if (it.size == 1) "Heard once" else "Heard ${it.size} times", it.firstNotNullOfOrNull { s -> s.thumbnailUrl }) } }
            .let { if (songs.isEmpty()) it else listOf(Fact("Songs heard", if (songs.size >= 500) "500+" else "${songs.size}", "In your history", null)) + it }
    }
    PageList("Library", top = true, actions = { Corner { HistoryKey() } }) {
        if (facts.isNotEmpty()) item(key = "facts") { Box(Modifier.padding(top = 6.dp, bottom = 4.dp)) { BrioTiles(facts.size) { at, cell -> facts[at].let { BrioStat(it.about, it.value, it.detail, it.cover, { Go.open(Page.History) }, cell) } } } }
        item(key = "places") {
            Spots(listOf(
                Spot(BitChordIcons.HeartFilled, "Favorites", count(liked.size), Page.Favorites),
                Spot(Icons.Rounded.SmartDisplay, "YouTube", account.now?.name ?: "Not signed in", Page.YouTube),
                Spot(Icons.Rounded.Cloud, "Private server", if (server == null) "Not connected" else label, Page.Server),
                Spot(Icons.Rounded.Group, "Listen together", null, Page.Party),
            ))
        }
        item(key = "lists") {
            Heading("Playlists")
            FlowRow(Modifier.padding(horizontal = PAGE_GUTTER, vertical = 6.dp), Arrangement.spacedBy(10.dp), Arrangement.spacedBy(10.dp)) {
                Key("New playlist", icon = BitChordIcons.Plus) { newPlaylist() }
                Key("Import playlist", icon = Icons.Rounded.FileOpen, onClick = ::importPlaylist)
            }
        }
        lists.forEach { list -> item(key = list.id) { Line(list.title, count(list.songs.size), icon = Icons.AutoMirrored.Rounded.PlaylistPlay, onClick = { Go.open(Page.Own(list.id)) }) } }
        if (view.all.songs.isEmpty()) item(key = "none") { AddMusic(view.reading) }
    }
}
private class Fact(val about: String, val value: String, val detail: String, val cover: String?)

/** A playlist file of another player, or of Brio elsewhere. The music itself has to be on this device. */
private fun importPlaylist() = PhoneFiles.choose(listOfNotNull(UTType.typeWithFilenameExtension("m3u"), UTType.typeWithFilenameExtension("m3u8"), UTTypePlainText)) { url ->
    val (songs, missing) = Library.view.value.all.listed(PhoneFiles.read(url.path.orEmpty())?.decodeToString().orEmpty())
    if (songs.isEmpty()) { Player.message.value = "None of its songs are on this device"; return@choose }
    Go.open(Page.Own(Shelf.make(url.lastPathComponent?.substringBeforeLast('.') ?: "Playlist", songs).id))
    if (missing > 0) Player.message.value = if (missing == 1) "1 song is not on this device and is left out" else "$missing songs are not on this device and are left out"
}
private fun exportPlaylist(list: OwnPlaylist) {
    val name = list.title.map { if (it in "/\\:*?\"<>|" || it < ' ') '_' else it }.joinToString("").trim('.', ' ').ifEmpty { "Playlist" }
    val path = "${LocalFiles.caches}/$name.m3u8"
    if (PhoneFiles.write(path, OwnLibrary.m3u(list.songs).encodeToByteArray())) PhoneFiles.save(path) { Player.message.value = "Playlist saved" }
}

/** The music on this device, by Android's places. */
@Composable
internal fun LocalPage() {
    val view by Library.view.collectAsState()
    val past by Shelf.history.collectAsState()
    val lists by Shelf.playlists.collectAsState()
    val now by Player.now.collectAsState()
    val ticks = rememberTicks()
    val all = view.all
    val added = remember(view) { newest(all) }
    val most = remember(view, past) { mostPlayed(all, past) }
    val fine = remember(view) { all.songs.count { it.sourceHiRes } }
    PageList("Local Music", top = true, actions = {
        if (ticks.on != null) TickKeys(ticks, added) else Corner {
            IconButton(::addFiles, Modifier.testTag("add-songs")) { Icon(Icons.Rounded.Add, "Add songs") }
            IconButton(::addFolder) { Icon(Icons.Rounded.CreateNewFolder, "Add a folder") }
        }
    }) {
        if (all.songs.isEmpty()) { item { Unread(view.unread); AddMusic(view.reading) }; return@PageList }
        item(key = "head") {
            PlayKeys(all.songs, "Local Music", PlaybackSourceType.BROWSE)
            Unread(view.unread)
            Spots(listOf(
                Spot(BitChordIcons.MusicNote, "Songs", count(all.songs.size), Page.Songs),
                Spot(Icons.Rounded.HighQuality, "Hi-Res", count(fine), Page.HiRes),
                Spot(Icons.Rounded.Album, "Albums", "${all.albums.size}", Page.Albums),
                Spot(Icons.Rounded.Person, "Artists", "${all.artists.size}", Page.Artists),
                Spot(Icons.Rounded.Sell, "Genres", "${all.genres.size}", Page.Genres),
                Spot(Icons.Rounded.DateRange, "Years", "${all.years.size}", Page.Years),
                Spot(Icons.Rounded.Folder, "Folders", "${all.folders.size}", Page.Folders),
                Spot(Icons.AutoMirrored.Rounded.PlaylistPlay, "Playlists", "${lists.size}", Page.Playlists),
                Spot(Icons.Rounded.NewReleases, "Recently Added", null, Page.Newest),
                Spot(Icons.Rounded.History, "Recently Played", null, Page.History),
                Spot(Icons.Rounded.TrendingUp, "Most Played", count(most.size), Page.MostPlayed),
            ))
            Heading("Recently Added")
        }
        songs(added.take(30), "Recently Added", PlaybackSourceType.BROWSE, now, ticks)
    }
}

@Composable
internal fun SearchPage() {
    val view by Library.view.collectAsState()
    val server by PrivateServer.state.collectAsState()
    val now by Player.now.collectAsState()
    val asked by Shelf.searches.collectAsState()
    val account by Accounts.view.collectAsState()
    var text by rememberSaveable { mutableStateOf("") }
    val ticks = rememberTicks()
    val own = remember(view, text) { view.all.search(text) }
    val groups = remember(view, text) { OwnLibrary.plain(text).let { t -> if (t.length < 2) emptyList() else (view.all.albums + view.all.artists).filter { t in OwnLibrary.plain(it.title) }.take(8) } }
    var remote by remember { mutableStateOf(emptyList<Song>()) }
    var problem by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(text, server) {
        remote = emptyList(); problem = null
        val to = server ?: return@LaunchedEffect
        if (text.trim().length < 2) return@LaunchedEffect
        delay(400)
        try { remote = to.search(text.trim()) } catch (e: com.music.bitchord.data.sources.ServerProblem) { problem = e.message }
    }
    PageList("Search", top = true, actions = { if (ticks.on != null) TickKeys(ticks, own + remote) else Corner() }) {
        item(key = "field") { SearchField(text, { text = it }, { Shelf.searched(text) }, placeholder = "Songs, artists, albums", modifier = Modifier.padding(horizontal = PAGE_GUTTER, vertical = 6.dp)) }
        if (text.isBlank()) {
            if (asked.isEmpty()) item { Note(if (server == null) "Looks through the music on this device." else "Looks through the music on this device and on ${PrivateServer.label.value}.") } else {
                item { Heading("Recent searches") }
                asked.forEach { one -> item(key = "asked $one") { Line(one, icon = Icons.Rounded.Search, trailing = { IconButton({ Shelf.forgetSearch(one) }) { Icon(Icons.Rounded.Close, "Forget $one", tint = quiet()) } }, onClick = { text = one }) } }
                item { Row(Modifier.padding(PAGE_GUTTER)) { Key("Clear recent searches") { Shelf.forgetSearch(null) } } }
            }
            return@PageList
        }
        groups.forEach { group -> item(key = group.key) { Line(group.title, group.detail.ifBlank { count(group.songs.size) }, icon = if (group.key.startsWith("album:")) Icons.Rounded.Album else Icons.Rounded.Person, onClick = { Shelf.searched(text); Go.open(Page.Group(group.key)) }) } }
        if (own.isNotEmpty()) { item { Heading("On this device") }; songs(own, "Search", PlaybackSourceType.SEARCH, now, ticks, keys = "own ") }
        if (remote.isNotEmpty()) { item { Heading("On ${PrivateServer.label.value}") }; songs(remote, "Search", PlaybackSourceType.SEARCH, now, ticks, keys = "server ") }
        if (account.now != null) item(key = "youtube") { Line("Search YouTube for \"${text.trim()}\"", icon = Icons.Rounded.SmartDisplay, onClick = { Shelf.searched(text); Go.open(Page.Clips("search", text.trim())) }) }
        problem?.let { item { Note(it) } }
        if (own.isEmpty() && remote.isEmpty() && groups.isEmpty() && problem == null) item { Note("Nothing found for \"${text.trim()}\".") }
    }
}
