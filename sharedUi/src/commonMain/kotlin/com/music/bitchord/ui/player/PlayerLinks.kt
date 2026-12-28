package com.music.bitchord.ui.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.model.ArtistCredit
import com.music.bitchord.data.model.Song

/**
 * Where the words of the player lead on a platform with a pointer. Each answers null when there is no page to open, and
 * then the words are only words. Asking never goes to the network. Not provided on a phone, where nothing changes.
 */
class PlayerLinks(
    val album: (Song) -> (() -> Unit)?,
    val artist: (Song, ArtistCredit) -> (() -> Unit)?,
    /** What reaches the speakers and how. */
    val quality: () -> Unit,
    val output: () -> Unit,
)

val LocalPlayerLinks = staticCompositionLocalOf<PlayerLinks?> { null }

fun Modifier.linkPointer(): Modifier = pointerHoverIcon(PointerIcon.Hand)

private val LinkShape = RoundedCornerShape(4.dp)

/**
 * Text that opens something: a hand, and a thin line under it while the pointer is on it or the keyboard is. Enter opens
 * it too. [line] is off for a picture, which only answers with the hand and a little more light.
 */
fun Modifier.playerLink(color: Color, label: String? = null, line: Boolean = true, onOpen: () -> Unit): Modifier = composed {
    val touch = remember { MutableInteractionSource() }
    val hovered by touch.collectIsHoveredAsState()
    val focused by touch.collectIsFocusedAsState()
    linkPointer()
        .clip(LinkShape)
        .clickable(interactionSource = touch, indication = null, onClickLabel = label, onClick = onOpen)
        .drawWithContent {
            drawContent()
            if (hovered || focused) {
                if (line) {
                    val y = size.height - 1.5.dp.toPx()
                    drawLine(color.copy(alpha = if (focused) 0.9f else 0.55f), Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                } else {
                    drawRect(color.copy(alpha = if (focused) 0.18f else 0.09f))
                }
            }
        }
}

/** The album after the names of a credit line. [open] is null where there is no page for it. */
class AlbumCredit(val name: String, val open: (() -> Unit)?)

const val ALBUM_SEPARATOR = "  /  "

/** The album of [song] for its credit line, or null where nothing says which one it is. */
internal fun PlayerLinks.albumOf(song: Song): AlbumCredit? =
    song.albumName?.trim()?.takeIf { it.isNotEmpty() }?.let { AlbumCredit(it, album(song)) }

/** The title: it opens the album as it always has, or says so with a line where there is a pointer. */
@Composable
internal fun Modifier.opensAlbum(song: Song, color: Color, onOpenAlbum: (String) -> Unit): Modifier {
    val links = LocalPlayerLinks.current ?: return opensPage(song.albumId, onOpenAlbum)
    return remember(links, song) { links.album(song) }?.let { playerLink(color, onOpen = it) } ?: this
}

/**
 * Who sings it and, on a platform with [PlayerLinks], from which album: "Artist  /  Album". Each name leads to its own page.
 */
@Composable
fun SongByline(
    song: Song,
    style: TextStyle,
    color: Color,
    onOpenArtist: (browseId: String?, name: String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    startDelayMillis: Long = 0L,
    showAlbum: Boolean = true,
) {
    val links = LocalPlayerLinks.current
    val credits = remember(song.artist, song.artists, song.artistId) { artistCredits(song.artist, song.artists, song.artistId) }
    val link = remember(links, song) { links?.let { all -> { credit: ArtistCredit -> all.artist(song, credit) } } }
    val named = LocalPlayerLookOverride.current?.uprightHeroArt == true
    val album = remember(links, song, showAlbum, named) {
        // On a phone the title opens the album; its name here is only read.
        if (!showAlbum) null else links?.albumOf(song) ?: song.albumName?.trim()?.takeIf { named && it.isNotEmpty() }?.let { AlbumCredit(it, null) }
    }
    ArtistCreditsMarquee(song.artist, credits, style, color, onOpenArtist, modifier, enabled, startDelayMillis, link, album)
}
