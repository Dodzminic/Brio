package com.music.bitchord.desktop.refined

import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.TextButton
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * A card over the dimmed window. Escape, a click outside and its own buttons all close it the same
 * way: it settles back while the work it asked for has already begun.
 */
@Composable
internal fun BrioDialog(
    title: String,
    onDismiss: () -> Unit,
    width: Dp = 480.dp,
    subtitle: String = "",
    buttons: @Composable RowScope.(close: () -> Unit) -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) = DialogShell(onDismiss, width) { close ->
    val tokens = LocalBrioTokens.current
    Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = tokens.text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            if (subtitle.isNotBlank()) Text(subtitle, color = tokens.textDim, style = MaterialTheme.typography.bodyMedium)
        }
        BrioIconButton(Icons.Rounded.Close, DesktopStrings["close", "Close"], close)
    }
    Column(Modifier.weight(1f, fill = false).padding(vertical = 16.dp), content = content)
    DialogButtons { buttons(close) }
}

@Composable
private fun DialogButtons(content: @Composable RowScope.() -> Unit) =
    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), Arrangement.spacedBy(10.dp, Alignment.End), Alignment.CenterVertically, content)

/** Material's alert in the Original look, and Brio's own dialog in the Refined one. */
@Composable
internal fun DesktopAlert(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
    containerColor: Color? = null,
    properties: DialogProperties = DialogProperties(),
) {
    if (!refinedLook()) return AlertDialog(
        onDismissRequest, confirmButton, modifier, dismissButton, title = title, text = text,
        containerColor = containerColor ?: AlertDialogDefaults.containerColor, properties = properties,
    )
    DialogShell(onDismissRequest, 480.dp, wavesAway = properties.dismissOnClickOutside) {
        val tokens = LocalBrioTokens.current
        CompositionLocalProvider(LocalContentColor provides tokens.text) {
            Box(Modifier.padding(horizontal = 24.dp)) { ProvideTextStyle(MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), title) }
        }
        CompositionLocalProvider(LocalContentColor provides tokens.textSoft) {
            Box(Modifier.weight(1f, fill = false).padding(horizontal = 24.dp, vertical = 16.dp)) { ProvideTextStyle(MaterialTheme.typography.bodyMedium, text) }
        }
        DialogButtons {
            dismissButton?.invoke()
            confirmButton()
        }
    }
}

/** A button of a [DesktopAlert]. */
@Composable
internal fun DialogAction(label: String, onClick: () -> Unit, enabled: Boolean = true, primary: Boolean = false) {
    if (refinedLook()) Box(Modifier.padding(start = 6.dp)) { BrioButton(label, onClick, primary = primary, enabled = enabled) }
    else TextButton(onClick, enabled = enabled) { Text(label) }
}

@Composable
internal fun DialogShell(
    onDismiss: () -> Unit,
    width: Dp,
    /** Takes the height there is rather than what its content asks for. */
    tall: Boolean = false,
    /** Off while something is under way that neither Esc nor a stray click may end. */
    wavesAway: Boolean = true,
    content: @Composable ColumnScope.(close: () -> Unit) -> Unit,
) {
    val tokens = LocalBrioTokens.current
    val still = LocalReduceMotion.current
    val scope = rememberCoroutineScope()
    val shown = remember { Animatable(0f) }
    var closing by remember { mutableStateOf(false) }
    val dismiss by rememberUpdatedState(onDismiss)
    val focus = remember { FocusRequester() }
    var inside by remember { mutableStateOf(false) }
    val close: () -> Unit = {
        if (!closing) {
            closing = true
            scope.launch {
                shown.animateTo(0f, BrioMotion.spec(BrioMotion.MENU_OUT, still))
                dismiss()
                // Still here two frames on: its owner kept it, so it must not stay unseen over the app.
                repeat(2) { withFrameNanos { } }
                closing = false
                shown.animateTo(1f, BrioMotion.spec(BrioMotion.DIALOG, still))
            }
        }
    }
    val wave = { if (wavesAway) close() }
    DisposableEffect(Unit) {
        DesktopKeys.menus.incrementAndGet()
        onDispose { DesktopKeys.menus.decrementAndGet() }
    }
    LaunchedEffect(Unit) {
        // A text box that already took the cursor keeps it.
        if (!inside) runCatching { focus.requestFocus() }
        shown.animateTo(1f, BrioMotion.spec(BrioMotion.DIALOG, still))
    }
    Popup(popupPositionProvider = WholeWindow, onDismissRequest = wave, properties = PopupProperties(focusable = true)) {
        Box(
            Modifier
                .fillMaxSize()
                .onPreviewKeyEvent { event ->
                    (event.type == KeyEventType.KeyDown && event.key == Key.Escape).also { if (it) wave() }
                }
                .onFocusChanged { inside = it.hasFocus }
                .focusRequester(focus)
                .focusable()
                .drawBehind { drawRect(Color.Black, alpha = 0.58f * shown.value) }
                .clickable(remember { MutableInteractionSource() }, null, onClick = wave)
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier
                    .graphicsLayer {
                        val p = shown.value
                        alpha = p
                        scaleX = 0.95f + 0.05f * p
                        scaleY = 0.95f + 0.05f * p
                        translationY = (1f - p) * 10.dp.toPx()
                    }
                    .widthIn(max = width)
                    .fillMaxWidth()
                    .then(if (tall) Modifier.fillMaxHeight() else Modifier)
                    .brioSurface(DialogShape, 36.dp)
                    .clickable(remember { MutableInteractionSource() }, null) {}
                    .padding(vertical = 20.dp),
            ) {
                content(close)
            }
        }
    }
}

