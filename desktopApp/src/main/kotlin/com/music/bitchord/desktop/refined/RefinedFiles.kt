package com.music.bitchord.desktop.refined

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.TableRows
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.key
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.input.pointer.PointerKeyboardModifiers
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.platform.LocalWindowInfo
import com.music.bitchord.data.model.Song
import com.music.bitchord.desktop.DesktopDownloadItem
import com.music.bitchord.desktop.DesktopDownloadManager
import com.music.bitchord.desktop.DesktopDownloadQueue
import com.music.bitchord.desktop.DesktopDownloadState
import com.music.bitchord.desktop.DesktopLibrarySort
import com.music.bitchord.desktop.DesktopLocalMusic
import com.music.bitchord.desktop.DesktopPersistence
import com.music.bitchord.desktop.DesktopStrings
import com.music.bitchord.desktop.PLAYER_BAR_HEIGHT
import com.music.bitchord.desktop.LocalNowPlaying
import com.music.bitchord.desktop.DownloadArrival
import com.music.bitchord.desktop.DownloadBatch
import com.music.bitchord.desktop.folderDisplayName
import com.music.bitchord.desktop.groupedByLocalAlbum
import com.music.bitchord.desktop.localFolder
import com.music.bitchord.desktop.menuLabel
import com.music.bitchord.desktop.sortedForDesktopLibrary
import com.music.bitchord.ui.components.brioVerticalScroll
import com.music.bitchord.ui.components.uniqueKeys
import com.music.bitchord.ui.icons.BitChordIcons
import java.nio.file.Files
import java.nio.file.Path
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Settings > view of a list of files: which tab, order, search and density. It outlives the page. */
internal class FilesView(private val key: String, private val store: DesktopPersistence) {
    val list = LazyListState()
    /** The rows last worked out: shown at once on coming back, so the list is long enough to stand where it stood. */
    var lastIndex: FilesIndex? = null
    var tab by mutableStateOf(FilesTab.SONGS)
    var query by mutableStateOf("")
    var opened by mutableStateOf<String?>(null)
    var state by mutableStateOf<String?>(null)
    val selection = LibrarySelection()
    val table = LibraryTable(key, store)
    var showSkipped by mutableStateOf(false)

    // The keys the Original pages use, so a choice made in either look holds in both.
    var sort by mutableStateOf(runCatching { DesktopLibrarySort.valueOf(store.string("${key}_sort", "TITLE_ASC")) }.getOrDefault(DesktopLibrarySort.TITLE_ASC))
        private set
    var layout by mutableStateOf(FilesLayout.entries.firstOrNull { it.name == store.string("${key}_view") } ?: FilesLayout.LIST)
        private set
    val grid get() = layout == FilesLayout.GRID
    var compact by mutableStateOf(store.string("${key}_density") == "COMPACT")
        private set
    var dropOpen by mutableStateOf(store.string("${key}_drop") != "CLOSED")
        private set

    fun sortBy(value: DesktopLibrarySort) { sort = value; store.saveString("${key}_sort", value.name) }
    fun show(value: FilesLayout) { layout = value; store.saveString("${key}_view", value.name) }
    fun makeCompact(value: Boolean) { compact = value; store.saveString("${key}_density", if (value) "COMPACT" else "COMFORTABLE") }
    fun openDrop(value: Boolean) { dropOpen = value; store.saveString("${key}_drop", if (value) "OPEN" else "CLOSED") }

    fun choose(value: FilesTab) {
        tab = value
        opened = null
        list.requestScrollToItem(0)
    }

    fun open(name: String?) {
        opened = name
        list.requestScrollToItem(0)
    }

    /** What the Original page is to open once it is drawn; the Refined one reads [opened]. */
    var asked by mutableStateOf<Pair<FilesTab, String>?>(null)

    /** One artist or album, from the name of it in a player. */
    fun show(tab: FilesTab, name: String, refined: Boolean) {
        query = ""
        choose(tab)
        open(name)
        asked = if (refined) null else tab to name
    }
}

/** Rows, cards, or a table with a column for every detail. The Original look knows the first two and shows rows for the third. */
internal enum class FilesLayout { LIST, GRID, TABLE }

internal enum class FilesTab(val key: String, val label: String) {
    SONGS("songs", "Songs"), ARTISTS("artists", "Artists"), ALBUMS("albums", "Albums"), FOLDERS("d_folders", "Folders")
}

/** One artist, album or folder and its songs. */
@Immutable
internal class FilesGroup(val name: String, val songs: List<Song>) {
    val cover = songs.firstNotNullOfOrNull { it.thumbnailUrl }
}

@Immutable
internal class FilesIndex(val songs: List<Song>, val artists: List<FilesGroup>, val albums: List<FilesGroup>, val folders: List<FilesGroup>) {
    fun of(tab: FilesTab) = when (tab) {
        FilesTab.SONGS -> emptyList()
        FilesTab.ARTISTS -> artists
        FilesTab.ALBUMS -> albums
        FilesTab.FOLDERS -> folders
    }

    fun count(tab: FilesTab) = if (tab == FilesTab.SONGS) songs.size else of(tab).size
}

