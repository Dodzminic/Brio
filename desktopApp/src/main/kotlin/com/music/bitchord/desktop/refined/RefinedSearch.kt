package com.music.bitchord.desktop.refined

import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.model.BrowseItem
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.EntityType
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchHistoryEntity
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.UiState
import com.music.bitchord.desktop.DesktopStrings
import com.music.bitchord.desktop.rememberPlayingRowMatcher
import com.music.bitchord.ui.components.ProvideShimmerClock
import com.music.bitchord.ui.components.ShimmerBox
import com.music.bitchord.ui.components.contextClick
import com.music.bitchord.ui.components.uniqueKeys
import com.music.bitchord.ui.icons.BitChordIcons

internal class RefinedSearchArgs(
    val query: String,
    val filter: SearchFilter,
    val onFilter: (SearchFilter) -> Unit,
    /** Null until a search has been made. */
    val results: UiState<List<SearchResult>>?,
    val listState: LazyListState,
    /** Goes up with each new search, which starts at the top. */
    val scrollReset: Int,
    val bottom: Dp,
    /** While typing: completions of what is typed, and the first things found for it. */
    val suggestions: List<String>,
    val typeahead: List<SearchResult>,
    val history: List<SearchHistoryEntity>,
    val similarTitle: String?,
    val similar: List<Song>,
    val actions: TrackActions,
    val onPlaySimilar: (Song) -> Unit,
    val onOpen: (BrowseItem) -> Unit,
    val onAddToPlaylist: (Song) -> Unit,
    val onSuggestion: (String) -> Unit,
    val onHistory: (SearchHistoryEntity) -> Unit,
    val onHistoryRemove: (String) -> Unit,
    val onHistoryClear: () -> Unit,
    val onRetry: () -> Unit,
)

/** Results by kind, each found thing in exactly one place. */
internal class SearchGroups(rows: List<SearchResult>) {
    val top: Song? = rows.firstNotNullOfOrNull { (it as? SearchResult.TopTrack)?.song }
    val songs: List<Song> = rows.mapNotNull { (it as? SearchResult.Track)?.song }
    private val pages = rows.mapNotNull { (it as? SearchResult.Browse)?.item }
    val artists = pages.filter { it.type == BrowseType.ARTIST }
    val albums = pages.filter { it.type == BrowseType.ALBUM }
    val playlists = pages.filter { it.type == BrowseType.PLAYLIST }
    val more = pages.filter { it.type == BrowseType.OTHER }
    val isEmpty = top == null && songs.isEmpty() && pages.isEmpty()
}

private const val SONGS_BESIDE_TOP = 4

