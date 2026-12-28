package com.music.bitchord.ui.components

import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import com.music.bitchord.locked
import com.music.bitchord.nanoTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.yield
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * How often things that move on their own are drawn again. Every frame of anything redraws its whole
 * window, so on a 165 Hz screen a small icon alone costs 165 windows a second.
 *
 * All loops of one pace wake on the same beat, and the decorative beat is a multiple of the machine
 * one, so several of them moving together share their frames. The default, every frame, is for hosts
 * that set nothing.
 */
@Immutable
data class MotionPace(
    /** Between frames of real movement: reels, records, needles, the words of a lyric. 0 is every frame. */
    val machineNanos: Long = 0L,
    /** Between frames of decoration: a passing light, a drifting backdrop. 0 is every frame. */
    val decorNanos: Long = 0L,
    /** A backdrop that would drift for ever comes to rest after this long. 0 lets it go on. */
    val decorRestMs: Long = 0L,
) {
    companion object {
        /** About [machineFps] and half of it on a [refreshHz] screen, always in whole screen frames. */
        fun of(refreshHz: Int, machineFps: Int, decorRestMs: Long = 0L): MotionPace {
            val hz = if (refreshHz in 24..1000) refreshHz else 60
            val frame = 1_000_000_000L / hz
            val every = max(1, (hz.toFloat() / machineFps).roundToInt())
            // One screen frame needs no waiting: the frame clock itself is the beat.
            return MotionPace(if (every == 1) 0L else every * frame, every * 2 * frame, decorRestMs)
        }
    }
}

val LocalMotionPace = staticCompositionLocalOf { MotionPace() }

/**
 * Runs [onFrame] in the next frame on [periodNanos]' beat, or simply in the next frame when that is 0.
 * What moves is to be written inside it: written after, it asks for a second frame.
 */
suspend fun <R> pacedFrame(periodNanos: Long, onFrame: (Long) -> R): R {
    if (countScreenFrames && periodNanos > 0L) return countedFrame(periodNanos, onFrame)
    awaitBeat(periodNanos)
    return withFrameNanos(onFrame)
}

/**
 * Set once at the start where the screen changes its own speed, as phones and tablets do: a timer set to one speed falls
 * in and out of step with another, and what turns evenly is seen to stumble. There frames are counted as they come, which
 * costs nothing, since a frame nobody draws in is not drawn.
 */
var countScreenFrames = false
private var drawnFrame = 0L

private suspend fun <R> countedFrame(periodNanos: Long, onFrame: (Long) -> R): R {
    val last = drawnFrame
    while (true) {
        val drawn = withFrameNanos { now -> if (frameIsDue(last, now, periodNanos)) { drawnFrame = now; Result.success(onFrame(now)) } else null }
        if (drawn != null) return drawn.getOrThrow()
    }
}

/** Every frame at 60 and 90 Hz, every second one at 120 and 144 for a period of a sixtieth. */
internal fun frameIsDue(last: Long, now: Long, periodNanos: Long): Boolean = now - last !in 0 until periodNanos - 7_400_000L

/**
 * Waits for the next beat of [periodNanos]. Everything due on one beat waits on one timer and wakes
 * together: woken a moment apart, each would have the window drawn for itself.
 */
suspend fun awaitBeat(periodNanos: Long) {
    if (periodNanos <= 0L) return
    val due = beatAfter(nanoTime(), periodNanos)
    locked(beats) { beats.getOrPut(due) {
        beatScope.async {
            // Rounded up, so whoever wakes is past this beat and next asks for the one after it.
            delay(((due - nanoTime() + 999_999L) / 1_000_000L).coerceAtLeast(0L))
            locked(beats) { beats.remove(due) }
            Unit
        }
    } }.await()
    // Lets everything else due on this beat wake before the first of them has the window drawn.
    yield()
}

private val beats = HashMap<Long, Deferred<Unit>>()
private val beatScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

/** The first multiple of [periodNanos] after [now]. */
internal fun beatAfter(now: Long, periodNanos: Long): Long = (now.floorDiv(periodNanos) + 1) * periodNanos

/** Runs [onFraction] from just above 0 to 1 over [millis], on [periodNanos]' beat. */
suspend fun pacedRun(millis: Int, periodNanos: Long, easing: Easing = LinearEasing, onFraction: (Float) -> Unit) {
    val start = withFrameNanos { it }
    do {
        val passed = pacedFrame(periodNanos) { now ->
            ((now - start) / 1_000_000f / millis).coerceIn(0f, 1f).also { onFraction(easing.transform(it)) }
        }
    } while (passed < 1f)
}

/** 0 to 1 over [periodMs], again and again at the machines' pace; it stands where it is while not [moving]. Read it only while drawing. */
@Composable
fun rememberPacedLoop(periodMs: Int, moving: Boolean = true): State<Float> {
    val phase = remember { mutableFloatStateOf(0f) }
    val pace = LocalMotionPace.current.machineNanos
    LaunchedEffect(periodMs, pace, moving) {
        while (moving) {
            val from = phase.floatValue
            pacedRun(periodMs, pace) { phase.floatValue = (from + it) % 1f }
        }
    }
    return phase
}
