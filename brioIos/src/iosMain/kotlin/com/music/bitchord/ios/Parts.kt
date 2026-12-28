@file:OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)

package com.music.bitchord.ios

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.music.bitchord.looks.StudioRoom
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.ic_logo
import com.music.bitchord.ui.components.IosSwitch
import com.music.bitchord.ui.components.PAGE_GUTTER
import com.music.bitchord.ui.components.brioScrollbar
import com.music.bitchord.ui.icons.BitChordIcons
import com.music.bitchord.ui.player.PlayerBack
import com.music.bitchord.ui.player.PlayerBackHandler
import org.jetbrains.compose.resources.painterResource

/** How much of a page's foot the player and the tabs stand on. */
internal val LocalFoot = staticCompositionLocalOf { 0.dp }

@Composable internal fun quiet(): Color = MaterialTheme.colorScheme.onSurfaceVariant

/** The iPhone's own way back: a finger from the left edge. Nothing under it loses its touch before it is sure. */
internal fun Modifier.backSwipe(): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        if (down.position.x > 24.dp.toPx()) return@awaitEachGesture
        while (true) {
            val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) break
            val far = change.position - down.position
            if (kotlin.math.abs(far.y) > 40.dp.toPx() && kotlin.math.abs(far.y) > far.x) break
            if (far.x > 72.dp.toPx() && far.x > 2 * kotlin.math.abs(far.y)) { change.consume(); PlayerBack.dispatch(); break }
        }
    }
}

@Composable
internal fun Cover(url: String?, size: Dp, corner: Dp = 8.dp) = Box(Modifier.size(size).clip(RoundedCornerShape(corner)).background(MaterialTheme.colorScheme.surfaceVariant), Alignment.Center) {
    if (url == null) Icon(BitChordIcons.MusicNote, null, Modifier.size(size * 0.42f), tint = quiet()) else AsyncImage(url, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
}

/** A page with a name and a way back. [still] stays under the name, [content] scrolls above the player and the tabs. */
@Composable
internal fun PageList(title: String, state: LazyListState = rememberLazyListState(), actions: @Composable RowScope.() -> Unit = {}, top: Boolean = false, still: @Composable () -> Unit = {}, content: LazyListScope.() -> Unit) =
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).imePadding()) {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = if (top) PAGE_GUTTER else 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (!top) IconButton(Go::back, Modifier.testTag("back")) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
            Text(title, Modifier.weight(1f).semantics { heading() }, style = if (top) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            actions()
        }
        still()
        LazyColumn(Modifier.weight(1f).fillMaxWidth().brioScrollbar(state), state, PaddingValues(bottom = LocalFoot.current + 16.dp), content = content)
    }

@Composable
internal fun Heading(text: String) = Text(text, Modifier.fillMaxWidth().padding(start = PAGE_GUTTER, end = PAGE_GUTTER, top = 22.dp, bottom = 6.dp).semantics { heading() }, style = MaterialTheme.typography.titleSmall, color = quiet())

@Composable
internal fun Note(text: String, modifier: Modifier = Modifier) = Text(text, modifier.fillMaxWidth().padding(horizontal = PAGE_GUTTER, vertical = 8.dp), style = MaterialTheme.typography.bodyMedium, color = quiet())

@Composable
internal fun Line(title: String, about: String? = null, value: String? = null, icon: ImageVector? = null, trailing: (@Composable () -> Unit)? = null, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) = Row(
    modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).heightIn(min = 52.dp).padding(horizontal = PAGE_GUTTER, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    if (icon != null) { Icon(icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurface); Spacer(Modifier.width(16.dp)) }
    Column(Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
        if (!about.isNullOrBlank()) Text(about, style = MaterialTheme.typography.bodyMedium, color = quiet())
    }
    if (value != null) Text(value, Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyMedium, color = quiet(), maxLines = 1)
    if (trailing != null) { Spacer(Modifier.width(12.dp)); trailing() } else if (onClick != null && value == null && icon == null) Icon(BitChordIcons.ChevronRight, null, Modifier.padding(start = 8.dp).size(20.dp), tint = quiet())
}

