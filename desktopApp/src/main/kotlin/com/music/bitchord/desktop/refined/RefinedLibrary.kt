package com.music.bitchord.desktop.refined

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.key
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.LibraryPage
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.UiState
import com.music.bitchord.data.settings.LibrarySort
import com.music.bitchord.desktop.DesktopHistoryGroup
import com.music.bitchord.desktop.DesktopReplaySummary
import com.music.bitchord.desktop.DesktopStrings
import com.music.bitchord.desktop.HISTORY_ACCOUNT
import com.music.bitchord.desktop.HISTORY_EARLIER
import com.music.bitchord.desktop.HISTORY_TODAY
import com.music.bitchord.desktop.HISTORY_YESTERDAY
import com.music.bitchord.desktop.formatListening
import com.music.bitchord.ui.components.brioScrollbar
import com.music.bitchord.ui.components.uniqueKeys
import com.music.bitchord.ui.icons.BitChordIcons
import com.music.bitchord.ui.screens.localizeCardSubtitle
import com.music.bitchord.ui.screens.localizeShelfTitle
import com.music.bitchord.ui.screens.sortedForLibrary
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.roundToInt

@Immutable
internal class RefinedLibraryArgs(
    val signedIn: Boolean,
    val state: UiState<LibraryPage>,
    val listState: LazyListState,
    val bottom: Dp,
    /** Listening in the last seven days and in the seven before. */
    val week: Pair<Long, Long>,
    val month: DesktopReplaySummary,
    val liked: Int,
    val downloads: Int,
    val localSongs: Int,
    val spotify: Boolean,
    val devicePlaylists: List<ShelfItem>,
    val onOpen: (ShelfItem) -> Unit,
    val onMenu: (ShelfItem) -> Unit,
    val onShowAll: (HomeShelf) -> Unit,
    val onNewPlaylist: () -> Unit,
    val onImport: () -> Unit,
    val onReplay: () -> Unit,
    val onLiked: (() -> Unit)?,
    val onDownloads: () -> Unit,
    val onLocalMusic: () -> Unit,
    val onSpotify: () -> Unit,
    val onSignIn: () -> Unit,
    val onRetry: () -> Unit,
)

/** The change on last week in whole per cent, or null when there was no last week to compare with. */
internal fun weekChange(week: Pair<Long, Long>): Int? =
    if (week.second < 60_000) null else (((week.first - week.second) * 100.0) / week.second).roundToInt()

private const val PLAYLISTS = "Playlists"

@Composable
internal fun RefinedLibrary(args: RefinedLibraryArgs) {
    val tokens = LocalBrioTokens.current
    val shelves = (args.state as? UiState.Success)?.data?.shelves.orEmpty().filter { it.items.isNotEmpty() }
    val playlists = shelves.firstOrNull { it.title == PLAYLISTS }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth - tokens.gutter * 2
        val columns = columnsFor(width, 156.dp, 6.dp, 2..9)
        BrowseList(args.listState, args.bottom) {
            item("heading") {
                PageHeading(DesktopStrings["library", "Library"], subtitle = DesktopStrings["d_library_line", "Your music, organized."])
            }
            item("stats") { Stats(args, width) }
            item("places") { Places(args, width) }
            item("playlists") {
                SectionHead(countTitle(DesktopStrings["playlists", "Playlists"], playlists?.items?.size)) {
                    BrioButton(DesktopStrings["new_playlist", "New playlist"], args.onNewPlaylist, icon = Icons.Rounded.Add)
                    Spacer(Modifier.width(8.dp))
                    BrioButton(DesktopStrings["d_import_playlist", "Import playlist"], args.onImport, icon = Icons.Rounded.FileDownload)
                    if (playlists != null && playlists.items.size > columns * 2) {
                        Spacer(Modifier.width(4.dp))
                        QuietAction(DesktopStrings["show_all", "Show all"]) { args.onShowAll(playlists) }
                    }
                }
            }
            when {
                playlists != null -> cards("playlist", playlists.items, columns, 2, args)
                args.state is UiState.Loading && args.signedIn -> items(4) { RowSkeleton() }
                args.state is UiState.Error -> item("error") { FailedMessage(args.state.message, args.onRetry) }
                !args.signedIn -> item("signed-out") {
                    BrioMessage(
                        BitChordIcons.Library,
                        DesktopStrings["d_library_signed_out", "Your YouTube Music library goes here"],
                        DesktopStrings["d_library_signed_out_detail", "Sign in to see your playlists, artists and albums."],
                        action = DesktopStrings["sign_in", "Sign in"],
                        onAction = args.onSignIn,
                    )
                }
                else -> item("none") {
                    BrioMessage(
                        BitChordIcons.Library,
                        DesktopStrings["d_no_playlists", "No playlists yet"],
                        DesktopStrings["d_no_playlists_detail", "Make one, or bring one over from Spotify."],
                    )
                }
            }
            if (args.devicePlaylists.isNotEmpty()) {
                shelf(HomeShelf(DesktopStrings["d_playlists_on_computer", "Playlists on this computer"], args.devicePlaylists), columns, 1, args)
            }
            shelves.filter { it !== playlists }.forEach { shelf(it, columns, if (it.title == "Albums") 2 else 1, args) }
        }
    }
}

