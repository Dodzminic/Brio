package com.music.bitchord.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.music.bitchord.data.NerdStats
import com.music.bitchord.data.model.Song
import com.music.bitchord.ui.player.AudioQualityIcon
import com.music.bitchord.ui.player.PlaybackPhase
import com.music.bitchord.ui.player.PlaybackQualityLabel
import com.music.bitchord.ui.player.PlayerPlatform
import com.music.bitchord.ui.player.QualityForm
import com.music.bitchord.ui.player.QualityMotionPrefs
import com.music.bitchord.ui.player.QualityMotionStyle
import com.music.bitchord.ui.player.QualityReading
import com.music.bitchord.ui.player.QualityWait
import com.music.bitchord.ui.player.qualityReading
import java.io.File
import kotlin.coroutines.ContinuationInterceptor
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface

/**
 * The quality indicator, judged on simulated playback states and on the pixels it draws. The sheets
 * it renders are left in `build/quality-indicator` to be looked at.
 */
class DesktopQualityIndicatorTest {

    private val opus = NerdStats.Snapshot("audio/opus", 150, 48_000, 2)
    private val flac = NerdStats.Snapshot("audio/flac", 1411, 44_100, 2, bitDepth = 16)
    private val hiRes = NerdStats.Snapshot("audio/flac", 4608, 96_000, 2, bitDepth = 24)
    private val out = File("build/quality-indicator").apply { mkdirs() }

    @AfterTest
    fun reset() {
        NerdStats.current.value = null
        NerdStats.fallback.value = null
        NerdStats.racingLossless.value = emptySet()
    }

    @Test
    fun `no quality is named before a stream is measured`() {
        assertEquals(QualityReading(null, QualityWait.LOADING), qualityReading(null, PlaybackPhase.LOADING, preparing = false))
        assertEquals(QualityReading(null, QualityWait.PREPARING), qualityReading(null, PlaybackPhase.LOADING, preparing = true))
        assertEquals(QualityReading(null, QualityWait.BUFFERING), qualityReading(null, PlaybackPhase.BUFFERING, preparing = false))
        assertEquals(QualityReading(null, null), qualityReading(null, PlaybackPhase.ERROR, preparing = true))
    }

    @Test
    fun `a search or a failed upgrade never changes the quality named`() {
        assertEquals(QualityReading(QualityForm.LOSSY, QualityWait.PREPARING), qualityReading(opus, PlaybackPhase.PLAYING, preparing = true))
        assertEquals(QualityReading(QualityForm.LOSSY, null), qualityReading(opus, PlaybackPhase.PLAYING, preparing = false))
        assertEquals(QualityReading(QualityForm.LOSSLESS, QualityWait.PREPARING), qualityReading(flac, PlaybackPhase.PLAYING, preparing = true))
        assertEquals(QualityReading(QualityForm.HI_RES, null), qualityReading(hiRes, PlaybackPhase.PLAYING, preparing = true))
    }

    @Test
    fun `buffering keeps the confirmed quality`() {
        assertEquals(QualityReading(QualityForm.HI_RES, QualityWait.BUFFERING), qualityReading(hiRes, PlaybackPhase.BUFFERING, preparing = false))
    }

    @Test
    fun `a message over a song that plays on is not an error state`() {
        val playing = DesktopPlaybackState(isPlaying = true, error = "Could not switch version")
        assertEquals(PlaybackPhase.PLAYING, playing.phase())
        assertEquals(PlaybackPhase.ERROR, playing.copy(isPlaying = false).phase())
        assertEquals(PlaybackPhase.PAUSED, DesktopPlaybackState().phase())
        assertEquals(PlaybackPhase.LOADING, playing.copy(isLoading = true).phase())
    }

