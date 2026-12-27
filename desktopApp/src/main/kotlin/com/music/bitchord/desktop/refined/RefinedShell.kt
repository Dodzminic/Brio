@file:OptIn(ExperimentalFoundationApi::class)

package com.music.bitchord.desktop.refined

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MenuOpen
import androidx.compose.material.icons.rounded.Flare
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.desktop.DOWNLOADS_KEY
import com.music.bitchord.desktop.DesktopAccountButton
import com.music.bitchord.desktop.DesktopArtwork
import com.music.bitchord.desktop.DesktopDestination
import com.music.bitchord.desktop.DesktopDownloadQueue
import com.music.bitchord.desktop.DesktopPersistence
import com.music.bitchord.desktop.DesktopPlatform
import com.music.bitchord.desktop.DesktopPlaylist
import com.music.bitchord.desktop.DesktopSidePanel
import com.music.bitchord.desktop.DesktopSidebarVisibility
import com.music.bitchord.desktop.DesktopStrings
import com.music.bitchord.desktop.DesktopThinSlider
import com.music.bitchord.desktop.DesktopTitleBarDragArea
import com.music.bitchord.desktop.DesktopTitleBarSetting
import com.music.bitchord.desktop.DesktopWindowButtons
import com.music.bitchord.desktop.DesktopWindowsCaptionButtons
import com.music.bitchord.desktop.HISTORY_KEY
import com.music.bitchord.desktop.LOCAL_MUSIC_KEY
import com.music.bitchord.desktop.workspace.BrioWorkspace
import com.music.bitchord.ui.components.LocalCardHoverArt
import com.music.bitchord.ui.components.LocalReduceMotion
import com.music.bitchord.ui.components.brioScrollbar
import com.music.bitchord.ui.components.contextClick
import com.music.bitchord.ui.icons.BitChordIcons
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield

// ── Top bar ─────────────────────────────────────────────────────────────────

internal class RefinedTopBarArgs(
    val compact: Boolean,
    val query: String,
    val onQueryChange: (String) -> Unit,
    val onSearch: () -> Unit,
    /** Ctrl+K, Ctrl+F or the Search page asked for the field. */
    val focusSearch: Boolean,
    val onSearchFocused: () -> Unit,
    val canGoBack: Boolean,
    val onBack: () -> Unit,
    val canGoForward: Boolean,
    val onForward: () -> Unit,
    val avatar: String?,
    val onOpenAccounts: () -> Unit,
    val volume: Float,
    val onVolumeChange: (Float) -> Unit,
    val onOpenAudioOutput: () -> Unit,
    val onOpenLyrics: () -> Unit,
    val onOpenQueue: () -> Unit,
    val sidePanel: DesktopSidePanel?,
    /** Opens the BRIO Studio page of Settings. */
    val onOpenStudio: () -> Unit = {},
    /** The logo, for a window too narrow to have a sidebar. */
    val switch: WorkspaceSwitch = WorkspaceSwitch(BrioWorkspace.BRIO) {},
)

@Composable
internal fun RefinedTopBar(args: RefinedTopBarArgs) {
    val titleBar by DesktopTitleBarSetting.enabled.collectAsState()
    val inlineCaption = DesktopPlatform.drawsOwnWindowFrame && !titleBar
    DesktopTitleBarDragArea(Modifier.fillMaxWidth().height(60.dp)) {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            if (args.compact && inlineCaption && !DesktopPlatform.isWindows) {
                Box(Modifier.padding(start = 16.dp)) { DesktopWindowButtons() }
            }
            Spacer(Modifier.width(12.dp))
            if (args.compact) {
                WorkspaceSwitcher(args.switch, null, emblem = 30.dp)
                Spacer(Modifier.width(6.dp))
            }
            BrioIconButton(Icons.AutoMirrored.Rounded.ArrowBack, DesktopStrings["back", "Back"], args.onBack, enabled = args.canGoBack)
            BrioIconButton(Icons.AutoMirrored.Rounded.ArrowForward, DesktopStrings["d_forward", "Forward"], args.onForward, enabled = args.canGoForward)
            Spacer(Modifier.width(12.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                GlobalSearch(args, Modifier.widthIn(max = 520.dp).fillMaxWidth())
            }
            Spacer(Modifier.width(12.dp))
            // A wide window has these in the player bar.
            if (args.compact) {
                val tokens = LocalBrioTokens.current
                if (tokens.light) DesktopThinSlider(args.volume, args.onVolumeChange, idleHeight = 4.dp, activeHeight = 7.dp, modifier = Modifier.width(78.dp), activeColor = tokens.accent, inactiveColor = tokens.text.copy(alpha = 0.18f))
                else DesktopThinSlider(args.volume, args.onVolumeChange, idleHeight = 4.dp, activeHeight = 7.dp, modifier = Modifier.width(78.dp))
                BrioIconButton(Icons.Rounded.Headphones, DesktopStrings["audio_output", "Audio output"], args.onOpenAudioOutput)
                BrioIconButton(BitChordIcons.LyricsQuote, DesktopStrings["lyrics", "Lyrics"], args.onOpenLyrics, active = args.sidePanel == DesktopSidePanel.LYRICS)
                BrioIconButton(BitChordIcons.Queue, DesktopStrings["queue", "Queue"], args.onOpenQueue, active = args.sidePanel == DesktopSidePanel.QUEUE)
            }
            if (LocalBrioTokens.current.material != null) StudioButton(args.onOpenStudio)
            DesktopAccountButton(args.avatar, args.onOpenAccounts)
            Spacer(Modifier.width(10.dp))
            if (inlineCaption) DesktopWindowsCaptionButtons(Modifier.fillMaxHeight())
        }
    }
}

