package com.music.bitchord.desktop

/** Takes samples at ten times the speed of a real device, and keeps them. */
internal open class TestSpeakers(private val exclusive: Boolean) : DesktopAudioSink() {
    val opened = mutableListOf<Int>()

    /** Where in what was heard each opening began, in frames. */
    val openedAt = mutableListOf<Int>()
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
        openedAt += count / requested.channels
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