@Composable
internal fun RefinedSearch(args: RefinedSearchArgs) {
    val tokens = LocalBrioTokens.current
    val focus = LocalFocusManager.current
    LaunchedEffect(args.scrollReset) { if (args.scrollReset > 0) args.listState.scrollToItem(0) }
    val groups = remember(args.results) { SearchGroups((args.results as? UiState.Success)?.data.orEmpty()) }
    val typing = args.suggestions.isNotEmpty()
    val matcher = rememberPlayingRowMatcher(groups.songs + listOfNotNull(groups.top))
    Column(
        Modifier.fillMaxSize().onPreviewKeyEvent { event ->
            // Up and down walk the results; with Ctrl they stay the volume.
            val direction = when (event.key) {
                Key.DirectionDown -> FocusDirection.Down
                Key.DirectionUp -> FocusDirection.Up
                else -> return@onPreviewKeyEvent false
            }
            if (event.type != KeyEventType.KeyDown || event.isCtrlPressed) false else focus.moveFocus(direction)
        },
    ) {
        if (args.results != null && !typing) {
            BrioTabs(
                SearchFilter.entries.map { DesktopStrings["d_filter_${it.name.lowercase()}", it.label] },
                args.filter.ordinal,
                { args.onFilter(SearchFilter.entries[it]) },
                Modifier.padding(horizontal = tokens.gutter, vertical = 10.dp),
            )
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val width = maxWidth - tokens.gutter * 2
            val offered = remember(groups) {
                buildSet {
                    add(TrackColumn.ARTIST)
                    if (groups.songs.any { !it.albumName.isNullOrBlank() }) add(TrackColumn.ALBUM)
                    if (groups.songs.any { it.qualityText().isNotEmpty() }) add(TrackColumn.QUALITY)
                    if (groups.songs.any { it.durationText != null }) add(TrackColumn.DURATION)
                }
            }
            val columns = trackColumns(width, offered)
            BrowseList(args.listState, args.bottom) {
                when {
                    typing -> suggestions(args)
                    args.results == null -> recent(args)
                    args.results is UiState.Loading -> items(8) { RowSkeleton() }
                    args.results is UiState.Error -> item("error") { FailedMessage(args.results.message, args.onRetry) }
                    groups.isEmpty -> item("none") {
                        BrioMessage(
                            BitChordIcons.Search,
                            DesktopStrings["d_no_results", "No results for “%1\$s”"].replace("%1\$s", args.query),
                            DesktopStrings["d_no_results_detail", "Check the spelling, or try fewer words."],
                        )
                    }
                    args.filter == SearchFilter.ALL -> everything(args, groups, width, columns, matcher)
                    else -> {
                        songs("found", listOfNotNull(groups.top) + groups.songs, columns, args.actions, matcher)
                        val pages = groups.artists + groups.albums + groups.playlists + groups.more
                        if (pages.isNotEmpty()) grid(pages, width, args.onOpen)
                    }
                }
            }
        }
    }
}

private fun LazyListScope.everything(args: RefinedSearchArgs, groups: SearchGroups, width: Dp, columns: List<TrackColumn>, current: (Song) -> Boolean) {
    val top = groups.top
    val beside = if (top != null && width >= 720.dp) groups.songs.take(SONGS_BESIDE_TOP) else emptyList()
    if (top != null) {
        item("top") {
            Row(Modifier.padding(horizontal = LocalBrioTokens.current.gutter).padding(bottom = 18.dp), Arrangement.spacedBy(24.dp)) {
                Column(if (beside.isEmpty()) Modifier.fillMaxWidth() else Modifier.width(330.dp)) {
                    Heading(DesktopStrings["d_top_result", "Top result"])
                    TopResult(top, args, current(top))
                }
                if (beside.isNotEmpty()) Column(Modifier.weight(1f)) {
                    Heading(DesktopStrings["songs", "Songs"])
                    beside.forEach { TrackRow(it, listOf(TrackColumn.DURATION), args.actions, current(it), compact = true) }
                }
            }
        }
    }
    val rest = groups.songs.drop(beside.size)
    if (rest.isNotEmpty()) {
        item("songs-title") { SectionHead(if (beside.isEmpty()) DesktopStrings["songs", "Songs"] else DesktopStrings["d_more_songs", "More songs"]) }
        songs("song", rest, columns, args.actions, current)
        item("songs-gap") { Spacer(Modifier.height(18.dp)) }
    }
    pages(DesktopStrings["artists", "Artists"], groups.artists, args.onOpen)
    pages(DesktopStrings["albums", "Albums"], groups.albums, args.onOpen)
    pages(DesktopStrings["playlists", "Playlists"], groups.playlists, args.onOpen)
    pages(DesktopStrings["d_more", "More"], groups.more, args.onOpen)
    if (args.similarTitle != null && args.similar.isNotEmpty()) {
        item("similar-title") { SectionHead(args.similarTitle) }
        val actions = TrackActions(args.onPlaySimilar, args.actions.onMenu, args.actions.likedIds, args.actions.onToggleLike)
        songs("similar", args.similar, columns, actions, current)
    }
}

