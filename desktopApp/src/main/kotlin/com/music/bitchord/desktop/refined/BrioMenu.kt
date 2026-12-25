package com.music.bitchord.desktop.refined

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.music.bitchord.desktop.DesktopKeys
import com.music.bitchord.desktop.DesktopStrings
import com.music.bitchord.ui.components.LocalReduceMotion
import com.music.bitchord.ui.components.brioScrollbar
import com.music.bitchord.ui.icons.BitChordIcons
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** One line of a [BrioMenu]. */
internal sealed interface BrioMenuEntry {
    data object Divider : BrioMenuEntry

    data class Header(val title: String) : BrioMenuEntry

    class Item(
        val label: String,
        val icon: ImageVector? = null,
        val value: String = "",
        val selected: Boolean = false,
        val enabled: Boolean = true,
        val destructive: Boolean = false,
        /** Stays up after a click, for something ticked on and off. */
        val keepOpen: Boolean = false,
        /** Slides in over this list; [onClick] is then unused. */
        val submenu: List<BrioMenuEntry>? = null,
        /** A quieter second line, for what is too long to stand at the end. */
        val about: String = "",
        val onClick: () -> Unit = {},
    ) : BrioMenuEntry
}

/** A list of choices with one ticked, as entries. */
internal fun <T> brioChoices(
    options: List<T>,
    chosen: T?,
    label: (T) -> String,
    onChoose: (T) -> Unit,
): List<BrioMenuEntry> = options.map { option ->
    BrioMenuEntry.Item(label(option), selected = option == chosen, onClick = { onChoose(option) })
}

/** The next row the arrow keys can land on, wrapping round; -1 when nothing can be chosen. */
internal fun List<BrioMenuEntry>.step(from: Int, by: Int): Int {
    if (none { it is BrioMenuEntry.Item && it.enabled }) return -1
    var at = if (from < 0 && by < 0) 0 else from
    do at = (at + by).mod(size) while ((get(at) as? BrioMenuEntry.Item)?.enabled != true)
    return at
}

/** The next row starting with [typed] after [from]; the same row when it still matches a longer word. */
internal fun List<BrioMenuEntry>.jump(typed: String, from: Int): Int {
    if (typed.isEmpty() || isEmpty()) return -1
    val start = if (typed.length > 1) from.coerceAtLeast(0) else from + 1
    return indices.map { (start + it).mod(size) }.firstOrNull { index ->
        (get(index) as? BrioMenuEntry.Item)?.let { it.enabled && it.label.startsWith(typed, ignoreCase = true) } == true
    } ?: -1
}

/** Where a menu of [menu] size hangs off [anchor]: below when it fits, else above, always inside [window]. */
internal fun menuPlace(anchor: IntRect, window: IntSize, menu: IntSize, margin: Int, alignEnd: Boolean): MenuPlace {
    val below = anchor.bottom + margin / 2
    val above = anchor.top - menu.height - margin / 2
    val fitsBelow = below + menu.height + margin <= window.height
    val upward = !fitsBelow && (above >= margin || anchor.top > window.height - anchor.bottom)
    val wantedX = if (alignEnd) anchor.right - menu.width else anchor.left
    val x = wantedX.coerceIn(margin, (window.width - menu.width - margin).coerceAtLeast(margin))
    val y = (if (upward) above else below).coerceIn(margin, (window.height - menu.height - margin).coerceAtLeast(margin))
    // It grows out of the button, wherever the window's edge pushed it to.
    val pivot = if (menu.width == 0) 0f else ((anchor.left + anchor.right) / 2f - x).coerceIn(0f, menu.width.toFloat()) / menu.width
    return MenuPlace(IntOffset(x, y), TransformOrigin(pivot, if (upward) 1f else 0f))
}

internal data class MenuPlace(val at: IntOffset, val origin: TransformOrigin)

internal class MenuPosition(private val margin: Int, private val alignEnd: Boolean) : PopupPositionProvider {
    var origin by mutableStateOf(TransformOrigin(0f, 0f))

    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset = menuPlace(anchorBounds, windowSize, popupContentSize, margin, alignEnd).also { origin = it.origin }.at
}

