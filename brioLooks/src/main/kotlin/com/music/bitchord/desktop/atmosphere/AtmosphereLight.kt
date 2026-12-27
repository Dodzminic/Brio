package com.music.bitchord.desktop.atmosphere

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BlendMode
import android.graphics.LinearGradient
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
import kotlin.math.min
import org.jetbrains.skia.Canvas

/**
 * The lights on Android: the very same texts as on the PC from Android 13 on. Before that Android cannot read them, and
 * three soft discs of the same colors, which the same measured sound lifts, stand in.
 */
internal class AtmosphereLight : AutoCloseable {
    private val modern = if (Build.VERSION.SDK_INT >= 33) Modern() else null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val screen = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
    private val lines = FloatArray(BARS * 4)

    fun draw(canvas: Canvas, width: Float, height: Float, scene: AtmosphereScene, sound: AtmosphereSound, frame: LightFrame, plain: Boolean = false) {
        if (width < 1 || height < 1) return
        if (Build.VERSION.SDK_INT >= 33 && modern != null && canvas.isHardwareAccelerated) modern.draw(canvas, width, height, scene, sound, frame, plain) else discs(canvas, width, height, scene, sound, frame)
        scene.lights[Light.FREQUENCY]?.let { bars(canvas, width, height, scene, sound, frame, it) }
    }

    private fun discs(canvas: Canvas, w: Float, h: Float, scene: AtmosphereScene, sound: AtmosphereSound, frame: LightFrame) {
        canvas.drawColor(0xFF070706.toInt())
        val strength = (frame.strength * scene.intensity.coerceAtLeast(0.3f) * (1f + sound.energy)).coerceIn(0f, 1.6f)
        for (i in 0..2) {
            val cx = w * frame.x + (i - 1) * w * 0.22f; val cy = h * frame.y + (i % 2) * h * 0.12f
            val color = ink(frame, i * 3, 0.4f * strength)
            paint.shader = RadialGradient(cx, cy, max(w, h) * (0.5f + 0.1f * sound.bass * scene.bass), color, color and 0xFFFFFF, Shader.TileMode.CLAMP)
            paint.xfermode = screen
            canvas.drawRect(0f, 0f, w, h, paint)
        }
        paint.reset()
    }

