package com.music.bitchord.desktop.refined

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.durationMillis
import com.music.bitchord.data.model.isMatchPending
import com.music.bitchord.data.model.isUnresolvedSpotify
import com.music.bitchord.desktop.DesktopCanvasArtwork
import com.music.bitchord.desktop.DesktopCanvasClient
import com.music.bitchord.desktop.DesktopCanvasView
import com.music.bitchord.desktop.DesktopCollection
import com.music.bitchord.desktop.DesktopLibrarySort
import com.music.bitchord.desktop.DesktopStrings
import com.music.bitchord.desktop.menuLabel
import com.music.bitchord.desktop.sortedForDesktopLibrary
import com.music.bitchord.ui.components.ProvideShimmerClock
import com.music.bitchord.ui.components.ShimmerBox
import com.music.bitchord.ui.components.uniqueKeys
import com.music.bitchord.ui.icons.BitChordIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** How an album or playlist page was left: it outlives the page, so Back returns to the same row. */
internal class CollectionView {
    val list = LazyListState()
    var searching by mutableStateOf(false)
    var query by mutableStateOf("")
    /** Null is the list's own order; the saved order is never changed. */
    var sort by mutableStateOf<DesktopLibrarySort?>(null)
}

/** The views of the pages opened lately. */
internal class PageMemory<T>(private val make: () -> T) {
    private val kept = object : LinkedHashMap<String, T>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, T>) = size > 30
    }

    fun of(id: String): T = kept.getOrPut(id, make)
}

/** Rows of [songs] that match, in the order asked for, each with its place in the list itself. */
internal fun shownRows(songs: List<Song>, query: String, sort: DesktopLibrarySort?): List<IndexedValue<Song>> {
    val wanted = query.trim()
    val rows = songs.withIndex().filter { (_, song) ->
        wanted.isEmpty() || song.title.contains(wanted, true) || song.artist.contains(wanted, true) || song.albumName.orEmpty().contains(wanted, true)
    }
    if (sort == null) return rows
    // A song that is there twice keeps both rows: each sorted one takes the next unused original.
    val places = rows.groupBy { it.value }.mapValues { ArrayDeque(it.value) }
    return rows.map { it.value }.sortedForDesktopLibrary(sort).map { places.getValue(it).removeFirst() }
}

private val COUNT = Regex("""([\d][\d,. ]*)\s*(?:songs?|tracks?)""", RegexOption.IGNORE_CASE)
private val YEAR = Regex("""\d{4}""")
private val LENGTH = Regex("""\d{1,2}:\d{2}(:\d{2})?""")
private val KINDS = setOf("album", "single", "ep", "playlist", "artist", "auto playlist")

/** What the page can truthfully say about itself. */
@Immutable
internal class CollectionFacts(val credit: String, val line: String)

internal fun collectionFacts(collection: DesktopCollection): CollectionFacts {
    val songs = collection.songs
    val parts = collection.subtitle.split(" • ", " · ", " | ").map(String::trim).filter(String::isNotEmpty)
    val credit = parts.firstOrNull { it.lowercase() !in KINDS && !it.matches(YEAR) && !it.matches(LENGTH) && COUNT.matchEntire(it) == null }.orEmpty()
    val whole = collection.continuation == null
    val stated = COUNT.find(collection.stats)?.groupValues?.get(1)?.filter(Char::isDigit)?.toIntOrNull()
    val lengths = songs.map { it.durationText.durationMillis() / 1_000L }
    val quality = songs.firstOrNull()?.qualityText().orEmpty().takeIf { first -> whole && first.isNotEmpty() && songs.all { it.qualityText() == first } }
    val line = listOfNotNull(
        parts.firstOrNull { it.matches(YEAR) },
        when {
            whole -> songCount(songs.size).takeIf { songs.isNotEmpty() }
            // The page's own total until every row is in; without one, only that there are more.
            stated != null && stated > songs.size -> songCount(stated)
            else -> "%,d+ songs".format(songs.size)
        },
        // A length only when it covers every song on the list.
        lengthText(lengths.sum()).takeIf { whole && lengths.isNotEmpty() && lengths.all { it > 0 } },
        quality,
    ).joinToString(" · ")
    return CollectionFacts(credit, line)
}