internal fun filesIndex(songs: List<Song>, query: String, sort: DesktopLibrarySort, order: TableOrder? = null): FilesIndex {
    val wanted = query.trim()
    val found = songs.filter { song ->
        // The path too, so a folder or file name finds its songs.
        wanted.isEmpty() || song.title.contains(wanted, true) || song.artist.contains(wanted, true) ||
            song.albumName.orEmpty().contains(wanted, true) || song.localPath.orEmpty().contains(wanted, true)
    }
    val shown = order?.of(found) ?: found.sortedForDesktopLibrary(sort)
    fun groups(name: (Song) -> String?) = shown.filter { name(it) != null }.groupBy { name(it)!! }
        .map { (key, list) -> FilesGroup(key, list) }.sortedBy { it.name.lowercase() }
    return FilesIndex(
        shown,
        groups { it.artist.ifBlank { DesktopStrings["d_unknown_artist", "Unknown artist"] } },
        shown.groupedByLocalAlbum().map { FilesGroup(it.key, if (order != null) it.value else it.value.sortedForDesktopLibrary(DesktopLibrarySort.TRACK_NUMBER)) },
        groups { song -> song.localFolder()?.let(::folderDisplayName) },
    )
}

/** The index worked out away from the drawing thread: a library can hold tens of thousands of files. */
@Composable
private fun rememberIndex(songs: List<Song>, view: FilesView): FilesIndex? {
    val sort = view.sort
    val query = view.query
    val order = view.table.order.takeIf { view.layout == FilesLayout.TABLE }
    return produceState<FilesIndex?>(if (songs.size <= SMALL) filesIndex(songs, query, sort, order) else view.lastIndex, songs, query, sort, order) {
        value = (if (songs.size <= SMALL) filesIndex(songs, query, sort, order) else withContext(Dispatchers.Default) { filesIndex(songs, query, sort, order) }).also { view.lastIndex = it }
    }.value
}

private const val SMALL = 300

/** Tabs with their counts, search, order and view: the same row over both pages of files. */
@Composable
private fun FilesBar(view: FilesView, index: FilesIndex?, width: Dp, filter: @Composable () -> Unit = {}) {
    val tokens = LocalBrioTokens.current
    val narrow = width < 900.dp
    val tabs: @Composable () -> Unit = {
        BrioTabs(
            FilesTab.entries.map { tab -> DesktopStrings[tab.key, tab.label] + (index?.let { "  %,d".format(it.count(tab)) } ?: "") },
            view.tab.ordinal,
            { view.choose(FilesTab.entries[it]) },
        )
    }
    val tools: @Composable RowScope.() -> Unit = {
        BrioSearchField(view.query, { view.query = it }, DesktopStrings["d_search_your_music", "Search your music"], if (narrow) Modifier.weight(1f) else Modifier.width(240.dp))
        filter()
        if (view.tab == FilesTab.SONGS || view.opened != null) {
            BrioIconButton(Icons.Rounded.Checklist, DesktopStrings["d_select", "Select"], view.selection::toggleMode, active = view.selection.on)
        }
        // A table is ordered by its headings.
        if (view.layout != FilesLayout.TABLE) BrioDropdown(view.sort.menuLabel(), brioChoices(DesktopLibrarySort.entries, view.sort, DesktopLibrarySort::menuLabel, view::sortBy), icon = Icons.AutoMirrored.Rounded.Sort)
        ViewMenu(view)
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = tokens.gutter).padding(bottom = 10.dp), Arrangement.spacedBy(10.dp)) {
        if (narrow) {
            tabs()
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically, tools)
        } else {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                tabs()
                Spacer(Modifier.weight(1f))
                tools()
            }
        }
    }
}

@Composable
private fun ViewMenu(view: FilesView) {
    var open by remember { mutableStateOf(false) }
    Box {
        BrioIconButton(view.layout.icon, DesktopStrings["d_view", "View"], { open = true }, active = open)
        BrioMenu(
            open, { open = false },
            listOf(
                BrioMenuEntry.Header(DesktopStrings["d_view", "View"]),
                BrioMenuEntry.Item(DesktopStrings["d_view_list", "List"], FilesLayout.LIST.icon, selected = view.layout == FilesLayout.LIST) { view.show(FilesLayout.LIST) },
                BrioMenuEntry.Item(DesktopStrings["d_view_grid", "Grid"], FilesLayout.GRID.icon, selected = view.grid) { view.show(FilesLayout.GRID) },
                BrioMenuEntry.Item(DesktopStrings["d_view_table", "Table"], FilesLayout.TABLE.icon, selected = view.layout == FilesLayout.TABLE, about = DesktopStrings["d_view_table_about", "Choose the columns, sort by any of them"]) { view.show(FilesLayout.TABLE) },
                BrioMenuEntry.Divider,
                BrioMenuEntry.Header(DesktopStrings["d_row_height", "Row height"]),
                BrioMenuEntry.Item(DesktopStrings["d_comfortable", "Comfortable"], selected = !view.compact, enabled = !view.grid) { view.makeCompact(false) },
                BrioMenuEntry.Item(DesktopStrings["d_compact", "Compact"], selected = view.compact, enabled = !view.grid) { view.makeCompact(true) },
            ),
            alignEnd = true,
        )
    }
}

private val FilesLayout.icon get() = when (this) {
    FilesLayout.LIST -> BitChordIcons.ListView
    FilesLayout.GRID -> BitChordIcons.GridView
    FilesLayout.TABLE -> Icons.Rounded.TableRows
}

/** The songs now listed: all of them, or those of the artist, album or folder that is open. */
private fun FilesIndex.listed(view: FilesView): List<Song> = view.opened?.let { name -> of(view.tab).firstOrNull { it.name == name } }?.songs ?: songs

