package com.music.bitchord.desktop.refined

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.ViewColumn
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.music.bitchord.data.model.Song
import com.music.bitchord.desktop.DesktopLocalMusic
import com.music.bitchord.desktop.DesktopPersistence
import com.music.bitchord.desktop.DesktopStrings
import com.music.bitchord.desktop.durationSeconds
import com.music.bitchord.ui.components.contextClick
import com.music.bitchord.ui.icons.BitChordIcons
import java.awt.Cursor
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/**
 * What the table can say about a song. [rank] is what a column is ordered by, a number wherever the
 * column holds one; null, for it or for [text], is a detail the file does not state.
 */
internal enum class LibraryColumn(
    val label: String,
    val width: Int,
    val shown: Boolean,
    /** Figures stand to the right, so their digits line up. */
    val figures: Boolean = false,
    val rank: (Song) -> Comparable<*>?,
    val text: (Song) -> String? = { rank(it)?.toString() },
) {
    ARTWORK("Artwork", 62, true, rank = { null }),
    TITLE("Title", 270, true, rank = { it.title.words() }, text = { it.title }),
    ARTIST("Artist", 180, true, rank = { it.statedArtist()?.words() }, text = { it.statedArtist() }),
    ALBUM("Album", 200, true, rank = { it.albumName?.words() }, text = { it.albumName }),
    ALBUM_ARTIST("Album artist", 180, false, rank = { DesktopLocalMusic.albumArtist(it)?.words() }, text = { DesktopLocalMusic.albumArtist(it) }),
    GENRE("Genre", 130, true, rank = { DesktopLocalMusic.more(it)?.genre?.words() }, text = { DesktopLocalMusic.more(it)?.genre }),
    YEAR("Year", 72, true, true, rank = { DesktopLocalMusic.more(it)?.year }),
    TRACK("Track", 72, true, true, rank = { song -> song.trackNumber?.let { it % 1000 }?.takeIf { it > 0 } }),
    DISC("Disc", 66, false, true, rank = { song -> song.disc().takeIf { it > 0 } }),
    DURATION("Duration", 88, true, true, rank = { song -> song.durationText.durationSeconds().toInt().takeIf { it > 0 } }, text = { it.durationText }),
    FORMAT("Format", 88, true, rank = { it.localFormat?.words() }, text = { it.localFormat }),
    BITRATE("Bitrate", 100, true, true, rank = { DesktopLocalMusic.more(it)?.bitRate }, text = { song -> DesktopLocalMusic.more(song)?.bitRate?.let { "%,d kbps".format(Locale.ROOT, (it + 500) / 1000) } }),
    SAMPLE_RATE("Sample rate", 108, true, true, rank = { it.localSampleRateHz }, text = { it.localSampleRateHz?.let(::rateText) }),
    BIT_DEPTH("Bit depth", 92, true, true, rank = { it.localBitsPerSample }, text = { song -> song.localBitsPerSample?.let { "$it-bit" } }),
    CHANNELS("Channels", 92, false, true, rank = { DesktopLocalMusic.more(it)?.channels }, text = { song -> DesktopLocalMusic.more(song)?.channels?.let { if (it == 1) "Mono" else if (it == 2) "Stereo" else "$it" } }),
    SIZE("File size", 92, true, true, rank = { it.localFileSizeBytes }, text = { sizeText(it.localFileSizeBytes) }),
    PATH("File path", 380, false, rank = { it.localPath?.words() }, text = { it.localPath }),
    ADDED("Date added", 118, false, true, rank = { it.localDateAddedSeconds }, text = { song -> song.localDateAddedSeconds?.let { DAY.format(Instant.ofEpochSecond(it)) } }),
    ;

    val title: String get() = DesktopStrings["d_column_${name.lowercase()}", label]
}

private val DAY = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withZone(ZoneId.systemDefault())

private fun String.words(): String? = trim().lowercase().ifEmpty { null }