@Composable
private fun GlobalSearch(args: RefinedTopBarArgs, modifier: Modifier) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(args.focusSearch) {
        if (args.focusSearch) {
            runCatching { focus.requestFocus() }
            args.onSearchFocused()
        }
    }
    // Typing survives a trip to another window, as in the Original look.
    val window = LocalWindowInfo.current
    var focused by remember { mutableStateOf(false) }
    var restore by remember { mutableStateOf(false) }
    LaunchedEffect(window.isWindowFocused) {
        if (!window.isWindowFocused) restore = focused
        else if (restore) {
            yield()
            runCatching { focus.requestFocus() }
            restore = false
        }
    }
    BrioSearchField(
        args.query,
        args.onQueryChange,
        DesktopStrings["d_search_everything", "Search songs, artists, albums"],
        modifier,
        onSearch = args.onSearch,
        focus = focus,
        onFocusChanged = { focused = it },
        hint = if (DesktopPlatform.isMac) "⌘K" else "Ctrl K",
    )
}

// ── Sidebar ─────────────────────────────────────────────────────────────────

/** The sidebar's width and whether it is folded to icons, kept between launches. */
internal class SidebarSize(private val store: DesktopPersistence) {
    var width by mutableStateOf(store.float(KEY_WIDTH, DEFAULT).coerceIn(MIN, MAX))
        private set
    var folded by mutableStateOf(store.boolean(KEY_FOLDED, false))
        private set

    /** Drags the edge to [raw] dp: well under the minimum folds it, back over it opens it again. */
    fun drag(raw: Float) {
        folded = raw < FOLD_AT
        if (!folded) width = raw.coerceIn(MIN, MAX)
    }

    fun toggle() {
        folded = !folded
        save()
    }

    fun save() {
        store.saveFloat(KEY_WIDTH, width)
        store.saveBoolean(KEY_FOLDED, folded)
    }

    companion object {
        /** The one the window uses; the Studio page changes the same one. */
        val shared by lazy { SidebarSize(DesktopPersistence()) }
        const val MIN = 180f
        const val MAX = 320f
        const val DEFAULT = 232f
        const val FOLD_AT = 130f
        const val FOLDED = 68f
        const val KEY_WIDTH = "refined_sidebar_width"
        const val KEY_FOLDED = "refined_sidebar_folded"
    }
}

internal class RefinedSidebarArgs(
    val destination: DesktopDestination,
    /** False on a page the sidebar does not name: an album, an artist, Settings. */
    val onDestinationPage: Boolean,
    val settingsOpen: Boolean,
    val accountPlaylists: List<ShelfItem>,
    val localPlaylists: List<DesktopPlaylist>,
    val openedCollectionId: String?,
    val onDestination: (DesktopDestination) -> Unit,
    val onOpenAccountPlaylist: (ShelfItem) -> Unit,
    val onOpenLocalPlaylist: (DesktopPlaylist) -> Unit,
    val onNewPlaylist: () -> Unit,
    val onOpenSettings: () -> Unit,
    val switch: WorkspaceSwitch = WorkspaceSwitch(BrioWorkspace.BRIO) {},
    /** The Studio's own page is showing. */
    val studioOpen: Boolean = false,
    val onAtmosphere: () -> Unit = {},
    val onStudio: () -> Unit = {},
    val onPlayerStyle: () -> Unit = {},
    /** What stands at the end of a page's row: how far work there has got. */
    val valueOf: (DesktopDestination) -> String = { "" },
)

