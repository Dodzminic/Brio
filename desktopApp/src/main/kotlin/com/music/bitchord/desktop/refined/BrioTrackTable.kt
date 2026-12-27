package com.music.bitchord.desktop.refined

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.model.Song
import com.music.bitchord.desktop.DesktopStrings
import com.music.bitchord.ui.components.SearchPlayingBars
import com.music.bitchord.ui.components.SourceQuality
import com.music.bitchord.ui.components.contextClick
import com.music.bitchord.ui.components.sourceQualityBadge
import com.music.bitchord.ui.icons.BitChordIcons
import java.util.Locale

/** What a track list can say beside the title. [from] is the list width a column needs to be shown. */
internal enum class TrackColumn(val key: String, val label: String, val width: Dp?, val from: Dp) {
    ARTIST("artist", "Artist", null, 680.dp),
    ALBUM("album", "Album", null, 860.dp),
    QUALITY("d_quality", "Quality", 168.dp, 980.dp),
    SIZE("d_size", "Size", 78.dp, 1080.dp),
    PLAYED("d_played", "Played", 84.dp, 480.dp),
    DURATION("d_time", "Time", 56.dp, 0.dp),
}

/** The columns of [offered] that a list [width] wide has room for; the least needed go first. */
internal fun trackColumns(width: Dp, offered: Set<TrackColumn>): List<TrackColumn> =
    TrackColumn.entries.filter { it in offered && width >= it.from }

/** What a row can do; anything null is not offered. */
@Immutable
internal class TrackActions(
    val onPlay: (Song) -> Unit,
    val onMenu: (Song) -> Unit,
    val likedIds: Set<String> = emptySet(),
    val onToggleLike: ((Song) -> Unit)? = null,
    val downloadedIds: Set<String> = emptySet(),
    val downloading: Set<String> = emptySet(),
    val onDownload: ((Song) -> Unit)? = null,
    val onRemove: ((Song) -> Unit)? = null,
) {
    /** The same row with another answer to a click. */
    fun playing(onPlay: (Song) -> Unit) = TrackActions(onPlay, onMenu, likedIds, onToggleLike, downloadedIds, downloading, onDownload, onRemove)
}

/**
 * What is known about a song's sound, or nothing. A file on this computer says its own format; a
 * source's row says only what the source offered.
 */
internal fun Song.qualityText(): String {
    val format = localFormat?.takeIf { it.isNotBlank() }?.uppercase()
    val bits = localBitsPerSample?.takeIf { it > 0 }?.let { "$it-bit" }
    val rate = localSampleRateHz?.takeIf { it > 0 }?.let(::rateText)
    if (format != null || rate != null) return listOfNotNull(format, bits, rate).joinToString(" · ")
    return when (sourceQualityBadge()) {
        SourceQuality.DOLBY_ATMOS -> "Dolby Atmos"
        SourceQuality.HI_RES_LOSSLESS -> DesktopStrings["hi_res_lossless", "Hi-Res Lossless"]
        SourceQuality.LOSSLESS -> DesktopStrings["lossless", "Lossless"]
        SourceQuality.HIGH_QUALITY -> DesktopStrings["high_quality", "High quality"]
        null -> ""
    }
}

internal fun sizeText(bytes: Long?): String = when {
    bytes == null || bytes <= 0 -> ""
    bytes >= 10L shl 30 -> "%,.0f GB".format(Locale.ROOT, bytes / (1L shl 30).toDouble())
    bytes >= 1L shl 30 -> "%.2f GB".format(Locale.ROOT, bytes / (1L shl 30).toDouble())
    bytes >= 1L shl 20 -> "%.1f MB".format(Locale.ROOT, bytes / (1L shl 20).toDouble())
    else -> "${(bytes / 1024).coerceAtLeast(1)} KB"
}

private fun Song.cell(column: TrackColumn, played: String): String = when (column) {
    TrackColumn.ARTIST -> artist
    TrackColumn.ALBUM -> albumName.orEmpty()
    TrackColumn.QUALITY -> qualityText()
    TrackColumn.SIZE -> sizeText(localFileSizeBytes)
    TrackColumn.PLAYED -> played
    TrackColumn.DURATION -> durationText.orEmpty()
}

@Composable
private fun RowScope.Cell(column: TrackColumn, content: @Composable () -> Unit) {
    Box(
        (column.width?.let { Modifier.width(it) } ?: Modifier.weight(0.62f)).padding(start = 14.dp),
        contentAlignment = if (column == TrackColumn.DURATION || column == TrackColumn.SIZE) Alignment.CenterEnd else Alignment.CenterStart,
    ) { content() }
}

/** How wide a row's buttons are together, so the heading lines up over the columns. */
private fun TrackActions.width(): Dp = 34.dp * (1 + listOf(onToggleLike, onDownload, onRemove).count { it != null }) + 8.dp

@Composable
internal fun TrackHeader(
    columns: List<TrackColumn>,
    actions: TrackActions,
    numbered: Boolean = false,
    modifier: Modifier = Modifier,
    /** As the rows under it, so every heading stands over its own column. */
    compact: Boolean = false,
    cover: Boolean = true,
) {
    val tokens = LocalBrioTokens.current
    val style = MaterialTheme.typography.labelMedium
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().height(32.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (numbered) Text("#", Modifier.width(34.dp), color = tokens.textDim, style = style, textAlign = TextAlign.Center)
            if (cover) Spacer(Modifier.width(if (compact) 34.dp else 42.dp))
            Text(DesktopStrings["d_title", "Title"], Modifier.weight(1f).padding(start = if (cover) 12.dp else 4.dp), color = tokens.textDim, style = style, maxLines = 1)
            columns.forEach { Cell(it) { Text(DesktopStrings["d_col_${it.key}", it.label], color = tokens.textDim, style = style, maxLines = 1) } }
            Spacer(Modifier.width(actions.width()))
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(tokens.edge))
    }
}