/**
 * Brio's one dropdown. Grows from the button it hangs off, with a highlight that glides between
 * rows; arrows, Home, End, Enter, Escape and typing a name all work. Put it in the same Box as its button.
 */
@Composable
internal fun BrioMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    entries: List<BrioMenuEntry>,
    alignEnd: Boolean = false,
    minWidth: Dp = 208.dp,
) {
    // Kept up while it fades, so closing is seen; the click itself has already acted.
    var mounted by remember { mutableStateOf(expanded) }
    if (expanded) mounted = true
    if (!mounted) return
    // The window hands its shortcuts (arrows, space) to the menu while one is up.
    if (expanded) {
        DisposableEffect(Unit) {
            DesktopKeys.menus.incrementAndGet()
            onDispose { DesktopKeys.menus.decrementAndGet() }
        }
    }
    val margin = with(androidx.compose.ui.platform.LocalDensity.current) { 12.dp.roundToPx() }
    val position = remember(margin, alignEnd) { MenuPosition(margin, alignEnd) }
    val still = LocalReduceMotion.current
    val open = remember { Animatable(0f) }
    LaunchedEffect(expanded) {
        open.animateTo(
            if (expanded) 1f else 0f,
            BrioMotion.spec(if (expanded) BrioMotion.MENU_IN else BrioMotion.MENU_OUT, still),
        )
        if (!expanded) mounted = false
    }
    Popup(
        popupPositionProvider = position,
        onDismissRequest = onDismiss,
        // A menu on its way out no longer takes the mouse or the keyboard.
        properties = PopupProperties(focusable = expanded),
    ) {
        BrioMenuPanel(
            entries,
            onDismiss,
            Modifier.graphicsLayer {
                val p = open.value
                alpha = p
                scaleX = 0.92f + 0.08f * p
                scaleY = 0.86f + 0.14f * p
                transformOrigin = position.origin
            },
            minWidth,
        )
    }
}

