package com.music.bitchord.desktop.refined

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LocalPinnableContainer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.music.bitchord.data.model.Song
import com.music.bitchord.ui.components.contextClick
import com.music.bitchord.desktop.DesktopStrings
import com.music.bitchord.ui.components.LocalReduceMotion
import com.music.bitchord.ui.components.brioScrollbar
import com.music.bitchord.ui.icons.BitChordIcons
import com.music.bitchord.ui.player.QueueSection
import com.music.bitchord.ui.player.QueueTrack
import com.music.bitchord.ui.player.QueueTracks
import com.music.bitchord.ui.player.edgeScrollSpeed
import com.music.bitchord.ui.player.splitQueue
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

internal class RefinedQueueArgs(
    val songs: List<Song>,
    val index: Int,
    val isPlaying: Boolean,
    val autoplay: Boolean,
    /** The order is a party host's: look, don't touch. */
    val locked: Boolean,
    val onJumpTo: (Int) -> Unit,
    val onRemove: (Int) -> Unit,
    val onMove: (Int, Int) -> Unit,
    val onClear: () -> Unit,
    val onMenu: (Song) -> Unit,
)

private val ROW = 56.dp

/** What is playing, then everything still to come in the sections it plays in. */
@Composable
internal fun RefinedQueue(args: RefinedQueueArgs, list: LazyListState = rememberLazyListState(), drag: QueueDragging = remember(list) { QueueDragging(list) }) {
    val tracks = remember(args.songs, args.index) { splitQueue(args.songs, args.index) }
    drag.tracks = tracks
    drag.rowPx = with(LocalDensity.current) { ROW.toPx() }
    drag.still = LocalReduceMotion.current
    drag.onMove = args.onMove
    val zone = with(LocalDensity.current) { 44.dp.toPx() }
    LaunchedEffect(drag.key) { if (drag.key != null) drag.follow(zone) }

    val coming = tracks.user.size + tracks.context.size + tracks.autoplay.size
    val from = tracks.context.firstOrNull()?.song?.let { song -> song.playbackSource?.takeIf { it.isNotBlank() } ?: song.albumName?.takeIf { it.isNotBlank() } }
    // One section needs no name of its own under "Up next".
    val named = tracks.user.isNotEmpty() || tracks.autoplay.isNotEmpty() || from != null
    LazyColumn(Modifier.fillMaxSize().brioScrollbar(list), list, PaddingValues(end = 12.dp, bottom = 12.dp)) {
        tracks.nowPlaying?.let { now ->
            item("now-head") { QueueHead(DesktopStrings["now_playing", "Now playing"]) }
            item(now.key) { QueueRow(now, args, null, current = true, Modifier.animateItem(brioSpec(BrioMotion.CARD), brioSpec(BrioMotion.CARD), null)) }
        }
        item("next-head") { QueueHead("${DesktopStrings["up_next", "Up next"]} · ${if (coming == 1) "1 track" else "%,d tracks".format(coming)}") }
        if (tracks.user.isNotEmpty()) item("user-head") {
            SectionLabel(DesktopStrings["next_in_queue", "Next in queue"]) { if (!args.locked) QuietAction(DesktopStrings["clear", "Clear"], args.onClear) }
        }
        rows(tracks.user, args, drag)
        if (tracks.context.isNotEmpty() && named) item("context-head") {
            SectionLabel(if (from != null) DesktopStrings.format("next_from", from, fallback = "Next from: $from") else DesktopStrings["queue", "Queue"])
        }
        rows(tracks.context, args, drag)
        if (args.autoplay || tracks.autoplay.isNotEmpty()) item("autoplay-head") {
            SectionLabel(
                DesktopStrings["autoplay", "AutoPlay"],
                if (tracks.autoplay.isEmpty()) DesktopStrings["autoplay_empty_description", "Similar music will keep playing"]
                else DesktopStrings["autoplay_queue_description", "Similar music, selected to play next"],
            )
        }
        rows(tracks.autoplay, args, drag)
        if (coming == 0 && !args.autoplay) item("nothing") {
            Text("Nothing queued. Choose Add to queue on any song.", Modifier.padding(vertical = 10.dp), color = LocalBrioTokens.current.textDim, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

private fun LazyListScope.rows(tracks: List<QueueTrack>, args: RefinedQueueArgs, drag: QueueDragging) = items(tracks, { it.key }, { "row" }) { track ->
    // The list has already put a dropped row where it was let go, so nothing travels there again.
    val travel = if (drag.landing) null else brioSpec<androidx.compose.ui.unit.IntOffset>(BrioMotion.CARD)
    QueueRow(track, args, drag, false, Modifier.animateItem(brioSpec(BrioMotion.CARD), travel, brioSpec(BrioMotion.HOVER)))
}

@Composable
private fun QueueHead(title: String) = Text(
    title, Modifier.padding(top = 12.dp, bottom = 6.dp), color = LocalBrioTokens.current.text,
    style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1,
)

@Composable
private fun SectionLabel(title: String, about: String = "", trailing: @Composable () -> Unit = {}) {
    val tokens = LocalBrioTokens.current
    Row(Modifier.fillMaxWidth().padding(top = 4.dp).heightIn(min = 34.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = tokens.textDim, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (about.isNotEmpty()) Text(about, color = tokens.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        trailing()
    }
}

@Composable
private fun LazyItemScope.QueueRow(track: QueueTrack, args: RefinedQueueArgs, drag: QueueDragging?, current: Boolean, modifier: Modifier) {
    val tokens = LocalBrioTokens.current
    val song = track.song
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    var focused by remember { mutableStateOf(false) }
    val held = drag?.key == track.key
    val open = hovered || focused || held
    val aside by animateFloatAsState(drag?.shiftOf(track) ?: 0f, brioSpec(BrioMotion.CARD), label = "aside")
    val lift by animateFloatAsState(if (held) 1f else 0f, brioSpec(BrioMotion.HOVER), label = "lift")
    // The row stays alive, and with it the drag, when the list scrolls its place out of sight.
    val pin = LocalPinnableContainer.current
    if (held) DisposableEffect(pin) {
        val handle = pin?.pin()
        onDispose { handle?.release() }
    }
    Row(
        (if (held) Modifier else modifier)
            .zIndex(if (held) 1f else 0f)
            .graphicsLayer {
                translationY = if (held) drag!!.offset else if (drag?.key != null) aside else 0f
                val scale = 1f + 0.02f * lift
                scaleX = scale
                scaleY = scale
                shadowElevation = 14.dp.toPx() * lift
                shape = RoundedCornerShape(10.dp)
            }
            .fillMaxWidth().height(ROW)
            .onFocusChanged { focused = it.hasFocus }
            .hoverable(source)
            .contextClick { args.onMenu(song) }
            .brioClick(tokens.shape, !current && !args.locked, pressScale = 0.992f) { args.onJumpTo(track.timelineIndex) }
            .then(if (held) Modifier.background(tokens.raised) else if (current) Modifier.background(tokens.selected) else Modifier)
            .padding(start = 8.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(5.dp)), contentAlignment = Alignment.Center) {
            BrioCover(song.thumbnailUrl, Modifier.fillMaxSize(), px = 96)
            if (current || (hovered && !args.locked)) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)), contentAlignment = Alignment.Center) {
                if (current && args.isPlaying) Marker() else Icon(BitChordIcons.Play, null, tint = Color.White, modifier = Modifier.size(17.dp))
            }
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(song.title, color = tokens.text, style = MaterialTheme.typography.bodyMedium, fontWeight = if (current) FontWeight.Bold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (song.artist.isNotBlank()) Text(song.artist, color = tokens.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        // The length at rest; what can be done to the row under the pointer or the keyboard.
        if (!open) song.durationText?.let { Text(it, Modifier.padding(end = 6.dp), color = tokens.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 1) }
        else if (!held) {
            if (!current && !args.locked) RowIcon(Icons.Rounded.Close, DesktopStrings["remove_from_queue", "Remove from queue"], { args.onRemove(track.timelineIndex) })
            MoreButton({ args.onMenu(song) })
        }
        if (drag != null && !args.locked) Handle(track, drag, open)
    }
}

@Composable
private fun Handle(track: QueueTrack, drag: QueueDragging, lit: Boolean) {
    val tokens = LocalBrioTokens.current
    val scope = rememberCoroutineScope()
    val key by rememberUpdatedState(track.key)
    Box(
        Modifier.width(26.dp).height(ROW).pointerHoverIcon(PointerIcon.Hand).pointerInput(drag) {
            detectDragGestures(
                onDragStart = { drag.start(key) },
                onDragEnd = { scope.launch { drag.drop() } },
                onDragCancel = { drag.cancel() },
            ) { change, by ->
                change.consume()
                drag.drag(by.y)
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Rounded.DragHandle, DesktopStrings["drag_to_reorder", "Drag to reorder"], tint = tokens.textDim.copy(alpha = if (lit) 1f else 0.5f), modifier = Modifier.size(19.dp))
    }
}

/**
 * One row being carried within its own section. The queue is changed once, when the row is let go;
 * until then its neighbours only step aside.
 */
internal class QueueDragging(private val list: LazyListState) {
    var tracks: QueueTracks = QueueTracks.EMPTY
    var rowPx = 0f
    var still = false
    var onMove: (Int, Int) -> Unit = { _, _ -> }

    var key by mutableStateOf<String?>(null)
        private set
    /** True for the frames in which the list takes on the order just made. */
    var landing by mutableStateOf(false)
        private set
    private var finger by mutableFloatStateOf(0f)
    private var scrolled by mutableFloatStateOf(0f)
    private var top = 0f
    private var dropping = false

    private fun section(): List<QueueTrack> = QueueSection.entries.map { tracks[it] }.firstOrNull { rows -> rows.any { it.key == key } }.orEmpty()

    /** How far the held row stands from its place in the list, kept within its section. */
    val offset: Float
        get() {
            val rows = section()
            val at = rows.indexOfFirst { it.key == key }
            if (at < 0) return 0f
            return (finger + scrolled).coerceIn(-at * rowPx, (rows.lastIndex - at) * rowPx)
        }

    private fun steps() = if (rowPx > 0f) (offset / rowPx).roundToInt() else 0

    fun shiftOf(track: QueueTrack): Float {
        if (key == null || track.key == key) return 0f
        val rows = section()
        val at = rows.indexOfFirst { it.key == key }
        val mine = rows.indexOfFirst { it.key == track.key }
        if (at < 0 || mine < 0) return 0f
        val to = at + steps()
        return when (mine) {
            in (at + 1)..to -> -rowPx
            in to until at -> rowPx
            else -> 0f
        }
    }

    fun start(which: String) {
        if (dropping) return
        finger = 0f
        scrolled = 0f
        top = list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == which }?.offset?.toFloat() ?: return
        key = which
    }

    fun drag(by: Float) {
        if (key != null && !dropping) finger += by
    }

    fun cancel() {
        key = null
    }

    suspend fun drop() {
        if (key == null || dropping) return
        dropping = true
        try {
            val steps = steps()
            val rest = Animatable(offset)
            finger = rest.value
            scrolled = 0f
            rest.animateTo(steps * rowPx, BrioMotion.spec(BrioMotion.HOVER, still)) { finger = value }
            val rows = section()
            val at = rows.indexOfFirst { it.key == key }
            val target = rows.getOrNull(at + steps)
            if (at >= 0 && target != null && steps != 0) {
                landing = true
                onMove(rows[at].timelineIndex, target.timelineIndex)
            }
            key = null
            repeat(2) { withFrameNanos { } }
        } finally {
            key = null
            landing = false
            dropping = false
        }
    }

    /** Scrolls the list under a row held near either end of it. */
    suspend fun follow(zone: Float) {
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val seconds = ((now - last) / 1e9f).coerceAtMost(1f / 30f)
            last = now
            if (dropping) continue
            val info = list.layoutInfo
            val speed = edgeScrollSpeed(top + finger, top + finger + rowPx, info.viewportStartOffset, info.viewportEndOffset, zone, rowPx * 7)
            // Not past the ends of the row's own section.
            if (speed != 0f && offset == finger + scrolled) scrolled += list.scrollBy(speed * seconds)
        }
    }
}