@Composable
internal fun Toggle(title: String, about: String?, kept: Kept<Boolean>, onSet: (Boolean) -> Unit = {}) {
    val on by kept.flow.collectAsState()
    val set = { to: Boolean -> kept.value = to; onSet(to) }
    Line(title, about, trailing = { IosSwitch(on, set) }, onClick = { set(!on) })
}

/** The one thing to do is filled; the rest are not. */
@Composable
internal fun Key(text: String, modifier: Modifier = Modifier, main: Boolean = false, icon: ImageVector? = null, enabled: Boolean = true, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val ink = if (main) colors.onPrimary else colors.onSurface
    Row(
        modifier.alpha(if (enabled) 1f else 0.45f).clip(RoundedCornerShape(14.dp)).background(if (main) colors.primary else colors.onSurface.copy(alpha = 0.09f)).clickable(enabled, role = Role.Button, onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 18.dp, vertical = 10.dp),
        Arrangement.Center, Alignment.CenterVertically,
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(20.dp), tint = ink); Spacer(Modifier.width(8.dp)) }
        Text(text, color = ink, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
    }
}

/** A surface that takes a tap without being a button: as one, it lies over the keys on it for VoiceOver. VoiceOver closes with its own gesture. */
@Composable
internal fun Modifier.tapped(act: () -> Unit): Modifier {
    val now by rememberUpdatedState(act)
    return pointerInput(Unit) { detectTapGestures { now() } }
}

/** A drawer from the foot of the screen, no wider than a hand; it closes by a tap beside it. */
@Composable
internal fun Drawer(title: String?, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) = Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false, usePlatformInsets = false)) {
    Box(Modifier.fillMaxSize().tapped(onClose).imePadding(), Alignment.BottomCenter) {
        Column(
            Modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(8.dp).widthIn(max = 520.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .tapped {}.verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
        ) {
            if (title != null) Row(Modifier.fillMaxWidth().padding(start = PAGE_GUTTER, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                IconButton(onClose) { Icon(Icons.Rounded.Close, "Close", tint = quiet()) }
            }
            content()
        }
    }
}

// ── The way around

/** Android's four, in its order. */
internal enum class Tab(val label: String, val icon: ImageVector) { HOME("Home", BitChordIcons.Home), LIBRARY("Library", BitChordIcons.TabLibrary), LOCAL("Local Music", Icons.Rounded.LibraryMusic), SEARCH("Search", BitChordIcons.TabSearch) }

/** Android's sizes: nothing on a phone, signs on a tablet that stands, signs with words on one that lies. */
internal fun railWidth(width: Dp, height: Dp): Dp = when {
    minOf(width, height) < 640.dp -> 0.dp
    width >= 1000.dp && width > height -> 212.dp
    else -> 84.dp
}

/** The tablet's way around, in place of the tabs at the foot of the page. */
@Composable
internal fun Rail(width: Dp) {
    val wide = width >= 200.dp
    val here = Go.stack.firstOrNull()
    Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.Start)).width(width).fillMaxHeight().padding(start = 10.dp, end = 2.dp, bottom = 10.dp)) {
        Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = if (wide) 10.dp else 0.dp), if (wide) Arrangement.spacedBy(10.dp) else Arrangement.Center, Alignment.CenterVertically) {
            Icon(painterResource(Res.drawable.ic_logo), if (wide) null else "Brio", Modifier.size(32.dp), tint = MaterialTheme.colorScheme.onSurface)
            if (wide) Text("Brio", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        }
        // A split window or large letters can be shorter than the list: it scrolls, Settings stays.
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.spacedBy(2.dp)) {
            Tab.entries.forEach { tab -> Place(tab.icon, tab.label, Go.tab == tab && here !in ASIDE, wide) { Go.to(tab) } }
            Rule()
            Place(Icons.Rounded.History, "History", here == Page.History, wide) { Go.only(Page.History) }
            Place(BitChordIcons.HeartFilled, "Favorites", here == Page.Favorites, wide) { Go.only(Page.Favorites) }
            Rule()
            Place(Icons.Rounded.Palette, "Brio Studio", false, wide) { Go.studio = StudioRoom.PLAYERS }
            Place(Icons.Rounded.Tune, "Equalizer", here == Page.Sound, wide) { Go.only(Page.Sound) }
        }
        Place(Icons.Rounded.Settings, "Settings", here == Page.Settings, wide) { Go.only(Page.Settings) }
    }
}
private val ASIDE = setOf(Page.History, Page.Favorites, Page.Sound, Page.Settings)

