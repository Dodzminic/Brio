package com.music.bitchord.desktop.atmosphere

import org.jetbrains.skia.BlendMode
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.ColorFilter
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
import kotlin.math.pow

/** Everything one frame of light is drawn from. Kept and written over, so a frame makes no garbage of its own. */
internal class LightFrame {
    /** Seconds of the scene's own time, which runs at its speed and stands while it rests. */
    var time = 0f
    /** Red, green and blue of the three colors, linear enough for light. */
    val colors = FloatArray(9)
    /** Where the centerpiece stands, 0..1 of the screen, and half its height as a share of the screen's. */
    var x = 0.5f; var y = 0.5f; var span = 0.3f
    /** What the Director and Midnight make of the scene's own strength. */
    var strength = 1f
}

/**
 * The lights, drawn by the graphics card. The wide soft ones are drawn a quarter of the size each way
 * and spread, which nobody can see and costs a sixteenth; the fine ones are drawn sharp.
 */
internal class AtmosphereLight : AutoCloseable {
    private val shaders = HashMap<String, RuntimeShaderBuilder>()
    private val paint = Paint()
    private val soft = Paint()
    private val nudged = Paint().apply { colorFilter = ColorFilter.makeTableARGB(null, null, null, ByteArray(256) { (if (it == 12) 13 else it).toByte() }) }
    private var softScale = 0f
    private val lines = FloatArray(BARS * 4)
    private val grains = grain()
    private var grainShader: Shader? = null

    fun draw(canvas: Canvas, width: Float, height: Float, scene: AtmosphereScene, sound: AtmosphereSound, frame: LightFrame, plain: Boolean = false, over: Boolean = false) {
        if (width < 1 || height < 1) return
        // Windows shows the one shade 0D0B0C as pure black in Brio's own see-through window, which left specks in the dark of a scene. One step of blue avoids it.
        val whole = if (over) canvas.saveLayer(Rect.makeWH(width, height), nudged) else -1
        val scale = if (plain) 6f else 4f
        if (softScale != scale) {
            soft.imageFilter = ImageFilter.makeMatrixTransform(Matrix33.makeScale(scale), SamplingMode.LINEAR, null)
            softScale = scale
        }
        val w = kotlin.math.ceil(width / scale) + 1; val h = kotlin.math.ceil(height / scale) + 1
        canvas.saveLayer(Rect.makeWH(w, h), soft)
        fill(canvas, GROUND, w, h, scene, sound, frame, 1f, BlendMode.SRC)
        SOFT.forEach { (light, code) -> scene.lights[light]?.let { fill(canvas, code, w, h, scene, sound, frame, it, BlendMode.SCREEN) } }
        canvas.restore()
        scene.lights[Light.FREQUENCY]?.let { bars(canvas, width, height, scene, sound, frame, it) }
        scene.lights[Light.STARDUST]?.let { fill(canvas, STARDUST, width, height, scene, sound, frame, it, BlendMode.SCREEN) }
        scene.lights[Light.PRISM]?.let { fill(canvas, PRISM_LINE, width, height, scene, sound, frame, it, BlendMode.SCREEN) }
        // Dry and still, like paper. A trace of it stays at zero, or the dark would show steps.
        val shader = grainShader ?: grains.makeShader(FilterTileMode.REPEAT, FilterTileMode.REPEAT, SamplingMode.DEFAULT, null).also { grainShader = it }
        paint.reset()
        paint.shader = shader
        paint.blendMode = BlendMode.OVERLAY
        paint.alpha = (10 + 74 * scene.grain).toInt()
        canvas.drawRect(Rect.makeWH(width, height), paint)
        paint.reset()
        if (whole >= 0) canvas.restoreToCount(whole)
    }

    private fun fill(canvas: Canvas, code: String, w: Float, h: Float, scene: AtmosphereScene, sound: AtmosphereSound, frame: LightFrame, amount: Float, mode: BlendMode) {
        val shader = shaders.getOrPut(code) { RuntimeShaderBuilder(RuntimeEffect.makeForShader(HEAD + code)) }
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
        nudged.close()
        paint.close()
    }

