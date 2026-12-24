package com.music.bitchord.desktop

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.writeBytes
import kotlin.io.path.writeText
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Cue sheets, DSD and the less common file formats, against files made here. */
class DesktopFormatsTest {
    private val folder = Files.createTempDirectory("brio-formats")

    @AfterTest
    fun cleanUp() {
        folder.toFile().deleteRecursively()
        DesktopDsd.pcmRate.value = DesktopDsd.PcmRate.AUTOMATIC
    }

    private fun decode(file: Path, segment: DesktopCueSheet.Segment? = null, seekUs: Long = 0): Pair<DesktopAudioDecoder, FloatArray> {
        val decoder = DesktopAudioDecoder()
        decoder.open(
            file.toString(),
            requested = DesktopPcmFormat(44_100, 2, bytesPerSample = 4, isFloat = true),
            segment = segment,
        ).getOrThrow()
        if (seekUs > 0) assertTrue(decoder.seek(seekUs))
        val blocks = mutableListOf<FloatArray>()
        while (true) blocks += (decoder.readSamples() ?: break).copyOf(decoder.sampleCount)
        val all = FloatArray(blocks.sumOf { it.size })
        var at = 0
        blocks.forEach { it.copyInto(all, at); at += it.size }
        return decoder to all
    }

    /** 16-bit stereo where every frame's value says which frame it is. */
    private fun countingWav(name: String, frames: Int): Path {
        val data = ByteBuffer.allocate(44 + frames * 4).order(ByteOrder.LITTLE_ENDIAN)
        data.put("RIFF".toByteArray()).putInt(36 + frames * 4).put("WAVEfmt ".toByteArray()).putInt(16)
        data.putShort(1).putShort(2).putInt(44_100).putInt(44_100 * 4).putShort(4).putShort(16)
        data.put("data".toByteArray()).putInt(frames * 4)
        repeat(frames) { data.putShort((it % 30_000).toShort()).putShort((it / 30_000).toShort()) }
        return folder.resolve(name).also { it.writeBytes(data.array()) }
    }

    /** A DSD64 .dsf holding a 1 kHz tone, made with a plain second-order modulator. */
    private fun dsf(name: String, seconds: Int = 1): Path {
        val rate = 2_822_400
        val block = 4096
        val blocks = (rate * seconds / 8 + block - 1) / block
        val bits = ByteArray(blocks * block)
        var first = 0.0
        var second = 0.0
        for (i in 0 until rate * seconds) {
            val input = 0.4 * sin(2 * PI * 1_000 * i / rate)
            val out = if (second >= 0) 1.0 else -1.0
            first += input - out
            second += first - 2 * out
            if (out > 0) bits[i / 8] = (bits[i / 8].toInt() or (1 shl (i % 8))).toByte()
        }
        val out = ByteBuffer.allocate(92 + blocks * block * 2).order(ByteOrder.LITTLE_ENDIAN)
        out.put("DSD ".toByteArray()).putLong(28).putLong(out.capacity().toLong()).putLong(0)
        out.put("fmt ".toByteArray()).putLong(52).putInt(1).putInt(0).putInt(2).putInt(2).putInt(rate).putInt(1)
        out.putLong(rate.toLong() * seconds).putInt(block).putInt(0)
        out.put("data".toByteArray()).putLong(12L + blocks * block * 2)
        for (b in 0 until blocks) repeat(2) { out.put(bits, b * block, block) }
        return folder.resolve(name).also { it.writeBytes(out.array()) }
    }

    @Test
    fun `a cue sheet is read, quotes, frames and all`() {
        val sheet = DesktopCueSheet.parse(
            """
            REM GENRE Test
            PERFORMER "The Band"
            TITLE "The Album"
            FILE "Some Album.wav" WAVE
              TRACK 01 AUDIO
                TITLE "One"
                INDEX 01 00:00:00
              TRACK 02 AUDIO
                TITLE "Two"
                PERFORMER "Guest"
                INDEX 00 00:01:70
                INDEX 01 00:02:10
              TRACK 03 AUDIO
                INDEX 01 101:00:00
            """.trimIndent(),
        ).single()

        assertEquals("Some Album.wav", sheet.file)
        assertEquals("The Album" to "The Band", sheet.album to sheet.albumArtist)
        assertEquals(listOf(0L, 160L, 454_500L), sheet.tracks.map { it.start })
        assertEquals(listOf(160L, 454_500L, null), sheet.tracks.map { it.end })
        assertEquals(listOf(null, "Guest", null), sheet.tracks.map { it.artist })
        assertNull(DesktopCueSheet.frames("00:61:00"))
        assertTrue(DesktopCueSheet.parse("not a cue sheet\nINDEX 01 xx").isEmpty())
    }

