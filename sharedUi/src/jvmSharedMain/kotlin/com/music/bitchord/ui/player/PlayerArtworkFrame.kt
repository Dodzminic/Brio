package com.music.bitchord.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** A host-supplied artwork renderer uses the same position and scrub transaction as the player. */
data class PlayerArtworkFrame(
    val trackKey: String,
    val previousKey: String?,
    val nextKey: String?,
    val title: String,
    val artist: String,
    val artwork: Any?,
    val accent: Color,
    val playing: Boolean,
    val durationMs: Long,
    val shown: () -> Float,
    val onScrub: ((Float) -> Unit)?,
    val onFinish: () -> Unit,
    val onCancel: () -> Unit,
    val reducedMotion: Boolean,
    val preview: Boolean,
)

private fun Float.safeFraction() = if (isFinite()) coerceIn(0f, 1f) else 0f

/** One accessible seek surface, used on both the mechanical artwork and the ordinary progress bar. */
@Composable
fun PlayerArtworkSeekTrack(
    frame: PlayerArtworkFrame,
    modifier: Modifier = Modifier,
    engraved: Boolean = false,
) {
    val current by rememberUpdatedState(frame)
    val enabled = frame.onScrub != null && frame.durationMs > 0
    var focused by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val accent = frame.accent.takeUnless { it == Color.Unspecified } ?: MaterialTheme.colorScheme.primary
    Box(
        modifier
            .onFocusChanged { focused = it.isFocused }
            .then(
                if (enabled) Modifier.focusRequester(focus).artworkSeekControls(
                    shown = { current.shown().safeFraction() },
                    durationMs = frame.durationMs,
                    onScrub = { current.onScrub?.invoke(it) },
                    onFinish = { current.onFinish() },
                ) else Modifier,
            )
            .then(if (enabled) Modifier.pointerInput(frame.trackKey) {
                awaitEachGesture {
                    val down = awaitFirstDown(pass = PointerEventPass.Initial)
                    down.consume()
                    focus.requestFocus()
                    val transaction = current
                    val padding = 8.dp.toPx().coerceAtMost(size.width / 4f)
                    val travel = (size.width - padding * 2).coerceAtLeast(1f)
                    fun scrub(x: Float) {
                        transaction.onScrub?.invoke(((x - padding) / travel).safeFraction())
                    }
                    var committed = false
                    dragging = true
                    try {
                        scrub(down.position.x)
                        while (true) {
                            val change = awaitPointerEvent(PointerEventPass.Initial).changes
                                .firstOrNull { it.id == down.id } ?: break
                            if (change.isConsumed) break
                            change.consume()
                            scrub(change.position.x)
                            if (!change.pressed) {
                                transaction.onFinish()
                                committed = true
                                break
                            }
                        }
                    } finally {
                        dragging = false
                        if (!committed) transaction.onCancel()
                    }
                }
            } else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxWidth().height(24.dp)) {
            val pad = 8.dp.toPx().coerceAtMost(size.width / 4f)
            val end = size.width - pad
            val y = size.height / 2
            val x = pad + (end - pad) * frame.shown().safeFraction()
            val track = if (engraved) Color(0xFF241C25) else accent.copy(alpha = 0.25f)
            drawLine(track, Offset(pad, y), Offset(end, y), 3.dp.toPx(), StrokeCap.Round)
            if (engraved) {
                for (i in 0..40) {
                    val tickX = pad + (end - pad) * i / 40
                    val tickH = if (i % 5 == 0) 6.dp else 3.dp
                    drawLine(Color.White.copy(alpha = 0.24f), Offset(tickX, y + 3.dp.toPx()),
                        Offset(tickX, y + 3.dp.toPx() + tickH.toPx()), 0.6.dp.toPx())
                }
            }
            drawLine(accent.copy(alpha = if (enabled) 0.9f else 0.55f), Offset(pad, y), Offset(x, y),
                3.dp.toPx(), StrokeCap.Round)
            drawCircle(Color(0xFFE6DCE8), if (dragging) 5.5.dp.toPx() else 4.dp.toPx(), Offset(x, y))
            if (focused) drawCircle(accent, 8.dp.toPx(), Offset(x, y), style = Stroke(1.5.dp.toPx()))
        }
        if (engraved && dragging) {
            Text(
                formatTime((frame.durationMs * frame.shown().safeFraction()).toLong()),
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.align(Alignment.TopCenter).offset(y = -12.dp)
                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(5.dp))
                    .padding(horizontal = 5.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
internal fun PlayerArtworkProgress(frame: PlayerArtworkFrame) {
    val duration = frame.durationMs.coerceAtLeast(0)
    val elapsed = (duration * frame.shown().safeFraction()).toLong()
    val showTotal by PlayerSettings.showTotalDuration.collectAsStateWithLifecycle()
    val color = frame.accent.takeUnless { it == Color.Unspecified } ?: MaterialTheme.colorScheme.onSurface
    Column(Modifier.fillMaxWidth()) {
        PlayerArtworkSeekTrack(frame, Modifier.fillMaxWidth().height(32.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatTime(elapsed), style = MaterialTheme.typography.labelMedium, color = color)
            Text(when {
                duration == 0L -> "–:–"
                showTotal -> formatTime(duration)
                else -> "-" + formatTime(duration - elapsed)
            }, style = MaterialTheme.typography.labelMedium, color = color)
        }
    }
}
