package com.music.bitchord.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.ROW_ART_PX
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.ui.components.PAGE_GUTTER
import com.music.bitchord.ui.components.SearchPlayingBars
import com.music.bitchord.ui.components.contextClick
import com.music.bitchord.ui.components.longPressMenuClickable
import com.music.bitchord.ui.graphics.rememberBrowseArtworkRequest

// The parts Brio for Windows builds its Home, Library and Local Music from, sized for fingers. Only a Brio look draws them.

private val TileShape = RoundedCornerShape(14.dp)
private val TILE_GAP = 10.dp

/** How many places of at least [min] fit side by side in [width]. */
internal fun tilesAcross(width: Dp, min: Dp, most: Int): Int = ((width + TILE_GAP) / (min + TILE_GAP)).toInt().coerceIn(1, most)

@Composable
private fun Modifier.tile(): Modifier = clip(TileShape)
    .background(MaterialTheme.colorScheme.surfaceContainerLow)
    .border(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f), TileShape)

/** [count] tiles in equal columns between the page's edges, every row as high as its highest tile. */
@Composable
fun BrioTiles(count: Int, modifier: Modifier = Modifier, min: Dp = 150.dp, most: Int = 4, tile: @Composable (Int, Modifier) -> Unit) {
    BoxWithConstraints(modifier.fillMaxWidth().padding(horizontal = PAGE_GUTTER)) {
        val across = minOf(tilesAcross(maxWidth, min, most), count.coerceAtLeast(1))
        Column(verticalArrangement = Arrangement.spacedBy(TILE_GAP)) {
            for (row in 0 until count step across) {
                Row(Modifier.height(IntrinsicSize.Max), Arrangement.spacedBy(TILE_GAP)) {
                    repeat(across) { at ->
                        val cell = Modifier.weight(1f).fillMaxHeight()
                        if (row + at < count) tile(row + at, cell) else Spacer(cell)
                    }
                }
            }
        }
    }
}

/** A place to go to: its icon, its name, and what is in it. */
@Composable
fun BrioPlace(icon: ImageVector, title: String, detail: String?, onClick: () -> Unit, modifier: Modifier = Modifier, logo: Painter? = null) {
    Row(
        modifier.tile().clickable(onClick = onClick).heightIn(min = 60.dp).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(logo ?: rememberVectorPainter(icon), null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (!detail.isNullOrBlank()) Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** One fact about the listening: what it is, the figure or name, and a line about it. */
@Composable
fun BrioStat(label: String, value: String, detail: String?, artwork: String?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.tile().clickable(onClick = onClick).heightIn(min = 92.dp).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(value, style = if (artwork == null) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, maxLines = if (artwork == null) 1 else 2, overflow = TextOverflow.Ellipsis)
            if (!detail.isNullOrBlank()) Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (artwork != null) Cover(artwork, Modifier.padding(start = 10.dp).size(44.dp).clip(RoundedCornerShape(8.dp)))
    }
}

/** Recently played: three rows of small cards, and the rest behind Show all. */
@Composable
internal fun BrioRecents(shelf: HomeShelf, onOpen: (ShelfItem) -> Unit, onMenu: ((ShelfItem) -> Unit)?, isCurrent: (ShelfItem) -> Boolean, isPlaying: Boolean, viewportWidth: Dp) {
    var all by remember(shelf.title) { mutableStateOf(false) }
    val min = if (viewportWidth < 600.dp) 150.dp else 230.dp
    val brief = tilesAcross(viewportWidth - PAGE_GUTTER * 2, min, 5) * 3
    val shown = if (all) shelf.items else shelf.items.take(brief)
    Column(Modifier.padding(bottom = 24.dp)) {
        SectionHeader(shelf.title, shelf.subtitle, onShowAll = { all = true }.takeIf { shown.size < shelf.items.size })
        BrioTiles(shown.size, min = min, most = 5) { at, cell ->
            val item = shown[at]
            val menu = onMenu?.let { { it(item) } }
            Row(cell.tile().longPressMenuClickable(onClick = { onOpen(item) }, onLongClick = menu).contextClick(menu), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(56.dp)) {
                    Cover(item.thumbnailUrl, Modifier.matchParentSize())
                    if (isPlaying && isCurrent(item)) SearchPlayingBars(Modifier.align(Alignment.Center))
                }
                Column(Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 6.dp)) {
                    Text(item.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(localizeCardSubtitle(item.subtitle), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun Cover(url: String?, modifier: Modifier) = AsyncImage(
    model = rememberBrowseArtworkRequest(url.artworkAt(ROW_ART_PX), ROW_ART_PX),
    contentDescription = null,
    contentScale = ContentScale.Crop,
    modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant),
)