/** The menu's surface and rows, without the popup around them. */
@Composable
internal fun BrioMenuPanel(
    entries: List<BrioMenuEntry>,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    minWidth: Dp = 208.dp,
) {
    val tokens = LocalBrioTokens.current
    // The label of the row whose list is open, so the list follows [entries] as they change.
    var inside by remember { mutableStateOf<String?>(null) }
    fun listOf(label: String?): List<BrioMenuEntry> = if (label == null) entries else
        entries.filterIsInstance<BrioMenuEntry.Item>().firstOrNull { it.label == label }?.submenu.orEmpty()
    Box(
        modifier
            .brioSurface(tokens.shapeLarge, 24.dp),
    ) {
        val fade = brioSpec<Float>(BrioMotion.MENU_IN)
        val slide = brioSpec<IntOffset>(BrioMotion.MENU_IN)
        val resize = brioSpec<IntSize>(BrioMotion.MENU_IN)
        AnimatedContent(
            inside,
            transitionSpec = {
                val way = if (targetState != null) 1 else -1
                (fadeIn(fade) + slideInHorizontally(slide) { way * it / 4 }) togetherWith
                    (fadeOut(fade) + slideOutHorizontally(slide) { -way * it / 4 }) using SizeTransform { _, _ -> resize }
            },
            label = "menuLevel",
        ) { level ->
            MenuList(
                entries = listOf(level),
                title = level,
                active = level == inside,
                minWidth = minWidth,
                onOpen = { inside = it },
                onBack = { inside = null },
                onDismiss = onDismiss,
            )
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun MenuList(
    entries: List<BrioMenuEntry>,
    title: String?,
    active: Boolean,
    minWidth: Dp,
    onOpen: (String) -> Unit,
    onBack: () -> Unit,
    onDismiss: () -> Unit,
) {
    val tokens = LocalBrioTokens.current
    val still = LocalReduceMotion.current
    val rows = remember { mutableStateMapOf<Int, Pair<Float, Float>>() }
    val scroll = rememberScrollState()
    val focus = remember { FocusRequester() }
    var at by remember { mutableIntStateOf(-1) }
    var typed by remember { mutableStateOf("") }
    val current by rememberUpdatedState(entries)

    // The highlight: where it is, how tall, and how visible.
    val top = remember { Animatable(0f) }
    val tall = remember { Animatable(0f) }
    val shown by animateFloatAsState(if (at >= 0) 1f else 0f, brioSpec(BrioMotion.HOVER), label = "menuHighlight")
    val target = rows[at]
    LaunchedEffect(target) {
        val (y, h) = target ?: return@LaunchedEffect
        // First landing appears in place; after that it glides.
        if (tall.value == 0f || shown == 0f) {
            top.snapTo(y); tall.snapTo(h)
        } else {
            launch { top.animateTo(y, BrioMotion.spec(BrioMotion.HOVER, still)) }
            tall.animateTo(h, BrioMotion.spec(BrioMotion.HOVER, still))
        }
    }
    LaunchedEffect(active) { if (active) runCatching { focus.requestFocus() } }
    LaunchedEffect(typed) { if (typed.isNotEmpty()) { delay(TYPE_PAUSE_MS); typed = "" } }

    fun choose(item: BrioMenuEntry.Item) {
        if (!item.enabled) return
        if (item.submenu != null) return onOpen(item.label)
        item.onClick()
        if (!item.keepOpen) onDismiss()
    }

    var byKeys by remember { mutableStateOf(false) }
    LaunchedEffect(at, byKeys) {
        val (y, h) = rows[at].takeIf { byKeys } ?: return@LaunchedEffect
        if (y < scroll.value) scroll.scrollTo(y.toInt())
        else if (y + h > scroll.value + scroll.viewportSize) scroll.scrollTo((y + h - scroll.viewportSize).toInt())
    }

    fun onKey(event: KeyEvent): Boolean {
        // Escape acts on release: the page behind listens for the release too, and would close its own panel.
        if (event.key == Key.Escape) {
            if (event.type == KeyEventType.KeyUp) { if (title != null) onBack() else onDismiss() }
            return true
        }
        if (event.type != KeyEventType.KeyDown) return false
        fun go(index: Int): Boolean { byKeys = true; if (index >= 0) at = index; return true }
        return when (event.key) {
            Key.DirectionDown -> go(current.step(at, 1))
            Key.DirectionUp -> go(current.step(at, -1))
            Key.MoveHome -> go(current.step(-1, 1))
            Key.MoveEnd -> go(current.step(0, -1))
            Key.DirectionRight -> (current.getOrNull(at) as? BrioMenuEntry.Item)?.takeIf { it.submenu != null }?.let(::choose) != null
            Key.DirectionLeft -> if (title != null) { onBack(); true } else false
            Key.Enter, Key.NumPadEnter -> { (current.getOrNull(at) as? BrioMenuEntry.Item)?.let(::choose); true }
            else -> {
                val char = event.utf16CodePoint.toChar()
                // A space plays and pauses everywhere else; here it chooses, or continues a name.
                if (char == ' ' && typed.isEmpty()) {
                    (current.getOrNull(at) as? BrioMenuEntry.Item)?.let(::choose)
                    true
                } else if (char.isLetterOrDigit() || char == ' ') {
                    typed += char
                    go(current.jump(typed, at))
                } else false
            }
        }
    }

    Box(Modifier.brioScrollbar(scroll)) {
        Column(
            Modifier
                .width(androidx.compose.foundation.layout.IntrinsicSize.Max)
                .widthIn(min = minWidth, max = 320.dp)
                .heightIn(max = 440.dp)
                .focusRequester(focus)
                .onPreviewKeyEvent(::onKey)
                .focusable()
                .onPointerEvent(PointerEventType.Exit) { at = -1 }
                .verticalScroll(scroll)
                .padding(6.dp)
                .drawBehind {
                    if (shown > 0f && tall.value > 0f) {
                        val radius = 7.dp.toPx()
                        drawRoundRect(
                            tokens.selected.copy(alpha = tokens.selected.alpha * shown),
                            Offset(0f, top.value),
                            Size(size.width, tall.value),
                            CornerRadius(radius, radius),
                        )
                    }
                },
        ) {
            if (title != null) {
                Row(
                    Modifier.fillMaxWidth().clip(tokens.shape).clickable(onClick = onBack).heightIn(min = 36.dp).padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, DesktopStrings["back", "Back"], tint = tokens.textDim, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(title, color = tokens.text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
                MenuLine()
            }
            // Room for an icon or a tick is kept only where some row has one, and then on every row.
            val items = entries.filterIsInstance<BrioMenuEntry.Item>()
            val icons = items.any { it.icon != null }
            val ticks = items.any { it.selected || it.keepOpen }
            entries.forEachIndexed { index, entry ->
                when (entry) {
                    BrioMenuEntry.Divider -> MenuLine()
                    is BrioMenuEntry.Header -> Text(
                        entry.title,
                        Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 4.dp),
                        color = tokens.textDim,
                        style = MaterialTheme.typography.labelMedium,
                    )
                    is BrioMenuEntry.Item -> MenuRow(
                        entry, icons, ticks,
                        Modifier
                            .onPlaced { rows[index] = it.positionInParent().y to it.size.height.toFloat() }
                            .onPointerEvent(PointerEventType.Move) { byKeys = false; at = if (entry.enabled) index else -1 }
                            .onPointerEvent(PointerEventType.Enter) { byKeys = false; at = if (entry.enabled) index else -1 },
                    ) { choose(entry) }
                }
            }
        }
    }
}

private const val TYPE_PAUSE_MS = 700L

@Composable
private fun MenuLine() {
    Box(Modifier.fillMaxWidth().padding(vertical = 5.dp, horizontal = 8.dp).height(1.dp).background(LocalBrioTokens.current.edge))
}

@Composable
private fun MenuRow(item: BrioMenuEntry.Item, icons: Boolean, ticks: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val tokens = LocalBrioTokens.current
    val ink = when {
        !item.enabled -> tokens.textDim.copy(alpha = 0.5f)
        item.destructive -> tokens.danger
        else -> tokens.text
    }
    Row(
        modifier
            .fillMaxWidth()
            .clickable(remember { MutableInteractionSource() }, indication = null, enabled = item.enabled, onClick = onClick)
            .semantics { role = Role.Button; selected = item.selected }
            .heightIn(min = 36.dp)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (item.icon != null) {
            Icon(item.icon, null, tint = if (item.destructive || !item.enabled) ink else tokens.textSoft, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(12.dp))
        } else if (icons) Spacer(Modifier.width(29.dp))
        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
            Text(
                item.label,
                color = ink,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (item.selected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.about.isNotBlank()) Text(item.about, color = tokens.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (item.value.isNotBlank()) {
            Spacer(Modifier.width(16.dp))
            Text(item.value, color = tokens.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 1)
        }
        if (item.submenu != null) {
            Spacer(Modifier.width(10.dp))
            Icon(BitChordIcons.ChevronRight, null, tint = tokens.textDim, modifier = Modifier.size(15.dp))
        } else if (ticks) {
            Spacer(Modifier.width(12.dp))
            BrioTick(item.selected)
        }
    }
}

/** A tick that draws itself in and out. */
@Composable
internal fun BrioTick(on: Boolean, modifier: Modifier = Modifier) {
    val ink = LocalBrioTokens.current.accent
    val still = LocalReduceMotion.current
    // Already ticked when the menu opens: it draws in with the menu.
    val drawn = remember { Animatable(0f) }
    LaunchedEffect(on) { drawn.animateTo(if (on) 1f else 0f, BrioMotion.spec(BrioMotion.SELECTION, still)) }
    androidx.compose.foundation.Canvas(modifier.size(16.dp)) {
        if (drawn.value <= 0f) return@Canvas
        val whole = Path().apply {
            moveTo(size.width * 0.18f, size.height * 0.53f)
            lineTo(size.width * 0.41f, size.height * 0.75f)
            lineTo(size.width * 0.83f, size.height * 0.27f)
        }
        val measure = PathMeasure().apply { setPath(whole, false) }
        val part = Path()
        measure.getSegment(0f, measure.length * drawn.value, part, true)
        drawPath(part, ink, style = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