private fun countTitle(title: String, count: Int?) = if (count == null) title else "$title  $count"

private fun LazyListScope.shelf(shelf: HomeShelf, columns: Int, rows: Int, args: RefinedLibraryArgs) {
    item("shelf:${shelf.title}") {
        SectionHead(countTitle(localizeShelfTitle(shelf.title), shelf.items.size), Modifier.padding(top = 10.dp)) {
            if (shelf.items.size > columns * rows) QuietAction(DesktopStrings["show_all", "Show all"]) { args.onShowAll(shelf) }
        }
    }
    cards(shelf.title, shelf.items, columns, rows, args)
}

private fun LazyListScope.cards(key: String, items: List<ShelfItem>, columns: Int, rows: Int, args: RefinedLibraryArgs) {
    val shown = items.take(columns * rows).chunked(columns)
    items(shown.size, { "$key:$it" }, { "cards" }) { row ->
        CardRow(columns, 6.dp, inset = 8.dp) { index, modifier ->
            val item = shown[row].getOrNull(index)
            if (item != null) LibraryCard(item, args.onOpen, args.onMenu, modifier) else Spacer(modifier)
        }
    }
}

/** An artist's page id says it is one, whichever shelf it came on. */
private fun ShelfItem.isArtist() = browseId.orEmpty().let { it.startsWith("UC") || it.startsWith("MPLAUC") }

@Composable
private fun LibraryCard(item: ShelfItem, onOpen: (ShelfItem) -> Unit, onMenu: (ShelfItem) -> Unit, modifier: Modifier) = CoverCard(
    item.title,
    localizeCardSubtitle(item.subtitle).replaceFirstChar(Char::titlecase),
    item.thumbnailUrl,
    { onOpen(item) },
    modifier,
    onMenu = { onMenu(item) }.takeIf { item.videoId != null },
    plays = item.videoId != null,
    round = item.isArtist(),
)

@Composable
private fun Stats(args: RefinedLibraryArgs, width: Dp) {
    val change = weekChange(args.week)
    val top = args.month.songs.firstOrNull()
    val cells: List<@Composable (Modifier) -> Unit> = listOf(
        {
            StatCard(
                DesktopStrings["d_stat_week", "Last 7 days"],
                formatListening(args.week.first),
                when {
                    change == null -> DesktopStrings["d_stat_listening", "Listening time"]
                    change == 0 -> DesktopStrings["d_stat_same", "Same as the week before"]
                    else -> DesktopStrings["d_stat_change", "%1\$s on the week before"].replace("%1\$s", if (change > 0) "+$change%" else "−${-change}%")
                },
                BitChordIcons.Clock, it, onClick = args.onReplay,
            )
        },
        {
            StatCard(
                DesktopStrings["d_stat_month", "This month"],
                "%,d".format(args.month.totalPlays),
                DesktopStrings["d_stat_plays", "Songs played"],
                BitChordIcons.MusicNote, it, onClick = args.onReplay,
            )
        },
        {
            StatCard(
                DesktopStrings["d_stat_favorites", "Favorites"],
                "%,d".format(args.liked),
                DesktopStrings["d_stat_liked", "Liked songs"],
                BitChordIcons.Heart, it, onClick = args.onLiked,
            )
        },
        {
            StatCard(
                DesktopStrings["d_stat_top", "Top song this month"],
                top?.song?.title ?: "–",
                top?.let { entry -> "${entry.song.artist} · ${if (entry.plays == 1) "1 play" else "${entry.plays} plays"}" }
                    ?: DesktopStrings["d_stat_top_none", "Play something to start"],
                BitChordIcons.MusicNote, it, artwork = top?.song?.thumbnailUrl, onClick = args.onReplay,
            )
        },
    )
    val across = if (width >= 860.dp) 4 else 2
    Column(Modifier.padding(top = 4.dp, bottom = 6.dp)) {
        cells.chunked(across).forEach { row -> CardRow(across, 12.dp) { index, modifier -> row[index](modifier) } }
    }
}

