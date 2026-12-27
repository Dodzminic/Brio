package com.music.bitchord.desktop

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.TooltipArea
import androidx.compose.foundation.TooltipPlacement
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.toBitmap
import com.music.bitchord.data.model.Song
import com.music.bitchord.ui.player.ArtworkMeshBackdrop
import com.music.bitchord.ui.player.PlaybackQualityLabel
import com.music.bitchord.ui.player.rememberArtworkMesh
import java.awt.Cursor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image

// What the shared looks in brioLooks/common ask of the platform they stand on. Android's answers are in brioLooks/src/androidMain, the iPhone's in src/iosMain.

/** The picture behind [artwork], at most [size] pixels wide; null when there is none or it did not arrive. */
internal suspend fun signatureCover(artwork: Any?, size: Int): Image? {
    // The player hands over an address or a request it made itself; either way the machine wants its own size.
    val request = ((artwork as? ImageRequest)?.newBuilder() ?: ImageRequest.Builder(PlatformContext.INSTANCE).data(artwork ?: return null)).size(size).build()
    val bitmap = (SingletonImageLoader.get(PlatformContext.INSTANCE).execute(request) as? SuccessResult)?.image?.toBitmap() ?: return null
    return withContext(Dispatchers.Default) { Image.makeFromBitmap(bitmap) }
}

/** A cover at [px], for its colors only. */
internal suspend fun smallCover(url: String?, px: Int): ImageBitmap? = DesktopArtworkCache.load(url, px)

/** The pointer over a reel that can be turned. */
internal fun reelPointer(held: Boolean) = PointerIcon(Cursor(if (held) Cursor.MOVE_CURSOR else Cursor.HAND_CURSOR))

/** A phone has a Back that closes the panel; on the PC its own cross does. */
@Suppress("UNUSED_PARAMETER")
@Composable
internal fun PanelCloses(open: Boolean, close: () -> Unit) = Unit

/** A key's own explanation, for a pointer that rests on it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun KeyTip(text: String, shown: Boolean, modifier: Modifier, content: @Composable () -> Unit) = TooltipArea(
    tooltip = {
        if (shown) Text(
            text, color = Color.White, fontSize = 12.sp,
            modifier = Modifier.background(Color(0xE6202023), RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 4.dp),
        )
    },
    delayMillis = 600,
    tooltipPlacement = TooltipPlacement.CursorPoint(offset = DpOffset(0.dp, 16.dp)),
    modifier = modifier,
    content = content,
)

/** What is playing, for a machine's display; blank until the engine knows. */
@Composable
internal fun playingFormat(): String {
    val pipeline by DesktopPlayerHost.pipeline.collectAsState()
    return formatLine(pipeline.sourceFormat?.codec, pipeline.sourceFormat?.sampleRateHz ?: pipeline.decodedSampleRateHz, pipeline.sourceFormat?.channels ?: pipeline.decodedChannels)
}

/** A picture that ships with the app, by its path; null when it is not there. */
internal fun signatureFile(path: String): ByteArray? = SignatureGeometry.javaClass.getResourceAsStream("/$path")?.use { it.readBytes() }

/** The room behind a machine, in the cover's own colors. */
@Composable
internal fun MachineRoom(cover: String?, modifier: Modifier) = ArtworkMeshBackdrop(rememberArtworkMesh(cover), modifier)

/** The player's own quality badge, on a machine's display. */
@Composable
internal fun QualityLabel(song: Song, loading: Boolean) = PlaybackQualityLabel(song, loading)
