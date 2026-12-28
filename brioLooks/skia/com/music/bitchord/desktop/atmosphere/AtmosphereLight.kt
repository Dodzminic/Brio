package com.music.bitchord.desktop.atmosphere

import com.music.bitchord.Dice
import org.jetbrains.skia.BlendMode
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.GradientStyle
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Matrix33
import org.jetbrains.skia.Paint
import org.jetbrains.skia.PaintStrokeCap
import org.jetbrains.skia.Rect
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Shader
import kotlin.math.max
import kotlin.math.min


/**
 * The lights, drawn by the graphics card. The wide soft ones are drawn a quarter of the size each way
 * and spread, which nobody can see and costs a sixteenth; the fine ones are drawn sharp.
 */
internal class AtmosphereLight : AutoCloseable {
    private val shaders = HashMap<String, RuntimeShaderBuilder>()
    private val paint = Paint()
    private val soft = Paint()
    private var softScale = 0f
    private val lines = FloatArray(BARS * 4)
    private val grains = grain()
    private var grainShader: Shader? = null

    fun draw(canvas: Canvas, width: Float, height: Float, scene: AtmosphereScene, sound: AtmosphereSound, frame: LightFrame, plain: Boolean = false) {
        if (width < 1 || height < 1) return
        val scale = if (plain) 6f else 4f
        if (softScale != scale) {
            soft.imageFilter = ImageFilter.makeMatrixTransform(Matrix33.makeScale(scale), SamplingMode.LINEAR, null)
            softScale = scale
        }
        val w = kotlin.math.ceil(width / scale) + 1; val h = kotlin.math.ceil(height / scale) + 1
        canvas.saveLayer(Rect.makeWH(w, h), soft)
        fill(canvas, LightTexts.GROUND, w, h, scene, sound, frame, 1f, BlendMode.SRC)
        SOFT.forEach { (light, code) -> scene.lights[light]?.let { fill(canvas, code, w, h, scene, sound, frame, it, BlendMode.SCREEN) } }
        canvas.restore()
        scene.lights[Light.FREQUENCY]?.let { bars(canvas, width, height, scene, sound, frame, it) }
        scene.lights[Light.STARDUST]?.let { fill(canvas, LightTexts.STARDUST, width, height, scene, sound, frame, it, BlendMode.SCREEN) }
        scene.lights[Light.PRISM]?.let { fill(canvas, LightTexts.PRISM_LINE, width, height, scene, sound, frame, it, BlendMode.SCREEN) }
        // Dry and still, like paper. A trace of it stays at zero, or the dark would show steps.
        val shader = grainShader ?: grains.makeShader(FilterTileMode.REPEAT, FilterTileMode.REPEAT, SamplingMode.DEFAULT, null).also { grainShader = it }
        paint.reset()
        paint.shader = shader
        paint.blendMode = BlendMode.OVERLAY
        paint.alpha = (10 + 74 * scene.grain).toInt()
        canvas.drawRect(Rect.makeWH(width, height), paint)
        paint.reset()
    }

    private fun fill(canvas: Canvas, code: String, w: Float, h: Float, scene: AtmosphereScene, sound: AtmosphereSound, frame: LightFrame, amount: Float, mode: BlendMode) {
        val shader = shaders.getOrPut(code) { RuntimeShaderBuilder(RuntimeEffect.makeForShader(LightTexts.HEAD + code)) }
        val drive = frame.strength * (0.35f + scene.intensity) * (0.4f + 1.1f * scene.brightness)
        shader.uniform("size", w, h)
        shader.uniform("t", frame.time)
        shader.uniform("way", if (scene.reversed) -1f else 1f)
        shader.uniform("amount", amount * drive)
        shader.uniform("lows", sound.bass * scene.bass * 1.4f)
        shader.uniform("highs", sound.high)
        shader.uniform("energy", sound.energy)
        shader.uniform("spread", 0.35f + 1.3f * scene.glow)
        shader.uniform("edge", 0.25f + 1.75f * scene.edge)
        shader.uniform("dark", scene.darkness)
        shader.uniform("at", frame.x * w, frame.y * h, max(0.12f, frame.span) * h)
        shader.uniform("a", frame.colors[0], frame.colors[1], frame.colors[2])
        shader.uniform("b", frame.colors[3], frame.colors[4], frame.colors[5])
        shader.uniform("c", frame.colors[6], frame.colors[7], frame.colors[8])
        shader.uniform("age", sound.waveAge[0], sound.waveAge[1], sound.waveAge[2], sound.waveAge[3])
        shader.uniform("force", sound.waveForce[0], sound.waveForce[1], sound.waveForce[2], sound.waveForce[3])
        shader.makeShader().use {
            paint.reset()
            paint.shader = it
            paint.blendMode = mode
            canvas.drawRect(Rect.makeWH(w, h), paint)
            paint.shader = null
        }
    }

