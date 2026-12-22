package com.music.bitchord.desktop.refined

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import bitchord.desktopapp.generated.resources.Res
import bitchord.desktopapp.generated.resources.logo
import com.music.bitchord.data.model.HomeSections
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.KeyedMix
import com.music.bitchord.data.model.MoodGenre
import com.music.bitchord.data.model.MoodGenreSection
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.ShelfLayout
import com.music.bitchord.data.model.UiState
import com.music.bitchord.desktop.DesktopStrings
import com.music.bitchord.desktop.LocalNowPlaying
import com.music.bitchord.desktop.toSong
import com.music.bitchord.ui.components.ProvideShimmerClock
import com.music.bitchord.ui.components.ShimmerBox
import com.music.bitchord.ui.components.SignInBanner
import com.music.bitchord.ui.components.brioScrollbar
import com.music.bitchord.ui.components.uniqueKeys
import com.music.bitchord.ui.icons.BitChordIcons
import com.music.bitchord.ui.screens.groupMixes
import com.music.bitchord.ui.screens.localizeCardSubtitle
import com.music.bitchord.ui.screens.localizeShelfSubtitle
import com.music.bitchord.ui.screens.localizeShelfTitle
import org.jetbrains.compose.resources.painterResource

// ── Shared by the browsing pages ────────────────────────────────────────────

/** A browsing page's list: the room under the floating bar, and a scrollbar. */
@Composable
internal fun BrowseList(listState: LazyListState, bottom: Dp, content: LazyListScope.() -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize().brioScrollbar(listState),
        listState,
        PaddingValues(top = 4.dp, bottom = bottom + 32.dp),
        content = content,
    )
}

private fun ShelfItem.identity() = videoId ?: browseId ?: title

/** One shelf as the web player lays it out: cards, wide cards, or columns of songs. */
@Composable
internal fun ShelfCarousel(shelf: HomeShelf, onOpen: (ShelfItem) -> Unit, onMenu: (ShelfItem) -> Unit, trailing: (@Composable () -> Unit)? = null) {
    val playing = LocalNowPlaying.current?.videoId
    val title = localizeShelfTitle(shelf.title)
    val subtitle = localizeShelfSubtitle(shelf.subtitle)
    if (shelf.layout == ShelfLayout.LIST) {
        val columns = remember(shelf.items) { shelf.items.chunked(SONGS_PER_COLUMN) }
        val keys = remember(columns) { uniqueKeys(columns) { it.first().identity() } }
        Carousel(title, subtitle, spacing = 12.dp, inset = 0.dp, trailing = trailing) {
            itemsIndexed(columns, { index, _ -> keys[index] }) { _, column ->
                Column(Modifier.width(340.dp), Arrangement.spacedBy(6.dp)) {
                    column.forEach { ItemCard(it, playing, onOpen, onMenu, Modifier.fillMaxWidth()) }
                }
            }
        }
        return
    }
    val wide = shelf.layout == ShelfLayout.VIDEO
    val keys = remember(shelf.items) { uniqueKeys(shelf.items) { it.identity() } }
    Carousel(title, subtitle, trailing = trailing) {
        itemsIndexed(shelf.items, { index, _ -> keys[index] }) { _, item ->
            CoverCard(
                item.title,
                localizeCardSubtitle(item.subtitle),
                item.thumbnailUrl,
                { onOpen(item) },
                Modifier.width(if (wide) 268.dp else 178.dp),
                onMenu = { onMenu(item) }.takeIf { item.videoId != null },
                plays = item.videoId != null,
                playing = item.videoId != null && item.videoId == playing,
                wide = wide,
            )
        }
    }
}

@Composable
private fun ItemCard(item: ShelfItem, playing: String?, onOpen: (ShelfItem) -> Unit, onMenu: (ShelfItem) -> Unit, modifier: Modifier) {
    // The line under the title carries the length among its parts; it has its own place here.
    val song = remember(item) { if (item.videoId != null) item.toSong() else null }
    CompactCard(
        item.title,
        song?.artist ?: localizeCardSubtitle(item.subtitle),
        item.thumbnailUrl,
        { onOpen(item) },
        modifier,
        duration = song?.durationText,
        onMenu = { onMenu(item) }.takeIf { song != null },
        plays = song != null,
        playing = song != null && item.videoId == playing,
    )
}

private const val SONGS_PER_COLUMN = 4

