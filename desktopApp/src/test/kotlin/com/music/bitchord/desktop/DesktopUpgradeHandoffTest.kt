package com.music.bitchord.desktop

import com.music.bitchord.data.NerdStats
import com.music.bitchord.data.model.Song
import kotlinx.coroutines.runBlocking
import java.io.DataOutputStream
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * A quality upgrade in the middle of a song, through the real engine and decoder: two files stand
 * for the two copies, and the samples that would reach Windows are checked against the music.
 */
class DesktopUpgradeHandoffTest {

    /** Takes samples at ten times the speed of a real device, and keeps them. */
    private class Speakers(private val exclusive: Boolean) : DesktopAudioSink() {
        val opened = mutableListOf<Int>()
        private var heard = FloatArray(1 shl 22)
        @Volatile private var count = 0
        private var up = false

        override val wantsExclusive get() = exclusive
        override val isOpen get() = up
        override fun isUsingSelection(id: String) = up
        override fun open(requested: DesktopPcmFormat): Result<DesktopPcmFormat> {
            requestedExclusive = exclusive
            format = requested
            opened += requested.sampleRate
            up = true
            return Result.success(requested)
        }
        override fun writeRaw(samples: FloatArray, count: Int): Int {
            if (this.count + count > heard.size) heard = heard.copyOf(heard.size * 2)
            System.arraycopy(samples, 0, heard, this.count, count)
            this.count += count
            Thread.sleep(count * 100L / (format.sampleRate * format.channels))
            return count * 4
        }
        override fun framesPlayed() = (count / format.channels).toLong()
        fun left() = FloatArray(count / 2) { heard[it * 2] }
    }

    private val before = DesktopQualityUpgrade.mode.value
    private val files = mutableListOf<File>()

    @BeforeTest
    fun seamless() {
        DesktopQualityUpgrade.mode.value = QualityUpgrade.AUTOMATIC
    }

    @AfterTest
    fun restore() {
        DesktopQualityUpgrade.mode.value = before
        files.forEach { it.delete() }
    }

    /** Music that never repeats: gliding tones, so any skip, repeat or step shows. */
    private fun music(t: Double): Double =
        if (t < 0) 0.0 else {
            0.2 * sin(2 * PI * (220 * t + 9 * sin(0.7 * t))) +
                0.15 * sin(2 * PI * (523 * t + 40 * sin(0.31 * t))) +
                0.1 * sin(2 * PI * (1_190 * t + 75 * sin(0.53 * t)))
        }

    private fun other(t: Double): Double = 0.3 * sin(2 * PI * (330 * t + 60 * sin(0.9 * t))) + 0.1 * sin(2 * PI * 1_400 * t)

    /** An ID3 tag with a ReplayGain entry, in front of the music. */
    private fun replayGainTag(db: Int): ByteArray {
        val text = "\u0000REPLAYGAIN_TRACK_GAIN\u0000$db.00 dB".toByteArray(Charsets.ISO_8859_1)
        val out = java.nio.ByteBuffer.allocate(20 + text.size)
        out.put("ID3".toByteArray()).put(3).put(0).put(0).putInt(10 + text.size)
        out.put("TXXX".toByteArray()).putInt(text.size).putShort(0).put(text)
        return out.array()
    }

    private fun wav(rate: Int, seconds: Int, level: Double = 1.0, gainDb: Int? = null, wave: (Double) -> Double): File {
        val file = File.createTempFile("brio-handoff", ".wav").also { files += it }
        val frames = rate * seconds
        val tag = gainDb?.let(::replayGainTag) ?: ByteArray(0)
        val pcm = java.nio.ByteBuffer.allocate(tag.size + 44 + frames * 4).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        pcm.put(tag)
        pcm.put("RIFF".toByteArray()).putInt(36 + frames * 4).put("WAVEfmt ".toByteArray()).putInt(16)
        pcm.putShort(1).putShort(2).putInt(rate).putInt(rate * 4).putShort(4).putShort(16)
        pcm.put("data".toByteArray()).putInt(frames * 4)
        for (i in 0 until frames) {
            val value = (wave(i.toDouble() / rate) * level * 32_767).toInt().toShort()
            pcm.putShort(value).putShort(value)
        }
        DataOutputStream(file.outputStream()).use { it.write(pcm.array()) }
        return file
    }