@Composable
private fun StatCard(label: String, value: String, detail: String, icon: ImageVector, modifier: Modifier, artwork: String? = null, onClick: (() -> Unit)?) {
    val tokens = LocalBrioTokens.current
    Row(
        modifier
            .height(92.dp)
            .brioClick(tokens.shapeLarge, enabled = onClick != null, pressScale = 0.985f) { onClick?.invoke() }
            .background(tokens.raised.copy(alpha = 0.42f))
            .border(1.dp, tokens.edge, tokens.shapeLarge)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, color = tokens.textDim, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(value, color = tokens.text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detail, color = tokens.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(10.dp))
        if (artwork != null) BrioCover(artwork, Modifier.size(56.dp).clip(tokens.shape), px = 140)
        else Box(Modifier.size(36.dp).clip(CircleShape).background(tokens.hover), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = tokens.textSoft, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun Places(args: RefinedLibraryArgs, width: Dp) {
    val places = listOfNotNull(
        Triple(DesktopStrings["downloads", "Downloads"], songCount(args.downloads), BitChordIcons.Download) to args.onDownloads,
        Triple(DesktopStrings["local_music", "Local Music"], songCount(args.localSongs), Icons.Rounded.Folder) to args.onLocalMusic,
        (Triple("Spotify", DesktopStrings["spotify_library_subtitle", "Your playlists and Liked Songs"], Icons.Rounded.Cloud) to args.onSpotify).takeIf { args.spotify },
    )
    val tokens = LocalBrioTokens.current
    val across = if (width >= 620.dp) places.size else 1
    places.chunked(across).forEach { row ->
        CardRow(across, 12.dp) { index, modifier ->
            val (place, open) = row[index]
            Row(
                modifier
                    .height(60.dp)
                    .brioClick(tokens.shapeLarge, pressScale = 0.985f, onClick = open)
                    .background(tokens.raised.copy(alpha = 0.42f))
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(place.third, null, tint = tokens.textSoft, modifier = Modifier.size(22.dp))
                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                    Text(place.first, color = tokens.text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text(place.second, color = tokens.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Icon(BitChordIcons.ChevronRight, null, tint = tokens.textDim, modifier = Modifier.size(16.dp))
            }
        }
    }
}

internal fun songCount(count: Int) = if (count == 1) "1 song" else "%,d songs".format(count)

/** Everything on one of the Library's shelves, with a search and a sort. */
@Composable
internal fun RefinedShelfPage(
    shelf: HomeShelf,
    gridState: LazyGridState,
    bottom: Dp,
    sort: LibrarySort,
    onSort: (LibrarySort) -> Unit,
    onOpen: (ShelfItem) -> Unit,
    onMenu: (ShelfItem) -> Unit,
    onNewPlaylist: (() -> Unit)?,
    /** Something to say above the cards: Spotify still loading, or asking for a new sign-in. */
    status: String?,
    onStatusAction: (() -> Unit)?,
) {
    val tokens = LocalBrioTokens.current
    var query by remember(shelf.title) { mutableStateOf("") }
    val items = remember(shelf, sort, query) {
        shelf.sortedForLibrary(sort).items.filter { query.isBlank() || it.title.contains(query.trim(), true) || it.subtitle.contains(query.trim(), true) }
    }
    val keys = remember(items) { uniqueKeys(items) { it.browseId ?: it.videoId ?: it.title } }
    Column(Modifier.fillMaxSize()) {
        PageHeading(localizeShelfTitle(shelf.title), subtitle = if (shelf.items.isEmpty()) "" else "%,d".format(shelf.items.size)) {
            if (onNewPlaylist != null) {
                BrioButton(DesktopStrings["new_playlist", "New playlist"], onNewPlaylist, icon = Icons.Rounded.Add)
                Spacer(Modifier.width(10.dp))
            }
            BrioSearchField(query, { query = it }, DesktopStrings["d_filter", "Filter"], Modifier.width(200.dp))
            Spacer(Modifier.width(10.dp))
            BrioDropdown(sort.title(), brioChoices(LibrarySort.entries, sort, LibrarySort::title, onSort), icon = Icons.AutoMirrored.Rounded.Sort)
        }
        if (status != null) {
            Row(Modifier.padding(horizontal = tokens.gutter, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(status, Modifier.weight(1f, fill = false), color = tokens.textSoft, style = MaterialTheme.typography.bodyMedium)
                if (onStatusAction != null) {
                    Spacer(Modifier.width(14.dp))
                    BrioButton(DesktopStrings["d_sign_in_again", "Sign in again"], onStatusAction)
                }
            }
        }
        if (items.isEmpty() && query.isNotBlank()) BrioMessage(BitChordIcons.Search, DesktopStrings["d_no_matches", "Nothing here matches that"])
        LazyVerticalGrid(
            GridCells.Adaptive(156.dp),
            Modifier.fillMaxSize().brioScrollbar(gridState),
            gridState,
            PaddingValues(start = tokens.gutter - 8.dp, end = tokens.gutter - 8.dp, top = 4.dp, bottom = bottom + 32.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(items.size, { keys[it] }) { LibraryCard(items[it], onOpen, onMenu, Modifier.fillMaxWidth()) }
        }
    }
}

internal fun LibrarySort.title(): String = when (this) {
    LibrarySort.DEFAULT -> DesktopStrings["sort_default", "Default order"]
    LibrarySort.TITLE_ASC -> DesktopStrings["sort_title_ascending", "Alphabetical (A to Z)"]
    LibrarySort.TITLE_DESC -> DesktopStrings["sort_title_descending", "Alphabetical (Z to A)"]
}

// ── History ─────────────────────────────────────────────────────────────────

internal enum class HistorySource(val label: String) { ALL("All activity"), HERE("Played on this computer"), ACCOUNT("On your account") }

/** What the History page was left showing; it outlives the page. */
internal class HistoryView {
    val list = LazyListState()
    var query by mutableStateOf("")
    var source by mutableStateOf(HistorySource.ALL)
    var period by mutableStateOf<String?>(null)
    val folded = mutableStateListOf<String>()
}

internal fun List<DesktopHistoryGroup>.filtered(query: String, source: HistorySource, period: String?): List<DesktopHistoryGroup> {
    val wanted = query.trim()
    return filter { period == null || it.title == period }.mapNotNull { group ->
        val plays = group.plays.filter { play ->
            val song = play.song
            (source == HistorySource.ALL || play.account == (source == HistorySource.ACCOUNT)) &&
                (wanted.isEmpty() || song.title.contains(wanted, true) || song.artist.contains(wanted, true) || song.albumName.orEmpty().contains(wanted, true))
        }
        group.copy(plays = plays).takeIf { plays.isNotEmpty() }
    }
}

/** The clock for the last two days, the date before that, nothing where no time was noted. */
internal fun playedText(at: Long?, today: LocalDate, zone: ZoneId = ZoneId.systemDefault()): String {
    val time = Instant.ofEpochMilli(at ?: return "").atZone(zone)
    val pattern = if (time.toLocalDate() >= today.minusDays(1)) DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
    else DateTimeFormatter.ofPattern(if (time.year == today.year) "d MMM" else "d MMM yyyy")
    return pattern.format(time)
}

private fun groupTitle(title: String) = when (title) {
    HISTORY_TODAY -> DesktopStrings["today", "Today"]
    HISTORY_YESTERDAY -> DesktopStrings["yesterday", "Yesterday"]
    HISTORY_EARLIER -> DesktopStrings["d_earlier", "Earlier"]
    HISTORY_ACCOUNT -> DesktopStrings["d_history_account", HISTORY_ACCOUNT]
    else -> title
}

@Composable
internal fun RefinedHistory(groups: List<DesktopHistoryGroup>, view: HistoryView, today: LocalDate, bottom: Dp, actions: TrackActions, matcher: (Song) -> Boolean) {
    val tokens = LocalBrioTokens.current
    val shown = remember(groups, view.query, view.source, view.period) { groups.filtered(view.query, view.source, view.period) }
    val hasAccount = remember(groups) { groups.any { group -> group.plays.any { it.account } } }
    val everything = DesktopStrings["d_all_time", "All time"]
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth - tokens.gutter * 2
        val columns = trackColumns(width, setOf(TrackColumn.ARTIST, TrackColumn.PLAYED, TrackColumn.DURATION))
        BrowseList(view.list, bottom) {
            item("heading") {
                PageHeading(DesktopStrings["history", "History"], subtitle = DesktopStrings["d_history_line", "Your recent listening activity."])
            }
            if (groups.isEmpty()) {
                item("empty") {
                    BrioMessage(BitChordIcons.Clock, DesktopStrings["d_no_history", "Nothing played yet"], DesktopStrings["d_no_history_detail", "Songs you play will be listed here, by day."])
                }
                return@BrowseList
            }
            item("filters") {
                Row(Modifier.fillMaxWidth().padding(horizontal = tokens.gutter).padding(bottom = 10.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                    BrioSearchField(view.query, { view.query = it }, DesktopStrings["d_search_history", "Search in history"], Modifier.weight(1f))
                    if (hasAccount) {
                        BrioDropdown(view.source.label, brioChoices(HistorySource.entries, view.source, HistorySource::label) { view.source = it })
                    }
                    BrioDropdown(
                        view.period?.let(::groupTitle) ?: everything,
                        brioChoices(listOf(null) + groups.map { it.title }, view.period, { it?.let(::groupTitle) ?: everything }) { view.period = it },
                    )
                }
            }
            if (shown.isEmpty()) {
                item("no-match") { BrioMessage(BitChordIcons.Search, DesktopStrings["d_no_matches", "Nothing here matches that"]) }
                return@BrowseList
            }
            item("columns") { TrackHeader(columns, actions, numbered = true, modifier = Modifier.padding(horizontal = tokens.gutter - 10.dp), compact = true) }
            shown.forEach { group ->
                val open = group.title !in view.folded
                item("group:${group.title}", "group") {
                    GroupHead(groupTitle(group.title), group.plays.size, open) { if (open) view.folded += group.title else view.folded -= group.title }
                }
                if (!open) return@forEach
                val keys = uniqueKeys(group.plays) { "${it.song.videoId}@${it.at}" }
                itemsIndexed(group.plays, { index, _ -> "${group.title}:${keys[index]}" }, { _, _ -> "play" }) { index, play ->
                    TrackRow(
                        play.song, columns, actions, matcher(play.song),
                        Modifier.animateItem(brioSpec(BrioMotion.CARD), brioSpec(BrioMotion.CARD), brioSpec(BrioMotion.HOVER)).padding(horizontal = tokens.gutter - 10.dp),
                        number = index + 1,
                        played = playedText(play.at, today),
                        compact = true,
                    )
                }
            }
        }
    }
}

/** A heading that folds what is under it away. */
@Composable
internal fun GroupHead(title: String, count: Int, open: Boolean, onToggle: () -> Unit) {
    val tokens = LocalBrioTokens.current
    val turn by animateFloatAsState(if (open) 0f else -90f, brioSpec(BrioMotion.TAB), label = "fold")
    Row(
        Modifier.fillMaxWidth().padding(horizontal = tokens.gutter - 10.dp).padding(top = 10.dp).height(40.dp)
            .brioClick(tokens.shape, pressScale = 0.995f, onClick = onToggle).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, color = tokens.text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Text("  ·  $count", Modifier.weight(1f), color = tokens.textDim, style = MaterialTheme.typography.bodyMedium)
        Icon(Icons.Rounded.ExpandMore, null, tint = tokens.textDim, modifier = Modifier.size(20.dp).graphicsLayer { rotationZ = turn })
    }
}