/** The scan writes a stand-in where a file names nobody; that is not an artist. */
private fun Song.statedArtist(): String? = artist.takeIf { it.isNotBlank() && it != "On This Computer" }

internal fun rateText(hz: Int): String {
    val khz = hz / 1000.0
    return if (hz >= 1_000_000) "%.1f MHz".format(Locale.ROOT, khz / 1000)
    else (if (khz % 1.0 == 0.0) "%.0f kHz" else "%.1f kHz").format(Locale.ROOT, khz)
}

/** The order a click on a heading asked for. */
@Immutable
internal data class TableOrder(val column: LibraryColumn, val down: Boolean) {
    /** [songs] in this order. Those without the detail come last either way, and equals run by title. */
    fun of(songs: List<Song>): List<Song> {
        class Ranked(val song: Song, val rank: Comparable<Any>?, val title: String)
        @Suppress("UNCHECKED_CAST")
        val ranked = songs.map { Ranked(it, column.rank(it) as Comparable<Any>?, it.title.lowercase()) }
        val (known, unknown) = ranked.partition { it.rank != null }
        val by = Comparator<Ranked> { a, b -> a.rank!!.compareTo(b.rank!!) }
        val title = compareBy<Ranked>({ it.title }, { it.song.localPath.orEmpty() })
        return ((known.sortedWith((if (down) by.reversed() else by).then(title))) + unknown.sortedWith(title)).map { it.song }
    }
}

/** One column as the listener left it. */
@Immutable
internal data class ColumnPlace(val column: LibraryColumn, val width: Int, val shown: Boolean)

/** The table's columns and order, kept between starts under [key]. */
@Stable
internal class LibraryTable(private val key: String, private val store: DesktopPersistence) {
    /** How far the columns are pushed sideways, for every row at once. */
    val across = ScrollState(0)
    var columns by mutableStateOf(read(store.string("${key}_columns")))
        private set
    var order by mutableStateOf(readOrder(store.string("${key}_column_sort")))
        private set

    val shown: List<ColumnPlace> get() = columns.filter { it.shown }

    fun sort(column: LibraryColumn, down: Boolean = order?.let { it.column == column && !it.down } ?: false) {
        if (column == LibraryColumn.ARTWORK) return
        order = TableOrder(column, down)
        store.saveString("${key}_column_sort", "${column.name}:${if (down) "DOWN" else "UP"}")
    }

    /** The width follows the pointer; [save] once it is let go. */
    fun resize(column: LibraryColumn, width: Int) = change(column) { it.copy(width = width.coerceIn(NARROWEST, WIDEST)) }

    fun show(column: LibraryColumn, shown: Boolean) {
        // The title names the row; without it a row could be anything.
        if (column == LibraryColumn.TITLE) return
        change(column) { it.copy(shown = shown) }
        save()
    }

    /** Swaps [column] with the shown one before or after it. */
    fun move(column: LibraryColumn, by: Int) {
        val list = shown
        val other = list.getOrNull(list.indexOfFirst { it.column == column } + by)?.column ?: return
        val from = columns.indexOfFirst { it.column == column }
        val to = columns.indexOfFirst { it.column == other }
        columns = columns.toMutableList().apply { add(to, removeAt(from)) }
    }

    fun save() = store.saveString("${key}_columns", columns.joinToString(",") { "${it.column.name}:${it.width}:${if (it.shown) 1 else 0}" })

    fun reset() {
        columns = usual
        save()
    }

    private fun change(column: LibraryColumn, with: (ColumnPlace) -> ColumnPlace) {
        columns = columns.map { if (it.column == column) with(it) else it }
    }