    @Test
    fun `one album file with a cue sheet is listed and played as its songs, sample for sample`() {
        val frames = 44_100 * 6
        val album = countingWav("Album.wav", frames)
        folder.resolve("Album.cue").writeText(
            """
            PERFORMER "Band"
            TITLE "Whole"
            FILE "Album.wav" WAVE
              TRACK 01 AUDIO
                TITLE "One"
                INDEX 01 00:00:00
              TRACK 02 AUDIO
                TITLE "Two"
                INDEX 01 00:02:10
              TRACK 03 AUDIO
                TITLE "Three"
                INDEX 01 00:04:33
            """.trimIndent(),
        )

        val songs = DesktopLocalMusic.songsFrom(listOf(folder))
        assertEquals(listOf("One", "Two", "Three"), songs.map { it.title })
        assertEquals(listOf("0:02", "0:02", "0:01"), songs.map { it.durationText })
        assertEquals(3, songs.map { it.videoId }.distinct().size)
        assertEquals(setOf("Whole"), songs.map { it.albumName }.toSet())
        assertTrue(songs.none(DesktopDownloadManager::delete), "one song must never delete the album")
        assertTrue(Files.exists(album))

        val whole = decode(album).also { it.first.close() }.second
        assertEquals(frames * 2, whole.size)
        val parts = songs.map { song ->
            decode(album, DesktopCueSheet.segmentOf(song.videoId)).also { it.first.close() }.second
        }
        assertContentEquals(whole, parts.reduce { all, part -> all + part }, "the songs must add up to the album exactly")
        assertEquals((2 * 75 + 10) * 588 * 2, parts[0].size)

        // Seeking inside a song counts from the song's own start, and still stops at its end.
        val (decoder, tail) = decode(album, DesktopCueSheet.segmentOf(songs[1].videoId), seekUs = 1_000_000)
        assertContentEquals(parts[1].copyOfRange(44_100 * 2, parts[1].size), tail)
        assertTrue(abs((2 * 75 + 23) * 1_000_000L / 75 - decoder.durationUs!!) <= 1)
        decoder.close()
    }

    @Test
    fun `a sheet naming a wav finds the flac it became, and single-song sheets change nothing`() {
        val file = TestAudio.write(folder.resolve("Live.flac"), "flac", "flac", seconds = 4)
        val cue = folder.resolve("Live.cue")
        cue.writeText("FILE \"Live.wav\" WAVE\nTRACK 01 AUDIO\nINDEX 01 00:00:00\nTRACK 02 AUDIO\nINDEX 01 00:02:00\n")
        assertEquals(listOf("Track 1", "Track 2"), DesktopLocalMusic.songsFrom(listOf(folder)).map { it.title })
        // Sample-exact out of a compressed file too.
        val whole = decode(file).also { it.first.close() }.second
        val second = decode(file, DesktopCueSheet.Segment(150, null)).also { it.first.close() }.second
        assertContentEquals(whole.copyOfRange(44_100 * 2 * 2, whole.size), second)

        cue.writeText("FILE \"Live.wav\" WAVE\nTRACK 01 AUDIO\nINDEX 01 00:00:00\n")
        assertEquals(listOf("Live"), DesktopLocalMusic.songsFrom(listOf(folder)).map { it.title })
    }

    @Test
    fun `DSD is named by its real rate and always turned into PCM, at the rate asked for`() {
        val file = dsf("Tone.dsf")
        val song = DesktopLocalMusic.songsFrom(listOf(file)).single()
        assertEquals("DSD64" to 2_822_400, song.localFormat to song.localSampleRateHz)

        for ((limit, expected) in listOf(
            DesktopDsd.PcmRate.AUTOMATIC to 176_400, DesktopDsd.PcmRate.FULL to 352_800, DesktopDsd.PcmRate.HZ_176 to 176_400, DesktopDsd.PcmRate.HZ_88 to 88_200,
        )) {
            DesktopDsd.pcmRate.value = limit
            val (decoder, samples) = decode(file)
            assertEquals(expected, decoder.outputFormat.sampleRate)
            assertEquals("DSD64", decoder.measuredFormat?.codecLabel)
            assertTrue(abs(samples.size / 2 - expected) < expected / 50, "$limit gave ${samples.size / 2} frames")
            assertTrue(abs(level(samples, expected, 1_000.0) - 0.4) < 0.02, "the tone came out at ${level(samples, expected, 1_000.0)}")
            // The verdict on screen must never call it untouched.
            assertTrue(DesktopAudioPipeline(sourceFormat = decoder.measuredFormat).fidelity().deductions.any { "DSD" in it.label })
            decoder.close()
        }
        assertNull(DesktopDsd.name(352_800), "PCM at a DSD-like rate is not DSD")
    }

    /** How loud [hz] is in the left channel, away from the edges. */
    private fun level(samples: FloatArray, rate: Int, hz: Double): Double {
        val from = rate / 10
        val count = rate / 2
        var sine = 0.0
        var cosine = 0.0
        for (i in from until from + count) {
            sine += samples[i * 2] * sin(2 * PI * hz * i / rate)
            cosine += samples[i * 2] * kotlin.math.cos(2 * PI * hz * i / rate)
        }
        return 2 * sqrt(sine * sine + cosine * cosine) / count
    }

    @Test
    fun `lossless files of every kind open under their own name`() {
        val files = mapOf(
            "WavPack" to TestAudio.write(folder.resolve("a.wv"), "wv", "wavpack"),
            "ALAC" to TestAudio.write(folder.resolve("b.m4a"), "ipod", "alac"),
            "FLAC" to TestAudio.write(folder.resolve("c.flac"), "flac", "flac"),
        )
        for ((name, file) in files) {
            val (decoder, samples) = decode(file)
            assertEquals(name, decoder.measuredFormat?.codecLabel)
            assertTrue(decoder.measuredFormat!!.isLossless, name)
            assertTrue(samples.any { abs(it) > 0.1f }, name)
            decoder.close()
        }
        assertEquals(emptyList(), DesktopCodecs.missing())
    }
}