    private fun waitFor(what: String, seconds: Int = 20, met: () -> Boolean) {
        val until = System.nanoTime() + seconds * 1_000_000_000L
        while (!met()) {
            assertTrue(System.nanoTime() < until, "timed out waiting for $what")
            Thread.sleep(5)
        }
    }

    private class Run(val speakers: Speakers, val upgraded: Boolean, val levelingDb: Float?, val resampling: Boolean)

    /** Plays [first], offers [second] as an automatic upgrade, and records past the handover. */
    private fun upgrade(
        first: File,
        second: File,
        exclusive: Boolean = false,
        seekMs: Long? = null,
    ): Run {
        val speakers = Speakers(exclusive)
        val engine = DesktopPlaybackEngine({}, {}, speakers)
        try {
            val song = Song(videoId = "test:${first.name}", title = "Test", artist = "Test", thumbnailUrl = null, localPath = first.path)
            engine.load(song)
            waitFor("the first copy") { engine.state.value.positionMs > 500 }
            val better = DesktopStream(second.path, DesktopStreamFormat(codec = "flac"), sourceId = "better")
            val offer = Thread {
                runBlocking { engine.swapStream(song, better, engine.state.value.positionMs, automatic = true) }
            }.apply { start() }
            if (seekMs != null) engine.seekTo(seekMs)
            offer.join(40_000)
            val from = engine.state.value.positionMs
            // Long enough for a copy that was accepted to be handed over and the overlap to finish.
            waitFor("the song to play on") { engine.state.value.positionMs > from + 14_000 }
            return Run(
                speakers,
                engine.state.value.streamSourceId == "better",
                engine.pipeline().levelingDb,
                engine.pipeline().resampling,
            )
        } finally {
            engine.shutdown()
        }
    }

    /** The largest difference between what was played and [expected], both on the output's clock. */
    private fun worst(heard: FloatArray, rate: Int, expected: (Double) -> Double): Double =
        (0 until heard.size - 200).maxOf { abs(heard[it] - expected(it.toDouble() / rate)) }

    /**
     * Nothing skipped, repeated or stepped. The copies meet on a whole sample, so the music may move
     * by half of one (under 0.02 at its steepest); a click or a pop bends the error sharply instead.
     */
    private fun assertUnbroken(run: Run, rate: Int = 48_000) {
        val heard = run.speakers.left()
        val worst = worst(heard, rate, ::music)
        assertTrue(worst < 0.02, "worst error $worst")
        val error = DoubleArray(heard.size - 200) { heard[it] - music(it.toDouble() / rate) }
        val bend = (1 until error.size - 1).maxOf { abs(error[it - 1] - 2 * error[it] + error[it + 1]) }
        assertTrue(bend < 0.002, "a click of $bend")
    }

    @Test
    fun `48k to 44k keeps one output open and plays every moment once`() {
        val run = upgrade(wav(48_000, 60, wave = ::music), wav(44_100, 60, wave = ::music))
        assertTrue(run.upgraded)
        assertTrue(run.resampling, "the readout must say Brio converts the rate")
        assertEquals(listOf(48_000), run.speakers.opened, "the output must not be reopened mid-song")
        assertUnbroken(run)
    }

    @Test
    fun `48k to 96k hi-res joins without a step`() {
        val run = upgrade(wav(48_000, 60, wave = ::music), wav(96_000, 60, wave = ::music))
        assertTrue(run.upgraded)
        assertEquals(listOf(48_000), run.speakers.opened)
        assertUnbroken(run)
    }

    @Test
    fun `a longer lead-in and a louder master are both allowed for`() {
        val late = 0.7331
        val run = upgrade(wav(48_000, 60, wave = ::music), wav(44_100, 60, level = 1.6) { music(it - late) })
        assertTrue(run.upgraded)
        assertUnbroken(run)
        assertEquals(-4.1f, assertNotNull(run.levelingDb), 0.2f)
    }