private class Place(val destination: DesktopDestination, val icon: ImageVector, val label: String, val hideKey: String? = null)

@Composable
internal fun RefinedSidebar(args: RefinedSidebarArgs) {
    val tokens = LocalBrioTokens.current
    val size = SidebarSize.shared
    val density = LocalDensity.current
    var dragging by remember { mutableStateOf(false) }
    val wanted = (if (size.folded) SidebarSize.FOLDED else size.width).dp
    // Under the hand it follows exactly; folding and opening glide.
    val width by animateDpAsState(wanted, if (dragging && !size.folded) snap() else brioSpec(BrioMotion.SELECTION, arriving = false), label = "sidebar")
    val labels by animateFloatAsState(if (size.folded) 0f else 1f, brioSpec(BrioMotion.HOVER), label = "sidebarLabels")
    val hidden by DesktopSidebarVisibility.hidden.collectAsState()
    val queued by DesktopDownloadQueue.active.collectAsState()
    val places = listOf(
        Place(DesktopDestination.LISTEN_NOW, BitChordIcons.Home, DesktopStrings["home", "Home"]),
        Place(DesktopDestination.EXPLORE, BitChordIcons.Explore, DesktopStrings["explore", "Explore"]),
        Place(DesktopDestination.RADIO, Icons.Rounded.Radio, DesktopStrings["radio", "Radio"]),
        Place(DesktopDestination.LIBRARY, BitChordIcons.Library, DesktopStrings["library", "Library"]),
        Place(DesktopDestination.HISTORY, BitChordIcons.Clock, DesktopStrings["history", "History"], HISTORY_KEY),
        Place(DesktopDestination.DOWNLOADS, BitChordIcons.Download, DesktopStrings["downloads", "Downloads"], DOWNLOADS_KEY),
        Place(DesktopDestination.LOCAL_MUSIC, Icons.Rounded.Folder, DesktopStrings["local_music", "Local Music"], LOCAL_MUSIC_KEY),
    ).filterNot { it.hideKey != null && it.hideKey in hidden }

    Box(Modifier.width(width).fillMaxHeight()) {
        Column(Modifier.fillMaxSize().padding(horizontal = 10.dp)) {
            SidebarHead(size.folded, labels, size.width.dp, args.switch, size::toggle)
            val fade = brioSpec<Float>(BrioMotion.WORKSPACE)
            val slide = brioSpec<IntOffset>(BrioMotion.WORKSPACE)
            AnimatedContent(
                args.switch.current,
                Modifier.fillMaxWidth().weight(1f),
                transitionSpec = { fadeIn(fade) + slideInVertically(slide) { it / 60 } togetherWith fadeOut(brioSpecOut(fade)) using null },
                label = "workspaceSidebar",
            ) { workspace ->
                Column(Modifier.fillMaxSize()) {
                    if (!workspace.listens) {
                        PlaceList(workspace.places.map { Place(it.destination, it.icon, it.label) }, args, size.folded, labels, queued.size)
                        return@Column
                    }
                    if (workspace == BrioWorkspace.STUDIO) {
                        SidebarRow(Icons.Rounded.Palette, DesktopStrings["ws_appearances", "Appearances"], args.studioOpen, size.folded, labels, ownFill = true, onClick = args.onStudio)
                        SidebarRow(Icons.Rounded.Flare, DesktopStrings["ws_atmosphere", "Atmosphere"], false, size.folded, labels, onClick = args.onAtmosphere)
                        SidebarRow(Icons.Rounded.Style, DesktopStrings["ws_player_style", "Player style"], false, size.folded, labels, onClick = args.onPlayerStyle)
                        SidebarLine()
                    }
                    PlaceList(places, args, size.folded, labels, queued.size)
                    SidebarLine()
                    Row(Modifier.fillMaxWidth().height(36.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (!size.folded) {
                            Text(
                                DesktopStrings["playlists", "Playlists"],
                                Modifier.weight(1f).padding(start = 12.dp).graphicsLayer { alpha = labels },
                                color = tokens.textDim,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                            )
                        } else Spacer(Modifier.width(7.dp))
                        BrioIconButton(Icons.Rounded.Add, DesktopStrings["new_playlist", "New playlist"], args.onNewPlaylist, size = 32.dp)
                    }
                    SidebarPlaylists(args, hidden.keys, size.folded, labels, Modifier.weight(1f))
                }
            }
            SidebarLine()
            if (hidden.isNotEmpty() && args.switch.current.listens) RestoreRow(hidden, size.folded, labels)
            SidebarRow(Icons.Rounded.Settings, DesktopStrings["settings", "Settings"], args.settingsOpen, size.folded, labels, ownFill = true, onClick = args.onOpenSettings)
            Spacer(Modifier.height(10.dp))
        }
        SidebarEdge(
            Modifier.align(Alignment.CenterEnd),
            onStart = { dragging = true },
            onDrag = { from, by -> size.drag(from + with(density) { by.toDp().value }) },
            from = { if (size.folded) SidebarSize.FOLDED else size.width },
            onStop = { dragging = false; size.save() },
        )
    }
}

/** The grip along the sidebar's edge. */
@Composable
private fun SidebarEdge(modifier: Modifier, onStart: () -> Unit, onDrag: (from: Float, by: Float) -> Unit, from: () -> Float, onStop: () -> Unit) {
    val tokens = LocalBrioTokens.current
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val shown by animateFloatAsState(if (hovered) 1f else 0f, brioSpec(BrioMotion.HOVER), label = "grip")
    // Where the drag began and how far it has gone, so a fold on the way does not lose the distance.
    val travel = remember { floatArrayOf(0f, 0f) }
    Box(
        modifier
            .width(7.dp)
            .fillMaxHeight()
            .hoverable(source)
            .pointerHoverIcon(PointerIcon(java.awt.Cursor(java.awt.Cursor.E_RESIZE_CURSOR)))
            .draggable(
                rememberDraggableState { travel[1] += it; onDrag(travel[0], travel[1]) },
                Orientation.Horizontal,
                onDragStarted = { travel[0] = from(); travel[1] = 0f; onStart() },
                onDragStopped = { onStop() },
            )
            .drawBehind { drawRect(tokens.textDim.copy(alpha = 0.7f * shown), Offset(size.width - 2.dp.toPx(), 0f), Size(2.dp.toPx(), size.height)) },
    )
}

/** What is leaving goes in half the time. */
private fun brioSpecOut(spec: FiniteAnimationSpec<Float>): FiniteAnimationSpec<Float> = if (spec is TweenSpec) tween(BrioMotion.WORKSPACE / 2, easing = BrioMotion.Move) else spec

@Composable
private fun SidebarHead(folded: Boolean, labels: Float, wide: Dp, switch: WorkspaceSwitch, onToggle: () -> Unit) {
    val titleBar by DesktopTitleBarSetting.enabled.collectAsState()
    DesktopTitleBarDragArea(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth()) {
            if (DesktopPlatform.drawsOwnWindowFrame && !titleBar && !DesktopPlatform.isWindows) {
                Box(Modifier.padding(start = 6.dp, top = 10.dp)) { DesktopWindowButtons() }
            }
            if (folded) {
                Column(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    WorkspaceSwitcher(switch, null)
                    Spacer(Modifier.height(6.dp))
                    BrioIconButton(Icons.Rounded.Menu, DesktopStrings["d_expand_sidebar", "Expand sidebar"], onToggle, size = 34.dp)
                }
            } else {
                Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    // The room left between the sidebar's own margins and the button that folds it.
                    Box(Modifier.weight(1f).height(38.dp), Alignment.CenterStart) {
                        WorkspaceSwitcher(switch, wide - 20.dp - 34.dp, Modifier.graphicsLayer { alpha = labels })
                    }
                    BrioIconButton(Icons.Rounded.MenuOpen, DesktopStrings["d_collapse_sidebar", "Collapse sidebar"], onToggle, size = 34.dp)
                }
            }
        }
    }
}

