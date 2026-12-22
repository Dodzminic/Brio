package com.music.bitchord.desktop

import kotlinx.coroutines.flow.MutableStateFlow
import java.io.DataInputStream
import java.io.DataOutputStream
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max

/** The two pictures of a whole song, both drawn from its own samples. */
internal class SoundPicture(
    /** The highest peak in each slice of time, 0..255. */
    val peaks: ByteArray,
    /** [columns] slices of [ROWS] levels each, lowest frequency first; 0 is [FLOOR_DB], 255 full scale. */
    val levels: ByteArray,
    val sampleRate: Int,
) {
    val columns: Int get() = levels.size / ROWS

    companion object {
        const val ROWS = 128
        const val COLUMNS = 600
        const val SLICES = 1_200
        const val FLOOR_DB = -120.0
    }
}

/**
 * Measures music files on this PC, one at a time in the background, and keeps what it found. The
 * files are only read. A file that changes is measured again.
 */
internal object DesktopSoundReport {
    private val home: Path by lazy {
        val cache = System.getenv("XDG_CACHE_HOME")?.takeIf(String::isNotBlank) ?: "${System.getProperty("user.home")}/.cache"
        Path.of(cache, DesktopDataHome.FOLDER, "sound").also { runCatching { Files.createDirectories(it.resolve("pictures")) } }
    }
    private val index: Path get() = home.resolve("loudness.tsv")

    private val known: ConcurrentHashMap<String, Loudness> by lazy {
        ConcurrentHashMap<String, Loudness>().also { map ->
            runCatching { if (Files.exists(index)) Files.readAllLines(index).forEach { line -> decode(line)?.let { (key, value) -> map[key] = value } } }
        }
    }

    /** Raised with every new result, for whoever shows one. */
    val revision = MutableStateFlow(0)

    /** A library scan under way: how many are done, out of how many. */
    val scan = MutableStateFlow<Pair<Int, Int>?>(null)
    @Volatile private var stopScan = false

    private val worker = Executors.newSingleThreadExecutor { job ->
        Thread(job, "sound-report").apply { isDaemon = true; priority = Thread.MIN_PRIORITY }
    }
    private val waiting = ConcurrentHashMap.newKeySet<String>()

    /** Names a file as it is now, so a changed one is a new one; null when it cannot be read. */
    fun key(file: Path, segment: DesktopCueSheet.Segment?): String? = runCatching {
        val text = "${file.toAbsolutePath()}|${Files.size(file)}|${Files.getLastModifiedTime(file).toMillis()}|${segment ?: ""}"
        UUID.nameUUIDFromBytes(text.toByteArray()).toString()
    }.getOrNull()

    fun loudness(file: Path, segment: DesktopCueSheet.Segment?): Loudness? = key(file, segment)?.let { known[it] }

    fun picture(file: Path, segment: DesktopCueSheet.Segment?): SoundPicture? =
        key(file, segment)?.let { k -> runCatching { readPicture(home.resolve("pictures").resolve("$k.bin")) }.getOrNull() }

    /** Measures [file] when it is its turn, unless that is known already. */
    fun request(file: Path, segment: DesktopCueSheet.Segment?, withPicture: Boolean) {
        val key = key(file, segment) ?: return
        if (known.containsKey(key) && (!withPicture || Files.exists(home.resolve("pictures").resolve("$key.bin")))) return
        if (!waiting.add("$key$withPicture")) return
        worker.execute {
            try { measureAndKeep(file, segment, key, withPicture) { false } } finally { waiting.remove("$key$withPicture") }
        }
    }

    /** Measures every file that has no result yet. Only ever started by the listener. */
    fun scan(files: List<Pair<Path, DesktopCueSheet.Segment?>>) {
        if (scan.value != null) return
        stopScan = false
        scan.value = 0 to files.size
        Thread({
            files.forEachIndexed { at, (file, segment) ->
                if (stopScan) return@forEachIndexed
                key(file, segment)?.takeIf { !known.containsKey(it) }?.let { measureAndKeep(file, segment, it, false) { stopScan } }
                scan.value = at + 1 to files.size
            }
            scan.value = null
        }, "sound-scan").apply { isDaemon = true; priority = Thread.MIN_PRIORITY }.start()
    }

    fun stopScan() { stopScan = true }

