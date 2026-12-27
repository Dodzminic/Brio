package com.music.bitchord.lab

import android.os.Build
import android.os.Debug
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import android.util.Log
import android.view.FrameMetrics
import android.view.Window
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.music.bitchord.ui.components.pacedFrame

/** The place of the sound engine: one position that everything follows. Here a clock moves it, in Brio the sound will. */
@Stable
internal class LabPlayer {
    var index by mutableIntStateOf(0); private set
    var playing by mutableStateOf(true)
    /** Read it only while drawing. */
    val position = mutableLongStateOf(0L)
    /** For the numbers on screen: changes once a second. */
    var second by mutableLongStateOf(0L); private set
    val song get() = labSongs[index]
    val shown: () -> Float = { (position.longValue.toFloat() / song.durationMs).coerceIn(0f, 1f) }

    fun play(at: Int, from: Long = 0) { index = at.mod(labSongs.size); seek(from); playing = true }
    fun seek(to: Long) { position.longValue = to.coerceIn(0, song.durationMs); second = position.longValue / 1000 }

    suspend fun run(period: Long) {
        var last = 0L
        while (playing) pacedFrame(period) { now ->
            if (last != 0L) position.longValue += (now - last) / 1_000_000
            last = now
            if (position.longValue >= song.durationMs) play(index + 1)
            if (position.longValue / 1000 != second) second = position.longValue / 1000
        }
    }
}

/** What a stretch of drawing cost, written to the log and, if wanted, on the screen. Measured by Android, not guessed. */
internal class LabMeter(private val window: Window, private val power: PowerManager) {
    var text by mutableStateOf(""); private set
    var label = ""
    private val totals = ArrayList<Long>(); private val cards = ArrayList<Long>(); private var late = 0
    private var cpu = Process.getElapsedCpuTime(); private var since = SystemClock.elapsedRealtime()
    private val listener = Window.OnFrameMetricsAvailableListener { _, frame, _ ->
        synchronized(this) {
            totals += frame.getMetric(FrameMetrics.TOTAL_DURATION)
            if (Build.VERSION.SDK_INT >= 31) { cards += frame.getMetric(FrameMetrics.GPU_DURATION); if (frame.getMetric(FrameMetrics.TOTAL_DURATION) > frame.getMetric(FrameMetrics.DEADLINE)) late++ }
        }
    }
    fun start() = window.addOnFrameMetricsAvailableListener(listener, android.os.Handler(android.os.HandlerThread("meter").apply { start() }.looper))
    fun stop() = window.removeOnFrameMetricsAvailableListener(listener)

    @Synchronized
    fun clear() { totals.clear(); cards.clear(); late = 0; cpu = Process.getElapsedCpuTime(); since = SystemClock.elapsedRealtime() }

    @Synchronized
    fun read() {
        val seconds = (SystemClock.elapsedRealtime() - since) / 1000f
        fun part(of: List<Long>, share: Float) = if (of.isEmpty()) 0f else of.sorted()[((of.size - 1) * share).toInt()] / 1e6f
        val memory = Debug.MemoryInfo().also(Debug::getMemoryInfo)
        val heat = if (Build.VERSION.SDK_INT >= 29) power.currentThermalStatus else -1
        text = "%s | %.1f fps | frame %.1f ms, slow ones %.1f | GPU %.1f ms | late %d of %d | CPU %.0f%% of a core | %d MB | heat %d".format(
            java.util.Locale.ROOT, label, totals.size / seconds, part(totals, 0.5f), part(totals, 0.95f), part(cards, 0.5f), late, totals.size,
            (Process.getElapsedCpuTime() - cpu) / (seconds * 10), memory.totalPss / 1024, heat,
        )
        Log.i("BrioLab", text)
        clear()
    }
}
