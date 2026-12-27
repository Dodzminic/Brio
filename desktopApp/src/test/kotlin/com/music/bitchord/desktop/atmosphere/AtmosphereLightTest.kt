package com.music.bitchord.desktop.atmosphere

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.Surface

/** The lights drawn for real, only by the processor. Set ATMOSPHERE_PICTURES to a folder to look at them. */
class AtmosphereLightTest {
    private val frame = LightFrame().apply {
        AtmosphereScene.DEFAULT_PALETTE.forEachIndexed { index, color -> AtmosphereLight.lightOf(color, colors, index * 3) }
        time = 40f
    }

    /** A made-up reading of music, for drawing only. */
    private fun sound(level: Float) = AtmosphereSound().apply {
        val bars = FloatArray(AtmosphereSound.BANDS) { level * (0.55f + 0.4f * kotlin.math.sin(it * 0.9f)) }
        repeat(60) { advance(bars, 1 / 60f, AtmosphereScene()) }
        waveAge[1] = 0.5f; waveForce[1] = level; waveAge[2] = 1.2f; waveForce[2] = level
    }

    private fun picture(light: AtmosphereLight, scene: AtmosphereScene, level: Float, w: Int = 640, h: Int = 360): Image = Surface.makeRasterN32Premul(w, h).use {
        light.draw(it.canvas, w.toFloat(), h.toFloat(), scene, sound(level), frame)
        it.makeImageSnapshot()
    }

    private fun Image.pixels(): IntArray = Bitmap.makeFromImage(this).use { map -> IntArray(width * height) { map.getColor(it % width, it / width) } }
    private fun brightness(c: Int) = (c shr 16 and 0xFF) * 0.3 + (c shr 8 and 0xFF) * 0.59 + (c and 0xFF) * 0.11

    @Test
    fun everyLightIsItsOwnAndNoneIsGlaring() = AtmosphereLight().use { light ->
        val dark = picture(light, AtmosphereScene(lights = emptyMap()), 0.7f).pixels()
        val seen = Light.entries.associateWith { picture(light, AtmosphereScene(lights = mapOf(it to 1f)), 0.7f) }
        System.getenv("ATMOSPHERE_PICTURES")?.let { folder ->
            seen.forEach { (which, _) -> File(folder, "${which.name}.png").writeBytes(picture(light, AtmosphereScene(lights = mapOf(which to 0.8f)), 0.7f, 1600, 900).encodeToData(EncodedImageFormat.PNG)!!.bytes) }
        }
        val pixels = seen.mapValues { it.value.pixels() }
        pixels.forEach { (which, drawn) ->
            val change = drawn.indices.sumOf { kotlin.math.abs(brightness(drawn[it]) - brightness(dark[it])) } / drawn.size
            assertTrue(change > 0.15, "$which shows: $change")
            assertTrue(drawn.map(::brightness).average() < 110, "$which stays restrained")
        }
        val all = pixels.values.toList()
        for (i in all.indices) for (j in i + 1 until all.size) assertTrue(all[i].indices.any { kotlin.math.abs(brightness(all[i][it]) - brightness(all[j][it])) > 12 }, "${Light.entries[i]} and ${Light.entries[j]} differ")
    }

    @Test
    fun theDarkIsDark() = AtmosphereLight().use { light ->
        val quiet = picture(light, AtmosphereScene(lights = emptyMap(), darkness = 1f), 0f).pixels().map(::brightness)
        assertTrue(quiet.average() < 14, "average ${quiet.average()}")
    }
}
