package com.music.bitchord.desktop

/**
 * DSD bits as DoP frames: sixteen to a sample, oldest first, under a marker byte that swaps with
 * every frame. A 24-bit word fits a float exactly, so the frames travel the same way music does and
 * arrive bit for bit; [DesktopWindowsAudio]'s native side checks each one before the device gets it.
 */
internal class DesktopDopFrames(codec: String, private val channels: Int) {
    /** Each side in a block of its own, as .dsf stores them; .dff takes turns byte by byte. */
    private val planar = codec.endsWith("_planar")

    /** Whether the oldest bit is each byte's lowest; DoP wants it highest. */
    private val reversed = codec.startsWith("dsd_lsbf")

    /** The odd byte of each side left over from the last packet. */
    private val held = IntArray(channels)
    private var holding = false
    private var odd = false
    private var out = FloatArray(0)

    /** How much of the array [pack] returned is filled. */
    var count = 0
        private set

    fun reset() {
        holding = false
    }

    /** Packs one packet, leaving out its first [skip] bytes of each side. */
    fun pack(packet: ByteArray, skip: Int = 0): FloatArray {
        val perSide = packet.size / channels
        fun byteAt(side: Int, at: Int): Int {
            if (at < 0) return held[side]
            val raw = packet[if (planar) side * perSide + at else at * channels + side].toInt() and 0xFF
            return if (reversed) Integer.reverse(raw) ushr 24 else raw
        }
        var at = if (holding) skip - 1 else skip
        val frames = (perSide - at) / 2
        if (out.size < frames * channels) out = FloatArray(frames * channels)
        repeat(frames) { frame ->
            val marker = if (odd) 0xFA else 0x05
            odd = !odd
            for (side in 0 until channels) {
                val older = byteAt(side, at)
                val word = (marker shl 16) or (older shl 8) or byteAt(side, at + 1)
                out[frame * channels + side] = ((word shl 8) shr 8) / 8_388_608f
            }
            at += 2
        }
        holding = at < perSide
        if (holding) for (side in 0 until channels) held[side] = byteAt(side, at)
        count = frames * channels
        return out
    }
}
