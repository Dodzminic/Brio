package com.music.bitchord.desktop

import com.music.bitchord.data.model.Song
import org.junit.Assume.assumeTrue
import java.nio.file.Files
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

/** DSD on its way out: the rate it becomes PCM at, and DoP, bit for bit or not at all. */
class DesktopDsdTest {
    private val folder = Files.createTempDirectory("brio-dsd").toFile()
    private val both = listOf("16-bit", "24-bit")
    private fun formats(vararg rates: Int) = rates.associateWith { both }
    private val realtek = formats(44_100, 48_000, 88_200, 96_000, 176_400, 192_000)
    private val dac = formats(44_100, 48_000, 88_200, 96_000, 176_400, 192_000, 352_800, 384_000, 705_600, 768_000)

    private fun out(exclusive: Boolean, formats: Map<Int, List<String>>? = realtek, mix: Int? = 48_000) =
        DesktopDsd.Output("dac", exclusive, formats, mix)

    @BeforeTest
    fun start() = reset()

    @AfterTest
    fun reset() {
        if (DesktopAudioDevices.selected.value != DesktopAudioDevices.SYSTEM_DEFAULT) {
            DesktopAudioDevices.setDopUpTo(0)
            DesktopAudioDevices.select(DesktopAudioDevices.SYSTEM_DEFAULT)
        }
        DesktopDsd.pcmRate.value = DesktopDsd.PcmRate.AUTOMATIC
        DesktopOutputFormats.ask = DesktopWindowsAudio::probe
        DesktopAudioDevices.systemChanged()
        folder.listFiles()?.forEach { it.delete() }
    }

    private fun rates(rate: DesktopDsd.PcmRate, output: DesktopDsd.Output) =
        listOf(64, 128, 256, 512).map { DesktopDsd.plan(it * 44_100, "dsd_lsbf_planar", 2, rate, output).sampleRate }

    @Test
    fun `every DSD rate gets one the output takes`() {
        val auto = DesktopDsd.PcmRate.AUTOMATIC
        val full = DesktopDsd.PcmRate.FULL
        assertEquals(List(4) { 176_400 }, rates(auto, out(true)))
        assertEquals(List(4) { 176_400 }, rates(auto, out(true, dac)), "no higher than holds the music")
        assertEquals(List(4) { 176_400 }, rates(full, out(true)), "a device that stops at 192 kHz")
        assertEquals(listOf(352_800, 705_600, 705_600, 705_600), rates(full, out(true, dac)))
        assertEquals(List(4) { 88_200 }, rates(auto, out(true, formats(44_100, 48_000, 88_200, 96_000))))
        assertEquals(List(4) { 44_100 }, rates(full, out(true, formats(44_100, 48_000))))
        assertEquals(List(4) { 192_000 }, rates(auto, out(true, formats(48_000, 96_000, 192_000))), "only the other family")
        assertEquals(List(4) { 88_200 }, rates(DesktopDsd.PcmRate.HZ_88, out(true)))
        assertEquals(List(4) { 176_400 }, rates(DesktopDsd.PcmRate.HZ_176, out(true, dac)))
        // Shared: Windows converts to its own rate, so no more than that is made, and never what it refuses.
        assertEquals(List(4) { 88_200 }, rates(auto, out(false)))
        assertEquals(List(4) { 176_400 }, rates(auto, out(false, dac, mix = 192_000)))
        assertEquals(List(4) { 176_400 }, rates(auto, out(false, null, mix = null)))
        assertEquals(List(4) { 352_800 }, rates(full, out(false, dac)))
        assertEquals(List(4) { 176_400 }, rates(auto, out(true, null, null)), "a device that would not answer")
        assertEquals(192_000, DesktopDsd.plan(64 * 48_000, "dsd_msbf", 2, auto, out(true)).sampleRate, "48 kHz DSD keeps its family")
    }

    @Test
    fun `a rate that was not given is explained`() {
        val refused = DesktopDsd.plan(128 * 44_100, "dsd_msbf", 2, DesktopDsd.PcmRate.FULL, out(true))
        assertTrue("705.6 kHz" in refused.note!! && "176.4 kHz" in refused.note!!, refused.note)
        assertTrue("Windows" in DesktopDsd.plan(128 * 44_100, "dsd_msbf", 2, DesktopDsd.PcmRate.FULL, out(false)).note!!)
        assertNull(DesktopDsd.plan(64 * 44_100, "dsd_msbf", 2, DesktopDsd.PcmRate.FULL, out(true, dac)).note)
        assertNull(DesktopDsd.plan(512 * 44_100, "dsd_msbf", 2, DesktopDsd.PcmRate.AUTOMATIC, out(true)).note)
    }