/** The fixed pages, with one highlight that slides to whichever is open. */
@Composable
private fun PlaceList(places: List<Place>, args: RefinedSidebarArgs, folded: Boolean, labels: Float, queued: Int) {
    val tokens = LocalBrioTokens.current
    val still = LocalReduceMotion.current
    val rows = remember { mutableStateMapOf<DesktopDestination, Pair<Float, Float>>() }
    val open = args.destination.takeIf { args.onDestinationPage && places.any { place -> place.destination == it } }
    val top = remember { Animatable(-1f) }
    val target = open?.let { rows[it] }
    LaunchedEffect(target?.first) {
        val y = target?.first ?: return@LaunchedEffect
        if (top.value < 0f) top.snapTo(y) else launch { top.animateTo(y, BrioMotion.spec(BrioMotion.SELECTION, still)) }
    }
    val presence by animateFloatAsState(if (open != null) 1f else 0f, brioSpec(BrioMotion.HOVER), label = "placePresence")
    Column(
        Modifier.fillMaxWidth().drawBehind {
            if (top.value < 0f || presence <= 0f) return@drawBehind
            val height = 38.dp.toPx()
            val radius = 9.dp.toPx()
            drawRoundRect(tokens.selected.copy(alpha = tokens.selected.alpha * presence), Offset(0f, top.value), Size(size.width, height), CornerRadius(radius, radius))
            val bar = 16.dp.toPx()
            drawRoundRect(
                tokens.accent.copy(alpha = presence),
                Offset(0f, top.value + (height - bar) / 2),
                Size(3.dp.toPx(), bar),
                CornerRadius(2.dp.toPx(), 2.dp.toPx()),
            )
        },
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        places.forEach { place ->
            SidebarRow(
                place.icon,
                place.label,
                open == place.destination,
                folded,
                labels,
                Modifier.onPlaced { rows[place.destination] = it.positionInParent().y to it.size.height.toFloat() },
                value = if (place.destination in DOWNLOAD_PLACES && queued > 0) "$queued" else args.valueOf(place.destination),
                onHide = place.hideKey?.let { key -> { DesktopSidebarVisibility.hide(key, place.label) } },
            ) { args.onDestination(place.destination) }
        }
    }
}