    @Test
    fun `the icons at every size`() = runBlocking {
        val dark = Color(0xFF0A0A0A)
        val light = Color(0xFFF4F5F7)
        for ((name, scale) in listOf("100" to 1f, "150" to 1.5f)) {
            val image = still(520, 330, scale) {
                Column {
                    for ((ground, ink) in listOf(dark to Color(0xFFB8BDC5), light to Color(0xFF454B54))) {
                        Column(Modifier.background(ground).padding(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            for (height in listOf(14, 16, 20, 24, 40)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                                    listOf(QualityForm.LOSSY, QualityForm.LOSSLESS, QualityForm.HI_RES).forEach {
                                        Box(Modifier.padding(end = 8.dp)) { AudioQualityIcon(it, ink, height = height.dp) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            save("icons-$name.png", image)
        }
        val large = still(1_000, 170, 1f) {
            Row(Modifier.fillMaxSize().background(dark).padding(15.dp), horizontalArrangement = Arrangement.spacedBy(50.dp)) {
                listOf(QualityForm.LOSSY, QualityForm.LOSSLESS, QualityForm.HI_RES).forEach { AudioQualityIcon(it, Color(0xFFB8BDC5), height = 140.dp) }
            }
        }
        save("icons-large.png", large)
        val each = listOf(QualityForm.LOSSY, QualityForm.LOSSLESS, QualityForm.HI_RES).map { form ->
            pixels(still(48, 24, 1f) { AudioQualityIcon(form, Color.White, height = 24.dp) }).toList()
        }
        assertEquals(3, each.toSet().size, "each quality has its own icon")
        assertTrue(each.all { drawn -> drawn.any { it != 0.toByte() } }, "no icon is blank")
    }

    @Test
    fun `motions and transitions, in simulated playback`() = runBlocking {
        PlayerPlatform.install(DesktopPlayerHost)
        val prefs = QualityMotionPrefs(style = QualityMotionStyle.SUBTLE, intervalMs = 2_800L)
        // The first pass starts 350 ms in, and the next not before 2800 ms after it.
        strip("flow-opus", prefs, opus, listOf(0, 400, 500, 600, 700, 800, 900, 1000, 2200))
            .let { assertContentEquals(it.first(), it.last(), "Gentle Flow returns exactly to rest") }
        strip("flow-lossless", prefs, flac, listOf(0, 420, 540, 660, 780, 900, 1020, 1200, 2200))
            .let { assertContentEquals(it.first(), it.last(), "Harmonic Flow returns exactly to rest") }
        strip("flow-hires", prefs, hiRes, listOf(0, 450, 600, 750, 900, 1050, 1200, 1350, 2200))
            .let { assertContentEquals(it.first(), it.last(), "Precision Flow returns exactly to rest") }
        val bold = prefs.copy(style = QualityMotionStyle.EXPRESSIVE)
        for ((name, stream) in listOf("opus" to opus, "lossless" to flac, "hires" to hiRes)) {
            strip("bold-$name", bold, stream, listOf(0, 500, 650, 800, 950, 1100, 1300, 1500, 2300))
                .let { assertContentEquals(it.first(), it.last(), "$name draws itself exactly back to rest") }
        }

        val slow = QualityMotionPrefs()
        val steps = listOf(0, 80, 180, 300, 420, 540, 660, 780, 1000)
        strip("load-opus", slow, null, steps, PlaybackPhase.LOADING) { phase(PlaybackPhase.PLAYING); NerdStats.current.value = opus }
        strip("first-song", slow, null, listOf(0, 120, 300, 500, 700, 1000), PlaybackPhase.LOADING, racing = true) {
            phase(PlaybackPhase.PLAYING); NerdStats.current.value = opus
        }
        strip("upgrading", slow, flac, listOf(0, 220, 440, 660, 880, 1100), racing = true)
        strip("upgrading-narrow", slow, flac, listOf(0, 300, 600), racing = true, wide = 210)
        strip("opus-lossless", slow, opus, steps, racing = true) { NerdStats.racingLossless.value = emptySet(); NerdStats.current.value = flac }
        strip("lossless-hires", slow, flac, steps, racing = true) { NerdStats.racingLossless.value = emptySet(); NerdStats.current.value = hiRes }
        strip("opus-hires", slow, opus, steps, racing = true) { NerdStats.racingLossless.value = emptySet(); NerdStats.current.value = hiRes }
        strip("hires-lossless", slow, hiRes, steps) { NerdStats.current.value = flac }
        strip("hires-opus", slow, hiRes, steps) { NerdStats.current.value = opus }
        strip("upgrade-failed", slow, opus, steps, racing = true) {
            NerdStats.racingLossless.value = emptySet()
            NerdStats.fallback.value = NerdStats.Fallback.BEST_FOUND
        }
        strip("buffering", slow, flac, steps, PlaybackPhase.BUFFERING) { phase(PlaybackPhase.PLAYING) }
        Unit
    }

    @Test
    fun `nothing decorative moves when it is off, reduced or paused`() = runBlocking {
        PlayerPlatform.install(DesktopPlayerHost)
        val quick = QualityMotionPrefs(intervalMs = 1_600L)
        val cases = listOf(
            quick.copy(style = QualityMotionStyle.OFF) to PlaybackPhase.PLAYING,
            quick.copy(still = true) to PlaybackPhase.PLAYING,
            quick to PlaybackPhase.PAUSED,
        )
        for ((prefs, phase) in cases) {
            val frames = strip("still-${prefs.style}-${prefs.still}-$phase", prefs, flac, listOf(0, 300, 500, 700, 900), phase)
            assertTrue(frames.all { it.contentEquals(frames.first()) }, "$prefs while $phase")
        }
        // The control: the same frames with it on do differ.
        val moving = strip("moving", quick, flac, listOf(0, 300, 500, 700, 900))
        assertFalse(moving.all { it.contentEquals(moving.first()) })
    }

    private fun phase(value: PlaybackPhase) { DesktopPlayerSettings.playbackPhase.value = value }

    /** Films the real label for [at] milliseconds after [change], and saves the frames side by side. */
    private suspend fun strip(
        name: String,
        prefs: QualityMotionPrefs,
        measured: NerdStats.Snapshot?,
        at: List<Int>,
        phase: PlaybackPhase = PlaybackPhase.PLAYING,
        racing: Boolean = false,
        wide: Int = 300,
        change: () -> Unit = {},
    ): List<ByteArray> {
        val song = Song(videoId = "a", title = "A", artist = "B", thumbnailUrl = null)
        DesktopPlayerSettings.qualityMotion.value = prefs
        phase(phase)
        NerdStats.fallback.value = NerdStats.Fallback.STREAM
        NerdStats.current.value = measured
        NerdStats.racingLossless.value = if (racing) setOf("a") else emptySet()
        val scale = 2f
        val tall = 30
        val scene = scene(wide, tall, scale) {
            Box(Modifier.fillMaxSize().background(Color(0xFF101113)), contentAlignment = Alignment.Center) {
                PlaybackQualityLabel(song, isLoading = false)
            }
        }
        val start = System.nanoTime()
        fun now() = System.nanoTime() - start
        // The first frame is taken before anything can have moved, then the change is made.
        scene.render(now())
        if (racing || phase == PlaybackPhase.LOADING || phase == PlaybackPhase.BUFFERING) {
            repeat(12) { delay(30); scene.render(now()) }
        }
        val frames = mutableListOf<Image>()
        change()
        val zero = System.nanoTime()
        for (ms in at) {
            while ((System.nanoTime() - zero) / 1_000_000 < ms) { delay(8); scene.render(now()) }
            frames += scene.render(now())
        }
        scene.close()
        val columns = 3
        val w = (wide * scale).toInt()
        val h = (tall * scale).toInt()
        val rows = (frames.size + columns - 1) / columns
        val sheet = Surface.makeRasterN32Premul(w * columns, h * rows)
        frames.forEachIndexed { i, frame ->
            sheet.canvas.drawImageRect(frame, Rect.makeXYWH((i % columns * w).toFloat(), (i / columns * h).toFloat(), w.toFloat(), h.toFloat()))
        }
        save("$name.png", sheet.makeImageSnapshot())
        return frames.map(::pixels)
    }

    private suspend fun scene(width: Int, height: Int, scale: Float, content: @Composable () -> Unit): ImageComposeScene {
        val here = kotlin.coroutines.coroutineContext[ContinuationInterceptor]!!
        return ImageComposeScene((width * scale).toInt(), (height * scale).toInt(), Density(scale), coroutineContext = here) {
            CompositionLocalProvider(LocalLifecycleOwner provides rememberDesktopLifecycle(onScreen = true), content = content)
        }
    }

    private suspend fun still(width: Int, height: Int, scale: Float, content: @Composable () -> Unit): Image =
        scene(width, height, scale, content).let { scene -> scene.render().also { scene.close() } }

    private fun pixels(image: Image): ByteArray = Bitmap.makeFromImage(image).readPixels()!!

    private fun save(name: String, image: Image) {
        File(out, name).writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
    }
}