    companion object {
        private const val BARS = 112
        private const val GRAIN = 256

        /** Grey sand around the middle grey, which Overlay leaves alone. The same every time. */
        private fun grain(): Image {
            val random = java.util.Random(7)
            val pixels = ByteArray(GRAIN * GRAIN * 4)
            for (i in 0 until GRAIN * GRAIN) {
                val v = (128 + random.nextGaussian() * 34).toInt().coerceIn(0, 255).toByte()
                pixels[i * 4] = v; pixels[i * 4 + 1] = v; pixels[i * 4 + 2] = v; pixels[i * 4 + 3] = -1
            }
            return Image.makeRaster(ImageInfo(GRAIN, GRAIN, ColorType.RGBA_8888, ColorAlphaType.OPAQUE), pixels, GRAIN * 4)
        }

        // Every light is given the same things to work from.
        private const val HEAD = """
uniform float2 size; uniform float t; uniform float way; uniform float amount; uniform float lows; uniform float highs; uniform float energy;
uniform float spread; uniform float edge; uniform float dark; uniform float3 at; uniform float3 a; uniform float3 b; uniform float3 c;
uniform float4 age; uniform float4 force;
float hash(float2 p) { p = fract(p * float2(123.34, 456.21)); p += dot(p, p + 45.32); return fract(p.x * p.y); }
float noise(float2 p) { float2 i = floor(p); float2 f = fract(p); f = f * f * (3.0 - 2.0 * f);
  return mix(mix(hash(i), hash(i + float2(1, 0)), f.x), mix(hash(i + float2(0, 1)), hash(i + float2(1, 1)), f.x), f.y); }
float3 three(float x) { x = fract(x) * 3.0; return x < 1.0 ? mix(a, b, smoothstep(0.0, 1.0, x)) : x < 2.0 ? mix(b, c, smoothstep(0.0, 1.0, x - 1.0)) : mix(c, a, smoothstep(0.0, 1.0, x - 2.0)); }
half4 light(float3 v) { v = 1.0 - exp(-max(v, float3(0.0)) * amount); return half4(half3(v), 1.0); }
"""

        /** Charcoal with a breath of the cover in it, lighter where the centerpiece stands. */
        private const val GROUND = """
half4 main(float2 p) {
  float2 q = (p - at.xy) / size.y;
  float room = exp(-dot(q, q) * 1.6);
  float3 warm = float3(0.090, 0.084, 0.080) * (1.25 - dark);
  float3 tint = (a * 0.55 + b * 0.3 + c * 0.15) * 0.075 * (1.2 - dark);
  float3 v = (warm + tint) * (0.42 + 0.75 * room);
  v *= 1.0 - 0.35 * smoothstep(0.2, 1.0, p.y / size.y);
  return half4(half3(v), 1.0);
}"""

        private const val AURA = """
half4 main(float2 p) {
  float2 q = (p - at.xy) / (at.z * (1.0 + 0.10 * lows));
  float s = 0.75 * spread;
  float turn = t * 0.16 * way;
  float2 u = float2(cos(turn), sin(turn * 0.83)) * 0.62; float2 v = float2(cos(turn + 2.2), sin(turn * 1.1 + 2.0)) * 0.70; float2 w = float2(cos(turn * 0.7 + 4.3), sin(turn + 4.1)) * 0.66;
  float2 r = float2(0.82, 1.0);
  float3 v3 = a * exp(-dot((q - u) * r, (q - u) * r) / (1.5 * s + 0.5)) + b * exp(-dot((q - v) * r, (q - v) * r) / (1.3 * s + 0.45)) + c * exp(-dot((q - w) * r, (q - w) * r) / (1.1 * s + 0.4));
  return light(v3 * (0.52 + 0.42 * energy + 0.24 * lows));
}"""

        // Wide light from the frame itself, which the sharp line lies on.
        private const val PRISM = """
half4 main(float2 p) {
  float2 q = p / size - 0.5; float2 n = q * float2(size.x / size.y, 1.0);
  float2 e = min(p, size - p) / size.y; float d = min(e.x, e.y); d = d - 0.02 * exp(-abs(e.x - e.y) * 30.0);
  float along = atan(q.y, q.x) / 6.2831853;
  float flow = along + t * 0.030 * way;
  float swell = 0.62 + 0.38 * sin(6.2831853 * (along * 2.0 - t * 0.021 * way)) * cos(6.2831853 * (along * 3.0 + t * 0.013 * way) + 1.3);
  float wide = 0.055 * spread * (0.8 + 0.5 * swell + 0.45 * lows);
  float glow = exp(-max(d, 0.0) / wide);
  return light(three(flow) * glow * swell * (0.75 + 0.45 * energy + 0.5 * lows));
}"""

        private const val PRISM_LINE = """
half4 main(float2 p) {
  float2 e = min(p, size - p); float d = min(e.x, e.y);
  float thick = edge * size.y / 540.0;
  if (d > thick * 9.0) return half4(0, 0, 0, 1);
  float2 q = p / size - 0.5;
  float along = atan(q.y, q.x) / 6.2831853;
  float swell = 0.5 + 0.5 * sin(6.2831853 * (along * 2.0 - t * 0.021 * way)) * cos(6.2831853 * (along * 3.0 + t * 0.013 * way) + 1.3);
  float line = exp(-(d * d) / (thick * thick * 1.6)) + 0.35 * exp(-d / (thick * 2.2));
  float3 v = mix(three(along + t * 0.030 * way), float3(1.0), 0.28 * swell);
  return light(v * line * (0.22 + 1.05 * swell) * (0.7 + 0.6 * energy + 0.5 * lows));
}"""

        private const val SOLSTICE = """
half4 main(float2 p) {
  float2 q = p / size.y; float wide = size.x / size.y;
  float day = t * 0.018 * way;
  float2 sun = float2(wide * (0.5 + 0.40 * sin(day)), 0.80 - 0.20 * cos(day * 1.7));
  float2 r = q - sun;
  float3 amber = float3(1.0, 0.56, 0.22); float3 rose = float3(0.86, 0.30, 0.20);
  float3 near = mix(amber, a, 0.32); float3 far = mix(rose, b, 0.38);
  float disc = exp(-dot(r, r) / (0.055 * spread + 0.02));
  float haze = exp(-length(r * float2(0.62, 1.0)) / (0.36 * spread + 0.1));
  float land = exp(-abs(q.y - 0.86) / (0.10 + 0.10 * spread)) * exp(-r.x * r.x * 0.9);
  return light((near * (disc * 0.75 + haze * 0.62) + far * (haze * 0.35 + land * 0.42)) * (0.82 + 0.26 * energy));
}"""

        // Curtains with a clear lower edge and long soft rays above it.
        private const val AURORA = """
float3 ribbon(float2 q, float k, float3 ink) {
  float x = q.x * (1.1 + k * 0.25) + k * 3.7;
  float s = t * (0.055 + 0.012 * k) * way;
  float fold = sin(x * 1.7 + s * 2.1) * 0.090 + sin(x * 3.9 - s * 3.3 + k) * 0.040 + (noise(float2(x * 1.3 + s, k * 9.0)) - 0.5) * 0.16;
  float y = 0.50 + k * 0.085 + fold - q.y;
  float rays = 0.45 + 0.55 * noise(float2((x + fold * 2.6) * 13.0 - s * 2.0, k * 5.0 + s * 0.7));
  float body = y > 0.0 ? exp(-y / (0.17 * spread + 0.05)) : exp(y / 0.014);
  float drift = 0.35 + 0.65 * noise(float2(x * 0.8 - s * 1.4, k * 2.0 + 7.0));
  return ink * body * rays * drift;
}
half4 main(float2 p) {
  float2 q = p / size.y;
  float3 v = ribbon(q, 0.0, a) + ribbon(q, 1.0, b) * 0.85 + ribbon(q, 2.0, c) * 0.7;
  return light(v * (0.72 + 0.62 * energy + 0.30 * lows));
}"""

        // Sheets of light bent by glass: red, green and blue leave it a little apart.
        private const val REFRACTION = """
float sheet(float2 q, float off) {
  float s = t * 0.045 * way;
  float2 r = float2(q.x * 0.82 + q.y * 0.57, q.y * 0.82 - q.x * 0.57);
  float bend = noise(r * float2(1.9, 0.6) + float2(s, -s * 0.6)) * 1.25 + noise(r * float2(4.6, 1.1) - s * 0.8) * 0.42;
  float x = r.x * 1.9 + bend + off + s * 0.7;
  float one = pow(0.5 + 0.5 * sin(x * 6.3), 26.0); float two = pow(0.5 + 0.5 * sin(x * 10.7 + 1.9), 60.0); float veil = pow(0.5 + 0.5 * sin(x * 3.1 + 0.6), 3.0) * 0.16;
  return one * 0.9 + two * 0.7 + veil;
}
half4 main(float2 p) {
  float2 q = p / size.y - float2(size.x / size.y * 0.5, 0.5);
  float gap = 0.026 * spread + 0.010 * highs;
  float3 v = float3(sheet(q, -gap), sheet(q, 0.0), sheet(q, gap));
  float3 ink = mix(float3(dot(v, float3(0.3333))), v, 0.62) * mix(float3(0.95), three(0.15 + q.x * 0.22 + q.y * 0.12), 0.66);
  float2 m = q - float2(0.28 * sin(t * 0.05), -0.12);
  return light(ink * exp(-dot(m, m) * 1.5) * (0.42 + 0.42 * energy));
}"""

        private const val PULSE = """
float ring(float d, float life, float power) {
  if (life >= 2.6) return 0.0;
  float far = 0.24 + 1.05 * (1.0 - exp(-life * 0.95));
  float wide = (0.009 + 0.030 * life) * (0.6 + 0.6 * spread);
  float x = (d - far) / wide;
  float up = smoothstep(0.0, 0.16, life); float down = 1.0 - smoothstep(0.35, 2.6, life);
  return (x > 0.0 ? exp(-x * x * 2.0) : exp(x * 0.34) * 0.72 + 0.28 * exp(-x * x * 2.0)) * up * down * down * power;
}
half4 main(float2 p) {
  float2 q = (p - at.xy) / size.y; float d = length(q);
  float3 v = a * ring(d, age.x, force.x) + b * ring(d, age.y, force.y) + c * ring(d, age.z, force.z) + mix(a, b, 0.5) * ring(d, age.w, force.w);
  return light(v * 0.62 + mix(a, c, 0.5) * exp(-d * d * 5.0) * 0.10);
}"""

        // Three depths of dust, each in its own cells; one cell is all a point has to ask about.
        private const val STARDUST = """
float dust(float2 q, float k) {
  float n = 9.0 + k * 7.0;
  float2 m = q * n + float2(t * 0.035 * way * (3.0 - k), -t * 0.055 * (3.0 - k) * 0.6) + k * 17.3;
  m.x += sin(m.y * 0.7 + t * 0.12 + k) * 0.35;
  float2 cell = floor(m); float2 f = fract(m);
  float h = hash(cell + k * 3.1);
  if (h < 0.42) return 0.0;
  float2 spot = 0.24 + 0.52 * float2(hash(cell + 5.2), hash(cell + 11.7));
  float r = (0.012 + 0.026 * hash(cell + 2.9)) * (1.0 + 0.5 * (2.0 - k));
  float d = length(f - spot);
  float blink = 0.55 + 0.45 * sin(t * (0.35 + h) + h * 40.0);
  float soft = k < 0.5 ? 2.6 : 1.2;
  return exp(-(d * d) / (r * r * soft)) * blink * (0.45 + 0.55 * hash(cell + 8.8));
}
half4 main(float2 p) {
  float2 q = p / size.y;
  float2 m = (p - at.xy) / size.y;
  float lit = 0.35 + 0.65 * exp(-dot(m, m) * 1.4);
  float3 v = mix(float3(1.0), a, 0.55) * dust(q, 0.0) * 0.65 + mix(float3(1.0), b, 0.45) * dust(q, 1.0) + mix(float3(1.0), c, 0.35) * dust(q, 2.0) * 0.85;
  return light(v * lit * (0.75 + 0.85 * energy + 0.7 * highs));
}"""

        private val SOFT = listOf(
            Light.SOLSTICE to SOLSTICE, Light.AURA to AURA, Light.AURORA to AURORA, Light.REFRACTION to REFRACTION, Light.PULSE to PULSE, Light.PRISM to PRISM,
        )

        /** Colors as light: the dark ones lifted, so a black cover still glows. */
        fun lightOf(color: Int, into: FloatArray, at: Int) {
            val r = (color shr 16 and 0xFF) / 255f; val g = (color shr 8 and 0xFF) / 255f; val b = (color and 0xFF) / 255f
            val top = max(r, max(g, b)).coerceAtLeast(0.02f)
            val lift = (0.42f + 0.58f * top) / top
            into[at] = (r * lift).pow(1.35f); into[at + 1] = (g * lift).pow(1.35f); into[at + 2] = (b * lift).pow(1.35f)
        }
    }
}