    @Test
    fun `DoP is used only when everything it needs is there`() {
        val ready = out(true, dac).copy(dopUpTo = 128)
        fun plan(o: DesktopDsd.Output, times: Int = 64, codec: String = "dsd_msbf", channels: Int = 2) =
            DesktopDsd.plan(times * 44_100, codec, channels, DesktopDsd.PcmRate.AUTOMATIC, o)
        assertEquals(176_400 to true, plan(ready).let { it.sampleRate to it.dop })
        assertEquals(352_800 to true, plan(ready, 128).let { it.sampleRate to it.dop })
        assertFalse(plan(ready.copy(dopUpTo = 0)).dop, "off until turned on, whatever PCM the device takes")
        assertNull(plan(ready.copy(dopUpTo = 0)).note)
        for ((name, no) in mapOf(
            "too high" to plan(ready, 256), "shared" to plan(ready.copy(exclusive = false)), "quieter" to plan(ready.copy(volume = 0.5f)),
            "faster" to plan(ready.copy(speed = 1.25f)), "failed" to plan(ready.copy(dopFailed = "it refused")),
            "DST" to plan(ready, codec = "dst"), "mono" to plan(ready, channels = 1), "unasked" to plan(ready.copy(formats = null)),
            "no such rate" to plan(ready.copy(formats = realtek), 128), "16-bit" to plan(ready.copy(formats = mapOf(176_400 to listOf("16-bit")))),
        )) {
            assertFalse(no.dop, name)
            assertTrue(no.note!!.startsWith("DoP not used: "), name)
        }
    }

    private fun decode(path: String, dop: Boolean, seekUs: Long = 0): Pair<DesktopAudioDecoder, FloatArray> {
        val decoder = DesktopAudioDecoder()
        decoder.open(path, requested = DesktopPcmFormat(44_100, 2, 4, true), dsd = { source ->
            DesktopDsd.plan(source.sampleRateHz!!, source.codec, source.channels, DesktopDsd.pcmRate.value, out(true, dac).copy(dopUpTo = if (dop) 256 else 0))
        }).getOrThrow()
        if (seekUs > 0) assertTrue(decoder.seek(seekUs))
        var all = FloatArray(0)
        val blocks = mutableListOf<FloatArray>()
        while (true) blocks += (decoder.readSamples() ?: break).copyOf(decoder.sampleCount)
        all = FloatArray(blocks.sumOf { it.size })
        var at = 0
        blocks.forEach { it.copyInto(all, at); at += it.size }
        return decoder to all
    }

    /** Checks that [samples] carry the file's own bytes from [firstByte] on, two to a frame. */
    private fun check(samples: FloatArray, firstByte: Int, frames: Int, name: String) {
        for (f in 0 until frames) for (side in 0..1) {
            val word = TestDsd.word(samples[f * 2 + side])
            val at = firstByte + f * 2
            val marker = word shr 16
            // Not assertEquals: a message made for each of a million frames takes longer than the check.
            if (word and 0xFFFF != ((TestDsd.byteAt(side, at) shl 8) or TestDsd.byteAt(side, at + 1))) fail("$name frame $f side $side is not the file's")
            if (marker != 0x05 && marker != 0xFA) fail("$name frame $f has no marker")
            if (f > 0 && marker == TestDsd.word(samples[f * 2 - 2 + side]) shr 16) fail("$name frame $f repeats its marker")
        }
    }

    @Test
    fun `DoP carries every bit of every file, seeks included`() {
        for (times in listOf(64, 128, 256)) for (kind in listOf("dsf", "dff")) {
            val file = folder.resolve("t$times.$kind")
            // An odd byte count, so packets do not split evenly into frames.
            val bytes = if (kind == "dsf") 4096 * 12 * times / 64 else 50_001 * times / 64
            if (kind == "dsf") TestDsd.dsf(file, times, bytes / 4096) else TestDsd.dff(file, times, bytes)
            val (decoder, all) = decode(file.path, dop = true)
            assertEquals(44_100 * times / 16, decoder.outputFormat.sampleRate)
            assertTrue(decoder.outputFormat.dop)
            assertEquals(bytes / 2, all.size / 2, "$kind $times length")
            check(all, 0, all.size / 2, "$kind $times")
            decoder.close()
            val rate = decoder.outputFormat.sampleRate
            val (sought, rest) = decode(file.path, dop = true, seekUs = 60_000)
            val from = bytes / 2 - rest.size / 2
            assertTrue(abs(from - rate * 60L / 1000) <= 2, "$kind $times landed at $from")
            // A frame may start on either byte of a pair; which one is told by the first frame.
            val first = (from * 2 - 1..from * 2 + 1).first { at -> at >= 0 && (TestDsd.byteAt(0, at) shl 8 or TestDsd.byteAt(0, at + 1)) == TestDsd.word(rest[0]) and 0xFFFF }
            check(rest, first, rest.size / 2 - 1, "$kind $times after a seek")
            sought.close()
        }
    }