    private fun measureAndKeep(file: Path, segment: DesktopCueSheet.Segment?, key: String, withPicture: Boolean, stopped: () -> Boolean) {
        runCatching {
            val (loudness, picture) = measure(file, segment, withPicture, stopped) ?: return
            known[key] = loudness
            synchronized(this) {
                Files.writeString(index, encode(key, loudness) + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND)
                picture?.let { writePicture(home.resolve("pictures").resolve("$key.bin"), it) }
            }
            revision.value++
        }.onFailure { DesktopTrackLog.log("could not measure ${file.fileName}: ${it.message}") }
    }

    /** Reads the whole song with the player's own decoder. Null when stopped or there was no sound in it. */
    fun measure(file: Path, segment: DesktopCueSheet.Segment?, withPicture: Boolean, stopped: () -> Boolean = { false }): Pair<Loudness, SoundPicture?>? {
        val decoder = DesktopAudioDecoder()
        try {
            decoder.open(file.toString(), requested = DesktopPcmFormat(44_100, 2, bytesPerSample = 4, isFloat = true), segment = segment).getOrThrow()
            val rate = decoder.outputFormat.sampleRate
            val meter = LoudnessMeter(rate)
            val painter = if (withPicture) Painter(rate, (decoder.durationUs ?: 0L) * rate / 1_000_000) else null
            var heard = false
            while (true) {
                if (stopped()) return null
                val block = decoder.readSamples() ?: break
                val count = decoder.sampleCount
                if (count > 0) heard = true
                meter.feed(block, count)
                painter?.feed(block, count)
            }
            return if (heard) meter.result() to painter?.finish() else null
        } finally {
            decoder.close()
        }
    }

    /** Draws as the song goes by. [frames] is how long the file says it is. */
    private class Painter(private val rate: Int, frames: Long) {
        private val total = max(frames, rate.toLong())
        private val peaks = FloatArray(SoundPicture.SLICES)
        private val power = DoubleArray(SoundPicture.COLUMNS * SoundPicture.ROWS)
        private val looks = IntArray(SoundPicture.COLUMNS)
        private val fft = DesktopFft(SIZE)
        private val window = FloatArray(SIZE) { (0.5 - 0.5 * cos(2 * PI * it / SIZE)).toFloat() }
        private val ring = FloatArray(SIZE)
        private val re = FloatArray(SIZE)
        private val im = FloatArray(SIZE)
        /** Four looks a column, or every half window in a short song. */
        private val hop = max(SIZE / 2L, total / (SoundPicture.COLUMNS * 4L))
        private var frame = 0L

        fun feed(samples: FloatArray, count: Int) {
            var i = 0
            while (i + 1 < count) {
                val slice = (frame * SoundPicture.SLICES / total).toInt().coerceAtMost(SoundPicture.SLICES - 1)
                peaks[slice] = max(peaks[slice], max(kotlin.math.abs(samples[i]), kotlin.math.abs(samples[i + 1])))
                ring[(frame % SIZE).toInt()] = (samples[i] + samples[i + 1]) / 2
                frame++
                if (frame % hop == 0L && frame >= SIZE) look()
                i += 2
            }
        }

        private fun look() {
            for (i in 0 until SIZE) re[i] = ring[((frame + i) % SIZE).toInt()] * window[i]
            im.fill(0f)
            fft.transform(re, im)
            val column = ((frame - SIZE / 2) * SoundPicture.COLUMNS / total).toInt().coerceIn(0, SoundPicture.COLUMNS - 1)
            looks[column]++
            val bins = SIZE / 2 / SoundPicture.ROWS
            for (row in 0 until SoundPicture.ROWS) {
                var most = 0.0
                for (b in row * bins until (row + 1) * bins) most = max(most, (re[b] * re[b] + im[b] * im[b]).toDouble())
                // A full-scale sine reads 0 dB: half the window's sum is what it puts in its bin.
                power[column * SoundPicture.ROWS + row] += most / (SIZE / 4.0 * SIZE / 4.0)
            }
        }