/** One song in a list. */
@Composable
internal fun TrackRow(
    song: Song,
    columns: List<TrackColumn>,
    actions: TrackActions,
    current: Boolean,
    modifier: Modifier = Modifier,
    number: Int? = null,
    played: String = "",
    compact: Boolean = false,
    /** Off where every row would show the page's own cover. */
    cover: Boolean = true,
    /** Ticked or not while rows are being picked; null when they are not. */
    selected: Boolean? = null,
    /** A song whose file is out of reach. */
    dimmed: Boolean = false,
    /** Nothing to play yet, so nothing to click. */
    enabled: Boolean = true,
    /** Still being looked up. */
    waiting: Boolean = false,
    /** Off where the artist is the page's own. */
    byline: Boolean = true,
    /** Stand in for the list's own where a row has to say which one it is. */
    onPlay: (() -> Unit)? = null,
    onRemove: (() -> Unit)? = null,
) {
    val tokens = LocalBrioTokens.current
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    ReportCover(source, song.thumbnailUrl)
    Row(
        modifier
            .fillMaxWidth()
            .height(if (compact) tokens.rowCompact else tokens.rowComfortable)
            .hoverable(source)
            .contextClick(if (enabled) ({ actions.onMenu(song) }) else null)
            .brioClick(tokens.shape, enabled, pressScale = 0.992f) { if (onPlay != null) onPlay() else actions.onPlay(song) }
            .then(if (current || selected == true) Modifier.background(tokens.selected) else Modifier)
            .then(if (dimmed) Modifier.alpha(0.45f) else Modifier)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (number != null) {
            Box(Modifier.width(34.dp), contentAlignment = Alignment.Center) {
                when {
                    selected != null -> SelectBox(selected)
                    waiting -> CircularProgressIndicator(Modifier.size(12.dp), color = tokens.textDim, strokeWidth = 1.5.dp)
                    current && !cover -> Marker(if (tokens.light) tokens.text else Color.White)
                    hovered && !cover -> Icon(BitChordIcons.Play, null, tint = tokens.text, modifier = Modifier.size(16.dp))
                    else -> Text("$number", color = tokens.textDim, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        if (cover) {
            Box(Modifier.size(if (compact) 34.dp else 42.dp).clip(RoundedCornerShape(5.dp)), contentAlignment = Alignment.Center) {
                BrioCover(song.thumbnailUrl, Modifier.fillMaxSize(), px = 96)
                if (current || (hovered && enabled)) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)), contentAlignment = Alignment.Center) {
                    if (current) Marker() else Icon(BitChordIcons.Play, null, tint = Color.White, modifier = Modifier.size(18.dp))
                }
            }
        }
        Column(Modifier.weight(1f).padding(start = if (cover) 12.dp else 4.dp)) {
            Text(
                song.title,
                color = tokens.text,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (current) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (byline && TrackColumn.ARTIST !in columns && song.artist.isNotBlank()) {
                Text(song.artist, color = tokens.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        columns.forEach { column ->
            Cell(column) {
                Text(song.cell(column, played), color = tokens.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.width(8.dp))
        if (!enabled) {
            Spacer(Modifier.width(actions.width() - 8.dp))
            return@Row
        }
        actions.onToggleLike?.let { toggle ->
            val liked = song.videoId in actions.likedIds
            RowIcon(if (liked) BitChordIcons.HeartFilled else BitChordIcons.Heart, if (liked) "Unlike" else "Like", { toggle(song) }, active = liked)
        }
        actions.onDownload?.let { download ->
            when (song.videoId) {
                in actions.downloading -> Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(16.dp), color = tokens.accent, strokeWidth = 2.dp)
                }
                in actions.downloadedIds -> Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) {
                    Icon(BitChordIcons.Check, DesktopStrings["downloaded", "Downloaded"], tint = tokens.accent, modifier = Modifier.size(17.dp))
                }
                else -> RowIcon(BitChordIcons.Download, DesktopStrings["download", "Download"], { download(song) })
            }
        }
        if (onRemove != null) RowIcon(Icons.Rounded.Close, DesktopStrings["d_remove", "Remove"], onRemove)
        else if (actions.onRemove != null) Spacer(Modifier.width(34.dp))
        MoreButton({ actions.onMenu(song) })
    }
}

@Composable
internal fun SelectBox(on: Boolean) {
    val tokens = LocalBrioTokens.current
    val shape = RoundedCornerShape(5.dp)
    Box(Modifier.size(18.dp).clip(shape).background(if (on) tokens.accent else Color.Transparent).border(1.5.dp, if (on) tokens.accent else tokens.textDim, shape), contentAlignment = Alignment.Center) {
        if (on) Icon(BitChordIcons.Check, null, tint = tokens.onAccent, modifier = Modifier.size(14.dp))
    }
}

@Composable
internal fun Marker(tint: Color = Color.White) {
    if (LocalPlaying.current) SearchPlayingBars() else Icon(BitChordIcons.Play, null, tint = tint, modifier = Modifier.size(16.dp))
}