    internal companion object {
        const val NARROWEST = 48
        const val WIDEST = 900
        val usual = LibraryColumn.entries.map { ColumnPlace(it, it.width, it.shown) }

        /** What was saved, less names this version does not know, and with columns it did not know yet at the end. */
        fun read(saved: String): List<ColumnPlace> {
            val kept = saved.split(',').mapNotNull { one ->
                val (name, width, shown) = one.split(':').takeIf { it.size == 3 } ?: return@mapNotNull null
                val column = LibraryColumn.entries.firstOrNull { it.name == name } ?: return@mapNotNull null
                ColumnPlace(column, (width.toIntOrNull() ?: column.width).coerceIn(NARROWEST, WIDEST), shown == "1" || column == LibraryColumn.TITLE)
            }.distinctBy { it.column }
            return kept + usual.filter { one -> kept.none { it.column == one.column } }
        }

        fun readOrder(saved: String): TableOrder? = saved.split(':').takeIf { it.size == 2 }?.let { (name, way) ->
            LibraryColumn.entries.firstOrNull { it.name == name && it != LibraryColumn.ARTWORK }?.let { TableOrder(it, way == "DOWN") }
        }
    }
}

/** Every column with a tick, and the way back to the usual layout. */
internal fun columnEntries(table: LibraryTable): List<BrioMenuEntry> =
    table.columns.map { place ->
        BrioMenuEntry.Item(place.column.title, selected = place.shown, enabled = place.column != LibraryColumn.TITLE, keepOpen = true) { table.show(place.column, !place.shown) }
    } + BrioMenuEntry.Divider + BrioMenuEntry.Item(DesktopStrings["d_reset_columns", "Reset columns"], Icons.Rounded.Restore, onClick = table::reset)

private val LEAD = 48.dp
private val TAIL = 78.dp

/** The headings, which stay at the top while the songs move under them. */
@Composable
internal fun TableHeader(table: LibraryTable, modifier: Modifier = Modifier) {
    val tokens = LocalBrioTokens.current
    Row(
        modifier.fillMaxWidth().height(38.dp).clip(tokens.shape).background(tokens.panel).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("#", Modifier.width(LEAD), color = tokens.textDim, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
        Row(Modifier.weight(1f).horizontalScroll(table.across)) {
            table.shown.forEach { place -> key(place.column) { Heading(table, place) } }
        }
        Box(Modifier.width(TAIL), contentAlignment = Alignment.CenterEnd) {
            BrioDropdownIcon(Icons.Rounded.ViewColumn, DesktopStrings["d_columns", "Columns"], columnEntries(table))
        }
    }
}

/** An icon that opens a menu. */
@Composable
internal fun BrioDropdownIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, entries: List<BrioMenuEntry>) {
    var open by remember { mutableStateOf(false) }
    Box {
        BrioIconButton(icon, label, { open = true }, active = open, size = 32.dp)
        BrioMenu(open, { open = false }, entries, alignEnd = true)
    }
}