@Composable
private fun ShelfSkeleton() {
    ProvideShimmerClock(active = true) {
        val tokens = LocalBrioTokens.current
        Column(Modifier.fillMaxWidth().padding(horizontal = tokens.gutter, vertical = 10.dp)) {
            ShimmerBox(Modifier.width(180.dp).height(18.dp), tokens.shape)
            Spacer(Modifier.height(16.dp))
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val count = columnsFor(maxWidth, 162.dp, 24.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    repeat(count) {
                        Column(Modifier.width(162.dp)) {
                            ShimmerBox(Modifier.size(162.dp), tokens.shapeLarge)
                            Spacer(Modifier.height(10.dp))
                            ShimmerBox(Modifier.width(120.dp).height(12.dp), tokens.shape)
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
internal fun FailedMessage(message: String, onRetry: () -> Unit) =
    BrioMessage(Icons.Rounded.CloudOff, DesktopStrings["d_could_not_load", "Couldn't load this page"], message, action = DesktopStrings["retry", "Retry"], onAction = onRetry)

// ── Home ────────────────────────────────────────────────────────────────────

internal class RefinedHomeArgs(
    val state: UiState<List<HomeShelf>>,
    val listState: LazyListState,
    val bottom: Dp,
    val signedIn: Boolean,
    val recentsLoading: Boolean,
    val loadingMore: Boolean,
    /** What was opened, and the shelf it came from. */
    val onOpen: (ShelfItem, String) -> Unit,
    val onMenu: (ShelfItem) -> Unit,
    val onRetry: () -> Unit,
    val onLoadMore: () -> Unit,
    val onSignIn: () -> Unit,
    val onRadio: () -> Unit,
)

internal fun HomeShelf.isRecents() =
    HomeSections.key(this) == HomeSections.RECENTS || title.equals("Recents", true) || title.equals("Recently played", true)

@Composable
internal fun RefinedHome(args: RefinedHomeArgs) {
    val feed = (args.state as? UiState.Success)?.data.orEmpty()
    val recents = remember(feed) { feed.firstOrNull { it.isRecents() && it.items.isNotEmpty() } }
    val rest = remember(feed, recents) { feed.filter { it !== recents && it.items.isNotEmpty() } }
    val keys = remember(rest) { uniqueKeys(rest) { "${HomeSections.key(it)}:${it.title}" } }
    BrowseList(args.listState, args.bottom) {
        if (!args.signedIn) item("sign-in") { SignInBanner(args.onSignIn, Modifier.padding(bottom = 12.dp), motion = !args.listState.isScrollInProgress) }
        when (val state = args.state) {
            is UiState.Error -> item("error") { FailedMessage(state.message, args.onRetry) }
            is UiState.Loading -> items(3) { ShelfSkeleton() }
            is UiState.Success -> {
                if (recents != null) item("recents") { RecentGrid(recents, { args.onOpen(it, recents.title) }, args.onMenu) }
                else if (args.recentsLoading) item("recents-loading") { ShelfSkeleton() }
                item("radio") { RadioShortcut(args.onRadio) }
                itemsIndexed(rest, { index, _ -> keys[index] }, { _, shelf -> shelf.layout }) { _, shelf ->
                    ShelfCarousel(shelf, { args.onOpen(it, shelf.title) }, args.onMenu)
                }
                if (args.loadingMore) item("more") { ShelfSkeleton() }
            }
        }
    }
    val loadMore by rememberUpdatedState(args.onLoadMore)
    LaunchedEffect(args.listState, args.loadingMore, args.state is UiState.Success) {
        if (args.loadingMore || args.state !is UiState.Success) return@LaunchedEffect
        snapshotFlow { args.listState.layoutInfo.let { (it.visibleItemsInfo.lastOrNull()?.index ?: -1) to it.totalItemsCount } }
            .collect { (last, total) -> if (total > 0 && last >= total - 3) loadMore() }
    }
}

/** Recently played: a few rows of small cards, and the rest behind Show all. */
@Composable
private fun RecentGrid(shelf: HomeShelf, onOpen: (ShelfItem) -> Unit, onMenu: (ShelfItem) -> Unit) {
    val tokens = LocalBrioTokens.current
    val playing = LocalNowPlaying.current?.videoId
    var all by rememberSaveable { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        val columns = columnsFor(maxWidth - tokens.gutter * 2, 262.dp, 12.dp, 1..5)
        val brief = columns * RECENT_ROWS
        Column {
            SectionHead(DesktopStrings["d_recently_played", "Recently played"]) {
                if (shelf.items.size > brief) QuietAction(if (all) DesktopStrings["d_show_less", "Show less"] else DesktopStrings["show_all", "Show all"]) { all = !all }
            }
            Column(Modifier.padding(horizontal = tokens.gutter), Arrangement.spacedBy(10.dp)) {
                (if (all) shelf.items else shelf.items.take(brief)).chunked(columns).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { ItemCard(it, playing, onOpen, onMenu, Modifier.weight(1f)) }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

private const val RECENT_ROWS = 3

@Composable
private fun RadioShortcut(onClick: () -> Unit) {
    val tokens = LocalBrioTokens.current
    Row(
        Modifier
            .padding(horizontal = tokens.gutter)
            .padding(bottom = 20.dp)
            .fillMaxWidth()
            .height(56.dp)
            .brioClick(tokens.shape, pressScale = 0.992f, onClick = onClick)
            .background(tokens.raised.copy(alpha = 0.42f))
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Radio, null, tint = tokens.textSoft, modifier = Modifier.size(22.dp))
        Text(DesktopStrings["radio", "Radio"], Modifier.weight(1f).padding(start = 14.dp), color = tokens.text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        Icon(BitChordIcons.ChevronRight, null, tint = tokens.textDim, modifier = Modifier.size(20.dp))
    }
}

// ── Explore ─────────────────────────────────────────────────────────────────

@Composable
internal fun RefinedExplore(state: UiState<List<MoodGenreSection>>, listState: LazyListState, bottom: Dp, onOpen: (MoodGenre) -> Unit, onRetry: () -> Unit) {
    val tokens = LocalBrioTokens.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns = columnsFor(maxWidth - tokens.gutter * 2, 200.dp, 14.dp, 2..7)
        // A category YouTube lists under two headings is shown under the first.
        val sections = remember(state) {
            val seen = HashSet<Pair<String, String?>>()
            (state as? UiState.Success)?.data.orEmpty()
                .map { section -> section.title to section.items.filter { seen.add(it.browseId to it.params) } }
                .filter { it.second.isNotEmpty() }
        }
        BrowseList(listState, bottom) {
            item("heading") { PageHeading(DesktopStrings["explore", "Explore"]) }
            when (state) {
                is UiState.Error -> item("error") { FailedMessage(state.message, onRetry) }
                is UiState.Loading -> items(5) {
                    ProvideShimmerClock(active = true) {
                        CardRow(columns) { _, modifier -> ShimmerBox(modifier.aspectRatio(CATEGORY_ASPECT), tokens.shapeLarge) }
                    }
                }
                is UiState.Success -> sections.forEachIndexed { at, (title, categories) ->
                    if (title.isNotBlank()) item("section:$at") { SectionHead(title) }
                    val rows = categories.chunked(columns)
                    items(rows.size, { "category:$at:$it" }, { "row" }) { row ->
                        CardRow(columns) { index, modifier ->
                            val mood = rows[row].getOrNull(index)
                            if (mood != null) CategoryCard(mood, modifier) { onOpen(mood) } else Spacer(modifier)
                        }
                    }
                    item("gap:$at") { Spacer(Modifier.height(14.dp)) }
                }
            }
        }
    }
}

private const val CATEGORY_ASPECT = 1.72f

/** A row of [columns] equal places; a short last row leaves its own empty. */
@Composable
internal fun CardRow(
    columns: Int,
    gap: Dp = 14.dp,
    /** How far a card's own padding sets its picture in, so the pictures line up with the headings. */
    inset: Dp = 0.dp,
    cell: @Composable (index: Int, modifier: Modifier) -> Unit,
) {
    Row(Modifier.fillMaxWidth().padding(horizontal = LocalBrioTokens.current.gutter - inset).padding(bottom = gap), Arrangement.spacedBy(gap)) {
        repeat(columns) { cell(it, Modifier.weight(1f)) }
    }
}

/** A mood or genre: its real cover when there is one, over YouTube's own colour for it. */
@Composable
private fun CategoryCard(mood: MoodGenre, modifier: Modifier, onClick: () -> Unit) {
    val tokens = LocalBrioTokens.current
    val source = remember { MutableInteractionSource() }
    ReportCover(source, mood.thumbnailUrl)
    val backdrop = remember(mood.stripeColor, mood.title) {
        val base = mood.stripeColor?.let { Color(it.toInt()) } ?: Color.hsv(((mood.title.hashCode() and Int.MAX_VALUE) % 360).toFloat(), 0.28f, 0.62f)
        Brush.linearGradient(listOf(lerp(base, tokens.ground, 0.25f), lerp(base, tokens.ground, 0.78f)))
    }
    Box(modifier.aspectRatio(CATEGORY_ASPECT).hoverable(source).brioClick(tokens.shapeLarge, pressScale = 0.985f, onClick = onClick)) {
        val scale = hoverScale(source)
        BrioCover(mood.thumbnailUrl, Modifier.fillMaxSize().graphicsLayer { scaleX = scale; scaleY = scale }, px = 360, backdrop = backdrop)
        Box(Modifier.fillMaxSize().background(NameScrim))
        Text(
            mood.title,
            Modifier.align(Alignment.BottomStart).padding(14.dp),
            color = Color.White,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private val NameScrim = Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.05f), 0.4f to Color.Black.copy(alpha = 0.12f), 1f to Color.Black.copy(alpha = 0.78f))

/** One category opened: its name, and YouTube's playlists for it. */
@Composable
internal fun RefinedCategory(
    title: String,
    state: UiState<List<HomeShelf>>,
    listState: LazyListState,
    bottom: Dp,
    onOpen: (ShelfItem) -> Unit,
    onMenu: (ShelfItem) -> Unit,
    onRetry: () -> Unit,
) {
    val shelves = remember(state) { (state as? UiState.Success)?.data.orEmpty().filter { it.items.isNotEmpty() } }
    val keys = remember(shelves) { uniqueKeys(shelves) { it.title } }
    BrowseList(listState, bottom) {
        item("heading") { PageHeading(title) }
        when (state) {
            is UiState.Error -> item("error") { FailedMessage(state.message, onRetry) }
            is UiState.Loading -> items(3) { ShelfSkeleton() }
            is UiState.Success -> {
                if (shelves.isEmpty()) item("empty") { BrioMessage(BitChordIcons.Explore, DesktopStrings["d_nothing_here", "Nothing here right now"]) }
                itemsIndexed(shelves, { index, _ -> keys[index] }) { _, shelf -> ShelfCarousel(shelf, onOpen, onMenu) }
            }
        }
    }
}

// ── Radio ───────────────────────────────────────────────────────────────────

@Composable
internal fun RefinedRadio(
    state: UiState<List<KeyedMix>>,
    signedIn: Boolean,
    listState: LazyListState,
    bottom: Dp,
    onOpen: (ShelfItem) -> Unit,
    onRetry: () -> Unit,
    onSignIn: () -> Unit,
) {
    val tokens = LocalBrioTokens.current
    val mixes = remember(state) { (state as? UiState.Success)?.data?.let(::groupMixes) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns = columnsFor(maxWidth - tokens.gutter * 2, 158.dp, 14.dp, 3..6)
        BrowseList(listState, bottom) {
            item("heading") { PageHeading(DesktopStrings["radio", "Radio"]) }
            when {
                !signedIn -> item("sign-in") { SignInBanner(onSignIn, motion = !listState.isScrollInProgress) }
                state is UiState.Error -> item("error") { FailedMessage(state.message, onRetry) }
                state is UiState.Loading -> items(3) { ShelfSkeleton() }
                mixes == null || mixes.isEmpty -> item("empty") {
                    BrioMessage(Icons.Rounded.Radio, DesktopStrings["d_no_mixes", "No mixes yet"], DesktopStrings["d_no_mixes_detail", "YouTube Music makes these from what you listen to."])
                }
                else -> {
                    val rows = mixes.stations.chunked(columns)
                    items(rows.size, { "stations:$it" }) { row ->
                        CardRow(columns) { index, modifier ->
                            val mix = rows[row].getOrNull(index)
                            if (mix != null) StationCard(mix, modifier) { onOpen(mix) } else Spacer(modifier)
                        }
                    }
                    item("gap") { Spacer(Modifier.height(12.dp)) }
                    if (mixes.yours.isNotEmpty()) item("yours") {
                        ShelfCarousel(HomeShelf(DesktopStrings["mixes_yours", "Made for you"], mixes.yours), onOpen, {})
                    }
                    items(mixes.moods.size, { "mood:${mixes.moods[it].key}" }) { at ->
                        ShelfCarousel(HomeShelf(mixes.moods[at].name, mixes.moods[at].items), onOpen, {})
                    }
                }
            }
        }
    }
}

/** One of YouTube Music's named mixes: its own cover, Brio's mark, its name. */
@Composable
private fun StationCard(mix: ShelfItem, modifier: Modifier, onClick: () -> Unit) {
    val tokens = LocalBrioTokens.current
    val source = remember { MutableInteractionSource() }
    ReportCover(source, mix.thumbnailUrl)
    Box(modifier.aspectRatio(1f).hoverable(source).brioClick(tokens.shapeLarge, pressScale = 0.985f, onClick = onClick)) {
        val scale = hoverScale(source)
        BrioCover(mix.thumbnailUrl, Modifier.fillMaxSize().graphicsLayer { scaleX = scale; scaleY = scale }, px = 360, icon = Icons.Rounded.Radio)
        Box(Modifier.fillMaxSize().background(NameScrim))
        Image(painterResource(Res.drawable.logo), null, Modifier.align(Alignment.TopStart).padding(10.dp).size(22.dp))
        Text(
            mix.title,
            Modifier.align(Alignment.BottomStart).padding(12.dp),
            color = Color.White,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