    @Test
    fun `all four DSD rates decode in both file kinds at every setting`() {
        for (times in listOf(64, 128, 256, 512)) for (kind in listOf("dsf", "dff")) for (rate in DesktopDsd.PcmRate.entries) {
            DesktopDsd.pcmRate.value = rate
            val file = folder.resolve("p$times.$kind")
            if (kind == "dsf") TestDsd.dsf(file, times, 8 * times / 64) else TestDsd.dff(file, times, 4096 * 8 * times / 64)
            val (decoder, samples) = decode(file.path, dop = false)
            val hz = decoder.outputFormat.sampleRate
            assertTrue(hz in dac, "$kind $times $rate gave $hz")
            assertEquals("DSD$times", decoder.measuredFormat?.codecLabel)
            val seconds = 4096.0 * 8 * 8 / (64 * 44_100)
            assertTrue(abs(samples.size / 2 - hz * seconds) < hz * 0.004, "$kind $times $rate lasted ${samples.size / 2} of ${hz * seconds}")
            decoder.close()
        }
    }

    @Test
    fun `DST is lossless, named as DSD, and its decoder is there`() {
        val dst = DesktopStreamFormat("dst", sampleRateHz = 2_822_400, bitDepth = 1, channels = 2)
        assertTrue(dst.isLossless)
        val shown = dst.nerdSnapshot(null)
        assertTrue(shown.isLossless && shown.isHiRes)
        assertEquals("DSD64", com.music.bitchord.data.NerdStats.codecLabel(shown.mimeType))
        assertTrue(DesktopCodecs.canDecode("dst"))
        assertFalse(DesktopAudioPipeline(sourceFormat = dst, outputApi = "x").lossySource)
    }

    @Test
    fun `what a device was set up for is kept with it, and nonsense is off`() {
        val kept = OutputDeviceSettings.decode(OutputDeviceSettings.encode(mapOf("a" to OutputDeviceSettings(exclusive = true, dopUpTo = 128))))
        assertEquals(128, kept["a"]?.dopUpTo)
        assertEquals(true, kept["a"]?.exclusive)
        assertNull(OutputDeviceSettings.decode("a\ttrue\t\t\t1000")["a"]?.dopUpTo)
        assertNull(OutputDeviceSettings.decode("a\ttrue\t\t")["a"]?.dopUpTo, "lines from before it existed")
    }

    // The real engine, on speakers that keep what they were handed.

    private class Line(exclusive: Boolean, private val refuseDop: Boolean = false) : DesktopAudioSink() {
        class Opening(val format: DesktopPcmFormat, val from: Int)
        private val inner = exclusive
        val openings = java.util.concurrent.CopyOnWriteArrayList<Opening>()
        val heard = java.util.Collections.synchronizedList(ArrayList<Float>())
        val gains = java.util.Collections.synchronizedSet(HashSet<Float>())
        @Volatile private var up = false
        @Volatile private var played = 0L
        override val wantsExclusive get() = inner
        override val isOpen get() = up
        override fun isUsingSelection(id: String) = up
        override fun open(requested: DesktopPcmFormat): Result<DesktopPcmFormat> {
            if (requested.dop && refuseDop) return Result.failure(IllegalStateException("the device refused it"))
            requestedExclusive = inner
            format = requested
            openings += Opening(requested, heard.size)
            up = true
            return Result.success(requested)
        }
        @Volatile var lost = false
        override val lostMillis get() = if (lost) 10L else 0L
        override fun close() { up = false; lost = false }
        override fun writeRaw(samples: FloatArray, count: Int): Int {
            synchronized(heard) { for (i in 0 until count) heard += samples[i] }
            if (format.dop) gains += gain
            played += count / format.channels
            Thread.sleep(count * 250L / (format.sampleRate * format.channels))
            return count * 4
        }
        override fun framesPlayed() = played
        fun part(index: Int): FloatArray = synchronized(heard) {
            heard.subList(openings[index].from, openings.getOrNull(index + 1)?.from ?: heard.size).toFloatArray()
        }
    }