/** The foot of the page as it is now: with no song there is no player bar over it to keep clear of. In a small window the page bar is always there. */
@Composable
private fun foot(bottom: Dp): Dp = if (LocalNowPlaying.current == null && bottom == PLAYER_BAR_HEIGHT + 32.dp) 8.dp else bottom

/** Room under the list for the bar over it, so the last songs can still be reached. */
private val PICKING = 128.dp

/** Picking over a list of files: its keys, and the bar with what is picked while any is. */
@Composable
private fun BoxScope.Picking(view: FilesView, all: List<Song>, index: FilesIndex?, bottom: Dp, batch: BatchActions, more: @Composable RowScope.(List<Song>) -> Unit = {}) {
    val selection = view.selection
    val listed = index?.listed(view).orEmpty()
    // Only what is listed is acted on: a song a search hides is not played, copied or removed unseen.
    val chosen = remember(listed, selection.ids) { if (selection.ids.isEmpty()) emptyList() else listed.filter { it.videoId in selection.ids } }
    SelectionKeys(selection, remember(listed) { { if (view.tab == FilesTab.SONGS || view.opened != null) listed.map(Song::videoId) else emptyList() } })
    LaunchedEffect(all) { withContext(Dispatchers.Default) { all.mapTo(HashSet(all.size * 2)) { it.videoId } }.let(selection::keep) }
    val done = batch.run { BatchActions({ onPlay(it); selection.close() }, { onQueue(it); selection.close() }, onPlaylist, onSend) }
    AnimatedVisibility(
        selection.on, Modifier.align(Alignment.BottomCenter).padding(horizontal = 24.dp).padding(bottom = foot(bottom) + 12.dp),
        enter = fadeIn(brioSpec(BrioMotion.NOTICE)), exit = fadeOut(brioSpec(BrioMotion.MENU_OUT)),
    ) {
        SelectionBar(chosen, selection.ids.size - chosen.distinctBy { it.videoId }.size, done, { selection.all(listed.map(Song::videoId)) }, selection::close) { more(chosen) }
    }
}

