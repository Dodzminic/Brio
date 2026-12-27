package com.music.bitchord.desktop.atmosphere

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AtmosphereSoundTest {
    private val scene = AtmosphereScene()
    private fun bars(bass: Float, rest: Float = 0.2f) = FloatArray(AtmosphereSound.BANDS) { if (it < 6) bass else rest }

    /** Runs [seconds] of frames and counts the beats found. */
    private fun AtmosphereSound.run(seconds: Float, scene: AtmosphereScene = this@AtmosphereSoundTest.scene, at: (Float) -> FloatArray?): Int {
        var beats = 0
        repeat((seconds * 60).toInt()) { i ->
            val before = waveAge.count { it == 0f }
            advance(at(i / 60f), 1 / 60f, scene)
            if (waveAge.count { it == 0f } > before) beats++
        }
        return beats
    }

    @Test
    fun aKickEveryHalfSecondIsFoundOnceEach() {
        val sound = AtmosphereSound()
        val found = sound.run(12f) { t -> bars(if (t % 0.5f < 0.09f) 0.95f else 0.25f) }
        assertTrue(found in 21..24, "24 kicks, found $found")
    }

    @Test
    fun aSteadyToneAndSilenceHaveNoBeat() {
        val sound = AtmosphereSound()
        sound.run(2f) { bars(0.6f) }
        assertEquals(0, sound.run(10f) { bars(0.6f) })
        assertEquals(0, sound.run(5f) { null })
    }

    @Test
    fun noMusicCanMakeItFlicker() {
        val sound = AtmosphereSound()
        val found = sound.run(10f, scene.copy(beat = 1f)) { t -> bars(if (t % 0.1f < 0.03f) 1f else 0f) }
        assertTrue(found <= 28, "never three in a second: $found in 10 s")
    }

    @Test
    fun itSettlesWhenTheMusicStops() {
        val sound = AtmosphereSound()
        sound.run(3f) { bars(0.9f, 0.7f) }
        assertTrue(sound.moving && sound.energy > 0.4f)
        sound.run(8f) { null }
        assertTrue(!sound.moving)
    }

    @Test
    fun theDirectorFollowsTheEnergy() {
        val quiet = AtmosphereDirector.of(0.05f, singing = true); val loud = AtmosphereDirector.of(0.6f, singing = true)
        assertTrue(quiet.light < 0.7f && loud.light > 1f && quiet.pace < loud.pace)
        assertTrue(AtmosphereDirector.of(0.6f, singing = false).light < loud.light)
    }

    @Test
    fun oldAndBrokenScenesAreBroughtBack() {
        val odd = AtmosphereScene(lights = Light.entries.associateWith { 4f }, intensity = Float.NaN, palette = listOf(1), frames = 17, camera = CameraLook(turn = -8f)).sound()
        assertEquals(AtmosphereScene.MAX_LIGHTS, odd.lights.size)
        assertTrue(odd.lights.values.all { it == 1f })
        assertEquals(0.5f, odd.intensity); assertEquals(3, odd.palette.size); assertEquals(0, odd.frames); assertEquals(-1f, odd.camera.turn)
        val full = AtmosphereScene(lights = linkedMapOf(Light.PRISM to 1f, Light.AURA to 1f, Light.PULSE to 1f)).toggled(Light.AURORA)
        assertEquals(setOf(Light.AURA, Light.PULSE, Light.AURORA), full.lights.keys)
        assertEquals(setOf(Light.AURA, Light.PULSE), full.toggled(Light.AURORA).lights.keys)
    }

    @Test
    fun `light keeps the beat words and reels move on`() {
        for (pace in listOf(18_181_818L, 12_121_212L, 16_666_667L, 33_333_333L)) for (frames in listOf(0, 30, 60)) for (words in listOf(false, true)) {
            val period = AtmosphereScene(frames = frames).period(pace, words)
            assertEquals(0L, period % pace, "$pace $frames")
            assertTrue(frames == 0 || period >= 1_000_000_000L / frames, "faster than it was allowed")
        }
        assertEquals(33_333_333L, AtmosphereScene(frames = 30).period(0L, false))
    }

    @Test
    fun `a window whose screen was unplugged comes back to one that is there`() {
        val first = java.awt.Rectangle(0, 0, 1920, 1080)
        val second = java.awt.Rectangle(1920, 0, 1920, 1080)
        assertEquals(null, rescued(second, listOf(first, second)))
        val back = rescued(second, listOf(first))!!
        assertTrue(first.contains(back), "$back is not on the first screen")
        assertEquals(null, rescued(second, emptyList()), "no screen at all: wait for one")
    }
}
