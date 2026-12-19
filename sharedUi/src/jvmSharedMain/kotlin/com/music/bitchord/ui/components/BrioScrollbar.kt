package com.music.bitchord.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Whether scrolling areas draw a draggable scrollbar: on for the desktop app, off on phones. */
val LocalScrollbarsEnabled = compositionLocalOf { false }

/** How much there is to scroll, in pixels along the scrolling axis. */
private class ScrollMetrics(val content: Float, val viewport: Float, val offset: Float)

/** A slim, theme-coloured, draggable scrollbar drawn over a [ScrollState] area. */
@Composable
fun Modifier.brioScrollbar(state: ScrollState): Modifier = brioScrollbar(
    key = state,
    metrics = { ScrollMetrics((state.maxValue + state.viewportSize).toFloat(), state.viewportSize.toFloat(), state.value.toFloat()) },
    scrollTo = { state.scrollTo(it.roundToInt()) },
)

/** `verticalScroll(rememberScrollState())` with the scrollbar drawn over it. */
@Composable
fun Modifier.brioVerticalScroll(): Modifier {
    val state = androidx.compose.foundation.rememberScrollState()
    return brioScrollbar(state).then(Modifier.verticalScroll(state))
}

/** Lazy lists measure only what is on screen, so the length comes from the average visible row. */
@Composable
fun Modifier.brioScrollbar(state: LazyListState): Modifier {
    fun rowSize(): Float? = state.layoutInfo.visibleItemsInfo.takeIf { it.isNotEmpty() }
        ?.let { items -> items.sumOf { it.size }.toFloat() / items.size + state.layoutInfo.mainAxisItemSpacing }
    return brioScrollbar(
        key = state,
        metrics = {
            val info = state.layoutInfo
            rowSize()?.let { row ->
                ScrollMetrics(
                    content = row * info.totalItemsCount + info.beforeContentPadding + info.afterContentPadding,
                    viewport = (info.viewportEndOffset - info.viewportStartOffset).toFloat(),
                    offset = state.firstVisibleItemIndex * row + state.firstVisibleItemScrollOffset,
                )
            }
        },
        scrollTo = { target ->
            rowSize()?.let { row -> state.scrollToItem((target / row).toInt(), (target % row).roundToInt()) }
        },
    )
}

/** As for lists, by grid line: a line's height times how many lines the items fill. */
@Composable
fun Modifier.brioScrollbar(state: LazyGridState): Modifier {
    // The widest visible line, so a full-width header at the top does not read as one column.
    fun columns(): Int = state.layoutInfo.visibleItemsInfo.groupingBy { it.row }.eachCount().values.maxOrNull() ?: 1
    fun lineSize(): Float? = state.layoutInfo.visibleItemsInfo.takeIf { it.isNotEmpty() }
        ?.let { items -> items.maxOf { it.size.height }.toFloat() + state.layoutInfo.mainAxisItemSpacing }
    return brioScrollbar(
        key = state,
        metrics = {
            val info = state.layoutInfo
            lineSize()?.let { line ->
                val cols = columns()
                ScrollMetrics(
                    content = line * ((info.totalItemsCount + cols - 1) / cols) + info.beforeContentPadding + info.afterContentPadding,
                    viewport = (info.viewportEndOffset - info.viewportStartOffset).toFloat(),
                    offset = (state.firstVisibleItemIndex / cols) * line + state.firstVisibleItemScrollOffset,
                )
            }
        },
        scrollTo = { target ->
            lineSize()?.let { line -> state.scrollToItem((target / line).toInt() * columns(), (target % line).roundToInt()) }
        },
    )
}

@Composable
private fun Modifier.brioScrollbar(
    key: Any,
    metrics: () -> ScrollMetrics?,
    scrollTo: suspend (Float) -> Unit,
): Modifier {
    if (!LocalScrollbarsEnabled.current) return this
    val color = MaterialTheme.colorScheme.onSurface
    val scope = rememberCoroutineScope()
    var hot by remember { mutableStateOf(false) }
    val emphasis by animateFloatAsState(if (hot) 1f else 0f, tween(140), label = "scrollbar")

    /** Thumb top and height in a track of [track] pixels, or null when nothing overflows. */
    fun thumb(m: ScrollMetrics, track: Float, minThumb: Float): Pair<Float, Float>? {
        val scrollable = m.content - m.viewport
        if (scrollable <= 1f || track <= 0f) return null
        val height = (track * m.viewport / m.content).coerceIn(minOf(minThumb, track), track)
        return (m.offset / scrollable).coerceIn(0f, 1f) * (track - height) to height
    }

    return this
        .pointerInput(key) {
            val zone = 10.dp.toPx()
            val minThumb = 32.dp.toPx()
            // While dragging: where the thumb was held, and the sizes frozen at the press, so an
            // estimate that shifts as rows of other heights come into view cannot make it jitter.
            var grab: Float? = null
            var frozen: ScrollMetrics? = null
            var frozenThumb = 0f
            var job: Job? = null
            awaitPointerEventScope {
                while (true) {
                    // Initial pass: a press on the thumb must not also click the row beneath it.
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull() ?: continue
                    val inStrip = change.position.x >= size.width - zone
                    if (grab != null && !change.pressed) {
                        // Released, possibly outside the window where no Release arrives.
                        grab = null
                        frozen = null
                        change.consume()
                    }
                    val held = grab
                    val m = frozen
                    if (held != null && m != null) {
                        val travel = size.height - frozenThumb
                        val target = ((change.position.y - held) / travel).coerceIn(0f, 1f) * (m.content - m.viewport)
                        job?.cancel()
                        job = scope.launch { scrollTo(target) }
                        change.consume()
                        hot = true
                        continue
                    }
                    // Only the thumb itself takes a press, so buttons beside it keep their clicks.
                    val bar = if (inStrip) metrics()?.let { now -> thumb(now, size.height.toFloat(), minThumb)?.let { now to it } } else null
                    val onThumb = bar != null && change.position.y in bar.second.first..bar.second.first + bar.second.second
                    if (event.type == PointerEventType.Press && onThumb && event.buttons.isPrimaryPressed && bar != null) {
                        grab = change.position.y - bar.second.first
                        frozen = bar.first
                        frozenThumb = bar.second.second
                        change.consume()
                    }
                    hot = event.type != PointerEventType.Exit && onThumb
                }
            }
        }
        .drawWithContent {
            drawContent()
            val m = metrics() ?: return@drawWithContent
            val (top, height) = thumb(m, size.height, 32.dp.toPx()) ?: return@drawWithContent
            val width = (4 + 4 * emphasis).dp.toPx()
            val inset = 3.dp.toPx()
            val x = size.width - width - inset
            val radius = CornerRadius(width / 2)
            if (emphasis > 0f) {
                drawRoundRect(color.copy(alpha = 0.08f * emphasis), Offset(x, 0f), Size(width, size.height), radius)
            }
            drawRoundRect(color.copy(alpha = 0.28f + 0.32f * emphasis), Offset(x, top), Size(width, height), radius)
        }
}