private val DOWNLOAD_PLACES = setOf(DesktopDestination.DOWNLOADS, DesktopDestination.RESOLVE_DOWNLOADS)

@Composable
private fun SidebarRow(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    folded: Boolean,
    labels: Float,
    modifier: Modifier = Modifier,
    value: String = "",
    /** Draws its own highlight, for a row outside the sliding one's list. */
    ownFill: Boolean = false,
    onHide: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val tokens = LocalBrioTokens.current
    val fill by animateFloatAsState(if (selected && ownFill) 1f else 0f, brioSpec(BrioMotion.HOVER), label = "rowFill")
    var menu by remember { mutableStateOf(false) }
    BrioTooltip(if (folded) label else "", modifier) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(38.dp)
                .then(if (onHide != null) Modifier.contextClick { menu = true } else Modifier)
                .brioClick(RoundedCornerShape(9.dp), onClick = onClick)
                .background(tokens.selected.copy(alpha = tokens.selected.alpha * fill))
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, label, tint = if (selected) tokens.accent else tokens.textSoft, modifier = Modifier.size(20.dp))
            if (!folded) {
                Text(
                    label,
                    Modifier.weight(1f).padding(start = 13.dp).graphicsLayer { alpha = labels },
                    color = if (selected) tokens.text else tokens.textSoft,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
                if (value.isNotEmpty()) Text(value, color = tokens.textDim, style = MaterialTheme.typography.labelMedium)
            }
        }
        BrioMenu(menu, { menu = false }, listOf(BrioMenuEntry.Item(DesktopStrings["hide_from_sidebar", "Hide from sidebar"], Icons.Rounded.RemoveCircleOutline) { onHide?.invoke() }))
    }
}

