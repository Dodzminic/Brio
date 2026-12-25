package com.music.bitchord.desktop

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import com.music.bitchord.ui.components.LocalMotionPace
import com.music.bitchord.ui.components.pacedFrame
import com.music.bitchord.ui.rememberIsForeground
import kotlinx.coroutines.delay

/** The boombox's drivers where the bass has them, and whatever the listener put in front. The canvas is the whole machine's. */
@Composable
internal fun SignatureSpeakers(stage: SignatureStage, settings: MachineSettings, playing: Boolean, plain: Boolean, reduced: Boolean, modifier: Modifier) {
    var left by remember { mutableFloatStateOf(0f) }
    var right by remember { mutableFloatStateOf(0f) }
    val excursion by rememberUpdatedState(settings.excursion)
    val listening = playing && settings.cones && settings.excursion > 0 && !reduced && rememberIsForeground()
    DisposableEffect(listening) {
        if (listening) DesktopBassMeter.acquire()
        onDispose { if (listening) DesktopBassMeter.release() }
    }
    val pace = LocalMotionPace.current.machineNanos
    // Runs on after the music stops until both cones are back at rest.
    LaunchedEffect(listening, plain, pace) {
        var last = 0L
        fun step(now: Long): Boolean {
            val dt = if (last == 0L) 1.0 / 60 else (now - last) / 1e9
            last = now
            val clock = System.nanoTime()
            left = ConeMotion.follow(left, if (listening) ConeMotion.target(DesktopBassMeter.left(clock), excursion) else 0f, dt)
            right = ConeMotion.follow(right, if (listening) ConeMotion.target(DesktopBassMeter.right(clock), excursion) else 0f, dt)
            return listening || left > 0f || right > 0f
        }
        do {
            val moving = if (plain) {
                delay(50)
                step(System.nanoTime())
            } else {
                pacedFrame(pace, ::step)
            }
        } while (moving)
    }
    Canvas(modifier) {
        val set = stage.pictures.value ?: return@Canvas
        val cm = size.width / stage.machine.viewWidth
        for ((side, out) in listOf("l" to left, "r" to right)) {
            val at = out * (SignatureBoombox.CONES - 1)
            val index = at.toInt().coerceAtMost(SignatureBoombox.CONES - 1)
            val part = at - index
            cutout(set["cone_$side${if (plain && part > 0.5f) index + 1 else index}"], cm)
            if (!plain && part > 0.01f) cutout(set["cone_$side${index + 1}"], cm, alpha = part)
            settings.grille.part?.let {
                val grille = set["${it}_$side"]
                if (!plain) cutout(grille, cm, origin = Offset(-0.22f, -0.42f), alpha = 0.4f, filter = shade)
                cutout(grille, cm)
            }
        }
    }
}
