package com.music.bitchord.desktop.refined

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.model.ArtistPage
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.SubscriptionState
import com.music.bitchord.data.model.UiState
import com.music.bitchord.desktop.DesktopStrings
import com.music.bitchord.ui.components.ProvideShimmerClock
import com.music.bitchord.ui.components.ShimmerBox
import com.music.bitchord.ui.components.uniqueKeys
import com.music.bitchord.ui.icons.BitChordIcons
import com.music.bitchord.ui.screens.localizeCardSubtitle
import com.music.bitchord.ui.screens.localizeShelfTitle

/** How an artist's page was left. */
internal class ArtistView {
    val list = LazyListState()
    /** The shelves opened out to every card. */
    val opened = mutableStateListOf<String>()
    var allSongs by mutableStateOf(false)
    var about by mutableStateOf(false)
}

internal class RefinedArtistArgs(
    val state: UiState<ArtistPage>,
    val fallbackName: String,
    val view: ArtistView,
    val bottom: Dp,
    val actions: TrackActions,
    val matcher: (Song) -> Boolean,
    val onRetry: () -> Unit,
    val onPlay: (List<Song>, Int) -> Unit,
    val onShuffle: (List<Song>) -> Unit,
    val onOpen: (ShelfItem, String) -> Unit,
    val onMenu: (ShelfItem) -> Unit,
    /** Opens the list of every song, when the page links one. */
    val onAllSongs: ((String) -> Unit)?,
    val onShare: () -> Unit,
    /** Null for a guest: following belongs to an account. */
    val onFollow: ((SubscriptionState) -> Unit)?,
)

private const val POPULAR = 6
/** Beside two rows of covers there is height for a few more. */
private const val POPULAR_BESIDE = 8
private const val MORE_SONGS = 30

@Composable
internal fun RefinedArtist(args: RefinedArtistArgs) {
    when (val state = args.state) {
        UiState.Loading -> ArtistSkeleton()
        is UiState.Error -> FailedMessage(state.message, args.onRetry)
        is UiState.Success -> ArtistContent(args, state.data)
    }
}

