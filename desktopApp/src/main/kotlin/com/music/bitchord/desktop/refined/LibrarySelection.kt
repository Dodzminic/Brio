package com.music.bitchord.desktop.refined

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.model.Song
import com.music.bitchord.desktop.DesktopKeys
import com.music.bitchord.desktop.DesktopLocalMusic
import com.music.bitchord.desktop.DesktopStrings
import com.music.bitchord.desktop.durationSeconds
import com.music.bitchord.ui.icons.BitChordIcons

/**
 * The songs picked out of a list, by id, so another order, a search or a new scan leaves them picked.
 * Ctrl picks one, Shift a stretch, and the tick boxes do both without the keyboard.
 */
@Stable
internal class LibrarySelection {
    var ids by mutableStateOf<Set<String>>(emptySet())
        private set

    /** Rows show tick boxes, and a click ticks instead of playing. */
    var on by mutableStateOf(false)
        private set

    /** Opened with its button: stays until it is closed, even with nothing ticked. */
    private var asked = false

    // Where a Shift click counts from, and what was picked before that stretch.
    private var anchor: String? = null
    private var before = emptySet<String>()

    fun open() { on = true; asked = true }

    fun close() { on = false; asked = false; ids = emptySet(); anchor = null; before = emptySet() }

    fun toggleMode() = if (on) close() else open()

    /** A click on [id] in the list [shown]. False when it was no pick, and the song should play. */
    fun click(id: String, ctrl: Boolean, shift: Boolean, shown: () -> List<String>): Boolean {
        if (shift) {
            val list = shown()
            val to = list.indexOf(id)
            val from = list.indexOf(anchor).takeIf { it >= 0 } ?: to
            if (to < 0) return false
            if (anchor == null || from == to) anchor = id
            ids = before + list.subList(minOf(from, to), maxOf(from, to) + 1)
            on = true
            return true
        }
        if (!ctrl && !on) return false
        ids = if (id in ids) ids - id else ids + id
        anchor = id
        before = ids
        on = asked || ids.isNotEmpty()
        return true
    }

    fun all(shown: List<String>) {
        if (shown.isEmpty()) return
        ids = ids + shown
        before = ids
        on = true
    }

    /** Lets go of songs that are no longer in the library. */
    fun keep(there: Set<String>) {
        if (ids.isEmpty() || there.containsAll(ids)) return
        ids = ids.filterTo(LinkedHashSet()) { it in there }
        before = before.filterTo(LinkedHashSet()) { it in there }
        on = asked || ids.isNotEmpty()
    }
}

/** What can be done with every picked song at once. Null is not offered. */
@Immutable
internal class BatchActions(
    val onPlay: (List<Song>) -> Unit = {},
    val onQueue: (List<Song>) -> Unit = {},
    val onPlaylist: (List<Song>) -> Unit = {},
    val onSend: ((List<Song>) -> Unit)? = null,
)

/** "3 songs selected · 12:40 · 96.2 MB": lengths and sizes only as far as the files state them. */
internal fun selectionLine(chosen: List<Song>, hidden: Int): String {
    val lengths = chosen.mapNotNull { it.durationText.durationSeconds().toInt().takeIf { s -> s > 0 } }
    val sizes = chosen.mapNotNull { it.localFileSizeBytes }
    fun part(known: Int, text: String) = if (known == chosen.size) text else DesktopStrings["d_at_least", "at least %s"].format(text)
    return listOfNotNull(
        DesktopStrings["d_n_selected", "%d selected"].format(chosen.size),
        if (lengths.isEmpty()) null else part(lengths.size, DesktopLocalMusic.clockText(lengths.sum())),
        if (sizes.isEmpty()) null else part(sizes.size, sizeText(sizes.sum())),
        if (hidden > 0) DesktopStrings["d_n_hidden", "%d more not shown here"].format(hidden) else null,
    ).joinToString(" · ")
}

/** Gives Ctrl+A and Escape to [selection] while its page is up. */
@Composable
internal fun SelectionKeys(selection: LibrarySelection, shown: () -> List<String>) {
    DisposableEffect(selection, shown) {
        val all = { selection.all(shown()); true }
        val clear = { selection.on.also { if (it) selection.close() } }
        DesktopKeys.selectAll = all
        DesktopKeys.clearSelection = clear
        onDispose {
            // Another page may have put its own there already.
            if (DesktopKeys.selectAll === all) DesktopKeys.selectAll = null
            if (DesktopKeys.clearSelection === clear) DesktopKeys.clearSelection = null
        }
    }
}

/** What is picked and what to do with it, over the foot of the list so it is there however far down the picking goes. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SelectionBar(
    chosen: List<Song>,
    hidden: Int,
    batch: BatchActions,
    onAll: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    more: @Composable RowScope.() -> Unit = {},
) {
    val tokens = LocalBrioTokens.current
    val some = chosen.isNotEmpty()
    FlowRow(
        modifier
            .widthIn(max = 1240.dp)
            .shadow(18.dp, tokens.shapeLarge)
            .clip(tokens.shapeLarge)
            .background(tokens.panel)
            .border(1.dp, tokens.edge, tokens.shapeLarge)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        Arrangement.spacedBy(8.dp),
        Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            selectionLine(chosen, hidden),
            Modifier.padding(horizontal = 6.dp).semantics { liveRegion = LiveRegionMode.Polite },
            color = tokens.text, style = MaterialTheme.typography.bodyMedium,
        )
        QuietAction(DesktopStrings["d_select_all", "Select all"], onAll)
        BrioButton(DesktopStrings["play", "Play"], { batch.onPlay(chosen) }, icon = BitChordIcons.Play, enabled = some)
        BrioButton(DesktopStrings["add_to_queue", "Add to queue"], { batch.onQueue(chosen) }, icon = BitChordIcons.Queue, enabled = some)
        BrioButton(DesktopStrings["add_to_playlist", "Add to playlist"], { batch.onPlaylist(chosen) }, icon = Icons.AutoMirrored.Rounded.PlaylistAdd, enabled = some)
        batch.onSend?.let { send -> BrioButton(DesktopStrings["d_send_to_device", "Send to device…"], { send(chosen) }, icon = Icons.Rounded.SaveAlt, enabled = some) }
        more()
        BrioButton(DesktopStrings["done", "Done"], onDone, primary = true)
    }
}