    /** Fine lines standing on the lower edge, one height for each stretch of the measured spectrum. As on the PC, line for line. */
    private fun bars(canvas: Canvas, w: Float, h: Float, scene: AtmosphereScene, sound: AtmosphereSound, frame: LightFrame, amount: Float) {
        val inset = w * 0.09f
        val step = (w - inset * 2) / (BARS - 1)
        val foot = h * 0.945f
        val tall = h * 0.20f
        for (i in 0 until BARS) {
            val at = i.toFloat() / (BARS - 1) * (AtmosphereSound.BANDS - 1)
            val low = at.toInt().coerceAtMost(AtmosphereSound.BANDS - 2)
            val part = smooth(at - low)
            val level = sound.bands[low] * (1 - part) + sound.bands[low + 1] * part
            val tilt = 1f + (scene.response - 0.5f) * 1.2f * (i.toFloat() / BARS - 0.5f) * 2f
            val shoulder = smooth(min(i, BARS - 1 - i) / 14f)
            val x = inset + (if (scene.reversed) BARS - 1 - i else i) * step
            lines[i * 4] = x; lines[i * 4 + 1] = foot
            lines[i * 4 + 2] = x; lines[i * 4 + 3] = foot - 1f - tall * (level * tilt).coerceIn(0f, 1.2f) * shoulder
        }
        val drive = (amount * frame.strength * (0.5f + scene.intensity) * (0.5f + scene.brightness)).coerceIn(0f, 1f)
        paint.reset()
        paint.isAntiAlias = true
        paint.shader = LinearGradient(0f, foot, 0f, foot - tall, intArrayOf(ink(frame, 0, 0.10f * drive), ink(frame, 0, 0.75f * drive), ink(frame, 3, 0.95f * drive)), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
        paint.strokeCap = Paint.Cap.ROUND
        paint.xfermode = screen
        paint.strokeWidth = step * (0.9f + scene.glow)
        paint.alpha = 34
        canvas.drawLines(lines, paint)
        paint.strokeWidth = (step * 0.26f).coerceIn(1.2f, 4f)
        paint.alpha = 255
        canvas.drawLines(lines, paint)
        paint.reset()
    }

    override fun close() { if (Build.VERSION.SDK_INT >= 33) modern?.close() }

    @RequiresApi(33)
    private class Modern {
        private val shaders = HashMap<String, RuntimeShader>()
        private val paint = Paint()
        // The wide soft lights are drawn a quarter of the size each way and spread, as on the PC.
        private val small = RenderNode("light").apply { setUseCompositingLayer(true, null); clipToBounds = true }
        private val grain = BitmapShader(grain(), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)

        fun draw(canvas: Canvas, w: Float, h: Float, scene: AtmosphereScene, sound: AtmosphereSound, frame: LightFrame, plain: Boolean) {
            val scale = if (plain) 6f else 4f
            val sw = ceil(w / scale).toInt() + 1; val sh = ceil(h / scale).toInt() + 1
            small.setPosition(0, 0, sw, sh)
            val on = small.beginRecording(sw, sh)
            try {
                fill(on, LightTexts.GROUND, sw.toFloat(), sh.toFloat(), scene, sound, frame, 1f, BlendMode.SRC)
                SOFT.forEach { (light, code) -> scene.lights[light]?.let { fill(on, code, sw.toFloat(), sh.toFloat(), scene, sound, frame, it, BlendMode.SCREEN) } }
            } finally { small.endRecording() }
            canvas.save(); canvas.scale(scale, scale); canvas.drawRenderNode(small); canvas.restore()
            scene.lights[Light.STARDUST]?.let { fill(canvas, LightTexts.STARDUST, w, h, scene, sound, frame, it, BlendMode.SCREEN) }
            scene.lights[Light.PRISM]?.let { fill(canvas, LightTexts.PRISM_LINE, w, h, scene, sound, frame, it, BlendMode.SCREEN) }
            paint.reset(); paint.shader = grain; paint.blendMode = BlendMode.OVERLAY; paint.alpha = (10 + 74 * scene.grain).toInt()
            canvas.drawRect(0f, 0f, w, h, paint)
            paint.reset()
        }

        private fun fill(canvas: Canvas, code: String, w: Float, h: Float, scene: AtmosphereScene, sound: AtmosphereSound, frame: LightFrame, amount: Float, mode: BlendMode) {
            val shader = shaders.getOrPut(code) { RuntimeShader(LightTexts.HEAD + code) }
            shader.setFloatUniform("size", w, h)
            shader.setFloatUniform("t", frame.time)
            shader.setFloatUniform("way", if (scene.reversed) -1f else 1f)
            shader.setFloatUniform("amount", amount * frame.strength * (0.35f + scene.intensity) * (0.4f + 1.1f * scene.brightness))
            shader.setFloatUniform("lows", sound.bass * scene.bass * 1.4f)
            shader.setFloatUniform("highs", sound.high)
            shader.setFloatUniform("energy", sound.energy)
            shader.setFloatUniform("spread", 0.35f + 1.3f * scene.glow)
            shader.setFloatUniform("edge", 0.25f + 1.75f * scene.edge)
            shader.setFloatUniform("dark", scene.darkness)
            shader.setFloatUniform("at", frame.x * w, frame.y * h, max(0.12f, frame.span) * h)
            shader.setFloatUniform("a", frame.colors[0], frame.colors[1], frame.colors[2])
            shader.setFloatUniform("b", frame.colors[3], frame.colors[4], frame.colors[5])
            shader.setFloatUniform("c", frame.colors[6], frame.colors[7], frame.colors[8])
            shader.setFloatUniform("age", sound.waveAge[0], sound.waveAge[1], sound.waveAge[2], sound.waveAge[3])
            shader.setFloatUniform("force", sound.waveForce[0], sound.waveForce[1], sound.waveForce[2], sound.waveForce[3])
            paint.reset(); paint.shader = shader; paint.blendMode = mode
            canvas.drawRect(0f, 0f, w, h, paint)
        }

        fun close() = small.discardDisplayList()
    }

    private companion object {
        const val BARS = 112
        const val GRAIN = 256
        val SOFT = listOf(
            Light.SOLSTICE to LightTexts.SOLSTICE, Light.AURA to LightTexts.AURA, Light.AURORA to LightTexts.AURORA,
            Light.REFRACTION to LightTexts.REFRACTION, Light.PULSE to LightTexts.PULSE, Light.PRISM to LightTexts.PRISM,
        )

        fun ink(frame: LightFrame, at: Int, alpha: Float): Int {
            fun part(i: Int) = ((0.45f + 0.55f * frame.colors[i]) * 255).toInt().coerceIn(0, 255)
            return ((alpha * 255).toInt().coerceIn(0, 255) shl 24) or (part(at) shl 16) or (part(at + 1) shl 8) or part(at + 2)
        }

        /** Grey sand around the middle grey, which Overlay leaves alone. The same every time, and the same as the PC's. */
        fun grain(): Bitmap {
            val random = java.util.Random(7)
            val pixels = IntArray(GRAIN * GRAIN) { val v = (128 + random.nextGaussian() * 34).toInt().coerceIn(0, 255); (0xFF shl 24) or (v shl 16) or (v shl 8) or v }
            return Bitmap.createBitmap(pixels, GRAIN, GRAIN, Bitmap.Config.ARGB_8888)
        }
    }
}
