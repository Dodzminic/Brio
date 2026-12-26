package com.music.bitchord.desktop

import com.music.bitchord.data.model.Song
import com.music.bitchord.playback.manualCurve
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** An album cut into two files, played by the real engine: the cut must not be heard. */
class DesktopGaplessTest {
    private val files = mutableListOf<File>()

    @AfterTest
    fun clean() {
        files.forEach { it.delete() }
        DesktopPureMode.active.value = false
    }

    private fun music(t: Double) = 0.3 * sin(2 * PI * 220 * t) + 0.2 * sin(2 * PI * 731 * t)

    /** [frames] of the one long recording from [from] on, as 16-bit stereo. */
    private fun part(rate: Int, from: Int, frames: Int): File {
        val file = File.createTempFile("brio-gapless", ".wav").also { files += it }
        val pcm = ByteBuffer.allocate(44 + frames * 4).order(ByteOrder.LITTLE_ENDIAN)
        pcm.put("RIFF".toByteArray()).putInt(36 + frames * 4).put("WAVEfmt ".toByteArray()).putInt(16)
        pcm.putShort(1).putShort(2).putInt(rate).putInt(rate * 4).putShort(4).putShort(16)
        pcm.put("data".toByteArray()).putInt(frames * 4)
        for (i in 0 until frames) sample(rate, from + i).let { pcm.putShort(it).putShort(it) }
        file.writeBytes(pcm.array())
        return file
    }

    private fun sample(rate: Int, at: Int): Short = (music(at.toDouble() / rate) * 32_767).toInt().toShort()

    private fun song(file: File) =
        Song(videoId = "test:${file.name}", title = file.name, artist = "Test", thumbnailUrl = null, localPath = file.path)

    private class Played(val speakers: TestSpeakers, val ended: Int, val handedTo: List<String>, val playedOut: Int)

    private fun play(first: File, second: File, exclusive: Boolean, setUp: (DesktopPlaybackEngine) -> Unit = {}): Played {
        val speakers = TestSpeakers(exclusive)
        var ended = 0
        var playedOut = 0
        val handed = mutableListOf<String>()
        val engine = DesktopPlaybackEngine({ ended++ }, { handed += it.videoId }, speakers)
        engine.onPlayedOut = { playedOut++ }
        try {
            setUp(engine)
            engine.load(song(first))
            engine.prepareNext(song(second))
            val until = System.nanoTime() + 20_000_000_000L
            while (ended == 0) {
                assertTrue(System.nanoTime() < until, "timed out")
                Thread.sleep(5)
            }
        } finally {
            engine.shutdown()
        }
        return Played(speakers, ended, handed, playedOut)
    }

    /** The first song of a process waits seconds for FFmpeg to load, longer than these songs last. */
    @kotlin.test.BeforeTest
    fun warmUp() {
        play(part(44_100, 0, 4_410), part(44_100, 0, 4_410), exclusive = true)
    }

    @Test
    fun `two halves of one recording play as one, sample for sample`() {
        val rate = 44_100
        val cut = 3 * rate + 777
        val second = part(rate, cut, 2 * rate)
        val run = play(part(rate, 0, cut), second, exclusive = true)
        val heard = run.speakers.left()
        assertEquals(listOf(rate), run.speakers.opened, "one output from start to end")
        assertEquals(listOf("test:${second.name}"), run.handedTo)
        assertEquals(1, run.playedOut)
        for (i in 0 until cut + 2 * rate) assertEquals(sample(rate, i) / 32_768f, heard[i], "sample $i")
    }

    @Test
    fun `an equalizer runs on across the cut without a click`() {
        val rate = 44_100
        val cut = 3 * rate + 777
        val curve = manualCurve(listOf(9f, 0f, 0f, 0f, 0f, 0f, 0f))
        val run = play(part(rate, 0, cut), part(rate, cut, 2 * rate), exclusive = true) { it.setEqualizer(true, curve, 0f) }
        val heard = run.speakers.left()
        fun bend(range: IntRange) = range.maxOf { abs(heard[it - 1] - 2 * heard[it] + heard[it + 1]) }
        assertTrue(bend(cut - 200..cut + 200) < bend(rate..2 * rate) * 1.05f, "a click at the cut")
    }

    @Test
    fun `a song picked while the last one plays out is not skipped`() {
        val picked = song(part(44_100, 0, 44_100))
        val endedOn = mutableListOf<String?>()
        lateinit var engine: DesktopPlaybackEngine
        // Exclusive output closes once the first song's last sound has played out: the pick lands just then.
        val speakers = object : TestSpeakers(exclusive = true) {
            private var picks = 0
            override fun close() {
                if (requestedExclusive && picks++ == 0) engine.load(picked)
                super.close()
            }
        }
        engine = DesktopPlaybackEngine({ endedOn += engine.state.value.song?.videoId }, {}, speakers)
        try {
            engine.load(song(part(44_100, 0, 44_100)))
            val until = System.nanoTime() + 20_000_000_000L
            while (endedOn.isEmpty() || speakers.left().size < 2 * 44_100) {
                assertTrue(System.nanoTime() < until, "timed out")
                Thread.sleep(5)
            }
            Thread.sleep(100)
        } finally {
            engine.shutdown()
        }
        assertEquals(listOf<String?>(picked.videoId), endedOn, "only the picked song's own end moves the queue on")
    }

    @Test
    fun `a song at another rate opens the output again at its own`() {
        val run = play(part(44_100, 0, 2 * 44_100), part(96_000, 0, 2 * 96_000), exclusive = true)
        assertEquals(listOf(44_100, 96_000), run.speakers.opened)
        val heard = run.speakers.left()
        val at = run.speakers.openedAt[1]
        assertTrue(at >= 2 * 44_100, "the first song was cut off")
        for (i in 0 until 2 * 96_000) assertEquals(sample(96_000, i) / 32_768f, heard[at + i], "sample $i")
    }

    @Test
    fun `pure mode leaves every setting that alters samples out, and gives them back`() {
        val rate = 44_100
        val curve = manualCurve(listOf(9f, 0f, 0f, 0f, 0f, 0f, -9f))
        val cut = 2 * rate
        fun settings(engine: DesktopPlaybackEngine) {
            engine.setEqualizer(true, curve, 0.4f)
            engine.setSpatialAudio(true)
            engine.setSkipSilence(true)
            engine.setPlaybackSpeed(1.25f)
            engine.setCrossfadeSeconds(6)
        }
        DesktopPureMode.active.value = true
        val pure = play(part(rate, 0, cut), part(rate, cut, cut), exclusive = true, ::settings).speakers.left()
        for (i in 0 until 2 * cut) assertEquals(sample(rate, i) / 32_768f, pure[i], "sample $i")
        DesktopPureMode.active.value = false
        val shaped = play(part(rate, 0, cut), part(rate, cut, cut), exclusive = true, ::settings).speakers.left()
        assertTrue((rate / 2 until rate).any { abs(shaped[it] - sample(rate, it) / 32_768f) > 0.01f }, "the settings must be back")
    }
}