    /** Fine lines standing on the lower edge, one height for each stretch of the measured spectrum. */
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
            // The ends sink into the dark.
            val shoulder = smooth(min(i, BARS - 1 - i) / 14f)
            val x = inset + (if (scene.reversed) BARS - 1 - i else i) * step
            lines[i * 4] = x; lines[i * 4 + 1] = foot
            lines[i * 4 + 2] = x; lines[i * 4 + 3] = foot - 1f - tall * (level * tilt).coerceIn(0f, 1.2f) * shoulder
        }
        val drive = (amount * frame.strength * (0.5f + scene.intensity) * (0.5f + scene.brightness)).coerceIn(0f, 1f)
        fun part(at: Int) = ((0.45f + 0.55f * frame.colors[at]) * 255).toInt().coerceIn(0, 255)
        fun ink(from: Int, alpha: Float) = org.jetbrains.skia.Color.makeARGB((alpha * drive * 255).toInt(), part(from), part(from + 1), part(from + 2))
        Shader.makeLinearGradient(0f, foot, 0f, foot - tall, intArrayOf(ink(0, 0.10f), ink(0, 0.75f), ink(3, 0.95f)), floatArrayOf(0f, 0.45f, 1f), GradientStyle.DEFAULT).use {
            paint.reset()
            paint.isAntiAlias = true
            paint.shader = it
            paint.strokeCap = PaintStrokeCap.ROUND
            paint.blendMode = BlendMode.SCREEN
            paint.strokeWidth = step * (0.9f + scene.glow)
            paint.alpha = 34
            canvas.drawLines(lines, paint)
            paint.strokeWidth = (step * 0.26f).coerceIn(1.2f, 4f)
            paint.alpha = 255
            canvas.drawLines(lines, paint)
            paint.shader = null
        }
    }

    override fun close() {
        shaders.values.forEach { it.close() }
        shaders.clear()
        grainShader?.close()
        grains.close()
        soft.close()
        paint.close()
    }

    companion object {
        private const val BARS = 112
        private const val GRAIN = 256

        /** Grey sand around the middle grey, which Overlay leaves alone. The same every time. */
        private fun grain(): Image {
            val random = Dice(7)
            val pixels = ByteArray(GRAIN * GRAIN * 4)
            for (i in 0 until GRAIN * GRAIN) {
                val v = (128 + random.nextGaussian() * 34).toInt().coerceIn(0, 255).toByte()
                pixels[i * 4] = v; pixels[i * 4 + 1] = v; pixels[i * 4 + 2] = v; pixels[i * 4 + 3] = -1
            }
            return Image.makeRaster(ImageInfo(GRAIN, GRAIN, ColorType.RGBA_8888, ColorAlphaType.OPAQUE), pixels, GRAIN * 4)
        }

        private val SOFT = listOf(
            Light.SOLSTICE to LightTexts.SOLSTICE, Light.AURA to LightTexts.AURA, Light.AURORA to LightTexts.AURORA, Light.REFRACTION to LightTexts.REFRACTION, Light.PULSE to LightTexts.PULSE, Light.PRISM to LightTexts.PRISM,
        )
    }
}