    private fun setUpDac(upTo: Int) {
        assumeTrue(DesktopPlatform.isWindows)
        DesktopOutputFormats.ask = { DesktopWindowsAudio.Capabilities(null, 48_000, 2, dac) }
        DesktopAudioDevices.systemChanged()
        DesktopAudioDevices.select("test-dac")
        DesktopAudioDevices.setDopUpTo(upTo)
    }

    private fun song(path: String) = Song(videoId = "test:$path", title = path, artist = "Test", thumbnailUrl = null, localPath = path)

    private fun run(line: Line, act: (DesktopPlaybackEngine, () -> Boolean, (String, () -> Boolean) -> Unit) -> Unit) {
        var ended = false
        val engine = DesktopPlaybackEngine({ ended = true }, {}, line)
        try {
            act(engine, { ended }) { what, done ->
                val until = System.nanoTime() + 20_000_000_000L
                while (!done()) {
                    assertTrue(System.nanoTime() < until, "timed out: $what; ${engine.state.value.error}")
                    Thread.sleep(3)
                }
            }
        } finally {
            engine.shutdown()
        }
    }

    /** The DSD in what was heard, without the silence that leads it in and out. */
    private fun payload(heard: FloatArray): FloatArray {
        val from = heard.indexOfFirst { it != 0f }
        return heard.copyOfRange(from, heard.indexOfLast { it != 0f } + 1)
    }

    @Test
    fun `a DoP song reaches the output untouched whatever effects are on`() {
        setUpDac(128)
        val file = TestDsd.dsf(folder.resolve("a.dsf"), 64, 60)
        val line = Line(exclusive = true)
        run(line) { engine, ended, wait ->
            engine.setEqualizer(true, com.music.bitchord.playback.manualCurve(listOf(9f, 0f, 0f, 0f, 0f, 0f, 0f)), 0.5f)
            engine.setSpatialAudio(true)
            engine.setSkipSilence(true)
            engine.setCrossfadeSeconds(6)
            engine.load(song(file.path))
            wait("playing") { engine.state.value.positionMs > 0 }
            val pipeline = engine.pipeline()
            assertTrue(pipeline.dop)
            assertTrue(pipeline.processing().isEmpty(), pipeline.processing().toString())
            wait("the end", ended)
        }
        assertEquals(listOf(176_400), line.openings.map { it.format.sampleRate })
        val sent = payload(line.part(0))
        assertEquals(60 * 2048, sent.size / 2)
        check(sent, 0, sent.size / 2, "engine")
        assertTrue(line.part(0).indexOfFirst { it != 0f } >= 176_400 / 5 * 2, "led in by silence")
        assertEquals(setOf(1f), line.gains.toSet())
    }

    @Test
    fun `turning the volume down leaves DoP for PCM at the same place`() {
        setUpDac(128)
        val file = TestDsd.dsf(folder.resolve("a.dsf"), 64, 700)
        val line = Line(exclusive = true)
        run(line) { engine, _, wait ->
            engine.load(song(file.path))
            wait("playing") { engine.state.value.positionMs > 500 }
            engine.setVolume(0.5f)
            wait("PCM") { line.openings.any { !it.format.dop } && engine.pipeline().sourceFormat != null && !engine.pipeline().dop }
            val at = engine.state.value.positionMs
            assertTrue(at in 500..6_000, "went on from $at")
            wait("going on") { engine.state.value.positionMs > at + 200 }
            val pipeline = engine.pipeline()
            assertTrue("volume" in pipeline.dsdNote!!, pipeline.dsdNote)
            assertEquals(0.5f, pipeline.appVolume)
        }
        assertEquals(listOf(true, false), line.openings.map { it.format.dop })
    }

    @Test
    fun `a DAC that refuses DoP gets PCM, and is told why`() {
        setUpDac(128)
        val file = TestDsd.dsf(folder.resolve("a.dsf"), 128, 400)
        val line = Line(exclusive = true, refuseDop = true)
        run(line) { engine, _, wait ->
            engine.load(song(file.path))
            wait("playing as PCM") { engine.state.value.positionMs > 200 }
            assertTrue("the device refused it" in engine.pipeline().dsdNote!!)
            assertNull(engine.state.value.error)
        }
        assertEquals(listOf(false to 176_400), line.openings.map { it.format.dop to it.format.sampleRate })
    }

