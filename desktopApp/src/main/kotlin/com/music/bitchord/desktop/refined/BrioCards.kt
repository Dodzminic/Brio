package com.music.bitchord.desktop.refined

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.desktop.DesktopArtworkCache
import com.music.bitchord.desktop.coverPx
import com.music.bitchord.desktop.DesktopHorizontalScroll
import com.music.bitchord.desktop.DesktopStrings
import com.music.bitchord.desktop.SHELF_PAGE_OVERLAP_PX
import com.music.bitchord.desktop.SHELF_WHEEL_STEP
import com.music.bitchord.ui.components.LocalReduceMotion
import com.music.bitchord.ui.components.SearchPlayingBars
import com.music.bitchord.ui.components.contextClick
import com.music.bitchord.ui.icons.BitChordIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Whether sound is coming out, for the bars over the playing row's cover. */
internal val LocalPlaying = compositionLocalOf { false }

/** A cover that fades in the first time it is seen, over a quiet tile that is never blank. */
@Composable
internal fun BrioCover(
    url: String?,
    modifier: Modifier = Modifier,
    px: Int = 320,
    icon: ImageVector = BitChordIcons.MusicNote,
    backdrop: Brush? = null,
) {
    val tokens = LocalBrioTokens.current
    val still = LocalReduceMotion.current
    val size = coverPx(px)
    val sized = remember(url, size) { url.artworkAt(size) }
    Box(
        modifier.background(backdrop ?: Brush.linearGradient(listOf(tokens.raised, tokens.panel))),
        contentAlignment = Alignment.Center,
    ) {
        key(sized, size) {
            val ready = remember { DesktopArtworkCache.cached(sized, size) }
            var image by remember { mutableStateOf(ready) }
            val seen = remember { Animatable(if (ready != null) 1f else 0f) }
            LaunchedEffect(Unit) {
                if (image == null) image = withContext(Dispatchers.IO) { DesktopArtworkCache.load(sized, size) }
                if (image != null) seen.animateTo(1f, BrioMotion.spec(BrioMotion.ART, still))
            }
            if (seen.value < 1f && backdrop == null) {
                Icon(icon, null, tint = tokens.textDim.copy(alpha = 0.6f), modifier = Modifier.fillMaxSize(0.36f))
            }
            image?.let {
                Image(it, null, Modifier.fillMaxSize().graphicsLayer { alpha = seen.value }, contentScale = ContentScale.Crop)
            }
        }
    }
}

/** The round play mark that comes up over a cover under the pointer. */
@Composable
internal fun BoxScope.HoverPlay(visible: Boolean, size: Dp = 40.dp, alignment: Alignment = Alignment.BottomEnd) {
    val tokens = LocalBrioTokens.current
    AnimatedVisibility(
        visible,
        Modifier.align(alignment).padding(if (alignment == Alignment.Center) 0.dp else 8.dp),
        enter = fadeIn(brioSpec(BrioMotion.HOVER)) + scaleIn(brioSpec(BrioMotion.HOVER), initialScale = 0.8f),
        exit = fadeOut(brioSpec(BrioMotion.HOVER)) + scaleOut(brioSpec(BrioMotion.HOVER), targetScale = 0.9f),
    ) {
        Box(Modifier.size(size).clip(CircleShape).background(tokens.accent), contentAlignment = Alignment.Center) {
            Icon(BitChordIcons.Play, null, tint = tokens.onAccent, modifier = Modifier.size(size * 0.5f))
        }
    }
}

