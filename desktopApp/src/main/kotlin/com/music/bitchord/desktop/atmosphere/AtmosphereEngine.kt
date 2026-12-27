package com.music.bitchord.desktop.atmosphere

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import com.music.bitchord.desktop.DesktopSpectrum
import com.music.bitchord.ui.components.pacedFrame
import com.music.bitchord.ui.components.pacedRun
import kotlin.math.exp
import kotlin.math.max

/** The clock behind one Atmosphere: it runs with the music, comes to rest with it, and then asks for no frames at all. */
@Stable
internal class AtmosphereEngine : AutoCloseable {
    val sound = AtmosphereSound()
    private val light = AtmosphereLight()
    private val frame = LightFrame()
    private val heard = FloatArray(AtmosphereSound.BANDS)
    private var flow = 0f
    private var say = 1f
    private var pace = 1f

    /** Changes with every frame. Read it only while drawing. */
    var tick by mutableLongStateOf(0L)
        private set
    private var painted by mutableLongStateOf(0L)

    /** Runs until the music has stopped and everything has settled. */
    suspend fun run(period: Long, playing: Boolean, scene: () -> AtmosphereScene, singing: () -> Boolean) {
        var last = 0L
        do {
            val going = pacedFrame(period) { now ->
                val dt = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(0.1f)
                last = now
                val on = scene()
                sound.advance(heard.takeIf { playing && DesktopSpectrum.read(it) }, dt, on)
                flow += ((if (playing) 1f else 0f) - flow) * (1 - exp(-dt / 0.45f))
                val wanted = if (on.director) AtmosphereDirector.of(sound.mood, singing()) else AtmosphereDirector.Say(0.9f, 1f)
                val ease = 1 - exp(-dt / 1.6f)
                say += (wanted.light - say) * ease
                pace += (wanted.pace - pace) * ease
                frame.time += dt * flow * pace * (0.12f + 2.1f * on.speed) * (if (on.calm) 0.4f else 1f) * (if (on.midnight) 0.6f else 1f)
                tick = now
                playing || sound.moving || flow > 0.01f
            }
        } while (going)
    }

    /** From the colors there are to [colors], over [millis]. */
    suspend fun paint(colors: List<Int>, millis: Int, period: Long) {
        val to = FloatArray(9).also { colors.take(3).forEachIndexed { index, color -> AtmosphereLight.lightOf(color, it, index * 3) } }
        val from = frame.colors.copyOf()
        if (millis == 0 || painted == 0L) { to.copyInto(frame.colors); painted++; return }
        pacedRun(millis, period) { t ->
            val part = smooth(t)
            for (i in to.indices) frame.colors[i] = from[i] + (to[i] - from[i]) * part
            painted++
        }
    }

    fun DrawScope.draw(scene: AtmosphereScene, x: Float, y: Float, span: Float, plain: Boolean) {
        tick; painted
        frame.x = x; frame.y = y; frame.span = max(0.05f, span)
        // Behind words alone the light steps back: they are what is looked at.
        frame.strength = say * (if (scene.midnight) 0.45f else 1f) * (if (scene.center == Centerpiece.LYRICS) 0.6f else 1f)
        drawIntoCanvas { light.draw(it.nativeCanvas, size.width, size.height, scene, sound, frame, plain) }
    }

    override fun close() = light.close()
}

/** What is really drawn: the scene, held back where the listener or the PC asks for less. */
internal fun AtmosphereScene.held(plain: Boolean): AtmosphereScene {
    val fewer = if (plain && lights.size > 2) lights.entries.take(2).associate { it.key to it.value } else lights
    return if (calm) copy(lights = fewer - Light.PULSE, bass = bass * 0.3f, beat = 0f, smoothness = max(smoothness, 0.8f)) else if (fewer === lights) this else copy(lights = fewer)
}

/** The time between frames, given the profile's own [pace]: slow light needs thirty a second, quick light sixty. */
internal fun AtmosphereScene.period(pace: Long, words: Boolean): Long {
    // In whole beats of [pace]: words, reels and light must share their frames, or each has the window drawn for itself.
    fun atLeast(nanos: Long) = if (pace <= 0L) nanos else (nanos + pace - 1) / pace * pace
    val thirty = atLeast(33_333_333L)
    val quick = words || Light.FREQUENCY in lights || Light.PULSE in lights || Light.STARDUST in lights
    return when (frames) { 30 -> thirty; 60 -> atLeast(16_666_667L); else -> if (quick) pace else thirty }
}