        fun finish(): SoundPicture {
            val levels = ByteArray(power.size)
            var last = 0
            for (c in 0 until SoundPicture.COLUMNS) {
                if (looks[c] > 0) last = c
                for (r in 0 until SoundPicture.ROWS) {
                    // A column nothing fell in, in a very short song, repeats the one before it.
                    val p = power[last * SoundPicture.ROWS + r] / max(1, looks[last])
                    val db = if (p <= 0) SoundPicture.FLOOR_DB else 10 * log10(p)
                    levels[c * SoundPicture.ROWS + r] = ((1 - db / SoundPicture.FLOOR_DB).coerceIn(0.0, 1.0) * 255).toInt().toByte()
                }
            }
            return SoundPicture(ByteArray(peaks.size) { (peaks[it].coerceIn(0f, 1f) * 255).toInt().toByte() }, levels, rate)
        }

        private companion object { const val SIZE = 2_048 }
    }

    internal fun encode(key: String, l: Loudness) = listOf(key, l.lufs ?: "", l.rangeLu ?: "", l.samplePeak, l.truePeak).joinToString("\t")

    internal fun decode(line: String): Pair<String, Loudness>? {
        val p = line.split('\t').takeIf { it.size == 5 } ?: return null
        return p[0] to Loudness(p[1].toDoubleOrNull(), p[2].toDoubleOrNull(), p[3].toDoubleOrNull() ?: return null, p[4].toDoubleOrNull() ?: return null)
    }

    private fun writePicture(file: Path, picture: SoundPicture) {
        DataOutputStream(GZIPOutputStream(Files.newOutputStream(file))).use {
            it.writeInt(picture.sampleRate)
            it.writeInt(picture.peaks.size)
            it.write(picture.peaks)
            it.writeInt(picture.levels.size)
            it.write(picture.levels)
        }
        // The oldest go first; a picture is quick to make again.
        val all = Files.list(file.parent).use { s -> s.toList() }
        if (all.size > MAX_PICTURES) all.sortedBy { Files.getLastModifiedTime(it) }.take(all.size - MAX_PICTURES).forEach { Files.deleteIfExists(it) }
    }

    private fun readPicture(file: Path): SoundPicture? {
        if (!Files.exists(file)) return null
        return DataInputStream(GZIPInputStream(Files.newInputStream(file))).use {
            val rate = it.readInt()
            val peaks = it.readNBytes(it.readInt().coerceIn(0, 1 shl 20))
            val levels = it.readNBytes(it.readInt().coerceIn(0, 1 shl 22))
            SoundPicture(peaks, levels, rate).takeIf { p -> p.columns > 0 && p.peaks.isNotEmpty() }
        }
    }

    private const val MAX_PICTURES = 200
}

/**
 * The sound as it goes to the output, for the live half of the Analysis page. Fed where the VU
 * meters are; reads only, and costs nothing while the page is closed.
 *
 * shortcut: measured when a block is written, a buffer's length ahead of what is heard.
 */
internal object DesktopSoundMonitor {
    const val SIZE = 4_096

    @Volatile var active = false
    private val ring = FloatArray(SIZE)
    private var at = 0
    private var rate = 0
    private var meter: LoudnessMeter? = null
    private var left = 0f
    private var right = 0f
    private var overs = 0L
    private var stamp = 0L

    class Reading(val samples: FloatArray, val sampleRate: Int, val left: Float, val right: Float, val lufs: Double?, val overs: Long)

    fun feed(samples: FloatArray, count: Int, channels: Int, sampleRate: Int) {
        if (!active || channels != 2 || count <= 0) return
        synchronized(this) {
            if (rate != sampleRate || meter == null) {
                rate = sampleRate
                meter = LoudnessMeter(sampleRate)
                overs = 0
            }
            var i = 0
            while (i + 1 < count) {
                val l = kotlin.math.abs(samples[i])
                val r = kotlin.math.abs(samples[i + 1])
                left = max(left, l)
                right = max(right, r)
                if (l > 1f || r > 1f) overs++
                ring[at] = (samples[i] + samples[i + 1]) / 2
                at = (at + 1) % SIZE
                i += 2
            }
            meter?.feed(samples, count)
            meter?.trim()
            stamp = System.nanoTime()
        }
    }

    /** What has come by since the last call; null when nothing is playing. */
    fun read(): Reading? = synchronized(this) {
        if (!active || rate == 0 || System.nanoTime() - stamp > 400_000_000L) return null
        val reading = Reading(FloatArray(SIZE) { ring[(at + it) % SIZE] }, rate, left, right, meter?.momentary(), overs)
        left = 0f
        right = 0f
        reading
    }

    fun close() = synchronized(this) {
        active = false
        meter = null
        rate = 0
    }
}