private val DialogShape = RoundedCornerShape(16.dp)

private object WholeWindow : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize) = IntOffset.Zero
}

/** Asks before something that cannot be taken back. [action] names what will happen. */
@Composable
internal fun BrioConfirm(title: String, detail: String, action: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val tokens = LocalBrioTokens.current
    BrioDialog(title, onDismiss, 420.dp, buttons = { close ->
        BrioButton(DesktopStrings["cancel", "Cancel"], close)
        BrioButton(action, { onConfirm(); close() }, primary = true)
    }) {
        Text(detail, Modifier.padding(horizontal = 24.dp), color = tokens.textSoft, style = MaterialTheme.typography.bodyMedium)
    }
}

/** A button that says what is chosen and opens the choices. */
@Composable
internal fun BrioDropdown(
    label: String,
    entries: List<BrioMenuEntry>,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    alignEnd: Boolean = true,
) {
    val tokens = LocalBrioTokens.current
    var open by remember { mutableStateOf(false) }
    val fill by animateColorAsState(if (open) tokens.raised else tokens.raised.copy(alpha = 0.42f), brioSpec(BrioMotion.HOVER), label = "dropdown")
    Box(modifier) {
        Row(
            Modifier
                .height(38.dp)
                .brioClick(RoundedCornerShape(10.dp), pressScale = 0.98f) { open = true }
                .background(fill)
                .border(1.dp, tokens.edge, RoundedCornerShape(10.dp))
                .padding(start = 12.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Icon(icon, null, tint = tokens.textDim, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(label, color = tokens.text, style = MaterialTheme.typography.bodyMedium, maxLines = 1, softWrap = false)
            Spacer(Modifier.width(4.dp))
            BrioChevron(open, tokens.textDim, Modifier.size(18.dp))
        }
        BrioMenu(open, { open = false }, entries, alignEnd = alignEnd)
    }
}

/** How far something has got; [fraction] null while that is not known. */
@Composable
internal fun BrioProgress(fraction: Float?, modifier: Modifier = Modifier) {
    val tokens = LocalBrioTokens.current
    val shape = RoundedCornerShape(2.dp)
    if (fraction == null) {
        LinearProgressIndicator(modifier.height(3.dp).clip(shape), color = tokens.accent, trackColor = tokens.edge)
    } else {
        val shown by animateFloatAsState(fraction.coerceIn(0f, 1f), brioSpec(BrioMotion.CARD), label = "progress")
        Box(modifier.height(3.dp).clip(shape).background(tokens.edge).drawBehind { drawRect(tokens.accent, size = Size(size.width * shown, size.height)) })
    }
}

/** A word on something that just happened, over the player bar, gone by itself. */
internal object BrioNotices {
    internal class Notice(val text: String, val icon: ImageVector?)

    internal var current by mutableStateOf<Notice?>(null)

    fun say(text: String, icon: ImageVector? = null) {
        current = Notice(text, icon)
    }
}

@Composable
internal fun BrioNoticeHost(modifier: Modifier = Modifier) {
    val tokens = LocalBrioTokens.current
    val notice = BrioNotices.current
    val still = LocalReduceMotion.current
    LaunchedEffect(notice) {
        if (notice == null) return@LaunchedEffect
        delay(NOTICE_MS)
        if (BrioNotices.current === notice) BrioNotices.current = null
    }
    AnimatedContent(
        notice,
        modifier,
        transitionSpec = {
            val time = BrioMotion.NOTICE
            (fadeIn(BrioMotion.spec(time, still)) + slideInVertically(BrioMotion.spec(time, still)) { it / 2 }) togetherWith
                fadeOut(BrioMotion.spec(BrioMotion.HOVER, still)) using SizeTransform(clip = false)
        },
        contentAlignment = Alignment.BottomCenter,
        label = "notice",
    ) { said ->
        if (said != null) {
            Row(
                Modifier
                    .padding(12.dp)
                    .brioSurface(tokens.shapeLarge, 20.dp, tokens.raised)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                said.icon?.let {
                    Icon(it, null, tint = tokens.accent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(10.dp))
                }
                Text(said.text, color = tokens.text, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

private const val NOTICE_MS = 3_200L