internal fun lengthText(seconds: Long): String {
    val minutes = seconds / 60
    return if (minutes < 60) "${minutes.coerceAtLeast(1)} min" else "${minutes / 60} hr ${minutes % 60} min"
}

/** The disc a row belongs to, for files tagged with one. */
internal fun Song.disc(): Int = (trackNumber ?: 0) / 1000

internal class RefinedCollectionArgs(
    val collection: DesktopCollection,
    val view: CollectionView,
    val bottom: Dp,
    val error: String?,
    val onRetry: () -> Unit,
    val loadingMore: Boolean,
    val onLoadMore: () -> Unit,
    val onRetryMore: () -> Unit,
    /** Likes, downloads and the menu; playing and removing are this page's own. */
    val actions: TrackActions,
    val matcher: (Song) -> Boolean,
    val onPlay: (List<Song>, Int) -> Unit,
    val onShuffle: (List<Song>) -> Unit,
    val onDownloadAll: () -> Unit,
    val onOpenArtist: (String) -> Unit,
    val animatedCanvas: Boolean,
    val onShare: (() -> Unit)?,
    /** The edits only a playlist's owner is offered. */
    val onRename: (() -> Unit)?,
    val onReorder: (() -> Unit)?,
    val onDelete: (() -> Unit)?,
    val onRemove: ((Int, Song) -> Unit)?,
    /** Set when "Download all" also keeps the list's own folder up to date, so it means something with every song here. */
    val foldered: Boolean = false,
    val onOpenFolder: (() -> Unit)? = null,
    val onSend: (() -> Unit)? = null,
)

