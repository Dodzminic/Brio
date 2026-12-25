package com.music.bitchord.desktop.refined

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.zIndex
import bitchord.desktopapp.generated.resources.Res
import bitchord.desktopapp.generated.resources.studio_mark
import com.music.bitchord.desktop.DesktopAppearanceSettings
import com.music.bitchord.desktop.DesktopGrain
import com.music.bitchord.desktop.DesktopKeys
import com.music.bitchord.desktop.DesktopStrings
import com.music.bitchord.desktop.LocalDesktopHaze
import com.music.bitchord.desktop.reorderTargetSlot
import com.music.bitchord.desktop.workspace.BrioWorkspace
import com.music.bitchord.desktop.workspace.Workspaces
import com.music.bitchord.ui.components.LocalReduceMotion
import com.music.bitchord.ui.components.optimizedHazeEffect
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource

/** How far row [index] has come in when the clock they all share stands at [clock]. */
internal fun rowArrival(clock: Float, index: Int): Float =
    BrioMotion.Out.transform(((clock * BrioMotion.SWITCHER_ROWS - index * ROW_STEP_MS) / ROW_MS).coerceIn(0f, 1f))

/** The next of [count] rows from [from], wrapping round; from none it is the first, or the last going up. */
internal fun stepRow(from: Int, by: Int, count: Int): Int = if (from < 0) (if (by > 0) 0 else count - 1) else (from + by).mod(count)

/**
 * The list under Brio's logo. It unfolds from the logo and folds back into it; both run on two
 * clocks read only while drawing, so nothing is composed again on the way.
 */
@Composable
internal fun WorkspaceMenu(expanded: Boolean, switch: WorkspaceSwitch, onDismiss: () -> Unit) {
    // Kept up while it folds away. Opened again on the way, it turns round where it is.
    var mounted by remember { mutableStateOf(expanded) }
    if (expanded) mounted = true
    if (!mounted) return
    if (expanded) DisposableEffect(Unit) {
        DesktopKeys.menus.incrementAndGet()
        onDispose { DesktopKeys.menus.decrementAndGet() }
    }
    val margin = with(LocalDensity.current) { 12.dp.roundToPx() }
    val position = remember(margin) { MenuPosition(margin, alignEnd = false) }
    val still = LocalReduceMotion.current
    val open = remember { Animatable(0f) }
    val rows = remember { Animatable(0f) }
    LaunchedEffect(expanded) {
        if (expanded) {
            launch { rows.animateTo(1f, if (still) snap() else tween(BrioMotion.SWITCHER_ROWS, easing = LinearEasing)) }
            open.animateTo(1f, BrioMotion.settle(still))
        } else {
            open.animateTo(0f, BrioMotion.spec(BrioMotion.SWITCHER_OUT, still, arriving = false))
            mounted = false
        }
    }
    // On its way out it no longer takes the mouse or the keyboard.
    Popup(popupPositionProvider = position, onDismissRequest = onDismiss, properties = PopupProperties(focusable = expanded)) {
        WorkspacePanel(
            switch, { rows.value }, onDismiss,
            Modifier.graphicsLayer {
                val p = open.value
                alpha = p.coerceIn(0f, 1f)
                scaleX = 0.95f + 0.05f * p
                scaleY = 0.93f + 0.07f * p
                translationY = (p - 1f) * 10.dp.toPx() * (if (position.origin.pivotFractionY > 0.5f) -1f else 1f)
                transformOrigin = position.origin
            },
        )
    }
}

/** The panel itself, without the popup around it: the workspaces, and behind them how they are arranged. */
@Composable
internal fun WorkspacePanel(switch: WorkspaceSwitch, clock: () -> Float, onDismiss: () -> Unit, modifier: Modifier = Modifier, startManaging: Boolean = false) {
    val tokens = LocalBrioTokens.current
    val grain by DesktopAppearanceSettings.grain.collectAsState()
    var managing by remember { mutableStateOf(startManaging) }
    Box(modifier.width(WIDE).switcherGlass(tokens.shapeLarge)) {
        if (grain) Box(Modifier.matchParentSize().graphicsLayer { alpha = if (tokens.light) 0.45f else 0.8f }) { DesktopGrain() }
        val fade = brioSpec<Float>(BrioMotion.TAB)
        val slide = brioSpec<IntOffset>(BrioMotion.TAB)
        val resize = brioSpec<IntSize>(BrioMotion.TAB)
        AnimatedContent(
            managing,
            transitionSpec = {
                val way = if (targetState) 1 else -1
                (fadeIn(fade) + slideInHorizontally(slide) { way * it / 5 }) togetherWith
                    (fadeOut(fade) + slideOutHorizontally(slide) { -way * it / 5 }) using SizeTransform { _, _ -> resize }
            },
            label = "switcherLevel",
        ) { level ->
            val spaces = switch.spaces
            if (level && spaces != null) ManageList(switch, spaces, level == managing) { managing = false }
            else ChoiceList(switch, clock, level == managing, { managing = true }, onDismiss)
        }
    }
}