/** The tab's own content: songs in rows or cards, or the groups, or one group opened. */
private fun LazyListScope.filesContent(
    index: FilesIndex,
    view: FilesView,
    width: Dp,
    gutter: Dp,
    actionsFor: (List<Song>) -> TrackActions,
    /** Ctrl and Shift as they are held at a click. */
    held: () -> PointerKeyboardModifiers,
    matcher: (Song) -> Boolean,
    missing: Set<String> = emptySet(),
    onSend: ((List<Song>) -> Unit)? = null,
) {
    val group = view.opened?.let { name -> index.of(view.tab).firstOrNull { it.name == name } }
    if (view.tab == FilesTab.SONGS || group != null) {
        val songs = group?.songs ?: index.songs
        if (group != null) item("group") {
            Row(Modifier.fillMaxWidth().padding(horizontal = gutter - 8.dp).padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                BrioIconButton(Icons.AutoMirrored.Rounded.ArrowBack, DesktopStrings["back", "Back"], { view.open(null) })
                Spacer(Modifier.width(8.dp))
                Text(group.name, Modifier.weight(1f, fill = false), color = LocalBrioTokens.current.text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("   " + songCount(songs.size), Modifier.weight(1f), color = LocalBrioTokens.current.textDim, style = MaterialTheme.typography.bodyMedium)
                onSend?.let { send ->
                    BrioButton(DesktopStrings["d_send_to_device", "Send to device…"], { send(songs) }, icon = Icons.Rounded.SaveAlt)
                    Spacer(Modifier.width(8.dp))
                }
                MetadataStudioHost.studio?.let { studio ->
                    BrioButton(DesktopStrings["md_repair", "Repair Metadata & Artwork"], { studio.showSongs(songs, group.name, repair = true) }, icon = Icons.Rounded.AutoFixHigh)
                    Spacer(Modifier.width(8.dp))
                    BrioButton(DesktopStrings["md_edit_menu", "Edit details…"], { studio.showSongs(songs, group.name) })
                    Spacer(Modifier.width(8.dp))
                }
            }
        }
        val selection = view.selection
        val usual = actionsFor(songs)
        val actions = usual.playing { song ->
            val keys = held()
            if (!selection.click(song.videoId, keys.isCtrlPressed || keys.isMetaPressed, keys.isShiftPressed) { songs.map(Song::videoId) }) usual.onPlay(song)
        }
        fun ticked(song: Song) = if (selection.on) song.videoId in selection.ids else null
        val keys = uniqueKeys(songs) { it.videoId }
        if (view.grid) {
            val columns = columnsFor(width, 156.dp, 6.dp, 2..9)
            val rows = songs.chunked(columns)
            items(rows.size, { "cards:$it" }, { "cards" }) { row ->
                CardRow(columns, 6.dp, inset = 8.dp) { at, modifier ->
                    val song = rows[row].getOrNull(at)
                    if (song != null) CoverCard(song.title, song.artist, song.thumbnailUrl, { actions.onPlay(song) }, modifier.then(if (ticked(song) == true) Modifier.border(2.dp, LocalBrioTokens.current.accent, LocalBrioTokens.current.shapeLarge) else Modifier), { actions.onMenu(song) }, plays = true, playing = matcher(song))
                    else Spacer(modifier)
                }
            }
            return
        }
        if (view.layout == FilesLayout.TABLE) {
            stickyHeader("columns") { TableHeader(view.table, Modifier.padding(horizontal = gutter - 10.dp)) }
            itemsIndexed(songs, { at, _ -> keys[at] }, { _, _ -> "table" }) { at, song ->
                TableRow(song, at + 1, view.table, actions, matcher(song), Modifier.padding(horizontal = gutter - 10.dp), ticked(song), song.videoId in missing, view.compact)
            }
            return
        }
        val columns = trackColumns(width, setOf(TrackColumn.ARTIST, TrackColumn.ALBUM, TrackColumn.QUALITY, TrackColumn.SIZE, TrackColumn.DURATION))
        item("columns") { TrackHeader(columns, actions, numbered = true, modifier = Modifier.padding(horizontal = gutter - 10.dp), compact = view.compact) }
        // An album opened here runs in its own order, a disc after another.
        val discs = view.tab == FilesTab.ALBUMS && songs.any { it.disc() > 1 }
        itemsIndexed(songs, { at, _ -> keys[at] }, { _, _ -> "song" }) { at, song ->
            Column {
            if (discs && (at == 0 || songs[at - 1].disc() != song.disc())) DiscHead(song.disc())
            TrackRow(
                song, columns, actions, matcher(song), Modifier.padding(horizontal = gutter - 10.dp),
                number = if (discs) (song.trackNumber ?: 0) % 1000 else at + 1,
                compact = view.compact,
                selected = ticked(song),
                dimmed = song.videoId in missing,
            )
            }
        }
        return
    }
    val groups = index.of(view.tab)
    val columns = columnsFor(width, if (view.tab == FilesTab.FOLDERS) 260.dp else 156.dp, 6.dp, 1..9)
    val rows = groups.chunked(columns)
    items(rows.size, { "${view.tab}:$it" }, { "groups" }) { row ->
        CardRow(columns, 6.dp, inset = if (view.tab == FilesTab.FOLDERS) 0.dp else 8.dp) { at, modifier ->
            val one = rows[row].getOrNull(at)
            when {
                one == null -> Spacer(modifier)
                view.tab == FilesTab.FOLDERS -> FolderCard(one, modifier) { view.open(one.name) }
                else -> CoverCard(one.name, songCount(one.songs.size), one.cover, { view.open(one.name) }, modifier, round = view.tab == FilesTab.ARTISTS)
            }
        }
    }
}

@Composable
private fun FolderCard(group: FilesGroup, modifier: Modifier, onClick: () -> Unit) {
    val tokens = LocalBrioTokens.current
    Row(
        modifier.height(64.dp).brioClick(tokens.shape, pressScale = 0.985f, onClick = onClick).background(tokens.tile).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Folder, null, tint = tokens.textDim, modifier = Modifier.size(24.dp))
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            // The folder's own name first; where it is goes underneath.
            Text(group.name.substringAfterLast('\\').substringAfterLast('/'), color = tokens.text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${songCount(group.songs.size)} · ${group.name}", color = tokens.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

// ── Downloads ───────────────────────────────────────────────────────────────

/** What the saved files say about themselves, and which are no longer where they were. */
@Immutable
internal class DownloadFiles(val songs: List<Song>, val missing: Set<String>, val freeBytes: Long?)

internal fun readDownloads(records: List<Song>, folder: Path): DownloadFiles = DownloadFiles(
    records.map { runCatching { DesktopLocalMusic.described(it) }.getOrDefault(it) },
    records.filterNot(DesktopDownloadManager::isSaved).mapTo(HashSet()) { it.videoId },
    runCatching { Files.getFileStore(generateSequence(folder) { it.parent }.first(Files::exists)).usableSpace }.getOrNull(),
)

@Immutable
internal class RefinedDownloadsArgs(
    val files: DownloadFiles?,
    val queue: List<DesktopDownloadItem>,
    val folder: Path,
    val view: FilesView,
    val bottom: Dp,
    val matcher: (Song) -> Boolean,
    val onPlay: (List<Song>, Song) -> Unit,
    val onMenu: (Song) -> Unit,
    val likedIds: Set<String>,
    val onToggleLike: (Song) -> Unit,
    val onRemove: (List<Song>) -> Unit,
    val onOpenFolder: () -> Unit,
    val onChangeFolder: () -> Unit,
    /** Null while downloads already go to the usual place. */
    val onRestoreFolder: (() -> Unit)?,
    val onFindFiles: () -> Unit,
    /** Whole playlists and albums under way, and the songs that arrived last. */
    val batches: List<DownloadBatch> = emptyList(),
    val arrived: List<DownloadArrival> = emptyList(),
    val work: DownloadWork? = null,
    val batch: BatchActions = BatchActions(),
)

private const val MISSING = "missing"

@Composable
internal fun RefinedDownloads(args: RefinedDownloadsArgs) {
    val tokens = LocalBrioTokens.current
    val view = args.view
    val missing = args.files?.missing.orEmpty()
    val all = args.files?.songs.orEmpty()
    val formats = remember(all) { all.mapNotNull { it.localFormat }.distinct().sorted() }
    // Only a choice still on offer counts, or a list with one kind of file left could never be unfiltered.
    val filter = view.state?.takeIf { if (it == MISSING) missing.isNotEmpty() else formats.size + (if (missing.isEmpty()) 0 else 1) > 1 && it in formats }
    val songs = remember(all, filter, missing) {
        when (filter) {
            null -> all
            MISSING -> all.filter { it.videoId in missing }
            else -> all.filter { it.localFormat == filter }
        }
    }
    val index = rememberIndex(songs, view)
    var removing by remember { mutableStateOf<List<Song>?>(null) }
    val window = LocalWindowInfo.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth - tokens.gutter * 2
        BrowseList(view.list, args.bottom + if (view.selection.on) PICKING else 0.dp) {
            item("heading") {
                PageHeading(DesktopStrings["downloads", "Downloads"], subtitle = downloadsLine(args.files)) {
                    MetadataStudioHost.studio?.let { studio ->
                        BrioButton(DesktopStrings["md_title", "Metadata Studio"], studio::showDownloads, icon = Icons.Rounded.AutoFixHigh)
                        Spacer(Modifier.width(8.dp))
                    }
                    BrioButton(DesktopStrings["d_open_folder", "Open folder"], args.onOpenFolder, icon = Icons.Rounded.FolderOpen)
                    Spacer(Modifier.width(8.dp))
                    LocationMenu(args)
                }
            }
            downloadLists(args.batches, args.arrived)
            if (args.queue.isNotEmpty()) queue(args.queue)
            args.work?.let { work -> item("saved-lists") { SavedLists(work) } }
            if (args.files == null) {
                items(6) { RowSkeleton() }
                return@BrowseList
            }
            if (all.isEmpty()) {
                if (args.queue.isEmpty() && args.batches.isEmpty()) item("empty") {
                    BrioMessage(BitChordIcons.Download, DesktopStrings["d_no_downloads", "No downloads"], DesktopStrings["d_downloaded_songs_will_appear_here", "Downloaded songs will appear here."])
                }
                return@BrowseList
            }
            item("bar") {
                FilesBar(view, index, width) {
                    val name: (String?) -> String = {
                        when (it) {
                            null -> DesktopStrings["d_all_downloads", "All downloads"]
                            MISSING -> DesktopStrings["d_missing_files", "Missing files"]
                            else -> it
                        }
                    }
                    if (formats.size > 1 || missing.isNotEmpty()) {
                        BrioDropdown(name(filter), brioChoices(listOf(null) + formats + listOfNotNull(MISSING.takeIf { missing.isNotEmpty() }), filter, name) { view.state = it })
                    }
                }
            }
            if (index == null) items(6) { RowSkeleton() }
            else if (index.songs.isEmpty()) item("no-match") { BrioMessage(BitChordIcons.Search, DesktopStrings["d_no_matches", "Nothing here matches that"]) }
            else filesContent(index, view, width, tokens.gutter, { list ->
                TrackActions(
                    onPlay = { song ->
                        when {
                            song.videoId in missing -> BrioNotices.say(DesktopStrings["d_file_gone", "This file is no longer in its folder. Download it again, or remove it from the list."], Icons.Rounded.ErrorOutline)
                            else -> args.onPlay(list, song)
                        }
                    },
                    onMenu = args.onMenu,
                    likedIds = args.likedIds,
                    onToggleLike = args.onToggleLike,
                )
            }, { window.keyboardModifiers }, args.matcher, missing)
        }
        Picking(view, all, index, args.bottom, args.batch) { chosen ->
            BrioButton(DesktopStrings["md_repair_short", "Repair"], { MetadataStudioHost.studio?.showSongs(chosen, DesktopStrings["downloads", "Downloads"], repair = true) }, icon = Icons.Rounded.AutoFixHigh, enabled = chosen.isNotEmpty())
            BrioButton(DesktopStrings["d_remove", "Remove"], { removing = chosen }, icon = Icons.Rounded.DeleteOutline, enabled = chosen.isNotEmpty())
        }
        if (view.layout == FilesLayout.TABLE) TableAcross(view.table, Modifier.align(Alignment.BottomCenter).padding(horizontal = tokens.gutter).padding(bottom = foot(args.bottom)))
    }
    removing?.let { chosen ->
        BrioConfirm(
            if (chosen.size == 1) DesktopStrings["d_remove_download_one", "Remove this download?"] else DesktopStrings["d_remove_downloads", "Remove %d downloads?"].format(chosen.size),
            DesktopStrings["d_remove_downloads_detail", "The downloaded files are deleted from this computer. You can download them again."],
            DesktopStrings["d_remove", "Remove"],
            { args.onRemove(chosen); view.selection.close() },
            { removing = null },
        )
    }
}

private fun downloadsLine(files: DownloadFiles?): String {
    if (files == null) return DesktopStrings["d_available_offline", "Available offline"]
    val used = files.songs.sumOf { it.localFileSizeBytes ?: 0L }
    return listOfNotNull(
        songCount(files.songs.size),
        sizeText(used).takeIf(String::isNotEmpty),
        files.freeBytes?.let { DesktopStrings["d_free_space", "%s free on this drive"].format(sizeText(it)) },
    ).joinToString(" · ")
}

@Composable
private fun LocationMenu(args: RefinedDownloadsArgs) {
    BrioDropdown(
        DesktopStrings["d_location", "Location"],
        listOf(
            BrioMenuEntry.Header(args.folder.toString()),
            BrioMenuEntry.Item(DesktopStrings["d_change_location", "Change location…"], Icons.Rounded.DriveFileMove, onClick = args.onChangeFolder),
            BrioMenuEntry.Item(DesktopStrings["d_restore_location", "Use the usual folder"], Icons.Rounded.Restore, enabled = args.onRestoreFolder != null) { args.onRestoreFolder?.invoke() },
            BrioMenuEntry.Divider,
            BrioMenuEntry.Item(DesktopStrings["d_find_files", "Look for songs in this folder"], Icons.Rounded.Refresh, onClick = args.onFindFiles),
        ),
    )
}

private fun LazyListScope.queue(items: List<DesktopDownloadItem>) {
    item("queue") {
        val waiting = items.count { it.state is DesktopDownloadState.Queued || it.state is DesktopDownloadState.Running }
        SectionHead(DesktopStrings["d_downloading", "Downloading"] + "  ${items.size}") {
            if (waiting > 0) QuietAction(DesktopStrings["d_pause_all", "Pause all"]) { DesktopDownloadQueue.pauseAll() }
            if (waiting < items.size) QuietAction(DesktopStrings["d_resume_all", "Resume all"]) { DesktopDownloadQueue.retryAll() }
            QuietAction(DesktopStrings["d_cancel_all", "Cancel all"], DesktopDownloadQueue::cancelAll)
        }
    }
    items(items, { "queue:${it.song.videoId}" }, { "queue" }) { QueueRow(it, Modifier.animateItem()) }
    item("queue-gap") { Spacer(Modifier.height(18.dp)) }
}

@Composable
private fun QueueRow(item: DesktopDownloadItem, modifier: Modifier) {
    val tokens = LocalBrioTokens.current
    val id = item.song.videoId
    val state = item.state
    Row(
        modifier.fillMaxWidth().padding(horizontal = tokens.gutter - 10.dp).height(60.dp).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BrioCover(item.song.thumbnailUrl, Modifier.size(42.dp).clip(tokens.shape), px = 96)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(item.song.title, Modifier.weight(1f, fill = false), color = tokens.text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("  ${item.song.artist}", Modifier.weight(1f, fill = false), color = tokens.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(
                    when (state) {
                        is DesktopDownloadState.Queued -> DesktopStrings["d_waiting", "Waiting"]
                        is DesktopDownloadState.Running -> DesktopStrings[state.step.key, state.step.label] + if (state.fraction > 0f) "  ${(state.fraction * 100).toInt()}%" else ""
                        is DesktopDownloadState.Paused -> if (state.fraction > 0f) DesktopStrings["d_paused_at", "Paused at %d%%"].format((state.fraction * 100).toInt()) else DesktopStrings["d_paused", "Paused"]
                        is DesktopDownloadState.Failed -> state.reason
                    },
                    color = if (state is DesktopDownloadState.Failed) tokens.danger else tokens.textDim,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(7.dp))
            when (state) {
                is DesktopDownloadState.Running -> BrioProgress(state.fraction.takeIf { it > 0f }, Modifier.fillMaxWidth())
                is DesktopDownloadState.Paused -> BrioProgress(state.fraction, Modifier.fillMaxWidth().alpha(0.5f))
                else -> BrioProgress(0f, Modifier.fillMaxWidth())
            }
        }
        when (state) {
            is DesktopDownloadState.Queued, is DesktopDownloadState.Running ->
                RowIcon(Icons.Rounded.Pause, DesktopStrings["pause", "Pause"], { DesktopDownloadQueue.pause(id) })
            else -> RowIcon(if (state is DesktopDownloadState.Failed) Icons.Rounded.Refresh else BitChordIcons.Play, DesktopStrings["d_resume", "Resume"], { DesktopDownloadQueue.retry(id) })
        }
        RowIcon(Icons.Rounded.Close, DesktopStrings["cancel", "Cancel"], { DesktopDownloadQueue.cancel(id) })
    }
}

// ── Local Music ─────────────────────────────────────────────────────────────

@Immutable
internal class RefinedLocalArgs(
    val songs: List<Song>,
    val folders: List<Path>,
    val unavailable: List<Path>,
    /** Files read out of files found while a scan runs; null when none is running. */
    val progress: Pair<Int, Int>?,
    /** Covers looked up out of those missing, while that runs. */
    val covers: Pair<Int, Int>?,
    val skipped: List<DesktopLocalMusic.Skipped>,
    val view: FilesView,
    val bottom: Dp,
    val matcher: (Song) -> Boolean,
    val onPlay: (List<Song>, Song) -> Unit,
    val onMenu: (Song) -> Unit,
    val likedIds: Set<String>,
    val onToggleLike: (Song) -> Unit,
    val onAddFolder: () -> Unit,
    val onManage: () -> Unit,
    val onRescan: (full: Boolean) -> Unit,
    val onStopScan: () -> Unit,
    val onFindCovers: () -> Unit,
    val batch: BatchActions = BatchActions(),
)

@Composable
internal fun RefinedLocalMusic(args: RefinedLocalArgs) {
    val tokens = LocalBrioTokens.current
    val view = args.view
    val index = rememberIndex(args.songs, view)
    val window = LocalWindowInfo.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth - tokens.gutter * 2
        BrowseList(view.list, args.bottom + if (view.selection.on) PICKING else 0.dp) {
            item("heading") {
                PageHeading(
                    DesktopStrings["local_music", "Local Music"],
                    subtitle = if (index == null || args.songs.isEmpty()) DesktopStrings["d_audio_files_on_this_computer", "Audio files on this computer"]
                    else "${songCount(index.songs.size)} · ${counted(index.artists.size, "artist")} · ${counted(index.albums.size, "album")} · ${counted(index.folders.size, "folder")}",
                ) {
                    BrioButton(DesktopStrings["d_add_folder", "Add folder"], args.onAddFolder, icon = Icons.Rounded.CreateNewFolder, primary = true)
                    Spacer(Modifier.width(8.dp))
                    MetadataStudioHost.studio?.let { studio ->
                        BrioButton(DesktopStrings["md_title", "Metadata Studio"], studio::showLibrary, icon = Icons.Rounded.AutoFixHigh)
                        Spacer(Modifier.width(8.dp))
                    }
                    ScanMenu(args)
                }
            }
            item("scan") { ScanLine(args) }
            item("drop") { DropPanel(args) }
            if (args.songs.isEmpty()) {
                if (args.progress == null) item("empty") {
                    BrioMessage(BitChordIcons.MusicNote, DesktopStrings["d_no_local_music", "No music found yet"], DesktopStrings["d_no_local_music_detail", "Add the folder your music is in. Brio never moves your files, and changes their tags only when you ask it to."])
                } else items(6) { RowSkeleton() }
                return@BrowseList
            }
            item("bar") { FilesBar(view, index, width) }
            if (index == null) items(6) { RowSkeleton() }
            else if (index.songs.isEmpty()) item("no-match") { BrioMessage(BitChordIcons.Search, DesktopStrings["d_no_matches", "Nothing here matches that"]) }
            else filesContent(index, view, width, tokens.gutter, { list ->
                TrackActions({ args.onPlay(list, it) }, args.onMenu, args.likedIds, args.onToggleLike)
            }, { window.keyboardModifiers }, args.matcher, onSend = args.batch.onSend)
        }
        Picking(view, args.songs, index, args.bottom, args.batch) { chosen ->
            BrioButton(DesktopStrings["md_repair_short", "Repair"], { MetadataStudioHost.studio?.showSongs(chosen, DesktopStrings["local_music", "Local Music"], repair = true) }, icon = Icons.Rounded.AutoFixHigh, enabled = chosen.isNotEmpty())
        }
        if (view.layout == FilesLayout.TABLE) TableAcross(view.table, Modifier.align(Alignment.BottomCenter).padding(horizontal = tokens.gutter).padding(bottom = foot(args.bottom)))
    }
}

private fun counted(count: Int, one: String) = if (count == 1) "1 $one" else "%,d ${one}s".format(count)

@Composable
private fun ScanMenu(args: RefinedLocalArgs) {
    val idle = args.progress == null
    BrioDropdown(
        DesktopStrings["d_scan", "Scan"],
        listOf(
            BrioMenuEntry.Item(DesktopStrings["d_rescan_new", "Look for new and changed files"], Icons.Rounded.Refresh, enabled = idle) { args.onRescan(false) },
            BrioMenuEntry.Item(DesktopStrings["d_full_scan_all", "Read every file again"], Icons.Rounded.Sync, enabled = idle) { args.onRescan(true) },
            BrioMenuEntry.Item(DesktopStrings["d_find_covers", "Find missing covers online"], Icons.Rounded.ImageSearch, enabled = idle && args.covers == null, onClick = args.onFindCovers),
            BrioMenuEntry.Divider,
            BrioMenuEntry.Item(DesktopStrings["d_manage_folders", "Manage folders…"], Icons.Rounded.Folder, onClick = args.onManage),
        ),
        icon = Icons.Rounded.Refresh,
    )
}

/** How far a scan has got, or what the last one could not read; nothing when there is nothing to say. */
@Composable
private fun ScanLine(args: RefinedLocalArgs) {
    val tokens = LocalBrioTokens.current
    val running = args.progress ?: args.covers
    Column(Modifier.fillMaxWidth().padding(horizontal = tokens.gutter).animateContentSize(brioSpec(BrioMotion.TAB))) {
        if (running != null) {
            val (done, total) = running
            Row(verticalAlignment = Alignment.CenterVertically) { Text(
                when {
                    args.progress == null -> DesktopStrings["d_covers_progress", "Looking for covers… %1\$d of %2\$d"].format(done, total)
                    total > 0 -> DesktopStrings["d_scanning_progress", "Scanning… %1\$d of %2\$d"].format(done, total)
                    else -> DesktopStrings["d_scanning", "Looking for music…"]
                },
                Modifier.weight(1f), color = tokens.textDim, style = MaterialTheme.typography.bodySmall,
            )
                if (args.progress != null) QuietAction(DesktopStrings["d_stop_scan", "Stop"], args.onStopScan)
            }
            Spacer(Modifier.height(6.dp))
            BrioProgress(if (total > 0) done.toFloat() / total else null, Modifier.fillMaxWidth())
            Spacer(Modifier.height(12.dp))
            return@Column
        }
        args.unavailable.forEach { folder ->
            Row(Modifier.padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.CloudOff, null, tint = tokens.textDim, modifier = Modifier.size(16.dp))
                Text("  " + DesktopStrings["d_folder_unavailable", "%s is not connected. Its songs come back when it is."].format(folder), color = tokens.textDim, style = MaterialTheme.typography.bodySmall)
            }
        }
        if (args.skipped.isNotEmpty()) {
            val view = args.view
            Row(Modifier.offset(x = (-10).dp)) { QuietAction(DesktopStrings["d_scan_unreadable", "%d could not be read"].format(args.skipped.size)) { view.showSkipped = !view.showSkipped } }
            if (view.showSkipped) args.skipped.take(MOST_SKIPPED).forEach {
                Text("${it.path} — ${it.reason}", Modifier.padding(horizontal = 10.dp, vertical = 2.dp), color = tokens.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

private const val MOST_SKIPPED = 50

/** The dashed place that says folders can be dropped here; the whole page takes them. */
@Composable
private fun DropPanel(args: RefinedLocalArgs) {
    val tokens = LocalBrioTokens.current
    val open = args.view.dropOpen
    val turn by animateFloatAsState(if (open) 180f else 0f, brioSpec(BrioMotion.TAB), label = "drop")
    Column(Modifier.fillMaxWidth().padding(horizontal = tokens.gutter).padding(bottom = 14.dp).dashed(tokens).animateContentSize(brioSpec(BrioMotion.TAB))) {
        Row(
            Modifier.fillMaxWidth().height(46.dp).brioClick(tokens.shapeLarge, pressScale = 0.995f) { args.view.openDrop(!open) }.padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.FileDownload, null, tint = tokens.textDim, modifier = Modifier.size(19.dp))
            Text(DesktopStrings["d_drop_here", "Drop music folders here"], Modifier.weight(1f).padding(start = 12.dp), color = tokens.textSoft, style = MaterialTheme.typography.bodyMedium)
            Icon(Icons.Rounded.ExpandMore, null, tint = tokens.textDim, modifier = Modifier.size(20.dp).graphicsLayer { rotationZ = turn })
        }
        if (open) Row(Modifier.fillMaxWidth().padding(start = 47.dp, end = 16.dp, bottom = 14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Text(
                DesktopStrings["d_drop_detail", "Folders inside them are included. Your files stay where they are; their tags change only when you ask."],
                Modifier.weight(1f), color = tokens.textDim, style = MaterialTheme.typography.bodySmall,
            )
            BrioButton(DesktopStrings["d_manage_folders", "Manage folders…"], args.onManage, icon = Icons.Rounded.Folder)
        }
    }
}

private fun Modifier.dashed(tokens: BrioTokens) = drawBehind {
    val line = 1.dp.toPx()
    val radius = CornerRadius(tokens.radiusLarge.toPx())
    drawRoundRect(tokens.raised.copy(alpha = 0.22f), cornerRadius = radius)
    drawRoundRect(tokens.textDim.copy(alpha = 0.45f), cornerRadius = radius, style = Stroke(line, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))))
}

/** A long path as its drive and its last two names, which tell folders apart. */
internal fun shortPath(folder: Path): String = folder.toString().takeIf { it.length <= 56 || folder.nameCount <= 2 }
    ?: "${folder.root ?: ""}…${java.io.File.separator}${folder.subpath(folder.nameCount - 2, folder.nameCount)}"

/** Where Local Music looks, one row a folder. */
@Composable
internal fun ManageFoldersDialog(
    folders: List<Path>,
    unavailable: List<Path>,
    songs: List<Song>,
    /** True while these are the usual two, because none has been added. */
    usual: Boolean,
    scanning: Boolean,
    onAdd: () -> Unit,
    onOpen: (Path) -> Unit,
    onRemove: (Path) -> Unit,
    /** One folder, or all of them for null. */
    onRescan: (Path?) -> Unit,
    onDismiss: () -> Unit,
) {
    val tokens = LocalBrioTokens.current
    // Off the drawing thread: every song's path is compared with every folder.
    val counts by produceState(emptyMap<Path, Int>(), folders, songs) {
        value = withContext(Dispatchers.Default) { folders.associateWith { folder -> songs.count { with(DesktopLocalMusic) { it.isUnder(folder) } } } }
    }
    BrioDialog(
        DesktopStrings["d_manage_music_folders", "Manage music folders"],
        onDismiss,
        640.dp,
        if (usual) DesktopStrings["d_usual_folders", "Your Music and Downloads folders, until you choose your own"] else DesktopStrings["d_folders_line", "Folders inside these are included"],
        buttons = { close ->
            BrioButton(DesktopStrings["d_add_folder", "Add folder"], onAdd, icon = Icons.Rounded.CreateNewFolder)
            BrioButton(DesktopStrings["d_rescan_all", "Rescan all"], { onRescan(null) }, icon = Icons.Rounded.Refresh, enabled = !scanning)
            Spacer(Modifier.weight(1f))
            BrioButton(DesktopStrings["done", "Done"], close, primary = true)
        },
    ) {
        Column(Modifier.fillMaxWidth().heightIn(max = 360.dp).brioVerticalScroll().padding(horizontal = 24.dp), Arrangement.spacedBy(8.dp)) {
            folders.forEach { folder ->
                val here = folder !in unavailable
                Row(
                    Modifier.fillMaxWidth().height(64.dp).clip(tokens.shapeLarge).background(tokens.tile).padding(start = 16.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Folder, null, tint = if (here) tokens.textSoft else tokens.textDim.copy(alpha = 0.5f), modifier = Modifier.size(24.dp))
                    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                        Text(shortPath(folder), color = tokens.text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            songCount(counts[folder] ?: 0) + " · " + if (here) DesktopStrings["d_available", "Available"] else DesktopStrings["d_unavailable", "Not connected"],
                            color = tokens.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 1,
                        )
                    }
                    BrioIconButton(Icons.Rounded.Refresh, DesktopStrings["d_rescan_folder", "Rescan this folder"], { onRescan(folder) }, enabled = here && !scanning)
                    BrioIconButton(Icons.Rounded.FolderOpen, DesktopStrings["d_open_folder", "Open folder"], { onOpen(folder) }, enabled = here)
                    BrioIconButton(Icons.Rounded.Close, DesktopStrings["d_stop_looking", "Stop looking here (files are kept)"], { onRemove(folder) })
                }
            }
        }
    }
}
