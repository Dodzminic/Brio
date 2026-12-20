package com.music.bitchord.desktop

import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow

/** The steps every machine goes through to change a track, in order. */
internal enum class MechanicalStage { DISENGAGE, OPEN, REMOVE, INSERT, CLOSE, ENGAGE, IDLE }

internal enum class TransitionDirection { FORWARD, BACKWARD }

/** Where each stage begins as a fraction of the change, from the master prompt's 2-second timeline. */
internal object MechanicalTiming {
    const val AUTHENTIC_MS = 2_000
    private val starts = listOf(
        0f to MechanicalStage.DISENGAGE,
        0.10f to MechanicalStage.OPEN,
        0.25f to MechanicalStage.REMOVE,
        0.425f to MechanicalStage.INSERT,
        0.60f to MechanicalStage.CLOSE,
        0.80f to MechanicalStage.ENGAGE,
    )

    fun stageAt(progress: Float): MechanicalStage =
        if (progress >= 1f) MechanicalStage.IDLE else starts.last { progress >= it.first }.second

    /** How far through [stage] the change is, 0..1; 0 before it and 1 after it. */
    fun within(progress: Float, stage: MechanicalStage): Float {
        val index = starts.indexOfFirst { it.second == stage }
        if (index < 0) return if (progress >= 1f) 1f else 0f
        val start = starts[index].first
        val end = starts.getOrNull(index + 1)?.first ?: 1f
        return ((progress - start) / (end - start)).coerceIn(0f, 1f)
    }

    /** A closed turntable cover during a record change: up over the first 20 %, back down over the last 20 %. */
    fun coverOpenness(progress: Float): Float {
        if (progress >= 1f) return 0f
        fun ease(from: Float, to: Float) = FastOutSlowInEasing.transform(((progress - from) / (to - from)).coerceIn(0f, 1f))
        return ease(0f, 0.20f) * (1f - ease(0.80f, 1f))
    }

    /** Forward when the new track was the old one's next, backward when it was its previous. */
    fun directionOf(newKey: String, oldPrevious: String?, oldNext: String?): TransitionDirection =
        if (newKey == oldPrevious && newKey != oldNext) TransitionDirection.BACKWARD else TransitionDirection.FORWARD
}

/**
 * One machine's track-change clock, read by every moving part so the door, the tape and the
 * display stay in step. It only animates the picture: the engine has already started the new track,
 * and nothing here waits on or delays the audio. A newer change cancels the one in progress.
 */
@Stable
internal class MechanicalTransition {
    val progress = Animatable(1f)
    var direction by mutableStateOf(TransitionDirection.FORWARD)
        private set
    private val _events = MutableSharedFlow<MechanicalStage>(extraBufferCapacity = 8)

    /** Each stage as it begins, once, for sounds and anything else that marks a moment. */
    val events: SharedFlow<MechanicalStage> = _events

    val stage: MechanicalStage get() = MechanicalTiming.stageAt(progress.value)

    suspend fun run(direction: TransitionDirection, durationMs: Int) {
        this.direction = direction
        if (durationMs <= 0) {
            progress.snapTo(1f)
            return
        }
        progress.snapTo(0f)
        var last: MechanicalStage? = null
        progress.animateTo(1f, tween(durationMs, easing = LinearEasing)) {
            val now = MechanicalTiming.stageAt(value)
            if (now != last) {
                last = now
                _events.tryEmit(now)
            }
        }
    }
}

/**
 * A clock that plays a change whenever [trackKey] changes. The first track shows as loaded; with
 * reduced motion the change is instant.
 */
@Composable
internal fun rememberMechanicalTransition(
    trackKey: String,
    previousKey: String?,
    nextKey: String?,
    reduced: Boolean,
    durationMs: Int = MechanicalTiming.AUTHENTIC_MS,
): MechanicalTransition {
    val transition = remember { MechanicalTransition() }
    val neighbours = remember { arrayOf<String?>(null, null, null) }
    LaunchedEffect(trackKey) {
        val (oldKey, oldPrevious, oldNext) = neighbours
        neighbours[0] = trackKey
        neighbours[1] = previousKey
        neighbours[2] = nextKey
        if (oldKey == null || oldKey == trackKey) return@LaunchedEffect
        transition.run(
            MechanicalTiming.directionOf(trackKey, oldPrevious, oldNext),
            if (reduced) 0 else durationMs,
        )
    }
    // The neighbours move while a track plays (queue edits), so keep them current between changes;
    // on the frame the track changes, the effect above still needs the old ones.
    if (neighbours[0] == trackKey) {
        neighbours[1] = previousKey
        neighbours[2] = nextKey
    }
    return transition
}

/**
 * Maps clock time onto an exchange's own progress through (time, progress) pairs, so each machine's
 * existing exchange can spend Hardware Mode's 2 s on the master prompt's stage timings.
 */
internal class KeyframeEasing(private vararg val points: Float) : Easing {
    override fun transform(fraction: Float): Float {
        var i = 0
        while (i + 3 < points.size && fraction > points[i + 2]) i += 2
        val t0 = points[i]; val v0 = points[i + 1]; val t1 = points[i + 2]; val v1 = points[i + 3]
        return if (t1 <= t0) v1 else v0 + (v1 - v0) * ((fraction - t0) / (t1 - t0)).coerceIn(0f, 1f)
    }
}