@Composable
private fun Modifier.switcherGlass(shape: Shape): Modifier {
    val tokens = LocalBrioTokens.current
    val reduce by DesktopAppearanceSettings.reduceDynamicBlur.collectAsState()
    val haze = LocalDesktopHaze.current
    // The Studio looks have a glass of their own; without blur every look has its solid panel.
    if (tokens.material != null || reduce || haze == null) return brioSurface(shape, 24.dp)
    return shadow(24.dp, shape).clip(shape)
        .optimizedHazeEffect(haze, HazeStyle(tokens.ground, listOf(HazeTint(tokens.panel.copy(alpha = 0.82f))), 28.dp, 0f, HazeTint(tokens.panel)))
        .border(1.dp, Brush.verticalGradient(listOf(tokens.text.copy(alpha = 0.18f), tokens.text.copy(alpha = 0.07f))), shape)
}

private fun DrawScope.band(color: Color, top: Float, height: Float) {
    if (color.alpha > 0f) drawRoundRect(color, Offset(0f, top), Size(size.width, height), CornerRadius(9.dp.toPx()))
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun ChoiceList(switch: WorkspaceSwitch, clock: () -> Float, active: Boolean, onManage: () -> Unit, onDismiss: () -> Unit) {
    val tokens = LocalBrioTokens.current
    val still = LocalReduceMotion.current
    val shown = switch.shown
    // The last row is Manage Workspaces, a little lower than the rest and under a line.
    val count = shown.size + if (switch.spaces != null) 1 else 0
    fun topOf(row: Int): Dp = ROW * row + if (row == shown.size) LINE else 0.dp
    var at by remember { mutableIntStateOf(-1) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(active) { if (active) runCatching { focus.requestFocus() } }

    fun choose(row: Int) {
        val one = shown.getOrNull(row)
        if (one == null) { if (row == shown.size) onManage(); return }
        switch.onChoose(one)
        onDismiss()
    }

    fun onKey(event: KeyEvent): Boolean {
        // Escape acts on release: the page behind listens for the release too, and would close its own panel.
        if (event.key == Key.Escape) {
            if (event.type == KeyEventType.KeyUp) onDismiss()
            return true
        }
        if (event.type != KeyEventType.KeyDown) return false
        when (event.key) {
            Key.DirectionDown -> at = stepRow(at, 1, count)
            Key.DirectionUp -> at = stepRow(at, -1, count)
            Key.MoveHome -> at = 0
            Key.MoveEnd -> at = count - 1
            Key.Enter, Key.NumPadEnter, Key.Spacebar -> choose(at)
            else -> {
                // They all begin with "Brio", so a letter goes by the word after it.
                val typed = event.utf16CodePoint.toChar()
                if (!typed.isLetter()) return false
                val rows = shown.indices.map { (it + at + 1).mod(shown.size) }
                rows.firstOrNull { shown[it].label.substringAfter(' ').startsWith(typed, ignoreCase = true) }?.let { at = it }
            }
        }
        return true
    }

    val chosen by animateFloatAsState(shown.indexOf(switch.current).toFloat(), BrioMotion.settle(still), label = "switcherChosen")
    // Lands under the pointer at once, and glides from there on.
    val lit = remember { Animatable(0f) }
    val litTall = remember { Animatable(0f) }
    val litShown by animateFloatAsState(if (at >= 0) 1f else 0f, brioSpec(BrioMotion.HOVER), label = "switcherHover")
    LaunchedEffect(at) {
        if (at < 0) return@LaunchedEffect
        val top = topOf(at).value
        val tall = (if (at == shown.size) FOOT else ROW).value
        if (litShown == 0f) { lit.snapTo(top); litTall.snapTo(tall) } else {
            launch { lit.animateTo(top, BrioMotion.spec(BrioMotion.HOVER, still)) }
            litTall.animateTo(tall, BrioMotion.spec(BrioMotion.HOVER, still))
        }
    }
    Column(
        Modifier
            .focusRequester(focus).onPreviewKeyEvent(::onKey).focusable()
            .onPointerEvent(PointerEventType.Exit) { at = -1 }
            .verticalScroll(rememberScrollState())
            .padding(PAD)
            .drawBehind {
                val arrived = rowArrival(clock(), 0)
                if (chosen >= 0f) {
                    val top = ROW.toPx() * chosen
                    band(tokens.selected.copy(alpha = tokens.selected.alpha * arrived), top, ROW.toPx())
                    val bar = 20.dp.toPx()
                    drawRoundRect(tokens.accent.copy(alpha = arrived), Offset(0f, top + (ROW.toPx() - bar) / 2), Size(3.dp.toPx(), bar), CornerRadius(2.dp.toPx()))
                }
                band(tokens.hover.copy(alpha = tokens.hover.alpha * litShown), lit.value.dp.toPx(), litTall.value.dp.toPx())
            },
    ) {
        fun Modifier.row(index: Int) = fillMaxWidth()
            .graphicsLayer {
                val p = rowArrival(clock(), index)
                alpha = p
                translationY = (p - 1f) * 9.dp.toPx()
            }
            .onPointerEvent(PointerEventType.Move) { at = index }
            .onPointerEvent(PointerEventType.Enter) { at = index }
        shown.forEachIndexed { index, one ->
            val on = one == switch.current
            Row(
                Modifier.row(index).height(ROW)
                    .clickable(remember { MutableInteractionSource() }, indication = null) { choose(index) }
                    .semantics { role = Role.Button; selected = on }
                    .padding(start = 12.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                WorkspaceSign(one, lit = at == index)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(one.label, color = tokens.text, style = MaterialTheme.typography.bodyMedium, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(one.detail, color = tokens.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.width(10.dp))
                BrioTick(on)
            }
        }
        if (switch.spaces != null) {
            Box(Modifier.fillMaxWidth().height(LINE), Alignment.Center) { Box(Modifier.fillMaxWidth().padding(horizontal = 10.dp).height(1.dp).background(tokens.edge)) }
            Row(
                Modifier.row(shown.size).height(FOOT)
                    .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onManage)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.width(SIGN), Alignment.Center) { Icon(Icons.Rounded.Tune, null, Modifier.size(17.dp), tint = tokens.textSoft) }
                Spacer(Modifier.width(12.dp))
                Text(DesktopStrings["ws_manage", "Manage Workspaces"], color = tokens.textSoft, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
            }
        }
    }
}

/** Which workspaces the list has, and in what order. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun ManageList(switch: WorkspaceSwitch, spaces: Workspaces, active: Boolean, onBack: () -> Unit) {
    val tokens = LocalBrioTokens.current
    val still = LocalReduceMotion.current
    val scope = rememberCoroutineScope()
    var at by remember { mutableIntStateOf(-1) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(active) { if (active) runCatching { focus.requestFocus() } }
    // The order under the hand, saved when it is let go.
    var held by remember { mutableStateOf<BrioWorkspace?>(null) }
    var live by remember { mutableStateOf(spaces.order) }
    var from by remember { mutableIntStateOf(0) }
    var by by remember { mutableFloatStateOf(0f) }
    val order = if (held != null) live else spaces.order

    fun show(one: BrioWorkspace) {
        if (one == BrioWorkspace.BRIO) return
        val on = one in spaces.hidden
        if (!on && one == switch.current) switch.onChoose(BrioWorkspace.BRIO)
        spaces.show(one, on)
    }

    fun move(one: BrioWorkspace, to: Int): Boolean {
        if (to !in spaces.order.indices) return false
        spaces.arrange((spaces.order - one).toMutableList().apply { add(to, one) })
        return true
    }

    fun onKey(event: KeyEvent): Boolean {
        if (event.key == Key.Escape) {
            if (event.type == KeyEventType.KeyUp) onBack()
            return true
        }
        if (event.type != KeyEventType.KeyDown) return false
        val step = when (event.key) { Key.DirectionDown -> 1; Key.DirectionUp -> -1; else -> 0 }
        when {
            step != 0 && event.isAltPressed -> spaces.order.getOrNull(at)?.let { if (move(it, at + step)) at += step }
            step != 0 -> at = stepRow(at, step, spaces.order.size)
            event.key == Key.DirectionLeft -> onBack()
            event.key == Key.Enter || event.key == Key.NumPadEnter || event.key == Key.Spacebar -> spaces.order.getOrNull(at)?.let(::show)
            else -> return false
        }
        return true
    }

    Column(
        Modifier
            .focusRequester(focus).onPreviewKeyEvent(::onKey).focusable()
            .onPointerEvent(PointerEventType.Exit) { at = -1 }
            .verticalScroll(rememberScrollState())
            .padding(PAD),
    ) {
        Row(
            Modifier.fillMaxWidth().height(FOOT).brioClick(RoundedCornerShape(9.dp), pressScale = 0.99f, onClick = onBack).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, DesktopStrings["back", "Back"], Modifier.size(17.dp), tint = tokens.textSoft)
            Spacer(Modifier.width(12.dp))
            Text(DesktopStrings["ws_manage", "Manage Workspaces"], color = tokens.text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
        Box(Modifier.fillMaxWidth().height(LINE), Alignment.Center) { Box(Modifier.fillMaxWidth().padding(horizontal = 10.dp).height(1.dp).background(tokens.edge)) }
        order.forEachIndexed { slot, one ->
            key(one) {
                val dragging = held == one
                val on = one !in spaces.hidden
                // Rows stand where the list puts them and slide there from where they were.
                val away = remember { Animatable(0f) }
                val was = remember { intArrayOf(slot) }
                LaunchedEffect(slot) {
                    val jump = was[0] - slot
                    was[0] = slot
                    if (jump == 0 || dragging) return@LaunchedEffect
                    away.snapTo(away.value + jump)
                    away.animateTo(0f, BrioMotion.settle(still))
                }
                val present by animateFloatAsState(if (on) 1f else 0.5f, brioSpec(BrioMotion.SELECTION), label = "switcherHidden")
                Row(
                    Modifier.fillMaxWidth().height(ROW)
                        .zIndex(if (dragging) 1f else 0f)
                        .graphicsLayer { translationY = if (dragging) by - (slot - from) * ROW.toPx() else away.value * ROW.toPx() }
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (dragging) tokens.raised else if (at == slot) tokens.hover else Color.Transparent)
                        .onPointerEvent(PointerEventType.Move) { if (held == null) at = slot }
                        .semantics {
                            customActions = listOf(
                                CustomAccessibilityAction(DesktopStrings["move_up", "Move up"]) { move(one, slot - 1) },
                                CustomAccessibilityAction(DesktopStrings["move_down", "Move down"]) { move(one, slot + 1) },
                            )
                        }
                        .padding(start = 12.dp, end = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(Modifier.weight(1f).graphicsLayer { alpha = present }, verticalAlignment = Alignment.CenterVertically) {
                        WorkspaceSign(one, lit = dragging)
                        Spacer(Modifier.width(12.dp))
                        Text(one.label, color = tokens.text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (one == BrioWorkspace.BRIO) Text(DesktopStrings["ws_always", "Always on"], color = tokens.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                    else BrioSwitch(on, { show(one) })
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        Icons.Rounded.DragHandle, DesktopStrings["drag_to_reorder", "Drag to reorder"],
                        Modifier.size(24.dp).pointerInput(one) {
                            detectDragGestures(
                                onDragStart = { live = spaces.order; from = live.indexOf(one); by = 0f; held = one },
                                onDragEnd = {
                                    // Saved at once; the row then glides home from where the hand left it.
                                    spaces.arrange(live)
                                    val left = by / ROW.toPx() - (live.indexOf(one) - from)
                                    scope.launch { away.snapTo(left); held = null; away.animateTo(0f, BrioMotion.settle(still)) }
                                },
                                onDragCancel = { held = null },
                            ) { change, amount ->
                                change.consume()
                                by += amount.y
                                val to = reorderTargetSlot(live.map { ROW.toPx() }, from, by)
                                if (live.indexOf(one) != to) live = (live - one).toMutableList().apply { add(to, one) }
                            }
                        }.padding(3.dp),
                        tint = tokens.textDim,
                    )
                }
            }
        }
        Text(
            DesktopStrings["ws_manage_hint", "Drag, or press Alt with the up and down arrows, to change the order."],
            Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 6.dp),
            color = tokens.textDim, style = MaterialTheme.typography.bodySmall,
        )
    }
}

/** A workspace's sign, in the look's own ink. Brio's is its emblem. */
@Composable
private fun WorkspaceSign(one: BrioWorkspace, lit: Boolean) {
    val ink = LocalBrioTokens.current.text
    val glow by animateFloatAsState(if (lit) 1f else 0f, brioSpec(BrioMotion.HOVER), label = "switcherSign")
    Box(Modifier.size(SIGN).graphicsLayer { scaleX = 1f + 0.08f * glow; scaleY = scaleX }, Alignment.Center) {
        if (one == BrioWorkspace.BRIO) Image(painterResource(Res.drawable.studio_mark), null, Modifier.size(28.dp), colorFilter = ColorFilter.tint(ink))
        else Icon(one.icon, null, Modifier.size(22.dp), tint = ink)
    }
}

private val WIDE = 304.dp
private val PAD = 6.dp
private val ROW = 54.dp
private val FOOT = 40.dp
private val LINE = 11.dp
private val SIGN = 32.dp
private const val ROW_MS = 180f
private const val ROW_STEP_MS = 20f
