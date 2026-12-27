package com.music.bitchord.desktop.atmosphere

import android.graphics.BlendMode
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RenderNode
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.pow
import org.jetbrains.skia.Canvas

/** Scenes are only shown here, never changed. */
internal object Atmosphere { val scene = kotlinx.coroutines.flow.MutableStateFlow(AtmosphereScene()); fun change(to: (AtmosphereScene) -> AtmosphereScene) = Unit }

/**
 * The lights on Android: the very same texts as on the desktop from Android 13 on, three soft discs of the same colors
 * before that. There is no sound in the trial, so nothing here answers to music: the light only flows.
 */
internal class OnLight : AutoCloseable {
    private val modern = if (Build.VERSION.SDK_INT >= 33) Modern() else null
    private val paint = Paint()
    val same get() = modern != null

    fun draw(canvas: Canvas, w: Float, h: Float, scene: AtmosphereScene, seconds: Float, x: Float, y: Float, span: Float) {
        if (w < 1 || h < 1) return
        if (Build.VERSION.SDK_INT >= 33 && modern != null && canvas.isHardwareAccelerated) modern.draw(canvas, w, h, scene, seconds, x, y, span)
        else plain(canvas, w, h, scene, x, y)
    }

    private fun plain(canvas: Canvas, w: Float, h: Float, scene: AtmosphereScene, x: Float, y: Float) {
        canvas.drawColor(0xFF070706.toInt())
        scene.palette.forEachIndexed { i, color ->
            val cx = w * x + (i - 1) * w * 0.22f; val cy = h * y + (i % 2) * h * 0.12f; val r = max(w, h) * 0.55f
            paint.shader = RadialGradient(cx, cy, r, (color and 0xFFFFFF) or ((0x66 * scene.intensity.coerceAtLeast(0.3f)).toInt() shl 24), color and 0xFFFFFF, Shader.TileMode.CLAMP)
            paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
            canvas.drawRect(0f, 0f, w, h, paint)
        }
        paint.reset()
    }

    override fun close() { if (Build.VERSION.SDK_INT >= 33) modern?.close() }

    @RequiresApi(33)
    private class Modern {
        private val shaders = HashMap<String, RuntimeShader>()
        private val paint = Paint()
        // The wide soft lights are drawn a quarter of the size each way and spread, as on the desktop.
        private val small = RenderNode("light").apply { setUseCompositingLayer(true, null); clipToBounds = true }
        private val colors = FloatArray(9)

        fun draw(canvas: Canvas, w: Float, h: Float, scene: AtmosphereScene, seconds: Float, x: Float, y: Float, span: Float) {
            scene.palette.take(3).forEachIndexed { i, color -> lightOf(color, i * 3) }
            val sw = ceil(w / 4).toInt() + 1; val sh = ceil(h / 4).toInt() + 1
            small.setPosition(0, 0, sw, sh)
            val on = small.beginRecording(sw, sh)
            try {
                fill(on, LightTexts.GROUND, sw.toFloat(), sh.toFloat(), scene, seconds, 1f, BlendMode.SRC, x, y, span)
                SOFT.forEach { (light, code) -> scene.lights[light]?.let { fill(on, code, sw.toFloat(), sh.toFloat(), scene, seconds, it, BlendMode.SCREEN, x, y, span) } }
            } finally { small.endRecording() }
            canvas.save(); canvas.scale(4f, 4f); canvas.drawRenderNode(small); canvas.restore()
            scene.lights[Light.STARDUST]?.let { fill(canvas, LightTexts.STARDUST, w, h, scene, seconds, it, BlendMode.SCREEN, x, y, span) }
            scene.lights[Light.PRISM]?.let { fill(canvas, LightTexts.PRISM_LINE, w, h, scene, seconds, it, BlendMode.SCREEN, x, y, span) }
        }

        private fun fill(canvas: Canvas, code: String, w: Float, h: Float, scene: AtmosphereScene, seconds: Float, amount: Float, mode: BlendMode, x: Float, y: Float, span: Float) {
            val shader = shaders.getOrPut(code) { RuntimeShader(LightTexts.HEAD + code) }
            shader.setFloatUniform("size", w, h)
            shader.setFloatUniform("t", seconds)
            shader.setFloatUniform("way", if (scene.reversed) -1f else 1f)
            shader.setFloatUniform("amount", amount * (0.35f + scene.intensity) * (0.4f + 1.1f * scene.brightness))
            // Silence, as measured silence would be. Never a made-up level.
            shader.setFloatUniform("lows", 0f); shader.setFloatUniform("highs", 0f); shader.setFloatUniform("energy", 0f)
            shader.setFloatUniform("spread", 0.35f + 1.3f * scene.glow)
            shader.setFloatUniform("edge", 0.25f + 1.75f * scene.edge)
            shader.setFloatUniform("dark", scene.darkness)
            shader.setFloatUniform("at", x * w, y * h, max(0.12f, span) * h)
            shader.setFloatUniform("a", colors[0], colors[1], colors[2]); shader.setFloatUniform("b", colors[3], colors[4], colors[5]); shader.setFloatUniform("c", colors[6], colors[7], colors[8])
            shader.setFloatUniform("age", 3f, 3f, 3f, 3f); shader.setFloatUniform("force", 0f, 0f, 0f, 0f)
            paint.shader = shader; paint.blendMode = mode
            canvas.drawRect(0f, 0f, w, h, paint)
        }

        private fun lightOf(color: Int, at: Int) {
            val r = (color shr 16 and 0xFF) / 255f; val g = (color shr 8 and 0xFF) / 255f; val b = (color and 0xFF) / 255f
            val top = max(r, max(g, b)).coerceAtLeast(0.02f); val lift = (0.42f + 0.58f * top) / top
            colors[at] = (r * lift).pow(1.35f); colors[at + 1] = (g * lift).pow(1.35f); colors[at + 2] = (b * lift).pow(1.35f)
        }

        fun close() = small.discardDisplayList()
    }

    private companion object {
        val SOFT = listOf(
            Light.SOLSTICE to LightTexts.SOLSTICE, Light.AURA to LightTexts.AURA, Light.AURORA to LightTexts.AURORA,
            Light.REFRACTION to LightTexts.REFRACTION, Light.PULSE to LightTexts.PULSE, Light.PRISM to LightTexts.PRISM,
        )
    }
}