@Composable
private fun Rule() = Box(Modifier.padding(horizontal = 12.dp, vertical = 8.dp).fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)))

@Composable
private fun Place(icon: ImageVector, label: String, on: Boolean, wide: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val fill by animateColorAsState(colors.onSurface.copy(alpha = if (on) 0.1f else 0f))
    val ink by animateColorAsState(if (on) colors.onSurface else colors.onSurfaceVariant)
    val touch = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(fill).selectable(on, role = Role.Tab, onClick = onClick)
    if (wide) Row(touch.heightIn(min = 48.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(22.dp), tint = ink)
        Spacer(Modifier.width(14.dp))
        Text(label, color = ink, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    } else Column(touch.heightIn(min = 56.dp).padding(horizontal = 2.dp, vertical = 7.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        Icon(icon, null, Modifier.size(24.dp), tint = ink)
        Text(label, color = ink, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

internal val TABS_HIGH = 60.dp
internal val MINI_HIGH = 60.dp

/** What floats over the pages: nearly solid, because a blur under it would be drawn anew at every frame of scrolling. */
@Composable
internal fun Modifier.floating(corner: Dp): Modifier {
    val shape = RoundedCornerShape(corner)
    return shadow(10.dp, shape).clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.97f)).border(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), shape)
}

/** The phone's tabs, in Android's floating bar. */
@Composable
internal fun Tabs(modifier: Modifier) = Row(modifier.floating(TABS_HIGH / 2).height(TABS_HIGH).padding(5.dp)) {
    Tab.entries.forEach { tab ->
        val on = Go.tab == tab
        val ink by animateColorAsState(if (on) MaterialTheme.colorScheme.onSurface else quiet())
        val fill by animateColorAsState(MaterialTheme.colorScheme.onSurface.copy(alpha = if (on) 0.12f else 0f))
        Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(TABS_HIGH / 2)).background(fill).selectable(on, remember { MutableInteractionSource() }, null, role = Role.Tab) { Go.to(tab) }, Arrangement.Center, Alignment.CenterHorizontally) {
            Icon(tab.icon, null, Modifier.size(22.dp), tint = ink)
            Text(tab.label, color = ink, style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** The song that is on, at the foot of every page. */
@Composable
internal fun MiniPlayer(now: Now, modifier: Modifier) {
    val song = now.song ?: return
    val party by Party.missing.collectAsState()
    Row(
        modifier.floating(MINI_HIGH / 2).clickable(onClickLabel = "Open the player") { Go.player = true }.testTag("open-player").height(MINI_HIGH).padding(start = 10.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(song.thumbnailUrl, 42.dp, 12.dp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(song.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(if (now.loading) "Loading" else party?.let { "Not on this device: ${it.title}" } ?: song.artist, style = MaterialTheme.typography.bodySmall, color = quiet(), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconButton(Player::toggle, Modifier.testTag("mini-play")) { Icon(if (now.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (now.playing) "Pause" else "Play", Modifier.size(26.dp)) }
        IconButton(Player::next, enabled = now.hasNext) { Icon(Icons.Rounded.SkipNext, "Next", Modifier.size(24.dp)) }
    }
}
