package com.music.bitchord.desktop

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** DSD files whose every byte says where it is, so one bit lost or moved is seen. */
internal object TestDsd {
    /** Byte [at] of [side], oldest bit highest. */
    fun byteAt(side: Int, at: Int): Int = (at * 31 + (at shr 8) * 17 + side * 101) and 0xFF

    private fun reversed(value: Int) = Integer.reverse(value) ushr 24

    fun dsf(file: File, times: Int, blocks: Int, base: Int = 44_100): File {
        val rate = base * times
        val size = 4096
        val out = ByteBuffer.allocate(92 + blocks * size * 2).order(ByteOrder.LITTLE_ENDIAN)
        out.put("DSD ".toByteArray()).putLong(28).putLong(out.capacity().toLong()).putLong(0)
        out.put("fmt ".toByteArray()).putLong(52).putInt(1).putInt(0).putInt(2).putInt(2).putInt(rate).putInt(1)
        out.putLong(blocks * size * 8L).putInt(size).putInt(0)
        out.put("data".toByteArray()).putLong(12L + blocks * size * 2)
        for (b in 0 until blocks) for (side in 0..1) for (i in 0 until size) out.put(reversed(byteAt(side, b * size + i)).toByte())
        return file.also { it.writeBytes(out.array()) }
    }

    fun dff(file: File, times: Int, bytesPerSide: Int): File {
        val sound = bytesPerSide * 2
        val props = 4 + (12 + 4) + (12 + 2 + 8) + (12 + 4 + 1 + 15)
        val out = ByteBuffer.allocate(12 + 4 + 16 + 12 + props + 12 + sound)
        out.put("FRM8".toByteArray()).putLong(out.capacity() - 12L).put("DSD ".toByteArray())
        out.put("FVER".toByteArray()).putLong(4).putInt(0x01050000)
        out.put("PROP".toByteArray()).putLong(props.toLong()).put("SND ".toByteArray())
        out.put("FS  ".toByteArray()).putLong(4).putInt(44_100 * times)
        out.put("CHNL".toByteArray()).putLong(10).putShort(2).put("SLFTSRGT".toByteArray())
        out.put("CMPR".toByteArray()).putLong(20).put("DSD ".toByteArray()).put(14).put("not compressed".toByteArray()).put(0)
        out.put("DSD ".toByteArray()).putLong(sound.toLong())
        for (i in 0 until bytesPerSide) for (side in 0..1) out.put(byteAt(side, i).toByte())
        return file.also { it.writeBytes(out.array()) }
    }

    /** The 24-bit word a sample carries. */
    fun word(sample: Float) = (sample * 8_388_608f).toInt() and 0xFFFFFF
}
