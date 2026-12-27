package com.music.bitchord.desktop

import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import kotlinx.coroutines.flow.MutableSharedFlow

internal data class ReelRestart(val trackKey: String, val positionMs: Long)
internal val reelRestarts = MutableSharedFlow<ReelRestart>(extraBufferCapacity = 1)

/** Wheel positions are relative to their fixed mounting centre. */
internal data class ReelMountPose(
    val lift: Float = 0f,
    val tilt: Float = 0f,
    val scale: Float = 1f,
    val opacity: Float = 1f,
) {
    fun toward(other: ReelMountPose, fraction: Float): ReelMountPose {
        fun mix(a: Float, b: Float) = a + (b - a) * fraction
        return ReelMountPose(mix(lift, other.lift), mix(tilt, other.tilt),
            mix(scale, other.scale), mix(opacity, other.opacity))
    }
}

internal object DesktopReelExchange {
    const val DURATION_MS = 1600
    const val TRANSFER_END = 400f / DURATION_MS
    const val DISENGAGE_END = 600f / DURATION_MS
    const val EMPTY_START = 850f / DURATION_MS
    const val MOUNT_START = 950f / DURATION_MS
    const val THREAD_START = 1250f / DURATION_MS
    const val SEATED_AT = 1f

    /** Hardware Mode runs the same exchange over 2 s. */
    const val HARDWARE_MS = 2_000

    /**
     * The master prompt's reel sequence over 2 s: reels coast to a stop (0–300 ms), transport releases
     * and the tape leaves the path while the locks turn free (300–500), old reels lift off (500–850),
     * empty spindles (850–1000), new reels mount (1000–1350), tape threads, locks turn shut and the
     * transport engages (1350–2000).
     */
    val hardwareEasing: Easing = KeyframeEasing(
        0f, 0f, 0.15f, TRANSFER_END, 0.25f, DISENGAGE_END, 0.425f, EMPTY_START,
        0.50f, MOUNT_START, 0.675f, THREAD_START, 1f, 1f,
    )

    /** 0 locked, 1 turned free: the hub locks open before the old reels lift and close once the new ones seat. */
    fun lockTurn(t: Float): Float {
        if (t >= 1f) return 0f
        return ease(t, TRANSFER_END, DISENGAGE_END) * (1f - ease(t, THREAD_START, THREAD_START + 0.1f))
    }
    private val seated = ReelMountPose()

    fun outgoing(t: Float, reverse: Boolean = false, interrupted: ReelMountPose? = null): ReelMountPose {
        if (t <= DISENGAGE_END) return interrupted ?: seated
        val start = interrupted ?: seated
        val lifted = ReelMountPose(lift = if (reverse) 1.7f else -1.15f, tilt = -15f, scale = 1.03f, opacity = 0f)
        return start.toward(lifted, ease(t, DISENGAGE_END, EMPTY_START))
            .copy(opacity = start.opacity * (1 - ease(t, 0.48f, EMPTY_START)))
    }

    fun incoming(t: Float, reverse: Boolean = false): ReelMountPose {
        if (t < MOUNT_START) return seated.copy(opacity = 0f)
        val raised = ReelMountPose(lift = if (reverse) -1.15f else 1.7f, tilt = -15f, scale = 1.03f, opacity = 0f)
        val mounted = ReelMountPose(lift = 0f, tilt = -2f, scale = 1.005f)
        if (t < THREAD_START) return raised.toward(mounted, ease(t, MOUNT_START, THREAD_START))
            .copy(opacity = ease(t, MOUNT_START, MOUNT_START + 0.075f))
        return mounted.toward(seated, ease(t, THREAD_START, 0.86f))
    }

    fun transfer(t: Float, start: Float, reverse: Boolean): Float {
        val destination = if (reverse) 0.01f else 0.99f
        return start + (destination - start) * ease(t, 0f, TRANSFER_END)
    }

    /** A continuous, capped burst of winding, with faster angular speed on the smaller pack. */
    fun winding(t: Float, start: Float, reverse: Boolean, durationMs: Long, tape: DesktopTapeSimulation,
        coastDistance: Double = 12000.0): TapeRotation {
        val end = transfer(t, start, reverse)
        // Compress even long tracks into a readable number of visual revolutions.
        val seconds = durationMs.coerceIn(1L, 5_500L)
        val transfer = tape.rotationDelta(start, end, seconds)
        val coast = ease(t, TRANSFER_END, EMPTY_START) * if (reverse) -1f else 1f
        val radii = tape.radii(end, seconds)
        return TapeRotation(transfer.supply + coast * coastDistance / radii.supply,
            transfer.takeUp + coast * coastDistance / radii.takeUp)
    }

    fun outgoingThread(t: Float): Float = 1f - ease(t, TRANSFER_END, DISENGAGE_END)
    fun incomingThread(t: Float): Float = ease(t, THREAD_START, SEATED_AT)
    fun canSeek(t: Float, reduced: Boolean) = t >= if (reduced) 1f else SEATED_AT

    private fun ease(t: Float, from: Float, to: Float) =
        FastOutSlowInEasing.transform(((t - from) / (to - from)).coerceIn(0f, 1f))
}
