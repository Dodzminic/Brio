package com.music.bitchord.data.model

/** What a FLAC file says about itself in its head. Apple reads the sound of such a file, but none of its names. */
class FlacTags(val names: Map<String, String>, val picture: ByteArray?, val bitsPerSample: Int) {
    companion object {
        /** From the beginning of a file; null when it is no FLAC. What is cut off at the end is left out. */
        fun read(head: ByteArray): FlacTags? {
            // Some programs put an ID3 tag in front.
            var at = 0
            fun byte(i: Int) = head[i].toInt() and 0xFF
            fun big(i: Int, count: Int) = (0 until count).fold(0) { sum, n -> (sum shl 8) or byte(i + n) }
            fun little(i: Int) = byte(i) or (byte(i + 1) shl 8) or (byte(i + 2) shl 16) or (byte(i + 3) shl 24)
            if (head.size > 10 && head[0] == 'I'.code.toByte() && head[1] == 'D'.code.toByte() && head[2] == '3'.code.toByte()) at = 10 + ((byte(6) shl 21) or (byte(7) shl 14) or (byte(8) shl 7) or byte(9))
            if (at < 0 || at + 4 > head.size || head.decodeToString(at, at + 4) != "fLaC") return null
            at += 4
            val names = LinkedHashMap<String, String>()
            var picture: ByteArray? = null
            var bits = 0
            while (at + 4 <= head.size) {
                val last = byte(at) and 0x80 != 0
                val kind = byte(at) and 0x7F
                val from = at + 4
                val end = from + big(at + 1, 3)
                if (end > head.size) break
                when {
                    kind == 0 && end - from >= 18 -> bits = (((byte(from + 12) and 1) shl 4) or (byte(from + 13) shr 4)) + 1
                    kind == 4 && end - from >= 8 -> {
                        var i = from + 4 + little(from)
                        if (i in from..end - 4) {
                            var left = little(i)
                            i += 4
                            while (left-- > 0 && i + 4 <= end) {
                                val length = little(i)
                                if (length < 0 || length > end - i - 4) break
                                val text = head.decodeToString(i + 4, i + 4 + length)
                                val name = text.substringBefore('=').uppercase()
                                if ('=' in text && name !in names) names[name] = text.substringAfter('=').trim()
                                i += 4 + length
                            }
                        }
                    }
                    kind == 6 && end - from >= 32 && (picture == null || big(from, 4) == FRONT) -> runCatching {
                        var i = from + 4
                        i += 4 + big(i, 4)
                        i += 4 + big(i, 4) + 16
                        val length = big(i, 4)
                        if (length > 0 && i + 4 + length <= end) picture = head.copyOfRange(i + 4, i + 4 + length)
                    }
                }
                at = end
                if (last) break
            }
            return FlacTags(names, picture, bits)
        }
        private const val FRONT = 3
    }
}