@Composable
private fun ArtistContent(args: RefinedArtistArgs, artist: ArtistPage) {
    val tokens = LocalBrioTokens.current
    val view = args.view
    val name = artist.name?.takeIf(String::isNotBlank) ?: args.fallbackName
    val songs = artist.songs
    val sections = artist.sections.filter { it.items.isNotEmpty() }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth - tokens.gutter * 2
        // Songs and releases side by side where both have room, one under the other elsewhere.
        val beside = sections.firstOrNull()?.takeIf { width >= 1040.dp && songs.isNotEmpty() && !view.allSongs && it.title !in view.opened }
        BrowseList(view.list, args.bottom) {
            item("header") { ArtistHeader(args, artist, name, width) }
            if (songs.isEmpty() && sections.isEmpty()) {
                item("empty") { BrioMessage(BitChordIcons.MusicNote, DesktopStrings["d_artist_empty", "Nothing here yet"], DesktopStrings["d_artist_empty_detail", "YouTube Music has no songs or releases on this page."]) }
                return@BrowseList
            }
            if (beside != null) item("top") {
                Row(Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
                    Column(Modifier.weight(1.15f)) { PopularSongs(args, artist, width * 0.53f) }
                    Column(Modifier.weight(1f)) {
                        ShelfHead(beside, view)
                        val cards = beside.items.take(6)
                        cards.chunked(3).forEach { row ->
                            CardRow(3, 4.dp, inset = 8.dp) { at, modifier -> ReleaseCard(row.getOrNull(at), beside, args, modifier) }
                        }
                    }
                }
            } else if (songs.isNotEmpty()) {
                item("songs-head") { SongsHead(args, artist) }
                val shown = songs.take(if (view.allSongs) MORE_SONGS else POPULAR)
                val columns = trackColumns(width, setOf(TrackColumn.ALBUM, TrackColumn.DURATION))
                val keys = uniqueKeys(shown) { it.videoId }
                itemsIndexed(shown, { at, _ -> "song:${keys[at]}" }, { _, _ -> "song" }) { at, song ->
                    PopularRow(args, songs, song, at, columns, Modifier.animateItem(brioSpec(BrioMotion.CARD), brioSpec(BrioMotion.CARD), brioSpec(BrioMotion.HOVER)).padding(horizontal = tokens.gutter - 10.dp))
                }
                item("songs-end") { Spacer(Modifier.height(20.dp)) }
            }
            sections.forEachIndexed { index, shelf ->
                val open = shelf.title in view.opened
                if (shelf === beside) return@forEachIndexed
                val key = "shelf:$index:${shelf.title}"
                if (!open) {
                    item(key, "shelf") {
                        Box {
                            ShelfCarousel(shelf, { args.onOpen(it, shelf.title) }, args.onMenu, if (shelf.items.size > 4) ({ QuietAction(DesktopStrings["show_all", "Show all"]) { view.opened += shelf.title } }) else null)
                        }
                    }
                    return@forEachIndexed
                }
                item("$key:head") { ShelfHead(shelf, view) }
                val across = columnsFor(width, 156.dp, 6.dp, 2..9)
                val rows = shelf.items.chunked(across)
                items(rows.size, { "$key:$it" }, { "cards" }) { row ->
                    CardRow(across, 6.dp, inset = 8.dp) { at, modifier -> ReleaseCard(rows[row].getOrNull(at), shelf, args, modifier) }
                }
                item("$key:end") { Spacer(Modifier.height(20.dp)) }
            }
            artist.description?.takeIf(String::isNotBlank)?.let { words ->
                item("about") {
                    SectionHead(DesktopStrings["d_about_artist", "About artist"]) {
                        if (words.length > 320) QuietAction(if (view.about) DesktopStrings["show_less", "Show less"] else DesktopStrings["d_read_more", "Read more"]) { view.about = !view.about }
                    }
                    Text(
                        words, Modifier.padding(horizontal = tokens.gutter).animateContentSize(brioSpec(BrioMotion.TAB)),
                        color = tokens.textSoft, style = MaterialTheme.typography.bodyMedium, maxLines = if (view.about) Int.MAX_VALUE else 4, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun ArtistHeader(args: RefinedArtistArgs, artist: ArtistPage, name: String, width: Dp) {
    val tokens = LocalBrioTokens.current
    Box(Modifier.fillMaxWidth().height(if (width < 760.dp) 260.dp else 320.dp).padding(bottom = 12.dp)) {
        if (artist.thumbnailUrl != null) BrioCover(
            artist.thumbnailUrl,
            // Fades to nothing rather than to a colour, so it melts into whatever is behind the page.
            Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
                drawContent()
                drawRect(Brush.verticalGradient(0f to Color.Black, 0.45f to Color.Black.copy(alpha = 0.85f), 1f to Color.Transparent), blendMode = BlendMode.DstIn)
            },
            px = 1200,
            backdrop = Brush.linearGradient(listOf(tokens.raised, tokens.panel)),
        )
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.25f to Color.Transparent, 1f to tokens.ground.copy(alpha = 0.72f))))
        Column(Modifier.align(Alignment.BottomStart).padding(horizontal = tokens.gutter)) {
            Text(name, color = tokens.text, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(artistLine(artist), Modifier.padding(top = 4.dp, bottom = 16.dp), color = tokens.textSoft, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                val any = artist.songs.isNotEmpty()
                BrioButton(DesktopStrings["play", "Play"], { args.onPlay(artist.songs, 0) }, icon = BitChordIcons.Play, primary = true, enabled = any)
                BrioButton(DesktopStrings["shuffle", "Shuffle"], { args.onShuffle(artist.songs) }, icon = BitChordIcons.Shuffle, enabled = any)
                val follow = artist.subscription
                if (follow != null && args.onFollow != null) BrioButton(
                    if (follow.subscribed) DesktopStrings["d_following", "Following"] else DesktopStrings["d_follow", "Follow"],
                    { args.onFollow.invoke(follow) },
                    icon = if (follow.subscribed) BitChordIcons.Check else BitChordIcons.Plus,
                )
                MenuButton(Icons.Rounded.MoreHoriz, DesktopStrings["more", "More"]) {
                    listOf(BrioMenuEntry.Item(DesktopStrings["share", "Share"], Icons.Rounded.Share, onClick = args.onShare))
                }
            }
        }
    }
}

/** YouTube's own numbers in Brio's words; what it does not say is left out. */
internal fun artistLine(artist: ArtistPage): String = listOfNotNull(
    DesktopStrings["artist", "Artist"].replaceFirstChar(Char::titlecase),
    artist.monthlyListenerCount?.substringBefore(' ')?.takeIf(String::isNotBlank)?.let { "$it monthly listeners" },
    artist.subscriberCountText?.substringBefore(' ')?.takeIf(String::isNotBlank)?.let { "$it subscribers" },
).joinToString(" · ")

@Composable
private fun SongsHead(args: RefinedArtistArgs, artist: ArtistPage) {
    val view = args.view
    SectionHead(DesktopStrings["d_popular_songs", "Popular songs"]) {
        val list = artist.moreSongsBrowseId
        when {
            list != null && args.onAllSongs != null -> QuietAction(DesktopStrings["show_all", "Show all"]) { args.onAllSongs.invoke(list) }
            artist.songs.size > POPULAR -> QuietAction(if (view.allSongs) DesktopStrings["show_less", "Show less"] else DesktopStrings["show_all", "Show all"]) { view.allSongs = !view.allSongs }
        }
    }
}

@Composable
private fun PopularSongs(args: RefinedArtistArgs, artist: ArtistPage, width: Dp) {
    val tokens = LocalBrioTokens.current
    SongsHead(args, artist)
    val columns = trackColumns(width, setOf(TrackColumn.DURATION))
    artist.songs.take(POPULAR_BESIDE).forEachIndexed { at, song ->
        PopularRow(args, artist.songs, song, at, columns, Modifier.padding(start = tokens.gutter - 10.dp))
    }
}

@Composable
private fun PopularRow(args: RefinedArtistArgs, songs: List<Song>, song: Song, at: Int, columns: List<TrackColumn>, modifier: Modifier) =
    TrackRow(song, columns, args.actions, args.matcher(song), modifier, number = at + 1, onPlay = { args.onPlay(songs, at) })

@Composable
private fun ShelfHead(shelf: HomeShelf, view: ArtistView) {
    val open = shelf.title in view.opened
    SectionHead(localizeShelfTitle(shelf.title)) {
        if (open) QuietAction(DesktopStrings["show_less", "Show less"]) { view.opened -= shelf.title }
        else if (shelf.items.size > 6) QuietAction(DesktopStrings["show_all", "Show all"]) { view.opened += shelf.title }
    }
}

@Composable
private fun ReleaseCard(item: ShelfItem?, shelf: HomeShelf, args: RefinedArtistArgs, modifier: Modifier) {
    if (item == null) return Spacer(modifier)
    CoverCard(
        item.title, localizeCardSubtitle(item.subtitle), item.thumbnailUrl, { args.onOpen(item, shelf.title) }, modifier,
        onMenu = { args.onMenu(item) }.takeIf { item.videoId != null },
        plays = item.videoId != null,
        round = item.browseId?.startsWith("UC") == true,
    )
}

@Composable
private fun ArtistSkeleton() {
    val tokens = LocalBrioTokens.current
    Column(Modifier.fillMaxSize()) {
        ProvideShimmerClock(active = true) {
            Column(Modifier.fillMaxWidth().height(320.dp).padding(horizontal = tokens.gutter).padding(bottom = 12.dp), Arrangement.spacedBy(14.dp, Alignment.Bottom)) {
                ShimmerBox(Modifier.padding(end = 40.dp).fillMaxWidth(0.4f).height(38.dp), tokens.shape)
                ShimmerBox(Modifier.fillMaxWidth(0.25f).height(14.dp), tokens.shape)
                ShimmerBox(Modifier.fillMaxWidth(0.3f).height(38.dp), tokens.shape)
            }
        }
        repeat(5) { RowSkeleton() }
    }
}