    @Test
    fun `another recording never takes over`() {
        val run = upgrade(wav(48_000, 60, wave = ::music), wav(44_100, 60, wave = ::other))
        assertTrue(!run.upgraded)
        assertTrue(worst(run.speakers.left(), 48_000, expected = ::music) < 0.001)
    }

    @Test
    fun `an unsure comparison is made again further into the song`() {
        val opening = 18.0
        val run = upgrade(
            wav(48_000, 120, wave = ::music),
            wav(44_100, 120) { if (it < opening) 0.4 * music(it) + 0.6 * other(it) else music(it) },
        )
        assertTrue(run.upgraded)
        assertUnbroken(run)
    }

    @Test
    fun `the badge says how the search ended`() {
        assertEquals(NerdStats.Fallback.LOSSLESS_NEXT, BetterCopy.NEXT_PLAY.badge(losslessWanted = true))
        assertEquals(NerdStats.Fallback.BEST_FOUND, BetterCopy.SETTLED.badge(losslessWanted = true))
        // Not "best found" when the listener asked for less, for a file, or before the answer is in.
        assertEquals(NerdStats.Fallback.STREAM, BetterCopy.SETTLED.badge(losslessWanted = false))
        assertEquals(NerdStats.Fallback.STREAM, BetterCopy.LOOKING.badge(losslessWanted = true))
        assertEquals(NerdStats.Fallback.STREAM, BetterCopy.NOT_SOUGHT.badge(losslessWanted = true))
    }

    @Test
    fun `another length never takes over`() {
        assertTrue(!upgrade(wav(48_000, 60, wave = ::music), wav(44_100, 57, wave = ::music)).upgraded)
    }

    @Test
    fun `an exclusive output is left bit-exact on the copy it started with`() {
        val run = upgrade(wav(48_000, 60, wave = ::music), wav(48_000, 60, wave = ::music), exclusive = true)
        assertTrue(!run.upgraded)
        val worst = worst(run.speakers.left(), 48_000) { (music(it) * 32_767).toInt() / 32_768.0 }
        assertTrue(worst < 1e-6, "worst error $worst")
    }

    @Test
    fun `with the switch off a song never changes copy`() {
        DesktopQualityUpgrade.mode.value = QualityUpgrade.NEXT_TRACK
        assertTrue(!upgrade(wav(48_000, 60, wave = ::music), wav(44_100, 60, wave = ::music)).upgraded)
    }

    @Test
    fun `replay gain tags on the better copy do not move the level mid-song`() {
        val before = DesktopVolumeLeveling.replayGain.value
        DesktopVolumeLeveling.replayGain.value = DesktopVolumeLeveling.Mode.TRACK
        try {
            val plain = wav(48_000, 60, wave = ::music)
            val tagged = wav(44_100, 60, gainDb = -6, wave = ::music)
            val run = upgrade(plain, tagged)
            assertTrue(run.upgraded)
            assertUnbroken(run)
            // The tag is real: the same file is turned down when a song starts on it.
            assertEquals(-6f, assertNotNull(upgrade(tagged, wav(48_000, 60, wave = ::other)).levelingDb))
        } finally {
            DesktopVolumeLeveling.replayGain.value = before
        }
    }

    @Test
    fun `a seek during the upgrade does not lose it`() {
        assertTrue(upgrade(wav(48_000, 90, wave = ::music), wav(44_100, 90, wave = ::music), seekMs = 40_000).upgraded)
    }

    @Test
    fun `the overlap of two aligned copies is never louder than either`() {
        val tail = FloatArray(4_800) { 0.8f }
        val fresh = FloatArray(4_800) { 0.8f }
        val blend = DesktopUpgradeJoin.Blend(tail, 2)
        blend.mix(fresh, fresh.size)
        assertTrue(blend.finished)
        assertTrue(fresh.all { abs(it - 0.8f) < 1e-5 })
    }
}