@Composable
private fun SidebarPlaylists(args: RefinedSidebarArgs, hidden: Set<String>, folded: Boolean, labels: Float, modifier: Modifier) {
    val account = args.accountPlaylists.filterNot { "account:${it.browseId}" in hidden }
    val local = args.localPlaylists.filterNot { "local:${it.id}" in hidden }
    val scroll = rememberLazyListState()
    LazyColumn(modifier.fillMaxWidth().brioScrollbar(scroll), scroll, PaddingValues(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        items(account, key = { "account:${it.browseId}" }) { playlist ->
            PlaylistRow(
                playlist.title,
                DesktopStrings["d_playlist", "Playlist"],
                playlist.thumbnailUrl,
                liked = playlist.browseId?.removePrefix("VL") == "LM",
                selected = args.openedCollectionId == playlist.browseId,
                folded = folded,
                labels = labels,
                onHide = { DesktopSidebarVisibility.hide("account:${playlist.browseId}", playlist.title) },
            ) { args.onOpenAccountPlaylist(playlist) }
        }
        items(local, key = { "local:${it.id}" }) { playlist ->
            PlaylistRow(
                playlist.title,
                "${playlist.songs.size} " + if (playlist.songs.size == 1) "song" else "songs",
                playlist.songs.firstOrNull()?.thumbnailUrl,
                liked = false,
                selected = args.openedCollectionId == playlist.id,
                folded = folded,
                labels = labels,
                onHide = { DesktopSidebarVisibility.hide("local:${playlist.id}", playlist.title) },
            ) { args.onOpenLocalPlaylist(playlist) }
        }
        if (account.isEmpty() && local.isEmpty() && !folded) {
            item {
                Text(
                    "Your playlists will appear here",
                    Modifier.padding(horizontal = 12.dp, vertical = 6.dp).graphicsLayer { alpha = labels },
                    color = LocalBrioTokens.current.textDim,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun PlaylistRow(
    title: String,
    subtitle: String,
    artwork: String?,
    liked: Boolean,
    selected: Boolean,
    folded: Boolean,
    labels: Float,
    onHide: () -> Unit,
    onClick: () -> Unit,
) {
    val tokens = LocalBrioTokens.current
    val source = remember { MutableInteractionSource() }
    ReportCover(source, artwork)
    val fill by animateFloatAsState(if (selected) 1f else 0f, brioSpec(BrioMotion.HOVER), label = "playlistFill")
    var menu by remember { mutableStateOf(false) }
    BrioTooltip(if (folded) title else "") {
        Row(
            Modifier
                .fillMaxWidth()
                .height(50.dp)
                .hoverable(source)
                .contextClick { menu = true }
                .brioClick(RoundedCornerShape(9.dp), onClick = onClick)
                .background(tokens.selected.copy(alpha = tokens.selected.alpha * fill))
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val cover = Modifier.size(36.dp).clip(RoundedCornerShape(6.dp))
            if (artwork != null && !liked) {
                DesktopArtwork(artwork, cover, px = 96)
            } else {
                Box(cover.background(tokens.raised), contentAlignment = Alignment.Center) {
                    Icon(if (liked) BitChordIcons.HeartFilled else BitChordIcons.MusicNote, null, tint = if (liked) tokens.accent else tokens.textDim, modifier = Modifier.size(17.dp))
                }
            }
            if (!folded) {
                Column(Modifier.weight(1f).padding(start = 11.dp).graphicsLayer { alpha = labels }) {
                    Text(title, color = tokens.text, style = MaterialTheme.typography.bodyMedium, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    Text(subtitle, color = tokens.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        BrioMenu(
            menu,
            { menu = false },
            listOf(
                BrioMenuEntry.Item(DesktopStrings["open", "Open"], BitChordIcons.Library, onClick = onClick),
                BrioMenuEntry.Item(DesktopStrings["hide_from_sidebar", "Hide from sidebar"], Icons.Rounded.RemoveCircleOutline, onClick = onHide),
            ),
        )
    }
}

/** Tells the background which cover the pointer is on; the background itself waits out a passing one. */
@Composable
internal fun ReportCover(source: MutableInteractionSource, artwork: String?) {
    val hovered by source.collectIsHoveredAsState()
    val report = LocalCardHoverArt.current
    if (artwork == null || report == null) return
    var reported by remember(artwork) { mutableStateOf(false) }
    LaunchedEffect(hovered, artwork) {
        if (hovered || reported) report(artwork, hovered)
        reported = hovered
    }
}

@Composable
private fun RestoreRow(hidden: Map<String, String>, folded: Boolean, labels: Float) {
    var open by remember { mutableStateOf(false) }
    Box {
        SidebarRow(
            Icons.Rounded.RemoveCircleOutline,
            DesktopStrings.format("n_hidden", hidden.size, fallback = "%1\$d hidden"),
            selected = false,
            folded = folded,
            labels = labels,
        ) { open = true }
        BrioMenu(
            open,
            { open = false },
            hidden.map { (key, label) ->
                BrioMenuEntry.Item(label, keepOpen = hidden.size > 1) { DesktopSidebarVisibility.show(key) }
            } + if (hidden.size > 1) {
                listOf(BrioMenuEntry.Divider, BrioMenuEntry.Item(DesktopStrings["show_all", "Show all"], onClick = DesktopSidebarVisibility::showAll))
            } else emptyList(),
        )
    }
}

@Composable
private fun SidebarLine() {
    Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp).height(1.dp).background(LocalBrioTokens.current.edge))
}