@Composable
private fun Heading(table: LibraryTable, place: ColumnPlace) {
    val tokens = LocalBrioTokens.current
    val column = place.column
    val order = table.order?.takeIf { it.column == column }
    var menu by remember { mutableStateOf(false) }
    // How far the heading in hand has been dragged from its place.
    var pulled by remember { mutableFloatStateOf(0f) }
    var held by remember { mutableStateOf(false) }
    val now by rememberUpdatedState(place)
    val sortable = column != LibraryColumn.ARTWORK
    val spoken = when {
        order == null -> ""
        order.down -> DesktopStrings["d_sorted_down", "Sorted, highest first"]
        else -> DesktopStrings["d_sorted_up", "Sorted, lowest first"]
    }
    Box(Modifier.width(place.width.dp).height(38.dp).zIndex(if (held) 1f else 0f).graphicsLayer { translationX = pulled; alpha = if (held) 0.75f else 1f }) {
        Row(
            Modifier
                .fillMaxSize()
                .contextClick { menu = true }
                .onKeyEvent { event -> (event.type == KeyEventType.KeyDown && (event.key == Key.Menu || event.key == Key.F10 && event.isShiftPressed)).also { if (it) menu = true } }
                .brioClick(RoundedCornerShape(6.dp), pressScale = 1f) { if (sortable) table.sort(column) else menu = true }
                .pointerInput(column) {
                    detectHorizontalDragGestures(
                        onDragStart = { held = true },
                        onDragEnd = { held = false; pulled = 0f; table.save() },
                        onDragCancel = { held = false; pulled = 0f; table.save() },
                    ) { change, by ->
                        change.consume()
                        pulled += by
                        val list = table.shown
                        val at = list.indexOfFirst { it.column == column }
                        val way = if (pulled > 0) 1 else -1
                        val next = list.getOrNull(at + way)?.width?.dp?.toPx() ?: return@detectHorizontalDragGestures
                        // Past the middle of its neighbour the two change places, and the pointer keeps its hold.
                        if (pulled * way > next / 2) {
                            table.move(column, way)
                            pulled -= way * next
                        }
                    }
                }
                .semantics { contentDescription = column.title; stateDescription = spoken }
                .padding(start = 10.dp, end = 12.dp),
            horizontalArrangement = if (column.figures) androidx.compose.foundation.layout.Arrangement.End else androidx.compose.foundation.layout.Arrangement.Start,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (sortable) Text(
                column.title,
                Modifier.weight(1f, fill = false),
                color = if (order != null) tokens.text else tokens.textDim,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (order != null) Icon(if (order.down) Icons.Rounded.ArrowDownward else Icons.Rounded.ArrowUpward, null, tint = tokens.text, modifier = Modifier.padding(start = 3.dp).size(13.dp))
        }
        // The edge that sets the width: dragged, or double-clicked for the usual one.
        Box(
            Modifier
                .align(Alignment.CenterEnd)
                .width(9.dp)
                .fillMaxHeight()
                .pointerHoverIcon(PointerIcon(Cursor(Cursor.E_RESIZE_CURSOR)))
                .pointerInput(column) { detectTapGestures(onDoubleTap = { table.resize(column, column.width); table.save() }) }
                .pointerInput(column) {
                    var wide = 0f
                    detectHorizontalDragGestures(onDragStart = { wide = now.width.toFloat() }, onDragEnd = table::save, onDragCancel = table::save) { change, by ->
                        change.consume()
                        wide += by.toDp().value
                        table.resize(column, wide.toInt())
                    }
                },
            contentAlignment = Alignment.Center,
        ) { Box(Modifier.width(1.dp).height(16.dp).background(tokens.edge)) }
        BrioMenu(
            menu, { menu = false },
            listOfNotNull(
                BrioMenuEntry.Header(column.title),
                if (sortable) BrioMenuEntry.Item(DesktopStrings["d_sort_up", "Lowest first"], Icons.Rounded.ArrowUpward, selected = order?.down == false) { table.sort(column, false) } else null,
                if (sortable) BrioMenuEntry.Item(DesktopStrings["d_sort_down", "Highest first"], Icons.Rounded.ArrowDownward, selected = order?.down == true) { table.sort(column, true) } else null,
                if (sortable) BrioMenuEntry.Divider else null,
                BrioMenuEntry.Item(DesktopStrings["d_move_left", "Move left"], Icons.Rounded.ChevronLeft, enabled = table.shown.firstOrNull()?.column != column) { table.move(column, -1); table.save() },
                BrioMenuEntry.Item(DesktopStrings["d_move_right", "Move right"], Icons.Rounded.ChevronRight, enabled = table.shown.lastOrNull()?.column != column) { table.move(column, 1); table.save() },
                BrioMenuEntry.Item(DesktopStrings["d_wider", "Wider"], keepOpen = true) { table.resize(column, now.width + 24); table.save() },
                BrioMenuEntry.Item(DesktopStrings["d_narrower", "Narrower"], keepOpen = true) { table.resize(column, now.width - 24); table.save() },
                BrioMenuEntry.Item(DesktopStrings["d_hide_column", "Hide column"], Icons.Rounded.VisibilityOff, enabled = column != LibraryColumn.TITLE) { table.show(column, false) },
            ),
        )
    }
}

/** One song in the table. */
@Composable
internal fun TableRow(
    song: Song,
    number: Int,
    table: LibraryTable,
    actions: TrackActions,
    current: Boolean,
    modifier: Modifier = Modifier,
    selected: Boolean? = null,
    dimmed: Boolean = false,
    compact: Boolean = false,
) {
    val tokens = LocalBrioTokens.current
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    ReportCover(source, song.thumbnailUrl)
    Row(
        modifier
            .fillMaxWidth()
            .height(if (compact) 34.dp else 44.dp)
            .hoverable(source)
            .contextClick { actions.onMenu(song) }
            .brioClick(tokens.shape, pressScale = 1f) { actions.onPlay(song) }
            .then(if (current || selected == true) Modifier.background(tokens.selected) else Modifier)
            .then(if (dimmed) Modifier.alpha(0.45f) else Modifier)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(LEAD), contentAlignment = Alignment.Center) {
            when {
                selected != null -> SelectBox(selected)
                current -> Marker(if (tokens.light) tokens.text else Color.White)
                hovered -> Icon(BitChordIcons.Play, null, tint = tokens.text, modifier = Modifier.size(16.dp))
                else -> Text("%,d".format(number), color = tokens.textDim, style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
            }
        }
        Row(Modifier.weight(1f).horizontalScroll(table.across), verticalAlignment = Alignment.CenterVertically) {
            table.shown.forEach { place -> key(place.column) { Detail(song, place, current, compact) } }
        }
        actions.onToggleLike?.let { toggle ->
            val liked = song.videoId in actions.likedIds
            RowIcon(if (liked) BitChordIcons.HeartFilled else BitChordIcons.Heart, if (liked) "Unlike" else "Like", { toggle(song) }, active = liked)
        } ?: Spacer(Modifier.width(34.dp))
        MoreButton({ actions.onMenu(song) })
    }
}

@Composable
private fun Detail(song: Song, place: ColumnPlace, current: Boolean, compact: Boolean) {
    val tokens = LocalBrioTokens.current
    val column = place.column
    if (column == LibraryColumn.ARTWORK) {
        Box(Modifier.width(place.width.dp).padding(start = 10.dp)) {
            BrioCover(song.thumbnailUrl, Modifier.size(if (compact) 26.dp else 34.dp).clip(RoundedCornerShape(4.dp)), px = 96)
        }
        return
    }
    val text = remember(song, column) { column.text(song)?.takeIf(String::isNotBlank) }
    Text(
        text ?: "–",
        Modifier.width(place.width.dp).padding(start = 10.dp, end = 12.dp)
            .then(if (text == null) Modifier.semantics { contentDescription = "${column.title}: ${DesktopStrings["d_not_stated", "not in the file"]}" } else Modifier),
        color = when {
            text == null -> tokens.textDim.copy(alpha = 0.45f)
            column == LibraryColumn.TITLE -> tokens.text
            else -> tokens.textSoft
        },
        style = MaterialTheme.typography.bodySmall.let { if (column == LibraryColumn.TITLE) MaterialTheme.typography.bodyMedium else it },
        fontWeight = if (column == LibraryColumn.TITLE) (if (current) FontWeight.Bold else FontWeight.Medium) else null,
        textAlign = if (column.figures) TextAlign.End else TextAlign.Start,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** A slim bar for the table's sideways reach, shown only when some of it is out of sight. */
@Composable
internal fun TableAcross(table: LibraryTable, modifier: Modifier = Modifier) {
    val tokens = LocalBrioTokens.current
    if (table.across.maxValue == 0 || table.across.maxValue == Int.MAX_VALUE) return
    androidx.compose.foundation.HorizontalScrollbar(
        androidx.compose.foundation.rememberScrollbarAdapter(table.across),
        modifier.fillMaxWidth().height(10.dp),
        style = androidx.compose.foundation.ScrollbarStyle(
            minimalHeight = 48.dp, thickness = 6.dp, shape = RoundedCornerShape(3.dp), hoverDurationMillis = 140,
            unhoverColor = tokens.textDim.copy(alpha = 0.35f), hoverColor = tokens.textDim.copy(alpha = 0.7f),
        ),
    )
}