@Composable
internal fun RefinedCollection(args: RefinedCollectionArgs) {
    val tokens = LocalBrioTokens.current
    val collection = args.collection
    val view = args.view
    val songs = collection.songs
    if (collection.loading) {
        if (args.error != null) FailedMessage(args.error, args.onRetry) else CollectionSkeleton()
        return
    }
    // The whole list is read in, a page after another, so its count, search and order cover all of it.
    LaunchedEffect(collection.browseId, collection.continuation, args.loadingMore, collection.stalled) {
        if (collection.continuation != null && !collection.stalled && !args.loadingMore) args.onLoadMore()
    }
    val album = collection.type == BrowseType.ALBUM
    val rows = remember(songs, view.query, view.sort) { shownRows(songs, view.query, view.sort) }
    val keys = remember(rows) { uniqueKeys(rows) { it.value.setVideoId ?: it.value.videoId } }
    val credit = remember(collection) { collectionFacts(collection).credit }
    val discs = remember(songs) { songs.any { it.disc() > 1 } }
    val actions = remember(args.actions, args.onRemove != null) {
        val given = args.actions
        TrackActions({}, given.onMenu, given.likedIds, given.onToggleLike, given.downloadedIds, given.downloading, given.onDownload, if (args.onRemove != null) ({ _ -> }) else null)
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth - tokens.gutter * 2
        val anyQuality = remember(songs) { songs.any { it.qualityText().isNotEmpty() } }
        val columns = trackColumns(
            width,
            buildSet {
                if (!album) { add(TrackColumn.ARTIST); add(TrackColumn.ALBUM) }
                if (anyQuality) add(TrackColumn.QUALITY)
                add(TrackColumn.DURATION)
            },
        )
        BrowseList(view.list, args.bottom) {
            item("header") { CollectionHeader(args, width) }
            item("search") {
                AnimatedVisibility(
                    view.searching,
                    enter = expandVertically(brioSpec(BrioMotion.TAB)) + fadeIn(brioSpec(BrioMotion.TAB)),
                    exit = shrinkVertically(brioSpec(BrioMotion.MENU_OUT, arriving = false)) + fadeOut(brioSpec(BrioMotion.MENU_OUT, arriving = false)),
                ) {
                    BrioSearchField(view.query, { view.query = it }, DesktopStrings["search_this_list", "Search this list"], Modifier.fillMaxWidth().padding(horizontal = tokens.gutter).padding(bottom = 12.dp))
                }
            }
            if (songs.isEmpty()) {
                item("empty") {
                    BrioMessage(BitChordIcons.MusicNote, DesktopStrings["d_empty_list", "No songs here yet"], if (args.onRename != null) DesktopStrings["d_empty_playlist_detail", "Add songs from any song's menu."] else "")
                }
                return@BrowseList
            }
            if (rows.isEmpty()) {
                item("no-match") { BrioMessage(BitChordIcons.Search, DesktopStrings["d_no_matches", "Nothing here matches that"]) }
                return@BrowseList
            }
            item("columns") { TrackHeader(columns, actions, numbered = true, modifier = Modifier.padding(horizontal = tokens.gutter - 10.dp), cover = !album) }
            itemsIndexed(rows, { at, _ -> keys[at] }, { _, _ -> "song" }) { at, (index, song) ->
                Column {
                    if (discs && view.sort == null && view.query.isBlank() && (at == 0 || rows[at - 1].value.disc() != song.disc())) DiscHead(song.disc())
                    TrackRow(
                        song, columns, actions, args.matcher(song), Modifier.padding(horizontal = tokens.gutter - 10.dp),
                        number = if (discs) (song.trackNumber ?: 0) % 1000 else index + 1,
                        cover = !album,
                        byline = !album || song.artist != credit,
                        dimmed = song.isUnresolvedSpotify,
                        waiting = song.isMatchPending,
                        enabled = !song.isUnresolvedSpotify,
                        // In another order, what plays next is what is shown next.
                        onPlay = { if (view.sort != null) args.onPlay(rows.map { it.value }, at) else args.onPlay(songs, index) },
                        onRemove = args.onRemove?.takeIf { collection.localPlaylist || song.setVideoId != null }?.let { remove -> { remove(index, song) } },
                    )
                }
            }
            if (collection.continuation != null) item("more") {
                Box(Modifier.fillMaxWidth().height(72.dp), contentAlignment = Alignment.Center) {
                    if (collection.stalled) Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(DesktopStrings["d_list_incomplete", "The rest of this list could not be loaded."], color = tokens.textDim, style = MaterialTheme.typography.bodyMedium)
                        QuietAction(DesktopStrings["retry", "Retry"], args.onRetryMore)
                    } else CircularProgressIndicator(Modifier.size(20.dp), color = tokens.accent, strokeWidth = 2.dp)
                }
            }
        }
    }
}

@Composable
internal fun DiscHead(disc: Int) {
    val tokens = LocalBrioTokens.current
    Text(
        DesktopStrings["d_disc", "Disc"] + " ${disc.coerceAtLeast(1)}",
        Modifier.padding(horizontal = tokens.gutter).padding(top = 16.dp, bottom = 6.dp),
        color = tokens.textSoft, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
    )
}

