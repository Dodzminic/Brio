package com.music.bitchord.looks

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.model.Song
import com.music.bitchord.desktop.DesktopArtwork
import kotlin.math.max

internal val INK = Color(0xFFF3EFE9)
internal val INK_DIM = Color(0xB3F3EFE9)

/** What plays next, in a machine's drawer. */
@Composable
internal fun QueueList(queue: List<Song>, at: Int, onJumpTo: (Int) -> Unit) {
    val list = rememberLazyListState(max(0, at - 1))
    LazyColumn(Modifier.fillMaxSize(), list) {
        itemsIndexed(queue, key = { i, song -> song.queueEntryId ?: "$i ${song.videoId}" }) { i, song ->
            Row(Modifier.fillMaxWidth().clickable { onJumpTo(i) }.background(if (i == at) Color(0x1FFFFFFF) else Color.Transparent).padding(horizontal = 14.dp, vertical = 7.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                DesktopArtwork(song.thumbnailUrl, Modifier.size(42.dp).clip(RoundedCornerShape(4.dp)), px = 120)
                Column {
                    Text(song.title, color = INK, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                    Text(song.artist, color = INK_DIM, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
