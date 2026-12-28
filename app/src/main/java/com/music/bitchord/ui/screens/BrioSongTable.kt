package com.music.bitchord.ui.screens

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.music.bitchord.R
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.settings.LocalMusicSort
import com.music.bitchord.ui.components.PAGE_GUTTER
import java.util.Locale

/**
 * What a wide song list says beside the title: the PC's library table, with the columns a tablet has room for.
 * [from] is the page width a column needs; [up] and [down] are the orders its heading asks for.
 */
internal enum class SongColumn(val label: Int, val width: Dp, val from: Dp, val up: LocalMusicSort, val down: LocalMusicSort, val text: (Song) -> String?) {
    ALBUM(R.string.sort_album, 190.dp, 640.dp, LocalMusicSort.ALBUM_ASC, LocalMusicSort.ALBUM_DESC, { it.albumName }),
    GENRE(R.string.sort_genre, 120.dp, 940.dp, LocalMusicSort.GENRE_ASC, LocalMusicSort.GENRE_DESC, { it.localGenre }),
    YEAR(R.string.sort_year, 64.dp, 860.dp, LocalMusicSort.YEAR_ASC, LocalMusicSort.YEAR_DESC, { song -> song.localYear?.takeIf { it > 0 }?.toString() }),
    QUALITY(R.string.sort_sample_rate_label, 150.dp, 860.dp, LocalMusicSort.SAMPLE_RATE_ASC, LocalMusicSort.SAMPLE_RATE_DESC, ::fileQuality),
    DURATION(R.string.sort_duration, 84.dp, 640.dp, LocalMusicSort.DURATION_ASC, LocalMusicSort.DURATION_DESC, { it.durationText }),
    ;

    companion object {
        /** None on a phone: its rows stay as they are. */
        fun fitting(width: Dp): List<SongColumn> = entries.filter { width >= it.from }
    }
}

/** "FLAC · 24/96", as far as the file states it. */
internal fun fileQuality(song: Song): String? {
    val rate = song.localSampleRateHz?.takeIf { it > 0 }?.let { hz ->
        val khz = hz / 1000.0
        if (khz % 1.0 == 0.0) "%.0f".format(Locale.ROOT, khz) else "%.1f".format(Locale.ROOT, khz)
    }
    val depth = song.localBitsPerSample?.takeIf { it > 0 }
    val numbers = if (rate != null && depth != null) "$depth/$rate" else rate?.let { "$it kHz" }
    return listOfNotNull(song.localFormat?.takeIf { it.isNotBlank() }, numbers).joinToString(" · ").ifEmpty { null }
}

/** Keeps the order [view] of [folder] is shown in, for this run and the next. */
internal fun LocalFolderState.sortBy(context: Context, folder: String, view: LocalFolderTab, order: LocalMusicSort) {
    groupSorts = groupSorts + (view to order)
    savedScrollByTab = savedScrollByTab - view
    context.getSharedPreferences("local_music_view", 0).edit().putString("sort:$folder:${view.name}", order.name).apply()
}

/** The headings. A tap orders by that column, a second one turns the order round. */
@Composable
internal fun SongTableHead(columns: List<SongColumn>, sort: LocalMusicSort, offered: List<LocalMusicSort>, color: Color, onSort: (LocalMusicSort) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = PAGE_GUTTER), verticalAlignment = Alignment.CenterVertically) {
        Heading(stringResource(R.string.sort_title), Modifier.padding(start = 66.dp).weight(1f), LocalMusicSort.TITLE_ASC, LocalMusicSort.TITLE_DESC, sort, offered, color, onSort)
        columns.forEach { Heading(stringResource(it.label), Modifier.width(it.width), it.up, it.down, sort, offered, color, onSort) }
        // The room the row's own ⋮ takes.
        Row(Modifier.width(22.dp)) {}
    }
}

@Composable
private fun Heading(label: String, modifier: Modifier, up: LocalMusicSort, down: LocalMusicSort, sort: LocalMusicSort, offered: List<LocalMusicSort>, color: Color, onSort: (LocalMusicSort) -> Unit) {
    val on = sort == up || sort == down
    val ink = if (on) MaterialTheme.colorScheme.onSurface else color
    Row(
        modifier
            .heightIn(min = 44.dp)
            .then(if (up in offered || down in offered) Modifier.clickable(role = Role.Button) { onSort(if (sort == up) down else up) } else Modifier)
            .semantics { if (on) stateDescription = if (sort == up) "A–Z" else "Z–A" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f, fill = false), color = ink, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (on) Icon(if (sort == up) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward, null, Modifier.padding(start = 4.dp).size(14.dp), tint = ink)
    }
}

/** A song's own details under those headings. An empty place is a detail the file does not state. */
@Composable
internal fun SongTableCells(song: Song, columns: List<SongColumn>, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        columns.forEach {
            Text(
                it.text(song).orEmpty(),
                Modifier.width(it.width).padding(end = 12.dp),
                color = color,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Start,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