    @Test
    fun `a DAC pulled out mid-song goes on as PCM from the same place`() {
        setUpDac(128)
        val file = TestDsd.dsf(folder.resolve("a.dsf"), 64, 700)
        val line = Line(exclusive = true)
        run(line) { engine, _, wait ->
            engine.load(song(file.path))
            wait("playing") { engine.state.value.positionMs > 500 }
            line.lost = true
            wait("PCM") { !line.openings.last().format.dop }
            val at = engine.state.value.positionMs
            wait("going on") { engine.state.value.positionMs > at + 200 }
            assertTrue(at in 400..6_000, "went on from $at")
            assertTrue("stopped taking it" in engine.pipeline().dsdNote!!)
        }
    }

    @Test
    fun `seeking, pausing and leaving DoP for PCM keep the bits and the order`() {
        setUpDac(128)
        val first = TestDsd.dff(folder.resolve("a.dff"), 64, 353_000)
        val second = TestAudio.write(folder.resolve("b.flac").toPath(), "flac", "flac", seconds = 2)
        val line = Line(exclusive = true)
        run(line) { engine, ended, wait ->
            engine.load(song(first.path))
            engine.prepareNext(song(second.toString()))
            wait("playing") { engine.state.value.positionMs > 100 }
            engine.pause()
            wait("let go") { !line.isOpen }
            engine.play()
            wait("again") { line.isOpen && engine.state.value.isPlaying }
            engine.seekTo(500)
            wait("sought") { engine.state.value.positionMs in 500..5_000 }
            wait("the end", ended)
        }
        val formats = line.openings.map { it.format.dop to it.format.sampleRate }
        assertEquals(listOf(true to 176_400, true to 176_400, false to 44_100), formats)
        for (part in 0..1) for (sample in line.part(part)) {
            val marker = TestDsd.word(sample) shr 16
            assertTrue(sample == 0f || marker == 0x05 || marker == 0xFA, "sound went out as DSD")
        }
    }

    @Test
    fun `another device mid-song gets a rate of its own`() {
        assumeTrue(DesktopPlatform.isWindows)
        DesktopOutputFormats.ask = { id -> DesktopWindowsAudio.Capabilities(null, 48_000, 2, if (id == "small") formats(44_100, 48_000, 88_200) else realtek) }
        DesktopAudioDevices.systemChanged()
        DesktopAudioDevices.select("big")
        val file = TestDsd.dsf(folder.resolve("a.dsf"), 256, 2_800)
        val line = Line(exclusive = true)
        run(line) { engine, _, wait ->
            engine.load(song(file.path))
            wait("playing") { engine.state.value.positionMs > 300 }
            DesktopAudioDevices.select("small")
            wait("the other rate") { line.openings.last().format.sampleRate == 88_200 }
            wait("going on") { engine.state.value.positionMs > 500 && engine.state.value.isPlaying }
            assertNull(engine.state.value.error)
        }
        assertEquals(176_400, line.openings.first().format.sampleRate)
    }

    @Test
    fun `the readout keeps the source, the conversion and the output apart`() {
        val dsd = DesktopStreamFormat("dsd_lsbf_planar", sampleRateHz = 5_644_800, bitDepth = 1, channels = 2)
        val pcm = DesktopAudioPipeline(
            sourceFormat = dsd, measuredPcm = dsd, decodedSampleRateHz = 176_400, decodedChannels = 2, outputSampleRateHz = 176_400, outputChannels = 2,
            outputBytesPerSample = 4, outputIsFloat = false, outputApi = "WASAPI Exclusive", device = DesktopWindowsAudio.DeviceFormat(176_400, 24, false, exclusive = true, containerBytes = 4),
        )
        assertEquals("PCM · 24-bit · 176.4 kHz · WASAPI Exclusive", pcm.outputLine)
        assertEquals("No, DSD is converted to PCM", pcm.bitPerfect)
        assertEquals(PathState.CONVERSION, pcm.state())
        val dop = pcm.copy(dop = true)
        assertEquals("DSD over PCM (DoP) · 176.4 kHz · WASAPI Exclusive", dop.outputLine)
        assertEquals("Not verified", dop.bitPerfect)
        assertEquals(PathState.UNVERIFIED, dop.state())
        assertEquals(99, dop.score())
        assertNotNull(dop.stateDetail()).let { assertTrue("DAC" in it) }
        assertNull(DesktopAudioPipeline().bitPerfect)
    }
}