/** Artwork over a title and a line under it: an album, a playlist, a mix, an artist when [round]. */
@Composable
internal fun CoverCard(
    title: String,
    subtitle: String,
    artwork: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onMenu: (() -> Unit)? = null,
    /** A song plays from its card; anything else opens. */
    plays: Boolean = false,
    playing: Boolean = false,
    round: Boolean = false,
    wide: Boolean = false,
) {
    val tokens = LocalBrioTokens.current
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    ReportCover(source, artwork)
    val shape: Shape = if (round) CircleShape else tokens.shapeLarge
    Column(
        modifier
            .hoverable(source)
            .contextClick(onMenu)
            .brioClick(tokens.shapeLarge, onClick = onClick)
            .padding(8.dp),
        horizontalAlignment = if (round) Alignment.CenterHorizontally else Alignment.Start,
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(if (wide) 16f / 9f else 1f).clip(shape)) {
            val scale = hoverScale(source)
            BrioCover(artwork, Modifier.fillMaxSize().graphicsLayer { scaleX = scale; scaleY = scale }, px = 360)
            if (playing) PlayingVeil()
            HoverPlay(plays && hovered && !playing)
        }
        Spacer(Modifier.height(10.dp))
        val align = if (round) TextAlign.Center else TextAlign.Start
        Text(title, Modifier.fillMaxWidth(), color = tokens.text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, textAlign = align, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(subtitle, Modifier.fillMaxWidth(), color = tokens.textDim, style = MaterialTheme.typography.bodySmall, textAlign = align, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun BoxScope.PlayingVeil() {
    Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
        if (LocalPlaying.current) SearchPlayingBars() else Icon(BitChordIcons.Play, null, tint = Color.White, modifier = Modifier.size(20.dp))
    }
}

/** A song lying on its side: cover, title, artist, its length when known, and its menu. */
@Composable
internal fun CompactCard(
    title: String,
    subtitle: String,
    artwork: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    duration: String? = null,
    onMenu: (() -> Unit)? = null,
    plays: Boolean = true,
    playing: Boolean = false,
    /** Sits on a panel of its own rather than bare on the page. */
    filled: Boolean = true,
) {
    val tokens = LocalBrioTokens.current
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    ReportCover(source, artwork)
    Row(
        modifier
            .height(64.dp)
            .hoverable(source)
            .contextClick(onMenu)
            .brioClick(tokens.shape, pressScale = 0.985f, onClick = onClick)
            .then(if (filled) Modifier.background(tokens.tile) else Modifier)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(6.dp))) {
            BrioCover(artwork, Modifier.fillMaxSize(), px = 120)
            if (playing) PlayingVeil()
            HoverPlay(plays && hovered && !playing, 28.dp, Alignment.Center)
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(title, color = tokens.text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = tokens.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (duration != null) Text(duration, color = tokens.textDim, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        if (onMenu != null) MoreButton(onMenu)
    }
}

/** A row's "…"; plain rather than tooltipped, since a long list has hundreds. */
@Composable
internal fun MoreButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    RowIcon(Icons.Rounded.MoreHoriz, DesktopStrings["d_more_options", "More options"], onClick, modifier)
}

@Composable
internal fun RowIcon(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, active: Boolean = false) {
    val tokens = LocalBrioTokens.current
    Box(modifier.size(34.dp).brioClick(CircleShape, pressScale = 0.9f, onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = if (active) tokens.accent else tokens.textDim, modifier = Modifier.size(19.dp))
    }
}

/** A page's own name, with whatever belongs beside it. */
@Composable
internal fun PageHeading(title: String, modifier: Modifier = Modifier, subtitle: String = "", trailing: @Composable RowScope.() -> Unit = {}) {
    val tokens = LocalBrioTokens.current
    Row(modifier.fillMaxWidth().padding(horizontal = tokens.gutter, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = tokens.text, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotBlank()) Text(subtitle, color = tokens.textDim, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        trailing()
    }
}

@Composable
internal fun SectionHead(title: String, modifier: Modifier = Modifier, subtitle: String = "", trailing: @Composable RowScope.() -> Unit = {}) {
    val tokens = LocalBrioTokens.current
    Row(modifier.fillMaxWidth().height(if (subtitle.isBlank()) 44.dp else 56.dp).padding(horizontal = tokens.gutter), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = tokens.text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotBlank()) Text(subtitle, color = tokens.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        trailing()
    }
}

/** The quiet word at the end of a heading: Show all, Clear. */
@Composable
internal fun QuietAction(label: String, onClick: () -> Unit) {
    val tokens = LocalBrioTokens.current
    Text(
        label,
        Modifier.brioClick(tokens.shape, onClick = onClick).padding(horizontal = 10.dp, vertical = 6.dp),
        color = tokens.textSoft,
        style = MaterialTheme.typography.labelLarge,
        maxLines = 1,
        softWrap = false,
    )
}

/** A sideways row under its heading, moved by the arrows beside it, a drag, or a sideways wheel. */
@Composable
internal fun Carousel(
    title: String,
    subtitle: String = "",
    spacing: Dp = 8.dp,
    /** How far a card's own padding already sets its picture in from the row's edge. */
    inset: Dp = 8.dp,
    state: LazyListState = rememberLazyListState(),
    trailing: (@Composable () -> Unit)? = null,
    content: LazyListScope.() -> Unit,
) {
    val tokens = LocalBrioTokens.current
    val scope = rememberCoroutineScope()
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val still = LocalReduceMotion.current
    fun page(forward: Boolean) {
        val room = state.layoutInfo.let { it.viewportEndOffset - it.viewportStartOffset }
        val by = (room - SHELF_PAGE_OVERLAP_PX).coerceAtLeast(SHELF_PAGE_OVERLAP_PX) * if (forward) 1f else -1f
        scope.launch { if (still) state.scrollBy(by) else state.animateScrollBy(by, BrioMotion.spec(420, false, arriving = false)) }
    }
    LaunchedEffect(hovered) {
        if (hovered) DesktopHorizontalScroll.ticks.collect { state.scrollBy(it * SHELF_WHEEL_STEP) }
    }
    Column(Modifier.padding(bottom = 20.dp)) {
        SectionHead(title, subtitle = subtitle) {
            trailing?.invoke()
            if (state.canScrollBackward || state.canScrollForward) {
                BrioIconButton(Icons.Rounded.ChevronLeft, DesktopStrings["d_scroll_left", "Scroll left"], { page(false) }, enabled = state.canScrollBackward, size = 32.dp)
                BrioIconButton(BitChordIcons.ChevronRight, DesktopStrings["d_scroll_right", "Scroll right"], { page(true) }, enabled = state.canScrollForward, size = 32.dp)
            }
        }
        LazyRow(
            Modifier
                .fillMaxWidth()
                .hoverable(source)
                .draggable(rememberDraggableState { by -> scope.launch { state.scrollBy(-by) } }, Orientation.Horizontal),
            state,
            PaddingValues(horizontal = tokens.gutter - inset),
            horizontalArrangement = Arrangement.spacedBy(spacing),
            content = content,
        )
    }
}

/** One choice of a few, with a highlight that slides to it. */
@Composable
internal fun BrioTabs(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val tokens = LocalBrioTokens.current
    val still = LocalReduceMotion.current
    val places = remember(options) { mutableStateMapOf<Int, Pair<Float, Float>>() }
    val left = remember(options) { Animatable(-1f) }
    val width = remember(options) { Animatable(0f) }
    val target = places[selected]
    LaunchedEffect(target) {
        val (x, w) = target ?: return@LaunchedEffect
        if (left.value < 0f) {
            left.snapTo(x)
            width.snapTo(w)
        } else {
            launch { left.animateTo(x, BrioMotion.spec(BrioMotion.TAB, still)) }
            launch { width.animateTo(w, BrioMotion.spec(BrioMotion.TAB, still)) }
        }
    }
    Row(
        modifier
            .clip(CircleShape)
            .background(tokens.raised.copy(alpha = if (tokens.light) 0.8f else 0.42f))
            .padding(3.dp)
            .drawBehind {
                if (left.value >= 0f) drawRoundRect(tokens.accent, Offset(left.value, 0f), Size(width.value, size.height), CornerRadius(size.height / 2))
            },
    ) {
        options.forEachIndexed { index, label ->
            val on by animateFloatAsState(if (index == selected) 1f else 0f, brioSpec(BrioMotion.TAB), label = "tab")
            Text(
                label,
                Modifier
                    .onPlaced { places[index] = it.positionInParent().x to it.size.width.toFloat() }
                    .brioClick(CircleShape) { onSelect(index) }
                    .padding(horizontal = 15.dp, vertical = 7.dp),
                color = androidx.compose.ui.graphics.lerp(tokens.textSoft, tokens.onAccent, on),
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/** An empty, failed or not-yet page, said in the middle of it. */
@Composable
internal fun BrioMessage(
    icon: ImageVector,
    title: String,
    detail: String = "",
    modifier: Modifier = Modifier,
    action: String? = null,
    onAction: () -> Unit = {},
) {
    val tokens = LocalBrioTokens.current
    Column(modifier.fillMaxWidth().padding(horizontal = tokens.gutter, vertical = 72.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(64.dp).clip(CircleShape).background(tokens.raised.copy(alpha = 0.6f)).border(1.dp, tokens.edge, CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = tokens.textDim, modifier = Modifier.size(28.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text(title, color = tokens.text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        if (detail.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(detail, color = tokens.textDim, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        }
        if (action != null) {
            Spacer(Modifier.height(18.dp))
            BrioButton(action, onAction)
        }
    }
}

/** How many columns of at least [min] fit in [width], [gap] apart. */
internal fun columnsFor(width: Dp, min: Dp, gap: Dp, range: IntRange = 1..12): Int =
    ((width + gap) / (min + gap)).toInt().coerceIn(range)