@Composable
private fun CollectionHeader(args: RefinedCollectionArgs, width: Dp) {
    val tokens = LocalBrioTokens.current
    val collection = args.collection
    val view = args.view
    val songs = collection.songs
    val facts = remember(collection) { collectionFacts(collection) }
    val playable = songs.any { !it.isUnresolvedSpotify }
    val art = if (width < 760.dp) 168.dp else 224.dp
    Row(Modifier.fillMaxWidth().padding(horizontal = tokens.gutter).padding(top = 14.dp, bottom = 22.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(art).shadow(18.dp, tokens.shapeLarge).clip(tokens.shapeLarge)) { CollectionArt(collection, args.animatedCanvas) }
        Column(Modifier.weight(1f).padding(start = 28.dp)) {
            Text(
                when {
                    collection.localPlaylist -> DesktopStrings["d_playlist_here", "Playlist on this computer"]
                    collection.type == BrowseType.ALBUM -> DesktopStrings["album", "Album"].replaceFirstChar(Char::titlecase)
                    collection.type == BrowseType.PLAYLIST -> DesktopStrings["playlist", "Playlist"].replaceFirstChar(Char::titlecase)
                    else -> DesktopStrings["d_collection", "Collection"]
                },
                color = tokens.textDim, style = MaterialTheme.typography.labelLarge,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                collection.title,
                color = tokens.text,
                style = if (width < 900.dp || collection.title.length > 28) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            if (facts.credit.isNotBlank()) {
                val opens = collection.type == BrowseType.ALBUM
                Text(
                    facts.credit,
                    if (opens) Modifier.offset(x = (-8).dp).brioClick(tokens.shape) { args.onOpenArtist(facts.credit) }.padding(horizontal = 8.dp, vertical = 4.dp) else Modifier.padding(vertical = 4.dp),
                    color = tokens.textSoft, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            if (facts.line.isNotBlank()) Text(facts.line, Modifier.padding(top = 2.dp), color = tokens.textDim, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                BrioButton(DesktopStrings["play", "Play"], { args.onPlay(if (view.sort == null) songs else shownRows(songs, "", view.sort).map { it.value }, 0) }, icon = BitChordIcons.Play, primary = true, enabled = playable)
                if (width >= 620.dp) BrioButton(DesktopStrings["shuffle", "Shuffle"], { args.onShuffle(songs) }, icon = BitChordIcons.Shuffle, enabled = playable)
                else BrioIconButton(BitChordIcons.Shuffle, DesktopStrings["shuffle", "Shuffle"], { args.onShuffle(songs) }, enabled = playable)
                DownloadAll(args, playable)
                BrioIconButton(
                    if (view.searching) Icons.Rounded.Close else BitChordIcons.Search,
                    if (view.searching) DesktopStrings["close_search", "Close search"] else DesktopStrings["search_this_list", "Search this list"],
                    { view.searching = !view.searching; view.query = "" },
                )
                MenuButton(Icons.AutoMirrored.Rounded.Sort, DesktopStrings["sort", "Sort"]) {
                    brioChoices(listOf(null) + SORTS, view.sort, { it?.menuLabel() ?: DesktopStrings["d_list_order", "List order"] }) { view.sort = it }
                }
                val more = collectionMenu(args)
                if (more.isNotEmpty()) MenuButton(Icons.Rounded.MoreHoriz, DesktopStrings["more", "More"]) { more }
            }
        }
    }
}

private val SORTS = listOf(DesktopLibrarySort.TITLE_ASC, DesktopLibrarySort.TITLE_DESC, DesktopLibrarySort.ARTIST_ASC, DesktopLibrarySort.ALBUM_ASC)

/** Only what can really be done: a list someone else made has no Rename or Delete. */
internal fun collectionMenu(args: RefinedCollectionArgs): List<BrioMenuEntry> = buildList {
    args.onShare?.let { add(BrioMenuEntry.Item(DesktopStrings["share", "Share"], Icons.Rounded.Share, onClick = it)) }
    args.onOpenFolder?.let { add(BrioMenuEntry.Item(DesktopStrings["d_show_in_folder", "Show in folder"], Icons.Rounded.FolderOpen, onClick = it)) }
    args.onSend?.let { add(BrioMenuEntry.Item(DesktopStrings["d_send_to_device", "Send to device…"], Icons.Rounded.SaveAlt, onClick = it)) }
    args.onRename?.let { add(BrioMenuEntry.Item(DesktopStrings["rename", "Rename"], Icons.Rounded.Edit, onClick = it)) }
    args.onReorder?.let { add(BrioMenuEntry.Item(DesktopStrings["reorder_playlist", "Edit order"], Icons.Rounded.DragHandle, onClick = it)) }
    args.onDelete?.let {
        if (isNotEmpty()) add(BrioMenuEntry.Divider)
        add(BrioMenuEntry.Item(DesktopStrings["d_delete_playlist", "Delete playlist"], Icons.Rounded.Delete, destructive = true, onClick = it))
    }
}

/** An icon that opens a menu under itself. */
@Composable
internal fun MenuButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, entries: () -> List<BrioMenuEntry>) {
    var open by remember { mutableStateOf(false) }
    Box {
        BrioIconButton(icon, label, { open = true })
        BrioMenu(open, { open = false }, entries())
    }
}

@Composable
private fun DownloadAll(args: RefinedCollectionArgs, enabled: Boolean) {
    val songs = args.collection.songs
    val actions = args.actions
    val saved = remember(songs, actions.downloadedIds) { songs.isNotEmpty() && args.collection.continuation == null && songs.all { it.videoId in actions.downloadedIds || it.localPath != null } }
    val busy = remember(songs, actions.downloading) { songs.any { it.videoId in actions.downloading } }
    when {
        saved && args.foldered -> BrioIconButton(BitChordIcons.Check, DesktopStrings["dl_all_downloaded_folder", "All downloaded. Put them in this list's folder"], args.onDownloadAll, enabled = enabled)
        saved -> BrioIconButton(BitChordIcons.Check, DesktopStrings["d_all_downloaded", "All downloaded"], {}, enabled = false)
        busy -> Box(Modifier.size(LocalBrioTokens.current.control), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(18.dp), color = LocalBrioTokens.current.accent, strokeWidth = 2.dp) }
        else -> BrioIconButton(BitChordIcons.Download, DesktopStrings["download_all", "Download all"], args.onDownloadAll, enabled = enabled)
    }
}

/** The page's cover, moving when the release has motion artwork; four covers for a playlist made here. */
@Composable
private fun CollectionArt(collection: DesktopCollection, animated: Boolean) {
    val songs = collection.songs
    val four = remember(songs) {
        if (!collection.localPlaylist) emptyList() else songs.asSequence().mapNotNull { it.thumbnailUrl }.distinct().take(4).toList()
    }
    if (four.size == 4) {
        Column(Modifier.fillMaxSize()) {
            four.chunked(2).forEach { pair -> Row(Modifier.weight(1f)) { pair.forEach { BrioCover(it, Modifier.weight(1f).fillMaxSize(), px = 240) } } }
        }
        return
    }
    BrioCover(collection.thumbnailUrl ?: songs.firstOrNull()?.thumbnailUrl, Modifier.fillMaxSize(), px = 544)
    val moving by produceState<DesktopCanvasArtwork?>(null, collection.browseId, animated) {
        value = if (!animated || collection.type != BrowseType.ALBUM) null
        else withContext(Dispatchers.IO) { runCatching { DesktopCanvasClient.lookupAlbum(collection.title, songs.firstOrNull()?.artist.orEmpty()) }.getOrNull() }
    }
    moving?.let { DesktopCanvasView(it.url, Modifier.fillMaxSize(), fallbackUrl = it.fallbackUrl) }
}

@Composable
private fun CollectionSkeleton() {
    val tokens = LocalBrioTokens.current
    Column(Modifier.fillMaxSize()) {
        ProvideShimmerClock(active = true) {
            Row(Modifier.padding(horizontal = tokens.gutter).padding(top = 18.dp, bottom = 26.dp), verticalAlignment = Alignment.CenterVertically) {
                ShimmerBox(Modifier.size(224.dp), tokens.shapeLarge)
                Column(Modifier.padding(start = 28.dp), Arrangement.spacedBy(14.dp)) {
                    ShimmerBox(Modifier.width(320.dp).height(34.dp), tokens.shape)
                    ShimmerBox(Modifier.width(180.dp).height(16.dp), tokens.shape)
                    ShimmerBox(Modifier.width(240.dp).height(38.dp), tokens.shape)
                }
            }
        }
        repeat(6) { RowSkeleton() }
    }
}