private fun LazyListScope.songs(prefix: String, songs: List<Song>, columns: List<TrackColumn>, actions: TrackActions, current: (Song) -> Boolean) {
    val keys = uniqueKeys(songs) { it.videoId }
    itemsIndexed(songs, { index, _ -> "$prefix:${keys[index]}" }, { _, _ -> "song" }) { _, song ->
        TrackRow(song, columns, actions, current(song), Modifier.padding(horizontal = LocalBrioTokens.current.gutter - 10.dp))
    }
}

private fun LazyListScope.pages(title: String, items: List<BrowseItem>, onOpen: (BrowseItem) -> Unit) {
    if (items.isEmpty()) return
    val keys = uniqueKeys(items) { it.browseId }
    item("pages:$title") {
        Carousel(title) {
            itemsIndexed(items, { index, _ -> keys[index] }) { _, page ->
                CoverCard(page.title, page.subtitle, page.thumbnailUrl, { onOpen(page) }, Modifier.width(168.dp), round = page.type == BrowseType.ARTIST)
            }
        }
    }
}

private fun LazyListScope.grid(pages: List<BrowseItem>, width: Dp, onOpen: (BrowseItem) -> Unit) {
    val columns = columnsFor(width, 164.dp, 8.dp, 2..8)
    val rows = pages.chunked(columns)
    items(rows.size, { "grid:$it" }, { "grid" }) { row ->
        CardRow(columns, 8.dp, inset = 8.dp) { index, modifier ->
            val page = rows[row].getOrNull(index)
            if (page != null) CoverCard(page.title, page.subtitle, page.thumbnailUrl, { onOpen(page) }, modifier, round = page.type == BrowseType.ARTIST)
            else Spacer(modifier)
        }
    }
}

@Composable
private fun Heading(text: String) = Text(
    text,
    Modifier.padding(vertical = 10.dp),
    color = LocalBrioTokens.current.text,
    style = MaterialTheme.typography.titleMedium,
    fontWeight = FontWeight.SemiBold,
    maxLines = 1,
)

@Composable
private fun TopResult(song: Song, args: RefinedSearchArgs, current: Boolean) {
    val tokens = LocalBrioTokens.current
    val source = remember { MutableInteractionSource() }
    ReportCover(source, song.thumbnailUrl)
    Column(
        Modifier
            .fillMaxWidth()
            .hoverable(source)
            .contextClick { args.actions.onMenu(song) }
            .brioClick(tokens.shapeLarge, pressScale = 0.99f) { args.actions.onPlay(song) }
            .background(if (tokens.light) tokens.tile else tokens.raised.copy(alpha = 0.5f))
            .padding(16.dp),
    ) {
        BrioCover(song.thumbnailUrl, Modifier.size(92.dp).clip(tokens.shape), px = 240)
        Spacer(Modifier.height(12.dp))
        Text(song.title, color = tokens.text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(listOfNotNull(song.artist, song.durationText).joinToString(" · "), color = tokens.textDim, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BrioButton(if (current) DesktopStrings["d_playing", "Playing"] else DesktopStrings["play", "Play"], { args.actions.onPlay(song) }, icon = BitChordIcons.Play, primary = true)
            BrioButton(DesktopStrings["d_add", "Add"], { args.onAddToPlaylist(song) }, icon = BitChordIcons.Plus)
        }
    }
}

// ── Before there are results ────────────────────────────────────────────────

private fun LazyListScope.suggestions(args: RefinedSearchArgs) {
    itemsIndexed(args.suggestions, { index, text -> "suggest:$index:$text" }) { _, text ->
        ThinRow(onClick = { args.onSuggestion(text) }) {
            Icon(BitChordIcons.Search, null, tint = LocalBrioTokens.current.textDim, modifier = Modifier.padding(horizontal = 9.dp).size(18.dp))
            Text(text, Modifier.weight(1f).padding(start = 12.dp), color = LocalBrioTokens.current.text, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    if (args.typeahead.isNotEmpty()) item("typeahead-gap") { Spacer(Modifier.height(10.dp)) }
    val keys = uniqueKeys(args.typeahead) {
        when (it) {
            is SearchResult.TopTrack -> it.song.videoId
            is SearchResult.Track -> it.song.videoId
            is SearchResult.Browse -> it.item.browseId
        }
    }
    itemsIndexed(args.typeahead, { index, _ -> "ahead:${keys[index]}" }) { _, found ->
        when (found) {
            is SearchResult.TopTrack -> Found(found.song.title, found.song.artist, found.song.thumbnailUrl, false, { args.actions.onMenu(found.song) }) { args.actions.onPlay(found.song) }
            is SearchResult.Track -> Found(found.song.title, found.song.artist, found.song.thumbnailUrl, false, { args.actions.onMenu(found.song) }) { args.actions.onPlay(found.song) }
            is SearchResult.Browse -> Found(found.item.title, found.item.subtitle, found.item.thumbnailUrl, found.item.type == BrowseType.ARTIST, null) { args.onOpen(found.item) }
        }
    }
}

private fun LazyListScope.recent(args: RefinedSearchArgs) {
    if (args.history.isEmpty()) {
        item("empty") {
            BrioMessage(BitChordIcons.Search, DesktopStrings["d_search_prompt", "Find something to play"], DesktopStrings["d_search_prompt_detail", "Songs, artists, albums and playlists."])
        }
        return
    }
    item("recent-title") {
        SectionHead(DesktopStrings["recent_searches", "Recent searches"]) { QuietAction(DesktopStrings["d_clear_all", "Clear all"], args.onHistoryClear) }
    }
    itemsIndexed(args.history, { _, entry -> "recent:${entry.id}" }) { _, entry ->
        Found(entry.title, entry.subtitle, entry.artworkUrl, entry.entityType == EntityType.ARTIST, null, { args.onHistoryRemove(entry.id) }) { args.onHistory(entry) }
    }
}

@Composable
private fun Found(title: String, subtitle: String, artwork: String?, round: Boolean, onMenu: (() -> Unit)?, onRemove: (() -> Unit)? = null, onClick: () -> Unit) {
    val tokens = LocalBrioTokens.current
    ThinRow(Modifier.contextClick(onMenu), onClick) {
        BrioCover(artwork, Modifier.size(38.dp).clip(if (round) CircleShape else RoundedCornerShape(5.dp)), px = 96)
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(title, color = tokens.text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotBlank()) Text(subtitle, color = tokens.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (onMenu != null) MoreButton(onMenu)
        if (onRemove != null) RowIcon(Icons.Rounded.Close, DesktopStrings["d_remove", "Remove"], onRemove)
    }
}

@Composable
private fun ThinRow(modifier: Modifier = Modifier, onClick: () -> Unit, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    val tokens = LocalBrioTokens.current
    Row(
        modifier
            .padding(horizontal = tokens.gutter - 10.dp)
            .fillMaxWidth()
            .height(tokens.rowCompact + 2.dp)
            .brioClick(tokens.shape, pressScale = 0.992f, onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** The place of a song still being fetched. */
@Composable
internal fun RowSkeleton() {
    val tokens = LocalBrioTokens.current
    ProvideShimmerClock(active = true) {
        Row(Modifier.fillMaxWidth().height(tokens.rowComfortable).padding(horizontal = tokens.gutter), verticalAlignment = Alignment.CenterVertically) {
            ShimmerBox(Modifier.size(42.dp), RoundedCornerShape(5.dp))
            Column(Modifier.padding(start = 12.dp), Arrangement.spacedBy(8.dp)) {
                ShimmerBox(Modifier.width(220.dp).height(12.dp), tokens.shape)
                ShimmerBox(Modifier.width(130.dp).height(10.dp), tokens.shape)
            }
        }
    }
}
